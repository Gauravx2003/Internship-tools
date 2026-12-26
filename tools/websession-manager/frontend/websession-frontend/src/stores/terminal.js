import { ref, computed } from 'vue'

const sessions = ref([])

const activeSessionId = ref(null)

const connectedCount = computed(
  () => sessions.value.filter((session) => session.status === 'connected').length,
)

const sessionCount = computed(() => sessions.value.length)

function createSession(label, connection) {
  const session = {
    id: crypto.randomUUID(),

    label,

    connection: { ...connection },

    status: 'connecting',
  }

  sessions.value.push(session)

  activeSessionId.value = session.id
}

function activateSession(sessionId) {
  if (sessions.value.some((session) => session.id === sessionId)) {
    activeSessionId.value = sessionId
  }
}

function closeSession(sessionId) {
  const index = sessions.value.findIndex((session) => session.id === sessionId)

  if (index === -1) {
    return
  }

  sessions.value.splice(index, 1)

  if (activeSessionId.value === sessionId) {
    const nextSession = sessions.value[index] || sessions.value[index - 1]

    activeSessionId.value = nextSession?.id ?? null
  }
}

function clearSessionPassword(sessionId) {
  const session = sessions.value.find((item) => item.id === sessionId)

  if (session) {
    delete session.connection.password
  }
}

function handleStatusChange(sessionId, status) {
  const session = sessions.value.find((item) => item.id === sessionId)

  if (!session) {
    return
  }

  session.status = status

  if (status === 'disconnected' || status === 'error') {
    clearSessionPassword(sessionId)
  }
}

function clearSessions() {
  sessions.value = []

  activeSessionId.value = null
}

export const terminalStore = {
  sessions,
  activeSessionId,
  connectedCount,
  sessionCount,
  createSession,
  activateSession,
  closeSession,
  clearSessionPassword,
  handleStatusChange,
  clearSessions,
}
