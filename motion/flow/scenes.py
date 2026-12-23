"""Product demonstrations, colour choreography, type specimens and end card."""

from functools import lru_cache
from math import cos, pi, sin

import drawing as g
from drawing import (
    bell,
    block,
    box,
    ease,
    geo,
    inn,
    letters,
    mix,
    ms,
    out,
    rmask,
    sat,
    shape,
    sp,
    ss,
    text,
    tone,
    tr,
)
from mobile_ui import (
    APRICOT,
    CORAL,
    CYAN,
    INK,
    LIME,
    NIGHT,
    PERIOD,
    PINK,
    SCHEMES,
    SKY,
    VIO,
    WHITE,
    colors,
    group,
    mark,
    phone,
    pill,
    pulse,
    slider,
)


DEMO = (
    # Beat, colour slot, silhouette. The overview and engine use the same colour.
    (16.10, 3, "12-sided-cookie"),
    (17.47, 1, "puffy-diamond"),
    (18.95, 0, "4-leaf-clover"),
)
PERIOD_BEAT = 20.73
HOURS = (0, 0.286, 0.544, 0.800, 1.043, 1.286)


def hero(vert, move=1):
    x, y = (0, 286 * move) if vert else (466 * move, 0)
    return x, y, mix(626 if vert else 435, 568 if vert else 464, move)


def demo(t, vert):
    # Each navigation pulse leads the beat. Only the first one moves the phone.
    page = 1 + sum(t >= start - 0.10 for start, _, _ in DEMO[1:])
    start, hour, motif = DEMO[page - 1]
    stop = DEMO[page][0] if page < len(DEMO) else PERIOD_BEAT
    _, prev_hour, prev_motif = DEMO[max(0, page - 2)]
    a = t - start
    switch = ss(a, -0.10, 0.15)
    pal = colors(hour)
    prev = colors(prev_hour)
    x, y, size = hero(vert, ease(t, 15.965, 16.415, 1.66))
    clear = ss(t, 15.765, 16.10)
    if clear:
        with g.fade(clear):
            g.bg(tone(prev[8], pal[8], switch))
            shape(
                prev_motif,
                x,
                y,
                (1120 if vert else 1030) * (0.79 + 0.21 * clear),
                tone(prev[7], pal[7], switch),
                0,
                motif,
                switch,
            )
    if page == 1:
        v = sat(sp(a, 0.53, 1, 0.85))
        touch = (113, 363, 88, a, 0.54)
    elif page == 2:
        v = sat(sp(a, 0.54, 0, 0.82))
        touch = (296, 489, 69, a, 0.54)
    else:
        v = 0.5 * (ss(a, 0.46, 0.58) + ss(a, 0.99, 1.11))
        touch = (157, 642, 55, a, 0.52) if a < 0.9 else (304, 642, 55, a, 1.05)
    if t < 16.22:
        touch = (123, 792, 62, t, 15.955)
    elif t < start + 0.19:
        touch = (41.2 + 82.4 * page, 790, 61, t, start - 0.13)
    elif t > stop - 0.18:
        touch = (41.2 + 82.4 * (page + 1), 790, 61, t, stop - 0.13)
    phone(
        x,
        y,
        size,
        hour,
        page,
        dark=False,
        v=v,
        touch=touch,
        previous=(prev_hour, page - 1, False),
        progress=switch,
    )
    leave = ss(t, stop - 0.235, stop - 0.10)
    appear = ss(a, 0, 0.127)
    if not appear or leave == 1:
        return
    tx, ty = (0, -579) if vert else (-366, 0)
    ink, fg = pal[0], pal[3]
    d = sp(a, 0, 1, 0.92)
    with tr(tx, ty - 42 * leave, 0.87 if vert else 1), g.fade(appear * (1 - leave)):
        y0 = -194 if vert else -228
        if page == 1:
            if a < 0.112:
                return
            with tr(0, y0, sp(a, 0.11, 1, 1.33)):
                pill(0, 0, 418, 100, "目标帧率上限", "speed", pal[3], pal[10], 47)
            with tr(0, -17, sp(a, 0.12, 1, 1.48)):
                val = round(6 + 6 * v) * 10
                text(f"{val} FPS", 0, 0, 226, ink, 817, k=-0.056)
            q = sp(a, 0.155, 1, 1.4)
            with tr(0, 190 if vert else 215, q):
                group(
                    0,
                    0,
                    828,
                    118,
                    ["默认均衡", "省电流畅", "高帧竞技"],
                    [0, 1 - v, v],
                    fg,
                    WHITE,
                    pal[10],
                    ink,
                )
                pulse(260, 0, 105, a, 0.53, fg)
        elif page == 2:
            letters(
                "FastFlags",
                0,
                -162 if vert else -194,
                182,
                ink,
                a,
                790,
                -0.054,
                lag=0.014,
                stretch=1.28,
            )
            for i, (word, on) in enumerate([("优先 Vulkan", 1.0), ("关闭抗锯齿", v)]):
                q = sp(a, 0.045 + 0.05 * i, 1, 1.1)
                w = 404 + 23 * on
                with tr(-220 + 438 * i, 25 + 84 * (1 - q), q):
                    r = mix(20, 72, on)
                    block(
                        0,
                        0,
                        w,
                        142,
                        tone(pal[10], fg, on),
                        [72, r, r, 72] if not i else [r, 72, 72, r],
                    )
                    ms("check", -144, 0, 46 * on, pal[10])
                    text(word, 33 * on, 0, 52, tone(ink, pal[10], on), 675)
            pulse(216, 25, 128, a, 0.54, ink)
            text(
                "写入游戏需连接助手",
                0,
                198 if vert else 223,
                46,
                fg,
                630,
                a=ss(a, 0.06, 0.22),
            )
        else:
            k = round(v * 2)
            names = ["Inter", "思源黑体", "JetBrains Mono"]
            fonts = ["inter", "notosanssc", "jetbrainsmono"]
            with tr(0, y0, sp(a, 0, 1, 1.37)):
                pill(0, 0, 332, 99, "游戏字体", "format_size", fg, WHITE, 47)
            with tr(0, -8 + (1 - d) * 127):
                text(
                    ["Flowstrap", "思源黑体", "Flowstrap"][k],
                    0,
                    0,
                    [190, 177, 155][k],
                    ink,
                    755,
                    k=-0.048,
                    kind=fonts[k],
                )
            q = sp(a, 0.06, 1, 1.16)
            with tr(0, 177 if vert else 206, q):
                pill(
                    -165, 0, 464, 92, names[k], "check", fg, WHITE, 40, [46, 13, 13, 46]
                )
                pill(
                    239,
                    0,
                    334,
                    92,
                    "应用需 Root",
                    None,
                    pal[10],
                    ink,
                    40,
                    [13, 46, 46, 13],
                )


