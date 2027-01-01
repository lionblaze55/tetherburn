// Flat colour with a pattern for each kind of surface (gfx/world/WorldMesh.kt, Surface), then light, shadow and fog.
#include common
in vec3 vP;
in vec3 vN;
in vec4 vC;
flat in vec4 vX;
in vec3 vL;
layout(location = 0) out vec4 o0;
layout(location = 1) out vec4 o1;
uniform vec3 uWall2, uGround2, uInk;
uniform vec4 uTint;
uniform float uIdOff;

void main() {
    vec3 N = normalize(vN);
    vec3 E = uCam - vP;
    float l = length(E);
    if (dot(N, E) < 0.) N = -N;
    int t = int(vX.x * 255. + .5);
    float em = vC.a, near = clamp(1.3 - l / 240., 0., 1.);
    vec3 c = vC.rgb;
    vec3 P = vP;
    if (t == 1) {
        float w = noise(P.xz * .05) * 2.6 + noise(P.xz * .21) * .8, y = P.y * .36 + w, b = fract(y), h = hash(vec2(floor(y), 7.));
        c = mix(c, uWall2, step(.6, h) * .8);
        c *= .9 + .16 * hash(vec2(floor(y), 3.));
        c *= 1. - .26 * step(b, .1) * near;
        vec2 tg = vec2(-N.z, N.x);
        float al = dot(P.xz, tg);
        float cr = noise(vec2(al * .7, P.y * .045 + floor(y) * 3.));
        c *= 1. - .26 * smoothstep(.05, .02, abs(cr - .5)) * step(abs(N.y), .6) * clamp(1.2 - l / 90., 0., 1.);
    } else if (t == 2) {
        float n = noise(P.xz * .045) + .4 * noise(P.xz * .2);
        c = mix(c, uGround2, smoothstep(.72, .74, n));
        float r = noise(vec2(P.x * .25 + P.z * .05, P.z * 1.1 + sin(P.x * .12) * 2.));
        c *= 1. - .13 * step(.8, r) * near;
    } else if (t == 3) {
        float n = noise(P.xz * .8 + P.y * .9) + .5 * noise(P.xz * 2.1 - P.y * 1.7);
        c = mix(c * .86, c * 1.12, smoothstep(.72, .78, n + N.y * .28));
    } else if (t == 4) {
        if (abs(N.y) < .5) {
            vec2 u = vec2(dot(P.xz, vec2(-N.z, N.x)), P.y);
            vec2 g = floor(u / vec2(2.3, 3.1)), f = fract(u / vec2(2.3, 3.1));
            float h = hash(g + floor(vX.z * 97.));
            float lit = step(.62, h) * step(.16, f.x) * step(f.x, .84) * step(.24, f.y) * step(f.y, .8);
            vec3 wc = h > .9 ? vec3(.34, .95, .88) : h > .75 ? vec3(1., .84, .45) : vec3(1., .6, .3);
            float dark = step(.16, f.x) * step(f.x, .84) * step(.24, f.y) * step(f.y, .8);
            c = mix(c, c * .62, dark * (1. - lit) * .8);
            float fr = clamp(1.5 - l / 420., .25, 1.);
            c = mix(c, wc, lit * fr);
            em = max(em, lit * fr);
        }
    } else if (t == 5) {
        vec2 u = abs(N.y) > .6 ? P.xz : vec2(dot(P.xz, vec2(-N.z, N.x)), P.y);
        vec2 f = abs(fract(u * .42) - .5);
        float ln = step(.47, max(f.x, f.y));
        c *= 1. - .22 * ln * near;
        float n = noise(u * .35 + 3.);
        c *= .93 + .13 * step(.55, n);
    } else if (t == 6) {
        float f = fract(dot(N, vec3(3.1, 2.3, 1.7)));
        c = mix(c * .72, mix(c, vec3(1.), .45), step(.5, f));
        float g = dot(normalize(E), N);
        c = mix(c, vec3(1.), step(.93, g) * .5);
    } else if (t == 8) {
        float n = noise(P.xz * .09 + vec2(uTime * .12, -uTime * .09) - P.y * .05) + .5 * noise(P.xz * .27 - uTime * .16);
        c = mix(c, vec3(1., .86, .35), smoothstep(.86, .89, n));
        c = mix(c, c * .5, smoothstep(.45, .42, n));
        em = 1.;
    } else if (t == 10) {
        c = mix(c, vec3(1.), .75 * step(.62, fract(vX.z - uTime * 1.7)));
        em = 1.;
    } else if (t == 11) {
        float s = fract(P.y * .55 + P.x * .07 + P.z * .07);
        c = mix(c, mix(c, vec3(1.), .8), step(.72, s));
    }
    else if (t == 12) { // a stain or a stream: glow says how far in from its edge we are, shade that it runs
        float k = em + (noise(P.xz * .2) - .5) * .6 + (noise(P.xz * .8) - .5) * .16;
        if (k < .3) discard;
        bool runs = vX.z > .5;
        float n = noise(P.xz * .11 + (runs ? uTime * .5 : 0.)) + .5 * noise(P.xz * .4 - (runs ? uTime * .8 : 0.));
        c = runs ? mix(c, c * 1.28, smoothstep(.86, .89, n)) : mix(c, c * .88, smoothstep(.8, .83, n));
        c = mix(c, runs ? vec3(.9, 1., 1.) : c * 1.16, step(k, runs ? .36 : .4) * .7);
        em = runs ? .4 : 0.;
    }
    c = mix(c, uTint.rgb, uTint.a);
    float d = dot(N, uSun), s = d > .0 ? shadow(P, N) : 0.;
    float li = smoothstep(.03, .09, d) * s;
    vec3 sh = uShade * (.86 + .2 * N.y);
    vec3 lit = c * mix(sh, uSunC * (.94 + .1 * step(.72, d)), li);
    lit = mix(lit, c * 1.08, em);
    o0 = vec4(fog(lit, P), 1.);
    o1 = gb(N, vX.y + uIdOff, t == 8 ? .85 : vX.w);
}
