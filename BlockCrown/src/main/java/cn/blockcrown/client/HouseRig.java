package cn.blockcrown.client;

import cn.blockcrown.Soldier;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;

import static cn.blockcrown.client.HousePattern.*;

/** Render-thread cache. Only the first encounter with a cut bakes its mesh.
 * Every draw shares the existing opaque drapery buffer and vanilla joints. */
final class HouseRig {
    private HouseRig(){}
    private static final ModelPart[][] CUTS=new ModelPart[2*4*Soldier.HOUSE_COUNT][];
    private static final ModelPart[][] CLOAKS=new ModelPart[36][];
    private static ModelPart band,thread;

    private static ModelPart[] outfit(int id,int dress,boolean near){
        int key=id+(dress+(near?4:0))*Soldier.HOUSE_COUNT;
        ModelPart[] parts=CUTS[key];
        if(parts==null){
            parts=new ModelPart[PARTS];
            for(int i=0;i<parts.length;i++){
                var b=new Regalia.Shape();
                HousePattern.cut(b::rot,id,dress,i,near);
                if(b.n>0)parts[i]=b.bake();
            }
            CUTS[key]=parts;
        }
        return parts;
    }

    private static ModelPart[] cloak(int cloth){
        ModelPart[] parts=CLOAKS[cloth];
        if(parts==null){
            var collar=new Regalia.Shape();var cape=new Regalia.Shape();
            HousePattern.travelling(collar::rot,cloth,true);
            HousePattern.travelling(cape::rot,cloth,false);
            CLOAKS[cloth]=parts=new ModelPart[]{collar.bake(),cape.bake()};
        }
        return parts;
    }
    private static void wear(ModelPart piece,ModelPart at,PoseStack p,VertexConsumer v,int light){
        p.pushPose();
        at.translateAndRotate(p);
        piece.render(p,v,light,OverlayTexture.NO_OVERLAY);
        p.popPose();
    }
    static void show(HumanoidModel<?> m,PoseStack p,VertexConsumer v,int light,Soldier s,
                     boolean near,int cloth,float amount,float age){
        int style=s.houseStyle(),dress=style&3;
        ModelPart[] fit=outfit(s.houseId(),dress,near);
        int hue=VisagePaint.hairOf(s.face());
        p.pushPose();
        m.head.translateAndRotate(p);
        // Hair uses the very same dye as the painted fringe and temples.
        fit[HAIR].render(p,v,light,OverlayTexture.NO_OVERLAY,Math.min(1,(hue>>16)/217f),
            Math.min(1,((hue>>8)&255)/219f),Math.min(1,(hue&255)/207f),1);
        if(fit[HEAD]!=null)fit[HEAD].render(p,v,light,OverlayTexture.NO_OVERLAY);
        p.popPose();
        wear(fit[BODY],m.body,p,v,light);
        wear(fit[ARM_R],m.rightArm,p,v,light);
        wear(fit[ARM_L],m.leftArm,p,v,light);
        wear(fit[LEG_R],m.rightLeg,p,v,light);
        wear(fit[LEG_L],m.leftLeg,p,v,light);
        if(near&&(style&4)!=0){
            if(band==null){
                var b=new Regalia.Shape();HousePattern.weddingBand(b::rot);band=b.bake();
            }
            wear(band,m.leftArm,p,v,light);
        }
        if(near&&(style&8)!=0&&dress==FEAST){
            if(thread==null){
                var b=new Regalia.Shape();HousePattern.redThread(b::rot);thread=b.bake();
            }
            wear(thread,m.leftArm,p,v,light);
        }
        ModelPart cape=fit[MANTLE];
        if(dress==ROAD){
            var cloak=cloak(cloth);
            wear(cloak[0],m.body,p,v,light);cape=cloak[1];
        }
        if(cape!=null){
            p.pushPose();
            m.body.translateAndRotate(p);
            p.translate(0,0,.205);
            float drift=6+Math.min(1,amount)*19+(near?(float)Math.sin(age*.087)*1.15f:0);
            p.mulPose(Axis.XP.rotationDegrees(s.isPassenger()?35:drift));
            cape.render(p,v,light,OverlayTexture.NO_OVERLAY);
            p.popPose();
        }
    }
}
