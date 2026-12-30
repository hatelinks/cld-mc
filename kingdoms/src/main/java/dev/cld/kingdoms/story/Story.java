package dev.cld.kingdoms.story;

import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.quest.Quest;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.talk.Talk;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

// Сюжет (ответы 45-53). Общая завязка: Высокая Корона разбита на осколки. У каждого народа своя история из пяти глав,
// главы открываются рангом в державе. Тексты в lang (tools/story_text.py), здесь только ход и последствия выборов.
public final class Story {
    private Story() {}

    public static final int CHAPTERS = 10;
    // с какого ранга в державе открывается глава
    private static final int[] NEED_RANK = {0, 1, 2, 3, 4, 5, 5, 5, 6, 6};
    // шаги главы: 0 не начата, 1 поручение взято, 2 поручение сдано и ждёт разговора
    private static final int NEW = 0, TASK = 1, BACK = 2;

    private static String key(UUID p, String what) { return p + "|" + what; }

    private static int flag(Realm realm, UUID p, String what) { return realm.flags.getOrDefault(key(p, what), 0); }

    private static void set(Realm realm, UUID p, String what, int v) {
        realm.flags.put(key(p, what), v);
        realm.setDirty();
    }

    private static int chapter(Realm realm, UUID p, Kingdom k) { return flag(realm, p, "st" + k.id) / 10; }

    private static int stage(Realm realm, UUID p, Kingdom k) { return flag(realm, p, "st" + k.id) % 10; }

    private static void state(Realm realm, UUID p, Kingdom k, int chapter, int stage) { set(realm, p, "st" + k.id, chapter * 10 + stage); }

    private static String base(Kingdom k, int chapter) { return "cld_kingdoms.story." + k.nation.key + "." + (chapter + 1); }

    private static Component title(Kingdom k, int chapter) { return Component.translatable(base(k, chapter) + ".title"); }

    private static boolean hasChoice(int chapter) { return chapter == 2 || chapter == 4 || chapter == 7 || chapter == 9; }

    // главы без поручения: сразу разговор и выбор
    private static boolean noTask(int chapter) { return chapter == 4 || chapter == 9; }

    private static Quest storyQuest(Realm realm, UUID p, Kingdom k) {
        for (Quest q : Quests.of(realm, p)) {
            Site s = realm.site(q.site);
            if (q.story > 0 && s != null && s.kingdom == k.id) return q;
        }
        return null;
    }

    // пролог: слова первого встречного у ворот
    public static MutableComponent prologue(Realm realm, ServerPlayer p, Site site, Kingdom k) {
        if (flag(realm, p.getUUID(), "prologue") == 0) {
            set(realm, p.getUUID(), "prologue", 1);
            award(p, "prologue");
            Quests.sync(p);
        }
        return Component.translatable("cld_kingdoms.story.prologue", site.name, "", k.name);
    }

