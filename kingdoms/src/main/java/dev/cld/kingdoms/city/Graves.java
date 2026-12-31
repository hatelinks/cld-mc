package dev.cld.kingdoms.city;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Кладбище и память (ответ 113 анкеты механик): погост по проекту скилла (build.py graveyard) за стеной новых поселений.
// Погибшие именные жители (правитель, советники, капитан, жрец и прочие с должностью) получают плиту с именем и днём.
public final class Graves {
    private static final String KIND = "graveyard";

    private Graves() {}

    public static final class Store extends SavedData {
        // поселение: строки вида день|имя, новые в конце
        final Map<Integer, List<String>> dead = new HashMap<>();
        // поселение: должность и имя того, кто её сейчас держит
        final Map<Integer, Map<String, String>> names = new HashMap<>();

        static Store get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Store::new, Store::load), "cld_kingdoms_graves");
        }

        static Store load(CompoundTag tag, HolderLookup.Provider reg) {
            Store s = new Store();
            CompoundTag d = tag.getCompound("dead"), n = tag.getCompound("names");
            for (String key : d.getAllKeys()) {
                List<String> l = new ArrayList<>();
                ListTag lt = d.getList(key, Tag.TAG_STRING);
                for (int i = 0; i < lt.size(); i++) l.add(lt.getString(i));
                s.dead.put(Integer.parseInt(key), l);
            }
            for (String key : n.getAllKeys()) {
                Map<String, String> m = new HashMap<>();
                CompoundTag c = n.getCompound(key);
                for (String role : c.getAllKeys()) m.put(role, c.getString(role));
                s.names.put(Integer.parseInt(key), m);
            }
            return s;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
            CompoundTag d = new CompoundTag(), n = new CompoundTag();
            for (var e : dead.entrySet()) {
                ListTag lt = new ListTag();
                for (String s : e.getValue()) lt.add(StringTag.valueOf(s));
                d.put(String.valueOf(e.getKey()), lt);
            }
            for (var e : names.entrySet()) {
                CompoundTag c = new CompoundTag();
                for (var r : e.getValue().entrySet()) c.putString(r.getKey(), r.getValue());
                n.put(String.valueOf(e.getKey()), c);
            }
            tag.put("dead", d);
            tag.put("names", n);
            return tag;
        }
    }

    private static String plain(String name) { return name.replaceAll("\u00a7.", "").replace("\u265b ", "").trim(); }

    // запомнить, кто держит должности: когда житель погибнет, имени у колонии уже не спросить
    public static void remember(ServerLevel level, Site site, IColony colony) {
        Store st = Store.get(level);
        Map<String, String> m = st.names.computeIfAbsent(site.id, x -> new HashMap<>());
        for (var e : site.roles.entrySet()) {
            if (e.getKey().equals(Residents.BEGGAR) || e.getKey().equals(Residents.THIEF)) continue;
            ICitizenData c = colony.getCitizenManager().getCivilian(e.getValue());
            if (c == null) continue;
            String name = plain(c.getName());
            if (!name.equals(m.get(e.getKey()))) {
                m.put(e.getKey(), name);
                st.setDirty();
            }
        }
    }

    // житель с должностью погиб
    public static void died(ServerLevel level, Realm realm, Site site, String role) {
        Store st = Store.get(level);
        Map<String, String> m = st.names.get(site.id);
        String name = m == null ? null : m.remove(role);
        if (name != null) bury(level, realm, site, name);
    }

    public static void bury(ServerLevel level, Realm realm, Site site, String name) {
        if (!Cfg.GRAVES.get() || name == null || name.isBlank()) return;
        Store st = Store.get(level);
        List<String> l = st.dead.computeIfAbsent(site.id, x -> new ArrayList<>());
        l.add(realm.simDay + "|" + plain(name));
        while (l.size() > 40) l.remove(0);
        st.setDirty();
    }

    public static int count(ServerLevel level, Site site) {
        List<String> l = Store.get(level).dead.get(site.id);
        return l == null ? 0 : l.size();
    }

    public static CityPlan.Lot lot(Site site) {
        CityPlan plan = CityBuilder.planIfReady(site.id);
        if (plan == null) return null;
        for (int i = 0; i < plan.lots.size() && i < site.lot; i++) {
            CityPlan.Lot l = plan.lots.get(i);
            if (Landmark.is(l) && l.bp.hut().endsWith(KIND)) return l;
        }
        return null;
    }

    // раз в секунду, работа раз в 10 секунд: имена должностных и надписи на плитах у игрока рядом
    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.GRAVES.get() || server.getTickCount() % 200 != 87) return;
        ServerLevel level = server.overworld();
        for (Site site : realm.sites) {
            if (site.colonyId < 0 || !dev.cld.kingdoms.world.Chunks.ready(level, site.x >> 4, site.z >> 4)) continue;
            IColony colony = Colonies.byId(level, site.colonyId);
            if (colony != null) remember(level, site, colony);
            CityPlan.Lot l = lot(site);
            if (l == null) continue;
            int cx = site.x + l.cx(), cz = site.z + l.cz();
            if (!dev.cld.kingdoms.world.Chunks.ready(level, cx >> 4, cz >> 4) || !dev.cld.kingdoms.world.Chunks.ready(level, (site.x + l.x0) >> 4, (site.z + l.z0) >> 4) || !dev.cld.kingdoms.world.Chunks.ready(level, (site.x + l.x0 + l.w) >> 4, (site.z + l.z0 + l.d) >> 4)) continue;
            write(level, site, l);
        }
    }

    // таблички участка по порядку клеток: свежие могилы первыми, лишние плиты остаются безымянными
    public static int write(ServerLevel level, Site site, CityPlan.Lot l) {
        List<String> dead = Store.get(level).dead.getOrDefault(site.id, List.of());
        int gy = Stamp.ground(level, site.x + l.cx(), site.z + l.cz());
        List<SignBlockEntity> signs = new ArrayList<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = site.x + l.x0; x < site.x + l.x0 + l.w; x++) for (int z = site.z + l.z0; z < site.z + l.z0 + l.d; z++) for (int y = gy - 3; y <= gy + 5; y++) {
            if (level.getBlockEntity(m.set(x, y, z)) instanceof SignBlockEntity s) signs.add(s);
        }
        int done = 0;
        for (int i = 0; i < signs.size(); i++) {
            SignBlockEntity s = signs.get(i);
            String want = i < dead.size() ? dead.get(dead.size() - 1 - i) : "";
            String day = "", name = "";
            if (!want.isEmpty()) {
                int cut = want.indexOf('|');
                day = want.substring(0, cut);
                name = want.substring(cut + 1);
            }
            // имя в две строки: должность сверху, если не помещается
            String a = name, b = "";
            if (name.length() > 15 && name.indexOf(' ') > 0) {
                int sp = name.lastIndexOf(' ', 15);
                if (sp <= 0) sp = name.indexOf(' ');
                a = name.substring(0, sp);
                b = name.substring(sp + 1);
            }
            Component c0 = want.isEmpty() ? Component.empty() : Component.translatable("cld_kingdoms.grave.here");
            Component c1 = Component.literal(a), c2 = Component.literal(b);
            Component c3 = want.isEmpty() ? Component.empty() : Component.translatable("cld_kingdoms.grave.day", day);
            if (!want.isEmpty()) done++;
            if (s.getFrontText().getMessage(1, false).getString().equals(a) && s.getFrontText().getMessage(2, false).getString().equals(b)
                    && s.getFrontText().getMessage(3, false).getString().isEmpty() == want.isEmpty()) continue;
            s.updateText(t -> t.setMessage(0, c0).setMessage(1, c1).setMessage(2, c2).setMessage(3, c3), true);
            s.setWaxed(true);
            level.sendBlockUpdated(s.getBlockPos(), s.getBlockState(), s.getBlockState(), 3);
        }
        return done;
    }
}
