<script setup lang="ts">
import { SliderRange, SliderRoot, SliderThumb, SliderTrack } from 'reka-ui';

defineProps<{
  modelValue: number;
  min?: number;
  max?: number;
  step?: number;
  ariaLabel?: string;
  disabled?: boolean;
}>();

const emits = defineEmits<{
  (e: 'update:modelValue', value: number): void;
}>();
</script>

<template>
  <SliderRoot
    class="group relative flex w-full touch-none select-none items-center py-4 cursor-pointer data-disabled:opacity-50 data-disabled:cursor-not-allowed"
    :min="min"
    :max="max"
    :step="step"
    :disabled="disabled"
    :model-value="[modelValue]"
    @update:model-value="(v) => { if (v && v.length > 0) emits('update:modelValue', v[0]); }"
  >
    <SliderTrack class="relative h-3.5 w-full grow overflow-hidden rounded-full bg-surface-variant/75 transition-colors duration-200 group-hover:bg-surface-variant">
      <SliderRange class="absolute h-full bg-primary transition-colors duration-100 ease-out" />
    </SliderTrack>
    <SliderThumb
      :aria-label="ariaLabel"
      class="block relative w-2 h-8 rounded-full border-0 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"
    >
      <div class="w-full h-full rounded-full bg-primary shadow-md transition-transform duration-150 ease-out group-hover:scale-y-110" />
    </SliderThumb>
  </SliderRoot>
</template>
