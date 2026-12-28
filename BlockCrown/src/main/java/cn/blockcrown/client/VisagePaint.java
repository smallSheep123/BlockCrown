package cn.blockcrown.client;

import cn.blockcrown.sim.Visage;
import static cn.blockcrown.sim.Visage.*;

/**
 * Original block portraits. A 16x16 face keeps the broad shapes of an eight-pixel
 * skin and spends the half-steps on the eyebrows and mouth. ARGB, standard player UVs.
 * Drawing is deterministic. Only a new face or pose needs to be uploaded.
 */
public final class VisagePaint {
    public static final int SIZE=128;
    public static final int REST=0, BLINK=1, SPEAK=2, VOWEL=3, FIGHT=4, HURT=5, GRIN=6,
            SAD=7, QUESTION=8, SURPRISE=9,
            CONCERN=10, SOFT_REPLY=11, ASK=12, SMILE=13;
    // Portrait-only variations. The selectable poses and their IDs stay intact.
    static final int QUIET_BLINK=14, LOW_VOWEL=15;
    /** Four pose bits distinguish the live portraits, including signed named identities. */
    public static long cacheKey(int code,int pose){return ((long)code<<4)|pose;}
    private static final int[] COMPLEXIONS={
        0xf0bf99,0xdca477,0xe59e76,0xc77c52,0xc59260,0xab6c45,0x8a5438,0x643c32
    };
    private static final int[] THREADS={
        0x292328,0x79432a,0xc39350,0xa74c2a,0x4b3025,0x766050,0xa09d90,0xd9d5c7
    };
    private static final int[] IRISES={
        0x593627,0xa35d1d,0x83753a,0x297698,0x577895,0x407453,0x995b35,0x71717a
    };
    // Each row runs from temple to nose. Leave a corner on each side of the
    // pupil when there is room, so both eyes look ahead even on a 16px face.
    private static final String[][] EYES={
        {".....",".llll",".wppw",".wiid"}, // 朗目
        {".....",".....","lllll","dwccw"}, // 细长
        {"l....",".llll",".wppw",".diid"}, // 上挑
        {".....","..lll",".lppw","ldiiw"}, // 下垂
        {".....","sllls",".wppw",".diid"}, // 深窝
        {".llll",".wppw",".wppw",".diid"}, // 圆眸
        {"l....",".llll","dwppd",".diid"}, // 凤眼
        {".....","lllll","lwppw",".diid"}, // 浓睫
        {".....",".....",".llll",".acca"}, // 窄缝
        {".....",".llll",".wppw",".siis"}, // 卧蚕
        {".....","..ll.",".lppl",".wiiw"}, // 杏眼
        {".....",".ssll",".wppd","..iid"}, // 凹眼
        {".....","..lll","..ppw","..iid"}, // 短圆
        {".....",".....",".llll",".wccw"}, // 倦眼
        {"ll...","..lll",".wppw","..iid"}, // 剑目
        {".....",".llll",".wppw","s.ii."} // 含笑
    };
    private static final String[] ROUND_LID={".....",".llll",".wppw",".wiiw"};
    private static final String[] RAISED_LID={"l....",".llll","dwppw",".wiid"};
    // One chunky fringe column per classic skin texel.
    private static final String[] FRINGES={
        "00000000","32222223","43234324","44433224",
        "42233444","44444444","43434344","42222224",
        "32122123","43322334","43222234","44322344",
        "44322234","44422444","44443224","45433444"
    };

