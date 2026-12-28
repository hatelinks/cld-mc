package dev.cld.kingdoms.trade;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.Words;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// банк у купца или советника в городах, замках и столицах (ответ 95 анкеты механик): вклад под процент, счёт один на все города
public final class Bank {
    private Bank() {}

    private static String key(UUID p) { return p + "|bank"; }

    public static boolean here(Site site, String role) {
        // как и заём: у купца или у советника
        return Cfg.BANK.get() && (Residents.TRADE.equals(role) || (role != null && role.startsWith(Residents.ADVISOR))) && site.type != SiteType.VILLAGE && site.type != SiteType.RUIN;
    }

    // остаток с начисленным процентом: начисляем за целые дни, простым процентом, до потолка
    public static int balance(Realm realm, UUID p, int day) {
        int sum = realm.flags.getOrDefault(key(p), 0);
        int last = realm.flags.getOrDefault(key(p) + "|day", day);
        if (day > last && sum > 0) {
            // доли изумруда не теряются: остаток в тысячных лежит до следующего раза
            long parts = (long) sum * Cfg.BANK_RATE.get() * (day - last) + realm.flags.getOrDefault(key(p) + "|rem", 0);
            realm.flags.put(key(p) + "|rem", (int) (parts % 1000L));
            sum = (int) Math.min(Math.max(sum, Cfg.BANK_MAX.get()), sum + parts / 1000L);
            realm.flags.put(key(p), sum);
        }
        realm.flags.put(key(p) + "|day", day);
        return sum;
    }

    public static void topics(List<String> topics, Site site, String role, String topic) {
        if (!here(site, role)) return;
        topics.add("bank");
        if (topic.startsWith("bank")) {
            topics.add("bank_in");
            topics.add("bank_in_all");
            topics.add("bank_out");
            topics.add("bank_out_all");
        }
    }

    public static MutableComponent ask(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, String role) {
        if (!here(site, role)) return Component.translatable("cld_kingdoms.talk.bank.no");
        int day = (int) (level.getDayTime() / 24000L);
        int sum = balance(realm, p.getUUID(), day), have = Law.emeralds(p);
        int n = switch (topic) {
            case "bank_in" -> Math.min(16, have);
            case "bank_in_all" -> have;
            case "bank_out" -> -Math.min(16, sum);
            case "bank_out_all" -> -sum;
            default -> 0;
        };
        if (topic.equals("bank")) return Component.translatable("cld_kingdoms.talk.bank.info", Words.emeralds(sum), Cfg.BANK_RATE.get() / 10.0, Cfg.BANK_MAX.get());
        if (n == 0) return Component.translatable(topic.startsWith("bank_in") ? "cld_kingdoms.talk.bank.poor" : "cld_kingdoms.talk.bank.empty");
        if (n > 0) Law.take(p, n);
        else for (int left = -n; left > 0; left -= 64) p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, Math.min(64, left)));
        sum += n;
        realm.flags.put(key(p.getUUID()), sum);
        realm.setDirty();
        Quests.sync(p);
        return Component.translatable(n > 0 ? "cld_kingdoms.talk.bank.in" : "cld_kingdoms.talk.bank.out", Words.emeralds(Math.abs(n)), Words.emeralds(sum));
    }
}
