package dev.mcoo.time;

/** World-space star layers in the deferred sky passes. Operate on Iris's
 * preprocessed strings only. Never edit pack files or a reflection pass. */
final class DirectionalStars {
    private DirectionalStars(){}

    private static int unique(String source,String token){
        int at=source.indexOf(token);
        return at==source.lastIndexOf(token)?at:-1;
    }

    private static int statement(String source,String statement){
        // Keep original offsets. Iris preserves spaces left by removed macros.
        String regex="\\Q"+statement.replace(" ","\\E\\s+\\Q")+"\\E";
        var match=java.util.regex.Pattern.compile(regex).matcher(source);
        if(!match.find())return -1;
        int start=match.start();
        return match.find()?-1:start;
    }

    // An included star routine is not proof that the pack draws it. Only
    // adapt a single live sky call after the world direction has been built.
    // Leave the screen's original atmosphere, moon, clouds and weather in place.
    private static String chart(String source,String function,String view,String call,
                                String point,String ray,String grid,String transform,boolean scalar){
        int fn=unique(source,function), main=unique(source,"void main()"), anchor=unique(source,call);
        if(fn<0 || main<=fn || anchor<=main || !source.substring(main,anchor).contains(view))return source;
        String field=source.substring(fn,main);
        if(transform!=null){
            if(unique(field,transform)<0)return source;
            field=field.replace(transform,"if (!omtExposing()) { "+transform+" }");
        }
        String trail="omtDisk("+ray+","+grid+",0.0,0.0)"+(scalar?".r":"");
        return source.substring(0,fn)+UNIFORMS+field+StarTrailShader.disk(point)
                +source.substring(main,anchor)+"(omtExposing() ? "+trail+" : "+call+")"
                +source.substring(anchor+call.length());
    }

    static String shrimple(String source){
        if(!source.contains("vec3 id = floor(D1 * Sky_StarRes);")
                || !source.contains("vec2 rn = hash33_stars(id).xy;")
                || !source.contains("vec3 starViewDir = getStarViewDir(localViewDir);")
                || !source.contains("final.rgb += starLight * (moonUpF * Sky_BrightnessF);")
                || !source.contains("const float Sky_StarRes = 512.0;"))return source;
        return chart(source,"vec3 GetStarLight(const in vec3 viewDir)",
                "vec3 localViewDir = mat3(gbufferModelViewInverse) * normalize(viewPos);",
                // Never sample the z=0 slice of a 3D star lattice. In that
                // slice the native hash degenerates on the coordinate axes.
                // A cell-centre hit contains the full HDR core of all layers.
                // Account for the average footprint before the pack adds bloom.
                "GetStarLight(starViewDir)","0.073*GetStarLight(vec3(cell+offset+vec2(113,53),79.5)/Sky_StarRes)",
                "localViewDir","209.0",null,false);
    }

    static String helian(String source){
        if(!source.contains("float sampleSize = floor(1300.0 * 0.5);")
                || !source.contains("vec2 noise = hash2(sampleTexel / sampleSize).xy;")
                || !source.contains("solidColor.rgb += endStars(worldDir) * starVisibility * starTransmittance;")
                || !source.contains("vec3 decodeNormal(vec2 data)"))return source;
        // The pack encodes normal.xy to [0,1] and then remaps that to
        // [0.5,1]. Decode only texel centres in the occupied quadrant.
        String oct="(mod(floor(cell+offset)*mat2(2,1,1,1),325.0)+0.5)/325.0";
        return chart(source,"float endStars(vec3 direction)","vec3 worldDir = worldPos * worldDepth;",
                "endStars(worldDir)","vec3(.091*endStars(decodeNormal("+oct+")))",
                "worldDir","102.0","direction = tiltX * (spinZ * (tiltXInv * direction));",true);
    }

