package dev.mcoo.time;

import org.slf4j.LoggerFactory;

/** At most one Clair API generation may contribute to a frame. */
final class ClairConnection implements AutoCloseable {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("OneMcooInTime");
    private Runnable disconnect;
    private boolean layered;
    void connect(CapturePipeline owner) {
        if (disconnect != null) return;
        try {
            Class.forName("dev.mcoo.irisaddon.ClairHdrApiV2");
            disconnect = ClairBridgeV2.connect();
            if (disconnect!=null) {
                layered=true;
                LOG.info("Clair HDR v2: native light layers");
                return;
            }
        } catch (ClassNotFoundException absent) {
            // Try the 3.2 interface below. Never register both consumers.
        } catch (LinkageError | RuntimeException e) {
            LOG.warn("Clair v2 unavailable; checking v1",e);
        }
        try {
            Class.forName("dev.mcoo.irisaddon.ClairHdrApi");
            disconnect = ClairBridge.connect(owner);
        } catch (ClassNotFoundException absent) {
            // Older Clair and installations without Clair can still capture the Iris base.
        } catch (LinkageError | RuntimeException e) {
            LOG.warn("Clair HDR unavailable; using Iris base", e);
        }
    }

    @Override public void close(){
        if (disconnect != null) disconnect.run();
        disconnect = null;
        layered=false;
    }
    String profile() {
        if (!IrisReplay.shaders()) return "OPENGL  /  PNG · JPEG · MP4";
        if (!IrisReplay.compatiblePack()) return "IRIS  /  PNG · JPEG · MP4";
        return "IRIS  /  "+IrisReplay.profileId() + (disconnect == null ? "  /  PRE-TONEMAP" : layered ? "  +  CLAIR HDR v2" : "  +  CLAIR HDR v1");
    }

    boolean hasClair() { return disconnect != null; }
    boolean layered() { return layered; }
    // Only Clair v1 needs the CPU copy to merge its legacy light callback.
    boolean gpuBase(){return layered || !hasClair();}
}
