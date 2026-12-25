package dev.mcoo.time;

import java.nio.file.*;
import java.io.IOException;
import java.util.Locale;
import static dev.mcoo.time.InputCalibration.*;

/** One chart read twice. The correction is a candidate, never persisted by this report. */
final class PhotoLab {
    record Test(String profile,CameraCurve curve,int iso,Gain gain,double rms,float[] before,float[] after){}
    private static String patches(float[] target,float[] measured){
        var svg=new StringBuilder("<svg viewBox='0 0 768 185'>");
        String[] channels={"#ff867d","#86dea7","#8abafe"};
        for(int patch=0;patch<WIDTH;patch++){
            int x=patch*48;
            int rgb=0;
            for(int c=0;c<3;c++){
                double value=target[3*patch+c];
                // Compress highlights for the chart swatches only.
                rgb=rgb*256+(int)Math.round(255*Math.pow(value/(1+value),1/2.2));
                if(value==0)continue;
                double peak=0;
                for(int row=0;row<HEIGHT;row++){
                    double ev=GrayCard.stops(measured[4*(row*WIDTH+patch)+c]/value);
                    if(Math.abs(ev)>Math.abs(peak))peak=ev;
                }
                int height=(int)Math.round(peak*1000);
                svg.append("<rect width='9' x='").append(x+8+c*12).append("' y='").append(105-Math.max(0,height))
                   .append("' height='").append(Math.abs(height)).append("' fill='").append(channels[c]).append("'/>");
            }
            svg.append(String.format(Locale.ROOT,"<rect x='%d' y='4' width='46' height='40' fill='#%06x'/>",x,rgb));
            svg.append("<text text-anchor='middle' x='").append(x+23).append("' y='177' fill='#dde8ec'>")
               .append(patch==MID?"18%":Integer.toString(patch)).append("</text>");
        }
        return svg.append("<path d='M0 105H768' stroke='#819099'/></svg>").toString();
    }
    static Path write(Path root,Test test,LensBench lens,float[] levels)throws IOException{
        Path parent=Files.createDirectories(root.resolve("PhotoLab"));
        Path dir=Files.createTempDirectory(parent,"chart-");
        String bench=lens.write(dir,levels);
        BenchReports.write(dir,test,lens);
        var data=new StringBuilder("row,patch,channel,reference_linear,raw_linear,corrected_linear,error_ev,role\n");
        var target=targets();
        double peak=0;
        for(int row=0;row<HEIGHT;row++)for(int patch=0;patch<WIDTH;patch++)for(int c=0;c<3;c++){
            int k=4*(row*WIDTH+patch)+c;
            float ref=target[3*patch+c];
            double ev=ref==0?0:GrayCard.stops(test.after[k]/ref);
            peak=Math.max(peak,Math.abs(ev));
            data.append(row).append(',').append(patch).append(',').append("RGB".charAt(c)).append(',')
                .append(ref).append(',').append(test.before[k]).append(',').append(test.after[k]).append(',')
                .append(ref==0?"":Double.toString(ev)).append(',').append(patch==MID?"fit":patch==0?"black":"check").append('\n');
        }
        Files.writeString(dir.resolve("patches.csv"),data);
        var table=new StringBuilder("EV,linear,signal,video_code_unclamped,decoded_linear\n");
        var graph=new StringBuilder();
        for(int n=-144;n<=84;n++){
            double ev=n/12.;
            float x=(float)(.18*Math.pow(2,ev)),v=test.curve.signal(x);
            table.append(ev).append(',').append(x).append(',').append(v).append(',').append(64+876*v).append(',').append(test.curve.decode(v)).append('\n');
            graph.append(40+3*(n+144)).append(',').append(260-200*v).append(' ');
        }
        Files.writeString(dir.resolve("curve.csv"),table);
        var noise=new StringBuilder("iso,analog_gain,digital_gain,mean_green_code,sd_green_code,paired_snr_db\n");
        float[] gray=new float[128*128*3];java.util.Arrays.fill(gray,.18f);
        for(int iso:new int[]{50,100,200,400,800,1600,3200,6400,12800}){
            var sensor=new BayerSensor(iso);
            var a=sensor.capture(128,128,gray,123);var b=sensor.capture(128,128,gray,456);
            double sum=0,diff=0,sq=0;int count=0;
            for(int i=0;i<a.length;i++)if(BayerSensor.channel(i%128,i/128)==1){
                double delta=a[i]-b[i];sum+=(a[i]+b[i])*.5-BayerSensor.BLACK;diff+=delta;sq+=delta*delta;count++;
            }
            double mean=sum/count,sd=Math.sqrt((sq-diff*diff/count)/(2*(count-1)));
            noise.append(iso).append(',').append(sensor.analogGain).append(',').append(sensor.digitalGain).append(',')
                 .append(mean).append(',').append(sd).append(',').append(20*Math.log10(mean/sd)).append('\n');
        }
        Files.writeString(dir.resolve("noise.csv"),noise);
        String name=test.profile.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
        Files.writeString(dir.resolve("index.html"),String.format(Locale.ROOT,"""
            <!doctype html><meta charset="utf-8"><title>OMT 摄影实验室</title>
            <style>body{background:#161b20;color:#d6e2e7;font:16px/1.7 system-ui;margin:5vw auto;max-width:800px;padding:16px}
            h2,a,strong{color:#eeb572}svg{width:100%%;background:#202930}small{color:#aac2d1}</style>
            <small>ONE MCOO IN TIME　/　摄影实验室　·　ISO %d</small><h1>光影线性输入复测</h1><p>%s</p>
            <p><a href="sensor.html">传感器校验报告 ↗</a>　　 <a href="lens.html">镜头光学检测报告 ↗</a>　 ·　A4 打印版</p>
            <p>独立色块 RMS <strong>%.5f EV</strong>　最大绝对误差 %.5f EV　候选 RGB 校正 %s mEV</p>
            <p>4 行 × 16 色块。以 18%% 灰拟合，黑位独立检查。候选增益仅用于第二次读取，未写入相机设置。</p>
            %s
            <p>上方色块经压缩，仅供辨认。下方 RGB 柱表示四行中绝对值最大的带符号误差，向上偏亮，向下偏暗。刻度范围 ±0.055 EV，黑位单独检查。</p>
            <a href="patches.csv">GPU 逐色块数据</a>
            <h2>%s · 理论传递曲线</h2>
            <svg viewBox="0 0 760 300"><path d="M40 60H724M40 160H724M40 260H724M472 15V260" stroke="#526574"/>
            <polyline points="%s" fill="none" stroke="#ffc071" stroke-width="3"/>
            <g fill="#edf6fa"><text x="8" y="65">1.0</text><text x="8" y="165">0.5</text><text x="40" y="285">−12 EV</text>
            <text x="450" y="285">18%% 灰</text><text x="678" y="285">+7 EV</text></g></svg>
            <p>中灰视频码值 %.2f。横轴相对 18%% 灰，纵轴为归一化信号。图中范围不能用于推断场景动态范围。</p>
            <a href="curve.csv">曲线与解码</a>　<a href="noise.csv">Bayer 模拟灰场噪声</a>
            <p>噪声使用等输出亮度的两张模拟灰场，绿色像素差分估计时间噪声。色块为程序生成的 RGB 输入，未测量真实光谱或显示器。</p>
            %s
            """,test.iso,name,test.rms,peak,test.gain.encode(),patches(target,test.after),test.curve.label(),graph,64+876*test.curve.signal(.18f),bench));
        return dir;
    }
}