    // The peers and companions have their own palette, haircut, costume mesh and
    // identifying marks. The order here is the order in the travel and court ledgers.
    private record Person(int skin,int hair,int eye,int iris,int brow,int face,int cut,int beard,int mark){}
    private static final Person[] PEOPLE={
        new Person(0xc38960,0xaaa595, 4,4,3,7, 8,5,3),
        new Person(0xda9966,0x814227,10,5,2,4,14,0,0),
        new Person(0xae7049,0x312830,14,0,1,0, 2,4,0),
        new Person(0x915f49,0x402b23, 1,6,5,2, 6,0,0),
        new Person(0xd49d79,0xb48955, 2,2,1,3,11,0,0),
        new Person(0xdc9c6b,0x3a2722,14,0,6,3, 1,4,7),
        new Person(0xb7805c,0x976645, 6,1,2,1, 7,3,0),
        new Person(0xc38e64,0xd9d7c8, 8,4,7,7, 0,6,6),
        new Person(0xe3b48b,0xba8b50, 7,3,5,4,13,0,0),
        new Person(0xad714c,0x986445,11,4,3,5, 3,4,7),
        new Person(0xb97d56,0x30242a, 9,0,0,2, 9,0,0),
        new Person(0xb57851,0xd9d7c8,15,6,4,6, 4,2,0),
        new Person(0x7d4b33,0x251e1b, 4,0,1,0, 7,4,0),
        new Person(0xa16446,0x30252a, 5,1,2,3,12,0,4),
        new Person(0xbe8051,0x251e1b,13,0,7,1, 3,3,0),
        new Person(0xbe8562,0x251e1b, 0,2,3,0,11,0,0),
        new Person(0xdfa574,0x804129,10,6,2,2,14,0,5),
        new Person(0xbe8b65,0xa6a18f, 1,4,0,7, 8,5,6),
        new Person(0xe5aa7e,0x804129, 2,5,1,3,11,0,1),
        new Person(0x7b4d38,0x251e1b, 0,0,3,5, 0,4,0),
        new Person(0xd7a778,0xd9d7c8, 3,4,2,7,13,0,6),
        new Person(0xc27c4e,0x30242a,15,1,5,1, 4,2,0),
        new Person(0xa56344,0x251e1b,12,0,7,4, 7,0,0),
        new Person(0xc08658,0x30242a,11,1,6,0, 1,4,0)
    };

    // 32..47 are auxiliary portrait clock ids, not people. Keep a separate
    // block of actual face numbers so none can alias a peer or a companion.
    private static final Person[] HOUSE={
        new Person(0xcb946c,0x5a3a28, 7,4,0,1, 9,0,0),
        new Person(0xb27850,0x312830,15,0,5,6, 6,0,5),
        new Person(0xdba985,0xb48955, 5,2,2,4,12,0,1),
        new Person(0xcf9a70,0x8e5a30,14,4,3,0, 2,0,2),
        new Person(0xe6ba94,0xc39350,11,3,7,3,14,0,0),
        new Person(0xc08a62,0x79432a,10,6,2,2, 5,0,4),
        new Person(0x8a5a3e,0x251e1b, 0,1,0,5,10,0,0),
        new Person(0xbe8051,0x2a211f, 2,6,1,3,11,0,5)
    };
    public static boolean household(int face){return face>=48&&face<48+HOUSE.length;}
    static int hairOf(int face){return HOUSE[face-48].hair;}

