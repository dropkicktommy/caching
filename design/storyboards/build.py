import json,os,re
R='/home/claude/caching-storyboards/project/'
G,D,S,L,T,M,C='@A@','@BG@','@S@','@L@','@T@','@M@','@C@'
GF,INK,DI,TL,DM='#FFC93C','#18122B','#251C40','#54457F','#B9AFD3'
TH={'':dict(A='#FFC93C',BG='#18122B',S='#251C40',L='#54457F',T='#F7F3FF',M='#B9AFD3',C='#FF8A6B',H='#FFDD80'),
'Light':dict(A='#7A4B00',BG='#F1EEF9',S='#FFFFFF',L='#8F82B8',T='#1B1430',M='#5C5178',C='#B03A17',H='#573500')}
HF="'Barlow Condensed', sans-serif"
BACK='<path d="M12 4 L6 10 L12 16"/>'
def ic(p,s=20,c='currentColor'): return f'<svg width="{s}" height="{s}" viewBox="0 0 20 20" fill="none" stroke="{c}" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" style="flex: none">{p}</svg>'
CHECK='<path d="M4 10.5 L8.5 15 L16 6"/>'; LOCK='<rect x="4" y="9" width="12" height="8" rx="2"/><path d="M7 9 V6 a3 3 0 0 1 6 0 V9"/>'
WARN='<path d="M10 3 L18 17 H2 Z"/><path d="M10 8 V12"/>'
def btn(t,h=None,kind='gold',extra=''):
    bg,fg={'gold':(GF,INK),'dark':(S,T),'line':('transparent',T)}[kind]
    b=f'border: {"2px solid "+L if kind=="line" else "0"}'
    st=f'box-sizing: border-box; min-height: 56px; {b}; border-radius: 28px; background: {bg}; color: {fg}; font: 600 18px Barlow, sans-serif; display: flex; align-items: center; justify-content: center; text-decoration: none; padding: 0 20px; {extra}'
    return f'<a href="{h}.dc.html" style="{st}">{t}</a>' if h else f'<button style="{st}">{t}</button>'
def small(t,h=None,kind='gold'): return btn(t,h,kind,'min-height: 44px; border-radius: 22px; font-size: 16px; padding: 0 18px')
def top(t,back=None):
    st=f'width: 44px; height: 44px; border: 0; border-radius: 22px; background: {S}; color: {T}; display: flex; align-items: center; justify-content: center; flex: none'
    b=f'<a href="{back}.dc.html" aria-label="Back" style="{st}">{ic(BACK)}</a>' if back else f'<button aria-label="Back" style="{st}">{ic(BACK)}</button>'
    return f'<div style="display: flex; align-items: center; gap: 14px">{b}<h1 style="margin: 0; font-family: {HF}; font-weight: 700; font-size: 28px">{t}</h1></div>'
def num(t,s=32,c=T,x=''): return f'<div style="font-family: {HF}; font-weight: 700; font-size: {s}px; line-height: 1.1; color: {c}; {x}">{t}</div>'
def mut(t,s=16): return f'<div style="color: {M}; font-size: {s}px; line-height: 1.4">{t}</div>'
def p(t,s=17): return f'<div style="font-size: {s}px; line-height: 1.45">{t}</div>'
def h2(t): return f'<h2 style="margin: 0; font-family: {HF}; font-weight: 700; font-size: 22px">{t}</h2>'
def col(*a,g=12,x=''): return f'<div style="display: flex; flex-direction: column; gap: {g}px; {x}">{"".join(a)}</div>'
def row(*a,g=12,x=''): return f'<div style="display: flex; align-items: center; justify-content: space-between; gap: {g}px; {x}">{"".join(a)}</div>'
def card(*a,g=8,x=''): return col(*a,g=g,x=f'background: {S}; border-radius: 18px; padding: 16px; {x}')
def grid(n,*a,g=12): return f'<div style="display: grid; grid-template-columns: repeat({n}, minmax(0, 1fr)); gap: {g}px">{"".join(a)}</div>'
def stat(l,v,c=T): return card(mut(l,15),num(v,28,c),g=0,x='padding: 12px 14px')
def bottom(*a): return col(*a,g=10,x='margin-top: auto')
def line(i,t,s='',c=G): return f'<div style="display: flex; gap: 12px; align-items: flex-start">{ic(i,22,c)}<div style="line-height: 1.35">{t}{"<br>" if s else ""}<span style="color: {M}">{s}</span></div></div>'
def pill(t,on=False): return f'<button aria-pressed="{"true" if on else "false"}" style="min-height: 44px; border: 0; border-radius: 22px; padding: 0 16px; white-space: nowrap; background: {GF if on else S}; color: {INK if on else T}; font: 600 16px Barlow, sans-serif">{t}</button>'
def needle(sz,rot=0): return f'<svg width="{sz}" height="{sz}" viewBox="0 0 318 318" aria-hidden="true"><circle cx="159" cy="159" r="158" fill="{DI}"/><circle cx="159" cy="159" r="146" fill="none" stroke="{GF}" stroke-width="16" stroke-dasharray="3 7.19"/><g transform="rotate({rot} 159 159)"><path d="M159 48 L190 176 L159 156 L128 176 Z" fill="{GF}"/><path d="M159 270 L176 186 L159 176 L142 186 Z" fill="{TL}"/></g></svg>'
def coin(sz,inner): return f'<svg width="{sz}" height="{sz}" viewBox="0 0 200 200" aria-hidden="true"><circle cx="100" cy="100" r="98" fill="{GF}"/><circle cx="100" cy="100" r="92" fill="none" stroke="{INK}" stroke-width="8" stroke-dasharray="2.5 5.53"/><circle cx="100" cy="100" r="78" fill="none" stroke="{INK}" stroke-width="4"/>{inner}</svg>'
LK=f'<rect x="66" y="92" width="68" height="50" rx="8" fill="{INK}"/><path d="M80 92 V78 a20 20 0 0 1 40 0 V92" fill="none" stroke="{INK}" stroke-width="10"/>'
CK=f'<path d="M62 102 L90 130 L140 74" fill="none" stroke="{INK}" stroke-width="14" stroke-linecap="round" stroke-linejoin="round"/>'
def nav(a):
    I={'Quests':('<path d="M5 17 V3 H15 L12 7 L15 11 H5"/>','Home'),'Discover':('<circle cx="9" cy="9" r="6"/><path d="M14 14 L18 18"/>','Discover'),'Profile':('<circle cx="10" cy="7" r="4"/><path d="M3 18 c1-5 13-5 14 0"/>','Profile')}
    return '<nav aria-label="Main" style="margin: auto -20px -20px; padding: 8px 20px 14px; background: '+S+'; display: grid; grid-template-columns: repeat(3, minmax(0, 1fr))">'+''.join(f'<a href="{h}.dc.html" style="min-height: 52px; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 3px; text-decoration: none; font-size: 15px; font-weight: 600; color: {G if k==a else M}">{ic(i,22)}{k}</a>' for k,(i,h) in I.items())+'</nav>'
def field(l,v,id,ph=''): return f'<div style="display: flex; flex-direction: column; gap: 6px"><label for="{id}" style="color: {M}">{l}</label><input id="{id}" value="{v}" placeholder="{ph}" style="box-sizing: border-box; width: 100%; height: 50px; border: 2px solid {L}; border-radius: 14px; background: {D}; color: {T}; font: 500 17px Barlow, sans-serif; padding: 0 14px"></div>'
def mp(h,inner,lab="Map"): return f'<svg width="350" height="{h}" viewBox="0 0 350 {h}" role="img" aria-label="{lab}" style="border-radius: 18px; background: {S}; display: block"><g stroke="{L}" fill="none" stroke-width="3"><path d="M0 {h*.7:.0f} C90 {h*.5:.0f} 190 {h*.85:.0f} 350 {h*.45:.0f}"/><path d="M70 0 C90 {h*.4:.0f} 40 {h*.7:.0f} 80 {h}"/><path d="M250 0 C230 {h*.35:.0f} 290 {h*.6:.0f} 260 {h}"/><path d="M0 {h*.2:.0f} L350 {h*.12:.0f}" stroke-width="1.5"/></g>{inner}</svg>'

CAL='<rect x="3" y="4" width="14" height="13" rx="2"/><path d="M3 8.5 H17 M7 2 V5 M13 2 V5"/>'
CLK='<circle cx="10" cy="10" r="7"/><path d="M10 6 V10 L13 12"/>'
PINP='<path d="M10 18 C4 11 4 3 10 3 C16 3 16 11 10 18 Z"/>'
CHEV='<path d="M8 4 L14 10 L8 16"/>'
NAVI='<path d="M10 2 L15 17 L10 13.5 L5 17 Z"/>'
RUL='<path d="M3 10 H17 M3 6 V14 M17 6 V14"/>'
SHOE='<path d="M3 5 V14 H17 V12 C17 10.5 13 10 11 5 Z M3 17 H17"/>'
CHAT='<path d="M3 4 H17 V14 H9 L5 17.5 V14 H3 Z"/>'
def when(d,m,c=T): return f'<div style="display: flex; flex-wrap: wrap; gap: 4px 16px; font-weight: 600; color: {c}"><span style="display: flex; align-items: center; gap: 6px">{ic(CAL,18)}{d}</span><span style="display: flex; align-items: center; gap: 6px">{ic(CLK,18)}{m}</span></div>'
import math
def swing(name,base,rests,secs,zeta=.22,freq=1.1,scale=1,org='159px 159px'):
    """Keyframes from a damped spring: every rest differs, so no single reading is the truth."""
    dt=.01; x=rests[-1]; v=0; n=int(secs/dt); hold=secs/len(rests); w=2*math.pi*freq; out=[]
    for i in range(n+1):
        t=i*dt; tgt=rests[min(int(t/hold),len(rests)-1)]+.35*math.sin(t*9.1)*math.sin(t*2.3)
        a=w*w*(tgt-x)-2*zeta*w*v; v+=a*dt; x+=v*dt
        if i%8==0 or i==n: out.append(f'{i/n*100:.2f}%{{transform:rotate({base+scale*x:.2f}deg)}}')
    return f'@keyframes {name}{{{"".join(out)}}}.{name}{{transform-origin:{org};transform:rotate({base}deg);animation:{name} {secs}s linear infinite}}'
SWING=swing('nd',0,[3.1,-2.2,1.4,-3.0],14)+swing('dg',0,[1.6,-1.2,.5,-1.8],14,.3,1.4,3).replace('rotate(','translateX(').replace('deg)','px)')+'@media (prefers-reduced-motion:reduce){.nd,.dg{animation:none}}'
LUME='#F3E7C4'
def azimuth(sz,card=60,rot=-28,live=True):
    names=['N','3','6','E','12','15','S','21','24','W','30','33']
    tk=''.join(f'<path d="M159 {16} V{34 if d%30==0 else 29 if d%10==0 else 24}" stroke="{LUME}" stroke-width="{3 if d%30==0 else 1.8}" transform="rotate({d} 159 159)"/>' for d in range(0,360,5))
    lb=''.join(f'<text x="159" y="{58 if len(n)>1 or n.isdigit() else 61}" font-size="{20 if n.isdigit() else 28}" fill="{LUME if n.isdigit() else GF}" transform="rotate({i*30} 159 159)">{n}</text>' for i,n in enumerate(names))
    nd=f'<path d="M159 66 L170 92 L163 92 L163 224 L170 232 L170 252 L159 244 L148 252 L148 232 L155 224 L155 92 L148 92 Z" fill="{GF}" stroke="{INK}" stroke-width="2"/>'
    g=f'<g transform="rotate({rot} 159 159)"><g class="nd">{nd}</g></g>' if live else f'<g transform="rotate({rot} 159 159)">{nd}</g>'
    return f'<svg width="{sz}" height="{sz}" viewBox="0 0 318 318" role="img" aria-label="Radio compass. The finish is west on the compass, at 11 o’clock from the way you’re facing. Reading is good." style="display: block"><circle cx="159" cy="159" r="158" fill="{TL}"/><circle cx="159" cy="159" r="151" fill="{INK}"/><circle cx="159" cy="159" r="147" fill="{DI}"/><g transform="rotate({card} 159 159)" font-family="Barlow Condensed, sans-serif" font-weight="700" text-anchor="middle">{tk}{lb}</g>{g}<circle cx="159" cy="159" r="15" fill="{INK}"/><circle cx="159" cy="159" r="9" fill="{TL}"/><path d="M159 2 L167 18 H151 Z" fill="#FF8A6B"/></svg>'
import os
sys_path_here=os.path.dirname(os.path.abspath(__file__))
import sys; sys.path.insert(0,sys_path_here)
from tape import tape,MI
def gauge(val,unit='MILES',live=True,label='About 400 miles to the finish'):
    """A tape on a drum slides behind a fixed line. It has no visible end, so it never gives away the scale."""
    t=tape(val*(MI if unit=='MILES' else 1),326,104,LUME,DM,'Barlow Condensed, sans-serif',700,13,21)
    if live: t=f'<g class="dg">{t}</g>'
    return f'<svg width="350" height="130" viewBox="0 0 350 130" role="img" aria-label="{label}" style="display: block"><defs><linearGradient id="drum"><stop offset="0" stop-color="{INK}" stop-opacity=".85"/><stop offset=".25" stop-color="{INK}" stop-opacity="0"/><stop offset=".75" stop-color="{INK}" stop-opacity="0"/><stop offset="1" stop-color="{INK}" stop-opacity=".85"/></linearGradient></defs><rect width="350" height="130" rx="22" fill="{TL}"/><rect x="6.6" y="6.6" width="336.8" height="116.8" rx="16" fill="{INK}"/><svg x="10.4" y="10.4" width="329.2" height="109.2" viewBox="0 0 326 104" preserveAspectRatio="none"><rect width="326" height="104" rx="10" fill="{DI}"/>{t}<rect width="326" height="104" rx="10" fill="url(#drum)"/><g fill="{GF}"><path d="M161.5 0h3v104h-3Z"/><path d="M154 0h18l-9 12Z"/><path d="M154 104h18l-9 -12Z"/></g></svg></svg>'
import sys
sys.dont_write_bytecode=True; sys.path.insert(0,'/home/claude/caching/design/icon')
import build_icon as _I
_sh=_I.shapes()
def logo(s): return f'<svg width="{s}" height="{s}" viewBox="0 0 512 512" aria-hidden="true" style="display: block; flex: none"><circle cx="256" cy="256" r="256" fill="{GF}"/><path d="{_sh[0]}" fill="{INK}"/><path d="{_sh[1]}" fill="#F7F3FF"/><path d="{_sh[2]}" fill="{INK}"/><path d="{_sh[3]}" fill="#C62F1B"/></svg>'
def brand(s): return f'<div role="img" aria-label="spotQuest" style="display: flex; align-items: center; color: {T}; font: 700 {s}px/1 \'Barlow Condensed\', sans-serif">spot<span style="margin: 0 {s*.05:.0f}px; transform: translateY({s*.045:.0f}px)">{logo(round(s*.86))}</span>uest</div>'
mid=lambda x:f'<div style="display: flex; justify-content: center">{x}</div>'
F={}
def sw(a,b,on,c=''): return f'<button role="switch" aria-checked="{"true" if on else "false"}" style="width: 100%; border: 0; background: transparent; color: {T}; padding: 4px 0; min-height: 44px; display: flex; align-items: center; justify-content: space-between; gap: 12px; text-align: left; font: 500 17px/1.3 Barlow, sans-serif"><span>{a}{"<br>" if b else ""}<span style="color: {M}; font-size: 15px">{b}</span></span><span style="flex: none; width: 52px; height: 30px; border-radius: 15px; box-sizing: border-box; border: 2px solid {GF if on else L}; background: {GF if on else D}; display: flex; align-items: center; justify-content: {"flex-end" if on else "flex-start"}; padding: 3px"><span style="width: 20px; height: 20px; border-radius: 10px; background: {INK if on else M}"></span></span></button>'
def linkrow(h,inner): return f'<a href="{h}.dc.html" style="min-height: 44px; display: flex; align-items: center; justify-content: space-between; text-decoration: none; color: {T}">{inner}{ic(CHEV)}</a>'
SHLD='<path d="M10 2 L16 4.5 V9 C16 13 13.5 16 10 18 C6.5 16 4 13 4 9 V4.5 Z"/>'
# 1 join
F['TextInvite']=('Text Invite',row(num('Tess',26),mut('Text message'),x='padding: 8px 0')+
 col(f'<div style="align-self: flex-start; max-width: 290px; background: {S}; border-radius: 20px 20px 20px 6px; padding: 14px 16px; line-height: 1.4">New Spot just dropped. Ready for a Quest? Red-Eye Run starts Friday at 9 PM, about 1,000 mi away. Free to enter, $100 for 1st place.</div>',
 f'<a href="RaceDetails.dc.html" style="align-self: flex-start; width: 290px; box-sizing: border-box; background: {S}; border-radius: 20px; overflow: hidden; text-decoration: none; color: {T}; display: flex; flex-direction: column"><div style="background: {GF}; height: 150px; display: flex; align-items: center; justify-content: center">{needle(126,35)}</div><div style="padding: 14px 16px; display: flex; flex-direction: column; gap: 4px">{num("Red-Eye Run",24)}{when("Fri, Jan 8, 9:00 PM","Max 48 h")}<span style="color: {G}; font-weight: 600">Tap to open the quest</span></div></a>',
 mut('9:41 AM',15),x='margin-top: auto')+f'<div style="height: 52px; border-radius: 26px; background: {S}; color: {M}; display: flex; align-items: center; padding: 0 20px">Text message</div>')
