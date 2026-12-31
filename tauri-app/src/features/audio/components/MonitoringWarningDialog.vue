<template>
  <AppDialog
    :open="show"
    labelled-by="monitoring-warning-title"
    z-index-class="z-100"
    panel-class="surface-dialog w-full max-w-sm flex flex-col"
    @close="cancel"
  >
    <div class="pt-6 pb-2 flex justify-center items-center">
      <div class="w-16 h-16 rounded-2xl bg-warning-container border border-warning/25 flex items-center justify-center">
        <Headphones class="w-8 h-8 text-warning" :stroke-width="1.75" aria-hidden="true" />
      </div>
    </div>

    <div class="px-6 pt-2 pb-2 text-center">
      <h3 id="monitoring-warning-title" class="text-lg font-bold text-on-surface">
        {{ $t('dialogs.monitoringWarning.title') }}
      </h3>
      <p class="text-sm text-on-surface-variant mt-2 leading-relaxed">
        {{ $t('dialogs.monitoringWarning.desc') }}
      </p>
    </div>

    <div class="px-6 py-4 flex flex-col gap-2">
      <button
        type="button"
        class="w-full py-2.5 rounded-xl bg-primary hover:bg-primary/90 text-on-primary font-semibold shadow-sm transition-colors active:scale-[0.98]"
        @click="confirm"
      >
        {{ $t('dialogs.monitoringWarning.confirm') }}
      </button>
      <button
        type="button"
        class="w-full py-2.5 rounded-xl bg-surface-container hover:bg-surface-container-high text-on-surface font-medium transition-colors active:scale-[0.98]"
        @click="cancel"
      >
        {{ $t('dialogs.cancel') }}
      </button>
    </div>

    <label class="px-6 pb-5 flex items-center gap-2.5 text-xs text-on-surface-variant cursor-pointer select-none">
      <button
        type="button"
        role="checkbox"
        :aria-checked="dontAskAgain"
        class="w-4 h-4 rounded border flex items-center justify-center transition-colors shrink-0"
        :class="
          dontAskAgain
            ? 'bg-primary border-primary'
            : 'bg-transparent border-outline hover:border-primary'
        "
        @click="dontAskAgain = !dontAskAgain"
      >
        <Check v-if="dontAskAgain" class="w-3 h-3 text-on-primary" :stroke-width="3" />
      </button>
      <span>{{ $t('dialogs.monitoringWarning.dontAskAgain') }}</span>
    </label>
  </AppDialog>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue';
import { Check, Headphones } from '@lucide/vue';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';

const props = defineProps<{ show: boolean }>();
const emit = defineEmits<{
  'update:show': [value: boolean];
  confirm: [dontAskAgain: boolean];
  cancel: [];
}>();

const dontAskAgain = ref(false);

watch(
  () => props.show,
  (v) => {
    if (v) dontAskAgain.value = false;
  },
);

function cancel() {
  emit('cancel');
  emit('update:show', false);
}

function confirm() {
  emit('confirm', dontAskAgain.value);
  emit('update:show', false);
}
</script>
