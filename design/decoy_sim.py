import math,random
random.seed(1); R=random
def disk(r): a=R.random()*2*math.pi; q=r*math.sqrt(R.random()); return complex(q*math.cos(a),q*math.sin(a))
def race(D,pct,settle):
    # finish at 0. Decoys: one per zone, next one unlocks by distance to the CURRENT decoy, so a change leaks nothing extra
    zones=[D]
    while zones[-1]>2: zones.append(zones[-1]/2)
    dec=[disk(pct*z) for z in zones]+[0j]; th=zones[1:]+[1.0]
    p=complex(D,0); k=0; n=0; e=0; L=0; unk={}; step=max(D/20000,.005)
    while abs(p)>.03:
        while k<len(dec)-1 and abs(p-dec[k])<th[k]: k+=1
        for m in (400,200,100,50,10,3):
            if m not in unk and abs(p)<=m and k<len(dec): unk[m]=abs(dec[k])
        t=dec[k]; d=t-p; n=n-1 if n>0 else 60; e=R.gauss(0,settle/2) if n==60 else e
        d=d*complex(math.cos(e),math.sin(e)) if k<len(dec)-1 else d; s=min(step,abs(d)) if abs(d)>0 else step
        if abs(d)<1e-9: k=min(k+1,len(dec)-1); continue
        p+=d/abs(d)*s; L+=s
        if L>3*D: return None
    return L/D,unk

for pct in(.08,.10):
  for D in(412,980,20):
    rs=[race(D,pct,math.radians(3)) for _ in range(300)]; ls=sorted(r[0]-1 for r in rs if r); o=[]
    for m in(400,100,10,3):
        v=sorted(r[1][m] for r in rs if r and m in r[1])
        if v and m<=D: o.append(f'{m}mi: typ {v[len(v)//2]:.1f} max {v[-1]:.1f}')
    print(f'{pct:.0%} {D}: extra {ls[len(ls)//2]:.1%}/{ls[-1]:.1%} lost {sum(r is None for r in rs)} |','; '.join(o))
