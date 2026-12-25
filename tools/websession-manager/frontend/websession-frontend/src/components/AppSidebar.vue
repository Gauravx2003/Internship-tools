<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { authStore } from '../stores/auth'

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
    error.value =
      err.response?.data?.error?.message ||
      'Unable to logout'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <aside class="sidebar">
    <div class="brand">
      WebSession Manager
    </div>

    <span class="section-label">WORKSPACE</span>

    <nav class="navigation">
      <RouterLink
        v-for="item in navigation"
        :key="item.path"
        :to="item.path"
        class="nav-link"
      >
        {{ item.name }}
      </RouterLink>
    </nav>

    <div class="sidebar-footer">
      <p v-if="error" class="error">
        {{ error }}
      </p>

      <button
        class="logout-button"
        :disabled="loading"
        @click="handleLogout"
      >
        {{ loading ? 'Logging out...' : 'Logout' }}
      </button>
    </div>
  </aside>
</template>

<style scoped>
.sidebar {
  width: 240px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  padding: 20px 16px;
  background: #161b22;
  border-right: 1px solid #30363d;
}

.brand {
  font-size: 17px;
  font-weight: 600;
  margin-bottom: 40px;
  color: #f0f6fc;
}

.section-label {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 1px;
  color: #8b949e;
  margin-bottom: 12px;
}

.navigation {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.nav-link {
  padding: 12px 14px;
  border-radius: 6px;
  color: #8b949e;
  text-decoration: none;
  font-size: 14px;
}

.nav-link:hover {
  background: #21262d;
  color: #f0f6fc;
}

.nav-link.router-link-active {
  background: #1f3550;
  color: #58a6ff;
}

.sidebar-footer {
  margin-top: auto;
  padding-top: 20px;
  border-top: 1px solid #30363d;
}

.logout-button {
  width: 100%;
  padding: 10px;
  border: 1px solid #30363d;
  border-radius: 6px;
  background: transparent;
  color: #f85149;
  cursor: pointer;
}

.logout-button:hover {
  background: #21262d;
}

.logout-button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.error {
  color: #f85149;
  font-size: 12px;
}
</style>
