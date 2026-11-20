#version 150

// NoiseFields - noise field composite pass.
//
// Upsamples the low resolution mask and shades the reference look: the fill is the scene
// behind the zone, pushed around by the noise cloud, tinted red and mixed with a flat red
// base; on top of it sit a one cell rim and the decaying glow ring. The preview layer has
// fill and specks only, exactly like the reference disabled material.
//
// The second kind of zone shares the rim, the glow and the red filter, but its interior is
// the scene behind it offset cell by cell and warped continuously inside each cell, drawn
// opaque so the displacement reads as the picture itself moving rather than as a tint laid
// over it. It has no preview and no warning phase.
//
// While the cursor is held on an active zone the reference touch hover is drawn as well: the
// whole active layer is brightened around the touch point with a pulsing shine, and a specular
// core of noise cells is laid on top of it, both only as wide as the touch sprite.

uniform sampler2D Sampler0; // block_noise: displacement cloud, point sampled
uniform sampler2D Sampler1; // spark: highlight specks
uniform sampler2D Sampler2; // ring texture: rim and glow weight on the finer effect grid
uniform sampler2D Sampler3; // mask: compose, preview coverage, ready coverage
uniform sampler2D Sampler4; // scene snapshot at a sixth of the screen
uniform sampler2D Sampler5; // touch_hover: the round sprite the touch camera draws, bilinear
uniform sampler2D Sampler6; // fd_noise: the noise behind the specular core of the touch glow

uniform vec2 ScreenSize;
uniform vec2 MaskSize;
uniform vec2 EffectSize;
uniform float Time;
uniform float TouchTime;    // seconds, the clock the touch hover animates on
uniform int TouchCount;     // touch slots that are showing, 0 when the cursor is free
// The touch slots, four floats each: the centre in screen heights - uv * vec2(aspect, 1) - then
// the show scale, then one spares. One flat array rather than an array of vectors on purpose:
// only a plain float array of more than four elements travels as a float array through the
// game's shader programs, a shorter one is read as a vector and uploaded component wise.
uniform float TouchSlots[16];

out vec4 fragColor;

// Material parameters of the reference effect.
const vec3 FILL_COLOR = vec3(0.7132075, 0.23549296, 0.23549296);
const vec3 EDGE_COLOR = vec3(1.0, 0.33018857, 0.33018857);
const vec3 GLOW_COLOR = vec3(1.0, 0.17924517, 0.17924517);
const vec3 SPARK_TINT = vec3(1.0, 0.28490567, 0.28490567);
const vec3 DISABLED_FILL_COLOR = vec3(0.497, 0.13766898, 0.13766898);
const vec3 DISABLED_SPARK_TINT = vec3(0.31132078, 0.077830195, 0.077830195);
const vec3 SHINE_COLOR = vec3(1.0, 1.0, 1.0);

