// Scenery and loose things: position, normal, colour (alpha is glow) and extras (surface, object number, shade).
layout(location = 0) in vec3 aP;
layout(location = 1) in vec4 aN;
layout(location = 2) in vec4 aC;
layout(location = 3) in vec4 aX;
uniform mat4 uVP, uM;
out vec3 vP;
out vec3 vN;
out vec4 vC;
flat out vec4 vX;
out vec3 vL;

void main() {
    vL = aP;
    vec4 w = uM * vec4(aP, 1.);
    vP = w.xyz;
    vN = mat3(uM) * aN.xyz;
    vC = aC;
    vX = aX;
    gl_Position = uVP * w;
}
