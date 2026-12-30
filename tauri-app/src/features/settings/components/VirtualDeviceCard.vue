<script setup lang="ts">
import { ref } from 'vue';
import { Check, Copy, Download, Loader2 } from '@lucide/vue';
import { isLinux, isMacOS } from '@/shared/lib/os';
import { supportedDistros, useOutputDevices } from '../composables/useOutputDevices';

const {
  hasVirtualAudio,
  hasBlackHole,
  blackholeStatus,
  pipewireStatus,
  selectedDistro,
  currentPipewireInstallCommand,
  virtualAudioInstalling,
  virtualAudioInstallProgress,
  installVirtualAudio,
  openSteamAudioDownload,
  openBlackHoleDownload,
} = useOutputDevices();

const copiedPipewire = ref(false);

async function copyPipewireCommand() {
  try {
    await navigator.clipboard.writeText(currentPipewireInstallCommand.value);
    copiedPipewire.value = true;
    setTimeout(() => {
      copiedPipewire.value = false;
    }, 2000);
  } catch (e) {
    console.error('Failed to copy pipewire command:', e);
  }
}
</script>

<template>
  <div v-if="isMacOS" class="surface-card space-y-3.5">
    <div class="flex items-center justify-between gap-2">
      <h4 class="font-bold text-on-surface text-base">BlackHole</h4>
      <span
        class="text-xs font-semibold px-2.5 py-0.5 rounded-full"
        :class="
          hasBlackHole
            ? 'bg-success-container text-on-success-container'
            : 'bg-error-container text-on-error-container'
        "
      >
        {{ hasBlackHole ? $t('settings.blackhole.installed') : $t('settings.blackhole.notDetected') }}
      </span>
    </div>
    <p class="text-xs text-on-surface-variant leading-relaxed">{{ $t('settings.blackhole.desc') }}</p>
    <div v-if="blackholeStatus.switch_audio_source" class="text-xs text-on-surface-variant flex items-center gap-1.5">
      <span class="inline-block w-1.5 h-1.5 rounded-full bg-success" aria-hidden="true" />
      SwitchAudioSource {{ $t('settings.blackhole.available') }}
    </div>
    <div v-else-if="hasBlackHole" class="text-xs text-warning flex items-center gap-1.5">
      <span class="inline-block w-1.5 h-1.5 rounded-full bg-warning" aria-hidden="true" />
      {{ $t('settings.blackhole.switchAudioSourceMissing') }}
    </div>
    <div v-if="!hasBlackHole" class="space-y-2">
      <p class="text-xs text-on-surface font-mono bg-surface-container rounded-xl p-3 select-all border border-outline-variant/40">
        brew install blackhole-2ch
      </p>
      <button
        type="button"
        class="w-full py-2.5 bg-surface-variant/45 hover:bg-surface-variant/75 rounded-xl text-sm font-semibold text-on-surface flex items-center justify-center gap-2 transition-colors"
        @click="openBlackHoleDownload"
      >
        <Download class="w-4 h-4" />
        {{ $t('settings.blackhole.download') }}
      </button>
    </div>
  </div>

  <div v-else-if="isLinux" class="surface-card space-y-3.5">
    <div class="flex items-center justify-between gap-2">
      <h4 class="font-bold text-on-surface text-base">PipeWire</h4>
      <span
        class="text-xs font-semibold px-2.5 py-0.5 rounded-full"
        :class="
          pipewireStatus.available
            ? pipewireStatus.device_exists
              ? 'bg-success-container text-on-success-container'
              : 'bg-warning-container text-on-warning-container'
            : 'bg-error-container text-on-error-container'
        "
      >
        {{
          pipewireStatus.available
            ? pipewireStatus.device_exists
              ? $t('settings.pipewire.active')
              : $t('settings.pipewire.available')
            : $t('settings.pipewire.notAvailable')
        }}
      </span>
    </div>
    <p class="text-xs text-on-surface-variant leading-relaxed">{{ $t('settings.pipewire.desc') }}</p>
    <div v-if="!pipewireStatus.available" class="space-y-2.5">
      <div class="flex items-center gap-1.5 overflow-x-auto pb-0.5">
        <button
          v-for="distro in supportedDistros"
          :key="distro.id"
          type="button"
          class="px-2.5 py-1 text-xs rounded-lg transition-colors font-medium"
          :class="
            selectedDistro === distro.id
              ? 'bg-primary text-on-primary shadow-xs'
              : 'bg-surface-variant/45 text-on-surface-variant hover:bg-surface-variant/75'
          "
          @click="selectedDistro = distro.id"
        >
          {{ distro.name }}
        </button>
      </div>
      <div class="text-xs text-on-surface font-mono bg-surface-container rounded-xl p-3 border border-outline-variant/40 flex items-center justify-between gap-2">
        <span class="break-all select-text">{{ currentPipewireInstallCommand }}</span>
        <button
          type="button"
          class="shrink-0 p-1.5 hover:bg-surface-variant rounded-md text-on-surface-variant transition-colors"
          :title="copiedPipewire ? $t('settings.about.copied') : $t('settings.pipewire.copyCommand')"
          :aria-label="copiedPipewire ? $t('settings.about.copied') : $t('settings.pipewire.copyCommand')"
          @click="copyPipewireCommand"
        >
          <Check v-if="copiedPipewire" class="w-3.5 h-3.5 text-success" />
          <Copy v-else class="w-3.5 h-3.5" />
        </button>
      </div>
    </div>
  </div>

  <div v-else class="surface-card space-y-3.5">
    <div class="flex items-center justify-between gap-2">
      <h4 class="font-bold text-on-surface text-base">{{ $t('settings.vbcable.title') }}</h4>
      <span
        class="text-xs font-semibold px-2.5 py-0.5 rounded-full"
        :class="
          hasVirtualAudio
            ? 'bg-success-container text-on-success-container'
            : 'bg-error-container text-on-error-container'
        "
      >
        {{ hasVirtualAudio ? $t('settings.vbcable.installed') : $t('settings.vbcable.notDetected') }}
      </span>
    </div>
    <p class="text-xs text-on-surface-variant leading-relaxed">{{ $t('settings.vbcable.desc') }}</p>
    <div v-if="!hasVirtualAudio" class="space-y-2">
      <button
        type="button"
        :disabled="virtualAudioInstalling"
        class="w-full py-2.5 bg-primary hover:bg-primary/90 disabled:opacity-50 rounded-xl text-sm font-semibold text-on-primary flex items-center justify-center gap-2 transition-colors"
        @click="installVirtualAudio"
      >
        <Loader2 v-if="virtualAudioInstalling" class="w-4 h-4 animate-spin" />
        <Download v-else class="w-4 h-4" />
        {{
          virtualAudioInstalling
            ? virtualAudioInstallProgress || $t('vbcableInstall.installing')
            : $t('vbcableDetect.autoInstall')
        }}
      </button>
      <button
        type="button"
        class="w-full py-2.5 bg-surface-variant/45 hover:bg-surface-variant/75 rounded-xl text-sm font-semibold text-on-surface flex items-center justify-center gap-2 transition-colors"
        @click="openSteamAudioDownload"
      >
        <Download class="w-4 h-4" />
        {{ $t('settings.vbcable.download') }}
      </button>
    </div>
  </div>
</template>
