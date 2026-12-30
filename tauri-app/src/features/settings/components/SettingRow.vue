<script setup lang="ts">
defineProps<{
  title: string;
  desc?: string;
}>();
</script>

<template>
  <div class="surface-card flex items-center justify-between gap-4">
    <div class="min-w-0">
      <h4 class="text-sm font-semibold text-on-surface">{{ title }}</h4>
      <p v-if="desc" class="text-xs text-on-surface-variant mt-0.5 leading-relaxed">{{ desc }}</p>
    </div>
    <div class="shrink-0">
      <slot />
    </div>
  </div>
</template>
