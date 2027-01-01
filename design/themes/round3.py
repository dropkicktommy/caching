"""Round 3: the standard colors, with only texture and polish changed. Every option as a real race screen, dark and light."""
import json,math,os,re,sys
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
def screen(t,miles=400,rot=-28,card=60):
    k,name,era,mode,pc,m,f,mk,lt,nd,lub,glow=t; retro=era=='retro'; light=mode=='light'; C=LT if light else DK; W,HH=390,844; cx,cy=195,230
    num="Barlow Condensed, sans-serif"; paleface=light and k.endswith('2')
    d=metal('bz',m)+f'<linearGradient id="bi" x1="0" y1="0" x2=".7" y2="1"><stop offset="0" stop-color="{m[1]}"/><stop offset="1" stop-color="{m[0]}"/></linearGradient><radialGradient id="fc" cx=".5" cy=".42" r=".65"><stop offset="0" stop-color="{f[0]}"/><stop offset="1" stop-color="{f[1]}"/></radialGradient><filter id="sh" x="-20%" y="-20%" width="140%" height="150%"><feDropShadow dx="0" dy="4" stdDeviation="5" flood-color="#0B0816" flood-opacity="{.3 if light else .55}"/></filter><filter id="ns" x="-60%" y="-20%" width="220%" height="140%"><feDropShadow dx="1.5" dy="2.5" stdDeviation="1.6" flood-color="#0B0816" flood-opacity=".4"/></filter><radialGradient id="vg"><stop offset=".8" stop-color="#0B0816" stop-opacity="0"/><stop offset="1" stop-color="#0B0816" stop-opacity="{.16 if paleface else .5}"/></radialGradient><linearGradient id="gl" x2=".4" y2="1"><stop offset="0" stop-color="#fff" stop-opacity="{.1 if retro else .13}"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient><linearGradient id="dr"><stop offset="0" stop-color="{("#7A4A1E" if retro else "#54457F") if paleface else "#0B0816"}" stop-opacity="{.5 if paleface else .75}"/><stop offset=".24" stop-color="#0B0816" stop-opacity="0"/><stop offset=".76" stop-color="#0B0816" stop-opacity="0"/><stop offset="1" stop-color="{("#7A4A1E" if retro else "#54457F") if paleface else "#0B0816"}" stop-opacity="{.5 if paleface else .75}"/></linearGradient><clipPath id="wc"><rect width="322" height="100" rx="{5 if retro else 12}"/></clipPath>'
    if glow:
        edge=k=='Retro1'
        d+=(f'<radialGradient id="tb"><stop offset=".5" stop-color="#FF9A3C" stop-opacity="0"/><stop offset=".86" stop-color="#FF9A3C" stop-opacity="{glow*.55:.2f}"/><stop offset="1" stop-color="#FFC36B" stop-opacity="{glow:.2f}"/></radialGradient>' if edge else f'<radialGradient id="tb" cx=".5" cy="1" r=".95"><stop offset="0" stop-color="#FFA53C" stop-opacity="{glow}"/><stop offset="1" stop-color="#FFA53C" stop-opacity="0"/></radialGradient>')
        d+=f'<linearGradient id="tg" x2="0" y2="1"><stop offset="0" stop-color="#FFB45A" stop-opacity="{glow*.7:.2f}"/><stop offset=".4" stop-color="#FF9A3C" stop-opacity="0"/><stop offset="1" stop-color="#FF9A3C" stop-opacity="{glow:.2f}"/></linearGradient><radialGradient id="gw"><stop offset=".74" stop-color="#FF9A3C" stop-opacity="{.5 if light else .5}"/><stop offset="1" stop-color="#FF9A3C" stop-opacity="0"/></radialGradient><filter id="bl" x="-30%" y="-60%" width="160%" height="220%"><feGaussianBlur stdDeviation="13"/></filter><filter id="b3" x="-80%" y="-80%" width="260%" height="260%"><feGaussianBlur stdDeviation="2.5"/></filter><radialGradient id="tu" cx=".5" cy=".62" r=".6"><stop offset="0" stop-color="#FFE9B8"/><stop offset=".35" stop-color="#FFA53C" stop-opacity=".95"/><stop offset=".8" stop-color="#E0661A" stop-opacity=".6"/><stop offset="1" stop-color="#7A2E2A" stop-opacity=".5"/></radialGradient>'
    if retro: d+=hammer(pc,light); o=f'<rect width="{W}" height="{HH}" fill="url(#hm)"/>'
    else: d+=twill(pc,light)+f'<linearGradient id="mt" x2=".6" y2="1"><stop offset="0" stop-color="#fff" stop-opacity="{.3 if light else .07}"/><stop offset="1" stop-color="{"#8F82B8" if light else "#000"}" stop-opacity="{.16 if light else .28}"/></linearGradient>'; o=f'<rect width="{W}" height="{HH}" fill="url(#tw)"/><rect width="{W}" height="{HH}" fill="url(#mt)"/>'
    if glow: o+=f'<circle cx="{cx}" cy="{cy}" r="204" fill="url(#gw)"/><rect x="14" y="392" width="362" height="138" rx="14" fill="#FF9A3C" fill-opacity="{.55 if light else .5}" filter="url(#bl)"/>'
    if retro:
        for x,y,a in((30,92,20),(360,92,70),(30,372,-35),(360,372,8)): o+=f'<g transform="translate({x} {y}) rotate({a})"><circle r="8" fill="url(#bz)" stroke="#0B0816" stroke-opacity=".5"/><path d="M-5.5 0H5.5" stroke="#0B0816" stroke-opacity=".7" stroke-width="2"/></g>'
    Rf=139 if retro else 144; Ro=Rf-4
    o+=f'<g filter="url(#sh)"><circle cx="{cx}" cy="{cy}" r="151" fill="url(#bz)"/></g><circle cx="{cx}" cy="{cy}" r="{Rf+4 if retro else Rf+2}" fill="url(#bi)"/><circle cx="{cx}" cy="{cy}" r="{Rf}" fill="url(#fc)"/>'
    if glow: o+=f'<circle cx="{cx}" cy="{cy}" r="{Rf}" fill="url(#tb)"/>'
    for g in range(0,360,5):
        big=g%30==0; med=g%10==0
        o+=f'<path d="M{cx} {cy-Ro}v{17 if big else 12 if med else 7}" stroke="{mk}" stroke-width="{3 if big else 1.8}" transform="rotate({g+card} {cx} {cy})"/>'
    for i,n in enumerate(['N','3','6','E','12','15','S','21','24','W','30','33']):
        c=n.isalpha(); o+=f'<text x="{cx}" y="{cy-Ro+(43 if c else 39)}" font-family="{num}" font-weight="700" font-size="{27 if c else 20}" fill="{lt if c else mk}" text-anchor="middle" transform="rotate({i*30+card} {cx} {cy})">{n}</text>'
    n=f'<path d="M0 -92 L10 -66 H3.6 V62 L10 70 V88 L0 80 L-10 88 V70 L-3.6 62 V-66 H-10 Z" fill="{nd}"/>' if retro else f'<path d="M0 -96 L7 -8 H-7 Z" fill="{nd}"/><path d="M-5 8 H5 L3 62 H-3 Z" fill="{mk}" fill-opacity=".5"/>'
    o+=f'<circle cx="{cx}" cy="{cy}" r="{Rf}" fill="url(#vg)"/><g transform="translate({cx} {cy}) rotate({rot:.2f})"><g filter="url(#ns)">{n}</g></g><circle cx="{cx}" cy="{cy}" r="{14 if retro else 15}" fill="url(#bz)" stroke="#0B0816" stroke-opacity=".4"/>'+(f'<path d="M{cx-7} {cy+3}L{cx+7} {cy-3}" stroke="#0B0816" stroke-opacity=".65" stroke-width="2"/>' if retro else f'<circle cx="{cx}" cy="{cy}" r="8" fill="{f[1]}"/>')
    o+=f'<path d="M{cx} {cy-Ro+11}l9 -20h-18Z" fill="{lub}"/><path d="M{cx-118} {cy-52}A129 129 0 0 1 {cx+98} {cy-84}Q{cx} {cy-72} {cx-118} {cy-52}Z" fill="url(#gl)"/>'
    G=396; rx=10 if retro else 22
    o+=f'<g filter="url(#sh)"><rect x="20" y="{G}" width="350" height="130" rx="{rx}" fill="url(#bz)"/></g><rect x="28" y="{G+8}" width="334" height="114" rx="{rx-4}" fill="url(#bi)"/><g transform="translate(34 {G+15})"><g clip-path="url(#wc)"><rect width="322" height="100" fill="url(#fc)"/>'+('<rect width="322" height="100" fill="url(#tg)"/>' if glow else '')+tape(miles*MI,322,100,mk,mk,num,700,13,21)
    o+=f'<rect width="322" height="100" fill="url(#dr)"/><g filter="url(#ns)" fill="{nd}"><path d="M159.5 0h3V100h-3Z"/><path d="M152 0h18l-9 12Z"/><path d="M152 100h18l-9 -12Z"/></g></g></g>'
    if retro:
        vy=692; o+=f'<rect x="14" y="{vy-6}" width="362" height="92" rx="14" fill="#FF9A3C" fill-opacity=".7" filter="url(#bl)"/><g filter="url(#sh)"><rect x="20" y="{vy}" width="350" height="80" rx="10" fill="url(#bz)"/></g><rect x="26" y="{vy+6}" width="338" height="68" rx="6" fill="#1A0E1E"/>'
        for i in range(5):
            x=62+i*66.5; big=i in(1,3); tw=18 if big else 14; h=62 if big else 54; y=vy+74-h
            o+=f'<ellipse cx="{x}" cy="{vy+48}" rx="36" ry="36" fill="#FF8A1E" fill-opacity=".8" filter="url(#bl)"/><path d="M{x-tw} {vy+74}V{y+tw}Q{x-tw} {y+2} {x-4} {y+1}L{x} {y-3}L{x+4} {y+1}Q{x+tw} {y+2} {x+tw} {y+tw}V{vy+74}Z" fill="url(#tu)" stroke="#FFC98A" stroke-opacity=".55"/><rect x="{x-6}" y="{vy+34}" width="12" height="32" rx="2" fill="#2A1526" fill-opacity=".5"/><path d="M{x-2.5} {vy+66}V{vy+30}H{x+2.5}V{vy+66}" fill="none" stroke="#FFB04A" stroke-width="3" filter="url(#b3)"/><path d="M{x-2.5} {vy+66}V{vy+30}H{x+2.5}V{vy+66}" fill="none" stroke="#FFE7B0" stroke-width="1.4"/>'
        o+=''.join(f'<rect x="26" y="{vy+6+j*17+14:.1f}" width="338" height="4.6" fill="{mix(m[1],m[0],.45)}"/><rect x="26" y="{vy+6+j*17+14:.1f}" width="338" height="1" fill="{m[2]}" fill-opacity=".8"/>' for j in range(3))
    br=f'1.5px solid {mix(m[0],"#000000",.1) if light else m[0]}' if retro else f'1px solid {"#FFFFFF" if light else "#54457F"}'; rr=8 if retro else 18
    cardc=C['card'] if not light else '#FBF9FF'
    st=lambda a,b:f'<div style="background: {cardc}; border: {br}; border-radius: {rr}px; padding: 10px 14px"><div style="color: {C["soft"]}; font: 400 15px/1.35 Barlow, sans-serif">{a}</div><div style="font: 700 28px/1.1 {num}{"; color: #FFD08A; text-shadow: 0 0 10px rgba(255,154,60,.75)" if retro and not light else ""}">{b}</div></div>'
    bt=lambda a,e='':f'<button style="min-height: 48px; border-radius: {10 if retro else 24}px; border: {e or br}; background: {cardc}; color: {C["text"]}; font: 600 16px Barlow, sans-serif; padding: 0 8px">{a}</button>'
    ic=lambda p,a,c,r=0:f'<button aria-label="{a}" style="width: 44px; height: 44px; box-sizing: border-box; border-radius: 22px; border: {br}; background: {cardc}; color: {c}; padding: 0; display: flex; align-items: center; justify-content: center"><svg width="20" height="20" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">{p}</svg></button>'
    plate=f'background: {C["ground"]}; border: {br}; border-radius: {10 if retro else 24}px'
    body=f'<div style="position: relative; width: {W}px; height: {HH}px; overflow: hidden; color: {C["text"]}; background: {pc}"><svg width="{W}" height="{HH}" viewBox="0 0 {W} {HH}" role="img" aria-label="Radio compass and distance drum, {name}, {mode}" style="position: absolute; left: 0; top: 0; display: block"><defs>{d}</defs>{o}</svg><div style="position: absolute; left: 20px; right: 20px; top: 16px; display: flex; align-items: center; gap: 10px">{ic("<path d=&quot;M12 4 L6 10 L12 16&quot;/>".replace("&quot;",chr(34)),"Back",C["text"])}<h1 style="margin: 0 auto 0 0; padding: 7px 14px; {plate}; font: 700 25px/1.1 {num}">Red-Eye Run</h1>{ic("<path d=&quot;M3 4 H17 V14 H9 L5 17.5 V14 H3 Z&quot;/>".replace("&quot;",chr(34)),"Send feedback","#7A4B00" if light else "#FFC93C")}</div><div style="position: absolute; left: 20px; right: 20px; top: 542px; display: flex; flex-direction: column; gap: 12px"><div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px">{st("Elapsed","9:42:18")}{st("Time left of 48 h","38:17:42")}</div><div style="display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px">{bt("Clue")}{bt("Team")}{bt("Safety","2px solid "+C["alert"])}</div></div><div style="position: absolute; left: 20px; right: 20px; bottom: 20px; padding: 8px 12px; text-align: center; {plate}; color: {C["soft"]}; font: 400 15px/1.4 Barlow, sans-serif">Trail recording. Last check-in 6 min ago.</div></div>'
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
if __name__=='__main__':
    idx=json.load(open(R+'canvas.json')); OFF=3500
    if 'r3' not in idx['notes']:
        for x in list(idx['boards'].values())+list(idx['notes'].values()): x['y']+=OFF
        os.rename(R+'Main.dc.html',R+'R1a.dc.html'); idx['boards']['R1a.dc.html']=idx['boards'].pop('Main.dc.html'); idx['order']=['R1a.dc.html' if f=='Main.dc.html' else f for f in idx['order']]
    new={}
    def put(fn,html,x,y,t): open(R+fn,'w').write(html); new[fn]=dict(x=x,y=y,w=390,h=844,title=t)
    put('Main.dc.html',std(0),0,0,'Standard, Dark'); put('StandardLight.dc.html',std(1),470,0,'Standard, Light')
    for i,t in enumerate(T): put(f'{t[0]}{t[3].title()}.dc.html',page(f'{t[1]}, {t[3].title()}',screen(t)),[0,470,1060,1530][i%4],1200*(1+i//4),f'{t[1]}, {t[3].title()}')
    idx['boards']={**{k:v for k,v in idx['boards'].items() if k not in new},**new}; idx['order']=list(new)+[f for f in idx['order'] if f not in new]
    idx['notes'].update(r3=dict(x=0,y=-240,text='Standard, for Comparison',kind='title1',maxW=1920),r3b=dict(x=0,y=960,text='Retro: Purple Hammertone, Dingy Brass',kind='title1',maxW=1920),r3c=dict(x=0,y=2160,text='Modern: Matte Purple Carbon, Polished Brass',kind='title1',maxW=1920))
    json.dump(idx,open(R+'canvas.json','w'),indent=1)
