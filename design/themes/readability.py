"""Contrast of the printed marks and needle against the dial, as rendered. Sun: 1,600-nit screen plus 500 nits of reflected glare."""
import numpy as np,importlib.util as u
from PIL import Image,ImageDraw,ImageFont
sp=u.spec_from_file_location('r','/home/claude/palettes/round3.py'); r=u.module_from_spec(sp); sp.loader.exec_module(r)
lin=lambda a:np.where(a<=.04045,a/12.92,((a+.055)/1.055)**2.4); enc=lambda a:np.where(a<=.0031308,a*12.92,1.055*a**(1/2.4)-.055)
Y=lambda c:float(c@np.array([.2126,.7152,.0722])); hx=lambda h:lin(np.array([int(h[i:i+2],16)/255 for i in(1,3,5)]))
S=[('Main','Standard, Dark','#F3E7C4','#FFC93C',None),('StandardLight','Standard, Light','#F3E7C4','#FFC93C',None)]+[(t[0]+t[3].title(),f'{t[1]}, {t[3].title()}',t[7],t[9],t) for t in r.T]
con=lambda a,b,g=0,m=1:(max(a,b)*m+g)/(min(a,b)*m+g)
ims=[]
for f,n,mk,nd,t in S:
    a=lin(np.asarray(Image.open(f'/tmp/r3_{f}.png').convert('RGB'))/255.); cy=230 if t else 231
    face=[]
    for d in (75,105,180,255,285):   # clear face, away from the needle and numbers
        x=195+78*np.sin(np.radians(d)); y=cy-78*np.cos(np.radians(d)); face.append(Y(np.median(a[int(y)-3:int(y)+4,int(x)-3:int(x)+4].reshape(-1,3),0)))
    w=lambda c,g,m:min(con(Y(hx(c)),q+(.05/m if g==0 else 0) if 0 else q,g,m) for q in face)
    print(f'{n:18s} marks sun {w(mk,500,1600):.1f}  needle sun {w(nd,500,1600):.1f} | night marks {w(mk,.05,5):.1f} needle {w(nd,.05,5):.1f} | light given off {100*(a@np.array([.2126,.7152,.0722])).mean():.0f}% of full white')
    sun=(a*1600+500)/2100; ims.append(Image.fromarray((enc(np.clip(sun,0,1))*255).astype('uint8')))
ft=ImageFont.truetype('/tmp/bc.ttf',34) if __import__('os').path.exists('/tmp/bc.ttf') else ImageFont.load_default(34)
def sheet(get,out,title):
    im=Image.new('RGB',(4*410+10,90+2*910),'#FFFFFF'); d=ImageDraw.Draw(im); d.text((12,18),title,fill='#18122B',font=ft)
    for i in range(8): x,y=10+i%4*410,90+i//4*910; d.text((x+4,y),S[i+2][1],fill='#18122B',font=ft); im.paste(get(i+2),(x,y+48))
    im.save(out)
sheet(lambda i:Image.open(f'/tmp/r3_{S[i][0]}.png'),'/home/claude/out/palettes-round-3.png','Round 3')
sheet(lambda i:ims[i],'/home/claude/out/palettes-round-3-sunlight.png','Round 3, Simulated Direct Sun')
