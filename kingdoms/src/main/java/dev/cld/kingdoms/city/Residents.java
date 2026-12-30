package dev.cld.kingdoms.city;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.talk.Lore;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Names;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// Жители поселения: создание при постройке, должности (правитель, советники, капитан стражи, главы гильдий, староста).
public final class Residents {
    private Residents() {}

    public static final String RULER = "ruler", CAPTAIN = "captain", CRAFT = "guild_craft", TRADE = "guild_trade", ADVISOR = "advisor", PRIEST = "priest", JESTER = "jester", BARD = "bard", BEGGAR = "beggar", THIEF = "thief", INNKEEPER = "innkeeper";

    public static void populate(ServerLevel level, Realm realm, Site site, IColony colony, CityPlan plan) {
        Kingdom k = realm.kingdomOf(site);
        var cm = colony.getCitizenManager();
        IBuilding hall = colony.getServerBuildingManager().getTownHall();
        BlockPos at = hall != null ? hall.getPosition() : site.center();
        Random rnd = new Random(site.seed ^ 0x5151);
        int have = cm.getCitizens().size();
        int want = Math.max(plan.population, 4);
        cm.setMaxCitizens(Math.max(cm.getMaxCitizens(), want));
        for (int i = have; i < want; i++) {
            ICitizenData c = cm.createAndRegisterCivilianData();
            boolean female = i == 0 ? false : rnd.nextBoolean();
            c.setGenderAndGenerateName(female);
            c.setName(Names.person(k.nation, site.seed + i * 31L, female) + " " + surname(k.nation, site.seed + i * 17L));
        }
        List<ICitizenData> all = new ArrayList<>(cm.getCitizens());
        // правитель и советники работу не берут
        List<ICitizenData> free = new ArrayList<>();
        int nobles = site.type == SiteType.CAPITAL ? 4 : site.type == SiteType.CITY ? 3 : site.type == SiteType.CASTLE ? 2 : 1;
        for (int i = 0; i < all.size(); i++) {
            ICitizenData c = all.get(i);
            if (i < nobles) {
                String role = i == 0 ? RULER : ADVISOR + i;
                site.roles.put(role, c.getId());
            } else if (c.getJob() == null) {
                free.add(c);
            }
        }
        int hired = Colonies.hire(colony, free);
        assignRoles(site, colony);
        rename(realm, site, colony);
        // в мир выходят только те, чья сейчас смена, остальные появятся в свою
        int spawned = 0;
        long day = level.getDayTime() / 24000L;
        boolean watches = Watches.enabled(colony);
        for (ICitizenData c : cm.getCitizens()) {
            if (watches && !Watches.onShift(site, c, day)) {
                Watches.sendAway(colony, c, at);
                continue;
            }
            cm.spawnOrCreateCivilian(c, level, List.of(at), true);
            spawned++;
        }
        KingdomsMod.LOG.info("{}: жителей {}, с работой {}, в мире сейчас {}", site.name, cm.getCitizens().size(), hired, spawned);
    }

    // новые жители после роста поселения: добираем до want, работу и смену получают как все
    public static void settle(ServerLevel level, Realm realm, Site site, IColony colony, int want) {
        Kingdom k = realm.kingdomOf(site);
        var cm = colony.getCitizenManager();
        IBuilding hall = colony.getServerBuildingManager().getTownHall();
        BlockPos at = hall != null ? hall.getPosition() : site.center();
        int have = cm.getCitizens().size();
        cm.setMaxCitizens(Math.max(cm.getMaxCitizens(), want));
        Random rnd = new Random(site.seed ^ (0x7171L + site.grow));
        List<ICitizenData> fresh = new ArrayList<>();
        for (int i = have; i < want; i++) {
            ICitizenData c = cm.createAndRegisterCivilianData();
            boolean female = rnd.nextBoolean();
            c.setGenderAndGenerateName(female);
            c.setName(Names.person(k.nation, site.seed + i * 31L + site.grow * 977L, female) + " " + surname(k.nation, site.seed + i * 17L + site.grow * 131L));
            fresh.add(c);
        }
        List<ICitizenData> free = new ArrayList<>();
        for (ICitizenData c : cm.getCitizens()) if (c.getJob() == null && roleOf(site, c.getId()) == null) free.add(c);
        int hired = Colonies.hire(colony, free);
        long day = level.getDayTime() / 24000L;
        boolean watches = Watches.enabled(colony);
        for (ICitizenData c : fresh) {
            if (watches && !Watches.onShift(site, c, day)) {
                Watches.sendAway(colony, c, at);
                continue;
            }
            cm.spawnOrCreateCivilian(c, level, List.of(at), true);
        }
        KingdomsMod.LOG.info("{}: рост, новых жителей {}, получили работу {}, всего {}", site.name, fresh.size(), hired, cm.getCitizens().size());
    }

