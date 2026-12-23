<script setup>
import { ref, reactive, computed, onMounted, onUnmounted, nextTick } from 'vue'
import { Terminal } from 'xterm'
import { FitAddon } from '@xterm/addon-fit'
import 'xterm/css/xterm.css'

import {
  authApi,
  hostsApi,
  credentialsApi,
  setOnUnauthorized,
} from '@/api/client'
import AuthView from '@/components/AuthView.vue'
import HostModal from '@/components/HostModal.vue'
import CredentialModal from '@/components/CredentialModal.vue'
import KeyGeneratorModal from '@/components/KeyGeneratorModal.vue'

// ---------------- Auth state ----------------
const authChecking = ref(true)
const currentUser = ref(null)
const loggingOut = ref(false)

// ---------------- Sidebar / Vault state ----------------
const sidebarTab = ref('connect') // 'connect' | 'hosts' | 'credentials'
const hosts = ref([])
const credentials = ref([])
const hostsLoading = ref(false)
const credentialsLoading = ref(false)
const hostSearch = ref('')
const credSearch = ref('')
const toast = ref(null) // { type: 'success' | 'error' | 'info', message: string }
let toastTimer = null

// Modals
const hostModalOpen = ref(false)
const editingHost = ref(null)
const credModalOpen = ref(false)
const editingCredential = ref(null)
const keyModalOpen = ref(false)

// ---------------- Connection Form state ----------------
const hostSource = ref('manual') // 'saved' | 'manual'
const selectedHostId = ref('')
const manualHost = ref('127.0.0.1')
const manualPort = ref(2222)

const authSource = ref('manual-cred') // 'host-linked' | 'saved-cred' | 'manual-cred'
const selectedCredentialId = ref('')
const manualUsername = ref('')
const manualPassword = ref('')
const connectError = ref('')

// ---------------- Session Tabs & Terminals ----------------
const sessions = reactive({})
const activeSessionId = ref(null)
let sessionCounter = 0
const termContainers = ref({})

// ---------------- Computed ----------------
const selectedHost = computed(() => {
  if (!selectedHostId.value) return null
  return hosts.value.find((h) => String(h.id) === String(selectedHostId.value)) || null
})

const selectedCredential = computed(() => {
  if (!selectedCredentialId.value) return null
  return (
    credentials.value.find((c) => String(c.id) === String(selectedCredentialId.value)) ||
    null
  )
})

const hostHasLinkedCredential = computed(() => {
  return hostSource.value === 'saved' && Boolean(selectedHost.value?.credential?.id)
})

const filteredHosts = computed(() => {
  const q = hostSearch.value.trim().toLowerCase()
  const list = q
    ? hosts.value.filter(
        (h) =>
          (h.name || '').toLowerCase().includes(q) ||
          (h.address || '').toLowerCase().includes(q) ||
          (h.tags || '').toLowerCase().includes(q) ||
          (h.credential?.username || '').toLowerCase().includes(q),
      )
    : hosts.value

  return [...list].sort((a, b) => Number(Boolean(b.favorite)) - Number(Boolean(a.favorite)))
})

const filteredCredentials = computed(() => {
  const q = credSearch.value.trim().toLowerCase()
  if (!q) return credentials.value
  return credentials.value.filter(
    (c) =>
      (c.name || '').toLowerCase().includes(q) ||
      (c.username || '').toLowerCase().includes(q) ||
      (c['auth.type'] || '').toLowerCase().includes(q),
  )
})

const activeSession = computed(() => {
  return activeSessionId.value ? sessions[activeSessionId.value] : null
})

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
  if (!sess) return 'badge-neutral'
  if (sess.state === 'connected') return 'badge-connected'
  if (sess.state === 'connecting') return 'badge-connecting'
  return 'badge-disconnected'
})

const sessionCount = computed(() => Object.keys(sessions).length)

// ---------------- Helpers ----------------
function showToast(message, type = 'info', duration = 3200) {
  toast.value = { message, type }
  if (toastTimer) clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = null
  }, duration)
}

function toBase64(str) {
  const bytes = new TextEncoder().encode(str)
  let binary = ''
  for (let i = 0; i < bytes.byteLength; i++) {
    binary += String.fromCharCode(bytes[i])
  }
  return window.btoa(binary)
}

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
  return `${protocol}//${loc.host}/ws/terminal/${encodeURIComponent(sessionId)}`
}

function parseTags(tagsStr) {
  if (!tagsStr) return []
  return tagsStr
    .split(',')
    .map((t) => t.trim())
    .filter(Boolean)
}

// ---------------- Auth lifecycle ----------------
async function bootstrapAuth() {
  authChecking.value = true
  try {
    const data = await authApi.me()
    if (data?.user) {
      currentUser.value = data.user
    }
  } catch {
    currentUser.value = null
  } finally {
    authChecking.value = false
  }

  // Wait for the authenticated workspace DOM to mount before creating/initializing terminals.
  if (currentUser.value) {
    await nextTick()
    await onAuthenticated(currentUser.value)
  }
}

async function onAuthenticated(user) {
  currentUser.value = user
  connectError.value = ''
  await Promise.allSettled([loadHosts(), loadCredentials()])

  if (hosts.value.length > 0 && !selectedHostId.value) {
    hostSource.value = 'saved'
    selectedHostId.value = String(hosts.value[0].id)
    syncAuthSourceForSelectedHost()
  }

  await nextTick()
  if (Object.keys(sessions).length === 0) {
    createNewSession()
  } else {
    Object.keys(sessions).forEach((sid) => {
      if (!sessions[sid].term) {
        initTerminalForSession(sid)
      }
    })
  }
}

