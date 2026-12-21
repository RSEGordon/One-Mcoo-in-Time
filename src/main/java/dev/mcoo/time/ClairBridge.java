package dev.mcoo.time;

import dev.mcoo.irisaddon.ClairHdrApi;

/** Only loaded when the optional Clair API is present. One listener per open camera. */
final class ClairBridge implements ClairHdrApi.Listener {
    private final CapturePipeline owner;
    private ClairBridge(CapturePipeline owner){this.owner=owner;}
    static Runnable connect(CapturePipeline owner) {
        if (ClairHdrApi.version() != 1) return null;
        var listener = new ClairBridge(owner);
        if (!ClairHdrApi.registerHdrListener(listener)) return null;
        return () -> ClairHdrApi.unregisterHdrListener(listener);
    }

    @Override public boolean wantsCapture(int width, int height) {
        return owner.wantsLight(width, height);
    }

    @Override public void onLightTexture(int texture, int width, int height) {
        if (wantsCapture(width, height)) owner.addLight(texture);
    }
}
