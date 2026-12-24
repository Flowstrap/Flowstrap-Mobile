#!/usr/bin/env python3
"""
Flowstrap Mobile (Android) README SVG Card Generator.

- Pulls live repository stats (stars, forks) and latest release/tag from the
  GitHub REST API, falling back to app/build.gradle.kts when --offline is used
  or when no release has been published yet.
- Zero third-party Python dependencies (standard library only).
- Follows Flowstrap Material 3 Expressive (M3E) + Monet (#00AEC9) guidelines:
  pure solid tonal layers, zero gradients, zero glow, zero 1px decorative card
  borders, authentic Flowstrap emblem paths and dark/light color polarity.
"""

import argparse
import json
import os
import re
import sys
import urllib.request

TOOLS_DIR = os.path.dirname(os.path.abspath(__file__))
ROOT_DIR = os.path.dirname(TOOLS_DIR)
ASSETS_DIR = os.path.join(ROOT_DIR, "docs", "assets", "readme")
GRADLE_FILE = os.path.join(ROOT_DIR, "app", "build.gradle.kts")

FONT_SANS = "'Inter', 'Noto Sans SC', 'PingFang SC', 'Microsoft YaHei', 'Segoe UI', sans-serif"
FONT_MONO = "'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, Consolas, monospace"

# Authentic Flowstrap brand geometry from docs/brand/flowstrap-{dark,light}.svg
FLOW_BAND = (
    "M -140 -8 L -140 -106 A 34 34 0 0 1 -106 -140 L 106 -140 "
    "A 34 34 0 0 1 140 -106 L 140 -38 Q 140 -26 128 -26 "
    "C 92 -26 86 12 56 12 Q 45 12 45 0 L 45 -35 A 10 10 0 0 0 35 -45 "
    "L -35 -45 A 10 10 0 0 0 -45 -35 Q -45 -34 -56 -34 "
    "C -86 -34 -92 4 -128 4 Q -140 4 -140 -8 Z"
)
FLOW_CREST = (
    "M -148 -68 C -104 -68 -86 -108 -34 -108 "
    "C 26 -108 62 -76 148 -78 L 148 -148 L -148 -148 Z"
)

THEMES = {
    "dark": {
        "surface": "#161E21",
        "surface_high": "#202A2E",
        "surface_highest": "#2B373C",
        "phone_bezel": "#0B1012",
        "phone_screen": "#131A1D",
        "on_bg": "#E1E5E7",
        "on_var": "#B8C4C8",
        "muted": "#839196",
        "primary": "#5CD5EE",
        "on_primary": "#003640",
        "primary_c": "#004D5C",
        "primary_c_deep": "#003945",
        "on_primary_c": "#B8EEFF",
        "on_primary_sub": "#8DD4E8",
        "secondary": "#B2CBD2",
        "secondary_c": "#263E45",
        "secondary_badge": "#1B3036",
        "on_secondary_c": "#D2EAF1",
        "on_secondary_sub": "#9EBBC4",
        "tertiary": "#C2C4ED",
        "tertiary_c": "#383C5E",
        "tertiary_pill": "#292D4A",
        "on_tertiary_c": "#E3E4FF",
        "on_tertiary_sub": "#BFC1E6",
        "logo_outer": "#003640",
        "logo_inner": "#004957",
        "logo_up": "#5CD5EE",
        "logo_up_crest": "#32C1DF",
        "logo_lo": "#B5EBFF",
        "logo_lo_crest": "#8CE2FA",
        "swatches": ["#5CD5EE", "#8DD4B4", "#C2C4ED", "#E5A487"],
        "live_dot": "#6EE0A8",
    },
    "light": {
        "surface": "#EDF4F6",
        "surface_high": "#DFECEF",
        "surface_highest": "#CEE1E6",
        "phone_bezel": "#182327",
        "phone_screen": "#F8FCFD",
        "on_bg": "#141D1F",
        "on_var": "#3E4B4F",
        "muted": "#5E6E73",
        "primary": "#00687B",
        "on_primary": "#FFFFFF",
        "primary_c": "#BCEEFF",
        "primary_c_deep": "#9CE2FA",
        "on_primary_c": "#001F26",
        "on_primary_sub": "#0E4A59",
        "secondary": "#466067",
        "secondary_c": "#CFE5EC",
        "secondary_badge": "#BBD7E0",
        "on_secondary_c": "#0A2229",
        "on_secondary_sub": "#345058",
        "tertiary": "#52567E",
        "tertiary_c": "#DFE1FF",
        "tertiary_pill": "#CDD0F9",
        "on_tertiary_c": "#15193C",
        "on_tertiary_sub": "#3D426B",
        "logo_outer": "#B5EBFF",
        "logo_inner": "#D9F5FF",
        "logo_up": "#00687B",
        "logo_up_crest": "#0089A3",
        "logo_lo": "#009CB8",
        "logo_lo_crest": "#2FC0DE",
        "swatches": ["#007B91", "#2B7A5B", "#52567E", "#B35D40"],
        "live_dot": "#1C8A56",
    },
}

