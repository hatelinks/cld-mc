package dev.cld.kingdoms.city;

import dev.cld.kingdoms.world.Realms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

// Постановка большого шаблона блоками по времени за тик, с места, где остановились.
// Ванильная постановка полосами каждый раз перебирает шаблон целиком: замок давал отставание сервера на десятки секунд.
public final class Paste {
    private Paste() {}

    public static final class Data {
        BlockState[] palette;
        // место в шаблоне: x, y, z по 10 бит
        int[] pos, state;
        final Map<Integer, CompoundTag> nbt = new HashMap<>();

        public int size() { return pos.length; }
    }

    private static final Map<ResourceLocation, CompletableFuture<Data>> CACHE = new HashMap<>();

    public static void clear() { CACHE.clear(); }

    // шаблон из data/<ns>/structure/<path>.nbt, читается в своём потоке; в ответе null, если файла нет
    public static CompletableFuture<Data> load(MinecraftServer server, ResourceLocation id) {
        return CACHE.computeIfAbsent(id, k -> CompletableFuture.supplyAsync(() -> {
            try {
                return parse(server, id);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, Realms.WORK));
    }

    private static Data parse(MinecraftServer server, ResourceLocation id) throws Exception {
        var res = server.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "structure/" + id.getPath() + ".nbt")).orElse(null);
        if (res == null) return null;
        CompoundTag root;
        try (InputStream in = res.open()) {
            root = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        }
        Data d = new Data();
        ListTag pal = root.getList("palette", Tag.TAG_COMPOUND);
        var blocks = server.registryAccess().lookupOrThrow(Registries.BLOCK);
        d.palette = new BlockState[pal.size()];
        for (int i = 0; i < pal.size(); i++) d.palette[i] = NbtUtils.readBlockState(blocks, pal.getCompound(i));
        ListTag list = root.getList("blocks", Tag.TAG_COMPOUND);
        int n = list.size();
        long[] keys = new long[n];
        int[] pos = new int[n], state = new int[n];
        CompoundTag[] extra = new CompoundTag[n];
        for (int i = 0; i < n; i++) {
            CompoundTag b = list.getCompound(i);
            ListTag p = b.getList("pos", Tag.TAG_INT);
            int x = p.getInt(0), y = p.getInt(1), z = p.getInt(2);
            pos[i] = x << 20 | y << 10 | z;
            state[i] = b.getInt("state");
            if (b.contains("nbt")) extra[i] = b.getCompound("nbt");
            // по квадратам 16 на 16 и снизу вверх: соседние блоки ложатся в один чанк
            keys[i] = ((long) ((x >> 4) * 64 + (z >> 4)) << 44) | ((long) y << 32) | i;
        }
        Arrays.sort(keys);
        d.pos = new int[n];
        d.state = new int[n];
        for (int i = 0; i < n; i++) {
            int src = (int) keys[i];
            d.pos[i] = pos[src];
            d.state[i] = state[src];
            if (extra[src] != null) d.nbt.put(i, extra[src]);
        }
        return d;
    }

    // Ставит блоки с номера from, пока не выйдет время. Начало шаблона в ox, oy, oz, half поворот на пол-оборота вокруг него.
    // Возвращает номер, с которого продолжать; равен size(), когда всё стоит.
    public static int run(ServerLevel level, Data d, int from, int ox, int oy, int oz, boolean half, long endNanos) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int n = d.pos.length, i = from;
        for (; i < n; i++) {
            if ((i & 63) == 0 && i > from && System.nanoTime() > endNanos) break;
            BlockState st = d.palette[d.state[i]];
            if (st.is(Blocks.STRUCTURE_VOID)) continue;
            int ps = d.pos[i];
            int x = ps >> 20, y = ps >> 10 & 1023, z = ps & 1023;
            if (half) {
                p.set(ox - x, oy + y, oz - z);
                st = st.rotate(Rotation.CLOCKWISE_180);
            } else {
                p.set(ox + x, oy + y, oz + z);
            }
            CompoundTag tag = d.nbt.get(i);
            if (tag == null && level.getBlockState(p) == st) continue;
            level.setBlock(p, st, 2 | 16 | 32);
            if (tag != null) {
                BlockEntity be = level.getBlockEntity(p);
                if (be != null) {
                    CompoundTag c = tag.copy();
                    c.putInt("x", p.getX());
                    c.putInt("y", p.getY());
                    c.putInt("z", p.getZ());
                    be.loadWithComponents(c, level.registryAccess());
                    be.setChanged();
                }
            }
        }
        return i;
    }
}
