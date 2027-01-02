"""Cuts the chosen art into layers the app can move: panel, compass, glass, drum, window."""
import io,os,re,sys,random
H=os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0,H); sys.argv=[sys.argv[0]]+sys.argv[1:]
src=open(os.path.join(H,'round4.py')).read().split("if __name__=='__main__':")[0]
def r(o,n):
    global src
    assert src.count(o)==1,(o[:70],src.count(o)); src=src.replace(o,n)
M=lambda n:f"+'\\x01{n}\\x01'"
# wear round the screws travels with the compass; wear at the frames is left to the brass
a=src.index("    for x,y in((30,92),(360,92),(30,372),(360,372)):                  # a slipped"); e=src.index("    for _ in range(5+9*lv): P.append((rnd.uniform(6,W-6)"); scr=src[a:e]; src=src[:a]+src[e:]
a=src.index("    for x in(20,370):\n        for _ in range(2+2*lv)"); e=src.index("    for x,y,s in[(372,318,13)"); src=src[:a]+src[e:]
src=src.replace("def brasswear(","def screwwear(rnd,lv,light):\n    P=[]\n"+scr+"    return chips(rnd,P,light)\ndef brasswear(",1)
r("    if glow: o+=f'<circle cx=\"{cx}\" cy=\"{cy}\" r=\"204\" fill=\"url(#gw)\"/><rect x=\"14\" y=\"392\"","    o+='\\x01compass\\x01'\n    if wear: o+=screwwear(rnd,wear,light)\n    dglow=''\n    if glow: o+=f'<circle cx=\"{cx}\" cy=\"{cy}\" r=\"204\" fill=\"url(#gw)\"/>'; dglow=f'<rect x=\"14\" y=\"392\"")
r("    for g in range(0,360,5):\n        big","    o+='\\x01skip\\x01'\n    for g in range(0,360,5):\n        big")
r("    if wear: o+=f'<circle cx=\"{cx}\" cy=\"{cy}\" r=\"{Rf}\" filter=\"url(#gr)\"","    o+='\\x01compass\\x01'\n    if wear: o+=f'<circle cx=\"{cx}\" cy=\"{cy}\" r=\"{Rf}\" filter=\"url(#gr)\"")
r("    for i,n in enumerate(['N','3'","    o+='\\x01skip\\x01'\n    for i,n in enumerate(['N','3'")
r("    o+=f'<circle cx=\"{cx}\" cy=\"{cy}\" r=\"{Rf}\" fill=\"url(#vg)\"/><g transform=\"translate({cx} {cy}) rotate({rot:.2f})\"><g filter=\"url(#ns)\">{n}</g></g><circle","    o+=f'\\x01glass\\x01<circle cx=\"{cx}\" cy=\"{cy}\" r=\"{Rf}\" fill=\"url(#vg)\"/><circle")
a=src.index("    o+=frame(G,130)+f'<g transform"); e=src.index("    if retro:\n        vy=692")
src=src[:a]+"""    op=f'<g transform="translate({20+B+L} {G+B+L})"><g clip-path="url(#wc)">'; cl='</g></g>'
    o+='\\x01drum\\x01'+dglow+frame(G,130)+op+f'<rect width="{ww}" height="{wh}" fill="url(#fc)"/>'+(f'<rect width="{ww}" height="{wh}" fill="url(#tg)"/>' if glow else '')+cl
    o+='\\x01drumglass\\x01'+op+f'<rect width="{ww}" height="{wh}" fill="url(#dr)"/><g filter="url(#ns)" fill="{nd}"><path d="M{ww/2-1.5} 0h3V{wh}h-3Z"/><path d="M{ww/2-9} 0h18l-9 12Z"/><path d="M{ww/2-9} {wh}h18l-9 -12Z"/></g>'+cl+'\\x01window\\x01'
"""+src[e:]
r("dim=.35 if wear and i==3 else 1","dim=.1 if OFF else .35 if wear and i==3 and not LIT else 1")
r("hh=(h-18)*(1-.62*q)","hh=(h-18)*(1-(.3 if LIT else .62)*q)"); r("min(1,q*1.15))","min(1,q*(.75 if LIT else 1.15)))")
r("    if wear: o+=brasswear(rnd,wear,'c',cx=cx,cy=cy,R=151,B=B)+brasswear(rnd,wear,'r',x=20,y=G,w=350,h=130,rx=rx,B=B)+brasswear(rnd,wear,'r',x=20,y=692,w=350,h=80,rx=rx,B=B)+glasswear(rnd,wear,cx,cy,Rf,Rf)+glasswear(rnd,wear,195,G+65,155,48)","    if wear:\n        w1,w2,w3=brasswear(rnd,wear,'c',cx=cx,cy=cy,R=151,B=B),brasswear(rnd,wear,'r',x=20,y=G,w=350,h=130,rx=rx,B=B),brasswear(rnd,wear,'r',x=20,y=692,w=350,h=80,rx=rx,B=B)\n        o+=w3+'\\x01compass\\x01'+w1+'\\x01glass\\x01'+glasswear(rnd,wear,cx,cy,Rf,Rf)+'\\x01drumglass\\x01'+w2+glasswear(rnd,wear,195,G+65,155,48)")
a=src.index("    br=f'1.5px solid {mix(m[0]"); e=src.index("    return body",a); src=src[:a]+"    return d,o\n"+src[e+len("    return body"):]
src=src.replace("W,HH=390,844; cx,cy=195,230","W,HH=390,870; cx,cy=195,230")
ns=dict(__name__='x',__file__=os.path.join(H,'round4.py'),LIT=False,OFF=False); exec(src,ns)
BOX=dict(panel=(0,0,390,870),compass=(0,35,390,390),glass=(41,76,308,308),drum=(0,366,390,190),drumglass=(20,396,350,130),window=(0,664,390,136),windowlit=(20,692,350,80),windowglow=(20,692,350,80))
from recolor import COLORS,recolor
from deepen import deepen
from playwright.sync_api import sync_playwright
from PIL import Image
out=sys.argv[1]; os.makedirs(out,exist_ok=True); tot=0
with sync_playwright() as p:
    b=p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); g=b.new_page(viewport=dict(width=390,height=870),device_scale_factor=3)
    def shot(defs,body,box,name):
        global tot
        g.set_content(f'<style>html,body{{margin:0;background:transparent}}svg{{display:block}}</style><svg width="390" height="870" viewBox="0 0 390 870"><defs>{defs}</defs>{body}</svg>'); x,y,w,h=box
        im=Image.open(io.BytesIO(g.screenshot(omit_background=True,clip=dict(x=x,y=y,width=w,height=h)))); op=name.endswith('_panel'); im=im.convert('RGB' if op else 'RGBA')
        if name.endswith('_dark_panel'): im=deepen(im,.6 if 'retro' in name else .68)
        os.makedirs(os.path.dirname(f'{out}/{name}'),exist_ok=True); f=f'{out}/{name}.webp'; im.save(f,quality=82 if op else 90,method=6); tot+=os.path.getsize(f)
    T=ns['T']
    for col in COLORS:
     for era,t2,kw in(('retro',T[0:2],dict(wear=1)),('modern',T[4:6],dict(vent='light'))):
      for t in t2:
            L={}
            for lit in(False,True):
                ns['LIT']=lit; d,o=ns['screen'](t,**kw); cur='panel'
                for i,q in enumerate(o.split('\x01')):
                    if i%2: cur=q
                    else: L[(cur,lit)]=L.get((cur,lit),'')+q
            # No light ever leaves a housing. The app draws the lamps behind each face, and lays the lit tubes inside the window.
            ns['LIT']=False; ns['OFF']=era=='retro'; d0,o=ns['screen'](t[:-1]+(0,),**kw); ns['OFF']=False; D={}; cur='panel'
            for i,q in enumerate(o.split('\x01')):
                if i%2: cur=q
                else: D[cur]=D.get(cur,'')+q
            D['window']=re.sub(r'<(rect|ellipse)[^>]*filter="url\(#bl\)"/>','',D['window'],count=1 if era=='modern' else 0)
            for n in('panel','compass','glass','drum','drumglass','window'): shot(recolor(d0,col),recolor(D[n],col),BOX[n],f'{col.lower()}/{era}_{t[3]}_{n}')
            if era=='retro': shot(recolor(d,col),recolor(L[('window',False)],col),BOX['windowglow'],f'{col.lower()}/{era}_{t[3]}_windowglow')
            shot(recolor(d,col),recolor(L[('window',True)],col),BOX['windowlit'],f'{col.lower()}/{era}_{t[3]}_windowlit')
    cw=re.sub(r'^<svg[^>]*>|</svg>$','',ns['cardwear'](random.Random(7),1))
    for n,box in dict(title=(74,16,142,44),stat1=(20,542,169,73),stat2=(201,542,169,73),btn1=(20,627,111,48),btn2=(139,627,111,48),btn3=(259,627,111,48),foot=(20,785,350,39)).items(): shot(ns['WEARDEF'](False),cw,box,f'wear/{n}')
print(sum(len(f) for _,_,f in os.walk(out)),'images',round(tot/1e6,2),'MB')
