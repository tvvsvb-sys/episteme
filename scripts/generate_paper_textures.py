#!/usr/bin/env python3
"""Generate the seamless, colour-neutral paper surfaces used by ReaderTexture.

Everything is synthesised here from seeded noise, so the results carry no
third-party licence. Tiles repeat without a seam by construction: grain is
filtered in the frequency domain, whose boundary is periodic, and fibres are
stamped with wrap-around indexing.

A tile holds grain only. The paper colour is the page colour of the ReaderTheme,
so every surface works with every colour. The reader multiplies textures over
light pages and screens them over dark ones, hence two tiles per surface: grain
darkens a near-white tile, or lightens a near-black one.

    python3 scripts/generate_paper_textures.py              # write all copies
    python3 scripts/generate_paper_textures.py --check      # verify committed tiles
    python3 scripts/generate_paper_textures.py --preview out.png

Needs numpy and Pillow (with WebP).
"""

from __future__ import annotations

import argparse
import io
import pathlib
import re
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
# Android reads assets, desktop reads the classpath, iOS reads compose resources.
OUTPUT_DIRS = (
    ROOT / "app/src/main/assets/textures",
    ROOT / "desktopApp/src/desktopMain/resources/textures",
    ROOT / "shared/src/mobileMain/composeResources/drawable",
)
COLOURS_FILE = ROOT / "shared/src/commonMain/kotlin/com/aryan/reader/shared/ReaderPaperModels.kt"
MAX_BYTES = 80 * 1024
MIN_CONTRAST = 7.0  # WCAG AAA, for all but the outermost 1% of grain at full strength
MIN_GRAIN = 0.55  # L* spread at full strength, see grain(); fainter grain is lost to screen reflections.


def noise(n: int, seed: int, low: float, high: float, stretch: tuple[float, float] = (1, 1)) -> np.ndarray:
    """Periodic band-pass noise (mean 0, std 1); wavelengths low..high in pixels."""
    white = np.random.default_rng(seed).standard_normal((n, n))
    fy = np.fft.fftfreq(n)[:, None] * stretch[1]
    fx = np.fft.fftfreq(n)[None, :] * stretch[0]
    freq = np.hypot(fx, fy)
    band = np.exp(-((freq * low) ** 2)) - np.exp(-((freq * high) ** 2))
    out = np.fft.ifft2(np.fft.fft2(white) * band).real
    return (out - out.mean()) / out.std()


def relief(height: np.ndarray) -> np.ndarray:
    """Light a periodic height map from the top left."""
    shade = (height - np.roll(height, (1, 1), (0, 1))) + 0.5 * (height - np.roll(height, 1, 0))
    return shade / shade.std()


