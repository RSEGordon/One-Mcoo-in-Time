package dev.mcoo.time;

import com.mojang.blaze3d.opengl.GlTexture;
import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;
import static org.lwjgl.opengl.GL33C.*;

/** Shared lens model. The sensor path exits before display grading, film and the creative LUT. */
final class PhotoPass {
    private int program, scatter, vao, fbo, copy, glow, lutTexture, width, height;
    private int merge, sensor, linear, separate, farLayer, nearLayer, nearRadius, underLayer;
    private CubeLut uploaded;
    private boolean failed;
    private int accumulation,instant,reference;
    boolean stackDrawn,rawGuide;
    boolean focusPending;
    private int probe, focusTexture, magnifier;
    private int flashProgram,flashLens,flashScene,flashLayer;
    private int mistProgram,mistTemp,mistNear,mistWide;
    boolean flashed;
    static final String VERTEX = """
            #version 330 core
            out vec2 uv;
            void main() {
                uv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
                gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
            }
            """;
    // Two separable Gaussian lobes. Accumulate in linear light before exposure;
    // fetch the full kernel, including its tails, rather than interpolating nine distant taps.
    private static final String MIST = """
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
            """;
    private static final String MERGE = """
            #version 330 core
            in vec2 uv;
            out vec4 result;
            uniform sampler2D base, reference, finalScene;
            void main() {
                ivec2 p = ivec2(gl_FragCoord.xy);
                vec3 before = texelFetch(reference,p,0).rgb;
                vec3 after = texelFetch(finalScene,p,0).rgb;
                // Approximate only the late, positive light increment; keep unclipped HDR underneath.
                vec3 late = max(pow(after,vec3(2.2))-pow(before,vec3(2.2)),vec3(0));
                result = vec4(texelFetch(base,p,0).rgb + late,1);
            }
            """;
    private static final String OPTICAL = """
            uniform sampler2D scene, depthMap;
            uniform sampler2D emitterDepth;
            uniform bool hasEmitters;
            uniform bool sensorPath;
            uniform vec4 tile;
            vec2 fullUV(vec2 p) {return p*tile.xy+tile.zw;}
            uniform vec2 focus, projection;
            uniform vec2 tiltSlope;
            uniform float lens, aperture, maxAperture, manualFocus, bokeh, arc, stars, sensorWidth, softness;
            uniform float catEye, longitudinal, spherical, nearStrength, distortion, breathing, irisCurve;
            uniform int blades, spikes;
            uniform float anamorphic, ringRadius, bubble, swirl;
            uniform bool fisheye,ninja,neutralStreak;
            uniform bool pipeLens;
            uniform float purpleEdge,glassWarmth;
            uniform float microContrast,veiling;
            const float PI = 3.14159265;
            uniform bool reverseDepth;
            uniform sampler2D distantMap;
            uniform vec3 distantProjection;
            float distanceAt(vec2 p) {
                p=clamp(p,vec2(.001),vec2(.999));
                float depth = textureLod(depthMap,p,0.0).r;
                if(distantProjection.y!=0.){
                    float lod=textureLod(distantMap,p,0.).r;
                    // Voxy marks vanilla occluders at the near endpoint and sky at the far one.
                    if(lod>0. && lod<1.){
                        float z=abs(distantProjection.y)/max(abs(mix(lod*2.-1.,lod,distantProjection.z)+distantProjection.x),1e-7);
                        if(z>0. && z<10000.)return z;
                    }
                }
                float ndc = reverseDepth?depth:depth * 2.0 - 1.0;
                return abs(projection.y) / max(abs(ndc + projection.x), 1e-6);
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
                float z=focalPlane();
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
            """;
    // Reject isolated edge samples. The center receives the most weight for small targets.
    private static final String PROBE = "#version 330 core\n" + OPTICAL + """
            out float measured;
            uniform vec4 subjectBox;
            void main() {
                vec2 stepUV=1.0/vec2(textureSize(depthMap,0));
                vec2 p=sourceUV(focus,manualFocus>0.0?manualFocus:1e6);
                float center=lightDepth(p);
                float a[9];
                for(int j=0;j<9;j++) {
                    vec2 t=p+stepUV*vec2(j%3-1,j/3-1);
                    a[j]=lightDepth(clamp(t,vec2(0),vec2(.99999)));
                }
                for(int i=0;i<5;i++) for(int j=i+1;j<9;j++) {
                    float lo=min(a[i],a[j]); a[j]=max(a[i],a[j]); a[i]=lo;
                }
                measured=abs(a[4]-center)<.03*center ? center : a[4];
                if(subjectBox.z>0.0) {
                    // A flower or railing may cross the box center. Test the upper body
                    // and shoulders for a visible surface at the subject's depth.
                    float nearest=1e8;
                    for(int i=0;i<9;i++) {
                        vec2 offset=vec2(i%3-1,i/3-1)*subjectBox.xy*.24;
                        float tap=distanceAt(p+offset);
                        if(abs(tap-subjectBox.z)<=subjectBox.w) nearest=min(nearest,tap);
                    }
                    if(nearest<1e8) measured=nearest;
                    return;
                }
                if((reverseDepth?textureLod(depthMap,p,0.0).r<=.0000001:textureLod(depthMap,p,0.0).r>=.9999999) && measured>=center*.999
                        && (distantProjection.y==0. || textureLod(distantMap,p,0.).r<=0. || textureLod(distantMap,p,0.).r>=1.)
                        && (!hasEmitters || textureLod(emitterDepth,p,0.0).r==0.0)) measured=10000.0;
            }
            """;
    private static final String ASSIST = "#version 330 core\n" + OPTICAL + """
            in vec2 uv;
            out vec4 result;
            uniform bool peaking;
            uniform bool focusBand;
            uniform vec2 cropExtent;
            uniform int focusingScreen;
            uniform bool waist;
            uniform float zebra;
            uniform int monitor;
            uniform float zoom;
            void main() {
                vec2 origin=clamp(focus-.5/zoom,vec2(0),vec2(1.0-1.0/zoom));
                vec2 p=origin+vec2(waist?1.-uv.x:uv.x,uv.y)/zoom;
                result=textureLod(scene,p,0.0);
                if(focusingScreen!=0 && manualFocus>0. && aperture>0.) {
                    vec2 dims=vec2(textureSize(scene,0));
                    vec2 local=(p-focus)*zoom*dims/dims.y;
                    float d=focusingScreen==2?max(abs(local.x)*.76,abs(local.y)*1.45):length(local);
                    if(d<.102) {
                        // The rangefinder sees the unwarped scene. Only its second window
                        // shifts, by the inverse-distance error across a 36 mm baseline.
                        float z=lightDepth(focusingScreen==2?p:sourceUV(p,manualFocus)),target=planeAt(p);
                        float baseline=focusingScreen==2?.036:lens/(1000.*maxAperture);
                        float disparity=clamp((1./max(.1,z)-1./target)*baseline*lens/sensorWidth,-.038,.038);
                        if(focusingScreen==1) {
                            vec2 q=p+vec2(sign(local.y)*disparity*.65,0.);
                            result=textureLod(scene,q,0.);
                            if(abs(local.y)<.001)result.rgb*=.4;
                        } else if(focusingScreen==2) {
                            vec3 other=textureLod(scene,p+vec2(disparity,0.),0.).rgb;
                            result.rgb=mix(result.rgb,other,.5)*vec3(1.1,1.04,.64)+vec3(.06,.045,0.);
                        } else {
                            vec2 grid=local*dims.y/5.;
                            float phase=mod(floor(grid.x)+2.*floor(grid.y)+step(1.,fract(grid.x)+fract(grid.y)),3.)*2.*PI/3.;
                            vec2 q=p+vec2(cos(phase),sin(phase))*disparity*.42;
                            result.rgb=textureLod(scene,q,0.).rgb*(1.+.32*cos(phase)*smoothstep(.0002,.005,abs(disparity)));
                        }
                        if(d>.098)result.rgb=mix(result.rgb,vec3(.92),.62);
                        return;
                    }
                }
                float level=dot(result.rgb,vec3(.2126,.7152,.0722));
                if(monitor==1){
                    result.rgb=level<.05?vec3(.36,.04,.68):level<.15?vec3(.07,.26,.94):
                        level<.42?vec3(level):level<.49?vec3(.12,.78,.32):level<.61?vec3(level):
                        level<.70?vec3(1.,.51,.67):level<.9?vec3(level):level<.97?vec3(1.,.84,.02):vec3(.98,.06,.03);
                    return;
                }
                if(monitor==3 && level<.075){result.rgb=vec3(.1,.15,.95);return;}
                if(zebra>0.0 && level>=zebra-.0001) {
                    float stripe=step(5.,mod(gl_FragCoord.x+gl_FragCoord.y,10.));
                    result.rgb=mix(result.rgb,vec3(stripe),.8);
                    return;
                }
                if((!peaking && !focusBand) || manualFocus<=0.0 || any(greaterThan(abs(p-.5),cropExtent)))return;
                float z=lightDepth(sourceUV(p,manualFocus));
                float target=planeAt(p);
                // Physical circle diameter on the sensor, independent of display resolution.
                float disc=lens*lens*abs(z-target)/(1000.*aperture*max(z,.01)*max(abs(target-lens*.001),.01));
                float tolerance=sensorWidth/1200.;
                if(focusBand){
                    float sharp=1.-smoothstep(.8,1.1,disc/tolerance);
                    result.rgb=mix(result.rgb*.48,result.rgb*vec3(.68,1.,.76)+vec3(0,.24,.12),sharp);
                    return;
                }
                if(disc>=tolerance*.55)return;
                vec2 stepUV=1.0/vec2(textureSize(scene,0));
                vec3 dx=textureLod(scene,p+vec2(stepUV.x,0),0).rgb-textureLod(scene,p-vec2(stepUV.x,0),0).rgb;
                vec3 dy=textureLod(scene,p+vec2(0,stepUV.y),0).rgb-textureLod(scene,p-vec2(0,stepUV.y),0).rgb;
                float strength=smoothstep(.15,.38,max(length(dx),length(dy)))*(1.-smoothstep(.16,.55,disc/tolerance));
                result.rgb=mix(result.rgb,vec3(1.0,.17,.035),strength*.95);
            }
            """;
    // One linear light layer per shutter, independent of the ambient time integral. The depth
    // field contains both opaque terrain and entities. No flash is written into borrowed targets.
    private static final String FLASH = "#version 330 core\n" + OPTICAL + """
            in vec2 uv;
            out vec4 result;
            uniform vec4 cameraRay;
            uniform vec3 energyRGB;
            uniform float head;
            vec3 pointAt(vec2 p){
                return vec3((p-.5)*cameraRay.xy+cameraRay.zw,-1.)*distanceAt(p);
            }
            vec3 tangent(vec3 p,vec2 stepUV){
                vec3 a=pointAt(uv+stepUV)-p,b=p-pointAt(uv-stepUV);
                return abs(a.z)<abs(b.z)?a:b;
            }
            float visibility(vec3 p,vec3 toHead){
                // Trace the short screen-space offset between the optical axis and hot shoe.
                // Off-screen blockers are unknown; do not extend the last depth texel.
                float shadow=0.;
                for(int i=1;i<=12;i++){
                    vec3 q=p+toHead*(float(i)/13.);
                    vec2 st=(q.xy/-q.z-cameraRay.zw)/cameraRay.xy+.5;
                    if(any(lessThan(st,vec2(.001))) || any(greaterThan(st,vec2(.999))))break;
                    float bias=max(.02,-q.z*.008);
                    shadow=max(shadow,smoothstep(bias,3.*bias,-q.z-distanceAt(st)));
                }
                return 1.-shadow;
            }
            void main(){
                vec3 p=pointAt(uv);
                if(-p.z>128. || p.z>=-.04){result=vec4(0.);return;}
                vec2 px=1./vec2(textureSize(depthMap,0));
                vec3 n=cross(tangent(p,vec2(px.x,0)),tangent(p,vec2(0,px.y)));
                n=dot(n,n)>1e-18?normalize(n):normalize(-p);
                vec3 toHead=vec3(.035,.14,0.)-p;
                float r2=max(.12,dot(toHead,toHead));
                float incidence=max(0.,dot(n,normalize(toHead)));
                vec2 angular=abs(toHead.xy)*head/(vec2(18.,12.)*max(.1,-p.z));
                float beam=1.-smoothstep(.70,1.40,max(angular.x,angular.y));
                if(beam<=0.){result=vec4(0.);return;}
                // The final game buffer has no universal albedo channel. Estimate reflectance
                // from chroma and local contrast, with a conservative floor for unlit surfaces.
                vec3 rgb=max(textureLod(scene,uv,0.).rgb,vec3(0));
                vec3 avg=max(textureLod(scene,uv,4.).rgb,vec3(0));
                if(!sensorPath){rgb=pow(rgb,vec3(2.2));avg=pow(avg,vec3(2.2));}
                float grey=dot(avg,vec3(.2126,.7152,.0722));
                vec3 reflectance=clamp(.22*(rgb+.004)/(mix(vec3(grey),avg,.42)+.006),.025,.88);
                float falloff=beam*(.055+.945*incidence*visibility(p,toHead))/r2;
                result=vec4(energyRGB*reflectance*falloff,1.);
            }
            """;
    // Freeze the optical response at the instant of the pulse, even during a long exposure.
    private static final String FLASH_LENS="#version 330 core\n"+OPTICAL+"""
            in vec2 uv;
            out vec4 result;
            uniform float shade,softFilter,circle;
            void main(){
                float target=planeAt(uv);
                vec2 p=sourceUV(uv,target),size=vec2(textureSize(scene,0));
                float z=distanceAt(p),radius=cocAt(z,target);
                vec3 light=textureLod(scene,p,0.).rgb;
                if(radius>.5){
                    float lod=max(0.,log2(radius/4.));
                    vec3 sum=vec3(0);float weight=0.;
                    for(int i=0;i<24;i++){
                        float a=float(i)*2.399963;
                        vec2 q=p+vec2(cos(a)/anamorphic,sin(a))*pupil(a)*radius*sqrt((float(i)+.5)/24.)/size;
                        float k=smoothstep(.85*z,.98*z,distanceAt(q));
                        sum+=textureLod(scene,q,lod).rgb*k;weight+=k;
                    }
                    if(weight>.001)light=mix(light,sum/weight,smoothstep(.5,1.8,radius));
                }
                if(softFilter>0.)light=mix(light,textureLod(scene,p,4.).rgb,.23*softFilter);
                vec2 axis=fullUV(p)*2.-1.;float r2=dot(axis,axis);
                light*=exp(-shade*r2*r2*.95);
                if(circle>0.){
                    vec2 mm=(fullUV(uv)-.5)*sensorWidth*size/tile.xy/(size.x/tile.x);
                    light*=1.-smoothstep(.445*circle,.5*circle,length(mm));
                }
                result=vec4(light,1.);
            }
            """;
    // Filter coverage and premultiplied background together. Sampling a normal color
    // mip first and testing only its center depth leaks bright foreground silhouettes.
    private static final String SEPARATE = "#version 330 core\n" + OPTICAL + """
            in vec2 uv;
            layout(location=0) out vec4 result;
            layout(location=1) out vec4 foreground;
            layout(location=2) out float weightedRadius;
            layout(location=3) out vec4 uncovered;
            void main() {
                float target=planeAt(uv), z=distanceAt(uv);
                float coverage = target<0.?0.:smoothstep(1.01, 1.08, z / target);
                vec3 rgb = texelFetch(scene, ivec2(gl_FragCoord.xy), 0).rgb;
                result = vec4(rgb * coverage, coverage);
                float radius=z<target || target<0. ? cocAt(z,target) : 0.0;
                float mask=smoothstep(1.0,3.0,radius);
                foreground=vec4(rgb*mask,mask);
                weightedRadius=radius*mask;
                uncovered=vec4(rgb*(1.0-mask),1.0-mask);
            }
            """;
    private static final String FRAGMENT = "#version 330 core\n" + OPTICAL + """
            in vec2 uv;
            out vec4 result;
            uniform sampler2D highlights, farColor;
            uniform sampler2D pulse;
            uniform bool usePulse;
            uniform bool pulseStack;
            uniform sampler2D nearColor, nearSize, underColor;
            uniform float diffusion, halo;
            uniform int diffuser;
            uniform sampler3D grade;
            uniform vec3 low, high;
            uniform float warmth, ev, vignette, fringe, lutMix;
            uniform float wbTint,clipLevel;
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
                float readVariance=1.0+7.0/max(1.0,isoGain);
                vec3 signal=(charge+normal*sqrt(charge+readVariance))/electrons;
                return clamp(signal,0.,8.*clamp(isoGain,0.5,1.));
            }
            uniform bool rawOutput, resolveStack, integrateCharge;
            uniform float elapsedGain;
            uniform int look, lutSize, stock, frameNo;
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
            uniform vec3 sensitivityRGB;
            uniform vec4 emulsion;
            uniform float reciprocity;
            vec3 exposeFilm(vec3 light) {
                light=max(light,vec3(0))*reciprocity;
                bool mono=emulsion.y==0.;
                vec3 response=mono?vec3(dot(light,sensitivityRGB)):light*sensitivityRGB;
                float grey=dot(response,vec3(.25,.65,.10));
                response=mix(response,vec3(grey),stock==4?.16:.042);
                vec3 logH=log2(max(response,vec3(.000001))/.18);
                vec3 slope=emulsion.x*(mono?vec3(1.):vec3(1.015,1.,.975));
                vec3 c=1./(1.+4.55556*exp2(-logH*slope));
                c=mix(vec3(dot(c,vec3(.25,.65,.10))),c,emulsion.y);
                if(stock==4)c=.036+c*.83;
                else if(stock==3)c=(c-.004)*1.035;
                else c=.004+.978*c;
                uvec3 h=scramble(uvec3(uint(gl_FragCoord.x)+65536u*uint(gl_FragCoord.y)+uint(frameNo)*19417u)^uvec3(57u,1441u,7919u));
                vec3 noise=vec3(h)*2.32830644e-10-.5;
                vec3 grain=mix(vec3(noise.g),noise,mono?0.:.36);
                c+=emulsion.z*grain*sqrt(max(vec3(0),c*(1.-c)));
                return mono?vec3(c.g):c;
            }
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
            vec3 throughLens(vec2 uv) {
                vec2 size = vec2(textureSize(scene, 0));
                float target=aperture>0.0 ? planeAt(uv) : 1e6;
                vec2 p0=sourceUV(uv,target);
                vec2 dir=normalize((fullUV(p0)-.5)*size/tile.xy+vec2(.0001));
                float squeezeAmount=squeeze(p0);
                vec3 color = sampleColor(p0);
                float radius = 0.0;
                if (aperture > 0.0) {
                    float z = distanceAt(p0);
                    radius = cocAt(z,target);
                    if (radius > 0.5) {
                        vec3 sum=vec3(0);
                        float weight = 0.0;
                        float lod = max(0.0,log2(radius/(4.5-1.65*softness)));
                        int taps = radius > 5.0 ? 48 : 16;
                        bool behind = target>0. && z > 1.01 * target;
                        for (int i = 0; i < taps; i++) {
                            float angle = float(i) * 2.399963;
                            float radial = (float(i)+.5)/float(taps);
                            vec2 d=pupilOffset(vec2(cos(angle),sin(angle)),dir,squeezeAmount);
                            vec2 p = p0 + d * pupil(angle) * pupilRadius(radial) * radius / size;
                            float w = (1.0-softness*.65*radial)*(1.0+spherical*(radial-.5)*1.5);
                            if (behind) {
                                vec4 farSample = textureLod(farColor,p,lod);
                                w *= farSample.a;
                                sum += decode(farSample.rgb / max(farSample.a, 1e-5)) * w;
                            } else {
                                w *= smoothstep(z*.85,z*.99,distanceAt(p));
                                sum += decode(textureLod(scene,p,lod).rgb) * w;
                            }
                            weight += w;
                        }
                        if(weight>.001) color=mix(color,sum/weight,smoothstep(.5,1.8,radius));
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
                if(stock!=0) {
                    float lod=max(1.,log2(size.y/140.));
                    vec3 spread=decode(textureLod(scene,p0,lod).rgb)*exp2(ev);
                    if(stock==4)color=mix(color,spread,.13);
                    vec3 haloLight=max(spread-.65,vec3(0));
                    color+=vec3(1.,.21,.07)*emulsion.w*dot(haloLight,vec3(.5,.4,.1));
                }
                if(usePulse && !pulseStack)color+=textureLod(pulse,uv,0.).rgb/(stock!=0?max(.01,reciprocity):1.);
                if(isoGain>0. && !integrateCharge) color=sensorSample(color);
                return color;
            }
            void main() {
                if(sweep){result=vec4(integrateMotion(uv),1.);return;}
                vec3 color;
                if(resolveStack) {
                    vec4 sum=texelFetch(scene,ivec2(gl_FragCoord.xy),0);
                    color=sum.rgb*elapsedGain/(fusion==0?1.:max(sum.a,1e-10));
                    if(usePulse)color+=textureLod(pulse,uv,0.).rgb/(stock!=0?max(.01,reciprocity):1.);
                    if(integrateCharge)color=sensorSample(color);
                } else {
                    vec2 samplePoint=uv;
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
                    result=vec4(1.,.0,.68,1.);return;
                }
                color *= exp2(vec3(warmth, -wbTint, -warmth));
                if (rawOutput) { result = vec4(max(color,vec3(0)),1); return; }
                if(stock!=0) {
                    result=vec4(pow(clamp(exposeFilm(color),0.,1.),vec3(1./2.2)),1.);return;
                }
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
            """;

