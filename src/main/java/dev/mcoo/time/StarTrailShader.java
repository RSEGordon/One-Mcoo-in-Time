package dev.mcoo.time;

import java.util.regex.Pattern;

/** Modify only the sky's point-star calls in Iris's preprocessed sources.
 * Clouds, the moon, terrain, water and the pack's normal post-processing stay live. */
public final class StarTrailShader {
    private StarTrailShader(){}
    private static final Pattern COMMENTS=Pattern.compile("//[^\\r\\n]*|/\\*.*?\\*/",Pattern.DOTALL);
    private static final Pattern MAIN=Pattern.compile("void\\s+main\\s*\\(\\s*\\)\\s*\\{");
    private static final Pattern STARS=Pattern.compile(
            "\\bGetStars\\s*\\(\\s*starCoord\\s*,\\s*VdotU\\s*,\\s*VdotS\\s*(,\\s*[\\d.]+\\s*,\\s*[\\d.]+\\s*)?\\)");
    private static final Pattern SIZE=Pattern.compile(
            "starCoord\\s*\\*=\\s*0\\.2\\s*/\\s*\\(\\s*([0-9]+\\.[0-9]+)\\s*\\*\\s*sizeMult\\s*\\)");
    private static final Pattern GRID=Pattern.compile("float\\s+starFactor\\s*=\\s*1024(?:\\.0)?\\s*;");
    private static final Pattern POSITION=Pattern.compile("GetStarCoord\\s*\\(\\s*viewPos\\.xyz\\s*,\\s*0\\.5\\s*\\)");
    private static final Pattern PLAIN=Pattern.compile("starCoord\\s*\\*=\\s*0\\.2\\s*;");

