"""Round 4: one bezel width everywhere, real wear on Retro, and a Modern answer to the tube vent."""
import json,math,os,random,re,sys
H=os.path.dirname(os.path.abspath(__file__)); sys.path[:0]=['/home/claude/gen',os.path.join(H,'../storyboards')]
from tape import tape,MI
R='/home/claude/palettes/project/'; SB='/home/claude/caching-storyboards/project/'
DK=dict(text='#F7F3FF',soft='#B9AFD3',card='#251C40',line='#54457F',alert='#FF8A6B',ground='#18122B')
LT=dict(text='#1B1430',soft='#5C5178',card='#FFFFFF',line='#8F82B8',alert='#B03A17',ground='#F1EEF9')
DINGY=('#9C7C3E','#4A3817','#C9AC6A'); SHINY=('#F2C94C','#9A701A','#FFF3C4')
FD=('#2C2150','#1B1433'); LUME='#F3E7C4'
# key, title, era, mode, panel color, metal, face, print, letters, needle, marker, tube glow
T=[('Retro1','Retro 1','retro','dark','#4A3B78',DINGY,FD,'#FFE2A0','#FFC93C','#FFC93C','#FF8A6B',.42),
('Retro1','Retro 1','retro','light','#CFC6E8',DINGY,FD,'#FFE2A0','#FFC93C','#FFC93C','#FF8A6B',.42),
('Retro2','Retro 2','retro','dark','#4A3B78',DINGY,('#6A3F48','#231338'),'#FFF0CC','#FFD56A','#FFD56A','#FF8A6B',.75),
('Retro2','Retro 2','retro','light','#CFC6E8',DINGY,('#FFF6DC','#FFD58A'),'#251C40','#54308A','#8A2410','#B03A17',.5),
('Modern1','Modern 1','modern','dark','#2E2258',SHINY,FD,'#F7F3FF','#FFC93C','#FFC93C','#FF8A6B',0),
('Modern1','Modern 1','modern','light','#D9D2EC',SHINY,FD,'#F7F3FF','#FFC93C','#FFC93C','#FF8A6B',0),
('Modern2','Modern 2','modern','dark','#2E2258',SHINY,('#120D22','#0B0816'),'#F7F3FF','#FFC93C','#FFC93C','#FF8A6B',0),
('Modern2','Modern 2','modern','light','#D9D2EC',SHINY,('#FFFFFF','#ECE7F7'),'#1B1430','#54308A','#9A2C10','#B03A17',0)]
def mix(a,b,t): f=lambda h:[int(h[i:i+2],16) for i in(1,3,5)]; return '#'+''.join(f'{round(x+(y-x)*t):02X}' for x,y in zip(f(a),f(b)))
def twill(c,light):
    """Matte 2x2 twill, drawn as real over-and-under tows."""
    k=7; hi,lo=(mix(c,'#FFFFFF' if light else '#7A5FD0',.4 if light else .3),mix(c,'#3A2A66' if light else '#000000',.14 if light else .3)); o=''
    for i in range(4):
        for j in range(4):
            v=(i+j)%4<2; o+=f'<rect x="{i*k}" y="{j*k}" width="{k}" height="{k}" fill="url(#{"tv" if v else "th"})"/>'
    g=lambda n,a,d:f'<linearGradient id="{n}" {d}><stop offset="0" stop-color="{lo}"/><stop offset=".3" stop-color="{a}"/><stop offset=".7" stop-color="{a}"/><stop offset="1" stop-color="{lo}"/></linearGradient>'
    return g('tv',hi,'x1="0" x2="1"')+g('th',c,'x1="0" x2="0" y1="0" y2="1"')+f'<pattern id="tw" width="{4*k}" height="{4*k}" patternUnits="userSpaceOnUse">{o}</pattern>'
def _cells():
    import random
    from scipy.spatial import Voronoi
    rnd=random.Random(5); S=180; P=[]
    while len(P)<135:
        q=(rnd.random()*S,rnd.random()*S)
        if all(min(abs(q[0]-p[0]),S-abs(q[0]-p[0]))**2+min(abs(q[1]-p[1]),S-abs(q[1]-p[1]))**2>rnd.uniform(70,150) for p in P): P.append(q)
        elif rnd.random()<.002: break
    Q=[(x+i*S,y+j*S) for i in(-1,0,1) for j in(-1,0,1) for x,y in P]; V=Voronoi(Q); out=[]
    for n,(x,y) in enumerate(Q):
        if not(-16<x<S+16 and -16<y<S+16): continue
        v=[V.vertices[k] for k in V.regions[V.point_region[n]]]; v=[(x+(px-x)*.93,y+(py-y)*.93) for px,py in v]; m=[((v[i][0]+v[i-1][0])/2,(v[i][1]+v[i-1][1])/2) for i in range(len(v))]
        out.append(f'M{m[0][0]:.1f} {m[0][1]:.1f}'+''.join(f'Q{v[i][0]:.1f} {v[i][1]:.1f} {m[(i+1)%len(v)][0]:.1f} {m[(i+1)%len(v)][1]:.1f}' for i in range(len(v)))+'Z')
    return S,out
