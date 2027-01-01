"""Draws the blaster bolt (textures/entity/bullet_blaster.png): a white-hot core in a red glow, flying to the right.

The alpha channel holds the shape, GenericProjectileRenderer draws it alpha blended so it stays red in daylight.

Run from the repository root: python tools/blaster_bolt_texture.py
"""
import math
from PIL import Image

OUT = 'src/main/resources/assets/techguns/textures/entity/bullet_blaster.png'
W, H = 256, 64
TAIL, HEAD = 10.0, 226.0  # ends of the bolt's center line
CORE, GLOW = 7.5, 29.0  # radius of the hot core and of the glow at the thickest point
# distance from the center (1 = core edge) -> color
COLORS = ((0.0, (255, 250, 240)), (0.55, (255, 236, 205)), (1.0, (255, 120, 70)), (1.5, (255, 40, 22)), (4.0, (225, 8, 8)))


def smooth(a, b, x):
    t = min(1.0, max(0.0, (x - a) / (b - a)))
    return t * t * (3 - 2 * t)


def color(d):
    for (d0, c0), (d1, c1) in zip(COLORS, COLORS[1:]):
        if d <= d1:
            t = (d - d0) / (d1 - d0)
            return tuple(round(a + (b - a) * t) for a, b in zip(c0, c1))
    return COLORS[-1][1]


def pixel(x, y):
    along = (x - TAIL) / (HEAD - TAIL)
    body = smooth(0.0, 0.7, along)  # thickness: thin tail, full from 70 % on
    dist = math.hypot(max(0.0, x - HEAD), y)  # round head
    core = dist / max(0.5, CORE * body)
    hot = 1 - smooth(0.75, 1.45, core)
    glow = max(0.0, 1 - dist / max(0.5, GLOW * (0.25 + 0.75 * body))) ** 2 * 0.4
    alpha = max(hot, glow) * smooth(0.0, 0.45, along)
    # the tail cools down to plain red
    return (*color(core + 1.6 * (1 - smooth(0.15, 0.6, along))), round(255 * alpha))


def main():
    img = Image.new('RGBA', (W, H))
    for y in range(H):
        for x in range(W):
            p = pixel(x + 0.5, y + 0.5 - H / 2)
            # keep the color in transparent pixels: the texture is drawn with linear filtering
            img.putpixel((x, y), p if p[3] else (225, 8, 8, 0))
    img.save(OUT)


if __name__ == '__main__':
    main()
