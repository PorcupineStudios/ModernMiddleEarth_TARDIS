#version 150

// The cloud sky (client/vfx/CloudShader): the weather model's clouds raymarched through their layers over a curved
// earth. Low cloud (cumulus to cumulonimbus, stratocumulus, stratus, nimbostratus) as a volume, mid cloud (altocumulus,
// altostratus) as a thin volume, high cloud (cirrus, cirrostratus, cirrocumulus) as a sheet; lit by the sun with a
// shadow step toward it and forward scattering (bright edges against the sun), darker as they hold more water, hazed
// with distance; rain shafts under raining cloud. Premultiplied alpha out.

uniform sampler2D CoverSampler; // r low cover, g mid cover, b high cover, a water
uniform sampler2D KindSampler;  // r low kind, g mid kind, b high kind (bytes), a tower top (50 m a step)
uniform sampler2D ExtraSampler; // r ground (25 m a step), g rain (mm/h x 20)
uniform sampler2D NoiseSampler; // tiling noise: r puffs, g fbm, b billows, a fibres
uniform sampler3D Noise3;       // 64^3 tiling noise (client/vfx/CloudNoise3d): r puffs, g fbm, b billows, a fine fbm

uniform mat4 InvViewProj;
uniform vec4 Map;      // the map's corner (m east, m south of the eye), its size (m), the overcast round about (0-1)
uniform vec4 Eye;      // eye altitude (m), seconds, daylight 0-1, lightning flash 0-1+
uniform vec3 SunDir;   // toward the sun (or the moon at night)
uniform vec3 SunColor;
uniform vec3 SkyColor;
uniform vec3 HazeColor;
uniform vec4 Drift;    // how far the wind has carried the low (xy) and high (zw) cloud, m
uniform vec4 Quality;  // low steps, mid steps, low reach (m), high reach (m)
uniform vec4 View;     // radians a pixel spans, frame number

in vec2 texCoord;
out vec4 fragColor;

const float R = 6371000.0;
const float LOW_MIN = 250.0;
const float LOW_MAX = 11500.0;
const float MID_MIN = 3600.0;
const float MID_MAX = 5200.0;
const float HIGH = 9000.0;

// the noise's detail level for a step of this many metres at this tile size: no finer than the step can see
float gStep = 1000.0;
float gT = 1000.0;

// the noise as fine as a pixel there can show: the pixel's footprint at that distance (a little of the step too, so
// the steps between samples don't alias into grain)
float lodFor(float scale) {
    float footprint = max(gT * View.x, gStep * 0.12);
    return clamp(log2(max(1.0, footprint / (scale / 256.0))), 0.0, 7.0);
}

vec4 noiseAt(vec2 q, float scale) {
    return textureLod(NoiseSampler, q, lodFor(scale));
}

float hash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

// the low cloud's noise in three dimensions (q tiles per scale metres; z the same scale upward): 2D noise slid with
// height made columns that drew radial streaks overhead. The 3D texture is 64 texels to 256 of the 2D: 2 levels coarser
vec4 noiseVol(vec3 q, float scale) {
    return textureLod(Noise3, q, max(0.0, lodFor(scale) - 2.0));
}

// distance along d from the eye to the shell at altitude h (the eye below it); -1 if never
float shell(vec3 d, float eyeAlt, float h) {
    vec3 oc = vec3(0.0, R + eyeAlt, 0.0);
    float b = dot(oc, d);
    float c = dot(oc, oc) - (R + h) * (R + h);
    float disc = b * b - c;
    if (disc < 0.0) {
        return -1.0;
    }
    float s = sqrt(disc);
    float t = -b + s;
    if (c > 0.0) { // above the shell: where we come down to it
        t = -b - s;
        if (b > 0.0) {
            return -1.0;
        }
    }
    return t;
}

float altitude(vec3 p, float eyeAlt) {
    return length(p + vec3(0.0, R + eyeAlt, 0.0)) - R;
}

vec2 mapUv(vec2 xz) {
    return (xz - Map.xy) / Map.z;
}

