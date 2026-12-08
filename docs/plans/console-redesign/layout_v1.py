"""Draws the proposed console layout (top-down) as SVG/HTML."""
import math, sys

R, r = 330, 95                     # outer corner radius, inner (rotor) radius
AO, AI = R * math.cos(math.pi / 6), r * math.cos(math.pi / 6)
T30 = math.tan(math.pi / 6)

STATIONS = {  # panel: (name, subtitle, colour)
    0: ("OUTSIDE", "doors, facing, phase, thrusters, yoke", "#c98b4a"),
    1: ("WHERE: X", "east / west", "#4f9fd6"),
    2: ("WHERE: Z + Y", "north / south, height", "#4f9fd6"),
    3: ("GO", "flight", "#d65a4f"),
    4: ("WHEN", "dimension and time", "#9b7be0"),
    5: ("SHIP", "memory, rooms, health", "#5fb37a"),
}

# (panel, u -1..1 across, v 0 rim..1 rotor, kind, label)
C = [
    # OUTSIDE
    (0, 0.0, 0.07, "hero", "Door"), (0, -0.62, 0.36, "dial", "Facing"), (0, -0.22, 0.36, "switch", "Phase key"),
    (0, 0.18, 0.36, "lever", "Phase"), (0, 0.58, 0.36, "switch", "Thrusters"), (0, 0.0, 0.58, "lever", "Yoke"),
    (0, 0.0, 0.78, "lamps", "exterior lamps"),
    # X
    (1, 0.0, 0.07, "hero", "2 Regulate"),
    (1, -0.78, 0.34, "wheel", "x4^"), (1, -0.42, 0.34, "lever", "X1"), (1, -0.14, 0.34, "lever", "X2"),
    (1, 0.14, 0.34, "lever", "X3"), (1, 0.42, 0.34, "lever", "X4"), (1, 0.78, 0.34, "wheel", "x2^"),
    (1, 0.0, 0.6, "lever", "X5 (big)"), (1, 0.0, 0.78, "screen", "X total"),
    # Z + Y
    (2, 0.0, 0.07, "hero", "Target screen"),
    (2, -0.78, 0.30, "wheel", "x4^"), (2, -0.42, 0.30, "lever", "Z1"), (2, -0.14, 0.30, "lever", "Z2"),
    (2, 0.14, 0.30, "lever", "Z3"), (2, 0.42, 0.30, "lever", "Z4"), (2, 0.78, 0.30, "wheel", "x2^"),
    (2, -0.42, 0.52, "lever", "Z5 (big)"), (2, 0.05, 0.52, "dial", "Y digits"), (2, 0.5, 0.52, "switch", "Land"),
    (2, 0.0, 0.70, "switch", "Relative"), (2, 0.0, 0.84, "screen", "Z / Y total"),
    # GO
    (3, 0.0, 0.07, "hero", "3 Dematerialise"),
    (3, -0.6, 0.34, "lever", "Handbrake"), (3, -0.2, 0.34, "lever", "Throttle"),
    (3, 0.2, 0.34, "button", "Random"), (3, 0.6, 0.34, "button", "Fast return"),
    (3, 0.0, 0.58, "switch", "Stabilisers"), (3, 0.0, 0.78, "lamps", "launch lamps"),
    # WHEN
    (4, 0.0, 0.07, "hero", "Dimension dial"),
    (4, -0.56, 0.34, "dial", "Time 1"), (4, -0.2, 0.34, "dial", "Time 2"), (4, 0.16, 0.34, "dial", "Time 3"),
    (4, 0.56, 0.34, "dial", "Unit"), (4, -0.4, 0.56, "switch", "Ago/from"), (4, 0.4, 0.56, "button", "Telepathic"),
    (4, 0.0, 0.8, "screen", "target time"),
    # SHIP
    (5, 0.0, 0.07, "hero", "1 Prime"),
    (5, -0.5, 0.3, "grid", "Memory bank"), (5, -0.42, 0.56, "switch", "Save / load"),
    (5, 0.3, 0.3, "button", "Room &lt;"), (5, 0.68, 0.3, "button", "Room &gt;"), (5, 0.5, 0.5, "button", "Build"),
    (5, 0.05, 0.53, "button", "Delete"),
    (5, -0.55, 0.76, "gauge", "Charge"), (5, 0.0, 0.76, "gauge", "Health"), (5, 0.55, 0.76, "gauge", "Rooms"),
]

