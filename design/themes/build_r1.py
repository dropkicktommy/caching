import math,json
R='/home/claude/palettes/project/'
W,H=420,770
# texture filters: wrinkle paint, hammered enamel, brushed metal, paper, walnut
def flt(i,kind,a):
    n={'wrinkle':('fractalNoise','.11',3,4.5),'hammer':('turbulence','.045',2,3),'leather':('turbulence','.09',3,1.8),'paper':('fractalNoise','.7',3,.5),'satin':('fractalNoise','.9',2,.35),'brush':('fractalNoise','.004 .7',2,.7),'wood':('fractalNoise','.006 .09',4,2.4)}[kind]
    return f'<filter id="{i}" x="0" y="0" width="100%" height="100%"><feTurbulence type="{n[0]}" baseFrequency="{n[1]}" numOctaves="{n[2]}" seed="7" result="n"/><feDiffuseLighting in="n" surfaceScale="{n[3]}" diffuseConstant="1.05" lighting-color="#fff" result="l"><feDistantLight azimuth="235" elevation="58"/></feDiffuseLighting><feComposite in="SourceGraphic" in2="l" operator="arithmetic" k1="{a}" k2="{1-a*.86:.2f}" k3="0" k4="0"/></filter>'
def carbon(i,a,b,c): return f'<pattern id="{i}" width="12" height="12" patternTransform="scale(1.5)" patternUnits="userSpaceOnUse"><rect width="12" height="12" fill="{a}"/><g><rect width="6" height="6" fill="url(#{i}h)"/><rect x="6" y="6" width="6" height="6" fill="url(#{i}h)"/><rect x="6" width="6" height="6" fill="url(#{i}v)"/><rect y="6" width="6" height="6" fill="url(#{i}v)"/></g></pattern><linearGradient id="{i}h"><stop offset="0" stop-color="{a}"/><stop offset=".5" stop-color="{b}"/><stop offset="1" stop-color="{a}"/></linearGradient><linearGradient id="{i}v" x2="0" y2="1"><stop offset="0" stop-color="{a}"/><stop offset=".5" stop-color="{c}"/><stop offset="1" stop-color="{a}"/></linearGradient>'
# id, name, panel(kind,color), bezel stops, face(center,edge), marks, letters, needle, lubber, glow, text, materials
P=[
('RetroAmberTube','R1. Amber Tube','retro',('wrinkle','#3A2D24'),('#6B4A2E','#2B190F','#8A6238'),('#FFC66B','#C9701A'),'#2A1206','#2A1206','#7A1408','#7A1408','#FF9A2E','#F6DDB4',[('Black-brown crackle paint','#2A211B'),('Bakelite','#4A2A18'),('Lit amber glass','#F2A53C'),('Oxblood','#7A1408')]),
('RetroNightFlight','R2. Night Flight','retro',('wrinkle','#2B2F2D'),('#4A4C48','#121312','#8C7A4E'),('#1B1E1B','#0B0D0B'),'#CBDDA0','#CBDDA0','#E2EFB8','#E8A33A','#9CC46A','#D9E3C0',[('Black crackle paint','#1E2120'),('Worn brass edge','#8C7A4E'),('Aged glow paint','#CBDDA0'),('Warning amber','#E8A33A')]),
('RetroWalnutRadio','R3. Walnut Radio','retro',('wood','#6E4022'),('#E3C27A','#8A6423','#F4DFA4'),('#FFF0C9','#E3BE7C'),'#40230F','#8C2A12','#1F120A','#8C2A12','#FFB95A','#FFEBC8',[('Walnut','#6E4022'),('Polished brass','#C79A48'),('Ivory paper, lit from behind','#F6DDA6'),('Brick red','#8C2A12')]),
('RetroFieldSet','R4. Field Set','retro',('hammer','#5E6653'),('#8B917E','#353A2E','#A9AE99'),('#2B2118','#120C08'),'#FFD9A0','#FF9B45','#FF7A2A','#FFD9A0','#FF7A1E','#FFF1DC',[('Hammered olive enamel','#5E6653'),('Steel','#8B917E'),('Tube-lit brown glass','#3A2412'),('Hot orange','#FF7A2A')]),
('ModernRedline','M1. Redline','modern',('carbon',('#101113','#4A4F55','#2B2F34')),('#5A5E64','#1A1C1F','#8A8F96'),('#17181B','#0B0C0E'),'#E9ECEF','#FFFFFF','#FF3B30','#FF3B30',None,'#F2F4F6',[('Gloss carbon fiber','#1D1F22'),('Dark satin metal','#5A5E64'),('Cool white','#E9ECEF'),('Signal red','#FF3B30')]),
('ModernTitanium','M2. Titanium','modern',('brush','#8F969D'),('#DDE2E6','#6C737A','#F4F6F8'),('#23282E','#14181C'),'#DCE6EE','#FFFFFF','#58D0FF','#58D0FF',None,'#0E1318',[('Brushed titanium','#A7AEB5'),('Satin silver','#DDE2E6'),('Graphite','#23282E'),('Ice blue','#58D0FF')]),
('ModernMidnightGold','M3. Midnight Gold','modern',('carbon',('#130E22','#4A3B7C','#2F2557')),('#FFD975','#8E6A14','#FFE9A8'),('#1C1533','#0F0B1E'),'#EFE8FF','#FFC93C','#FFC93C','#FF8A6B',None,'#F7F3FF',[('Violet carbon fiber','#1F1838'),('Satin gold','#D9A92E'),('Midnight','#1C1533'),('App gold','#FFC93C')]),
('ModernPorcelain','M4. Porcelain','modern',('satin','#E4E6E8'),('#FFFFFF','#B4B9BE','#FFFFFF'),('#FBFCFC','#E9ECEE'),'#2A2F35','#111418','#E8500A','#E8500A',None,'#15191D',[('Satin white','#E4E6E8'),('Soft silver','#C6CBCF'),('Graphite print','#2A2F35'),('Burnt orange','#E8500A')])]
def board(p):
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
        o+=f'<path d="M{cx} {cy-Ro} v{18 if big else 12 if med else 7}" stroke="{mk}" stroke-width="{(3.4 if big else 1.8) if retro else (2.4 if big else 1.1)}" transform="rotate({g+60} {cx} {cy})"/>'
    for i,n in enumerate(['N','3','6','E','12','15','S','21','24','W','30','33']):
        c=n.isalpha(); o+=f'<text x="{cx}" y="{cy-Ro+(44 if c else 40)}" font-family="{num}, sans-serif" font-weight="{wt+100 if c else wt}" font-size="{26 if c else 18}" fill="{lt if c else mk}" text-anchor="middle" transform="rotate({i*30+60} {cx} {cy})">{n}</text>'
    if retro: n=f'<path d="M0 -104 L9 -78 H3 L4 78 L10 86 V104 L0 97 L-10 104 V86 L-4 78 L-3 -78 H-9 Z" fill="{nd}"/>'
    else: n=f'<path d="M0 -118 L5 -12 H-5 Z" fill="{nd}"/><path d="M-3.5 12 H3.5 L2 62 H-2 Z" fill="{mk}" fill-opacity=".55"/>'
    o+=f'<g transform="translate({cx} {cy}) rotate(-28)"><g filter="url(#ns)">{n}</g></g><circle cx="{cx}" cy="{cy}" r="{17 if retro else 19}" fill="url(#bz)" stroke="#000" stroke-opacity=".35"/>'+(f'<path d="M{cx-9} {cy+4}L{cx+9} {cy-4}" stroke="#000" stroke-opacity=".6" stroke-width="2.5"/>' if retro else f'<circle cx="{cx}" cy="{cy}" r="11" fill="{f2}"/>')
    o+=f'<path d="M{cx} {cy-Ro+10} L{cx+9} {cy-Ro-9} H{cx-9} Z" fill="{lub}"/><circle cx="{cx}" cy="{cy}" r="{155 if retro else 163}" fill="url(#vg)"/><path d="M{cx-128} {cy-60} A142 142 0 0 1 {cx+105} {cy-95} Q{cx-10} {cy-78} {cx-128} {cy-60}Z" fill="url(#gl)"/>'
    # distance gauge, 400 of 500 miles
    rx=12 if retro else 24
    o+=f'<g filter="url(#sh)"><rect x="32" y="{G+2}" width="356" height="152" rx="{rx+3}" fill="url(#bz)"/></g><rect x="39" y="{G+9}" width="342" height="138" rx="{rx-4}" fill="url(#fc)"{" filter=%surl(#pp)%s"%(chr(34),chr(34)) if retro else ""}/>'
    if retro: o+=f'<rect x="39" y="{G+9}" width="342" height="138" rx="8" fill="url(#tube)"/>'
    gx,gy,Rr=210,G+266,222; Q=lambda a,q:(gx+q*math.sin(math.radians(a)),gy-q*math.cos(math.radians(a)))
    s=''
    for v in range(0,501,20):
        a=-44+88*v/500; big=v%100==0; (x1,y1),(x2,y2)=Q(a,Rr),Q(a,Rr-(18 if big else 9)); s+=f'<path d="M{x1:.1f} {y1:.1f}L{x2:.1f} {y2:.1f}" stroke="{mk}" stroke-width="{(3 if big else 1.6) if retro else (2.4 if big else 1.1)}"/>'
        if big: x,y=Q(a,Rr-36); s+=f'<text x="{x:.1f}" y="{y+6:.1f}" transform="rotate({a:.1f} {x:.1f} {y:.1f})">{v}</text>'
    (xa,ya),(xb,yb)=Q(-44,Rr),Q(44,Rr)
    o+=f'<path d="M{xa:.1f} {ya:.1f}A{Rr} {Rr} 0 0 1 {xb:.1f} {yb:.1f}" fill="none" stroke="{mk}" stroke-width="{2 if retro else 1.4}"/><g font-family="{num}, sans-serif" font-weight="{wt}" font-size="17" text-anchor="middle" fill="{mk}">{s}<text x="210" y="{G+122}" font-size="15" letter-spacing="2">MILES</text></g><g clip-path="url(#gc)"><g transform="rotate({-44+88*.8:.1f} {gx} {gy})" filter="url(#ns)"><path d="M{gx-3} {gy-70} L{gx-1} {gy-Rr+5} H{gx+1} L{gx+3} {gy-70}Z" fill="{nd}"/></g><path d="M39 {G+9} H381 V{G+34} Q210 {G+54} 39 {G+74}Z" fill="url(#gl)"/></g>'
    sw=''.join(f'<div style="display: flex; align-items: center; gap: 10px"><span style="flex: none; width: 30px; height: 30px; border-radius: 15px; background: {c}; box-shadow: 0 0 0 2px rgba(255,255,255,.55)"></span><span>{n}</span></div>' for n,c in mats)
    plate='rgba(244,246,248,.9)' if f in('ModernTitanium','ModernPorcelain') else 'rgba(0,0,0,.62)'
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
boards={};order=[]
for i,p in enumerate(P):
    fn=('Main' if i==0 else p[0])+'.dc.html'; open(R+fn,'w').write(board(p))
    boards[fn]=dict(x=i%4*500,y=i//4*1150,w=W,h=H,title=p[1]); order.append(fn)
json.dump(dict(v=3,createdOnFiles=dict(v=1,at='2027-01-01T18:00:00Z'),title='spotQuest theme palettes',launch=dict(view='canvas'),pages=[],boards=boards,order=order,notes=dict(t1=dict(x=0,y=-240,text='Retro, Round 1',kind='title1',maxW=1920),t2=dict(x=0,y=910,text='Modern, Round 1',kind='title1',maxW=1920)),designSystems=[]),open(R+'canvas.json','w'),indent=1)
