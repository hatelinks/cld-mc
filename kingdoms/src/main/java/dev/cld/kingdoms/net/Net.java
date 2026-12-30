package dev.cld.kingdoms.net;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.talk.Talk;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.List;

// Пакеты мода: список колоний NPC клиенту, окно разговора и выбор темы.
public final class Net {
    private Net() {}

    // номера колоний NPC: клиент по ним понимает, что клик по жителю открывает разговор, а не окно MineColonies
    // roles: тройки колония, житель, должность (номера Net.roleCode) для скинов должностей
    public record NpcColonies(List<Integer> ids, List<Integer> roles) implements CustomPacketPayload {
        public static final Type<NpcColonies> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "npc_colonies"));
        public static final StreamCodec<RegistryFriendlyByteBuf, NpcColonies> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), NpcColonies::ids, ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), NpcColonies::roles, NpcColonies::new);

        @Override
        public Type<NpcColonies> type() { return TYPE; }
    }

    // реплика жителя и темы, о которых можно спросить дальше
    public record TalkOpen(int entity, Component name, Component job, Component text, int debt, List<String> topics) implements CustomPacketPayload {
        public static final Type<TalkOpen> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "talk_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, TalkOpen> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, TalkOpen::entity,
                ComponentSerialization.STREAM_CODEC, TalkOpen::name,
                ComponentSerialization.STREAM_CODEC, TalkOpen::job,
                ComponentSerialization.STREAM_CODEC, TalkOpen::text,
                ByteBufCodecs.VAR_INT, TalkOpen::debt,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), TalkOpen::topics,
                TalkOpen::new);

        @Override
        public Type<TalkOpen> type() { return TYPE; }
    }

    public record TalkAsk(int entity, String topic) implements CustomPacketPayload {
        public static final Type<TalkAsk> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "talk_ask"));
        public static final StreamCodec<RegistryFriendlyByteBuf, TalkAsk> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, TalkAsk::entity, ByteBufCodecs.STRING_UTF8, TalkAsk::topic, TalkAsk::new);

        @Override
        public Type<TalkAsk> type() { return TYPE; }
    }

    // поселение для карты: вид и нация номерами, центр, радиус земли, названия
    public record MapSite(int id, int type, int nation, int x, int z, int radius, String name, String kingdom, int[] outline, int goods) {
        public static final StreamCodec<RegistryFriendlyByteBuf, MapSite> CODEC = StreamCodec.of((b, m) -> {
            b.writeVarInt(m.id);
            b.writeByte(m.type);
            b.writeByte(m.nation);
            b.writeInt(m.x);
            b.writeInt(m.z);
            b.writeVarInt(m.radius);
            b.writeUtf(m.name);
            b.writeUtf(m.kingdom);
            b.writeVarIntArray(m.outline);
            b.writeVarInt(m.goods);
        }, b -> new MapSite(b.readVarInt(), b.readByte(), b.readByte(), b.readInt(), b.readInt(), b.readVarInt(), b.readUtf(), b.readUtf(), b.readVarIntArray(256), b.readVarInt()));
    }

    // всё, что клиент рисует на карте JourneyMap
    public record MapSites(boolean borders, List<MapSite> sites) implements CustomPacketPayload {
        public static final Type<MapSites> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "map_sites"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MapSites> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, MapSites::borders, MapSite.CODEC.apply(ByteBufCodecs.list()), MapSites::sites, MapSites::new);

        @Override
        public Type<MapSites> type() { return TYPE; }
    }

    // строка журнала: задание. have -1 значит считать предметы item в рюкзаке на клиенте
    public record JournalQuest(int id, Component text, int have, int need, String item, int emeralds, int rep, String giver, int x, int z) {
        public static final StreamCodec<RegistryFriendlyByteBuf, JournalQuest> CODEC = StreamCodec.of((b, q) -> {
            b.writeVarInt(q.id);
            ComponentSerialization.STREAM_CODEC.encode(b, q.text);
            b.writeVarInt(q.have + 1);
            b.writeVarInt(q.need);
            b.writeUtf(q.item);
            b.writeVarInt(q.emeralds);
            b.writeVarInt(q.rep);
            b.writeUtf(q.giver);
            b.writeInt(q.x);
            b.writeInt(q.z);
        }, b -> new JournalQuest(b.readVarInt(), ComponentSerialization.STREAM_CODEC.decode(b), b.readVarInt() - 1, b.readVarInt(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readUtf(), b.readInt(), b.readInt()));
    }

    public record JournalRep(String site, String kingdom, int rep, int level) {
        public static final StreamCodec<RegistryFriendlyByteBuf, JournalRep> CODEC = StreamCodec.of((b, r) -> {
            b.writeUtf(r.site);
            b.writeUtf(r.kingdom);
            b.writeInt(r.rep);
            b.writeByte(r.level);
        }, b -> new JournalRep(b.readUtf(), b.readUtf(), b.readInt(), b.readByte()));
    }

    // ранг в державе и что нужно для следующего
    public record JournalRank(String kingdom, String capital, int rank, int rep, int needRep, int done, int needDone, boolean top) {
        public static final StreamCodec<RegistryFriendlyByteBuf, JournalRank> CODEC = StreamCodec.of((b, r) -> {
            b.writeUtf(r.kingdom);
            b.writeUtf(r.capital);
            b.writeByte(r.rank);
            b.writeInt(r.rep);
            b.writeInt(r.needRep);
            b.writeVarInt(r.done);
            b.writeVarInt(r.needDone);
            b.writeBoolean(r.top);
        }, b -> new JournalRank(b.readUtf(), b.readUtf(), b.readByte(), b.readInt(), b.readInt(), b.readVarInt(), b.readVarInt(), b.readBoolean()));
    }

    // журнал игрока целиком: шлётся при входе и при каждой перемене
    public record Journal(int honor, int max, List<JournalQuest> quests, List<JournalRep> reps, List<JournalRank> ranks, List<Component> story) implements CustomPacketPayload {
        public static final Type<Journal> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "journal"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Journal> CODEC = StreamCodec.composite(
                ByteBufCodecs.INT, Journal::honor, ByteBufCodecs.VAR_INT, Journal::max,
                JournalQuest.CODEC.apply(ByteBufCodecs.list()), Journal::quests, JournalRep.CODEC.apply(ByteBufCodecs.list()), Journal::reps,
                JournalRank.CODEC.apply(ByteBufCodecs.list()), Journal::ranks,
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), Journal::story, Journal::new);

        @Override
        public Type<Journal> type() { return TYPE; }
    }

    // экран державы: строки про казну, войны и новости, и сколько людей в дружине
    public record RealmInfo(List<Component> lines, int squad, int squadMax) implements CustomPacketPayload {
        public static final Type<RealmInfo> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "realm_info"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RealmInfo> CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), RealmInfo::lines,
                ByteBufCodecs.VAR_INT, RealmInfo::squad, ByteBufCodecs.VAR_INT, RealmInfo::squadMax, RealmInfo::new);

        @Override
        public Type<RealmInfo> type() { return TYPE; }
    }

    // вкладки журнала: люди, слухи, календарь
    public record Almanac(List<Component> people, List<Component> rumors, List<Component> calendar) implements CustomPacketPayload {
        public static final Type<Almanac> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "almanac"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Almanac> CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), Almanac::people,
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), Almanac::rumors,
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), Almanac::calendar, Almanac::new);

        @Override
        public Type<Almanac> type() { return TYPE; }
    }

    // окно поселения: заголовок и строки сводки
    public record SiteInfo(Component title, List<Component> lines) implements CustomPacketPayload {
        public static final Type<SiteInfo> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "site_info"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SiteInfo> CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC, SiteInfo::title,
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), SiteInfo::lines, SiteInfo::new);

        @Override
        public Type<SiteInfo> type() { return TYPE; }
    }

    // клик по поселению на карте журнала
    public record SiteAsk(int id) implements CustomPacketPayload {
        public static final Type<SiteAsk> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "site_ask"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SiteAsk> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, SiteAsk::id, SiteAsk::new);

        @Override
        public Type<SiteAsk> type() { return TYPE; }
    }

    // приказ дружине из меню
    public record SquadOrder(int order) implements CustomPacketPayload {
        public static final Type<SquadOrder> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "squad_order"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SquadOrder> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, SquadOrder::order, SquadOrder::new);

        @Override
        public Type<SquadOrder> type() { return TYPE; }
    }

    // отказ от задания из журнала
    public record QuestDrop(int id) implements CustomPacketPayload {
        public static final Type<QuestDrop> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "quest_drop"));
        public static final StreamCodec<RegistryFriendlyByteBuf, QuestDrop> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, QuestDrop::id, QuestDrop::new);

        @Override
        public Type<QuestDrop> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToClient(Journal.TYPE, Journal.CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.cld.kingdoms.client.KingdomsClient.onJournal(p)));
        r.playToClient(RealmInfo.TYPE, RealmInfo.CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.cld.kingdoms.client.KingdomsClient.onRealm(p)));
        r.playToClient(Almanac.TYPE, Almanac.CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.cld.kingdoms.client.KingdomsClient.onAlmanac(p)));
        r.playToClient(SiteInfo.TYPE, SiteInfo.CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.cld.kingdoms.client.KingdomsClient.onSite(p)));
        r.playToServer(SiteAsk.TYPE, SiteAsk.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) dev.cld.kingdoms.war.Almanac.site(sp, p.id());
        }));
        r.playToServer(SquadOrder.TYPE, SquadOrder.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp && p.order() >= 0 && p.order() <= 3) dev.cld.kingdoms.squad.Squad.order(sp, p.order());
        }));
        r.playToServer(QuestDrop.TYPE, QuestDrop.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) dev.cld.kingdoms.quest.Quests.drop(Realm.get(sp.server), sp, p.id());
        }));
        r.playToClient(NpcColonies.TYPE, NpcColonies.CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.cld.kingdoms.client.KingdomsClient.onColonies(p)));
        r.playToClient(MapSites.TYPE, MapSites.CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.cld.kingdoms.client.KingdomsClient.onMap(p)));
        r.playToClient(TalkOpen.TYPE, TalkOpen.CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.cld.kingdoms.client.KingdomsClient.onTalk(p)));
        r.playToServer(TalkAsk.TYPE, TalkAsk.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) Talk.ask(sp, p.entity(), p.topic());
        }));
    }

    private static NpcColonies colonies(MinecraftServer server) {
        List<Integer> ids = new ArrayList<>();
        List<Integer> roles = new ArrayList<>();
        for (Site s : Realm.get(server).sites) {
            if (s.colonyId < 0) continue;
            ids.add(s.colonyId);
            for (var e : s.roles.entrySet()) {
                int code = roleCode(e.getKey());
                if (code == 0) continue;
                roles.add(s.colonyId);
                roles.add(e.getValue());
                roles.add(code);
            }
        }
        return new NpcColonies(ids, roles);
    }

    private static int roleCode(String role) {
        if (role.startsWith("advisor")) return 5;
        return switch (role) {
            case "ruler" -> 1;
            case "captain" -> 2;
            case "guild_craft" -> 3;
            case "guild_trade" -> 4;
            case "priest" -> 6;
            case "spouse" -> 7;
            case "heir" -> 8;
            case "jester" -> 9;
            case "bard" -> 10;
            case "beggar" -> 11;
            case "innkeeper" -> 12;
            default -> 0;
        };
    }

    private static int lastRoles;

    // должности меняются (стройка, смена правителя): клиенты узнают об этом раз в несколько секунд
    public static void rolesTick(MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) return;
        NpcColonies p = colonies(server);
        int h = p.roles().hashCode() * 31 + p.ids().hashCode();
        if (h == lastRoles) return;
        lastRoles = h;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) send(player, p);
    }

    // три своих товара поселения одним числом: вид плюс один в каждых 4 битах, 0 значит товаров нет
    private static int goods(dev.cld.kingdoms.world.Site s, dev.cld.kingdoms.world.Kingdom k) {
        if (!Cfg.MARKET.get() || s.type == dev.cld.kingdoms.world.SiteType.RUIN) return 0;
        int[] loc = dev.cld.kingdoms.trade.Market.local(s, k.nation);
        return (loc[0] + 1) | (loc[1] + 1) << 4 | (loc[2] + 1) << 8;
    }

    private static MapSites map(MinecraftServer server) {
        List<MapSite> out = new ArrayList<>();
        Cfg.Marks marks = Cfg.MAP_MARKS.get();
        Realm realm = Realm.get(server);
        if (marks != Cfg.Marks.OFF) {
            for (Site s : realm.sites) {
                if (marks == Cfg.Marks.DISCOVERED && !s.discovered) continue;
                var k = realm.kingdomOf(s);
                int[] outline = dev.cld.kingdoms.city.CityBuilder.outline(s.id);
                out.add(new MapSite(s.id, s.type.ordinal(), k.nation.ordinal(), s.x, s.z, s.land(), s.name, k.name, outline == null ? new int[0] : outline, goods(s, k)));
            }
        }
        // найденные памятники: тип 16 целый, 17 руины, в имени ключ вида
        if (marks != Cfg.Marks.OFF) {
            for (dev.cld.kingdoms.world.Monument m : realm.monuments) {
                if (m.found.isEmpty() && marks == Cfg.Marks.DISCOVERED) continue;
                var k = realm.kingdom(m.kingdom);
                if (k == null) continue;
                out.add(new MapSite(1000 + m.id, m.cave ? 18 : m.ruin ? 17 : 16, k.nation.ordinal(), m.x, m.z, 0, m.kind, k.name, new int[0], 0));
            }
        }
        return new MapSites(Cfg.MAP_BORDERS.get(), out);
    }

    public static void sync(ServerPlayer player) {
        send(player, colonies(player.server));
        send(player, map(player.server));
    }

    // открыто новое место или сменились настройки карты
    public static void syncMap(MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) return;
        MapSites p = map(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) send(player, p);
    }

    public static void syncAll(MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) return;
        NpcColonies p = colonies(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) send(player, p);
        syncMap(server);
    }

    // клиенту без нашего мода пакет не шлём: сервер иначе рвёт соединение
    public static void send(ServerPlayer player, CustomPacketPayload p) {
        if (player.connection != null && player.connection.hasChannel(p)) PacketDistributor.sendToPlayer(player, p);
    }
}
