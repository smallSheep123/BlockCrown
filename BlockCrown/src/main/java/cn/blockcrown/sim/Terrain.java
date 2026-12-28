package cn.blockcrown.sim;

import java.util.*;

/**
 * Single projection for the whole game. A strategic integer is the centre of a survey square.
 * The centre of a Minecraft column (x+.5,z+.5) maps to its precise fractional survey position.
 */
public final class Terrain {
    private Terrain() {}
    public static final int W=576, H=432, SCALE=32, SEA=52, LOW=-64, DEPTH=640;
    public static final int PLAIN=0, FOREST=1, HIGH=2, WATER=3, BRIDGE=4, SAND=5, ROAD=6;
    // The old survey origin stays put when the chart gains eastern and southern sheets.
    private static final int ORIGIN_X=192,ORIGIN_Z=144;
    public static final int MIN_X=-ORIGIN_X*SCALE-SCALE/2, MAX_X=MIN_X+W*SCALE-1;
    public static final int MIN_Z=-ORIGIN_Z*SCALE-SCALE/2, MAX_Z=MIN_Z+H*SCALE-1;
    private static final String[] NAMES={"草原","林地","山地","水域","石桥","旱原","驿道"};
    private static final double[] SPEED={1,.76,.52,0,1.15,.88,1.22};
    public static String name(int t){return t>=0 && t<NAMES.length?NAMES[t]:"边界";}
    public static boolean valid(int x,int y){return x>=0&&y>=0&&x<W&&y<H;}
    public static boolean inside(int x,int z){return x>=MIN_X && x<=MAX_X && z>=MIN_Z && z<=MAX_Z;}
    public static int blockX(double x){return (int)Math.round((x-ORIGIN_X)*SCALE);}
    public static int blockZ(double y){return (int)Math.round((y-ORIGIN_Z)*SCALE);}
    public static double gridX(int x){return ORIGIN_X+x/(double)SCALE;}
    public static double gridY(int z){return ORIGIN_Z+z/(double)SCALE;}
    public static int cellX(int x){return Math.floorDiv(x-MIN_X,SCALE);}
    public static int cellY(int z){return Math.floorDiv(z-MIN_Z,SCALE);}
    public static double speed(int t){return SPEED[t];}
    public static int at(long seed,int x,int y){return valid(x,y)?atlas(seed).kind(x,y):WATER;}

