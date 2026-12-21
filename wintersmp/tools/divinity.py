"""Build only Winter SMP's Honored One assets. Requires Pillow."""
from pathlib import Path
import json
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/wintersmp"
TEX = ROOT / "textures/item"
TEX.mkdir(parents=True, exist_ok=True)
# Gem PNGs are original source assets and must never be generated.
PALETTES = [
    "080917 19192e 323552 525673 7986a6 b7cbe1 84edff edffff",
    "28385c 486b97 709fc8 9fcde3 c3eafb e1f6ff f5ffff ffffff",
    "290822 630c2e 9c1031 dc1835 ff3934 ff6650 ffaf83 fff2d1",
    "481732 873423 c26818 f69a15 ffd02b ffe765 fff7b0 ffffff"
]

def palette(i):
    return ["#" + c for c in PALETTES[i].split()]

def save(im, name, handheld=False):
    im.save(TEX / (name + ".png"))
    model = {"parent": "minecraft:item/" + ("handheld" if handheld else "generated"),
             "textures":{"layer0": "wintersmp:item/" + name}}
    (ROOT / "models/item" / (name + ".json")).write_text(json.dumps(model, indent=2) + "\n")

im = Image.new("RGBA",(32,32))
d = ImageDraw.Draw(im)
p = palette(3)
d.polygon([(7,20),(24,3),(31,0),(28,8),(12,24)],"#29162b")
d.polygon([(9,20),(25,4),(29,2),(27,7),(12,22)],p[4])
d.polygon([(10,20),(25,5),(28,3),(12,22)],"#fffce1")
d.line((12,21,26,7),"#c6701c")
d.line((12,19,22,9),"#ffffff")
d.line((2,29,12,19),"#29192c",5)
d.line((2,29,12,19),p[2],3)
d.line((2,29,12,19),"#602235")
for a in [3,5,7]:
    d.line((a-1,30-a,a+1,32-a),p[5])
d.rectangle((0,27,4,31),outline=p[0],fill=p[4])
d.point((2,29),p[7])
for k in [0,1]:
    def point(x,y):
        return (31-y,31-x) if k else (x,y)
    d.polygon([point(*v) for v in [(11,23),(5,20),(3,14),(4,10),(6,15),(10,17),(12,13),(12,20)]],p[0])
    d.line([point(*v) for v in [(4,13),(6,18),(10,20),(11,16)]],p[4],2)
    d.line([point(*v) for v in [(5,15),(7,18),(10,19)]],p[6])
d.polygon([(7,21),(11,17),(14,20),(10,24)],p[1])
d.polygon([(8,21),(11,18),(13,20),(10,23)],p[5])
d.line((10,21,11,20),"#ffffff",2)
save(im,"heavens_mandate",True)
# A broken, double-looped gold wire with pearl highlights.
im = Image.new("RGBA",(24,24))
d = ImageDraw.Draw(im)
path=[(5,22),(3,19),(3,15),(6,12),(14,12),(19,8),(19,4),(16,2),(12,2),(9,5),(9,9),(15,15),(15,19),(12,21),(9,21),(7,19),(7,17),(10,15),(18,15),(21,12)]
for width,color,dy in [(5,"#592412",1),(4,"#a65112",0),(3,"#d78719",0),(1,"#ffdf62",-1)]:
    d.line([(x,y+dy) for x,y in path],color,width,joint="curve")
for x,y in [(4,14),(17,3),(13,19),(9,7)]:
    d.line((x-2,y,x+2,y),"#ffef9f")
    d.line((x,y-2,x,y+2),"#ffef9f")
    d.point((x,y),"white")
save(im,"divine_fragment")