CELLS=_cells()
def hammer(c,light):
    S,cs=CELLS; hi=mix(c,'#FFFFFF',.5 if light else .26); mid=c; lo=mix(c,'#2A1D52' if light else '#0B0816',.13 if light else .26)
    return f'<linearGradient id="hc" x1=".1" y1="0" x2=".8" y2="1"><stop offset="0" stop-color="{hi}"/><stop offset=".38" stop-color="{mid}"/><stop offset="1" stop-color="{mix(mid,lo,.55)}"/></linearGradient><linearGradient id="hd" x1=".2" y1="0" x2=".7" y2="1"><stop offset="0" stop-color="{mix(hi,mid,.5)}"/><stop offset="1" stop-color="{mix(mid,lo,.35)}"/></linearGradient><filter id="hb"><feGaussianBlur stdDeviation="1.3"/></filter><pattern id="hm" width="{S}" height="{S}" patternUnits="userSpaceOnUse" patternTransform="scale(.5)"><rect width="{S}" height="{S}" fill="{lo}"/><g filter="url(#hb)"><path d="{"".join(cs[0::2])}" fill="url(#hc)"/><path d="{"".join(cs[1::2])}" fill="url(#hd)"/>'+''.join(f'<path d="{x}" fill="url(#hc)"/>' for x in cs)+'</g></pattern>'
def metal(i,m,x2='.7'): return f'<linearGradient id="{i}" x1="0" y1="0" x2="{x2}" y2="1"><stop offset="0" stop-color="{m[2]}"/><stop offset=".3" stop-color="{m[0]}"/><stop offset=".55" stop-color="{m[2] if m is SHINY else m[0]}"/><stop offset="1" stop-color="{m[1]}"/></linearGradient>'
def rag(rnd,x,y,rx,ry,n=11):
    p=[(x+rx*(k:=rnd.uniform(.45,1.15))*math.cos(a*2*math.pi/n),y+ry*k*math.sin(a*2*math.pi/n)) for a in range(n)]
    return 'M'+'L'.join(f'{a:.1f} {c:.1f}' for a,c in p)+'Z'
def scratch(rnd,x,y,a,ln,w=1,o=.5,light=False):
    dx,dy=ln*math.cos(a),ln*math.sin(a); q=rnd.uniform(-.06,.06)*ln; d=f'M{x:.1f} {y:.1f}q{dx/2-dy/ln*q:.1f} {dy/2+dx/ln*q:.1f} {dx:.1f} {dy:.1f}'
    return f'<path d="{d}" stroke="#0B0816" stroke-opacity="{o:.2f}" stroke-width="{w}"/><path d="{d}" transform="translate(.7 .9)" stroke="#fff" stroke-opacity="{o*(.95 if light else .6):.2f}" stroke-width="{w*.7:.2f}"/>'
WEARDEF=lambda light:f'<filter id="rg" x="-20%" y="-20%" width="140%" height="140%"><feTurbulence type="fractalNoise" baseFrequency=".11" numOctaves="3" seed="4"/><feDisplacementMap in="SourceGraphic" scale="9" xChannelSelector="R" yChannelSelector="G"/></filter><filter id="tn" x="0" y="0" width="100%" height="100%"><feTurbulence type="fractalNoise" baseFrequency=".03 .05" numOctaves="5" seed="21"/><feColorMatrix values="0 0 0 0 .16  0 0 0 0 .11  0 0 0 0 .07  0 0 0 3.6 -1.5"/><feComposite in2="SourceGraphic" operator="in"/></filter><filter id="vd" x="0" y="0" width="100%" height="100%"><feTurbulence type="fractalNoise" baseFrequency=".13" numOctaves="4" seed="33"/><feColorMatrix values="0 0 0 0 .36  0 0 0 0 .5  0 0 0 0 .42  0 0 0 7 -4.3"/><feComposite in2="SourceGraphic" operator="in"/></filter><filter id="gr" x="0" y="0" width="100%" height="100%"><feTurbulence type="fractalNoise" baseFrequency=".011 .016" numOctaves="4" seed="9"/><feColorMatrix values="0 0 0 0 .1  0 0 0 0 .06  0 0 0 0 .07  0 0 0 4.2 -1.95"/><feComposite in2="SourceGraphic" operator="in"/></filter><linearGradient id="st" x2=".6" y2="1"><stop offset="0" stop-color="#77717F"/><stop offset=".5" stop-color="#A7A1AE"/><stop offset="1" stop-color="#6A6472"/></linearGradient><radialGradient id="dg" cx=".38" cy=".34" r=".62"><stop offset="0" stop-color="#0B0816" stop-opacity="{.42 if light else .62}"/><stop offset=".6" stop-color="#0B0816" stop-opacity=".12"/><stop offset=".86" stop-color="#fff" stop-opacity="{.75 if light else .3}"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></radialGradient>'
def chips(rnd,pts,light=False):
    d=''.join(rag(rnd,*p) for p in pts)
    return f'<g filter="url(#rg)"><path d="{d}" fill="{"#4A3B78" if light else "#120C20"}" transform="translate(-.9 -1.1)"/><path d="{d}" fill="#fff" fill-opacity=".45" transform="translate(.9 1.1)"/><path d="{d}" fill="url(#st)" stroke="{"#8E7FB0" if light else "#3A2746"}" stroke-width="1"/></g>'