    // разговор о делах державы с правителем, советником, капитаном или главой гильдии
    public static MutableComponent talk(ServerLevel level, Realm realm, ServerPlayer p, Kingdom k, Site site, String giver, List<String> topics) {
        UUID id = p.getUUID();
        if (flag(realm, id, "prologue") == 0) {
            set(realm, id, "prologue", 1);
            award(p, "prologue");
        }
        int ch = chapter(realm, id, k), st = stage(realm, id, k);
        if (ch >= CHAPTERS) return after(realm, p, k, topics, false);
        // король с тремя осколками может сковать Корону, не дописывая вторую часть хроники
        if (ch >= 5 && st != BACK && id.equals(k.player) && Cfg.STORY_AFTER.get() && shards(realm, id) >= 3 && flag(realm, id, "highcrown") == 0) return after(realm, p, k, topics, false);
        if (st == TASK) {
            Quest q = storyQuest(realm, id, k);
            if (q != null) return Component.translatable("cld_kingdoms.story.busy", site.name, Quests.describe(realm, q));
            // поручение бросили: глава начнётся заново
            st = NEW;
        }
        if (st == BACK) {
            MutableComponent out = Component.translatable(base(k, ch) + (noTask(ch) ? ".intro" : ".outro"), site.name, "", k.name);
            if (hasChoice(ch)) {
                topics.add("st_" + k.nation.key + "_" + (ch + 1) + "_a");
                topics.add("st_" + k.nation.key + "_" + (ch + 1) + "_b");
            } else {
                finish(realm, p, k, ch);
            }
            return out;
        }
        int rank = realm.rank(id, k.id)[0];
        if (rank < NEED_RANK[ch]) {
            return Component.translatable("cld_kingdoms.story.wait_rank", site.name, Component.translatable("cld_kingdoms.rank." + NEED_RANK[ch]), k.name);
        }
        // последняя глава без поручения: сразу выбор
        if (noTask(ch)) {
            state(realm, id, k, ch, BACK);
            topics.add("st_" + k.nation.key + "_" + (ch + 1) + "_a");
            topics.add("st_" + k.nation.key + "_" + (ch + 1) + "_b");
            Quests.sync(p);
            return Component.translatable(base(k, ch) + ".intro", site.name, "", k.name);
        }
        Quest q = task(level, realm, p, k, site, giver, ch);
        Quests.add(realm, p, q);
        state(realm, id, k, ch, TASK);
        Site to = realm.site(q.target);
        Quests.sync(p);
        return Component.translatable(base(k, ch) + ".intro", site.name, to == null ? "" : to.name, k.name);
    }

    private static Quest task(ServerLevel level, Realm realm, ServerPlayer p, Kingdom k, Site site, String giver, int ch) {
        Quest q = new Quest();
        q.player = p.getUUID();
        q.site = site.id;
        q.giver = giver;
        q.giverId = -1;
        q.day = level.getDayTime() / 24000L;
        q.story = ch + 1;
        q.emeralds = 10 + 8 * ch;
        q.rep = 15 + 5 * ch;
        Random rnd = new Random(site.seed * 13 + ch * 7919L + p.getUUID().getLeastSignificantBits());
        switch (ch) {
            case 5 -> {
                // вторая часть хроники: кладка на запруды, железо на плуги, песчаник на каналы
                q.kind = Quest.DELIVER;
                var item = k.nation == Nation.NORTH ? Items.COBBLESTONE : k.nation == Nation.DESERT ? Items.SANDSTONE : Items.IRON_INGOT;
                q.item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString();
                q.need = k.nation == Nation.MIDLAND ? 32 : 64;
            }
            case 6 -> Quests.lairFor(site, rnd, q, 14);
            case 7 -> {
                Site far = far(realm, site, false);
                if (far == null) {
                    Quests.lairFor(site, rnd, q, 14);
                } else {
                    q.kind = Quest.LETTER;
                    q.target = far.id;
                    q.need = 1;
                }
            }
            case 8 -> {
                Site far = far(realm, site, false);
                if (far == null) {
                    Quests.lairFor(site, rnd, q, 16);
                } else {
                    q.kind = Quest.VISIT;
                    q.target = far.id;
                    q.need = 1;
                }
            }
            case 0 -> {
                q.kind = Quest.DELIVER;
                var item = k.nation == Nation.NORTH ? Items.COAL : k.nation == Nation.DESERT ? Items.WATER_BUCKET : Items.BREAD;
                q.item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString();
                q.need = k.nation == Nation.NORTH ? 32 : k.nation == Nation.DESERT ? 4 : 24;
            }
            case 1 -> Quests.lairFor(site, rnd, q, 8);
            case 2 -> {
                Site far = far(realm, site, false);
                if (far == null) {
                    Quests.lairFor(site, rnd, q, 10);
                } else {
                    q.kind = Quest.LETTER;
                    q.target = far.id;
                    q.need = 1;
                }
            }
            default -> {
                Site ruin = far(realm, site, true);
                if (ruin == null) ruin = far(realm, site, false);
                if (ruin == null) {
                    Quests.lairFor(site, rnd, q, 12);
                } else {
                    q.kind = Quest.VISIT;
                    q.target = ruin.id;
                    q.need = 1;
                }
            }
        }
        return q;
    }

