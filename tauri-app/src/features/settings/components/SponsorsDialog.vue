<template>
  <AppDialog
    :open="isOpen"
    labelled-by="sponsors-dialog-title"
    panel-class="surface-dialog relative w-full max-w-lg flex flex-col max-h-[80vh]"
    @close="emit('close')"
  >
    <div class="flex justify-between items-center p-5 border-b border-outline-variant/40">
      <div>
        <h2 id="sponsors-dialog-title" class="text-lg font-bold text-on-surface">
          {{ $t('dialogs.sponsors.title') }}
        </h2>
        <p class="text-xs text-on-surface-variant mt-0.5">
          {{ $t('dialogs.sponsors.count', { count: sponsors.length }) }}
        </p>
      </div>
      <button
        type="button"
        class="p-2 rounded-full hover:bg-surface-variant/60 transition-colors"
        :aria-label="$t('dialogs.close')"
        @click="emit('close')"
      >
        <X class="w-4 h-4 text-on-surface" />
      </button>
    </div>

    <div class="flex-1 overflow-y-auto p-5 flex flex-col gap-4 settings-scrollbar">
      <div class="bg-surface-container rounded-xl p-3 text-xs text-on-surface-variant border border-outline-variant/30">
        {{ $t('dialogs.sponsors.disclaimer') }}
      </div>

      <div v-if="isLoading" class="flex flex-col items-center justify-center py-12 gap-3">
        <Loader2 class="w-7 h-7 text-primary animate-spin" />
        <p class="text-sm text-on-surface-variant">{{ $t('dialogs.sponsors.loading') }}</p>
      </div>

      <div v-else-if="error" class="flex flex-col items-center justify-center py-12 gap-3 text-center">
        <AlertTriangle class="w-9 h-9 text-error" />
        <p class="text-sm text-error select-text">{{ error }}</p>
        <button
          type="button"
          class="rounded-full bg-primary px-4 py-2 text-xs font-semibold text-on-primary hover:bg-primary/90 transition-colors"
          @click="fetchSponsors(true)"
        >
          {{ $t('error.dialog.retry') }}
        </button>
      </div>

      <div v-else-if="sponsors.length === 0" class="flex flex-col items-center justify-center py-12 gap-3 text-center">
        <Heart class="w-9 h-9 text-primary/70" />
        <p class="text-sm text-on-surface-variant">{{ $t('dialogs.sponsors.empty') }}</p>
      </div>

      <div v-else class="flex flex-col gap-2 pb-16">
        <div
          v-for="(item, idx) in sponsors"
          :key="idx"
          class="bg-surface-container rounded-xl p-3 flex items-center gap-3.5 border border-outline-variant/30"
        >
          <div class="w-10 h-10 rounded-full overflow-hidden bg-secondary-container border border-outline-variant/40 shrink-0">
            <img
              v-if="item.user?.avatar"
              :src="item.user.avatar"
              :alt="item.user.name || $t('dialogs.sponsors.anonymous')"
              class="w-full h-full object-cover"
              loading="lazy"
            />
            <div v-else class="w-full h-full flex items-center justify-center text-sm font-bold text-on-secondary-container">
              {{ item.user?.name?.charAt(0).toUpperCase() || '?' }}
            </div>
          </div>

          <div class="flex-1 min-w-0">
            <p class="text-sm font-medium text-on-surface truncate">
              {{ item.user?.name || $t('dialogs.sponsors.anonymous') }}
            </p>
            <p class="text-xs text-on-surface-variant">
              {{ formatTime(item.first_pay_time || item.create_time) }}
            </p>
          </div>

          <div class="text-sm font-bold text-primary font-mono">¥{{ item.all_sum_amount }}</div>
        </div>
      </div>
    </div>

    <button
      type="button"
      class="absolute bottom-5 right-5 w-11 h-11 bg-primary text-on-primary rounded-full flex items-center justify-center shadow-lg hover:bg-primary/90 transition-colors"
      :title="$t('dialogs.sponsors.title')"
      :aria-label="$t('dialogs.sponsors.title')"
      @click="openAfdian"
    >
      <Heart class="w-5 h-5" />
    </button>
  </AppDialog>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue';
import { AlertTriangle, Heart, Loader2, X } from '@lucide/vue';
import { command, openUrl } from '@/platform';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';

const props = defineProps<{ isOpen: boolean }>();
const emit = defineEmits<{ close: [] }>();

const sponsors = ref<any[]>([]);
const isLoading = ref(false);
const error = ref<string | null>(null);

const formatTime = (ts: number) => {
  if (!ts) return '';
  const d = new Date(ts * 1000);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
};

const fetchSponsors = async (force = false) => {
  if (!force && sponsors.value.length > 0) return;
  isLoading.value = true;
  error.value = null;
  try {
    const res: string = await command('get_sponsors');
    const data = JSON.parse(res);
    if (data.ec === 200 && data.data?.list) {
      const list = data.data.list;
      list.sort((a: any, b: any) => {
        const ta = a.first_pay_time > 0 ? a.first_pay_time : a.create_time;
        const tb = b.first_pay_time > 0 ? b.first_pay_time : b.create_time;
        return tb - ta;
      });
      sponsors.value = list;
    } else {
      throw new Error(data.em || `API Error: ${data.ec}`);
    }
  } catch (e: unknown) {
    error.value = e instanceof Error ? e.message : String(e);
  } finally {
    isLoading.value = false;
  }
};

const openAfdian = () => void openUrl('https://afdian.com/a/LanRhyme');

watch(
  () => props.isOpen,
  (newVal) => {
    if (newVal) void fetchSponsors();
  },
);
</script>
