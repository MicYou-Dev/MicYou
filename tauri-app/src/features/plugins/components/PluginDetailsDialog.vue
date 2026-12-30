<template>
  <AppDialog
    :open="Boolean(plugin)"
    labelled-by="plugin-details-title"
    panel-class="surface-dialog w-full max-w-lg max-h-[75vh] flex flex-col overflow-hidden"
    @close="emit('close')"
  >
    <template v-if="plugin">
      <div class="flex items-center justify-between px-5 py-4 border-b border-outline-variant/40">
        <div class="min-w-0">
          <h2 id="plugin-details-title" class="text-base font-bold text-on-surface truncate">
            {{ displayName(plugin) }}
          </h2>
          <p class="text-xs text-on-surface-variant font-mono truncate">{{ plugin.id }}</p>
        </div>
        <button
          type="button"
          class="w-8 h-8 rounded-full hover:bg-surface-variant/60 flex items-center justify-center transition-colors"
          :aria-label="$t('dialogs.close')"
          @click="emit('close')"
        >
          <X class="w-4 h-4 text-on-surface" />
        </button>
      </div>

      <div class="flex gap-1.5 px-5 pt-3" role="tablist">
        <button
          type="button"
          role="tab"
          :aria-selected="activeTab === 'config'"
          class="px-3.5 py-1.5 rounded-full text-xs font-semibold transition-colors"
          :class="
            activeTab === 'config'
              ? 'bg-primary/15 text-primary'
              : 'text-on-surface-variant hover:bg-surface-variant/50'
          "
          @click="activeTab = 'config'"
        >
          {{ $t('plugins.config') }}
        </button>
        <button
          type="button"
          role="tab"
          :aria-selected="activeTab === 'logs'"
          class="px-3.5 py-1.5 rounded-full text-xs font-semibold transition-colors"
          :class="
            activeTab === 'logs'
              ? 'bg-primary/15 text-primary'
              : 'text-on-surface-variant hover:bg-surface-variant/50'
          "
          @click="activeTab = 'logs'"
        >
          {{ $t('plugins.logs') }}
        </button>
      </div>

      <div class="flex-1 overflow-y-auto p-5 settings-scrollbar">
        <Transition name="tab" mode="out-in">
          <div v-if="activeTab === 'config'" key="config">
            <p v-if="savedHint" class="text-xs text-success font-medium mb-2" role="status">
              {{ $t('plugins.configSaved') }}
            </p>
            <p v-if="localError" class="rounded-xl bg-error-container px-3 py-2 text-xs text-on-error-container mb-2 select-text">
              {{ localError }}
            </p>
            <PluginConfigForm
              v-if="plugin.configSchema?.fields?.length"
              :key="plugin.id"
              :plugin-id="plugin.id"
              :schema="plugin.configSchema"
              @saved="onAutoSaved"
            />
            <template v-else>
              <textarea
                v-model="configJson"
                rows="8"
                spellcheck="false"
                :aria-label="$t('plugins.config')"
                class="w-full bg-surface-container border border-outline-variant/50 rounded-xl p-3 text-xs font-mono text-on-surface"
                placeholder='{ "key": "value" }'
              />
              <div class="flex justify-end mt-3">
                <button
                  type="button"
                  class="px-4 py-2 rounded-full bg-primary text-on-primary hover:bg-primary/90 text-xs font-semibold transition-colors"
                  @click="saveConfig"
                >
                  {{ $t('plugins.save') }}
                </button>
              </div>
            </template>
          </div>

          <div v-else key="logs">
            <pre
              class="select-text max-h-72 overflow-y-auto bg-surface-container-highest/60 border border-outline-variant/40 rounded-xl p-3.5 text-[11px] font-mono text-on-surface whitespace-pre-wrap settings-scrollbar"
            >{{ logLines.join('\n') || $t('plugins.noLogs') }}</pre>
          </div>
        </Transition>
      </div>
    </template>
  </AppDialog>
</template>

<style scoped>
.tab-enter-active {
  transition: opacity 0.15s ease, transform 0.15s ease;
}
.tab-enter-from {
  opacity: 0;
  transform: translateY(4px);
}
</style>

<script setup lang="ts">
import { ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { X } from '@lucide/vue';
import type { PluginView } from '@/platform';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';
import PluginConfigForm from './PluginConfigForm.vue';
import { usePlugins } from '../composables/usePlugins';

const props = defineProps<{ plugin: PluginView | null; tab: 'config' | 'logs' }>();
const emit = defineEmits<{ close: [] }>();

const { locale } = useI18n();
const p = usePlugins();

const activeTab = ref<'config' | 'logs'>(props.tab);
const configJson = ref('{}');
const savedHint = ref(false);
const localError = ref<string | null>(null);
const logLines = ref<string[]>([]);

function displayName(plugin: PluginView) {
  const lang = locale.value;
  const map = plugin.nameI18n ?? {};
  if (map[lang]) return map[lang];
  if (lang.startsWith('zh') && map['zh-CN']) return map['zh-CN'];
  return plugin.name;
}

async function loadData(plugin: PluginView) {
  const [logsRes, cfgRes] = await Promise.allSettled([
    p.logs(plugin),
    plugin.configSchema?.fields?.length ? Promise.resolve(null) : p.getConfig(plugin.id),
  ]);
  logLines.value = logsRes.status === 'fulfilled' ? logsRes.value : [];
  if (cfgRes.status === 'fulfilled' && cfgRes.value) {
    configJson.value = JSON.stringify(cfgRes.value, null, 2);
  } else {
    configJson.value = '{}';
  }
}

async function saveConfig() {
  if (!props.plugin) return;
  localError.value = null;
  try {
    const parsed = JSON.parse(configJson.value) as Record<string, unknown>;
    const results = await Promise.all(
      Object.entries(parsed).map(([key, value]) => p.saveConfig(props.plugin!, key, value)),
    );
    if (results.every(Boolean)) {
      savedHint.value = true;
      setTimeout(() => (savedHint.value = false), 2000);
    } else {
      localError.value = p.error.value || 'Failed to save configuration';
    }
  } catch (e) {
    localError.value = String(e);
  }
}

function onAutoSaved() {
  savedHint.value = true;
  setTimeout(() => (savedHint.value = false), 2000);
}

watch(
  () => [props.plugin, props.tab] as const,
  ([plugin, tab]) => {
    activeTab.value = tab;
    configJson.value = '{}';
    savedHint.value = false;
    localError.value = null;
    if (plugin) void loadData(plugin);
  },
  { immediate: true },
);
</script>
