"""Turns the app's purples into another color and leaves gold, brass, glow and warnings alone. Lightness never changes, so contrast holds."""
import re,math
COLORS={'Purple':None,'Navy':(256,1.0),'Forest':(158,.72),'Oxblood':(14,.95),'Graphite':(285,.14)}
def _lab(h):
    r,g,b=[(c/12.92 if c<=.04045 else ((c+.055)/1.055)**2.4) for c in(int(h[i:i+2],16)/255 for i in(1,3,5))]
    l,m,s=[x**(1/3) for x in(.4122214708*r+.5363325363*g+.0514459929*b,.2119034982*r+.6806995451*g+.1073969566*b,.0883024619*r+.2817188376*g+.6299787005*b)]
    return .2104542553*l+.793617785*m-.0040720468*s,1.9779984951*l-2.428592205*m+.4505937099*s,.0259040371*l+.7827717662*m-.808675766*s
def _rgb(L,a,b):
    l,m,s=[x**3 for x in(L+.3963377774*a+.2158037573*b,L-.1055613458*a-.0638541728*b,L-.0894841775*a-1.291485548*b)]
    return 4.0767416621*l-3.3077115913*m+.2309699292*s,-1.2684380046*l+2.6097574011*m-.3413193965*s,-.0041960863*l-.7034186147*m+1.707614701*s
def turn(h,to):
    if to is None: return h
    L,a,b=_lab(h); C=math.hypot(a,b); H=math.degrees(math.atan2(b,a))%360
    if not(270<=H<=325) or C<.006: return h
    hue,k=to; C*=k
    while True:
        q=_rgb(L,C*math.cos(math.radians(hue)),C*math.sin(math.radians(hue)))
        if all(-.002<=x<=1.002 for x in q) or C<.001: break
        C*=.96
    return '#'+''.join(f'{round(255*min(1,max(0,(x*12.92 if x<=.0031308 else 1.055*x**(1/2.4)-.055)))):02X}' for x in(max(0,v) for v in q))
def recolor(s,name): return re.sub(r'#[0-9A-Fa-f]{6}\b',lambda m:turn(m[0].upper(),COLORS[name]),s)
if __name__=='__main__':
    import sys; sys.argv=['x']; from PIL import Image,ImageDraw,ImageFont
    import importlib.util as u
    sp=u.spec_from_file_location('r4','/home/claude/palettes/round4.py'); r4=u.module_from_spec(sp); sp.loader.exec_module(r4)
    SB='/home/claude/caching-storyboards/project/'; body=lambda f:re.search(r'</helmet>(.*)</x-dc>',open(SB+f+'.dc.html').read(),re.S).group(1)
    src=open('/home/claude/palettes/shot3.py').read(); ns={}; exec("import glob,base64\ncss=''"+src.split("css=''")[1].split("N=[")[0],ns)
    from playwright.sync_api import sync_playwright
    S=[('Home',body('Home')),('Standard',body('Main')),('Retro',r4.screen(r4.T[0],wear=1)),('Modern',r4.screen(r4.T[4],vent='light')),('Home, Light',body('HomeLight')),('Retro, Light',r4.screen(r4.T[1],wear=1)),('Modern, Light',r4.screen(r4.T[5],vent='light'))]
    w,h=260,563; im=Image.new('RGB',(130+len(S)*(w+10),50+len(COLORS)*(h+14)),'#FFFFFF'); d=ImageDraw.Draw(im); ft=ImageFont.truetype('/tmp/bc.ttf',26)
    with sync_playwright() as p:
        b=p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); g=b.new_page(viewport=dict(width=390,height=844))
        for i,(t,_) in enumerate(S): d.text((130+i*(w+10),10),t,fill='#18122B',font=ft)
        for j,c in enumerate(COLORS):
            d.text((8,50+j*(h+14)+h//2),c,fill='#18122B',font=ft)
            for i,(t,s) in enumerate(S): g.set_content(f'<style>{ns["css"]}body{{margin:0}}</style>{recolor(s,c)}'); g.wait_for_timeout(120); g.screenshot(path='/tmp/q.png'); im.paste(Image.open('/tmp/q.png').convert('RGB').resize((w,h)),(130+i*(w+10),50+j*(h+14)))
    im.save('/home/claude/out/color-options.png')
