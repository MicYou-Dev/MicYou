<template>
  <div class="flex flex-col gap-5 h-full">
    <div class="flex items-center justify-between">
      <h3 class="text-lg font-bold text-on-surface">{{ $t('settings.equalizer.title') }}</h3>
      <div class="flex items-center gap-3">
        <span class="text-sm font-medium text-on-surface-variant">{{ $t('settings.equalizer.enable') }}</span>
        <MD3Switch
          :model-value="config.enabled"
          :aria-label="$t('settings.equalizer.enable')"
          @update:model-value="(val) => (config.enabled = val)"
        />
      </div>
    </div>

    <div
      class="grid grid-cols-1 md:grid-cols-2 gap-4 transition-opacity"
      :class="{ 'opacity-50': !config.enabled }"
      :inert="!config.enabled"
    >
      <div class="surface-card">
        <h4 class="text-sm font-bold text-on-surface mb-3">{{ $t('settings.equalizer.presets') }}</h4>
        <Select
          :model-value="selectedPreset"
          :disabled="!config.enabled"
          @update:model-value="(val) => applyPreset(String(val))"
        >
          <SelectTrigger class="w-full bg-surface-container border-none shadow-none rounded-xl h-10 px-4 font-medium text-sm">
            <SelectValue />
          </SelectTrigger>
          <SelectContent class="rounded-xl bg-surface shadow-lg">
            <SelectGroup>
              <SelectItem value="Normal">{{ $t('settings.equalizer.presetNormal') }}</SelectItem>
              <SelectItem value="BrightVocal">{{ $t('settings.equalizer.presetBrightVocal') }}</SelectItem>
              <SelectItem value="DeepVoice">{{ $t('settings.equalizer.presetDeepVoice') }}</SelectItem>
              <SelectItem value="Podcast">{{ $t('settings.equalizer.presetPodcast') }}</SelectItem>
              <SelectItem value="VocalClarity">{{ $t('settings.equalizer.presetVocalClarity') }}</SelectItem>
              <SelectItem value="WarmVocal">{{ $t('settings.equalizer.presetWarmVocal') }}</SelectItem>
            </SelectGroup>
          </SelectContent>
        </Select>
      </div>

      <div class="surface-card flex flex-col justify-center">
        <div class="flex justify-between items-center mb-1">
          <h4 class="text-sm font-bold text-on-surface">{{ $t('settings.equalizer.preAmp') }}</h4>
          <span class="text-xs font-mono font-semibold text-primary">
            {{ config.preAmp > 0 ? '+' : '' }}{{ config.preAmp.toFixed(1) }} dB
          </span>
        </div>
        <MD3Slider
          v-model="config.preAmp"
          :min="-15"
          :max="15"
          :step="0.1"
          :disabled="!config.enabled"
          :aria-label="$t('settings.equalizer.preAmp')"
        />
        <div class="flex justify-between text-[10px] text-on-surface-variant">
          <span>-15 dB</span>
          <span>0 dB</span>
          <span>+15 dB</span>
        </div>
      </div>
    </div>

    <div
      class="surface-card rounded-3xl p-6 flex-1 flex flex-col min-h-[320px] relative overflow-hidden transition-opacity"
      :class="{ 'opacity-50': !config.enabled }"
      :inert="!config.enabled"
    >
      <div class="absolute left-3 top-12 bottom-12 flex flex-col justify-between text-[10px] text-on-surface-variant font-mono pointer-events-none z-10">
        <span>+15</span>
        <span>0</span>
        <span>-15</span>
      </div>

      <div class="absolute left-9 right-6 top-12 bottom-12 flex flex-col justify-between pointer-events-none z-0">
        <div class="w-full h-px bg-outline-variant/40" />
        <div class="w-full h-px border-t border-dashed border-primary/35" />
        <div class="w-full h-px bg-outline-variant/40" />
      </div>

      <div class="flex-1 flex flex-col ml-8 mr-2 relative z-10 py-6">
        <div class="flex-1 flex relative">
          <div class="absolute inset-0 pointer-events-none z-0">
            <svg class="w-full h-full overflow-visible" preserveAspectRatio="none" viewBox="0 0 100 100" aria-hidden="true">
              <path
                :d="svgPathLine"
                fill="none"
                stroke="hsl(var(--primary))"
                stroke-width="1.8"
                stroke-linecap="round"
                stroke-linejoin="round"
                vector-effect="non-scaling-stroke"
              />
            </svg>
          </div>

          <div v-for="(band, index) in bands" :key="band" class="flex-1 flex justify-center group z-10 relative">
            <div class="relative w-full h-full flex items-center justify-center">
              <input
                type="range"
                v-model.number="config.gains[index]"
                min="-15"
                max="15"
                step="0.1"
                :disabled="!config.enabled"
                :aria-label="`${formatBand(band)} Hz`"
                class="eq-slider peer absolute h-full w-6 appearance-none bg-transparent cursor-pointer"
              />
              <div class="absolute h-full w-1.5 bg-surface-variant/60 rounded-full pointer-events-none overflow-hidden group-hover:bg-surface-variant transition-colors">
                <div
                  v-if="config.gains[index] > 0"
                  class="absolute bottom-1/2 w-full bg-primary/50"
                  :style="{ height: `${(config.gains[index] / 15) * 50}%` }"
                />
                <div
                  v-else-if="config.gains[index] < 0"
                  class="absolute top-1/2 w-full bg-primary/50"
                  :style="{ height: `${(-config.gains[index] / 15) * 50}%` }"
                />
              </div>
              <div
                class="absolute w-4 h-4 bg-surface-bright border-2 border-primary rounded-full shadow-md pointer-events-none transition-transform group-hover:scale-110 peer-focus-visible:ring-2 peer-focus-visible:ring-primary peer-focus-visible:ring-offset-2"
                :style="{ bottom: `${50 + (config.gains[index] / 15) * 50}%`, transform: 'translateY(50%)' }"
              />
              <div class="text-[10px] font-mono text-primary opacity-0 group-hover:opacity-100 peer-focus-visible:opacity-100 transition-opacity absolute -top-5 whitespace-nowrap">
                {{ config.gains[index] > 0 ? '+' : '' }}{{ config.gains[index].toFixed(1) }}
              </div>
            </div>

            <div class="absolute -bottom-6 text-[10px] font-mono font-medium text-on-surface-variant group-hover:text-primary transition-colors text-center w-full">
              {{ formatBand(band) }}
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import type { EqualizerConfig } from '@/platform';
import MD3Switch from '@/shared/components/ui/switch/MD3Switch.vue';
import MD3Slider from '@/shared/components/ui/slider/MD3Slider.vue';
import { Select, SelectContent, SelectGroup, SelectItem, SelectTrigger, SelectValue } from '@/shared/components/ui/select';

