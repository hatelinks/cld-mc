package dev.cld.kingdoms.trade;

import dev.cld.kingdoms.Cfg;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// Алмазные вещи на обычном верстаке по настройке diamond_on_table.
// Датапак cld_diamond с Create убирает ванильные рецепты, тут они возвращаются без перезагрузки данных.
public final class Bench {
    private static final String[] NAMES = {"pickaxe", "axe", "shovel", "hoe", "sword", "helmet", "chestplate", "leggings", "boots"};
    private static final Item[] ITEMS = {Items.DIAMOND_PICKAXE, Items.DIAMOND_AXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_HOE, Items.DIAMOND_SWORD,
            Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS};
    private static final String[][] ROWS = {{"DDD", " S ", " S "}, {"DD", "DS", " S"}, {"D", "S", "S"}, {"DD", " S", " S"}, {"D", "D", "S"},
            {"DDD", "D D"}, {"D D", "DDD", "DDD"}, {"DDD", "D D", "D D"}, {"D D", "D D"}};

    private Bench() {}

    private static ResourceLocation id(int i) { return ResourceLocation.fromNamespaceAndPath("cld_kingdoms", "bench/diamond_" + NAMES[i]); }

    // раз в секунду: рецепты пропадают после /reload, а настройку меняют на ходу
    public static void tick(MinecraftServer server) {
        var rm = server.getRecipeManager();
        boolean has = rm.byKey(id(0)).isPresent();
        // без Create ванильные рецепты и так на месте
        boolean want = Cfg.DIAMOND_TABLE.get() && rm.byKey(ResourceLocation.withDefaultNamespace("diamond_pickaxe")).isEmpty();
        if (has == want) return;
        List<RecipeHolder<?>> all = new ArrayList<>();
        for (RecipeHolder<?> h : rm.getRecipes()) if (!h.id().getNamespace().equals("cld_kingdoms") || !h.id().getPath().startsWith("bench/")) all.add(h);
        if (want) for (int i = 0; i < ITEMS.length; i++) {
            var key = i < 5 ? Map.of('D', Ingredient.of(Items.DIAMOND), 'S', Ingredient.of(Items.STICK)) : Map.of('D', Ingredient.of(Items.DIAMOND));
            all.add(new RecipeHolder<>(id(i), new ShapedRecipe("", CraftingBookCategory.EQUIPMENT, ShapedRecipePattern.of(key, ROWS[i]), new ItemStack(ITEMS[i]))));
        }
        rm.replaceRecipes(all);
        server.getPlayerList().broadcastAll(new ClientboundUpdateRecipesPacket(rm.getOrderedRecipes()));
    }
}
