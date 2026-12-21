#!/usr/bin/env python3
"""Generate the original Bengkel Life logo + Android launcher icons.

Design (all programmatic, no external assets): a white/teal workshop roof
chevron over a large orange gear, crossed diagonally by a white/teal open-end
wrench, on a rounded navy-to-teal gradient. Bold shapes only, no text, so it
stays readable at 48px.

Outputs (relative to project root, two levels up from docs/logo/):
  assets/logo/bengkel_life_logo.png        1024x1024
  assets/logo/bengkel_life_logo_small.png   256x256
  docs/logo/bengkel-life-logo.png          1024x1024
  android/src/main/res/mipmap-*/ic_launcher{,_round}.png
  android/src/main/res/drawable/ic_launcher_foreground.png  432x432
  android/src/main/res/mipmap-anydpi-v26/ic_launcher{,_round}.xml
  android/src/main/res/values/ic_launcher_background.xml

Run:  python3 docs/logo/make_logo.py
"""
import math
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
SS = 4  # supersampling factor for anti-aliasing

NAVY_TOP = (10, 37, 64)
TEAL_BOTTOM = (11, 59, 63)
BG_COLOR_HEX = "#0B2E3E"
DARK = (6, 32, 46, 255)
ORANGE = (249, 115, 22, 255)
ORANGE_DARK = (154, 52, 18, 255)
ORANGE_LIGHT = (251, 146, 60, 255)
TEAL = (20, 184, 166, 255)
TEAL_BRIGHT = (45, 212, 191, 255)
WHITE = (248, 250, 252, 255)
INNER = (12, 46, 62, 255)

# Mark geometry is authored in a 1024x1024 coordinate space.
GEAR_C = (512, 570)
GEAR_R_OUT = 298
GEAR_R_ROOT = 258
MARK_Y_REF = 483  # vertical centre of the mark bounding box (~96..870)


class Canvas:
    """Maps authored 1024-space coordinates onto a supersampled image."""

    def __init__(self, img, cx, cy, unit):
        self.img = img
        self.cx, self.cy, self.unit = cx, cy, unit

    def x(self, v):
        return self.cx + (v - 512) * self.unit

    def y(self, v):
        return self.cy + (v - MARK_Y_REF) * self.unit

    def pt(self, p):
        return (self.x(p[0]), self.y(p[1]))

    def w(self, v):
        return max(1, round(v * self.unit))

    def box(self, cx, cy, r):
        return [self.x(cx - r), self.y(cy - r), self.x(cx + r), self.y(cy + r)]


def gear_points(cx, cy, r_out, r_root, teeth=8, rot_deg=22.5):
    pts = []
    pitch = 360.0 / teeth
    for i in range(teeth):
        a = math.radians(rot_deg + i * pitch)
        for da_deg, r in ((-14, r_root), (-8, r_out), (8, r_out), (14, r_root),
                          (pitch / 2, r_root)):
            t = a + math.radians(da_deg)
            pts.append((cx + r * math.cos(t), cy + r * math.sin(t)))
    return pts


def wrench_mask(size, cv, grow):
    """Silhouette of a vertical open-end wrench (head up), in mark coords.

    `grow` inflates the silhouette / shrinks the cut-outs, used to draw the
    dark outline layer behind the white fill layer.
    """
    mask = Image.new("L", size, 0)
    d = ImageDraw.Draw(mask)
    hx, hy, hr = 512, 355, 138 + grow          # open-end head
    tx, ty, tr = 512, 785, 98 + grow           # ring tail
    hw = 62 + grow                             # handle half-width
    d.ellipse(cv.box(hx, hy, hr), fill=255)
    d.ellipse(cv.box(tx, ty, tr), fill=255)
    d.rounded_rectangle(
        [cv.x(hx - hw), cv.y(hy), cv.x(hx + hw), cv.y(ty)],
        radius=cv.w(hw), fill=255)
    # Cut-outs: jaw mouth + jaw opening wedge (upwards) + tail ring hole.
    # The outline layer (grow>0) gets a *narrower* cut so a full-width dark
    # border lines the inside of the jaw instead of a thin sliver.
    jaw_r = max(10, 80 - grow)
    d.ellipse(cv.box(hx, hy, jaw_r), fill=0)
    wedge = [(hx, hy), (hx - 70 + grow, hy - hr - 30),
             (hx + 88 - grow, hy - hr - 30)]
    d.polygon([cv.pt(p) for p in wedge], fill=0)
    d.ellipse(cv.box(tx, ty, max(8, 50 - grow)), fill=0)
    return mask


