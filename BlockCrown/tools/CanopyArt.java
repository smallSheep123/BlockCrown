import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.SplittableRandom;
import javax.imageio.ImageIO;

/** Original cutout crowns and market produce. Run CanopyArt with the pack root. */
public final class CanopyArt {
    private static final int N=32;
    private static final double TURN=2*Math.PI;
    private final Path blocks;
    private int count;

    private CanopyArt(Path root)throws IOException{
        blocks=root.resolve("assets/minecraft/textures/block");
        Files.createDirectories(blocks);
    }

    private static int clamp(double n){return (int)Math.round(Math.max(0,Math.min(255,n)));}
    private static int gray(double n){return clamp(n)*0x010101;}
    private static int rgb(double r,double g,double b){return clamp(r)<<16|clamp(g)<<8|clamp(b);}
    private static int mix(int a,int b,double f){
        f=Math.min(1,Math.max(0,f));
        return rgb((a>>16)*(1-f)+(b>>16)*f,((a>>8)&255)*(1-f)+((b>>8)&255)*f,(a&255)*(1-f)+(b&255)*f);
    }
    private static int lift(int c,double f){return rgb((c>>16)+f,((c>>8)&255)+f,(c&255)+f*.78);}
    private static int index(int x,int y){return (x&31)+N*(y&31);}

    private static final class Tile {
        final int[] color=new int[N*N];
        final boolean[] gap=new boolean[N*N];
        void put(int x,int y,int rgb){color[index(x,y)]=rgb;}
        int get(int x,int y){return color[index(x,y)];}
        void glyph(int x,int y,int[] paint,String... lines){
            for(int j=0;j<lines.length;j++)for(int i=0;i<lines[j].length();i++){
                int tone=lines[j].charAt(i)-'0';
                if(tone>=0){put(x+i,y+j,paint[tone]);gap[index(x+i,y+j)]=false;}
            }
        }
    }
    private void save(String name,Tile t,boolean tinted)throws IOException{
        var out=new BufferedImage(N,N,BufferedImage.TYPE_INT_ARGB);
        int cut=0;
        for(int i=0;i<t.color.length;i++){
            int c=t.color[i];
            if(c==0||tinted&&gray(c&255)!=c)throw new IllegalStateException(name+" pigment "+i);
            if(t.gap[i])cut++;
            out.setRGB(i%N,i/N,c|(t.gap[i]?0:0xff000000));
        }
        if(name.endsWith("_leaves")?cut<48||cut>180:cut!=0)throw new IllegalStateException(name+" holes "+cut);
        if(!ImageIO.write(out,"png",blocks.resolve(name+".png").toFile()))throw new IOException(name);
        count++;
    }

    // Every channel in a canopy wraps, including the branch tips and sky holes.
    // A low-frequency wash holds the larger clumps together across mip levels.
    private static final class Wash {
        final double[] values;
        final int w,h;
        Wash(SplittableRandom r,int w,int h){this.w=w;this.h=h;values=r.doubles(w*h,-1,1).toArray();}
        double at(int x,int y){return values[Math.floorMod(y,h)*w+Math.floorMod(x,w)];}
        double sample(double x,double y){
            x*=w/(double)N;y*=h/(double)N;
            int i=(int)Math.floor(x),j=(int)Math.floor(y);
            double a=x-i,b=y-j;
            a*=a*(3-2*a);b*=b*(3-2*b);
            return (at(i,j)*(1-a)+at(i+1,j)*a)*(1-b)+(at(i,j+1)*(1-a)+at(i+1,j+1)*a)*b;
        }
    }

