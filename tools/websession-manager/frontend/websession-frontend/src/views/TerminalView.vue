<script setup>
import TerminalPane from '../components/TerminalPane.vue'
</script>

<template>
  <div class="terminal-page">
    <div class="page-heading">
      <div>
        <h1>Terminal</h1>
        <p>Connect to and manage remote SSH sessions.</p>
      </div>
    </div>

    <div class="terminal-panel">
      <div class="terminal-toolbar">
        <span class="status-dot"></span>

        <span>Local Terminal Preview</span>
      </div>

      <div class="terminal-body">
        <TerminalPane />
      </div>
    </div>
  </div>
</template>

<style scoped>
.terminal-page {
  display: flex;
  flex-direction: column;
  gap: 20px;
  min-width: 0;
}

.page-heading h1 {
  font-size: 24px;
  margin: 0 0 8px;
}

.page-heading p {
  margin: 0;
}

.terminal-panel {
  display: flex;
  flex-direction: column;
  height: 65vh;
  min-height: 300px;
  min-width: 0;
  overflow: hidden;
  border: 1px solid #30363d;
  border-radius: 8px;
  background: #0d1117;
}

.terminal-toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 16px;
  background: #161b22;
  border-bottom: 1px solid #30363d;
  color: #8b949e;
  font-size: 13px;
}

.status-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #8b949e;
}

.terminal-body {
  flex: 1;
  min-height: 0;
  min-width: 0;
  overflow: hidden;
}
</style>
