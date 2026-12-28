package cn.blockcrown.sim;

/** Short, deterministic alternatives for an ordered rider. No change to
 * charge targets, lance momentum, turning speed or the original banner. */
public final class RallyTrail {
    private RallyTrail(){}
    public static final int EXTRA=12, BUDGET=16;
    private static final int[] X={2,-2,0,0,2,-2,2,-2,4,-4,0,0};
    private static final int[] Z={0,0,2,-2,2,2,-2,-2,0,0,4,-4};
    public static int x(int turn,int side){return side*X[turn];}
    public static int z(int turn){return Z[turn];}
    public static final class Halt {
        private int start=-1,next,attempt;
        private double x,z;
        public void clear(){start=-1;next=attempt=0;}
        /** Return a side only after two navigation updates without progress.
         * Two efforts per halt, then a pause. Always stop on a new order. */
        public int check(int now,double px,double pz,double toX,double toZ,int preferred){
            double dx=px-x,dz=pz-z,tx=toX-px,tz=toZ-pz;
            if(tx*tx+tz*tz<12.25){clear();return 0;}
            if(start<0||dx*dx+dz*dz>=1.21){
                x=px;z=pz;start=now;attempt=0;return 0;
            }
            if(now-start<34||now<next)return 0;
            int side=attempt==0?preferred:-preferred;
            if(++attempt>=2){next=now+90;attempt=0;}else next=now+32;
            return side;
        }
    }
    public static RidingLine.Point pass(double x,double z,double gx,double gz,int side){
        double dx=gx-x,dz=gz-z,len=Math.hypot(dx,dz);
        if(len<3.5||!Double.isFinite(len)||Math.abs(side)!=1)return null;
        return new RidingLine.Point(x+(dx*1.8-dz*side*3.25)/len,z+(dz*1.8+dx*side*3.25)/len);
    }
}
