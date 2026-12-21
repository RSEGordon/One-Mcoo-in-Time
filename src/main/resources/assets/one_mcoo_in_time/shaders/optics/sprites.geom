#version 330 core
#include "common/optical.glsl"
layout(points) in;
layout(triangle_strip,max_vertices=16) out;
in vec3 energy[];
in float radius[];
in vec3 starColor[];
in vec2 starCenter[];
out vec2 coord;
flat out vec3 tint;
flat out int kind;
flat out vec2 direction;
flat out float sourceZ;
flat out float clipping;
void sprite(vec2 center, float r, vec3 c, int type) {
    vec2 size=vec2(textureSize(scene,0));
    for (int i=0;i<4;i++) {
        coord=vec2(i%2,i/2)*2.0-1.0;
        tint=c; kind=type;
        direction=normalize((fullUV(gl_in[0].gl_Position.xy*.5+.5)-.5)*size/tile.xy+vec2(.001));
        clipping=type==0 ? squeeze(center*.5+.5) : 0.0;
        sourceZ=lightDepth(gl_in[0].gl_Position.xy*.5+.5);
        vec2 shape=type==0?vec2(1./anamorphic,1.):vec2(1.);
        gl_Position=vec4(center+coord*shape*2.0*r/size,0,1);
        EmitVertex();
    }
    EndPrimitive();
}
void main() {
    vec2 p=gl_in[0].gl_Position.xy;
    float r=radius[0], unit=float(textureSize(scene,0).y)/540.0;
    if(dot(starColor[0],vec3(1))>.002)sprite(starCenter[0],(45.+27.*min(2.5,stars))*unit,starColor[0]*stars*.55,1);
    if (dot(energy[0],vec3(1))<.002) return;
    if (r>2.0 && bokeh>0.0) sprite(p,r,energy[0]*bokeh*min(.56,(6.0+3.0*softness)*unit/r),0);
    if (arc>0.0 && length(p)>.08) {
        sprite(-p*.68,32.0*unit,energy[0]*arc*.17,2);
        sprite(-p*.29,11.0*unit,energy[0]*arc*.065,3);
    }
}
