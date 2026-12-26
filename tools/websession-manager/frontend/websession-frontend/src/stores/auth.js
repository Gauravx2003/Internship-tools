import { ref, computed } from 'vue'
import * as authApi from '../api/auth.js'

const currentUser = ref(null)
const initialized = ref(false)

const isAuthenticated = computed(() => currentUser.value !== null)

async function login(username, password) {
  await authApi.login(username, password)

  await loadCurrentUser()
}

function clearSession() {
  currentUser.value = null

  initialized.value = true
}

async function loadCurrentUser() {
  const data = await authApi.getCurrentUser()

  currentUser.value = data.user
}

async function logout() {
  await authApi.logout()

  clearSession()
}

async function initialize() {
  if (initialized.value) {
    return
  }

  try {
    await loadCurrentUser()
  } catch (err) {
    if (err.response?.status !== 401) {
      throw err
    }

    currentUser.value = null
  }

  initialized.value = true
}

export const authStore = {
  currentUser,
  isAuthenticated,
  initialized,
  initialize,
  login,
  logout,
  loadCurrentUser,
  clearSession,
}
