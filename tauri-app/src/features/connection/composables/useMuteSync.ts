import { useStorage } from '@vueuse/core';
import { command } from '@/platform';

/**
 * Whether mute state is synchronized with the mobile client.
 *
 * Backed by `useStorage` so the main window and the standalone `#/settings`
 * webview stay in sync via storage events, while `persistMuteSync()` writes
 * directly to `server.json` for the Rust backend, CLI, and TUI.
 */
export const muteSyncEnabled = useStorage<boolean>('micyou_mute_sync', true);

export async function loadMuteSyncFromServer(): Promise<boolean> {
  try {
    const prefs = await command('get_server_prefs');
    if (prefs && prefs.muteSync !== undefined) {
      muteSyncEnabled.value = prefs.muteSync;
    }
  } catch (e) {
    console.warn('Failed to load muteSync from server.json:', e);
  }
  return muteSyncEnabled.value;
}

export async function setMuteSync(enabled: boolean): Promise<void> {
  const previous = muteSyncEnabled.value;
  muteSyncEnabled.value = enabled;
  try {
    const prefs = await command('get_server_prefs');
    await command('save_server_prefs', {
      prefs: { ...prefs, muteSync: enabled },
    });
  } catch (e) {
    muteSyncEnabled.value = previous;
    console.error('Failed to persist muteSync:', e);
  }
}

export function useMuteSync() {
  return { muteSyncEnabled, loadMuteSyncFromServer, setMuteSync };
}
