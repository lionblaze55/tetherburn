// One triangle over the whole screen.
uniform float uZ;
out vec2 vU;

void main() {
    vec2 p = vec2((gl_VertexID & 1) * 4 - 1, (gl_VertexID & 2) * 2 - 1);
    vU = p;
    gl_Position = vec4(p, uZ, 1.);
}
