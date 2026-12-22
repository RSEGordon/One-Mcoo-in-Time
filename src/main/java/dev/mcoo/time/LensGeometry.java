package dev.mcoo.time;

/** Millimetres on the sensor and world-space spans in blocks (one block = one metre). */
final class LensGeometry {
    private LensGeometry(){}

    // Fit the requested image into the sensor, then extend the render plane to
    // cover the masked pixels too. A wide desktop must not crop a 3:2 sensor twice.
    static float renderWidth(double width,double height,double squeeze,double outputRatio,double visibleFraction){
        return (float)(Math.min(width,height*outputRatio/squeeze)/visibleFraction);
    }

    static float span(float renderWidth,LensSpec lens,float focal,float field){
        // sourceUV maps the centre of the fisheye at half the perspective scale.
        // Overscan so its local magnification still matches the engraved focal length.
        float overscan=lens==LensSpec.FISH?2:1;
        return renderWidth*lens.squeeze*field*overscan/focal;
    }
}
