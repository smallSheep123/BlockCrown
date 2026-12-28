import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.SplittableRandom;
import javax.imageio.ImageIO;

/**
 * Original 32 px field, verge and road sheets for the 1.20.1 client.
 * Run with JDK 17: java tools/MeadowArt.java <pack-root>
 * The generator has no input images. Terrain wraps at the edges, plants clip.
 */
public final class MeadowArt {
    private static final int N=32;
    private final Path vanilla,local;
    private int count;

    private MeadowArt(Path pack){
        vanilla=pack.resolve("assets/minecraft");
        local=pack.resolve("assets/blockcrown");
    }
    private static int clamp(int a){return Math.max(0,Math.min(255,a));}
    private static int rgb(int r,int g,int b){return clamp(r)<<16|clamp(g)<<8|clamp(b);}
    private static int grey(int a){return clamp(a)*0x010101;}
    private static int light(int c,int a){return rgb((c>>16&255)+a,(c>>8&255)+a,(c&255)+a);}
    private static int blend(int a,int b,double amount){
        double t=Math.max(0,Math.min(1,amount));
        return rgb((int)Math.round((a>>16&255)*(1-t)+(b>>16&255)*t),
                   (int)Math.round((a>>8&255)*(1-t)+(b>>8&255)*t),
                   (int)Math.round((a&255)*(1-t)+(b&255)*t));
    }
    private static int roll(SplittableRandom r,int spread){return r.nextInt(-spread,spread+1);}

    private static final class Tile {
        private final BufferedImage img=new BufferedImage(N,N,BufferedImage.TYPE_INT_ARGB);
        private final boolean wrap;
        Tile(){this(true);}
        Tile(boolean wrap){this.wrap=wrap;}
        int at(int x,int y){return img.getRGB(x&31,y&31)&0xffffff;}
        void put(int x,int y,int c){
            if(wrap||(x>=0&&y>=0&&x<N&&y<N))img.setRGB(x&31,y&31,0xff000000|c);
        }
        void tint(int x,int y,int c,double t){put(x,y,blend(at(x,y),c,t));}
        void lift(int x,int y,int amount){put(x,y,light(at(x,y),amount));}
        Tile copy(){
            var out=new Tile(wrap);
            img.copyData(out.img.getRaster());
            return out;
        }
        void line(int x0,int y0,int x1,int y1,int c){
            int n=Math.max(Math.abs(x1-x0),Math.abs(y1-y0));
            if(n==0){put(x0,y0,c);return;}
            for(int i=0;i<=n;i++){
                double f=i/(double)n;
                put(x0+(int)Math.round((x1-x0)*f),y0+(int)Math.round((y1-y0)*f),c);
            }
        }
        void stamp(int x,int y,int[] colors,String... mask){
            for(int j=0;j<mask.length;j++)for(int i=0;i<mask[j].length();i++){
                int n=mask[j].charAt(i)-'0';
                if(n>=0)put(x+i,y+j,colors[n]);
            }
        }
    }
    private void save(Path root,String id,Tile tile)throws IOException{
        var out=root.resolve("textures/block/"+id+".png");
        Files.createDirectories(out.getParent());
        if(!ImageIO.write(tile.img,"png",out.toFile()))throw new IOException("No PNG encoder");
        count++;
    }
    private void save(String id,Tile tile)throws IOException{save(vanilla,id,tile);}

