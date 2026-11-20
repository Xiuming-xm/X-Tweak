#version 150

// NoiseFields - noise field ring pass.
//
// Runs on the finer effect grid the reference uses for its rings, while the compose it
// dilates comes from the coarser mask pass. Every pass grows the covered set by one
// effect cell and records what a cell added: the first ring becomes the rim, the later
// ones carry their glow weight. Channels: R compose, G rim, B glow weight, A covered.
//
// The first pass grows from the union of the two zone kinds, so the rim and the glow wrap
// both of them.

uniform sampler2D Sampler0; // the previous ring texture, or the mask on the first pass

uniform vec2 SourceSize; // texel size of the source texture
uniform vec2 Offset;     // one effect cell in uv
uniform float FirstPass; // 1 when the source is the mask pass instead of a ring texture
uniform float Weight;    // glow weight of this pass

out vec4 fragColor;

float coverage(vec2 uv) {
    vec4 source = texture(Sampler0, (floor(uv * SourceSize) + 0.5) / SourceSize);
    return FirstPass > 0.5 ? max(source.r, source.g) : source.a;
}

void main() {
    vec2 uv = gl_FragCoord.xy * Offset;
    vec4 center = texture(Sampler0, (floor(uv * SourceSize) + 0.5) / SourceSize);

    float own = FirstPass > 0.5 ? max(center.r, center.g) : center.a;
    float covered = own;

    for (int dy = -1; dy <= 1; ++dy) {
        for (int dx = -1; dx <= 1; ++dx) {
            covered = max(covered, coverage(uv + vec2(dx, dy) * Offset));
        }
    }

    bool ring = own < 0.5 && covered > 0.5;
    // Only the first ring is the rim; the later rings are glow only.
    bool rim = ring && FirstPass > 0.5;
    // On the first pass the source is the mask, whose G channel is the second kind's coverage
    // rather than a rim flag, so the rim flag only exists once the ring texture is the source.
    float previousRim = FirstPass > 0.5 ? 0.0 : center.g;

    fragColor = vec4(center.r, rim ? 1.0 : previousRim, ring ? Weight : center.b, covered);
}
