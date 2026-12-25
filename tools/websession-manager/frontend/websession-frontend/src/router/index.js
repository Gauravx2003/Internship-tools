import { createRouter, createWebHistory } from 'vue-router'

import AppLayout from '../layouts/AppLayout.vue'

import LoginView from '../views/LoginView.vue'
import RegisterView from '../views/RegisterView.vue'
import DashboardView from '../views/DashboardView.vue'
import HostsView from '../views/HostsView.vue'
import CredentialsView from '../views/CredentialsView.vue'
import KeysView from '../views/KeysView.vue'
import TerminalView from '../views/TerminalView.vue'

import { authStore } from '../stores/auth'

const router = createRouter({
  history: createWebHistory(),

  routes: [
    {
      path: '/login',
      name: 'login',
      component: LoginView,
      meta: { guestOnly: true },
    },
    {
      path: '/register',
      name: 'register',
      component: RegisterView,
      meta: { guestOnly: true },
    },
    {
      path: '/',
      component: AppLayout,
      meta: { requiresAuth: true },

      children: [
        {
          path: '',
          redirect: '/dashboard',
        },
        {
          path: 'dashboard',
          name: 'dashboard',
          component: DashboardView,
          meta: { title: 'Dashboard' },
        },
        {
          path: 'hosts',
          name: 'hosts',
          component: HostsView,
          meta: { title: 'Hosts' },
        },
        {
          path: 'credentials',
          name: 'credentials',
          component: CredentialsView,
          meta: { title: 'Credentials' },
        },
        {
          path: 'keys',
          name: 'keys',
          component: KeysView,
          meta: { title: 'SSH Keys' },
        },
        {
          path: 'terminal',
          name: 'terminal',
          component: TerminalView,
          meta: { title: 'Terminal' },
        },
      ],
    },
  ],
})

router.beforeEach(async (to) => {
  await authStore.initialize()

  const authenticated = authStore.isAuthenticated.value

  if (to.meta.requiresAuth && !authenticated) {
    return { name: 'login' }
  }

  if (to.meta.guestOnly && authenticated) {
    return { name: 'dashboard' }
  }

  return true
})

export default router
