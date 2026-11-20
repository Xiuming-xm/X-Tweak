#version 330 core

layout(location = 0) in vec3 Position;
layout(location = 6) in vec3 Translation;
layout(location = 7) in vec2 Rotation;
layout(location = 10) in vec4 OutlineColor;

uniform mat4 View;
uniform mat4 Projection;
uniform vec3 Camera;
uniform float GlowScale;

flat out vec4 glowColor;

void main() {
    float s = Rotation.x, c = Rotation.y;
    mat3 rotation = mat3(c, 0.0, -s, 0.0, 1.0, 0.0, s, 0.0, c);
    vec3 position = rotation * (Position * GlowScale) + Translation - Camera;
    gl_Position = Projection * View * vec4(position, 1.0);
    glowColor = OutlineColor;
}
