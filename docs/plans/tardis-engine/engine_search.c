// Looks for the best engine layouts by simulated annealing, to see whether one repeating pattern always wins.
// Build: gcc -O3 -o engine_search engine_search.c -lm
// Run:   ./engine_search kit|flow power|fuel WIDTH HEIGHT DEPTH SECONDS SEED [TILE_WIDTH TILE_HEIGHT]
// kit  = the rules in tardis-engine.md. flow = the trial rules in tardis-engine-review.md.
// With a tile size, one tile is repeated over the whole room and only the tile is searched.
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

enum { AIR, CORE, SPINE, CELL, SURGE, STEADY, RECYCLER, FIN, DUCT, KINDS };
static const char SYMBOLS[] = ".O=CSTRF#";
#define MAX_BLOCKS 1200
#define SIDES 6

// Trial rules: most power one spine carries, most heat one duct carries, share left when a recycler sits on the duct,
// share of recycled heat that returns as Artron, and heat one open air block takes.
static const double SPINE_CAP = 40, DUCT_CAP = 26, RECYCLER_FLOW = 0.6, RECYCLED = 0.5, AIR_CAP = 3, FIN_CAP = 4;

typedef struct { double power, artron, heat, cooling; int blocks; } Stats;

static int flow, wantFuel, width, height, depth, total;
static int next[MAX_BLOCKS][SIDES];
static unsigned long long state;

static unsigned roll(void) { state ^= state << 13; state ^= state >> 7; state ^= state << 17; return state >> 11; }
static double chance(void) { return (roll() & 0xffffff) / 16777216.0; }

// Follows blocks of one kind outward from those already queued. parent[] leads back to the start.
static int spread(const char *g, int kind, int *queue, int n, int *parent, char *seen) {
    for (int i = 0; i < n; i++)
        for (int k = 0; k < SIDES; k++) {
            int o = next[queue[i]][k];
            if (o >= 0 && g[o] == kind && !seen[o]) { seen[o] = 1; parent[o] = queue[i]; queue[n++] = o; }
        }
    return n;
}

// Each cell's heat follows its duct to a vent on the outer wall (y = 0); fins only cool the cell they touch.
static void coolByFlow(const char *g, const char *working, double *left, Stats *s) {
    static int queue[MAX_BLOCKS], parent[MAX_BLOCKS];
    static char vented[MAX_BLOCKS], recycles[MAX_BLOCKS], used[MAX_BLOCKS];
    static double room[MAX_BLOCKS], air[MAX_BLOCKS];
    memset(vented, 0, total); memset(recycles, 0, total); memset(used, 0, total);
    int n = 0;
    for (int i = 0; i < total; i++)
        if (g[i] == DUCT && (i / width) % height == 0) { queue[n++] = i; vented[i] = 1; parent[i] = -1; }
    n = spread(g, DUCT, queue, n, parent, vented);
    for (int i = 0; i < n; i++) {
        int p = queue[i];
        room[p] = DUCT_CAP;
        for (int k = 0; k < SIDES && !recycles[p]; k++) {
            int o = next[p][k];
            if (o >= 0 && g[o] == RECYCLER && !used[o]) { used[o] = recycles[p] = 1; room[p] *= RECYCLER_FLOW; }
        }
    }
    for (int p = 0; p < total; p++)
        for (int k = 0; k < SIDES && working[p] && g[p] == CELL && left[p] > 0; k++) {
            int o = next[p][k], recycled = 0;
            if (o < 0 || g[o] != DUCT || !vented[o]) continue;
            double moved = left[p];
            for (int d = o; d >= 0; d = parent[d]) { moved = fmin(moved, room[d]); recycled |= recycles[d]; }
            for (int d = o; d >= 0; d = parent[d]) room[d] -= moved;
            left[p] -= moved; s->cooling += moved;
            if (recycled) s->artron -= moved * RECYCLED;
        }
    s->artron = fmax(s->artron, 1);
    for (int i = 0; i < total; i++) air[i] = g[i] == AIR ? AIR_CAP : 0;
    for (int p = 0; p < total; p++) {
        double spare = g[p] == FIN ? FIN_CAP : 0;
        for (int k = 0; k < SIDES && spare > 0; k++) {
            int o = next[p][k];
            if (o < 0 || g[o] != CELL || !working[o]) continue;
            for (int j = 0; j < SIDES; j++) {
                int a = next[p][j];
                if (a < 0) continue;
                double moved = fmin(fmin(air[a], spare), left[o]);
                air[a] -= moved; spare -= moved; left[o] -= moved; s->cooling += moved;
            }
        }
    }
}