def panelwear(rnd,lv,light,W,HH):
    o=f'<rect width="{W}" height="{HH}" filter="url(#gr)" opacity="{(.34 if light else .6)*(.7+.3*lv):.2f}"/>'
    P=[]
    for x,y in((0,0),(W,0),(0,HH),(W,HH)):                         # corners go first
        for _ in range(3+3*lv): P.append((x+rnd.gauss(0,9+5*lv),y+rnd.gauss(0,11+7*lv),rnd.uniform(4,9+5*lv),rnd.uniform(4,8+5*lv)))
    for _ in range(10+18*lv): P.append((rnd.choice((0,W))+rnd.gauss(0,2.5),rnd.uniform(0,HH),rnd.uniform(1.5,3+2*lv),rnd.uniform(4,12+8*lv)))
    for x,y in((30,92),(360,92),(30,372),(360,372)):                  # a slipped screwdriver
        for _ in range(1+2*lv): a=rnd.uniform(0,6.28); q=rnd.uniform(9,15); P.append((x+q*math.cos(a),y+q*math.sin(a),rnd.uniform(1.5,3+lv),rnd.uniform(1.5,3+lv)))
    for _ in range(5+9*lv): P.append((rnd.uniform(6,W-6),rnd.uniform(60,HH-6),rnd.uniform(1,2.2+lv),rnd.uniform(1,2.2+lv)))
    for x in(20,370):
        for _ in range(2+2*lv): P.append((x+rnd.gauss(0,4),rnd.choice((396,526,692,772))+rnd.gauss(0,4),rnd.uniform(2,4+2*lv),rnd.uniform(2,4+2*lv)))
    for x,y,s in[(372,318,13),(17,448,11),(300,784,12),(66,70,8),(352,548,7),(12,640,16),(205,682,8)][:3+2*lv]: o+=f'<ellipse cx="{x}" cy="{y}" rx="{s}" ry="{s*.8:.1f}" fill="url(#dg)"/>'
    o+=chips(rnd,P,light)+'<g fill="none" stroke-linecap="round">'
    for _ in range(14+22*lv): o+=scratch(rnd,rnd.uniform(0,W),rnd.uniform(50,HH),rnd.gauss(-.6,.45),rnd.uniform(14,60+45*lv),rnd.uniform(.5,1.1),rnd.uniform(.25,.6),light)
    for x,y,a,l in((262,62,.5,90),(4,560,-1.1,84),(296,838,-.9,74))[:1+lv]: o+=f'<path d="M{x} {y}q{l*.5*math.cos(a)+3:.1f} {l*.5*math.sin(a)-3:.1f} {l*math.cos(a):.1f} {l*math.sin(a):.1f}" stroke="#1A1326" stroke-width="3"/><path d="M{x} {y}q{l*.5*math.cos(a)+3:.1f} {l*.5*math.sin(a)-3:.1f} {l*math.cos(a):.1f} {l*math.sin(a):.1f}" stroke="#A7A1AE" stroke-width="1.6"/>'
    return o+'</g>'
def brasswear(rnd,lv,kind,**g):
    """Tarnish, green corrosion, nicks and rub marks, kept on the metal by drawing only the ring."""
    if kind=='c':
        cx,cy,R,B=g['cx'],g['cy'],g['R'],g['B']; ring=f'<circle cx="{cx}" cy="{cy}" r="{R-B/2}" fill="none" stroke="#000" stroke-width="{B}" '; pt=lambda:(lambda a:(cx+(R-1)*math.cos(a),cy+(R-1)*math.sin(a),a+1.57))(rnd.uniform(0,6.28))
    else:
        x,y,w,h,rx,B=(g[q] for q in('x','y','w','h','rx','B')); ring=f'<rect x="{x+B/2}" y="{y+B/2}" width="{w-B}" height="{h-B}" rx="{rx-B/2}" fill="none" stroke="#000" stroke-width="{B}" '
        def pt():
            if rnd.random()<w/(w+h): return (x+rnd.uniform(6,w-6),rnd.choice((y+1,y+h-1)),0)
            return (rnd.choice((x+1,x+w-1)),y+rnd.uniform(6,h-6),1.57)
    o=ring+f'filter="url(#tn)" opacity="{.5+.2*lv:.2f}"/>'+ring+f'filter="url(#vd)" opacity="{.3+.22*lv:.2f}"/><g fill="none" stroke-linecap="round">'
    for _ in range(8+12*lv):
        px,py,a=pt(); o+=scratch(rnd,px,py,a+rnd.gauss(0,.35),rnd.uniform(4,15),rnd.uniform(.5,1),.5)
    for _ in range(3+4*lv):
        px,py,a=pt(); q=rnd.uniform(3,5+1.5*lv); s=rnd.uniform(1.5,2.6)
        if kind=='c': px,py=cx+(px-cx)*(1-(B*.42)/R),cy+(py-cy)*(1-(B*.42)/R)
        else: px,py=min(max(px,x+B*.45),x+w-B*.45),min(max(py,y+B*.45),y+h-B*.45)
        o+=f'<g transform="translate({px:.1f} {py:.1f}) rotate({math.degrees(a):.0f})"><ellipse rx="{q:.1f}" ry="{s:.1f}" fill="#2A1B08" fill-opacity=".55"/><path d="M{-q:.1f} {s*.35:.1f}Q0 {s*1.5:.1f} {q:.1f} {s*.35:.1f}" stroke="#FFE9B0" stroke-opacity=".75" stroke-width=".9"/></g>'
    return o+'</g>'
