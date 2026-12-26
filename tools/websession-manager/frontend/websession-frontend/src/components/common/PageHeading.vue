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
  <div class="page-heading">
    <div>
      <h1>{{ title }}</h1>

      <p v-if="description">
        {{ description }}
      </p>
    </div>

    <div v-if="$slots.actions" class="page-actions">
      <slot name="actions" />
    </div>
  </div>
</template>

<style scoped>
.page-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 16px;

  margin-bottom: 24px;
}

.page-heading h1 {
  margin: 0 0 8px;
  font-size: 24px;
}

.page-heading p {
  margin: 0;
  color: var(--text-secondary);
}
</style>
