<script setup lang="ts">
import MD3Switch from '@/shared/components/ui/switch/MD3Switch.vue';

const enabled = defineModel<boolean>({ required: true });

const props = defineProps<{
  title: string;
  desc?: string;
  disabled?: boolean;
}>();

const toggle = () => {
  if (!props.disabled) enabled.value = !enabled.value;
};
</script>

<template>
  <div class="surface-card space-y-4">
    <div
      class="flex justify-between items-center gap-4"
      :class="disabled ? 'opacity-70' : 'cursor-pointer'"
      @click="toggle"
    >
      <div class="min-w-0">
        <span class="text-sm font-semibold text-on-surface">{{ title }}</span>
        <p v-if="desc" class="text-xs text-on-surface-variant mt-0.5">{{ desc }}</p>
        <slot name="hint" />
      </div>
      <div @click.stop>
        <MD3Switch v-model="enabled" :disabled="disabled" :aria-label="title" />
      </div>
    </div>
    <div v-if="enabled && $slots.default" class="pt-4 border-t border-outline-variant/40">
      <slot />
    </div>
  </div>
</template>
