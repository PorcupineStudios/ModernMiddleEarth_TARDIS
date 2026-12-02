import csv, sys, os
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

src = sys.argv[1]; out = sys.argv[2]
BLUE, AQUA, ORANGE = "#257de0", "#00b894", "#f47230"
TEXT, TEXT2, GRID = "#191919", "#666666", "#e6e6e6"
NAMES = {"forodwaith": "Forodwaith", "angmar": "Angmar", "misty_mountains": "Misty Mountains (cell mean)",
         "lindon": "Lindon (coast)", "shire": "The Shire", "rivendell": "Rivendell", "rohan": "Rohan",
         "gondor": "Gondor", "gorgoroth": "Gorgoroth (Mordor)", "near_harad": "Near Harad",
         "far_harad_jungle": "Far Harad jungle"}
MONTHS = ["Afteryule", "Solmath", "Rethe", "Astron", "Thrimidge", "Forelithe", "Afterlithe", "Wedmath", "Halimath",
          "Winterfilth", "Blotmath", "Foreyule"]
# Shire Reckoning month starts (day from Yule): 2 Yule = day 0, then 30-day months, the 3 Lithe days after Forelithe
starts = [1 + 30 * i for i in range(6)] + [184 + 30 * i for i in range(6)]

rows = list(csv.DictReader(open(os.path.join(src, "climate_year.csv"))))
places = list(dict.fromkeys(r["place"] for r in rows))

def style(ax):
    ax.set_facecolor("white")
    for s in ["top", "right"]:
        ax.spines[s].set_visible(False)
    for s in ["left", "bottom"]:
        ax.spines[s].set_color(GRID)
    ax.tick_params(colors=TEXT2, labelsize=7)
    ax.grid(axis="y", color=GRID, linewidth=0.8)
    ax.set_axisbelow(True)
    ax.set_xticks(starts[::3])
    ax.set_xticklabels([MONTHS[i] for i in range(0, 12, 3)], fontsize=7, color=TEXT2)
    ax.set_xlim(0, 365)

def grid_axes(title):
    n = len(places); cols = 4; rws = (n + cols - 1) // cols
    fig, axes = plt.subplots(rws, cols, figsize=(14, 3.0 * rws), sharex=True)
    fig.patch.set_facecolor("white")
    fig.suptitle(title, x=0.01, ha="left", fontsize=13, color=TEXT, fontweight="bold")
    flat = axes.flatten()
    for ax in flat[n:]:
        ax.axis("off")
    return fig, flat

# 1. temperature: daily mean line, daily low-high band
fig, axes = grid_axes("Temperature through the Shire Reckoning year (C): daily mean, band = daily low to high")
for ax, p in zip(axes, places):
    d = [r for r in rows if r["place"] == p]
    x = [int(r["day"]) + 1 for r in d]
    ax.fill_between(x, [float(r["t_min"]) for r in d], [float(r["t_max"]) for r in d], color=BLUE, alpha=0.18, linewidth=0)
    ax.plot(x, [float(r["t_mean"]) for r in d], color=BLUE, linewidth=2)
    ax.axhline(0, color=TEXT2, linewidth=0.8, linestyle=(0, (3, 3)))
    style(ax)
    ax.set_title(f"{NAMES.get(p, p)}  ({float(d[0]['latitude']):.0f} N)", fontsize=9, color=TEXT, loc="left")
fig.tight_layout(rect=(0, 0, 1, 0.96))
fig.savefig(os.path.join(out, "climate_temperature.png"), dpi=130)

# 2. precipitation: rain and snow per sampled day, stacked
fig, axes = grid_axes("Precipitation on each sampled day (mm of water): rain and snow")
for i, (ax, p) in enumerate(zip(axes, places)):
    d = [r for r in rows if r["place"] == p]
    x = [int(r["day"]) + 1 for r in d]
    rain = [float(r["rain_mm"]) for r in d]
    snow = [float(r["snow_mm"]) for r in d]
    ax.bar(x, rain, width=11, color=BLUE, edgecolor="white", linewidth=1, label="rain")
    ax.bar(x, snow, width=11, bottom=rain, color=AQUA, edgecolor="white", linewidth=1, label="snow")
    style(ax)
    ax.set_title(NAMES.get(p, p), fontsize=9, color=TEXT, loc="left")
    if i == 0:
        ax.legend(fontsize=7, frameon=False, loc="upper center", ncol=2, labelcolor=TEXT)
