package cn.blockcrown.sim;

/** Local cavalry geometry in blocks. Orders are the existing field orders.
 * There is no knowledge of the original spawn, world seed or upcoming RNG. */
public final class RidingLine {
    private RidingLine(){}
    public static final int CLOSED=Integer.MIN_VALUE;
    public static final int REST=86,TURN_LIMIT=114;
    public record Point(double x,double z){}
    public record Place(double x,int y,double z){}
    public record Turn(Place through,Place bend,int wing){}
    /** Integer walk height for the horse, or CLOSED for water, cliffs and
     * unavailable chunks. Probes must never generate terrain or find paths. */
    @FunctionalInterface public interface Floor {int at(int x,int z);}
    /** Vanilla navigation alternates cardinal and diagonal steps. A look
     * controller can also turn the horse's head without changing its path.
     * Judge NPCs by the last five metres they really travelled. A right
     * turn, a tight circuit, a collision or a jump between positions cannot
     * charge the lance. No path finder, allocation or nearby entity scan. */
    public static final class Approach {
        private static final int MASK=63;
        private final double[] xs=new double[MASK+1],zs=new double[MASK+1];
        private int slot,count;
        private double dx,dz;
        double dx(){return dx;}
        double dz(){return dz;}
        void reset(double x,double z){
            count=1;slot=0;xs[0]=x;zs[0]=z;dx=dz=0;
        }
        /** When the path follower reaches a block edge it brakes for a
         * fraction of a second. Require real forward travel through the
         * whole three-tick interval, measured against the committed line. */
        boolean sustained(double x,double z,double fx,double fz,double minimum){
            if(count<3)return false;
            int prev=(slot-2)&MASK;
            return (x-xs[prev])*fx+(z-zs[prev])*fz>=3*minimum;
        }
        double step(double x,double z,double run){
            slot=(slot+1)&MASK;xs[slot]=x;zs[slot]=z;count=Math.min(count+1,MASK+1);
            double distance=0,sum=0;
            // Scan a bounded tail only, stopping at the first bend, sharp
            // reversal or full run. Net displacement never includes weaving.
            for(int i=1;i<count;i++){
                int k=(slot-i)&MASK,next=(k+1)&MASK;
                double ax=xs[next]-xs[k],az=zs[next]-zs[k];
                double vx=x-xs[k],vz=z-zs[k];
                double len=Math.sqrt(vx*vx+vz*vz);
                sum+=Math.sqrt(ax*ax+az*az);
                if(len<.01||sum>1.17*len+.02||ax*vx+az*vz<0||
                        i>1&&Math.abs(ax*dz-az*dx)>.94*Math.sqrt(ax*ax+az*az))break;
                dx=vx/len;dz=vz/len;distance=len;
                if(distance>=run-1e-7)break;
            }
            return Math.min(run,distance);
        }
    }
    /** Slots alternate by service order, keeping pairs together when ranks
     * change. The gaps leave room for the horse's body while it turns. */
    public static Point wing(int slot,int command){
        if(slot<0)throw new IllegalArgumentException("slot");
        int sign=slot%2==0?-1:1,col=slot/2%4,row=slot/8;
        return switch(command){
            case 1->new Point(sign*(2.65+3.15*col),-4.85-1.24*col-row*3.35);
            case 2->new Point(sign*(6.95+3.2*col),-2.7-row*3.32);
            case 4->new Point(sign*(5.35+3.45*col),-3.5-row*4.2);
            default->new Point(sign*(5.65+3.3*col),-2.8-row*3.35);
        };
    }
    /** A lead is a steering aid, not a guaranteed contact. The last four
     * metres are judged against the target's current position. */
    public static Point lead(double x,double z,double tx,double tz,double vx,double vz,double speed){
        double dx=tx-x,dz=tz-z,d2=dx*dx+dz*dz,v2=vx*vx+vz*vz;
        if(!Double.isFinite(d2+v2+speed)||d2<16||d2>24*24||v2<.0009||v2>.96)return null;
        double time=Math.min(9,(Math.sqrt(d2)-4)/Math.max(.26,Math.min(.8,speed)));
        time=Math.min(time,1.85/Math.sqrt(v2));
        return new Point(tx+vx*time,tz+vz*time);
    }
    /** The last three ticks of a lowered lance use a short, fixed
     * steering point. Vanilla navigation otherwise turns towards an
     * adjacent grid node even with the target straight ahead. Decline
     * blind ground for the entire horse width, including both corners.
     * Call only once per charge. */
    public static Place finish(double x,int y,double z,double aimX,double aimZ,Floor floor){
        double length=Math.hypot(aimX,aimZ);
        if(length<.9||!Double.isFinite(x+z+length)||Math.abs(x)>3e7||Math.abs(z)>3e7)return null;
        double ahead=1.65/length,tx=x+aimX*ahead,tz=z+aimZ*ahead;
        int ex=(int)Math.floor(tx),ez=(int)Math.floor(tz),height=y;
        int right=(int)Math.floor(Math.max(x,tx)+.71),rear=(int)Math.floor(Math.max(z,tz)+.71);
        for(int i=(int)Math.floor(Math.min(x,tx)-.71);i<=right;i++)
        for(int k=(int)Math.floor(Math.min(z,tz)-.71);k<=rear;k++){
            int at=floor.at(i,k);
            if(at==CLOSED||Math.abs(at-y)>1)return null;
            if(i==ex&&k==ez)height=at;
        }
        return new Place(tx,height,tz);
    }
    /** A frontal shield checks momentum. Wheel out on this side of the line
     * instead of driving a stunned horse through the defender. */
    public static Turn turn(double x,int y,double z,double dx,double dz,int preferred,boolean checked,Floor floor){
        double n=Math.hypot(dx,dz);
        if(n<.12||!Double.isFinite(n+x+z))return null;
        dx/=n;dz/=n;
        double pass=checked?-2.65:9.8,across=checked?6.85:3.55;
        double deep=checked?-10.7:9.55,flank=checked?9.05:12.9;
        for(int i=0;i<2;i++){
            int side=(preferred<0?-1:1)*(i==0?1:-1);
            double sx=dz*side,sz=-dx*side;
            Place out=leg(x,y,z,x+dx*pass+sx*across,z+dz*pass+sz*across,floor);
            if(out==null)continue;
            Place bend=leg(out.x,out.y,out.z,x+dx*deep+sx*flank,z+dz*deep+sz*flank,floor);
            if(bend!=null&&Math.abs(bend.y-y)<=4)return new Turn(out,bend,side);
        }
        return null;
    }
    /** A horse stopped short by another rider or a tree gets one escape
     * along the flank, not an endless chain of fresh circuits. */
    public static Turn breakaway(double x,int y,double z,double cx,double cz,int preferred,Floor floor){
        double dx=x-cx,dz=z-cz,n=Math.hypot(dx,dz);
        if(!Double.isFinite(n)||n<1||n>=10.7)return null;
        dx/=n;dz/=n;
        for(int i=0;i<2;i++){
            int side=(preferred<0?-1:1)*(i==0?1:-1);
            double sx=dz*side,sz=-dx*side;
            Place out=leg(x,y,z,x+sx*5.5,z+sz*5.5,floor);
            if(out==null)continue;
            Place bend=leg(out.x,out.y,out.z,cx+dx*10+sx*9.6,cz+dz*10+sz*9.6,floor);
            if(bend!=null&&Math.abs(bend.y-y)<=4)return new Turn(out,bend,side);
        }
        return null;
    }
    private static Place leg(double x,int y,double z,double tx,double tz,Floor floor){
        int steps=(int)Math.ceil(Math.hypot(tx-x,tz-z));
        for(int i=1;i<=steps;i++){
            double fraction=i/(double)steps;
            int h=floor.at((int)Math.floor(x+(tx-x)*fraction),(int)Math.floor(z+(tz-z)*fraction));
            if(h==CLOSED||Math.abs(h-y)>1)return null;
            y=h;
        }
        return new Place(tx,y,tz);
    }
    /** An obstructed rider must abandon the turn. The clock is advanced
     * only by actual five-tick AI decisions, regardless of frame rate. */
    public static final class Circuit {
        private Turn turn;
        private int started,advanced;
        private boolean outside,stuck;
        private double best;
        public void clear(){turn=null;stuck=false;}
        public boolean stuck(){return stuck;}
        public void start(Turn next,int now){
            turn=next;started=advanced=now;best=Double.POSITIVE_INFINITY;outside=stuck=false;
        }
        public boolean active(){return turn!=null;}
        public boolean rounding(){return turn!=null&&outside;}
        public Place next(int now,double x,double z){
            if(turn==null)return null;
            if(now<started||now-started>TURN_LIMIT||now-advanced>30){
                clear();stuck=now>=started;return null;
            }
            Place p=outside?turn.bend:turn.through;
            double distance=Math.hypot(x-p.x,z-p.z);
            if(distance<1.85){
                if(!outside){
                    outside=true;advanced=now;best=Double.POSITIVE_INFINITY;
                    return turn.bend;
                }
                // Starting a short approach while the lance is still locked
                // wastes the straight first metres of the new run.
                if(now-started>=REST){clear();return null;}
                advanced=now;
                return p;
            }
            if(distance+.44<best){advanced=now;best=distance;}
            return p;
        }
    }
}