ICONS = {
    "phone": '<rect x="6" y="2" width="12" height="20" rx="2.5"/><path d="M11 18h2"/>',
    "code": '<polyline points="16 18 22 12 16 6"/><polyline points="8 6 2 12 8 18"/>',
    "palette": '<circle cx="13.5" cy="6.5" r=".8" fill="currentColor" stroke="none"/><circle cx="17.5" cy="10.5" r=".8" fill="currentColor" stroke="none"/><circle cx="8.5" cy="7.5" r=".8" fill="currentColor" stroke="none"/><circle cx="6.5" cy="12.5" r=".8" fill="currentColor" stroke="none"/><path d="M12 2C6.5 2 2 6.5 2 12s4.5 10 10 10c.93 0 1.65-.75 1.65-1.69 0-.44-.18-.84-.44-1.12-.29-.29-.44-.65-.44-1.13a1.64 1.64 0 0 1 1.67-1.67h2c3.05 0 5.56-2.5 5.56-5.55C21.97 6.01 17.46 2 12 2z"/>',
    "overlay": '<rect x="3" y="4" width="18" height="16" rx="4"/><path d="M8 9h8M9 15h.01M15 15h.01M12 15h.01"/>',
    "globe": '<circle cx="12" cy="12" r="9"/><path d="M3.6 9h16.8M3.6 15h16.8M12 3a13.5 13.5 0 0 0 0 18M12 3a13.5 13.5 0 0 1 0 18"/>',
    "gauge": '<path d="M12 14l4-4"/><path d="M3.34 19a10 10 0 1 1 17.32 0"/>',
    "puzzle": '<path d="M19.44 7.85c-.05.32.06.65.29.88l1.57 1.57c.47.47.7 1.09.7 1.7s-.23 1.23-.7 1.7l-1.61 1.61a.98.98 0 0 1-.84.28c-.47-.07-.8-.48-.97-.93a2.5 2.5 0 1 0-3.21 3.21c.45.17.85.5.93.97a.98.98 0 0 1-.28.84l-1.61 1.61c-.47.47-1.09.71-1.7.71s-1.23-.24-1.7-.71l-1.57-1.57a1.03 1.03 0 0 0-.88-.29c-.49.07-.84.5-1.02.97a2.5 2.5 0 1 1-3.24-3.24c.46-.18.89-.53.97-1.02a1.03 1.03 0 0 0-.29-.88L2.7 13.7A2.4 2.4 0 0 1 2 12c0-.62.24-1.23.7-1.7l1.53-1.53c.24-.24.58-.35.92-.3.52.08.88.53 1.07 1.01a2.5 2.5 0 1 0 3.26-3.26c-.48-.2-.93-.56-1.01-1.07-.05-.34.06-.68.3-.92L10.3 2.7A2.4 2.4 0 0 1 12 2c.62 0 1.23.24 1.7.7l1.57 1.57c.23.23.56.34.88.29.49-.07.84-.5 1.02-.97a2.5 2.5 0 1 1 3.24 3.24c-.46.18-.89.53-.97 1.02Z"/>',
    "shield": '<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="m9 12 2 2 4-4"/>',
    "tag": '<path d="M12 2H2v10l9.29 9.29a1 1 0 0 0 1.42 0l7.58-7.58a1 1 0 0 0 0-1.42L12 2Z"/><circle cx="7.5" cy="7.5" r="1.4" fill="currentColor" stroke="none"/>',
    "star": '<polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/>',
    "fork": '<circle cx="12" cy="18" r="3"/><circle cx="6" cy="6" r="3"/><circle cx="18" cy="6" r="3"/><path d="M18 9v2a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V9M12 12v3"/>',
    "pkg": '<path d="m7.5 4.27 9 5.15"/><path d="M21 8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16Z"/><path d="m3.3 7 8.7 5 8.7-5M12 22V12"/>',
    "user_plus": '<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20a6.5 6.5 0 0 1 13 0"/><path d="M19 8v6M16 11h6"/>',
}


def esc(v):
    return str(v).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace('"', "&quot;")


def format_count(n):
    n = int(n)
    if n >= 1000:
        return f"{n / 1000:.1f}k"
    return str(n)


def http_json(url, token):
    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": "Flowstrap-Mobile-Readme-Generator/1.0",
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28",
        },
    )
    if token:
        req.add_header("Authorization", f"Bearer {token}")
    with urllib.request.urlopen(req, timeout=20) as resp:
        return json.loads(resp.read().decode("utf-8"))


def read_local_version():
    if os.path.exists(GRADLE_FILE):
        text = open(GRADLE_FILE, "r", encoding="utf-8").read()
        match = re.search(r'flowstrapVersionName"\)\.orElse\("([^"]+)"\)', text)
        if match:
            raw = match.group(1).strip()
            return raw if raw.startswith("v") else f"v{raw}"
    return "v0.1.0-alpha.1"


