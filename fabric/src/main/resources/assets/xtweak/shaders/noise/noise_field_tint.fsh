#version 150

// 污染：全屏泛红叠加。
//
// alpha 由「视线多正对目标」决定（GlitchState.redStrength），这一层画在噪域 composite
// 之前，所以只会把画面染色，不会把噪域本身的颜色洗淡。

uniform vec2 ScreenSize;
uniform float RedAlpha;

out vec4 fragColor;

const vec3 RED = vec3(0.62, 0.03, 0.03);

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    vec2 centred = uv * 2.0 - 1.0;
    // 中心略浓、边缘略淡，避免整屏糊成一块死红。
    float falloff = clamp(1.0 - dot(centred, centred) * 0.55, 0.45, 1.0);
    float alpha = clamp(RedAlpha * falloff, 0.0, 1.0);

    fragColor = vec4(RED * alpha, alpha);
}
