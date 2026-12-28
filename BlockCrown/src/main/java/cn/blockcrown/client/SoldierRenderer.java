package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.Armoury;
import cn.blockcrown.Soldier;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class SoldierRenderer extends HumanoidMobRenderer<Soldier, HumanoidModel<Soldier>> {
    private static final ResourceLocation[] SKINS=new ResourceLocation[32];
    static { for(int i=0;i<SKINS.length;i++)SKINS[i]=BlockCrown.id("textures/entity/face_"+i+".png"); }
    SoldierRenderer(EntityRendererProvider.Context context) {
        super(context, new CompanyModel(context.bakeLayer(ModelLayers.ZOMBIE)), .4f);
        addLayer(new Regalia<>(this,false));
        addLayer(new FirepotLayer(this));
    }
    static ResourceLocation still(int face){
        return Soldier.isHousehold(face)?VisageLook.householdStill(face):SKINS[face>=0&&face<SKINS.length?face:0];
    }
    @Override public ResourceLocation getTextureLocation(Soldier unit) {
        if(unit.face()>=8)return VisageLook.skin(unit,-1-unit.face());
        int code=Armoury.visage(unit);
        if(code!=0)return VisageLook.skin(unit,code);
        if(unit.getId()==-16017&&unit.face()<8){
            var player=Minecraft.getInstance().player;
            if(player!=null)return player.getSkinTextureLocation();
        }
        return still(unit.face());
    }
    boolean eligible(Soldier unit){return super.shouldShowName(unit);}

    @Override protected void renderNameTag(Soldier unit,Component name,PoseStack pose,MultiBufferSource buffers,int light){
        Minecraft mc=Minecraft.getInstance();
        if(mc.options.hideGui||unit.getId()==-16017)return;
        if(mc.player==null||mc.screen!=null||mc.player.isSpectator()||unit.isLeashed()||
                mc.level!=unit.level()||!mc.level.dimension().location().equals(FieldNames.MARCHES)){
            super.renderNameTag(unit,name,pose,buffers,light);
            return;
        }
        float glyph=FieldNames.scale(this,unit);
        if(glyph<=0)return;
        if(!ForgeHooksClient.isNameplateInRenderDistance(unit,entityRenderDispatcher.distanceToSqr(unit)))return;
        // The usual translucent first pass reveals even a fully hidden name through
        // stone. One depth-tested pass keeps the vanilla billboard and light level.
        pose.pushPose();
        pose.translate(0,unit.getNameTagOffsetY(),0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.scale(-glyph,-glyph,glyph);
        Font font=getFont();
        int bg=(int)(255*mc.options.getBackgroundOpacity(.25f))<<24;
        font.drawInBatch(name,-font.width(name)/2,0,unit.isDiscrete()?0x20ffffff:-1,false,
            pose.last().pose(),buffers,Font.DisplayMode.NORMAL,bg,light);
        pose.popPose();
    }
    static float height(int n){
        if(Soldier.isHousehold(n))return HousePattern.height(n-Soldier.HOUSE_FACE);
        return n<8?1+(n%3-1)*.016f:n<24?1.02f+(n%3-1)*.035f:switch(n){
            case 24,26->.95f;case 27,31->1.04f;default->.99f;
        };
    }
    static float width(Soldier unit){
        int trade=unit.craft();
        if(trade>=0)return CivicPattern.width(trade);
        int n=unit.face();
        return Soldier.isHousehold(n)?HousePattern.width(n-Soldier.HOUSE_FACE):
            n==8||n==11||n==15?1.13f:n==9||n==12?.936f:unit.unitClass()==1?1.045f:.99f;
    }
    @Override protected void scale(Soldier unit,com.mojang.blaze3d.vertex.PoseStack pose,float tick){
        float young=unit.kinYouth();
        float h=height(unit.face())*(1-.235f*young),build=width(unit)*(1-.205f*young);
        if(unit.seated())pose.translate(0,.31,0);
        pose.scale(build,h,build);
    }
    private static final class CompanyModel extends HumanoidModel<Soldier>{
        private final BattlePose battle=new BattlePose();
        private final HouseMotion civilian=new HouseMotion();
        private boolean prop;
        private final Quaternionf rotation=new Quaternionf();
        private final Vector3f shieldNormal=new Vector3f();
        private boolean blockingModel;
        private float highCarry;
        private int inspecting=-1;
        CompanyModel(net.minecraft.client.model.geom.ModelPart root){super(root);}
        @Override public void setupAnim(Soldier man,float phase,float walk,float age,float yaw,float pitch){
            body.resetPose();head.resetPose();rightArm.resetPose();leftArm.resetPose();rightLeg.resetPose();leftLeg.resetPose();
            rightArmPose=Gestures.drawingBow(man)?ArmPose.BOW_AND_ARROW:
                man.getMainHandItem().isEmpty()?ArmPose.EMPTY:ArmPose.ITEM;
            leftArmPose=man.isBlocking()?ArmPose.BLOCK:man.getOffhandItem().isEmpty()?ArmPose.EMPTY:ArmPose.ITEM;
            super.setupAnim(man,phase,walk,age,yaw,pitch);
            Gestures.animate(this,man,phase,walk,age,battle);
            // Mounted field conversations are side-on. Bring the weapon to a
            // vertical carry outside the near shoulder as the rider turns.
            highCarry=!battle.active&&man.isPassenger()&&man.occupation()==5&&man.isNoAi()&&
                    man.isNoGravity()&&man.getMainHandItem().is(Armoury.LANCE.get())?
                    Mth.clamp((Math.abs(head.yRot)-.045f)/.67f,0,1):0;
            rightArm.zRot+=.17f*highCarry;
            prop=false;
            if(man.houseId()>=0&&!battle.active){
                civilian.sample(man.houseId(),man.houseDress(),man.gesture(),man.gestureTime(age),age,walk);
                prop=!man.getMainHandItem().isEmpty();
                civilianPose(civilian);
            }
            inspecting=man.getId()==-16400&&ConversationActor.isPortrait(man)?man.unitClass():-1;
            if(inspecting>=0&&inspecting<3){
                rightArm.xRot=inspecting==2?-.38f:-.57f;
                rightArm.zRot=inspecting==2?.14f:.11f;
                rightArm.yRot=.04f;
            }
            // A horseman's armour layer bends at the knee instead of stretching
            // the single, straight vanilla leg through the horse's neck.
            boolean mounted=Regalia.inStirrups(man);
            rightLeg.visible=leftLeg.visible=!mounted;
            if(mounted){
                float flex=Mth.clamp(walk,0,1)*.042f*Mth.sin(phase*.666f);
                rightLeg.setRotation(-.818f+flex,0,1.035f);
                leftLeg.setRotation(-.818f-flex,0,-1.035f);
            }
            if(man.seated()){
                rightLeg.xRot=leftLeg.xRot=-1.065f;
                rightLeg.yRot=.175f;leftLeg.yRot=-.175f;
                rightLeg.zRot=.04f;leftLeg.zRot=-.04f;
                body.xRot+=.054f;
                head.z-=.33f;hat.copyFrom(head);
                rightArm.xRot-=.24f;leftArm.xRot-=.24f;
            }
            // The same head and hair grow with the sitter. This shared
            // model also draws unrelated adults on the very next call.
            float headSize=1+.17f*man.kinYouth();
            head.xScale=head.yScale=head.zScale=hat.xScale=hat.yScale=hat.zScale=headSize;
            // The vanilla shield changes item model as soon as use begins,
            // several ticks before isBlocking(). Its pivot must not teleport.
            blockingModel=man.isUsingItem()&&man.getUseItem()==man.getOffhandItem();
        }

        private void civilianPose(HouseMotion p){
            rightArm.xRot=Mth.lerp(p.right,rightArm.xRot,p.rx);
            rightArm.yRot=Mth.lerp(p.right,rightArm.yRot,p.ry);
            rightArm.zRot=Mth.lerp(p.right,rightArm.zRot,p.rz);
            leftArm.xRot=Mth.lerp(p.left,leftArm.xRot,p.lx);
            leftArm.yRot=Mth.lerp(p.left,leftArm.yRot,p.ly);
            leftArm.zRot=Mth.lerp(p.left,leftArm.zRot,p.lz);
            body.xRot+=p.lean;body.yRot+=p.turn;
            // Pivot about the hips. Mantle, shoulders and head follow the
            // chest, while the feet stay planted through a nod.
            float reach=12*Mth.sin(p.lean);
            body.z-=reach;head.z-=reach;
            rightArm.z-=reach-5*Mth.sin(p.turn);
            leftArm.z-=reach+5*Mth.sin(p.turn);
            head.xRot+=p.nod;head.yRot+=p.glance;head.zRot+=p.tilt;
            hat.copyFrom(head);
        }

        @Override public void translateToHand(HumanoidArm arm,PoseStack stack){
            if(battle.labour.active&&(arm==HumanoidArm.RIGHT||battle.shield)){
                sling(arm,stack);return;
            }
            super.translateToHand(arm,stack);
            if(prop&&arm==HumanoidArm.RIGHT){
                float f=civilian.itemScale;
                stack.translate(-1/16f,8.7f/16f,-.56f/16f);
                stack.mulPose(rotation.rotationYXZ(civilian.itemYaw,civilian.itemPitch,civilian.itemRoll));
                stack.scale(f,f,f);
                stack.translate(1/16f,-8.7f/16f,.56f/16f);
                return;
            }
            if(arm==HumanoidArm.RIGHT&&inspecting>=0&&inspecting<3){
                // Display the flat of the blade or the full curve of the bow.
                // The pivot stays in the palm, independently of the map camera.
                stack.translate(-1/16f,8.6f/16f,-.65f/16f);
                stack.mulPose(rotation.rotationZYX(inspecting==2?.69f:1.57f,inspecting==2?1.23f:1.07f,-.16f));
                stack.translate(1/16f,-8.6f/16f,.65f/16f);
                return;
            }
            if(!battle.active){
                if(arm==HumanoidArm.RIGHT&&highCarry>0){
                    float f=highCarry*highCarry*(3-2*highCarry);
                    stack.translate(-1/16f,8.5f/16f,-.5f/16f);
                    stack.mulPose(rotation.rotationZ(-.70f*f).rotateX((-1.61f+36*Mth.DEG_TO_RAD-rightArm.xRot)*f));
                    stack.translate(1/16f,-8.5f/16f,.5f/16f);
                }
                return;
            }
            var p=battle.pose;
            if(arm==HumanoidArm.LEFT){
                if(battle.shield)brace(stack,p);
            }else if(battle.lance){
                // Third-person lance elevation is 36 degrees in the item
                // model. Seat the grip in the fist and counter the arm pitch.
                stack.translate(-1/16f,8.5f/16f,-.5f/16f);
                stack.mulPose(rotation.rotationYXZ(p.edge,p.wrist+36*Mth.DEG_TO_RAD-rightArm.xRot,0));
                stack.translate(1/16f,-8.5f/16f,4/16f);
            }else if(!battle.bow&&(p.wrist!=0||p.edge!=0)){
                // Rotate the edge about the hilt, never about the shoulder.
                stack.translate(-1/16f,8.6f/16f,-.65f/16f);
                stack.mulPose(rotation.rotationYXZ(p.edge,p.wrist,0));
                stack.translate(1/16f,-8.6f/16f,.65f/16f);
            }
        }

        // Inverse third-person left-hand transforms in model pixels. These
        // include the ItemInHandLayer basis and the item renderer's centering.
        private static final Quaternionf FREE=new Quaternionf().rotationXYZ(-Mth.HALF_PI,Mth.HALF_PI,0).conjugate();
        private static final Quaternionf RAISED=new Quaternionf().rotationXYZ(-.75f*Mth.PI,.25f*Mth.PI,0).conjugate();
        /** Moving the item layer preserves the material, heraldry and actual
         * item stack. It has no effect on the player or on the next actor. */
        private void sling(HumanoidArm arm,PoseStack stack){
            body.translateAndRotate(stack);
            if(arm==HumanoidArm.LEFT){
                stack.translate(.5f/16,6.95f/16,6.1f/16);
                rotation.rotationYXZ(Mth.PI,-Mth.PI-.18f,-.079f);
                stack.mulPose(rotation.mul(blockingModel?RAISED:FREE));
                if(blockingModel)stack.translate(-3.19629f/16f,-10.65685f/16f,-.65685f/16f);
                else stack.translate(-3/16f,-6/16f,0);
            }else{
                stack.translate(-5.21f/16,10.35f/16,.94f/16);
                stack.mulPose(rotation.rotationYXZ(.065f,battle.lance?-.86f:1.69f,-.09f));
                stack.translate(1/16f,-8.6f/16f,battle.lance?4/16f:.65f/16f);
            }
        }
        private void brace(PoseStack stack,BattlePose.Frame p){
            float guard=Mth.clamp(p.cover,0,1);
            float x=1.92f-.54f*guard,y=8.0f+1.05f*guard,z=-.66f;
            // The boss follows the fist. The top of the shield stays upright
            // as the left shoulder drives forward or folds back under impact.
            rotation.rotationZYX(leftArm.zRot,leftArm.yRot,leftArm.xRot).conjugate()
                .rotateYXZ(-1.19f+1.03f*guard+.21f*p.turn,-Mth.PI+.058f-.15f*guard,
                    -.14f+.23f*guard-.35f*p.roll);
            // Project the padded sleeve and fist onto the plate normal in
            // arm space. The outer face sits two model pixels beyond the
            // boss. Keep the knuckles just inside it even at oblique angles.
            var n=rotation.transformPositiveZ(shieldNormal);
            float reach=(1-x)*n.x+((n.y<0?-2.5f:10.33f)-y)*n.y-z*n.z
                +2.43f*Math.abs(n.x)+2.53f*Math.abs(n.z);
            float pad=Math.max(.38f,reach-1.67f);
            stack.translate((x+n.x*pad)/16f,(y+n.y*pad)/16f,(z+n.z*pad)/16f);
            stack.mulPose(rotation.mul(blockingModel?RAISED:FREE));
            if(blockingModel)stack.translate(-3.19629f/16f,-10.65685f/16f,-.65685f/16f);
            else stack.translate(-3/16f,-6/16f,0);
        }
    }
}
