package cn.blockcrown.client;

import cn.blockcrown.SiegeCart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Transient chapter scenery. A whole deck or a moving animal is one
 * tracked entity, not a grid of invisible mobs or persistent blocks. */
final class TideRenderer {
    private static final int UV=OverlayTexture.NO_OVERLAY;
    private final ModelPart deer,head,leg,gull,wing,deck,rail,keel,cloth,mast,yard;
    TideRenderer(){
        var body=new Regalia.Shape();
        body.box(6,-4.45f,11,-8,8.9f,8.6f,17);
        body.box(15,-4,13,-9,8,7.8f,17);
        body.box(7,-3.9f,10,-7,7.8f,1.5f,13);
        body.rot(6,-3,15,5.4f,6,11,5.4f,.39f,0,0);
        body.rot(19,-2.3f,15.6f,9,4.6f,9,1.4f,.39f,0,0);
        body.rot(14,-1,14,-10,2,4,2,-.5f,0,0);
        deer=body.bake();
        var h=new Regalia.Shape();
        h.box(6,-2.7f,-1.3f,-3,5.4f,5.2f,6);
        h.box(7,-2,-1.6f,2,4,3.5f,4);
        h.box(28,-1.8f,-.7f,5.5f,3.6f,2,1.1f);
        for(int s:new int[]{-1,1}){
            h.box(28,s*2.74f-.15f,.95f,.72f,.3f,1.28f,1.28f);
            h.rot(15,s*3.45f-1.1f,2.25f,-2,2.2f,4,1.1f,0,0,s*-.84f);
            h.rot(7,s*3.45f-.65f,2.4f,-1.3f,1.3f,3.4f,.4f,0,0,s*-.84f);
            h.rot(23,s*2.9f-.44f,3,-1.75f,.88f,6,.88f,-.3f,0,s*-.49f);
            h.rot(7,s*4.45f-.36f,7.7f,-2.5f,.72f,4,.72f,.37f,0,s*.16f);
            h.rot(7,s*3.45f-.33f,6,-1.9f,.66f,3.38f,.66f,.76f,0,s*.32f);
        }
        head=h.bake();
        var l=new Regalia.Shape();
        l.box(6,-1.22f,-6,-1.4f,2.44f,7,2.8f);
        l.box(15,-.8f,-12,-.88f,1.6f,6.8f,1.76f);
        l.box(16,-.93f,-13,-1,1.86f,1.7f,2.42f);
        leg=l.bake();
        var b=new Regalia.Shape();
        b.box(14,-1.65f,0,-4,3.3f,3,8);
        b.box(29,-1.36f,1,3,2.72f,3.16f,3.15f);
        b.box(4,-.65f,1.8f,6,1.3f,1.1f,2);
        gull=b.bake();
        var w=new Regalia.Shape();
        w.box(29,0,-.3f,-1.7f,5.5f,.74f,3.8f);
        w.rot(26,5,-.34f,-2,5,.68f,3,0,.2f,-.16f);
        w.box(3,9,-.73f,-2.24f,2.45f,.48f,2.44f);
        wing=w.bake();
        var boards=new Regalia.Shape();
        for(int i=0;i<5;i++)boards.box(i%3==0?6:15,-8,-2.4f,7*i-17.5f,16,3,6.92f);
        deck=boards.bake();
        var r=new Regalia.Shape();
        r.box(5,-16,-11,-1.7f,29,12,3.4f);
        r.box(15,13,-11,-1.7f,3,12,3.4f);
        r.box(16,-1.35f,0,-1.35f,2.7f,12,2.7f);
        r.box(18,-1.55f,8,-1.55f,3.1f,2.6f,3.1f);
        for(int i=-1;i<=1;i+=2)r.box(6,i*8-8,10,-1.32f,16,2.2f,2.64f);
        rail=r.bake();
        var ends=new Regalia.Shape();
        for(int i=-1;i<=1;i+=2){
            ends.box(5,-7,-14,i*8-8,14,14.55f,16);
            ends.box(18,-7,0,i*8-8,13,4,16);
        }
        keel=ends.bake();
        var pole=new Regalia.Shape();
        pole.box(5,-3.4f,0,-3.4f,6.8f,16,6.8f);
        pole.box(3,-3.65f,6,-3.65f,7.3f,2.7f,7.3f);
        mast=pole.bake();
        var panel=new Regalia.Shape();
        panel.box(14,-.7f,-14,-7,1.4f,14,14);
        panel.box(7,-.82f,-14,-7,1.64f,14,.55f);
        cloth=panel.bake();
        var spar=new Regalia.Shape();
        spar.box(15,-1.7f,0,-8,3.4f,3.4f,16);
        yard=spar.bake();
    }
    void render(SiegeCart actor,float yaw,float partial,PoseStack p,VertexConsumer out,int light){
        p.pushPose();p.mulPose(Axis.YP.rotationDegrees(-yaw));
        float t=actor.tickCount+partial;
        if(actor.cargo()==SiegeCart.HIND){
            deer.render(p,out,light,UV);
            p.pushPose();p.translate(0,1.49,.66);
            p.mulPose(Axis.XP.rotation((float)Math.sin(t*.067+actor.getId())*.24f));
            head.render(p,out,light,UV);p.popPose();
            for(int i=-1;i<=1;i+=2)for(int j=-1;j<=1;j+=2){
                p.pushPose();p.translate(.186*i,.8125,.335*j);
                p.mulPose(Axis.XP.rotation((float)Math.sin(actor.wheel(partial)*1.55)*.59f*i*j));
                leg.render(p,out,light,UV);p.popPose();
            }
        }else if(actor.cargo()==SiegeCart.TERN){
            gull.render(p,out,light,UV);
            for(int side=-1;side<=1;side+=2){
                p.pushPose();p.translate(0,.14,0);
                if(side<0)p.mulPose(Axis.YP.rotationDegrees(180));
                p.mulPose(Axis.ZP.rotation((float)Math.sin(t*.29+actor.getId())*.36f));
                wing.render(p,out,light,UV);p.popPose();
            }
        }else vessel(actor.cargo(),p,out,light);
        p.popPose();
    }
    private void vessel(int kind,PoseStack p,VertexConsumer out,int light){
        boolean wreck=kind==SiegeCart.WRECK;
        if(wreck){p.scale(.39f,.67f,.52f);p.mulPose(Axis.XP.rotationDegrees(8));}
        else p.scale(1,1,(7f+2*(kind-SiegeCart.SHIP7))/10.9375f);
        for(int x=-18;x<=18;x++){
            int radius=Math.abs(x)>17?1:2;
            for(int i=-radius;i<=radius;i++){
                p.pushPose();p.translate(x,0,i*2.1875);deck.render(p,out,light,UV);p.popPose();
            }
            if((x&1)==0&&Math.abs(x)<18){
                for(int side=-1;side<=1;side+=2){
                    if(side>0&&(x==0||Math.abs(x)==12))continue;
                    p.pushPose();p.translate(x,0,side*5.38);rail.render(p,out,light,UV);p.popPose();
                }
            }
        }
        for(int side=-1;side<=1;side+=2){
            for(int t=-2;t<=2;t++){
                p.pushPose();p.translate(side*17.65,0,t*1.95);keel.render(p,out,light,UV);p.popPose();
            }
            for(int t=-2;t<=2;t++){
                p.pushPose();p.translate(side*(19.1-Math.abs(t)*.62),0,t*1.88);
                p.mulPose(Axis.YP.rotationDegrees(90+Math.signum(t)*27*side));
                rail.render(p,out,light,UV);p.popPose();
            }
        }
        for(int m=0;m<(wreck?1:2);m++){
            p.pushPose();p.translate(m==0?-6:10,0,-2.7);
            if(wreck)p.mulPose(Axis.ZP.rotationDegrees(56));
            int h=wreck?7:m==0?15:11;
            for(int i=0;i<h;i++){
                p.pushPose();p.translate(0,i,0);mast.render(p,out,light,UV);p.popPose();
            }
            if(!wreck){
                p.translate(0,h-1,0);p.mulPose(Axis.YP.rotationDegrees(-28));
                for(int a=-5;a<=5;a++){
                    p.pushPose();p.translate(0,0,a);yard.render(p,out,light,UV);p.popPose();
                    for(int b=0;b<=(m==0?8:5);b++){
                        p.pushPose();p.translate(.11+1.12*Math.sin(.35*b),-.875*b,.875*a);
                        cloth.render(p,out,light,UV);p.popPose();
                    }
                }
            }
            p.popPose();
        }
    }
}
