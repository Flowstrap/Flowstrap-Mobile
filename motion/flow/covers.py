"""Standalone cover compositions for landscape and vertical viewing."""

import argparse
from pathlib import Path
from PIL import Image
import drawing as g
from drawing import shape, text, tr, ms
from mobile_ui import INK, TEAL, CYAN, VIO, PINK, LIME, mark, phone, pill
from proofs import frame, BUILD
from render import basename


def poster(_, vert):
    g.bg("EBFAFF")
    # The diagonally arranged front device is the point of focus in both layouts.
    if vert:
        shape("arch", -210, 539, 1260, CYAN, 36)
        shape("4-leaf-clover", 412, 553, 1112, VIO, -14)
        shape("sunny", 509, -97, 286, PINK, -4)
        shape("flower", -481, -142, 226, LIME, 24)
        phone(212, 409, 452, 0, 4, 12, True)
        phone(-111, 351, 521, 3, 0, -8, False)
        mark(-378, -791, 208)
        with tr(92, -797, 0.895):
            devices()
        text("Flowstrap", 0, -551, 196, INK, 830, k=-0.053)
        text("Mobile", 0, -353, 201, TEAL, 830, k=-0.053)
    else:
        shape("arch", 580, 18, 1190, CYAN, 50)
        shape("4-leaf-clover", 658, 66, 1007, VIO, -11)
        shape("sunny", 172, -404, 270, PINK, 5)
        phone(654, 7, 403, 0, 4, 12, True)
        phone(352, -6, 453, 3, 0, -9, False)
        mark(-756, -320, 252)
        text("Flowstrap", -854, -83, 205, INK, 828, "l", -0.056)
        text("Mobile", -851, 132, 215, TEAL, 831, "l", -0.056)
        with tr(-488, 361, 1.04):
            devices()
    x, y, d = (307, 710, 216) if vert else (782, 355, 175)
    shape("12-sided-cookie", x, y, d, INK, 13)
    ms("play_arrow", x + 5, y, d * 0.386, CYAN, 12)


def devices():
    pill(-207, 0, 272, 95, "Android", None, INK, CYAN, 47, [49, 15, 15, 49])
    pill(139, 0, 405, 95, "Roblox 启动器", None, "B1ECFF", INK, 49, [15, 49, 49, 15])


def save(out):
    out.mkdir(parents=True, exist_ok=True)
    for vert in (False, True):
        a = frame(0, vert, 2160, poster)
        im = Image.fromarray(a[:, :, 2::-1])
        im = im.resize((im.width // 2, im.height // 2), Image.Resampling.LANCZOS)
        path = out / (basename(vert) + "_Cover.jpg")
        im.save(path, quality=97, subsampling=0, optimize=True)
        print(path)


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--out", type=Path, default=BUILD)
    save(p.parse_args().out)
