package cn.blockcrown.client;

import cn.blockcrown.SiegeCart;
import cn.blockcrown.Soldier;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.SiegeBallistics;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/** The swing arm pivots through the rope drum. The counterbeam and winding
 * shaft stay on the bed while the empty spoon is winched back down. */
final class EngineRenderer {
    private final ModelPart bed,arm,wheel,windlass,stone,line;
    private final EngineHands operator=new EngineHands();
    private final Quaternionf rotation=new Quaternionf();
    private static final int OAK=15,DARK=5,CUT=25,ROPE=7,BAND=3,STEEL=1;
    private static final int NO=OverlayTexture.NO_OVERLAY;
    EngineRenderer(){
        var a=new Regalia.Shape();var h=new Regalia.Shape();var tire=new Regalia.Shape();
        var screw=new Regalia.Shape();var shot=new Regalia.Shape();
        var cord=new Regalia.Shape();
        // A low truck with squared iron shoes. The arches leave the sightline
        // through the A-frame and the opening below its padded crossbar clear.
        for(int sign:new int[]{-1,1}){
            float x=sign*11;
            for(int j:new int[]{-1,1}){
                a.box(DARK,x-2,6,j*11-11,4,4,22);
                a.box(OAK,x-1.7f,9.9f,j*11-11,3.4f,.8f,22);
                a.box(BAND,x-2.3f,5.8f,j*15-2,4.6f,5.1f,4);
                a.box(STEEL,x+sign*2.27f-.34f,7.4f,j*15-.66f,.68f,1.3f,1.3f);
                a.rot(DARK,x-1.2f,8.7f,j*7+1,2.4f,20,2.6f,-j*.56f,0,0);
            }
            a.box(OAK,x-1.9f,8,3,3.8f,22,3.8f);
            a.box(BAND,x-2.3f,24.3f,2.7f,4.6f,3.5f,4.4f);
            a.box(CUT,x-1.7f,29.8f,3.2f,3.4f,.67f,3.4f);
            a.box(BAND,x-2.1f,12.7f,-6.6f,4.2f,6,6.2f);
            a.box(STEEL,x+sign*2-1,14,-5.3f,2,3.3f,3.4f);
            a.box(DARK,x-1.7f,10,-20,3.4f,7,3.4f);
            a.box(BAND,x-1.9f,14,-20.2f,3.8f,2.5f,3.8f);
            a.box(OAK,-13,8.5f,sign*20-1.4f,26,2.9f,2.8f);
            a.box(BAND,-16,5.7f,sign*15-1.1f,16,2.4f,2.2f);
            a.box(BAND,0,5.7f,sign*15-1.1f,16,2.4f,2.2f);
            // Twisted skeins along the axle, with alternating highlights.
            for(int m=0;m<6;m++)a.rot(m%2==0?ROPE:23,x*.49f-4.4f,12.35f+m*1.03f,-6,
                    8.8f,1.12f,4.7f,.04f,0,sign*.11f);
            for(int r=0;r<3;r++){
                float dx=sign*(6+r*1.3f);
                a.box(ROPE,dx-.55f,23.8f,2.4f,1.1f,4.7f,5.4f);
            }
        }
        a.box(OAK,-13.5f,24.4f,3,27,3.5f,4);
        a.box(DARK,-5.7f,23.6f,1.5f,11.4f,5.1f,6.3f);
        a.box(22,-4.8f,24.2f,.96f,9.6f,3.8f,.7f);
        a.box(DARK,-12,6.4f,-5.6f,24,3,4.4f);
        for(int i=-2;i<=2;i++)a.box(i%2==0?OAK:DARK,i*3.35f-1.6f,8.4f,7.1f,3.2f,.85f,11.8f);
        // Octagonal iron tyres, wheel hubs and a recessed wedge pin.
        for(int i=0;i<8;i++){
            float a0=i*(float)(Math.PI/4),y=(float)Math.cos(a0),z=(float)Math.sin(a0);
            tire.rot(OAK,-1.1f,y*3-3,z*3-.72f,2.2f,6,1.44f,a0,0,0);
            tire.rot(DARK,-1.32f,y*5.55f-.93f,z*5.55f-2.55f,2.64f,1.86f,5.1f,a0,0,0);
            tire.rot(BAND,-1.55f,y*6.54f-.48f,z*6.54f-2.87f,3.1f,.96f,5.74f,a0,0,0);
        }
        tire.box(CUT,-2,-2,-2,4,4,4);
        tire.box(STEEL,-2.5f,-1,-1,5,2,2);
        screw.box(OAK,-15,-1.2f,-1.2f,30,2.4f,2.4f);
        for(int i=-3;i<=3;i++)screw.box(i%2==0?ROPE:23,i*1.3f-.6f,-1.9f,-1.9f,1.2f,3.8f,3.8f);
        screw.box(BAND,14,-5,-.74f,1.6f,10,1.48f);
        screw.box(DARK,14,4,-.87f,4.3f,1.4f,1.74f);
        screw.box(BAND,-15.6f,-5,-.74f,1.6f,10,1.48f);
        screw.box(DARK,-18.3f,4,-.87f,4.3f,1.4f,1.74f);
        cord.box(ROPE,-.27f,-.27f,0,.54f,.54f,16);
        cord.box(DARK,-.43f,-.43f,.24f,.86f,.86f,.86f);
        // Pivot (0,15.5,-3.5) on the truck. The spoon is hollow on the front.
        h.box(DARK,-1.6f,-4,-1.7f,3.2f,25,3.4f);
        h.box(OAK,-1.3f,9,-1.9f,2.6f,13,.7f);
        for(int yy:new int[]{3,16,19})h.box(yy==16?ROPE:BAND,-1.86f,yy,-2.08f,3.72f,1.65f,4.2f);
        h.box(OAK,-3.9f,21,-2.3f,7.8f,7.7f,1.8f);
        h.box(DARK,-4,20,-1.4f,8,1.6f,6.1f);
        for(int sign:new int[]{-1,1})h.box(BAND,sign*3.7f-.6f,21,-1.9f,1.2f,7,4.7f);
        h.box(BAND,-3.9f,27,-2,7.8f,1.55f,3.6f);
        shot.box(17,-4,-2.8f,-3.4f,8,5.6f,6.8f);
        shot.box(26,-3,-3.8f,-3,6,7.6f,6);
        shot.box(13,-2.7f,-2.3f,-4,5.4f,4.6f,8);
        shot.box(1,-3.2f,1,-3.5f,2,1.3f,1.1f);
        bed=a.bake();arm=h.bake();wheel=tire.bake();windlass=screw.bake();
        stone=shot.bake();line=cord.bake();
    }
    private void cord(SiegeCart cart,float yaw,float partial,PoseStack pose,VertexConsumer out,
                      int light,SiegeBallistics.Spoon lever,int id){
        if(id==0||!(cart.level().getEntity(id) instanceof Soldier s)||!s.isAlive()||s.isPassenger())return;
        int move=s.gesture();
        if(move!=Motion.LANYARD&&move!=Motion.WINDLASS)return;
        float t=s.gestureTime(s.tickCount+partial);
        if(t>=Motion.duration(move))return;
        operator.sample(move,t);
        operator.hand(SoldierRenderer.width(s),SoldierRenderer.height(s.face()));
        double a=Mth.rotLerp(partial,s.yBodyRotO,s.yBodyRot)*Mth.DEG_TO_RAD;
        double c=Math.cos(a),q=Math.sin(a);
        double x=Mth.lerp(partial,s.xo,s.getX())-cart.getX()+c*operator.x-q*operator.z;
        double y=Mth.lerp(partial,s.yo,s.getY())-cart.getY()+operator.y;
        double z=Mth.lerp(partial,s.zo,s.getZ())-cart.getZ()+q*operator.x+c*operator.z;
        double ang=yaw*Mth.DEG_TO_RAD;
        double side=x*Math.cos(ang)+z*Math.sin(ang);
        double u=Math.copySign(1.09,side);
        double wheel=move==Motion.LANYARD?0:lever.lift()*12.56;
        double v=.86+.286*Math.cos(wheel),w=-1.14+.286*Math.sin(wheel);
        double dx=side-u,dy=y-v,dz=z*Math.cos(ang)-x*Math.sin(ang)-w-lever.recoil();
        double length=Math.sqrt(dx*dx+dy*dy+dz*dz);
        if(length<.05||length>3.3)return;
        pose.pushPose();
        pose.translate(u,v,w);
        pose.mulPose(rotation.rotationYXZ((float)Math.atan2(dx,dz),-(float)Math.asin(dy/length),0));
        pose.scale(1,1,(float)length);
        line.render(pose,out,light,NO);pose.popPose();
    }
    void render(SiegeCart cart,float yaw,float tick,PoseStack stack,VertexConsumer out,int light){
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-yaw));
        if(cart.cargo()!=SiegeCart.CATAPULT){
            if(cart.dropFloor()!=SiegeCart.NO_FLOOR){
                // The socket holds a heavier stone than a catapult shot.
                // It begins to roll only on leaving the catch.
                float fallen=(float)Math.max(0,cart.dropFloor()+cn.blockcrown.sim.Hoarding.MOUTH-
                    net.minecraft.util.Mth.lerp(tick,cart.yOld,cart.getY()));
                stack.scale(1.36f,1.36f,1.36f);
                stack.mulPose(Axis.XP.rotation(fallen*.54f));
                light=net.minecraft.client.renderer.LightTexture.pack(
                    Math.max(8,net.minecraft.client.renderer.LightTexture.block(light)),
                    net.minecraft.client.renderer.LightTexture.sky(light));
            }else stack.mulPose(Axis.XP.rotation((cart.tickCount+tick)*.39f));
            if(cart.cargo()==SiegeCart.FIREPOT){
                FirepotLayer.vessel(stack,out,light);
            }else stone.render(stack,out,light,NO);
            stack.popPose();return;
        }
        int reset=SiegeBallistics.RESET;
        var lever=SiegeBallistics.spoon(cart.recoil>0?reset-cart.recoil+tick:reset);
        stack.translate(0,0,lever.recoil());
        bed.render(stack,out,light,NO);
        int ready=cart.recoil>0?0:1;
        for(int i=0;i<cart.stones()-ready;i++){
            stack.pushPose();
            stack.translate((i%3-1)*.445,.806+i/3*.348,.817);
            stack.scale(.85f,.85f,.85f);
            stone.render(stack,out,light,NO);stack.popPose();
        }
        for(int side=-1;side<=1;side+=2)for(int front=-1;front<=1;front+=2){
            stack.pushPose();stack.translate(side*.94,.443,front*.9375);
            stack.mulPose(Axis.XP.rotation(.19f+(float)lever.recoil()*1.95f));
            wheel.render(stack,out,light,NO);stack.popPose();
        }
        stack.pushPose();stack.translate(0,.86,-1.14);
        stack.mulPose(Axis.XP.rotation((float)lever.lift()*12.56f));
        windlass.render(stack,out,light,NO);stack.popPose();
        cord(cart,yaw,tick,stack,out,light,lever,cart.tender());
        // The helper's end is opposite the gunner's. Only tie a line to a
        // sampled NPC hand: player armatures belong to the current combat mod.
        if(cart.assistant()!=0)cord(cart,yaw,tick,stack,out,light,lever,cart.assistant());
        stack.translate(0,.969,-.219);
        stack.mulPose(Axis.XP.rotation((float)lever.angle()));
        arm.render(stack,out,light,NO);
        if(ready==1&&cart.stones()>0){
            stack.translate(0,1.57,.164);
            stone.render(stack,out,light,NO);
        }
        stack.popPose();
    }
}
