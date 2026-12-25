<script setup>
import { reactive, ref, computed } from 'vue'

const props = defineProps({
  credential: {
    type: Object,
    default: null,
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

const emit = defineEmits(['submit', 'cancel'])

const validationError = ref('')

const form = reactive({
  name: props.credential?.name ?? '',
  username: props.credential?.username ?? '',
  authType: props.credential?.['auth.type'] ?? 'password',
  secret: '',
})

const secretRequired = computed(() => {
  return (
    !props.credential ||
    form.authType !== props.credential['auth.type']
  )
})

function handleSubmit() {
  validationError.value = ''

  if (!form.name.trim() || !form.username.trim()) {
    validationError.value = 'Name and username are required'
    return
  }

  if (secretRequired.value && !form.secret.trim()) {
    validationError.value = 'Secret is required'
    return
  }

  if (form.secret && !form.secret.trim()) {
    validationError.value = 'Secret cannot be blank'
    return
  }

  const payload = {
    name: form.name.trim(),
    username: form.username.trim(),
    'auth.type': form.authType,
  }

  if (form.secret !== '') {
    payload.secret = form.secret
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
      aria-labelledby="credential-form-title"
    >
      <div class="modal-header">
        <h2 id="credential-form-title">
          {{ credential ? 'Edit Credential' : 'Add Credential' }}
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
            <label for="credential-name">
              Credential Name *
            </label>

            <input
              id="credential-name"
              v-model="form.name"
              placeholder="Ubuntu Credential"
              required
            />
          </div>

          <div class="form-group">
            <label for="credential-username">
              SSH Username *
            </label>

            <input
              id="credential-username"
              v-model="form.username"
              placeholder="ubuntu"
              required
            />
          </div>

          <div class="form-group">
            <label for="auth-type">
              Authentication Type
            </label>

            <select
              id="auth-type"
              v-model="form.authType"
              @change="form.secret = ''"
            >
              <option value="password">Password</option>
              <option value="key">SSH Private Key</option>
            </select>
          </div>

          <div class="form-group">
            <label for="credential-secret">
              {{
                form.authType === 'password'
                  ? 'Password'
                  : 'SSH Private Key'
              }}
              {{ secretRequired ? '*' : '' }}
            </label>

            <input
              v-if="form.authType === 'password'"
              id="credential-secret"
              v-model="form.secret"
              type="password"
              autocomplete="new-password"
              :required="secretRequired"
            />

            <textarea
              v-else
              id="credential-secret"
              v-model="form.secret"
              rows="8"
              spellcheck="false"
              autocomplete="off"
              placeholder="-----BEGIN OPENSSH PRIVATE KEY-----"
              :required="secretRequired"
            ></textarea>

            <small v-if="!secretRequired" class="hint">
              Leave empty to retain the existing secret.
            </small>
          </div>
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
            :disabled="loading"
          >
            {{
              loading
                ? 'Saving...'
                : credential
                  ? 'Update Credential'
                  : 'Create Credential'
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

.form-group {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 18px;
}

.form-group label {
  font-size: 14px;
  font-weight: 500;
}

.form-group input,
.form-group select,
.form-group textarea {
  width: 100%;
  padding: 10px 12px;
  background: #0d1117;
  color: #e6edf3;
  border: 1px solid #30363d;
  border-radius: 6px;
  outline: none;
}

.form-group input:focus,
.form-group select:focus,
.form-group textarea:focus {
  border-color: #58a6ff;
}

.checkbox-label {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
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

.form-group textarea {
  resize: vertical;
  font-family: monospace;
  font-size: 12px;
}

.hint {
  color: #8b949e;
  font-size: 12px;
}
</style>
