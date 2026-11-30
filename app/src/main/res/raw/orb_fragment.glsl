#version 300 es
precision highp float;
precision highp int;

// Port of CallOrbShader.kt's AGSL and the iOS WhaleOrb's fluid/glass model.
// Render into an RGBA8 transparent surface with premultiplied alpha. main converts
// OpenGL's bottom-left fragment coordinates to the shared model's top-left origin.
layout(location = 0) out vec4 outColor;

// ABI: 24 consecutive floats (96 bytes), shared with the Kotlin uniform array.
// uOrb[2].w is padding; the last three vectors are the light/mid/dark palette.
uniform vec4 uOrb[6];

// TTS color1/2/3 are light/mid/dark; the slot names do not describe Orb lighting.
vec3 mod289(vec3 x) { return x - floor(x / 289.0) * 289.0; }
vec4 mod289(vec4 x) { return x - floor(x / 289.0) * 289.0; }
vec4 permute(vec4 x) { return mod289(((x * 34.0) + 1.0) * x); }
vec4 taylorInvSqrt(vec4 r) { return 1.79284291400159 - 0.85373472095314 * r; }

float snoise(vec3 v) {
    const vec2 C = vec2(1.0 / 6.0, 1.0 / 3.0);
    const vec4 D = vec4(0.0, 0.5, 1.0, 2.0);
    vec3 i = floor(v + dot(v, C.yyy));
    vec3 x0 = v - i + dot(i, C.xxx);
    vec3 g = step(x0.yzx, x0.xyz);
    vec3 l = 1.0 - g;
    vec3 i1 = min(g, l.zxy);
    vec3 i2 = max(g, l.zxy);
    vec3 x1 = x0 - i1 + C.xxx;
    vec3 x2 = x0 - i2 + C.yyy;
    vec3 x3 = x0 - D.yyy;
    i = mod289(i);
    vec4 p = permute(permute(permute(
        i.z + vec4(0.0, i1.z, i2.z, 1.0))
        + i.y + vec4(0.0, i1.y, i2.y, 1.0))
        + i.x + vec4(0.0, i1.x, i2.x, 1.0));
    vec3 ns = 0.142857142857 * D.wyz - D.xzx;
    vec4 j = p - 49.0 * floor(p * ns.z * ns.z);
    vec4 x_ = floor(j * ns.z);
    vec4 y_ = floor(j - 7.0 * x_);
    vec4 x = x_ * ns.x + ns.yyyy;
    vec4 y = y_ * ns.x + ns.yyyy;
    vec4 h = 1.0 - abs(x) - abs(y);
    vec4 b0 = vec4(x.xy, y.xy);
    vec4 b1 = vec4(x.zw, y.zw);
    vec4 s0 = floor(b0) * 2.0 + 1.0;
    vec4 s1 = floor(b1) * 2.0 + 1.0;
    vec4 sh = -step(h, vec4(0.0));
    vec4 a0 = b0.xzyw + s0.xzyw * sh.xxyy;
    vec4 a1 = b1.xzyw + s1.xzyw * sh.zzww;
    vec3 p0 = vec3(a0.xy, h.x);
    vec3 p1 = vec3(a0.zw, h.y);
    vec3 p2 = vec3(a1.xy, h.z);
    vec3 p3 = vec3(a1.zw, h.w);
    vec4 norm = taylorInvSqrt(vec4(
        dot(p0, p0), dot(p1, p1), dot(p2, p2), dot(p3, p3)));
    p0 *= norm.x;
    p1 *= norm.y;
    p2 *= norm.z;
    p3 *= norm.w;
    vec4 m = max(0.6 - vec4(
        dot(x0, x0), dot(x1, x1), dot(x2, x2), dot(x3, x3)), 0.0);
    m *= m;
    return 42.0 * dot(m * m, vec4(
        dot(p0, x0), dot(p1, x1), dot(p2, x2), dot(p3, x3)));
}

float fluidFbm(vec3 p) { return 0.6 * snoise(p); }

float fluidNoise(vec2 uv, float t) {
    float n1 = fluidFbm(vec3(uv * 0.6, t * 0.06));
    float n2 = fluidFbm(vec3(uv * 0.6 + 5.2, t * 0.06 + 1.3));
    vec2 warp1 = vec2(n1, n2) * 0.6;
    float n3 = fluidFbm(vec3((uv + warp1) * 0.7 + 1.7, t * 0.05 + 3.1));
    float n4 = fluidFbm(vec3((uv + warp1) * 0.7 + 9.2, t * 0.05 + 5.7));
    vec2 warp2 = vec2(n3, n4) * 0.5;
    return fluidFbm(vec3((uv + warp1 + warp2) * 0.5, t * 0.04));
}

