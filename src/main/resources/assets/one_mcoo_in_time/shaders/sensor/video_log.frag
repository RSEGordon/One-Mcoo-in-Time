#version 330 core
uniform sampler2D sensor, curve;
uniform mat3 primaries;
uniform bool sony;
out vec4 result;
float encode(float x){
    if(sony){
        float code=x<.01125?95.+x*(171.2102946929-95.)/.01125:420.+261.5*log((x+.01)/.19)/log(10.);
        return clamp((code-64.)/876.,0.,1.);
    }
    float p=sqrt(min(x,32.)/32.)*8192.;
    int i=min(int(p),8191);
    return mix(texelFetch(curve,ivec2(i%256,i/256),0).r,texelFetch(curve,ivec2((i+1)%256,(i+1)/256),0).r,p-float(i));
}
void main(){
    ivec2 p=ivec2(gl_FragCoord.xy);
    p.y=textureSize(sensor,0).y-1-p.y;
    vec3 c=max(primaries*texelFetch(sensor,p,0).rgb,vec3(0.));
    result=vec4(encode(c.r),encode(c.g),encode(c.b),1.);
}
