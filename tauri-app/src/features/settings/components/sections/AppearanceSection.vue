<script setup lang="ts">
import { computed, defineAsyncComponent, ref } from 'vue';
import { Palette } from '@lucide/vue';
import { command } from '@/platform';
import {
  Select,
  SelectContent,
  SelectGroup,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/shared/components/ui/select';
import CustomColorPicker from '@/features/theme/components/CustomColorPicker.vue';
import ThemeSelector from '@/features/theme/components/ThemeSelector.vue';
import { useTheme } from '@/features/theme/composables/useTheme';
import { useRestoreDefaults } from '../../composables/useRestoreDefaults';

// CodeMirror (~440 kB) and ThemeCatalog are loaded only when actually opened.
const CustomCssDialog = defineAsyncComponent(() => import('@/features/theme/components/CustomCssDialog.vue'));
const ThemeCatalogDialog = defineAsyncComponent(() => import('@/features/theme/components/ThemeCatalogDialog.vue'));

const {
  colorMode,
  themeMode,
  themeColor,
  uiStyle,
  customH,
  customS,
  customL,
  customVariant,
  systemAccent,
  installedThemeId,
  installedThemeControlsColor,
  clearInstalledTheme,
} = useTheme();
const restore = useRestoreDefaults();

const themePackageActive = computed(() =>
  Boolean(installedThemeId.value && installedThemeControlsColor.value),
);
const showColorPicker = ref(false);
const showCustomCssDialog = ref(false);
const showThemeCatalogDialog = ref(false);

const variants = [
  ['TonalSpot', 'tonalSpot'],
  ['Neutral', 'neutral'],
  ['Vibrant', 'vibrant'],
  ['Expressive', 'expressive'],
  ['Rainbow', 'rainbow'],
  ['FruitSalad', 'fruitSalad'],
  ['Monochrome', 'monochrome'],
  ['Fidelity', 'fidelity'],
  ['Content', 'content'],
] as const;

function applyCustomColor(color: { h: number; s: number; l: number }) {
  customH.value = color.h;
  customS.value = color.s;
  customL.value = color.l;
  themeColor.value = 'theme-custom';
  themeMode.value = 'custom';
}

function openCustomColor() {
  themeMode.value = 'custom';
  showColorPicker.value = true;
}

async function deactivateInstalledTheme() {
  const themeId = installedThemeId.value;
  if (!themeId) return;
  clearInstalledTheme();
  try {
    await command('remove_installed_theme', { themeId });
  } catch (error) {
    console.warn('Failed to remove installed theme:', error);
  }
}
</script>

<template>
  <div class="space-y-4">
    <div class="surface-card flex items-center justify-between gap-4">
      <div>
        <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.theme.title') }}</h4>
        <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.theme.desc') }}</p>
      </div>
      <Select v-model="colorMode">
        <SelectTrigger
          class="w-[144px] bg-surface-variant/45 hover:bg-surface-variant/65 border-none shadow-none rounded-xl text-xs font-medium"
          :aria-label="$t('settings.theme.title')"
        >
          <SelectValue :placeholder="$t('settings.theme.auto')" />
        </SelectTrigger>
        <SelectContent>
          <SelectGroup>
            <SelectItem value="auto">{{ $t('settings.theme.auto') }}</SelectItem>
            <SelectItem value="light">{{ $t('settings.theme.light') }}</SelectItem>
            <SelectItem value="dark">{{ $t('settings.theme.dark') }}</SelectItem>
          </SelectGroup>
        </SelectContent>
      </Select>
    </div>

    <div class="relative space-y-4">
      <div class="surface-card flex items-center justify-between gap-4" :inert="themePackageActive">
        <div>
          <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.theme.modeTitle') }}</h4>
          <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.theme.modeDesc') }}</p>
        </div>
        <Select v-model="themeMode" :disabled="themePackageActive">
          <SelectTrigger
            class="w-[144px] bg-surface-variant/45 hover:bg-surface-variant/65 border-none shadow-none rounded-xl text-xs font-medium"
            :aria-label="$t('settings.theme.modeTitle')"
          >
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectGroup>
              <SelectItem value="system">{{ $t('settings.theme.systemColor') }}</SelectItem>
              <SelectItem value="preset">{{ $t('settings.theme.presetColor') }}</SelectItem>
              <SelectItem value="custom">{{ $t('settings.theme.customColor') }}</SelectItem>
            </SelectGroup>
          </SelectContent>
        </Select>
      </div>

      <div class="surface-card relative flex items-center justify-between gap-4 overflow-hidden">
        <div class="shrink-0" :inert="themePackageActive || themeMode === 'system'">
          <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.themeColor.title') }}</h4>
          <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.themeColor.desc') }}</p>
        </div>
        <div class="flex justify-end" :inert="themePackageActive || themeMode === 'system'">
          <ThemeSelector
            v-model="themeColor"
            :custom-h="customH"
            :custom-s="customS"
            :custom-l="customL"
            :disabled="themePackageActive || themeMode === 'system'"
            @update:model-value="themeMode = 'preset'"
            @open-custom="openCustomColor"
          />
        </div>

        <div
          v-if="!themePackageActive && themeMode === 'system'"
          class="absolute inset-0 z-10 flex items-center justify-center gap-3 bg-surface-bright/85 px-4 backdrop-blur-xs"
        >
          <span
            class="h-7 w-7 shrink-0 rounded-full border border-outline/40 shadow-xs"
            :style="{ backgroundColor: systemAccent.hex }"
            aria-hidden="true"
          />
          <div class="min-w-0">
            <p class="text-xs font-semibold text-on-surface">
              {{ systemAccent.supported ? $t('settings.theme.systemReady') : $t('settings.theme.systemUnavailable') }}
            </p>
            <p class="text-[11px] text-on-surface-variant">
              {{ $t('settings.theme.systemSource', { source: systemAccent.source }) }}
            </p>
          </div>
        </div>
      </div>

      <div class="surface-card flex items-center justify-between gap-4" :inert="themePackageActive">
        <div>
          <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.customColor.variant') }}</h4>
          <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.customColor.variantDesc') }}</p>
        </div>
        <Select v-model="customVariant" :disabled="themePackageActive">
          <SelectTrigger
            class="w-[156px] bg-surface-variant/45 hover:bg-surface-variant/65 border-none shadow-none rounded-xl text-xs font-medium"
            :aria-label="$t('settings.customColor.variant')"
          >
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectGroup>
              <SelectItem v-for="[value, key] in variants" :key="value" :value="value">
                {{ $t(`settings.customColor.variants.${key}`) }}
              </SelectItem>
            </SelectGroup>
          </SelectContent>
        </Select>
      </div>

      <div
        v-if="themePackageActive"
        class="absolute inset-0 z-20 mt-0! flex min-h-full items-center justify-center rounded-2xl bg-surface-bright/92 p-6 text-center shadow-lg backdrop-blur-md"
      >
        <div class="flex max-w-sm flex-col items-center gap-3">
          <div class="flex h-11 w-11 items-center justify-center rounded-full bg-primary/15 text-primary">
            <Palette class="h-5 w-5" />
          </div>
          <p class="text-sm font-semibold text-on-surface">{{ $t('settings.theme.packageActive') }}</p>
          <p class="text-xs text-on-surface-variant">
            {{ $t('settings.theme.packageActiveDesc', { id: installedThemeId }) }}
          </p>
          <button
            type="button"
            class="mt-1 rounded-full bg-primary px-4 py-2 text-xs font-semibold text-on-primary transition-colors hover:bg-primary/90"
            @click="deactivateInstalledTheme"
          >
            {{ $t('settings.theme.deactivate') }}
          </button>
        </div>
      </div>
    </div>

    <div class="surface-card flex items-center justify-between gap-4">
      <div>
        <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.uiStyle.title') }}</h4>
        <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.uiStyle.desc') }}</p>
      </div>
      <Select v-model="uiStyle">
        <SelectTrigger
          class="w-[144px] bg-surface-variant/45 hover:bg-surface-variant/65 border-none shadow-none rounded-xl text-xs font-medium"
          :aria-label="$t('settings.uiStyle.title')"
        >
          <SelectValue :placeholder="$t('settings.uiStyle.glass')" />
        </SelectTrigger>
        <SelectContent>
          <SelectGroup>
            <SelectItem value="style-default">{{ $t('settings.uiStyle.default') }}</SelectItem>
            <SelectItem value="style-glass">{{ $t('settings.uiStyle.glass') }}</SelectItem>
          </SelectGroup>
        </SelectContent>
      </Select>
    </div>

    <div class="surface-card flex items-center justify-between gap-4">
      <div class="min-w-0 flex-1">
        <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.customCss.title') }}</h4>
        <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.customCss.desc') }}</p>
      </div>
      <button
        type="button"
        class="shrink-0 rounded-full bg-primary/12 px-4 py-2 text-xs font-semibold text-primary transition-colors hover:bg-primary/20"
        @click="showCustomCssDialog = true"
      >
        {{ $t('settings.customCss.editBtn') }}
      </button>
    </div>

    <div class="surface-card flex items-center justify-between gap-4">
      <div class="min-w-0 flex-1">
        <h4 class="text-sm font-semibold text-on-surface">{{ $t('settings.theme.catalogTitle') }}</h4>
        <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.theme.catalogDesc') }}</p>
      </div>
      <button
        type="button"
        class="shrink-0 rounded-full bg-primary/12 px-4 py-2 text-xs font-semibold text-primary transition-colors hover:bg-primary/20"
        @click="showThemeCatalogDialog = true"
      >
        {{ $t('settings.theme.catalogButton') }}
      </button>
    </div>

    <div class="rounded-2xl bg-surface-container-low border border-outline-variant/50 p-4">
      <div class="flex items-center justify-between gap-3">
        <div class="min-w-0">
          <p class="text-sm font-semibold text-on-surface">{{ $t('settings.restoreTheme.label') }}</p>
          <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.restoreTheme.desc') }}</p>
        </div>
        <button
          type="button"
          class="shrink-0 rounded-full bg-error/12 px-4 py-2 text-xs font-semibold text-error transition-colors hover:bg-error/20"
          @click="restore.request('theme')"
        >
          {{ $t('settings.restoreTheme.button') }}
        </button>
      </div>
    </div>

    <!-- Mount async dialogs conditionally so heavy chunks (CodeMirror ~440kB) load only on demand -->
    <CustomCssDialog
      v-if="showCustomCssDialog"
      :is-open="showCustomCssDialog"
      @close="showCustomCssDialog = false"
    />
    <ThemeCatalogDialog
      v-if="showThemeCatalogDialog"
      :is-open="showThemeCatalogDialog"
      @close="showThemeCatalogDialog = false"
    />
    <CustomColorPicker
      :is-open="showColorPicker"
      :initial-h="customH"
      :initial-s="customS"
      :initial-l="customL"
      @close="showColorPicker = false"
      @apply="applyCustomColor"
    />
  </div>
</template>