def fetch_repo_data(repo, token, offline):
    version = read_local_version()
    stars = 0
    forks = 0

    if not offline:
        try:
            info = http_json(f"https://api.github.com/repos/{repo}", token)
            stars = int(info.get("stargazers_count") or 0)
            forks = int(info.get("forks_count") or 0)
        except Exception as exc:
            print(f"[warn] Failed to fetch repo info for {repo}: {exc}", file=sys.stderr)

        try:
            releases = http_json(f"https://api.github.com/repos/{repo}/releases?per_page=5", token)
            for rel in releases:
                if not rel.get("draft") and rel.get("tag_name"):
                    version = str(rel["tag_name"]).strip()
                    break
        except Exception as exc:
            print(f"[warn] Failed to fetch releases for {repo}: {exc}", file=sys.stderr)

    low = version.lower()
    if "daily" in low:
        channel = "Daily"
    elif "alpha" in low or "beta" in low or "rc" in low:
        channel = "Alpha"
    else:
        channel = "Stable"

    return {
        "version": version,
        "stars": format_count(stars),
        "forks": format_count(forks),
        "channel": channel,
    }


def asym_rect_path(x, y, w, h, tl, tr, br, bl):
    return (
        f"M {x + tl} {y} "
        f"L {x + w - tr} {y} "
        f"A {tr} {tr} 0 0 1 {x + w} {y + tr} "
        f"L {x + w} {y + h - br} "
        f"A {br} {br} 0 0 1 {x + w - br} {y + h} "
        f"L {x + bl} {y + h} "
        f"A {bl} {bl} 0 0 1 {x} {y + h - bl} "
        f"L {x} {y + tl} "
        f"A {tl} {tl} 0 0 1 {x + tl} {y} Z"
    )


def asym_rect(x, y, w, h, tl, tr, br, bl, fill, extra=""):
    return f'<path d="{asym_rect_path(x, y, w, h, tl, tr, br, bl)}" fill="{fill}" {extra}/>'


def icon_svg(name, x, y, size, color, stroke_width=2.0):
    scale = size / 24.0
    return (
        f'<g transform="translate({x} {y}) scale({scale:.4f})" '
        f'fill="none" stroke="{color}" stroke-width="{stroke_width}" '
        f'stroke-linecap="round" stroke-linejoin="round" color="{color}">'
        f'{ICONS[name]}</g>'
    )


def flowstrap_emblem(cx, cy, size, t, uid):
    scale = size / 512.0
    return f'''<g transform="translate({cx - size/2:.2f} {cy - size/2:.2f}) scale({scale:.5f})">
      <g transform="translate(256 256) rotate(14)" fill="{t['logo_outer']}">
        <rect x="-198" y="-198" width="396" height="396" rx="108"/>
        <rect x="-198" y="-198" width="396" height="396" rx="108" transform="rotate(45)"/>
      </g>
      <g transform="translate(256 256) rotate(14)" fill="{t['logo_inner']}">
        <rect x="-166" y="-166" width="332" height="332" rx="90"/>
        <rect x="-166" y="-166" width="332" height="332" rx="90" transform="rotate(45)"/>
      </g>
      <g transform="translate(256 256) rotate(14) scale(0.96)">
        <g clip-path="url(#upper-clip-{uid})">
          <rect x="-150" y="-150" width="300" height="300" fill="{t['logo_up']}"/>
          <use href="#flow-crest-{uid}" fill="{t['logo_up_crest']}"/>
        </g>
        <g clip-path="url(#lower-clip-{uid})">
          <rect x="-150" y="-150" width="300" height="300" fill="{t['logo_lo']}"/>
          <use href="#flow-crest-{uid}" transform="rotate(180)" fill="{t['logo_lo_crest']}"/>
        </g>
      </g>
    </g>'''


