"""Stream BGRA frames into one high-profile AVC file. No source picture is mapped."""

import argparse
import re
import subprocess
import time
from pathlib import Path

import av
import cv2
from film import FPS, FRAMES
from proofs import BUILD, frame

CODE = "Flowstrap_Mobile_M3E"
SOURCE = BUILD / "BV1VsJAzaENW.mp4"
# Short, symmetric shutter for fast sweeps. None crosses a cut or a theme switch.
MOVES = (
    (0.73, 1.36),
    (2.48, 3.14),
    (4.15, 4.44),
    (6.36, 6.81),
    (8.42, 8.66),
    (10.24, 11.2),
    (12.32, 12.84),
    (12.88, 13.16),
    (14.47, 14.85),
    (15.02, 15.49),
    (16.02, 16.38),
    (22.43, 23.09),
    (23.34, 23.82),
    (24.32, 24.73),
    (26.08, 26.53),
    (27.35, 27.94),
    (28.26, 28.89),
    (32.01, 32.15),
    (32.46, 32.77),
    (33.59, 33.8),
    (34.2, 34.46),
    (34.91, 35.16),
    (35.26, 35.57),
)


def basename(vert):
    return CODE + ("_9x16" if vert else "_16x9")


def movie(folder, vert):
    return folder / (basename(vert) + "_1080p60.mp4")


def progress(status):
    print(status, flush=True)
    # The live production checklist is optional on other machines.
    todo = BUILD / "TODO.md"
    if todo.exists():
        old = todo.read_text("utf8")
        new = re.sub(r"\*\*当前：.*?\*\*", f"**当前：{status}**", old)
        if old != new:
            todo.write_text(new, "utf8")


def photograph(n, vert):
    t = n / FPS
    if any(start < t < stop for start, stop in MOVES):
        a = frame(t - 0.125 / FPS, vert)
        b = frame(t + 0.125 / FPS, vert)
        cv2.addWeighted(a, 0.5, b, 0.5, 0, a)
        return a
    return frame(t, vert)


def encode(dest, source, vert):
    dims = "1080x1920" if vert else "1920x1080"
    temp = dest.with_suffix(".partial.mp4")
    cmd = [
        "ffmpeg",
        "-hide_banner",
        "-loglevel",
        "error",
        "-y",
        "-threads",
        "1",
        "-f",
        "rawvideo",
        "-pixel_format",
        "bgra",
        "-video_size",
        dims,
        "-framerate",
        str(FPS),
        "-i",
        "pipe:0",
        "-i",
        str(source),
        "-map",
        "0:v:0",
        "-map",
        "1:a:0",
        "-map_metadata",
        "-1",
        "-map_chapters",
        "-1",
        "-filter_threads",
        "2",
        "-vf",
        "scale=out_color_matrix=bt709:out_range=tv:flags=accurate_rnd+full_chroma_int,format=yuv420p,setsar=1",
        "-c:v",
        "libx264",
        "-preset",
        "fast",
        "-threads",
        "5",
        "-crf",
        "14",
        "-g",
        "120",
        "-profile:v",
        "high",
        "-level",
        "4.2",
        "-colorspace",
        "bt709",
        "-color_primaries",
        "bt709",
        "-color_trc",
        "bt709",
        "-color_range",
        "tv",
        "-video_track_timescale",
        "60000",
        "-c:a",
        "copy",
        "-movflags",
        "+faststart",
        str(temp),
    ]
    start = time.monotonic()
    label = "竖屏" if vert else "横屏"
    with subprocess.Popen(cmd, stdin=subprocess.PIPE, bufsize=2**24) as proc:
        for n in range(FRAMES):
            if not n % 90:
                progress(
                    f"{label} {dims} 正在渲染：{n} / {FRAMES} 帧（{n / FRAMES:.0%}）。"
                )
            proc.stdin.write(photograph(n, vert))
        proc.stdin.close()
        if proc.wait():
            raise RuntimeError(f"Encoding error: {dest}")
    with av.open(str(temp)) as c:
        s = c.streams.video[0]
        if s.frames != FRAMES or s.average_rate != FPS or len(c.streams.audio) != 1:
            raise RuntimeError("Unexpected stream layout")
    temp.replace(dest)
    progress(f"{label}已编码 {FRAMES} 帧，用时 {time.monotonic() - start:.1f} 秒。")


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--source", type=Path, default=SOURCE)
    p.add_argument("--out", type=Path, default=BUILD)
    p.add_argument("--format", choices=["wide", "vertical", "both"], default="both")
    p.add_argument("--replace", action="store_true")
    args = p.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    cv2.setNumThreads(1)
    with av.open(str(args.source)) as src:
        a = src.streams.audio[0]
        if (
            a.name != "aac"
            or a.duration is None
            or abs(float(a.duration * a.time_base) - FRAMES / FPS) > 0.05
        ):
            p.error("Supply the 38.08 s AAC master (or MP4 with that soundtrack).")
    todo = {"wide": [False], "vertical": [True], "both": [False, True]}[args.format]
    for vert in todo:
        if movie(args.out, vert).exists() and not args.replace:
            p.error("Output exists. Check the path or specify --replace.")
    for vert in todo:
        encode(movie(args.out, vert), args.source, vert)
