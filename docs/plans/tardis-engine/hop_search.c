// Tries every layout of the hopping drive in ../tardis-engine-mechanics.md, to count a puzzle's solutions.
// Build: gcc -O3 -o hop_search hop_search.c
// Run:   ./hop_search ROOM THROTTLES GOAL, such as ./hop_search ..#.#....... 12 4
// ROOM has one character per block: . is free, # is a pillar. THROTTLES lists the entry speeds that must all leave at GOAL or more.
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

enum { EMPTY, COIL, LENS };
#define MOST_BLOCKS 20
#define COILS_BEFORE_LENS 3

// Speed when the pulse leaves, or 0 if it spreads too wide.
static int fly(const char *block, int length, int speed) {
    for (int at = 0, coils = 0;;) {
        int landing = at + speed, over = 0;
        for (int i = at + 1; i < landing && i <= length; i++) over += block[i] == COIL;
        speed = speed - over < 1 ? 1 : speed - over;
        if (landing > length) return speed;
        at = landing;
        if (block[at] == COIL) {
            if (++coils > COILS_BEFORE_LENS) return 0;
            speed++;
        } else if (block[at] == LENS) coils = 0;
    }
}

// True if the layout is a shorter pattern repeated, ignoring pillars.
static int copied(const char *room, const char *block, int length) {
    for (int size = 1; size <= length / 2; size++) {
        int same = 1;
        for (int i = size + 1; i <= length && same; i++)
            same = room[i - 1] == '#' || room[i - size - 1] == '#' || block[i] == block[i - size];
        if (same) return 1;
    }
    return 0;
}

int main(int argc, char **argv) {
    if (argc != 4 || strlen(argv[1]) > MOST_BLOCKS) { fputs("see the top of this file for the arguments\n", stderr); return 1; }
    const char *room = argv[1];
    int length = strlen(room), goal = atoi(argv[3]), spots = 0, spot[MOST_BLOCKS];
    long layouts = 1, solved = 0, copies = 0;
    for (int i = 0; i < length; i++)
        if (room[i] == '.') { spot[spots++] = i + 1; layouts *= 3; }
    char block[MOST_BLOCKS + 1] = {0}, smallest[MOST_BLOCKS + 1] = {0};
    int best = 0, fewest = MOST_BLOCKS + 1;
    for (long n = 0; n < layouts; n++) {
        long rest = n;
        int used = 0, slowest = 99;
        for (int i = 0; i < spots; i++, rest /= 3) used += (block[spot[i]] = rest % 3) != EMPTY;
        for (const char *throttle = argv[2]; *throttle; throttle++) {
            int speed = fly(block, length, *throttle - '0');
            if (speed < slowest) slowest = speed;
        }
        if (slowest > best) best = slowest;
        if (slowest < goal) continue;
        solved++;
        copies += copied(room, block, length);
        if (used < fewest) { fewest = used; memcpy(smallest, block, sizeof block); }
    }
    printf("%s throttles %s goal %d: best %d, %ld of %ld layouts solve it, %ld are copied patterns", room, argv[2], goal, best, solved, layouts, copies);
    if (solved) {
        printf(", fewest blocks %d: ", fewest);
        for (int i = 1; i <= length; i++) putchar(room[i - 1] == '#' ? '#' : ".CL"[(int) smallest[i]]);
    }
    puts("");
    return 0;
}
