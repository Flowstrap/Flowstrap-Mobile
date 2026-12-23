"""Vector drawing, optical text layout and shape morphs from the desktop Flowstrap films."""

import json
import math
import re
from contextlib import contextmanager
from functools import cache, lru_cache
from math import cos, exp, pi, sin, sqrt
from pathlib import Path

import numpy as np
import skia as sk
from fontTools.pens.basePen import BasePen
from fontTools.svgLib.path import parse_path

ART = Path(__file__).resolve().parent / "assets"
T = 2 * pi

c = None


@contextmanager
def canvas(can):
    global c
    old = c
    c = can
    try:
        yield can
    finally:
        c = old


@contextmanager
def tr(x=0, y=0, z=1, r=0, sy=None):
    c.save()
    c.translate(x, y)
    if r:
        c.rotate(r)
    if sy == None:
        sy = z
    if z != 1 or sy != 1:
        c.scale(z, sy)
    try:
        yield
    finally:
        c.restore()


@contextmanager
def clip(x, y, w, h, rad=0):
    c.save()
    if rad:
        c.clipRRect(sk.RRect.MakeRectXY(xywh(x, y, w, h), rad, rad), True)
    else:
        c.clipRect(xywh(x, y, w, h), True)
    try:
        yield
    finally:
        c.restore()


@contextmanager
def mask(p):
    c.save()
    c.clipPath(p, True)
    try:
        yield
    finally:
        c.restore()


@contextmanager
def fade(op):
    if op >= 0.9999:
        yield
        return
    c.saveLayerAlpha(None, round(255 * sat(op)))
    try:
        yield
    finally:
        c.restore()


def sat(t):
    return min(1.0, max(0.0, t))


def u(t, a=0, b=1):
    return sat((t - a) / (b - a))


def ss(t, a=0, b=1):
    t = u(t, a, b)
    return t * t * (3 - 2 * t)


def ease(t, a=0, b=1, k=3):
    t = u(t, a, b)
    return t**k / (t**k + (1 - t) ** k)


def out(t, a=0, b=1, k=3):
    return 1 - (1 - u(t, a, b)) ** k


def inn(t, a=0, b=1, k=3):
    return u(t, a, b) ** k


def mix(a, b, x):
    return a + (b - a) * x


def geo(a, b, x):
    return a * (b / a) ** x


def bell(t, a, w):
    return math.exp(-(((t - a) / w) ** 2))


@cache
def hexint(h):
    return int(h.lstrip("#"), 16) if isinstance(h, str) else int(h)


def col(h, a=1):
    return (hexint(h) & 0xFFFFFF) + (round(sat(a) * 255) << 24)


def tone(a, b, t):
    x, y = hexint(a), hexint(b)
    t = sat(t)
    return sum(round(mix(x >> i & 255, y >> i & 255, t)) << i for i in [0, 8, 16])


@lru_cache(1024)
def paint_i(co, width=0):
    p = sk.Paint(Color=co, AntiAlias=True)
    if width:
        p.setStyle(sk.Paint.kStroke_Style)
        p.setStrokeWidth(width)
        p.setStrokeJoin(sk.Paint.kRound_Join)
        p.setStrokeCap(sk.Paint.kRound_Cap)
    return p


def pen(h, a=1, w=0):
    return paint_i(col(h, a), w)


xywh = sk.Rect.MakeXYWH


def bg(h):
    c.drawColor(col(h))


def path(p, h, a=1, lw=0):
    c.drawPath(p, pen(h, a, lw))


def rect(x, y, w, h, f, r=0, a=1, sw=0):
    if w <= 0 or h <= 0 or a <= 0:
        return
    if r > 0:
        c.drawRoundRect(xywh(x, y, w, h), r, r, pen(f, a, sw))
    else:
        c.drawRect(xywh(x, y, w, h), pen(f, a, sw))


def box(x, y, w, h, f, r=0, a=1, sw=0):
    rect(x - w / 2, y - h / 2, w, h, f, r, a, sw)


def dot(x, y, r, f, a=1, sw=0):
    if r > 0 and a > 0:
        c.drawCircle(x, y, r, pen(f, a, sw))


def line(x, y, xx, yy, f, lw=4, a=1):
    c.drawLine(x, y, xx, yy, pen(f, a, lw))


def arc(x, y, r, st, sw, f, width=4, a=1):
    c.drawArc(xywh(x - r, y - r, 2 * r, 2 * r), st, sw, False, pen(f, a, width))


