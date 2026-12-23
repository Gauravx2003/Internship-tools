package main

import (
	"context"
	"encoding/base64"
	"errors"
	"log"
	"net"
	"sync"
	"time"

	"golang.org/x/crypto/ssh"
)

type Manager struct {
	sessions     map[string]*Session
	max          int
	pending      int
	mu           sync.Mutex
	lastActivity time.Time
	stopping     bool

	pendingKeys        map[string]chan bool
	pendingConnections map[string]context.CancelFunc
	knownHosts         map[string]string
}

func NewManager(max int) *Manager {
	return &Manager{
		sessions:           make(map[string]*Session),
		max:                max,
		lastActivity:       time.Now(),
		pendingKeys:        make(map[string]chan bool),
		pendingConnections: make(map[string]context.CancelFunc),
		knownHosts:         make(map[string]string),
	}
}

func (m *Manager) Open(f Frame) {
	m.mu.Lock()

	if m.stopping {
		m.mu.Unlock()
		send(Frame{Type: "error", SessionId: f.SessionId, Message: "Engine is stopped try again"})
		send(Frame{Type: "closed", SessionId: f.SessionId, Message: "Session engine is stopped"})
		return
	}

	if _, ok := m.sessions[f.SessionId]; ok {
		m.mu.Unlock()
		send(Frame{Type: "error", SessionId: f.SessionId, Message: "Session already exists"})
		return
	}

	if len(m.sessions)+m.pending >= m.max {
		m.mu.Unlock()
		send(Frame{Type: "error", SessionId: f.SessionId, Message: "Too many sessions"})
		return
	}

	if _, exists := m.pendingConnections[f.SessionId]; exists {
		m.mu.Unlock()
		send(Frame{
			Type:      "error",
			SessionId: f.SessionId,
			Message:   "Session already opening",
		})
		return
	}

	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()

	m.pendingConnections[f.SessionId] = cancel

	m.pending++
	m.lastActivity = time.Now()

	m.mu.Unlock()

	s, shellStdout, err := connect(f,
		func(hostname string, remote net.Addr, key ssh.PublicKey) error {
			return m.VerifyHostKey(ctx, f, hostname, key)
		},
	)

	m.mu.Lock()

	delete(m.pendingConnections, f.SessionId)

	m.pending--
	m.lastActivity = time.Now()

	if err == nil && ctx.Err() != nil {
		s.Close()
		err = ctx.Err()
	}

	if err == nil {
		m.sessions[f.SessionId] = s
	}

	m.mu.Unlock()

	if err != nil {

		send(Frame{
			Type:      "error",
			SessionId: f.SessionId,
			Message:   err.Error(),
		})

		send(Frame{
			Type:      "closed",
			SessionId: f.SessionId,
			Message:   "Connection failed",
		})

		return
	}

	send(Frame{Type: "state", SessionId: f.SessionId, Message: "Connected"})

	s.ReadShellOutput(shellStdout)

	log.Println("Closing Session by unblocking shell reading:", f.SessionId)

	m.mu.Lock()
	delete(m.sessions, f.SessionId)
	m.lastActivity = time.Now()
	m.mu.Unlock()

	s.Close()
	send(Frame{Type: "closed", SessionId: f.SessionId, Message: "Session closed"})
}

func (m *Manager) VerifyHostKey(ctx context.Context, f Frame, hostname string, key ssh.PublicKey) error {

	fingerPrint := ssh.FingerprintSHA256(key)
	publicKey := string(key.Marshal())

	m.mu.Lock()

	trustedKey, exists := m.knownHosts[hostname]

	if exists {
		m.mu.Unlock()

		if trustedKey == fingerPrint {
			return nil
		}

		return errors.New("Host key verification failed")

	}

	decision := make(chan bool, 1)

	m.pendingKeys[f.SessionId] = decision
	m.mu.Unlock()

	defer func() {
		m.mu.Lock()
		delete(m.pendingKeys, f.SessionId)
		m.mu.Unlock()
	}()

	send(Frame{
		Type:        "host_key",
		SessionId:   f.SessionId,
		Algorithm:   key.Type(),
		Fingerprint: fingerPrint,
		Host:        hostname,
	})

	select {
	case accepted := <-decision:

		if !accepted {
			return errors.New("Host key verification failed")
		}

		m.mu.Lock()
		defer m.mu.Unlock()

		// Another connection may have trusted this host
		// while the user was deciding.
		if trusted, exists := m.knownHosts[hostname]; exists &&
			trusted != publicKey {

			return errors.New("host key has changed")
		}

		m.knownHosts[hostname] = publicKey

		return nil

	case <-time.After(60 * time.Second):
		return errors.New("Host key verification timed out")

	case <-ctx.Done():
		return ctx.Err()

	}
}

func (m *Manager) HandleHostKeyReply(f Frame) {

	m.mu.Lock()

	decision := m.pendingKeys[f.SessionId]

	m.mu.Unlock()

	if decision == nil {
		return
	}

	select {
	case decision <- f.Accepted:
	default:
	}
}

func (m *Manager) stopIfIdle(timeout time.Duration) bool {
	m.mu.Lock()
	defer m.mu.Unlock()

	if len(m.sessions) > 0 || m.pending > 0 || time.Since(m.lastActivity) < timeout {
		return false
	}

	m.stopping = true
	return true
}

func (m *Manager) Input(f Frame) {
	sess := m.get(f.SessionId)
	if sess == nil {
		send(Frame{Type: "error", SessionId: f.SessionId, Message: "Session not found"})
		return
	}

	data, err := base64.StdEncoding.DecodeString(f.Data)
	if err != nil {
		send(Frame{Type: "error", SessionId: f.SessionId, Message: err.Error()})
		return
	}

	err = sess.WriteShellInput(data)
}

func (m *Manager) get(id string) *Session {
	m.mu.Lock()
	defer m.mu.Unlock()
	return m.sessions[id]
}

func (m *Manager) Resize(f Frame) {
	if s := m.get(f.SessionId); s != nil && f.Cols > 0 && f.Rows > 0 {
		s.Resize(f.Cols, f.Rows)
	}
}

func (m *Manager) Close(id string) {

	m.mu.Lock()

	cancel := m.pendingConnections[id]

	s := m.sessions[id]

	if cancel != nil {
		cancel()
	}

	m.mu.Unlock()

	if s != nil {
		s.Close()
	}
}

func (m *Manager) CloseAll() {
	m.mu.Lock()
	defer m.mu.Unlock()
	list := make([]*Session, 0, len(m.sessions))
	for _, s := range m.sessions {
		list = append(list, s)
	}

	for _, cancel := range m.pendingConnections {
		cancel()
	}

	for _, s := range m.sessions {
		s.Close()
	}
}
