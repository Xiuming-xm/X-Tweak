#version 150

// NoiseFields - noise field mask pass.
//
// One fragment is one cell of the low resolution mask. The cell centre is displaced
// by a scrolling diagonal noise field before the zone rectangles are tested, exactly
// like the reference effect: neighbouring cells sample decorrelated noise, so the
// silhouette becomes a random staircase with detached islands and interior holes.
//
// Channels:
//   R = active layer coverage of the first kind (0..1, includes the appearance fade)
//   G = coverage of the second kind, the zone that warps the picture behind it (0..1)
//   B = preview layer coverage
//   A = ready (warning blink) coverage
//
// The dilate passes only ever read R on their first pass, so G is free for the second kind.

uniform sampler2D Sampler0; // block_noise: the warp cloud

uniform vec2 ViewSize;   // mask render target size in pixels
uniform vec2 ScreenSize; // full framebuffer size in pixels
uniform float Time;
uniform int ZoneCount;
uniform float ZoneRect[256];   // per zone: centre x, centre y, half width, half height
uniform float ZoneXform[256];  // per zone: angle in degrees, vertical stretch, subtract, state
uniform float ZoneOpacity[64];
uniform float ZoneKind[64];    // per zone: KIND_RED or KIND_WARP

out vec4 fragColor;

const int MAX_ZONES = 64;
const int STATE_PREVIEW = 0;
const int STATE_READY = 1;
const int STATE_ACTIVE = 2;
const int KIND_RED = 0;
const int KIND_WARP = 1;

// Domain warp of the reference effect.
const float WARP_SCALE = 0.1;
const float WARP_SPIN = 0.70710678;
const vec2 WARP_STEP = vec2(2.13, 1.02);
const float WARP_SCROLL = 2.59 / 20.0;
const float CLOUD_TEXELS = 256.0;

/// Mirrored repeat, so the cloud tiles without seams.
vec2 mirrorWrap(vec2 uv) {
    return 1.0 - abs(fract(uv * 0.5) * 2.0 - 1.0);
}

/// Point sampled cloud lookup: the warp must stay texel sharp or the steps blur away.
float cloud(vec2 uv) {
    vec2 wrapped = mirrorWrap(uv);
    vec2 texel = (floor(wrapped * CLOUD_TEXELS) + 0.5) / CLOUD_TEXELS;
    return texture(Sampler0, texel).r;
}

/// Displaces a mask sample position by up to 0.0707 in UV, scrolling over time.
vec2 maskWarp(vec2 uv) {
    float scroll = Time * WARP_SCROLL;
    vec2 st = uv * WARP_STEP;
    float a = cloud(vec2(WARP_SPIN * scroll, WARP_SPIN * scroll) + st) - 0.5;
    float b = cloud(vec2(-WARP_SPIN * scroll, WARP_SPIN * scroll) + st) - 0.5;
    return vec2(WARP_SPIN * a - WARP_SPIN * b, WARP_SPIN * a + WARP_SPIN * b) * WARP_SCALE;
}

void main() {
    vec2 cell = gl_FragCoord.xy / ViewSize;
    vec2 samplePoint = cell + maskWarp(cell);

    float aspect = ScreenSize.x / ScreenSize.y;
    vec2 p = vec2(samplePoint.x * 2.0 - 1.0, (samplePoint.y * 2.0 - 1.0) / aspect);

    bool activeInside = false;
    bool activeSubtract = false;
    bool warpInside = false;
    bool warpSubtract = false;
    bool previewInside = false;
    bool previewSubtract = false;
    bool readyInside = false;
    float activeCoverage = 0.0;
    float warpCoverage = 0.0;
    float previewCoverage = 0.0;
    float readyCoverage = 0.0;

    for (int i = 0; i < MAX_ZONES; ++i) {
        if (i >= ZoneCount) {
            break;
        }

        int base4 = i * 4;
        vec4 rect = vec4(ZoneRect[base4], ZoneRect[base4 + 1], ZoneRect[base4 + 2], ZoneRect[base4 + 3]);
        vec4 xform = vec4(ZoneXform[base4], ZoneXform[base4 + 1], ZoneXform[base4 + 2], ZoneXform[base4 + 3]);
        float opacity = ZoneOpacity[i];

        vec2 centre = vec2(rect.x * 2.0 - 1.0, (rect.y * 2.0 - 1.0) / aspect);
        vec2 halfSize = vec2(rect.z * 2.0, rect.w * 2.0 * xform.y / aspect);

        vec2 d = p - centre;
        float angle = radians(xform.x);
        float ca = cos(angle);
        float sa = sin(angle);
        vec2 local = vec2(d.x * ca + d.y * sa, -d.x * sa + d.y * ca);
        bool inside = abs(local.x) <= halfSize.x && abs(local.y) <= halfSize.y;

        if (!inside) {
            continue;
        }

        bool subtract = xform.z > 0.5;
        int state = int(xform.w + 0.5);
        bool warp = ZoneKind[i] > 0.5;

        if (state == STATE_ACTIVE) {
            if (subtract) {
                // A subtract zone cuts whichever kind it lands on, its own kind is ignored.
                activeSubtract = true;
                warpSubtract = true;
            } else if (warp) {
                warpInside = true;
                warpCoverage = max(warpCoverage, opacity);
            } else {
                activeInside = true;
                activeCoverage = max(activeCoverage, opacity);
            }
        } else {
            if (subtract) {
                previewSubtract = true;
            } else {
                previewInside = true;
                previewCoverage = max(previewCoverage, opacity);

                if (state == STATE_READY) {
                    readyInside = true;
                    readyCoverage = max(readyCoverage, opacity);
                }
            }
        }
    }

    // The second kind has no preview and no warning phase, so it only ever reaches here as
    // an active zone and only fills its own channel.
    float activeValue = activeInside && !activeSubtract ? activeCoverage : 0.0;
    float warpValue = warpInside && !warpSubtract ? warpCoverage : 0.0;
    float preview = previewInside && !previewSubtract ? previewCoverage : 0.0;
    float ready = readyInside && !previewSubtract ? readyCoverage : 0.0;

    fragColor = vec4(activeValue, warpValue, preview, ready);
}