    // The integrated server, world-generation workers and the map renderer share immutable data.
    // Only the pathfinder's scratch space is thread-local.
    private static volatile Atlas current;
    private static final ThreadLocal<Finder> FIND=ThreadLocal.withInitial(Finder::new);
    public static Atlas atlas(long seed){
        Atlas a=current;
        if(a!=null&&a.seed==seed)return a;
        synchronized(Terrain.class){
            if(current==null||current.seed!=seed)current=new Atlas(seed);
            return current;
        }
    }
    static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }
    public static int hash(long seed,int x,int z){
        return (int)(mix(seed+x*0x9e3779b97f4a7c15L+z*0x632be59bd9b4e019L)>>>33);
    }
    public static double noise(long seed,double x,double z,double span){
        double a=x/span,b=z/span;
        int i=(int)Math.floor(a),j=(int)Math.floor(b);
        double u=smooth(a-i),v=smooth(b-j);
        return ((1-v)*((1-u)*hash(seed,i,j)+u*hash(seed,i+1,j))
                +v*((1-u)*hash(seed,i,j+1)+u*hash(seed,i+1,j+1)))*0x1.0p-31;
    }
    /** Keep the rock and snow lines continuous across the last loaded chunk.
     * Noise is in [0,1], so most lowland samples need no noise evaluation. */
    public static boolean bareRock(int x,int z,int y){
        return y>198&&(y>=246||y>198+noise(73,x,z,19)*48);
    }
    public static boolean alpineSnow(int x,int z,int y){
        return y>264&&(y>=311||y>264+noise(177,x,z,29)*47);
    }
    static double smooth(double x){return x<=0?0:x>=1?1:x*x*(3-2*x);}
    static double lerp(double a,double b,double t){return a+(b-a)*t;}
    static double sq(double t){return t*t;}

    public static List<Integer> route(long seed,int sx,int sy,int tx,int ty){
        if(!valid(sx,sy)||!valid(tx,ty))return new ArrayList<>();
        return atlas(seed).find(sx+sy*W,tx+ty*W);
    }
    public static final class Atlas {
        public final long seed;
        private final byte[] tiles=new byte[W*H], land=new byte[W*H];
        private final float[] height=new float[W*H], wet=new float[W*H];
        // Each bit connects the square centre to one of the eight neighbouring road nodes.
        private final short[] links=new short[W*H], closed=new short[W*H];
        private final byte[] local=new byte[W*H];
        private final float[] hubs=new float[Realm.PLACES.length];
        private final Grade[] slopes=new Grade[Realm.PLACES.length];
        private final int[] basin=new int[W*H];
        private final Map<Long,List<Integer>> cache=new LinkedHashMap<>(180,.75f,true){
            @Override protected boolean removeEldestEntry(Map.Entry<Long,List<Integer>> e){return size()>1024;}
        };
        private final int[] spans=new int[H];
        private final FerryPlan cliff,sail;
        public FerryPlan ferry(int site){
            return site==FerryPlan.CLIFF?cliff:site==FerryPlan.SAIL?sail:null;
        }
        public static final int[] FORDS={49,96,143,196,233,314,376};
        private Atlas(long seed){
            this.seed=seed;
            Arrays.fill(local,(byte)-1);
            for(int j=0;j<Realm.PLACES.length;j++){
                Realm.Place p=Realm.PLACES[j];
                for(int y=p.y()-6;y<=p.y()+6;y++)for(int x=p.x()-6;x<=p.x()+6;x++)
                    if(valid(x,y))local[x+y*W]=(byte)j;
            }
            for(int y:FORDS)spans[y]=(int)Math.round(channel(y));
            for(int y=0;y<H;y++)for(int x=0;x<W;x++)survey(x,y);
            for(int i=0;i<Realm.PLACES.length;i++){
                Realm.Place p=Realm.PLACES[i];
                hubs[i]=Math.max(SEA+10,Math.min(352,Math.round(height[p.x()+p.y()*W])));
                // Leave enough road run-out to reach a fixed bridge deck at a quarter grade,
                // even from an exceptionally steep seed. Reserve the terminal slopes at both ends.
                for(int y:FORDS){
                    double run=Math.hypot(p.x()-spans[y],p.y()-y)-8;
                    hubs[i]=Math.min(hubs[i],SEA+5+(int)Math.floor(7.5*run));
                }
                // Estimate aspect from the unmodified watershed, before engineering any roads.
                int k=p.x()+p.y()*W;
                double east=height[k+3]-height[k-3]+.5*(height[k+1]-height[k-1]);
                double south=height[k+W*3]-height[k-W*3]+.5*(height[k+W]-height[k-W]);
                if(i==HarbourPlan.SITE){
                    // A coastal spur faces its inlet. The surrounding watershed still determines
                    // the higher bank and the rise from the water to the upper town.
                    double lift=noise(seed+328,p.x(),p.y(),9);
                    hubs[i]=SEA+17+Math.round((float)(lift*3));
                    double camber=Math.copySign(.027+.019*Math.min(1,Math.abs(east)/58.),east);
                    slopes[i]=new Grade(camber,-.127-.028*lift,-1,true);
                    continue;
                }
                double len=Math.max(.0001,Math.hypot(east,south));
                double incline=.104+.107*Math.min(1,len/126.);
                if(len<1.2){double a=hash(seed,p.x(),p.y())*.001;east=Math.cos(a); south=Math.sin(a);len=1;}
                slopes[i]=new Grade(east*incline/len,south*incline/len,(hash(seed+322,i,88)%2==0?1:-1),p.town());
            }
            for(int y=0;y<H;y++)for(int x=0;x<W;x++) {
                int k=x+y*W,id=local[k];
                if(id>=0&&(id!=HarbourPlan.SITE||wet[k]>0)){
                    Realm.Place p=Realm.PLACES[id];
                    double r=Math.hypot(x-p.x(),y-p.y());
                    double radius=p.town()?4.45:3.3;
                    double h=localGrade(id,(x-p.x())*SCALE,(y-p.y())*SCALE);
                    height[k]=(float)lerp(h,height[k],smooth((r-radius)/2.8));
                    if(r<radius+1){
                        tiles[k]=PLAIN;
                        if(id!=HarbourPlan.SITE)wet[k]=Math.max(12,wet[k]);
                    }
                }
                land[k]=tiles[k];
            }
            planGates();
            components();
            // Small shoals can appear at the intersection of two noisy coastlines.
            // Give every selectable tile a path back to the mainland. Never silently
            // remove a settlement from its own district if the river survey changes.
            int mainland=basin[Realm.PLACES[0].x()+W*Realm.PLACES[0].y()];
            for(var place:Realm.PLACES)if(basin[place.x()+W*place.y()]!=mainland)
                throw new IllegalStateException("Isolated place "+place.name()+" on "+seed);
            for(int k=0;k<basin.length;k++)if(basin[k]!=0&&basin[k]!=mainland){
                basin[k]=0;land[k]=tiles[k]=WATER;height[k]=SEA-2;wet[k]=-.55f;
            }
            for(int[] edge:Realm.ROUTES) {
                var a=Realm.PLACES[edge[0]];var b=Realm.PLACES[edge[1]];
                pave(a.x()+a.y()*W,b.x()+b.y()*W);
            }
            int[][] endpoints={{8,16},{1,19},{11,4},{15,21},{3,7},{44,40},{43,37}};
            for(int n=0;n<FORDS.length;n++){
                int y=FORDS[n],centre=spans[y]+y*W;
                for(int site:endpoints[n]){
                    var p=Realm.PLACES[site];
                    pave(centre,p.x()+p.y()*W);
                }
            }
            // Lay the last leg of the quay road even when all long-distance traffic
            // approaches from the north. Its last node is dry in all worlds.
            var port=Realm.PLACES[HarbourPlan.SITE];
            int centre=port.x()+port.y()*W;
            pave(centre,centre+3*W);
            gradeRoads();
            cliff=new FerryPlan(this,FerryPlan.CLIFF);
            sail=new FerryPlan(this,FerryPlan.SAIL);
        }
        // A strategic road must meet the physical gate square on its axis. Otherwise a
        // diagonal to a plaza cuts through corner towers in the continuous 3D view.
        private void planGates(){
            for(var p:Realm.PLACES){
                int radius=p.town()?3:1;
                for(int i=-radius;i<=radius;i++)for(int j=-radius;j<=radius;j++){
                    int k=p.x()+i+(p.y()+j)*W;
                    for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                        if(dx==0&&dz==0)continue;
                        if(!lane(p.town(),i,j,i+dx,j+dz))
                            closed[k]|=(short)(1<<((dz+1)*3+dx+1));
                    }
                }
            }
        }
        private static boolean lane(boolean town,int x,int z,int nx,int nz){
            int a=Math.max(Math.abs(x),Math.abs(z)),b=Math.max(Math.abs(nx),Math.abs(nz));
            boolean axis=x==0&&nx==0||z==0&&nz==0;
            if(!town)return a!=0&&b!=0||axis&&Math.max(z,nz)<=0; // the mill lies south of the square
            if(Math.min(a,b)>=3)return true;
            if(Math.max(a,b)<=1)return x==nx||z==nz;
            if(axis)return true;
            // Non-gate outer nodes can still be destinations from outside, never shortcuts.
            if(Math.min(a,b)==2&&Math.max(a,b)==3){
                if(a==2&&x*z==0||b==2&&nx*nz==0)return false;
                if(Math.abs(x)==Math.abs(z)||Math.abs(nx)==Math.abs(nz))
                    return Math.abs(x)==Math.abs(z)&&Math.abs(nx)==Math.abs(nz);
                return x==nx||z==nz;
            }
            return false;
        }
        private void pave(int pos,int to){
            for(int target:FIND.get().route(this,pos,to)){
                int dx=target%W-pos%W,dy=target/W-pos/W;
                links[pos]|=(short)(1<<((dy+1)*3+dx+1));
                links[target]|=(short)(1<<((1-dy)*3+1-dx));
                if(tiles[pos]!=BRIDGE)tiles[pos]=ROAD;
                if(tiles[target]!=BRIDGE)tiles[target]=ROAD;
                pos=target;
            }
        }
        // A hill town has one small market square. Outside it the bed follows the original
        // downhill direction and a convex spur. Only the bridge of each gate and the drums
        // of the towers get a pad. The four curtain walls retain their longitudinal slope.
        private record Grade(double east,double south,int bend,boolean town) {
            private static double engineer(double v,boolean parallel){
                double a=Math.abs(v);
                if(parallel&&a<39)return v*smooth((a-16)/23.);
                double lock=smooth((a-39)/14.)*(1-smooth((a-67)/19.));
                return Math.copySign(lerp(a,Realm.WALL,lock),v);
            }
            double at(double dx,double dz){
                double x=dx,z=dz;
                if(town){
                    double w=smooth((Math.max(Math.abs(dx),Math.abs(dz))-39)/14.);
                    x=lerp(dx,engineer(dx,Math.abs(dx)<Math.abs(dz)),w);
                    z=lerp(dz,engineer(dz,Math.abs(dz)<Math.abs(dx)),w);
                }
                double r=Math.hypot(x,z);
                double across=(x*south-z*east)*5;
                double spur=bend*(town?3.65:1.9)*Math.cos(across/(town?21:14.))*smooth((r-8)/39.);
                // Cap the extrapolated incline on the approach to the next watershed.
                double approach=Math.min(1,82/Math.max(1,r));
                return (x*east+z*south)*smooth((r-9)/17.)*approach+spur;
            }
        }
        private double localGrade(int id,int x,int z) {
            double y=Math.max(SEA+2,hubs[id]+slopes[id].at(x,z));
            return id==HarbourPlan.SITE?HarbourPlan.bench(y,x,z):y;
        }
        private void gradeRoads(){
            // Set a valley floor under roads that begin high on a mountainside. Propagate lower
            // and upper grade bounds in both directions before cutting any rock.
            float[] min=new float[W*H];
            int[] roads=new int[W*H];
            int count=0;
            for(int k=0;k<W*H;k++)if(links[k]!=0){
                roads[count++]=k;
                if(land[k]==BRIDGE)min[k]=height[k];
                else if(local[k]>=0&&distanceToSite(k%W,k/W,local[k])<=(Realm.PLACES[local[k]].town()?4.45:3.3)) {
                    min[k]=height[k];
                }
                else min[k]=SEA+1;
            }
            for(int pass=0;pass<75;pass++){
                boolean changed=false;
                for(int n=0;n<count;n++){
                    int k=roads[pass%2==0?n:count-1-n];
                    for(int m=links[k];m!=0;m&=m-1){
                        int bit=Integer.numberOfTrailingZeros(m),dx=bit%3-1,dy=bit/3-1;
                        int next=k+dx+dy*W;
                        float step=dx*dy==0?8:11;
                        float lo=Math.max(min[k],min[next]-step);
                        float hi=Math.max(lo,Math.min(height[k],height[next]+step));
                        if(lo!=min[k]||hi!=height[k])changed=true;
                        min[k]=lo;height[k]=hi;
                    }
                }
                if(!changed)break;
            }
        }
        private double channel(double y){
            return 191+9*Math.sin(y*.060)+5*Math.sin(y*.126+.29)+8*(noise(seed+55,0,y,17)-.5);
        }
        public int crossingX(int y){return y>=0&&y<H?spans[y]:0;}
        private double distanceToSite(int x,int y,int id){
            var p=Realm.PLACES[id];return Math.hypot(x-p.x(),y-p.y());
        }
        private static double bell(double f){return f<-3||f>3?0:Math.exp(-f*f);}
        /**
         * Survey a chain of basins by tracing its deepest channels. Each triple is a
         * chart coordinate and the half-width there. Narrow inlets join broader water
         * without holes in the middle or radial noise spiking out of the shore.
         */
        private static final class Basin {
            private record Reach(double x,double y,double width,double ux,double uy,
                                 double length,double taper,double shift) {
                double distance(double a,double b){
                    double dx=a-x,dy=b-y,along=dx*ux+dy*uy,cross=Math.abs(dx*uy-dy*ux);
                    // Nearest point on a taper lies a little towards its wider end.
                    double u=Math.min(length,Math.max(0,along+cross*shift));
                    return Math.sqrt(sq(along-u)+sq(cross))-(width+u*taper);
                }
            }
            private final Reach[] spans;
            private final int salt;
            private int minX=W,minY=H,maxX,maxY;
            Basin(int salt,int[]... arms){
                this.salt=salt;
                var parts=new ArrayList<Reach>();
                for(int[] arm:arms)for(int i=0;i<arm.length;i+=3){
                    int x=arm[i],y=arm[i+1],radius=arm[i+2];
                    int pad=radius+14; // include the dry beach, its slopes and the meander
                    minX=Math.min(minX,x-pad);maxX=Math.max(maxX,x+pad);
                    minY=Math.min(minY,y-pad);maxY=Math.max(maxY,y+pad);
                    if(i==0)continue;
                    double dx=x-arm[i-3],dy=y-arm[i-2],len=Math.hypot(dx,dy);
                    double taper=(radius-arm[i-1])/len;
                    if(!(Math.abs(taper)<1))throw new IllegalArgumentException("Invalid lake reach");
                    parts.add(new Reach(arm[i-3],arm[i-2],arm[i-1],dx/len,dy/len,
                        len,taper,taper/Math.sqrt(1-taper*taper)));
                }
                spans=parts.toArray(Reach[]::new);
            }
            double distance(long seed,int x,int y){
                if(x<minX||x>maxX||y<minY||y>maxY)return 99;
                // Bend the whole shoreline gently. The channel remains connected
                // across seeds, while its high-water line is unique to the valley.
                double a=x+3.6*(noise(seed+salt,x,y,9)-.5);
                double b=y+3.2*(noise(seed+salt+977,x,y,8)-.5);
                double d=99;
                for(var part:spans)d=join(d,part.distance(a,b),2.6);
                return d+1.1*(noise(seed+salt+555,x,y,4.5)-.5);
            }
        }
        // Ice scours a forked trough. The old eastern rift opens into a crooked
        // fjord protected by the spur below the hunters' village.
        private static final Basin ICE=new Basin(6,
            new int[]{468,72,3, 477,72,6, 486,68,7, 498,66,4, 502,62,2},
            new int[]{484,70,5, 492,77,3});
        private static final Basin RIFT=new Basin(96,
            new int[]{380,112,5, 371,126,9, 374,138,13, 381,151,9, 373,168,11, 369,182,3},
            new int[]{373,136,8, 361,143,6, 353,142,2},
            new int[]{380,153,6, 391,148,3});
        // A narrow mouth, two sheltered roadsteads and a headland between them.
        // The surveyed approach below the harbour gates is cut separately.
        private static final Basin GULF=new Basin(89,
            new int[]{469,192,4, 484,198,12, 498,202,10, 516,198,16, 535,194,11, 556,197,18, 573,191,21},
            new int[]{486,199,8, 490,211,6, 497,216,3},
            new int[]{547,200,10, 540,214,6});
        private static final Basin STRAIT=new Basin(55,
            new int[]{348,258,4, 360,251,10, 377,245,15, 394,251,11, 407,258,14, 423,254,7, 431,246,3},
            new int[]{373,247,9, 366,236,6, 369,229,3},
            new int[]{382,248,10, 378,262,8, 382,272,4},
            new int[]{402,255,7, 411,241,6, 408,234,3});
        private static final Basin MARSH=new Basin(72,
            new int[]{217,278,4, 227,271,9, 241,274,10, 254,282,6, 266,280,3},
            new int[]{246,275,6, 255,267,4, 264,265,2});
        private static final Basin POOL=new Basin(83,
            new int[]{61,282,3, 69,276,6, 77,274,8, 88,279,6, 100,277,3},
            new int[]{81,278,5, 86,287,3});
        // The salt flats wrap around a narrow finger of dry rock in the south.
        private static final Basin SALT=new Basin(70,
            new int[]{373,377,4, 386,382,10, 397,378,14, 412,368,12, 433,369,11, 448,382,4},
            new int[]{425,371,8, 420,384,7, 409,389,3},
            new int[]{416,366,7, 427,355,3});
        private static final Basin POND=new Basin(119,
            new int[]{47,173,2, 54,170,6, 60,173,4, 65,172,2},
            new int[]{59,171,3, 61,165,2});
        private static final Basin LAKE=new Basin(127,
            new int[]{315,102,3, 310,109,7, 313,119,6, 307,126,3},
            new int[]{311,117,5, 302,115,3});
        // Coastal channels enter obliquely. Sheltered spits and broad mouths
        // interrupt the long beaches, without adding any islands or one-tile gaps.
        private static final Basin EASTERN_BAYS=new Basin(801,
            new int[]{574,32,14, 559,31,8, 546,21,4},
            new int[]{573,101,12, 558,99,8, 554,88,5, 546,80,2},
            new int[]{572,265,16, 554,272,13, 543,277,9, 533,271,4},
            new int[]{572,357,13, 553,348,8, 536,353,4, 530,346,2});
        private static final Basin SOUTHERN_BAYS=new Basin(852,
            new int[]{79,432,17, 67,412,14, 53,403,7, 47,394,3},
            new int[]{242,434,17, 242,412,13, 224,401,7, 226,394,3},
            new int[]{469,435,14, 477,411,17, 486,395,12, 504,398,7, 511,407,3},
            new int[]{486,394,7, 480,379,3});
        private static final Basin WESTERN_BAY=new Basin(892,
            new int[]{0,364,11, 21,356,8, 26,346,3});
        private static double join(double a,double b,double span){
            double blend=Math.max(0,1-Math.abs(a-b)/span);
            return Math.min(a,b)-span*.25*blend*blend;
        }
        private double ocean(int x,int y){
            double west=x-4-9*noise(seed,0,y,23)-14*bell((y-162)/26.);
            if(y>240)west-=12*bell((y-268)/11.)+7*bell((y-320)/7.)+5*bell((y-369)/14.);
            if(x<50&&y>324)west=join(west,WESTERN_BAY.distance(seed,x,y),5);
            double east=W-8-x-9*noise(seed,117,y,19);
            if(x>496){
                east-=6*bell((y-68)/12.)+13*bell((y-161)/13.)+10*bell((y-225)/9.)+
                    8*bell((y-302)/10.)+6*bell((y-336)/17.)+11*bell((y-399)/7.)+
                    4.1*(noise(seed+889,14,y,7)-.5);
                east=join(east,EASTERN_BAYS.distance(seed,x,y),6);
            }
            double south=H-10-y;
            if(y>350){
                south-=4*Math.sin(x*.043)+6*(noise(seed+18,x,0,14)-.5)+
                    12*bell((x-19)/9.)+7*bell((x-110)/13.)+12*bell((x-176)/13.)+
                    10*bell((x-264)/10.)+10*bell((x-316)/9.)+16*bell((x-375)/14.)+
                    8*bell((x-419)/11.)+17*bell((x-507)/12.)+6*bell((x-547)/8.)+
                    3.4*(noise(seed+901,x,23,6)-.5);
                south=join(south,SOUTHERN_BAYS.distance(seed,x,y),7);
            }
            return join(Math.min(west,east),south,14);
        }
        private void survey(int x,int y) {
            int k=x+y*W;
            double bend=channel(y);
            double width=1.10+9*bell((y-81)/9.)+5*bell((y-165)/7.)+17*bell((y-266)/14.);
            double water=Math.abs(x-bend)-width;
            double pond=POND.distance(seed,x,y),lake=LAKE.distance(seed,x,y);
            double openSea=ocean(x,y);
            if(x>326||y>233){
                if(x>326){
                    openSea=Math.min(openSea,ICE.distance(seed,x,y));
                    openSea=Math.min(openSea,RIFT.distance(seed,x,y));
                    openSea=join(openSea,GULF.distance(seed,x,y),7);
                    openSea=Math.min(openSea,STRAIT.distance(seed,x,y));
                    openSea=Math.min(openSea,SALT.distance(seed,x,y));
                }
                if(y>233){
                    openSea=Math.min(openSea,MARSH.distance(seed,x,y));
                    openSea=Math.min(openSea,POOL.distance(seed,x,y));
                }
                Realm.Place port=Realm.PLACES[HarbourPlan.SITE];
                if(Math.abs(x-port.x())<28&&y>port.y()-16&&y<port.y()+41)
                    openSea=Math.min(openSea,HarbourPlan.inlet(x-port.x(),y-port.y()));
            }
            double dist=Math.min(openSea,Math.min(lake,Math.min(pond,water)));
            double shore=openSea;
            int ford=-1;
            for(int v:FORDS){
                if(Math.abs(v-y)>5 || Math.abs(spans[v]-x)>8)continue;
                double a=smooth((5-Math.abs(v-y))/3.);
                dist=lerp(dist,Math.abs(x-spans[v])-1.08,a);
                if(y==v&&Math.abs(spans[v]-x)<=2)ford=v;
            }
            wet[k]=(float)dist;
            if(dist<=0) {
                height[k]=(float)(SEA-Math.min(81,1.1+Math.min(-dist*7,24)+Math.max(0,-dist-4)*2.5));
                tiles[k]=WATER;
            } else {
                double ox=(noise(seed+891,x,y,21)-.5)*11,oy=(noise(seed+117,x,y,19)-.5)*9;
                double u=x+ox,v=y+oy;
                double spine=bell((v-22-8*Math.sin(u*.038))/15.)*.83;
                spine+=.91*bell((u-103-19*Math.sin(v*.051))/12.)*bell((v-92)/93.);
                spine+=.84*bell((u-294-17*Math.sin(v*.058))/13.)*bell((v-146)/101.);
                spine+=.67*bell((v-188-9*Math.sin(u*.066))/11.)*bell((u-88)/88.);
                spine+=.62*bell((v-60-13*Math.sin(u*.041))/12.)*bell((u-270)/98.);
                if(x>=330||y>=248){
                    double frost=smooth((u-330)/84)*smooth((146-v)/65);
                    double basin=smooth((v-246)/55);
                    spine+=frost*(.32+bell((v-62-16*Math.sin(u*.067))/11.)*.65);
                    spine+=basin*(.88*bell((u-326-22*Math.sin(v*.063))/12.)+.58*bell((v-326-24*Math.cos(u*.044))/14.));
                    spine+=smooth((u-342)/35)*.59*bell((u-416-16*Math.sin(v*.05))/14.)*bell((v-180)/88.);
                }
                double broad=noise(seed+799,u,v,34),detail=noise(seed+558,x,y,4);
                double ridge=1-Math.abs(2*noise(seed+56,u,v,11)-1);
                double ridge2=1-Math.abs(2*noise(seed+144,x,y,4.5)-1);
                double mountain=Math.min(1.32,spine+smooth((broad-.47)*3)*.68);
                double hills=11+43*noise(seed+19,x,y,16)+22*noise(seed+381,x,y,7)+10*detail;
                double lift=mountain*(43+151*ridge*ridge+51*ridge2+59*broad+30*detail);
                double verge=Math.min(.99,smooth(dist/8.));
                double above=Math.min(442,(hills+lift)*verge+Math.min(15,dist*4)*(1-verge));
                if(dist<2)above=Math.min(above,3.3*dist+1);
                // Granite spurs frame the upper valley beyond the starting village.
                above+=58*bell((x-75.5)/2.2)*bell((y-151.2)/1.9)+44*bell((x-68.4)/2.6)*bell((y-151.6)/2.1);
                if(ford!=-1)above=5;
                height[k]=(float)(SEA+Math.max(1,Math.min(452,above)));
                double trees=noise(seed+71,x,y,9)*.60+noise(seed+41,x,y,4)*.26+noise(seed+543,x,y,29)*.14;
                boolean dune=y>=278&&x>209&&trees<.68;
                boolean woods=trees>.535||x<177&&y>=278&&trees>.39;
                tiles[k]=(byte)(above>143?HIGH:shore<1.1||dune||y>190&&y<279&&trees<.39?SAND:woods?FOREST:PLAIN);
            }
            if(ford!=-1){tiles[k]=BRIDGE;height[k]=SEA+5;}
        }
        public int kind(int x,int y){return valid(x,y)?tiles[x+y*W]:WATER;}
        public int land(int x,int y){return valid(x,y)?land[x+y*W]:WATER;}
        public int grade(int id){return (int)hubs[id];}
        public boolean furrowsAlongZ(int id){return Math.abs(slopes[id].east)>Math.abs(slopes[id].south);}
        public boolean hasRoad(int x,int y){return valid(x,y)&&links[x+y*W]!=0;}
        public int connections(int x,int y){return valid(x,y)?links[x+y*W]:0;}
        public float node(int x,int y){return valid(x,y)?height[x+y*W]:SEA-17;}
        private void components(){
            int[] q=new int[W*H];
            int group=0;
            for(int n=0;n<W*H;n++){
                if(basin[n]!=0||tiles[n]==WATER)continue;
                int end=1;
                basin[n]=++group;q[0]=n;
                for(int j=0;j<end;j++){
                    int k=q[j];
                    for(int d=0;d<4;d++){
                        int a=k+(d==0?-1:d==1?1:d==2?-W:W);
                        if(a<0||a>=W*H||basin[a]!=0||tiles[a]==WATER)continue;
                        if(d<2&&a/W!=k/W||d>=2&&(tiles[a]==BRIDGE||tiles[k]==BRIDGE))continue;
                        basin[a]=group;q[end++]=a;
                    }
                }
            }
        }
        public boolean connected(int x,int y){
            return valid(x,y)&&basin[x+y*W]==basin[Realm.PLACES[0].x()+W*Realm.PLACES[0].y()];
        }
        private List<Integer> find(int start,int goal){
            if(basin[start]==0||basin[start]!=basin[goal])return new ArrayList<>();
            long key=((long)start<<32)|goal;
            synchronized(cache){
                var found=cache.get(key);
                if(found!=null)return new ArrayList<>(found);
            }
            var path=FIND.get().route(this,start,goal);
            if(path.size()>15)synchronized(cache){cache.put(key,List.copyOf(path));}
            return path;
        }
        public int place(int x,int z){
            int i=cellX(x),j=cellY(z);
            return valid(i,j)?local[i+j*W]:-1;
        }
        private static double bilinear(float[] f,int k,double a,double b){
            return lerp(lerp(f[k],f[k+1],a),lerp(f[k+W],f[k+W+1],a),b);
        }
        private double interpolate(float[] f,double x,double y,boolean rounded){
            x=Math.max(0,Math.min(W-1.00001,x));
            y=Math.max(0,Math.min(H-1.00001,y));
            int i=(int)x,j=(int)y;
            double a=x-i,b=y-j;
            if(rounded){a=lerp(a,smooth(a),.5);b=lerp(b,smooth(b),.5);}
            return bilinear(f,i+j*W,a,b);
        }
        public double water(double x,double y){return interpolate(wet,x,y,false);}
        public double surface(double x,double y){
            double h=interpolate(height,x,y,true);
            double d=water(x,y);
            if(d<=0)return Math.max(LOW+10,Math.min(SEA-1,SEA+d*6.4-1));
            return Math.max(SEA+1,Math.min(h,SEA+1+d*8+d*d*3));
        }
        public double roadDistance(int x,int z) {
            int i=cellX(x),j=cellY(z);
            if(!valid(i,j))return 99;
            int k=i+j*W;
            double u=x-blockX(i),v=z-blockZ(j),best=1e6;
            if(tiles[k]==BRIDGE&&Math.abs(v)<=9)best=v*v;
            for(int m=links[k];m!=0;m&=m-1){
                int bit=Integer.numberOfTrailingZeros(m),dx=bit%3-1,dz=bit/3-1;
                double t=Math.max(0,(u*dx+v*dz)/(dx*dx+dz*dz));
                best=Math.min(best,sq(u-t*dx)+sq(v-t*dz));
            }
            // The far side of a diagonal crosses the corner shared by four squares.
            if(Math.abs(u)+Math.abs(v)>17 && i>0&&j>0&&i<W-1&&j<H-1){
                int sx=u>=0?1:-1,sz=v>=0?1:-1;
                int bit=(sz+1)*3+1-sx;
                if((links[k+sx]&(1<<bit))!=0) best=Math.min(best,sq(SCALE-Math.abs(u)-Math.abs(v))*.5);
            }
            return Math.sqrt(best);
        }
        public boolean bridge(int x,int z){
            int j=cellY(z);
            return j>=0&&j<H&&spans[j]>0&&Math.abs(x-blockX(spans[j]))<=SCALE*2&&Math.abs(z-blockZ(j))<=4;
        }
        public double roadY(int x,int z){
            int i=cellX(x),j=cellY(z);
            if(!valid(i,j))return SEA;
            int k=i+j*W;
            double u=x-blockX(i),v=z-blockZ(j),best=1e6,h=height[k];
            if(bridge(x,z))return SEA+5;
            for(int m=links[k];m!=0;m&=m-1){
                int bit=Integer.numberOfTrailingZeros(m),dx=bit%3-1,dz=bit/3-1;
                double t=Math.max(0,(u*dx+v*dz)/(dx*dx+dz*dz));
                double d=sq(u-t*dx)+sq(v-t*dz);
                if(d<best){best=d;h=lerp(height[k],height[k+dx+dz*W],t/SCALE);}
            }
            if(Math.abs(u)+Math.abs(v)>17&&i>0&&j>0&&i<W-1&&j<H-1){
                int sx=u>=0?1:-1,sz=v>=0?1:-1;
                int bit=(sz+1)*3+1-sx;
                if((links[k+sx]&(1<<bit))!=0&&sq(SCALE-Math.abs(u)-Math.abs(v))*.5<best)
                    h=lerp(height[k+sx],height[k+sz*W],(SCALE-Math.abs(u)+Math.abs(v))/(2*SCALE));
            }
            return Math.max(SEA+1,h);
        }
        /** Farm layout shared by the block painter and the distant surface. Roads always win. */
        public int crop(int x,int z,Column c){
            FerryPlan ford=ferry(c.site);
            if(ford!=null&&ford.apron(x,z))return 0;
            return originalCrop(x,z,c);
        }
        public int originalCrop(int x,int z,Column c){
            if(c.site<0||c.span||c.road<=5||c.bed<=SEA+2||bareRock(x,z,c.bed))return 0;
            var p=Realm.PLACES[c.site];
            int dx=x-p.bx(),dz=z-p.bz();
            if(c.site==HarbourPlan.SITE&&HarbourPlan.district(dx,dz))return 0;
            if(Math.max(Math.abs(dx),Math.abs(dz))<=(p.town()?73:36)||Math.min(Math.abs(dx),Math.abs(dz))<=(p.town()?15:8)
                    ||Math.hypot(dx,dz)>=p.radius()+43)return 0;
            boolean north=furrowsAlongZ(c.site);
            int lane=north?dx:dz,across=north?dz:dx;
            int u=lane+Math.floorDiv(across,13),v=across+Math.floorDiv(lane,17);
            int plot=hash(seed+543+c.site,Math.floorDiv(u,18),Math.floorDiv(v,27));
            int row=Math.floorMod(u,18),end=Math.floorMod(v,27);
            if(plot%9>=7||row==0||end==0)return 0;
            if(row==1||end==1)return row==1&&end%7==2&&plot%4==0?5:4;
            if(row%5==0||end==2||end==26)return 3;
            return plot%3==2?2:1;
        }
        public record Column(int bed,int kind,double road,int site,boolean span,int floor) {
            public boolean flooded(){return !span&&bed<floor;}
        }
        /** Returns solid bed, bridge deck, road verge and broad biome from one immutable map. */
        public Column column(int x,int z) {
            Column base=original(x,z);
            var crossing=ferry(base.site);
            if(crossing==null)return base;
            if(crossing.material(x,z)==FerryPlan.POOL)
                return new Column(base.floor-1,WATER,base.road,base.site,false,base.floor);
            if(crossing.raised(x,z))
                return new Column(base.floor+1,PLAIN,base.road,base.site,false,base.floor+1);
            if(crossing.treeless(x,z)&&base.kind==FOREST)
                return new Column(base.bed,PLAIN,base.road,base.site,base.span,base.floor);
            return base;
        }
        /** Previous dry surface, also used to recognise generated ground in existing chunks. */
        public Column original(int x,int z) {
            int i=cellX(x),j=cellY(z);
            if(!valid(i,j))return new Column(SEA-13,WATER,99,-1,false,SEA);
            int k=i+j*W;
            double gx=gridX(x),gy=gridY(z);
            boolean span=bridge(x,z);
            double dist=roadDistance(x,z);
            int site=local[k];
            double h=surface(gx,gy);
            int kind=land[k];
            if(h<=SEA)return new Column((int)Math.floor(h),span?BRIDGE:WATER,dist,-1,span,span?SEA+5:SEA);
            if(kind==WATER||kind==BRIDGE)kind=PLAIN;
            double rough=h>180?Math.min(9,(h-180)*.06+2):1.85;
            double relief=(noise(seed+125,x,z,24)-.5)*rough*2+(noise(seed+103,x,z,9)-.5)*rough*.74
                         +(noise(seed+302,x,z,4)-.5)*.76;
            h+=relief*smooth((h-SEA-1)/4.);
            if(dist<12)h=lerp(roadY(x,z),h,smooth((dist-3.6)/8.4));
            if(site>=0){
                var p=Realm.PLACES[site];
                int dx=x-p.bx(),dz=z-p.bz();
                double r=Math.hypot(dx,dz);
                if(r<p.radius()+39){
                    double localFloor=localGrade(site,dx,dz);
                    h=lerp(localFloor,h,smooth((r-p.radius())/39.));
                    if(r<p.radius()+6)kind=PLAIN;
                }
                if(site==HarbourPlan.SITE)h=HarbourPlan.bench(h,dx,dz);
            }
            int top=Math.max(SEA+1,(int)Math.round(h));
            if(span)top=Math.min(top,SEA+5);
            return new Column(top,span?BRIDGE:kind,dist,site,span,span?SEA+5:top);
        }
    }

    /** Indexed binary heap. A generation counter avoids clearing a map-sized buffer on every short pursuit. */
    private static final class Finder {
        final int[] prev=new int[W*H],stamp=new int[W*H],index=new int[W*H],heap=new int[W*H+1];
        final double[] cost=new double[W*H],priority=new double[W*H];
        int size,mark;
        void set(int n,int node){heap[n]=node;index[node]=n;}
        void up(int n,int node){
            while(n>1&&priority[heap[n/2]]>priority[node]){set(n,heap[n/2]);n/=2;}
            set(n,node);
        }
        int pop(){
            int node=heap[1],t=heap[size--],p=1;
            index[node]=0;
            if(size>0) {
                while(2*p<=size){
                    int a=2*p;
                    if(a<size&&priority[heap[a+1]]<priority[heap[a]])a++;
                    if(priority[t]<=priority[heap[a]])break;
                    set(p,heap[a]);p=a;
                }
                set(p,t);
            }
            return node;
        }
        List<Integer> route(Atlas map,int from,int to) {
            List<Integer> out=new ArrayList<>();
            if(from==to||map.tiles[from]==WATER||map.tiles[to]==WATER)return out;
            if(++mark==0){Arrays.fill(stamp,0);mark=1;}
            stamp[from]=mark;cost[from]=priority[from]=0;size=1;set(1,from);
            int gx=to%W,gy=to/W;
            while(size>0){
                int pos=pop();
                if(pos==to){
                    for(int p=pos;p!=from;p=prev[p])out.add(p);
                    Collections.reverse(out);
                    break;
                }
                int x=pos%W,y=pos/W;
                for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                    if(dx==0&&dz==0||!valid(x+dx,y+dz))continue;
                    int n=pos+dx+dz*W;
                    if(map.closed[pos]!=0&&(map.closed[pos]&(1<<((dz+1)*3+dx+1)))!=0)continue;
                    if(map.tiles[n]==WATER||map.tiles[pos+dx]==WATER||map.tiles[pos+dz*W]==WATER)continue;
                    if(dz!=0&&(map.tiles[pos]==BRIDGE||map.tiles[n]==BRIDGE))continue;
                    if(stamp[n]==mark&&index[n]==0)continue;
                    boolean paved=map.tiles[n]==ROAD||map.tiles[n]==BRIDGE;
                    double grade=Math.abs(map.height[pos]-map.height[n]);
                    double c=cost[pos]+(dx*dz==0?1:Math.sqrt(2))/SPEED[map.tiles[n]]
                            +(paved?0:Math.max(0,grade-4)*.038);
                    if(stamp[n]==mark&&c>=cost[n])continue;
                    prev[n]=pos;cost[n]=c;
                    int a=Math.abs(gx-x-dx),b=Math.abs(gy-y-dz);
                    double bound=(Math.max(a,b)+.41421356237*Math.min(a,b))/SPEED[ROAD];
                    priority[n]=c+bound;
                    int slot=stamp[n]==mark?index[n]:++size;
                    stamp[n]=mark;up(slot,n);
                }
            }
            return out;
        }
    }
}
