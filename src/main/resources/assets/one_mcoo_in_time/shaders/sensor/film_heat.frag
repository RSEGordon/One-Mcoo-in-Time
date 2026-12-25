#version 330 core
// R stores residual heat, G stores irreversible peak damage. Relative units.
uniform sampler2D fluxFrame, history;
uniform float dt, pitch;
uniform bool resetHeat;
out vec2 state;
void main(){
    ivec2 p=ivec2(gl_FragCoord.xy);
    vec2 old=vec2(0.);
    float local=0.;
    if(!resetHeat){
        old=texelFetch(history,p,0).rg;
        // Stable four-neighbour diffusion. Widen the stencil for long frames.
        float variance=.0016*dt/(pitch*pitch);
        int stride=max(1,int(ceil(sqrt(variance/.8))));
        ivec2 x=ivec2(stride,0),y=x.yx;
        ivec2 edge=textureSize(history,0)-1;
        float neighbours=texelFetch(history,min(p+x,edge),0).r+texelFetch(history,max(p-x,ivec2(0)),0).r
                        +texelFetch(history,min(p+y,edge),0).r+texelFetch(history,max(p-y,ivec2(0)),0).r;
        local=mix(old.r,.25*neighbours,variance/(float(stride)*float(stride)));
    }
    float retain=exp(-dt/1.5);
    float flux=texelFetch(fluxFrame,p,0).a;
    float heat=local*retain+flux*(1.5*(1.-retain));
    state=vec2(heat,max(old.g,heat));
}
