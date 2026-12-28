package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.SiegeCart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

final class SiegeCartRenderer extends EntityRenderer<SiegeCart> {
    private static final ResourceLocation CLOTH=BlockCrown.id("textures/entity/drapery.png");
    private final ModelPart frame,wheel,beam;
    private final WagonRenderer wagon=new WagonRenderer();
    private TideRenderer coast;
    private EngineRenderer artillery;
    private DropRing warning;
    private CampRenderer bivouac;
    SiegeCartRenderer(EntityRendererProvider.Context context){
        super(context);shadowRadius=1.6f;
        Regalia.Shape oak=new Regalia.Shape(),iron=new Regalia.Shape(),log=new Regalia.Shape();
        for(int sign:new int[]{-1,1}){
            // Grab rail at chest height, above the wheel and clear of the
            // draw-beam. A file escorts each side of the rolling carriage.
            for(int z=-30;z<30;z+=20)oak.box(15,sign*22-1,17,z,2,2,20);
            for(int z=-22;z<=22;z+=22){
                oak.box(5,sign*19-4,16.7f,z-1.3f,8,2.6f,2.6f);
                oak.box(3,sign*22-1.45f,16.55f,z-1.7f,2.9f,2.9f,3.4f);
            }
            for(int n=-1;n<=1;n++){
                oak.box(15,sign*17-2,9,n*21-11,4,4,22);
                oak.box(5,sign*15-2,10,n*22-2,4,28,4);
                oak.box(3,sign*15-2.5f,14,n*22-2.5f,5,3,5);
                oak.box(3,sign*15-2.5f,32,n*22-2.5f,5,3,5);
                oak.rot(15,sign*10-12,39,n*23-12,24,4,24,0,0,sign*-.47f);
                oak.rot(n==0?5:16,sign*10-12,41,n*23-12,24,2,24,0,0,sign*-.47f);
                if(n!=0)oak.rot(3,sign*10-12.85f,42.4f,n*24-1,25.7f,1.7f,3,0,0,sign*-.47f);
                oak.box(15,-17,33,n*22-1,34,3,3);
                if(n!=0){
                    oak.rot(3,sign*7-1,21,n*20-1,2,14,2,0,0,sign*-.21f);
                    oak.box(3,-22,7,n*22-1,44,3,3);
                }
            }
            for(int n:new int[]{-1,1})oak.rot(15,sign*15-1.5f,10,n*10-1.5f,3,30,3,n*.76f,0,0);
        }
        for(int i=0;i<8;i++){
            float a=i*(float)(Math.PI/4);
            float y=(float)Math.cos(a),z=(float)Math.sin(a);
            iron.rot(15,-2,3.7f*y-4,3.7f*z-1,4,8,2,a,0,0);
            iron.rot(3,-2.5f,7.7f*y-1.3f,7.7f*z-3.7f,5,2.6f,7.4f,a,0,0);
        }
        iron.box(18,-3.1f,-2.5f,-2.5f,6.2f,5,5);
        for(int n=-1;n<=1;n++){
            log.box(15,-5.5f,13.5f,n*26-13,11,11,26);
            log.box(3,-6,13,n*26-3,12,12,6);
        }
        log.box(1,-7,12,36,14,14,9);
        log.box(3,-5,14,45,10,10,3);
        log.box(4,-1,15,47,2,8,2);
        frame=oak.bake();wheel=iron.bake();beam=log.bake();
    }
    // Shape bakes against the full 256 × 512 material chart, including the ram.
    @Override public ResourceLocation getTextureLocation(SiegeCart e){return CLOTH;}
    @Override public void render(SiegeCart cart,float yaw,float tick,PoseStack stack,MultiBufferSource source,int light){
        var output=source.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(cart)));
        if(cart.cargo()==SiegeCart.CANVAS||cart.cargo()==SiegeCart.HORN){
            if(bivouac==null)bivouac=new CampRenderer();
            shadowRadius=cart.cargo()==SiegeCart.HORN?.48f:1.24f;
            bivouac.render(cart,yaw,stack,output,light);
            return;
        }
        shadowRadius=cart.cargo()>=SiegeCart.BOULDER?.12f:1.6f;
        if(cart.cargo()>=SiegeCart.CATAPULT){
            if(cart.dropFloor()!=SiegeCart.NO_FLOOR){
                if(warning==null)warning=new DropRing();
                warning.draw(cart,tick,stack,output);
            }
            if(artillery==null)artillery=new EngineRenderer();
            artillery.render(cart,yaw,tick,stack,output,light);
            return;
        }
        if(cart.cargo()>=SiegeCart.SHIP7){
            if(coast==null)coast=new TideRenderer();
            coast.render(cart,yaw,tick,stack,output,light);
            return;
        }
        if(cart.cargo()!=SiegeCart.RAM){
            wagon.render(cart,yaw,tick,stack,output,light);
            super.render(cart,yaw,tick,stack,source,light);
            return;
        }
        frame.render(stack,output,light,OverlayTexture.NO_OVERLAY);
        for(int i:new int[]{-1,1})for(int j:new int[]{-1,1}){
            stack.pushPose();
            stack.translate(i*1.31,.55,j*1.375);
            stack.mulPose(Axis.XP.rotation((float)((cart.zo+(cart.getZ()-cart.zo)*tick)*1.83)));
            wheel.render(stack,output,light,OverlayTexture.NO_OVERLAY);
            stack.popPose();
        }
        stack.pushPose();
        double pull=cart.recoil>0?-.78*Math.sin(Math.PI*(cart.recoil-tick)/13.):0;
        stack.translate(0,-pull*.08,pull);beam.render(stack,output,light,OverlayTexture.NO_OVERLAY);
        stack.popPose();
        super.render(cart,yaw,tick,stack,source,light);
    }
}
