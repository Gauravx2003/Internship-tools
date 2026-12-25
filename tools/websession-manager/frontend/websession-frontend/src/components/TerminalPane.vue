<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue'

import { Terminal } from '@xterm/xterm'
import { FitAddon } from '@xterm/addon-fit'

import '@xterm/xterm/css/xterm.css'

const terminalContainer = ref(null)

let terminal = null
let fitAddon = null
let resizeObserver = null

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

  fitAddon.fit()

  terminal.writeln('WebSession Manager')
  terminal.writeln('Terminal initialized successfully.')
  terminal.writeln('')
  terminal.write('$ ')

  terminal.onData(data => {
    terminal.write(data)
  })

  resizeObserver = new ResizeObserver(() => {
    fitAddon.fit()
  })

  resizeObserver.observe(terminalContainer.value)

  terminal.focus()
})

onBeforeUnmount(() => {
  resizeObserver?.disconnect()

  terminal?.dispose()

  resizeObserver = null
  terminal = null
  fitAddon = null
})
</script>

<template>
  <div
    ref="terminalContainer"
    class="terminal-container"
  ></div>
</template>

<style scoped>
.terminal-container {
  width: 100%;
  height: 100%;
  min-width: 0;
  min-height: 0;
  padding: 12px;
  overflow: hidden;
  background: #0d1117;
}
</style>
