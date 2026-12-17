#version 150

// The cloud sky drawn at a lower resolution laid over the frame (client/vfx/CloudShader): premultiplied alpha.
uniform sampler2D DiffuseSampler;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    // a light 3x3 tent (half a pixel apart) as it is enlarged: the dither's grain evened out, the shapes kept sharp
    vec2 px = 1.0 / vec2(textureSize(DiffuseSampler, 0));
    vec4 c = vec4(0.0);
    float wsum = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            float w = (2.0 - abs(float(x))) * (2.0 - abs(float(y)));
            c += texture(DiffuseSampler, texCoord + vec2(float(x), float(y)) * px * 0.5) * w;
            wsum += w;
        }
    }
    fragColor = c / wsum;
}
