<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue';
import { useI18n } from 'vue-i18n';
import { ArrowRight, Ban, ChevronRight } from '@lucide/vue';
import { command, onEvent } from '@/platform';
import { useListeners } from '@/shared/lib/listeners';
import MD3Slider from '@/shared/components/ui/slider/MD3Slider.vue';
import AudioChainDialog from '@/features/audio/components/AudioChainDialog.vue';
import { chainStageLabel } from '@/features/audio/chain';
import { usePlugins } from '@/features/plugins/composables/usePlugins';
import { useAudioSettings } from '../../composables/useAudioSettings';
import { useOutputDevices } from '../../composables/useOutputDevices';
import DspCard from '../DspCard.vue';

const { t, locale } = useI18n();
const { settings, isAecSupported, aecRuntimeAvailable, aecReason, loadSettings } = useAudioSettings();
const { fetchDevices } = useOutputDevices();
const { plugins } = usePlugins();
const track = useListeners();

const showAudioChain = ref(false);
const nsTypes = [
  { id: 'PureVox', label: 'PureVox (AI)' },
  { id: 'RNNoise', label: 'RNNoise' },
  { id: 'Speexdsp', label: 'Speexdsp' },
];

const displayChain = computed(() =>
  isAecSupported.value
    ? settings.processingChain
    : settings.processingChain.filter((i) => i !== 'AEC'),
);

const chainItemLabel = (item: string) => chainStageLabel(item, t, plugins.value, locale.value);

// Event-driven spectrum canvas: renders only when new audio-spectrum frames arrive,
// caching canvas dimensions via ResizeObserver and theme colors outside the draw loop.
const spectrumCanvas = ref<HTMLCanvasElement | null>(null);
let rawSpectrum: number[] = new Array(64).fill(0);
let processedSpectrum: number[] = new Array(64).fill(0);
let canvasWidth = 0;
let canvasHeight = 0;
let primaryColor = '';
let variantColor = '';
let pendingFrame: number | null = null;
let resizeObserver: ResizeObserver | null = null;

function refreshCanvasMetrics() {
  const canvas = spectrumCanvas.value;
  if (!canvas) return;
  const rect = canvas.getBoundingClientRect();
  canvasWidth = rect.width;
  canvasHeight = rect.height;
  const dpr = window.devicePixelRatio || 1;
  const targetWidth = Math.max(1, Math.round(canvasWidth * dpr));
  const targetHeight = Math.max(1, Math.round(canvasHeight * dpr));
  if (canvas.width !== targetWidth || canvas.height !== targetHeight) {
    canvas.width = targetWidth;
    canvas.height = targetHeight;
    canvas.getContext('2d')?.setTransform(dpr, 0, 0, dpr, 0, 0);
  }
  const style = getComputedStyle(document.documentElement);
  primaryColor = `hsl(${style.getPropertyValue('--primary').trim()})`;
  variantColor = `hsl(${style.getPropertyValue('--surface-variant').trim()})`;
}

function drawSpectrumOnce() {
  pendingFrame = null;
  const canvas = spectrumCanvas.value;
  const ctx = canvas?.getContext('2d');
  if (!canvas || !ctx || canvasWidth <= 0 || canvasHeight <= 0) return;

  ctx.clearRect(0, 0, canvasWidth, canvasHeight);
  const gap = 2;
  const barWidth = canvasWidth / rawSpectrum.length;
  const effectiveBarWidth = Math.max(1, barWidth - gap);

  for (let i = 0; i < rawSpectrum.length; i++) {
    const rawH = (rawSpectrum[i] || 0) * canvasHeight;
    const procH = (processedSpectrum[i] || 0) * canvasHeight;
    if (rawH > 0.5) {
      ctx.fillStyle = variantColor;
      ctx.beginPath();
      ctx.roundRect(i * barWidth + gap / 2, canvasHeight - rawH, effectiveBarWidth, rawH, 2);
      ctx.fill();
    }
    if (procH > 0.5) {
      ctx.fillStyle = primaryColor;
      ctx.beginPath();
      ctx.roundRect(i * barWidth + gap / 2, canvasHeight - procH, effectiveBarWidth, procH, 2);
      ctx.fill();
    }
  }
}

function scheduleDraw() {
  if (pendingFrame !== null) return;
  pendingFrame = requestAnimationFrame(drawSpectrumOnce);
}

function setSpectrumStreaming(enabled: boolean) {
  void command('set_spectrum_streaming', { enabled }).catch((e) =>
    console.error('Failed to set spectrum streaming:', e),
  );
}

onMounted(async () => {
  if (spectrumCanvas.value) {
    refreshCanvasMetrics();
    resizeObserver = new ResizeObserver(() => {
      refreshCanvasMetrics();
      scheduleDraw();
    });
    resizeObserver.observe(spectrumCanvas.value);
  }

  await Promise.all([fetchDevices(), loadSettings()]);
  await track(
    onEvent('audio-spectrum', (payload) => {
      rawSpectrum = payload.raw;
      processedSpectrum = payload.processed;
      scheduleDraw();
    }),
  );
  setSpectrumStreaming(true);
});

