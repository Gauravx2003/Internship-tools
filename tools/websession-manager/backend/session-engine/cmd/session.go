package main

import (
	"encoding/base64"
	"encoding/json"
	"fmt"
	"io"
	"log"
	"net"
	"os"
	"strconv"
	"sync"
	"time"

	"golang.org/x/crypto/ssh"
)

var (
	mu  sync.Mutex
	enc = json.NewEncoder(os.Stdout)
)

func send(f Frame) {
	mu.Lock()
	defer mu.Unlock()
	enc.Encode(f)
}

type Session struct {
	id         string
	client     *ssh.Client
	shell      *ssh.Session
	shellStdin io.WriteCloser
}

func resolveAuthMethod(f Frame) (ssh.AuthMethod, error) {

	switch f.AuthType {
	case "", "password":
		return ssh.Password(f.Password), nil

	case "key":
		signer, err := ssh.ParsePrivateKey([]byte(f.PrivateKey))
		if err != nil {
			return nil, fmt.Errorf("failed to parse private key: %v", err)
		}

		log.Printf("SSH key fingerprint: %s",
			ssh.FingerprintSHA256(signer.PublicKey()))

		return ssh.PublicKeys(signer), nil

	default:
		return nil, fmt.Errorf("unknown auth type: %s", f.AuthType)

	}
}

func connect(f Frame) (*Session, io.Reader, error) {
	if f.Port == 0 {
		f.Port = 22
	}

	cols, rows := f.Cols, f.Rows

	if cols <= 0 {
		cols = 80
	}
	if rows <= 0 {
		rows = 24
	}

	authMethod, err := resolveAuthMethod(f)
	if err != nil {
		return nil, nil, err
	}

	cfg := &ssh.ClientConfig{
		User: f.Username,
		Auth: []ssh.AuthMethod{
			authMethod,
		},
		Timeout:         30 * time.Second,
		HostKeyCallback: ssh.InsecureIgnoreHostKey(),
	}

	client, err := ssh.Dial("tcp", net.JoinHostPort(f.Host, strconv.Itoa(f.Port)), cfg)
	if err != nil {
		return nil, nil, err
	}

	shell, err := client.NewSession()
	if err != nil {
		return nil, nil, err
	}

	if err := shell.RequestPty("xterm", rows, cols, nil); err != nil {
		return nil, nil, err
	}

	shellStdin, err := shell.StdinPipe()
	if err != nil {
		return nil, nil, err
	}

	shellStdout, err := shell.StdoutPipe()
	if err != nil {
		return nil, nil, err
	}

	if err := shell.Shell(); err != nil {
		return nil, nil, err
	}

	return &Session{id: f.SessionId, client: client, shell: shell, shellStdin: shellStdin}, shellStdout, nil

}

func (s *Session) ReadShellOutput(shellStdout io.Reader) {
	buf := make([]byte, 4096)

	for {
		n, err := shellStdout.Read(buf)

		if n > 0 {
			send(Frame{
				Type:      "output",
				SessionId: s.id,
				Data:      base64.StdEncoding.EncodeToString(buf[:n]),
			})
		}

		if err != nil {
			return
		}

	}

}

func (s *Session) WriteShellInput(data []byte) error {
	_, err := s.shellStdin.Write(data)
	return err
}

func (s *Session) Resize(cols, rows int) error {
	return s.shell.WindowChange(rows, cols)
}

func (s *Session) Close() {
	s.client.Close()
}
