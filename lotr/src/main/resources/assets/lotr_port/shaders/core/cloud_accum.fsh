#version 150

// The cloud sky's accumulation (client/vfx/CloudShader): this frame's clouds (their steps dithered differently each
// frame) blended into the history of the last frames, the history reprojected by how the camera turned and kept
// within what this frame shows round each pixel (no ghosts). Smooth and sharp, as games do it. Premultiplied alpha.
uniform sampler2D CurrentSampler;
uniform sampler2D HistorySampler;
uniform mat4 InvViewProj;   // this frame: screen to view direction
uniform mat4 PrevViewProj;  // the last frame: view direction to screen
uniform vec4 Blend;         // this frame's weight, history valid (1/0), unused, unused

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 cur = texture(CurrentSampler, texCoord);
    if (Blend.y < 0.5) {
        fragColor = cur;
        return;
    }
    vec4 far = InvViewProj * vec4(texCoord * 2.0 - 1.0, 1.0, 1.0);
    vec3 d = normalize(far.xyz / far.w);
    vec4 clip = PrevViewProj * vec4(d, 1.0);
    if (clip.w <= 0.0) {
        fragColor = cur;
        return;
    }
    vec2 uv = clip.xy / clip.w * 0.5 + 0.5;
    if (uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) {
        fragColor = cur;
        return;
    }
    vec4 hist = texture(HistorySampler, uv);
    // the history kept within this frame's neighbourhood (a little wider: the dither makes it noisy)
    vec2 px = 1.0 / vec2(textureSize(CurrentSampler, 0));
    vec4 lo = cur;
    vec4 hi = cur;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec4 c = texture(CurrentSampler, texCoord + vec2(float(x), float(y)) * px);
            lo = min(lo, c);
            hi = max(hi, c);
        }
    }
    vec4 pad = (hi - lo) * 0.25;
    hist = clamp(hist, lo - pad, hi + pad);
    fragColor = mix(hist, cur, Blend.x);
}
