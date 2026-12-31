<template>
  <aside class="haze-surface h-full overflow-hidden" :aria-label="$t('app.monitoring.title')">
    <div class="settings-scrollbar h-full flex flex-col overflow-y-auto p-4 space-y-4">
      <div class="flex items-center gap-2">
        <ActivityIcon class="w-4 h-4 text-primary" aria-hidden="true" />
        <h3 class="text-xs font-bold text-on-surface uppercase tracking-wider">
          {{ $t('app.monitoring.title') }}
        </h3>
        <div class="grow" />
        <div class="w-2 h-2 rounded-full" :class="statusColor" aria-hidden="true" />
      </div>

      <div class="space-y-2">
        <div class="flex justify-between items-center text-xs">
          <span class="text-on-surface-variant font-medium">{{ $t('app.monitoring.rtt') }}</span>
          <span class="text-on-surface font-bold font-mono">
            {{ formatInt(metrics?.networkLatencyMs) }}
            <span class="text-[11px] text-on-surface-variant font-normal">ms</span>
          </span>
        </div>
        <div class="flex justify-between items-center text-xs">
          <span class="text-on-surface-variant font-medium">{{ $t('app.monitoring.jitter') }}</span>
          <span class="text-on-surface font-bold font-mono">
            {{ formatDecimal(metrics?.jitterMs) }}
            <span class="text-[11px] text-on-surface-variant font-normal">ms</span>
          </span>
        </div>
        <div class="flex justify-between items-center text-xs">
          <span class="text-on-surface-variant font-medium">{{ $t('app.monitoring.loss') }}</span>
          <span class="text-on-surface font-bold font-mono">
            {{ formatDecimal(metrics?.packetLossRate) }}
            <span class="text-[11px] text-on-surface-variant font-normal">%</span>
          </span>
        </div>
      </div>

      <div class="space-y-1.5">
        <div class="flex items-center gap-1.5">
          <TrendingUpIcon class="w-3.5 h-3.5 text-on-surface-variant" aria-hidden="true" />
          <span class="text-[11px] font-medium text-on-surface-variant">{{ $t('app.monitoring.trend') }}</span>
        </div>
        <div class="h-20 bg-surface-container-highest/50 rounded-xl overflow-hidden relative border border-outline-variant/30">
          <svg class="w-full h-full" viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true">
            <polyline
              :points="trendPoints"
              fill="none"
              class="stroke-primary"
              stroke-width="2"
              stroke-linecap="round"
              stroke-linejoin="round"
            />
          </svg>
        </div>
      </div>

      <div class="space-y-1.5">
        <div class="flex items-center gap-1.5">
          <WaveformIcon class="w-3.5 h-3.5 text-on-surface-variant" aria-hidden="true" />
          <span class="text-[11px] font-medium text-on-surface-variant">{{ $t('app.monitoring.waveform') }}</span>
        </div>
        <div class="h-16 bg-surface-container-highest/50 rounded-xl overflow-hidden relative flex items-center justify-center border border-outline-variant/30">
          <svg class="w-full h-full" preserveAspectRatio="none" viewBox="0 0 100 100" aria-hidden="true">
            <rect
              v-for="(val, index) in waveform"
              :key="index"
              :x="index * (100 / waveformSize)"
              :y="50 - val * 0.4"
              width="2"
              :height="Math.max(val * 0.8, 1)"
              class="fill-primary"
              rx="1"
            />
          </svg>
        </div>
      </div>

      <div class="space-y-1.5">
        <div class="flex items-center gap-1.5">
          <Settings2Icon class="w-3.5 h-3.5 text-on-surface-variant" aria-hidden="true" />
          <span class="text-[11px] font-medium text-on-surface-variant">{{ $t('app.monitoring.specs') }}</span>
        </div>
        <div class="bg-surface-container-highest/50 rounded-xl p-3 space-y-1.5 border border-outline-variant/30">
          <div class="flex justify-between items-center text-xs">
            <span class="text-on-surface-variant">{{ $t('app.monitoring.sampleRate') }}</span>
            <span class="text-on-surface font-mono font-medium">
              {{ metrics && metrics.sampleRate > 0 ? `${metrics.sampleRate} Hz` : '--' }}
            </span>
          </div>
          <div class="flex justify-between items-center text-xs">
            <span class="text-on-surface-variant">{{ $t('app.monitoring.bitrate') }}</span>
            <span class="text-on-surface font-mono font-medium">
              {{ metrics != null ? `${(metrics.bitrate / 1000).toFixed(0)} kbps` : '--' }}
            </span>
          </div>
          <div class="flex justify-between items-center text-xs">
            <span class="text-on-surface-variant">{{ $t('app.monitoring.totalLatency') }}</span>
            <span class="text-on-surface font-mono font-medium">
              {{ metrics != null ? `${metrics.latencyMs} ms` : '--' }}
            </span>
          </div>
          <div class="flex justify-between items-center text-xs">
            <span class="text-on-surface-variant">{{ $t('app.monitoring.buffer') }}</span>
            <span class="text-on-surface font-mono font-medium">
              {{ metrics != null ? `${metrics.bufferDurationMs} ms` : '--' }}
            </span>
          </div>
        </div>
      </div>
    </div>
  </aside>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted, onUnmounted } from 'vue';
