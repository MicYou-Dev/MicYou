<script setup lang="ts">
import { computed, ref, type Ref } from 'vue';
import { Link, Loader2, RefreshCw, Unlink } from '@lucide/vue';
import { useI18n } from 'vue-i18n';
import AudioRing from '@/features/audio/components/AudioRing.vue';
import type { ServerState } from '@/features/connection/composables/useServer';

const props = defineProps<{
  serverState: ServerState;
  audioLevel: Ref<number>;
}>();

const emit = defineEmits<{ toggle: [] }>();
const { t } = useI18n();
const btnRef = ref<HTMLButtonElement | null>(null);

const levelValue = computed(() => props.audioLevel.value);

const stateTitle = computed(() => {
  switch (props.serverState) {
    case 'streaming':
      return t('app.status.streaming');
    case 'connecting':
      return t('app.status.connecting');
    case 'starting':
      return t('app.status.starting');
    default:
      return t('app.status.ready');
  }
});

const buttonAriaLabel = computed(() =>
  props.serverState === 'idle' ? t('app.start') : t('app.stop'),
);

const idleButtonClass = computed(() => {
  if (props.serverState === 'starting') {
    return 'bg-secondary shadow-secondary/30 text-on-secondary';
  }
  if (props.serverState === 'connecting') {
    return 'bg-tertiary shadow-tertiary/30 text-on-tertiary';
  }
  return 'bg-primary shadow-primary/30 text-on-primary hover:shadow-primary/40';
});

const reducedMotion =
  typeof window !== 'undefined' &&
  window.matchMedia('(prefers-reduced-motion: reduce)').matches;

function handleClick() {
  if (!reducedMotion && btnRef.value) {
    btnRef.value.animate(
      [
        { transform: 'scale(1)' },
        { transform: 'scale(0.91)' },
        { transform: 'scale(1.04)' },
        { transform: 'scale(1)' },
      ],
      { duration: 280, easing: 'cubic-bezier(0.2, 0, 0, 1)' },
    );
  }
  emit('toggle');
}
</script>

<template>
  <section
    class="haze-surface rounded-2xl flex-1 flex flex-col items-center justify-center relative overflow-hidden transition-all duration-300"
    :aria-label="stateTitle"
  >
    <div class="relative w-64 h-64 flex items-center justify-center">
      <AudioRing v-if="serverState === 'streaming'" :level="levelValue">
        <div class="relative flex items-center justify-center">
          <div class="absolute inset-0 bg-error/30 rounded-full blur-md glow-breathe" aria-hidden="true" />
          <button
            ref="btnRef"
            type="button"
            class="relative z-10 w-[72px] h-[72px] rounded-full bg-error text-on-error flex items-center justify-center shadow-[0_0_16px_0] shadow-error/20 border border-white/10 transition-all duration-200 hover:bg-error/90 hover:shadow-[0_0_24px_4px] hover:shadow-error/30 active:scale-95"
            :aria-label="buttonAriaLabel"
            @click="handleClick"
          >
            <Unlink class="w-7 h-7" :stroke-width="2.5" />
          </button>
        </div>
      </AudioRing>

      <div v-else class="relative w-full h-full flex items-center justify-center">
        <button
          ref="btnRef"
          type="button"
          class="relative z-10 w-16 h-16 rounded-full flex items-center justify-center shadow-[0_0_24px_2px] border border-white/10 transition-all duration-200 hover:-translate-y-0.5 hover:shadow-[0_0_32px_6px] active:scale-95"
          :class="idleButtonClass"
          :aria-label="buttonAriaLabel"
          :aria-busy="serverState === 'starting' || serverState === 'connecting'"
          @click="handleClick"
        >
          <RefreshCw v-if="serverState === 'connecting'" class="w-7 h-7 animate-spin-slow" :stroke-width="2.5" />
          <Loader2 v-else-if="serverState === 'starting'" class="w-7 h-7 animate-spin" :stroke-width="2.5" />
          <Link v-else class="w-7 h-7" :stroke-width="2.5" />
        </button>
      </div>
    </div>
  </section>
</template>