onUnmounted(() => {
  resizeObserver?.disconnect();
  resizeObserver = null;
  if (pendingFrame !== null) {
    cancelAnimationFrame(pendingFrame);
    pendingFrame = null;
  }
  setSpectrumStreaming(false);
});
</script>

<template>
  <div class="space-y-4">
    <!-- Spectrum Analyzer -->
    <div class="surface-card space-y-3">
      <div class="flex justify-between items-center">
        <h4 class="font-semibold text-on-surface text-sm">{{ $t('settings.spectrum.title') }}</h4>
        <div class="flex gap-4">
          <div class="flex items-center gap-1.5">
            <div class="w-2.5 h-2.5 rounded-xs bg-surface-variant" aria-hidden="true" />
            <span class="text-[11px] text-on-surface-variant">{{ $t('settings.spectrum.raw') }}</span>
          </div>
          <div class="flex items-center gap-1.5">
            <div class="w-2.5 h-2.5 rounded-xs bg-primary" aria-hidden="true" />
            <span class="text-[11px] text-on-surface-variant">{{ $t('settings.spectrum.processed') }}</span>
          </div>
        </div>
      </div>
      <div class="w-full h-32 bg-surface-container rounded-xl overflow-hidden relative border border-outline-variant/30">
        <canvas ref="spectrumCanvas" class="w-full h-full" aria-hidden="true" />
      </div>
    </div>

    <!-- Amplifier (Gain) -->
    <div class="surface-card flex items-center gap-4">
      <span class="text-sm font-semibold text-on-surface whitespace-nowrap">
        {{ $t('settings.audioParams.gain') }}
      </span>
      <MD3Slider :min="-50" :max="50" :aria-label="$t('settings.audioParams.gain')" v-model="settings.gain" />
      <span class="text-xs font-mono w-14 text-right text-on-surface-variant">
        {{ settings.gain > 0 ? '+' : '' }}{{ settings.gain }} dB
      </span>
    </div>

    <!-- AEC -->
    <DspCard
      v-model="settings.aecEnabled"
      :title="$t('settings.audioParams.aec')"
      :desc="$t('settings.audioParams.aecDesc')"
      :disabled="!isAecSupported || !aecRuntimeAvailable"
    >
      <template #hint>
        <p
          v-if="aecReason === 'permission_denied'"
          class="text-xs text-warning mt-1 flex items-center gap-1"
        >
          <Ban class="w-3 h-3 shrink-0" />
          {{ $t('settings.audioParams.aecPermissionDenied') }}
        </p>
        <p v-else-if="!isAecSupported" class="text-xs text-on-surface-variant mt-1 flex items-center gap-1">
          <Ban class="w-3 h-3 shrink-0" />
          {{ $t('settings.audioParams.aecUnavailable') }}
        </p>
        <p v-else-if="!aecRuntimeAvailable" class="text-xs text-warning mt-1 flex items-center gap-1">
          <Ban class="w-3 h-3 shrink-0" />
          {{ $t('settings.audioParams.aecRuntimeUnavailable') }}
        </p>
      </template>
    </DspCard>

    <!-- Noise Suppression -->
    <DspCard v-model="settings.nsEnabled" :title="$t('settings.audioParams.noiseSuppression')">
      <div class="space-y-4">
        <div class="flex gap-2" role="radiogroup" :aria-label="$t('settings.audioParams.noiseSuppression')">
          <button
            v-for="type in nsTypes"
            :key="type.id"
            type="button"
            role="radio"
            :aria-checked="settings.nsType === type.id"
            class="px-3 py-1.5 rounded-full text-xs font-medium transition-colors"
            :class="
              settings.nsType === type.id
                ? 'bg-primary text-on-primary'
                : 'bg-surface-variant/45 text-on-surface hover:bg-surface-variant/75'
            "
            @click="settings.nsType = type.id"
          >
            {{ type.label }}
          </button>
        </div>
        <div class="flex items-center gap-4">
          <span class="text-xs text-on-surface-variant whitespace-nowrap">
            {{ $t('settings.audioParams.intensity') }}
          </span>
          <MD3Slider
            :min="0"
            :max="100"
            :aria-label="$t('settings.audioParams.intensity')"
            v-model="settings.nsIntensity"
          />
          <span class="text-xs font-mono w-9 text-right">{{ settings.nsIntensity }}%</span>
        </div>
      </div>
    </DspCard>

    <!-- Dereverb -->
    <DspCard v-model="settings.dereverbEnabled" :title="$t('settings.audioParams.dereverb')">
      <div class="flex items-center gap-4">
        <span class="text-xs text-on-surface-variant whitespace-nowrap">
          {{ $t('settings.audioParams.level') }}
        </span>
        <MD3Slider
          :min="0"
          :max="100"
          :aria-label="$t('settings.audioParams.level')"
          v-model="settings.dereverbLevel"
        />
        <span class="text-xs font-mono w-9 text-right">{{ settings.dereverbLevel }}%</span>
      </div>
    </DspCard>

    <!-- AGC -->
    <DspCard v-model="settings.agcEnabled" :title="$t('settings.audioParams.agc')">
      <div class="space-y-3">
        <div class="flex items-center gap-4">
          <span class="text-xs text-on-surface-variant w-20">{{ $t('settings.audioParams.target') }}</span>
          <MD3Slider :min="0" :max="32767" :aria-label="$t('settings.audioParams.target')" v-model="settings.agcTarget" />
          <span class="text-xs font-mono w-12 text-right">{{ settings.agcTarget }}</span>
        </div>
        <div class="flex items-center gap-4">
          <span class="text-xs text-on-surface-variant w-20">{{ $t('settings.audioParams.attack') }}</span>
          <MD3Slider :min="1" :max="100" :aria-label="$t('settings.audioParams.attack')" v-model="settings.agcAttack" />
          <span class="text-xs font-mono w-12 text-right">{{ (settings.agcAttack / 1000).toFixed(3) }}</span>
        </div>
        <div class="flex items-center gap-4">
          <span class="text-xs text-on-surface-variant w-20">{{ $t('settings.audioParams.decay') }}</span>
          <MD3Slider :min="1" :max="100" :aria-label="$t('settings.audioParams.decay')" v-model="settings.agcDecay" />
          <span class="text-xs font-mono w-12 text-right">{{ (settings.agcDecay / 10000).toFixed(4) }}</span>
        </div>
      </div>
    </DspCard>

    <!-- VAD -->
    <DspCard v-model="settings.vadEnabled" :title="$t('settings.audioParams.vad')">
      <div class="flex items-center gap-4">
        <span class="text-xs text-on-surface-variant whitespace-nowrap">
          {{ $t('settings.audioParams.threshold') }}
        </span>
        <MD3Slider
          :min="-100"
          :max="0"
          :aria-label="$t('settings.audioParams.threshold')"
          v-model="settings.vadThreshold"
        />
        <span class="text-xs font-mono w-14 text-right">{{ settings.vadThreshold }} dB</span>
      </div>
    </DspCard>

    <!-- Audio Processing Chain -->
    <button
      type="button"
      class="surface-card w-full text-left space-y-3 hover:bg-surface-container-high/60 transition-colors group"
      @click="showAudioChain = true"
    >
      <div class="flex items-center justify-between gap-3">
        <div>
          <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.audioChain.title') }}</h4>
          <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.audioChain.descPopup') }}</p>
        </div>
        <div class="w-8 h-8 rounded-full bg-surface-variant/50 flex items-center justify-center group-hover:bg-primary group-hover:text-on-primary transition-colors shrink-0">
          <ChevronRight class="w-4 h-4 text-on-surface-variant group-hover:text-on-primary transition-colors" />
        </div>
      </div>
      <div class="flex items-center gap-1.5 flex-wrap text-xs text-on-surface-variant font-medium pt-0.5">
        <template v-for="(item, index) in displayChain" :key="`${item}-${index}`">
          <span class="whitespace-nowrap">{{ chainItemLabel(item) }}</span>
          <ArrowRight v-if="index < displayChain.length - 1" class="w-3 h-3 shrink-0 opacity-60" aria-hidden="true" />
        </template>
      </div>
    </button>

    <!-- Output Buffer Size -->
    <div class="surface-card space-y-2">
      <div class="flex items-center justify-between gap-3">
        <div>
          <span class="text-sm font-semibold text-on-surface">{{ $t('settings.audioParams.bufferSize') }}</span>
          <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.audioParams.bufferSizeDesc') }}</p>
        </div>
        <span class="text-xs font-mono text-on-surface-variant font-medium whitespace-nowrap">
          {{ settings.outputBufferMs }} ms
        </span>
      </div>
      <div class="flex items-center gap-3">
        <span class="text-[11px] text-on-surface-variant shrink-0">{{ $t('settings.audioParams.bufferLow') }}</span>
        <MD3Slider
          :min="100"
          :max="1200"
          :step="100"
          :aria-label="$t('settings.audioParams.bufferSize')"
          v-model="settings.outputBufferMs"
        />
        <span class="text-[11px] text-on-surface-variant shrink-0">{{ $t('settings.audioParams.bufferHigh') }}</span>
      </div>
    </div>

    <AudioChainDialog
      :is-open="showAudioChain"
      :chain="settings.processingChain"
      @update:chain="settings.processingChain = $event"
      @close="showAudioChain = false"
    />
  </div>
</template>
