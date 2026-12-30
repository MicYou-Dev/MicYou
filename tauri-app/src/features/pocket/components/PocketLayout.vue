<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from 'vue';
import {
  CheckCircle2,
  ChevronDown,
  Globe,
  Headphones,
  Link,
  Loader2,
  Mic,
  Minus,
  MoreHorizontal,
  QrCode,
  RefreshCw,
  Settings,
  Unlink,
  Volume2,
  VolumeX,
  Wifi,
  X,
} from '@lucide/vue';
import type { ConnectionMode } from '@/features/connection/composables/useServer';
import type { NetworkInterfaceInfo } from '@/platform';

const props = defineProps<{
  serverState: string;
  connectionMode: ConnectionMode;
  serverPort: number;
  webPort: number;
  displayIp: string;
  isAutoBind: boolean;
  selectedIp: string;
  networkInterfaces: NetworkInterfaceInfo[];
  isMuted: boolean;
  isMonitoringEnabled: boolean;
  isMacOS: boolean;
}>();

const emit = defineEmits<{
  toggleStream: [];
  selectIp: [ip: string, autoSelect: boolean];
  updateMode: [mode: ConnectionMode];
  updatePort: [port: number];
  updateWebPort: [port: number];
  toggleMute: [];
  toggleMonitoringEnabled: [];
  openQr: [];
  openSettings: [];
  minimize: [];
  close: [];
}>();

const activePanel = ref<'ip' | 'more' | null>(null);
const isBusyOrActive = computed(() => props.serverState !== 'idle');

const togglePanel = (panel: 'ip' | 'more') => {
  activePanel.value = activePanel.value === panel ? null : panel;
};
const closePanel = () => {
  activePanel.value = null;
};
const onKeydown = (e: KeyboardEvent) => {
  if (e.key === 'Escape') closePanel();
};

onMounted(() => {
  window.addEventListener('blur', closePanel);
  window.addEventListener('keydown', onKeydown);
});

onUnmounted(() => {
  window.removeEventListener('blur', closePanel);
  window.removeEventListener('keydown', onKeydown);
});

const modes: { value: ConnectionMode; icon: typeof Wifi; label: string }[] = [
  { value: 'wifi', icon: Wifi, label: 'Wi-Fi' },
  { value: 'usb', icon: Mic, label: 'USB' },
  { value: 'web', icon: Globe, label: 'Web' },
];

const statusColor = computed(() => {
  switch (props.serverState) {
    case 'streaming':
      return 'bg-success';
    case 'starting':
    case 'connecting':
      return 'bg-warning animate-pulse';
    default:
      return 'bg-outline';
  }
});

const buttonColor = computed(() => {
  switch (props.serverState) {
    case 'streaming':
      return 'bg-error text-on-error hover:bg-error/90';
    case 'starting':
      return 'bg-secondary text-on-secondary hover:bg-secondary/90';
    case 'connecting':
      return 'bg-tertiary text-on-tertiary hover:bg-tertiary/90';
    default:
      return 'bg-primary text-on-primary hover:bg-primary/90';
  }
});

const selectIp = (ip: string, autoSelect: boolean) => {
  emit('selectIp', ip, autoSelect);
  closePanel();
};

const openSettings = () => {
  closePanel();
  emit('openSettings');
};

const portValue = (e: Event) => Number((e.target as HTMLInputElement).value);
</script>