const float FILL_STRENGTH = 0.667;
const float FILL_OPACITY = 0.667;
const float EDGE_OPACITY = 0.8;
const float GLOW_INTENSITY = 0.8;
const float SPARK_MAP_OPACITY = 5.69;
const float SPARK_HUE_SHIFT = 0.2;
const float SPARK_DISPLACE_INTENSITY = 2.39;
const float DISPLACE_BLEND_INTENSITY = 0.411;
const float DISPLACE_SPEED = 1.5;
const float DISPLACE_STRENGTH = 0.15;
const vec2 DISPLACE_UV_SCALE = vec2(0.8, 0.3);
const vec2 SPARK_UV_SCALE = vec2(3.0, 1.2);
const vec2 DISABLED_DISPLACE_UV_SCALE = vec2(0.5, 0.2);
const float BACKGROUND_PIXEL_SCALE = 6.0;
const float DISABLED_SPEED = 0.3;
const float DISABLED_SPARK_OPACITY = 3.5;
const float DISABLED_SPARK_INTENSITY = 2.29;
const float SHINE_SPEED = 37.9;
const float SHINE_BRIGHTNESS = 0.12;
// The second kind of zone: one cloud sample per patch of mask cells gives the whole patch a
// single offset, so neighbouring patches jump apart, while the per pixel displacement keeps
// warping the picture inside the patch. Two cells per patch is sixteen screen pixels, fine
// enough to read as a torn picture rather than as a few big tiles, and still coarse enough
// that the picture inside a patch stays recognisable; the lookup reads the mask's own slice
// of the cloud, which is close to decorrelated over a patch of that size.
const float WARP_PATCH_CELLS = 2.0;
const vec2 WARP_CELL_UV_SCALE = vec2(2.13, 1.02);
const float WARP_CELL_STRENGTH = 0.1;
const float WARP_FINE_STRENGTH = 0.06;
const float CLOUD_TEXELS = 256.0;
// The reference red hue. The warped picture is pushed towards it rather than multiplied by it:
// a plain multiply drops the green and the blue channel and leaves a dark red monochrome that
// reads as a red wash, while keeping a quarter of the original colour leaves the scene
// recognisable through the filter, which is the whole point of warping it.
const vec3 WARP_TINT = vec3(1.0, 0.33018857, 0.33018857);
const float WARP_TINT_MIX = 0.9;
const float WARP_SCENE_MIX = 0.85;
// Head room for the specks: without it the red channel clips on a bright scene and the
// warped picture flattens into one flat red.
const float WARP_SCENE_GAIN = 0.9;
// The reference keeps its specks sparse through the branchy detail term of the red fill.
// The warped fill has no such term, so its specks are scaled explicitly: at full strength
// they wash the warped picture out.
const float WARP_SPARK_STRENGTH = 0.15;
// Opaque on purpose: the displaced picture has to replace the background, not blend with it.
const float WARP_FILL_OPACITY = 1.0;
// The reference composites its disabled fill at 0.4; over a bright Minecraft world that
// reads too faint, so the preview layer is drawn with a little more presence.
const float PREVIEW_ALPHA = 0.7;
// Sum of k^2.65 for k = 1..6, the normaliser of the reference glow weights.
const float GLOW_WEIGHT_SUM = 251.53922;

// Touch hover, from the reference material.
//
// The sprite is the reference touch camera's: 44 pixels at 100 pixels per unit, scaled to 11.5
// by the prefab and drawn by an orthographic camera of size 5, so it stands 0.506 screen
// heights tall. Its mask is rasterised at the resolution of the compose mask, which is why the
// sprite is read at a cell centre here - that is what gives its edge the same blocky steps.
const float TOUCH_SPRITE_HEIGHT = 44.0 / 100.0 * 11.5 / 10.0;
const int MAX_TOUCHES = 4;
// The smooth union of the touch points: one at a touch, zero at the radius, which is half a
// screen height, the same size as the sprite.
const float TOUCH_RADIUS = 0.5;
const float TOUCH_SDF_SMOOTHNESS = 0.47;
const float TOUCH_SDF_FALLOFF = 0.41;
// The reference drives _TouchPosShine from a script while a touch is down; this is its curve.
const float TOUCH_SHINE_BASE = 0.63;
const float TOUCH_SHINE_SWING = 0.37;
const float TOUCH_SHINE_SPEED = 43.0;
const float TOUCH_SHINE_GAIN = 2.0;
// The specular core: a cell field of random points in the touch glow colour, its cells pushed
// around by the touch noise, scaled by how far into the sprite the pixel is.
const vec3 TOUCH_NOISE_TINT = vec3(1.0, 0.0, 0.0);
const vec3 TOUCH_GLOW_COLOR = vec3(1.0, 0.0, 0.0);
const float TOUCH_GLOW_SHARE = 0.5;
const float TOUCH_NOISE_EVO_SPEED = 0.03;
const float TOUCH_NOISE_DIR_CHANGE_SPEED = 60.0;
const float TOUCH_NOISE_DISPLACE_STRENGTH = 1.0;
const float TOUCH_NOISE_RADIUS = 0.48;
const float TOUCH_NOISE_SMOOTHNESS = 1.0;
const float TOUCH_CELL_SIZE = 0.11;
const float TOUCH_CELL_SMOOTHNESS = 0.63;
const float TOUCH_CELL_FALLOFF = 0.34;
const float TOUCH_CELL_MOVE_SPEED = 9.3;
const float TOUCH_DISPLACE_SPEED = 2.9;
const float TOUCH_DISPLACE_STRENGTH = 0.08;
const float TOUCH_BACKGROUND_PIXEL_SCALE = 8.0;
const vec2 TOUCH_DISPLACE_UV_SCALE = vec2(0.55, 0.3);
const vec2 TOUCH_NOISE_UV_SCALE = vec2(1.5, 1.46);

