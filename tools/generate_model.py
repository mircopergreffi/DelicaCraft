#!/usr/bin/env python3
"""Generates the Delica entity model, its texture, and the item/mod icons.

Edit the box list below, then run:  python tools/generate_model.py   (needs Pillow)

Coordinates are in model pixels (16 px = 1 block), relative to the entity's feet:
  x: positive towards the vehicle's LEFT
  y: positive UP from the ground
  z: positive towards the FRONT
"""
import math
import zlib
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
JAVA_OUT = ROOT / "src/client/java/io/github/mircopergreffi/delicacraft/client/DelicaModelLayers.java"
ASSETS = ROOT / "src/main/resources/assets/delicacraft"
ATLAS_W = 512

# --------------------------------------------------------------------- palette
BODY = (234, 236, 238)
CLADDING = (218, 221, 224)
BADGE = (112, 118, 128)
TRIM = (38, 39, 43)
TYRE = (27, 27, 29)
HUB = (190, 194, 199)
INTERIOR = (84, 82, 88)
DASH = (52, 52, 58)
FABRIC = (72, 76, 104)
FABRIC_ACCENT = (150, 62, 78)
CHROME = (198, 203, 209)
HEADLIGHT = (255, 246, 200)
LENS = (188, 204, 214)
AMBER = (240, 150, 30)
RED = (186, 28, 28)

FONT = {  # 5-pixel-tall letters
    "4": ["101", "101", "111", "001", "001"],
    "W": ["10001", "10001", "10101", "10101", "01010"],
    "D": ["110", "101", "101", "101", "110"],
    "E": ["111", "100", "110", "100", "111"],
    "L": ["100", "100", "100", "100", "111"],
    "I": ["111", "010", "010", "010", "111"],
    "C": ["011", "100", "100", "100", "011"],
    "A": ["010", "101", "111", "101", "101"],
}


def lettering(u, v, text):
    """True if pixel (u, v), v counted downwards, is part of the text."""
    if not 0 <= v < 5:
        return False
    for letter in text:
        width = len(FONT[letter][0])
        if 0 <= u < width:
            return FONT[letter][v][u] == "1"
        u -= width + 1
    return False


def shade(rgb, x, y, z, amount=5):
    """Deterministic per-pixel grain, which gives the Minecraft look."""
    h = zlib.crc32(f"{int(x * 2)},{int(y * 2)},{int(z * 2)}".encode())
    d = h % (2 * amount + 1) - amount
    return tuple(max(0, min(255, c + d)) for c in rgb) + (255,)


def flat(rgb, grain=4):
    return lambda x, y, z, face: shade(rgb, x, y, z, grain)


def inward(x, face):
    return (face == "left" and x < 0) or (face == "right" and x > 0)


def paint_work(x, y, z):
    """White bodywork: a slightly greyer lower cladding under a thin black rubbing strip."""
    if 18 <= y < 19:
        return shade(TRIM, x, y, z, 3)
    return shade(CLADDING if y < 18 else BODY, x, y, z, 2)


def body_paint(x, y, z, face):
    return paint_work(x, y, z)


