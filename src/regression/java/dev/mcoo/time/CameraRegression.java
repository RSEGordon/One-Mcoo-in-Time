package dev.mcoo.time;

import java.util.Arrays;
import java.util.Properties;
import java.nio.file.Files;
import dev.mcoo.time.render.ShaderSource;

/** Numerical and persistence contracts from 0.1.9, run by Gradle test and check. */
public final class CameraRegression {
    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static void exposure() {
        var paper=Exposure.instant(800,0);
        check(paper.iso()==800 && paper.stop()==CameraSession.F8 && CameraSession.SPEEDS[paper.speed()]==500,"Instant average meter");
        check(CameraSession.SPEEDS[Exposure.instant(800,1).speed()]==250,"Instant compensation");
        check(CameraSession.SPEEDS[Exposure.instant(800,12).speed()]==1,"Instant shutter limit");
        check(Exposure.finderEv(2,2,false)==0 && Exposure.finderEv(16,2,false)==-.32f
                && Exposure.finderEv(16,2,true)==-.1f,"Optical screen gain");
        check(Math.abs(CameraSession.INSTANT_FOCUS-5.34625)<.001,"Instant hyperfocal");
        var meter = new Exposure();
        float[] stops = {0, 2, 2.8f, 4, 5.6f, 8, 16};
        double[] speeds = {0, 1, 15, 30, 60, 125, 250, 500, 1000};
        check(meter.solve(stops,speeds,1,3,1,50,100,0).speed()==6,"reference f/4 ISO100");
        check(meter.solve(stops,speeds,1,3,1,50,100,1).speed()==5,"+1 EV doubles exposure");
        var dial=CameraSession.SPEEDS;
        check(dial[meter.solve(stops,dial,1,6,1,50,100,8,1).speed()]==1./15,"film long AE");
        check(dial[meter.solve(stops,dial,1,6,1,50,100,8).speed()]==1,"digital AE limit");
        meter.mode=Exposure.Mode.M;
        check(meter.solve(stops,speeds,1,4,5,50,320,-4).equals(new Exposure.Reading(4,5,320)),"manual exposure drift");
        meter.autoIso=true;meter.maxIso=Exposure.BASE+3;
        check(meter.solve(stops,speeds,1,6,8,50,320,3).iso()==200,"auto ISO ceiling");
    }

    private static void memory() {
        var p=new Properties();
        p.setProperty("memory.PHOTO.customK","3200");
        p.setProperty("memory.PHOTO.tint","-99");
        p.setProperty("memory.PHOTO.sensor","obsolete");
        var photo=new CameraMemory(p,"PHOTO");
        var movie=new CameraMemory(p,"MOVIE");
        var ae=new Exposure();ae.restore(photo);
        check(ae.customK==3200 && ae.tint==-15 && ae.sensor==0,"field-level config recovery");
        ae.customK=6500;ae.store(movie);ae.restore(photo);
        check(ae.customK==3200 && movie.get("customK",0,2000,12000)==6500,"independent banks");
    }

    private static void phoneCamera() {
        check(Arrays.equals(PhoneLayout.stops(14,600),new int[]{14,24,48,84,240}),"phone focal lengths");
        for (var lens : LensSpec.values()) {
            int previous=0;
            for (int mm : PhoneLayout.stops(lens.min,lens.max)) {
                check(mm>previous && mm>=lens.min && mm<=lens.max,"unreachable phone zoom stop");
                previous=mm;
            }
        }
        for (int[] size : new int[][]{{1920,851},{1280,720},{854,480},{720,1280},{1024,768},{2400,1080},
                {640,641},{640,640},{851,1920},{480,854},{768,1024},{3440,1440}}) {
            int w=size[0],h=size[1];
            var window=new java.awt.Rectangle(w,h);
            for (double r : new double[]{1,4./3,16./9,Math.max(w,h)/(double)Math.min(w,h)}) {
                var l=new PhoneLayout(w,h,w>=h?r:1/r);
                var frame=l.frame();
                check(window.contains(frame) && Math.abs(frame.width-l.ratio*frame.height)<2,"undistorted phone preview");
                check(!l.preview(l.shutter()) && l.shutterHit(l.shutter()),"shutter inside focus area");
                check(l.landscape ? l.shutter().x>w/2 : l.shutter().y>h/2,"shutter orientation");
                if(Math.abs(l.ratio-(double)w/h)<1e-6)check(frame.equals(window),"fullscreen preview must fill the window");
                var center=l.center();
                check(center.equals(new java.awt.Point(w/2,h/2)),"phone dialogs centred on window");
                check(window.contains(l.aboutBack()) && l.inAbout(l.aboutBack()) && l.aboutBackHit(l.aboutBack())
                        && !l.aboutBackHit(center) && !l.inAbout(l.shutter()),"phone about and back targets");
                for(boolean confirm : new boolean[]{false,true}) {
                    var p=l.proButton(confirm);
                    check(window.contains(p) && p.y>center.y && (p.x>center.x)==confirm,"professional prompt order");
                    check(l.proHit(p,confirm) && !l.proHit(p,!confirm) && !l.proHit(center,confirm)
                            && !l.shutterHit(p),"professional prompt targets");
                }
                for(int i=0;i<4;i++) {
                    var p=l.ratioButton(i);
                    check(window.contains(p) && p.y>center.y && !l.shutterHit(p)
                            && (i==0 || p.x>l.ratioButton(i-1).x),"ratio picker order");
                    for(int j=0;j<4;j++)check(l.ratioHit(p,j)==(i==j),"ambiguous ratio picker");
                }
                phoneFilters(l,window);
                for(var point : new java.awt.Point[]{l.flip(),l.album(),l.more(),l.mode(0),l.mode(3),l.mode(-3),l.tool(2)}) {
                    check(window.contains(point) && !l.shutterHit(point),"phone actions overlap shutter");
                }
                var arrow=l.at(0,l.along(l.more())-7);
                check(l.moreHit(arrow) && !l.shutterHit(arrow),"arrow tip released shutter");
                for(int i=0;i<5;i++) {
                    var zoom=l.zoom(i,5);
                    check(frame.contains(zoom) && l.zoomHit(zoom,5)==i,"zoom hit outside preview");
                }
                for(double u : new double[]{.01,.25,.5,.93}) {
                    var p=new java.awt.Point(frame.x+(int)(frame.width*u),frame.y+(int)(frame.height*(1-u)));
                    var uv=l.sensor(p);
                    check(l.screen(uv.x,uv.y).equals(p),"phone focus round trip");
                    check(Math.abs(uv.x-(.5+(u-.5)*Math.min(1,l.ratio*h/w)))<.005,"full-frame focus x");
                    check(Math.abs(uv.y-(.5+(u-.5)*Math.min(1,w/(h*l.ratio))))<.005,"full-frame focus y");
                }
            }
        }
    }

