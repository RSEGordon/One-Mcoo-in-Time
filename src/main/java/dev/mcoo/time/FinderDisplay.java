package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;
import java.util.Objects;
import static dev.mcoo.time.Viewfinder.Setting.*;

/** Instrument graphics are cached independently of Minecraft's bitmap font and GUI scale. */
final class FinderDisplay {
    static final int FN = -2, DISP = -3, HELP = -4, LENS = -5, BAG = -6, GLASS = -7, AF = -8;
    static final int MENU=-9, DIAL=-10, WIND=-11, FINDER=-12, PORTRAIT=-13, METER=-14, PLAY=-15, SHORTCUTS=-16, LOUPE=-17;
    static final int FILTER=-17;
    static final int FLASH=-18;
    void flashClick(Viewfinder v,double mx,double my,int wheel,boolean back){
        v.flash.click((int)(mx*w/v.width)-16,(int)(my*h/v.height)-h/2+210,wheel,back);invalidate();
    }
    void filterClick(Viewfinder v,double mx,double my,int wheel,boolean back){
        v.filters.click(v,(int)(mx*w/v.width)-16,(int)(my*h/v.height)-h/2+247,wheel,back);invalidate();
    }
    void hubClick(Viewfinder v,double mx,double my,boolean back){
        v.guide.click(v,(int)(mx*w/v.width)-w/2,(int)(my*h/v.height)-h/2,back);
    }
    void panelClick(Viewfinder v,double mx,double my,boolean back){
        int x=(int)(mx*w/v.width),y=(int)(my*h/v.height);
        if(v.folders.open)v.folders.click(x-w/2,y-h/2,back);
        else v.colorPanel.click(v,x-16,y-h/2+231,back);
        invalidate();
    }
    void meterClick(Viewfinder v,double mx,double my,boolean right){
        v.handMeter.click((int)(mx*w/v.width)-w+189,(int)(my*h/v.height)-h/2,right);invalidate();
    }
    private static final Identifier ID = Identifier.fromNamespaceAndPath("one_mcoo_in_time", "evf");
    private static final Color WHITE = new Color(249,250,251), AMBER = new Color(255,179,46),
            GREEN = new Color(94,255,143), RED = new Color(255,62,57), BLACK = new Color(10,12,15),
            DIM = new Color(180,190,200), PANEL = new Color(6,8,10,186);
    private DynamicTexture texture;
    private BufferedImage surface;
    private Graphics2D g;
    private int w = 960, h = 540, state;
    private boolean dirty = true;
    private int panel=-1;
    private long opened;
    void scrollMenu(Viewfinder v,double mx,double my,int d){
        v.settings.scroll(d,(int)(mx*w/v.width)-(w-740)/2,(int)(my*h/v.height)-(h-470)/2);
    }
    int pickHit(Viewfinder v,double mx,double my){
        int x=(int)(mx*w/v.width)-w/2,y=(int)(my*h/v.height)-h/2;
        return Math.abs(x)<188 && y>=-105 && y<105?v.draft+Math.floorDiv(y+21,42):Integer.MIN_VALUE;
    }
    private double scale;

    void invalidate() { dirty = true; }
    void albumClick(Viewfinder v,double x,double y,boolean back,boolean twice){v.album.click(x/v.width,y/v.height,w,h,back,twice);invalidate();}
    void albumDrag(Viewfinder v,double dx,double dy){v.album.drag(dx/v.width,dy/v.height,w,h);invalidate();}
    void close() {
        if (texture != null) Minecraft.getInstance().getTextureManager().release(ID);
        texture = null;
        surface = null;
        invalidate();
    }

    void clickMenu(Viewfinder v,double mx,double my,boolean back) {
        v.settings.click((int)(mx*w/v.width)-(w-740)/2,(int)(my*h/v.height)-(h-470)/2,back);
    }
    int hit(Viewfinder v, double mx, double my) {
        if(v.action.captured)return -1;
        int x = (int)(mx*w/v.width), y = (int)(my*h/v.height);
        if (v.equipment.open) return v.equipment.hit(x-(w-740)/2,y-(h-470)/2);
        if (v.menu) {
            int col = x - (w-700)/2, row = y - (h-235);
            if(v.page==0)return col>=0 && col<696 && row>=0 && row<160?row/80*6+col/116:-1;
            if (row >= -43 && row < -6 && col>=0 && col<424) {
                if(!v.kit.digital()) return col>=318?AF:-1;
                return col<106 ? FN : col<212 ? LENS : col<318 ? GLASS : AF;
            }
            return col >= 0 && col < 700 && row >= 0 && row < 160 ? row/80*5+col/140 : -1;
        }
        if (v.display > 1 || v.kit.action()) return -1;
        if(v.display==0 && !v.kit.action() && Capture.recordingLabel()==null && x>=16 && x<137){
            if(v.flash.available(v) && y>=h-237 && y<h-202)return FLASH;
            if(v.kit.body!=CameraKit.Body.INSTANT && y>=h-195 && y<h-160)return FILTER;
            if(y>=h-111 && y<h-76)return PLAY;
            if(y>=h-153 && y<h-118)return SHORTCUTS;
        }
        if(!v.kit.digital()) {
            if(y>=14 && y<52 && (x<316 || x>w-228))return FN;
            if(v.kit.body==CameraKit.Body.FILM){
                if(v.hasLoupe() && x>=16 && x<172 && y>=102 && y<143)return LOUPE;
                if(y<52 && Math.abs(x-w/2)<82)return FINDER;
                if(y>55 && y<95 && x>w-228)return WIND;
                if(y>54 && y<92 && x<316)return METER;
                if(y>h-60 && Math.abs(x-w/2+118)<56)return SHUTTER.ordinal();
                if(y>h-60 && Math.abs(x-w/2-116)<58)return APERTURE.ordinal();
            }
            if(x>w-90 && x<w-9) {
                if(Math.abs(y-h/2+48)<21)return BAG;
                if(Math.abs(y-h/2)<21)return FN;
                if(Math.abs(y-h/2-48)<21)return MENU;
            }
            if(y>h-60 && Math.abs(x-w/2)<75)return EV.ordinal();
            return -1;
        }
        if (x >= w-78 && x < w-10) {
            if (Math.abs(y-h/2-88)<19) return MENU;
            if (Math.abs(y-h/2+44) < 19) return FN;
            if (Math.abs(y-h/2) < 19) return DISP;
            if (Math.abs(y-h/2-44) < 19) return HELP;
            if (Math.abs(y-h/2+88) < 19) return LENS;
            if (Math.abs(y-h/2+132) < 19) return BAG;
        }
        if (y < 54 && x < 65) return MODE.ordinal();
        if (y < 54 && x<145) return x>=109 && v.session.dial==CameraMenu.Dial.PHOTO?DRIVE.ordinal():DIAL;
        if(y>=54 && y<80 && x>=w-217 && x<w-126 && v.kit.digital())return PORTRAIT;
        if (y<54 && x>=152 && x<256) return AF;
        if(y<54 && w>850 && x>=256 && x<355)return WB.ordinal();
        if(y<54 && x>=w-180 && v.session.dial==CameraMenu.Dial.PHOTO)return FORMAT.ordinal();
        if(y<54 && x>=w-290 && x<w-180)return LOOK.ordinal();
        if(y>h-56 && x>=w*.85)return LENS;
        if (y > h-56) {
            if (x < w*.18) return SHUTTER.ordinal();
            if (x < w*.33) return APERTURE.ordinal();
            if (x < w*.70) return EV.ordinal();
            if (x < w*.85) return ISO.ordinal();
        }
        return -1;
    }

