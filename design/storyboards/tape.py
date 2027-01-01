"""The sliding drum gauge. A fixed line reads a tape that runs from the Spot out past any distance on Earth."""
import math
K=170; MI=5280
def s(ft): return math.log(ft+30)            # even steps in ratio, with a true zero at the Spot
def marks():
    out=[(0,2,'0')]
    def dec(lo,unit,cap):                    # one decade of ticks, finer toward the Spot in real distance
        r=[]
        v=100
        while v<1000:
            step=5 if v<200 else 10 if v<400 else 20 if v<700 else 50
            lab={100:1,150:1,200:1,300:1,400:1,500:1,700:1}.get(v)
            if lo==1000 and unit==MI and v==400: lab=None
            x=v*lo/100
            if x<=cap: r.append((x*unit,2 if lab else 1 if v%(50 if v<700 else 100)==0 else 0,(f'{x:g}') if lab else None))
            v+=step
        return r
    for f in (10,20,30,40): out.append((f,0,None))
    for f in (50,): out.append((f,2,'50'))
    for f in (60,70,80,90): out.append((f,0,None))
    out+=dec(100,1,999)+dec(1000,1,4999)
    for lo in (1,10,100,1000,10000): out+=dec(lo,MI,25000)
    return out
M=marks()
def tape(ft,w,h,ink,soft,font,wt,unit_size=13,size=19,heavy=1.0):
    """Ticks and numbers wrapped round a drum, drawn in a w by h window."""
    R=w*.56; c=s(ft); cx=w/2; o=''
    def put(f):
        a=(s(f)-c)*K/R
        return None if abs(a)>1.07 else (cx+R*math.sin(a),math.cos(a))
    for f,b,t in M:
        p=put(f)
        if not p: continue
        x,k=p; ln=(h*.34,h*.27,h*.19)[2-b]
        o+=f'<path d="M{x:.1f} {h*.1:.1f}V{h*.1+ln:.1f}" stroke="{ink}" stroke-width="{(1.3,1.9,3)[b]*heavy*max(k,.45):.2f}" stroke-opacity="{min(1,.35+k):.2f}"/>'
        if t: o+=f'<text transform="translate({x:.1f} {h*.64:.1f}) scale({max(k,.3):.2f} 1)" font-size="{size}" fill-opacity="{min(1,.3+k):.2f}">{t}</text>'
    for f,t in [(0,'SPOT'),(80,'FEET'),(250,'FEET'),(800,'FEET'),(2500,'FEET')]+[(m*MI,'MILES') for m in (1.5,5,16,50,160,500,1600,5000,16000)]:
        p=put(f)
        if p: o+=f'<text transform="translate({p[0]:.1f} {h*.87:.1f}) scale({max(p[1],.3):.2f} 1)" font-size="{unit_size}" letter-spacing="2" fill="{soft}" fill-opacity="{min(1,.2+p[1]):.2f}">{t}</text>'
    return f'<g font-family="{font}" font-weight="{wt}" text-anchor="middle" fill="{ink}">{o}</g>'