    // руины: ближайшие во всём мире; иначе самое дальнее поселение своей державы
    private static Site far(Realm realm, Site from, boolean ruin) {
        Site best = null;
        for (Site s : realm.sites) {
            if (s == from) continue;
            if (ruin) {
                if (s.type != SiteType.RUIN) continue;
                if (best == null || from.dist(s.x, s.z) < from.dist(best.x, best.z)) best = s;
            } else {
                if (s.kingdom != from.kingdom || s.type == SiteType.RUIN) continue;
                if (best == null || from.dist(s.x, s.z) > from.dist(best.x, best.z)) best = s;
            }
        }
        return best;
    }

    // поручение хроники сдано жителю: теперь ждут у тех, кто правит
    public static void onTaskDone(Realm realm, ServerPlayer p, Site home, Quest q) {
        Kingdom k = realm.kingdomOf(home);
        if (k == null) return;
        state(realm, p.getUUID(), k, q.story - 1, BACK);
        p.sendSystemMessage(Component.translatable("cld_kingdoms.story.done_task", k.name).withStyle(ChatFormatting.GOLD));
        scene(p, HERALD, q.story - 1);
    }

    private static void finish(Realm realm, ServerPlayer p, Kingdom k, int ch) {
        state(realm, p.getUUID(), k, ch + 1, NEW);
        award(p, k.nation.key + "_" + (ch + 1));
        Quests.sync(p);
        // глава дописана: колокол и двое горожан, которые подойдут и обсудят новость (ответы 49 и 51)
        sound(p, 0);
        if (ch != 9) scene(p, GOSSIP, ch);
    }

    // звуки ключевых событий: 0 колокол, 1 рог, 2 толпа
    private static void sound(ServerPlayer p, int kind) {
        if (!Cfg.STORY_SOUND.get()) return;
        var src = net.minecraft.sounds.SoundSource.NEUTRAL;
        if (kind == 0) p.playNotifySound(net.minecraft.sounds.SoundEvents.BELL_BLOCK, src, 2f, 0.8f);
        else if (kind == 1) p.playNotifySound(net.minecraft.sounds.SoundEvents.RAID_HORN.value(), src, 16f, 1f);
        else {
            p.playNotifySound(net.minecraft.sounds.SoundEvents.VILLAGER_CELEBRATE, src, 2f, 1f);
            p.playNotifySound(net.minecraft.sounds.SoundEvents.VILLAGER_YES, src, 2f, 0.9f);
            p.playNotifySound(net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, src, 1.5f, 1f);
        }
    }

