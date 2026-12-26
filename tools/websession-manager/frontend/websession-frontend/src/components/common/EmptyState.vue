<script setup>
defineProps({
  title: {
    type: String,
    required: true,
  },

  description: {
    type: String,
    default: '',
  },
})
</script>

<template>
  <div class="empty-state">
    <h3>{{ title }}</h3>

    <p v-if="description">
      {{ description }}
    </p>

    <slot />
  </div>
</template>

<style scoped>
.empty-state {
  padding: 48px 20px;

  text-align: center;

  border: 1px dashed var(--border-default);
  border-radius: var(--radius-lg);
}

.empty-state h3 {
  margin: 0 0 10px;
  font-size: 17px;
}

.empty-state p {
  margin: 0 0 16px;
  font-size: var(--font-size-md);
}
</style>
