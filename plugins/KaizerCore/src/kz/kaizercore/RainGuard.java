package kz.kaizercore;

/**
 * What the server last told one client about rain and thunder, and whether both are hidden right now.
 * The client draws rain and snow only while its rain level is above 0, so level 0 clears the view of this
 * player alone. The real levels keep being recorded while hidden and are sent again afterwards.
 */
final class RainGuard {

    /** DRY and WET: the two events without a level; the client then sets its rain level to 0 or 1 by itself */
    enum Event { DRY, WET, RAIN_LEVEL, THUNDER_LEVEL }

    private float rain = Float.NaN;      // NaN = not seen yet (the plugin was enabled after the player joined)
    private float thunder = Float.NaN;
    private boolean hidden;

    /** A weather packet is on its way to the client. Returns true when it must not arrive. */
    synchronized boolean onPacket(Event event, float value) {
        switch (event) {
            case DRY -> rain = 0f;
            case WET -> rain = 1f;
            case RAIN_LEVEL -> rain = clamp(value);
            case THUNDER_LEVEL -> thunder = clamp(value);
        }
        return hidden;
    }

    /** The client got a new world: it starts dry, and the server sends the levels only when it rains there */
    synchronized void onNewWorld() {
        rain = 0f;
        thunder = 0f;
    }

    /** Returns false when it was hidden already */
    synchronized boolean hide() {
        if (hidden) return false;
        hidden = true;
        return true;
    }

    /** Stops hiding. Returns {rain, thunder} to send (the given values where none was seen), or null when nothing was hidden */
    synchronized float[] show(float rainNow, float thunderNow) {
        if (!hidden) return null;
        hidden = false;
        return new float[]{Float.isNaN(rain) ? clamp(rainNow) : rain, Float.isNaN(thunder) ? clamp(thunderNow) : thunder};
    }

    synchronized boolean hidden() { return hidden; }

    private static float clamp(float v) { return Float.isFinite(v) ? Math.max(0f, Math.min(1f, v)) : 0f; }
}