function clearLocalSessionState() {
  Object.keys(sessions).forEach((sid) => {
    const sess = sessions[sid]
    if (sess?.ws) {
      try {
        sess.ws.close()
      } catch {
        // ignore
      }
    }
    if (sess?.term) {
      sess.term.dispose()
    }
    delete sessions[sid]
    delete termContainers.value[sid]
  })
  activeSessionId.value = null
  sessionCounter = 0
  hosts.value = []
  credentials.value = []
  selectedHostId.value = ''
  selectedCredentialId.value = ''
  manualPassword.value = ''
  connectError.value = ''
  hostModalOpen.value = false
  credModalOpen.value = false
  keyModalOpen.value = false
  sidebarTab.value = 'connect'
}

async function handleLogout() {
  loggingOut.value = true
  try {
    await authApi.logout()
  } catch {
    // Even if server logout fails, clear client state
  } finally {
    loggingOut.value = false
    clearLocalSessionState()
    currentUser.value = null
  }
}

// ---------------- Vault CRUD ----------------
async function loadHosts() {
  hostsLoading.value = true
  try {
    const data = await hostsApi.list()
    hosts.value = Array.isArray(data) ? data : []
    // Clear selection if deleted
    if (
      selectedHostId.value &&
      !hosts.value.some((h) => String(h.id) === String(selectedHostId.value))
    ) {
      selectedHostId.value = ''
      if (hostSource.value === 'saved' && hosts.value.length === 0) {
        hostSource.value = 'manual'
      }
      syncAuthSourceForSelectedHost()
    }
  } catch (err) {
    showToast(err?.message || 'Failed to load hosts.', 'error')
  } finally {
    hostsLoading.value = false
  }
}

async function loadCredentials() {
  credentialsLoading.value = true
  try {
    const data = await credentialsApi.list()
    credentials.value = Array.isArray(data) ? data : []
    if (
      selectedCredentialId.value &&
      !credentials.value.some((c) => String(c.id) === String(selectedCredentialId.value))
    ) {
      selectedCredentialId.value = ''
    }
  } catch (err) {
    showToast(err?.message || 'Failed to load credentials.', 'error')
  } finally {
    credentialsLoading.value = false
  }
}

function openCreateHost() {
  editingHost.value = null
  hostModalOpen.value = true
}

function openEditHost(host) {
  editingHost.value = host
  hostModalOpen.value = true
}

async function onHostSaved({ host, createdInlineCredential }) {
  await loadHosts()
  if (createdInlineCredential) {
    await loadCredentials()
  }
  showToast(`Saved host "${host.name}".`, 'success')
  if (!selectedHostId.value || hostSource.value === 'saved') {
    hostSource.value = 'saved'
    selectedHostId.value = String(host.id)
    syncAuthSourceForSelectedHost()
  }
}

async function toggleHostFavorite(host) {
  try {
    await hostsApi.update(host.id, { favorite: !host.favorite })
    await loadHosts()
  } catch (err) {
    showToast(err?.message || 'Could not update favorite status.', 'error')
  }
}

async function deleteHost(host) {
  if (!window.confirm(`Delete host "${host.name}" (${host.address}:${host.port})?`)) return
  try {
    await hostsApi.remove(host.id)
    showToast(`Deleted host "${host.name}".`, 'success')
    await loadHosts()
  } catch (err) {
    showToast(err?.message || 'Failed to delete host.', 'error')
  }
}

function openCreateCredential() {
  editingCredential.value = null
  credModalOpen.value = true
}

function openEditCredential(cred) {
  editingCredential.value = cred
  credModalOpen.value = true
}

async function onCredentialSaved(cred) {
  await Promise.allSettled([loadCredentials(), loadHosts()])
  showToast(`Saved credential "${cred.name}".`, 'success')
}

async function onKeyGenerated(generated) {
  await loadCredentials()
  showToast(`Generated key credential "${generated.name}".`, 'success')
}

async function deleteCredential(cred) {
  if (!window.confirm(`Delete credential "${cred.name}" (${cred.username})?`)) return
  try {
    await credentialsApi.remove(cred.id)
    showToast(`Deleted credential "${cred.name}".`, 'success')
    await Promise.allSettled([loadCredentials(), loadHosts()])
  } catch (err) {
    showToast(err?.message || 'Failed to delete credential.', 'error')
  }
}

function useCredentialForConnect(cred) {
  selectedCredentialId.value = String(cred.id)
  authSource.value = 'saved-cred'
  connectError.value = ''
  sidebarTab.value = 'connect'
}

function syncAuthSourceForSelectedHost() {
  connectError.value = ''
  if (hostSource.value === 'saved' && selectedHost.value?.credential?.id) {
    authSource.value = 'host-linked'
  } else if (credentials.value.length > 0) {
    authSource.value = 'saved-cred'
    if (!selectedCredentialId.value) {
      selectedCredentialId.value = String(credentials.value[0].id)
    }
  } else {
    authSource.value = 'manual-cred'
  }
}

function onHostSourceChange(source) {
  hostSource.value = source
  connectError.value = ''
  if (source === 'saved') {
    if (!selectedHostId.value && hosts.value.length > 0) {
      selectedHostId.value = String(hosts.value[0].id)
    }
    syncAuthSourceForSelectedHost()
  } else if (authSource.value === 'host-linked') {
    authSource.value = credentials.value.length > 0 ? 'saved-cred' : 'manual-cred'
  }
}

