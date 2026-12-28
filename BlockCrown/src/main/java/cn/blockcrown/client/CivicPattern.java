package cn.blockcrown.client;

import cn.blockcrown.client.HousePattern.Needle;

/** Street clothes in joint-local model pixels. Trade number is always the
 * commodity id from Civic.product, never a face, culture or dye index.
 * One pattern serves both activity poses and the empty-handed inspection. */
final class CivicPattern {
    private CivicPattern(){}
    static final int BAKER=0,FARMER=1,CARPENTER=2,WEAVER=3,TANNER=4,SMITH=5,TRADES=6;
    static final int HEAD=0,BODY=1,ARM_R=2,ARM_L=3,LEG_R=4,LEG_L=5,SKIN_R=6,SKIN_L=7,PARTS=8;
    private static final int IRON=1,SILVER=2,DARK=3,HIDE=5,TAN=6,LINEN=7,WOOD=15,BOOT=16,
        SAGE=17,BRONZE=18,IVORY=19,BRICK=20,COAL=28,WHITE=29,PAD=30;
    private static final int[] SIDES={-1,1},DYE={IVORY,SAGE,LINEN,PAD,HIDE,DARK};
    private static final float[] WIDTH={1.05f,.99f,1.02f,.95f,1,1.08f};
    static float width(int trade){return WIDTH[trade];}
    static int cloth(int trade){return DYE[trade];}
    static boolean hat(int trade){return trade!=CARPENTER&&trade!=TANNER;}
    static void cut(Needle b,int trade,int part,boolean near){
        switch(part){
            case HEAD->head(b,trade,near);
            case BODY->coat(b,trade,near);
            case ARM_R,ARM_L->arm(b,trade,part==ARM_R?-1:1,near);
            case SKIN_R,SKIN_L->{if(near)bare(b,trade,part==SKIN_R?-1:1);}
            case LEG_R,LEG_L->{if(near)hem(b,trade,part==LEG_R?-1:1);}
        }
    }
    // Also worn by the levy. Keep the same brim height and weave.
    static void straw(Needle b,int c){
        b.box(TAN,-4.38f,-8.83f,-4.31f,8.76f,2.66f,8.62f);
        b.box(LINEN,-3.55f,-9.14f,-3.62f,7.1f,.5f,7.24f);
        b.box(c,-4.5f,-7.36f,-4.43f,9,1.09f,8.86f);
        b.box(TAN,-6.08f,-6.39f,-5.94f,12.16f,.62f,11.88f);
        b.box(LINEN,-5.42f,-6.58f,-5.34f,10.84f,.3f,10.68f);
        b.box(HIDE,-4.67f,-7.39f,-4.58f,.81f,1.34f,.96f);
    }
    private static void head(Needle b,int trade,boolean near){
        switch(trade){
            case BAKER->{
                b.box(LINEN,-4.5f,-8.9f,-4.4f,9f,1.9f,8.8f);
                b.box(IVORY,-4.9f,-10.1f,-4.6f,9.8f,1.5f,9.4f);
                b.rot(WHITE,-4.06f,-10.77f,-3.76f,8.4f,.98f,7.45f,.04f,0,-.07f);
                if(!near)return;
                b.across(WHITE,-7.65f,-4.48f,9.14f,.74f,8.96f);
                b.box(IVORY,-2.86f,-7.94f,4.23f,1.83f,1.22f,1.08f);
                b.slant(LINEN,-2.64f,-7.36f,4.37f,.88f,2.15f,.47f,.33f);
            }
            case FARMER->straw(b,SAGE);
            case WEAVER->{
                b.across(LINEN,-8.64f,-4.43f,8.92f,2.39f,8.99f);
                b.rot(IVORY,-4.28f,-9.18f,-4.04f,8.52f,1.4f,8.46f,-.085f,0,-.044f);
                b.rot(WHITE,-4.56f,-7.37f,-4.52f,9.15f,1.06f,9.21f,0,0,.085f);
                b.rot(LINEN,2.85f,-6.78f,3.76f,2.42f,2.36f,2.01f,-.09f,.08f,.24f);
                if(!near)return;
                b.slant(IVORY,4.28f,-5.62f,4.8f,1.64f,4.26f,.81f,-.19f);
                b.slant(WHITE,3.47f,-5.49f,4.9f,1.24f,3.15f,.7f,.3f);
                b.box(IVORY,-4.39f,-6.73f,-4.64f,4.2f,.48f,.24f);
            }
            case TANNER->{
                // A forehead strap, never a helmet. Clear the curls without covering the eyes.
                b.across(HIDE,-6.96f,-4.66f,9.36f,1.08f,9.27f);
                if(!near)return;
                b.across(TAN,-6.81f,-4.72f,9.49f,.23f,9.39f);
                b.box(BRONZE,-3.86f,-7.02f,-4.8f,1.02f,1.17f,.36f);
                b.box(BOOT,-4.26f,-6.93f,4.36f,1.75f,1.43f,1.07f);
                b.slant(HIDE,-3.86f,-6.18f,4.73f,.87f,2.12f,.42f,.28f);
            }
            case SMITH->{
                b.across(BOOT,-8.62f,-4.34f,8.74f,2.12f,8.73f);
                b.across(HIDE,-9.11f,-3.64f,7.37f,.67f,7.28f);
                b.across(COAL,-7.29f,-4.54f,9.07f,.98f,9.08f);
                if(!near)return;
                b.across(TAN,-6.55f,-4.59f,9.18f,.27f,9.2f);
                b.across(BOOT,-9.24f,-3.72f,.54f,.89f,7.45f);
                for(int k:SIDES)b.box(BRONZE,k*3.39f-.25f,-7.14f,-4.66f,.5f,.48f,.3f);
            }
        }
    }
    private static void coat(Needle b,int trade,boolean near){
        b.across(cloth(trade),-.24f,-2.34f,8.64f,12.4f,4.68f);
        switch(trade){
            case BAKER->baker(b,near);
            case FARMER->farmer(b,near);
            case CARPENTER->carpenter(b,near);
            case WEAVER->weaver(b,near);
            case TANNER->tanner(b,near);
            case SMITH->smith(b,near);
        }
    }
    private static void baker(Needle b,boolean near){
        b.box(LINEN,-3.6f,1.2f,-3.05f,7.2f,8.6f,.42f);
        b.box(LINEN,-4.1f,9.8f,-3.08f,8.2f,4.9f,.42f);
        b.across(IVORY,8.58f,-3.24f,9.09f,1.51f,5.92f);
        b.box(WHITE,1.24f,8.17f,-3.58f,2.67f,4.76f,.5f);
        if(!near)return;
        for(int k:SIDES){
            b.box(IVORY,k*2.55f-.58f,-.46f,-2.89f,1.16f,2.01f,5.53f);
            b.slant(LINEN,0,.08f,2.34f,1,9.93f,.37f,k*.535f);
        }
        b.across(WHITE,1.17f,-3.17f,7.26f,.57f,.24f);
        b.across(IVORY,13.69f,-3.18f,8.25f,.73f,.24f);
        b.box(IVORY,1.17f,8.15f,-3.81f,2.82f,1.38f,.33f);
        b.box(TAN,1.21f,12.08f,-3.72f,2.7f,.36f,.37f);
        b.box(LINEN,-1.06f,8.49f,2.54f,1.94f,1.79f,1.01f);
        for(int k:SIDES)b.slant(IVORY,k*.94f,9.41f,2.76f,.89f,2.87f,.41f,-k*.35f);
    }
    private static void farmer(Needle b,boolean near){
        b.across(LINEN,7.58f,-2.62f,8.92f,2.76f,5.24f);
        b.slant(BOOT,0,-.59f,-2.96f,1.36f,12.05f,.46f,-.62f);
        b.slant(HIDE,0,-.59f,2.59f,1.33f,12.05f,.42f,-.62f);
        b.box(TAN,1.19f,8.5f,-4.36f,4.33f,4.71f,2.65f);
        b.box(LINEN,1.06f,8.37f,-4.53f,4.6f,1.79f,2.96f);
        if(!near)return;
        b.across(TAN,9.63f,-2.73f,8.99f,.44f,5.45f);
        b.box(IVORY,-4.27f,7.48f,-3.12f,1.83f,2.79f,1.2f);
        b.slant(LINEN,-3.43f,9.7f,-3.02f,1.34f,3.45f,.46f,.14f);
        b.box(HIDE,2.67f,9.1f,-4.71f,1.47f,2.09f,.45f);
        b.box(BRONZE,3.05f,10.12f,-4.87f,.78f,.76f,.37f);
        b.box(HIDE,-3.73f,-.52f,-2.84f,1.59f,.74f,5.59f);
        b.across(IVORY,-.26f,-2.52f,2.3f,1.24f,.34f);
        b.box(BOOT,2.69f,8.95f,2.45f,1.14f,2.1f,.55f);
    }
    private static void carpenter(Needle b,boolean near){
        b.across(HIDE,7.17f,-2.89f,8.91f,1.67f,5.68f);
        b.across(BOOT,8.71f,-3.05f,8.65f,5.81f,.52f);
        b.box(WOOD,-5.24f,8.13f,-3.1f,.97f,6.35f,1.06f);
        b.box(TAN,-6.42f,12.74f,-3.45f,3.36f,2.31f,2.34f);
        if(!near)return;
        b.across(IVORY,-.26f,-2.64f,1.67f,1.83f,.49f);
        b.box(HIDE,-3.24f,9.03f,-3.42f,6.37f,3.53f,.53f);
        b.box(BOOT,-.74f,9.08f,-3.55f,.46f,3.38f,.24f);
        b.box(TAN,1.66f,8.97f,-3.51f,.41f,3.52f,.2f);
        b.box(SILVER,-2.43f,8.53f,-3.24f,.51f,1.53f,.2f);
        b.box(TAN,2.15f,8.29f,-3.25f,.58f,1.4f,.28f);
        b.across(BRONZE,7.24f,-3.1f,2.05f,1.61f,.4f);
        b.box(BOOT,-5.54f,9.21f,-3.42f,1.77f,1.29f,1.6f);
        for(float x:new float[]{-6.57f,-3.47f})b.box(WOOD,x,12.69f,-3.55f,.55f,2.41f,2.52f);
        b.box(HIDE,1.02f,7.51f,2.39f,2.87f,2.12f,1.29f);
        b.box(BOOT,.94f,7.36f,2.71f,3.03f,.94f,1.11f);
    }
    private static void weaver(Needle b,boolean near){
        b.across(HIDE,8.65f,-2.57f,8.91f,1.15f,5.14f);
        b.across(IVORY,-.37f,-2.56f,5.62f,1.08f,5.12f);
        for(int k:SIDES){
            float x=1.66f*k,drop=k<0?9.02f:11.93f;
            b.box(k<0?LINEN:IVORY,x-.55f,-.16f,-2.95f,1.1f,drop,.43f);
            if(!near)continue;
            b.box(BOOT,x-.53f,drop-.88f,-3.05f,1.06f,.74f,.33f);
            for(int j=0;j<(k<0?4:6);j++){
                float w=j%2==0?.68f:.42f;
                b.box(HIDE,x+(k<0?.55f-w:-.55f),j*1.76f+1.71f,-3.04f,w,.26f,.18f);
            }
        }
        // Three differently wound reels cluster at the hip, clear of the shears.
        for(int j=0;j<3;j++){
            float x=-4.12f-j*.25f,z=-2.83f+j*1.93f,y=9.44f+(j==1?.87f:0);
            int thread=j==0?BRICK:j==1?IVORY:SAGE;
            b.box(thread,x-.97f,y,z-.9f,1.94f,2.28f,1.8f);
            if(near){
                b.box(WOOD,x-1.04f,y-.38f,z-1.03f,2.08f,.44f,2.06f);
                b.box(TAN,x-1.04f,y+2.2f,z-1.03f,2.08f,.42f,2.06f);
            }
        }
        if(near)b.box(LINEN,-1.22f,.45f,2.33f,2.47f,.8f,.35f);
    }
    private static void tanner(Needle b,boolean near){
        b.across(BOOT,-.12f,-2.63f,4.35f,9.84f,5.26f);
        for(int k:SIDES){
            b.box(HIDE,k*2.36f-1.94f,-.4f,-2.79f,3.88f,k>0?12.93f:14.01f,5.58f);
            b.box(TAN,k*3.23f-1.16f,k>0?11.66f:12.8f,-2.95f,2.32f,k>0?2.5f:1.77f,5.9f);
        }
        if(!near)return;
        for(int k:SIDES)b.slant(TAN,k*.98f,-.28f,-3.05f,.65f,3.85f,.42f,.36f*k);
        for(int i=0;i<3;i++)b.slant(LINEN,0,3.83f+1.51f*i,-3.13f,1.72f,.39f,.49f,i%2==0?.21f:-.18f);
        b.across(BOOT,8.32f,-2.99f,8.95f,1.61f,5.97f);
        b.box(BRONZE,-2.13f,8.39f,-3.22f,2.02f,1.51f,.45f);
        b.box(TAN,-.99f,11.78f,-2.92f,2.47f,1.56f,5.84f);
        b.box(BOOT,-.36f,.13f,2.57f,.72f,8.55f,.44f);
        b.box(TAN,-2.51f,5.74f,2.78f,5.09f,.41f,.28f);
    }
    private static void smith(Needle b,boolean near){
        b.box(BOOT,-3.9f,1.4f,-3.1f,7.8f,12.8f,.55f);
        for(int k:SIDES)b.box(HIDE,k*2.7f-.5f,-.5f,-3.05f,1f,2.4f,.6f);
        b.across(COAL,8.13f,-3.27f,9.01f,1.75f,6.01f);
        for(int k:SIDES)b.slant(IRON,4.63f,8.63f,-3.09f,.53f,6.58f,.67f,k*.29f);
        if(!near)return;
        for(int k:SIDES){
            b.box(HIDE,k*2.7f-.51f,-.49f,-2.58f,1.02f,.62f,5.37f);
            b.slant(HIDE,0,.04f,2.42f,1.07f,10.74f,.54f,k*.57f);
            b.box(BRONZE,k*2.78f-.33f,1.77f,-3.29f,.66f,.71f,.49f);
            b.box(IRON,k*3.12f-.27f,13.19f,-3.26f,.54f,.56f,.28f);
            b.slant(SILVER,4.63f+k*.61f,14.33f,-3.22f,.59f,1.27f,.85f,-.41f*k);
        }
        b.box(HIDE,3.74f,9.19f,-3.41f,1.92f,1.05f,1.43f);
        b.box(BRONZE,4.23f,11.44f,-3.39f,.89f,.89f,.88f);
        b.across(HIDE,13.49f,-3.17f,7.92f,.77f,.63f);
    }
    private static void arm(Needle b,int trade,int side,boolean near){
        switch(trade){
            case BAKER->{
                b.box(IVORY,side-2.33f,-2.29f,-2.32f,4.66f,5.86f,4.64f);
                b.box(LINEN,side-2.6f,2.36f,-2.58f,5.2f,1.81f,5.16f);
                if(near)b.box(WHITE,side-2.51f,3.92f,-2.49f,5.02f,.66f,4.98f);
            }
            case FARMER->{
                b.box(LINEN,side-2.35f,-2.37f,-2.35f,4.7f,10.25f,4.7f);
                if(near)b.box(TAN,side-2.42f,7.02f,-2.41f,4.84f,.94f,4.82f);
            }
            case CARPENTER->{
                b.box(LINEN,side-2.32f,-2.33f,-2.34f,4.64f,8.1f,4.68f);
                b.box(HIDE,side-2.38f,5.03f,-2.39f,4.76f,3.35f,4.78f);
                if(near)for(float y:new float[]{5.08f,7.41f})b.box(BOOT,side-2.45f,y,-2.46f,4.9f,.68f,4.92f);
            }
            case WEAVER->{
                b.box(PAD,side-2.16f,-2.17f,-2.17f,4.32f,9.85f,4.34f);
                b.box(IVORY,side-2.3f,6.39f,-2.31f,4.6f,1.65f,4.62f);
                if(near)b.box(LINEN,side-2.38f,6.31f,-2.39f,4.76f,.42f,4.78f);
            }
            case TANNER->{
                b.box(BOOT,side-2.34f,3.15f,-2.34f,4.68f,7.1f,4.68f);
                b.box(HIDE,side-2.54f,2.68f,-2.56f,5.08f,1.75f,5.12f);
                if(near){
                    b.box(TAN,side-2.55f,2.53f,-2.6f,5.1f,.51f,5.2f);
                    b.box(COAL,side-2.41f,7.08f,-2.43f,4.82f,1.17f,4.86f);
                }
            }
            case SMITH->{
                b.box(DARK,side-2.39f,-2.41f,-2.41f,4.78f,5.12f,4.82f);
                b.box(COAL,side-2.52f,1.87f,-2.56f,5.04f,1.32f,5.12f);
            }
        }
    }
    // The shared base skin has cloth from shoulder to wrist. Cover only the
    // exposed span with the actual complexion and keep the hand itself.
    private static void bare(Needle b,int trade,int side){
        if(trade==TANNER)b.box(WHITE,side-2.11f,-2.12f,-2.12f,4.22f,5.14f,4.24f);
        if(trade==SMITH||trade==BAKER){
            float top=trade==SMITH?2.91f:4.21f;
            b.box(WHITE,side-2.12f,top,-2.13f,4.24f,7.48f-top,4.26f);
        }
    }
    private static void hem(Needle b,int trade,int side){
        b.across(trade==SMITH?BOOT:HIDE,.08f,-2.21f,4.42f,5.77f,4.42f);
        if(trade!=TANNER)b.across(cloth(trade),-.68f,-2.39f,4.58f,trade==FARMER?3.67f:2.52f,4.78f);
        if(trade==CARPENTER&&side>0){
            // The folded rule travels with the thigh rather than the torso.
            for(int k=0;k<3;k++)b.box(k==1?IVORY:TAN,2.17f,-.57f,k*.73f-1.41f,.64f,5.02f,.7f);
            b.box(BOOT,2.11f,.51f,-1.55f,.91f,1.05f,2.47f);
            b.box(BRONZE,2.73f,3.35f,-1.41f,.21f,.61f,1.48f);
        }
    }
}
