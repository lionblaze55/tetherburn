// The sky: banded colour, stars, aurora, sun, planets, clouds and far hills.
#include common
in vec2 vU;
layout(location = 0) out vec4 o0;
layout(location = 1) out vec4 o1;
uniform mat4 uInv;
uniform float uCloud, uStars, uAurora, uSunR;
uniform vec4 uPl[2];
uniform vec4 uPlC[2];
uniform vec3 uSunCol, uFar, uInk;
uniform int uFarK;

float ring2(float a, float n) {
    float x = a / 6.28318 * n;
    float i = floor(x);
    return hash(vec2(mod(i, n), n));
}

float smooth2(float a, float n) {
    float x = a / 6.28318 * n, i = floor(x), f = x - i;
    f = f * f * (3. - 2. * f);
    return mix(hash(vec2(mod(i, n), n)), hash(vec2(mod(i + 1., n), n)), f);
}

float ridge(float a, int k, float sd) {
    a = mod(a + sd, 6.28318);
    if (k == 1) {
        float h = 0.;
        float n = 26.;
        float x = a / 6.28318 * n, i = floor(x), f = x - i;
        float hh = hash(vec2(mod(i, n), sd));
        float hw = .3 + .2 * hash(vec2(mod(i, n), sd + 9.));
        float e = abs(f - .5);
        h = (hh > .35 ? 1. : 0.) * (.02 + hh * .075) * smoothstep(hw, hw - .06, e);
        float st = step(e, hw * .55) * step(.7, hh) * .028;
        return .012 + h + st + .012 * smooth2(a, 60.);
    }
    if (k == 2) return .012 + .03 * smooth2(a, 14.) + .012 * smooth2(a, 40.);
    if (k == 3) {
        float s = 0.;
        s += .075 * abs(2. * smooth2(a, 22.) - 1.);
        s += .035 * abs(2. * smooth2(a, 57.) - 1.);
        s += .012 * smooth2(a, 140.);
        return .01 + s;
    }
    if (k == 4) {
        float b = ring2(a, 120.), c = ring2(a + .02, 47.);
        return .012 + .05 * b * b + .075 * step(.72, c) * c * hash(vec2(floor(a * 30.), 2.));
    }
    return -1.;
}

float cum(float az, float n, float sd) {
    float x = az / 6.28318 * n + sd, m = 0.;
    for (int k = -1; k <= 1; k++) {
        float i = floor(x) + float(k);
        float r = hash(vec2(mod(i, n), sd));
        if (r < .42) continue;
        float f = x - i - .5;
        for (int q = 0; q < 3; q++) {
            float ox = (float(q) - 1.) * .42 * r, rr = (.34 + .22 * hash(vec2(mod(i, n) + float(q) * 7., sd + 3.))) * r;
            float dx = (f - ox) / 1.;
            m = max(m, sqrt(max(rr * rr - dx * dx, 0.)));
        }
    }
    return m;
}

