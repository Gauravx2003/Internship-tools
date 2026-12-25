<script setup>
import { ref, onMounted } from 'vue'

import {
  getCredentials,
  createCredential,
  updateCredential,
  deleteCredential,
} from '../api/credentials'

import CredentialForm from '../components/CredentialForm.vue'

const credentials = ref([])
const loading = ref(false)
const error = ref('')

const showForm = ref(false)
const selectedCredential = ref(null)
const saving = ref(false)
const formError = ref('')

const deletingId = ref(null)

async function loadCredentials() {
  loading.value = true
  error.value = ''

  try {
    credentials.value = await getCredentials()
  } catch (err) {
    error.value =
      err.response?.data?.error?.message ||
      'Unable to load credentials'
  } finally {
    loading.value = false
  }
}

function openForm(credential = null) {
  selectedCredential.value = credential
  formError.value = ''
  showForm.value = true
}

function closeForm() {
  if (saving.value) {
    return
  }

  showForm.value = false
  selectedCredential.value = null
  formError.value = ''
}

async function handleSaveCredential(payload) {
  if (saving.value) {
    return
  }

  saving.value = true
  formError.value = ''

  try {
    if (selectedCredential.value) {
      const updatedCredential = await updateCredential(
        selectedCredential.value.id,
        payload,
      )

      const index = credentials.value.findIndex(
        item => item.id === updatedCredential.id,
      )

      if (index !== -1) {
        credentials.value[index] = updatedCredential
      }
    } else {
      const createdCredential = await createCredential(payload)

      credentials.value.unshift(createdCredential)
    }

    showForm.value = false
    selectedCredential.value = null
  } catch (err) {
    formError.value =
      err.response?.data?.error?.message ||
      'Unable to save credential'
  } finally {
    saving.value = false
  }
}

async function handleDeleteCredential(credential) {
  if (deletingId.value !== null || saving.value || loading.value) {
    return
  }

  const confirmed = window.confirm(
    `Delete "${credential.name}"? This may affect linked hosts.`,
  )

  if (!confirmed) {
    return
  }

  deletingId.value = credential.id
  error.value = ''

  try {
    await deleteCredential(credential.id)

    credentials.value = credentials.value.filter(
      item => item.id !== credential.id,
    )
  } catch (err) {
    error.value =
      err.response?.data?.error?.message ||
      'Unable to delete credential'
  } finally {
    deletingId.value = null
  }
}

onMounted(loadCredentials)
</script>

<template>
  <div class="credentials-page">
    <div class="page-heading">
      <div>
        <h1>Saved Credentials</h1>
        <p>Manage authentication credentials for SSH connections.</p>
      </div>

      <div class="page-actions">
        <button
          class="secondary-button"
          :disabled="loading || saving || deletingId !== null"
          @click="loadCredentials"
        >
          Refresh
        </button>

        <button
          class="primary-button"
          :disabled="loading || saving || deletingId !== null"
          @click="openForm()"
        >
          + Add Credential
        </button>
      </div>
    </div>

    <p v-if="error" class="error">
      {{ error }}
    </p>

    <p v-if="loading">
      Loading credentials...
    </p>

    <div
      v-else-if="credentials.length === 0 && !error"
      class="empty-state"
    >
      <h3>No credentials found</h3>
      <p>Your saved credentials will appear here.</p>
    </div>

    <div
      v-else-if="credentials.length > 0"
      class="table-container"
    >
      <table class="credentials-table">
        <thead>
        <tr>
          <th>Name</th>
          <th>Username</th>
          <th>Authentication Type</th>
          <th>Actions</th>
        </tr>
        </thead>

        <tbody>
        <tr
          v-for="credential in credentials"
          :key="credential.id"
        >
          <td>{{ credential.name }}</td>

          <td>{{ credential.username }}</td>

          <td>
              <span
                class="auth-type"
                :class="credential['auth.type']"
              >
                {{
                  credential['auth.type'] === 'key'
                    ? 'SSH Key'
                    : 'Password'
                }}
              </span>
          </td>

          <td>
            <div class="row-actions">
              <button
                class="edit-button"
                :disabled="loading || saving || deletingId !== null"
                @click="openForm(credential)"
              >
                Edit
              </button>

              <button
                class="delete-button"
                :disabled="loading || saving || deletingId !== null"
                @click="handleDeleteCredential(credential)"
              >
                {{
                  deletingId === credential.id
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

    <CredentialForm
      v-if="showForm"
      :credential="selectedCredential"
      :loading="saving"
      :error="formError"
      @submit="handleSaveCredential"
      @cancel="closeForm"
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


.table-container {
  overflow-x: auto;
  border: 1px solid #30363d;
  border-radius: 8px;
}

.credentials-table {
  width: 100%;
  border-collapse: collapse;
  text-align: left;
  font-size: 14px;
}

.credentials-table th {
  padding: 14px 16px;
  background: #161b22;
  color: #8b949e;
  font-weight: 500;
}

.credentials-table td {
  padding: 16px;
  border-top: 1px solid #30363d;
}

.credentials-table tbody tr:hover {
  background: #161b22;
}

.auth-type {
  display: inline-block;
  padding: 4px 10px;
  border-radius: 5px;
  font-size: 12px;
}

.auth-type.password {
  background: rgba(88, 166, 255, 0.1);
  color: #58a6ff;
}

.auth-type.key {
  background: rgba(163, 113, 247, 0.1);
  color: #a371f7;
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
</style>