vec2 curlish(vec2 uv, float t) {
    float eps = 0.02;
    float n = snoise(vec3(uv * 0.8, t));
    float nx = snoise(vec3((uv + vec2(eps, 0.0)) * 0.8, t));
    float ny = snoise(vec3((uv + vec2(0.0, eps)) * 0.8, t));
    return vec2(-(ny - n) / eps, (nx - n) / eps) * 0.003;
}

vec3 fluidInterior(vec2 q) {
    float t = uOrb[0].w * 3.5;
    vec2 uv = q * 1.05 + 0.5;
    vec2 uvD = uv + curlish(uv, t * 0.04) * (12.0 + 12.0 * uOrb[2].x);
    float f = fluidNoise(uvD, t);
    float swirl = snoise(vec3(uvD * 0.8 + f * 1.5, t * 0.035)) * 0.5 + 0.5;
    float n = f * 0.5 + 0.5;
    vec3 base = mix(uOrb[4].rgb * 0.85, uOrb[4].rgb * 0.92, uOrb[2].y);
    vec3 flow = uOrb[5].rgb * 0.95;
    vec3 shadow = mix(uOrb[5].rgb * 0.45, uOrb[5].rgb * 0.75, uOrb[2].y);
    vec3 accent = mix(
        mix(uOrb[3].rgb, uOrb[5].rgb, 0.5),
        mix(uOrb[3].rgb, uOrb[4].rgb, 0.5), uOrb[2].y);
    vec3 col = mix(base, flow, smoothstep(0.2, 0.5, n));
    col = mix(col, uOrb[3].rgb, smoothstep(0.35, 0.65, n + swirl * 0.25));
    col = mix(col, shadow, smoothstep(0.6, 0.85, swirl) * 0.55);
    return mix(col, accent, smoothstep(0.5, 0.8, n * swirl) * 0.35);
}

float orbSdf(vec2 q) {
    float breathe = sin(uOrb[0].z * 2.2);
    float radius = 0.64 * (1.0 + 0.045 * breathe * (1.0 - uOrb[1].x));
    radius = mix(radius, 0.50, uOrb[1].x);
    // atan(0, 0) is undefined and can leave a black center pixel at odd sizes.
    if (dot(q, q) < 0.00000001) return -radius;
    float angle = atan(q.y, q.x);
    float wobble = 0.006 * sin(2.0 * angle + uOrb[0].z * 0.7)
        + 0.004 * sin(3.0 * angle - uOrb[0].z * 1.1);
    return length(q) - (1.0 + wobble) * radius;
}

vec2 orbNormal(vec2 q) {
    float e = 0.003;
    float dx = orbSdf(q + vec2(e, 0.0)) - orbSdf(q - vec2(e, 0.0));
    float dy = orbSdf(q + vec2(0.0, e)) - orbSdf(q - vec2(0.0, e));
    return normalize(vec2(dx, dy) + 0.00001);
}

float domeOf(float d) {
    float depth = clamp(-d / 0.16, 0.0, 1.0);
    return sqrt(1.0 - (1.0 - depth) * (1.0 - depth));
}

float fresnelOf(float d) { return pow(1.0 - domeOf(d), 3.0); }

float bandProfile(float edgeDistance, float width) {
    float inward = 1.0 - clamp(edgeDistance / width, 0.0, 1.0);
    return smoothstep(0.0, 0.004, edgeDistance) * inward * inward;
}

