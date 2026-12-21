"""Winter SMP's named maces, recoloured from the vanilla mace's icon: the head (the grey, light parts) takes each mace's
colour; the handle stays. Run with the path of the vanilla texture (assets/minecraft/textures/item/mace.png, from the
game's client jar) and it writes textures/item/<mace>.png."""
import colorsys
import os
import sys

from PIL import Image

MACES = {
    # hue (0-1), saturation, brightness scale, a handle tint (or None)
    "wind_burst_mace": (0.52, 0.45, 1.10, None),
    "density_mace": (0.75, 0.40, 0.70, None),
    "breach_mace": (0.40, 0.55, 0.95, None),
    "the_final_verdict": (0.12, 0.75, 1.05, (0.98, 0.0, 0.85)),
}


def recolour(src, hue, sat, scale, handle):
    out = src.copy()
    w, h = src.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = src.getpixel((x, y))
            if a == 0:
                continue
            hh, ss, vv = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
            if ss < 0.25:  # the head: grey metal
                nr, ng, nb = colorsys.hsv_to_rgb(hue, sat * (0.6 + 0.4 * vv), min(1, vv * scale))
            elif handle is not None:  # the handle (brown), tinted
                th, ts, tv = handle
                nr, ng, nb = colorsys.hsv_to_rgb(th, max(ss, 0.6), vv * tv)
            else:
                continue
            out.putpixel((x, y), (round(nr * 255), round(ng * 255), round(nb * 255), a))
    return out


def main():
    src = Image.open(sys.argv[1]).convert("RGBA")
    here = os.path.dirname(os.path.abspath(__file__))
    target = os.path.join(here, "..", "src", "main", "resources", "assets", "wintersmp", "textures", "item")
    for name, (hue, sat, scale, handle) in MACES.items():
        recolour(src, hue, sat, scale, handle).save(os.path.join(target, name + ".png"))


if __name__ == "__main__":
    main()