def swatch_xy(j, vert):
    scale = 0.90 if vert else 1
    return (
        (0 if vert else -366) + scale * (j - 2.5) * 139,
        -577 + scale * 210 if vert else 216,
    )


def period_layer(a, vert, idx, progress, reading=None, show_row=True):
    """Draw one *complete* theme; a polarity change clips ink and surface together."""
    reading = idx if reading is None else reading
    dark = idx in (0, 5)
    pal = colors(idx)
    prev_idx = max(0, idx - 1)
    prev = colors(prev_idx)
    x, y, size = hero(vert)
    switching_page = idx == 0
    before = (prev_idx, 3 if switching_page else 4, False)
    last_shape = DEMO[-1][2] if switching_page else PERIOD[prev_idx]["shape"]
    prev_bg, prev_accent = prev[8], prev[7]
    if idx in (1, 5):
        # The actual dark/light reveal is composited by periods(), not a grey dissolve.
        progress = 1
    bg = tone(prev_bg, pal[1 if dark else 8], progress)
    accent = tone(prev_accent, pal[2 if dark else 7], progress)
    ink = tone(prev[0], pal[9 if dark else 0], progress)
    fg = tone(prev[3], pal[7 if dark else 3], progress)
    g.bg(bg)
    shape(
        last_shape,
        x,
        y,
        1120 if vert else 1030,
        accent,
        0,
        PERIOD[idx]["shape"],
        progress,
    )
    if switching_page and progress < 1:
        # The first night-mode switch originates at the Appearance nav tap.
        # Never interpolate a dark screen and light text through middle grey.
        touch = (370.8, 790, 61, a, -0.13)
        phone(x, y, size, 0, 3, dark=False, touch=touch)
        if progress > 0:
            scale = size / 434
            with g.shaped(
                "circle", x + 164.8 * scale, y + 357 * scale, 1790 * scale * progress
            ):
                phone(x, y, size, 0, 4, dark=True, touch=touch)
    else:
        phone(
            x,
            y,
            size,
            idx,
            4,
            dark=dark,
            previous=before,
            progress=progress,
            touch=(370.8, 790, 61, a, -0.13) if switching_page else None,
        )
    if a < 0.02:
        return
    tx, ty = (0, -577) if vert else (-366, 0)
    with tr(tx, ty, 0.90 if vert else 1):
        letters(
            "随时间换色",
            0,
            -156 if vert else -184,
            152,
            ink,
            a - 0.02,
            829,
            -0.048,
            lag=0.015,
            stretch=1.33,
        )
        with tr(0, 39), g.fade(ss(a, 0.063, 0.17)):
            ms("schedule", -222, 0, 69, fg, -20 * (1 - sp(a, HOURS[idx], 1, 1.14)))
            text(
                f"{PERIOD[reading]['start'] + 1:02d}:08",
                -160,
                0,
                96,
                fg,
                748,
                "l",
                -0.051,
            )
            text(PERIOD[reading]["name"], 194, 0, 74, ink, 760)
    if not show_row:
        return
    for j in range(6):
        x, y = swatch_xy(j, vert)
        v = sp(a, 0.02 * j, 1, 1.37)
        on = sp(a, HOURS[j], 0, 1.24) - (sp(a, HOURS[j + 1], 1, 1.8) if j < 5 else 0)
        scale = 0.9 if vert else 1
        shape(
            "circle",
            x,
            y,
            (92 + 41 * on) * v * scale,
            colors(j)[6 if dark else 4],
            -35 * (1 - on),
            PERIOD[j]["shape"],
            sat(on),
        )
        if on > 0.02:
            ms("check", x, y, 52 * on * scale, colors(j)[0 if dark else 10])


