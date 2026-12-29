// Effects: position, corner, colour, and (shape, random number, inked edge).
layout(location = 0) in vec3 aP;
layout(location = 1) in vec2 aU;
layout(location = 2) in vec4 aC;
layout(location = 3) in vec4 aK;
uniform mat4 uVP;
out vec2 vU;
out vec4 vC;
flat out vec4 vK;

void main() {
    vU = aU;
    vC = aC;
    vK = aK * 255.;
    gl_Position = uVP * vec4(aP, 1.);
}
