package dev.cld.kingdomstest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.cld.kingdoms.city.Colonies;
import dev.cld.kingdoms.talk.Talk;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.lang.reflect.Field;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

// Игрок-бот для сервера в облаке: колония MineColonies живёт только рядом с игроком, а клиента там нет.
// Команды /kdbot: join, tp, leave, mspt, hit, steal, talk, kill, give. Строки ответа начинаются с KDBOT.
@Mod("cld_kingdomstest")
public final class Bot {
    private static ServerPlayer bot;
    private static EmbeddedChannel channel;
    private static long worst, sum;
    private static int ticks;
    private static long tickStart;
    private static String trace = "";

    public Bot() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(literal("kdbot")
                .then(literal("join").then(argument("x", IntegerArgumentType.integer()).then(argument("z", IntegerArgumentType.integer()).executes(Bot::join))))
                .then(literal("tp").then(argument("x", IntegerArgumentType.integer()).then(argument("z", IntegerArgumentType.integer()).executes(Bot::tp))))
                .then(literal("leave").executes(Bot::leave))
                .then(literal("mspt").executes(Bot::mspt))
                .then(literal("hit").executes(Bot::hit))
                .then(literal("kill").executes(Bot::kill))
                .then(literal("steal").executes(Bot::steal))
                .then(literal("use").then(argument("n", IntegerArgumentType.integer(0)).then(argument("role", IntegerArgumentType.integer(0)).executes(Bot::use))))
                .then(literal("give").then(argument("n", IntegerArgumentType.integer(1)).executes(Bot::give)))
                .then(literal("ask").then(argument("who", StringArgumentType.word()).then(argument("topic", StringArgumentType.greedyString()).executes(Bot::ask))))
                .then(literal("talk").then(argument("topic", StringArgumentType.greedyString()).executes(Bot::talk)))));
        // кто отменяет клик по блоку: смотрим отмену на каждом приоритете
        for (net.neoforged.bus.api.EventPriority pr : net.neoforged.bus.api.EventPriority.values()) {
            NeoForge.EVENT_BUS.addListener(pr, true, (net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) -> {
                if (e.getEntity() == bot) trace += " " + pr + "=" + e.isCanceled();
            });
        }
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre e) -> tickStart = System.nanoTime());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            long dt = System.nanoTime() - tickStart;
            worst = Math.max(worst, dt);
            sum += dt;
            ticks++;
            // пакеты боту никто не читает: чистим, чтобы не копились в памяти
            if (channel != null) channel.releaseOutbound();
            // настоящего игрока тикает его соединение, бота тикаем сами: без этого MineColonies не видит его в колонии
            if (bot != null && !bot.isRemoved()) {
                // клиент не подтверждает телепорт, поэтому чанки вокруг бота двигаем сами
                bot.connection.resetPosition();
                bot.serverLevel().getChunkSource().move(bot);
                bot.doTick();
            }
        });
    }

    private static int say(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendSuccess(() -> Component.literal("KDBOT " + text), false);
        return 1;
    }

    private static int join(CommandContext<CommandSourceStack> c) {
        MinecraftServer server = c.getSource().getServer();
        if (bot != null) return say(c, "already joined");
        ServerLevel level = server.overworld();
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes("kdbot".getBytes()), "kdbot");
        ServerPlayer p = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        Connection conn = new Connection(PacketFlow.SERVERBOUND);
        try {
            Field f = Connection.class.getDeclaredField("channel");
            f.setAccessible(true);
            channel = new EmbeddedChannel();
            f.set(conn, channel);
        } catch (ReflectiveOperationException e) {
            return say(c, "no channel field: " + e);
        }
        server.getPlayerList().placeNewPlayer(conn, p, new CommonListenerCookie(profile, 0, p.clientInformation(), false, ConnectionType.OTHER));
        // бот мог сохраниться мёртвым с прошлого запуска
        if (p.isDeadOrDying()) {
            p = server.getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
            p.connection.player = p;
        }
        p.setGameMode(GameType.SURVIVAL);
        p.setInvulnerable(true);
        bot = p;
        return tp(c);
    }

    private static int tp(CommandContext<CommandSourceStack> c) {
        if (bot == null) return say(c, "no bot");
        ServerLevel level = c.getSource().getServer().overworld();
        int x = IntegerArgumentType.getInteger(c, "x"), z = IntegerArgumentType.getInteger(c, "z");
        level.getChunk(x >> 4, z >> 4);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1;
        bot.teleportTo(level, x + 0.5, y, z + 0.5, 0f, 0f);
        bot.absMoveTo(x + 0.5, y, z + 0.5, 0f, 0f);
        return say(c, "at " + x + " " + y + " " + z);
    }

    private static int leave(CommandContext<CommandSourceStack> c) {
        if (bot == null) return say(c, "no bot");
        c.getSource().getServer().getPlayerList().remove(bot);
        bot = null;
        return say(c, "left");
    }

    // среднее и худшее время тика с прошлого вызова, число сущностей и жителей в мире
    private static int mspt(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getServer().overworld();
        int ents = 0, citizens = 0;
        for (Entity e : level.getAllEntities()) {
            ents++;
            if (e instanceof AbstractEntityCitizen) citizens++;
        }
        String out = String.format("mspt avg=%.2f worst=%.1f ticks=%d entities=%d citizens=%d chunks=%d", ticks == 0 ? 0 : sum / 1e6 / ticks, worst / 1e6, ticks, ents, citizens,
                level.getChunkSource().getLoadedChunksCount());
        worst = sum = 0;
        ticks = 0;
        return say(c, out);
    }

    private static AbstractEntityCitizen nearest() {
        List<AbstractEntityCitizen> list = bot.serverLevel().getEntitiesOfClass(AbstractEntityCitizen.class, new AABB(bot.blockPosition()).inflate(96));
        return list.stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(bot))).orElse(null);
    }

    private static int hit(CommandContext<CommandSourceStack> c) {
        if (bot == null) return say(c, "no bot");
        AbstractEntityCitizen e = nearest();
        if (e == null) return say(c, "no citizen near");
        bot.absMoveTo(e.getX(), e.getY(), e.getZ(), 0f, 0f);
        float before = e.getHealth();
        bot.attack(e);
        return say(c, "hit " + e.getName().getString() + " hp " + before + " to " + e.getHealth());
    }

    private static int kill(CommandContext<CommandSourceStack> c) {
        if (bot == null) return say(c, "no bot");
        bot.setInvulnerable(false);
        if (bot.isAlive()) bot.die(bot.damageSources().genericKill());
        ServerPlayer fresh = c.getSource().getServer().getPlayerList().respawn(bot, false, Entity.RemovalReason.KILLED);
        bot = fresh;
        // у настоящего игрока это делает обработчик пакета возрождения
        bot.connection.player = bot;
        Vec3 p = bot.position();
        return say(c, "respawned at " + (int) p.x + " " + (int) p.y + " " + (int) p.z);
    }

    // правый клик по ближайшему бойцу мода с n изумрудами в руке; role выбирает посла шатра, 0 любой
    private static int use(CommandContext<CommandSourceStack> c) {
        if (bot == null) return say(c, "no bot");
        int n = IntegerArgumentType.getInteger(c, "n"), role = IntegerArgumentType.getInteger(c, "role");
        dev.cld.kingdoms.squad.Soldier best = null;
        for (dev.cld.kingdoms.squad.Soldier s : bot.serverLevel().getEntitiesOfClass(dev.cld.kingdoms.squad.Soldier.class, bot.getBoundingBox().inflate(24))) {
            if (role > 0 && s.getPersistentData().getInt("cld_ktruce_role") != role) continue;
            if (best == null || s.distanceToSqr(bot) < best.distanceToSqr(bot)) best = s;
        }
        if (best == null) return say(c, "no soldier near");
        bot.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, n > 0 ? new ItemStack(Items.EMERALD, n) : ItemStack.EMPTY);
        Object r = bot.interactOn(best, net.minecraft.world.InteractionHand.MAIN_HAND);
        return say(c, "use " + best.getName().getString() + " " + r + " left " + bot.getMainHandItem().getCount());
    }

    private static int give(CommandContext<CommandSourceStack> c) {
        if (bot == null) return say(c, "no bot");
        bot.getInventory().add(new ItemStack(Items.EMERALD, IntegerArgumentType.getInteger(c, "n")));
        return say(c, "emeralds given");
    }

    // открывает ближайший сундук постройки города, кладёт туда предметы от имени города и забирает их
    private static int steal(CommandContext<CommandSourceStack> c) {
        if (bot == null) return say(c, "no bot");
        ServerLevel level = bot.serverLevel();
        Realm realm = Realm.get(level);
        Site site = realm.at(bot.getX(), bot.getZ());
        if (site == null || site.colonyId < 0) return say(c, "not in a city");
        IColony colony = Colonies.byId(level, site.colonyId);
        BlockPos best = null;
        for (IBuilding b : colony.getServerBuildingManager().getBuildings().values()) {
            for (BlockPos pos : b.getContainers()) {
                if (pos.equals(b.getPosition())) continue;
                if (level.getBlockEntity(pos) == null) continue;
                if (best == null || pos.distSqr(bot.blockPosition()) < best.distSqr(bot.blockPosition())) best = pos;
            }
        }
        if (best == null) return say(c, "no container");
        var cap = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, best, null);
        if (cap != null) net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(cap, new ItemStack(Items.BREAD, 5), false);
        bot.absMoveTo(best.getX() + 0.5, best.getY() + 1, best.getZ() + 1.5, 0f, 0f);
        var res = bot.gameMode.useItemOn(bot, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(best), Direction.UP, best, false));
        // сам клик по блоку от пакета клиента идёт через событие, зовём его так же
        var ev = net.neoforged.neoforge.common.CommonHooks.onRightClickBlock(bot, InteractionHand.MAIN_HAND, best, new BlockHitResult(Vec3.atCenterOf(best), Direction.UP, best, false));
        res = bot.gameMode.useItemOn(bot, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(best), Direction.UP, best, false));
        if (bot.containerMenu == bot.inventoryMenu) return say(c, "container did not open at " + best + " result " + res + " canceled " + ev.isCanceled() + " huts " + colony.getPermissions().hasPermission(bot, com.minecolonies.api.colony.permissions.Action.ACCESS_HUTS) + " open " + colony.getPermissions().hasPermission(bot, com.minecolonies.api.colony.permissions.Action.OPEN_CONTAINER) + " click " + colony.getPermissions().hasPermission(bot, com.minecolonies.api.colony.permissions.Action.RIGHTCLICK_BLOCK) + " rank " + colony.getPermissions().getRank(bot).getName() + " at " + com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByPosFromWorld(level, best) + " block " + level.getBlockState(best));
        int taken = 0;
        for (Slot s : bot.containerMenu.slots) {
            if (s.container == bot.getInventory() || !s.hasItem()) continue;
            taken += s.getItem().getCount();
            bot.containerMenu.clicked(s.index, 0, ClickType.QUICK_MOVE, bot);
            break;
        }
        bot.closeContainer();
        return say(c, "took " + taken + " from " + best);
    }

    // текст как на клиенте не собрать (языка на сервере нет): ключ и аргументы подряд
    private static String flat(Component t) {
        StringBuilder sb = new StringBuilder();
        if (t.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc) {
            sb.append(tc.getKey().replace("cld_kingdoms.", ""));
            if (tc.getArgs().length > 0) {
                sb.append('[');
                for (int i = 0; i < tc.getArgs().length; i++) {
                    Object a = tc.getArgs()[i];
                    sb.append(i > 0 ? ", " : "").append(a instanceof Component ac ? flat(ac) : String.valueOf(a));
                }
                sb.append(']');
            }
        } else if (t.getContents() instanceof net.minecraft.network.chat.contents.PlainTextContents pc) sb.append(pc.text());
        for (Component sib : t.getSiblings()) sb.append(flat(sib));
        return sb.toString();
    }

    private static AbstractEntityCitizen last;

    // who: роль (ruler, advisor, captain, priest), none (житель без роли), any, same (тот же, что в прошлый раз), n<число> (по порядку среди жителей без роли)
    private static int ask(CommandContext<CommandSourceStack> c) {
        if (bot == null) return say(c, "no bot");
        String who = StringArgumentType.getString(c, "who");
        Realm realm = Realm.get(bot.serverLevel());
        Site site = realm.at(bot.getX(), bot.getZ());
        if (site == null) return say(c, "no site here");
        AbstractEntityCitizen pick = who.equals("same") ? last : null;
        int skip = who.startsWith("n") && who.length() > 1 && Character.isDigit(who.charAt(1)) ? Integer.parseInt(who.substring(1)) : -1;
        if (pick == null) {
            List<AbstractEntityCitizen> list = bot.serverLevel().getEntitiesOfClass(AbstractEntityCitizen.class, new AABB(bot.blockPosition()).inflate(250));
            list.sort(Comparator.comparingInt(Entity::getId));
            for (AbstractEntityCitizen e : list) {
                if (e.getCitizenData() == null || e.getCitizenData().isChild()) continue;
                String role = dev.cld.kingdoms.city.Residents.roleOf(site, e.getCitizenData().getId());
                boolean ok = who.equals("any") || (role == null ? who.equals("none") || skip >= 0 : role.startsWith(who));
                if (!ok) continue;
                if (skip > 0 && role == null) {
                    skip--;
                    continue;
                }
                pick = e;
                break;
            }
        }
        if (pick == null) return say(c, "nobody for " + who);
        last = pick;
        bot.absMoveTo(pick.getX(), pick.getY(), pick.getZ(), 0f, 0f);
        Talk.LAST = null;
        Talk.LAST_TOPICS = List.of();
        try {
            Talk.ask(bot, pick.getId(), StringArgumentType.getString(c, "topic"));
        } catch (RuntimeException e) {
            e.printStackTrace();
            return say(c, "ask FAILED " + e);
        }
        return say(c, "ask " + pick.getName().getString() + " id " + pick.getCitizenData().getId() + " role " + dev.cld.kingdoms.city.Residents.roleOf(site, pick.getCitizenData().getId())
                + ": " + (Talk.LAST == null ? "no answer" : flat(Talk.LAST)) + " TOPICS " + Talk.LAST_TOPICS);
    }

    private static int talk(CommandContext<CommandSourceStack> c) {
        if (bot == null) return say(c, "no bot");
        AbstractEntityCitizen e = nearest();
        if (e == null) return say(c, "no citizen near");
        bot.absMoveTo(e.getX(), e.getY(), e.getZ(), 0f, 0f);
        Talk.LAST = null;
        Talk.ask(bot, e.getId(), StringArgumentType.getString(c, "topic"));
        return say(c, "talk " + e.getName().getString() + ": " + (Talk.LAST == null ? "no answer" : Talk.LAST.getString()));
    }
}