    // конец хроники народа (ответ 46): заголовок на экран, рог, колокол и толпа, весть всем
    private static void ending(ServerPlayer p, Kingdom k) {
        Component name = Component.translatable("cld_kingdoms.story." + k.nation.key + ".end");
        if (Cfg.TITLES.get()) {
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(10, 100, 30));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(Component.translatable("cld_kingdoms.story.ending.sub", k.name)));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(name.copy().withStyle(ChatFormatting.GOLD)));
        }
        sound(p, 1);
        sound(p, 0);
        sound(p, 2);
        award(p, k.nation.key + "_end");
        Component line = Component.translatable("cld_kingdoms.story.ending.news", p.getGameProfile().getName(), k.name, name).withStyle(ChatFormatting.LIGHT_PURPLE);
        for (ServerPlayer o : p.server.getPlayerList().getPlayers()) o.sendSystemMessage(line);
    }

    // ответ на выбор в конце главы. null если тема не к месту
    public static MutableComponent choose(Realm realm, ServerPlayer p, Kingdom k, Site site, String topic) {
        UUID id = p.getUUID();
        int ch = chapter(realm, id, k);
        String want = "st_" + k.nation.key + "_" + (ch + 1) + "_";
        if (ch >= CHAPTERS || stage(realm, id, k) != BACK || !hasChoice(ch) || !topic.startsWith(want)) return null;
        boolean a = topic.endsWith("_a");
        set(realm, id, "ch" + k.id + "_" + ch, a ? 1 : 2);
        Site cap = realm.site(k.capital);
        int capId = cap == null ? site.id : cap.id;
        if (ch == 9) {
            if (a) {
                realm.addHonor(id, 8);
                for (Site s : realm.sites) if (s.kingdom == k.id && s.type != SiteType.RUIN) realm.addRep(id, s.id, 20);
            } else {
                realm.addHonor(id, -3);
                p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, 48));
            }
            set(realm, id, "end_" + k.id, a ? 1 : 2);
            finish(realm, p, k, ch);
            ending(p, k);
            return Component.translatable(base(k, ch) + (a ? ".a_text" : ".b_text"), site.name, "", k.name);
        }
        if (ch == 2 || ch == 7) {
            if (a) {
                // честный или мирный путь: честь и отношение по всей державе
                realm.addHonor(id, 3);
                for (Site s : realm.sites) if (s.kingdom == k.id && s.type != SiteType.RUIN) realm.addRep(id, s.id, 6);
            } else {
                // выгода: кошель, но честь падает, а столица настороже
                realm.addHonor(id, -2);
                p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, 24));
                realm.addRep(id, capId, k.nation == Nation.DESERT ? 15 : -10);
            }
        } else {
            if (a) {
                takeShard(p, k.nation);
                realm.addHonor(id, 5);
                realm.addRep(id, capId, 80);
                set(realm, id, "crown_" + k.nation.key, 1);
            } else {
                realm.addHonor(id, -5);
                realm.addRep(id, capId, -40);
                set(realm, id, "claim_" + k.nation.key, 1);
            }
        }
        finish(realm, p, k, ch);
        return Component.translatable(base(k, ch) + (a ? ".a_text" : ".b_text"), site.name, "", k.name);
    }

    private static ItemStack shard(Nation n) {
        ItemStack st = new ItemStack(Items.AMETHYST_SHARD);
        st.set(DataComponents.CUSTOM_NAME, Component.translatable("cld_kingdoms.story.shard_item").withStyle(s -> s.withColor(ChatFormatting.GOLD).withItalic(false)));
        st.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable("cld_kingdoms.story.shard_lore", Component.translatable("cld_kingdoms.nation." + n.key)))));
        st.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("cld_shard", n.key);
        st.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
        return st;
    }

    private static void takeShard(ServerPlayer p, Nation n) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack st = p.getInventory().getItem(i);
            var data = st.get(DataComponents.CUSTOM_DATA);
            if (data != null && n.key.equals(data.copyTag().getString("cld_shard"))) {
                p.getInventory().setItem(i, ItemStack.EMPTY);
                return;
            }
        }
    }

    // кто идёт к игроку с прологом: игрок и номер сущности, до какого тика ждать
    private static final Map<UUID, long[]> SCENES = new HashMap<>();

    // раз в секунду: пролог сценкой и поручения дойти до места
    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.STORY.get()) return;
        ServerLevel level = server.overworld();
        for (Quest q : realm.quests) {
            if (q.kind != Quest.VISIT || q.have >= q.need) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(q.player);
            Site to = realm.site(q.target);
            if (p == null || to == null || p.serverLevel() != level || to.dist(p.getX(), p.getZ()) > Math.max(24, to.land() / 2)) continue;
            q.have = q.need;
            realm.setDirty();
            Site home = realm.site(q.site);
            Kingdom k = home == null ? null : realm.kingdomOf(home);
            if (k != null && q.story == 4 && flag(realm, q.player, "shard_" + k.nation.key) == 0) {
                set(realm, q.player, "shard_" + k.nation.key, 1);
                p.getInventory().placeItemBackInInventory(shard(k.nation));
                p.sendSystemMessage(Component.translatable("cld_kingdoms.story.shard_found").withStyle(ChatFormatting.GOLD));
                if (shards(realm, q.player) >= 3) {
                    award(p, "shards");
                    p.sendSystemMessage(Component.translatable("cld_kingdoms.story.three_shards").withStyle(ChatFormatting.LIGHT_PURPLE));
                }
            }
            Quests.sync(p);
        }
        if (!Cfg.STORY_SCENE.get()) return;
        long now = level.getGameTime();
        talkers(level, now);
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || flag(realm, p.getUUID(), "prologue") != 0) continue;
            long[] sc = SCENES.get(p.getUUID());
            if (sc != null) {
                var ent = level.getEntity((int) sc[0]);
                if (!(ent instanceof AbstractEntityCitizen c) || !c.isAlive()) {
                    SCENES.remove(p.getUUID());
                    continue;
                }
                if (c.distanceToSqr(p) < 16 || now > sc[1]) {
                    SCENES.remove(p.getUUID());
                    // далеко не дошёл: разговор откроется, когда игрок сам подойдёт
                    if (c.distanceToSqr(p) < 60) {
                        c.getNavigation().stop();
                        c.getLookControl().setLookAt(p);
                        Talk.ask(p, c.getId(), "prologue");
                    }
                } else {
                    c.getNavigation().moveTo(p, 1.0);
                }
                continue;
            }
            Site here = null;
            for (Site s : realm.sites) if (s.colonyId >= 0 && s.type != SiteType.RUIN && s.dist(p.getX(), p.getZ()) < s.land()) here = s;
            if (here == null) continue;
            AbstractEntityCitizen best = null;
            for (AbstractEntityCitizen c : level.getEntitiesOfClass(AbstractEntityCitizen.class, p.getBoundingBox().inflate(24, 8, 24))) {
                if (c.getCitizenData() == null || c.getCitizenData().isChild() || c.isSleeping()) continue;
                if (best == null || c.distanceToSqr(p) < best.distanceToSqr(p)) best = c;
            }
            if (best == null) continue;
            best.getNavigation().moveTo(p, 1.0);
            SCENES.put(p.getUUID(), new long[]{best.getId(), now + 240});
        }
    }

    private static final int HERALD = 0, GOSSIP = 1;
    // сценка: игрок, вид, глава, номера сущностей говорящих, до какого тика ждать
    private record Scene(UUID player, int kind, int chapter, int a, int b, long until) {}

    private static final List<Scene> TALKERS = new ArrayList<>();

    // ближние горожане идут к игроку и говорят: один зовёт во дворец, двое обсуждают дописанную главу
    private static void scene(ServerPlayer p, int kind, int chapter) {
        if (!Cfg.STORY_SCENE.get()) return;
        ServerLevel level = p.serverLevel();
        List<AbstractEntityCitizen> near = new ArrayList<>();
        for (AbstractEntityCitizen c : level.getEntitiesOfClass(AbstractEntityCitizen.class, p.getBoundingBox().inflate(28, 8, 28))) {
            if (c.getCitizenData() == null || c.getCitizenData().isChild() || c.isSleeping() || c.distanceToSqr(p) < 9) continue;
            near.add(c);
        }
        near.sort(java.util.Comparator.comparingDouble(c -> c.distanceToSqr(p)));
        int want = kind == GOSSIP ? 2 : 1;
        if (near.size() < want) return;
        for (int i = 0; i < want; i++) near.get(i).getNavigation().moveTo(p, 1.0);
        TALKERS.add(new Scene(p.getUUID(), kind, chapter, near.get(0).getId(), want == 2 ? near.get(1).getId() : -1, level.getGameTime() + 300));
    }

    private static void talkers(ServerLevel level, long now) {
        for (var it = TALKERS.iterator(); it.hasNext(); ) {
            Scene sc = it.next();
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(sc.player);
            var a = level.getEntity(sc.a);
            var b = sc.b < 0 ? null : level.getEntity(sc.b);
            if (p == null || !(a instanceof AbstractEntityCitizen ca) || !ca.isAlive() || (sc.b >= 0 && !(b instanceof AbstractEntityCitizen))) {
                it.remove();
                continue;
            }
            AbstractEntityCitizen cb = (AbstractEntityCitizen) b;
            boolean here = ca.distanceToSqr(p) < 25 && (cb == null || cb.distanceToSqr(p) < 36);
            if (!here && now < sc.until) {
                ca.getNavigation().moveTo(p, 1.0);
                if (cb != null) cb.getNavigation().moveTo(p, 1.0);
                continue;
            }
            it.remove();
            // не дошли и далеко: сценки не будет
            if (ca.distanceToSqr(p) > 400) continue;
            ca.getNavigation().stop();
            ca.getLookControl().setLookAt(p);
            int pick = Math.floorMod(sc.a + sc.chapter, sc.kind == GOSSIP ? 3 : 2);
            String an = ca.getCitizenData() == null ? "" : ca.getCitizenData().getName();
            if (sc.kind == HERALD) {
                p.sendSystemMessage(Component.translatable("cld_kingdoms.story.scene.say", an, Component.translatable("cld_kingdoms.story.scene.herald." + pick)).withStyle(ChatFormatting.YELLOW));
                continue;
            }
            Realm realm = Realm.get(level.getServer());
            Site site = null;
            for (Site s : realm.sites) if (s.colonyId >= 0 && s.dist(p.getX(), p.getZ()) < s.land() + 40) site = s;
            Kingdom k = site == null ? null : realm.kingdomOf(site);
            Component title = k == null ? Component.literal("") : title(k, sc.chapter);
            String bn = cb == null || cb.getCitizenData() == null ? "" : cb.getCitizenData().getName();
            if (cb != null) {
                cb.getNavigation().stop();
                cb.getLookControl().setLookAt(ca);
                ca.getLookControl().setLookAt(cb);
            }
            p.sendSystemMessage(Component.translatable("cld_kingdoms.story.scene.say", an, Component.translatable("cld_kingdoms.story.scene.gossip." + pick + ".a", title)).withStyle(ChatFormatting.YELLOW));
            p.sendSystemMessage(Component.translatable("cld_kingdoms.story.scene.say", bn, Component.translatable("cld_kingdoms.story.scene.gossip." + pick + ".b")).withStyle(ChatFormatting.YELLOW));
        }
    }

    // библиотека столицы (ответ 50): советник даёт список одной из четырёх книг
    public static MutableComponent library(Realm realm, ServerPlayer p, Kingdom k, Site site, String topic, List<String> topics) {
        if (topic.equals("library")) {
            for (int i = 1; i <= 4; i++) topics.add("lib_" + i);
            return Component.translatable("cld_kingdoms.story.lib.hi", site.name);
        }
        int vol = topic.charAt(topic.length() - 1) - '0';
        if (vol < 1 || vol > 4) return Component.translatable("cld_kingdoms.story.lib.hi", site.name);
        String mark = k.id + "_" + vol;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            var data = p.getInventory().getItem(i).get(DataComponents.CUSTOM_DATA);
            if (data != null && mark.equals(data.copyTag().getString("cld_book"))) return Component.translatable("cld_kingdoms.story.lib.have");
        }
        List<Component> pages = new ArrayList<>();
        if (vol == 1) for (int i = 0; i < 4; i++) pages.add(Component.translatable("cld_kingdoms.story.lib.1." + i));
        else if (vol == 2) for (int i = 0; i < 3; i++) pages.add(Component.translatable("cld_kingdoms.story.lib.2." + i));
        else if (vol == 3) {
            Site cap = realm.site(k.capital);
            int n = 0;
            for (Site s : realm.sites) if (s.kingdom == k.id && s.type != SiteType.RUIN) n++;
            pages.add(Component.translatable("cld_kingdoms.story.lib.3.0", k.name, Component.translatable("cld_kingdoms.nation." + k.nation.key), cap == null ? "" : cap.name, dev.cld.kingdoms.war.Dynasty.house(k)));
            pages.add(Component.translatable("cld_kingdoms.story.lib.3.1", n, k.treasury));
        } else {
            List<Component> lines = chronicle(realm, p);
            if (lines.isEmpty()) pages.add(Component.translatable("cld_kingdoms.story.lib.4.none"));
            // по две записи на страницу, не больше 40 страниц
            for (int i = 0; i < lines.size() && pages.size() < 40; i += 2) {
                MutableComponent pg = Component.empty().append(lines.get(i).copy().withStyle(ChatFormatting.BLACK));
                if (i + 1 < lines.size()) pg.append("\n\n").append(lines.get(i + 1).copy().withStyle(ChatFormatting.BLACK));
                pages.add(pg);
            }
        }
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        List<net.minecraft.server.network.Filterable<Component>> fp = new ArrayList<>();
        for (Component c : pages) fp.add(net.minecraft.server.network.Filterable.passThrough(c));
        String title = vol == 1 ? "High Crown" : vol == 2 ? "Three Peoples" : vol == 3 ? "The Realm" : "Deeds";
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new net.minecraft.world.item.component.WrittenBookContent(
                net.minecraft.server.network.Filterable.passThrough(title), site.name, 0, fp, true));
        book.set(DataComponents.ITEM_NAME, Component.translatable("cld_kingdoms.story.lib.title." + vol));
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("cld_book", mark);
        book.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
        p.getInventory().placeItemBackInInventory(book);
        deed(p, "library");
        return Component.translatable("cld_kingdoms.story.lib.given");
    }

    // после коронации (ответ 48): король с тремя осколками собирает Высокую Корону, остальным прежний конец хроники
    public static MutableComponent after(Realm realm, ServerPlayer p, Kingdom k, List<String> topics, boolean forge) {
        UUID id = p.getUUID();
        if (!Cfg.STORY_AFTER.get() || k == null || !id.equals(k.player)) return Component.translatable("cld_kingdoms.story.end");
        if (flag(realm, id, "highcrown") != 0) return Component.translatable("cld_kingdoms.story.after.done", k.name);
        int sh = shards(realm, id);
        if (sh < 3) return Component.translatable("cld_kingdoms.story.after.need", sh);
        if (!forge) {
            topics.add("story_crown");
            return Component.translatable("cld_kingdoms.story.after.offer", k.name);
        }
        set(realm, id, "highcrown", 1);
        realm.addHonor(id, 20);
        ItemStack crown = new ItemStack(Items.GOLDEN_HELMET);
        crown.set(DataComponents.CUSTOM_NAME, Component.translatable("cld_kingdoms.story.high_crown").withStyle(s -> s.withColor(ChatFormatting.GOLD).withItalic(false)));
        crown.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable("cld_kingdoms.story.high_crown_lore", k.name))));
        crown.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        crown.set(DataComponents.UNBREAKABLE, new net.minecraft.world.item.component.Unbreakable(true));
        p.getInventory().placeItemBackInInventory(crown);
        award(p, "high_crown");
        // державы видят в этом знак: недовольство при таком короле гаснет, соседи теплеют
        for (Kingdom o : realm.kingdoms) {
            if (o.id == k.id) continue;
            k.relations.merge(o.id, 20, (a, b) -> Math.min(100, a + b));
            o.relations.merge(k.id, 20, (a, b) -> Math.min(100, a + b));
        }
        realm.setDirty();
        Component line = Component.translatable("cld_kingdoms.story.after.news", p.getGameProfile().getName(), k.name).withStyle(ChatFormatting.LIGHT_PURPLE);
        for (ServerPlayer o : p.server.getPlayerList().getPlayers()) o.sendSystemMessage(line);
        return Component.translatable("cld_kingdoms.story.after.forged", k.name);
    }

    public static int shards(Realm realm, UUID p) {
        int n = 0;
        for (Nation nation : Nation.values()) n += flag(realm, p, "shard_" + nation.key);
        return n;
    }

    // записи хроники для журнала: что пройдено и куда идти дальше (ответы 44, 130)
    public static List<Component> chronicle(Realm realm, ServerPlayer p) {
        List<Component> out = new ArrayList<>();
        UUID id = p.getUUID();
        if (!Cfg.STORY.get() || flag(realm, id, "prologue") == 0) return out;
        out.add(Component.translatable("cld_kingdoms.story.line.prologue"));
        for (Kingdom k : realm.kingdoms) {
            int ch = chapter(realm, id, k), st = stage(realm, id, k);
            boolean known = ch > 0 || st > 0 || realm.kingdomRep(id, k.id) != 0;
            if (!known) continue;
            for (int c = 0; c < Math.min(ch, CHAPTERS); c++) {
                int choice = flag(realm, id, "ch" + k.id + "_" + c);
                if (choice != 0) out.add(Component.translatable("cld_kingdoms.story.line.choice.a", k.name, title(k, c), Component.translatable(base(k, c) + (choice == 1 ? ".a" : ".b"))));
                else out.add(Component.translatable("cld_kingdoms.story.line.done", k.name, title(k, c)));
            }
            if (ch >= CHAPTERS) {
                out.add(Component.translatable("cld_kingdoms.story.line.ending", k.name, Component.translatable("cld_kingdoms.story." + k.nation.key + ".end")).withStyle(ChatFormatting.LIGHT_PURPLE));
                continue;
            }
            if (st == TASK) out.add(Component.translatable("cld_kingdoms.story.line.task", k.name, title(k, ch)).withStyle(ChatFormatting.YELLOW));
            else if (st == BACK) out.add(Component.translatable("cld_kingdoms.story.line.back", k.name, title(k, ch)).withStyle(ChatFormatting.GREEN));
            else if (realm.rank(id, k.id)[0] < NEED_RANK[ch]) out.add(Component.translatable("cld_kingdoms.story.line.next_rank", k.name, title(k, ch), Component.translatable("cld_kingdoms.rank." + NEED_RANK[ch])).withStyle(ChatFormatting.GRAY));
            else out.add(Component.translatable("cld_kingdoms.story.line.next", k.name, title(k, ch)).withStyle(ChatFormatting.YELLOW));
        }
        int sh = shards(realm, id);
        if (sh > 0) out.add(Component.translatable("cld_kingdoms.story.line.shards", sh).withStyle(ChatFormatting.GOLD));
        if (flag(realm, id, "highcrown") != 0) out.add(Component.translatable("cld_kingdoms.story.line.high_crown").withStyle(ChatFormatting.LIGHT_PURPLE));
        return out;
    }

    // для проверок: поставить главу хроники державы
    public static String debug(Realm realm, ServerPlayer p, Kingdom k, int ch) {
        state(realm, p.getUUID(), k, Math.max(0, Math.min(CHAPTERS, ch)), NEW);
        Quests.sync(p);
        return "story " + k.name + ": chapter " + (chapter(realm, p.getUUID(), k) + 1) + ", need rank " + (ch < CHAPTERS ? NEED_RANK[ch] : 0) + ", rank " + realm.rank(p.getUUID(), k.id)[0];
    }

    public static String where(Realm realm, ServerPlayer p, Kingdom k) {
        return "story " + k.name + ": chapter " + (chapter(realm, p.getUUID(), k) + 1) + " stage " + stage(realm, p.getUUID(), k) + " end " + flag(realm, p.getUUID(), "end_" + k.id);
    }

    // достижение хроники: по ним же идёт глава в книге FTB Quests (ответ 52)
    private static void award(ServerPlayer p, String name) { grant(p, "story/" + name); }

    // достижение за дело вне хроники (ответ 156)
    public static void deed(ServerPlayer p, String name) { grant(p, "deeds/" + name); }

    private static void grant(ServerPlayer p, String path) {
        var adv = p.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, path));
        if (adv == null) return;
        var progress = p.getAdvancements().getOrStartProgress(adv);
        for (String c : progress.getRemainingCriteria()) p.getAdvancements().award(adv, c);
    }
}
