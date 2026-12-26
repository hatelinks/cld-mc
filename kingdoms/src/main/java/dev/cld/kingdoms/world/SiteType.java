package dev.cld.kingdoms.world;

// Вид поселения. core это доля территории под застройку внутри стен.
public enum SiteType {
    CAPITAL("capital", 0.24, 2),
    CITY("city", 0.27, 1),
    CASTLE("castle", 0.3, 1),
    VILLAGE("village", 0.5, 0),
    RUIN("ruin", 0.3, 1);

    public final String key;
    public final double core;
    public final int rings;

    SiteType(String key, double core, int rings) {
        this.key = key;
        this.core = core;
        this.rings = rings;
    }

    public boolean colony() { return this != RUIN; }
}
