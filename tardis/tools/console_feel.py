"""Measure console panels (docs/plans/console-feel.md): ours (Create stations) vs the 1.7.10 TARDIS Mod console.

The 1.7.10 numbers need its ConsoleTileEntity source at /tmp/dec/cte.java (hit boxes per side)."""
import json, math, os, re, sys, statistics as st
sys.argv = ['x']; sys.path.insert(0, '/home/user/ModernMiddleEarth_TARDIS/tardis/tools')
import console_stations as cs

def rects_ours():
    panels = {}
    for sid in cs.STATIONS:
        d = json.load(open(os.path.join(cs.SDIR, sid + '.json')))
        shown = set(d['tiers'][0]['controls']) if d.get('tiers') else set(d['sockets'])
        out = []
        for name, s in d['sockets'].items():
            if name not in shown: continue
            w, dd = cs.footprint(s['kind'])
            out.append(dict(name=name, kind=s['kind'], u=s['u'], v=s['v'], w=w*s['scale'], d=dd*s['scale']))
        panels[sid] = out
    # trapezoid: outer width 2*1.8*tan30, inner 2*0.55*tan30, depth 1.294
    area = (2*1.8 + 2*0.55) * math.tan(math.radians(30)) / 2 * 1.2941 * 2 / 2
    return panels, area

KIND_OLD = {}
def rects_old():
    src = open('/tmp/dec/cte.java').read()
    panels = {}
    for m in re.finditer(r'within\((\d), ([\d.]+), ([\d.]+), ([\d.]+), ([\d.]+)\)\)[^\n]*\n\s*(?:\{[^}]*?return|return) ([^;]+);', src):
        side, z0, y0, z1, y1, ret = m.groups()
        if m.group(0).lstrip().startswith('//'): continue
        z0, y0, z1, y1 = map(float, (z0, y0, z1, y1))
        panels.setdefault('side ' + side, []).append(dict(name=ret.strip()[:12], kind='?', u=(z0+z1)/2-1.5, v=(y0+y1)/2,
                                                        w=z1-z0, d=y1-y0))
    area = (3 + 1) / 2 * 1.0   # 3-wide outer edge, ~1 inner, ~1 deep
    return panels, area

def metrics(controls, area):
    n = len(controls)
    areas = [c['w']*c['d'] for c in controls]
    cover = sum(areas) / area
    big, small = max(areas), min(areas)
    # size classes: areas within 30% of each other are one class
    cls = []
    for a in sorted(areas):
        if not cls or a > cls[-1] * 1.3: cls.append(a)
    # nearest neighbour edge gap / control size
    gaps, nnd = [], []
    for i, a in enumerate(controls):
        best = 9
        for j, b in enumerate(controls):
            if i == j: continue
            dx = max(0, abs(a['u']-b['u']) - (a['w']+b['w'])/2)
            dy = max(0, abs(a['v']-b['v']) - (a['d']+b['d'])/2)
            best = min(best, math.hypot(dx, dy))
        gaps.append(best)
    cv = st.pstdev(gaps)/st.mean(gaps) if n > 1 and st.mean(gaps) > 0 else 0
    # rows: controls sharing a centre line (within 0.03 blocks)
    vs = sorted(c['v'] for c in controls)
    rows = 1 + sum(1 for a, b in zip(vs, vs[1:]) if b - a > 0.03)
    in_row = 1 - rows / n if n else 0
    # mirror symmetry: a control of the same size at -u, same v
    mir = sum(1 for a in controls if any(abs(a['u']+b['u']) < 0.03 and abs(a['v']-b['v']) < 0.03
                                         and abs(a['w']*a['d'] - b['w']*b['d']) < 0.2*a['w']*a['d'] for b in controls))
    # biggest centred in a row of equals
    kinds = len(set(c['kind'] for c in controls))
    return dict(n=n, cover=cover, ratio=big/small, classes=len(cls), gap=st.mean(gaps), gap_cv=cv,
                rows=rows, aligned=in_row, mirror=mir/n, big=big, small=small, kinds=kinds,
                min_side=min(min(c['w'], c['d']) for c in controls))

def angle(size, dist=2.2):
    return math.degrees(2*math.atan(size/2/dist))

for label, (panels, area) in (('OURS (Create)', rects_ours()), ('1.7.10 TARDIS Mod', rects_old())):
    print(f'== {label}: panel area {area:.2f} block^2')
    tot = []
    for pid, cs_ in panels.items():
        m = metrics(cs_, area); tot.append(m)
        print(f"{pid:10} n={m['n']:2} cover={m['cover']*100:4.0f}% big/small={m['ratio']:5.1f} classes={m['classes']} "
              f"gap={m['gap']*16:4.1f}px gapCV={m['gap_cv']:.2f} rows={m['rows']} inRow={m['aligned']*100:3.0f}% "
              f"mirror={m['mirror']*100:3.0f}% minSide={m['min_side']*16:4.1f}px ({angle(m['min_side']):.1f} deg)")
    keys = ['n', 'cover', 'ratio', 'classes', 'gap', 'gap_cv', 'aligned', 'mirror', 'min_side']
    print('MEAN', {k: round(st.mean(t[k] for t in tot), 3) for k in keys})
    print('TOTAL controls', sum(t['n'] for t in tot))
