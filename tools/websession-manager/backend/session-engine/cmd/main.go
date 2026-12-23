package main

import (
	"bufio"
	"encoding/json"
	"flag"
	"log"
	"os"
	"time"
)

func main() {

	maxx := flag.Int("max", 1, "max number of sessions")
	idle := flag.Duration("idle", 5*time.Second, "idle sessions")
	flag.Parse()

	log.Println("Go Engine Started....")

	m := NewManager(*maxx)

	if *idle > 0 {
		go func() {
			ticker := time.NewTicker(time.Second)
			defer ticker.Stop()

			for range ticker.C {
				if m.stopIfIdle(*idle) {
					log.Println("idle for", *idle, "- exiting")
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
			log.Println("Bad JSON:", err)
			continue
		}

		log.Println("Got session frame type:", f.Type)

		switch f.Type {
		case "open":
			go m.Open(f)

		case "input":
			m.Input(f)

		case "resize":
			m.Resize(f)

		case "close":
			m.Close(f.SessionId)

		case "host_key_reply":
			m.HandleHostKeyReply(f)

		default:
			log.Println("Unknown type:", f.Type)
		}
	}

	m.CloseAll()

}