    public static boolean skyProgram(String name){
        return switch(name){
            case "gbuffers_skybasic","deferred","deferred1","deferred2","deferred3","deferred4",
                    "deferred5","deferred14","composite","composite2","composite5" -> true;
            default -> false;
        };
    }
    public enum Mode { NONE, SHADER, MESH }
    public interface SkyPipeline { Mode omt$starMode(); }
    private static final java.util.Set<Object> patched=java.util.Collections.synchronizedSet(
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));

    public static String prepare(String source){return adapt("gbuffers_skybasic",source);}
    public static String prepare(Object programs,String name,String source){
        String result=adapt(name,source);
        if(result!=source && programs!=null)patched.add(programs);
        if(result==source && name.equals("gbuffers_skybasic"))return meshColour(source);
        return result;
    }

    public static Mode mode(Object programs,boolean drawStars,String sky){
        if(programs!=null && patched.contains(programs))return Mode.SHADER;
        return drawStars && usesStarMesh(sky) ? Mode.MESH : Mode.NONE;
    }

    private static final String MESH_COLOUR="""
            if (omtStarMesh > 0.5 && renderStage == 6) {
                outcolor = vec4(vec3(0.12 * nightblend5Inv * rainStrengthInv),1.0);
            }
            """;

    // POSITION-only meshes have no vaColor. A pack that consumes this
    // missing vertex attribute instead of a star colour gets black quads.
    // Supply emission only during the actual star draw of an armed export.
    private static String meshColour(String source){
        String light="outcolor.rgb *= 0.1;";
        if(!source.contains(light) || source.indexOf(light)!=source.lastIndexOf(light)
                || source.indexOf("void main()")<0 || source.indexOf("void main()")!=source.lastIndexOf("void main()")
                || !source.contains("uniform int renderStage;") || source.contains("omtStarMesh")
                || !source.contains("uniform float nightblend5Inv;")
                || !source.contains("uniform float rainStrengthInv;") || !source.contains("/* DRAWBUFFERS:8*/")
                || !source.contains("vec4 outcolor = color;") || !usesStarMesh(source))return source;
        return source.replace("void main()","uniform float omtStarMesh;\nvoid main()")
                .replace(light,light+MESH_COLOUR);
    }

    static boolean usesStarMesh(String source){
        // In these passes Iris receives the game's original star quads. Some
        // packs discard them, explicitly zero the stars or generate their own.
        // Pipeline inspection sees the post-injection source. Only remove
        // the precise conditional that this class inserted into the body.
        String executable=COMMENTS.matcher(source.replace(MESH_COLOUR,"")).replaceAll("");
        var main=MAIN.matcher(executable);
        if(!main.find())return false;
        String body=executable.substring(main.start()).replaceAll("\\s+","");
        if(body.contains("if(starData.a>0.5){color=starData.rgb")
                && body.contains("gl_FragData[0]=vec4(color,"))return true;
        if(body.contains("boolisStars=renderStage==6;")
                && body.contains("if(isStars){skyColor.rgb=vec3(0.4);}")
                && body.contains("gl_FragData[0]=vec4(skyColor.rgb,1.0);"))return true;
        if(body.contains("vec4blockColor=star_data;")
                && body.contains("clamp(star_data.a*2.0,0.0,1.0)"))return true;
        if(body.equals("voidmain(){if(renderStage==1||renderStage==2)discard;"
                +"vec4outcolor=color;outcolor.rgb*=0.1;gl_FragData[0]=vec4(outcolor);}"))
            return executable.contains("uniform int renderStage;") && source.contains("/* DRAWBUFFERS:8*/")
                    && executable.contains("uniform float nightblend5Inv;")
                    && executable.contains("uniform float rainStrengthInv;");
        return body.equals("voidmain(){gbufferData0=vec4(color,1.0);}");
    }

    // Recognize a specific call site in the main sky pass. Pack filenames are
    // irrelevant. Some packs also include unused sky code in reflection passes.
    static String adapt(String name,String source){
        if(source.contains("omtStarOrbit") || source.contains("omtStarSoftness")
                || source.contains("omtExposing") || source.contains("omtStarWorld"))return source;
        String changed=adaptPass(name,source);
        if(changed==source)return source;
        // An example or inactive call in a comment must never enable a pass.
        // Keep the original Iris directives (including DRAWBUFFERS) intact.
        var comments=COMMENTS.matcher(source);
        if(comments.find()){
            String executable=comments.replaceAll("");
            String verified=adaptPass(name,executable);
            if(verified==executable || !COMMENTS.matcher(changed).replaceAll("")
                    .equals(COMMENTS.matcher(verified).replaceAll("")))return source;
        }
        return changed;
    }

    private static String adaptPass(String name,String source){
        return switch(name){
            case "gbuffers_skybasic" -> source.contains("void DrawStars(")
                    ? DirectionalStars.bsl(source) : source.contains("GetStarLight(")
                    ? DirectionalStars.shrimple(source) : adapt(source);
            case "composite" -> DirectionalStars.helian(source);
            case "composite5" -> DirectionalStars.continuum(source);
            case "deferred1" -> DirectionalStars.mellow(source);
            case "composite2" -> DirectionalStars.bliss(source);
            case "deferred" -> DirectionalStars.hyperreal(source);
            case "deferred2" -> DirectionalStars.solas(source);
            case "deferred3" -> DirectionalStars.iteration(source,"CalculateStars");
            case "deferred14" -> DirectionalStars.iteration(source,"HashStars");
            case "deferred5" -> DirectionalStars.iteration(source,"RenderStars");
            case "deferred4" -> DirectionalStars.photon(source);
            default -> source;
        };
    }

    static String adapt(String source){
        if(source.contains("omtStarOrbit") || !source.contains("gbufferModelViewInverse")
                || !source.contains("vec3 GetStars(vec2 starCoord,") || !source.contains("vec2 GetStarCoord(vec3 viewPos,")
                || !(source.contains("starColor") || source.contains("color.rgb += GetStars("))
                || !GRID.matcher(source).find())return source;
        var main=MAIN.matcher(source);
        if(!main.find() || !POSITION.matcher(source).find(main.end()))return source;
        int start=main.start(),end=main.end();
        if(main.find())return source;
        var calls=STARS.matcher(source.substring(end));
        if(!calls.find())return source;
        boolean layers=calls.group(1)!=null;
        var size=SIZE.matcher(source);
        if(layers ? !size.find() || Float.parseFloat(size.group(1))<0.5f : !PLAIN.matcher(source).find())return source;
        do {
            if((calls.group(1)!=null)!=layers)return source;
            if(layers){
                String factor=calls.group(1).split(",")[1].trim();
                if(!factor.matches("[0-9]+(?:[.][0-9]*)?"))return source;
                float scale=Float.parseFloat(factor);
                if(!(scale>=0.25f && scale<=16f))return source;
            }
        } while(calls.find());
        String fn=SWEEP.replace("LAYER_ARGS",layers?", float sizeMult, float amount":"")
                .replace("LAYER_VALUES",layers?", sizeMult, amount":"")
                .replace("CELL_SCALE",layers?"("+size.group(1)+" * sizeMult)":"1.0");
        String body=calls.replaceAll(m->"omtSweep(starCoord, viewPos.xyz, VdotU, VdotS"
                +(m.group(1)==null?"":m.group(1))+")");
        return source.substring(0,start)+fn+source.substring(start,end)+body;
    }

    // Project the celestial sphere about the fixed pole. Each star centre follows
    // a circular arc in this chart. Evaluate distance to the entire arc, not to
    // a sequence of screen pixels: sparse output frames cannot leave dotted gaps.
    private static final String DISK="""

            uniform float omtStarWorld;
            // Use one disk per hemisphere. A single chart with a clamped denominator
            // folded the sky back onto itself near the opposite pole.
            vec3 omtCap(vec2 plane, float axial, bool opposite, float pixel, float grid, float up, float sun LAYER_ARGS) {
                // Rotate, never mirror, the far grid. Both charts keep the handedness of
                // the same world axis, so viewing it from the other side reverses the arc.
                if (opposite) plane = mat2(0.8,0.6,-0.6,0.8) * plane;
                vec2 offset = opposite ? vec2(307.0,761.0) : vec2(0.0);
                // Lambert azimuthal equal-area projection: constant star density per
                // solid angle, including at the celestial equator. Keep the original
                // stereographic scale for shots composed with first-frame controls.
                bool world = omtStarWorld > 0.5;
                float cosHalf = world ? sqrt(0.5*(1.0+axial)) : 1.0;
                vec2 start = plane * (world ? grid/cosHalf : 2.0*grid/(1.0+axial));
                float radius = length(start);
                float limit2 = (world ? 2.0 : 4.0)*grid*grid;
                float sweep = omtStarOrbit.w;
                float arc = abs(sweep)*radius*cosHalf;
                vec2 tangent = vec2(-start.y,start.x);
                vec2 tip = start*cos(sweep) + tangent*sin(sweep);
                vec2 forward = tangent * (sweep < 0.0 ? -1.0 : 1.0);
                vec2 last = vec2(-tip.y,tip.x) * (sweep < 0.0 ? -1.0 : 1.0);
                float soft = omtStarSoftness;
                vec3 peak = vec3(0.0);
                // A subpixel trail needs a reconstruction filter even when the
                // star centre falls in the adjacent lattice cell. Conserve the
                // integral across its width as the footprint grows.
                float inner = mix(0.42,0.02,soft);
                float filterSize = min(0.95,pixel*0.65);
                float edge0 = max(0.0,inner-filterSize);
                float edge1 = 0.5+filterSize;
                float gain = (0.5+inner)/(edge0+edge1);
                // The 90 degree sweep crosses at most two 90 degree sectors.
                // In each sector the tangential coordinate is monotone. Visit
                // every cell in the enclosing annulus, then test exact chord
                // distance against the finite arc. No angular marching gaps.
                const float quarter = 1.57079632679;
                float begin = (radius < 0.0001 ? 0.0 : atan(start.y,start.x)) + min(0.0,sweep);
                float endAngle = begin+abs(sweep);
                float sector = floor(begin/quarter+0.5)*quarter;
                float inner2 = max(0.0,radius-edge1);
                inner2 *= inner2;
                float outer2 = (radius+edge1)*(radius+edge1);
                float pad = world ? 1.43*edge1 : edge1;
                for (int part=0; part<2; ++part, sector+=quarter) {
                    if (sector-0.5*quarter > endAngle+0.00001) break;
                    vec2 normal = floor(vec2(cos(sector),sin(sector))+0.5);
                    vec2 along = vec2(-normal.y,normal.x);
                    float x0 = radius*sin(max(-0.5*quarter,begin-sector))-pad;
                    float x1 = radius*sin(min(0.5*quarter,endAngle-sector))+pad;
                    for (float x=floor(x0)+0.5; x<=x1; x+=1.0) {
                        float y1 = sqrt(max(0.0,outer2-x*x));
                        float y0 = radius*0.7071 < pad ? -y1 : sqrt(max(0.0,inner2-x*x));
                        for (float y=floor(y0+0.5)+0.5; y<=y1; y+=1.0) {
                            vec2 cell = x*along + y*normal;
                            float cell2 = dot(cell,cell);
                            if (cell2 > limit2 || cell2 < inner2) continue;
                            // Recover both the radius and height of the latitude circle.
                            float starHalf = world ? sqrt(1.0-0.25*cell2/(grid*grid)) : 1.0;
                            float dz = world ? 0.5*(cell2-radius*radius)/grid : 0.0;
                            float dr = sqrt(cell2)*starHalf-radius*cosHalf;
                            float d = sqrt(dr*dr+dz*dz);
                            if (d >= edge1) continue;
                            vec2 pos = cell*starHalf;
                            float head = length(vec3(pos-start*cosHalf,dz));
                            if (dot(cell,forward)<0.0 || dot(cell,last)>0.0 || arc<0.0001)
                                d = min(head,length(vec3(pos-tip*cosHalf,dz)));
                            if (d >= edge1) continue;
                            vec3 light = OMT_POINT;
                            if (max(light.r,max(light.g,light.b)) <= 0.0) continue;
                            float core = gain*(1.0-smoothstep(edge0,edge1,d));
                            float tail = smoothstep(0.0,max(1.0,arc*0.18),head);
                            float fade = mix(1.0,tail,soft*0.95*smoothstep(0.0,5.0,arc));
                            peak = max(peak,light*(core*fade));
                        }
                    }
                }
                return peak;
            }
            vec3 omtDisk(vec3 ray, float grid, float up, float sun LAYER_ARGS) {
                vec3 pole = omtStarOrbit.xyz;
                vec3 ref = abs(pole.y) < 0.999 ? vec3(0,1,0) : vec3(0,0,1);
                vec3 east = normalize(cross(ref,pole));
                vec3 north = cross(pole,east);
                vec2 plane = vec2(dot(ray,east),dot(ray,north));
                float side = dot(ray,pole);
                float pixel = grid*max(length(dFdx(ray)),length(dFdy(ray)));
                if (omtStarWorld <= 0.5) pixel *= 2.0/(1.0+abs(side));
                vec3 peak = omtCap(plane,abs(side),side<0.0,pixel,grid,up,sun LAYER_VALUES);
                // Each chart owns only centres inside its disk. Evaluate both kernels
                // near the equator to avoid cutting stars at a chart edge.
                if (abs(side)*grid < 1.5)
                    peak = max(peak,omtCap(plane,-abs(side),side>=0.0,pixel,grid,up,sun LAYER_VALUES));
                return peak;
            }

            """;

    static String disk(String point){
        return DISK.replace("OMT_POINT",point).replace("LAYER_ARGS","").replace("LAYER_VALUES","");
    }

    private static final String SWEEP="""

            uniform vec4 omtStarOrbit;
            uniform float omtStarSoftness;
            """+DISK.replace("OMT_POINT","GetStars((cell+offset)/grid,up,sun LAYER_VALUES)")+"""

            vec3 omtSweep(vec2 original, vec3 viewRay, float up, float sun LAYER_ARGS) {
                vec3 pole = omtStarOrbit.xyz;
                if (dot(pole,pole) < 0.5)
                    return GetStars(original, up, sun LAYER_VALUES);
                if (up <= 0.0) return vec3(0.0);
                vec3 ray = normalize(mat3(gbufferModelViewInverse) * viewRay);
                return omtDisk(ray,204.8/CELL_SCALE,up,sun LAYER_VALUES) * smoothstep(0.0,0.115,up);
            }

            """;
}
