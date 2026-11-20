#version 150

// Full-screen pass: the fragment shader works entirely in framebuffer pixels, so the
// quad is submitted directly in clip space and no texture coordinates are needed.

in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
