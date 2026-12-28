import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Original masonry for the optional 32 px campaign pack.
 * Run with JDK 17: java tools/MasonArt.java <directory containing assets>
 * All pigments, joints and reliefs are drawn here. No input art or game jar.
 */
public final class MasonArt {
    private final Path minecraft;
    private int files,states;
    private MasonArt(Path root){minecraft=root.resolve("assets/minecraft");}

    public static void main(String[] args) throws IOException {
        if(args.length!=1)throw new IllegalArgumentException("Expected a resource pack root");
        MasonArt workshop=new MasonArt(Path.of(args[0]));
        workshop.walls();
        workshop.roofs();
        workshop.quarry();
        workshop.pottery();
        workshop.carvings();
        workshop.forge();
        System.out.println("MasonArt: "+workshop.files+" original 32x32 tiles, "+workshop.states+" full-block state lists");
    }

    private static final int N=32;
    private interface Pixel {int at(int x,int y);}
    private static BufferedImage paint(Pixel pigment){
        var canvas=new BufferedImage(N,N,BufferedImage.TYPE_INT_RGB);
        for(int y=0;y<N;y++)for(int x=0;x<N;x++)canvas.setRGB(x,y,pigment.at(x,y));
        return canvas;
    }
    private static int get(BufferedImage canvas,int x,int y){return canvas.getRGB(x&31,y&31)&0xffffff;}
    private static void put(BufferedImage canvas,int x,int y,int rgb){canvas.setRGB(x&31,y&31,rgb);}
    private void save(String name,BufferedImage canvas) throws IOException {
        Path file=minecraft.resolve("textures/block/"+name+".png");
        Files.createDirectories(file.getParent());
        if(!ImageIO.write(canvas,"png",file.toFile()))throw new IOException("No PNG writer");
        files++;
    }
    private void json(String name,String text) throws IOException {
        Path file=minecraft.resolve(name+".json");
        Files.createDirectories(file.getParent());
        Files.writeString(file,text+"\n",StandardCharsets.UTF_8);
    }
    // Only these five plain cubes change their model selection. The first entry
    // keeps the normal model, including its use as the inventory and break icon.
    // No x/y rotations or UV locks: every bed stays horizontal. Stairs, slabs,
    // posts and walls continue to use their ordinary models and the first tile.
    private void variants(String name,List<BufferedImage> pieces) throws IOException {
        var entries=new ArrayList<String>();
        for(int i=0;i<pieces.size();i++){
            String path=i==0?name:"blockcrown_art/"+name+"_"+i;
            save(path,pieces.get(i));
            String ref="minecraft:block/"+path;
            if(i!=0){
                // Cut ends have no bedding. Leave the vanilla lower and upper
                // sandstone texture bindings intact on every additional cube.
                String cube="sandstone".equals(name)?
                    "{\"parent\":\"minecraft:block/cube_bottom_top\",\"textures\":{"+
                    "\"side\":\""+ref+"\",\"bottom\":\"minecraft:block/sandstone_bottom\","+
                    "\"top\":\"minecraft:block/sandstone_top\"}}":
                    "{\"parent\":\"minecraft:block/cube_all\",\"textures\":{\"all\":\""+ref+"\"}}";
                json("models/block/"+path,cube);
            }
            entries.add("    {\"model\":\""+ref+"\"}");
        }
        states++;
        json("blockstates/"+name,"{\"variants\":{\"\": [\n"+String.join(",\n",entries)+"\n]}}");
    }

