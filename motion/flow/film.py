"""One musical timeline, two independent camera apertures. Seconds from the first AAC packet."""

from math import cos, exp, pi, sin

import drawing as g
from drawing import (
    bell,
    block,
    box,
    dot,
    ease,
    geo,
    inn,
    letters,
    mix,
    ms,
    out,
    path,
    rmask,
    sat,
    shape,
    sp,
    ss,
    text,
    tone,
    tr,
    u,
)
from mobile_ui import (
    APRICOT,
    CYAN,
    INK,
    NIGHT,
    ORCHID,
    PAPER,
    PINK,
    PLUM,
    ROSE,
    SKY,
    TEAL,
    VIO,
    WHITE,
    group,
    launch,
    mark,
    phone,
    pill,
    pulse,
    slider,
)
from scenes import second_half

FPS = 60
FRAMES = 2286


# Two interlocking currents: the dropped refresh disc is the seed of the phone title.
def intro(t, portrait):
    half = 960 if portrait else 540
    g.bg(tone("E9E2FB", "E1F7FF", ss(t, 1.33, 2.27)))
    drag = ease(t, 0.39, 1.65, 1.68)
    return_s = sp(t, 1.59, 2, 0.84)
    text(
        "Flowstrap",
        0,
        (half + 213) * drag,
        184 if portrait else 235,
        INK,
        755,
        k=-0.052,
    )
    y = mix(-half - 193, 124, drag) - 124 * return_s
    v = sp(t, 1.75, 0, 0.75)
    q = ss(t, 2.07, 2.46)
    if t < 2.49:
        with tr(0, y, 1 - 0.1 * bell(t, 1.62, 0.106)):
            shape(
                "circle",
                0,
                0,
                217 + 75 * v,
                tone(WHITE, CYAN, v),
                87 * v,
                "12-sided-cookie",
                v,
            )
            if q < 1:
                ms("refresh", 0, 0, 132 * (1 - q), INK, 330 * drag + 185 * q)
            shape("circle", 0, 0, 165 * q, TEAL, -86 * q, "flower", q)
    for i, (s, color) in enumerate(
        [
            ("flower", VIO),
            ("puffy-diamond", PINK),
            ("sunny", APRICOT),
            ("9-sided-cookie", CYAN),
        ]
    ):
        start = 2.45 + 0.113 * i
        p = u(t, start, start + 0.52)
        if p == 0:
            break
        shape(
            s,
            0,
            0,
            140 + 2710 * ease(p, 0, 1, 1.66),
            color,
            (-1) ** i * (68 * p + 5),
            "circle",
            p * 0.84,
        )
    if t >= 2.45:
        grow = sp(t, 2.39, 1, 0.76)
        land = ease(t, 2.836, 3.312, 2.0)
        with tr(0, mix(0, -323 if portrait else -310, land)):
            mark(0, 0, (132 + 223 * grow) * (1 - 0.36 * land), False, 38 * (1 - grow))
    if t < 3.02:
        return
    # Edge shapes are held in the same depth plane as the expanding seed.
    for i, (s, x, y, d, c) in enumerate(
        [
            ("arch", -916, 324, 555, TEAL),
            ("4-leaf-clover", 898, -347, 571, VIO),
            ("sunny", 889, 459, 374, APRICOT),
            ("puffy-diamond", -868, -420, 378, PINK),
        ]
    ):
        q = sp(t, 3.03 + 0.052 * i, 2, 1.02)
        if portrait:
            x, y = x * 0.6, y * 2.24
        shape(s, x, y, d * q, c, 14 + (1 - q) * 80 + (-1) ** i * 7 * (t - 3.1))
    letters(
        "Flowstrap",
        0,
        -76,
        198 if portrait else 236,
        INK,
        t - 3.026,
        803,
        -0.052,
        lag=0.021,
        stretch=1.32,
    )
    letters(
        "Mobile",
        0,
        119 if portrait else 142,
        199 if portrait else 235,
        INK,
        t - 3.136,
        803,
        -0.052,
        lag=0.028,
        stretch=1.24,
    )
    q = sp(t, 3.4, 1, 1.27)
    if q > 0:
        with tr(0, 345 if portrait else 352, q):
            pill(-151, 0, 214, 76, "Android", None, INK, CYAN, 39, [38, 10, 10, 38])
            pill(
                110, 0, 296, 76, "Roblox 启动器", None, PAPER, INK, 36, [10, 38, 38, 10]
            )


