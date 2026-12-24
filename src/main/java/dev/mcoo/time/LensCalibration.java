package dev.mcoo.time;

/** Thin-lens field-of-view calibration used by the camera audit and export guide. */
final class LensCalibration {
    private LensCalibration() {}
    static double verticalFov(double sensorWidth,double sensorHeight,double squeeze,double focal,double aspect) {
        double render=LensGeometry.renderWidth(sensorWidth,sensorHeight,squeeze,aspect,1);
        double span=render*squeeze/focal;
        return Math.toDegrees(2*Math.atan(span/(2*aspect)));
    }
    static double focalFromVerticalFov(double sensorWidth,double sensorHeight,double squeeze,double degrees,double aspect) {
        if(!(degrees>0 && degrees<180 && aspect>0))throw new IllegalArgumentException("invalid FOV");
        double render=LensGeometry.renderWidth(sensorWidth,sensorHeight,squeeze,aspect,1);
        return render*squeeze/(2*aspect*Math.tan(Math.toRadians(degrees)/2));
    }
    static double focalFromState(McooCameraState state,double measuredDegrees,double aspect) {
        var gate=state.gate()==McooCameraState.Gate.AUTO
                ?(state.lens().super35()?McooCameraState.Gate.S35:McooCameraState.Gate.FULL):state.gate();
        return focalFromVerticalFov(gate.width,gate.height,state.lens().squeeze,measuredDegrees,aspect);
    }
}
