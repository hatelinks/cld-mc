package dev.cld.kingdoms.client;

import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.squad.Soldier;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;

// Воин державы рисуется обычной фигурой человека в доспехах, цвет накидки по народу даёт крашеная кожа.
public final class SoldierRenderer extends HumanoidMobRenderer<Soldier, HumanoidModel<Soldier>> {
    private static final ResourceLocation SKIN = ResourceLocation.fromNamespaceAndPath(KingdomsMod.NS, "textures/entity/soldier.png");

    public SoldierRenderer(EntityRendererProvider.Context ctx) {
        // модель игрока: у неё есть второй слой одежды, на нём накидки и плащи
        super(ctx, new net.minecraft.client.model.PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), ctx.getModelManager()));
    }

    @Override
    public ResourceLocation getTextureLocation(Soldier s) {
        ResourceLocation own = dev.cld.kingdoms.client.skin.Skins.soldier(s);
        return own != null ? own : SKIN;
    }
}