def fibres(n, seed, count, length, width, curl, spread=np.pi) -> np.ndarray:
    """Coverage 0..1 of curved fibres within `spread` radians of horizontal, wrapped at the edges."""
    rng = np.random.default_rng(seed)
    out = np.zeros((n, n))
    reach = int(np.ceil(width)) + 1
    oy, ox = np.mgrid[-reach:reach + 1, -reach:reach + 1]
    # One jittered cell per fibre: even coverage leaves no cluster to spot when the tile repeats.
    side = int(np.ceil(np.sqrt(count)))
    for cell in rng.permutation(side * side)[:count]:
        x = (cell % side + rng.uniform()) * n / side
        y = (cell // side + rng.uniform()) * n / side
        angle, turn = rng.uniform(-spread, spread), rng.normal(0, curl)
        steps, strength = rng.integers(*length), rng.uniform(0.6, 1)
        for i in range(steps):
            fade = np.sin(np.pi * (i + 1) / (steps + 1)) ** 0.5
            ix, iy = int(np.floor(x)), int(np.floor(y))
            distance = np.hypot(ox + ix - x, oy + iy - y)
            stamp = np.clip(width - distance + 0.5, 0, 1) * strength * fade
            rows, cols = (oy + iy) % n, (ox + ix) % n
            out[rows, cols] = np.maximum(out[rows, cols], stamp)
            x, y, angle = x + np.cos(angle), y + np.sin(angle), angle + turn
    return out


# Each surface returns signed relief: negative is a hollow or fibre, drawn darker on light
# paper and lighter on dark. Fibres stay long and faint; short bold ones read as punctuation.


def vellum(n):
    return 0.75 * noise(n, 11, 12, 44) + 0.6 * noise(n, 12, 3, 9)


def fine_tooth(n):
    return noise(n, 21, 4, 11) + 0.3 * noise(n, 22, 2, 4) - 3.0 * fibres(n, 23, 480, (12, 30), 0.8, 0.02)


def matte(n):
    """An even, sandy stipple with no fibre at all."""
    return noise(n, 31, 5, 8)


def recycled(n):
    """Pulp with plenty of short loose fibre and soft flecks."""
    return (0.6 * noise(n, 41, 4, 12) - 3.6 * fibres(n, 42, 700, (14, 32), 0.7, 0.012)
            + 2.6 * fibres(n, 43, 420, (14, 32), 0.7, 0.012) - 1.2 * fibres(n, 44, 90, (8, 14), 2.6, 0.0))


def cold_press(n):
    return np.tanh(relief(noise(n, 51, 9, 34) + 0.3 * noise(n, 52, 4, 9)) / 1.6) * 1.45 + 0.2 * noise(n, 53, 2, 6)


def cotton(n):
    """Matted felt: thousands of fine curly fibres pressed flat over one another."""
    mat = sum(fibres(n, seed, 1500, (30, 70), 0.7, 0.09) * sign for seed, sign in ((61, 1), (62, -1), (63, 1), (64, -1)))
    return 2.0 * mat + 0.45 * noise(n, 65, 24, 70) + 0.15 * noise(n, 66, 2, 5)


def laid(n):
    y, x = np.mgrid[0:n, 0:n]
    wander = 0.5 * noise(n, 71, 60, 160)
    wires = np.sin(2 * np.pi * (y + wander) / 8) * (1 + 0.25 * noise(n, 72, 4, 40, (0.15, 1)))
    chain = np.exp(-(((x % 128) - 64 + wander) / 1.8) ** 2)
    return wires - 1.5 * chain + 0.3 * noise(n, 73, 2, 8)


def linen(n):
    """Plain weave: warp and weft threads of uneven thickness pass over each other in turn."""
    y, x = np.mgrid[0:n, 0:n]
    pitch = 8
    weft = np.abs(np.sin(np.pi * y / pitch)) * (1 + 0.35 * noise(n, 81, 4, 60, (0.08, 1)))
    warp = np.abs(np.sin(np.pi * x / pitch)) * (1 + 0.35 * noise(n, 82, 4, 60, (1, 0.08)))
    over = (x // pitch + y // pitch) % 2 == 0
    return 1.6 * np.where(over, weft + 0.25 * warp, warp + 0.25 * weft) + 0.35 * noise(n, 83, 2, 6)


def kraft(n):
    """Machine-made: streaks and fibres run along the roll, with small soft flecks."""
    return (noise(n, 91, 7, 26, (0.07, 1)) + 0.2 * noise(n, 92, 3, 8)
            - 2.6 * fibres(n, 93, 260, (20, 48), 0.8, 0.008, 0.2)
            + 2.2 * fibres(n, 94, 200, (20, 48), 0.8, 0.008, 0.2)
            - 1.4 * fibres(n, 95, 130, (8, 14), 1.6, 0.0, 0.3))


def handmade(n):
    """Uneven sheet with fine scattered bast fibres."""
    return (0.35 * noise(n, 101, 18, 56) + 0.6 * noise(n, 102, 3, 8)
            - 3.8 * fibres(n, 103, 300, (26, 60), 0.75, 0.008)
            + 3.2 * fibres(n, 104, 220, (26, 60), 0.75, 0.008))


# file stem -> (label, height field, tile size, grain as L* spread at full strength).
# Fibrous surfaces get a larger tile, so no fibre is recognisable when it comes round again.
SURFACES = {
    "paper_vellum": ("Vellum", vellum, 512, 1.65),
    "paper_fine_tooth": ("Fine Tooth", fine_tooth, 512, 1.8),
    "paper_matte": ("Matte", matte, 512, 1.95),
    "paper_recycled": ("Recycled", recycled, 640, 1.75),
    "paper_cold_press": ("Cold Press", cold_press, 512, 1.9),
    "paper_cotton": ("Pressed Cotton", cotton, 512, 1.7),
    "paper_laid": ("Laid", laid, 512, 1.8),
    "paper_linen": ("Linen", linen, 512, 1.9),
    "paper_kraft": ("Kraft", kraft, 640, 1.85),
    "paper_handmade": ("Handmade", handmade, 704, 1.85),
}
LEVELS_PER_LSTAR = {False: 2.65, True: 2.75}  # sRGB levels, near white and near black


def render(stem: str, is_dark: bool) -> np.ndarray:
    _, make, size, strength = SURFACES[stem]
    height = make(size)
    height = (height - height.mean()) / height.std()
    height = 2.6 * np.tanh(height / 2.6)  # No grain mark strays far enough to look like ink.
    amplitude = strength * LEVELS_PER_LSTAR[is_dark] * height / height.std()
    level = amplitude.max()
    pixels = level - amplitude if is_dark else 255 - level + amplitude
    return np.clip(np.rint(pixels), 0, 255).astype(np.uint8)


def encode(tile: np.ndarray) -> bytes:
    out = io.BytesIO()
    # Below about q85 WebP's block edges leave a visible step at the wrap boundary.
    Image.fromarray(np.repeat(tile[..., None], 3, axis=2)).save(out, "WEBP", quality=90, method=6)
    return out.getvalue()


def decode(data: bytes) -> np.ndarray:
    return np.asarray(Image.open(io.BytesIO(data)).convert("RGB"))


def paper_colours() -> dict[str, tuple[np.ndarray, np.ndarray, bool]]:
    """Name -> (page, text, dark), read from the Kotlin enum so there is one list."""
    entry = re.compile(r'"([^"]+)", Color\(0xFF(\w{6})\), Color\(0xFF(\w{6})\)')
    found = {}
    for name, page, text in entry.findall(COLOURS_FILE.read_text(encoding="utf-8")):
        page, text = (np.array(list(bytes.fromhex(value)), float) for value in (page, text))
        found[name] = (page, text, bool(luminance(page) < luminance(text)))
    return found


def composite(tile: np.ndarray, page: np.ndarray, is_dark: bool, alpha: float) -> np.ndarray:
    """What the reader draws: multiply over light pages, screen over dark ones."""
    t, p = tile / 255.0, page / 255.0
    blended = 1 - (1 - t) * (1 - p) if is_dark else t * p
    return (p * (1 - alpha) + blended * alpha) * 255


def luminance(colour: np.ndarray) -> np.ndarray:
    c = np.asarray(colour) / 255.0
    linear = np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)
    return linear @ np.array([0.2126, 0.7152, 0.0722])


def text_contrast(tile, page, text, is_dark) -> float:
    """Text contrast against the darkest common grain (lightest on dark paper)."""
    ground = luminance(composite(tile, page, is_dark, 1.0)) + 0.05
    glyph = luminance(composite(tile, text, is_dark, 1.0)) + 0.05  # The texture covers glyphs too.
    if is_dark:
        return float(np.percentile(glyph, 1) / np.percentile(ground, 99))
    return float(np.percentile(ground, 1) / np.percentile(glyph, 99))


def grain(tile, page, is_dark, alpha=1.0) -> float:
    """Spread of CIE L* over the page after a 1.2 px blur.

    At reading distance the eye averages neighbouring pixels of a tablet screen, so
    pixel-fine noise scores well unblurred yet looks like a flat tint.
    """
    y = luminance(composite(tile, page, is_dark, alpha))
    lightness = np.where(y > 216 / 24389, 116 * np.cbrt(y) - 16, y * 24389 / 27)
    freq = np.hypot(*(np.fft.fftfreq(n)[(slice(None), None) if axis == 0 else (None, slice(None))]
                      for axis, n in enumerate(lightness.shape)))
    blur = np.exp(-2 * (np.pi * freq * 1.2) ** 2)
    return float(np.fft.ifft2(np.fft.fft2(lightness) * blur).real.std())


def seam_ratio(tile: np.ndarray) -> float:
    """Step across the wrap edge relative to the largest step between interior neighbours."""
    grey = tile.astype(float).mean(axis=2)
    ratios = []
    for axis in (0, 1):
        steps = np.abs(np.roll(grey, -1, axis) - grey).mean(axis=1 - axis)
        ratios.append(steps[-1] / steps[:-1].max())
    return max(ratios)


def problems(name: str, data: bytes, is_dark: bool) -> list[str]:
    tile = decode(data)
    papers = [paper for paper in paper_colours().values() if paper[2] == is_dark]
    seam = seam_ratio(tile)
    contrast = min(text_contrast(tile, page, text, is_dark) for page, text, _ in papers)
    spread = min(grain(tile, page, is_dark) for page, _, _ in papers)
    print(f"{name}: {len(data) / 1024:.1f} KiB, seam {seam:.2f}, worst contrast {contrast:.1f}:1, faintest grain {spread:.2f}")
    checks = {
        f"{len(data)} bytes is over {MAX_BYTES}": len(data) > MAX_BYTES,
        f"visible seam (ratio {seam:.2f})": seam > 1.05,
        f"text contrast {contrast:.1f} is below {MIN_CONTRAST}": contrast < MIN_CONTRAST,
        f"grain {spread:.2f} is too faint": spread < MIN_GRAIN,
    }
    return [f"{name}: {problem}" for problem, failed in checks.items() if failed]


def font(name: str, size: int):
    path = pathlib.Path("/usr/share/fonts/truetype/dejavu") / name
    return ImageFont.truetype(path, size) if path.exists() else ImageFont.load_default(size)


def committed(stem: str, is_dark: bool) -> np.ndarray:
    return decode((OUTPUT_DIRS[0] / f"{stem}{'_dark' if is_dark else ''}.webp").read_bytes())


def preview(path: pathlib.Path, alpha: float) -> None:
    """Every surface on every colour at 1:1 pixels, with sample text."""
    width, height, left, top = 250, 190, 190, 60
    colours = paper_colours()
    sheet = Image.new("RGB", (left + width * len(colours), top + height * len(SURFACES)), "#777777")
    draw = ImageDraw.Draw(sheet)
    for column, name in enumerate(colours):
        draw.text((left + column * width + 8, 20), name, "white", font("DejaVuSans-Bold.ttf", 20))
    for row, (stem, (label, *_)) in enumerate(SURFACES.items()):
        draw.text((10, top + row * height + 70), label, "white", font("DejaVuSans-Bold.ttf", 20))
        tiles = {is_dark: committed(stem, is_dark) for is_dark in (False, True)}
        for column, (page, text, is_dark) in enumerate(colours.values()):
            cell = Image.new("RGB", (width - 4, height - 4), tuple(int(v) for v in page))
            ink = tuple(int(v) for v in text)
            pen = ImageDraw.Draw(cell)
            pen.text((14, 12), "3x + 7 = 22", ink, font("DejaVuSerif.ttf", 24))
            pen.multiline_text((14, 50), "Small print: café, i; j.\nShow your working.", ink, font("DejaVuSerif.ttf", 15), spacing=6)
            tile = tiles[is_dark][: height - 4, : width - 4]
            out = composite(tile, np.asarray(cell, float), is_dark, alpha)
            sheet.paste(Image.fromarray(np.rint(out).astype(np.uint8)), (left + column * width, top + row * height))
    sheet.save(path)
    print(f"preview: {path}")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--check", action="store_true", help="verify committed tiles without writing")
    parser.add_argument("--preview", type=pathlib.Path, help="write a surface by colour grid to this path")
    parser.add_argument("--strength", type=float, default=1.0, help="texture strength for --preview")
    args = parser.parse_args()
    if args.preview:
        preview(args.preview, args.strength)
        return 0

    failures = []
    for stem in SURFACES:
        for is_dark in (False, True):
            name = f"{stem}{'_dark' if is_dark else ''}"
            paths = [directory / f"{name}.webp" for directory in OUTPUT_DIRS]
            if not args.check:
                data = encode(render(stem, is_dark))
                for path in paths:
                    path.write_bytes(data)
            copies = {path.read_bytes() for path in paths}
            if len(copies) != 1:
                failures.append(f"{name}: platform copies differ")
            failures += problems(name, copies.pop(), is_dark)
    for failure in failures:
        print(f"FAIL {failure}", file=sys.stderr)
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