    // A small periodic ground wash. The stepped tones hold together after mipmapping.
    private static final class Wash {
        private final int w,h;
        private final double[] cells;
        Wash(SplittableRandom r,int w,int h){
            this.w=w;this.h=h;
            cells=r.doubles(w*h,-1,1).toArray();
        }
        private double cell(int x,int y){return cells[Math.floorMod(x,w)+Math.floorMod(y,h)*w];}
        double sample(double x,double y){
            x*=w/(double)N;y*=h/(double)N;
            int a=(int)Math.floor(x),b=(int)Math.floor(y);
            double u=x-a,v=y-b;
            u*=u*(3-2*u);v*=v*(3-2*v);
            return (cell(a,b)*(1-u)+cell(a+1,b)*u)*(1-v)
                  +(cell(a,b+1)*(1-u)+cell(a+1,b+1)*u)*v;
        }
    }
    private static Tile ground(SplittableRandom r,int lo,int mid,int hi,double shear){
        Tile t=new Tile();
        Wash base=new Wash(r,4,5),clod=new Wash(r,8,10),grit=new Wash(r,15,17);
        for(int y=0;y<N;y++)for(int x=0;x<N;x++){
            double u=x+shear*Math.sin(2*Math.PI*y/N);
            double v=y+shear*Math.sin(2*Math.PI*x/N+.7);
            double value=.32*base.sample(u,v)+.53*clod.sample(u,v)+.46*grit.sample(x,y)+roll(r,15)/100.;
            value=Math.rint(5*value)/5;
            t.put(x,y,blend(mid,value<0?lo:hi,Math.abs(value)));
        }
        return t;
    }
    private static void grit(Tile t,SplittableRandom r,int count,int strength){
        for(int i=0;i<count;i++){
            int x=r.nextInt(N),y=r.nextInt(N),tone=strength+roll(r,4);
            if(r.nextInt(3)==0)tone=-tone;
            t.lift(x,y,tone);
            if(r.nextBoolean())t.lift(x+1,y,tone*2/3);
            if(r.nextInt(5)==0)t.lift(x,y+1,-tone/2);
        }
    }
    // Largely embedded stones, a broken light edge and a short contact shadow.
    private static final String[][] SHINGLE={
        {"32","10"},{".32","210"},{"342","211",".0."},
        {".33.","4322",".110"},{".432","3221","110."},
        {"..33.","44322","22211",".100."},{".433.","43222","22110",".00.."}
    };
    private static void pebbles(Tile t,SplittableRandom r,int count,int max,double contrast){
        boolean[][] used=new boolean[N][N];
        for(int i=0;i<count;i++){
            int x=r.nextInt(N),y=r.nextInt(N);
            if(used[x][y])continue;
            int style=r.nextInt(max);
            if(r.nextInt(4)==0)style/=2;
            var mask=SHINGLE[style];
            int c=switch(r.nextInt(6)){
                case 0 -> 0x867365;
                case 1 -> 0xb99e7d;
                case 2 -> 0x796d60;
                case 3 -> 0x9f9180;
                default -> 0xaba393;
            };
            c=blend(t.at(x,y),light(c,roll(r,13)),contrast);
            int v=(int)(contrast*28);
            int[] colors={light(c,-v-6),light(c,-v/2),c,light(c,v/2),light(c,v)};
            t.stamp(x,y,colors,mask);
            for(int dx=-1;dx<mask[0].length();dx++)for(int dy=-1;dy<mask.length;dy++)
                used[(x+dx)&31][(y+dy)&31]=true;
        }
    }
    // Paths are polylines. The first part is thicker where a root breaks the surface.
    private static void root(Tile t,int c,int... xy){
        for(int j=2;j<xy.length;j+=2){
            int x=xy[j-2],y=xy[j-1],u=xy[j],v=xy[j+1];
            if(j<xy.length-2)t.line(x,y+1,u,v+1,light(c,-37));
            t.line(x,y,u,v,light(c,j%6==0?5:-4));
            if(j<=4)t.put(x,y,light(c,15));
        }
    }
    private static Tile earth(int form,int variant){
        var r=new SplittableRandom(70931L+form*2077L+variant*5051L);
        Tile t=switch(form){
            case 1 -> ground(r,0x765638,0x98734f,0xb99569,1.4); // loose, churned dirt
            case 2 -> ground(r,0x805939,0x96734f,0xb38f63,1.8); // exposed roots
            case 3 -> ground(r,0x836244,0xa27e56,0xb8956b,2.3); // compacted earth
            case 4 -> ground(r,0x726456,0x92816e,0xb3a087,1.2); // gravel
            case 5 -> ground(r,0x977141,0xb4915c,0xc8a670,2.8); // narrow path
            case 6 -> ground(r,0x443e3d,0x574b43,0x756153,2.7); // mud
            case 7 -> ground(r,0x726e6b,0x928f89,0xb2b2aa,2.2); // river clay
            default -> ground(r,0x654831,0x846042,0xa58059,1.1);
        };
        // Chipped clods have a darker recess and a short, uneven crumb on the lip.
        int marks=switch(form){case 0,1,2 -> 33;case 4 -> 19;default -> 12;};
        for(int i=0;i<marks;i++){
            int x=r.nextInt(N),y=r.nextInt(N),size=r.nextInt(1,4);
            int depth=10+r.nextInt(11);
            for(int j=0;j<size;j++){
                t.lift(x+j,y,-depth);
                if(j>0)t.lift(x+j,y+1,depth/2);
            }
            if(size==3)t.lift(x+2,y-1,-depth/2);
        }
        grit(t,r,form==4?66:39,form==7?7:13);
        switch(form){
            case 0 -> pebbles(t,r,14,4,.47);
            case 1 -> {
                pebbles(t,r,32,6,.65);
                for(int k=0;k<7;k++){
                    int x=r.nextInt(N),y=r.nextInt(N);
                    t.line(x,y,x+2,y-1,light(t.at(x,y),-18));
                    t.lift(x+2,y,10);
                }
            }
            case 2 -> {
                pebbles(t,r,14,4,.45);
                Tile dust=t.copy();
                root(t,0xb88a55, 3,5, 7,6, 10,9, 14,9, 17,11);
                root(t,0xb18652, 8,7, 7,10, 8,13);
                root(t,0xb48a60, 23,17, 21,20, 22,23, 20,26, 17,27);
                root(t,0xba915e, 21,20, 18,20, 16,18);
                root(t,0xa57a51, 27,4, 25,6, 26,9);
                root(t,0xaa8357, 4,28, 7,25, 7,22, 10,20);
                // Roots dip under the dust so an entire road of these stays quiet.
                for(int y=0;y<N;y++)for(int x=0;x<N;x++)
                    if(t.at(x,y)!=dust.at(x,y))t.tint(x,y,dust.at(x,y),.28+roll(r,14)/100.);
                pebbles(t,r,8,4,.5);
            }
            case 3,5 -> {
                // Short drag marks and straw, without a straight rut at each tile seam.
                for(int j=0;j<19;j++){
                    int x=r.nextInt(N),y=r.nextInt(N),d=r.nextInt(2,7),k=roll(r,2);
                    int tone=t.at(x,y);
                    t.line(x,y,x+d,y+k,light(tone,-11));
                    t.line(x+1,y+1,x+d-1,y+1+k,light(tone,8));
                }
                if(form==3)for(int j=0;j<10;j++){
                    int x=r.nextInt(N),y=r.nextInt(N);
                    int c=blend(t.at(x,y),0xd7af67,.52);
                    t.line(x,y,x+roll(r,3),y-r.nextInt(1,4),c);
                }
                pebbles(t,r,form==5?14:9,4,.46);
            }
            case 4 -> pebbles(t,r,118,7,.88);
            case 6,7 -> {
                for(int j=0;j<9;j++){
                    int x=r.nextInt(N),y=r.nextInt(N),d=r.nextInt(3,7);
                    int c=t.at(x,y);
                    t.line(x,y,x+d,y-1,light(c,-10));
                    t.line(x+1,y+1,x+d,y,light(c,9));
                    if(form==6)t.put(x+2,y+1,blend(c,0xa29b87,.45));
                }
            }
        }
        return t;
    }