def glasswear(rnd,lv,cx,cy,rx,ry,light=False):
    """Faint hairlines and a scuff. They stay lighter than the print so the numbers still win."""
    o='<g fill="none" stroke="#fff" stroke-linecap="round">'
    for _ in range(9+11*lv):
        a=rnd.uniform(0,6.28); q=rnd.random()**.5*.85; x,y=cx+rx*q*math.cos(a),cy+ry*q*math.sin(a); l=rnd.uniform(10,34+16*lv)*min(1,ry/80+.3); t=rnd.gauss(-.5,.6); o+=f'<path d="M{x:.1f} {y:.1f}q{l*.5*math.cos(t):.1f} {l*.5*math.sin(t)+rnd.uniform(-2,2):.1f} {l*math.cos(t):.1f} {l*math.sin(t):.1f}" stroke-opacity="{rnd.uniform(.08,.2+.05*lv):.2f}" stroke-width="{rnd.uniform(.5,1):.1f}"/>'
    sx,sy=cx+rx*.42,cy+ry*.4
    for i in range(5+5*lv): o+=f'<path d="M{sx+rnd.gauss(0,ry*.12):.1f} {sy+rnd.gauss(0,ry*.1):.1f}l{rnd.uniform(7,16):.1f} {rnd.uniform(-9,-3):.1f}" stroke-opacity="{rnd.uniform(.1,.24):.2f}" stroke-width=".8"/>'
    return o+'</g>'
def cardwear(rnd,lv):
    P=[];S='';C=''
    for x0,y0,w,h in((74,16,142,44),(20,542,169,73),(201,542,169,73),(20,627,111,48),(139,627,111,48),(259,627,111,48),(20,785,350,39)):
        C+=f'<rect x="{x0}" y="{y0}" width="{w}" height="{h}" rx="9"/>'
        for cx,cy,sx,sy in((x0,y0,1,1),(x0+w,y0,-1,1),(x0,y0+h,1,-1),(x0+w,y0+h,-1,-1)):
            if rnd.random()<.4+.2*lv: P.append((cx+sx*2,cy+sy*2,rnd.uniform(2,3+1.3*lv),rnd.uniform(2,3+lv)))
        for _ in range(1+lv): P.append((x0+rnd.uniform(10,w-10),rnd.choice((y0+.5,y0+h-.5)),rnd.uniform(3,5+3*lv),rnd.uniform(.8,1.5)))
        for _ in range(1+lv): S+=scratch(rnd,x0+rnd.uniform(.55,.9)*w,y0+rnd.uniform(.15,.85)*h,rnd.gauss(-.5,.3),rnd.uniform(8,22),.7,.3)
    d=''.join(rag(rnd,*p) for p in P)
    return f'<svg width="390" height="844" viewBox="0 0 390 844" aria-hidden="true" style="position: absolute; left: 0; top: 0; pointer-events: none"><defs><clipPath id="cw">{C}</clipPath><linearGradient id="cb" x2=".5" y2="1"><stop offset="0" stop-color="#7A5F2C"/><stop offset=".5" stop-color="#B8965A"/><stop offset="1" stop-color="#6A5126"/></linearGradient></defs><g clip-path="url(#cw)"><g filter="url(#rg)"><path d="{d}" fill="#1A1326" fill-opacity=".8" transform="translate(-.7 -.8)"/><path d="{d}" fill="url(#cb)"/></g></g><g fill="none" stroke-linecap="round">{S}</g></svg>'
def gear(cx,cy,R,n,fill,sp=5,turn=0):
    """A spoked brass wheel with cut teeth, drawn as one path with real openings."""
    q=[]; h=min(3.4,R*.13)
    for i in range(n):
        for k,rr in((0,R-h),(.22,R-h),(.34,R),(.62,R),(.76,R-h)): a=(i+k)*2*math.pi/n+turn; q.append(f'{cx+rr*math.cos(a):.1f} {cy+rr*math.sin(a):.1f}')
    d='M'+'L'.join(q)+'Z'; ro,ri=R-h-R*.16,R*.27
    for i in range(sp):
        a0=i*2*math.pi/sp+turn+.16; a1=(i+1)*2*math.pi/sp+turn-.16; b0=a0+.2; b1=a1-.2; P=lambda a,z:f'{cx+z*math.cos(a):.1f} {cy+z*math.sin(a):.1f}'
        d+=f'M{P(a0,ro)}A{ro:.1f} {ro:.1f} 0 0 1 {P(a1,ro)}L{P(b1,ri)}A{ri:.1f} {ri:.1f} 0 0 0 {P(b0,ri)}Z'
    return f'<g filter="url(#ns)"><path d="{d}" fill="{fill}" fill-rule="evenodd" stroke="#5E4212" stroke-width=".6"/></g><circle cx="{cx}" cy="{cy}" r="{max(3.2,R*.14):.1f}" fill="#54308A" stroke="#FFF3C4" stroke-width="1.4"/><circle cx="{cx-1}" cy="{cy-1}" r="1.1" fill="#E9DCFF"/>'
