// Pods and pilots: paint patterns, wear, decals, metal and glass, in flat comic shades.
#include common
in vec3 vP, vN, vL, vLN;
flat in int vCh;
layout(location = 0) out vec4 o0;
layout(location = 1) out vec4 o1;
uniform vec3 uC1, uC2, uC3, uHelmet, uCanopy, uGlowC, uSkin, uEye, uHair;
uniform float uRough, uMetal, uClear, uPearl, uWear, uGrime, uPatS, uPatA, uDmg, uPart, uPilot, uFlash, uThin;
uniform int uPat;
uniform sampler2D uDecal;
uniform vec4 uDecalR;

float mask(vec3 L) {
    vec2 p = L.xz;
    float ca = cos(uPatA), sa = sin(uPatA);
    vec2 q = vec2(ca * p.x - sa * p.y, sa * p.x + ca * p.y) / uPatS;
    float y = L.y / uPatS;
    if (uPat == 0) return 0.;
    if (uPat == 1) return step(abs(q.x), .14);
    if (uPat == 2) return step(abs(abs(q.x) - .2), .07);
    if (uPat == 3) {
        vec2 g = floor(q * 3.);
        return mod(g.x + g.y + floor(y * 3.), 2.);
    }
    if (uPat == 4) {
        float w = noise(vec2(q.x * 5., q.y * 1.2)) * 1.1 + noise(vec2(q.x * 14., q.y * 2.)) * .35;
        return step(q.y * .45 + .25, w - .35);
    }
    if (uPat == 5) {
        float c = fract((q.y + abs(q.x) * 1.4) * 1.5);
        return step(c, .42);
    }
    if (uPat == 6) {
        float c = fract((q.y + q.x + y) * 1.8);
        return step(c, .5);
    }
    if (uPat == 7) {
        float n = noise(q * 2.6) + .5 * noise(q * 6. + 3.);
        return step(.82, n);
    }
    if (uPat == 8) {
        vec2 g = floor(q * 7.);
        return step(.6, hash(g + floor(y * 7.)));
    }
    if (uPat == 9) {
        float a = fract(q.x * 1.3 + q.y * 2. + y * .6), b = fract(q.x * 2. - q.y * 1.1 + .3);
        return step(a, .34) + step(b, .2) > 0.5 ? 1. : 0.;
    }
    if (uPat == 10) return smoothstep(-1.6, 1.6, q.y);
    if (uPat == 11) return step(fract(q.y * 1.6), .28);
    if (uPat == 12) {
        vec2 g = q * vec2(4., 3.);
        g.x += .5 * mod(floor(g.y), 2.);
        vec2 f = fract(g) - .5;
        return step(length(f), .42) * step(.0, f.y);
    }
    if (uPat == 13) {
        float tx = abs(fract(q.y * 2.) - .5) * .5;
        return step(y, -.05 + tx);
    }
    if (uPat == 14) {
        float zz = abs(fract(q.y * .9) - .5) * 1.2;
        return step(abs(q.x - zz + .3), .12);
    }
    if (uPat == 15) {
        vec2 f = fract(q * 2.6) - .5;
        return step(length(f), .28);
    }
    if (uPat == 16) {
        float w = sin(q.y * 7. + noise(q * 3.) * 4. + abs(q.x) * 3.);
        return step(.55, w) * step(.2, noise(q * 2. + 5.));
    }
    if (uPat == 17) {
        vec2 g = q * 5.;
        vec2 i = floor(g), f = fract(g);
        float h = hash(i);
        float l = h < .5 ? step(abs(f.x - .5), .07) : step(abs(f.y - .5), .07);
        return max(l, step(length(f - .5), .14) * step(.7, h));
    }
    if (uPat == 18) return step(.5, fract(q.y * 1.3 + sin(q.x * 6. + y * 3.) * .18));
    if (uPat == 19) {
        vec2 g = q * vec2(4., 4.62);
        g.x += .5 * mod(floor(g.y), 2.);
        vec2 f = abs(fract(g) - .5);
        return step(.42, max(f.x * 1.5 + f.y * .86, f.y * 1.73));
    }
    return 0.;
}

// Pods too close to the camera are printed in halftone dots, so the road shows between them.
void halftone() {
    vec2 q = mat2(.707, -.707, .707, .707) * gl_FragCoord.xy / 5., f = fract(q) - .5;
    if (length(f) > .74 * sqrt(1. - uThin)) discard;
}

