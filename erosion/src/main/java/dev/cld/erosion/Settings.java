package dev.cld.erosion;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;

import java.util.HashSet;
import java.util.Set;

// Снимок настроек в простых полях: читать конфиг на каждом тике воды дорого.
public final class Settings {
    public static volatile Settings now = new Settings();

    public final boolean enabled;
    public final float activity;
    public final double resist;
    public final int budget, minY, maxY;
    public final Set<ResourceKey<Level>> dims = new HashSet<>();
    public final boolean edge, digDown, lowerWater, wall, bed, moss;
    public final boolean natural, leaves, farmland, build, wool;
    public final boolean colonies, tcw, trees;
    public final int tcwMargin;

    private Settings() {
        enabled = Cfg.b(Cfg.ENABLED);
        activity = (float) Cfg.d(Cfg.ACTIVITY);
        resist = Cfg.d(Cfg.RESIST);
        budget = Cfg.i(Cfg.BUDGET);
        minY = Cfg.i(Cfg.MIN_Y);
        maxY = Cfg.i(Cfg.MAX_Y);
        for (String s : Cfg.list(Cfg.DIMENSIONS)) {
            ResourceLocation id = ResourceLocation.tryParse(s.trim());
            if (id != null) dims.add(ResourceKey.create(Registries.DIMENSION, id));
        }
        edge = Cfg.b(Cfg.EDGE);
        digDown = Cfg.b(Cfg.DIG_DOWN);
        lowerWater = Cfg.b(Cfg.LOWER_WATER);
        wall = Cfg.b(Cfg.WALL);
        bed = Cfg.b(Cfg.BED);
        natural = Cfg.b(Cfg.NATURAL);
        leaves = Cfg.b(Cfg.LEAVES);
        farmland = Cfg.b(Cfg.FARMLAND);
        build = Cfg.b(Cfg.BUILD);
        wool = Cfg.b(Cfg.WOOL);
        moss = Cfg.b(Cfg.MOSS) && build;
        colonies = Cfg.b(Cfg.PROTECT_COLONIES);
        tcw = Cfg.b(Cfg.PROTECT_TCW);
        tcwMargin = Cfg.i(Cfg.TCW_MARGIN);
        trees = Cfg.b(Cfg.PROTECT_TREES);
    }

    public static void refresh() {
        now = new Settings();
        Erodables.reset();
    }
}
