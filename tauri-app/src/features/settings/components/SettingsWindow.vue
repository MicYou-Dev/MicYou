<template>
  <div
    ref="windowRoot"
    data-drag-surface
    class="settings-panel settings-window relative isolate origin-center"
    :class="{ 'settings-window-native': isMacOS }"
    @mousedown="startDrag"
  >
    <div
      data-blur-region
      class="absolute inset-0 -z-10 rounded-2xl bg-surface-container pointer-events-none"
      :class="{ 'rounded-none': isMacOS }"
    />
    <button
      v-if="!isMacOS"
      type="button"
      class="absolute top-4 right-4 z-40 w-9 h-9 rounded-full bg-surface-variant/50 hover:bg-surface-variant flex items-center justify-center transition-colors"
      :aria-label="$t('dialogs.close')"
      :title="$t('dialogs.close')"
      @click="closeWindow"
    >
      <X class="w-4 h-4 text-on-surface" />
    </button>

    <MacOSWindowSurface surface-class="settings-window-content" :element-ref="(el) => (windowContent = el)">
      <!-- Left Sidebar -->
      <nav
        class="settings-nav gap-1.5"
        :class="{ 'settings-nav-native': isMacOS }"
        :aria-label="$t('settings.title')"
      >
        <div class="px-3.5 py-3.5 mb-2 flex items-center gap-2.5">
          <div class="w-8 h-8 rounded-xl bg-primary/15 flex items-center justify-center text-primary">
            <SettingsIcon class="w-4 h-4" />
          </div>
          <h2 class="text-lg font-bold text-on-surface">{{ $t('settings.title') }}</h2>
        </div>

        <button
          v-for="section in baseSections"
          :key="section.id"
          type="button"
          class="settings-nav-item"
          :class="navItemClass(section.id)"
          :aria-current="currentSection === section.id ? 'page' : undefined"
          @click="currentSection = section.id"
        >
          <component
            :is="section.icon"
            class="w-4 h-4 shrink-0"
            :class="{ 'text-primary': currentSection === section.id }"
          />
          <span class="font-medium text-sm truncate">{{ $t(section.nameKey) }}</span>
        </button>

        <template v-if="pluginPanels.length > 0">
          <div class="my-2 mx-3 h-px bg-outline-variant/50" />
          <button
            v-for="panel in pluginPanels"
            :key="panel.id"
            type="button"
            class="settings-nav-item"
            :class="navItemClass(panel.id)"
            :aria-current="currentSection === panel.id ? 'page' : undefined"
            @click="currentSection = panel.id"
          >
            <span
              v-if="panel.icon"
              class="w-4 h-4 text-center text-sm leading-4 shrink-0"
              :class="{ 'text-primary': currentSection === panel.id }"
            >{{ panel.icon }}</span>
            <LayoutPanelTop
              v-else
              class="w-4 h-4 shrink-0"
              :class="{ 'text-primary': currentSection === panel.id }"
            />
            <span class="font-medium text-sm truncate">{{ panel.name }}</span>
          </button>
        </template>
      </nav>

      <!-- Right Content -->
      <main
        ref="contentRef"
        data-drag-surface
        class="settings-scrollbar flex-1 bg-surface-container-lowest/60 p-8 overflow-y-auto overscroll-contain"
      >
        <div data-drag-surface class="max-w-2xl mx-auto space-y-6">
          <h1 data-drag-surface class="text-2xl font-bold text-on-surface tracking-tight">
            {{ currentSectionName }}
          </h1>

          <Transition name="fade-slide" mode="out-in">
            <GeneralSection v-if="currentSection === 'general'" key="general" data-drag-surface />
            <AppearanceSection v-else-if="currentSection === 'appearance'" key="appearance" data-drag-surface />
            <AudioSection v-else-if="currentSection === 'audio'" key="audio" data-drag-surface />
            <div v-else-if="currentSection === 'equalizer'" key="equalizer" data-drag-surface class="space-y-6 h-[560px]">
              <EqualizerPanel :config="settings.equalizer" />
            </div>
            <div v-else-if="currentSection === 'plugins'" key="plugins" data-drag-surface class="space-y-6">
              <PluginsPanel />
            </div>
            <AboutSection v-else-if="currentSection === 'about'" key="about" data-drag-surface />
            <PluginPanelSection
              v-else-if="activePanel"
              :key="activePanel.id"
              :plugin-id="activePanel.pluginId"
              :panel-id="activePanel.panelId"
              data-drag-surface
            />
          </Transition>
        </div>
      </main>
    </MacOSWindowSurface>
  </div>

  <!-- Restore defaults: confirm dialog -->
  <AppDialog
    :open="Boolean(restore.confirmTarget.value)"
    labelled-by="restore-confirm-title"
    panel-class="surface-dialog w-full max-w-sm p-6"
    @close="restore.confirmTarget.value = null"
  >
    <h3 id="restore-confirm-title" class="text-base font-bold text-on-surface">
      {{ $t(restore.confirmTarget.value === 'settings' ? 'settings.restoreDefaults.title' : 'settings.restoreTheme.title') }}
    </h3>
    <p class="mt-2 text-xs text-on-surface-variant leading-relaxed">
      {{ $t(restore.confirmTarget.value === 'settings' ? 'settings.restoreDefaults.confirmDesc' : 'settings.restoreTheme.confirmDesc') }}
    </p>
    <div class="mt-6 flex justify-end gap-2">
      <button
        type="button"
        class="px-4 py-2 text-xs font-medium text-on-surface-variant hover:bg-surface-variant/60 rounded-xl transition-colors"
        @click="restore.confirmTarget.value = null"
      >
        {{ $t('dialogs.cancel') }}
      </button>
      <button
        type="button"
        class="px-4 py-2 text-xs font-semibold text-on-primary bg-primary hover:bg-primary/90 rounded-xl transition-colors"
        @click="restore.confirm"
      >
        {{ $t('dialogs.confirm') }}
      </button>
    </div>
  </AppDialog>

  <!-- Restore defaults: result dialog -->
  <AppDialog
    :open="Boolean(restore.result.value)"
    labelled-by="restore-result-title"
    panel-class="surface-dialog w-full max-w-sm p-6"
    @close="restore.result.value = null"
  >
    <h3 id="restore-result-title" class="text-base font-bold text-on-surface">
      {{ restore.result.value?.title }}
    </h3>
    <p class="mt-2 text-xs text-on-surface-variant leading-relaxed">
      {{ restore.result.value?.message }}
    </p>
    <div class="mt-6 flex justify-end">
      <button
        type="button"
        class="px-4 py-2 text-xs font-semibold text-on-primary bg-primary hover:bg-primary/90 rounded-xl transition-colors"
        @click="restore.result.value = null"
      >
        {{ $t('dialogs.close') }}
      </button>
    </div>
  </AppDialog>

  <!-- Shared non-blocking confirm/alert dialog host -->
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
</template>