void main() {
    vec4 f = uInv * vec4(vU, 1., 1.);
    vec3 d = normalize(f.xyz / f.w - uCam);
    float h = d.y, az = atan(d.z, d.x) + 3.14159;
    vec3 c = skyc(h);
    {
        float b = floor(h * 22. + noise(vec2(sin(az) * 5. + cos(az) * 3., h * 30.)) * .7) / 22.;
        c = mix(c, skyc(b), .45);
    }
    if (uStars > 0. && h > .03) {
        vec2 g = vec2(az * 46., h * 70.);
        vec2 i = floor(g);
        float r = hash(i);
        vec2 p = abs(fract(g) - .5);
        float st = step(.982, r) * step(p.x + p.y, .16 + .14 * hash(i + 3.));
        c = mix(c, vec3(1., .97, .86), st * uStars * smoothstep(.03, .2, h));
    }
    if (uAurora > 0. && h > .06) {
        float n = smooth2(az + uTime * .012, 25.) + .5 * smooth2(az - uTime * .006, 69.); // whole waves round the sky, so there is no seam
        float b = .16 + .22 * n;
        float k = smoothstep(b, b + .02, h) * smoothstep(b + .3, b + .03, h);
        float r = step(.35, smooth2(az + uTime * .003, 214.));
        c = mix(c, mix(vec3(.45, 1., .75), vec3(.65, .6, 1.), smoothstep(b, b + .25, h)), k * uAurora * (.45 + .3 * r));
    }
    {
        float s = dot(d, uSun);
        vec3 sf = normalize(vec3(uSun.x, max(uSun.y * .32, .16), uSun.z));
        s = acos(clamp(dot(d, sf), -1., 1.));
        if (uSunR > 0.) {
            c = mix(c, mix(uSunCol, uHor, .5), .28 * step(s, uSunR * 2.6));
            c = mix(c, mix(uSunCol, uHor, .25), .4 * step(s, uSunR * 1.75));
            c = mix(c, uSunCol, step(s, uSunR));
        }
    }
    for (int i = 0; i < 2; i++) {
        if (uPl[i].z <= 0.) continue;
        float pa = uPl[i].x, pe = uPl[i].y, r = uPl[i].z;
        vec3 q = vec3(cos(pe) * sin(pa), sin(pe), cos(pe) * cos(pa));
        vec3 rx = normalize(cross(vec3(0, 1, 0), q)), ry = cross(q, rx);
        if (dot(d, q) < .2) continue;
        vec2 u = vec2(dot(d, rx), dot(d, ry)) / r;
        float L = length(u);
        vec3 pc = mix(skyc(h), uPlC[i].rgb, .8);
        vec2 rr = vec2(u.x * .94 + u.y * .34, (u.y * .94 - u.x * .34) * 4.2);
        float R = length(rr);
        float ring = uPlC[i].a > .5 ? step(1.45, R) * step(R, 2.05) * (1. - step(abs(R - 1.78), .04)) : 0.;
        if (L < 1.) {
            float lt = step(.12, dot(vec3(u, sqrt(max(0., 1. - L * L))), normalize(vec3(-.55, .6, .45))));
            float b = step(.55, fract(u.y * 2.4 + u.x * .7 + .2 * noise(u * 3.)));
            vec3 k = mix(pc * .96, pc, b);
            c = mix(mix(skyc(h), k, .42), k, lt);
        }
        if (ring > 0. && (L > 1. || rr.y < 0.)) c = mix(pc, vec3(1.), .25);
    }
    if (uCloud > 0.) {
        for (int k = 0; k < 2; k++) {
            float base = k == 0 ? .17 : .085, n = k == 0 ? 9. : 15., sc = k == 0 ? .16 : .09;
            float a = az + uTime * (k == 0 ? .0016 : .0028);
            float m = cum(a, n, float(k) * 3. + 1.) * sc * uCloud * 1.5;
            float y = h - base;
            if (m > .004 && y > -.006 && y < m) {
                float t = y / m;
                float m2 = cum(a + .05, n, float(k) * 3. + 1.) * sc * uCloud * 1.5;
                vec3 cc = mix(uHor, vec3(1.), .62);
                c = y > m2 * .62 - .01 ? cc : mix(uMid, cc, .55);
            }
        }
    }
    if (uFarK > 0) {
        float r1 = ridge(az, uFarK, 1.7), r2 = ridge(az, uFarK, 4.1) * .62;
        vec3 f1 = mix(uFar, uHor, .62), f2 = mix(uFar, uHor, .32);
        if (h < r1 * 1.45) { c = f1; }
        if (h < r2 * 1.5) { c = f2; }
    }
    if (h < 0.) c = mix(c, uFarK > 0 ? mix(uFar, uHor, .32) : uHor, step(h, 0.));
    o0 = vec4(c, 1.);
    o1 = vec4(.5, .5, 0., 1.);
}
