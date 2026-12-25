#version 330 core
#include "common/optical.glsl"
in vec2 uv;
out vec4 result;
uniform sampler2D highlights, farColor;
// Compatible Iris packs may carry a material-derived foliage mask in replay alpha.
// When unavailable, the film model uses a deliberately conservative visible proxy.
uniform sampler2D nirScene;
uniform bool nirMaskAvailable;
uniform sampler2D foliageMaterial;
uniform bool foliageMaterialAvailable;
uniform sampler2D pulse;
uniform bool usePulse;
uniform bool pulseStack;
uniform sampler2D nearColor, nearSize, underColor;
uniform float diffusion, halo;
uniform int diffuser;
uniform sampler3D grade;
uniform vec3 low, high;
uniform float warmth, ev, vignette, fringe, lutMix;
uniform float wbTint,clipLevel,monitorGain;
uniform bool channelClip;
uniform float imageCircle;
uniform sampler2D anchorFrame;
uniform int alignment;
uniform mat3 anchorRotation;
uniform vec3 anchorTranslation;
uniform vec2 anchorSpan;
uniform float frameGain;
uniform float isoGain;
uniform vec4 recipe;
uniform float tintShift;
uniform int fusion;
uniform float bracketGain;
uniform bool sweep;
uniform float covered;
uniform vec4 rotationDelta;
uniform vec3 eyeDelta,subjectDelta;
uniform vec2 filmSpan,subjectDepth,subjectSize;
float motionDepth(vec2 p) {return lightDepth(sourceUV(p,max(.2,manualFocus)));}
vec3 integrateMotion(vec2 p) {
    float z=motionDepth(p);
    vec3 ray=vec3((p-.5)*filmSpan,-1.)*z;
    vec3 r=rotationDelta.xyz;
    vec3 prior=ray+2.*cross(r,cross(r,ray)+rotationDelta.w*ray)+eyeDelta;
    vec2 box=abs(p-focus)/max(subjectSize,vec2(.01));
    if(max(box.x,box.y)<.65 && abs(z-subjectDepth.x)<subjectDepth.y)prior-=subjectDelta;
    vec2 delta=.5+prior.xy/(max(.01,-prior.z)*filmSpan)-p;
    vec2 dims=vec2(textureSize(scene,0));
    float distancePx=length(delta*dims);
    if(distancePx<.25 || distancePx>240.)return textureLod(scene,p,0.).rgb;
    int taps=int(clamp(ceil(distancePx*covered*1.35),2.,48.));
    vec3 sum=vec3(0);float total=0.;
    for(int i=0;i<taps;i++) {
        vec2 s=p-delta*(1.-covered*(float(i)+.5)/float(taps));
        float d=motionDepth(s);
        float w=1.-smoothstep(.08,.22,abs(d-z)/max(z,.1));
        sum+=textureLod(scene,s,0.).rgb*w;total+=w;
    }
    return total>.01?sum/total:textureLod(scene,p,0.).rgb;
}
uniform uint sampleSeed;
// Full well 65536 e-, read noise 2.828 e- at base ISO: 14.5 stops.
uvec3 scramble(uvec3 x) {
    x=(x^(x>>16u))*0x7feb352du;
    x=(x^(x>>15u))*0x846ca68bu;
    return x^(x>>16u);
}
vec3 sensorSample(vec3 inputRGB) {
    float electrons=8192.0/isoGain;
    vec3 charge=clamp(inputRGB*electrons,0.,65536.);
    uint key=uint(gl_FragCoord.x)+uint(gl_FragCoord.y)*65536u+sampleSeed*0x9e3779b9u;
    uvec3 hash=scramble(uvec3(key)^uvec3(9893u,7043u,3019u));
    vec3 u=max(vec3(hash)*2.32830644e-10,vec3(1e-8));
    vec3 v=vec3(scramble(hash+71u))*2.32830644e-10;
    vec3 normal=sqrt(-2.*log(u))*cos(2.*PI*v);
    float readVariance=(isoGain>=8.?.64:1.6)+6.4/clamp(isoGain,1.,32.);
    vec3 signal=(charge+normal*sqrt(charge+readVariance))/electrons;
    return clamp(signal,0.,8.*clamp(isoGain,0.5,1.));
}
uniform bool rawOutput, resolveStack, integrateCharge, thermalHistory;
uniform float elapsedGain;
uniform int look, lutSize, stock, frameNo;
uniform bool infraredProxy, aerochrome, redscale;
uniform bool scatterOn;
vec3 decode(vec3 c) { return sensorPath ? c : pow(max(c,vec3(0)),vec3(2.2)); }
vec3 sampleColor(vec2 p) { return decode(texture(scene,p).rgb); }
uniform sampler2D mistNear,mistWide;
// Integrate compact, bright sources as areas. Using the 4x4 peak sprites here
// previously produced a comb of parallel lines on textured emissive blocks.
vec3 cylinderFlare(vec2 p,vec2 size) {
    float lod=clamp(log2(size.x/128.),1.,6.);
    float energy=0.;
    // Keep emitter samples anchored to the frame, not to each receiver pixel.
    // This prevents copies of a small source at the kernel's tap spacing.
    int base=int(p.x*128.);
    for(int i=-48;i<=48;i++) {
        vec2 q=vec2((float(base+i)+.5)/128.,p.y);
        if(q.x<=0. || q.x>=1.)continue;
        float d=abs(q.x-p.x)/.375;
        vec3 source=decode(textureLod(scene,q,lod).rgb);
        float l=dot(source,vec3(.213,.715,.072));
        float peak=sensorPath?smoothstep(5.,19.,l):smoothstep(.955,1.,l);
        if(peak<=0.)continue;
        vec3 field=decode(textureLod(scene,q,lod+2.4).rgb);
        float isolation=1.-dot(field,vec3(.213,.715,.072))/max(l,.001);
        energy+=peak*smoothstep(.64,.96,isolation)*exp(-4.2*d)*(1.-smoothstep(.65,1.,d));
    }
    vec3 tint=neutralStreak?vec3(.72):anamorphic>1.8?vec3(1.,.48,.12):vec3(.065,.42,1.);
    return tint*(1.-exp(-.11*energy))*mix(.35,1.,maxAperture/max(aperture,.1));
}
#include "sensor/film.glsl"
vec3 curvePoint(int index) {
    int row = textureSize(grade,0).x;
    return texelFetch(grade,ivec3(index%row,index/row,0),0).rgb;
}
vec3 curve(float p) {
    int i = int(floor(p));
    return mix(curvePoint(i),curvePoint(min(i+1,-lutSize-1)),fract(p));
}
vec3 filtered(vec3 c) {
    if (lutSize == 0 || lutMix == 0.0) return c;
    float n = float(abs(lutSize));
    vec3 p = clamp((c-low)/(high-low),0.0,1.0)*(n-1.0);
    vec3 mapped = lutSize > 0 ? texture(grade,(p+.5)/n).rgb : vec3(curve(p.r).r,curve(p.g).g,curve(p.b).b);
    return mix(c,mapped,lutMix);
}
// A distant pixel can still receive light from a defocused silhouette.
// Estimate the local disk from the ratio of two filtered moments, then
// gather premultiplied color and coverage over the same pupil.
vec3 spill(vec3 base,vec2 p,vec2 size,vec2 dir,float strength) {
    float search=log2(min(size.x*.063,112.0));
    float occupancy=textureLod(nearColor,p,search).a;
    if(occupancy<.001) return base;
    float radius=textureLod(nearSize,p,search).r/occupancy;
    radius*=mix(.55,1.0,nearStrength);
    if(radius<1.0) return base;
    vec4 layer=vec4(0),back=vec4(0);
    float lod=max(0.0,log2(radius/3.0));
    for(int j=0;j<32;j++) {
        float a=float(j)*2.399963;
        vec2 d=pupilOffset(vec2(cos(a),sin(a)),dir,strength);
        vec2 tap=p+d*pupil(a)*pupilRadius((float(j)+.5)/32.0)*radius/size;
        layer+=textureLod(nearColor,tap,lod);
        back+=textureLod(underColor,tap,lod);
    }
    if(layer.a<.001) return base;
    vec3 tint=decode(layer.rgb/layer.a);
    float alpha=clamp(layer.a/32.0,0.0,1.0);
    // Continuous coverage on BOTH sides of the silhouette. Never switch
    // between mip levels based on a hard coverage threshold.
    vec3 background=decode(back.rgb/max(back.a,.001));
    float edge=smoothstep(.025,.44,alpha);
    float hidden=textureLod(nearColor,p,lod).a;
    base=mix(base,background,max(edge,smoothstep(.04,.44,hidden)));
    return mix(base,tint,alpha);
}
#include "sensor/laser.glsl"
vec3 throughLens(vec2 uv) {
    vec2 size = vec2(textureSize(scene, 0));
    float target=aperture>0.0 ? planeAt(uv) : 1e6;
    vec2 p0=sourceUV(uv,target);
    vec2 dir=normalize((fullUV(p0)-.5)*size/tile.xy+vec2(.0001));
    float squeezeAmount=squeeze(p0);
    vec3 color = sampleColor(p0);
    if(infraredProxy || aerochrome)filmMask=materialCoverage(p0);
    float radius = 0.0;
    if (aperture > 0.0) {
        float z = distanceAt(p0);
        radius = cocAt(z,target);
        if (radius > 0.5) {
            vec3 sum=vec3(0);
            float weight = 0.0;
            vec2 nirSum = vec2(0.);
            float lod = max(0.0,log2(radius/(4.5-1.65*softness)));
            int taps = radius > 5.0 ? 48 : 16;
            bool behind = target>0. && z > 1.01 * target;
            for (int i = 0; i < taps; i++) {
                float angle = float(i) * 2.399963;
                float radial = (float(i)+.5)/float(taps);
                vec2 d=pupilOffset(vec2(cos(angle),sin(angle)),dir,squeezeAmount);
                d+=dir*pupilProfile.x*radial*length(fullUV(p0)-.5);
                vec2 p = p0 + d * pupil(angle) * pupilRadius(radial) * radius / size;
                float w = (1.0-softness*.65*radial)*(1.0+(behind?-1.:1.)*spherical*(radial-.5)*1.5);
                if (behind) {
                    vec4 farSample = textureLod(farColor,p,lod);
                    w *= farSample.a;
                    sum += decode(farSample.rgb / max(farSample.a, 1e-5)) * w;
                } else {
                    w *= smoothstep(z*.85,z*.99,distanceAt(p));
                    sum += decode(textureLod(scene,p,lod).rgb) * w;
                }
                // Use the same pupil taps and weights for the foliage mask as
                // for colour. This prevents a single sharp leaf classification
                // from brightening an out-of-focus background.
                if(infraredProxy || aerochrome)nirSum += materialCoverage(p) * max(w,0.0);
                weight += w;
            }
            if(weight>.001) {
                float opticalMix=smoothstep(.5,1.8,radius);
                color=mix(color,sum/weight,opticalMix);
                filmMask=mix(filmMask,clamp(nirSum/weight,0.,1.),opticalMix);
            }
        } else if (softness>0.0) {
            vec3 blur=decode(textureLod(scene,p0,1.0).rgb);
            vec3 detail=clamp(color-blur,-color*.18,color*.18);
            color+=detail*.65*softness*(1.0-smoothstep(.0,.5,radius));
        }
    }
    vec2 axis = fullUV(p0)*2.0-1.0;
    float r2 = dot(axis,axis);
    if (fringe>0.0) {
        vec2 shift = axis*r2*fringe*0.002/tile.xy;
        float lod = max(0.0,log2(max(1.0,radius*.5)));
        vec3 base = textureLod(scene,p0,lod).rgb;
        vec2 delta = vec2(textureLod(scene,p0+shift,lod).r,textureLod(scene,p0-shift,lod).b)-base.rb;
        color.rb += sensorPath ? delta : delta*base.rb*1.6;
    }
    if (aperture>0.0 && nearStrength>0.0) color=spill(color,p0,size,dir,squeezeAmount);
    if (scatterOn) color += texture(highlights,p0).rgb;
    if(anamorphic>1.)color+=cylinderFlare(p0,size);
    if(pipeLens) {
        vec2 axis=fullUV(p0)-.5;
        float edge=dot(axis,axis);
        float lod=clamp(log2(size.y/180.)+1.9*edge,1.5,5.);
        vec2 spread=axis*(.012+.02*edge)/tile.xy;
        vec3 haze=decode(textureLod(scene,p0,lod+2.).rgb);
        vec3 soft=decode(vec3(textureLod(scene,p0+spread,lod).r,textureLod(scene,p0,lod).g,textureLod(scene,p0-spread,lod).b));
        color=(mix(mix(color,soft,.9),haze,.38)*.73+vec3(.041,.045,.043))*exp(-3.5*edge);
    }
    if(microContrast!=0. || veiling>0.) {
        vec3 local=decode(textureLod(scene,p0,1.5).rgb);
        vec3 wide=decode(textureLod(scene,p0,3.5).rgb);
        color+=microContrast*clamp(color-local,-.15*color,.15*color)*(1.-smoothstep(.5,2.,radius));
        color=mix(color,wide,veiling);
    }
    if (halo>0.0) {
        vec3 closeGlow=textureLod(mistNear,p0,0.).rgb;
        vec3 wideGlow=textureLod(mistWide,p0,0.).rgb;
        vec3 soft=mix(closeGlow,wideGlow,diffuser==2?.52:.28);
        // A smooth knee avoids a contour where dim spill crosses the cutoff.
        float knee=sensorPath?.42:.22;
        vec3 bright=soft*soft/(max(soft,vec3(0.))+knee)*smoothstep(vec3(0.),vec3(knee*2.),soft);
        if (diffuser==1) color=mix(color,soft,.055*diffusion)+bright*.19*diffusion;
        if (diffuser==2) color=mix(color,soft,.19*diffusion)+(.009+.13*wideGlow)*diffusion;
        color+=halo*bright*vec3(.75,.63,.49);
    }
    if(purpleEdge>0.) {
        vec3 nearby=decode(textureLod(scene,p0,1.65).rgb);
        float contrast=dot(nearby-color,vec3(.213,.715,.072));
        color+=vec3(.43,.015,.85)*purpleEdge*smoothstep(.045,.52,contrast);
    }
    color *= vec3(1.+glassWarmth,1.,1.-glassWarmth)*exp(-vignette*r2*r2*.95);
    if(imageCircle>0.) {
        vec2 mm=(fullUV(uv)-.5)*sensorWidth*size/tile.xy/(size.x/tile.x);
        color*=1.-smoothstep(.445*imageCircle,.5*imageCircle,length(mm));
    }
    color *= exp2(ev);
    if(stock!=0) color=filmScatter(color,p0,size);
    if(usePulse && !pulseStack)color+=textureLod(pulse,uv,0.).rgb/(stock!=0?max(.01,reciprocity):1.);
    if(isoGain>0. && !integrateCharge) color=sensorSample(color);
    return damagedSites(color,uv);
}
void main() {
    if(latentInput){
        vec4 layers=texelFetch(scene,ivec2(gl_FragCoord.xy),0);
        vec4 scan=scanLatent(layers);
        result=archiveDensity?scan:vec4(pow(clamp(scan.rgb,0.,1.),vec3(1./2.2)),scan.a);
        return;
    }
    float irradiance=0.;
    if(sweep){result=vec4(integrateMotion(uv),1.);return;}
    vec3 color;
    if(resolveStack) {
        vec4 sum=texelFetch(scene,ivec2(gl_FragCoord.xy),0);
        if(latentOutput || paperExposure)irradiance=sum.a;
        color=sum.rgb*elapsedGain/(fusion==0?1.:max(sum.a,1e-10));
        if(usePulse)color+=textureLod(pulse,uv,0.).rgb/(stock!=0?max(.01,reciprocity):1.);
        if(integrateCharge && isoGain>0.)color=sensorSample(color);
    } else {
        vec2 samplePoint=uv;
        if(rowShift!=0.)samplePoint.x=clamp(uv.x+(.5-uv.y)*rowShift,0.,1.);
        vec4 anchor=vec4(0);
        if(alignment==2){
            anchor=textureLod(anchorFrame,uv,0.);
            vec3 ray=vec3((uv-.5)*anchorSpan,-1.)*anchor.a;
            vec3 current=anchorRotation*ray+anchorTranslation;
            samplePoint=.5+current.xy/(max(.001,-current.z)*anchorSpan);
            if(any(lessThan(samplePoint,vec2(0))) || any(greaterThan(samplePoint,vec2(1))) || current.z>=0.){
                result=fusion==1?vec4(0.):vec4(anchor.rgb,1.);return;
            }
            float z=motionDepth(samplePoint);
            if(abs(z+current.z)>max(.12,.08*z)){result=fusion==1?vec4(0.):vec4(anchor.rgb,1.);return;}
        }
        color=throughLens(samplePoint);
        if(latentOutput || paperExposure)irradiance=filmIrradiance(color);
        if(alignment==1){result=vec4(color/frameGain,motionDepth(uv));return;}
        if(alignment==2){
            vec3 delta=abs(color/frameGain-anchor.rgb);
            float error=max(delta.r,max(delta.g,delta.b));
            float base=.045+.18*max(anchor.r,max(anchor.g,anchor.b));
            float reject=smoothstep(base,base*3.,error);
            if(fusion==1 && max(color.r,max(color.g,color.b))>5.)reject=0.;
            color=mix(color,anchor.rgb*frameGain,reject);
        }
        if(fusion==1) {
            float peak=max(max(color.r,color.g),color.b);
            float limit=8.*clamp(isoGain,.5,1.);
            // Linear inverse-variance weighting, rejecting saturated channels.
            float w=bracketGain*(1.-smoothstep(.75, .99,peak/limit));
            if(bracketGain<1.)w=max(.0001,w);
            result=vec4(color*(w/bracketGain),w);return;
        }
        if(fusion==2) {
            float z=lightDepth(sourceUV(uv,manualFocus));
            float disc=cocAt(z,planeAt(uv));
            float w=1./(1.+disc*disc*disc*disc);
            result=vec4(color*w,w);return;
        }
    }
    if(clipLevel>0. && max(color.r,max(color.g,color.b))>=clipLevel){
        result=vec4(channelClip?step(vec3(clipLevel),color):vec3(1.,.0,.68),1.);return;
    }
    color *= exp2(vec3(warmth, -wbTint, -warmth));
    if (rawOutput) { result = vec4(max(color,vec3(0)),(latentOutput || paperExposure)?irradiance:1.); return; }
    if(latentOutput){
        result=latentLayers(color,irradiance*filmSeconds);
        if(thermalHistory)result.a=min(65000.,texelFetch(anchorFrame,ivec2(gl_FragCoord.xy),0).g);
        return;
    }
    if(stock!=0) {
        vec3 developed=exposeFilm(color);
        if(paperExposure){
            float heat=thermalHistory?texelFetch(anchorFrame,ivec2(gl_FragCoord.xy),0).g:retainedHeat(irradiance*filmSeconds);
            developed=damagedPaper(developed,heat);
        }
        result=vec4(pow(clamp(developed,0.,1.),vec3(1./2.2)),1.);return;
    }
    color*=exp2(monitorGain);
    if (sensorPath) {
        color=max(color,vec3(0));
        color=color/(1.0+color);
    }
    float l = dot(color, vec3(0.2126, 0.7152, 0.0722));
    if (look == 1) color = (mix(vec3(l), color, 1.22) - 0.18) * 1.12 + 0.18;
    if (look == 2) color = mix(vec3(l), color, 0.88) * vec3(1.05, 0.97, 0.88)
            + vec3(0.002, 0.012, 0.023) * (1.0 - smoothstep(0.0, 0.5, l));
    if (look == 3) color = vec3(l);
    if (look == 4) color = (mix(vec3(l),color,.91)*.94+.017)*vec3(1.06,1.015,.98);
    if (look == 5) color = (mix(vec3(l),color,1.19)*1.06-.012)*vec3(.975,1.04,1.075);
    if (look == 6) color = mix(vec3(l),color,1.42)*1.07-.009;
    if (look == 7) color = mix(vec3(l),color,.78)*.87+.022;
    if (look == 8) color = (color+.19*color*(1.-color))*vec3(.97,1.035,1.075);
    if (look == 9) color = mix(vec3(l),color,.80)*.81+.052;
    if (look == 10) color = mix(vec3(l),color,.86)*vec3(.96,.842,.705)+vec3(.05,.035,.029);
    if (look == 11) color = vec3((dot(color,vec3(.30,.60,.10))-.18)*1.42+.18);
    float y=clamp(dot(color,vec3(.2126,.7152,.0722)),0.,1.);
    float bend=4.*y*(1.-y)*.02*mix(recipe.z,recipe.w,y);
    float k=1.+recipe.x*.05;
    color=((color-y)*k*(1.+recipe.y*.1)+(y-.18)*k+.18+bend)*vec3(1.+tintShift,1.,1.-tintShift);
    if(recipe.y<=-10. && tintShift==0.)color=vec3(color.g);
    result = vec4(filtered(pow(clamp(color, 0.0, 1.0), vec3(1.0 / 2.2))), texture(scene, uv).a);
}
