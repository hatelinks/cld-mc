package dev.cld.kingdoms.war;

import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Random;

// Придворные столицы (ответ 76 анкеты механик): шут говорит правду шутя, бард поёт о державе и за плату славит гостя.
public final class Courtiers {
    private Courtiers() {}

    public static final int JOKES = 6, SONGS = 4, SONG_PRICE = 5;

    public static void topics(List<String> out, Realm realm, ServerPlayer p, Site site, Kingdom k, String role, String topic) {
        if (Residents.JESTER.equals(role)) out.add("jest");
        if (Residents.BARD.equals(role)) {
            out.add("song");
            out.add("song_pay");
        }
    }

    public static MutableComponent talk(String topic, Realm realm, ServerPlayer p, Site site, Kingdom k) {
        Random r = new Random(realm.simDay * 31 + site.id * 7L + p.getUUID().getLeastSignificantBits() + p.tickCount / 200);
        if (topic.equals("jest")) {
            // шут первым знает, что при дворе неладно, и говорит это только королю
            if (Crown.king(k, p.getUUID()) && Plot.active(realm, k) && r.nextInt(2) == 0) return tr("jest.plot");
            if (site.unrest >= 50) return tr("jest.unrest");
            if (k.treasury < 80) return tr("jest.poor");
            if (k.tax > 15) return tr("jest.tax");
            return tr("jest." + r.nextInt(JOKES));
        }
        if (topic.equals("song_pay")) {
            String key = p.getUUID() + "|song|" + site.id;
            if (realm.flags.getOrDefault(key, -1) == (int) realm.simDay) return tr("song.again");
            if (Law.emeralds(p) < SONG_PRICE) return tr("song.poor", SONG_PRICE);
            Law.take(p, SONG_PRICE);
            realm.flags.put(key, (int) realm.simDay);
            realm.addRep(p.getUUID(), site.id, 2);
            realm.setDirty();
            return tr("song.praise", p.getGameProfile().getName());
        }
        return tr("song." + k.nation.key + "." + r.nextInt(SONGS), k.name, Dynasty.house(k));
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }
}