def render_hero(t, theme_name, data):
    version = esc(data["version"])
    ver_w = max(92, min(176, int(round(len(data["version"]) * 7.8 + 26))))
    android_x = 390 + ver_w + 8
    lic_x = android_x + 106 + 8
    uid = f"mh-{theme_name}"

    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="840" height="316" viewBox="0 0 840 316" fill="none">
  <defs>
    <path id="flow-band-{uid}" d="{FLOW_BAND}"/>
    <path id="flow-crest-{uid}" d="{FLOW_CREST}"/>
    <clipPath id="upper-clip-{uid}"><use href="#flow-band-{uid}"/></clipPath>
    <clipPath id="lower-clip-{uid}"><use href="#flow-band-{uid}" transform="rotate(180)"/></clipPath>
    <clipPath id="right-hero-clip-{uid}">
      <path d="{asym_rect_path(294, 0, 546, 316, 16, 30, 30, 16)}"/>
    </clipPath>
  </defs>

  <!-- Left Android Phone Stage -->
  {asym_rect(0, 0, 280, 316, 30, 16, 16, 30, t['tertiary_c'])}

  <!-- Phone Outer Body & Screen -->
  <rect x="44" y="18" width="192" height="280" rx="30" fill="{t['phone_bezel']}"/>
  <rect x="52" y="26" width="176" height="264" rx="23" fill="{t['phone_screen']}"/>

  <!-- Dynamic Island / HyperOS Super Island Pill -->
  <rect x="78" y="34" width="124" height="20" rx="10" fill="{t['phone_bezel']}"/>
  <circle cx="91" cy="44" r="3" fill="{t['live_dot']}"/>
  <text x="100" y="47.5" fill="#E1E5E7" font-family="{FONT_MONO}" font-size="9" font-weight="700">120 FPS</text>
  <text x="158" y="47.5" fill="#8DD4E8" font-family="{FONT_MONO}" font-size="9" font-weight="600">38ms</text>

  <!-- Compose App Top Header -->
  {flowstrap_emblem(76, 74, 24, t, uid)}
  <text x="95" y="78" fill="{t['on_bg']}" font-family="{FONT_SANS}" font-size="11.5" font-weight="700">Flowstrap</text>
  <rect x="174" y="65" width="42" height="18" rx="9" fill="{t['primary_c']}"/>
  <text x="195" y="77.5" text-anchor="middle" fill="{t['on_primary_c']}" font-family="{FONT_MONO}" font-size="9" font-weight="700">Root</text>

  <!-- Dual-Server Segmented Pill -->
  {asym_rect(64, 96, 75, 26, 13, 4, 4, 13, t['primary'])}
  <text x="101.5" y="113" text-anchor="middle" fill="{t['on_primary']}" font-family="{FONT_SANS}" font-size="10" font-weight="700">国际版</text>
  {asym_rect(141, 96, 75, 26, 4, 13, 13, 4, t['surface_high'])}
  <text x="178.5" y="113" text-anchor="middle" fill="{t['on_var']}" font-family="{FONT_SANS}" font-size="10" font-weight="600">VNG 越南服</text>

  <!-- Compose M3E Quick Status Card -->
  <rect x="64" y="130" width="152" height="44" rx="14" fill="{t['surface']}"/>
  <rect x="74" y="140" width="24" height="24" rx="8" fill="{t['primary_c']}"/>
  {icon_svg("gauge", 79, 145, 14, t['on_primary_c'], 2.1)}
  <text x="106" y="150" fill="{t['on_bg']}" font-family="{FONT_SANS}" font-size="10" font-weight="700">60Hz 限帧已解锁</text>
  <text x="106" y="163" fill="{t['muted']}" font-family="{FONT_MONO}" font-size="9">FastFlags · 120Hz</text>

  <!-- Two Compact Tiles -->
  <rect x="64" y="182" width="73" height="42" rx="13" fill="{t['secondary_c']}"/>
  <text x="74" y="200" fill="{t['on_secondary_c']}" font-family="{FONT_SANS}" font-size="10" font-weight="700">Mods</text>
  <text x="74" y="214" fill="{t['on_secondary_sub']}" font-family="{FONT_MONO}" font-size="8.5">ZIP / 7Z</text>

  <rect x="143" y="182" width="73" height="42" rx="13" fill="{t['tertiary_c']}"/>
  <text x="153" y="200" fill="{t['on_tertiary_c']}" font-family="{FONT_SANS}" font-size="10" font-weight="700">好友监测</text>
  <text x="153" y="214" fill="{t['on_tertiary_sub']}" font-family="{FONT_SANS}" font-size="8.5">运行中</text>

  <!-- M3E Floating Bottom Pill Bar + Squircle FAB -->
  <rect x="64" y="236" width="108" height="36" rx="18" fill="{t['surface_high']}"/>
  <rect x="72" y="242" width="32" height="24" rx="12" fill="{t['primary_c']}"/>
  <circle cx="88" cy="254" r="4" fill="{t['on_primary_c']}"/>
  <circle cx="122" cy="254" r="3.5" fill="{t['muted']}"/>
  <circle cx="150" cy="254" r="3.5" fill="{t['muted']}"/>

  <rect x="180" y="236" width="36" height="36" rx="13" fill="{t['primary']}"/>
  <polygon points="195,248 195,260 205,254" fill="{t['on_primary']}"/>

  <!-- Gesture Navigation Pill -->
  <rect x="116" y="280" width="48" height="4" rx="2" fill="{t['muted']}" opacity="0.5"/>

  <!-- Right Editorial Panel -->
  {asym_rect(294, 0, 546, 316, 16, 30, 30, 16, t['surface'])}
  <g clip-path="url(#right-hero-clip-{uid})">
    <rect x="744" y="214" width="136" height="136" rx="44" transform="rotate(14 812 282)" fill="{t['surface_high']}"/>
    <rect x="772" y="242" width="80" height="80" rx="26" transform="rotate(14 812 282)" fill="{t['surface_highest']}" opacity="0.55"/>
  </g>

  <!-- Top Emblem + Metadata Pills -->
  {flowstrap_emblem(350, 56, 58, t, uid)}
  <rect x="390" y="42" width="{ver_w}" height="28" rx="14" fill="{t['primary_c']}"/>
  <text x="{390 + ver_w / 2:.1f}" y="60.5" text-anchor="middle" fill="{t['on_primary_c']}" font-family="{FONT_MONO}" font-size="12" font-weight="600">{version}</text>

  <rect x="{android_x}" y="42" width="106" height="28" rx="14" fill="{t['secondary_c']}"/>
  <text x="{android_x + 53}" y="60.5" text-anchor="middle" fill="{t['on_secondary_c']}" font-family="{FONT_MONO}" font-size="12" font-weight="600">Android 7+</text>

  <rect x="{lic_x}" y="42" width="84" height="28" rx="14" fill="{t['surface_high']}"/>
  <text x="{lic_x + 42}" y="60.5" text-anchor="middle" fill="{t['on_var']}" font-family="{FONT_MONO}" font-size="12" font-weight="600">GPL-3.0</text>

  <!-- Display Title -->
  <text x="322" y="144" fill="{t['on_bg']}" font-family="{FONT_SANS}" font-size="40" font-weight="800" letter-spacing="-0.8">Flowstrap Mobile</text>
  <text x="322" y="180" fill="{t['on_var']}" font-family="{FONT_SANS}" font-size="17" font-weight="500">Android 端 Roblox 启动器与游戏伴侣</text>

  <!-- M3E Connected Button Group -->
  {asym_rect(322, 212, 168, 40, 20, 6, 6, 20, t['primary_c'])}
  {icon_svg("phone", 336, 224, 16, t['on_primary_c'], 2.1)}
  <text x="358" y="237" fill="{t['on_primary_c']}" font-family="{FONT_SANS}" font-size="13" font-weight="600">Jetpack Compose</text>

  {asym_rect(493, 212, 114, 40, 6, 6, 6, 6, t['tertiary_c'])}
  {icon_svg("code", 506, 224, 16, t['on_tertiary_c'], 2.1)}
  <text x="528" y="237" fill="{t['on_tertiary_c']}" font-family="{FONT_SANS}" font-size="13" font-weight="600">Kotlin 2.x</text>

  {asym_rect(610, 212, 140, 40, 6, 20, 20, 6, t['secondary_c'])}
  {icon_svg("palette", 624, 224, 16, t['on_secondary_c'], 2.1)}
  <text x="646" y="237" fill="{t['on_secondary_c']}" font-family="{FONT_SANS}" font-size="13" font-weight="600">壁纸动态取色</text>

  <!-- Compact Capability Pills -->
  <rect x="322" y="268" width="128" height="24" rx="12" fill="{t['surface_high']}"/>
  <text x="386" y="284" text-anchor="middle" fill="{t['on_var']}" font-family="{FONT_SANS}" font-size="11.5" font-weight="600">国际版 / VNG 双服</text>

  <rect x="458" y="268" width="94" height="24" rx="12" fill="{t['surface_high']}"/>
  <text x="505" y="284" text-anchor="middle" fill="{t['on_var']}" font-family="{FONT_SANS}" font-size="11.5" font-weight="600">60Hz 解锁</text>

  <rect x="560" y="268" width="118" height="24" rx="12" fill="{t['surface_high']}"/>
  <text x="619" y="284" text-anchor="middle" fill="{t['on_var']}" font-family="{FONT_SANS}" font-size="11.5" font-weight="600">HyperOS 超级岛</text>