F['RaceDetails']=('Race Details',top('Quest Invite','TextInvite')+col(num('Red-Eye Run',46,G),mut('Organized by Tess R., in your contacts'),g=2)+
 card(line(CAL,'Fri, Jan 8, 9:00 PM','Max 48 hours, ends Sunday at 9:00 PM'),line(LOCK,'Secret finish','Tess says it’s public. We haven’t checked.'),line(SHOE,'Last stretch 0.2 mi, flat grass, no steps','Parking. Soft for wheels. Bus: not sure.'),'<a href="MeetingPoint.dc.html" style="min-height: 44px; display: flex; align-items: center; justify-content: space-between; text-decoration: none; color: '+T+'">'+line(PINP,'Sawyer Point Park, 7:30 PM','Optional meeting point, see map')+ic(CHEV)+'</a>',btn('Add to Calendar',None,'line','min-height: 48px; font-size: 16px'),g=8)+
 grid(2,stat('Distance, about','1,000 mi',G),stat('1st, 2nd, 3rd','$100/50/25'),g=8)+
 card(line(CHECK,'Free to enter, any transport','Teams of up to 4, all must finish'),grid(2,btn('Race Rules','RaceRules','line','min-height: 48px; font-size: 16px; padding: 0 8px'),btn('Text Tess',None,'line','min-height: 48px; font-size: 16px; padding: 0 8px')),g=10)+
 
 bottom(btn('Humbly Accept','Agreement'),btn('Vehemently Reject',None,'line')))
def tm(n,c,o,full=False): return card(row(col(num(n,24),mut(c),g=0),mut('Full') if full else small('Join','Countdown','line')),mut(o,15) if o else '',g=6)
F['TeamChoice']=('Team',top('Team','Countdown')+when('Fri, Jan 8, 9:00 PM','Max 48 h')+mut('Up to 4 racers per team. If one reveals the finish, the whole team is out.')+
 card(num('New Team',26,G),field('Team name','Midnight Oil','tn'),btn('Create Team','Countdown'),g=12)+card(row(col(p('Passengers'),mut('Kids, iPhone friends, anyone along for the trip',15),g=0,x='flex: 1'),small('Add','Riders','line')))+
 h2('Open Teams')+tm('Gas Station Sushi','Captain Marcus','2 open spots')+tm('No Sleep Club','Captain Priya','',True)+
 bottom(btn('Race Solo','Countdown','dark')))
F['Agreement']=('Racer Agreement',top('Racer Agreement','RaceDetails')+
 card(p('I am 18 or older and race at my own risk.'),p('I will obey traffic and trespassing laws.'),p('I won’t drive tired, impaired or on my phone.'),p('The needle points straight, not along a safe route. I choose my own way.'),p('No prize is worth an injury. I can always quit.'),p('When I finish, my result and GPS trail go to the organizer, unless I keep my trail private.'),p('The organizer, not spotQuest, runs this race and pays its prizes.'),g=10)+
 card(h2('Tess’s Rules'),p('Bring a warm coat. Stay out of the field after dark.'),p('Waiver: https://example.com/gym-waiver'),sw('I’ve Read These','',0),g=2,x='padding: 10px 16px')+field('Type your full name to accept','Dana Whitlock','nm')+
 mut('Next time it’s one tap. Full terms are in Settings.',15)+bottom(btn('Agree and Enter','WhoSees')))
F['Countdown']=('Countdown',top('Red-Eye Run','Home')+col(num('2 days 4:12:09',52,G),mut('until direction and distance unlock'),when('Fri, Jan 8, 9:00 PM','Max 48 h'),g=6,x='align-items: center; padding: 4px 0')+
 num('Entry Confirmed',28)+
 card(linkrow('TeamChoice',line('<circle cx="10" cy="7" r="4"/><path d="M3 18 c1-5 13-5 14 0"/>','Midnight Oil, 3 of 4 in','Team and passengers')),linkrow('SafetyContact',line(WARN,'No safety contact yet','They must agree before Friday at 9:00 PM',C)),linkrow('MeetingPoint',line(PINP,'Meeting point, 7:30 PM','Sawyer Point Park')),linkrow('WhoSees',line(LOCK,'Race privacy')),btn('Add to Calendar',None,'line','min-height: 48px; font-size: 16px'),g=8)+
 card(row(line(WARN,'About 25 h on this charge','Battery saver may stop your trail',C),small('Fix',None,'line')),g=8)+
 bottom(btn('Try a Quick One Now','QuickRace'),row(mut('We’ll remind you the day before.',15),small('Leave Race',None,'line'))))
# 2 race
F['DriverCheck']=('Driver Check',f'<div style="display: flex; justify-content: center; opacity: .35; padding-top: 30px">{needle(270,-28)}</div>'+
 col(num('Driver Check',36),p('You are moving at 64 mph. Pick once per trip, and switch any time.'),btn('I’m Driving','DrivingMode'),btn('I’m a Passenger','Main','line'),btn('Safety','SafetyMenu','dark','border: 2px solid '+C),mut('Planes and trains count as passenger. Walking never brings this up.'),g=16,x=f'margin: auto -20px -20px; padding: 28px 20px; background: {S}; border-radius: 28px 28px 0 0'))
F['DrivingMode']=('Driving Mode',row(num('Driving Mode',26,M),mut('Voice on'),x='padding-right: 58px; min-height: 44px')+col(azimuth(318),gauge(400),num('Ahead and left, west',34),g=12,x='align-items: center')+
 grid(2,stat('Elapsed','9:42'),stat('Last break','2 h 10 m ago',C))+bottom(grid(2,btn('Passenger','Main','dark','min-height: 72px; border-radius: 36px; font-size: 22px'),btn('Safety','SafetyMenu','dark','min-height: 72px; border-radius: 36px; font-size: 22px; border: 2px solid '+C))))
L0,T0,S0='#54457F','#F7F3FF','#251C40'
ART=f'<svg width="318" height="150" viewBox="0 0 318 150" role="img" aria-label="Reward picture of cars standing nose-down in a field at dawn" style="border-radius: 12px; display: block"><rect width="318" height="150" fill="#FF8A6B"/><circle cx="240" cy="92" r="34" fill="{GF}"/><rect y="108" width="318" height="42" fill="{INK}"/>'+''.join(f'<g transform="translate({26+i*29} 112) rotate(-28)"><rect x="-8" y="-58" width="17" height="62" rx="4" fill="{f}"/><rect x="-8" y="-40" width="17" height="12" fill="{INK}"/></g>' for i,f in enumerate([L0,T0,S0,L0,T0,S0,L0,T0,S0,L0]))+'</svg>'
F['Arrival']=('Arrival',col(coin(56,CK),num('Finished',48,G),num('17:06:31',36),mut('Saturday, 2:06 PM race time'),g=4,x='align-items: center')+
 card(h2('Reward Unlocked'),ART,p('You found them. Bring paint next time.'),x='background: '+S)+
 card(row(mut('Team finish'),p('3 of 4 arrived')),x='padding: 10px 16px')+card(row(col(h2('Shared with Alex'),mut('Alex sees where you are until you tap this and unlock your phone.',15),g=2,x='flex: 1'),small('I’m Safe',None,'line')),g=0,x='padding: 12px 16px; border: 2px solid '+C)+bottom(btn('Take Arrival Photo'),btn('View Standings','Standings','dark'),mut('Your result sends once you’re a mile away, so other racers can’t tell you’re still here.',15)))
def st(n,a,b,t,c=T): return row(num(n,30,c,'width: 30px'),col(p(a),mut(b,15),g=0,x='flex: 1'),num(t,24),x=f'padding: 10px 0; border-bottom: 1px solid {L}')
F['Standings']=('Standings',top('Standings','Arrival')+card(h2('Not Final Yet'),mut('A team’s time is its last racer’s. The race ends Sunday at 9:00 PM. Results are final Monday at 9:00 PM.'),g=2)+
 col(st('1','Midnight Oil','Team of 4, $100','17:31',G),st('2','Marcus and Lee','Team of 2, $50','18:02'),st('3','Priya S.','Solo, $25','18:47'),st('4','Gas Station Sushi','2 of 4 arrived','Racing'),st('–','No Sleep Club','Team left the race','Out, hour 12',C),g=0)+
 bottom(mut('Prizes are paid after Tess approves the results.',15),btn('Back to Quests','Home'),grid(2,btn('Question a Result',None,'dark','padding: 0 8px; font-size: 16px'),btn('Follow Tess','Organizer','dark','padding: 0 8px; font-size: 16px'))))
# 3 organize
def hc(n,o,d,m,h): return card(row(col(num(n,24),mut(o),g=0),small('View',h,'line')),when(d,m),g=6)
F['Home']=('Quests',row(brand(38),small('Create','QuestType'),x='padding-right: 56px')+
 f'<a href="Main.dc.html" style="text-decoration: none; color: {INK}; background: {GF}; border-radius: 22px; padding: 14px 18px; display: flex; align-items: center; justify-content: space-between"><div>{num("Red-Eye Run",32,INK)}<div style="font-size: 17px; font-weight: 600">Live now, 38 hours left</div>{num("About 400 mi to go",24,INK)}</div>{needle(92,-28)}</a>'+
 grid(2,btn('Race Now','QuickRace','line','padding: 0 8px'),btn('Near Me Today','DiscoverExplore','line','padding: 0 8px'))+
 h2('Paused')+card(row(col(num('River Giant',24),mut('Explore, about 2 mi to go',15),g=0),small('Resume','ExploreLive','line')),x='padding: 12px 16px')+
 h2('Invites')+hc('Sunrise Sprint','From Marcus','Sat, Jan 9, 5:00 AM','Max 6 h','RaceDetails')+
 h2('Organized by You')+hc('Winter Classic','14 racers entered','Sat, Jan 16, 9:00 PM','Max 48 h','Entries')+nav('Quests'))

def ctl(t,p): return f'<button aria-label="{t}" style="width: 48px; height: 48px; border: 2px solid {L}; border-radius: 24px; background: {D}; color: {T}; display: flex; align-items: center; justify-content: center">{ic(p,22)}</button>'
def bigmap(h,lab=''):
    m=mp(h,f'<g stroke="{L}" fill="none" stroke-width="2"><path d="M0 {h-60} L350 {h-110}"/><path d="M150 0 C170 120 120 240 170 {h}"/></g><path d="M0 {h-20} C60 {h-70} 120 {h-10} 200 {h} L0 {h} Z" fill="{L}" opacity=".35"/><g transform="translate(175 {h//2})"><ellipse cx="0" cy="2" rx="12" ry="5" fill="{INK}" opacity=".35"/><path d="M0 0 C-30 -34 -26 -72 0 -72 C26 -72 30 -34 0 0 Z" fill="{GF}" stroke="{INK}" stroke-width="3"/><circle cx="0" cy="-46" r="9" fill="{INK}"/></g>'+(f'<text x="175" y="{h//2+30}" text-anchor="middle" font-family="Barlow, sans-serif" font-weight="600" font-size="16" fill="{T}" stroke="{S}" stroke-width="5" paint-order="stroke">{lab}</text>' if lab else ''),f'Map with a pin at {lab}. The address is below.' if lab else 'Map')
    return f'<div style="position: relative">{m}<div style="position: absolute; right: 12px; bottom: 12px; display: flex; flex-direction: column; gap: 8px">{ctl("Zoom in",chr(60)+"path d=\"M10 4 V16 M4 10 H16\"/"+chr(62))}{ctl("Zoom out",chr(60)+"path d=\"M4 10 H16\"/"+chr(62))}{ctl("My location",chr(60)+"circle cx=\"10\" cy=\"10\" r=\"5\"/"+chr(62)+chr(60)+"path d=\"M10 2 V5 M10 15 V18 M2 10 H5 M15 10 H18\"/"+chr(62))}</div></div>'
def spot(n,d,st,c,on=False,off=False):
    dot=f'<span style="width: 22px; height: 22px; box-sizing: border-box; border-radius: 11px; border: {"7px solid "+G if on else "2px solid "+L}; flex: none"></span>'
    return f'<button aria-pressed="{"true" if on else "false"}" {"disabled" if off else ""} style="min-height: 64px; width: 100%; box-sizing: border-box; border: 2px solid {G if on else L}; border-radius: 16px; background: {S}; color: {T}; font: 500 17px Barlow, sans-serif; text-align: left; padding: 9px 14px; display: flex; align-items: center; gap: 12px">{dot}<span style="flex: 1; line-height: 1.3">{n}<br><span style="color: {M}; font-size: 15px">{d}</span></span><span style="font-size: 15px; font-weight: 600; color: {c}">{st}</span></button>'
F['CreateFinish']=('Create Quest',top('Create Quest','Home')+mut('Step 1 of 4: Race finish')+field('Quest name','Winter Classic','rn')+
 row(h2('Saved Spots'),small('Record a Spot','RecordSpot','line'))+
 col(spot('Fire tower lot','Expires June 19','Ready',G,1),spot('Quarry overlook','Recorded today','Ready',G),spot('Old mill','Recorded May 30','Expired',C,off=1),g=8)+
 re.sub(r'<div style="position: absolute; right.*$','</div>',bigmap(156))+line(LOCK,'Only you can see these','Racers get bearing and distance, never a map')+
 bottom(row(col(p('Meeting point'),mut('Optional, shown to racers on a map',15),g=0),small('Add','SetMeeting','line')),btn('Use This Spot','CreateRules')))
def heremap(h): return mp(h,f'<circle cx="175" cy="{h//2}" r="44" fill="{G}" opacity=".18"/><circle cx="175" cy="{h//2}" r="44" fill="none" stroke="{G}" stroke-width="2"/><circle cx="175" cy="{h//2}" r="12" fill="{GF}" stroke="{INK}" stroke-width="4"/>')
F['RecordSpot']=('Record a Spot',top('Record a Spot','CreateFinish')+
 card(row(num('Location Locked',28,G),ic(CHECK,28,G)),mut('Held still for 30 seconds. Accurate to 13 ft.'),g=2)+
 field('Private name','Quarry overlook','sn')+
 h2('Place')+row(pill('Public'),pill('Remote',1),g=6,x='justify-content: flex-start')+mut('Remote spots are for friends’ races and trusted organizers.',15)+
 h2('Way In')+row(pill('Drive'),pill('Walk'),pill('Both',1),pill('Other'),g=6,x='justify-content: flex-start')+
 field('Last stretch, shown to racers','0.4 mi walk on a gravel path','ls')+
 h2('Safe Hours')+row(pill('Any hour',1),pill('Daylight only'),pill('Set hours'),g=6,x='justify-content: flex-start')+
 line(LOCK,'Post your race once you’re somewhere safe')+
 bottom(btn('Next: Spot Details','SpotDetails')))
