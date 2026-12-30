<script setup lang="ts">
import { onUnmounted, ref, watch } from 'vue';

const props = defineProps<{
  level: number; // 0 to 100
}>();

const CIRCUMFERENCE = 2 * Math.PI * 35;
const arcRef = ref<SVGCircleElement | null>(null);
const dotRef = ref<SVGCircleElement | null>(null);

let smoothed = 0;
let animFrame: number | null = null;
const reducedMotion =
  typeof window !== 'undefined' &&
  window.matchMedia('(prefers-reduced-motion: reduce)').matches;

function render(value: number) {
  const arc = arcRef.value;
  if (arc) {
    arc.setAttribute('stroke-dashoffset', String(CIRCUMFERENCE * (1 - value)));
  }
  const dot = dotRef.value;
  if (dot) {
    if (value > 0.04) {
      const angle = value * Math.PI * 2;
      dot.setAttribute('cx', String(50 + 35 * Math.cos(angle)));
      dot.setAttribute('cy', String(50 + 35 * Math.sin(angle)));
      dot.setAttribute('opacity', '1');
    } else {
      dot.setAttribute('opacity', '0');
    }
  }
}

function tick() {
  const target = Math.max(0, Math.min(100, props.level)) / 100;
  if (reducedMotion) {
    smoothed = target;
    render(smoothed);
    animFrame = null;
    return;
  }
  smoothed += (target - smoothed) * 0.14;
  if (Math.abs(smoothed - target) > 0.002) {
    render(smoothed);
    animFrame = requestAnimationFrame(tick);
  } else {
    smoothed = target;
    render(smoothed);
    animFrame = null;
  }
}

watch(
  () => props.level,
  () => {
    if (animFrame === null) {
      animFrame = requestAnimationFrame(tick);
    }
  },
  { immediate: true },
);

onUnmounted(() => {
  if (animFrame !== null) cancelAnimationFrame(animFrame);
});
</script>

<template>
  <div class="relative w-full h-full flex items-center justify-center">
    <svg
      class="absolute inset-0 w-full h-full -rotate-90 pointer-events-none"
      viewBox="0 0 100 100"
      overflow="visible"
      aria-hidden="true"
    >
      <circle
        cx="50"
        cy="50"
        r="35"
        fill="none"
        stroke="currentColor"
        stroke-width="2.2"
        class="opacity-20 text-primary"
      />
      <circle
        ref="arcRef"
        cx="50"
        cy="50"
        r="35"
        fill="none"
        stroke="currentColor"
        stroke-width="2.4"
        class="text-primary"
        stroke-linecap="round"
        :stroke-dasharray="CIRCUMFERENCE"
        :stroke-dashoffset="CIRCUMFERENCE"
      />
      <circle
        ref="dotRef"
        cx="85"
        cy="50"
        r="2"
        fill="currentColor"
        opacity="0"
        class="text-primary"
      />
    </svg>

    <div class="relative z-10 flex items-center justify-center">
      <slot />
    </div>
  </div>
</template>
