<script setup lang="ts">
import { ref, onMounted, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { X, CheckCircle2, Download, Loader2, ArrowRight } from '@lucide/vue';
import { command, onEvent, openUrl } from '@/platform';
import { useListeners } from '@/shared/lib/listeners';
import { isWindows } from '@/shared/lib/os';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';
import ReleaseNotesPanel from './ReleaseNotesPanel.vue';

const { t } = useI18n();

const emit = defineEmits<{
  complete: [];
  'set-output-device': [device: string];
}>();

const props = defineProps<{
  visible: boolean;
  forceWelcome?: boolean;
}>();

const step = ref(1);
const virtualAudioInstalled = ref(false);
const installing = ref(false);
const installProgress = ref('');
const installError = ref('');

const track = useListeners();
const totalSteps = isWindows ? 3 : 2;
const completeStep = totalSteps;

onMounted(async () => {
  if (isWindows) {
    try {
      virtualAudioInstalled.value = await command('check_steam_audio');
      if (virtualAudioInstalled.value && !props.forceWelcome) {
        step.value = completeStep;
      }
    } catch (e) {
      console.error('Failed to check Steam Streaming Microphone:', e);
    }
  }

  await track(
    onEvent('virtual-audio-install-progress', (payload) => {
      installProgress.value = payload;
    }),
  );
});

watch(
  () => props.forceWelcome,
  (force) => {
    if (force) {
      step.value = 1;
      installError.value = '';
    }
  },
);

function skip() {
  if (step.value < completeStep) {
    step.value = completeStep;
  } else {
    complete();
  }
}

function next() {
  if (step.value < completeStep) {
    step.value += 1;
  }
}

function complete() {
  localStorage.setItem('micyou_onboarding_completed', 'true');
  emit('complete');
}

async function installVirtualAudio() {
  installing.value = true;
  installError.value = '';
  installProgress.value = '';

  try {
    const result = await command('install_steam_audio');
    if (result.success) {
      virtualAudioInstalled.value = true;
    } else {
      installError.value = result.error_type || 'unknown';
    }
  } catch {
    installError.value = 'unknown';
    installProgress.value = '';
  } finally {
    installing.value = false;
  }
}

const openManualDownload = () => void openUrl('https://github.com/MicYou-Dev/MicYou/releases/latest');
const openVideoGuide = () => void openUrl('https://www.bilibili.com/video/BV1MpNKz8ELw');
const openTextGuide = () => void openUrl('https://micyou.top/docs/quick-start');
</script>

<template>
  <AppDialog
    :open="visible"
    labelled-by="onboarding-title"
    z-index-class="z-100"
    :close-on-backdrop="false"
    panel-class="surface-dialog w-full max-w-4xl max-h-[90vh] overflow-y-auto md:overflow-hidden flex flex-col md:flex-row"
    @close="complete"
  >
    <div class="flex-1 min-w-0 flex flex-col">
      <div class="flex items-center justify-between p-5 border-b border-outline-variant/40">
        <span class="text-xs font-semibold text-on-surface-variant tabular-nums">
          {{ step }} / {{ totalSteps }}
        </span>
        <button
          type="button"
          class="w-8 h-8 rounded-full flex items-center justify-center text-on-surface-variant hover:bg-surface-variant/60 hover:text-on-surface transition-colors"
          :aria-label="t('dialogs.close')"
          @click="complete"
        >
          <X class="w-4 h-4" />
        </button>
      </div>

      <!-- Step 1: Welcome -->
      <div v-if="step === 1" class="p-6 space-y-5 max-h-[60vh] overflow-y-auto settings-scrollbar">
        <div>
          <h2 id="onboarding-title" class="text-xl font-bold text-on-surface">{{ t('onboarding.title') }}</h2>
          <p class="text-sm text-on-surface-variant mt-1">{{ t('onboarding.desc') }}</p>
        </div>

        <h3 class="text-sm font-bold text-on-surface">{{ t('onboarding.quickStart') }}</h3>

        <div class="space-y-2.5">
          <div class="bg-surface-container rounded-xl p-3.5 border border-outline-variant/30">
            <p class="text-sm font-semibold text-on-surface">{{ t('onboarding.step1Title') }}</p>
            <p class="text-xs text-on-surface-variant mt-0.5">{{ t('onboarding.step1Desc') }}</p>
          </div>
          <div class="bg-surface-container rounded-xl p-3.5 border border-outline-variant/30">
            <p class="text-sm font-semibold text-on-surface">{{ t('onboarding.step2Title') }}</p>
            <p class="text-xs text-on-surface-variant mt-0.5">{{ t('onboarding.step2WifiDesc') }}</p>
            <p class="text-xs text-on-surface-variant">{{ t('onboarding.step2UsbDesc') }}</p>
          </div>
          <div class="bg-surface-container rounded-xl p-3.5 border border-outline-variant/30">
            <p class="text-sm font-semibold text-on-surface">{{ t('onboarding.step3Title') }}</p>
            <p class="text-xs text-on-surface-variant mt-0.5">{{ t('onboarding.step3Desc') }}</p>
          </div>
          <div class="bg-surface-container rounded-xl p-3.5 border border-outline-variant/30">
            <p class="text-sm font-semibold text-on-surface">{{ t('onboarding.step4Title') }}</p>
            <p class="text-xs text-on-surface-variant mt-0.5">{{ t('onboarding.step4Desc') }}</p>
          </div>
        </div>

        <div class="flex items-center gap-3 text-sm">
          <button type="button" class="text-primary hover:underline font-medium" @click="openVideoGuide">
            {{ t('onboarding.videoGuide') }}
          </button>
          <span class="text-outline" aria-hidden="true">|</span>
          <button type="button" class="text-primary hover:underline font-medium" @click="openTextGuide">
            {{ t('onboarding.textGuide') }}
          </button>
        </div>

        <p class="text-xs text-on-surface-variant">{{ t('onboarding.cliTuiHint') }}</p>
      </div>

      <!-- Step 2 (Windows only): Virtual Audio Driver -->
      <div v-else-if="isWindows && step === 2" class="p-6 space-y-5">
        <h2 id="onboarding-title" class="text-xl font-bold text-on-surface">{{ t('vbcableDetect.title') }}</h2>

        <div v-if="virtualAudioInstalled" class="flex items-center gap-3 bg-success-container text-on-success-container rounded-xl p-4">
          <CheckCircle2 class="w-5 h-5 text-success shrink-0" />
          <p class="text-sm font-medium">{{ t('vbcableDetect.installed') }}</p>
        </div>

        <template v-else>
          <p class="text-sm text-on-surface-variant">{{ t('vbcableDetect.message') }}</p>

          <div v-if="installError" class="bg-error-container text-on-error-container rounded-xl p-4">
            <p class="text-sm" v-if="installError === 'uac_denied'">{{ t('vbcableInstall.adminRequired') }}</p>
            <p class="text-sm" v-else-if="installError === 'timeout'">{{ t('vbcableInstall.timeout') }}</p>
            <p class="text-sm" v-else>{{ t('vbcableInstall.failed') }}</p>
          </div>

          <div class="space-y-2.5">
            <button
              type="button"
              :disabled="installing"
              class="w-full py-3 bg-primary hover:bg-primary/90 disabled:opacity-50 rounded-xl text-sm font-semibold text-on-primary flex items-center justify-center gap-2 transition-colors"
              @click="installVirtualAudio"
            >
              <Loader2 v-if="installing" class="w-4 h-4 animate-spin" />
              <Download v-else class="w-4 h-4" />
              {{ installing ? installProgress || t('vbcableInstall.installing') : t('vbcableDetect.autoInstall') }}
            </button>

            <button
              type="button"
              class="w-full py-3 bg-surface-container hover:bg-surface-variant rounded-xl text-sm font-semibold text-on-surface flex items-center justify-center gap-2 transition-colors"
              @click="openManualDownload"
            >
              <Download class="w-4 h-4" />
              {{ t('vbcableDetect.manualDownload') }}
            </button>

            <button
              type="button"
              class="w-full py-2 text-sm text-on-surface-variant hover:text-on-surface transition-colors"
              @click="skip"
            >
              {{ t('vbcableDetect.skipForNow') }}
            </button>
          </div>
        </template>
      </div>

      <!-- Final Step: Complete -->
      <div v-else class="p-6 space-y-5">
        <div class="flex items-center gap-3">
          <CheckCircle2 class="w-7 h-7 text-success" />
          <h2 id="onboarding-title" class="text-xl font-bold text-on-surface">{{ t('onboarding.complete') }}</h2>
        </div>
        <p class="text-sm text-on-surface-variant">{{ t('onboarding.completeDesc') }}</p>

        <div v-if="isWindows && virtualAudioInstalled" class="bg-success-container text-on-success-container rounded-xl p-3.5">
          <p class="text-sm font-medium">{{ t('vbcableDetect.installed') }}</p>
        </div>
      </div>

      <!-- Footer -->
      <div class="mt-auto p-5 border-t border-outline-variant/40 flex items-center justify-between">
        <button
          v-if="step === 1"
          type="button"
          class="px-4 py-2 text-sm text-on-surface-variant hover:text-on-surface transition-colors"
          @click="complete"
        >
          {{ t('onboarding.gotIt') }}
        </button>
        <div v-else />

        <div class="flex items-center gap-2">
          <button
            v-if="step < completeStep && (!isWindows || step === 1 || virtualAudioInstalled)"
            type="button"
            class="px-5 py-2 bg-primary hover:bg-primary/90 rounded-xl text-sm font-semibold text-on-primary flex items-center gap-1.5 transition-colors"
            @click="next"
          >
            {{ t('onboarding.next') }}
            <ArrowRight class="w-4 h-4" />
          </button>
          <button
            v-if="step === completeStep"
            type="button"
            class="px-5 py-2 bg-primary hover:bg-primary/90 rounded-xl text-sm font-semibold text-on-primary transition-colors"
            @click="complete"
          >
            {{ t('onboarding.startUsing') }}
          </button>
        </div>
      </div>
    </div>

    <ReleaseNotesPanel @set-output-device="(device) => emit('set-output-device', device)" />
  </AppDialog>
</template>
