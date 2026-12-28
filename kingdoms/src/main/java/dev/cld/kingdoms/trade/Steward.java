package dev.cld.kingdoms.trade;

import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.Rank;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.Words;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import java.util.ArrayList;
import java.util.List;
import net.machiavelli.minecolonytax.TaxConfig;
import net.machiavelli.minecolonytax.TaxManager;
import net.machiavelli.minecolonytax.WarSystem;
import net.machiavelli.minecolonytax.data.WarData;
import net.machiavelli.minecolonytax.permissions.TaxPermissionManager;
import net.machiavelli.minecolonytax.raid.RaidManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// подать своей колонии через банкира вместо команд чата War n Taxes (ответ 97 анкеты механик)
public final class Steward {
    private Steward() {}

    // колонии, где игрок хозяин или управляющий с правом брать подать
    private static List<IColony> mine(ServerPlayer p) {
        List<IColony> out = new ArrayList<>();
        for (IColony c : IMinecoloniesAPI.getInstance().getColonyManager().getAllColonies()) {
            Rank r = c.getPermissions().getRank(p.getUUID());
            if (r == null || !r.isColonyManager()) continue;
            boolean owner = r.equals(c.getPermissions().getRankOwner());
            boolean officer = owner || r.equals(c.getPermissions().getRankOfficer());
            if (TaxPermissionManager.canPlayerClaimTax(c.getID(), p.getUUID(), owner, officer)) out.add(c);
        }
        return out;
    }

    private static boolean busy(IColony c) {
        if (RaidManager.getActiveRaidForColony(c.getID()) != null || WarSystem.ACTIVE_WARS.get(c.getID()) != null) return true;
        for (WarData w : WarSystem.ACTIVE_WARS.values()) if (w.getAttackerColony() != null && w.getAttackerColony().getID() == c.getID()) return true;
        return false;
    }

    public static void topics(List<String> topics, ServerPlayer p, Site site, String role, String topic) {
        if (!Cfg.STEWARD.get() || !Bank.here(site, role) || mine(p).isEmpty()) return;
        topics.add("col");
        if (topic.startsWith("col")) {
            topics.add("col_take");
            topics.add("col_pay");
        }
    }

    public static MutableComponent ask(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, String role) {
        List<IColony> mine = mine(p);
        if (!Cfg.STEWARD.get() || !Bank.here(site, role) || mine.isEmpty()) return Component.translatable("cld_kingdoms.talk.col.none");
        int day = (int) (level.getDayTime() / 24000L);
        MutableComponent out = Component.literal("");
        switch (topic) {
            case "col_take" -> {
                int got = 0;
                for (IColony c : mine) {
                    if (busy(c)) {
                        out.append(Component.translatable("cld_kingdoms.talk.col.busy", c.getName())).append(" ");
                        continue;
                    }
                    if (TaxManager.getStoredTaxForColony(c) > 0) got += TaxManager.claimTax(c);
                }
                if (got <= 0) return out.append(Component.translatable("cld_kingdoms.talk.col.nothing"));
                Item coin = BuiltInRegistries.ITEM.get(ResourceLocation.parse(TaxConfig.getCurrencyItemName()));
                if (coin == Items.EMERALD && Cfg.BANK.get()) {
                    // изумруды сразу на счёт: банкир для того и нужен
                    int sum = Bank.balance(realm, p.getUUID(), day) + got;
                    realm.flags.put(p.getUUID() + "|bank", sum);
                    realm.setDirty();
                    out.append(Component.translatable("cld_kingdoms.talk.col.banked", Words.emeralds(got), Words.emeralds(sum)));
                } else {
                    Item give = coin == Items.AIR ? Items.EMERALD : coin;
                    for (int left = got; left > 0; left -= 64) p.getInventory().placeItemBackInInventory(new ItemStack(give, Math.min(64, left)));
                    out.append(Component.translatable("cld_kingdoms.talk.col.paid", got, new ItemStack(give).getHoverName()));
                }
                Quests.sync(p);
                return out;
            }
            case "col_pay" -> {
                int paid = 0;
                for (IColony c : mine) {
                    int debt = -TaxManager.getStoredTaxForColony(c);
                    if (debt <= 0) continue;
                    // сначала со счёта, потом из кошеля
                    int acc = Cfg.BANK.get() ? Bank.balance(realm, p.getUUID(), day) : 0;
                    int fromAcc = Math.min(acc, debt), fromBag = Math.min(Law.emeralds(p), debt - fromAcc);
                    if (fromAcc + fromBag <= 0) continue;
                    if (fromAcc > 0) realm.flags.put(p.getUUID() + "|bank", acc - fromAcc);
                    if (fromBag > 0) Law.take(p, fromBag);
                    paid += TaxManager.payTaxDebt(c, fromAcc + fromBag);
                }
                realm.setDirty();
                Quests.sync(p);
                return Component.translatable(paid > 0 ? "cld_kingdoms.talk.col.debt_paid" : "cld_kingdoms.talk.col.no_debt", Words.emeralds(paid));
            }
            default -> {
                for (IColony c : mine) {
                    int tax = TaxManager.getStoredTaxForColony(c);
                    out.append(Component.translatable(tax >= 0 ? "cld_kingdoms.talk.col.line" : "cld_kingdoms.talk.col.line_debt", c.getName(), Math.abs(tax))).append(" ");
                }
                return out.append(Component.translatable("cld_kingdoms.talk.col.hint"));
            }
        }
    }
}