bool inMap(vec2 uv) {
    return uv.x > 0.0 && uv.y > 0.0 && uv.x < 1.0 && uv.y < 1.0;
}

int kindOf(float v) {
    return int(v * 255.0 + 0.5);
}

// low cloud density at p (altitude alt): its kind shapes it; out: height in the cloud (0 base..1 top), water
float lowDensity(vec3 p, float alt, out float hf, out float water) {
    hf = 0.0;
    water = 0.0;
    vec2 uv = mapUv(p.xz);
    if (!inMap(uv)) {
        return 0.0;
    }
    vec4 cov = texture(CoverSampler, uv);
    float c = cov.r;
    if (c < 0.02) {
        return 0.0;
    }
    vec4 kd = texture(KindSampler, uv);
    int k = kindOf(kd.r);
    float ground = texture(ExtraSampler, uv).r * 255.0 * 25.0;
    float tower = kd.a * 255.0 * 50.0;
    float base = ground + 1100.0;
    float top = base + 900.0;
    float scale = 2400.0;
    float sharp = 3.0;
    float dens = 1.0;
    if (k == 1) {        // cumulus: flat bases, heaps rising to the tower top
        top = max(base + 700.0, tower);
        scale = 2600.0;
        sharp = 6.0;
    } else if (k == 2) { // stratocumulus: a lumpy layer
        base = ground + 1000.0;
        top = base + 800.0;
        scale = 5200.0;
        sharp = 3.5;
    } else if (k == 3) { // stratus: a low grey sheet
        base = ground + 300.0;
        top = base + 450.0;
        scale = 9000.0;
        sharp = 1.6;
        dens = 0.7;
    } else if (k == 4) { // nimbostratus: deep and dark
        base = ground + 650.0;
        top = base + 4200.0;
        scale = 11000.0;
        sharp = 1.8;
    } else if (k == 5) { // cumulonimbus: a mountain of cloud
        base = ground + 800.0;
        top = max(tower, 8500.0);
        scale = 6500.0;
        sharp = 3.0;
        dens = 1.3;
    } else {
        return 0.0;
    }
    hf = (alt - base) / (top - base);
    if (hf < 0.0 || hf > 1.0) {
        return 0.0;
    }
    vec2 q = (p.xz + Drift.xy) / scale;
    float qz = alt / scale;
    vec4 n1 = noiseVol(vec3(q, qz), scale);
    vec4 n2 = noiseVol(vec3(q * 3.7 + vec2(0.41, 0.13), qz * 3.7), scale / 3.7);
    // the finest detail: billows eating into the edges (fades to its mean where a pixel can't show it)
    vec4 n3 = noiseVol(vec3(q * 11.0 + vec2(0.17, 0.59), qz * 11.0), scale / 11.0);
    float fine = (n3.b - 0.5) * 0.16;
    float shape;
    if (k == 1) {
        shape = 0.72 * n1.r + 0.28 * n2.b + fine;
        shape -= hf * hf * 0.55;                  // narrowing to rounded tops
        shape *= smoothstep(0.0, 0.05, hf);       // the flat base
    } else if (k == 2) {
        shape = 0.55 * n1.r + 0.45 * n1.g + 0.15 * (n2.b - 0.5) + fine - abs(hf - 0.45) * 0.5;
    } else if (k == 3) {
        shape = 0.72 + 0.25 * n1.g + 0.08 * (n2.g - 0.5) - abs(hf - 0.5) * 0.5;
    } else if (k == 4) {
        shape = 0.68 + 0.32 * n1.g + 0.1 * (n2.b - 0.5) - hf * 0.18 - smoothstep(0.0, 0.08, 0.08 - hf) * 0.4 * (1.0 - n2.r);
    } else {
        // cumulonimbus: a heaped tower widening into the anvil near the top
        float anvil = smoothstep(0.75, 0.9, hf) * 0.35;
        shape = 0.55 + 0.35 * n1.r + 0.15 * n2.b + fine - pow(hf, 2.0) * 0.25 + anvil;
    }
    water = cov.a;
    return clamp((shape - (1.0 - c)) * sharp, 0.0, 1.0) * dens;
}