def ang(k):
    return math.radians(90 - 60 * k)

def pt(k, u, v):
    a = ang(k)
    n, t = (math.cos(a), math.sin(a)), (-math.sin(a), math.cos(a))
    d = AO + (AI - AO) * v
    hw = d * T30
    return n[0] * d + u * hw * t[0], n[1] * d + u * hw * t[1]

def poly(points, **kw):
    attrs = " ".join(f'{k.replace("_", "-")}="{v}"' for k, v in kw.items())
    return f'<polygon points="{" ".join(f"{x:.1f},{y:.1f}" for x, y in points)}" {attrs}/>'

def panel_rot(k):
    a = (-60 * k) % 360
    return (a + 180) % 360 if 90 < a < 270 else a

def control(k, u, v, kind, label, colour):
    x, y = pt(k, u, v)
    rot = panel_rot(k)
    g = [f'<g transform="translate({x:.1f},{y:.1f}) rotate({rot})">']
    ink = "#f3ead8"
    if kind == "hero":
        g.append(f'<rect x="-46" y="-13" width="92" height="26" rx="13" fill="{colour}" stroke="#fff" stroke-width="2.5"/>')
        g.append(f'<text y="5" text-anchor="middle" font-size="12.5" font-weight="700" fill="#111">{label}</text>')
        g.append("</g>")
        return "".join(g)
    if kind == "lever":
        g.append(f'<rect x="-4" y="-15" width="8" height="22" rx="2" fill="#2a2a30" stroke="{ink}" stroke-width="1.5"/>'
                 f'<circle cy="-15" r="6" fill="{colour}" stroke="{ink}" stroke-width="1.5"/>')
    elif kind == "wheel":
        g.append(f'<circle r="12" fill="none" stroke="{colour}" stroke-width="4"/>'
                 f'<path d="M-12 0H12M0 -12V12" stroke="{colour}" stroke-width="2"/>')
    elif kind == "button":
        g.append(f'<circle r="8" fill="{colour}" stroke="{ink}" stroke-width="1.5"/>')
    elif kind == "switch":
        g.append(f'<rect x="-8" y="-8" width="16" height="16" rx="2" fill="#2a2a30" stroke="{colour}" stroke-width="2.5"/>'
                 f'<rect x="-3" y="-12" width="6" height="10" fill="{colour}"/>')
    elif kind == "dial":
        g.append(f'<circle r="11" fill="#2a2a30" stroke="{colour}" stroke-width="2.5"/>'
                 f'<path d="M0 0L6 -8" stroke="{ink}" stroke-width="2.5"/>')
    elif kind == "screen":
        g.append(f'<rect x="-34" y="-9" width="68" height="18" rx="2" fill="#0e2433" stroke="{colour}" stroke-width="2"/>')
    elif kind == "lamps":
        for i in range(5):
            g.append(f'<circle cx="{-24 + 12 * i}" r="4" fill="{colour}" opacity="{0.35 + 0.13 * i:.2f}"/>')
    elif kind == "gauge":
        g.append(f'<path d="M-11 4A11 11 0 0 1 11 4Z" fill="#2a2a30" stroke="{colour}" stroke-width="2"/>'
                 f'<path d="M0 4L5 -6" stroke="{ink}" stroke-width="2"/>')
    elif kind == "grid":
        for i in range(4):
            for j in range(5):
                g.append(f'<rect x="{-25 + 10 * j}" y="{-17 + 9 * i}" width="7" height="6" fill="{colour}" opacity=".85"/>')
    off = {"grid": 30, "screen": 21, "lamps": 16}.get(kind, 25)
    if kind in ("screen",):
        g.append(f'<text y="4" text-anchor="middle" font-size="10" fill="{ink}">{label}</text>')
    else:
        g.append(f'<text y="{off}" text-anchor="middle" font-size="10" fill="{ink}">{label}</text>')
    g.append("</g>")
    return "".join(g)

