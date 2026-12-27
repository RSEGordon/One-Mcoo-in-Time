package dev.mcoo.time;

import java.util.regex.Pattern;

/** Modify only the sky's point-star calls in Iris's preprocessed Complementary source.
 * Clouds, the moon, terrain, water and the pack's normal post-processing stay live. */
public final class StarTrailShader {
    private StarTrailShader(){}
    private static final Pattern MAIN=Pattern.compile("void\\s+main\\s*\\(\\s*\\)\\s*\\{");
    private static final Pattern STARS=Pattern.compile(
            "\\bGetStars\\s*\\(\\s*starCoord\\s*,\\s*VdotU\\s*,\\s*VdotS\\s*(,\\s*[\\d.]+\\s*,\\s*[\\d.]+\\s*)?\\)");
    private static final Pattern SIZE=Pattern.compile(
            "starCoord\\s*\\*=\\s*0\\.2\\s*/\\s*\\(\\s*([0-9]+\\.[0-9]+)\\s*\\*\\s*sizeMult\\s*\\)");
    private static final Pattern GRID=Pattern.compile("float\\s+starFactor\\s*=\\s*1024(?:\\.0)?\\s*;");
    private static final Pattern POSITION=Pattern.compile("GetStarCoord\\s*\\(\\s*viewPos\\.xyz\\s*,\\s*0\\.5\\s*\\)");
    private static final Pattern PLAIN=Pattern.compile("starCoord\\s*\\*=\\s*0\\.2\\s*;");

    public static String prepare(String source){
        return IrisReplay.compatiblePack()?adapt(source):source;
    }
    static String adapt(String source){
        if(source.contains("omtStarOrbit") || !source.contains("gbufferModelViewInverse")
                || !source.contains("starColor") || !GRID.matcher(source).find())return source;
        var main=MAIN.matcher(source);
        if(!main.find() || !POSITION.matcher(source).find(main.end()))return source;
        var calls=STARS.matcher(source.substring(main.end()));
        if(!calls.find())return source;
        boolean layers=calls.group(1)!=null;
        var size=SIZE.matcher(source);
        if(layers ? !size.find() || Float.parseFloat(size.group(1))<0.5f : !PLAIN.matcher(source).find())return source;
        while(calls.find())if((calls.group(1)!=null)!=layers)return source;
        String fn=SWEEP.replace("LAYER_ARGS",layers?", float sizeMult, float amount":"")
                .replace("LAYER_VALUES",layers?", sizeMult, amount":"")
                .replace("CELL_SCALE",layers?"("+size.group(1)+" * sizeMult)":"1.0");
        String body=calls.replaceAll(m->"omtSweep(starCoord, viewPos.xyz, VdotU, VdotS"
                +(m.group(1)==null?"":m.group(1))+")");
        return source.substring(0,main.start())+fn+main.group()+body;
    }

    // Project the celestial sphere about the fixed pole. Each star centre follows
    // a circular arc in this chart. Evaluate distance to the entire arc, not to
    // a sequence of screen pixels: sparse output frames cannot leave dotted gaps.
    private static final String SWEEP="""

            uniform vec4 omtStarOrbit;
            uniform float omtStarSoftness;
            vec3 omtSweep(vec2 original, vec3 viewRay, float up, float sun LAYER_ARGS) {
                vec3 pole = omtStarOrbit.xyz;
                if (dot(pole,pole) < 0.5)
                    return GetStars(original, up, sun LAYER_VALUES);
                if (up <= 0.0) return vec3(0.0);
                vec3 ray = normalize(mat3(gbufferModelViewInverse) * viewRay);
                vec3 ref = abs(pole.y) < 0.999 ? vec3(0,1,0) : vec3(0,0,1);
                vec3 east = normalize(cross(ref,pole));
                vec3 north = cross(pole,east);
                float grid = 204.8 / CELL_SCALE;
                vec2 start = vec2(dot(ray,east),dot(ray,north)) * (2.0*grid/max(0.25,1.0+dot(ray,pole)));
                float radius = length(start);
                float sweep = omtStarOrbit.w;
                float arc = abs(sweep)*radius;
                vec2 tangent = vec2(-start.y,start.x);
                vec2 tip = start*cos(sweep) + tangent*sin(sweep);
                vec2 forward = tangent * (sweep < 0.0 ? -1.0 : 1.0);
                vec2 last = vec2(-tip.y,tip.x) * (sweep < 0.0 ? -1.0 : 1.0);
                float soft = omtStarSoftness;
                vec3 peak = vec3(0.0);
                // Fixed angular stride per ring: growing an exposure never re-phases
                // the old samples. Include the exact endpoint even on short arcs.
                float stride = max(0.00077,0.35/max(radius,0.001));
                int steps = int(ceil(abs(sweep)/stride));
                for (int i=0; i<=steps; ++i) {
                    float angle = sign(sweep)*min(abs(sweep),float(i)*stride);
                    vec2 coord = start*cos(angle)+tangent*sin(angle);
                    vec2 cell = floor(coord)+0.5;
                    vec3 light = GetStars(cell/grid,up,sun LAYER_VALUES);
                    if (max(light.r,max(light.g,light.b)) <= 0.0) continue;
                    float d = abs(length(cell)-radius);
                    if (dot(cell,forward)<0.0 || dot(cell,last)>0.0 || arc<0.0001)
                        d = min(distance(cell,start),distance(cell,tip));
                    float core = 1.0-smoothstep(mix(0.42,0.02,soft),0.5,d);
                    float tail = smoothstep(0.0,max(1.0,arc*0.18),distance(cell,start));
                    float fade = mix(1.0,tail,soft*0.95*smoothstep(0.0,5.0,arc));
                    peak = max(peak,light*(core*fade));
                }
                return peak * smoothstep(0.0,0.115,up);
            }

            """;
}
