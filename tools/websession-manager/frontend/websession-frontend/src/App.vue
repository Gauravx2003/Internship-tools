<script setup>
import { ref, reactive, computed, onMounted, onUnmounted, nextTick } from 'vue'
import { Terminal } from 'xterm'
import { FitAddon } from '@xterm/addon-fit'
import 'xterm/css/xterm.css'

// Connection Form state
const host = ref('127.0.0.1')
const port = ref(2222)
const username = ref('alice')
const password = ref('benchpass')

// Session Tabs & Terminals
// sessions: { [sessionId]: { id, state: 'new'|'connecting'|'connected'|'closed', ws, term, fitAddon } }
const sessions = reactive({})
const activeSessionId = ref(null)
let sessionCounter = 0
const termContainers = ref({})

// Computed active session
const activeSession = computed(() => {
  return activeSessionId.value ? sessions[activeSessionId.value] : null
})

// WebSocket status badge for active session
const activeWsStatus = computed(() => {
  const sess = activeSession.value
  if (!sess) return 'No Session'
  if (sess.state === 'connected') return 'Connected'
  if (sess.state === 'connecting') return 'Connecting...'
  if (sess.state === 'closed') return 'Closed'
  return 'Ready'
})

const activeWsStatusClass = computed(() => {
  const sess = activeSession.value
  if (!sess) return 'badge-disconnected'
  if (sess.state === 'connected') return 'badge-connected'
  if (sess.state === 'connecting') return 'badge-connecting'
  return 'badge-disconnected'
})

// Helper: UTF-8 string to Base64
function toBase64(str) {
  const bytes = new TextEncoder().encode(str)
  let binary = ''
  const len = bytes.byteLength
  for (let i = 0; i < len; i++) {
    binary += String.fromCharCode(bytes[i])
  }
  return window.btoa(binary)
}

// Helper: Base64 to UTF-8 string
function fromBase64(b64) {
  const binary = window.atob(b64)
  const bytes = new Uint8Array(binary.length)
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i)
  }
  return new TextDecoder().decode(bytes)
}

function getSessionWsUrl(sessionId) {
  const loc = window.location
  const protocol = loc.protocol === 'https:' ? 'wss:' : 'ws:'
  // When running via Vite dev server, proxy handles /ws to http://localhost:8888
  return `${protocol}//${loc.host}/ws/terminal/${encodeURIComponent(sessionId)}`
}

function createNewSession() {
  sessionCounter++
  const sessId = `session-${sessionCounter}`

  sessions[sessId] = {
    id: sessId,
    state: 'new',
    ws: null,
    term: null,
    fitAddon: null,
  }

  activeSessionId.value = sessId

  nextTick(() => {
    initTerminalForSession(sessId)
  })
}

function initTerminalForSession(sessId) {
  const container = termContainers.value[sessId]
  if (!container) return

  const term = new Terminal({
    cursorBlink: true,
    theme: {
      background: '#0b0d13',
      foreground: '#e2e8f0',
      cursor: '#38bdf8',
      selectionBackground: 'rgba(56, 189, 248, 0.3)',
      black: '#000000',
      red: '#f87171',
      green: '#4ade80',
      yellow: '#facc15',
      blue: '#60a5fa',
      magenta: '#c084fc',
      cyan: '#38bdf8',
      white: '#f8fafc',
    },
    fontSize: 14,
    fontFamily: 'Menlo, Monaco, "Courier New", monospace',
  })

  const fitAddon = new FitAddon()
  term.loadAddon(fitAddon)
  term.open(container)
  fitAddon.fit()

  // User input handler: base64-encoded to Session Engine
  term.onData((data) => {
    const sess = sessions[sessId]
    if (sess?.ws && sess.ws.readyState === WebSocket.OPEN && sess.state === 'connected') {
      sess.ws.send(JSON.stringify({
        type: 'input',
        data: toBase64(data),
      }))
    }
  })

  sessions[sessId].term = term
  sessions[sessId].fitAddon = fitAddon

  term.writeln('\x1b[34m=========================================================\x1b[0m')
  term.writeln(`\x1b[36m Session created: ${sessId}\x1b[0m`)
  term.writeln('\x1b[90m Click "Connect SSH" on the left panel to establish connection.\x1b[0m')
  term.writeln('\x1b[34m=========================================================\x1b[0m\r\n')

  sendResize(sessId)
  term.focus()
}

function switchSession(sessId) {
  activeSessionId.value = sessId
  nextTick(() => {
    const sess = sessions[sessId]
    if (sess?.fitAddon) {
      sess.fitAddon.fit()
      sendResize(sessId)
      sess.term.focus()
    }
  })
}