    // 1.20.1 applies fixed evergreen / birch and regional foliage colours in the
    // block renderer. Cherry and the two azaleas carry their own paint instead.
    private enum Crown {
        SPRUCE(13,180,111), OAK(17,179,122), DARK_OAK(23,157,79),
        BIRCH(29,199,149), JUNGLE(31,171,99), ACACIA(37,190,143),
        CHERRY(43,181,89), AZALEA(47,173,91), FLOWERING_AZALEA(47,173,91);
        final int seed,mid,pores;
        Crown(int seed,int mid,int pores){this.seed=seed;this.mid=mid;this.pores=pores;}
        boolean tinted(){return this!=CHERRY&&this!=AZALEA&&this!=FLOWERING_AZALEA;}
        int ink(double v){
            if(tinted())return gray(v);
            boolean pink=this==CHERRY;
            int dark=pink?0x804450:0x304029,base=pink?0xdb898e:0x667b38;
            int light=pink?0xffdfc8:0xb4bd5c;
            return v<mid?mix(base,dark,(mid-v)/79):mix(base,light,(v-mid)/66);
        }
    }

    // These are hand-cut relief masks, not colour swatches. Each tip is stamped
    // into the local light of its branch, with its own fold and occluded underside.
    private static final String[][] OAK={
        {"....44.","..54332",".343412","..4322.","434221.","2321...","1......"},
        {".....4.","..43452",".343421",".23421.","43421..","221...."},
        {"...44.",".34543","434322",".2321.","3421..","11...."}
    }, HOLM={
        {".....44.","...34532","..434321",".434322.",".34211..","231....."},
        {".....43.","...34543","..343421",".343321.","234211..","21......"}
    }, BIRCH={
        {"....4",".4543","43332","3321.",".21.."},
        {"...54",".4423","43221","321..","1...."},
        {"..44",".453","4322","221."}
    }, JUNGLE={
        {"......444","....45432","..4443421",".3413422.",".333421..","23421....","21......."},
        {"......44.","....44543","..4313421",".4433422.","3323411..","22411...."}
    }, ACACIA={
        {"....3..4.","..4.43.43",".43.33.2.",".334.32..","..2332...",".4.32.32.","43323321.","22111...."},
        {"..4..43.",".43..32.",".334.2.4.","..232332","4432211.","221....."}
    }, AZALEA={
        {"...443",".45433","433322","33221.",".211.."},
        {"..443",".4533","34322","2321.","11..."},
        {".4454","43332","33221","211.."}
    }, CHERRY={
        {"..44.4.",".445433","4323432","433332.",".23321.",".211..."},
        {"..444.",".45443","433232","34321.","2211.."},
        {"..4.43.",".445433","4433322",".23322.","..211.."}
    }, SPRUCE={
        {"43..........","2434........","13532..4....",".1234343....",".2.232532.4.",
            ".1.13324442.","...2.2132433","...1.2.13213",".....1..22.1","........1..."},
        {"...4.........","43.34........","243432.4.....","11325334.....",".23324432.4..",
            ".23.23134432.",".1..22.232443","....1..22.321",".......1..22.","..........1.."},
        {"44.......","234.4....",".2433.4..",".123442..","..2.23343","..1.12.23",".....1.12"}
    };
    private static String[][] fronds(Crown c){
        return switch(c){
            case SPRUCE -> SPRUCE;
            case OAK -> OAK;
            case DARK_OAK -> HOLM;
            case BIRCH -> BIRCH;
            case JUNGLE -> JUNGLE;
            case CHERRY -> CHERRY;
            case ACACIA -> ACACIA;
            default -> AZALEA;
        };
    }
    private static final int[] FOLD={-50,-38,-14,6,25,39};
    private static final class Branches {
        final Crown crown;
        final SplittableRandom r;
        final Wash clusters;
        final int[] value=new int[N*N];
        Branches(Crown c){
            crown=c;
            r=new SplittableRandom(3259L*c.seed);
            clusters=new Wash(r,4,4);
            Wash depth=new Wash(r,9,10);
            for(int y=0;y<N;y++)for(int x=0;x<N;x++)
                value[index(x,y)]=(int)(c.mid-30+21*clusters.sample(x,y)+17*depth.sample(x,y));
        }
        void spray(int x,int y,int sign,int up,int light){
            var variants=fronds(crown);
            var mask=variants[r.nextInt(variants.length)];
            int shade=light+r.nextInt(-6,7);
            for(int j=0;j<mask.length;j++)for(int i=0;i<mask[j].length();i++){
                int k=mask[j].charAt(i)-'0';
                if(k<0)continue;
                int a=x+sign*i,b=y+(crown==Crown.SPRUCE?j:up*(j+1-mask.length));
                int below=index(a,b+1);
                int next=j+up;
                if(next<0||next==mask.length||mask[next].length()<=i||mask[next].charAt(i)=='.'){
                    value[below]=Math.max(crown.mid-78,Math.min(value[below]-10,shade-40));
                }
                value[index(a,b)]=shade+FOLD[k];
            }
        }
        void paint(){
            boolean pine=crown==Crown.SPRUCE;
            int groups=switch(crown){
                case SPRUCE -> 14;
                case DARK_OAK,JUNGLE -> 22;
                case BIRCH -> 35;
                case AZALEA,FLOWERING_AZALEA -> 33;
                case CHERRY -> 28;
                default -> 25;
            };
            // The two planes meet in forked branchlets. Jitter breaks up the
            // regular spacing that would otherwise carry across a grove.
            for(int plane=0;plane<2;plane++){
                double phase=r.nextDouble(1);
                for(int i=0;i<groups;i++){
                    int x=(int)((r.nextDouble()+i)*N/groups)+r.nextInt(-3,4);
                    int y=(int)(N*((phase+i*.61803398875)%1))+r.nextInt(-4,5);
                    int dir=r.nextBoolean()?1:-1;
                    int up=pine||r.nextInt(4)>0?1:-1;
                    int base=(int)(crown.mid+(plane==0?-12:10)+clusters.sample(x,y)*19)+r.nextInt(-8,9);
                    spray(x,y,dir,up,base);
                    if(r.nextInt(5)<3){
                        int drift=r.nextInt(-2,4);
                        spray(x-dir,y+up+drift,-dir,drift<0&&!pine?-up:up,base+r.nextInt(-12,13));
                    }
                }
            }
            tips();
        }
        // A few exposed sprays sit above the softer undergrowth. Keep the
        // needles separate from the rounder or serrated broad-leaf shapes.
        void tips(){
            String[] shape=switch(crown){
                case SPRUCE -> new String[]{
                    "....5......","54..4.5....","24433.4..4.",".124443.43.",
                    "..12334333.",".031.123343","..1.2.02122","....1..1.11",".......0..1"};
                case BIRCH -> new String[]{"...5",".453","4432","3421","210."};
                case JUNGLE -> new String[]{"......54","....4442","..453431",
                    ".4434320","4334210.","23410...","110....."};
                case OAK,DARK_OAK -> new String[]{"....54.","..44343",".453421","..34110","43421..","2310...","11....."};
                case AZALEA,FLOWERING_AZALEA -> new String[]{"..43.",".4543","43331","3221.",".10.."};
                case ACACIA -> new String[]{"...4.5.",".4.3.3.",".3.3334","..43231","44421..","111...."};
                default -> new String[0];
            };
            int shift=crown.seed;
            int[][] sites=crown==Crown.SPRUCE?
                new int[][]{{30,3,1},{21,0,-1},{27,14,-1},{9,19,1},{5,26,-1}}:
                new int[][]{{2,30,1},{11,8,-1},{18,3,1},{28,14,-1},{7,21,1},{16,23,-1},{29,28,1}};
            for(var q:sites){
                int x=q[0]+shift/2,y=q[1]+shift;
                int base=crown.mid+4+(int)Math.round(11*clusters.sample(x,y));
                for(int j=0;j<shape.length;j++)for(int i=0;i<shape[j].length();i++){
                    int k=shape[j].charAt(i)-'0';
                    if(k>=0)value[index(x+i*q[2],y+j)]=base+FOLD[k]*3/2;
                }
            }
        }
    }

