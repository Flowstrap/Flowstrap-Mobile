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
    roles,
    slider,
)
from scenes import demo, second_half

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
    if t < 2.65:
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
    if t >= 2.369:
        grow = sp(t, 2.369, 1, 0.76)
        land = ease(t, 2.836, 3.312, 2.0)
        with tr(0, mix(0, -323 if portrait else -310, land)):
            mark(0, 0, 355 * grow * (1 - 0.36 * land), False, 38 * (1 - grow))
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
    # Match light and dark renders at the switch, including the moving wave.
    change = ss(t, 5.355, 5.835)
    if change < 1:
        component_tiles(t, portrait, 0)
    if change == 1:
        component_tiles(t, portrait, 1)
    elif change > 0:
        k = (512 if portrait else 598) / 574
        x = (266 if portrait else 643) - 91 * k
        y = (510 if portrait else -332) + 65 * k
        with g.shaped("circle", x, y, 3530 * change):
            component_tiles(t, portrait, 1)


def component_tiles(t, portrait, shade):
    motion = ss(t, 5.43, 5.77)
    base = tone("E2DCFA", "27173A", shade)
    fill = tone("FAF7FF", NIGHT, shade)
    pri = tone("63488B", VIO, shade)
    low = tone("EADFFF", "392551", shade)
    accent = tone("FFD9E3", PINK, shade)
    fg = tone(WHITE, PLUM, shade)
    g.bg(base)
    z = 1 + 0.26 * (1 - out(t, 4.3, 4.89, 2.4))
    push = ease(t, 6.31, 6.833, 1.86)
    zoom = z * geo(1, 4.64 if portrait else 3.60, push)
    with tr(z=zoom):
        # Deliberately different cell spans on portrait; no cropping of a landscape composition.
        w = 1046 if portrait else 650
        h = 430 if portrait else 320

        def tile(x, y, w, h, idx, fn):
            age = t - (4.205 + 0.036 * idx)
            if age <= 0:
                return
            q = 1 if idx == 1 else sp(age, 0, 2, 1.26)
            with tr(x, y + 135 * (1 - q), 0.75 + 0.25 * q), g.fade(ss(age, 0, 0.115)):
                block(0, 0, w, h, fill, 40)
                with rmask(0, 0, w, h, 40):
                    with tr(z=min(w / 574, h / 290)):
                        fn()

        def tracks():
            # The tile expands to fill the picture. Re-project its controls in
            # screen space so the portrait zoom never pushes the rail ends off-screen.
            with tr(z=1 / (zoom * min(w / 574, h / 290))), g.fade(ss(t, 4.429, 4.55)):
                track_stack(t, portrait, pri, low, motion)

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
            shape("circle", -103, 0, d, pri, 120 * t, "12-sided-cookie", motion)
            shape("circle", -103, 0, d - 32, fill, 120 * t, "12-sided-cookie", motion)
            box(94, 0, 128, 128, low, 35 + 29 * motion)
            ms("tune", 94, 0, 64, pri, 90 * motion)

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
            a = sp(t, 5.355, 1, 0.85)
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

    # The title itself contracts into the track tile, with no text superimposed
    # on the surrounding controls. The corner radius belongs to that tile.
    if t < 4.46:
        settle = ease(t, 4.12, 4.46, 1.68)
        width, height = (1080, 1920) if portrait else (1920, 1080)
        iw = mix(width, w * zoom, settle)
        ih = mix(height, h * zoom, settle)
        with rmask(0, 0, iw, ih, 40 * zoom * settle), g.fade(1 - ss(t, 4.325, 4.46)):
            with tr(z=min(iw / width, ih / height)):
                intro(t, portrait)


CURVE_INK = tone(ROSE, VIO, 6 / 15)