    public static String surname(Nation n, long seed) {
        return Names.place(n, seed).replaceAll("(гард|хейм|бург|форд|абад)$", "");
    }

    // капитан стражи это стражник, главы гильдий это кузнец и кладовщик, если такие есть
    public static void assignRoles(Site site, IColony colony) {
        for (ICitizenData c : colony.getCitizenManager().getCitizens()) {
            if (c.getJob() == null) continue;
            String job = c.getJob().getJobRegistryEntry().getKey().getPath();
            if (c.getJob().isGuard() && !alive(site, colony, CAPTAIN)) site.roles.put(CAPTAIN, c.getId());
            else if ((job.contains("blacksmith") || job.contains("stonemason") || job.contains("sawmill")) && !alive(site, colony, CRAFT)) site.roles.put(CRAFT, c.getId());
            else if ((job.contains("healer") || job.contains("undertaker") || job.contains("enchanter") || job.contains("alchemist") || job.contains("druid")) && !alive(site, colony, PRIEST)) site.roles.put(PRIEST, c.getId());
            else if ((job.contains("deliveryman") || job.contains("cook") || job.contains("baker")) && !alive(site, colony, TRADE)) site.roles.put(TRADE, c.getId());
        }
        // в городах и столицах нищий у всех на виду и карманник, которого с виду не отличить
        if (site.type == SiteType.CAPITAL || site.type == SiteType.CITY) {
            for (String role : new String[]{BEGGAR, THIEF}) {
                if (alive(site, colony, role)) continue;
                for (ICitizenData c : colony.getCitizenManager().getCitizens()) {
                    if (c.isChild() || site.roles.containsValue(c.getId()) || (c.getJob() != null && c.getJob().isGuard())) continue;
                    site.roles.put(role, c.getId());
                    break;
                }
            }
        }
        // трактирщик в городах и столицах: взрослый без должности
        if ((site.type == SiteType.CAPITAL || site.type == SiteType.CITY) && !alive(site, colony, INNKEEPER)) {
            for (ICitizenData c : colony.getCitizenManager().getCitizens()) {
                if (c.isChild() || site.roles.containsValue(c.getId()) || (c.getJob() != null && c.getJob().isGuard())) continue;
                site.roles.put(INNKEEPER, c.getId());
                break;
            }
        }
        // при дворе столицы шут и бард (ответ 76): двое взрослых без должности, работу они не бросают
        if (site.type == SiteType.CAPITAL) {
            for (String role : new String[]{JESTER, BARD}) {
                if (alive(site, colony, role)) continue;
                for (ICitizenData c : colony.getCitizenManager().getCitizens()) {
                    if (c.isChild() || site.roles.containsValue(c.getId()) || (c.getJob() != null && c.getJob().isGuard())) continue;
                    site.roles.put(role, c.getId());
                    break;
                }
            }
        }
    }

    private static boolean alive(Site site, IColony colony, String role) {
        Integer id = site.roles.get(role);
        return id != null && colony.getCitizenManager().getCivilian(id) != null;
    }

    public static String roleOf(Site site, int citizenId) {
        for (var e : site.roles.entrySet()) if (e.getValue() == citizenId) return e.getKey();
        return null;
    }

