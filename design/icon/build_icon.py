"""Builds every caChing icon file from one drawing. Final design: E6e, checker pattern 4."""
import math, pathlib, sys
OUT = pathlib.Path(__file__).parent
GOLD, INK, WHITE, RED = '#FFC93C', '#18122B', '#F7F3FF', '#C62F1B'
R, W, A0, A1, GAP, COLS, ROWS = 172, 68, -86, -4, 11, 7, 3

def shapes(s=1.0, o=0.0):
    f = lambda x, y: f'{x*s+o:.3f},{y*s+o:.3f}'
    p = lambda r, a: f(256 + r*math.cos(math.radians(a)), 256 + r*math.sin(math.radians(a)))
    def band(r0, r1, a, b):
        big = int(b - a > 180)
        return (f'M{p(r1,a)} A{r1*s:.3f},{r1*s:.3f} 0 {big} 1 {p(r1,b)} '
                f'L{p(r0,b)} A{r0*s:.3f},{r0*s:.3f} 0 {big} 0 {p(r0,a)} Z')
    lo, hi = R - W/2, R + W/2
    ring = band(lo, hi, A1 + GAP, A0 - GAP + 360)
    flag = band(lo, hi, A0, A1)
    d, h = (A1 - A0)/COLS, W/ROWS
    checks = ' '.join(band(lo + j*h, lo + (j+1)*h, A0 + i*d, A0 + (i+1)*d)
                      for i in range(COLS) for j in range(ROWS) if (i + j) % 2 == 0)
    k, n = .84, math.sqrt(.5)
    c = 32*k*n
    pts = [(0,-160), (68,96), (0,54), (-68,96)]
    needle = 'M' + ' L'.join(f(256 - c + k*n*(x - y), 256 + c + k*n*(x + y)) for x, y in pts) + ' Z'
    return ring, flag, checks, needle

def svg(clip='', mono=None):
    ring, flag, checks, needle = shapes()
    if mono:
        bg, fg = mono
        art = f'<rect width="512" height="512" fill="{bg}"/><path d="{ring} {checks} {needle}" fill="{fg}"/>'
    else:
        art = (f'<rect width="512" height="512" fill="{GOLD}"/><path d="{ring}" fill="{INK}"/><path d="{flag}" fill="{WHITE}"/>'
               f'<path d="{checks}" fill="{INK}"/><path d="{needle}" fill="{RED}"/>')
    shape = {'circle': '<circle cx="256" cy="256" r="256"/>', 'squircle': '<rect width="512" height="512" rx="140"/>'}.get(clip)
    if shape: art = f'<clipPath id="c">{shape}</clipPath><g clip-path="url(#c)">{art}</g>'
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="512" height="512">{art}</svg>\n'

def vector(paths):
    body = '\n'.join(f'    <path android:fillColor="{c}" android:pathData="{d}"/>' for d, c in paths)
    return ('<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="108dp" android:height="108dp"\n'
            f'    android:viewportWidth="108" android:viewportHeight="108">\n{body}\n</vector>\n')

def write(name, text):
    f = OUT/name; f.parent.mkdir(parents=True, exist_ok=True); f.write_text(text)

write('svg/caching-icon-square.svg', svg())
write('svg/caching-icon-circle.svg', svg('circle'))
write('svg/caching-icon-rounded.svg', svg('squircle'))
write('svg/caching-icon-one-color.svg', svg('circle', ('#3B2F60', '#E9E2FF')))
# Android shows the middle 72dp of a 108dp canvas
ring, flag, checks, needle = shapes(72/512, 18)
write('res/drawable/ic_launcher_foreground.xml', vector([(ring, INK), (flag, WHITE), (checks, INK), (needle, RED)]))
write('res/drawable/ic_launcher_monochrome.xml', vector([(f'{ring} {checks} {needle}', '#FFFFFFFF')]))
write('res/values/ic_launcher_colors.xml', f'<resources>\n    <color name="ic_launcher_background">{GOLD}</color>\n</resources>\n')
write('res/mipmap-anydpi/ic_launcher.xml', '''<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background"/>
    <foreground android:drawable="@drawable/ic_launcher_foreground"/>
    <monochrome android:drawable="@drawable/ic_launcher_monochrome"/>
</adaptive-icon>
''')