def accent(kind,x,y,w,h):
    """The Modern answer to the tube vent, drawn inside its window."""
    cy=y+h/2
    if kind=='gears':
        o=f'<radialGradient id="ug"><stop offset="0" stop-color="#8A5BFF" stop-opacity=".95"/><stop offset="1" stop-color="#8A5BFF" stop-opacity="0"/></radialGradient>'
        o+=f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="#0F0A1E"/>'+''.join(f'<ellipse cx="{x+w*q}" cy="{cy}" rx="78" ry="46" fill="url(#ug)" opacity=".75"/>' for q in(.14,.4,.66,.9))
        for X,Y,R,n,s,t in((28,20,35,36,5,.2),(80,34,22,22,4,.5),(124,26,27,28,5,.1),(172,30,25,26,4,.4),(219,22,27,28,6,0),(263,33,22,22,4,.3),(310,24,31,32,5,.6)): o+=gear(x+X,y+Y,R,n,'url(#bz)',s,t)
        return o+f'<path d="M{x-4} {y+h-9}H{x+w+4}" stroke="url(#bz)" stroke-width="3"/><path d="M{x} {y}H{x+w}V{y+12}Q{x+w/2} {y+26} {x} {y+32}Z" fill="#fff" fill-opacity=".09"/>'
    if kind=='light':
        o=f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="#0F0A1E"/><rect x="{x+20}" y="{cy-9}" width="{w-40}" height="18" rx="9" fill="#FFC93C" fill-opacity=".55" filter="url(#bl)"/>'
        for i in range(21):
            q=abs(i-10)/10; c=mix('#FFE08A','#6A45C8',min(1,q*1.15)); X=x+14+i*(w-28)/20; hh=(h-18)*(1-.62*q); o+=f'<rect x="{X-4.5:.1f}" y="{cy-hh/2:.1f}" width="9" height="{hh:.1f}" rx="3" fill="{c}"/><rect x="{X-2:.1f}" y="{cy-hh/2+3:.1f}" width="2.5" height="{max(2,hh-6):.1f}" rx="1.2" fill="#fff" fill-opacity=".45"/>'
        return o
    o=f'<linearGradient id="ul" x2="1"><stop offset="0" stop-color="#4A2BA8"/><stop offset=".5" stop-color="#9A6BFF"/><stop offset="1" stop-color="#4A2BA8"/></linearGradient><rect x="{x}" y="{y}" width="{w}" height="{h}" fill="url(#ul)"/><ellipse cx="{x+w/2}" cy="{cy}" rx="{w*.4}" ry="{h*.5}" fill="#E0CCFF" fill-opacity=".55" filter="url(#bl)"/>'
    s=10.5; d=f'M{x-9} {y-9}H{x+w+9}V{y+h+9}H{x-9}Z'; z=s-2.1
    for j in range(-1,int(h/(s*1.5))+2):
        for i in range(-1,int(w/(s*1.732))+2):
            X=x+i*s*1.732+(j%2)*s*.866+4; Y=y+j*s*1.5+6; d+='M'+'L'.join(f'{X+z*math.sin(k*math.pi/3):.1f} {Y+z*math.cos(k*math.pi/3):.1f}' for k in range(6))+'Z'
    return o+f'<g filter="url(#ns)"><path d="{d}" fill="url(#bz)" fill-rule="evenodd" stroke="#FFF3C4" stroke-opacity=".5" stroke-width=".5"/></g>'
