#version 330 core
layout(location=0) in vec4 pointData;
uniform sampler2D visibility;
uniform float densityDiameter;
flat out float inverseZ;
void main() {
    float visible=texelFetch(visibility,ivec2(gl_VertexID,0),0).r;
    gl_Position=vec4(pointData.xy*2.0-1.0,0,1);
    gl_PointSize=densityDiameter>0.?densityDiameter:clamp(pointData.w*.5+1.0,1.5,16.0);
    inverseZ=visible>.01 && pointData.z>0.0 ? 1.0/pointData.z : 0.0;
}
