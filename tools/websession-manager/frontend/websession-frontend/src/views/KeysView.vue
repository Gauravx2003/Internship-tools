<script setup>
import { ref, computed, onMounted } from 'vue'

import {
  getCredentials,
  deleteCredential,
  updateCredential,
  createCredential,
} from '../api/credentials'
import { generateKey } from '../api/keys'

import GenerateKeyForm from '../components/GenerateKeyForm.vue'
import BaseModal from '../components/common/BaseModal.vue'
import PageHeading from '../components/common/PageHeading.vue'
import EmptyState from '../components/common/EmptyState.vue'
import LoadingState from '../components/common/LoadingState.vue'
import ErrorMessage from '../components/common/ErrorMessage.vue'
import CredentialForm from '@/components/CredentialForm.vue'

const credentials = ref([])
const loading = ref(false)
const error = ref('')

const showGenerateForm = ref(false)
const generating = ref(false)
const formError = ref('')

const generatedKey = ref(null)
const copied = ref(false)
const copyError = ref('')

const deletingId = ref(null)

const showKeyForm = ref(false)
const selectedKey = ref(null)
const saving = ref(false)
const keyFormError = ref('')

const keys = computed(() =>
  credentials.value.filter((credential) => credential['auth.type'] === 'key'),
)

const busy = computed(
  () => loading.value || generating.value || saving.value || deletingId.value !== null,
)

