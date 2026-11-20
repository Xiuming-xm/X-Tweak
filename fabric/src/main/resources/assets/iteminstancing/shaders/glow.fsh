#version 330 core

flat in vec4 glowColor;
uniform float GlowAlpha;
out vec4 fragColor;

void main() {
    if (glowColor.a < 0.5) {
        discard;
    }
    fragColor = vec4(glowColor.rgb, glowColor.a * GlowAlpha);
}