    void draw(Viewfinder v, GuiGraphicsExtractor gui, int mx, int my) {
        long now = System.nanoTime();
        String rec = Capture.recordingLabel();
        var job=Capture.drive();
        String progress=job==null?null:job.label(now);
        String note = now < v.noticeUntil ? v.notice : null;
        int timer = (int)Math.ceil((v.countdown-now)/1e9);
        if (!v.album.open && v.display == 3 && !v.settings.open && !v.handMeter.open && !v.menu && !v.help && !v.equipment.open && !v.masked() && !v.folders.open && !v.colorPanel.open && !v.filters.open && !v.flash.open && v.picker==null && rec == null && progress==null && timer <= 0 && note == null && now>=v.flashUntil) return;
        var win = Minecraft.getInstance().getWindow();
        // Draw at native resolution, sharing the same logical dimensions with hit testing.
        int width = Math.max(1,win.getWidth()), height = Math.max(1,win.getHeight());
        if (texture == null || surface.getWidth()!=width || surface.getHeight()!=height) {
            close();
            texture = new DynamicTexture("One Mcoo EVF",width,height,true);
            Minecraft.getInstance().getTextureManager().register(ID,texture);
            surface = new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
        }
        double targetScale=Math.min(v.kit.effectiveScale(width,height)/100.,Math.min(width/760.0,height/540.0));
        if(scale!=targetScale || dirty){
            scale=targetScale;dirty=true;
            w = (int)Math.round(width/scale); h = (int)Math.round(height/scale);
        }
        int hover = hit(v,mx,my);
        Focus af=v.session.af;
        int hash = v.album.open?System.identityHashCode(v.album.state()):Objects.hash(v.kit.layout,v.settings.open,v.session.dial,v.equipment.open,v.kit.remaining(),v.shutter(),v.display,v.menu,v.help,v.selected,hover,v.mm(),Math.round(af.x*w),Math.round(af.y*h),af.mode,af.state,af.area,af.target,af.kind,af.zoom,af.peaking,af.distance(),v.session.optics.blades,
                Math.round(af.frameW*w),Math.round(af.frameH*h),af.holdingPoint(),
                Math.round(v.mount.bank),v.mount.playing!=0,v.histogram.sampled,rec,progress,note,Math.max(0,timer),v.session.grid,v.session.look,v.aperture(),v.iso(),v.session.ae.mode,v.session.ae.locked,v.session.ae.zebra,v.videoFraming()?100+v.capture.videoAspect():v.session.timing.aspect);
        if(v.kit.body==CameraKit.Body.INSTANT)hash=31*hash+InstantPrint.frame(now);
        if(v.kit.digital())hash=Objects.hash(hash,v.session.ae.monitor,v.session.ae.guide,v.session.ae.rgb,v.session.ae.sensor,v.session.white,v.session.ae.tint,v.pass.rawGuide,v.focusBand);
        if(v.tiltLens())hash=Objects.hash(hash,v.session.optics.tiltX,v.session.optics.tiltY,v.session.optics.tiltRotation,v.session.optics.shiftX,v.session.optics.shiftY);
        if(v.kit.action())hash=Objects.hash(hash,v.actionRig.horizon,v.actionRig.label(),v.actionRig.field,v.session.timing.stabilization);
        if(v.kit.body==CameraKit.Body.FILM)hash=Objects.hash(hash,v.kit.needsWind(),v.mechanism.winding(now)?now/25_000_000L:0,v.rf());
        int next=v.folders.open?13:v.colorPanel.open?12:v.flash.open?11:v.filters.open?10:v.hub?9:v.handMeter.open?8:v.picker!=null?7:v.menu?1+v.page:v.equipment.open?5:v.settings.open?6:0;
        if(next!=panel){panel=next;opened=now;dirty=true;}
        float fade=panel==0?1:Math.clamp((now-opened)/125_000_000f,0,1);
        if(fade<1 || v.album.animating())dirty=true;
        hash=Objects.hash(hash,panel,fade==1,v.draft,Math.round(v.mount.bank*10));
        if(v.hub)hash=Objects.hash(hash,mx,my,v.kit.uiScale());
        if (dirty || hash != state) {
            g = surface.createGraphics();
            g.setComposite(AlphaComposite.Clear);
            g.fillRect(0,0,width,height);
            g.setComposite(AlphaComposite.SrcOver);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.scale(scale,scale);
            g.setStroke(new BasicStroke(1.5f));
            if (v.masked()) {
                int side,top;
                if(v.videoFraming()){
                    var frame=v.videoBounds();
                    side=(int)Math.round(w*(double)frame.x()/(2*frame.x()+frame.width()));
                    top=(int)Math.round(h*(double)frame.y()/(2*frame.y()+frame.height()));
                }else{
                    side=Math.max(0,(int)((w-h*v.cropRatio())/2));
                    top=Math.max(0,(int)((h-w/v.cropRatio())/2));
                }
                g.setColor(new Color(0,0,0,v.rf()?72:212));
                g.fillRect(0,0,side,h);g.fillRect(w-side,0,side,h);
                g.fillRect(0,0,w,top);g.fillRect(0,h-top,w,top);
            }
            if (v.display != 3 && !v.equipment.open && !v.settings.open && !v.handMeter.open && !v.filters.open && !v.flash.open && !v.folders.open && !v.colorPanel.open) {
                frame(v,now);
                if (v.display < 2) instruments(v,rec,hover);
                if(v.display==0 && !v.menu && !v.help && !v.kit.action() && rec==null && job==null){
                    if(v.flash.available(v)){
                        box(16,h-237,121,35,hover==FLASH || v.flash.enabled?AMBER:PANEL);
                        text(v.kit.body==CameraKit.Body.INSTANT && v.kit.ui.flag("paperAutoFlash")?"F4  自动闪光":v.flash.enabled?"F4  ⚡ "+v.flash.power():"F4   闪光灯",76,h-220,14,hover==FLASH || v.flash.enabled?BLACK:WHITE);
                        if(v.flash.enabled && v.flash.gel!=Flash.Gel.CLEAR){g.setColor(v.flash.gel.swatch());g.fillOval(142,h-227,14,14);}
                    }
                    if(v.kit.body!=CameraKit.Body.INSTANT){
                        box(16,h-195,121,35,hover==FILTER?AMBER:PANEL);
                        text("F10   滤镜",76,h-178,15,hover==FILTER?BLACK:WHITE);
                    }
                    box(16,h-153,121,35,hover==SHORTCUTS?AMBER:PANEL);
                    text("/   常用功能",76,h-136,15,hover==SHORTCUTS?BLACK:WHITE);
                    box(16,h-111,121,35,hover==PLAY?AMBER:PANEL);
                    text(v.film()?"▶   胶卷暗盒":"▶   照片回放",76,h-94,15,hover==PLAY?BLACK:WHITE);
                }
                if(v.display<2 && !v.menu && !v.help && (v.session.timing.nd!=0 || v.session.optics.diffuser!=0 || v.session.optics.lut!=null)){
                    String active=(v.session.timing.nd==0?"":TimedDrive.ndLabel(v.session.timing.nd)+"   ")+(v.session.optics.diffuser==0?"":v.session.optics.filterName()+" "+v.session.optics.filterSpec())+(v.session.optics.lut==null?"":"  LUT");
                    box(w/2-126,75,252,25,PANEL);text(active,w/2,88,14,AMBER);
                }
                if (v.kit.digital() && v.display == 1 && !v.menu) metering(v);
                if(v.kit.digital() && !v.menu && !v.help && v.session.ae.monitor!=0)monitor(v);
            }
            if (rec != null) {
                int x = w/2;
                int half=Math.max(130,g.getFontMetrics(new Font("SansSerif",Font.BOLD,16)).stringWidth(rec)/2+25);
                box(x-half,12,half*2,34,PANEL); g.setColor(RED); g.fillOval(x-half+10,22,13,13);
                text(rec,x+10,29,16,WHITE);
            }
            if(progress!=null) {
                box(w/2-157,52,314,31,PANEL);
                text(progress,w/2,67,16,AMBER);
                if(v.display!=3) text(job.mode==TimedDrive.Mode.BURST?"松开快门结束连拍":job.duration<0?"松开快门结束曝光    Esc 取消":job.video()?"V 停止":"空格停止",w/2,94,13,WHITE);
            }
            if (v.mount.playing != 0 && progress==null) text("A   →   B",w/2,70,16,AMBER);
            if (timer > 0) text(Integer.toString(timer),w/2,h/2-75,48,WHITE);
            if (note != null && !(v.kit.body==CameraKit.Body.INSTANT && InstantPrint.frame(now)>=0))text(note,w/2,v.menu?78:af.manual()||v.display==1?h-125:h-88,17,WHITE);
            if(panel!=0)g.setComposite(AlphaComposite.SrcOver.derive(1-.75f*(1-fade)*(1-fade)));
            if(v.filters.open)v.filters.paint(g,v,w,h);
            if(v.flash.open)v.flash.paint(g,v,w,h);
            if(v.handMeter.open)v.handMeter.paint(g,v,w,h);
            if (v.menu) quick(v,hover);
            if(v.picker!=null)picker(v,pickHit(v,mx,my));
            if(v.kit.body==CameraKit.Body.INSTANT && !v.equipment.open && !v.settings.open && !v.menu)InstantPrint.paint(g,w,h,now);
            if(v.folders.open)v.folders.paint(g,w,h);
            if(v.colorPanel.open)v.colorPanel.paint(g,v,h);
            if(v.hub)v.guide.paint(g,v,w,h,(int)((double)mx*w/v.width)-w/2,(int)((double)my*h/v.height)-h/2);
            else if (v.help) help(v);
            if(v.settings.open) {
                g.translate((w-740)/2,(h-470)/2);
                v.settings.paint(g);
            }
            if (v.equipment.open) {
                g.translate((w-740)/2,(h-470)/2);
                v.equipment.paint(g,hover,v);
            }
            g.setComposite(AlphaComposite.SrcOver);
            if(v.album.open)v.album.paint(g,w,h);
            if(v.signing!=null){
                box(w/2-265,h/2-70,530,140,new Color(38,36,32,250));
                text("相纸签名    /    最多 18 字",w/2,h/2-41,16,AMBER);
                text(v.signing+"_",w/2,h/2,22,WHITE);
                text("左键 / Enter 保存    右键 / Esc 取消    清空可移除签名",w/2,h/2+44,14,DIM);
            }
            g.dispose();
            int[] pixels = ((DataBufferInt)surface.getRaster().getDataBuffer()).getData();
            var dest = texture.getPixels().getPixelBytes().order(java.nio.ByteOrder.nativeOrder()).asIntBuffer();
            for (int pixel : pixels) dest.put((pixel & 0xff00ff00) | (pixel & 255)<<16 | (pixel>>16 & 255));
            texture.upload();
            state = hash; dirty = false;
        }
        gui.blit(RenderPipelines.GUI_TEXTURED,ID,0,0,0f,0f,v.width,v.height,v.width,v.height);
        if(v.kit.body==CameraKit.Body.FILM && (v.mechanism.black(now) || v.mechanism.lifted(now)))gui.fill(0,0,v.width,v.height,0xff030303);
        else if (v.flashUntil > now) gui.fill(0,0,v.width,v.height,0x99000000);
    }

