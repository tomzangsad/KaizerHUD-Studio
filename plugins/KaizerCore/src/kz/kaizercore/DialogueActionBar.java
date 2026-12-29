package kz.kaizercore;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerActionBar;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSystemChatMessage;
import net.kyori.adventure.text.Component;

import java.util.UUID;
import java.util.function.Predicate;

/**
 * A dialogue is drawn on the ActionBar, and so are the health and mana lines of other plugins: while a player talks,
 * theirs do not arrive, or the dialogue would flicker. Needs PacketEvents; only loaded when it is there.
 */
final class DialogueActionBar {

    /** Insertion of our own ActionBars: invisible, and it stays on the component in the packet */
    static final String MARK = "kzdlg";

    private final PacketListenerCommon listener;

    DialogueActionBar(Predicate<UUID> talking) {
        listener = PacketEvents.getAPI().getEventManager().registerListener(new PacketListenerAbstract(PacketListenerPriority.LOWEST) {
            @Override
            public void onPacketSend(PacketSendEvent e) {
                boolean bar = e.getPacketType() == PacketType.Play.Server.ACTION_BAR;
                if (!bar && e.getPacketType() != PacketType.Play.Server.SYSTEM_CHAT_MESSAGE) return;
                UUID id = e.getUser() == null ? null : e.getUser().getUUID();
                if (id == null || !talking.test(id)) return;
                try {
                    if (bar) {
                        Component c = new WrapperPlayServerActionBar(e).getActionBarText();
                        if (c == null || !MARK.equals(c.insertion())) e.setCancelled(true);
                    } else if (new WrapperPlayServerSystemChatMessage(e).isOverlay()) {
                        e.setCancelled(true);
                    }
                } catch (Throwable unreadable) {
                    // a component this PacketEvents version cannot read: let it through
                }
            }
        });
    }

    void close() {
        try {
            PacketEvents.getAPI().getEventManager().unregisterListener(listener);
        } catch (Throwable ignored) {
            // PacketEvents is already off
        }
    }
}
