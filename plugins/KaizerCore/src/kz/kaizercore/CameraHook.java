package kz.kaizercore;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.netty.channel.ChannelHelper;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerInput;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPositionAndRotation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerRotation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientSteerVehicle;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerActionBar;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBossBar;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerCamera;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChangeGameState;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDisplayScoreboard;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerFacePlayer;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerScoreboardObjective;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSystemChatMessage;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;

import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Moves the player's view to another entity (vanilla "camera" packet, the same one spectator mode uses),
 * reads client rotation packets directly for low-latency cursor movement, and hides distracting HUD packets
 * (action bar, boss bars, scoreboard sidebar) while a menu is open.
 * Only this class touches PacketEvents, so KaizerCore runs without it (crosshair mode).
 */
final class CameraHook {

    @FunctionalInterface
    interface RotationCallback {
        void onRotate(UUID playerId, float yaw, float pitch);
    }

    @FunctionalInterface
    /** A left click of a player whose HUD is hidden (see setHideVanillaHud) */
    interface ClickCallback {
        void onClick(UUID playerId);
    }

    static volatile ClickCallback clicks;

    interface InputCallback {
        void onInput(UUID playerId, boolean forward, boolean backward, boolean left, boolean right, boolean jump);
    }

    private static volatile boolean peAvailable;
    private static volatile boolean peChecked;

    private CameraHook() {}

    static boolean available() {
        if (peChecked) return peAvailable;
        boolean ok = Bukkit.getPluginManager().isPluginEnabled("packetevents");
        if (ok) {
            peAvailable = true;
            peChecked = true;
        }
        return ok;
    }

    static void init(RotationCallback onRotate) {
        init(onRotate, null);
    }

    static void init(RotationCallback onRotate, InputCallback onInput) {
        if (!available()) return;
        try {
            Impl.init(onRotate, onInput);
        } catch (Throwable t) {
            Bukkit.getLogger().warning("[KaizerCore] Could not register PacketEvents listener: " + t);
        }
    }

    static void shutdown() {
        if (!available()) return;
        try {
            Impl.shutdown();
        } catch (Throwable ignored) {}
    }

    static void forget(UUID playerId) {
        if (!available() || playerId == null) return;
        try {
            Impl.forget(playerId);
        } catch (Throwable ignored) {}
    }

    static void setCamera(Player player, int entityId) {
        if (!available()) return;
        try {
            Impl.send(player, entityId);
        } catch (Throwable t) {
            Bukkit.getLogger().warning("[KaizerCore] Could not move the camera: " + t);
        }
    }

    /**
     * The client still draws the player's own hands while the camera is elsewhere (and they sway
     * with the mouse). Shows both hands empty on the client only; Player#updateInventory() brings
     * the real items back.
     */
    static void hideHands(Player player) {
        if (!available()) return;
        try {
            Impl.hideHands(player, player.getInventory().getHeldItemSlot());
        } catch (Throwable t) {
            Bukkit.getLogger().warning("[KaizerCore] Could not hide the held items: " + t);
        }
    }

    /** Tells the client again that the player rides this entity (the mount packet can arrive too early) */
    static void setPassenger(Player player, int vehicleId) {
        if (!available()) return;
        try {
            Impl.passenger(player, vehicleId);
        } catch (Throwable t) {
            Bukkit.getLogger().warning("[KaizerCore] Could not resend the mount: " + t);
        }
    }

    /**
     * Marks the player invisible on their own client only: an invisible player's empty hand is not
     * drawn, so no arm swings across the menu. Other players still see them normally.
     */
    static void setSelfInvisible(Player player, boolean invisible) {
        if (!available()) return;
        try {
            byte flags = 0;
            if (player.getFireTicks() > 0) flags |= 0x01;
            if (player.isSneaking()) flags |= 0x02;
            if (player.isSprinting()) flags |= 0x08;
            if (player.isSwimming()) flags |= 0x10;
            if (invisible || player.isInvisible()) flags |= 0x20;
            if (player.isGlowing()) flags |= 0x40;
            if (player.isGliding()) flags |= (byte) 0x80;
            Impl.flags(player, flags);
        } catch (Throwable t) {
            Bukkit.getLogger().warning("[KaizerCore] Could not hide the arm: " + t);
        }
    }

