//go:build !windows

package main

import (
	"os"
	"os/exec"
	"runtime"
	"strconv"
)

// keepAwake stops the computer from going to sleep until release is called.
// It does nothing if the system has no tool for it.
func keepAwake() (release func()) {
	var cmd *exec.Cmd
	if runtime.GOOS == "darwin" {
		cmd = exec.Command("caffeinate", "-i", "-w", strconv.Itoa(os.Getpid()))
	} else {
		// "cat" ends when its input closes, also if this app is killed
		cmd = exec.Command("systemd-inhibit", "--what=sleep:idle", "--who=SlopArmax", "--why=Mining", "cat")
	}
	in, err := cmd.StdinPipe()
	if err != nil || cmd.Start() != nil {
		return func() {}
	}
	return func() {
		_ = in.Close()
		_ = cmd.Process.Kill()
		_ = cmd.Wait()
	}
}

// fullSpeed only matters on Windows.
func fullSpeed(int, bool) {}
