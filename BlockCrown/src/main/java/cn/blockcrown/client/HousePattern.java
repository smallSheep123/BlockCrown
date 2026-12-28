package cn.blockcrown.client;

/**
 * Cutting patterns for the eight family portraits. All measurements are in
 * vanilla model pixels, relative to the joint that carries the piece. Kept
 * independent of the renderer so every pattern can be checked without a world.
 */
final class HousePattern {
    private HousePattern(){}
    static final int WORK=0,FEAST=1,ROAD=2,HOME=3;
    static final int HAIR=0,HEAD=1,BODY=2,ARM_R=3,ARM_L=4,LEG_R=5,LEG_L=6,MANTLE=7,PARTS=8;
    // Same UV addresses in both of the mod's drapery atlases.
    private static final int MAIL=0,STEEL=1,SILVER=2,SLATE=3,GOLD=4,LEATHER=5,TAN=6,LINEN=7,
        RED=8,SEA=9,PINE=10,PLUM=11,STRAW=12,PEAT=13,FUR=14,BOOT=16,SAGE=17,COPPER=18,
        IVORY=19,BRICK=20,UNDYED=29,QUILT=30,ICE=32,GLAZE=33,AMBER=34,MADDER=35;
    private static final int[] SIDES={-1,1};
    private static final int[] DYE={RED,ICE,PINE,PLUM,ICE,GLAZE,AMBER,MADDER};
    private static final int[] SECOND={PLUM,SEA,SAGE,SLATE,SEA,STRAW,SEA,BRICK};
    private static final int[] HOUSE_CLOTH={PLUM,SEA,SAGE,PLUM,ICE,GLAZE,AMBER,BRICK};
    private static final float[] HEIGHT={.98f,1f,.96f,1.04f,.97f,.95f,1.01f,.99f};
    private static final float[] WIDTH={.932f,.986f,.927f,1.05f,.967f,.948f,.962f,1.003f};
    static float height(int id){return HEIGHT[id];}
    static float width(int id){return WIDTH[id];}
    static float headroom(int id,int dress){
        // Height of the highest ornament above the soles, including the nod.
        return id==0?2.235f:id==4||id==7?2.18f:2.135f;
    }

    @FunctionalInterface
    interface Needle {
        void rot(int material,float x,float y,float z,float w,float h,float d,float rx,float ry,float rz);
        default void box(int m,float x,float y,float z,float w,float h,float d){
            rot(m,x,y,z,w,h,d,0,0,0);
        }
        default void across(int m,float y,float z,float w,float h,float d){
            box(m,-w/2,y,z,w,h,d);
        }
        default void slant(int m,float x,float y,float z,float w,float h,float d,float angle){
            rot(m,x-w/2,y,z,w,h,d,0,0,angle);
        }
    }

    static void cut(Needle b,int i,int dress,int part,boolean near){
        if(!near){distant(b,i,dress,part);return;}
        switch(part){
            case HAIR->hair(b,i);
            case HEAD->ribbons(b,i,dress);
            case BODY->coat(b,i,dress);
            case ARM_R,ARM_L->sleeve(b,i,dress,part==ARM_R?-1:1);
            case LEG_R,LEG_L->hem(b,i,dress,part==LEG_R?-1:1);
            case MANTLE->mantle(b,i,dress);
        }
    }
    private static int metal(int i){return i==2||i==4||i==1?SILVER:GOLD;}
    private static boolean longCoat(int i,int dress){
        return dress==FEAST||i==0||i==2||dress==HOME&&(i==3||i==4||i==5);
    }
    private static boolean armoured(int i,int dress){return i==3&&(dress==WORK||dress==ROAD);}
    private static int wool(int i,int dress){return dress==HOME?HOUSE_CLOTH[i]:DYE[i];}

    // Preserve large colour masses and the basic silhouette at road distance.
    // Ringlets, insignia and stitches are only assembled for nearby figures.
    private static void distant(Needle b,int i,int dress,int part){
        int dye=wool(i,dress);
        switch(part){
            case HAIR->{
                b.across(UNDYED,-8.47f,-4.08f,8.24f,1.42f,8.46f);
                switch(i){
                    case 0->b.across(UNDYED,-10.81f,.3f,4.53f,2.68f,3.24f);
                    case 1->{
                        for(int k:SIDES)b.box(UNDYED,k*4.04f-.61f,-7.89f,-3.41f,1.22f,6.31f,7.47f);
                    }
                    case 2->b.across(UNDYED,-7.85f,3.48f,8.41f,14.54f,1.61f);
                    case 4->b.rot(UNDYED,3.21f,-3.92f,-4.61f,1.31f,7.78f,1.53f,-.22f,0,0);
                    case 6->b.across(UNDYED,-5.92f,4.01f,2.54f,8.14f,2.11f);
                    case 7->{
                        for(int k:SIDES)b.rot(UNDYED,k*3.76f-.68f,-3.31f,-5.36f,1.36f,7.86f,1.57f,-.21f,0,0);
                    }
                }
            }
            case HEAD->{
                if(i==6||(i==4||i==7)&&(dress==WORK||dress==ROAD))
                    b.across(i==6?SEA:i==7?FUR:dye,-8.77f,-4.36f,8.88f,2.2f,8.72f);
            }
            case BODY->{
                b.across(armoured(i,dress)?MAIL:dye,-.17f,-2.55f,8.83f,12.24f,5.1f);
                b.across(dress==FEAST?metal(i):LEATHER,8.3f,-2.78f,9,1.5f,5.56f);
            }
            case ARM_L,ARM_R->b.box(dye,(part==ARM_L?1:-1)-2.2f,-2.26f,-2.18f,4.4f,10,4.36f);
            case LEG_R,LEG_L->b.across(dye,-.35f,-2.36f,4.42f,longCoat(i,dress)?8:4.5f,4.72f);
            case MANTLE->{
                if(dress==FEAST)b.across(dye,.3f,0,9.84f,15,.65f);
            }
        }
    }

