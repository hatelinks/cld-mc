package dev.cld.erosion;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

// Размыв водой: свой мод на основе Water Erosion (13rac1, GPL-3.0), только сервер, клиенту не обязателен.
@Mod(ErosionMod.NS)
public final class ErosionMod {
    public static final String NS = "cld_erosion";

    public ErosionMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, Cfg.SPEC);
        modBus.addListener((ModConfigEvent.Loading e) -> { if (e.getConfig().getSpec() == Cfg.SPEC) Settings.refresh(); });
        modBus.addListener((ModConfigEvent.Reloading e) -> { if (e.getConfig().getSpec() == Cfg.SPEC) Settings.refresh(); });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> Guard.clear());
        if (Stats.ON) NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> Stats.tick());
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            dev.cld.erosion.client.ErosionClient.init(container);
        }
    }
}
