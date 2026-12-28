package cn.blockcrown.sim;

/** Stable trajectory sampled by the preview, the AI and the real missile.
 * Lengths are in blocks, time in server ticks. Particles do not decide hits. */
public final class SiegeBallistics {
    private SiegeBallistics(){}
    public static final int STONE_RANGE=61,POT_RANGE=23;
    public static final int RELEASE=4,RESET=62;
    // A lifted firepot or taut lanyard can still be interrupted. An arm
    // already in motion cannot: stock is paid exactly at the release.
    public static final int THROW=11,PULL=12;
    public static final double PALM_FRONT=.86,PALM_RIGHT=.18;
    public static boolean inReach(double dx,double dy,double dz){
        double square=dx*dx+dz*dz;
        return Math.abs(dy)<=1.01&&square>=1.30*1.30&&square<=2.94*2.94;
    }
    public static int reach(boolean pot){return pot?POT_RANGE:STONE_RANGE;}
    public static int recovery(boolean pot){return pot?47:112;}
    public static double radius(boolean pot){return pot?3.75:3.2;}

    /** Arm angle, recoil and stone centre in the truck frame. Identical
     * kinematics for the server muzzle, the stone and the visible lever. */
    public record Spoon(double lift,double angle,double recoil,double height,double reach){}
    public static Spoon spoon(double age){
        double t=Math.max(0,Math.min(RESET,age));
        double a=t<RELEASE?t/RELEASE:t<11?1:(RESET-t)/(RESET-11);
        a=a*a*(3-2*a);
        double r=t<9?-.082*Math.sin(Math.PI*t/9):0;
        double theta=-1.222+a*1.558,s=Math.sin(theta),c=Math.cos(theta);
        return new Spoon(a,theta,r,.969+1.57*c-.164*s,-.219+r+1.57*s+.164*c);
    }
    public static final Spoon MUZZLE=spoon(RELEASE);

    public record Arc(double x0,double y0,double z0,double vx,double vy,double vz,double gravity,int ticks){
        public double x(double t){return x0+vx*t;}
        public double y(double t){return y0+(vy-gravity*.5*t)*t;}
        public double z(double t){return z0+vz*t;}
    }

    public static Arc solve(boolean pot,double x,double y,double z,double tx,double ty,double tz){
        double dx=tx-x,dy=ty-y,dz=tz-z,d2=dx*dx+dz*dz;
        if(!Double.isFinite(d2+dy*dy)||d2>reach(pot)*reach(pot)||d2<(pot?.04:16)||
                dy>(pot?9:26)||dy<(pot?-30:-36))return null;
        // A low shot still has a visible arc as it passes under a gatehouse.
        // Uphill shots require the same clearance above the higher endpoint.
        double g=pot?.070:.061;
        double rise=(pot?.95:1.15)+Math.sqrt(d2)*(pot?.192:.097);
        double top=Math.max(0,dy)+rise;
        int ticks=(int)Math.ceil(Math.sqrt(2*top/g)+Math.sqrt(2*(top-dy)/g));
        return new Arc(x,y,z,dx/ticks,dy/ticks+.5*g*ticks,dz/ticks,g,ticks);
    }

    /** The crew and the player draw from the same physical stock. */
    public static final class Magazine {
        private final int reload;
        private int left,ready;
        private boolean helped;
        public Magazine(boolean pot,int units){reload=recovery(pot);left=Math.max(0,units);}
        public int left(){return left;}
        public int remaining(int now){return Math.max(0,ready-now);}
        public boolean use(int now){
            if(left<=0||now<ready)return false;
            --left;ready=now+reload;helped=false;return true;
        }
        public boolean assist(int now){
            if(helped||left<=0||reload!=recovery(false)||ready<=0||!Windlass.gain(now-ready+reload))return false;
            ready-=Windlass.GAIN;helped=true;return true;
        }
    }

    /** No indirect damage simply for being inside a radius. Visibility is
     * tested in the field on the actual impacted face before using this. */
    public static float blast(boolean pot,double distance){
        double d=distance/radius(pot);
        return d<0||!(d<1)?0:(float)((pot?10:19)*(1-d*d));
    }
}
