package cn.blockcrown.client;

import cn.blockcrown.sim.Visage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Baked at hair-style granularity. Dye comes from the same palette as the painted hairline. */
final class VisageHair {
    private VisageHair(){}
    private static final int PALE=29,GOLD=4,LEATHER=5;
    private static final int[] SIDES={-1,1};
    private static final ModelPart[] CUTS=new ModelPart[32],BEARDS=new ModelPart[32];
    private static final ModelPart[] FALLS=new ModelPart[16],TIES=new ModelPart[16];
    private static final ModelPart[] LOCKS=new ModelPart[16];
    private static void tint(ModelPart part,int color,PoseStack pose,VertexConsumer buf,int light){
        // Correct for the colour of the undyed swatch in both cloth atlases.
        part.render(pose,buf,light,OverlayTexture.NO_OVERLAY,
            Math.min(1,(color>>16)/217f),Math.min(1,((color>>8)&255)/219f),Math.min(1,(color&255)/207f),1);
    }
    static void draw(int code,int helm,PoseStack pose,VertexConsumer buf,int light){
        if(helm==4)return; // enclosed visor
        int hue=VisagePaint.hair(code),cut=Visage.get(code,Visage.HAIR),beard=Visage.get(code,Visage.BEARD);
        if(cut!=0&&(helm==0||helm==5)){
            int key=cut+(helm==5?16:0);
            if(CUTS[key]==null)CUTS[key]=top(cut,helm==5);
            tint(CUTS[key],hue,pose,buf,light);
        }
        if(cut>1&&(helm==0||helm==5||helm==1||helm==2)){
            if(LOCKS[cut]==null)LOCKS[cut]=temples(cut);
            tint(LOCKS[cut],hue,pose,buf,light);
        }
        if(cut>=9&&cut<=14&&(helm==0||helm==5||helm==1&&cut!=9)){
            if(FALLS[cut]==null)fall(cut);
            tint(FALLS[cut],hue,pose,buf,light);
            if(TIES[cut]!=null)TIES[cut].render(pose,buf,light,OverlayTexture.NO_OVERLAY);
        }
        // Stubble stays in the texture. The iron nasal guard covers the centre of the lip.
        if(beard>=2){
            boolean low=Visage.get(code,Visage.FACE)==1;
            int key=beard+(low?8:0)+(helm==3||helm==6?16:0);
            if(BEARDS[key]==null)BEARDS[key]=whiskers(beard,low,helm==3||helm==6);
            tint(BEARDS[key],hue,pose,buf,light);
        }
    }
    private static ModelPart top(int cut,boolean crown){
        Regalia.Shape b=new Regalia.Shape();
        float rise=switch(cut){case 1->.16f;case 6,15->.88f;case 7,9->.64f;default->.42f;};
        b.box(PALE,-4.1f,-8-rise,-4.09f,8.2f,rise+.83f,8.18f);
        if(cut==1)return b.bake();
        if(!crown){
            b.box(PALE,-4.18f,-7.87f,2.67f,8.36f,5.27f,1.68f);
            for(int k:SIDES)b.box(PALE,k*4.04f-.24f,-7.94f,-2.35f,.48f,2.83f,5.97f);
        }
        switch(cut){
            case 2 -> {
                for(int i=0;i<5;i++)b.rot(PALE,-4f+i*1.58f,-8.28f-i%2*.26f,-4.31f,
                    1.6f,1.92f-i%2*.3f,2,.04f,.01f,i%2==0?.18f:-.16f);
            }
            case 3,4,14 -> {
                int k=cut==4?-1:1;
                b.rot(PALE,k*1.23f-2.86f,-8.53f,-4.43f,5.72f,1.74f,3.28f,.03f,0,k*.14f);
                b.rot(PALE,-k*3.06f-1.12f,-8.34f,-4.25f,2.24f,1.96f,2.39f,0,.04f,-k*.24f);
                b.rot(PALE,k*3.12f-.88f,-7.85f,-4.26f,1.76f,1.46f,1.85f,.1f,0,-k*.23f);
            }
            case 5 -> {
                b.box(PALE,-4.04f,-8.16f,-4.28f,8.08f,1.76f,1.47f);
                for(int i=0;i<5;i++)b.box(PALE,-3.86f+1.54f*i,-6.87f,-4.38f,1.43f,.62f+i%2*.2f,.78f);
            }
            case 6,15 -> {
                for(int i=0;i<5;i++)
                    b.rot(PALE,-4.26f+i*1.6f,-8.74f-.21f*(i%2),-4.62f+.12f*(i%2),2.06f,2.1f+.28f*(i%2),2.56f,
                        i%2==0?-.13f:.17f,0,i%2==0?.24f:-.19f);
                for(int k:SIDES)b.rot(PALE,k*3.75f-.97f,-8.64f,-2.68f,1.94f,3.25f,5.34f,-.14f,0,.13f*k);
                if(cut==15)for(int j=0;j<3;j++)
                    b.rot(PALE,-3.82f+j*2.52f,-9.32f+j%2*.34f,-2.9f,2.88f,1.47f,6.74f,.1f,0,.16f*(j-1));
            }
            case 7,8,9,10 -> {
                float w=cut==8?3.68f:6.92f;
                b.rot(PALE,-w/2,-8.66f,-4.23f,w,1.43f,4.81f,.16f,0,0);
                if(cut==7)for(int k:SIDES)b.rot(PALE,k*2.82f-1,-8.86f,-3.86f,2,1.27f,6.72f,.12f,0,k*.15f);
            }
            default -> {
                for(int k:SIDES)b.rot(PALE,k*2.28f-1.91f,-8.47f,-4.35f,3.82f,1.58f,2.42f,
                    .07f,0,k*(cut==13?.37f:.24f));
            }
        }
        return b.bake();
    }
    private static ModelPart temples(int n){
        Regalia.Shape b=new Regalia.Shape();
        float h=n==8?1.13f:n==12||n==15?3.54f:2.12f;
        for(int k:SIDES){
            b.rot(PALE,k*3.92f-.34f,-5.44f,-3.94f,.68f,h,1.19f,.09f,0,.04f*k);
        }
        return b.bake();
    }
    private static void fall(int n){
        Regalia.Shape b=new Regalia.Shape(),trim=new Regalia.Shape();
        if(n==9){
            trim.box(LEATHER,-1.73f,-8.97f,.56f,3.46f,.76f,3.07f);
            b.rot(PALE,-2.05f,-10.62f,.18f,4.1f,2.14f,3.85f,-.14f,0,.11f);
            b.box(PALE,-1.42f,-10.89f,.84f,2.84f,.56f,2.54f);
            trim.rot(GOLD,-2.68f,-9.8f,1.95f,5.36f,.4f,.39f,0,0,-.19f);
        }else if(n==10){
            b.box(PALE,-2.43f,-6.29f,3.57f,4.86f,3.16f,1.54f);
            trim.box(LEATHER,-1.53f,-5.97f,4.99f,3.06f,2.31f,1.14f);
            b.rot(PALE,-1.72f,-5.66f,5.52f,3.44f,4.75f,2.24f,.27f,0,.03f);
            b.rot(PALE,-1.3f,-1.56f,6.34f,2.6f,3.52f,1.86f,-.1f,0,-.1f);
        }else if(n==11||n==14){
            for(int k:SIDES){
                if(n==14&&k<0)continue;
                b.box(PALE,k*3.83f-.75f,-5.76f,-3.87f,1.5f,3.43f,2.51f);
                for(int i=0;i<4;i++){
                    float x=k*(3.71f+.14f*(i%2)),z=-4.59f-.43f*i;
                    b.rot(PALE,x-.76f,-3.16f+i*1.56f,z,1.52f,1.86f,1.41f,-.24f,0,i%2==0?.22f:-.22f);
                }
                trim.box(GOLD,k*3.83f-.84f,2.71f,-6.04f,1.68f,.61f,1.66f);
                b.rot(PALE,k*3.88f-.55f,3.18f,-6.04f,1.1f,1.17f,1.33f,-.23f,0,k*.09f);
            }
        }else{
            b.box(PALE,-4.19f,-6.1f,3.46f,8.38f,n==12?7.35f:5.62f,1.38f);
            for(int k:SIDES){
                b.rot(PALE,k*4.08f-.63f,-6.29f,-.17f,1.26f,n==12?7.38f:5.07f,4.46f,.07f,0,-k*.06f);
                if(n==12)b.rot(PALE,k*4.19f-.51f,-4.89f,-4.39f,1.02f,6.42f,1.65f,-.21f,0,.04f*k);
            }
        }
        FALLS[n]=b.bake();
        if(trim.n!=0)TIES[n]=trim.bake();
    }
    private static ModelPart whiskers(int style,boolean low,boolean guard){
        Regalia.Shape b=new Regalia.Shape();
        float lip=low?-2.93f:-2.99f;
        if(style!=7)for(int k:SIDES){
            float w=guard?1.28f:1.97f;
            b.rot(PALE,k*(guard?1.36f:1.04f)-w/2,lip,-4.43f,w,.31f,.58f,0,0,k*.08f);
            b.rot(PALE,k*2.39f-.23f,lip+.22f,-4.5f,.46f,.66f,.58f,.12f,0,k*-.26f);
        }
        if(style>=4)for(int k:SIDES){
            float x=k*(guard?2.96f:3.48f),w=guard?.57f:1.23f;
            b.rot(PALE,x-w/2,-3.69f,-4.27f,w,style==7?2.21f:3.51f,.84f,0,0,k*.12f);
        }
        if(style==3)b.rot(PALE,-1.28f,-.9f,-4.47f,2.56f,2.16f,1.08f,.1f,0,0);
        if(style>=4&&style<=6){
            b.box(PALE,-3.05f,-.75f,-4.39f,6.1f,1.39f,1.67f);
            if(style==5){
                b.box(PALE,-2.53f,.18f,-4.54f,5.06f,1.42f,1.58f);
                b.rot(PALE,-1.83f,1.32f,-4.66f,3.66f,1.38f,1.28f,.03f,0,-.04f);
            }
            if(style==6)for(int k:SIDES)
                b.rot(PALE,k*1.36f-1.01f,.24f,-4.61f,2.02f,2.29f,1.44f,-.08f,0,-k*.22f);
        }
        return b.bake();
    }
}
