#version 330 core

layout(location = 0) in vec3 Position;
layout(location = 6) in vec3 Translation;
layout(location = 7) in vec4 Rotation;
layout(location = 9) in ivec2 Light;
layout(location = 10) in vec4 OutlineColor;

uniform mat4 View;
uniform mat4 Projection;
uniform vec3 Camera;
uniform int Flat;
uniform float GlowScale;

flat out vec4 glowColor;

vec3 rotatePoint(vec4 q, vec3 p) {
    return p + 2.0 * cross(q.xyz, cross(q.xyz, p) + q.w * p);
}

void main() {
    vec3 position;
    if ((Light.y & 32768) == 0) {
        vec3 restingPosition = Flat != 0 ? vec3(Position.x, -Position.z, Position.y) : Position;
        float s = Rotation.x, c = Rotation.y;
        mat3 rotation = mat3(c, 0.0, -s, 0.0, 1.0, 0.0, s, 0.0, c);
        position = rotation * (restingPosition * GlowScale) + Translation - Camera;
    } else {
        position = rotatePoint(Rotation, Position * GlowScale) + Translation - Camera;
    }
    gl_Position = Projection * View * vec4(position, 1.0);
    glowColor = OutlineColor;
}
