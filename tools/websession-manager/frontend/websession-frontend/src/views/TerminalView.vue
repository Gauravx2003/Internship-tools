<script setup>
import { ref, computed, onActivated, onDeactivated } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { terminalStore } from '@/stores/terminal.js'

import { getHosts } from '../api/hosts'
import TerminalPane from '../components/TerminalPane.vue'
import QuickConnectForm from '@/components/QuickConnectForm.vue'
import PageHeading from '../components/common/PageHeading.vue'
import LoadingState from '../components/common/LoadingState.vue'
import ErrorMessage from '../components/common/ErrorMessage.vue'

defineOptions({
  name: 'TerminalView',
})

const hosts = ref([])

const selectedHostId = ref(null)

const loading = ref(false)

const error = ref('')

const showQuickConnect = ref(false)

const route = useRoute()

const router = useRouter()

const connectableHosts = computed(() =>
  hosts.value.filter((host) => ['password', 'key'].includes(host.credential?.['auth.type'])),
)

const selectedHost = computed(() =>
  connectableHosts.value.find((host) => host.id === selectedHostId.value),
)

const statusLabels = {
  disconnected: 'Disconnected',
  connecting: 'Connecting...',
  opening: 'Opening SSH session...',
  connected: 'Connected',
  error: 'Connection failed',
}

const {
  sessions,
  activeSessionId,
  createSession,
  activateSession,
  closeSession,
  clearSessionPassword,
  handleStatusChange,
} = terminalStore

function handleQuickConnect({ label, connection }) {
  createSession(label, connection)

  showQuickConnect.value = false
}

async function loadHosts() {
  loading.value = true
  error.value = ''

  try {
    hosts.value = await getHosts()

    if (!connectableHosts.value.some((host) => host.id === selectedHostId.value)) {
      selectedHostId.value = null
    }

    return true
  } catch (err) {
    error.value = err.response?.data?.error?.message || 'Unable to load hosts'

    return false
  } finally {
    loading.value = false
  }
}

async function handleConnectionRequest() {
  const requestedHostId = route.query.connect

  if (route.name !== 'terminal' || typeof requestedHostId !== 'string') {
    return
  }

  const host = connectableHosts.value.find((item) => String(item.id) === requestedHostId)

  const query = { ...route.query }

  delete query.connect

  await router.replace({
    name: 'terminal',
    query,
    hash: route.hash,
  })

  if (route.name !== 'terminal') {
    return
  }

  if (!host) {
    error.value = 'Host not found or valid credential unavailable'

    return
  }

  selectedHostId.value = host.id

  createSession(host.name, {
    'host.id': host.id,
  })
}

function connectHost() {
  if (!selectedHost.value) {
    return
  }

  error.value = ''

  createSession(selectedHost.value.name, {
    'host.id': selectedHost.value.id,
  })
}

async function refreshHosts() {
  const loaded = await loadHosts()

  if (loaded) {
    await handleConnectionRequest()
  }
}

onActivated(refreshHosts)

onDeactivated(() => {
  showQuickConnect.value = false
})
</script>

