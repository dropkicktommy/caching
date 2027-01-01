import math,json,sys,os
sys.path[:0]=['/home/claude/gen',os.path.join(os.path.dirname(os.path.abspath(__file__)),'../storyboards')]
from tape import tape,MI
R='/home/claude/palettes/project/'
W,H=420,770
# texture filters: wrinkle paint, hammered enamel, brushed metal, paper, walnut
def flt(i,kind,a):
    n={'wrinkle':('fractalNoise','.11',3,4.5),'hammer':('turbulence','.045',2,3),'leather':('turbulence','.09',3,1.8),'paper':('fractalNoise','.7',3,.5),'satin':('fractalNoise','.9',2,.35),'brush':('fractalNoise','.004 .7',2,.7),'wood':('fractalNoise','.006 .09',4,2.4)}[kind]
    return f'<filter id="{i}" x="0" y="0" width="100%" height="100%"><feTurbulence type="{n[0]}" baseFrequency="{n[1]}" numOctaves="{n[2]}" seed="7" result="n"/><feDiffuseLighting in="n" surfaceScale="{n[3]}" diffuseConstant="1.05" lighting-color="#fff" result="l"><feDistantLight azimuth="235" elevation="58"/></feDiffuseLighting><feComposite in="SourceGraphic" in2="l" operator="arithmetic" k1="{a}" k2="{1-a*.86:.2f}" k3="0" k4="0"/></filter>'