def track_stack(t, portrait, pri=VIO, low="392551", shade=1):
    """The same three paths live on the toolbar, the FPS screen and the graph."""
    k = 430 / 290 if portrait else 320 / 290
    travel = ease(t, 6.31, 6.95, 1.86)
    fold = ease(t, 7.39, 7.91, 2.1)
    v = sp(t, 7.92, 2, 0.72)
    w = geo(439 * k, 874 if portrait else 1490, travel)
    for i in (0, 2, 1):
        q = (
            sp(t, 4.39 + 0.1 * i, 2, 0.74)
            - 0.58 * sp(t, 5.54 + 0.09 * i, 2, 0.85)
            + 0.43 * sp(t, 6.02 + 0.12 * i, 2, 1)
        )
        if i != 1:
            if fold < 1:
                y = (i - 1) * mix(62 * k, 154, travel) * (1 - fold)
                with tr(0, y, 1, sy=1 - fold):
                    mini_track(
                        t,
                        0,
                        0,
                        w,
                        mix((8 if i == 0 else 13) * k, 16 if i == 0 else 25, travel),
                        pri,
                        low,
                        mix(q, 0.28 + 0.41 * ss(t, 6.83, 7.55), travel),
                        shade if i == 2 else 0,
                    )
            continue
        join = ss(t, 8.405, 8.68)
        normal = mix(0.22 + 0.46 * q, 0.32 - 0.07 * fold + 0.25 * v, travel)
        slider(
            0,
            0,
            geo(w, 610 if portrait else 795, join),
            mix(mix(16 * k, 35, travel) + 38 * fold, 9, join),
            mix(normal, 0.5, join),
            tone(tone(pri, CYAN, travel), CURVE_INK, join),
            tone(tone(low, "183748", travel), CURVE_INK, join),
            stops=True,
            join=join,
        )
    if fold > 0:
        release = ss(t, 8.395, 8.605)
        text(
            "目标帧率上限",
            0,
            (-197 if portrait else -164) - 25 * release,
            56 if portrait else 60,
            VIO,
            680,
            a=fold * (1 - release),
        )
        text(
            f"{round(6 + 6 * sat(v)) * 10} FPS",
            0,
            (205 if portrait else 170) + 27 * release,
            132,
            CYAN,
            775,
            k=-0.043,
            a=fold * (1 - release),
        )
        pulse(-w / 4, 0, 150, t, 7.92, CYAN)