</svg>'''


def render_features(t):
    sw = t["swatches"]
    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="840" height="442" viewBox="0 0 840 442" fill="none">
  <!-- Row 1 Left (Wide): Game Overlay & Dynamic Island -->
  {asym_rect(0, 0, 496, 138, 28, 16, 16, 16, t['primary_c'])}
  <rect x="22" y="22" width="38" height="38" rx="13" fill="{t['primary_c_deep']}"/>
  {icon_svg("overlay", 31, 31, 20, t['on_primary_c'], 2.0)}
  <text x="72" y="47" fill="{t['on_primary_c']}" font-family="{FONT_SANS}" font-size="19" font-weight="700">游戏悬浮叠加层</text>

  <rect x="326" y="27" width="148" height="28" rx="14" fill="{t['primary_c_deep']}"/>
  <circle cx="341" cy="41" r="3.8" fill="{t['live_dot']}"/>
  <text x="353" y="45" fill="{t['on_primary_c']}" font-family="{FONT_MONO}" font-size="11" font-weight="700">120 FPS · 38ms</text>

  <text x="24" y="88" fill="{t['on_primary_sub']}" font-family="{FONT_SANS}" font-size="13.5">实时显示真实帧率、游戏延迟、机身温度与时钟状态胶囊</text>
  <text x="24" y="111" fill="{t['on_primary_sub']}" font-family="{FONT_SANS}" font-size="13.5">支持灵动岛提示、防误触穿透（HyperOS 超级岛与通知栏解锁）</text>

  <!-- Row 1 Right (Compact): Dual-Server Launch -->
  {asym_rect(510, 0, 330, 138, 16, 28, 16, 16, t['surface'])}
  <rect x="532" y="22" width="38" height="38" rx="13" fill="{t['primary_c']}"/>
  {icon_svg("globe", 541, 31, 20, t['on_primary_c'], 2.0)}
  <text x="582" y="47" fill="{t['on_bg']}" font-family="{FONT_SANS}" font-size="19" font-weight="700">双服启动与直连</text>
  <text x="534" y="88" fill="{t['on_var']}" font-family="{FONT_SANS}" font-size="13.5">Roblox 国际版与 VNG 越南服切换</text>
  <text x="534" y="111" fill="{t['on_var']}" font-family="{FONT_SANS}" font-size="13.5">Place ID / 链接直连与最近游玩收藏</text>

  <!-- Row 2 Left (Compact): Engine & FastFlags -->
  {asym_rect(0, 152, 330, 138, 16, 16, 16, 16, t['surface'])}
  <rect x="22" y="174" width="38" height="38" rx="13" fill="{t['surface_highest']}"/>
  {icon_svg("gauge", 31, 183, 20, t['primary'], 2.0)}
  <text x="72" y="199" fill="{t['on_bg']}" font-family="{FONT_SANS}" font-size="19" font-weight="700">引擎与 FastFlags</text>
  <text x="24" y="240" fill="{t['on_var']}" font-family="{FONT_SANS}" font-size="13.5">性能预设、帧率调节与 60Hz 解锁</text>
  <text x="24" y="263" fill="{t['on_var']}" font-family="{FONT_SANS}" font-size="13.5">多套方案、Allowlist 标注与导入导出</text>

  <!-- Row 2 Right (Wide): In-Memory Friend Monitor (Root) -->
  {asym_rect(344, 152, 496, 138, 16, 16, 16, 16, t['tertiary_c'])}
  <rect x="366" y="174" width="38" height="38" rx="13" fill="{t['tertiary_pill']}"/>
  {icon_svg("user_plus", 375, 183, 20, t['on_tertiary_c'], 2.0)}
  <text x="416" y="199" fill="{t['on_tertiary_c']}" font-family="{FONT_SANS}" font-size="19" font-weight="700">好友通知监测</text>

  <rect x="542" y="180" width="52" height="24" rx="12" fill="{t['tertiary_pill']}"/>
  <text x="568" y="196" text-anchor="middle" fill="{t['on_tertiary_c']}" font-family="{FONT_MONO}" font-size="11" font-weight="700">Root</text>

  <rect x="688" y="179" width="130" height="28" rx="14" fill="{t['tertiary_pill']}"/>
  <circle cx="703" cy="193" r="3.8" fill="{t['live_dot']}"/>
  <text x="715" y="197" fill="{t['on_tertiary_c']}" font-family="{FONT_SANS}" font-size="11.5" font-weight="600">通知栏直接同意</text>

  <text x="368" y="240" fill="{t['on_tertiary_sub']}" font-family="{FONT_SANS}" font-size="13.5">仅在内存中读取当前登录会话监测好友请求，不保存凭据</text>
  <text x="368" y="263" fill="{t['on_tertiary_sub']}" font-family="{FONT_SANS}" font-size="13.5">支持自动同意或在通知栏、超级岛与叠加层内一键处理</text>

  <!-- Row 3 Left (Wide): Mods & Fonts (Root) -->
  {asym_rect(0, 304, 496, 138, 16, 16, 16, 28, t['surface'])}
  <rect x="22" y="326" width="38" height="38" rx="13" fill="{t['primary_c']}"/>
  {icon_svg("puzzle", 31, 335, 20, t['on_primary_c'], 2.0)}
  <text x="72" y="351" fill="{t['on_bg']}" font-family="{FONT_SANS}" font-size="19" font-weight="700">Mods 与自定义字体</text>

  <rect x="250" y="332" width="52" height="24" rx="12" fill="{t['surface_high']}"/>
  <text x="276" y="348" text-anchor="middle" fill="{t['primary']}" font-family="{FONT_MONO}" font-size="11" font-weight="700">Root</text>

  <rect x="354" y="332" width="56" height="24" rx="12" fill="{t['surface_high']}"/>
  <text x="382" y="348" text-anchor="middle" fill="{t['on_var']}" font-family="{FONT_MONO}" font-size="11" font-weight="600">.zip</text>
  <rect x="418" y="332" width="56" height="24" rx="12" fill="{t['surface_high']}"/>
  <text x="446" y="348" text-anchor="middle" fill="{t['on_var']}" font-family="{FONT_MONO}" font-size="11" font-weight="600">.7z</text>

  <text x="24" y="392" fill="{t['on_var']}" font-family="{FONT_SANS}" font-size="13.5">浏览并下载社区资源包，支持本地压缩包导入与一键还原</text>
  <text x="24" y="415" fill="{t['on_var']}" font-family="{FONT_SANS}" font-size="13.5">支持自定义游戏字体、音效与光标资源覆盖</text>

  <!-- Row 3 Right (Compact): Monet Appearance & Backup -->
  {asym_rect(510, 304, 330, 138, 16, 16, 28, 16, t['secondary_c'])}
  <rect x="532" y="326" width="38" height="38" rx="13" fill="{t['secondary_badge']}"/>
  {icon_svg("palette", 541, 335, 20, t['on_secondary_c'], 2.0)}
  <text x="582" y="351" fill="{t['on_secondary_c']}" font-family="{FONT_SANS}" font-size="19" font-weight="700">莫奈取色与备份</text>
  <text x="534" y="388" fill="{t['on_secondary_sub']}" font-family="{FONT_SANS}" font-size="13.5">壁纸取色、时段配色与 JSON 备份</text>

  <rect x="534" y="404" width="65" height="18" rx="9" fill="{sw[0]}"/>
  <rect x="607" y="404" width="65" height="18" rx="9" fill="{sw[1]}"/>
  <rect x="680" y="404" width="65" height="18" rx="9" fill="{sw[2]}"/>
  <rect x="753" y="404" width="65" height="18" rx="9" fill="{sw[3]}"/>
</svg>'''


