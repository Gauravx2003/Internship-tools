<script setup>
import { ref, reactive, computed, onMounted } from 'vue'

import { getCredentials } from '../api/credentials'
import BaseModal from './common/BaseModal.vue'

const emit = defineEmits(['submit', 'cancel'])

const credentials = ref([])

const loading = ref(false)

const error = ref('')

const validationError = ref('')

const form = reactive({
  host: '',
  port: 22,
  authMethod: 'manual',
  username: '',
  password: '',
  credentialId: null,
})

const availableCredentials = computed(() =>
  credentials.value.filter((credential) => ['password', 'key'].includes(credential['auth.type'])),
)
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

function handleAuthMethodChange() {
  validationError.value = ''

  form.username = ''
  form.password = ''
  form.credentialId = null
}

function handleSubmit() {
  validationError.value = ''

  if (!form.host.trim()) {
    validationError.value = 'Host is required'
    return
  }

  if (!Number.isInteger(form.port) || form.port < 1 || form.port > 65535) {
    validationError.value = 'Port must be between 1 and 65535'

    return
  }

  const connection = {
    host: form.host.trim(),
    port: form.port,
  }

  let label

  if (form.authMethod === 'manual') {
    if (!form.username.trim() || !form.password) {
      validationError.value = 'Username and password are required'

      return
    }

    connection.username = form.username.trim()

    connection.password = form.password

    label = `${connection.username}@${connection.host}`
  } else {
    const credential = availableCredentials.value.find((item) => item.id === form.credentialId)

    if (!credential) {
      validationError.value = 'Select a saved credential'

      return
    }

    connection['credential.id'] = credential.id

    label = `${credential.username}@${connection.host}`
  }

  form.password = ''

  emit('submit', {
    label,
    connection,
  })
}

onMounted(loadCredentials)
</script>

<template>
  <BaseModal title="Quick Connect" @close="emit('cancel')">
    <form @submit.prevent="handleSubmit">
      <div class="form-group">
        <label for="quick-host"> Hostname / IP Address </label>

        <input id="quick-host" v-model="form.host" placeholder="192.168.1.10" required />
      </div>

      <div class="form-group">
        <label for="quick-port"> Port </label>

        <input
          id="quick-port"
          v-model.number="form.port"
          type="number"
          min="1"
          max="65535"
          required
        />
      </div>

      <div class="form-group">
        <label for="quick-auth"> Authentication </label>

        <select id="quick-auth" v-model="form.authMethod" @change="handleAuthMethodChange">
          <option value="manual">Manual Credentials</option>

          <option value="saved">Saved Credential</option>
        </select>
      </div>

      <template v-if="form.authMethod === 'manual'">
        <div class="form-group">
          <label for="quick-username"> Username </label>

          <input id="quick-username" v-model="form.username" autocomplete="off" required />
        </div>

        <div class="form-group">
          <label for="quick-password"> Password </label>

          <input
            id="quick-password"
            v-model="form.password"
            type="password"
            autocomplete="off"
            required
          />
        </div>
      </template>

      <template v-else>
        <div class="form-group">
          <label for="quick-credential"> Saved Credential </label>

          <select
            id="quick-credential"
            v-model="form.credentialId"
            :disabled="loading || !!error"
            required
          >
            <option :value="null">Select credential</option>

            <option
              v-for="credential in availableCredentials"
              :key="credential.id"
              :value="credential.id"
            >
              {{ credential.name }}
              ({{ credential.username }} -
              {{ credential['auth.type'] === 'key' ? 'SSH Key' : 'Password' }})
            </option>
          </select>

          <small v-if="loading" class="hint"> Loading credentials... </small>

          <div v-else-if="error">
            <p class="error">{{ error }}</p>

            <button type="button" class="secondary-button" @click="loadCredentials">Retry</button>
          </div>

          <small v-else-if="!availableCredentials.length" class="hint">
            No saved credentials found.
          </small>
        </div>
      </template>

      <p v-if="validationError" class="error">
        {{ validationError }}
      </p>

      <div class="modal-actions">
        <button type="button" class="secondary-button" @click="emit('cancel')">Cancel</button>

        <button
          type="submit"
          class="primary-button"
          :disabled="form.authMethod === 'saved' && (loading || !!error)"
        >
          Connect
        </button>
      </div>
    </form>
  </BaseModal>
</template>
