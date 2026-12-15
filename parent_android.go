package main

import (
	"os"
	"time"
)

// ProcessBuilder starts the gateway directly. Do not leave a listener after Android kills the service.
func init() {
	parent := os.Getppid()
	if parent <= 1 {
		os.Exit(1)
	}
	go func() {
		for range time.Tick(2 * time.Second) {
			if os.Getppid() != parent {
				os.Exit(0)
			}
		}
	}()
}
