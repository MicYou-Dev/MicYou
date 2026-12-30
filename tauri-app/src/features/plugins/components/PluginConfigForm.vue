<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue';
import type { PluginView } from '@/platform';
import MD3Switch from '@/shared/components/ui/switch/MD3Switch.vue';
import { usePlugins } from '../composables/usePlugins';

const props = defineProps<{
  pluginId: string;
  schema: NonNullable<PluginView['configSchema']>;
}>();

const p = usePlugins();
const emit = defineEmits<{ saved: [] }>();
const values = reactive<Record<string, unknown>>({});
const saving = ref(false);
const saveError = ref<string | null>(null);

function load() {
  saveError.value = null;
  p.getConfig(props.pluginId)
    .then((cfg) => {
      const c = (cfg ?? {}) as Record<string, unknown>;
      for (const f of props.schema.fields) {
        values[f.key] = f.key in c ? c[f.key] : (f.default ?? '');
      }
    })
    .catch(() => {
      for (const f of props.schema.fields) {
        values[f.key] = f.default ?? '';
      }
    });
}

onMounted(load);
watch(() => props.pluginId, load);

async function save() {
  saving.value = true;
  saveError.value = null;
  try {
    const results = await Promise.all(
      props.schema.fields.map((f) => p.saveConfig(props.pluginId, f.key, values[f.key])),
    );
    if (results.every(Boolean)) {
      emit('saved');
    } else {
      saveError.value = p.error.value || 'Failed to save configuration';
    }
  } catch (e) {
    saveError.value = String(e);
  } finally {
    saving.value = false;
  }
}

function label(f: { key: string; label?: string | null }) {
  return f.label || f.key;
}
</script>

<template>
  <div class="space-y-4 pt-2">
    <p v-if="saveError" class="rounded-xl bg-error-container px-3 py-2 text-xs text-on-error-container select-text">
      {{ saveError }}
    </p>
    <div v-for="f in schema.fields" :key="f.key" class="space-y-1.5">
      <div v-if="f.fieldType === 'boolean'" class="flex items-center justify-between gap-3">
        <div>
          <div class="text-sm font-medium text-on-surface">{{ label(f) }}</div>
          <div v-if="f.description" class="text-xs text-on-surface-variant">{{ f.description }}</div>
        </div>
        <MD3Switch
          :model-value="Boolean(values[f.key])"
          :aria-label="label(f)"
          @update:model-value="(val) => (values[f.key] = val)"
        />
      </div>

      <div v-else-if="f.fieldType === 'number'" class="space-y-1">
        <div class="flex items-center justify-between">
          <label :for="`pf-${f.key}`" class="text-sm font-medium text-on-surface">{{ label(f) }}</label>
          <span class="text-xs font-mono text-primary">{{ values[f.key] }}</span>
        </div>
        <input
          :id="`pf-${f.key}`"
          v-model.number="values[f.key] as number"
          type="range"
          class="w-full accent-[hsl(var(--primary))]"
          :min="f.min ?? 0"
          :max="f.max ?? 10"
          :step="f.step ?? 0.01"
        />
        <div v-if="f.description" class="text-xs text-on-surface-variant">{{ f.description }}</div>
      </div>

      <div v-else-if="f.fieldType === 'select'" class="space-y-1">
        <label :for="`pf-${f.key}`" class="text-sm font-medium text-on-surface">{{ label(f) }}</label>
        <select
          :id="`pf-${f.key}`"
          v-model="values[f.key] as string"
          class="w-full px-3 py-2 rounded-xl bg-surface-container border border-outline-variant/50 text-on-surface text-sm"
        >
          <option v-for="o in f.options" :key="o.value" :value="o.value">
            {{ o.label || o.value }}
          </option>
        </select>
        <div v-if="f.description" class="text-xs text-on-surface-variant">{{ f.description }}</div>
      </div>

      <div v-else class="space-y-1">
        <label :for="`pf-${f.key}`" class="text-sm font-medium text-on-surface">{{ label(f) }}</label>
        <input
          :id="`pf-${f.key}`"
          v-model="values[f.key] as string"
          type="text"
          class="w-full px-3 py-2 rounded-xl bg-surface-container border border-outline-variant/50 text-on-surface text-sm"
        />
        <div v-if="f.description" class="text-xs text-on-surface-variant">{{ f.description }}</div>
      </div>
    </div>

    <div class="flex justify-end pt-2">
      <button
        type="button"
        :disabled="saving"
        class="px-4 py-2 rounded-full bg-primary text-on-primary hover:bg-primary/90 text-xs font-semibold transition-colors disabled:opacity-50"
        @click="save"
      >
        {{ $t('plugins.save') }}
      </button>
    </div>
  </div>
</template>
