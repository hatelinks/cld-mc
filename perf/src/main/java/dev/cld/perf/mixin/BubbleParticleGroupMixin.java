package dev.cld.perf.mixin;

import java.util.Optional;

import dev.cld.perf.BubbleGroup;
import net.minecraft.client.particle.BubbleColumnUpParticle;
import net.minecraft.client.particle.WaterCurrentDownParticle;
import net.minecraft.core.particles.ParticleGroup;
import org.spongepowered.asm.mixin.Mixin;

// Общий предел на пузыри колонн, как у ванильных частиц спорового цветка: больше 1500 разом не живёт,
// сколько бы колонн ни было рядом. Без этого они занимают общий предел 16384 и вытесняют остальные частицы.
@Mixin({BubbleColumnUpParticle.class, WaterCurrentDownParticle.class})
public abstract class BubbleParticleGroupMixin {
    public Optional<ParticleGroup> getParticleGroup() {
        return BubbleGroup.GROUP;
    }
}