    // Connected, angular sky holes leave large masses when mipmapped. Prefer
    // the recesses between sprays. Never cut neighbouring holes into a gash.
    private static final String[][] SKY={
        {".xx.","xxxx",".xx."},{"xx.","xxx","..x"},{".xxx","xxx.","xx.."},
        {"..x.",".xxx","xxx.",".x.."},{"..xx",".xxx","xxx.",".xx."},
        {".xx.","xxxx","xxx.",".x.."},{"xx.","xxx"},{"xx","xx"},
        {".xx","xxx","xx.",".x."},{"..xxx",".xxxx","xxxx.",".xx.."},
        {"...x.","..xxx",".xxx.","xx..."},{"xx.","xxx",".xx","..x"},{"x...","xxxx","..xx"},
        {"xx..",".xxx","..x."},{".xx.","xxxx","xx..","x..."},{"..xx","xxx.","x..."}
    };
    private static int score(Branches b,Tile t,String[] hole,int x,int y){
        int total=0,n=0;
        for(int j=0;j<hole.length;j++)for(int i=0;i<hole[j].length();i++)if(hole[j].charAt(i)=='x'){
            for(int u=-1;u<=1;u++)for(int v=-1;v<=1;v++)
                if(t.gap[index(x+i+u,y+j+v)])return Integer.MAX_VALUE;
            total+=b.value[index(x+i,y+j)];n++;
        }
        return total/n;
    }
    private static void lightThrough(Branches b,Tile t){
        var r=b.r;
        int count=0;
        for(int k=0;k<60&&count<b.crown.pores;k++){
            String[] hole=SKY[r.nextInt(SKY.length)];
            int best=Integer.MAX_VALUE,x=0,y=0;
            for(int attempt=0;attempt<52;attempt++){
                int u=r.nextInt(N),v=r.nextInt(N);
                int s=score(b,t,hole,u,v);
                if(s<best){best=s;x=u;y=v;}
            }
            if(best==Integer.MAX_VALUE)continue;
            for(int j=0;j<hole.length;j++)for(int i=0;i<hole[j].length();i++)if(hole[j].charAt(i)=='x'){
                int p=index(x+i,y+j);
                t.gap[p]=true;
                // Fast graphics can draw the cutout as a solid face. Retain
                // actual shadow colours in the RGB of fully transparent pixels.
                b.value[p]=(3*(b.crown.mid-61)+b.value[p])/4;
                count++;
            }
        }
    }