    // Find compact light sources, then expand only the peaks into aperture and ghost sprites.
    private static final String PEAKS = "#version 330 core\n" + OPTICAL + """
            out vec3 energy;
            out float radius;
            out vec3 starColor;
            out vec2 starCenter;
            float peak(vec3 c) { return max(c.r,max(c.g,c.b)); }
            // Suppress neighbouring maxima at lamp scale, then locate the luminous
            // centroid. Keep full-resolution highlights for bokeh and ghosts.
            void findStar(ivec2 cell,ivec2 size){
                starColor=vec3(0);starCenter=vec2(0);
                int level=clamp(int(round(log2(float(size.y)/54.))),2,8);
                int stride=1<<level;
                if(stars<=.01 || any(notEqual(cell%stride,ivec2(0))))return;
                ivec2 q=cell/stride,dim=textureSize(scene,level);
                if(any(greaterThanEqual(q,dim)))return;
                float center=peak(texelFetch(scene,q,level).rgb);
                if(center<.045)return;
                vec2 moment=vec2(0);float mass=0.,rim=0.;vec3 light=vec3(0);
                for(int j=-2;j<=2;j++)for(int i=-2;i<=2;i++){
                    ivec2 n=q+ivec2(i,j);
                    if(any(lessThan(n,ivec2(0))) || any(greaterThanEqual(n,dim)))continue;
                    vec3 c=texelFetch(scene,n,level).rgb;
                    float v=peak(c);
                    if(v>center || (v==center && (j<0 || (j==0 && i<0))))return;
                    if(max(abs(i),abs(j))==2)rim+=v;
                    float w=max(0.,v-.04*center);
                    moment+=w*(vec2(n)+.5);mass+=w;light+=c*w;
                }
                vec2 pos=moment/(mass*vec2(dim));
                // Refine the coarse maximum so small lamps stay centred between cells.
                vec2 offset=vec2(0);float weight=0.,second=0.;
                for(int j=-3;j<=3;j++)for(int i=-3;i<=3;i++){
                    vec2 d=vec2(i,j)*float(stride)*.25/vec2(size);
                    float w=max(0.,peak(textureLod(scene,pos+d,float(level-2)).rgb)-.12*center);
                    vec2 px=d*vec2(size);
                    second+=dot(px,px)*w;offset+=d*w;weight+=w;
                }
                if(weight<=.0001)return;
                offset/=weight;pos+=offset;
                // For a uniform disc E[|x-centroid|²] = diameter²/8. Measure
                // angular extent in 1080p-equivalent pixels before making a sprite.
                vec2 mean=offset*vec2(size);
                float diameter=sqrt(8.*max(0.,second/weight-dot(mean,mean)))*1080./float(size.y);
                if(diameter>=26.)return;
                float r=aperture>0.?cocAt(lightDepth(pos),planeAt(pos))*540./float(size.y):0.;
                float strength=(1.-smoothstep(.08,.42,rim/(16.*center)))*(1.-smoothstep(.8,2.8,r));
                float high=peak(textureLod(scene,pos,float(level-3)).rgb);
                strength*=smoothstep(.55,.98,max(high,center))*(1.-smoothstep(9.,26.,diameter));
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
            """;
    private static final String SPRITES = "#version 330 core\n" + OPTICAL + """
            layout(points) in;
            layout(triangle_strip,max_vertices=16) out;
            in vec3 energy[];
            in float radius[];
            in vec3 starColor[];
            in vec2 starCenter[];
            out vec2 coord;
            flat out vec3 tint;
            flat out int kind;
            flat out vec2 direction;
            flat out float sourceZ;
            flat out float clipping;
            void sprite(vec2 center, float r, vec3 c, int type) {
                vec2 size=vec2(textureSize(scene,0));
                for (int i=0;i<4;i++) {
                    coord=vec2(i%2,i/2)*2.0-1.0;
                    tint=c; kind=type;
                    direction=normalize((fullUV(gl_in[0].gl_Position.xy*.5+.5)-.5)*size/tile.xy+vec2(.001));
                    clipping=type==0 ? squeeze(center*.5+.5) : 0.0;
                    sourceZ=lightDepth(gl_in[0].gl_Position.xy*.5+.5);
                    vec2 shape=type==0?vec2(1./anamorphic,1.):vec2(1.);
                    gl_Position=vec4(center+coord*shape*2.0*r/size,0,1);
                    EmitVertex();
                }
                EndPrimitive();
            }
            void main() {
                vec2 p=gl_in[0].gl_Position.xy;
                float r=radius[0], unit=float(textureSize(scene,0).y)/540.0;
                if(dot(starColor[0],vec3(1))>.002)sprite(starCenter[0],(45.+27.*min(2.5,stars))*unit,starColor[0]*stars*.55,1);
                if (dot(energy[0],vec3(1))<.002) return;
                if (r>2.0 && bokeh>0.0) sprite(p,r,energy[0]*bokeh*min(.56,(6.0+3.0*softness)*unit/r),0);
                if (arc>0.0 && length(p)>.08) {
                    sprite(-p*.68,32.0*unit,energy[0]*arc*.17,2);
                    sprite(-p*.29,11.0*unit,energy[0]*arc*.065,3);
                }
            }
            """;
    private static final String LIGHTS = "#version 330 core\n" + OPTICAL + """
            in vec2 coord;
            flat in vec3 tint;
            flat in int kind;
            flat in vec2 direction;
            flat in float sourceZ;
            flat in float clipping;
            out vec4 result;
            void main() {
                float a=atan(coord.y,coord.x), r=length(coord);
                vec3 c=tint;
                if(kind==0 || kind==3) {
                    // Intersection of two offset circular stops produces a tangential cat-eye.
                    vec2 shift=direction*clipping*.51;
                    float d=max(length(coord+shift),length(coord-shift))/pupil(a);
                    float edge = clamp(fwidth(d)*1.25,.085,.35);
                    if(d>1.0) discard;
                    float target = planeAt(gl_FragCoord.xy/vec2(textureSize(scene,0)));
                    if(kind==0 && distanceAt(gl_FragCoord.xy/vec2(textureSize(scene,0)))<min(sourceZ*.85,target*1.12)) discard;
                    c*=(.69+.15*smoothstep(.55,.88,d))*(1.0-smoothstep(1.0-edge-.14*softness,1.0,d));
                    if(kind==0) {
                        if(ringRadius>0.)c*=smoothstep(ringRadius-.06,ringRadius+.04,d)*1.45;
                        c*=mix(1.,.25+2.1*smoothstep(.67,.91,d),bubble);
                        float signZ=sourceZ<target ? 1.0 : -1.0;
                        c*=max(.05,1.0+spherical*(2.0*d*d-1.0));
                        c*=1.0+vec3(.58,-.6,.53)*longitudinal*signZ*smoothstep(.56,.93,d);
                    }
                    if(kind==3) c*=vec3(.38,1.0,.71);
                } else if(kind==1) {
                    float s=abs(cos(a*float(spikes)*.5));
                    float ray=pow(s,95.+650.*r);
                    c*=ray*exp(-r*2.8)*(1.-smoothstep(.70,1.,r))*(.44+.56*smoothstep(.0,.11,r));
                } else {
                    float caustic=r-.69+.12*dot(coord,direction);
                    vec3 band=(caustic+vec3(-.045,0,.045))/.055;
                    c*=exp(-band*band)*pow(max(0.0,dot(coord,direction)/max(r,.001)),3.0);
                }
                result=vec4(c,0.0);
            }
            """;