function closeSessionTab(sessId, evt) {
  if (evt) evt.stopPropagation()
  disconnectSession(sessId)

  const sess = sessions[sessId]
  if (sess?.term) {
    sess.term.dispose()
  }
  delete sessions[sessId]

  const remaining = Object.keys(sessions)
  if (remaining.length > 0) {
    switchSession(remaining[0])
  } else {
    activeSessionId.value = null
  }
}

function sendResize(sessId) {
  const sess = sessions[sessId]
  if (!sess?.term || !sess?.ws || sess.ws.readyState !== WebSocket.OPEN) return

  sess.ws.send(JSON.stringify({
    type: 'resize',
    cols: sess.term.cols || 80,
    rows: sess.term.rows || 24,
  }))
}

function connectCurrentSession() {
  if (!activeSessionId.value) return
  const sessId = activeSessionId.value
  const sess = sessions[sessId]
  if (!sess) return

  if (sess.state === 'connected' || sess.state === 'connecting') return

  sess.state = 'connecting'
  sess.term?.writeln(`\r\n\x1b[33mConnecting to ${username.value}@${host.value}:${port.value}...\x1b[0m`)

  // Close existing socket if any
  if (sess.ws) {
    try {
      sess.ws.close()
    } catch (e) {
      // ignore
    }
    sess.ws = null
  }

  const wsUrl = getSessionWsUrl(sessId)
  const ws = new WebSocket(wsUrl)
  sess.ws = ws

  ws.onopen = () => {
    console.log(`[WS] Connected for ${sessId}, sending open frame...`)
    ws.send(JSON.stringify({
      type: 'open',
      host: host.value.trim(),
      port: parseInt(port.value, 10) || 22,
      username: username.value.trim(),
      password: password.value,
      cols: sess.term?.cols || 80,
      rows: sess.term?.rows || 24,
    }))
  }

  ws.onmessage = (event) => {
    try {
      const msg = JSON.parse(event.data)
      handleSessionMessage(sessId, msg)
    } catch (err) {
      console.error(`[WS ${sessId}] Parse error:`, err, event.data)
    }
  }

  ws.onclose = () => {
    console.log(`[WS ${sessId}] Disconnected`)
    if (sess.state === 'connected' || sess.state === 'connecting') {
      sess.state = 'closed'
      sess.term?.writeln('\r\n\x1b[33m[SESSION CLOSED] Connection terminated.\x1b[0m\r\n')
    }
  }

  ws.onerror = (err) => {
    console.error(`[WS ${sessId}] Socket error:`, err)
    sess.state = 'closed'
    sess.term?.writeln('\r\n\x1b[31m[ERROR] WebSocket connection failed.\x1b[0m\r\n')
  }
}

function handleSessionMessage(sessId, msg) {
  const sess = sessions[sessId]
  if (!sess || !sess.term) return

  switch (msg.type) {
    case 'output':
      if (msg.data) {
        try {
          const decoded = fromBase64(msg.data)
          sess.term.write(decoded)
        } catch (e) {
          console.error('[WS] Failed to decode base64 stdout:', e)
        }
      }
      break

    case 'state':
      sess.state = 'connected'
      sess.term.writeln(`\r\n\x1b[32m[ENGINE] ${msg.message || 'Connected'}\x1b[0m\r\n`)
      sendResize(sessId)
      break

    case 'error':
      sess.term.writeln(`\r\n\x1b[31m[ERROR] ${msg.message || 'Unknown error'}\x1b[0m\r\n`)
      break

    case 'closed':
      sess.state = 'closed'
      sess.term.writeln(`\r\n\x1b[33m[SESSION CLOSED] ${msg.message || 'Session closed'}\x1b[0m\r\n`)
      break

    default:
      console.log(`[WS ${sessId}] Received unhandled message type:`, msg)
  }
}

function disconnectSession(sessId) {
  const sess = sessions[sessId]
  if (!sess) return

  if (sess.ws && sess.ws.readyState === WebSocket.OPEN) {
    sess.ws.close()
  }
  sess.state = 'closed'
}

function handleWindowResize() {
  if (activeSessionId.value && sessions[activeSessionId.value]?.fitAddon) {
    sessions[activeSessionId.value].fitAddon.fit()
    sendResize(activeSessionId.value)
  }
}

onMounted(() => {
  createNewSession()
  window.addEventListener('resize', handleWindowResize)
})

onUnmounted(() => {
  window.removeEventListener('resize', handleWindowResize)
  // Close all open WebSockets
  Object.values(sessions).forEach(sess => {
    if (sess.ws) sess.ws.close()
  })
})
</script>