    static void hideHud(Player player, boolean actionBar, boolean bossBars, boolean scoreboard) {
        if (!available()) return;
        try {
            Impl.hideHud(player, actionBar, bossBars, scoreboard);
        } catch (Throwable t) {
            Bukkit.getLogger().warning("[KaizerCore] Could not hide HUD: " + t);
        }
    }

    /**
     * Sends an empty action bar the normal way (other plugins' packet listeners see it). Some plugins send their
     * action bar silently, past every listener, so it can't be cancelled; AuraSkills, for one, pauses its own
     * action bar for 2.5 s whenever it sees another one. Called every second while a menu hides the action bar.
     */
    static void quietActionBar(Player player) {
        if (!available()) return;
        try {
            Impl.quietActionBar(player);
        } catch (Throwable ignored) {
        }
    }

    static void showHud(Player player) {
        hideLocatorBar(player, false);
        if (!available()) return;
        try {
            Impl.showHud(player);
        } catch (Throwable t) {
            Bukkit.getLogger().warning("[KaizerCore] Could not restore HUD: " + t);
        }
    }

    /**
     * Safely sends a BossBar UPDATE_TITLE packet on the player's Netty EventLoop ONLY when
     * the client currently holds {@code barId} and BossBars are not hidden by {@link #hideHud}.
     */
    static void safeUpdateBossBarTitle(Player player, UUID barId, net.kyori.adventure.text.Component title) {
        if (!available() || player == null || barId == null || title == null) return;
        try {
            Impl.safeUpdateBossBarTitle(player, barId, title);
        } catch (Throwable ignored) {
        }
    }

    /** Hides rain, snow and thunder for this player only, or brings back what the server last sent */
    static void hideRain(Player player, boolean hide) {
        if (!available()) return;
        try {
            Impl.hideRain(player, hide);
        } catch (Throwable t) {
            Bukkit.getLogger().warning("[KaizerCore] Could not " + (hide ? "hide" : "restore") + " the rain: " + t);
        }
    }

    private static final org.bukkit.NamespacedKey LOCATOR = new org.bukkit.NamespacedKey("kaizercore", "menu_locator_bar");

