package main

import (
	"bufio"
	"context"
	"encoding/json"
	"errors"
	"io"
	"net"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"runtime"
	"strconv"
	"strings"
	"sync"
	"time"
)

const (
	defaultPool = "stratum+tcp://pool.armax-coin.cloud:3333"
	poolAPI     = "https://pool.armax-coin.cloud/api/miner/"
)

type Settings struct {
	Address string `json:"address"`
	Name    string `json:"name"`
	Theme   string `json:"theme"`
	Accent  int    `json:"accent"`
	Lang    string `json:"lang"`
	Threads int    `json:"threads"`
	Pool    bool   `json:"pool"`
	PoolURL string `json:"poolUrl"`
	Worker  string `json:"worker"`
	PoolPw  string `json:"poolPass"`
	NoDelay bool   `json:"noDelay"`
	Boost   bool   `json:"boost"`
	Hide    bool   `json:"hide"`
	Blocks  int    `json:"blocks"`
	// last spendable balance seen while synced, shown when the node is off
	LastBalance string `json:"lastBalance,omitempty"`
}

type Live struct {
	Running  bool            `json:"running"`
	Status   string          `json:"status"`
	Hashrate float64         `json:"hashrate"`
	History  []float64       `json:"history"`
	Threads  int             `json:"threads"`
	Shares   int             `json:"shares"`
	Started  int64           `json:"started"`
	Synced   bool            `json:"synced"`
	Stats    json.RawMessage `json:"stats"`
	Account  json.RawMessage `json:"account"`
	Txs      json.RawMessage `json:"txs"`
	Pool     json.RawMessage `json:"pool"`
	PoolAt   int64           `json:"poolAt"`
	PoolErr  bool            `json:"poolError"`
	Logs     []string        `json:"logs"`
}

type App struct {
	dir, binDir string

	mu     sync.Mutex // guards set, live, rpc, cancel, done
	set    Settings
	live   Live
	rpc    string
	cancel context.CancelFunc
	done   chan struct{}

	walletMu sync.Mutex
}

func newApp() (*App, error) {
	dir := os.Getenv("SLOPARMAX_HOME")
	if dir == "" {
		base, err := os.UserConfigDir()
		if err != nil {
			return nil, err
		}
		dir = filepath.Join(base, "SlopArmax")
	}
	if err := os.MkdirAll(filepath.Join(dir, "node"), 0o700); err != nil {
		return nil, err
	}
	exe, err := os.Executable()
	if err != nil {
		return nil, err
	}
	a := &App{dir: dir, binDir: filepath.Join(filepath.Dir(exe), "bin")}
	a.set = Settings{Theme: "dark", Accent: 2, Lang: "system", Pool: true, PoolURL: defaultPool,
		Worker: "desktop", PoolPw: "x", Threads: max(runtime.NumCPU()/2, 1)}
	if b, err := os.ReadFile(a.path("settings.json")); err == nil {
		if err := json.Unmarshal(b, &a.set); err != nil {
			return nil, errors.New("settings.json is damaged: " + err.Error())
		}
	}
	a.live.Status = "stopped"
	go a.pollPool()
	return a, nil
}

func (a *App) path(name string) string { return filepath.Join(a.dir, name) }

func (a *App) command(ctx context.Context, name string, args ...string) *exec.Cmd {
	if runtime.GOOS == "windows" {
		name += ".exe"
	}
	cmd := exec.CommandContext(ctx, filepath.Join(a.binDir, name), args...)
	cmd.Dir = a.dir
	return cmd
}

func (a *App) settings() Settings {
	a.mu.Lock()
	defer a.mu.Unlock()
	return a.set
}

func (a *App) update(f func(*Settings)) {
	a.mu.Lock()
	defer a.mu.Unlock()
	f(&a.set)
	b, err := json.MarshalIndent(a.set, "", "  ")
	if err == nil {
		tmp := a.path("settings.tmp")
		if err = os.WriteFile(tmp, b, 0o600); err == nil {
			err = os.Rename(tmp, a.path("settings.json"))
		}
	}
	if err != nil {
		a.logLocked("[app] could not save settings: " + err.Error())
	}
}

func (a *App) saveSettings(q map[string]string) error {
	running := a.running()
	for k := range q {
		if running && (k == "pool" || k == "poolUrl" || k == "worker" || k == "poolPass" || k == "noDelay") {
			return errors.New("stop mining first")
		}
	}
	a.update(func(s *Settings) {
		for k, v := range q {
			n, _ := strconv.Atoi(v)
			switch k {
			case "name":
				s.Name = v[:min(len(v), 30)]
			case "theme":
				s.Theme = v
			case "accent":
				s.Accent = min(max(n, 0), 7)
			case "lang":
				s.Lang = v
			case "threads":
				s.Threads = min(max(n, 1), runtime.NumCPU())
			case "pool":
				s.Pool = v == "true"
			case "poolUrl":
				s.PoolURL = strings.TrimSpace(v)
			case "worker":
				s.Worker = strings.TrimSpace(v)
			case "poolPass":
				s.PoolPw = v
			case "noDelay":
				s.NoDelay = v == "true"
			case "boost":
				s.Boost = v == "true"
			case "hide":
				s.Hide = v == "true"
			}
		}
	})
	return nil
}

