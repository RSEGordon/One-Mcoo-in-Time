#version 330 core
#include "common/optical.glsl"
// 17 x 11 axial depth / linearized luma pairs. The middle cell may sample a chosen spot.
layout(location=0) out vec4 reading;
uniform bool spot, validDepth, centerContinuous;

// Return a depth from this frame, never an average between two focal
// planes. The normal 3x3 footprint is also used for explicit spot picks.
float neighborhood(vec2 p,vec2 stepUV,float center){
    float z[9];
    for(int i=0;i<9;i++){
        vec2 q=clamp(p+stepUV*vec2(i%3-1,i/3-1),vec2(.001),vec2(.999));
        float d=textureLod(depthMap,q,0.).r;
        z[i]=(reverseDepth?d<=.0000001:d>=.9999999)?10000.:distanceAt(q);
    }
    for(int i=0;i<5;i++)for(int j=i+1;j<9;j++){
        float v=min(z[i],z[j]);z[j]=max(z[i],z[j]);z[i]=v;
    }
    // Preserve the exact central reading at silhouettes, on narrow subjects
    // and on tilted planes. Reject an isolated foreground speck only when
    // seven or more of its eight surrounding probes are appreciably farther.
    if(center>0. && z[2]<=center+max(.15,.14*center))return center;
    return z[4];
}
void main(){
    vec2 cell=gl_FragCoord.xy/vec2(17.,11.);
    vec2 p=sourceUV(cell,manualFocus);
    float lod=max(0.,log2(float(textureSize(scene,0).x)/68.));
    vec3 rgb=vec3(0.);
    for(int i=0;i<4;i++){
        vec2 q=p+(vec2(i%2,i/2)-.5)/vec2(34.,22.);
        vec3 c=textureLod(scene,q,lod).rgb;
        rgb+=pow(max(c,vec3(0.)),vec3(2.2));
    }
    rgb*=.25;
    reading=vec4(0.,dot(rgb,vec3(.2126,.7152,.0722)),rgb.r,rgb.b);
    if(!validDepth)return;
    bool middle=all(equal(ivec2(gl_FragCoord.xy),ivec2(8,5)));
    if(spot && middle)p=sourceUV(focus,manualFocus);
    vec2 size=vec2(textureSize(depthMap,0));
    vec2 px=1./size;
    float center=neighborhood(p,px,0.);
    // Scale the guard by the short side, not by the output resolution.
    // No temporal history: seeking and out-of-order exports agree.
    if(centerContinuous && middle && !spot && center>0. && center<9999.)
        center=neighborhood(p,px*max(1.,.024*min(size.x,size.y)),center);
    reading.x=center;
}
