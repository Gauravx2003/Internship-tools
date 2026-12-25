<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { authStore } from '../stores/auth'

const router = useRouter()

const { currentUser } = authStore

const loading = ref(false)
const error = ref('')

async function handleLogout() {
  error.value = ''
  loading.value = true

  try {
    await authStore.logout()

    await router.replace('/login')
  } catch (err) {
    error.value =
      err.response?.data?.error?.message ||
      'Unable to logout'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div>
    <h1>WebSession Manager</h1>

    <p>Welcome, {{ currentUser?.username }}</p>


  </div>
</template>