    static void attach(int program, int type, String source) {
        int shader = glCreateShader(type);
        try {
            glShaderSource(shader, source);
            glCompileShader(shader);
            if (glGetShaderi(shader, GL_COMPILE_STATUS) == 0) throw new IllegalStateException(glGetShaderInfoLog(shader));
            glAttachShader(program, shader);
        } finally { glDeleteShader(shader); }
    }

    private void init() {
        probe=screenProgram(PROBE);
        magnifier=screenProgram(ASSIST);
        focusTexture=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,focusTexture);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
        glTexImage2D(GL_TEXTURE_2D,0,GL_R32F,1,1,0,GL_RED,GL_FLOAT,0L);
        separate = glCreateProgram();
        attach(separate,GL_VERTEX_SHADER,VERTEX);
        attach(separate,GL_FRAGMENT_SHADER,SEPARATE);
        glLinkProgram(separate);
        if (glGetProgrami(separate,GL_LINK_STATUS)==0) throw new IllegalStateException(glGetProgramInfoLog(separate));
        merge = glCreateProgram();
        attach(merge,GL_VERTEX_SHADER,VERTEX);
        attach(merge,GL_FRAGMENT_SHADER,MERGE);
        glLinkProgram(merge);
        if (glGetProgrami(merge,GL_LINK_STATUS)==0) throw new IllegalStateException(glGetProgramInfoLog(merge));
        program = glCreateProgram();
        attach(program, GL_VERTEX_SHADER, VERTEX);
        attach(program, GL_FRAGMENT_SHADER, FRAGMENT);
        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) == 0) throw new IllegalStateException(glGetProgramInfoLog(program));
        scatter = glCreateProgram();
        attach(scatter, GL_VERTEX_SHADER, PEAKS);
        attach(scatter, GL_GEOMETRY_SHADER, SPRITES);
        attach(scatter, GL_FRAGMENT_SHADER, LIGHTS);
        glLinkProgram(scatter);
        if (glGetProgrami(scatter, GL_LINK_STATUS) == 0) throw new IllegalStateException(glGetProgramInfoLog(scatter));
        vao = glGenVertexArrays();
        fbo = glGenFramebuffers();
        copy = glGenTextures();
        glow = glGenTextures();
        lutTexture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, copy);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }

    private static int screenProgram(String fragment) {
        int id=glCreateProgram();
        try {
            attach(id,GL_VERTEX_SHADER,VERTEX);
            attach(id,GL_FRAGMENT_SHADER,fragment);
            glLinkProgram(id);
            if(glGetProgrami(id,GL_LINK_STATUS)==0) throw new IllegalStateException(glGetProgramInfoLog(id));
            return id;
        } catch(RuntimeException e) { glDeleteProgram(id); throw e; }
    }

    private int uniform(String name) { return glGetUniformLocation(program, name); }

    private void opticalUniforms(int id, Viewfinder view, int depth, org.joml.Matrix4fc projection, boolean raw) {
        var lens = view.optics;
        glUseProgram(id);
        glUniform1i(glGetUniformLocation(id,"reverseDepth"),reverseDepth?1:0);
        glUniform1i(glGetUniformLocation(id,"distantMap"),10);
        glUniform3f(glGetUniformLocation(id,"distantProjection"),DistantDepth.a,DistantDepth.texture==0?0:DistantDepth.b,DistantDepth.zeroToOne?1:0);
        var tile=Capture.tiles();
        if(tile==null) glUniform4f(glGetUniformLocation(id,"tile"),1,1,0,0);
        else glUniform4f(glGetUniformLocation(id,"tile"),tile.sx(),tile.sy(),tile.ox(),tile.oy());
        glUniform1i(glGetUniformLocation(id,"sensorPath"),raw?1:0);
        glUniform1i(glGetUniformLocation(id,"scene"),0);
        glUniform1i(glGetUniformLocation(id,"depthMap"),1);
        glUniform1i(glGetUniformLocation(id,"emitterDepth"),7);
        glUniform1i(glGetUniformLocation(id,"hasEmitters"),view.layers.depth!=0?1:0);
        glUniform1f(glGetUniformLocation(id,"lens"),view.mm());
        glUniform1f(glGetUniformLocation(id,"maxAperture"),view.maxAperture());
        glUniform1f(glGetUniformLocation(id,"softness"),view.kit.digital()?view.kit.softness*.5f:0);
        glUniform1f(glGetUniformLocation(id,"catEye"),lens.cat*.1f);
        float pupil=lens.pupilRatio(view);
        var glass=view.kit.lens;
        glUniform1i(glGetUniformLocation(id,"pipeLens"),glass==CameraKit.Lens.PIPE?1:0);
        glUniform1f(glGetUniformLocation(id,"purpleEdge"),glass==CameraKit.Lens.PURPLE?pupil*pupil:0);
        glUniform1f(glGetUniformLocation(id,"glassWarmth"),glass==CameraKit.Lens.TAK50?.09f:glass==CameraKit.Lens.FD35?.05f:0);
        glUniform2f(glGetUniformLocation(id,"tiltSlope"),view.shiftLens()?(float)Math.tan(Math.toRadians(.5*lens.tiltX)):0,
                view.shiftLens()?(float)Math.tan(Math.toRadians(.5*lens.tiltY)):0);
        float contrast=glass.contax()?.26f:glass.super35()?.14f:0;
        float veil=switch(glass){
            case SWIRL -> .085f;
            case JUP9 -> .12f;
            case TAK50,HEKTOR -> .07f;
            case FD35 -> .03f;
            case NOX50 -> .055f;
            case NOX35,NOX75 -> .025f;
            case CY50,CY85 -> .065f;
            case CY28,CY35 -> .035f;
            default -> 0;
        };
        glUniform1f(glGetUniformLocation(id,"microContrast"),contrast);
        glUniform1f(glGetUniformLocation(id,"veiling"),veil*pupil*pupil);
        glUniform1i(glGetUniformLocation(id,"ninja"),glass.ninja()?1:0);
        glUniform1i(glGetUniformLocation(id,"neutralStreak"),glass==CameraKit.Lens.SATURN35?1:0);
        glUniform1f(glGetUniformLocation(id,"anamorphic"),glass.squeeze);
        glUniform1f(glGetUniformLocation(id,"ringRadius"),glass==CameraKit.Lens.MIRROR?.52f:0);
        glUniform1f(glGetUniformLocation(id,"bubble"),glass==CameraKit.Lens.BUBBLE?pupil:0);
        glUniform1f(glGetUniformLocation(id,"swirl"),glass==CameraKit.Lens.SWIRL?1.32f*pupil:0);
        glUniform1i(glGetUniformLocation(id,"fisheye"),glass==CameraKit.Lens.FISH?1:0);
        glUniform1f(glGetUniformLocation(id,"irisCurve"),lens.curve());
        glUniform1f(glGetUniformLocation(id,"longitudinal"),lens.axial*.1f*pupil);
        glUniform1f(glGetUniformLocation(id,"spherical"),lens.sphere*.1f*pupil*pupil);
        glUniform1f(glGetUniformLocation(id,"nearStrength"),lens.near*.1f);
        glUniform1f(glGetUniformLocation(id,"distortion"),lens.warp(view));
        glUniform1f(glGetUniformLocation(id,"breathing"),lens.breath(view));
        glUniform1f(glGetUniformLocation(id,"sensorWidth"),view.sensorWidth());
        var job=Capture.drive();
        float focusPlane=job==null?view.af.plane:job.plane(view.af.plane);
        glUniform1f(glGetUniformLocation(id,"manualFocus"),focusPlane<=0?0:Math.max(lens.minimum(),focusPlane));
        glUniform1i(glGetUniformLocation(id,"blades"),lens.blades);
        glUniform2f(glGetUniformLocation(id,"focus"),view.af.x,view.af.y);
        glUniform1f(glGetUniformLocation(id,"aperture"),depth==0 || projection==null ? 0 : view.aperture());
        if (projection != null) glUniform2f(glGetUniformLocation(id,"projection"),projection.m22(),projection.m32());
    }

    private void bindLut(CubeLut lut) {
        glActiveTexture(GL_TEXTURE3);
        glBindSampler(3,0);
        glBindTexture(GL_TEXTURE_3D,lutTexture);
        if (lut == null || lut == uploaded) return;
        int size = lut.size();
        int side = lut.volume() ? size : 1;
        if (size > glGetInteger(GL_MAX_3D_TEXTURE_SIZE) && lut.volume()) throw new IllegalArgumentException("3D LUT too large");
        // Long 1D curves are packed into rows to fit the GL 3D texture size limit.
        int row = lut.volume() ? size : Math.min(size,1024);
        int rows = lut.volume() ? side : (size+row-1)/row;
        float[] data = lut.data();
        if (!lut.volume() && row*rows!=size) data = java.util.Arrays.copyOf(data,row*rows*3);
        int[] keys={GL_UNPACK_ALIGNMENT,GL_UNPACK_ROW_LENGTH,GL_UNPACK_SKIP_PIXELS,GL_UNPACK_SKIP_ROWS,
                GL_UNPACK_SKIP_IMAGES,GL_UNPACK_IMAGE_HEIGHT,GL_UNPACK_SWAP_BYTES};
        int[] old = java.util.Arrays.stream(keys).map(k -> glGetInteger(k)).toArray();
        try {
            for (int k : keys) glPixelStorei(k,k==GL_UNPACK_ALIGNMENT ? 1 : 0);
            glTexImage3D(GL_TEXTURE_3D,0,GL_RGB16F,row,rows,side,0,GL_RGB,GL_FLOAT,data);
        } finally { for (int i=0;i<keys.length;i++) glPixelStorei(keys[i],old[i]); }
        glTexParameteri(GL_TEXTURE_3D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_3D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_3D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_3D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_3D,GL_TEXTURE_WRAP_R,GL_CLAMP_TO_EDGE);
        uploaded = lut;
    }

    private record Exposure(float[] rgb, int before, boolean movie) {}

    void expose(Viewfinder v, FrameInput targets, float[] rgb, int w, int h, int before, boolean movie) {
        var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (w!=main.width || h!=main.height) throw new IllegalStateException("HDR and main resolution mismatch");
        render(v,targets,new Exposure(rgb,before,movie),false);
    }

    private boolean filmExposure,opticalFinder;
    int exposedFilm;
    void render(Viewfinder v, FrameInput targets) {
        if(v.kit.body!=CameraKit.Body.FILM){render(v,targets,null,false);return;}
        exposedFilm=0;
        try {
            if(Capture.stillSample()) {
                filmExposure=true;
                render(v,targets,null,false);
                filmExposure=false;
                if(!failed)exposedFilm=sensor;
            }
            opticalFinder=true;
            render(v,targets,null,false);
        } finally {filmExposure=opticalFinder=false;}
    }
    void assist(Viewfinder v, FrameInput targets) { render(v,targets,null,true); }

    private void measure(Viewfinder v,int depth,org.joml.Matrix4fc projection,int restore) {
        int pack=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        int[] keys={GL_PACK_SKIP_PIXELS,GL_PACK_SKIP_ROWS,GL_PACK_ROW_LENGTH,GL_PACK_SWAP_BYTES,GL_PACK_ALIGNMENT};
        int[] saved=java.util.Arrays.stream(keys).map(k->glGetInteger(k)).toArray();
        try {
            glBindBuffer(GL_PIXEL_PACK_BUFFER,0);
            for(int k:keys) glPixelStorei(k,k==GL_PACK_ALIGNMENT?1:0);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,focusTexture,0);
            glViewport(0,0,1,1);
            opticalUniforms(probe,v,depth,projection,false);
            glUniform4f(glGetUniformLocation(probe,"subjectBox"),v.af.frameW,v.af.frameH,v.af.expected,v.af.tolerance);
            glDrawArrays(GL_TRIANGLES,0,3);
            float[] result=new float[1];
            glReadPixels(0,0,1,1,GL_RED,GL_FLOAT,result);
            v.af.measured(result[0]);
        } finally {
            glBindBuffer(GL_PIXEL_PACK_BUFFER,pack);
            for(int i=0;i<keys.length;i++) glPixelStorei(keys[i],saved[i]);
            glViewport(0,0,width,height);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,restore,0);
        }
    }

    private boolean reverseDepth;
    private void illuminate(Viewfinder v,int depth,org.joml.Matrix4fc projection,boolean linearInput,int output){
        glActiveTexture(GL_TEXTURE0);
        int original=glGetInteger(GL_TEXTURE_BINDING_2D);
        if(flashProgram==0)flashProgram=screenProgram(FLASH);
        if(flashLens==0)flashLens=screenProgram(FLASH_LENS);
        if(flashScene==0)flashScene=allocateTexture(GL_RGBA16F);
        if(flashLayer==0){flashLayer=allocateTexture(GL_RGBA16F);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);}
        glBindTexture(GL_TEXTURE_2D,original);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,flashScene,0);
        opticalUniforms(flashProgram,v,depth,projection,linearInput);
        var gel=v.flash.gel;float energy=v.flash.strength(v);
        glUniform3f(glGetUniformLocation(flashProgram,"energyRGB"),energy*gel.r,energy*gel.g,energy*gel.b);
        glUniform1f(glGetUniformLocation(flashProgram,"head"),Flash.HEAD[v.flash.beam]);
        glUniform4f(glGetUniformLocation(flashProgram,"cameraRay"),2/projection.m00(),2/projection.m11(),
                projection.m20()/projection.m00(),projection.m21()/projection.m11());
        glDrawArrays(GL_TRIANGLES,0,3);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,flashLayer,0);
        glBindTexture(GL_TEXTURE_2D,flashScene);glGenerateMipmap(GL_TEXTURE_2D);
        opticalUniforms(flashLens,v,depth,projection,true);
        glUniform1f(glGetUniformLocation(flashLens,"shade"),v.optics.shade(v));
        glUniform1f(glGetUniformLocation(flashLens,"softFilter"),v.optics.diffusion());
        glUniform1f(glGetUniformLocation(flashLens,"circle"),v.film() && v.kit.imageCircle?v.kit.lens.circle():0);
        glDrawArrays(GL_TRIANGLES,0,3);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,output,0);
        glBindTexture(GL_TEXTURE_2D,original);
    }
    private int mistTexture(int w,int h){
        int id=glGenTextures();glBindTexture(GL_TEXTURE_2D,id);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA16F,w,h,0,GL_RGBA,GL_FLOAT,0L);
        return id;
    }
    private void blurMist(int source,int target,int level,boolean horizontal,float sigma,boolean decode){
        glUniform1i(glGetUniformLocation(mistProgram,"source"),source);
        glUniform1i(glGetUniformLocation(mistProgram,"level"),level);
        glUniform2i(glGetUniformLocation(mistProgram,"axis"),horizontal?1:0,horizontal?0:1);
        glUniform1f(glGetUniformLocation(mistProgram,"sigma"),sigma);
        glUniform1i(glGetUniformLocation(mistProgram,"decodeInput"),decode?1:0);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,target,0);
        glDrawArrays(GL_TRIANGLES,0,3);
    }
    private void diffuse(boolean linearInput,int output){
        if(mistProgram==0)mistProgram=screenProgram(MIST);
        int level=0;
        while((height>>level)>540 && (width>>level)>1)level++;
        int w=width>>level,h=height>>level;
        glActiveTexture(GL_TEXTURE12);glBindSampler(12,0);
        if(mistTemp==0){mistTemp=mistTexture(w,h);mistNear=mistTexture(w,h);mistWide=mistTexture(w,h);}
        glBindTexture(GL_TEXTURE_2D,mistTemp);
        glActiveTexture(GL_TEXTURE13);glBindSampler(13,0);glBindTexture(GL_TEXTURE_2D,mistNear);
        glViewport(0,0,w,h);glUseProgram(mistProgram);
        float narrow=Math.max(.8f,h/160f),broad=Math.max(1.5f,h/45f);
        blurMist(0,mistTemp,level,true,narrow,!linearInput);
        blurMist(12,mistNear,0,false,narrow,false);
        blurMist(13,mistTemp,0,true,broad,false);
        blurMist(12,mistWide,0,false,broad,false);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,output,0);
        glViewport(0,0,width,height);
        glActiveTexture(GL_TEXTURE12);glBindTexture(GL_TEXTURE_2D,mistWide);
    }
    private void render(Viewfinder v, FrameInput targets, Exposure exposure,boolean aid) {
        boolean raw = exposure != null;
        boolean stacking=!aid && !opticalFinder && Capture.stacking();
        if (failed) {
            if (raw) throw new IllegalStateException("Lens unavailable");
            return;
        }
        var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (!(main.getColorTexture() instanceof GlTexture color)) throw new IllegalStateException("OpenGL required");
        int nativeInput=aid?0:v.layers.combined!=0?v.layers.combined:Capture.base(main.width,main.height);
        boolean linearInput=raw || nativeInput!=0;
        var projection=targets.projection();
        int depth=targets.depth();
        reverseDepth=targets.vanilla() && projection!=null && projection.m32()>0;
        int active = glGetInteger(GL_ACTIVE_TEXTURE), previous = glGetInteger(GL_CURRENT_PROGRAM);
        int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING), read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int array = glGetInteger(GL_VERTEX_ARRAY_BINDING), unpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        int[] viewport = new int[4];
        glGetIntegerv(GL_VIEWPORT, viewport);
        boolean blend = glIsEnabledi(GL_BLEND, 0), z = glIsEnabled(GL_DEPTH_TEST);
        int src=glGetInteger(GL_BLEND_SRC_RGB), dst=glGetInteger(GL_BLEND_DST_RGB);
        int srcA=glGetInteger(GL_BLEND_SRC_ALPHA), dstA=glGetInteger(GL_BLEND_DST_ALPHA);
        int eq=glGetInteger(GL_BLEND_EQUATION_RGB), eqA=glGetInteger(GL_BLEND_EQUATION_ALPHA);
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST), cull = glIsEnabled(GL_CULL_FACE);
        glActiveTexture(GL_TEXTURE13);
        int tex13=glGetInteger(GL_TEXTURE_BINDING_2D),sampler13=glGetInteger(GL_SAMPLER_BINDING);
        glActiveTexture(GL_TEXTURE12);
        int tex12=glGetInteger(GL_TEXTURE_BINDING_2D),sampler12=glGetInteger(GL_SAMPLER_BINDING);
        glActiveTexture(GL_TEXTURE11);
        int tex11=glGetInteger(GL_TEXTURE_BINDING_2D),sampler11=glGetInteger(GL_SAMPLER_BINDING);
        glActiveTexture(GL_TEXTURE10);
        int tex10=glGetInteger(GL_TEXTURE_BINDING_2D),sampler10=glGetInteger(GL_SAMPLER_BINDING);
        glActiveTexture(GL_TEXTURE8);
        int tex8=glGetInteger(GL_TEXTURE_BINDING_2D), sampler8=glGetInteger(GL_SAMPLER_BINDING);
        glActiveTexture(GL_TEXTURE7);
        int tex7=glGetInteger(GL_TEXTURE_BINDING_2D), sampler7=glGetInteger(GL_SAMPLER_BINDING);
        glActiveTexture(GL_TEXTURE6);
        int tex6=glGetInteger(GL_TEXTURE_BINDING_2D), sampler6=glGetInteger(GL_SAMPLER_BINDING);
        glActiveTexture(GL_TEXTURE5);
        int tex5=glGetInteger(GL_TEXTURE_BINDING_2D), sampler5=glGetInteger(GL_SAMPLER_BINDING);
        glActiveTexture(GL_TEXTURE4);
        int tex4=glGetInteger(GL_TEXTURE_BINDING_2D), sampler4=glGetInteger(GL_SAMPLER_BINDING);
        glActiveTexture(GL_TEXTURE3);
        int tex3=glGetInteger(GL_TEXTURE_BINDING_3D), sampler3=glGetInteger(GL_SAMPLER_BINDING);
        glActiveTexture(GL_TEXTURE2);
        int tex2=glGetInteger(GL_TEXTURE_BINDING_2D), sampler2=glGetInteger(GL_SAMPLER_BINDING);
        glActiveTexture(GL_TEXTURE1);
        int tex1 = glGetInteger(GL_TEXTURE_BINDING_2D), sampler1 = glGetInteger(GL_SAMPLER_BINDING);
        glActiveTexture(GL_TEXTURE0);
        int tex0 = glGetInteger(GL_TEXTURE_BINDING_2D), sampler0 = glGetInteger(GL_SAMPLER_BINDING);
        try {
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
            if (program == 0) init();
            glBindFramebuffer(GL_FRAMEBUFFER, fbo);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color.glId(), 0);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
                throw new IllegalStateException("Invalid viewfinder target");
            glBindSampler(0, 0);
            glBindTexture(GL_TEXTURE_2D, copy);
            // The assist pass copies only level zero. HDR preview may never generate mips on copy.
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,aid?GL_LINEAR:GL_LINEAR_MIPMAP_LINEAR);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            if (main.width != width || main.height != height) {
                releaseSensor();
                releaseDepthLayers();
                width = main.width;
                height = main.height;
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
                glBindTexture(GL_TEXTURE_2D,glow);
                glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA16F,width,height,0,GL_RGBA,GL_FLOAT,0L);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
                glBindTexture(GL_TEXTURE_2D,copy);
            }
            glViewport(0,0,width,height);
            glDisablei(GL_BLEND,0);
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_SCISSOR_TEST);
            glDisable(GL_CULL_FACE);
            glBindVertexArray(vao);
            if(nativeInput!=0) {
                if(raw) {
                    if(sensor==0) sensor=allocateTexture(GL_RGBA32F);
                    glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,sensor,0);
                }
                glBindTexture(GL_TEXTURE_2D,nativeInput);
            } else if (raw) prepareSensor(exposure,color.glId());
            else glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
            if(filmExposure){
                if(sensor==0){
                    int input=glGetInteger(GL_TEXTURE_BINDING_2D);
                    sensor=allocateTexture(GL_RGBA32F);glBindTexture(GL_TEXTURE_2D,input);
                }
                glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,sensor,0);
            }
            int output=raw || filmExposure?sensor:color.glId();
            if(!aid && (nativeInput==0 || raw || !v.layers.mipsReady)) {
                glGenerateMipmap(GL_TEXTURE_2D);
                if(nativeInput!=0) v.layers.mipsReady=true;
            }
            glActiveTexture(GL_TEXTURE10);
            glBindSampler(10,0);glBindTexture(GL_TEXTURE_2D,DistantDepth.texture);
            glActiveTexture(GL_TEXTURE7);
            glBindSampler(7,0);
            glBindTexture(GL_TEXTURE_2D,v.layers.depth);
            glActiveTexture(GL_TEXTURE1);
            glBindSampler(1, 0);
            glBindTexture(GL_TEXTURE_2D, depth);
            if(aid) {
                opticalUniforms(magnifier,v,depth,projection,false);
                glUniform1i(glGetUniformLocation(magnifier,"peaking"),v.af.peaking && depth!=0 && projection!=null?1:0);
                glUniform1i(glGetUniformLocation(magnifier,"focusBand"),v.focusBand && v.kit.digital() && depth!=0 && projection!=null?1:0);
                double ratio=v.cropRatio()*height/width;
                glUniform2f(glGetUniformLocation(magnifier,"cropExtent"),.5f*(float)Math.min(1,ratio),.5f*(float)Math.min(1,1/ratio));
                glUniform1i(glGetUniformLocation(magnifier,"waist"),v.waist()?1:0);
                glUniform1i(glGetUniformLocation(magnifier,"focusingScreen"),v.display==3 || v.menu?0:v.focusScreen());
                glUniform1f(glGetUniformLocation(magnifier,"zoom"),v.display==3 || v.menu?1:v.af.magnification());
                glUniform1f(glGetUniformLocation(magnifier,"zebra"),v.ae.zebraLevel());
                glUniform1i(glGetUniformLocation(magnifier,"monitor"),v.kit.digital()?v.ae.monitor:0);
                glDrawArrays(GL_TRIANGLES,0,3);
                return;
            }
            if(focusPending) {
                focusPending=false;
                var run=Capture.drive();
                if(run!=null && !run.continuous && run.lockedPlane>0) v.af.plane=run.lockedPlane;
                else if(v.af.update(v,System.nanoTime())) {
                    if(depth!=0 && projection!=null) measure(v,depth,projection,output);
                    else v.af.measured(0);
                }
                if(run!=null && run.lockedPlane<=0) run.lockedPlane=v.af.plane;
            }
            if(opticalFinder && v.kit.rangefinder)return;
            boolean pulse=!opticalFinder && Capture.stillSample() && v.flash.fires(v) && depth!=0 && projection!=null;
            if(pulse){
                if(!stacking || Capture.drive().samples==0)illuminate(v,depth,projection,linearInput,output);
                flashed=true;
            }
            glActiveTexture(GL_TEXTURE11);glBindSampler(11,0);glBindTexture(GL_TEXTURE_2D,pulse?flashLayer:0);
            if (v.aperture()>0 && depth!=0 && projection!=null) {
                boolean near = v.optics.near>0;
                farLayer=depthLayer(4,farLayer,GL_RGBA16F);
                if(near) {
                    nearLayer=depthLayer(5,nearLayer,GL_RGBA16F);
                    nearRadius=depthLayer(6,nearRadius,GL_R16F);
                    underLayer=depthLayer(8,underLayer,GL_RGBA16F);
                    glDrawBuffers(new int[]{GL_COLOR_ATTACHMENT0,GL_COLOR_ATTACHMENT1,GL_COLOR_ATTACHMENT2,GL_COLOR_ATTACHMENT3});
                }
                try {
                    if (glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)
                        throw new IllegalStateException("Depth layers incomplete");
                    opticalUniforms(separate,v,depth,projection,linearInput);
                    glDrawArrays(GL_TRIANGLES,0,3);
                } finally {
                    if(near) {
                        glDrawBuffer(GL_COLOR_ATTACHMENT0);
                        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT1,GL_TEXTURE_2D,0,0);
                        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT2,GL_TEXTURE_2D,0,0);
                        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT3,GL_TEXTURE_2D,0,0);
                    }
                    glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,output,0);
                }
                for(int i=4;i<=(near?8:4);i++) {
                    if(i==7) continue;
                    glActiveTexture(GL_TEXTURE0+i);
                    glGenerateMipmap(GL_TEXTURE_2D);
                }
            }
            Optics o = v.optics;
            if(o.halo()>0)diffuse(linearInput,output);
            // Never fill gaps in Clair's layer: area and occluded lamps are deliberately dark.
            float stars = Capture.hasClair() ? 0f : v.diffraction();
            boolean lights = v.kit.lens.squeeze>1 || o.arc>0 || stars>0 || (o.bokeh>0 && v.aperture()>0);
            if (lights) {
                glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,glow,0);
                glClearBufferfv(GL_COLOR,0,new float[4]);
                opticalUniforms(scatter,v,depth,projection,linearInput);
                glUniform1f(glGetUniformLocation(scatter,"bokeh"),o.bokeh*.1f);
                glUniform1f(glGetUniformLocation(scatter,"arc"),o.arc*.1f);
                glUniform1f(glGetUniformLocation(scatter,"stars"),stars);
                glUniform1i(glGetUniformLocation(scatter,"spikes"),o.spikes());
                glEnablei(GL_BLEND,0);
                glBlendEquation(GL_FUNC_ADD);
                glBlendFunc(GL_ONE,GL_ONE);
                glDrawArrays(GL_POINTS,0,((width+3)/4)*((height+3)/4));
                glDisablei(GL_BLEND,0);
                glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,output,0);
            }
            glActiveTexture(GL_TEXTURE2);
            glBindSampler(2,0);
            glBindTexture(GL_TEXTURE_2D,glow);
            bindLut(raw&&!stacking?null:o.lut);
            opticalUniforms(program,v,depth,projection,linearInput);
            glUniform1i(uniform("resolveStack"),0);
            glUniform1i(uniform("pulse"),11);
            glUniform1i(uniform("usePulse"),pulse?1:0);
            glUniform1i(uniform("pulseStack"),stacking?1:0);
            glUniform1i(uniform("integrateCharge"),stacking && Capture.drive().duration!=0 && v.kit.digital() && Capture.stillSample()?1:0);
            glUniform1i(uniform("alignment"),0);
            glUniform1i(uniform("anchorFrame"),9);
            glUniform1f(uniform("imageCircle"),v.kit.body==CameraKit.Body.FILM && v.kit.imageCircle?v.kit.lens.circle():0);
            glUniform1i(uniform("sweep"),0);
            var fusion=stacking?Capture.drive().stack:TimedDrive.Stack.OFF;
            glUniform1i(uniform("fusion"),fusion==TimedDrive.Stack.HDR?1:fusion==TimedDrive.Stack.DEPTH?2:0);
            glUniform1f(uniform("bracketGain"),fusion==TimedDrive.Stack.HDR?Math.scalb(1f,Capture.drive().offsetEV()):1);
            glUniform1i(uniform("rawOutput"),raw?1:0);
            glUniform1i(uniform("highlights"),2);
            glUniform1i(uniform("farColor"),4);
            glUniform1i(uniform("nearColor"),5);
            glUniform1i(uniform("nearSize"),6);
            glUniform1i(uniform("underColor"),8);
            glUniform1i(uniform("diffuser"),o.diffuser);
            glUniform1f(uniform("diffusion"),o.diffusion());
            glUniform1f(uniform("halo"),o.halo());
            glUniform1i(uniform("mistWide"),12);
            glUniform1i(uniform("mistNear"),13);
            glUniform1i(uniform("scatterOn"),lights?1:0);
            glUniform1i(uniform("grade"),3);
            glUniform1f(uniform("vignette"),o.shade(v));
            glUniform1f(uniform("fringe"),o.lateral(v));
            glUniform1f(uniform("lutMix"),o.mix*.1f);
            glUniform1i(uniform("lutSize"),o.lut==null ? 0 : (o.lut.volume()?1:-1)*o.lut.size());
            if (o.lut!=null) {
                glUniform3fv(uniform("low"),o.lut.min());
                glUniform3fv(uniform("high"),o.lut.max());
            }
            glUniform1f(uniform("ev"), opticalFinder?0:v.exposure()+(linearInput?v.calibration()/3f:0));
            Recipe recipe=v.kit.digital()?v.recipe:Recipe.PRESETS[0];
            glUniform4f(uniform("recipe"),recipe.contrast(),recipe.saturation(),recipe.shadows(),recipe.highlights());
            glUniform1f(uniform("tintShift"),recipe.tint()*.025f);
            glUniform1f(uniform("isoGain"),v.kit.digital() && Capture.stillSample()?v.iso()/100f:0f);
            glUniform1ui(uniform("sampleSeed"),v.sampleSeed);
            glUniform1f(uniform("warmth"), raw && !exposure.movie ? 0 : (v.kelvin() - 5600) / 3200f);
            glUniform1f(uniform("wbTint"),v.kit.digital() && (!raw || exposure.movie)?v.tint():0);
            boolean clipping=v.kit.digital() && v.ae.monitor==2 && v.display!=3 && !raw && linearInput && !stacking
                    && !Capture.stillSample() && Capture.drive()==null && Capture.recordingLabel()==null && !v.settings.open && !v.menu;
            glUniform1f(uniform("clipLevel"),clipping?8*Math.min(1f,v.iso()/100f):0);
            if(!raw)rawGuide=clipping;
            glUniform1i(uniform("look"), v.look);
            var stock=opticalFinder?null:v.kit.stock();
            glUniform1i(uniform("stock"),stock==null?0:stock.medium.ordinal()+1);
            if(stock!=null){
                glUniform3f(uniform("sensitivityRGB"),stock.red,stock.green,stock.blue);
                glUniform4f(uniform("emulsion"),stock.contrast,stock.chroma,stock.grain,stock.halo);
                double seconds=v.shutter()==0?1:1/v.shutter();
                glUniform1f(uniform("reciprocity"),(float)Math.pow(Math.max(1,seconds),-stock.loss));
                glUniform1i(uniform("frameNo"),v.kit.remaining()+stock.ordinal()*37);
            }
            if(stacking) {
                integrate(v,filmExposure?sensor:color.glId(),raw,exposure!=null && exposure.movie,depth!=0 && projection!=null);
                stackDrawn=true;
            } else {
                glDrawArrays(GL_TRIANGLES, 0, 3);
                if (raw) transfer(exposure.rgb,false);
            }
        } catch (RuntimeException e) {
            failed = true;
            if (raw) throw e;
            if (stacking) Capture.fail(e);
            Capture.status = "取景效果不可用，查看 latest.log";
            LoggerFactory.getLogger("OneMcooInTime").error("Viewfinder pass failed", e);
        } finally {
            glUseProgram(previous);
            glBindVertexArray(array);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
            glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            glBlendEquationSeparate(eq,eqA);
            glBlendFuncSeparate(src,dst,srcA,dstA);
            if (blend) glEnablei(GL_BLEND, 0); else glDisablei(GL_BLEND,0);
            if (z) glEnable(GL_DEPTH_TEST);
            if (scissor) glEnable(GL_SCISSOR_TEST);
            if (cull) glEnable(GL_CULL_FACE);
            glActiveTexture(GL_TEXTURE13);glBindTexture(GL_TEXTURE_2D,tex13);glBindSampler(13,sampler13);
            glActiveTexture(GL_TEXTURE12);glBindTexture(GL_TEXTURE_2D,tex12);glBindSampler(12,sampler12);
            glActiveTexture(GL_TEXTURE11);glBindTexture(GL_TEXTURE_2D,tex11);glBindSampler(11,sampler11);
            glActiveTexture(GL_TEXTURE10);glBindTexture(GL_TEXTURE_2D,tex10);glBindSampler(10,sampler10);
            glActiveTexture(GL_TEXTURE8);
            glBindTexture(GL_TEXTURE_2D,tex8);
            glBindSampler(8,sampler8);
            glActiveTexture(GL_TEXTURE7);
            glBindTexture(GL_TEXTURE_2D,tex7);
            glBindSampler(7,sampler7);
            glActiveTexture(GL_TEXTURE6);
            glBindTexture(GL_TEXTURE_2D,tex6);
            glBindSampler(6,sampler6);
            glActiveTexture(GL_TEXTURE5);
            glBindTexture(GL_TEXTURE_2D,tex5);
            glBindSampler(5,sampler5);
            glActiveTexture(GL_TEXTURE4);
            glBindTexture(GL_TEXTURE_2D,tex4);
            glBindSampler(4,sampler4);
            glActiveTexture(GL_TEXTURE3);
            glBindTexture(GL_TEXTURE_3D,tex3);
            glBindSampler(3,sampler3);
            glActiveTexture(GL_TEXTURE2);
            glBindTexture(GL_TEXTURE_2D,tex2);
            glBindSampler(2,sampler2);
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, tex1);
            glBindSampler(1, sampler1);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, tex0);
            glBindSampler(0, sampler0);
            glActiveTexture(active);
        }
    }

    // Integrate after optics but before white balance, display mapping, stock and LUT.
    // The first frame overwrites the target; subsequent frames use a running mean or max.
    private void integrate(Viewfinder view,int display,boolean raw,boolean log,boolean hasDepth) {
        var job=Capture.drive();
        boolean fusion=job.stack==TimedDrive.Stack.HDR || job.stack==TimedDrive.Stack.DEPTH;
        float weight=job.sampleWeight(System.nanoTime());
        if(accumulation==0) {
            glActiveTexture(GL_TEXTURE0);
            int scene=glGetInteger(GL_TEXTURE_BINDING_2D);
            accumulation=allocateTexture(GL_RGBA32F);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
            glBindTexture(GL_TEXTURE_2D,scene);
        }
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,accumulation,0);
        if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)
            throw new IllegalStateException("Exposure target incomplete");
        glUniform1i(uniform("rawOutput"),1);
        float warmth=(view.kelvin()-5600)/3200f;
        glUniform1f(uniform("warmth"),log?warmth:0);
        glUniform1f(uniform("wbTint"),log?view.tint():0);
        boolean align=hasDepth && job.frames>1 && job.tiles==null && job.stack!=TimedDrive.Stack.DEPTH && !log;
        int previousTexture=0,previousSampler=0;
        if(align){
            glActiveTexture(GL_TEXTURE9);
            previousTexture=glGetInteger(GL_TEXTURE_BINDING_2D);previousSampler=glGetInteger(GL_SAMPLER_BINDING);
            glBindSampler(9,0);
            if(reference==0){reference=allocateTexture(GL_RGBA32F);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);}
            glUniform1f(uniform("frameGain"),fusion?Math.scalb(1f,(job.samples-2)*job.step):1);
            if(job.samples==1){
                glBindTexture(GL_TEXTURE_2D,0);
                glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,reference,0);
                glUniform1i(uniform("alignment"),1);glDrawArrays(GL_TRIANGLES,0,3);
                glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,accumulation,0);
                glUniform1i(uniform("alignment"),0);
            }else glUniform1i(uniform("alignment"),2);
            job.motion.align(program,view,job.samples==1);
            glBindTexture(GL_TEXTURE_2D,reference);
        }
        boolean sweep=hasDepth && job.duration!=0 && !job.trails && view.kit.digital()
                && job.motion.upload(program,view,job.samples==1);
        if(sweep) {
            glActiveTexture(GL_TEXTURE0);
            int input=glGetInteger(GL_TEXTURE_BINDING_2D);
            if(instant==0) {
                instant=allocateTexture(GL_RGBA16F);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
                glBindTexture(GL_TEXTURE_2D,input);
            }
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,instant,0);
            glDrawArrays(GL_TRIANGLES,0,3);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,accumulation,0);
            glBindTexture(GL_TEXTURE_2D,instant);
            glUniform1i(uniform("sweep"),1);
            glUniform1f(uniform("covered"),job.shutterFraction);
            weight*=1f+job.initialStep/(float)Math.max(1,job.previous-job.opened);
        }
        float[] blendColor=new float[4];
        glGetFloatv(GL_BLEND_COLOR,blendColor);
        try {
            if(job.samples>1) {
                glEnablei(GL_BLEND,0);
                glBlendEquation(job.trails?GL_MAX:GL_FUNC_ADD);
                glBlendColor(0,0,0,weight);
                if(fusion)glBlendFunc(GL_ONE,GL_ONE);
                else glBlendFunc(GL_CONSTANT_ALPHA,GL_ONE_MINUS_CONSTANT_ALPHA);
            }
            glDrawArrays(GL_TRIANGLES,0,3);
        } finally {
            glDisablei(GL_BLEND,0);
            if(align){
                glUniform1i(uniform("alignment"),0);
                glActiveTexture(GL_TEXTURE9);glBindTexture(GL_TEXTURE_2D,previousTexture);glBindSampler(9,previousSampler);
            }
            glBlendColor(blendColor[0],blendColor[1],blendColor[2],blendColor[3]);
        }
        glUniform1i(uniform("sweep"),0);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D,accumulation);
        glUniform1i(uniform("resolveStack"),1);
        glUniform1f(uniform("elapsedGain"),job.elapsedGain());
        if(raw && job.ready) {
            boolean resolve=fusion || job.duration!=0 && view.kit.digital() && Capture.stillSample();
            if(resolve) {
                glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,sensor,0);
                glDrawArrays(GL_TRIANGLES,0,3);
            }
            float[] result=Capture.stackOutput(width,height);
            transfer(result,false);
            float gain=job.elapsedGain();
            if(!resolve && gain!=1) for(int i=0;i<result.length;i++) result[i]*=gain;
        }
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,display,0);
        glUniform1i(uniform("rawOutput"),0);
        glUniform1f(uniform("warmth"),log?0:warmth);
        glUniform1f(uniform("wbTint"),log?0:view.tint());
        glDrawArrays(GL_TRIANGLES,0,3);
    }

    private int depthLayer(int unit,int id,int format) {
        glActiveTexture(GL_TEXTURE0+unit);
        glBindSampler(unit,0);
        if(id==0) id=allocateTexture(format);
        else glBindTexture(GL_TEXTURE_2D,id);
        int attachment=unit==8?GL_COLOR_ATTACHMENT3:GL_COLOR_ATTACHMENT0+unit-4;
        glFramebufferTexture2D(GL_FRAMEBUFFER,attachment,GL_TEXTURE_2D,id,0);
        return id;
    }

    private void releaseDepthLayers() {
        if (farLayer!=0) glDeleteTextures(farLayer);
        if (nearLayer!=0) glDeleteTextures(nearLayer);
        if (nearRadius!=0) glDeleteTextures(nearRadius);
        if (underLayer!=0) glDeleteTextures(underLayer);
        nearLayer=nearRadius=farLayer=underLayer=0;
    }

    private int allocateTexture(int format) {
        int id=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,id);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D,0,format,width,height,0,format==GL_R16F?GL_RED:GL_RGBA,GL_FLOAT,0L);
        return id;
    }

    private void prepareSensor(Exposure exposure,int finalScene) {
        if (sensor==0) sensor=allocateTexture(GL_RGBA32F);
        if (linear==0) linear=allocateTexture(GL_RGBA32F);
        glBindTexture(GL_TEXTURE_2D,linear);
        transfer(exposure.rgb,true);
        if (exposure.before!=0) {
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,sensor,0);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
            glActiveTexture(GL_TEXTURE1); glBindSampler(1,0); glBindTexture(GL_TEXTURE_2D,exposure.before);
            glActiveTexture(GL_TEXTURE2); glBindSampler(2,0); glBindTexture(GL_TEXTURE_2D,finalScene);
            glUseProgram(merge);
            glUniform1i(glGetUniformLocation(merge,"base"),0);
            glUniform1i(glGetUniformLocation(merge,"reference"),1);
            glUniform1i(glGetUniformLocation(merge,"finalScene"),2);
            glDrawArrays(GL_TRIANGLES,0,3);
            glActiveTexture(GL_TEXTURE0);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR_MIPMAP_LINEAR);
            int swap=linear; linear=sensor; sensor=swap;
            glBindTexture(GL_TEXTURE_2D,linear);
        }
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,sensor,0);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)
            throw new IllegalStateException("Float sensor FBO incomplete");
    }

    private void transfer(float[] rgb, boolean upload) {
        int[] keys=upload ? new int[]{GL_UNPACK_ALIGNMENT,GL_UNPACK_ROW_LENGTH,GL_UNPACK_SKIP_PIXELS,GL_UNPACK_SKIP_ROWS,GL_UNPACK_SWAP_BYTES}
                : new int[]{GL_PACK_ALIGNMENT,GL_PACK_ROW_LENGTH,GL_PACK_SKIP_PIXELS,GL_PACK_SKIP_ROWS,GL_PACK_SWAP_BYTES};
        int[] saved=java.util.Arrays.stream(keys).map(k->glGetInteger(k)).toArray();
        int pack=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        try {
            for (int i=0;i<keys.length;i++) glPixelStorei(keys[i],i==0?1:0);
            if (upload) glTexSubImage2D(GL_TEXTURE_2D,0,0,0,width,height,GL_RGB,GL_FLOAT,rgb);
            else {
                if(Capture.tiles()!=null)Capture.tiles().readRaw();
                else {
                    glBindBuffer(GL_PIXEL_PACK_BUFFER,0);
                    glReadPixels(0,0,width,height,GL_RGB,GL_FLOAT,rgb);
                }
            }
        } finally {
            glBindBuffer(GL_PIXEL_PACK_BUFFER,pack);
            for (int i=0;i<keys.length;i++) glPixelStorei(keys[i],saved[i]);
        }
    }

    private void releaseSensor() {
        if(mistTemp!=0)glDeleteTextures(mistTemp);
        if(mistNear!=0)glDeleteTextures(mistNear);
        if(mistWide!=0)glDeleteTextures(mistWide);
        mistTemp=mistNear=mistWide=0;
        if(flashScene!=0)glDeleteTextures(flashScene);
        if(flashLayer!=0)glDeleteTextures(flashLayer);
        flashScene=flashLayer=0;
        if(reference!=0)glDeleteTextures(reference);
        reference=0;
        if(instant!=0)glDeleteTextures(instant);
        instant=0;
        if(accumulation!=0) glDeleteTextures(accumulation);
        accumulation=0;
        if (sensor!=0) glDeleteTextures(sensor);
        if (linear!=0) glDeleteTextures(linear);
        sensor=linear=0;
    }

    void close() {
        if(mistProgram!=0)glDeleteProgram(mistProgram);
        mistProgram=0;
        if(flashProgram!=0)glDeleteProgram(flashProgram);
        if(flashLens!=0)glDeleteProgram(flashLens);
        flashProgram=flashLens=0;
        if(probe!=0) glDeleteProgram(probe);
        if(magnifier!=0) glDeleteProgram(magnifier);
        if(focusTexture!=0) glDeleteTextures(focusTexture);
        probe=magnifier=focusTexture=0;
        releaseSensor();
        if (separate!=0) glDeleteProgram(separate);
        releaseDepthLayers();
        separate=farLayer=0;
        if (merge!=0) glDeleteProgram(merge);
        merge=0;
        if (program != 0) glDeleteProgram(program);
        if (scatter != 0) glDeleteProgram(scatter);
        if (glow != 0) glDeleteTextures(glow);
        if (lutTexture != 0) glDeleteTextures(lutTexture);
        scatter = glow = lutTexture = 0;
        uploaded = null;
        if (vao != 0) glDeleteVertexArrays(vao);
        if (copy != 0) glDeleteTextures(copy);
        if (fbo != 0) glDeleteFramebuffers(fbo);
        program = vao = copy = fbo = width = height = 0;
    }
}
