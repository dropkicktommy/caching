"""Builds the animated opening icon from the final icon drawing. Timings are in design/README.md."""
import math, pathlib, sys
ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT/'design/icon')); sys.dont_write_bytecode = True
import build_icon as I
S, O, MS = 72/512, 18, 900
_, _, _, needle = I.shapes(S, O)
pt = lambda r, a: f'{(256+r*math.cos(math.radians(a)))*S+O:.3f},{(256+r*math.sin(math.radians(a)))*S+O:.3f}'
seg = lambda r, a, b: f'M{pt(r,a)} A{r*S:.3f},{r*S:.3f} 0 {int(b-a>180)} 1 {pt(r,b)}'
def band(r0, r1, a, b): return f'M{pt(r1,a)} A{r1*S:.3f},{r1*S:.3f} 0 0 1 {pt(r1,b)} L{pt(r0,b)} A{r0*S:.3f},{r0*S:.3f} 0 0 0 {pt(r0,a)} Z'
paths = [f'<path android:fillColor="{I.GOLD}" android:pathData="M18,54 a36,36 0 1 1 72,0 a36,36 0 1 1 -72,0 Z"/>',
         f'<path android:name="ring" android:strokeColor="{I.INK}" android:strokeWidth="{68*S:.3f}" android:pathData="{seg(172,7,263)}"/>']
half = I.LEG_W/2
c0 = math.cos(math.radians(I.LEG))
def bar(r0, r1, w): return 'M' + ' L'.join(f'{(256+(r*c0-o*c0))*S+O:.3f},{(256+(r*c0+o*c0))*S+O:.3f}' for r, o in ((r0,-w),(r1,-w),(r1,w),(r0,w))) + ' Z'
paths += [f'<path android:name="gap" android:fillColor="{I.GOLD}" android:pathData="{bar(104, 214, half+I.LEG_GAP)}"/>',
          f'<path android:name="leg" android:fillColor="{I.INK}" android:pathData="{bar(I.LEG_IN, I.LEG_OUT, half)}"/>']
targets = []
def target(name, prop, frames, curve='linear'):
    k = ''.join(f'<keyframe android:fraction="{t/MS:.4f}" android:value="{v}"/>' for t, v in frames)
    targets.append(f'''    <target android:name="{name}"><aapt:attr name="android:animation">
        <objectAnimator android:duration="{MS}" android:interpolator="@android:interpolator/linear">
            <propertyValuesHolder android:propertyName="{prop}" android:valueType="floatType">{k}</propertyValuesHolder>
        </objectAnimator></aapt:attr></target>''')
ease = lambda t: 3*t*t - 2*t*t*t
def eased(t0, t1, v0, v1, n=10): return [(t0+(t1-t0)*i/n, round(v0+(v1-v0)*ease(i/n), 3)) for i in range(n+1)]
target('ring', 'trimPathEnd', eased(0, 520, 0, 1) + [(MS, 1)])
target('needle', 'rotation', eased(0, 600, -290, 16) + eased(600, 760, 16, -7, 4)[1:] + eased(760, 900, -7, 0, 4)[1:])
for name in ('gap', 'leg'): target(name, 'fillAlpha', [(0, 0), (440, 0), (520, 1), (MS, 1)])
d, h = 82/7, 68/3
for i in range(7):
    a = -86 + i*d; on = 470 + i*45; frames = [(0, 0), (on, 0), (on+45, 1), (MS, 1)]
    paths.append(f'<path android:name="w{i}" android:fillColor="{I.WHITE}" android:pathData="{band(138,206,a,a+d)}"/>')
    paths.append(f'<path android:name="k{i}" android:fillColor="{I.INK}" android:pathData="{" ".join(band(138+j*h,138+(j+1)*h,a,a+d) for j in range(3) if (i+j)%2==0)}"/>')
    target(f'w{i}', 'fillAlpha', frames); target(f'k{i}', 'fillAlpha', frames)
body = '\n        '.join(paths)
(ROOT/'app/src/main/res/drawable/splash.xml').write_text(f'''<animated-vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt">
    <aapt:attr name="android:drawable"><vector android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
        {body}
        <group android:name="needle" android:pivotX="54" android:pivotY="54"><path android:fillColor="{I.RED}" android:pathData="{needle}"/></group>
    </vector></aapt:attr>
''' + '\n'.join(targets) + '\n</animated-vector>\n')
