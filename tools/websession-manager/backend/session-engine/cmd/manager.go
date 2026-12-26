package main

import (
	"log"
	"sync"
	"time"
)

type Manager struct {
	sessions     map[string]*Session
	max          int
	pending      int
	mu           sync.Mutex
	lastActivity time.Time
	stopping     bool
}

func NewManager(max int) *Manager {
	return &Manager{sessions: make(map[string]*Session), max: max, lastActivity: time.Now()}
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

	m.pending++
	m.lastActivity = time.Now()
	m.mu.Unlock()

	s, shellStdout, err := connect(f)

	m.mu.Lock()
	m.pending--
	m.lastActivity = time.Now()
	if err == nil {
		m.sessions[f.SessionId] = s
	}
	m.mu.Unlock()

	if err != nil {
		send(Frame{Type: "error", SessionId: f.SessionId, Message: err.Error()})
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
	defer m.mu.Unlock()

	if s, ok := m.sessions[id]; ok {

		log.Println("Closing session explicitly : " + id)

		s.Close()
		send(Frame{Type: "closed", SessionId: id, Message: "Session closed"})
	}
}

func (m *Manager) CloseAll() {
	m.mu.Lock()
	defer m.mu.Unlock()
	list := make([]*Session, 0, len(m.sessions))
	for _, s := range m.sessions {
		list = append(list, s)
	}

	for _, s := range m.sessions {
		s.Close()
	}
}