def screen(t,miles=400,rot=-28,card=60,wear=0,vent=None):
    k,name,era,mode,pc,m,f,mk,lt,nd,lub,glow=t; retro=era=='retro'; light=mode=='light'; C=LT if light else DK; W,HH=390,844; cx,cy=195,230
    num="Barlow Condensed, sans-serif"; paleface=light and k.endswith('2'); B,L=(8,4) if retro else (7,3); rnd=random.Random(7)
    d=metal('bz',m)+f'<linearGradient id="bi" x1="0" y1="0" x2=".7" y2="1"><stop offset="0" stop-color="{m[1]}"/><stop offset="1" stop-color="{m[0]}"/></linearGradient><radialGradient id="fc" cx=".5" cy=".42" r=".65"><stop offset="0" stop-color="{f[0]}"/><stop offset="1" stop-color="{f[1]}"/></radialGradient><filter id="sh" x="-20%" y="-20%" width="140%" height="150%"><feDropShadow dx="0" dy="4" stdDeviation="5" flood-color="#0B0816" flood-opacity="{.3 if light else .55}"/></filter><filter id="ns" x="-60%" y="-20%" width="220%" height="140%"><feDropShadow dx="1.5" dy="2.5" stdDeviation="1.6" flood-color="#0B0816" flood-opacity=".4"/></filter><radialGradient id="vg"><stop offset=".8" stop-color="#0B0816" stop-opacity="0"/><stop offset="1" stop-color="#0B0816" stop-opacity="{.16 if paleface else .5}"/></radialGradient><linearGradient id="gl" x2=".4" y2="1"><stop offset="0" stop-color="#fff" stop-opacity="{.1 if retro else .13}"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient><linearGradient id="dr"><stop offset="0" stop-color="{("#7A4A1E" if retro else "#54457F") if paleface else "#0B0816"}" stop-opacity="{.5 if paleface else .75}"/><stop offset=".24" stop-color="#0B0816" stop-opacity="0"/><stop offset=".76" stop-color="#0B0816" stop-opacity="0"/><stop offset="1" stop-color="{("#7A4A1E" if retro else "#54457F") if paleface else "#0B0816"}" stop-opacity="{.5 if paleface else .75}"/></linearGradient><clipPath id="wc"><rect width="{350-2*(B+L)}" height="{130-2*(B+L)}" rx="{4 if retro else 12}"/></clipPath>'
    if glow:
        edge=k=='Retro1'
        d+=(f'<radialGradient id="tb"><stop offset=".5" stop-color="#FF9A3C" stop-opacity="0"/><stop offset=".86" stop-color="#FF9A3C" stop-opacity="{glow*.55:.2f}"/><stop offset="1" stop-color="#FFC36B" stop-opacity="{glow:.2f}"/></radialGradient>' if edge else f'<radialGradient id="tb" cx=".5" cy="1" r=".95"><stop offset="0" stop-color="#FFA53C" stop-opacity="{glow}"/><stop offset="1" stop-color="#FFA53C" stop-opacity="0"/></radialGradient>')
        d+=f'<linearGradient id="tg" x2="0" y2="1"><stop offset="0" stop-color="#FFB45A" stop-opacity="{glow*.7:.2f}"/><stop offset=".4" stop-color="#FF9A3C" stop-opacity="0"/><stop offset="1" stop-color="#FF9A3C" stop-opacity="{glow:.2f}"/></linearGradient><radialGradient id="gw"><stop offset=".74" stop-color="#FF9A3C" stop-opacity="{.5 if light else .5}"/><stop offset="1" stop-color="#FF9A3C" stop-opacity="0"/></radialGradient><filter id="bl" x="-30%" y="-60%" width="160%" height="220%"><feGaussianBlur stdDeviation="13"/></filter><filter id="b3" x="-80%" y="-80%" width="260%" height="260%"><feGaussianBlur stdDeviation="2.5"/></filter><radialGradient id="tu" cx=".5" cy=".62" r=".6"><stop offset="0" stop-color="#FFE9B8"/><stop offset=".35" stop-color="#FFA53C" stop-opacity=".95"/><stop offset=".8" stop-color="#E0661A" stop-opacity=".6"/><stop offset="1" stop-color="#7A2E2A" stop-opacity=".5"/></radialGradient>'
    if vent: d+='<filter id="bl" x="-30%" y="-60%" width="160%" height="220%"><feGaussianBlur stdDeviation="11"/></filter>'
    if wear: d+=WEARDEF(light)
    if retro: d+=hammer(pc,light); o=f'<rect width="{W}" height="{HH}" fill="url(#hm)"/>'
    else: d+=twill(pc,light)+f'<linearGradient id="mt" x2=".6" y2="1"><stop offset="0" stop-color="#fff" stop-opacity="{.3 if light else .07}"/><stop offset="1" stop-color="{"#8F82B8" if light else "#000"}" stop-opacity="{.16 if light else .28}"/></linearGradient>'; o=f'<rect width="{W}" height="{HH}" fill="url(#tw)"/><rect width="{W}" height="{HH}" fill="url(#mt)"/>'
    if wear: o+=panelwear(rnd,wear,light,W,HH)
    if glow: o+=f'<circle cx="{cx}" cy="{cy}" r="204" fill="url(#gw)"/><rect x="14" y="392" width="362" height="138" rx="14" fill="#FF9A3C" fill-opacity="{.55 if light else .5}" filter="url(#bl)"/>'
    if retro:
        for x,y,a in((30,92,20),(360,92,70),(30,372,-35),(360,372,8)): o+=f'<g transform="translate({x} {y}) rotate({a})"><circle r="8" fill="{"url(#st)" if wear and x==360 and y==372 else "url(#bz)"}" stroke="#0B0816" stroke-opacity=".5"/><path d="M-5.5 0H5.5" stroke="#0B0816" stroke-opacity=".7" stroke-width="2"/></g>'
    Rf=151-B-L; Ro=Rf-4
    o+=f'<g filter="url(#sh)"><circle cx="{cx}" cy="{cy}" r="151" fill="url(#bz)"/></g><circle cx="{cx}" cy="{cy}" r="{Rf+L}" fill="url(#bi)"/><circle cx="{cx}" cy="{cy}" r="{Rf}" fill="url(#fc)"/>'
    if glow: o+=f'<circle cx="{cx}" cy="{cy}" r="{Rf}" fill="url(#tb)"/>'
    for g in range(0,360,5):
        big=g%30==0; med=g%10==0
        o+=f'<path d="M{cx} {cy-Ro}v{17 if big else 12 if med else 7}" stroke="{mk}" stroke-width="{3 if big else 1.8}" stroke-opacity="{rnd.uniform(.72,1) if wear else 1:.2f}" transform="rotate({g+card} {cx} {cy})"/>'
    if wear: o+=f'<circle cx="{cx}" cy="{cy}" r="{Rf}" filter="url(#gr)" opacity="{.4+.15*wear:.2f}"/>'+''.join(f'<circle cx="{cx+100*math.cos(a):.1f}" cy="{cy+100*math.sin(a):.1f}" r="{q:.1f}" fill="#C98A3C" fill-opacity=".16"/>' for a,q in[(rnd.uniform(0,6.28),rnd.uniform(2,7)) for _ in range(6*wear)])
    for i,n in enumerate(['N','3','6','E','12','15','S','21','24','W','30','33']):
        c=n.isalpha(); o+=f'<text x="{cx}" y="{cy-Ro+(43 if c else 39)}" font-family="{num}" font-weight="700" font-size="{27 if c else 20}" fill="{lt if c else mk}" text-anchor="middle" transform="rotate({i*30+card} {cx} {cy})">{n}</text>'
    n=f'<path d="M0 -92 L10 -66 H3.6 V62 L10 70 V88 L0 80 L-10 88 V70 L-3.6 62 V-66 H-10 Z" fill="{nd}"/>' if retro else f'<path d="M0 -96 L7 -8 H-7 Z" fill="{nd}"/><path d="M-5 8 H5 L3 62 H-3 Z" fill="{mk}" fill-opacity=".5"/>'
    o+=f'<circle cx="{cx}" cy="{cy}" r="{Rf}" fill="url(#vg)"/><g transform="translate({cx} {cy}) rotate({rot:.2f})"><g filter="url(#ns)">{n}</g></g><circle cx="{cx}" cy="{cy}" r="{14 if retro else 15}" fill="url(#bz)" stroke="#0B0816" stroke-opacity=".4"/>'+(f'<path d="M{cx-7} {cy+3}L{cx+7} {cy-3}" stroke="#0B0816" stroke-opacity=".65" stroke-width="2"/>' if retro else f'<circle cx="{cx}" cy="{cy}" r="8" fill="{f[1]}"/>')
    o+=f'<path d="M{cx} {cy-Ro+11}l9 -20h-18Z" fill="{lub}"/><path d="M{cx-118} {cy-52}A129 129 0 0 1 {cx+98} {cy-84}Q{cx} {cy-72} {cx-118} {cy-52}Z" fill="url(#gl)"/>'
    G=396; rx=12 if retro else 22; ww,wh=350-2*(B+L),130-2*(B+L)
    def frame(y,h): return f'<g filter="url(#sh)"><rect x="20" y="{y}" width="350" height="{h}" rx="{rx}" fill="url(#bz)"/></g><rect x="{20+B}" y="{y+B}" width="{350-2*B}" height="{h-2*B}" rx="{rx-B+(2 if retro else 0)}" fill="url(#bi)"/>'
    o+=frame(G,130)+f'<g transform="translate({20+B+L} {G+B+L})"><g clip-path="url(#wc)"><rect width="{ww}" height="{wh}" fill="url(#fc)"/>'+(f'<rect width="{ww}" height="{wh}" fill="url(#tg)"/>' if glow else '')+tape(miles*MI,ww,wh,mk,mk,num,700,13,21)
    o+=f'<rect width="{ww}" height="{wh}" fill="url(#dr)"/><g filter="url(#ns)" fill="{nd}"><path d="M{ww/2-1.5} 0h3V{wh}h-3Z"/><path d="M{ww/2-9} 0h18l-9 12Z"/><path d="M{ww/2-9} {wh}h18l-9 -12Z"/></g></g></g>'
    if retro:
        vy=692; o+=f'<rect x="14" y="{vy-6}" width="362" height="92" rx="14" fill="#FF9A3C" fill-opacity=".7" filter="url(#bl)"/>'+frame(vy,80)+f'<clipPath id="vc"><rect x="32" y="{vy+12}" width="326" height="56" rx="4"/></clipPath><g clip-path="url(#vc)"><rect x="32" y="{vy+12}" width="326" height="56" fill="#1A0E1E"/>'
        for i in range(5):
            x=62+i*66.5; big=i in(1,3); tw=17 if big else 13; h=58 if big else 50; dim=.35 if wear and i==3 else 1; o+=f'<g opacity="{dim}">'; y=vy+74-h
            o+=f'<ellipse cx="{x}" cy="{vy+48}" rx="36" ry="36" fill="#FF8A1E" fill-opacity=".8" filter="url(#bl)"/><path d="M{x-tw} {vy+74}V{y+tw}Q{x-tw} {y+2} {x-4} {y+1}L{x} {y-3}L{x+4} {y+1}Q{x+tw} {y+2} {x+tw} {y+tw}V{vy+74}Z" fill="url(#tu)" stroke="#FFC98A" stroke-opacity=".55"/><rect x="{x-6}" y="{vy+34}" width="12" height="32" rx="2" fill="#2A1526" fill-opacity=".5"/><path d="M{x-2.5} {vy+66}V{vy+30}H{x+2.5}V{vy+66}" fill="none" stroke="#FFB04A" stroke-width="3" filter="url(#b3)"/><path d="M{x-2.5} {vy+66}V{vy+30}H{x+2.5}V{vy+66}" fill="none" stroke="#FFE7B0" stroke-width="1.4"/></g>'
        o+=''.join(f'<rect x="26" y="{vy+12+j*16+10:.1f}" width="338" height="4.6" fill="{mix(m[1],m[0],.45)}"/><rect x="26" y="{vy+12+j*16+10:.1f}" width="338" height="1" fill="{m[2]}" fill-opacity=".8"/>' for j in range(3))+'</g>'
    elif vent: o+=f'<rect x="14" y="688" width="362" height="88" rx="22" fill="{"#FFC93C" if vent=="light" else "#8A5BFF"}" fill-opacity=".3" filter="url(#bl)"/>'+frame(692,80)+f'<clipPath id="vc"><rect x="30" y="702" width="330" height="60" rx="12"/></clipPath><g clip-path="url(#vc)">'+accent(vent,30,702,330,60)+'</g>'
    if wear: o+=brasswear(rnd,wear,'c',cx=cx,cy=cy,R=151,B=B)+brasswear(rnd,wear,'r',x=20,y=G,w=350,h=130,rx=rx,B=B)+brasswear(rnd,wear,'r',x=20,y=692,w=350,h=80,rx=rx,B=B)+glasswear(rnd,wear,cx,cy,Rf,Rf)+glasswear(rnd,wear,195,G+65,155,48)
    br=f'1.5px solid {mix(m[0],"#000000",.1) if light else m[0]}' if retro else f'1px solid {"#FFFFFF" if light else "#54457F"}'; rr=8 if retro else 18
    cardc=C['card'] if not light else '#FBF9FF'
    st=lambda a,b:f'<div style="background: {cardc}; border: {br}; border-radius: {rr}px; padding: 10px 14px"><div style="color: {C["soft"]}; font: 400 15px/1.35 Barlow, sans-serif">{a}</div><div style="font: 700 28px/1.1 {num}{"; color: #FFD08A; text-shadow: 0 0 10px rgba(255,154,60,.75)" if retro and not light else ""}">{b}</div></div>'
    bt=lambda a,e='':f'<button style="min-height: 48px; border-radius: {10 if retro else 24}px; border: {e or br}; background: {cardc}; color: {C["text"]}; font: 600 16px Barlow, sans-serif; padding: 0 8px">{a}</button>'
    ic=lambda p,a,c,r=0:f'<button aria-label="{a}" style="width: 44px; height: 44px; box-sizing: border-box; border-radius: 22px; border: {br}; background: {cardc}; color: {c}; padding: 0; display: flex; align-items: center; justify-content: center"><svg width="20" height="20" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">{p}</svg></button>'
    plate=f'background: {C["ground"]}; border: {br}; border-radius: {10 if retro else 24}px'
    body=f'<div style="position: relative; width: {W}px; height: {HH}px; overflow: hidden; color: {C["text"]}; background: {pc}"><svg width="{W}" height="{HH}" viewBox="0 0 {W} {HH}" role="img" aria-label="Radio compass and distance drum, {name}, {mode}" style="position: absolute; left: 0; top: 0; display: block"><defs>{d}</defs>{o}</svg><div style="position: absolute; left: 20px; right: 20px; top: 16px; display: flex; align-items: center; gap: 10px">{ic("<path d=&quot;M12 4 L6 10 L12 16&quot;/>".replace("&quot;",chr(34)),"Back",C["text"])}<h1 style="margin: 0 auto 0 0; padding: 7px 14px; {plate}; font: 700 25px/1.1 {num}">Red-Eye Run</h1>{ic("<path d=&quot;M3 4 H17 V14 H9 L5 17.5 V14 H3 Z&quot;/>".replace("&quot;",chr(34)),"Send feedback","#7A4B00" if light else "#FFC93C")}</div><div style="position: absolute; left: 20px; right: 20px; top: 542px; display: flex; flex-direction: column; gap: 12px"><div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px">{st("Elapsed","9:42:18")}{st("Time left of 48 h","38:17:42")}</div><div style="display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px">{bt("Clue")}{bt("Team")}{bt("Safety","2px solid "+C["alert"])}</div></div><div style="position: absolute; left: 20px; right: 20px; bottom: 20px; padding: 8px 12px; text-align: center; {plate}; color: {C["soft"]}; font: 400 15px/1.4 Barlow, sans-serif">Trail recording. Last check-in 6 min ago.</div>'+(cardwear(rnd,wear) if wear else '')+'</div>'
    return body
