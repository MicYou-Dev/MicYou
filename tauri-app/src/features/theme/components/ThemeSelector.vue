<template>
  <div class="flex flex-wrap gap-2.5" role="radiogroup" :aria-label="$t('settings.themeColor.title')">
    <button
      v-for="theme in themes"
      :key="theme.id"
      type="button"
      role="radio"
      :aria-checked="modelValue === theme.id"
      :aria-label="theme.label"
      :title="theme.label"
      :disabled="disabled"
      class="w-7 h-7 rounded-full flex items-center justify-center transition-all duration-200 border-2 disabled:pointer-events-none disabled:opacity-40"
      :class="modelValue === theme.id ? 'border-on-surface scale-110 shadow-md' : 'border-transparent hover:scale-110 shadow-xs'"
      :style="{ backgroundColor: theme.color }"
      @click="emit('update:modelValue', theme.id)"
    >
      <Check v-if="modelValue === theme.id" class="w-3.5 h-3.5 text-white drop-shadow-sm" />
    </button>

    <button
      type="button"
      role="radio"
      :aria-checked="modelValue === 'theme-custom'"
      :aria-label="$t('settings.theme.customColor')"
      :title="$t('settings.theme.customColor')"
      :disabled="disabled"
      class="w-7 h-7 rounded-full flex items-center justify-center transition-all duration-200 border-2 disabled:pointer-events-none disabled:opacity-40"
      :class="modelValue === 'theme-custom' ? 'border-on-surface scale-110 shadow-md' : 'border-transparent hover:scale-110 shadow-xs'"
      :style="customStyle"
      @click="emit('open-custom')"
    >
      <Palette v-if="modelValue !== 'theme-custom'" class="w-3.5 h-3.5 text-white drop-shadow-sm opacity-95" />
      <Check v-else class="w-3.5 h-3.5 text-white drop-shadow-sm" />
    </button>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { Check, Palette } from '@lucide/vue';
import { BUILTIN_THEMES } from '../composables/useTheme';

const props = defineProps<{
  modelValue: string;
  customH: number;
  customS: number;
  customL: number;
  disabled?: boolean;
}>();

const emit = defineEmits<{
  'update:modelValue': [value: string];
  'open-custom': [];
}>();

const themes = Object.entries(BUILTIN_THEMES).map(([id, hsl]) => ({
  id,
  label: id.replace('theme-', '').replace(/^\w/, (c) => c.toUpperCase()),
  color: `hsl(${hsl.h}, ${hsl.s}%, ${hsl.l}%)`,
}));

const customStyle = computed(() => {
  if (props.modelValue === 'theme-custom') {
    return { backgroundColor: `hsl(${props.customH}, ${props.customS}%, ${props.customL}%)` };
  }
  return {
    background:
      'conic-gradient(from 90deg, hsl(350, 40%, 60%), hsl(25, 40%, 55%), hsl(150, 30%, 50%), hsl(215, 35%, 55%), hsl(270, 30%, 60%), hsl(350, 40%, 60%))',
  };
});
</script>
