#version 330 core
#include "common/optical.glsl"
in vec2 uv;
out vec4 result;
uniform vec4 cameraRay;
uniform vec3 energyRGB;
uniform float head;
vec3 pointAt(vec2 p){
    return vec3((p-.5)*cameraRay.xy+cameraRay.zw,-1.)*distanceAt(p);
}
vec3 tangent(vec3 p,vec2 stepUV){
    vec3 a=pointAt(uv+stepUV)-p,b=p-pointAt(uv-stepUV);
    return abs(a.z)<abs(b.z)?a:b;
}
float visibility(vec3 p,vec3 toHead){
    // Trace the short screen-space offset between the optical axis and hot shoe.
    // Off-screen blockers are unknown; do not extend the last depth texel.
    float shadow=0.;
    for(int i=1;i<=12;i++){
        vec3 q=p+toHead*(float(i)/13.);
        vec2 st=(q.xy/-q.z-cameraRay.zw)/cameraRay.xy+.5;
        if(any(lessThan(st,vec2(.001))) || any(greaterThan(st,vec2(.999))))break;
        float bias=max(.02,-q.z*.008);
        shadow=max(shadow,smoothstep(bias,3.*bias,-q.z-distanceAt(st)));
    }
    return 1.-shadow;
}
// A broad hot-shoe beam with rounded shoulders. Preserve the central guide number.
float coverage(vec3 toHead){
    vec2 a=toHead.xy*head/(vec2(18.,12.)*max(.1,toHead.z));
    float radius=length(a);
    return exp2(-.58*radius*radius)*(1.-smoothstep(1.1,1.85,radius));
}

// Estimate reflectance from the lit buffer. Correct broad illumination casts
// only where all channels carry signal, so saturated pigments stay coloured.
vec3 surfaceColour(){
    vec3 rgb=max(textureLod(scene,uv,0.).rgb,vec3(0));
    vec3 avg=max(textureLod(scene,uv,4.).rgb,vec3(0));
    if(!sensorPath){rgb=pow(rgb,vec3(2.2));avg=pow(avg,vec3(2.2));}
    float grey=dot(avg,vec3(.2126,.7152,.0722));
    float weakest=min(avg.r,min(avg.g,avg.b));
    float confidence=smoothstep(.15,.55,weakest/max(.0001,grey));
    vec3 illuminant=mix(vec3(grey),avg,.88*confidence);
    // Local normalization alone maps a uniform white panel to middle grey.
    // Retain some luminance contrast in low light, limited to one stop.
    float detail=clamp(sqrt(grey/.009),.5,2.);
    float darkWeight=1.-smoothstep(.035,.18,grey);
    vec3 albedo=.18*rgb/(illuminant+.001)*mix(1.,detail,darkWeight);
    // Limit bright outliers without clipping individual colour channels.
    return albedo/max(1.,max(albedo.r,max(albedo.g,albedo.b))/.85);
}

void main(){
    vec3 p=pointAt(uv);
    if(-p.z>128. || p.z>=-.04){result=vec4(0.);return;}
    vec2 px=1./vec2(textureSize(depthMap,0));
    vec3 n=cross(tangent(p,vec2(px.x,0)),tangent(p,vec2(0,px.y)));
    n=dot(n,n)>1e-18?normalize(n):normalize(-p);
    vec3 toHead=vec3(.035,.14,0.)-p;
    float r2=max(.12,dot(toHead,toHead));
    float incidence=max(0.,dot(n,normalize(toHead)));
    float beam=coverage(toHead);
    if(beam*incidence<=0.){result=vec4(0.);return;}
    float falloff=beam*incidence*visibility(p,toHead)/r2;
    result=vec4(energyRGB*surfaceColour()*falloff,1.);
}
