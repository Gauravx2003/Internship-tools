<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { authStore } from '../stores/auth'

import { terminalStore } from '../stores/terminal'

const { connectedCount } = terminalStore

const router = useRouter()

const loading = ref(false)
const error = ref('')

const navigation = [
  { name: 'Dashboard', path: '/dashboard' },
  { name: 'Hosts', path: '/hosts' },
  { name: 'Credentials', path: '/credentials' },
  { name: 'SSH Keys', path: '/keys' },
  { name: 'Terminal', path: '/terminal' },
]

async function handleLogout() {
  error.value = ''
  loading.value = true

  try {
    await authStore.logout()
    await router.replace('/login')
  } catch (err) {
    error.value = err.response?.data?.error?.message || 'Unable to logout'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <aside class="sidebar">
    <div class="brand">WebSession Manager</div>

    <span class="section-label">WORKSPACE</span>

    <nav class="navigation">
      <RouterLink v-for="item in navigation" :key="item.path" :to="item.path" class="nav-link">
        <span>{{ item.name }}</span>

        <span v-if="item.path === '/terminal' && connectedCount > 0" class="session-count">
          {{ connectedCount }}
        </span>
      </RouterLink>
    </nav>

    <div class="sidebar-footer">
      <p v-if="error" class="error">
        {{ error }}
      </p>

      <button class="logout-button" :disabled="loading" @click="handleLogout">
        {{ loading ? 'Logging out...' : 'Logout' }}
      </button>
    </div>
  </aside>
</template>

<style scoped>
.sidebar {
  width: var(--sidebar-width);
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  padding: 20px 16px;
  background: var(--bg-secondary);
  border-right: 1px solid var(--border-default);
}

.brand {
  font-size: 17px;
  font-weight: 600;
  margin-bottom: 40px;
  color: var(--text-primary);
}

.section-label {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 1px;
  color: var(--text-secondary);
  margin-bottom: 12px;
}

.navigation {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.nav-link {
  display: flex;
  align-items: center;
  padding: 12px 14px;
  border-radius: var(--radius-md);
  color: var(--text-secondary);
  text-decoration: none;
  font-size: var(--font-size-md);
}

.nav-link:hover {
  background: var(--bg-tertiary);
  color: var(--text-primary);
}

.nav-link.router-link-active {
  background: #1f3550;
  color: var(--color-primary);
}

.sidebar-footer {
  margin-top: auto;
  padding-top: 20px;
  border-top: 1px solid var(--border-default);
}

.logout-button {
  width: 100%;
  padding: 10px;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: transparent;
  color: var(--color-danger);
  cursor: pointer;
}

.logout-button:hover {
  background: var(--bg-tertiary);
}

.logout-button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.error {
  font-size: var(--font-size-sm);
}

.session-count {
  margin-left: auto;
  padding: 2px 8px;
  background: var(--button-primary);
  color: var(--text-white);
  border-radius: 12px;
  font-size: 11px;
  font-weight: 600;
}
</style>