    // The undyed material is tinted from the painted hairline. The head moves
    // as a single unit, including the knots, braid bindings and metal pins.
    private static void hair(Needle b,int i){
        b.across(UNDYED,-8.36f,-4.08f,8.21f,1.19f,8.26f);
        b.across(UNDYED,-7.79f,2.61f,8.36f,i==3?5.65f:7.33f,1.86f);
        for(int k:SIDES){
            b.box(UNDYED,k*4.02f-.28f,-7.97f,-2.69f,.56f,4.28f,5.93f);
            b.slant(UNDYED,k*3.92f,-6.35f,-4.04f,.71f,i==2||i==6?4.69f:2.92f,1.26f,-.055f*k);
        }
        switch(i){
            case 0->{ // A folded top knot above a neatly combed hairline.
                b.across(UNDYED,-8.71f,-4.27f,5.8f,1.43f,4.6f);
                b.rot(UNDYED,-2.37f,-10.7f,.29f,4.74f,2.64f,3.25f,-.17f,0,.1f);
                b.across(UNDYED,-11.04f,.84f,3.02f,.64f,2.36f);
            }
            case 1->{ // Close curls held back from the eyes.
                for(int n=0;n<4;n++)b.slant(UNDYED,-3.1f+2.02f*n,-8.54f+.19f*(n%2),-4.45f,
                    2.42f,1.98f,2.72f,n%2==0?.31f:-.22f);
                for(int k:SIDES)for(int n=0;n<3;n++){
                    b.slant(UNDYED,k*(4.03f-n*.13f),-5.43f+.42f*n,-3.35f+2.63f*n,
                        1.48f,3.19f,3.06f,k*(n%2==0?.18f:-.17f));
                    b.slant(UNDYED,k*(3.37f-.36f*n),-7.2f+n*2.17f,3.76f,
                        2.5f,2.67f,1.81f,k*(n%2==0?-.25f:.23f));
                }
            }
            case 2->{ // Loose locks over the shoulders.
                for(int k:SIDES){
                    b.slant(UNDYED,2.09f*k,-8.37f,-4.39f,4.26f,1.47f,2.46f,.32f*k);
                    b.rot(UNDYED,k*4.04f-.68f,-7.42f,-1.77f,1.36f,8.13f,5.73f,.055f,0,-.05f*k);
                    b.rot(UNDYED,k*4.12f-.56f,-5.22f,-4.32f,1.12f,6.74f,1.58f,-.22f,0,.04f*k);
                    b.rot(UNDYED,k*2.02f-2.12f,-5.86f,3.93f,4.24f,10.51f,1.67f,.15f,0,.033f*k);
                }
                b.rot(UNDYED,-1.95f,-4.31f,4.7f,3.9f,10.64f,1.35f,.12f,0,0);
            }
            case 3->{ // Cropped temples and a brushed copper crest.
                for(int n=0;n<4;n++)
                    b.rot(UNDYED,-4+n*1.72f,-8.78f+.11f*n,-4.29f+.27f*n,2.53f,1.51f,5.67f,
                        .16f,0,-.32f);
                b.slant(UNDYED,2.59f,-7.69f,-4.41f,2.66f,1.36f,1.45f,.47f);
            }
            case 4->{ // A single thick plait over the left shoulder.
                b.slant(UNDYED,1.58f,-8.01f,-4.3f,4.42f,1.75f,2.13f,.28f);
                b.slant(UNDYED,3.96f,-5.17f,-3.73f,1.7f,3.52f,2.64f,.07f);
                braid(b,1,4,1.7f);
            }
            case 5->{ // Blunt fringe. Leave the right ear free for the pencil.
                b.across(UNDYED,-8.19f,-4.28f,8.14f,1.83f,1.4f);
                for(int n=0;n<5;n++)b.box(UNDYED,-3.92f+n*1.56f,-6.75f,-4.36f,
                    1.53f,.64f+.14f*(n%2),1.22f);
                b.slant(UNDYED,3.88f,-5.8f,-4.11f,.96f,5.32f,1.33f,.08f);
                b.across(UNDYED,-3.71f,3.1f,8.71f,3.78f,1.84f);
            }
            case 6->{ // A ponytail tied through the back of the headscarf.
                b.across(UNDYED,-5.8f,3.71f,4.76f,3.26f,1.91f);
                b.rot(UNDYED,-1.72f,-5.29f,5.47f,3.44f,4.57f,2.27f,.24f,0,.06f);
                b.rot(UNDYED,-1.13f,-1.12f,5.82f,2.38f,4.21f,1.98f,-.15f,0,-.17f);
                for(int k:SIDES)b.slant(UNDYED,k*3.81f,-5.32f,-4.15f,.9f,4.31f,1.66f,.08f*k);
            }
            case 7->{ // Two narrow braids, independent of the riding collar.
                for(int k:SIDES){
                    b.slant(UNDYED,k*3.93f,-5.6f,-3.91f,1.5f,3.97f,2.75f,-.035f*k);
                    braid(b,k,5,1.42f);
                }
            }
        }
    }
    private static void braid(Needle b,int k,int count,float width){
        for(int j=0;j<count;j++){
            float x=k*(3.71f+.16f*(j%2));
            b.rot(UNDYED,x-width/2,-3.13f+j*1.44f,-4.85f-.33f*j,width,1.93f,1.61f,-.24f,0,
                k*(j%2==0?.26f:-.22f));
        }
        b.rot(UNDYED,k*3.64f-.54f,-2.8f+1.44f*count,-4.8f-.33f*count,1.08f,1.42f,1.14f,-.21f,0,.15f*k);
    }

