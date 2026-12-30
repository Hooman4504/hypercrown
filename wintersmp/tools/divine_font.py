"""Builds the letters the Divine Powers speak in from STIX, a Times-like face under the SIL Open Font License. Needs fontTools
and matplotlib, which carries STIX. Run from the repository root.

The font is cut down to what a translation could use, and renamed, as the license asks of changed copies.
"""
import json
import os

import matplotlib
from fontTools import subset
from fontTools.ttLib import TTFont

SOURCE = os.path.join(matplotlib.get_data_path(), "fonts/ttf")
ASSETS = "wintersmp/src/main/resources/assets/wintersmp/font/"
RANGES = [(0x20, 0x17F), (0x370, 0x3FF), (0x400, 0x45F), (0x2010, 0x2026)]
SIZE = 12

os.makedirs(ASSETS, exist_ok=True)
for source, name in (("STIXGeneral", "divine"), ("STIXGeneralBol", "divine_bold")):
    font = TTFont(f"{SOURCE}/{source}.ttf")
    options = subset.Options(hinting=False, layout_features=[], name_IDs=[0, 1, 2, 3, 4, 5, 6, 13, 14])
    cut = subset.Subsetter(options)
    cut.populate(unicodes=[c for a, b in RANGES for c in range(a, b + 1)])
    cut.subset(font)
    title = "Divine Voice" + (" Bold" if "bold" in name else "")
    for record in font["name"].names:
        if record.nameID in (1, 3, 4, 6):
            record.string = title.replace(" ", "") if record.nameID == 6 else title
    font.save(f"{ASSETS}{name}.ttf")
    # One for each GUI scale, so that its letters are always drawn at the size they were made for.
    for scale in range(1, 7):
        with open(f"{ASSETS}{name}_{scale}.json", "w", newline="\n") as out:
            json.dump({"providers": [
                {"type": "ttf", "file": f"wintersmp:{name}.ttf", "size": SIZE, "oversample": scale, "shift": [0, 0], "skip": ""},
                {"type": "reference", "id": "minecraft:default"}]}, out, indent=2)
            out.write("\n")
with open(f"{SOURCE}/LICENSE_STIX") as text, open("wintersmp/src/main/resources/META-INF/LICENSE_divine_font.txt", "w", newline="\n") as out:
    out.write("The fonts wintersmp:divine and wintersmp:divine_bold (\"Divine Voice\") are cut down and renamed copies of the font below.\n\n" + text.read())