<template>
  <div class="terminal-page">
    <PageHeading title="Terminal" description="Connect to and manage remote SSH sessions." />

    <div class="connection-controls">
      <select v-model="selectedHostId" :disabled="loading">
        <option :value="null">Select a saved host</option>

        <option v-for="host in connectableHosts" :key="host.id" :value="host.id">
          {{ host.name }}
          ({{ host.address }}:{{ host.port }})
        </option>
      </select>

      <button class="primary-button" :disabled="loading || !selectedHost" @click="connectHost">
        + Connect
      </button>

      <button class="secondary-button" :disabled="loading" @click="refreshHosts">Refresh</button>

      <button class="secondary-button" @click="showQuickConnect = true">Quick Connect</button>
    </div>

    <ErrorMessage :message="error">
      <button class="secondary-button" :disabled="loading" @click="refreshHosts">Retry</button>
    </ErrorMessage>

    <LoadingState v-if="loading" message="Loading hosts..." />

    <p v-else-if="!connectableHosts.length && !error" class="hint">
      Associate a credential with a saved host.
    </p>

    <div class="terminal-panel">
      <div class="terminal-tabs">
        <div
          v-for="session in sessions"
          :key="session.id"
          class="terminal-tab"
          :class="{
            active: session.id === activeSessionId,
          }"
        >
          <button
            class="tab-select"
            :title="statusLabels[session.status]"
            @click="activateSession(session.id)"
          >
            <span class="status-dot" :class="session.status"></span>

            <span class="tab-name">
              {{ session.label }}
            </span>
          </button>

          <button
            class="tab-close"
            :aria-label="`Close ${session.label}`"
            @click="closeSession(session.id)"
          >
            ×
          </button>
        </div>

        <span v-if="!sessions.length" class="no-tabs"> No active sessions </span>
      </div>

      <div class="terminal-body">
        <div
          v-for="session in sessions"
          v-show="session.id === activeSessionId"
          :key="session.id"
          class="terminal-session"
        >
          <TerminalPane
            :connection="session.connection"
            :label="session.label"
            :active="session.id === activeSessionId"
            @status-change="handleStatusChange(session.id, $event)"
            @connection-sent="clearSessionPassword(session.id)"
          />
        </div>

        <div v-if="!sessions.length" class="empty-terminal">
          <p>No active terminal session</p>

          <small> Select a saved host and click Connect. </small>
        </div>
      </div>
    </div>

    <div class="session-summary">{{ sessions.length }} open terminal tab(s)</div>

    <QuickConnectForm
      v-if="showQuickConnect"
      @submit="handleQuickConnect"
      @cancel="showQuickConnect = false"
    />
  </div>
</template>

<style scoped>
.terminal-tabs {
  display: flex;
  align-items: stretch;
  flex-shrink: 0;
  min-height: 44px;
  overflow-x: auto;
  background: var(--bg-secondary);
  border-bottom: 1px solid var(--border-default);
}

.terminal-tab {
  display: flex;
  align-items: center;
  flex-shrink: 0;
  gap: 8px;
  padding: 0 10px;
  max-width: 240px;
  background: var(--bg-secondary);
  border-right: 1px solid var(--border-default);
  border-bottom: 2px solid transparent;
  color: var(--text-secondary);
}

.terminal-tab.active {
  background: var(--bg-primary);
  border-bottom-color: var(--color-primary);
  color: var(--text-primary);
}

.tab-select {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  padding: 12px 4px;
  background: transparent;
  border: none;
  color: inherit;
  cursor: pointer;
}

.tab-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
}

.tab-close {
  flex-shrink: 0;
  width: 22px;
  height: 22px;
  padding: 0;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--text-secondary);
  font-size: 18px;
  cursor: pointer;
}

.tab-close:hover {
  background: var(--bg-hover);
  color: var(--color-danger);
}

.status-dot {
  flex-shrink: 0;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--text-secondary);
}

.terminal-session {
  width: 100%;
  height: 100%;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
}

.no-tabs {
  align-self: center;
  padding: 12px 16px;
  color: var(--text-secondary);
  font-size: 13px;
}

.session-summary {
  color: var(--text-secondary);
  font-size: var(--font-size-sm);
}

.terminal-page {
  display: flex;
  flex-direction: column;
  gap: 20px;
  min-width: 0;
}

.terminal-panel {
  display: flex;
  flex-direction: column;
  height: 65vh;
  min-height: 300px;
  min-width: 0;
  overflow: hidden;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-lg);
  background: var(--bg-primary);
}

.terminal-toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 16px;
  background: var(--bg-secondary);
  border-bottom: 1px solid var(--border-default);
  color: var(--text-secondary);
  font-size: 13px;
}

.terminal-body {
  flex: 1;
  min-height: 0;
  min-width: 0;
  overflow: hidden;
}

.connection-controls {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.connection-controls select {
  flex: 1;
  min-width: 200px;
  padding: 10px 12px;
  background: var(--bg-secondary);
  color: var(--text-primary);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  outline: none;
}

.connection-controls select:focus {
  border-color: var(--border-focus);
}

select:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.status-dot.connected {
  background: var(--color-success);
}

.status-dot.connecting,
.status-dot.opening {
  background: var(--color-warning);
}

.status-dot.error {
  background: var(--color-danger);
}

.status-dot.disconnected {
  background: var(--text-secondary);
}

.host-label {
  margin-left: auto;
  color: var(--text-primary);
}

.empty-terminal {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: var(--text-secondary);
}

.empty-terminal p {
  margin: 0 0 8px;
}
</style>
