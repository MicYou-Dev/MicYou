<script setup lang="ts">
import { ref } from 'vue';
import { Copy, Users, CheckCircle2 } from '@lucide/vue';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';

const props = defineProps<{
  show: boolean;
  qrDataUrl: string;
  webUrl: string;
  clientCount: number;
}>();

const emit = defineEmits<{ dismiss: [] }>();
const copied = ref(false);

async function copyUrl() {
  try {
    await navigator.clipboard.writeText(props.webUrl);
    copied.value = true;
    setTimeout(() => {
      copied.value = false;
    }, 2000);
  } catch {}
}
</script>

<template>
  <AppDialog
    :open="show"
    labelled-by="qr-dialog-title"
    z-index-class="z-100"
    panel-class="surface-dialog w-full max-w-xs flex flex-col"
    @close="emit('dismiss')"
  >
    <div class="px-6 pt-5 pb-2 flex items-center justify-between">
      <h3 id="qr-dialog-title" class="text-base font-bold text-on-surface">
        {{ $t('app.web.dialogTitle') }}
      </h3>
      <span v-if="clientCount > 0" class="flex items-center gap-1 text-xs text-primary font-semibold">
        <Users class="w-3.5 h-3.5" aria-hidden="true" />
        {{ clientCount }}
      </span>
    </div>

    <div class="px-6 py-4 flex flex-col items-center gap-4">
      <div
        v-if="qrDataUrl"
        class="w-48 h-48 bg-white rounded-2xl flex items-center justify-center border border-outline-variant/50 shadow-inner overflow-hidden p-1.5"
      >
        <img :src="qrDataUrl" class="w-full h-full" :alt="$t('app.web.scanToConnect')" />
      </div>

      <p class="text-xs text-on-surface-variant text-center">{{ $t('app.web.scanToConnect') }}</p>

      <div class="w-full flex items-center gap-2 bg-surface-container rounded-xl px-3 py-2 border border-outline-variant/40">
        <span class="text-xs text-on-surface truncate flex-1 font-mono select-text">{{ webUrl }}</span>
        <button
          type="button"
          class="p-1.5 rounded-lg hover:bg-surface-variant/60 transition-colors shrink-0"
          :title="$t('app.web.copyUrl')"
          :aria-label="$t('app.web.copyUrl')"
          @click="copyUrl"
        >
          <Copy v-if="!copied" class="w-3.5 h-3.5 text-on-surface-variant" />
          <CheckCircle2 v-else class="w-3.5 h-3.5 text-success" />
        </button>
      </div>
    </div>

    <div class="px-6 py-3.5 flex items-center justify-end border-t border-outline-variant/30">
      <button
        type="button"
        class="px-4 py-2 rounded-xl text-sm font-medium text-on-surface-variant hover:bg-surface-variant/50 transition-colors"
        @click="emit('dismiss')"
      >
        {{ $t('app.web.close') }}
      </button>
    </div>
  </AppDialog>
</template>
