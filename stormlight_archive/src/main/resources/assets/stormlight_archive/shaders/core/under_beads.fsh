#version 150

#moj_import <stormlight_archive:beads.glsl>

uniform vec2 Look;     // yaw and pitch, in radians
uniform float Aspect;
uniform float Depth;   // blocks of beads over the eye
uniform float Time;

in vec2 screen;
out vec4 fragColor;

/** Beads pressed together at one distance: colour, and 1 in w where one is. */
vec4 pressed(vec2 p, float salt, vec3 l) {
    float best = 9.0;
    vec4 c = vec4(0.0);
    float row = floor(p.y + 0.5);
    for (int j = -1; j <= 1; j++) {
        float r = row + float(j);
        float odd = mod(r, 2.0) * 0.5;
        float col = floor(p.x - odd + 0.5);
        for (int i = -1; i <= 1; i++) {
            vec2 id = vec2(col + float(i), r) + salt;
            float a = beadHash(id);
            vec2 at = vec2(col + float(i) + odd, r) + vec2(a - 0.5, fract(a * 7.3) - 0.5) * 0.3
                    + 0.05 * vec2(sin(Time * 0.9 + a * 30.0), cos(Time * 0.7 + a * 50.0));
            vec2 o = (p - at) / (0.47 + 0.12 * fract(a * 19.0));
            float q = dot(o, o);
            float front = q + a * 0.5;
            if (q < 1.0 && front < best) {
                best = front;
                c = vec4(beadGlass(vec3(o, sqrt(1.0 - q)), vec3(0, 0, 1), l, beadTint(beadHash(id + 5.0)), vec3(0.16, 0.17, 0.36), 0.7), 1.0);
            }
        }
    }
    return c;
}

void main() {
    vec2 s = screen * vec2(Aspect, 1.0);
    vec2 look = vec2(Look.x, -Look.y);
    float up = clamp(0.5 + screen.y * 0.35 - Look.y * 0.6, 0.0, 1.0); // the little light there is comes from above
    float dim = exp(-Depth * 0.35);
    vec3 l = normalize(vec3(0.25, 0.85, 0.35));
    vec3 colour = vec3(0.010, 0.010, 0.030);
    vec4 far = pressed(s * 7.0 + look * 7.0, 31.0, l);
    colour = mix(colour, far.rgb * 0.30, far.w);
    vec4 mid = pressed(s * 4.2 + look * 5.5 + 3.0, 67.0, l);
    colour = mix(colour, mid.rgb * 0.60, mid.w);
    vec4 close = pressed(s * 2.1 + look * 3.6 + 11.0, 113.0, l);
    float edge = smoothstep(0.55, 1.5, length(s)); // the nearest crowd in from the sides
    colour = mix(colour, close.rgb * 0.85, close.w * edge);
    colour *= (0.55 + 2.4 * up * up) * mix(0.40, 1.0, dim);
    fragColor = vec4(colour, 0.97);
}
