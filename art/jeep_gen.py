"""Generates the jeep entity model: GeckoLib geo (per-face UV onto 16x16 colour swatches), texture, empty animation file
and the item icon.

Run from the repo root: python art/jeep_gen.py
Units: 16 per block. Front is -Z, ground is y 0; GeckoLib mirrors X, so file +X is the vehicle's left. About 2 blocks wide (x -16..16) and 3.3 long (z -25..28).
Bones the code drives: wheel_fl/fr/rl/rr (roll, X), steer_fl/fr (front wheel angle, Y), steering_wheel (Z).
"""
import json
import math
import os
import random

from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'techguns')
TW, TH, S = 128, 64, 16

# ---------------- swatches ----------------
SWATCH = {}  # name -> (u, v)
rng = random.Random(1944)
tex = Image.new('RGBA', (TW, TH), (0, 0, 0, 0))


def swatch(name, index, base, noise=10, edge=0.82, painter=None):
    u, v = (index % 8) * S, (index // 8) * S
    SWATCH[name] = (u, v)
    for y in range(S):
        for x in range(S):
            n = rng.randint(-noise, noise)
            c = [max(0, min(255, ch + n)) for ch in base]
            if edge and (x in (0, S - 1) or y in (0, S - 1)):
                c = [int(ch * edge) for ch in c]
            tex.putpixel((u + x, v + y), (*c, 255))
    if painter:
        painter(ImageDraw.Draw(tex), u, v)


OLIVE = (92, 104, 58)
OLIVE_DARK = (66, 75, 42)
TIRE = (34, 34, 34)
METAL = (96, 98, 100)


def tread(d, u, v):
    for y in range(0, S, 4):
        d.line([u + 1, v + y + 1, u + S - 2, v + y + 2], fill=(20, 20, 20, 255))


def hub(d, u, v):
    d.rectangle([u, v, u + S - 1, v + S - 1], fill=(70, 72, 60, 255))
    d.rectangle([u + 4, v + 4, u + 11, v + 11], fill=(110, 118, 80, 255))
    d.rectangle([u + 6, v + 6, u + 9, v + 9], fill=(45, 45, 40, 255))
    for p in [(2, 2), (13, 2), (2, 13), (13, 13)]:
        d.point((u + p[0], v + p[1]), fill=(30, 30, 30, 255))


def headlight(d, u, v):
    d.ellipse([u + 2, v + 2, u + 13, v + 13], fill=(60, 60, 60, 255))
    d.ellipse([u + 4, v + 4, u + 11, v + 11], fill=(240, 232, 190, 255))
    d.point((u + 6, v + 6), fill=(255, 255, 255, 255))


def grille(d, u, v):
    for x in range(2, S - 2, 2):
        d.line([u + x, v + 3, u + x, v + S - 4], fill=(30, 32, 22, 255))


def star(d, u, v):
    cx, cy, r1, r2 = u + 7.5, v + 7.5, 7.0, 2.8
    pts = []
    for i in range(10):
        r = r1 if i % 2 == 0 else r2
        a = -math.pi / 2 + i * math.pi / 5
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    d.polygon(pts, fill=(225, 225, 215, 255))


def glass(d, u, v):
    # see-through: the vehicle renders translucent; the glass is a thin cube, so both faces add up
    d.rectangle([u, v, u + S - 1, v + S - 1], fill=(170, 205, 220, 45))
    d.line([u + 3, v + 12, u + 10, v + 3], fill=(225, 240, 245, 110))
    d.line([u + 6, v + 13, u + 12, v + 6], fill=(215, 232, 238, 95))


def seat(d, u, v):
    for y in range(3, S, 4):
        d.line([u + 1, v + y, u + S - 2, v + y], fill=(48, 34, 24, 255))


def taillight(d, u, v):
    d.rectangle([u + 3, v + 3, u + 12, v + 12], fill=(200, 30, 25, 255))


swatch('olive', 0, OLIVE)
swatch('olive_dark', 1, OLIVE_DARK)
swatch('tread', 2, TIRE, 6, 0.9, tread)
swatch('tire_side', 3, (40, 40, 40), 5, 0.75)
swatch('hub', 4, (70, 72, 60), 4, 0, hub)
swatch('seat', 5, (78, 58, 40), 8, 0.8, seat)
swatch('glass', 6, (150, 185, 200), 4, 0, glass)
swatch('metal', 7, METAL, 8, 0.8)
swatch('headlight', 8, OLIVE, 6, 0, headlight)
swatch('grille', 9, OLIVE, 8, 0.8, grille)
swatch('taillight', 10, OLIVE_DARK, 6, 0, taillight)
swatch('star', 11, OLIVE, 10, 0.82, star)
swatch('floor', 12, (52, 56, 40), 6, 0.85)
swatch('black', 13, (28, 28, 28), 4, 0.9)

# ---------------- geometry ----------------
bones = {}
order = []


def bone(name, parent, pivot, rotation=None):
    b = {'name': name, 'pivot': pivot, 'cubes': []}
    if parent:
        b['parent'] = parent
    if rotation:
        b['rotation'] = rotation
    bones[name] = b
    order.append(name)


FACES = ['north', 'south', 'east', 'west', 'up', 'down']


def box(b, o, s, mat, faces=None, rot=None, piv=None):
    """Cube at origin o, size s; every face shows swatch mat unless faces maps a face to another swatch."""
    faces = faces or {}
    uv = {}
    for f in FACES:
        u, v = SWATCH[faces.get(f, mat)]
        uv[f] = {'uv': [u, v], 'uv_size': [S, S]}
    cube = {'origin': o, 'size': s, 'uv': uv}
    if rot:
        cube['rotation'] = rot
        cube['pivot'] = piv
    bones[b]['cubes'].append(cube)


def wheel(b, cx, cy, cz, half_width, outer_sign):
    """Octagon tyre (radius 6): four bars at 0/45/90/135 degrees around the X axis, plus a hub plate outside."""
    r, f = 6.0, 6.0 * math.tan(math.radians(22.5))
    x0 = cx - half_width
    w = half_width * 2
    side = {'east': 'tire_side', 'west': 'tire_side'}
    box(b, [x0, cy - r, cz - f], [w, 2 * r, 2 * f], 'tread', side)
    box(b, [x0, cy - f, cz - r], [w, 2 * f, 2 * r], 'tread', side)
    for a in (45, -45):
        box(b, [x0, cy - r, cz - f], [w, 2 * r, 2 * f], 'tread', side, rot=[a, 0, 0], piv=[cx, cy, cz])
    hx = cx + outer_sign * half_width + (0 if outer_sign > 0 else -0.5)
    box(b, [hx, cy - 3, cz - 3], [0.5, 6, 6], 'hub')


bone('root', None, [0, 0, 0])
bone('body', 'root', [0, 0, 0])

WX, WY, WF, WR, WH = 13.5, 6, -15, 15, 2.5  # wheel centre x, y, front z, rear z, half width
for name, z, steer in (('fl', WF, True), ('fr', WF, True), ('rl', WR, False), ('rr', WR, False)):
    sx = 1 if name.endswith('l') else -1  # left wheels at file +X (mirrored)
    parent = 'body'
    if steer:
        bone('steer_' + name, 'body', [sx * WX, WY, z])
        parent = 'steer_' + name
    bone('wheel_' + name, parent, [sx * WX, WY, z])
    wheel('wheel_' + name, sx * WX, WY, z, WH, sx)

# chassis and tub
box('body', [-10, 4, -22], [20, 2, 44], 'black')
box('body', [-11, 6, -6], [22, 2, 26], 'olive', {'up': 'floor'})
for sx in (-1, 1):
    box('body', [10 if sx > 0 else -11, 8, -6], [1, 6, 26], 'olive', {'up': 'olive_dark'})
box('body', [-10, 8, 19], [20, 6, 1], 'olive', {'south': 'olive'})
box('body', [-10, 8, -6], [20, 8, 1], 'olive_dark')  # dash / firewall
# hood and engine
box('body', [-11, 8, -22], [22, 8, 16], 'olive', {'up': 'star', 'north': 'grille'})
# fenders and running boards
for sx in (-1, 1):
    box('body', [11 if sx > 0 else -16.5, 12, -23], [5.5, 1, 15], 'olive_dark', {'up': 'olive'})
    box('body', [11 if sx > 0 else -16.5, 12, 8], [5.5, 1, 14], 'olive_dark', {'up': 'olive'})
    box('body', [11 if sx > 0 else -16, 8, -8], [5, 1, 16], 'olive_dark')
    # headlights and tail lights
    box('body', [5 if sx > 0 else -8, 11, -23], [3, 3, 1], 'olive', {'north': 'headlight'})
    box('body', [7 if sx > 0 else -9, 10, 20], [2, 2, 1], 'olive_dark', {'south': 'taillight'})
# bumpers
box('body', [-16, 5, -25], [32, 3, 2], 'metal')
box('body', [-16, 5, 22], [32, 2, 2], 'metal')

# windshield (folding frame, leaned back)
bone('windshield', 'body', [0, 16, -5.5], [-12, 0, 0])
box('windshield', [-11, 16, -6], [22, 1, 1], 'olive_dark')
for sx in (-1, 1):
    box('windshield', [10 if sx > 0 else -11, 17, -6], [1, 10, 1], 'olive_dark')
box('windshield', [-11, 27, -6], [22, 1, 1], 'olive_dark')
box('windshield', [-10, 17, -5.75], [20, 10, 0.5], 'glass')

# seats: driver and passenger in front, bench behind
for sx in (-1, 1):
    x0 = 2 if sx > 0 else -9
    box('body', [x0, 8, 1], [7, 3, 7], 'seat')
    box('body', [x0, 11, 7], [7, 7, 2], 'seat')
box('body', [-9, 8, 12], [18, 3, 6], 'seat')
box('body', [-9, 11, 17], [18, 5, 2], 'seat')

# steering wheel on the driver's side. GeckoLib mirrors geo X (file +X renders at model -X, the vehicle's left), so
# the driver's side is +X here (checked in game)
box('body', [5, 15, -5], [1, 1, 3], 'black', rot=[-60, 0, 0], piv=[5.5, 15.5, -5])
bone('steering_wheel', 'body', [5.5, 17, -2.5], [-30, 0, 0])
box('steering_wheel', [2.5, 19.5, -2.75], [6, 0.5, 0.5], 'black')
box('steering_wheel', [2.5, 14, -2.75], [6, 0.5, 0.5], 'black')
box('steering_wheel', [8, 14.5, -2.75], [0.5, 5, 0.5], 'black')
box('steering_wheel', [2.5, 14.5, -2.75], [0.5, 5, 0.5], 'black')
box('steering_wheel', [3, 16.75, -2.75], [5, 0.5, 0.5], 'black')

# roll bar
for sx in (-1, 1):
    box('body', [10 if sx > 0 else -11, 14, 18], [1, 16, 1], 'metal')
box('body', [-11, 30, 18], [22, 1, 1], 'metal')

# spare wheel on the back
bone('spare', 'body', [0, 14, 25.5])
r, f = 6.0, 6.0 * math.tan(math.radians(22.5))
sides = {'north': 'tire_side', 'south': 'tire_side'}
box('spare', [-f, 14 - r, 24], [2 * f, 2 * r, 3], 'tread', sides)
box('spare', [-r, 14 - f, 24], [2 * r, 2 * f, 3], 'tread', sides)
for a in (45, -45):
    box('spare', [-f, 14 - r, 24], [2 * f, 2 * r, 3], 'tread', sides, rot=[0, 0, a], piv=[0, 14, 25.5])
box('spare', [-3, 11, 27], [6, 6, 0.5], 'hub')
box('body', [-2, 12, 20], [4, 4, 4], 'metal')  # carrier bracket

geo = {
    'format_version': '1.12.0',
    'minecraft:geometry': [{
        'description': {
            'identifier': 'geometry.jeep',
            'texture_width': TW, 'texture_height': TH,
            'visible_bounds_width': 5, 'visible_bounds_height': 3, 'visible_bounds_offset': [0, 1, 0],
        },
        'bones': [bones[n] for n in order],
    }],
}


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as fh:
        json.dump(data, fh, indent=1)
        fh.write('\n')


write(os.path.join(ROOT, 'geo', 'entity', 'jeep.geo.json'), geo)
write(os.path.join(ROOT, 'animations', 'entity', 'jeep.animation.json'), {'format_version': '1.8.0', 'animations': {}})
tex.save(os.path.join(ROOT, 'textures', 'entity', 'jeep.png'))

# ---------------- item icon (side view) ----------------
icon = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(icon)
d.rectangle([1, 8, 14, 10], fill=OLIVE + (255,))          # body
d.rectangle([1, 7, 6, 8], fill=OLIVE + (255,))            # hood
d.rectangle([9, 6, 13, 8], fill=OLIVE_DARK + (255,))      # seats / tub
d.line([7, 3, 7, 7], fill=(40, 44, 30, 255))              # windshield post
d.line([7, 3, 8, 3], fill=(40, 44, 30, 255))
d.point((8, 4), fill=(170, 200, 215, 255))
d.line([13, 3, 13, 6], fill=METAL + (255,))               # roll bar
d.rectangle([0, 9, 1, 10], fill=METAL + (255,))           # bumper
d.point((1, 8), fill=(240, 232, 190, 255))                # headlight
for cx in (3, 12):                                        # wheels
    d.ellipse([cx - 2, 10, cx + 2, 14], fill=TIRE + (255,))
    d.point((cx, 12), fill=(110, 118, 80, 255))
d.line([1, 11, 14, 11], fill=(50, 56, 34, 255))
icon.save(os.path.join(ROOT, 'textures', 'item', 'jeep.png'))
print('jeep written:', sum(len(b['cubes']) for b in bones.values()), 'cubes')