<template>
  <div class="app-layout">
    <!-- Top Header -->
    <header class="app-header">
      <div class="brand">
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <polyline points="4 17 10 11 4 5"></polyline>
          <line x1="12" y1="19" x2="20" y2="19"></line>
        </svg>
        WebSession Manager &bull; Terminal Test Console
      </div>
      <div class="header-actions">
        <span class="badge" :class="activeWsStatusClass">
          {{ activeSessionId ? `${activeSessionId}: ${activeWsStatus}` : 'No Session' }}
        </span>
      </div>
    </header>

    <div class="workspace">
      <!-- Left Sidebar: SSH Connection Menu & Session Overview -->
      <aside class="sidebar">
        <div class="sidebar-section">
          <div class="section-title">SSH Remote Connection</div>

          <div class="form-group">
            <label>Host & Port</label>
            <div class="form-row">
              <input v-model="host" type="text" placeholder="127.0.0.1" style="flex: 3;" />
              <input v-model="port" type="number" placeholder="2222" style="flex: 1;" />
            </div>
          </div>

          <div class="form-group">
            <label>Username</label>
            <input v-model="username" type="text" placeholder="alice" />
          </div>

          <div class="form-group">
            <label>Password</label>
            <input v-model="password" type="password" placeholder="Password" />
          </div>

          <div class="form-actions">
            <button
              class="btn btn-primary"
              :disabled="!activeSession || activeSession.state === 'connected' || activeSession.state === 'connecting'"
              @click="connectCurrentSession"
            >
              Connect SSH
            </button>
            <button
              class="btn btn-danger"
              :disabled="!activeSession || (activeSession.state !== 'connected' && activeSession.state !== 'connecting')"
              @click="disconnectSession(activeSessionId)"
            >
              Disconnect
            </button>
          </div>
        </div>

        <!-- Active Sessions Monitor -->
        <div class="sidebar-section pool-section">
          <div class="section-title">
            <span>Active Sessions</span>
            <span class="pool-count">{{ Object.keys(sessions).length }} Sessions</span>
          </div>

          <div v-if="Object.keys(sessions).length === 0" class="empty-pool">
            No sessions open. Click "+ New Session" to create one!
          </div>

          <div v-else class="proc-list">
            <div
              v-for="(sess, sid) in sessions"
              :key="sid"
              class="proc-card"
              :class="{ 'card-active': sid === activeSessionId }"
              @click="switchSession(sid)"
            >
              <div class="proc-header">
                <span class="proc-pid"><strong>{{ sid }}</strong></span>
                <span
                  class="proc-slots"
                  :style="{
                    color: sess.state === 'connected' ? '#10b981' : (sess.state === 'connecting' ? '#f59e0b' : '#94a3b8')
                  }"
                >
                  {{ sess.state.toUpperCase() }}
                </span>
              </div>
              <div class="proc-endpoint">
                ws://localhost:8888/ws/terminal/{{ sid }}
              </div>
            </div>
          </div>
        </div>
      </aside>

      <!-- Right Main: Terminal with Multi-Session Tabs -->
      <main class="terminal-main">
        <div class="tab-bar">
          <button
            v-for="(sess, sid) in sessions"
            :key="sid"
            class="tab"
            :class="{ active: sid === activeSessionId }"
            @click="switchSession(sid)"
          >
            <span>{{ sid }}</span>
            <span
              class="tab-dot"
              :class="{
                'dot-connected': sess.state === 'connected',
                'dot-connecting': sess.state === 'connecting',
                'dot-closed': sess.state === 'closed' || sess.state === 'new'
              }"
            ></span>
            <span class="tab-close" @click="closeSessionTab(sid, $event)">&times;</span>
          </button>
          <button class="btn-new-tab" @click="createNewSession">+ New Session</button>
        </div>

        <div class="terminals-viewport">
          <div
            v-for="(sess, sid) in sessions"
            :key="sid"
            :ref="el => { if (el) termContainers[sid] = el }"
            class="term-container"
            :class="{ active: sid === activeSessionId }"
          ></div>
        </div>
      </main>
    </div>
  </div>
</template>

<style scoped>
.app-layout {
  display: flex;
  flex-direction: column;
  height: 100vh;
  background-color: #12151c;
  color: #e2e8f0;
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
  overflow: hidden;
}