def periods(t, vert):
    a = t - PERIOD_BEAT
    idx = sum(a >= start for start in HOURS[1:])
    p = ss(a, -0.10, 0.115) if not idx else ss(a - HOURS[idx], 0, 0.185)
    if idx in (1, 5) and p < 1:
        # The wipe starts at the *projected* swatch. The farthest corner is
        # different in each orientation. The last frame must cover all four.
        x, y = swatch_xy(idx, vert)
        half_w, half_h = (540, 960) if vert else (960, 540)
        radius = ((half_w + abs(x)) ** 2 + (half_h + abs(y)) ** 2) ** 0.5 + 3
        period_layer(a, vert, idx - 1, 1, reading=idx)
        if p > 0:
            with g.shaped("circle", x, y, 2 * radius * p):
                period_layer(a, vert, idx, 1)
    else:
        period_layer(a, vert, idx, p)


# Called from the following two scenes: the same seeds become palette swatches.
SEEDS = [
    "gem",
    "arch",
    "flower",
    "circle",
    "sunny",
    "puffy-diamond",
    "4-leaf-clover",
    "soft-boom",
    "bun",
    "diamond",
    "pill",
    "12-sided-cookie",
    "fan",
    "square",
    "pentagon",
    "burst",
    "heart",
    "very-sunny",
]
TINTS = [
    VIO,
    PINK,
    LIME,
    CYAN,
    APRICOT,
    SKY,
    "F4F583",
    "7C63E3",
    CORAL,
    "1A8D80",
    "F479A5",
    "EDDBFF",
    "205ACA",
    "F9763E",
    "937FEA",
    "FFBDCC",
    "155264",
    "9BEBE4",
]


def bloom(t, vert):
    a = t - 22.40
    bg = tone("B2E0FF", "E3DDFF", ss(a, 0.63, 1.29))
    g.bg(bg)
    # Lift the six controls directly from the last dark palette before the
    # extra shapes fan out. The phone recedes behind the moving row.
    release = ss(a, -0.165, 0.025)
    if release < 1:
        with g.fade(1 - release):
            period_layer(t - PERIOD_BEAT, vert, 5, 1, show_row=False)
    # A single device resolves behind the converging shapes. Never zoom
    # through oversized pages of text to get back to the handset.
    size = 657 if vert else 461
    z = 0.67 + 0.33 * sp(a, 0.81, 2, 0.96)
    offset = 64 * (1 - ss(a, 0.80, 1.41))
    if a > 0.81:
        with tr(0, offset, z), g.fade(ss(a, 0.81, 1.1)):
            phone(0, 0, size, 3, 0, press=bell(a, 1.72, 0.066))
    # Coordinates compose a balanced scatter at rest, then run inwards on a spiral.
    layout = [
        (-614, -128, 149),
        (-367, -245, 165),
        (-86, -257, 221),
        (224, -202, 198),
        (572, -47, 251),
        (371, 207, 185),
        (-201, 184, 287),
        (-198, 163, 179),
        (2, -68, 310),
        (150, 153, 138),
        (-491, 165, 197),
        (403, -213, 112),
        (-326, -36, 147),
        (-676, 124, 108),
        (53, 290, 118),
        (680, 212, 126),
        (234, 47, 135),
        (-82, -38, 84),
    ]
    # Pause the old motif fractionally after the centre of the reveal, not on its last frame.
    for k, (x, y, d) in enumerate(layout):
        if vert:
            x, y = y * 1.08, -x * 1.02
        p = 1 if k < 6 else sp(a, 0.012 * ((k * 5) % 13), 2, 1.12)
        if p <= 0:
            continue
        collapse = ease(a, 0.72 + 0.018 * (k % 8), 1.33 + 0.018 * (k % 8), 1.83)
        drift = (1 - collapse) * (1 + 0.045 * sin(a * 5 + k))
        angle = ((-1) ** k) * ((1 - p) * 125 + 21 * a + collapse * 88)
        ty = (offset + size / 434 * z * (-219)) * collapse
        x1 = x * (0.18 + 0.82 * p) * drift + 35 * sin(5 * a + k) * drift
        y1 = y * (0.18 + 0.82 * p) * drift + ty + 44 * cos(4 * a + k) * drift
        if k < 6:
            sx, sy = swatch_xy(k, vert)
            fly = ease(a, -0.165 + k * 0.011, 0.27 + k * 0.011, 1.78)
            start_d = (133 if k == 5 else 92) * (0.9 if vert else 1)
            x1, y1 = mix(sx, x1, fly), mix(sy, y1, fly)
            arc = sin(pi * fly) * (105 if k % 2 else -105)
            if vert:
                x1 += arc
            else:
                y1 += arc
            shape(
                PERIOD[k]["shape"] if k == 5 else "circle",
                x1,
                y1,
                mix(start_d, d, fly) * (1 - collapse),
                tone(colors(k)[6], TINTS[k], fly),
                angle * fly,
                SEEDS[k],
                fly,
            )
            if k == 5:
                ms("check", x1, y1, 52 * (0.9 if vert else 1) * (1 - fly), colors(k)[0])
        else:
            shape(
                "circle",
                x1,
                y1,
                d * p * (1 - collapse),
                TINTS[k],
                angle,
                SEEDS[k],
                sat(p),
            )
    if a > 1.34:
        # A beat on Launch hands the colour of the Overview tile to the next shot.
        pulse(0, -size * 161 / 434, 138, a, 1.72, CYAN)
        for j in range(6):
            x, y, d, rotation = seed_pose(t, vert, j)
            shape(PERIOD[j]["shape"], x, y, d, colors(j)[5], rotation)