<template>
  <div class="w-max flex flex-col gap-1.5">
    <div data-blur-region class="h-10 flex items-center haze-surface rounded-2xl px-2.5 gap-1.5">
      <div v-if="isMacOS" class="macos-titlebar-spacer-pocket shrink-0" />

      <div class="w-2 h-2 rounded-full shrink-0 pointer-events-none ml-0.5" :class="statusColor" aria-hidden="true" />

      <button
        type="button"
        class="h-7 px-3 rounded-xl text-xs font-semibold flex items-center gap-1.5 transition-colors active:scale-95 shrink-0"
        :class="buttonColor"
        @click="emit('toggleStream')"
      >
        <RefreshCw v-if="serverState === 'connecting'" class="w-3.5 h-3.5 animate-spin-slow" />
        <Loader2 v-else-if="serverState === 'starting'" class="w-3.5 h-3.5 animate-spin" />
        <Unlink v-else-if="serverState === 'streaming'" class="w-3.5 h-3.5" />
        <Link v-else class="w-3.5 h-3.5" />
        <span>{{
          serverState === 'streaming'
            ? $t('app.status.stateStreaming')
            : serverState === 'connecting'
              ? $t('app.status.stateConnecting')
              : serverState === 'starting'
                ? $t('app.status.stateStarting')
                : $t('app.start')
        }}</span>
      </button>

      <button
        v-if="connectionMode === 'web' && serverState !== 'idle'"
        type="button"
        class="w-7 h-7 rounded-lg flex items-center justify-center bg-primary/15 text-primary hover:bg-primary/25 transition-colors shrink-0"
        :title="$t('app.web.dialogTitle')"
        :aria-label="$t('app.web.dialogTitle')"
        @click="emit('openQr')"
      >
        <QrCode class="w-3.5 h-3.5" />
      </button>

      <button
        type="button"
        class="flex items-center gap-1 px-2 py-1 rounded-lg transition-colors shrink-0 max-w-[124px]"
        :class="activePanel === 'ip' ? 'bg-surface-variant/70' : 'hover:bg-surface-variant/50'"
        aria-haspopup="menu"
        :aria-expanded="activePanel === 'ip'"
        @click="togglePanel('ip')"
      >
        <Globe class="w-3 h-3 text-primary shrink-0" aria-hidden="true" />
        <span class="text-xs font-mono font-medium text-on-surface truncate">{{ displayIp }}</span>
        <ChevronDown
          class="w-3 h-3 text-on-surface-variant shrink-0 transition-transform"
          :class="{ 'rotate-180': activePanel === 'ip' }"
          aria-hidden="true"
        />
      </button>

      <div class="w-px h-4 bg-outline-variant/60 shrink-0 pointer-events-none" aria-hidden="true" />

      <button
        type="button"
        class="w-7 h-7 rounded-lg flex items-center justify-center transition-colors shrink-0"
        :class="isMuted ? 'bg-error-container text-error' : 'hover:bg-surface-variant/60 text-on-surface-variant'"
        :aria-pressed="isMuted"
        :aria-label="isMuted ? $t('app.status.unmute') : $t('app.status.mute')"
        :title="isMuted ? $t('app.status.unmute') : $t('app.status.mute')"
        @click="emit('toggleMute')"
      >
        <VolumeX v-if="isMuted" class="w-3.5 h-3.5" />
        <Volume2 v-else class="w-3.5 h-3.5" />
      </button>

      <button
        type="button"
        class="w-7 h-7 rounded-lg flex items-center justify-center transition-colors shrink-0"
        :class="
          isMonitoringEnabled
            ? 'bg-primary-container text-primary'
            : 'hover:bg-surface-variant/60 text-on-surface-variant'
        "
        :aria-pressed="isMonitoringEnabled"
        :aria-label="isMonitoringEnabled ? $t('app.status.disableEarback') : $t('app.status.enableEarback')"
        :title="isMonitoringEnabled ? $t('app.status.disableEarback') : $t('app.status.enableEarback')"
        @click="emit('toggleMonitoringEnabled')"
      >
        <Headphones class="w-3.5 h-3.5" />
      </button>

      <button
        type="button"
        class="w-7 h-7 rounded-lg flex items-center justify-center transition-colors shrink-0"
        :class="activePanel === 'more' ? 'bg-surface-variant/70' : 'hover:bg-surface-variant/50'"
        aria-haspopup="menu"
        :aria-expanded="activePanel === 'more'"
        :aria-label="$t('settings.title')"
        @click="togglePanel('more')"
      >
        <MoreHorizontal class="w-3.5 h-3.5 text-on-surface-variant" />
      </button>

      <template v-if="!isMacOS">
        <div class="w-px h-4 bg-outline-variant/60 shrink-0 pointer-events-none" aria-hidden="true" />
        <button
          type="button"
          class="w-7 h-7 flex items-center justify-center rounded-full hover:bg-surface-variant/70 transition-colors shrink-0"
          :aria-label="$t('app.window.minimize')"
          @click="emit('minimize')"
        >
          <Minus class="w-3.5 h-3.5 text-on-surface" />
        </button>
        <button
          type="button"
          class="w-7 h-7 flex items-center justify-center rounded-full hover:bg-error/15 hover:text-error transition-colors shrink-0"
          :aria-label="$t('dialogs.close')"
          @click="emit('close')"
        >
          <X class="w-3.5 h-3.5 text-on-surface" />
        </button>
      </template>
    </div>

    <div
      v-if="activePanel === 'ip'"
      data-blur-region
      role="menu"
      class="popup-panel w-0 min-w-full max-h-60 overflow-y-auto overflow-x-hidden no-scrollbar p-1"
    >
      <button
        type="button"
        role="menuitemradio"
        :aria-checked="isAutoBind"
        class="w-full flex items-center gap-2 px-2.5 py-2 rounded-xl hover:bg-surface-variant/50 transition-colors text-left"
        @click="selectIp('', true)"
      >
        <Globe class="w-3.5 h-3.5 text-primary shrink-0" />
        <div class="flex-1 min-w-0 text-xs font-medium text-on-surface truncate">
          {{ $t('app.ipSelector.allInterfaces') }}
        </div>
        <CheckCircle2 v-if="isAutoBind" class="w-3.5 h-3.5 text-primary shrink-0" />
      </button>
      <button
        v-for="iface in networkInterfaces"
        :key="iface.ip"
        type="button"
        role="menuitemradio"
        :aria-checked="!isAutoBind && selectedIp === iface.ip"
        class="w-full flex items-center gap-2 px-2.5 py-2 rounded-xl hover:bg-surface-variant/50 transition-colors text-left"
        @click="selectIp(iface.ip, false)"
      >
        <Globe class="w-3.5 h-3.5 text-on-surface-variant shrink-0" />
        <div class="flex-1 min-w-0">
          <div class="text-xs font-mono font-medium text-on-surface truncate" :title="iface.ip">{{ iface.ip }}</div>
          <div class="text-[10px] text-on-surface-variant truncate">{{ iface.interface_name }}</div>
        </div>
        <CheckCircle2 v-if="!isAutoBind && selectedIp === iface.ip" class="w-3.5 h-3.5 text-primary shrink-0" />
      </button>
    </div>

    <div v-else-if="activePanel === 'more'" data-blur-region class="popup-panel w-0 min-w-full">
      <div class="px-3 py-2.5">
        <div class="text-[10px] text-on-surface-variant font-semibold mb-1.5 uppercase tracking-wider">
          {{ $t('app.connectionMode') }}
        </div>
        <div class="flex gap-1" role="radiogroup" :aria-label="$t('app.connectionMode')">
          <button
            v-for="mode in modes"
            :key="mode.value"
            type="button"
            role="radio"
            :aria-checked="connectionMode === mode.value"
            :disabled="isBusyOrActive"
            class="flex-1 flex flex-col items-center py-1.5 rounded-lg transition-colors text-[10px] font-semibold disabled:opacity-60"
            :class="
              connectionMode === mode.value
                ? 'bg-primary text-on-primary'
                : 'bg-surface-container text-on-surface-variant hover:bg-surface-variant/70'
            "
            @click="emit('updateMode', mode.value)"
          >
            <component :is="mode.icon" class="w-3.5 h-3.5 mb-0.5" />
            {{ mode.label }}
          </button>
        </div>
      </div>

      <div class="px-3 py-2.5 border-t border-outline-variant/40">
        <label for="pocket-port-input" class="block text-[10px] text-on-surface-variant font-semibold mb-1.5 uppercase tracking-wider">
          {{ $t('app.port') }}
        </label>
        <input
          v-if="connectionMode !== 'web'"
          id="pocket-port-input"
          :value="serverPort"
          :disabled="isBusyOrActive"
          type="number"
          min="1"
          max="65534"
          class="w-full bg-surface-container border border-outline-variant/50 rounded-lg px-2.5 py-1.5 text-xs font-mono text-on-surface disabled:opacity-60"
          @input="emit('updatePort', portValue($event))"
        />
        <input
          v-else
          id="pocket-port-input"
          :value="webPort"
          :disabled="isBusyOrActive"
          type="number"
          min="1"
          max="65535"
          class="w-full bg-surface-container border border-outline-variant/50 rounded-lg px-2.5 py-1.5 text-xs font-mono text-on-surface disabled:opacity-60"
          @input="emit('updateWebPort', portValue($event))"
        />
      </div>

      <div class="border-t border-outline-variant/40 p-1">
        <button
          type="button"
          class="w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl hover:bg-surface-variant/60 transition-colors text-left"
          @click="openSettings"
        >
          <Settings class="w-3.5 h-3.5 text-on-surface-variant" />
          <span class="text-xs font-medium text-on-surface">{{ $t('settings.title') }}</span>
        </button>
      </div>
    </div>
  </div>
</template>
