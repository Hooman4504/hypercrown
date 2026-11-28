"""Writes every Hypercrown item and block texture. Run: python3 tools/texgen/generate.py (from the repo root)."""
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
import gems, misc, relics  # noqa: E402

ROOT = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "assets", "hypercrown", "textures")

# Item icons touched up by hand after this drew them: their PNGs are the source now, so they are never overwritten here.
# (The Chaos Dice is also animated: chaos_dice_anim.py builds its frames from the hand-drawn one.)
HAND_DRAWN = {"abyssal_eye", "apocalyptic_ruby", "strider_gem", "bulwark_gem", "gravity_gem", "crown_upgrader_1",
              "crown_upgrader_2", "crown_upgrader_3", "the_unfair_advantage", "chaos_dice"}


def save(img, kind, name):
    if kind == "item" and name in HAND_DRAWN:
        return
    path = os.path.join(ROOT, kind, name + ".png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path, optimize=True)


for name in gems.GEMS:
    save(gems.plain(name), "item", name)
    save(gems.enhanced(name), "item", "enhanced_" + name)
for name, fn in misc.ITEMS.items():
    save(fn(), "item", name)
for name, fn in relics.ITEMS.items():
    save(fn(), "item", name)
for name, fn in relics.BLOCKS.items():
    save(fn(), "block", name)
for name, fn in misc.BLOCKS.items():
    save(fn(), "block", name)
print("textures written")
for name, fn in misc.MATERIALS.items():
    save(fn(), "item", name)
print("materials written")
import gui
gui.crown_forge()
gui.celestial_focusing()
print("gui written")
import stands
stands.save(ROOT)
print("stand materials written")
