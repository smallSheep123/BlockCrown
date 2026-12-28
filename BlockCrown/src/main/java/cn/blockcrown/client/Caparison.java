package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.Soldier;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.animal.horse.Horse;

/**
 * The cloth is a visual part of the rider's issued outfit. Never equip
 * a real item: no animal armour, inventory, death drop or attribute change.
 * A horse that changes riders immediately presents the correct colours.
 */
final class Caparison extends RenderLayer<Horse,HorseModel<Horse>> {
    private static final RenderType SHEET=RenderType.entityCutoutNoCull(BlockCrown.id("textures/entity/drapery.png"));
    private static final int IVORY=19,LEATHER=16,BRASS=4;
    private final ModelPart[] styles=new ModelPart[20];
    private final Frame frame;
    private static final class Frame extends HorseModel<Horse>{
        Frame(EntityModelSet models){super(models.bakeLayer(ModelLayers.HORSE_ARMOR));}
        void place(PoseStack pose,Horse horse,float phase,float step,float partial,float age,float yaw,float pitch){
            prepareMobModel(horse,phase,step,partial);
            // Adult body height is restored after the foal adjustment in prepareMobModel.
            setupAnim(horse,phase,step,age,yaw,pitch);
            body.translateAndRotate(pose);
        }
    }
    Caparison(RenderLayerParent<Horse,HorseModel<Horse>> renderer,EntityModelSet models){
        super(renderer);
        frame=new Frame(models);
    }
    private static ModelPart weave(int dye,boolean detailed){
        var b=new Regalia.Shape();
        // The breast bib and both quarters hang below the girth. Leave the
        // throat, reins, stirrups, croup and dock of the tail clear.
        b.box(dye,-5.21f,-7.9f,-17.32f,10.42f,9.96f,.36f);
        b.box(IVORY,-5.26f,1.46f,-17.42f,10.52f,.6f,.49f);
        b.box(LEATHER,-5.26f,-5f,-17.49f,10.52f,1.15f,.46f);
        if(detailed)b.rot(BRASS,-1.03f,-5.48f,-17.77f,2.06f,2.06f,.56f,0,0,.7854f);
        if(detailed)b.box(dye,-5.27f,-8.31f,-3.1f,10.54f,.39f,7.9f);
        if(detailed)b.box(dye,-5.27f,-8.3f,-16.98f,10.54f,.38f,5.94f);
        for(int d:new int[]{-1,1}){
            float x=d*5.13f;
            b.box(dye,x-.21f,-8.18f,-17.11f,.42f,10.97f,5.94f);
            b.box(IVORY,x-.28f,2.12f,-17.16f,.56f,.75f,6.06f);
            if(detailed)b.box(LEATHER,x-.29f,-4.98f,-17.25f,.58f,1.12f,6.14f);
            b.box(dye,x-.21f,-8.16f,-3.14f,.42f,12.26f,7.97f);
            b.box(IVORY,x-.28f,3.45f,-3.2f,.56f,.8f,8.1f);
            if(detailed)b.box(LEATHER,x-.26f,-5.56f,-3.15f,.52f,.85f,8.02f);
            b.box(IVORY,x-.27f,-3.46f,-.12f,.54f,4.86f,1.57f);
            if(detailed)b.rot(IVORY,x-.27f,-.32f,-.17f,.54f,1.7f,1.7f,.7854f,0,0);
            if(detailed)b.rot(BRASS,x-.33f,-4.28f,-.78f,.66f,2.9f,2.9f,.7854f,0,0);
        }
        return b.bake();
    }
    @Override public void render(PoseStack pose,MultiBufferSource buffers,int light,Horse horse,
            float phase,float step,float partial,float age,float yaw,float pitch){
        if(!Regalia.RAISED||horse.isBaby()||horse.isInvisible()||!horse.getArmor().isEmpty()||
            !(horse.getFirstPassenger() instanceof Soldier rider)||rider.occupation()!=0||rider.unitClass()!=3||
            !rider.equipped()||rider.captain()||rider.face()>=8)return;
            double distance=Minecraft.getInstance().getEntityRenderDispatcher().distanceToSqr(horse);
        if(distance>42*42)return;
        // Keep both coloured skirts, ivory trim, breast and badge at a
        // distance. Omit sub-pixel clasps, saddle inserts and leather piping.
        boolean detailed=distance<23*23;
        int side=rider.side(),slot=(side>=0&&side<=8?side:9)+(detailed?0:10);
        var mesh=styles[slot];
        if(mesh==null)styles[slot]=mesh=weave(Regalia.clothFor(side),detailed);
        pose.pushPose();
        try{
            frame.place(pose,horse,phase,step,partial,age,yaw,pitch);
            mesh.render(pose,buffers.getBuffer(SHEET),light,OverlayTexture.NO_OVERLAY);
        }finally{pose.popPose();}
    }
}
