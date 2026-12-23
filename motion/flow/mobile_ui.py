"""Phone artwork in a 412 x 866 dp coordinate system. All text and shapes remain paths."""

import json
import re
from functools import cache
from math import sin

import drawing as g
from drawing import (
    block,
    box,
    dot,
    mask,
    mix,
    ms,
    path,
    rmask,
    shape,
    text,
    tone,
    tr,
)

WHITE = "FFFFFF"
PAPER = "F4FBFF"
INK = "042F39"
NIGHT = "090D19"
CYAN = "76E6FA"
TEAL = "00687B"
PLUM = "35184E"
PINK = "FFA9BF"
ROSE = "F479A5"
VIO = "C5AEFF"
LIME = "C3F493"
APRICOT = "FFB37F"
ORCHID = "EDDBFF"
SKY = "B2D9FF"
CORAL = "FF826D"
PERIOD = json.loads((g.ART / "time.json").read_text("utf8"))
SCHEMES = [(0, 1), (1, 1), (2, 1), (3, 0), (4, 0), (5, 0)]


@cache
def colors(hour):
    return PERIOD[hour]["colors"][SCHEMES[hour][1]][2]


@cache
def logo_swatches(dark):
    svg = (g.ART / ("dark.svg" if dark else "light.svg")).read_text("utf8")
    return re.findall(r'fill="(#[a-fA-F0-9]{6})"', svg)


def mark(x, y, d, dark=False, split=0, turn=0, scheme=None):
    if d < 0.1:
        return
    pal = scheme or logo_swatches(dark)
    with tr(x, y, d / 512, 14 + turn):
        for i, (side, rad) in enumerate(((396, 108), (332, 90))):
            with tr(r=(1 - 2 * i) * split * 0.22):
                for angle in (0, 45):
                    with tr(r=angle):
                        box(0, 0, side, side, pal[i], rad)
        with tr(z=0.96):
            for i in (0, 1):
                with tr(r=i * 180):
                    with tr(0.62 * split, -split):
                        path(g.band, pal[2 + i * 2])
                        with mask(g.band):
                            path(g.crest, pal[3 + i * 2])


def pulse(x, y, d, t, hit, fg):
    p = g.u(t, hit - 0.04, hit + 0.29)
    if 0 < p < 1:
        dot(x, y, d * (0.12 + 0.65 * (1 - (1 - p) ** 3)), fg, 0.25 * (1 - p))
        dot(
            x,
            y,
            d * (0.18 + 0.65 * (1 - (1 - p) ** 3)),
            fg,
            0.9 * (1 - p),
            max(0.1, d * (1 - p) * 0.057),
        )


def pill(x, y, w, h, caption, icon, fill, fg, sz=None, r=None, weight=660):
    if w < 1:
        return
    block(x, y, w, h, fill, h / 2 if r is None else r)
    font = sz or h * 0.37
    d = h * 0.4 if icon else 0
    dx = (d + h * 0.19) if icon and caption else 0
    if icon:
        ms(
            icon,
            x - (g.tw(caption, font, weight, -0.023) + h * 0.19) / 2 if caption else x,
            y,
            d,
            fg,
        )
    if caption:
        text(caption, x + dx / 2, y, font, fg, weight, k=-0.023)


def launch(x, y, w, p=1, fill=TEAL, fg=WHITE, down=0):
    with tr(x, y, w / 340):
        outer = 27 - 9 * down
        inner = 27 - 20 * p
        cx = -28 * p
        with tr(cx, 0, 1 - 0.036 * down):
            pill(
                0,
                0,
                284,
                54,
                "启动 Roblox",
                "play_arrow",
                fill,
                fg,
                17,
                [outer, inner, inner, outer],
                730,
            )
        if p > 0.01:
            with tr(116 + 27.5 * p, 0, p):
                block(0, 0, 53, 54, fill, [7, 27, 27, 7])
                ms("keyboard_arrow_down", -1, 0, 19, fg, 180 * down)


