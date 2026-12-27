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
        super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER)), 0.5f);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), ctx.getModelManager()));
    }

    @Override
    public ResourceLocation getTextureLocation(Soldier s) { return SKIN; }
}