// mid cloud density: altocumulus cloudlets or an altostratus sheet
float midDensity(vec3 p, float alt) {
    vec2 uv = mapUv(p.xz);
    if (!inMap(uv)) {
        return 0.0;
    }
    float c = texture(CoverSampler, uv).g;
    if (c < 0.02) {
        return 0.0;
    }
    int k = kindOf(texture(KindSampler, uv).g);
    float hf = (alt - MID_MIN) / (MID_MAX - MID_MIN);
    float mscale = k == 6 ? 2200.0 : 14000.0;
    vec2 q = (p.xz + Drift.zw * 0.6) / mscale;
    vec4 n = noiseAt(q + vec2(hf * 0.2), mscale);
    float shape;
    if (k == 6) {
        vec4 n2 = noiseAt(q * 2.3 + vec2(0.3, 0.7), mscale / 2.3);
        shape = 0.75 * n.r + 0.25 * n2.r - abs(hf - 0.5) * 0.9;
        return clamp((shape - (1.0 - c)) * 4.0, 0.0, 1.0) * 0.7;
    }
    shape = 0.7 + 0.3 * n.g - abs(hf - 0.5) * 0.7;
    return clamp((shape - (1.0 - c)) * 1.8, 0.0, 1.0) * 0.45;
}

// whether low cloud could be here: cover over the place and the height between the ground and the tallest a cloud
// of this cell stands (cheap: three texture reads, no noise)
bool lowSlab(vec3 p, float alt) {
    vec2 uv = mapUv(p.xz);
    if (!inMap(uv)) {
        return false;
    }
    if (texture(CoverSampler, uv).r < 0.02) {
        return false;
    }
    float ground = texture(ExtraSampler, uv).r * 255.0 * 25.0;
    float tower = texture(KindSampler, uv).a * 255.0 * 50.0;
    return alt > ground + 200.0 && alt < max(ground + 5200.0, tower + 300.0);
}

// forward scattering: bright edges toward the sun, a softer glow away from it
float phase(float cosA) {
    float g = 0.6;
    float hg = (1.0 - g * g) / pow(1.0 + g * g - 2.0 * g * cosA, 1.5) / 12.566;
    return 0.55 + hg * 1.3;
}

