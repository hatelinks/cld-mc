package dev.cld.kingdoms.client.skin;

import com.minecolonies.api.client.render.modeltype.CitizenModel;
import com.minecolonies.api.client.render.modeltype.IModelType;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.cld.kingdoms.KingdomsMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// Скины жителей держав. Текстура собирается на клиенте из слоёв и хранится в памяти: файлов на каждую профессию, пол и лицо нет.
// Включается стилем колонии вида cld_<народ>_<ранг>_<цвет герба 1>_<цвет герба 2>, обычные колонии MineColonies не затронуты.
public final class Skins {
    public static final String PREFIX = "cld_";
    private static final Map<String, ResourceLocation> CACHE = new HashMap<>();
    private static boolean broken;
    private static Field cubesF, childrenF, polygonsF, verticesF, normalF, uF, vF;

    private static final java.util.Set<String> SEEN = new java.util.HashSet<>();

    private Skins() { }

    public static void clear() { CACHE.clear(); }

    // зовётся вместо IModelType.getTexture: для своих стилей отдаёт собранную текстуру
    public static ResourceLocation texture(IModelType type, AbstractEntityCitizen e) {
        try {
            String style = e.getEntityData().get(AbstractEntityCitizen.DATA_STYLE);
            if (Boolean.getBoolean("cld.skinlog") && SEEN.add(style + "|" + type.getName() + "|" + e.getTextureId())) KingdomsMod.LOG.info("Стиль жителя {} {} {} {}", e.getName().getString(), style, type.getName(), e.getTextureId());
            if (style == null || !style.startsWith(PREFIX) || broken || !RenderSystem.isOnRenderThread()) return type.getTexture(e);
            String[] p = style.split("_");
            int nation = switch (p[1]) { case "north" -> Look.NORTH; case "desert" -> Look.DESERT; default -> Look.MID; };
            // набор из ратуши своей колонии без ранга и цветов: средний достаток, красное с белым
            int rank = p.length > 2 ? num(p[2]) : 1, a = p.length > 3 ? num(p[3]) : 14, b = p.length > 4 ? num(p[4]) : 0;
            String job = type.getName().getPath();
            boolean female = e.isFemale();
            boolean cold = "_w".equals(e.getEntityData().get(AbstractEntityCitizen.DATA_TEXTURE_SUFFIX));
            // восемь лиц на профессию и пол
            int face = Math.floorMod(e.getTextureId(), 8);
            // должность в поселении державы: правитель, семья, советник, капитан, жрец, старосты гильдий
            int role = dev.cld.kingdoms.client.KingdomsClient.role(e.getCitizenColonyHandler().getColonyId(), e.getCivilianID());
            String key = style + "|" + job + "|" + female + "|" + face + "|" + cold + (role > 0 ? "|r" + role : "");
            ResourceLocation have = CACHE.get(key);
            if (have != null) return have;
            // у правителя и наследника общие черты дома: кожа, волосы и глаза от одного зерна (ответ 33)
            long looks = role == Look.RULER || role == Look.HEIR ? 1000 + Math.floorMod((p[1] + a + "|" + b + "|" + e.getCitizenColonyHandler().getColonyId()).hashCode(), 64) + nation * 100L : face + nation * 100L;
            Look k = Look.of(nation, Look.roleJob(role, job), female, role > 0 ? Math.max(rank, 2) : rank, cold, looks, dye(a), dye(b));
            if (role > 0) Look.role(k, role, nation, cold, dye(a), dye(b), style.hashCode());
            if (p.length > 5) Look.mood(k, num(p[5]), role > 0 || job.equals("noble") || job.equals("aristocrat"), dye(a), dye(b));
            Painter s = Painter.paint(k, key.hashCode());
            CitizenModel<AbstractEntityCitizen> model = female ? type.getFemaleModel() : type.getMaleModel();
            if (model != null) extras(s, k, model);
            NativeImage img = new NativeImage(Painter.W, Painter.H, true);
            for (int y = 0; y < Painter.H; y++) {
                for (int x = 0; x < Painter.W; x++) {
                    int c = s.px[y * Painter.W + x];
                    img.setPixelRGBA(x, y, (c & 0xFF00FF00) | ((c >> 16) & 255) | ((c & 255) << 16));
                }
            }
            ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "skin/" + Integer.toHexString(key.hashCode()) + "_" + CACHE.size());
            Minecraft.getInstance().getTextureManager().register(rl, new DynamicTexture(img));
            CACHE.put(key, rl);
            if (Boolean.getBoolean("cld.skinlog")) KingdomsMod.LOG.info("Скин жителя {}", key);
            return rl;
        } catch (Throwable t) {
            // свои скины не должны ронять игру: при любой ошибке остаются скины MineColonies
            broken = true;
            KingdomsMod.LOG.error("Скины жителей выключены до перезапуска", t);
            return type.getTexture(e);
        }
    }

    // воин державы: служба и род войск дают одежду, цвета державы накидку, уровень достаток, лицо своё у каждого
    public static ResourceLocation soldier(dev.cld.kingdoms.squad.Soldier s) {
        try {
            int look = s.look();
            if (broken || (look & 1 << 20) == 0 || !dev.cld.kingdoms.Cfg.SKINS.get() || !RenderSystem.isOnRenderThread()) return null;
            int duty = look & 31, kind = look >> 5 & 7, a = look >> 12 & 15, b = look >> 16 & 15;
            boolean merc = (look & 1 << 8) != 0, rebel = (look & 1 << 9) != 0;
            int nation = s.nation() == 0 ? Look.NORTH : s.nation() == 2 ? Look.DESERT : Look.MID;
            int face = Math.floorMod(s.getUUID().hashCode(), 8);
            int rank = Math.max(0, Math.min(3, (s.soldierLevel() - 1) / 2));
            String job = switch (duty) {
                case dev.cld.kingdoms.squad.Soldier.CARAVAN -> "courier";
                case dev.cld.kingdoms.squad.Soldier.SAILOR -> "fisherman";
                case dev.cld.kingdoms.squad.Soldier.RIOT, dev.cld.kingdoms.squad.Soldier.BANDIT, dev.cld.kingdoms.squad.Soldier.HUNTER -> "citizen";
                case dev.cld.kingdoms.squad.Soldier.ENVOY -> "noble";
                default -> kind == dev.cld.kingdoms.squad.Soldier.ARCHER ? "archer" : kind == dev.cld.kingdoms.squad.Soldier.HEALER ? "healer" : "knight";
            };
            if (duty == dev.cld.kingdoms.squad.Soldier.RIOT || duty == dev.cld.kingdoms.squad.Soldier.BANDIT) rank = 0;
            int garb = look >> 21 & 15;
            boolean hurt = (look & 1 << 25) != 0;
            if (duty == dev.cld.kingdoms.squad.Soldier.ENVOY && garb == dev.cld.kingdoms.squad.Soldier.G_RUNNER) job = "courier";
            // хозяин придорожного трактира одет горожанином
            if (garb == dev.cld.kingdoms.squad.Soldier.G_HOST) {
                job = "citizen";
                rank = 0;
            }
            // наёмник и мятежник ходят без цветов державы
            if (merc || rebel) {
                a = 7;
                b = 12;
            }
            String key = "soldier|" + nation + "|" + job + "|" + rank + "|" + face + "|" + a + "|" + b + "|" + duty + "|" + kind + "|" + garb + (merc ? "m" : "") + (hurt ? "h" : "");
            ResourceLocation have = CACHE.get(key);
            if (have != null) return have;
            Look k = Look.of(nation, job, false, rank, false, face + nation * 100L + 50, dye(a), dye(b));
            Look.soldier(k, nation, duty, kind, garb, merc, hurt, dye(a), dye(b), face + nation * 100L + 50);
            Painter p = Painter.paint(k, key.hashCode());
            // у фигуры игрока лист 64x64: берём левую половину листа жителя
            NativeImage img = new NativeImage(64, 64, true);
            for (int y = 0; y < 64; y++) {
                for (int x = 0; x < 64; x++) {
                    int c = p.px[y * Painter.W + x];
                    img.setPixelRGBA(x, y, (c & 0xFF00FF00) | ((c >> 16) & 255) | ((c & 255) << 16));
                }
            }
            ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "skin/s" + Integer.toHexString(key.hashCode()) + "_" + CACHE.size());
            Minecraft.getInstance().getTextureManager().register(rl, new DynamicTexture(img));
            CACHE.put(key, rl);
            if (Boolean.getBoolean("cld.skinlog")) KingdomsMod.LOG.info("Скин воина {}", key);
            return rl;
        } catch (Throwable t) {
            broken = true;
            KingdomsMod.LOG.error("Скины жителей выключены до перезапуска", t);
            return null;
        }
    }

    private static int num(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; }
    }

    // цвет шерсти по номеру красителя
    static int dye(int id) {
        int[] c = {0xE9ECEC, 0xF07613, 0xBD44B3, 0x3AAFD9, 0xF8C627, 0x70B919, 0xED8DAC, 0x3E4447, 0x8E8E86, 0x158991, 0x792AAC, 0x35399D, 0x724728, 0x546D1B, 0xA12722, 0x141519};
        return c[Math.floorMod(id, 16)];
    }

    // детали модели профессии: шляпы, сумки, инструменты, грудь женской модели. Юбка и платье остаются прозрачными.
    private static void extras(Painter s, Look k, CitizenModel<AbstractEntityCitizen> m) throws Exception {
        if (cubesF == null) {
            cubesF = field(ModelPart.class, "cubes");
            childrenF = field(ModelPart.class, "children");
            polygonsF = field(ModelPart.Cube.class, "polygons");
        }
        int base = Painter.shade(k.cloth, 0.8);
        ModelPart[] roots = {m.head, m.hat, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
        String[] names = {"head", "hat", "body", "right_arm", "left_arm", "right_leg", "left_leg"};
        for (int i = 0; i < roots.length; i++) walk(s, k, roots[i], names[i], -1, base, true);
    }

    private static final int[][] BASE = {{0, 0}, {32, 0}, {16, 16}, {16, 32}, {40, 16}, {40, 32}, {32, 48}, {48, 48}, {0, 16}, {0, 32}, {16, 48}, {0, 48}};

    @SuppressWarnings("unchecked")
    private static void walk(Painter s, Look k, ModelPart part, String name, int inherited, int base, boolean root) throws Exception {
        int own = rule(name.toLowerCase(Locale.ROOT), k);
        int color = root ? (name.equals("head") || name.equals("hat") ? hairExtra(k) : base) : own == -1 ? (inherited == -1 ? base : inherited) : own;
        for (ModelPart.Cube cube : (List<ModelPart.Cube>) cubesF.get(part)) {
            Object[] polys = (Object[]) polygonsF.get(cube);
            int[][] rects = new int[polys.length][];
            double[] ny = new double[polys.length];
            int minU = 9999, minV = 9999;
            for (int i = 0; i < polys.length; i++) {
                if (verticesF == null) {
                    verticesF = field(polys[i].getClass(), "vertices");
                    normalF = field(polys[i].getClass(), "normal");
                }
                Object[] vs = (Object[]) verticesF.get(polys[i]);
                float u0 = 9, v0 = 9, u1 = -9, v1 = -9;
                for (Object v : vs) {
                    if (uF == null) {
                        uF = field(v.getClass(), "u");
                        vF = field(v.getClass(), "v");
                    }
                    float u = uF.getFloat(v), w = vF.getFloat(v);
                    u0 = Math.min(u0, u);
                    u1 = Math.max(u1, u);
                    v0 = Math.min(v0, w);
                    v1 = Math.max(v1, w);
                }
                rects[i] = new int[]{Math.round(u0 * Painter.W), Math.round(v0 * Painter.H), Math.round(u1 * Painter.W), Math.round(v1 * Painter.H)};
                ny[i] = ((org.joml.Vector3f) normalF.get(polys[i])).y();
                minU = Math.min(minU, rects[i][0]);
                minV = Math.min(minV, rects[i][1]);
            }
            // основные коробки тела и второго слоя уже нарисованы художником
            boolean basic = false;
            if (root) for (int[] b : BASE) if (Math.abs(b[0] - minU) <= 4 && b[1] == minV) basic = true;
            if (basic) continue;
            for (int i = 0; i < rects.length; i++) {
                int[] r = rects[i];
                if (color == 0) s.clear(r[0], r[1], r[2] - r[0], r[3] - r[1]);
                else s.fill(r[0], r[1], r[2] - r[0], r[3] - r[1], Painter.shade(color, ny[i] < -0.5 ? 1.08 : ny[i] > 0.5 ? 0.8 : 0.94));
            }
        }
        for (Map.Entry<String, ModelPart> c : ((Map<String, ModelPart>) childrenF.get(part)).entrySet()) walk(s, k, c.getValue(), c.getKey(), root ? -1 : color, base, false);
    }

    // лишняя коробка прямо в голове это волосы на затылке
    private static int hairExtra(Look k) {
        return k.female && (k.hairstyle == 2 || k.hairstyle == 4) ? k.hair : 0;
    }

    private static boolean has(String n, String... keys) {
        for (String key : keys) if (n.contains(key)) return true;
        return false;
    }

    // цвет детали по её имени в модели: 0 прозрачно, -1 как у родителя
    private static int rule(String n, Look k) {
        if (has(n, "dress", "skirt", "glasses")) return 0;
        if (n.contains("breast")) return k.apron != 0 ? k.apron : k.tabA != 0 ? k.tabA : k.mail ? Painter.IRON : k.cloth;
        if (has(n, "beard")) return !k.female && k.beard >= 3 ? Painter.shade(k.hair, 0.92) : 0;
        if (has(n, "ponytail", "hair", "braid")) return !k.female || k.hairstyle == 2 || k.hairstyle == 4 || k.hairstyle == 5 ? k.hair : 0;
        if (n.contains("apron")) return k.apron;
        if (has(n, "hat", "cap", "hood", "visor", "horn")) return k.hat != null ? 0 : k.hatPart;
        if (has(n, "bag", "pack", "strap", "satchet", "pouch", "quiver", "basket", "handle")) return k.bagPart;
        if (has(n, "cape", "coat")) return Painter.shade(k.cloth, 0.75);
        if (has(n, "pick", "shovel", "hammer", "saw", "bucket", "arpon", "arrow_head")) return Painter.IRON;
        if (has(n, "torch", "log", "staff", "rod", "pole", "ruler", "umbrella", "post", "peg", "arrow")) return 0x7A5A36;
        if (has(n, "book", "study", "map", "roll", "tissue")) return Painter.LINEN;
        if (has(n, "potion", "crystal")) return 0x8A5AC8;
        if (n.contains("flower")) return 0xD85A78;
        if (n.contains("carrot")) return 0xE08A2A;
        if (has(n, "seed", "straw")) return 0xD8C078;
        if (has(n, "fish", "lure")) return 0x7A9AB0;
        if (n.contains("stone")) return 0x8A8A86;
        if (n.contains("feather")) return 0xECECE6;
        if (has(n, "beak", "plaguemask")) return 0x2E2A2E;
        if (has(n, "symbol", "locket", "ribbon")) return Painter.GOLD;
        if (has(n, "belly", "torso", "arm", "leg", "shoulder")) return k.cloth;
        return -1;
    }

    private static Field field(Class<?> c, String name) throws Exception {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
}
