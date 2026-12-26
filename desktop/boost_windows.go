package main

import (
	"runtime"
	"syscall"
	"unsafe"
)

var (
	kernel32                = syscall.NewLazyDLL("kernel32.dll")
	setThreadExecutionState = kernel32.NewProc("SetThreadExecutionState")
	setProcessInformation   = kernel32.NewProc("SetProcessInformation")
)

// keepAwake stops the computer from going to sleep until release is called.
func keepAwake() (release func()) {
	const continuous, systemRequired = 0x80000000, 0x00000001
	done := make(chan struct{})
	go func() {
		runtime.LockOSThread() // the state belongs to the calling thread
		_, _, _ = setThreadExecutionState.Call(continuous | systemRequired)
		<-done
		_, _, _ = setThreadExecutionState.Call(continuous)
	}()
	return func() { close(done) }
}

// fullSpeed tells Windows not to power-throttle (EcoQoS) a background process;
// on=false gives the decision back to Windows.
func fullSpeed(pid int, on bool) {
	const setInformation, powerThrottling, executionSpeed = 0x0200, 4, 1
	h, err := syscall.OpenProcess(setInformation, false, uint32(pid))
	if err != nil {
		return
	}
	defer syscall.CloseHandle(h)
	state := struct{ version, controlMask, stateMask uint32 }{version: 1}
	if on {
		state.controlMask = executionSpeed
	}
	_, _, _ = setProcessInformation.Call(uintptr(h), powerThrottling, uintptr(unsafe.Pointer(&state)), unsafe.Sizeof(state))
}
