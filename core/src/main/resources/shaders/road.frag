// Road surface, painted lines and arrows, curbs and the finish line. uKind is 0 dirt, 1 panels, 2 planks.
#include common
in vec3 vP;
in vec3 vN;
in vec4 vU;
layout(location = 0) out vec4 o0;
layout(location = 1) out vec4 o1;
uniform vec3 uRoad, uRoad2, uCurbA, uCurbB, uInk, uWall;
uniform float uLen;
uniform int uKind;

void main() {
    vec3 N = normalize(vN);
    vec3 E = uCam - vP;
    float l = length(E);
    if (dot(N, E) < 0.) N = -N;
    float t = floor(vU.z + .3), kv = (vU.z - t) / .4, d = vU.x, s = vU.y, hw = vU.w, near = clamp(1.25 - l / 200., 0., 1.);
    vec3 c;
    float id = 3. / 255., nl = 0.;
    if (t < .5) {
        float a = abs(d);
        float p = noise(vec2(d * .22, s * .03)) + .35 * noise(vP.xz * .35);
        c = mix(uRoad, uRoad2, smoothstep(.72, .74, p));
        float gr = smoothstep(.55, .0, abs(a - hw * .3) - .8);
        c = mix(c, uRoad2 * .9, gr * (.45 + .35 * step(.45, noise(vec2(d * 2.6, s * .035)))));
        if (uKind == 1) {
            float j = abs(fract(s / 9.) - .5);
            c *= 1. - .3 * step(.492, j) * near;
            float q = abs(fract(d / 6.) - .5);
            c *= 1. - .22 * step(.488, q) * near;
        } else if (uKind == 2) {
            float j = fract(s / 1.5);
            c *= 1. - .32 * step(.93, j) * near;
            c *= .92 + .13 * hash(vec2(floor(s / 1.5), 4.));
        } else {
            float cr = noise(vec2(d * .55 + 3., s * .2));
            c *= 1. - .24 * smoothstep(.022, .0, abs(cr - .5)) * near;
            float st = noise(vec2(d * 3.4, s * .06));
            c = mix(c, c * 1.09, step(.76, st) * near);
        }
        float ln = step(abs(a - hw + 1.25), .16);
        c = mix(c, uCurbA, ln * .9);
        if (abs(kv) > .42) {
            float u = d / hw;
            float w = step(abs(u), .42);
            float ch = step(abs(fract(s / 13. - abs(u) * .55) - .5), .1);
            c = mix(c, uCurbA, ch * w * step(.42, abs(kv)) * .55);
        } else {
            float da = step(fract(s / 18.), .33) * step(a, .17);
            c = mix(c, uCurbA, da * .7);
        }
        float sg = mod(s + 3., uLen);
        if (sg < 7.) {
            vec2 g = floor(vec2(d / 1.75, sg / 1.75));
            c = mod(g.x + g.y, 2.) < .5 ? vec3(1., .97, .9) : uInk;
        }
    } else if (t < 2.5) {
        float b = step(.5, fract(s / 7.));
        c = mix(uCurbA, uCurbB, b);
        id = (4. + b) / 255.;
        nl = clamp(l / 220. - .2, 0., .8);
    } else {
        c = uWall * (t > 3.5 ? .62 : .8);
        if (t > 3.5) c *= 1. - .3 * step(.84, fract(s / 6.)) * near; // ribs under it
        id = 6. / 255.;
    }
    float df = dot(N, uSun), sh = df > 0. ? shadow(vP, N) : 0., li = smoothstep(.02, .08, df) * sh;
    vec3 r = c * mix(uShade, uSunC, li);
    if (uKind == 1 && t < .5) {
        vec3 R = reflect(-E / l, N);
        r = mix(r, skyc(R.y), .22 * pow(1. - max(dot(N, E / l), 0.), 2.));
    }
    o0 = vec4(fog(r, vP), 1.);
    o1 = gb(N, id, nl);
}