def current(t, portrait, include_play=True):
    g.bg(NIGHT)
    # A single travelling control point splits into the damped trajectories of a plucked spring.
    a = u(t, 8.68, 9.51)
    bend = ss(t, 8.68, 9.155)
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
                    (0.5 - prop) * (900 if portrait else 637) * bend,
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
            end = mix(0.5 + 0.5 * ss(a), 1, open_)
            x, y = at(end)
            dot(x, y, mix(29, 12, open_), col, alpha)
            if not k:
                dot(*at(0), 14 * bend * (1 - drift), PINK)
                dot(*at(1), 14 * bend * (1 - drift), PINK)
                if open_ < 0.95:
                    text(
                        "60",
                        at(0)[0] - 6,
                        at(0)[1] + 60,
                        50,
                        VIO,
                        600,
                        a=bend * (1 - open_),
                    )
                    text(
                        "120",
                        at(1)[0],
                        at(1)[1] - 60,
                        50,
                        PINK,
                        700,
                        a=bend * (1 - open_),
                    )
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
                if p > 0 and (include_play or j != 5):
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
    # The last waveform icon arrives at (0, 0) with zero velocity. Expand the
    # paper behind it, then stretch the same button into its labelled state.
    radius = 86 if portrait else 107
    paper = ss(t, 12.865, 13.185)
    if paper < 1:
        current(t, portrait, include_play=False)
        dot(0, 0, mix(radius, 1110, paper), "FFF9F5")
    else:
        g.bg("FFF9F5")
    z = geo(2.16 if portrait else 3.25, 1, ease(t, 14.42, 15.31, 2.14))
    open_ = sp(t, 13.27, 2, 0.83)
    step = 187
    z *= 1 + 0.065 * ss(t, 15.56, 16.1)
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
        if t < 14.97:
            k = sp(t, 12.865, 2, 1.07)
            p = ss(t, 13.245, 13.485)
            reveal = ss(t, 13.414, 13.645)
            d = bell(t, 13.59, 0.072)
            fit = ss(t, 14.685, 14.97)
            primary = roles(3, False)[3]
            h = mix(mix(2 * radius / z, 162, k), 54 * 342 / 340, fit)
            w = mix(mix(h, 431, open_) * (1 - 0.045 * d), 342, fit)
            # Split off the trailing menu without superimposing two labels.
            ratio = 342 / 340
            split = ss(fit, 0.28, 1)
            outer = h / 2
            inner = mix(min(38, outer), 7 * ratio, split)
            right = mix(outer, inner, p)
            fill = tone(CYAN, primary, fit)
            fg = INK if fit < 0.51 else WHITE
            with tr(-28 * ratio * split, 0):
                block(
                    0,
                    0,
                    w - 56 * ratio * split,
                    h,
                    fill,
                    [mix(right, outer, split), right, right, mix(right, outer, split)],
                )
                icon_x = -(g.tw("启动 Roblox", 17, 730, -0.023) + 54 * 0.19) * ratio / 2
                ms(
                    "play_arrow",
                    mix(-142, icon_x, fit) * p,
                    0,
                    mix(mix((78 if portrait else 106) / z, 64, k), 21.6 * ratio, fit),
                    fg,
                )
                if reveal > 0:
                    with g.clip(-89, -60, 286 * reveal, 120):
                        text(
                            "启动 Roblox",
                            mix(35, 54 * 0.295 * ratio, fit),
                            0,
                            mix(49, 17 * ratio, fit),
                            fg,
                            730,
                            k=-0.023,
                        )
            if split > 0:
                with tr(w / 2 - 26.5 * ratio * split, 0, split * ratio):
                    block(0, 0, 53, 54, fill, [7, 27, 27, 7])
                    ms("keyboard_arrow_down", -1, 0, 19, fg)
            pulse(12, 0, 107, t, 13.6, INK)

    # The play button is the anchor: its centre becomes the launch group on the phone.
    if 14.97 <= t < 15.59:
        q = ease(t, 14.97, 15.59, 1.67)
        size = mix(434 * z, 626 if portrait else 435, q)
        cy = (1 - q) * size * 161 / 434
        with rmask(
            0,
            0,
            mix(342 * z, size + 8, q),
            mix(54 * z, size * 2.046 + 8, q),
            mix(27 * z, size * 0.14, q),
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



SCENE_EDGES = (4.12, 6.833, 8.68, 12.865, 15.59, 16.10, 22.235, 24.20, 28.18, 29.57, 31.965, 35.2)
HANDOFF_EDGES = (22.235, 24.20, 31.965, 35.2)
HANDOFF = 0.18


def scene_index(t):
    for i, edge in enumerate(SCENE_EDGES):
        if t < edge:
            return i
    return len(SCENE_EDGES)


def scene(t, portrait, index=None):
    """Render one authored beat while preserving its live motion."""
    i = scene_index(t) if index is None else index
    if i == 0:
        intro(t, portrait)
    elif i == 1:
        components(t, portrait)
    elif i == 2:
        g.bg(NIGHT)
        track_stack(t, portrait)
    elif i == 3:
        current(t, portrait)
    elif i == 4:
        action_wall(t, portrait)
    elif i == 5:
        demo(t, portrait)
    else:
        second_half(t, portrait)


def draw(t, portrait):
    """Live-action dissolves ease scene cuts without stopping either motion."""
    i = scene_index(t)
    edge = next((x for x in HANDOFF_EDGES if abs(t - x) < HANDOFF / 2), None)
    if edge is None:
        scene(t, portrait, i)
        return

    progress = ss(t, edge - HANDOFF / 2, edge + HANDOFF / 2)
    outgoing = scene_index(edge - 1 / FPS)
    incoming = scene_index(edge + 1 / FPS)
    scene(t, portrait, outgoing)
    with g.fade(progress):
        scene(t, portrait, incoming)