    private final int[] pixels=new int[SIZE*SIZE];
    private final int base,hair,iris,style,beard,mark,shape,eye,brow,pose,id;
    private final int shadow,light,red,locks;
    private VisagePaint(int code,int who,int pose){
        this.id=who;this.pose=pose;
        if(who>=8){
            Person p=household(who)?HOUSE[who-48]:PEOPLE[who-8];
            base=p.skin;hair=p.hair;iris=readable(IRISES[p.iris],base);eye=p.eye;
            style=p.cut;beard=p.beard;mark=p.mark;shape=p.face;brow=p.brow;
        }else{
            base=skin(code);hair=hair(code);iris=readable(IRISES[get(code,IRIS)],base);
            style=get(code,HAIR);beard=get(code,BEARD);mark=get(code,MARK);
            shape=get(code,FACE);eye=get(code,EYE);brow=get(code,BROW);
        }
        shadow=tint(base,-11);
        light=tint(base,7);
        red=mix(base,0xb74230,34);
        locks=tint(hair,-15);
    }
    public static int hair(int code){return THREADS[get(code,DYE)];}
    public static int skin(int code){return COMPLEXIONS[get(code,SKIN)];}
    public static int[] paint(int code){return paint(code,REST);}
    public static int[] paint(int code,boolean blink){return paint(code,blink?BLINK:REST);}
    public static int[] paint(int code,int pose){
        if(code==0||!Visage.valid(code))throw new IllegalArgumentException("No custom face");
        return new VisagePaint(code,-1,pose).draw();
    }
    public static int[] paintNamed(int id,int pose){
        if(!household(id)&&(id<8||id>=PEOPLE.length+8))throw new IllegalArgumentException("No such character");
        return new VisagePaint(0,id,pose).draw();
    }
    private int[] draw(){
        head();jaw();marks();whiskers();eyes();mouth();insignia();
        // The cheek tint must not hide the tear. The leather patch stays dry.
        if(pose==SAD){
            if(id!=10){dot(2,10,0x9ccec9);dot(2,11,0x74b4bd);}
            dot(13,10,0x9ccec9);dot(13,11,0x74b4bd);
        }
        tunic();
        return pixels;
    }
    // Preserve the stored choices; only near-identical colours need contrast.
    private static boolean similar(int c,int skin){
        int r=(c>>16&255)-(skin>>16&255),g=(c>>8&255)-(skin>>8&255),b=(c&255)-(skin&255);
        return r*r+g*g+b*b<1200;
    }
    static int readable(int c,int skin){
        return !similar(c,skin)?c:mix(c,skin<0x940000?0xe0b070:0x2a1712,40);
    }
    private static int mix(int a,int b,int pct){
        int c=0;
        for(int shift=0;shift<=16;shift+=8){
            int u=a>>shift&255,v=b>>shift&255;
            c|=((u*(100-pct)+v*pct+50)/100)<<shift;
        }
        return c;
    }
    private static int tint(int c,int value){
        return value<0?mix(c,0x190f14,-value):mix(c,0xffebc9,value);
    }
    private void at(int u,int v,int c){pixels[v*SIZE+u]=0xff000000|c;}
    private void dot(int x,int y,int c){at(16+x,16+y,c);}
    private void box(int x,int y,int w,int h,int c){
        for(int j=0;j<h;j++)for(int i=0;i<w;i++)dot(x+i,y+j,c);
    }
    private void both(int x,int y,int w,int h,int c){
        box(x,y,w,h,c);box(16-x-w,y,w,h,c);
    }
    private int line(int x){return FRINGES[style].charAt(x/2)-'0';}
    private int lock(int x,int y){
        int a=(x/2+style+(style==6||style==15?y/3:0))%5;
        return a==1?tint(hair,6):a==4?locks:hair;
    }
    private void head(){
        boolean longHair=style>=10&&style<=14;
        boolean full=beard>=4;
        for(int y=0;y<16;y++)for(int x=0;x<16;x++){
            int edge=Math.min(x,15-x),rise=line(x);
            int c=y==15||y==rise&&style!=0?shadow:base;
            if(y<rise||edge<2&&style>1&&y<(longHair?10:7))c=lock(x,y);
            dot(x,y,c);
            at(16+x,y,style==0?base:lock(x,y));
            at(32+x,y,full&&beard!=7||beard==3&&edge>=5?locks:shadow);
            int cut=switch(style){
                case 0 -> 0;
                case 1 -> Math.min(10,4+x/2);
                case 8 -> Math.min(12,4+x/2);
                case 12 -> x<4?9:16;
                case 6,15 -> Math.min(15,8+x/2);
                default -> Math.min(14,6+x/2);
            };
            int side=y<cut||longHair&&x>7||full&&x<3&&y>=7+x?lock(x,y):base;
            if(x>=3&&x<=5&&y>=8&&y<=10&&style!=12)side=y==8?base:shadow;
            at(15-x,16+y,side);at(32+x,16+y,side);
            int nape=style==0?0:style==1?9:longHair?16:style==6||style==15?15:13;
            at(48+x,16+y,y<nape?lock(x,y):shadow);
        }
    }
    private void jaw(){
        // Leave the middle of the cube clean, with the nose only implied.
        switch(shape){
            case 0 -> both(0,14,2,1,shadow);
            case 1 -> {both(0,10,1,5,shadow);both(1,14,2,1,shadow);}
            case 2 -> {both(1,10,3,1,light);both(0,14,3,1,shadow);}
            case 3 -> {both(1,10,4,1,light);both(0,12,2,3,shadow);}
            case 4 -> {both(0,11,1,4,shadow);both(1,13,2,2,shadow);both(3,14,2,1,shadow);}
            case 5 -> {both(1,11,2,2,light);box(1,15,14,1,base);}
            case 6 -> {both(1,10,3,2,light);both(0,14,2,1,shadow);}
            case 7 -> {both(1,10,3,1,shadow);both(0,11,1,4,shadow);both(2,14,2,1,shadow);}
            default -> {}
        }
    }