const props = defineProps<{
  config: EqualizerConfig;
}>();

const bands = [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];
const formatBand = (freq: number) => (freq >= 1000 ? `${freq / 1000}k` : `${freq}`);

const presets: Record<string, number[]> = {
  Normal: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
  BrightVocal: [-2, -1, 0, 1, 2, 3, 4, 4, 3, 2],
  DeepVoice: [3, 4, 4, 3, 1, 0, -1, -2, -2, -1],
  Podcast: [2, 3, 2, 0, -1, -1, 1, 2, 3, 2],
  VocalClarity: [-1, -1, 0, 1, 2, 3, 4, 3, 2, 1],
  WarmVocal: [1, 2, 3, 2, 1, 0, -1, -1, 0, 1],
};

function detectPreset(gains: number[]): string {
  for (const [name, values] of Object.entries(presets)) {
    if (values.length === gains.length && values.every((v, i) => Math.abs(v - gains[i]) < 0.05)) {
      return name;
    }
  }
  return 'Normal';
}

const selectedPreset = ref(detectPreset(props.config.gains));

watch(
  () => props.config.gains,
  (gains) => {
    selectedPreset.value = detectPreset(gains);
  },
  { deep: true },
);

function applyPreset(presetKey: string) {
  selectedPreset.value = presetKey;
  const target = presets[presetKey];
  if (!target) return;
  for (let i = 0; i < target.length; i++) {
    props.config.gains[i] = target[i];
  }
}

function createSpline(points: { x: number; y: number }[]): string {
  if (points.length === 0) return '';
  if (points.length === 1) return `M ${points[0].x},${points[0].y}`;
  let d = `M ${points[0].x},${points[0].y}`;
  for (let i = 0; i < points.length - 1; i++) {
    const curr = points[i];
    const next = points[i + 1];
    const cx = (curr.x + next.x) / 2;
    d += ` C ${cx},${curr.y} ${cx},${next.y} ${next.x},${next.y}`;
  }
  return d;
}

const svgPathLine = computed(() =>
  createSpline(
    props.config.gains.map((gain, index) => ({
      x: (index + 0.5) * 10,
      y: 50 - (gain / 15) * 50,
    })),
  ),
);
</script>

<style scoped>
.eq-slider {
  writing-mode: vertical-lr;
  -webkit-appearance: slider-vertical;
  direction: rtl;
  opacity: 0;
  z-index: 10;
}

.eq-slider::-webkit-slider-thumb {
  width: 24px;
  height: 24px;
  cursor: pointer;
}

.eq-slider::-moz-range-thumb {
  width: 24px;
  height: 24px;
  cursor: pointer;
}
</style>
