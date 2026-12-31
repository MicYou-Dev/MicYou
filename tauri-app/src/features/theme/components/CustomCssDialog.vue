<template>
  <AppDialog
    :open="isOpen"
    labelled-by="custom-css-title"
    panel-class="theme-editor flex h-[80vh] w-full max-w-3xl flex-col"
    @close="emit('close')"
  >
    <div class="flex items-center justify-between gap-3 border-b border-outline-variant/40 bg-surface-container-low/70 p-5">
      <div class="min-w-0">
        <h2 id="custom-css-title" class="text-lg font-bold text-on-surface">
          {{ $t('settings.customCss.title') }}
        </h2>
        <p class="text-xs text-on-surface-variant mt-0.5">{{ $t('settings.customCss.desc') }}</p>
      </div>
      <div class="flex items-center gap-2 shrink-0">
        <div class="flex items-center gap-2 rounded-full bg-surface-container px-3 py-1.5 text-xs text-on-surface-variant">
          <span>{{ $t('settings.customCss.enabled') }}</span>
          <MD3Switch v-model="customCssEnabled" :aria-label="$t('settings.customCss.enabled')" />
        </div>
        <button type="button" class="theme-editor-action" @click="triggerFileInput">
          <Upload class="h-3.5 w-3.5" />
          {{ $t('settings.customCss.loadFromFile') }}
        </button>
        <button type="button" class="theme-editor-action" @click="exportCss">
          <Download class="h-3.5 w-3.5" />
          {{ $t('settings.customCss.export') }}
        </button>
        <button
          type="button"
          class="theme-editor-action bg-error/10 text-error hover:bg-error/20"
          @click="clearCss"
        >
          <Trash2 class="h-3.5 w-3.5" />
          {{ $t('settings.customCss.clear') }}
        </button>
        <button
          type="button"
          class="ml-1 rounded-full p-2 transition-colors hover:bg-surface-variant/60"
          :aria-label="$t('dialogs.close')"
          @click="emit('close')"
        >
          <X class="h-4 w-4 text-on-surface" />
        </button>
      </div>
    </div>

    <div class="flex flex-1 flex-col overflow-hidden bg-surface-container-lowest/60 p-5">
      <div class="flex-1 overflow-hidden rounded-xl border border-outline-variant/50 bg-surface shadow-inner">
        <Codemirror
          v-model="customCss"
          :placeholder="$t('settings.customCss.placeholder')"
          :style="{ height: '100%', width: '100%' }"
          :autofocus="true"
          :indent-with-tab="true"
          :tab-size="2"
          :extensions="extensions"
        />
      </div>
      <details class="mt-3 rounded-xl bg-surface-container px-4 py-3 text-xs text-on-surface-variant border border-outline-variant/30">
        <summary class="cursor-pointer font-medium text-on-surface">
          {{ $t('settings.customCss.referenceTitle') }}
        </summary>
        <pre class="mt-2 whitespace-pre-wrap font-mono leading-relaxed select-text">{{ cssReference }}</pre>
      </details>
    </div>

    <input ref="fileInput" type="file" class="hidden" accept=".css,.txt" @change="handleFileChange" />
  </AppDialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue';
import { Download, Trash2, Upload, X } from '@lucide/vue';
import { Codemirror } from 'vue-codemirror';
import { css } from '@codemirror/lang-css';
import { oneDark } from '@codemirror/theme-one-dark';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';
import MD3Switch from '@/shared/components/ui/switch/MD3Switch.vue';
import { useTheme } from '../composables/useTheme';

defineProps<{ isOpen: boolean }>();
const emit = defineEmits<{ close: [] }>();

const { colorMode, customCss, customCssEnabled } = useTheme();
const isDark = computed(() => {
  if (colorMode.value === 'dark') return true;
  if (colorMode.value === 'light') return false;
  return typeof document !== 'undefined' && document.documentElement.classList.contains('dark');
});
const extensions = computed(() => (isDark.value ? [css(), oneDark] : [css()]));
const fileInput = ref<HTMLInputElement | null>(null);

const cssReference = `/* Theme tokens */
--primary, --secondary, --tertiary
--background, --surface, --surface-container
--foreground, --on-surface, --on-surface-variant
--outline, --outline-variant, --border, --error, --success, --warning

/* Semantic classes */
.surface-card  .surface-dialog  .settings-panel
.popup-panel   .theme-editor    .haze-surface  .style-glass`;

const triggerFileInput = () => fileInput.value?.click();

const handleFileChange = (event: Event) => {
  const target = event.target as HTMLInputElement;
  const file = target.files?.[0];
  if (!file) return;
  const reader = new FileReader();
  reader.onload = (loadEvent) => {
    const content = loadEvent.target?.result;
    if (typeof content === 'string') customCss.value = content;
  };
  reader.readAsText(file);
  target.value = '';
};

const clearCss = () => {
  customCss.value = '';
};

const exportCss = () => {
  const blob = new Blob([customCss.value], { type: 'text/css;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = 'micyou-theme.css';
  anchor.click();
  URL.revokeObjectURL(url);
};
</script>
