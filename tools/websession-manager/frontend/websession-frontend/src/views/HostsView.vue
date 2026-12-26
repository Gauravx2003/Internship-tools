<script setup>
import { ref, onMounted, computed } from 'vue'
import { getHosts, createHost, updateHost, deleteHost, getHost } from '../api/hosts'
import { getCredentials } from '../api/credentials'
import HostForm from '@/components/HostForm.vue'
import PageHeading from '../components/common/PageHeading.vue'
import EmptyState from '../components/common/EmptyState.vue'
import LoadingState from '../components/common/LoadingState.vue'
import ErrorMessage from '../components/common/ErrorMessage.vue'
import { useRouter } from 'vue-router'

const hosts = ref([])
const loading = ref(false)
const error = ref('')
const showForm = ref(false)

const saving = ref(false)

const formError = ref('')

const selectedHost = ref(null)

const deletingId = ref(null)

const credentials = ref([])

const credentialsLoading = ref(false)

const credentialsError = ref('')

const searchQuery = ref('')

const favoritesOnly = ref(false)

const selectedTag = ref('')

const sortBy = ref('newest')

const updatingFavoriteIds = ref(new Set())

const router = useRouter()

function parseTags(tags) {
  return [
    ...new Set(
      (tags ?? '')
        .split(',')
        .map((tag) => tag.trim())
        .filter(Boolean),
    ),
  ]
}

const availableTags = computed(() => {
  const tags = hosts.value.flatMap((host) => parseTags(host.tags))

  return [...new Set(tags)].sort((a, b) => a.localeCompare(b))
})

const filteredHosts = computed(() => {
  const query = searchQuery.value.trim().toLowerCase()

  let result = [...hosts.value]

  if (query) {
    result = result.filter((host) => {
      const searchableFields = [
        host.name,
        host.address,
        host.port,
        host.tags,
        host.credential?.name,
        host.credential?.username,
      ]

      return searchableFields.some((value) =>
        String(value ?? '')
          .toLowerCase()
          .includes(query),
      )
    })
  }

  if (favoritesOnly.value) {
    result = result.filter((host) => host.favorite)
  }

  if (selectedTag.value) {
    result = result.filter((host) => parseTags(host.tags).includes(selectedTag.value))
  }

  switch (sortBy.value) {
    case 'name-asc':
      result.sort((a, b) => a.name.localeCompare(b.name))
      break

    case 'name-desc':
      result.sort((a, b) => b.name.localeCompare(a.name))
      break

    case 'favorites':
      result.sort((a, b) => Number(b.favorite) - Number(a.favorite) || a.name.localeCompare(b.name))
      break

    case 'oldest':
      result.sort((a, b) => Date.parse(a['created.at']) - Date.parse(b['created.at']))
      break

    case 'newest':
    default:
      result.sort((a, b) => Date.parse(b['created.at']) - Date.parse(a['created.at']))
      break
  }

  return result
})

function resetFilters() {
  searchQuery.value = ''

  favoritesOnly.value = false

  selectedTag.value = ''

  sortBy.value = 'newest'
}

async function toggleFavorite(host) {
  if (
    updatingFavoriteIds.value.has(host.id) ||
    saving.value ||
    deletingId.value !== null ||
    loading.value
  ) {
    return
  }

  updatingFavoriteIds.value.add(host.id)

  error.value = ''

  try {
    const updatedHost = await updateHost(host.id, {
      favorite: !host.favorite,
    })

    const index = hosts.value.findIndex((item) => item.id === host.id)

    if (index !== -1) {
      hosts.value[index] = updatedHost
    }
  } catch (err) {
    error.value = err.response?.data?.error?.message || 'Unable to update favorite'
  } finally {
    updatingFavoriteIds.value.delete(host.id)
  }
}