def side_paint(x, y, z, face):
    if inward(x, face):
        return shade(INTERIOR, x, y, z)
    if face in ("left", "right"):
        iz = int(z // 1)
        if 11 <= y < 25 and iz in (18, 2, -13):  # door seams
            return shade((150, 154, 160), x, y, z, 2)
        if 22 <= y < 24 and iz in (4, 5, 6, -11, -10, -9):  # door handles
            return shade(TRIM, x, y, z)
        # "4WD" reads front-to-back on the left side and back-to-front on the right
        u = (1 - iz) if face == "left" else (iz + 11)
        if lettering(u, 16 - int(y // 1), "4WD"):
            return shade(BADGE, x, y, z, 2)
    return paint_work(x, y, z)


def lamp(x, y, z):
    """One headlamp unit: chrome surround, two round reflectors and an amber corner."""
    ax = abs(x)
    if ax >= 15:
        return shade(AMBER, x, y, z)
    if y < 18 or y >= 21 or ax < 8:
        return shade(TRIM, x, y, z)
    return shade(HEADLIGHT if int(ax) in (9, 12, 13) else LENS, x, y, z, 3)


def nose_paint(x, y, z, face):
    """The flat front face and the corners, where the headlamps wrap round."""
    ax = abs(x)
    if face == "front" and 17 <= y < 22:
        if ax >= 7:
            return lamp(x, y, z)
        if ax < 1 and 19 <= y < 20:
            return shade(CHROME, x, y, z)
        return shade(CHROME if int(y) == 19 else TRIM, x, y, z)
    if face in ("left", "right") and 17 <= y < 20 and z >= 32:
        return shade(AMBER if z < 34 else LENS, x, y, z)
    return paint_work(x, y, z)


def bonnet_paint(x, y, z, face):
    return shade(BODY, x, y, z, 2)


def scoop_paint(x, y, z, face):
    return shade(TRIM if face == "front" else BODY, x, y, z, 2)


def bumper_paint(x, y, z, face):
    ax = abs(x)
    if face == "front" and ax < 9:
        if ax < 7 and 9 <= y < 11:  # number plate
            return shade(TRIM if int(y) == 9 or int(x) % 3 == 0 else BODY, x, y, z, 2)
        return shade(INTERIOR if ax < 7 and y in (11.5, 13.5) else TRIM, x, y, z)
    if 15 <= y < 16:
        return shade(TRIM, x, y, z)
    return shade(CLADDING, x, y, z, 2)


def cowl_paint(x, y, z, face):
    return shade(DASH, x, y, z) if face == "rear" else nose_paint(x, y, z, face)


def pillar_paint(x, y, z, face):
    """The blacked-out middle pillars."""
    return shade(INTERIOR if inward(x, face) else TRIM, x, y, z)


def tailgate_paint(x, y, z, face):
    if face == "front":
        return shade(INTERIOR, x, y, z)
    if face == "rear":
        # DELICA across the tailgate, read from behind (the viewer's left is +x)
        if lettering(11 - int(x // 1), 17 - int(y // 1), "DELICA"):
            return shade(BADGE, x, y, z, 2)
    return paint_work(x, y, z)


def tail_light(x, y, z, face):
    ax = abs(x)
    if y >= 22:
        return shade(AMBER, x, y, z)
    if 9 <= ax < 12 and 20 <= y < 22:
        return shade(BODY, x, y, z, 2)
    return shade(RED, x, y, z)


PLATE = (238, 238, 228)


def number_plate(x, y, z, face):
    """Blank: the game writes the name from a name tag across the middle of it."""
    if face == "rear" and abs(x) < 9 and 8 <= y < 12:
        return shade(PLATE, x, y, z, 2)
    return shade(TRIM, x, y, z, 2)


def rear_bumper(x, y, z, face):
    if face == "top":
        return shade(TRIM, x, y, z)
    return shade(CLADDING, x, y, z, 2)


def roof_paint(x, y, z, face):
    if face == "bottom":
        return shade((168, 164, 156), x, y, z, 3)
    return shade(BODY, x, y, z, 2)


def seat_paint(x, y, z, face):
    colour = FABRIC
    if 3 <= abs(abs(x) - 8) < 4 or (int(y) % 4 == 0 and int(abs(x)) % 4 == 0):
        colour = FABRIC_ACCENT
    return shade(colour, x, y, z, 6)


def spring_paint(x, y, z, face):
    return shade(RED if int(y) % 2 else TRIM, x, y, z, 3)


def chain_paint(x, y, z, face):
    link = (int(x * 1.0) + int(y) + int(z)) % 2
    return shade((196, 202, 210) if link else (104, 110, 120), x, y, z, 4)


def tyre_paint(x, y, z, face):
    cz = 23 if z > 0 else -22
    if face in ("left", "right") and 4 < abs(z - cz) < 6 and abs(y - 7) < 1:  # sidewall marks
        return shade(HUB, x, y, z, 3)
    groove = face not in ("left", "right") and int(z) % 3 == 0
    return shade((14, 14, 15) if groove else TYRE, x, y, z, 3)


def hubcap(u, v):
    """Colour of a hub cap at offset (u, v) from its centre: spokes, plus one red mark so it is
    plain to see the wheel turning."""
    if 1 < v < 3 and abs(u) < 1:
        return RED
    ring = max(abs(u), abs(v))
    if ring < 1:
        return TRIM
    return HUB if ring > 2 or abs(u) < 1 or abs(v) < 1 else TRIM


def hub_paint(x, y, z, face):
    cz = 23 if z > 0 else -22
    return shade(hubcap(z - cz, y - 7), x, y, z, 3)


def glass_paint(x, y, z, face):
    streak = int(y + z + abs(x)) % 19 < 2
    return (190, 215, 232, 80) if streak else (60, 92, 118, 55)


def snorkel_paint(x, y, z, face):
    if face == "front" and y >= 37 and z > 16:  # the intake mouth
        return shade(INTERIOR if int(y) % 2 else (8, 8, 9), x, y, z, 2)
    return shade((22, 23, 26), x, y, z, 3)


def windscreen_paint(x, y, z, face):
    return (200, 225, 240, 45) if 5 <= x + y - 30 < 7 else (90, 130, 160, 22)


# ------------------------------------------------------------------- geometry
class Box:
    """An axis-aligned box, or one tilted around the side-to-side axis (see slope)."""

    def __init__(self, name, bounds, paint, pivot=(0, 0), forward=(1.0, 0.0), grow=0.0):
        x0, x1, y0, y1, z0, z1 = bounds
        assert x1 > x0 and y1 > y0 and z1 > z0, name
        self.name, self.bounds, self.paint = name, bounds, paint
        self.pivot, self.forward, self.grow = pivot, forward, grow  # pivot and forward are (z, y)

    @property
    def tilted(self):
        return self.forward != (1.0, 0.0)

    def place(self, x, y, z):
        """From the box's own coordinates to the vehicle's."""
        (pz, py), (fz, fy) = self.pivot, self.forward
        return x, py + y * fz + z * fy, pz - y * fy + z * fz


body, glass, wheels = [], [], []  # wheels stay put while the body leans on them
# The steering wheel and its column are modelled upright around the hub and tilted in the game.
column, steering = [], []
# Keep in step with DriverHands.java, which puts the driver's hands on the wheel.
HUB_X, HUB_Y, HUB_Z, WHEEL_TILT = -8, 24, 19.5, 25.0


def box(name, x0, x1, y0, y1, z0, z1, paint, group=body):
    group.append(Box(name, (x0, x1, y0, y1, z0, z1), paint))


def pair(name, x0, x1, y0, y1, z0, z1, paint, group=body):
    """A box on the left side plus its mirror image on the right."""
    box(name + "_l", x0, x1, y0, y1, z0, z1, paint, group)
    box(name + "_r", -x1, -x0, y0, y1, z0, z1, paint, group)


def slope(name, x0, x1, top, front, thickness, paint, group=body, grow=0.03):
    """A flat sloping panel whose upper surface runs from top (z, y) down to front (z, y)."""
    dz, dy = front[0] - top[0], front[1] - top[1]
    length = math.hypot(dz, dy)
    # Inflated (or shrunk) a hair so that it never flickers against the boxes it overlaps.
    group.append(Box(name, (x0, x1, -thickness, 0, 0, round(length)), paint,
                     pivot=top, forward=(dz / length, dy / length), grow=grow))


# Wheels: stacked slices make a pixelated circle
for axle, cz in (("front", 23), ("rear", -22)):
    for i, (y0, y1, half) in enumerate(((0, 2, 4), (2, 4, 6), (4, 10, 7), (10, 12, 6), (12, 14, 4))):
        pair(f"wheel_{axle}{i}", 13, 19, y0, y1, cz - half, cz + half, tyre_paint, wheels)
    pair(f"hub_{axle}", 19, 20, 4, 10, cz - 3, cz + 3, hub_paint, wheels)
    pair(f"arch_{axle}_top", 18, 19, 15, 17, cz - 9, cz + 9, flat(TRIM))
    pair(f"arch_{axle}_back", 18, 19, 9, 15, cz - 9, cz - 8, flat(TRIM))
    pair(f"arch_{axle}_fore", 18, 19, 9, 15, cz + 8, cz + 9, flat(TRIM))
    pair(f"mud_flap_{axle}", 14, 18, 4, 10, cz - 10, cz - 9, flat(TRIM))
    # Snow chains, shown only when fitted: bars across the tread, joined on the outer face
    for bar, (y0, y1, z0, z1) in enumerate((
            (14, 15, -1, 1), (-1, 0, -1, 1), (6, 8, 7, 8), (6, 8, -8, -7),
            (12, 13, 4, 5), (12, 13, -5, -4), (1, 2, 4, 5), (1, 2, -5, -4))):
        pair(f"chain_{axle}{bar}", 13, 20, y0, y1, cz + z0, cz + z1, chain_paint, wheels)
    for bar, (y0, y1, z0, z1) in enumerate(((11, 12, -4, 4), (2, 3, -4, 4), (4, 10, 4, 5), (4, 10, -5, -4))):
        pair(f"chain_{axle}side{bar}", 19, 20, y0, y1, cz + z0, cz + z1, chain_paint, wheels)
    # Coil springs, stretched by the renderer to follow the wheel
    pair(f"strut_{axle}", 10, 13, 7, 12, cz - 1, cz + 1, spring_paint, wheels)

# Chassis and floor
box("chassis", -12, 12, 6, 9, -32, 31, flat(TRIM))
box("floor", -16, 16, 9, 13, -34, 22, flat((62, 60, 64)))
pair("step", 16, 20, 7, 8, -12, 13, flat(TRIM))
pair("step_tube", 19, 21, 8, 9, -12, 13, flat(CHROME))

# Side walls below the windows
pair("side_rear", 16, 18, 10, 25, -36, -30, side_paint)
pair("side_rear_arch", 16, 18, 15, 25, -30, -14, side_paint)
pair("side_mid", 16, 18, 10, 25, -14, 15, side_paint)
pair("side_front", 16, 18, 15, 25, 15, 26, side_paint)

# Nose: a short bonnet sloping down to a flat face
box("nose_over_wheel", -18, 18, 15, 20, 26, 31, cowl_paint)
box("nose_tip", -18, 18, 10, 20, 31, 35, nose_paint)
box("face", -17, 17, 10, 22, 35, 36, nose_paint)
slope("bonnet", -18, 18, (26, 26), (36, 22), 6, bonnet_paint, grow=-0.05)
slope("scoop", -8, 0, (28, 26.7), (33, 24.7), 2, scoop_paint)

# Deep bumper with a tubular guard on each corner
box("bumper_front", -18, 18, 8, 16, 36, 38, bumper_paint)
pair("guard_upper", 8, 17, 14, 16, 38, 39, flat(CHROME))
pair("guard_lower", 8, 17, 8, 10, 38, 39, flat(CHROME))
pair("guard_post", 8, 9, 10, 14, 38, 39, flat(CHROME))
pair("guard_end", 16, 17, 10, 14, 38, 39, flat(CHROME))
pair("fog_lamp", 11, 14, 10, 13, 38, 39, flat(HEADLIGHT, 3))

# Dashboard and steering wheel (right-hand drive, like the Japanese original)
box("dashboard", -16, 16, 13, 24, 22, 26, flat(DASH))
box("instruments", -13, -3, 24, 26, 23, 25, flat(TRIM))


def hub_box(group, name, x0, x1, y0, y1, z0, z1, paint):
    """A box given relative to the steering hub."""
    box(name, HUB_X + x0, HUB_X + x1, HUB_Y + y0, HUB_Y + y1, HUB_Z + z0, HUB_Z + z1, paint, group)


hub_box(column, "column_shaft", -1, 1, -1, 1, 0, 7, flat((70, 72, 78)))
hub_box(column, "column_stalk", -4, -1, -1, 0, 1, 2, flat(TRIM))
# A pixelated ring, two side spokes, one lower spoke and the horn pad; grey against the dashboard
rim = flat((122, 120, 124), 6)
hub_box(steering, "rim_top", -3, 3, 4, 5, -1, 0, rim)
hub_box(steering, "rim_bottom", -3, 3, -5, -4, -1, 0, rim)
for side, sign in (("a", -1), ("b", 1)):
    across = lambda near, far: sorted((sign * near, sign * far))
    hub_box(steering, f"rim_side_{side}", *across(4, 5), -3, 3, -1, 0, rim)
    hub_box(steering, f"rim_upper_{side}", *across(3, 4), 3, 4, -1, 0, rim)
    hub_box(steering, f"rim_lower_{side}", *across(3, 4), -4, -3, -1, 0, rim)
    hub_box(steering, f"spoke_{side}", *across(1, 4), -1, 0, -1, 0, flat(TRIM))
hub_box(steering, "spoke_low", -1, 1, -4, -1, -1, 0, flat(TRIM))
hub_box(steering, "horn", -1, 1, -1, 1, -1, 0, flat((60, 62, 68)))

# Snorkel: up from the left front wing, along the windscreen pillar to a mouth above the roof
box("snorkel_base", 18, 20, 17, 27, 24, 27, snorkel_paint)
slope("snorkel_tube", 18, 20, (14, 39), (26, 27), 2, snorkel_paint)
box("snorkel_head", 18, 21, 37, 42, 12, 18, snorkel_paint)

# Seats, three rows of two
for row, hip in (("front", 11), ("middle", -5), ("rear", -21)):
    pair(f"seat_{row}_base", 2, 14, 13, 15, hip - 4, hip + 5, seat_paint)
    pair(f"seat_{row}_back", 2, 14, 15, 29, hip - 5, hip - 3, seat_paint)
    pair(f"seat_{row}_head", 5, 11, 29, 33, hip - 5, hip - 3, seat_paint)

# Pillars; the front ones lean back with the windscreen
pair("pillar_d", 16, 18, 25, 37, -36, -31, side_paint)
pair("pillar_c", 16, 18, 25, 37, -15, -12, pillar_paint)
pair("pillar_b", 16, 18, 25, 37, 1, 4, pillar_paint)
slope("pillar_a_l", 16, 18, (14, 38), (26, 26), 2, side_paint)
slope("pillar_a_r", -18, -16, (14, 38), (26, 26), 2, side_paint)
pair("quarter_bar", 16, 18, 25, 33, 16, 17, pillar_paint)

# Tail
box("tailgate", -16, 16, 10, 25, -36, -34, tailgate_paint)
box("bumper_rear", -19, 19, 8, 12, -39, -36, rear_bumper)
# Keep in step with DelicaRenderer, which writes on it.
box("number_plate", -10, 10, 7, 13, -40, -38, number_plate)
pair("tail_light", 7, 18, 18, 24, -37, -36, tail_light)

# Rear ladder
box("ladder_rail_a", 12, 13, 24, 39, -38, -37, flat(CHROME))
box("ladder_rail_b", 16, 17, 24, 39, -38, -37, flat(CHROME))
for i, y in enumerate((26, 30, 34, 37)):
    box(f"ladder_rung{i}", 13, 16, y, y + 1, -38, -37, flat(CHROME))

# Big black door mirrors
pair("mirror_arm", 18, 20, 26, 27, 18, 20, flat(TRIM))
pair("mirror", 20, 24, 25, 32, 17, 21, flat(TRIM))

# High roof
box("roof", -18, 18, 37, 39, -36, 14, roof_paint)
box("roof_crown", -15, 15, 39, 41, -33, 9, roof_paint)

# Glass. The side windows step forward to follow the windscreen line z = 52 - y.
slope("windscreen", -16, 16, (14, 38), (26, 26), 1, windscreen_paint, glass)
box("rear_window", -16, 16, 25, 37, -36, -35, glass_paint, glass)
pair("window_rear", 16, 17, 25, 37, -31, -15, glass_paint, glass)
pair("window_middle", 16, 17, 25, 37, -12, 1, glass_paint, glass)
for i, y in enumerate(range(25, 37, 2)):
    front = 49 - y
    pair(f"window_front{i}", 16, 17, y, y + 2, 4, min(front, 16), glass_paint, glass)
    if front > 17:  # the quarter window, ahead of the dividing bar
        pair(f"window_quarter{i}", 16, 17, y, y + 2, 17, front, glass_paint, glass)


# ------------------------------------------------------------ packing, output
def pack(boxes):
    """Shelf-packs the unwrapped boxes, tallest first. Returns {name: (u, v)}."""
    sizes = []
    for part in boxes:
        x0, x1, y0, y1, z0, z1 = part.bounds
        dx, dy, dz = round(x1 - x0), round(y1 - y0), round(z1 - z0)
        sizes.append((dz + dy, 2 * (dx + dz), part.name))
    sizes.sort(reverse=True)
    offsets, u, v, shelf = {}, 0, 0, 0
    for h, w, name in sizes:
        if u + w > ATLAS_W:
            u, v, shelf = 0, v + shelf, 0
        offsets[name] = (u, v)
        u, shelf = u + w, max(shelf, h)
    height = 64
    while height < v + shelf:
        height *= 2
    return offsets, height


def paint_box(image, offset, part):
    """Fills the six faces following the UV layout of vanilla's ModelPart.Cube.

    The renderer flips x and y (as vanilla does), so model x = -x and model y = -y.
    """
    x0, x1, y0, y1, z0, z1 = part.bounds
    dx, dy, dz = round(x1 - x0), round(y1 - y0), round(z1 - z0)
    u, v = offset
    faces = (  # name, u, v, width, height, texel centre -> (x, y, z)
        ("top", u + dz, v, dx, dz, lambda i, j: (x1 - i, y1, z1 - j)),
        ("bottom", u + dz + dx, v, dx, dz, lambda i, j: (x1 - i, y0, z1 - j)),
        ("left", u, v + dz, dz, dy, lambda i, j: (x1, y1 - j, z1 - i)),
        ("rear", u + dz, v + dz, dx, dy, lambda i, j: (x1 - i, y1 - j, z0)),
        ("right", u + dz + dx, v + dz, dz, dy, lambda i, j: (x0, y1 - j, z0 + i)),
        ("front", u + 2 * dz + dx, v + dz, dx, dy, lambda i, j: (x0 + i, y1 - j, z1)),
    )
    for face, fu, fv, w, h, point in faces:
        for i in range(w):
            for j in range(h):
                image.putpixel((fu + i, fv + j), part.paint(*part.place(*point(i + 0.5, j + 0.5)), face))


def java_layer(method, boxes, offsets, height):
    lines = [f"\tpublic static LayerDefinition {method}() {{",
             "\t\tMeshDefinition mesh = new MeshDefinition();",
             "\t\tPartDefinition root = mesh.getRoot();"]
    for part in boxes:
        x0, x1, y0, y1, z0, z1 = part.bounds
        u, v = offsets[part.name]
        (pz, py), (fz, fy) = part.pivot, part.forward
        pose = "PartPose.ZERO"
        if part.tilted:
            pose = f"PartPose.offsetAndRotation(0.0F, {-py:.4f}F, {pz:.4f}F, {math.atan2(fy, fz):.6f}F, 0.0F, 0.0F)"
        lines.append(f'\t\tadd(root, "{part.name}", {u}, {v}, {-x1}, {-y1}, {z0}, {x1 - x0}, {y1 - y0}, {z1 - z0}, '
                     f'{part.grow}F, {pose});')
    lines += [f"\t\treturn LayerDefinition.create(mesh, {ATLAS_W}, {height});", "\t}"]
    return "\n".join(lines)


def wheel_layer(boxes, offsets, height):
    """Like java_layer, but every wheel and every spring is its own part, so that it can move."""
    lines = ["\tpublic static LayerDefinition createWheels() {",
             "\t\tMeshDefinition mesh = new MeshDefinition();",
             "\t\tPartDefinition root = mesh.getRoot();"]
    for axle, short, cz in (("front", "f", 23), ("rear", "r", -22)):
        for side, sign in (("l", 1), ("r", -1)):
            # Parts and their pivots: the hub for a wheel, the top mounting for a spring.
            parts = (("wheel", (sign * 16, 7), (f"wheel_{axle}", f"hub_{axle}")),
                     ("strut", (sign * 11.5, 12), (f"strut_{axle}",)))
            for kind, (px, py), prefixes in parts:
                part = f"{kind}_{short}{side}"
                lines.append(f'\t\tPartDefinition {part} = root.addOrReplaceChild("{part}", CubeListBuilder.create(), '
                             f'PartPose.offset({-px}F, {-py}F, {cz}F));')
                for box_ in boxes:
                    if not (box_.name.startswith(prefixes) and box_.name.endswith("_" + side)):
                        continue
                    x0, x1, y0, y1, z0, z1 = box_.bounds
                    u, v = offsets[box_.name]
                    lines.append(f'\t\tadd({part}, "{box_.name}", {u}, {v}, {-x1 + px}F, {-y1 + py}F, {z0 - cz}F, '
                                 f'{x1 - x0}, {y1 - y0}, {z1 - z0}, 0.0F, PartPose.ZERO);')
                if kind != "wheel":
                    continue
                # The chain is a part of the wheel, so that it turns with it and can be hidden.
                chain = f"chain_{short}{side}"
                lines.append(f'\t\tPartDefinition {chain} = {part}.addOrReplaceChild("{chain}", CubeListBuilder.create(), PartPose.ZERO);')
                for box_ in boxes:
                    if box_.name.startswith(f"chain_{axle}") and box_.name.endswith("_" + side):
                        x0, x1, y0, y1, z0, z1 = box_.bounds
                        u, v = offsets[box_.name]
                        lines.append(f'\t\tadd({chain}, "{box_.name}", {u}, {v}, {-x1 + px}F, {-y1 + py}F, {z0 - cz}F, '
                                     f'{x1 - x0}, {y1 - y0}, {z1 - z0}, 0.0F, PartPose.ZERO);')
    lines += [f"\t\treturn LayerDefinition.create(mesh, {ATLAS_W}, {height});", "\t}"]
    return "\n".join(lines)


def body_layer(boxes, offsets, height):
    """The body, plus the steering wheel as a part of its own so that it can turn."""
    lines = java_layer("createBody", boxes, offsets, height).split("\n")
    closing = lines[-2:]
    lines = lines[:-2]
    lines.append(f'\t\tPartDefinition column = root.addOrReplaceChild("steering_column", CubeListBuilder.create(), '
                 f'PartPose.offsetAndRotation({-HUB_X}F, {-HUB_Y}F, {HUB_Z}F, {-math.radians(WHEEL_TILT):.6f}F, 0.0F, 0.0F));')
    lines.append('\t\tPartDefinition wheel = column.addOrReplaceChild("steering_wheel", CubeListBuilder.create(), PartPose.ZERO);')
    for parent, parts in (("column", column), ("wheel", steering)):
        for part in parts:
            x0, x1, y0, y1, z0, z1 = part.bounds
            u, v = offsets[part.name]
            lines.append(f'\t\tadd({parent}, "{part.name}", {u}, {v}, {-x1 + HUB_X}F, {-y1 + HUB_Y}F, {z0 - HUB_Z}F, '
                         f'{round(x1 - x0)}, {round(y1 - y0)}, {round(z1 - z0)}, 0.0F, PartPose.ZERO);')
    return "\n".join(lines + closing)


def check_z_fighting(boxes):
    """Two boxes sharing a face plane (same direction, overlapping area) would flicker."""
    problems = []
    straight = [part for part in boxes if not part.tilted]
    for i, a in enumerate(straight):
        for b in straight[i + 1:]:
            # Chains move with their wheel, so only the wheel itself can flicker against them.
            chains = [part for part in (a, b) if part.name.startswith("chain_")]
            if len(chains) == 1 and not (b if chains[0] is a else a).name.startswith(("wheel_", "hub_")):
                continue
            for axis in range(3):
                others = [o for o in range(3) if o != axis]
                overlap = all(min(a.bounds[2 * o + 1], b.bounds[2 * o + 1])
                              > max(a.bounds[2 * o], b.bounds[2 * o]) for o in others)
                if overlap and (a.bounds[2 * axis] == b.bounds[2 * axis]
                                or a.bounds[2 * axis + 1] == b.bounds[2 * axis + 1]):
                    problems.append(f"{a.name} / {b.name} on {'xyz'[axis]}")
    return problems


def item_icon():
    icon = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(icon)
    outline, window = TRIM, (70, 110, 140)
    d.polygon([(1, 3), (9, 3), (13, 8), (15, 9), (15, 12), (1, 12)], fill=BODY, outline=outline)
    d.rectangle((2, 5, 4, 7), fill=window)
    d.rectangle((6, 5, 7, 7), fill=window)
    d.polygon([(9, 5), (11, 8), (9, 8)], fill=window)
    d.line((2, 10, 14, 10), fill=BADGE)
    d.point((14, 9), fill=AMBER)
    d.point((1, 8), fill=RED)
    for x in (3, 10):
        d.rectangle((x, 11, x + 2, 13), fill=TYRE)
        d.point((x + 1, 12), fill=HUB)
    return icon


def bucket_icon(liquid):
    """A bucket seen slightly from above, filled with the given colour."""
    icon = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(icon)
    outline, light, mid, dark = (52, 52, 56), (216, 218, 222), (168, 171, 177), (116, 119, 126)
    d.arc((3, 0, 12, 9), 180, 360, fill=dark)  # handle
    d.polygon([(2, 5), (13, 5), (11, 14), (4, 14)], fill=mid, outline=outline)
    d.line((4, 7, 5, 12), fill=light)
    d.line((11, 7, 10, 12), fill=dark)
    d.ellipse((2, 3, 13, 7), fill=liquid, outline=outline)
    d.line((5, 4, 7, 4), fill=tuple(min(255, c + 45) for c in liquid))
    return icon


# A jerry can for the fuel gauge: # outline, F fuel, H highlight, E empty
FUEL_CAN = [
    "..##.....",
    ".#..###..",
    ".######..",
    "#FFFFFF#.",
    "#FHFFHF#.",
    "#FFHHFF#.",
    "#FHFFHF#.",
    "#FFFFFF#.",
    ".######..",
]


def fuel_sprite(filled_from):
    """The gauge icon, with fuel in the columns from filled_from rightwards."""
    icon = Image.new("RGBA", (9, 9), (0, 0, 0, 0))
    for y, row in enumerate(FUEL_CAN):
        for x, cell in enumerate(row):
            if cell == "#":
                icon.putpixel((x, y), (20, 16, 12, 255))
            elif cell in "FH":
                full = (255, 196, 70, 255) if cell == "H" else (224, 128, 28, 255)
                icon.putpixel((x, y), full if x >= filled_from else (112, 106, 100, 255))
    return icon


def chain_icon():
    """A loop of chain seen at an angle."""
    icon = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(icon)
    light, dark = (196, 202, 210, 255), (84, 90, 102, 255)
    ring = [(5, 2), (8, 1), (11, 2), (13, 5), (13, 8), (11, 11), (8, 12), (5, 11), (3, 8), (3, 5)]
    for i, (x, y) in enumerate(ring):
        d.rectangle((x - 1, y, x + 1, y + 2), outline=dark if i % 2 else light)
    d.line((5, 4, 11, 11), fill=light)
    d.line((11, 4, 5, 11), fill=dark)
    return icon


def inventory_background():
    """The vehicle's inventory screen in the vanilla style; positions match DelicaMenu."""
    sheet = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    d = ImageDraw.Draw(sheet)
    face, light, shadow, black = (198, 198, 198), (255, 255, 255), (85, 85, 85), (0, 0, 0)
    w, h = 176, 192
    d.rounded_rectangle((0, 0, w - 1, h - 1), 4, fill=face, outline=black)
    d.line((2, 1, w - 4, 1), fill=light, width=2)
    d.line((1, 2, 1, h - 4), fill=light, width=2)
    d.line((3, h - 3, w - 3, h - 3), fill=shadow, width=2)
    d.line((w - 3, 3, w - 3, h - 3), fill=shadow, width=2)

    def slot(x, y):
        d.rectangle((x - 1, y - 1, x + 16, y + 16), fill=(139, 139, 139))
        d.line((x - 1, y - 1, x + 15, y - 1), fill=(55, 55, 55))
        d.line((x - 1, y - 1, x - 1, y + 15), fill=(55, 55, 55))
        d.line((x, y + 16, x + 16, y + 16), fill=light)
        d.line((x + 16, y, x + 16, y + 16), fill=light)

    for column in range(9):
        for row in range(3):
            slot(8 + column * 18, 18 + row * 18)
            slot(8 + column * 18, 110 + row * 18)
        slot(8 + column * 18, 168)
    slot(8, 76)
    d.rectangle((6, 74, 25, 93), outline=(47, 168, 255))  # marks the NOS slot
    return sheet


def effect_icon():
    """A blue gas bottle with a flame."""
    icon = Image.new("RGBA", (18, 18), (0, 0, 0, 0))
    d = ImageDraw.Draw(icon)
    d.rectangle((7, 1, 10, 3), fill=(190, 195, 205))
    d.rounded_rectangle((5, 3, 12, 16), 3, fill=(47, 168, 255), outline=(14, 60, 110))
    d.polygon([(9, 6), (11, 10), (9, 13), (7, 10)], fill=(225, 245, 255))
    return icon


def rubber_icon():
    """A folded slab of black rubber."""
    icon = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(icon)
    d.polygon([(2, 7), (8, 3), (14, 6), (8, 10)], fill=(70, 72, 78), outline=(18, 18, 20))
    d.polygon([(2, 7), (8, 10), (8, 13), (2, 10)], fill=(44, 45, 50), outline=(18, 18, 20))
    d.polygon([(8, 10), (14, 6), (14, 9), (8, 13)], fill=(32, 33, 37), outline=(18, 18, 20))
    d.line((5, 7, 8, 5), fill=(122, 126, 134))
    return icon


def wheel_icon():
    """A tyre around a spoked hub."""
    icon = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(icon)
    d.ellipse((1, 1, 14, 14), fill=(30, 30, 33), outline=(8, 8, 9))
    d.ellipse((4, 4, 11, 11), fill=(190, 194, 199), outline=(92, 96, 102))
    d.line((7, 5, 7, 10), fill=(92, 96, 102))
    d.line((5, 7, 10, 7), fill=(92, 96, 102))
    d.rectangle((7, 7, 8, 8), fill=(38, 39, 43))
    return icon


def axle_icon():
    """A copper shaft with an iron flange at each end, corner to corner."""
    icon = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(icon)
    d.line((3, 12, 12, 3), fill=(120, 66, 44), width=3)
    d.line((3, 11, 11, 3), fill=(216, 130, 88))
    for x, y in ((3, 12), (12, 3)):
        d.ellipse((x - 2, y - 2, x + 2, y + 2), fill=(200, 203, 208), outline=(72, 76, 84))
        d.point((x, y), fill=(72, 76, 84))
    return icon


def engine_icon():
    """An engine block with a rocker cover and a pulley."""
    icon = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(icon)
    d.rectangle((3, 3, 11, 5), fill=(170, 40, 36), outline=(70, 14, 14))
    d.rectangle((2, 6, 12, 13), fill=(146, 150, 158), outline=(52, 55, 62))
    for x in (4, 7, 10):
        d.line((x, 7, x, 12), fill=(96, 100, 108))
    d.ellipse((10, 8, 15, 13), fill=(52, 55, 62), outline=(22, 23, 27))
    d.point((12, 10), fill=(206, 210, 214))
    d.rectangle((5, 1, 7, 2), fill=(52, 55, 62))
    return icon


def paint_texture(texture):
    """Only the white bodywork, which the game tints with the colour of a dye."""
    mask = Image.new("RGBA", texture.size, (0, 0, 0, 0))
    for x in range(texture.width):
        for y in range(texture.height):
            pixel = texture.getpixel((x, y))
            if pixel[3] and any(all(abs(c - h) <= 3 for c, h in zip(pixel[:3], paint)) for paint in (BODY, CLADDING)):
                mask.putpixel((x, y), pixel)
    return mask


def lights_texture(texture, parts, offsets):
    """Just the lamp reflectors and the tail lights, to be drawn at full brightness when lit."""
    mask = Image.new("RGBA", texture.size, (0, 0, 0, 0))
    for part in parts:
        if not part.name.startswith(("face_", "fog_lamp_", "tail_light_")):
            continue
        x0, x1, y0, y1, z0, z1 = part.bounds
        dx, dy, dz = round(x1 - x0), round(y1 - y0), round(z1 - z0)
        u, v = offsets[part.name]
        for px in range(u, u + 2 * (dx + dz)):
            for py in range(v, v + dy + dz):
                r, g, b, a = texture.getpixel((px, py))
                if a and all(abs(c - h) <= 8 for c, h in zip((r, g, b), HEADLIGHT)):
                    mask.putpixel((px, py), (255, 250, 220, 255))
                elif a and r > 150 and g < 60 and b < 60:
                    mask.putpixel((px, py), (255, 36, 28, 255))
    return mask


def main():
    everything = body + glass + wheels + column + steering
    names = [part.name for part in everything]
    assert len(names) == len(set(names)), "duplicate box name"
    problems = check_z_fighting(everything)
    assert not problems, "coplanar faces:\n" + "\n".join(problems)

    offsets, height = pack(everything)
    texture = Image.new("RGBA", (ATLAS_W, height), (0, 0, 0, 0))
    for part in everything:
        paint_box(texture, offsets[part.name], part)

    (ASSETS / "textures/entity").mkdir(parents=True, exist_ok=True)
    (ASSETS / "textures/item").mkdir(parents=True, exist_ok=True)
    texture.save(ASSETS / "textures/entity/delica.png")
    lights_texture(texture, everything, offsets).save(ASSETS / "textures/entity/delica_lights.png")
    paint_texture(texture).save(ASSETS / "textures/entity/delica_paint.png")
    item_icon().save(ASSETS / "textures/item/delica.png")
    for name, liquid in (("biofuel", (174, 218, 150)), ("crude_oil", (34, 28, 32)), ("gasoline", (118, 22, 44))):
        bucket_icon(liquid).save(ASSETS / f"textures/item/{name}_bucket.png")
    chain_icon().save(ASSETS / "textures/item/snow_chain.png")
    for name, icon in (("rubber", rubber_icon()), ("wheel", wheel_icon()), ("axle", axle_icon()), ("engine", engine_icon())):
        icon.save(ASSETS / f"textures/item/{name}.png")
    for path, image in (("textures/gui/container/delica.png", inventory_background()),
                        ("textures/mob_effect/nos.png", effect_icon())):
        (ASSETS / path).parent.mkdir(parents=True, exist_ok=True)
        image.save(ASSETS / path)
    (ASSETS / "textures/gui/sprites/hud").mkdir(parents=True, exist_ok=True)
    for name, filled_from in (("full", 0), ("half", 4), ("empty", 9)):
        fuel_sprite(filled_from).save(ASSETS / f"textures/gui/sprites/hud/fuel_{name}.png")
    item_icon().resize((128, 128), Image.NEAREST).save(ASSETS / "icon.png")

    JAVA_OUT.parent.mkdir(parents=True, exist_ok=True)
    JAVA_OUT.write_text(f"""// Generated by tools/generate_model.py - do not edit by hand.
package io.github.mircopergreffi.delicacraft.client;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

public final class DelicaModelLayers {{
	private DelicaModelLayers() {{
	}}

{body_layer(body, offsets, height)}

{java_layer("createGlass", glass, offsets, height)}

{wheel_layer(wheels, offsets, height)}

	private static void add(PartDefinition root, String name, int u, int v, float x, float y, float z, float width, float height, float depth,
			float grow, PartPose pose) {{
		root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, width, height, depth, new CubeDeformation(grow)), pose);
	}}
}}
""", encoding="utf-8", newline="\n")
    print(f"{len(body)} body, {len(glass)} glass, {len(wheels)} wheel boxes, atlas {ATLAS_W}x{height}")


if __name__ == "__main__":
    main()
