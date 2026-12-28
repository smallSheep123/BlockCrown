package cn.blockcrown.client;

import cn.blockcrown.SiegeCart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Four spoked wheels on two fixed axles. All three loads and the chassis
 * share the rig's existing wood, linen and iron swatches and one draw buffer. */
final class WagonRenderer {
    private final ModelPart cart,wheel,cloth,grain,iron;
    WagonRenderer(){
        var frame=new Regalia.Shape();
        var rim=new Regalia.Shape();
        var arch=new Regalia.Shape();
        var sacks=new Regalia.Shape();
        var ingots=new Regalia.Shape();
        for(int i=0;i<10;i++){
            float a=(float)(i*Math.PI/5),y=(float)Math.cos(a),z=(float)Math.sin(a);
            rim.rot(15,-1,3.6f*y-3.6f,3.6f*z-.64f,2,7.2f,1.28f,a,0,0);
            rim.rot(5,-1.45f,7.25f*y-.82f,7.25f*z-2.5f,2.9f,1.64f,5,a,0,0);
            rim.rot(3,-1.57f,8.25f*y-.45f,8.25f*z-2.8f,3.14f,.9f,5.6f,a,0,0);
        }
        rim.box(16,-2.5f,-2.25f,-2.25f,5,4.5f,4.5f);
        rim.box(18,-3,-1.4f,-1.4f,6,2.8f,2.8f);
        for(int n=-1;n<=1;n++){
            for(int p=-2;p<=2;p++)frame.box(p%2==0?15:6,p*5-2.5f,11,n*14-7,5,1.6f,14);
            for(int sign:new int[]{-1,1}){
                int edge=sign*12;
                frame.box(5,edge-1.25f,9,n*14-7,2.5f,3,14);
                frame.box(15,edge-.8f,13,n*14-7,.16f+1.5f,4,14);
                frame.box(6,edge-.8f,17.45f,n*14-7,1.66f,3.2f,14);
                frame.box(16,edge-1.4f,10,n*19-1,2.8f,12.5f,2);
                frame.box(3,edge-1.55f,19,n*19-1.1f,3.1f,2.1f,2.2f);
                frame.box(18,edge-1.7f,13.6f,n*19-.75f,3.4f,1.5f,1.5f);
                if(n==0)continue;
                frame.box(5,sign*6-6,12,n*20-1,12,6,2);
                frame.box(3,sign*8-9,7,n*14-1.5f,18,3,3);
                frame.box(15,sign*10-1,12.4f,(n+1)*9+19,2,2,18);
                frame.box(16,sign*10-1.15f,12.2f,(n+1)*9+32,2.3f,2.4f,2);
            }
            // Bowed linen tilt with contrasting woven bindings.
            for(int panel=-2;panel<=2;panel++){
                float a=panel*.63f,x=(float)Math.sin(a),y=(float)Math.cos(a);
                arch.rot(n==0?14:19,12*x-4.1f,24+12*y-.85f,n*11-10,8.2f,1.7f,11,0,0,-a);
                arch.rot(8,13*x-4.2f,24+13*y-.75f,n*14-6,8.4f,1.5f,1.75f,0,0,-a);
            }
            for(int side:new int[]{-1,1}){
                arch.box(14,side*11-1.35f,18,n*11-10,2.7f,10,11);
                arch.box(8,side*12-1.37f,18,n*14-6,2.74f,10,1.75f);
                arch.box(6,side*10-1,18,n*14-6,2,11,2);
                // Low ties leave a stable platform for a rear archer.
                sacks.box(7,side*5.4f-5,13,n*10-10,10,7.5f,9.8f);
                sacks.box((n+side)%2==0?19:14,side*5.4f-4.3f,19,n*10-9.5f,8.6f,3,8.8f);
                sacks.box(12,side*5.4f-4.6f,21,n*10-5.5f,9.2f,1.4f,1.4f);
                ingots.box(3,side*5.4f-5,13,n*10-10,10,4,9.6f);
                ingots.box(0,side*5.4f-4.5f,17,n*10-10,9,4,9.6f);
                ingots.box(1,side*5.4f-4,21,n*10-10,8,1.2f,9.6f);
            }
            ingots.box(16,-11.5f,21.7f,n*10-6.5f,23,1.5f,2.6f);
            ingots.box(18,-1.5f,22.55f,n*10-6.5f,3,.86f,2.6f);
        }
        frame.box(15,-12,18.3f,13,24,2.6f,6);
        cart=frame.bake();wheel=rim.bake();cloth=arch.bake();grain=sacks.bake();iron=ingots.bake();
    }
    void render(SiegeCart actor,float yaw,float partial,PoseStack poses,VertexConsumer out,int light){
        poses.pushPose();
        poses.mulPose(Axis.YP.rotationDegrees(-yaw));
        int overlay=OverlayTexture.NO_OVERLAY;
        cart.render(poses,out,light,overlay);
        var cargo=switch(actor.cargo()){
            case SiegeCart.SACKS->grain;
            case SiegeCart.BILLETS->iron;
            default->cloth;
        };
        cargo.render(poses,out,light,overlay);
        for(int x=-1;x<=1;x+=2)for(int z=-1;z<=1;z+=2){
            poses.pushPose();poses.translate(x*.965,.54,z*.875);
            poses.mulPose(Axis.XP.rotation(actor.wheel(partial)));
            wheel.render(poses,out,light,overlay);poses.popPose();
        }
        poses.popPose();
    }
}
