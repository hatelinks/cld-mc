package dev.cld.kingdoms.world;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

// Пустая структура: сама в мире не появляется, нужна только чтобы ванильный /locate structure знал наши поселения.
// Имена лежат в data/cld_kingdoms/worldgen/structure: вид, народ или народ_вид.
public final class SiteStructure extends Structure {
    public static final MapCodec<SiteStructure> CODEC = simpleCodec(SiteStructure::new);
    public static StructureType<SiteStructure> TYPE = () -> CODEC;

    public SiteStructure(StructureSettings settings) { super(settings); }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) { return Optional.empty(); }

    @Override
    public StructureType<?> type() { return TYPE; }

    // ближайшее поселение под имя структуры или null
    public static Site find(Realm realm, String name, double x, double z) {
        SiteType type = null;
        Nation nation = null;
        for (String part : name.split("_")) {
            for (SiteType t : SiteType.values()) if (t.key.equals(part)) type = t;
            for (Nation n : Nation.values()) if (n.key.equals(part)) nation = n;
        }
        Site best = null;
        double bd = Double.MAX_VALUE;
        for (Site s : realm.sites) {
            if (type != null && s.type != type) continue;
            if (nation != null && realm.kingdomOf(s).nation != nation) continue;
            double d = s.dist(x, z);
            if (d < bd) {
                bd = d;
                best = s;
            }
        }
        return best;
    }
}
