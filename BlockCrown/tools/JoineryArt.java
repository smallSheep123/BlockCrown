import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/**
 * Standalone pixel painting for the timber pack. No input images, fonts, or
 * model files. Pass the pack root, not its assets subdirectory.
 */
public final class JoineryArt {
    private record Wood(String name, int seed, int bark, int heart, int face, int end) {}
    private static final Wood
        OAK   = new Wood("oak",      71, 0x69533a,0xb28b5e,0xa78153,0xbd9968),
        FIR   = new Wood("spruce",   37, 0x493329,0x946846,0x865d40,0xa17752),
        BLACK = new Wood("dark_oak", 17, 0x392822,0x6a4533,0x57392b,0x835737),
        ASH   = new Wood("birch",   127, 0xc6bca9,0xc6b598,0xc4ae89,0xdac5a0),
        TEAK  = new Wood("jungle",  139, 0x615237,0xad7458,0x9c6749,0xb7825b),
        RED   = new Wood("acacia",  191, 0x635d53,0xb56942,0xae5933,0xc77b4d),
        ROSE  = new Wood("cherry",  173, 0x493137,0xd29893,0xe0b6a6,0xd39986);
    private static final int DARK=0x261c1a, SHADE=0x3b2921, CHAR=0x29262a,
        IRON=0x49444a, EDGE=0x797476, BRONZE=0x895435, COPPER=0xb37a45,
        OCHRE=0xd49c55, GOLD=0xf2c982, ROPE=0xb39160, TWINE=0xd9bd86;
    private static final double TURN=2*Math.PI;
    private final Path folder;
    private final Set<String> made=new HashSet<>();
    private JoineryArt(Path pack) throws IOException {
        folder=pack.resolve("assets/minecraft/textures/block");
        Files.createDirectories(folder);
    }

