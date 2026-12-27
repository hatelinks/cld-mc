package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

// Бонус культуры (ответ 161): кто принят в державе, на её земле получает дар её народа.
// Север стойкость, срединные земли удача, пустыня быстрые ноги.
public final class Culture {
    private Culture() {}

    public static Holder<MobEffect> gift(Nation n) {
        return n == Nation.NORTH ? MobEffects.DAMAGE_RESISTANCE : n == Nation.DESERT ? MobEffects.MOVEMENT_SPEED : MobEffects.LUCK;
    }

    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.CULTURE.get() || server.getTickCount() % 100 != 47) return;
        for (ServerPlayer p : server.overworld().players()) {
            Site s = realm.at(p.getX(), p.getZ());
            Kingdom k = s == null ? null : realm.kingdomOf(s);
            if (k == null || realm.rank(p.getUUID(), k.id)[0] < Cfg.CULTURE_RANK.get()) continue;
            p.addEffect(new MobEffectInstance(gift(k.nation), 260, 0, true, false, true));
        }
    }
}
