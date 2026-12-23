<script setup>
import { ref, computed, watch } from 'vue'
import { hostsApi } from '@/api/client'

const props = defineProps({
  open: { type: Boolean, default: false },
  host: { type: Object, default: null }, // null = create mode, object = edit mode
  credentials: { type: Array, default: () => [] },
})

const emit = defineEmits(['close', 'saved'])

const isEditing = computed(() => Boolean(props.host?.id))

const name = ref('')
const address = ref('')
const port = ref(22)
const credentialMode = ref('existing') // 'existing' | 'inline' | 'none'
const credentialId = ref('')
const inlineUsername = ref('')
const inlinePassword = ref('')
const color = ref('#3b82f6')
const tags = ref('')
const favorite = ref(false)
const loggingEnabled = ref(false)
const postConnectScript = ref('')
const agentId = ref('')
const showAdvanced = ref(false)

const saving = ref(false)
const error = ref('')

const colorPresets = [
  '#3b82f6',
  '#10b981',
  '#f59e0b',
  '#ef4444',
  '#8b5cf6',
  '#06b6d4',
]

function resetForm() {
  error.value = ''
  const h = props.host
  if (h) {
    name.value = h.name || ''
    address.value = h.address || ''
    port.value = h.port ?? 22
    credentialMode.value = h.credential?.id ? 'existing' : 'none'
    credentialId.value = h.credential?.id ? String(h.credential.id) : ''
    inlineUsername.value = ''
    inlinePassword.value = ''
    color.value = h.color || '#3b82f6'
    tags.value = h.tags || ''
    favorite.value = Boolean(h.favorite)
    loggingEnabled.value = Boolean(h['logging.enabled'])
    postConnectScript.value = h['post.connect.script'] || ''
    agentId.value = h['agent.id'] || ''
    showAdvanced.value = Boolean(
      h['post.connect.script'] || h['logging.enabled'] || h['agent.id'],
    )
  } else {
    name.value = ''
    address.value = ''
    port.value = 22
    credentialMode.value = props.credentials.length > 0 ? 'existing' : 'none'
    credentialId.value = ''
    inlineUsername.value = ''
    inlinePassword.value = ''
    color.value = '#3b82f6'
    tags.value = ''
    favorite.value = false
    loggingEnabled.value = false
    postConnectScript.value = ''
    agentId.value = ''
    showAdvanced.value = false
  }
}

watch(
  () => [props.open, props.host],
  ([isOpen]) => {
    if (isOpen) resetForm()
  },
  { immediate: true },
)