    private static void ribbons(Needle b,int i,int dress){
        boolean feast=dress==FEAST,home=dress==HOME;
        switch(i){
            case 0->{
                b.slant(MADDER,0,-9.24f,1.38f,4.93f,.77f,2.38f,.07f);
                b.slant(TAN,.34f,-9.7f,.65f,6.41f,.39f,.56f,.35f);
                b.box(RED,2.76f,-7.91f,-4.36f,.48f,1.48f,.64f);
            }
            case 1->{
                b.slant(SEA,-4.06f,-6.38f,.87f,1.68f,1.89f,2.46f,.54f);
                b.rot(ICE,-4.87f,-5.33f,1.27f,.97f,3.91f,.96f,.29f,0,.36f);
                b.slant(SILVER,4.33f,-3.12f,-2.37f,.52f,1.46f,.74f,-.094f);
            }
            case 2->{
                b.slant(SAGE,3.48f,-7.63f,-4.47f,1.19f,.57f,.48f,-.81f);
                b.slant(PINE,3.62f,-6.76f,-4.52f,1.11f,.67f,.45f,.57f);
                b.box(SILVER,3.07f,-7.03f,-4.71f,.47f,.47f,.49f);
            }
            case 3->{
                b.rot(LEATHER,-4.58f,-7.28f,-1.99f,.51f,.78f,5.91f,.17f,0,0);
                b.rot(STEEL,-4.77f,-7.15f,-2.11f,.32f,.97f,.9f,.3f,0,0);
            }
            case 4->{
                if(!feast&&!home){
                    b.across(ICE,-9.09f,-4.32f,8.82f,1.65f,8.77f);
                    b.across(ICE,-9.78f,-3.58f,7.33f,1.11f,7.62f);
                    b.across(FUR,-8.16f,-4.61f,9.29f,1.38f,9.27f);
                    b.slant(SEA,-3.32f,-8.27f,-4.76f,1.29f,1.29f,.46f,.785f);
                }
                b.box(home?ICE:SILVER,2.79f,2.67f,-6.11f,1.95f,.68f,1.72f);
            }
            case 5->{
                if(!feast){
                    // Charcoal pencil with exposed wood at the sharpened end.
                    b.rot(PEAT,-4.62f,-7.35f,-2.41f,.63f,4.73f,.61f,.29f,0,.067f);
                    b.rot(LINEN,-4.48f,-7.93f,-2.56f,.51f,.73f,.49f,.29f,0,.067f);
                    b.box(BOOT,-4.38f,-8.21f,-2.63f,.34f,.49f,.38f);
                }else b.slant(GLAZE,-3.74f,-7.15f,-4.52f,1.43f,.62f,.51f,-.62f);
            }
            case 6->{
                b.across(SEA,-9.06f,-4.31f,8.77f,2.4f,8.91f);
                b.across(SEA,-8.07f,-4.56f,9.13f,1.6f,9.27f);
                b.slant(ICE,.04f,-7.82f,-4.79f,9.13f,.56f,.74f,-.092f);
                for(int k:SIDES)b.box(SEA,k*4.19f-.53f,-7.56f,-2.72f,1.06f,5.67f,6.97f);
                b.across(SEA,-5.57f,5.1f,3.51f,2.63f,1.5f);
                b.rot(SEA,2.53f,-5.14f,4.63f,2.01f,8.1f,1.19f,.17f,0,-.17f);
                b.slant(COPPER,3.62f,-8.03f,-4.99f,1.13f,1.13f,.47f,.785f);
            }
            case 7->{
                if(!home&&!feast){
                    b.across(LEATHER,-9.38f,-3.77f,7.9f,1.67f,7.81f);
                    b.across(FUR,-8.55f,-4.51f,9.22f,1.67f,9.01f);
                }
                b.across(MADDER,-7.29f,-4.6f,8.96f,.89f,9.25f);
                b.slant(COPPER,0,-7.59f,-4.78f,1.29f,1.29f,.44f,.785f);
                b.box(SEA,-.38f,-7.28f,-4.96f,.76f,.73f,.27f);
                for(int k:SIDES){
                    b.box(MADDER,k*3.76f-.83f,1.36f,-5.65f,1.66f,.67f,1.47f);
                    b.box(COPPER,k*3.69f-.85f,4,-6.42f,1.7f,.73f,1.78f);
                }
            }
        }
    }
    private static void coat(Needle b,int i,int dress){
        boolean feast=dress==FEAST,road=dress==ROAD,home=dress==HOME;
        int dye=wool(i,dress),edge=SECOND[i],trim=metal(i);
        b.across(dye,-.21f,-2.39f,8.61f,12.68f,4.78f);
        b.across(home?LINEN:edge,-.24f,2.11f,8.65f,2.83f,.68f);
        if(home||feast){
            int panel=feast?(i==4?ICE:edge):i==3||i==7?DYE[i]:i==2?PINE:IVORY;
            b.across(panel,.11f,-2.56f,feast?4.41f:5.3f,feast?12.35f:8.53f,.51f);
            for(int k:SIDES){
                if(feast)b.box(trim,k*2.16f-.25f,.19f,-2.74f,.5f,12.19f,.56f);
                else b.slant(DYE[i],3.03f*k,-.04f,-2.73f,2.46f,8.16f,.73f,.098f*k);
            }
            bodice(b,i,feast);
        }else switch(i){
            case 0->{ // White collar, fitted waistcoat and dark centre seam.
                b.across(PLUM,.03f,-2.56f,4.32f,12.45f,.46f);
                for(int k:SIDES){
                    b.slant(IVORY,k*1.86f,.13f,-2.77f,3.74f,1.61f,.9f,-.49f*k);
                    b.slant(RED,k*2.39f,1.47f,-2.73f,.86f,7.16f,.58f,.15f*k);
                }
                for(int n=0;n<4;n++)b.across(GOLD,2.44f+1.4f*n,-2.83f,.62f,.7f,.51f);
            }
            case 1->{ // Dark lapels over a rolled linen shirt.
                b.across(BOOT,.37f,-2.52f,4.36f,6.97f,.58f);
                for(int k:SIDES){
                    b.slant(SEA,k*2.57f,.27f,-2.78f,1.63f,5.37f,.85f,.56f*k);
                    b.slant(IVORY,k*2.34f,1.12f,-3.02f,.48f,3.64f,.59f,.56f*k);
                    b.box(COPPER,k*2.16f-.39f,6.18f,-2.81f,.78f,.83f,.58f);
                }
                b.slant(LINEN,0,.54f,-3.16f,.86f,9.45f,.93f,-.86f);
                b.slant(LEATHER,-2.23f,2.06f,-3.47f,2.18f,1.83f,.51f,.61f);
                b.slant(COPPER,-2.23f,2.32f,-3.56f,1.56f,1.31f,.31f,.61f);
            }
            case 2->{ // A grey shoulder wrap closed by a little silver hind.
                b.across(PINE,.09f,-2.54f,3.37f,12.39f,.62f);
                for(int k:SIDES){
                    b.slant(SAGE,2.62f*k,.28f,-2.73f,1.78f,8.17f,.8f,.12f*k);
                    b.slant(SILVER,k*1.71f,.12f,-2.93f,.4f,7.89f,.69f,.09f*k);
                    b.slant(UNDYED,k*2.59f,.05f,-3.11f,4.74f,1.84f,1.47f,-.37f*k);
                }
                hind(b);
                b.across(UNDYED,-.12f,2.53f,9.02f,5.48f,.77f);
            }
            case 3->{ // Mail over purple wool. No heraldry borrowed from the father.
                b.across(MAIL,-.34f,-2.59f,8.83f,12.83f,5.18f);
                b.across(SLATE,.24f,-2.96f,6.91f,1.08f,.72f);
                b.across(PLUM,.7f,-2.93f,3.46f,11.71f,.61f);
                for(int k:SIDES){
                    b.box(LEATHER,k*3.14f-.52f,-.47f,-2.88f,1.04f,9.04f,1.07f);
                    b.box(STEEL,k*3.14f-.59f,2.07f,-3.12f,1.18f,.7f,.57f);
                }
                b.slant(STEEL,0,2.14f,-3.19f,1.58f,1.58f,.56f,.785f);
            }
            case 4->{ // Work apron, heavy fur collar and toggles.
                b.across(QUILT,.3f,-2.46f,8.75f,12.02f,4.92f);
                b.across(LINEN,3.46f,-2.55f,5.82f,8.98f,.57f);
                for(int k:SIDES){
                    b.box(IVORY,k*2.57f-.48f,.12f,-2.71f,.96f,4.58f,.79f);
                    b.slant(FUR,2.54f*k,.04f,-3,4.86f,1.92f,1.5f,-.33f*k);
                }
                b.across(SEA,2.1f,-3.22f,1.8f,1.39f,.63f);
                b.across(TAN,2.37f,-3.42f,2.47f,.81f,.55f);
            }
            case 5->{ // Short jacket and a cream apron.
                b.across(IVORY,.21f,-2.5f,4.2f,12.21f,.48f);
                for(int k:SIDES){
                    b.slant(IVORY,k*2.1f,.22f,-2.69f,4.28f,1.42f,.93f,-.31f*k);
                    b.slant(GLAZE,k*2.38f,1.14f,-2.76f,1.43f,7.51f,.62f,.13f*k);
                }
                for(int k=0;k<3;k++)b.slant(LEATHER,0,2.33f+1.63f*k,-2.91f,3.42f,.44f,.58f,
                    k%2==0?.28f:-.28f);
                b.across(IVORY,7.03f,-2.75f,6.37f,5.42f,.53f);
                b.slant(GOLD,-.22f,1.49f,-3.07f,1.38f,1.38f,.66f,.78f);
            }
            case 6->{ // Crossed sun cloth with a blue selvedge.
                cross(b,IVORY,SEA);
                b.across(SEA,6.88f,-2.79f,8.76f,2.03f,5.58f);
                // A notched staff slung clear of the head and the ponytail.
                float back=road?5.53f:3.68f;
                b.slant(TAN,1.41f,-5.93f,back,1.16f,20.72f,1.12f,.59f);
                for(int n=0;n<4;n++)b.slant(n==0?BOOT:IVORY,6.56f-.84f*n,-3.52f+n*1.25f,
                    back-.14f,1.26f,.37f,1.41f,.59f);
                b.slant(LEATHER,-.72f,6.6f,2.31f,1.86f,2.39f,back-.14f,.59f);
            }
            case 7->{ // Asymmetric riding coat with toggles.
                b.across(LEATHER,-.02f,-2.51f,8.87f,12.19f,5.02f);
                b.slant(MADDER,-.62f,.61f,-2.74f,5.38f,9.43f,.71f,.29f);
                b.slant(BOOT,1.89f,-.37f,-2.96f,.72f,9.92f,.74f,.36f);
                for(int k:SIDES)b.slant(FUR,2.26f*k,.14f,-3.08f,4.82f,1.65f,1.22f,-.38f*k);
                for(int n=0;n<3;n++)b.box(COPPER,1.31f-.45f*n,3.29f+n*1.52f,-3.19f,1.82f,.58f,.71f);
                b.slant(BOOT,-.26f,.21f,-3.28f,1.13f,10.41f,.71f,-.76f);
            }
        }
        belt(b,i,dress);
    }
    private static void hind(Needle b){
        b.slant(PINE,0,1.86f,-3.31f,2.59f,2.51f,.62f,.785f);
        b.box(SILVER,-1.06f,2.87f,-3.53f,1.81f,.76f,.33f);
        b.slant(SILVER,.74f,2.07f,-3.54f,.47f,1.27f,.42f,.45f);
        b.box(SILVER,.72f,2.09f,-3.56f,.79f,.42f,.42f);
        for(int k:SIDES)b.box(SILVER,k*.59f-.28f,3.47f,-3.46f,.32f,.76f,.3f);
    }
    private static void cross(Needle b,int bands,int trim){
        for(int k:SIDES){
            b.slant(bands,k*1.69f,.03f,-2.84f+.13f*k,3.08f,7.38f,.87f,.68f*k);
            b.slant(trim,1.19f*k,.58f,-3.11f+.11f*k,.51f,7.22f,.73f,.68f*k);
        }
        b.slant(GOLD,2.48f,1.86f,-3.43f,1.45f,1.45f,.73f,.785f);
    }
    /** Familiar fastenings move between work, hearth and ceremony. No
     * weapons or armour indoors, even on the infantry captain's gown. */
    private static void bodice(Needle b,int i,boolean feast){
        switch(i){
            case 0->{ // An ivory collar, the same close row of brass buttons.
                for(int k:SIDES){
                    b.slant(feast?IVORY:LINEN,2.14f*k,.14f,-2.94f,4.2f,feast?2.03f:1.25f,1.02f,-.48f*k);
                    b.slant(feast?GOLD:RED,1.65f*k,1.41f,-2.98f,.4f,6.86f,.54f,.15f*k);
                }
                for(int n=0;n<4;n++)b.across(feast?GOLD:COPPER,2.63f+1.47f*n,-3.13f,.73f,.73f,.51f);
            }
            case 1->{ // Folded sailor collar and an eye splice at the throat.
                b.across(SEA,-.14f,2.22f,8.91f,6.42f,.92f);
                for(int k:SIDES){
                    b.slant(SEA,2.41f*k,.05f,-2.98f,2.52f,5.46f,.93f,.79f*k);
                    b.slant(IVORY,2.33f*k,.36f,-3.16f,.57f,4.87f,.58f,.79f*k);
                    b.slant(feast?SILVER:LINEN,.68f*k,3.54f,-3.03f,.54f,2.92f,.53f,-.31f*k);
                }
                b.slant(COPPER,0,3.47f,-3.32f,1.41f,1.31f,.66f,.78f);
            }
            case 2->{ // The silver hind is also the fastening of the formal wrap.
                for(int k:SIDES){
                    b.slant(feast?UNDYED:SAGE,k*2.5f,.18f,-2.84f,5.03f,2.21f,1.09f,-.38f*k);
                    b.slant(SILVER,k*2.54f,1.86f,-3.06f,4.76f,.37f,.56f,-.38f*k);
                    b.slant(feast?UNDYED:SAGE,k*3.47f,1.21f,-2.89f,1.96f,6.5f,.67f,.08f*k);
                }
                hind(b);
            }
            case 3->{ // Overlapping left shoulder, clasp echoing the repaired plate.
                b.across(SLATE,-.21f,-2.93f,8.16f,1.62f,.95f);
                b.slant(PLUM,.1f,.44f,-2.95f,3.21f,8.12f,.83f,-.95f);
                b.slant(feast?GOLD:STEEL,-.37f,1.65f,-3.08f,.52f,8.21f,.59f,-.95f);
                b.slant(STEEL,2.89f,.39f,-3.18f,1.98f,1.98f,.83f,.785f);
                b.slant(feast?SILVER:SLATE,2.89f,.86f,-3.42f,1.01f,1.01f,.45f,.785f);
            }
            case 4->{ // Broad fur yoke above a pair of wooden toggles.
                for(int k:SIDES){
                    b.slant(FUR,k*2.47f,-.17f,-3.15f,5.26f,2.48f,1.52f,-.33f*k);
                    b.box(feast?SEA:LINEN,k*1.3f-.51f,2.14f,-2.94f,1.02f,6.23f,.71f);
                }
                for(int n=0;n<2;n++){
                    b.across(feast?SILVER:LEATHER,3.49f+2.04f*n,-3.1f,3.54f,.56f,.71f);
                    b.across(TAN,3.29f+2.04f*n,-3.27f,1.52f,.96f,.58f);
                }
                if(!feast)b.across(LINEN,6.92f,-2.89f,6.23f,5.46f,.75f);
            }
            case 5->{ // Cream linen fronts with the ledger keeper's lacing.
                for(int k:SIDES){
                    b.slant(IVORY,k*2.07f,.14f,-2.9f,4.23f,1.73f,1.08f,-.29f*k);
                    b.slant(GLAZE,k*1.84f,1.45f,-2.96f,.9f,6.79f,.62f,.12f*k);
                }
                for(int k=0;k<4;k++)b.slant(feast?IVORY:LEATHER,0,2.53f+1.22f*k,-3.14f,
                    3.65f-.17f*k,.42f,.53f,k%2==0?.29f:-.29f);
                if(!feast)b.across(IVORY,7.19f,-2.75f,6.37f,5.29f,.71f);
            }
            case 6->{ // Indigo folds of the sun cloth, reversed for the feast.
                cross(b,feast?SEA:IVORY,feast?GOLD:SEA);
                b.across(SEA,6.89f,-2.95f,8.78f,1.6f,5.91f);
            }
            case 7->{ // Side closure of a riding coat, narrow bands of copper.
                b.slant(MADDER,-.66f,.32f,-2.79f,5.31f,7.88f,.67f,.31f);
                b.slant(feast?GOLD:LEATHER,1.39f,-.14f,-3.01f,.63f,8.52f,.69f,.39f);
                for(int k:SIDES)b.slant(feast?BRICK:LINEN,2.13f*k,.12f,-3.09f,4.53f,1.42f,.97f,-.39f*k);
                for(int n=0;n<3;n++)b.box(COPPER,.79f-.56f*n,2.96f+1.62f*n,-3.19f,1.98f,.56f,.61f);
            }
        }
    }
    private static void belt(Needle b,int i,int dress){
        boolean feast=dress==FEAST,home=dress==HOME;
        int trim=metal(i);
        b.across(feast?SECOND[i]:home?DYE[i]:LEATHER,8.42f,-3.19f,9.26f,1.44f,6.38f);
        b.across(home?TAN:i==3?STEEL:trim,8.34f,-3.47f,2.04f,1.59f,.59f);
        b.across(feast?DYE[i]:BOOT,8.74f,-3.55f,1.18f,.81f,.33f);
        if(feast){
            // Two mirrored ears of wheat stitched along the belt. The long
            // panels have the same dye as the everyday dress, with no veil.
            for(int k:SIDES){
                b.box(STRAW,k*2.76f-1.76f,9.01f,-3.28f,3.52f,.28f,.43f);
                for(int j=0;j<3;j++){
                    float x=k*(1.61f+j*.86f);
                    b.slant(GOLD,x,8.65f,-3.35f,.74f,.35f,.42f,-.57f*k);
                    b.slant(GOLD,x,9.27f,-3.35f,.74f,.35f,.42f,.57f*k);
                }
                b.slant(LINEN,k*4.16f,8.92f,-3.37f,.76f,.43f,.46f,0);
            }
            if(i!=0)return; // The family key stays on its loop.
        }
        if(home){
            b.slant(DYE[i],-1.72f,9.51f,-3.08f,1,3.31f,.71f,.22f);
            if(i!=0&&i!=1&&i!=4&&i!=5)return;
        }
        switch(i){
            case 0->{ // A key on a worn loop, hanging outside the coat.
                b.box(TAN,1.94f,8.27f,-3.46f,1.34f,2.07f,1.31f);
                for(int k:SIDES){
                    b.box(COPPER,2.42f+k*.79f,9.39f,-3.73f,.44f,1.76f,.61f);
                    b.box(COPPER,1.91f,10.11f+k*.74f, -3.74f,1.51f,.42f,.67f);
                }
                b.box(COPPER,2.41f,10.98f,-3.71f,.54f,2.89f,.61f);
                b.box(COPPER,2.81f,12.71f,-3.69f,.65f,.48f,.61f);
                b.box(COPPER,2.81f,13.41f,-3.69f,.91f,.46f,.61f);
            }
            case 1->{ // Rope belt and a coil with an open centre.
                b.across(LINEN,8.02f,-3.31f,9.38f,.63f,6.62f);
                for(int k:SIDES){
                    b.box(LINEN,2.8f+k*1.26f,9.74f,-3.91f,.71f,2.51f,1.46f);
                    b.box(LINEN,2.14f,10.65f+k*1.48f,-3.93f,2.04f,.69f,1.43f);
                }
                b.box(COPPER,2.65f,8.86f,-4.14f,1.04f,1.81f,.91f);
            }
            case 2->{
                for(int k:SIDES)b.slant(SAGE,2.47f*k,9.37f,-2.89f,.67f,3.92f,.51f,-.14f*k);
            }
            case 3->{
                b.box(BOOT,2.13f,8.81f,-3.31f,1.66f,2.62f,.74f);
                b.box(STEEL,2.01f,9.69f,-3.46f,1.92f,.57f,.61f);
            }
            case 4->{ // Wooden spoon and a separate knotted counting cord.
                if(!home){
                    b.slant(TAN,3.04f,8.72f,-3.41f,.59f,4.18f,.67f,-.15f);
                    b.slant(TAN,3.46f,12.52f,-3.73f,1.77f,2.09f,.81f,-.15f);
                    b.slant(LEATHER,3.46f,12.95f,-3.85f,.89f,1.32f,.45f,-.15f);
                }
                b.box(LEATHER,-2.91f,9.32f,-3.17f,.49f,5.87f,.62f);
                for(int n=0;n<4;n++)b.box(n==0||n==3?TAN:STRAW,-3.18f,10.11f+1.38f*n,
                    -3.41f,1.04f,.6f,.81f);
            }
            case 5->{ // A little cinched pouch with a few pieces of dried fruit.
                b.box(TAN,1.67f,9.79f,-3.72f,3.01f,3.19f,2.36f);
                b.box(LINEN,2.13f,9.18f,-3.56f,2.14f,1.47f,1.88f);
                b.box(BOOT,2.18f,9.61f,-3.88f,2.05f,.63f,2.41f);
                b.slant(RED,2.77f,8.74f,-3.79f,.76f,.81f,.89f,.31f);
                b.slant(BRICK,3.57f,8.61f,-3.66f,.74f,.97f,.88f,-.19f);
            }
            case 6->{
                b.box(TAN,2.63f,8.74f,-3.74f,1.28f,2.42f,1.76f);
                b.slant(LEATHER,3.23f,10.12f,-4.09f,2.86f,2.93f,2.24f,.73f);
                b.box(SEA,1.68f,11.09f,-4.33f,3.12f,.97f,2.71f);
                b.box(COPPER,2.56f,8.7f,-3.93f,1.38f,.71f,1.89f);
            }
            case 7->{
                b.across(SEA,8.61f,-3.63f,1.28f,1.04f,.29f);
                b.slant(LEATHER,3.61f,8.34f,-3.69f,4.69f,4.67f,2.32f,-.15f);
                b.slant(IVORY,3.44f,8.23f,-3.8f,3.99f,.66f,.81f,-.15f);
                b.slant(TAN,3.47f,8.54f,-3.97f,4.78f,2.34f,1.77f,-.15f);
                b.slant(BOOT,3.74f,9.98f,-4.13f,1,2.41f,.96f,-.15f);
                b.slant(COPPER,3.71f,10.54f,-4.31f,.74f,.72f,.52f,-.15f);
            }
        }
    }
    private static void sleeve(Needle b,int i,int dress,int k){
        boolean iron=armoured(i,dress),feast=dress==FEAST,home=dress==HOME;
        int dye=DYE[i],edge=SECOND[i];
        int shirt=home?switch(i){
            case 0,2->SAGE;case 3->PLUM;case 4->QUILT;case 6->LINEN;case 7->MADDER;default->IVORY;
        }:iron?MAIL:feast?dye:i==0?SAGE:i==4?QUILT:i==7?MADDER:LINEN;
        b.box(shirt,k-2.22f,-2.23f,-2.22f,4.44f,9.74f,4.44f);
        b.box(home?edge:dye,k-2.39f,-2.41f,-2.4f,4.78f,3.45f,4.8f);
        int cuff=i==1&&k>0?UNDYED:home?(i==3||i==7?LEATHER:LINEN):iron?LEATHER:feast?edge:i==0?SAGE:i==6?DYE[i]:BOOT;
        b.box(cuff,k-2.33f,5.57f,-2.33f,4.66f,2.26f,4.66f);
        b.box(feast?metal(i):home?dye:iron?STEEL:edge,k-2.4f,5.76f,-2.39f,4.8f,.71f,4.78f);
        if(i==1&&k>0)b.slant(UNDYED,3.13f,6.43f,-1.56f,1.55f,.93f,2.43f,.52f);
        if(home){
            if(i==2||i==4)b.box(i==2?SAGE:FUR,k-2.49f,-2.43f,-2.49f,4.98f,2.11f,4.98f);
            else if(i==1||i==5||i==6)b.box(LINEN,k-2.41f,1.21f,-2.41f,4.82f,1.62f,4.82f);
            else b.box(dye,k-2.36f,1.32f,-2.36f,4.72f,.64f,4.72f);
        }else if(iron){
            for(int n=0;n<3;n++){
                float wide=5.63f-.36f*n;
                b.slant(n==1?SLATE:STEEL,1.19f*k,-2.99f+1.25f*n,-wide/2,wide,1.48f,wide,.111f*k);
            }
            if(k>0){
                // A dark recess beneath a narrow, newly riveted repair.
                b.slant(SLATE,1.75f,-2.4f,-3.02f,2.23f,.87f,.62f,-.19f);
                b.slant(SILVER,1.71f,-2.48f,-3.13f,.56f,1.04f,.36f,.11f);
                for(int j:SIDES)b.box(STEEL,1.42f+.82f*j,-2.24f,-3.19f,.46f,.45f,.44f);
            }else b.box(STEEL,-2.12f,-2.35f,-2.97f,.84f,.88f,.51f);
        }else if(feast){
            int wrap=i==4?FUR:i==2?UNDYED:i==5?GLAZE:edge;
            float w=i==4||i==2?5.43f:i==0||i==5?4.91f:5.06f;
            b.box(wrap,k-w/2,-2.48f,-w/2,w,2.46f,w);
            b.box(metal(i),k-w/2-.04f,-.22f,-w/2-.04f,w+.08f,.67f,w+.08f);
            b.box(i==3?SLATE:i==6?SEA:IVORY,k-2.38f,4.42f,-2.38f,4.76f,1.11f,4.76f);
            if(i==2||i==5)b.box(wrap,k-2.32f,.56f,-2.32f,4.64f,2.74f,4.64f);
        }else if(i==0&&k<0){
            b.box(SLATE,-2.16f,4.16f,-2.33f,.96f,1.19f,.43f);
            b.box(PEAT,-2.54f,4.92f,-2.39f,.67f,.57f,.48f);
            b.box(SLATE,-.34f,3.31f,-2.36f,.49f,.51f,.49f);
        }else if(i==1){
            b.box(IVORY,k-2.41f,1.21f,-2.41f,4.82f,1.62f,4.82f);
        }else if(i==4||i==7){
            b.box(i==4?FUR:LEATHER,k-2.46f,-2.43f,-2.46f,4.92f,1.53f,4.92f);
        }else if(i==2||i==6){
            b.box(edge,k-2.29f,1.03f,-2.29f,4.58f,4.11f,4.58f);
            b.box(i==2?IVORY:GOLD,k-2.41f,4.63f,-2.42f,4.82f,.67f,4.84f);
        }
    }
    private static void hem(Needle b,int i,int dress,int k){
        boolean feast=dress==FEAST,home=dress==HOME,longer=longCoat(i,dress);
        float length=longer?8.79f:home?(i==6?2.82f:i==1?5.93f:4.71f):i==4||i==5?6.14f:i==1||i==6?2.21f:3.56f;
        int dye=wool(i,dress),trim=feast?metal(i):home?LINEN:SECOND[i];
        // Left and right front edges overlap slightly. Stagger depth so they
        // cannot flicker together when the walking cycle comes to a halt.
        float x=.24f*k,z=-2.55f+.024f*k;
        b.box(dye,x-2.29f,-.77f,z,4.58f,length+.8f,-2*z);
        b.box(trim,x-2.36f,length-.92f,z-.08f,4.72f,.84f,.17f-2*z);
        if(feast||i==2||i==4||i==5){
            int panel=feast?(i==4?ICE:SECOND[i]):i==2?PINE:i==4?LINEN:IVORY;
            float edge=feast||i==2?.15f:1.16f;
            b.box(panel,-.93f*k-1.06f-(k<0?edge:0),-.62f,z-.18f,2.12f+edge,length-.19f,.51f);
            b.box(trim,(.09f+edge)*k-.27f,-.59f,z-.26f,.54f,length-.52f,.53f);
        }
        if(!longer){
            if(i==6){
                b.across(SAGE,1.91f,-2.25f,4.51f,5.76f,4.5f);
                b.across(LEATHER,6.81f,-2.34f,4.69f,1.02f,4.68f);
                if(!home){
                    b.box(PEAT,x-1.63f,5.78f,-2.3f,1.41f,1.23f,.42f);
                    b.box(TAN,x+.81f,6.27f,-2.31f,.73f,.81f,.39f);
                }
            }else b.across(i==7?LEATHER:BOOT,2.11f,-2.22f,4.44f,6.29f,4.44f);
            if(i==1)b.across(TAN,4.17f,-2.34f,4.72f,.88f,4.68f);
            if(i==3){
                b.across(STEEL,4.08f,-2.74f,3.64f,5.16f,.87f);
                b.across(SLATE,4.46f,-2.86f,3.86f,.76f,.7f);
                b.across(SILVER,5.31f,-2.92f,.64f,3.48f,.62f);
            }
        }
        b.across(BOOT,7.53f,-2.27f,4.54f,4.36f,4.54f);
        b.across(home?LEATHER:BOOT,10.16f,-2.99f,4.67f,1.85f,5.26f);
        b.across(feast?metal(i):i==3&&!home?STEEL:LEATHER,9.02f,-2.39f,4.74f,.8f,4.78f);
    }
    private static void mantle(Needle b,int i,int dress){
        if(dress!=FEAST)return;
        int cloth=DYE[i],trim=SECOND[i];
        float len=i==0||i==3?12.63f:18.24f;
        b.across(cloth,.24f,0,9.97f,len,.81f);
        b.across(trim,len-.92f,-.11f,10.12f,.83f,1.03f);
        for(int k:SIDES)b.box(trim,k*4.68f-.34f,.31f,-.09f,.68f,len-1.28f,1);
    }

