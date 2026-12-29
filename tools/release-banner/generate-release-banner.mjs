#!/usr/bin/env node
// Renders Flowstrap Mobile light & dark channel update banners (SVG + 2x PNG)
// matching the desktop Flowstrap release banner kit.
import { existsSync } from 'node:fs';
import { readFile, mkdir, writeFile } from 'node:fs/promises';
import { dirname, extname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { parseArgs } from 'node:util';
import { chromium } from 'playwright-core';
import { BANNER_RATIOS, CHANNEL_PRESETS, bannerPalette, detectChannelFromVersion, renderBannerSvg } from './release-banner.mjs';

const { Hct } = await import(new URL('hct/hct.js', import.meta.resolve('@material/material-color-utilities')));
const rootDir = resolve(dirname(fileURLToPath(import.meta.url)), '../..');

const { values: args } = parseArgs({
  options: {
    ...Object.fromEntries(
      ['from', 'to', 'version', 'mode', 'channel', 'scheme', 'seed', 'ratio', 'out', 'pack', 'fonts-dir'].map(key => [key, { type: 'string' }])
    ),
    wordmark: { type: 'boolean' },
    changelog: { type: 'boolean' },
  },
});

const readRepoFile = rel => readFile(resolve(rootDir, rel), 'utf8');
const mode = args.mode ?? 'update';
const ratio = args.ratio ?? 'release';
const to = (args.version ?? args.to ?? (await readRepoFile('version.txt')).trim()).replace(/^v/i, '');
const channel = args.channel ?? detectChannelFromVersion(to);
let from = (args.from ?? '').replace(/^v/i, '');

if (args.changelog && args.from == null) {
  const changelog = await readRepoFile('CHANGELOG.md').catch(() => '');
  const match = changelog.match(
    /^## \[([^\]]+)\]\(https:\/\/github\.com\/[\w.-]+\/[\w.-]+\/compare\/v([\w.+-]+?)\.\.\.v([\w.+-]+)\)/m
  );
  if (match && match[1] === to && match[3] === to) {
    from = match[2];
  }
}

if (!['update', 'current'].includes(mode) || !Object.hasOwn(CHANNEL_PRESETS, channel) || !Object.hasOwn(BANNER_RATIOS, ratio)) {
  throw new Error('横幅类型、频道或比例无效');
}
if (!to || ![to, from].every(v => /^[a-z0-9.+-]{0,100}$/i.test(v)) || (args.seed && !/^#[a-f0-9]{6}$/i.test(args.seed))) {
  throw new Error('版本号或种子色无效');
}
if ((args.scheme && !['light', 'dark'].includes(args.scheme)) || (args.pack && args.out)) {
  throw new Error('请选择 light 或 dark，且不要同时使用 --pack 和 --out');
}

const { width, height } = BANNER_RATIOS[ratio];
const art = scheme =>
  renderBannerSvg({
    channel,
    ratio,
    wordmark: args.wordmark,
    palette: bannerPalette(Hct, channel, { scheme, color: args.seed }),
    ...(mode === 'current' ? { version: to } : { fromVersion: from, toVersion: to }),
  });

function resolveLocalFontDir() {
  const candidates = [
    args['fonts-dir'],
    process.env.FLOWSTRAP_BANNER_FONTS_DIR,
    resolve(rootDir, 'docs/fonts'),
    resolve(rootDir, '../public/fonts'),
  ].filter(Boolean);
  for (const dir of candidates) {
    if (existsSync(resolve(dir, 'inter.ttf')) && existsSync(resolve(dir, 'notosanssc.ttf'))) {
      return dir;
    }
  }
  return null;
}

async function launchBrowser() {
  const attempts = process.platform === 'win32'
    ? [{ channel: 'msedge' }, { channel: 'chrome' }, {}]
    : [{ channel: 'chrome' }, { executablePath: '/usr/bin/google-chrome' }, { executablePath: '/usr/bin/chromium-browser' }, { executablePath: '/usr/bin/chromium' }, {}];

  let lastError;
  for (const opts of attempts) {
    if (opts.executablePath && !existsSync(opts.executablePath)) continue;
    try {
      return await chromium.launch(opts);
    } catch (err) {
      lastError = err;
    }
  }
  throw lastError ?? new Error('未找到可用的 Chromium/Chrome/Edge 浏览器');
}

async function openPrinter() {
  const browser = await launchBrowser();
  try {
    const page = await browser.newPage({ viewport: { width, height }, deviceScaleFactor: 2 });
    const fontDir = resolveLocalFontDir();
    const sources = fontDir
      ? { '/inter.ttf': resolve(fontDir, 'inter.ttf'), '/sc.ttf': resolve(fontDir, 'notosanssc.ttf') }
      : {};
    const fontCss = fontDir
      ? `@font-face { font-family: Inter; font-weight: 100 900; src: url(/inter.ttf) }
         @font-face { font-family: 'Noto Sans SC'; font-weight: 100 900; src: url(/sc.ttf) }`
      : '';

    await page.route('**/*', async route => {
      const url = new URL(route.request().url());
      if (url.origin !== 'https://banner.invalid') return route.abort();
      if (Object.hasOwn(sources, url.pathname)) {
        return route.fulfill({ contentType: 'font/ttf', body: await readFile(sources[url.pathname]) });
      }
      if (url.pathname !== '/') return route.abort();
      await route.fulfill({
        contentType: 'text/html; charset=utf-8',
        body: `<!doctype html><html lang="zh-CN"><style>
          ${fontCss}
          body { margin: 0; } svg { display: block; }
        </style><body></body></html>`,
      });
    });
    await page.goto('https://banner.invalid/');
    return { browser, page, hasCustomFonts: Boolean(fontDir) };
  } catch (error) {
    await browser.close();
    throw error;
  }
}

let printer;
async function output(filename, svg) {
  const dest = resolve(filename);
  await mkdir(dirname(dest), { recursive: true });
  if (extname(dest) === '.svg') {
    await writeFile(dest, svg + '\n');
  } else if (extname(dest) === '.png') {
    printer ??= await openPrinter();
    await printer.page.evaluate(async ({ markup, hasCustomFonts }) => {
      document.body.innerHTML = markup;
      if (hasCustomFonts) {
        const fonts = await Promise.all([
          document.fonts.load('800 60px Inter'),
          document.fonts.load('800 60px "Noto Sans SC"'),
        ]);
        await document.fonts.ready;
        if (fonts.some(list => !list.length)) throw new Error('横幅字体加载失败');
      } else {
        await document.fonts.ready;
      }
    }, { markup: svg, hasCustomFonts: printer.hasCustomFonts });
    await printer.page.screenshot({ path: dest, scale: 'device' });
  } else {
    throw new Error('输出文件必须为 .svg 或 .png');
  }
  console.log(`Generated ${dest}`);
}

try {
  if (args.pack) {
    for (const scheme of ['light', 'dark']) {
      const base = resolve(args.pack, `flowstrap-${mode}-${scheme}`);
      const svg = art(scheme);
      await output(base + '.svg', svg);
      await output(base + '.png', svg);
    }
  } else if (args.out) {
    await output(args.out, art(args.scheme ?? 'dark'));
  } else {
    process.stdout.write(art(args.scheme ?? 'dark') + '\n');
  }
} finally {
  await printer?.browser.close();
}
