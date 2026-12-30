<script setup lang="ts">
import { computed, defineAsyncComponent, onMounted, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { useStorage } from '@vueuse/core';
import {
  Check,
  Copy,
  Download,
  ExternalLink,
  FileText,
  FolderOpen,
  Globe,
  Heart,
  Info,
  Loader2,
  User,
  Users,
  Zap,
} from '@lucide/vue';
import { command, openUrl } from '@/platform';
import { askConfirm, showAlert } from '@/shared/lib/confirm';
import MD3Switch from '@/shared/components/ui/switch/MD3Switch.vue';
import ContributorsDialog from '../ContributorsDialog.vue';
import SponsorsDialog from '../SponsorsDialog.vue';
import { sponsorsRequested } from '../../composables/useSettingsRequest';

// Bundled license text (~400 kB) loads only when the user actually opens it.
const LicensesDialog = defineAsyncComponent(() => import('../LicensesDialog.vue'));

const { t, locale } = useI18n();

const showContributors = ref(false);
const showSponsors = ref(false);
const showLicenses = ref(false);

watch(
  sponsorsRequested,
  (wanted) => {
    if (!wanted) return;
    sponsorsRequested.value = false;
    showSponsors.value = true;
  },
  { immediate: true },
);

const appVersion = ref(__APP_VERSION__);
const checkingUpdate = ref(false);
const useMirrorDownload = useStorage('micyou_use_mirror_download', false);
const mirrorCdk = useStorage('micyou_mirror_cdk', '');
const mirrorCdkHelpUrl = computed(() => {
  const l = locale.value;
  return l.startsWith('zh') || l === 'lzh' || l === 'cat'
    ? 'https://mirrorchyan.com/zh/get-start'
    : 'https://mirrorchyan.com/en/get-start';
});

const openRepo = () => void openUrl('https://github.com/MicYou-Dev/MicYou');
const openMirrorHelp = () => void openUrl(mirrorCdkHelpUrl.value);

async function checkUpdate() {
  if (checkingUpdate.value) return;
  checkingUpdate.value = true;
  try {
    const cdk = useMirrorDownload.value && mirrorCdk.value.trim() ? mirrorCdk.value.trim() : null;
    const res = await command('check_app_update', { cdk });
    if (res.hasUpdate) {
      const msg = res.isMirror
        ? t('dialogs.update.mirrorAvailable', { version: `v${res.latestVersion}` })
        : t('dialogs.update.available', { version: `v${res.latestVersion}` });
      const ok = await askConfirm({
        title: t('settings.about.updatesBtn'),
        message: msg,
      });
      if (ok) {
        await openUrl(res.releaseUrl);
      }
    } else {
      await showAlert(t('settings.about.updatesBtn'), t('dialogs.update.latest'));
    }
  } catch (e) {
    await showAlert(
      t('settings.about.updatesBtn'),
      t('dialogs.update.failed', { error: String(e) || 'Unknown error' }),
    );
  } finally {
    checkingUpdate.value = false;
  }
}

const logPath = ref('');
const copiedLog = ref(false);
const copiedPath = ref(false);

function flash(flag: typeof copiedLog) {
  flag.value = true;
  setTimeout(() => {
    flag.value = false;
  }, 2000);
}

async function runLogAction(action: () => Promise<void>) {
  try {
    await action();
  } catch (e) {
    await showAlert(t('settings.about.logsBtn'), t('dialogs.logs.failed', { error: String(e) }));
  }
}

const openLogDir = () => runLogAction(async () => void (await command('open_log_dir')));

const copyLogContent = () =>
  runLogAction(async () => {
    await navigator.clipboard.writeText(await command('get_log_content'));
    flash(copiedLog);
  });

const copyLogPath = () =>
  runLogAction(async () => {
    if (!logPath.value) logPath.value = await command('get_log_path');
    await navigator.clipboard.writeText(logPath.value);
    flash(copiedPath);
  });

const exportLog = () =>
  runLogAction(async () => {
    await command('export_log');
    await showAlert(t('settings.about.exportLog'), t('dialogs.logs.success'));
  });

onMounted(async () => {
  const [pathRes, versionRes] = await Promise.allSettled([
    command('get_log_path'),
    command('get_app_version'),
  ]);
  if (pathRes.status === 'fulfilled') logPath.value = pathRes.value;
  if (versionRes.status === 'fulfilled') appVersion.value = versionRes.value;
});
</script>

<template>
  <div class="space-y-4 pb-10">
    <div class="bg-surface-bright/90 rounded-2xl overflow-hidden shadow-xs flex flex-col border border-outline-variant/50">
      <div class="flex items-center gap-4 p-4">
        <User class="w-5 h-5 text-on-surface-variant shrink-0" aria-hidden="true" />
        <div class="flex-1 min-w-0">
          <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.about.developer') }}</h4>
          <p class="text-xs text-on-surface-variant mt-0.5">LanRhyme、ChinsaaWei、ChouChiu</p>
        </div>
      </div>
      <div class="h-px bg-outline-variant/40 mx-4" />

      <button
        type="button"
        class="w-full text-left flex items-center gap-4 p-4 hover:bg-surface-container-high/50 transition-colors group"
        @click="openRepo"
      >
        <Globe class="w-5 h-5 text-on-surface-variant shrink-0" aria-hidden="true" />
        <div class="flex-1 min-w-0">
          <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.about.repository') }}</h4>
          <p class="text-xs text-primary group-hover:underline mt-0.5 truncate">
            https://github.com/MicYou-Dev/MicYou
          </p>
        </div>
        <ExternalLink class="w-4 h-4 text-on-surface-variant shrink-0" aria-hidden="true" />
      </button>
      <div class="h-px bg-outline-variant/40 mx-4" />

      <button
        type="button"
        class="w-full text-left flex items-center gap-4 p-4 hover:bg-surface-container-high/50 transition-colors"
        @click="showContributors = true"
      >
        <Users class="w-5 h-5 text-on-surface-variant shrink-0" aria-hidden="true" />
        <div class="flex-1 min-w-0">
          <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.about.contributorsBtn') }}</h4>
          <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.about.contributorsDesc') }}</p>
        </div>
      </button>
      <div class="h-px bg-outline-variant/40 mx-4" />

      <button
        type="button"
        class="w-full text-left flex items-center gap-4 p-4 hover:bg-surface-container-high/50 transition-colors"
        @click="showSponsors = true"
      >
        <Heart class="w-5 h-5 text-on-surface-variant shrink-0" aria-hidden="true" />
        <div class="flex-1 min-w-0">
          <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.about.sponsorsBtn') }}</h4>
          <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.about.sponsorsDesc') }}</p>
        </div>
      </button>
      <div class="h-px bg-outline-variant/40 mx-4" />

      <div class="flex items-center justify-between gap-4 p-4">
        <div class="flex items-center gap-4 min-w-0">
          <Info class="w-5 h-5 text-on-surface-variant shrink-0" aria-hidden="true" />
          <div>
            <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.about.version') }}</h4>
            <p class="text-xs text-on-surface-variant font-mono mt-0.5">v{{ appVersion }}</p>
          </div>
        </div>
        <button
          type="button"
          :disabled="checkingUpdate"
          class="px-3.5 py-1.5 text-xs font-semibold text-on-primary bg-primary hover:bg-primary/90 rounded-full transition-colors disabled:opacity-50 flex items-center gap-1.5 shrink-0"
          @click="checkUpdate"
        >
          <Loader2 v-if="checkingUpdate" class="w-3.5 h-3.5 animate-spin" />
          {{ checkingUpdate ? $t('dialogs.update.checking') : $t('settings.about.updatesBtn') }}
        </button>
      </div>
      <div class="h-px bg-outline-variant/40 mx-4" />

      <!-- MirrorChyan -->
      <div class="p-4 flex flex-col gap-3">
        <div class="flex items-center justify-between gap-4">
          <div class="flex items-center gap-4 min-w-0">
            <Zap
              class="w-5 h-5 shrink-0 transition-colors"
              :class="useMirrorDownload ? 'text-primary' : 'text-on-surface-variant'"
              aria-hidden="true"
            />
            <div class="min-w-0">
              <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.mirrorDownload.title') }}</h4>
              <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.mirrorDownload.desc') }}</p>
            </div>
          </div>
          <MD3Switch v-model="useMirrorDownload" :aria-label="$t('settings.mirrorDownload.title')" />
        </div>

        <div v-if="useMirrorDownload" class="pl-9 space-y-2">
          <div class="flex items-center justify-between">
            <label for="mirror-cdk-input" class="text-xs text-on-surface-variant">
              {{ $t('settings.mirrorDownload.cdkLabel') }}
            </label>
            <button
              type="button"
              class="text-xs text-primary hover:underline flex items-center gap-1"
              @click="openMirrorHelp"
            >
              <span>{{ $t('settings.mirrorDownload.getCdk') }}</span>
              <ExternalLink class="w-3 h-3" />
            </button>
          </div>
          <input
            id="mirror-cdk-input"
            v-model="mirrorCdk"
            type="text"
            :placeholder="$t('settings.mirrorDownload.cdkPlaceholder')"
            class="w-full bg-surface-variant/45 border border-outline-variant/50 rounded-xl px-3 py-2 text-xs text-on-surface placeholder:text-on-surface-variant/60 font-mono"
          />
        </div>
      </div>
      <div class="h-px bg-outline-variant/40 mx-4" />

      <button
        type="button"
        class="w-full text-left flex items-center gap-4 p-4 hover:bg-surface-container-high/50 transition-colors"
        @click="showLicenses = true"
      >
        <FileText class="w-5 h-5 text-on-surface-variant shrink-0" aria-hidden="true" />
        <div class="flex-1 min-w-0">
          <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.about.licensesBtn') }}</h4>
          <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.about.licensesDesc') }}</p>
        </div>
      </button>
      <div class="h-px bg-outline-variant/40 mx-4" />

      <div class="p-4 flex flex-col gap-3">
        <div class="flex items-center gap-4">
          <FileText class="w-5 h-5 text-on-surface-variant shrink-0" aria-hidden="true" />
          <div class="flex-1 min-w-0">
            <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.about.logsBtn') }}</h4>
            <p class="text-xs text-on-surface-variant truncate font-mono select-all mt-0.5" :title="logPath">
              {{ logPath || $t('settings.about.logsDesc') }}
            </p>
          </div>
        </div>
        <div class="flex flex-wrap items-center gap-2 pt-0.5">
          <button type="button" class="log-action" @click="openLogDir">
            <FolderOpen class="w-3.5 h-3.5" />
            {{ $t('settings.about.openLogDir') }}
          </button>
          <button type="button" class="log-action" @click="copyLogContent">
            <Check v-if="copiedLog" class="w-3.5 h-3.5 text-success" />
            <Copy v-else class="w-3.5 h-3.5" />
            {{ copiedLog ? $t('settings.about.copied') : $t('settings.about.copyLog') }}
          </button>
          <button type="button" class="log-action" @click="copyLogPath">
            <Check v-if="copiedPath" class="w-3.5 h-3.5 text-success" />
            <Copy v-else class="w-3.5 h-3.5" />
            {{ copiedPath ? $t('settings.about.copied') : $t('settings.about.copyLogPath') }}
          </button>
          <button type="button" class="log-action" @click="exportLog">
            <Download class="w-3.5 h-3.5" />
            {{ $t('settings.about.exportLog') }}
          </button>
        </div>
      </div>
    </div>

    <div class="bg-secondary-container/60 border border-outline-variant/40 rounded-2xl p-5">
      <h3 class="text-sm font-bold text-on-secondary-container mb-1.5">{{ $t('settings.about.introTitle') }}</h3>
      <p class="text-xs text-on-secondary-container/85 leading-relaxed">{{ $t('settings.about.introText') }}</p>
    </div>

    <ContributorsDialog :is-open="showContributors" @close="showContributors = false" />
    <SponsorsDialog :is-open="showSponsors" @close="showSponsors = false" />
    <LicensesDialog v-if="showLicenses" :is-open="showLicenses" @close="showLicenses = false" />
  </div>
</template>

<style scoped>
@reference "@/shared/assets/index.css";

.log-action {
  @apply px-3 py-1.5 text-xs font-medium bg-surface-variant/45 hover:bg-surface-variant/75 text-on-surface rounded-lg transition-colors flex items-center gap-1.5 border border-outline-variant/40;
}
</style>
