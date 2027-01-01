import glob,re,base64,sys
from playwright.sync_api import sync_playwright
R='/home/claude/caching-storyboards/project/'
css=''
for fam,d,ws in (('Barlow','x_fontsource-barlow-[0-9]*',(400,500,600)),('Barlow Condensed','x_fontsource-barlow-condensed*',(600,700))):
    for w in ws:
        f=glob.glob(f'/home/claude/gen/{d}/package/files/*-latin-{w}-normal.woff2')[0]
        css+=f"@font-face{{font-family:'{fam}';font-weight:{w};src:url(data:font/woff2;base64,{base64.b64encode(open(f,'rb').read()).decode()})}}"
import json
idx=json.load(open(R+'canvas.json'))
rows={}
for k,b in idx['boards'].items(): rows.setdefault((b['page'],b['y']),[]).append((b['x'],k))
with sync_playwright() as pw:
    br=pw.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox'])
    for y,v in sorted(rows.items()):
        h='<style>'+css+'body{margin:0;background:#888;display:flex;gap:16px;padding:16px}</style>'
        for x,k in sorted(v):
            s=open(R+k).read(); m=re.search(r'</helmet>(.*)</x-dc>',s,re.S).group(1)
            h+=f'<div class="f" data-k="{k}">{m}</div>'
        pg=br.new_page(viewport={'width':16+406*len(v),'height':876}); pg.set_content(h); pg.wait_for_timeout(300)
        print(pg.evaluate('''()=>[...document.querySelectorAll('.f')].map(f=>{const r=f.firstElementChild;const R=r.getBoundingClientRect();let b=0,w=[];r.querySelectorAll('*').forEach(e=>{const q=e.getBoundingClientRect();if(!e.closest('svg')){b=Math.max(b,q.bottom-R.top);if(q.right>R.right+1)w.push(e.textContent.slice(0,20))}});return f.dataset.k+' bottom='+Math.round(b)+' wide='+w.join('|')})'''))
        pg.screenshot(path=f'/home/claude/gen/{y[0]}{y[1]//1224+1}.png')
