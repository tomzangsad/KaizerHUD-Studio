package kz.kaizercore.api.addon;

import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Adds pins to the big map of a menu: waypoints, warps, party members, claims... Asked on the main thread whenever
 * the map moves or the page refreshes, so answer from memory and return only what this player may see.
 */
@FunctionalInterface
public interface MapMarkerProvider {
    List<MapMarker> markers(Player viewer, World world);
}
