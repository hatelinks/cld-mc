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
        // часть жителей уйдёт, как только поселение загрузится
        if (Cfg.EXODUS.get() > 0 && realm.flags.getOrDefault("exodus_n|" + site.id, 0) == 0) realm.flags.put("exodus|" + site.id, 1);
        DONE.remove(site.id);
        Watch.reset(site.id);
        realm.setDirty();
    }

    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.CONQUEST.get() || server.getTickCount() % 100 != 67) return;
        ServerLevel level = server.overworld();
        for (Site site : realm.sites) exodus(level, realm, site);
        if (Cfg.SKINS.get()) for (Site site : realm.sites) style(level, realm, site);
        if (Cfg.SKINS.get()) dev.cld.kingdoms.net.Net.rolesTick(server);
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
                    if (done.contains(ck) || !dev.cld.kingdoms.world.Chunks.ready(level, cx, cz)) continue;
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

    // Ответ 57 анкеты механик: после захвата часть жителей уходит, через несколько дней дома занимают новые люди.
    private static void exodus(ServerLevel level, Realm realm, Site site) {
        boolean go = realm.flags.getOrDefault("exodus|" + site.id, 0) == 1;
        int gone = realm.flags.getOrDefault("exodus_n|" + site.id, 0);
        if (!go && gone == 0 || site.colonyId < 0 || site.state == Site.PLAN) return;
        if (!dev.cld.kingdoms.world.Chunks.ready(level, site.x >> 4, site.z >> 4)) return;
        com.minecolonies.api.colony.IColony colony = dev.cld.kingdoms.city.Colonies.byId(level, site.colonyId);
        if (colony == null) return;
        var cm = colony.getCitizenManager();
        if (go) {
            java.util.List<com.minecolonies.api.colony.ICitizenData> all = new java.util.ArrayList<>(cm.getCitizens());
            int want = all.size() * Cfg.EXODUS.get() / 100, n = 0;
            // уходят простые жители: знать, должности и стража остаются
            for (int i = all.size() - 1; i >= 0 && n < want; i--) {
                com.minecolonies.api.colony.ICitizenData c = all.get(i);
                if (site.roles.containsValue(c.getId()) || c.getJob() != null && c.getJob().isGuard()) continue;
                c.getEntity().ifPresent(e -> e.discard());
                cm.removeCivilian(c);
                n++;
            }
            realm.flags.remove("exodus|" + site.id);
            if (n > 0) {
                realm.flags.put("exodus_n|" + site.id, n);
                realm.flags.put("exodus_day|" + site.id, (int) realm.simDay);
                KingdomsMod.LOG.info("{}: после захвата ушло жителей {}", site.name, n);
                for (ServerPlayer p : level.players()) {
                    if (site.dist(p.getX(), p.getZ()) < site.land() + 96) p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("cld_kingdoms.conquest.exodus", site.name, n).withStyle(net.minecraft.ChatFormatting.GRAY));
                }
            }
            realm.setDirty();
            return;
        }
        if (realm.simDay - realm.flags.getOrDefault("exodus_day|" + site.id, 0) < Cfg.EXODUS_DAYS.get()) return;
        Kingdom k = realm.kingdom(site.kingdom);
        if (k == null) return;
        java.util.Random rnd = new java.util.Random(site.seed ^ realm.simDay);
        for (int i = 0; i < gone; i++) {
            com.minecolonies.api.colony.ICitizenData c = cm.createAndRegisterCivilianData();
            boolean female = rnd.nextBoolean();
            c.setGenderAndGenerateName(female);
            c.setName(dev.cld.kingdoms.world.Names.person(k.nation, rnd.nextLong(), female) + " " + dev.cld.kingdoms.city.Residents.surname(k.nation, rnd.nextLong()));
        }
        dev.cld.kingdoms.city.Colonies.hire(colony, dev.cld.kingdoms.city.Colonies.jobless(colony));
        realm.flags.remove("exodus_n|" + site.id);
        realm.flags.remove("exodus_day|" + site.id);
        realm.setDirty();
        KingdomsMod.LOG.info("{}: новых жителей после захвата {}", site.name, gone);
        for (ServerPlayer p : level.players()) {
            if (site.dist(p.getX(), p.getZ()) < site.land() + 96) p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("cld_kingdoms.conquest.settlers", site.name, gone).withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }

    // Стиль текстур колонии включает наши скины жителей: народ первых хозяев, ранг поселения и цвета герба нынешней державы.
    // После захвата жители остаются в одежде своего народа, а стража и знать носят цвета новой державы (ответ 31 анкеты скинов).
    private static void style(ServerLevel level, Realm realm, Site site) {
        if (site.colonyId < 0 || site.state == Site.PLAN) return;
        Kingdom k = realm.kingdom(site.kingdom);
        if (k == null || !dev.cld.kingdoms.world.Chunks.ready(level, site.x >> 4, site.z >> 4)) return;
        com.minecolonies.api.colony.IColony colony = dev.cld.kingdoms.city.Colonies.byId(level, site.colonyId);
        if (colony == null) return;
        String nk = "skin_nation|" + site.id;
        int nation = realm.flags.getOrDefault(nk, 0);
        if (nation == 0) {
            nation = k.nation.ordinal() + 1;
            realm.flags.put(nk, nation);
            realm.setDirty();
        }
        String[] names = {"north", "mid", "desert"};
        dev.cld.kingdoms.world.Nation first = dev.cld.kingdoms.world.Nation.values()[Math.min(nation - 1, 2)];
        int rank = switch (site.type) { case CAPITAL -> 3; case CITY -> 2; case CASTLE -> 1; default -> 0; };
        DyeColor[] second = {DyeColor.WHITE, DyeColor.YELLOW, DyeColor.GRAY, DyeColor.BLACK, DyeColor.LIGHT_GRAY, DyeColor.BROWN};
        String base = "cld_" + names[first == dev.cld.kingdoms.world.Nation.NORTH ? 0 : first == dev.cld.kingdoms.world.Nation.DESERT ? 2 : 1] + "_" + rank + "_" + color(k).getId() + "_" + second[Math.floorMod(k.id, second.length)].getId();
        // траур двора три дня после смерти правителя, потом два дня праздника коронации; в день турнира праздник в столице (ответ 29 анкеты скинов)
        long reign = k.crowned == Long.MIN_VALUE || k.gen == 0 ? -1 : realm.simDay - k.crowned;
        int mood = reign >= 0 && reign < 3 ? 1 : reign >= 3 && reign < 5 || site.type == dev.cld.kingdoms.world.SiteType.CAPITAL && dev.cld.kingdoms.trade.Estate.tourney(level) ? 2 : 0;
        String style = mood > 0 ? base + "_" + mood : base;
        if (!style.equals(colony.getTextureStyleId())) colony.setTextureStyle(style);
        // жители, что уже в мире, сами набор не подхватывают: MineColonies ставит его только при появлении
        for (com.minecolonies.api.colony.ICitizenData d : colony.getCitizenManager().getCitizens()) {
            d.getEntity().ifPresent(e -> {
                if (!style.equals(e.getEntityData().get(com.minecolonies.api.entity.citizen.AbstractEntityCitizen.DATA_STYLE))) e.getEntityData().set(com.minecolonies.api.entity.citizen.AbstractEntityCitizen.DATA_STYLE, style);
            });
        }
    }

    // два цвета державы номерами красителей: для накидок на скинах воинов
    public static int[] dyes(Kingdom k) {
        DyeColor[] second = {DyeColor.WHITE, DyeColor.YELLOW, DyeColor.GRAY, DyeColor.BLACK, DyeColor.LIGHT_GRAY, DyeColor.BROWN};
        return new int[]{color(k).getId(), second[Math.floorMod(k.id, second.length)].getId()};
    }

    private static boolean ours(DyeColor c) {
        return c == DyeColor.RED || c == DyeColor.LIGHT_BLUE || c == DyeColor.ORANGE || c == DyeColor.YELLOW || c == DyeColor.BLACK || c == DyeColor.PURPLE || c == DyeColor.GREEN;
    }

    private static DyeColor color(Kingdom k) {
        // отступники ходят под своим цветом: лига, братство, владетель, община
        if (k.rebel > 0) return new DyeColor[]{DyeColor.YELLOW, DyeColor.BLACK, DyeColor.PURPLE, DyeColor.GREEN}[(k.rebel - 1) & 3];
        return switch (k.nation) {
            case NORTH -> DyeColor.LIGHT_BLUE;
            case DESERT -> DyeColor.ORANGE;
            default -> DyeColor.RED;
        };
    }

    private static Block wall(DyeColor c) {
        return switch (c) {
            case LIGHT_BLUE -> Blocks.LIGHT_BLUE_WALL_BANNER;
            case ORANGE -> Blocks.ORANGE_WALL_BANNER;
            case YELLOW -> Blocks.YELLOW_WALL_BANNER;
            case BLACK -> Blocks.BLACK_WALL_BANNER;
            case PURPLE -> Blocks.PURPLE_WALL_BANNER;
            case GREEN -> Blocks.GREEN_WALL_BANNER;
            default -> Blocks.RED_WALL_BANNER;
        };
    }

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
