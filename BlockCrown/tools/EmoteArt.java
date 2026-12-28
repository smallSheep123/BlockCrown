import cn.blockcrown.client.VisagePaint;
import cn.blockcrown.sim.Visage;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Cut-paper silhouettes for the eight slots of the gesture wheel. JDK 17.
 * Usage: java EmoteArt <directory> [optional proof sheet.png]
 * No input art. Every head uses the same texels as the live character editor. */
public final class EmoteArt {
    private static final int SIZE=64, INK=0x261c1a, BUFF=0xe9ad54, LIGHT=0xffdf93;
    private static final int[] RED={0x582126,0x93382e,0xc95036,0xe77b4b};
    private static final int[] BLUE={0x133745,0x22556a,0x347d91,0x6daeb3};
    private static final int[] GOLD={0x71391d,0xae621f,0xd99630,0xf4c561};
    private static final int[] STEEL={0x364144,0x536365,0x84908e,0xd1d6c5};
    private static final int[] HIDE={0x3d2823,0x714128,0x995832,0xd79a5e};
    private static final String[] NAMES={"salute","rally","waving","clap","point","here","palm","crying"};
    private int[] art=new int[SIZE*SIZE];
    private final int[] cloth,skin,hair;
    private final int cx,top,code,pose,cut;