function onSelectedHostChange() {
  syncAuthSourceForSelectedHost()
}

// ---------------- Connection payload builder ----------------
function buildOpenRequest() {
  connectError.value = ''

  if (hostSource.value === 'saved') {
    const h = selectedHost.value
    if (!h) {
      connectError.value = 'Select a saved host to connect.'
      return null
    }

    const hostPort = Number(h.port)
    if (!Number.isInteger(hostPort) || hostPort < 1 || hostPort > 65534) {
      connectError.value = 'Host port must be between 1 and 65534.'
      return null
    }

    if (authSource.value === 'host-linked') {
      if (!h.credential?.id) {
        connectError.value = 'Selected host has no linked credential.'
        return null
      }
      return {
        label: h.name,
        target: `${h.credential.username}@${h.address}:${hostPort}`,
        payload: {
          type: 'open',
          'host.id': Number(h.id),
        },
      }
    }

    if (authSource.value === 'saved-cred') {
      const cred = selectedCredential.value
      if (!cred) {
        connectError.value = 'Select a saved credential.'
        return null
      }
      // If the host already has a linked credential, send host+port directly so
      // GatewayVerticle does not override credential.id with the host's linked one.
      const payload = h.credential?.id
        ? {
            type: 'open',
            host: h.address,
            port: hostPort,
            'credential.id': Number(cred.id),
          }
        : {
            type: 'open',
            'host.id': Number(h.id),
            'credential.id': Number(cred.id),
          }
      return {
        label: h.name,
        target: `${cred.username}@${h.address}:${hostPort}`,
        payload,
      }
    }

    // Manual username/password with saved host
    const u = manualUsername.value.trim()
    const p = manualPassword.value
    if (!u || !p) {
      connectError.value = 'Username and password are required.'
      return null
    }
    const payload = h.credential?.id
      ? { type: 'open', host: h.address, port: hostPort, username: u, password: p }
      : { type: 'open', 'host.id': Number(h.id), username: u, password: p }
    return {
      label: h.name,
      target: `${u}@${h.address}:${hostPort}`,
      payload,
    }
  }

  // Manual host + port
  const addr = manualHost.value.trim()
  const portNum = parseInt(String(manualPort.value), 10)
  if (!addr) {
    connectError.value = 'Host address is required.'
    return null
  }
  if (Number.isNaN(portNum) || portNum < 1 || portNum > 65534) {
    connectError.value = 'Port must be between 1 and 65534.'
    return null
  }

  if (authSource.value === 'saved-cred') {
    const cred = selectedCredential.value
    if (!cred) {
      connectError.value = 'Select a saved credential.'
      return null
    }
    return {
      label: `${cred.username}@${addr}`,
      target: `${cred.username}@${addr}:${portNum}`,
      payload: {
        type: 'open',
        host: addr,
        port: portNum,
        'credential.id': Number(cred.id),
      },
    }
  }

  const u = manualUsername.value.trim()
  const p = manualPassword.value
  if (!u || !p) {
    connectError.value = 'Username and password are required.'
    return null
  }
  return {
    label: `${u}@${addr}`,
    target: `${u}@${addr}:${portNum}`,
    payload: {
      type: 'open',
      host: addr,
      port: portNum,
      username: u,
      password: p,
    },
  }
}

// ---------------- Session & Terminal methods ----------------
function createNewSession(initialLabel = null) {
  sessionCounter++
  const sessId = `session-${sessionCounter}`

  sessions[sessId] = {
    id: sessId,
    label: initialLabel || sessId,
    target: '',
    state: 'new',
    ws: null,
    term: null,
    fitAddon: null,
  }

  activeSessionId.value = sessId

  nextTick(() => {
    initTerminalForSession(sessId)
  })

  return sessId
}

function setTermContainer(sid, el) {
  if (!el) return
  termContainers.value[sid] = el
  const sess = sessions[sid]
  if (sess && !sess.term) {
    initTerminalForSession(sid)
  }
}

function initTerminalForSession(sessId) {
  const container = termContainers.value[sessId]
  const sess = sessions[sessId]
  if (!container || !sess || sess.term) return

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

  // Base64-encode UTF-8 input; SessionEngineVerticle forwards data unchanged to the Go engine.
  term.onData((data) => {
    const sess = sessions[sessId]
    if (sess?.ws && sess.ws.readyState === WebSocket.OPEN && sess.state === 'connected') {
      sess.ws.send(
        JSON.stringify({
          type: 'input',
          data: toBase64(data),
        }),
      )
    }
  })

  sessions[sessId].term = term
  sessions[sessId].fitAddon = fitAddon

  term.writeln('\x1b[34m=========================================================\x1b[0m')
  term.writeln(`\x1b[36m Session ready: ${sessId}\x1b[0m`)
  term.writeln('\x1b[90m Choose a saved host or enter details on the left, then click Connect SSH.\x1b[0m')
  term.writeln('\x1b[34m=========================================================\x1b[0m\r\n')

  term.focus()
}