def mini_track(t, x, y, w, h, fg, bg, p, phase):
    start = x - w / 2
    end = start + w * (0.22 + 0.46 * p)
    box((end + x + w / 2) / 2 + 4, y, x + w / 2 - end - 8, h, bg, h / 2)
    dot(x + w / 2 - h / 2, y, h * 0.155, fg)
    curve = g.sk.Path()
    for i in range(86):
        v = i / 85
        px = mix(start + h * 0.44, end - h * 0.64, v)
        py = y + h * 0.71 * phase * sin(-t * 12 + px / h * 1.39)
        (curve.lineTo if i else curve.moveTo)(px, py)
    path(curve, fg, 1, h * 0.9)


def components(t, portrait):
    # A toolbar wall unfolds along the native navigation axis. Track tile stays central on the zoom.
    shade = ease(t, 5.43, 5.72, 1.75)
    base = tone("E2DCFA", "27173A", shade)
    fill = tone("FAF7FF", NIGHT, shade)
    pri = tone("63488B", VIO, shade)
    low = tone("EADFFF", "392551", shade)
    accent = tone("FFD9E3", PINK, shade)
    fg = tone(WHITE, PLUM, shade)
    g.bg(base)
    z = 1 + 0.26 * (1 - out(t, 4.3, 4.89, 2.4))
    push = ease(t, 6.45, 6.98, 2.7)
    with tr(z=z * geo(1, 4 if portrait else 3.55, push)):
        # Deliberately different cell spans on portrait; no cropping of a landscape composition.
        w = 1046 if portrait else 650
        h = 430 if portrait else 320
        x = 0
        y = 0

        def tile(x, y, w, h, idx, fn):
            q = sp(t, 4.14 + 0.048 * idx, 2, 1.26)
            with tr(x, y + 88 * (1 - q), 0.82 + 0.18 * q):
                block(0, 0, w, h, fill, 40)
                with rmask(0, 0, w, h, 40):
                    with tr(z=min(w / 574, h / 290)):
                        fn()

        def tracks():
            for i in range(3):
                q = (
                    sp(t, 4.39 + 0.1 * i, 2, 0.74)
                    - 0.58 * sp(t, 5.54 + 0.09 * i, 2, 0.85)
                    + 0.43 * sp(t, 6.02 + 0.12 * i, 2, 1)
                )
                mini_track(
                    t,
                    0,
                    62 * (i - 1),
                    439,
                    [8, 16, 13][i],
                    pri,
                    low,
                    q,
                    0 if i != 2 else shade,
                )

        def buttons():
            for i, (s, ic) in enumerate(
                zip(["快速直连", "配置方案", "外观"], ["link", "flag", "palette"])
            ):
                q = (
                    sp(t, 4.225 + 0.082 * i, 1)
                    - sp(t, 5.21 + 0.05 * i, 1, 1.6)
                    + sp(t, 5.70 + 0.056 * i, 1)
                )
                if q > 0.001:
                    with tr(28 * (1 - q), -92 + i * 87, q):
                        pill(0, 0, 270 - i * 21, 76, s, ic, pri, fg, 30)

        def deck():
            q = sp(t, 5.69, 0, 0.77)
            pill(-38, 0, 385, 99, "", None, low, fg)
            for j, ic in enumerate(("check_circle", "speed", "flag", "extension")):
                ms(ic, -174 + 91 * j, 0, 44, pri, 0)
            box(220, 0, 104, 104, accent, 39 - 15 * q)
            ms("add", 220, 0, 47, PLUM, 135 * q)

        def orbit():
            d = 138 + 14 * bell(t, 5.76, 0.09)
            shape("circle", -103, 0, d, pri, 120 * t, "12-sided-cookie", shade)
            shape("circle", -103, 0, d - 32, fill, 120 * t, "12-sided-cookie", shade)
            box(94, 0, 128, 128, low, 35 + 29 * shade)
            ms("tune", 94, 0, 64, pri, 90 * shade)

        def opts():
            q = ss(t, 4.72, 5.08) - ss(t, 5.67, 6.02)
            group(
                0,
                0,
                505,
                90,
                ["默认", "60", "120"],
                [0, 1 - q, q],
                pri,
                fg,
                low,
                tone(PLUM, ORCHID, shade),
            )

        def entry():
            launch(0, -45, 408, 1, pri, fg, bell(t, 5.05, 0.095))
            a = sp(t, 5.7, 1, 0.85)
            box(0, 65, 249, 66, low, 33)
            dot(mix(-91, 91, a), 65, 26, pri)
            ms("check", mix(-91, 91, a), 65, 30 * a, fg)

        def menu():
            for j, (s, ic) in enumerate(
                zip(
                    ["概览", "引擎", "Flags", "Mods"],
                    ["grid_view", "tune", "flag", "extension"],
                )
            ):
                p = bell(t, 4.55 + j * 0.46, 0.2)
                yy = -159 + j * 106
                block(0, yy, 425, 94, tone(low, pri, p), mix(20, 47, p))
                ms(ic, -157, yy, 38, tone(pri, fg, p))
                text(s, -101, yy, 38, tone(pri, fg, p), 660, "l")

        tile(0, 0, w, h, 1, tracks)
        if portrait:
            for n, (x, y, hh, fn) in enumerate(
                [
                    (-266, -510, 555, buttons),
                    (266, -510, 555, menu),
                    (-266, 510, 556, orbit),
                    (266, 510, 556, entry),
                ]
            ):
                tile(x, y, 512, hh, n + 2, fn)
            tile(0, -904, 1046, 199, 0, deck)
            tile(0, 904, 1046, 199, 5, opts)
        else:
            tile(-643, -141, 598, 756, 3, buttons)
            tile(-643, 389, 598, 267, 4, opts)
            tile(0, -349, 650, 339, 0, deck)
            tile(0, 349, 650, 339, 5, orbit)
            tile(643, -332, 598, 383, 2, entry)
            tile(643, 201, 598, 645, 4, menu)


