// Film-only stages. stock follows Medium.ordinal()+1, zero bypasses film.
const int REVERSAL=3, PAPER=4;
uniform vec3 sensitivityRGB;
uniform vec4 emulsion; // contrast, instant paper chroma, granularity, scatter
uniform vec3 densityRange; // shadow span, highlight span, layer interaction
uniform bool silverImage, clearBacking;
uniform int filmProcess;
const int NEG_TO_POS=1, POS_TO_NEG=2;
uniform float reciprocity;
vec2 filmMask=vec2(0.); // vegetation weight, subject coverage
uniform bool plantClasses;
float plantResponse(int id){
    if(id==253)return 1.;
    if(!plantClasses || !aerochrome)return 0.;
    if(id==245)return .62; // grass tint only
    if(id==246)return .42; // moss
    if(id==247)return .68; // grasses, crops, saplings
    if(id==248)return .8;  // leafy plants and vines
    if(id==249)return .32; // flowers, succulents and aquatic plants
    return 0.;
}
vec2 materialCoverage(vec2 p) {
    if(foliageMaterialAvailable) {
        ivec2 size=textureSize(foliageMaterial,0);
        if(size.x>0 && size.y>0) {
            ivec2 coord=clamp(ivec2(p*vec2(size)),ivec2(0),size-1);
            // 253 is Complementary's leaves marker. 252 is selection outline and
            // must never be promoted to a foliage/NIR response.
            ivec2 material=ivec2(texelFetch(foliageMaterial,coord,0).rg*255.1);
            bool subject=plantClasses && aerochrome && material.y==254 && material.x==1;
            return vec2(plantResponse(material.y),subject?1.:0.);
        }
    }
    return vec2(nirMaskAvailable?step(.5,textureLod(nirScene,p,0.).a):0.,0.);
}

// Approximate light returning through the base. Red penetrates furthest.
// Source texture precedes lens processing, so this is a spatial proxy.
vec3 backingReturn(vec2 p,vec2 size) {
    float scale=max(1.,size.y/tile.y/140.);
    vec3 sum=vec3(0.);
    for(int i=0;i<24;i++){
        float t=(float(i)+.5)/24.;
        float angle=float(i)*2.39996323;
        float r=scale*(.25+3.8*t*t);
        vec2 q=clamp(p+vec2(cos(angle),sin(angle))*r/size,0.,1.);
        vec3 incident=decode(textureLod(scene,q,max(0.,log2(r*.64))).rgb)*exp2(ev);
        sum+=max(incident,vec3(0.))*(1.-t*t);
    }
    return sum/16.005208; // sum of the 24 radial weights
}

vec3 filmScatter(vec3 light,vec2 p,vec2 size) {
    if(clearBacking) {
        if(emulsion.w<=0.)return light;
        // Subtract uniform-field return already accounted for in sensitivity.
        vec3 excess=max(backingReturn(p,size)-light,vec3(0.));
        // Broad red sensitivity, with much weaker penetration at short wavelengths.
        excess=vec3(dot(excess,vec3(.82,.16,.02)),.032*excess.g,.008*excess.b);
        return light+emulsion.w*excess;
    }
    vec3 field=decode(textureLod(scene,p,max(1.,log2(size.y/140.))).rgb)*exp2(ev);
    if(stock==PAPER)light=mix(light,field,.13);
    float energy=dot(max(field-.65,vec3(0.)),vec3(.5,.4,.1));
    return light+vec3(.95,.21,.07)*emulsion.w*energy;
}

vec3 instantPrint(vec3 response,bool mono){
    float grey=dot(response,vec3(.25,.65,.10));
    response=mix(response,vec3(grey),.042);
    vec3 logH=log2(max(response,vec3(.000001))/.18);
    vec3 slope=emulsion.x*(mono?vec3(1.):vec3(1.015,1.,.975));
    vec3 c=1./(1.+4.55556*exp2(-logH*slope));
    c=mix(vec3(dot(c,vec3(.25,.65,.10))),c,emulsion.y);
    c=.036+c*.83;
    uvec3 h=scramble(uvec3(uint(gl_FragCoord.x)+65536u*uint(gl_FragCoord.y)+uint(frameNo)*19417u)^uvec3(57u,1441u,7919u));
    vec3 noise=vec3(h)*2.32830644e-10-.5;
    vec3 grain=mix(vec3(noise.g),noise,mono?0.:.36);
    c+=emulsion.z*grain*sqrt(max(vec3(0),c*(1.-c)));
    return mono?vec3(c.g):c;
}