    private void box(int x,int y,int width,int height,Color color) {
        g.setColor(color); g.fillRoundRect(x,y,width,height,5,5);
    }
    private void text(String s,int x,int y,int size,Color color) {
        g.setFont(new Font("SansSerif",Font.BOLD,size));
        var fm = g.getFontMetrics();
        int left = x-fm.stringWidth(s)/2, baseline = y+(fm.getAscent()-fm.getDescent())/2;
        if (color != BLACK) { g.setColor(new Color(0,0,0,190)); g.drawString(s,left+1,baseline+1); }
        g.setColor(color); g.drawString(s,left,baseline);
    }
    private void monitor(Viewfinder v){
        int mode=v.session.ae.monitor;
        if(mode>=4 && mode<=6){
            int x=w-294,y=126;
            box(x-8,y-30,272,168,PANEL);
            text("输入 RGB · "+Exposure.MONITORS[mode],x+128,y-15,13,WHITE);
            g.drawImage(v.histogram.scope,x,y,null);return;
        }
        if(v.session.ae.monitor==1){
            int[] palette={0x5c0aac,0x1242f0,0x1fc751,0xff82ab,0xffd605,0xfa0f08};
            String[] labels={"0–5","5–15","42–49","61–70","90–97","97+"};
            int x=w/2-157;box(x-6,101,324,35,PANEL);
            for(int i=0;i<palette.length;i++){
                g.setColor(new Color(palette[i]));g.fillRect(x+i*52,106,50,7);
                text(labels[i],x+i*52+25,124,12,WHITE);
            }
        }else {
            String label=v.session.ae.monitor==3?"阴影 < 7.5%":!v.pass.rawGuide?"RAW 监看暂停":mode==7?"溢出 · RGB 通道":"RAW 溢出 · 品红";
            box(w/2-95,104,190,27,PANEL);text(label,w/2,118,14,WHITE);
        }
    }
    private void groundGlass(double ratio) {
        int fw=(int)Math.min(w,h*ratio),fh=(int)Math.min(h,w/ratio);
        int left=(w-fw)/2,top=(h-fh)/2;
        g.setStroke(new BasicStroke(1));
        // A dark groove and a fine highlight remain visible against sky and shadows.
        for(int d=0;d<=1;d++){
            g.setColor(d==0?new Color(24,19,12,108):new Color(255,246,218,65));
            for(int i=1;i<=2;i++){
                int x=left+fw*i/3+d,y=top+fh*i/3+d;
                g.drawLine(x,top,x,top+fh-1);
                g.drawLine(left,y,left+fw-1,y);
            }
            g.drawLine(w/2-12,h/2+d,w/2+12,h/2+d);
            g.drawLine(w/2+d,h/2-12,w/2+d,h/2+12);
        }
    }
    private void brightLines(Viewfinder v){
        // A finder window 36 mm left and 18 mm above the taking lens.
        double span=v.horizontalSpan()*Math.max(.1,v.session.af.plane);
        int dx=(int)Math.round(Math.min(w*.06,w*.036/span));
        int dy=(int)Math.round(Math.min(h*.06,w*.018/span));
        int fw=(int)Math.min(w,h*v.cropRatio()),fh=(int)Math.min(h,w/v.cropRatio());
        // Only existing overscan is visible. Keep the marks on screen on narrow crops.
        int inset=Math.max(3,Math.min(fw,fh)/50);
        int left=(w-fw)/2+Math.min(dx,(w-fw)/2+inset-2);
        int top=(h-fh)/2+Math.min(dy,(h-fh)/2+inset-2);
        int len=Math.min(fw,fh)/8;
        for(int sign:new int[]{-1,1})for(int vertical:new int[]{-1,1}){
            int x=left+(sign<0?inset:fw-inset),y=top+(vertical<0?inset:fh-inset);
            for(int stroke:new int[]{4,2}){
                g.setStroke(new BasicStroke(stroke));
                g.setColor(stroke==4?new Color(15,12,6,135):new Color(255,248,206,222));
                g.drawLine(x,y,x-sign*len,y);
                g.drawLine(x,y,x,y-vertical*len);
            }
        }
        g.setStroke(new BasicStroke(1));
        text(Math.round(v.mm())+" mm",left+fw/2,Math.max(56,top+inset+12),13,WHITE);
    }
    private void frame(Viewfinder v,long now) {
        if(v.rf() && v.finderPower()==1)brightLines(v);
        if(v.slr() && v.display==0 && !v.menu)
            text((v.stopDown?"K 收起景深预览":"K 景深预览")+(v.mirrorLock?"   预升 0.6s":""),w/2,57,13,DIM);
        if(v.videoFraming() && v.cine.guide!=0 && !v.menu){
            int fw=(int)Math.min(w,h*v.cropRatio()),fh=(int)Math.min(h,w/v.cropRatio());
            g.setColor(new Color(255,245,215,150));
            g.setStroke(new BasicStroke(1));
            if(v.cine.guide==3){
                for(int n=8;n<=9;n++)g.drawRect((w-fw*n/10)/2,(h-fh*n/10)/2,fw*n/10,fh*n/10);
            }else{
                double ratio=v.cine.guide==1?1.85:2.39;
                int gw=(int)Math.min(fw,fh*ratio),gh=(int)Math.min(fh,fw/ratio);
                g.drawRect((w-gw)/2,(h-gh)/2,gw,gh);
            }
        }
        if(v.waist() && v.finderPower()==1 && !v.menu && !v.help && v.display!=3)groundGlass(v.cropRatio());
        if (v.session.grid && v.kit.digital()) {
            g.setColor(new Color(255,255,255,83));
            g.setStroke(new BasicStroke(1));
            int fw=(int)Math.min(w,h*v.cropRatio()),fh=(int)Math.min(h,w/v.cropRatio());
            int l=(w-fw)/2,t=(h-fh)/2;
            switch(v.session.ae.guide){
                case 2 -> {g.drawLine(l,t,l+fw,t+fh);g.drawLine(l,t+fh,l+fw,t);}
                case 3 -> {g.drawLine(w/2,t,w/2,t+fh);g.drawLine(l,h/2,l+fw,h/2);}
                case 4 -> g.drawRect(l+fw/20,t+fh/20,fw-fw/10,fh-fh/10);
                default -> {
                    double fraction=v.session.ae.guide==1?.381966:1./3;
                    for(double f:new double[]{fraction,1-fraction}){
                        int px=l+(int)(f*fw),py=t+(int)(f*fh);
                        g.drawLine(px,t,px,t+fh);g.drawLine(l,py,l+fw,py);
                    }
                }
            }
        }
        Focus af=v.session.af;
        boolean zoom=af.zoom!=0 && !v.menu && !v.help;
        int x=Math.round((zoom?af.screen(af.x):af.x)*w), y=Math.round((1-(zoom?af.screen(af.y):af.y))*h);
        if(v.waist())x=w-x;
        if(!v.kit.digital() || v.kit.action() || af.occluded())return;
        int rw=af.tracking()&&!zoom?Math.clamp(Math.round(af.frameW*w/2),20,180):26;
        int rh=af.tracking()&&!zoom?Math.clamp(Math.round(af.frameH*h/2),16,135):19;
        if (!zoom && !af.manual() && af.area.span>0 && !af.tracking()) {
            int size=Math.round(af.area.span*h*.5f);
            if(af.area==Focus.Area.ZONE || af.area==Focus.Area.EXPAND) {
                g.setColor(new Color(255,255,255,145));g.drawRect(x-size,y-size,2*size,2*size);
            } else rw=rh=size;
        }
        Color color=switch(af.state) {
            case LOCK -> GREEN;
            case MOVING, SEEK -> AMBER;
            case LOST -> RED;
            case MANUAL -> WHITE;
        };
        for (int layer=0;layer<2;layer++) {
            g.setStroke(new BasicStroke(layer==0 ? 4 : 2));
            g.setColor(layer==0 ? PANEL : color);
            for (int sx : new int[]{-1,1}) for (int sy : new int[]{-1,1}) {
                g.drawLine(x+sx*rw,y+sy*rh,x+sx*(rw-12),y+sy*rh);
                g.drawLine(x+sx*rw,y+sy*rh,x+sx*rw,y+sy*(rh-10));
            }
        }
        g.fillOval(x-2,y-2,4,4);
        if (!v.menu && !v.help && v.display<2) {
            String label=(af.tracking()?af.kind+"  ":af.holdingPoint()&&af.mode==Focus.Mode.CONTINUOUS?"点  ":"")+af.distance();
            if (af.state==Focus.State.LOST) label="失焦";
            if (af.state==Focus.State.LOCK && af.mode!=Focus.Mode.CONTINUOUS) label="LOCK  "+label;
            if (zoom) label=af.magnification()+"×   "+label;
            int ty=y-rh-16<60 ? y+rh+16 : y-rh-16;
            text(label,Math.clamp(x,85,w-85),Math.clamp(ty,63,h-65),15,color);
            if (af.manual() || v.display==1) distanceScale(v);
        }
    }

