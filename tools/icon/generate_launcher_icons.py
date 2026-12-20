#!/usr/bin/env python3
"""Generate TypeMova flat Keycap-T launcher icon layers.

Source of truth for the glyph: art/launcher_icon/keycap_t_mask.png
(alpha mask extracted from the brand icon's green T-wave; see docs/ICON-SPEC.md).
Everything else (keycap outline, colours, padding) is drawn here so the icon
is reproducible without the original 3D render.

Usage (from repo root):  python3 tools/icon/generate_launcher_icons.py
Writes into app/src/main/res/... and art/launcher_icon/preview-*.png.
Requires Pillow only.
"""
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
MASK = ROOT / "art/launcher_icon/keycap_t_mask.png"
RES = ROOT / "app/src/main/res"

BG = (2, 6, 23, 255)          # #020617 deep navy (existing background)
KEYCAP_FILL = (20, 33, 92, 255)
KEYCAP_EDGE = (88, 112, 196, 255)
T_GREEN = (16, 185, 129, 255)  # flat emerald
MONO = (0, 0, 0, 255)          # Android themed icons tint by alpha
SS = 4                         # supersample factor


def glyph(width: int, colour) -> Image.Image:
    mask = Image.open(MASK).convert("RGBA")
    height = round(width * mask.height / mask.width)
    mask = mask.resize((width, height), Image.LANCZOS)
    out = Image.new("RGBA", (width, height), colour)
    out.putalpha(mask.getchannel("A"))
    return out


def compose(size: int, keycap_frac: float, mono: bool = False,
            background: bool = False, round_mask: bool = False) -> Image.Image:
    """One icon at `size` px. keycap_frac = keycap width / canvas width."""
    s = size * SS
    img = Image.new("RGBA", (s, s), BG if background else (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    kw = s * keycap_frac
    x0 = y0 = (s - kw) / 2
    radius = kw * 0.20
    edge = max(2, round(kw * (0.045 if mono else 0.028)))
    d.rounded_rectangle(
        [x0, y0, x0 + kw, y0 + kw], radius=radius,
        fill=None if mono else KEYCAP_FILL,
        outline=MONO if mono else KEYCAP_EDGE, width=edge,
    )
    t = glyph(round(kw * 0.66), MONO if mono else T_GREEN)
    img.alpha_composite(t, (round((s - t.width) / 2), round((s - t.height) / 2)))
    if round_mask:
        m = Image.new("L", (s, s), 0)
        ImageDraw.Draw(m).ellipse([0, 0, s, s], fill=255)
        img.putalpha(m)
    return img.resize((size, size), Image.LANCZOS)


def save(img: Image.Image, path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path, optimize=True)
    print(f"{path.relative_to(ROOT)}  {img.size[0]}x{img.size[1]}  {path.stat().st_size} B")


def main() -> None:
    # Adaptive-icon layers: 108dp canvas -> 432px @ xxxhdpi.
    # Keycap at 62% (67dp) stays inside the 66dp safe-zone circle diameter
    # for its corners' visual mass and well inside the 72dp visible viewport.
    save(compose(432, 0.62), RES / "drawable/ic_launcher_foreground_raster.png")
    save(compose(432, 0.62, mono=True), RES / "drawable/ic_launcher_monochrome.png")
    # Legacy (pre-API-26) mipmaps: full-bleed composite, larger keycap.
    for density, px in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96),
                        ("xxhdpi", 144), ("xxxhdpi", 192)]:
        save(compose(px, 0.84, background=True),
             RES / f"mipmap-{density}/ic_launcher.png")
        save(compose(px, 0.76, background=True, round_mask=True),
             RES / f"mipmap-{density}/ic_launcher_round.png")
    # Review previews (not shipped in the APK).
    save(compose(512, 0.84, background=True),
         ROOT / "art/launcher_icon/preview-flat-512.png")
    mono = Image.new("RGBA", (512, 512), (255, 255, 255, 255))
    mono.alpha_composite(compose(512, 0.72, mono=True))
    save(mono, ROOT / "art/launcher_icon/preview-monochrome-512.png")


if __name__ == "__main__":
    main()
