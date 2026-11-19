"""Generates the metal storage block textures (block of <metal>, block of raw <metal>) and the uranium ingot from the
vanilla ones.

    python tools/storage_block_textures.py [<minecraft client jar>] [--preview <png>]

Each texture is a gradient map that copies vanilla's block-to-item relation: the brightness of every pixel of the vanilla
block (iron_block / raw_iron_block; copper_block / raw_copper_block for lead, gold_block / raw_copper_block for titanium,
diamond_block / raw_iron_block for uranium; iron_ingot for the uranium ingot) is shifted
down (darker metals) or scaled toward white (brighter metals) by how much darker or brighter the metal's Techguns item (its ingot,
its raw item) is than the matching vanilla item (iron_ingot, raw_iron, ...), median against median, and the Techguns
item's colour at that brightness gives the pixel. So the blocks keep the vanilla pixel layout
and contrast, stand to their items as iron_block stands to iron_ingot, and take the colours of the items they are made of.

Animated item textures (raw uranium's glow pulse) give animated results: one frame per item frame, with the item's
.mcmeta copied next to the generated texture. Transparent template pixels (the ingot's outline) stay transparent.

Without a jar argument the script takes the newest Minecraft client jar it finds in the Gradle caches. --preview writes
a contact sheet (per texture: ore, colour source item, generated texture, vanilla template) at 8x for checking the result.
Needs Pillow.
"""
import io
import pathlib
import shutil
import sys
import zipfile

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent
TEXTURES = ROOT / "src/main/resources/assets/techguns/textures"
VANILLA = "assets/minecraft/textures/"

# (vanilla block template, the vanilla item it is made of)
METAL = ("block/iron_block.png", "item/iron_ingot.png")
RAW = ("block/raw_iron_block.png", "item/raw_iron.png")
# lead and raw titanium take the copper blocks' pattern, titanium the gold block's, uranium the diamond block's
INGOT = ("item/iron_ingot.png", "item/raw_iron.png")
GOLD = ("block/gold_block.png", "item/gold_ingot.png")
COPPER = ("block/copper_block.png", "item/copper_ingot.png")
RAW_COPPER = ("block/raw_copper_block.png", "item/raw_copper.png")
DIAMOND = ("block/diamond_block.png", "item/diamond.png")
# (generated texture, template pair, Techguns colour source); paths below textures/, without .png
BLOCKS = [
    ("block/lead_block", COPPER, "item/lead_ingot.png"),
    ("block/raw_lead_block", RAW_COPPER, "item/raw_lead.png"),
    ("block/tin_block", METAL, "item/tin_ingot.png"),
    ("block/raw_tin_block", RAW, "item/raw_tin.png"),
    ("block/titanium_block", GOLD, "item/titanium_ingot.png"),
    ("block/raw_titanium_block", RAW_COPPER, "item/raw_titanium.png"),
    # uranium has no ingot texture of its own to take colours from: the ingot and both blocks use raw uranium's
    ("item/uranium_ingot", INGOT, "item/raw_uranium.png"),
    ("block/uranium_block", DIAMOND, "item/raw_uranium.png"),
    ("block/raw_uranium_block", RAW, "item/raw_uranium.png"),
]
# raw titanium's sparkle frames move a glint around the item; a block made from them would only flicker, so it stays still
STATIC = {"block/raw_titanium_block"}
# block -> (saturation factor, brightness factor, contrast factor above / below the mean brightness) applied after the
# gradient map: tin's pale tint is boosted and the block darkened a little, so it doesn't pass for an iron block;
# titanium's highlights are pushed up, so the gold block's shine stands out, and its darks (the edge) less so
TWEAKS = {"block/tin_block": (2.6, 0.92, 1.0, 1.0), "block/raw_tin_block": (1.8, 0.95, 1.0, 1.0),
          "block/titanium_block": (1.0, 1.04, 1.9, 1.45)}


def find_client_jar():
    caches = pathlib.Path.home() / ".gradle/caches"
    jars = sorted(caches.glob("neoformruntime/artifacts/minecraft_*_client.jar"), key=lambda p: p.stat().st_mtime)
    if not jars:
        sys.exit("no Minecraft client jar found in the Gradle caches; pass its path")
    return jars[-1]


def luminance(c):
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