function downloadPrivateKey() {
  const key = generatedKey.value

  if (!key?.['private.key']) {
    return
  }

  const filename = key.name.replace(/[^a-zA-Z0-9_-]/g, '_')

  const privateKey = key['private.key']

  const blob = new Blob([privateKey.endsWith('\n') ? privateKey : privateKey + '\n'], {
    type: 'application/octet-stream',
  })

  const url = URL.createObjectURL(blob)

  const link = document.createElement('a')

  link.href = url
  link.download = `${filename}.pem`

  document.body.appendChild(link)

  link.click()

  link.remove()

  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

function openKeyForm(key = null) {
  selectedKey.value = key
  keyFormError.value = ''
  showKeyForm.value = true
}

function closeKeyForm() {
  if (saving.value) {
    return
  }

  showKeyForm.value = false
  selectedKey.value = null
  keyFormError.value = ''
}

async function handleSaveKey(payload) {
  if (saving.value) {
    return
  }

  saving.value = true
  keyFormError.value = ''

  try {
    if (selectedKey.value) {
      const updatedKey = await updateCredential(selectedKey.value.id, payload)

      const index = credentials.value.findIndex((credential) => credential.id === updatedKey.id)

      if (index !== -1) {
        credentials.value[index] = updatedKey
      }
    } else {
      const createdKey = await createCredential(payload)

      credentials.value.unshift(createdKey)
    }

    showKeyForm.value = false
    selectedKey.value = null
  } catch (err) {
    keyFormError.value = err.response?.data?.error?.message || 'Unable to save SSH key'
  } finally {
    saving.value = false
  }
}

async function loadKeys() {
  loading.value = true
  error.value = ''

  try {
    credentials.value = await getCredentials()
  } catch (err) {
    error.value = err.response?.data?.error?.message || 'Unable to load SSH keys'
  } finally {
    loading.value = false
  }
}

function openGenerateForm() {
  formError.value = ''
  showGenerateForm.value = true
}

function closeGenerateForm() {
  if (generating.value) {
    return
  }

  showGenerateForm.value = false
  formError.value = ''
}

async function handleGenerateKey(payload) {
  if (generating.value) {
    return
  }

  generating.value = true
  formError.value = ''

  try {
    generatedKey.value = await generateKey(payload)

    showGenerateForm.value = false
    copied.value = false
    copyError.value = ''

    await loadKeys()
  } catch (err) {
    formError.value = err.response?.data?.error?.message || 'Unable to generate SSH key'
  } finally {
    generating.value = false
  }
}

function closeGeneratedKey() {
  generatedKey.value = null
  copied.value = false
  copyError.value = ''
}

async function copyPublicKey() {
  copied.value = false
  copyError.value = ''

  try {
    await navigator.clipboard.writeText(generatedKey.value['public.key'])

    copied.value = true
  } catch {
    copyError.value = 'Unable to copy. Please copy the public key manually.'
  }
}

async function handleDeleteKey(key) {
  if (busy.value) {
    return
  }

  const confirmed = window.confirm(`Delete "${key.name}"? This may affect linked hosts.`)

  if (!confirmed) {
    return
  }

  deletingId.value = key.id
  error.value = ''

  try {
    await deleteCredential(key.id)

    credentials.value = credentials.value.filter((credential) => credential.id !== key.id)
  } catch (err) {
    error.value = err.response?.data?.error?.message || 'Unable to delete SSH key'
  } finally {
    deletingId.value = null
  }
}

onMounted(loadKeys)
</script>

<template>
  <div class="keys-page">
    <PageHeading title="SSH Keys" description="Generate and manage SSH keys for your connections.">
      <template #actions>
        <button class="secondary-button" :disabled="busy" @click="loadKeys">Refresh</button>

        <button class="secondary-button" :disabled="busy" @click="openKeyForm()">Import Key</button>

        <button class="primary-button" :disabled="busy" @click="openGenerateForm">
          + Generate Key
        </button>
      </template>
    </PageHeading>

    <ErrorMessage :message="error">
      <button class="secondary-button" :disabled="busy" @click="loadKeys">Retry</button>
    </ErrorMessage>

    <LoadingState v-if="loading" message="Loading SSH keys..." />

    <EmptyState
      v-else-if="keys.length === 0 && !error"
      title="No SSH keys found"
      description="Generate an SSH key to connect to your remote hosts."
    >
      <button class="primary-button" :disabled="busy" @click="openGenerateForm">
        Generate Key
      </button>
    </EmptyState>

    <div v-else-if="keys.length > 0" class="table-container">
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
          <tr v-for="key in keys" :key="key.id">
            <td>{{ key.name }}</td>

            <td>{{ key.username }}</td>

            <td>
              <span class="key-badge">SSH Key</span>
            </td>

            <td>
              <div class="row-actions">
                <button class="edit-button" :disabled="busy" @click="openKeyForm(key)">Edit</button>
                <button class="delete-button" :disabled="busy" @click="handleDeleteKey(key)">
                  {{ deletingId === key.id ? 'Deleting...' : 'Delete' }}
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <CredentialForm
      v-if="showKeyForm"
      :credential="selectedKey"
      fixed-auth-type="key"
      :loading="saving"
      :error="keyFormError"
      @submit="handleSaveKey"
      @cancel="closeKeyForm"
    />

    <GenerateKeyForm
      v-if="showGenerateForm"
      :loading="generating"
      :error="formError"
      @submit="handleGenerateKey"
      @cancel="closeGenerateForm"
    />

    <BaseModal v-if="generatedKey" title="SSH Key Generated" @close="closeGeneratedKey">
      <div class="generated-key-details">
        <p class="success-message">SSH key generated and saved successfully.</p>

        <div class="form-group">
          <label>Key Name</label>
          <p>{{ generatedKey.name }}</p>
        </div>

        <div class="form-group">
          <label>Username</label>
          <p>{{ generatedKey.username }}</p>
        </div>

        <div class="form-group">
          <label>Key Type</label>
          <p>{{ generatedKey.type.toUpperCase() }}</p>
        </div>

        <div class="form-group">
          <label>Fingerprint</label>

          <p class="fingerprint">
            {{ generatedKey.fingerprint }}
          </p>
        </div>

        <div class="form-group">
          <label for="generated-public-key">Public Key</label>

          <textarea
            id="generated-public-key"
            :value="generatedKey['public.key']"
            rows="5"
            readonly
            spellcheck="false"
          ></textarea>

          <small class="hint">
            Add this public key to the remote user's ~/.ssh/authorized_keys file.
          </small>
        </div>

        <p v-if="copyError" class="error">
          {{ copyError }}
        </p>

        <div class="modal-actions">
          <button class="secondary-button" @click="copyPublicKey">
            {{ copied ? 'Copied!' : 'Copy Public Key' }}
          </button>

          <button
            class="secondary-button"
            :disabled="!generatedKey['private.key']"
            @click="downloadPrivateKey"
          >
            Download Private Key
          </button>

          <button class="primary-button" @click="closeGeneratedKey">Done</button>
        </div>
      </div>
    </BaseModal>
  </div>
</template>

<style scoped>
.key-badge {
  display: inline-block;
  padding: 4px 10px;
  border-radius: var(--radius-sm);
  font-size: var(--font-size-sm);
  background: rgba(163, 113, 247, 0.1);
  color: var(--color-purple);
}

.generated-key-details textarea {
  font-family: monospace;
  font-size: var(--font-size-sm);
  resize: vertical;
}

.fingerprint {
  font-family: monospace;
  font-size: var(--font-size-sm);
  overflow-wrap: anywhere;
}

.success-message {
  color: var(--color-success, #3fb950);
  margin-bottom: 20px;
}
</style>