class Pen(BasePen):
    def __init__(self):
        super().__init__(None)
        self.p = sk.Path()

    def _moveTo(self, pt):
        self.p.moveTo(*pt)

    def _lineTo(self, pt):
        self.p.lineTo(*pt)

    def _curveToOne(self, a, b, d):
        self.p.cubicTo(*a, *b, *d)

    def _qCurveToOne(self, a, b):
        self.p.quadTo(*a, *b)

    def _closePath(self):
        self.p.close()


@cache
def svgpath(d):
    p = Pen()
    parse_path(" ".join(d.split()), p)
    return p.p


def sv(d, f, a=1, lw=0):
    path(svgpath(d), f, a, lw)


@cache
def fontfile(kind):
    return sk.Typeface.MakeFromFile(str(ART / f"{kind}.ttf"))


@lru_cache(64)
def font(kind, w):
    ft = fontfile(kind)
    v = sk.FontArguments.VariationPosition
    kv = [v.Coordinate(0x77676874, w)]
    if kind == "inter":
        kv += [v.Coordinate(0x6F70737A, 26)]
    coords = v.Coordinates(kv)
    ft = ft.makeClone(sk.FontArguments().setVariationDesignPosition(v(coords)))
    f = sk.Font(ft, 1000)
    f.setLinearMetrics(True)
    f.setSubpixel(True)
    f.setHinting(sk.FontHinting.kNone)
    return f


@lru_cache(4096)
def glyph(ch, w=700, kind="inter"):
    if ord(ch) > 255 and ch not in "…·—“”’←→×":
        kind = "notosanssc"
    f = font(kind, w)
    g = f.unicharToGlyph(ord(ch))
    if not g:
        raise ValueError(f"Missing glyph {ch} in {kind}")
    return f.getPath(g), f.getWidths([g])[0]


@lru_cache(1900)
def run(txt, w=700, kern=0, kind="inter"):
    x = 0
    p = sk.Path()
    for ch in txt:
        g, adv = glyph(ch, w, kind)
        if g:
            p.addPath(g, x, 0)
        x += adv + kern * 1000
    b = p.computeTightBounds()
    return p, x - kern * 1000, b


def tw(txt, size=100, w=700, k=-0.02, kind="inter"):
    return run(str(txt), w, k, kind)[1] * size / 1000


def text(
    txt, x, y, size, f, w=700, align="c", k=-0.02, a=1, kind="inter", base=False, sw=0
):
    if size <= 0 or a <= 0.001:
        return
    p, adv, b = run(str(txt), w, k, kind)
    s = size / 1000
    x -= s * (
        {
            "c": (b.left() + b.right()) * 0.5,
            "l": b.left(),
            "r": b.right(),
            "o": adv * 0.5,
        }.get(align, 0)
    )
    if not base:
        y -= s * (b.top() + b.bottom()) * 0.5
    with tr(x, y, s):
        path(p, f, a, sw / s)


source = (ART / "light.svg").read_text(encoding="utf8")
band, crest = [
    svgpath(d) for d in re.findall(r'<path id="flow-\w+" d="([^"]+)"', source)
]

shape_curves = json.loads((ART / "shapes.json").read_text("utf8"))
symbols = json.loads((ART / "symbol.json").read_text("utf8"))
symfont = sk.Font(sk.Typeface.MakeFromFile(str(ART / "rounded.ttf")), 1000)


@cache
def symglyph(s):
    code = symbols[s]
    gl = symfont.unicharToGlyph(code)
    if not gl:
        code = {
            "flag": 0xE153,
            "mic": 0xE029,
            "star": 0xE838,
            "movie": 0xE02C,
            "check_circle": 0xE86C,
            "schedule": 0xE8B5,
            "view_in_ar": 0xE9FE,
        }[s]
        gl = symfont.unicharToGlyph(code)
    assert gl, (s, code)
    p = sk.Simplify(symfont.getPath(gl))
    bb = p.computeTightBounds()
    return p, bb.centerX(), bb.centerY(), max(bb.width(), bb.height())


def ms(symbol, x, y, d, color, r=0, a=1):
    if d < 0.05 or a < 0.001:
        return
    p, bx, by, dd = symglyph(symbol)
    with tr(x, y, d / dd, r):
        c.translate(-bx, -by)
        # Filled symbols can include coincident contour edges. Close their hairline gaps at macro scale.
        if symbol in ("play_arrow", "schedule", "speed", "extension", "flag"):
            path(p, color, a, 4.8)
        path(p, color, a)