    private static int clamp(int n){return Math.min(255,Math.max(0,n));}
    private static int rgb(int r,int g,int b){return clamp(r)<<16|clamp(g)<<8|clamp(b);}
    private static int shift(int c,int r,int g,int b){return rgb((c>>16&255)+r,(c>>8&255)+g,(c&255)+b);}
    private static int light(int c,int d){return shift(c,d+d/8,d,d-d/6);}
    private static int mix(int a,int b,double w){
        double v=1-w;
        return rgb((int)Math.round((a>>16&255)*v+(b>>16&255)*w),
                   (int)Math.round((a>>8&255)*v+(b>>8&255)*w),
                   (int)Math.round((a&255)*v+(b&255)*w));
    }
    private static int hash(int seed,int x,int y){
        int i=seed*0x1c69b3f7+x*0x7feb352d+y*0x846ca68b;
        i=(i^(i>>>16))*0x7feb352d;
        i=(i^(i>>>15))*0x846ca68b;
        return (i^(i>>>16))&0x7fffffff;
    }
    private static double node(int seed,int x,int y,int sx,int sy){
        int h=hash(seed,Math.floorMod(x,sx),Math.floorMod(y,sy));
        return ((h>>>7)&65535)/32767.5-1;
    }
    // Tiled triangular planes with alternating diagonals. A few shared flat
    // brush values keep a face readable when the renderer builds the mip chain.
    private static double field(int seed,double x,double y,int sx,int sy){
        double u=x*sx/N,v=y*sy/N;
        int i=(int)Math.floor(u),j=(int)Math.floor(v);
        double a=u-i,b=v-j;
        double p=node(seed,i,j,sx,sy),q=node(seed,i+1,j,sx,sy);
        double r=node(seed,i,j+1,sx,sy),s=node(seed,i+1,j+1,sx,sy);
        if((hash(seed,Math.floorMod(i,sx),Math.floorMod(j,sy))&1)!=0){
            double tmp=p;p=q;q=tmp;tmp=r;r=s;s=tmp;a=1-a;
        }
        return a+b<=1?p*(1-a-b)+q*a+r*b:s*(a+b-1)+r*(1-a)+q*(1-b);
    }
    private static int steps(double value,int unit){return unit*(int)Math.round(value/unit);}
    private static int wash(int base,int seed,int x,int y,double rough){
        double broad=field(seed,x,y,3,4),warm=field(seed+3,x,y,4,3);
        double cut=field(seed+1,x,y,7,10),tooth=field(seed+2,x,y,16,17);
        int d=steps((broad*11+cut*7+tooth*4)*rough,4);
        int tint=steps(warm*rough*6,3);
        int c=shift(light(base,d),tint,0,-tint);
        int flake=hash(seed+19,x,y)%113;
        if(flake<2)c=light(c,(int)(12*rough));
        if(flake==2)c=light(c,(int)(-15*rough));
        return c;
    }
    private static void stroke(BufferedImage im,int x,int y,int d){
        put(im,x,y,light(get(im,x,y),d));
    }
    private static void fault(BufferedImage im,int... points){
        for(int i=0;i<points.length;i+=2){
            int x=points[i],y=points[i+1];
            stroke(im,x+1,y,i%6==0?14:7);
            stroke(im,x,y,-(i%8==0?23:34));
        }
    }

    /* Each array gives the start of the bed followed by the heads of the
       stones in that bed. The last stone wraps around to the first one.
       The course heights meet at either side of every variant. */
    private static final int[][][] BOND={
        {{0,5,20},{10,11,28},{21,5,22}},
        {{0,10,26},{10,4,18},{21,5,14,24}},
        {{0,6,16,27},{10,3,22},{21,9,26}},
        {{0,4,19},{10,7,26},{21,3,19}},
        {{0,3,23},{10,10,19,28},{21,6,24}},
        {{0,6,26},{10,6,26},{21,11,22}},
        {{0,9,22},{10,4,16,26},{21,8,21}},
        {{0,6,23},{10,4,18},{21,10,27}}
    };
    private static final int[][][] RUBBLE={
        {{0,0,10,23},{8,5,15,26},{16,0,10,19},{24,4,13,27}},
        {{0,4,17,24},{8,0,10,20,28},{16,6,17,25},{24,3,11,21}},
        {{0,2,10,19,26},{8,6,15,23,30},{16,4,15,26},{24,0,8,21}},
        {{0,5,18,29},{8,3,14,24},{16,7,18,28},{24,3,14,24}},
        {{0,0,9,18,26},{8,4,15,29},{16,1,12,21},{24,6,17,25}},
        {{0,8,18,27},{8,3,12,22},{16,6,16,25},{24,0,11,23}}
    };
    // Long headers in the northern fortresses. Keep every seam at y=0/10/21
    // across random neighbors. The yard bricks split at y=0/8/16/24, also
    // matching the half-height of the stair used along the lip of the roof.
    private static final int[][][] NORTH={
        BOND[3],
        {{0,9,25},{10,4,18},{21,11,27}},
        {{0,6,23},{10,11,27},{21,4,21}},
        {{0,10,28},{10,6,15,23},{21,9,26}}
    };
    private static final int[][][] ADOBE={
        {{0,0,11,22},{8,6,16,27},{16,2,13,23},{24,8,18,29}},
        {{0,5,18},{8,9,23},{16,3,13,28},{24,8,21}},
        {{0,8,23},{8,3,17,28},{16,10,22},{24,5,16,27}},
        {{0,3,12,26},{8,8,20},{16,4,17},{24,10,24}}
    };
    private record Stone(int start,int bed,int w,int h,int seed,int tone) {}
    private static final int[] LIMESTONE={0xaca28e,0xa19b8e,0xb0a894,0xa6a093,0xa89987,0xb0aa9e,0x9a958f,0xb7ab98};
    private static final int[] FLINT={0x8e8270,0x958b7d,0x9b9386,0x807a71,0x91877b,0xa49a86,0x927f6c,0x8b847a};
    private static final int[] SHALE={0x636573,0x545b65,0x656670,0x545862,0x6a6c75,0x605e67,0x53565b};
    private static final int[] CLAY={0xb38a68,0xaa8060,0x9c7553,0x987257,0xa97955,0x9b7761,0xad8867};
    private static final int[] SEA={0x73988c,0x81a69b,0x88aca5,0x75978e,0x799e94,0x6e978e};
    private static final int[] CHALK={0xdfd6c4,0xe1d8c7,0xede6da,0xe8e0d0,0xe9e1d3,0xe6dfd1};

