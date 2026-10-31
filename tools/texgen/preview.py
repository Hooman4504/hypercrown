import sys
from PIL import Image
def sheet(images, path, S=6, cols=10, bg=(58,58,64,255)):
    rows=(len(images)+cols-1)//cols
    W=32*S+12
    out=Image.new('RGBA',(cols*W,rows*W),bg)
    for i,im in enumerate(images):
        im=im.resize((im.width*S*32//im.width, im.height*S*32//im.height),Image.NEAREST)
        out.alpha_composite(im,((i%cols)*W+6,(i//cols)*W+6))
    out.save(path)
