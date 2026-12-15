const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const { test } = require('node:test');
const vm = require('node:vm');

const html = readFileSync(join(__dirname, '../crates/micyou-core/assets/web_client.html'), 'utf8');
const script = html.match(/<script>\s*([\s\S]*?)<\/script>/)[1];
const storageKey = 'micyou-web-language';

function memoryStorage(value) {
    const values = new Map(value === undefined ? [] : [[storageKey, value]]);
    return {
        getItem: key => values.get(key) ?? null,
        setItem: (key, next) => values.set(key, next),
    };
}

function loadApp(options = {}) {
    const storage = options.storage ?? memoryStorage();
    const search = options.search ?? '';
    const navigator = {};
    if (Object.hasOwn(options, 'languages')) navigator.languages = options.languages;
    else navigator.languages = ['en-US'];
    if (Object.hasOwn(options, 'language')) navigator.language = options.language;
    else navigator.language = 'en-US';
    const document = { documentElement: { lang: 'zh' } };
    const context = vm.createContext({
        localStorage: storage,
        window: { location: { search } },
        navigator,
        document,
        URLSearchParams,
        Blob,
        URL: { createObjectURL: () => 'blob:test' },
    });
    vm.runInContext(script, context);
    const app = context.micYouApp();
    app.init();
    return { app, document };
}

for (const [label, options, expected] of [
    ['English browser', { languages: ['en-US'] }, 'en'],
    ['Chinese browser', { languages: ['zh-CN'] }, 'zh'],
    ['traditional Chinese browser', { languages: ['zh-TW'] }, 'zh'],
    ['Hong Kong Chinese browser', { languages: ['zh-HK'] }, 'zh'],
    ['case-insensitive browser locale', { languages: ['EN-gb'] }, 'en'],
    ['unsupported browser language', { languages: ['nl-NL'] }, 'en'],
    ['unsupported browser list falls back to navigator.language', { languages: ['nl-NL'], language: 'zh-CN' }, 'zh'],
    ['first supported browser preference', { languages: ['nl-NL', 'zh-CN', 'en-US'] }, 'zh'],
    ['English before Chinese preference', { languages: ['en-GB', 'zh-CN'] }, 'en'],
    ['supported browser preference beats a different navigator.language fallback', { languages: ['nl-NL', 'en-US'], language: 'zh-CN' }, 'en'],
    ['navigator.language fallback', { languages: undefined, language: 'zh-CN' }, 'zh'],
    ['empty navigator.languages fallback', { languages: [], language: 'zh-CN' }, 'zh'],
    ['no browser locale', { languages: undefined, language: undefined }, 'en'],
    ['stored English beats Chinese browser', { storage: memoryStorage('en'), languages: ['zh-CN'] }, 'en'],
    ['stored Chinese beats English browser', { storage: memoryStorage('zh'), languages: ['en-US'] }, 'zh'],
    ['invalid stored value uses browser', { storage: memoryStorage('invalid'), languages: ['zh-CN'] }, 'zh'],
    ['invalid stored value and unsupported browser', { storage: memoryStorage('invalid'), languages: ['nl-NL'] }, 'en'],
    ['English URL beats stored Chinese', { search: '?lang=en', storage: memoryStorage('zh'), languages: ['zh-CN'] }, 'en'],
    ['Chinese URL beats stored English', { search: '?lang=zh', storage: memoryStorage('en'), languages: ['en-US'] }, 'zh'],
    ['first URL value wins', { search: '?lang=en&lang=zh', storage: memoryStorage('zh') }, 'en'],
    ['invalid first URL value falls back to the next source', { search: '?lang=nl&lang=zh', languages: ['en-US'] }, 'en'],
    ['URL with other parameters', { search: '?other=value&lang=en', languages: ['zh-CN'] }, 'en'],
    ['encoded URL value', { search: '?lang=%65%6e', languages: ['zh-CN'] }, 'en'],
    ['unsupported URL uses saved choice', { search: '?lang=nl', storage: memoryStorage('zh') }, 'zh'],
    ['empty URL uses saved choice', { search: '?lang=', storage: memoryStorage('zh') }, 'zh'],
    ['unsupported URL uses browser', { search: '?lang=invalid', languages: ['zh-CN'] }, 'zh'],
    ['URL-like HTML is not accepted', { search: '?lang=%3Cscript%3E', languages: ['en-US'] }, 'en'],
]) {
    test(`initial language: ${label}`, () => {
        const { app, document } = loadApp(options);
        assert.equal(app.lang, expected);
        assert.equal(document.documentElement.lang, expected);
    });
}