    private static BufferedImage bond(int[][] plan,int seed,int[] pigment,int lime,boolean rubble,int moss){
        Stone[][] stones=new Stone[N][N];
        for(int row=0;row<plan.length;row++){
            int[] run=plan[row];
            int bed=run[0],h=(row+1<plan.length?plan[row+1][0]:N)-bed;
            for(int i=1;i<run.length;i++){
                int x=run[i],end=i+1<run.length?run[i+1]:run[1]+N,w=end-x;
                int id=hash(seed,row,i),tone=pigment[hash(id,45,7)%pigment.length];
                // A block border often runs through a stone. Keep these faces
                // close in value to the stone in any adjoining random variant.
                if(end>N){
                    int common=pigment[(row*3+1)%pigment.length];
                    tone=mix(tone,common,rubble?.55:.78);
                    if(!rubble)id=hash(704,row,9);
                }
                Stone block=new Stone(x,bed,w,h,id,tone);
                for(int u=x;u<end;u++)for(int v=bed;v<bed+h;v++)stones[v][u&31]=block;
            }
        }
        // A through-stone interrupts two courses in one of the eight bonds.
        if(plan==BOND[5]){
            Stone tie=new Stone(6,0,20,21,seed+4,pigment[3]);
            for(int y=0;y<21;y++)for(int x=6;x<26;x++)stones[y][x]=tie;
        }
        return paint((x,y)->{
            int jitter=rubble?steps(1.35*field(seed+5,y,x,6,2),1):0;
            // Step isolated beds by a pixel, leaving the ends aligned at both sides.
            if(pigment==LIMESTONE&&y>=6&&y<=25){
                int stop=hash(seed,y<16?1:2,53);
                if(x>=5+stop%9&&x<20+(stop>>4)%8)jitter=(stop>>9)%3-1;
            }
            int v=(y+jitter)&31;
            int u=(x+(rubble?steps(field(seed+12,x,y,3,5)*1.25,1):0))&31;
            Stone stone=stones[v][u];
            int s=stone.seed,dx=(u-stone.start)&31,dy=v-stone.bed;
            int rx=stone.w-1-dx,ry=stone.h-1-dy;
            // Localized spalls on the arrises. Only the beds get a continuous
            // one-pixel line of mortar. Broken heads fade into the facing.
            int tooth=hash(s,dx,0);
            boolean notch=tooth%19==0||(dx>2&&(tooth%29==1||hash(s,dx-1,0)%29==1));
            int upper=notch?1:0;
            int left=(hash(s,0,dy)%10==0||rubble&&dy==1)?1:0;
            int side=Math.min(dx-1-left,rx),top=dy-1-upper;
            int corner=side+Math.min(top,ry);
            int bevel=rubble?1+(hash(s,dx*2/stone.w,dy*2/stone.h)&1):0;
            boolean gap=dy==0||top<0||dx==0||side<0||corner<bevel;
            int c;
            if(gap){
                int d=dy==0?-6:dx==0?-2:corner<0?3:6;
                c=wash(lime,seed+80,x,y,.71);
                c=light(c,d);
                if(rubble&&corner<0&&hash(s,dx,dy)%5==0)c=light(c,11);
            }else{
                c=wash(stone.tone,s,x,y,rubble?1.06:.93);
                double a=(double)dx/stone.w,b=(double)dy/stone.h;
                int plane=hash(s,7,8);
                if((plane&1)==0)a=1-a;
                // A picked face with a raised crown, an oblique hewn plane,
                // occasional paired tool marks and a warm sharp edge above.
                boolean worn=!rubble&&(pigment==LIMESTONE||pigment==SHALE||pigment==CLAY);
                int d=(a+b<.67?6:a+b>1.44?-7:0)+(b>.70?-5:b<.3?4:0);
                if(rubble)d+=side==1&&top>1?-3:side>1&&ry>=2?5:0;
                if(top==0&&ry>0)d+=worn?14+(tooth%4)*2:18+(tooth%4)*3;
                else if(top==1&&tooth%5<2)d+=7;
                if(dx<=left+1)d+=6;
                if(rx==0)d-=worn?8:11;
                if(ry==0)d-=(worn?9:14)+tooth%6;
                if(corner==bevel)d+=ry<2?-8:8;
                if(!rubble&&top==1&&notch)d-=9;
                if(!rubble&&ry>0&&rx<=2&&top>1&&top<=3&&(plane&4)==0)d-=8;
                if(top>1&&ry>0&&side>=1){
                    int snag=hash(s,99,0)%Math.max(1,stone.w-5)+2;
                    int scar=(hash(s,42,1)%Math.max(1,stone.h-5))+3;
                    if(dx>=snag&&dx<=snag+1)d+=dy==scar?-13:dy==scar+1?9:0;
                    if(plane%4==2&&dy==3&&dx%3==2)d-=9;
                    if(plane%7==1&&dy>=3&&dy<=5&&dx+dy>=7&&dx+dy<=13)
                        d+=(dx+dy)%3==0?6:(dx+dy)%3==1?-8:0;
                    if(stone.h>15&&dy>6&&dy<16&&Math.abs(2*dx-dy-4)<2)d-=8;
                }
                c=light(c,d);
            }
            if(moss>0){
                double wet=field(seed+3,x,y,3,4)+.41*field(seed+74,x,y,9,7);
                double limit=(moss==2?.3:.79)+(gap?-.14:ry==0||top==0?.03:.22);
                if(wet>limit){
                    int leaf=hash(seed+5,x,y)%3;
                    c=mix(c,leaf==0?0x959054:leaf==1?0x6f7748:0x505b3a,gap?.58:.46);
                }
            }
            return c;
        });
    }
    private static BufferedImage split(BufferedImage im){
        fault(im,16,1,16,2,17,3,17,4,16,5,15,6,15,7,14,8,14,9,
            13,10,13,11,14,12,14,13,15,14,14,15);
        fault(im,17,5,18,6,19,6,20,7,21,7,22,8,23,8);
        fault(im,3,18,4,19,4,20,5,21,5,22,4,23,3,24,3,25,2,26);
        return im;
    }
    private void walls() throws IOException {
        var ashlar=new ArrayList<BufferedImage>();
        var rubble=new ArrayList<BufferedImage>();
        for(int i=0;i<BOND.length;i++)
            ashlar.add(bond(BOND[i],83+17*i,LIMESTONE,0x968e81,false,i==2||i==5?1:0));
        for(int i=0;i<RUBBLE.length;i++)
            rubble.add(bond(RUBBLE[i],253+19*i,FLINT,0x625e53,true,i%2));
        variants("stone_bricks",ashlar);
        variants("cobblestone",rubble);
        save("cracked_stone_bricks",split(bond(BOND[1],53,LIMESTONE,0x938a7e,false,1)));
        save("mossy_stone_bricks",bond(BOND[6],343,LIMESTONE,0x696b5a,false,2));
        save("mossy_cobblestone",bond(RUBBLE[4],414,FLINT,0x595849,true,2));
        var north=new ArrayList<BufferedImage>();
        var clay=new ArrayList<BufferedImage>();
        for(int i=0;i<NORTH.length;i++)
            north.add(bond(NORTH[i],813+i*41,SHALE,0x4b4f55,false,0));
        for(int i=0;i<ADOBE.length;i++)
            clay.add(bond(ADOBE[i],67+i*29,CLAY,0x86634b,false,0));
        variants("deepslate_bricks",north);
        variants("mud_bricks",clay);
        save("cracked_deepslate_bricks",split(bond(BOND[4],785,SHALE,0x45484e,false,0)));
        save("cobbled_deepslate",bond(RUBBLE[4],313,SHALE,0x363940,true,0));
        save("prismarine_bricks",bond(BOND[4],551,SEA,0x537a72,false,0));
        save("quartz_bricks",bond(BOND[3],961,CHALK,0xbcb7a8,false,0));
    }