    // Only the three road cubes with a single, stateless model get extra variants.
    // Keep the original model name for the first four turns and for item rendering.
    private void road(String id,int form)throws IOException{
        save(id,earth(form,0));
        String extra="blockcrown:block/verge/"+id;
        save(local,"verge/"+id,earth(form,1));
        var model=local.resolve("models/block/verge/"+id+".json");
        Files.createDirectories(model.getParent());
        Files.writeString(model,"{\"parent\":\"minecraft:block/cube_all\",\"textures\":{\"all\":\""+extra+"\"}}\n");
        var state=vanilla.resolve("blockstates/"+id+".json");
        Files.createDirectories(state.getParent());
        var options=new java.util.StringJoiner(",\n    ","{\"variants\":{\"\":[\n    ","\n]}}\n");
        for(String name:new String[]{"minecraft:block/"+id,extra})for(int turn=0;turn<360;turn+=90)
            options.add("{\"model\":\""+name+"\",\"y\":"+turn+"}");
        Files.writeString(state,options.toString());
    }

    private static Tile drift(int form){
        var r=new SplittableRandom(92415+4213L*form);
        Tile t=switch(form){
            case 0 -> ground(r,0xc6a873,0xddc38c,0xeddbac,2.5);
            case 1 -> ground(r,0x9e512d,0xbd713b,0xd78a4c,3.2);
            default -> ground(r,0xc7d3dc,0xe2e9e9,0xf5f6f0,2.7);
        };
        // Small sand ripples and low wind-blown snow, wrapping both axes.
        for(int j=0;j<16;j++){
            int x=r.nextInt(N),y=r.nextInt(N),w=r.nextInt(3,10),d=roll(r,2);
            int c=t.at(x,y);
            for(int k=0;k<w;k++){
                int b=y+(int)Math.round(d*k/(double)w+Math.sin(Math.PI*k/w));
                double v=.6*Math.sin(Math.PI*k/w);
                t.tint(x+k,b,light(c,form==2?14:19),v);
                t.tint(x+k,b+1,light(c,-15),v);
            }
        }
        grit(t,r,form==2?22:68,form==2?7:12);
        return t;
    }
    private static Tile turf(){
        var r=new SplittableRandom(650213);
        Tile t=ground(r,grey(148),grey(174),grey(200),1.8);
        // Short tufts with a dark lap between the blades. Keep every channel equal
        // so cold, warm and modded biome tints remain in charge of the final hue.
        for(int i=0;i<108;i++){
            int x=r.nextInt(N),y=r.nextInt(N),dir=r.nextBoolean()?1:-1;
            int c=(t.at(x,y)&255)+roll(r,7),h=r.nextInt(1,4);
            t.put(x,y,grey(c-18));
            t.put(x+dir,y,grey(c-11));
            t.put(x,y-1,grey(c+9));
            if(h>=2)t.put(x+dir,y-2,grey(c+18));
            if(h>=3){
                t.put(x+dir*2,y-2,grey(c+9));
                t.put(x-dir,y-1,grey(c-6));
                t.put(x-dir,y-2,grey(c+12));
            }
        }
        grit(t,r,34,11);
        return t;
    }
    private static Tile podzol(){
        var r=new SplittableRandom(340627);
        Tile t=ground(r,0x4e4232,0x70563b,0x907146,2.3);
        int[] litter={0x695131,0x815c39,0x836a3a,0x745033,0x66562a,0x81683c};
        for(int i=0;i<49;i++){
            int x=r.nextInt(N),y=r.nextInt(N),c=litter[r.nextInt(litter.length)];
            int[] colors={light(c,-20),c,light(c,14),light(c,25)};
            if(i%2==0)t.stamp(x,y,colors,".23.","1220","210.",".0..");
            else t.stamp(x,y,colors,".2..","121.","0231","..0.");
        }
        for(int i=0;i<39;i++){
            int x=r.nextInt(N),y=r.nextInt(N);
            t.line(x,y,x+roll(r,3),y+2,light(litter[r.nextInt(litter.length)],roll(r,19)));
        }
        grit(t,r,29,14);
        return t;
    }
    // All exposed banks share the dirt below the lip. The path's face starts at
    // V=1/16, two source pixels below the grass/snow/leaf-litter faces.
    private void bank(String id,Tile soil,Tile cap,int depth,boolean snowy)throws IOException{
        boolean grass=id.equals("grass_block_side"),path=id.equals("dirt_path_side");
        Tile side=soil.copy(),overlay=new Tile(false);
        var r=new SplittableRandom(grass||snowy?41026:32799);
        int[] edge=new int[N];
        Wash erosion=new Wash(r,8,2);
        for(int x=0;x<N;x++){
            int d=(int)Math.round(erosion.sample(x,0)*2);
            edge[x]=depth+d+(path?2:roll(r,1))+(grass&&r.nextInt(5)==0?2:0);
        }
        for(int x=0;x<N;x++){
            int end=edge[x];
            int drop=snowy?1:r.nextInt(1,4);
            for(int y=end;y<end+drop;y++)side.lift(x,y,-25+(y-end)*8);
            for(int y=0;y<end;y++){
                int c=cap.at(x,y);
                int lip=path?2:0;
                if(y==lip)c=light(c,grass?14:9);
                int dist=end-1-y;
                if(grass){
                    int b=(c&255)+roll(r,6)-Math.max(0,y-1)*3-(dist==0?19:dist==1?7:0);
                    if(x%3==1&&dist<2)b+=14;
                    overlay.put(x,y,grey(b));
                    // An opaque undercoat prevents dark fringes on cutout mip levels.
                    c=blend(0x463421,0xb1a353,(b-106)/140.);
                }else{
                    c=light(c,-Math.max(0,y-lip)*2);
                    if(dist==0)c=snowy?blend(c,0x94a8ba,.52):light(c,-13);
                }
                side.put(x,y,c);
            }
            if(!snowy&&!path&&r.nextInt(7)==0){
                int n=r.nextInt(2,5);
                for(int a=1;a<n;a++)side.tint(x+(a>>1),end+a,0xa07b4d,.6);
            }
        }
        save(id,side);
        if(grass)save("grass_block_side_overlay",overlay);
    }
    private static Tile hay(boolean end){
        var r=new SplittableRandom(end?111977:211275);
        var t=ground(r,0x967031,0xc69a45,0xe6bf64,1.7);
        if(end){
            // Pressed cut ends: split stalks and irregular oval bundles.
            for(int i=0;i<114;i++){
                int x=r.nextInt(N),y=r.nextInt(N),c=light(0xc59541,roll(r,18));
                int[] tones={light(c,-30),light(c,-13),c,light(c,23),light(c,36)};
                if(i%3==0)t.stamp(x,y,tones,".43","302",".11");
                else if(i%3==1)t.stamp(x,y,tones,"34","21");
                else t.stamp(x,y,tones,".3.","412","22.");
            }
            grit(t,r,36,17);
        }else{
            for(int j=0;j<245;j++){
                int x=r.nextInt(N),y=r.nextInt(N),d=r.nextInt(3,11),k=roll(r,1);
                int c=blend(t.at(x,y),0xc79c43,.6);
                t.line(x,y,x+k,y+d,light(c,roll(r,31)));
                if(r.nextInt(4)==0)t.put(x,y,light(c,37));
            }
            for(int y:new int[]{6,23})for(int x=0;x<N;x++){
                int k=x%4;
                t.lift(x,y-1,-16);
                t.put(x,y,light(k==1?0xbc6b3e:0xb55437,roll(r,6)));
                t.put(x,y+1,k<2?0x91442c:0xa64c32);
                t.put(x,y+2,k==2?0x843c29:0x773422);
                t.lift(x,y+3,-35);
            }
        }
        return t;
    }

