package main

import (
	"context"
	"errors"
	"log/slog"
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
		slog.Warn("Rejected session open because engine is stopping", "sessionId", f.SessionId)
		send(Frame{Type: "error", SessionId: f.SessionId, Message: "Engine is stopped try again"})
		send(Frame{Type: "closed", SessionId: f.SessionId, Message: "Session engine is stopped"})
		return
	}

	if _, ok := m.sessions[f.SessionId]; ok {
		m.mu.Unlock()
		slog.Warn("Rejected duplicate session open", "sessionId", f.SessionId)
		send(Frame{Type: "error", SessionId: f.SessionId, Message: "Session already exists"})
		return
	}

	if len(m.sessions)+m.pending >= m.max {
		active, pending, limit := len(m.sessions), m.pending, m.max
		m.mu.Unlock()
		slog.Warn("Rejected session open: capacity reached", "sessionId", f.SessionId, "activeSessions", active, "pendingSessions", pending, "maxSessions", limit)
		send(Frame{Type: "error", SessionId: f.SessionId, Message: "Too many sessions"})
		send(Frame{Type: "closed", SessionId: f.SessionId})
		return
	}

	ctx, cancel := context.WithCancel(context.Background())

	m.pendingConnections[f.SessionId] = cancel
	m.pending++
	m.lastActivity = time.Now()

	m.mu.Unlock()
	slog.Info("SSH connection attempt started", "sessionId", f.SessionId)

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
		activeSessions := len(m.sessions)

		m.mu.Unlock()

		if err != nil {
			slog.Warn("SSH session connection failed", "sessionId", f.SessionId, "error", err)
			send(Frame{Type: "error", SessionId: f.SessionId, Message: err.Error()})

			send(Frame{Type: "closed", SessionId: f.SessionId, Message: err.Error()})

			return
		}

		slog.Info("SSH session connected", "sessionId", f.SessionId, "activeSessions", activeSessions)
		send(Frame{Type: "state", SessionId: f.SessionId, Message: "Connected"})

		s.ReadShellOutput()

		m.mu.Lock()
		delete(m.sessions, f.SessionId)
		m.lastActivity = time.Now()
		m.mu.Unlock()

		s.Close()

		slog.Info("SSH session ended", "sessionId", f.SessionId)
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
			slog.Warn("SSH host key rejected", "sessionId", f.SessionId)
			return errors.New("host Key Verification failed")
		}

		slog.Info("SSH host key accepted", "sessionId", f.SessionId, "algorithm", publicKey.Type())
		return ctx.Err()

	case <-ctx.Done():
		return ctx.Err()

	case <-time.After(10 * time.Second):
		slog.Warn("SSH host key verification timed out", "sessionId", f.SessionId)
		return errors.New("timeout for host key verification")
	}
}

func (m *Manager) HandleHostKeyReply(f Frame) {
	m.mu.Lock()
	decision := m.pendingKeys[f.SessionId]
	m.mu.Unlock()

	if decision == nil {
		slog.Debug("Ignoring host key reply with no pending verification", "sessionId", f.SessionId)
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
		slog.Warn("Failed writing terminal input to SSH session", "sessionId", f.SessionId, "error", err)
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
		if err := s.Resize(f.Cols, f.Rows); err != nil {
			slog.Warn("Failed resizing SSH terminal", "sessionId", f.SessionId, "error", err)
		}
	}
}

func (m *Manager) Close(id string) {

	slog.Info("SSH session close requested", "sessionId", id)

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