def seed_pose(t, vert, j):
    # These six poses continue uninterrupted across the phone / palette edit.
    a = t - 22.40
    p = sp(a, 1.37 + 0.043 * j, 1, 1.24)
    ang = j * pi / 3 + 0.15
    x = (1 if j % 2 else -1) * (
        (426 if vert else 516) + (20 if vert else 62) * sin(ang)
    )
    y = (j // 2 - 1) * (573 if vert else 318) + 46 * cos(ang)
    return x * (1.4 - 0.4 * p), y, (128 if vert else 185) * p, a * 50 + j * 52


def second_half(t, portrait):
    if t < PERIOD_BEAT - 0.10:
        demo(t, portrait)
    elif t < 22.235:
        periods(t, portrait)
    elif t < 24.20:
        bloom(t, portrait)
    elif t < 28.18:
        palette_wall(t, portrait)
    elif t < 29.57:
        phone_wall(t, portrait)
    elif t < 31.965:
        type_wall(t, portrait)
    elif t < 35.2:
        finale(t, portrait)
    else:
        lockup(t, portrait)


def palette_wall(t, vert):
    a = t - 24.46
    # The outer palette wall is the natural continuation of the six swatches.
    g.bg(tone("E3DDFF", "FFF9F5", ss(a, -0.175, 0.265)))
    if a < 0.16:
        tuck = ease(a, -0.18, 0.2, 1.74)
        size = 657 if vert else 461
        with tr(z=1 - 0.72 * tuck), g.fade(1 - ss(a, -0.06, 0.16)):
            phone(0, 0, size, 3, 0, press=bell(t - 22.40, 1.72, 0.066))
            pulse(0, -size * 161 / 434, 138, t - 22.40, 1.72, CYAN)
    approach = ease(a, 1.46, 2.12, 2.36)
    retreat = ease(a, 2.63, 3.65, 1.68)
    w, h = tile_size(vert)
    z = geo(1, 3.38 if vert else 2.86, approach) * geo(
        1, 0.65 / (3.38 if vert else 2.86), retreat
    )
    step = w + 25
    gap = h + 25
    center = mix(
        step / 2 if vert else 0, (w * 0.177 if vert else 0), approach - retreat
    )
    with tr(0, 0, z):
        for j in range(-5, 6):
            y = j * gap
            if abs(y) > (960 if vert else 540) / z + gap:
                continue
            for i in range(-4, 5):
                x = i * step - center
                if abs(x) > (540 if vert else 960) / z + step:
                    continue
                idx, seed = tile_seed(i, j, vert)
                shared = i in ((0, 1) if vert else (-1, 1)) and abs(j) <= 1
                if shared:
                    delay = 0.029 * idx
                    join = ss(a, -0.195 + delay, 0.18 + delay)
                    if join < 1:
                        sx, sy, d, angle = seed_pose(t, vert, idx)
                        shape(
                            PERIOD[idx]["shape"],
                            mix(sx, x, join),
                            mix(sy, y, join),
                            mix(d, 152, join),
                            colors(idx)[5],
                            angle,
                            "circle",
                            join,
                        )
                        continue
                    p = 1
                else:
                    delay = 0.03 * abs(j) + 0.044 * abs(i) + 0.054
                    p = sp(a, delay, 1, 0.89)
                if p <= 0:
                    continue
                with tr(x, y, p):
                    color_card(
                        a, w, h, idx, seed, delay, approach, retreat, i == j == 0, vert
                    )


def tile_size(vert):
    return (499, 358) if vert else (607, 323)


def tile_seed(i, j, vert):
    # The two outer columns carry the six periods in reading order.
    col = i if vert else {-1: 0, 0: 2, 1: 1}.get(i, i + 3)
    idx = (2 * (j + 1) + col) % 6
    variation = abs(i // 3) + abs(j // 3) if abs(i) > 1 or abs(j) > 2 else 0
    return idx, PERIOD[idx]["colors"][(SCHEMES[idx][1] + variation) % 5]


def color_card(a, w, h, idx, seed, delay, approach, retreat, center, vert):
    shades = seed[2]
    hour = PERIOD[idx]
    q = ss(a, delay + 0.18, delay + 0.77)
    m = ss(a, delay + 0.36, delay + 0.91)
    rad = mix(h / 2, 47, m)
    # A pinwheel, its source colour and two attached tones share one contour.
    width = mix(152, w, q)
    height = mix(152, h, q)
    with rmask(0, 0, width, height, rad):
        box(0, 0, width, height, shades[7])
        ride = (approach - retreat) * sin((a - 2.06) * 5.15) * 0.063
        edges = [0.35, 0.57 + ride, 0.79 + 0.68 * ride, 1.01]
        for n, k in enumerate([8, 6, 4]):
            v = sp(a, delay + 0.275 + n * 0.115, 1, 0.88)
            xx = width * (edges[n] - 0.5)
            if v > 0:
                g.rect(
                    xx,
                    -height * 0.5,
                    width * (edges[n + 1] - edges[n]) * v + 1,
                    height,
                    shades[k],
                )
        if q > 0:
            g.rect(
                -width / 2,
                -height / 2,
                0.35 * width + 1,
                height,
                shades[1],
                a=q,
            )
        dx = mix(0, -w * 0.325, m)
        dy = mix(0, -19, m)
        shape(
            "circle",
            dx,
            dy,
            mix(150, 134 if vert else 145, m),
            tone(shades[5], shades[7], q),
            (-1) ** idx * (1 - q) * 112,
            hour["shape"],
            m,
        )
        if m > 0:
            ms(
                [
                    "dark_mode",
                    "light_mode",
                    "star",
                    "light_mode",
                    "light_mode",
                    "dark_mode",
                ][idx],
                dx,
                dy,
                62 * m,
                shades[1],
                42 * (1 - m) + 25 * approach,
            )
            text(seed[0], dx, 98, 32 if vert else 36, shades[9], 655, a=m)
        if center and approach > retreat:
            focus = approach - retreat
            with rmask(w * 0.17, 0, w * 0.432, 152, 28):
                if vert:
                    text(
                        seed[0],
                        w * 0.17,
                        -34,
                        43,
                        shades[0],
                        790,
                        a=focus,
                    )
                text(
                    seed[1],
                    w * 0.17,
                    (34 if vert else 0) + 46 * (1 - focus),
                    36 if vert else 39,
                    shades[0],
                    760,
                    a=focus,
                    kind="jetbrainsmono",
                )


@lru_cache(40)
def device_image(hour, page, dark):
    # Cache only the small phones in the moving chorus; all hero UI is drawn at output resolution.
    s = g.sk.Surface(456, 933)
    with g.canvas(s.getCanvas()) as c:
        c.clear(0)
        phone(228, 466.5, 454, hour, page, dark=dark)
    return s.makeImageSnapshot()


def phone_wall(t, vert):
    # Each tile keeps its grid address and centre while its frame grows into
    # a portrait screen. The whole bank turns once, not each cell separately.
    a = t - 28.53
    enter = ss(t, 28.18, 28.885)
    s = ss(a, 0.47, 0.9)
    g.bg(tone("FFF9F5", tone("6DE6F7", NIGHT, s), enter))
    z = geo(0.94 if vert else 1.06, 0.7 if vert else 0.75, out(a, 0, 0.97, 1.68))
    z *= 1 + 0.09 * ss(a, 1, 1.39)
    angle = (-25.5 if vert else 28) + (-1 if vert else 1) * (5 * a - 12 * s)
    angle *= enter * (1 - ss(t, 29.37, 29.94))
    # One diagonal day/night boundary traverses the entire bank. Compute
    # the intersection in each device's coordinates after the camera move.
    edge = mix(-1110, 1110, ss(t, 28.87, 29.545))
    left = 286 * (a - 0.62)
    top = 110 * (a - 0.62)
    w, h = tile_size(vert)
    r = angle * pi / 180
    with tr(r=angle):
        for i in range(-5, 6):
            x = mix(
                (i - (0.5 if vert else 0)) * (w + 25) * 0.65,
                (i * 384 - left) * z,
                enter,
            )
            for j in range(-5, 6):
                old_y = j * (h + 25) * 0.65
                new_y = (j * 774 + ((i + 1) % 3 - 1) * 176 + top + (i % 2) * 83 * a) * z
                y = mix(old_y, new_y, enter)
                if abs(x * cos(r) - y * sin(r)) > (540 if vert else 960) + 550:
                    continue
                if abs(x * sin(r) + y * cos(r)) > (960 if vert else 540) + 550:
                    continue
                p = ss(a - i * 0.059 + j * 0.045, 0.545, 0.797)
                dim = 0.785 * z * (1 - 0.041 * sin(pi * p))
                phase = a - (0.028 * i - 0.019 * j)
                reveal = ss(phase, -0.052, 0.125)
                width = mix(w * 0.65, 454 * dim, enter)
                height = mix(h * 0.65, 929 * dim, enter)
                with tr(x, y):
                    if reveal < 1:
                        idx, seed = tile_seed(i, j, vert)
                        with tr(z=width / w):
                            color_card(
                                5,
                                w,
                                height * w / width,
                                idx,
                                seed,
                                0,
                                1,
                                1,
                                False,
                                vert,
                            )
                    if reveal > 0:
                        with (
                            rmask(0, 0, width, height, 65 * dim),
                            tr(z=dim),
                            g.fade(reveal),
                        ):
                            hour, page = (j * 3 + i + 3) % 6, (j + 2 * i) % 5
                            small_device(
                                hour, page, sat(((edge - x) / dim + 228) / 456)
                            )


def small_device(hour, page, p):
    samples = g.sk.SamplingOptions(g.sk.FilterMode.kLinear)
    if p < 1:
        g.c.drawImage(device_image(hour, page, False), -228, -466.5, samples)
    if p == 1:
        g.c.drawImage(device_image(hour, page, True), -228, -466.5, samples)
    elif p > 0:
        with g.clip(-228, -466.5, 456 * p, 933):
            g.c.drawImage(device_image(hour, page, True), -228, -466.5, samples)


def type_wall(t, vert):
    a = t - 29.77
    if t < 29.955:
        phone_wall(t, vert)
    with g.fade(ss(t, 29.57, 29.955)):
        g.bg(tone("080710", NIGHT, ss(t, 31.885, 32.215)))
    n = 2 if vert else 3
    rows = 5 if vert else 3
    # All specimens are from fonts supported by the Android game-font picker.
    w = (1080 if vert else 1920) / n
    h = (1920 if vert else 1080) / rows
    with tr(z=geo(1.026, 1, out(a, 0, 0.46, 2.05)) + 0.03 * inn(a, 1.88, 2.3, 2)):
        for j in range(rows):
            for i in range(n):
                x = (i - (n - 1) * 0.5) * w
                y = (j - (rows - 1) * 0.5) * h
                phase = a - 0.047 * (j + i)
                k = (i + j) % 3
                on = ss(phase, 0.305, 0.474) - ss(phase, 1.69, 1.9)
                ink = [CYAN, PINK, VIO, LIME, APRICOT, SKY][(i + 2 * j) % 6]
                c = on if (i + j) % 2 else 0
                arrive = ss(a - (j + i) * 0.03, -0.19, 0.10)
                depart = ss(t + 0.018 * abs(i - j), 31.965, 32.195)
                shown = arrive * (1 - depart)
                if not shown:
                    continue
                corners = [28, 28, 72, 28] if i % 2 else [28, 72, 28, 28]
                with (
                    tr(x, y + 42 * (1 - arrive), 0.84 + 0.16 * shown),
                    g.fade(ss(shown, 0, 0.56)),
                ):
                    with rmask(0, 0, w - 14, h - 14, corners):
                        # Wipe both polarities of the same glyphs in registration.
                        # A straight RGB crossfade would lose all contrast halfway.
                        if c < 1:
                            box(0, 0, w, h, "171622")
                            with g.fade(ss(shown, 0.45, 1)):
                                specimen(w, h, j, k, phase, ink)
                        if c > 0:
                            with g.clip(-w / 2, -h / 2, w * c, h):
                                box(0, 0, w, h, ink)
                                specimen(w, h, j, k, phase, "151426")


def specimen(w, h, j, k, phase, fg):
    v = sp(phase, 0.47, 1, 1.03) - sp(phase, 1.46, 1, 1.38)
    weight = round(mix([450, 650, 770][j % 3], [870, 430, 590][j % 3], v) / 10) * 10
    family = ["inter", "notosanssc", "jetbrainsmono"][k]
    name = ["Inter", "思源黑体", "JetBrains Mono"][k]
    text(name, -w * 0.421, -h * 0.339, 30, fg, 615, "l", -0.01)
    text(
        str(weight),
        w * 0.42,
        -h * 0.339,
        28,
        fg,
        610,
        "r",
        0,
        kind="jetbrainsmono",
    )
    # Replacement and outgoing glyphs share a vertical aperture and baseline.
    with g.clip(-w / 2, -h * 0.21, w, h * 0.65):
        words = [
            ["Flow", "Aa", "Flow"],
            ["启动", "字形", "启动"],
            ["0123", "FLOW", "1234"],
        ][k]
        first = ease(phase, 0.6, 0.94, 1.83)
        second = ease(phase, 1.263, 1.64, 1.83)
        for l, word in enumerate(words):
            dy = (l - first - second) * h * 0.68
            if abs(dy) > h * 0.6:
                continue
            with tr(0, dy + 31):
                g.c.skew(-0.16 * sat(v) if not k else 0, 0)
                text(
                    word,
                    0,
                    0,
                    min(
                        (w - 83) / (g.tw(word, 1, weight, -0.045, family)),
                        h * 0.52,
                    ),
                    fg,
                    weight,
                    k=-0.045,
                    kind=family,
                )


def closing_controls(a, vert):
    """The two sides of the last slider close into the link / confirm group."""
    unfold = ss(a, 0.375, 0.60)
    link = ss(a, 0.88, 1.165)
    menu = sp(a, 1.45, 2, 1.53)
    v = sp(a, 0.48, 2, 1.14)
    q = sp(a, 1.07, 1, 1.27)
    h = 344 if vert else 371
    thumb = 1820 * (-0.13 + 0.25 * v) * ss(a, 0.38, 0.54)
    with tr(z=0.565 if vert else 1):
        if vert:
            for j in (-1, 1):
                rail = unfold * (1 - link)
                if rail > 0:
                    with tr(0, j * 935, rail):
                        slider(
                            0,
                            0,
                            1820,
                            223,
                            0.54 - j * 0.093 * v,
                            "3553B6",
                            "4C457C",
                            47,
                            7 * a,
                        )
                if link > 0:
                    with tr(0, j * 1169, link):
                        shape(
                            "sunny" if j < 0 else "flower",
                            0,
                            0,
                            737,
                            VIO if j < 0 else LIME,
                            60 * a,
                        )
                        ms("flag" if j < 0 else "play_arrow", 0, 0, 303, NIGHT)
        with tr(-308 * menu, 0, 1 - 0.13 * menu):
            # Keep the left end, gap and right end registered, even in the
            # four frames where the thumb is disappearing into the seam.
            x0 = mix(thumb - 0.62 * h, -910, unfold)
            x1 = mix(thumb + 0.62 * h, 910, unfold)
            left = mix(x0, -824.5 + 198 * menu, link)
            middle = mix(thumb - 0.62 * h, 448.5 - 198 * menu, link)
            right = mix(x1, 871.5, link)
            inner = mix(thumb + 0.62 * h, 474.5, link)
            height = mix(h, 651, link)
            edge = mix(h * 0.17, 89, link)
            r = mix(h / 2, 285, link)
            block(
                (left + middle) / 2,
                0,
                middle - left,
                height,
                tone("87AAFF", CYAN, link),
                [r, edge, edge, r],
            )
            ms(
                "speed",
                -644,
                0,
                203 * ss(unfold, 0.57, 1) * (1 - link),
                "18317A",
                36 * (1 - v),
            )
            ms("link", -202, 0, 338 * link, INK, (1 - q) * 56)
            if link < 1:
                box(
                    mix(thumb, 461.5, link),
                    0,
                    h * 0.3 * (1 - link) * unfold,
                    h * 2.45 * (1 - link) * unfold,
                    "87AAFF",
                    h * 0.15,
                )
            if menu < 0.99:
                r = mix(h / 2, 217, link)
                with tr(810 * menu, 0):
                    block(
                        (inner + right) / 2,
                        0,
                        right - inner,
                        height,
                        tone("C7D5FF", SKY, link),
                        [edge, r, r, edge],
                    )
                    g.dot(717, 0, 40 * ss(unfold, 0.62, 1) * (1 - link), "87AAFF")
                    ms("check", 673, 0, 205 * q, "002D76")
        if menu > 0:
            for j, (label, ic) in enumerate(
                [
                    ("配置方案", "flag"),
                    ("快速直连", "link"),
                    ("启动 Roblox", "play_arrow"),
                ]
            ):
                p = sp(a, 1.556 + 0.044 * j, 1, 1.53)
                with tr(452 + (1 - p) * 911, (j - 1) * 286):
                    pill(
                        0,
                        0,
                        823,
                        261,
                        label,
                        ic,
                        [SKY, CYAN, VIO][j],
                        INK,
                        94,
                        131 - 59 * (j == 1) * q,
                    )


def finale(t, vert):
    a = t - 32.07
    if t < 32.215:
        type_wall(t, vert)
    else:
        g.bg(NIGHT)
    if 0.375 < a < 2.10:
        exit_ = ss(a, 1.92, 2.10)
        with tr(z=1 - 0.19 * exit_), g.fade(1 - exit_):
            closing_controls(a, vert)
    if a < 0.54:
        for j, (ic, fill, motif) in enumerate(
            zip(
                ("flag", "play_arrow", "extension"),
                (PINK, VIO, CYAN),
                ("circle", "pill", "12-sided-cookie"),
            )
        ):
            k = j - 1
            q = sp(a, -0.105 + abs(k) * 0.042, 2, 1.74)
            tuck = ss(a, 0.31 + 0.05 * (not k), 0.505 if k else 0.54)
            x, y = (0, k * 687) if vert else (k * 721, 0)
            if k == 0:
                x = (0.565 if vert else 1) * -236.6 * ss(a, 0.38, 0.54)
            if not q or tuck == 1:
                continue
            with tr(x, y, q * (1 - tuck), (1 - q) * 34 - 24 + 14 * j):
                shape(
                    motif,
                    0,
                    0,
                    584 + 63 * q,
                    fill,
                    0,
                    "square",
                    (0.78 if j == 1 else 0.15) * sat(q),
                )
                ms(ic, 0, 0, 270, NIGHT)
    if a < 2.0:
        return
    # The wordmark folds down to the brand disc.
    tt = a - 2.1
    v = ease(tt, 0.64, 1.03, 1.92)
    x, y = (182, -215) if vert else (127, 0)
    width = 991 if vert else 1494
    p = sp(tt + 0.10, 0, 2, 1.34)
    shape(
        "puffy-diamond",
        mix(x, 0, v),
        mix(y, 0, v),
        mix(width * p, 287, v),
        "C852B5",
        -43 + 32 * p + 78 * v,
        "circle",
        v,
    )
    with tr(0, 0, 1 - v):
        g.c.skew(-0.117, 0)
        if vert:
            letters(
                "FL",
                0,
                -301,
                722,
                "FFBECC",
                tt + 0.038,
                895,
                -0.045,
                lag=0.042,
                stretch=1.68,
            )
            letters(
                "OW",
                30,
                263,
                530,
                "FFBECC",
                tt,
                895,
                -0.061,
                lag=0.06,
                stretch=1.84,
            )
        else:
            letters(
                "FLOW",
                -14,
                0,
                607,
                "FFBECC",
                tt + 0.023,
                894,
                -0.051,
                lag=0.048,
                stretch=1.58,
            )


def lockup(t, vert):
    a = t - 35.2
    g.bg(NIGHT)
    q = sp(a, 0.53, 2, 1.05)
    y = mix(0, -184 if vert else -115, q)
    with tr(0, y):
        for j, (motif, c) in enumerate(
            [
                ("circle", "C852B5"),
                ("arch", APRICOT),
                ("4-leaf-clover", VIO),
                ("gem", CYAN),
            ]
        ):
            p = sat(sp(a, 0.065 * j, 1, 1.1))
            close = sat(sp(a, 0.31 + 0.035 * j, 1, 1.2))
            x = (1 - close) * sin((0.47 * j + a) * pi) * 92 * p
            dy = (1 - close) * cos((0.47 * j + a) * pi) * 91 * p
            if not j or p > 0:
                shape(
                    motif,
                    x,
                    dy,
                    (286 if j == 0 else p * 246) * (1 - close),
                    c,
                    220 * (1 - p) + 36 * j,
                    "circle",
                    close,
                )
        grow = sp(a, 0.256, 1, 0.91)
        mark(
            0,
            0,
            mix(312, 378 if vert else 302, q) * grow,
            True,
            84 * (1 - grow),
            -48 * (1 - grow),
        )
    if vert:
        letters(
            "Flowstrap",
            0,
            121,
            183,
            WHITE,
            a - 0.60,
            795,
            -0.055,
            lag=0.026,
            stretch=1.05,
        )
        letters(
            "Mobile", 0, 302, 183, CYAN, a - 0.723, 794, -0.055, lag=0.028, stretch=1.1
        )
    else:
        letters(
            "Flowstrap",
            -274,
            143,
            171,
            WHITE,
            a - 0.585,
            789,
            -0.056,
            lag=0.021,
            stretch=1.14,
        )
        letters(
            "Mobile",
            403,
            125,
            171,
            CYAN,
            a - 0.74,
            785,
            -0.053,
            lag=0.022,
            stretch=1.16,
        )
    p = sp(a, 1.009, 1, 0.99)
    if p > 0.001:
        with tr(0, 512 if vert else 324, p):
            pill(
                -175, 0, 228, 78, "Android", None, "183D47", CYAN, 40, [39, 11, 11, 39]
            )
            pill(
                119, 0, 348, 78, "Roblox 启动器", None, CYAN, INK, 41, [11, 39, 39, 11]
            )
