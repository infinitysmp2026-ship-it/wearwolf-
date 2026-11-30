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
 * Original upright humanoid Werewolf (128x128 texture): wolf head with snout and two upright ears,
 * broad shoulders, large arms with paws and claws, strong legs with clawed feet, tail.
 * Texture layout is produced by tools/generate_assets.py (keep both in sync).
 */
public class WerewolfModel extends EntityModel<WerewolfRenderState> {
    public static final EntityModelLayer LAYER = new EntityModelLayer(PixyWerewolf.id("werewolf_body"), "main");

    private final ModelPart head, body, rightArm, leftArm, rightLeg, leftLeg, tail;

    public WerewolfModel(ModelPart root) {
        super(root);
        this.head = root.getChild("head");
        this.body = root.getChild("body");
        this.rightArm = root.getChild("right_arm");
        this.leftArm = root.getChild("left_arm");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
        this.tail = root.getChild("tail");
    }

    private static ModelTransform at(float x, float y, float z) {
        return ModelTransform.of(x, y, z, 0f, 0f, 0f);
    }

    public static TexturedModelData getTexturedModelData() {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();

        root.addChild("head", ModelPartBuilder.create()
                .uv(0, 0).cuboid(-4f, -8f, -4f, 8f, 8f, 8f)
                .uv(32, 0).cuboid(-2f, -3f, -8f, 4f, 3f, 4f)       // snout
                .uv(48, 0).cuboid(-4f, -11f, -2f, 2f, 3f, 1f)      // left ear
                .uv(56, 0).cuboid(2f, -11f, -2f, 2f, 3f, 1f),      // right ear
                at(0f, -1f, 0f));

        root.addChild("body", ModelPartBuilder.create()
                .uv(0, 16).cuboid(-5f, -12f, -3f, 10f, 12f, 6f)
                .uv(32, 16).cuboid(-6f, -13f, -3.5f, 12f, 4f, 7f), // shoulders
                at(0f, 12f, 0f));

        root.addChild("right_arm", arm(0, 36, 40, 36), at(-8.5f, 2f, 0f));
        root.addChild("left_arm", arm(20, 36, 66, 36), at(8.5f, 2f, 0f));

        root.addChild("right_leg", leg(0, 64, 40, 64), at(-3f, 12f, 0f));
        root.addChild("left_leg", leg(20, 64, 66, 64), at(3f, 12f, 0f));

        root.addChild("tail", ModelPartBuilder.create()
                .uv(92, 0).cuboid(-1.5f, -1.5f, 0f, 3f, 3f, 10f), at(0f, 11f, 3f));

        return TexturedModelData.of(data, 128, 128);
    }

    private static ModelPartBuilder arm(int u, int v, int pawU, int pawV) {
        return ModelPartBuilder.create()
                .uv(u, v).cuboid(-2.5f, -1.5f, -2.5f, 5f, 15f, 5f)
                .uv(pawU, pawV).cuboid(-3f, 13f, -3.5f, 6f, 3f, 7f)
                .uv(0, 58).cuboid(-2.5f, 14f, -5.5f, 1f, 2f, 2f)    // claws
                .uv(0, 58).cuboid(-0.5f, 14f, -5.5f, 1f, 2f, 2f)
                .uv(0, 58).cuboid(1.5f, 14f, -5.5f, 1f, 2f, 2f);
    }

    private static ModelPartBuilder leg(int u, int v, int footU, int footV) {
        return ModelPartBuilder.create()
                .uv(u, v).cuboid(-2.5f, 0f, -2.5f, 5f, 12f, 5f)
                .uv(footU, footV).cuboid(-3f, 10f, -5f, 6f, 2f, 7f)
                .uv(0, 84).cuboid(-2.5f, 10f, -6.5f, 1f, 2f, 2f)  // toe claws
                .uv(0, 84).cuboid(-0.5f, 10f, -6.5f, 1f, 2f, 2f)
                .uv(0, 84).cuboid(1.5f, 10f, -6.5f, 1f, 2f, 2f);
    }

    @Override
    public void setAngles(WerewolfRenderState s) {
        super.setAngles(s);
        float rad = (float) (Math.PI / 180.0);
        float walk = s.limbSwingAnimationProgress;
        float amp = Math.min(1f, s.limbSwingAmplitude);
        float t = s.age;

        head.yaw = s.relativeHeadYaw * rad;
        head.pitch = s.pitch * rad;

        // legs
        rightLeg.pitch = (float) Math.cos(walk * 0.6662f) * 1.4f * amp;
        leftLeg.pitch = (float) Math.cos(walk * 0.6662f + Math.PI) * 1.4f * amp;

        // arms swing opposite to legs; idle: slow breathing sway; running: leaning forward
        float idle = (float) Math.sin(t * 0.067f) * 0.05f;
        rightArm.pitch = (float) Math.cos(walk * 0.6662f + Math.PI) * 1.2f * amp;
        leftArm.pitch = (float) Math.cos(walk * 0.6662f) * 1.2f * amp;
        rightArm.roll = 0.08f + idle;
        leftArm.roll = -0.08f - idle;
        body.pitch = amp * 0.18f;
        head.pitch += amp * 0.1f;

        // punch: right arm drives forward, torso twists into it, left arm guards
        float swing = s.attack;
        if (swing > 0f) {
            float sw = (float) Math.sin(swing * Math.PI);
            body.yaw = (float) Math.sin(Math.sqrt(swing) * Math.PI * 2f) * 0.35f;
            rightArm.pitch = -1.6f * sw - 0.3f * sw;
            rightArm.yaw = -body.yaw * 0.5f;
            leftArm.pitch = -0.5f * sw;
            head.yaw += body.yaw * -0.4f;
        }

        tail.pitch = -0.4f + amp * 0.5f;
        tail.yaw = (float) Math.sin(t * 0.1f) * 0.15f + (float) Math.sin(walk * 0.6662f) * 0.3f * amp;
    }
}