    static String continuum(String source){
        if(!source.contains("vec3 rp = p * (0.15 * res);") || !source.contains("const float res = 2048.0;")
                || !source.contains("sky += calculateStars(backWorldVector, SceneData.wLightVector);")
                || !source.contains("vec3 atmosphericScattering = SampleSky(sky, coord, viewAbsorb);"))return source;
        return chart(source,"float calculateStars(vec3 p, vec3 wSunVector)",
                "vec3 backWorldVector = mat3(CameraTransforms.viewMatrixInverse) * -viewVector;",
                "calculateStars(backWorldVector, SceneData.wLightVector)",
                "vec3(calculateStars(vec3(cell+offset,0.5)/307.2,vec3(0,1,0)))",
                "normalize(backWorldVector)","196.0","p = p * getRotMat(vec3(0.0, 1.0, 0.0), wSunVector);",true);
    }

    static String mellow(String source){
        if(!source.contains("Color.rgb += get_stars(PlayerPos);")
                || !source.contains("const float ACTUAL_STAR_SIZE = 1.0 * 512;")
                || !source.contains("random(StarCoord.xz) - 0.996")
                || !source.contains("vec3 StarCoord = PlayerPos / (PlayerPos.y + length(PlayerPos.xz));"))return source;
        // The input is a direction. Invert the pack's planar mapping at
        // the centre of a lattice cell so the native star hash stays intact.
        String uv="(mod(cell+offset+256.0,512.0)-256.0)";
        return chart(source,"float get_stars(vec3 PlayerPos)","vec3 PlayerPosN = normalize(PlayerPos);",
                "get_stars(PlayerPos)","vec3(get_stars(vec3("+uv+".x,512.0-length("+uv+"),"+uv+".y)))",
                "PlayerPosN","194.0","StarCoord.x += frameTimeCounter * 0.001;",true);
    }

    static String iteration(String source,String name){
        boolean rp=name.equals("HashStars"), derivative=name.equals("RenderStars");
        String add=derivative?"sunmoon += ":"celestial += ";
        String call=add+name+"(worldDir);";
        int fn=unique(source,"vec3 "+name+(derivative?"(in vec3 worldDir)":"(vec3 worldDir)"));
        int main=unique(source,"void main()");
        int anchor=unique(source,call);
        if(fn<0 || main<=fn || anchor<=main || !source.substring(main,anchor).contains("normalize(worldPos)"))return source;
        String stars=source.substring(fn,main);
        // These three point lattices rotate with the sun. Keep their cell
        // colours but remove that second rotation while exposing the sphere.
        int transform=statement(stars,rp ? "worldDir = mat3(shadowModelView0, shadowModelView1, shadowModelView2) * worldDir;"
                : derivative ? "float cosine = worldSunVector.z;" : "float cosine = dot(worldSunVector, vec3(0, 0, 1));");
        int grid=statement(stars,"vec3 p = worldDir * scale;");
        String scale=derivative?"256.0":"384.0";
        if(transform<0 || grid<=transform || !stars.contains("const float scale = "+scale+";")
                || !stars.contains(derivative?"remap(0.25, 0.0, r)":"remapSaturate(r, 0.25, 0.0)")
                || !stars.contains("ivec3(floor(p))") || !rp && !stars.contains("cross(axis, worldDir)"))return source;
        return source.substring(0,fn)+UNIFORMS+stars.substring(0,transform)
                +"if (!omtExposing()) {\n"+stars.substring(transform,grid)+"}\n"+stars.substring(grid)
                +StarTrailShader.disk(name+"(vec3(cell+offset,0.5)/"+scale+")")+source.substring(main,anchor)
                +add+"(omtExposing() ? omtDisk(worldDir,"+(derivative?"182.0":"240.0")+",0.0,0.0) : "+name+"(worldDir));"
                +source.substring(anchor+call.length());
    }

