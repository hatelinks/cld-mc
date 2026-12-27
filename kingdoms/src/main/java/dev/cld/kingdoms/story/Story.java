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

    public static final int CHAPTERS = 5;
    // с какого ранга в державе открывается глава
    private static final int[] NEED_RANK = {0, 1, 2, 3, 4};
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

    private static boolean hasChoice(int chapter) { return chapter == 2 || chapter == 4; }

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
        if (st == TASK) {
            Quest q = storyQuest(realm, id, k);
            if (q != null) return Component.translatable("cld_kingdoms.story.busy", site.name, Quests.describe(realm, q));
            // поручение бросили: глава начнётся заново
            st = NEW;
        }
        if (st == BACK) {
            MutableComponent out = Component.translatable(base(k, ch) + (ch == 4 ? ".intro" : ".outro"), site.name, "", k.name);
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
        if (ch == 4) {
            state(realm, id, k, ch, BACK);
            topics.add("st_" + k.nation.key + "_5_a");
            topics.add("st_" + k.nation.key + "_5_b");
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
    }

    private static void finish(Realm realm, ServerPlayer p, Kingdom k, int ch) {
        state(realm, p.getUUID(), k, ch + 1, NEW);
        award(p, k.nation.key + "_" + (ch + 1));
        Quests.sync(p);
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
        if (ch == 2) {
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
            if (k != null && flag(realm, q.player, "shard_" + k.nation.key) == 0) {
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
            if (ch >= CHAPTERS) continue;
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

    // достижение хроники: по ним же идёт глава в книге FTB Quests (ответ 52)
    private static void award(ServerPlayer p, String name) {
        var adv = p.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "story/" + name));
        if (adv == null) return;
        var progress = p.getAdvancements().getOrStartProgress(adv);
        for (String c : progress.getRemainingCriteria()) p.getAdvancements().award(adv, c);
    }
}
