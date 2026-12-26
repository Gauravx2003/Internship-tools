<script setup>
defineProps({
  message: {
    type: String,
    default: 'Loading...',
  },
})
</script>

<template>
  <div class="loading-state" role="status">
    <span class="spinner" aria-hidden="true" />

    <span>{{ message }}</span>
  </div>
</template>

<style scoped>
.loading-state {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;

  padding: 32px;

  color: var(--text-secondary);
  font-size: var(--font-size-md);
}

.spinner {
  width: 20px;
  height: 20px;

  border: 2px solid var(--border-default);
  border-top-color: var(--color-primary);
  border-radius: 50%;

  animation: spin 0.7s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .spinner {
    animation: none;
  }
}
</style>
