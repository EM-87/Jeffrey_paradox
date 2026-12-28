#!/usr/bin/env python3
"""film.py OUT.mp4 DIR CLIP...: what the bench filmed (bench.c, film:), four
times as large, with the console's buttons under it, lit while they are
held; from one clip to the next through black, as the program goes from a
card to another."""
import subprocess
import sys
import wave
from concurrent.futures import ThreadPoolExecutor

import numpy as np
from PIL import Image, ImageDraw, ImageFont

W, H, BY = 240, 160, 4
STRIP = 80
FADE = 10                            # frames, each way
FPS = "262144/4389"                  # 16,777,216 cycles, 280,896 a frame
RATE = 32768
ROBOTO = "/usr/share/fonts/truetype/roboto/unhinted/RobotoTTF/Roboto-%s.ttf"
GROUND, DIM, LIT, DARK = (8, 9, 14), (92, 100, 124), (0x97, 0xCB, 0xFF), (10, 20, 34)
A, B, SELECT, START, RIGHT, LEFT, UP, DOWN, R, L = (1 << i for i in range(10))


def strip(keys):
    """The buttons, where they are on the console."""
    k = 4
    im = Image.new("RGB", (W * BY * k, STRIP * k), GROUND)
    d = ImageDraw.Draw(im)

    def key(x, y, w, h, round_, name, on, size):
        box = [(x - w / 2) * k, (y - h / 2) * k, (x + w / 2) * k, (y + h / 2) * k]
        d.rounded_rectangle(box, round_ * k, fill=LIT if on else None, outline=LIT if on else DIM, width=2 * k)
        d.text((x * k, y * k), name, DARK if on else DIM, ImageFont.truetype(ROBOTO % "Medium", size * k), "mm")

    y = STRIP / 2
    key(62, y, 76, 32, 10, "L", keys & L, 19)
    key(W * BY - 62, y, 76, 32, 10, "R", keys & R, 19)
    # The cross.
    x, a, b = 212, 9, 27
    arms = {UP: (x - a, y - b, x + a, y - a), DOWN: (x - a, y + a, x + a, y + b),
            LEFT: (x - b, y - a, x - a, y + a), RIGHT: (x + a, y - a, x + b, y + a)}
    for bit, box in arms.items():
        if keys & bit:
            d.rectangle([v * k for v in box], fill=LIT)
    cross = [(-a, -b), (a, -b), (a, -a), (b, -a), (b, a), (a, a), (a, b), (-a, b), (-a, a), (-b, a), (-b, -a), (-a, -a)]
    pts = [((x + i) * k, (y + j) * k) for i, j in cross]
    d.line(pts + pts[:2], fill=DIM, width=2 * k, joint="curve")
    key(W * BY / 2 - 58, y, 98, 28, 14, "SELECT", keys & SELECT, 15)
    key(W * BY / 2 + 58, y, 98, 28, 14, "START", keys & START, 15)
    key(W * BY - 246, y + 8, 40, 40, 20, "B", keys & B, 19)
    key(W * BY - 194, y - 8, 40, 40, 20, "A", keys & A, 19)
    return np.asarray(im.resize((W * BY, STRIP), Image.LANCZOS))


def clip(folder, name, first, last):
    """Encoded by itself, for they are all at once; returns its sound."""
    frames = np.memmap(f"{folder}/{name}.rgb", np.uint8, "r").reshape(-1, H, W, 3)
    keys = np.fromfile(f"{folder}/{name}.keys", "<u2")
    n = len(frames)
    enc = subprocess.Popen(
        ["ffmpeg", "-loglevel", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{W * BY}x{H * BY + STRIP}", "-r", FPS,
         "-i", "-", "-vf", "scale=out_color_matrix=bt709:out_range=tv,format=yuv420p", "-c:v", "libx264", "-preset", "medium",
         "-crf", "17", "-tune", "animation", "-threads", "2", "-color_primaries", "bt709", "-color_trc", "iec61966-2-1", "-colorspace", "bt709",
         "-bsf:v", "h264_mp4toannexb", "-f", "mpegts", f"{folder}/{name}.ts"], stdin=subprocess.PIPE)
    strips = {}
    for i in range(n):
        k = int(keys[i])
        if k not in strips:
            strips[k] = strip(k)
        light = min(1.0, 1.0 if first else (i + 1) / FADE, 1.0 if last else (n - i) / FADE)
        f = frames[i]
        if light < 1:
            f = (f * light).astype(np.uint8)
        enc.stdin.write(f.repeat(BY, 0).repeat(BY, 1).tobytes())
        enc.stdin.write(strips[k].tobytes())
    enc.stdin.close()
    if enc.wait():
        sys.exit(f"{name}: not encoded")
    with wave.open(f"{folder}/{name}.wav") as w:
        sound = np.frombuffer(w.readframes(w.getnframes()), "<i2").astype(float)
    # As long as the picture, and in and out of silence.
    want = round(n * 280896 / 16777216 * RATE)
    sound = np.pad(sound, (0, max(0, want - len(sound))))[:want]
    ends = round(FADE * RATE / 60)
    slope = np.linspace(0, 1, ends)
    sound[:ends] *= slope
    sound[-ends * (3 if last else 1):] *= np.linspace(1, 0, ends * (3 if last else 1))
    return sound


def main():
    out, folder, names = sys.argv[1], sys.argv[2], sys.argv[3:]
    with ThreadPoolExecutor(4) as pool:
        jobs = [pool.submit(clip, folder, n, n == names[0], n == names[-1]) for n in names]
        sound = np.concatenate([j.result() for j in jobs])
    # As loud as it can be without being clipped.
    sound *= 30000 / max(1, np.abs(sound).max())
    with wave.open(f"{folder}/all.wav", "wb") as w:
        w.setnchannels(1), w.setsampwidth(2), w.setframerate(RATE)
        w.writeframes(sound.astype("<i2").tobytes())
    joined = "concat:" + "|".join(f"{folder}/{n}.ts" for n in names)
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", joined, "-i", f"{folder}/all.wav", "-c:v", "copy", "-c:a", "aac",
                    "-ar", "48000", "-b:a", "160k", "-movflags", "+faststart", out], check=True)
    print(f"{out}: {len(sound) / RATE:.1f} s")


main()
