package cn.blockcrown.sim;

import java.util.HashMap;

/** Local constraints for open-field infantry. Nothing here creates a
 * combatant, changes a hit or assumes that a bare map column is walkable. */
public final class SkirmishLine {
    public static final int TILES=40, SIGHT=12, PERIOD=12;
    private SkirmishLine(){}
    public static boolean consider(double lostSq,double otherSq,boolean ranged,boolean mounted){
        // An immediate threat is always worth checking. A rider shouldn't
        // abandon the run for a distant flank, or a bow switch for a melee.
        return otherSq<=(mounted?13.25:5.55)||
                otherSq<=Math.min(ranged?26*26:mounted?16*16:18*18,lostSq*2+36);
    }
    public static int escorts(int feet,int bows){
        if(feet<2||bows==0)return 0;
        return Math.min(Math.min(bows,2),1+feet/8);
    }
    public static boolean eligible(int order,boolean explicit,boolean marked,boolean mounted){
        return order==0&&!explicit&&!marked&&!mounted;
    }
    /** A distant horse must really be closing or riding at the archer.
     * Ignore passers-by and uncommitted ranged units. */
    public static boolean urgent(double distanceSq,boolean mounted,boolean focused,double closing){
        if(distanceSq<=36)return true;
        if(mounted)return distanceSq<=13*13&&(focused||closing>.08);
        return distanceSq<=8*8&&(focused||closing>.025);
    }
    public record Screen(double x,double z){}
    /** Offset towards the nearer shoulder, leaving the bow string clear.
     * Stop short of the attacker. Do not drive a guard through his charge. */
    public static Screen screen(double x,double z,double tx,double tz,double ownX,double ownZ,boolean mounted){
        double a=tx-x,b=tz-z,length=Math.hypot(a,b);
        if(length<.1)return null;
        double reach=Math.min(mounted?3.55:2.65,Math.max(1.2,length*.56));
        a/=length;b/=length;
        double side=((ownX-x)*b-(ownZ-z)*a<0?-1:1)*(length<4?1.12:1.46);
        return new Screen(x+a*reach+b*side,z+b*reach-a*side);
    }
    @FunctionalInterface public interface Ground {int floor(int x,int z);}
    public record Post(int x,int y,int z){}

    /** Hard cap on collision samples per tick, shared with flank probes.
     * Existing positions remain claimed across look-around frames and
     * staggered decisions. In a crowd, try again instead of doubling up. */
    public static final class Posts {
        private static final int[] DX={0,-1,1,0,0,-1,1,-1,1,-2,2,0,0};
        private static final int[] DZ={0,0,0,1,-1,1,1,-1,-1,0,0,2,-2};
        private final Ground ground;
        private final HashMap<Long,Seat> taken=new HashMap<>();
        private int now,used;
        public int probes,peak,rerouted,reused,delayed;
        public Posts(Ground ground){this.ground=ground;}
        public void tick(int time){if(time!=now){now=time;used=0;}}
        public void clear(){taken.clear();}
        public boolean available(){return used<TILES;}
        public int floor(int x,int z){
            if(!available())return Muster.CLOSED;
            probes++;peak=Math.max(peak,++used);
            return ground.floor(x,z);
        }
        private static long cell(int x,int z){return (long)x<<32|(z&0xffffffffL);}
        public final class Seat {
            private int ox,oz,oy,until;
            private Post held;
            public Post current(){return held;}
            public void drop(){
                if(held!=null)taken.remove(cell(held.x(),held.z()));
                held=null;until=0;
            }
            public Post take(int x,int y,int z,int side,int span){
                if(held!=null&&x==ox&&z==oz&&Math.abs(y-oy)<=1&&now<until){
                    reused++;return held;
                }
                boolean busy=false;
                for(int i=0;i<DX.length;i++){
                    int a=x+DX[i]*(side<0?-1:1),b=z+DZ[i];
                    long key=cell(a,b);
                    var occupant=taken.get(key);
                    if(occupant!=null&&occupant!=this)continue;
                    if(!available()){busy=true;break;}
                    int h=floor(a,b);
                    if(h==Muster.CLOSED||Math.abs(h-y)>span)continue;
                    if(held==null||held.x()!=a||held.z()!=b||held.y()!=h){
                        drop();held=new Post(a,h,b);taken.put(key,this);
                        if(i>0)rerouted++;
                    }
                    ox=x;oy=y;oz=z;until=now+36;
                    return held;
                }
                if(busy){delayed++;return held;}
                drop();return null;
            }
        }
    }
    public static final class Stuck {
        private double x,z;
        private int next,retry,attempts;
        public void clear(){next=retry=attempts=0;}
        /** A single stalled step must not break ranks. Limit local detours
         * to two attempts per five seconds per opponent. */
        public boolean turn(int now,double px,double pz){
            double dx=px-x,dz=pz-z;
            if(next==0||dx*dx+dz*dz>=1.44){
                x=px;z=pz;next=now+27;return false;
            }
            if(now<next)return false;
            if(now>=retry){attempts=0;retry=now+100;}
            next=now+34;
            if(attempts>=2)return false;
            attempts++;return true;
        }
    }
}
