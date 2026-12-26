<script setup>
defineProps({
  message: {
    type: String,
    default: '',
  },
})
</script>

<template>
  <div v-if="message" class="error-message" role="alert">
    <span>{{ message }}</span>

    <slot />
  </div>
</template>

<style scoped>
.error-message {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;

  padding: 12px 16px;
  margin-bottom: 16px;

  background: rgba(248, 81, 73, 0.08);
  color: var(--color-danger);

  border: 1px solid rgba(248, 81, 73, 0.3);
  border-radius: var(--radius-md);

  font-size: var(--font-size-md);
}
</style>