def render_permissions(t):
    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="840" height="174" viewBox="0 0 840 174" fill="none">
  <rect x="0" y="0" width="840" height="174" rx="26" fill="{t['surface']}"/>

  <rect x="22" y="18" width="32" height="32" rx="11" fill="{t['primary_c']}"/>
  {icon_svg("shield", 29, 25, 18, t['on_primary_c'], 2.0)}
  <text x="64" y="40" fill="{t['on_bg']}" font-family="{FONT_SANS}" font-size="16" font-weight="700">权限模式与能力范围</text>

  <!-- Tier 1: Basic -->
  {asym_rect(22, 62, 258, 92, 18, 12, 12, 18, t['surface_high'])}
  <rect x="36" y="75" width="76" height="22" rx="11" fill="{t['surface_highest']}"/>
  <text x="74" y="90" text-anchor="middle" fill="{t['on_bg']}" font-family="{FONT_SANS}" font-size="11.5" font-weight="700">基础模式</text>
  <text x="36" y="118" fill="{t['on_var']}" font-family="{FONT_SANS}" font-size="12.5">双服检测启动、直连与配置编辑</text>
  <text x="36" y="138" fill="{t['on_var']}" font-family="{FONT_SANS}" font-size="12.5">Mods 下载管理与基础悬浮窗</text>

  <!-- Tier 2: Shizuku / ADB -->
  {asym_rect(291, 62, 258, 92, 12, 12, 12, 12, t['secondary_c'])}
  <rect x="305" y="75" width="112" height="22" rx="11" fill="{t['secondary_badge']}"/>
  <text x="361" y="90" text-anchor="middle" fill="{t['on_secondary_c']}" font-family="{FONT_MONO}" font-size="11" font-weight="700">Shizuku / ADB</text>
  <text x="305" y="118" fill="{t['on_secondary_c']}" font-family="{FONT_SANS}" font-size="12.5">同步 ClientAppSettings.json</text>
  <text x="305" y="138" fill="{t['on_secondary_sub']}" font-family="{FONT_SANS}" font-size="12.5">解除 Android 系统 60Hz 限帧</text>

  <!-- Tier 3: Root -->
  {asym_rect(560, 62, 258, 92, 12, 18, 18, 12, t['primary_c'])}
  <rect x="574" y="75" width="54" height="22" rx="11" fill="{t['primary']}"/>
  <text x="601" y="90" text-anchor="middle" fill="{t['on_primary']}" font-family="{FONT_MONO}" font-size="11" font-weight="700">Root</text>
  <text x="636" y="90" fill="{t['on_primary_sub']}" font-family="{FONT_MONO}" font-size="10.5" font-weight="600">Magisk / KSU / APatch</text>
  <text x="574" y="118" fill="{t['on_primary_c']}" font-family="{FONT_SANS}" font-size="12.5">真实 FPS / 延迟与 Mods 字体应用</text>
  <text x="574" y="138" fill="{t['on_primary_sub']}" font-family="{FONT_SANS}" font-size="12.5">含全部基础、Shizuku 与好友监测</text>