    /* The riser and tread on a stair both sample the same face. Set the lip
       pitch to eight so the half-block cut goes through an overlap, not a tile. */
    private static BufferedImage shingles(int seed,int[] kiln,boolean slate){
        return paint((x,y)->{
            int row=y/8,v=y%8;
            int count=slate?4:3;
            int u=(x+(row%2)*(slate?4:5))&31;
            int unit=u*count/32;
            int x0=(unit*32+count-1)/count,x1=((unit+1)*32+count-1)/count;
            int i=u-x0,j=x1-u-1,edge=Math.min(i,j);
            int stamp=hash(seed,row,unit);
            int base=kiln[stamp%kiln.length];
            int c=wash(base,stamp,x,y,.66);
            int nick=hash(stamp,i,4)%19==0?1:0;
            int cut=slate?Math.max(0,(stamp%3==0?1:2)-edge):edge==0?1:0;
            int lip=7-v-cut-nick;
            int d=0;
            if(lip<0)d=-24;
            else if(lip==0)d=-34;
            else if(i==0)d=-25;
            else if(lip==1)d=15;
            else if(v==0)d=-13;
            else if(v==1)d=-6;
            else d=4;
            if(i>0&&lip>0){
                if(slate){
                    if(i==1)d+=8;
                    if(j==0)d-=11;
                    if((stamp&3)==0&&v==3&&i>2&&j>0)d+=7;
                    if((stamp&4)==0&&i-v>=1)d-=5;
                }else{
                    // Fired clay, slightly cupped with a polished roll.
                    if(i==1||i==2)d+=15;
                    if(j==0||j==1)d-=11;
                    if(i==3)d-=9;
                    if((i==4||i==5)&&v>1)d-=5;
                    if(j==2&&lip==1)d+=9;
                }
            }
            return light(c,d);
        });
    }
    private static BufferedImage copper(int stage,boolean seam){
        int seed=725+stage;
        int rust=new int[]{0xb26340,0xa86b4b,0x886e50,0x597c6e}[stage];
        int bloom=new int[]{0xd28c61,0x7c8871,0x548675,0x49978a}[stage];
        return paint((x,y)->{
            int n=seam?16:32;
            int u=(x+(y/n)*8)%n,v=y%n;
            int joint=Math.min(Math.min(u,v),Math.min(n-1-u,n-1-v));
            double weather=field(29,x,y,4,4)*.75+field(9,x,y,9,9)*.33;
            double coverage=switch(stage){
                case 0->.12;case 1->.3;case 2->.66;default->.9;
            };
            double w=Math.max(0,Math.min(1,coverage+steps(weather*5,1)*.11));
            int c=wash(mix(rust,bloom,w),seed+hash(seed,x/n,y/n),x,y,.72);
            int d=0;
            if(v==0)d=-31;
            else if(v==1)d=23;
            else if(v==n-1)d=8;
            else if(u==0)d=-27;
            else if(u==1)d=19;
            else if(u==n-1)d=-9;
            else if(joint>1){
                if(u+v<11)d+=6;
                if(u+v>n+6)d-=7;
                if(u==3&&v==3)d=22;
                if(u==3&&v==4)d=-14;
                if(stage>0&&v<7&&u>2&&u<6)c=mix(c,bloom,.22);
            }
            return light(c,d);
        });
    }
    private void roofs() throws IOException {
        int[] slate={0x565e68,0x485765,0x505962,0x4a505a,0x586470,0x414b59};
        save("bricks",shingles(79,new int[]{0xb15a3b,0x9e4931,0xac5435,0xa15b40,0xbc6240,0x99482f},false));
        save("deepslate_tiles",shingles(984,slate,true));
        save("cracked_deepslate_tiles",split(shingles(327,slate,true)));
        save("dark_prismarine",shingles(91,new int[]{0x355856,0x385954,0x335252,0x43605d,0x305052},true));
        String[] oxidation={"","exposed_","weathered_","oxidized_"};
        for(int i=0;i<oxidation.length;i++){
            save(oxidation[i]+"cut_copper",copper(i,true));
            save(i==0?"copper_block":oxidation[i]+"copper",copper(i,false));
        }
    }

