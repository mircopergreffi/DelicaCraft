#!/usr/bin/env python3
"""Generates the Delica entity model, its texture, and the item/mod icons.

Edit the box list below, then run:  python tools/generate_model.py   (needs Pillow)

Coordinates are in model pixels (16 px = 1 block), relative to the entity's feet:
  x: positive towards the vehicle's LEFT
  y: positive UP from the ground
  z: positive towards the FRONT
"""
import zlib
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
JAVA_OUT = ROOT / "src/client/java/io/github/mircopergreffi/delicacraft/client/DelicaModelLayers.java"
ASSETS = ROOT / "src/main/resources/assets/delicacraft"
ATLAS_W = 512

# --------------------------------------------------------------------- palette
GREEN = (31, 84, 66)
SILVER = (172, 178, 182)
STRIPE = (214, 219, 220)
TRIM = (38, 39, 43)
TYRE = (27, 27, 29)
HUB = (190, 194, 199)
INTERIOR = (84, 82, 88)
DASH = (52, 52, 58)
FABRIC = (72, 76, 104)
FABRIC_ACCENT = (150, 62, 78)
CHROME = (206, 210, 214)
HEADLIGHT = (255, 246, 200)
AMBER = (240, 150, 30)
RED = (186, 28, 28)
WHITE = (236, 236, 232)