def frames(image):
    """Splits a vertical animation strip into square frames."""
    w = image.width
    return [image.crop((0, i * w, w, (i + 1) * w)) for i in range(image.height // w)]


def opaque(image):
    return [p for p in image.get_flattened_data() if p[3] > 0]


def palette(image, steps=12):
    """(brightness, colour) pairs of the opaque pixels: `steps` bins by brightness, each averaged."""
    pixels = sorted(opaque(image), key=luminance)
    n = len(pixels)
    bins = []
    for i in range(steps):
        part = pixels[i * n // steps:max((i + 1) * n // steps, i * n // steps + 1)]
        colour = tuple(sum(p[k] for p in part) / len(part) for k in range(3))
        bins.append((luminance(colour), colour))
    return bins


def colour_at(bins, target):
    """The palette colour of brightness `target`: interpolated between the bins, scaled beyond the ends."""
    if target <= bins[0][0] or target >= bins[-1][0]:
        lum, colour = bins[0] if target <= bins[0][0] else bins[-1]
        return tuple(min(255, round(c * target / max(lum, 1))) for c in colour)
    for (l0, c0), (l1, c1) in zip(bins, bins[1:]):
        if l0 <= target <= l1:
            t = (target - l0) / (l1 - l0) if l1 > l0 else 0
            return tuple(round(a * (1 - t) + b * t) for a, b in zip(c0, c1))


def median_luminance(image):
    values = sorted(luminance(p) for p in opaque(image))
    return values[len(values) // 2]


def gradient_map(template, reference, source):
    """Recolours the template: its brightness, moved like source against reference median brightness, picks the source colour."""
    have, want = median_luminance(reference), median_luminance(source)
    if want <= have:
        def brightness(v):  # darker: shift down, so the template keeps its contrast
            return max(0.0, v - (have - want))
    else:
        def brightness(v):  # brighter: scale the distance to white, so light templates don't clip
            return 255 - (255 - v) * (255 - want) / (255 - have)
    bins = palette(source)
    out = Image.new("RGBA", template.size)
    out.putdata([colour_at(bins, brightness(luminance(p))) + (p[3],) if p[3] > 0 else (0, 0, 0, 0)
                  for p in template.get_flattened_data()])
    return out


def tweak(image, saturation, brightness, contrast_up, contrast_down):
    """Scales each pixel's distance from its grey (saturation), its grey's distance from the image's mean brightness
    (contrast, separately for lighter and darker pixels), then its brightness."""
    pixels = image.get_flattened_data()
    mean = sum(luminance(p) for p in opaque(image)) / len(opaque(image))

    def one(p):
        grey = luminance(p)
        shift = (grey - mean) * ((contrast_up if grey > mean else contrast_down) - 1)
        return tuple(max(0, min(255, round((grey + (c - grey) * saturation + shift) * brightness))) for c in p[:3]) + (p[3],)
    out = Image.new("RGBA", image.size)
    out.putdata([one(p) for p in pixels])
    return out


def generate(jar):
    written = []
    with zipfile.ZipFile(jar) as z:
        for name, (template_path, reference_path), source in BLOCKS:
            template = Image.open(io.BytesIO(z.read(VANILLA + template_path))).convert("RGBA")
            reference = Image.open(io.BytesIO(z.read(VANILLA + reference_path))).convert("RGBA")
            source_image = Image.open(TEXTURES / source).convert("RGBA")
            source_frames = frames(source_image)
            if name in STATIC:
                source_frames = source_frames[:1]
            block_frames = [gradient_map(template, reference, f) for f in source_frames]
            if name in TWEAKS:
                block_frames = [tweak(f, *TWEAKS[name]) for f in block_frames]
            strip = Image.new("RGBA", (16, 16 * len(block_frames)))
            for i, f in enumerate(block_frames):
                strip.paste(f, (0, 16 * i))
            target = TEXTURES / (name + ".png")
            strip.save(target)
            mcmeta = TEXTURES / (source + ".mcmeta")
            target_meta = target.with_name(target.name + ".mcmeta")
            if len(block_frames) > 1 and mcmeta.exists():
                shutil.copyfile(mcmeta, target_meta)
            elif target_meta.exists():
                target_meta.unlink()
            written.append((name, source, template_path))
            print("wrote", target.relative_to(ROOT), f"({len(block_frames)} frame(s))")
    return written


def preview(jar, written, path):
    scale = 8
    rows = []
    with zipfile.ZipFile(jar) as z:
        for name, source, template_path in written:
            metal = name.split("/")[-1].replace("raw_", "").replace("_block", "").replace("_ingot", "")
            rows.append([Image.open(TEXTURES / "block" / (metal + "_ore.png")).convert("RGBA"),
                         Image.open(TEXTURES / source).convert("RGBA"),
                         Image.open(TEXTURES / (name + ".png")).convert("RGBA"),
                         Image.open(io.BytesIO(z.read(VANILLA + template_path))).convert("RGBA")])
    cell = 17 * scale
    sheet = Image.new("RGBA", (cell * 4, cell * len(rows)), (60, 60, 60, 255))
    for y, row in enumerate(rows):
        for x, image in enumerate(row):
            first = image.crop((0, 0, image.width, image.width)).resize((16 * scale, 16 * scale), Image.NEAREST)
            sheet.alpha_composite(first, (x * cell, y * cell))
    sheet.save(path)
    print("wrote preview", path)


def main(args):
    preview_path = None
    if "--preview" in args:
        i = args.index("--preview")
        preview_path = args[i + 1]
        del args[i:i + 2]
    jar = pathlib.Path(args[0]) if args else find_client_jar()
    written = generate(jar)
    if preview_path:
        preview(jar, written, preview_path)


if __name__ == "__main__":
    main(sys.argv[1:])
