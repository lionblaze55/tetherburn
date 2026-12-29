// The endless water (0), lava (1) or cloud (2) under a course.
#include common
in vec3 vP;
in vec3 vN;
in vec4 vC;
flat in vec4 vX;
in vec3 vL;
layout(location = 0) out vec4 o0;
layout(location = 1) out vec4 o1;
uniform vec3 uLa, uLb;
uniform int uLK;

void main() {
    vec2 p = vP.xz;
    vec3 c;
    float l = length(uCam - vP);
    if (uLK == 1) {
        float n = noise(p * .03 + uTime * .05) + .5 * noise(p * .1 - uTime * .12);
        c = mix(uLa, uLb, smoothstep(.82, .85, n));
        c = mix(c, uLa * .45, smoothstep(.42, .39, n));
    } else if (uLK == 2) {
        float n = noise(p * .008 + uTime * .012) + .5 * noise(p * .024 - uTime * .016) + .2 * noise(p * .07);
        c = mix(uLa * vec3(.84, .9, 1.), uLa, smoothstep(.72, .75, n));
        c = mix(c, uLb, smoothstep(.98, 1., n));
    } else {
        float n = noise(p * .05 + uTime * .06) + .5 * noise(p * vec2(.2, .12) - uTime * .1);
        c = uLa;
        c = mix(c, uLa * .8, smoothstep(.5, .48, n));
        c = mix(c, uLb, smoothstep(1.02, 1.05, n) * clamp(1.4 - l / 400., 0., 1.));
        c *= mix(uShade, vec3(1.), shadow(vP, vec3(0, 1, 0)) * .7 + .3);
    }
    o0 = vec4(fog(c, vP), 1.);
    o1 = vec4(.5, .5, 250. / 255., 1.);
}