    private static void blossoms(Tile t,Crown c){
        if(c==Crown.CHERRY){
            int[] plum={0x974755,0xc6757c,0xe6999b,0xf5b8ae,0xffd8c6,0xf2b273};
            for(int[] xy:new int[][]{{1,2},{20,8},{10,17},{27,26}}){
                t.glyph(xy[0],xy[1],plum,"..43..","342244","321323",".2151.","332232","23.32.");
            }
            for(int[] xy:new int[][]{{12,5},{7,25},{22,20},{28,12},{4,12},{17,27},{25,0}}){
                t.glyph(xy[0],xy[1],plum,".43.","4323",".124","..2.");
            }
        }else if(c==Crown.FLOWERING_AZALEA){
            int[] bloom={0x532938,0x92395a,0xc75b80,0xe28799,0xf6b1b8,0xe4ad52};
            for(int[] xy:new int[][]{{4,4},{22,8},{13,20}}){
                t.glyph(xy[0],xy[1],bloom,"..432..","34222.4","4321332",".21512.",
                    ".321222","432.320","210.20.");
            }
            for(int[] xy:new int[][]{{20,5},{2,12},{26,25},{16,29},{11,2}}){
                t.glyph(xy[0],xy[1],bloom,".32.","4323","2122",".21.");
            }
        }
    }
    private void leaves(Crown c)throws IOException{
        Branches b=new Branches(c);
        b.paint();
        Tile t=new Tile();
        lightThrough(b,t);
        for(int i=0;i<N*N;i++)t.color[i]=c.ink(4*Math.rint(b.value[i]/4.));
        blossoms(t,c);
        // A blossom can occlude part of a gap. Close leftover pinpricks.
        for(int y=0;y<N;y++)for(int x=0;x<N;x++)
            if(!t.gap[index(x+1,y)]&&!t.gap[index(x-1,y)]&&!t.gap[index(x,y+1)]&&!t.gap[index(x,y-1)])
                t.gap[index(x,y)]=false;
        save(c.name().toLowerCase(java.util.Locale.ROOT)+"_leaves",t,c.tinted());
    }
    private static Tile rind(boolean squash,boolean end){
        Tile t=new Tile();
        SplittableRandom r=new SplittableRandom(squash?67814:17491);
        Wash mottling=new Wash(r,13,9),lobe=new Wash(r,5,4);
        for(int y=0;y<N;y++)for(int x=0;x<N;x++){
            double a=x-15.5,b=y-15.5,m=Math.max(Math.abs(a),Math.abs(b)),dist=Math.hypot(a,b);
            // The top sends each furrow from the stem to its corresponding
            // shoulder on the four side faces, with a little twist in the rind.
            double u=end?16+15.5*(Math.abs(b)>Math.abs(a)?a:b)/m:x+.5;
            double scuff=mottling.sample(x,y),swell=lobe.sample(x,y);
            double wave=end?Math.sin((15.5-m)*Math.PI/16):Math.sin(Math.PI*y/31);
            double drift=wave*(squash?.73:1.13)*(.6*swell+Math.sin(TURN*u/N+.17*y));
            double turn=(u+drift)*(squash?3:4)/N;
            double groove=Math.abs(turn-Math.rint(turn))*2;
            double lip=end?15.5-m:Math.min(y,31-y);
            double shoulder=lip<.5?-13:lip<1.5?-6:lip<3?0:4;
            double tone=shoulder+swell*6+scuff*7+r.nextInt(-3,4);
            if(end){
                tone-=Math.max(0,13-dist)*1.9;
                tone-=Math.max(0,dist-17)*2.4;
            }else{
                tone+=(14-y)*.73;
                tone-=Math.max(0,Math.abs(a)-12)*2.3;
            }
            int c;
            if(squash){
                int base=groove<.15?0x934025:groove<.31?0xb25624:
                        groove<.53?0xc86b28:groove<.77?0xd97b2a:0xe18a33;
                if(groove>.55&&groove<.76&&turn<Math.rint(turn))tone+=9;
                if(groove<.24&&scuff<-.21)tone-=5;
                c=lift(base,3*Math.rint(tone/3));
            }else{
                double stripe=groove+.17*scuff+.12*swell;
                int base=stripe<.23?0x345431:stripe<.38?0x426634:
                        stripe<.51?0x68843c:stripe<.69?0x809747:0x90a651;
                if(stripe>.75&&scuff>.32)tone+=9;
                c=lift(base,3*Math.rint(tone/3));
            }
            t.put(x,y,c);
        }
        int[] cork={0x653521,0x734b23,0x70552b,0x8a7137,0xb29a50,0xd8bc79,0xe4a54b};
        if(end&&squash){
            t.glyph(10,10,cork,
                "......30....","..34..20....","..234321.32.",".014444433..",
                ".023554331..","..234223210.","..123334200.",".032222210..",
                ".210011132..","....20...21.","....1.......");
        }else if(end){
            t.glyph(12,11,new int[]{0x293c27,0x425829,0x727c37,0x918642,0xc1af63,0xe5cf90},
                "....21..","...321..",".223321.","12345221","..2321..","..121...","...1....");
        }else if(squash){
            t.glyph(4,6,new int[]{0xba6321,0xf4ab54,0xe69538},
                ".1.",".11","12.","2..");
            t.glyph(25,21,cork,"..6",".63","61.");
        }else{
            t.glyph(10,8,new int[]{0x658438,0xa1b85b,0xc1c974},"..2",".21",".1.","1..");
            t.glyph(26,24,new int[]{0x82924b,0xc6bf75},"..1",".10","1..");
        }
        return t;
    }
    private void draw()throws IOException{
        for(Crown c:Crown.values())leaves(c);
        for(boolean end:new boolean[]{false,true}){
            String side=end?"_top":"_side";
            save("pumpkin"+side,rind(true,end),false);
            save("melon"+side,rind(false,end),false);
        }
        System.out.println("Canopy: "+count+" original 32x32 tiles at "+blocks);
    }
    public static void main(String[] args)throws IOException{
        if(args.length!=1)throw new IllegalArgumentException("Pass the pack root");
        new CanopyArt(Path.of(args[0])).draw();
    }
}
