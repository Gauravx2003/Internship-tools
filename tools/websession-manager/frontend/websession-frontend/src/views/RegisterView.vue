<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { register } from '../api/auth'

const router = useRouter()

const username = ref('')
const password = ref('')
const confirmPassword = ref('')
const loading = ref(false)
const error = ref('')

async function handleRegister() {
  error.value = ''

  if (password.value !== confirmPassword.value) {
    error.value = 'Passwords do not match'
    return
  }

  loading.value = true

  try {
    await register(username.value, password.value)

    await router.push('/login')
  } catch (err) {
    error.value =
      err.response?.data?.error?.message ||
      'Unable to register'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-container">
    <h1>Register</h1>

    <form @submit.prevent="handleRegister">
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
          autocomplete="new-password"
          required
        />
      </div>

      <div>
        <label for="confirmPassword">Confirm Password</label>

        <input
          id="confirmPassword"
          v-model="confirmPassword"
          type="password"
          autocomplete="new-password"
          required
        />
      </div>

      <p v-if="error">{{ error }}</p>

      <button type="submit" :disabled="loading">
        {{ loading ? 'Registering...' : 'Register' }}
      </button>
    </form>

    <p>
      Already have an account?
      <RouterLink to="/login">Login</RouterLink>
    </p>
  </div>
</template>
