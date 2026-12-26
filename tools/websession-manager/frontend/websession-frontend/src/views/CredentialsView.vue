<script setup>
import { ref, onMounted } from 'vue'

import {
  getCredentials,
  createCredential,
  updateCredential,
  deleteCredential,
} from '../api/credentials'

import CredentialForm from '../components/CredentialForm.vue'
import PageHeading from '../components/common/PageHeading.vue'
import EmptyState from '../components/common/EmptyState.vue'
import LoadingState from '../components/common/LoadingState.vue'
import ErrorMessage from '../components/common/ErrorMessage.vue'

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
    error.value = err.response?.data?.error?.message || 'Unable to load credentials'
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
      const updatedCredential = await updateCredential(selectedCredential.value.id, payload)

      const index = credentials.value.findIndex((item) => item.id === updatedCredential.id)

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
    formError.value = err.response?.data?.error?.message || 'Unable to save credential'
  } finally {
    saving.value = false
  }
}

async function handleDeleteCredential(credential) {
  if (deletingId.value !== null || saving.value || loading.value) {
    return
  }

  const confirmed = window.confirm(`Delete "${credential.name}"? This may affect linked hosts.`)

  if (!confirmed) {
    return
  }

  deletingId.value = credential.id
  error.value = ''

  try {
    await deleteCredential(credential.id)

    credentials.value = credentials.value.filter((item) => item.id !== credential.id)
  } catch (err) {
    error.value = err.response?.data?.error?.message || 'Unable to delete credential'
  } finally {
    deletingId.value = null
  }
}

onMounted(loadCredentials)
</script>

<template>
  <div class="credentials-page">
    <PageHeading
      title="Saved Credentials"
      description="Manage authentication credentials for SSH connections."
    >
      <template #actions>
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
      </template>
    </PageHeading>

    <ErrorMessage :message="error">
      <button class="secondary-button" :disabled="loading" @click="loadCredentials">Retry</button>
    </ErrorMessage>

    <LoadingState v-if="loading" message="Loading credentials..." />

    <EmptyState
      v-else-if="credentials.length === 0 && !error"
      title="No credentials found"
      description="Your saved credentials will appear here."
    >
      <button class="primary-button" @click="openForm()">Add Credential</button>
    </EmptyState>

    <div v-else-if="credentials.length > 0" class="table-container">
      <table class="data-table">
        <thead>
          <tr>
            <th>Name</th>
            <th>Username</th>
            <th>Authentication Type</th>
            <th>Actions</th>
          </tr>
        </thead>

        <tbody>
          <tr v-for="credential in credentials" :key="credential.id">
            <td>{{ credential.name }}</td>

            <td>{{ credential.username }}</td>

            <td>
              <span class="auth-type" :class="credential['auth.type']">
                {{ credential['auth.type'] === 'key' ? 'SSH Key' : 'Password' }}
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
                  {{ deletingId === credential.id ? 'Deleting...' : 'Delete' }}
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
.auth-type {
  display: inline-block;
  padding: 4px 10px;
  border-radius: var(--radius-sm);
  font-size: var(--font-size-sm);
}

.auth-type.password {
  background: rgba(88, 166, 255, 0.1);
  color: var(--color-primary);
}

.auth-type.key {
  background: rgba(163, 113, 247, 0.1);
  color: var(--color-purple);
}
</style>