    private EmoteArt(int centre,int top,int preset,int pose,int[] dye){
        this.cx=centre;this.top=top;this.pose=pose;this.cloth=dye;
        code=Visage.preset(preset);
        cut=Visage.get(code,Visage.HAIR);
        int face=VisagePaint.skin(code),locks=VisagePaint.hair(code);
        skin=new int[]{mix(face,0x481d1b,60),mix(face,0x6e3022,32),
            mix(face,0xffcc93,12),mix(face,0xffedc3,37)};
        hair=new int[]{mix(locks,0x1a1217,55),mix(locks,0x1a1217,25),
            locks,mix(locks,0xf2c293,20)};
    }
    private static int mix(int a,int b,int weight){
        int c=0;
        for(int bit=0;bit<=16;bit+=8)
            c|=(((a>>bit&255)*(100-weight)+(b>>bit&255)*weight)/100)<<bit;
        return c;
    }
    private void dot(int x,int y,int c){
        if(x<0||x>=SIZE||y<0||y>=SIZE)throw new IllegalArgumentException("Outside wheel: "+x+","+y);
        art[y*SIZE+x]=0xff000000|c;
    }
    private void box(int x,int y,int w,int h,int c){
        for(int j=0;j<h;j++)for(int i=0;i<w;i++)dot(x+i,y+j,c);
    }
    private void stroke(int x,int y,int u,int v,int w,int c){
        int count=Math.max(1,Math.max(Math.abs(u-x),Math.abs(v-y)));
        for(int i=0;i<=count;i++){
            float f=(float)i/count;
            box(Math.round(x+(u-x)*f)-w/2,Math.round(y+(v-y)*f)-w/2,w,w,c);
        }
    }
    // Punch the silhouette of a whole sleeve or hand before adding its outline.
    // Fine seams stay inside the silhouette, leaving the outside easy to read.
    private void ink(Runnable paint){
        int[] layer=art;
        art=new int[SIZE*SIZE];
        paint.run();
        int[] work=art;
        art=layer;
        outline(work,false);
    }
    private void outline(int[] work,boolean gold){
        for(int at=0;at<work.length;at++){
            if(work[at]==0)continue;
            int x=at%SIZE,y=at/SIZE;
            if(x==0||x==63||y==0||y==63)throw new IllegalStateException("Contour clipped");
            int lit=gold?LIGHT:INK,shade=gold?0xb47d43:INK;
            dot(x,y-1,lit);dot(x-1,y,gold?0xe4b975:INK);dot(x+1,y,shade);dot(x,y+1,shade);
        }
        for(int i=0;i<art.length;i++)if(work[i]!=0)art[i]=work[i];
    }
    private void torso(){
        ink(()->{
            box(cx-13,34,26,25,cloth[0]);
            box(cx-12,36,22,17,cloth[1]);
            box(cx-9,37,17,16,cloth[2]);
            box(cx-9,38,5,15,cloth[3]);
            box(cx-4,39,2,13,cloth[1]);
            box(cx+5,39,2,14,cloth[1]);
            box(cx,41,1,13,cloth[3]);
            for(int s:new int[]{-1,1}){
                stroke(cx+9*s,37,cx,43,4,cloth[0]);
                stroke(cx+9*s,37,cx,43,2,BUFF);
                box(cx+s*9,45,1,7,cloth[0]);
            }
            // Linen collar and a narrow, buckled sword belt.
            box(cx-4,36,8,4,0xf0d7a5);
            box(cx-2,40,4,2,0xac7a4f);
            stroke(cx+10,38,cx-7,53,4,HIDE[0]);
            stroke(cx+10,38,cx-7,53,2,HIDE[2]);
            box(cx+2,43,3,3,BUFF);dot(cx+3,44,LIGHT);
            box(cx-13,53,26,6,HIDE[0]);
            box(cx-12,54,24,4,HIDE[1]);box(cx-12,54,22,1,HIDE[3]);
            for(int i=-9;i<=9;i+=3)dot(cx+i,56,INK);
            box(cx-4,53,8,6,0x895120);box(cx-3,53,7,5,BUFF);
            box(cx-2,54,5,3,HIDE[0]);box(cx,55,3,1,LIGHT);box(cx-3,53,5,1,LIGHT);
        });
    }
    private void shoulder(int side){
        int x=cx+side*14;
        ink(()->{
            box(x-5,38,11,7,STEEL[0]);box(x-4,36,9,3,STEEL[1]);
            box(x-4,38,9,5,STEEL[1]);box(x-4,38,5,4,STEEL[2]);
            box(x-3,37,6,1,STEEL[3]);box(x-4,38,2,2,STEEL[3]);
            box(x-5,43,11,1,BUFF);box(x-5,43,4,1,LIGHT);
            box(x+2,40,2,2,0xb47a32);dot(x+2,40,LIGHT);
        });
    }
    private void upper(int side,int ex,int ey){
        int x=cx+side*15;
        ink(()->{
            stroke(x,40,ex,ey,9,cloth[0]);stroke(x-1,39,ex-1,ey-1,7,cloth[1]);
            stroke(x-2,39,ex-2,ey-1,4,cloth[2]);stroke(x-3,39,ex-3,ey-2,2,cloth[3]);
        });
        shoulder(side);
    }
    private void rest(int side){
        int x=cx+16*side;
        upper(side,x,50);
        ink(()->{
            box(x-4,49,9,11,HIDE[0]);box(x-3,50,7,8,HIDE[1]);
            box(x-3,51,3,7,HIDE[2]);box(x-4,50,9,2,BUFF);
            box(x-4,50,4,1,LIGHT);box(x-3,56,7,1,HIDE[3]);
        });
    }
    // Lay narrow bands normal to the forearm so the red wool tie and gold
    // cuff keep the same thickness on diagonal and upright arms.
    private void arm(int x,int y,int u,int v){
        ink(()->{
            double length=Math.hypot(u-x,v-y),dx=(u-x)/length,dy=(v-y)/length;
            for(int j=Math.min(y,v)-6;j<=Math.max(y,v)+6;j++){
                for(int i=Math.min(x,u)-6;i<=Math.max(x,u)+6;i++){
                    double d=(i-x)*dx+(j-y)*dy,s=-(i-x)*dy+(j-y)*dx;
                    if(d< -2||d>length+1||Math.abs(s)>4.5)continue;
                    if(dy<dx)s=-s;
                    int tone=s< -3?3:s<0?2:s<3?1:0;
                    double end=length-d;
                    int c=end<1.5?(tone>1?LIGHT:BUFF):end<2.5?HIDE[0]:
                        end<5?(tone>1?0xf15439:0x9c2525):end<6?HIDE[0]:HIDE[tone];
                    dot(i,j,c);
                }
            }
        });
    }
    private void head(){
        int x=cx-16,t=top;
        int[] face=VisagePaint.paint(code,pose);
        ink(()->{
            box(x,t,32,32,skin[1]);
            for(int y=0;y<16;y++)for(int i=0;i<16;i++)
                box(x+i*2,t+2*y,2,2,face[(y+16)*VisagePaint.SIZE+16+i]);
            if(cut!=0){
                box(x+1,t-1,29,2,hair[1]);box(x+4,t-2,14,2,hair[2]);
                box(x+5,t-2,7,1,hair[3]);box(x+1,t+1,4,1,hair[3]);
                box(x+29,t+1,3,5,hair[1]);
                box(x+31,t+6,1,5,hair[0]);
            }
            if(cut==9||cut==10){
                box(x+17,t-4,8,4,hair[1]);box(x+18,t-5,5,4,hair[2]);
                box(x+17,t-2,8,1,BUFF);
            }
            if(cut==11||cut==14){
                braid(x-1,t+16);
                if(cut==11)braid(x+28,t+16);
            }
            if(cut==12||cut==13){
                for(int a:new int[]{x-1,x+28}){
                    box(a,t+11,5,22,hair[1]);box(a+1,t+11,3,24,hair[2]);
                    box(a+1,t+12,1,15,hair[3]);box(a+4,t+22,1,10,hair[0]);
                }
            }
            if(cut==6||cut==15)for(int i=0;i<4;i++){
                box(x+2+i*7,t-3,6,4,hair[2]);box(x+2+i*7,t-3,4,1,hair[3]);
            }
        });
    }
    private void braid(int x,int y){
        for(int k=0;k<6;k++){
            int a=x+(k%2==0?0:2);
            box(a,y+k*3,5,5,hair[0]);box(a,y+k*3,4,4,hair[2]);
            box(a,y+k*3,2,3,hair[3]);
        }
        box(x+2,y+17,4,5,hair[1]);box(x+1,y+17,6,2,0xb02f26);
        box(x+1,y+17,3,1,LIGHT);
    }

