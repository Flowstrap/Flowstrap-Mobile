import test from 'node:test';
import assert from 'node:assert/strict';
import { bannerPalette, detectChannelFromVersion, renderBannerSvg } from './release-banner.mjs';
import { attachBannerToRelease, isPrereleaseVersion, publishRelease, withUpdateBanner } from './publish-release-banner.mjs';

const { Hct } = await import(new URL('hct/hct.js', import.meta.resolve('@material/material-color-utilities')));

test('detectChannelFromVersion and isPrereleaseVersion match Android channel semantics', () => {
  assert.equal(detectChannelFromVersion('0.1.4'), 'stable');
  assert.equal(detectChannelFromVersion('0.1.4-alpha.1'), 'alpha');
  assert.equal(detectChannelFromVersion('0.1.4-alpha+daily.79.1.2026-12-29'), 'daily');

  assert.equal(isPrereleaseVersion('0.1.4'), false);
  assert.equal(isPrereleaseVersion('1.0.0'), false);
  assert.equal(isPrereleaseVersion('0.1.4-alpha.1'), true);
  assert.equal(isPrereleaseVersion('0.1.4-rc.2'), true);
});

test('renderBannerSvg produces valid light and dark SVGs for all channels', () => {
  for (const channel of ['stable', 'alpha', 'daily']) {
    for (const scheme of ['light', 'dark']) {
      const svg = renderBannerSvg({
        channel,
        fromVersion: '0.1.3',
        toVersion: '0.1.4',
        palette: bannerPalette(Hct, channel, { scheme }),
      });
      assert.match(svg, /^<svg xmlns="http:\/\/www\.w3\.org\/2000\/svg"/);
      assert.match(svg, new RegExp(`data-channel="${channel}"`));
      assert.match(svg, /0\.1\.3/);
      assert.match(svg, /0\.1\.4/);
      assert.ok(!svg.includes('·'));
    }
  }
});

test('withUpdateBanner prepends and updates idempotently without losing user notes', () => {
  const first = withUpdateBanner('## 0.1.4\n\n- OriginOS 144Hz', 'Flowstrap/Flowstrap-Mobile', 'v0.1.4');
  assert.match(first, /<!-- flowstrap:update-banner -->/);
  assert.match(first, /flowstrap-update-dark\.png/);
  assert.match(first, /flowstrap-update-light\.png/);
  assert.match(first, /alt="Flowstrap Mobile v0\.1\.4"/);
  assert.match(first, /## 0\.1\.4\n\n- OriginOS 144Hz/);

  const second = withUpdateBanner(first, 'Flowstrap/Flowstrap-Mobile', 'v0.1.4');
  assert.equal(second, first);

  assert.throws(
    () => withUpdateBanner('<!-- flowstrap:update-banner --> broken', 'Flowstrap/Flowstrap-Mobile', 'v0.1.4'),
    /Invalid release banner markers/
  );
});

test('publishRelease verifies draft, uploads APK + banners, and publishes stable 0.x release', () => {
  const calls = [];
  const uploadedNames = [
    'flowstrap-universal-v0.1.4.apk',
    'SHA256SUMS.txt',
    'flowstrap-update-light.png',
    'flowstrap-update-dark.png',
    'flowstrap-update-light.svg',
    'flowstrap-update-dark.svg',
  ];
  let uploaded = false;
  const mockGh = (args, input) => {
    calls.push({ args, input });
    if (args[0] === 'view') {
      return JSON.stringify({
        databaseId: 42,
        tagName: 'v0.1.4',
        isDraft: true,
        body: '## 0.1.4\n\n- Fix',
        assets: uploaded ? uploadedNames.map(name => ({ name, state: 'uploaded', size: 1024 })) : [],
      });
    }
    if (args[0] === 'upload') {
      uploaded = true;
      return '';
    }
    return '';
  };

  publishRelease(
    {
      TAG: 'v0.1.4',
      VERSION: '0.1.4',
      GITHUB_REPOSITORY: 'Flowstrap/Flowstrap-Mobile',
      RELEASE_ID: '42',
    },
    mockGh
  );

  const editCall = calls.find(c => c.args[0] === 'edit');
  assert.ok(editCall);
  assert.ok(editCall.args.includes('--title'));
  assert.ok(editCall.args.includes('Flowstrap Mobile v0.1.4'));
  assert.ok(editCall.args.includes('--prerelease=false'));
  assert.ok(editCall.args.includes('--draft=false'));
  assert.match(editCall.input, /flowstrap-update-dark\.png/);
  assert.match(editCall.input, /## 0\.1\.4/);
});

test('attachBannerToRelease uploads only banner assets and updates notes on published release', () => {
  const calls = [];
  let uploaded = false;
  const bannerNames = [
    'flowstrap-update-light.png',
    'flowstrap-update-dark.png',
    'flowstrap-update-light.svg',
    'flowstrap-update-dark.svg',
  ];
  const mockGh = (args, input) => {
    calls.push({ args, input });
    if (args[0] === 'view') {
      return JSON.stringify({
        tagName: 'v0.1.4',
        isDraft: false,
        body: '## 0.1.4\n\n- OriginOS 144Hz',
        assets: [
          { name: 'flowstrap-universal-v0.1.4.apk', state: 'uploaded', size: 12345 },
          ...(uploaded ? bannerNames.map(name => ({ name, state: 'uploaded', size: 2048 })) : []),
        ],
      });
    }
    if (args[0] === 'upload') {
      uploaded = true;
      return '';
    }
    return '';
  };

  attachBannerToRelease({ TAG: 'v0.1.4', GITHUB_REPOSITORY: 'Flowstrap/Flowstrap-Mobile' }, mockGh);
  const uploadCall = calls.find(c => c.args[0] === 'upload');
  assert.ok(uploadCall);
  assert.ok(!uploadCall.args.some(a => a.endsWith('.apk')));
  const editCall = calls.find(c => c.args[0] === 'edit');
  assert.ok(editCall);
  assert.match(editCall.input, /flowstrap-update-dark\.png/);
  assert.match(editCall.input, /OriginOS 144Hz/);
});
