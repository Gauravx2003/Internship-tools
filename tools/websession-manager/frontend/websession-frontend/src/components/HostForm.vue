<script setup>
import { reactive, ref } from 'vue'
import BaseModal from './common/BaseModal.vue'

const props = defineProps({
  host: {
    type: Object,
    default: null,
  },

  credentials: {
    type: Array,
    default: () => [],
  },

  credentialsLoading: {
    type: Boolean,
    default: false,
  },

  credentialsError: {
    type: String,
    default: '',
  },

  loading: {
    type: Boolean,
    default: false,
  },

  error: {
    type: String,
    default: '',
  },
})

const emit = defineEmits(['submit', 'cancel', 'retry-credentials'])

const validationError = ref('')

const form = reactive({
  name: props.host?.name ?? '',
  address: props.host?.address ?? '',
  port: props.host?.port ?? 22,
  credentialId: props.host?.credential?.id ?? null,
  tags: props.host?.tags ?? '',
  favorite: props.host?.favorite ?? false,
})

function handleSubmit() {
  validationError.value = ''

  if (props.loading || props.credentialsLoading) {
    return
  }

  if (!form.name.trim() || !form.address.trim()) {
    validationError.value = 'Name and address are required'
    return
  }

  if (!Number.isInteger(form.port) || form.port < 1 || form.port > 65535) {
    validationError.value = 'Port must be between 1 and 65535'
    return
  }

  if (props.host?.credential && form.credentialId === null) {
    validationError.value = 'Removing an existing credential is not supported yet'
    return
  }

  const payload = {
    name: form.name.trim(),
    address: form.address.trim(),
    port: form.port,
    tags: form.tags.trim(),
    favorite: form.favorite,
  }

  if (form.credentialId !== null) {
    payload['credential.id'] = form.credentialId
  }

  emit('submit', payload)
}
</script>

<template>
  <BaseModal :title="host ? 'Edit Host' : 'Add Host'" :loading="loading" @close="emit('cancel')">
    <form @submit.prevent="handleSubmit">
      <fieldset :disabled="loading">
        <div class="form-group">
          <label for="host-name">Host Name *</label>

          <input id="host-name" v-model="form.name" placeholder="Development Server" required />
        </div>

        <div class="form-group">
          <label for="host-address">Address *</label>

          <input id="host-address" v-model="form.address" placeholder="192.168.1.10" required />
        </div>

        <div class="form-group">
          <label for="host-port">SSH Port *</label>

          <input
            id="host-port"
            v-model.number="form.port"
            type="number"
            min="1"
            max="65535"
            required
          />
        </div>

        <div class="form-group">
          <label for="host-credential"> Credential </label>

          <select
            id="host-credential"
            v-model="form.credentialId"
            :disabled="credentialsLoading || !!credentialsError"
          >
            <option :value="null" :disabled="!!host?.credential">No credential selected</option>

            <option v-for="credential in credentials" :key="credential.id" :value="credential.id">
              {{ credential.name }}
              ({{ credential.username }} - {{ credential['auth.type'] }})
            </option>
          </select>

          <small v-if="credentialsLoading" class="hint"> Loading saved credentials... </small>

          <div v-else-if="credentialsError">
            <small class="error">
              {{ credentialsError }}
            </small>

            <button type="button" class="secondary-button" @click="emit('retry-credentials')">
              Retry
            </button>
          </div>

          <small v-else-if="credentials.length === 0" class="hint">
            Create a credential from the Credentials page first.
          </small>

          <small v-else class="hint"> Select a saved credential for SSH authentication. </small>
        </div>

        <div class="form-group">
          <label for="host-tags"> Tags </label>

          <input id="host-tags" v-model="form.tags" placeholder="linux, production, database" />

          <small class="hint"> Separate multiple tags with commas. </small>
        </div>

        <label class="checkbox-label">
          <input v-model="form.favorite" type="checkbox" />

          Mark as favorite
        </label>
      </fieldset>

      <p v-if="validationError || error" class="error">
        {{ validationError || error }}
      </p>

      <div class="modal-actions">
        <button type="button" class="secondary-button" :disabled="loading" @click="emit('cancel')">
          Cancel
        </button>

        <button
          type="submit"
          class="primary-button"
          :disabled="loading || credentialsLoading || !!credentialsError"
        >
          {{ loading ? 'Saving...' : host ? 'Update Host' : 'Create Host' }}
        </button>
      </div>
    </form>
  </BaseModal>
</template>

<style scoped>
.checkbox-label {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: var(--font-size-md);
}
</style>
