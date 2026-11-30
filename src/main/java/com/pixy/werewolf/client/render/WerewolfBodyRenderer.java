package com.pixy.werewolf.client.render;

import com.pixy.werewolf.PixyWerewolf;
import com.pixy.werewolf.entity.WerewolfBodyEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.util.Identifier;

/** Renders the Werewolf body that replaces a transformed player's appearance. */
public class WerewolfBodyRenderer extends MobEntityRenderer<WerewolfBodyEntity, WerewolfRenderState, WerewolfModel> {
    private static final Identifier TEXTURE = PixyWerewolf.id("textures/entity/pixy_werewolf.png");

    public WerewolfBodyRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new WerewolfModel(ctx.getPart(WerewolfModel.LAYER)), 0.6f);
    }

    @Override
    public WerewolfRenderState createRenderState() { return new WerewolfRenderState(); }

    @Override
    public void updateRenderState(WerewolfBodyEntity entity, WerewolfRenderState state, float tickProgress) {
        super.updateRenderState(entity, state, tickProgress);
        state.attack = entity.getHandSwingProgress(tickProgress);
        // hide the body from its own owner in first person (the camera sits inside the head)
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && entity.getOwnerEntityId() == mc.player.getId()
                && mc.options.getPerspective().isFirstPerson()) {
            state.invisible = true;
            state.invisibleToPlayer = true;
        }
    }

    @Override
    public Identifier getTexture(WerewolfRenderState state) { return TEXTURE; }
}
