package dev.cld.kingdoms.war;

import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.Rank;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.world.Site;
import java.util.List;
import net.machiavelli.minecolonytax.WarSystem;
import net.machiavelli.minecolonytax.data.WarData;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

// Дела войны своей колонии через капитана вместо команд чата War n Taxes (ответ 97 анкеты механик).
// Капитан выполняет то же, что делала команда: логика War n Taxes не тронута, её ответы приходят в чат.
public final class Envoy {
    private Envoy() {}

    private static boolean lord(ServerPlayer p) {
        for (IColony c : IMinecoloniesAPI.getInstance().getColonyManager().getAllColonies()) {
            Rank r = c.getPermissions().getRank(p.getUUID());
            if (r != null && r.isColonyManager() && (r.equals(c.getPermissions().getRankOwner()) || r.equals(c.getPermissions().getRankOfficer()))) return true;
        }
        return false;
    }

    // колония, которой объявили войну и ждут ответа хозяина
    private static int pending(ServerPlayer p) {
        for (WarData w : WarSystem.ACTIVE_WARS.values()) {
            if (!w.isJoinPhaseActive() || w.getColony() == null) continue;
            Rank r = w.getColony().getPermissions().getRank(p.getUUID());
            if (r != null && r.isColonyManager()) return w.getColony().getID();
        }
        return -1;
    }

    public static void topics(List<String> topics, ServerPlayer p, Site site, String role, String topic) {
        if (!Cfg.ENVOY.get() || !Residents.CAPTAIN.equals(role) || !lord(p)) return;
        topics.add("cw");
        if (!topic.startsWith("cw")) return;
        if (pending(p) >= 0) {
            topics.add("cw_accept");
            topics.add("cw_decline");
        }
        if (WarSystem.getActiveWarForPlayer(p) != null) {
            topics.add("cw_white");
            topics.add("cw_yield");
            topics.add("cw_ok");
            topics.add("cw_no");
            topics.add("cw_leave");
        } else {
            topics.add("cw_join");
        }
        topics.add("cw_vassals");
    }

    public static MutableComponent ask(String topic, ServerPlayer p, String role) {
        if (!Cfg.ENVOY.get() || !Residents.CAPTAIN.equals(role) || !lord(p)) return Component.translatable("cld_kingdoms.talk.cw.none");
        int pend = pending(p);
        String cmd = switch (topic) {
            case "cw" -> "wnt warinfo";
            case "cw_accept" -> pend < 0 ? null : "wnt war accept " + pend;
            case "cw_decline" -> pend < 0 ? null : "wnt war decline " + pend;
            case "cw_white" -> "wnt peace whitepeace";
            case "cw_yield" -> "wnt peace surrender";
            case "cw_ok" -> "wnt peace accept";
            case "cw_no" -> "wnt peace decline";
            case "cw_join" -> "wnt joinwar";
            case "cw_leave" -> "wnt leavewar";
            case "cw_vassals" -> "wnt vassals";
            default -> null;
        };
        if (cmd == null) return Component.translatable("cld_kingdoms.talk.cw.nothing");
        // от имени игрока, но с правом, которого у команд чата для него больше нет
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), cmd);
        return Component.translatable("cld_kingdoms.talk.cw." + (topic.equals("cw") ? "info" : "done"));
    }
}