// Kit rules: a fin works if it touches anything working, or another working fin, and has one open side.
static void coolByCount(const char *g, const char *working, Stats *s) {
    static int queue[MAX_BLOCKS], parent[MAX_BLOCKS];
    static char cooled[MAX_BLOCKS];
    memset(cooled, 0, total);
    int n = 0;
    for (int p = 0; p < total; p++)
        for (int k = 0; k < SIDES && g[p] == FIN && !cooled[p]; k++)
            if (next[p][k] >= 0 && working[next[p][k]]) { cooled[p] = 1; queue[n++] = p; }
    n = spread(g, FIN, queue, n, parent, cooled);
    for (int i = 0; i < n; i++)
        for (int k = 0; k < SIDES; k++)
            if (next[queue[i]][k] >= 0 && g[next[queue[i]][k]] == AIR) { s->cooling += FIN_CAP; break; }
}

static Stats measure(const char *g) {
    static int queue[MAX_BLOCKS], parent[MAX_BLOCKS];
    static char spine[MAX_BLOCKS], working[MAX_BLOCKS];
    static double load[MAX_BLOCKS], left[MAX_BLOCKS];
    Stats s = {0};
    int n = 0;
    memset(spine, 0, total);
    for (int i = 0; i < total; i++) {
        load[i] = left[i] = 0;
        s.blocks += g[i] != AIR;
        if (g[i] == CORE) { queue[n++] = i; spine[i] = 1; parent[i] = -1; }
    }
    n = spread(g, SPINE, queue, n, parent, spine);
    memcpy(working, spine, total);
    for (int p = 0; p < total; p++) {
        if (g[p] != CELL) continue;
        int on = -1, surge = 0, steady = 0, recycler = -1;
        for (int k = 0; k < SIDES; k++) {
            int o = next[p][k];
            if (o < 0) continue;
            if (spine[o] && (on < 0 || load[o] < load[on])) on = o;
            surge += g[o] == SURGE; steady += g[o] == STEADY;
            if (g[o] == RECYCLER) recycler = o;
        }
        if (on < 0) continue;
        surge = surge > 2 ? 2 : surge;
        steady = steady > 2 - surge ? 2 - surge : steady;
        working[p] = 1;
        for (int k = 0, a = surge, b = steady; k < SIDES; k++) {
            int o = next[p][k];
            if (o >= 0 && ((g[o] == SURGE && a-- > 0) || (g[o] == STEADY && b-- > 0))) working[o] = 1;
        }
        double artron = 2 + 12 * surge + 3 * steady;
        if (!flow && recycler >= 0) { artron *= 0.75; working[recycler] = 1; }
        load[on] += 2 + 8 * surge + 4 * steady;
        left[p] = 1 + 6 * surge + 2 * steady;
        s.artron += artron; s.heat += left[p];
    }
    for (int i = n - 1; i > 0; i--) load[parent[queue[i]]] += flow ? fmin(load[queue[i]], SPINE_CAP) : load[queue[i]];
    s.power = n ? load[queue[0]] : 0;
    if (flow) coolByFlow(g, working, left, &s); else coolByCount(g, working, &s);
    return s;
}

// Overheating is penalised; "fuel" asks for the most power per Artron from an engine of a useful size.
static double score(Stats s) {
    double over = fmax(0, s.heat - s.cooling), least = total * 0.45;
    if (!wantFuel) return s.power - 1.5 * over - 0.01 * s.blocks;
    double perArtron = s.artron > 0 ? s.power / s.artron : 0;
    return 100 * perArtron * fmin(1, s.power / least) - 3 * over - 3 * fmax(0, least - s.power) - 0.01 * s.blocks;
}