function canConnect(host) {
  return host.credential?.['auth.type'] === 'password'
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

async function loadHosts() {
  loading.value = true
  error.value = ''

  try {
    hosts.value = await getHosts()
  } catch (err) {
    error.value = err.response?.data?.error?.message || 'Unable to load hosts'
  } finally {
    loading.value = false
  }
}

async function loadCredentials() {
  credentialsLoading.value = true
  credentialsError.value = ''
  credentials.value = []

  try {
    credentials.value = await getCredentials()
  } catch (err) {
    credentialsError.value = err.response?.data?.error?.message || 'Unable to load credentials'
  } finally {
    credentialsLoading.value = false
  }
}

function openForm(host = null) {
  selectedHost.value = host
  formError.value = ''
  showForm.value = true

  loadCredentials()
}

function closeForm() {
  if (saving.value) {
    return
  }

  showForm.value = false
  selectedHost.value = null
  formError.value = ''
}

async function handleSaveHost(payload) {
  if (saving.value) {
    return
  }

  saving.value = true
  formError.value = ''

  try {
    if (selectedHost.value) {
      const updatedHost = await updateHost(selectedHost.value.id, payload)

      const index = hosts.value.findIndex((host) => host.id === updatedHost.id)

      if (index !== -1) {
        hosts.value[index] = updatedHost
      }
    } else {
      const createdHost = await createHost(payload)

      hosts.value.unshift(createdHost)
    }

    showForm.value = false
    selectedHost.value = null
  } catch (err) {
    formError.value = err.response?.data?.error?.message || 'Unable to save host'
  } finally {
    saving.value = false
  }
}

async function handleDeleteHost(host) {
  if (deletingId.value !== null || saving.value || loading.value) {
    return
  }

  const confirmed = window.confirm(`Are you sure you want to delete "${host.name}"?`)

  if (!confirmed) {
    return
  }

  deletingId.value = host.id
  error.value = ''

  try {
    await deleteHost(host.id)

    hosts.value = hosts.value.filter((item) => item.id !== host.id)
  } catch (err) {
    error.value = err.response?.data?.error?.message || 'Unable to delete host'
  } finally {
    deletingId.value = null
  }
}

onMounted(loadHosts)
</script>

<template>
  <div class="hosts-page">
    <PageHeading title="Hosts" description="Manage your saved SSH hosts.">
      <template #actions>
        <button
          class="secondary-button"
          :disabled="loading || saving || deletingId !== null || updatingFavoriteIds.size > 0"
          @click="loadHosts"
        >
          Refresh
        </button>

        <button
          class="primary-button"
          :disabled="loading || saving || deletingId !== null || updatingFavoriteIds.size > 0"
          @click="openForm()"
        >
          + Add Host
        </button>
      </template>
    </PageHeading>

    <div class="filter-bar">
      <input
        v-model="searchQuery"
        class="search-input"
        type="search"
        placeholder="Search hosts, addresses, tags..."
        aria-label="Search hosts"
      />

      <button
        class="filter-button"
        :class="{ active: favoritesOnly }"
        :aria-pressed="favoritesOnly"
        @click="favoritesOnly = !favoritesOnly"
      >
        ★ Favorites
      </button>

      <select v-model="selectedTag" class="filter-select" aria-label="Filter by tag">
        <option value="">All Tags</option>

        <option v-for="tag in availableTags" :key="tag" :value="tag">
          {{ tag }}
        </option>
      </select>

      <select v-model="sortBy" class="filter-select" aria-label="Sort hosts">
        <option value="newest">Newest First</option>
        <option value="oldest">Oldest First</option>
        <option value="name-asc">Name (A-Z)</option>
        <option value="name-desc">Name (Z-A)</option>
        <option value="favorites">Favorites First</option>
      </select>

      <button class="secondary-button" @click="resetFilters">Reset</button>
    </div>

    <p v-if="!loading" class="result-count">
      Showing {{ filteredHosts.length }} of {{ hosts.length }} hosts
    </p>

    <ErrorMessage :message="error">
      <button class="secondary-button" :disabled="loading" @click="loadHosts">Retry</button>
    </ErrorMessage>

    <LoadingState v-if="loading" message="Loading hosts..." />

    <EmptyState
      v-else-if="!hosts.length && !error"
      title="No saved hosts"
      description="Create your first host to get started."
    >
      <button class="primary-button" @click="openForm()">Add Host</button>
    </EmptyState>

    <EmptyState
      v-else-if="hosts.length && !filteredHosts.length"
      title="No matching hosts"
      description="Try changing your search or filters."
    >
      <button class="secondary-button" @click="resetFilters">Reset Filters</button>
    </EmptyState>

    <div v-else-if="filteredHosts.length" class="table-container">
      <table class="data-table">
        <thead>
          <tr>
            <th>Favorite</th>
            <th>Name</th>
            <th>Address</th>
            <th>Port</th>
            <th>Credential</th>
            <th>Tags</th>
            <th>Actions</th>
          </tr>
        </thead>

        <tbody>
          <tr v-for="host in filteredHosts" :key="host.id">
            <td>
              <button
                class="favorite-button"
                :class="{ favorited: host.favorite }"
                :disabled="
                  updatingFavoriteIds.has(host.id) || loading || saving || deletingId !== null
                "
                :aria-pressed="host.favorite"
                :aria-label="host.favorite ? 'Remove from favorites' : 'Add to favorites'"
                @click="toggleFavorite(host)"
              >
                {{ host.favorite ? '★' : '☆' }}
              </button>
            </td>

            <td>{{ host.name }}</td>

            <td>{{ host.address }}</td>

            <td>{{ host.port }}</td>

            <td>
              {{ host.credential?.name || 'Not configured' }}
            </td>

            <td>
              <div class="host-tags">
                <span v-for="tag in parseTags(host.tags)" :key="tag" class="host-tag">
                  {{ tag }}
                </span>

                <span v-if="!parseTags(host.tags).length" class="muted-text"> — </span>
              </div>
            </td>

            <td>
              <div class="row-actions">
                <button
                  class="connect-button"
                  :disabled="
                    !canConnect(host) ||
                    loading ||
                    saving ||
                    deletingId !== null ||
                    updatingFavoriteIds.size > 0
                  "
                  :title="
                    canConnect(host) ? 'Connect to host' : 'A password credential is required'
                  "
                  @click="connectHost(host)"
                >
                  Connect
                </button>

                <button
                  class="edit-button"
                  :disabled="
                    deletingId !== null || saving || loading || updatingFavoriteIds.size > 0
                  "
                  @click="openForm(host)"
                >
                  Edit
                </button>

                <button
                  class="delete-button"
                  :disabled="
                    deletingId !== null || saving || loading || updatingFavoriteIds.size > 0
                  "
                  @click="handleDeleteHost(host)"
                >
                  {{ deletingId === host.id ? 'Deleting...' : 'Delete' }}
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <HostForm
      v-if="showForm"
      :host="selectedHost"
      :credentials="credentials"
      :credentials-loading="credentialsLoading"
      :credentials-error="credentialsError"
      :loading="saving"
      :error="formError"
      @submit="handleSaveHost"
      @cancel="closeForm"
      @retry-credentials="loadCredentials"
    />
  </div>
</template>

<style scoped>
.filter-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 16px;
}

