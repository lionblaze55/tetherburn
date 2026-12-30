// Draws ink lines where depth, normals or object numbers jump, then speed streaks, the Tetherburn glow and the hurt edge.
in vec2 vU;
out vec4 o;
uniform highp sampler2D uC, uN, uD;
uniform vec2 uPx, uB;
uniform vec3 uInk;
uniform float uW, uSpeed, uTB, uTime, uHurt, uAsp;

float iz(vec2 p) { return (texture(uD, p).r * 2. - 1. + uB.x) / uB.y; }

float h1(float x) { return fract(sin(x * 127.1) * 43758.5453); }

void main() {
    vec2 p = vU * .5 + .5, dx = vec2(uPx.x * uW, 0.), dy = vec2(0., uPx.y * uW);
    vec3 c = texture(uC, p).rgb;
    vec2 q = vec2(vU.x * uAsp, vU.y);
    float R = length(q) / length(vec2(uAsp, 1.)) * 2.24; // 0 in the middle, 2.24 in the corners of any screen
    if (uSpeed > .02) {
        vec2 dir = vU * uSpeed * .024 * smoothstep(.85, 1.9, R);
        if (dot(dir, dir) > 1e-8) {
            c = (c * 2. + texture(uC, p - dir * .25).rgb + texture(uC, p - dir * .5).rgb + texture(uC, p - dir * .75).rgb +
                 texture(uC, p - dir).rgb) /
                6.;
        }
    }
    vec4 n = texture(uN, p);
    float z = iz(p);
    vec4 a = texture(uN, p + dx), b = texture(uN, p - dx), e = texture(uN, p + dy), f = texture(uN, p - dy);
    // halftone dots (1) get no lines, and neither does what shows between them
    float l1 = max(a.a, b.a) > .95 ? 0. : abs(iz(p + dx) + iz(p - dx) - 2. * z) / max(z, 1e-6);
    float l2 = max(e.a, f.a) > .95 ? 0. : abs(iz(p + dy) + iz(p - dy) - 2. * z) / max(z, 1e-6);
    float ed = smoothstep(.05, .11, max(l1, l2));
    float dist = 1. / max(z, 1e-6);
    float ok = 1. - n.a;
    float nd = 0., idd = 0.;
    nd = max(max(a.a < .5 ? length(a.xy - n.xy) : 0., b.a < .5 ? length(b.xy - n.xy) : 0.),
             max(e.a < .5 ? length(e.xy - n.xy) : 0., f.a < .5 ? length(f.xy - n.xy) : 0.));
    idd =
        max(max(a.a < .5 ? abs(a.z - n.z) : 0., b.a < .5 ? abs(b.z - n.z) : 0.), max(e.a < .5 ? abs(e.z - n.z) : 0., f.a < .5 ? abs(f.z - n.z) : 0.));
    float cr = smoothstep(.2, .3, nd) * clamp(1.35 - dist / 110., 0., 1.) * .85, ii = step(.0015, idd) * clamp(1.4 - dist / 140., 0., 1.);
    float k = max(max(ed * clamp(1.5 - dist / 700., .0, 1.), cr), ii) * ok;
    c = mix(c, mix(uInk, c * .55, clamp(dist / 520., 0., .8)), k);
    if (uSpeed > .02) {
        float an = atan(q.y, q.x) * 22., i = floor(an), fr = abs(fract(an) - .5);
        float t = floor(uTime * 24.);
        float r = h1(i + t * 7.3);
        float st = smoothstep(1.3 + .35 * h1(i * 3. + t) - uSpeed * .1, 2.2, R);
        float w = st * .42;
        float ln = step(.62 - .2 * uSpeed, r) * step(fr, w * .5) * step(.001, st);
        c = mix(c, mix(vec3(1.), vec3(1., .86, .3), uTB), ln * clamp(uSpeed * .8, 0., .5));
    }
    if (uTB > 0.) {
        float v = smoothstep(1.2, 2.2, R);
        c = mix(c, c * vec3(1.15, .98, .75) + vec3(.1, .06, .01), uTB * v * .55);
    }
    if (uHurt > 0.) {
        float v = smoothstep(1.1, 2.1, R + .05 * sin(atan(q.y, q.x) * 18.));
        c = mix(c, vec3(.93, .16, .24), v * uHurt * .5);
    }
    c *= 1. - .14 * smoothstep(.9, 2.1, R);
    o = vec4(c, dot(c, vec3(.3, .59, .11)));
}
