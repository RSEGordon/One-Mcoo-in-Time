#version 330 core
#include "common/optical.glsl"
in vec2 coord;
flat in vec3 tint;
flat in int kind;
flat in vec2 direction;
flat in float sourceZ;
flat in float clipping;
out vec4 result;
void main() {
    float a=atan(coord.y,coord.x), r=length(coord);
    vec3 c=tint;
    if(kind==0 || kind==3) {
        // Intersection of two offset circular stops produces a tangential cat-eye.
        vec2 pupilCoord=coord;
        if(kind==0)pupilCoord-=direction*pupilProfile.x*dot(coord,coord)*length(fullUV(gl_FragCoord.xy/vec2(textureSize(scene,0)))-.5);
        vec2 shift=direction*clipping*.51;
        float d=max(length(pupilCoord+shift),length(pupilCoord-shift))/pupil(a);
        float edge = clamp(fwidth(d)*1.25,.085,.35);
        if(d>1.0) discard;
        float target = planeAt(gl_FragCoord.xy/vec2(textureSize(scene,0)));
        if(kind==0 && distanceAt(gl_FragCoord.xy/vec2(textureSize(scene,0)))<min(sourceZ*.85,target*1.12)) discard;
        c*=(.69+.15*smoothstep(.55,.88,d))*(1.0-smoothstep(1.0-edge-.14*softness,1.0,d));
        if(kind==0) {
            if(ringRadius>0.)c*=smoothstep(ringRadius-.06,ringRadius+.04,d)*1.45;
            c*=mix(1.,.25+2.1*smoothstep(.67,.91,d),bubble);
            float signZ=sourceZ<target ? 1.0 : -1.0;
            c*=max(.05,1.0+signZ*spherical*(2.0*d*d-1.0));
            c*=1.+pupilProfile.y*cos(70.*d*d)*(1.-smoothstep(.015,.08,fwidth(d)));
            c*=1.0+vec3(.58,-.6,.53)*longitudinal*signZ*smoothstep(.56,.93,d);
        }
        if(kind==3) c*=mix(vec3(.38,1.,.71),vec3(1.,.66,.33),pupilProfile.w);
    } else if(kind==1) {
        float s=abs(cos(a*float(spikes)*.5));
        float ray=pow(s,95.+650.*r);
        c*=ray*exp(-r*2.8)*(1.-smoothstep(.70,1.,r))*(.44+.56*smoothstep(.0,.11,r));
    } else {
        float caustic=r-.69+.12*dot(coord,direction);
        vec3 band=(caustic+vec3(-.045,0,.045))/.055;
        c*=exp(-band*band)*pow(max(0.0,dot(coord,direction)/max(r,.001)),3.0);
    }
    result=vec4(c,0.0);
}
