<script setup lang="ts">
import MacOSWindowSurface from '@/shared/components/MacOSWindowSurface.vue';
import { computed, defineAsyncComponent, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';
import { useStorage, onClickOutside } from '@vueuse/core';
import { useI18n } from 'vue-i18n';
import {
  ActivitySquare as MonitoringIcon,
  BatteryCharging,
  BatteryMedium,
  CheckCircle2,
  ChevronDown,
  Globe,
  Headphones,
  Loader2,
  Mic,
  Minus,
  QrCode as QrCodeIcon,
  RadioTower,
  Settings,
  Volume2,
  VolumeX,
  Wifi,
  X,
} from '@lucide/vue';

import { appWindow, command, onEvent, openUrl } from '@/platform';
import { setLocale } from '@/i18n';
import { askConfirm, showAlert, useConfirmDialog } from '@/shared/lib/confirm';
import { useListeners } from '@/shared/lib/listeners';
import { applyPlatformClasses, isMacOS } from '@/shared/lib/os';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';
import ConfirmDialog from '@/shared/components/ui/dialog/ConfirmDialog.vue';
import { useServer, type ConnectionMode } from './features/connection/composables/useServer';
import { useAudio } from './features/audio/composables/useAudio';
import { useTheme, saveUiPrefs } from './features/theme/composables/useTheme';
import { useWindow } from './features/window/composables/useWindow';
import { useTray } from './features/tray/useTray';
import { useWindowEffects } from './features/window/composables/useWindowEffects';
import { useWindowTransition } from './features/window/composables/useWindowTransition';
import { useAppMenu, type AppMenuState } from './features/window/composables/useAppMenu';
import { SETTINGS_REQUEST_KEY } from './features/settings/composables/useSettingsRequest';

import CenterConnectStage from './features/connection/components/CenterConnectStage.vue';
import ConnectionErrorDialog from './features/connection/components/ConnectionErrorDialog.vue';
import QrCodeDialog from './features/connection/components/QrCodeDialog.vue';
import MonitoringPanel from './features/audio/components/MonitoringPanel.vue';
import PocketLayout from './features/pocket/components/PocketLayout.vue';
import CloseConfirmDialog from './features/window/components/CloseConfirmDialog.vue';
import UdpWarningDialog from './features/connection/components/UdpWarningDialog.vue';
import MonitoringWarningDialog from './features/audio/components/MonitoringWarningDialog.vue';

import appIconSvg from './shared/assets/app_icon.svg?raw';

const OnboardingWizard = defineAsyncComponent(
  () => import('./features/onboarding/components/OnboardingWizard.vue'),
);

applyPlatformClasses();

const dragSurfaceClass = isMacOS ? 'cursor-default' : 'cursor-grab active:cursor-grabbing';
const { t, locale } = useI18n();

const audio = useAudio();
const server = useServer({ audioLevel: audio.audioLevel, isMuted: audio.isMuted });
const theme = useTheme();
const confirmDialog = useConfirmDialog();
onMounted(() => saveUiPrefs());

const startDrag = async (e: MouseEvent) => {
  if (e.button !== 0) return;
  const target = e.target as HTMLElement;
  if (target.closest('button, a, input, select, textarea, [role="button"]')) return;
  try {
    await command('start_window_drag');
  } catch {
    try {
      await appWindow.startDragging();
    } catch (err) {
      console.error('Drag failed:', err);
    }
  }
};

const showOnboarding = ref(localStorage.getItem('micyou_onboarding_completed') !== 'true');
const forceWelcome = ref(false);

const openSettings = async () => {
  try {
    await command('open_settings_window', { title: t('settings.title') });
  } catch (e) {
    console.error('open_settings_window failed:', e);
  }
};

const track = useListeners();
onMounted(() => {
  void track(
    onEvent('output-device-changed', (payload) => {
      server.outputDevice.value = payload;
    }),
  );
});

onMounted(async () => {
  try {
    if (await command('take_onboarding_reset')) {
      localStorage.removeItem('micyou_onboarding_completed');
      showOnboarding.value = true;
      forceWelcome.value = true;
    }
  } catch (e) {
    console.error('take_onboarding_reset failed:', e);
  }
});

const pocketMode = useStorage('micyou_pocket_mode', false);
const windowEffects = useWindowEffects({
  blur: computed(() => theme.uiStyle.value === 'style-glass'),
  shadowRadius: computed(() => (pocketMode.value ? null : 16)),
});
const rootRef = ref<HTMLElement | null>(null);
const transitionSurfaceRef = ref<HTMLElement | null>(null);
const transition = useWindowTransition(isMacOS ? transitionSurfaceRef : rootRef, {
  suspendEffects: windowEffects.suspend,
});
const win = useWindow({
  exit: transition.exit,
  enter: transition.enter,
  prepare: windowEffects.apply,
});

const ipMenuRef = ref<HTMLDivElement | null>(null);
onClickOutside(ipMenuRef, () => {
  server.showIpMenu.value = false;
});

const closeIpMenu = () => {
  server.showIpMenu.value = false;
};
const onKeydown = (e: KeyboardEvent) => {
  if (e.key === 'Escape' && server.showIpMenu.value) closeIpMenu();
};
onMounted(() => {
  window.addEventListener('blur', closeIpMenu);
  window.addEventListener('keydown', onKeydown);
});
onUnmounted(() => {
  window.removeEventListener('blur', closeIpMenu);
  window.removeEventListener('keydown', onKeydown);
});

const streamingRef = computed(() => server.isStreaming(server.serverState.value));
const visibilityRef = computed(() => !win.isHidden.value);

async function switchRunMode(target: 'cli' | 'tui') {
  const ok = await askConfirm({
    title: t('settings.runMode.title'),
    message: t(target === 'cli' ? 'settings.runMode.confirmSwitch' : 'settings.runMode.confirmSwitchTui'),
  });
  if (!ok) return;
  try {
    await command(target === 'cli' ? 'switch_to_cli' : 'switch_to_tui');
    await win.exitApp();
  } catch (e) {
    console.error(`switch_to_${target} failed:`, e);
    await showAlert(t('settings.runMode.switchFailed'), String(e));
  }
}

async function applyUpdateChoice(device: string) {
  server.outputDevice.value = device;
  try {
    const prefs = await command('get_server_prefs');
    await command('save_server_prefs', {
      prefs: { ...prefs, outputDevice: device === 'auto' ? '' : device },
    });
  } catch (e) {
    console.error('save_server_prefs failed:', e);
  }
}

useTray(
  {
    onShow: async () => {
      if (win.isHidden.value || (await appWindow.isMinimized())) {
        await win.showMainWindow();
      } else {
        await win.hideMainWindow();
      }
    },
    onToggleStream: () => server.toggleStreaming(),
    onExit: () => win.exitApp(),
    onSwitchCli: () => switchRunMode('cli'),
    onSwitchTui: () => switchRunMode('tui'),
  },
  visibilityRef,
  streamingRef,
);

const openSettingsAt = async (section?: string) => {
  if (section) localStorage.setItem(SETTINGS_REQUEST_KEY, section);
  await openSettings();
};

const changeLanguage = (code: string) => {
  localStorage.setItem('micyou_language', code);
  void setLocale(code);
  saveUiPrefs(code);
};

const appMenuState = computed<AppMenuState>(() => ({
  windowVisible: !win.isHidden.value,
  isStreaming: streamingRef.value,
  isMuted: audio.isMuted.value,
  isMonitoring: audio.isMonitoringEnabled.value,
  pocketMode: pocketMode.value,
  connectionMode: server.connectionMode.value,
  isAutoBind: server.isAutoBind.value,
  selectedIp: server.selectedIp.value,
  interfaces: server.networkInterfaces.value.map((i) => ({ ip: i.ip, name: i.interface_name })),
  language: locale.value,
}));

const WEBSITE_URL = 'https://micyou.top/';
const DOCS_URL = 'https://micyou.top/docs/quick-start';
const GITHUB_URL = 'https://github.com/MicYou-Dev/MicYou';
const ISSUES_URL = 'https://github.com/MicYou-Dev/MicYou/issues/new';

const openExternal = (url: string) => {
  void openUrl(url).catch((e) => console.error('openUrl failed:', e));
};

useAppMenu(
  {
    onAbout: () => openSettingsAt('about'),
    onSettings: () => openSettings(),
    onToggleStream: () => server.toggleStreaming(),
    onToggleWindow: async () => {
      if (win.isHidden.value) {
        await win.showMainWindow();
      } else {
        await win.hideMainWindow();
      }
    },
    onToggleMute: () => audio.toggleMute(),
    onToggleMonitoring: () => audio.toggleMonitoringEnabled(),
    onMode: (mode) => {
      server.connectionMode.value = mode as ConnectionMode;
    },
    onInterface: (ip, auto) => {
      server.selectIp(auto ? '' : ip, auto);
    },
    onTogglePocket: () => {
      pocketMode.value = !pocketMode.value;
    },
    onSwitchCli: () => switchRunMode('cli'),
    onSwitchTui: () => switchRunMode('tui'),
    onLanguage: (code) => changeLanguage(code),
    onWebsite: () => openExternal(WEBSITE_URL),
    onDocs: () => openExternal(DOCS_URL),
    onGithub: () => openExternal(GITHUB_URL),
    onIssues: () => openExternal(ISSUES_URL),
    onSponsors: () => openSettingsAt('sponsors'),
    onOpenLogDir: async () => {
      try {
        await command('open_log_dir');
      } catch (e) {
        console.error('open_log_dir failed:', e);
      }
    },
    onExportLog: async () => {
      try {
        await command('export_log');
      } catch (e) {
        console.error('export_log failed:', e);
      }
    },
  },
  appMenuState,
);

onMounted(() => void win.launch());

const pocketModalOpen = computed(
  () =>
    showOnboarding.value ||
    win.showCloseConfirm.value ||
    server.showErrorDialog.value ||
    server.showQrDialog.value ||
    server.showDeviceSelector.value ||
    server.showIpSwitchConfirm.value ||
    audio.showUdpWarning.value ||
    audio.showMonitoringWarning.value ||
    Boolean(confirmDialog.activeDialog.value),
);

const FULL_SIZE = { width: 800, height: 600 };
const POCKET_PADDING = 12;
const POCKET_MIN_WIDTH = 240;

const pocketContentRef = ref<HTMLElement | null>(null);
let pocketObserver: ResizeObserver | null = null;
let pocketRaf = 0;

async function applyFullSize() {
  try {
    await appWindow.setFixedSize(FULL_SIZE.width, FULL_SIZE.height);
  } catch (e) {
    console.error('Failed to resize window:', e);
  }
}

async function resizePocketToContent() {
  const el = pocketContentRef.value;
  if (!el) return;
  const rect = el.getBoundingClientRect();
  try {
    await appWindow.setFixedSize(
      Math.max(Math.ceil(rect.width + POCKET_PADDING), POCKET_MIN_WIDTH),
      Math.ceil(rect.height + POCKET_PADDING),
    );
  } catch (e) {
    console.error('Failed to resize pocket window:', e);
  }
}

function startPocketObserver() {
  stopPocketObserver();
  const el = pocketContentRef.value;
  if (!el) return;
  pocketObserver = new ResizeObserver(() => {
    if (pocketModalOpen.value) return;
    if (pocketRaf) cancelAnimationFrame(pocketRaf);
    pocketRaf = requestAnimationFrame(() => void resizePocketToContent());
  });
  pocketObserver.observe(el);
}

function stopPocketObserver() {
  pocketObserver?.disconnect();
  pocketObserver = null;
  if (pocketRaf) cancelAnimationFrame(pocketRaf);
  pocketRaf = 0;
}

const mainHeader = ref<HTMLElement | null>(null);
let headerObserver: ResizeObserver | undefined;
watch(mainHeader, (header) => {
  headerObserver?.disconnect();
  if (!isMacOS || !header) return;
  headerObserver = new ResizeObserver(() => void applyWindowControlLayout('full'));
  headerObserver.observe(header);
});
onUnmounted(() => headerObserver?.disconnect());

async function applyWindowControlLayout(mode: 'full' | 'pocket') {
  if (!isMacOS) return;
  try {
    const header = mode === 'full' ? mainHeader.value : null;
    const rect = header?.getBoundingClientRect();
    const style = header ? getComputedStyle(header) : undefined;
    await command('apply_macos_window_layout', {
      mode,
      centerY: rect ? rect.top + rect.height / 2 : undefined,
      insetX:
        rect && style
          ? rect.left + parseFloat(style.borderLeftWidth) + parseFloat(style.paddingLeft)
          : undefined,
    });
  } catch (e) {
    console.error('apply_macos_window_layout failed:', e);
  }
}

async function enterPocketLayout() {
  await nextTick();
  startPocketObserver();
  await resizePocketToContent();
}

watch(
  pocketMode,
  async (isPocket, wasPocket) => {
    if (isPocket) {
      if (pocketModalOpen.value) await applyFullSize();
      else await enterPocketLayout();
    } else {
      stopPocketObserver();
      if (wasPocket) await applyFullSize();
    }
    await applyWindowControlLayout(isPocket ? 'pocket' : 'full');
  },
  { immediate: true },
);

watch(pocketModalOpen, async (open) => {
  if (!pocketMode.value) return;
  if (open) {
    stopPocketObserver();
    await applyFullSize();
  } else {
    await enterPocketLayout();
  }
});

const dockBadge = computed(() => {
  if (!isMacOS || server.serverState.value !== 'streaming') return null;
  return String(Math.max(server.webClientCount.value, 1));
});

watch(
  dockBadge,
  async (label) => {
    try {
      await command('set_dock_badge', { label });
    } catch (e) {
      console.error('set_dock_badge failed:', e);
    }
  },
  { immediate: true },
);

onUnmounted(() => {
  stopPocketObserver();
});

const connectionModes: { id: ConnectionMode; label: string; icon: typeof Wifi }[] = [
  { id: 'wifi', label: 'Wi-Fi', icon: Wifi },
  { id: 'usb', label: 'USB', icon: Mic },
  { id: 'web', label: 'Web', icon: Globe },
];
</script>

<template>
  <OnboardingWizard
    v-if="showOnboarding"
    :visible="showOnboarding"
    :force-welcome="forceWelcome"
    @complete="showOnboarding = false"
    @set-output-device="applyUpdateChoice"
  />
  <div
    ref="rootRef"
    class="relative w-full h-screen overflow-hidden overscroll-none text-foreground bg-transparent origin-center"
  >
    <div v-if="!pocketMode" data-blur-region class="absolute inset-0 -z-10 rounded-2xl bg-surface-container" />

    <MacOSWindowSurface surface-class="absolute inset-0" :element-ref="(el) => (transitionSurfaceRef = el)">
      <!-- Pocket Mode -->
      <div v-if="pocketMode" class="pocket-root p-1.5">
        <div ref="pocketContentRef" class="w-max" :class="dragSurfaceClass" @mousedown="startDrag">
          <PocketLayout
            :server-state="server.serverState.value"
            :connection-mode="server.connectionMode.value"
            :server-port="server.serverPort.value"
            :web-port="server.webPort.value"
            :display-ip="server.displayIp.value"
            :is-auto-bind="server.isAutoBind.value"
            :selected-ip="server.selectedIp.value"
            :network-interfaces="server.networkInterfaces.value"
            :is-muted="audio.isMuted.value"
            :is-monitoring-enabled="audio.isMonitoringEnabled.value"
            :is-mac-o-s="isMacOS"
            @toggle-stream="server.toggleStreaming"
            @select-ip="(ip, auto) => server.selectIp(ip, auto)"
            @update-mode="(m) => (server.connectionMode.value = m)"
            @update-port="(p) => (server.serverPort.value = p)"
            @update-web-port="(p) => (server.webPort.value = p)"
            @toggle-mute="audio.toggleMute"
            @toggle-monitoring-enabled="audio.toggleMonitoringEnabled"
            @open-qr="server.showQrDialog.value = true"
            @open-settings="openSettings"
            @minimize="win.minimizeWindow"
            @close="win.requestClose"
          />
        </div>
      </div>

      <!-- Full Mode -->
      <div v-else class="absolute inset-0 flex flex-col p-3 gap-3">
        <!-- Header Bar -->
        <header
          ref="mainHeader"
          class="haze-surface rounded-2xl flex justify-between items-center px-4 py-2.5 shrink-0 relative z-30"
          :class="dragSurfaceClass"
          @mousedown="startDrag"
        >
          <div class="flex items-center gap-3">
            <div v-if="isMacOS" class="macos-titlebar-spacer shrink-0" />
            <div
              class="w-8 h-8 text-primary pointer-events-none [&>svg]:w-full [&>svg]:h-full"
              aria-hidden="true"
              v-html="appIconSvg"
            />
            <div class="flex flex-col pointer-events-none select-none">
              <span class="text-sm font-extrabold text-primary leading-tight">MicYou Desktop</span>
              <span class="text-[11px] text-on-surface-variant font-medium leading-tight">Server</span>
            </div>
          </div>

          <div class="flex items-center gap-2.5">
            <!-- Network Interface Selector -->
            <div class="relative" ref="ipMenuRef">
              <button
                type="button"
                class="flex items-center gap-1.5 bg-surface-variant/45 hover:bg-surface-variant/70 transition-colors px-3 py-1.5 rounded-full border border-outline-variant/40 text-xs font-medium text-on-surface"
                aria-haspopup="menu"
                :aria-expanded="server.showIpMenu.value"
                :aria-label="t('app.ipSelector.allInterfaces')"
                @click="server.showIpMenu.value = !server.showIpMenu.value"
              >
                <Globe class="w-3.5 h-3.5 text-primary shrink-0" aria-hidden="true" />
                <span class="font-mono">{{ server.displayIp.value }}</span>
                <ChevronDown
                  class="w-3.5 h-3.5 text-on-surface-variant transition-transform"
                  :class="{ 'rotate-180': server.showIpMenu.value }"
                  aria-hidden="true"
                />
              </button>

              <Transition
                enter-active-class="transition ease-out duration-150"
                enter-from-class="opacity-0 scale-95 -translate-y-1"
                enter-to-class="opacity-100 scale-100 translate-y-0"
                leave-active-class="transition ease-in duration-100"
                leave-from-class="opacity-100 scale-100 translate-y-0"
                leave-to-class="opacity-0 scale-95 -translate-y-1"
              >
                <div
                  v-if="server.showIpMenu.value"
                  role="menu"
                  class="popup-panel absolute right-0 top-full mt-1.5 w-64 z-50"
                >
                  <div class="max-h-64 overflow-y-auto overflow-x-hidden no-scrollbar p-1">
                    <button
                      type="button"
                      role="menuitemradio"
                      :aria-checked="server.isAutoBind.value"
                      class="w-full flex items-center gap-3 px-3 py-2 rounded-xl hover:bg-surface-variant/50 transition-colors text-left"
                      @click="server.selectIp('', true)"
                    >
                      <div class="flex-1 min-w-0">
                        <div class="text-xs font-semibold text-on-surface">
                          {{ t('app.ipSelector.allInterfaces') }}
                        </div>
                        <div class="text-[11px] text-on-surface-variant mt-0.5">
                          {{ t('app.ipSelector.allInterfacesDesc') }}
                        </div>
                      </div>
                      <CheckCircle2 v-if="server.isAutoBind.value" class="w-4 h-4 text-primary shrink-0" />
                    </button>

                    <button
                      v-for="iface in server.networkInterfaces.value"
                      :key="iface.ip"
                      type="button"
                      role="menuitemradio"
                      :aria-checked="!server.isAutoBind.value && server.selectedIp.value === iface.ip"
                      class="w-full flex items-center gap-3 px-3 py-2 rounded-xl hover:bg-surface-variant/50 transition-colors text-left"
                      @click="server.selectIp(iface.ip, false)"
                    >
                      <div class="flex-1 min-w-0">
                        <div class="text-xs font-semibold font-mono text-on-surface truncate" :title="iface.ip">
                          {{ iface.ip }}
                        </div>
                        <div class="text-[11px] text-on-surface-variant mt-0.5 truncate">
                          {{ iface.interface_name }}
                        </div>
                      </div>
                      <CheckCircle2
                        v-if="!server.isAutoBind.value && server.selectedIp.value === iface.ip"
                        class="w-4 h-4 text-primary shrink-0"
                      />
                    </button>
                  </div>
                </div>
              </Transition>
            </div>

            <!-- Window Controls (non-macOS) -->
            <div v-if="!isMacOS" class="flex items-center gap-1 ml-1">
              <button
                type="button"
                class="w-7 h-7 flex items-center justify-center rounded-full hover:bg-surface-variant/70 transition-colors"
                :aria-label="$t('app.window.minimize')"
                :title="$t('app.window.minimize')"
                @click="win.minimizeWindow()"
              >
                <Minus class="w-4 h-4 text-on-surface" />
              </button>
              <button
                type="button"
                class="w-7 h-7 flex items-center justify-center rounded-full hover:bg-error/15 hover:text-error transition-colors"
                :aria-label="$t('dialogs.close')"
                :title="$t('dialogs.close')"
                @click="win.requestClose()"
              >
                <X class="w-4 h-4 text-on-surface" />
              </button>
            </div>
          </div>
        </header>

        <!-- Main Workspace -->
        <main class="relative flex flex-1 gap-3 min-h-0">
          <!-- Left Configuration Column -->
          <div
            class="flex flex-col gap-3 transition-all duration-300"
            :class="audio.showMonitoringPanel.value ? 'w-[29%]' : 'w-[37%]'"
          >
            <!-- Connection Mode Card -->
            <div class="haze-surface rounded-2xl p-3.5 flex flex-col gap-2.5">
              <span class="text-xs text-on-surface-variant font-semibold">{{ $t('app.connectionMode') }}</span>
              <div class="grid grid-cols-3 gap-1.5" role="radiogroup" :aria-label="$t('app.connectionMode')">
                <button
                  v-for="m in connectionModes"
                  :key="m.id"
                  type="button"
                  role="radio"
                  :aria-checked="server.connectionMode.value === m.id"
                  :disabled="streamingRef"
                  class="flex flex-col items-center justify-center py-2.5 rounded-xl transition-all duration-200 disabled:opacity-60"
                  :class="
                    server.connectionMode.value === m.id
                      ? 'bg-primary text-on-primary shadow-sm shadow-primary/30'
                      : 'bg-surface-variant/45 text-on-surface-variant hover:bg-surface-variant/70'
                  "
                  @click="server.connectionMode.value = m.id"
                >
                  <component :is="m.icon" class="w-4 h-4 mb-1" aria-hidden="true" />
                  <span class="text-[11px] font-semibold">{{ m.label }}</span>
                </button>
              </div>
            </div>

            <!-- Port / Web QR Card -->
            <div class="haze-surface rounded-2xl p-3.5 flex flex-col gap-2">
              <label for="main-port-input" class="text-xs text-on-surface-variant font-semibold">
                {{ $t('app.port') }}
              </label>
              <input
                v-if="server.connectionMode.value !== 'web'"
                id="main-port-input"
                v-model.number="server.serverPort.value"
                type="number"
                min="1"
                max="65534"
                :disabled="streamingRef"
                class="w-full bg-surface-variant/45 hover:bg-surface-variant/65 border border-outline-variant/45 rounded-xl px-3 py-2 text-sm font-mono text-on-surface disabled:opacity-60 transition-colors"
              />
              <template v-else>
                <input
                  v-if="server.serverState.value === 'idle'"
                  id="main-port-input"
                  v-model.number="server.webPort.value"
                  type="number"
                  min="1"
                  max="65535"
                  class="w-full bg-surface-variant/45 hover:bg-surface-variant/65 border border-outline-variant/45 rounded-xl px-3 py-2 text-sm font-mono text-on-surface transition-colors"
                />
                <button
                  v-else
                  type="button"
                  class="w-full flex items-center justify-center gap-2 py-2.5 rounded-xl bg-primary/12 text-primary text-xs font-semibold hover:bg-primary/20 active:scale-[0.98] transition-all"
                  @click="server.showQrDialog.value = true"
                >
                  <QrCodeIcon class="w-4 h-4" />
                  <span>{{
                    server.qrDataUrl.value
                      ? $t('app.web.scanToConnect')
                      : $t('app.status.connectingDesc', { port: server.webPort.value })
                  }}</span>
                </button>
                <span
                  v-if="server.serverState.value !== 'idle' && server.webClientCount.value > 0"
                  class="text-xs text-primary font-semibold text-center"
                >
                  {{ $t('app.web.clientsConnected', { count: server.webClientCount.value }) }}
                </span>
              </template>
            </div>

            <!-- Status Card -->
            <div class="haze-surface rounded-2xl p-4 flex-1 flex flex-col items-center justify-center text-center gap-3" aria-live="polite">
              <div
                class="w-12 h-12 rounded-full flex items-center justify-center transition-colors duration-300"
                :class="
                  server.serverState.value === 'streaming'
                    ? 'bg-primary/20 text-primary'
                    : server.serverState.value === 'starting'
                      ? 'bg-secondary/20 text-secondary'
                      : server.serverState.value === 'connecting'
                        ? 'bg-tertiary/20 text-tertiary'
                        : 'bg-surface-variant/50 text-on-surface-variant'
                "
                aria-hidden="true"
              >
                <CheckCircle2 v-if="server.serverState.value === 'streaming'" class="w-6 h-6 animate-pulse" />
                <Loader2 v-else-if="server.serverState.value === 'starting'" class="w-6 h-6 animate-spin" />
                <RadioTower
                  v-else
                  class="w-6 h-6"
                  :class="{ 'animate-spin-slow': server.serverState.value === 'connecting' }"
                />
              </div>
              <div>
                <h3 class="text-sm font-bold text-on-surface">
                  {{
                    server.serverState.value === 'streaming'
                      ? $t('app.status.streaming')
                      : server.serverState.value === 'connecting'
                        ? $t('app.status.connecting')
                        : server.serverState.value === 'starting'
                          ? $t('app.status.starting')
                          : $t('app.status.ready')
                  }}
                </h3>
                <p class="text-xs text-on-surface-variant mt-1 max-w-[200px] mx-auto">
                  {{ server.statusDescription.value }}
                </p>
                <div
                  v-if="server.deviceBattery.value"
                  class="mt-2 inline-flex items-center gap-1.5 rounded-full px-2 py-0.5 text-[11px] font-medium transition-colors duration-300"
                  :class="
                    server.deviceBattery.value.charging
                      ? 'bg-primary/10 text-primary'
                      : server.deviceBattery.value.level <= 20
                        ? 'bg-error/10 text-error'
                        : 'bg-surface-variant/60 text-on-surface-variant'
                  "
                >
                  <BatteryCharging v-if="server.deviceBattery.value.charging" class="w-3.5 h-3.5" aria-hidden="true" />
                  <BatteryMedium v-else class="w-3.5 h-3.5" aria-hidden="true" />
                  <span>{{ $t('app.status.battery', { level: server.deviceBattery.value.level }) }}</span>
                  <span v-if="server.deviceBattery.value.charging">{{ $t('app.status.charging') }}</span>
                </div>
              </div>
            </div>
          </div>

          <!-- Center Stage (isolated from App.vue 60Hz audioLevel updates) -->
          <CenterConnectStage
            :server-state="server.serverState.value"
            :audio-level="audio.audioLevel"
            @toggle="server.toggleStreaming"
          />

          <!-- Right Monitoring Drawer -->
          <Transition name="panel">
            <div v-if="audio.showMonitoringPanel.value" class="w-[28%] min-w-0">
              <MonitoringPanel
                :server-state="server.serverState.value"
                :audio-level="audio.audioLevel.value"
                :metrics="audio.audioMetrics.value"
              />
            </div>
          </Transition>
        </main>

        <!-- Bottom Action Dock -->
        <footer class="haze-surface rounded-2xl px-3 py-2 flex justify-between items-center shrink-0">
          <div class="flex items-center gap-2 px-1.5" aria-live="polite">
            <span
              class="w-2 h-2 rounded-full"
              :class="
                server.serverState.value === 'streaming'
                  ? 'bg-success dot-pulse shadow-[0_0_8px_hsl(var(--success))]'
                  : server.serverState.value === 'starting' || server.serverState.value === 'connecting'
                    ? 'bg-warning animate-pulse'
                    : 'bg-outline'
              "
              aria-hidden="true"
            />
            <span class="text-xs font-semibold uppercase tracking-wider text-on-surface-variant">
              {{
                server.serverState.value === 'streaming'
                  ? $t('app.status.stateStreaming')
                  : server.serverState.value === 'connecting'
                    ? $t('app.status.stateConnecting')
                    : server.serverState.value === 'starting'
                      ? $t('app.status.stateStarting')
                      : $t('app.status.stateIdle')
              }}
            </span>
          </div>

          <div class="flex items-center gap-2 pr-1">
            <button
              type="button"
              class="w-10 h-10 rounded-full flex items-center justify-center transition-all duration-200 hover:scale-105 active:scale-95"
              :class="
                audio.isMuted.value
                  ? 'bg-error/20 text-error hover:bg-error/30'
                  : 'bg-surface-variant/45 hover:bg-surface-variant text-on-surface-variant'
              "
              :aria-pressed="audio.isMuted.value"
              :aria-label="audio.isMuted.value ? $t('app.status.unmute') : $t('app.status.mute')"
              :title="audio.isMuted.value ? $t('app.status.unmute') : $t('app.status.mute')"
              @click="audio.toggleMute()"
            >
              <VolumeX v-if="audio.isMuted.value" class="w-4 h-4" />
              <Volume2 v-else class="w-4 h-4" />
            </button>

            <button
              type="button"
              class="w-10 h-10 rounded-full flex items-center justify-center transition-all duration-200 hover:scale-105 active:scale-95"
              :class="
                audio.isMonitoringEnabled.value
                  ? 'bg-primary/20 text-primary hover:bg-primary/30 ring-2 ring-primary/40'
                  : 'bg-surface-variant/45 hover:bg-surface-variant text-on-surface-variant'
              "
              :aria-pressed="audio.isMonitoringEnabled.value"
              :aria-label="
                audio.isMonitoringEnabled.value
                  ? $t('app.status.disableEarback')
                  : $t('app.status.enableEarback')
              "
              :title="
                audio.isMonitoringEnabled.value
                  ? $t('app.status.disableEarback')
                  : $t('app.status.enableEarback')
              "
              @click="audio.toggleMonitoringEnabled()"
            >
              <Headphones class="w-4 h-4" />
            </button>

            <button
              type="button"
              class="w-10 h-10 rounded-full flex items-center justify-center transition-all duration-200 hover:scale-105 active:scale-95"
              :class="
                audio.showMonitoringPanel.value
                  ? 'bg-primary/20 text-primary hover:bg-primary/30'
                  : 'bg-surface-variant/45 hover:bg-surface-variant text-on-surface-variant'
              "
              :aria-pressed="audio.showMonitoringPanel.value"
              :aria-label="$t('app.monitoring.title')"
              :title="$t('app.monitoring.title')"
              @click="audio.showMonitoringPanel.value = !audio.showMonitoringPanel.value"
            >
              <MonitoringIcon class="w-4 h-4" />
            </button>

            <button
              type="button"
              class="w-10 h-10 rounded-full bg-surface-variant/45 hover:bg-surface-variant flex items-center justify-center transition-all duration-200 hover:scale-105 active:scale-95 text-on-surface-variant"
              :aria-label="$t('settings.title')"
              :title="$t('settings.title')"
              @click="openSettings"
            >
              <Settings class="w-4 h-4" />
            </button>
          </div>
        </footer>
      </div>

      <!-- Dialogs -->
      <UdpWarningDialog
        :show="audio.showUdpWarning.value"
        :port="Number(server.serverPort.value) + 1"
        @close="audio.showUdpWarning.value = false"
      />

      <MonitoringWarningDialog
        :show="audio.showMonitoringWarning.value"
        @confirm="audio.handleMonitoringWarningConfirm"
        @cancel="audio.handleMonitoringWarningCancel"
        @update:show="(val) => (audio.showMonitoringWarning.value = val)"
      />

      <CloseConfirmDialog v-model:show="win.showCloseConfirm.value" @select="win.handleCloseSelect" />

      <ConnectionErrorDialog
        :show="server.showErrorDialog.value"
        :details="server.errorDetails.value"
        @dismiss="server.showErrorDialog.value = false"
        @retry="server.showErrorDialog.value = false; server.toggleStreaming()"
      />

      <QrCodeDialog
        :show="server.showQrDialog.value"
        :qr-data-url="server.qrDataUrl.value"
        :web-url="server.webUrl.value"
        :client-count="server.webClientCount.value"
        @dismiss="server.showQrDialog.value = false"
      />

      <!-- IP Switch Confirmation -->
      <AppDialog
        :open="server.showIpSwitchConfirm.value"
        labelled-by="ip-switch-title"
        panel-class="surface-dialog w-full max-w-xs p-6"
        @close="server.showIpSwitchConfirm.value = false"
      >
        <h3 id="ip-switch-title" class="text-sm font-bold text-on-surface">
          {{ t('app.ipSelector.switchConfirmTitle') }}
        </h3>
        <p class="text-xs text-on-surface-variant mt-2 mb-5 leading-relaxed">
          {{ t('app.ipSelector.switchConfirmMessage') }}
        </p>
        <div class="flex justify-end gap-2">
          <button
            type="button"
            class="px-4 py-2 text-xs font-medium text-on-surface-variant hover:bg-surface-variant/60 rounded-xl transition-colors"
            @click="server.showIpSwitchConfirm.value = false"
          >
            {{ t('app.ipSelector.cancel') }}
          </button>
          <button
            type="button"
            class="px-4 py-2 text-xs font-semibold text-on-primary bg-primary hover:bg-primary/90 rounded-xl transition-colors"
            @click="server.confirmIpSwitch()"
          >
            {{ t('app.ipSelector.continue') }}
          </button>
        </div>
      </AppDialog>

      <!-- USB Device Selector -->
      <AppDialog
        :open="server.showDeviceSelector.value"
        labelled-by="adb-selector-title"
        panel-class="surface-dialog w-full max-w-sm max-h-[80vh] p-6 flex flex-col"
        @close="server.cancelDeviceSelection()"
      >
        <h3 id="adb-selector-title" class="text-sm font-bold text-on-surface">
          {{ t('app.deviceSelector.title') }}
        </h3>
        <p class="text-xs text-on-surface-variant mt-1 mb-4">{{ t('app.deviceSelector.desc') }}</p>

        <div class="flex-1 overflow-y-auto space-y-2 mb-4 settings-scrollbar">
          <button
            v-for="device in server.adbDevices.value"
            :key="device.serial"
            type="button"
            class="w-full text-left px-4 py-3 rounded-xl bg-surface-container hover:bg-surface-variant/70 border border-outline-variant/40 hover:border-primary/40 transition-colors"
            @click="server.selectAdbDevice(device.serial)"
          >
            <div class="flex items-center justify-between">
              <div class="flex-1 min-w-0">
                <div class="text-sm font-semibold text-on-surface truncate">
                  {{ device.description || device.serial }}
                </div>
                <div class="text-xs font-mono text-on-surface-variant mt-0.5">{{ device.serial }}</div>
              </div>
              <div class="ml-3 shrink-0 w-2 h-2 rounded-full bg-success" aria-hidden="true" />
            </div>
          </button>
        </div>

        <div class="flex justify-end">
          <button
            type="button"
            class="px-4 py-2 text-xs font-medium text-on-surface-variant hover:bg-surface-variant/60 rounded-xl transition-colors"
            @click="server.cancelDeviceSelection()"
          >
            {{ t('app.deviceSelector.cancel') }}
          </button>
        </div>
      </AppDialog>

      <ConfirmDialog
        :open="Boolean(confirmDialog.activeDialog.value)"
        :title="confirmDialog.activeDialog.value?.title ?? ''"
        :message="confirmDialog.activeDialog.value?.message ?? ''"
        :confirm-label="confirmDialog.activeDialog.value?.confirmLabel"
        :cancel-label="confirmDialog.activeDialog.value?.cancelLabel"
        :destructive="confirmDialog.activeDialog.value?.destructive"
        :alert-only="confirmDialog.activeDialog.value?.alertOnly"
        @confirm="confirmDialog.onConfirm"
        @cancel="confirmDialog.onCancel"
      />
    </MacOSWindowSurface>
  </div>
</template>