    static String hyperreal(String source){
        String call="getStarField(p, pixelAngle)";
        int star=unique(source,"vec3 getStarField(vec3 p, float pixelAngle)");
        int fn=unique(source,"vec3 getNightSky(vec3 dir, vec3 sunDir)");
        int anchor=unique(source,call),main=unique(source,"void main()");
        if(star<0 || fn<=star || anchor<=fn || main<=anchor || unique(source,"col += getNightSky(dirW, sunDirW);")<=main
                || !source.substring(fn,anchor).contains("transpose(celestialFrame(sunDir)) * dir;"))return source;
        String body=source.substring(star,fn);
        if(!body.contains("vec3 q = p * 260.0;") || !body.contains("float h = hash13(cell);")
                || !body.contains("float mag = pow(") || !body.contains("vec3 off = vec3(hash13(")
                || !body.contains("float d = length(fract(q) - 0.5 - off * 0.5);")
                || !body.contains("float twinkle = 0.75 + 0.25 * sin("))return source;
        // Give the sky call a fixed point kernel. Other callers, including
        // the End and reflections, keep the original jitter and time input.
        String point=body.substring(0,body.indexOf("\n}")+2);
        if(!point.endsWith("\n}"))return source;
        point=point.replace("vec3 getStarField(","vec3 omtHyperPoint(")
                .replace("float d = length(fract(q) - 0.5 - off * 0.5);","float d = 0.0;")
                .replace("float twinkle = 0.75 + 0.25 * sin(","float twinkle = 0.75 + 0.0 * sin(");
        return source.substring(0,fn)+UNIFORMS+point+"\n"
                +StarTrailShader.disk("omtHyperPoint(vec3(cell+offset,0.5)/260.0,0.0011)")
                +source.substring(fn,anchor)+"(omtExposing() ? omtDisk(dir,142.0,0.0,0.0) : "
                +call+")"+source.substring(anchor+call.length());
    }

    static String photon(String source){
        String call="draw_stars(celestial_dir, galaxy_luminance)";
        int anchor=unique(source,call);
        int fn=unique(source,"vec3 unstable_star_field(");
        int draw=unique(source,"vec3 draw_stars(vec3 ray_dir, float galaxy_luminance)");
        int sky=unique(source,"vec3 draw_sky(");
        if(fn<0 || draw<=fn || sky<=draw || anchor<=sky
                || !source.substring(draw,sky).contains("coord *= 600.0;")
                || !source.substring(sky,anchor).contains("vec3 celestial_dir = ray_dir * rot;"))return source;
        String field=source.substring(fn,draw);
        // Freeze only procedural twinkling. Clouds, lunar phases, daylight,
        // galaxy and rain are evaluated normally by the surrounding draw_sky.
        if(field.contains("frameTimeCounter")){
            if(unique(field,"frameTimeCounter * twinkle_speed")<0)return source;
            field=field.replace("frameTimeCounter * twinkle_speed",
                    "(omtExposing() ? 0.0 : frameTimeCounter) * twinkle_speed");
        }
        String sweep=sampled(", float galaxy","600.0","draw_stars(sampleRay,galaxy)");
        return source.substring(0,fn)+UNIFORMS+field+source.substring(draw,sky)+sweep
                +source.substring(sky,anchor)+"(omtExposing() ? omtSweepRay(ray_dir,galaxy_luminance) : "
                +call+")"+source.substring(anchor+call.length());
    }

