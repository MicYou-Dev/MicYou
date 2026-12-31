<script setup lang="ts">
import { ref } from 'vue';
import { useI18n } from 'vue-i18n';
import AppDialog from './AppDialog.vue';

export interface ConfirmDialogOptions {
  title: string;
  message: string;
  confirmLabel?: string;
  cancelLabel?: string;
  destructive?: boolean;
  alertOnly?: boolean;
}

const props = defineProps<{
  open: boolean;
  title: string;
  message: string;
  confirmLabel?: string;
  cancelLabel?: string;
  destructive?: boolean;
  alertOnly?: boolean;
}>();

const emit = defineEmits<{
  confirm: [];
  cancel: [];
}>();

const { t } = useI18n();
const titleId = ref(`dialog-title-${Math.random().toString(36).slice(2, 8)}`);
</script>

<template>
  <AppDialog
    :open="open"
    :labelled-by="titleId"
    panel-class="surface-dialog w-full max-w-sm p-6"
    z-index-class="z-80"
    @close="emit('cancel')"
  >
    <h3 :id="titleId" class="text-base font-bold text-on-surface">{{ title }}</h3>
    <p class="mt-2 text-sm text-on-surface-variant leading-relaxed select-text whitespace-pre-line">
      {{ message }}
    </p>
    <div class="mt-6 flex justify-end gap-2">
      <button
        v-if="!alertOnly"
        type="button"
        class="rounded-xl px-4 py-2 text-xs font-medium text-on-surface-variant hover:bg-surface-variant/60 transition-colors"
        @click="emit('cancel')"
      >
        {{ cancelLabel || t('dialogs.cancel') }}
      </button>
      <button
        type="button"
        class="rounded-xl px-4 py-2 text-xs font-semibold transition-colors"
        :class="
          destructive
            ? 'bg-error text-on-error hover:bg-error/90'
            : 'bg-primary text-on-primary hover:bg-primary/90'
        "
        @click="emit('confirm')"
      >
        {{ confirmLabel || (alertOnly ? t('dialogs.close') : t('dialogs.confirm')) }}
      </button>
    </div>
  </AppDialog>
</template>
