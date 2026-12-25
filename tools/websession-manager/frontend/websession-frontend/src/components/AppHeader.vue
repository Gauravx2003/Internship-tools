<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { authStore } from '../stores/auth'

const route = useRoute()

const { currentUser } = authStore

const pageTitle = computed(() => {
  return route.meta.title || 'WebSession Manager'
})
</script>

<template>
  <header class="header">
    <h2>{{ pageTitle }}</h2>

    <div class="user-info">
      <div class="avatar">
        {{ currentUser?.username?.charAt(0).toUpperCase() }}
      </div>

      <span>{{ currentUser?.username }}</span>
    </div>
  </header>
</template>

<style scoped>
.header {
  height: 64px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
  background: #161b22;
  border-bottom: 1px solid #30363d;
}

.header h2 {
  font-size: 18px;
  font-weight: 600;
  margin: 0;
}

.user-info {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 14px;
}

.avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: #1f3550;
  color: #58a6ff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 600;
}
</style>