    private static BufferedImage bedrock(int seed,int tone,int flint,double rain,boolean sediment){
        return paint((x,y)->{
            double warp=field(seed,x,y,4,4);
            double v=y+warp*(sediment?1.5:1.9);
            double planes=field(seed+6,x,v,sediment?3:7,sediment?9:8);
            double vein=field(seed+28,x,v,sediment?4:9,sediment?11:10);
            int c=wash(tone,seed+77,x,y,rain*.54);
            int d=steps((planes*10+warp*3+vein*6)*rain,5);
            if(planes>.38)c=mix(c,flint,.36);
            if(vein<-.43)c=mix(c,flint,.25);
            if(rain>=1&&!sediment){
                if(planes<-.26)d-=5;
                if(planes>.48)d+=5;
                if(planes>-.24&&planes<-.14&&warp<0)d+=8;
                if(vein>.46&&warp>.14)d-=8;
            }
            if(sediment&&Math.abs(vein)<.10&&planes<-.3)d-=6;
            return light(c,d);
        });
    }
    private static BufferedImage face(int seed,int tone,int trim,double grain){
        return paint((x,y)->{
            int c=wash(tone,seed,x,y,grain*.8);
            int u=Math.min(x,31-x),v=Math.min(y,31-y);
            int side=u<v?x:y,edge=Math.min(u,v);
            int d=(side<16?1:-1)*(edge==0?trim:edge==1?trim/3:0);
            if(edge>=2&&edge<=4&&hash(seed,x,y)%9==0)d-=trim/3;
            if(edge==0&&hash(seed,x,y)%8==0)d/=3;
            return light(c,d);
        });
    }
    private void rockPair(String name,int seed,int tone,int vein,int dressed) throws IOException {
        var raw=bedrock(seed,tone,vein,1.03,false);
        // Small felsic and dark mineral inclusions follow the grain.
        for(int i=0;i<25;i++){
            int x=hash(seed,i,31)%32,y=hash(seed,i,39)%32;
            int d=i%3==1?14:-12;
            stroke(raw,x,y,d);stroke(raw,x+1,y,d*2/3);
            if(i%4==0)stroke(raw,x+1,y-1,d*2/3);
        }
        save(name,raw);
        save("polished_"+name,face(seed+19,dressed,name.equals("andesite")?11:8,.75));
    }
    // The pale sedimentary face also makes up two kingdoms' curtain walls.
    // Shallow split beds remain readable there without a dark line on cliffs.
    // Each pair of rows shares the same pale ends on all four layouts.
    private static final int[][][] DESERT={
        {{28},{12}},{{6,24},{16}},{{13},{3,21}},{{8,26},{18,30}}
    };
    private static BufferedImage sandstoneBeds(int form){
        var sand=bedrock(334+form*73,0xcfb382,0xdec798,.88,true);
        return paint((x,y)->{
            int u=N,v=y&15;
            for(int joint:DESERT[form][y/16])u=Math.min(u,(x-joint)&31);
            int d=v==0?-15:v==1?13:v==15?-5:0;
            int broken=hash(71+form,1,y)%12==0?1:0;
            if(v>0&&v<15)d+=u==broken?-13:u==broken+1?9:u==31?-4:0;
            if(v==2&&(u+3)%10<2)d+=6;
            if(v>4&&v<10&&u+v==16+form*3)d-=8;
            return light(get(sand,x,y),d);
        });
    }
    private void quarry() throws IOException {
        save("stone",bedrock(43,0x898780,0x797c7c,1,false));
        save("tuff",bedrock(194,0x777970,0x787365,1.13,false));
        save("deepslate",bedrock(17,0x565961,0x4c515b,1.12,true));
        save("deepslate_top",bedrock(291,0x5b5b64,0x565963,1.18,false));
        save("polished_deepslate",face(4,0x63636a,18,.95));
        save("blackstone",bedrock(7,0x44404b,0x4c4550,1.05,true));
        save("blackstone_top",bedrock(77,0x403e48,0x514657,1.18,false));
        save("polished_blackstone",face(148,0x4e4851,16,.85));
        save("calcite",bedrock(552,0xdfdace,0xd4cab6,.66,false));
        save("prismarine",bedrock(63,0x629287,0x84a69b,1.1,false));
        rockPair("andesite",129,0x978f81,0x857e73,0x9b958a);
        rockPair("diorite",419,0xc2bfb7,0xb1b5b2,0xd3cfc3);
        rockPair("granite",570,0xa47762,0xb68f7e,0xb17e69);
        save("smooth_stone",face(930,0xb6b3a9,9,.55));
        save("smooth_stone_slab_side",paint((x,y)->{
            int v=y&15;
            return light(wash(0xaaa99f,925,x,y,.58),v==0?-18:v==1?13:v==15?-10:0);
        }));
        var desert=new ArrayList<BufferedImage>();
        for(int i=0;i<DESERT.length;i++)desert.add(sandstoneBeds(i));
        variants("sandstone",desert);
        save("sandstone_top",bedrock(224,0xddc79f,0xd1b587,.63,false));
        save("sandstone_bottom",bedrock(218,0xbfa47b,0xdabe8e,1.05,false));
        save("cut_sandstone",face(687,0xd5bc91,9,.7));
        save("red_sandstone",bedrock(284,0xb6653a,0xd58d54,.92,true));
        save("red_sandstone_top",bedrock(194,0xc67948,0xb56337,.63,false));
        save("red_sandstone_bottom",bedrock(418,0xae5930,0xc07b47,1.12,false));
        save("cut_red_sandstone",face(719,0xc4794b,11,.66));
        save("quartz_block_side",face(610,0xe7e1d6,11,.55));
        save("quartz_block_top",face(912,0xebe6dd,0,.46));
        save("quartz_block_bottom",face(595,0xd4cec5,13,.6));
        save("polished_basalt_top",face(148,0x757481,14,1.03));
        save("polished_basalt_side",flutes(159,0x656671,12));
        save("quartz_pillar",flutes(813,0xe3dac9,16));
        save("quartz_pillar_top",face(976,0xe8e0d5,17,.63));
    }
    private static BufferedImage flutes(int seed,int base,int contrast){
        return paint((x,y)->{
            int u=x%8;
            return light(wash(base,seed,x,y,.67),switch(u){
                case 0->-contrast;case 1->-contrast/2;case 5->contrast/2;case 6->contrast;default->0;
            });
        });
    }

