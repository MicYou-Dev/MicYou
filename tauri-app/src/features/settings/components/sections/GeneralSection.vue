<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useI18n } from 'vue-i18n';
import { AlertTriangle, CheckCircle2 } from '@lucide/vue';
import { command, type ModeStatus } from '@/platform';
import { APP_LANGUAGES } from '@/i18n';
import { askConfirm, showAlert } from '@/shared/lib/confirm';
import {
  Select,
  SelectContent,
  SelectGroup,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/shared/components/ui/select';
import MD3Switch from '@/shared/components/ui/switch/MD3Switch.vue';
import {
  loadMuteSyncFromServer,
  muteSyncEnabled,
  setMuteSync,
} from '@/features/connection/composables/useMuteSync';
import { useAppPrefs } from '../../composables/useAppPrefs';
import { useAudioSettings } from '../../composables/useAudioSettings';
import { useLanguageSetting } from '../../composables/useLanguageSetting';
import { useOutputDevices } from '../../composables/useOutputDevices';
import { useRestoreDefaults } from '../../composables/useRestoreDefaults';
import SettingRow from '../SettingRow.vue';
import VirtualDeviceCard from '../VirtualDeviceCard.vue';

const { t } = useI18n();
const { currentLanguage } = useLanguageSetting();
const {
  closeBehavior,
  startMinimized,
  notificationsEnabled,
  autoStream,
  pocketMode,
  autostartEnabled,
  refreshAutostart,
  setAutostart,
} = useAppPrefs();
const { settings } = useAudioSettings();
const {
  audioDevices,
  isVirtualDeviceSelected,
  isExplicitPhysicalDevice,
  isAutoFallbackToPhysical,
  fetchDevices,
} = useOutputDevices();
const restore = useRestoreDefaults();

const modeStatus = ref<ModeStatus>({ mode: 'none', pid: null, running: false });

const modeLabel = computed(() => {
  const { mode, running } = modeStatus.value;
  if (mode === 'cli' && running) return t('settings.runMode.cliRunningShort');
  if (mode === 'tui' && running) return t('settings.runMode.tuiRunningShort');
  return t('settings.runMode.guiCurrent');
});

async function refreshModeStatus() {
  try {
    modeStatus.value = await command('get_mode_status');
  } catch (e) {
    console.error('get_mode_status failed:', e);
  }
}

async function switchMode(mode: 'cli' | 'tui') {
  const ok = await askConfirm({
    title: t('settings.runMode.title'),
    message: t(mode === 'cli' ? 'settings.runMode.confirmSwitch' : 'settings.runMode.confirmSwitchTui'),
  });
  if (!ok) return;
  try {
    await command(mode === 'cli' ? 'switch_to_cli' : 'switch_to_tui');
    await command('exit_app');
  } catch (e) {
    console.error(`switch_to_${mode} failed:`, e);
    await showAlert(t('settings.runMode.switchFailed'), String(e));
    void refreshModeStatus();
  }
}

onMounted(() => {
  void Promise.all([
    refreshModeStatus(),
    refreshAutostart(),
    fetchDevices(),
    loadMuteSyncFromServer(),
  ]);
});
</script>

<template>
  <div class="space-y-4">
    <!-- Run Mode -->
    <div class="surface-card space-y-3">
      <div class="flex items-center justify-between gap-3">
        <div class="min-w-0">
          <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.runMode.title') }}</h4>
          <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.runMode.desc') }}</p>
        </div>
        <span
          class="px-3 py-1 rounded-full text-xs font-semibold shrink-0"
          :class="
            modeStatus.mode !== 'gui' && modeStatus.mode !== 'none' && modeStatus.running
              ? 'bg-warning-container text-on-warning-container'
              : 'bg-primary-container text-on-primary-container'
          "
        >
          {{ modeLabel }}
        </span>
      </div>
      <p v-if="modeStatus.mode === 'cli' && modeStatus.running" class="text-xs text-warning">
        {{ $t('settings.runMode.cliRunning', { pid: modeStatus.pid }) }}
      </p>
      <p v-if="modeStatus.mode === 'tui' && modeStatus.running" class="text-xs text-warning">
        {{ $t('settings.runMode.tuiRunning', { pid: modeStatus.pid }) }}
      </p>
      <div class="grid grid-cols-2 gap-2.5">
        <button
          type="button"
          class="w-full rounded-xl bg-primary px-4 py-2.5 text-xs font-semibold text-on-primary hover:bg-primary/90 transition-colors"
          @click="switchMode('cli')"
        >
          {{ $t('settings.runMode.switchButton') }}
        </button>
        <button
          type="button"
          class="w-full rounded-xl bg-secondary-container px-4 py-2.5 text-xs font-semibold text-on-secondary-container hover:bg-secondary transition-colors"
          @click="switchMode('tui')"
        >
          {{ $t('settings.runMode.switchTuiButton') }}
        </button>
      </div>
    </div>

    <SettingRow :title="$t('settings.language.title')" :desc="$t('settings.language.desc')">
      <Select v-model="currentLanguage">
        <SelectTrigger
          class="w-[156px] bg-surface-variant/45 hover:bg-surface-variant/65 border-none shadow-none rounded-xl text-xs font-medium"
          :aria-label="$t('settings.language.title')"
        >
          <SelectValue placeholder="Language" />
        </SelectTrigger>
        <SelectContent>
          <SelectGroup>
            <SelectItem value="system">{{ $t('settings.language.system') }}</SelectItem>
            <SelectItem v-for="[value, label] in APP_LANGUAGES" :key="value" :value="value">
              {{ label }}
            </SelectItem>
          </SelectGroup>
        </SelectContent>
      </Select>
    </SettingRow>

    <SettingRow :title="$t('closeBehavior.title')" :desc="$t('closeBehavior.desc')">
      <Select v-model="closeBehavior">
        <SelectTrigger
          class="w-[156px] bg-surface-variant/45 hover:bg-surface-variant/65 border-none shadow-none rounded-xl text-xs font-medium"
          :aria-label="$t('closeBehavior.title')"
        >
          <SelectValue :placeholder="$t('closeBehavior.ask')" />
        </SelectTrigger>
        <SelectContent>
          <SelectGroup>
            <SelectItem value="ask">{{ $t('closeBehavior.ask') }}</SelectItem>
            <SelectItem value="hide">{{ $t('closeBehavior.hide') }}</SelectItem>
            <SelectItem value="exit">{{ $t('closeBehavior.exit') }}</SelectItem>
          </SelectGroup>
        </SelectContent>
      </Select>
    </SettingRow>

    <SettingRow :title="$t('startMinimized.title')" :desc="$t('startMinimized.desc')">
      <MD3Switch v-model="startMinimized" :aria-label="$t('startMinimized.title')" />
    </SettingRow>

    <SettingRow :title="$t('autostart.title')" :desc="$t('autostart.desc')">
      <MD3Switch
        :model-value="autostartEnabled"
        :aria-label="$t('autostart.title')"
        @update:model-value="setAutostart"
      />
    </SettingRow>

    <SettingRow :title="$t('notifications.title')" :desc="$t('notifications.desc')">
      <MD3Switch v-model="notificationsEnabled" :aria-label="$t('notifications.title')" />
    </SettingRow>

    <SettingRow :title="$t('autoStream.title')" :desc="$t('autoStream.desc')">
      <MD3Switch v-model="autoStream" :aria-label="$t('autoStream.title')" />
    </SettingRow>

    <SettingRow :title="$t('muteSync.title')" :desc="$t('muteSync.desc')">
      <MD3Switch
        :model-value="muteSyncEnabled"
        :aria-label="$t('muteSync.title')"
        @update:model-value="setMuteSync"
      />
    </SettingRow>

    <SettingRow :title="$t('settings.pocketMode.title')" :desc="$t('settings.pocketMode.desc')">
      <MD3Switch v-model="pocketMode" :aria-label="$t('settings.pocketMode.title')" />
    </SettingRow>

    <!-- Output Device -->
    <div class="surface-card space-y-3.5">
      <div>
        <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.audioOutput.title') }}</h4>
        <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.audioOutput.desc') }}</p>
      </div>
      <Select v-model="settings.audioDevice">
        <SelectTrigger
          class="w-full bg-surface-variant/45 hover:bg-surface-variant/65 border-none shadow-none rounded-xl h-11 px-4 font-medium text-sm"
          :aria-label="$t('settings.audioOutput.title')"
        >
          <SelectValue :placeholder="$t('settings.audioOutput.auto')" />
        </SelectTrigger>
        <SelectContent class="max-h-[40vh]">
          <SelectGroup>
            <SelectItem value="auto">{{ $t('settings.audioOutput.auto') }}</SelectItem>
            <SelectItem v-for="dev in audioDevices" :key="dev" :value="dev">{{ dev }}</SelectItem>
          </SelectGroup>
        </SelectContent>
      </Select>

      <div v-if="isVirtualDeviceSelected" class="flex items-center gap-1.5 text-xs text-success font-medium">
        <CheckCircle2 class="w-3.5 h-3.5 shrink-0" />
        <span>{{ $t('settings.audioOutput.routingActive') }}</span>
      </div>
      <div
        v-else-if="isExplicitPhysicalDevice || isAutoFallbackToPhysical"
        class="rounded-xl bg-warning-container/70 border border-warning/30 p-3 space-y-1 text-xs text-on-warning-container"
      >
        <div class="flex items-center gap-1.5 font-semibold">
          <AlertTriangle class="w-4 h-4 shrink-0 text-warning" />
          <span>
            {{
              isExplicitPhysicalDevice
                ? $t('settings.audioOutput.physicalWarningTitle')
                : $t('settings.audioOutput.noVirtualDeviceTitle')
            }}
          </span>
        </div>
        <p class="leading-relaxed opacity-90">
          {{
            isExplicitPhysicalDevice
              ? $t('settings.audioOutput.physicalWarningDesc')
              : $t('settings.audioOutput.noVirtualDeviceDesc')
          }}
        </p>
      </div>
    </div>

    <VirtualDeviceCard />

    <!-- Restore default settings -->
    <div class="rounded-2xl bg-surface-container-low border border-outline-variant/50 p-4">
      <div class="flex items-center justify-between gap-3">
        <div class="min-w-0">
          <p class="text-sm font-semibold text-on-surface">{{ $t('settings.restoreDefaults.label') }}</p>
          <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.restoreDefaults.desc') }}</p>
        </div>
        <button
          type="button"
          class="shrink-0 rounded-full bg-error/12 px-4 py-2 text-xs font-semibold text-error transition-colors hover:bg-error/20"
          @click="restore.request('settings')"
        >
          {{ $t('settings.restoreDefaults.button') }}
        </button>
      </div>
    </div>
  </div>
</template>
