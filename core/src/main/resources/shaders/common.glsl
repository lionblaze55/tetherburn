// Shared by every shader that is lit: noise, shadows, sky colour, fog, and what the ink pass needs to know.
precision highp sampler2DShadow;
uniform vec3 uCam, uSun, uSunC, uShade, uZen, uMid, uHor;
uniform float uFog, uTime, uShOn;
uniform mat4 uSM;
uniform sampler2DShadow uSh;

float hash(vec2 p) {
    p = fract(p * vec2(.1031, .1030));
    p += dot(p, p.yx + 33.33);
    return fract((p.x + p.y) * p.x * 37.7);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3. - 2. * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float shadow(vec3 P, vec3 N) {
    if (uShOn < .5) return 1.;
    vec4 q = uSM * vec4(P + N * .22, 1.);
    vec3 c = q.xyz * .5 + .5;
    vec2 e = abs(c.xy - .5);
    float m = max(e.x, e.y);
    if (m > .495 || c.z > 1.) return 1.;
    float s = texture(uSh, vec3(c.xy, c.z - .0003));
    return mix(s, 1., smoothstep(.42, .495, m));
}

vec3 skyc(float h) {
    vec3 c = mix(uHor, uMid, smoothstep(-.02, .2, h));
    return mix(c, uZen, smoothstep(.16, .75, h));
}

vec3 fog(vec3 c, vec3 P) {
    vec3 d = P - uCam;
    float l = length(d), f = l * uFog;
    f = 1. - exp(-f * sqrt(f) * .9);
    return mix(c, skyc(clamp(d.y / l * 1.2, 0., .12)), f * .94);
}

vec4 gb(vec3 N, float id, float nl) { return vec4(N.xz * .5 + .5, id, nl); }