    // The centre twenty pixels of the 32-pixel face are the working table.
    // Keep the same forged iron as the intact anvil, with shallow hammer dings,
    // a deep edge spall and the split widening toward the edge of the table.
    private static BufferedImage anvil(boolean broken){
        var iron=paint((x,y)->{
            int side=Math.min(x,31-x),end=Math.min(y,31-y);
            int d=side==6?-16:side==7?12:side<6?-12:end==0?-14:end==1?14:0;
            if(side>9&&end>5)d+=5;
            if(side>8&&y%9==1&&hash(117,x/4,y)%4==0)d+=9;
            return light(wash(0x61635e,773,x,y,.72),d);
        });
        for(int i=0;i<13;i++){
            int x=9+hash(i,37,18)%14,y=3+hash(i,41,47)%26;
            stroke(iron,x,y,-12);stroke(iron,x+1,y,-6);stroke(iron,x,y+1,9);
        }
        for(int v=0;v<7;v++)for(int u=0;u<5;u++){
            int depth=4-Math.abs(v-3)-(v==5?1:0);
            if(u<depth)put(iron,25-u,4+v,light(0x353839,3*u+v));
            if(u==depth)stroke(iron,25-u,4+v,v<4?-20:16);
        }
        fault(iron,21,7,20,8,19,9,19,10,19,11,18,12,17,13,16,14);
        fault(iron,18,10,17,9,16,9,15,9,14,8);
        if(broken){
            fault(iron,16,15,16,16,15,17,14,18,13,19,13,20,12,21,11,21,10,22,9,23,8,24,7,24,6,25);
            fault(iron,14,19,15,20,15,21,16,22,17,23,17,24,18,25,19,26,20,26,21,27,22,27,23,28,24,28,25,28);
            for(int y=0;y<7;y++)for(int x=0;x<6-Math.abs(3-y);x++){
                int c=light(0x282a2c,x*3+y);
                put(iron,6+x,21+y,c);
            }
            for(int j=0;j<4;j++){
                stroke(iron,13+j,19-j,-24);
                stroke(iron,8+j,8+j,-11);
            }
        }
        return iron;
    }
    private static BufferedImage coal(){
        // Chunky anthracite with freshly exposed facets. Wrap every seed
        // across both axes, so the coal bunker has no square border.
        return paint((x,y)->{
            double first=Double.POSITIVE_INFINITY,second=Double.POSITIVE_INFINITY;
            int dx=0,dy=0,seed=0;
            for(int k=0;k<20;k++){
                int cx=k%4*8+(k/4%2)*4+hash(425,k,7)%5;
                int cy=k/4*32/5+hash(421,k,13)%4;
                int u=((x-cx+16)&31)-16,v=((y-cy+16)&31)-16;
                int a=Math.abs(u),b=Math.abs(v);
                double distance=Math.max(a,b*1.13)+.37*Math.min(a,b)+((k&1)==0?.08:-.08)*u;
                if(distance<first){
                    second=first;first=distance;dx=u;dy=v;seed=k;
                }else if(distance<second)second=distance;
            }
            int d=hash(seed,7,11)%11-5;
            if(second-first<.73)d-=13;
            else if(dy<=-1&&dx+dy<0)d+=dx>dy?13:7;
            else if(dx>=2||dy>1)d-=7;
            if(second-first>1&&dy==-2&&Math.abs(dx)<2&&seed%3==1)d+=12;
            return light(0x303034,d);
        });
    }
    private void forge() throws IOException {
        save("chipped_anvil_top",anvil(false));
        save("damaged_anvil_top",anvil(true));
        save("coal_block",coal());
    }

