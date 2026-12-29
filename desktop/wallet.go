package main

import (
	"context"
	"crypto/aes"
	"crypto/cipher"
	"crypto/pbkdf2"
	"crypto/rand"
	"crypto/sha256"
	"encoding/json"
	"errors"
	"os"
	"regexp"
	"strings"
	"time"
)

var (
	addressRe = regexp.MustCompile(`(?:Wallet|Restored) Address\s*:\s*(\S+)`)
	seedRe    = regexp.MustCompile(`"([a-z]+(?: [a-z]+){11,23})"`)
	recipient = regexp.MustCompile(`^armx1[a-z0-9]{20,100}$`)
	amountRe  = regexp.MustCompile(`^\d{1,9}(\.\d{1,8})?$`)
)

// sealed is the recovery phrase encrypted with the wallet password.
type sealed struct{ Salt, Nonce, Data []byte }

func gcm(password string, salt []byte) (cipher.AEAD, error) {
	key, err := pbkdf2.Key(sha256.New, password, salt, 600_000, 32)
	if err != nil {
		return nil, err
	}
	block, err := aes.NewCipher(key)
	if err != nil {
		return nil, err
	}
	return cipher.NewGCM(block)
}

func (a *App) sealSeed(seed, password string) error {
	s := sealed{Salt: make([]byte, 16), Nonce: make([]byte, 12)}
	rand.Read(s.Salt)
	rand.Read(s.Nonce)
	g, err := gcm(password, s.Salt)
	if err != nil {
		return err
	}
	s.Data = g.Seal(nil, s.Nonce, []byte(seed), nil)
	b, err := json.Marshal(s)
	if err != nil {
		return err
	}
	return os.WriteFile(a.path("seed.enc"), b, 0o600)
}

func (a *App) revealSeed(password string) (string, error) {
	b, err := os.ReadFile(a.path("seed.enc"))
	if err != nil {
		return "", errors.New("no recovery phrase stored")
	}
	var s sealed
	if err := json.Unmarshal(b, &s); err != nil || len(s.Nonce) != 12 {
		return "", errors.New("recovery file is damaged")
	}
	g, err := gcm(password, s.Salt)
	if err != nil {
		return "", err
	}
	plain, err := g.Open(nil, s.Nonce, s.Data, nil)
	if err != nil {
		return "", errors.New("wrong password")
	}
	return string(plain), nil
}

// createWallet creates a new wallet, or restores one when phrase is not empty.
// It returns the phrase of a new wallet so it can be written down.
func (a *App) createWallet(phrase, password string) (string, error) {
	a.walletMu.Lock()
	defer a.walletMu.Unlock()
	if a.settings().Address != "" {
		return "", errors.New("a wallet already exists")
	}
	if len(password) < 12 {
		return "", errors.New("password needs at least 12 characters")
	}
	phrase = strings.Join(strings.Fields(strings.ToLower(phrase)), " ")
	mode := "-create"
	if phrase != "" {
		mode = "-restore-interactive"
	}
	file := a.path("wallet.json")
	if _, err := os.Stat(file); err == nil {
		// never overwrite a keystore: keep the old one aside
		if err := os.Rename(file, file+"."+time.Now().Format("20060102-150405")+".bak"); err != nil {
			return "", err
		}
	}
	ctx, cancel := context.WithTimeout(context.Background(), time.Minute)
	defer cancel()
	cmd := a.command(ctx, "armwallet", "-network", "testnet", mode, "-file", file)
	cmd.Env = append(os.Environ(), "ARMX_WALLET_PASSPHRASE="+password)
	if phrase != "" {
		cmd.Stdin = strings.NewReader(phrase + "\n")
	}
	out, err := cmd.CombinedOutput()
	if err != nil {
		if phrase != "" {
			return "", errors.New("could not restore: check the recovery phrase")
		}
		return "", errors.New("could not create the wallet: " + err.Error())
	}
	m := addressRe.FindSubmatch(out)
	if m == nil {
		return "", errors.New("could not read the address")
	}
	seed := phrase
	if seed == "" {
		s := seedRe.FindSubmatch(out)
		if s == nil {
			return "", errors.New("could not read the recovery phrase")
		}
		seed = string(s[1])
	}
	if err := a.sealSeed(seed, password); err != nil {
		return "", err
	}
	a.update(func(s *Settings) { s.Address = string(m[1]); s.Blocks = 0 })
	if phrase != "" {
		return "", nil
	}
	return seed, nil
}

func (a *App) removeWallet(password string) error {
	if a.running() {
		return errors.New("stop mining first")
	}
	if _, err := a.revealSeed(password); err != nil {
		return err
	}
	for _, f := range []string{"wallet.json", "seed.enc"} {
		if err := os.Remove(a.path(f)); err != nil && !os.IsNotExist(err) {
			return err
		}
	}
	a.update(func(s *Settings) { s.Address = ""; s.Blocks = 0; s.LastBalance = "" })
	a.clearWalletData()
	return nil
}

func (a *App) send(to, amount, password string) (string, error) {
	to = strings.TrimSpace(to)
	amount = strings.TrimSpace(strings.ReplaceAll(amount, ",", "."))
	if !recipient.MatchString(to) {
		return "", errors.New("invalid recipient address")
	}
	if !amountRe.MatchString(amount) || strings.Trim(amount, "0.") == "" {
		return "", errors.New("invalid amount")
	}
	rpc := a.rpcURL()
	if rpc == "" {
		return "", errors.New("start mining first so the node is running")
	}
	ctx, cancel := context.WithTimeout(context.Background(), time.Minute)
	defer cancel()
	cmd := a.command(ctx, "armsend", "-network", "testnet", "-wallet", a.path("wallet.json"),
		"-datadir", a.path("node"), "-daemon", rpc, "-to", to, "-amount", amount, "-json")
	cmd.Env = append(os.Environ(), "ARMX_WALLET_PASSPHRASE="+password)
	out, err := cmd.Output()
	var res struct{ Status, Txid, Error string }
	lines := strings.Split(strings.TrimSpace(string(out)), "\n")
	_ = json.Unmarshal([]byte(lines[len(lines)-1]), &res)
	if err != nil || res.Txid == "" {
		if res.Error == "" {
			res.Error = "transaction failed"
		}
		return "", errors.New(res.Error)
	}
	return res.Txid, nil
}
