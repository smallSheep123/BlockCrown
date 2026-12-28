package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.NavalShip;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalHooks;
import cn.blockcrown.sim.NavalWatch;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static java.lang.Math.*;

/** One textured render pass for hull, cloth, fittings, sweep blades and rigging. */
public final class NavalRenderer extends EntityRenderer<NavalShip> {
    private static final ResourceLocation SHEET=BlockCrown.id("textures/entity/drapery.png");
    private static final int UV=OverlayTexture.NO_OVERLAY;
    private final NavalRig rig=new NavalRig();
    public NavalRenderer(EntityRendererProvider.Context c){super(c);shadowRadius=0;}
    @Override public ResourceLocation getTextureLocation(NavalShip boat){return SHEET;}
    private static void vertex(VertexConsumer v,PoseStack.Pose p,NavalRig.P xyz,NavalRig.P normal,
                               float u,float t,int rgb,int shade,int light){
        v.vertex(p.pose(),(float)xyz.x(),(float)xyz.y(),(float)xyz.z())
            .color((rgb>>16&255)*shade/255,(rgb>>8&255)*shade/255,(rgb&255)*shade/255,255)
            .uv(u,t).overlayCoords(UV).uv2(light)
            .normal(p.normal(),(float)normal.x(),(float)normal.y(),(float)normal.z()).endVertex();
    }
    private static void draw(NavalRig.Mesh mesh,PoseStack stack,VertexConsumer vertices,int light,int dye){
        PoseStack.Pose p=stack.last();
        for(int j=0;j<mesh.faces.size();j++){
            var f=mesh.faces.get(j);
            int rgb=f.paint()==NavalRig.DYE?dye:0xffffff;
            float u=f.u(),v=f.v(),u2=u+f.du(),v2=v+f.dv();
            vertex(vertices,p,f.a(),f.normal(),u,v,rgb,f.light(),light);
            vertex(vertices,p,f.b(),f.normal(),u2,v,rgb,f.light(),light);
            vertex(vertices,p,f.c(),f.normal(),u2,v2,rgb,f.light(),light);
            vertex(vertices,p,f.d(),f.normal(),u,v2,rgb,f.light(),light);
        }
    }
    private void line(PoseStack pose,VertexConsumer v,int light,double x,double y,double z,double dx,double dy,double dz){
        double length=sqrt(dx*dx+dy*dy+dz*dz);
        if(length<.015)return;
        pose.pushPose();
        pose.translate(x,y,z);
        pose.mulPose(Axis.YP.rotation((float)-atan2(dz,dx)));
        pose.mulPose(Axis.ZP.rotation((float)atan2(dy,hypot(dx,dz))));
        pose.scale((float)length,1,1);
        draw(rig.hook,pose,v,light,0xffffff);
        pose.popPose();
    }
    private void grapnel(NavalShip ship,float heading,float partial,PoseStack pose,VertexConsumer v,int light){
        double a=toRadians(heading),c=cos(a),s=sin(a);
        double u=copySign(2.23,-ship.castX()*c-ship.castZ()*s);
        double x=-c*u-s*5.66,z=-s*u+c*5.66,y=NavalShip.DECK+1.27;
        double dx=ship.castX()-x,dz=ship.castZ()-z;
        double t=NavalHooks.flight(ship.castIn(),partial),sag=.50*t;
        double dy=t*(10.8*(1-t)-1.14);
        // The rope sags between the fore rail and the iron. No client-only
        // missile or homing correction: the far end is a fixed sea position.
        if(t>0){
            line(pose,v,light,x,y,z,dx*t*.5,dy*.5-sag,dz*t*.5);
            line(pose,v,light,x+dx*t*.5,y+dy*.5-sag,z+dz*t*.5,dx*t*.5,dy*.5+sag,dz*t*.5);
        }
        pose.pushPose();
        pose.translate(x+t*dx,y+dy,z+t*dz);
        pose.mulPose(Axis.YP.rotation((float)-atan2(dz,dx)));
        pose.mulPose(Axis.ZP.rotation((float)atan2(10.8*(1-2*t)-1.14,hypot(dx,dz))));
        pose.mulPose(Axis.XP.rotation((float)(8*t)));
        draw(rig.grapnel,pose,v,LightTexture.pack(max(10,LightTexture.block(light)),LightTexture.sky(light)),0xffffff);
        pose.popPose();
    }
    private void cast(NavalShip ship,int id,float heading,float partial,PoseStack pose,VertexConsumer v,int light){
        if(id==0)return;
        var swimmer=ship.level().getEntity(id);
        if(swimmer==null||swimmer.isRemoved()||swimmer.isPassenger())return;
        var end=swimmer.getPosition(partial).subtract(ship.getPosition(partial));
        if(end.lengthSqr()>26*26)return; // A missing entity cannot draw across the horizon.
        double angle=toRadians(heading),s=sin(angle),c=cos(angle);
        double u=max(-2.14,min(2.14,-c*end.x-s*end.z)),w=max(-4.7,min(4.7,-s*end.x+c*end.z));
        double x=-c*u-s*w,z=-s*u+c*w,y=NavalShip.DECK+.58;
        double dx=(end.x-x)*.5,dz=(end.z-z)*.5,dy=(end.y+.97-y)*.5;
        double sag=min(.34,hypot(dx,dz)*.05);
        line(pose,v,light,x,y,z,dx,dy-sag,dz);
        line(pose,v,light,x+dx,y+dy-sag,z+dz,dx,dy+sag,dz);
    }
    private void flare(PoseStack p,VertexConsumer v,float beat,float w,float h){
        p.pushPose();
        p.scale(w,h*(1+.14f*Mth.sin(beat)),w);
        p.mulPose(Axis.ZP.rotationDegrees(8*Mth.sin(beat*.79f)));
        draw(rig.flame,p,v,LightTexture.FULL_BRIGHT,0xff5d19);
        p.mulPose(Axis.YP.rotationDegrees(36));
        p.scale(.84f,.71f,.84f);
        draw(rig.flame,p,v,LightTexture.FULL_BRIGHT,0xffb72e);
        p.mulPose(Axis.YP.rotationDegrees(22));
        p.scale(.82f,.72f,.82f);
        draw(rig.flame,p,v,LightTexture.FULL_BRIGHT,0xffed9f);
        p.popPose();
    }
    private void burning(NavalShip ship,PoseStack p,VertexConsumer v,float age,float wind){
        float energy=ship.heat()/25f;
        double range=.43+energy*.81;
        p.pushPose();
        p.translate(ship.brandU(),ship.brandY(),-ship.brandV());
        for(int i=-2;i<=2;i++){
            p.pushPose();
            float beat=age*.56f+i*1.78f;
            p.translate(i*range*.57,.08*Mth.cos(beat*.61f),.28*Mth.sin(i*2.5f));
            p.mulPose(Axis.YP.rotationDegrees(-wind));
            p.mulPose(Axis.XP.rotationDegrees(-ship.force()*7+6*Mth.sin(beat*.84f)));
            p.mulPose(Axis.YP.rotationDegrees(i*58+beat*3));
            flare(p,v,beat,.64f+energy*.61f,(.82f+energy*1.83f)*(1-.18f*abs(i)));
            p.popPose();
        }
        p.popPose();
    }
    @Override public void render(NavalShip ship,float yaw,float partial,PoseStack pose,MultiBufferSource source,int light){
        int role=ship.kind();
        if(role==NavalShip.FLOOR||role==NavalShip.POST)return;
        var v=source.getBuffer(RenderType.entityCutoutNoCull(SHEET));
        pose.pushPose();
        float heading=Mth.rotLerp(partial,ship.yRotO,ship.getYRot());
        if(role==NavalDuel.RAIDER&&ship.castIn()>0)grapnel(ship,heading,partial,pose,v,light);
        if(ship.cutter()){
            cast(ship,ship.rescueLine(0),heading,partial,pose,v,light);
            cast(ship,ship.rescueLine(1),heading,partial,pose,v,light);
        }
        pose.mulPose(Axis.YP.rotationDegrees(180-heading));
        if(role==NavalShip.BOLT){
            pose.mulPose(Axis.XP.rotationDegrees(-ship.getXRot()));
            draw(rig.bolt,pose,v,light,0xfff8ed);
            if(ship.heat()>0){
                pose.translate(0,0,-1.08);
                pose.mulPose(Axis.XP.rotationDegrees(66));
                flare(pose,v,(ship.tickCount+partial)*.89f,.47f,.94f);
            }
            pose.popPose();return;
        }
        boolean trader=role==NavalDuel.MERCHANT,enemy=role==NavalDuel.RAIDER,cutter=ship.cutter();
        int dye=enemy?0x382832:trader?0x2b776d:Heraldries.color(ship.side());
        int berth=cutter&&ship.cutterNumber(role-NavalDuel.CUTTER)==2?1:0;
        float age=ship.tickCount+partial,phase=age*.087f+role*2.68f;
        if(ship.speed()>27&&ship.health()>0){
            pose.pushPose();
            float scale=cutter?.71f:trader?.84f:1;
            pose.scale(scale,1,scale);
            pose.translate(0,0,.19*Mth.sin(phase*1.41f));
            draw(rig.foam,pose,v,light,ship.speed()<68?0x689ab5:0xb1e4ee);
            if(ship.speed()>58){
                pose.translate(0,0,.32*Mth.sin(phase*1.8f));
                pose.scale(1,1,min(1,.61f+ship.speed()/390f));
                draw(rig.wash,pose,v,light,0x81c2db);
            }
            pose.popPose();
        }
        float wind=ship.windDegrees();
        float abeam=(float)sin(toRadians(wind-heading+180));
        float movement=min(1,ship.speed()/170f);
        float heel=ship.hauling()?0:ship.rudder()*movement*.92f-abeam*ship.force()*ship.canvas()*.0034f;
        double heave=ship.locked()?0:.045*sin(phase);
        pose.translate(0,NavalShip.DECK+heave,0);
        pose.mulPose(Axis.XP.rotationDegrees(ship.getXRot()+(ship.locked()?0:.42f*Mth.sin(phase*.69f))));
        pose.mulPose(Axis.ZP.rotationDegrees(ship.locked()?0:heel+.56f*Mth.sin(phase*.93f)));
        if(trader)pose.scale(.83f,.89f,.84f);
        else if(cutter)pose.scale(.71f,.87f,.73f);
        // Local light is confined to the ship. Do not place light blocks
        // or tick chunks underneath a moving hull just to illuminate it.
        int nights=light;
        light=LightTexture.pack(max(ship.heat()>0?10:6,LightTexture.block(light)),LightTexture.sky(light));
        draw(rig.planks,pose,v,light,dye);
        if(ship.locked()&&!cutter&&!trader)draw(rig.ladders,pose,v,light,dye);
        draw(rig.lamps,pose,v,LightTexture.pack(10,LightTexture.sky(light)),dye);
        draw(rig.glass,pose,v,LightTexture.FULL_BRIGHT,enemy?0xff8942:trader?0xffedb1:0xffc45b);
        if(ship.belt())draw(rig.belt,pose,v,light,dye);
        if(enemy&&ship.heavy()){
            draw(rig.bowIron,pose,v,light,dye);
            draw(rig.windlass,pose,v,light,dye);
            for(int row=0;row<ship.guardRows();row++)draw(rig.mantlet[row],pose,v,light,dye);
        }
        if(cutter){
            draw(rig.cutter,pose,v,light,dye);
            draw(rig.livery[berth],pose,v,light,dye);
            int signal=ship.pennant();
            if(signal>0&&signal<rig.orders.length){
                pose.pushPose();
                pose.translate(NavalRig.STAFF_X,NavalRig.STAFF_Y,NavalRig.STAFF_Z);
                pose.mulPose(Axis.YP.rotationDegrees(heading-wind+8*Mth.sin(phase*1.49f)));
                pose.scale(1,1,.93f+.061f*Mth.sin(phase*1.66f));
                draw(rig.orders[signal],pose,v,light,dye);
                pose.popPose();
            }
        }
        if(trader)draw(rig.tender,pose,v,light,dye);
        else{
            draw(rig.fixed,pose,v,light,dye);
            double lift=ship.helmHeight()-NavalWatch.STOOL;
            if(lift>.006){
                pose.pushPose();
                pose.translate(0,.302,0);
                pose.scale(1,(float)(lift/NavalWatch.RISE),1);
                draw(rig.helm,pose,v,light,dye);
                pose.popPose();
            }
            pose.pushPose();
            pose.translate(1.12,1.08+lift,4.51);
            pose.mulPose(Axis.YP.rotationDegrees(-ship.rudder()*22));
            draw(rig.tiller,pose,v,light,dye);
            pose.popPose();
        }
        if(ship.heavy()&&!cutter||trader){
            draw(rig.heavy,pose,v,light,dye);
            draw(rig.lateen,pose,v,light,dye);
        }
        if(ship.health()*3<ship.maxHealth()*2)draw(rig.gouges,pose,v,light,dye);
        if(ship.health()*3<ship.maxHealth())draw(rig.leaks,pose,v,light,dye);
        pose.pushPose();
        pose.translate(0,0,9.32);
        pose.mulPose(Axis.YP.rotationDegrees(-ship.rudder()*26+Mth.sin(phase)*1.8f));
        draw(rig.rudder,pose,v,light,dye);
        pose.popPose();
        for(int n=0;n<2;n++){
            int sign=2*n-1;
            if(ship.joined()==sign){
                if(!enemy)draw(rig.gang[n],pose,v,light,dye);
                continue;
            }
            draw(rig.rail[n],pose,v,light,dye);
            if(!trader&&!ship.hauling()&&!ship.locked()){
                // At a standstill the banks can pull in opposite directions.
                // Under sail it is the outboard bank that digs in on a turn.
                float drive=ship.speed()/88f-sign*ship.rudder()*(ship.heavy()?.49f:.92f);
                float effort=min(1,abs(drive));
                float stroke=age*(ship.heavy()?.145f:.17f);
                pose.pushPose();
                pose.translate(3.06*sign,-.24,0);
                pose.mulPose(Axis.ZP.rotationDegrees(sign*(effort*7*Mth.sin(stroke)+7*(1-effort))));
                pose.mulPose(Axis.YP.rotationDegrees(sign*8*Mth.clamp(drive,-1,1)*Mth.cos(stroke)));
                draw(rig.oars[n],pose,v,light,dye);
                pose.popPose();
            }
        }
        if(!trader){
            pose.pushPose();
            pose.translate(0,.89,-6.80);
            int arc=enemy?75:64;
            if(!ship.hauling()&&!ship.locked())pose.mulPose(Axis.YP.rotationDegrees(-Mth.clamp(ship.traverse(),-arc,arc)));
            if(ship.heavy())pose.scale(1.17f,1.12f,1.06f);
            draw(rig.arbalest,pose,v,light,dye);
            if(ship.winch())draw(rig.winch,pose,v,light,dye);
            if(ship.reload()<8&&!ship.hauling()&&!ship.locked()){
                draw(rig.spear,pose,v,light,dye);
                if(ship.ignition()&&ship.supplied()){
                    pose.translate(0,.33,-1.43);
                    flare(pose,v,age*.63f,.30f,.54f);
                }
            }
            pose.popPose();
        }
        if(ship.hauling()&&role==NavalDuel.OWN){
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(90-ship.bearing()));
            pose.translate(2.4,.54,0);
            pose.scale(max(2,ship.range()-4.8f),1,1);
            draw(rig.hook,pose,v,light,dye);
            pose.translate(0,.21,.23);draw(rig.hook,pose,v,light,dye);
            pose.popPose();
        }
        if(ship.heat()>0)burning(ship,pose,v,age,wind-heading+180);
        light=nights;
        pose.pushPose();
        pose.translate(0,9.93,NavalRig.MAST-.27);
        float trim=ship.canvas()/100f;
        boolean torn=enemy&&ship.torn()>0;
        if(torn){
            trim*=.82f;
            pose.mulPose(Axis.ZP.rotationDegrees(3.8f+1.3f*Mth.sin(phase*1.6f)));
        }
        float turn=-abeam*21f;
        pose.mulPose(Axis.YP.rotationDegrees(ship.locked()?0:turn));
        draw(rig.yard,pose,v,light,dye);
        float belly=.18f+trim*(.74f+.08f*Mth.sin(phase));
        pose.scale(1,.18f+.82f*trim,belly);
        draw(torn?rig.torn:enemy?rig.corsair:trader?rig.canvas:cutter?rig.bands[berth]:rig.linen,pose,v,light,dye);
        pose.popPose();
        pose.pushPose();
        pose.translate(0,11.64,NavalRig.MAST);
        pose.mulPose(Axis.YP.rotationDegrees(heading-wind+7*Mth.sin(phase*1.21f)));
        pose.scale(1,1,.93f+.06f*Mth.sin(phase*1.56f));
        draw(cutter?rig.streamer[berth]:rig.flags,pose,v,light,dye);
        pose.popPose();
        pose.popPose();
    }
}
