#version 330 core
#include "common/optical.glsl"
out float measured;
uniform vec4 subjectBox;
void main() {
    vec2 stepUV=1.0/vec2(textureSize(depthMap,0));
    vec2 p=sourceUV(focus,manualFocus>0.0?manualFocus:1e6);
    float center=lightDepth(p);
    float a[9];
    for(int j=0;j<9;j++) {
        vec2 t=p+stepUV*vec2(j%3-1,j/3-1);
        a[j]=lightDepth(clamp(t,vec2(0),vec2(.99999)));
    }
    for(int i=0;i<5;i++) for(int j=i+1;j<9;j++) {
        float lo=min(a[i],a[j]); a[j]=max(a[i],a[j]); a[i]=lo;
    }
    measured=abs(a[4]-center)<.03*center ? center : a[4];
    if(subjectBox.z>0.0) {
        // An occluder at the aim point cannot be overruled by a shoulder tap.
        if(measured<subjectBox.z-subjectBox.w)return;
        float nearest=1e8;
        int matches=0;
        for(int i=0;i<9;i++) {
            vec2 offset=vec2(i%3-1,i/3-1)*subjectBox.xy*.24;
            float tap=distanceAt(p+offset);
            if(abs(tap-subjectBox.z)<=subjectBox.w){nearest=min(nearest,tap);matches++;}
        }
        measured=matches>=2?nearest:1e8;
        return;
    }
    if((reverseDepth?textureLod(depthMap,p,0.0).r<=.0000001:textureLod(depthMap,p,0.0).r>=.9999999) && measured>=center*.999
            && (distantProjection.y==0. || textureLod(distantMap,p,0.).r<=0. || textureLod(distantMap,p,0.).r>=1.)
            && (!hasEmitters || textureLod(emitterDepth,p,0.0).r==0.0)) measured=10000.0;
}
