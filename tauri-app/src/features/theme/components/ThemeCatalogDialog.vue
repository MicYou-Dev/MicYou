<template>
  <AppDialog
    :open="isOpen"
    labelled-by="theme-catalog-title"
    panel-class="surface-dialog flex max-h-[85vh] w-full max-w-4xl flex-col"
    @close="emit('close')"
  >
    <header class="flex shrink-0 items-center justify-between border-b border-outline-variant/40 p-5">
      <div>
        <h2 id="theme-catalog-title" class="text-lg font-bold text-on-surface">
          {{ $t('dialogs.themeCatalog.title') }}
        </h2>
        <p class="mt-0.5 text-xs text-on-surface-variant">
          {{ $t('dialogs.themeCatalog.count', { count: themes.length }) }}
        </p>
      </div>
      <div class="flex items-center gap-2">
        <button
          type="button"
          class="inline-flex items-center gap-2 rounded-full bg-primary/12 px-3.5 py-2 text-xs font-semibold text-primary transition-colors hover:bg-primary/20"
          :title="$t('dialogs.themeCatalog.contribute')"
          @click="openContributionGuide"
        >
          <GitPullRequest class="h-3.5 w-3.5" />
          <span>{{ $t('dialogs.themeCatalog.contribute') }}</span>
        </button>
        <button
          type="button"
          class="rounded-full p-2 text-on-surface-variant transition-colors hover:bg-surface-variant/60 hover:text-on-surface"
          :aria-label="$t('dialogs.close')"
          @click="emit('close')"
        >
          <X class="h-4 w-4" />
        </button>
      </div>
    </header>

    <div class="settings-scrollbar min-h-0 flex-1 overflow-y-auto p-6">
      <div v-if="isLoading" class="flex flex-col items-center justify-center gap-3 py-16">
        <Loader2 class="h-8 w-8 animate-spin text-primary" />
        <p class="text-sm text-on-surface-variant">{{ $t('dialogs.themeCatalog.loading') }}</p>
      </div>

      <div v-else-if="loadError" class="flex flex-col items-center justify-center gap-3 py-16 text-center">
        <AlertTriangle class="h-10 w-10 text-error" />
        <p class="max-w-md text-sm text-error select-text">
          {{ $t('dialogs.themeCatalog.loadFailed', { error: loadError }) }}
        </p>
        <button
          type="button"
          class="rounded-full bg-primary px-4 py-2 text-xs font-semibold text-on-primary hover:bg-primary/90 transition-colors"
          @click="loadCatalog"
        >
          {{ $t('dialogs.themeCatalog.retry') }}
        </button>
      </div>

      <div v-else-if="themes.length === 0" class="flex flex-col items-center justify-center gap-3 py-16 text-center">
        <Palette class="h-10 w-10 text-on-surface-variant" />
        <p class="text-sm text-on-surface-variant">{{ $t('dialogs.themeCatalog.empty') }}</p>
      </div>

      <div v-else class="grid grid-cols-1 gap-5 md:grid-cols-2">
        <article
          v-for="theme in themes"
          :key="theme.id"
          class="theme-card overflow-hidden rounded-2xl border border-outline-variant/40 bg-surface-container/75 transition-colors hover:border-primary/45"
        >
          <div class="relative aspect-video overflow-hidden bg-surface-variant/40">
            <img
              v-if="theme.preview && !failedPreviews.includes(theme.id)"
              :src="resolveThemeAssetUrl(theme, theme.preview)"
              :alt="theme.name"
              class="h-full w-full object-cover"
              loading="lazy"
              @error="markPreviewFailed(theme.id)"
            />
            <div v-else class="flex h-full items-center justify-center bg-primary/10">
              <Palette class="h-12 w-12 text-primary/70" />
            </div>
            <span class="absolute right-3 top-3 rounded-full bg-surface-bright/90 px-2.5 py-0.5 text-xs font-medium text-on-surface backdrop-blur-xs">
              v{{ theme.version }}
            </span>
          </div>

          <div class="space-y-3 p-4">
            <div class="flex items-start justify-between gap-3">
              <div class="min-w-0">
                <h3 class="truncate font-bold text-on-surface">{{ theme.name }}</h3>
                <p class="mt-0.5 text-xs text-on-surface-variant">
                  {{ $t('dialogs.themeCatalog.author', { author: theme.author }) }}
                </p>
              </div>
              <button
                type="button"
                class="shrink-0 rounded-full bg-primary/12 px-3 py-1.5 text-xs font-medium text-primary transition-colors hover:bg-primary/20"
                @click="openThemeRepo(theme)"
              >
                {{ $t('dialogs.themeCatalog.repository') }}
              </button>
            </div>
            <p class="line-clamp-3 min-h-14 text-sm leading-relaxed text-on-surface-variant">
              {{ theme.description }}
            </p>
            <p v-if="installErrors[theme.id]" class="text-xs text-error select-text">
              {{ $t('dialogs.themeCatalog.downloadFailed', { error: installErrors[theme.id] }) }}
            </p>
            <div v-if="isInstalled(theme.id)" class="grid grid-cols-2 gap-2">
              <button
                type="button"
                class="flex items-center justify-center gap-2 rounded-full bg-primary px-4 py-2 text-xs font-semibold text-on-primary transition-colors hover:bg-primary/90 disabled:pointer-events-none disabled:opacity-60"
                :disabled="isThemeBusy(theme.id)"
                @click="switchTheme(theme)"
              >
                <Loader2 v-if="switchingThemeId === theme.id" class="h-3.5 w-3.5 animate-spin" />
                <span>{{
                  switchingThemeId === theme.id
                    ? $t('dialogs.themeCatalog.switching')
                    : $t('dialogs.themeCatalog.switch')
                }}</span>
              </button>
              <button
                type="button"
                class="flex items-center justify-center gap-2 rounded-full bg-error/12 px-4 py-2 text-xs font-semibold text-error transition-colors hover:bg-error/20 disabled:pointer-events-none disabled:opacity-60"
                :disabled="isThemeBusy(theme.id)"
                @click="uninstallTheme(theme)"
              >
                <Loader2 v-if="uninstallingThemeId === theme.id" class="h-3.5 w-3.5 animate-spin" />
                <span>{{
                  uninstallingThemeId === theme.id
                    ? $t('dialogs.themeCatalog.uninstalling')
                    : $t('dialogs.themeCatalog.uninstall')
                }}</span>
              </button>
            </div>
            <button
              v-else
              type="button"
              class="flex w-full items-center justify-center gap-2 rounded-full bg-primary px-4 py-2 text-xs font-semibold text-on-primary transition-colors hover:bg-primary/90 disabled:pointer-events-none disabled:opacity-60"
              :disabled="isThemeBusy(theme.id)"
              @click="installTheme(theme)"
            >
              <Loader2 v-if="installingThemeId === theme.id" class="h-3.5 w-3.5 animate-spin" />
              <span>{{
                installingThemeId === theme.id
                  ? $t('dialogs.themeCatalog.installing')
                  : $t('dialogs.themeCatalog.install')
              }}</span>
            </button>
          </div>
        </article>
      </div>
    </div>
  </AppDialog>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue';
