#version 450
layout(location = 0) in vec2 vUv;
layout(location = 0) out vec4 fragColor;
layout(set = 0, binding = 0) uniform sampler2D srcTexture;

void main() {
    fragColor = vec4(texture(srcTexture, vUv).rgb, 1.0);
}
