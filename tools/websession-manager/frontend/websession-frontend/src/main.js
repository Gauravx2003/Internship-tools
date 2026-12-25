import { createApp } from 'vue'
import App from './App.vue'
import router from "@/router/index.js";

import {authStore} from "@/stores/auth.js";
import {setSessionExpiredHandler} from "@/api/client.js";

import './assets/main.css'

setSessionExpiredHandler(() => {
  authStore.clearSession()

  if (router.currentRoute.value.meta.requiresAuth) {
    router.replace('/login')
  }
})

const app = createApp(App)

app.use(router)

app.mount("#app")


