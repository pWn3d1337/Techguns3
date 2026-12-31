"""Make the deepslate and bedrock ore cluster textures from the stone ones.

The stone clusters (Techguns 2, 32x32, 4 animation frames) all sit on the same stone picture. It is rebuilt from the
most frequent color per pixel over all clusters and frames, then replaced by vanilla's deepslate or bedrock (16x16,
doubled like the old stone was): ore pixels stay, the soft shadow and glow around them is applied to the new ground.
Nether crystal sits in netherrack and only has a bedrock variant; its crystals are told apart by their color.

usage: python tools/ore_cluster_variant_textures.py <folder or client jar with vanilla's deepslate.png and bedrock.png>

Needs Pillow and numpy. Writes textures/block/<deepslate|bedrock>_ore_cluster_<name>.png and the .mcmeta files.
"""
import io
import shutil
import sys
import zipfile
from collections import Counter
from pathlib import Path

import numpy as np
from PIL import Image

NAMES = ["coal", "common_metal", "rare_metal", "shiny_metal", "uranium", "common_gem", "shiny_gem", "oil"]
BLOCKS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/techguns/textures/block"
SIZE = 32
FRAMES = 4
# the old stone's darkest, brightest and main gray
STONE_MIN, STONE_MAX, STONE_GRAY = 102, 145, 127
# color distance to the stone: below LOW it is stone (maybe shaded), above HIGH it is ore
LOW, HIGH = 28.0, 70.0
# coal is just darkened stone, without a color of its own: on the darker rocks it needs more contrast to stand out
SHADE_ONLY = {"coal"}


def ground(source: str, name: str) -> np.ndarray:
    path = Path(source)
    if path.is_dir():
        image = Image.open(path / f"{name}.png")
    else:
        with zipfile.ZipFile(path) as jar:
            image = Image.open(io.BytesIO(jar.read(f"assets/minecraft/textures/block/{name}.png")))
    return np.asarray(image.convert("RGB").resize((SIZE, SIZE), Image.NEAREST)).astype(float)


def load(name: str) -> np.ndarray:
    return np.asarray(Image.open(BLOCKS / f"ore_cluster_{name}.png").convert("RGB")).reshape(FRAMES, SIZE, SIZE, 3).astype(float)


def common_stone(clusters: np.ndarray) -> np.ndarray:
    stone = np.zeros((SIZE, SIZE, 3))
    # the old stone was 16x16 too: one color per 2x2 pixels
    for y in range(0, SIZE, 2):
        for x in range(0, SIZE, 2):
            colors = Counter(c for c in map(tuple, clusters[:, :, y:y + 2, x:x + 2].reshape(-1, 3)) 
                             if STONE_MIN <= min(c) and max(c) <= STONE_MAX and max(c) - min(c) <= 2)
            # cells that ore covers in every cluster: plain mid gray
            stone[y:y + 2, x:x + 2] = colors.most_common(1)[0][0] if colors else STONE_GRAY
    return stone


def close_gaps(mask: np.ndarray) -> np.ndarray:
    """Stone colored pixels enclosed by ore (at least 6 of 8 neighbors) belong to the ore."""
    padded = np.pad(mask, 1)
    around = sum(np.roll(padded, (dy, dx), (0, 1)) for dy in (-1, 0, 1) for dx in (-1, 0, 1) if dy or dx)[1:-1, 1:-1]
    return np.where(around >= 6, 1.0, mask)


def convert(frame: np.ndarray, stone: np.ndarray, rock: np.ndarray) -> np.ndarray:
    ore = np.clip((np.abs(frame - stone).max(-1) - LOW) / (HIGH - LOW), 0, 1)
    ore = close_gaps(ore)[..., None]
    shaded = np.where(frame <= stone, rock * frame / stone, rock + (frame - stone) * (255 - rock) / (255 - stone))
    return shaded * (1 - ore) + frame * ore


def convert_shade(frame: np.ndarray, stone: np.ndarray, rock: np.ndarray) -> np.ndarray:
    return rock * np.clip(0.2 + (frame / stone - 0.35) * 1.55, 0.12, 1.0)


def convert_shade_bedrock(frame: np.ndarray, stone: np.ndarray, rock: np.ndarray) -> np.ndarray:
    """Bedrock has black patches of its own: lift them around the coal, and draw the lumps without its pattern."""
    shade = np.clip(0.2 + (frame / stone - 0.35) * 1.55, 0.12, 1.0)
    lump = np.clip((0.85 - shade) / 0.25, 0, 1)
    lifted = rock.mean() + 22 + (rock - rock.mean()) * 0.6
    return lifted * shade * (1 - lump) + rock.mean() * shade * 0.8 * lump


def convert_nether_crystal(frame: np.ndarray, rock: np.ndarray) -> np.ndarray:
    """The crystals are white to olive (green about as strong as red), the netherrack around them is red."""
    red, green = frame[..., 0], frame[..., 1]
    crystal = close_gaps(np.where((green >= red * 0.88) & (green > 60), 1.0, 0.0))
    padded = np.pad(crystal, 1)
    near = np.max([np.roll(padded, (dy, dx), (0, 1)) for dy in (-1, 0, 1) for dx in (-1, 0, 1)], axis=0)[1:-1, 1:-1]
    shadowed = rock * np.where(near > 0, 0.6, 1.0)[..., None]
    return np.where(crystal[..., None] > 0, frame, shadowed)


def save(ground_name: str, name: str, frames: list) -> None:
    target = BLOCKS / f"{ground_name}_ore_cluster_{name}.png"
    Image.fromarray(np.concatenate(frames).round().clip(0, 255).astype(np.uint8)).convert("RGBA").save(target)
    shutil.copyfile(BLOCKS / f"ore_cluster_{name}.png.mcmeta", f"{target}.mcmeta")
    print(target.name)


def main() -> None:
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    clusters = np.stack([load(name) for name in NAMES])
    stone = common_stone(clusters)
    for ground_name in ("deepslate", "bedrock"):
        rock = ground(sys.argv[1], ground_name)
        for name, frames in zip(NAMES, clusters):
            convert_frame = convert if name not in SHADE_ONLY else convert_shade_bedrock if ground_name == "bedrock" else convert_shade
            save(ground_name, name, [convert_frame(frame, stone, rock) for frame in frames])
    bedrock = ground(sys.argv[1], "bedrock")
    save("bedrock", "nether_crystal", [convert_nether_crystal(frame, bedrock) for frame in load("nether_crystal")])


if __name__ == "__main__":
    main()
