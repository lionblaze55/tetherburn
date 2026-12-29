// Pods and pilots: position, normal and what the vertex is made of (gfx/Mesh.kt, Mat).
layout(location = 0) in vec3 aP;
layout(location = 1) in vec3 aN;
layout(location = 2) in float aC;
uniform mat4 uVP, uM;
out vec3 vP, vN, vL, vLN;
flat out int vCh;

void main() {
    vL = aP;
    vLN = aN;
    vec4 w = uM * vec4(aP, 1.);
    vP = w.xyz;
    vN = mat3(uM) * aN;
    vCh = int(aC + .5);
    gl_Position = uVP * w;
}