    private static void phoneFilters(PhoneLayout l,java.awt.Rectangle window) {
        var tool=l.tool(2);
        check(window.contains(tool) && !l.shutterHit(tool) && !l.inFilter(tool)
                && !l.near(tool,l.tool(1),54) && l.zoomHit(tool,5)<0,"phone filter tool");
        var first=l.filterPoint(-366,-90);
        var last=l.filterPoint(366,90);
        check(window.contains(first) && window.contains(last),"phone filter panel clipped");
        // The shutter stays live while the filter panel is open. Check its nearest panel edge as well as its centre.
        var shutter=l.shutter();
        var closest=new java.awt.Point(Math.clamp(shutter.x,first.x,last.x),Math.clamp(shutter.y,first.y,last.y));
        check(!l.inFilter(shutter) && !l.shutterHit(closest),"filter panel blocks shutter");
        for(int dir:new int[]{-1,1}) {
            var next=l.filterNext(dir);
            var detail=l.filterDetail(dir);
            var action=l.filterAction(dir>0);
            check(l.inFilter(action) && l.inFilter(next) && l.inFilter(detail),"filter action outside panel");
            check((next.x-l.filterPoint(0,0).x)*dir>0 && !l.near(detail,next,44)
                    && !l.near(detail,action,50) && !l.near(next,action,50),"filter adjustments overlap");
        }
        // Film, digital, and digital with a fifth LUT tab.
        for(int count:new int[]{2,4,5})for(int i=0;i<count;i++) {
            var p=l.filterTab(i,count);
            check(l.inFilter(p) && !l.shutterHit(p)
                    && !l.near(p,l.filterAction(false),50) && !l.near(p,l.filterAction(true),50),"filter tab blocked");
            if(i>0)check(p.x-l.filterTab(i-1,count).x>247.*l.scale/count,"ambiguous filter tab");
        }
    }

    private static void crop() {
        check(VideoFrame.of(2560,1352,1).equals(new VideoFrame(80,1,2400,1350)),"16:9 center crop");
        check(VideoFrame.of(2560,1352,13).equals(new VideoFrame(902,4,756,1344)),"9:16 center crop");
        check(VideoFrame.of(1920,1080,5).equals(new VideoFrame(4,140,1912,800)),"cinema crop");
        for(int[] d:new int[][]{{2560,1352},{1352,2560},{1921,1081},{1280,720},{800,600},{641,409}}){
            for(int i=0;i<VideoFrame.NAMES.length;i++){
                var f=VideoFrame.of(d[0],d[1],i);
                check(f.x()>=0 && f.y()>=0 && f.width()+f.x()<=d[0] && f.height()+f.y()<=d[1],"video bounds");
                check(Math.abs(2*f.x()+f.width()-d[0])<=1 && Math.abs(2*f.y()+f.height()-d[1])<=1,"centered video");
                if(i==0){check(f.width()==d[0] && f.height()==d[1],"native size");continue;}
                check(f.width()==f.evenWidth() && f.height()==f.evenHeight(),"chroma alignment");
                String[] pair=VideoFrame.NAMES[i].replace("竖 ","").split(":");
                double ratio=Double.parseDouble(pair[0])/Double.parseDouble(pair[1]);
                check(Math.abs(f.ratio()/ratio-1)<.01,"video ratio "+i);
            }
        }
        var frame=StillFrame.of(6,4,1,1);
        int[] pixels=java.util.stream.IntStream.range(0,24).toArray();
        check(Arrays.equals(frame.resolve(pixels),new int[]{1,2,3,4,7,8,9,10,13,14,15,16,19,20,21,22}),"center crop");
        var reduced=StillFrame.of(2,2,0,2);
        check(Arrays.equals(reduced.resolve(new float[]{8,0,0,0,4,0,0,0,2,0,0,0}),new float[]{2,1,.5f}),"HDR linear downsample");
        int gray=reduced.resolve(new int[]{0,0xffffff,0,0xffffff})[0]&255;
        check(gray==186,"sRGB must be linearized before averaging");
    }

