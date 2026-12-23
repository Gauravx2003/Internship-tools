<script setup>
import { ref, computed, watch } from 'vue'
import { credentialsApi } from '@/api/client'

const props = defineProps({
  open: { type: Boolean, default: false },
  credential: { type: Object, default: null }, // null = create, object = edit
})

const emit = defineEmits(['close', 'saved'])

const isEditing = computed(() => Boolean(props.credential?.id))

const name = ref('')
const username = ref('')
const authType = ref('password')
const secret = ref('')
const showSecret = ref(false)
const saving = ref(false)
const error = ref('')

function resetForm() {
  error.value = ''
  showSecret.value = false
  const c = props.credential
  if (c) {
    name.value = c.name || ''
    username.value = c.username || ''
    authType.value = c['auth.type'] || 'password'
    secret.value = ''
  } else {
    name.value = ''
    username.value = ''
    authType.value = 'password'
    secret.value = ''
  }
}

watch(
  () => [props.open, props.credential],
  ([isOpen]) => {
    if (isOpen) resetForm()
  },
  { immediate: true },
)

async function handleSubmit() {
  error.value = ''

  const trimmedName = name.value.trim()
  const trimmedUsername = username.value.trim()

  if (!trimmedName) {
    error.value = 'Credential name is required.'
    return
  }
  if (!trimmedUsername) {
    error.value = 'Username is required.'
    return
  }
  if (!isEditing.value && !secret.value) {
    error.value =
      authType.value === 'key'
        ? 'Private key is required.'
        : 'Password is required.'
    return
  }

  const payload = {
    name: trimmedName,
    username: trimmedUsername,
    'auth.type': authType.value,
  }

  // Only include secret when non-empty so updates preserve the stored secret
  // and satisfy backend nonEmptyIfPresent("secret") validation.
  if (secret.value.length > 0) {
    if (!secret.value.trim()) {
      error.value = 'Secret cannot be whitespace only.'
      return
    }
    payload.secret = secret.value
  }

  saving.value = true
  try {
    const saved = isEditing.value
      ? await credentialsApi.update(props.credential.id, payload)
      : await credentialsApi.create(payload)
    emit('saved', saved)
    emit('close')
  } catch (err) {
    error.value = err?.message || 'Failed to save credential.'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div v-if="open" class="modal-backdrop" @click.self="emit('close')">
    <div class="modal-card" role="dialog" aria-modal="true">
      <div class="modal-header">
        <h3>{{ isEditing ? 'Update Credential' : 'New Credential' }}</h3>
        <button type="button" class="btn-icon" aria-label="Close" @click="emit('close')">
          &times;
        </button>
      </div>

      <form class="modal-form" @submit.prevent="handleSubmit">
        <div class="modal-body">
          <div v-if="error" class="alert alert-error">{{ error }}</div>

          <div class="form-group">
            <label for="cred-name">Credential Name</label>
            <input
              id="cred-name"
              v-model="name"
              type="text"
              placeholder="e.g. Alice Prod Login"
              :disabled="saving"
              required
            />
          </div>

          <div class="form-row form-group">
            <div style="flex: 2">
              <label for="cred-username">SSH Username</label>
              <input
                id="cred-username"
                v-model="username"
                type="text"
                placeholder="alice"
                :disabled="saving"
                required
              />
            </div>
            <div style="flex: 1">
              <label for="cred-auth-type">Auth Type</label>
              <select id="cred-auth-type" v-model="authType" :disabled="saving">
                <option value="password">Password</option>
                <option value="key">SSH Key</option>
              </select>
            </div>
          </div>

          <div class="form-group" style="margin-bottom: 0">
            <div class="secret-label-row">
              <label for="cred-secret" style="margin-bottom: 0">
                {{ authType === 'key' ? 'Private Key (PEM)' : 'Password' }}
              </label>
              <button
                v-if="authType === 'password'"
                type="button"
                class="toggle-vis"
                @click="showSecret = !showSecret"
              >
                {{ showSecret ? 'Hide' : 'Show' }}
              </button>
            </div>

            <textarea
              v-if="authType === 'key'"
              id="cred-secret"
              v-model="secret"
              class="mono-input"
              rows="5"
              :placeholder="
                isEditing
                  ? 'Leave blank to keep existing key'
                  : '-----BEGIN OPENSSH PRIVATE KEY-----'
              "
              :disabled="saving"
            ></textarea>
            <input
              v-else
              id="cred-secret"
              v-model="secret"
              :type="showSecret ? 'text' : 'password'"
              :placeholder="
                isEditing ? 'Leave blank to keep existing password' : 'Enter password'
              "
              :disabled="saving"
            />
            <p v-if="isEditing" class="field-hint">
              Secrets are encrypted at rest. Leave blank to keep the currently stored secret.
            </p>
            <p v-if="authType === 'key'" class="field-hint">
              Note: the current SSH engine authenticates with password auth; key credentials are stored securely in the vault.
            </p>
          </div>
        </div>

        <div class="modal-footer">
          <button
            type="button"
            class="btn btn-secondary"
            :disabled="saving"
            @click="emit('close')"
          >
            Cancel
          </button>
          <button type="submit" class="btn btn-primary" :disabled="saving">
            {{ saving ? 'Saving...' : isEditing ? 'Save Changes' : 'Create Credential' }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>

<style scoped>
.modal-form {
  display: flex;
  flex-direction: column;
  min-height: 0;
  flex: 1;
}

.secret-label-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 5px;
}

.toggle-vis {
  background: none;
  border: none;
  color: #60a5fa;
  font-size: 0.74rem;
  cursor: pointer;
  padding: 0;
}

.toggle-vis:hover {
  text-decoration: underline;
}

.mono-input {
  font-family: Menlo, Monaco, 'Courier New', monospace;
  font-size: 0.78rem;
}
</style>