import { AlertTriangle, GitPullRequest, Loader2, Palette, X } from '@lucide/vue';
import { command, openUrl } from '@/platform';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';
import {
  downloadThemePackage,
  githubThemeCatalogProvider,
  resolveThemeAssetUrl,
  THEME_CONTRIBUTING_URL,
  themeRepositoryUrl,
} from '../catalog';
import { activateInstalledTheme, clearInstalledTheme } from '../composables/useTheme';
import type { ThemeManifest } from '../types';

const props = defineProps<{ isOpen: boolean }>();
const emit = defineEmits<{ close: [] }>();

const themes = ref<ThemeManifest[]>([]);
const isLoading = ref(false);
const loadError = ref<string | null>(null);
const installErrors = ref<Record<string, string>>({});
const failedPreviews = ref<string[]>([]);
const installedThemeIds = ref<string[]>([]);
const installingThemeId = ref<string | null>(null);
const switchingThemeId = ref<string | null>(null);
const uninstallingThemeId = ref<string | null>(null);

const loadCatalog = async () => {
  isLoading.value = true;
  loadError.value = null;
  try {
    const catalog = await githubThemeCatalogProvider.load();
    themes.value = catalog.themes;
    failedPreviews.value = [];
  } catch (cause) {
    loadError.value = cause instanceof Error ? cause.message : String(cause);
  } finally {
    isLoading.value = false;
  }
};

