#version 330 core
uniform sampler2D source;
uniform int level;
uniform ivec2 axis;
uniform float sigma;
uniform bool decodeInput;
out vec4 result;
vec3 readLight(ivec2 p) {
    vec3 c=texelFetch(source,p,level).rgb;
    return decodeInput?pow(max(c,vec3(0)),vec3(2.2)):c;
}
void main(){
    ivec2 p=ivec2(gl_FragCoord.xy),last=textureSize(source,level)-1;
    vec3 sum=readLight(p);
    float total=1.,w=1.,ratio=exp(-.5/(sigma*sigma)),decay=ratio*ratio;
    int radius=int(ceil(3.75*sigma));
    for(int i=1;i<=radius;i++){
        w*=ratio;ratio*=decay;
        sum+=w*(readLight(max(p-i*axis,ivec2(0)))+readLight(min(p+i*axis,last)));
        total+=2.*w;
    }
    result=vec4(sum/total,1.);
}