def throttle(t, portrait):
    g.bg(NIGHT)
    w = 874 if portrait else 1490
    # Three weights collapse into the active thumb, then the selected cap changes in tens.
    fold = ease(t, 7.43, 7.91, 2.1)
    v = sp(t, 7.92, 2, 0.72)
    zoom = inn(t, 8.43, 8.68, 3)
    with tr(0, -30 * zoom, 1 + zoom * 2.65):
        for i in (-1, 1):
            if fold < 1:
                with tr(0, (1 - fold) * i * 154, 1 - fold * 0.03, sy=1 - fold):
                    mini_track(
                        t,
                        0,
                        0,
                        w,
                        25 if i > 0 else 16,
                        VIO,
                        "372352",
                        0.28 + 0.41 * ss(t, 6.83, 7.55),
                        i == 1,
                    )
        slider(
            0,
            0,
            w,
            35 + 38 * fold,
            0.32 - 0.07 * fold + 0.25 * v,
            CYAN,
            "183748",
            0,
            0,
            True,
        )
        if fold > 0:
            text(
                "目标帧率上限",
                0,
                -197 if portrait else -164,
                56 if portrait else 60,
                VIO,
                680,
                a=fold,
            )
            val = round(6 + 6 * sat(v)) * 10
            text(
                str(val) + " FPS",
                0,
                205 if portrait else 170,
                132,
                CYAN,
                775,
                k=-0.043,
                a=fold,
            )
            pulse(-w / 4, 0, 150, t, 7.92, CYAN)


