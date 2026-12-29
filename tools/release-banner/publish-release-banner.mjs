import { execFileSync } from 'node:child_process';
import { pathToFileURL } from 'node:url';
import { basename, resolve } from 'node:path';

const start = '<!-- flowstrap:update-banner -->';
const end = '<!-- /flowstrap:update-banner -->';

function validateTarget(repo, tag) {
  if (!/^[\w.-]+\/[\w.-]+$/.test(repo) || !/^v\d+\.\d+\.\d+(?:-[\w.-]+)?$/.test(tag)) {
    throw new Error('Invalid release owner, repository or tag');
  }
}

export function isPrereleaseVersion(version) {
  return /(?:^|[.-])(?:alpha|beta|rc|daily|nightly)(?:[.-]|$)/i.test(String(version ?? ''));
}

export function withUpdateBanner(notes, repo, tag) {
  validateTarget(repo, tag);
  const base = `https://github.com/${repo}/releases/download/${tag}/flowstrap-update`;
  const banner = `${start}
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="${base}-dark.png">
  <img alt="Flowstrap Mobile ${tag}" src="${base}-light.png" width="1280">
</picture>
${end}`;
  const safeNotes = notes ?? '';
  const index = safeNotes.indexOf(start);
  const stop = safeNotes.indexOf(end);
  if (index < 0 && stop < 0) {
    return safeNotes.trim() ? `${banner}\n\n${safeNotes}` : banner;
  }
  if (index < 0 || stop < index || index !== safeNotes.lastIndexOf(start) || stop !== safeNotes.lastIndexOf(end)) {
    throw new Error('Invalid release banner markers');
  }
  return safeNotes.slice(0, index) + banner + safeNotes.slice(stop + end.length);
}

function collectReleaseFiles(version, distDir = 'release-dist', artDir = 'release-art') {
  return [
    resolve(distDir, `flowstrap-universal-v${version}.apk`),
    resolve(distDir, 'SHA256SUMS.txt'),
    ...['light.png', 'dark.png', 'light.svg', 'dark.svg'].map(suffix => resolve(artDir, `flowstrap-update-${suffix}`)),
  ];
}

// Publishes a Release Please draft after uploading and verifying APK, SHA256SUMS and banners.
export function publishRelease({ TAG: tag, VERSION: version, GITHUB_REPOSITORY: repo, RELEASE_ID: id }, gh) {
  validateTarget(repo, tag);
  if (tag !== `v${version}` || !/^[1-9]\d*$/.test(String(id ?? ''))) {
    throw new Error('Unexpected release target');
  }
  const readDraft = () => {
    const release = JSON.parse(gh(['view', tag, '--json', 'databaseId,tagName,isDraft,body,assets']));
    if (String(release.databaseId) !== String(id) || release.tagName !== tag || !release.isDraft) {
      throw new Error(`Expected Release Please draft ${id} for ${tag}`);
    }
    return release;
  };
  const files = collectReleaseFiles(version);
  readDraft();
  gh(['upload', tag, ...files, '--clobber']);
  const { body, assets } = readDraft();
  for (const file of files) {
    const name = basename(file);
    if (!assets.some(a => a.name === name && a.state === 'uploaded' && a.size > 0)) {
      throw new Error(`Missing or incomplete release asset: ${name}`);
    }
  }
  const notes = withUpdateBanner(body ?? '', repo, tag);
  const prerelease = isPrereleaseVersion(version);
  gh(
    ['edit', tag, '--title', `Flowstrap Mobile ${tag}`, '--notes-file', '-', '--draft=false', `--prerelease=${prerelease}`],
    notes
  );
}

// Creates a new GitHub Release (manual tag push / workflow_dispatch) and prepends the channel banner.
export function createReleaseWithBanner({ TAG: tag, VERSION: version, GITHUB_REPOSITORY: repo }, gh) {
  validateTarget(repo, tag);
  if (tag !== `v${version}`) throw new Error('Unexpected release target');
  const files = collectReleaseFiles(version);
  const prerelease = isPrereleaseVersion(version);
  const createArgs = [
    'create',
    tag,
    ...files,
    '--title',
    `Flowstrap Mobile ${tag}`,
    '--generate-notes',
    ...(prerelease ? ['--prerelease'] : []),
  ];
  gh(createArgs);
  const release = JSON.parse(gh(['view', tag, '--json', 'tagName,body,assets']));
  for (const file of files) {
    const name = basename(file);
    if (!release.assets.some(a => a.name === name && a.state === 'uploaded' && a.size > 0)) {
      throw new Error(`Missing or incomplete release asset: ${name}`);
    }
  }
  const notes = withUpdateBanner(release.body ?? '', repo, tag);
  gh(['edit', tag, '--title', `Flowstrap Mobile ${tag}`, '--notes-file', '-'], notes);
}

// Attaches light/dark channel banners to an already-published release without touching existing APK assets.
export function attachBannerToRelease({ TAG: tag, GITHUB_REPOSITORY: repo }, gh) {
  validateTarget(repo, tag);
  const bannerFiles = ['light.png', 'dark.png', 'light.svg', 'dark.svg'].map(suffix =>
    resolve('release-art', `flowstrap-update-${suffix}`)
  );
  const before = JSON.parse(gh(['view', tag, '--json', 'tagName,isDraft,body,assets']));
  if (before.tagName !== tag) throw new Error(`Release tag mismatch for ${tag}`);
  gh(['upload', tag, ...bannerFiles, '--clobber']);
  const after = JSON.parse(gh(['view', tag, '--json', 'tagName,body,assets']));
  for (const file of bannerFiles) {
    const name = basename(file);
    if (!after.assets.some(a => a.name === name && a.state === 'uploaded' && a.size > 0)) {
      throw new Error(`Missing or incomplete release asset: ${name}`);
    }
  }
  const notes = withUpdateBanner(after.body ?? '', repo, tag);
  gh(['edit', tag, '--title', `Flowstrap Mobile ${tag}`, '--notes-file', '-'], notes);
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const modeIdx = process.argv.indexOf('--mode');
  const mode = modeIdx >= 0 ? process.argv[modeIdx + 1] : 'draft';
  const runner = (args, input) =>
    execFileSync('gh', ['release', ...args, '--repo', process.env.GITHUB_REPOSITORY], {
      encoding: 'utf8',
      input,
    });
  if (mode === 'create') {
    createReleaseWithBanner(process.env, runner);
  } else if (mode === 'attach') {
    attachBannerToRelease(process.env, runner);
  } else {
    publishRelease(process.env, runner);
  }
}
