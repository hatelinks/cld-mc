package dev.cld.kingdoms.quest;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Roads;
import dev.cld.kingdoms.world.Site;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

// Бандиты на дорогах между поселениями (ответ 102): засада выходит к игроку, который идёт по дороге державы вдали от стен.
// В мире до этого ничего нет, отряд появляется рядом и со временем уходит сам.
public final class Bandits {
    private Bandits() {}

    private static final String TAG = "cld_kbandit";
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    private static final Random RND = new Random();

    // зовётся раз в секунду
    static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.BANDITS.get() || server.getTickCount() % 200 != 7) return;
        ServerLevel level = server.overworld();
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        long now = level.getGameTime();
        for (ServerPlayer p : level.players()) {
            if (p.isCreative() || p.isSpectator()) continue;
            Long next = NEXT.get(p.getUUID());
            if (next != null && now < next) continue;
            if (!Roads.near(p.getBlockX(), p.getBlockZ(), 10)) continue;
            // у стен спокойно: стража рядом
            boolean safe = false;
            for (Site s : realm.sites) if (s.dist(p.getX(), p.getZ()) < s.land() + Cfg.BANDIT_SAFE.get()) safe = true;
            if (safe || RND.nextInt(100) >= Cfg.BANDIT_CHANCE.get()) continue;
            NEXT.put(p.getUUID(), now + Cfg.BANDIT_PAUSE.get() * 1200L);
            ambush(level, p);
        }
    }

    // для проверок: засада сразу
    public static void debug(ServerLevel level, ServerPlayer p) { ambush(level, p); }

    private static void ambush(ServerLevel level, ServerPlayer p) {
        int n = 3 + RND.nextInt(3);
        double a = RND.nextDouble() * Math.PI * 2;
        int made = 0;
        for (int i = 0; i < n; i++) {
            int x = p.getBlockX() + (int) Math.round(Math.cos(a) * 22) + RND.nextInt(7) - 3;
            int z = p.getBlockZ() + (int) Math.round(Math.sin(a) * 22) + RND.nextInt(7) - 3;
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos pos = new BlockPos(x, y, z);
            if (!level.getFluidState(pos.below()).isEmpty() || Math.abs(y - p.getBlockY()) > 12) continue;
            Mob mob = (i == 0 ? EntityType.VINDICATOR : EntityType.PILLAGER).create(level);
            if (mob == null) continue;
            mob.moveTo(x + 0.5, y, z + 0.5, RND.nextFloat() * 360, 0);
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null);
            if (mob instanceof net.minecraft.world.entity.raid.Raider r) r.setCanJoinRaid(false);
            mob.getPersistentData().putBoolean(TAG, true);
            mob.setTarget(p);
            level.addFreshEntity(mob);
            made++;
        }
        if (made > 0) p.sendSystemMessage(Component.translatable("cld_kingdoms.bandits.ambush").withStyle(ChatFormatting.RED));
    }

    // за бандита на дороге ближайшее поселение благодарно
    static void onKill(Realm realm, ServerPlayer p, Entity dead) {
        if (!dead.getPersistentData().contains(TAG)) return;
        Site best = null;
        for (Site s : realm.sites) if (best == null || s.dist(dead.getX(), dead.getZ()) < best.dist(dead.getX(), dead.getZ())) best = s;
        if (best == null) return;
        realm.addRep(p.getUUID(), best.id, Cfg.BANDIT_REP.get());
        Quests.sync(p);
    }
}
