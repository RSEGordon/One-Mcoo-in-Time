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
    private CameraCurve(String id,String name,String gamut,float grey){this.id=id;this.name=name;this.gamut=gamut;this.grey=grey;}
    String label(){return switch(id){
        case "BMDGen5"->"BMD Film Gen 5 / BWG";
        case "AppleLog"->"Apple Log / Rec.2020";
        case "SLog3_SGamut3Cine"->"S-Log3 / S-Gamut3.Cine";
        default->name+" / "+gamut.replace("ITU-R BT.","Rec.").replace("ARRI Wide Gamut ","AWG");
    };}
    static CameraCurve find(String key){return ALL.stream().filter(c->c.id.equals(key)).findFirst().orElse(SONY);}
    float[] primaries(){return this==SONY?new float[]{.64567948f,.25911455f,.09520598f,.08753000f,.75969956f,.15277045f,.03695742f,.12928090f,.83376167f}:matrix;}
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
    private void put(float x,byte[] dst,int offset){
        float pos=(float)Math.sqrt(Math.clamp(x,0f,32f)/32f)*8192;
        int i=Math.min(8191,(int)pos);
        int v=Math.round(65535*(table[i]+(table[i+1]-table[i])*(pos-i)));
        dst[offset]=(byte)v;dst[offset+1]=(byte)(v>>>8);
    }
    void encode(float r,float g,float b,byte[] dst,int offset){
        if(this==SONY){SLog3.encode(r,g,b,dst,offset);return;}
        for(int i=0;i<9;i+=3){put(matrix[i]*r+matrix[i+1]*g+matrix[i+2]*b,dst,offset);offset+=2;}
    }
    private double decode(float v){
        int i=Arrays.binarySearch(table,v);if(i<0)i=-1-i;
        if(i==0)return 0;
        if(i>=table.length)return 32;
        double t=table[i]==table[i-1]?0:(v-table[i-1])/(table[i]-table[i-1]);
        double u=(i-1+t)/8192.;return 32*u*u;
    }
    String lut(){return "OMIT_"+(this==SONY?"SLog3_Cine":id)+"_to_709_Neutral_v1.cube";}
    void writeLut(Path folder)throws IOException{
        if(this==SONY){SLog3.writePresets(folder);return;}
        Files.createDirectories(folder);var dest=folder.resolve(lut());if(Files.exists(dest))return;
        var tmp=Files.createTempFile(folder,"curve-",".tmp");
        try{
            try(var w=Files.newBufferedWriter(tmp)){
                w.write("TITLE \""+label()+" to Rec709\"\nLUT_3D_SIZE 33\n");
                double[] axis=new double[33];for(int i=0;i<=32;i++)axis[i]=decode(i/32f);
                for(double b:axis)for(double g:axis)for(double r:axis)for(int i=0;i<9;i+=3){
                    double x=Math.max(0,inverse[i]*r+inverse[i+1]*g+inverse[i+2]*b);
                    w.write(Float.toString((float)Math.pow(x/(1+x),1/2.4)));w.write(i==6?'\n':' ');
                }
            }
            Files.move(tmp,dest);
        }finally{Files.deleteIfExists(tmp);}
    }
}