    /**
     * The bar that points to other players (since 1.21.6) also shows to a spectator, on top of the menu. With no range to
     * receive from there is nothing to point at. The change is never saved with the player and goes when the menu closes.
     */
    private static void hideLocatorBar(Player player, boolean hide) {
        try {
            var type = org.bukkit.Registry.ATTRIBUTE.get(org.bukkit.NamespacedKey.minecraft("waypoint_receive_range"));
            var range = type == null ? null : player.getAttribute(type);
            if (range == null) return;
            range.removeModifier(LOCATOR);
            if (hide) range.addTransientModifier(new org.bukkit.attribute.AttributeModifier(LOCATOR, -1, org.bukkit.attribute.AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        } catch (Throwable ignored) {}   // an older server has no such bar
    }

    static void setHideVanillaHud(Player player, boolean hide) {
        hideLocatorBar(player, hide);
        if (!available()) return;
        try {
            Impl.setHideVanillaHud(player, hide);
        } catch (Throwable ignored) {}
    }

    static Object userHandle(Player player) {
        if (!available() || player == null) return null;
        try {
            return Impl.userHandle(player);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static void teleportEntity(Player player, int entityId, double x, double y, double z, float yaw, float pitch) {
        if (!available() || entityId < 0) return;
        try {
            Impl.teleport(null, player, entityId, x, y, z, yaw, pitch);
        } catch (Throwable ignored) {}
    }

    static void writeTeleport(Object userHandle, Player player, int entityId, double x, double y, double z, float yaw, float pitch) {
        if (!available() || entityId < 0) return;
        try {
            Impl.writeTeleport(userHandle, player, entityId, x, y, z, yaw, pitch);
        } catch (Throwable ignored) {}
    }

    static void writeText(Object userHandle, Player player, int entityId, Component text) {
        if (!available() || entityId < 0 || text == null) return;
        try {
            Impl.writeText(userHandle, player, entityId, text);
        } catch (Throwable ignored) {}
    }

    static void writeBgColor(Object userHandle, Player player, int entityId, int argb) {
        if (!available() || entityId < 0) return;
        try {
            Impl.writeBgColor(userHandle, player, entityId, argb);
        } catch (Throwable ignored) {}
    }

    static void writeLookLevel(Object userHandle, Player player, double eyeX, double eyeY, double eyeZ, float yaw) {
        if (!available()) return;
        try {
            Impl.writeLookLevel(userHandle, player, eyeX, eyeY, eyeZ, yaw);
        } catch (Throwable ignored) {}
    }

    static void flush(Object userHandle, Player player) {
        if (!available()) return;
        try {
            Impl.flush(userHandle, player);
        } catch (Throwable ignored) {}
    }

    static void lookLevel(Player player, double eyeX, double eyeY, double eyeZ, float yaw) {
        if (!available()) return;
        try {
            Impl.lookLevel(player, eyeX, eyeY, eyeZ, yaw);
        } catch (Throwable ignored) {}
    }

    private static final class Impl {

        private static final class BossEntry {
            Component title = Component.empty();
            float health = 1f;
            BossBar.Color color = BossBar.Color.PINK;
            BossBar.Overlay overlay = BossBar.Overlay.PROGRESS;
            EnumSet<BossBar.Flag> flags = EnumSet.noneOf(BossBar.Flag.class);
        }

        private static final class HudState {
            final Object bossLock = new Object();
            final Map<Integer, String> sidebars = new ConcurrentHashMap<>();
            final Map<UUID, BossEntry> bossBars = new ConcurrentHashMap<>();
            /** Boss bar UUIDs currently known to exist on the client (guarded by bossLock) */
            final java.util.Set<UUID> clientBossBars = new java.util.HashSet<>();
            volatile boolean hideActionBar;
            volatile boolean hideBossBars;
            volatile boolean hideScoreboard;
            volatile boolean fakeSpectator;
            final RainGuard rain = new RainGuard();
            /** java.hide-hud.debug: log every kind of packet the player gets while the menu is open (until this time) */
            volatile long debugUntil;
            final java.util.Set<String> debugSeen = ConcurrentHashMap.newKeySet();
        }

        private static final Map<UUID, HudState> HUD = new ConcurrentHashMap<>();
        private static PacketListenerCommon listener;
        private static volatile RotationCallback rotationCallback;
        private static volatile InputCallback inputCallback;

        static void init(RotationCallback cb, InputCallback icb) {
            rotationCallback = cb;
            inputCallback = icb;
            if (listener != null) return;
            listener = PacketEvents.getAPI().getEventManager().registerListener(new PacketListenerAbstract(PacketListenerPriority.NORMAL) {
                @Override
                public void onPacketReceive(PacketReceiveEvent e) {
                    if (e.getUser() == null || e.getUser().getUUID() == null) return;
                    if (e.getPacketType() == PacketType.Play.Client.SPECTATE_ENTITY) {
                        // with the HUD hidden the client believes it is a spectator, and since 26.1 a spectator's left
                        // click is a packet of its own instead of an arm swing: without this most clicks were lost
                        HudState hs = HUD.get(e.getUser().getUUID());
                        if (hs != null && hs.fakeSpectator) {
                            e.setCancelled(true);
                            ClickCallback ccb = clicks;
                            if (ccb != null) ccb.onClick(e.getUser().getUUID());
                        }
                        return;
                    }
                    if (e.getPacketType() == PacketType.Play.Client.INTERACT_ENTITY
                            || e.getPacketType() == PacketType.Play.Client.ATTACK) {
                        // the camera is away from the player during a menu, so their own body can be under the
                        // crosshair: a click on it is "interact with self", which the server kicks for
                        // ("Cannot interact with self!"). Dropped here; the arm swing still clicks the menu.
                        // 26.x clients send a left click on an entity as its own ATTACK packet.
                        Object pl = e.getPlayer();
                        if (pl instanceof org.bukkit.entity.Player p) {
                            int target = e.getPacketType() == PacketType.Play.Client.ATTACK
                                    ? new com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientAttack(e).getEntityId()
                                    : new com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity(e).getEntityId();
                            if (target == p.getEntityId()) {
                                e.setCancelled(true);
                            }
                        }
                        return;
                    }
                    RotationCallback rcb = rotationCallback;
                    InputCallback icb = inputCallback;
                    var type = e.getPacketType();
                    if (type == PacketType.Play.Client.PLAYER_ROTATION) {
                        if (rcb != null) {
                            WrapperPlayClientPlayerRotation w = new WrapperPlayClientPlayerRotation(e);
                            rcb.onRotate(e.getUser().getUUID(), w.getYaw(), w.getPitch());
                        }
                    } else if (type == PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION) {
                        if (rcb != null) {
                            WrapperPlayClientPlayerPositionAndRotation w = new WrapperPlayClientPlayerPositionAndRotation(e);
                            rcb.onRotate(e.getUser().getUUID(), w.getYaw(), w.getPitch());
                        }
                    } else if (type == PacketType.Play.Client.PLAYER_INPUT) {
                        if (icb != null) {
                            try {
                                WrapperPlayClientPlayerInput w = new WrapperPlayClientPlayerInput(e);
                                icb.onInput(e.getUser().getUUID(), w.isForward(), w.isBackward(), w.isLeft(), w.isRight(), w.isJump());
                            } catch (Throwable ignored) {}
                        }
                    } else if (type == PacketType.Play.Client.STEER_VEHICLE) {
                        if (icb != null) {
                            try {
                                WrapperPlayClientSteerVehicle w = new WrapperPlayClientSteerVehicle(e);
                                icb.onInput(e.getUser().getUUID(), w.getForward() > 0.2f, w.getForward() < -0.2f, w.getSideways() > 0.2f, w.getSideways() < -0.2f, w.isJump());
                            } catch (Throwable ignored) {}
                        }
                    }
                }

                @Override
                public void onPacketSend(PacketSendEvent e) {
                    if (e.getUser() == null || e.getUser().getUUID() == null) return;
                    UUID id = e.getUser().getUUID();
                    HudState st = HUD.computeIfAbsent(id, k -> new HudState());
                    var type = e.getPacketType();
                    if (st.debugUntil > 0 && System.currentTimeMillis() < st.debugUntil
                            && st.debugSeen.add(String.valueOf(type))) {
                        Bukkit.getLogger().info("[KaizerCore] hide-hud debug: " + e.getUser().getName() + " <- " + type
                                + (e.isCancelled() ? " (already cancelled)" : ""));
                    }

                    if (type == PacketType.Play.Server.DISPLAY_SCOREBOARD) {
                        WrapperPlayServerDisplayScoreboard w = new WrapperPlayServerDisplayScoreboard(e);
                        int pos = w.getPosition();
                        if (pos == 1 || pos >= 3) {
                            String name = w.getScoreName();
                            if (name == null || name.isEmpty()) st.sidebars.remove(pos);
                            else {
                                st.sidebars.put(pos, name);
                                if (st.hideScoreboard) e.setCancelled(true);
                            }
                        }
                    } else if (type == PacketType.Play.Server.SCOREBOARD_OBJECTIVE) {
                        WrapperPlayServerScoreboardObjective w = new WrapperPlayServerScoreboardObjective(e);
                        if (w.getMode() == WrapperPlayServerScoreboardObjective.ObjectiveMode.REMOVE) {
                            String obj = w.getName();
                            if (obj != null) {
                                Iterator<Map.Entry<Integer, String>> it = st.sidebars.entrySet().iterator();
                                while (it.hasNext()) {
                                    if (obj.equals(it.next().getValue())) it.remove();
                                }
                            }
                        }
                    } else if (type == PacketType.Play.Server.BOSS_BAR) {
                        WrapperPlayServerBossBar w = new WrapperPlayServerBossBar(e);
                        UUID barId = w.getUUID();
                        if (barId != null) {
                            synchronized (st.bossLock) {
                                var action = w.getAction();
                                switch (action) {
                                    case ADD -> {
                                        BossEntry be = new BossEntry();
                                        be.title = w.getTitle() != null ? w.getTitle() : Component.empty();
                                        be.health = Float.isFinite(w.getHealth()) ? Math.max(0f, Math.min(1f, w.getHealth())) : 1f;
                                        be.color = w.getColor() != null ? w.getColor() : BossBar.Color.PINK;
                                        be.overlay = w.getOverlay() != null ? w.getOverlay() : BossBar.Overlay.PROGRESS;
                                        be.flags = w.getFlags() != null && !w.getFlags().isEmpty()
                                                ? EnumSet.copyOf(w.getFlags())
                                                : EnumSet.noneOf(BossBar.Flag.class);
                                        st.bossBars.put(barId, be);
                                    }
                                    case REMOVE -> st.bossBars.remove(barId);
                                    case UPDATE_HEALTH -> {
                                        BossEntry be = st.bossBars.get(barId);
                                        if (be != null && Float.isFinite(w.getHealth())) {
                                            be.health = Math.max(0f, Math.min(1f, w.getHealth()));
                                        }
                                    }
                                    case UPDATE_TITLE -> {
                                        BossEntry be = st.bossBars.get(barId);
                                        if (be != null && w.getTitle() != null) be.title = w.getTitle();
                                    }
                                    case UPDATE_STYLE -> {
                                        BossEntry be = st.bossBars.get(barId);
                                        if (be != null) {
                                            if (w.getColor() != null) be.color = w.getColor();
                                            if (w.getOverlay() != null) be.overlay = w.getOverlay();
                                        }
                                    }
                                    case UPDATE_FLAGS -> {
                                        BossEntry be = st.bossBars.get(barId);
                                        if (be != null) {
                                            be.flags = w.getFlags() != null && !w.getFlags().isEmpty()
                                                    ? EnumSet.copyOf(w.getFlags())
                                                    : EnumSet.noneOf(BossBar.Flag.class);
                                        }
                                    }
                                }
                                if (st.hideBossBars) {
                                    if (action == WrapperPlayServerBossBar.Action.REMOVE) {
                                        if (!st.clientBossBars.remove(barId)) e.setCancelled(true);
                                    } else {
                                        e.setCancelled(true);
                                    }
                                } else {
                                    if (action == WrapperPlayServerBossBar.Action.ADD) {
                                        st.clientBossBars.add(barId);
                                    } else if (action == WrapperPlayServerBossBar.Action.REMOVE) {
                                        st.clientBossBars.remove(barId);
                                    } else if (!st.clientBossBars.contains(barId)) {
                                        // Guard against Minecraft client BossHealthOverlay NPE when an UPDATE_* packet
                                        // arrives for a bar the client does not currently have (e.g. async BetterHud race).
                                        // Cancel the UPDATE_* and replace it with a full ADD (which already carries the
                                        // updated field from the switch above) so UPDATE_* can never precede ADD on the wire.
                                        e.setCancelled(true);
                                        BossEntry be = st.bossBars.get(barId);
                                        if (be != null) {
                                            st.clientBossBars.add(barId);
                                            e.getUser().sendPacketSilently(buildBossBarAdd(barId, be));
                                        }
                                    }
                                }
                            }
                        }
                    } else if (type == PacketType.Play.Server.ACTION_BAR) {
                        // an empty one (ours, see quietActionBar) may pass: it clears the bar
                        if (st.hideActionBar && !isEmptyActionBar(e)) e.setCancelled(true);
                    } else if (type == PacketType.Play.Server.SYSTEM_CHAT_MESSAGE) {
                        if (st.hideActionBar) {
                            WrapperPlayServerSystemChatMessage w = new WrapperPlayServerSystemChatMessage(e);
                            if (w.isOverlay()) e.setCancelled(true);
                        }
                    } else if (type == PacketType.Play.Server.CHANGE_GAME_STATE) {
                        WrapperPlayServerChangeGameState w = new WrapperPlayServerChangeGameState(e);
                        RainGuard.Event re = w.getReason() == null ? null : switch (w.getReason()) {
                            // event 1 (the game: rain starts, from level 0) and event 2 (rain stops, from level 1):
                            // PacketEvents names them after the level the client sets, the other way round
                            case END_RAINING -> RainGuard.Event.DRY;
                            case BEGIN_RAINING -> RainGuard.Event.WET;
                            case RAIN_LEVEL_CHANGE -> RainGuard.Event.RAIN_LEVEL;
                            case THUNDER_LEVEL_CHANGE -> RainGuard.Event.THUNDER_LEVEL;
                            default -> null;
                        };
                        if (re != null && st.rain.onPacket(re, w.getValue())) e.setCancelled(true);
                    } else if (type == PacketType.Play.Server.JOIN_GAME || type == PacketType.Play.Server.RESPAWN) {
                        st.rain.onNewWorld();
                    }
                }
            });
        }

        static void shutdown() {
            for (Player p : Bukkit.getOnlinePlayers()) {
                HudState st = HUD.get(p.getUniqueId());
                if (st != null && (st.hideActionBar || st.hideBossBars || st.hideScoreboard || st.fakeSpectator)) {
                    try { showHud(p); } catch (Throwable ignored) {}
                }
                if (st != null && st.rain.hidden()) {
                    try { hideRain(p, false); } catch (Throwable ignored) {}
                }
            }
            if (listener != null) {
                PacketEvents.getAPI().getEventManager().unregisterListener(listener);
                listener = null;
            }
            rotationCallback = null;
            inputCallback = null;
            HUD.clear();
        }

        static void forget(UUID id) {
            HUD.remove(id);
        }

        static void hideHud(Player player, boolean actionBar, boolean bossBars, boolean scoreboard) {
            HudState st = HUD.computeIfAbsent(player.getUniqueId(), k -> new HudState());
            if (Bukkit.getPluginManager().getPlugin("KaizerCore") != null
                    && Bukkit.getPluginManager().getPlugin("KaizerCore").getConfig().getBoolean("java.hide-hud.debug", false)) {
                st.debugSeen.clear();
                st.debugUntil = System.currentTimeMillis() + 10_000L;
                Bukkit.getLogger().info("[KaizerCore] hide-hud debug: logging the packets " + player.getName()
                        + " gets for 10 s (action-bar=" + actionBar + ", boss-bars=" + bossBars + ", scoreboard=" + scoreboard + ")");
            }
            st.hideActionBar = actionBar;
            st.hideScoreboard = scoreboard;
            var pm = PacketEvents.getAPI().getPlayerManager();
            if (actionBar) {
                pm.sendPacket(player, new WrapperPlayServerActionBar(Component.empty()));
            }
            if (scoreboard) {
                if (!st.sidebars.containsKey(1)) {
                    pm.sendPacketSilently(player, new WrapperPlayServerDisplayScoreboard(1, ""));
                }
                for (Integer slot : st.sidebars.keySet()) {
                    pm.sendPacketSilently(player, new WrapperPlayServerDisplayScoreboard(slot, ""));
                }
            }
            User user = pm.getUser(player);
            Object ch = user != null ? user.getChannel() : null;
            if (ch != null && ChannelHelper.isOpen(ch)) {
                ChannelHelper.runInEventLoop(ch, () -> {
                    synchronized (st.bossLock) {
                        st.hideBossBars = bossBars;
                        if (bossBars && ChannelHelper.isOpen(ch)) {
                            for (UUID barId : new java.util.ArrayList<>(st.clientBossBars)) {
                                user.sendPacketSilently(new WrapperPlayServerBossBar(barId, WrapperPlayServerBossBar.Action.REMOVE));
                            }
                            st.clientBossBars.clear();
                        }
                    }
                });
            } else {
                synchronized (st.bossLock) {
                    st.hideBossBars = bossBars;
                    if (bossBars) st.clientBossBars.clear();
                }
            }
        }

        private static WrapperPlayServerBossBar buildBossBarAdd(UUID barId, BossEntry be) {
            WrapperPlayServerBossBar add = new WrapperPlayServerBossBar(barId, WrapperPlayServerBossBar.Action.ADD);
            add.setTitle(be.title != null ? be.title : Component.empty());
            add.setHealth(Float.isFinite(be.health) ? Math.max(0f, Math.min(1f, be.health)) : 1f);
            add.setColor(be.color != null ? be.color : BossBar.Color.PINK);
            add.setOverlay(be.overlay != null ? be.overlay : BossBar.Overlay.PROGRESS);
            add.setFlags(be.flags != null ? EnumSet.copyOf(be.flags) : EnumSet.noneOf(BossBar.Flag.class));
            return add;
        }

        static void quietActionBar(Player player) {
            HudState st = HUD.get(player.getUniqueId());
            if (st == null || !st.hideActionBar) return;
            PacketEvents.getAPI().getPlayerManager().sendPacket(player, new WrapperPlayServerActionBar(Component.empty()));
        }

        private static boolean isEmptyActionBar(PacketSendEvent e) {
            try {
                Component c = new WrapperPlayServerActionBar(e).getActionBarText();
                return c == null || net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(c).isEmpty();
            } catch (Throwable t) {
                return false;
            }
        }

        static void showHud(Player player) {
            HudState st = HUD.get(player.getUniqueId());
            if (st == null) return;
            if (st.fakeSpectator) setHideVanillaHud(player, false);
            boolean hadScoreboard = st.hideScoreboard;
            st.hideActionBar = false;
            st.hideScoreboard = false;
            var pm = PacketEvents.getAPI().getPlayerManager();
            if (hadScoreboard) {
                for (Map.Entry<Integer, String> en : st.sidebars.entrySet()) {
                    pm.sendPacketSilently(player, new WrapperPlayServerDisplayScoreboard(en.getKey(), en.getValue()));
                }
            }
            // Restore all BossBars on the player's Netty EventLoop BEFORE clearing hideBossBars so any
            // already-queued UPDATE_* packets from async HUD plugins (e.g. BetterHud) are cancelled
            // while hidden, and every ADD is written strictly ahead of all subsequent UPDATE_* packets.
            User user = pm.getUser(player);
            Object ch = user != null ? user.getChannel() : null;
            if (ch != null && ChannelHelper.isOpen(ch)) {
                ChannelHelper.runInEventLoop(ch, () -> {
                    synchronized (st.bossLock) {
                        if (st.hideBossBars) {
                            if (ChannelHelper.isOpen(ch)) {
                                for (Map.Entry<UUID, BossEntry> en : st.bossBars.entrySet()) {
                                    UUID barId = en.getKey();
                                    if (st.clientBossBars.add(barId)) {
                                        user.sendPacketSilently(buildBossBarAdd(barId, en.getValue()));
                                    }
                                }
                            }
                            st.hideBossBars = false;
                        }
                    }
                });
            } else {
                synchronized (st.bossLock) {
                    st.hideBossBars = false;
                    st.clientBossBars.clear();
                }
            }
        }

        static void safeUpdateBossBarTitle(Player player, UUID barId, Component title) {
            HudState st = HUD.get(player.getUniqueId());
            if (st == null) return;
            var pm = PacketEvents.getAPI().getPlayerManager();
            User user = pm.getUser(player);
            Object ch = user != null ? user.getChannel() : null;
            if (ch == null || !ChannelHelper.isOpen(ch)) return;
            ChannelHelper.runInEventLoop(ch, () -> {
                synchronized (st.bossLock) {
                    BossEntry be = st.bossBars.get(barId);
                    if (be != null) be.title = title;
                    if (st.hideBossBars || !st.clientBossBars.contains(barId) || !ChannelHelper.isOpen(ch)) return;
                    WrapperPlayServerBossBar pkt = new WrapperPlayServerBossBar(
                            barId, WrapperPlayServerBossBar.Action.UPDATE_TITLE);
                    pkt.setTitle(title);
                    user.sendPacketSilently(pkt);
                }
            });
        }

        static void hideRain(Player player, boolean hide) {
            HudState st = HUD.computeIfAbsent(player.getUniqueId(), k -> new HudState());
            User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
            Object ch = user != null ? user.getChannel() : null;
            if (ch == null || !ChannelHelper.isOpen(ch)) {
                if (!hide) st.rain.show(0f, 0f);
                return;
            }
            // used only when no weather packet was seen since the player joined (plugin reloaded)
            org.bukkit.WeatherType own = player.getPlayerWeather();
            boolean storm = own != null ? own == org.bukkit.WeatherType.DOWNFALL : player.getWorld().hasStorm();
            float rainNow = storm ? 1f : 0f, thunderNow = storm && player.getWorld().isThundering() ? 1f : 0f;
            // on the network thread, in order with the server's own weather packets
            ChannelHelper.runInEventLoop(ch, () -> {
                float[] level = hide ? (st.rain.hide() ? new float[]{0f, 0f} : null) : st.rain.show(rainNow, thunderNow);
                if (level == null || !ChannelHelper.isOpen(ch)) return;
                user.sendPacketSilently(new WrapperPlayServerChangeGameState(WrapperPlayServerChangeGameState.Reason.RAIN_LEVEL_CHANGE, level[0]));
                user.sendPacketSilently(new WrapperPlayServerChangeGameState(WrapperPlayServerChangeGameState.Reason.THUNDER_LEVEL_CHANGE, level[1]));
            });
        }

        static void setHideVanillaHud(Player player, boolean hide) {
            HudState st = HUD.computeIfAbsent(player.getUniqueId(), k -> new HudState());
            var pm = PacketEvents.getAPI().getPlayerManager();
            if (hide) {
                st.fakeSpectator = true;
                pm.sendPacketSilently(player, new WrapperPlayServerChangeGameState(
                        WrapperPlayServerChangeGameState.Reason.CHANGE_GAME_MODE, 3f));
            } else if (st.fakeSpectator) {
                st.fakeSpectator = false;
                pm.sendPacketSilently(player, new WrapperPlayServerChangeGameState(
                        WrapperPlayServerChangeGameState.Reason.CHANGE_GAME_MODE, gameModeId(player.getGameMode())));
            }
        }

        private static float gameModeId(GameMode gm) {
            if (gm == null) return 0f;
            return switch (gm) {
                case CREATIVE -> 1f;
                case ADVENTURE -> 2f;
                case SPECTATOR -> 3f;
                default -> 0f;
            };
        }

        private static final int IDX_TEXT = 23;
        private static final int IDX_BG_COLOR = 25;

        static Object userHandle(Player player) {
            return PacketEvents.getAPI().getPlayerManager().getUser(player);
        }

        private static User resolveUser(Object userHandle, Player player) {
            if (userHandle instanceof User u) return u;
            return player != null ? PacketEvents.getAPI().getPlayerManager().getUser(player) : null;
        }

        static void teleport(Object userHandle, Player player, int entityId, double x, double y, double z, float yaw, float pitch) {
            User u = resolveUser(userHandle, player);
            if (u != null) {
                u.sendPacketSilently(new WrapperPlayServerEntityTeleport(entityId, new Vector3d(x, y, z), yaw, pitch, false));
            }
        }

        static void writeTeleport(Object userHandle, Player player, int entityId, double x, double y, double z, float yaw, float pitch) {
            User u = resolveUser(userHandle, player);
            if (u != null) {
                u.writePacketSilently(new WrapperPlayServerEntityTeleport(entityId, new Vector3d(x, y, z), yaw, pitch, false));
            }
        }

        static void writeText(Object userHandle, Player player, int entityId, Component text) {
            User u = resolveUser(userHandle, player);
            if (u != null) {
                u.writePacketSilently(new WrapperPlayServerEntityMetadata(entityId,
                        List.of(new EntityData<>(IDX_TEXT, EntityDataTypes.ADV_COMPONENT, text))));
            }
        }

        static void writeBgColor(Object userHandle, Player player, int entityId, int argb) {
            User u = resolveUser(userHandle, player);
            if (u != null) {
                u.writePacketSilently(new WrapperPlayServerEntityMetadata(entityId,
                        List.of(new EntityData<>(IDX_BG_COLOR, EntityDataTypes.INT, argb))));
            }
        }

        static void writeLookLevel(Object userHandle, Player player, double eyeX, double eyeY, double eyeZ, float yaw) {
            User u = resolveUser(userHandle, player);
            if (u != null) {
                double yr = Math.toRadians(yaw);
                Vector3d target = new Vector3d(eyeX - Math.sin(yr) * 100.0, eyeY, eyeZ + Math.cos(yr) * 100.0);
                u.writePacketSilently(new WrapperPlayServerFacePlayer(
                        WrapperPlayServerFacePlayer.EntitySection.EYES, target, null));
            }
        }

        static void flush(Object userHandle, Player player) {
            User u = resolveUser(userHandle, player);
            if (u != null) u.flushPackets();
        }

        static void lookLevel(Player player, double eyeX, double eyeY, double eyeZ, float yaw) {
            double yr = Math.toRadians(yaw);
            Vector3d target = new Vector3d(eyeX - Math.sin(yr) * 100.0, eyeY, eyeZ + Math.cos(yr) * 100.0);
            WrapperPlayServerFacePlayer pkt = new WrapperPlayServerFacePlayer(
                    WrapperPlayServerFacePlayer.EntitySection.EYES, target, null);
            PacketEvents.getAPI().getPlayerManager().sendPacketSilently(player, pkt);
        }

        static void passenger(Player player, int vehicleId) {
            PacketEvents.getAPI().getPlayerManager().sendPacket(player, new WrapperPlayServerSetPassengers(vehicleId, new int[]{player.getEntityId()}));
        }

        static void flags(Player player, byte flags) {
            // entity data index 0 = shared flags byte (on fire, sneaking, sprinting, swimming, invisible, glowing, gliding)
            List<EntityData<?>> data = List.of(new EntityData<>(0, EntityDataTypes.BYTE, flags));
            PacketEvents.getAPI().getPlayerManager().sendPacket(player, new WrapperPlayServerEntityMetadata(player.getEntityId(), data));
        }

        static void send(Player player, int entityId) {
            PacketEvents.getAPI().getPlayerManager().sendPacket(player, new WrapperPlayServerCamera(entityId));
        }

        static void hideHands(Player player, int heldSlot) {
            // player inventory window 0: hotbar = slots 36..44, off hand = 45
            PacketEvents.getAPI().getPlayerManager().sendPacketSilently(player, new WrapperPlayServerSetSlot(0, 0, 36 + heldSlot, ItemStack.EMPTY));
            PacketEvents.getAPI().getPlayerManager().sendPacketSilently(player, new WrapperPlayServerSetSlot(0, 0, 45, ItemStack.EMPTY));
        }
    }
}
