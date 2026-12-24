#version 150

#moj_import <minecraft:fog.glsl>
#moj_import <stormlight_archive:beads.glsl>

uniform sampler2D Ripples;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform vec3 SunDir;
uniform float Time;
uniform float Heave;
uniform float Reach;
uniform vec3 RippleBox;

in vec3 fromEye;
in vec2 plane;
in vec2 field;
in float open;
in vec4 light;
in float vertexDistance;

out vec4 fragColor;

/** Single beads, or handfuls where one is under a pixel: 0 to 1, about as rough at any distance. */
float speckle(vec2 p, float pixel) {
    float level = clamp(log2(max(pixel * 8.0, 1.0)), 0.0, 5.0);
    float whole = floor(level);
    float size = 8.0 / exp2(whole);
    float a = beadHash(mod(floor(p * size), size * BEAD_WRAP) + whole * 3.0);
    float b = beadHash(mod(floor(p * size * 0.5), size * 0.5 * BEAD_WRAP) + whole * 3.0 + 3.0);
    return mix(a, b, level - whole);
}

void main() {
    vec3 d = normalize(fromEye);
    vec2 slope = beadSwell(plane, Time).yz * Heave * open;
    if (all(greaterThan(field, vec2(0.01))) && all(lessThan(field, vec2(0.99)))) {
        float e = 1.0 / 128.0;
        slope += vec2(texture(Ripples, field + vec2(e, 0)).r - texture(Ripples, field - vec2(e, 0)).r,
                texture(Ripples, field + vec2(0, e)).r - texture(Ripples, field - vec2(0, e)).r) * 1.2 / (2.0 * e * RippleBox.z);
    }
    vec3 up = normalize(vec3(-slope.x, 1.0, -slope.y));
    vec3 sky = mix(FogColor.rgb, vec3(0.30, 0.33, 0.52), 0.35);

    // far off: the sea as one sheet, in drifts of lighter and darker beads
    float drift = beadNoise(plane / 8.0, 32.0) * 0.6 + beadNoise(plane / 2.0 + 9.0, 128.0) * 0.4;
    vec3 steep = normalize(vec3(-slope.x * 3.5, 1.0, -slope.y * 3.5)); // the light makes more of the swell than there is
    float lit = clamp(dot(steep, SunDir) / max(SunDir.y, 0.05), 0.15, 2.2);
    float pixel = max(length(dFdx(plane)), length(dFdy(plane)));
    float rough = speckle(plane, pixel);
    vec3 sheet = BEAD_MEAN * (0.10 + 0.45 * drift + 0.60 * lit) * (0.55 + 0.9 * rough);
    sheet = mix(sheet, vec3(0.17, 0.12, 0.28), 0.35 * beadNoise(plane / 16.0 + 3.0, 16.0));
    float graze = pow(1.0 - max(dot(-d, up), 0.0), 4.0);
    sheet = mix(sheet, sky, graze * 0.35);

    // the sun's road over the sea: single beads flashing as the swell tips them
    vec2 grain = floor(plane * 8.0);
    float own = beadHash(mod(grain, 8.0 * BEAD_WRAP));
    vec3 tipped = normalize(up + vec3(own - 0.5, 0.0, fract(own * 17.0) - 0.5) * 0.30);
    float road = pow(max(dot(reflect(d, tipped), SunDir), 0.0), 60.0);
    float soft = pow(max(dot(reflect(d, up), SunDir), 0.0), 14.0);
    float wink = 0.55 + 0.45 * sin(Time * (1.5 + own * 2.5) + own * 60.0);

    float near = 1.0 - smoothstep(0.035, 0.13, pixel);
    vec3 colour = sheet;
    if (near > 0.0) {
        // tip the ray, not the beads, by the slope: they roll with the swell
        vec3 r = normalize(d + vec3(slope.x, 0.0, slope.y) * d.y * 0.9);
        vec4 top = beadLayer(plane, r, 0.0, SunDir, sky, 0.0, Time);
        vec3 seen = top.rgb;
        if (top.w < 0.0) {
            vec4 under = beadLayer(plane, r, 0.10, SunDir, sky, 401.0, Time);
            seen = under.w < 0.0 ? vec3(0.012, 0.011, 0.03) : under.rgb * 0.38;
        }
        colour = mix(sheet, seen * (0.35 + 0.65 * lit) * (0.70 + 0.6 * drift), near);
    }
    colour += vec3(1.0, 0.97, 0.90) * (road * wink * (0.9 * (1.0 - near) + 0.35 * near * smoothstep(0.40, 0.15, length(fract(plane * 8.0) - 0.5))) + soft * 0.10);
    colour *= mix(vec3(1.0), light.rgb * 1.25, 0.6);
    float alpha = 1.0 - smoothstep(Reach * 0.72, Reach * 0.97, length(fromEye.xz));
    fragColor = linear_fog(vec4(colour, alpha), vertexDistance, FogStart, FogEnd, FogColor);
}