import {
  Activity as ActivityIcon,
  TrendingUp as TrendingUpIcon,
  ActivitySquare as WaveformIcon,
  Settings2 as Settings2Icon,
} from '@lucide/vue';
import type { AudioMetrics } from '@/platform';

const props = defineProps<{
  serverState: string;
  audioLevel: number;
  metrics: AudioMetrics | null;
}>();

const statusColor = computed(() => {
  if (props.serverState === 'streaming') return 'bg-success shadow-[0_0_8px_hsl(var(--success)/0.6)]';
  if (props.serverState === 'connecting' || props.serverState === 'starting') return 'bg-warning animate-pulse';
  return 'bg-outline';
});

const formatInt = (val?: number | null) => (val == null ? '--' : String(Math.round(val)));
const formatDecimal = (val?: number | null) => (val == null ? '--' : val.toFixed(2));

const maxTrendPoints = 30;
const trendHistory = ref<number[]>([]);

// Watch the metrics object reference so constant latency samples still advance the chart.
watch(
  () => props.metrics,
  (next) => {
    if (next == null) return;
    trendHistory.value.push(next.latencyMs);
    if (trendHistory.value.length > maxTrendPoints) {
      trendHistory.value.shift();
    }
  },
);

const trendPoints = computed(() => {
  if (trendHistory.value.length === 0) return '';
  const maxVal = Math.max(...trendHistory.value, 100);
  const range = maxVal || 1;
  return trendHistory.value
    .map((val, i) => {
      const x = (i / (maxTrendPoints - 1)) * 100;
      const y = 100 - (val / range) * 100;
      return `${x},${y}`;
    })
    .join(' ');
});

const waveformSize = 33;
const waveform = ref<number[]>(Array(waveformSize).fill(0));

let waveformTimer: ReturnType<typeof setInterval> | null = null;
const stopWaveform = () => {
  if (waveformTimer !== null) {
    clearInterval(waveformTimer);
    waveformTimer = null;
  }
};

const startWaveform = () => {
  stopWaveform();
  if (props.serverState !== 'streaming') return;
  waveformTimer = setInterval(() => {
    waveform.value = [...waveform.value.slice(1), props.audioLevel];
  }, 100);
};

watch(
  () => props.serverState,
  (newVal) => {
    if (newVal === 'streaming') {
      startWaveform();
    } else {
      stopWaveform();
      waveform.value = Array(waveformSize).fill(0);
      trendHistory.value = [];
    }
  },
);

onMounted(startWaveform);
onUnmounted(stopWaveform);
</script>
