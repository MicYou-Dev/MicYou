<script setup lang="ts">
import MacOSWindowSurface from '@/shared/components/MacOSWindowSurface.vue';
import { ref, onMounted, onUnmounted } from 'vue';
import { X } from '@lucide/vue';
import { buildPanelDocument, usePluginPanelBridge } from '../composables/usePluginPanelBridge';
import { appWindow, command } from '@/platform';
import { applyPlatformClasses, isMacOS } from '@/shared/lib/os';
import { useTheme } from '@/features/theme/composables/useTheme';
import { useWindowTransition } from '@/features/window/composables/useWindowTransition';

applyPlatformClasses();
useTheme();

const hash = window.location.hash;
const parts = hash.replace('#/plugin/', '').split('/');
const pluginId = decodeURIComponent(parts[0] ?? '');
const panelId = decodeURIComponent(parts[1] ?? '');

const panelHtml = ref('');
const loading = ref(true);
const error = ref<string | null>(null);
const frame = ref<HTMLIFrameElement | null>(null);
const { handleMessage } = usePluginPanelBridge(pluginId, frame);

async function load() {
  loading.value = true;
  error.value = null;
  try {
    const html = await command('get_plugin_panel', { pluginId, panelId });
    panelHtml.value = buildPanelDocument(html);
  } catch (e) {
    error.value = String(e);
  } finally {
    loading.value = false;
  }
}

const windowRoot = ref<HTMLElement | null>(null);
const windowContent = ref<HTMLElement | null>(null);
const transition = useWindowTransition(isMacOS ? windowContent : windowRoot);

let closing = false;
async function closeWindow() {
  if (closing) return;
  closing = true;
  await transition.exit();
  await appWindow.destroyCurrentWindow().catch((e) => console.error('Closing panel failed:', e));
}

onMounted(async () => {
  if (!isMacOS) void transition.enter();
  window.addEventListener('message', handleMessage);
  if (isMacOS) {
    await appWindow.showCurrentWindow();
    void transition.enter();
  }
  void load();
});
onUnmounted(() => window.removeEventListener('message', handleMessage));
</script>

<template>
  <div
    ref="windowRoot"
    class="h-screen w-screen overflow-hidden rounded-2xl flex flex-col origin-center bg-surface text-on-surface"
  >
    <MacOSWindowSurface
      :element-ref="(el) => (windowContent = el)"
      surface-class="h-screen w-screen overflow-hidden rounded-2xl flex flex-col origin-center"
    >
      <header
        data-tauri-drag-region
        class="flex items-center justify-between px-4 py-2.5 shrink-0 border-b border-outline-variant/50 bg-surface-container-low/70"
      >
        <div
          data-tauri-drag-region
          class="flex items-center gap-2 text-sm font-semibold text-on-surface"
        >
          <span class="inline-block w-2 h-2 rounded-full bg-primary" aria-hidden="true" />
          {{ pluginId }} · {{ panelId }}
        </div>
        <button
          type="button"
          class="w-7 h-7 rounded-full flex items-center justify-center bg-surface-variant/50 text-on-surface-variant hover:bg-surface-variant transition-colors"
          :aria-label="$t('dialogs.close')"
          :title="$t('dialogs.close')"
          @click="closeWindow"
        >
          <X class="w-4 h-4" />
        </button>
      </header>
      <div class="flex-1 overflow-hidden p-4">
        <div v-if="loading" class="text-sm text-on-surface-variant">
          {{ $t('plugins.panelLoading') }}
        </div>
        <div
          v-else-if="error"
          class="text-xs font-mono break-all rounded-xl p-4 bg-error-container text-on-error-container select-text"
        >
          {{ error }}
        </div>
        <iframe
          v-else
          ref="frame"
          :srcdoc="panelHtml"
          :title="`${pluginId} ${panelId}`"
          sandbox="allow-scripts allow-popups"
          class="w-full h-full rounded-xl border border-outline-variant/50 bg-surface"
        />
      </div>
    </MacOSWindowSurface>
  </div>
</template>
