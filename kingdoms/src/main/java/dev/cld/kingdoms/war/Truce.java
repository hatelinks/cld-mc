package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.quest.Camps;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

// Шатёр перемирия (ответ 66 анкеты механик): после нескольких дней осады между лагерем и стенами встаёт шатёр,
// в нём послы обеих держав, между шатром и городом бегает гонец. Игрок может склонить послов к миру или сорвать переговоры.
public final class Truce {
    private static final int W = 11, D = 11;
    private static final int UP = 1, BAD = 3, BROKEN = 4;
    private static final String TAG = "cld_ktruce", ROLE = "cld_ktruce_role";

    private Truce() {}

    private static String key(int site) { return "truce|" + site; }

    // для команды проверки: что с шатром перемирия у этого поселения
    public static String state(Realm realm, int site) {
        int st = realm.flags.getOrDefault(key(site), 0);
        War w = Siege.warFor(realm, site);
        if (st == UP) return "tent stands at " + pos(realm, site)[0] + " " + pos(realm, site)[1] + " " + pos(realm, site)[2];
        if (st == BAD) return "no flat dry place for a tent";
        if (st == BROKEN) return "talks broken";
        if (w == null || !Siege.live(realm, site)) return "no tent without a camp";
        return "tent waits: siege day " + (realm.simDay - w.start) + " of " + Cfg.TRUCE_DAYS.get() + ", score " + w.score;
    }

