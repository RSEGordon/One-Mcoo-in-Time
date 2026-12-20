package dev.mcoo.time;

import dev.mcoo.irisaddon.ClairHdrApi;
import dev.mcoo.irisaddon.IrisAddonConfig;

/** Only loaded when the optional Clair API is present. One listener per open camera. */
final class ClairBridge implements ClairHdrApi.Listener {
    // Scope overrides to the optical render, never call Clair's config save method.
    static Runnable starburst(Optics lens, float f) {
        int blades = IrisAddonConfig.starburstApertureBlades();
        boolean enabled = IrisAddonConfig.starburstEnabled();
        float intensity = IrisAddonConfig.starburstIntensity();
        lens.nativeBlades = blades;
        lens.linked = true;
        if (lens.stars < 0 && lens.blades < 2) return null;
        if (lens.blades >= 2) IrisAddonConfig.setStarburstApertureBlades(lens.sides());
        if (lens.stars >= 0) {
            IrisAddonConfig.setStarburstEnabled(lens.stars > 0);
            if (lens.stars > 0) IrisAddonConfig.setStarburstIntensity(lens.stars * .16f * Math.clamp(f / 5.6f, .35f, 1.5f));
        }
        return () -> {
            IrisAddonConfig.setStarburstApertureBlades(blades);
            IrisAddonConfig.setStarburstEnabled(enabled);
            IrisAddonConfig.setStarburstIntensity(intensity);
        };
    }
    static Runnable connect() {
        if (ClairHdrApi.version() != 1) return null;
        var listener = new ClairBridge();
        if (!ClairHdrApi.registerHdrListener(listener)) return null;
        return () -> ClairHdrApi.unregisterHdrListener(listener);
    }

    @Override public boolean wantsCapture(int width, int height) {
        return Capture.wantsLight(width, height);
    }

    @Override public void onLightTexture(int texture, int width, int height) {
        if (wantsCapture(width, height)) Capture.addLight(texture);
    }
}