function switchSession(sessId) {
  activeSessionId.value = sessId
  nextTick(() => {
    const sess = sessions[sessId]
    if (sess?.fitAddon) {
      sess.fitAddon.fit()
      sendResize(sessId)
      sess.term?.focus()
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
  delete termContainers.value[sessId]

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

  sess.ws.send(
    JSON.stringify({
      type: 'resize',
      cols: sess.term.cols || 80,
      rows: sess.term.rows || 24,
    }),
  )
}

function openSessionWithRequest(sessId, openReq) {
  const sess = sessions[sessId]
  if (!sess) return
  if (sess.state === 'connected' || sess.state === 'connecting') return

  if (!sess.term) {
    initTerminalForSession(sessId)
  }

  sess.label = openReq.label
  sess.target = openReq.target
  sess.state = 'connecting'
  sess.term?.writeln(`\r\n\x1b[33mConnecting to ${openReq.target}...\x1b[0m`)

  if (sess.ws) {
    const oldWs = sess.ws
    sess.ws = null
    try {
      oldWs.close()
    } catch {
      // ignore
    }
  }

  const wsUrl = getSessionWsUrl(sessId)
  const ws = new WebSocket(wsUrl)
  sess.ws = ws

  ws.onopen = () => {
    if (sess.ws !== ws) return
    ws.send(
      JSON.stringify({
        ...openReq.payload,
        cols: sess.term?.cols || 80,
        rows: sess.term?.rows || 24,
      }),
    )
  }

  ws.onmessage = (event) => {
    if (sess.ws !== ws) return
    try {
      const msg = JSON.parse(event.data)
      handleSessionMessage(sessId, msg)
    } catch (err) {
      console.error(`[WS ${sessId}] Parse error:`, err, event.data)
    }
  }

  ws.onclose = () => {
    if (sess.ws !== ws) return
    sess.ws = null
    if (sess.state === 'connected' || sess.state === 'connecting') {
      sess.state = 'closed'
      sess.term?.writeln('\r\n\x1b[33m[SESSION CLOSED] Connection terminated.\x1b[0m\r\n')
    }
  }

  ws.onerror = () => {
    if (sess.ws !== ws) return
    sess.state = 'closed'
    sess.term?.writeln(
      '\r\n\x1b[31m[ERROR] WebSocket connection failed. Check backend or login session.\x1b[0m\r\n',
    )
  }
}

function connectCurrentSession() {
  const openReq = buildOpenRequest()
  if (!openReq) return

  let sessId = activeSessionId.value
  if (!sessId || !sessions[sessId]) {
    sessId = createNewSession(openReq.label)
    nextTick(() => {
      openSessionWithRequest(sessId, openReq)
    })
    return
  }

  openSessionWithRequest(sessId, openReq)
}

function quickConnectHost(host) {
  hostSource.value = 'saved'
  selectedHostId.value = String(host.id)
  syncAuthSourceForSelectedHost()

  if (!host.credential?.id) {
    sidebarTab.value = 'connect'
    connectError.value = 'Select a saved credential or enter username/password to connect.'
    return
  }

  const hostPort = Number(host.port)
  const openReq = {
    label: host.name,
    target: `${host.credential.username}@${host.address}:${hostPort}`,
    payload: {
      type: 'open',
      'host.id': Number(host.id),
    },
  }

  // Reuse active tab only if it hasn't been connected yet; otherwise open a fresh tab
  const current = activeSession.value
  if (current && current.state === 'new') {
    openSessionWithRequest(current.id, openReq)
  } else {
    const newId = createNewSession(openReq.label)
    nextTick(() => {
      openSessionWithRequest(newId, openReq)
    })
  }
}

function handleSessionMessage(sessId, msg) {
  const sess = sessions[sessId]
  if (!sess) return

  if (!sess.term) {
    initTerminalForSession(sessId)
  }

  switch (msg.type) {
    case 'output':
      if (msg.data && sess.term) {
        try {
          sess.term.write(fromBase64(msg.data))
        } catch (e) {
          console.error('[WS] Failed to decode base64 stdout:', e)
        }
      }
      break

    case 'state':
      sess.state = 'connected'
      sess.term?.writeln(`\r\n\x1b[32m[ENGINE] ${msg.message || 'Connected'}\x1b[0m\r\n`)
      sendResize(sessId)
      sess.term?.focus()
      break

    case 'error':
      sess.term?.writeln(`\r\n\x1b[31m[ERROR] ${msg.message || 'Unknown error'}\x1b[0m\r\n`)
      if (sess.state === 'connecting') {
        sess.state = 'closed'
        try {
          sess.ws?.close()
        } catch {
          // ignore
        }
      }
      break

    case 'closed':
      sess.state = 'closed'
      sess.term?.writeln(`\r\n\x1b[33m[SESSION CLOSED] ${msg.message || 'Session closed'}\x1b[0m\r\n`)
      break

    default:
      break
  }
}

function disconnectSession(sessId) {
  const sess = sessions[sessId]
  if (!sess) return

  if (sess.ws && (sess.ws.readyState === WebSocket.OPEN || sess.ws.readyState === WebSocket.CONNECTING)) {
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
  setOnUnauthorized(() => {
    if (currentUser.value) {
      clearLocalSessionState()
      currentUser.value = null
      showToast('Session expired. Please sign in again.', 'error')
    }
  })

  window.addEventListener('resize', handleWindowResize)
  bootstrapAuth()
})

onUnmounted(() => {
  window.removeEventListener('resize', handleWindowResize)
  if (toastTimer) clearTimeout(toastTimer)
  Object.values(sessions).forEach((sess) => {
    if (sess.ws) sess.ws.close()
  })
})
</script>

<template>
  <!-- Initial session check -->
  <div v-if="authChecking" class="boot-screen">
    <div class="spinner"></div>
    <span>Checking session...</span>
  </div>

  <!-- Login / Register Screen -->
  <AuthView v-else-if="!currentUser" @authenticated="onAuthenticated" />

  <!-- Main Workspace -->
  <div v-else class="app-layout">
    <!-- Top Header -->
    <header class="app-header">
      <div class="brand">
        <svg
          width="20"
          height="20"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <polyline points="4 17 10 11 4 5"></polyline>
          <line x1="12" y1="19" x2="20" y2="19"></line>
        </svg>
        <span>WebSession Manager</span>
      </div>

      <div class="header-actions">
        <span class="badge" :class="activeWsStatusClass">
          {{
            activeSession
              ? `${activeSession.label}: ${activeWsStatus}`
              : 'No Session'
          }}
        </span>

        <div class="user-pill">
          <span class="user-avatar">{{ currentUser.username.slice(0, 1).toUpperCase() }}</span>
          <span class="user-name">{{ currentUser.username }}</span>
        </div>

        <button
          type="button"
          class="btn btn-secondary btn-sm"
          :disabled="loggingOut"
          @click="handleLogout"
        >
          {{ loggingOut ? 'Signing out...' : 'Logout' }}
        </button>
      </div>
    </header>

    <!-- Floating toast notification -->
    <div v-if="toast" class="toast" :class="`toast-${toast.type}`">
      {{ toast.message }}
    </div>

    <div class="workspace">
      <!-- Left Sidebar -->
      <aside class="sidebar">
        <nav class="sidebar-nav" role="tablist">
          <button
            type="button"
            class="nav-tab"
            :class="{ active: sidebarTab === 'connect' }"
            @click="sidebarTab = 'connect'"
          >
            Connect
          </button>
          <button
            type="button"
            class="nav-tab"
            :class="{ active: sidebarTab === 'hosts' }"
            @click="sidebarTab = 'hosts'"
          >
            Hosts
            <span class="nav-count">{{ hosts.length }}</span>
          </button>
          <button
            type="button"
            class="nav-tab"
            :class="{ active: sidebarTab === 'credentials' }"
            @click="sidebarTab = 'credentials'"
          >
            Creds
            <span class="nav-count">{{ credentials.length }}</span>
          </button>
        </nav>

        <!-- CONNECT TAB -->
        <div v-show="sidebarTab === 'connect'" class="sidebar-scroll">
          <div class="sidebar-section">
            <div class="section-title">
              <span>Target Host</span>
              <div class="mini-switch">
                <button
                  type="button"
                  :class="{ active: hostSource === 'saved' }"
                  @click="onHostSourceChange('saved')"
                >
                  Saved
                </button>
                <button
                  type="button"
                  :class="{ active: hostSource === 'manual' }"
                  @click="onHostSourceChange('manual')"
                >
                  Manual
                </button>
              </div>
            </div>

            <div v-if="hostSource === 'saved'" class="form-group">
              <div v-if="hosts.length === 0" class="inline-empty">
                No saved hosts yet.
                <button type="button" class="link-btn" @click="openCreateHost">Create one</button>
              </div>
              <template v-else>
                <select v-model="selectedHostId" @change="onSelectedHostChange">
                  <option value="">-- Select saved host --</option>
                  <option v-for="h in hosts" :key="h.id" :value="String(h.id)">
                    {{ h.favorite ? '★ ' : '' }}{{ h.name }} ({{ h.address }}:{{ h.port }})
                  </option>
                </select>
                <div v-if="selectedHost" class="selected-meta">
                  <span>{{ selectedHost.address }}:{{ selectedHost.port }}</span>
                  <span v-if="selectedHost.credential" class="meta-cred">
                    Linked: {{ selectedHost.credential.name }}
                  </span>
                </div>
              </template>
            </div>

            <div v-else class="form-group">
              <label>Host &amp; Port</label>
              <div class="form-row">
                <input
                  v-model="manualHost"
                  type="text"
                  placeholder="127.0.0.1"
                  style="flex: 3"
                />
                <input
                  v-model.number="manualPort"
                  type="number"
                  min="1"
                  max="65534"
                  placeholder="22"
                  style="flex: 1"
                />
              </div>
            </div>
          </div>

          <div class="sidebar-section">
            <div class="section-title">
              <span>Authentication</span>
            </div>

            <div class="auth-mode-list">
              <label v-if="hostHasLinkedCredential" class="radio-card" :class="{ selected: authSource === 'host-linked' }">
                <input v-model="authSource" type="radio" value="host-linked" />
                <div>
                  <div class="radio-title">Use host's credential</div>
                  <div class="radio-sub">
                    {{ selectedHost.credential.name }} ({{ selectedHost.credential.username }})
                  </div>
                </div>
              </label>

              <label class="radio-card" :class="{ selected: authSource === 'saved-cred' }">
                <input v-model="authSource" type="radio" value="saved-cred" />
                <div>
                  <div class="radio-title">Saved credential</div>
                  <div class="radio-sub">Reuse a credential from your vault</div>
                </div>
              </label>

              <label class="radio-card" :class="{ selected: authSource === 'manual-cred' }">
                <input v-model="authSource" type="radio" value="manual-cred" />
                <div>
                  <div class="radio-title">Manual username &amp; password</div>
                  <div class="radio-sub">One-time login without saving</div>
                </div>
              </label>
            </div>

            <div v-if="authSource === 'saved-cred'" class="form-group" style="margin-top: 10px">
              <div v-if="credentials.length === 0" class="inline-empty">
                No saved credentials yet.
                <button type="button" class="link-btn" @click="openCreateCredential">
                  Create one
                </button>
              </div>
              <select v-else v-model="selectedCredentialId">
                <option value="">-- Select credential --</option>
                <option v-for="c in credentials" :key="c.id" :value="String(c.id)">
                  {{ c.name }} ({{ c.username }} &bull; {{ c['auth.type'] }})
                </option>
              </select>
            </div>

            <div v-else-if="authSource === 'manual-cred'" style="margin-top: 10px">
              <div class="form-group">
                <label>Username</label>
                <input v-model="manualUsername" type="text" placeholder="alice" />
              </div>
              <div class="form-group">
                <label>Password</label>
                <input v-model="manualPassword" type="password" placeholder="Password" />
              </div>
            </div>

            <div v-if="connectError" class="alert alert-error" style="margin-top: 10px; margin-bottom: 0">
              {{ connectError }}
            </div>

            <div class="form-actions">
              <button
                type="button"
                class="btn btn-primary btn-block"
                :disabled="activeSession?.state === 'connected' || activeSession?.state === 'connecting'"
                @click="connectCurrentSession"
              >
                Connect SSH
              </button>
              <button
                type="button"
                class="btn btn-danger"
                :disabled="!activeSession || (activeSession.state !== 'connected' && activeSession.state !== 'connecting')"
                @click="disconnectSession(activeSessionId)"
              >
                Disconnect
              </button>
            </div>
          </div>

          <div class="sidebar-section">
            <div class="section-title">
              <span>Active Sessions</span>
              <span class="pool-count">{{ sessionCount }}</span>
            </div>

            <div v-if="sessionCount === 0" class="empty-state">
              No sessions open. Click "+ New Session" to start one.
            </div>

            <div v-else class="item-list">
              <div
                v-for="(sess, sid) in sessions"
                :key="sid"
                class="item-card clickable"
                :class="{ 'card-active': sid === activeSessionId }"
                @click="switchSession(sid)"
              >
                <div class="item-header">
                  <strong class="item-title">{{ sess.label }}</strong>
                  <span
                    class="state-pill"
                    :class="`state-${sess.state}`"
                  >
                    {{ sess.state.toUpperCase() }}
                  </span>
                </div>
                <div class="item-sub mono">
                  {{ sess.target || sid }}
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- HOSTS TAB -->
        <div v-show="sidebarTab === 'hosts'" class="sidebar-scroll">
          <div class="sidebar-section vault-toolbar">
            <input
              v-model="hostSearch"
              type="text"
              placeholder="Search hosts, IP, tags..."
            />
            <button type="button" class="btn btn-primary btn-sm" @click="openCreateHost">
              + Add Host
            </button>
          </div>

          <div class="sidebar-section vault-list-wrap">
            <div v-if="hostsLoading" class="empty-state">Loading hosts...</div>
            <div v-else-if="filteredHosts.length === 0" class="empty-state">
              {{ hostSearch ? 'No hosts match your search.' : 'No hosts saved yet. Add your first SSH host.' }}
            </div>

            <div v-else class="item-list">
              <div v-for="h in filteredHosts" :key="h.id" class="item-card">
                <div class="item-header">
                  <div class="host-title-wrap">
                    <span
                      class="color-dot"
                      :style="{ backgroundColor: h.color || '#3b82f6' }"
                    ></span>
                    <strong class="item-title">{{ h.name }}</strong>
                  </div>
                  <button
                    type="button"
                    class="btn-icon star-btn"
                    :class="{ starred: h.favorite }"
                    :title="h.favorite ? 'Remove favorite' : 'Favorite'"
                    @click="toggleHostFavorite(h)"
                  >
                    {{ h.favorite ? '★' : '☆' }}
                  </button>
                </div>

                <div class="item-sub mono">{{ h.address }}:{{ h.port }}</div>

                <div class="meta-row">
                  <span v-if="h.credential" class="badge badge-neutral">
                    {{ h.credential.username }} &bull; {{ h.credential.name }}
                  </span>
                  <span v-else class="badge badge-neutral">No credential</span>

                  <span
                    v-for="tag in parseTags(h.tags)"
                    :key="tag"
                    class="tag-chip"
                  >
                    #{{ tag }}
                  </span>
                </div>

                <div class="card-actions">
                  <button
                    type="button"
                    class="btn btn-primary btn-sm"
                    style="flex: 1"
                    @click="quickConnectHost(h)"
                  >
                    Connect
                  </button>
                  <button
                    type="button"
                    class="btn btn-secondary btn-sm"
                    @click="openEditHost(h)"
                  >
                    Edit
                  </button>
                  <button
                    type="button"
                    class="btn btn-danger btn-sm"
                    @click="deleteHost(h)"
                  >
                    Del
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- CREDENTIALS TAB -->
        <div v-show="sidebarTab === 'credentials'" class="sidebar-scroll">
          <div class="sidebar-section vault-toolbar">
            <input
              v-model="credSearch"
              type="text"
              placeholder="Search credentials..."
            />
            <div class="form-row">
              <button
                type="button"
                class="btn btn-primary btn-sm"
                style="flex: 1"
                @click="openCreateCredential"
              >
                + Add Cred
              </button>
              <button
                type="button"
                class="btn btn-secondary btn-sm"
                @click="keyModalOpen = true"
              >
                Gen Key
              </button>
            </div>
          </div>

          <div class="sidebar-section vault-list-wrap">
            <div v-if="credentialsLoading" class="empty-state">Loading credentials...</div>
            <div v-else-if="filteredCredentials.length === 0" class="empty-state">
              {{
                credSearch
                  ? 'No credentials match your search.'
                  : 'No credentials saved yet. Add a password or SSH key.'
              }}
            </div>

            <div v-else class="item-list">
              <div v-for="c in filteredCredentials" :key="c.id" class="item-card">
                <div class="item-header">
                  <strong class="item-title">{{ c.name }}</strong>
                  <span
                    class="badge"
                    :class="c['auth.type'] === 'key' ? 'badge-key' : 'badge-password'"
                  >
                    {{ c['auth.type'] }}
                  </span>
                </div>

                <div class="item-sub mono">user: {{ c.username }}</div>

                <div class="card-actions">
                  <button
                    type="button"
                    class="btn btn-primary btn-sm"
                    style="flex: 1"
                    @click="useCredentialForConnect(c)"
                  >
                    Use
                  </button>
                  <button
                    type="button"
                    class="btn btn-secondary btn-sm"
                    @click="openEditCredential(c)"
                  >
                    Edit
                  </button>
                  <button
                    type="button"
                    class="btn btn-danger btn-sm"
                    @click="deleteCredential(c)"
                  >
                    Del
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>
      </aside>

      <!-- Right Main: Multi-Session Terminal -->
      <main class="terminal-main">
        <div class="tab-bar">
          <button
            v-for="(sess, sid) in sessions"
            :key="sid"
            type="button"
            class="tab"
            :class="{ active: sid === activeSessionId }"
            @click="switchSession(sid)"
          >
            <span>{{ sess.label }}</span>
            <span
              class="tab-dot"
              :class="{
                'dot-connected': sess.state === 'connected',
                'dot-connecting': sess.state === 'connecting',
                'dot-closed': sess.state === 'closed' || sess.state === 'new',
              }"
            ></span>
            <span class="tab-close" @click="closeSessionTab(sid, $event)">&times;</span>
          </button>
          <button type="button" class="btn-new-tab" @click="createNewSession()">
            + New Session
          </button>
        </div>

        <div class="terminals-viewport">
          <div
            v-for="(sess, sid) in sessions"
            :key="sid"
            :ref="(el) => setTermContainer(sid, el)"
            class="term-container"
            :class="{ active: sid === activeSessionId }"
          ></div>

          <div v-if="sessionCount === 0" class="no-session-placeholder">
            <p>No active terminal tabs.</p>
            <button type="button" class="btn btn-primary" @click="createNewSession()">
              Open New Terminal
            </button>
          </div>
        </div>
      </main>
    </div>

    <!-- Modals -->
    <HostModal
      :open="hostModalOpen"
      :host="editingHost"
      :credentials="credentials"
      @close="hostModalOpen = false"
      @saved="onHostSaved"
    />

    <CredentialModal
      :open="credModalOpen"
      :credential="editingCredential"
      @close="credModalOpen = false"
      @saved="onCredentialSaved"
    />

    <KeyGeneratorModal
      :open="keyModalOpen"
      @close="keyModalOpen = false"
      @generated="onKeyGenerated"
    />
  </div>
</template>

<style scoped>
.boot-screen {
  height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  background: var(--bg-app);
  color: var(--text-secondary);
  font-size: 0.9rem;
}

.spinner {
  width: 24px;
  height: 24px;
  border: 2px solid var(--border-strong);
  border-top-color: var(--accent);
  border-radius: 50%;
  animation: spin 0.7s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.app-layout {
  display: flex;
  flex-direction: column;
  height: 100vh;
  background-color: var(--bg-app);
  overflow: hidden;
  position: relative;
}

.app-header {
  background-color: var(--bg-panel);
  border-bottom: 1px solid var(--border);
  padding: 10px 18px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 600;
  font-size: 1rem;
  color: #60a5fa;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.user-pill {
  display: flex;
  align-items: center;
  gap: 7px;
  background: var(--bg-card);
  border: 1px solid var(--border);
  border-radius: 9999px;
  padding: 3px 10px 3px 4px;
  font-size: 0.8rem;
  color: var(--text-primary);
}

.user-avatar {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: var(--accent-soft);
  color: #60a5fa;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 0.72rem;
  font-weight: 700;
}

.toast {
  position: fixed;
  bottom: 18px;
  right: 18px;
  z-index: 1200;
  padding: 10px 14px;
  border-radius: 8px;
  font-size: 0.82rem;
  font-weight: 500;
  box-shadow: 0 12px 28px rgba(0, 0, 0, 0.45);
  border: 1px solid var(--border-strong);
  background: var(--bg-panel);
  color: var(--text-primary);
}

.toast-success {
  border-color: var(--success-border);
  background: #0f241f;
  color: #6ee7b7;
}

.toast-error {
  border-color: var(--danger-border);
  background: #2a1419;
  color: #fca5a5;
}

.workspace {
  display: flex;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.sidebar {
  width: 350px;
  min-width: 310px;
  background-color: var(--bg-panel);
  border-right: 1px solid var(--border);
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.sidebar-nav {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  border-bottom: 1px solid var(--border);
  background: rgba(0, 0, 0, 0.14);
}

.nav-tab {
  background: transparent;
  border: none;
  border-bottom: 2px solid transparent;
  color: var(--text-secondary);
  padding: 11px 8px;
  font-size: 0.8rem;
  font-weight: 500;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
}

.nav-tab:hover {
  color: var(--text-primary);
}

.nav-tab.active {
  color: #60a5fa;
  border-bottom-color: var(--accent);
  background: rgba(59, 130, 246, 0.08);
}

.nav-count {
  font-size: 0.7rem;
  padding: 1px 6px;
  border-radius: 9999px;
  background: var(--bg-card);
  color: var(--text-secondary);
}

.sidebar-scroll {
  flex: 1;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
}

.sidebar-section {
  padding: 14px 16px;
  border-bottom: 1px solid var(--border);
}

.vault-toolbar {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.vault-list-wrap {
  border-bottom: none;
  flex: 1;
}

.section-title {
  font-size: 0.74rem;
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.05em;
  color: var(--text-secondary);
  margin-bottom: 10px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.mini-switch {
  display: inline-flex;
  background: var(--bg-input);
  border: 1px solid var(--border);
  border-radius: 5px;
  padding: 2px;
}

.mini-switch button {
  background: transparent;
  border: none;
  color: var(--text-secondary);
  font-size: 0.68rem;
  font-weight: 500;
  text-transform: none;
  letter-spacing: 0;
  padding: 2px 8px;
  border-radius: 3px;
  cursor: pointer;
}

.mini-switch button.active {
  background: var(--bg-card-hover);
  color: var(--text-primary);
}

.selected-meta {
  margin-top: 6px;
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 0.74rem;
  color: var(--text-muted);
}

.meta-cred {
  color: #93c5fd;
}

.auth-mode-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.radio-card {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  padding: 8px 10px;
  border-radius: 6px;
  border: 1px solid var(--border);
  background: var(--bg-input);
  cursor: pointer;
  margin: 0;
}

.radio-card.selected {
  border-color: var(--accent);
  background: rgba(59, 130, 246, 0.09);
}

.radio-card input[type='radio'] {
  width: auto;
  margin: 2px 0 0;
  accent-color: var(--accent);
}

.radio-title {
  font-size: 0.8rem;
  font-weight: 500;
  color: var(--text-primary);
}

.radio-sub {
  font-size: 0.72rem;
  color: var(--text-muted);
  margin-top: 1px;
}

.form-actions {
  display: flex;
  gap: 8px;
  margin-top: 12px;
}

.pool-count {
  color: #60a5fa;
  font-weight: 700;
}

.inline-empty {
  font-size: 0.8rem;
  color: var(--text-muted);
  background: var(--bg-input);
  border: 1px dashed var(--border);
  border-radius: 6px;
  padding: 10px;
  text-align: center;
}

.link-btn {
  background: none;
  border: none;
  color: #60a5fa;
  font-size: 0.8rem;
  cursor: pointer;
  padding: 0;
  text-decoration: underline;
}

.empty-state {
  color: var(--text-muted);
  font-size: 0.8rem;
  text-align: center;
  padding: 20px 8px;
  line-height: 1.45;
}

.item-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.item-card {
  background: var(--bg-card);
  border: 1px solid var(--border);
  border-radius: 8px;
  padding: 10px 11px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.item-card.clickable {
  cursor: pointer;
  transition: border-color 0.15s, background-color 0.15s;
}

.item-card.clickable:hover {
  border-color: var(--border-strong);
}

.item-card.card-active {
  border-color: var(--accent);
  background: var(--bg-card-hover);
}

.item-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.host-title-wrap {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
}

.color-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.item-title {
  font-size: 0.85rem;
  color: var(--text-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.item-sub {
  font-size: 0.74rem;
  color: var(--text-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.mono {
  font-family: Menlo, Monaco, 'Courier New', monospace;
}

.star-btn {
  font-size: 0.95rem;
  color: var(--text-muted);
}

.star-btn.starred {
  color: #fbbf24;
}

.meta-row {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  align-items: center;
}

.tag-chip {
  font-size: 0.68rem;
  color: var(--text-secondary);
  background: rgba(255, 255, 255, 0.04);
  border: 1px solid var(--border);
  border-radius: 4px;
  padding: 1px 6px;
}

.card-actions {
  display: flex;
  gap: 6px;
  margin-top: 4px;
}

.state-pill {
  font-size: 0.66rem;
  font-weight: 700;
  letter-spacing: 0.03em;
}

.state-connected {
  color: var(--success);
}

.state-connecting {
  color: var(--warning);
}

.state-new,
.state-closed {
  color: var(--text-muted);
}

/* Terminal area */
.terminal-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  background-color: var(--bg-terminal);
  min-width: 0;
  overflow: hidden;
}

.tab-bar {
  background-color: var(--bg-panel);
  border-bottom: 1px solid var(--border);
  display: flex;
  align-items: center;
  padding: 0 10px;
  gap: 4px;
  overflow-x: auto;
  min-height: 38px;
}

.tab {
  padding: 8px 13px;
  font-size: 0.8rem;
  color: var(--text-secondary);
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
  color: var(--text-primary);
  border-bottom-color: var(--accent);
  background: rgba(59, 130, 246, 0.08);
}

.tab-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}

.dot-connected {
  background: var(--success);
  box-shadow: 0 0 6px var(--success);
}

.dot-connecting {
  background: var(--warning);
}

.dot-closed {
  background: var(--text-muted);
}

.tab-close {
  color: var(--text-muted);
  border-radius: 50%;
  width: 16px;
  height: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.tab-close:hover {
  color: var(--danger);
  background: var(--danger-bg);
}

.btn-new-tab {
  background: transparent;
  border: 1px dashed var(--border-strong);
  color: var(--text-secondary);
  border-radius: 4px;
  padding: 4px 10px;
  font-size: 0.74rem;
  cursor: pointer;
  margin-left: 6px;
  white-space: nowrap;
}

.btn-new-tab:hover {
  color: var(--text-primary);
  border-color: var(--accent);
}

.terminals-viewport {
  flex: 1;
  position: relative;
  overflow: hidden;
}

.term-container {
  position: absolute;
  inset: 0;
  padding: 8px 12px;
  display: none;
}

.term-container.active {
  display: block;
}

.no-session-placeholder {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  color: var(--text-muted);
  font-size: 0.9rem;
}
</style>