    // The cloak belongs to the travelling party, not to the wearer's
    // original faction. Its colour variants are shared across all fits.
    static void travelling(Needle b,int cloth,boolean collar){
        if(collar){
            b.across(cloth,-.48f,-3.38f,10.08f,1.81f,6.76f);
            for(int k:SIDES)b.slant(cloth,k*3.61f,.21f,-3.52f,3.22f,1.76f,1.29f,-.26f*k);
            b.slant(COPPER,-3.14f,.46f,-3.83f,1.49f,1.48f,.67f,.785f);
        }else{
            b.across(cloth,.11f,0,10.24f,9.87f,.72f);
            b.across(LEATHER,9.14f,-.09f,10.38f,.8f,.9f);
            for(int k:SIDES)b.box(LEATHER,k*4.88f-.33f,.24f,-.06f,.66f,9.48f,.84f);
        }
    }
    static void weddingBand(Needle b){
        // A partial band at the base of one finger of the closed left fist.
        // A full cube around the wrist would read as a second sleeve cuff.
        b.box(COPPER,1.48f,8.99f,-2.16f,.62f,1.19f,.46f);
        b.box(COPPER,1.48f,9.81f,-2.13f,.62f,.34f,4.24f);
        b.box(COPPER,1.48f,9.23f,1.74f,.62f,.9f,.4f);
    }
    static void redThread(Needle b){
        // Inner face of the left cuff, with the loose end just folded under.
        b.box(RED,-1.42f,7.35f,-2.45f,2.52f,.43f,.46f);
        b.box(RED,-1.45f,7.36f,-2.37f,.29f,.43f,4.48f);
        b.box(RED,-1.36f,7.63f,-2.43f,.49f,.53f,.41f);
    }
}
