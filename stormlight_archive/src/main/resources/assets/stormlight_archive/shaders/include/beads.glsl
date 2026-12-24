// Shadesmar's glass beads (docs/plans/bead-ocean.md, "Look"): shared by the sea, the view under it and the sky's sun.
// The sea's plane is wrapped every 256 blocks (BeadSurface.WRAP), so every pattern here repeats on that.
const float BEAD_WRAP = 256.0;
const float BEAD_R = 0.066;            // a bead's radius in blocks; they sit 8 to a block one way and 9 the other
const vec3 BEAD_MEAN = vec3(0.105, 0.132, 0.262); // what the sea averages to far off; tools/beads.py's SEA_MEAN

float beadHash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float beadNoise(vec2 p, float wrap) {
    vec2 i = floor(p);
    vec2 f = p - i;
    f = f * f * (3.0 - 2.0 * f);
    float a = beadHash(mod(i, wrap));
    float b = beadHash(mod(i + vec2(1, 0), wrap));
    float c = beadHash(mod(i + vec2(0, 1), wrap));
    float d = beadHash(mod(i + vec2(1, 1), wrap));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

/** The slow heave of the open sea: height 0 to 1 in x, its slope along x and z in yz. */
vec3 beadSwell(vec2 p, float t) {
    const float K = 6.2831853 / BEAD_WRAP;
    vec3 sum = vec3(0.0);
    vec4 w[5] = vec4[5](vec4(6, 4, 0.45, 0.36), vec4(-5, 11, 0.58, 0.27), vec4(16, -7, 0.75, 0.18),
            vec4(8, 23, 0.95, 0.11), vec4(-31, -14, 1.20, 0.08));
    for (int i = 0; i < 5; i++) {
        vec2 k = w[i].xy * K;
        float a = dot(k, p) + t * w[i].z;
        sum += vec3(sin(a), k * cos(a)) * w[i].w;
    }
    return vec3(sum.x * 0.5 + 0.5, sum.yz * 0.5);
}

/** A bead's own glass: mostly night blues and violets, a few that glow like coals. */
vec3 beadTint(float h) {
    if (h < 0.34) return vec3(0.17, 0.15, 0.42);
    if (h < 0.62) return vec3(0.09, 0.22, 0.46);
    if (h < 0.84) return vec3(0.31, 0.14, 0.42);
    if (h < 0.990) return vec3(0.15, 0.40, 0.52);
    return vec3(0.80, 0.44, 0.16);
}

/** Glass lit by Shadesmar's one small sun: n the bead's normal, v towards the eye, l towards the sun, shine how polished it is. */
vec3 beadGlass(vec3 n, vec3 v, vec3 l, vec3 tint, vec3 sky, float shine) {
    float facing = max(dot(n, v), 0.0);
    float rim = pow(1.0 - facing, 3.0);
    float through = pow(max(dot(-l, n) * 0.5 + 0.5, 0.0), 2.5); // light gathers on the side away from the sun
    vec3 c = tint * (0.22 + 0.55 * through + 0.30 * max(n.y, 0.0));
    c += tint * tint * 1.6 * pow(max(dot(refract(-v, n, 0.67), l), 0.0), 6.0);
    c = mix(c, sky, rim * 0.55);
    vec3 h = normalize(l + v);
    c += vec3(0.95, 0.97, 1.0) * pow(max(dot(n, h), 0.0), 70.0) * shine;
    return c;
}

/** The beads of one layer along a ray through the sea's plane: colour, and in w how far down it hit (or -1). */
vec4 beadLayer(vec2 p, vec3 d, float depth, vec3 l, vec3 sky, float salt, float t) {
    float down = max(-d.y, 0.10);
    vec3 eye = vec3(p.x, 0.0, p.y) - d * 0.5;
    float best = 1e9;
    vec3 colour = vec3(0.0);
    // looking along the sea, a ray crosses the tops of several beads before it reaches the plane of their middles
    int looks = down < 0.45 ? 2 : 1;
    for (int m = 0; m < looks; m++) {
        vec2 at = p + d.xz / down * (depth - BEAD_R * (looks == 1 ? 0.4 : m == 0 ? 0.8 : 0.25));
        float row = floor(at.y * 9.0 + 0.5);
        for (int j = -1; j <= 1; j++) {
            float r = row + float(j);
            float odd = mod(r, 2.0) * 0.5;
            float col = floor(at.x * 8.0 - odd + 0.5);
            for (int i = -1; i <= 1; i++) {
                vec2 cell = vec2(col + float(i), r);
                vec2 id = mod(cell, vec2(8.0, 9.0) * BEAD_WRAP) + salt;
                float a = beadHash(id);
                float b = beadHash(id + 71.7);
                vec3 c = vec3((cell.x + odd) / 8.0 + (a - 0.5) * 0.034, -depth + (b - 0.5) * 0.05,
                        cell.y / 9.0 + (fract(a * 7.3) - 0.5) * 0.03);
                vec3 o = eye - c;
                float bq = dot(o, d);
                float q = bq * bq - dot(o, o) + BEAD_R * BEAD_R;
                if (q > 0.0) {
                    float hit = -bq - sqrt(q);
                    if (hit < best) {
                        best = hit;
                        vec3 n = (o + d * hit) / BEAD_R;
                        float h = beadHash(id + 13.1);
                        vec3 tint = beadTint(h) * (0.75 + 0.5 * b);
                        colour = beadGlass(n, -d, l, tint, sky, 0.12 + 1.1 * b * b * b);
                        if (h > 0.990) { // a soul stirring in it
                            colour += tint * (0.35 + 0.25 * sin(t * 1.3 + a * 40.0)) * max(dot(n, -d), 0.0);
                        }
                    }
                }
            }
        }
    }
    return vec4(colour, best > 1e8 ? -1.0 : best);
}