.search-input {
  flex: 1;
  min-width: 220px;
  padding: 10px 12px;
  background: var(--bg-primary);
  color: var(--text-primary);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  outline: none;
}

.search-input:focus {
  border-color: var(--border-focus);
}

.filter-select {
  padding: 10px 12px;
  background: var(--bg-secondary);
  color: var(--text-primary);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  outline: none;
}

.filter-select:focus {
  border-color: var(--border-focus);
}

.filter-button {
  padding: 10px 14px;
  background: var(--bg-tertiary);
  color: var(--text-secondary);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  cursor: pointer;
}

.filter-button:hover {
  background: var(--bg-hover);
}

.filter-button.active {
  color: var(--color-warning);
  border-color: var(--color-warning);
  background: rgba(227, 179, 65, 0.1);
}

.result-count {
  margin: 0 0 12px;
  font-size: 13px;
  color: var(--text-secondary);
}

.favorite-button {
  padding: 4px 8px;
  background: transparent;
  border: none;
  color: var(--text-secondary);
  font-size: 22px;
  cursor: pointer;
}

.favorite-button:hover:not(:disabled),
.favorite-button.favorited {
  color: var(--color-warning);
}

.favorite-button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.host-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.host-tag {
  padding: 4px 8px;
  background: var(--bg-tertiary);
  color: var(--text-secondary);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-sm);
  font-size: var(--font-size-sm);
  white-space: nowrap;
}
</style>
