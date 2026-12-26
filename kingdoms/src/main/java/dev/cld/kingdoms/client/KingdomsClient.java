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

    public static void onTalk(Net.TalkOpen p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof TalkScreen t && t.entity == p.entity()) t.update(p);
        else mc.setScreen(new TalkScreen(p));
    }

    private static boolean ours(net.minecraft.world.entity.Entity e) {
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
