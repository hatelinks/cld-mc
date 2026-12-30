package dev.cld.kingdoms.client;

import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import dev.cld.kingdoms.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.HashSet;
import java.util.Set;

// Клиентская часть: экран настроек для TC Моды, окно разговора, перехват клика по жителю города NPC.
public final class KingdomsClient {
    private KingdomsClient() {}

    private static Set<Integer> npcColonies = Set.of();

    public static void init(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (IConfigScreenFactory) ConfigurationScreen::new);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, KingdomsClient::onInteract);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, KingdomsClient::onInteractAt);
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent e) -> {
            e.register(JOURNAL_KEY);
            e.register(SQUAD_KEY);
        });
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(dev.cld.kingdoms.squad.Squad.SOLDIER.get(), SoldierRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) -> e.registerAboveAll(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(dev.cld.kingdoms.KingdomsMod.NS, "tracker"), KingdomsClient::tracker));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            while (JOURNAL_KEY.consumeClick()) if (mc.screen == null && mc.player != null) mc.setScreen(new JournalScreen());
            while (SQUAD_KEY.consumeClick()) if (mc.screen == null && mc.player != null) mc.setScreen(new SquadScreen());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> journal = EMPTY);
        // книга квестов FTB Quests сначала спрашивает, что открыть: квесты сборки или дела королевств
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem e) -> {
            if (!e.getLevel().isClientSide || !dev.cld.kingdoms.Cfg.QUEST_BOOK.get()) return;
            var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.getItemStack().getItem());
            if (!id.getNamespace().equals("ftbquests") || !id.getPath().equals("book")) return;
            e.setCanceled(true);
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            Minecraft.getInstance().setScreen(new BookScreen());
        });
        // вышли из мира: карта другого мира не должна показывать прежние значки
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> onMap(new Net.MapSites(false, java.util.List.of())));
    }

    public static void onColonies(Net.NpcColonies p) {
        npcColonies = new HashSet<>(p.ids());
        java.util.Map<Long, Integer> m = new java.util.HashMap<>();
        for (int i = 0; i + 2 < p.roles().size(); i += 3) m.put((long) p.roles().get(i) << 32 | p.roles().get(i + 1), p.roles().get(i + 2));
        roles = m;
    }

    private static java.util.Map<Long, Integer> roles = java.util.Map.of();

    // должность жителя колонии державы, 0 если нет
    public static int role(int colony, int citizen) { return roles.getOrDefault((long) colony << 32 | citizen, 0); }

    // последний список для карты и тот, кто его рисует (плагин JourneyMap, если мод стоит)
    public static Net.MapSites map = new Net.MapSites(false, java.util.List.of());
    public static Runnable mapPainter;

    // те же поселения точками на карте мира tcw (ответ 14). Через рефлексию: старый tcw без MapMarks просто пропускается
    private static void tcwMarks(Net.MapSites p) {
        try {
            Class<?> c = Class.forName("dev.cld.tcw.client.MapMarks");
            int n = p.sites().size();
            double[] xs = new double[n], zs = new double[n];
            int[] colors = new int[n];
            String[] names = new String[n];
            int[] byNation = {0xFF6FB7E8, 0xFFE04040, 0xFFE8A030};
            for (int i = 0; i < n; i++) {
                Net.MapSite s = p.sites().get(i);
                xs[i] = s.x();
                zs[i] = s.z();
                colors[i] = byNation[Math.max(0, Math.min(2, s.nation()))];
                names[i] = s.name() + " (" + s.kingdom() + ")";
                if (s.goods() != 0) names[i] += ". " + goods(s.goods());
                if (s.type() >= 16) {
                    names[i] = net.minecraft.client.resources.language.I18n.get(s.type() == 18 ? "cld_kingdoms.map.monument_cave" : s.type() == 17 ? "cld_kingdoms.map.monument_ruin" : "cld_kingdoms.map.monument",
                            net.minecraft.client.resources.language.I18n.get("cld_kingdoms.monument." + s.name()), s.kingdom());
                    if (s.type() != 16) colors[i] = 0xFFB0B0B0;
                }
            }
            c.getMethod("set", String.class, double[].class, double[].class, int[].class, String[].class).invoke(null, "cld_kingdoms", xs, zs, colors, names);
            // земли держав на той же карте (ответ 150); у tcw до 0.11.12 метода нет
            java.util.List<Net.MapSite> own = new java.util.ArrayList<>();
            java.util.List<String> kn = new java.util.ArrayList<>();
            for (Net.MapSite s : p.sites()) {
                if (s.type() >= 16 || s.type() == 4) continue;
                own.add(s);
                if (!kn.contains(s.kingdom())) kn.add(s.kingdom());
            }
            java.util.Collections.sort(kn);
            double[] zx = new double[own.size()], zz = new double[own.size()], zr = new double[own.size()];
            int[] zc = new int[own.size()];
            for (int i = 0; i < own.size(); i++) {
                zx[i] = own.get(i).x();
                zz[i] = own.get(i).z();
                zr[i] = 1600;
                zc[i] = JournalScreen.tint(kn, own.get(i).kingdom());
            }
            try {
                c.getMethod("zones", String.class, double[].class, double[].class, double[].class, int[].class).invoke(null, "cld_kingdoms", zx, zz, zr, zc);
            } catch (NoSuchMethodException e) {
                // старый tcw
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            // tcw нет или он старый
        }
    }

    // строка о товарах поселения для подписи на карте
    public static String goods(int packed) {
        String[] k = new String[3];
        for (int i = 0; i < 3; i++) k[i] = net.minecraft.client.resources.language.I18n.get("cld_kingdoms.market.kind." + (((packed >> (4 * i)) & 15) - 1));
        return net.minecraft.client.resources.language.I18n.get("cld_kingdoms.map.goods", k[0], k[1], k[2]);
    }

    public static void onMap(Net.MapSites p) {
        tcwMarks(p);
        map = p;
        if (mapPainter != null) mapPainter.run();
    }

    public static final net.minecraft.client.KeyMapping JOURNAL_KEY = new net.minecraft.client.KeyMapping("key.cld_kingdoms.journal",
            com.mojang.blaze3d.platform.InputConstants.KEY_N, "key.categories.cld_kingdoms");
    public static final net.minecraft.client.KeyMapping SQUAD_KEY = new net.minecraft.client.KeyMapping("key.cld_kingdoms.squad",
            com.mojang.blaze3d.platform.InputConstants.KEY_H, "key.categories.cld_kingdoms");
    public static Net.RealmInfo realm = new Net.RealmInfo(java.util.List.of(), 0, 0);

    public static Net.Almanac almanac = new Net.Almanac(java.util.List.of(), java.util.List.of(), java.util.List.of());

    public static void onAlmanac(Net.Almanac p) {
        almanac = p;
        if (Minecraft.getInstance().screen instanceof JournalScreen s) s.refresh();
    }

    // сервер прислал сводку поселения: окно поверх того, что открыто
    public static void onSite(Net.SiteInfo p) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new InfoScreen(p.title(), p.lines(), mc.screen instanceof JournalScreen ? mc.screen : null));
    }

    public static void onRealm(Net.RealmInfo p) {
        realm = p;
        if (Minecraft.getInstance().screen instanceof JournalScreen s) s.refresh();
    }

    private static final Net.Journal EMPTY = new Net.Journal(0, 5, java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of());
    public static Net.Journal journal = EMPTY;

    public static void onJournal(Net.Journal p) {
        boolean marks = journal.quests().size() != p.quests().size();
        for (int i = 0; !marks && i < p.quests().size(); i++) {
            marks = journal.quests().get(i).x() != p.quests().get(i).x() || journal.quests().get(i).z() != p.quests().get(i).z();
        }
        journal = p;
        if (marks && mapPainter != null) mapPainter.run();
        if (Minecraft.getInstance().screen instanceof JournalScreen s) s.refresh();
    }

    // сколько сделано: у доставки считаем предметы в рюкзаке игрока
    static int have(Net.JournalQuest q) {
        if (q.have() >= 0) return Math.min(q.have(), q.need());
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || q.item().isEmpty()) return 0;
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(q.item()));
        int n = 0;
        for (var st : mc.player.getInventory().items) if (st.is(item)) n += st.getCount();
        return Math.min(n, q.need());
    }

    // квесты сборки: окно FTB Quests, через рефлексию, чтобы мод работал и без него
    static void openPackQuests() {
        try {
            Class.forName("dev.ftb.mods.ftbquests.client.ClientQuestFile").getMethod("openGui").invoke(null);
        } catch (ReflectiveOperationException | LinkageError e) {
            dev.cld.kingdoms.KingdomsMod.LOG.warn("Книга квестов FTB Quests не открылась: {}", e.toString());
        }
    }

    // небольшой трекер заданий сбоку: до трёх строк, не поверх окон и не при скрытом интерфейсе
    private static void tracker(net.minecraft.client.gui.GuiGraphics g, net.minecraft.client.DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (!dev.cld.kingdoms.Cfg.QUEST_HUD.get() || journal.quests().isEmpty() || mc.options.hideGui || mc.screen != null || mc.getDebugOverlay().showDebugScreen()) return;
        int w = Math.min(170, g.guiWidth() / 3);
        // по умолчанию слева: справа вверху миникарта JourneyMap
        int x = dev.cld.kingdoms.Cfg.QUEST_TRACKER_RIGHT.get() ? g.guiWidth() - w - 4 : 4, y = g.guiHeight() / 3;
        int shown = 0;
        for (Net.JournalQuest q : journal.quests()) {
            if (shown++ >= 3) break;
            int have = have(q);
            boolean done = have >= q.need();
            var lines = mc.font.split(q.text(), w - 6);
            int h = Math.min(2, lines.size()) * 9 + 11;
            g.fill(x, y, x + w, y + h, 0x70000000);
            for (int i = 0; i < Math.min(2, lines.size()); i++) g.drawString(mc.font, lines.get(i), x + 3, y + 2 + i * 9, 0xFFFFFF);
            g.drawString(mc.font, have + "/" + q.need(), x + 3, y + h - 9, done ? 0x80E080 : 0xC8A040);
            if (dev.cld.kingdoms.Cfg.QUEST_ARROW.get() && mc.player != null && mc.player.level().dimension() == net.minecraft.world.level.Level.OVERWORLD) {
                String way = way(mc.player, q.x(), q.z());
                g.drawString(mc.font, way, x + w - 3 - mc.font.width(way), y + h - 9, 0xE0E0E0);
            }
            y += h + 2;
        }
    }

    private static final String[] ARROWS = {"\u2191", "\u2197", "\u2192", "\u2198", "\u2193", "\u2199", "\u2190", "\u2196"};

    // стрелка к цели относительно взгляда игрока и расстояние в блоках
    private static String way(net.minecraft.world.entity.player.Player p, int x, int z) {
        double dx = x + 0.5 - p.getX(), dz = z + 0.5 - p.getZ();
        int dist = (int) Math.sqrt(dx * dx + dz * dz);
        if (dist < 12) return dist + " м";
        // угол на цель в градусах как у поворота игрока: 0 это юг, растёт по часовой
        double to = Math.toDegrees(Math.atan2(-dx, dz));
        double rel = net.minecraft.util.Mth.wrapDegrees(to - p.getYRot());
        int i = Math.floorMod((int) Math.round(rel / 45.0), 8);
        return ARROWS[i] + " " + dist + " м";
    }

    public static void onTalk(Net.TalkOpen p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof TalkScreen t && t.entity == p.entity()) t.update(p);
        else mc.setScreen(new TalkScreen(p));
    }

    static boolean ours(net.minecraft.world.entity.Entity e) {
        return e instanceof AbstractEntityCitizen c && npcColonies.contains(c.getCitizenColonyHandler().getColonyId());
    }

    // окно жителя MineColonies открывается на клиенте само, поэтому клик гасим и здесь
    private static void onInteract(PlayerInteractEvent.EntityInteract e) {
        if (!e.getLevel().isClientSide || !ours(e.getTarget())) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
    }

    private static void onInteractAt(PlayerInteractEvent.EntityInteractSpecific e) {
        if (!e.getLevel().isClientSide || !ours(e.getTarget())) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.PASS);
    }
}
