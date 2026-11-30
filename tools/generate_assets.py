#!/usr/bin/env python3
"""
Generates the two entity textures (128x128 PNG) for PIXY WEREWOLF.
The cuboid UV layout here MUST match BeastModel.java / WerewolfModel.java.
Run:  python3 tools/generate_assets.py   (needs: pip install pillow numpy)
"""
import os
import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources",
                   "assets", "pixywerewolf", "textures", "entity")
os.makedirs(OUT, exist_ok=True)
rng = np.random.RandomState(1234)


def fur(base, var=18, streak=0.5):
    """Return a function (x, y) -> RGBA with fur-like vertical streaking."""
    col_bias = rng.randint(-int(var * streak), int(var * streak) + 1, size=256)

    def f(x, y):
        n = rng.randint(-var, var + 1) + col_bias[x % 256]
        return tuple(int(max(0, min(255, c + n))) for c in base) + (255,)
    return f


def solid(c):
    return lambda x, y: tuple(c) + (255,)


def faces(u, v, w, h, d):
    """Pixel rectangles (x, y, width, height) of each cuboid face (standard Minecraft unwrap)."""
    return {
        "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d),
        "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
        "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h),
    }


def paint(img, u, v, w, h, d, base, per_face=None):
    per_face = per_face or {}
    px = img.load()
    for name, (fx, fy, fw, fh) in faces(u, v, w, h, d).items():
        fn = per_face.get(name, base)
        for yy in range(fh):
            for xx in range(fw):
                px[fx + xx, fy + yy] = fn(fx + xx, fy + yy)


def put(img, x, y, c):
    img.load()[x, y] = tuple(c) + (255,)


# ------------------------------------------------------------------ BEAST
def beast():
    img = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    brown = fur((92, 64, 44), 16)
    dkbrown = fur((70, 52, 40), 14)
    grey = fur((62, 60, 64), 12)
    dk = fur((44, 42, 46), 10)
    bone = solid((232, 228, 210))

    # torso: brown back, dark-grey belly
    paint(img, 0, 0, 12, 12, 22, brown, {"bottom": dk, "left": fur((78, 70, 64), 14), "right": fur((78, 70, 64), 14)})
    paint(img, 0, 36, 14, 8, 10, grey)                       # shoulder hump (dark grey)
    # head
    paint(img, 70, 0, 10, 10, 9, brown, {"top": dkbrown, "bottom": dk})
    fx, fy, _, _ = faces(70, 0, 10, 10, 9)["front"]
    for (cx, cy) in [(1, 2), (2, 2), (1, 3), (2, 3), (7, 2), (8, 2), (7, 3), (8, 3)]:
        put(img, fx + cx, fy + cy, (255, 28, 24))            # glowing red eyes
    for (cx, cy) in [(1, 2), (8, 2)]:
        put(img, fx + cx, fy + cy, (255, 150, 90))           # hot core
    for cx in (0, 3, 6, 9):                                   # angry brow
        put(img, fx + cx, fy + 1, (30, 24, 24))
    paint(img, 70, 20, 6, 4, 8, fur((112, 84, 60), 12), {"bottom": fur((80, 50, 46), 10)})
    sx, sy, _, _ = faces(70, 20, 6, 4, 8)["front"]
    put(img, sx + 2, sy, (10, 10, 10)); put(img, sx + 3, sy, (10, 10, 10))   # nose
    paint(img, 100, 0, 2, 3, 2, grey); paint(img, 108, 0, 2, 3, 2, grey)    # ears
    for fu, fv in [(100, 20), (104, 20), (100, 24), (104, 24)]:
        paint(img, fu, fv, 1, 2, 1, bone)                    # fangs
    # jaw: dark flesh outside, red mouth interior (top face)
    paint(img, 70, 34, 5, 2, 14, fur((74, 48, 44), 10), {"top": fur((130, 28, 34), 12)})
    # legs and claws
    for i, u in enumerate((0, 20, 40, 60)):
        paint(img, u, 70, 5, 12, 5, brown if i < 2 else dkbrown, {"bottom": dk})
        paint(img, u, 88, 5, 2, 3, bone)
    paint(img, 0, 100, 4, 4, 12, grey)                       # tail
    return img


# ------------------------------------------------------------------ HUMANOID WEREWOLF
def werewolf():
    img = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    char = fur((30, 30, 36), 10)
    dark = fur((20, 20, 25), 8)
    greyf = fur((122, 122, 130), 14)
    snout = fur((52, 52, 60), 9)
    bone = solid((232, 230, 216))

    paint(img, 0, 0, 8, 8, 8, char, {"top": dark})
    fx, fy, _, _ = faces(0, 0, 8, 8, 8)["front"]
    for (cx, cy) in [(1, 3), (2, 3), (1, 4), (2, 4), (5, 3), (6, 3), (5, 4), (6, 4)]:
        put(img, fx + cx, fy + cy, (205, 150, 255))          # glowing light-purple eyes
    for (cx, cy) in [(1, 3), (6, 3)]:
        put(img, fx + cx, fy + cy, (245, 225, 255))
    for cx in (0, 3, 4, 7):
        put(img, fx + cx, fy + 2, (14, 14, 18))              # brow
    paint(img, 32, 0, 4, 3, 4, snout)
    sx, sy, _, _ = faces(32, 0, 4, 3, 4)["front"]
    put(img, sx + 1, sy, (8, 8, 10)); put(img, sx + 2, sy, (8, 8, 10))
    paint(img, 48, 0, 2, 3, 1, char, {"front": solid((150, 118, 128))})   # ears (pink-grey inside)
    paint(img, 56, 0, 2, 3, 1, char, {"front": solid((150, 118, 128))})
    # torso: charcoal with grey chest + stomach on the front
    paint(img, 0, 16, 10, 12, 6, char, {"front": greyf, "bottom": dark})
    paint(img, 32, 16, 12, 4, 7, dark)                       # shoulders
    for u in (0, 20):
        paint(img, u, 36, 5, 15, 5, char)                    # arms
    for u in (40, 66):
        paint(img, u, 36, 6, 3, 7, dark)                     # paws
    paint(img, 0, 58, 1, 2, 2, bone)                         # hand claws
    for u in (0, 20):
        paint(img, u, 64, 5, 12, 5, char, {"bottom": dark})  # legs
    for u in (40, 66):
        paint(img, u, 64, 6, 2, 7, dark)                     # feet
    paint(img, 0, 84, 1, 2, 2, bone)                         # toe claws
    paint(img, 92, 0, 3, 3, 10, char)                        # tail
    return img


if __name__ == "__main__":
    beast().save(os.path.join(OUT, "werewolf_beast.png"))
    werewolf().save(os.path.join(OUT, "pixy_werewolf.png"))
    print("textures written to", os.path.abspath(OUT))
