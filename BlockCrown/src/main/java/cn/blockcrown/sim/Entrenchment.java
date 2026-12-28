package cn.blockcrown.sim;

/** Temporary tactical works. Never alter the campaign terrain atlas, and
 * never depend on wall-clock time or a client progress packet. */
public final class Entrenchment {
    public static final int CLOSED=Integer.MIN_VALUE, BUILD=28, DOUSE=24, BURN=110;
    private Entrenchment(){}
    @FunctionalInterface public interface Ground {int feet(int x,int z);}
    public record Line(int x,int y,int z,int wing) {
        public boolean at(int bx,int by,int bz){return by==y&&bz==z&&Math.abs(bx-x)<=wing;}
        public int bypass(int file,double px){
            int side=Math.abs(px-x-.5)<.72?(file%2==0?-1:1):px<x+.5?-1:1;
            return x+side*(wing+1+((file>>>1)&1));
        }
    }
    /** Keep contours and paving. Only level ground may carry timber. Both
     * contiguous side paths need two free lanes for all five adjacent rows. */
    public static Line choose(int x,int z,Ground ground){
        for(int dz:new int[]{8,9,7,10,6})for(int width=2;width>=1;width--){
            int y=ground.feet(x,z+dz);
            if(y==CLOSED)continue;
            boolean ok=true;
            for(int i=-width;i<=width&&ok;i++)if(ground.feet(x+i,z+dz)!=y)ok=false;
            for(int d=-width-2;d<=width+2&&ok;d++){
                int previous=y;
                for(int k=-2;k<=2;k++){
                    int v=ground.feet(x+d,z+dz+k);
                    if(v==CLOSED||Math.abs(v-y)>1||Math.abs(v-previous)>1){ok=false;break;}
                    previous=v;
                }
            }
            if(ok)return new Line(x,y,z+dz,width);
        }
        return null;
    }
    /** The bar can be raised once. A person standing in the socket prevents
     * completion without consuming the assembly. */
    public static final class Barrier {
        public static final int MAX=52;
        private int start=-1,durability;
        private boolean spent;
        public boolean available(){return !spent;}
        public boolean up(){return durability>0;}
        public int health(){return durability;}
        public boolean building(){return start>=0;}
        public boolean start(int now){
            if(spent||start>=0||now<0)return false;
            start=now;return true;
        }
        public int progress(int now){
            if(start<0)return -1;
            return Math.max(0,Math.min(100,(now-start)*100/BUILD));
        }
        public void cancel(){start=-1;}
        public boolean finish(int now,boolean clear){
            if(!building()||now-start<BUILD)return false;
            cancel();
            if(!clear)return false;
            spent=true;durability=MAX;return true;
        }
        public boolean hit(int amount){
            if(!up()||amount<=0)return false;
            durability=Math.max(0,durability-amount);
            return !up();
        }
    }
    /** Each rig has one bucket. A second hit can extend a burn but may
     * neither reset the interval to dodge damage nor duplicate the bucket. */
    public static final class Fire {
        private int end,blow,start=-1;
        private boolean spent;
        public boolean hot(){return end>0;}
        public int left(int now){return Math.max(0,end-now);}
        public boolean dousing(){return start>=0;}
        public boolean sand(){return !spent;}
        /** An idle volunteer must be able to finish before natural burnout.
         * A player already pouring sand keeps control of that one bucket. */
        public boolean canRescue(int now){
            return hot()&&sand()&&!dousing()&&left(now)>DOUSE;
        }
        public void light(int now){
            if(!hot())blow=now+22;
            end=Math.max(end,now+BURN);
        }
        public boolean start(int now){
            if(!hot()||spent||dousing()||now>=end)return false;
            start=now;return true;
        }
        public void stop(){start=-1;}
        public int progress(int now){
            return start<0?-1:Math.max(0,Math.min(100,(now-start)*100/DOUSE));
        }
        public boolean finish(int now){
            if(!hot()||!dousing()||now-start<DOUSE||now>=end)return false;
            spent=true;stop();end=0;return true;
        }
        public int tick(int now){
            if(!hot())return 0;
            if(now>=end){end=0;stop();return 0;}
            if(now<blow)return 0;
            blow=now+22;return 5;
        }
    }
}
