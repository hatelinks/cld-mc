package dev.cld.compat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Atmospherics 2.6.5: у пещерных биомов в пресете густой цветной туман прямо от камеры
// (lush_caves зелёный, deep_dark бирюзовый, dripstone_caves коричневый). В мире tcw эти биомы
// лежат под землёй и на средних высотах, и в пещерах, шахтах и воронках от бомб всё зеленеет.
// Пещерные биомы просто не участвуют в смешивании: остаются соседние наземные, а если вокруг
// одни пещеры, Atmospherics отдаёт туман игре (обычный ванильный у края прорисовки).
@Mixin(targets = "com.beash.atmospherics.util.BiomeBlendUtil", remap = false)
public abstract class AtmosphericsCaveFogMixin {
    @Inject(method = "resolveSettings", at = @At("HEAD"), cancellable = true, remap = false)
    private static void cld$skipCaveBiomes(@Coerce Object cfg, String biomeId, CallbackInfoReturnable<Object> cir) {
        if (isCave(biomeId)) cir.setReturnValue(null);
    }

    private static boolean isCave(String id) {
        if (id == null) return false;
        return id.equals("minecraft:lush_caves")
                || id.equals("minecraft:deep_dark")
                || id.equals("minecraft:dripstone_caves")
                || id.startsWith("yungscavebiomes:");
    }
}
