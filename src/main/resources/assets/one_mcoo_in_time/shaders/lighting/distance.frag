#version 330 core
flat in float inverseZ;
uniform float densityDiameter;
out float result;
void main() {
    if(length(gl_PointCoord-.5)>.5 || inverseZ<=0.0) discard;
    result=densityDiameter>0.?1.-smoothstep(.22,.50,length(gl_PointCoord-.5)):inverseZ;
}
