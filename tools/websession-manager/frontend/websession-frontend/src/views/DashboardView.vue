<script setup>
import { ref, computed, onMounted } from 'vue'

import { useRouter } from 'vue-router'

import { authStore } from '../stores/auth'
import { terminalStore } from '../stores/terminal'

import { getHosts } from '../api/hosts'
import { getCredentials } from '../api/credentials'
import PageHeading from '../components/common/PageHeading.vue'
import LoadingState from '../components/common/LoadingState.vue'
import ErrorMessage from '../components/common/ErrorMessage.vue'

const router = useRouter()

const { currentUser } = authStore

const { connectedCount } = terminalStore

const hosts = ref([])

const credentials = ref([])

const loading = ref(false)

const error = ref('')

const totalHosts = computed(() => hosts.value.length)

const totalCredentials = computed(() => credentials.value.length)

const favoriteHosts = computed(() => hosts.value.filter((host) => host.favorite))

const totalFavorites = computed(() => favoriteHosts.value.length)

const recentHosts = computed(() =>
  [...hosts.value]
    .sort((a, b) => Date.parse(b['created.at']) - Date.parse(a['created.at']))
    .slice(0, 5),
)

async function loadDashboard() {
  if (loading.value) {
    return
  }

  loading.value = true

  error.value = ''

  try {
    const [hostData, credentialData] = await Promise.all([getHosts(), getCredentials()])

    hosts.value = hostData

    credentials.value = credentialData
  } catch (err) {
    error.value = err.response?.data?.error?.message || 'Unable to load dashboard'
  } finally {
    loading.value = false
  }
}

function canConnect(host) {
  return ['password', 'key'].includes(host.credential?.['auth.type'])
}

function connectHost(host) {
  if (!canConnect(host)) {
    return
  }

  router.push({
    name: 'terminal',
    query: {
      connect: String(host.id),
    },
  })
}

onMounted(loadDashboard)
</script>

<template>
  <div class="dashboard-page">
    <PageHeading
      :title="`Welcome back, ${currentUser?.username}`"
      description="Here's an overview of your SSH workspace."
    >
      <template #actions>
        <button class="secondary-button" :disabled="loading" @click="loadDashboard">Refresh</button>
      </template>
    </PageHeading>

    <ErrorMessage :message="error">
      <button class="secondary-button" :disabled="loading" @click="loadDashboard">Retry</button>
    </ErrorMessage>

    <div class="stats-grid">
      <div class="stat-card">
        <span class="stat-label">Saved Hosts</span>

        <strong class="stat-value blue">
          {{ loading || error ? '—' : totalHosts }}
        </strong>

        <RouterLink to="/hosts"> Manage hosts → </RouterLink>
      </div>

      <div class="stat-card">
        <span class="stat-label">Credentials</span>

        <strong class="stat-value purple">
          {{ loading || error ? '—' : totalCredentials }}
        </strong>

        <RouterLink to="/credentials"> Manage credentials → </RouterLink>
      </div>

      <div class="stat-card">
        <span class="stat-label">Favorite Hosts</span>

        <strong class="stat-value yellow">
          {{ loading || error ? '—' : totalFavorites }}
        </strong>

        <span class="stat-description"> Frequently accessed hosts </span>
      </div>

      <div class="stat-card">
        <span class="stat-label">Active Sessions</span>

        <strong class="stat-value green">
          {{ connectedCount }}
        </strong>

        <RouterLink to="/terminal"> Open terminal → </RouterLink>
      </div>
    </div>

    <section class="dashboard-section">
      <h2>Quick Actions</h2>

      <div class="quick-actions">
        <RouterLink to="/hosts" class="action-card">
          <strong>Manage Hosts</strong>

          <small> Create and manage saved servers </small>
        </RouterLink>

        <RouterLink to="/credentials" class="action-card">
          <strong>Manage Credentials</strong>

          <small> Manage SSH authentication </small>
        </RouterLink>

        <RouterLink to="/terminal" class="action-card">
          <strong>Open Terminal</strong>

          <small> Connect to remote servers </small>
        </RouterLink>
      </div>
    </section>

    <LoadingState v-if="loading" message="Loading dashboard..." />

    <div v-else-if="!error" class="dashboard-hosts-grid">
      <section class="dashboard-section">
        <div class="section-heading">
          <h2>Favorite Hosts</h2>

          <RouterLink to="/hosts"> View all </RouterLink>
        </div>

        <div class="host-list">
          <div v-for="host in favoriteHosts" :key="host.id" class="host-item">
            <div class="host-info">
              <strong>{{ host.name }}</strong>

              <small> {{ host.address }}:{{ host.port }} </small>
            </div>

            <button class="connect-button" :disabled="!canConnect(host)" @click="connectHost(host)">
              Connect
            </button>
          </div>

          <p v-if="!favoriteHosts.length" class="empty-message">No favorite hosts yet.</p>
        </div>
      </section>

      <section class="dashboard-section">
        <div class="section-heading">
          <h2>Recently Added Hosts</h2>

          <RouterLink to="/hosts"> View all </RouterLink>
        </div>

        <div class="host-list">
          <div v-for="host in recentHosts" :key="host.id" class="host-item">
            <div class="host-info">
              <strong>{{ host.name }}</strong>

              <small> {{ host.address }}:{{ host.port }} </small>
            </div>

            <button class="connect-button" :disabled="!canConnect(host)" @click="connectHost(host)">
              Connect
            </button>
          </div>

          <p v-if="!recentHosts.length" class="empty-message">No saved hosts yet.</p>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.dashboard-page {
  display: flex;
  flex-direction: column;
  gap: 28px;
}

