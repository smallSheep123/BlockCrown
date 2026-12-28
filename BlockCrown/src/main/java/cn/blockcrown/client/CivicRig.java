package cn.blockcrown.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;

import static cn.blockcrown.client.CivicPattern.*;

/** Twelve bounded meshes. No texture allocation, actor references, dye
 * copies or per-frame rebuilding when a resident changes tools or duty. */
final class CivicRig {
    private CivicRig(){}
    private static final ModelPart[][] CUTS=new ModelPart[TRADES*2][];
    private static ModelPart[] outfit(int trade,boolean near){
        int id=trade+(near?TRADES:0);
        ModelPart[] parts=CUTS[id];
        if(parts==null){
            parts=new ModelPart[PARTS];
            for(int i=0;i<PARTS;i++){
                var b=new Regalia.Shape();
                CivicPattern.cut(b::rot,trade,i,near);
                if(b.n>0)parts[i]=b.bake();
            }
            CUTS[id]=parts;
        }
        return parts;
    }
    private static void wear(ModelPart garment,ModelPart bone,PoseStack pose,VertexConsumer v,int light){
        if(garment==null)return;
        pose.pushPose();
        try{
            bone.translateAndRotate(pose);
            garment.render(pose,v,light,OverlayTexture.NO_OVERLAY);
        }finally{pose.popPose();}
    }
    private static void sleeve(ModelPart arm,ModelPart cloth,ModelPart skin,int code,
                               PoseStack pose,VertexConsumer v,int light){
        pose.pushPose();
        try{
            arm.translateAndRotate(pose);
            if(skin!=null&&code!=0){
                int color=VisagePaint.skin(code);
                skin.render(pose,v,light,OverlayTexture.NO_OVERLAY,
                    Math.min(1,(color>>>16)/217f),Math.min(1,((color>>>8)&255)/219f),Math.min(1,(color&255)/207f),1);
            }
            cloth.render(pose,v,light,OverlayTexture.NO_OVERLAY);
        }finally{pose.popPose();}
    }
    static void show(HumanoidModel<?> actor,PoseStack pose,VertexConsumer v,int light,int code,int trade,boolean near){
        var cut=outfit(trade,near);
        pose.pushPose();
        try{
            actor.head.translateAndRotate(pose);
            if(code!=0)VisageHair.draw(code,hat(trade)?1:0,pose,v,light);
            if(cut[HEAD]!=null)cut[HEAD].render(pose,v,light,OverlayTexture.NO_OVERLAY);
        }finally{pose.popPose();}
        wear(cut[BODY],actor.body,pose,v,light);
        sleeve(actor.rightArm,cut[ARM_R],cut[SKIN_R],code,pose,v,light);
        sleeve(actor.leftArm,cut[ARM_L],cut[SKIN_L],code,pose,v,light);
        wear(cut[LEG_R],actor.rightLeg,pose,v,light);
        wear(cut[LEG_L],actor.leftLeg,pose,v,light);
    }
}
