<template>
  <AppDialog
    :open="isOpen"
    labelled-by="contributors-dialog-title"
    panel-class="surface-dialog w-full max-w-lg flex flex-col max-h-[80vh]"
    @close="emit('close')"
  >
    <div class="flex justify-between items-center p-5 border-b border-outline-variant/40">
      <div>
        <h2 id="contributors-dialog-title" class="text-lg font-bold text-on-surface">
          {{ $t('dialogs.contributors.title') }}
        </h2>
        <p class="text-xs text-on-surface-variant mt-0.5">
          {{ $t('dialogs.contributors.count', { count: contributors.length }) }}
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

    <div class="flex-1 overflow-y-auto p-6 settings-scrollbar">
      <div v-if="isLoading" class="flex flex-col items-center justify-center py-12 gap-3">
        <Loader2 class="w-7 h-7 text-primary animate-spin" />
        <p class="text-sm text-on-surface-variant">{{ $t('dialogs.contributors.loading') }}</p>
      </div>

      <div v-else-if="error" class="flex flex-col items-center justify-center py-12 gap-3 text-center">
        <AlertTriangle class="w-9 h-9 text-error" />
        <p class="text-sm text-error select-text">{{ error }}</p>
        <button
          type="button"
          class="rounded-full bg-primary px-4 py-2 text-xs font-semibold text-on-primary hover:bg-primary/90 transition-colors"
          @click="fetchContributors(true)"
        >
          {{ $t('error.dialog.retry') }}
        </button>
      </div>

      <div v-else class="grid grid-cols-3 sm:grid-cols-4 gap-4">
        <button
          v-for="c in contributors"
          :key="c.login"
          type="button"
          class="flex flex-col items-center gap-2 group rounded-xl p-2 hover:bg-surface-container transition-colors"
          @click="openProfile(c.html_url)"
        >
          <div class="w-14 h-14 rounded-full overflow-hidden border-2 border-primary/25 group-hover:border-primary transition-colors bg-secondary-container">
            <img v-if="c.avatar_url" :src="c.avatar_url" :alt="c.login" class="w-full h-full object-cover" loading="lazy" />
            <div v-else class="w-full h-full flex items-center justify-center text-lg font-bold text-on-secondary-container">
              {{ c.login.charAt(0).toUpperCase() }}
            </div>
          </div>
          <span class="text-xs font-medium text-center truncate w-full text-on-surface">{{ c.login }}</span>
        </button>
      </div>
    </div>
  </AppDialog>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue';
import { AlertTriangle, Loader2, X } from '@lucide/vue';
import { openUrl } from '@/platform';
import AppDialog from '@/shared/components/ui/dialog/AppDialog.vue';

const props = defineProps<{ isOpen: boolean }>();
const emit = defineEmits<{ close: [] }>();

interface Contributor {
  login: string;
  avatar_url: string;
  html_url: string;
  contributions: number;
}

const contributors = ref<Contributor[]>([]);
const isLoading = ref(false);
const error = ref<string | null>(null);

const fetchContributors = async (force = false) => {
  if (!force && contributors.value.length > 0) return;
  isLoading.value = true;
  error.value = null;
  try {
    const res = await fetch('https://api.github.com/repos/MicYou-Dev/MicYou/contributors', {
      headers: { Accept: 'application/vnd.github.v3+json' },
    });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    contributors.value = await res.json();
  } catch (e: unknown) {
    error.value = e instanceof Error ? e.message : String(e);
  } finally {
    isLoading.value = false;
  }
};

const openProfile = (url: string) => void openUrl(url);

watch(
  () => props.isOpen,
  (newVal) => {
    if (newVal) void fetchContributors();
  },
);
</script>
