#version 450
layout(location = 0) out vec2 vUv;
layout(push_constant, std430) uniform PushConstants {
    vec2 srcTexelSize;
    vec2 srcDimensions;
    float transformMode;
    float sharpness;
    vec2 reserved;
} pc;

void main() {
    vec2 pos = vec2(float((gl_VertexIndex << 1) & 2), float(gl_VertexIndex & 2));
    gl_Position = vec4(pos * 2.0 - 1.0, 0.0, 1.0);
    int mode = int(pc.transformMode + 0.5);
    if (mode == 1) {
        vUv = vec2(pos.y, 1.0 - pos.x);
    } else if (mode == 2) {
        vUv = vec2(1.0 - pos.x, 1.0 - pos.y);
    } else if (mode == 3) {
        vUv = vec2(1.0 - pos.y, pos.x);
    } else {
        vUv = pos;
    }
}
