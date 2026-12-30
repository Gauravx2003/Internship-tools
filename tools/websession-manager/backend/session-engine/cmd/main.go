package main

import (
	"bufio"
	"encoding/json"
	"flag"
	"log/slog"
	"os"
	"time"
)

func main() {

	maxx := flag.Int("max", 1, "max number of sessions")
	idle := flag.Duration("idle", 5*time.Second, "idle sessions")
	flag.Parse()

	logger := slog.New(slog.NewTextHandler(os.Stderr, &slog.HandlerOptions{
		Level: slog.LevelInfo,
	})).With("pid", os.Getpid())

	slog.SetDefault(logger)

	slog.Info("Go engine started",
		"maxSessions", *maxx,
		"idleTimeout", *idle)

	m := NewManager(*maxx)

	if *idle > 0 {
		go func() {
			ticker := time.NewTicker(time.Second)
			defer ticker.Stop()

			for range ticker.C {
				if m.stopIfIdle(*idle) {
					slog.Info("Engine idle timeout reached; exiting", "idleTimeout", *idle)
					os.Exit(0)
				}
			}
		}()
	}

	send(Frame{Type: "ready"})

	sc := bufio.NewScanner(os.Stdin)
	sc.Buffer(make([]byte, 4*1024), 128*1024)

	for sc.Scan() {
		var f Frame

		if err := json.Unmarshal(sc.Bytes(), &f); err != nil {
			slog.Warn("Ignoring malformed input frame", "error", err)
			continue
		}

		//log.Println("Got session frame:", f)

		switch f.Type {
		case "open":
			m.Open(f)

		case "input":
			m.Input(f)

		case "resize":
			m.Resize(f)

		case "close":
			m.Close(f.SessionId)

		case "host_key_reply":
			m.HandleHostKeyReply(f)

		default:
			slog.Warn("Ignoring unsupported input frame", "frameType", f.Type)
		}
	}
	if err := sc.Err(); err != nil {
		slog.Error("Failed reading engine input", "error", err)
	}

	slog.Info("Engine shutting down")

	m.CloseAll()

	slog.Info("Engine stopped")

}