    // раз в секунду, работа раз в 5 секунд
    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.TRUCE.get() || server.getTickCount() % 100 != 67) return;
        ServerLevel level = server.overworld();
        for (Site t : realm.sites) {
            int st = realm.flags.getOrDefault(key(t.id), 0);
            War w = Siege.warFor(realm, t.id);
            if (w == null || !Siege.live(realm, t.id)) {
                // война кончилась: послы уходят, шатёр остаётся пустым
                if (st != 0) leave(level, realm, t);
                continue;
            }
            // война часто кончается раньше срока перевесом одной стороны, поэтому шатёр ставят после нескольких дней осады или при большом перевесе
            if (st == BAD || st == BROKEN || realm.simDay - w.start < Cfg.TRUCE_DAYS.get() && Math.abs(w.score) < 8) continue;
            boolean near = false;
            for (ServerPlayer p : level.players()) if (!p.isSpectator() && t.dist(p.getX(), p.getZ()) < t.land() + 120) near = true;
            if (!near) continue;
            if (st == 0) st = build(level, realm, t, w);
            if (st == UP) men(level, realm, t, w);
        }
    }

    private static int[] pos(Realm realm, int site) {
        return new int[]{realm.flags.getOrDefault(key(site) + "|x", 0), realm.flags.getOrDefault(key(site) + "|y", 64), realm.flags.getOrDefault(key(site) + "|z", 0)};
    }

    private static int build(ServerLevel level, Realm realm, Site t, War w) {
        Kingdom a = realm.kingdom(w.a);
        if (a == null) return 0;
        int[] c = Siege.pos(realm, t.id);
        // между лагерем и стенами, но вне земли поселения и не в самом лагере
        int[] at = Camps.place(level, realm, c[0], c[2] - 26, "truce", a.nation, W, D, new int[]{c[0], c[2], 22});
        if (at != null && at.length == 0) return 0;
        if (at == null) {
            realm.flags.put(key(t.id), BAD);
            realm.setDirty();
            return BAD;
        }
        realm.flags.put(key(t.id), UP);
        realm.flags.put(key(t.id) + "|x", at[0]);
        realm.flags.put(key(t.id) + "|y", at[1]);
        realm.flags.put(key(t.id) + "|z", at[2]);
        realm.setDirty();
        KingdomsMod.LOG.info("Шатёр перемирия у {} поставлен: {} {} {}", t.name, at[0], at[1], at[2]);
        for (ServerPlayer p : level.players()) if (t.dist(p.getX(), p.getZ()) < t.land() + 120) p.sendSystemMessage(Component.translatable("cld_kingdoms.truce.up", t.name).withStyle(ChatFormatting.YELLOW));
        return UP;
    }

    private static java.util.List<Soldier> all(ServerLevel level, Site t, int[] c) {
        return level.getEntitiesOfClass(Soldier.class, new AABB(c[0] - 96, c[1] - 40, c[2] - 96, c[0] + 96, c[1] + 60, c[2] + 96), s -> s.duty == Soldier.ENVOY && s.getPersistentData().getInt(TAG) == t.id + 1);
    }

    // роли: 1 посол напавших, 2 посол города, 3 гонец
    private static void men(ServerLevel level, Realm realm, Site t, War w) {
        int[] c = pos(realm, t.id);
        if (!dev.cld.kingdoms.world.Chunks.ready(level, c[0] >> 4, c[2] >> 4)) return;
        Kingdom a = realm.kingdom(w.a), b = realm.kingdom(w.b);
        if (a == null || b == null) return;
        boolean[] have = new boolean[4];
        Soldier runner = null;
        for (Soldier s : all(level, t, c)) {
            int role = s.getPersistentData().getInt(ROLE);
            if (role >= 1 && role <= 3) have[role] = true;
            if (role == 3) runner = s;
        }
        for (int role = 1; role <= 3; role++) {
            if (have[role]) continue;
            Kingdom k = role == 1 ? a : b;
            BlockPos pos = Squad.free(level, new BlockPos(c[0] + (role == 3 ? 3 : 0), c[1] + 1, c[2] + (role == 1 ? 2 : role == 2 ? -2 : -4)));
            Soldier s = Squad.spawn(level, pos, k, null, 2);
            if (s == null) continue;
            s.duty = Soldier.ENVOY;
            if (role == 3) s.garb = Soldier.G_RUNNER;
            s.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(role == 3 ? Items.PAPER : Items.WRITABLE_BOOK));
            s.setCustomName(Component.translatable(role == 3 ? "cld_kingdoms.truce.runner" : "cld_kingdoms.truce.envoy", k.name));
            s.getPersistentData().putInt(TAG, t.id + 1);
            s.getPersistentData().putInt(ROLE, role);
            s.setOrder(Soldier.STAY);
            s.setPersistenceRequired();
            if (role == 3) runner = s;
        }
        // гонец ходит от шатра к воротам и обратно
        if (runner != null && runner.isAlive()) {
            double dx = t.x - c[0], dz = t.z - c[2], len = Math.max(1, Math.sqrt(dx * dx + dz * dz));
            BlockPos tent = new BlockPos(c[0] + 3, c[1] + 1, c[2] - 4);
            int fx = (int) (c[0] + dx / len * 40), fz = (int) (c[2] + dz / len * 40);
            BlockPos far = new BlockPos(fx, dev.cld.kingdoms.city.Stamp.ground(level, fx, fz) + 1, fz);
            // дошёл или застрял на полминуты: поворачивает обратно
            long now = level.getGameTime(), since = runner.getPersistentData().getLong("cld_ktruce_t");
            if (runner.errand == null) {
                runner.errand = far;
                runner.getPersistentData().putLong("cld_ktruce_t", now);
            } else if (runner.blockPosition().distSqr(runner.errand) < 16 || now - since > 600) {
                runner.errand = runner.errand.equals(far) ? tent : far;
                runner.getPersistentData().putLong("cld_ktruce_t", now);
            }
            if (runner.getNavigation().isDone()) runner.getNavigation().moveTo(runner.errand.getX() + 0.5, runner.errand.getY(), runner.errand.getZ() + 0.5, 1.2);
        }
    }

    private static void leave(ServerLevel level, Realm realm, Site t) {
        int[] c = pos(realm, t.id);
        if (realm.flags.containsKey(key(t.id) + "|x") && !dev.cld.kingdoms.world.Chunks.ready(level, c[0] >> 4, c[2] >> 4)) return;
        for (Soldier s : all(level, t, c)) s.discard();
        for (String k : new String[]{"", "|x", "|y", "|z", "|a", "|b"}) realm.flags.remove(key(t.id) + k);
        realm.setDirty();
    }

    // разговор с послом: пустая рука спрашивает, изумруды в руке идут на откуп
    public static boolean talk(ServerPlayer p, Soldier s) {
        ServerLevel level = p.serverLevel();
        Realm realm = Realm.get(level.getServer());
        int role = s.getPersistentData().getInt(ROLE);
        Site t = realm.site(s.getPersistentData().getInt(TAG) - 1);
        if (t == null) return false;
        War w = Siege.warFor(realm, t.id);
        Kingdom a = w == null ? null : realm.kingdom(w.a), b = w == null ? null : realm.kingdom(w.b);
        if (w == null || a == null || b == null) return false;
        if (role == 3) {
            p.sendSystemMessage(Component.translatable("cld_kingdoms.truce.runner_say", t.name).withStyle(ChatFormatting.GRAY));
            return true;
        }
        String side = key(t.id) + (role == 1 ? "|a" : "|b");
        int gift = Cfg.TRUCE_GIFT.get();
        ItemStack hand = p.getMainHandItem();
        if (realm.flags.getOrDefault(side, 0) == 1) {
            p.sendSystemMessage(Component.translatable("cld_kingdoms.truce.agreed", role == 1 ? b.name : a.name).withStyle(ChatFormatting.YELLOW));
            return true;
        }
        if (!hand.is(Items.EMERALD) || hand.getCount() < gift) {
            p.sendSystemMessage(Component.translatable("cld_kingdoms.truce.ask", (role == 1 ? a : b).name, Math.max(0, w.end - realm.simDay), gift).withStyle(ChatFormatting.YELLOW));
            return true;
        }
        hand.shrink(gift);
        realm.flags.put(side, 1);
        realm.setDirty();
        boolean both = realm.flags.getOrDefault(key(t.id) + "|a", 0) == 1 && realm.flags.getOrDefault(key(t.id) + "|b", 0) == 1;
        if (!both) {
            p.sendSystemMessage(Component.translatable("cld_kingdoms.truce.one", role == 1 ? b.name : a.name).withStyle(ChatFormatting.GREEN));
            return true;
        }
        // оба согласны: мир без передачи поселения, миротворцу честь
        Sim.endWar(level.getServer(), realm, w, "peace_white", a.name, b.name);
        realm.addHonor(p.getUUID(), 5);
        realm.addRep(p.getUUID(), t.id, 10);
        realm.setDirty();
        p.sendSystemMessage(Component.translatable("cld_kingdoms.truce.done", a.name, b.name).withStyle(ChatFormatting.GREEN));
        return true;
    }

    // посла убили: переговоры сорваны, война затянется
    public static void onDeath(ServerLevel level, Soldier s, Entity killer) {
        Realm realm = Realm.get(level.getServer());
        Site t = realm.site(s.getPersistentData().getInt(TAG) - 1);
        if (t == null) return;
        War w = Siege.warFor(realm, t.id);
        int[] c = pos(realm, t.id);
        for (Soldier o : all(level, t, c)) if (o != s) o.discard();
        realm.flags.put(key(t.id), BROKEN);
        if (w != null) w.end += 3;
        if (killer instanceof ServerPlayer p) {
            realm.addHonor(p.getUUID(), -10);
            p.sendSystemMessage(Component.translatable("cld_kingdoms.truce.broken", t.name).withStyle(ChatFormatting.RED));
        }
        realm.setDirty();
    }
}
