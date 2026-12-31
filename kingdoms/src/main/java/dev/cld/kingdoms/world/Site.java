package dev.cld.kingdoms.world;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

// Одно поселение. До подхода игрока это только эта запись: место, вид, сид. Колония и блоки появляются потом.
public final class Site {
    public static final int PLAN = 0, FOUNDED = 1, BUILT = 2;

    public int id;
    public int kingdom;
    public SiteType type;
    public int x, z;
    // высота центра, 0 пока неизвестна
    public int y;
    public int radius;
    // земля поселения: застройка с небольшим запасом. 0, пока раскладка не посчитана
    public int land;
    // форма поселения (city/Shape), -1 пока не выбрана
    public int shape = -1;
    // номер своего контура: 0 общий контур старых версий, от 1 неповторимый (city/Shape.unique)
    public int form;
    // подпись контура для сверки с другими поселениями, null пока форма не выбрана
    public byte[] sig;
    public long seed;
    public String name = "";
    // город, которому подчинена деревня или замок, -1 у столицы и городов
    public int parent = -1;
    // 0 нет порта, иначе сторона света 1-4 (юг, запад, север, восток), где вода
    public int port;
    public int state = PLAN;
    // недовольство жителей 0..100: при 100 бунт, податей нет
    public int unrest;
    public int colonyId = -1;
    // игровой день основания и последнего роста
    public long foundedDay = -1, grownDay = -1;
    // сколько построек уже улучшено ростом
    public int growth;
    // игрок уже видел надпись о первом входе
    public boolean discovered;
    // сколько чанков застройки уже обработано и сколько участков поставлено
    public int stamp, lot;
    // поколение раскладки: 0 старые поселения, 1 столица с замком короля. Начатое поселение своё поколение не меняет
    public int rev;
    // ступень роста: посад новой столицы. growing: рост ещё строится, growStamp: сколько его чанков обработано
    public int grow, growStamp;
    // с какой ступени роста участки выбираются по рельефу, 0 значит ни с какой (старый посад раскладку не меняет)
    public int growFlat;
    // участки, которые стройка бросила: склон, обрыв
    public final java.util.Set<Integer> skip = new java.util.concurrent.ConcurrentSkipListSet<>();
    // сколько блоков сверх radius можно занять ростом (соседей там нет)
    public int room;
    public boolean growing;
    // жители созданы
    public boolean populated;
    // жители с должностями: номер жителя в колонии по ключу должности
    public final java.util.Map<String, Integer> roles = new java.util.LinkedHashMap<>();
    // правитель и его имя, чтобы новый правитель получил новое
    public int reign;
    // высота пола камеры на площади, пока камеры нет стоит NO_CELL
    public static final int NO_CELL = -9999;
    public int cellY = NO_CELL;

    public BlockPos center() { return new BlockPos(x, y, z); }

    public double dist(double px, double pz) {
        double dx = px - x, dz = pz - z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("id", id);
        t.putInt("kingdom", kingdom);
        t.putString("type", type.key);
        t.putInt("x", x);
        t.putInt("y", y);
        t.putInt("z", z);
        t.putInt("radius", radius);
        t.putInt("land", land);
        t.putInt("shape", shape + 1);
        t.putInt("form", form);
        if (sig != null) t.putByteArray("sig", sig);
        t.putLong("seed", seed);
        t.putString("name", name);
        t.putInt("parent", parent);
        t.putInt("port", port);
        t.putInt("state", state);
        t.putInt("unrest", unrest);
        t.putInt("colony", colonyId);
        t.putLong("founded", foundedDay);
        t.putLong("grown", grownDay);
        t.putInt("growth", growth);
        t.putBoolean("discovered", discovered);
        t.putInt("stamp", stamp);
        t.putInt("lot", lot);
        t.putInt("rev", rev);
        t.putInt("grow", grow);
        t.putInt("grow_flat", growFlat);
        if (!skip.isEmpty()) t.putIntArray("skip_lots", skip.stream().mapToInt(Integer::intValue).toArray());
        t.putInt("room", room);
        t.putInt("grow_stamp", growStamp);
        t.putBoolean("growing", growing);
        t.putBoolean("populated", populated);
        t.putInt("reign", reign);
        t.putInt("cell_y", cellY);
        CompoundTag r = new CompoundTag();
        for (var e : roles.entrySet()) r.putInt(e.getKey(), e.getValue());
        t.put("roles", r);
        return t;
    }

    public static Site load(CompoundTag t) {
        Site s = new Site();
        s.id = t.getInt("id");
        s.kingdom = t.getInt("kingdom");
        String k = t.getString("type");
        s.type = SiteType.CITY;
        for (SiteType st : SiteType.values()) if (st.key.equals(k)) s.type = st;
        s.x = t.getInt("x");
        s.y = t.getInt("y");
        s.z = t.getInt("z");
        s.radius = t.getInt("radius");
        s.land = t.getInt("land");
        s.shape = t.getInt("shape") - 1;
        s.form = t.getInt("form");
        if (t.contains("sig")) s.sig = t.getByteArray("sig");
        s.seed = t.getLong("seed");
        s.name = t.getString("name");
        s.parent = t.getInt("parent");
        s.port = t.getInt("port");
        s.state = t.getInt("state");
        s.unrest = t.getInt("unrest");
        s.colonyId = t.getInt("colony");
        s.foundedDay = t.getLong("founded");
        s.grownDay = t.getLong("grown");
        s.growth = t.getInt("growth");
        s.discovered = t.getBoolean("discovered");
        s.stamp = t.getInt("stamp");
        s.lot = t.getInt("lot");
        s.rev = t.getInt("rev");
        s.grow = t.getInt("grow");
        s.growFlat = t.getInt("grow_flat");
        for (int i : t.getIntArray("skip_lots")) s.skip.add(i);
        s.room = t.getInt("room");
        s.growStamp = t.getInt("grow_stamp");
        s.growing = t.getBoolean("growing");
        s.populated = t.getBoolean("populated");
        s.reign = t.getInt("reign");
        s.cellY = t.contains("cell_y") ? t.getInt("cell_y") : NO_CELL;
        CompoundTag r = t.getCompound("roles");
        for (String role : r.getAllKeys()) s.roles.put(role, r.getInt(role));
        return s;
    }

    // радиус земли поселения: по ней идут закон, надписи входа, граница на карте и территория колонии.
    // radius остаётся запасом места при составлении плана мира
    public int land() {
        if (land > 0) return Math.min(land, radius + room);
        return estLand();
    }

    // оценка земли до расчёта раскладки: по ней в плане мира проложены концы дорог
    public int estLand() {
        return Math.min(radius, (int) Math.round(radius * type.core * dev.cld.kingdoms.Cfg.SCALE.get()) + 60);
    }
}