vec3 layerExposure(vec3 light){
    if(aerochrome){
        // Yellow-filter approximation: NIR, red and green expose the
        // red-, green- and blue-output records. Material weights approximate relative NIR reflectance.
        float y=dot(light,vec3(.2126,.7152,.0722));
        float background=.32*light.r+.12*y;
        float nir=mix(background,5.5*y,clamp(filmMask.x,0.,1.));
        vec3 records=vec3(nir,light.r,light.g)*sensitivityRGB;
        // Creative pale subject rendering. Lift midtones without lifting absolute black.
        float pale=y*(1.+2.8/(1.+6.*y));
        return mix(records,pale*vec3(1.04,1.,.98),.91*filmMask.y);
    }
    if(infraredProxy){
        float y=dot(light,vec3(.2126,.7152,.0722));
        float green=max(0.,light.g-max(light.r,light.b));
        bool marked=nirMaskAvailable || foliageMaterialAvailable;
        float prior=marked?filmMask.x:.72*smoothstep(.018,.18,green)*smoothstep(.01,1.5,y);
        float ir=y*mix(.06,marked?2.8:2.,prior);
        return vec3(.72*ir+.18*light.r+.10*light.g);
    }
    if(silverImage)return vec3(dot(light,sensitivityRGB));
    // Reverse loading: base first, then red, green and blue layers.
    if(redscale){
        vec3 base=light*vec3(.92,.84,.62);
        vec3 behindRed=base*vec3(.12,.48,.58);
        vec3 behindGreen=behindRed*vec3(.34,.16,.22);
        return vec3(dot(base,vec3(.92,.08,0.)),behindRed.g,behindGreen.b);
    }
    // Overlapping sensitivity bands keep narrow-band lamps from clipping
    // one layer while adjacent layers receive no exposure.
    vec3 overlap=vec3(light.g,.5*(light.r+light.b),light.g);
    return mix(light,overlap,.065)*sensitivityRGB;
}

uniform float grainPitchMm;

vec3 grainCell(ivec2 cell,uint seed){
    uint h=uint(cell.x)*0x9e3779b9u ^ uint(cell.y)*0x85ebca6bu ^ seed;
    return vec3(scramble(uvec3(h)^uvec3(57u,1441u,7919u)))*2.32830644e-10-.5;
}

// Smooth interpolation with variance compensation to avoid a visible grid.
vec3 grainField(vec2 p,uint seed){
    ivec2 cell=ivec2(floor(p));
    vec2 t=smoothstep(vec2(0.),vec2(1.),fract(p));
    vec3 a=mix(grainCell(cell,seed),grainCell(cell+ivec2(1,0),seed),t.x);
    vec3 b=mix(grainCell(cell+ivec2(0,1),seed),grainCell(cell+ivec2(1,1),seed),t.x);
    vec2 variance=1.-2.*t*(1.-t);
    return mix(a,b,t.y)*inversesqrt(variance.x*variance.y);
}

vec3 densityGrain(){
    if(emulsion.z<=0.)return vec3(0.);
    vec2 size=vec2(textureSize(scene,0))/tile.xy;
    vec2 pixel=fullUV(uv)*size;
    float pitch=grainPitchMm*size.x/max(sensorWidth,1.);
    uint seed=uint(frameNo)*0x27d4eb2du;
    // Rotate the coarse field to break up axis-aligned clusters. Attenuate
    // unresolved scales as a scan pixel averages more of the emulsion.
    vec2 rotated=mat2(.8,.6,-.6,.8)*pixel;
    vec3 fine=grainField(pixel/max(1.,pitch),seed);
    vec3 coarse=grainField(rotated/max(1.,pitch*2.1),seed^0x165667b1u);
    vec3 noise=.88*min(1.,pitch)*fine+.48*min(1.,pitch*2.1)*coarse;
    return emulsion.z*mix(vec3(noise.g),noise,silverImage?0.:.36);
}

// Relative log10 density. The two halves have equal slope at middle grey.
vec3 develop(vec3 exposure){
    vec3 logH=log2(max(exposure,vec3(1e-8))/.18)*.30103;
    float gamma=emulsion.x*(stock==REVERSAL?1.:.65);
    vec3 span=mix(vec3(densityRange.x),vec3(densityRange.y),step(vec3(0.),logH));
    // Empirical cross-development curves. Model unequal layer speeds and
    // slopes in log exposure, before grain, interlayer effects and scanning.
    vec3 slope=vec3(gamma);
    if(filmProcess==NEG_TO_POS){
        logH+=vec3(.07,-.035,-.16);
        slope=emulsion.x*vec3(.88,.96,1.03);
        span=mix(vec3(1.55*densityRange.x),vec3(.72),step(vec3(0.),logH));
    }else if(filmProcess==POS_TO_NEG){
        logH+=vec3(.035,.095,-.07);
        slope=emulsion.x*vec3(.84,.73,.93);
        span=mix(vec3(.52*densityRange.x),vec3(1.45*densityRange.y),step(vec3(0.),logH));
    }
    // Empirical push/pull: development builds less density in the toe.
    // Do not recreate shadow information by applying a uniform exposure gain.
    float stops=filmProcess==3?1.:(filmProcess==4?2.:(filmProcess==5?-1.:0.));
    if(stops!=0.){
        vec3 available=smoothstep(vec3(-2.1),vec3(-.25),logH);
        logH+=available*(.225*stops);
        slope*=1.+.105*stops;
    }
    vec3 d=span*tanh(slope*logH/span);
    vec3 adjacent=vec3(d.g,.5*(d.r+d.b),d.g);
    d=clamp(d+densityRange.z*(d-adjacent),-densityRange.x,densityRange.y);
    vec3 fraction=(d+densityRange.x)/(densityRange.x+densityRange.y);
    return d+densityGrain()*(1.+.21*stops)*sqrt(max(vec3(0.),fraction*(1.-fraction)));
}

