<template>
  <AppDialog
    :open="show"
    labelled-by="close-confirm-title"
    z-index-class="z-100"
    panel-class="surface-dialog w-full max-w-sm flex flex-col"
    @close="close"
  >
    <div class="px-6 pt-6 pb-2 text-center">
      <h3 id="close-confirm-title" class="text-lg font-bold text-on-surface">
        {{ $t('closeConfirm.title') }}
      </h3>
      <p class="text-sm text-on-surface-variant mt-2 leading-relaxed">
        {{ $t('closeConfirm.message') }}
      </p>
    </div>

    <div class="px-6 py-4 flex flex-col gap-2">
      <button
        type="button"
        class="w-full py-2.5 rounded-xl bg-primary hover:bg-primary/90 text-on-primary font-semibold shadow-sm transition-colors active:scale-[0.98]"
        @click="select('hide')"
      >
        {{ $t('closeConfirm.hide') }}
      </button>
      <button
        type="button"
        class="w-full py-2.5 rounded-xl bg-error hover:bg-error/90 text-on-error font-semibold shadow-sm transition-colors active:scale-[0.98]"
        @click="select('exit')"
      >
        {{ $t('closeConfirm.exit') }}
      </button>
    </div>

    <label class="px-6 pb-5 flex items-center gap-2.5 text-xs text-on-surface-variant cursor-pointer select-none">
      <button
        type="button"
        role="checkbox"
        :aria-checked="remember"
        class="w-4 h-4 rounded border flex items-center justify-center transition-colors shrink-0"
        :class="
          remember
            ? 'bg-primary border-primary'
            : 'bg-transparent border-outline hover:border-primary'
        "
        @click="remember = !remember"
      >
        <Check v-if="remember" class="w-3 h-3 text-on-primary" :stroke-width="3" />
      </button>
      <span>{{ $t('closeConfirm.remember') }}</span>
    </label>
  </AppDialog>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue';
import { Check } from '@lucide/vue';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';

const props = defineProps<{ show: boolean }>();
const emit = defineEmits<{
  'update:show': [value: boolean];
  select: [payload: { action: 'hide' | 'exit'; remember: boolean }];
}>();

const remember = ref(false);

watch(
  () => props.show,
  (v) => {
    if (v) remember.value = false;
  },
);

function close() {
  emit('update:show', false);
}

function select(action: 'hide' | 'exit') {
  emit('select', { action, remember: remember.value });
  emit('update:show', false);
}
</script>
