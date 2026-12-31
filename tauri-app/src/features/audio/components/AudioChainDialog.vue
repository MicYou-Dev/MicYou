<template>
  <AppDialog
    :open="isOpen"
    labelled-by="audio-chain-dialog-title"
    panel-class="surface-dialog w-full max-w-sm max-h-[80vh] flex flex-col overflow-hidden"
    @close="close"
  >
    <div class="flex justify-between items-center p-5 pb-3 border-b border-outline-variant/40">
      <div>
        <h2 id="audio-chain-dialog-title" class="text-lg font-bold text-on-surface">
          {{ $t('settings.audioChain.title') }}
        </h2>
        <p class="text-xs text-on-surface-variant mt-0.5">
          {{ $t('settings.audioChain.descPopup') }}
        </p>
      </div>
      <div class="flex items-center gap-1">
        <button
          type="button"
          class="p-2 rounded-full hover:bg-surface-variant/60 transition-colors text-on-surface-variant hover:text-primary"
          :title="$t('settings.audioChain.reset')"
          :aria-label="$t('settings.audioChain.reset')"
          @click="resetChain"
        >
          <RotateCcw class="w-4 h-4" />
        </button>
        <button
          type="button"
          class="p-2 rounded-full hover:bg-surface-variant/60 transition-colors"
          :aria-label="$t('dialogs.close')"
          @click="close"
        >
          <X class="w-4 h-4 text-on-surface" />
        </button>
      </div>
    </div>

    <div class="p-5 overflow-y-auto min-h-0 settings-scrollbar">
      <div class="flex flex-col gap-2 relative" role="list">
        <div
          v-for="(item, index) in localChain"
          :key="`${item}-${index}`"
          role="listitem"
          :data-index="index"
          class="flex min-w-0 items-center bg-surface-container rounded-xl p-2.5 border transition-all shadow-xs group select-none relative"
          :class="
            draggedIndex === index
              ? 'opacity-40 border-primary scale-[0.98] pointer-events-none'
              : 'border-outline-variant/40 hover:border-primary/40'
          "
        >
          <div
            class="w-7 h-7 mr-1.5 flex items-center justify-center cursor-grab active:cursor-grabbing hover:bg-surface-variant/50 rounded-lg text-on-surface-variant group-hover:text-primary transition-colors touch-none"
            aria-hidden="true"
            @pointerdown.prevent="onPointerDown(index)"
          >
            <GripVertical class="w-4 h-4" />
          </div>

          <div class="w-6 h-6 rounded-full bg-surface flex items-center justify-center text-xs font-bold text-on-surface-variant mr-2.5 border border-outline-variant/50">
            {{ index + 1 }}
          </div>

          <div class="flex items-center gap-1.5 flex-1 min-w-0">
            <Puzzle v-if="isPluginNode(item)" class="w-3.5 h-3.5 shrink-0 text-primary" />
            <span class="text-sm font-semibold text-on-surface truncate">{{ chainLabel(item, index) }}</span>
          </div>

          <!-- Keyboard-accessible reorder controls -->
          <div class="flex items-center gap-0.5 ml-2 shrink-0">
            <button
              type="button"
              :disabled="index === 0"
              :aria-label="`Move ${chainLabel(item, index)} up`"
              class="w-6 h-6 rounded-md flex items-center justify-center text-on-surface-variant hover:bg-surface-variant/70 hover:text-on-surface disabled:opacity-30 disabled:pointer-events-none transition-colors"
              @click="moveItem(index, -1)"
            >
              <ChevronUp class="w-3.5 h-3.5" />
            </button>
            <button
              type="button"
              :disabled="index === localChain.length - 1"
              :aria-label="`Move ${chainLabel(item, index)} down`"
              class="w-6 h-6 rounded-md flex items-center justify-center text-on-surface-variant hover:bg-surface-variant/70 hover:text-on-surface disabled:opacity-30 disabled:pointer-events-none transition-colors"
              @click="moveItem(index, 1)"
            >
              <ChevronDown class="w-3.5 h-3.5" />
            </button>
          </div>
        </div>
      </div>
    </div>
  </AppDialog>
