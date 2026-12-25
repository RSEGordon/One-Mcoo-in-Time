package dev.mcoo.time;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static java.lang.Math.*;

/** Immutable snapshot. Only scene percentiles use measured HDR data. */
record LensBench(String name,int width,int height,double sensor,double focal,double aperture,double open,
                 double focus,double warp,boolean fish,double cat,double swirl,double squeeze,
                 int blades,double curve,boolean mirror,boolean clair,double transmission){
    static LensBench snapshot(Viewfinder v){
        var target=net.minecraft.client.Minecraft.getInstance().gameRenderer.mainRenderTarget();
        var lens=v.kit.lens;var o=v.session.optics;
        return new LensBench(lens.name,target.width,target.height,v.sensorWidth(),v.mm(),v.aperture(),
                v.maxAperture(),v.session.af.plane,o.warp(v),lens==LensSpec.FISH,o.cat*.1,
                lens.swirl()*o.pupilRatio(v),lens.squeeze,o.blades,o.curve(),lens==LensSpec.MIRROR,v.layers.combined!=0,v.transmission());
    }
    static double smooth(double x){
        x=Math.clamp(x,0.,1.);return x*x*(3-2*x);
    }
    double radial(double r2){
        return (1-warp*r2)*(fish?2/(2-r2):1);
    }
    static double mtf(double frequency,double pitch,double f){
        double u=min(1,frequency*.00055*f),p=PI*frequency*pitch;
        return 2/PI*(acos(u)-u*sqrt(max(0,1-u*u)))*(p==0?1:sin(p)/p);
    }
    private String scene(Path dir,float[] levels)throws IOException{
        if(levels==null || levels.length<100)return "<p>本帧没有足够的线性 HDR 样本。</p>";
        double span=GrayCard.span(levels,levels.length);
        int last=levels.length-1;
        var csv=new StringBuilder("percentile,linear_luminance,ev_from_18pct_gray\n");
        for(int i=0;i<=100;i++){
            int rank=i<=50?levels.length*i/100:last-levels.length*(100-i)/100;
            double y=levels[rank];
            csv.append(i).append(',').append(y).append(',').append(y>0?Double.toString(GrayCard.stops(y/.18)):"").append('\n');
        }
        Files.writeString(dir.resolve("scene.csv"),csv);
        int[] bins=new int[26];
        for(float y:levels)bins[y<=0?0:Math.clamp((int)floor(GrayCard.stops(y/.18))+13,0,25)]++;
        var chart=new StringBuilder("<svg viewBox='0 0 760 145'>");
        int peak=Arrays.stream(bins).max().orElse(1);
        for(int i=0;i<bins.length;i++){
            int h=108*bins[i]/peak;
            chart.append(String.format(Locale.ROOT,"<rect x='%d' y='%d' width='24' height='%d' fill='%s'><title>%d</title></rect>",
                    17+i*28,112-h,h,i==13?"#ffbe69":"#69b8b0",bins[i]));
            if(i%3==1)chart.append("<text fill='#cbd9de' x='").append(17+i*28).append("' y='134'>").append(i-13).append("</text>");
        }
        return String.format(Locale.ROOT,"""
            <h2>当前画面 · HDR 输入亮度</h2>
            <p>P1 至 P99 跨度 <strong>%s</strong>　P1 %.6g　P50 %.6g　P99 %.6g</p>
            %s</svg><p>横轴为相对 18%% 灰的曝光档，纵轴为像素数。两端合并超界值。128 × 72 降采样，裁切后 %d 个有效样本。%s。单帧亮度跨度不代表相机宽容度。</p>
            <a href="scene.csv">场景亮度分位数</a>
            """,Double.isFinite(span)?String.format(Locale.ROOT,"%.2f EV",span):"黑位为零，无法计算",
            levels[levels.length/100],levels[levels.length/2],levels[last-levels.length/100],chart,levels.length,
            clair?"包含 Clair 合成层":"光影线性输入");
    }
    String grid(){
        var svg=new StringBuilder("<svg viewBox='-380 -184 760 368'><rect x='-360' y='-168' width='720' height='336' fill='#11181c'/>");
        double scale=min(320./width,150./height);
        for(int axis=0;axis<2;axis++)for(int i=-6;i<=6;i++)for(int pass=0;pass<2;pass++){
            svg.append(pass==0?"<polyline stroke='#54606c' fill='none' points='":"<polyline stroke='#fcb466' fill='none' points='");
            for(int k=-48;k<=48;k++){
                double x=axis==0?i/6.:k/48.,y=axis==0?k/48.:i/6.;
                double r2=(x*x*width*width+y*y*height*height)/((double)width*width+(double)height*height);
                double f=pass==0?1:radial(r2);
                svg.append(round(x*f*width*scale*10)/10.).append(',').append(round(y*f*height*scale*10)/10.).append(' ');
            }
            svg.append("'/>");
        }
        return svg.append("</svg>").toString();
    }
    String pupils(){
        var svg=new StringBuilder("<svg viewBox='0 0 760 220'>");
        double stops=2*GrayCard.stops(max(1,aperture/open));
        for(int i=0;i<3;i++){
            int x=130+250*i;
            double field=i*.45;
            double clip=max(cat*smooth((field-.15)/.85)*min(1,open/aperture),swirl*smooth((field-.06)/.82));
            double scale=(1-.55*clip)/squeeze;
            svg.append("<polygon fill='#ffd99c' points='");
            for(int j=0;j<360;j++){
                double a=toRadians(j),half=PI/max(3,blades);
                double r=blades<3?1:1+(cos(half)/cos((a+half)%(2*half)-half)-1)*curve*smooth(stops/3.5);
                svg.append(round(x+82*r*cos(a)*scale)).append(',').append(round(94+82*r*sin(a))).append(' ');
            }
            svg.append("'/>");
            if(mirror)svg.append("<ellipse fill='#202930' cx='").append(x).append("' cy='94' rx='").append(42.64*scale).append("' ry='42.64'/>");
            svg.append("<text text-anchor='middle' fill='#dde8ec' x='").append(x).append("' y='203'>").append(i*45).append("%</text>");
        }
        return svg.append("</svg>").toString();
    }
    String write(Path dir,float[] levels)throws IOException{
        double pitch=sensor/width,nyquist=.5/pitch;
        var csv=new StringBuilder("cycles_per_pixel,lp_per_mm,ideal_mtf,field_radius,source_scale_relative_to_axis\n");
        var line=new StringBuilder();
        for(int i=0;i<=100;i++){
            double t=i*.01,m=mtf(nyquist*t,pitch,aperture);
            csv.append(.5*t).append(',').append(nyquist*t).append(',').append(m).append(',').append(t).append(',').append(radial(t*t)).append('\n');
            line.append(40+7*i).append(',').append(round(208-190*m)).append(' ');
        }
        Files.writeString(dir.resolve("lens.csv"),csv);
        String disc=focus>focal*.001?String.format(Locale.ROOT,"%.2f px",focal*focal/(1000*aperture*(focus-focal*.001)*pitch)):"未锁焦";
        return scene(dir,levels)+String.format(Locale.ROOT,"""
            <h2>%s　·　%.1f mm　F%.2f</h2>
            <p>参考渲染尺寸 %d × %d，等效水平采样间距 %.2f μm，奈奎斯特频率 %.1f lp/mm。</p>
            <svg viewBox="0 0 760 250"><path d="M40 18V208H740M40 113H740" stroke="#586974" fill="none"/>
            <polyline points="%s" stroke="#ffbe69" stroke-width="3" fill="none"/>
            <g fill="#d6e2e7"><text x="6" y="24">1.0</text><text x="6" y="118">0.5</text><text x="40" y="234">0</text><text x="625" y="234">0.5 cycles/px</text></g></svg>
            <p>理想圆孔衍射 × 像素积分 MTF，波长 550 nm。未计入像差、去马赛克、抗锯齿与锐化，不能视为成片实测分辨率。</p>
            <h2>畸变 · 采样坐标</h2>%s
            <p>灰线为参考网格，橙线为按当前畸变系数计算的采样位置，按中心倍率归一化。对角边缘相对偏移 %+.2f%%。显示范围截断超界坐标。</p>
            <h2>焦外 · 归一化光瞳</h2>%s
            <p>从中心到画面半对角线的 90%%。按叶片、猫眼及变形倍率估算轮廓，未模拟亮度纹理。对焦 %.2f m 时，无穷远理想弥散圈直径 %s，未套用渲染半径上限。</p>
            <a href="lens.csv">镜头模型数据</a>
            """,name.replace("&","&amp;").replace("<","&lt;"),focal,aperture,width,height,pitch*1000,nyquist,line,grid(),100*(radial(1)-1),pupils(),focus,disc);
    }
}
