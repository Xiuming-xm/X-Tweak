#version 330 core

flat in vec4 outlineColor;
out vec4 fragColor;

void main() {
    if (outlineColor.a < 0.5) {
        discard;
    }
    fragColor = vec4(outlineColor.rgb, 1.0);
}