def draw_wrench(base, cv):
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    for grow, color in ((15, DARK), (0, WHITE)):
        solid = Image.new("RGBA", base.size, color)
        layer.paste(solid, (0, 0), wrench_mask(base.size, cv, grow))
    d = ImageDraw.Draw(layer)
    # Teal grip stripe down the handle + teal ring detail on the tail.
    d.rounded_rectangle([cv.x(512 - 27), cv.y(470), cv.x(512 + 27), cv.y(700)],
                        radius=cv.w(27), fill=TEAL)
    d.ellipse(cv.box(512, 785, 74), outline=TEAL, width=cv.w(16))
    # Re-clip details to the white silhouette so nothing spills into cut-outs.
    alpha = wrench_mask(base.size, cv, 15)
    layer.putalpha(alpha)
    # Tilt clockwise so the head lands top-right, pivoting on the gear centre.
    layer = layer.rotate(-38, resample=Image.BICUBIC,
                         center=(cv.x(GEAR_C[0]), cv.y(GEAR_C[1])))
    base.alpha_composite(layer)


def draw_mark(img, cx, cy, unit):
    """Roof + gear + wrench, centred at (cx, cy) on a supersampled image."""
    cv = Canvas(img, cx, cy, unit)

    # Soft halo behind the gear. Drawn on an overlay and alpha-composited:
    # ImageDraw in "RGBA" mode would replace pixels (incl. alpha) instead of
    # blending, leaving a semi-transparent disc in the saved PNG.
    halo = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(halo).ellipse(cv.box(GEAR_C[0], GEAR_C[1], 338),
                                 fill=(45, 212, 191, 52))
    img.alpha_composite(halo)

    d = ImageDraw.Draw(img)

    # Workshop roof: thick chevron, teal under-stroke + white core.
    roof = [(242, 252), (512, 112), (782, 252)]
    for width, color in ((88, TEAL), (54, WHITE)):
        d.line([cv.pt(p) for p in roof], fill=color, width=cv.w(width),
               joint="curve")
        for p in roof:  # round caps / apex
            d.ellipse(cv.box(p[0], p[1], width / 2), fill=color)

    # Orange gear with dark outline, lighter face ring, hub and bolts.
    pts = [cv.pt(p) for p in gear_points(*GEAR_C, GEAR_R_OUT, GEAR_R_ROOT)]
    d.polygon(pts, fill=ORANGE, outline=DARK, width=cv.w(13))
    d.ellipse(cv.box(*GEAR_C, GEAR_R_ROOT - 26), fill=ORANGE_LIGHT)
    d.ellipse(cv.box(*GEAR_C, GEAR_R_ROOT - 26), outline=ORANGE_DARK,
              width=cv.w(7))
    for i in range(6):
        t = math.radians(30 + i * 60)
        bx = GEAR_C[0] + 203 * math.cos(t)
        by = GEAR_C[1] + 203 * math.sin(t)
        d.ellipse(cv.box(bx, by, 21), fill=ORANGE_DARK)
        d.ellipse(cv.box(bx - 6, by - 6, 8), fill=(255, 205, 150, 255))
    d.ellipse(cv.box(*GEAR_C, 158), fill=INNER, outline=DARK, width=cv.w(11))
    d.ellipse(cv.box(*GEAR_C, 132), outline=TEAL_BRIGHT, width=cv.w(9))

    draw_wrench(img, cv)


