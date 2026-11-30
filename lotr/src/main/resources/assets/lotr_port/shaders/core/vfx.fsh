#version 150

// Middle-earth's depth effects (client/vfx/VfxPost), after the world and before the colour grade, only without a
// shader pack (packs draw their own volumetrics): a height mist lying in the valleys (thick under MistTop, thinning
// over MistFalloff above it), integrated along each pixel's view ray from the depth buffer; and sun shafts, the sky's
// light streaming past whatever stands in front of the sun (a radial blur of the sky mask toward the sun).
uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;
uniform mat4 ProjInv;      // inverse projection
uniform mat4 ViewInv;      // inverse of the camera's rotation: view space to world axes
uniform float CameraY;     // the camera's world y
uniform float Far;         // how far the mist is integrated (the view distance)
uniform float MistDensity; // per block, at full (0 = no mist)
uniform float MistTop;     // world y the mist lies under
uniform float MistFalloff; // blocks it thins over above its top
uniform vec3 MistColor;
uniform vec3 SunScreen;    // the sun's screen position (uv) and how visible it is (0..1)
uniform vec3 SunColor;
uniform float Shafts;      // 0 = none
uniform float Time;

in vec2 texCoord;
out vec4 fragColor;

const int MIST_STEPS = 16;
const int SHAFT_STEPS = 32;

vec3 worldRay(vec2 uv, float depth) {
    vec4 ndc = vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 v = ProjInv * ndc;
    v /= v.w;
    return (ViewInv * vec4(v.xyz, 0.0)).xyz;
}

float density(float y) {
    return MistDensity * exp(-max(0.0, y - MistTop) / max(0.5, MistFalloff));
}

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

void main() {
    vec3 col = texture(DiffuseSampler, texCoord).rgb;
    float depth = texture(DepthSampler, texCoord).r;
    if (MistDensity > 0.0) {
        vec3 rel = worldRay(texCoord, depth);
        float dist = length(rel);
        vec3 dir = rel / max(dist, 1e-4);
        dist = depth >= 1.0 ? Far : min(dist, Far);
        float step = dist / float(MIST_STEPS);
        float jitter = hash(gl_FragCoord.xy + Time);
        float sum = 0.0;
        for (int i = 0; i < MIST_STEPS; i++) {
            float t = (float(i) + jitter) * step;
            sum += density(CameraY + dir.y * t) * step;
        }
        float f = 1.0 - exp(-sum);
        col = mix(col, MistColor, clamp(f, 0.0, 0.94));
    }
    if (Shafts > 0.0 && SunScreen.z > 0.0) {
        vec2 delta = (texCoord - SunScreen.xy) / float(SHAFT_STEPS);
        vec2 uv = texCoord - delta * hash(gl_FragCoord.xy);
        float light = 0.0;
        float decay = 1.0;
        for (int i = 0; i < SHAFT_STEPS; i++) {
            uv -= delta;
            if (uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) {
                break;
            }
            light += (texture(DepthSampler, uv).r >= 1.0 ? 1.0 : 0.0) * decay;
            decay *= 0.95;
        }
        light /= float(SHAFT_STEPS);
        // only where something stands between: open sky is not brightened, the rays are
        float sky = depth >= 1.0 ? 0.35 : 1.0;
        col += SunColor * light * Shafts * SunScreen.z * sky;
    }
    fragColor = vec4(col, 1.0);
}
