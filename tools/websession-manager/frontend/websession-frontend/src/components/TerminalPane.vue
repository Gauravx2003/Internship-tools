<script setup>
import { ref, watch, nextTick, onMounted, onBeforeUnmount, onActivated, onDeactivated } from 'vue'

import { Terminal } from '@xterm/xterm'
import { FitAddon } from '@xterm/addon-fit'

import { TerminalSocket } from '../services/terminalSocket'
import { decodeTerminalOutput } from '../utils/terminalEncoding'
import { getCurrentUser } from '../api/auth'

import '@xterm/xterm/css/xterm.css'

const props = defineProps({
  connection: {
    type: Object,
    required: true,
  },

  label: {
    type: String,
    required: true,
  },

  active: {
    type: Boolean,
    default: true,
  },
})

const emit = defineEmits(['status-change', 'connection-sent'])

const terminalContainer = ref(null)

let terminal = null
let fitAddon = null
let resizeObserver = null
let terminalSocket = null

let connected = false
let disposed = false
let failed = false
let viewActive = true

function updateStatus(status) {
  if (!disposed) {
    emit('status-change', status)
  }
}

function writeMessage(message) {
  terminal?.writeln(`\r\n${message}`)
}

function fitTerminal() {
  if (disposed || !props.active || !terminalContainer.value || !fitAddon || !viewActive) {
    return
  }

  const { clientWidth, clientHeight } = terminalContainer.value

  if (clientHeight > 0 && clientWidth > 0) {
    fitAddon.fit()
  }
}

function handleFrame(frame) {
  if (disposed) {
    return
  }

  switch (frame.type) {
    case 'state':
      if (frame.message === 'Connected') {
        connected = true

        updateStatus('connected')

        terminalSocket.resize(terminal.cols, terminal.rows)

        if (props.active && viewActive) {
          terminal.focus()
        }
      }
      break

    case 'output':
      try {
        terminal.write(decodeTerminalOutput(frame.data))
      } catch {
        writeMessage('[Error] Invalid terminal output')
      }
      break

    case 'error':
      writeMessage(`[Error] ${frame.message}`)

      if (!connected) {
        failed = true

        updateStatus('error')

        terminalSocket.disconnect()
      }
      break

    case 'closed':
      connected = false

      writeMessage(`[Disconnected] ${frame.message || 'Session closed'}`)

      updateStatus('disconnected')

      terminalSocket.disconnect()
      break
  }
}

async function connect() {
  updateStatus('connecting')

  writeMessage(`Connecting to ${props.label}...`)

  try {
    await getCurrentUser()

    if (disposed) {
      return
    }

    terminalSocket = new TerminalSocket({
      onOpen: () => {
        if (disposed) {
          return
        }

        updateStatus('opening')

        const sent = terminalSocket.openSession(props.connection, terminal.cols, terminal.rows)

        if (!sent) {
          failed = true

          writeMessage('[ERROR] Unable to send Open frame')

          updateStatus('error')

          terminalSocket.disconnect()

          return
        }

        emit('connection-sent')
      },

      onMessage: handleFrame,

      onError: (message) => {
        if (disposed) {
          return
        }

        connected = false
        failed = true

        writeMessage(`[Error] ${message}`)

        updateStatus('error')

        terminalSocket.disconnect()
      },

      onClose: () => {
        connected = false

        if (disposed) {
          return
        }

        if (!failed) {
          updateStatus('disconnected')
        }
      },
    })

    terminalSocket.connect()
  } catch (err) {
    if (disposed) {
      return
    }

    failed = true

    writeMessage(
      `[Error] ${err.response?.data?.error?.message || err.message || 'Unable to connect'}`,
    )

    updateStatus('error')
  }
}

onMounted(() => {
  terminal = new Terminal({
    cursorBlink: true,
    cursorStyle: 'block',
    fontSize: 14,
    fontFamily: 'monospace',
    scrollback: 5000,

    theme: {
      background: '#0d1117',
      foreground: '#e6edf3',
      cursor: '#58a6ff',
      selectionBackground: '#264f78',
    },
  })

  fitAddon = new FitAddon()

  terminal.loadAddon(fitAddon)

  terminal.open(terminalContainer.value)

  fitTerminal()

  terminal.onData((data) => {
    if (connected && viewActive && props.active) {
      const sent = terminalSocket?.sendInput(data)

      if (!sent) {
        writeMessage('[ERROR] Unable to send input. Payload too large or connection unavailable')
      }
    }
  })

  terminal.onResize(({ cols, rows }) => {
    if (connected) {
      terminalSocket?.resize(cols, rows)
    }
  })

  resizeObserver = new ResizeObserver(() => {
    fitTerminal()
  })

  resizeObserver.observe(terminalContainer.value)

  connect()
})

watch(
  () => props.active,
  async (active) => {
    if (!active || !viewActive) {
      return
    }

    await nextTick()

    if (disposed || !viewActive || !props.active) {
      return
    }

    fitTerminal()

    terminal?.focus()
  },
)

onActivated(async () => {
  viewActive = true

  await nextTick()

  if (disposed || !viewActive || !props.active) {
    return
  }

  fitTerminal()

  terminal?.focus()
})

onDeactivated(() => {
  viewActive = false

  terminal?.blur()
})

onBeforeUnmount(() => {
  disposed = true
  connected = false

  resizeObserver?.disconnect()

  terminalSocket?.disconnect()

  terminal?.dispose()

  resizeObserver = null
  terminalSocket = null
  terminal = null
  fitAddon = null
})
</script>

<template>
  <div ref="terminalContainer" class="terminal-container"></div>
</template>

<style scoped>
.terminal-container {
  width: 100%;
  height: 100%;
  min-width: 0;
  min-height: 0;
  padding: 12px;
  overflow: hidden;
  background: var(--bg-primary);
}
</style>
