#version 330 core
#include "common/optical.glsl"
in vec2 uv;
layout(location=0) out vec4 result;
layout(location=1) out vec4 foreground;
layout(location=2) out float weightedRadius;
layout(location=3) out vec4 uncovered;
void main() {
    float target=planeAt(uv), z=distanceAt(uv);
    float coverage = target<0.?0.:smoothstep(1.01, 1.08, z / target);
    vec3 rgb = texelFetch(scene, ivec2(gl_FragCoord.xy), 0).rgb;
    result = vec4(rgb * coverage, coverage);
    float radius=z<target || target<0. ? cocAt(z,target) : 0.0;
    float mask=smoothstep(1.0,3.0,radius);
    foreground=vec4(rgb*mask,mask);
    weightedRadius=radius*mask;
    uncovered=vec4(rgb*(1.0-mask),1.0-mask);
}
