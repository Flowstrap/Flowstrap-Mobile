"""Rasterise in a centred canvas; no part of the portrait film uses a crop of the widescreen output."""

import math
from pathlib import Path

import drawing as g
import numpy as np
from film import draw
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent
BUILD = ROOT / "build"
BUILD.mkdir(exist_ok=True)


def frame(t, portrait=False, side=1080, draw_fn=draw):
    w, h = (side, side * 16 // 9) if portrait else (side * 16 // 9, side)
    a = np.empty((h, w, 4), dtype="uint8")
    s = g.sk.Surface.MakeRasterDirect(g.sk.ImageInfo.MakeN32Premul(w, h), a)
    with g.canvas(s.getCanvas()) as c:
        c.translate(w / 2, h / 2)
        c.scale(side / 1080, side / 1080)
        draw_fn(t, portrait)
    return a


def board(ts, name, vert, side=216, draw_fn=draw):
    cols = 6 if vert else 4
    w, h = (side, side * 16 // 9) if vert else (side * 16 // 9, side)
    im = Image.new(
        "RGB", ((w + 4) * cols, (h + 4) * math.ceil(len(ts) / cols)), "#455161"
    )
    d = ImageDraw.Draw(im)
    for j, t in enumerate(ts):
        a = frame(t, vert, side * 2, draw_fn)
        x = j % cols * (w + 4)
        y = j // cols * (h + 4)
        im.paste(
            Image.fromarray(a[:, :, 2::-1]).resize((w, h), Image.Resampling.LANCZOS),
            (x, y),
        )
        d.rectangle((x, y + h - 17, x + 51, y + h), fill="black")
        d.text((x + 4, y + h - 15), f"{t:.2f}", fill="white")
    im.save(
        BUILD / (name + ("-V" if vert else "-H") + ".jpg"), quality=95, subsampling=0
    )


if __name__ == "__main__":
    import sys

    beats = {
        "A": [
            0,
            0.89,
            1.55,
            1.97,
            2.45,
            2.81,
            3.16,
            3.83,
            4.47,
            5.1,
            5.9,
            6.72,
            7.09,
            7.96,
            8.39,
            8.98,
            9.62,
            10.44,
            11.24,
            11.82,
            12.59,
            13.17,
            13.86,
            15.71,
        ],
        "B": [
            16.2,
            16.99,
            17.75,
            18.5,
            19.09,
            20.04,
            20.92,
            21.88,
            22.58,
            23.17,
            23.76,
            24.73,
            25.83,
            26.65,
            27.96,
            28.94,
            29.47,
            30.12,
            31.07,
            31.94,
            32.42,
            33.26,
            33.93,
            34.58,
            35.01,
            35.59,
            36.35,
            37.88,
        ],
    }
    for key in sys.argv[1:] or beats:
        for vert in (False, True):
            board(beats[key], key, vert)