def svg():
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="-420 -400 840 820" width="840" height="820" '
           f'font-family="Segoe UI, Helvetica, Arial, sans-serif">']
    out.append('<rect x="-420" y="-400" width="840" height="820" fill="#17171c"/>')
    for k, (name, sub, col) in STATIONS.items():
        quad = [pt(k, -1, 0), pt(k, 1, 0), pt(k, 1, 1), pt(k, -1, 1)]
        out.append(poly(quad, fill="#3a3733", stroke="#77706a", stroke_width=2))
        band = [pt(k, -1, 0), pt(k, 1, 0), pt(k, 1, 0.16), pt(k, -1, 0.16)]
        out.append(poly(band, fill=col, opacity=0.22))
        top = [pt(k, -1, 0.68), pt(k, 1, 0.68), pt(k, 1, 1), pt(k, -1, 1)]
        out.append(poly(top, fill="#000", opacity=0.22))
        # station name outside the rim
        a = ang(k)
        lx, ly = math.cos(a) * (AO + 40), math.sin(a) * (AO + 40)
        rot = panel_rot(k)
        out.append(f'<g transform="translate({lx:.1f},{ly:.1f}) rotate({rot})">'
                   f'<text text-anchor="middle" font-size="17" font-weight="700" fill="{col}">{name}</text>'
                   f'<text y="15" text-anchor="middle" font-size="11" fill="#bdb5a8">{sub}</text></g>')
    # rotor
    hexr = [(r * math.cos(math.radians(60 * i + 30)), r * math.sin(math.radians(60 * i + 30))) for i in range(6)]
    out.append(poly(hexr, fill="#1d3b4a", stroke="#7fc8e8", stroke_width=2))
    out.append('<text y="-4" text-anchor="middle" font-size="13" fill="#bfe6f5">time rotor</text>')
    out.append('<text y="12" text-anchor="middle" font-size="10" fill="#8fb8c8">monitor turns to you</text>')
    # launch path arrows (rim, outside the console)
    def rim(k):
        a = ang(k); d = AO + 12
        return math.cos(a) * d, math.sin(a) * d
    for k1, k2 in ((5, 1), (1, 3)):
        (x1, y1), (x2, y2) = rim(k1), rim(k2)
        out.append(f'<path d="M{x1:.0f} {y1:.0f}" />')
    for k, (name, sub, col) in STATIONS.items():
        for c in C:
            if c[0] == k:
                out.append(control(*c, col))
    # door
    out.append('<rect x="-40" y="372" width="80" height="12" fill="#c98b4a"/>'
               '<text y="400" text-anchor="middle" font-size="12" fill="#c98b4a">main door</text>')
    out.append('<text x="-410" y="-378" font-size="16" font-weight="700" fill="#f3ead8">Proposed console layout, from above</text>')
    out.append('<text x="-410" y="-360" font-size="11" fill="#bdb5a8">Each panel: one big rim control (coloured band), '
               'a working row, and its own readout by the rotor (dark band).</text>')
    out.append('<text x="-410" y="-345" font-size="11" fill="#bdb5a8">Take-off: 1 Prime, 2 Regulate, 3 Dematerialise, '
               'on every other corner of the rim. The next one lights up.</text>')
    out.append("</svg>")
    return "\n".join(out)

HEAD = "<!doctype html><html><body style=\"margin:0;background:#17171c\">"

if __name__ == "__main__":
    open(sys.argv[1], "w").write(HEAD + svg() + "</body></html>")