.app-header {
  background-color: #1a1e28;
  border-bottom: 1px solid #31384c;
  padding: 10px 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 600;
  font-size: 1.05rem;
  color: #60a5fa;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.badge {
  padding: 3px 10px;
  border-radius: 9999px;
  font-size: 0.75rem;
  font-weight: 500;
}
.badge-disconnected { background: rgba(239, 68, 68, 0.2); color: #f87171; border: 1px solid rgba(239, 68, 68, 0.4); }
.badge-connecting { background: rgba(245, 158, 11, 0.2); color: #fbbf24; border: 1px solid rgba(245, 158, 11, 0.4); }
.badge-connected { background: rgba(16, 185, 129, 0.2); color: #34d399; border: 1px solid rgba(16, 185, 129, 0.4); }

.workspace {
  display: flex;
  flex: 1;
  overflow: hidden;
}

.sidebar {
  width: 340px;
  min-width: 300px;
  background-color: #1a1e28;
  border-right: 1px solid #31384c;
  display: flex;
  flex-direction: column;
  overflow-y: auto;
}

.sidebar-section {
  padding: 16px;
  border-bottom: 1px solid #31384c;
}

.pool-section {
  flex: 1;
}

.section-title {
  font-size: 0.8rem;
  text-transform: uppercase;
  letter-spacing: 0.05em;
  color: #94a3b8;
  margin-bottom: 12px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.pool-count {
  color: #60a5fa;
  font-weight: bold;
}

.form-group {
  margin-bottom: 12px;
}

.form-row {
  display: flex;
  gap: 8px;
}

label {
  display: block;
  font-size: 0.8rem;
  color: #94a3b8;
  margin-bottom: 4px;
}

input, select, textarea {
  width: 100%;
  background-color: #222736;
  border: 1px solid #31384c;
  color: #e2e8f0;
  padding: 8px 10px;
  border-radius: 6px;
  font-size: 0.85rem;
  outline: none;
  box-sizing: border-box;
}

input:focus, select:focus, textarea:focus {
  border-color: #3b82f6;
}

.form-actions {
  display: flex;
  gap: 8px;
  margin-top: 14px;
}

.btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 8px 14px;
  font-size: 0.85rem;
  font-weight: 500;
  border-radius: 6px;
  border: none;
  cursor: pointer;
  transition: all 0.15s;
}

.btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.btn-primary { background-color: #3b82f6; color: white; width: 100%; }
.btn-primary:hover:not(:disabled) { background-color: #2563eb; }
.btn-danger { background-color: rgba(239, 68, 68, 0.2); color: #f87171; border: 1px solid rgba(239, 68, 68, 0.4); width: 100%; }
.btn-danger:hover:not(:disabled) { background-color: rgba(239, 68, 68, 0.3); }

.empty-pool {
  color: #64748b;
  font-size: 0.8rem;
  text-align: center;
  padding: 24px 8px;
  line-height: 1.4;
}

.proc-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.proc-card {
  background: #222736;
  border: 1px solid #31384c;
  border-radius: 6px;
  padding: 10px;
  font-size: 0.8rem;
  cursor: pointer;
  transition: border-color 0.15s;
}

.proc-card:hover {
  border-color: #475569;
}

.proc-card.card-active {
  border-color: #3b82f6;
  background: #262c3e;
}

.proc-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: 600;
  margin-bottom: 4px;
}

.proc-pid strong {
  color: #60a5fa;
}

.proc-endpoint {
  color: #64748b;
  font-size: 0.72rem;
  font-family: monospace;
}

.terminal-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  background-color: #0b0d13;
  overflow: hidden;
}

.tab-bar {
  background-color: #1a1e28;
  border-bottom: 1px solid #31384c;
  display: flex;
  align-items: center;
  padding: 0 10px;
  gap: 4px;
  overflow-x: auto;
}

.tab {
  padding: 8px 14px;
  font-size: 0.8rem;
  color: #94a3b8;
  background: transparent;
  border: none;
  border-bottom: 2px solid transparent;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 8px;
  white-space: nowrap;
}

.tab.active {
  color: #e2e8f0;
  border-bottom-color: #3b82f6;
  background: rgba(59, 130, 246, 0.08);
}

.tab-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}
.dot-connected { background: #34d399; box-shadow: 0 0 6px #34d399; }
.dot-connecting { background: #fbbf24; }
.dot-closed { background: #64748b; }

.tab-close {
  color: #64748b;
  border-radius: 50%;
  width: 16px;
  height: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.tab-close:hover {
  color: #f87171;
  background: rgba(239, 68, 68, 0.2);
}

.btn-new-tab {
  background: transparent;
  border: 1px dashed #31384c;
  color: #94a3b8;
  border-radius: 4px;
  padding: 4px 10px;
  font-size: 0.75rem;
  cursor: pointer;
  margin-left: 6px;
}
.btn-new-tab:hover {
  color: #e2e8f0;
  border-color: #3b82f6;
}

.terminals-viewport {
  flex: 1;
  position: relative;
  overflow: hidden;
}

.term-container {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  padding: 8px 12px;
  display: none;
}

.term-container.active {
  display: block;
}
</style>
