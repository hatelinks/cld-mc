package dev.cld.kingdoms.mixin;

import com.mojang.datafixers.util.Pair;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Ванильный /locate structure cld_kingdoms:... отвечает по плану королевств: наших поселений нет среди структур мира.
@Mixin(ChunkGenerator.class)
public abstract class LocateMixin {
    @Inject(method = "findNearestMapStructure", at = @At("HEAD"), cancellable = true)
    private void cld$locateSite(ServerLevel level, HolderSet<Structure> set, BlockPos pos, int radius, boolean skipKnown,
                                CallbackInfoReturnable<Pair<BlockPos, Holder<Structure>>> cir) {
        // памятники: monument любой целый, monument_ruin руины, monument_<вид> один вид
        if (set.size() == 1 && set.get(0).value() instanceof SiteStructure) {
            String name = set.get(0).unwrapKey().map(k -> k.location().getPath()).orElse("");
            if (name.startsWith("monument")) {
                dev.cld.kingdoms.world.Monument m = dev.cld.kingdoms.city.Monuments.nearest(Realm.get(level.getServer()), name, pos.getX(), pos.getZ());
                cir.setReturnValue(m == null ? null : Pair.of(new BlockPos(m.x, m.y > 0 ? m.y : 64, m.z), set.get(0)));
                return;
            }
        }
        Holder<Structure> ours = null;
        Site best = null;
        for (Holder<Structure> h : set) {
            if (!(h.value() instanceof SiteStructure)) continue;
            if (ours == null) ours = h;
            String name = h.unwrapKey().map(k -> k.location().getPath()).orElse("");
            Site s = SiteStructure.find(Realm.get(level.getServer()), name, pos.getX(), pos.getZ());
            if (s != null && (best == null || s.dist(pos.getX(), pos.getZ()) < best.dist(pos.getX(), pos.getZ()))) {
                best = s;
                ours = h;
            }
        }
        if (ours == null) return;
        if (best != null) cir.setReturnValue(Pair.of(new BlockPos(best.x, best.y > 0 ? best.y : 64, best.z), ours));
        else if (set.size() == 1) cir.setReturnValue(null);
    }
}