F['MeetingPoint']=('Meeting Point',top('Meeting Point','RaceDetails')+bigmap(250,'Sawyer Point Park')+
 col(num('Sawyer Point Park',34,G),p('705 E Pete Rose Way, Cincinnati, OH 45202'),row(when('Fri, Jan 8, 7:30 PM','Race at 9:00 PM')),g=4)+
 card(h2('Directions from Tess'),p('Lot at the east end. Look for the orange flag by the main steps.'),g=4)+
 card(row(mut('From you'),p('14 mi, NE')),row(mut('From here to the finish'),p('About 1,000 mi')),g=6)+
 bottom(btn('Open in Maps'),grid(2,btn('Add to Calendar',None,'dark','padding: 0 8px'),btn('Copy Address',None,'dark','padding: 0 8px'))))
F['SetMeeting']=('Set Meeting Point',top('Set Meeting Point','CreateFinish')+field('Place','','mp','Search an address or move the map')+bigmap(210,'Riverside Lot B')+
 grid(2,field('Name','Riverside Lot B','mn'),field('Meet at','Jan 16, 7:30 PM','mt'))+field('Directions','Enter from 2nd St, far left corner','md')+
 row(col(p('Photo of the spot'),mut('Helps people find you',15),g=0),small('Add',None,'line'))+
 line(CHECK,'Racers see this map, pin and address')+
 bottom(btn('Save Meeting Point','CreateFinish')))
F['CreateRules']=('Rules and Prizes',top('Rules and Prizes','CreateFinish')+mut('Step 2 of 4: Times and prizes')+grid(2,field('Starts','Jan 16, 9:00 PM','s1'),field('Max duration','48 hours','s2'))+
 h2('Team Size Limit')+row(pill('Solo'),pill('2'),pill('4',1),pill('6'),pill('Other'),g=6)+h2('Members Who Must Finish')+row(pill('Everyone',1),pill('At least 2'),pill('Just one'),g=6,x='justify-content: flex-start')+
 h2('Prizes, in Dollars or Words')+grid(3,field('1st','$100','p1'),field('2nd','$50','p2'),field('3rd','Day pass','p3'),g=8)+field('Or a prize link for 1st place','https://example.com/trophy','pl')+card(row(mut('You pay the winners'),num('$150',28,G)),mut('Only the winner sees the link, with its full web address. Entry fees aren’t allowed.',15),g=2)+
 bottom(btn('Next: Your Rules','YourRules')))
F['CreateReward']=('Reward and Invites',top('Reward and Invites','YourRules')+mut('Step 4 of 4: Reward and invites')+
 card(h2('Reward at the Finish'),mut('Stays locked on each phone until arrival.'),grid(2,btn('Add Photo',None,'line'),btn('Add Video',None,'line')),field('Describe the photo, for racers who can’t see it','Ten cars in a field at dawn','al'),field('Message','You made it. Look up.','ms'),g=10)+
 card(h2('Winter Classic'),when('Sat, Jan 16, 9:00 PM','Max 48 h'),'',g=6)+
 card(line(CHECK,'I’ve been to the finish. It’s legal and safe.'),line(CHECK,'I will pay the prizes I listed'),g=10)+
 bottom(btn('Invite by Text','TextInvite'),grid(2,btn('Link or QR Code',None,'dark','padding: 0 8px; font-size: 16px'),btn('Post Publicly','Discover','dark','padding: 0 8px; font-size: 16px')),mut('Android only. iPhone friends can come as passengers.',15)))
def en(a,b,s,c=M): return row(col(p(a),mut(b,15),g=0),f'<span style="color: {c}">{s}</span>',x=f'padding: 10px 0; border-bottom: 1px solid {L}')
F['Entries']=('Entries',top('Winter Classic','Home')+when('Sat, Jan 16, 9:00 PM','Max 48 h')+grid(3,stat('Racers','14'),stat('Teams','3'),stat('Solo','4'),g=8)+
 col(en('Midnight Oil','4 of 4. Passengers: Lee, Maya','Ready'),en('No Sleep Club','4 of 4, captain Priya','Ready'),en('Gas Station Sushi','2 of 4, captain Marcus','2 open',C),en('Tom B.','Solo','Ready'),g=0)+row(col(p('3 haven’t answered'),mut('People you texted',15),g=0),small('Remind',None,'line'))+
 card(h2('Start Signal'),line(LOCK,'Unlocks the dials Saturday at 9:00 PM'),row(mut('Backup organizer'),small('Lee, change',None,'line')),g=8)+
 bottom(btn('Race Day','RaceDay'),btn('Invite More','TextInvite','dark')))
F['ReviewResult']=('Review Result',top('Review Result','RaceDay')+row(col(num('Dana W.',30),mut('Midnight Oil'),g=0),num('17:06:31',34,G))+
 mp(210,f'<path d="M320 60 C260 50 230 120 170 112 C120 106 90 150 34 138" fill="none" stroke="{G}" stroke-width="5" stroke-linecap="round"/><circle cx="320" cy="60" r="8" fill="{T}"/><circle cx="34" cy="138" r="10" fill="{G}"/><circle cx="190" cy="115" r="8" fill="{C}"/>','Map of Dana’s trail, from the start to the finish, with one phone change')+
 card(line(CHECK,'Reached the finish by GPS time'),line(CHECK,'No fake-location app found'),line(CHECK,'Speeds are possible'),line(WARN,'Changed phones near Clarksville, AR','8 miles apart, allowed automatically',C),g=12)+
 mut('This one has a warning, so it needs you. 3 others have none. Denying asks for a reason and tells the racer.',15)+bottom(btn('Approve Result','Payouts'),grid(2,btn('Ask by Text',None,'line','padding: 0 8px'),btn('Deny',None,'line','padding: 0 8px')),btn('Approve the 3 Without Warnings','Payouts','dark')))
def pay(n,a,s,ps): return card(row(num(n,24),num(a,28,G)),mut(s,15),*ps,g=4,x='padding: 14px 16px')
def pr(n,done,app='Venmo'): return row(p(n),(f'<span style="color: {M}; min-height: 44px; display: flex; align-items: center">Paid</span>' if done else small('Pay with '+app)))
F['Payouts']=('Payouts',top('Payouts','ReviewResult')+row(mut('Paid so far'),num('$50 of $150',28))+mut('Questions closed Jan 19 at 9:00 PM. None came in.',15)+
 pay('1st: Midnight Oil','$100','$25 to each member',[pr('Dana W. and Chris O.',1),pr('Sam K.',0),pr('Jo M.',0,'Cash App')])+pay('2nd: Marcus and Lee','$50','$25 to each member',[pr('Marcus D.',0),pr('Lee F.',0,'Cash App')])+pay('3rd: Priya S.','Day pass','Solo',[row(p('Priya S.'),small('Mark as Given',None,'line'))])+bottom(btn('Mark Cash Payments',None,'line')))
# 4 public
def when2(d): return f'<div style="display: flex; align-items: center; gap: 6px">{ic(RUL,18)}{d}</div>'
def pub(n,o,t,d,m,near,dist,h='RaceDetails'): return card(row(col(num(n,26),mut(o+', '+t,15),g=0),small('View',h,'line')),when(d,m),f'<div style="display: flex; align-items: center; gap: 6px; color: {M if near[0]=="N" else T}">{ic(NAVI,18)}{near}</div>'+(when2(dist) if dist else ''),g=6)
TABS={'All':'Discover','Explore':'DiscoverExplore','Tours':'DiscoverTours'}
def tabs(on): return tog(['All','Races','Explore','Tours'],on).replace('role="group" aria-label="Quest type"','role="tablist" aria-label="Quest type"').replace('<button aria-pressed','<a role="tab" aria-selected').replace('</button>','</a>').replace('style="min-height: 44px; border: 0','style="display: flex; align-items: center; justify-content: center; text-decoration: none; min-height: 44px; border: 0').replace('>All</a>',' href="Discover.dc.html">All</a>').replace('>Races</a>',' href="Discover.dc.html">Races</a>').replace('>Explore</a>',' href="DiscoverExplore.dc.html">Explore</a>').replace('>Tours</a>',' href="DiscoverTours.dc.html">Tours</a>')
def tog(opts,on): return f'<div role="group" aria-label="Quest type" style="display: grid; grid-template-columns: repeat({len(opts)}, minmax(0, 1fr)); background: {S}; border-radius: 24px; padding: 4px">'+''.join(f'<button aria-pressed="{"true" if o==on else "false"}" style="min-height: 44px; border: 0; border-radius: 20px; background: {GF if o==on else "transparent"}; color: {INK if o==on else T}; font: 600 16px Barlow, sans-serif">{o}</button>' for o in opts)+'</div>'
def exq(n,sub,near,h='BuiltInInvite',remote='',way=''): return card(row(col(num(n,26),mut(sub,15),g=0),small('View',h,'line')),f'<div style="display: flex; align-items: center; gap: 6px">{ic(NAVI,18)}{near}</div>'+(f'<div style="display: flex; align-items: flex-start; gap: 6px">{ic(SHOE,18)}<span>{way}</span></div>' if way else ''),(f'<div style="display: flex; align-items: center; gap: 6px; color: {C}; font-weight: 600">{ic(WARN,18)}{remote}</div>' if remote else ''),g=6)
F['Discover']=('Discover',num('Discover',38,T,'min-height: 44px')+field('Search quests and organizers','','q','Quest or organizer')+tabs('All')+
 pub('Gulf Dash','Tess R.','solo, 38 racers','Sat, Jan 23, 6:00 AM','Max 24 h','Meeting point 14 mi, NE','About 400 mi from there to the finish')+exq('River Giant','Explore, by spotQuest','About 4 mi, straight line',h='BuiltInFamily',way='0.2 mi walk, paved. Free. Kids OK')+pub('Coast to Coast','Night Owls','teams of 4, 212 racers','Sat, Feb 6, 9:00 PM','Max 72 h','Meeting point 102 mi, N','','Organizer')+nav('Discover'))
F['DiscoverExplore']=('Discover, Explore',num('Discover',38,T,'min-height: 44px')+tabs('Explore')+col(row(pill('Firm, No Steps')+pill('Under 1 mi'),pill('No Car'),g=4,x='justify-content: flex-start'),row(pill('Kids'),pill('History'),pill('Odd Places'),pill('Views'),g=6,x='justify-content: flex-start'),g=6)+
 exq('River Giant','Landmark, by spotQuest','About 4 mi, straight line',h='BuiltInFamily',way='0.2 mi walk, paved. Free.<br>Parking, toilets, bus, kids OK')+exq('The Quiet Overlook','View, by spotQuest','About 11 mi, straight line',way='300 ft walk, even ground. Free.<br>Parking, RV, kids OK. No toilets or bus')+exq('Stone Arithmetic','Landmark, by spotQuest','About 28 mi, straight line',way='6.4 mi walk, steep. Free. Parking, toilets',remote='Remote. No signal or bus. Not for small kids.')+nav('Discover'))
F['Organizer']=('Organizer',top('Organizer','Discover')+row(col(num('Night Owls',44,G),mut('Approved by spotQuest, 11 races'),g=0),small('Follow'))+
 grid(2,stat('Racers per race','164'),stat('Finish rate','71%'))+mut('Approved means we’ve talked with them and seen their races. It isn’t an identity check.',15)+h2('Season Standings')+
 col(*[row(num(str(i+1),24,G,'width: 28px'),f'<div style="flex: 1; font-size: 17px">{n}</div>',num(s,24),x=f'padding: 9px 0; border-bottom: 1px solid {L}') for i,(n,s) in enumerate([('Rosa V.','11'),('Dana W.','9'),('Eli T.','8'),('Mei C.','6')])],g=0)+
 h2('Upcoming')+hc('Coast to Coast','Teams of 4, 212 racers','Sat, Feb 6, 9:00 PM','Max 72 h','RaceDetails')+bottom(grid(2,btn('Block',None,'dark'),btn('Report',None,'dark'))))
def se(a,b,h=None): return (f'<a href="{h}.dc.html" ' if h else '<button ')+f'style="text-decoration: none; box-sizing: border-box; border: 0; background: {S}; color: {T}; border-radius: 18px; padding: 14px 16px; min-height: 60px; display: flex; align-items: center; justify-content: space-between; text-align: left; font: 500 17px Barlow, sans-serif"><span>{a}<br><span style="color: {M}; font-size: 15px">{b}</span></span>{ic(chr(60)+"path d=\"M8 4 L14 10 L8 16\"/"+chr(62))}'+('</a>' if h else '</button>')
F['Profile']=('Profile',col(num('Dana Whitlock',44),'',g=0)+grid(3,stat('Points','9'),stat('Wins','2',G),stat('Miles','6,140'),g=8)+
 h2('Quest History')+col(en('Red-Eye Run','1st, Midnight Oil','17:31'),g=0)+
 col(se('Phone, Backup and Payment','This phone, saved December 30, Venmo'),se('Settings','Language, units, speech, privacy','Settings'),g=8)+h2('Dials')+row(pill('Standard',1),pill('Retro'),pill('Modern'),g=6,x='justify-content: flex-start')+h2('Color')+f'<div style="display: flex; gap: 10px">'+''.join(f'<button aria-label="{n}" aria-pressed="{"true" if n=="Purple" else "false"}" style="width: 44px; height: 44px; border-radius: 22px; border: {3 if n=="Purple" else 1}px solid {G if n=="Purple" else L}; background: {k}"></button>' for n,k in(('Purple','#4A3B78'),('Navy','#1F4E82'),('Forest','#1F5A3C'),('Oxblood','#7A2A34'),('Graphite','#47464C')))+'</div>'+h2('Theme')+row(pill('Match phone',1),pill('Light'),pill('Dark'),g=6,x='justify-content: flex-start')+nav('Profile'))
# 5 phone
F['ContinueRace']=('Continue Race',top('Continue Race')+col(num('Race in Progress',40,G),mut('Your identity was restored from backup.'),g=2)+
 card(num('Red-Eye Run',28),row(mut('Last check-in'),p('6:31 AM')),row(mut('Clock'),p('Still running')))+
 card(h2('Moving to This Phone'),line(LOCK,'Your old phone is locked out of this race'),line('<path d="M10 18 C4 11 4 3 10 3 C16 3 16 11 10 18 Z"/>','You must be near your last check-in','Within 25 miles, less on short races'),line(WARN,'One move per race','A second one needs the organizer',C),g=14)+
 bottom(btn('Move Race to This Phone','LocationCheck'),mut('Your earlier trail is kept up to the last check-in.',15)))
def ring(d,ok,m=1):
    inner=(f'<circle cx="175" cy="135" r="90" fill="{G}" opacity=".16"/><circle cx="175" cy="135" r="90" fill="none" stroke="{G}" stroke-width="3" stroke-dasharray="6 6"/><circle cx="175" cy="135" r="9" fill="{T}"/><circle cx="{d}" cy="112" r="12" fill="{G if ok else C}"/>')
    return mp(260,inner,'Map of the two phones') if m else f'<svg width="350" height="260" viewBox="0 0 350 260" role="img" aria-label="{"New phone inside the allowed distance" if ok else "New phone far outside the allowed distance"}" style="border-radius: 18px; background: {S}; display: block">{inner}</svg>'
F['LocationCheck']=('Location Check',top('Location Check','ContinueRace')+ring(202,1,0)+row(mut('Distance from last check-in'),num('8 mi',34,G))+row(col(mut('Automatic limit'),mut('5% of your starting distance, up to 25 mi',15),g=0),num('25 mi',34))+
 card(line(CHECK,'You’re back in the race','Tess will see the phone change with your result'),line(CHECK,'Old phone locked out'),g=12)+bottom(btn('Resume Race','Main')))
