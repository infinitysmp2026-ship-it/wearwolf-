package com.pixy.werewolf.client.render;

import com.pixy.werewolf.PixyWerewolf;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;

/**
 * Original four-legged Werewolf Beast model (128x128 texture): long muscular body, heavy shoulders,
 * large head with long snout, hinged lower jaw, fangs, ears, four thick legs with claws, tail.
 * Texture layout is produced by tools/generate_assets.py (keep both in sync).
 */
public class BeastModel extends EntityModel<BeastRenderState> {
    public static final EntityModelLayer LAYER = new EntityModelLayer(PixyWerewolf.id("werewolf_beast"), "main");

    private final ModelPart head, jaw, tail, legFR, legFL, legBR, legBL;

    public BeastModel(ModelPart root) {
        super(root);
        this.head = root.getChild("head");
        this.jaw = head.getChild("jaw");
        this.tail = root.getChild("tail");
        this.legFR = root.getChild("leg_fr");
        this.legFL = root.getChild("leg_fl");
        this.legBR = root.getChild("leg_br");
        this.legBL = root.getChild("leg_bl");
    }

    private static ModelTransform at(float x, float y, float z) {
        return ModelTransform.of(x, y, z, 0f, 0f, 0f);
    }

    public static TexturedModelData getTexturedModelData() {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();

        // torso + raised shoulder hump
        root.addChild("body", ModelPartBuilder.create()
                .uv(0, 0).cuboid(-6f, -6f, -11f, 12f, 12f, 22f)
                .uv(0, 36).cuboid(-7f, -9f, -10f, 14f, 8f, 10f), at(0f, 10f, 0f));

        // head, snout, ears, fangs
        ModelPartData headData = root.addChild("head", ModelPartBuilder.create()
                .uv(70, 0).cuboid(-5f, -5f, -9f, 10f, 10f, 9f)
                .uv(70, 20).cuboid(-3f, -1f, -17f, 6f, 4f, 8f)
                .uv(100, 0).cuboid(-5f, -8f, -3f, 2f, 3f, 2f)
                .uv(108, 0).cuboid(3f, -8f, -3f, 2f, 3f, 2f)
                .uv(100, 20).cuboid(-3f, 3f, -17f, 1f, 2f, 1f)
                .uv(104, 20).cuboid(2f, 3f, -17f, 1f, 2f, 1f), at(0f, 7f, -10f));
        headData.addChild("jaw", ModelPartBuilder.create()
                .uv(70, 34).cuboid(-2.5f, 0f, -15f, 5f, 2f, 14f)
                .uv(100, 24).cuboid(-2.5f, -2f, -15f, 1f, 2f, 1f)
                .uv(104, 24).cuboid(1.5f, -2f, -15f, 1f, 2f, 1f), at(0f, 3f, -1f));

        // legs (thick) with claws
        root.addChild("leg_fr", leg(0, 70, 0, 88), at(-5.5f, 12f, -7f));
        root.addChild("leg_fl", leg(20, 70, 20, 88), at(5.5f, 12f, -7f));
        root.addChild("leg_br", leg(40, 70, 40, 88), at(-5.5f, 12f, 8f));
        root.addChild("leg_bl", leg(60, 70, 60, 88), at(5.5f, 12f, 8f));

        root.addChild("tail", ModelPartBuilder.create()
                .uv(0, 100).cuboid(-2f, -2f, 0f, 4f, 4f, 12f), at(0f, 6f, 11f));

        return TexturedModelData.of(data, 128, 128);
    }

    private static ModelPartBuilder leg(int u, int v, int clawU, int clawV) {
        return ModelPartBuilder.create()
                .uv(u, v).cuboid(-2.5f, 0f, -2.5f, 5f, 12f, 5f)
                .uv(clawU, clawV).cuboid(-2.5f, 10f, -5.5f, 5f, 2f, 3f);
    }

    @Override
    public void setAngles(BeastRenderState s) {
        super.setAngles(s);
        float walk = s.limbSwingAnimationProgress;
        float amp = Math.min(1f, s.limbSwingAmplitude);
        float rad = (float) (Math.PI / 180.0);

        legFR.pitch = (float) Math.cos(walk * 0.6662f) * 1.3f * amp;
        legBL.pitch = legFR.pitch;
        legFL.pitch = (float) Math.cos(walk * 0.6662f + Math.PI) * 1.3f * amp;
        legBR.pitch = legFL.pitch;

        head.yaw = s.relativeHeadYaw * rad;
        head.pitch = s.pitch * rad;

        float breathe = (float) Math.sin(s.age * 0.08f);
        head.pitch += breathe * 0.03f + amp * 0.12f;                       // head lowers while running
        float atk = (float) Math.sin(Math.min(1f, s.attack) * Math.PI);    // 0 -> 1 -> 0 during the swing
        jaw.pitch = 0.08f + Math.max(0f, breathe) * 0.06f + atk * 0.75f;   // jaw opens when biting
        head.pitch += atk * 0.35f;

        tail.pitch = -0.6f + amp * 0.35f;
        tail.yaw = (float) Math.sin(s.age * 0.12f) * 0.2f + (float) Math.sin(walk * 0.6662f) * 0.35f * amp;
    }
}
