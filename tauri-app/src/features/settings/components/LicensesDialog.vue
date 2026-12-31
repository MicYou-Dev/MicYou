<template>
  <AppDialog
    :open="isOpen"
    labelled-by="licenses-dialog-title"
    panel-class="surface-dialog w-full max-w-xl flex flex-col max-h-[82vh]"
    @close="emit('close')"
  >
    <div class="flex justify-between items-center p-5 border-b border-outline-variant/40">
      <div>
        <h2 id="licenses-dialog-title" class="text-lg font-bold text-on-surface">
          {{ $t('dialogs.licenses.title') }}
        </h2>
        <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.about.licensesDesc') }}</p>
      </div>
      <button
        type="button"
        class="p-2 rounded-full hover:bg-surface-variant/60 transition-colors"
        :aria-label="$t('dialogs.close')"
        @click="emit('close')"
      >
        <X class="w-4 h-4 text-on-surface" />
      </button>
    </div>

    <div class="flex-1 overflow-y-auto p-6 settings-scrollbar select-text">
      <div class="license-report" v-html="cargoLicensesHtml" />
    </div>
  </AppDialog>
</template>

<script setup lang="ts">
import { X } from '@lucide/vue';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';
import cargoLicensesHtml from '@/generated/third-party-licenses.html?raw';

defineProps<{ isOpen: boolean }>();
const emit = defineEmits<{ close: [] }>();
</script>

<style scoped>
.license-report :deep(.license-summary) {
  margin-bottom: 1rem;
  color: hsl(var(--on-surface-variant));
  font-size: 0.75rem;
}

.license-report :deep(.license-summary h3) {
  color: hsl(var(--on-surface));
  font-size: 0.875rem;
  font-weight: 700;
}

.license-report :deep(.license-table) {
  width: 100%;
  border-collapse: collapse;
  font-size: 0.75rem;
}

.license-report :deep(.license-table th),
.license-report :deep(.license-table td) {
  border-bottom: 1px solid hsl(var(--outline-variant) / 0.45);
  padding: 0.5rem 0.375rem;
  text-align: left;
  vertical-align: top;
}

.license-report :deep(a),
.license-report :deep(summary) {
  color: hsl(var(--primary));
}

.license-report :deep(.license-texts) {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
  margin-top: 1.5rem;
}

.license-report :deep(details) {
  border: 1px solid hsl(var(--outline-variant) / 0.45);
  border-radius: 0.75rem;
  padding: 0.75rem;
}

.license-report :deep(summary) {
  cursor: pointer;
  font-size: 0.75rem;
  font-weight: 600;
}

.license-report :deep(pre) {
  margin-top: 0.75rem;
  overflow-x: auto;
  white-space: pre-wrap;
  color: hsl(var(--on-surface-variant));
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 0.6875rem;
  line-height: 1.45;
}
</style>
