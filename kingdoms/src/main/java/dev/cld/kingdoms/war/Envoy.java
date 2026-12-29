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
        // 0.36.2: цель для войны, набега, осады и вассалитета выбирают в разговоре, казна войны и налоговый уклад тоже тут
        for (int id : vassalAsk(p)) {
            IColony c = IMinecoloniesAPI.getInstance().getColonyManager().getColonyByWorld(id, p.serverLevel());
            if (c == null) continue;
            topics.add("cw_vasok_" + id + ":" + c.getName());
            topics.add("cw_vasno_" + id + ":" + c.getName());
        }
        topics.add("cw_attack");
        topics.add("cw_chest");
        topics.add("cw_policy");
        if (topic.equals("cw_attack")) for (IColony c : targets(p)) topics.add("cw_pick_" + c.getID() + ":" + c.getName());
        if (topic.startsWith("cw_pick_")) {
            String tail = topic.substring("cw_pick_".length());
            for (String what : new String[]{"war", "raid", "siege", "vas"}) topics.add("cw_" + what + "_" + tail);
        }
        if (topic.startsWith("cw_chest")) {
            topics.add("cw_chest_in");
            topics.add("cw_chest_out");
        }
        if (topic.startsWith("cw_policy")) for (String pol : POLICIES) topics.add("cw_policy_" + pol);
    }

    private static final String[] POLICIES = {"normal", "low", "high", "war_economy"};

    private static List<Integer> vassalAsk(ServerPlayer p) {
        List<Integer> out = new java.util.ArrayList<>();
        for (int id : net.machiavelli.minecolonytax.vassalization.VassalManager.pendingColonies()) {
            IColony c = IMinecoloniesAPI.getInstance().getColonyManager().getColonyByWorld(id, p.serverLevel());
            if (c == null) continue;
            Rank r = c.getPermissions().getRank(p.getUUID());
            if (r != null && r.isColonyManager()) out.add(id);
        }
        return out;
    }

    // чужие колонии игроков поближе, не больше восьми; поселения держав сюда не идут: с ними воюют державы
    private static List<IColony> targets(ServerPlayer p) {
        List<IColony> out = new java.util.ArrayList<>();
        dev.cld.kingdoms.world.Realm realm = dev.cld.kingdoms.world.Realm.get(p.server);
        for (IColony c : IMinecoloniesAPI.getInstance().getColonyManager().getColonies(p.serverLevel())) {
            Rank r = c.getPermissions().getRank(p.getUUID());
            if (r != null && r.isColonyManager()) continue;
            boolean npc = false;
            for (Site s : realm.sites) if (s.colonyId == c.getID()) npc = true;
            if (!npc) out.add(c);
        }
        out.sort(java.util.Comparator.comparingDouble(c -> c.getCenter().distSqr(p.blockPosition())));
        return out.size() > 8 ? out.subList(0, 8) : out;
    }

    private static String param(ServerPlayer p, String topic) {
        int cut = topic.indexOf(':'), from = topic.lastIndexOf('_', cut < 0 ? topic.length() : cut);
        int id;
        try {
            id = Integer.parseInt(topic.substring(from + 1, cut < 0 ? topic.length() : cut));
        } catch (NumberFormatException e) {
            return null;
        }
        IColony c = IMinecoloniesAPI.getInstance().getColonyManager().getColonyByWorld(id, p.serverLevel());
        if (c == null) return null;
        String head = topic.substring(0, from);
        // имя колонии в кавычках: в нём бывают пробелы
        String name = '"' + c.getName().replace("\"", "") + '"';
        return switch (head) {
            case "cw_war" -> "wnt wagewar " + name;
            case "cw_raid" -> "wnt raid " + name;
            case "cw_siege" -> "wnt besiege " + name;
            case "cw_vas" -> "wnt vassalize " + Cfg.VASSAL_ASK.get() + " " + name;
            case "cw_vasok" -> "wnt vassalaccept " + id;
            case "cw_vasno" -> "wnt vassaldecline " + id;
            default -> null;
        };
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
            case "cw_chest" -> "wnt warchest status";
            case "cw_chest_in" -> "wnt warchest deposit " + Cfg.CHEST_STEP.get();
            case "cw_chest_out" -> "wnt warchest withdraw " + Cfg.CHEST_STEP.get();
            case "cw_policy" -> "wnt taxpolicy";
            default -> topic.startsWith("cw_policy_") ? "wnt taxpolicy set " + topic.substring("cw_policy_".length()) : param(p, topic);
        };
        if (topic.equals("cw_attack")) return Component.translatable(targets(p).isEmpty() ? "cld_kingdoms.talk.cw.notarget" : "cld_kingdoms.talk.cw.attack");
        if (topic.startsWith("cw_pick_")) return Component.translatable("cld_kingdoms.talk.cw.pick", topic.substring(topic.indexOf(':') + 1), Cfg.VASSAL_ASK.get());
        if (cmd == null) return Component.translatable("cld_kingdoms.talk.cw.nothing");
        // от имени игрока, но с правом, которого у команд чата для него больше нет
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), cmd);
        return Component.translatable("cld_kingdoms.talk.cw." + (topic.equals("cw") || topic.equals("cw_chest") || topic.equals("cw_policy") ? "info" : "done"));
    }
}