vec3 scanLayers(vec3 exposure){
    vec3 density=develop(exposure);
    // Base and fog cancel against the scanner reference. Reversal density
    // falls with exposure. Negative transmission is inverted before printing.
    bool positive=filmProcess==NEG_TO_POS || (stock==REVERSAL && filmProcess!=POS_TO_NEG);
    if(positive)return .18*exp2(3.321928*density);
    vec3 transmission=exp2(-3.321928*density);
    vec3 printExposure=(.18/.82)*pow(transmission,vec3(-1.65));
    return printExposure/(1.+printExposure);
}

vec3 exposeFilm(vec3 light){
    vec3 exposure=layerExposure(max(light,vec3(0.))*reciprocity);
    if(stock==PAPER)return instantPrint(exposure,silverImage);
    return scanLayers(exposure);
}

// Game-relative incident power, not a calibrated radiometric threshold.
uniform bool latentInput,latentOutput;
uniform float beamPower,filmSeconds;
uniform vec4 beamPath;
float filmIrradiance(){
    if(beamPower<=0.)return 0.;
    vec2 size=vec2(textureSize(scene,0))/tile.xy;
    vec2 scale=sensorWidth*size/size.x;
    vec2 a=(fullUV(uv)-beamPath.xy)*scale;
    vec2 segment=(beamPath.zw-beamPath.xy)*scale;
    float len=length(segment);
    float t=clamp(dot(a,segment)/max(1e-10,len*len),0.,1.);
    vec2 delta=a-segment*t;
    float r2=dot(delta,delta);
    // A moving spot spends only a fraction of each sample interval at one site.
    float spot=exp(-r2/.0064)*min(1.,.142/max(len,.0001));
    float spread=exp(-r2/.064)*min(1.,.448/max(len,.0001));
    return beamPower*(.78*spot+.22*spread);
}
vec4 latentLayers(vec3 light,float dose){
    vec3 exposed=layerExposure(max(light,vec3(0.))*reciprocity);
    // LC's quartz beam is white. Photographic exposure and physical damage
    // respond separately; the thermal mask does not scale with film ISO.
    exposed+=layerExposure(vec3(180.*dose));
    return vec4(min(exposed,vec3(65000.)),min(dose,65000.));
}
// The alpha channel is remaining film coverage, independent of the scan's polarity.
float doseAt(ivec2 p){
    return texelFetch(scene,clamp(p,ivec2(0),textureSize(scene,0)-1),0).a;
}
vec4 scanLatent(vec4 layers){
    if(layers.a<.003)return vec4(scanLayers(layers.rgb),1.);
    ivec2 p=ivec2(gl_FragCoord.xy);
    float pxPerMm=float(textureSize(scene,0).x)/max(sensorWidth,1.);
    vec3 rough=grainField(gl_FragCoord.xy/max(1.,.068*pxPerMm),uint(frameNo)+471u);
    float heat=layers.a*clamp(1.+.67*rough.r+.26*rough.g,.43,1.66);
    float curl=smoothstep(.004,.022,heat)*(1.-smoothstep(.045,.14,heat));
    vec2 gradient=vec2(doseAt(p+ivec2(1,0))-doseAt(p-ivec2(1,0)),
                       doseAt(p+ivec2(0,1))-doseAt(p-ivec2(0,1)));
    vec2 offset=gradient/max(length(gradient),.00001)*(.085+.055*rough.b)*pxPerMm*curl;
    ivec2 q=clamp(p-ivec2(round(offset)),ivec2(0),textureSize(scene,0)-1);
    vec3 c=scanLayers(texelFetch(scene,q,0).rgb);
    bool positive=filmProcess==NEG_TO_POS || (stock==REVERSAL && filmProcess!=POS_TO_NEG);
    vec3 clearBase=positive?vec3(.985):vec3(.001);
    float blister=smoothstep(.012,.04,heat);
    float charred=smoothstep(.033,.085,heat);
    float hole=smoothstep(.092,.135,heat);
    vec3 rim=silverImage?vec3(.31):vec3(.78,.24,.048);
    c=mix(c,rim*(1.+rough.b*.52),blister);
    // Opaque scorched material blocks transmitted light, the open centre passes it.
    c=mix(c,positive?vec3(.009):vec3(.9),charred);
    return vec4(mix(c,clearBase,hole),1.-hole);
}
