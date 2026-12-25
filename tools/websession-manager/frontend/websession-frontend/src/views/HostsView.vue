<script setup>
import { ref, onMounted } from 'vue'
import { getHosts, createHost,updateHost,deleteHost,getHost } from '../api/hosts'
import { getCredentials } from '../api/credentials'
import HostForm from "@/components/HostForm.vue";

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

async function loadHosts() {
  loading.value = true
  error.value = ''

  try {
    hosts.value = await getHosts()
  } catch (err) {
    error.value =
      err.response?.data?.error?.message ||
      'Unable to load hosts'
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
    credentialsError.value =
      err.response?.data?.error?.message ||
      'Unable to load credentials'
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
      const updatedHost = await updateHost(
        selectedHost.value.id,
        payload,
      )

      const index = hosts.value.findIndex(
        host => host.id === updatedHost.id,
      )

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
    formError.value =
      err.response?.data?.error?.message ||
      'Unable to save host'
  } finally {
    saving.value = false
  }
}

async function handleDeleteHost(host) {
  if (deletingId.value !== null || saving.value || loading.value) {
    return
  }

  const confirmed = window.confirm(
    `Are you sure you want to delete "${host.name}"?`,
  )

  if (!confirmed) {
    return
  }

  deletingId.value = host.id
  error.value = ''

  try {
    await deleteHost(host.id)

    hosts.value = hosts.value.filter(
      item => item.id !== host.id,
    )
  } catch (err) {
    error.value =
      err.response?.data?.error?.message ||
      'Unable to delete host'
  } finally {
    deletingId.value = null
  }
}

onMounted(loadHosts)
</script>

<template>
  <div class="hosts-page">
    <div class="page-heading">
      <div class="page-actions">
        <button
          class="secondary-button"
          :disabled="loading || saving || deletingId !== null"
          @click="loadHosts"
        >
          Refresh
        </button>

        <button
          class="primary-button"
          :disabled="loading || saving || deletingId !== null"
          @click="openForm()"
        >
          + Add Host
        </button>
      </div>
    </div>

    <p v-if="error" class="error">
      {{ error }}
    </p>

    <p v-if="loading">
      Loading hosts...
    </p>

    <div
      v-else-if="hosts.length === 0 && !error"
      class="empty-state"
    >
      <h3>No hosts found</h3>
      <p>Your saved hosts will appear here.</p>
    </div>

    <div v-else-if="hosts.length > 0" class="table-container">
      <table class="hosts-table">
        <!-- Keep your actual table content here -->
        <thead>
        <tr>
          <th>Name</th>
          <th>Address</th>
          <th>Port</th>
          <th>Credential</th>
          <th>Actions</th>
        </tr>
        </thead>

        <tbody>
        <tr v-for="host in hosts" :key="host.id">
          <td>{{ host.name }}</td>

          <td>{{ host.address }}</td>

          <td>{{ host.port }}</td>

          <td>
            {{ host.credential?.name || 'Not configured' }}
          </td>

          <td>
            <div class="row-actions">
              <button
                class="edit-button"
                :disabled="deletingId !== null || saving || loading"
                @click="openForm(host)"
              >
                Edit
              </button>

              <button
                class="delete-button"
                :disabled="deletingId !== null || saving || loading"
                @click="handleDeleteHost(host)"
              >
                {{
                  deletingId === host.id
                    ? 'Deleting...'
                    : 'Delete'
                }}
              </button>
            </div>
          </td>
        </tr>
        </tbody>

      </table>
    </div>

    <div v-else class="table-container">
      <table class="hosts-table">
        <thead>
        <tr>
          <th>Name</th>
          <th>Address</th>
          <th>Port</th>
          <th>Credential</th>
          <th>Actions</th>
        </tr>
        </thead>

        <tbody>
        <tr v-for="host in hosts" :key="host.id">
          <td>{{ host.name }}</td>

          <td>{{ host.address }}</td>

          <td>{{ host.port }}</td>

          <td>
            {{ host.credential?.name || 'Not configured' }}
          </td>

          <td>
            <div class="row-actions">
              <button
                class="edit-button"
                :disabled="deletingId !== null || saving || loading"
                @click="openForm(host)"
              >
                Edit
              </button>

              <button
                class="delete-button"
                :disabled="deletingId !== null || saving || loading"
                @click="handleDeleteHost(host)"
              >
                {{
                  deletingId === host.id
                    ? 'Deleting...'
                    : 'Delete'
                }}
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
.page-heading {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 24px;
}

.page-heading h1 {
  font-size: 24px;
  margin-bottom: 8px;
}

.page-heading p {
  margin: 0;
}

.secondary-button {
  padding: 9px 16px;
  background: #21262d;
  color: #e6edf3;
  border: 1px solid #30363d;
  border-radius: 6px;
}

.secondary-button:hover {
  background: #30363d;
}

.secondary-button:disabled {
  opacity: 0.5;
}

.table-container {
  overflow-x: auto;
  border: 1px solid #30363d;
  border-radius: 8px;
}

.hosts-table {
  width: 100%;
  border-collapse: collapse;
  text-align: left;
  font-size: 14px;
}

.hosts-table th {
  padding: 14px 16px;
  background: #161b22;
  color: #8b949e;
  font-weight: 500;
}

.hosts-table td {
  padding: 16px;
  border-top: 1px solid #30363d;
}

.hosts-table tbody tr:hover {
  background: #161b22;
}

.empty-state {
  padding: 60px 20px;
  text-align: center;
  border: 1px dashed #30363d;
  border-radius: 8px;
}

.error {
  color: #f85149;
}

.page-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.primary-button {
  padding: 9px 16px;
  background: #238636;
  color: #ffffff;
  border: 1px solid #2ea043;
  border-radius: 6px;
}

.primary-button:hover {
  background: #2ea043;
}

.primary-button:disabled {
  opacity: 0.5;
}

.row-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.edit-button,
.delete-button {
  padding: 6px 12px;
  background: transparent;
  border: 1px solid #30363d;
  border-radius: 5px;
  font-size: 13px;
}

.edit-button {
  color: #58a6ff;
}

.edit-button:hover {
  background: #1f3550;
  border-color: #58a6ff;
}

.delete-button {
  color: #f85149;
}

.delete-button:hover {
  background: rgba(248, 81, 73, 0.1);
  border-color: #f85149;
}

.edit-button:disabled,
.delete-button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
</style>