F['PhoneReview']=('Phone Change Review',top('Phone Change','Entries')+col(num('Sam K. Needs Review',36,C),mut('You see how far apart the phones were, never where.'),g=0)+ring(326,0,0)+
 card(row(mut('Distance'),p('391 mi')),row(mut('Automatic limit'),p('25 mi')),row(mut('Time since check-in'),p('1 h 50 m')),row(mut('Speed needed'),p('213 mph')))+p('Sam says: “Phone died on the plane. Just landed.”')+
 mut('Sam’s clock keeps running until you decide.')+bottom(btn('Allow Phone'),btn('Deny Phone',None,'line')))
RED='background: #C62F1B; color: #FFFFFF'
def dan(t): return btn(t,None,'gold',RED)
PHONE='<path d="M6 3 L8.5 7.5 L6.5 9.5 C7.5 12 9 13 11 13.8 L13 11.8 L17 14.2 C17 16 16 17.3 14 17.3 C8 17 3 11 3 6 C3 4 4.2 3 6 3 Z"/>'
F['SafetyContact']=('Safety Contact',top('Safety Contact','Countdown')+num('Alex P.',44,G)+p('Someone you trust who isn’t racing. They don’t need spotQuest or an Android phone.')+
 card(line(CHECK,'Sees where you are','Until you tap I’m Safe, even after the finish'),line(CHECK,'Can check on you','You, your team and Alex see a countdown'),line(LOCK,'Can open the finish','It stays sealed until then, and opening it ends your team’s race'),line(CHECK,'Knows who set the finish','Organizer’s name and race record'),g=9)+
 h2('Countdown Length')+row(pill('15 min'),pill('30 min',1),pill('1 hour'),pill('Other'),g=6,x='justify-content: flex-start')+mut('Alex must agree before the start. If Alex says no, you pick someone else.',15)+
 bottom(btn('Send to Alex','Countdown'),btn('Race Without One','Countdown','line'),mut('With an organizer you don’t know, this is part of entering and can’t be skipped.',15)))
F['ContactAgree']=('Contact Agreement',row(brand(28),f'<button style="min-height: 44px; border: 2px solid {L}; border-radius: 22px; background: {D}; color: {T}; padding: 0 16px; font: 600 15px Barlow, sans-serif">Español</button>')+col(num('Contact Request',40),mut('From Dana, for Red-Eye Run'),g=0)+
 card(when('Fri, Jan 8, 9:00 PM','Max 48 h'),mut('Set up by Tess R. The finish is secret, even to Dana.'),g=6)+
 card(h2('Your Part'),line(CHECK,'Watch Dana’s location when you can'),line(CHECK,'Start the countdown if you’re worried'),line(CHECK,'Stop it only after you’ve talked'),line(WARN,'If it runs out, act','You see Dana and the finish. Call for help if you can’t reach Dana.',C),g=12)+
 h2('Countdown Length')+mut('Dana suggests 30 minutes.')+row(pill('15 min'),pill('30 min',1),pill('1 hour'),pill('Other'),g=6,x='justify-content: flex-start')+
 bottom(btn('Agree to 30 Minutes','Countdown'),btn('I Can’t Do This',None,'line'),mut('Pick another length and Dana has to agree to it.',15)))
F['StrangerInvite']=('Stranger Warning',top('Quest Invite','Home')+num('Unknown Organizer',44,C)+
 card(line(WARN,'Number isn’t in your contacts','“Jay M.” is only what they typed',C),line(WARN,'No finished races','First race from this phone',C),line(WARN,'You’re the only one entered','',C),g=14)+
 p('A stranger is choosing a place for you to go, and won’t tell you where. If anything feels off, don’t go.')+
 card(line(LOCK,'Remote spots are blocked','In races, Explore and Tours alike'),line(CHECK,'Safety contact required'),line(WARN,'We don’t check anyone’s age or identity','This warning stays on every screen until the start',C),g=12)+
 bottom(btn('Decline','Home'),grid(2,btn('Block and Report',None,'dark','padding: 0 8px; font-size: 16px'),btn('See Race','StrangerRace','line','padding: 0 8px; font-size: 16px'))))
F['SafetyMenu']=('Safety',top('Safety','Main')+dan('Call 911')+
 card(h2('Safety Contact: Alex'),mut('Following your race. Last saw you 2 min ago.'),grid(2,btn('Call',None,'line'),btn('Text',None,'line')),g=10)+
 card(h2('Your Location'),p('US-59, near Poteau, OK'),mut('35.0503, -94.7012. Works without signal.',15),btn('Share My Location',None,'line'),g=8)+
 card(h2('Reveal Finish'),mut('Quit and see where it was. It ends the race for your team.'),btn('Quit and Reveal Finish','RevealFinish','line'),g=8)+
 btn('Find a Safe Place',None,'dark')+mut('Also on your lock screen during a race.',15))
F['RevealFinish']=('Reveal Finish',top('Reveal Finish','SafetyMenu')+col(coin(96,LK),num('Race Exit',44),g=10,x='align-items: center; text-align: center; padding: 12px 0')+
 card(line(CHECK,'You see the exact finish on a map','With directions, now and later'),line(CHECK,'Your team’s race ends too','No other penalty for anyone'),line(CHECK,'Your team and the standings show “team out”','Not who, where or why'),line(CHECK,'Tess sees that it was you, and when','Not where you are, or why'),line(CHECK,'Alex sees you until you say you’re safe'),g=14)+
 p('No race is worth a bad feeling. You never have to explain.')+
 bottom(btn('Reveal Finish and End Race','FinishRevealed'),btn('Keep Racing','Main','line')))
F['FinishRevealed']=('Finish Revealed',top('Finish Revealed','Home')+bigmap(180,'Finish')+col(num('412 mi from you',34,G),p('35.1872, -101.9871'),g=2)+
 card(line(CHECK,'Set by Tess R. on Dec 19','Proof is saved on this phone'),line(CHECK,'Alex still sees where you are','Until you tap I’m Safe'),line(LOCK,'Only you and Alex can see this map'),g=12)+
 bottom(btn('Call Alex'),dan('Call 911'),grid(2,btn('Find a Safe Place',None,'dark','padding: 0 8px; font-size: 16px'),btn('I’m Safe',None,'dark','padding: 0 8px; font-size: 16px'),btn('Open in Maps',None,'line','padding: 0 8px; font-size: 16px'),btn('Report Organizer',None,'line','padding: 0 8px; font-size: 16px'))))
F['ContactView']=('Contact’s View',row(brand(28),f'<button style="min-height: 44px; border: 2px solid {L}; border-radius: 22px; background: {D}; color: {T}; padding: 0 16px; font: 600 15px Barlow, sans-serif">Español</button>')+col(num('Dana’s Race',40),mut('Red-Eye Run, set up by Tess R.'),g=0)+
 mp(220,f'<path d="M20 60 C70 50 110 120 175 110" fill="none" stroke="{G}" stroke-width="5" stroke-linecap="round"/><circle cx="175" cy="110" r="26" fill="{G}" opacity=".2"/><circle cx="175" cy="110" r="10" fill="{GF}" stroke="{INK}" stroke-width="4"/>','Map. Dana is near Poteau, Oklahoma, heading west.')+
 card(row(mut('Last seen'),p('2 min ago')),row(mut('Time left in race'),p('38 hours')),row(mut('Phone battery'),p('71%')),g=6)+
 card(h2('Check on Dana'),mut('Starts the 30-minute countdown you both agreed on. Dana’s team is out unless you confirm you’ve talked.'),btn('Start Countdown','ContactCountdown'),g=10)+
 bottom(btn('Open Finish Now',None,'line'),mut('Skips the countdown and ends the race for Dana’s team.',15),dan('Call 911'),mut('Outside the US, this button becomes the police near Dana.',15)))
F['ContactCountdown']=('Contact Countdown',col(num('Contact Alex Now',44,C),num('29:32',120,T,'line-height: 112px'),p('Your team’s race ends when this reaches zero.'),g=6,x='align-items: center; text-align: center; padding: 44px 0 6px')+
 btn('Call Alex',None,'gold','min-height: 72px; border-radius: 36px; font-size: 22px')+btn('Text Alex',None,'dark')+
 card(line(CHECK,'Your team sees this too','So they can help reach you'),line(LOCK,'Only Alex can stop this','You can’t clear it yourself, in case someone else has your phone'),line(WARN,'At zero','Your team’s race ends. Alex sees you and the finish.',C),g=14)+
 mut('Sounds and vibrates until it stops, but goes quiet during calls and when your screen reader talks.')+
 bottom(dan('Call 911')))
F['ContactEnded']=('Countdown Ended',row(brand(28),f'<button style="min-height: 44px; border: 2px solid {L}; border-radius: 22px; background: {D}; color: {T}; padding: 0 16px; font: 600 15px Barlow, sans-serif">Español</button>')+col(num('Countdown Ended',40,C),mut('Dana’s race is over. You can see both places now.'),g=0)+
 mp(210,f'<path d="M330 60 C290 50 270 130 220 128" fill="none" stroke="{G}" stroke-width="5" stroke-linecap="round"/><circle cx="220" cy="128" r="26" fill="{G}" opacity=".2"/><circle cx="220" cy="128" r="10" fill="{GF}" stroke="{INK}" stroke-width="4"/><path d="M80 92 V48" stroke="{T}" stroke-width="4" stroke-linecap="round"/><path d="M80 48 L108 58 L80 70 Z" fill="{C}"/><g font-family="Barlow, sans-serif" font-weight="600" font-size="16" fill="{T}" text-anchor="middle" stroke="{S}" stroke-width="5" paint-order="stroke"><text x="220" y="178">Dana</text><text x="80" y="116">Finish</text></g>','Map. Dana is near Amarillo, Texas, 3.2 miles east of the finish.')+
 card(row(h2('Dana'),mut('4 min ago')),p('35.1790, -101.9302'),mut('Moving west at 3 mph. Battery 64%.',15),g=3)+
 card(row(h2('Finish'),mut('3.2 mi from Dana')),p('35.1872, -101.9871'),mut('Set by Tess R. on Dec 19.',15),g=3)+
 
 bottom(dan('Call 911'),mut('Say first: Dana is near Amarillo, Texas. Outside the US, this button becomes the police there.',15),grid(3,*[btn(a,None,'dark','padding: 0 4px; font-size: 15px') for a in ('Call Dana','Share Both','Dana Is Safe')],g=6)))
F['TeamCountdown']=('Team Countdown',col(num('Reach Dana Now',44,C),num('29:32',120,T,'line-height: 112px'),p('Your team’s race ends when this reaches zero.'),g=6,x='align-items: center; text-align: center; padding: 44px 0 6px')+
 btn('Call Dana',None,'gold','min-height: 72px; border-radius: 36px; font-size: 22px')+btn('Text Dana',None,'dark')+
 card(line(WARN,'Dana’s safety contact is worried','Ask Dana to call Alex',C),line(LOCK,'Only Alex can stop this','After talking with Dana'),line(LOCK,'Locations stay private','Your team doesn’t see Dana or the finish'),g=14)+
 bottom(btn('Back to Race','Main','line'),dan('Call 911')))
def choice(n,d,ico,on): return f'<button aria-pressed="{"true" if on else "false"}" style="width: 100%; box-sizing: border-box; border: 2px solid {G if on else L}; border-radius: 20px; background: {S}; color: {T}; text-align: left; padding: 18px; display: flex; gap: 14px; align-items: flex-start; font: 400 17px/1.4 Barlow, sans-serif"><span style="color: {G}; padding-top: 4px">{ic(ico,24)}</span><span style="display: flex; flex-direction: column; gap: 4px">{num(n,30)}<span style="color: {M}">{d}</span></span></button>'
def choicel(n,d,ico,h): return f'<a href="{h}.dc.html" style="box-sizing: border-box; border-radius: 20px; background: {S}; color: {T}; text-decoration: none; padding: 16px 18px; display: flex; gap: 14px; align-items: center; font: 400 17px/1.35 Barlow, sans-serif"><span style="color: {G}">{ic(ico,26)}</span><span style="flex: 1; display: flex; flex-direction: column; gap: 2px">{num(n,28)}<span style="color: {M}">{d}</span></span>{ic(CHEV)}</a>'
F['QuestType']=('Quest Type',top('Create Quest','Home')+mut('Use a Spot you’ve recorded, or let the app pick.')+
 choicel('Race Now','No setup. The app picks a secret Spot near you, and you’re off in minutes.',CLK,'QuickRace')+
 choicel('Race','Your Spot, your start time, standings and prizes.','<path d="M5 17 V3 H15 L12 7 L15 11 H5"/>','CreateFinish')+
 choicel('Explore','Your Spot, no clock and no winner. Share a place you love.',NAVI,'CreateExplore')+
 choicel('Tour','Several Spots in a row, as a race or at any pace.',RUL,'TripRules')+
 bottom(btn('Record a Spot','RecordSpot','line'),btn('Try the Sample Quest',None,'dark')))
F['CreateExplore']=('Create Explore',top('Create Explore','QuestType')+h2('Spot')+spot('Quarry overlook','Recorded today','Ready',G,1)+
 field('Quest name','The Flat Rock','xn')+field('Message at the Spot','Sit on the flat rock. Look left.','xm')+field('Look For, on the way','A red barn, a stone wall, a hawk','xl')+
 card(line(CHECK,'I’m allowed to send people here','You’ve checked the hours and any signs'),line(CHECK,'Kids are welcome with an adult'),line(CLK,'Open until July 1','When the Spot expires'),g=10)+bottom(btn('Send by Text','ExploreInvite'),btn('Link or QR Code',None,'dark')))
F['ExploreInvite']=('Explore Invite',top('Quest Invite','Home')+col(num('The Flat Rock',46,G),mut('From Marcus, in your contacts'),g=2)+
 card(line(CLK,'Whenever you like','Open until July 1'),line(LOCK,'Secret Spot, about 15 mi away','Straight line. Marcus says it’s remote.'),line(SHOE,'Last stretch 0.4 mi on gravel, flat','Parking, kids OK, free. No toilets. Wheels: access unknown.'),line(CHECK,'No race rules','Stop, turn back or peek at the map any time'),g=14)+
 card(h2('From Marcus'),p('Found this on a hike and thought of you. Check it out when you can.'),g=4)+
 btn('Add a Safety Contact','SafetyContactTour','line')+bottom(btn('Humbly Accept','WhoSeesExplore'),btn('Vehemently Reject','Home','line')))
F['ExploreLive']=('Explore',top('The Flat Rock','Home')+mid(azimuth(292))+gauge(15,'MILES',True,'About 15 miles to the Spot')+
 card(h2('Look For'),p('A red barn, a stone wall, a hawk'),g=2,x='padding: 12px 16px')+
 row(btn('Show on Map',None,'dark','min-height: 48px; padding: 0 8px; flex: 1.35'),btn('Safety','SafetyExplore','dark','min-height: 48px; padding: 0 8px; flex: 1; border: 2px solid '+C),btn('Stop','StopQuest','dark','min-height: 48px; padding: 0 8px; flex: 1'),g=8)+
 bottom(f'<div style="text-align: center">{mut("Peek at the map any time. The point comes when you get there.",15)}</div>'))
F['StopQuest']=('Stop Quest',top('Stop','ExploreLive')+num('The Flat Rock',40,G)+card(row(col(h2('Shared with Alex'),mut('Stopping doesn’t end that. Tap this and unlock your phone.',15),g=2,x='flex: 1'),small('I’m Safe',None,'line')),g=0,x='padding: 12px 16px; border: 2px solid '+C)+
 card(h2('Pause'),p('It waits for you on Quests, as long as the Spot is open.'),btn('Pause','HomeWatched'),g=10)+
 card(h2('Quit'),p('You’re done with this one. Nobody is told why, unless you choose to. Points you’ve earned stay yours.'),btn('Quit for Good','QuitReason','line'),g=10)+
 mut('If Alex has started a countdown, only Alex can stop it.',15)+
 bottom(btn('See the Spot on a Map',None,'line'),btn('Keep Going','ExploreLive','dark')))
