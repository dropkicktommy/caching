import csv,sys,math,statistics as s,subprocess
k,enc=sys.argv[1:3]; T=list(csv.DictReader(subprocess.run(['openssl','enc','-d','-aes-256-cbc','-pbkdf2','-k',k,'-in',enc],capture_output=True,text=True).stdout.splitlines()))
def d(a,b,c,e):
    a,b,c,e=map(math.radians,(a,b,c,e)); h=math.sin((c-a)/2)**2+math.cos(a)*math.cos(c)*math.sin((e-b)/2)**2; return 2*3958.76*math.asin(math.sqrt(h))
for f in sys.argv[3:]:
    A={r['case']:r for r in csv.DictReader(open(f))}; print(f.split('/')[-1])
    for g in('solo','team',''):
        R=[r for r in T if r['case'].startswith(g)]; e=[];b=[]
        for r in R: m=float(r['miles_left']); e.append(d(float(r['lat']),float(r['lon']),float(A[r['case']]['lat']),float(A[r['case']]['lon']))/m); b.append(float(r['decoy_error_miles'])/m)
        print(f"  {g or 'all':5s} attacker median {s.median(e):.3f} mean {s.mean(e):.3f} | bar median {s.median(b):.3f} mean {s.mean(b):.3f} | beat bar {sum(x<y for x,y in zip(e,b))}/{len(R)} | within 1% of miles left: {sum(x<.01 for x in e)}")
