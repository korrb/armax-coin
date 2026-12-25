// SlopArmax Desktop: a local web UI that drives the official Armaxcoin programs,
// mirroring the Android app. It only listens on 127.0.0.1.
package main

import (
	"context"
	"crypto/rand"
	"crypto/subtle"
	"embed"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"io"
	"io/fs"
	"net"
	"net/http"
	"os"
	"os/exec"
	"os/signal"
	"runtime"
	"syscall"
	"time"
)

//go:embed ui
var uiFiles embed.FS

const listenAddr = "127.0.0.1:47615"

func main() {
	app, err := newApp()
	if err != nil {
		fail(err)
	}
	ln, err := net.Listen("tcp", listenAddr)
	if err != nil {
		fail(fmt.Errorf("cannot listen on %s (is SlopArmax already running?): %w", listenAddr, err))
	}
	b := make([]byte, 32)
	if _, err := rand.Read(b); err != nil {
		fail(err)
	}
	token := hex.EncodeToString(b)

	ctx, quit := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer quit()
	srv := &http.Server{Handler: app.handler(token, quit), ReadHeaderTimeout: 10 * time.Second}
	go func() {
		if err := srv.Serve(ln); err != nil && err != http.ErrServerClosed {
			fail(err)
		}
	}()

	url := "http://" + listenAddr + "/#" + token
	fmt.Println("SlopArmax Desktop (TESTNET, no monetary value)")
	fmt.Println("Open this address if the browser does not open by itself:")
	fmt.Println("  " + url)
	fmt.Println("Keep this window open. Press Ctrl+C to quit.")
	if os.Getenv("SLOPARMAX_NO_BROWSER") == "" {
		openBrowser(url)
	}
	<-ctx.Done()
	app.stopMining()
	_ = srv.Close()
}

func fail(err error) {
	fmt.Fprintln(os.Stderr, "Error:", err)
	os.Exit(1)
}

func openBrowser(url string) {
	var cmd *exec.Cmd
	switch runtime.GOOS {
	case "windows":
		cmd = exec.Command("rundll32", "url.dll,FileProtocolHandler", url)
	case "darwin":
		cmd = exec.Command("open", url)
	default:
		cmd = exec.Command("xdg-open", url)
	}
	_ = cmd.Start()
}

func (a *App) handler(token string, quit func()) http.Handler {
	ui, _ := fs.Sub(uiFiles, "ui")
	static := http.FileServerFS(ui)
	mux := http.NewServeMux()
	mux.Handle("GET /", static)

	api := func(pattern string, f func(req map[string]string) (any, error)) {
		mux.HandleFunc(pattern, func(w http.ResponseWriter, r *http.Request) {
			if subtle.ConstantTimeCompare([]byte(r.Header.Get("X-Token")), []byte(token)) != 1 {
				http.Error(w, "unauthorized", http.StatusUnauthorized)
				return
			}
			req := map[string]string{}
			if r.Method == http.MethodPost {
				if err := json.NewDecoder(io.LimitReader(r.Body, 16<<10)).Decode(&req); err != nil {
					http.Error(w, "bad request", http.StatusBadRequest)
					return
				}
			}
			out, err := f(req)
			w.Header().Set("Content-Type", "application/json")
			if err != nil {
				w.WriteHeader(http.StatusBadRequest)
				out = map[string]string{"error": err.Error()}
			}
			_ = json.NewEncoder(w).Encode(out)
		})
	}
	ok := map[string]bool{"ok": true}
	api("GET /api/state", func(map[string]string) (any, error) { return a.state(), nil })
	api("POST /api/settings", func(q map[string]string) (any, error) { return ok, a.saveSettings(q) })
	api("POST /api/wallet", func(q map[string]string) (any, error) {
		seed, err := a.createWallet(q["phrase"], q["password"])
		return map[string]string{"seed": seed}, err
	})
	api("POST /api/seed", func(q map[string]string) (any, error) {
		seed, err := a.revealSeed(q["password"])
		return map[string]string{"seed": seed}, err
	})
	api("POST /api/remove", func(q map[string]string) (any, error) { return ok, a.removeWallet(q["password"]) })
	api("POST /api/send", func(q map[string]string) (any, error) {
		txid, err := a.send(q["to"], q["amount"], q["password"])
		return map[string]string{"txid": txid}, err
	})
	api("POST /api/start", func(map[string]string) (any, error) { return ok, a.startMining() })
	api("POST /api/stop", func(map[string]string) (any, error) { a.stopMining(); return ok, nil })
	api("POST /api/quit", func(map[string]string) (any, error) {
		time.AfterFunc(300*time.Millisecond, quit)
		return ok, nil
	})

	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Host != listenAddr { // blocks DNS rebinding
			http.Error(w, "forbidden", http.StatusForbidden)
			return
		}
		h := w.Header()
		h.Set("Content-Security-Policy", "default-src 'self'; style-src 'self' 'unsafe-inline'; connect-src 'self' https://api.github.com; img-src 'self' https://avatars.githubusercontent.com; frame-ancestors 'none'")
		h.Set("X-Content-Type-Options", "nosniff")
		h.Set("Referrer-Policy", "no-referrer")
		h.Set("Cache-Control", "no-store")
		mux.ServeHTTP(w, r)
	})
}
