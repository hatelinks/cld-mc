package dev.cld.compat.mixin;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// Sable 2.0.6 переписывает PlayerList.broadcast целиком (@Overwrite), и в нём уже нет вызовов
// player.getX/getY/getZ, на которые Steam 'n' Rails 1.8.0 ставит свой WrapOperation (управление
// машинистом издалека). Без заплатки игра падает при запуске. Миксин Steam 'n' Rails снимает плагин,
// а тут то же самое делаем по коду Sable: если игрок смотрит глазами машиниста, звуки и частицы
// считаются от машиниста. Приоритет выше, чем у Sable, иначе в его метод не встать.
@Mixin(value = PlayerList.class, priority = 1100)
public abstract class SablePlayerListConductorMixin {
    @Redirect(method = "broadcast", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;position()Lnet/minecraft/world/phys/Vec3;"), require = 0)
    private Vec3 cld$conductorPos(ServerPlayer player) {
        Entity cam = player.getCamera();
        if (cam != player && cam != null && "railways".equals(BuiltInRegistries.ENTITY_TYPE.getKey(cam.getType()).getNamespace())) {
            return cam.position();
        }
        return player.position();
    }
}
