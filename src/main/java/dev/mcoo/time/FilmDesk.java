package dev.mcoo.time;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import javax.imageio.ImageIO;
import static dev.mcoo.time.CameraKit.*;

/** Artwork is derived from the archived positive. A cut never alters the archive. */
final class FilmDesk {
    private static final Color AMBER=new Color(255,186,81),DIM=new Color(176,181,185),INK=new Color(21,22,24);
    static final String[] ACTIONS={"N  正负片","P  扫描","C  裁片","E  接触表","Enter  单张"};
    private static final int PITCH=226;
    private long started;
    private float from;
    private int index;
    private float position(){
        float t=Math.clamp((System.nanoTime()-started)/180_000_000f,0,1);
        return index+(from-index)*(1-t)*(1-t)*(1-t);
    }
    void move(int next,boolean open){from=open?next-1.7f:position();index=next;started=System.nanoTime();}
    boolean animating(){return System.nanoTime()-started<190_000_000L;}
    static boolean spool(Path folder){return folder.getFileName().toString().contains("_120_");}
    static boolean crossed(Path folder){return folder.getFileName().toString().contains("_CROSS_");}
    static String processLabel(Path folder,Stock stock){
        if(crossed(folder) && stock!=null)return " · "+FilmProcess.cross(stock).label;
        for(var p:FilmProcess.values())if(p.code>=3 && folder.getFileName().toString().contains(p.tag()+"_"))return " · "+p.label;
        return "";
    }
    static boolean negative(Path folder){
        var s=FilmRoll.stock(folder);
        return s!=null && ((s.medium==Medium.NEGATIVE || s.medium==Medium.SILVER)!=crossed(folder));
    }
    static BufferedImage emulsion(BufferedImage image,Stock stock,boolean blank){
        if(blank)return image;
        int w=image.getWidth(),h=image.getHeight();var result=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        int[] line=new int[w];
        for(int y=0;y<h;y++){
            image.getRGB(0,y,w,1,line,0,w);
            for(int x=0;x<w;x++){
                int p=~line[x];
                if(stock.medium==Medium.SILVER)line[x]=p;
                else line[x]=((18+(p>>16&255)*230/255)<<16)|((8+(p>>8&255)*153/255)<<8)|(4+(p&255)*91/255);
            }
            result.setRGB(0,y,w,1,line,0,w);
        }
        return result;
    }
    static Path export(Path base,boolean cut)throws IOException{
        var folder=base.getParent();var stock=FilmRoll.stock(folder);
        var source=Album.find(base,"png");if(source==null)throw new IOException("Missing frame");
        var dir=MediaFolders.media(Body.FILM).resolve(cut?"film-cuts":"scans").resolve(folder.getFileName());Files.createDirectories(dir);
        var result=dir.resolve(base.getFileName()+"_"+System.currentTimeMillis()+".png");
        if(!cut)return Files.copy(source,result);
        var im=emulsion(ImageIO.read(source.toFile()),stock,FilmRoll.blank(base) || !negative(folder));
        boolean spool=spool(folder);int w=im.getWidth(),h=im.getHeight();
        int edge=Math.max(16,h/(spool?15:5)),side=Math.max(6,h/28);
        var strip=new BufferedImage(w+2*side,h+2*edge,BufferedImage.TYPE_INT_ARGB);
        var g=strip.createGraphics();
        try{
            border(g,strip.getWidth(),strip.getHeight(),edge,stock,spool,true);
            g.drawImage(im,side,edge,null);
            g.setColor(AMBER);g.setFont(new Font("Monospaced",Font.BOLD,Math.max(9,edge/(spool?2:4))));
            g.drawString((stock==null?"FILM":stock.name)+"    ►  "+base.getFileName().toString().substring(0,3),side,h+edge+edge*2/5);
        }finally{g.dispose();}
        Path holes=Path.of(source+".holes");
        if(Files.isRegularFile(holes)){
            var mask=ImageIO.read(holes.toFile());
            if(mask==null || mask.getWidth()!=w || mask.getHeight()!=h)throw new IOException("Invalid film mask");
            var raster=mask.getRaster();
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                int loss=raster.getSample(x,y,0);
                if(loss!=0)strip.setRGB(side+x,edge+y,(255-loss)<<24 | (strip.getRGB(side+x,edge+y)&0xffffff));
            }
        }
        try(var out=Files.newOutputStream(result,StandardOpenOption.CREATE_NEW)){ImageIO.write(strip,"png",out);}
        return result;
    }
    private static void border(Graphics2D g,int w,int h,int edge,Stock stock,boolean spool,boolean transparent){
        g.setColor(stock!=null && stock.medium==Medium.NEGATIVE?new Color(103,50,23):new Color(37,34,32));g.fillRect(0,0,w,h);
        if(spool)return;
        var old=g.getComposite();if(transparent)g.setComposite(AlphaComposite.Clear);else g.setColor(INK);
        int n=Math.max(1,Math.round(w/(float)edge));
        for(int i=0;i<n;i++)for(int y:new int[]{edge/8,h-edge/2})g.fillRoundRect(i*w/n+edge/4,y,edge/2,edge*3/8,edge/10,edge/10);
        g.setComposite(old);
    }
    private static void label(Graphics2D g,String text,int x,int y,int size,Color color){
        g.setColor(color);g.setFont(new Font("SansSerif",Font.BOLD,size));g.drawString(text,x,y);
    }
    private static int columns(int w){return Math.max(1,(w-44)/232);}
    private static int rows(int h){return Math.max(1,(h-140)/146);}
    static int pageSize(int w,int h){return columns(w)*rows(h);}
    private static Rectangle card(int i,int w,int h){
        int col=columns(w);return new Rectangle((w-col*232)/2+i%col*232,86+i/col*146,222,132);
    }
    static int boxHit(int x,int y,int w,int h,int roll,int count){
        int size=pageSize(w,h),first=roll/size*size;
        for(int i=first;i<Math.min(count,first+size);i++)if(card(i-first,w,h).contains(x,y))return i;
        return -1;
    }
    static void shelf(Graphics2D g,List<Path> rolls,int roll,int w,int h){
        int size=pageSize(w,h),first=roll/size*size;

        label(g,rolls.isEmpty()?"还没有已归档的胶卷":(roll+1)+"  /  "+rolls.size()+"   卷",w-205,44,15,DIM);
        for(int i=first;i<Math.min(rolls.size(),first+size);i++){
            Path folder=rolls.get(i);Stock stock=FilmRoll.stock(folder);var r=card(i-first,w,h);
            g.setColor(i==roll?new Color(74,55,32):new Color(39,43,48));g.fillRoundRect(r.x,r.y,r.width,r.height,14,14);
            if(i==roll){g.setColor(AMBER);g.drawRoundRect(r.x,r.y,r.width,r.height,14,14);}
            if(stock!=null)FilmShelf.cartridge(g,r.x+8,r.y+14,stock,spool(folder));
            String name=folder.getFileName().toString();
            label(g,(spool(folder)?"120":"135")+processLabel(folder,stock),r.x+95,r.y+29,15,AMBER);
            label(g,stock==null?"FILM":stock.name,r.x+95,r.y+56,12,Color.WHITE);
            if(name.length()>=20)label(g,name.substring(5,20).replace('_',' '),r.x+95,r.y+84,12,DIM);
            label(g,FilmRoll.waiting(folder)?"待冲洗   ›":"展开胶片   ›",r.x+95,r.y+112,14,AMBER);
        }
        label(g,"滚轮 / ← → 选卷     左键 / 空格 / Enter 展开     Esc 返回",30,h-25,15,DIM);
    }
    static Rectangle option(int i,int w,int h){
        return new Rectangle(w/2-197+i%2*202,h/2-52+i/2*44,192,36);
    }
    static void chooser(Graphics2D g,Stock stock,List<FilmProcess> options,FilmProcess selected,String status,int w,int h){
        g.setColor(new Color(0,0,0,185));g.fillRect(0,0,w,h);
        int x=w/2-220,y=h/2-146;
        g.setColor(INK);g.fillRoundRect(x,y,440,292,14,14);
        label(g,"整卷冲洗    /    "+stock.name,x+23,y+33,18,AMBER);
        label(g,"确认后不能改冲。迫冲提高反差和颗粒，拉冲更柔和。",x+23,y+66,14,Color.WHITE);
        for(int i=0;i<options.size();i++){
            var r=option(i,w,h);
            boolean active=selected==options.get(i);
            g.setColor(active?AMBER:new Color(46,49,53));
            g.fillRoundRect(r.x,r.y,r.width,r.height,8,8);
            label(g,options.get(i).label,r.x+26,r.y+24,16,active?INK:Color.WHITE);
        }
        label(g,status.isEmpty()?"← → 选择    Enter 或点击确认    Esc 暂不冲洗":status,x+23,y+263,14,DIM);
    }
    static Rectangle button(int i,int w,int h){return new Rectangle(w/2-345+i*138,h-65,130,38);}
    int frameAt(int x,int w){return Math.round(position()+(x-w/2f)/PITCH);}
    void paint(Graphics2D g,int w,int h,List<Path> frames,BufferedImage[] cells,BufferedImage preview,boolean positive,String status){
        var base=frames.get(index);var folder=base.getParent();var stock=FilmRoll.stock(folder);boolean spool=spool(folder);
        String type=negative(folder)?positive?"正片预览":"负片预览":"反转片";
        label(g,"‹  暗盒      /      "+(stock==null?"FILM":stock.name)+"     "+(spool?"120":"135")+"     "+type,25,34,17,AMBER);
        label(g,(FilmRoll.blank(base)?"未曝光   ":"")+(index+1)+" / "+frames.size(),w-184,34,16,Color.WHITE);
        if(preview==null && cells!=null)preview=cells[index];
        if(preview!=null){double s=Math.min((w-80.)/preview.getWidth(),(h-334.)/preview.getHeight());int iw=(int)(s*preview.getWidth()),ih=(int)(s*preview.getHeight());
            g.drawImage(preview,(w-iw)/2,46+(h-334-ih)/2,iw,ih,null);}
        int y=h-253;float pos=position();
        for(int i=0;i<frames.size();i++){
            int x=Math.round(w/2f+(i-pos)*PITCH)-PITCH/2;if(x>PITCH+w || x<-PITCH)continue;
            var cell=(Graphics2D)g.create();cell.translate(x,y);border(cell,PITCH,160,spool?9:21,stock,spool,false);
            cell.setColor(Color.BLACK);cell.fillRect(5,20,PITCH-10,116);
            var im=cells==null?null:cells[i];
            if(im!=null){double s=Math.min((PITCH-10.)/im.getWidth(),116./im.getHeight());int iw=(int)(s*im.getWidth()),ih=(int)(s*im.getHeight());cell.drawImage(im,(PITCH-iw)/2,78-ih/2,iw,ih,null);}
            label(cell,(i+1)+"  ►"+(FilmRoll.blank(frames.get(i))?"   未曝光":""),8,149,11,AMBER);
            if(i==index){cell.setColor(AMBER);cell.setStroke(new BasicStroke(3));cell.drawRect(2,2,PITCH-4,156);}cell.dispose();
        }
        for(int i=0;i<ACTIONS.length;i++){
            var r=button(i,w,h);g.setColor(new Color(47,51,57));g.fillRoundRect(r.x,r.y,r.width,r.height,8,8);
            label(g,i==0?(negative(folder)?positive?"N  看负片":"N  看正片":"反转片"):ACTIONS[i],r.x+20,r.y+25,15,i==0?AMBER:Color.WHITE);
        }
        label(g,status.isEmpty()?"滚轮 / 点击选片    ·    右键返回":status,24,h-71,13,DIM);
    }
}
