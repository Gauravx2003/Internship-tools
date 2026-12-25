<script setup>
import { reactive, ref } from 'vue'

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

const emit = defineEmits([
  'submit',
  'cancel',
  'retry-credentials',
])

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

  if (
    !Number.isInteger(form.port) ||
    form.port < 1 ||
    form.port > 65535
  ) {
    validationError.value = 'Port must be between 1 and 65535'
    return
  }

  if (props.host?.credential && form.credentialId === null) {
    validationError.value =
      'Removing an existing credential is not supported yet'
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
  <div class="modal-overlay">
    <div
      class="modal"
      role="dialog"
      aria-modal="true"
      aria-labelledby="host-form-title"
    >
      <div class="modal-header">
        <h2 id="host-form-title">
          {{ host ? 'Edit Host' : 'Add Host' }}
        </h2>

        <button
          type="button"
          class="close-button"
          :disabled="loading"
          @click="emit('cancel')"
        >
          &times;
        </button>
      </div>

      <form @submit.prevent="handleSubmit">
        <fieldset :disabled="loading">
          <div class="form-group">
            <label for="host-name">Host Name *</label>

            <input
              id="host-name"
              v-model="form.name"
              placeholder="Development Server"
              required
            />
          </div>

          <div class="form-group">
            <label for="host-address">Address *</label>

            <input
              id="host-address"
              v-model="form.address"
              placeholder="192.168.1.10"
              required
            />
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
            <label for="host-credential">
              Credential
            </label>

            <select
              id="host-credential"
              v-model="form.credentialId"
              :disabled="credentialsLoading || !!credentialsError"
            >
              <option
                :value="null"
                :disabled="!!host?.credential"
              >
                No credential selected
              </option>

              <option
                v-for="credential in credentials"
                :key="credential.id"
                :value="credential.id"
              >
                {{ credential.name }}
                ({{ credential.username }} -
                {{ credential['auth.type'] }})
              </option>
            </select>

            <small v-if="credentialsLoading" class="hint">
              Loading saved credentials...
            </small>

            <div v-else-if="credentialsError">
              <small class="error">
                {{ credentialsError }}
              </small>

              <button
                type="button"
                class="secondary-button"
                @click="emit('retry-credentials')"
              >
                Retry
              </button>
            </div>

            <small
              v-else-if="credentials.length === 0"
              class="hint"
            >
              Create a credential from the Credentials page first.
            </small>

            <small v-else class="hint">
              Select a saved credential for SSH authentication.
            </small>
          </div>

          <div class="form-group">
            <label for="host-tags">Tags</label>

            <input
              id="host-tags"
              v-model="form.tags"
              placeholder="development, linux"
            />
          </div>

          <label class="checkbox-label">
            <input
              v-model="form.favorite"
              type="checkbox"
            />

            Mark as favorite
          </label>
        </fieldset>

        <p v-if="validationError || error" class="error">
          {{ validationError || error }}
        </p>

        <div class="modal-actions">
          <button
            type="button"
            class="secondary-button"
            :disabled="loading"
            @click="emit('cancel')"
          >
            Cancel
          </button>

          <button
            type="submit"
            class="primary-button"
            :disabled="loading || credentialsLoading || !!credentialsError"
          >
            {{
              loading
                ? 'Saving...'
                : host
                  ? 'Update Host'
                  : 'Create Host'
            }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>

<style scoped>
.modal-overlay {
  position: fixed;
  inset: 0;
  z-index: 1000;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  background: rgba(0, 0, 0, 0.65);
}

.modal {
  width: 100%;
  max-width: 460px;
  max-height: 90vh;
  overflow-y: auto;
  padding: 24px;
  background: #161b22;
  border: 1px solid #30363d;
  border-radius: 10px;
}

.modal-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 24px;
}

.modal-header h2 {
  margin: 0;
  font-size: 20px;
}

.close-button {
  background: transparent;
  border: none;
  color: #8b949e;
  font-size: 24px;
}

fieldset {
  border: none;
  padding: 0;
  margin: 0;
  min-width: 0;
}

.form-group input,
.form-group select {
  width: 100%;
  padding: 10px 12px;
  background: #0d1117;
  color: #e6edf3;
  border: 1px solid #30363d;
  border-radius: 6px;
  outline: none;
}

.form-group label {
  font-size: 14px;
  font-weight: 500;
}

.form-group input {
  width: 100%;
  padding: 10px 12px;
  background: #0d1117;
  color: #e6edf3;
  border: 1px solid #30363d;
  border-radius: 6px;
  outline: none;
}

.form-group input:focus,
.form-group select:focus {
  border-color: #58a6ff;
}

.checkbox-label {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
}

.hint {
  color: #8b949e;
  font-size: 12px;
}

.form-group select:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.modal-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 24px;
  padding-top: 20px;
  border-top: 1px solid #30363d;
}

.primary-button,
.secondary-button {
  padding: 9px 16px;
  border-radius: 6px;
  color: #e6edf3;
}

.primary-button {
  background: #238636;
  border: 1px solid #2ea043;
}

.secondary-button {
  background: #21262d;
  border: 1px solid #30363d;
}

button:disabled {
  opacity: 0.5;
}

.error {
  color: #f85149;
  font-size: 13px;
}
</style>