    static String bliss(String source){
        String turn="orbitstar.xy *= rotationMatrix;";
        String call="Background += stars(orbitstar)";
        int main=unique(source,"void main()");
        int rotation=unique(source,turn);
        int anchor=unique(source,call);
        if(main<0 || rotation<=main || anchor<=rotation || !source.contains("float stars(vec3 viewPos)")
                || !source.contains("StableStarField(viewPos*300.0")
                || !source.substring(main,rotation).contains("vec3 orbitstar = normalize(mat3(gbufferModelViewInverse)"))return source;
        // Bliss raises a bilinearly filtered point to a steep exponential.
        // Its bright core is far smaller than a cell. Evaluate it once at the
        // native lattice point and measure distance to the full arc instead.
        String sweep=StarTrailShader.disk("vec3(0.125*stars(vec3(floor(cell+offset),0.0)/300.0))");
        return source.substring(0,main)+UNIFORMS+sweep+source.substring(main,rotation)
                +"if (!omtExposing()) "+source.substring(rotation,anchor)
                +"Background += (omtExposing() ? omtDisk(orbitstar,200.0,0.0,0.0).x : stars(orbitstar))"
                +source.substring(anchor+call.length());
    }

    static String solas(String source){
        String call="drawStars(skyColor, worldPos, sunVec, stars, VoU, VoS, caveFactor, nebulaFactor, cloudBlockFactor, 0.5);";
        int fn=unique(source,"void drawStars(inout vec3 color, in vec3 worldPos,");
        int end=unique(source,"color += stars * visibility;");
        int main=unique(source,"void main()");
        int anchor=unique(source,call);
        if(fn<0 || end<=fn || main<=end || anchor<=main)return source;
        String stars=source.substring(fn,end);
        // The pack translates the texture with the viewer and animation clock.
        // Keep all visibility and colour terms, but pin the two grids in space.
        for(String plane:new String[]{"planeCoord0","planeCoord1"}){
            for(String offset:new String[]{"cameraPosition.xz * 0.00001;","frameTimeCounter * 0.0001;"}){
                String line=plane+" += "+offset;
                if(unique(stars,line)<0)return source;
                stars=stars.replace(line,"if (!omtExposing()) "+line);
            }
        }
        if(!stars.contains("planeCoord0 * 600.0") || !stars.contains("planeCoord1 * 1000.0"))return source;
        String sweep=sampled(", vec3 s, float u, float v, float cave, float nebula, float clouds","600.0",
                "omtSolasPoint(sampleRay,s,u,v,cave,nebula,clouds)");
        return source.substring(0,fn)+UNIFORMS+stars+source.substring(end,main)+"""

                vec3 omtSolasPoint(vec3 p, vec3 s, float u, float v, float cave, float nebula, float clouds) {
                    vec3 color = vec3(0.0), points = vec3(0.0);
                    drawStars(color,p,s,points,u,v,cave,nebula,clouds,0.5);
                    return color;
                }
                """+sweep+source.substring(main,anchor)+"""
                if (omtExposing()) {
                    skyColor += omtSweepRay(normalize(worldPos),sunVec,VoU,VoS,caveFactor,nebulaFactor,cloudBlockFactor);
                } else """+" "+source.substring(anchor);
    }

