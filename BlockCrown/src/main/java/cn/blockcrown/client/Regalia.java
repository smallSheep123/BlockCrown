package cn.blockcrown.client;

import cn.blockcrown.Armoury;
import cn.blockcrown.BlockCrown;
import cn.blockcrown.Soldier;
import cn.blockcrown.sim.TroopKit;
import cn.blockcrown.sim.ServiceMarks;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import java.util.*;

/** Modular armour, baked once per material and shape. Pivots come from vanilla walking,
 * drawing a bow, blocking and riding poses. Body and clothes never replace the face texture. */
final class Regalia<T extends LivingEntity,M extends HumanoidModel<T>> extends RenderLayer<T,M> {
    private static final ResourceLocation SHEET=BlockCrown.id("textures/entity/drapery.png");
    static final boolean RAISED=!Boolean.getBoolean("blockcrown.simpleArmour");
    private static final int WEDDING=6; // visual only, never a Wardrobe id
    private static final int MAIL=0,IRON=1,SILVER=2,DARK=3,GOLD=4,HIDE=5,TAN=6,LINEN=7,
        FUR=14,WOOD=15,BOOT=16,BRONZE=18,IVORY=19,BLACK=28,WHITE=29,PAD=30;
    private static final int[] HAIR={21,22,23,24,25,26,27,22,26,22,27,21,23,21,25,29,23,25,27,29,28,27,28,28,22,26,22,28,29,27,28,27};
    private static final int HAT=1,COAT=2,ARM=3,LEG=4,SHOES=5,SCARF=6,CAPE=7,CARGO=8,
        FEATURES=9,ARROWS=10,HERALDRY=11,INSIGNIA=12,BREAST=13,BELT=14,SHOULDER=15,GAUNTLET=16,THREAD=17,SMOCK=18,SLEEVE=19,STIRRUP=20,
        BRAID=21,DEVICE=22,KNOT=23,CREST=24,TOKEN=25;
    private static final HashMap<Integer,ModelPart> BAKED=new HashMap<>();
    private final boolean slim;
    Regalia(RenderLayerParent<T,M> parent,boolean slim){super(parent);this.slim=slim;}

