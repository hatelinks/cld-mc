package dev.cld.kingdoms;

import dev.cld.kingdoms.city.CityBuilder;
import dev.cld.kingdoms.city.CityLife;
import dev.cld.kingdoms.city.Packs;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.net.Net;
import dev.cld.kingdoms.talk.Talk;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Realms;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Королевства: поселения NPC на колониях MineColonies. Форк War 'n Taxes лежит в том же jar отдельным модом minecolonytax.
@Mod(KingdomsMod.NS)
public final class KingdomsMod {
    public static final String NS = "cld_kingdoms";
    public static final Logger LOG = LoggerFactory.getLogger("cld_kingdoms");

    public KingdomsMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, Cfg.SPEC);
        modBus.addListener(Net::register);
        dev.cld.kingdoms.squad.Squad.init(modBus);
        var structureTypes = net.neoforged.neoforge.registries.DeferredRegister.create(net.minecraft.core.registries.Registries.STRUCTURE_TYPE, NS);
        structureTypes.register("site", () -> dev.cld.kingdoms.world.SiteStructure.TYPE);
        structureTypes.register(modBus);
        modBus.addListener((ModConfigEvent.Reloading e) -> {
            if (e.getConfig().getSpec() != Cfg.SPEC) return;
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server != null) server.execute(() -> Realms.refresh(server));
        });
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> Realms.onStart(e.getServer()));
        NeoForge.EVENT_BUS.addListener(dev.cld.kingdoms.city.Litter::onJoin);
        NeoForge.EVENT_BUS.addListener(dev.cld.kingdoms.city.Monuments::onTrades);
        NeoForge.EVENT_BUS.addListener(dev.cld.kingdoms.war.Breach::onDetonate);
        // расчёт плана в фоне не должен грузить процессор, пока мир сохраняется
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent e) -> dev.cld.kingdoms.world.Planner.cancel = true);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> {
            dev.cld.kingdoms.city.Litter.clear();
            Realms.onStop();
            dev.cld.kingdoms.trade.Caravans.clear();
            dev.cld.kingdoms.quest.Camps.clear();
            dev.cld.kingdoms.quest.Wayside.clear();
            dev.cld.kingdoms.war.Conquest.clear();
            dev.cld.kingdoms.war.Breach.clear();
            dev.cld.kingdoms.city.Monuments.clear();
            dev.cld.kingdoms.city.Paste.clear();
            dev.cld.kingdoms.trade.Estate.clear();
            dev.cld.kingdoms.squad.Watch.clear();
            dev.cld.kingdoms.war.Oath.clear();
            dev.cld.kingdoms.quest.Defence.clear();
            CityBuilder.clear();
            CityLife.clear();
            Packs.clear();
            Law.clear();
            dev.cld.kingdoms.world.Heights.clear();
            dev.cld.kingdoms.world.Roads.clear();
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            ServerLevel level = e.getServer().overworld();
            Realm realm = Realm.get(level);
            CityBuilder.tick(level, realm);
            CityLife.tick(level, realm);
            Law.tick(level, realm);
            Talk.tick(level, realm);
            dev.cld.kingdoms.world.Roads.tick(level, realm);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level && level.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
                dev.cld.kingdoms.world.Roads.onLoad(level, Realm.get(level), e.getChunk().getPos().x, e.getChunk().getPos().z);
            }
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> Commands.register(e.getDispatcher()));
        Law.init();
        Talk.init();
        dev.cld.kingdoms.quest.Quests.init();
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            dev.cld.kingdoms.client.KingdomsClient.init(modBus, container);
        }
    }
}
