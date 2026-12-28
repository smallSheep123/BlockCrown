package cn.blockcrown.client;

import cn.blockcrown.SiegeCart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Compact field furniture. All panels share the armour cloth atlas and
 * one baked part per piece. The camp has no decoration-only ticking mobs. */
final class CampRenderer {
    private final ModelPart cloth,rack,horn;
    CampRenderer(){
        var tent=new Regalia.Shape();
        for(int side:new int[]{-1,1}){
            for(int z=-2;z<2;z++){
                float at=z*12;
                // Each sloping panel stays inside one cloth swatch.
                for(int i=0;i<2;i++){
                    float x=side*(4.9f+i*9.8f),y=26.3f-i*15.5f;
                    tent.rot(z==0||z==-2?7:19,x-.7f,y-9.31f,at,1.4f,18.62f,12,0,0,side*.564f);
                    if(z!=0)tent.rot(5,x+side*.75f-.42f,y-9.25f,at+.85f,.84f,18.5f,1.3f,0,0,side*.564f);
                }
                tent.box(5,side*19.6f-1,0,at,2,3.8f,12);
                if(z!=0)tent.box(15,side*20.5f-.81f,-.3f,at+.38f,1.62f,6,1.62f);
            }
            // Rolled entrance flap and embroidered lower trim at each end.
            for(int z:new int[]{-23,23}){
                tent.rot(14,side*12.4f-3.4f,3,z-.85f,6.8f,16,1.7f,0,0,side*.34f);
                tent.rot(16,side*12.8f-3.75f,8.6f,z-1.1f,7.5f,1.7f,2.2f,0,0,side*.34f);
                tent.box(6,side*6.5f-1,0,z-1,2,23.1f,2);
                tent.box(18,side*6.5f-1.2f,19,z-1.2f,2.4f,2.5f,2.4f);
                tent.box(7,side*3.7f-3.8f,21,z-.9f,7.6f,5,1.8f);
                tent.box(7,side*2.3f-2.4f,26,z-.88f,4.8f,3.8f,1.76f);
                tent.box(7,side*1.2f-1.35f,29.8f,z-.85f,2.7f,3,1.7f);
            }
            tent.box(15,-1,33,side==1?0:-26,2,2.45f,26);
            tent.box(3,-1.28f,32.75f,side*25-1.5f,2.56f,3,3);
        }
        // A groundsheet and a rolled blanket are also visible through the doorway.
        for(int z=-1;z<=1;z++)tent.box(14,-5,.12f,z*10-5,10,1.32f,10);
        tent.box(5,-5,1.42f,10,10,2.71f,5);
        cloth=tent.bake();

        var frame=new Regalia.Shape();var call=new Regalia.Shape();
        for(int sign:new int[]{-1,1}){
            frame.box(15,sign*10-1,0,-1,2,26,2);
            frame.box(3,sign*10-1.26f,18,-1.26f,2.52f,2.18f,2.52f);
            frame.box(16,sign*10-1.14f,0,-7,2.28f,2,14);
            frame.rot(15,sign*10-.6f,1,-4,1.2f,9,1.2f,-.72f,0,0);
            call.box(5,sign*4.8f-.45f,12,-.53f,.9f,11,1.06f);
        }
        frame.box(15,-13,22,-1.25f,26,2.5f,2.5f);
        frame.box(18,-2,22.6f,-1.6f,4,1.3f,3.2f);
        call.rot(19,-7,11,-1.15f,6,2.32f,2.3f,0,0,-.37f);
        call.rot(19,-2,10,-1.53f,5.5f,3.1f,3.06f,0,0,.11f);
        call.rot(19,2.6f,10.15f,-2.3f,4,4.6f,4.6f,0,0,.41f);
        call.rot(18,5.5f,10.03f,-2.86f,1.51f,5.72f,5.72f,0,0,.41f);
        call.rot(3,6.58f,11,-1.9f,.37f,4.06f,3.8f,0,0,.41f);
        call.rot(18,-7.6f,12.1f,-1.3f,1.3f,2.6f,2.6f,0,0,-.37f);
        rack=frame.bake();horn=call.bake();
    }
    void render(SiegeCart actor,float yaw,PoseStack stack,VertexConsumer out,int light){
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-yaw));
        int overlay=OverlayTexture.NO_OVERLAY;
        if(actor.cargo()==SiegeCart.CANVAS)cloth.render(stack,out,light,overlay);
        else{
            rack.render(stack,out,light,overlay);
            if(actor.stones()>0)horn.render(stack,out,light,overlay);
        }
        stack.popPose();
    }
}
