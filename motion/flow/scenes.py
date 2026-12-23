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


def demo(t, vert):
    # The three controls live at a common eye-line; each selection is mirrored in the phone.
    start, page, hour = (
        (16.10, 1, 3) if t < 17.47 else ((17.47, 2, 1) if t < 18.95 else (18.95, 3, 0))
    )
    a = t - start
    awake = sp(t, 16.10, 2, 1.34)
    d = sp(a, 0, 1, 0.92)
    pal = colors(hour)
    ink = pal[0]
    fg = pal[3]
    g.bg(pal[8])
    x, y = (0, 286 * awake) if vert else (466 * awake, 0)
    size = mix(626 if vert else 435, 568 if vert else 464, awake)
    with tr(x, y):
        # Large silhouettes are cut by the safe aperture, never by the handset.
        turn = (1 - d) * 38 + 3 * a
        s = ["", "12-sided-cookie", "puffy-diamond", "4-leaf-clover"][page]
        shape(
            s,
            0,
            0,
            (1120 if vert else 1030) * (0.84 + 0.16 * d),
            pal[7],
            turn,
            "flower",
            0.26 * ss(a, 0.61, 1.48),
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
    if a > ([0, 1.17, 1.27, 1.58][page]):
        touch = (41.2 + 82.4 * (page + 1), 790, 61, a, [0, 1.24, 1.35, 1.66][page])
    phone(
        x, y, size, hour, page, (1 - d) * (-7 if page % 2 else 7), False, v, touch=touch
    )
    tx, ty = (0, -579) if vert else (-366, 0)
    with tr(tx, ty, 0.87 if vert else 1):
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


def periods(t, vert):
    # Swatch, motif, device clock and UI always sample the same six HCT ramps.
    a = t - 20.73
    changes = [0, 0.235, 0.483, 0.741, 1.012, 1.313]
    i = max(idx for idx, s in enumerate(changes) if s <= a + 0.0001)
    pal = colors(i)
    dark = i in (0, 5)
    name = PERIOD[i]["name"]
    ink = pal[9 if dark else 0]
    fg = pal[7 if dark else 3]
    bg = pal[1 if dark else 8]
    x, y = (0, 286) if vert else (466, 0)
    size = 568 if vert else 464
    q = sp(a, changes[i], 1, 1.21)
    s = PERIOD[i]["shape"]
    prev = PERIOD[max(0, i - 1)]["shape"]

    # Colour changes now originate at the selected swatch instead of hard-cutting
    # the whole canvas. The expressive shape is the wipe and the phone follows it.
    if i == 0:
        g.bg(bg)
    else:
        previous = colors(i - 1)
        previous_dark = (i - 1) in (0, 5)
        previous_bg = previous[1 if previous_dark else 8]
        reveal = sp(a, changes[i], 0, 1.18)
        g.bg(previous_bg)
        sx = (i - 2.5) * 139
        sy = 210 if vert else 216
        shape(
            s,
            sx,
            sy,
            440 + 2860 * reveal,
            bg,
            -16 + 16 * reveal,
            prev,
            sat(reveal),
        )

    # A small source bloom makes the selected chip visibly drive the transition.
    if i > 0:
        source = sp(a, changes[i], 0, 1.26)
        sx = (i - 2.5) * 139
        sy = 210 if vert else 216
        shape(
            s, sx, sy, 90 + 470 * source, pal[6], -16 + 16 * source, prev, sat(source)
        )

    shape(
        prev,
        x,
        y,
        (1090 if vert else 1030) * (0.92 + 0.08 * q),
        pal[2 if dark else 7],
        -16 + 16 * q,
        s,
        sat(q),
    )
    phone(x, y, size, i, 4, dark=dark)
    tx, ty = (0, -577) if vert else (-366, 0)
    with tr(tx, ty, 0.90 if vert else 1):
        letters(
            "随时间换色",
            0,
            -156 if vert else -184,
            152,
            ink,
            a,
            829,
            -0.048,
            lag=0.019,
            stretch=1.23,
        )
        with tr(0, 39):
            ms("schedule", -222, 0, 69, fg, (-1 + q) * 55)
            text(f"{PERIOD[i]['start'] + 1:02d}:08", -160, 0, 96, fg, 748, "l", -0.051)
            text(name, 194, 0, 74, ink, 760)
        for j in range(6):
            x = (j - 2.5) * 139
            y = 216 if not vert else 210
            v = sp(a, 0.02 * j, 1, 1.37)
            on = sp(a, changes[j], 0, 1.24) - (
                sp(a, changes[j + 1], 1, 1.8) if j < 5 else 0
            )
            shape(
                "circle",
                x,
                y,
                (92 + 41 * on) * v,
                colors(j)[6 if dark else 4],
                -35 * (1 - on),
                PERIOD[j]["shape"],
                sat(on),
            )
            if on > 0.02:
                ms("check", x, y, 52 * on, colors(j)[0 if dark else 10])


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
    # The camera retreats, revealing that the moving bouquet lives inside the screen.
    pull = ease(a, 0.89, 1.52, 2.33)
    size = 657 if vert else 461
    z = geo(3.86 if vert else 4.65, 1, pull)
    offset = size * 198 / 434 * (1 - pull)
    if a > 0.85:
        with g.shaped(
            "12-sided-cookie",
            0,
            0,
            3110 * out(a, 0.85, 1.36, 1.64),
            22 * a,
            "circle",
            pull,
        ):
            with tr(0, offset, z):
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
        p = sp(a + 0.07, 0.015 * ((k * 5) % 13), 2, 1.08)
        if p <= 0:
            continue
        collapse = ease(a, 0.72 + 0.018 * (k % 8), 1.33 + 0.018 * (k % 8), 1.83)
        drift = (1 - collapse) * (1 + 0.045 * sin(a * 5 + k))
        angle = ((-1) ** k) * ((1 - p) * 125 + 21 * a + collapse * 88)
        ty = (offset + size / 434 * z * (-219)) * collapse
        x1 = x * (0.18 + 0.82 * p) * drift + 35 * sin(5 * a + k) * drift
        y1 = y * (0.18 + 0.82 * p) * drift + ty + 44 * cos(4 * a + k) * drift
        shape(
            "circle",
            x1,
            y1,
            d * (0.28 + 0.72 * p) * (1 - collapse),
            TINTS[k],
            angle,
            SEEDS[k],
            sat(p),
        )
    if a > 1.34:
        # A beat on Launch hands the colour of the Overview tile to the next shot.
        pulse(0, -size * 161 / 434, 138, a, 1.72, CYAN)
        for j in range(6):
            p = sp(a, 1.37 + 0.043 * j, 1, 1.24)
            ang = j * pi / 3 + 0.15
            x = (1 if j % 2 else -1) * (
                (426 if vert else 516) + (20 if vert else 62) * sin(ang)
            )
            y = (j // 2 - 1) * (573 if vert else 318) + 46 * cos(ang)
            shape(
                PERIOD[j]["shape"],
                x * (1.4 - 0.4 * p),
                y,
                (128 if vert else 185) * p,
                colors(j)[5],
                a * 50 + j * 52,
            )


def second_half(t, portrait):
    if t < 20.73:
        demo(t, portrait)
    elif t < 22.4:
        periods(t, portrait)
    elif t < 24.46:
        bloom(t, portrait)
    elif t < 28.53:
        palette_wall(t, portrait)
    elif t < 29.77:
        phone_wall(t, portrait)
    elif t < 32.07:
        type_wall(t, portrait)
    elif t < 35.2:
        finale(t, portrait)
    else:
        lockup(t, portrait)


def palette_wall(t, vert):
    a = t - 24.46
    g.bg("FFF9F5")
    # The six shapes handed off by the previous scene remain visible briefly,
    # then become the first tonal cards instead of leaving a blank beat.
    handoff = 1 - ss(a, 0.0, 0.76)
    spread = ss(a, 0.0, 0.72)
    for j in range(6):
        ang = j * pi / 3 + 0.18
        radius = (108 if vert else 154) * (0.25 + 0.75 * spread)
        hx = cos(ang) * radius
        hy = sin(ang) * radius
        shape(
            PERIOD[j]["shape"],
            hx,
            hy,
            (112 if vert else 158) * (0.78 + 0.22 * spread),
            colors(j)[6],
            24 * a + j * 31,
            "circle",
            0.0,
            handoff,
        )
    # A three-tone range unfolds from each seed. The camera lands on the amber range.
    approach = ease(a, 1.46, 2.12, 2.36)
    retreat = ease(a, 2.78, 3.58, 2.01)
    w, h = (499, 358) if vert else (607, 323)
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
                idx = (4 + i + 2 * j) % 6
                hour = PERIOD[idx]
                seed = (
                    hour["colors"][(SCHEMES[idx][1] + abs(i // 3) + abs(j // 3)) % 5]
                    if abs(i) > 1 or abs(j) > 2
                    else hour["colors"][SCHEMES[idx][1]]
                )
                shades = seed[2]
                delay = 0.075 * ((idx + 2) % 6) + 0.026 * abs(i)
                p = sp(a + 0.17, delay * 0.73, 1, 0.87)
                q = ss(a, delay + 0.33, delay + 0.89)
                if p <= 0:
                    continue
                m = ss(a, delay + 0.56, delay + 1.03)
                cx = x + (1 - p) * (237 if (j + i) % 2 else -237)
                cy = y + (1 - p) * (94 if j < 0 else -94)
                rad = mix(h / 2, 47, m)
                with tr(cx, cy, p):
                    # A pinwheel, its source colour and two attached tones share one contour.
                    width = mix(152, w, q)
                    height = mix(152, h, q)
                    with rmask(0, 0, width, height, rad):
                        box(0, 0, width, height, shades[7])
                        ride = (approach - retreat) * sin((a - 2.06) * 5.15) * 0.063
                        edges = [0.35, 0.57 + ride, 0.79 + 0.68 * ride, 1.01]
                        for n, k in enumerate([8, 6, 4]):
                            v = sp(a, delay + 0.38 + n * 0.115, 1, 0.88)
                            xx = width * (edges[n] - 0.5)
                            if v > 0:
                                g.rect(
                                    xx,
                                    -height * 0.5,
                                    width * (edges[n + 1] - edges[n]) * v + 1,
                                    height,
                                    shades[k],
                                )
                        if q > 0.08:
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
                            text(
                                seed[0], dx, 98, 32 if vert else 36, shades[9], 655, a=m
                            )
                        if i == j == 0 and approach > retreat:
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
    a = t - 28.53
    s = ss(a, 0.47, 0.9)
    g.bg(tone("6DE6F7", NIGHT, s))
    z = geo(0.94 if vert else 1.06, 0.7 if vert else 0.75, out(a, 0, 0.97, 1.68)) * (
        1 + 0.19 * inn(a, 1, 1.24, 2.33)
    )
    angle = (-25.5 if vert else 28) + (-1 if vert else 1) * (5 * a - 12 * s)
    left = 286 * (a - 0.62)
    top = 110 * (a - 0.62)
    with tr(0, 0, z, angle):
        for i in range(-5, 6):
            x = i * 384 - left
            for j in range(-3, 4):
                idx = (j * 3 + i + 3) % 6
                page = (j + 2 * i) % 5
                y = j * 774 + ((i + 1) % 3 - 1) * 176 + top + (i % 2) * 83 * a
                # Inverse-rotate the viewport centre to cull off-screen devices.
                r = angle * pi / 180
                if abs(x * cos(r) - y * sin(r)) > (540 if vert else 960) / z + 404:
                    continue
                if abs(x * sin(r) + y * cos(r)) > (960 if vert else 540) / z + 460:
                    continue
                p = sp(a, 0.62 + i * 0.059 - j * 0.045, 1, 1.59)
                with tr(x, y, 0.785 * (1 - 0.082 * sin(pi * p))):
                    g.c.drawImage(
                        device_image(idx, page, p > 0.45),
                        -228,
                        -466.5,
                        g.sk.SamplingOptions(g.sk.FilterMode.kLinear),
                    )


def type_wall(t, vert):
    a = t - 29.77
    g.bg("080710")
    n = 2 if vert else 3
    rows = 5 if vert else 3
    # All specimens are from fonts supported by the Android game-font picker.
    w = (1080 if vert else 1920) / n
    h = (1920 if vert else 1080) / rows
    with tr(z=geo(1.13, 1, out(a, 0, 0.46, 2.05)) + 0.03 * inn(a, 1.88, 2.3, 2)):
        for j in range(rows):
            for i in range(n):
                x = (i - (n - 1) * 0.5) * w
                y = (j - (rows - 1) * 0.5) * h
                phase = a - 0.047 * (j + i)
                k = (i + j) % 3
                on = ss(phase, 0.305, 0.474) - ss(phase, 1.69, 1.9)
                ink = [CYAN, PINK, VIO, LIME, APRICOT, SKY][(i + 2 * j) % 6]
                c = on if (i + j) % 2 else 0
                fg = tone(ink, "151426", c)
                bg = tone("171622", ink, c)
                with tr(x, y):
                    block(
                        0,
                        0,
                        w - 14,
                        h - 14,
                        bg,
                        [28, 28, 72, 28] if i % 2 else [28, 72, 28, 28],
                    )
                    with rmask(0, 0, w - 14, h - 14, 28):
                        v = sp(phase, 0.47, 1, 1.03) - sp(phase, 1.46, 1, 1.38)
                        weight = (
                            round(
                                mix([450, 650, 770][j % 3], [870, 430, 590][j % 3], v)
                                / 10
                            )
                            * 10
                        )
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
                                            (w - 83)
                                            / (g.tw(word, 1, weight, -0.045, family)),
                                            h * 0.52,
                                        ),
                                        fg,
                                        weight,
                                        k=-0.045,
                                        kind=family,
                                    )


def finale(t, vert):
    a = t - 32.07
    g.bg(NIGHT)
    if a < 0.47:
        idxs = ["flag", "play_arrow", "extension"]
        fills = [PINK, VIO, CYAN]
        motifs = ["circle", "pill", "12-sided-cookie"]
        q = sp(a, 0, 2, 1.74)
        for j in range(3):
            k = j - 1
            x, y = (0, k * 676) if vert else (k * 721, 0)
            with tr(x, y, 0.77 + 0.23 * q, (1 - q) * 70 - 24 + 14 * j):
                shape(
                    motifs[j],
                    0,
                    0,
                    606 + 75 * q,
                    fills[j],
                    0,
                    "square",
                    (0.78 if j == 1 else 0.15) * sat(q),
                )
                ms(idxs[j], 0, 0, 270, NIGHT)
    elif a < 1.002:
        v = sp(a, 0.48, 2, 1.14)
        with tr(0, 0, 0.56 if vert else 1):
            slider(
                0,
                0,
                1820,
                344 if vert else 371,
                0.37 + 0.25 * v,
                "87AAFF",
                "C7D5FF",
                0,
                0,
            )
            ms("speed", -644, 0, 203, "18317A", 36 * (1 - v))
            if vert:
                for j in [-1, 1]:
                    with tr(0, j * 935):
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
    elif a < 2.10:
        q = sp(a, 1.07, 1, 1.27)
        open_ = sp(a, 1.53, 2, 1.53)
        with tr(0, 0, 0.565 if vert else 1):
            with tr(-308 * open_, 0, 1 - 0.13 * open_):
                block(-188, 0, mix(1273, 877, open_), 651, CYAN, [285, 89, 89, 285])
                ms("link", -202, 0, 338, INK, (1 - q) * 56)
                if open_ < 0.99:
                    block(673 + 810 * open_, 0, 397, 651, SKY, [89, 217, 217, 89])
                    ms("check", 673 + 810 * open_, 0, 205 * q, "002D76")
            if open_ > 0:
                for j, (label, ic) in enumerate(
                    [
                        ("配置方案", "flag"),
                        ("快速直连", "link"),
                        ("启动 Roblox", "play_arrow"),
                    ]
                ):
                    p = sp(a, 1.48 + 0.066 * j, 1, 1.45)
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
            if vert:
                for j, s, ic in [(-1, "sunny", "flag"), (1, "flower", "play_arrow")]:
                    shape(s, 0, j * 1169, 737, VIO if j < 0 else LIME, 60 * a)
                    ms(ic, 0, j * 1169, 303, NIGHT)
    else:
        # The O becomes a coloured lens, then folds down to the brand disc.
        tt = a - 2.1
        v = ease(tt, 0.64, 1.03, 1.92)
        x, y = (182, -215) if vert else (127, 0)
        width = 991 if vert else 1494
        p = sp(tt + 0.04, 0, 2, 1.56)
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
