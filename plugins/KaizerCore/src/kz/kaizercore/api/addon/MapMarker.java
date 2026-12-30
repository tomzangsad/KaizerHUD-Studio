package kz.kaizercore.api.addon;

/**
 * A place shown as a pin on the big map of a menu (Java and Bedrock).
 *
 * @param id    unique among the markers of the provider; the pin glides when its place changes
 * @param x     block position in the world the map shows
 * @param z     block position in the world the map shows
 * @param label name above the pin (Java), "" for none; &amp; colour codes work
 * @param color pin colour as 0xRRGGBB (Bedrock uses the nearest of its pin colours)
 */
public record MapMarker(String id, double x, double z, String label, int color) {}