    private void distanceScale(Viewfinder v) {
        int center=w/2,y=h-83;
        box(center-146,y-21,292,36,PANEL);
        float[] marks={.2f,1,3,10,30,100,10000};
        String[] labels={".2","1","3","10","30","100","∞"};
        double d=Math.max(v.session.af.minimum,v.session.af.plane);
        double f=v.mm()/1000., hyper=f*f/(v.aperture()*v.sensorWidth()/1_200_000.);
        double near=hyper*d/(hyper+d-f), far=d>=hyper+f?10000:hyper*d/(hyper-d+f);
        g.setColor(new Color(100,228,154,145));
        int a=scaleX(center,near),b=scaleX(center,far);
        // A horizontal distance scale cannot represent the wedge of a tilted focal plane.
        if(!v.tiltLens() || v.session.optics.tiltX==0 && v.session.optics.tiltY==0)g.fillRect(a,y,Math.max(2,b-a),5);
        for(int i=0;i<marks.length;i++) {
            int p=scaleX(center,marks[i]);
            g.setColor(DIM);g.drawLine(p,y,p,y+6);text(labels[i],p,y-10,12,DIM);
        }
        g.setColor(AMBER);g.fillRect(scaleX(center,d)-1,y-1,3,12);
    }
    private static int scaleX(int center,double d) {
        return center-127+(int)Math.round(254*Math.clamp(Math.log(d/.2)/Math.log(500/.2),0,1));
    }