def carbon(i,a,b,c): return f'<pattern id="{i}" width="12" height="12" patternTransform="scale(1.5)" patternUnits="userSpaceOnUse"><rect width="12" height="12" fill="{a}"/><g><rect width="6" height="6" fill="url(#{i}h)"/><rect x="6" y="6" width="6" height="6" fill="url(#{i}h)"/><rect x="6" width="6" height="6" fill="url(#{i}v)"/><rect y="6" width="6" height="6" fill="url(#{i}v)"/></g></pattern><linearGradient id="{i}h"><stop offset="0" stop-color="{a}"/><stop offset=".5" stop-color="{b}"/><stop offset="1" stop-color="{a}"/></linearGradient><linearGradient id="{i}v" x2="0" y2="1"><stop offset="0" stop-color="{a}"/><stop offset=".5" stop-color="{c}"/><stop offset="1" stop-color="{a}"/></linearGradient>'
# id, name, panel(kind,color), bezel stops, face(center,edge), marks, letters, needle, lubber, glow, text, materials
P=[
('R1a','R1a. Amber Tube','retro',('wrinkle','#3A2D24'),('#6B4A2E','#2B190F','#8A6238'),('#FFC66B','#C9701A'),'#2A1206','#2A1206','#7A1408','#7A1408','#FF9A2E','#F6DDB4',[('Black-brown crackle paint','#3A2D24'),('Bakelite','#4A2A18'),('Lit amber glass','#F2A53C'),('Oxblood','#7A1408')]),
('R1b','R1b. Amber on Black','retro',('wrinkle','#3A2D24'),('#C79A48','#5A3D14','#F0D490'),('#2C1808','#0D0603'),'#FFB347','#FFD08A','#FF7A2A','#FFD08A','#FF8A1E','#F6DDB4',[('Black-brown crackle paint','#3A2D24'),('Brass','#C79A48'),('Dark glass','#1A0D05'),('Lit amber print','#FFB347')]),
('R2a','R2a. Night Flight','retro',('wrinkle','#2B2F2D'),('#4A4C48','#121312','#8C7A4E'),('#1B1E1B','#0B0D0B'),'#CBDDA0','#CBDDA0','#E2EFB8','#E8A33A','#9CC46A','#D9E3C0',[('Black crackle paint','#2B2F2D'),('Worn black bezel','#4A4C48'),('Aged glow paint','#CBDDA0'),('Warning amber','#E8A33A')]),
('R2b','R2b. Night Flight, Aged','retro',('wrinkle','#2B2F2D'),('#9A8450','#3A2F18','#CDB67C'),('#1D1B17','#0C0B09'),'#E4CF9A','#E4CF9A','#F3E2B6','#D9532C','#C9A25A','#EDE0C0',[('Black crackle paint','#2B2F2D'),('Rubbed brass','#9A8450'),('Yellowed glow paint','#E4CF9A'),('Faded red','#D9532C')]),
('M2a','M2a. Titanium','modern',('brush','#8F969D'),('#DDE2E6','#6C737A','#F4F6F8'),('#23282E','#14181C'),'#DCE6EE','#FFFFFF','#58D0FF','#58D0FF',None,'#0E1318',[('Brushed titanium','#A7AEB5'),('Satin silver','#DDE2E6'),('Graphite','#23282E'),('Ice blue','#58D0FF')]),
('M2b','M2b. Dark Titanium','modern',('brush','#4A5057'),('#8D959C','#2B3036','#C3CAD0'),('#171B20','#0B0E11'),'#DCE6EE','#FFFFFF','#58D0FF','#58D0FF',None,'#F2F6F9',[('Dark brushed titanium','#4A5057'),('Satin gunmetal','#8D959C'),('Near-black','#171B20'),('Ice blue','#58D0FF')]),
('M3a','M3a. Midnight Gold','modern',('carbon',('#130E22','#4A3B7C','#2F2557')),('#FFD975','#8E6A14','#FFE9A8'),('#1C1533','#0F0B1E'),'#EFE8FF','#FFC93C','#FFC93C','#FF8A6B',None,'#F7F3FF',[('Violet carbon fiber','#2F2557'),('Satin gold','#D9A92E'),('Midnight','#1C1533'),('App gold','#FFC93C')]),
('M3b','M3b. Black and Gold','modern',('carbon',('#0C0B0F','#3A3842','#201F26')),('#D9B45A','#5E4712','#F2DCA0'),('#15131B','#08070B'),'#F2EDE0','#FFC93C','#FFC93C','#FF8A6B',None,'#F7F3FF',[('Black carbon fiber','#201F26'),('Champagne gold','#D9B45A'),('Black','#15131B'),('App gold','#FFC93C')])]
def board(p,miles=400,rot=-28,card=60):
    f,name,era,(pk,pc),(b1,b2,b3),(f1,f2),mk,lt,nd,lub,glow,tx,mats=p
    retro=era=='retro'; cx,cy=210,206; G=412
    num="'Oswald'" if retro else "'Barlow Condensed'"; wt=500 if retro else 600
    d=f'<linearGradient id="bz" x1="0" y1="0" x2=".7" y2="1"><stop offset="0" stop-color="{b3}"/><stop offset=".35" stop-color="{b1}"/><stop offset="1" stop-color="{b2}"/></linearGradient><linearGradient id="bi" x1="0" y1="0" x2=".7" y2="1"><stop offset="0" stop-color="{b2}"/><stop offset="1" stop-color="{b1}"/></linearGradient><radialGradient id="fc" cx=".5" cy="{.62 if retro else .4}" r=".66"><stop offset="0" stop-color="{f1}"/><stop offset="1" stop-color="{f2}"/></radialGradient><radialGradient id="vg" cx=".5" cy=".5" r=".5"><stop offset=".78" stop-color="#000" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity="{.45 if retro else .22}"/></radialGradient><linearGradient id="gl" x1="0" y1="0" x2=".5" y2="1"><stop offset="0" stop-color="#fff" stop-opacity="{.16 if not retro else .2}"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient><filter id="sh" x="-20%" y="-20%" width="140%" height="150%"><feDropShadow dx="0" dy="5" stdDeviation="6" flood-color="#000" flood-opacity=".45"/></filter><filter id="ns" x="-60%" y="-20%" width="220%" height="140%"><feDropShadow dx="2" dy="3" stdDeviation="2" flood-color="#000" flood-opacity=".4"/></filter><clipPath id="gc"><rect x="39" y="{G+9}" width="342" height="138" rx="{8 if retro else 20}"/></clipPath>'
    if pk=='carbon': d+=carbon('cf',*pc)+f'<linearGradient id="sheen" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".13"/><stop offset=".45" stop-color="#fff" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".3"/></linearGradient>'; bg=f'<rect width="{W}" height="{H}" fill="url(#cf)"/><rect width="{W}" height="{H}" fill="url(#sheen)"/>'
    else: d+=flt('tx',pk,{'wrinkle':.75,'hammer':.6,'wood':.7,'brush':.5,'satin':.25}[pk]); bg=f'<rect width="{W}" height="{H}" fill="{pc}" filter="url(#tx)"/>'
    if glow: d+=f'<radialGradient id="gw"><stop offset=".62" stop-color="{glow}" stop-opacity=".34"/><stop offset="1" stop-color="{glow}" stop-opacity="0"/></radialGradient><radialGradient id="tube" cx=".5" cy="1" r=".75"><stop offset="0" stop-color="{glow}" stop-opacity=".55"/><stop offset="1" stop-color="{glow}" stop-opacity="0"/></radialGradient>'+flt('pp','paper',.5); bg+=f'<circle cx="{cx}" cy="{cy}" r="215" fill="url(#gw)"/>'
    o=bg
    # screws on retro panels, light wear scratches near the edges
    if retro:
        for x,y,a in ((28,28,20),(392,28,70),(28,384,-35),(392,384,8)): o+=f'<g transform="translate({x} {y}) rotate({a})"><circle r="10" fill="url(#bz)" stroke="#000" stroke-opacity=".5"/><path d="M-7 0H7" stroke="#000" stroke-opacity=".65" stroke-width="2.5"/></g>'
    o+=f'<g filter="url(#sh)"><circle cx="{cx}" cy="{cy}" r="172" fill="url(#bz)"/></g><circle cx="{cx}" cy="{cy}" r="{160 if retro else 166}" fill="url(#bi)"/><circle cx="{cx}" cy="{cy}" r="{155 if retro else 163}" fill="url(#fc)"{" filter=%s"%chr(34)+"url(#pp)"+chr(34) if retro else ""}/>'
    if retro: o+=f'<circle cx="{cx}" cy="{cy}" r="155" fill="url(#tube)"/>'
    Ro=150 if retro else 158
    for g in range(0,360,5 if retro else 3):
        big=g%30==0; med=g%10==0 if retro else g%15==0
        o+=f'<path d="M{cx} {cy-Ro} v{18 if big else 12 if med else 7}" stroke="{mk}" stroke-width="{(3.4 if big else 1.8) if retro else (2.4 if big else 1.1)}" transform="rotate({g+card} {cx} {cy})"/>'
    for i,n in enumerate(['N','3','6','E','12','15','S','21','24','W','30','33']):
        c=n.isalpha(); o+=f'<text x="{cx}" y="{cy-Ro+(44 if c else 40)}" font-family="{num}, sans-serif" font-weight="{wt+100 if c else wt}" font-size="{26 if c else 18}" fill="{lt if c else mk}" text-anchor="middle" transform="rotate({i*30+card} {cx} {cy})">{n}</text>'
    if retro: n=f'<path d="M0 -104 L9 -78 H3 L4 78 L10 86 V104 L0 97 L-10 104 V86 L-4 78 L-3 -78 H-9 Z" fill="{nd}"/>'
    else: n=f'<path d="M0 -118 L5 -12 H-5 Z" fill="{nd}"/><path d="M-3.5 12 H3.5 L2 62 H-2 Z" fill="{mk}" fill-opacity=".55"/>'
    o+=f'<g transform="translate({cx} {cy}) rotate({rot})"><g filter="url(#ns)">{n}</g></g><circle cx="{cx}" cy="{cy}" r="{17 if retro else 19}" fill="url(#bz)" stroke="#000" stroke-opacity=".35"/>'+(f'<path d="M{cx-9} {cy+4}L{cx+9} {cy-4}" stroke="#000" stroke-opacity=".6" stroke-width="2.5"/>' if retro else f'<circle cx="{cx}" cy="{cy}" r="11" fill="{f2}"/>')
    o+=f'<path d="M{cx} {cy-Ro+10} L{cx+9} {cy-Ro-9} H{cx-9} Z" fill="{lub}"/><circle cx="{cx}" cy="{cy}" r="{155 if retro else 163}" fill="url(#vg)"/><path d="M{cx-128} {cy-60} A142 142 0 0 1 {cx+105} {cy-95} Q{cx-10} {cy-78} {cx-128} {cy-60}Z" fill="url(#gl)"/>'
    # the drum gauge: a slot in the panel, the tape behind it, a fixed line in front
    rx=14 if retro else 26; ww,wh=(326,104)
    d+=f'<linearGradient id="dr" x1="0" x2="1" y1="0" y2="0"><stop offset="0" stop-color="#000" stop-opacity=".72"/><stop offset=".2" stop-color="#000" stop-opacity=".18"/><stop offset=".5" stop-color="#000" stop-opacity="0"/><stop offset=".8" stop-color="#000" stop-opacity=".18"/><stop offset="1" stop-color="#000" stop-opacity=".72"/></linearGradient><linearGradient id="lip" x2="0" y2="1"><stop offset="0" stop-color="#000" stop-opacity=".55"/><stop offset=".16" stop-color="#000" stop-opacity="0"/></linearGradient><clipPath id="wc"><rect width="{ww}" height="{wh}" rx="{rx-8}"/></clipPath>'
    o+=f'<g filter="url(#sh)"><rect x="32" y="{G+4}" width="356" height="138" rx="{rx+4}" fill="url(#bz)"/></g><rect x="41" y="{G+13}" width="338" height="120" rx="{rx-2}" fill="url(#bi)"/><g transform="translate(47 {G+21})"><g clip-path="url(#wc)"><rect width="{ww}" height="{wh}" fill="url(#fc)"{" filter=%surl(#pp)%s"%(chr(34),chr(34)) if retro else ""}/>'+(f'<rect width="{ww}" height="{wh}" fill="url(#tube)"/>' if retro else '')
    o+=tape(miles*MI,ww,wh,mk,mk,num.replace("'","")+', sans-serif',wt,12,19 if retro else 21,1.1 if retro else .85)
    o+=f'<rect width="{ww}" height="{wh}" fill="url(#dr)"/><rect width="{ww}" height="{wh}" fill="url(#lip)"/><g filter="url(#ns)"><path d="M{ww/2-(1.6 if retro else 1.1)} 0h{3.2 if retro else 2.2}V{wh}h-{3.2 if retro else 2.2}Z" fill="{nd}"/><path d="M{ww/2-8} 0h16l-8 11Z M{ww/2-8} {wh}h16l-8 -11Z" fill="{nd}"/></g><path d="M0 0H{ww}V16Q{ww/2} 26 0 34Z" fill="url(#gl)"/></g></g>'
    sw=''.join(f'<div style="display: flex; align-items: center; gap: 10px"><span style="flex: none; width: 30px; height: 30px; border-radius: 15px; background: {c}; box-shadow: 0 0 0 2px rgba(255,255,255,.55)"></span><span>{n}</span></div>' for n,c in mats)
    plate='rgba(244,246,248,.9)' if f in('M2a',) else 'rgba(0,0,0,.62)'
    hd=num.strip("'")
    return f'''<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>{name}</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Barlow+Condensed:wght@600;700&amp;family=Barlow:wght@500&amp;family=Oswald:wght@500;600&amp;display=swap">
<style>
body{{margin:0}}
</style>
</helmet>
<div style="position: relative; width: {W}px; height: {H}px; overflow: hidden; color: {tx}"><svg width="{W}" height="{H}" viewBox="0 0 {W} {H}" role="img" aria-label="Compass and distance gauge in the {name[4:]} palette" style="position: absolute; left: 0; top: 0; display: block"><defs>{d}</defs>{o}</svg><div style="position: absolute; left: 20px; right: 20px; top: 588px; height: 162px; box-sizing: border-box; padding: 14px 18px; border-radius: {10 if retro else 20}px; background: {plate}; display: flex; flex-direction: column; gap: 12px"><h1 style="margin: 0; font: 600 26px/1.2 {hd}, sans-serif">{name}</h1><div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px 12px; font: 500 15px/1.2 Barlow, sans-serif">{sw}</div></div></div>
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{{"$preview":{{"width":{W},"height":{H}}}}}'>
class Component extends DCLogic {{
renderVals() {{ return {{}}; }}
}}
</script>
</body>
</html>
'''
if __name__=='__main__':
    for f in os.listdir(R): os.remove(R+f)
    boards={};order=[];notes={}
    def add(ps,y0,pre,build):
        for i,p in enumerate(ps):
            fn=('Main' if y0==0 and i==0 else p[0])+'.dc.html'; open(R+fn,'w').write(build(p)); order.append(fn)
            boards[fn]=dict(x=i%4*500,y=y0+i//4*(1150 if pre=='Round 1' else 890),w=W,h=H,title=p[1])
    add(P,0,'Round 2',board)
    import importlib.util as u
    sp=u.spec_from_file_location('r1',os.path.join(os.path.dirname(os.path.abspath(__file__)),'build_r1.py')); m=u.module_from_spec(sp); m_src=open(sp.origin).read(); ns={}; exec(m_src[:m_src.index('boards={};order=[]')],ns)
    add(ns['P'],2000,'Round 1',ns['board'])
    json.dump(dict(v=3,createdOnFiles=dict(v=1,at='2027-01-01T18:00:00Z'),title='spotQuest theme palettes',launch=dict(view='canvas'),pages=[],boards=boards,order=order,notes=dict(t0=dict(x=0,y=-240,text='Round 2, With the Drum Gauge',kind='title1',maxW=1920),t1=dict(x=0,y=1760,text='Retro, Round 1',kind='title1',maxW=1920),t2=dict(x=0,y=2910,text='Modern, Round 1',kind='title1',maxW=1920)),designSystems=[]),open(R+'canvas.json','w'),indent=1)