    private static BufferedImage plaster(int seed,int pigment){
        return paint((x,y)->{
            double turn=field(seed+7,x,y,2,2);
            double wash=field(seed+4,x,y+turn*2,4,8);
            double grain=field(seed+6,x,y+turn,7,14);
            int c=light(pigment,steps(6*turn+6*wash+3*grain,3));
            if(grain>.66&&wash<0)c=light(c,5);
            if(turn<-.3&&wash<-.25)c=light(c,-4);
            if(turn<0&&wash>.24&&wash<.32)c=light(c,5);
            if(hash(seed,x,y)%71==0)c=light(c,-9);
            return c;
        });
    }
    private void pottery() throws IOException {
        save("terracotta",plaster(176,0xa66c51));
        String[] name={"white","orange","magenta","light_blue","yellow","lime","pink","gray",
            "light_gray","cyan","purple","blue","brown","green","red","black"};
        int[] shade={0xe0cbbb,0xb86637,0x975070,0x778398,0xc18b3d,0x8b904b,0xb66e68,0x514a46,
            0x9d8b80,0x5a7475,0x78526c,0x505573,0x73503d,0x666b40,0x984834,0x3f3230};
        for(int i=0;i<name.length;i++)save(name[i]+"_terracotta",plaster(31+17*i,shade[i]));
        // Diamond-and-petal mosaic for the observatory and spillway. Symmetric
        // corners continue into the adjacent glazed tile after quarter turns.
        save("cyan_glazed_terracotta",glaze(0x277479,0x92bdb3,0x174448,0xdfb467));
        save("light_blue_glazed_terracotta",glaze(0x779ea9,0xd5e1d5,0x325b6e,0xc49953));
        save("white_glazed_terracotta",glaze(0xe0d5bc,0xf2e7c7,0x3c7270,0xa56936));
    }
    private static BufferedImage glaze(int clay,int glaze,int ink,int accent){
        return paint((x,y)->{
            int u=Math.min(x,31-x),v=Math.min(y,31-y),a=15-u,b=15-v;
            int radial=a+b,edge=Math.min(u,v),corn=u+v;
            int c=clay;
            if(edge==0||corn==9||radial==12)c=ink;
            else if(edge==1||corn==8||Math.abs(a-b)<=1)c=glaze;
            if(corn<5)c=corn<3?accent:ink;
            if(radial<=10&&a*b<=18)c=Math.min(a,b)<=1?glaze:ink;
            if(radial<=4)c=radial==4?ink:accent;
            if(radial==1)c=glaze;
            return wash(c,859,x,y,.55);
        });
    }

