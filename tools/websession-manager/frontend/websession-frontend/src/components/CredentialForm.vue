<script setup>
import { reactive, ref, computed } from 'vue'
import BaseModal from './common/BaseModal.vue'

const props = defineProps({
  credential: {
    type: Object,
    default: null,
  },

  fixedAuthType: {
    type: String,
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
  authType: props.fixedAuthType ?? props.credential?.['auth.type'] ?? 'password',
  secret: '',
})

const secretRequired = computed(() => {
  return !props.credential || form.authType !== props.credential['auth.type']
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
  <BaseModal
    :title="
      fixedAuthType === 'key'
        ? credential
          ? 'Edit SSH Key'
          : 'Import SSH Key'
        : credential
          ? 'Edit Credential'
          : 'Add Credential'
    "
    :loading="loading"
    @close="emit('cancel')"
  >
    <form @submit.prevent="handleSubmit">
      <fieldset :disabled="loading">
        <div class="form-group">
          <label for="credential-name"> Credential Name * </label>

          <input
            id="credential-name"
            v-model="form.name"
            placeholder="Ubuntu Credential"
            required
          />
        </div>

        <div class="form-group">
          <label for="credential-username"> SSH Username * </label>

          <input id="credential-username" v-model="form.username" placeholder="ubuntu" required />
        </div>

        <div v-if="!fixedAuthType" class="form-group">
          <label for="auth-type">Authentication Type</label>

          <select id="auth-type" v-model="form.authType" @change="form.secret = ''">
            <option value="password">Password</option>
            <option value="key">SSH Private Key</option>
          </select>
        </div>

        <div class="form-group">
          <label for="credential-secret">
            {{ form.authType === 'password' ? 'Password' : 'SSH Private Key' }}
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
        <button type="button" class="secondary-button" :disabled="loading" @click="emit('cancel')">
          Cancel
        </button>

        <button type="submit" class="primary-button" :disabled="loading">
          {{ loading ? 'Saving...' : credential ? 'Update Credential' : 'Create Credential' }}
        </button>
      </div>
    </form>
  </BaseModal>
</template>

<style scoped>
.form-group textarea {
  font-family: monospace;
  font-size: var(--font-size-sm);
}
</style>
