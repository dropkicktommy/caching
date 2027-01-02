import json, math
# For the walk-through's charts: a drive, a wait, a flight, another drive, then three hours on the trail with a lunch stop.
steps=[];m=0;s=0
def go(secs,way,speed,height):
    global m,s
    for i in range(0,secs,30): steps.append({"s":s,"m":int(m),"e":round(height(i/secs),1),"w":way}); s+=30; m+=30*speed(i/secs)
go(2400,"WHEELS",lambda p:20 if .03<p<.97 else 6,lambda p:25*math.sin(p*9)*p*(1-p)*4)
go(4200,"FOOT",lambda p:.2,lambda p:0)
go(6600,"AIR",lambda p:80+150*min(1,p*6,(1-p)*6),lambda p:10300*min(1,p*5,(1-p)*5)**.8+60*p)
go(1800,"WHEELS",lambda p:15,lambda p:60+40*p)
go(10800,"FOOT",lambda p:0 if .5<p<.61 else 1.25 if p<.5 else 1.05,lambda p:100+95*math.sin(p*1.02*math.pi)**2+14*math.sin(p*19)*(1-p)*p*4)
print(json.dumps({"id":"cin-bridge","steps":steps,"baro":True,"sea":168.0,"every":30}))