const loadInstalledThemes = async () => {
  try {
    installedThemeIds.value = await command('list_installed_themes');
  } catch (cause) {
    console.warn('Failed to load installed themes:', cause);
  }
};

const isInstalled = (themeId: string) => installedThemeIds.value.includes(themeId);
const isThemeBusy = (themeId: string) =>
  installingThemeId.value === themeId ||
  switchingThemeId.value === themeId ||
  uninstallingThemeId.value === themeId;

const clearThemeError = (themeId: string) => {
  const next = { ...installErrors.value };
  delete next[themeId];
  installErrors.value = next;
};

const setThemeError = (themeId: string, cause: unknown) => {
  installErrors.value = {
    ...installErrors.value,
    [themeId]: cause instanceof Error ? cause.message : String(cause),
  };
};

const installTheme = async (theme: ThemeManifest) => {
  if (installingThemeId.value || isInstalled(theme.id)) return;
  installingThemeId.value = theme.id;
  clearThemeError(theme.id);
  try {
    const themePackage = await downloadThemePackage(theme);
    await command('install_theme', {
      themeId: theme.id,
      manifestJson: JSON.stringify(themePackage.manifest),
      css: themePackage.css,
    });
    activateInstalledTheme(
      theme.id,
      themePackage.css,
      themePackage.manifest.controlsThemeColor !== false,
    );
    installedThemeIds.value = [...installedThemeIds.value, theme.id];
  } catch (cause) {
    setThemeError(theme.id, cause);
  } finally {
    installingThemeId.value = null;
  }
};

const switchTheme = async (theme: ThemeManifest) => {
  if (switchingThemeId.value || !isInstalled(theme.id)) return;
  switchingThemeId.value = theme.id;
  clearThemeError(theme.id);
  try {
    const installedTheme = await command('get_installed_theme', { themeId: theme.id });
    activateInstalledTheme(theme.id, installedTheme.css, installedTheme.controlsThemeColor);
  } catch (cause) {
    setThemeError(theme.id, cause);
  } finally {
    switchingThemeId.value = null;
  }
};

const uninstallTheme = async (theme: ThemeManifest) => {
  if (uninstallingThemeId.value || !isInstalled(theme.id)) return;
  uninstallingThemeId.value = theme.id;
  clearThemeError(theme.id);
  try {
    await command('remove_installed_theme', { themeId: theme.id });
    installedThemeIds.value = installedThemeIds.value.filter((id) => id !== theme.id);
    if (localStorage.getItem('micyou_theme_v2_installed_id') === theme.id) clearInstalledTheme();
  } catch (cause) {
    setThemeError(theme.id, cause);
  } finally {
    uninstallingThemeId.value = null;
  }
};

const markPreviewFailed = (themeId: string) => {
  if (!failedPreviews.value.includes(themeId)) {
    failedPreviews.value = [...failedPreviews.value, themeId];
  }
};

const openContributionGuide = () => void openUrl(THEME_CONTRIBUTING_URL);
const openThemeRepo = (theme: ThemeManifest) => void openUrl(themeRepositoryUrl(theme));

watch(
  () => props.isOpen,
  (isOpen) => {
    if (isOpen) {
      if (themes.value.length === 0 && !isLoading.value) void loadCatalog();
      void loadInstalledThemes();
    }
  },
);
</script>
