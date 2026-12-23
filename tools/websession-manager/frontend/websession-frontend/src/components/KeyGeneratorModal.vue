<script setup>
import { ref, watch } from 'vue'
import { keysApi } from '@/api/client'

const props = defineProps({
  open: { type: Boolean, default: false },
})

const emit = defineEmits(['close', 'generated'])

const name = ref('')
const username = ref('root')
const keyType = ref('ed25519')
const keySize = ref(3072)
const generating = ref(false)
const error = ref('')
const result = ref(null)
const copiedField = ref('')

watch(
  () => props.open,
  (isOpen) => {
    if (isOpen) {
      name.value = ''
      username.value = 'root'
      keyType.value = 'ed25519'
      keySize.value = 3072
      error.value = ''
      result.value = null
      copiedField.value = ''
    }
  },
)

async function handleGenerate() {
  error.value = ''
  generating.value = true
  try {
    const payload = {
      type: keyType.value,
      username: username.value.trim() || 'root',
    }
    if (name.value.trim()) {
      payload.name = name.value.trim()
    }
    if (keyType.value === 'rsa') {
      payload['key.size'] = Number(keySize.value)
    }

    const generated = await keysApi.generate(payload)
    result.value = generated
    emit('generated', generated)
  } catch (err) {
    error.value = err?.message || 'Failed to generate SSH key.'
  } finally {
    generating.value = false
  }
}

async function copyText(field, text) {
  try {
    await navigator.clipboard.writeText(text)
    copiedField.value = field
    setTimeout(() => {
      if (copiedField.value === field) copiedField.value = ''
    }, 1800)
  } catch {
    error.value = 'Could not access clipboard.'
  }
}
</script>

<template>
  <div v-if="open" class="modal-backdrop" @click.self="emit('close')">
    <div class="modal-card" role="dialog" aria-modal="true">
      <div class="modal-header">
        <h3>Generate SSH Key Pair</h3>
        <button type="button" class="btn-icon" aria-label="Close" @click="emit('close')">
          &times;
        </button>
      </div>

      <form v-if="!result" class="modal-form" @submit.prevent="handleGenerate">
        <div class="modal-body">
          <div v-if="error" class="alert alert-error">{{ error }}</div>

          <div class="alert alert-info">
            Generates a new key pair on the server and automatically saves the private key as a credential in your vault.
          </div>

          <div class="form-group">
            <label for="key-name">Credential Name (optional)</label>
            <input
              id="key-name"
              v-model="name"
              type="text"
              placeholder="e.g. Deploy Ed25519 Key"
              :disabled="generating"
            />
          </div>

          <div class="form-group">
            <label for="key-username">SSH Username</label>
            <input
              id="key-username"
              v-model="username"
              type="text"
              placeholder="root"
              :disabled="generating"
            />
          </div>

          <div class="form-row">
            <div class="form-group" style="flex: 1; margin-bottom: 0">
              <label for="key-type">Key Algorithm</label>
              <select id="key-type" v-model="keyType" :disabled="generating">
                <option value="ed25519">Ed25519 (Recommended)</option>
                <option value="rsa">RSA</option>
              </select>
            </div>

            <div v-if="keyType === 'rsa'" class="form-group" style="flex: 1; margin-bottom: 0">
              <label for="key-size">Key Size</label>
              <select id="key-size" v-model.number="keySize" :disabled="generating">
                <option :value="2048">2048 bits</option>
                <option :value="3072">3072 bits</option>
                <option :value="4096">4096 bits</option>
              </select>
            </div>
          </div>
        </div>

        <div class="modal-footer">
          <button
            type="button"
            class="btn btn-secondary"
            :disabled="generating"
            @click="emit('close')"
          >
            Cancel
          </button>
          <button type="submit" class="btn btn-primary" :disabled="generating">
            {{ generating ? 'Generating...' : 'Generate Key' }}
          </button>
        </div>
      </form>

      <div v-else class="modal-form">
        <div class="modal-body">
          <div class="alert alert-success">
            Saved credential <strong>{{ result.name }}</strong> (ID #{{ result['credential.id'] }}). Copy your keys now before closing.
          </div>

          <div class="form-group">
            <label>Fingerprint</label>
            <div class="key-meta">{{ result.fingerprint }}</div>
          </div>

          <div class="form-group">
            <div class="copy-row">
              <label style="margin-bottom: 0">Public Key</label>
              <button
                type="button"
                class="btn btn-secondary btn-sm"
                @click="copyText('public', result['public.key'])"
              >
                {{ copiedField === 'public' ? 'Copied!' : 'Copy' }}
              </button>
            </div>
            <textarea class="mono-box" rows="3" readonly :value="result['public.key']"></textarea>
          </div>

          <div class="form-group" style="margin-bottom: 0">
            <div class="copy-row">
              <label style="margin-bottom: 0">Private Key</label>
              <button
                type="button"
                class="btn btn-secondary btn-sm"
                @click="copyText('private', result['private.key'])"
              >
                {{ copiedField === 'private' ? 'Copied!' : 'Copy' }}
              </button>
            </div>
            <textarea class="mono-box" rows="6" readonly :value="result['private.key']"></textarea>
          </div>
        </div>

        <div class="modal-footer">
          <button type="button" class="btn btn-primary" @click="emit('close')">Done</button>
        </div>
      </div>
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

.copy-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 5px;
}

.key-meta {
  background: var(--bg-input);
  border: 1px solid var(--border);
  border-radius: 6px;
  padding: 8px 10px;
  font-family: Menlo, Monaco, 'Courier New', monospace;
  font-size: 0.76rem;
  color: var(--text-primary);
  word-break: break-all;
}

.mono-box {
  font-family: Menlo, Monaco, 'Courier New', monospace;
  font-size: 0.74rem;
}
</style>
