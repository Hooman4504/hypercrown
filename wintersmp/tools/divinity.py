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


def mandate_model():
    # A dark wrapped hilt, splayed gold quillons and a raised star set into both faces.
    elements=[]
    colors=dict(ink='blackstone',wrap='netherite_block',brass='orange_terracotta',
                gold='gold_block',ivory='quartz_block_side',sun='white_concrete',amber='yellow_concrete')
    def box(x,y,w,h,z,key):
        lo,hi=8-z,8+z
        faces={side:dict(texture='#'+key,uv=[2,2,12,13]) for side in ('north','south','east','west','up','down')}
        elements.append({'from':[8+x-w/2,y,lo],'to':[8+x+w/2,y+h,hi],
                         'rotation':dict(origin=[8,8,8],axis='z',angle=-45),'faces':faces})
    box(0,-2,1.2,5.6,.54,'ink')
    for i in range(5): box(0,-1.1+i*.78,1.26,.36,.58,'wrap')
    box(0,-2,1.85,.94,.69,'brass')
    box(0,-1.83,1.55,.65,.76,'gold')
    box(0,-2.37,.88,.88,.79,'gold')
    box(0,-2.14,.49,.5,.84,'ivory')
    # Progressively narrower stepped tip. Each layer is a solid ridge.
    for i,(y,w,h) in enumerate([(3,2.88,11.8),(14.8,2.18,1.4),(16.2,1.46,1.22),(17.42,.73,.95)]):
        box(0,y,w,h,.26,'brass')
        box(0,y,w-.22,h,.33,'gold')
        if i<3:
            box(0,y,w-.82,h,.39,'ivory')
            box(-.16,y,.36,h,.43,'sun')
        if i<2: box(.39,y,.29,h,.46,'amber')
    box(0,3,1.3,2.5,.48,'gold')
    box(0,4,.72,3,.51,'brass')
    box(0,4,.38,5,.54,'gold')
    for side in (-1,1):
        for x,y,w,h in [(1.55,2.56,1.75,1.24),(2.72,2.92,1.06,1.36),(3.48,3.58,.85,1.43),(3.99,4.44,.55,1.37)]:
            box(side*x,y,w,h,.62,'brass')
            box(side*x,y+.3,w,h-.3,.67,'gold')
            box(side*x,y+h-.24,w,.24,.70,'ivory')
        box(side*1.55,2.13,.51,.94,.74,'gold')
    box(0,2,2.64,2.55,.76,'gold')
    box(0,1.61,1.62,3.27,.79,'gold')
    box(0,2.28,2.08,1.93,.82,'ink')
    box(0,2.62,1.32,1.23,.86,'amber')
    box(0,2.95,2.54,.45,.90,'ivory')
    box(0,1.72,.44,3.36,.93,'ivory')
    box(0,2.81,.86,.86,.96,'sun')
    display={}
    for side,sign in [('right',1),('left',-1)]:
        display['firstperson_'+side+'hand']=dict(rotation=[0,-90*sign,25*sign],translation=[1.13,3.2,1.13],scale=[.68]*3)
        display['thirdperson_'+side+'hand']=dict(rotation=[0,-90*sign,55*sign],translation=[0,4,.5],scale=[.85]*3)
    display['ground']=dict(translation=[0,2,0],scale=[.5]*3)
    display['fixed']=dict(rotation=[0,180,0])
    textures={k:'minecraft:block/'+v for k,v in colors.items()}
    textures['particle']='#gold'
    model=dict(gui_light='front',ambientocclusion=False,textures=textures,display=display,elements=elements)
    (ROOT/'models/item/heavens_mandate.json').write_text(json.dumps(model,separators=(',',':')).replace('},{"from"', '},\n{"from"')+'\n')

mandate_model()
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
