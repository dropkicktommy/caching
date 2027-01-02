"""Makes the dark panels darker and richer: lightness drops, color stays strong."""
import numpy as np
from PIL import Image
def deepen(im,light=.62,rich=1.12):
    a=np.asarray(im.convert('RGB')).astype(np.float32)/255; lin=np.where(a<=.04045,a/12.92,((a+.055)/1.055)**2.4)
    M1=np.array([[.4122214708,.5363325363,.0514459929],[.2119034982,.6806995451,.1073969566],[.0883024619,.2817188376,.6299787005]]); M2=np.array([[.2104542553,.793617785,-.0040720468],[1.9779984951,-2.428592205,.4505937099],[.0259040371,.7827717662,-.808675766]])
    lab=np.cbrt(lin@M1.T)@M2.T; L=lab[...,:1]; c=lab[...,1:]
    L2=light*L; new=np.concatenate([L2,c*(rich*light**.35)],-1); rgb=(new@np.linalg.inv(M2).T)**3@np.linalg.inv(M1).T; rgb=np.clip(rgb,0,1)
    return Image.fromarray((np.where(rgb<=.0031308,rgb*12.92,1.055*rgb**(1/2.4)-.055)*255+.5).clip(0,255).astype(np.uint8))