F['ExploreArrival']=('Spot Found',col(coin(124,CK),num('Spot Found',60,G),mut('1 point for every finish. You have 10.'),g=4,x='align-items: center; padding-top: 24px')+
 card(row(col(h2('Shared with Alex'),mut('Alex sees where you are until you tap this and unlock your phone.',15),g=2,x='flex: 1'),small('I’m Safe',None,'line')),g=0,x='padding: 12px 16px; border: 2px solid '+C)+card(h2('From Marcus'),p('Sit on the flat rock. Look left.'),g=4)+
 card(h2('Your Turn'),mut('Seen something worth finding? Record it while you’re out here.'),btn('Record a Spot','RecordSpot','line'),g=10)+
 bottom(btn('Send Marcus a Photo'),btn('Find Another','DiscoverExplore','dark')))
F['BuiltInInvite']=('Built-In Invite',top('Quest Invite','DiscoverExplore')+col(num('Stone Arithmetic',46,G),mut('Built-in quest, by spotQuest'),g=2)+
 card(line(WARN,'Remote Spot','3.2 mi hike each way, steep in places. Expect no cell signal.',C),line(CLK,'Daylight only','Allow 4 hours. Last start today is 1:10 PM.'),g=14)+
 card(line(SHOE,'6.4 mi round trip, rocky and steep','Parking and bathrooms at the start. No bus. Not for wheels or strollers.'),line(CHECK,'Kids welcome with an adult','Best for 10 and up'),line(CHECK,'Known public trail','Checked against maps and park records, not visited by us'),g=12)+btn('Add a Safety Contact','SafetyContactTour','line')+
 bottom(btn('Humbly Accept','WhoSeesExplore'),btn('Vehemently Reject','DiscoverExplore','line')))
F['BuiltIn']=('Built-In Quest',col(coin(84,CK),num('River Giant',52,G),mut('You’re at the Roebling Suspension Bridge'),g=4,x='align-items: center; text-align: center; padding-top: 16px')+
 card(row(col(h2('Shared with Alex'),mut('Alex sees where you are until you tap this and unlock your phone.',15),g=2,x='flex: 1'),small('I’m Safe',None,'line')),g=0,x='padding: 12px 16px; border: 2px solid '+C)+card(h2('About This Place'),p('When it opened in 1866, this was the longest suspension bridge in the world.'),p('Its engineer, John Roebling, went on to design the Brooklyn Bridge.'),f'<a href="#" style="color: {G}; min-height: 44px; display: flex; align-items: center">Sources</a>',g=8)+
 card(line(CHECK,'Chosen by spotQuest','Public place. Checked against maps and public records, not visited by us.'),g=0)+
 bottom(btn('Find Another','DiscoverExplore'),btn('Report a Problem',None,'dark')))
F['Feedback']=('Feedback',top('Feedback','Main')+mut('From: 2.1 Live Race')+
 h2('Type')+row(pill('Problem',1),pill('Idea'),pill('Praise'),g=6,x='justify-content: flex-start')+
 f'<div style="display: flex; flex-direction: column; gap: 6px"><label for="fb" style="color: {M}">Details</label><textarea id="fb" style="box-sizing: border-box; width: 100%; height: 130px; border: 2px solid {L}; border-radius: 14px; background: {D}; color: {T}; font: 500 17px Barlow, sans-serif; padding: 12px 14px; resize: none">Needle jumped when we went under the bridge.</textarea></div>'+
 card(h2('Attached'),line(CHECK,'Picture of the screen','Left off anywhere that shows a place. You can remove it.'),line(CHECK,'Phone model, Android and app version'),line(CHECK,'Recent app log'),line(LOCK,'Your location and the finish are never sent'),g=12)+
 bottom(btn('Send Feedback','Main'),mut('No signal? It sends when you’re back online.',15)))
def lb(t): return btn(t,None,'dark','min-height: 48px; font-size: 16px; padding: 0 8px')
def live(name,body,foot,t='38:17:42',el='9:42:18'):
    return (name,top('Red-Eye Run','Home')+body+grid(2,stat('Elapsed',el),stat('Time left of 48 h',t))+grid(3,btn('Safety','SafetyMenu','dark','min-height: 48px; font-size: 16px; padding: 0 8px; border: 2px solid '+C),btn('Clue','ClueRules','dark','min-height: 48px; font-size: 16px; padding: 0 8px'),lb('Team'),g=8)+bottom(f'<div style="text-align: center">{mut(foot,15)}</div>'))
F['Main']=live('Live Race',mid(azimuth(304))+gauge(400),'Battery 62%, about 20 h.')
F['FinalMile']=live('Final Mile',mid(azimuth(304,20,-14,False))+gauge(1400,'FEET',False,'About 1,400 feet to the finish'),'Close range. The needle is steady and true from here.','30:58:20','17:01:40')
F['FinalMile']=((lambda t:(t[0],t[1].replace('west on the compass, at 11 o’clock from the way you’re facing','northwest on the compass, almost straight ahead').replace(btn('Clue and Rules','ClueRules','dark','min-height: 48px; font-size: 16px; padding: 0 8px'),btn('Clue and Rules','ClueRules','dark','min-height: 48px; font-size: 16px; padding: 0 8px'))))(F['FinalMile']))
F['FinalMile']=(F['FinalMile'][0],F['FinalMile'][1].replace('<div style="text-align: center">',btn('Can’t Get In','CantGetIn','line','min-height: 48px; font-size: 16px')+'<div style="text-align: center">'))
# 9 tour
def tog2(lab,opts,on): return tog(opts,on).replace('aria-label="Quest type"',f'aria-label="{lab}"')
PLANE='<path d="M10 2 C11 2 11.5 3.5 11.5 5 V8 L18 12 V13.5 L11.5 11.5 V15.5 L13.5 17 V18 L10 17 L6.5 18 V17 L8.5 15.5 V11.5 L2 13.5 V12 L8.5 8 V5 C8.5 3.5 9 2 10 2 Z"/>'
BAG='<rect x="3" y="6" width="14" height="11" rx="2"/><path d="M7 6 V3 H13 V6"/>'
TALK='<path d="M3 4 H17 V13 H9 L5 16.5 V13 H3 Z M7 8.5 H13"/>'
def slide(l,v,pc,lo,hi): return card(row(h2(l),num(v,24,G)),f'<div role="slider" tabindex="0" aria-label="{l}" aria-valuetext="{v}" style="height: 28px; position: relative"><div style="position: absolute; left: 0; right: 0; top: 11px; height: 6px; border-radius: 3px; background: {L}"></div><div style="position: absolute; left: 0; width: {pc}%; top: 11px; height: 6px; border-radius: 3px; background: {GF}"></div><div style="position: absolute; left: calc({pc}% - 14px); top: 0; width: 28px; height: 28px; border-radius: 14px; background: {GF}"></div></div>',row(mut(lo,15),mut(hi,15)),g=4,x='padding: 12px 16px')
F['TripFilters']=('Tour Filters',top('Tour Filters','DiscoverTours')+slide('Flights, Per Person','Up to $2,400',48,'$0, road trips only','$5,000 or more')+
 card(row(h2('From CVG'),p('Up to 14 days, 2 to 4 legs')),g=8,x='padding: 12px 16px')+
 card(h2('Walking in a Day'),row(pill('Any').replace(S,D),pill('4 mi or less',1),pill('1 mi, even').replace(S,D),g=6,x='justify-content: flex-start'),g=8,x='padding: 12px 16px')+
 card(sw('Step-Free, Firm Ground','Hides places where access is unknown',0),sw('No Driving Needed','Trains, buses or taxis reach every Spot',0),sw('Off the Beaten Path','Farther from cities and crowds',1),sw('Safe for Solo','Level 1, or 2 without crime or kidnapping. No promise.',1),sw('Accept More Risk','Turns off Safe for Solo. Reasons shown.',0),g=0,x='padding: 8px 16px')+
 bottom(btn('Show 23 Tours','DiscoverTours'),btn('Surprise Me','TripInvite','line')))
F['TripInvite']=('Tour Invite',top('Quest Invite','DiscoverTours')+col(num('Three Stamps',46,G),mut('Tour by spotQuest. 3 legs, any pace, no standings.'),g=2)+
 card(line(CLK,'10 to 14 days','Start any time before April 30'),linkrow('TripCosts',line(PLANE,'$2,300 to $3,900 per person, total','Rough estimate. Accepting is free.')),linkrow('PackList',line(BAG,'Pack for 20 to 85°F','4 mi on the longest day. Some snow. Access: see By Leg.')),linkrow('TripLanguages',line(TALK,'English and a translator app','Basic Spanish helps on one leg')),line(SHLD,'Level 1 in all 3, the lowest US warning'),linkrow('SafetyContactTour',line(PHONE,'Add a safety contact')),line(CHECK,'US passport with 6 months left','No visas or required shots. 1 online permit: apply before you book.'),g=10)+
 grid(2,btn('Invite Friends',None,'line','min-height: 46px; padding: 0 8px; font-size: 16px'),btn('See the Places','SeePlaces','line','min-height: 46px; padding: 0 8px; font-size: 16px'),g=8)+
 bottom(btn('Humbly Accept','WhoSeesExplore'),btn('Vehemently Reject','Home','line')))
F['TripCosts']=('Tour Costs',top('Costs','TripInvite')+card(row(h2('Per Person'),num('$2,300 to $3,900',26,G)),row(mut('Flights, with the way home'),p('$1,300 to $2,100')),row(mut('Beds and food, 12 days'),p('$800 to $1,400')),row(mut('Getting around'),p('$200 to $400')),mut('Estimates. Real prices change daily.',15),g=8)+
 card(h2('Early Stop'),line(CHECK,'Accepting is free and books nothing'),line(CHECK,'You buy one leg at a time'),line(WARN,'Getting home from any leg is on you','About $450 to $900, depending on the leg',C),line(WARN,'Tickets and rooms are between you and the seller','spotQuest can’t refund them',C),g=10)+
 
 bottom(btn('Done','TripInvite')))
def packleg(n,t,x): return card(row(h2(n),num(t,24,G)),mut(x),g=4,x='padding: 14px 16px')
F['PackList']=('Pack List',top('Pack List','TripInvite')+tog2('Pack list detail',['Whole Tour','By Leg'],'Whole Tour')+
 card(row(h2('Temperature'),num('20 to 85°F',24,G)),row(h2('Rain'),p('Likely')),row(h2('Snow'),p('Likely')),row(h2('Most Walking in a Day'),p('4 mi')),g=8)+
 card(h2('Bring'),line(CHECK,'Warm coat, hat and gloves'),line(CHECK,'Light clothes, swimwear, sun hat'),line(CHECK,'Rain jacket'),line(CHECK,'Shoes with grip, and ice grips for snow'),line(CHECK,'One outfit that covers shoulders and knees'),line(CHECK,'Universal plug adapter'),g=10)+
 mut('Based on typical weather for your dates. Live forecasts come after each Flight Check.',15)+bottom(btn('Done','TripInvite')))
F['PackByLeg']=('Pack List, by Leg',top('Pack List','TripInvite')+tog2('Pack list detail',['Whole Tour','By Leg'],'By Leg')+
 packleg('Leg 1','20 to 38°F','Warm coat, hat, gloves, ice grips. Snow likely. Hard for wheels. Plug type C.')+packleg('Leg 2','45 to 58°F','Layers and a rain jacket. Firm, step-free. Plug type G.')+packleg('Leg 3','70 to 85°F','Light clothes, swimwear, sun hat. Shoulders and knees covered at the Spot. Access unknown.')+
 card(h2('Light Packing'),p('You can mail the coat home after Leg 1. Nothing later drops below 45°F.'),g=4)+
 card(line(WARN,'This list gives hints about each place','Only you see it, so your friends stay surprised.',C))+bottom(btn('Done','TripInvite')))
def lang(n,lv): return card(h2(n),tog2(n+' level',['Basic','Conversational','Fluent'],lv).replace('background: '+S+'; border-radius: 24px','background: '+D+'; border-radius: 24px').replace('repeat(3, minmax(0, 1fr))','1fr 1.5fr 1fr'),g=8,x='padding: 12px 16px')
F['TripLanguages']=('Trip Languages',top('Languages','TripInvite')+card(h2('This Tour'),line(CHECK,'English','Needed. You speak it.'),line(CHECK,'Basic Spanish','Helps, not needed. You speak some.'),line(WARN,'One more language','A translator app is enough. The name would give away a country.',C),btn('Show the Name',None,'line'),g=12)+
 card(h2('Your Group'),line(CHECK,'Marcus speaks good Spanish'),line(CHECK,'Everyone is fine with a translator app'),g=12)+
 card(h2('Offline Translation'),mut('Download the language before you fly. spotQuest reminds you after Flight Check, when the country is no longer a secret.'),g=4)+bottom(btn('Edit My Languages','Languages','dark')))
F['Languages']=('My Languages',top('My Languages','Settings')+lang('English','Fluent')+lang('Spanish','Basic')+btn('Add Language',None,'line')+
 card(sw('Translator App','I’m comfortable using one to fill gaps',1),g=0,x='padding: 12px 16px')+
 mut('Used to match you with trips and to show what your group covers. Friends in the same quest can see it. Nobody else can.')+bottom(btn('Save','TripLanguages')))
F['AirLeg']=('Air Leg',top('Three Stamps','Home')+mid(azimuth(292,-20,16,False)).replace('The finish is west on the compass, at 11 o’clock from the way you’re facing. Reading is good.','The arrival airport is northeast on the compass, 36 degrees, at half past 12 from the way you’re facing. Reading is good.')+gauge(3900,'MILES',False,'About 3,900 miles to the arrival airport')+
 card(mut('Leg 1 of 3, by air. These dials don’t drift. They point to an airport near the Spot.',15),g=4,x='padding: 12px 16px')+
 grid(3,*[btn(a,b,'dark','min-height: 48px; padding: 0 8px'+x) for a,b,x in (('Safety','SafetyTour','; border: 2px solid '+C),('Pack List','PackList',''),('Stop','StopTour',''))],g=8)+bottom(btn('Flight Check','FlightCheck')))
F['FlightCheck']=('Flight Check',top('Flight Check','AirLeg')+field('Arrival airport','Bergen, Norway (BGO)','ap','City or airport')+
 card(num('Good to Book',40,G),p('This airport works for Leg 1.'),g=2)+
 card(line(RUL,'About 70 mi by ground to the Spot','By car, or by train and then a bus'),line(PLANE,'$480 to $760 one way','Estimate for the next 3 weeks'),line(BAG,'24 to 36°F, snow','Forecast updated today'),line(SHLD,'Level 1, the lowest warning','US State Department, checked today'),g=12)+
 card(h2('Before Payment'),line(CHECK,'Read the entry rules for your passport'),line(CHECK,'Pick a fare you can change'),g=10)+
 bottom(btn('Plan Your Arrival','ArrivalPlan'),grid(2,btn('Search Flights',None,'line','padding: 0 8px; font-size: 16px'),btn('Entry Rules',None,'line','padding: 0 8px; font-size: 16px'))))
F['ArrivalPlan']=('Arrival Plan',top('Arrival Plan','FlightCheck')+grid(2,field('You land','Jan 20, 11:40 PM','la'),field('Flight','SK 4171','lf'))+field('Room that night','Hotel near the airport','rm')+
 card(line(WARN,'Too late to go on that night','Go in the morning, or land by 10:30 AM to arrive in daylight.',C),g=0,x='padding: 12px 16px')+
 card(h2('The Next Morning'),line(CHECK,'By car, about 2 h','Leave by 1:30 PM. Your US license is accepted.'),line(CHECK,'By train and bus, about 3 h','Leave by 12:30 PM'),line(CHECK,'Daylight is 9:20 AM to 4:15 PM'),mut('Estimates. Wheelchair access isn’t checked.',15),g=10,x='padding: 12px 16px')+
 card(sw('Share This Plan with Alex','Flight, landing time and room',1),g=0,x='padding: 8px 16px')+
 bottom(btn('Find a Room Near the Airport'),btn('Done','AirLeg','dark')))