/// Snaps a uv to the centre of a block of `scale` screen pixels, like the reference does.
vec2 blockUv(vec2 uv, float scale) {
    vec2 size = max(floor(ScreenSize / scale), vec2(1.0));
    return (floor(clamp(uv, 0.0, 1.0) * size) + 0.5) / size;
}

/// Mirrored repeat, so the cloud can be read beyond one tile without seams.
vec2 mirrorWrap(vec2 uv) {
    return 1.0 - abs(fract(uv * 0.5) * 2.0 - 1.0);
}

/// Point sampled cloud lookup at the cloud's own resolution, like the mask pass does it. The
/// snapping helper above cannot be reused for this: it clamps, which would pin every cell
/// outside the first tile to the same offset and stop the offsets moving over time.
float cloudAt(vec2 uv) {
    vec2 wrapped = mirrorWrap(uv);
    return texture(Sampler0, (floor(wrapped * CLOUD_TEXELS) + 0.5) / CLOUD_TEXELS).r;
}

/// The hue ramp the exported material builds with its fract/abs sequence.
vec3 hueVector(float hue) {
    vec3 shifted = fract(hue + vec3(1.0, 0.6666667, 0.3333333)) * 6.0 - 3.0;
    return clamp(abs(shifted) - 1.0, 0.0, 1.0);
}