    private void hand(int x,int y,boolean mirror,String... rows){
        ink(()->{
            int w=rows[0].length();
            for(int j=0;j<rows.length;j++){
                if(rows[j].length()!=w)throw new IllegalArgumentException(rows[j]);
                for(int i=0;i<w;i++){
                    int n="#sob".indexOf(rows[j].charAt(i));
                    if(n>=0)dot(x+(mirror?w-i-1:i),y+j,skin[n]);
                }
            }
        });
    }
    private void ray(int x,int y,int u,int v){
        stroke(x,y,u,v,3,INK);stroke(x,y,u,v,2,LIGHT);
    }
    private void spark(int x,int y){
        box(x-1,y-3,3,7,INK);box(x-3,y-1,7,3,INK);
        box(x,y-3,1,7,LIGHT);box(x-3,y,7,1,LIGHT);box(x-1,y-1,3,3,LIGHT);
    }
    private void salute(){
        torso();rest(1);upper(-1,14,51);head();
        arm(14,50,31,43);
        hand(30,37,false,
            "..bbbbbo.......",
            ".boooosso......",
            "booooooobbbbb..",
            "boooooooooooos.",
            "oooooooooooooss",
            "oooooooooosssss",
            "oooooooosooooos",
            "sooooooossssss#",
            ".ssoooooooooos.",
            "..sssssssssss#.");
        // Ends of the red thread tied just below the saluting hand.
        stroke(25,48,23,53,2,0x8a1b22);stroke(27,47,28,51,2,0xe6422c);
        spark(55,21);box(52,13,2,2,LIGHT);
    }
    private void rally(){
        torso();upper(-1,10,48);upper(1,44,42);head();
        arm(10,48,10,35);
        // One hand cups the mouth. The other gives a high, forward order.
        hand(5,23,false,
            ".bbbb......",
            "boooos.....",
            "booooss....",
            "boooooss...",
            "booooooss..",
            "booooooos..",
            "boooooos...",
            "boooooobbb.",
            "booooooooos",
            "booooooooss",
            "soooooossss",
            "soooooss...",
            ".ssssss#...");
        arm(44,42,52,26);
        hand(47,10,false,
            ".........bbo..",
            "........booo..",
            ".......booosbb",
            "......booosboo",
            ".....booosboos",
            "....booosboos.",
            "...booooboos..",
            "..booooooos...",
            ".bbooobooss...",
            "boooooobooo...",
            "boooossbooss..",
            "booossssooss..",
            "booooooooss#..",
            "ooooooossso#..",
            "soooooosss#...",
            ".ssooosss#....",
            "..ssssss#.....");
        ray(41,22,44,18);ray(42,27,46,26);
        box(cx-10,top+2,20,2,0xad7132);box(cx-9,top+2,18,1,BUFF);
        box(cx-2,top+1,4,4,BUFF);box(cx-1,top+2,2,2,0xb63122);
    }
    private void waving(){
        torso();rest(-1);upper(1,53,42);head();arm(53,42,54,27);
        hand(47,10,false,
            "......bbo.....",
            "......boo.....",
            "...bboboobbo..",
            "...boobooboo..",
            "...boobooboo..",
            "...boobooboobo",
            "...booooooooso",
            "...booooooooso",
            "bb.booooooooso",
            "bobbooooooooss",
            "boooooooooooss",
            "soooooooooooss",
            ".soooooooooss.",
            "..sooooooooss.",
            "...sooooooss..",
            "....sooooss...",
            "....sssssss...");
        ink(()->{
            box(45,7,2,2,LIGHT);box(46,5,3,2,LIGHT);box(49,4,4,2,LIGHT);
            box(53,4,4,2,LIGHT);box(57,5,3,2,LIGHT);
        });
    }
    private void clapping(){
        torso();upper(-1,14,51);upper(1,50,51);head();
        arm(14,51,25,45);arm(50,51,39,46);
        hand(34,33,false,
            ".....bbbo.",
            "....boooo.",
            "...boooos.",
            "...boooos.",
            "..booooos.",
            "..boooosbb",
            ".boooosboo",
            "boooooooos",
            "boooooooss",
            "booooooss.",
            "sooooooss.",
            "soooooss..",
            ".sooooss..",
            "..ssssss..");
        hand(22,33,false,
            "..........bbbo.",
            ".........boooo.",
            "........boooosb",
            ".......boooosoo",
            "...b..booooooos",
            "..bobbooooooos.",
            "..booooooooos..",
            ".booooooooos...",
            "booooooooos....",
            "ooooooooss.....",
            "sooooooss......",
            ".sooooss.......",
            "..sssss........");
        ray(24,34,20,31);ray(21,38,16,38);
        ray(45,32,49,29);ray(46,37,51,37);
    }
    private void pointing(){
        torso();rest(-1);upper(1,38,44);head();
        arm(33,43,46,42);
        hand(45,36,false,
            "...bbbbbbbbbbbbb",
            "..booooooooooooo",
            ".booooooooooooos",
            "booooooossssssss",
            "boooooooss......",
            "booooooooo......",
            "boooooooss......",
            "boooooooos......",
            "sooooooos#......",
            "sooooosss.......",
            ".ssssss#........");
        ray(51,30,54,26);ray(56,31,59,30);
    }
    private void here(){
        torso();rest(-1);upper(1,46,50);head();
        arm(46,50,52,34);
        hand(45,19,false,
            "..bbbbbbbb....",
            ".boooooooob...",
            ".boossssoooo..",
            ".sos...soooos.",
            ".......soooos.",
            ".......soooos.",
            "...bbbbooooos.",
            "..boooooooooss",
            "..boooooooosss",
            "bbbooooooososs",
            "booooooooosss#",
            "soooooooossos#",
            ".sooooooosss#.",
            "..sooooosss#..",
            "...sooooss#...",
            "...sssssss....");
        // A hooked return stroke reads at wheel scale even with the wrist hidden.
        ink(()->{
            stroke(59,15,59,12,3,BUFF);stroke(59,12,54,7,3,BUFF);
            stroke(54,7,49,7,3,LIGHT);stroke(49,7,44,12,3,LIGHT);
            box(43,7,2,8,LIGHT);box(43,13,8,2,LIGHT);
        });
    }
    private void palm(){
        torso();rest(1);upper(-1,14,51);head();
        arm(14,51,22,29);
        hand(17,12,false,
            "..........bbbbboo...",
            "........boooooooo...",
            "......boooooosssbbb.",
            ".....booooosooooooos",
            "....boooooooooooooss",
            "...boooooooooossssso",
            "..boooooooossoooooos",
            "..booooooooooooooss.",
            ".boooooooooooooss...",
            ".boooooooooooooss...",
            "boooooooooooooss....",
            "booooooooooooss..bb.",
            "boooooooooooossbooo.",
            "booooooooooooooooos.",
            "soooooooooooooooss..",
            "ssoooooooooosss.....",
            ".sooooooooss........",
            "..sssssss#..........");
        ray(50,13,52,7);ray(55,17,59,12);
    }
    private void crying(){
        torso();upper(-1,13,51);upper(1,51,51);head();
        String[] fists={
            "...bbbbbbo.",
            "..booooooos",
            ".boooooooos",
            "booooooooos",
            "booooossoss",
            "boooosbooo#",
            "boooossoos#",
            "booooooss#.",
            "sooooooss..",
            ".sssssss#.."};
        for(int side:new int[]{-1,1}){
            int x=cx+side*17;
            arm(cx+side*19,51,x,36);
            hand(x-5,27,side>0,fists);
            int tear=cx+side*9;
            box(tear-2,top+18,4,12,0x29758c);
            box(tear-2,top+18,3,11,0x6bcbf1);
            box(tear-2,top+19,1,7,0xc8f6ff);
            box(tear-1,top+30,3,2,0x84dfff);
            box(tear-1,top+34,2,3,0x7bd9f9);dot(tear-1,top+34,0xe3ffff);
        }
    }
    private BufferedImage finish(){
        int[] work=art;
        art=new int[SIZE*SIZE];
        outline(work,true);
        var icon=new BufferedImage(SIZE,SIZE,BufferedImage.TYPE_INT_ARGB);
        icon.setRGB(0,0,SIZE,SIZE,art,0,SIZE);
        return icon;
    }
    private static BufferedImage icon(int n){
        EmoteArt a;
        switch(n){
            case 0 -> {a=new EmoteArt(32,6,0,VisagePaint.REST,RED);a.salute();}
            case 1 -> {a=new EmoteArt(24,6,12,VisagePaint.SPEAK,GOLD);a.rally();}
            case 2 -> {a=new EmoteArt(26,6,1,VisagePaint.GRIN,BLUE);a.waving();}
            case 3 -> {a=new EmoteArt(32,5,4,VisagePaint.GRIN,GOLD);a.clapping();}
            case 4 -> {a=new EmoteArt(24,8,9,VisagePaint.FIGHT,BLUE);a.pointing();}
            case 5 -> {a=new EmoteArt(24,7,24,VisagePaint.GRIN,RED);a.here();}
            case 6 -> {a=new EmoteArt(32,8,20,VisagePaint.HURT,GOLD);a.palm();}
            case 7 -> {a=new EmoteArt(32,6,3,VisagePaint.SAD,BLUE);a.crying();}
            default -> throw new IllegalArgumentException();
        }
        BufferedImage icon=a.finish();
        // Keep the four central skin texels of the 16x16 face clear. The raised
        // hand in the facepalm is deliberately in front of the bridge.
        if(n!=6){
            int bridge=0xff000000|VisagePaint.skin(a.code);
            for(int y=a.top+14;y<a.top+20;y++)for(int x=a.cx-4;x<a.cx+4;x++)
                if(icon.getRGB(x,y)!=bridge)throw new IllegalStateException(NAMES[n]+" eye separation");
        }
        return icon;
    }
    private static void proof(BufferedImage[] icons,Path path)throws IOException{
        var page=new BufferedImage(1152,768,BufferedImage.TYPE_INT_RGB);
        var brush=page.createGraphics();
        brush.setColor(new java.awt.Color(0x302f31));brush.fillRect(0,0,page.getWidth(),page.getHeight());
        for(int i=0;i<icons.length;i++){
            int x=288*(i%4),y=384*(i/4);
            brush.drawImage(icons[i],x+16,y+16,256,256,null);
            for(int s:new int[]{64,40,32,24}){
                int a=s==64?30:s==40?112:s==32?178:235;
                brush.drawImage(icons[i],x+a,y+320-s/2,s,s,null);
            }
        }
        brush.dispose();
        ImageIO.write(page,"png",path.toFile());
    }
    public static void main(String[] args)throws IOException{
        if(args.length<1||args.length>2)throw new IllegalArgumentException("EmoteArt <folder> [proof.png]");
        ImageIO.setUseCache(false);
        Path out=Files.createDirectories(Path.of(args[0]));
        BufferedImage[] icons=new BufferedImage[NAMES.length];
        for(int i=0;i<NAMES.length;i++){
            icons[i]=icon(i);
            if(!ImageIO.write(icons[i],"png",out.resolve(NAMES[i]+".png").toFile()))
                throw new IOException("No PNG encoder");
        }
        if(args.length>1)proof(icons,Path.of(args[1]));
        System.out.println("Wrote "+icons.length+" gesture icons to "+out);
    }
}