.stats-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 16px;
}

.stat-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 20px;
  background: var(--bg-secondary);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-lg);
}

.stat-label {
  color: var(--text-secondary);
  font-size: var(--font-size-md);
}

.stat-value {
  font-size: 34px;
  font-weight: 600;
}

.blue {
  color: var(--color-primary);
}

.purple {
  color: var(--color-purple);
}

.yellow {
  color: var(--color-warning);
}

.green {
  color: var(--color-success);
}

.stat-description {
  font-size: var(--font-size-sm);
  color: var(--text-secondary);
}

.stat-card a,
.section-heading a {
  color: var(--color-primary);
  text-decoration: none;
  font-size: 13px;
}

.stat-card a:hover,
.section-heading a:hover {
  text-decoration: underline;
}

.dashboard-section {
  min-width: 0;
}

.dashboard-section h2 {
  margin: 0 0 16px;
  font-size: var(--font-size-lg);
}

.quick-actions {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 12px;
}

.action-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 20px;
  background: var(--bg-secondary);
  color: var(--text-primary);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-lg);
  text-decoration: none;
  transition: border-color 0.15s;
}

.action-card:hover {
  border-color: var(--border-focus);
}

.action-card small {
  color: var(--text-secondary);
  font-size: 13px;
}

.dashboard-hosts-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 320px), 1fr));
  gap: 20px;
}

.section-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.section-heading h2 {
  margin: 0;
}

.host-list {
  background: var(--bg-secondary);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-lg);
  overflow: hidden;
}

.host-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 16px;
}

.host-item + .host-item {
  border-top: 1px solid var(--border-default);
}

.host-info {
  display: flex;
  flex-direction: column;
  gap: 5px;
  min-width: 0;
  overflow-wrap: anywhere;
}

.host-info strong {
  font-size: var(--font-size-md);
  font-weight: 500;
}

.host-info small {
  font-size: var(--font-size-sm);
  color: var(--text-secondary);
}

.empty-message {
  padding: 24px;
  margin: 0;
  text-align: center;
  font-size: var(--font-size-md);
  color: var(--text-secondary);
}
</style>