int main(int argc, char **argv) {
    if (argc != 8 && argc != 10) { fputs("see the top of this file for the arguments\n", stderr); return 1; }
    flow = argv[1][0] == 'f'; wantFuel = argv[2][0] == 'f';
    width = atoi(argv[3]); height = atoi(argv[4]); depth = atoi(argv[5]);
    double seconds = atof(argv[6]);
    state = atoi(argv[7]) * 7919ULL + 12345;
    int tiled = argc == 10, tw = tiled ? atoi(argv[8]) : width, th = tiled ? atoi(argv[9]) : height;
    total = width * height * depth;
    if (total < 1 || total > MAX_BLOCKS || tw < 1 || tw > width || th < 1 || th > height) return 1;
    for (int i = 0; i < total; i++) {
        int x = i % width, y = i / width % height, z = i / (width * height);
        next[i][0] = x + 1 < width ? i + 1 : -1;           next[i][1] = x ? i - 1 : -1;
        next[i][2] = y + 1 < height ? i + width : -1;      next[i][3] = y ? i - width : -1;
        next[i][4] = z + 1 < depth ? i + width * height : -1; next[i][5] = z ? i - width * height : -1;
    }
    static char tile[MAX_BLOCKS], room[MAX_BLOCKS], best[MAX_BLOCKS];
    static int source[MAX_BLOCKS];
    int core = (depth / 2 * height + height / 2) * width + width / 2;
    int cells = tiled ? tw * th : total, kinds = flow ? KINDS : DUCT, rounds = tiled ? 6 : 2;
    for (int i = 0; i < total; i++) source[i] = tiled ? i / width % height % th * tw + i % width % tw : i;
    double top = -1e9;
    for (int r = 0; r < rounds; r++) {
        for (int i = 0; i < cells; i++) { tile[i] = chance() < 0.7 ? AIR : roll() % kinds; if (tile[i] == CORE) tile[i] = SPINE; }
        double now = -1e9, done = 0;
        clock_t start = clock();
        for (long step = 0; ; step++) {
            if (!(step & 255) && (done = (clock() - start) / (seconds / rounds * CLOCKS_PER_SEC)) >= 1) break;
            double heat = (wantFuel ? 6 : 8) * pow(0.01, done);
            int i = roll() % cells, j = i;
            char a = tile[i];
            if (chance() < 0.35) {
                j = roll() % cells;
                if (!tiled && chance() < 0.7) { j = next[i][roll() % SIDES]; if (j < 0) j = i; }
            }
            char b = tile[j];
            if (i != j) { tile[i] = b; tile[j] = a; }
            else { tile[i] = roll() % kinds; if (tile[i] == CORE) tile[i] = AIR; }
            for (int k = 0; k < total; k++) room[k] = tile[source[k]];
            room[core] = CORE;
            double value = score(measure(room));
            if (value >= now || chance() < exp((value - now) / heat)) {
                now = value;
                if (value > top) { top = value; memcpy(best, room, total); }
            } else { tile[j] = b; tile[i] = a; }
        }
    }
    Stats s = measure(best);
    printf("%s %s %dx%dx%d %s%.0f power, %.2f per block of room, %.2f per Artron, heat %.0f, cooling %.0f |", argv[1], argv[2],
           width, height, depth, tiled ? "tiled " : "", s.power, s.power / total, s.artron > 0 ? s.power / s.artron : 0, s.heat, s.cooling);
    for (int kind = 1; kind < kinds; kind++) {
        int count = 0;
        for (int i = 0; i < total; i++) count += best[i] == kind;
        printf(" %c%d", SYMBOLS[kind], count);
    }
    puts("");
    for (int i = 0; i < total; i++) { putchar(SYMBOLS[(int) best[i]]); if (i % width == width - 1) puts((i / width + 1) % height ? "" : "\n"); }
}
