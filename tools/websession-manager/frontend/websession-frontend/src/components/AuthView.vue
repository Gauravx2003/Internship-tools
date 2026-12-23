<script setup>
import { ref } from 'vue'
import { authApi } from '@/api/client'

const emit = defineEmits(['authenticated'])

const mode = ref('login') // 'login' | 'register'
const username = ref('')
const password = ref('')
const confirmPassword = ref('')
const loading = ref(false)
const error = ref('')
const notice = ref('')

function switchMode(next) {
  mode.value = next
  error.value = ''
  notice.value = ''
}

async function handleSubmit() {
  error.value = ''
  notice.value = ''

  const trimmedUsername = username.value.trim()
  if (!trimmedUsername) {
    error.value = 'Username is required.'
    return
  }
  if (trimmedUsername.length > 64) {
    error.value = 'Username must be at most 64 characters.'
    return
  }
  if (!password.value) {
    error.value = 'Password is required.'
    return
  }

  if (mode.value === 'register') {
    if (password.value.length < 8) {
      error.value = 'Password must be at least 8 characters.'
      return
    }
    if (password.value !== confirmPassword.value) {
      error.value = 'Passwords do not match.'
      return
    }
  }

  loading.value = true
  try {
    if (mode.value === 'register') {
      await authApi.register(trimmedUsername, password.value)
      const loginData = await authApi.login(trimmedUsername, password.value)
      emit('authenticated', loginData.user)
    } else {
      const loginData = await authApi.login(trimmedUsername, password.value)
      emit('authenticated', loginData.user)
    }
  } catch (err) {
    error.value = err?.message || 'Authentication failed. Please try again.'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-screen">
    <div class="auth-card">
      <div class="auth-brand">
        <div class="auth-logo">
          <svg
            width="24"
            height="24"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="2"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <polyline points="4 17 10 11 4 5"></polyline>
            <line x1="12" y1="19" x2="20" y2="19"></line>
          </svg>
        </div>
        <div>
          <h1>WebSession Manager</h1>
          <p>Secure SSH vault &amp; browser terminal</p>
        </div>
      </div>

      <div class="auth-tabs" role="tablist">
        <button
          type="button"
          class="auth-tab"
          :class="{ active: mode === 'login' }"
          @click="switchMode('login')"
        >
          Sign In
        </button>
        <button
          type="button"
          class="auth-tab"
          :class="{ active: mode === 'register' }"
          @click="switchMode('register')"
        >
          Create Account
        </button>
      </div>

      <form class="auth-form" @submit.prevent="handleSubmit">
        <div v-if="error" class="alert alert-error">{{ error }}</div>
        <div v-if="notice" class="alert alert-success">{{ notice }}</div>

        <div class="form-group">
          <label for="auth-username">Username</label>
          <input
            id="auth-username"
            v-model="username"
            type="text"
            autocomplete="username"
            placeholder="Enter username"
            maxlength="64"
            :disabled="loading"
            required
          />
        </div>

        <div class="form-group">
          <label for="auth-password">Password</label>
          <input
            id="auth-password"
            v-model="password"
            type="password"
            :autocomplete="mode === 'login' ? 'current-password' : 'new-password'"
            :placeholder="mode === 'register' ? 'At least 8 characters' : 'Enter password'"
            :disabled="loading"
            required
          />
        </div>

        <div v-if="mode === 'register'" class="form-group">
          <label for="auth-confirm-password">Confirm Password</label>
          <input
            id="auth-confirm-password"
            v-model="confirmPassword"
            type="password"
            autocomplete="new-password"
            placeholder="Re-enter password"
            :disabled="loading"
            required
          />
        </div>

        <button
          type="submit"
          class="btn btn-primary btn-block auth-submit"
          :disabled="loading"
        >
          {{
            loading
              ? mode === 'login'
                ? 'Signing in...'
                : 'Creating account...'
              : mode === 'login'
                ? 'Sign In'
                : 'Create Account & Sign In'
          }}
        </button>
      </form>
    </div>
  </div>
</template>

<style scoped>
.auth-screen {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background:
    radial-gradient(circle at 20% 20%, rgba(59, 130, 246, 0.14), transparent 45%),
    radial-gradient(circle at 80% 80%, rgba(16, 185, 129, 0.08), transparent 45%),
    var(--bg-app);
}

.auth-card {
  width: 100%;
  max-width: 410px;
  background: var(--bg-panel);
  border: 1px solid var(--border-strong);
  border-radius: 12px;
  padding: 28px;
  box-shadow: 0 24px 64px rgba(0, 0, 0, 0.48);
}

.auth-brand {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 22px;
}

.auth-logo {
  width: 44px;
  height: 44px;
  border-radius: 10px;
  background: var(--accent-soft);
  border: 1px solid rgba(59, 130, 246, 0.35);
  color: #60a5fa;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.auth-brand h1 {
  margin: 0;
  font-size: 1.15rem;
  font-weight: 600;
  color: var(--text-primary);
}

.auth-brand p {
  margin: 3px 0 0;
  font-size: 0.8rem;
  color: var(--text-secondary);
}

.auth-tabs {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 4px;
  padding: 4px;
  background: var(--bg-input);
  border: 1px solid var(--border);
  border-radius: 8px;
  margin-bottom: 20px;
}

.auth-tab {
  border: none;
  background: transparent;
  color: var(--text-secondary);
  font-size: 0.82rem;
  font-weight: 500;
  padding: 8px 10px;
  border-radius: 6px;
  cursor: pointer;
  transition: background-color 0.15s, color 0.15s;
}

.auth-tab.active {
  background: var(--bg-card-hover);
  color: var(--text-primary);
}

.auth-submit {
  margin-top: 6px;
  padding: 10px 14px;
}
</style>
