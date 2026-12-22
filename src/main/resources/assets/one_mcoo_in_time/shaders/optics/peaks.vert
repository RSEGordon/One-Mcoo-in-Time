#version 330 core
#include "common/optical.glsl"
out vec3 energy;
out float radius;
out vec3 starColor;
out vec2 starCenter;
float peak(vec3 c) { return max(c.r,max(c.g,c.b)); }
// Display RGB has a raised black floor. Discard it before estimating a lamp's
// angular extent, otherwise the dark wall counts as part of the emitter.
uniform bool displayFilter;
float emitter(vec3 c){return displayFilter?max(0.,peak(c)-.12):peak(c);}
// Suppress neighbouring maxima at lamp scale, then locate the luminous
// centroid. Keep full-resolution highlights for bokeh and ghosts.
void findStar(ivec2 cell,ivec2 size){
    starColor=vec3(0);starCenter=vec2(0);
    int level=clamp(int(round(log2(float(size.y)/54.))),2,8);
    if(displayFilter)level=max(2,level-1);
    int stride=1<<level;
    if(stars<=.01 || any(notEqual(cell%stride,ivec2(0))))return;
    ivec2 q=cell/stride,dim=textureSize(scene,level);
    if(any(greaterThanEqual(q,dim)))return;
    float center=emitter(texelFetch(scene,q,level).rgb);
    if(center<(displayFilter?.006:.045))return;
    vec2 moment=vec2(0);float mass=0.,rim=0.;vec3 light=vec3(0);
    for(int j=-2;j<=2;j++)for(int i=-2;i<=2;i++){
        ivec2 n=q+ivec2(i,j);
        if(any(lessThan(n,ivec2(0))) || any(greaterThanEqual(n,dim)))continue;
        vec3 c=texelFetch(scene,n,level).rgb;
        float v=emitter(c);
        if(v>center || (v==center && (j<0 || (j==0 && i<0))))return;
        if(max(abs(i),abs(j))==2)rim+=v;
        float w=max(0.,v-.04*center);
        moment+=w*(vec2(n)+.5);mass+=w;light+=c*w;
    }
    vec2 pos=moment/(mass*vec2(dim));
    // Refine the coarse maximum so small lamps stay centred between cells.
    vec2 offset=vec2(0);float weight=0.,second=0.,core=0.;
    for(int j=-3;j<=3;j++)for(int i=-3;i<=3;i++){
        vec2 d=vec2(i,j)*float(stride)*.25/vec2(size);
        vec3 tap=textureLod(scene,pos+d,float(level-2)).rgb;
        float w=max(0.,emitter(tap)-.12*center);
        if(displayFilter){core=max(core,peak(tap));w*=w;}
        vec2 px=d*vec2(size);
        second+=dot(px,px)*w;offset+=d*w;weight+=w;
    }
    if(weight<=.0001)return;
    offset/=weight;pos+=offset;
    // For a uniform disc E[|x-centroid|²] = diameter²/8. Measure
    // angular extent in 1080p-equivalent pixels before making a sprite.
    vec2 mean=offset*vec2(size);
    float diameter=sqrt(8.*max(0.,second/weight-dot(mean,mean)))*1080./float(size.y);
    if(diameter>=20. || rim>1.6*center)return;
    float r=aperture>0.?cocAt(lightDepth(pos),planeAt(pos))*540./float(size.y):0.;
    float strength=(1.-smoothstep(.08,.42,rim/(16.*center)))*(1.-smoothstep(.8,2.8,r));
    float high=peak(textureLod(scene,pos,float(level-3)).rgb);
    float source=displayFilter?smoothstep(.40,.78,max(high,core)):smoothstep(.55,.98,max(high,center));
    strength*=source*(1.-smoothstep(7.,20.,diameter));
    starColor=light/max(.0001,peak(light))*strength;
    starCenter=pos*2.-1.;
}
void main() {
    ivec2 size = textureSize(scene,0);
    int columns = (size.x+3)/4;
    ivec2 cell = 4*ivec2(gl_VertexID%columns,gl_VertexID/columns);
    float best = 0.0;
    vec3 source = vec3(0);
    ivec2 p = cell;
    for(int i=0;i<16;i++) {
        ivec2 q = cell+ivec2(i%4,i/4);
        if(any(greaterThanEqual(q,size))) continue;
        vec3 c = texelFetch(scene,q,0).rgb;
        float v = peak(c);
        if(v>best) { source=c; p=q; best=v; }
    }
    vec2 pos=(vec2(p)+.5)/vec2(size);
    gl_Position=vec4(pos*2.0-1.0,0,1);
    energy=vec3(0); radius=0.0; findStar(cell,size);
    if(best<.58) return;
    // Deterministic tie breaking on flat-topped lamps.
    for(int j=-1;j<=1;j++) for(int i=-1;i<=1;i++) {
        if(i==0 && j==0) continue;
        float v=peak(texelFetch(scene,clamp(p+ivec2(i,j),ivec2(0),size-1),0).rgb);
        if(v>best || (v==best && (j<0 || (j==0 && i<0)))) return;
    }
    // A textured emissive surface has many local maxima. Compare relative
    // contrast, not raw HDR units, and bound only the extra sprite energy.
    // The scene itself keeps its unclamped radiance in the normal gather.
    float contrast = (best - peak(textureLod(scene,pos,3.5).rgb)) / max(1.0,best);
    vec3 tint = sensorPath ? source / max(1.0,best) : source*source;
    energy = tint * smoothstep(.58,.96,best) * smoothstep(.12,.58,contrast);
    radius = aperture>0.0 ? cocAt(lightDepth(pos),planeAt(pos)) : 0.0;
}
