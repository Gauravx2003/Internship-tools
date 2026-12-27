<script setup>
import { reactive, ref } from 'vue'
import BaseModal from './common/BaseModal.vue'

const props = defineProps({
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
  name: '',
  username: '',
  type: 'ed25519',
  keySize: 3072,
})

function handleSubmit() {
  if (props.loading) {
    return
  }

  validationError.value = ''

  if (!form.name.trim() || !form.username.trim()) {
    validationError.value = 'Name and username are required'
    return
  }

  const payload = {
    name: form.name.trim(),
    username: form.username.trim(),
    type: form.type,
  }

  if (form.type === 'rsa') {
    payload['key.size'] = form.keySize
  }

  emit('submit', payload)
}
</script>

<template>
  <BaseModal title="Generate SSH Key" :loading="loading" @close="emit('cancel')">
    <form @submit.prevent="handleSubmit">
      <fieldset :disabled="loading">
        <div class="form-group">
          <label for="key-name">Key Name *</label>

          <input id="key-name" v-model="form.name" placeholder="My Linux SSH Key" required />
        </div>

        <div class="form-group">
          <label for="key-username">SSH Username *</label>

          <input id="key-username" v-model="form.username" placeholder="ubuntu" required />
        </div>

        <div class="form-group">
          <label for="key-type">Key Type</label>

          <select id="key-type" v-model="form.type">
            <option value="ed25519">Ed25519 (Recommended)</option>

            <option value="rsa">RSA</option>
          </select>

          <small class="hint">
            {{
              form.type === 'ed25519'
                ? 'Modern, secure and compact SSH keys.'
                : 'Compatible with older SSH servers.'
            }}
          </small>
        </div>

        <div v-if="form.type === 'rsa'" class="form-group">
          <label for="key-size">Key Size</label>

          <select id="key-size" v-model="form.keySize">
            <option :value="2048">2048 bits</option>
            <option :value="3072">3072 bits</option>
            <option :value="4096">4096 bits</option>
          </select>
        </div>
      </fieldset>

      <p v-if="validationError || error" class="error">
        {{ validationError || error }}
      </p>

      <div class="modal-actions">
        <button type="button" class="secondary-button" :disabled="loading" @click="emit('cancel')">
          Cancel
        </button>

        <button type="submit" class="primary-button" :disabled="loading">
          {{ loading ? 'Generating...' : 'Generate Key' }}
        </button>
      </div>
    </form>
  </BaseModal>
</template>
