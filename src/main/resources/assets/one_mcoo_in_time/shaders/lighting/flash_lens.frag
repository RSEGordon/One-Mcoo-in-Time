#version 330 core
#include "common/optical.glsl"
in vec2 uv;
out vec4 result;
uniform float shade,softFilter,circle;
void main(){
    float target=planeAt(uv);
    vec2 p=sourceUV(uv,target),size=vec2(textureSize(scene,0));
    float z=distanceAt(p),radius=cocAt(z,target);
    vec3 light=textureLod(scene,p,0.).rgb;
    if(radius>.5){
        float lod=max(0.,log2(radius/4.));
        vec3 sum=vec3(0);float weight=0.;
        for(int i=0;i<24;i++){
            float a=float(i)*2.399963;
            vec2 q=p+vec2(cos(a)/anamorphic,sin(a))*pupil(a)*radius*sqrt((float(i)+.5)/24.)/size;
            float k=smoothstep(.85*z,.98*z,distanceAt(q));
            sum+=textureLod(scene,q,lod).rgb*k;weight+=k;
        }
        if(weight>.001)light=mix(light,sum/weight,smoothstep(.5,1.8,radius));
    }
    if(softFilter>0.)light=mix(light,textureLod(scene,p,4.).rgb,.23*softFilter);
    vec2 axis=fullUV(p)*2.-1.;float r2=dot(axis,axis);
    light*=exp(-shade*r2*r2*.95);
    if(circle>0.){
        vec2 mm=(fullUV(uv)-.5)*sensorWidth*size/tile.xy/(size.x/tile.x);
        light*=1.-smoothstep(.445*circle,.5*circle,length(mm));
    }
    result=vec4(light,1.);
}
