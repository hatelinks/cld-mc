package dev.cld.perf;

import java.util.Optional;

import net.minecraft.core.particles.ParticleGroup;

// Общий предел для пузырей колонн вверх и воронок вниз (BubbleParticleGroupMixin)
public final class BubbleGroup {
    public static final Optional<ParticleGroup> GROUP = Boolean.getBoolean("cld_perf.vanillaBubbles")
            ? Optional.empty() : Optional.of(new ParticleGroup(1500));

    private BubbleGroup() {
    }
}
