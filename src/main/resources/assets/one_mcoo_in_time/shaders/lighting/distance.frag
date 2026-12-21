#version 330 core
flat in float inverseZ;
out float result;
void main() {
    if(length(gl_PointCoord-.5)>.5 || inverseZ<=0.0) discard;
    result=inverseZ;
}