async function handleSubmit() {
  error.value = ''

  const trimmedName = name.value.trim()
  const trimmedAddress = address.value.trim()
  const parsedPort = parseInt(String(port.value), 10)

  if (!trimmedName) {
    error.value = 'Host name is required.'
    return
  }
  if (!trimmedAddress) {
    error.value = 'Host address is required.'
    return
  }
  if (Number.isNaN(parsedPort) || parsedPort < 1 || parsedPort > 65535) {
    error.value = 'Port must be an integer between 1 and 65535.'
    return
  }

  const payload = {
    name: trimmedName,
    address: trimmedAddress,
    port: parsedPort,
    color: color.value || null,
    tags: tags.value.trim() || null,
    favorite: favorite.value,
    'logging.enabled': loggingEnabled.value,
    'post.connect.script': postConnectScript.value.trim() || null,
    'agent.id': agentId.value.trim() || null,
  }

  if (credentialMode.value === 'existing' && credentialId.value) {
    const parsedCredId = Number(credentialId.value)
    if (!Number.isInteger(parsedCredId) || parsedCredId <= 0) {
      error.value = 'Please select a valid credential.'
      return
    }
    payload['credential.id'] = parsedCredId
  } else if (!isEditing.value && credentialMode.value === 'inline') {
    const u = inlineUsername.value.trim()
    const p = inlinePassword.value
    if (!u || !p) {
      error.value = 'Both username and password are required for an inline credential.'
      return
    }
    payload.username = u
    payload.password = p
  }

  saving.value = true
  try {
    const saved = isEditing.value
      ? await hostsApi.update(props.host.id, payload)
      : await hostsApi.create(payload)
    emit('saved', {
      host: saved,
      createdInlineCredential: !isEditing.value && credentialMode.value === 'inline',
    })
    emit('close')
  } catch (err) {
    error.value = err?.message || 'Failed to save host.'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div v-if="open" class="modal-backdrop" @click.self="emit('close')">
    <div class="modal-card" role="dialog" aria-modal="true">
      <div class="modal-header">
        <h3>{{ isEditing ? 'Update Host' : 'New Host' }}</h3>
        <button type="button" class="btn-icon" aria-label="Close" @click="emit('close')">
          &times;
        </button>
      </div>

      <form class="modal-form" @submit.prevent="handleSubmit">
        <div class="modal-body">
          <div v-if="error" class="alert alert-error">{{ error }}</div>

          <div class="form-group">
            <label for="host-name">Host Name</label>
            <input
              id="host-name"
              v-model="name"
              type="text"
              placeholder="e.g. Prod API Server"
              :disabled="saving"
              required
            />
          </div>

          <div class="form-row form-group">
            <div style="flex: 3">
              <label for="host-address">Address (IP or Hostname)</label>
              <input
                id="host-address"
                v-model="address"
                type="text"
                placeholder="127.0.0.1"
                :disabled="saving"
                required
              />
            </div>
            <div style="flex: 1">
              <label for="host-port">Port</label>
              <input
                id="host-port"
                v-model.number="port"
                type="number"
                min="1"
                max="65535"
                placeholder="22"
                :disabled="saving"
                required
              />
            </div>
          </div>

          <div class="form-group">
            <label>Linked Credential</label>
            <div class="segmented">
              <button
                type="button"
                class="seg-btn"
                :class="{ active: credentialMode === 'existing' }"
                @click="credentialMode = 'existing'"
              >
                Saved Credential
              </button>
              <button
                v-if="!isEditing"
                type="button"
                class="seg-btn"
                :class="{ active: credentialMode === 'inline' }"
                @click="credentialMode = 'inline'"
              >
                Create Inline
              </button>
              <button
                type="button"
                class="seg-btn"
                :class="{ active: credentialMode === 'none' }"
                @click="credentialMode = 'none'"
              >
                {{ isEditing && host?.credential?.id ? 'Keep Current' : 'None' }}
              </button>
            </div>

            <div v-if="credentialMode === 'existing'" class="cred-sub">
              <select v-model="credentialId" :disabled="saving">
                <option value="">
                  {{
                    credentials.length === 0
                      ? 'No saved credentials yet'
                      : '-- Select a saved credential --'
                  }}
                </option>
                <option v-for="cred in credentials" :key="cred.id" :value="String(cred.id)">
                  {{ cred.name }} ({{ cred.username }} &bull; {{ cred['auth.type'] }})
                </option>
              </select>
              <p v-if="isEditing && host?.credential?.id && !credentialId" class="field-hint">
                Leaving selection empty keeps the currently linked credential ({{ host.credential.name }}).
              </p>
            </div>

            <div v-else-if="!isEditing && credentialMode === 'inline'" class="cred-sub">
              <div class="form-row">
                <input
                  v-model="inlineUsername"
                  type="text"
                  placeholder="SSH username"
                  :disabled="saving"
                />
                <input
                  v-model="inlinePassword"
                  type="password"
                  placeholder="SSH password"
                  :disabled="saving"
                />
              </div>
              <p class="field-hint">
                Creates and links a new password credential automatically.
              </p>
            </div>

            <p v-else-if="isEditing && host?.credential?.id" class="field-hint">
              Currently linked to <strong>{{ host.credential.name }}</strong> ({{ host.credential.username }}).
            </p>
          </div>

          <div class="form-row form-group" style="align-items: flex-end">
            <div style="flex: 2">
              <label for="host-tags">Tags (comma-separated)</label>
              <input
                id="host-tags"
                v-model="tags"
                type="text"
                placeholder="prod, linux, web"
                :disabled="saving"
              />
            </div>
            <div style="flex: 1">
              <label>Color Label</label>
              <div class="color-row">
                <button
                  v-for="preset in colorPresets"
                  :key="preset"
                  type="button"
                  class="color-swatch"
                  :class="{ selected: color === preset }"
                  :style="{ backgroundColor: preset }"
                  :title="preset"
                  @click="color = preset"
                ></button>
              </div>
            </div>
          </div>

          <div class="form-group toggles-row">
            <label class="checkbox-label">
              <input v-model="favorite" type="checkbox" :disabled="saving" />
              Mark as favorite
            </label>
            <label class="checkbox-label">
              <input v-model="loggingEnabled" type="checkbox" :disabled="saving" />
              Session logging
            </label>
          </div>

          <button
            type="button"
            class="advanced-toggle"
            @click="showAdvanced = !showAdvanced"
          >
            {{ showAdvanced ? '▾' : '▸' }} Advanced options
          </button>

          <div v-if="showAdvanced" class="advanced-panel">
            <div class="form-group">
              <label for="host-script">Post-connect script</label>
              <textarea
                id="host-script"
                v-model="postConnectScript"
                placeholder="Optional commands to run after SSH connects"
                :disabled="saving"
              ></textarea>
            </div>
            <div class="form-group" style="margin-bottom: 0">
              <label for="host-agent">Agent ID</label>
              <input
                id="host-agent"
                v-model="agentId"
                type="text"
                placeholder="Optional agent identifier"
                :disabled="saving"
              />
            </div>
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
            {{ saving ? 'Saving...' : isEditing ? 'Save Changes' : 'Create Host' }}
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

.segmented {
  display: flex;
  gap: 4px;
  padding: 3px;
  background: var(--bg-input);
  border: 1px solid var(--border);
  border-radius: 6px;
}

.seg-btn {
  flex: 1;
  border: none;
  background: transparent;
  color: var(--text-secondary);
  font-size: 0.76rem;
  font-weight: 500;
  padding: 6px 8px;
  border-radius: 4px;
  cursor: pointer;
}

.seg-btn.active {
  background: var(--bg-card-hover);
  color: var(--text-primary);
}

.cred-sub {
  margin-top: 8px;
}

.color-row {
  display: flex;
  align-items: center;
  gap: 6px;
  height: 35px;
}

.color-swatch {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  border: 2px solid transparent;
  cursor: pointer;
  padding: 0;
  transition: transform 0.12s, border-color 0.12s;
}

.color-swatch:hover {
  transform: scale(1.1);
}

.color-swatch.selected {
  border-color: #ffffff;
  box-shadow: 0 0 0 2px var(--accent);
}

.toggles-row {
  display: flex;
  gap: 18px;
  padding-top: 2px;
}

.advanced-toggle {
  background: none;
  border: none;
  color: var(--text-secondary);
  font-size: 0.78rem;
  padding: 4px 0;
  cursor: pointer;
}

.advanced-toggle:hover {
  color: var(--text-primary);
}

.advanced-panel {
  margin-top: 10px;
  padding: 12px;
  background: rgba(0, 0, 0, 0.18);
  border: 1px solid var(--border);
  border-radius: 6px;
}
</style>