void main() {
    vec4 far = InvViewProj * vec4(texCoord * 2.0 - 1.0, 1.0, 1.0);
    vec3 d = normalize(far.xyz / far.w);
    if (d.y < -0.25) {
        fragColor = vec4(0.0);
        return;
    }
    float eyeAlt = Eye.x;
    float day = Eye.z;
    float flash = Eye.w;
    float cosSun = dot(d, SunDir);
    float ph = phase(cosSun);
    vec3 sun = SunColor * day;
    vec3 ambient = mix(SkyColor, vec3(0.75), 0.35) * (0.25 + 0.75 * day) + vec3(0.04, 0.045, 0.06);
    // no dither: samples sit at the middle of their steps, the steps short enough (a few pixels' worth) not to band
    float jitter = 0.5;
    vec3 col = vec3(0.0);
    float trans = 1.0;

    // --- rain shafts under raining cloud (before the low cloud along the ray) ---
    float tBase = shell(d, eyeAlt, 900.0);
    if (d.y < 0.35 && tBase > 0.0) {
        float tEnd = min(tBase, Quality.z);
        int shaftSteps = int(Quality.y);
        float dt = tEnd / float(shaftSteps);
        for (int i = 0; i < shaftSteps; i++) {
            float t = (float(i) + jitter) * dt;
            vec3 p = d * t;
            vec2 uv = mapUv(p.xz);
            if (!inMap(uv)) {
                continue;
            }
            float rain = texture(ExtraSampler, uv).g * 255.0 / 20.0;
            float alt = altitude(p, eyeAlt);
            float ground = texture(ExtraSampler, uv).r * 255.0 * 25.0;
            if (rain < 0.35 || alt < ground || alt > ground + 900.0) {
                continue;
            }
            float streak = texture(NoiseSampler, vec2((p.x + p.z) / 900.0, alt / 3000.0 + Eye.y * 0.02)).a;
            float dens = smoothstep(0.35, 4.0, rain) * (0.55 + 0.45 * streak) * 0.00012;
            float a = 1.0 - exp(-dens * dt);
            float haze = exp(-t / 90000.0);
            vec3 c = mix(HazeColor, ambient * 0.62, haze);
            col += trans * a * c;
            trans *= 1.0 - a;
        }
    }

    // --- low cloud: a volume ---
    float t0 = eyeAlt < LOW_MIN ? shell(d, eyeAlt, LOW_MIN) : 0.0;
    float t1 = shell(d, eyeAlt, LOW_MAX);
    if (t0 >= 0.0 && t1 > t0) {
        t1 = min(t1, Quality.z);
        // coarse steps through clear air, then fine steps (a few pixels long there) through the cloud's slab: the
        // samples go where the cloud is, so few of them leave it sharp without dithering
        float span = t1 - t0;
        float coarse = max(span / Quality.x, 120.0);
        int budget = int(Quality.x) * 4;
        bool inside = false;
        int empty = 0;
        float t = t0;
        while (t < t1 && budget > 0) {
            budget--;
            if (trans < 0.02) {
                break;
            }
            if (!inside) {
                vec3 pc = d * (t + coarse * 0.5);
                if (lowSlab(pc, altitude(pc, eyeAlt))) {
                    inside = true; // the slab starts within this coarse step: go through it finely from its start
                    empty = 0;
                } else {
                    t += coarse;
                    continue;
                }
            }
            float dt = clamp(t * View.x * 3.0, 25.0, coarse);
            gStep = dt;
            gT = t + dt * jitter;
            vec3 p = d * gT;
            float alt = altitude(p, eyeAlt);
            float hf;
            float water;
            float dens = lowDensity(p, alt, hf, water);
            t += dt;
            if (dens <= 0.0) {
                // out of the slab for a while: back to coarse steps
                if (++empty > 8 && !lowSlab(p, alt)) {
                    inside = false;
                }
                continue;
            }
            empty = 0;
            // one step toward the light: the cloud's own shadow
            float hf2;
            float w2;
            vec3 pl = p + SunDir * 300.0;
            vec3 pl2 = p + SunDir * 1100.0;
            float shadowD = lowDensity(pl, altitude(pl, eyeAlt), hf2, w2)
                    + 0.7 * lowDensity(pl2, altitude(pl2, eyeAlt), hf2, w2);
            // light through the cloud toward the sun, the powder of its edges; bases in their own shade
            float shadow = exp(-shadowD * 3.2) * (0.25 + 0.75 * smoothstep(-0.05, 0.45, hf));
            float powder = 1.0 - exp(-dens * 4.0);
            float albedo = mix(1.0, 0.3, water);
            vec3 lit = (sun * 1.35 * shadow * ph * (0.6 + 0.4 * powder) + ambient * mix(0.5, 0.95, hf)) * albedo
                    + vec3(flash * 0.6);
            float sigma = 0.0045 * dens;
            float a = 1.0 - exp(-sigma * dt);
            // far low cloud fades into the horizon's haze (its shaded bases, seen edge-on, would make a dark band)
            float haze = 1.0 - exp(-gT / 60000.0);
            lit = mix(lit, HazeColor, haze * 0.92);
            a *= 1.0 - smoothstep(Quality.z * 0.45, Quality.z, gT);
            col += trans * a * lit;
            trans *= 1.0 - a;
        }
    }

    // past the low cloud's reach the deck goes on to the horizon: fill it with cover-weighted haze-grey cloud, so the
    // marched cloud doesn't end in a rim over clear sky (one cover read)
    if (trans > 0.02 && t0 >= 0.0) {
        float tFar = shell(d, eyeAlt, LOW_MIN + 700.0);
        if (tFar > Quality.z * 0.45) {
            vec3 pf = d * max(tFar, Quality.z * 0.8);
            // the cover there; past the map's edge, the overcast round about (StormSky's rings)
            vec2 uvf = mapUv(pf.xz);
            bool on = inMap(uvf);
            float cf = on ? texture(CoverSampler, uvf).r : Map.w;
            float wet = on ? texture(CoverSampler, uvf).a : Map.w * 0.6;
            // just where the marched cloud fades out (from 0.45 of the reach to all of it)
            float deck = smoothstep(0.05, 0.8, cf) * smoothstep(Quality.z * 0.45, Quality.z, tFar) * 0.9;
            vec3 dc = mix(ambient * mix(0.85, 0.45, wet), HazeColor, 0.75);
            col += trans * deck * dc;
            trans *= 1.0 - deck;
        }
    }

    // --- mid cloud: a thin volume ---
    float m0 = eyeAlt < MID_MIN ? shell(d, eyeAlt, MID_MIN) : 0.0;
    float m1 = shell(d, eyeAlt, MID_MAX);
    if (trans > 0.02 && m0 >= 0.0 && m1 > m0) {
        m1 = min(m1, Quality.w * 0.75);
        int steps = int(Quality.y);
        float dt = (m1 - m0) / float(steps);
        gStep = dt;
        for (int i = 0; i < steps; i++) {
            if (trans < 0.02) {
                break;
            }
            float t = m0 + (float(i) + jitter) * dt;
            gT = t;
            vec3 p = d * t;
            float alt = altitude(p, eyeAlt);
            float dens = midDensity(p, alt);
            if (dens <= 0.0) {
                continue;
            }
            float water = texture(CoverSampler, mapUv(p.xz)).a;
            vec3 lit = (sun * ph * 0.9 + ambient) * mix(1.0, 0.55, water) + vec3(flash * 0.4);
            float a = 1.0 - exp(-0.0016 * dens * dt);
            float haze = 1.0 - exp(-t / 170000.0);
            lit = mix(lit, HazeColor, haze * 0.8);
            a *= 1.0 - smoothstep(Quality.w * 0.5, Quality.w * 0.75, t);
            col += trans * a * lit;
            trans *= 1.0 - a;
        }
    }

    // --- high cloud: a sheet on the sky ---
    float th = shell(d, eyeAlt, HIGH);
    if (trans > 0.02 && th > 0.0 && th < Quality.w) {
        vec3 p = d * th;
        vec2 uv = mapUv(p.xz);
        if (inMap(uv)) {
            float c = texture(CoverSampler, uv).b;
            int k = kindOf(texture(KindSampler, uv).b);
            if (c > 0.02) {
                vec2 q = (p.xz + Drift.zw) / 26000.0;
                float n;
                if (k == 8) {        // cirrus: fibres, hooked and in tufts
                    vec2 w = q + 0.08 * texture(NoiseSampler, q * 0.7).g;
                    n = texture(NoiseSampler, vec2(w.x, w.y * 1.0)).a * (0.5 + 0.5 * texture(NoiseSampler, q * 0.5).g);
                    n = smoothstep(1.0 - c * 0.75, 1.15 - c * 0.6, n + 0.25);
                } else if (k == 9) { // cirrostratus: a milky veil
                    n = c * (0.55 + 0.45 * texture(NoiseSampler, q * 0.4).g) * 0.55;
                } else {             // cirrocumulus: grains
                    n = smoothstep(1.0 - c * 0.7, 1.1 - c * 0.6, texture(NoiseSampler, q * 9.0).r) * 0.7;
                }
                float a = n * (1.0 - smoothstep(Quality.w * 0.6, Quality.w, th));
                vec3 lit = sun * (0.55 + 0.6 * ph) + ambient * 0.9;
                float haze = 1.0 - exp(-th / 260000.0);
                lit = mix(lit, HazeColor, haze * 0.75);
                col += trans * a * lit;
                trans *= 1.0 - a;
            }
        }
    }
    // a gentle shoulder: bright cloud near the sun rolls off instead of clipping to white
    float alpha = 1.0 - trans;
    if (alpha > 0.0001) {
        vec3 c = col / alpha;
        c = vec3(1.0) - exp(-c * 1.15);
        col = c * alpha;
    }
    fragColor = vec4(col, alpha);
}