def current(t, portrait):
    g.bg(NIGHT)
    # A single travelling control point splits into the damped trajectories of a plucked spring.
    a = u(t, 8.675, 9.604)
    open_ = ease(t, 9.41, 10.23, 2)
    drift = ease(t, 10.09, 11.28, 1.8)
    span = mix(610 if portrait else 795, 1330 if portrait else 2270, drift)
    n = 13
    with tr(0, 0, 1, -8 * sin(pi * open_)):
        for i in range(n):
            k = i - (n - 1) / 2
            alpha = 1 if not k else ss(t, 9.47 + 0.027 * abs(k), 9.76 + 0.029 * abs(k))
            if not alpha:
                continue
            col = tone(ROSE, VIO, (k + 6) / 15)
            curve = g.sk.Path()

            def at(x):
                xx = x * span - span / 2
                prop = ss(x, 0, 0.92)
                amp = k * 63 if portrait else k * 53
                yy = mix(
                    (0.5 - prop) * (900 if portrait else 637),
                    amp * (1 - exp(-4 * x) * cos(x * 7.9))
                    + 140 * sin(x * 6.24) * exp(-2 * x),
                    open_,
                )
                wav = (
                    sin(x * 5.34 - (t - 11.15) * 3.95 + 0.106 * k)
                    * (242 if portrait else 164)
                    + k * 61
                    + 109
                )
                return xx, mix(yy, wav, drift)

            for j in range(141):
                x = j / 140
                xx, yy = at(x)
                (curve.lineTo if j else curve.moveTo)(xx, yy)
            path(
                curve,
                col,
                alpha * (1 if k == 0 else 0.88),
                mix(9, 4, open_) + 2.6 * drift,
            )
            end = mix(ss(a), 1, open_)
            x, y = at(end)
            dot(x, y, mix(29, 12, open_), col, alpha)
            if not k:
                dot(*at(0), 14 * (1 - drift), PINK)
                dot(*at(1), 14 * (1 - drift), PINK)
                if open_ < 0.95:
                    text("60", at(0)[0] - 6, at(0)[1] + 60, 50, VIO, 600, a=1 - open_)
                    text("120", at(1)[0], at(1)[1] - 60, 50, PINK, 700, a=1 - open_)
        # Type rides a single unbroken wave. The downstroke hands over to the play icon.
        if t > 11.16:
            for j, ic in enumerate(
                ("speed", "tune", "flag", "extension", "palette", "play_arrow")
            ):
                x = (j - 2.5) * (154 if portrait else 255)
                f = x / span + 0.5
                y = (
                    sin(f * 5.34 - (t - 11.15) * 3.95 - 0.15)
                    * (242 if portrait else 164)
                    - 22
                )
                p = sp(t, 11.20 + 0.165 * j, 1, 0.99)
                fly = ease(t, 12.29 + 0.049 * j, 12.74 + 0.025 * j, 2)
                if p > 0:
                    end = 0 if j == 5 else -1200
                    with tr(
                        mix(x, end, fly),
                        mix(y, 0, fly) + 220 * (1 - p),
                        p,
                        14 * (1 - p),
                    ):
                        dot(0, 0, (68 if portrait else 89) + 18 * fly, NIGHT)
                        ms(
                            ic,
                            0,
                            0,
                            (78 if portrait else 106),
                            PINK if j != 5 else CYAN,
                        )


