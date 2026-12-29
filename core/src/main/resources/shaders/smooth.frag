// Smooths jagged edges on the way to the screen.
in vec2 vU;
out vec4 o;
uniform sampler2D uC;
uniform vec2 uPx;

void main() {
    vec2 p = vU * .5 + .5;
    vec4 m = texture(uC, p);
    float nw = texture(uC, p + uPx * vec2(-1, 1)).a, ne = texture(uC, p + uPx).a, sw = texture(uC, p - uPx).a,
          se = texture(uC, p + uPx * vec2(1, -1)).a;
    float lo = min(m.a, min(min(nw, ne), min(sw, se))), hi = max(m.a, max(max(nw, ne), max(sw, se)));
    if (hi - lo < .06) {
        o = vec4(m.rgb, 1.);
        return;
    }
    vec2 d = vec2(-((nw + ne) - (sw + se)), (nw + sw) - (ne + se));
    d.x = -((sw + se) - (nw + ne));
    d.y = ((sw + nw) - (se + ne));
    float rd = max((nw + ne + sw + se) * .03125, .0078);
    d = clamp(d / (min(abs(d.x), abs(d.y)) + rd), -6., 6.) * uPx;
    vec3 A = .5 * (texture(uC, p + d * (1. / 3. - .5)).rgb + texture(uC, p + d * (2. / 3. - .5)).rgb);
    vec3 B = A * .5 + .25 * (texture(uC, p - d * .5).rgb + texture(uC, p + d * .5).rgb);
    float lb = dot(B, vec3(.3, .59, .11));
    o = vec4(lb < lo || lb > hi ? A : B, 1.);
}
