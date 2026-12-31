import { ref } from 'vue';
import type { ConfirmDialogOptions } from '@/shared/components/ui/dialog/ConfirmDialog.vue';

interface ActiveDialog extends ConfirmDialogOptions {
  resolve: (confirmed: boolean) => void;
}

const activeDialog = ref<ActiveDialog | null>(null);

/** Non-blocking in-app replacement for native `window.confirm()`. */
export function askConfirm(options: ConfirmDialogOptions): Promise<boolean> {
  return new Promise((resolve) => {
    activeDialog.value?.resolve(false);
    activeDialog.value = { ...options, alertOnly: false, resolve };
  });
}

/** Non-blocking in-app replacement for native `window.alert()`. */
export function showAlert(title: string, message: string): Promise<void> {
  return new Promise((resolve) => {
    activeDialog.value?.resolve(false);
    activeDialog.value = {
      title,
      message,
      alertOnly: true,
      resolve: () => resolve(),
    };
  });
}

export function useConfirmDialog() {
  const onConfirm = () => {
    const current = activeDialog.value;
    activeDialog.value = null;
    current?.resolve(true);
  };
  const onCancel = () => {
    const current = activeDialog.value;
    activeDialog.value = null;
    current?.resolve(false);
  };
  return { activeDialog, onConfirm, onCancel };
}