    private void instruments(Viewfinder v,String rec,int hover) {
        if(!v.kit.digital()) {
            boolean instant=v.kit.body==CameraKit.Body.INSTANT;
            Color accent=instant?new Color(255,240,202):AMBER;
            box(16,14,300,37,PANEL);
            text(v.kit.stock().name+"    ISO "+v.iso(),166,33,16,accent);
            if(!instant && !v.menu){
                box(16,57,300,34,PANEL);
                String meter=v.kit.filmAutoMeter?v.kit.meterName()+(v.session.ae.locked?"  AE-L":"")+"   J 测光表":"机内表关闭   ·   J 取出测光表";
                text(meter,166,74,15,hover==METER?WHITE:accent);
                text(CameraKit.SCREENS[v.kit.screen]+"    "+v.session.af.distance()+"    滚轮调焦",w/2,h-75,14,accent);
                if(v.hasLoupe()){
                    boolean raised=v.finderPower()>1;
                    box(16,102,156,41,hover==LOUPE?AMBER:PANEL);
                    Color ink=hover==LOUPE?BLACK:raised?AMBER:WHITE;
                    g.setColor(ink);
                    g.setStroke(new BasicStroke(3));
                    int tip=raised?112:133;
                    g.drawLine(32,123,45,tip);
                    g.fillOval(41,tip-4,9,9);
                    g.fillOval(27,118,10,10);
                    g.setStroke(new BasicStroke(1));
                    String label=v.waist()?(raised?"收起放大镜":"翻起 4× 镜"):(raised?"恢复原倍率":"黄斑 2×");
                    text("Z  "+label,110,123,14,ink);
                }
                text(v.kit.finderLabel(),w/2,32,16,AMBER);
            }
            box(w-228,14,212,37,PANEL);
            text((instant?"相纸  ":v.kit.gate.title+"   ")+v.kit.remaining()+" / "+v.kit.capacity(),w-122,33,16,accent);
            if(!instant && !v.menu){
                long now=System.nanoTime();boolean winding=v.mechanism.winding(now);
                boolean needs=v.kit.needsWind();
                box(w-228,56,212,38,PANEL);
                String state=v.kit.remaining()==0?"卷尾 · X 换卷":winding?"过片中":needs?"V   过片上弦":v.kit.manualWind?"已上弦":"自动过片";
                text(state,w-144,75,15,needs?AMBER:WHITE);
                g.setColor(needs?AMBER:DIM);g.setStroke(new BasicStroke(3));
                double a=winding?Math.sin(v.mechanism.progress(now)*Math.PI)*1.85-.8:-.8;
                g.fillOval(w-61,71,8,8);g.drawLine(w-57,75,w-57+(int)(18*Math.cos(a)),75+(int)(18*Math.sin(a)));
            }
            box(w/2-180,h-53,360,39,PANEL);
            text(instant?"65mm  F8":v.value(MODE)+"   "+v.value(SHUTTER),w/2-118,h-33,17,WHITE);
            text("EV  "+v.value(EV),w/2,h-33,17,hover==EV.ordinal()?GREEN:accent);
            text(instant?"固定泛焦":v.focalLabel()+"mm  "+v.value(APERTURE),w/2+116,h-33,16,WHITE);
            if(!v.menu) {
                String[] labels={"器材",v.kit.quickLabel(),"菜单"};int[] ids={BAG,FN,MENU};
                for(int i=0;i<3;i++) {
                    int y=h/2+(i-1)*48;
                    box(w-89,y-20,76,40,hover==ids[i]?accent:PANEL);
                    text(labels[i],w-51,y,17,hover==ids[i]?BLACK:WHITE);
                }
            }
            return;
        }
        g.setPaint(new GradientPaint(0,0,new Color(0,0,0,175),0,88,new Color(0,0,0,0)));
        if(v.kit.action() && !v.menu){
            g.fillRect(0,0,w,88);
            text("ACTION   /   "+v.session.dial.title,112,31,17,AMBER);
            var rig=v.actionRig;
            text(ActionRig.FIELD[rig.field]+"   ·   "+ActionRig.STEADY[v.session.timing.stabilization]+"   ·   "+(rig.horizon?"水平锁定":"自由")+"   ·   "+rig.label(),172,60,14,WHITE);
            text(v.focalLabel()+" mm    "+v.value(APERTURE)+"    "+v.value(SHUTTER)+"    ISO "+v.iso(),w/2,h-32,18,WHITE);
            text("/ 常用    Tab 控制中心    X PRO    B 机身",w-177,31,15,WHITE);
            text(v.videoFraming()?"P 切机位   V 录像   F9 "+VideoFrame.NAMES[v.capture.videoAspect()]:"固定泛焦   P / Shift+P 切机位   V 录像",w-177,60,14,DIM);return;
        }
        g.fillRect(0,0,w,88);
        box(18,12,40,34,hover==MODE.ordinal()?AMBER:WHITE);
        text(v.value(MODE),38,29,v.session.ae.mode==Exposure.Mode.AUTO?12:25,BLACK);
        if(v.session.ae.locked) text("AE-L",120,67,15,AMBER);
         if(v.tiltLens() && !v.menu){
             text((v.kit.lens==LensSpec.TILT50?v.session.optics.tiltOnlyMovements():v.session.optics.movements())+"     Shift+K 景深",w/2,116,14,AMBER);
             text(v.kit.lens==LensSpec.TILT50?"Shift + 方向键：倾斜焦平面    Ctrl + 左右：旋转倾斜轴    Home：归零":"方向键：平移    Shift + 方向键：倾斜焦平面    Home：归零",w/2,138,12,DIM);
         }
        if(v.session.ae.zebra!=0) text("ZEBRA "+Exposure.ZEBRA[v.session.ae.zebra],208,67,14,AMBER);
        g.setStroke(new BasicStroke(2));
        if(v.session.dial==CameraMenu.Dial.PHOTO) {
            g.setColor(WHITE); g.drawRoundRect(73,21,29,18,4,4); g.fillRect(79,16,13,6); g.drawOval(82,24,10,10);
            text(v.value(DRIVE),123,29,17,WHITE);
        } else text(v.session.dial==CameraMenu.Dial.MOVIE?"MOVIE":v.session.timing.slowQuick?"S&Q":"S&Q TL",103,29,15,AMBER);
        g.drawLine(145,18,145,40);
        text(v.session.af.mode.label,185,29,18,hover==AF?AMBER:WHITE);
        g.drawRect(222,19,29,20); g.fillRect(232,25,9,8);
        if (w>850) text("W  "+v.value(WB),302,29,16,hover==WB.ordinal()?AMBER:WHITE);
        if(v.focusBand && !v.menu)text("DOF",55,67,14,GREEN);
        else if(v.session.af.peaking && !v.menu) text("PEAK",55,67,14,RED);
        String file = rec==null && v.session.dial==CameraMenu.Dial.PHOTO?v.value(FORMAT):(v.kit.log?v.kit.curve==CameraCurve.SONY?"S-Log3 ":v.kit.curve.id+" ":"H.264   ")+v.kit.fps+"p";
        box(w-180,15,160,29,PANEL); text(file,w-100,29,file.length()>12?14:17,WHITE);
        text("F5  "+v.value(LOOK),w-235,29,15,hover==LOOK.ordinal()?AMBER:WHITE);
        if(!v.menu && !v.help && v.display==0){
            String framing=v.videoFraming()?(v.capture.filming()?"   ":"   F9 ")+VideoFrame.NAMES[v.capture.videoAspect()]:"   F9 "+TimedDrive.ASPECTS[v.session.timing.aspect];
            text("Q/E 横滚  "+String.format(java.util.Locale.ROOT,"%+.1f°",v.mount.bank)+framing+"   Z 放大",w-171,66,13,hover==PORTRAIT?AMBER:DIM);
        }
        if (rec != null) { g.setColor(RED); g.setStroke(new BasicStroke(5)); g.drawRect(2,2,w-4,h-4); }
        if (!v.menu) {
            box(w-74,h/2+71,57,34,hover==MENU?AMBER:PANEL);
            text("MENU",w-46,h/2+88,14,hover==MENU?BLACK:WHITE);
            String[] buttons = {v.kit.layout.quick+" X","DISP D","?","镜头 L","器材 B"};
            for (int i=0;i<buttons.length;i++) {
                int cy=h/2+(i>=3?44*(1-i):-44+44*i);
                boolean over = hover==FN-i;
                box(w-74,cy-17,57,34,over?AMBER:PANEL);
                text(buttons[i],w-46,cy,i==2?18:13,over?BLACK:WHITE);
            }
        }
        g.setPaint(new GradientPaint(0,h-78,new Color(0,0,0,0),0,h,new Color(0,0,0,218)));
        g.fillRect(0,h-78,w,78);
        int y=h-29;
        text(v.value(SHUTTER),w/10,y,27,hover==1?AMBER:WHITE);
        text(v.value(APERTURE),w/4,y,25,v.session.ae.fixedIris()||hover==2?AMBER:WHITE);
        int pitch=Math.min(13,w/90), center=w/2;
        for(int i=-9;i<=9;i++) {
            int x=center+i*pitch;
            g.setColor(WHITE);g.setStroke(new BasicStroke(i==0?2:1));
            g.drawLine(x,y,x,y+(i%3==0?9:5));
            if(i%3==0) text(i>0?"+"+i/3:Integer.toString(i/3),x,y-12,13,WHITE);
        }
        int cursor=center+Math.clamp(Math.round((v.exposure()-v.meter())*3),-9,9)*pitch;
        g.setColor(AMBER);g.fillPolygon(new int[]{cursor-6,cursor+6,cursor},new int[]{y+18,y+18,y+9},3);
        text("ISO",w*3/4-26,y,14,WHITE);
        text(v.value(ISO),w*3/4+29,y,24,hover==3?AMBER:WHITE);
        text(v.focalLabel()+"mm",w*92/100,y,18,WHITE);
    }