    // Relief carved into single blocks. Both sides of each groove take their
    // shade from the same height field rather than a painted-on dark outline.
    private static int relief(int pattern,int x,int y){
        int u=Math.min(x,31-x),v=Math.min(y,31-y),a=15-u,b=15-v;
        int edge=Math.min(u,v),diagonal=a+b,across=Math.abs(a-b);
        if(edge==0)return 0;
        if(edge<=2)return 3;
        if(edge==3)return 1;
        if(pattern==0){
            // Keep a single ring and central boss inside the raised frame.
            int radius=a*a+b*b;
            if(radius>92)return 1;
            if(radius>=56)return 3;
            return radius<=20?4:1;
        }
        if(pattern==1){
            if(v==4||v==10)return 3;
            if(v>10)return Math.min(a,b)<1?3:2;
            int zigzag=Math.abs((x+2)%8-4);
            return Math.abs(v-5-zigzag)<=1?3:1;
        }
        if(pattern==2){
            if(diagonal<4)return 4;
            if(diagonal==5||diagonal==9||diagonal==10)return 3;
            if(diagonal>13)return 2;
            return across<2?2:1;
        }
        if(pattern==3){
            if(u+v<=13)return 2;
            if(across==0||across==1)return 3;
            return Math.min(a,b)<3?2:1;
        }
        if(edge==5||edge==8)return 3;
        if(diagonal<5)return 4;
        return edge>8&&across<2?3:1;
    }
    private static BufferedImage carved(int tone,int seed,int pattern,int contrast){
        return paint((x,y)->{
            int h=relief(pattern,x,y),right=relief(pattern,(x+1)&31,y),left=relief(pattern,(x-1)&31,y);
            int up=relief(pattern,x,(y-1)&31),down=relief(pattern,x,(y+1)&31);
            int across=pattern==0?0:(right-left)*contrast/3;
            int d=(h-2)*contrast/2+across+(down-up)*contrast/2;
            if(h<2&&up>h)d-=contrast/2;
            return light(wash(tone,seed,x,y,.69),d);
        });
    }
    private void carvings() throws IOException {
        save("chiseled_stone_bricks",carved(0xaaa08e,411,0,12));
        save("chiseled_sandstone",carved(0xdbc092,209,1,15));
        save("chiseled_red_sandstone",carved(0xbc6c43,199,2,15));
        save("chiseled_deepslate",carved(0x616671,821,3,15));
        save("chiseled_polished_blackstone",carved(0x4e4951,727,2,14));
        save("chiseled_quartz_block",carved(0xe1d6bd,412,1,11));
        save("chiseled_quartz_block_top",carved(0xe3dece,337,4,11));
    }
}
