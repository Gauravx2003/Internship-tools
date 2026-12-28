package main

import (
	"context"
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
}

func NewManager(max int) *Manager {

	return &Manager{
		sessions:           make(map[string]*Session),
		max:                max,
		lastActivity:       time.Now(),
		pendingKeys:        make(map[string]chan bool),
		pendingConnections: make(map[string]context.CancelFunc),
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
		send(Frame{Type: "closed", SessionId: f.SessionId})
		return
	}

	ctx, cancel := context.WithCancel(context.Background())

	m.pendingConnections[f.SessionId] = cancel
	m.pending++
	m.lastActivity = time.Now()

	m.mu.Unlock()

	go func() {

		defer cancel()

		s, err := connect(f, func(
			hostname string,
			remote net.Addr,
			publicKey ssh.PublicKey,
		) error {
			return m.VerifyHostKey(ctx, f, publicKey)
		})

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
			send(Frame{Type: "error", SessionId: f.SessionId, Message: err.Error()})

			send(Frame{Type: "closed", SessionId: f.SessionId, Message: err.Error()})

			return
		}

		send(Frame{Type: "state", SessionId: f.SessionId, Message: "Connected"})

		s.ReadShellOutput()

		m.mu.Lock()
		delete(m.sessions, f.SessionId)
		m.lastActivity = time.Now()
		m.mu.Unlock()

		s.Close()

		send(Frame{Type: "closed", SessionId: f.SessionId, Message: "Session Closed"})
	}()
}

func (m *Manager) VerifyHostKey(ctx context.Context, f Frame, publicKey ssh.PublicKey) error {

	decision := make(chan bool, 1)

	m.mu.Lock()
	m.pendingKeys[f.SessionId] = decision
	m.mu.Unlock()

	defer func() {
		m.mu.Lock()
		delete(m.pendingKeys, f.SessionId)
		m.mu.Unlock()
	}()

	send(
		Frame{
			Type:        "host_key",
			SessionId:   f.SessionId,
			Algorithm:   publicKey.Type(),
			Host:        f.Host,
			Port:        f.Port,
			Fingerprint: ssh.FingerprintSHA256(publicKey),
		})

	select {
	case accepted := <-decision:
		if !accepted {
			return errors.New("host Key Verification failed")
		}

		return ctx.Err()

	case <-ctx.Done():
		return ctx.Err()

	case <-time.After(60 * time.Second):
		return errors.New("timeout for host key verification")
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

	//data, err := base64.StdEncoding.DecodeString(f.Data)
	err := sess.WriteShellInput([]byte(f.Data))
	if err != nil {
		send(Frame{Type: "error", SessionId: f.SessionId, Message: err.Error()})
		return
	}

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

	log.Println("Entering close method to clear session : " + id)

	m.mu.Lock()

	cancel := m.pendingConnections[id]
	s := m.sessions[id]

	m.mu.Unlock()

	if cancel != nil {
		cancel()
	}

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
