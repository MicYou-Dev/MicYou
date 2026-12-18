import { expect, test, type Page } from '@playwright/test';

async function clickLanguageOption(page: Page, browserName: string, label: string) {
    const option = page.getByRole('button', { name: label, exact: true });
    if (browserName !== 'webkit') {
        await option.click();
        return;
    }

    // Mobile WebKit keeps the menu opacity transition active in headless mode.
    // Use a real touch after verifying the rendered option is the hit target.
    const bounds = await option.boundingBox();
    expect(bounds).not.toBeNull();
    const point = { x: bounds!.x + bounds!.width / 2, y: bounds!.y + bounds!.height / 2 };
    const hit = await page.evaluate(({ x, y }) => {
        const element = document.elementFromPoint(x, y)?.closest('.lang-menu-item');
        return element?.textContent?.trim() ?? null;
    }, point);
    expect(hit).toBe(label);
    await page.touchscreen.tap(point.x, point.y);
}

test('English is the first-visit fallback; explicit choices survive reloads', async ({ page, browserName }) => {
    const errors: string[] = [];
    page.on('pageerror', error => errors.push(error.message));
    await page.goto('/');
    await expect(page.getByRole('button', { name: 'Tap to connect', exact: true })).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('lang', 'en');

    await page.getByRole('button', { name: 'EN', exact: true }).click();
    await clickLanguageOption(page, browserName, '简体中文');
    await expect(page.getByRole('button', { name: '点击开始连接', exact: true })).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('lang', 'zh');
    await page.reload();
    await expect(page.getByRole('button', { name: '点击开始连接', exact: true })).toBeVisible();

    await page.getByRole('button', { name: '中文', exact: true }).click();
    await clickLanguageOption(page, browserName, 'English');
    await expect(page.getByRole('button', { name: 'Tap to connect', exact: true })).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('lang', 'en');
    await page.reload();
    await expect(page.getByRole('button', { name: 'Tap to connect', exact: true })).toBeVisible();
    expect(errors).toEqual([]);
});

test('a valid URL language overrides storage without saving over that choice', async ({ page, browserName }) => {
    await page.goto('/?source=qr&lang=en');
    await page.evaluate(() => localStorage.setItem('micyou-web-language', 'zh'));
    await page.reload();
    await expect(page.getByRole('button', { name: 'Tap to connect', exact: true })).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('lang', 'en');
    await page.getByRole('button', { name: 'EN', exact: true }).click();
    await clickLanguageOption(page, browserName, '简体中文');
    await expect(page.locator('html')).toHaveAttribute('lang', 'zh');
    await expect.poll(() => page.evaluate(() => localStorage.getItem('micyou-web-language'))).toBe('zh');

    await page.reload();
    await expect(page.getByRole('button', { name: 'Tap to connect', exact: true })).toBeVisible();
    await page.goto('/');
    await expect(page.getByRole('button', { name: '点击开始连接', exact: true })).toBeVisible();
});

test.describe('Chinese browser locale', () => {
    test.use({ locale: 'zh-CN' });

    test('selects Chinese only when there is no URL or saved preference', async ({ page }) => {
        await page.goto('/');
        await expect(page.getByRole('button', { name: '点击开始连接', exact: true })).toBeVisible();
        await expect(page.locator('html')).toHaveAttribute('lang', 'zh');
        await page.goto('/?lang=en');
        await expect(page.getByRole('button', { name: 'Tap to connect', exact: true })).toBeVisible();
        await expect(page.locator('html')).toHaveAttribute('lang', 'en');
    });
});

test.describe('unsupported browser locale', () => {
    test.use({ locale: 'nl-NL' });

    test('falls back to English', async ({ page }) => {
        await page.goto('/');
        await expect(page.getByRole('button', { name: 'Tap to connect', exact: true })).toBeVisible();
        await expect(page.locator('html')).toHaveAttribute('lang', 'en');
    });
});

test('falls back to navigator.language when the preference list has no supported language', async ({ page }) => {
    await page.addInitScript(() => {
        Object.defineProperty(navigator, 'languages', { configurable: true, get: () => ['nl-NL'] });
        Object.defineProperty(navigator, 'language', { configurable: true, get: () => 'zh-CN' });
    });
    await page.goto('/');
    await expect(page.getByRole('button', { name: '点击开始连接', exact: true })).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('lang', 'zh');
});

test('blocked browser storage does not prevent language detection or switching', async ({ page, browserName }) => {
    await page.addInitScript(() => {
        Object.defineProperty(window, 'localStorage', {
            configurable: true,
            get() { throw new DOMException('Storage blocked', 'SecurityError'); },
        });
    });
    await page.goto('/?lang=zh');
    await expect(page.getByRole('button', { name: '点击开始连接', exact: true })).toBeVisible();
    await page.getByRole('button', { name: '中文', exact: true }).click();
    await clickLanguageOption(page, browserName, 'English');
    await expect(page.getByRole('button', { name: 'Tap to connect', exact: true })).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('lang', 'en');
});

test('help opens and closes without microphone permission or a running audio backend', async ({ page }) => {
    await page.goto('/');
    await page.getByRole('button', { name: 'Help', exact: true }).click();
    await expect(page.getByRole('heading', { name: 'Instructions', exact: true })).toBeVisible();
    await expect(page.locator('.help-overlay')).toHaveCSS('opacity', '1');
    await page.locator('.help-close-btn').click();
    // The existing sheet animates out with opacity rather than display: none.
    await expect(page.locator('.help-overlay')).toHaveCSS('opacity', '0');
    await expect(page.locator('.help-overlay')).toHaveCSS('pointer-events', 'none');
});