</svg>'''


def render_release(t, data):
    version = esc(data["version"])
    stars = esc(data["stars"])
    forks = esc(data["forks"])
    active_channel = data.get("channel", "Alpha")

    channels = ["Daily", "Alpha", "Stable"]
    seg_w = 64
    seg_gap = 3
    start_x = 618
    ch_parts = []
    for i, ch in enumerate(channels):
        sx = start_x + i * (seg_w + seg_gap)
        tl = 16 if i == 0 else 5
        bl = 16 if i == 0 else 5
        tr = 16 if i == 2 else 5
        br = 16 if i == 2 else 5
        is_active = ch == active_channel
        bg = t["primary"] if is_active else t["primary_c_deep"]
        fg = t["on_primary"] if is_active else t["on_primary_c"]
        ch_parts.append(asym_rect(sx, 48, seg_w, 34, tl, tr, br, bl, bg))
        ch_parts.append(
            f'<text x="{sx + seg_w / 2:.1f}" y="69.5" text-anchor="middle" fill="{fg}" '
            f'font-family="{FONT_SANS}" font-size="12.5" font-weight="700">{ch}</text>'
        )

    ver_font = 17.5 if len(data["version"]) <= 14 else 14.5

    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="840" height="104" viewBox="0 0 840 104" fill="none">
  <!-- Left Live Repo Metrics Block -->
  {asym_rect(0, 0, 364, 104, 26, 16, 16, 26, t['surface'])}

  <rect x="16" y="15" width="106" height="74" rx="16" fill="{t['surface_high']}"/>
  {icon_svg("star", 30, 27, 15, t['primary'], 2.0)}
  <text x="52" y="39" fill="{t['muted']}" font-family="{FONT_SANS}" font-size="12" font-weight="600">Star</text>
  <text x="30" y="73" fill="{t['on_bg']}" font-family="{FONT_MONO}" font-size="23" font-weight="700">{stars}</text>

  <rect x="129" y="15" width="106" height="74" rx="16" fill="{t['surface_high']}"/>
  {icon_svg("fork", 143, 27, 15, t['tertiary'], 2.0)}
  <text x="165" y="39" fill="{t['muted']}" font-family="{FONT_SANS}" font-size="12" font-weight="600">Fork</text>
  <text x="143" y="73" fill="{t['on_bg']}" font-family="{FONT_MONO}" font-size="23" font-weight="700">{forks}</text>

  <rect x="242" y="15" width="106" height="74" rx="16" fill="{t['secondary_c']}"/>
  {icon_svg("pkg", 256, 27, 15, t['on_secondary_c'], 2.0)}
  <text x="278" y="39" fill="{t['on_secondary_sub']}" font-family="{FONT_SANS}" font-size="12" font-weight="600">构建格式</text>
  <text x="256" y="72" fill="{t['on_secondary_c']}" font-family="{FONT_MONO}" font-size="20" font-weight="700">APK</text>

  <!-- Right Release & Update Channels Block -->
  {asym_rect(378, 0, 462, 104, 16, 26, 26, 16, t['primary_c'])}
  <rect x="400" y="34" width="36" height="36" rx="12" fill="{t['primary_c_deep']}"/>
  {icon_svg("tag", 409, 43, 18, t['on_primary_c'], 2.0)}
  <text x="448" y="45" fill="{t['on_primary_sub']}" font-family="{FONT_SANS}" font-size="12" font-weight="600">最新版本</text>
  <text x="448" y="70" fill="{t['on_primary_c']}" font-family="{FONT_MONO}" font-size="{ver_font}" font-weight="700">{version}</text>

  <text x="620" y="37" fill="{t['on_primary_sub']}" font-family="{FONT_SANS}" font-size="12" font-weight="600">更新频道</text>
  {"".join(ch_parts)}
</svg>'''