/// A hash that stays stable as the cell index grows with the clock, where the sine based one
/// everyone uses would lose the bits and freeze the animation.
float hash(vec2 cell) {
    vec3 p = fract(vec3(cell.x, cell.y, cell.x + cell.y) * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

/// The touch hover mask at one fragment: the reference rasterises its sprite into a mask the
/// size of the compose mask and reads it point wise, so it is evaluated at the cell centre.
float touchHover(vec2 uv, float aspect) {
    if (TouchCount <= 0) {
        return 0.0;
    }

    vec2 cell = (floor(uv * MaskSize) + 0.5) / MaskSize;
    float value = 0.0;

    for (int i = 0; i < MAX_TOUCHES; ++i) {
        if (i >= TouchCount) {
            break;
        }

        float size = TOUCH_SPRITE_HEIGHT * TouchSlots[i * 4 + 2];

        if (size <= 0.0) {
            continue;
        }

        vec2 centre = vec2(TouchSlots[i * 4] / aspect, TouchSlots[i * 4 + 1]);
        vec2 spriteUv = vec2((cell.x - centre.x) * aspect / size + 0.5, (cell.y - centre.y) / size + 0.5);

        if (spriteUv.x < 0.0 || spriteUv.x > 1.0 || spriteUv.y < 0.0 || spriteUv.y > 1.0) {
            continue;
        }

        // The sprite multiplies its colour by its alpha and is laid over the last one, and the
        // reference quantises after every step because its mask is eight bits wide.
        float alpha = texture(Sampler5, spriteUv).a;
        value = floor(clamp(value * (1.0 - alpha) + alpha, 0.0, 1.0) * 255.0 + 0.5) / 255.0;
    }

    return value;
}

/// The smooth union of the touch points, in screen heights: one at a touch, zero one radius
/// away, with the reference's smooth minimum and its falloff power.
float touchShade(vec2 uv, vec2 displacement, float aspect) {
    if (TouchCount <= 0) {
        return 0.0;
    }

    vec2 p = (uv + displacement * DISPLACE_STRENGTH) * vec2(aspect, 1.0);
    float distance = 1.0;

    for (int i = 0; i < MAX_TOUCHES; ++i) {
        if (i >= TouchCount) {
            break;
        }

        float current = length(p - vec2(TouchSlots[i * 4], TouchSlots[i * 4 + 1]));
        float blend = max(TOUCH_SDF_SMOOTHNESS - abs(distance - current), 0.0) / TOUCH_SDF_SMOOTHNESS;
        distance = min(distance, current) - blend * blend * TOUCH_SDF_SMOOTHNESS * 0.25;
    }

    float t = clamp((distance - TOUCH_RADIUS) / (-TOUCH_RADIUS), 0.0, 1.0);
    t = t * t * (3.0 - 2.0 * t);
    return pow(t, TOUCH_SDF_FALLOFF);
}

/// The shine the reference pulses while a touch is down.
float touchShine() {
    return (TOUCH_SHINE_BASE + TOUCH_SHINE_SWING * (sin(TouchTime * TOUCH_SHINE_SPEED) * 0.5 + 0.5))
            * TOUCH_SHINE_GAIN;
}

/// The specular core of the touch glow: cells of random points, pushed around by the touch
/// noise, drawn in the touch glow colour and faded out towards the edge of the sprite.
vec3 touchCore(vec2 uv, float hover, vec2 displacement, float aspect) {
    if (hover <= 0.0) {
        return vec3(0.0);
    }

    // The sprite is read once more at the touched scene position, the way the reference
    // displaces the whole hover lookup before it samples it again.
    vec2 direction = normalize(vec2(1.0, 1.0));
    vec2 tangent = vec2(-direction.y, direction.x);
    float scroll = TouchTime / 20.0 * TOUCH_DISPLACE_SPEED;
    vec2 displaceUv = uv * TOUCH_DISPLACE_UV_SCALE;
    float sampleA = texture(Sampler0, blockUv(displaceUv + direction * scroll, TOUCH_BACKGROUND_PIXEL_SCALE)).r - 0.5;
    float sampleB = texture(Sampler0, blockUv(displaceUv + tangent * scroll, TOUCH_BACKGROUND_PIXEL_SCALE)).r - 0.5;
    vec2 pushed = uv + (direction * sampleA + tangent * sampleB) * TOUCH_DISPLACE_STRENGTH;
    float shifted = touchHover(pushed, aspect);

    // The noise direction changes every sixtieth of a second, smoothed in between.
    float frame = TouchTime * TOUCH_NOISE_DIR_CHANGE_SPEED;
    float index = floor(frame);
    float blend = fract(frame);
    blend = blend * blend * (3.0 - 2.0 * blend);
    vec2 wobble = mix(vec2(hash(vec2(index, 0.0)), hash(vec2(0.0, index))),
            vec2(hash(vec2(index + 1.0, 0.0)), hash(vec2(0.0, index + 1.0))), blend) * 2.0 - 1.0;
    vec2 noise = texture(Sampler6, mirrorWrap(uv * TOUCH_NOISE_UV_SCALE + wobble * TOUCH_NOISE_EVO_SPEED)).xy - 0.5;

    // One cell per TOUCH_CELL_SIZE screen heights, the cell centre pushed around by the noise.
    float cellSize = max(ScreenSize.y * TOUCH_CELL_SIZE, 1.0);
    vec2 cellPosition = (uv * ScreenSize.xy + noise * 2.0 * TOUCH_NOISE_DISPLACE_STRENGTH * cellSize) / cellSize;
    vec2 cell = floor(cellPosition);
    vec2 local = fract(cellPosition);

    // Every cell carries one point that wanders, hopping to a new random place
    // TOUCH_CELL_MOVE_SPEED times a second.
    float motion = TouchTime * TOUCH_CELL_MOVE_SPEED;
    float hop = floor(motion);
    float hopBlend = fract(motion);
    hopBlend = hopBlend * hopBlend * (3.0 - 2.0 * hopBlend);
    vec2 point = mix(vec2(hash(cell + hop), hash(cell + hop + 17.0)),
            vec2(hash(cell + hop + 1.0), hash(cell + hop + 18.0)), hopBlend);
    float distance = length(local - point);
    float t = clamp((distance - TOUCH_CELL_FALLOFF) / TOUCH_CELL_SMOOTHNESS, 0.0, 1.0);
    t = t * t * (3.0 - 2.0 * t);

    // The reference scales the core by how far into the sprite the pixel sits, remapped around
    // _NoiseRadius with a smoothness of one.
    float window = clamp((shifted + (TOUCH_NOISE_SMOOTHNESS - TOUCH_NOISE_RADIUS))
            / (2.0 * TOUCH_NOISE_SMOOTHNESS), 0.0, 1.0);
    window = window * window * (3.0 - 2.0 * window);

    vec3 core = t * (TOUCH_NOISE_TINT + vec3(1.0)) * window;
    vec3 tint = TOUCH_GLOW_COLOR * clamp(shifted, 0.0, 1.0);
    tint = tint * tint * (3.0 - 2.0 * tint);

    // The dark and bright branches of the reference combine, then its flat share of the tint.
    vec3 dark = vec3(1.0) - 2.0 * (vec3(1.0) - core) * (vec3(1.0) - tint);
    vec3 bright = 2.0 * core * tint;
    return clamp(mix(dark, bright, step(vec3(0.5), core)), 0.0, 1.0) + tint * TOUCH_GLOW_SHARE;
}

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;

    // The fill reads the exact mask texel so the staircase survives. The rim is sampled on
    // the finer effect grid, where it is only half a mask cell wide, and the glow reads the
    // raw coordinate so its weights interpolate into a soft halo.
    vec4 mask = texture(Sampler3, (floor(uv * MaskSize) + 0.5) / MaskSize);
    float compose = mask.r;
    float warp = mask.g;
    float previewMask = mask.b;
    float readyMask = mask.a;
    float edgeMask = texture(Sampler2, (floor(uv * EffectSize) + 0.5) / EffectSize).g;
    float glow = texture(Sampler2, uv).b;
    // Both kinds share the rim and the glow, so the ring grows around whichever is present.
    float anyCoverage = max(compose, warp);

    vec2 direction = normalize(vec2(1.0, 1.0));
    vec2 tangent = vec2(-direction.y, direction.x);
    float scroll = Time * DISPLACE_SPEED;

    // Two point samples of the cloud drive the fill, the scene warp and the specks.
    vec2 displaceUv = uv * DISPLACE_UV_SCALE;
    float sampleA = texture(Sampler0, blockUv(displaceUv + direction * scroll, BACKGROUND_PIXEL_SCALE)).r;
    float sampleB = texture(Sampler0, blockUv(displaceUv + tangent * scroll, BACKGROUND_PIXEL_SCALE)).r;
    vec2 displacement = direction * (sampleA - 0.5) + tangent * (sampleB - 0.5);
    float displaceAverage = (sampleA + sampleB) * 0.5;

    // The fill is the scene behind the zone, displaced by the noise and pushed towards red.
    vec3 scene = texture(Sampler4, blockUv(uv + displacement * DISPLACE_STRENGTH, BACKGROUND_PIXEL_SCALE)).rgb;
    float sparkValue = texture(Sampler1, uv * SPARK_UV_SCALE + displacement * SPARK_DISPLACE_INTENSITY).r;
    vec3 sparkScaled = displaceAverage * sparkValue * SPARK_TINT * SPARK_MAP_OPACITY;

    // The exported detail term is a branch on the scene: dark scenes contribute nothing
    // (so the fill stays a dark red), bright scenes only light up through the specks.
    float sceneMax = max(scene.r, max(scene.g, scene.b));
    float sceneMin = min(scene.r, min(scene.g, scene.b));
    float sceneMid = scene.r + scene.g + scene.b - sceneMax - sceneMin;
    vec3 sparkLayer = clamp(sparkScaled, 0.0, 1.0);
    float hueAmount = clamp(sceneMid + sparkScaled.g * SPARK_HUE_SHIFT, 0.0, 1.0);
    vec3 sceneTerm = clamp(sceneMax * (vec3(1.0) + hueVector(fract(sparkScaled.r * SPARK_HUE_SHIFT + sceneMid)) * hueAmount), 0.0, 1.0);
    vec3 darkBranch = 1.0 - 2.0 * (1.0 - sceneTerm) * (1.0 - sparkLayer) - 2.0 * sceneTerm * sparkLayer;
    vec3 brightBranch = 2.0 * sceneTerm * sparkLayer;
    vec3 detail = clamp(mix(darkBranch, brightBranch, step(vec3(0.5), sceneTerm)), 0.0, 1.0);

    vec3 base = FILL_COLOR - displaceAverage * DISPLACE_BLEND_INTENSITY;
    vec3 fill = mix(base, detail, FILL_STRENGTH);

    // Second kind: the same cloud, sampled once per patch of mask cells, so every patch of the
    // shape carries its own constant offset while the fine term keeps warping inside it.
    vec2 patchUv = (floor(uv * MaskSize / WARP_PATCH_CELLS) + 0.5) * WARP_PATCH_CELLS / MaskSize;
    vec2 patchCloud = patchUv * WARP_CELL_UV_SCALE;
    float cellA = cloudAt(patchCloud + direction * scroll);
    float cellB = cloudAt(patchCloud + tangent * scroll);
    vec2 cellOffset = (direction * (cellA - 0.5) + tangent * (cellB - 0.5)) * WARP_CELL_STRENGTH;
    vec2 warpUv = uv + cellOffset + displacement * WARP_FINE_STRENGTH;
    vec3 warpedScene = texture(Sampler4, blockUv(warpUv, BACKGROUND_PIXEL_SCALE)).rgb;
    vec3 filtered = mix(warpedScene, warpedScene * WARP_TINT, WARP_TINT_MIX);
    vec3 warpFill = mix(FILL_COLOR, filtered * WARP_SCENE_GAIN, WARP_SCENE_MIX)
            + clamp(sparkScaled, 0.0, 1.0) * WARP_SPARK_STRENGTH;

    // Preview layer: dim fill and specks only, no rim and no glow.
    float previewScroll = Time * DISABLED_SPEED;
    vec2 previewUv = uv * DISABLED_DISPLACE_UV_SCALE;
    float previewA = texture(Sampler0, blockUv(previewUv + direction * previewScroll, BACKGROUND_PIXEL_SCALE)).r;
    float previewB = texture(Sampler0, blockUv(previewUv + tangent * previewScroll, BACKGROUND_PIXEL_SCALE)).r;
    vec2 previewDisplacement = direction * (previewA - 0.5) + tangent * (previewB - 0.5);
    float previewSpark = texture(Sampler1, uv * SPARK_UV_SCALE + previewDisplacement * DISABLED_SPARK_INTENSITY).r;
    vec3 previewFill = DISABLED_FILL_COLOR
            + DISABLED_SPARK_TINT * (previewSpark * DISABLED_SPARK_OPACITY * (previewA + previewB) * 0.5);
    // The warning blink flashes twice per cycle, as the reference draws it in two branches.
    previewFill += SHINE_COLOR * (SHINE_BRIGHTNESS * 2.0 * (1.0 + 0.5 * sin(Time * SHINE_SPEED)) * readyMask);

    float glowAlpha = glow * GLOW_INTENSITY * (1.0 - clamp(edgeMask + anyCoverage, 0.0, 1.0));
    float edgeAlpha = edgeMask * EDGE_OPACITY;

    // The reference material emits premultiplied color: the rim keeps its full brightness
    // instead of being scaled by its own opacity, which is what makes it read as a highlight.
    // The exported material emits the fill at full strength and carries its opacity in
    // alpha, then adds the rim and the glow premultiplied on top of it.
    // Where both kinds overlap the warped picture wins, which is why it also drives alpha:
    // at full opacity the background is replaced outright and the rim and the glow still sit
    // on top of the color, unscaled.
    vec3 color = mix(fill * compose, warpFill * warp, warp) + EDGE_COLOR * edgeAlpha + GLOW_COLOR * glowAlpha;
    float alpha = mix(compose * FILL_OPACITY, warp * WARP_FILL_OPACITY, warp) + edgeAlpha + glowAlpha;

    // The touch hover sits on the active layer only, and only while the cursor is held: the
    // whole layer is brightened around the touch point with the pulsing shine, and the specular
    // core is added on top of it. It is premultiplied like the rim, so it also reaches past the
    // edge of the zone under the sprite, which is what the reference does.
    float aspect = ScreenSize.x / ScreenSize.y;
    float hover = touchHover(uv, aspect);
    color *= 1.0 + touchShade(uv, displacement, aspect) * touchShine();
    color += touchCore(uv, hover, displacement, aspect);

    // Preview layer over the active one, still premultiplied.
    float previewAlpha = PREVIEW_ALPHA * previewMask;
    color = color + previewFill * previewAlpha * (1.0 - clamp(alpha, 0.0, 1.0));
    alpha = max(alpha, previewAlpha);

    // A showing sprite keeps the pixel alive on its own, the way it counts towards the mask the
    // reference tests before it discards.
    if (alpha <= 0.004 && hover <= 0.004) {
        discard;
    }

    fragColor = vec4(clamp(color, 0.0, 1.0), clamp(alpha, 0.0, 1.0));
}
