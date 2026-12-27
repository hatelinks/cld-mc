package dev.cld.compat.mixin;

import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.BossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// MineColonies 1.1.1368: полоса набега скандинавов и амазонок включает туман мира, как у дракона Края.
// Игра тогда сжимает видимость до 64 блоков у всех, кто рядом с колонией. Колоний cld_kingdoms много,
// набеги на них идут часто, и весь край вокруг города тонул в белой дымке (Брандхолл, Хвитстад, 27.12).
// Полоса набега остаётся, без тумана.
@Mixin(targets = {
        "com.minecolonies.core.colony.events.raid.norsemenevent.NorsemenRaidEvent",
        "com.minecolonies.core.colony.events.raid.norsemenevent.NorsemenShipRaidEvent",
        "com.minecolonies.core.colony.events.raid.amazonevent.AmazonRaidEvent" }, remap = false)
public abstract class MineColoniesRaidFogMixin {
    @Redirect(method = "updateRaidBar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerBossEvent;setCreateWorldFog(Z)Lnet/minecraft/world/BossEvent;"), remap = false, require = 0)
    private BossEvent cld$noRaidFog(ServerBossEvent bar, boolean fog) {
        return bar.setCreateWorldFog(false);
    }
}