def action_wall(t, portrait):
    g.bg("FFF9F5")
    z = geo(2.16 if portrait else 3.25, 1, ease(t, 14.42, 15.31, 2.14))
    open_ = sp(t, 13.27, 2, 0.83)
    step = 187
    z *= 1 + 0.19 * inn(t, 15.56, 16.1, 2.6)
    with tr(0, 0, z):
        for j in range(-6, 7):
            if abs(j) * step > (960 if portrait else 540) / z + 142:
                continue
            for i in range(-5, 6):
                if not (i or j):
                    continue
                x = i * 302 + (151 if j % 2 else 0)
                y = j * step
                if j == 0:
                    x += 87 * (1 if i > 0 else -1)
                if abs(x) > (540 if portrait else 960) / z + 221:
                    continue
                idx = (i * 21 + j * 19) % 11
                wait = 13.84 + 0.114 * abs(i) + 0.101 * abs(j) + (idx % 3) * 0.05
                pop = sp(t, wait, 1, 0.86)
                if pop <= 0:
                    continue
                fill = [CYAN, SKY, ORCHID, CYAN, "B9F3E1", "AFDAFF", "86EBFF"][idx % 7]
                icon = [
                    "flag",
                    "link",
                    "tune",
                    "gamepad",
                    "format_size",
                    "play_arrow",
                    "star",
                    "palette",
                    "volume_up",
                    "palette",
                    "extension",
                ][idx]
                with tr(x, y + 70 * (1 - pop), pop, (1 - pop) * 42 * (-1) ** j):
                    if idx % 3 == 1:
                        pill(
                            0,
                            0,
                            283,
                            169,
                            {1: "直连", 4: "字体", 7: "外观", 10: "Mods"}[idx],
                            icon,
                            fill,
                            INK,
                            46,
                            38 + 41 * ss(t, 14.96, 15.68),
                        )
                    else:
                        with tr(-58, 0):
                            shape(
                                "circle",
                                0,
                                0,
                                165,
                                fill,
                                20 * pop,
                                "4-leaf-clover" if idx % 2 else "sunny",
                                ss(t, 14.78 + 0.03 * i, 15.28 + 0.03 * i),
                            )
                            ms(icon, 0, 0, 75, INK)
                        box(92, 0, 106, 165, VIO if idx % 2 else SKY, 53)
                        ms("add" if j % 2 else "check", 92, 0, 49, PLUM)
        k = sp(t, 12.865, 1, 1.11)
        p = ss(t, 13.245, 13.485)
        reveal = ss(t, 13.445, 13.653)
        d = bell(t, 13.59, 0.072)
        h = mix(143, 162, k)
        block(0, 0, mix(150, 431, open_) * (1 - 0.045 * d), h, CYAN, mix(h / 2, 38, p))
        ms("play_arrow", -142 * p, 0, 64, INK)
        if reveal > 0:
            with g.clip(-89, -60, 286 * reveal, 120):
                text("启动 Roblox", 35, 0, 49, INK, 743)
        pulse(12, 0, 107, t, 13.6, INK)

    # The play button is the anchor: its centre becomes the launch group on the phone.
    if t > 14.88:
        q = ease(t, 14.88, 15.59, 1.85)
        size = mix(605 * z, 626 if portrait else 435, q)
        cy = (1 - q) * size * 161 / 434
        with rmask(
            0,
            0,
            mix(430 * z, size + 8, q),
            mix(160 * z, size * 2.046 + 8, q),
            mix(42 * z, size * 0.14, q),
        ):
            phone(
                0,
                cy,
                size,
                3,
                0,
                press=bell(t, 15.02, 0.089),
                touch=(123, 792, 62, t, 15.955),
            )


def draw(t, portrait):
    if t < 4.30:
        intro(t, portrait)
    elif t < 6.833:
        components(t, portrait)
    elif t < 8.68:
        throttle(t, portrait)
    elif t < 12.867:
        current(t, portrait)
    elif t < 16.10:
        action_wall(t, portrait)
    else:
        second_half(t, portrait)
