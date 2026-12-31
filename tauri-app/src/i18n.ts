import { createI18n } from 'vue-i18n';
import en from './shared/locales/en.json';

export const APP_LANGUAGES = [
  ['zh', '简体中文'],
  ['en', 'English'],
  ['cat', '喵喵语 (´,,•ω•,,)'],
  ['zh-hk', '粤语'],
  ['zh-tw', '繁體中文（台灣）'],
  ['zh-ss', '中国人（坚硬）'],
  ['lzh', '文言'],
] as const;

const LOCALES = ['en', 'zh', 'cat', 'zh-hk', 'zh-tw', 'zh-ss', 'lzh'] as const;
export type AppLocale = (typeof LOCALES)[number];

const localeLoaders: Record<Exclude<AppLocale, 'en'>, () => Promise<{ default: Record<string, unknown> }>> = {
  zh: () => import('./shared/locales/zh.json'),
  cat: () => import('./shared/locales/cat.json'),
  'zh-hk': () => import('./shared/locales/zh-hk.json'),
  'zh-tw': () => import('./shared/locales/zh-tw.json'),
  'zh-ss': () => import('./shared/locales/zh-ss.json'),
  lzh: () => import('./shared/locales/lzh.json'),
};

const loadedLocales = new Set<AppLocale>(['en']);

export const getSystemLocale = (): AppLocale => {
  const lang = (navigator.language || 'en').toLowerCase();
  if (lang.startsWith('zh-hk') || lang.startsWith('zh-mo')) return 'zh-hk';
  if (lang.startsWith('zh-tw') || lang.startsWith('zh-hant')) return 'zh-tw';
  if (lang.startsWith('zh')) return 'zh';
  return 'en';
};

export const isLocale = (value: string | null): value is AppLocale =>
  (LOCALES as readonly (string | null)[]).includes(value);

/** Maps the stored language setting ("system" or a locale) to a locale. */
export const resolveLocale = (saved: string | null): AppLocale =>
  isLocale(saved) ? saved : getSystemLocale();

function syncDocumentLang(loc: AppLocale) {
  if (typeof document === 'undefined') return;
  const htmlLang = loc === 'zh' || loc === 'zh-ss' || loc === 'lzh' || loc === 'cat'
    ? 'zh-CN'
    : loc === 'zh-tw'
      ? 'zh-TW'
      : loc === 'zh-hk'
        ? 'zh-HK'
        : 'en';
  document.documentElement.lang = htmlLang;
}

const initialLocale = resolveLocale(localStorage.getItem('micyou_language'));

export const i18n = createI18n({
  legacy: false,
  locale: 'en',
  fallbackLocale: 'en',
  messages: { en },
});

async function ensureLocaleLoaded(loc: AppLocale) {
  if (loadedLocales.has(loc)) return;
  const loader = localeLoaders[loc as Exclude<AppLocale, 'en'>];
  if (!loader) return;
  const mod = await loader();
  i18n.global.setLocaleMessage(loc, mod.default as typeof en);
  loadedLocales.add(loc);
}

let localeRequestId = 0;

export async function setLocale(setting: string) {
  const requestId = ++localeRequestId;
  const target = resolveLocale(setting);
  await ensureLocaleLoaded(target);
  if (requestId !== localeRequestId) return;
  i18n.global.locale.value = target as typeof i18n.global.locale.value;
  syncDocumentLang(target);
}

/** Loads the active locale chunk before the Vue app mounts so first paint has zero untranslated flash. */
export async function initLocale() {
  await setLocale(initialLocale);
}

window.addEventListener('storage', (event) => {
  if (event.key === 'micyou_language') void setLocale(event.newValue ?? 'system');
});