FONT = {  # 5-pixel-tall letters
    "4": ["101", "101", "111", "001", "001"],
    "W": ["10001", "10001", "10101", "10101", "01010"],
    "D": ["110", "101", "101", "101", "110"],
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


def two_tone(y):
    if y < 18:
        return SILVER
    if y < 19:
        return STRIPE
    return GREEN


def side_paint(x, y, z, face):
    if inward(x, face):
        return shade(INTERIOR, x, y, z)
    colour = two_tone(y)
    if face in ("left", "right"):
        iz = int(z // 1)
        if y >= 12 and iz in (16, 3, -12):  # door seams
            colour = tuple(c * 6 // 10 for c in colour)
        if 21 <= y < 23 and iz in (5, 6, 7, -10, -9, -8):  # door handles
            colour = TRIM
        # "4WD" reads front-to-back on the left side and back-to-front on the right
        u = (2 - iz) if face == "left" else (iz + 11)
        if lettering(u, 16 - int(y // 1), "4WD"):
            colour = GREEN
    return shade(colour, x, y, z)


def body_paint(x, y, z, face):
    return shade(two_tone(y), x, y, z)


def front_paint(x, y, z, face):
    if face != "front":
        return body_paint(x, y, z, face)
    ax = abs(x)
    if 15 <= y < 21 and ax < 7:  # grille
        return shade(CHROME if int(y) % 2 == 0 or ax < 1 else TRIM, x, y, z)
    if 15 <= y < 21 and 8 <= ax < 15:  # headlights
        if y < 16 or y >= 20 or ax < 9 or ax >= 14:
            return shade(CHROME, x, y, z)
        return shade(HEADLIGHT, x, y, z, 3)
    return body_paint(x, y, z, face)


def nose_paint(x, y, z, face):
    if face == "front" and 15 <= y < 21:
        return shade(AMBER, x, y, z)
    return side_paint(x, y, z, face)


def tailgate_paint(x, y, z, face):
    if face == "front":
        return shade(INTERIOR, x, y, z)
    if face == "rear" and 21 <= y < 22 and 7 <= x < 13:
        return shade(TRIM, x, y, z)
    return body_paint(x, y, z, face)


def tail_light(x, y, z, face):
    if y >= 24:
        return shade(RED, x, y, z)
    if y >= 20:
        return shade(AMBER, x, y, z)
    return shade(WHITE if y < 18 else RED, x, y, z)


def rear_bumper(x, y, z, face):
    if face == "rear" and 9 <= y < 12 and -14 <= x < -4:  # blank number plate
        return shade(TRIM if int(y) == 10 and int(x) % 2 == 0 else WHITE, x, y, z, 2)
    return shade(TRIM, x, y, z)


def roof_paint(x, y, z, face):
    if face == "bottom":
        return shade((168, 164, 156), x, y, z, 3)
    return shade(GREEN, x, y, z)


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
    cz = 24 if z > 0 else -22
    return shade(hubcap(z - cz, y - 7), x, y, z, 3)


def spare_paint(x, y, z, face):
    return shade(hubcap((x + 3) * 0.75, (y - 20) * 0.75), x, y, z, 3)


def glass_paint(x, y, z, face):
    streak = int(y + z + abs(x)) % 17 < 2
    return (200, 225, 238, 90) if streak else (110, 160, 190, 55)


# ------------------------------------------------------------------- geometry
body, glass = [], []


def box(name, x0, x1, y0, y1, z0, z1, paint, group=body):
    assert x1 > x0 and y1 > y0 and z1 > z0, name
    group.append((name, (x0, x1, y0, y1, z0, z1), paint))


def pair(name, x0, x1, y0, y1, z0, z1, paint, group=body):
    """A box on the left side plus its mirror image on the right."""
    box(name + "_l", x0, x1, y0, y1, z0, z1, paint, group)
    box(name + "_r", -x1, -x0, y0, y1, z0, z1, paint, group)


# Wheels: stacked slices make a pixelated circle
for axle, cz in (("front", 24), ("rear", -22)):
    for i, (y0, y1, half) in enumerate(((0, 2, 4), (2, 4, 6), (4, 10, 7), (10, 12, 6), (12, 14, 4))):
        pair(f"wheel_{axle}{i}", 13, 19, y0, y1, cz - half, cz + half, tyre_paint)
    pair(f"hub_{axle}", 19, 20, 4, 10, cz - 3, cz + 3, hub_paint)
    pair(f"arch_{axle}_top", 18, 19, 15, 17, cz - 9, cz + 9, flat(TRIM))
    pair(f"arch_{axle}_back", 18, 19, 9, 15, cz - 9, cz - 8, flat(TRIM))
    pair(f"arch_{axle}_fore", 18, 19, 9, 15, cz + 8, cz + 9, flat(TRIM))

# Chassis and floor
box("chassis", -12, 12, 6, 9, -32, 30, flat(TRIM))
box("floor", -16, 16, 9, 13, -34, 22, flat((62, 60, 64)))
box("engine", -12, 12, 9, 19, 23, 31, flat((30, 30, 33)))
pair("step", 16, 20, 7, 9, -13, 15, flat(TRIM))

# Side walls below the windows
pair("side_rear", 16, 18, 10, 24, -36, -30, side_paint)
pair("side_rear_arch", 16, 18, 15, 24, -30, -14, side_paint)
pair("side_mid", 16, 18, 10, 24, -14, 16, side_paint)
pair("side_front_arch", 16, 18, 15, 24, 16, 26, side_paint)
pair("side_fender", 16, 18, 15, 22, 26, 32, side_paint)
pair("side_nose", 16, 18, 10, 22, 32, 35, nose_paint)

# Nose
box("hood_back", -16, 16, 20, 23, 26, 30, body_paint)
box("hood_front", -16, 16, 19, 22, 30, 32, body_paint)
box("face", -16, 16, 10, 22, 32, 35, front_paint)
box("bumper_front", -19, 19, 8, 13, 35, 37, flat(SILVER))

# Bull bar
pair("bar_post", 7, 9, 7, 22, 37, 39, flat(TRIM))
box("bar_mid", -7, 7, 18, 20, 37, 39, flat(TRIM))
pair("bar_end", 9, 15, 18, 20, 37, 39, flat(TRIM))
pair("fog_lamp", 10, 14, 14, 18, 37, 38, flat(HEADLIGHT, 3))

# Dashboard and steering wheel (right-hand drive, like the Japanese original)
box("dashboard", -16, 16, 13, 25, 22, 26, flat(DASH))
box("wheel_top", -12, -4, 25, 26, 20, 21, flat(TRIM))
box("wheel_bottom", -12, -4, 20, 21, 20, 21, flat(TRIM))
box("wheel_side_a", -12, -11, 21, 25, 20, 21, flat(TRIM))
box("wheel_side_b", -5, -4, 21, 25, 20, 21, flat(TRIM))
box("wheel_spoke", -11, -5, 22, 23, 20, 21, flat(TRIM))
box("wheel_column", -9, -7, 22, 23, 21, 22, flat(TRIM))

# Seats, three rows of two
for row, hip in (("front", 11), ("middle", -5), ("rear", -21)):
    pair(f"seat_{row}_base", 2, 14, 13, 15, hip - 4, hip + 5, seat_paint)
    pair(f"seat_{row}_back", 2, 14, 15, 29, hip - 5, hip - 3, seat_paint)
    pair(f"seat_{row}_head", 5, 11, 29, 33, hip - 5, hip - 3, seat_paint)

# Pillars
pair("pillar_d", 16, 18, 24, 37, -36, -32, side_paint)
pair("pillar_c", 16, 18, 24, 37, -14, -11, side_paint)
pair("pillar_b", 16, 18, 24, 37, 3, 6, side_paint)
pair("pillar_a_low", 16, 18, 24, 28, 22, 26, side_paint)
pair("pillar_a_mid", 16, 18, 28, 33, 20, 24, side_paint)
pair("pillar_a_top", 16, 18, 33, 37, 18, 22, side_paint)

# Tail
box("tailgate", -16, 16, 10, 24, -36, -34, tailgate_paint)
box("bumper_rear", -19, 19, 8, 12, -39, -36, rear_bumper)
pair("tail_light", 13, 18, 16, 30, -37, -36, tail_light)

# Spare wheel on the back door
for i, (y0, y1, half) in enumerate(((12, 14, 4), (14, 16, 6), (16, 24, 8), (24, 26, 6), (26, 28, 4))):
    box(f"spare{i}", -3 - half, -3 + half, y0, y1, -40, -36, tyre_paint)
box("spare_cover", -7, 1, 16, 24, -41, -40, spare_paint)

# Rear ladder
box("ladder_rail_a", 7, 8, 14, 41, -38, -37, flat(CHROME))
box("ladder_rail_b", 11, 12, 14, 41, -38, -37, flat(CHROME))
for i, y in enumerate((17, 22, 27, 32, 37)):
    box(f"ladder_rung{i}", 8, 11, y, y + 1, -38, -37, flat(CHROME))

# Mirrors
pair("mirror_arm", 18, 20, 25, 26, 21, 22, flat(TRIM))
pair("mirror", 20, 23, 23, 30, 20, 23, flat(GREEN))

# Roof and roof rack
box("roof", -18, 18, 37, 40, -36, 20, roof_paint)
box("roof_visor", -16, 16, 37, 39, 20, 22, roof_paint)
pair("rail", 13, 15, 41, 42, -32, 14, flat(TRIM))
for i, z in enumerate((-32, -10, 12)):
    pair(f"rail_foot{i}", 13, 15, 40, 41, z, z + 2, flat(TRIM))
for i, z in enumerate((-30, -8, 10)):
    box(f"rack_bar{i}", -13, 13, 41, 42, z, z + 2, flat(TRIM))

# Glass
box("windshield_low", -16, 16, 25, 28, 24, 25, glass_paint, glass)
box("windshield_mid", -16, 16, 28, 33, 22, 23, glass_paint, glass)
box("windshield_top", -16, 16, 33, 37, 20, 21, glass_paint, glass)
box("rear_window", -16, 16, 24, 37, -36, -35, glass_paint, glass)
pair("window_rear", 16, 17, 24, 37, -32, -14, glass_paint, glass)
pair("window_middle", 16, 17, 24, 37, -11, 3, glass_paint, glass)
pair("window_front", 16, 17, 24, 37, 6, 18, glass_paint, glass)
pair("window_quarter_a", 16, 17, 24, 33, 18, 20, glass_paint, glass)
pair("window_quarter_b", 16, 17, 24, 28, 20, 22, glass_paint, glass)


# ------------------------------------------------------------ packing, output
def pack(boxes):
    """Shelf-packs the unwrapped boxes, tallest first. Returns {name: (u, v)}."""
    sizes = []
    for name, (x0, x1, y0, y1, z0, z1), _ in boxes:
        dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
        sizes.append((dz + dy, 2 * (dx + dz), name))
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


def paint_box(image, offset, bounds, paint):
    """Fills the six faces following the UV layout of vanilla's ModelPart.Cube.

    The renderer flips x and y (as vanilla does), so model x = -x and model y = -y.
    """
    x0, x1, y0, y1, z0, z1 = bounds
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
                image.putpixel((fu + i, fv + j), paint(*point(i + 0.5, j + 0.5), face))


def java_layer(method, boxes, offsets, height):
    lines = [f"\tpublic static LayerDefinition {method}() {{",
             "\t\tMeshDefinition mesh = new MeshDefinition();",
             "\t\tPartDefinition root = mesh.getRoot();"]
    for name, (x0, x1, y0, y1, z0, z1), _ in boxes:
        u, v = offsets[name]
        lines.append(f'\t\tadd(root, "{name}", {u}, {v}, {-x1}, {-y1}, {z0}, {x1 - x0}, {y1 - y0}, {z1 - z0});')
    lines += [f"\t\treturn LayerDefinition.create(mesh, {ATLAS_W}, {height});", "\t}"]
    return "\n".join(lines)


def check_z_fighting(boxes):
    """Two boxes sharing a face plane (same direction, overlapping area) would flicker."""
    problems = []
    for a, (na, ba, _) in enumerate(boxes):
        for nb, bb, _ in boxes[a + 1:]:
            for axis in range(3):
                others = [i for i in range(3) if i != axis]
                overlap = all(min(ba[2 * i + 1], bb[2 * i + 1]) > max(ba[2 * i], bb[2 * i]) for i in others)
                if overlap and (ba[2 * axis] == bb[2 * axis] or ba[2 * axis + 1] == bb[2 * axis + 1]):
                    problems.append(f"{na} / {nb} on {'xyz'[axis]}")
    return problems


def item_icon():
    icon = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(icon)
    d.rectangle((2, 3, 10, 3), fill=TRIM)  # roof rack
    d.polygon([(1, 4), (11, 4), (13, 8), (14, 8), (14, 12), (1, 12)], fill=GREEN)
    d.rectangle((2, 5, 4, 7), fill=(150, 200, 225))
    d.rectangle((6, 5, 8, 7), fill=(150, 200, 225))
    d.polygon([(10, 5), (11, 5), (12, 7), (10, 7)], fill=(150, 200, 225))
    d.rectangle((1, 10, 14, 11), fill=SILVER)
    d.point((14, 9), fill=HEADLIGHT)
    d.point((1, 8), fill=RED)
    for x in (3, 10):
        d.rectangle((x, 11, x + 2, 13), fill=TYRE)
        d.point((x + 1, 12), fill=HUB)
    return icon


def main():
    everything = body + glass
    names = [n for n, _, _ in everything]
    assert len(names) == len(set(names)), "duplicate box name"
    problems = check_z_fighting(everything)
    assert not problems, "coplanar faces:\n" + "\n".join(problems)

    offsets, height = pack(everything)
    texture = Image.new("RGBA", (ATLAS_W, height), (0, 0, 0, 0))
    for name, bounds, paint in everything:
        paint_box(texture, offsets[name], bounds, paint)

    (ASSETS / "textures/entity").mkdir(parents=True, exist_ok=True)
    (ASSETS / "textures/item").mkdir(parents=True, exist_ok=True)
    texture.save(ASSETS / "textures/entity/delica.png")
    item_icon().save(ASSETS / "textures/item/delica.png")
    item_icon().resize((128, 128), Image.NEAREST).save(ASSETS / "icon.png")

    JAVA_OUT.parent.mkdir(parents=True, exist_ok=True)
    JAVA_OUT.write_text(f"""// Generated by tools/generate_model.py - do not edit by hand.
package io.github.mircopergreffi.delicacraft.client;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

public final class DelicaModelLayers {{
	private DelicaModelLayers() {{
	}}

{java_layer("createBody", body, offsets, height)}

{java_layer("createGlass", glass, offsets, height)}

	private static void add(PartDefinition root, String name, int u, int v, float x, float y, float z, float width, float height, float depth) {{
		root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, width, height, depth), PartPose.ZERO);
	}}
}}
""", encoding="utf-8", newline="\n")
    print(f"{len(body)} body boxes, {len(glass)} glass boxes, atlas {ATLAS_W}x{height}")


if __name__ == "__main__":
    main()