    private static void fieldOfView(){
        for(double window:new double[]{.5625,1,4./3,1.5,16./9,2560./1352,2.39}){
            for(double ratio:new double[]{9./16,1,4./3,1.5,16./9,2.39}){
                double visible=Math.min(1,ratio/window);
                for(var lens:LensSpec.values()){
                    double width=lens.super35()?24.9:36,height=lens.super35()?18.675:24;
                    float render=LensGeometry.renderWidth(width,height,lens.squeeze,ratio,visible);
                    for(int mm=lens.min;mm<=lens.max;mm++){
                        double span=LensGeometry.span(render,lens,mm,1)*visible;
                        if(lens==LensSpec.FISH)span*=.5;
                        double expected=Math.min(width*lens.squeeze,height*ratio)/mm;
                        check(Math.abs(span/expected-1)<1e-5,"field of view");
                    }
                }
            }
        }
    }

    private static void gallery() throws Exception {
        var root=Files.createTempDirectory("camera-catalog");
        try {
            var current=Files.createDirectory(root.resolve("Photos"));
            var previous=Files.createDirectory(root.resolve("legacy"));
            var a=current.resolve("same_DIGITAL");
            var b=previous.resolve("same_DIGITAL");
            var library=new Library(current);
            library.load(current);library.load(previous);
            library.mark(a,5,true);library.annotate(b,"previous");
            var reopened=new Library(current);
            reopened.load(previous);reopened.load(current);
            check(reopened.favorite(a) && reopened.rating(a)==5 && reopened.note(a).isEmpty(),"current catalog");
            check(!reopened.favorite(b) && reopened.note(b).equals("previous"),"legacy catalog");
            check(!reopened.sequence(b) && reopened.sequence(previous.resolve("BURST_DIGITAL/000001")),"sequence owner");
            var print=Files.writeString(current.resolve("same_DIGITAL.png"),"preview");
            var raw=Files.writeString(current.resolve("same_DIGITAL.exr"),"linear");
            var log=Files.writeString(Files.createDirectory(current.resolve("Log")).resolve("same_DIGITAL_LogC4.tif"),"log");
            var trash=reopened.archive(a);
            check(!Files.exists(print) && !Files.exists(raw) && !Files.exists(log),"group deletion");
            Files.writeString(print,"another photo");
            try{trash.restore();throw new AssertionError("restore overwrote photo");}catch(java.nio.file.FileAlreadyExistsException expected){}
            check(!Files.exists(raw) && !Files.exists(log) && Files.readString(print).equals("another photo"),"undo rollback");
            Files.delete(print);trash.restore();
            check(Files.readString(raw).equals("linear") && Files.readString(log).equals("log"),"recover companions");
            var movie=Files.writeString(current.resolve("shot.mov"),"video");
            var camera=Files.writeString(ReplayMetadata.sidecar(movie),ReplayMetadata.HEADER+"\n0,0,Flashback\n");
            var report=Files.writeString(current.resolve("shot.mov.csv"),LogRecorder.REPORT_HEADER+"\r\n24,48\n");
            var grouped=MediaTrash.video(movie);
            check(!Files.exists(movie) && !Files.exists(camera) && !Files.exists(report),"move clip reports");
            Files.writeString(camera,"new take");
            try{grouped.restore();throw new AssertionError("restore overwrote CSV");}catch(java.nio.file.FileAlreadyExistsException expected){}
            check(!Files.exists(movie) && !Files.exists(report) && Files.readString(camera).equals("new take"),"movie rollback");
            Files.delete(camera);grouped.restore();
            check(Files.readString(camera).endsWith("Flashback\n") && Files.readString(report).endsWith("24,48\n"),"recover reports");
            Files.writeString(report,"time,comment\n1,focus here\n");
            var again=MediaTrash.video(movie);
            check(Files.exists(report) && !Files.exists(movie) && !Files.exists(camera),"preserve third-party CSV");
            again.restore();
            var jpeg=AlbumShare.jpeg(new java.awt.image.BufferedImage(2000,1000,java.awt.image.BufferedImage.TYPE_INT_RGB));
            var copy=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(jpeg));
            check(copy.getWidth()==1280 && copy.getHeight()==640,"share dimensions");
        } finally {
            try(var paths=Files.walk(root)){
                for(var path:paths.sorted(java.util.Comparator.reverseOrder()).toList())Files.delete(path);
            }
        }
    }

    private static void assets(){
        for(var gate:Gate.values())check(gate.frames*gate.pitch()==gate.length(),"film pitch "+gate);
        check(Gate.FULL.length()==252 && Gate.M66.length()==720,"legacy roll units");
        check(LensSpec.TRAVEL.maximum(28)==4 && LensSpec.TRAVEL.maximum(220)==8,"zoom aperture limits");
        check(Stock.VELVIA.iso==50 && Stock.COLOR.capacity==8,"film and paper metadata");
        check(ReplayFilm.STOCKS.size()==23 && ReplayFilm.STOCKS.contains("AERO") && !new ReplayFilm("COLOR",100,100).enabled(),"film excludes instant paper");
        check(ReplayFilm.previewFrame(10,24)==12 && ReplayFilm.previewFrame(10,60)==30,"paused grain clock");
        check(new ReplayFilm("NIGHT",-1,500).equals(new ReplayFilm("NIGHT",0,200)),"film control bounds");
        for(var lens:LensSpec.values()){
            if(lens.filmMount(Gate.FULL) || lens.filmMount(Gate.M66)){
                check(McooCameraState.FILM_LENSES.contains(lens.name()),"film lens missing "+lens);
                check(Arrays.binarySearch(CameraSession.STOPS,lens.open)>0,"invalid aperture "+lens);
            }
            check(!(lens.filmMount(Gate.FULL) && lens.filmMount(Gate.M66)),"mount conflict "+lens);
        }
        check(LensSpec.BRASS85.filmMount(Gate.FULL) && LensSpec.BRASS85.swirl()>LensSpec.SWIRL.swirl(),"Petzval");
        check(LensSpec.MF120.filmMount(Gate.M67) && LensSpec.MFOPAL.bubble() && LensSpec.MF90.filmMount(Gate.XPAN),"120 bokeh");
        check(Stock.SFX.infraredProxy() && Stock.SFX.mono() && Stock.AERO.aerochrome() && Stock.REDSCALE.redscale(),"special film profiles");
        check(FilmShelf.hit(30,330,Medium.SLIDE.stocks().length)==6 && Medium.SLIDE.stocks()[6]==Stock.AERO,"Aerochrome shelf");
        for(int width:new int[]{720,800,1000,1920})for(var tab:AlbumTabs.values()){
            var box=tab.bounds(width);
            check(AlbumTabs.hit((int)box.getCenterX(),25,width)==tab,"playback tab "+tab);
        }
        check(!FilmDesk.negative(java.nio.file.Path.of("ROLL_test_CROSS_135_Kodak_Portra_400"))
                && FilmDesk.negative(java.nio.file.Path.of("ROLL_test_CROSS_135_Ektachrome_E100"))
                && FilmDesk.negative(java.nio.file.Path.of("ROLL_test_135_Kodak_Portra_400")),"archived film polarity");
        check(FilmProcess.cross(Stock.PORTRA)==FilmProcess.POSITIVE && FilmProcess.cross(Stock.E100)==FilmProcess.NEGATIVE,"cross process directions");
        for(var fixed:java.util.List.of(Stock.AERO,Stock.K64,Stock.SCALA,Stock.TRIX,Stock.COLOR))
            check(FilmProcess.cross(fixed)==FilmProcess.NORMAL,"fixed process "+fixed);
        check(Stock.ACROS.grainPitchMm()<Stock.HP5.grainPitchMm()
                && Stock.HP5.grainPitchMm()<Stock.DELTA.grainPitchMm()
                && Stock.PORTRA.grainPitchMm()<Stock.TRIX.grainPitchMm(),"grain scale by stock");
        check(Stock.NIGHT.redHalation() && Stock.CINED.redHalation() && !Stock.DAY.redHalation(),"800T red halation profile");
        check(!LensSpec.BLOOM.filmMount(Gate.FULL) && LensSpec.BLOOM.swirl()>LensSpec.SWIRL.swirl(),"digital Bloom lens");
        check(!dev.mcoo.time.render.ShaderSource.FRAGMENT.text().contains("#include"),"film shader expansion");
        for(var stock:Stock.values()) {
            var curve=stock.curve;
            if(stock.medium!=Medium.PAPER){
                check(curve.shadows()>0 && curve.highlights()>0 && Math.abs(curve.coupling())<.5,"density range "+stock);
                check(stock.mono()==(stock.medium==Medium.SILVER || stock==Stock.SCALA),"silver image "+stock);
                check(curve.paperChroma()==0,"no print grading "+stock);
            }
            check(stock.iso>0 && stock.red>0 && stock.green>0 && stock.blue>0 && stock.contrast>0 && stock.grain>=0,"film response "+stock);
            check(Math.pow(Math.max(1,10),-stock.loss)<=1,"reciprocity "+stock);
        }
        for(var lens:LensSpec.values()) for(double aspect:new double[]{1,16./9,9./16,2.39}) {
            double width=lens.super35()?24.9:36,height=lens.super35()?18.675:24;
            for(double mm:new double[]{lens.min,(lens.min+lens.max)/2.,lens.max}) {
                double f=LensCalibration.verticalFov(width,height,lens.squeeze,mm,aspect);
                double back=LensCalibration.focalFromVerticalFov(width,height,lens.squeeze,f,aspect);
                check(Math.abs(back-mm)<1e-8*Math.max(1,mm),"focal calibration "+lens);
            }
        }
        for(var shader:ShaderSource.values()){
            String text=shader.text();
            check(text.startsWith("#version 330 core") && text.contains("void main(") && !text.contains("#include"),shader.name());
        }
        check(SettingId.PHOTO.get(5)==SettingId.WB && SettingId.PHOTO.get(10)==SettingId.FOCUS,"legacy Fn map");
        check(SettingId.PHOTO.get(18)==SettingId.ASPECT && !SettingId.VIDEO.contains(SettingId.ASPECT),"video Fn bank");
    }

    private static void flash(){
        var zoom=FlashUnit.ZOOM;
        double gn=zoom.guideNumber(1);
        double quarter=Flash.energy(gn,4,100,6,1,0);
        check(Math.sqrt(quarter)==3.5,"35 mm f/4 quarter-power reference distance");
        check(Flash.energy(gn,4,100,12,1,0)*4==quarter,"manual flash power");
        check(Flash.energy(gn,8,400,6,1,0)==quarter,"flash aperture and ISO");
        check(Flash.energy(gn,4,100,6,1,1)==quarter/2,"flash ND");
        check(zoom.guideNumber(0)==23 && zoom.guideNumber(2)==31 && zoom.guideNumber(3)==35.5,"head zoom");
        check(FlashUnit.INSTANT.guideNumber(1)==11 && FlashUnit.SOFT.guideNumber(1)==6,"instant flash");
        for(var body:CameraKit.Body.values())check(FlashUnit.options(body).contains(FlashUnit.BULB)==(body==CameraKit.Body.FILM),"bulb mount");
    }

    private static void selection(){
        var free=new CropSelection(1344,756,null);
        free.begin(free.sx(0),free.sy(378));free.drag(free.sx(256),free.sy(460));free.end();
        check(free.box().equals(new CropSelection.Box(256,0,1088,756,0)),"left edge only changes width");
        free.begin(free.sx(640),free.sy(380));free.drag(-100,-100);free.end();
        check(free.box().equals(new CropSelection.Box(0,0,1088,756,0)),"pan clamps to image");
        free.preset(6);check(free.box().width()==425 && free.box().height()==756,"vertical frame");
        free.reset();check(free.box().equals(new CropSelection.Box(0,0,1344,756,0)),"reset crop");
        for(int w:new int[]{720,1280,4000})for(int h:new int[]{720,1280,3000}){
            var draft=new CropSelection(w,h,null);
            for(int i=0;i<CropSelection.NAMES.length;i++){
                draft.preset(i);var b=draft.box();
                draft.begin(draft.sx(b.x()),draft.sy(b.y()));draft.drag(172,111);draft.end();
                draft.zoom(1);var next=draft.box();
                check(next.x()>=0 && next.y()>=0 && next.x()+next.width()<=w && next.y()+next.height()<=h,"crop bounds");
                if(i!=0)check(Math.abs((double)next.width()/next.height()-(double)b.width()/b.height())<.04,"locked ratio");
                var reopened=new CropSelection(w,h,next);check(next.equals(reopened.box()),"crop re-open");
                draft.reset();
            }
        }
    }
    private static void replayExposure(){
        var key=McooCameraState.defaults();var settings=key.exposure();
        check(settings.autoIso() && settings.mode()==ReplayExposure.Mode.M && settings.angle()==180,"movie defaults");
        for(double rate:new double[]{24,25,29.97,30,50,60}){
            var r=settings.solve(key,rate,0);
            check(Math.abs(r.seconds()*rate-.5)<1e-7 && Math.abs(r.gainEv())<1e-7,"180 degree shutter");
        }
        for(double iris:new double[]{2.8,4,5.6,8}){
            var r=settings.solve(key.withExposure(iris,1./60,0,settings),30,0);
            check(Math.abs(r.iso()-400*iris*iris/16)<.01 && Math.abs(r.gainEv())<1e-6,"Auto ISO across iris pull");
        }
        var manual=new ReplayExposure(ReplayExposure.Mode.M,false,400,0,0);
        check(Math.abs(manual.solve(key,30,4).gainEv())<1e-6,"fixed controls ignore meter");
        check(Math.abs(manual.solve(key.withExposure(8,1./120,0,manual),30,0).gainEv()+3)<1e-6,"physical exposure");
        check(new ReplayExposure(ReplayExposure.Mode.M,false,400,2,180).solve(key,30,0).gainEv()==-2,"ND two stops");
        check(settings.solve(key,60,4).limited(),"ISO ceiling");
        for(var mode:ReplayExposure.Mode.values())for(boolean auto:new boolean[]{true,false}){
            var e=new ReplayExposure(mode,auto,400,0,180);
            var r=e.solve(key,30,0);
            if(mode==ReplayExposure.Mode.LEGACY)continue;
            check(Math.abs(r.gainEv())<1e-6,"neutral "+mode);
            if(mode.manualIris())check(r.aperture()==4,"fixed aperture");
            if(mode.manualTime())check(r.seconds()==1./60,"fixed shutter");
            if(e.metered())check(Math.abs(e.solve(key.withExposure(4,1./60,1,e),30,0).gainEv()-1)<1e-6,"compensate once "+mode);
        }
        var meter=new ReplayMeter();var cells=meter.pixels();
        for(int i=0;i<cells.length;i+=4){cells[i]=50;cells[i+1]=.09f;}
        check(Math.abs(meter.correction()-1)<1e-5,"grey meter");
        for(int row=4;row<=6;row++)for(int col=9;col<=12;col++)cells[4*(row*ReplayMeter.W+col)]=3;
        check(meter.distance(ReplayFocus.Area.CENTER)==50 && meter.distance(ReplayFocus.Area.WIDE)==3,"wide catches foreground");
        check(ReplayFocus.MANUAL.point(-1,2).x()==0 && ReplayFocus.MANUAL.point(-1,2).y()==1,"spot bounds");
        var spot=new ReplayFocus(ReplayFocus.Mode.CONTINUOUS,ReplayFocus.Area.SPOT,.25,.5);
        var dim=key.withExposure(4,1./100,0,new ReplayExposure(ReplayExposure.Mode.M,false,100,0,0));
        var bright=key.withExposure(8,1./400,2,new ReplayExposure(ReplayExposure.Mode.M,false,400,2,0));
        var halfway=dim.lerp(bright,.5);
        check(Math.abs(halfway.aperture()-Math.sqrt(32))<1e-6 && halfway.shutterSpeed()==1./200 &&
                halfway.exposure().iso()==200 && halfway.exposureCompensation()==1 && halfway.exposure().nd()==1,"exposure stops");
        for(var dial:new double[][]{ReplayDials.SPEED,ReplayDials.ISO,ReplayDials.iris(2.8,22)}){
            for(int i=0;i<dial.length;i++)check(ReplayDials.nearest(dial,dial[i])==i,"dial round trip");
        }
        check(ReplayDials.SPEED[ReplayDials.nearest(ReplayDials.SPEED,125)+3]==250 &&
                ReplayDials.ISO[ReplayDials.nearest(ReplayDials.ISO,100)+3]==200 &&
                ReplayDials.iris(4,16)[3]==5.6,"nominal one-stop changes");
        var middle=key.withAf(spot).lerp(key.withAf(spot.point(.75,1)),.5);
        check(middle.af().equals(spot.point(.5,.75)) && middle.focusDistance()==key.focusDistance(),"spot interpolation");
        check(key.lerp(middle,.999).af().equals(ReplayFocus.MANUAL) && key.lerp(middle,1).af().continuous(),"discrete AF mode");
        java.util.Arrays.fill(cells,0);
        check(Double.isNaN(meter.distance(ReplayFocus.Area.WIDE)),"missing wide AF depth");
        cells[4*(ReplayMeter.W*ReplayMeter.H/2)]=10000;
        check(meter.distance(ReplayFocus.Area.WIDE)==10000 && meter.distance(ReplayFocus.Area.SPOT)==10000,"sky focus");
        var cine=new McooCameraState("CINE50",50,4,10,1./60,0,manual);
        check(Math.abs(manual.solve(cine,30,0).gainEv()-2*Math.log(1.2/1.3)/Math.log(2))<1e-5,"T-stop transmission");
        var initial=settings.solve(key,30,1);
        settings.solve(cine,60,-3);
        check(initial.equals(settings.solve(key,30,1)) && initial.iso()==800,"repeatable meter after seeking");
        var star=new ReplayFilter(ReplayFilter.Kind.STAR,9,2);
        check(star.spikes()==8 && star.diffraction(1.8,1.8)>0 && ReplayFilter.NONE.diffraction(6.3,1.8)==0,"replay cross screen");
        check(new ReplayFilter(ReplayFilter.Kind.WHITE,-1,0).spec().equals("1/8") && new ReplayFilter(null,0,0).equals(ReplayFilter.NONE),"filter defaults");
        var daylight=ReplayWhiteBalance.DEFAULT.preset(ReplayWhiteBalance.Mode.DAYLIGHT);
        check(daylight.resolve(7200).kelvin()==5600 && daylight.resolve(7200).tint()==0,"WB daylight preset");
        for(int i=0;i<cells.length;i+=4){cells[i+1]=.18f;cells[i+2]=.24f;cells[i+3]=.12f;}
        check(Math.abs(meter.awbKelvin()-4000)<.1 && ReplayWhiteBalance.DEFAULT.preset(ReplayWhiteBalance.Mode.WARM_AWB).resolve(4000).kelvin()==4880,"warm light AWB");
        var custom=new ReplayWhiteBalance(ReplayWhiteBalance.Mode.CUSTOM,35000,55);
        check(custom.kelvin()==12000 && custom.tint()==15,"WB bounds");
        check(key.withWhiteBalance(custom).focused(4).whiteBalance().equals(custom),"WB preserved while focusing");
    }
    private static void replayPicking(){
        var optics=new Optics();
        for(var lens:LensSpec.values()){
            optics.profile(lens,false);
            var camera=McooCameraState.defaults().withLens(lens.name()).focused(.1);
            var projection=ReplayProjection.of(camera,optics,1706,900);
            var point=projection.pick(new org.joml.Vector4f(.5f,.5f,0,1),0);
            if(lens==LensSpec.FISH)check(Math.abs(point.x-2f/7)<1e-6,"diagonal fisheye radius");
            if(lens==LensSpec.MACRO)check(Math.abs(point.x-.5f/1.12f)<1e-6,"macro focus extension");
            if(!projection.warped())check(point.x==.5f && point.y==.5f,"perspective unchanged "+lens);
            // A positive shift in the matrix should not reverse the vertical
            // movement of the ray when Flashback flips Y after unprojection.
            var p=new org.joml.Matrix4f().perspective((float)Math.toRadians(camera.verticalFov(1706./900)),
                    1706f/900,.05f,1000f).translateLocal(-.17f,.21f,0);
            var ray=projection.pick(new org.joml.Vector4f(.5f,.5f,0,1),p.m21()).mul(new org.joml.Matrix4f(p).invert());
            ray.y=-ray.y;
            ray.mul(p);
            check(Math.abs(ray.x/ray.w-point.x)<1e-5 && Math.abs(ray.y/ray.w+point.y)<1e-5,"shifted ray "+lens);
        }
    }
    private static void replayLens(){
        var standard=McooCameraState.defaults();
        var cropped=standard.withGate(McooCameraState.Gate.APS_C);
        check(cropped.sensorWidth(16./9)==23.5f && cropped.verticalFov(16./9)<standard.verticalFov(16./9),"sensor gate crop");
        check(cropped.focused(3).withLens("FREE").sanitized().gate()==cropped.gate(),"preserve selected sensor");
        check(standard.lerp(cropped,.99).gate()==standard.gate() && standard.lerp(cropped,1).gate()==cropped.gate(),"sensor cut");
        var moves=new ReplayMovements(10,-9,3,-2,45);
        var ts=McooCameraState.defaults().withLens("SHIFT").withMovements(moves);
        check(ts.focused(2).withGate(McooCameraState.Gate.FULL).sanitized().movements().equals(moves),"shift survives focus and gate");
        check(ts.withMovements(ReplayMovements.ZERO).lerp(ts,.5).movements().equals(new ReplayMovements(5,-4.5,1.5,-1,22.5)),"movements interpolation");
        check(ts.withLens("TILT50").withMovements(moves).movements().equals(new ReplayMovements(0,0,3,-2,45)),"tilt only");
        check(ts.withLens("STANDARD").movements().equals(ReplayMovements.ZERO),"no shift leak");
        check(new ReplayMovements(-14,16,100,Double.NaN,240).equals(new ReplayMovements(-12,12,8.5,0,180)),"movement limits");
        var helios=new McooCameraState("SWIRL",999,1,.01,0,100).sanitized();
        check(helios.focalLength()==58 && helios.aperture()==2 && helios.focusDistance()==.5,"fixed replay lens");
        check(standard.lerp(helios,.99).equals(standard) && standard.lerp(helios,1).equals(helios),"hold until lens cut");
        check(new McooCameraState("STANDARD",Double.NaN,Double.NaN,10,1./60,0,ReplayExposure.DEFAULT).sanitized().equals(standard),"finite defaults");
        check(Math.abs(standard.verticalFov(16./9)-22.895)<.001,"replay full frame FOV");
        check(standard.withLens("STANDARD")==standard,"browsing unchanged lens");
        check(standard.withLens("FREE").blades()==6 && standard.withLens("MIRROR").blades()==0,"replay iris diagram");
        check(standard.withLens("SCOPE75").squeeze()==2 && standard.withLens("CINE50").transmissionAt(1.2).equals("T1.3"),"cinema guide");
        var tilt50=standard.withLens("TILT50");
        check(tilt50.focalLength()==50 && tilt50.minAperture()==1.4f && tilt50.minimumFocus()==.5f,"tilt lens profile");
        var catalog=ReplayLensNotes.CATALOG;
        check(catalog.size()==McooCameraState.LENSES.size() && catalog.stream().map(ReplayLensNotes.Entry::id).distinct().count()==catalog.size(),"picker coverage");
        check(catalog.stream().noneMatch(entry->entry.hint().isBlank() || !McooCameraState.label(entry.id()).equals(entry.name()+" · "+entry.specs())),"picker specs");
        check(ReplayLensNotes.search("Helios 旋焦").getFirst().id().equals("SWIRL"),"picker combined search");
        check(ReplayLensNotes.search("甜甜圈").getFirst().id().equals("MIRROR") && ReplayLensNotes.search("微距").getFirst().id().equals("MACRO"),"picker aliases");
        check(ReplayLensNotes.search("   ").equals(catalog) && ReplayLensNotes.search("no_such_lens").isEmpty(),"picker empty states");
        check(ReplayLensNotes.search("85mm 人像").stream().anyMatch(entry->entry.id().equals("PRIME")),"picker focal length");
        for(var lens:McooCameraState.LENSES){
            var sample=new McooCameraState(lens,0,0,0,0,0).sanitized();
            check(sample.focalLength()==sample.minMm() && sample.aperture()>=sample.minAperture(),"lens bounds "+lens);
            check(McooCameraState.label(lens).contains("mm") && Float.isFinite(sample.verticalFov(9./16)),"lens info "+lens);
            var chosen=standard.withLens(lens);
            check(chosen.lensId().equals(lens) && chosen.focusDistance()>=chosen.minimumFocus(),"browse "+lens);
            check(!ReplayLensNotes.forLens(chosen).isBlank() && !chosen.lensName().isBlank(),"lens notes "+lens);
        }
    }
    private static void mediaPhysics(){
        check(LensBench.mtf(0,.006,4)==1,"MTF at DC");
        double contrast=LensBench.mtf(80,.006,4);
        check(contrast>LensBench.mtf(80,.006,16) && contrast<LensBench.mtf(40,.006,4),"diffraction and sampling");
        check(LensBench.mtf(120,.004,16)==0,"diffraction cutoff");
        var bench=new LensBench("test",1920,1080,36,50,2,2,3,.1,false,0,0,1,7,1,false,false,1);
        var sensor=new SensorBench();
        var base=sensor.sweep(100);
        var highIso=sensor.sweep(12800);
        check(Math.abs(base.black()-512)<.1 && base.darkNoise()>0 && Math.abs(base.top()-GrayCard.stops(8/.18))<.01,"dark and saturation");
        check(base.dr1()>base.dr2() && base.dr2()>base.dr10() && base.dr10()>8 && base.dr1()<16,"paired DR");
        check(base.grayDb()>highIso.grayDb() && base.dr2()>highIso.dr2(),"ISO noise");
        check(bench.radial(0)==1 && bench.radial(1)==.9,"relative source radius");
        var blank=new java.awt.image.BufferedImage(40,24,1);
        for(var stock:new Stock[]{Stock.PORTRA,Stock.MONO,Stock.E100}){
            var clear=FilmDesk.baseColor(stock,true,false);
            check(FilmDesk.emulsion(blank,stock,true).getRGB(20,12)==clear.getRGB(),"unexposed base "+stock);
            check(FilmDesk.baseColor(stock,true,true).equals(java.awt.Color.BLACK),"positive rebate");
            check(FilmDesk.baseColor(stock,false,false).equals(java.awt.Color.BLACK),"slide rebate");
            var lutBase=FilmLab.table(true,stock.mono(),true,FilmLab.Scan.STANDARD,stock);
            for(int c=0;c<3;c++)check(Math.abs((lutBase[c][0]>>8)-stock.negativeBase().code(c))<=1,"base transmission");
        }
        check(!FilmDesk.baseColor(Stock.SUPERIA,true,false).equals(FilmDesk.baseColor(Stock.PORTRA,true,false)),"stock base variation");
        check(blank.getRGB(20,12)==java.awt.Color.BLACK.getRGB(),"unchanged black scan");
        check(LensCalibration.extension(50,.1f)==2 && LensCalibration.extension(50,0)==1,"macro exposure");
        var high=new BayerSensor(6400);
        check(high.analogGain==32 && high.digitalGain==2,"post conversion gain");
        var dark=new float[3*256*256];
        var hot=new BayerSensor(800,60,false).capture(256,256,dark,21);
        var clean=new BayerSensor(800,60,true).capture(256,256,dark,21);
        long before=0,after=0;
        for(int i=0;i<hot.length;i++){if(hot[i]>1200)before++;if(clean[i]>1200)after++;}
        check(before>0 && after<before,"dark current subtraction");
        var cold=new PaperProcess(5,3,2,true);
        check(cold.seconds()>new PaperProcess(21,0,0,false).seconds(),"cold development");
        var print=new java.awt.image.BufferedImage(324,360,1);
        cold.finish(print,18,288);
        int pixel=print.getRGB(19,19);
        check(print.getRGB(17,19)==0xff000000 && (pixel&255)>0 && (pixel&255)==(pixel>>16&255),"paper border and neutral");
        var preview=new java.awt.image.BufferedImage(324,360,1);
        cold.reveal(print,preview,10);
        check(preview.getRGB(19,19)==pixel,"final instant color");
        var limited=FilmLab.Scan.STANDARD.nextLimit();
        check(limited.nextLimit().nextLimit().nextLimit().equals(FilmLab.Scan.STANDARD),"Dmax reset");
        var lut=FilmLab.table(false,false,false,limited);
        check(lut[0][0]==lut[0][5000] && lut[0][0]>0,"scan density limit");
        check(CineControls.speed(24,180)==48 && CineControls.speed(60,90)==240,"cinema angle");
        check(Math.abs(CineControls.interpolate(1,3,.5)-1.5)<1e-6,"focus pull");
    }
    private static void nativeReplayMetadata() throws Exception {
        var dir=Files.createTempDirectory("omt-log-mixed");
        var movie=dir.resolve("sample.mov");
        var csv=ReplayMetadata.sidecar(movie);
        try(var metadata=new ReplayMetadata()){
            var camera=McooCameraState.defaults();
            metadata.append(movie,0,60,null,null);
            metadata.append(movie,1,60,camera,camera.exposure().solve(camera,60,0));
            metadata.append(movie,2,60,null,null);
            metadata.publish(movie);
            var lines=Files.readAllLines(csv);
            check(lines.size()==4 && lines.stream().allMatch(line->line.split(",",-1).length==17),"mixed Log CSV columns");
            check(lines.get(1).endsWith(",Flashback"+",".repeat(14))
                    && lines.get(2).split(",")[2].equals(camera.lensId())
                    && lines.get(3).endsWith(",Flashback"+",".repeat(14)),"native frames must not inherit lens data");
        }finally{
            Files.deleteIfExists(csv);
            Files.deleteIfExists(dir);
        }
    }

    public static void main(String[] args) throws Exception {
        StarTrailRegression.run();
        nativeReplayMetadata();
        mediaPhysics();
        FilmRegression.run();
        BayerRegression.run();
        PhotometryRegression.run();
        RangeRegression.run();
        GalleryDirectRegression.run();
        MountRegression.run();
        replayLens();replayPicking();replayExposure();
        selection();
        for(var curve:CameraCurve.ALL){
            for(int n=-48;n<=20;n++){
                float value=(float)(.18*Math.pow(2,n/6.));
                double back=curve.decode(curve.signal(value));
                float code=curve.signal(value);
                check(Math.abs(curve.signal((float)back)-code)<.00001,curve.id+" signal round trip");
                if(code==curve.signal(32) || code==curve.signal(0)){
                    check(back<=value+.00005,curve.id+" clipping onset");
                }else{
                    double tolerance=curve.id.equalsIgnoreCase("ACESproxy")?.016:.0005;
                    check(Math.abs(back-value)<.00005+tolerance*value,curve.id+" round trip "+value+" -> "+back);
                }
            }
            float last=-1;float[] pixel=new float[3];
            for(float x:new float[]{0,.001f,.01f,.18f,1,4,16}){
                curve.transform(x,x,x,pixel,0);float code=pixel[0];
                check(code>=last,curve.id+" monotonicity");last=code;
                if(x==.18f)check(Math.abs(code-curve.grey)<.001,curve.id+" middle grey");
            }
        }
        for(boolean tiles:new boolean[]{true,false}){
            for(int count=1;count<=(tiles?16:12);count++){
                for(int i=0;i<count;i++){
                    var cell=PresetMenu.adaptiveCell(tiles,count,i);
                    check(cell.y>=68 && cell.y+cell.height<=446 && cell.x+cell.width<=740,"menu bounds");
                    for(int j=0;j<i;j++)check(!cell.intersects(PresetMenu.adaptiveCell(tiles,count,j)),"overlapping settings");
                }
            }
        }
        flash();fieldOfView();
        exposure(); memory(); crop(); phoneCamera(); gallery(); assets();
        System.out.println("Camera regression passed");
    }
}
