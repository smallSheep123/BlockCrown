package cn.blockcrown.sim;

/** One archer's short motion history. Coordinates are in blocks and server ticks. */
public final class BowShot {
    public static final float SPEED=1.83f;
    public static final int DRAW=20, WAIT=10;
    private static final int LIMIT=34;
    // After each vanilla arrow move, velocity is multiplied by drag, then gravity applies.
    // Travel[n] is the distance per unit of launch velocity. Fall[n] is positive down.
    private static final double[] TRAVEL=new double[LIMIT+1], FALL=new double[LIMIT+1];
    static {
        double scale=1,down=0;
        for(int i=1;i<=LIMIT;i++){
            TRAVEL[i]=TRAVEL[i-1]+scale;FALL[i]=FALL[i-1]+down;
            scale*=.99f;down=down*.99f+.05f;
        }
    }
    private static double at(double[] table,double t){
        int i=(int)t;
        return table[i]+(t-i)*(table[i+1]-table[i]);
    }
    private int last=-1;
    private double x,z,vx,vz;
    public void reset(){last=-1;vx=vz=0;}

    /** Five-tick position samples work for riders and packet-driven players too.
     * Skip teleports, forget a stopped target promptly, smooth ordinary path jitter. */
    public void sample(int tick,double px,double pz){
        if(last==tick)return;
        int dt=tick-last;
        if(last<0||dt<=0||dt>10)vx=vz=0;
        else {
            double dx=(px-x)/dt,dz=(pz-z)/dt,speed2=dx*dx+dz*dz;
            if(speed2>.65*.65||speed2<.003*.003)vx=vz=0;
            else {
                double weight=dx*vx+dz*vz<=0?1:.62;
                vx+=(dx-vx)*weight;vz+=(dz-vz)*weight;
            }
        }
        x=px;z=pz;last=tick;
    }

    /** Solve the low trajectory to an offset from the arrow spawn. The sampled
     * spread is already part of the offset, so the checked and fired rays agree. */
    public Arc aim(double dx,double dy,double dz){
        double t=Math.sqrt(dx*dx+dy*dy+dz*dz)/SPEED;
        double leadLimit=7/Math.max(.01,Math.sqrt(vx*vx+vz*vz));
        for(int i=0;i<8&&t>0&&t<LIMIT;i++){
            double lead=Math.min(t,leadLimit);
            double ax=dx+vx*lead,ay=dy+at(FALL,t),az=dz+vz*lead;
            double length=Math.sqrt(ax*ax+ay*ay+az*az);
            double error=length/SPEED-at(TRAVEL,t);
            if(Math.abs(error)<.001||(i==7&&Math.abs(error)<.05)){
                double scale=SPEED/length;
                return new Arc(ax*scale,ay*scale,az*scale,t);
            }
            int n=(int)t;
            t+=error/(TRAVEL[n+1]-TRAVEL[n]);
        }
        return null;
    }

    /** Never let a reservation suppress a melee threat. Otherwise finish the draw,
     * or give a different reachable enemy a chance after a blocked attempt. */
    public static double score(double base,double distanceSq,boolean drawing,boolean obstructed){
        if(distanceSq<=CONTACT)return Math.min(base,distanceSq);
        if(distanceSq<=9)return base;
        if(drawing)return Math.min(base,12);
        return obstructed?base+310:base;
    }
    public static boolean mayStep(int order,boolean siege,boolean choke){
        return !siege&&!choke&&(order==0||order==4||order==5);
    }

    private static final double CONTACT=2.7*2.7;
    public enum Response { BOW, BRACE, HOLD, RETREAT, DRAW_BLADE, FIGHT, SEPARATE, RESTORE }

    /** A close exchange belongs to the archer. Changing opponents or orders
     * cannot refresh a parry, or make him alternate weapons every decision. */
    public static final class Pressure {
        private int raised=-100,escape=-1,armed=-1,safe=-1;
        private boolean braced;
        public Response decide(int now,boolean sword,boolean seen,double distanceSq,boolean canRetreat){
            if(sword){
                if(armed<0)armed=now;
                if(seen&&distanceSq<=3.25*3.25){safe=-1;return Response.FIGHT;}
                if(safe<0)safe=now;
                // Leave a full second of open ground after the last approach,
                // and time for a complete sword swing before putting it away.
                return now-safe>=20&&now-armed>=25?Response.RESTORE:Response.SEPARATE;
            }
            armed=safe=-1;
            if(!seen||distanceSq>CONTACT){
                escape=-1;
                if(seen&&now-raised<10)return Response.HOLD;
                braced=false;return Response.BOW;
            }
            if(now-raised>=45){
                raised=now;escape=-1;braced=true;return Response.BRACE;
            }
            if(now-raised<10)return Response.HOLD;
            braced=false;
            if(escape>=0)return now-escape<10?Response.HOLD:Response.DRAW_BLADE;
            if(canRetreat){escape=now;return Response.RETREAT;}
            return Response.DRAW_BLADE;
        }
        public void interrupt(){braced=false;}
        /** A gate stroke counts as work with the drawn knife. Leave the
         * normal separation delay intact before restoring a bow. */
        public void work(int now){braced=false;armed=now;safe=-1;}
        /** Only the first ordinary frontal blow during the visible lift glances off. */
        public float defend(int age,double facing,float damage){
            if(!braced||age<2||age>8||!(facing>.48)||!(damage>0&&damage<=8))return damage;
            braced=false;
            return damage-Math.min(1.75f,damage*.38f);
        }
    }

    public record Arc(double vx,double vy,double vz,double ticks){
        public double x(double t){return vx*at(TRAVEL,t);}
        public double y(double t){return vy*at(TRAVEL,t)-at(FALL,t);}
        public double z(double t){return vz*at(TRAVEL,t);}

        /** Sweep a protected body's inflated box against the actual flight. The
         * horizontal path is a straight ray in units of travel. Once clipped to
         * that interval, only the overlapping ticks need a vertical test. */
        public boolean blocked(double xmin,double ymin,double zmin,double xmax,double ymax,double zmax){
            double near=0,far=at(TRAVEL,ticks);
            if(Math.abs(vx)<1e-8){
                if(xmin>0||xmax<0)return false;
            }else{
                double a=xmin/vx,b=xmax/vx;
                near=Math.max(near,Math.min(a,b));far=Math.min(far,Math.max(a,b));
            }
            if(Math.abs(vz)<1e-8){
                if(zmin>0||zmax<0)return false;
            }else{
                double a=zmin/vz,b=zmax/vz;
                near=Math.max(near,Math.min(a,b));far=Math.min(far,Math.max(a,b));
            }
            if(near>far)return false;
            for(int n=0;n<ticks&&TRAVEL[n]<=far;n++){
                if(TRAVEL[n+1]<near)continue;
                double from=Math.max(near,TRAVEL[n]),to=Math.min(far,TRAVEL[n+1]);
                double slope=vy-(FALL[n+1]-FALL[n])/(TRAVEL[n+1]-TRAVEL[n]);
                double y=vy*TRAVEL[n]-FALL[n];
                double first=y+slope*(from-TRAVEL[n]),last=y+slope*(to-TRAVEL[n]);
                if(Math.min(first,last)<=ymax&&Math.max(first,last)>=ymin)return true;
            }
            return false;
        }
    }
}
