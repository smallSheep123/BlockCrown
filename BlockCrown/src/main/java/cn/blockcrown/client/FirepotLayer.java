package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.Soldier;
import cn.blockcrown.sim.Motion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;

/** A single clay vessel passes from the hand to the in-flight actor. The
 * grip layer never swaps a weapon, adds an item or attaches to a player. */
final class FirepotLayer extends RenderLayer<Soldier,HumanoidModel<Soldier>> {
    private static final ResourceLocation CLOTH=BlockCrown.id("textures/entity/drapery.png");
    private final Quaternionf wrist=new Quaternionf();
    FirepotLayer(SoldierRenderer parent){super(parent);}

    private static final class Vessel {
        static final ModelPart jar,wick;
        static{
            var jug=new Regalia.Shape();var fire=new Regalia.Shape();
            jug.box(22,-2.7f,-2.7f,-2.7f,5.4f,5.4f,5.4f);
            jug.box(20,-3,-1.9f,-3,6,3.1f,6);
            jug.box(12,-3.09f,.25f,-3.09f,6.18f,.86f,6.18f);
            jug.box(5,-1.32f,2.6f,-1.32f,2.64f,1.45f,2.64f);
            jug.box(23,-1.85f,3.54f,-1.85f,3.7f,.7f,3.7f);
            fire.rot(34,-.7f,4,-.7f,1.4f,2.6f,1.4f,.15f,0,.15f);
            fire.box(14,-.35f,4,-.8f,.8f,1.7f,.6f);
            fire.rot(34,.09f,5.71f,-.42f,.62f,1.31f,.76f,.11f,0,-.36f);
            jar=jug.bake();wick=fire.bake();
        }
    }
    static void vessel(PoseStack pose,VertexConsumer out,int light){
        Vessel.jar.render(pose,out,light,OverlayTexture.NO_OVERLAY);
        Vessel.wick.render(pose,out,0xf000f0,OverlayTexture.NO_OVERLAY);
    }
    @Override public void render(PoseStack pose,MultiBufferSource source,int light,Soldier unit,
                                 float phase,float walk,float partial,float age,float yaw,float pitch){
        if(unit.gesture()!=Motion.HURL||!unit.isAlive()||unit.isInvisible()||unit.isPassenger()||
                !EngineHands.carries(unit.gesture(),unit.gestureTime(age)))return;
        var arm=getParentModel().rightArm;
        pose.pushPose();
        arm.translateAndRotate(pose);
        pose.translate(-1/16.,10.6/16.,-.4/16.);
        pose.mulPose(wrist.rotationZYX(arm.zRot,arm.yRot,arm.xRot).conjugate());
        pose.scale(1,-1,-1);
        vessel(pose,source.getBuffer(RenderType.entityCutoutNoCull(CLOTH)),light);
        pose.popPose();
    }
}