    // должность пишется перед именем
    public static void rename(Realm realm, Site site, IColony colony) {
        Kingdom k = realm.kingdomOf(site);
        // жители, которых MineColonies добавила сама, приходят с именем латиницей: даём имя народа
        for (ICitizenData c : colony.getCitizenManager().getCitizens()) {
            if (!c.getName().replaceAll("\u00a7.", "").matches(".*[A-Za-z].*")) continue;
            c.setName(Names.person(k.nation, site.seed + c.getId() * 31L + 5L, c.isFemale()) + " " + surname(k.nation, site.seed + c.getId() * 17L + 3L));
            final String plain = c.getName();
            c.getEntity().ifPresent(en -> en.setCustomName(net.minecraft.network.chat.Component.literal(plain)));
        }
        for (var e : site.roles.entrySet()) {
            ICitizenData c = colony.getCitizenManager().getCivilian(e.getValue());
            // нищему и карманнику титул не положен
            if (c == null || e.getKey().equals(BEGGAR) || e.getKey().equals(THIEF)) continue;
            String title = Lore.title(k.nation, site.type, e.getKey(), c.isFemale());
            // прежние цвет и корону снимаем, чтобы не копились при повторном вызове
            String name = c.getName().replaceAll("\u00a7.", "").replace("\u265b ", "");
            if (e.getKey().equals(RULER)) {
                name = c.isFemale() ? Names.person(k.nation, site.seed + site.reign * 7919L, true) : Names.ruler(k.nation, site.seed + site.reign * 7919L);
            } else {
                for (String t : Lore.allTitles()) if (name.startsWith(t + " ")) name = name.substring(t.length() + 1);
            }
            if (!name.startsWith(title + " ")) name = title + " " + name;
            // правителя видно сразу: золотое имя с короной, у прочих должностных лиц жёлтое
            boolean ruler = e.getKey().equals(RULER);
            c.setName((ruler ? "\u00a76\u265b " : "\u00a7e") + name + "\u00a7r");
            // житель уже в мире: имя над головой меняем сразу, само оно обновится только при новом появлении
            final String shown = c.getName();
            c.getEntity().ifPresent(en -> en.setCustomName(net.minecraft.network.chat.Component.literal(shown)));
        }
    }

    // если кто-то с должностью погиб, на его место встаёт другой
    public static void refill(Realm realm, Site site, IColony colony) {
        boolean changed = false;
        List<ICitizenData> all = colony.getCitizenManager().getCitizens();
        if (all.isEmpty()) return;
        // пойманного карманника пять дней никто не сменяет
        boolean gone = realm.flags.getOrDefault("thiefgone|" + site.id, 0) > realm.simDay;
        // столицы, построенные до появления шута и барда, получают их при первой проверке
        if (site.type == SiteType.CAPITAL && (!site.roles.containsKey(JESTER) || !site.roles.containsKey(BARD))) changed = true;
        if ((site.type == SiteType.CAPITAL || site.type == SiteType.CITY) && (!site.roles.containsKey(BEGGAR) || !site.roles.containsKey(INNKEEPER) || (!site.roles.containsKey(THIEF) && !gone))) changed = true;
        for (String role : new ArrayList<>(site.roles.keySet())) {
            if (alive(site, colony, role)) continue;
            site.roles.remove(role);
            changed = true;
            if (colony.getWorld() instanceof net.minecraft.server.level.ServerLevel sl) Graves.died(sl, realm, site, role);
            if (role.equals(RULER) || role.startsWith(ADVISOR)) {
                // наследник: советник становится правителем, иначе любой взрослый без должности
                ICitizenData heir = null;
                if (role.equals(RULER) && site.roles.containsKey("heir")) {
                    // правителя убили: трон берёт наследник дома
                    heir = colony.getCitizenManager().getCivilian(site.roles.remove("heir"));
                    site.reign++;
                } else if (role.equals(RULER)) {
                    for (String r : new ArrayList<>(site.roles.keySet())) {
                        if (r.startsWith(ADVISOR)) {
                            heir = colony.getCitizenManager().getCivilian(site.roles.remove(r));
                            break;
                        }
                    }
                    site.reign++;
                }
                if (heir == null) {
                    for (ICitizenData c : all) {
                        if (!c.isChild() && roleOf(site, c.getId()) == null && (c.getJob() == null || !c.getJob().isGuard())) {
                            heir = c;
                            break;
                        }
                    }
                }
                if (heir != null) site.roles.put(role, heir.getId());
            }
        }
        if (changed) {
            assignRoles(site, colony);
            if (gone) site.roles.remove(THIEF);
            rename(realm, site, colony);
            realm.setDirty();
        }
    }
}
