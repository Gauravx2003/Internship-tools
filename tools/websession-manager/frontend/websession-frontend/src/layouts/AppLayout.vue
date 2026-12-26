<script setup>
import AppSidebar from '../components/AppSidebar.vue'
import AppHeader from '../components/AppHeader.vue'
import { onBeforeUnmount } from 'vue'

import { terminalStore } from '../stores/terminal'

onBeforeUnmount(() => {
  terminalStore.clearSessions()
})
</script>

<template>
  <div class="app-layout">
    <AppSidebar />

    <div class="app-main">
      <AppHeader />

      <main class="app-content">
        <RouterView v-slot="{ Component }">
          <KeepAlive include="TerminalView">
            <component :is="Component" />
          </KeepAlive>
        </RouterView>
      </main>
    </div>
  </div>
</template>

<style scoped>
.app-layout {
  display: flex;
  min-height: 100vh;
}

.app-main {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-width: 0;
}

.app-content {
  flex: 1;
  padding: var(--content-padding);
  overflow: auto;
}
</style>