func (a *App) state() any {
	a.mu.Lock()
	defer a.mu.Unlock()
	l := a.live
	l.History = append([]float64{}, l.History...)
	l.Logs = append([]string{}, l.Logs...)
	return map[string]any{"settings": a.set, "live": l, "cpus": runtime.NumCPU()}
}

func (a *App) running() bool {
	a.mu.Lock()
	defer a.mu.Unlock()
	return a.live.Running
}

func (a *App) rpcURL() string {
	a.mu.Lock()
	defer a.mu.Unlock()
	return a.rpc
}

func (a *App) clearWalletData() {
	a.mu.Lock()
	defer a.mu.Unlock()
	a.live.Account, a.live.Txs, a.live.Pool, a.live.PoolAt = nil, nil, nil, 0
}

func (a *App) logLocked(line string) {
	if len(line) > 240 {
		line = line[:240]
	}
	a.live.Logs = append(a.live.Logs, line)
	if n := len(a.live.Logs); n > 200 {
		a.live.Logs = a.live.Logs[n-200:]
	}
}

var (
	soloRate  = regexp.MustCompile(`\| \d+ threads \| ([\d.]+) ([kM]?)H/s`)
	stratRate = regexp.MustCompile(`\[Stratum\] ([\d.]+) H/s`)
)

func (a *App) parseLine(line string, miner bool) {
	a.mu.Lock()
	defer a.mu.Unlock()
	a.logLocked(line)
	if !miner {
		return
	}
	rate := -1.0
	if m := stratRate.FindStringSubmatch(line); m != nil {
		rate, _ = strconv.ParseFloat(m[1], 64)
	} else if m := soloRate.FindStringSubmatch(line); m != nil {
		rate, _ = strconv.ParseFloat(m[1], 64)
		rate *= map[string]float64{"": 1, "k": 1e3, "M": 1e6}[m[2]]
	}
	if rate >= 0 {
		a.live.Hashrate = rate
		a.live.History = append(a.live.History, rate)
		if n := len(a.live.History); n > 60 {
			a.live.History = a.live.History[n-60:]
		}
	}
	if strings.Contains(line, "[Stratum Share] Accepted") {
		a.live.Shares++
	}
	if strings.Contains(line, "[OK ACCEPTED]") {
		a.set.Blocks++
	}
}

// process is a running engine program.
type process struct {
	cmd    *exec.Cmd
	exited chan struct{}
}

func (a *App) spawn(miner bool, name string, args ...string) (*process, error) {
	cmd := a.command(context.Background(), name, args...)
	r, w := io.Pipe()
	cmd.Stdout, cmd.Stderr = w, w
	cmd.WaitDelay = 2 * time.Second
	if err := cmd.Start(); err != nil {
		return nil, err
	}
	p := &process{cmd, make(chan struct{})}
	go func() {
		sc := bufio.NewScanner(r)
		for sc.Scan() {
			a.parseLine(sc.Text(), miner)
		}
		_, _ = io.Copy(io.Discard, r)
	}()
	go func() {
		_ = cmd.Wait()
		_ = w.Close()
		close(p.exited)
	}()
	return p, nil
}

func (p *process) alive() bool {
	if p == nil {
		return false
	}
	select {
	case <-p.exited:
		return false
	default:
		return true
	}
}

func (p *process) stop() {
	if !p.alive() {
		return
	}
	// Windows cannot deliver an interrupt, so it falls through to Kill.
	if err := p.cmd.Process.Signal(os.Interrupt); err == nil {
		select {
		case <-p.exited:
			return
		case <-time.After(8 * time.Second):
		}
	}
	_ = p.cmd.Process.Kill()
	<-p.exited
}

func (a *App) startMining() error {
	a.mu.Lock()
	defer a.mu.Unlock()
	if a.set.Address == "" {
		return errors.New("create a wallet first")
	}
	if a.live.Running {
		return nil
	}
	ctx, cancel := context.WithCancel(context.Background())
	done := make(chan struct{})
	a.cancel, a.done = cancel, done
	a.live.Running, a.live.Status = true, "starting"
	a.live.History, a.live.Shares, a.live.Started = nil, 0, time.Now().Unix()
	go a.mine(ctx, done, a.set.Address)
	return nil
}

func (a *App) stopMining() {
	a.mu.Lock()
	cancel, done := a.cancel, a.done
	a.mu.Unlock()
	if cancel != nil {
		cancel()
		<-done
	}
}

func (a *App) setStatus(s string) {
	a.mu.Lock()
	defer a.mu.Unlock()
	a.live.Status = s
}

var client = &http.Client{Timeout: 8 * time.Second}

