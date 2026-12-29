// The road: position, normal and (metres from the middle, metres along, kind, half width).
layout(location = 0) in vec3 aP;
layout(location = 1) in vec3 aN;
layout(location = 2) in vec4 aU;
uniform mat4 uVP;
out vec3 vP;
out vec3 vN;
out vec4 vU;

void main() {
    vP = aP;
    vN = aN;
    vU = aU;
    gl_Position = uVP * vec4(aP, 1.);
}
