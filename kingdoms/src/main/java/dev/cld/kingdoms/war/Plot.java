package dev.cld.kingdoms.war;

import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Random;

// Заговор против короля-игрока (ответ 72 анкеты механик): зреет при недовольстве столицы и честолюбивых людях на должностях.
// Король узнаёт о нём от верного канцлера или за деньги у советника, давит арестом или откупом. Иначе через DAYS дней удар.
public final class Plot {
    private Plot() {}

    static final int DAYS = 6;
    private static final Random RND = new Random();

    private static String key(Kingdom k) { return "cons|" + k.id; }

    public static boolean active(Realm realm, Kingdom k) { return realm.flags.getOrDefault(key(k), 0) > 0; }

    private static boolean known(Realm realm, Kingdom k) { return realm.flags.getOrDefault(key(k) + "|known", 0) > 0; }

    // кто во главе: человек с должности или знатный дом
    private static Component leader(Realm realm, Kingdom k) {
        int o = realm.flags.getOrDefault(key(k) + "|lead", 0) - 1;
        String who = o < 0 ? null : Offices.holderName(realm, k, o);
        return who == null ? tr("cons.nobles") : Component.literal(who);
    }

    private static void end(Realm realm, Kingdom k) {
        realm.flags.remove(key(k));
        realm.flags.remove(key(k) + "|known");
        realm.flags.remove(key(k) + "|lead");
        realm.setDirty();
    }

    // честолюбивый человек на должности или -1
    private static int ambitious(Realm realm, Kingdom k) {
        for (int o = 0; o < Offices.COUNT; o++) if (Offices.loyalty(realm, k, o) == 2) return o;
        return -1;
    }

    public static boolean start(Realm realm, Kingdom k, long day) {
        if (k.player == null || active(realm, k)) return false;
        realm.flags.put(key(k), (int) day + 1);
        realm.flags.put(key(k) + "|lead", ambitious(realm, k) + 1);
        realm.setDirty();
        return true;
    }

    // раз в день для каждой державы
    static void day(MinecraftServer server, Realm realm, Kingdom k, long day) {
        if (k.player == null) {
            if (active(realm, k)) end(realm, k);
            return;
        }
        Site cap = realm.site(k.capital);
        ServerPlayer king = server.getPlayerList().getPlayer(k.player);
        if (!active(realm, k)) {
            int risk = Math.max(0, (cap == null ? 0 : cap.unrest) - 40) / 4 + (k.tax > 20 ? 3 : 0);
            for (int o = 0; o < Offices.COUNT; o++) if (Offices.loyalty(realm, k, o) == 2) risk += 6;
            if (risk <= 0 || RND.nextInt(100) >= risk || !start(realm, k, day)) return;
        }
        // верный и умелый канцлер сам приносит весть
        if (!known(realm, k) && Offices.skill(realm, k, Offices.CHANCELLOR) >= 2 && Offices.loyalty(realm, k, Offices.CHANCELLOR) == 0) {
            realm.flags.put(key(k) + "|known", 1);
            realm.setDirty();
            if (king != null) king.sendSystemMessage(tr("cons.warn", Offices.holderName(realm, k, Offices.CHANCELLOR), leader(realm, k)).withStyle(ChatFormatting.GOLD));
        }
        if (day + 1 - realm.flags.get(key(k)) >= DAYS) strike(server, realm, k);
    }

