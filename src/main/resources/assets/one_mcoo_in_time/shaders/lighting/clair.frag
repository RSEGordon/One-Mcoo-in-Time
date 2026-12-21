#version 330 core
uniform sampler2D base, sceneLight, bloomLight, starLight;
uniform float bloomGain;
out vec4 result;
void main() {
    ivec2 p=ivec2(gl_FragCoord.xy);
    vec3 rgb=texelFetch(base,p,0).rgb;
    rgb+=texelFetch(sceneLight,p,0).rgb;
    // Preserve the luminous core while suppressing the broad veil on dark pixels.
    vec3 bloom=texelFetch(bloomLight,p,0).rgb;
    float peak=max(rgb.r,max(rgb.g,rgb.b));
    float core=smoothstep(.12,.62,peak)*smoothstep(.025,.25,max(bloom.r,max(bloom.g,bloom.b)));
    rgb+=bloom*mix(bloomGain,1.0,core);
    // Clair owns diffraction, including the decision to omit rays.
    result=vec4(rgb+texelFetch(starLight,p,0).rgb,1.);
}
