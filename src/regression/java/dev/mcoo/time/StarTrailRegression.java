package dev.mcoo.time;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.joml.Vector3f;
import static dev.mcoo.time.ReplayStarTrails.*;

final class StarTrailRegression {
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }

    private static void worldPole(){
        var p=new Matrix4f().perspective((float)Math.toRadians(70),16f/9f,.05f,512);
        var zoom=new Matrix4f().perspective((float)Math.toRadians(27),1f,.1f,200);
        Matrix4f north=new Matrix4f(),south=new Matrix4f().rotateY((float)Math.PI);
        var pan=new Matrix4f().rotateZ(.4f).rotateX(-1).rotateY(1.5f).translate(67,-12,80);
        var axis=new Vector3f(0,.64278764f,-.76604444f);
        check(Settings.DEFAULT.worldAxis(),"Default must use the same axis across exported shots");
        check(new Settings(15,45,60,80,true,Float.NaN).elevation()==40,"Non-finite elevation");
        for(var camera:new Matrix4f[]{north,south,pan}){
            begin(Settings.DEFAULT);
            try{
                arm(0);
                var a=orbit(p,camera);
                check(worldMode()==1 && new Vector3f(a.x,a.y,a.z).distance(axis)<1e-6f && a.w==0,"Pole changed with starting camera");
                commit();
                arm(2);
                var b=orbit(zoom,pan);
                check(a.x==b.x && a.y==b.y && a.z==b.z && Math.abs(b.w-Math.PI/4)<1e-6,
                        "Pan/roll/zoom changed world pole or exposure");
                // The shader finds the source star at +sweep. On the sky, its
                // visible position moves by -sweep around the same world pole.
                if(camera!=pan){
                    // At 45° altitude both test stars lie ABOVE the visible/virtual pole.
                    // At 26.6° the northern star is below its pole and must move right.
                    for(float altitude:new float[]{1,.5f}){
                        var star=new Vector3f(0,altitude,camera==south?1f:-1f).normalize();
                        star.rotateAxis(-.02f,b.x,b.y,b.z);
                        check((camera.transformDirection(star).x>0)==(camera==south || altitude<1),
                                "Wrong motion above or below the celestial pole");
                    }
                }
            }finally{finish();}
        }
        for(float height:new float[]{-100,-40,0,40,100}){
            begin(new Settings(-90,0,100,25,true,height));
            try{
                arm(2);
                var a=orbit(zoom,south);
                check(a.isFinite() && Math.abs(a.length()-1)<1e-6 && a.x==0 && a.z<=0
                        && Math.abs(a.y-Math.sin(Math.toRadians(Math.clamp(height,-90,90))))<1e-6,
                        "Invalid world axis at elevation "+height);
                commit();
                arm(2);
                check(Math.abs(orbit(p,north).w+Math.PI/2)<1e-6,"Reverse world sweep");
            }finally{finish();}
        }
    }

    private static void adapters(String unbound){
        String[] packs={"iterationT 3.2.0.zip","iterationRP Alpha 0.8.9.zip","photon_v1.3b.zip"};
        String[] pass={"deferred3","deferred14","deferred4"};
        String hash="""
                vec3 NAME(vec3 worldDir) {
                    const float scale = 384.0;
                    ALIGN
                    vec3  p = worldDir * scale;
                    ivec3 i = ivec3(floor(p));
                    return vec3(remapSaturate(r, 0.25, 0.0));
                }
                void main(){
                    vec3 worldDir = normalize(worldPos);
                    celestial += NAME(worldDir);
                    vec3 moonDisc = RenderMoonDisc(worldDir, moon);
                }
                """;
        String photon="""
                vec3 unstable_star_field(vec2 c, float t){return vec3(frameTimeCounter * twinkle_speed);}
                vec3 draw_stars(vec3 ray_dir, float galaxy_luminance){ coord *= 600.0; return vec3(coord,1); }
                vec3 draw_sky(vec3 ray_dir){
                    vec3 celestial_dir = ray_dir * rot;
                    sky += draw_stars(celestial_dir, galaxy_luminance) * stars_visibility;
                    return sky + draw_moon(ray_dir).rgb;
                }
                """;
        String[] examples={
                hash.replace("NAME","CalculateStars").replace("ALIGN","float cosine = dot(worldSunVector,  vec3(0, 0, 1)); worldDir += cross(axis, worldDir);"),
                hash.replace("NAME","HashStars").replace("ALIGN","worldDir =  mat3(shadowModelView0, shadowModelView1, shadowModelView2) * worldDir;"),
                photon};
        for(int i=0;i<packs.length;i++){
            String raw=examples[i],pack=packs[i],program=pass[i];
            String changed=StarTrailShader.adapt(program,raw);
            check(StarTrailShader.skyProgram(program) && changed.contains("omtStarOrbit")
                    && changed.contains(i==2?"omtSweepRay(":"omtDisk(worldDir,") && changed.contains(i==2?"draw_moon(ray_dir)":"RenderMoonDisc(worldDir, moon)")
                    && changed.contains(i==2?" : draw_stars(celestial_dir":"if (!omtExposing()) {"),"Missing native stars or lunar disc: "+pack);
            check(changed==StarTrailShader.adapt(program,changed),"Applied twice: "+pack);
            check(raw==StarTrailShader.adapt("composite",raw),"Mismatched pass: "+pack);
            for(String other:new String[]{raw+raw,raw.replace("384.0","400.0").replace("600.0","601.0"),
                    raw.replace("celestial +=","reflection +=").replace("celestial_dir =","celestialDirection =")})
                check(other==StarTrailShader.adapt(program,other),"Changed unrecognized source: "+pack);
        }
        String rv=unbound.replace("vec3 starColor =","color.rgb +=");
        check(StarTrailShader.adapt("gbuffers_skybasic",rv).contains("omtStarOrbit"),"RV stars");
        check(StarTrailShader.adapt("gbuffers_water",rv)==rv,"Reflection pass");
        String d=hash.replace("NAME","RenderStars").replace("RenderStars(vec3","RenderStars(in vec3")
                .replace("384.0","256.0").replace("celestial +=","sunmoon +=")
                .replace("remapSaturate(r, 0.25, 0.0)","remap(0.25, 0.0, r)")
                .replace("ALIGN","float cosine = worldSunVector.z; worldDir += cross(axis, worldDir);");
        check(StarTrailShader.adapt("deferred5",d).contains("omtDisk(worldDir,"),"Derivative lattice");
    }

    private static void dedicatedPasses(){
        String mellow="""
                float get_stars(vec3 PlayerPos){
                    const float ACTUAL_STAR_SIZE = 1.0 * 512;
                    vec3 StarCoord = PlayerPos / (PlayerPos.y + length(PlayerPos.xz));
                    StarCoord.x += frameTimeCounter * 0.001;
                    return random(StarCoord.xz) - 0.996;
                }
                void main(){
                    vec3 PlayerPosN = normalize(PlayerPos);
                    Color.rgb += get_stars(PlayerPos);
                    Color.rgb += drawMoon(PlayerPosN);
                }""";
        String helian="""
                vec3 decodeNormal(vec2 data){return vec3(data,1.0);}
                float endStars(vec3 direction){
                    direction = tiltX * (spinZ * (tiltXInv * direction));
                    float sampleSize = floor(1300.0 * 0.5);
                    vec2 noise = hash2(sampleTexel / sampleSize).xy;
                    return noise.x;
                }
                void main(){
                    vec3 worldDir = worldPos * worldDepth;
                    solidColor.rgb += endStars(worldDir) * starVisibility * starTransmittance;
                }""";
        String shrimple="""
                const float Sky_StarRes = 512.0;
                vec3 GetStarLight(const in vec3 viewDir){
                    vec3 id = floor(D1 * Sky_StarRes);
                    vec2 rn = hash33_stars(id).xy;
                    return vec3(rn,0.0);
                }
                void main(){
                    vec3 localViewDir = mat3(gbufferModelViewInverse) * normalize(viewPos);
                    vec3 starViewDir = getStarViewDir(localViewDir);
                    vec3 starLight = GetStarLight(starViewDir);
                    final.rgb += starLight * (moonUpF * Sky_BrightnessF);
                }""";
        String continuum="""
                float calculateStars(vec3 p, vec3 wSunVector){
                    p = p * getRotMat(vec3(0.0, 1.0, 0.0), wSunVector);
                    const float res = 2048.0;
                    vec3 rp = p * (0.15 * res);
                    return hash(rp);
                }
                void main(){
                    vec3 backWorldVector = mat3(CameraTransforms.viewMatrixInverse) * -viewVector;
                    sky += calculateStars(backWorldVector, SceneData.wLightVector);
                    vec3 atmosphericScattering = SampleSky(sky, coord, viewAbsorb);
                }""";
        String[] program={"deferred1","composite","gbuffers_skybasic","composite5"};
        String[] sources={mellow,helian,shrimple,continuum};
        String[] view={"PlayerPosN","worldDir","localViewDir","normalize(backWorldVector)"};
        String[] signature={"get_stars(PlayerPos)","endStars(worldDir)","GetStarLight(starViewDir)",
                "calculateStars(backWorldVector, SceneData.wLightVector)"};
        for(int i=0;i<sources.length;i++){
            String raw=sources[i],name=program[i];
            var pack=new Object();
            var prepared=StarTrailShader.prepare(pack,name,raw);
            check(prepared.contains("omtDisk("+view[i]+",")
                    && prepared.contains(" : "+signature[i]+")"),"Wrong sky call in "+name);
            check(StarTrailShader.mode(pack,false,"")==StarTrailShader.Mode.SHADER
                    && StarTrailShader.mode(new Object(),false,"")==StarTrailShader.Mode.NONE,
                    "Capability leaked across shader pipelines");
            String withDirectives="/* RENDERTARGETS: 0,7 */\n// sky pass\n"+raw;
            check(StarTrailShader.adapt(name,withDirectives).contains("omtStarOrbit"),
                    "Iris directives disabled active star calls in "+name);
            var commented=raw.replace(signature[i],"/*"+signature[i]+"*/inactive(p)");
            var commentedPack=new Object();
            check(StarTrailShader.prepare(commentedPack,name,commented)==commented
                    && StarTrailShader.mode(commentedPack,false,"")==StarTrailShader.Mode.NONE,
                    "Commented sky call enabled "+name);
            var inactive=raw.replace(signature[i],"otherStarFunction(p)");
            check(StarTrailShader.prepare(new Object(),name,inactive)==inactive
                    && StarTrailShader.adapt("gbuffers_water",raw)==raw
                    && StarTrailShader.prepare(pack,name,prepared)==prepared,
                    "Touched inactive or already adapted pass "+name);
        }
        check(StarTrailShader.adapt("gbuffers_skybasic",shrimple).contains("vec2(113,53),79.5")
                && StarTrailShader.adapt("composite",helian).contains("decodeNormal((mod("),
                "Degenerate star lattice or invalid encoded normal");

        String nativeSky="void main(){gbufferData0=vec4(color,1.0);}";
        check(StarTrailShader.mode(null,true,nativeSky)==StarTrailShader.Mode.MESH
                && StarTrailShader.mode(null,false,nativeSky)==StarTrailShader.Mode.NONE
                && StarTrailShader.mode(null,true,"/*"+nativeSky+"*/void main(){discard;}")==StarTrailShader.Mode.NONE,
                "Native star draw, disabled stars and comments");
        String bloop="""
                /* DRAWBUFFERS:8*/
                uniform int renderStage;
                uniform float nightblend5Inv;
                uniform float rainStrengthInv;
                void main(){
                    if(renderStage==1||renderStage==2)discard;
                    vec4 outcolor = color;
                    outcolor.rgb *= 0.1;
                    gl_FragData[0] = vec4(outcolor);
                }
                """;
        var mesh=new Object();
        var replacement=StarTrailShader.prepare(mesh,"gbuffers_skybasic",bloop);
        check(replacement.contains("omtStarMesh > 0.5 && renderStage == 6")
                && StarTrailShader.mode(mesh,true,bloop)==StarTrailShader.Mode.MESH
                && StarTrailShader.mode(mesh,true,replacement)==StarTrailShader.Mode.MESH
                && StarTrailShader.mode(mesh,false,replacement)==StarTrailShader.Mode.NONE
                && StarTrailShader.prepare(mesh,"gbuffers_skybasic",replacement)==replacement,
                "Native POSITION star color or support");
    }

    static void run(){
        worldPole();
        dedicatedPasses();
        var projection=new Matrix4f().perspective((float)Math.toRadians(70),16f/9f,.05f,512);
        var view=new Matrix4f().rotateX(.28f).rotateY(-.53f).translate(-500,100,1000);
        var pan=new Matrix4f().rotateX(-1).rotateY(1);
        check(new Settings(-100,200,-4,Float.NaN).equals(new Settings(-90,100,0,70)),"Trail control limits");
        begin(new Settings(-45,26,70,85));
        try{
            check(orbit(projection,pan).equals(new Vector4f()),"Do not lock the pole while warming up");
            arm(0);
            var start=orbit(projection,view);
            check(worldMode()==0 && start.w==0 && Math.abs(softness()-.85f)<1e-5,"Start with points");
            var screen=projection.transform(view.transform(new Vector4f(start)));
            check(Math.abs(screen.x/screen.w+.48f)<1e-5 && Math.abs(screen.y/screen.w+.40f)<1e-5,"Top-left coordinates");
            commit();commit();
            check(inJob() && !drawMesh() && orbit(projection,pan).equals(new Vector4f()),"Progress draws must not see the trail");
            arm(3);
            var middle=orbit(projection,pan);
            check(Math.abs(middle.w+Math.PI/8)<1e-5 && middle.x==start.x && middle.y==start.y && middle.z==start.z,
                    "Camera movement changed the pole or extra draws advanced the sweep");
            commit();
            arm(3);
            check(Math.abs(orbit(projection,pan).w+Math.PI/4)<1e-5,"Full reverse sweep");
        }finally{finish();}
        arm(3);
        check(!inJob() && !drawMesh() && orbit(projection,view).equals(new Vector4f()) && softness()==0 && worldMode()==0,
                "Cancelled export leaked into another job");
        begin(Settings.DEFAULT);
        arm(1);
        check(orbit(projection,pan).w==0 && orbit(projection,pan).isFinite(),"Single frame");
        finish();

        String stub="""
                uniform mat4 gbufferModelViewInverse;
                vec2 GetStarCoord(vec3 viewPos, float sphereness) { return viewPos.xy; }
                vec3 GetStars(vec2 starCoord, float VdotU, float VdotS) { return vec3(1); }
                const float starFactor = 1024.0;
                void update(){starCoord *= 0.2;}
                void main(){
                    vec2 starCoord = GetStarCoord(viewPos.xyz, 0.5);
                    vec3 starColor = GetStars(starCoord, VdotU, VdotS);
                    starColor += GetShootingStars(starCoord, VdotU, VdotS);
                }
                """;
        adapters(stub);
        String plain=StarTrailShader.adapt(stub);
        check(plain.contains("omtSweep(starCoord, viewPos.xyz") && plain.contains("GetStars(original, up, sun ")
                && plain.contains("GetShootingStars(starCoord, VdotU, VdotS)") && !plain.contains("sizeMult"),"Unbound star call");
        check(plain.contains("omtCap(plane,abs(side)") && plain.contains("omtCap(plane,-abs(side)")
                && !plain.contains("max(0.25,1.0+dot(ray,pole))"),"Opposite hemisphere was folded onto the near cap");
        String multi=stub.replace("0.2;","0.2 / (1.5 * sizeMult);")
                .replace("VdotS);","VdotS, 1.0, 0.0);")
                .replace("starColor +=", "starColor = max(starColor, GetStars(starCoord,VdotU,VdotS,0.66,0.0)); starColor +=");
        String result=StarTrailShader.adapt(multi);
        check(result.contains("1.5 * sizeMult") && result.indexOf("omtSweep(starCoord")!=result.lastIndexOf("omtSweep(starCoord")
                && result.equals(StarTrailShader.adapt(result)),"Layered stars / re-entry");
        for(String unsupported:new String[]{"void main(){}",multi.replace("sizeMult","other"),stub.replace("1024.0","512.0"),
                multi.replace("0.66,0.0","0.0,0.0"),multi.replace("0.66,0.0","0.1,0.0"),
                stub.replace("viewPos.xyz","ray"),stub.replace("GetStars(","NoStars(")})
            check(unsupported.equals(StarTrailShader.adapt(unsupported)),"Unknown star shader was modified");
        System.out.println("Flashback star trails: world axis, opposite views, first-frame mode, frame lifetime and sky adapters passed");
    }
}