void main() {
    if (uThin > .02) halftone();
    vec3 N = normalize(vN), V = normalize(uCam - vP);
    if (dot(N, V) < 0.) N = -N;
    vec3 a;
    float metal = 0., gloss = 0., em = 0.;
    bool body = vCh <= 2;
    if (body) {
        a = vCh == 0 ? mix(uC1, uC2, mask(vL)) : vCh == 1 ? uC2 : uC3;
        if (vCh == 0 && uDecalR.w > 0. && uPilot < .5) {
            vec2 uv = vec2((vL.z - uDecalR.x) / (uDecalR.y * 2.) * sign(vL.x + 1e-5), (vL.y - uDecalR.z) / uDecalR.y) + .5;
            if (abs(vLN.x) > .3 && uv.x > 0. && uv.x < 1. && uv.y > 0. && uv.y < 1.) {
                vec4 d = texture(uDecal, vec2(uv.x, 1. - uv.y));
                a = mix(a, d.rgb, step(.5, d.a));
            }
        }
        if (uPilot < .5) {
            metal = uMetal;
            gloss = uClear * .7 + (1. - uRough) * .4;
            float wn = noise(vL.xz * 6. + vL.y * 5.) * .65 + noise(vL.xz * 19. + vL.y * 11.) * .35;
            float w = step(1.04 - uWear * .62, wn);
            a = mix(a, vec3(.72, .68, .66), w);
            float g = noise(vL.xz * 2.2 + vL.y * 3.);
            a *= 1. - .42 * uGrime * step(.55 - uGrime * .25, g * .6 + .4 - .4 * vLN.y);
            if (uPearl > 0.) {
                float k = 1. - max(dot(N, V), 0.);
                a = mix(a, a.gbr * 1.15, step(.42, k) * uPearl * .6);
            }
        } else {
            gloss = .1;
        }
    } else if (vCh == 3) {
        a = uPilot > .5 ? vec3(.2, .17, .24) : vec3(.19, .17, .25);
        gloss = .25;
    } else if (vCh == 4) {
        a = uGlowC;
        em = 1.;
    } else if (vCh == 5) {
        a = uCanopy;
        gloss = 1.;
    } else if (vCh == 6) {
        a = vec3(.74, .74, .8);
        metal = .9;
    } else if (vCh == 7) {
        a = uHelmet;
        gloss = .8;
    } else if (vCh == 8) {
        a = uSkin;
        gloss = .12;
    } else if (vCh == 9) {
        a = uEye;
        gloss = 1.;
    } else if (vCh == 10) {
        a = vec3(1., .98, .94);
        gloss = .4;
    } else if (vCh == 11) {
        a = uHair;
        gloss = .25;
    } else a = vec3(.32, .08, .12);
    if (uDmg > 0. && uPilot < .5) {
        float n = noise(vL.xz * 2.6 + vL.y * 3.7) + .35 * noise(vL.xz * 9. + vL.y * 7.);
        float s = step(1.3 - uDmg * .75, n);
        a = mix(a, vec3(.12, .09, .12), s);
        metal *= 1. - s;
        gloss *= 1. - s;
    }
    // and in plain colours, so that a crowd of them stays easy on the eye
    a = mix(a, uC1, clamp(uThin * 1.4, 0., .85));
    metal *= 1. - clamp(uThin * 1.6, 0., 1.);
    float d = dot(N, uSun), sh = shadow(vP, N);
    float li = smoothstep(.02, .07, d) * sh;
    vec3 R = reflect(-V, N);
    if (metal > .3) {
        float y = R.y + .08 * noise(vL.zz * 2. + vL.x);
        vec3 m = y > .42 ? vec3(1.12) : y > .1 ? vec3(.98) : y > -.06 ? vec3(.42, .4, .5) : y > -.5 ? vec3(.72, .68, .76) : vec3(.55, .5, .62);
        a = mix(a, a * m * 1.05, metal);
    }
    vec3 c = a * mix(uShade * (.9 + .14 * N.y), uSunC * (.96 + .12 * step(.7, d)), li);
    c += a * .12 * step(.25, dot(N, normalize(vec3(-uSun.x, .25, -uSun.z)))) * (1. - li);
    vec3 H = normalize(uSun + V);
    float sp = step(.968 - .03 * gloss, dot(N, H)) * gloss * max(sh, .35);
    c = mix(c, vec3(1.), sp * .85);
    float rim = step(.74, 1. - max(dot(N, V), 0.)) * step(0., N.y + .25);
    c = mix(c, mix(uHor, vec3(1.), .5), rim * (uPilot > .5 ? .16 : .3));
    if (vCh == 5) {
        float g = R.y + R.x * .35;
        c = mix(uCanopy * .5, uCanopy, step(.1, g));
        c = mix(c, vec3(1.), step(.42, g) * step(g, .6) * .9);
    }
    if (em > .5) c = mix(a * 1.05, vec3(1.), .12 + .1 * sin(uTime * 7.));
    c = mix(c, vec3(1.), uFlash);
    o0 = vec4(fog(c, vP), 1.);
    o1 = gb(N, (uPart + float(vCh) * 5.) / 255., uThin > .02 ? 1. : 0.);
}
