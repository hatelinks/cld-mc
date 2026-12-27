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
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent e) -> e.register(JOURNAL_KEY));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) -> e.registerAboveAll(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(dev.cld.kingdoms.KingdomsMod.NS, "tracker"), KingdomsClient::tracker));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            while (JOURNAL_KEY.consumeClick()) if (mc.screen == null && mc.player != null) mc.setScreen(new JournalScreen());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> journal = EMPTY);
        // вышли из мира: карта другого мира не должна показывать прежние значки
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> onMap(new Net.MapSites(false, java.util.List.of())));
    }

    public static void onColonies(Net.NpcColonies p) {
        npcColonies = new HashSet<>(p.ids());
    }

    // последний список для карты и тот, кто его рисует (плагин JourneyMap, если мод стоит)
    public static Net.MapSites map = new Net.MapSites(false, java.util.List.of());
    public static Runnable mapPainter;

    public static void onMap(Net.MapSites p) {
        map = p;
        if (mapPainter != null) mapPainter.run();
    }

    public static final net.minecraft.client.KeyMapping JOURNAL_KEY = new net.minecraft.client.KeyMapping("key.cld_kingdoms.journal",
            com.mojang.blaze3d.platform.InputConstants.KEY_N, "key.categories.cld_kingdoms");
    private static final Net.Journal EMPTY = new Net.Journal(0, 5, java.util.List.of(), java.util.List.of(), java.util.List.of());
    public static Net.Journal journal = EMPTY;

    public static void onJournal(Net.Journal p) {
        boolean marks = journal.quests().size() != p.quests().size();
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

    // небольшой трекер заданий сбоку: до трёх строк, не поверх окон и не при скрытом интерфейсе
    private static void tracker(net.minecraft.client.gui.GuiGraphics g, net.minecraft.client.DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (journal.quests().isEmpty() || mc.options.hideGui || mc.screen != null || mc.getDebugOverlay().showDebugScreen()) return;
        int w = Math.min(170, g.guiWidth() / 3);
        int x = g.guiWidth() - w - 4, y = g.guiHeight() / 4;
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
            y += h + 2;
        }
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