    static final class Shape {
        final MeshDefinition mesh=new MeshDefinition();
        final PartDefinition root=mesh.getRoot();
        int n;
        // Most cloth, plates and stitching share the exact same bone.
        // Bake all axis-aligned boxes on that bone together. Each retains
        // its own UV origin, but no longer pushes a matrix per little rivet.
        private final CubeListBuilder fixed=CubeListBuilder.create();
        private boolean flat;
        float lower=Float.NEGATIVE_INFINITY,upper=Float.POSITIVE_INFINITY;
        void box(int mat,float x,float y,float z,float width,float height,float depth){
            rot(mat,x,y,z,width,height,depth,0,0,0);
        }
        void rot(int mat,float x,float y,float z,float w,float h,float d,float rx,float ry,float rz) {
            // Only the optional bent-joint player pass clips a sleeve or tunic.
            // Let the plates overlap a little, keeping the elbow closed through a swing.
            if(y+h<=lower||y>=upper)return;
            float start=Math.max(y,lower);
            h=Math.min(y+h,upper)-start;y=start;
            if(rx==0&&ry==0&&rz==0){
                fixed.texOffs((mat%4)*64+1,(mat/4)*32+1).addBox(x,y,z,w,h,d);
                n++;flat=true;return;
            }
            // Rotated pieces keep a centred pivot for the plumes and belt.
            var cube=CubeListBuilder.create().texOffs((mat%4)*64+1,(mat/4)*32+1)
                .addBox(-w*.5f,-h*.5f,-d*.5f,w,h,d);
            root.addOrReplaceChild("p"+n++,cube,PartPose.offsetAndRotation(x+w*.5f,y+h*.5f,z+d*.5f,rx,ry,rz));
        }
        ModelPart bake(){
            if(flat)root.addOrReplaceChild("fixed",fixed,PartPose.ZERO);
            return LayerDefinition.create(mesh,256,512).bakeRoot();
        }
    }
    private static ModelPart part(int type,int design,int cloth,int which){
        int code=(type<<20)|(design<<12)|(cloth<<4)|(which+4);
        ModelPart piece=BAKED.get(code);
        if(piece!=null)return piece;
        Shape s=new Shape();
        switch(type){
            case BREAST->{s.upper=6.42f;coat(s,design,cloth);}
            case BELT->{s.lower=6.13f;coat(s,design,cloth);}
            case SHOULDER->{s.upper=4.48f;arm(s,design,cloth,which);}
            case GAUNTLET->{s.lower=3.64f;arm(s,design,cloth,which);}
            case HAT->hat(s,design,cloth);
            case COAT->coat(s,design,cloth);
            case SMOCK->homespun(s,design,cloth);
            case SLEEVE->sleeve(s,design,cloth,which);
            case ARM->arm(s,design,cloth,which);
            case LEG->skirt(s,design,cloth,which);
            case SHOES->boot(s,design);
            case STIRRUP->{
                boot(s,design);
                s.box(DARK,-2.54f,11.91f,-2.97f,5.08f,.48f,1.84f);
                s.box(IRON,which*2.43f-.27f,9.27f,-2.53f,.54f,2.92f,1.1f);
                s.box(TAN,which*2.4f-.28f,8.88f,-2.6f,.56f,.81f,1.28f);
            }
            case SCARF->scarf(s,design,cloth);
            case CAPE->cape(s,design,cloth,which==1);
            case THREAD->thread(s,which);
            case CARGO->trade(s,design,cloth);
            case FEATURES->features(s,design,cloth);
            case ARROWS->quiver(s);
            case HERALDRY->arms(s,design);
            case INSIGNIA->badge(s,design,cloth);
            case BRAID->braid(s,design,which);
            case DEVICE->device(s,design,cloth!=0);
            case KNOT->knot(s,design,cloth!=0,which);
            case CREST->crest(s,design,which);
            case TOKEN->token(s,design);
        }
        piece=s.bake();
        BAKED.put(code,piece);
        return piece;
    }
    private static void hat(Shape b,int n,int c) {
        if(n==9){ // Crossed kerchief with two short ends behind the ear.
            b.box(8,-4.37f,-8.44f,-4.37f,8.74f,2.57f,8.74f);
            b.rot(8,-4.56f,-7.11f,-4.58f,9.12f,1.38f,9.16f,0,0,-.055f);
            b.box(8,3.46f,-6.9f,3.58f,1.74f,1.82f,1.97f);
            b.rot(8,3.23f,-5.55f,4.19f,1.47f,3.7f,.81f,-.09f,0,.31f);
            b.rot(8,4.09f,-5.47f,3.56f,.79f,2.78f,1.59f,0,0,-.22f);
            return;
        }
        if(n==10){
            b.box(BOOT,-4.58f,-8.49f,-4.41f,9.16f,2.2f,8.82f);
            b.rot(PAD,-4.12f,-9.96f,-4.17f,8.24f,2.99f,8.34f,-.07f,0,.09f);
            b.box(HIDE,-4.94f,-7.54f,-4.94f,9.88f,1.36f,9.88f);
            b.rot(TAN,-3.18f,-8.15f,-4.69f,1.36f,1.15f,.56f,0,0,-.13f);
            return;
        }
        if(n==7){ // Felt cap, reinforced leather ear pieces and a linen cord
            b.box(HIDE,-4.46f,-8.59f,-4.36f,8.92f,2.6f,8.72f);
            b.box(TAN,-3.57f,-9.18f,-3.4f,7.14f,.69f,6.8f);
            b.box(c,-4.57f,-6.82f,-4.51f,9.14f,1.01f,9.02f);
            for(int k:new int[]{-1,1}){
                b.box(HIDE,k*4.21f-.46f,-5.86f,-2.95f,.92f,4.82f,5.56f);
                b.box(TAN,k*4.26f-.47f,-1.28f,-2.52f,.94f,.55f,4.65f);
                b.box(LINEN,k*4.25f-.23f,-.85f,-2.14f,.46f,1.96f,.49f);
            }
            return;
        }
        if(n==8){ // Plaited straw with a dyed band; the brim clears the eyes
            CivicPattern.straw(b::rot,c);
            return;
        }
        if(n==1){ // Padded cap and long side flaps
            b.box(c,-4.43f,-8.65f,-4.39f,8.86f,2.66f,8.78f);
            b.box(HIDE,-4.55f,-6.36f,-4.58f,9.1f,1.01f,9.16f);
            b.box(TAN,-3.45f,-9,-3.48f,6.9f,.7f,6.96f);
            for(int k:new int[]{-1,1})b.box(c,k*4.2f-.42f,-5.4f,-2.9f,.84f,4.3f,5.8f);
            return;
        }
        if(n==5){ // Open coronet
            b.box(GOLD,-4.69f,-7.12f,-4.68f,9.38f,1.44f,9.36f);
            for(int k=-1;k<=1;k++){
                b.rot(GOLD,k*3.35f-.88f,-8.2f,-4.72f,1.76f,1.76f,.62f,0,0,.785f);
                b.box(k==0?c:SILVER,k*3.35f-.38f,-6.88f,-4.94f,.76f,.9f,.29f);
                b.box(GOLD,-4.52f,-8.06f,k*3.55f-.62f,9.04f,.85f,1.24f);
            }
            return;
        }
        if(n==6){ // Hood
            b.box(c,-4.75f,-9.1f,-4.66f,9.5f,3.28f,9.41f);
            b.box(c,-4.76f,-6.73f,1.82f,9.52f,6.91f,3.17f);
            for(int k:new int[]{-1,1})
                b.box(c,k*4.18f-.68f,-6.36f,-4.38f,1.36f,6.3f,7.33f);
            b.box(TAN,-3.9f,-6.05f,-4.77f,7.8f,.57f,.73f);
            return;
        }
        int trim=n==4?GOLD:n==3?BRONZE:IRON;
        b.box(MAIL,-4.39f,-5.71f,1.24f,8.78f,5.69f,3.35f);
        b.box(IRON,-4.5f,-8.87f,-4.5f,9,3.7f,9);
        b.box(IRON,-3.55f,-9.7f,-3.56f,7.1f,1.45f,7.12f);
        b.box(DARK,-4.65f,-5.93f,-4.67f,9.3f,.88f,9.34f);
        if(n==2){
            b.box(DARK,-5.93f,-5.72f,-5.92f,11.86f,.62f,11.84f);
            b.box(IRON,-5.53f,-6.24f,-5.48f,11.06f,.83f,10.96f);
            b.box(SILVER,-.54f,-9.9f,-3.52f,1.08f,.48f,7.04f);
        }else{
            b.box(trim,-4.63f,-6.49f,-4.76f,9.26f,1.3f,9.52f);
            b.box(IRON,-2.29f,-10.48f,-2.33f,4.58f,1.05f,4.66f);
            b.box(trim,-.71f,-10.88f,-.7f,1.42f,.9f,1.4f);
            b.box(trim,-.55f,-5.76f,-4.92f,1.1f,n==3?3.15f:3.87f,.77f);
            for(int k:new int[]{-1,1}){
                b.box(MAIL,k*4.18f-.43f,-5.08f,-3.1f,.86f,5,6.8f);
                b.box(IRON,k*3.96f-.57f,-5.04f,-4.57f,1.14f,4.35f,3.36f);
                b.box(trim,k*3.96f-.45f,-4.2f,-4.81f,.9f,1.01f,.54f);
            }
            if(n==4){
                b.box(DARK,-3.92f,-2.89f,-4.65f,7.84f,2.95f,1.7f);
                b.box(IRON,-3.95f,-2.61f,-4.9f,7.9f,2.08f,.66f);
                for(int i=-2;i<=2;i++)b.box(DARK,i*1.3f-.21f,-2.32f,-5.03f,.42f,1.48f,.32f);
                b.rot(c,-1.02f,-14.27f,-1.13f,2.04f,4.46f,2.55f,-.25f,0,0);
                b.rot(c,-.97f,-14.36f,.63f,1.94f,1.91f,6.86f,-.37f,0,0);
                b.rot(c,-.8f,-12.52f,6.6f,1.6f,3.2f,1.73f,-.3f,0,0);
            }
        }
    }
    private static void homespun(Shape b,int variant,int dye){
        if(variant>=3){
            boolean wrap=variant==3;
            b.box(wrap?IVORY:PAD,-4.36f,-.3f,-2.4f,8.72f,12.68f,4.8f);
            if(wrap){
                b.box(HIDE,-4.48f,.1f,-2.57f,8.96f,9.81f,5.14f);
                b.box(BOOT,-.57f,.18f,-2.68f,1.14f,8.91f,.27f);
                for(int i=0;i<3;i++)b.rot(TAN,-1.16f,2.43f+i*1.85f,-2.85f,2.26f,.34f,.31f,0,0,.15f);
                b.box(HIDE,-4.58f,-.67f,-2.63f,9.16f,1.87f,5.26f);
                b.box(BOOT,-4.52f,8.44f,-2.76f,9.04f,1.3f,5.52f);
                b.box(BRONZE,1.31f,8.39f,-2.98f,1.48f,1.44f,.44f);
            }else{
                b.box(HIDE,-4.48f,8.87f,-2.61f,8.96f,.91f,5.22f);
                for(int k:new int[]{-1,1}){
                    b.rot(TAN,-.57f,-.72f,k*2.55f-.23f,.89f,11.98f,.46f,0,0,-.64f);
                    b.rot(LINEN,-.42f,-.64f,k*2.8f-.11f,.22f,11.74f,.22f,0,0,-.64f);
                }
                b.box(BOOT,1.61f,8.52f,-3.14f,2.98f,3.44f,1.87f);
                b.box(HIDE,1.49f,8.33f,-3.38f,3.23f,1.66f,2.04f);
                b.box(TAN,2.63f,9.18f,-3.51f,1.01f,1.35f,.42f);
            }
            return;
        }
        int cloth=variant==0?LINEN:variant==1?IVORY:PAD;
        b.box(cloth,-4.39f,-.25f,-2.46f,8.78f,12.55f,4.92f);
        // The livery hangs over the chest; keep the arms and hem undyed.
        b.box(dye,-3.49f,.26f,-2.66f,6.98f,8.95f,5.32f);
        b.box(cloth,-.7f,.17f,-2.82f,1.4f,2.11f,.37f);
        b.box(BOOT,-4.54f,8.28f,-2.83f,9.08f,1.27f,5.66f);
        b.box(BRONZE,-1.07f,8.23f,-3.02f,1.82f,1.38f,.45f);
        b.rot(HIDE,-.6f,-.52f,-2.96f,1.18f,10.18f,.44f,0,0,variant==1?-.71f:.71f);
        b.box(HIDE,2.2f,8.78f,-3.27f,2.1f,2.32f,1.72f);
        b.box(TAN,2.06f,8.77f,-3.47f,2.36f,.71f,1.99f);
        if(variant==2){
            b.box(HIDE,-5.16f,-.83f,-2.96f,10.32f,1.79f,6.04f);
            b.box(TAN,-4.4f,-1.47f,2.7f,8.8f,2.92f,1.97f);
            b.box(HIDE,-3.67f,.86f,2.89f,7.34f,2.36f,1.47f);
            b.box(HIDE,-2.68f,2.95f,2.83f,5.36f,1.48f,1.22f);
            b.box(BRONZE,-2.54f,-.08f,-3.25f,1.25f,1.29f,.53f);
        }
    }
    private static void sleeve(Shape b,int variant,int dye,int side){
        if(variant>=3){
            boolean wrap=variant==3;
            b.box(wrap?IVORY:PAD,side-2.33f,-2.34f,-2.33f,4.66f,wrap?10.05f:6.85f,4.66f);
            if(wrap){
                b.box(HIDE,side-2.41f,-2.43f,-2.45f,4.82f,1.83f,4.9f);
                b.box(BOOT,side-2.4f,6.05f,-2.39f,4.8f,1.86f,4.78f);
            }else{
                b.box(PAD,side-2.54f,2.1f,-2.51f,5.08f,1.93f,5.02f);
                b.box(TAN,side-2.43f,3.89f,-2.39f,4.86f,.7f,4.78f);
                if(side<0)b.box(HIDE,side-2.27f,6.47f,-2.3f,4.54f,1.08f,4.6f);
            }
            return;
        }
        int cloth=variant==0?LINEN:variant==1?IVORY:PAD;
        b.box(cloth,side-2.32f,-2.34f,-2.32f,4.64f,9.78f,4.64f);
        b.box(HIDE,side-2.36f,5.52f,-2.37f,4.72f,2.44f,4.74f);
        b.box(TAN,side-2.41f,5.11f,-2.46f,4.82f,.85f,4.92f);
        if(variant==0)b.box(PAD,side-2.41f,-1.59f,-2.45f,4.82f,.71f,4.9f);
        if(variant==1)b.box(LINEN,side-2.46f,2.87f,-2.5f,4.92f,1.52f,5);
        if(variant==2)b.box(HIDE,side-2.39f,-2.4f,-2.44f,4.78f,1.66f,4.88f);
    }
    private static void coat(Shape b,int n,int c){
        if(n==WEDDING){
            b.box(LINEN,-4.32f,-.36f,-2.42f,8.64f,12.93f,4.84f);
            b.box(BLACK,-4.41f,-.19f,1.64f,8.82f,10.29f,1.02f);
            for(int k:new int[]{-1,1}){
                b.box(BLACK,2.58f*k-1.87f,-.12f,-2.61f,3.74f,10.29f,5.22f);
                b.box(c,1.01f*k-.28f,.23f,-2.82f,.56f,8.36f,.37f);
                b.rot(c,1.91f*k-1.58f,-.42f,-2.86f,3.16f,1.15f,.61f,0,0,-.31f*k);
                b.rot(GOLD,1.97f*k-1.32f,.65f,-2.94f,2.64f,.29f,.33f,0,0,-.31f*k);
            }
            for(int j=0;j<3;j++){
                b.box(BOOT,-1.5f,2.47f+j*1.94f,-2.95f,3,.41f,.33f);
                b.box(GOLD,.72f,2.26f+j*1.94f,-3.1f,.76f,.8f,.44f);
            }
            b.box(HIDE,-4.52f,8.34f,-2.78f,9.04f,1.18f,5.56f);
            b.box(GOLD,-1.14f,8.23f,-2.98f,2.28f,1.39f,.51f);
            b.box(BOOT,-.79f,8.52f,-3.08f,1.58f,.82f,.33f);
            b.rot(GOLD,-3.47f,1.6f,-2.95f,1.13f,1.13f,.53f,0,0,.785f);
            b.box(c,-3.24f,1.81f,-3.04f,.67f,.7f,.25f);
            return;
        }
        int base=n==0?LINEN:n==1?PAD:n<=3?MAIL:DARK;
        int trim=n>=4?GOLD:TAN;
        b.box(base,-4.32f,-.34f,-2.41f,8.64f,12.58f,4.82f);
        b.box(c,-4.48f,.21f,-2.56f,8.96f,8.64f,5.12f);
        if(n==0||n==1){
            b.box(LINEN,-.47f,.28f,-2.73f,.94f,3.66f,.31f);
            if(n==1)b.rot(HIDE,-.73f,-.64f,-2.77f,1.46f,10.67f,.36f,0,0,.72f);
        }
        if(n==2) {
            b.box(MAIL,-4.55f,0,-2.66f,9.1f,2,5.32f);
            b.box(c,-3.12f,1,-2.8f,6.24f,10.95f,5.6f);
        }
        if(n==3){
            for(int r=0;r<4;r++){
                b.box(r%2==0?BRONZE:HIDE,-4.54f,1.13f+1.89f*r,-2.72f,9.08f,1.76f,5.44f);
                for(int a=-2;a<=2;a++)b.box(GOLD,a*1.76f-.18f,1.37f+r*1.89f,-2.97f,.36f,.43f,.44f);
            }
            for(int k:new int[]{-1,1})b.box(HIDE,k*3.04f-.53f,-.55f,-2.88f,1.06f,8.84f,1);
        }
        if(n>=4){
            b.box(IRON,-4.64f,.39f,-2.87f,9.28f,5.94f,5.74f);
            b.box(n==5?SILVER:IRON,-3.04f,1.69f,-3.39f,6.08f,4.14f,1.21f);
            b.box(n==5?GOLD:SILVER,-.3f,1.44f,-3.63f,.6f,4.84f,.55f);
            for(int i=0;i<3;i++){
                b.box(i==0?DARK:IRON,-4.48f,6.04f+i*1.08f,-2.83f,8.96f,.96f,5.66f);
            }
            for(int k:new int[]{-1,1})b.rot(trim,k*2.34f-.29f,-.47f,-3.37f,.58f,4.56f,.57f,0,0,k*.85f);
        }
        b.box(HIDE,-4.73f,8.61f,-3.01f,9.46f,1.56f,6.02f);
        b.box(trim,-1.05f,8.53f,-3.46f,2.1f,1.72f,.62f);
        b.box(HIDE,-.54f,8.93f,-3.6f,1.08f,.92f,.28f);
        b.box(TAN,-4.54f,9.18f,-3.87f,2.22f,2.55f,1.74f);
        b.box(GOLD,-3.66f,9.8f,-4.04f,.61f,.6f,.21f);
        b.rot(BOOT,3.91f,9.14f,-.48f,1.24f,8.23f,1.43f,.48f,0,-.06f);
        b.rot(BRONZE,3.51f,8.46f,-2.68f,2.24f,.64f,2.39f,.48f,0,0);
    }
    static int clothFor(int side){return switch(side){
        case 0,1,2,3->8+side;case 4,5,6,7->28+side;case 8->12;default->13;
    };}