    private void terrain()throws IOException{
        Tile soil=earth(0,0),grass=turf(),snow=drift(2),litter=podzol(),path=earth(5,0);
        save("dirt",soil);
        road("coarse_dirt",1);
        save("rooted_dirt",earth(2,0));
        road("packed_mud",3);
        road("gravel",4);
        save("mud",earth(6,0));
        save("clay",earth(7,0));
        save("sand",drift(0));
        save("red_sand",drift(1));
        save("snow",snow);
        save("grass_block_top",grass);
        bank("grass_block_side",soil,grass,7,false);
        bank("grass_block_snow",soil,snow,7,true);
        save("podzol_top",litter);
        bank("podzol_side",soil,litter,6,false);
        save("dirt_path_top",path);
        bank("dirt_path_side",soil,path,4,false);
        save("hay_block_top",hay(true));
        save("hay_block_side",hay(false));
    }

    // Cutouts are composed in texture space, with y=31 at the foot of the plant.
    // The two tones on a blade meet at its tip, as on a little folded ribbon.
    private static void blade(Tile t,int x,int y,int dx,int height,int bend,int lo,int hi){
        // Both components of the curve must advance by at most one pixel per step.
        int steps=Math.max(2*Math.abs(dx),height+4*Math.abs(bend));
        int side=dx<0?-1:1;
        for(int i=0;i<=steps;i++){
            double u=i/(double)steps;
            int a=x+(int)Math.round(dx*u*u);
            int b=y-(int)Math.round(height*u+4*bend*u*(1-u));
            int c=blend(lo,hi,u);
            if(u<.73){
                if(Math.abs(dx)>height)t.put(a,b+1,light(c,-21));
                else t.put(a+side,b,light(c,-22));
            }
            t.put(a,b,c);
        }
    }
    private static Tile grass(){
        Tile t=new Tile(false);
        var r=new SplittableRandom(9216);
        int[][] tufts={{6,17},{22,18},{15,23},{26,14},{10,14},{18,11}};
        for(int[] tuft:tufts)for(int d:new int[]{-6,4,1,-3,6}){
            int h=tuft[1]-Math.abs(d)+roll(r,3);
            int top=Math.min(245,177+h*3+roll(r,15));
            blade(t,tuft[0]+roll(r,1),31,d+roll(r,1),h,r.nextInt(0,3),grey(96+roll(r,18)),grey(top));
        }
        return t;
    }
    private static void frond(Tile t,int x,int dx,int h,int reach,int tone){
        // A fine rachis with paired leaflets, shortening near the bent tip.
        int side=dx<0?-1:1;
        for(int i=0;i<h;i++){
            double u=i/(double)h;
            int a=x+(int)Math.round(dx*u*u);
            int b=31-i;
            int c=tone-44+(int)Math.round(77*u);
            if(i>2&&i%3==0){
                int length=(int)Math.ceil(reach*(1-.65*u*u));
                for(int sign:new int[]{-1,1}){
                    int up=sign==side&&Math.abs(dx)>6?-1:2;
                    int end=a+sign*length+(int)Math.round(dx*u*.14);
                    t.line(a,b+1,end-sign,b-up+1,grey(c-31));
                    t.line(a,b,end,b-up,grey(c+9));
                    t.put(end,b-up,grey(c+24));
                }
            }
            t.put(a,b,grey(c+17));
            if(i>0)t.put(x+(int)Math.round(dx*(i-.5)*(i-.5)/(h*h)),b,grey(c+5));
        }
    }
    private static Tile fern(){
        Tile t=new Tile(false);
        frond(t,14,-10,21,4,139);
        frond(t,18,9,20,5,150);
        frond(t,14,3,27,5,159);
        frond(t,12,-10,12,4,155);
        frond(t,19,11,13,4,164);
        frond(t,16,-5,17,4,178);
        return t;
    }
    private static Tile bush(){
        Tile t=new Tile(false);
        root(t,0x86532c, 16,31, 17,26, 14,23, 15,18, 14,12, 11,10);
        root(t,0xa56e38, 17,31, 18,26, 15,23, 16,18, 20,13, 20,9);
        root(t,0x966535, 16,25, 10,24, 6,19, 6,14, 4,12);
        root(t,0xa96e33, 10,24, 11,21, 9,18, 10,15);
        root(t,0x986338, 18,28, 23,22, 25,20, 24,16, 27,12);
        root(t,0xae7942, 22,23, 20,19, 21,17);
        root(t,0x985e31, 24,22, 27,21, 29,17);
        root(t,0xb07c40, 15,20, 13,17, 12,14);
        root(t,0xa16835, 5,19, 3,18, 2,16);
        for(int[] p:new int[][]{{3,12},{11,9},{19,9},{26,12},{9,16},{28,18},{20,17}}){
            t.put(p[0],p[1],0xd09950);
            t.put(p[0]+1,p[1]+1,0xbe823d);
        }
        return t;
    }
    private static Tile bloom(int kind){
        var t=new Tile(false);
        int y=switch(kind){case 0 -> 12;case 1 -> 10;case 2 -> 8;default -> 16;};
        int x=kind==2?18:14;
        t.line(15,31,x+2,21,0x455524);
        t.line(14,31,x+1,21,0x728236);
        t.line(x+2,21,x,y+2,0x52672d);
        t.line(x+1,21,x-1,y+3,0x849044);
        blade(t,14,30,-8,5,2,0x435424,0x8c9645);
        blade(t,15,31,9,6,2,0x374c24,0x839441);
        blade(t,15,30,3,6,2,0x48632c,0x9cab51);
        blade(t,16,25,-5,6,1,0x4c6229,0x90a24f);
        blade(t,x+1,22,6,4,1,0x637635,0x9dab5b);
        switch(kind){
            case 0 -> {
                // Pleated vermilion petals with a dark seed cup.
                int[] petal={0x472724,0x873026,0xb02f24,0xd04025,0xee6036,0xff9552};
                t.stamp(x-4,y-4,petal,"..43..43.",".44343454","342303442","332001332",
                    ".3332232.","..12221..","...111...");
                t.line(16,25,22,17,0x798738);
                t.stamp(20,14,petal,".43.","3432",".22.",".1..");
            }
            case 1 -> {
                int[] petal={0x897032,0xd58f2c,0xffdd54,0xbabad0,0xe5dfcb,0xfffae5};
                t.stamp(x-4,y-4,petal,"...55....",".5455.55.",".5554554.","..5422455",
                    "55421145.","34411444.",".44544543",".543.44..",".....3...");
                t.line(17,25,23,18,0x7c8f48);
                t.stamp(21,14,petal,".5.5.","54245","54144",".343.");
            }
            case 2 -> {
                int[] petal={0x2d356e,0x36498b,0x4264bc,0x6085d3,0x85b3ea,0xb3d8f5};
                t.stamp(x-4,y-3,petal,"..4.5.4..","43324234.","322313233",".2100012.",
                    ".1211121.","..12211..","...011...");
                t.line(x,23,10,16,0x6a833b);
                t.stamp(7,12,petal,".4.4.4","432323",".2001.",".1212.","..11..");
            }
            default -> {
                int[] petal={0x9f6424,0xd38722,0xe4ad25,0xfacb36,0xffde62,0xffed9b};
                t.stamp(x-4,y-4,petal,"...44.4..",".4534534.",".34233453","443212333",
                    ".3222332.","..21121..","...010...");
                t.line(16,28,22,22,0x758333);
                t.stamp(20,18,petal,".454.","43234","32221",".110.");
            }
        }
        return t;
    }