F['FlightHint']=('Flight Check, Wrong Airport',top('Flight Check','AirLeg')+field('Arrival airport','Glasgow, UK (GLA)','ap2','City or airport')+
 card(num('Don’t Book This One',40,C),p('Wrong airport for Leg 1. You have 2 more checks. Miss both and we name the right one. In a race, that adds 3 hours.'),g=2)+
 f'<svg width="350" height="200" viewBox="0 0 350 200" role="img" aria-label="An example route curving north over a globe" style="display: block"><circle cx="175" cy="235" r="215" fill="{S}" stroke="{L}" stroke-width="3"/><g fill="none" stroke="{L}" stroke-width="2"><path d="M175 20 V200"/><path d="M175 20 C95 60 70 130 66 200"/><path d="M175 20 C255 60 280 130 284 200"/><path d="M52 60 Q175 104 298 60"/><path d="M4 130 Q175 184 346 130"/></g><path d="M62 166 C96 74 210 44 286 112" fill="none" stroke="{G}" stroke-width="5" stroke-linecap="round" stroke-dasharray="2 11"/><circle cx="62" cy="166" r="9" fill="{GF}"/><g fill="none" stroke="{G}" stroke-width="3"><circle cx="286" cy="112" r="16" stroke-dasharray="4 5"/></g></svg>'+
 card(h2('Hint'),p('Your dial is correct. Follow it on a globe, not a flat map. The short way curves north first.'),p('From the window you’d see frozen bays, then sea ice, then a coast cut into deep, narrow inlets.'),g=8)+
 bottom(btn('Try Another Airport','FlightCheck'),mut('The picture shows how a route curves. It isn’t yours.',15)))
F['LegArrival']=('Leg Finished',col(coin(64,CK),num('Spot Found',56,G),mut('Leg 1 of 3, 1 point'),g=4,x='align-items: center; padding-top: 20px')+
 card(row(col(h2('Shared with Alex'),mut('Alex sees where you are until you tap this and unlock your phone.',15),g=2,x='flex: 1'),small('I’m Safe',None,'line')),g=0,x='padding: 12px 16px; border: 2px solid '+C)+card(h2('About This Place'),p('A short story about the landmark appears here, with its sources.'),g=4)+
 card(h2('Leg 2'),mut('Opening it shares your location with Alex again.',15),line(LOCK,'Sealed until you open it',''),line(BAG,'45 to 58°F, rain likely','Shown because By Leg is on'),line(SHLD,'Travel warning: no changes today'),g=12)+
 bottom(btn('Open Leg 2','AirLeg'),grid(2,btn('Pause Tour','HomeWatched','dark','padding: 0 8px'),btn('End Tour','StopTour','line','padding: 0 8px'))))
F['TripRules']=('Create Tour',top('Create Tour','QuestType')+mut('Step 1 of 4: Legs and pace',15)+card(h2('Legs'),*[row(p(f'{i+1}. {a}'),mut(b,15)) for i,(a,b) in enumerate((('Quarry overlook','Drive, 60 mi'),('Harbor steps','Fly, 1,900 mi'),('Old lighthouse','Fly, 2,300 mi')))],btn('Add a Leg',None,'line','min-height: 44px'),g=6)+
 card(h2('Pace'),tog2('Pace',['Any Pace','Race'],'Race').replace('background: '+S+'; border-radius: 24px','background: '+D+'; border-radius: 24px'),mut('Any Pace has no clock, prizes or rules, so you’d send it from here.',15),g=8)+
 card(sw('Flight Check','3 checks per leg, shared by a team. A third miss names the airport and adds 3 hours. Turn it off for experts.',1),g=4,x='padding: 10px 16px')+card(line(CHECK,'Cost, weather, languages and warnings','Filled in from your Spots and shown to racers'),g=0)+
 bottom(btn('Next: Times and Prizes','CreateRules')))
# 10 screens the focus group asked for
F['RaceRules']=('Race Rules',top('Race Rules','RaceDetails')+card(h2('Every Race'),line(CHECK,'Entries close at the start'),line(CHECK,'A team’s time is its last racer’s'),line(CHECK,'Revealing the finish ends your team’s race','Standings show the team as out, and when'),line(CHECK,'Every result is checked','Speed, fake location, gaps in the trail'),line(CHECK,'24 hours to question a result','The organizer decides'),g=8,x='padding: 12px 16px')+
 card(h2('This Race'),line(PLANE,'Any transport, flights included'),line(CLK,'The clock never stops'),line(LOCK,'The clue unlocks at the start'),g=8,x='padding: 12px 16px')+
 card(h2('From Tess'),p('Bring a warm coat. Stay out of the field after dark.'),p('Waiver: https://example.com/gym-waiver'),mut('Opens in your browser, only if you tap it.',15),g=4,x='padding: 12px 16px')+bottom(grid(2,btn('Text Tess',None,'line'),btn('Done','RaceDetails'))))
F['WhoSees']=('Race Privacy',top('Race Privacy','Agreement')+card(line(CHECK,'Team and other racers','Your nickname and time. If someone leaves, only that the team is out. Your team is told if Alex starts a countdown.'),line(CHECK,'Tess, the organizer','Your name, your number if she invited you, if you have a safety contact, when your phone last reported, and if you left, changed phones or got blocked. Your trail only if you finish.'),line(CHECK,'A safety contact, if you add one','Where you are, until you tap I’m Safe'),line(LOCK,'spotQuest','Nothing. Messages are locked, and nobody in between can read them.'),g=8)+
 card(h2('End of Sharing'),p('At your finish, when you leave, or at the deadline. With a safety contact, not until you tap I’m Safe.'),g=4,x='padding: 12px 16px')+
 card(sw('Keep My Trail Private','You still get a time, but can’t win prizes',0),g=0,x='padding: 8px 16px')+
 bottom(num('Next, pick “Allow all the time”',22,G,'text-align: center'),btn('Allow Location','Countdown'),mut('Without location you can look around but not race.',15)))
F['QuickRace']=('Race Now',top('Race Now','QuestType')+p('The app picks a secret Spot that nobody in your group has found.')+
 h2('Getting There')+row(pill('Walk or Roll',1),pill('Bus'),pill('Bike'),pill('Drive'),g=6,x='justify-content: flex-start')+h2('Distance')+row(pill('1 mi'),pill('3 mi',1),pill('10 mi'),pill('Farther'),g=6,x='justify-content: flex-start')+
 card(row(h2('Racers'),small('Show Code',None,'line')),p('You, Sam K. and Jo M.'),mut('New racers agree to the rules and allow location first.',15),g=6,x='padding: 12px 16px')+
 card(line(CHECK,'6 Spots fit, all open now','Public and lit, going by public records. We haven’t visited.'),line(SHOE,'Last stretch under 0.3 mi, paved, no steps'),line(WARN,'Up to 3 mi each way','Buses may stop before you’re done',C),line(CLK,'Starts 5 minutes after everyone is in','Points only, no prizes'),g=10)+bottom(btn('Pick a Spot and Start','Main')))
F['YourRules']=('Your Rules',top('Your Rules','CreateRules')+mut('Step 3 of 4: Your rules. The defaults suit most races.',15)+h2('Transport')+row(pill('Any',1),pill('No flying'),pill('Foot or wheels'),g=6,x='justify-content: flex-start')+
 h2('Clock')+row(pill('Never stops',1),pill('Pauses for flights'),g=6,x='justify-content: flex-start')+field('Your rules, shown before anyone enters','Bring a warm coat. Stay on marked trails.','yr')+field('Waiver link, plain text to people who don’t know you','https://example.com/gym-waiver','wl')+
 field('Clue','Old friends, still standing','cl')+card(sw('Clue Waits for the Start','',1),sw('Everyone Needs a Safety Contact','',0),sw('Party: Show Results Right Away','',0),g=2,x='padding: 6px 16px')+bottom(btn('Next: Reward and Invites','CreateReward')))
F['RaceDay']=('Race Day',top('Race Day','Entries')+grid(3,stat('Racing','8',G),stat('Finished','5'),stat('Out','1',C),g=8)+
 col(en('Midnight Oil','3 of 4 finished. Passengers: Lee, Maya','Racing',G),en('Gas Station Sushi','Phones last reported 12 min ago','Racing',G),row(col(p('Tom B.'),mut('No signal for 3 h. Has a safety contact.',15),g=0),small('Text',None,'line'),x=f'padding: 10px 0; border-bottom: 1px solid {L}'),en('Priya S.','Finished in 18:47','Review'),en('Eli T.','Left at hour 12. Only you see who.','Out'),g=0)+
 card(line(LOCK,'You see when phones report, never where'),line(CHECK,'Backup organizer: Lee','Takes over if your phone is off'),g=10)+
 bottom(btn('Review 5 Results','ReviewResult'),grid(2,btn('Text Everyone',None,'dark','padding: 0 8px; font-size: 16px'),btn('Delay or Cancel',None,'line','padding: 0 8px; font-size: 16px'))))
def yn(t,on): return row(p(t),row(*[pill(o,o==on) for o in ('Yes','No','Not sure')],g=4),x='gap: 6px')
F['SpotDetails']=('Spot Details',top('Spot Details','RecordSpot')+mut('Helps people decide. “Not sure” is a fine answer, and nothing here says where it is.')+
 col(yn('Parking','Yes'),yn('Bathrooms','No'),yn('Bus or train','Not sure'),yn('Room for an RV','No'),yn('Kids OK','Yes'),yn('Free to visit','Yes'),g=6)+
 h2('Ground')+row(pill('Paved'),pill('Even',1),pill('Rough'),pill('Steep'),g=6,x='justify-content: flex-start')+field('Hazards, shown before anyone accepts','Stay back from the edge on the left.','hz')+se('Wheels and Access','Steps, surface, slope, gates, van parking','SpotAccess')+bottom(btn('Save Spot','CreateFinish'),btn('Skip','CreateFinish','line')))
F['Settings']=('Settings',top('Settings','Profile')+card(h2('Same as Your Phone'),row(mut('App language'),p('English')),row(mut('Units'),p('Miles, °F, 12-hour')),row(mut('Text size'),p('Up to the largest')),row(mut('Passport and license'),p('United States')),btn('Change',None,'line','min-height: 44px'),g=4,x='padding: 12px 16px')+
 card(sw('Accessibility','Extra help reading the dials',0),g=2,x='padding: 8px 16px')+
 col(se('Safety Contact','Alex P.','SafetyContact'),se('My Languages','English, Spanish, translator app','Languages'),se('Privacy','Your location and your trails','Privacy'),g=8)+nav('Profile'))
F['SettingsOn']=('Settings, Accessibility On',F['Settings'][1].replace(sw('Accessibility','Extra help reading the dials',0),sw('Accessibility','Extra help reading the dials',1)+sw('Words Under the Dials','“Northeast, about 15 mi”',1)+sw('Speak and Vibrate','Which way, as you turn and move',0)+sw('Plain Words','Simple labels and no jokes',0)))
F['SafetyTour']=('Safety, on a Tour',top('Safety','AirLeg')+grid(2,btn('Police 112',None,'gold',RED),btn('Ambulance 113',None,'gold',RED+'; padding: 0 8px'),g=8)+mut('Emergency numbers where you are now: Norway',15)+
 card(h2('Your Location'),p('Near Voss, Norway'),mut('60.6281, 6.4118. Works without signal.',15),grid(2,btn('Share',None,'line','min-height: 48px'),btn('Call Alex',None,'line','min-height: 48px')),g=6)+
 card(h2('Ways Out'),grid(2,*[btn(a,None,'line','min-height: 48px; padding: 0 8px; font-size: 16px') for a in ('Nearest Town','Your Airport','Your Room','US Embassy')],g=8),mut('Opens your maps or phone app.',15),g=8)+
 card(h2('See the Spot'),mut('Shows it on a map. No penalty, and you can carry on.'),btn('Show on Map',None,'line','min-height: 48px'),g=8)+bottom(btn('Stop Tour','StopTour','dark')))
F['SafetyExplore']=('Safety, on an Explore',top('Safety','ExploreLive')+dan('Call 911')+
 card(h2('Your Location'),p('Near Batavia, OH'),mut('39.0770, -84.1769. Works without signal.',15),grid(2,btn('Share',None,'line','min-height: 48px'),btn('Call Alex',None,'line','min-height: 48px')),g=6)+
 card(h2('Ways Out'),grid(2,*[btn(a,None,'line','min-height: 48px; padding: 0 8px; font-size: 16px') for a in ('Back to Start','Nearest Town')],g=8),mut('Opens your maps app.',15),g=8)+
 card(h2('See the Spot'),mut('Shows it on a map. No penalty, and you can carry on.'),btn('Show on Map',None,'line','min-height: 48px'),g=8)+bottom(btn('Stop Quest','StopQuest','dark')))
# 11 second round
F['Riders']=('Passengers',top('Passengers','TeamChoice')+mut('They travel with you and don’t need the app or an Android phone. They don’t get a time or a point.')+
 card(row(num('Lee',28),mut('Adult')),line(CHECK,'Read Tess’s rules and waiver','Ticked on this phone. Not a signature.'),g=8)+card(row(num('Maya',28),mut('Under 18')),line(CHECK,'You’re responsible for her','You accepted the rules for her'),g=8)+btn('Add a Passenger',None,'line')+
 card(line(CHECK,'Tess sees their names','So nobody is missed at the finish'),g=0)+bottom(btn('Done','TeamChoice')))
def warnbar(t): return f'<div style="display: flex; gap: 12px; align-items: center; border: 2px solid {C}; border-radius: 18px; padding: 12px 14px; font-weight: 600">{ic(WARN,22,C)}<span>{t}</span></div>'
F['StrangerRace']=('Stranger’s Race',top('Quest Invite','StrangerInvite')+warnbar('You don’t know this organizer. They’re choosing where you go.')+col(num('Night Dash',46,G),mut('Organized by “Jay M.”, unknown number'),g=2)+
 card(line(CAL,'Sat, Jan 9, 10:00 PM','Max 6 hours'),line(LOCK,'Secret finish, about 40 mi away','Jay says it’s public. We haven’t checked.'),line(SHOE,'Way in: not sure','No details, access unknown'),line(WARN,'1 web link, shown as plain text','Links from strangers can’t be tapped',C),g=12)+
 card(line(CHECK,'A safety contact must agree first'),line(CHECK,'You can always quit and see the finish'),g=10)+
 bottom(btn('Decline','Home'),grid(2,btn('Block and Report',None,'dark','padding: 0 8px; font-size: 16px'),btn('Race Rules','RaceRules','line','padding: 0 8px; font-size: 16px')),btn('Accept Anyway','Agreement','line')))
F['Privacy']=('Privacy',top('Privacy','Settings')+col(se('In Races','What your team, organizer and contact see','WhoSees'),se('In Explore and Tours','Almost nobody sees anything','WhoSeesExplore'),g=8)+
 card(h2('Your Trails'),row(mut('On this phone'),p('7 trails')),btn('Delete My Trails',None,'line'),mut('Organizers’ copies delete themselves 30 days after the results.',15),g=10)+
 card(h2('Location: Off'),btn('Change in Android',None,'line'),g=10)+
 card(h2('Funding'),p('One person makes this. There are no servers to pay for, no ads, and nothing is sold.'),g=4)+bottom(btn('Delete Everything',None,'line')))