    // Forge gives us the same hand transform that PlayerRenderer receives. Its neutral
    // pose has a five-pixel shoulder offset and bobModelPart(0) adds a ±0.1 roll.
    // Preserve the hand swing and item. Only a custom complexion replaces skin here.
    static void sleeve(net.minecraftforge.client.event.RenderArmEvent e){
        var player=e.getPlayer();
        if(player.isInvisible()||!(player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST)
                .getItem() instanceof Armoury.Piece shirt)||shirt.slot!=1)return;
        int code=Armoury.visage(player);
        if(code!=0)VisageLook.hand(e,code);
        int side=e.getArm()==net.minecraft.world.entity.HumanoidArm.RIGHT?-1:1;
        int arm=side*("slim".equals(player.getModelName())?2:1);
        int feast=Armoury.ceremony(player);
        var sleeve=part(ARM,feast>0?WEDDING:shirt.design,clothFor(Armoury.colors(player)),arm);
        var pose=e.getPoseStack();
        pose.pushPose();
        try{
            pose.translate(side*5/16f,(Math.abs(arm)==2?2.5f:2)/16f,0);
            pose.mulPose(Axis.ZP.rotation(-side*.1f));
            var buf=e.getMultiBufferSource().getBuffer(RenderType.entityCutoutNoCull(SHEET));
            sleeve.render(pose,buf,e.getPackedLight(),OverlayTexture.NO_OVERLAY);
            if((feast==2||feast==0&&shirt.design<=1)&&e.getArm()==player.getMainArm())
                part(THREAD,0,0,arm).render(pose,buf,e.getPackedLight(),OverlayTexture.NO_OVERLAY);
        }finally{
            pose.popPose();
        }
    }
    // The seamstress's first repair. This belongs to the player's sleeve,
    // not to a fabric swatch shared with the rest of the company.
    private static void thread(Shape b,int side){
        float x=(Math.abs(side)==2?.5f:1)*Integer.signum(side);
        float w=Math.abs(side)==2?3:4;
        b.box(8,x-w/2-.44f,6.51f,-2.49f,w+.88f,.32f,4.98f);
        b.rot(8,x-.24f,6.18f,-2.66f,.44f,1.19f,.23f,0,0,-.45f);
        b.box(LINEN,x-.34f,6.42f,-2.71f,.34f,.35f,.12f);
    }
    private static void arm(Shape b,int n,int c,int side){
        int k=Integer.signum(side);
        // Relative to the shoulder joint the slim sleeve spans [-1,2] or [-2,1].
        // A standard sleeve spans [-1,3] or [-3,1]. Clear the .25 outer skin layer.
        float x=(Math.abs(side)==2?.5f:1f)*k,w=Math.abs(side)==2?3:4;
        if(n==WEDDING){
            b.box(LINEN,x-w/2-.31f,-2.31f,-2.31f,w+.62f,10.37f,4.62f);
            b.box(BLACK,x-w/2-.37f,-2.43f,-2.39f,w+.74f,3.53f,4.78f);
            b.box(c,x-w/2-.41f,.82f,-2.44f,w+.82f,.81f,4.88f);
            b.box(c,x-w/2-.38f,5.15f,-2.4f,w+.76f,2.61f,4.8f);
            b.box(GOLD,x-w/2-.41f,5.43f,-2.44f,w+.82f,.38f,4.88f);
            return;
        }
        int shell=n>=4?IRON:n==3?BRONZE:n==2?MAIL:n==1?PAD:LINEN;
        b.box(shell,x-w/2-.31f,-2.31f,-2.31f,w+.62f,9.98f,4.62f);
        b.box(n>=4?DARK:BOOT,x-w/2-.39f,5.1f,-2.42f,w+.78f,2.74f,4.84f);
        b.box(n>=3?GOLD:TAN,x-w/2-.42f,5.26f,-2.52f,w+.84f,.62f,5.04f);
        b.box(c,x-w/2-.38f,-2.49f,-2.44f,w+.76f,3.64f,4.88f);
        if(n<2)return;
        for(int i=0;i<(n>=3?3:2);i++){
            int material=n>=4?(i==2?SILVER:IRON):n==3?BRONZE:IRON;
            float ww=w+1.49f-i*.36f,depth=5.96f-i*.36f;
            b.rot(material,x-ww/2+k*.26f,-3.07f+i*1.33f,-depth/2,ww,1.7f,depth,0,0,.095f*k);
        }
        b.box(n==5?GOLD:TAN,x-.52f,-2.55f,-3.19f,1.04f,.97f,.51f);
        if(n>=4){
            b.box(BOOT,x-w/2-.31f,7.59f,-2.31f,w+.62f,2.73f,4.62f);
            b.box(IRON,x-w/2-.36f,7.31f,-2.36f,w+.72f,1.73f,4.72f);
            b.box(n==5?GOLD:SILVER,x-w/2-.38f,8.76f,-2.41f,w+.76f,.44f,4.82f);
        }
    }
    /** Real service marks are cosmetic. Neither mesh nor colour confers armour. */
     
    /** A single bounded mesh for each animal-independent decoration.
     * -1 means no crest. Zero is the veteran quill, 1/2 are the two offices. */
    static int crestOffice(Soldier s){
        if(!RAISED||s.occupation()!=0||s.face()>=8||s.side()<0||s.captain()||
            s.unitClass()<1||s.unitClass()>3)return -1;
        int marks=s.serviceMarks(),grade=ServiceMarks.grade(marks),rank=ServiceMarks.rank(marks);
        if(grade!=1&&grade!=2)return -1;
        if(rank==ServiceMarks.APPOINTED||rank==ServiceMarks.ACTING)return rank;
        return grade==2&&s.unitClass()!=3?0:-1;
    }
    private static void crest(Shape b,int arm,int office){
        if(office>0){
            int dye=office==ServiceMarks.APPOINTED?8:IVORY;
            if(arm==3){
                for(int k:new int[]{-1,1}){
                    b.rot(dye,k*3.3f-.5f,-13.4f,-.9f,1,4.2f,1.8f,0,0,k*.28f);
                    b.box(GOLD,k*2.86f-.48f,-9.96f,-.76f,.96f,.9f,1.52f);
                }
                return;
            }
            float y=arm==2?-9.3f:-10.6f,w=office==ServiceMarks.APPOINTED?8.4f:5.2f;
            b.box(BOOT,-w/2,y-.2f,-.8f,w,.8f,1.6f);
            b.box(dye,-w/2,y-2.5f,-.55f,w,2.4f,1.1f);
            b.box(arm==2?TAN:BRONZE,-.48f,y-.5f,-.95f,.96f,1.15f,1.9f);
        }else if(arm==1)b.rot(IVORY,-.6f,-13.2f,1.6f,1.2f,3.6f,1.2f,-.3f,0,0);
        else if(arm==2)b.rot(IVORY,3.9f,-12.4f,-1.2f,.6f,5.4f,1.4f,-.22f,0,.3f);
    }
    private static void token(Shape b,int id){
        b.box(HIDE,.87f,8.96f,-4.12f,.95f,1,1.5f);
        switch(id){
            case 0->{
                b.box(TAN,1,9.3f,-4.3f,.6f,4.2f,.6f);
                b.box(IVORY,.3f,13.1f,-4.7f,2,1.5f,1.3f);
                b.box(WOOD,.73f,13.41f,-4.78f,1.14f,.91f,.15f);
            }
            case 1->{
                b.box(WOOD,1,9.1f,-4.3f,.7f,1.9f,.7f);
                b.rot(SILVER,.45f,11,-4.35f,1.8f,1.8f,.6f,0,0,.785f);
                b.box(SILVER,1.05f,11.9f,-4.35f,.6f,2.2f,.5f);
            }
            case 2->{
                b.box(IVORY,.2f,9.5f,-4.35f,2.9f,3.5f,.5f);
                b.box(8,1.2f,11.4f,-4.5f,.9f,.9f,.2f);
            }
        }
    }
    private static void braid(Shape b,int grade,int side){
        b.box(BOOT,side-2.55f,2.08f,-2.58f,5.1f,grade==2?2.54f:1.42f,5.16f);
        b.box(IVORY,side-2.61f,2.36f,-2.64f,5.22f,.83f,5.28f);
        if(grade==2)b.box(GOLD,side-2.61f,3.54f,-2.64f,5.22f,.79f,5.28f);
    }
    /** Over the sword arm: shield, crossed blades, bullseye, twin shafts,
     * lance pennant and wing. Raised thread stays just off the coat's face. */
    private static void device(Shape b,int design,boolean plated){
        float x=plated?-1.36f:-1.12f,z=plated?-3.36f:-2.65f;
        b.box(BOOT,x-1.79f,-2.57f,z,3.58f,3.57f,plated?.66f:.4f);
        b.box(design%2==1?BLACK:8,x-1.62f,-2.43f,z-.09f,3.24f,3.25f,.15f);
        z-=.25f;
        switch(design){
            case 1->{
                b.box(IVORY,x-1.17f,-1.99f,z,2.34f,1.56f,.2f);
                b.box(IVORY,x-.71f,-.47f,z,1.42f,.73f,.2f);
                b.box(BRONZE,x-.22f,-1.98f,z-.08f,.44f,2.16f,.12f);
            }
            case 2->{
                b.rot(IVORY,x-.32f,-2.26f,z,.64f,2.89f,.21f,0,0,.73f);
                b.rot(GOLD,x-.32f,-2.26f,z-.07f,.64f,2.89f,.21f,0,0,-.73f);
            }
            case 3->{
                b.rot(IVORY,x-.94f,-1.74f,z,1.88f,1.88f,.21f,0,0,.7854f);
                b.box(8,x-.42f,-1.22f,z-.12f,.84f,.84f,.18f);
            }
            case 4->{
                b.rot(IVORY,x-1.03f,-2.13f,z,.57f,2.66f,.22f,0,0,.41f);
                b.rot(IVORY,x+.24f,-2.13f,z,.57f,2.66f,.22f,0,0,.41f);
            }
            case 5->{
                b.box(GOLD,x-.99f,-2.18f,z,.51f,2.75f,.2f);
                b.box(IVORY,x-.43f,-1.89f,z,1.71f,.57f,.2f);
                b.box(IVORY,x-.43f,-1.32f,z,1.06f,.56f,.2f);
            }
            case 6->{
                for(int i=0;i<3;i++)b.box(IVORY,x-1.26f,-1.98f+i*.82f,z,2.58f-i*.7f,.62f,.21f);
            }
        }
    }
    /** A full captain wears a gold-edged madder shoulder knot. A temporary
     * replacement ties a single strip of undyed linen over the left arm. */
    private static void knot(Shape b,int rank,boolean plated,int side){
        boolean acting=rank==ServiceMarks.ACTING;
        float x=side*(plated?4.09f:3.47f),y=plated?-3.31f:-2.57f;
        float z=plated?3.08f:2.56f;
        float edge=Math.min(x,x-side*2.17f)-.19f;
        int trim=acting?BRONZE:GOLD,dye=acting?IVORY:8;
        b.box(trim,edge,y,-z,2.55f,.51f,2*z);
        b.box(dye,edge+.36f,y-.12f,-z-.1f,1.83f,.47f,2*z+.2f);
        b.box(dye,x-.24f,y+.17f,-1.91f,.48f,3.78f,3.82f);
        b.box(trim,x-.31f,y+3.25f,-2.02f,.62f,.56f,4.04f);
        b.box(trim,x-.36f,y+.8f,-.52f,.72f,1.18f,1.04f);
        // A fold comes down the front as well. A shoulder seen head-on
        // otherwise hides the whole knot behind the facing of the armour.
        float w=side>0?1.99f:1.18f,centre=x-side*(side>0?1.05f:.34f);
        b.box(BOOT,centre-w*.5f,y+.1f,-z-.21f,w,3.43f,.54f);
        b.box(dye,centre-w*.5f+.12f,y+.13f,-z-.34f,w-.24f,3.14f,.22f);
        b.box(trim,centre-w*.5f+.09f,y+2.75f,-z-.43f,w-.18f,.5f,.19f);
        b.box(trim,centre-.38f,y+.72f,-z-.42f,.76f,.78f,.21f);
        b.box(dye,x-.21f,y+3.78f,-1.16f,.42f,acting?1.16f:1.76f,acting?2.32f:.92f);
        if(!acting)b.box(dye,x-.21f,y+3.78f,.24f,.42f,1.76f,.92f);
    }
    private static void skirt(Shape b,int n,int c,int side){
        if(n==WEDDING){
            b.box(BOOT,-2.31f,-.11f,-2.33f,4.62f,6.33f,4.66f);
            b.box(LINEN,-2.38f,-.42f,-2.55f,4.76f,4.82f,5.1f);
            b.box(c,-2.42f,3.1f,-2.62f,4.84f,.75f,5.24f);
            return;
        }
        int mat=n<2?c:n==2?MAIL:n==3?HIDE:IRON;
        b.box(n>2?DARK:HIDE,-2.3f,.06f,-2.31f,4.6f,6.38f,4.62f);
        b.box(mat,-2.34f,-1.14f,-2.53f,4.68f,4.78f,5.06f);
        if(n>=3)for(int i=0;i<3;i++)
            b.box(i==2?BRONZE:mat,-2.24f,-.68f+i*1.44f,-2.76f,4.48f,1.27f,.45f);
        if(n==2||n==5)b.box(c,-1.7f-.19f*side,-.59f,-2.9f,3.36f,5.9f,.44f);
    }
    private static void boot(Shape b,int n){
        if(n==0){
            b.box(HIDE,-2.29f,5.12f,-2.29f,4.58f,4.92f,4.58f);
            b.box(BOOT,-2.34f,9.34f,-2.38f,4.68f,2.66f,4.76f);
            b.box(TAN,-2.37f,10.16f,-3.04f,4.74f,1.46f,5.28f);
            b.box(BOOT,-2.39f,11.58f,-3.14f,4.78f,.48f,5.56f);
            return;
        }
        int iron=n>1?IRON:HIDE;
        b.box(BOOT,-2.3f,5.02f,-2.28f,4.6f,6.75f,4.56f);
        b.box(iron,-2.48f,4.78f,-2.46f,4.96f,1.28f,4.92f);
        b.box(n==3?DARK:BOOT,-2.33f,10,-3.13f,4.66f,2,5.54f);
        b.box(n==3?GOLD:TAN,-2.41f,8.7f,-2.38f,4.82f,.75f,4.76f);
        if(n>=2){
            b.box(iron,-1.73f,5.11f,-2.83f,3.46f,5.24f,.77f);
            b.box(n==3?SILVER:DARK,-1.98f,4.11f,-3.08f,3.96f,2.42f,1.12f);
        }
    }
    private static void scarf(Shape b,int n,int c){
        b.box(n==3?FUR:c,-5.17f,-.94f,-3.31f,10.34f,1.99f,6.62f);
        for(int k:new int[]{-1,1}){
            b.rot(n==3?FUR:c,k*3-2.17f,-.24f,-3.77f,4.34f,1.61f,1.27f,0,0,k*-.39f);
            b.box(n==1?TAN:GOLD,k*3.73f-.79f,.15f,-4.15f,1.58f,1.33f,.58f);
        }
        if(n==1)b.box(c,-3.39f,-.64f,2.79f,6.78f,4.82f,2.25f);
    }
    private static void cape(Shape b,int n,int c,boolean own){
        int h=n==1?11:n==2?17:20;
        int hem=n==1?TAN:n==2?BRONZE:FUR;
        b.box(c,-5,.21f,0,10,h,.72f);
        for(int k:new int[]{-1,1}){
            b.rot(c,4.71f*k-1,1,-.15f,2,h-1,.74f,0,.27f*k,-.061f*k);
            b.box(hem,4.7f*k-.32f,.83f,.55f,.64f,h-.4f,.55f);
            b.box(c,2.41f*k-.47f,.93f,.44f,.94f,h-.77f,.66f);
        }
        b.box(hem,-5,h-.7f,-.12f,10,1.21f,1.16f);
        if(own){
            // A flax patch sewn just above the hem. Keep it clear of the
            // house emblem and let all stitches move with the cloth.
            b.rot(LINEN,-1.85f,h-3.32f,.718f,1.94f,1.62f,.12f,0,0,-.11f);
            for(int i=0;i<3;i++)
                b.rot(8,-1.62f+i*.56f,h-2.97f-i*.065f,.832f,.22f,.91f,.105f,0,0,i==1?-.52f:.48f);
        }
    }
    private static void arms(Shape b,int n){
        int color=n==2?IVORY:GOLD;
        b.box(color,-.54f,4.74f,1,1.08f,5.32f,.65f);
        if(n==4){
            for(int k:new int[]{-1,1})b.rot(WHITE,-.42f,4.74f,1,.84f,5.32f,.68f,0,0,k*1.047f);
        }else if(n==5){
            b.rot(IVORY,-1.69f,4.6f,1.13f,2.02f,3.11f,.55f,0,0,.15f);
            b.box(GOLD,-2.7f,8.7f,1.08f,5.4f,.93f,.65f);
        }else if(n==6){
            b.rot(GOLD,-1.93f,5.12f,1.12f,3.86f,3.86f,.71f,0,0,.785f);
            b.box(IVORY,-1.11f,5.91f,1.5f,2.22f,2.22f,.66f);
        }else if(n==8){
            for(int k:new int[]{-1,1})for(int j=0;j<3;j++)
                b.rot(IVORY,k*1.1f-.35f,4.42f+j*1.89f,1,.7f,2.86f,.69f,0,0,k*.83f);
        }else if(n==0){
            b.rot(color,-1.34f,3.56f,1,2.68f,2.68f,.69f,0,0,.7854f);
            b.box(color,-2.61f,6.17f,1,5.22f,.9f,.69f);
        }else for(int k:new int[]{-1,1}){
            b.rot(color,k*1.31f-.57f,4.13f,1,1.14f,4.16f,.64f,0,0,k*(n==1?.43f:-.68f));
            b.box(color,k*1.36f-.43f,n==2?8:3.5f,1,.86f,1.34f,.67f);
        }
    }
    private static void trade(Shape b,int job,int c){
        if(job==2){ // Merchant with a framed pack, bedroll and measuring purse.
            b.box(HIDE,-4.72f,.32f,2.52f,9.44f,9.52f,4.76f);
            b.box(TAN,-4.88f,1.04f,6.71f,9.76f,4.52f,1.45f);
            b.box(LINEN,-5.57f,-2.36f,3.21f,11.14f,3.75f,3.84f);
            for(int k:new int[]{-1,1}){
                b.box(BOOT,k*2.85f-.68f,-2.64f,3.07f,1.36f,4.28f,4.23f);
                b.box(HIDE,k*2.85f-.51f,-.68f,-3.06f,1.02f,9.44f,.72f);
                b.box(TAN,k*2.69f-1.52f,7.31f,-4.07f,3.04f,3.81f,1.38f);
                b.box(GOLD,k*2.69f-.52f,8.64f,-4.37f,1.04f,.76f,.51f);
            }
        }else if(job==3) {
            b.rot(HIDE,-.63f,-.24f,-3.46f,1.26f,11.01f,.51f,0,0,-.76f);
            b.box(TAN,2.12f,7.67f,-4.12f,3.93f,3.95f,2.43f);
            b.rot(LINEN,3.04f,5.66f,-3.77f,1.66f,2.14f,1.76f,0,0,.35f);
            b.box(8,3.56f,6.06f,-4.13f,1.01f,.89f,.48f);
        }else if(job==4){
            b.box(LINEN,-2.76f,3.17f,-3.05f,5.52f,5.31f,.42f);
            b.box(LINEN,-3.92f,9.74f,-3.08f,7.84f,4.65f,.42f);
        }
    }
    private static void badge(Shape b,int n,int c){
        switch(n){
            case 8 -> { // gilt sun and two rows of heavy chain
                for(int k:new int[]{-1,1})b.rot(GOLD,k*1.97f-.42f,-.24f,-3.92f,.84f,5.19f,.51f,0,0,k*.9f);
                b.rot(GOLD,-1.13f,2.56f,-4.14f,2.26f,2.26f,.74f,0,0,.785f);
                b.box(c,-.71f,2.99f,-4.44f,1.42f,1.42f,.4f);
            }
            case 9 -> { // cross-body sash and a rolled map
                b.rot(c,-1.16f,-.4f,-3.81f,2.32f,11.7f,.51f,0,0,.78f);
                b.rot(GOLD,-2.03f,.01f,-3.97f,.42f,11.68f,.5f,0,0,.78f);
                b.rot(IVORY,2.78f,7.22f,-4.18f,1.67f,6.27f,1.71f,.15f,0,.37f);
            }
            case 10 -> {
                b.box(BOOT,-4.64f,2.31f,-3.82f,9.28f,1.54f,.61f);
                b.box(BOOT,-4.64f,5.37f,-3.82f,9.28f,1.54f,.61f);
                for(int k=0;k<3;k++)b.box(SILVER,1.13f+k,2.66f,-4.28f,.48f,3.73f,.55f);
            }
            case 11 -> {
                for(int k:new int[]{-1,1})b.rot(FUR,k*3.18f-1.47f,-.83f,-4.05f,2.94f,8.5f,1.04f,0,0,-k*.31f);
                b.box(GOLD,-1.01f,2.25f,-4.31f,2.02f,2.02f,.54f);
            }
            case 12 -> {
                b.box(c,-2.61f,1.86f,-3.89f,5.22f,12.77f,.57f);
                b.rot(IVORY,-1.4f,3.05f,-4.14f,2.8f,2.8f,.62f,0,0,.78f);
                b.box(GOLD,-.36f,5.77f,-4.04f,.72f,7.57f,.53f);
                b.box(GOLD,-2.64f,12.86f,-4.02f,5.28f,.67f,.41f);
            }
            case 13 -> {
                for(int k=0;k<4;k++)b.rot(BRONZE,-3.88f+k*1.78f,1.4f,-3.59f,1.52f,4.69f,.44f,.08f,0,.46f);
                b.box(c,-4.83f,7.5f,-3.57f,9.66f,2.48f,.86f);
            }
            case 14 -> {
                for(int k=-2;k<=2;k++)b.box(TAN,k*1.52f-.41f,2.05f,-3.23f,.82f,3.67f,.55f);
                b.rot(BOOT,-.73f,-1.21f,-3.66f,1.46f,12.05f,.59f,0,0,-.7f);
            }
            case 15 -> {
                b.box(c,-4.69f,1.14f,-3.89f,9.38f,5.76f,.42f);
                for(int k:new int[]{-1,1})b.rot(GOLD,-.47f,.43f,-4.09f,.94f,7.4f,.47f,0,0,k*.85f);
            }
            case 16,28->{
                b.box(37,-5.16f,-.65f,-3.69f,10.32f,2.15f,7.38f);
                for(int k:new int[]{-1,1})b.rot(FUR,k*3.41f-1,-.54f,-3.83f,2.08f,4.82f,1.16f,.045f,0,k*.6f);
                b.box(n==16?SILVER:BOOT,-.68f,1.78f,-4.26f,1.36f,2.72f,.51f);
                if(n==28){
                    b.box(BOOT,-4.25f,8.17f,-3.27f,8.5f,1.46f,.67f);
                    for(int k=0;k<3;k++)b.box(BRONZE,1.1f+k*.86f,9.28f,-3.57f,.49f,1.55f+k*.52f,.47f);
                }
            }
            case 17,22,31->{
                int trim=n==17?SILVER:n==22?GOLD:BRONZE;
                b.box(n==17?MAIL:HIDE,-4.35f,1.44f,-3.14f,8.7f,7,1);
                for(int k=0;k<4;k++){
                    b.box(k%2==0?c:trim,-4.31f,1.66f+k*1.75f,-3.26f,8.62f,1.36f,.54f);
                    for(int j=-1;j<=1;j++)b.box(trim,j*2.76f-.26f,2.13f+k*1.75f,-3.56f,.52f,.5f,.55f);
                }
                b.rot(BOOT,-.8f,-.59f,-3.85f,1.52f,11.52f,.43f,.04f,0,-.81f);
            }
            case 18,29->{
                b.rot(c,-.97f,-1.69f,-3.73f,1.94f,12.67f,.57f,0,0,.72f);
                for(int k:new int[]{-1,1})b.rot(n==18?GOLD:TAN,k*2-.32f,-.34f,-3.94f,.64f,6.18f,.65f,0,0,k*.75f);
                b.rot(GOLD,-.9f,4.03f,-4.29f,1.8f,1.8f,.55f,0,0,.785f);
                b.box(n==18?IVORY:HIDE,-4.16f,7.65f,-3.91f,3.17f,3.73f,1.83f);
            }
            case 19,25->{
                b.box(n==19?33:9,-4.36f,1.9f,-3.02f,8.72f,8.53f,.57f);
                for(int k=0;k<3;k++)b.rot(n==19?GOLD:TAN,-.44f+k*.71f,-1.1f,-3.97f-k*.1f,.78f,12.67f,.77f,0,0,.78f);
                b.rot(TAN,2.29f,3.83f,-4.36f,1.51f,6.33f,1.22f,0,0,-.12f);
            }
            case 20->{
                for(int k=0;k<4;k++)for(int j=-2;j<=2;j++)
                    b.rot((k+j)%2==0?GOLD:BRONZE,j*1.62f-.73f,1.31f+k*1.71f,-3.68f,1.46f,1.88f,.56f,-.27f,0,0);
                b.box(c,-4.83f,7.69f,-3.42f,9.66f,1.96f,6.84f);
            }
            case 21,30->{
                for(int i=0;i<3;i++)b.box(i==0?GOLD:IVORY,-4.52f,-.5f+i,-3.48f,9.04f,.96f,6.96f);
                b.rot(n==21?GOLD:36,-1.41f,1.81f,-3.9f,2.82f,2.82f,.72f,0,0,.785f);
                b.box(n==21?8:GOLD,-.63f,2.49f,-4.31f,1.26f,1.26f,.6f);
                if(n==30)b.rot(IVORY,2.11f,6.17f,-3.94f,1.98f,7.66f,1.84f,.25f,0,.28f);
            }
            case 23,26->{
                b.rot(BOOT,-.68f,-1.84f,-3.41f,1.36f,13.52f,.73f,0,0,-.62f);
                for(int i=0;i<3;i++)b.rot(n==23?GOLD:IVORY,-1.29f+i*1.53f,6.4f+i,-3.79f,1.31f,1.31f,.44f,0,0,.785f);
                b.box(HIDE,-4.6f,7.92f,-3.84f,3.44f,4.71f,1.96f);
            }
            case 24->{
                b.box(LINEN,-3.14f,1.68f,-2.85f,6.28f,8.86f,.72f);
                b.box(IVORY,-4.26f,9.71f,-3.11f,8.52f,5.11f,.46f);
                b.box(HIDE,-4.45f,7.49f,-3.86f,4.64f,3.08f,1.48f);
                for(int i=0;i<3;i++){
                    b.box(i==0?8:i==1?LINEN:9,-4.11f+i*1.24f,6.28f,-3.64f,.94f,1.65f,.99f);
                    b.rot(SILVER,-3.9f+i*1.24f,5.47f,-3.49f,.28f,1.48f,.28f,0,0,.11f*i);
                }
            }
            case 27->{
                b.box(BOOT,-3.54f,1.89f,-3.29f,7.08f,10.12f,1.3f);
                b.box(HIDE,-4.18f,9.72f,-3.32f,8.36f,5.67f,.67f);
                for(int k:new int[]{-1,1})b.box(HIDE,k*2.29f-.57f,-.6f,-3.39f,1.14f,4.2f,.64f);
                b.rot(WOOD,3.73f,5.27f,-3.88f,.94f,7.25f,.87f,0,0,-.13f);
                b.box(DARK,2.06f,4.05f,-4.36f,3.98f,2.23f,1.92f);
            }
        }
    }
    private static void features(Shape b,int n,int c){
        int hair=HAIR[n];
        if(n!=27&&n!=15)b.box(hair,-4.21f,-8.54f,-4.17f,8.42f,1.73f,8.34f);
        for(int k:new int[]{-1,1})b.box(hair,k*4.06f-.39f,-7.48f,-2.69f,.78f,3.31f,6.92f);
        if(n==9||n==12||n==5||n==16||n==18||n==23||n==24||n==26||n==28){
            b.box(hair,-4.06f,-6.6f,3.28f,8.12f,6.7f,1.62f);
            b.box(hair,-1.91f,-5.4f,4.49f,3.82f,3.67f,2.72f);
            for(int i=0;i<3;i++)b.box(i==1?GOLD:hair,2.98f,-4.7f+i*2.53f,-4.5f,1.6f,2.62f,1.38f);
            if(n==23||n==26)for(int i=0;i<4;i++)b.box(i==2?TAN:hair,-4.51f,-3.28f+i*1.85f,-4.64f,1.49f,1.94f,1.39f);
        }else if(n<16&&(n%3!=0||n==15)&&n!=11||n==17||n==20||n==22||n==25||n==27||n==31){
            // Leave the six central lip texels and both mouth corners free.
            for(int k:new int[]{-1,1})b.box(hair,k*2.84f-.72f,-1.9f,-4.4f,1.44f,2.17f,.72f);
            b.box(hair,-2.24f,-.93f,-4.38f,4.48f,1.19f,.7f);
            b.box(hair,-2.8f,-.49f,-4.55f,5.6f,n==8||n==15?2.77f:1.24f,1.44f);
            if(n==8||n==15)b.box(n==8?hair:BRONZE,-1.76f,1.28f,-4.26f,3.52f,1.93f,1.36f);
        }
        if(n==16||n==9)b.box(n==16?SILVER:GOLD,-4.46f,-6.41f,-4.49f,8.92f,.89f,8.98f);
        if(n==12){
            for(int k:new int[]{-1,1}){
                b.rot(GOLD,k*4.74f-.34f,-11.66f,-2.57f,.68f,5.12f,.85f,0,0,k*.43f);
                b.rot(GOLD,k*4.29f-.31f,-11.03f,-2.61f,.62f,2.47f,.71f,0,0,k*-.1f);
            }
        }
        if(n==16)for(int k=-2;k<=2;k++)
            b.rot(k%2==0?IVORY:SILVER,k*1.72f-.69f,-7.07f,-4.72f,1.38f,1.38f,.62f,0,0,.785f);
        if(n==17||n==22){
            b.box(MAIL,-4.53f,-6.23f,1.69f,9.06f,6.3f,2.88f);
            b.box(IRON,-4.58f,-8.94f,-4.51f,9.16f,3.35f,9.02f);
            b.box(DARK,-3.49f,-10.39f,-3.51f,6.98f,1.68f,7.02f);
            b.box(n==17?SILVER:GOLD,-1.82f,-11.24f,-1.72f,3.64f,1.55f,3.44f);
            if(n==17){
                b.box(SILVER,-.45f,-10.25f,-4.89f,.9f,7.63f,.76f);
                for(int k:new int[]{-1,1})b.rot(IRON,k*4.54f-.62f,-9.68f,-.5f,1.24f,2.22f,1,0,0,k*.53f);
            }else b.box(38,-4.91f,-7.26f,-4.96f,9.82f,1.89f,9.92f);
        }
        if(n==18||n==29){
            b.box(GOLD,-4.56f,-2.92f,-.85f,.79f,1.73f,.72f);
            if(n==18){
                b.box(hair,-2.57f,-10.27f,.11f,5.14f,3.96f,4.84f);
                b.rot(GOLD,-.34f,-12.64f,1.94f,.68f,8,1,0,0,.96f);
            }
        }
        if(n==20||n==21||n==24||n==30){
            int cloth=n==24?IVORY:n==30?36:c;
            b.box(cloth,-4.52f,-9.32f,-4.53f,9.04f,2.67f,9.06f);
            b.box(cloth,-4.61f,-7.39f,2.53f,9.22f,8.77f,2.61f);
            for(int k:new int[]{-1,1}){
                b.rot(cloth,k*4.04f-.71f,-7.23f,n==24?-.37f:-2.86f,1.42f,n==20?3.53f:8.61f,n==24?4.95f:7.19f,.03f,0,k*.08f);
                b.rot(n==24?LINEN:cloth,k*2.17f-2.72f,-7.94f,-4.69f,5.44f,1.58f,2.28f,0,0,-k*.30f);
            }
            if(n==21)b.rot(GOLD,-.96f,-6.74f,-5.08f,1.92f,1.92f,.5f,0,0,.785f);
            if(n==24)b.rot(LINEN,2.32f,-3.06f,4.92f,2.04f,4.88f,1.32f,.37f,0,-.33f);
        }
        if(n==19||n==25||n==28||n==31){
            boolean winter=n==28||n==31;
            b.box(c,-4.51f,-9.47f,-4.25f,9.02f,3.05f,8.5f);
            b.rot(c,-3.46f,-10.25f,-3.48f,7.84f,1.96f,7.21f,-.22f,0,.12f);
            b.box(winter?38:c,-4.83f,-7.66f,-4.84f,9.66f,winter?2.23f:1.16f,9.68f);
            if(winter)for(int k:new int[]{-1,1})b.box(n==28?FUR:25,k*4.44f-.53f,-6.2f,-2.71f,1.06f,5.61f,6.38f);
            if(n==25)b.box(9,-5.02f,-6.16f,-5.74f,10.04f,.86f,3.16f);
        }
        if(n==19||n==29||n==31)for(int k:new int[]{-1,1}){
            b.rot(hair,1.27f*k-1.22f,-2.99f,-4.52f,2.44f,.34f,.59f,0,0,k*.07f);
            b.rot(hair,2.68f*k-.54f,-2.92f,-4.67f,1.08f,.67f,.79f,0,0,k*(n==19?-.25f:.13f));
        }
        if(n==23){
            b.box(35,-4.36f,-6.92f,-4.38f,8.72f,1.57f,8.76f);
            for(int k=-2;k<=2;k++)b.rot(39,k*1.52f-.37f,-6.65f,-4.63f,.74f,.74f,.52f,0,0,.785f);
        }
        if(n==26){
            b.box(10,-4.68f,-8.99f,-4.47f,9.36f,2.64f,9.18f);
            b.rot(10,-3.25f,-10.14f,-3.62f,6.5f,2.48f,7.96f,.35f,0,0);
            b.box(10,-4.72f,-6.67f,2.46f,9.44f,7.43f,2.58f);
            for(int k:new int[]{-1,1})b.box(10,k*4.44f-.61f,-6.57f,-3.4f,1.22f,6.09f,7.82f);
        }
        if(n==10)b.box(BOOT,-3.72f,-4.99f,-4.28f,2.97f,2.24f,.43f);
        if(n==11)b.box(GOLD,-4.43f,-2.65f,-.73f,.75f,1.49f,1);
        if(n==14)b.box(c,-4.35f,-6.82f,-4.32f,8.7f,1.18f,8.64f);
    }
    private static void quiver(Shape b){
        // A pair of leather loops bridges the sloping case to the shoulder and belt.
        b.box(BOOT,-.15f,3.85f,-3.58f,1.18f,1.23f,3.78f);
        b.box(BOOT,-.66f,8.43f,-2.58f,1.46f,1.13f,2.78f);
        b.box(HIDE,-1.91f,.09f,0,3.82f,11.88f,3.71f);
        b.box(TAN,-2.1f,.14f,-.24f,4.2f,1.38f,4.19f);
        b.box(BRONZE,-2.05f,10.77f,-.18f,4.1f,1.21f,4.07f);
        for(int i=0;i<5;i++){
            float x=i%3*1.12f-1.33f,z=i/3*1.16f+1.6f,top=-3.67f-i%3;
            b.box(WOOD,x,top,z,.37f,6.11f,.37f);
            b.box(i%2==0?IVORY:8,x-.21f,top,z-.15f,.77f,2.23f,.74f);
        }
    }
    /** Last piece on the back, in the existing cape frame when worn. The foot of
     * the case stays near the belt while the fletching clears the rotating hood. */
    private static void wearQuiver(PoseStack pose,VertexConsumer buf,int light,boolean cloaked){
        pose.translate(-5.5f/16,(cloaked?3.5f:2.5f)/16,(cloaked?4.5f:6.25f)/16);
        pose.mulPose(Axis.XP.rotationDegrees(cloaked?-10:-14));
        pose.mulPose(Axis.ZP.rotationDegrees(-36));
        part(ARROWS,0,0,0).render(pose,buf,light,OverlayTexture.NO_OVERLAY);
    }
    /** Secondary player render path for articulated elbows, knees and waist.
     * Pieces reuse the same authored geometry and colour atlas as vanilla and NPCs.
     * Every offset below is a rest-space coordinate in the original 16 px block. */
    private static void wear(EpicArmour.Rig rig,EpicArmour.Joint joint,float x,float y,
                             ModelPart piece,PoseStack pose,VertexConsumer buf,int light){
        pose.pushPose();
        try{
            rig.apply(joint,pose,x,y);
            piece.render(pose,buf,light,OverlayTexture.NO_OVERLAY);
        }finally{pose.popPose();}
    }
    static void articulated(net.minecraft.client.player.AbstractClientPlayer player,EpicArmour.Rig rig,
                             PoseStack pose,MultiBufferSource src,int light,float partial,int code){
        int side=Armoury.colors(player),cloth=clothFor(side);
        int helm=Armoury.get(player,0),body=Armoury.get(player,1);
        int boots=Armoury.get(player,2),cloak=Armoury.get(player,3);
        int feast=Armoury.ceremony(player);
        if(feast>0){helm=cloak=0;body=WEDDING;boots=1;}
        boolean slim="slim".equals(player.getModelName());
        VertexConsumer v=src.getBuffer(RenderType.entityCutoutNoCull(SHEET));
        if(code!=0){
            pose.pushPose();
            try{
                rig.apply(EpicArmour.Joint.head,pose,0,0);
                VisageHair.draw(code,helm,pose,v,light);
            }finally{pose.popPose();}
        }
        if(helm>0)wear(rig,EpicArmour.Joint.head,0,0,part(HAT,helm,cloth,0),pose,v,light);
        wear(rig,EpicArmour.Joint.chest,0,0,part(BREAST,body,cloth,0),pose,v,light);
        wear(rig,EpicArmour.Joint.torso,0,0,part(BELT,body,cloth,0),pose,v,light);
        for(int k=-1;k<=1;k+=2){
            int which=slim?k*2:k;
            wear(rig,k<0?EpicArmour.Joint.armR:EpicArmour.Joint.armL,k*5,slim?2.5f:2,
                part(SHOULDER,body,cloth,which),pose,v,light);
            wear(rig,k<0?EpicArmour.Joint.handR:EpicArmour.Joint.handL,k*5,slim?2.5f:2,
                part(GAUNTLET,body,cloth,which),pose,v,light);
            if((feast==2||body<=1)&&(k<0)==(player.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT))
                wear(rig,k<0?EpicArmour.Joint.handR:EpicArmour.Joint.handL,k*5,slim?2.5f:2,
                    part(THREAD,0,0,which),pose,v,light);
            wear(rig,k<0?EpicArmour.Joint.thighR:EpicArmour.Joint.thighL,k*1.95f,12,
                part(LEG,body,cloth,k),pose,v,light);
            wear(rig,k<0?EpicArmour.Joint.legR:EpicArmour.Joint.legL,k*1.95f,12,
                part(SHOES,boots,0,0),pose,v,light);
        }
        boolean archery=feast==0&&player.getMainHandItem().is(Items.BOW);
        if(cloak>0||archery){
            if(cloak>0)wear(rig,EpicArmour.Joint.chest,0,0,part(SCARF,cloak,cloth,0),pose,v,light);
            pose.pushPose();
            try{
                rig.apply(EpicArmour.Joint.chest,pose,0,0);
                if(cloak>0){
                    pose.translate(0,0,.201);
                    float flutter=9+Math.min(1,player.walkAnimation.speed(partial))*18+
                        (float)Math.sin((player.tickCount+partial)*.086)*1.1f;
                    pose.mulPose(Axis.XP.rotationDegrees(player.isPassenger()?32:player.isCrouching()?24:flutter));
                    part(CAPE,cloak,cloth,1).render(pose,v,light,OverlayTexture.NO_OVERLAY);
                    if(cloak>=2)part(HERALDRY,Math.max(0,side),0,0).render(pose,v,light,OverlayTexture.NO_OVERLAY);
                }
                if(archery)wearQuiver(pose,v,light,cloak>0);
            }finally{pose.popPose();}
        }
    }
    private static void show(ModelPart piece,ModelPart bone,PoseStack pose,VertexConsumer buf,int light){
        pose.pushPose();
        bone.translateAndRotate(pose);
        piece.render(pose,buf,light,OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
    static boolean inStirrups(LivingEntity person){
        return person instanceof Soldier s&&!Soldier.isHousehold(s.face())&&!s.seated()&&
            s.getVehicle() instanceof net.minecraft.world.entity.animal.horse.AbstractHorse;
    }
    private static void stirrup(int side,ModelPart leg,int style,PoseStack pose,VertexConsumer buffer,int light){
        // The knee is 6.1 pixels from the hip along the rotated upper leg.
        // The boot hangs independently from there, heel below the knee.
        pose.pushPose();
        try{
            leg.translateAndRotate(pose);
            pose.translate(0,6.1/16,0);
            pose.mulPose(Axis.XP.rotation(-leg.xRot));
            pose.mulPose(Axis.ZP.rotation(-leg.zRot-side*.083f));
            pose.mulPose(Axis.XP.rotation(.23f));
            pose.translate(0,-5.85/16,0);
            part(STIRRUP,style,0,side).render(pose,buffer,light,OverlayTexture.NO_OVERLAY);
        }finally{pose.popPose();}
    }
    @Override public void render(PoseStack pose,MultiBufferSource src,int light,T person,float swing,float amount,
                                 float tick,float age,float yaw,float pitch){
        if(person.isInvisible()||person.isBaby())return;
        int side,helm,body,boots,cloak,job=0,face=-1,levy=-1,feast=0;
        boolean archery;
        if(person instanceof Soldier s){
            face=s.face();side=s.side();job=s.occupation();
            if(Soldier.isHousehold(face)){
                // The original 32-entry hair and badge tables do not contain
                // the family. Never route an heir through the retainer kit.
                boolean nearby=s.getId()<0||Minecraft.getInstance().getEntityRenderDispatcher().distanceToSqr(s)<42*42;
                HouseRig.show(getParentModel(),pose,src.getBuffer(RenderType.entityCutoutNoCull(SHEET)),light,
                    s,nearby,clothFor(side),amount,age);
                return;
            }
            int trade=s.craft();
            if(trade>=0){
                var m=getParentModel();
                var buf=src.getBuffer(RenderType.entityCutoutNoCull(SHEET));
                boolean near=s.getId()<0||Minecraft.getInstance().getEntityRenderDispatcher().distanceToSqr(s)<42*42;
                int code=near?Armoury.visage(s):0;
                if(near&&code==0&&!CivicPattern.hat(trade))
                    show(part(FEATURES,face,CivicPattern.cloth(trade),0),m.head,pose,buf,light);
                CivicRig.show(m,pose,buf,light,code,trade,near);
                if(near){
                    var boot=part(SHOES,0,0,0);
                    show(boot,m.rightLeg,pose,buf,light);
                    show(boot,m.leftLeg,pose,buf,light);
                }
                return;
            }
            int r=s.unitClass();
            archery=r==2&&job==0;
            boolean kit=s.equipped();
            helm=TroopKit.helm(r,kit);body=TroopKit.coat(r,kit);
            boots=TroopKit.boots(r,kit);cloak=TroopKit.cloak(r,kit);
            if(side<0){helm=r==2?6:0;body=r==2?1:0;cloak=0;}
            if(job==0&&side<0&&r!=2&&!s.captain()){
                int style=Math.floorMod(face,3);
                if(style>0){levy=style+2;helm=style+8;boots=style==1?1:0;}
            }
            if(job==0&&r==0&&side>=0&&!kit&&!s.captain()){
                levy=Math.floorMod(face,3);helm=levy==2?0:7+levy;
            }
            if(job==1||s.captain()&&job==0){helm=3;body=3;boots=2;cloak=2;}
            if(job==2){helm=1;body=0;cloak=0;boots=1;}
            if(job==3){helm=6;body=1;cloak=1;boots=1;}
            if(job==4){helm=0;body=0;cloak=0;boots=0;}
            if(job==6){
                helm=0;body=face==31?3:face==28||face==26?1:0;
                boots=face==31?2:1;cloak=face==28?3:face==26||face==29||face==30?1:0;
            }
            if(job==5){
                helm=face==12?5:0;
                body=switch(face){case 8,12,16->5;case 9,14,17,23->2;case 11,13,20,22->3;case 18,19,21->0;default->4;};
                boots=face==9||face==14?2:3;
                cloak=switch(face){case 8,11,12,16,22->3;case 9,14,19,21->1;default->2;};
            }
        }else{
            side=Armoury.colors(person);
            if(side==-2)return;
            helm=Armoury.get(person,0);body=Armoury.get(person,1);
            boots=Armoury.get(person,2);cloak=Armoury.get(person,3);
            feast=Armoury.ceremony(person);
            if(feast>0){helm=cloak=0;body=WEDDING;boots=1;}
            archery=feast==0&&person.getMainHandItem().is(Items.BOW);
        }
        int cloth=clothFor(side);
        if(job==6&&face>=24)cloth=clothFor(face-24);
        if(job==2)cloth=17;
        if(job==4)cloth=face%2==0?17:TAN;
        var mc=Minecraft.getInstance();
        double distance=person.getId()<0?0:mc.getEntityRenderDispatcher().distanceToSqr(person);
        boolean near=distance<42*42;
        M m=getParentModel();
        if(m instanceof net.minecraft.client.model.PlayerModel<?> playerModel)
            VisageLook.playerSkin(person,playerModel,pose,src,light);
        var buf=src.getBuffer(RenderType.entityCutoutNoCull(SHEET));
        int code=near?Armoury.visage(person):0;
        if(code!=0){
            pose.pushPose();
            try{
                m.head.translateAndRotate(pose);
                VisageHair.draw(code,levy>=0&&helm!=0?1:helm,pose,buf,light);
            }finally{pose.popPose();}
        }else if(face>=0&&person.getId()!=-16017&&(helm==0||helm==5)&&near)
            show(part(FEATURES,face,cloth,0),m.head,pose,buf,light);
        if(helm!=0)show(part(HAT,helm,cloth,0),m.head,pose,buf,light);
        if(near&&RAISED&&person instanceof Soldier s&&job==0){
            int office=crestOffice(s);
            if(office>=0)show(part(CREST,s.unitClass(),0,office),m.head,pose,buf,light);
            if(distance<24*24&&s.comrade()>=0&&!inStirrups(s))show(part(TOKEN,s.comrade(),0,0),m.body,pose,buf,light);
        }
        show(levy<0?part(COAT,body,cloth,0):part(SMOCK,levy,cloth,0),m.body,pose,buf,light);
        if(near){
            show(levy<0?part(ARM,body,cloth,slim?-2:-1):part(SLEEVE,levy,cloth,-1),m.rightArm,pose,buf,light);
            show(levy<0?part(ARM,body,cloth,slim?2:1):part(SLEEVE,levy,cloth,1),m.leftArm,pose,buf,light);
            if(person instanceof Soldier s&&job==0&&face<8&&side>=0&&!s.captain()&&s.serviceMarks()!=0){
                int marks=s.serviceMarks(),grade=ServiceMarks.grade(marks),rank=ServiceMarks.rank(marks);
                int plate=body>=2?1:0,school=ServiceMarks.school(marks),arm=s.unitClass();
                if(grade==1||grade==2){
                    show(part(BRAID,grade,0,-1),m.rightArm,pose,buf,light);
                    show(part(BRAID,grade,0,1),m.leftArm,pose,buf,light);
                    if(arm>=1&&arm<=3&&(school==1||school==2))
                        show(part(DEVICE,(arm-1)*2+school,plate,-1),m.rightArm,pose,buf,light);
                    if(rank==ServiceMarks.APPOINTED||rank==ServiceMarks.ACTING)
                        show(part(KNOT,rank,plate,1),m.leftArm,pose,buf,light);
                    if(rank==ServiceMarks.APPOINTED)
                        show(part(KNOT,rank,plate,-1),m.rightArm,pose,buf,light);
                }
            }
            if(face<0&&(feast==2||body<=1)){
                boolean right=person.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT;
                int sideArm=(slim?2:1)*(right?-1:1);
                show(part(THREAD,0,0,sideArm),right?m.rightArm:m.leftArm,pose,buf,light);
            }
        }
        boolean mounted=inStirrups(person);
        if(near||mounted){
            int hem=levy<0?cloth:levy==0||levy==4?PAD:levy==1?TAN:HIDE;
            show(part(LEG,body,hem,-1),m.rightLeg,pose,buf,light);
            show(part(LEG,body,hem,1),m.leftLeg,pose,buf,light);
            if(mounted){
                stirrup(-1,m.rightLeg,boots,pose,buf,light);stirrup(1,m.leftLeg,boots,pose,buf,light);
            }else{
                var shoe=part(SHOES,boots,0,0);
                show(shoe,m.rightLeg,pose,buf,light);show(shoe,m.leftLeg,pose,buf,light);
            }
        }
        if(near&&(job==5||job==6)&&face>=8)show(part(INSIGNIA,face,cloth,0),m.body,pose,buf,light);
        if(job>=2&&job<=4)show(part(CARGO,job,cloth,0),m.body,pose,buf,light);
        if(cloak>0||archery){
            if(cloak>0)show(part(SCARF,cloak,cloth,0),m.body,pose,buf,light);
            pose.pushPose();
            try{
                m.body.translateAndRotate(pose);
                if(cloak>0){
                    pose.translate(0,0,.191);
                    float flutter=6+Math.min(1,amount)*(18+(float)Math.cos(swing*.72)*5)+(float)Math.sin(age*.086)*1.1f;
                    pose.mulPose(Axis.XP.rotationDegrees(person.isPassenger()?32:person.isCrouching()?22:flutter));
                    part(CAPE,cloak,cloth,face<0?1:0).render(pose,buf,light,OverlayTexture.NO_OVERLAY);
                    if(cloak>=2)part(HERALDRY,Math.max(0,side),0,0).render(pose,buf,light,OverlayTexture.NO_OVERLAY);
                }
                if(archery)wearQuiver(pose,buf,light,cloak>0);
            }finally{pose.popPose();}
        }
    }
}
