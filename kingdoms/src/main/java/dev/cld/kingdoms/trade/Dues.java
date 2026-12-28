package dev.cld.kingdoms.trade;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

// налог со сделок на рынке и пошлина у ворот для чужаков (ответ 62 анкеты механик)
public final class Dues {
    private Dues() {}

    // чужак платит за вход раз в день; свои, начиная с гостя, и друзья поселения не платят
    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.GATE_TOLL_ON.get() || server.getTickCount() % 60 != 7) return;
        ServerLevel level = server.overworld();
        int day = (int) (level.getDayTime() / 24000L);
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.isCreative()) continue;
            Site site = realm.at(p.getX(), p.getZ());
            if (site == null || site.state != Site.BUILT || site.type == SiteType.RUIN || site.type == SiteType.VILLAGE) continue;
            if (site.dist(p.getX(), p.getZ()) > site.radius) continue;
            Kingdom k = realm.kingdomOf(site);
            if (k == null || (k.player != null && k.player.equals(p.getUUID()))) continue;
            if (realm.rank(p.getUUID(), k.id)[0] >= 1 || Quests.level(realm.rep(p.getUUID(), site.id)) >= 1) continue;
            String flag = p.getUUID() + ":" + site.id + "|toll";
            if (realm.flags.getOrDefault(flag, -1) == day) continue;
            realm.flags.put(flag, day);
            int toll = Cfg.GATE_TOLL.get();
            if (Law.emeralds(p) >= toll) {
                Law.take(p, toll);
                k.treasury += toll;
                p.sendSystemMessage(Component.translatable("cld_kingdoms.dues.toll", site.name, dev.cld.kingdoms.Words.emeralds(toll)).withStyle(ChatFormatting.YELLOW));
            } else {
                realm.addRep(p.getUUID(), site.id, -1);
                p.sendSystemMessage(Component.translatable("cld_kingdoms.dues.toll_none", site.name).withStyle(ChatFormatting.YELLOW));
            }
            realm.setDirty();
        }
    }

    // налог державы со сделки копится долями и снимается целыми изумрудами
    public static void trade(Realm realm, ServerPlayer p, Kingdom k, int emeralds) {
        if (!Cfg.TRADE_TAX.get() || k == null || p.isCreative() || (k.player != null && k.player.equals(p.getUUID()))) return;
        String flag = p.getUUID() + ":k" + k.id + "|ttax";
        int part = realm.flags.getOrDefault(flag, 0) + emeralds * Math.max(0, k.tax);
        int due = part / 100;
        if (due > 0 && Law.emeralds(p) >= due) {
            Law.take(p, due);
            k.treasury += due;
            part -= due * 100;
            p.sendSystemMessage(Component.translatable("cld_kingdoms.dues.trade", dev.cld.kingdoms.Words.emeralds(due), k.tax).withStyle(ChatFormatting.GRAY));
        }
        realm.flags.put(flag, Math.min(part, 1000));
    }
}
