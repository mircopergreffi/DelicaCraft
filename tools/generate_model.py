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


def rear_bumper(x, y, z, face):
    if face == "rear" and 9 <= y < 11 and -6 <= x < 6:  # number plate
        return shade(TRIM if int(y) == 9 and int(x) % 3 == 0 else BODY, x, y, z, 2)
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


def tyre_paint(x, y, z, face):
    groove = face not in ("left", "right") and int(z) % 3 == 0
    return shade((14, 14, 15) if groove else TYRE, x, y, z, 3)


def hubcap(u, v):
    """Colour of a hub cap at offset (u, v) from its centre."""
    ring = max(abs(u), abs(v))
    return TRIM if ring < 1 or 1 < ring < 2 else HUB


def hub_paint(x, y, z, face):
    cz = 23 if z > 0 else -22
    return shade(hubcap(z - cz, y - 7), x, y, z, 3)


def glass_paint(x, y, z, face):
    streak = int(y + z + abs(x)) % 19 < 2
    return (190, 215, 232, 80) if streak else (60, 92, 118, 55)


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
box("dashboard", -16, 16, 13, 24, 20, 25, flat(DASH))
box("wheel_top", -12, -4, 25, 26, 18, 19, flat(TRIM))
box("wheel_bottom", -12, -4, 20, 21, 18, 19, flat(TRIM))
box("wheel_side_a", -12, -11, 21, 25, 18, 19, flat(TRIM))
box("wheel_side_b", -5, -4, 21, 25, 18, 19, flat(TRIM))
box("wheel_spoke", -11, -5, 22, 23, 18, 19, flat(TRIM))
box("wheel_column", -9, -7, 22, 23, 19, 20, flat(TRIM))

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
pair("tail_light", 7, 18, 18, 24, -37, -36, tail_light)

# Rear ladder
box("ladder_rail_a", 12, 13, 24, 39, -38, -37, flat(CHROME))
box("ladder_rail_b", 16, 17, 24, 39, -38, -37, flat(CHROME))
for i, y in enumerate((26, 30, 34, 37)):
    box(f"ladder_rung{i}", 13, 16, y, y + 1, -38, -37, flat(CHROME))

# Big black door mirrors
pair("mirror_arm", 18, 19, 26, 27, 18, 20, flat(TRIM))
pair("mirror", 19, 23, 25, 32, 17, 21, flat(TRIM))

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
        dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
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
    dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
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


def check_z_fighting(boxes):
    """Two boxes sharing a face plane (same direction, overlapping area) would flicker."""
    problems = []
    straight = [part for part in boxes if not part.tilted]
    for i, a in enumerate(straight):
        for b in straight[i + 1:]:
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


def main():
    everything = body + glass + wheels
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
    item_icon().save(ASSETS / "textures/item/delica.png")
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

{java_layer("createBody", body, offsets, height)}

{java_layer("createGlass", glass, offsets, height)}

{java_layer("createWheels", wheels, offsets, height)}

	private static void add(PartDefinition root, String name, int u, int v, float x, float y, float z, float width, float height, float depth,
			float grow, PartPose pose) {{
		root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, width, height, depth, new CubeDeformation(grow)), pose);
	}}
}}
""", encoding="utf-8", newline="\n")
    print(f"{len(body)} body, {len(glass)} glass, {len(wheels)} wheel boxes, atlas {ATLAS_W}x{height}")


if __name__ == "__main__":
    main()