<script setup lang="ts">
import MacOSWindowSurface from '@/shared/components/MacOSWindowSurface.vue';
import { computed, defineAsyncComponent, onMounted, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import {
  Info,
  LayoutPanelTop,
  Mic,
  Palette,
  Puzzle,
  Settings as SettingsIcon,
  SlidersHorizontal,
  X,
} from '@lucide/vue';
import { appWindow, onEvent } from '@/platform';
import { useListeners } from '@/shared/lib/listeners';
import { applyPlatformClasses, isMacOS } from '@/shared/lib/os';
import { useConfirmDialog } from '@/shared/lib/confirm';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';
import ConfirmDialog from '@/shared/components/ui/dialog/ConfirmDialog.vue';
import { useTheme } from '@/features/theme/composables/useTheme';
import { useWindowTransition } from '@/features/window/composables/useWindowTransition';
import { useWindowEffects } from '@/features/window/composables/useWindowEffects';
import { useAudioSettings } from '../composables/useAudioSettings';
import { useLanguageSetting } from '../composables/useLanguageSetting';
import { usePluginPanels } from '../composables/usePluginPanels';
import { useRestoreDefaults } from '../composables/useRestoreDefaults';
import { useSettingsRequest } from '../composables/useSettingsRequest';
import GeneralSection from './sections/GeneralSection.vue';

// Non-default sections load lazily to keep SettingsWindow initial chunk slim.
const AppearanceSection = defineAsyncComponent(() => import('./sections/AppearanceSection.vue'));
const AudioSection = defineAsyncComponent(() => import('./sections/AudioSection.vue'));
const AboutSection = defineAsyncComponent(() => import('./sections/AboutSection.vue'));
const EqualizerPanel = defineAsyncComponent(() => import('@/features/audio/components/EqualizerPanel.vue'));
const PluginsPanel = defineAsyncComponent(() => import('@/features/plugins/components/PluginsPanel.vue'));
const PluginPanelSection = defineAsyncComponent(() => import('./sections/PluginPanelSection.vue'));

applyPlatformClasses();
if (isMacOS) document.documentElement.classList.add('settings-document-native');
const { t, locale } = useI18n();
const { uiStyle } = useTheme();
const windowEffects = useWindowEffects({
  blur: computed(() => uiStyle.value === 'style-glass'),
  shadowRadius: ref(16),
});
const windowRoot = ref<HTMLElement | null>(null);
const windowContent = ref<HTMLElement | null>(null);
const transition = useWindowTransition(isMacOS ? windowContent : windowRoot, {
  suspendEffects: windowEffects.suspend,
});

const { settings, loadSettings } = useAudioSettings();
const { saveUiPrefs } = useLanguageSetting();
const restore = useRestoreDefaults();
const confirmDialog = useConfirmDialog();
const { panels: pluginPanels, refresh: refreshPlugins } = usePluginPanels(locale);

let closing = false;
let hidden = false;
async function closeWindow() {
  if (closing || hidden) return;
  closing = true;
  await transition.exit();
  try {
    await appWindow.hideCurrentWindow();
    hidden = true;
    currentSection.value = 'general';
    void windowEffects.apply();
  } catch (e) {
    console.error('Hiding settings failed:', e);
    await appWindow.destroyCurrentWindow().catch(() => {});
  } finally {
    closing = false;
  }
}

async function reopen() {
  hidden = false;
  void transition.enter();
  void refreshPlugins();
  await loadSettings();
}

const INTERACTIVE = 'button, a, input, select, textarea, iframe, [role="button"], [role="switch"], [role="combobox"]';
function startDrag(e: MouseEvent) {
  if (e.button !== 0) return;
  const target = e.target as HTMLElement;
  if (target.closest(INTERACTIVE)) return;
  if (e.offsetX >= target.clientWidth || e.offsetY >= target.clientHeight) return;
  if (target.closest('.settings-nav') || target.hasAttribute('data-drag-surface')) {
    void appWindow.startDragging().catch((err) => console.error('Drag failed:', err));
  }
}

const baseSections = [
  { id: 'general', nameKey: 'settings.categories.general', icon: SettingsIcon },
  { id: 'appearance', nameKey: 'settings.categories.appearance', icon: Palette },
  { id: 'audio', nameKey: 'settings.categories.audio', icon: Mic },
  { id: 'equalizer', nameKey: 'settings.equalizer.title', icon: SlidersHorizontal },
  { id: 'plugins', nameKey: 'settings.categories.plugins', icon: Puzzle },
  { id: 'about', nameKey: 'settings.categories.about', icon: Info },
];

const contentRef = ref<HTMLElement | null>(null);
const currentSection = ref('general');
const activePanel = computed(() => pluginPanels.value.find((p) => p.id === currentSection.value));
const currentSectionName = computed(() => {
  const base = baseSections.find((s) => s.id === currentSection.value);
  return base ? t(base.nameKey) : (activePanel.value?.name ?? '');
});

const navItemClass = (id: string) =>
  currentSection.value === id
    ? 'bg-secondary-container text-on-secondary-container font-semibold shadow-xs'
    : 'hover:bg-surface-variant/40 text-on-surface-variant';

watch(currentSection, () => contentRef.value?.scrollTo({ top: 0 }));

const track = useListeners();
onMounted(async () => {
  await windowEffects.apply();
  if (!isMacOS) void transition.enter();
  await track(appWindow.onCloseRequested(() => void closeWindow()));
  await track(
    onEvent('settings-window-shown', () => {
      if (hidden) void reopen();
    }),
  );
  if (isMacOS && !hidden) await appWindow.showCurrentWindow();
  if (isMacOS) void transition.enter();
  saveUiPrefs();
  void refreshPlugins();
  await loadSettings();
});

useSettingsRequest((section) => {
  if (baseSections.some((s) => s.id === section)) currentSection.value = section;
});
</script>