vec3 glassInterior(vec2 q, float d) {
    float dome = domeOf(d);
    vec3 col = fluidInterior(q) * mix(mix(0.60, 0.78, uOrb[2].y), 1.0, dome);
    // The page is transparent here. Use a matching ambient tint for the small
    // reflected edge contribution instead of baking in iOS's full-screen backdrop.
    vec3 ambient = mix(uOrb[4].rgb * 0.25, mix(uOrb[3].rgb, vec3(1.0), 0.7), uOrb[2].y);
    col = mix(col, ambient, mix(0.10, 0.16, uOrb[2].y) * (1.0 - dome));
    vec3 rim = vec3(fresnelOf(d - 0.0035), fresnelOf(d), fresnelOf(d + 0.0035));
    col += mix(vec3(0.55, 0.72, 1.0) * 0.9, vec3(0.8), uOrb[2].y) * rim;
    // Both light bands vanish outside this inner edge strip. Avoid four SDF
    // evaluations for the normal everywhere else, including the fluid's center.
    if (d > -0.055 && d < 0.0) {
        vec2 normal = orbNormal(q);
        vec2 keyDirection = normalize(vec2(-0.55, 0.83));
        float key = bandProfile(-d, 0.055)
            * clamp((dot(normal, keyDirection) - 0.1) / 0.9, 0.0, 1.0);
        float fill = bandProfile(-d, 0.035)
            * clamp((dot(normal, -keyDirection) - 0.3) / 0.7, 0.0, 1.0);
        col += vec3(1.0, 0.98, 0.95) * key * 0.85
            + vec3(0.7, 0.85, 1.0) * fill * 0.4;
    }
    vec2 highlight = (q - vec2(-0.28, 0.32)) * vec2(1.0, 2.0);
    col += vec3(1.0) * exp(-dot(highlight, highlight) * 30.0) * 0.22;
    return mix(1.0 - exp(-col * 1.35), clamp(col, 0.0, 1.0), uOrb[2].y);
}

float listeningRings(float outsideDistance) {
    // These states have zero amplitude or fade, regardless of ripple phase.
    if (uOrb[1].x <= 0.0 || uOrb[1].z <= 0.04 || outsideDistance <= 0.0) return 0.0;
    float amplitude = smoothstep(0.04, 0.35, uOrb[1].z) * mix(0.35, 2.0, uOrb[1].z);
    float reach = mix(8.0, 4.5, uOrb[1].z);
    float fade = smoothstep(0.0, 0.02, outsideDistance) * exp(-outsideDistance * reach);
    float inward = pow(0.5 + 0.5 * sin(outsideDistance * 25.0 + uOrb[1].w), 12.0);
    return inward * fade * 0.12 * amplitude * uOrb[1].x;
}

vec4 renderOrb(vec2 coord) {
    float minDimension = uOrb[2].z;
    vec2 q = (coord - uOrb[0].xy * 0.5) * 1.28 / minDimension;
    q.y = -q.y;
    // The surface spans 1.7 nominal diameters, ending at radius 1.088. Fade well before that edge to
    // avoid rectangular boundaries without clipping the breathing silhouette.
    float extent = 1.0 - smoothstep(0.92, 1.075, length(q));
    if (extent <= 0.0) return vec4(0.0);
    float d = orbSdf(q);
    float aa = 1.92 / minDimension;
    float mask = 1.0 - smoothstep(-aa, aa, d);
    float alpha = 1.0;
    vec3 premultiplied = vec3(0.0);
    // Opaque interior pixels completely cover the halo and listening rings.
    if (mask < 1.0) {
        float outsideDistance = max(d, 0.0);
        float glow = exp(-outsideDistance * 6.0)
            * (0.10 + 0.16 * uOrb[1].x * uOrb[1].z + 0.04 * uOrb[1].y);
        // Match AGSL's wider halo fade when the idle/muted orb expands.
        float glowExtent = 1.0 - smoothstep(mix(0.64, 0.92, uOrb[1].x), 1.075, length(q));
        float glowAlpha = clamp(glow * mix(3.0, 2.2, uOrb[2].y), 0.0, 1.0) * glowExtent;
        float ringAlpha = clamp(listeningRings(outsideDistance) * mix(1.0, 1.2, uOrb[2].y), 0.0, 1.0) * extent;
        vec3 glowColor = mix(uOrb[4].rgb, mix(uOrb[4].rgb, vec3(1.0), 0.2), uOrb[2].y);
        vec3 ringColor = mix(uOrb[4].rgb, mix(uOrb[4].rgb, uOrb[5].rgb, 0.5), uOrb[2].y);
        alpha = ringAlpha + glowAlpha * (1.0 - ringAlpha);
        premultiplied = ringColor * ringAlpha + glowColor * glowAlpha * (1.0 - ringAlpha);
    }
    if (mask > 0.0) {
        premultiplied = mix(premultiplied, glassInterior(q, d), mask);
        alpha = mix(alpha, 1.0, mask);
    }
    return vec4(premultiplied, alpha);
}

void main() {
    outColor = renderOrb(vec2(gl_FragCoord.x, uOrb[0].y - gl_FragCoord.y));
}