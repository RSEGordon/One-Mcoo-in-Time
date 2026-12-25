#version 330 core
#include "common/optical.glsl"
in vec2 uv;
out vec4 result;
uniform bool peaking;
uniform bool focusBand;
uniform vec2 cropExtent;
uniform int focusingScreen;
uniform bool waist;
uniform float zebra;
uniform int monitor;
uniform float zoom;
void main() {
    vec2 origin=clamp(focus-.5/zoom,vec2(0),vec2(1.0-1.0/zoom));
    vec2 p=origin+vec2(waist?1.-uv.x:uv.x,uv.y)/zoom;
    result=textureLod(scene,p,0.0);
    if(waist && zoom>1.){
        // The hinged loupe covers only the centre of the mirrored ground glass.
        vec2 size=vec2(textureSize(scene,0));
        float radius=min(size.x*cropExtent.x,size.y*cropExtent.y)*.78;
        float edge=length((uv-.5)*size)-radius;
        vec3 glass=textureLod(scene,vec2(1.-uv.x,uv.y),0.).rgb*.57;
        result.rgb*=1.-.24*smoothstep(-radius*.28,0.,edge);
        result.rgb=mix(result.rgb,vec3(.055),smoothstep(-1.,1.,edge));
        result.rgb+=vec3(.39,.37,.32)*(1.-smoothstep(.3,1.5,abs(edge-4.)));
        result.rgb=mix(result.rgb,glass,smoothstep(7.,9.,edge));
        return;
    }
    if(focusingScreen!=0 && manualFocus>0. && aperture>0.) {
        vec2 dims=vec2(textureSize(scene,0));
        vec2 local=(p-focus)*(focusingScreen==2?1.:zoom)*dims/dims.y;
        float d=focusingScreen==2?max(abs(local.x)*.76,abs(local.y)*1.45):length(local);
        if(d<.102) {
            // The rangefinder sees the unwarped scene. Only its second window
            // shifts, by the inverse-distance error across a 36 mm baseline.
            float z=lightDepth(focusingScreen==2?p:sourceUV(p,manualFocus)),target=planeAt(p);
            float baseline=focusingScreen==2?.036:lens/(1000.*maxAperture);
            float disparity=clamp((1./max(.1,z)-1./target)*baseline*lens/sensorWidth,-.038,.038);
            if(focusingScreen==1) {
                vec2 q=p+vec2(sign(local.y)*disparity*.65,0.);
                result=textureLod(scene,q,0.);
                if(abs(local.y)<.001)result.rgb*=.4;
            } else if(focusingScreen==2) {
                vec3 other=textureLod(scene,p+vec2(disparity,0.),0.).rgb;
                result.rgb=mix(result.rgb,other,.5)*vec3(1.1,1.04,.64)+vec3(.06,.045,0.);
            } else {
                vec2 grid=local*dims.y/5.;
                float phase=mod(floor(grid.x)+2.*floor(grid.y)+step(1.,fract(grid.x)+fract(grid.y)),3.)*2.*PI/3.;
                vec2 q=p+vec2(cos(phase),sin(phase))*disparity*.42;
                result.rgb=textureLod(scene,q,0.).rgb*(1.+.32*cos(phase)*smoothstep(.0002,.005,abs(disparity)));
            }
            // Small exit pupils starve the two halves of the split prism.
            if(focusingScreen==1 || focusingScreen==3){
                float loss=smoothstep(4.5,11.,aperture);
                float dim=1.-smoothstep(.025,.22,dot(result.rgb,vec3(.2126,.7152,.0722)));
                if(focusingScreen==1)result.rgb*=1.-loss*(local.y<0.? .87:.24);
                else result.rgb=mix(result.rgb,vec3(dot(result.rgb,vec3(.2126,.7152,.0722)))*.55,
                                    max(dim,loss)*.8);
            }
            if(d>.098)result.rgb=mix(result.rgb,vec3(.92),.62);
            return;
        }
    }
    float level=dot(result.rgb,vec3(.2126,.7152,.0722));
    if(monitor==1){
        result.rgb=level<.05?vec3(.36,.04,.68):level<.15?vec3(.07,.26,.94):
            level<.42?vec3(level):level<.49?vec3(.12,.78,.32):level<.61?vec3(level):
            level<.70?vec3(1.,.51,.67):level<.9?vec3(level):level<.97?vec3(1.,.84,.02):vec3(.98,.06,.03);
        return;
    }
    if(monitor==3 && level<.075){result.rgb=vec3(.1,.15,.95);return;}
    if(zebra>0.0 && level>=zebra-.0001) {
        float stripe=step(5.,mod(gl_FragCoord.x+gl_FragCoord.y,10.));
        result.rgb=mix(result.rgb,vec3(stripe),.8);
        return;
    }
    if((!peaking && !focusBand) || manualFocus<=0.0 || any(greaterThan(abs(p-.5),cropExtent)))return;
    float z=lightDepth(sourceUV(p,manualFocus));
    float target=planeAt(p);
    // Physical circle diameter on the sensor, independent of display resolution.
    float disc=lens*lens*abs(z-target)/(1000.*aperture*max(z,.01)*max(abs(target-lens*.001),.01));
    float tolerance=sensorWidth/1200.;
    if(focusBand){
        float sharp=1.-smoothstep(.8,1.1,disc/tolerance);
        result.rgb=mix(result.rgb*.48,result.rgb*vec3(.68,1.,.76)+vec3(0,.24,.12),sharp);
        return;
    }
    if(disc>=tolerance*.55)return;
    vec2 stepUV=1.0/vec2(textureSize(scene,0));
    vec3 dx=textureLod(scene,p+vec2(stepUV.x,0),0).rgb-textureLod(scene,p-vec2(stepUV.x,0),0).rgb;
    vec3 dy=textureLod(scene,p+vec2(0,stepUV.y),0).rgb-textureLod(scene,p-vec2(0,stepUV.y),0).rgb;
    float strength=smoothstep(.15,.38,max(length(dx),length(dy)))*(1.-smoothstep(.16,.55,disc/tolerance));
    result.rgb=mix(result.rgb,vec3(1.0,.17,.035),strength*.95);
}
