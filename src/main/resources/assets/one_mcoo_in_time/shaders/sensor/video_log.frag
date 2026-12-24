#version 330 core
uniform sampler2D sensor, curve;
uniform mat3 primaries;
uniform bool sony,ssaa;
uniform ivec4 frame;
// Two adjacent 10-bit samples per fragment, in FFmpeg yuv422p10le plane order.
out uvec2 result;
float encode(float x){
    if(sony){
        float code=x<.01125?95.+x*(171.2102946929-95.)/.01125:420.+261.5*log((x+.01)/.19)/log(10.);
        return (clamp(code,4.,1019.)-64.)/876.;
    }
    float p=sqrt(min(x,32.)/32.)*8192.;
    int i=min(int(p),8191);
    return mix(texelFetch(curve,ivec2(i%256,i/256),0).r,texelFetch(curve,ivec2((i+1)%256,(i+1)/256),0).r,p-float(i));
}
vec3 signal(ivec2 p){
    ivec2 size=textureSize(sensor,0);
    int factor=ssaa?2:1;
    p=min(p+frame.xy,size/factor-1)*factor;
    p.y=size.y-factor-p.y;
    vec3 light=texelFetch(sensor,p,0).rgb;
    if(ssaa)light=.25*(light+texelFetch(sensor,p+ivec2(1,0),0).rgb+texelFetch(sensor,p+ivec2(0,1),0).rgb+texelFetch(sensor,p+1,0).rgb);
    vec3 c=max(primaries*light,vec3(0.));
    return vec3(encode(c.r),encode(c.g),encode(c.b));
}
const vec3 luma=vec3(.2126,.7152,.0722);
float chroma(int i,int width,bool cb){
    ivec2 p=ivec2((2*i)%width,(2*i)/width);
    vec3 c=(signal(p)+signal(p+ivec2(1,0)))*.5;
    float y=dot(c,luma);
    return cb?(c.b-y)/(2.*(1.-luma.b)):(c.r-y)/(2.*(1.-luma.r));
}
void main(){
    ivec2 size=frame.zw;
    int i=2*(int(gl_FragCoord.y)*size.x+int(gl_FragCoord.x));
    int pixels=size.x*size.y;
    if(i<pixels){
        ivec2 p=ivec2(i%size.x,i/size.x);
        vec2 y=vec2(dot(signal(p),luma),dot(signal(p+ivec2(1,0)),luma));
        result=uvec2(clamp(round(64.+876.*y),4.,1019.));
    }else{
        i-=pixels;
        bool cb=i<pixels/2;
        if(!cb)i-=pixels/2;
        result=uvec2(clamp(round(512.+896.*vec2(chroma(i,size.x,cb),chroma(i+1,size.x,cb))),4.,1019.));
    }
}
