// The seed belongs to a physical burn, independent of frame number and exposure.
uniform int laserCount;
uniform vec3 laserDefects[12];

vec3 damagedSites(vec3 color,vec2 screen){
    if(laserCount==0)return color;
    vec2 size=vec2(textureSize(scene,0))/tile.xy;
    vec2 pixel=floor(fullUV(screen)*size);
    float pitch=max(1.,size.x/1600.);
    for(int i=0;i<laserCount;i++){
        vec3 burn=laserDefects[i];
        uint seed=uint(burn.z);
        uint mode=seed&15u;
        vec2 p=(pixel-floor(burn.xy*size))/pitch;
        // 3/16 row, 2/16 column, 1/16 both. Remaining burns stay local.
        bool row=mode<4u && abs(p.y)<.5;
        bool column=(mode==0u || mode==4u || mode==5u) && abs(p.x)<.5;
        if(!row && !column && max(abs(p.x),abs(p.y))>16.)continue;
        vec3 tint=vec3(1.,.008,.63);
        uint hue=(seed>>4u)&7u;
        if(hue==1u)tint=vec3(.01,.96,.32);
        if(hue==2u)tint=vec3(.21,.08,1.);
        if(hue==3u)tint=vec3(1.,.025,.04);
        if(hue==4u)tint=vec3(.06,.71,1.);
        if(hue==5u)tint=vec3(.94,.78,.99);
        float strength=.4+.55*float((seed>>7u)&31u)/31.;
        if(row || column){
            vec3 stuck=(seed&4096u)!=0u?vec3(0.):tint*1.45;
            color=mix(color,stuck,strength);
        }
        if(max(abs(p.x),abs(p.y))>16.)continue;
        if((seed&8192u)!=0u)p=p.yx;
        float radius=1.8+float((seed>>14u)&7u)*.37;
        float tail=5.+float((seed>>17u)&7u)*1.5;
        // Hash local sites only. Nearby lesions have independent ragged edges.
        ivec2 cell=ivec2(floor(p+.5));
        uint key=uint(cell.x)*73856093u ^ uint(cell.y)*19349663u ^ seed;
        vec3 noise=vec3(scramble(uvec3(key)^uvec3(57u,1441u,7919u)))*2.32830644e-10;
        float r=length(vec2(cell)*vec2(1.17,.87))/radius;
        if(r<.58+noise.r*.85){
            if(r<.26)color=tint*4.+vec3(.45);
            else if(noise.g<.27)color=vec3(0.);
            else color=(noise.g<.44?tint.gbr:tint)*(.65+noise.b*3.);
        }else if(cell.x==0 && abs(p.y)<tail && noise.b>.22){
            color=mix(color,tint*1.6,strength*(1.-abs(p.y)/tail));
        }
    }
    return color;
}