    private void metering(Viewfinder v) {
        int x=24,y=h-148;
        String signal=v.histogram.linear?(v.session.ae.signal==2?"高光":"线性"):"显示";
        text((v.kit.meter==3 && v.session.ae.mode!=Exposure.Mode.AUTO?"":signal+" · ")+(v.kit.meter==3 && v.session.ae.mode==Exposure.Mode.AUTO?"平均测光":v.kit.meterName()),x+100,y-14,16,WHITE);
        if(Double.isFinite(v.histogram.sceneSpan))
            text(String.format(java.util.Locale.ROOT,"P1–P99   %.1f EV",v.histogram.sceneSpan),x+100,y-36,15,WHITE);
        box(x,y,204,78,PANEL);
        g.setStroke(new BasicStroke(1));
        g.setColor(new Color(255,255,255,68));
        for (int i=0;i<5;i++) g.drawLine(x+6+i*48,y+6,x+6+i*48,y+71);
        if(v.session.ae.rgb && v.kit.digital()){
            Color[] colors={RED,GREEN,new Color(96,168,255)};
            for(int c=0;c<3;c++){
                int[] bins=v.histogram.rgb[c];double peak=Math.sqrt(Math.max(1,Arrays.stream(bins).max().orElse(1)));
                g.setColor(colors[c]);
                for(int i=0;i<64;i++){int bar=(int)(Math.sqrt(bins[i])*21/peak);g.fillRect(x+6+3*i,y+24+c*24-bar,3,bar);}
            }
        }else {
            int[] bins = v.histogram.bins;
            double peak = Math.sqrt(Math.max(1,Arrays.stream(bins).max().orElse(1)));
            for (int i=0;i<64;i++) {
                int bar=(int)(Math.sqrt(bins[i])*64/peak);
                g.setColor(i==63?RED:WHITE); g.fillRect(x+6+3*i,y+71-bar,3,bar);
            }
        }
        g.setColor(WHITE);g.drawLine(w/2-143,h/2,w/2-65,h/2);g.drawLine(w/2+65,h/2,w/2+143,h/2);
        var old=g.getTransform();
        g.rotate(Math.toRadians(v.mount.bank),w/2,h/2);
        g.setStroke(new BasicStroke(3));g.setColor(Math.abs(v.mount.bank)<1?GREEN:AMBER);
        g.drawLine(w/2-119,h/2,w/2-45,h/2);g.drawLine(w/2+45,h/2,w/2+119,h/2);
        g.setTransform(old);
        text(Math.round(v.mount.bank)+"°",w/2,h/2+50,17,WHITE);
    }

