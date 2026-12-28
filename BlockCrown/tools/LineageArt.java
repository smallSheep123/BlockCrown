import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Head studies for the 32 fictional people of the Marches. The faces are drawn
 * on a 16 by 16 grid. Every part uses the 128px humanoid UV layout, including
 * bare wrists and the underside of the chin. Hair volumes are in Regalia.
 */
public final class LineageArt {
    // Character indices are stable across recruitment, service and sovereignty.
    private static final int[] LOCKS={
        21,22,23,24,25,26,27,22, 26,22,27,21,23,21,25,29,
        23,25,27,29,28,27,28,28, 22,26,22,28,29,27,28,27
    };
    private static final int[] HAIR={0x342321,0x74412e,0xad8350,0x392920,
            0x876247,0xa29a88,0x2b2528,0x25211e,0xd6d4c7};
    private static final int BROWN=0x523424, CHESTNUT=0x6d4327, STORM=0x42545b, FIR=0x475344,
            AMBER=0x806337, PEAT=0x382825;
    private static final int CLEAN=0, BEARD=1, POINT=2, MOUSTACHE=3, STUBBLE=4, GREY=5;
    // brow (-2..2), lid (0 open / 1 hooded / 2 outer lift),
    // hairline (0..7), whiskers, age (0..3), mouth corner and cheek colour.
    private record Study(int skin, int iris, int brow, int lid, int locks, int beard,
                         int age, int smile, int rose) {}
    private static final Study[] PEOPLE={
        // Townspeople. A labourer, a cooper, two veterans and their neighbours.
        new Study(0xcc976d,FIR,      0,0,0,STUBBLE, 0, 1,14),
        new Study(0xb47e58,BROWN,    1,1,2,BEARD,   1, 0,11),
        new Study(0x976548,AMBER,    0,0,4,POINT,   2, 0,18),
        new Study(0xd7a37c,STORM,   -1,2,1,CLEAN,   0, 1,27),
        new Study(0xad764d,PEAT,     2,1,3,STUBBLE, 1,-1, 8),
        new Study(0xc78e65,BROWN,   -1,0,5,CLEAN,   3, 1,24),
        new Study(0x9c6c4e,CHESTNUT, 2,1,0,CLEAN,   1, 0, 9),
        new Study(0xe0ab80,STORM,    0,0,2,BEARD,   0, 1,26),
        // A family pair for each of the eight realms, in the order of the ledger.
        new Study(0xbf8867,STORM,    2,1,4,GREY,    3,-1,16),
        new Study(0xd2996d,FIR,      0,2,5,CLEAN,   0, 1,24),
        new Study(0xa66b48,PEAT,     1,1,2,GREY,    2, 0,11),
        new Study(0x83533e,BROWN,   -1,0,6,CLEAN,   0, 1,13),
        new Study(0xd0a07c,FIR,     -1,2,1,CLEAN,   1, 0,20),
        new Study(0xd5a07a,CHESTNUT, 2,1,0,BEARD,   2,-1,19),
        new Study(0xad7959,AMBER,    1,0,5,POINT,   2, 0,10),
        new Study(0xc38e68,STORM,    0,1,7,GREY,    3,-1,24),
        new Study(0xd6af91,STORM,    1,2,5,CLEAN,   2, 0,15),
        new Study(0xb37d5c,STORM,    2,1,3,GREY,    3,-1,12),
        new Study(0xb47b55,PEAT,     0,2,1,CLEAN,   2, 1,16),
        new Study(0xb17b53,CHESTNUT,-2,1,4,MOUSTACHE,3,1,13),
        new Study(0x764932,PEAT,     1,0,6,BEARD,   1, 0,10),
        new Study(0x955f44,AMBER,    0,2,2,CLEAN,   1,-1,18),
        new Study(0xbb855e,PEAT,     1,1,1,POINT,   2, 0,15),
        new Study(0xc38d6d,BROWN,    2,2,5,CLEAN,   1, 0,22),
        // Road companions. Keep the yarn, silver beard, freckles and forge ash subtle.
        new Study(0xd59b77,CHESTNUT,-1,0,1,CLEAN,   0, 1,34),
        new Study(0xb18466,STORM,    0,1,4,GREY,    3, 1,21),
        new Study(0xdba47a,FIR,      2,2,2,CLEAN,   0, 0,23),
        new Study(0x784b35,BROWN,    1,0,7,BEARD,   1, 0,10),
        new Study(0xd0a182,STORM,    1,1,5,CLEAN,   3, 0,17),
        new Study(0xb47a52,AMBER,   -2,0,6,MOUSTACHE,1,1,12),
        new Study(0x976349,PEAT,    -1,2,3,CLEAN,   2, 1,19),
        new Study(0xb98362,PEAT,     2,1,0,MOUSTACHE,1,0,13)
    };
    private static final String[] LINE={
        "5533334433444455","5443344554332344","6544454334333445","4443443343444456",
        "6544322222234456","5433322222233345","6454453434544546","4321111111111234"
    };
    private final BufferedImage skin=new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB);
    private final int id,base,hair;
    private final Study p;
    private LineageArt(int id){
        this.id=id;p=PEOPLE[id];base=p.skin;hair=HAIR[LOCKS[id]-21];
    }
    private static int mix(int a,int b,int percent){
        int c=0;
        for(int shift=0;shift<=16;shift+=8){
            int u=a>>shift&255,v=b>>shift&255;
            c|=((u*(100-percent)+v*percent+50)/100)<<shift;
        }
        return c;
    }
    private static int tint(int a,int d){
        return mix(a,d<0?0x281613:0xffebc7,Math.abs(d));
    }
    private void at(int x,int y,int c){
        skin.setRGB(x,y,0xff000000|c);
    }
    private void rect(int x,int y,int w,int h,int c){
        for(int j=y;j<y+h;j++)for(int i=x;i<x+w;i++)at(i,j,c);
    }
    private void dot(int x,int y,int c){at(16+x,16+y,c);}
    private int sample(int x,int y){return skin.getRGB(16+x,16+y)&0xffffff;}
    private void blend(int x,int y,int c,int amount){dot(x,y,mix(sample(x,y),c,amount));}
    private void row(int x,int y,int w,int c){rect(16+x,16+y,w,1,c);}
    private void head(){
        int line=p.locks;
        rect(16,0,16,16,hair);
        rect(32,0,16,16,tint(base,-12));
        for(int v=0;v<16;v++)for(int u=0;u<16;u++){
            int d=Math.min(u,15-u),rise=LINE[line].charAt(u)-'0';
            int c=base;
            if(v<=rise)c=tint(base,-10);
            else if(v<=5)c=tint(base,7);
            if(d==0)c=tint(base,-13);
            if(d==1)c=tint(base,-6);
            if(v>=13)c=tint(c,v==15?-11:-4);
            if(v>=9&&v<=11&&d<6){
                int weight=(v==10?100:60)*(d<=1?40:d==5?64:100)/100;
                c=mix(c,0xb6533a,weight*p.rose/100);
            }
            if(v==9&&d>=1&&d<=3)c=tint(c,10);
            if(v>=11&&v<=13&&d<=2)c=tint(c,-p.age*4);
            if(v<rise || (d==0&&v<6+(id%3))){
                c=tint(hair,(id+u*5)%9-4+(v==rise-1?-8:0));
                if(p.locks==7)c=tint(base,v<2?-6:1);
            }
            if(line==7)at(u+16,v,tint(base,-4+(u*7+v*3)%7));
            dot(u,v,c);
            // Sideburns run behind the temple. Match the separate hair geometry.
            int fringe=line==7?0:Math.min(13,6+u/2+(u+id)%2);
            int side=v<fringe?tint(hair,(u*5+id+v/7)%11-5):tint(base,-7);
            if(v>=12&&u<4&&(p.beard==BEARD||p.beard==GREY))side=hair;
            at(15-u,16+v,side);at(32+u,16+v,side);
            at(48+u,16+v,v<fringe+3&&line!=7?tint(hair,(u*5+v/6)%10-5):tint(base,-9));
            if(v>=7&&v<=10&&u>=4&&u<=6){
                int ear=tint(base,u==5&&v==9?-25:v==7?12:-8);
                at(15-u,16+v,ear);at(32+u,16+v,ear);
            }
        }
        if(p.age>=2){
            for(int x=5;x<=10;x++)if(x!=8)blend(x,4,0x68372c,p.age*4);
            for(int x:new int[]{1,2,13,14})blend(x,8,0x4c3024,p.age*5);
            for(int x:new int[]{5,10})blend(x,12,0x632f24,p.age*5);
        }
    }
    private void eyes(){
        int ink=mix(0x271813,hair,22),brow=mix(tint(hair,-36),base,16);
        int white=mix(base,0xf4e0bc,base<0xa00000?63:76);
        for(int i=0;i<2;i++){
            int cx=4+7*i;
            int s=i==0?1:-1;
            int y=p.lid==1?8:7;
            int by=5+(i==1&&p.brow==-2?-1:0);
            int wing=by+(p.brow>0?-1:p.brow<0?1:0);
            for(int t=-2;t<2;t++){
                int a=t==-2?wing:by;
                dot(cx+t*s,a,t==-2?mix(brow,base,34):brow);
                if(p.age>=2&&t!=-2)blend(cx+t*s,a+1,brow,27);
            }
            for(int t=-1;t<=1;t++){
                int x=cx+t*s;
                int lid=y-1-(p.lid==2&&t==-1?1:0);
                dot(x,lid,t==0?ink:mix(base,ink,67));
                dot(x,y,t==0?0x271b18:white);
                if(y==7)dot(x,8,t==0?p.iris:mix(white,base,28));
                if(p.lid==1&&t==0)dot(x,8,mix(p.iris,0x241b18,58));
                if(p.age>=1&&t!=1)blend(x,9,0x672c25,11+p.age*3);
            }
            if(p.lid==2)dot(cx-2*s,y-1,mix(brow,base,42));
        }
        dot(7,8,tint(base,10));dot(7,9,tint(base,16));
        dot(8,9,tint(base,-9));dot(8,10,tint(base,-22));
        dot(7,10,mix(base,0x803c2c,32));dot(7,11,tint(base,-9));
        if((id&1)==0)dot(9,10,tint(base,-10));
    }
    private void chin(){
        int beard=p.beard;
        boolean full=beard==BEARD||beard==GREY;
        if(beard!=CLEAN){
            for(int y=9;y<16;y++)for(int x=0;x<16;x++){
                int d=Math.min(x,15-x);
                int tip=beard==POINT?6:0;
                if(y>=11+d/2&&beard==STUBBLE)blend(x,y,hair,(x+2*y)%3==0?18:8);
                if((full&&y>=9+d)||(beard==POINT&&d<1&&y<13)||
                    (y>=14&&d>=tip&&beard!=STUBBLE&&beard!=MOUSTACHE)){
                    int c=hair;
                    if(beard==GREY&&((x+id)%4==0||d<=2))c=mix(hair,0xd8c8aa,32);
                    dot(x,y,tint(c,(x*3+y/3)%11-6));
                }
                if(y==11&&d>=5&&beard!=STUBBLE)dot(x,y,tint(hair,-9));
                if((full||beard==MOUSTACHE)&&(y==12&&d==4||y==11&&d==4&&id%2==1))
                    dot(x,y,hair);
            }
            if(full||beard==POINT)rect(32,0,16,16,tint(hair,-8));
        }
        int mouth=mix(base,0x581e1a,66);
        row(6,12,4,mouth);
        if(p.smile!=0){
            blend(5,12-p.smile,mouth,58);
            blend(10,p.smile<0?13:12,mouth,54);
        }
        if(beard==CLEAN){
            blend(7,13,0xbb6055,34);blend(8,13,0xb8654b,32);
            dot(8,14,tint(base,11));
        }
    }
    private void details(){
        switch(id){
            case 8,13 -> { // Old healed cuts, not the same side on both warriors.
                int side=id==8?1:-1;
                for(int y=3;y<11;y++){
                    int x=(id==8?9:6)+side*(y/3);
                    if(y!=7&&y!=8)blend(x,y,0xe2b08e,76);
                }
            }
            case 10 -> { // Eye patch aligns with the volume on this admiral.
                for(int i=0;i<16;i++)blend(i,9-(i/3),0x36251c,93);
                for(int y=6;y<10;y++)row(y==9?2:1,y,y==9?4:6,0x332820);
                row(2,6,4,0x54402e);
            }
            case 12 -> row(7,12,2,0x923e31);
            case 14 -> {row(0,3,16,0x53344b);row(0,4,16,0x613f58);row(7,4,2,0xd8c2a0);}
            case 15,27 -> {for(int v=0;v<3;v++)for(int x=0;x<16;x++)
                dot(x,v,tint(base,v==0?-5:7));}
            case 16 -> {dot(7,2,0xbaac94);dot(8,2,0xe8dfc8);}
            case 19 -> {row(3,4,3,0xb2a288);row(11,4,2,0xb2a288);}
            case 21 -> {dot(13,11,0x60331f);dot(12,10,tint(base,28));}
            case 23 -> {row(1,3,14,0x803124);row(0,2,16,0x9d4531);}
            case 24 -> {
                // A flushed cheek. Loose, dark auburn locks below the linen cap.
                blend(4,10,0xc66352,27);blend(13,10,0xbf5946,35);
                dot(1,4,hair);dot(1,5,tint(hair,13));dot(0,7,hair);
            }
            case 25 -> {row(2,5,4,0xa89b89);row(10,5,4,0x948775);dot(14,8,0x744930);}
            case 26 -> {
                for(int[] pt:new int[][]{{1,10},{3,9},{4,11},{5,10},{10,10},{12,9},{13,11},{14,10}})
                    blend(pt[0],pt[1],0x973c23,54);
            }
            case 28 -> {row(3,4,3,0xad9681);row(10,4,3,0xaa9580);}
            case 29 -> {dot(6,3,hair);dot(6,4,hair);dot(7,4,hair);}
            case 31 -> {blend(3,10,0xac4737,27);blend(12,10,0xad4736,27);}
            default -> {}
        }
        if(id==27){
            for(int[] pt:new int[][]{{2,4},{3,4},{4,3},{1,5},{11,10},{12,11},{13,10},{14,10}})
                blend(pt[0],pt[1],0x2f2826,47);
        }
    }
    private void tunic(){
        for(int y=0;y<32;y++)for(int x=0;x<32;x++){
            int d=(x*17+y*13)%7-3;
            int cloth=tint(0x957655,d);
            int leather=tint(0x493224,d);
            int trouser=tint(0x4c4439,d);
            for(int side=0;side<2;side++){
                int oy=32+side*64;
                int limb=y>=26?tint(base,(x%4==0&&y>28)?-9:1):y>=23?leather:cloth;
                if(y==25&&id==24&&side==0)limb=x%5==0?0xd69d62:0x923b2d;
                at(80-16*side+x,oy+y,limb);
                at(32*side+x,oy+y,y<24?trouser:y==24?0x755035:leather);
            }
            for(int x0=x;x0<48;x0+=32)at(32+x0,32+y,y>=18&&y<22?leather:cloth);
        }
        rect(46,40,4,4,tint(base,-12));
        rect(47,44,2,2,tint(base,-12));
    }
    BufferedImage draw(){
        head();eyes();chin();details();tunic();return skin;
    }
    public static void main(String[] args)throws Exception{
        if(args.length<1||args.length>2)throw new IllegalArgumentException("LineageArt <pack> [quartet]");
        Path out=Path.of(args[0]).resolve("assets/blockcrown/textures/entity");
        Files.createDirectories(out);
        int start=args.length==2?24:0,count=args.length==2?4:PEOPLE.length;
        for(int i=start;i<start+count;i++){
            var img=new LineageArt(i).draw();
            if(!ImageIO.write(img,"png",out.resolve("face_"+i+".png").toFile()))
                throw new java.io.IOException("PNG encoder unavailable");
        }
        System.out.println("LineageArt: "+count+" portraits at 128x128");
    }
}