    static String bsl(String source){
        String signature="void DrawStars(inout vec3 color, vec3 viewPos)";
        boolean dual=source.contains("DrawStars(starsAlbedo.rgb, viewPos.xyz);");
        String param=dual?"starsAlbedo.rgb":"albedo.rgb";
        String call="DrawStars("+param+", viewPos.xyz);";
        int fn=unique(source,signature),main=unique(source,"void main()");
        int anchor=unique(source,call);
        if(fn<0 || main<=fn || anchor<=main || source.indexOf("DrawStars(",fn+signature.length())!=anchor
                || source.lastIndexOf("DrawStars(")!=anchor || !source.contains("gbufferModelViewInverse"))return source;
        String body=source.substring(fn+signature.length(),main);
        if(dual){
            // Retain the moon mask in the original view. Only move the two
            // noise grids, leaving constellation lines and planets intact.
            String align="vec3 planeCoord = moonCoord / (moonCoord.y + length(moonCoord.xz));";
            int coord=unique(body,align);
            if(coord<0 || !body.contains("float floorStar = 1024.0;") || !body.contains("float floorStar2 = 484.0;")
                    || !body.contains("vec2 starCoord2 = planeCoord.xz * 0.6;")
                    || !body.contains("float sinmoonangle = length(moonCoord.xz)"))return source;
            body=body.replace(align,align+"""
                    if (omtExposing()) {
                        planeCoord = omtWorldRay / (abs(omtWorldRay.y) + length(omtWorldRay.xz));
                        if (omtWorldRay.y < 0.0) planeCoord.xz += vec2(1.0,2.0);
                    }
                    """).replace("sin(frameTimeCounter * 3.0 * 0.5 + jitterBias",
                    "sin((omtExposing() ? 0.0 : frameTimeCounter) * 3.0 * 0.5 + jitterBias");
        }else{
            String lookup="coord = floor(coord * 1024.0) / 1024.0;";
            int grid=unique(body,lookup);
            if(grid<0 || !body.contains("coord = planeCoord.xz * 0.4 + cameraPosition.xz")
                    || !body.contains("color += star * pow(lightNight"))return source;
            body=body.substring(0,grid)+"""
                    if (omtExposing()) {
                        coord = omtWorldRay.xz * (0.4 / (abs(omtWorldRay.y) + length(omtWorldRay.xz)));
                        if (omtWorldRay.y < 0.0) coord += vec2(1.0,2.0);
                    }
                    """+body.substring(grid);
        }
        String sweep=sampled(", vec3 viewRay",dual?"614.4":"409.6","omtBslPoint(sampleRay,viewRay)");
        return source.substring(0,fn)+UNIFORMS
                +"void DrawStars(inout vec3 color, vec3 viewPos, vec3 omtWorldRay)"+body+"""

                vec3 omtBslPoint(vec3 p, vec3 viewRay) {
                    vec3 color = vec3(0.0);
                    DrawStars(color,viewRay,p);
                    return color;
                }
                """+sweep+source.substring(main,anchor)+"""
                {
                    if (omtExposing())
                        TARGET += omtSweepRay(normalize(mat3(gbufferModelViewInverse)*viewPos.xyz),viewPos.xyz);
                    else
                        DrawStars(TARGET,viewPos.xyz,vec3(0.0));
                }
                """.replace("TARGET",param)+source.substring(anchor+call.length());
    }

    private static final String UNIFORMS="""

            uniform vec4 omtStarOrbit;
            uniform float omtStarSoftness;
            bool omtExposing() { return dot(omtStarOrbit.xyz,omtStarOrbit.xyz)>0.5; }
            float omtTaper(float fromStart, float arc) {
                float fade = smoothstep(0.0, max(1.0,arc*0.18), fromStart);
                return mix(1.0,fade,omtStarSoftness*0.95*smoothstep(0.0,5.0,arc));
            }
            """;

    // Trace a fixed angular lattice before the pack's sky and cloud masks.
    // Include the exact tip even when the sweep is shorter than one sample.
    private static String sampled(String parameters,String grid,String eval){
        return SAMPLED.replace("PARAMETERS",parameters).replace("DENSITY",grid).replace("SAMPLE_STAR",eval);
    }
    private static final String SAMPLED="""

            vec3 omtSweepRay(vec3 ray PARAMETERS) {
                vec3 axis = omtStarOrbit.xyz;
                float sweep = omtStarOrbit.w;
                vec3 center = axis * dot(ray,axis);
                vec3 radial = ray-center;
                vec3 tangent = cross(axis,radial)*sign(sweep);
                float radius = DENSITY*length(radial);
                float arc = radius*abs(sweep);
                float stride = 0.25/max(radius,0.0001);
                int steps = int(ceil(arc/0.25));
                vec3 peak = vec3(0.0);
                for (int i=0; i<=steps; ++i) {
                    float a = min(float(i)*stride,abs(sweep));
                    vec3 sampleRay = center + radial*cos(a) + tangent*sin(a);
                    peak = max(peak,SAMPLE_STAR*omtTaper(a*radius,arc));
                }
                return peak;
            }

            """;
}
