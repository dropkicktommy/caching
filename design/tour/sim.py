import json,numpy as np,pandas as pd,math,sys
from shapely.geometry import shape,Point
from shapely.strtree import STRtree
rng=np.random.default_rng(7); R=3958.8
A=pd.read_csv('airports.csv',keep_default_na=False)
rt=pd.read_csv('routes.dat',header=None)[4].value_counts()
A=A[(A.scheduled_service=='yes')&A.type.isin(['large_airport','medium_airport','small_airport'])&(A.iata_code!='')].reset_index(drop=True)
A['routes']=A.iata_code.map(rt).fillna(0)
print('scheduled airports',len(A),dict(A.type.value_counts()))
def xyz(la,lo): la,lo=np.radians(la),np.radians(lo); return np.stack([np.cos(la)*np.cos(lo),np.cos(la)*np.sin(lo),np.sin(la)],-1)
def dist(a,b,c,d): return R*2*np.arcsin(np.clip(np.linalg.norm(xyz(a,b)-xyz(c,d),axis=-1)/2,0,1))
def brg(a,b,c,d):
    a,b,c,d=map(np.radians,(a,b,c,d)); return np.degrees(np.arctan2(np.sin(d-b)*np.cos(c),np.cos(a)*np.sin(c)-np.sin(a)*np.cos(c)*np.cos(d-b)))
def away(la,lo,b,m):
    la,lo,b=map(np.radians,(la,lo,b)); q=m/R; l2=np.arcsin(np.sin(la)*np.cos(q)+np.cos(la)*np.sin(q)*np.cos(b)); return np.degrees(l2),(np.degrees(lo+np.arctan2(np.sin(b)*np.sin(q)*np.cos(la),np.cos(q)-np.sin(la)*np.sin(l2)))+540)%360-180
def flat(la,lo,b,m): # someone ruling a straight line on an ordinary flat (Mercator) map, using the miles as-is
    b=np.radians(b); l2=np.clip(la+np.degrees(m/R*np.cos(b)),-84,84); return l2,(lo+np.degrees(m/R*np.sin(b)/max(.15,math.cos(math.radians((la+l2)/2))))+540)%360-180
P=json.load(open('places.geojson'))['features']
P=[(f['properties']['latitude'],f['properties']['longitude'],f['properties']['iso_a2'],f['properties']['name']) for f in P if f['properties']['iso_a2'] not in('-99','')]
AL,AO,AC=A.latitude_deg.values,A.longitude_deg.values,A.iso_country.values
ROK=((A.type!='small_airport')&(A.routes>=5)).values # airports with a useful number of routes
def near(la,lo,mask): d=dist(la,lo,AL,AO); d=np.where(mask,d,1e9); i=int(d.argmin()); return i,d[i]
STARTS=np.where((A.type=='large_airport')&(A.iso_country=='US')&(A.routes>20))[0]
def decoy(la,lo,far,near_): # chained plan from the app, from near_ reach up to one covering the distance
    reach=near_
    while True:
        la,lo=away(la,lo,rng.random()*360,.065*reach*math.sqrt(rng.random()))
        if reach/1>=far: return la,lo
        reach*=2
def trial(mode,n=6000,checks=6):
    out=[]
    for _ in range(n):
        s=rng.choice(STARTS)
        while 1:
            p=P[rng.integers(len(P))]; la,lo=away(p[0],p[1],rng.random()*360,25*rng.random())
            if p[2]!='US' and dist(AL[s],AO[s],la,lo)>1000: break
        g,gd=near(la,lo,(AC==p[2])&ROK)
        if gd>1e8: g,gd=near(la,lo,AC==p[2])
        none=gd>1e8
        if none: g,gd=near(la,lo,ROK)
        if mode['aim']=='old': t=decoy(la,lo,dist(AL[s],AO[s],la,lo),2)
        else: t=(AL[g],AO[g])
        D=dist(AL[s],AO[s],*t); B=brg(AL[s],AO[s],*t); tried=set(); good=None; first=None; reads=[]
        for k in range(checks):
            reads.append((rng.uniform(-1,1)*mode['needle'],rng.uniform(-1,1)*mode['drum'])); e=np.mean(reads,0)
            f=flat if (mode['map']=='flat' or (mode['map']=='learn' and k==0)) else away
            x,y=f(AL[s],AO[s],B+e[0],D*(1+e[1]))
            d=dist(x,y,AL,AO); d=np.where(ROK,d,1e9)/np.maximum(1,np.log10(A.routes.values+1))**.5 # people favour bigger airports
            d[list(tried)]=1e9; i=int(d.argmin()); tried.add(i)
            ok=i==g or (AC[i]==p[2] and dist(AL[i],AO[i],la,lo)<=mode.get('ok',200))
            if first is None: first=(AC[i]==AC[g],dist(AL[i],AO[i],la,lo))
            if ok: good=k+1; break
        out.append((first[0],first[1],good or 99,none,gd,D))
    o=pd.DataFrame(out,columns='country miles good none gd D'.split())
    print(f"{mode['name']:44s} right country {o.country.mean():4.0%} | first airport to finish, median {o.miles.median():4.0f} mi, worst tenth {o.miles.quantile(.9):5.0f} | solved in 1: {(o.good<=1).mean():.0%} 2: {(o.good<=2).mean():.0%} 3: {(o.good<=3).mean():.0%} 6: {(o.good<=6).mean():.0%}")
    return o
N=int(sys.argv[1]) if len(sys.argv)>1 else 4000
M=[dict(name='Today: decoys, worn needle, globe',aim='old',needle=3.2,drum=.03,map='globe'),
 dict(name='Airport aim, worn needle, globe',aim='gate',needle=3.2,drum=.03,map='globe'),
 dict(name='Airport aim, steady needle, globe',aim='gate',needle=.5,drum=.01,map='globe'),
 dict(name='Airport aim, steady needle, flat map',aim='gate',needle=.5,drum=.01,map='flat'),
 dict(name='Airport aim, steady, flat then globe hint',aim='gate',needle=.5,drum=.01,map='learn')]
for m in M: o=trial(m,N)
print('no usable airport in country',o.none.mean()); print('gateway to finish miles: median',o.gd.median(),'p90',o.gd.quantile(.9),'p99',o.gd.quantile(.99))
c=sorted({p[2] for p in P}); hv={a for a in AC[ROK]}; print('countries without a well-served airport:',[x for x in c if x not in hv], 'without any:',[x for x in c if x not in set(AC)])