@cache
def scurve(n):
    p = svgpath(shape_curves[n])
    b = p.computeTightBounds()
    x, y = b.centerX(), b.centerY()
    l = max(b.width(), b.height())
    s = sk.Path()
    p.transform(sk.Matrix.MakeAll(1 / l, 0, -x / l, 0, 1 / l, -y / l, 0, 0, 1), s)
    return s


@cache
def pts(n):
    p = svgpath(shape_curves[n])
    b = p.computeTightBounds()
    pm = sk.PathMeasure(p, True, 8)
    cnt = 384
    ps = np.array(
        [tuple(pm.getPosTan(pm.getLength() * i / cnt)[0]) for i in range(cnt)]
    )
    ps = (ps - [b.centerX(), b.centerY()]) / max(b.width(), b.height())
    ang = np.arctan2(ps[:, 1], ps[:, 0])
    if np.unwrap(ang)[-1] < ang[0]:
        ps = ps[::-1]
        ang = ang[::-1]
    return np.roll(ps, -np.abs(ang + pi / 2).argmin(), axis=0)


@cache
def pair(n, m):
    a = pts(n)
    b = pts(m)
    best = min(range(-37, 38), key=lambda i: np.sum((a - np.roll(b, i, axis=0)) ** 2))
    return a, np.roll(b, best, axis=0)


@lru_cache(maxsize=1024)
def morph(n, m="", p=0):
    if p <= 0 or n == m or not m:
        return scurve(n)
    if p >= 1:
        return scurve(m)
    a, b = pair(n, m)
    arr = (a + (b - a) * p).tolist()
    return sk.Path().addPoly([sk.Point(*x) for x in arr], True)


def shape(n, x, y, d, color, r=0, m="", p=0, alpha=1):
    if d <= 0:
        return
    with tr(x, y, d, r):
        path(morph(n, m, round(p, 4)), color, alpha)


@contextmanager
def shaped(n, x, y, d, r=0, m="", p=0):
    a = math.radians(r)
    z = d * cos(a)
    w = d * sin(a)
    mat = sk.Matrix.MakeAll(z, -w, x, w, z, y, 0, 0, 1)
    target = sk.Path()
    morph(n, m, round(p, 4)).transform(mat, target)
    with mask(target):
        yield


def rounds(x, y, w, h, rs):
    if type(rs) in (int, float):
        rs = [rs] * 4
    r = sk.RRect()
    r.setRectRadii(xywh(x - w / 2, y - h / 2, w, h), [sk.Point(k, k) for k in rs])
    return r


def block(x, y, w, h, col, rs, alpha=1):
    if w > 0 and h > 0:
        c.drawRRect(rounds(x, y, w, h, rs), pen(col, alpha))


@contextmanager
def rmask(x, y, w, h, rs):
    c.save()
    c.clipRRect(rounds(x, y, w, h, rs), True)
    try:
        yield
    finally:
        c.restore()


# Same physical motion scheme as m3e-theme[motion=expressive]; colour uses critically damped effects.
phys = [
    (0.6, 800, 0.350),
    (0.8, 380, 0.50),
    (0.8, 200, 0.65),
    (1, 3800, 0.15),
    (1, 1600, 0.20),
    (1, 800, 0.30),
]


def sp(t, start=0, ty=1, speed=1):
    d, k, dt = phys[ty]
    x = (t - start) * speed
    if x <= 0:
        return 0
    if x >= dt * 1.4:
        return 1
    v = sqrt(k) * x
    if d == 1:
        return 1 - (1 + v) * exp(-v)
    v2 = v * sqrt(1 - d * d)
    return 1 - exp(-d * v) * (cos(v2) + d / sqrt(1 - d * d) * sin(v2))


def letters(
    s,
    x,
    y,
    sz,
    col,
    t,
    wt=620,
    k=-0.033,
    al="c",
    lag=0.05,
    way=1,
    delay=0.0,
    kind="inter",
    stretch=1,
):
    # a single optical baseline, individually sprung glyphs, and a shared aperture
    if t < delay:
        return
    p, adv, b = run(s, wt, k, kind)
    ssz = sz * 0.001
    ox = {"c": -b.centerX(), "l": -b.left(), "r": -b.right()}[al]
    with tr(x, y):
        with clip(-3500, -0.61 * sz, 7000, 1.22 * sz):
            for i, ch in enumerate(s):
                g, ad = glyph(ch, wt, kind)
                v = sp(t, delay + lag * i, 1, stretch)
                if g and v > 0:
                    with tr((ox + ad * 0.5) * ssz, (1 - v) * 1.25 * sz * way, ssz):
                        c.translate(-ad / 2, -b.centerY())
                        path(g, col)
                ox += ad + k * 1000