    private static final class Tile {
        final int h;
        final int[] colors;
        Tile(){this(32);}
        Tile(int h){this.h=h;colors=new int[h*32];java.util.Arrays.fill(colors,-1);}
        int get(int x,int y){return x<0||x>=32||y<0||y>=h?-1:colors[x+32*y];}
        void p(int x,int y,int rgb){
            if(x>=0&&x<32&&y>=0&&y<h)colors[x+32*y]=rgb;
        }
        void box(int l,int t,int r,int b,int rgb){
            for(int y=t;y<=b;y++)for(int x=l;x<=r;x++)p(x,y,rgb);
        }
        void shade(int x,int y,double a){p(x,y,tone(get(x,y),a));}
        void line(int x,int y,int a,int b,int c){
            int dx=Math.abs(a-x),sx=x<a?1:-1,dy=-Math.abs(b-y),sy=y<b?1:-1,err=dx+dy;
            while(true){
                p(x,y,c);
                if(x==a&&y==b)break;
                int e=2*err;
                if(e>=dy){err+=dy;x+=sx;}
                if(e<=dx){err+=dx;y+=sy;}
            }
        }
        void rim(int l,int t,int r,int b,int sun,int dark){
            box(l,t,r,t,sun);box(l,t,l,b-1,sun);
            box(l+1,b,r,b,dark);box(r,t+1,r,b,dark);
        }
        void stamp(int x,int y,int[] ink,String... rows){
            for(int j=0;j<rows.length;j++)for(int i=0;i<rows[j].length();i++){
                char n=rows[j].charAt(i);
                if(n>='0'&&n<='9')p(x+i,y+j,ink[n-'0']);
            }
        }
    }
    private void save(String name,Tile tile) throws IOException {save(name,tile,0);}
    private void save(String name,Tile tile,int start) throws IOException {
        if(!made.add(name))throw new IllegalStateException(name);
        BufferedImage out=new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<32;y++)for(int x=0;x<32;x++){
            int c=tile.get(x,y+start);
            // Thin faces of vanilla doors and hatches sample a six-pixel
            // strip of the front. Never punch a window through those edges.
            boolean opening=(name.endsWith("_door_top")||name.endsWith("_trapdoor"))
                && x>=6&&x<=25&&y>=6&&y<=25;
            if(c<0&&!name.equals("ladder")&&!opening&&!name.startsWith("scaffolding_"))
                throw new IllegalStateException("Unpainted "+name+" "+x+","+y);
            out.setRGB(x,y,c<0?0:0xff000000|c);
        }
        if(!ImageIO.write(out,"png",folder.resolve(name+".png").toFile()))throw new IOException(name);
    }
    private static int clamp(double n){return (int)Math.max(0,Math.min(255,Math.round(n)));}
    private static int tone(int rgb,double n){
        if(rgb<0)return -1;
        return clamp((rgb>>16)+n*1.13)<<16|clamp(((rgb>>8)&255)+n)<<8|clamp((rgb&255)+n*.74);
    }
    private static int mix(int a,int b,double f){
        return clamp((a>>16)*(1-f)+(b>>16)*f)<<16|
            clamp(((a>>8)&255)*(1-f)+((b>>8)&255)*f)<<8|clamp((a&255)*(1-f)+(b&255)*f);
    }
    private static int hash(int seed,int x,int y){
        int n=x*0x27d4eb2d+y*0x52dce729+seed*0x1b873593;
        n=(n^(n>>>15))*0x85ebca6b;
        n=(n^(n>>>13))*0xc2b2ae35;
        return (n^(n>>>16))&0x7fffffff;
    }
    private static double n(int seed,int x,int y){return (hash(seed,x,y)&1023)/511.5-1;}
    private static double lattice(int seed,int u,int v,int nx,int ny){
        return n(seed,Math.floorMod(u,nx),Math.floorMod(v,ny));
    }
    private static double noise(int seed,double u,double v,int nx,int ny){
        double x=u*nx/32,y=v*ny/32;
        int i=(int)Math.floor(x),j=(int)Math.floor(y);
        double a=x-i,b=y-j;
        a=a*a*(3-2*a);b=b*b*(3-2*b);
        return (lattice(seed,i,j,nx,ny)*(1-a)+lattice(seed,i+1,j,nx,ny)*a)*(1-b)
            +(lattice(seed,i,j+1,nx,ny)*(1-a)+lattice(seed,i+1,j+1,nx,ny)*a)*b;
    }
    private static double delta(double d){return d-32*Math.rint(d/32);}
    private static double quant(double value){return 3*Math.rint(value/3);}
    private static double bend(int s,double u,double v){
        return .62*Math.sin(TURN*v/32+s+Math.sin(TURN*u/32))+.48*noise(s,u,v,4,3);
    }
    // u crosses the fibres. v runs the length of the tree. Both wrap at 32
    // so long yardarms and quarter-sawn posts have no added end seams.
    private static int cut(int base,int s,int u,int v,boolean plank){
        double dx=delta(u-((s&3)*8+3.6)),dy=delta(v-(s*13+11)%32);
        double r=Math.sqrt(dx*dx+dy*dy*.23);
        double a=u+bend(s,u,v)*(plank?.61:1.13)+1.15*dx*Math.exp(-r*r/6);
        double striation=noise(s+3,a,v,22,4);
        double value=noise(s,a,v,6,2)*8+striation*12+noise(s+1,a,v,30,13)*4;
        int q=hash(s+41,u,0);
        // Sparse flakes run with the grain and wrap over adjacent blocks.
        if(((v+q)&31)<3+(q>>5&7))value+=(q&256)==0?8:-8;
        value+=n(s+11,u,v)*3.4;
        if(striation<-.58)value-=5;
        if(r<.94)value-=23;
        else if(r<1.52)value-=10;
        else if(r<2.1)value+=7;
        else if(r<2.67)value-=6;
        return tone(base,quant(value));
    }
    private static Tile boards(Wood w){
        Tile t=new Tile();
        int[] tint={2,-3,5,-2};
        for(int y=0;y<32;y++)for(int x=0;x<32;x++){
            int k=y/8,p=y%8;
            int c=cut(w.face,w.seed+9,y,x,true);
            double light=tint[k]+(p==0?7:p==7?-16:p==6?-2:0);
            // A softened butt joint only on alternating courses. The grooves
            // line up with the 1/2 and 1/4 height slices used by slab and stair UVs.
            int joint=(x+5+k*9+w.seed)%32;
            if((k&1)==0){
                if(joint==0)light-=12;
                else if(joint==1)light+=4;
                if(joint==30&&p==2)light-=11;
            }
            t.p(x,y,tone(c,light));
        }
        return t;
    }
    private static Tile bark(Wood w,boolean peeled){
        Tile t=new Tile();int s=w.seed;
        for(int x=0;x<32;x++)for(int y=0;y<32;y++){
            if(peeled){t.p(x,y,cut(w.heart,s,x,y,false));continue;}
            double u=x+1.37*bend(s,x,y);
            double chip=noise(s+3,u,y,17,5),plate=noise(s+16,u,y,9,3);
            double lift=noise(s+3,u-.8,y,17,5)-chip;
            double tone=plate*16+chip*11+lift*8+noise(s+6,u,y,29,11)*7+n(s+12,x,y)*3;
            if(chip<-.38&&plate<.36)tone-=10;
            if(chip>.38&&plate>-.3)tone+=5;
            if(w==ASH||w==ROSE){
                double peel=noise(s+14,x,y+.38*noise(s,x,y,4,4),5,25);
                tone=tone*.41+peel*14;
                if(peel<-.48)tone-=w==ASH?23:9;
                if(peel<-.67)tone-=w==ASH?38:11;
            }
            t.p(x,y,tone(w.bark,quant(tone)));
        }
        if(!peeled&&(w==ASH||w==ROSE)){
            int ink=w==ASH?0x564b43:0x301e29;
            for(int[] q:new int[][]{{3,5,5},{23,10,6},{16,17,4},{9,24,5},{27,29,3}}){
                int x=q[0],y=q[1],r=x+q[2];
                t.box(x,y,r,y,ink);
                if(y%3!=0)t.box(x+1+y%2,y-1,r-1,y-1,tone(ink,16));
                if(y==10||y==24)t.box(x-2,y+1,x+1,y+1,tone(ink,27));
                for(int i=x;i<=r;i++)t.shade(i,y+1,11);
            }
        }
        return t;
    }
    private static Tile cap(Wood w,boolean peeled){
        Tile t=new Tile();int s=w.seed;
        int cx=14+s%4,cy=14+(s/3)%4;
        for(int y=0;y<32;y++)for(int x=0;x<32;x++){
            double a=(x-cx)*.98,b=(y-cy)*1.03,d=Math.hypot(a,b);
            double r=.58*d+.42*Math.max(Math.abs(a),Math.abs(b));
            r+=noise(s,x,y,4,4)*.53+.30*Math.sin(3*Math.atan2(b,a)+s);
            double f=r/2.72+.12*Math.sin(r*.76+s);
            double ring=f-Math.floor(f);
            double v=noise(s+3,x,y,5,5)*6+n(s,x,y)*3+(ring<.25?-14:ring<.55?6:0);
            if(r<1.5)v-=19;
            if(r>11.8)v+=6;
            int k=Math.min(Math.min(x,31-x),Math.min(y,31-y));
            boolean edge=!peeled&&(k<=1||k==2&&noise(s+1,x,y,8,8)>-.12);
            if(!peeled&&k==3)v+=5;
            else if(peeled&&k==0)v-=5;
            t.p(x,y,edge?tone(w.bark,quant(4+n(s+5,x,y)*12)):
                tone(w.end,quant(v)));
        }
        // Thin drying checks break the annual rings, never the bark.
        int gap=peeled?1:3;
        for(int i=gap;i<=10;i++){
            t.shade(9+i/3,i,-32+i);
            if(i<8)t.shade(31-i,22-i/2,-30+i);
        }
        return t;
    }
    private void timber(Wood w)throws IOException{
        save(w.name+"_planks",boards(w));
        for(boolean peeled:new boolean[]{false,true}){
            String base=(peeled?"stripped_":"")+w.name+"_log";
            save(base,bark(w,peeled));save(base+"_top",cap(w,peeled));
        }
    }
    // Joinery details. Give the stiles continuous vertical grain, and cut
    // horizontal rails into them. Hex heads on the hinges are the only bright nails.
    private static void beam(Tile t,Wood w,int l,int y,int r,int b,boolean upright,int shift){
        for(int j=y;j<=b;j++)for(int i=l;i<=r;i++){
            int edge=i==l||j==y?10:i==r||j==b?-14:0;
            int c=cut(w.face,w.seed,(upright?i:j)&31,(upright?j:i)&31,false);
            t.p(i,j,tone(c,shift+edge));
        }
    }
    private static void pin(Tile t,int x,int y,boolean brass){
        t.box(x,y,x+1,y+1,CHAR);
        t.p(x,y,brass?GOLD:0xa6a091);t.p(x+1,y,brass?COPPER:EDGE);
        t.p(x,y+1,brass?BRONZE:IRON);
    }
    private static void stile(Tile t,Wood w,int size){
        beam(t,w,0,0,size-1,t.h-1,true,1);
        beam(t,w,32-size,0,31,t.h-1,true,1);
        beam(t,w,size,0,31-size,size-1,false,1);
        beam(t,w,size,t.h-size,31-size,t.h-1,false,1);
    }
    private static void staves(Tile t,Wood w,int count,int dim){
        for(int y=0;y<t.h;y++)for(int x=0;x<32;x++){
            int i=x*count/32;
            double a=dim+Math.round(5*n(w.seed,i,1));
            if(x>0&&(x-1)*count/32!=i)a+=10;
            if((x+1)*count/32!=i)a-=18;
            t.p(x,y,tone(cut(w.face,2+w.seed,x,y%32,false),a));
        }
    }
    private static void panel(Tile t,Wood w,int l,int top,int r,int b){
        t.rim(l,top,r,b,tone(w.face,17),tone(w.face,-24));
        t.rim(l+1,top+1,r-1,b-1,tone(w.face,-30),tone(w.face,9));
        for(int y=top+2;y<=b-2;y++)for(int x=l+2;x<=r-2;x++)
            t.p(x,y,tone(cut(w.face,w.seed+7,x,y&31,false),x==l+2||y==top+2?-21:-6));
    }
    private static void strap(Tile t,int y,int length,boolean warm){
        int metal=warm?BRONZE:IRON;
        for(int x=0;x<length;x++){
            int width=x<4?2:x<length-5?1:x==length-3?2:0;
            t.box(x,y-width,x,y+width,metal);
            if(width>0)t.p(x,y-width,warm?COPPER:EDGE);
            t.p(x,y+width+1,CHAR);
        }
        t.box(0,y-3,2,y+3,CHAR);t.box(1,y-2,1,y+2,EDGE);
        pin(t,5,y-1,true);pin(t,length-4,y-1,true);
    }
    private static void ring(Tile t,int x,int y){
        t.stamp(x,y,new int[]{DARK,CHAR,BRONZE,COPPER,GOLD,OCHRE},
            "..010..",".01520.","..242..",".34532.","4500023","420.023","5300022",".35222.","..200..");
    }
    private static void punchedWindow(Tile t,Wood w,boolean diagonal){
        // Do not cut the x=0..5 or y=0..5 strips sampled on the thin door edge.
        for(int y=5;y<=28;y++)for(int x=5;x<=26;x++){
            double r=Math.hypot(x-15.5,Math.min(y-16,0));
            double inside=Math.min(26-y,9.7-r);
            if(inside< -1.8)continue;
            if(inside<-.7)t.p(x,y,tone(w.face,18));
            else if(inside<.55)t.p(x,y,SHADE);
            else{
                boolean mullion=diagonal?(x+y)%8==0||Math.floorMod(x-y,8)==0:
                    x==15||x==16||y==16||y==17;
                if(!mullion)t.p(x,y,-1);
                else t.p(x,y,diagonal?BRONZE:x==15||y==16?tone(w.face,7):tone(w.face,-18));
            }
        }
        if(!diagonal)pin(t,15,16,true);
    }
    private static void compass(Tile t,int x,int y){
        t.stamp(x-5,y-5,new int[]{SHADE,BRONZE,COPPER,OCHRE,GOLD},
            ".....3.....","....142....","....142....","...11420...",
            ".111343220.","44443422111",".333212110.","...02110...",
            "....210....","....210....",".....0.....");
    }
    private void door(Wood w)throws IOException{
        Tile t=new Tile(64);
        staves(t,w,5,-2);
        stile(t,w,5);
        if(w==OAK||w==ASH){
            punchedWindow(t,w,w==ASH);
            beam(t,w,5,28,26,34,false,2);
            panel(t,w,5,35,15,58);panel(t,w,16,35,26,58);
        }else if(w==BLACK){
            panel(t,w,5,5,26,30);panel(t,w,5,35,26,58);
            for(int i=0;i<11;i++){
                int d=5-Math.abs(i-5);
                t.p(10+i,14-d,BRONZE);t.p(10+i,20+d,BRONZE);
            }
            compass(t,15,17);
            for(int k:new int[]{9,21})for(int j:new int[]{39,53})pin(t,k,j,true);
            beam(t,w,5,31,26,34,false,3);
        }else{
            beam(t,w,0,28,31,33,false,-2);
            strap(t,31,17,false);
        }
        strap(t,6,w==FIR?24:11,w!=FIR);
        strap(t,56,w==FIR?24:11,w!=FIR);
        ring(t,21,29);
        save(w.name+"_door_top",t);save(w.name+"_door_bottom",t,32);

        Tile lid=new Tile();staves(lid,w,5,-1);stile(lid,w,4);
        if(w==OAK||w==ASH){
            for(int k:new int[]{6,17})for(int j:new int[]{6,17}){
                lid.rim(k-1,j-1,k+9,j+9,SHADE,tone(w.face,14));
                lid.box(k,j,k+8,j+8,-1);
            }
            if(w==ASH){
                for(int y=6;y<26;y++)for(int x=6;x<26;x++)
                    if(lid.get(x,y)<0&&((x+y)%6==0||Math.floorMod(x-y,6)==0))lid.p(x,y,BRONZE);
            }
        }else if(w==BLACK){
            panel(lid,w,4,4,27,27);
            compass(lid,16,16);
        }else{
            for(int j:new int[]{5,24}){
                lid.box(0,j-1,31,j+2,IRON);lid.box(0,j-1,31,j-1,EDGE);
                lid.box(0,j+2,31,j+2,CHAR);
                pin(lid,6,j,true);pin(lid,24,j,true);
            }
        }
        if(w!=FIR)for(int y:new int[]{1,29})for(int x:new int[]{1,29})pin(lid,x,y,w==BLACK);
        save(w.name+"_trapdoor",lid);
    }

    private void lashing(Tile t,int x,int y){
        t.box(x,y,x+3,y+3,SHADE);
        for(int k=0;k<4;k++){
            t.p(x+k,y+(k==3?1:0),k==0?ROPE:TWINE);
            t.p(x+k,y+(k==3?3:2),k==0?BRONZE:ROPE);
        }
    }
    private void climbing()throws IOException{
        Tile r=new Tile();
        for(int x:new int[]{4,24}){
            beam(r,FIR,x,0,x+3,31,true,1);
            for(int i=x;i<=x+3;i++){
                r.p(i,0,r.get(i,1));r.p(i,31,r.get(i,30));
            }
        }
        for(int y:new int[]{4,15,25}){
            r.box(3,y-1,28,y+2,DARK);
            beam(r,OAK,3,y-1,28,y+1,false,2);
            for(int x:new int[]{4,24})lashing(r,x,y-1);
        }
        save("ladder",r);
        Tile side=new Tile();
        for(int x:new int[]{0,28})beam(side,OAK,x,0,x+3,31,true,5);
        for(int y:new int[]{0,4})beam(side,OAK,4,y,27,y+3,false,y==0?6:-14);
        for(int x:new int[]{0,28})for(int y:new int[]{1,25})lashing(side,x,y);
        save("scaffolding_side",side);
        for(boolean upper:new boolean[]{true,false}){
            Tile t=new Tile();stile(t,OAK,4);
            for(int y=5;y<28;y+=6)beam(t,FIR,4,y,27,y+1,false,1);
            for(int x=5;x<28;x+=6)beam(t,OAK,x,4,x+2,27,true,6);
            for(int x:new int[]{0,28})for(int y:new int[]{0,28})lashing(t,x,y);
            if(!upper)for(int y=0;y<32;y++)for(int x=0;x<32;x++)t.shade(x,y,-12);
            save("scaffolding_"+(upper?"top":"bottom"),t);
        }
    }
    private static void head(Tile t,boolean open,int yShift){
        // Squared cooper's head. The model is a full cube even with the lid raised;
        // paint the shadowed inner staves rather than punching holes in the solid face.
        staves(t,FIR,6,yShift);
        for(int y=0;y<32;y++)for(int x=0;x<32;x++){
            int a=Math.min(x,31-x),b=Math.min(y,31-y);
            int d=Math.min(Math.min(a,b),(int)Math.floor((a+b-2)*.71));
            if(d<=0)t.p(x,y,d<0?CHAR:IRON);
            else if(d==1)t.p(x,y,(x+y)%5==0?BRONZE:tone(FIR.end,6));
            else if(d==2)t.p(x,y,tone(FIR.end,-6));
            else if(d==3)t.p(x,y,SHADE);
            else if(open){
                int dim=d==4?50:d==5?62:70;
                t.p(x,y,mix(t.get(x,y),0x150f13,dim/72.));
            }else if(d==4)t.shade(x,y,-15);
        }
    }
    private void cargo()throws IOException{
        Tile staves=new Tile();staves(staves,FIR,7,6);
        for(int y:new int[]{4,24}){
            staves.box(0,y-1,31,y+3,IRON);
            staves.box(0,y-1,31,y-1,EDGE);staves.box(0,y+3,31,y+3,CHAR);
            for(int x=0;x<32;x++){
                int v=(int)Math.rint(7*Math.cos(TURN*(x+4)/32));
                staves.shade(x,y,v+4);staves.shade(x,y+1,v);staves.shade(x,y+2,v-6);
                staves.shade(x,y+4,-10);
            }
            staves.box(5,y-1,5,y+2,CHAR);staves.box(6,y-1,6,y+2,EDGE);
            pin(staves,8,y,true);pin(staves,25,y,false);
        }
        staves.stamp(13,13,new int[]{SHADE,BRONZE,OCHRE},
            "0..0..0","00.0.00",".00000.",".2.0.2.","...0...",".00000.",".22222.");
        save("barrel_side",staves);
        Tile lid=new Tile(),bowl=new Tile(),foot=new Tile();
        head(lid,false,4);head(bowl,true,-2);head(foot,false,-9);
        lid.stamp(18,7,new int[]{DARK,BRONZE,COPPER,GOLD},
            ".0000.","031120","022120","011220","022110",".0000.");
        save("barrel_top",lid);save("barrel_bottom",foot);save("barrel_top_open",bowl);
        Tile crate=boards(FIR);
        for(int x:new int[]{0,28}){
            beam(crate,BLACK,x,0,x+3,31,true,7);
            pin(crate,x+1,3,false);pin(crate,x+1,27,false);
        }
        save("composter_side",crate);
        Tile rim=boards(FIR);stile(rim,FIR,4);
        Tile floor=new Tile();staves(floor,BLACK,5,-4);
        for(int i=4;i<8;i++)for(int k=i;k<32-i;k++){
            int a=(i-8)*4;
            floor.shade(i,k,a);floor.shade(31-i,k,a);
            if(k!=i&&k!=31-i){floor.shade(k,i,a);floor.shade(k,31-i,a);}
        }
        save("composter_top",rim);save("composter_bottom",floor);
    }

    // The five trades share a trestle. Lay out tools at pixel scale so the
    // block remains legible in a dim room or under a harbour awning.
    private static final int STEEL=0x6f7272, POLISH=0xa7aba7, BLADE=0xd4d5c3,
        WINE=0x812f29, REDDLE=0xb75138, PARCHMENT=0xd6b97e;
    private static final int[] TOOL={DARK,CHAR,IRON,STEEL,POLISH,BLADE,BRONZE,COPPER,OCHRE,GOLD};
    private static Tile trestle(Wood w){
        Tile t=new Tile();staves(t,w,6,-26);
        for(int x:new int[]{0,27})beam(t,w,x,5,x+4,31,true,-4);
        beam(t,w,0,0,31,5,false,5);
        beam(t,w,5,26,26,29,false,-3);
        for(int x:new int[]{1,28})pin(t,x,2,false);
        for(int x=5;x<27;x++)t.shade(x,6,-19);
        return t;
    }
    private static void hammer(Tile t,int x,int y,boolean iron){
        t.box(x+4,y+3,x+7,y+17,DARK);
        t.box(x+4,y+3,x+5,y+16,COPPER);t.box(x+4,y+5,x+4,y+15,OCHRE);
        t.box(x+5,y+3,x+5,y+16,BRONZE);
        t.box(x+4,y+14,x+6,y+14,iron?STEEL:TWINE);
        t.box(x+4,y+16,x+6,y+16,iron?IRON:ROPE);
        if(iron)t.stamp(x,y,TOOL,".111..11....","14543333211.","134433332231",
            "133322222221","12221111111.",".0000000....");
        else t.stamp(x,y,TOOL,".000000000.","09887787860","08776777860",
            "08776777860","07776776760",".666666666.","..00000000.");
    }
    private static void squareHole(Tile t,int x,int y){
        t.box(x,y,x+2,y+2,CHAR);
        t.box(x,y+2,x+2,y+2,EDGE);t.p(x+2,y+1,STEEL);
    }
    private void carpenter()throws IOException{
        Tile top=boards(FIR);stile(top,OAK,5);
        top.rim(4,4,27,27,SHADE,OCHRE);
        for(int k:new int[]{12,19}){
            top.box(5,k,26,k,SHADE);top.box(k,5,k,26,SHADE);
            top.box(k+1,5,k+1,26,0xae7b4b);top.box(5,k+1,26,k+1,0xae7b4b);
        }
        for(int y:new int[]{1,28})for(int x:new int[]{1,28})squareHole(top,x,y);
        for(int k=5;k<27;k+=2)top.box(k,28,k,28+(k%6==1?1:0),SHADE);
        save("crafting_table_top",top);
        Tile front=trestle(OAK);
        hammer(front,6,7,false);
        front.stamp(19,7,TOOL,".00000.","0877770","0860070","0860070","0860070",
            "0766670","0334430","0233340","..23350",".233340","..23350",".233340","..23350",
            ".233340","..23350",".233340","..02350","...000.");
        save("crafting_table_front",front);
        Tile side=trestle(OAK);
        for(int x:new int[]{8,15,21}){
            int width=x==8?4:x==15?2:3;
            side.box(x-1,8,x+width,23,CHAR);
            side.box(x,7,x+width-1,14,x==15?BRONZE:0x804728);
            side.box(x,8,x,13,x==15?GOLD:OCHRE);
            side.box(x,13,x+width-1,13,COPPER);
            side.box(x,15,x+width-1,21,STEEL);
            side.box(x,15,x,20,POLISH);
            side.box(x,21,x+width-1,21,BLADE);
        }
        beam(side,FIR,5,11,26,13,false,-2);
        save("crafting_table_side",side);
    }
    private static void ironApron(Tile t){
        for(int y=0;y<6;y++)for(int x=0;x<32;x++){
            int c=y==0?POLISH:y==5?CHAR:y==4?IRON:STEEL;
            t.p(x,y,tone(c,quant(n(881,x/2,y)*6+noise(811,x,y,7,5)*7)));
        }
        for(int x:new int[]{2,27})pin(t,x,2,false);
        for(int x:new int[]{0,27}){
            t.box(x,27,x+4,31,IRON);t.rim(x,27,x+4,31,STEEL,CHAR);
        }
    }
    private void smith()throws IOException{
        Tile t=new Tile();
        for(int y=0;y<32;y++)for(int x=0;x<32;x++){
            double wear=10*noise(112,x,y,5,5)+5*n(116,x,y)+6*noise(94,x,y,15,7);
            int d=Math.min(Math.min(x,31-x),Math.min(y,31-y));
            t.p(x,y,tone(d==0?IRON:d==1?STEEL:d==3?0x414143:STEEL,quant(wear)));
        }
        t.rim(1,1,30,30,POLISH,CHAR);t.rim(4,4,27,27,0x949792,IRON);
        for(int x:new int[]{2,28})for(int y:new int[]{2,28})pin(t,x,y,false);
        t.box(7,7,11,11,CHAR);t.rim(6,6,12,12,IRON,POLISH);
        squareHole(t,21,8);
        for(int x:new int[]{9,15,20}){
            int y=16+hash(x,7,1)%6;
            t.line(x,y,x+3,y-2,0x555758);t.line(x+1,y+1,x+3,y,0x878987);
        }
        save("smithing_table_top",t);
        Tile front=trestle(BLACK);ironApron(front);
        hammer(front,5,7,true);
        front.stamp(17,7,TOOL,".11....11.",".31....31.",".32....32.",".431..131.",
            "..431131..","...4321...","...4921...","..13331...",".132.431..",".132.431..",
            ".132.431..","132...431.","132...431.","132...431.","132...431.","132...431.",
            "121...121.","01.....01.");
        save("smithing_table_front",front);
        Tile side=trestle(BLACK);ironApron(side);
        side.stamp(6,9,TOOL,"...1111111111111111.","..145544444444444431",
            ".1333333333333333321","..123322222222222221","...1222322222222221.",
            "....11123222221111..",".......1322221......",".......1322221......",
            "......143222221.....","....1443333333221...","...144332222222221..","...111111111111111..");
        side.box(9,22,23,22,BRONZE);side.box(11,23,21,23,COPPER);
        save("smithing_table_side",side);
        Tile base=boards(BLACK);stile(base,BLACK,5);
        for(int x:new int[]{0,27})for(int y:new int[]{0,27}){
            base.box(x,y,x+4,y+4,IRON);base.rim(x,y,x+4,y+4,STEEL,CHAR);
        }
        save("smithing_table_bottom",base);
    }
    private static void arrow(Tile t,int x,int y,boolean red){
        t.box(x,y+4,x+1,y+15,SHADE);t.box(x-1,y+4,x-1,y+15,OCHRE);
        t.stamp(x-3,y,TOOL,"...1...","..141..",".14431.",".15431.","1433321",".12121.","..67...","..86...");
        t.stamp(x-3,y+11,new int[]{DARK,red?WINE:ROPE,red?REDDLE:TWINE,red?0xe78552:0xf0dfbf},
            "..3.1..",".32.11.",".22.11.","322.111","22..011","2...0.1","...0...");
    }
    private void fletcher()throws IOException{
        Tile top=boards(ASH);stile(top,FIR,4);
        beam(top,OAK,6,5,11,26,true,8);
        for(int i=6;i<=24;i+=2)top.box(i%6==0?7:9,i,10,i,SHADE);
        top.box(16,6,19,25,ROPE);
        arrow(top,18,7,true);
        for(int y:new int[]{7,23})pin(top,24,y,true);
        save("fletching_table_top",top);
        Tile front=trestle(ASH);
        for(int x:new int[]{8,16,24})arrow(front,x,7,x!=16);
        beam(front,FIR,5,15,26,17,false,4);
        save("fletching_table_front",front);
        Tile side=trestle(ASH);
        for(int y=6;y<26;y++)for(int x=6;x<26;x++){
            double d=Math.hypot(x-15.5,y-15.5);
            if(d>10.1)continue;
            int c=d>9.1?SHADE:d>7.3?REDDLE:d>5.4?TWINE:d>3.4?WINE:d>1.9?PARCHMENT:REDDLE;
            side.p(x,y,tone(c,quant(n(831,x,y)*6+.6*(30-x-y))));
        }
        save("fletching_table_side",side);
    }
    private void weaver()throws IOException{
        Tile front=trestle(OAK);
        for(int x=6;x<26;x++){
            int c=x%2==0?TWINE:BRONZE;
            front.box(x,6,x,24,c);
            for(int y=18;y<24;y++)front.p(x,y,((x+y)&1)==0?y>20?ROPE:REDDLE:y>20?TWINE:WINE);
        }
        for(int y:new int[]{6,23})beam(front,FIR,3,y,28,y+2,false,3);
        front.stamp(9,14,new int[]{SHADE,BRONZE,COPPER,GOLD},
            "..333333333...","3111111222221.","..111111111.0.","....0000000...");
        save("loom_front",front);
        Tile side=trestle(OAK);
        for(int i=0;i<8;i++){
            int x=16+(int)Math.round(7*Math.cos(TURN*i/8)),y=16+(int)Math.round(7*Math.sin(TURN*i/8));
            side.line(16,16,x,y,ROPE);side.line(16,17,x,y+1,BRONZE);
        }
        for(int y=7;y<26;y++)for(int x=7;x<26;x++){
            double r=Math.hypot(x-16,y-16);
            if(r<2.5||r>6.7&&r<9)side.p(x,y,r<7.3||r>8.3?BRONZE:OCHRE);
        }
        pin(side,15,15,true);pin(side,20,20,false);
        save("loom_side",side);
        Tile top=boards(FIR);stile(top,OAK,5);
        for(int x=6;x<26;x++){
            top.box(x,6,x,25,x%2==0?TWINE:BRONZE);
            for(int y:new int[]{10,19})top.p(x,y,x%2==0?BRONZE:OCHRE);
        }
        beam(top,OAK,4,13,27,16,false,5);
        save("loom_top",top);
        Tile base=boards(OAK);stile(base,FIR,4);
        save("loom_bottom",base);
    }
    private void cartographer()throws IOException{
        Tile top=boards(BLACK);
        // Inked coastline on a half-rolled parchment. A narrow cast shadow on
        // the right and bottom keeps the edge readable even without shaders.
        top.box(5,6,28,27,DARK);
        for(int y=5;y<=26;y++)for(int x=4;x<=27;x++){
            double coast=13+(y-17)*.53+noise(138,x,y,4,7)*4;
            int base=y<=7||y>=24||x<7||x>24?PARCHMENT:
                x<coast?0x59898a:x<coast+1.2?0x766349:PARCHMENT;
            top.p(x,y,tone(base,quant(n(59,x,y)*6+noise(58,x,y,7,6)*8)));
        }
        top.stamp(14,8,new int[]{SHADE,BRONZE,ROPE,0xede0a7},
            "......0....","..0..030...","..30.2210..",".021021110.","01110..1110");
        top.stamp(10,17,new int[]{SHADE,PARCHMENT,TWINE},
            ".21....","110....",".00....","....2..","...21..","....0..");
        top.line(14,16,21,20,BRONZE);top.line(21,20,23,17,BRONZE);
        top.stamp(21,15,new int[]{WINE,REDDLE},"1.0",".1.","0.0");
        top.stamp(6,6,new int[]{WINE,COPPER,GOLD},"..1..",".020.","22220",".010.","..0..");
        for(int y:new int[]{4,24}){
            top.box(3,y,28,y+3,BRONZE);top.box(3,y,28,y+1,PARCHMENT);
            top.box(4,y,27,y,0xf3d69e);top.box(4,y+2,27,y+2,ROPE);
            top.p(3,y+1,SHADE);
        }
        save("cartography_table_top",top);
        Tile drawers=trestle(BLACK);
        for(int y:new int[]{6,16}){
            panel(drawers,FIR,5,y,26,y+9);
            drawers.box(12,y+3,19,y+5,BRONZE);
            drawers.box(13,y+4,18,y+4,GOLD);
            drawers.box(13,y+5,18,y+5,DARK);
        }
        save("cartography_table_side1",drawers);
        Tile rack=trestle(BLACK);
        for(int x:new int[]{6,11,16,21}){
            int y=x==16?7:x==6?9:11;
            rack.box(x,y,x+3,25,ROPE);rack.box(x+1,y,x+2,25,PARCHMENT);
            rack.box(x,y+1,x+3,y+1,TWINE);rack.box(x+1,y,x+2,y,SHADE);
            rack.box(x,y+5,x+3,y+6,x==16?WINE:BRONZE);
            rack.p(x+1,y+5,x==16?REDDLE:COPPER);
        }
        beam(rack,FIR,5,19,26,24,false,0);
        save("cartography_table_side2",rack);
        Tile rose=trestle(BLACK);
        for(int y=7;y<26;y++)for(int x=7;x<26;x++){
            double d=Math.hypot(x-16,y-16);
            if(d<8.7)rose.p(x,y,d>7.6?COPPER:d>6.9?BRONZE:0x324341);
        }
        compass(rose,16,16);
        save("cartography_table_side3",rose);
    }

    private void draw()throws IOException{
        for(Wood w:new Wood[]{OAK,FIR,BLACK,ASH,TEAK,RED,ROSE})timber(w);
        for(Wood w:new Wood[]{OAK,FIR,BLACK,ASH})door(w);
        climbing();cargo();
        carpenter();smith();fletcher();weaver();cartographer();
        System.out.println("Joinery: "+made.size()+" original 32x32 tiles at "+folder);
    }
    public static void main(String[] args)throws IOException{
        if(args.length!=1)throw new IllegalArgumentException("Pass the pack root");
        new JoineryArt(Path.of(args[0])).draw();
    }
}
