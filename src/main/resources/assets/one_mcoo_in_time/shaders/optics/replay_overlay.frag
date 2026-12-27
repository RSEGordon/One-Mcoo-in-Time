#version 330 core
#include "common/optical.glsl"
in vec2 uv;
out vec4 result;
void main() {
    result=textureLod(scene,sourceUV(uv,manualFocus),0.);
}
