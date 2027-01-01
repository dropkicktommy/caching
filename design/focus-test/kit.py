"""Tester kit: numbered pictures of every screen, three to a sheet, plus what a screen reader would say and where each button goes."""
import json,re,sys,glob,base64,html,os
from html.parser import HTMLParser
from playwright.sync_api import sync_playwright
out,only=sys.argv[1],set(sys.argv[2].split(',')) if len(sys.argv)>2 else None
R='/home/claude/caching-storyboards/project/'; os.makedirs(out,exist_ok=True)
idx=json.load(open(R+'canvas.json')); B=[(b['y'],b['x'],k[:-8],b['title']) for k,b in idx['boards'].items() if b['page']=='dark']; B.sort()
num={k:t.split(' ')[0] for _,_,k,t in B}; flows={n['y']+240:n['text'] for n in idx['notes'].values() if n.get('kind')=='title1' and n['page']=='dark'}
src=open('/home/claude/gen/shot.py').read(); ns={}; exec(src[:src.index('import json')],ns); css=ns['css']
class P(HTMLParser):
    def __init__(s): super().__init__(); s.o=[]; s.skip=0; s.st=[]
    def handle_starttag(s,t,a):
        a=dict(a)
        if t in('input','br','path','circle','rect','link','meta'):
            if t=='input': s.o.append(f"[text box, value: {a.get('value') or 'empty'}]")
            return
        role=a.get('role') or t; lab=a.get('aria-label','')
        if t=='div' and role=='img': s.o.append(f'[image: {lab}]'); s.skip+=1; s.st.append((t,1,None)); return
        if a.get('aria-hidden')=='true' or (t=='svg') or t in('style','script'):
            if t=='svg' and a.get('aria-hidden')!='true' and lab: s.o.append(f'[image: {lab}]')
            s.skip+=1; s.st.append((t,1,None)); return
        if s.skip: s.st.append((t,0,None)); return
        end=None
        if t=='a': d=a.get('href','').replace('.dc.html',''); end=f" -> {num[d]}]" if d in num else ']'; s.o.append(('[tab'+(', selected' if a.get('aria-selected')=='true' else '')+': ' if role=='tab' else '[link: ')+lab)
        elif t=='button': st=''.join(f', {k[5:]} {a[k]}' for k in('aria-pressed','aria-checked') if k in a); s.o.append(f"[{'switch' if role=='switch' else 'button'}{st}: {lab}"); end=']'
        elif t=='h2': s.o.append('\n## ')
        elif role=='slider': s.o.append(f"[slider {lab}: {a.get('aria-valuetext')}]")
        elif t=='div': s.o.append(' / ')
        s.st.append((t,0,end))
    def handle_endtag(s,t):
        if not s.st or t in('input','br','path','circle','rect','link','meta'): return
        while s.st:
            x=s.st.pop()
            if x[1]: s.skip-=1
            if x[2]: s.o.append(x[2])
            if x[0]==t: break
    def handle_data(s,d):
        if not s.skip and d.strip(): s.o.append(d.strip()+' ')
T=[]; sel=[b for b in B if not only or b[2] in only]; last=None
body={}
for y,x,k,t in sel:
    s=open(R+k+'.dc.html').read(); body[k]=re.search(r'</helmet>(.*)</x-dc>',s,re.S).group(1); p=P(); p.feed(body[k])
    if flows[y]!=last: last=flows[y]; T.append('\n==== '+last+' ====')
    T.append(f'\n--- Screen {t} ---\n'+re.sub(r'\n\s*\n','\n',re.sub(r'(\s*/\s*)+',' / ',''.join(p.o))).strip(' /'))
open(out+'/screens.txt','w').write('\n'.join(T))
with sync_playwright() as pw:
    br=pw.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); pg=br.new_page(viewport={'width':1234,'height':900})
    for i in range(0,len(sel),3):
        g=sel[i:i+3]; h='<style>'+css+'body{margin:0;background:#999;display:flex;gap:16px;padding:10px 16px}.c{font:600 17px Barlow;color:#000;margin-bottom:6px}</style>'+''.join(f'<div><div class="c">{t}</div>{body[k]}</div>' for _,_,k,t in g)
        pg.set_content(h); pg.wait_for_timeout(250); pg.screenshot(path=f'{out}/sheet{i//3+1:02d}.png')
print(len(sel),'screens',len(glob.glob(out+'/sheet*.png')),'sheets',len(open(out+'/screens.txt').read()),'chars')
