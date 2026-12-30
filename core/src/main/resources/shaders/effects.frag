// Shapes: 0 puff, 1 flame, 2 soft glow, 3 star, 4 ring, 5 solid, 6 round shadow, 7 see-through puff.
in vec2 vU;
in vec4 vC;
flat in vec4 vK;
layout(location = 0) out vec4 o0;
layout(location = 1) out vec4 o1;
uniform vec3 uInk;
uniform float uTime;

void main() {
    int k = int(vK.x + .5);
    float r = vK.y / 255., L = length(vU), a = vC.a, an = atan(vU.y, vU.x);
    vec3 c = vC.rgb;
    float keep = a * smoothstep(.35, .5, a); // faint things leave the ink lines behind them alone
    if (k == 0 || k == 7) {
        float e = .82 + .15 * abs(sin(an * 2.5 + r * 40.)) + .03 * sin(an * 7. - r * 20.);
        float cut = e * sqrt(a);
        if (L > cut) discard;
        float in2 = length(vU - vec2(-.22, .26)) / cut;
        c = mix(c * .72, c, step(in2, .86));
        if (vK.z > .5 && L > cut - .1) c = uInk;
        if (k == 7) {
            // smoke, not an obstacle: the road and its ink lines stay visible behind it
            float A = L > cut - .1 ? .3 : .24;
            o0 = vec4(c * A, A);
            o1 = vec4(0.);
            return;
        }
        o0 = vec4(c, 1.);
        o1 = vec4(0., 0., 0., 1.);
        return;
    }
    if (k == 1) {
        float x = abs(vU.x), y = vU.y;
        float w = 1. - y;
        float edge = pow(w, .75) * (1. - .16 * sin(y * 22. - uTime * 50. + r * 30.));
        if (x > edge) discard;
        float q = x / max(edge, .01);
        vec3 k2 = q < .45 * (1. - y * .8) ? vec3(1., 1., .94) : q < .78 ? mix(c, vec3(1.), .35) : c;
        o0 = vec4(k2 * a, a);
        o1 = vec4(0., 0., 0., keep);
        return;
    }
    if (k == 2) {
        float g = max(0., 1. - L);
        g *= g;
        o0 = vec4(c * g * a, 0.);
        o1 = vec4(0.);
        return;
    }
    if (k == 3) {
        float n = 8.;
        float s = abs(fract(an / 6.28318 * n + r) - .5) * 2.;
        float cut = mix(.42, 1., s);
        if (L > cut) discard;
        c = L > cut - .13 ? uInk : L < cut * .55 ? vec3(1.) : c;
        o0 = vec4(c * a, a);
        o1 = vec4(0., 0., 0., keep);
        return;
    }
    if (k == 4) {
        float w = .1 + .12 * a;
        if (L > 1. || L < 1. - w) discard;
        o0 = vec4(c, 1.) * min(1., a * 2.);
        o1 = vec4(0., 0., 0., keep);
        return;
    }
    if (k == 6) {
        float g = smoothstep(1., .86, L) * a;
        o0 = vec4(0., 0., 0., g);
        o1 = vec4(0.);
        return;
    }
    float e = 1.;
    if (vK.z > .5 && abs(vU.x) > .72) c = uInk;
    o0 = vec4(c * a, a);
    o1 = vec4(0., 0., 0., keep * .9);
}
