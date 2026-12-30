<template>
  <AppDialog
    :open="isOpen"
    labelled-by="custom-color-dialog-title"
    panel-class="surface-dialog w-full max-w-sm p-6"
    @close="emit('close')"
  >
    <div class="flex items-center justify-between mb-5">
      <h3 id="custom-color-dialog-title" class="text-lg font-bold text-on-surface">
        {{ $t('settings.customColor.title') }}
      </h3>
      <button
        type="button"
        class="w-8 h-8 rounded-full bg-surface-container hover:bg-surface-variant flex items-center justify-center transition-colors"
        :aria-label="$t('dialogs.close')"
        @click="emit('close')"
      >
        <X class="w-4 h-4 text-on-surface" />
      </button>
    </div>

    <div
      class="w-full h-24 rounded-2xl mb-6 shadow-inner flex items-center justify-center border border-outline-variant/40 transition-colors duration-200"
      :style="{ backgroundColor: `hsl(${localH}, ${localS}%, ${localL}%)` }"
    >
      <span class="text-sm font-semibold" :style="{ color: `hsl(${localH}, ${localS}%, ${localL < 50 ? 95 : 12}%)` }">
        {{ $t('settings.customColor.preview') }}
      </span>
    </div>

    <div class="space-y-5">
      <div class="space-y-2">
        <div class="flex justify-between items-center">
          <label for="custom-color-hue" class="text-sm font-medium text-on-surface">
            {{ $t('settings.customColor.hue') }}
          </label>
          <span class="text-xs text-on-surface-variant font-mono">{{ localH }}°</span>
        </div>
        <input
          id="custom-color-hue"
          type="range"
          min="0"
          max="360"
          v-model.number="localH"
          class="w-full h-3 rounded-full appearance-none cursor-pointer hue-slider"
        />
      </div>

      <div class="flex items-center justify-between pt-2 border-t border-outline-variant/40">
        <span class="text-sm font-medium text-on-surface">{{ $t('settings.customColor.advanced') }}</span>
        <MD3Switch v-model="advanced" :aria-label="$t('settings.customColor.advanced')" />
      </div>

      <div v-if="advanced" class="space-y-4 animate-pop-in">
        <div class="space-y-1">
          <div class="flex justify-between items-center">
            <span class="text-xs font-medium text-on-surface-variant">{{ $t('settings.customColor.saturation') }}</span>
            <span class="text-xs text-on-surface-variant font-mono">{{ localS }}%</span>
          </div>
          <MD3Slider :min="0" :max="100" :aria-label="$t('settings.customColor.saturation')" v-model="localS" />
        </div>
        <div class="space-y-1">
          <div class="flex justify-between items-center">
            <span class="text-xs font-medium text-on-surface-variant">{{ $t('settings.customColor.lightness') }}</span>
            <span class="text-xs text-on-surface-variant font-mono">{{ localL }}%</span>
          </div>
          <MD3Slider :min="0" :max="100" :aria-label="$t('settings.customColor.lightness')" v-model="localL" />
        </div>
      </div>
      <div v-else class="text-xs text-on-surface-variant text-center py-2">
        {{ $t('settings.customColor.autoManaged') }}
      </div>
    </div>

    <div class="flex gap-3 mt-7">
      <button
        type="button"
        class="flex-1 py-2.5 rounded-xl font-medium text-sm bg-surface-container hover:bg-surface-variant text-on-surface transition-colors"
        @click="emit('close')"
      >
        {{ $t('dialogs.cancel') }}
      </button>
      <button
        type="button"
        class="flex-1 py-2.5 rounded-xl font-semibold text-sm bg-primary text-on-primary hover:bg-primary/90 transition-colors shadow-xs"
        @click="applyColor"
      >
        {{ $t('dialogs.apply') }}
      </button>
    </div>
  </AppDialog>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue';
import { X } from '@lucide/vue';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';
import MD3Switch from '@/shared/components/ui/switch/MD3Switch.vue';
import MD3Slider from '@/shared/components/ui/slider/MD3Slider.vue';

const props = defineProps<{
  isOpen: boolean;
  initialH: number;
  initialS?: number;
  initialL?: number;
}>();

const emit = defineEmits<{
  close: [];
  apply: [color: { h: number; s: number; l: number }];
}>();

const localH = ref(props.initialH ?? 215);
const localS = ref(props.initialS ?? 35);
const localL = ref(props.initialL ?? 55);
const advanced = ref(false);

watch(
  () => props.isOpen,
  (newVal) => {
    if (newVal) {
      localH.value = props.initialH ?? 215;
      localS.value = props.initialS ?? 35;
      localL.value = props.initialL ?? 55;
      advanced.value = localS.value !== 35 || localL.value !== 55;
    }
  },
);

watch([localH, advanced], () => {
  if (!advanced.value) {
    localS.value = 35;
    localL.value = 55;
  }
});

const applyColor = () => {
  emit('apply', { h: localH.value, s: localS.value, l: localL.value });
  emit('close');
};
</script>

<style scoped>
.hue-slider {
  background: linear-gradient(
    to right,
    #ff0000 0%,
    #ffff00 17%,
    #00ff00 33%,
    #00ffff 50%,
    #0000ff 67%,
    #ff00ff 83%,
    #ff0000 100%
  );
}
.hue-slider::-webkit-slider-thumb {
  -webkit-appearance: none;
  appearance: none;
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: white;
  border: 2px solid #ccc;
  box-shadow: 0 2px 4px rgba(0, 0, 0, 0.2);
  cursor: pointer;
}
.hue-slider::-moz-range-thumb {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: white;
  border: 2px solid #ccc;
  box-shadow: 0 2px 4px rgba(0, 0, 0, 0.2);
  cursor: pointer;
}
</style>