    private void picker(Viewfinder v,int hover){
        var edit=v.picker;int cx=w/2,cy=h/2;
        g.setColor(new Color(0,0,0,125));g.fillRect(0,0,w,h);
        box(cx-202,cy-162,404,324,new Color(12,16,20,250));
        text(edit.name(),cx,cy-135,18,WHITE);
        for(int i=-2;i<=2;i++){
            int n=v.draft+i,y=cy+i*42;
            if(n<edit.min() || n>edit.max())continue;
            box(cx-188,y-20,376,40,i==0?AMBER:hover==n?new Color(70,78,88):new Color(36,41,46));
            text(edit.option().apply(n),cx,y,17,i==0?BLACK:WHITE);
            if(n==edit.current())text("✓",cx+161,y,17,i==0?BLACK:AMBER);
        }
        text("滚轮 / ↑↓ 选择    左键 / 空格 / Enter 确认    右键取消",cx,cy+133,14,DIM);
    }
    private void quick(Viewfinder v,int hover) {
        int x=(w-700)/2,y=h-235;
        if(v.page==0) {
            box(x-5,h-276,706,32,PANEL);
            text("Fn    点击 / Enter 选项    滚轮直调    Shift + ← / → 换项目    Shift + R 复位    右键返回",x+348,h-260,14,DIM);
            box(x-5,y-5,706,170,new Color(4,6,8,215));
            for(int i=0;i<12;i++) {
                int l=x+i%6*116,top=y+i/6*80;
                boolean active=(hover>=0?hover:v.selected)==i;
                var item=v.controls.item(v,i);
                var s=item.dial();
                String title=s==null?item.title:s.title;
                String value=v.controls.value(v,item);
                if(v.session.dial!=CameraMenu.Dial.PHOTO) {
                    if(s==DRIVE) {title="记录帧速率";value=v.kit.fps+"p";}
                    if(s==FORMAT) {title="文件格式";value=v.kit.log?v.kit.curve.id:"MP4";}
                } else if(s==DRIVE) value=v.session.timing.stack!=TimedDrive.Stack.OFF?v.session.timing.stack.title:v.session.timing.intervalPhotos?"INT":v.session.timing.burst!=0?"连拍 "+value:v.session.drive==0?"单张":"自拍 "+value;
                box(l+1,top+1,114,78,active?AMBER:new Color(41,45,50,225));
                text(title,l+58,top+21,14,active?BLACK:DIM);
                text(value,l+58,top+53,value.length()>9?12:value.length()>5?16:20,active?BLACK:WHITE);
            }
            return;
        }
        box(x-6,y-43,712,38,PANEL);
        box(x+106*v.page,y-40,104,30,AMBER);
        if(v.kit.digital()) {
            text(v.kit.quickLabel()+"  拍摄", x+52,y-25,15,v.page==0?BLACK:WHITE);
            text("L  镜头", x+158,y-25,15,v.page==1?BLACK:WHITE);
            text("O  光学", x+264,y-25,15,v.page==2?BLACK:WHITE);
        } else text(v.kit.body.label,x+82,y-25,16,WHITE);
        text("J  对焦", x+370,y-25,15,v.page==3?BLACK:WHITE);
        text(v.page==1 || v.page==2 ? v.session.optics.spikes()+" 道衍射芒    R 重置    Tab 菜单" : "触控选焦    R 重置    Tab 菜单", x+565,y-25,14,DIM);
        box(x-6,y-6,712,172,new Color(4,6,8,213));
        for (var s : values()) {
            int i=s.ordinal(), l=x+i%5*140, top=y+i/5*80;
            boolean active = (hover>=0 ? hover : v.selected)==i;
            box(l+1,top+1,138,78,active?AMBER:new Color(41,45,50,225));
            String title = v.page==2 ? Optics.Glass.values()[i].title : v.page==1 ? Optics.Control.values()[i].title : s.title;
            String value = v.page==2 ? v.session.optics.glassValue(i) : v.page==1 ? v.session.optics.value(i,v) : v.value(s);
            if(v.page==3) {
                title=new String[]{"对焦模式","对焦区域","识别目标","跟踪灵敏度","AF 过渡速度","手动对焦环","峰值对焦","放大检查","焦点位置","重新对焦"}[i];
                value=new String[]{v.session.af.mode.label,v.session.af.area.label,v.session.af.target.label,new String[]{"1 锁定","2","3 标准","4","5 灵敏"}[v.session.af.sensitivity],
                        new String[]{"即时","标准","平滑"}[v.session.af.motor],v.session.af.distance(),v.session.af.peaking?"红色":"OFF",v.session.af.magnification()+"×","回中","AF-ON"}[i];
            }
            if (value.length()>13) value = value.substring(0,12)+"…";
            text(title,l+70,top+21,15,active?BLACK:DIM);
            text(value,l+70,top+53,value.length()>9?13:value.length()>5?17:22,active?BLACK:WHITE);
        }
    }

