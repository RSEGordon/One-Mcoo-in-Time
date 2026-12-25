uniform sampler2D scene, depthMap;
uniform sampler2D emitterDepth;
uniform bool hasEmitters;
uniform bool sensorPath;
uniform vec4 tile;
vec2 fullUV(vec2 p) {return p*tile.xy+tile.zw;}
uniform vec2 focus, projection;
uniform vec2 tiltSlope;
uniform float filmCurl, rowShift;
uniform float lens, aperture, maxAperture, manualFocus, bokeh, arc, stars, sensorWidth, softness;
uniform vec4 pupilProfile; // coma, radial ripple, stop-down focus shift, coating
uniform float catEye, longitudinal, spherical, nearStrength, distortion, breathing, irisCurve;
uniform int blades, spikes;
uniform float anamorphic, ringRadius, bubble, swirl, fieldCurve;
uniform bool fisheye,ninja,neutralStreak;
uniform bool pipeLens;
uniform float purpleEdge,glassWarmth;
uniform float microContrast,veiling;
const float PI = 3.14159265;
uniform bool reverseDepth;
uniform sampler2D distantMap;
uniform vec3 distantProjection;
// Compare axial distances, never raw depth values from different projections.
float distanceAt(vec2 p) {
    p=clamp(p,vec2(0.),vec2(.999999));
    float depth=textureLod(depthMap,p,0.).r;
    bool sky=reverseDepth?depth<=0.:depth>=1.;
    float ndc=reverseDepth?depth:depth*2.-1.;
    float nearestZ=sky?10000.:abs(projection.y)/max(abs(ndc+projection.x),1e-8);
    if(distantProjection.y!=0.){
        // Fetch a single texel. Filtering sky and geometry invents a false distance.
        ivec2 dims=textureSize(distantMap,0);
        float lod=texelFetch(distantMap,min(ivec2(p*vec2(dims)),dims-1),0).r;
        if(lod>0. && lod<1.){
            float distantNdc=mix(lod*2.-1.,lod,distantProjection.z);
            float z=abs(distantProjection.y)/max(abs(distantNdc+distantProjection.x),1e-8);
            nearestZ=min(nearestZ,z);
        }
    }
    return min(nearestZ,10000.);
}
float lightDepth(vec2 p) {
    float z=distanceAt(p);
    if(hasEmitters) {
        float inv=textureLod(emitterDepth,p,0.0).r;
        if(inv>0.0) return min(z,1.0/inv);
    }
    return z;
}
vec2 sourceUV(vec2 screen,float target) {
    vec2 axis=fullUV(screen)*2.0-1.0;
    vec2 dims=vec2(textureSize(scene,0))/tile.xy;
    float r2=dot(axis*dims,axis*dims)/dot(dims,dims);
    float extension=breathing*clamp(lens*.001/max(manualFocus>0.?manualFocus:abs(target),.01),0.0,.15);
    float radial=1.0-distortion*r2;
    if(fisheye)radial/=max(1.,2.-r2);
    return (.5+.5*axis*radial/((1.0+extension)*(1.0+max(-distortion,0.0)))-tile.zw)/tile.xy;
}
float focalPlane() {
    if (manualFocus>0.0) return manualFocus;
    float z=lightDepth(sourceUV(focus,1e6));
    return breathing>0.0 ? lightDepth(sourceUV(focus,z)) : z;
}
// Tilt about the selected focus point. Inverse depth varies linearly over the sensor.
float planeAt(vec2 p) {
    float z=focalPlane()*(1.+pupilProfile.z);
    if(fieldCurve>0.){
        vec2 dims=vec2(textureSize(scene,0))/tile.xy;
        vec2 radial=(fullUV(p)*2.-1.)*dims;
        z/=1.+fieldCurve*dot(radial,radial)/dot(dims,dims);
    }
    if(filmCurl>0.){
        vec2 edge=fullUV(p)*2.-1.;
        float sag=filmCurl*dot(edge,edge)*.5;
        z=1./(1./max(z,.001)+1000.*sag/(lens*lens));
    }
    if(tiltSlope==vec2(0.))return z;
    vec2 dims=vec2(textureSize(scene,0))/tile.xy;
    vec2 mm=(fullUV(p)-focus)*sensorWidth*dims/dims.x;
    float invZ=1./z+1000.*dot(tiltSlope,mm)/(lens*lens);
    // A tilted plane beyond the horizon is virtual, not a field at infinity.
    return 1./(abs(invZ)<1e-7?1e-7:invZ);
}
float cocAt(float z,float target) {
    if (aperture <= 0.0) return 0.0;
    float width = float(textureSize(scene,0).x)/tile.x;
    float scale = lens * lens * width / (2000.0 * sensorWidth * aperture * max(abs(target - lens * 0.001), 0.01));
    float disc = scale * abs(z - target) / max(z, 0.01);
    // Keep the focal plane fixed. The creative settings act only outside it.
    float separation = smoothstep(.06,.40,abs(z-target)/max(z,target));
    disc *= 1.0 + softness * separation * (1.1 + 1.25*softness);
    return min(min(width * .063, 112.0),disc);
}
float squeeze(vec2 p) {
    vec2 size=vec2(textureSize(scene,0));
    size/=tile.xy;
    float offAxis=length((fullUV(p)*2.0-1.0)*size)/length(size);
    float clip=catEye*smoothstep(.15,1.0,offAxis)*min(1.0,maxAperture/max(aperture,.1));
    return max(clip,swirl*smoothstep(.06,.88,offAxis));
}
vec2 pupilOffset(vec2 unit,vec2 axis,float amount) {
    vec2 d=unit-axis*dot(unit,axis)*(.55*amount);
    return vec2(d.x/anamorphic,d.y);
}
float pupilRadius(float sampleArea) {
    float area=mix(sampleArea,sqrt(sampleArea),bubble);
    return sqrt(mix(ringRadius*ringRadius,1.,area));
}
float pupil(float angle) {
    if (blades < 3) return 1.0;
    float halfSide = PI / float(blades);
    float polygon = cos(halfSide) / cos(mod(angle + halfSide, 2.0*halfSide) - halfSide);
    // Wide open, the lens barrel defines the pupil. Only stopped-down
    // blades shape the opening; curved blades soften the polygon corners.
    float stops = 2.0 * log2(max(aperture / maxAperture, 1.0));
    float shape=mix(1.0, polygon, irisCurve * smoothstep(0.0, 3.5, stops));
    if(ninja) {
        float phase=fract(angle*float(blades)/(2.*PI));
        float notch=smoothstep(.0,.2,phase)*(1.-smoothstep(.2,1.,phase));
        shape*=1.-.29*notch*smoothstep(.05,1.2,stops)*(1.-smoothstep(3.,5.,stops));
    }
    return shape;
}