</template>

<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue';
import { ChevronDown, ChevronUp, GripVertical, Puzzle, RotateCcw, X } from '@lucide/vue';
import { useI18n } from 'vue-i18n';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';
import { usePlugins } from '@/features/plugins/composables/usePlugins';
import { useAecStatus } from '@/features/audio/composables/useAecStatus';
import {
  chainStageLabel,
  isPluginNode,
  normalizeChain,
  type ChainPlugin,
} from '@/features/audio/chain';

const props = defineProps<{ isOpen: boolean; chain: string[] }>();
const emit = defineEmits<{ close: []; 'update:chain': [chain: string[]] }>();

const { t, locale } = useI18n();
const isAecSupported = useAecStatus().aecSupported;
const localChain = ref<string[]>([]);
const pluginsState = usePlugins();

const activeDspPlugins = computed<ChainPlugin[]>(() =>
  pluginsState.plugins.value.filter((p) => p.kind === 'dsp' && p.enabled && p.loaded),
);

function chainLabel(item: string, index: number): string {
  const base = chainStageLabel(item, t, pluginsState.plugins.value, locale.value);
  if (!isPluginNode(item)) return base;
  const occurrence = localChain.value.slice(0, index).filter((node) => node === item).length;
  return occurrence > 0 ? `${base} #${occurrence + 1}` : base;
}

watch(
  () => props.isOpen,
  async (newVal) => {
    if (newVal) {
      await pluginsState.refresh();
      localChain.value = normalizeChain(props.chain, activeDspPlugins.value, isAecSupported.value);
    }
  },
);

function moveItem(index: number, delta: -1 | 1) {
  const target = index + delta;
  if (target < 0 || target >= localChain.value.length) return;
  const next = [...localChain.value];
  const [moved] = next.splice(index, 1);
  next.splice(target, 0, moved);
  localChain.value = next;
  emit('update:chain', next);
}

const draggedIndex = ref<number>(-1);

const onPointerDown = (index: number) => {
  draggedIndex.value = index;
  window.addEventListener('pointermove', onPointerMove, { passive: false });
  window.addEventListener('pointerup', onPointerUp);
  window.addEventListener('pointercancel', onPointerUp);
};

const onPointerMove = (e: PointerEvent) => {
  e.preventDefault();
  if (draggedIndex.value === -1) return;
  const el = document.elementFromPoint(e.clientX, e.clientY);
  const row = el?.closest('[data-index]');
  if (!row) return;
  const hoverIndex = parseInt(row.getAttribute('data-index') || '-1', 10);
  if (hoverIndex !== -1 && hoverIndex !== draggedIndex.value) {
    const next = [...localChain.value];
    const [dragged] = next.splice(draggedIndex.value, 1);
    next.splice(hoverIndex, 0, dragged);
    localChain.value = next;
    draggedIndex.value = hoverIndex;
  }
};

const onPointerUp = () => {
  if (draggedIndex.value !== -1) {
    emit('update:chain', localChain.value);
  }
  draggedIndex.value = -1;
  window.removeEventListener('pointermove', onPointerMove);
  window.removeEventListener('pointerup', onPointerUp);
  window.removeEventListener('pointercancel', onPointerUp);
};

onUnmounted(onPointerUp);

const close = () => emit('close');

const resetChain = () => {
  const defaultChain = [
    'AEC',
    'NoiseReduction',
    'Dereverb',
    'Equalizer',
    'Amplifier',
    'AGC',
    'VAD',
  ];
  localChain.value = normalizeChain(defaultChain, activeDspPlugins.value, isAecSupported.value);
  emit('update:chain', localChain.value);
};
</script>
