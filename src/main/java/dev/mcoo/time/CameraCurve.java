package dev.mcoo.time;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Scene-linear Rec.709 to camera primaries and normalized video signal. */
final class CameraCurve {
    private static final String ROOT="/assets/one_mcoo_in_time/curves/";
    static final CameraCurve SONY=new CameraCurve("SLog3_SGamut3Cine","S-Log3","S-Gamut3.Cine",(420-64)/876f);
    static final List<CameraCurve> ALL=load();
    static final String[] MOVIES=java.util.stream.Stream.concat(java.util.stream.Stream.of("H.264 MP4"),ALL.stream().map(CameraCurve::label)).toArray(String[]::new);
    final String id,name,gamut;
    final float grey;
    private final float[] matrix=new float[9],inverse=new float[9],table=new float[8193];
    private CameraCurve(String id,String name,String gamut,float grey){
        this.id=id;this.name=name;this.gamut=gamut;this.grey=grey;
        if(id.equals("SLog3_SGamut3Cine")){
            float[] cine={.64567948f,.25911455f,.09520598f,.08753000f,.75969956f,.15277045f,.03695742f,.12928090f,.83376167f};
            float[] back={1.62694741f,-.54013855f,-.08680888f,-.17851555f,1.41794094f,-.23942541f,-.04443611f,-.19591996f,1.24035609f};
            System.arraycopy(cine,0,matrix,0,9);
            System.arraycopy(back,0,inverse,0,9);
        }
    }
    boolean sony(){return name.equals("S-Log3");}
    String label(){return switch(id){
        case "BMDGen5"->"BMD Film Gen 5 / BWG";
        case "AppleLog"->"Apple Log / Rec.2020";
        case "SLog3_SGamut3Cine"->"S-Log3 / S-Gamut3.Cine";
        default->name+" / "+gamut.replace("ITU-R BT.","Rec.").replace("ARRI Wide Gamut ","AWG");
    };}
    static CameraCurve find(String key){return ALL.stream().filter(c->c.id.equals(key)).findFirst().orElse(SONY);}
    float[] primaries(){return matrix;}
    float[] samples(){return table;}
    private static List<CameraCurve> load(){
        var list=new ArrayList<CameraCurve>();list.add(SONY);
        try(var in=new BufferedReader(new InputStreamReader(CameraCurve.class.getResourceAsStream(ROOT+"index.txt"),java.nio.charset.StandardCharsets.UTF_8))){
            for(String line:in.lines().toList()){
                String[] parts=line.split("\\|");var curve=new CameraCurve(parts[0],parts[1],parts[2],Float.parseFloat(parts[3]));
                try(var data=new DataInputStream(new BufferedInputStream(CameraCurve.class.getResourceAsStream(ROOT+curve.id.toLowerCase(Locale.ROOT)+".bin")))){
                    for(float[] values:new float[][]{curve.matrix,curve.inverse,curve.table})for(int i=0;i<values.length;i++)values[i]=data.readFloat();
                }
                list.add(curve);
            }
        }catch(IOException e){throw new UncheckedIOException(e);}
        return List.copyOf(list);
    }
    float signal(float x){
        if(sony())return SLog3.signal(x>0?x:0);
        if(!(x>0))return table[0];
        if(x>=32)return table[8192];
        float pos=(float)Math.sqrt(x/32f)*8192;
        int i=Math.min(8191,(int)pos);
        return table[i]+(table[i+1]-table[i])*(pos-i);
    }
    void transform(float r,float g,float b,float[] dst,int offset){
        for(int i=0;i<9;i+=3)dst[offset++]=signal(matrix[i]*r+matrix[i+1]*g+matrix[i+2]*b);
    }
    double decode(float v){
        if(sony())return SLog3.decode(v);
        // Lower bound chooses the onset of saturation on a flat tail.
        int lo=0,hi=table.length;
        while(lo<hi){
            int mid=(lo+hi)>>>1;
            if(table[mid]<v)lo=mid+1;else hi=mid;
        }
        int i=lo;
        if(i==0)return 0;
        if(i>=table.length)return 32;
        double t=table[i]==table[i-1]?0:(v-table[i-1])/(table[i]-table[i-1]);
        double u=(i-1+t)/8192.;return 32*u*u;
    }
    String lut(){return "OMIT_"+(this==SONY?"SLog3_Cine":id)+"_to_709_Neutral_v1.cube";}
    String codeLut(){return "OMIT_"+id+"_Code1023_to_709_Neutral_v2.cube";}
    // Keep existing projects' 33^3 v1 and v2 tables byte-for-byte. The
    // neutral monitor needs a finer grid near the gamut boundary, where
    // negative linear channels are clamped before the display transfer.
    synchronized String monitor(Path folder,boolean codes)throws IOException{
        String name="OMIT_"+id+(codes?"_Code1023":"_Video")+"_to_709_Neutral_v3.cube";
        writeLut(folder,name,codes,65);
        return name;
    }
    synchronized void writeLut(Path folder,boolean codes)throws IOException{
        monitor(folder,codes);
        writeLut(folder,codeLut(),true,33);
        if(this==SONY)SLog3.writePresets(folder);
        else writeLut(folder,lut(),false,33);
    }
    private void writeLut(Path folder,String name,boolean codes,int size)throws IOException{
        Files.createDirectories(folder);
        var dest=folder.resolve(name);
        if(Files.isRegularFile(dest))return;
        var tmp=Files.createTempFile(folder,"curve-",".tmp");
        try{
            try(var w=Files.newBufferedWriter(tmp)){
                w.write("TITLE \""+label()+" to Rec709\"\nLUT_3D_SIZE "+size+"\n");
                double[] axis=new double[size];
                for(int i=0;i<size;i++){
                    float input=(float)i/(size-1);
                    axis[i]=decode(codes?(1023*input-64)/876:input);
                }
                for(double b:axis)for(double g:axis)for(double r:axis)for(int i=0;i<9;i+=3){
                    double x=Math.max(0,inverse[i]*r+inverse[i+1]*g+inverse[i+2]*b);
                    w.write(Float.toString((float)Math.pow(x/(1+x),1/2.4)));w.write(i==6?'\n':' ');
                }
            }
            Files.move(tmp,dest);
        }finally{Files.deleteIfExists(tmp);}
    }
}
