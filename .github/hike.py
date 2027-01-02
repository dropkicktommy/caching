import json, math
# Three hours on the trail for the walk-through's charts, with a lunch stop.
steps=[];m=0
for s in range(0,10801,30):
    if not 5400<s<6600: m+=30*(1.25 if s<5400 else 1.05)
    x=m/12000
    steps.append({"s":s,"m":int(m),"e":round(95*math.sin(x*math.pi)**2+14*math.sin(x*19)*(1-x)*x*4,1)})
print(json.dumps({"id":"cin-bridge","steps":steps,"baro":True,"sea":168.0,"drove":18400,"every":30}))