def slider(x, y, w, h, v, fill, track, amp=0, phase=0, stops=False, join=0):
    # The two tracks meet either side of the vertical touch thumb, not underneath it.
    x0 = x - w / 2
    x1 = x + w / 2
    tx = x0 + w * v
    gap = h * 0.62 * (1 - join)
    if amp > 0:
        p = g.sk.Path()
        n = 110
        for i in range(n + 1):
            q = i / n
            xx = mix(x0 + h * 0.5, tx - gap - h * 0.5, q)
            yy = y + amp * sin(phase + q * w * v / h * 1.26) * min(
                1, q * 18, 18 * (1 - q)
            )
            (p.lineTo if i else p.moveTo)(xx, yy)
        path(p, fill, 1, h)
    else:
        block(
            (x0 + tx - gap) / 2,
            y,
            tx - gap - x0,
            h,
            fill,
            [h / 2, h * 0.17, h * 0.17, h / 2],
        )
    block(
        (x1 + tx + gap) / 2,
        y,
        x1 - tx - gap,
        h,
        track,
        [h * 0.17, h / 2, h / 2, h * 0.17],
    )
    # The FPS thumb becomes the control point on the next shot's graph.
    tw = mix(h * 0.3, 58, join)
    box(tx, y, tw, mix(h * 2.45, 58, join), fill, tw / 2)
    for i in range(25 if stops else 1):
        xx = mix(x0 + h * 0.52, x1 - h * 0.52, i / 24 if stops else 1)
        if abs(xx - tx) > gap:
            dot(xx, y, h * 0.108 * (1 - join), track if xx < tx else fill)


def group(x, y, w, h, labels, weights, pri, fg, low, ink):
    gap = h * 0.047
    cell = (w - gap * (len(labels) - 1)) / len(labels)
    xx = x - w / 2
    for i, (title, q) in enumerate(zip(labels, weights)):
        q = g.sat(q)
        width = cell + (q - sum(weights) / len(labels)) * cell * 0.18
        edge = h / 2
        inner = mix(h * 0.135, edge, q)
        l = inner if i else edge
        r = inner if i < len(labels) - 1 else edge
        cx = xx + width / 2
        col = tone(ink, fg, q)
        block(cx, y, width, h, tone(low, pri, q), [l, r, r, l])
        text(title, cx + q * h * 0.205, y, h * 0.355, col, 665)
        if q > 0.05:
            ms(
                "check",
                cx - g.tw(title, h * 0.355, 665) / 2 - h * 0.117,
                y,
                h * 0.305 * q,
                col,
            )
        xx += width + gap


@cache
def roles(hour, dark):
    p = colors(hour)
    b = colors((hour + 2) % 6)
    a = colors((hour + 4) % 6)
    if dark:
        return (
            "10121D",
            tone("151620", p[1], 0.4),
            tone("181923", p[2], 0.47),
            p[7],
            p[0],
            p[10],
            p[8],
            [p[2], b[1], a[2], tone(p[1], "32333D", 0.74)],
        )
    return (
        p[10],
        tone(p[9], "FFFFFF", 0.2),
        p[8],
        p[3],
        WHITE,
        p[0],
        p[2],
        [p[7], b[8], a[7], tone(p[8], "ECE5EF", 0.4)],
    )


def mix_roles(before, after, p):
    if p <= 0:
        return before
    if p >= 1:
        return after
    return tuple(tone(a, b, p) for a, b in zip(before[:-1], after[:-1])) + (
        [tone(a, b, p) for a, b in zip(before[-1], after[-1])],
    )


def navbar(page, pal, indicator):
    surface, low, high, pri, fg, ink, muted, tiles = pal
    box(206, 816, 412, 100, low)
    box(41.2 + 82.4 * indicator, 791, 59, 32, tiles[1], 16)
    for i, (name, ic) in enumerate(
        zip(
            ("概览", "引擎", "Flags", "Mods", "外观"),
            ("grid_view", "tune", "flag", "extension", "palette"),
        )
    ):
        x = 41.2 + 82.4 * i
        ms(ic, x, 791, 20, ink if page == i else muted)
        text(name, x, 820, 12, ink, 720 if page == i else 540)
    box(206, 855, 119, 4.5, ink, 2.3, 0.79)


