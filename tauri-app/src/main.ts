import { createApp, type Component } from 'vue';
import './shared/assets/index.css';
import { i18n, initLocale } from './i18n';

const hash = window.location.hash;
const loadRoot: () => Promise<{ default: Component }> = hash.startsWith('#/plugin/')
  ? () => import('./features/plugins/components/PluginPanelWindow.vue')
  : hash === '#/settings'
    ? () => import('./features/settings/components/SettingsWindow.vue')
    : () => import('./App.vue');

void Promise.all([initLocale(), loadRoot()]).then(([, { default: RootComponent }]) => {
  const app = createApp(RootComponent);
  app.use(i18n);
  app.mount('#app');
});
