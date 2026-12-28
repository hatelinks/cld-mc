package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.squad.Watch;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

// Захваченное поселение (ответ 57 анкеты механик): стража уходит, знамёна меняются на знамёна новой державы.
// Знамёна перекрашиваются по чанкам, когда игрок рядом: ищем только блоки-сущности знамён, это дёшево.
public final class Conquest {
    // чанки поселения, где знамёна уже сменили
    private static final Map<Integer, Set<Long>> DONE = new HashMap<>();

    private Conquest() {}

    public static void clear() { DONE.clear(); }

    private static String key(int site) { return "taken|" + site; }

    public static void taken(MinecraftServer server, Realm realm, Site site, Kingdom now) {
        if (!Cfg.CONQUEST.get()) return;
        realm.flags.put(key(site.id), now.id + 1);
        DONE.remove(site.id);
        Watch.reset(site.id);
        realm.setDirty();
    }

    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.CONQUEST.get() || server.getTickCount() % 100 != 67) return;
        ServerLevel level = server.overworld();
        for (Site site : realm.sites) {
            int flag = realm.flags.getOrDefault(key(site.id), 0);
            if (flag == 0 || site.state == Site.PLAN) continue;
            Kingdom k = realm.kingdom(site.kingdom);
            if (k == null) continue;
            boolean near = false;
            for (ServerPlayer p : level.players()) if (site.dist(p.getX(), p.getZ()) < site.land() + 96) near = true;
            if (!near) continue;
            int r = site.land() + 8;
            Set<Long> done = DONE.computeIfAbsent(site.id, i -> new HashSet<>());
            int total = 0, changed = 0;
            for (int cx = (site.x - r) >> 4; cx <= (site.x + r) >> 4; cx++) {
                for (int cz = (site.z - r) >> 4; cz <= (site.z + r) >> 4; cz++) {
                    total++;
                    long ck = ((long) cx << 32) | (cz & 0xFFFFFFFFL);
                    if (done.contains(ck) || !level.hasChunk(cx, cz)) continue;
                    changed += repaint(level, level.getChunk(cx, cz), site, k);
                    done.add(ck);
                }
            }
            if (changed > 0) KingdomsMod.LOG.info("Знамёна {}: сменено {} под державу {}", site.name, changed, k.name);
            if (done.size() >= total) {
                realm.flags.remove(key(site.id));
                DONE.remove(site.id);
                realm.setDirty();
            }
        }
    }

    private static boolean ours(DyeColor c) { return c == DyeColor.RED || c == DyeColor.LIGHT_BLUE || c == DyeColor.ORANGE; }

    private static DyeColor color(Kingdom k) {
        return switch (k.nation) {
            case NORTH -> DyeColor.LIGHT_BLUE;
            case DESERT -> DyeColor.ORANGE;
            default -> DyeColor.RED;
        };
    }

    private static Block wall(DyeColor c) { return c == DyeColor.LIGHT_BLUE ? Blocks.LIGHT_BLUE_WALL_BANNER : c == DyeColor.ORANGE ? Blocks.ORANGE_WALL_BANNER : Blocks.RED_WALL_BANNER; }

    private static int repaint(ServerLevel level, LevelChunk chunk, Site site, Kingdom k) {
        List<BlockPos> at = new ArrayList<>();
        for (BlockEntity be : chunk.getBlockEntities().values()) {
            if (!(be instanceof BannerBlockEntity) || site.dist(be.getBlockPos().getX(), be.getBlockPos().getZ()) > site.land() + 8) continue;
            if (be.getBlockState().getBlock() instanceof AbstractBannerBlock b && ours(b.getColor())) at.add(be.getBlockPos().immutable());
        }
        DyeColor c = color(k);
        for (BlockPos pos : at) {
            BlockState old = level.getBlockState(pos);
            BlockState next = old.getBlock() instanceof WallBannerBlock
                    ? wall(c).defaultBlockState().setValue(WallBannerBlock.FACING, old.getValue(WallBannerBlock.FACING))
                    : BannerBlock.byColor(c).defaultBlockState().setValue(BannerBlock.ROTATION, old.getValue(BannerBlock.ROTATION));
            level.setBlock(pos, next, 2);
            if (Cfg.REALM_CREST.get() && level.getBlockEntity(pos) instanceof BannerBlockEntity be) crest(level, be, next.getBlock(), k.seed);
        }
        return at.size();
    }

    // тот же герб, что рисует city/Stamp.crest: узоры и цвета по зерну державы
    private static void crest(ServerLevel level, BannerBlockEntity be, Block block, long seed) {
        try {
            var reg = level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
            List<Holder.Reference<BannerPattern>> all = reg.listElements().sorted(Comparator.comparing(h -> h.key().location().toString())).toList();
            if (all.isEmpty()) return;
            DyeColor[] dyes = DyeColor.values();
            Random r = new Random(seed * 7919L + 13);
            BannerPatternLayers layers = new BannerPatternLayers.Builder()
                    .add(all.get(r.nextInt(all.size())), dyes[r.nextInt(dyes.length)])
                    .add(all.get(r.nextInt(all.size())), dyes[r.nextInt(dyes.length)]).build();
            ItemStack st = new ItemStack(block);
            st.set(DataComponents.BANNER_PATTERNS, layers);
            be.applyComponentsFromItemStack(st);
            be.setChanged();
            level.sendBlockUpdated(be.getBlockPos(), be.getBlockState(), be.getBlockState(), 3);
        } catch (RuntimeException e) {
            KingdomsMod.LOG.debug("crest failed", e);
        }
    }
}