    private int browRow(int j,int side){
        int y=switch(brow){
            case 1 -> j<=1?4:5;
            case 2 -> j==1?5:4;
            case 4 -> j<=2?5:4;
            case 5 -> side==0?4:5;
            default -> 5;
        };
        if(pose==FIGHT)y=j<=2?5:6;
        if(pose==HURT||pose==SAD||pose==CONCERN||pose==SOFT_REPLY||pose==QUIET_BLINK||pose==LOW_VOWEL)y=j<=2?6:5;
        if(pose==QUESTION||pose==ASK)y=side==0?4:6;
        if(pose==SURPRISE)y=4;
        if(pose==SPEAK&&side==0||pose==GRIN&&j<=2)y=Math.max(4,y-1);
        return y;
    }
    private void eyes(){
        int ink=mix(hair,0x180f0e,base<0x940000?62:36);
        int lash=mix(0x190e10,hair,10);
        int pupil=mix(iris,0x15121c,66);
        int gaze=mix(iris,pupil,50);
        if(similar(gaze,base))gaze=pupil;
        int white=mix(0xf3ead2,base,16),corner=mix(base,white,55),lidLine=mix(base,0x190e10,70);
        String[] lid=id==50?ROUND_LID:id==55?RAISED_LID:EYES[eye];
        for(int side=0;side<2;side++){
            int start=side==0?1:14;
            int step=side==0?1:-1;
            int drop=0;
            if(pose!=SURPRISE)for(int j=0;j<5;j++)if(j>0||brow==1||brow==3){
                int x=start+j*step,fringe=Math.max(line(x),line(15-x));
                drop=Math.max(drop,Math.min(5,fringe+1)-browRow(j,side));
            }
            for(int j=0;j<5;j++){
                int x=start+j*step;
                if(j>0||brow==1||brow==3){
                    int y=browRow(j,side);
                    if(y<6)y=Math.min(5,y+drop);
                    boolean thick=brow==3||brow==1&&j>2;
                    if(!(brow==7&&j==1||brow==6&&j==2&&side==1)){
                        dot(x,y,ink);
                        if(thick)dot(x,y-1,ink);
                    }
                }
                if(pose==SURPRISE){
                    if(j>0){
                        boolean centre=j==2||j==3;
                        dot(x,6,lidLine);
                        dot(x,7,centre?pupil:white);
                        dot(x,8,centre?iris:white);
                        if(centre)dot(x,9,corner);
                    }
                    continue;
                }
                if(pose==BLINK||pose==QUIET_BLINK||pose==HURT){
                    if(j>0)dot(x,pose==HURT&&j<2?7:8,lash);
                    continue;
                }
                for(int k=0;k<4;k++){
                    if(pose==FIGHT&&k<2)continue;
                    int c=switch(lid[k].charAt(j)){
                        case 'w' -> white;
                        case 'd' -> corner;
                        case 'l' -> lidLine;
                        case 'p' -> pupil;
                        case 'i' -> iris;
                        case 'c' -> gaze;
                        case 'a' -> mix(base,white,86);
                        case 's' -> shadow;
                        default -> -1;
                    };
                    if(c>=0)dot(x,6+k,c);
                }
            }
        }
    }
    private void mouth(){
        int lip=mix(base,0x391515,75),inside=0x331418,teeth=0xffebcb;
        int x=shape==4||shape==2?6:5;
        int y=shape==1&&(pose==REST||pose==BLINK)?13:12;
        switch(pose){
            case SPEAK -> {
                box(5,12,6,2,inside);box(6,12,4,1,teeth);box(7,13,2,1,0xbc5d50);
            }
            case VOWEL -> {box(6,11,4,3,inside);box(7,13,2,1,0xb95845);}
            case FIGHT -> box(5,12,6,1,inside);
            case HURT -> {box(5,12,6,2,inside);box(6,12,4,1,teeth);}
            case GRIN -> {box(5,12,6,1,lip);box(6,12,4,1,teeth);box(6,13,4,1,lip);both(4,11,1,1,lip);}
            case SMILE -> {
                box(6,12,4,1,lip);both(5,11,1,1,lip);
                both(4,11,1,1,mix(base,0x972d23,34));
            }
            case SOFT_REPLY -> {box(6,12,4,2,inside);box(7,13,2,1,0xa94c3e);}
            case LOW_VOWEL -> {box(7,12,2,2,inside);both(6,13,1,1,lip);}
            case ASK -> {box(6,12,5,2,inside);box(7,12,3,1,teeth);}
            case SAD -> {box(6,12,4,1,lip);both(5,13,1,1,lip);}
            // A short, pursed mouth reads even on faces with naturally downturned brows.
            case CONCERN,QUIET_BLINK -> box(6,shape==1?12:13,4,1,lip);
            case QUESTION -> {box(6,12,4,1,lip);box(10,13,2,1,lip);}
            case SURPRISE -> box(7,11,2,3,inside);
            default -> {
                if(eye==15||eye==9||id==24){
                    box(6,y,4,1,lip);both(5,y-1,1,1,lip);
                }else if(eye==2||brow==5){
                    box(6,y,4,1,lip);dot(10,y-1,lip);
                }else if(eye==13||brow==4){
                    box(6,y,4,1,lip);
                }else box(x,y,16-2*x,1,lip);
            }
        }
    }
    private void marks(){
        int spots=mix(base,0x713220,52);
        int scar=mix(base,0xffd9a4,56);
        switch(mark){
            case 1 -> {both(1,10,1,1,spots);both(2,11,1,1,spots);both(4,10,1,1,spots);}
            case 2 -> {box(4,11,3,1,scar);box(7,10,4,1,scar);}
            case 3 -> {box(10,3,1,3,scar);box(11,6,1,2,scar);box(12,9,1,3,scar);}
            case 4 -> dot(12,10,0x39211a);
            case 5 -> both(1,10,4,1,red);
            case 6 -> {both(1,10,3,1,shadow);both(0,9,1,1,shadow);both(3,12,1,2,shadow);}
            case 7 -> {box(3,9,1,2,scar);box(2,11,1,2,scar);}
            default -> {}
        }
    }
    private void whiskers(){
        int stubble=mix(base,hair,31);
        switch(beard){
            case 1 -> {both(0,11,2,5,stubble);both(2,13,2,3,stubble);box(4,14,8,2,stubble);}
            case 2 -> {box(4,11,8,1,hair);both(3,11,1,2,hair);}
            case 3 -> {both(5,11,3,1,locks);both(5,13,1,2,hair);box(6,14,4,2,hair);}
            case 4,5,6 -> {
                both(0,9,2,7,hair);both(2,11,2,5,hair);
                both(4,11,4,1,locks);box(3,14,10,2,hair);
                if(beard==5)both(4,12,1,3,hair);
                if(beard==6)box(7,14,2,2,locks);
            }
            case 7 -> {both(0,8,2,6,hair);both(2,11,1,3,hair);}
            default -> {}
        }
    }
    private void insignia(){
        switch(id){
            case 10 -> { // Leather patch and strap under the admiral's hair.
                box(1,6,5,4,0x342622);box(0,6,2,1,0x281f19);
                box(6,5,2,1,0x432d1f);box(8,4,2,1,0x432d1f);box(10,3,5,1,0x432d1f);
            }
            case 14 -> {box(0,3,16,1,0x613f58);box(7,3,2,1,0xe3bc64);}
            case 16 -> box(7,3,2,1,0xf3e3b9);
            case 19 -> both(1,4,5,1,0xb6ab97);
            case 23 -> box(0,2,16,2,0x943327);
            case 25 -> both(2,5,4,1,0x988c77);
            case 27 -> {box(2,4,2,1,0x452e24);dot(11,10,0x3d2b21);dot(12,11,0x493127);}
            case 29 -> box(6,1,2,3,hair);
            case 31 -> both(1,10,2,1,red);
            case 48 -> {box(11,1,4,1,0x813428);dot(14,2,0xbe8d5c);}
            case 49 -> {box(0,2,3,1,0x281e23);box(13,1,3,1,0x3a2e33);}
            case 50 -> {box(12,1,3,1,0x637148);dot(12,2,0xaaba96);}
            case 51 -> {box(0,1,5,1,0x632a20);box(0,2,3,1,0x632a20);}
            case 52 -> {box(0,0,16,2,0x577489);both(0,2,3,1,0xe1cda9);}
            case 53 -> {box(0,1,1,3,0x2d2123);dot(0,1,0xb98862);}
            case 54 -> {box(0,0,16,2,0x273c68);box(0,2,16,1,0x2d577a);box(10,1,4,1,0x406788);}
            case 55 -> {box(0,1,16,2,0x8f342a);box(7,1,2,2,0x38687f);both(2,1,2,1,0xd69f47);}
            default -> {}
        }
    }
    private void tunic(){
        // Under a removable tunic, colour the neck and the backs, palms and ends of
        // both hands as well. The rest of the unused outer UV layers stay transparent.
        for(int y=0;y<32;y++)for(int x=0;x<32;x++){
            int d=x/4%3==1?-4:0;
            int cloth=tint(0x957655,d);
            int leather=tint(0x493224,d);
            int trouser=tint(0x4c4439,d);
            for(int side=0;side<2;side++){
                int oy=32+side*64;
                int limb=y>=26?tint(base,x%4==0&&y>28?-9:1):y>=23?leather:cloth;
                // At 2x skin scale the end caps start at 14 for slim arms and
                // 16 for classic arms. Their overlap with the shoulder is under the sleeve.
                if(y<8&&x>=14&&x<24)limb=tint(base,-8);
                if(y==25&&id==24&&side==0)limb=x%5==0?0xd69d62:0x923b2d;
                at(80-16*side+x,oy+y,limb);
                at(32*side+x,oy+y,y<24?trouser:y==24?0x755035:leather);
            }
            for(int u=x;u<48;u+=32)at(32+u,32+y,y>=18&&y<22?leather:cloth);
        }
        for(int y=40;y<46;y++)for(int x=y<44?46:47;x<(y<44?50:49);x++)at(x,y,tint(base,-12));
    }
}
