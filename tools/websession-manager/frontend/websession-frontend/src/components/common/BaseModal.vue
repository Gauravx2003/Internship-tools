<script setup>
import { ref, useId, nextTick, onMounted, onBeforeUnmount } from 'vue'

const props = defineProps({
  title: {
    type: String,
    required: true,
  },

  loading: {
    type: Boolean,
    default: false,
  },
})

const emit = defineEmits(['close'])

const titleId = useId()

const modalRef = ref(null)

let previousFocus = null

function requestClose() {
  if (!props.loading) {
    emit('close')
  }
}

function handleKeydown(event) {
  if (event.key === 'Escape') {
    event.preventDefault()

    requestClose()
  }
}

onMounted(async () => {
  previousFocus = document.activeElement

  await nextTick()

  modalRef.value?.focus()
})

onBeforeUnmount(() => {
  if (previousFocus?.isConnected) {
    previousFocus.focus()
  }
})
</script>

<template>
  <Teleport to="body">
    <div class="modal-overlay">
      <div
        ref="modalRef"
        class="modal"
        role="dialog"
        aria-modal="true"
        :aria-labelledby="titleId"
        tabindex="-1"
        @keydown="handleKeydown"
      >
        <div class="modal-header">
          <h2 :id="titleId">
            {{ title }}
          </h2>

          <button
            type="button"
            class="close-button"
            aria-label="Close dialog"
            :disabled="loading"
            @click="requestClose"
          >
            ×
          </button>
        </div>

        <slot />
      </div>
    </div>
  </Teleport>
</template>

<style scoped>
.modal-overlay {
  position: fixed;
  inset: 0;
  z-index: var(--z-modal);

  display: flex;
  align-items: center;
  justify-content: center;

  padding: 16px;
  background: rgba(0, 0, 0, 0.65);
}

.modal {
  width: 100%;
  max-width: 460px;
  max-height: 90vh;
  overflow-y: auto;

  padding: 24px;

  background: var(--bg-secondary);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-xl);

  outline: none;
}

.modal-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;

  margin-bottom: 24px;
}

.modal-header h2 {
  margin: 0;
  font-size: 20px;
}

.close-button {
  background: transparent;
  border: none;

  color: var(--text-secondary);
  font-size: 24px;

  cursor: pointer;
}

.close-button:hover:not(:disabled) {
  color: var(--text-primary);
}
</style>