def page(title,body): return f'''<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>{title}</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Barlow+Condensed:wght@600;700&amp;family=Barlow:wght@400;500;600&amp;display=swap">
<style>
body{{margin:0}}
</style>
</helmet>
{body}
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{{"$preview":{{"width":390,"height":844}}}}'>
class Component extends DCLogic {{
renderVals() {{ return {{}}; }}
}}
</script>
</body>
</html>
'''
def std(light):
    s=open(SB+('MainLight' if light else 'Main')+'.dc.html').read()
    return re.sub(r'href="[A-Za-z]+\.dc\.html"','href="#"',s)
N4=[('Worn',T[0],dict(wear=1),'Retro, Well Used'),('Worn',T[1],dict(wear=1),'Retro, Well Used'),('Beaten',T[0],dict(wear=2),'Retro, Hard Life'),('Beaten',T[1],dict(wear=2),'Retro, Hard Life'),
('Gears',T[4],dict(vent='gears'),'Modern A, Clockwork'),('Gears',T[5],dict(vent='gears'),'Modern A, Clockwork'),('LightBar',T[4],dict(vent='light'),'Modern B, Light Bar'),('LightBar',T[5],dict(vent='light'),'Modern B, Light Bar'),
('Grille',T[4],dict(vent='grille'),'Modern C, Lit Grille'),('Grille',T[5],dict(vent='grille'),'Modern C, Lit Grille')]
if __name__=='__main__':
    idx=json.load(open(R+'canvas.json')); OFF=3900
    if 'r4' not in idx['notes']:
        for x in list(idx['boards'].values())+list(idx['notes'].values()): x['y']+=OFF
        os.rename(R+'Main.dc.html',R+'StandardDark.dc.html'); idx['boards']['StandardDark.dc.html']=idx['boards'].pop('Main.dc.html'); idx['order']=['StandardDark.dc.html' if f=='Main.dc.html' else f for f in idx['order']]
    new={}
    for i,(f,t,kw,n) in enumerate(N4):
        fn='Main.dc.html' if i==0 else f'{f}{t[3].title()}.dc.html'; ti=f'{n}, {t[3].title()}'
        open(R+fn,'w').write(page(ti,screen(t,**kw))); new[fn]=dict(x=[0,470,1060,1530][i%4],y=1200*(i//4),w=390,h=844,title=ti)
    idx['boards']={**{k:v for k,v in idx['boards'].items() if k not in new},**new}; idx['order']=list(new)+[f for f in idx['order'] if f not in new]
    idx['notes'].update(r4=dict(x=0,y=-240,text='Round 4: Retro, Aged',kind='title1',maxW=1920),r4b=dict(x=0,y=960,text='Round 4: Modern Accents',kind='title1',maxW=1920))
    json.dump(idx,open(R+'canvas.json','w'),indent=1)