def render_logo(size=1024):
    """Full logo: rounded navy/teal gradient tile + mark."""
    big = size * SS
    # Vertical gradient.
    grad = Image.new("RGB", (1, big))
    for i in range(big):
        t = i / max(1, big - 1)
        grad.putpixel((0, i), tuple(
            round(NAVY_TOP[c] + (TEAL_BOTTOM[c] - NAVY_TOP[c]) * t)
            for c in range(3)))
    img = grad.resize((big, big)).convert("RGBA")

    # Rounded-corner mask (transparent outside).
    mask = Image.new("L", (big, big), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        [0, 0, big - 1, big - 1], radius=round(big * 0.22), fill=255)
    img.putalpha(mask)

    # Inset teal border ring (solid colour; see halo note in draw_mark).
    d = ImageDraw.Draw(img)
    inset = round(big * 0.028)
    d.rounded_rectangle([inset, inset, big - 1 - inset, big - 1 - inset],
                        radius=round(big * 0.20),
                        outline=(32, 148, 140, 255),
                        width=round(7 * SS * size / 1024))

    draw_mark(img, big / 2, big / 2, SS * size / 1024)
    return img.resize((size, size), Image.LANCZOS)


def render_foreground(size=432):
    """Adaptive-icon foreground: transparent, mark inside the safe zone.

    Mark height (~774 authored units) is scaled to ~60% of the canvas so it
    survives circle/squircle masks (Android safe zone is the centre 66%).
    """
    big = size * SS
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    unit = SS * (size * 0.60) / 774
    draw_mark(img, big / 2, big / 2, unit)
    return img.resize((size, size), Image.LANCZOS)


def render_round(logo, size):
    """Legacy round icon: logo clipped to a circle."""
    big = render_logo(1024).resize((size * SS, size * SS), Image.LANCZOS)
    mask = Image.new("L", big.size, 0)
    ImageDraw.Draw(mask).ellipse([0, 0, big.size[0] - 1, big.size[1] - 1],
                                 fill=255)
    big.putalpha(mask)
    return big.resize((size, size), Image.LANCZOS)


def save(img, rel):
    path = ROOT / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path, optimize=True)
    print(f"{rel}  {img.size[0]}x{img.size[1]}  {path.stat().st_size} bytes")


def write_text(rel, content):
    path = ROOT / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")
    print(f"{rel}  {path.stat().st_size} bytes")


ADAPTIVE_XML = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>
"""

BACKGROUND_XML = f"""<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="ic_launcher_background">{BG_COLOR_HEX}</color>
</resources>
"""


def main():
    logo = render_logo(1024)
    save(logo, "assets/logo/bengkel_life_logo.png")
    save(logo.resize((256, 256), Image.LANCZOS),
         "assets/logo/bengkel_life_logo_small.png")
    save(logo, "docs/logo/bengkel-life-logo.png")

    for folder, size in (("mipmap-mdpi", 48), ("mipmap-hdpi", 72),
                         ("mipmap-xhdpi", 96), ("mipmap-xxhdpi", 144),
                         ("mipmap-xxxhdpi", 192)):
        save(logo.resize((size, size), Image.LANCZOS),
             f"android/src/main/res/{folder}/ic_launcher.png")
        save(render_round(logo, size),
             f"android/src/main/res/{folder}/ic_launcher_round.png")

    save(render_foreground(432),
         "android/src/main/res/drawable/ic_launcher_foreground.png")
    write_text("android/src/main/res/mipmap-anydpi-v26/ic_launcher.xml",
               ADAPTIVE_XML)
    write_text("android/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml",
               ADAPTIVE_XML)
    write_text("android/src/main/res/values/ic_launcher_background.xml",
               BACKGROUND_XML)


if __name__ == "__main__":
    main()
