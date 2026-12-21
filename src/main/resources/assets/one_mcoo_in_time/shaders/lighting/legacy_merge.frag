#version 330 core
in vec2 uv;
out vec4 result;
uniform sampler2D base, reference, finalScene;
void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    vec3 before = texelFetch(reference,p,0).rgb;
    vec3 after = texelFetch(finalScene,p,0).rgb;
    // Approximate only the late, positive light increment; keep unclipped HDR underneath.
    vec3 late = max(pow(after,vec3(2.2))-pow(before,vec3(2.2)),vec3(0));
    result = vec4(texelFetch(base,p,0).rgb + late,1);
}