func getJSON(url string) json.RawMessage {
	res, err := client.Get(url)
	if err != nil {
		return nil
	}
	defer res.Body.Close()
	b, err := io.ReadAll(io.LimitReader(res.Body, 4<<20))
	if err != nil || res.StatusCode != http.StatusOK || !json.Valid(b) {
		return nil
	}
	return b
}

func (a *App) mine(ctx context.Context, done chan struct{}, address string) {
	var node, miner *process
	final := "stopped"
	var awake func() // set while full performance is on
	defer func() {
		if awake != nil {
			awake()
		}
		miner.stop()
		node.stop()
		a.mu.Lock()
		a.rpc = ""
		a.live.Running, a.live.Status, a.live.Threads, a.live.Hashrate, a.live.Synced = false, final, 0, 0, false
		a.cancel = nil
		a.mu.Unlock()
		a.update(func(*Settings) {}) // persist the block counter
		close(done)
	}()

	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		final = "error"
		return
	}
	port := strconv.Itoa(ln.Addr().(*net.TCPAddr).Port)
	ln.Close()
	rpc := "http://127.0.0.1:" + port
	a.mu.Lock()
	a.rpc = rpc
	a.mu.Unlock()

	node, err = a.spawn(false, "armcoind", "-network", "testnet", "-datadir", a.path("node"),
		"-loglevel", "warn", "-rpcbind", "127.0.0.1", "-rpcport", port, "-p2pbind", "127.0.0.1")
	if err != nil {
		a.parseLine("[app] "+err.Error(), false)
		final = "error"
		return
	}
	running := 0 // threads of the current miner
	for {
		if !node.alive() {
			final = "node_stopped"
			return
		}
		s := a.settings()
		var st struct {
			Synced bool `json:"synced"`
			Peers  int  `json:"peers_active"`
		}
		if raw := getJSON(rpc + "/stats"); raw != nil {
			_ = json.Unmarshal(raw, &st)
			acct := getJSON(rpc + "/balance?address=" + address)
			txs := getJSON(rpc + "/history?address=" + address + "&limit=50")
			a.mu.Lock()
			a.live.Stats, a.live.Synced = raw, st.Synced && st.Peers > 0
			if acct != nil {
				a.live.Account = acct
			}
			if txs != nil {
				a.live.Txs = txs
			}
			synced := a.live.Synced
			a.mu.Unlock()
			var bal struct {
				Spendable json.Number `json:"spendable_balance"`
			}
			if synced && json.Unmarshal(acct, &bal) == nil && bal.Spendable != "" && bal.Spendable.String() != s.LastBalance {
				a.update(func(s *Settings) { s.LastBalance = bal.Spendable.String() })
			}
		}

		target, status := s.Threads, "mining"
		if !s.Pool && !(st.Synced && st.Peers > 0) {
			target, status = 0, "syncing"
			if st.Peers == 0 {
				status = "peers"
			}
		}
		if miner != nil && !miner.alive() {
			miner, running = nil, 0
		}
		if target != running {
			miner.stop()
			miner, running = nil, 0
			if target > 0 {
				args := []string{"-network", "testnet", "-miner", address, "-datadir", a.path("node"),
					"-threads", strconv.Itoa(target), "-statsinterval", "5"}
				if s.Pool {
					args = append(args, "-pool", strings.Replace(s.PoolURL, "stratum+", "", 1),
						"-worker", s.Worker, "-pass", s.PoolPw)
				} else {
					delay := "2000"
					if s.NoDelay {
						delay = "100"
					}
					args = append(args, "-daemon", rpc, "-delay", delay)
				}
				if miner, err = a.spawn(true, "armminer", args...); err != nil {
					a.parseLine("[app] "+err.Error(), false)
					final = "error"
					return
				}
				running = target
			}
		}
		if s.Boost && awake == nil {
			awake = keepAwake()
		} else if !s.Boost && awake != nil {
			awake()
			awake = nil
		}
		for _, p := range []*process{node, miner} {
			if p.alive() {
				fullSpeed(p.cmd.Process.Pid, s.Boost)
			}
		}
		a.mu.Lock()
		a.live.Status, a.live.Threads = status, running
		if running == 0 {
			a.live.Hashrate = 0
		}
		a.mu.Unlock()

		select {
		case <-ctx.Done():
			return
		case <-time.After(3 * time.Second):
		}
	}
}

// pollPool keeps the pool balance fresh, also while mining is stopped.
func (a *App) pollPool() {
	var last string
	var next time.Time
	for ; ; time.Sleep(time.Second) {
		s := a.settings()
		if !s.Pool || s.Address == "" || (s.Address == last && time.Now().Before(next)) {
			continue
		}
		last, next = s.Address, time.Now().Add(30*time.Second)
		raw := getJSON(poolAPI + s.Address)
		a.mu.Lock()
		if a.set.Address == s.Address {
			if raw != nil {
				a.live.Pool, a.live.PoolAt = raw, time.Now().Unix()
			}
			a.live.PoolErr = raw == nil
		}
		a.mu.Unlock()
	}
}
