<template>
  <AppDialog
    :open="show && Boolean(details)"
    labelled-by="conn-error-title"
    z-index-class="z-100"
    panel-class="surface-dialog w-full max-w-md flex flex-col max-h-[80vh]"
    @close="emit('dismiss')"
  >
    <template v-if="details">
      <div class="px-6 pt-6 pb-2">
        <h3 id="conn-error-title" class="text-lg font-bold text-on-surface">{{ details.title }}</h3>
      </div>

      <div class="px-6 py-2 overflow-y-auto flex-1 min-h-0 settings-scrollbar">
        <p class="text-sm text-on-surface-variant leading-relaxed select-text">{{ details.message }}</p>

        <div v-if="details.suggestions.length > 0" class="mt-4">
          <p class="text-xs font-bold text-primary mb-2">{{ $t('error.suggestionsTitle') }}</p>
          <ul class="space-y-1">
            <li
              v-for="(s, i) in details.suggestions"
              :key="i"
              class="text-xs text-on-surface-variant pl-2 leading-relaxed"
            >
              {{ s }}
            </li>
          </ul>
        </div>

        <div
          v-if="details.type === 'UnknownError'"
          class="mt-3 p-3 rounded-xl bg-surface-container border border-outline-variant/40"
        >
          <p class="text-xs text-on-surface-variant font-mono break-all select-text">
            {{ $t('error.technicalDetails') }} {{ details.originalMessage }}
          </p>
        </div>
      </div>

      <div class="px-6 py-4 flex items-center justify-end gap-2 border-t border-outline-variant/30">
        <button
          v-if="details.showHelp && details.helpUrl"
          type="button"
          class="px-4 py-2 rounded-xl text-sm font-medium text-primary hover:bg-primary/10 transition-colors"
          @click="openHelp(details.helpUrl)"
        >
          {{ $t('error.dialog.help') }}
        </button>
        <button
          v-if="details.showRetry"
          type="button"
          class="px-4 py-2 rounded-xl bg-primary hover:bg-primary/90 text-on-primary text-sm font-semibold shadow-sm transition-colors active:scale-95"
          @click="emit('retry')"
        >
          {{ $t('error.dialog.retry') }}
        </button>
        <button
          type="button"
          class="px-4 py-2 rounded-xl text-sm font-medium text-on-surface-variant hover:bg-surface-variant/60 transition-colors"
          @click="emit('dismiss')"
        >
          {{ $t('error.dialog.dismiss') }}
        </button>
      </div>
    </template>
  </AppDialog>
</template>

<script setup lang="ts">
import { openUrl } from '@/platform';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';
import type { ConnectionErrorDetails } from '../utils/connectionError';

defineProps<{
  show: boolean;
  details: ConnectionErrorDetails | null;
}>();

const emit = defineEmits<{
  dismiss: [];
  retry: [];
}>();

const openHelp = (url: string) => {
  void openUrl(url);
};
</script>