test('language selection survives a new page instance in both directions', () => {
    const storage = memoryStorage();
    const { app: first } = loadApp({ storage });
    assert.equal(first.lang, 'en');
    first.setLang('zh');
    const { app: second, document } = loadApp({ storage });
    assert.equal(second.lang, 'zh');
    assert.equal(document.documentElement.lang, 'zh');
    second.setLang('en');
    assert.equal(document.documentElement.lang, 'en');
    assert.equal(loadApp({ storage, languages: ['zh-CN'] }).app.lang, 'en');
});

test('invalid saved values and unsupported selections are ignored', () => {
    const { app, document } = loadApp({ storage: {
        getItem: () => 'invalid',
        setItem: () => assert.fail('invalid selections must not be saved'),
    } });
    assert.equal(app.lang, 'en');
    for (const invalid of ['invalid', '', 'EN', 'zh-CN', null]) {
        app.setLang(invalid);
        assert.equal(app.lang, 'en');
        assert.equal(document.documentElement.lang, 'en');
    }
});

test('blocked storage does not break initialization or language switching', () => {
    const storage = {
        getItem: () => { throw new Error('Storage blocked'); },
        setItem: () => { throw new Error('Quota exceeded'); },
    };
    const { app, document } = loadApp({ storage });
    assert.equal(app.lang, 'en');
    app.setLang('zh');
    assert.equal(app.lang, 'zh');
    assert.equal(document.documentElement.lang, 'zh');
    assert.equal(loadApp({ storage, languages: ['zh-CN'] }).app.lang, 'zh');
    assert.equal(loadApp({ storage, search: '?lang=en', languages: ['zh-CN'] }).app.lang, 'en');
});

test('automatic and URL language selection never persist a preference', () => {
    for (const search of ['', '?lang=en', '?lang=zh', '?lang=invalid']) {
        loadApp({ search, languages: ['zh-CN'], storage: {
            getItem: () => null,
            setItem: () => assert.fail('only explicit menu selections should be saved'),
        } });
    }
    const storage = memoryStorage('zh');
    assert.equal(loadApp({ storage, search: '?lang=en' }).app.lang, 'en');
    assert.equal(storage.getItem(storageKey), 'zh');
    assert.equal(loadApp({ storage }).app.lang, 'zh');
});

test('menu selection applies now; the URL override applies again on reload', () => {
    const storage = memoryStorage();
    const { app, document } = loadApp({ storage, search: '?lang=en' });
    app.setLang('zh');
    assert.equal(app.lang, 'zh');
    assert.equal(document.documentElement.lang, 'zh');
    assert.equal(storage.getItem(storageKey), 'zh');
    assert.equal(loadApp({ storage, search: '?lang=en' }).app.lang, 'en');
    assert.equal(loadApp({ storage }).app.lang, 'zh');
});

test('English default document and translated controls agree', () => {
    assert.ok(html.includes('<html lang="en">'), 'the initial document language should be English');
    const { app } = loadApp({ languages: ['nl-NL'] });
    assert.equal(app.statusLabel, 'Tap to connect');
    assert.equal(app.muteLabel, 'Mute');
    assert.equal(app.helpTitle, 'Instructions');
    app.isMuted = true;
    assert.equal(app.muteLabel, 'Unmute');
    app.streamState = 'error';
    assert.equal(app.statusLabel, 'Could not start streaming');
});