fig.tight_layout(rect=(0, 0, 1, 0.96))
fig.savefig(os.path.join(out, "climate_precipitation.png"), dpi=130)

# 3. a low passing the Shire: temperature, rain, wind direction, stacked panels on one time axis
f = list(csv.DictReader(open(os.path.join(src, "front_passage.csv"))))
h = [float(r["hour"]) for r in f]
fig, axs = plt.subplots(4, 1, figsize=(10, 9), sharex=True)
fig.patch.set_facecolor("white")
fig.suptitle("A low passing the Shire in late autumn (model hours)", x=0.01, ha="left", fontsize=13, color=TEXT,
             fontweight="bold")
series = [("Temperature (C)", [float(r["t"]) for r in f], BLUE, "line"),
          ("Rain (mm/h)", [float(r["rain_mmh"]) for r in f], BLUE, "bar"),
          ("Wind from (degrees; 90 east, 180 south, 270 west)", [float(r["wind_from"]) for r in f], BLUE, "dot")]
for ax, (title, ys, col, kind) in zip(axs, series):
    if kind == "line":
        ax.plot(h, ys, color=col, linewidth=2)
    elif kind == "bar":
        ax.bar(h, ys, width=0.09, color=col)
    else:
        ax.scatter(h, ys, s=8, color=col)
        ax.set_yticks([0, 90, 180, 270, 360])
    ax.set_title(title, fontsize=9, color=TEXT, loc="left")
for ax in axs:
    for s in ["top", "right"]:
        ax.spines[s].set_visible(False)
    for s in ["left", "bottom"]:
        ax.spines[s].set_color(GRID)
    ax.tick_params(colors=TEXT2, labelsize=8)
    ax.grid(axis="y", color=GRID, linewidth=0.8)
    ax.set_axisbelow(True)
# where the low is: east and north of the Shire (km), broken where the nearest low changes
ex = [float(r["low_dx_km"]) if r["low_dx_km"] != "NaN" else float("nan") for r in f]
no = [-float(r["low_dz_km"]) if r["low_dz_km"] != "NaN" else float("nan") for r in f]
for k in range(1, len(ex)):
    if abs(ex[k] - ex[k - 1]) > 150:
        ex[k:] = [float("nan")] * (len(ex) - k)
        no[k:] = [float("nan")] * (len(no) - k)
        break
ax = axs[3]
ax.plot(h, ex, color=BLUE, linewidth=2)
ax.plot(h, no, color=AQUA, linewidth=2)
ax.axhline(0, color=TEXT2, linewidth=0.8, linestyle="--")
ax.set_title("Where the low's centre is (km from the Shire)", fontsize=9, color=TEXT, loc="left")
lx = max(k for k in range(len(ex)) if ex[k] == ex[k])
ax.annotate("east", (h[lx], ex[lx]), xytext=(4, 0), textcoords="offset points", fontsize=8, color=TEXT, va="center")
ax.annotate("north", (h[lx], no[lx]), xytext=(4, 0), textcoords="offset points", fontsize=8, color=TEXT, va="center")
for k in range(1, len(ex)):
    if ex[k - 1] < 0 <= ex[k]:
        for a in axs:
            a.axvline(h[k], color=TEXT2, linewidth=0.8, linestyle=":")
        axs[0].annotate("low due north", (h[k], 1), xycoords=("data", "axes fraction"), xytext=(3, -10),
                        textcoords="offset points", fontsize=8, color=TEXT2)
axs[-1].set_xlabel("hours after the low was put in, 30,000 blocks west of the Shire", fontsize=8, color=TEXT2)
fig.tight_layout(rect=(0, 0, 1, 0.97))
fig.savefig(os.path.join(out, "front_passage.png"), dpi=130)
print("ok")