def main():
    parser = argparse.ArgumentParser(description="Generate Flowstrap Mobile README SVG cards")
    parser.add_argument(
        "--repo",
        default=os.environ.get("GITHUB_REPOSITORY", "Flowstrap/Flowstrap-Mobile"),
        help="Target GitHub repository in owner/name format",
    )
    parser.add_argument(
        "--offline",
        action="store_true",
        help="Skip GitHub API requests and use local app/build.gradle.kts metadata",
    )
    args = parser.parse_args()

    token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN") or ""
    data = fetch_repo_data(args.repo, token, args.offline)

    os.makedirs(ASSETS_DIR, exist_ok=True)
    for mode, theme in THEMES.items():
        outputs = {
            f"hero-{mode}.svg": render_hero(theme, mode, data),
            f"features-{mode}.svg": render_features(theme),
            f"permissions-{mode}.svg": render_permissions(theme),
            f"release-{mode}.svg": render_release(theme, data),
        }
        for filename, content in outputs.items():
            with open(os.path.join(ASSETS_DIR, filename), "w", encoding="utf-8", newline="\n") as f:
                f.write(content + "\n")

    print(
        f"Generated Mobile README SVG cards in {ASSETS_DIR} "
        f"(repo={args.repo}, version={data['version']}, channel={data['channel']}, "
        f"stars={data['stars']}, forks={data['forks']})"
    )


if __name__ == "__main__":
    main()