F['WhoSeesExplore']=('Explore and Tour Privacy',top('Quest Privacy','Home')+card(line(CHECK,'Whoever sent it','That you accepted, and that you found it. Never where you are.'),line(CHECK,'Friends on the same Tour','Which leg you’re on, your languages, and if you looked at the route'),line(CHECK,'Your safety contact','Only if you add one. Your live location.'),line(LOCK,'spotQuest','Nothing. Messages are locked, and nobody in between can read them.'),g=14)+
 card(h2('End of Sharing'),p('When you find the Spot, pause or quit. With a safety contact, not until you tap I’m Safe.'),g=4)+
 card(h2('Without Location'),p('You can still look around the app. The dials need to know where you are.'),g=4)+
 bottom(btn('Allow Location','ExploreLive'),btn('Not Now','Home','line'),mut('Shown once, then kept in Settings.',15)))
F['SafetyContactTour']=('Safety Contact, Explore and Tour',top('Safety Contact','TripInvite')+num('Alex P.',44,G)+p('Someone at home you trust. They need only a web browser.')+
 card(line(CHECK,'Sees where you are, in words and on a map','Until you tap I’m Safe. Finding the Spot, pausing or quitting doesn’t end it.'),line(CHECK,'Knows who to call','911 near home. Abroad, the police there and the embassy.'),line(CHECK,'Gets flights and rooms, on a Tour','From each Arrival Plan you share'),line(LOCK,'Can open the sealed Spot','If a countdown runs out'),g=12)+
 h2('Countdown Length')+row(pill('1 hour'),pill('6 hours'),pill('12 hours',1),pill('1 day'),g=6,x='justify-content: flex-start')+mut('Starts at 1 hour for an Explore and 12 for a Tour. It waits out flights. From someone you don’t know, a contact can’t be skipped.',15)+
 bottom(btn('Send to Alex','ContactAgreeTour'),btn('Go Without One','TripInvite','line')))
F['ContactViewTour']=('Contact’s View, Tour',row(brand(28),f'<button style="min-height: 44px; border: 2px solid {L}; border-radius: 22px; background: {D}; color: {T}; padding: 0 16px; font: 600 15px Barlow, sans-serif">Español</button>')+col(num('Dana’s Tour',40),mut('Three Stamps, leg 1 of 3'),g=0)+
 mp(130,f'<circle cx="175" cy="65" r="26" fill="{G}" opacity=".2"/><circle cx="175" cy="65" r="10" fill="{GF}" stroke="{INK}" stroke-width="4"/>','Map. Dana is near Voss, Norway.')+
 card(row(p('Near Voss, Norway'),mut('4 min ago',15)),row(mut('Time there'),p('2:10 PM')),row(mut('Tonight'),p('Hotel near Voss station')),row(mut('Next flight'),p('None booked')),g=4,x='padding: 12px 16px')+
 card(h2('Check on Dana'),mut('Starts the 12-hour countdown you agreed on. At zero, the sealed Spot opens for you.'),btn('Start Countdown',None,'gold','min-height: 48px'),g=8,x='padding: 12px 16px')+
 bottom(dan('Call Police in Norway'),grid(2,btn('US Embassy, Oslo',None,'dark','padding: 0 4px; font-size: 15px'),btn('State Department',None,'dark','padding: 0 4px; font-size: 15px')),grid(2,btn('Call Dana',None,'dark'),btn('Dana Is Safe',None,'dark')),mut('Numbers that work from your phone. 911 can’t send help to Norway.',15)))
F['StopTour']=('Stop Tour',top('Stop','AirLeg')+num('Three Stamps',40,G)+card(row(col(h2('Shared with Alex'),mut('Stopping doesn’t end that. Tap this and unlock your phone.',15),g=2,x='flex: 1'),small('I’m Safe',None,'line')),g=0,x='padding: 12px 16px; border: 2px solid '+C)+
 card(h2('Pause'),p('Stay as long as you like. Your next leg stays sealed on Quests.'),btn('Pause Tour','HomeWatched'),g=10)+
 card(h2('End Tour'),line(CHECK,'No points yet. Any you earn stay yours.'),line(WARN,'Flights and rooms you’ve booked are yours','Change or cancel them with the seller',C),line(PLANE,'You haven’t flown yet','After landing, this shows what it costs to get home'),btn('End Tour','HomeWatched','line'),g=8)+
 bottom(grid(2,btn('See the Spot',None,'line','padding: 0 8px'),btn('Keep Going','AirLeg','dark','padding: 0 8px'))))
F['BuiltInFamily']=('Built-In Invite, Nearby',top('Quest Invite','DiscoverExplore')+col(num('River Giant',46,G),mut('Built-in quest, by spotQuest'),g=2)+
 card(line(LOCK,'Secret Spot, about 4 mi away','Straight line'),line(SHOE,'Last stretch 0.2 mi, paved, no steps','Wheels: firm, gentle slope, van parking not sure'),line(CHECK,'Parking, toilets, bus stop','Free to visit'),line(CHECK,'Kids welcome with an adult','Strollers are fine. Stay back from the water.'),line(CLK,'Any time, best in daylight'),g=10)+
 card(h2('Look For'),p('Something blue, a lion, a boat'),g=2)+card(line(CHECK,'Checked against maps and public records','Not visited by us'),g=0)+
 bottom(btn('Humbly Accept','WhoSeesExplore'),btn('Vehemently Reject','DiscoverExplore','line')))
def tr(n,a,b,c): return card(row(num(n,26),small('View','TripInvite','line')),f'<div style="display: flex; align-items: center; gap: 6px">{ic(CLK,18)}{a}</div>',f'<div style="display: flex; align-items: center; gap: 6px">{ic(RUL,18)}{b}</div>',f'<div style="display: flex; align-items: center; gap: 6px">{ic(SHOE,18)}{c}</div>',g=6)
F['DiscoverTours']=('Discover, Tours',num('Discover',38,T,'min-height: 44px')+tabs('Tours')+row(mut('23 fit your filters'),small('Filters','TripFilters','line'))+
 tr('Back Roads, Big Things','2 to 3 days, 4 legs','Road trip, about $250 per person','Under 0.5 mi a day, even. RV parking.')+tr('Three Stamps','10 to 14 days, 3 legs','Flights, $2,300 to $3,900 per person','4 mi on the longest day, flat')+tr('Two Rivers','A weekend, 2 legs','Bus or train, about $180 per person','2 mi a day, paved')+nav('Discover'))
F['LargeText']=('Explore Invite, Largest Text',f'<div style="zoom: 1.45; display: flex; flex-direction: column; gap: 10px; height: 554px; overflow: hidden">'+num('River Giant',34,G)+card(line(LOCK,'About 4 mi away, straight line'),line(SHOE,'0.2 mi, paved, no steps','Firm, gentle slope. Parking, toilets, bus. Free.'),line(CHECK,'Kids welcome with an adult'),line(WARN,'Stay back from the water','',C),g=10)+card(h2('Look For'),p('Something blue, a lion, a boat'),g=2)+btn('Humbly Accept','WhoSeesExplore')+btn('Vehemently Reject','DiscoverExplore','line')+'</div>')
# 12 third round
F['ClueRules']=('Clue and Rules',top('Clue and Rules','Main')+card(h2('Clue'),p('Ten old friends stand nose-down in a field, repainted daily.',20),g=4)+
 card(h2('From Tess'),p('Bring a warm coat. Stay out of the field after dark.'),btn('Text Tess',None,'line','min-height: 46px'),g=8)+
 card(h2('This Race'),line(PLANE,'Any transport, flights included'),line(CLK,'The clock never stops'),line(CHECK,'Your team’s time is its last racer’s'),g=10)+bottom(btn('All Race Rules','RaceRules','line'),btn('Back to Race','Main')))
F['ContactAgreeTour']=('Contact Agreement, Tour',row(brand(28),f'<button style="min-height: 44px; border: 2px solid {L}; border-radius: 22px; background: {D}; color: {T}; padding: 0 16px; font: 600 15px Barlow, sans-serif">Español</button>')+col(num('Contact Request',40),mut('From Dana, for a Tour of 10 to 14 days'),g=0)+
 card(p('Dana is going to secret places. You’ll see the last place Dana’s phone reported, until Dana is safe.'),g=0)+
 card(h2('Your Part'),line(CHECK,'Look in when you can',''),line(CHECK,'Start the countdown if you’re worried',''),line(WARN,'If it runs out, act','You get the sealed Spot, and numbers for police and the embassy that work from your phone.',C),g=12)+
 h2('Countdown Length')+row(pill('6 hours'),pill('12 hours',1),pill('1 day'),pill('Other'),g=6,x='justify-content: flex-start')+mut('It waits while Dana is on a flight, until an hour after landing.',15)+
 bottom(btn('Agree to 12 Hours','TripInvite'),btn('I Can’t Do This',None,'line')))
F['TourCountdown']=('Countdown, Explore and Tour',col(num('Contact Alex Now',44,C),num('11:42:10',100,T,'line-height: 96px'),p('Alex is worried and wants to hear from you.'),g=6,x='align-items: center; text-align: center; padding: 44px 0 6px')+
 btn('Call Alex',None,'gold','min-height: 72px; border-radius: 36px; font-size: 22px')+btn('Text Alex',None,'dark')+
 card(line(LOCK,'Only Alex can stop this','In case someone else has your phone'),line(CHECK,'Pausing or quitting doesn’t stop it'),line(WARN,'At zero','Alex sees the sealed Spot and who to call in Norway. Your Tour carries on.',C),g=14)+
 mut('Sounds and vibrates until it stops, but goes quiet during calls and when your screen reader talks.',15)+bottom(grid(2,btn('Police 112',None,'gold',RED),btn('Ambulance 113',None,'gold',RED+'; padding: 0 8px'),g=8)))
# 13 last round
F['HomeWatched']=('Quests, After Stopping',row(brand(38),small('Create','QuestType'),x='padding-right: 56px')+card(row(col(h2('Shared with Alex'),mut('Alex sees where you are until you tap this and unlock your phone.',15),g=2,x='flex: 1'),small('I’m Safe',None,'line')),g=0,x='padding: 12px 16px; border: 2px solid '+C)+
 grid(2,btn('Race Now','QuickRace','line','padding: 0 8px'),btn('Near Me Today','DiscoverExplore','line','padding: 0 8px'))+
 h2('Paused')+card(row(col(num('Three Stamps',24),mut('Tour, leg 1 of 3',15),g=0),small('Resume','AirLeg','line')),x='padding: 12px 16px')+
 h2('Invites')+hc('Sunrise Sprint','From Marcus','Sat, Jan 9, 5:00 AM','Max 6 h','RaceDetails')+mut('We’ll remind you every hour, or once a day on a paused Tour. Sharing starts again when you resume.',15)+nav('Quests'))
F['QuitReason']=('Quit, Tell the Maker',top('Quit','StopQuest')+num('Reason for Marcus',40,G)+p('Only if you want to. It helps the next person.')+
 col(*[btn(a,'HomeWatched','dark') for a in ('Closed or Locked','Not Allowed There','Felt Unsafe','Couldn’t Get In','Couldn’t Find It')],g=10)+bottom(btn('Skip','HomeWatched'),mut('Marcus gets the reason and your nickname. Nobody else does.',15)))
F['CantGetIn']=('Can’t Get In',top('Blocked Finish','FinalMile')+col(num('1,400 ft to go',44,G),p('Anyone can hit a gate or a closing time.'),g=6)+
 card(line(CHECK,'Your time is saved now','With how far you had left: 1,400 ft'),line(CHECK,'Tess decides if it counts as a finish','She sees your reason, photo and the distance left'),line(CHECK,'You can still keep trying'),g=14)+
 h2('Reason')+row(pill('Closed'),pill('Not allowed'),pill('Steps'),g=6,x='justify-content: flex-start')+row(pill('Soft ground',1),pill('Other'),g=6,x='justify-content: flex-start')+field('What happened','Mud past the gate, wheels sinking','cg')+btn('Add a Photo',None,'line')+bottom(btn('Send to Tess','FinalMile'),btn('Keep Trying','FinalMile','dark')))
F['SpotAccess']=('Wheels and Access',top('Wheels and Access','SpotDetails')+mut('For wheelchairs, strollers and carts. If you skip it, people see “access unknown.”')+
 col(yn('Firm surface','No'),yn('Step-free','Yes'),yn('32 in gate or none','Not sure'),yn('Van parking','Yes'),yn('Accessible toilet','No'),g=8)+
 h2('Steepest Part')+row(pill('Flat'),pill('Gentle',1),pill('Steep'),pill('Not sure'),g=6,x='justify-content: flex-start')+field('Anything else','Gravel for the last 50 ft','ax')+
 card(line(WARN,'Nobody sees an “accessible” badge','They see your answers, and decide',C),g=0)+bottom(btn('Save','SpotDetails')))
F['SeePlaces']=('See the Places',top('See the Places','TripInvite')+col(coin(96,LK),num('Route Preview',40),g=10,x='align-items: center; text-align: center; padding: 12px 0')+
 card(line(CHECK,'You see all 3 Spots on a map','Good for planning, access or peace of mind'),line(CHECK,'Your friends stay surprised','They’re told that you looked'),line(CHECK,'You still get your points'),g=14)+bottom(btn('See the Places'),btn('Keep the Secret','TripInvite','line')))

# 1 Jan: symbols, teams on any quest, and the climb chart
_src=open('/home/claude/caching/app/src/main/kotlin/caching/app/Signs.kt').read()
SG=dict(re.findall(r'^    (\w+)\("([^"]+)"\)',_src,re.M))
def sg(k,note='',state=1,c=None):
    col_=G if state==1 else M
    slash=f'<path d="M3.2 2.2 L22.2 21.2" stroke="{D}" stroke-width="5"/><path d="M2.5 2.5 L21.5 21.5" stroke="{col_}" stroke-width="2.2" stroke-linecap="round"/>' if state==0 else ''
    n='?' if state==2 else note
    return f'<div style="height: 52px; min-width: 52px; box-sizing: border-box; border-radius: 12px; background: {D}; padding: 0 8px; display: flex; align-items: center; justify-content: center; gap: 5px; font: 600 16px Barlow, sans-serif; color: {M if state==2 else T}"><svg width="30" height="30" viewBox="0 0 24 24" aria-hidden="true"><path d="{SG[k]}" fill="{col_}"/>{slash}</svg>{n}</div>'
