package dev.cld.kingdoms.war;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.city.Colonies;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Names;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.Random;

// Династии (ответ 60 анкеты механик): у правителя державы дом, супруга и наследник. Правление длится
// reign_days дней с разбросом, потом трон берёт наследник, а отношения с соседями сдвигаются под нрав нового правителя.
// В построенной столице супруга и наследник это настоящие жители с должностями spouse и heir.
public final class Dynasty {
    public static final String SPOUSE = "spouse", HEIR = "heir";

    private Dynasty() {}

    public static String house(Kingdom k) { return Residents.surname(k.nation, k.seed ^ 0x40F5E); }

    // имя правителя по счёту правлений: то же, что ставит Residents.rename
    public static String ruler(Kingdom k, Site cap, int reign) {
        return female(cap, reign) ? Names.person(k.nation, cap.seed + reign * 7919L, true) : Names.ruler(k.nation, cap.seed + reign * 7919L);
    }

    // каждый четвёртый наследник дочь; первый правитель всегда мужчина, как его создаёт Residents.populate
    public static boolean female(Site cap, int reign) { return reign > 0 && Math.floorMod(cap.seed + reign * 31L, 4L) == 0; }

    private static int life(Kingdom k, int gen) {
        return Cfg.REIGN_DAYS.get() + new Random(k.seed + gen * 31L).nextInt(Math.max(1, Cfg.REIGN_DAYS.get() / 2));
    }

    // раз в игровой день
    static void day(MinecraftServer server, Realm realm, long day) {
        if (!Cfg.DYNASTY.get()) return;
        for (Kingdom k : realm.kingdoms) {
            if (k.gone || k.player != null) continue;
            Site cap = realm.site(k.capital);
            if (cap == null || cap.kingdom != k.id) continue;
            if (k.crowned == Long.MIN_VALUE) {
                // первый правитель уже правит какое-то время
                k.crowned = day - new Random(k.seed ^ 77).nextInt(Math.max(1, life(k, 0) / 2));
                realm.setDirty();
                continue;
            }
            if (day - k.crowned < life(k, k.gen)) continue;
            succeed(server, realm, k, cap, day);
        }
    }

    // правитель умер своей смертью: наследник на троне
    public static void succeed(MinecraftServer server, Realm realm, Kingdom k, Site cap, long day) {
        String old = ruler(k, cap, cap.reign);
        dev.cld.kingdoms.city.Graves.bury(server.overworld(), realm, cap, old);
        cap.reign++;
        k.gen++;
        k.crowned = day;
        String next = ruler(k, cap, cap.reign);
        Random rnd = new Random(k.seed + k.gen * 131L);
        // новый правитель по-своему смотрит на соседей
        for (Kingdom o : realm.kingdoms) {
            if (o.id == k.id || o.gone) continue;
            int d = rnd.nextInt(31) - 15;
            int v = Math.max(-100, Math.min(100, k.relations.getOrDefault(o.id, 0) + d));
            k.relations.put(o.id, v);
            o.relations.put(k.id, v);
        }
        realm.flags.put("crown|" + k.id, 1);
        Pacts.onSuccession(server, realm, k, day);
        realm.setDirty();
        Sim.news(server, realm, day, "succession", old, k.name, next, house(k));
        KingdomsMod.LOG.info("{}: правитель {} умер, на троне {} из дома {}", k.name, old, next, house(k));
    }

    // раз в секунду, работа раз в 10 секунд: семья правителя в построенной столице
    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.DYNASTY.get() || server.getTickCount() % 200 != 87) return;
        ServerLevel level = server.overworld();
        for (Kingdom k : realm.kingdoms) {
            if (k.gone || k.player != null) continue;
            Site cap = realm.site(k.capital);
            if (cap == null || cap.kingdom != k.id || cap.colonyId < 0 || cap.state == Site.PLAN || !cap.populated) continue;
            if (!dev.cld.kingdoms.world.Chunks.ready(level, cap.x >> 4, cap.z >> 4)) continue;
            IColony colony = Colonies.byId(level, cap.colonyId);
            if (colony == null) continue;
            var cm = colony.getCitizenManager();
            boolean changed = false;
            if (realm.flags.remove("crown|" + k.id) != null) {
                // прежний правитель похоронен, наследник занимает его место
                Integer was = cap.roles.get(Residents.RULER), heir = cap.roles.get(HEIR);
                ICitizenData h = heir == null ? null : cm.getCivilian(heir);
                if (h != null) {
                    ICitizenData dead = was == null ? null : cm.getCivilian(was);
                    if (dead != null) {
                        dead.getEntity().ifPresent(e -> e.discard());
                        cm.removeCivilian(dead);
                    }
                    cap.roles.remove(HEIR);
                    cap.roles.put(Residents.RULER, h.getId());
                    // вдова прежнего правителя уходит со двора, у нового своя семья
                    Integer widow = cap.roles.remove(SPOUSE);
                    ICitizenData w = widow == null ? null : cm.getCivilian(widow);
                    if (w != null) {
                        String plain = w.getName().replaceAll("\u00a7.", "");
                        for (String t : dev.cld.kingdoms.talk.Lore.allTitles()) if (plain.startsWith(t + " ")) plain = plain.substring(t.length() + 1);
                        w.setName(plain);
                        final String shown = plain;
                        w.getEntity().ifPresent(e -> e.setCustomName(net.minecraft.network.chat.Component.literal(shown)));
                    }
                }
                changed = true;
            }
            for (String role : new String[]{SPOUSE, HEIR}) {
                Integer id = cap.roles.get(role);
                if (id != null && cm.getCivilian(id) != null) continue;
                ICitizenData pick = null;
                for (ICitizenData c : cm.getCitizens()) {
                    if (Residents.roleOf(cap, c.getId()) != null || c.getJob() != null && c.getJob().isGuard()) continue;
                    // наследник лучше из детей, супруга из взрослых
                    if (pick == null || role.equals(HEIR) == c.isChild() && role.equals(HEIR) != pick.isChild()) pick = c;
                }
                if (pick == null) continue;
                if (pick.getJob() != null) pick.setJob(null);
                // пол наследника задан заранее, чтобы весть о смене правителя и имя над головой совпали
                boolean fem = role.equals(HEIR) ? female(cap, cap.reign + 1) : !female(cap, cap.reign);
                if (pick.isFemale() != fem) pick.setGenderAndGenerateName(fem);
                String first = role.equals(HEIR) ? ruler(k, cap, cap.reign + 1) : Names.person(k.nation, cap.seed + cap.reign * 613L + 5, fem);
                pick.setName(first + " " + house(k));
                cap.roles.put(role, pick.getId());
                changed = true;
            }
            if (changed) {
                Residents.rename(realm, cap, colony);
                realm.setDirty();
            }
        }
    }

    // строка о правящем доме для разговора о месте
    public static String line(Realm realm, Kingdom k, boolean en) {
        Site cap = realm.site(k.capital);
        if (cap == null || k.player != null || k.gone || !Cfg.DYNASTY.get()) return "";
        long years = k.crowned == Long.MIN_VALUE ? 0 : Math.max(0, realm.simDay - k.crowned);
        return en ? " The throne is held by " + ruler(k, cap, cap.reign) + " of house " + house(k) + ", ruler number " + (k.gen + 1) + " of the line, for " + years + " days now. The heir is " + ruler(k, cap, cap.reign + 1) + "."
                : " На троне " + ruler(k, cap, cap.reign) + " из дома " + house(k) + ", " + (k.gen + 1) + "-й правитель рода, правит уже " + years + " дн. Наследник: " + ruler(k, cap, cap.reign + 1) + ".";
    }
}
