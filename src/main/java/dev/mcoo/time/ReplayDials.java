package dev.mcoo.time;

import java.util.Arrays;
import java.util.stream.DoubleStream;

/** Nominal camera markings. Only interactive edits snap to a marking. */
public final class ReplayDials {
    private ReplayDials(){}
    private static final double[] F={.95,1,1.1,1.2,1.4,1.6,1.8,2,2.2,2.5,2.8,3.2,3.5,4,4.5,5,5.6,6.3,7.1,8,9,10,11,13,14,16,18,20,22,25,29,32,36};
    public static final double[] ISO=Arrays.stream(Exposure.ISOS).asDoubleStream().toArray();
    public static final double[] SPEED=DoubleStream.concat(Arrays.stream(CameraSession.SPEEDS,CameraSession.ONE_SECOND,
            CameraSession.SPEEDS.length),DoubleStream.of(10000,12800,16000)).toArray();
    public static double[] iris(double min,double max){
        // Include the physical endpoints of variable-aperture and unusual lenses.
        return DoubleStream.concat(DoubleStream.of(min,max),Arrays.stream(F).filter(n->n>min+.001 && n<max-.001))
                .sorted().distinct().toArray();
    }
    public static int nearest(double[] marks,double value){return Exposure.nearest(marks,value,0);}
}