    private void plants()throws IOException{
        save("grass",grass());
        save("fern",fern());
        save("dead_bush",bush());
        save("poppy",bloom(0));
        save("oxeye_daisy",bloom(1));
        save("cornflower",bloom(2));
        save("dandelion",bloom(3));
    }

    private static void ear(Tile t,int x,int y,int lean,int tone){
        // Paired kernels taper into long, uneven barley awns.
        int[] husk={0x94682e,0xb78332,0xcf953e,0xe4b052,0xf0c86f,0xf9df91};
        for(int i=0;i<husk.length;i++)husk[i]=light(husk[i],tone);
        for(int i=0;i<6;i++){
            int a=x+lean*(i/4);
            t.put(a,y-i,husk[i/2+2]);
            int side=i%2==0?-1:1;
            t.put(a+side,y-i,husk[i<2?1:2]);
            t.put(a+side,y-i-1,husk[side<0?4:3]);
        }
        t.line(x+lean,y-5,x+lean*2,y-9,husk[5]);
        t.line(x-1,y-4,x+lean-2,y-7,husk[4]);
        t.line(x+1,y-3,x+lean+2,y-6,husk[3]);
    }
    private static Tile barley(int form){
        var t=new Tile(false);
        var r=new SplittableRandom(88426+form*113);
        // x, shoulder, tilt. Rear ears show between the lower heads of the foreground.
        int[][] heads=form==0?
            new int[][]{{3,13,1},{11,11,-1},{20,12,1},{29,15,-1},{7,17,1},{15,14,1},{25,18,-1},{18,20,-1}}:
            new int[][]{{5,11,1},{14,13,1},{22,10,-1},{28,12,1},{2,18,1},{9,16,-1},{18,15,-1},{26,19,-1}};
        for(int j=0;j<heads.length;j++){
            var p=heads[j];
            int x=p[0],y=p[1],lean=p[2],base=x-lean*2;
            int sun=roll(r,9)+(j<4?-6:3);
            for(int h=31;h>=y;h--){
                double u=(31-h)/(31.-y);
                int a=base+(int)Math.round(lean*2*u*u);
                int c=light(blend(0x7c612d,0xd2a14b,u),sun);
                t.put(a+1,h,light(c,-26));t.put(a,h,c);
            }
            blade(t,base,31,lean*5,7,2,0x806430,light(0xbc9343,sun));
            blade(t,base,28,-lean*5,10,1,0x8e7737,light(0xd7af59,sun));
            blade(t,x-lean,y+6,lean*4,6,1,0xa57e36,light(0xe3bc65,sun));
            ear(t,x,y,lean,sun);
        }
        return t;
    }
    private static Tile flax(int form){
        var t=new Tile(false);
        var r=new SplittableRandom(12492+form*113);
        int[][] heads=form==0?
            new int[][]{{4,10},{11,6},{20,9},{27,5},{8,15},{25,14},{16,12}}:
            new int[][]{{4,6},{13,10},{19,5},{27,9},{8,12},{17,16},{24,14}};
        for(int j=0;j<heads.length;j++){
            int x=heads[j][0],y=heads[j][1],d=((j+form)%2)*2-1,base=x-d*2;
            int sun=roll(r,9);
            for(int h=31;h>y;h--){
                double u=(31-h)/(31.-y);
                int a=base+(int)Math.round(d*2*u*u);
                int c=light(blend(0x4d5c2d,0x91a44b,u),sun);
                t.put(a,h,c);
                if(h>23)t.put(a+1,h,light(c,-19));
                if(h>y+4&&h%4==j%4){
                    int side=h%8<4?1:-1;
                    blade(t,a,h,3*side,4,1,c,light(c,32));
                }
            }
            if(j<4){
                t.line(x-d,y+6,x-3*d,y+3,0x83923f);
                t.put(x-3*d,y+2,0x91a545);
                t.put(x-3*d,y+1,0xbac167);
            }
        }
        for(int j=0;j<heads.length;j++){
            int x=heads[j][0],y=heads[j][1];
            int[] petal={0x435a9b,0x5778bc,0x6894d5,0x99b9ef,0xc4dcfc,0xffdf86};
            int sun=roll(r,9);
            for(int i=0;i<5;i++)petal[i]=light(petal[i],sun);
            if((form+j)%3==0)t.stamp(x-2,y-2,petal,"..3..",".343.","23532",".101.","..1..");
            else if((form+j)%3==1)t.stamp(x-2,y-2,petal,".3.4.","34233",".251.",".121.","10.01");
            else t.stamp(x-2,y-2,petal,"..42.","3.32.","23532",".141.",".1.0.");
        }
        return t;
    }
    // MC 1.20.1 picks its transparent-pixel reducer for the entire sprite
    // when even one texel is zero-alpha. Keep gaps below the mipped cutout
    // threshold (128) but carry nearby paint into the RGB of distant mips.
    private static void matte(BufferedImage image){
        int w=image.getWidth(),h=image.getHeight();
        int[] paint=image.getRGB(0,0,w,h,null,0,w);
        for(int i=0;i<paint.length;i++)if((paint[i]>>>24)==0){
            int best=Integer.MAX_VALUE,source=-1;
            for(int j=0;j<paint.length;j++)if((paint[j]>>>24)==255){
                int dx=i%w-j%w,dy=i/w-j/w,distance=dx*dx+dy*dy;
                if(distance<best){best=distance;source=j;}
            }
            if(source<0)throw new IllegalStateException("Empty crop sheet");
            image.setRGB(i%w,i/w,0x01000000|(paint[source]&0xffffff));
        }
    }
    public static void main(String[] args)throws IOException{
        if(args.length!=1)throw new IllegalArgumentException("Expected a resource pack root");
        var art=new MeadowArt(Path.of(args[0]));
        art.terrain();
        art.plants();
        // block/crop maps the complete sheet over four planes, beginning 1/16
        // below grade. Both variants are mature crops on non-ticking blocks.
        for(int form=0;form<2;form++){
            Tile grain=barley(form),linen=flax(form);
            matte(grain.img);matte(linen.img);
            art.save(art.local,"barley"+form,grain);
            art.save(art.local,"flax"+form,linen);
        }
        System.out.println("MeadowArt wrote "+art.count+" textures and three road model variants.");
    }
}
