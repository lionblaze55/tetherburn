// Depth from the sun.
layout(location = 0) in vec3 aP;
uniform mat4 uVP, uM;

void main() { gl_Position = uVP * uM * vec4(aP, 1.); }