    private void help(Viewfinder v) {
        int x=w/2, y=h/2;
        box(x-350,y-195,700,390,new Color(8,12,17,239));
        text("ONE MCOO IN TIME     /     操作指南",x,y-158,21,AMBER);
        if(v.kit.action()){
            text("运动相机    /    ACTION",x,y-90,20,WHITE);
            text("鼠标转向   WASD 移动   空格跳跃   滚轮变焦",x,y-35,17,WHITE);
            text("左键或 Enter 拍摄   固定泛焦   V 录像",x,y+10,17,WHITE);
            text("G 视角    K 防抖    H 地平线    P / Shift+P 切机位",x,y+55,17,WHITE);
            text("Tab 控制中心    X PRO    B 机身    Esc 退出",x,y+97,17,WHITE);
            text("按任意键返回",x,y+156,15,DIM);return;
        }
        if(!v.kit.digital()) {
            text(v.kit.body.label+"   /   "+v.kit.stock().name,x,y-93,20,WHITE);
            text("空格 拍摄     X 更换"+v.kit.quickLabel()+"     Tab 菜单     B 器材库",x,y-30,17,WHITE);
            text("右拖 取景    [ / ] 曝光补偿    T 自拍    D 隐藏信息",x,y+12,17,WHITE);
            text(v.film()?"滚轮 手动对焦    A 光圈    −/+ 快门    J 手持测光表":"固定泛焦   65mm F8    ·    1:1 相纸    Backspace 相纸相册",x,y+54,17,WHITE);
            if(v.film())text("Y 画幅    I / W 对焦屏    Z 放大镜    K 景深    V 过片    Backspace 已完成胶卷",x,y+96,16,AMBER);
            text("按任意键返回",x,y+156,15,DIM);return;
        }
        String[] keys={"空格   拍摄      V   录像", "D   DISP      X   "+v.kit.layout.quick+" 快捷设置", "滚轮   焦距      右拖   转动相机", "中键拖动   平移      按住滚动   前后", "左键   对焦      Q / E   横滚", "1 / 2   保存机位      P   回放", "M   曝光模式      I   "+(v.kit.layout==CameraKit.Layout.NIKON?"i 菜单":"感光度"), "A   光圈      [ / ]   曝光补偿", "W   白平衡      C   风格", "T   自拍      F   格式", "G   网格      H   隐藏", "Y   照片/视频/S&Q    Tab   MENU"};
        for(int i=0;i<keys.length;i++) text(keys[i],x+(i%2==0?-167:167),y-103+i/2*41,16,WHITE);
        text("Backspace 回放    F9 横竖幅    Shift + Q/E 微调横滚    U 锁测光    ` 斑马纹",x,y+126,15,AMBER);
        text("F4 闪光灯    F10 滤镜    J 对焦    K 峰值    Shift+K 景深    Z 放大    Home 回中",x,y+156,15,DIM);
    }
}
