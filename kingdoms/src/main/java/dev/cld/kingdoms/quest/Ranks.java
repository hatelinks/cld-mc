package dev.cld.kingdoms.quest;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.Words;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// привилегии рангов, церемония, потеря ранга и лен рыцаря (ответы 39-41 и 43 анкеты механик)
public final class Ranks {
    // с этого ранга повышает только правитель, с церемонией
    public static final int CEREMONY_FROM = 4;
    // ранг, с которого держава даёт деревню в лен
    public static final int FIEF_RANK = 6;

    private Ranks() {}

    private static String key(java.util.UUID id, String what, int n) { return id + ":" + what + n; }

    // можно ли повысить у этого собеседника
    public static boolean needRuler(Realm realm, ServerPlayer p, Kingdom k, String role) {
        if (!Cfg.RANK_PERKS.get() || Residents.RULER.equals(role)) return false;
        int[] r = realm.rank(p.getUUID(), k.id);
        return r[0] + 1 >= CEREMONY_FROM && Quests.canRise(realm, p.getUUID(), k.id);
    }

    // после повышения: сценка и подарок ранга
    public static void risen(Realm realm, ServerPlayer p, Kingdom k, int rank) {
        if (!Cfg.RANK_PERKS.get()) return;
        ServerLevel level = p.serverLevel();
        MutableComponent name = Component.translatable("cld_kingdoms.rank." + rank);
        if (rank >= CEREMONY_FROM) {
            p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("cld_kingdoms.rank.rite", name).withStyle(ChatFormatting.GOLD)));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(k.name)));
            level.playSound(null, p.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 2f, 0.8f);
            level.playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.NEUTRAL, 1f, 1f);
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1, p.getZ(), 60, 0.6, 0.8, 0.6, 0.3);
            // стража и двор рядом поворачиваются к посвящаемому
            for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(16), m -> !(m instanceof net.minecraft.world.entity.monster.Enemy))) {
                e.getNavigation().stop();
                e.getLookControl().setLookAt(p, 30, 30);
            }
        }
        ItemStack gift = switch (rank) {
            case 1 -> new ItemStack(Items.BREAD, 8);
            case 2 -> new ItemStack(Items.IRON_PICKAXE);
            case 3 -> banner(k);
            case 4 -> new ItemStack(Items.IRON_SWORD);
            case 5 -> new ItemStack(Items.SADDLE);
            case 6 -> new ItemStack(Items.IRON_HORSE_ARMOR);
            case 7 -> new ItemStack(Items.GOLDEN_HELMET);
            default -> ItemStack.EMPTY;
        };
        if (!gift.isEmpty()) {
            if (rank != 3 && rank != 1) gift.set(DataComponents.CUSTOM_NAME, Component.translatable("cld_kingdoms.rank.gift", name, k.name));
            p.getInventory().placeItemBackInInventory(gift);
        }
        if (rank == 5) {
            // оруженосцу дают коня
            Horse horse = EntityType.HORSE.create(level);
            if (horse != null) {
                horse.moveTo(p.getX() + 1.5, p.getY(), p.getZ(), p.getYRot(), 0);
                horse.setTamed(true);
                horse.setOwnerUUID(p.getUUID());
                horse.setPersistenceRequired();
                horse.equipSaddle(new ItemStack(Items.SADDLE), null);
                level.addFreshEntity(horse);
            }
        }
        MutableComponent perk = Component.translatable("cld_kingdoms.rank.perk." + Math.min(rank, 8));
        if (rank == FIEF_RANK) {
            Site fief = grant(realm, p, k);
            if (fief != null) perk.append(" ").append(Component.translatable("cld_kingdoms.rank.fief", fief.name, fief.x, fief.z));
        }
        p.sendSystemMessage(perk.withStyle(ChatFormatting.YELLOW));
    }

    private static ItemStack banner(Kingdom k) {
        ItemStack s = new ItemStack(k.nation == Nation.NORTH ? Items.LIGHT_BLUE_BANNER : k.nation == Nation.DESERT ? Items.YELLOW_BANNER : Items.RED_BANNER);
        s.set(DataComponents.CUSTOM_NAME, Component.translatable("cld_kingdoms.rank.banner", k.name));
        return s;
    }

    // лен: ближайшая к столице деревня державы без хозяина
    private static Site grant(Realm realm, ServerPlayer p, Kingdom k) {
        String mine = key(p.getUUID(), "fief|k", k.id);
        if (realm.flags.getOrDefault(mine, 0) > 0) return realm.site(realm.flags.get(mine) - 1);
        Site cap = realm.site(k.capital), best = null;
        double bd = Double.MAX_VALUE;
        for (Site s : realm.sites) {
            if (s.kingdom != k.id || s.type != SiteType.VILLAGE || realm.flags.getOrDefault("fief_taken|" + s.id, 0) > 0) continue;
            double d = cap == null ? 0 : cap.dist(s.x, s.z);
            if (d < bd) {
                bd = d;
                best = s;
            }
        }
        if (best == null) return null;
        realm.flags.put(mine, best.id + 1);
        realm.flags.put("fief_taken|" + best.id, 1);
        realm.setDirty();
        return best;
    }

    public static boolean lord(Realm realm, ServerPlayer p, Site site) {
        return realm.flags.getOrDefault(key(p.getUUID(), "fief|k", site.kingdom), 0) == site.id + 1;
    }

    public static void topics(List<String> topics, Realm realm, ServerPlayer p, Site site, String role, String topic) {
        if (!Cfg.RANK_PERKS.get() || !Residents.RULER.equals(role) || !lord(realm, p, site)) return;
        topics.add("fief");
        if (topic.startsWith("fief")) {
            topics.add("fief_low");
            topics.add("fief_fair");
            topics.add("fief_high");
        }
    }

    // подать с лена: копится по дням, высокая злит деревню, низкая радует
    public static MutableComponent ask(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site) {
        if (!lord(realm, p, site)) return Component.translatable("cld_kingdoms.talk.fief.no");
        String rate = key(p.getUUID(), "fief_rate|", site.id), last = key(p.getUUID(), "fief_day|", site.id);
        int day = (int) (level.getDayTime() / 24000L);
        if (topic.equals("fief_low")) realm.flags.put(rate, 1);
        if (topic.equals("fief_fair")) realm.flags.put(rate, 0);
        if (topic.equals("fief_high")) realm.flags.put(rate, 2);
        int mode = realm.flags.getOrDefault(rate, 0);
        if (!topic.equals("fief")) {
            realm.setDirty();
            return Component.translatable("cld_kingdoms.talk.fief.rate." + mode);
        }
        int days = Math.min(14, day - realm.flags.getOrDefault(last, day));
        realm.flags.put(last, day);
        realm.setDirty();
        if (days <= 0) return Component.translatable("cld_kingdoms.talk.fief.wait", Component.translatable("cld_kingdoms.talk.fief.rate." + mode));
        int pay = days * Cfg.FIEF_INCOME.get() * (mode == 2 ? 2 : 1) / (mode == 1 ? 2 : 1);
        for (int left = pay; left > 0; left -= 64) p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, Math.min(64, left)));
        int rep = mode == 2 ? -2 * days : mode == 1 ? 2 * days : 0;
        if (rep != 0) realm.addRep(p.getUUID(), site.id, rep);
        Quests.sync(p);
        return Component.translatable("cld_kingdoms.talk.fief.pay", days, Words.emeralds(pay), rep);
    }

    // раз в секунду: ранг падает у разыскиваемых и у тех, кого давно не видели в державе
    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.RANK_LOSS.get() || server.getTickCount() % 200 != 7) return;
        ServerLevel level = server.overworld();
        int day = (int) (level.getDayTime() / 24000L);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Site here = p.serverLevel() == level ? realm.at(p.getX(), p.getZ()) : null;
            for (Kingdom k : realm.kingdoms) {
                int[] r = realm.rank(p.getUUID(), k.id);
                if (r[0] < 1 || r[0] >= 8) continue;
                String seen = key(p.getUUID(), "seen|k", k.id), crime = key(p.getUUID(), "crime|k", k.id);
                if (here != null && here.kingdom == k.id) realm.flags.put(seen, day);
                int was = realm.flags.getOrDefault(seen, -1);
                if (was < 0) {
                    realm.flags.put(seen, day);
                    continue;
                }
                String why = null;
                if (realm.debt(p.getUUID(), k.id) >= Cfg.WANTED_DEBT.get() && realm.flags.getOrDefault(crime, -1) != day) {
                    realm.flags.put(crime, day);
                    why = "crime";
                } else if (r[0] >= CEREMONY_FROM && day - was > Cfg.RANK_ABSENCE.get()) {
                    realm.flags.put(seen, day);
                    why = "away";
                }
                if (why == null) continue;
                r[0]--;
                realm.setDirty();
                p.sendSystemMessage(Component.translatable("cld_kingdoms.rank.down." + why, k.name, Component.translatable("cld_kingdoms.rank." + r[0])).withStyle(ChatFormatting.RED));
                Quests.sync(p);
            }
        }
    }
}
