package dev.mcoo.time;

import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import static java.lang.Math.*;

final class BenchReports {
    private static String fmt(String format,Object... args){return String.format(Locale.ROOT,format,args);}
    private static String escape(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");}
    private static String page(String id,String title,String body){
        return """
            <!doctype html><html lang="zh-CN"><meta charset="utf-8"><title>"""+title+"""
            </title><style>
            @page{size:A4;margin:12mm}*{box-sizing:border-box}body{max-width:186mm;margin:auto;color:#152d34;
            font:13px/1.55 "Microsoft YaHei",sans-serif;print-color-adjust:exact;-webkit-print-color-adjust:exact}
            header,footer,.strip,.duo{display:flex;justify-content:space-between;align-items:center}
            header,footer{font:11px Consolas,monospace;letter-spacing:.6px;border-top:3px solid #147566;padding:10px 0}
            h1{font-size:27px;margin:8px 0 3px}h2{font-size:15px;margin:11px 0 5px;color:#146c60}
            p{margin:5px 0 10px}small,footer{color:#485f65;font-size:11px;overflow-wrap:anywhere}
            .strip{background:#14363c;color:white;padding:11px 19px;margin:10px 0}
            b{display:block;color:#a8ebd9;font: bold 23px Consolas,monospace}table{font:12px/1.45 Consolas,"Microsoft YaHei";width:100%;border-collapse:collapse}
            th,td{text-align:right;padding:3px 7px;border-bottom:1px solid #d9e2df}th{background:#e8efed}
            tr.sel{color:#07695d;background:#e3f6f1;font-weight:bold}td:first-child,th:first-child{text-align:left}
            svg{width:100%;display:block}.duo>section{width:49%}.duo svg{background:#202930;height:146px}
            a{color:#12685d}footer{border-top:1px solid #739591;margin-top:9px}
            @media screen{body{padding:26px 12px}}@media print{nav{display:none}}
            </style><header><strong>ONE MCOO IN TIME　 /　 IMAGING LAB</strong><span>"""+id+
            "</span></header><h1>"+title+"</h1>"+body+
            "<footer><span>OMT　/　VIRTUAL CAMERA TEST　·　内部工程测试</span><span>01　/　01</span></footer>"+
            "<nav><a href='index.html'>返回摄影实验室</a>　Ctrl + P 打印或另存 PDF</nav></html>";
    }
    static void write(Path dir,PhotoLab.Test test,LensBench lens)throws IOException{
        String version=net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("one_mcoo_in_time")
                .map(c->c.getMetadata().getVersion().getFriendlyString()).orElse("dev");
        var id=dir.getFileName().toString().substring(6)+"　/　"+Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        var info="<small>OMT "+escape(version)+"　·　"+escape(test.profile())+"</small>";
        var rows=new SensorBench().write(dir,test.iso());
        Files.writeString(dir.resolve("sensor.html"),page("SEN　"+id,"虚拟传感器校验报告",info+sensor(rows,test)));
        Files.writeString(dir.resolve("lens.html"),page("OPT　"+id,"镜头光学检测报告",info+optics(lens,dir)));
    }
    private static String sensor(List<SensorBench.Result> rows,PhotoLab.Test test){
        var table=new StringBuilder();
        var bars=new StringBuilder("<svg viewBox='0 0 700 136'>");
        for(int i=0;i<rows.size();i++){
            var r=rows.get(i);
            table.append(fmt("<tr%s><td>%d</td><td>%.2f</td><td>%.2f</td><td>%.2f</td><td>%+.2f</td><td>%.2f</td><td>%.2f</td><td>%.2f</td></tr>",
                r.iso()==test.iso()?" class='sel'":"",r.iso(),r.black(),r.darkNoise(),r.grayDb(),r.top(),r.dr1(),r.dr2(),r.dr10()));
            double x=40+i*640./rows.size();
            for(int j=0;j<2;j++){
                double h=6*(j==0?r.dr1():r.dr10());
                bars.append(fmt("<rect x='%.1f' y='%.2f' width='18' height='%.2f' fill='%s'/>",x+j*19,111-h,h,j==0?"#187466":"#ce7d3c"));
            }
            bars.append(fmt("<text text-anchor='middle' x='%.1f' y='129'>%d</text>",x+18,r.iso()));
        }
        for(int n=0;n<=16;n+=4)bars.append(fmt("<path d='M29 %dH695' stroke='#849b99' opacity='.35'/><text x='4' y='%d'>%d</text>",111-6*n,115-6*n,n));
        var r=rows.stream().filter(a->a.iso()==test.iso()).findFirst().orElseThrow();
        return fmt("""
            <p>One Mcoo RGGB 14　 /　14 bit RAW　 /　黑位 512 DN　 /　白位 16383 DN</p>
            <div class=strip><div>当前感光度<b>ISO %d</b></div><div>18%% 灰信噪比<b>%.2f dB</b></div>
            <div>动态范围 · SNR 2<b>%.2f EV</b></div><div>中灰以上余量<b>+%.2f EV</b></div></div>
            <h2>01　灰阶响应与时间噪声　 /　RAW · G</h2>
            <table><tr><th>ISO</th><th>黑位 DN</th><th>暗噪声 σ DN</th><th>中灰 dB</th><th>饱和 EV</th><th>DR ≥1</th><th>DR ≥2</th><th>DR ≥10</th></tr>%s</table>
            <h2>02　动态范围（EV）　 /　绿色 SNR ≥ 1　·　橙色 SNR ≥ 10</h2>%s</svg>
            <h2>03　光影输入复测　 /　独立 GPU 测试</h2>
            <p>候选增益校正后，独立色块 RMS %.5f EV。该项验证输入链路，不评价传感器色准。</p>
            <h2>04　方法与边界</h2>
            <p>每档 ISO 用 96 × 96 中性平场及暗场，逐级增加 1/3 EV。每级两帧、每帧 4608 个绿色采样点。以两帧差的样本标准差除以 √2 估计时间噪声。信噪比为扣暗均值除以时间噪声。</p>
            <p>以 18%% 灰为 0 EV，二分细测绿色采样点 50%% 达白位的位置，线性插值求 SNR 门槛位置，两者之差为 DR。两帧估计存在抽样波动，小数位只用于复算。</p>
            <small>输入含 ISO 增益，暗电流积分时间设为零。未计固定图样噪声与后期降噪。未按实体机标准认证。数据见 sensor-sweep.csv 和 sensor-summary.csv。</small>
            """,r.iso(),r.grayDb(),r.dr2(),r.top(),table,bars,test.rms());
    }

    private static String optics(LensBench l,Path dir)throws IOException{
        double pitch=l.sensor()/l.width(),nyquist=.5/pitch;
        var table=new StringBuilder();
        var csv=new StringBuilder("cycles_per_pixel,lp_per_mm,open_mtf,working_mtf\n");
        var graph=new StringBuilder("<svg viewBox='0 0 700 184'><path d='M40 12V150H670M40 81H670' fill='none' stroke='#a5bab5'/>");
        for(int i=0;i<=100;i++){
            double u=i*.01,lp=nyquist*u;
            csv.append(u*.5+","+lp+","+LensBench.mtf(lp,pitch,l.open())+","+LensBench.mtf(lp,pitch,l.aperture())+"\n");
        }
        Files.writeString(dir.resolve("optics-mtf.csv"),csv);
        for(int k=0;k<2;k++){
            double f=k==0?l.open():l.aperture();
            graph.append(k==0?"<polyline stroke='#ce7d3c' stroke-width='4' fill='none' points='":"<polyline stroke='#147566' stroke-width='2' fill='none' points='");
            for(int i=0;i<=100;i++)graph.append(fmt("%.1f,%.2f ",40+i*6.3,150-138*LensBench.mtf(nyquist*i/100,pitch,f)));
            graph.append("'/>");
        }
        graph.append("<text x='3' y='18'>1.0</text><text x='3' y='86'>0.5</text><text x='37' y='171'>0</text><text x='305' y='171'>0.25</text><text x='565' y='171'>0.5 cycles/px</text></svg>");
        for(double u:new double[]{0,.25,.5,.75,.9,1}){
            double scale=l.radial(u*u);
            table.append(fmt("<tr><td>%.0f%%</td><td>%.5f</td><td>%+.3f%%</td><td>%+.2f</td></tr>",100*u,scale,(scale-1)*100,(scale-1)*u*hypot(l.width(),l.height())*.5));
        }
        String focus=l.focus()>0?fmt("%.2f m",l.focus()):"未锁定";
        return fmt("""
            <p>%s　 /　参考画面 %d × %d　 /　等效水平宽度 %.2f mm　 /　对焦 %s</p>
            <div class=strip><div>焦距<b>%.1f mm</b></div><div>工作光圈<b>F%.2f</b></div><div>模型有效 T 值<b>T%.2f</b></div><div>挤压倍率<b>%.2f×</b></div></div>
            <h2>01　理想系统 MTF　 /　橙色 F%.2f 全开　·　绿色 F%.2f 工作光圈</h2>%s
            <p>水平等效采样间距 %.2f μm，奈奎斯特频率 %.2f lp/mm，对应工作光圈 MTF %.3f。有效 T 值包含透射与近摄修正，相对几何光圈损失 %.3f EV。</p>
            <h2>02　几何映射　 /　相对光轴归一化</h2>
            <table><tr><th>半对角线位置</th><th>相对采样倍率</th><th>径向偏移率</th><th>采样位移 px</th></tr>%s</table>
            <div class=duo><section><h2>03　参考网格与采样网格</h2>%s</section><section><h2>04　光瞳轮廓　 /　%d 叶片参数</h2>%s</section></div>
            <p>网格橙线表示着色器读取坐标，位移向外为正。光瞳沿水平径向估算，保留相对形状，未计亮度分布。畸变系数 %.5f，%s。</p>
            <small>虚拟光学模型计算。MTF 为 550 nm 理想圆孔衍射与像素积分的乘积，未含像差及图像处理，非实拍斜边或弧矢／子午实测。采样偏移率不等于成像端 TV 畸变。未测相对照度、色差、呼吸效应及实物透过率。数据见 optics-mtf.csv 和 lens.csv。</small>
            """,escape(l.name()),l.width(),l.height(),l.sensor(),focus,l.focal(),l.aperture(),l.aperture()*l.transmission(),l.squeeze(),
            l.open(),l.aperture(),graph,pitch*1000,nyquist,LensBench.mtf(nyquist,pitch,l.aperture()),2*GrayCard.stops(l.transmission()),
            table,l.grid(),l.blades(),l.pupils(),l.warp(),l.fish()?"鱼眼投影":"常规投影");
    }
}
