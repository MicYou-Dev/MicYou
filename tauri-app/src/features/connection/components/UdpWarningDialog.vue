<template>
  <AppDialog
    :open="show"
    labelled-by="udp-warning-title"
    z-index-class="z-100"
    panel-class="surface-dialog w-full max-w-md flex flex-col"
    @close="emit('close')"
  >
    <div class="pt-7 pb-3 flex justify-center items-center">
      <div class="w-16 h-16 rounded-2xl bg-error-container border border-error/25 flex items-center justify-center">
        <ShieldAlertIcon class="w-8 h-8 text-error" :stroke-width="1.75" aria-hidden="true" />
      </div>
    </div>

    <div class="px-7 pb-5 text-center space-y-3">
      <h3 id="udp-warning-title" class="text-lg font-bold text-on-surface">
        {{ $t('dialogs.udpWarning.title') }}
      </h3>
      <div class="bg-surface-container rounded-xl p-4 text-sm text-on-surface-variant text-left leading-relaxed border border-outline-variant/40">
        {{ $t('dialogs.udpWarning.desc', { port }) }}
      </div>
    </div>

    <div class="px-7 pb-7 flex flex-col gap-2.5">
      <button
        type="button"
        :disabled="allowing"
        class="w-full py-3 rounded-xl bg-primary hover:bg-primary/90 disabled:opacity-60 text-on-primary font-semibold shadow-sm transition-colors active:scale-[0.99] flex items-center justify-center gap-2"
        @click="handleAllowFirewall"
      >
        <Loader2 v-if="allowing" class="w-4 h-4 animate-spin" />
        {{ $t('dialogs.udpWarning.allowButton') }}
      </button>
      <button
        type="button"
        class="w-full py-2.5 rounded-xl bg-surface-container hover:bg-surface-container-high text-on-surface font-medium transition-colors text-sm"
        @click="emit('close')"
      >
        {{ $t('dialogs.close') }}
      </button>
    </div>
  </AppDialog>
</template>

<script setup lang="ts">
import { ref } from 'vue';
import { Loader2, ShieldAlert as ShieldAlertIcon } from '@lucide/vue';
import { command } from '@/platform';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';

defineProps<{
  show: boolean;
  port: number;
}>();

const emit = defineEmits<{ close: [] }>();
const allowing = ref(false);

async function handleAllowFirewall() {
  if (allowing.value) return;
  allowing.value = true;
  try {
    await command('allow_firewall');
  } catch (e) {
    console.error('allow_firewall failed:', e);
  } finally {
    allowing.value = false;
  }
  emit('close');
}
</script>
