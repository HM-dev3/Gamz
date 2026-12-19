#version 450
precision highp float;
layout(location = 0) in vec2 vUv;
layout(location = 0) out vec4 fragColor;
layout(set = 0, binding = 0) uniform sampler2D srcTexture;
layout(push_constant, std430) uniform PushConstants {
    vec2 srcTexelSize;
    vec2 srcDimensions;
    float interpolation;
    float sharpness;
    vec2 reserved;
} pc;

const vec3 LUMA_WEIGHTS = vec3(0.2126, 0.7152, 0.0722);
const float LOBE_LIMIT = 0.1875;
const float BOOST_STRENGTH = 0.35;

float luma(vec3 color) {
    return dot(color, LUMA_WEIGHTS);
}

vec3 srgbToLinear(vec3 c) {
    vec3 lo = c / 12.92;
    vec3 hi = pow((c + 0.055) / 1.055, vec3(2.4));
    return mix(lo, hi, step(vec3(0.04045), c));
}

bool invalid(vec3 color) {
    return any(isnan(color)) || any(isinf(color));
}

vec3 fetchTexel(ivec2 p) {
    return texelFetch(srcTexture, p, 0).rgb;
}

vec3 sharpen(vec3 cRgb, ivec2 p, ivec2 mx, float s) {
    vec3 nRgb = fetchTexel(ivec2(p.x, max(p.y - 1, 0)));
    vec3 sRgb = fetchTexel(ivec2(p.x, min(p.y + 1, mx.y)));
    vec3 wRgb = fetchTexel(ivec2(max(p.x - 1, 0), p.y));
    vec3 eRgb = fetchTexel(ivec2(min(p.x + 1, mx.x), p.y));
    float cL = luma(cRgb);
    float nL = luma(nRgb);
    float sL = luma(sRgb);
    float wL = luma(wRgb);
    float eL = luma(eRgb);
    float sumN = nL + sL + eL + wL;
    float avgN = 0.25 * sumN;
    float minN = min(min(nL, sL), min(wL, eL));
    float maxN = max(max(nL, sL), max(wL, eL));
    float hitMin = minN / max(4.0 * maxN, 1e-4);
    float hitMax = (1.0 - maxN) / max(4.0 * minN - 4.0, -1e-4);
    float lobe = max(-LOBE_LIMIT, min(max(-hitMin, hitMax), 0.0)) * s;
    float sharpL = clamp((cL + lobe * sumN) / (1.0 + 4.0 * lobe), 0.0, 1.0);
    float fullL = sharpL;
    if (s > 0.5) {
        float boost = smoothstep(0.5, 1.0, s);
        float detail = cL - avgN;
        float boosted = sharpL + detail * (BOOST_STRENGTH * boost);
        fullL = clamp(boosted, max(minN - 0.12, 0.0), min(maxN + 0.12, 1.0));
    }
    float delta = fullL - cL;
    vec3 additive = cRgb + vec3(delta);
    vec3 ratio = cRgb * (fullL / max(cL, 1e-4));
    float maxAdd = max(additive.r, max(additive.g, additive.b));
    float minAdd = min(additive.r, min(additive.g, additive.b));
    float clipRisk = clamp(max(maxAdd - 1.0, -minAdd) * 16.0, 0.0, 1.0);
    float shadowBlend = smoothstep(0.0, 0.03, cL);
    vec3 outRgb = clamp(mix(additive, ratio, clipRisk * shadowBlend), 0.0, 1.0);
    if (invalid(outRgb)) {
        outRgb = cRgb;
    }
    return outRgb;
}

vec3 hdrVibrance(vec3 rgb, float h) {
    float maxC = max(rgb.r, max(rgb.g, rgb.b));
    float minC = min(rgb.r, min(rgb.g, rgb.b));
    float sat = (maxC - minC) / max(maxC, 1e-4);
    float boost = 1.0 + h * 0.65 * (1.0 - sat * 0.72);
    float y = luma(rgb);
    vec3 vivid = clamp(mix(vec3(y), rgb, boost), 0.0, 1.0);
    float y0 = luma(vivid);
    float sCurve = y0 * y0 * (3.0 - 2.0 * y0);
    float lifted = max(sCurve, y0 * 0.96);
    float y1 = mix(y0, lifted, clamp(h * 0.30, 0.0, 0.30));
    float over = max(y1 - 0.88, 0.0);
    float y2 = y1 - over * over * 1.2;
    float ratio = clamp(y2 / max(y0, 1e-4), 0.0, 2.5);
    vec3 toned = vivid * ratio;
    if (invalid(toned)) {
        return clamp(vivid, 0.0, 1.0);
    }
    return clamp(toned, 0.0, 1.0);
}

void main() {
    float s = clamp(pc.sharpness, 0.0, 1.0);
    float h = clamp(pc.reserved.x, 0.0, 1.0);
    bool srgbTarget = pc.reserved.y > 0.5;
    ivec2 dims = ivec2(pc.srcDimensions);
    ivec2 mx = dims - ivec2(1);
    ivec2 p = clamp(ivec2(vUv * pc.srcDimensions), ivec2(0), mx);
    vec3 rawCenter = (s <= 0.001) ? texture(srcTexture, vUv).rgb : fetchTexel(p);
    vec3 outRgb = invalid(rawCenter) ? vec3(0.0) : rawCenter;
    if (s <= 0.001 && h <= 0.001) {
        if (srgbTarget) {
            outRgb = srgbToLinear(clamp(outRgb, 0.0, 1.0));
        }
        fragColor = vec4(outRgb, 1.0);
        return;
    }
    if (s > 0.001) {
        outRgb = sharpen(outRgb, p, mx, s);
    }
    if (h > 0.001) {
        outRgb = hdrVibrance(outRgb, h);
    }
    if (srgbTarget) {
        outRgb = srgbToLinear(clamp(outRgb, 0.0, 1.0));
    }
    fragColor = vec4(outRgb, 1.0);
}