def signs(label,*a): return f'<div role="img" aria-label="{label}" style="display: flex; flex-wrap: wrap; gap: 8px">{"".join(a)}</div>'+mut('Tap for words',15)
PER='<circle cx="10" cy="7" r="4"/><path d="M3 18 c1-5 13-5 14 0"/>'
def teamrow(sub,h='TeamPick'): return f'<div style="background: {S}; border-radius: 18px; padding: 10px 16px">{linkrow(h,line(PER,"Go as a Team",sub))}</div>'
import json as _j,subprocess as _sp
_H=_j.loads(_sp.check_output(['python3','/home/claude/caching/.github/hike.py'])); _N=_H['steps']
_E=_N[-1]['s']; _WAY={'WHEELS':'CAR','FOOT':'WALK','AIR':'PLANE'}
_LEG=[(0,2400,'WHEELS'),(2400,6600,'FOOT'),(6600,13200,'AIR'),(13200,15000,'WHEELS'),(15000,_E,'FOOT')]
_HIKE=[dict(x,s=x['s']-15000,m=x['m']-next(y['m'] for y in _N if y['s']>=15000)) for x in _N if x['s']>=15000]
def climb(w,h,tall=True,dist=False,whole=True):
    N_=_N if whole else _HIKE; l,tp,b=(50 if tall else 0),(24 if tall and not dist else 6),(22 if tall else 2); W=w-l-6; K=h-tp-b; end=N_[-1]['s']; lc=G
    v=[(x['s'],x['m']/1609.344 if dist else (x['e']+_H['sea'])*3.28084) for x in N_]; ys=((0,500,1000) if dist else (0,20000,40000)) if whole else ((0,2,4,6,8) if dist else (800,900,1000,1100,1200)); lo,hi=ys[0],ys[-1]
    if not tall: lo,hi=min(a[1] for a in v),max(a[1] for a in v)
    X=lambda t:l+W*t/end; Y=lambda z:tp+K*(1-(z-lo)/(hi-lo)); o=''
    if tall:
        for q in ys: o+=f'<path d="M{l} {Y(q):.1f} H{l+W}" stroke="{L}" opacity=".45"/><text x="{l-8}" y="{Y(q)+5:.1f}" text-anchor="end">{q:,}</text>'
        for t in range(7200 if whole else 3600,end+60,7200 if whole else 3600): o+=f'<text x="{X(t):.1f}" y="{h-4}" text-anchor="{"end" if X(t)>w-16 else "middle"}">{t//3600} h</text>'
        if whole:
            for f,t,k in _LEG:
                if f: o+=f'<path d="M{X(f):.1f} {tp} V{tp+K}" stroke="{M}" opacity=".55" stroke-dasharray="4 4"/>'
                if not dist and X(t)-X(f)>20: o+=f'<path transform="translate({(X(f)+X(t))/2-9:.1f} 0) scale(.75)" d="{SG[_WAY[k]]}" fill="{M}"/>'
        elif not dist:
            for n in (2,4,6):
                t=next(a['s'] for a in N_ if a['m']>=n*1609.344); o+=f'<path d="M{X(t):.1f} {tp} V{tp+K}" stroke="{L}" stroke-dasharray="4 4"/><text x="{X(t):.1f}" y="14" text-anchor="middle">{n} mi</text>'
    pt=' L'.join(f'{X(a):.1f} {Y(z):.1f}' for a,z in v[::3]+[v[-1]]); ex,ey=X(v[-1][0]),Y(v[-1][1])
    o+=f'<path d="M{pt} L{ex:.1f} {tp+K} L{l} {tp+K} Z" fill="{lc}" opacity=".16"/><path d="M{pt}" fill="none" stroke="{lc}" stroke-width="2" stroke-linejoin="round" stroke-linecap="round"/><circle cx="{ex:.1f}" cy="{ey:.1f}" r="5" fill="{lc}" stroke="{S}" stroke-width="2"/>'
    return f'<svg width="{w}" height="{h}" viewBox="0 0 {w} {h}" role="img" aria-label="{"Distance" if dist else "Height"} over time" style="display: block; flex: none"><g font-family="Barlow, sans-serif" font-size="14" font-weight="500" fill="{M}">{o}</g></svg>'
def parts(on,to):
    def chip(n,k,sel,href): return f'<a href="{href}.dc.html" style="box-sizing: border-box; height: 48px; flex: none; border-radius: 24px; padding: 0 14px; display: flex; align-items: center; gap: 6px; text-decoration: none; white-space: nowrap; font: 600 15px Barlow, sans-serif; background: {G if sel else D}; color: {D if sel else T}; border: 1px solid {G if sel else L}">'+(f'<svg width="22" height="22" viewBox="0 0 24 24" aria-hidden="true"><path d="{SG[k]}" fill="{D if sel else T}"/></svg>' if k else '')+f'{n}</a>'
    l=[chip('Whole Trip','',on==0,'ExploreTrip'),chip('On wheels, 40 min','CAR',False,to),chip('In the air, 1 h 50 min','PLANE',False,to)] if on==0 else [chip('Whole Trip','',False,'ExploreTrip'),chip('On foot, 3 h 0 min','WALK',True,'ExploreTripPart')]
    return f'<div style="display: flex; gap: 8px; overflow: hidden; margin-right: -16px">{"".join(l)}</div>'
def strip(): return f'<a href="TripSoFar.dc.html" aria-label="Climb chart. Tap for the big one" style="box-sizing: border-box; height: 64px; border-radius: 18px; background: {S}; color: {T}; text-decoration: none; display: flex; align-items: center; gap: 12px; padding: 4px 12px"><span>{num("6.9 mi",20)}<span style="font-size: 14px">Up 343 ft</span></span>{climb(236,54,False,False,False)}</a>'
B4='min-height: 48px; padding: 0 4px; font-size: 16px; flex: 1'
F['ExploreInvite']=('Explore Invite',top('Quest Invite','Home')+col(num('The Flat Rock',46,G),mut('From Marcus, in your contacts'),g=2)+
 card(line(LOCK,'Secret Spot, about 15 mi away','Marcus says it’s remote'),signs('0.4 mi on gravel, even ground, parking, no toilets, bus not sure, kids OK, no steps, free',sg('WALK','0.4 mi'),sg('GRASS'),sg('PARK'),sg('TOILET','',0),sg('BUS','',2),sg('KIDS'),sg('STAIRS','',0),sg('FREE')),g=12)+
 teamrow('Pick your last team or make one')+
 card(line(CLK,'Open until July 1'),line(CHECK,'No race rules','Stop, turn back or peek at the map any time'),g=12)+
 btn('Add a Safety Contact','SafetyContactTour','line')+bottom(btn('Humbly Accept','WhoSeesExplore'),btn('Vehemently Reject','Home','line')))
F['TeamPick']=('Team, on any quest',top('Team','ExploreInvite')+h2('Last Team')+card(col(num('Midnight Oil',28,G),mut('You, Priya, Sam, Lee'),g=0),btn('Go with Them','TeamOn'),g=10)+
 h2('Recent Teams')+card(row(col(num('The Whitlocks',26),mut('You, Alex, Jo',15),g=0),small('Choose','TeamOn','line')),x='padding: 12px 16px')+
 card(num('New Team',26,G),field('Team name','','nt','Trail mix'),sw('Keep This Team','It stays here for next time',1),btn('Create Team','TeamOn','line'),g=10)+
 bottom(btn('Go Solo','ExploreInvite','dark')))
def who(n,t): return row(p(n),mut(t),x='min-height: 30px')
F['TeamOn']=('Who’s In',top('Team','ExploreLive')+col(num('Midnight Oil',44,G),mut('On The Flat Rock'),g=0)+card(h2('Who’s In'),who('Dana (you)','Going'),who('Priya','Found it'),who('Sam','Going'),who('Lee','No answer yet'),g=6)+
 card(line(CHECK,'It’s on their phones too','Teammates see it the next time they open spotQuest. A text gets them there faster.'),line('<path d="M5 17 V3 H15 L12 7 L15 11 H5"/>','Everyone earns their own point','You don’t have to finish together'),g=14)+
 card(line(LOCK,'What the team sees','Your nickname, which quests you take together, and whether you found the Spot. Never where you are.'),g=14)+
 bottom(btn('Text the Team'),grid(2,btn('QR Code',None,'dark'),btn('Link',None,'dark'),g=8)))
F['ExploreLive']=('Explore',top('The Flat Rock','Home')+mid(azimuth(280))+gauge(15,'MILES',True,'About 15 miles to the Spot')+
 card(h2('Look For'),p('A red barn, a stone wall, a hawk'),g=2,x='padding: 10px 16px')+
 row(btn('Map',None,'dark',B4),btn('Team','TeamOn','dark',B4),btn('Safety','SafetyExplore','dark',B4+'; border: 2px solid '+C),btn('Stop','StopQuest','dark',B4),g=8)+strip()+
 bottom(f'<div style="text-align: center">{mut("Peek at the map any time.",15)}</div>'))
def bars(*a): return ''.join(f'<div style="display: flex; align-items: center; gap: 10px"><span style="width: 62px; color: {M}; font-size: 15px">{n}</span><span style="flex: 1"><span style="display: block; width: {w}%; height: 14px; background: {G}; border-radius: 0 4px 4px 0"></span></span><span style="width: 50px; font-size: 15px">{t}</span></div>' for n,w,t in a)
def tile(a,b): return f'<div style="background: {D}; border-radius: 12px; padding: 6px 12px">{mut(a,15)}{num(b,24)}</div>'
def trip(t,whole=True):
    z=climb(318,150,True,False,whole); d=climb(318,92,True,True,whole)
    k=(tile('Distance',f"{_N[-1]['m']/1609.344:,.0f} mi"),tile('Time','7 h 10 min'),tile('Climbed','645 ft'),tile('Descended','503 ft')) if whole else (tile('Distance',f"{_HIKE[-1]['m']/1609.344:.1f} mi"),tile('Time','3 h 0 min'),tile('Climbed','343 ft'),tile('Descended','341 ft'))
    return card(h2(t),parts(0 if whole else 1,'ExploreTripPart'),grid(2,*k,g=8),mut('Feet above sea level. Dotted lines show where the way you traveled changed.' if whole else 'Feet above sea level, with miles marked',15),z,mut('Miles over time. Pinch either chart to zoom in.',15),d,*([] if whole else [p('Miles Each Hour'),bars(('Hour 1',100,'2.8 mi'),('Hour 2',64,'1.8 mi'),('Hour 3',82,'2.3 mi'))]),g=8,x='padding: 12px 16px')
F['TripSoFar']=('Trip So Far',top('Trip So Far','ExploreLive')+trip('So Far')+mut('Climbed and descended leave out flights. Only on this phone, with no map and no places in it.',15))
F['ExploreTrip']=('Spot Found, the whole trip',top('Spot Found','Home')+col(num('The Flat Rock',40,G),mut('1 point for every finish. You have 10.'),g=0)+trip('Your Trip')+bottom(btn('Delete This Chart',None,'line','min-height: 48px; font-size: 16px')))
F['ExploreTripPart']=('Spot Found, one part',top('Spot Found','Home')+trip('Your Trip',False)+mut('Every part of the trip can be seen at its own scale.',15))

def fb(k):
    if k in('LargeText','ContactAgreeTour','TourCountdown','ContactViewTour','TextInvite','Feedback','ContactAgree','ContactView','ContactCountdown','ContactEnded','TeamCountdown'): return ''
    lab='Mark for feedback after the drive' if k=='DrivingMode' else 'Beta feedback to the app’s maker'
    return f'<a href="Feedback.dc.html" aria-label="{lab}" style="font: 700 14px Barlow, sans-serif; text-decoration: none; position: absolute; top: 20px; right: 20px; width: 44px; height: 44px; box-sizing: border-box; border-radius: 22px; border: 2px solid {L}; background: {D}; color: {G}; display: flex; align-items: center; justify-content: center">Beta</a>'
def page(t,b): return f'''<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>{t}</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Barlow+Condensed:wght@600;700&family=Barlow:wght@400;500;600&display=swap">
<style>
body{{margin:0}}
{SWING if 'class="nd"' in b or 'class="dg"' in b else ''}
a{{color:@A@}}a:hover{{color:@H@}}
</style>
</helmet>
<div style="position: relative; width: 390px; height: 844px; box-sizing: border-box; padding: 20px; display: flex; flex-direction: column; gap: 14px; background: {D}; color: {T}; font-family: Barlow, sans-serif; font-size: 16px; overflow: hidden">
{b}
</div>
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{{"$preview":{{"width":390,"height":844}}}}'>
class Component extends DCLogic {{
renderVals() {{ return {{}}; }}
}}
</script>
</body>
</html>
'''
def theme(h,suf):
    for k,v in TH[suf].items(): h=h.replace(f'@{k}@',v)
    if suf: h=re.sub(r'href="(\w+)\.dc\.html"',lambda m:f'href="{m[1]}{suf}.dc.html"',h)
    return h
for suf in TH:
    for k,(t,b) in F.items(): open(R+k+suf+'.dc.html','w').write(theme(page(t+(' (light)' if suf else ''),b+fb(k)),suf))
rows=[('1. Join a Race',['TextInvite','RaceDetails','RaceRules','Agreement','WhoSees','Countdown','TeamChoice','Riders','MeetingPoint']),('2. Run the Race',['Main','ClueRules','DriverCheck','DrivingMode','Arrival','Standings','FinalMile','CantGetIn']),('3. Organize a Race',['Home','HomeWatched','QuestType','QuickRace','CreateFinish','CreateRules','YourRules','CreateReward','Entries','RaceDay','ReviewResult','Payouts','SetMeeting','RecordSpot','SpotDetails','SpotAccess']),('4. Public Races',['Discover','Organizer','Profile','Settings','SettingsOn','Privacy']),('5. Change Phones Mid-Race',['ContinueRace','LocationCheck','PhoneReview']),('6. Beta Feedback',['Feedback']),('7. Personal Safety',['SafetyContact','ContactAgree','StrangerInvite','StrangerRace','SafetyMenu','RevealFinish','FinishRevealed','ContactView','ContactCountdown','ContactEnded','TeamCountdown','SafetyExplore','SafetyTour','SafetyContactTour','ContactAgreeTour','ContactViewTour','TourCountdown']),('8. Explore at Your Pace',['CreateExplore','ExploreInvite','TeamPick','TeamOn','ExploreLive','TripSoFar','StopQuest','QuitReason','ExploreArrival','ExploreTrip','ExploreTripPart','DiscoverExplore','BuiltInFamily','LargeText','BuiltInInvite','BuiltIn','WhoSeesExplore']),('9. Tour: Multi-Leg Trips',['DiscoverTours','TripFilters','TripInvite','TripCosts','SeePlaces','PackList','PackByLeg','TripLanguages','Languages','AirLeg','FlightCheck','ArrivalPlan','FlightHint','LegArrival','StopTour','TripRules'])]
S2=['No app yet? The same link goes to the Play Store. After install, spotQuest opens on this race.','The dials behave like a 1940s radio compass. The distance drum slides behind a fixed line, so nobody sees how far it goes. They point near the finish, not at it, and never rest in quite the same place twice. They turn true in the last mile. In Driving Mode, the feedback button drops a marker to fill in after the drive.','The finish must be a spot the organizer recorded in person, so nobody chases a place a person can’t reach. Spots stay private on the organizer’s phone, are ready right away and expire after 6 months. The meeting point is shown to racers in full, with a map, address and directions.','Every race listing shows start date, start time and max duration in the viewer’s time zone. Near me uses the meeting point, plus the straight-line distance from there to the finish, so people can judge the effort. The direction stays secret until the start.','No sign-in to share: the race is tied to one phone. Within 25 miles, or 5% of the starting distance on shorter races, a swap is automatic. Beyond that, the organizer decides case by case.','The feedback button is on every app screen during beta and is removed for release.','Built so a bad organizer can’t use the secret against anyone. Racers can reveal the finish any time. The organizer never sees live locations. The safety contact’s page opens in any phone’s browser.','For friends sharing cool places, and for people exploring alone. No clock, rules or standings. Built-in quests come with the app and explain the place once you arrive. Remote ones say so before anyone accepts. Team works the same on every kind of quest. In Retro and Modern, a button swaps the lamps for the climb chart, and the lamp knob dims both. Light stays inside the dial rings.','Several Spots in a row, each sealed until the one before it is found. On air legs the dials point to an airport that works, so nobody buys a ticket to the wrong country. What to pack, speak and spend is known before accepting. A racer can ask for more detail by leg, which gives more away.']
idx=json.load(open(R+'canvas.json')); idx['boards']={}; idx['order']=[]; idx['notes']={}
idx['pages']=[{'id':'dark','name':'Dark Theme'},{'id':'light','name':'Light Theme'}]
idx['launch']={'view':'canvas','page':'dark'}
for suf,pg in (('','dark'),('Light','light')):
  for n,(t,fs) in enumerate(rows):
    y=n*1224
    idx['notes'][f't{n+1}{suf}']={'x':0,'y':y-240,'text':t,'kind':'title1','maxW':2270,'page':pg}
    idx['notes'][f's{n+1}{suf}']={'x':len(fs)*470,'y':y,'w':300,'text':S2[n],'page':pg}
    for i,f in enumerate(fs):
        idx['boards'][f+suf+'.dc.html']={'x':i*470,'y':y,'w':390,'h':844,'title':f'{n+1}.{i+1} {F[f][0]}','is_interactive':True,'page':pg}
        idx['order'].append(f+suf+'.dc.html')
idx['order'].sort(key=lambda f:f!='Main.dc.html')
json.dump(idx,open(R+'canvas.json','w'),indent=1)
print(json.dumps([{'as':'project/'+f,'path':R+f} for f in sorted(os.listdir(R))]))
