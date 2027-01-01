import json,random,collections
T=json.load(open('cldr/package/supplemental/territoryInfo.json'))['supplemental']['territoryInfo']
P=json.load(open('places.geojson'))['features']; cs=sorted({f['properties']['iso_a2'] for f in P}-{'-99','','US','AQ'})
def need(c):
    """What a visitor must plan for: none if most people or an official use covers English, else the most spoken official language."""
    L=T.get(c,{}).get('languagePopulation',{}); 
    if not L: return None
    pct=lambda l: float(L[l]['_populationPercent']); off=[l for l in L if '_officialStatus' in L[l] and 'regional' not in L[l]['_officialStatus']]
    if L.get('en') and (pct('en')>=50 or 'en' in off): return 'en'
    return max(off or L,key=pct).split('_')[0]
N={c:need(c) for c in cs}; N={c:l for c,l in N.items() if l}; by=collections.defaultdict(list)
for c,l in N.items(): by[l].append(c)
one=[c for c,l in N.items() if len(by[l])==1]
print('countries',len(N),'English enough',len(by['en']),'language names the country',len(one),f'{len(one)/len(N):.0%}')
print({l:len(v) for l,v in by.items() if len(v)>1})
random.seed(3)
for legs in(1,3,5):
    k=sum(any(len(by[N[c]])==1 for c in random.sample(list(N),legs)) for _ in range(20000))/20000; print(legs,'legs: list names at least one country outright',f'{k:.0%}')