    // удар заговорщиков: маршал может его отбить, иначе казна, недовольство и убийцы
    public static void strike(MinecraftServer server, Realm realm, Kingdom k) {
        if (!active(realm, k) || k.player == null) return;
        ServerPlayer king = server.getPlayerList().getPlayer(k.player);
        int lead = realm.flags.getOrDefault(key(k) + "|lead", 0) - 1;
        Component who = leader(realm, k);
        boolean guard = Offices.skill(realm, k, Offices.MARSHAL) >= 2 && Offices.loyalty(realm, k, Offices.MARSHAL) != 2;
        end(realm, k);
        if (lead >= 0) Offices.vacate(realm, k, lead);
        if (guard) {
            if (king != null) king.sendSystemMessage(tr("cons.foiled", who).withStyle(ChatFormatting.GREEN));
            return;
        }
        int loot = Math.max(0, k.treasury) / 3;
        k.treasury -= loot;
        for (Site s : realm.sites) if (s.kingdom == k.id) s.unrest = Math.min(100, s.unrest + 15);
        realm.setDirty();
        if (king != null) {
            king.sendSystemMessage(tr("cons.strike", who, loot).withStyle(ChatFormatting.RED));
            // двое преданных гвардейцев не подпускают убийц к королю
            if (Guard.loyal(realm, k) >= 2) {
                king.sendSystemMessage(tr("cons.guarded").withStyle(ChatFormatting.GREEN));
            } else if (king.level() == server.overworld() && !king.isCreative() && !king.isSpectator()) {
                for (int i = 0; i < 3; i++) {
                    BlockPos pos = Squad.free(server.overworld(), king.blockPosition());
                    // свободной клетки рядом нет (король в тесной комнате): убийца встаёт на его клетку, она точно свободна
                    if (!server.overworld().getBlockState(pos).getCollisionShape(server.overworld(), pos).isEmpty()
                            || !server.overworld().getBlockState(pos.above()).getCollisionShape(server.overworld(), pos.above()).isEmpty()) pos = king.blockPosition();
                    Soldier s = Squad.outlaw(server.overworld(), pos, k.nation, false, true, i);
                    if (s == null) continue;
                    s.foe = king.getUUID();
                    s.setCustomName(Component.translatable("cld_kingdoms.talk.cons.killer"));
                }
            }
        }
        Site cap = realm.site(k.capital);
        if (cap != null && cap.unrest >= 80) Crown.onRiot(server, realm, k, cap);
    }

    public static void topics(List<String> out, Realm realm, ServerPlayer p, Kingdom k, String role, String topic) {
        if (role == null || !role.startsWith(Residents.ADVISOR) || !Crown.king(k, p.getUUID())) return;
        if (!topic.startsWith("cons")) {
            out.add("cons_ask");
            return;
        }
        if (active(realm, k) && known(realm, k)) {
            out.add("cons_arrest");
            out.add("cons_buy");
        }
    }

    public static MutableComponent talk(String topic, Realm realm, ServerPlayer p, Kingdom k) {
        if (!Crown.king(k, p.getUUID())) return tr("court.not_king");
        switch (topic) {
            case "cons_arrest" -> {
                if (!active(realm, k) || !known(realm, k)) return tr("cons.quiet");
                // без маршала стражу приходится нанимать
                boolean marshal = Offices.skill(realm, k, Offices.MARSHAL) > 0 && realm.flags.getOrDefault(key(k) + "|lead", 0) - 1 != Offices.MARSHAL;
                if (!marshal && k.treasury < 50) return tr("court.build_poor", 50, k.treasury);
                if (!marshal) k.treasury -= 50;
                Component who = leader(realm, k);
                int lead = realm.flags.getOrDefault(key(k) + "|lead", 0) - 1;
                end(realm, k);
                if (lead >= 0) Offices.vacate(realm, k, lead);
                Site cap = realm.site(k.capital);
                if (cap != null) cap.unrest = Math.min(100, cap.unrest + 6);
                realm.addHonor(p.getUUID(), 1);
                // гвардия видит твёрдую руку
                Guard.shift(realm, k, 5);
                Sim.info(p);
                return tr("cons.arrested", who);
            }
            case "cons_buy" -> {
                if (!active(realm, k) || !known(realm, k)) return tr("cons.quiet");
                if (k.treasury < 120) return tr("court.build_poor", 120, k.treasury);
                k.treasury -= 120;
                Component who = leader(realm, k);
                end(realm, k);
                realm.addHonor(p.getUUID(), -2);
                Sim.info(p);
                return tr("cons.bought", who);
            }
            default -> {
                if (active(realm, k) && known(realm, k)) return tr("cons.known", leader(realm, k), left(realm, k));
                // соглядатаи стоят денег
                if (k.treasury < 30) return tr("court.build_poor", 30, k.treasury);
                k.treasury -= 30;
                realm.setDirty();
                Sim.info(p);
                if (!active(realm, k)) return tr("cons.quiet");
                realm.flags.put(key(k) + "|known", 1);
                return tr("cons.found", leader(realm, k), left(realm, k));
            }
        }
    }

    private static int left(Realm realm, Kingdom k) { return Math.max(1, DAYS - (int) (realm.simDay + 1 - realm.flags.get(key(k)))); }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }
}
