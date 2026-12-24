#version 150

#moj_import <stormlight_archive:beads.glsl>

uniform vec3 Horizon;
uniform vec3 SunDir;
uniform float Time;

in vec3 way;
out vec4 fragColor;

// A black sky with one small, far sun that never moves, and long thin clouds that all point to it.
void main() {
    vec3 d = normalize(way);
    float high = max(d.y, 0.0);
    vec3 colour = mix(Horizon, vec3(0.012, 0.010, 0.032), 1.0 - exp(-high * 5.5));

    float toSun = clamp(dot(d, SunDir), -1.0, 1.0);
    float off = acos(toSun);
    vec3 side = normalize(cross(SunDir, vec3(0.0, 1.0, 0.0)));
    vec3 over = cross(side, SunDir);
    float turn = atan(dot(d, over), dot(d, side)) / 6.2831853 + 0.5;
    float along = off * 2.2 - Time * 0.004;
    float streak = beadNoise(vec2(turn * 48.0, along * 1.5), 48.0) * 0.55 + beadNoise(vec2(turn * 144.0, along * 3.0 + 7.0), 144.0) * 0.45;
    float bank = beadNoise(vec2(turn * 12.0, along * 0.8 + 3.0), 12.0);
    float cloud = smoothstep(0.50, 0.86, streak * 0.7 + bank * 0.45) * smoothstep(0.02, 0.22, d.y) * smoothstep(0.03, 0.30, off);
    vec3 lit = mix(vec3(0.17, 0.15, 0.30), vec3(0.62, 0.60, 0.72), exp(-off * 2.4));
    colour = mix(colour, lit, cloud * 0.60);

    colour += vec3(0.80, 0.82, 1.0) * (0.16 * exp(-off * 7.0) + 0.45 * exp(-off * 34.0));
    colour = mix(colour, vec3(1.0, 0.99, 0.96), 1.0 - smoothstep(0.020, 0.025, off));
    colour += (beadHash(gl_FragCoord.xy) - 0.5) / 255.0; // no bands in the dark
    fragColor = vec4(colour, 1.0);
}
