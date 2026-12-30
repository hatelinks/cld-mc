package dev.cld.kingdoms.talk;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.core.colony.buildings.AbstractBuilding;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.net.Net;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Realms;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// Разговор с жителем города NPC и надписи на границе поселения.
public final class Talk {
    private Talk() {}

    // в каком поселении игрок был секунду назад
    private static final Map<UUID, Integer> WHERE = new HashMap<>();
    // последняя реплика, нужна проверочному боту (kingdoms/test/bot)
    public static Component LAST;
    // темы последнего ответа, для служебного бота
    public static List<String> LAST_TOPICS = List.of();

    public static void init() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Talk::onInteract);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Talk::onInteractAt);
    }

    private static Site siteOf(AbstractEntityCitizen c) {
        IColony colony = c.getCitizenColonyHandler().getColony();
        if (colony == null || !Realms.isNpcColony(colony.getID())) return null;
        return Realm.get((ServerLevel) c.level()).byColony(colony.getID());
    }

    private static void onInteractAt(PlayerInteractEvent.EntityInteractSpecific e) {
        if (e.getLevel().isClientSide || !(e.getTarget() instanceof AbstractEntityCitizen c)) return;
        if (!Cfg.TALK.get() || siteOf(c) == null) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.PASS);
    }

    private static void onInteract(PlayerInteractEvent.EntityInteract e) {
        if (e.getLevel().isClientSide || !(e.getTarget() instanceof AbstractEntityCitizen c)) return;
        if (!(e.getEntity() instanceof ServerPlayer p) || !Cfg.TALK.get() || siteOf(c) == null) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
        if (e.getHand() == InteractionHand.MAIN_HAND) ask(p, c.getId(), "hello");
    }

    private static boolean en(ServerPlayer p) {
        String lang = p.clientInformation().language();
        return lang == null || !lang.toLowerCase(java.util.Locale.ROOT).startsWith("ru");
    }

    // после заката день в приветствии не поминают
    private static String evening(ServerLevel level, String s) {
        long t = level.getDayTime() % 24000L;
        if (t < 12000) return s;
        return s.replace("Добрый день", "Добрый вечер").replace("Good day", "Good evening");
    }

    // ответ на выбранную тему. Вызывается и при первом клике (тема hello)
    public static void ask(ServerPlayer p, int entityId, String topic) {
        if (topic.startsWith("arrest_")) {
            dev.cld.kingdoms.law.Arrest.answer(p, topic);
            return;
        }
        if (!Cfg.TALK.get()) return;
        Entity ent = p.serverLevel().getEntity(entityId);
        if (!(ent instanceof AbstractEntityCitizen c) || !c.isAlive()) return;
        // житель мог отойти, пока игрок читал: молча не отвечать нельзя
        if (c.distanceToSqr(p) > 256) {
            p.displayClientMessage(Component.translatable("cld_kingdoms.talk.gone"), true);
            return;
        }
        Site site = siteOf(c);
        ICitizenData data = c.getCitizenData();
        if (site == null || data == null) return;
        ServerLevel level = p.serverLevel();
        // пока игрок читает и выбирает тему, собеседник стоит на месте и смотрит на него
        c.getNavigation().stop();
        c.getLookControl().setLookAt(p);
        c.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 300, 10, false, false, false));
        Realm realm = Realm.get(level);
        Kingdom k = realm.kingdomOf(site);
        IColony colony = c.getCitizenColonyHandler().getColony();
        boolean en = en(p);
        String held = Residents.roleOf(site, data.getId());
        // нищий и карманник для всех прочих дел простые жители
        String street = Residents.BEGGAR.equals(held) || Residents.THIEF.equals(held) || Residents.INNKEEPER.equals(held) ? held : null;
        String role = street != null ? null : held;
        // случай с выбором считаем до ответа: после ответа его уже нет
        String dilemma = role == null ? dev.cld.kingdoms.quest.Dilemma.kind(level, realm, p, site, data.getId(), data.isChild()) : null;
        MutableComponent text;
        boolean offerMove = false, offerWork = false, offerWar = false;
        List<String> storyTopics = new ArrayList<>();
        if (topic.startsWith("st_")) {
            MutableComponent chosen = dev.cld.kingdoms.story.Story.choose(realm, p, k, site, topic);
            if (chosen != null) {
                LAST = chosen;
                Net.send(p, new Net.TalkOpen(entityId, Component.literal(data.getName()), Component.empty(), chosen, 0, List.of("standing", "place")));
                return;
            }
        }
        // у закрытой двери правителя темы не работают, даже если клиент их прислал
        if (!topic.equals("pay") && !topic.equals("hello") && Cfg.PALACE_GATE.get() && Cfg.QUESTS.get() && Residents.RULER.equals(role) && site.type == SiteType.CAPITAL
                && k != null && realm.rep(p.getUUID(), site.id) < dev.cld.kingdoms.quest.Quests.LEVELS[1] && realm.rank(p.getUUID(), k.id)[0] < 1) {
            ask(p, entityId, "hello");
            return;
        }
        switch (topic) {
            case "place" -> {
                text = Component.literal(Lore.place(realm, site, en));
                if (Cfg.MARKET.get()) text.append(" ").append(dev.cld.kingdoms.trade.Market.about(site, k.nation));
                if (site.type == SiteType.CAPITAL || site.type == SiteType.CITY) text.append(" ").append(Component.translatable("cld_kingdoms.talk.quarters"));
            }
            case "few" -> text = Component.literal(Lore.whyFew(realm, site, role, data.isChild(), en));
            case "ruins" -> text = Component.literal(Lore.ruins(en));
            case "law" -> {
                text = Component.literal(Lore.law(en));
                int debt = realm.debt(p.getUUID(), k.id);
                if (debt > 0) text.append(" ").append(Component.translatable("cld_kingdoms.talk.debt", debt));
            }
            case "needs" -> text = needs(colony, en);
            case "pay" -> {
                int had = realm.debt(p.getUUID(), k.id);
                int left = Law.pay(p, realm, k.id);
                text = Component.translatable(left < 0 ? "cld_kingdoms.talk.no_debt" : left == 0 ? "cld_kingdoms.talk.paid" : "cld_kingdoms.talk.paid_part", had, left);
            }
            case "pardon" -> text = Component.translatable("cld_kingdoms.talk." + Law.pardon(realm, p, k.id), Cfg.PARDON_REP.get());
            case "move" -> {
                String refuse = moveRefusal(p, realm, site, data, role);
                if (refuse != null) {
                    text = refuse.equals("stranger") ? Component.literal(Lore.moveIn(en)) : Component.translatable("cld_kingdoms.talk.move." + refuse, moveFee(realm, p, site));
                } else {
                    text = Component.translatable("cld_kingdoms.talk.move.offer", moveFee(realm, p, site));
                    offerMove = true;
                }
            }
            case "move_yes" -> {
                String refuse = moveRefusal(p, realm, site, data, role);
                if (refuse != null) {
                    text = refuse.equals("stranger") ? Component.literal(Lore.moveIn(en)) : Component.translatable("cld_kingdoms.talk.move." + refuse, moveFee(realm, p, site));
                } else {
                    move(p, colony, data, moveFee(realm, p, site));
                    Net.send(p, new Net.TalkOpen(entityId, Component.literal(data.getName()), Component.empty(),
                            Component.translatable("cld_kingdoms.talk.move.done"), 0, List.of()));
                    c.discard();
                    return;
                }
            }
            case "work" -> {
                String no = dev.cld.kingdoms.quest.Quests.refusal(level, realm, p, site, data.getId());
                dev.cld.kingdoms.quest.Quest q = no == null ? dev.cld.kingdoms.quest.Quests.offer(level, realm, site, colony, data, role, p.getUUID()) : null;
                if (no == null && q == null) no = "none";
                if (no != null) {
                    text = Component.translatable("cld_kingdoms.talk.work." + no, Cfg.QUEST_MAX.get());
                } else {
                    text = Component.translatable("cld_kingdoms.talk.work.offer", dev.cld.kingdoms.quest.Quests.describe(realm, q), dev.cld.kingdoms.Words.emeralds(q.emeralds));
                    offerWork = true;
                }
            }
            case "work_yes" -> {
                String no = dev.cld.kingdoms.quest.Quests.refusal(level, realm, p, site, data.getId());
                dev.cld.kingdoms.quest.Quest q = no == null ? dev.cld.kingdoms.quest.Quests.offer(level, realm, site, colony, data, role, p.getUUID()) : null;
                if (q == null) {
                    text = Component.translatable("cld_kingdoms.talk.work." + (no == null ? "none" : no), Cfg.QUEST_MAX.get());
                } else {
                    dev.cld.kingdoms.quest.Quests.accept(level, realm, p, site, q);
                    text = Component.translatable("cld_kingdoms.talk.work.taken");
                }
            }
            case "work_done", "work_done_item", "work_done_rep" -> {
                int mode = topic.equals("work_done_item") ? 1 : topic.equals("work_done_rep") ? 2 : 0;
                List<dev.cld.kingdoms.quest.Quest> ready = dev.cld.kingdoms.quest.Quests.ready(realm, p, site);
                if (ready.isEmpty()) {
                    text = Component.translatable("cld_kingdoms.talk.work.not_ready");
                } else {
                    // по одному заданию за раз: у каждого свой выбор награды
                    text = dev.cld.kingdoms.quest.Quests.complete(level, realm, p, ready.get(0), mode);
                    if (ready.size() > 1) text.append(" ").append(Component.translatable("cld_kingdoms.talk.work.more", ready.size() - 1));
                }
            }
            case "prologue" -> text = dev.cld.kingdoms.story.Story.prologue(realm, p, site, k);
            case "story" -> text = dev.cld.kingdoms.story.Story.talk(level, realm, p, k, site, data.getName(), storyTopics);
            case "crown" -> text = dev.cld.kingdoms.war.Crown.ask(level, realm, p, k, site, storyTopics, false);
            case "crown_yes" -> text = dev.cld.kingdoms.war.Crown.ask(level, realm, p, k, site, storyTopics, true);
            case "king", "king_tax_up", "king_tax_down", "king_law_draft", "king_law_trade", "king_law_faith", "king_abdicate" ->
                    text = dev.cld.kingdoms.war.Crown.rule(level, realm, p, k, topic, storyTopics);
            case "war" -> {
                text = dev.cld.kingdoms.war.Sim.report(realm, k);
                if (dev.cld.kingdoms.war.Sim.warOf(realm, k.id) != null && dev.cld.kingdoms.war.Sim.battleOf(realm, p.getUUID()) == null
                        && realm.debt(p.getUUID(), k.id) == 0 && site.state == Site.BUILT) {
                    text.append(" ").append(Component.translatable("cld_kingdoms.talk.war.offer", site.name));
                    offerWar = true;
                }
            }
            case "war_yes" -> {
                dev.cld.kingdoms.quest.Quest b = dev.cld.kingdoms.war.Sim.battleOf(realm, p.getUUID()) != null ? null
                        : dev.cld.kingdoms.war.Sim.battle(level, realm, p, k, site, data.getName());
                if (b == null) {
                    text = Component.translatable("cld_kingdoms.talk.war.none");
                } else {
                    dev.cld.kingdoms.quest.Quests.add(realm, p, b);
                    text = Component.translatable("cld_kingdoms.talk.war.taken", b.tx, b.tz);
                }
            }
            case "donate" -> {
                int gift = Cfg.DONATE.get();
                if (Law.emeralds(p) < gift) {
                    text = Component.translatable("cld_kingdoms.talk.donate.poor", gift);
                } else {
                    Law.take(p, gift);
                    k.treasury += gift;
                    realm.addRep(p.getUUID(), site.id, 3);
                    dev.cld.kingdoms.war.Sim.boost(realm, k.id, 1);
                    realm.setDirty();
                    dev.cld.kingdoms.quest.Quests.sync(p);
                    dev.cld.kingdoms.war.Sim.info(p);
                    text = Component.translatable("cld_kingdoms.talk.donate.done", gift, k.treasury);
                }
            }
            case "squad" -> text = dev.cld.kingdoms.squad.Squad.hire(level, realm, p, k);
            case "duel" -> {
                dev.cld.kingdoms.quest.Quest d = dev.cld.kingdoms.quest.Quests.duelOf(realm, p.getUUID(), site);
                text = d == null ? Component.translatable("cld_kingdoms.talk.duel.none") : dev.cld.kingdoms.quest.Quests.duelStart(level, realm, p, d, c, data.getName());
            }
            case "rest", "gift", "fence", "fence_goods" -> {
                text = Favor.ask(topic, level, realm, p, site, k, colony, data, role);
                // окно товара уже открыто: окно разговора поверх него не слать
                if (topic.equals("fence_goods") && p.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu) return;
            }
            case "rank" -> text = dev.cld.kingdoms.quest.Ranks.needRuler(realm, p, k, role) ? Component.translatable("cld_kingdoms.talk.rank.go_ruler")
                    : dev.cld.kingdoms.quest.Quests.rankTalk(level, realm, p, k, site, data.getName());
            case "stall", "stall_open", "stall_put", "stall_take" -> text = dev.cld.kingdoms.trade.Stall.ask(topic, level, realm, p, site, k, role);
            case "guild", "guild_join", "guild_job", "guild_done", "guild_repair" -> text = dev.cld.kingdoms.quest.Guilds.ask(topic, level, realm, p, site, data, role);
            case "cw", "cw_accept", "cw_decline", "cw_white", "cw_yield", "cw_ok", "cw_no", "cw_join", "cw_leave", "cw_vassals" -> text = dev.cld.kingdoms.war.Envoy.ask(topic, p, role);
            case "col", "col_take", "col_pay" -> text = dev.cld.kingdoms.trade.Steward.ask(topic, level, realm, p, site, role);
            case "bank", "bank_in", "bank_in_all", "bank_out", "bank_out_all" -> text = dev.cld.kingdoms.trade.Bank.ask(topic, level, realm, p, site, role);
            case "fief", "fief_low", "fief_fair", "fief_high" -> text = dev.cld.kingdoms.quest.Ranks.ask(topic, level, realm, p, site);
            case "dilemma", "dilemma_poor_a", "dilemma_poor_b", "dilemma_run_a", "dilemma_run_b" ->
                text = dev.cld.kingdoms.quest.Dilemma.ask(level, realm, p, site, data.getId(), dilemma, topic);
            case "standing" -> {
                int rep = realm.rep(p.getUUID(), site.id);
                int lvl = dev.cld.kingdoms.quest.Quests.level(rep);
                text = Component.translatable("cld_kingdoms.talk.standing", Component.translatable("cld_kingdoms.rep.level." + lvl), rep, realm.honor(p.getUUID()));
                int known = dev.cld.kingdoms.quest.Quests.known(realm, p.getUUID(), site, data.getId());
                if (known > 0) text.append(" ").append(Component.translatable("cld_kingdoms.talk.friend", known));
            }
            case "news" -> {
                text = dev.cld.kingdoms.war.Sim.newsTalk(realm);
                MutableComponent rumor = dev.cld.kingdoms.quest.Camps.rumor(realm, site);
                if (rumor != null) text.append(" ").append(rumor);
                MutableComponent tense = dev.cld.kingdoms.war.Tension.rumor(realm, site, realm.simDay);
                if (tense != null) text.append(" ").append(tense);
                MutableComponent old = Street.rumor(realm, p, site);
                if (old != null && (data.getId() + realm.simDay) % 3 == 0) text.append(" ").append(old);
            }
            case "library", "lib_1", "lib_2", "lib_3", "lib_4" -> text = dev.cld.kingdoms.story.Story.library(realm, p, k, site, topic, storyTopics);
            case "story_crown" -> text = dev.cld.kingdoms.story.Story.after(realm, p, k, storyTopics, true);
            case "merc" -> text = dev.cld.kingdoms.squad.Squad.mercenary(level, realm, p, k, false);
            case "merc_yes" -> text = dev.cld.kingdoms.squad.Squad.mercenary(level, realm, p, k, true);
            case "audience", "audience_yes", "audience_no" -> text = dev.cld.kingdoms.war.Audience.talk(topic, level, realm, p, site, k);
            case "king_edict", "king_law_curfew", "king_law_arms", "king_law_prices" -> text = dev.cld.kingdoms.war.Crown.edicts(realm, p, k, topic, storyTopics);
            case "court", "court_task", "court_build", "court_grain" -> text = dev.cld.kingdoms.war.Court.talk(topic, level, realm, p, site, k);
            case "plot", "coup", "coup_yes" -> text = dev.cld.kingdoms.war.Coup.talk(topic, level, realm, p, site, k, role, data.getId());
            case "oath", "oath_yes", "oath_pay", "oath_break" -> text = dev.cld.kingdoms.war.Oath.talk(topic, level, realm, p, site, k);
            default -> {
                if (topic.startsWith("inn_")) {
                    text = dev.cld.kingdoms.trade.Inn.talk(topic, level, realm, p, site, k);
                    break;
                }
                if (topic.equals("alms") || topic.startsWith("thief_")) {
                    text = Street.talk(topic, level, realm, p, site, k);
                    break;
                }
                if (topic.startsWith("guard")) {
                    text = dev.cld.kingdoms.war.Guard.talk(topic, level, realm, p, k);
                    break;
                }
                if (topic.equals("jest") || topic.startsWith("song")) {
                    text = dev.cld.kingdoms.war.Courtiers.talk(topic, realm, p, site, k);
                    break;
                }
                if (topic.startsWith("cons_")) {
                    text = dev.cld.kingdoms.war.Plot.talk(topic, realm, p, k);
                    break;
                }
                if (topic.startsWith("king_pass_to:")) {
                    text = dev.cld.kingdoms.war.Crown.pass(level, realm, p, k, topic.substring(13));
                    break;
                }
                if (topic.equals("fealty") || topic.equals("king_grow") || topic.equals("king_ruin") || topic.startsWith("empire")) {
                    text = dev.cld.kingdoms.war.Empire.talk(topic, level.getServer(), realm, p, site, k);
                    break;
                }
                if (topic.startsWith("office")) {
                    text = dev.cld.kingdoms.war.Offices.talk(topic, realm, p, k);
                    break;
                }
                if (topic.startsWith("cw_")) {
                    text = dev.cld.kingdoms.war.Envoy.ask(topic, p, role);
                    break;
                }
                if (topic.startsWith("tens_")) {
                    MutableComponent tens = dev.cld.kingdoms.war.Tension.talk(topic, level, realm, p, site, k);
                    if (tens != null) {
                        text = tens;
                        break;
                    }
                }
                if (topic.startsWith("pact")) {
                    MutableComponent pact = dev.cld.kingdoms.war.Pacts.talk(topic, level, realm, p, site, k);
                    if (pact != null) {
                        text = pact;
                        break;
                    }
                }
                if (topic.startsWith("council")) {
                    MutableComponent council = dev.cld.kingdoms.war.Council.talk(topic, level, realm, p, site, k);
                    if (council != null) {
                        text = council;
                        break;
                    }
                }
                if (topic.startsWith("rival")) {
                    MutableComponent rival = dev.cld.kingdoms.story.Rival.talk(topic, realm, p, site, k, data.getName(), level.getDayTime() / 24000L);
                    if (rival != null) {
                        text = rival;
                        break;
                    }
                }
                if (topic.startsWith("sea")) {
                    MutableComponent sea = dev.cld.kingdoms.trade.Sea.talk(topic, level, realm, p, site, k);
                    if (sea != null) {
                        // после высадки собеседник остался за морем: окно закрывается ответом без тем
                        if (topic.startsWith("sea_")) {
                            LAST = sea;
                            Net.send(p, new Net.TalkOpen(entityId, Component.literal(data.getName()), Component.empty(), sea, 0, List.of()));
                            return;
                        }
                        text = sea;
                        break;
                    }
                }
                MutableComponent own = dev.cld.kingdoms.trade.Estate.talk(topic, level, realm, p, site, k, data.getName(), data.getId());
                // рынок открывает своё окно, разговор на этом кончается
                if (own != null && topic.equals("market")) return;
                // короля в своей державе чужаком не зовут
                if (own == null && role != null && dev.cld.kingdoms.war.Crown.king(k, p.getUUID())) own = Component.translatable("cld_kingdoms.talk.greet_king");
                text = own != null ? own : Component.literal(evening(level, Lore.greet(k.nation, site.type, role, data.getJob() == null ? null : "job", en)));
            }
        }
        List<String> topics = new ArrayList<>();
        // к правителю столицы пускают не каждого (ответ 71): чужака выслушает только про долг
        boolean gate = Cfg.PALACE_GATE.get() && Cfg.QUESTS.get() && Residents.RULER.equals(role) && site.type == SiteType.CAPITAL
                && realm.rep(p.getUUID(), site.id) < dev.cld.kingdoms.quest.Quests.LEVELS[1] && realm.rank(p.getUUID(), k.id)[0] < 1;
        boolean shun = !gate && Favor.shun(realm, p, site, data, role);
        if (gate || shun) {
            int owe = realm.debt(p.getUUID(), k.id);
            if (shun) text = Component.translatable("cld_kingdoms.talk.shun");
            else if (!topic.equals("pay")) text = Component.translatable("cld_kingdoms.talk.gate", dev.cld.kingdoms.quest.Quests.LEVELS[1]);
            if (owe > 0) topics.add("pay");
            Component title = data.getJob() == null ? Component.translatable("cld_kingdoms.talk.no_job") : Component.translatable(data.getJob().getJobRegistryEntry().getTranslationKey());
            LAST = text;
            LAST_TOPICS = List.copyOf(topics);
            Net.send(p, new Net.TalkOpen(entityId, Component.literal(data.getName()), title, text, owe, topics));
            return;
        }
        if (offerMove) topics.add("move_yes");
        topics.addAll(storyTopics);
        if (offerWar) topics.add("war_yes");
        if (Cfg.WARS.get() && role != null) {
            if (!topic.equals("war") && !offerWar) topics.add("war");
            topics.add("donate");
        }
        if (Cfg.WARS.get() && role != null && storyTopics.isEmpty()) {
            if (dev.cld.kingdoms.war.Crown.king(k, p.getUUID())) topics.add("king");
            else if (Residents.RULER.equals(role) && site.type == SiteType.CAPITAL && k.player == null && realm.rank(p.getUUID(), k.id)[0] >= 7) topics.add("crown");
        }
        if (Cfg.SQUADS.get() && Residents.CAPTAIN.equals(role) && dev.cld.kingdoms.squad.Squad.limit(realm, p.getUUID()) > 0) topics.add("squad");
        if (Cfg.STORY.get() && role != null && (storyTopics.isEmpty() || topic.startsWith("king") || topic.startsWith("crown"))) topics.add("story");
        if (Cfg.STORY.get() && role != null && role.startsWith(Residents.ADVISOR) && site.id == k.capital && storyTopics.isEmpty()) topics.add("library");
        if (Residents.CAPTAIN.equals(role) && dev.cld.kingdoms.quest.Quests.duelOf(realm, p.getUUID(), site) != null && !topic.equals("duel")) topics.add("duel");
        if (Cfg.QUESTS.get()) {
            if (offerWork) topics.add("work_yes");
            if (!dev.cld.kingdoms.quest.Quests.ready(realm, p, site).isEmpty()) {
                topics.add("work_done");
                if (Cfg.QUEST_REWARD_CHOICE.get()) {
                    topics.add("work_done_item");
                    topics.add("work_done_rep");
                }
            }
            if (dilemma != null && topic.equals("dilemma")) {
                topics.add("dilemma_" + dilemma + "_a");
                topics.add("dilemma_" + dilemma + "_b");
            } else if (dilemma != null && !topic.startsWith("dilemma")) topics.add("dilemma");
            if (!offerWork && !data.isChild()) topics.add("work");
            topics.add("standing");
            if (role != null) topics.add("rank");
        }
        if (!data.isChild()) dev.cld.kingdoms.war.Coup.topics(topics, realm, p, site, k, role, data.getId(), topic);
        dev.cld.kingdoms.story.Rival.topics(topics, realm, p, k, role, topic);
        dev.cld.kingdoms.war.Court.topics(topics, realm, p, site, k, role, topic);
        dev.cld.kingdoms.war.Council.topics(topics, realm, p, site, k, role, topic);
        dev.cld.kingdoms.war.Pacts.topics(topics, realm, p, site, k, role, topic);
        dev.cld.kingdoms.war.Audience.topics(topics, realm, p, site, k, role, topic);
        dev.cld.kingdoms.war.Offices.topics(topics, realm, p, site, k, role, topic);
        dev.cld.kingdoms.war.Empire.topics(topics, realm, p, site, k, role, topic);
        dev.cld.kingdoms.war.Plot.topics(topics, realm, p, k, role, topic);
        dev.cld.kingdoms.war.Guard.topics(topics, realm, p, site, k, role, topic);
        dev.cld.kingdoms.war.Courtiers.topics(topics, realm, p, site, k, role, topic);
        dev.cld.kingdoms.war.Tension.topics(topics, level, realm, p, site, k, role, data, topic);
        if (Cfg.MERCS.get() && (Residents.TRADE.equals(role) || (Residents.CAPTAIN.equals(role) && !site.roles.containsKey(Residents.TRADE)) || Residents.INNKEEPER.equals(street))) topics.add(topic.equals("merc") ? "merc_yes" : "merc");
        if (Cfg.WARS.get() && !data.isChild() && !topic.equals("news")) topics.add("news");
        dev.cld.kingdoms.war.Oath.topics(topics, realm, p, site, k, role, topic);
        dev.cld.kingdoms.trade.Estate.topics(topics, realm, p, site, k, role, topic);
        if (!data.isChild()) dev.cld.kingdoms.trade.Sea.topics(topics, realm, site, topic);
        Favor.topics(topics, level, realm, p, site, data, role, topic);
        dev.cld.kingdoms.trade.Bank.topics(topics, site, role, topic);
        dev.cld.kingdoms.quest.Guilds.topics(topics, level, realm, p, site, data, role, topic);
        dev.cld.kingdoms.trade.Stall.topics(topics, realm, p, site, role, topic);
        dev.cld.kingdoms.trade.Steward.topics(topics, p, site, role, topic);
        dev.cld.kingdoms.war.Envoy.topics(topics, p, site, role, topic);
        dev.cld.kingdoms.quest.Ranks.topics(topics, realm, p, site, role, topic);
        Street.topics(topics, realm, p, site, street);
        dev.cld.kingdoms.trade.Inn.topics(topics, street, topic);
        if (topic.equals("hello")) {
            MutableComponent seen = Street.greet(realm, p, site, k, data, role);
            if (seen != null) text.append(" ").append(seen);
            MutableComponent present = Favor.present(level, realm, p, site, k, data, role);
            if (present != null) text.append(" ").append(present);
        }
        topics.add("place");
        topics.add("few");
        topics.add("needs");
        topics.add("law");
        boolean hasRuin = false;
        for (Site s : realm.sites) if (s.kingdom == k.id && s.type == SiteType.RUIN) hasRuin = true;
        if (hasRuin) topics.add("ruins");
        if (Cfg.MOVE_IN.get() && !offerMove) topics.add("move");
        int debt = realm.debt(p.getUUID(), k.id);
        if (debt > 0) topics.add("pay");
        if (debt > 0 && Residents.RULER.equals(role)) topics.add("pardon");
        Component job = data.getJob() == null ? Component.translatable("cld_kingdoms.talk.no_job")
                : Component.translatable(data.getJob().getJobRegistryEntry().getTranslationKey());
        LAST = text;
        LAST_TOPICS = List.copyOf(topics);
        Net.send(p, new Net.TalkOpen(entityId, Component.literal(data.getName()), job, text, debt, topics));
    }

    // о нуждах житель только рассказывает: помогать или нет, решает игрок
    private static MutableComponent needs(IColony colony, boolean en) {
        List<ItemStack> want = new ArrayList<>();
        outer:
        for (IBuilding b : colony.getServerBuildingManager().getBuildings().values()) {
            if (!(b instanceof AbstractBuilding ab)) continue;
            List<Integer> ids = new ArrayList<>();
            ids.add(-1);
            for (ICitizenData c : b.getAllAssignedCitizen()) ids.add(c.getId());
            for (int id : ids) {
                for (IRequest<?> req : ab.getOpenRequests(id)) {
                    List<ItemStack> shown = req.getDisplayStacks();
                    if (shown.isEmpty() || shown.get(0).isEmpty()) continue;
                    ItemStack st = shown.get(0);
                    boolean dup = false;
                    for (ItemStack w : want) if (ItemStack.isSameItem(w, st)) dup = true;
                    if (!dup) want.add(st);
                    if (want.size() >= 4) break outer;
                }
            }
        }
        if (want.isEmpty()) return Component.translatable("cld_kingdoms.talk.needs.none", Cfg.GROWTH_DAYS.get());
        MutableComponent list = Component.empty();
        for (int i = 0; i < want.size(); i++) {
            if (i > 0) list.append(", ");
            list.append(want.get(i).getHoverName().copy().withStyle(ChatFormatting.YELLOW));
        }
        return Component.translatable("cld_kingdoms.talk.needs.list", list);
    }

    // почему житель не пойдёт в колонию игрока, null если согласен
    private static String moveRefusal(ServerPlayer p, Realm realm, Site site, ICitizenData data, String role) {
        if (!Cfg.MOVE_IN.get()) return "stranger";
        if (role != null) return "role";
        if (data.isChild()) return "child";
        if (data.getJob() != null && data.getJob().isGuard()) return "guard";
        if (realm.debt(p.getUUID(), site.kingdom) > 0) return "debt";
        IColony own = IColonyManager.getInstance().getIColonyByOwner(p.serverLevel(), p);
        if (own == null || Realms.isNpcColony(own.getID())) return "no_colony";
        if (own.getCitizenManager().getCurrentCitizenCount() >= own.getCitizenManager().getMaxCitizens()) return "no_room";
        if (Law.emeralds(p) < moveFee(realm, p, site)) return "no_money";
        return null;
    }

    // друзьям поселения переезд жителя дешевле (ответ 71)
    private static int moveFee(Realm realm, ServerPlayer p, Site site) {
        return dev.cld.kingdoms.quest.Quests.price(realm, p.getUUID(), site, Cfg.MOVE_FEE.get());
    }

    private static void move(ServerPlayer p, IColony from, ICitizenData data, int fee) {
        IColony own = IColonyManager.getInstance().getIColonyByOwner(p.serverLevel(), p);
        if (own == null) return;
        Law.take(p, fee);
        ICitizenData n = own.getCitizenManager().createAndRegisterCivilianData();
        n.setGender(data.isFemale());
        n.setName(data.getName());
        n.getCitizenSkillHandler().init(own, null, null, n.getRandom());
        from.getCitizenManager().removeCivilian(data);
        own.getCitizenManager().markDirty();
        from.getCitizenManager().markDirty();
    }

    // раз в секунду: надпись при входе на землю поселения и при выходе
    public static void tick(ServerLevel level, Realm realm) {
        if (level.getGameTime() % 20 != 0 || realm.sites.isEmpty()) return;
        for (ServerPlayer p : level.players()) {
            Site s = realm.at(p.getX(), p.getZ());
            int now = s == null ? -1 : s.id;
            Integer was = WHERE.put(p.getUUID(), now);
            if (was == null) was = -1;
            // место ещё не открыто, а игрок уже стоит на его земле (зашёл в мир здесь или его сюда перенесли)
            boolean fresh = s != null && !s.discovered;
            if (was == now && !fresh) continue;
            if (s != null) {
                Kingdom k = realm.kingdomOf(s);
                Law.sync(p, realm, k.id);
                if (Cfg.TITLES.get()) {
                    title(p, Component.literal(s.name).withStyle(ChatFormatting.GOLD),
                            Component.translatable("cld_kingdoms.border.in", Component.translatable("cld_kingdoms.type." + s.type.key), k.name));
                }
                if (!s.discovered) {
                    s.discovered = true;
                    realm.setDirty();
                    dev.cld.kingdoms.net.Net.syncMap(level.getServer());
                    p.sendSystemMessage(Component.translatable("cld_kingdoms.border.found", Component.translatable("cld_kingdoms.type." + s.type.key), s.name, k.name)
                            .withStyle(ChatFormatting.YELLOW));
                }
                int debt = realm.debt(p.getUUID(), k.id);
                if (debt >= Cfg.WANTED_DEBT.get()) p.sendSystemMessage(Component.translatable("cld_kingdoms.law.wanted_here", debt).withStyle(ChatFormatting.RED));
            } else if (Cfg.TITLES.get()) {
                Site old = realm.site(was);
                if (old != null) title(p, Component.empty(), Component.translatable("cld_kingdoms.border.out", old.name));
            }
        }
        WHERE.keySet().removeIf(id -> level.getServer().getPlayerList().getPlayer(id) == null);
    }

    private static void title(ServerPlayer p, Component title, Component sub) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 20));
        p.connection.send(new ClientboundSetSubtitleTextPacket(sub));
        p.connection.send(new ClientboundSetTitleTextPacket(title));
    }
}
