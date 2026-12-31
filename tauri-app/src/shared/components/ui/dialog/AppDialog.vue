<script lang="ts">
// Tracks open dialogs so only the topmost instance handles Escape and Tab focus trapping.
const openDialogStack: symbol[] = [];
</script>

<script setup lang="ts">
import { nextTick, onUnmounted, ref, watch } from 'vue';

const props = withDefaults(
  defineProps<{
    open: boolean;
    labelledBy?: string;
    label?: string;
    closeOnBackdrop?: boolean;
    closeOnEscape?: boolean;
    panelClass?: string;
    zIndexClass?: string;
  }>(),
  {
    closeOnBackdrop: true,
    closeOnEscape: true,
    panelClass: 'surface-dialog w-full max-w-md p-6',
    zIndexClass: 'z-60',
  },
);

const emit = defineEmits<{ close: [] }>();

const dialogId = Symbol('AppDialog');
const panelRef = ref<HTMLElement | null>(null);
let previouslyFocused: HTMLElement | null = null;

function pushDialog() {
  if (!openDialogStack.includes(dialogId)) {
    openDialogStack.push(dialogId);
  }
}

function removeDialog() {
  const idx = openDialogStack.indexOf(dialogId);
  if (idx !== -1) openDialogStack.splice(idx, 1);
}

function isTopDialog(): boolean {
  return openDialogStack[openDialogStack.length - 1] === dialogId;
}

const FOCUSABLE =
  'button:not([disabled]), [href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

function getFocusable(): HTMLElement[] {
  if (!panelRef.value) return [];
  return Array.from(panelRef.value.querySelectorAll<HTMLElement>(FOCUSABLE)).filter(
    (el) => el.offsetParent !== null,
  );
}

function onKeydown(e: KeyboardEvent) {
  if (!props.open || !isTopDialog()) return;
  if (e.key === 'Escape' && props.closeOnEscape) {
    e.preventDefault();
    e.stopImmediatePropagation();
    emit('close');
    return;
  }
  if (e.key === 'Tab') {
    const items = getFocusable();
    if (items.length === 0) {
      e.preventDefault();
      return;
    }
    const first = items[0];
    const last = items[items.length - 1];
    const active = document.activeElement as HTMLElement | null;
    if (e.shiftKey) {
      if (!active || active === first || !panelRef.value?.contains(active)) {
        e.preventDefault();
        last.focus();
      }
    } else if (!active || active === last || !panelRef.value?.contains(active)) {
      e.preventDefault();
      first.focus();
    }
  }
}

watch(
  () => props.open,
  async (isOpen) => {
    if (isOpen) {
      previouslyFocused = document.activeElement as HTMLElement | null;
      pushDialog();
      window.addEventListener('keydown', onKeydown, true);
      await nextTick();
      if (!props.open || !isTopDialog()) return;
      const first = getFocusable()[0] ?? panelRef.value;
      first?.focus();
    } else {
      removeDialog();
      window.removeEventListener('keydown', onKeydown, true);
      previouslyFocused?.focus();
      previouslyFocused = null;
    }
  },
  { immediate: true },
);

onUnmounted(() => {
  removeDialog();
  window.removeEventListener('keydown', onKeydown, true);
});
</script>

<template>
  <Teleport to="body">
    <Transition name="dialog">
      <div
        v-if="open"
        :class="['fixed inset-0 flex items-center justify-center p-4 bg-black/55 backdrop-blur-xs', zIndexClass]"
        @click.self="closeOnBackdrop && emit('close')"
      >
        <div
          ref="panelRef"
          role="dialog"
          aria-modal="true"
          :aria-labelledby="labelledBy"
          :aria-label="labelledBy ? undefined : label"
          tabindex="-1"
          :class="panelClass"
          class="outline-hidden"
        >
          <slot />
        </div>
      </div>
    </Transition>
  </Teleport>
</template>
