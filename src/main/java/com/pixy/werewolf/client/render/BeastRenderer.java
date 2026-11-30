package com.pixy.werewolf.client.render;

import com.pixy.werewolf.PixyWerewolf;
import com.pixy.werewolf.entity.WerewolfBeastEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.util.Identifier;

public class BeastRenderer extends MobEntityRenderer<WerewolfBeastEntity, BeastRenderState, BeastModel> {
    private static final Identifier TEXTURE = PixyWerewolf.id("textures/entity/werewolf_beast.png");

    public BeastRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new BeastModel(ctx.getPart(BeastModel.LAYER)), 0.9f);
    }

    @Override
    public BeastRenderState createRenderState() { return new BeastRenderState(); }

    @Override
    public void updateRenderState(WerewolfBeastEntity entity, BeastRenderState state, float tickProgress) {
        super.updateRenderState(entity, state, tickProgress);
        state.attack = entity.getHandSwingProgress(tickProgress);
    }

    @Override
    public Identifier getTexture(BeastRenderState state) { return TEXTURE; }
}
