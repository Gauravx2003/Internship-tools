<script setup>
import { ref } from 'vue'
import { login } from '../api/auth'
import { authStore } from '../stores/auth'
import { useRouter } from 'vue-router'

const router = useRouter()

const username = ref('')
const password = ref('')
const loading = ref(false)
const error = ref('')
const success = ref('')

async function handleLogin() {
  error.value = ''
  success.value = ''
  loading.value = true

  try {
    await authStore.login(username.value, password.value)

    await router.replace("/dashboard")
  } catch (err) {
    error.value =
      err.response?.data?.error?.message ||
      'Unable to login'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-container">
    <h1>Login</h1>

    <form @submit.prevent="handleLogin">
      <div>
        <label for="username">Username</label>

        <input
          id="username"
          v-model="username"
          type="text"
          autocomplete="username"
          required
        />
      </div>

      <div>
        <label for="password">Password</label>

        <input
          id="password"
          v-model="password"
          type="password"
          autocomplete="current-password"
          required
        />
      </div>

      <p v-if="error">{{ error }}</p>

      <p v-if="success">{{ success }}</p>

      <button type="submit" :disabled="loading">
        {{ loading ? 'Logging in...' : 'Login' }}
      </button>
    </form>

    <p>
      Don't have an account?
      <RouterLink to="/register">Register</RouterLink>
    </p>
  </div>
</template>