def topbar(page, pal, clock, dark):
    surface, low, high, pri, fg, ink, muted, tiles = pal
    text(clock, 32, 21, 13, ink, 680, "l")
    ms("wifi", 334, 21, 15, ink)
    ms("signal_cellular_alt", 353, 21, 14, ink)
    box(372, 21, 8, 14, ink, 1.5)
    box(372, 14, 4, 3, ink, 1)
    dot(206, 20, 8, NIGHT)
    mark(31, 73, 34, dark)
    text(["概览", "引擎", "Flags", "Mods", "外观"][page], 56, 73, 22, ink, 760, "l")
    box(269, 73, 80, 29, tiles[1], 15)
    dot(244, 73, 3.2, pri)
    text("国际版", 276, 73, 12, ink, 630)
    ms("light_mode" if dark else "dark_mode", 338, 73, 20, muted)
    ms("code", 379, 73, 20, muted)


def home(pal, down=0):
    surface, low, high, pri, fg, ink, muted, tiles = pal
    box(206, 214, 380, 204, high, 28)
    pill(82, 144, 96, 28, "国际版", "sports_esports", tiles[1], ink, 12)
    pill(186, 144, 94, 28, "基础模式", None, low, muted, 12)
    text("Roblox（国际版）", 35, 193, 26, ink, 790, "l")
    text("默认帧率  ·  自动选择  ·  0 项 Flags", 36, 226, 13, muted, 540, "l", 0)
    launch(206, 272, 342, 1, pri, fg, down)
    for i, (label, value, hint, ico, s) in enumerate(
        [
            ("帧率上限", "默认", "默认均衡", "speed", "12-sided-cookie"),
            ("FastFlags", "0 项", "默认方案", "tune", "4-leaf-clover"),
            ("Mods & 字体", "0 启用", "游戏默认字体", "extension", "sunny"),
            ("权限助手", "基础模式", "点击配置", "settings", "arch"),
        ]
    ):
        x = 108 + 196 * (i % 2)
        y = 394 + 132 * (i // 2)
        box(x, y, 184, 120, tiles[i], 24)
        shape(s, x + 59, y - 28, 36, ink, 10 if i == 0 else 0)
        ms(ico, x + 59, y - 28, 17, tiles[i])
        text(label, x - 76, y - 30, 13, ink, 620, "l")
        text(value, x - 76, y + 10, 21, ink, 760, "l")
        text(hint, x - 76, y + 37, 12, ink, 510, "l")
    box(206, 641, 380, 78, low, 23)
    ms("widgets", 50, 640, 26, pri)
    text("游戏悬浮叠加层", 78, 631, 16, ink, 705, "l")
    text("点击配置", 78, 655, 12, muted, 550, "l")
    box(352, 641, 48, 29, high, 15)
    dot(342, 641, 9, muted)
    box(206, 750, 380, 108, low, 23)
    text("快速直连体验", 35, 727, 16, ink, 705, "l")
    text("输入 Place ID 或游戏链接", 35, 751, 12, muted, 530, "l")


def presets(pal, v):
    surface, low, high, pri, fg, ink, muted, tiles = pal
    text("一键性能预设", 24, 135, 20, ink, 750, "l")
    for i, (label, val, ico) in enumerate(
        [
            ("默认均衡", "原生画质", "tune"),
            ("省电流畅", "60 FPS", "light_mode"),
            ("高帧竞技", "120 FPS", "speed"),
            ("高清画质", "Future 光照", "auto_awesome"),
        ]
    ):
        x = 108 + 196 * (i % 2)
        y = 224 + 140 * (i // 2)
        q = g.sat([0, 1 - v, v, 0][i])
        back = tone(low, tiles[0], q)
        block(x, y, 184, 129, back, mix(24, 34, q))
        ms(ico, x - 57, y - 32, 24, pri)
        ms("check_circle", x + 59, y - 32, 22 * q, pri)
        text(label, x - 72, y + 7, 17, ink, 740, "l")
        text(val, x - 72, y + 36, 14, muted, 600, "l")
    text("帧率与高刷控制", 24, 470, 20, ink, 745, "l")
    box(206, 588, 380, 176, low, 25)
    text("目标帧率上限", 35, 540, 16, ink, 690, "l")
    text(f"{round(6 + v * 6) * 10} FPS", 377, 540, 25, pri, 755, "r")
    slider(206, 586, 332, 15, 0.25 + 0.25 * v, pri, high, stops=True)
    for j, n in enumerate(("默认", "60", "90", "120", "144", "240")):
        q = 1 - v if j == 1 else v if j == 3 else 0
        pill(61 + 58 * j, 637, 53, 34, n, None, tone(surface, tiles[1], q), ink, 13, 11)
    dock(pal)


def dock(pal, y=721):
    surface, low, high, pri, fg, ink, muted, tiles = pal
    box(206, y, 347, 67, high, 34)
    ms("restart_alt", 66, y, 24, muted)
    pill(144, y, 98, 48, "保存", "save", tiles[1], ink, 15)
    pill(282, y, 167, 49, "保存并启动", "play_arrow", pri, fg, 15)


def flags(pal, p):
    surface, low, high, pri, fg, ink, muted, tiles = pal
    box(206, 171, 380, 112, tiles[1], 24)
    text("尚未连接特权助手", 35, 146, 17, ink, 715, "l")
    text("本地可编辑，写入需连接助手", 35, 177, 13, ink, 500, "l")
    text("配置助手", 35, 205, 13, muted, 700, "l")
    text("配置方案", 26, 263, 19, ink, 750, "l")
    pill(90, 311, 136, 39, "默认方案", "check", high, ink, 14, 12)
    pill(230, 311, 118, 39, "自定义", None, low, ink, 14, 12)
    pill(124, 371, 212, 50, "JSON 编辑", "code", tiles[1], ink, 15, 16)
    pill(318, 371, 150, 50, "导入 JSON", "download", low, ink, 15, 16)
    text("快捷 Allowlist 预设", 26, 438, 19, ink, 745, "l")
    for i, name in enumerate(["优先 Vulkan", "关闭抗锯齿", "简化草地", "纯净灰天"]):
        q = g.sat([1, p, 0, 0][i])
        x = 113 + 187 * (i % 2)
        y = 489 + 58 * (i // 2)
        box(x, y, 178, 50, tone(low, tiles[1], q), 25)
        text(name, x + 11 * q, y, 15, ink, 620)
        ms("check", x - 49, y, 16 * q, ink)
    text("Flag 列表", 26, 612, 19, ink, 730, "l")
    pill(
        206, 657, 373, 49, "搜索 Flag 键名、值或说明", "search", low, muted, 14, 19, 530
    )
    dock(pal)


def appearance(pal, hour):
    surface, low, high, pri, fg, ink, muted, tiles = pal
    text("莫奈动态取色", 24, 133, 20, ink, 760, "l")
    group(206, 190, 377, 49, ["壁纸", "时段", "固定"], [0, 1, 0], pri, fg, high, ink)
    box(206, 338, 380, 207, low, 27)
    shape(PERIOD[hour]["shape"], 80, 304, 79, tiles[0])
    ms("palette", 80, 304, 37, ink)
    text("当前时段 · " + PERIOD[hour]["name"], 146, 276, 14, muted, 640, "l")
    seed = PERIOD[hour]["colors"][SCHEMES[hour][1]]
    text(seed[0], 146, 308, 25, ink, 760, "l")
    text(seed[1], 146, 337, 13, muted, 520, "l", kind="jetbrainsmono")
    pill(117, 394, 165, 50, "再抽一枚", "shuffle", pri, fg, 15, 16)
    pill(294, 394, 166, 50, "用作固定色", None, high, ink, 15, 16)
    text("深浅色模式", 24, 483, 17, ink, 705, "l")
    group(
        206, 534, 377, 47, ["跟随系统", "深色", "浅色"], [1, 0, 0], pri, fg, high, ink
    )
    text("色板风格", 24, 607, 17, ink, 705, "l")
    pill(96, 652, 155, 40, "Expressive", "check", tiles[1], ink, 14)
    pill(241, 652, 119, 40, "Tonal Spot", None, low, ink, 14)
    pill(353, 652, 95, 40, "Vibrant", None, low, ink, 14)
    text("弹性动效", 24, 719, 16, ink, 685, "l")
    box(355, 719, 51, 32, pri, 16)
    dot(365, 719, 12, fg)


def mods(pal, v):
    surface, low, high, pri, fg, ink, muted, tiles = pal
    box(206, 164, 380, 98, tiles[1], 25)
    text("应用 Mods 与字体需要 Root 权限", 34, 145, 17, ink, 745, "l")
    text("可先导入和管理本地资源包与字体预设", 34, 179, 14, ink, 535, "l")
    group(206, 253, 380, 50, ["发现社区", "已安装与字体"], [0, 1], pri, fg, high, ink)
    text("本地 Mod 包", 24, 319, 20, ink, 750, "l")
    pill(321, 319, 138, 41, "导入压缩包", "folder_open", high, ink, 14, 15)
    box(206, 387, 380, 67, low, 22)
    ms("extension", 49, 387, 23, pri)
    text("暂未安装本地 Mod", 80, 387, 15, muted, 600, "l")
    text("游戏字体", 24, 464, 20, ink, 750, "l")
    names = ["Inter", "思源黑体", "JetBrains Mono"]
    fonts = ["inter", "notosanssc", "jetbrainsmono"]
    chosen = min(2, round(v * 2))
    box(206, 545, 380, 107, tiles[0], 25)
    text("Flowstrap 123", 206, 544, 34, ink, 690, kind=fonts[chosen])
    for i, name in enumerate(names):
        w = [79, 110, 171][i]
        x = [56, 157, 304][i]
        pill(
            x,
            642,
            w,
            45,
            name,
            "check" if i == chosen else None,
            pri if i == chosen else low,
            fg if i == chosen else ink,
            14,
            18,
        )
    dock(pal)


def page_content(page, pal, hour, v, press):
    if page == 0:
        home(pal, press)
    elif page == 1:
        presets(pal, v)
    elif page == 2:
        flags(pal, v)
    elif page == 3:
        mods(pal, v)
    elif page == 4:
        appearance(pal, hour)


def phone(
    x,
    y,
    width,
    hour=3,
    page=0,
    angle=0,
    dark=None,
    v=1,
    press=0,
    touch=None,
    previous=None,
    progress=1,
):
    """Keep a single physical shell, status bar and moving navigation indicator.

    previous is (hour, page, dark). A colour change without a page change
    reuses the same content; a navigation tap swaps only the clipped body.
    """
    if dark is None:
        dark = hour in (0, 5)
    pal = roles(hour, dark)
    old_hour, old_page, old_dark = previous or (hour, page, dark)
    if previous and progress < 1:
        pal = mix_roles(roles(old_hour, old_dark), pal, progress)
    nav = page if progress >= 0.5 else old_page
    clock = hour if progress >= 0.5 or old_page == page else old_hour
    rim = tone("182132", "363448", mix(old_dark, dark, progress))
    with tr(x, y, width / 434, angle):
        box(0, 0, 434, 888, rim, 65)
        with tr(-206, -433):
            with rmask(206, 433, 412, 866, 55):
                box(206, 433, 414, 868, pal[0])
                topbar(
                    nav,
                    pal,
                    f"{PERIOD[clock]['start'] + 1:02d}:08",
                    dark if progress >= 0.5 else old_dark,
                )
                if old_page != page and progress < 1:
                    # Short shared-axis fade-through: text never scrolls over the chrome.
                    with g.clip(0, 102, 412, 664):
                        if progress < 0.55:
                            with (
                                tr(0, -36 * progress),
                                g.fade(1 - g.ss(progress, 0.08, 0.55)),
                            ):
                                page_content(old_page, pal, old_hour, 1, 0)
                        if progress > 0.39:
                            with (
                                tr(0, 42 * (1 - progress)),
                                g.fade(g.ss(progress, 0.39, 0.92)),
                            ):
                                page_content(page, pal, hour, v, press)
                else:
                    page_content(page, pal, hour, v, press)
                navbar(nav, pal, mix(old_page, page, progress))
                if touch is not None:
                    pulse(*touch, pal[3])
