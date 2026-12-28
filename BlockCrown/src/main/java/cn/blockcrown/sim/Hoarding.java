package cn.blockcrown.sim;

/** The three outlets fit between the real timber trusses at ±1 and ±3.
 * Coordinates use the centre of the gate as origin, +Z into the town. */
public final class Hoarding {
    private Hoarding(){}
    public static final int STOCK=3, PULL=SiegeBallistics.PULL, FALL=12, REST=92;
    public static final double MOUTH=Realm.WALK-1.48, OUTER=7.50, INNER=5.28;
    public static final int SECTORS=8;
    public static final double RADIUS=2.90, SIDESTEP=RADIUS+.44;
    /** Keep the red edge aligned with the farthest chip that can injure
     * a foot soldier. Direct contact with the stone is checked separately. */
    public static double rimX(int i){return RADIUS*Math.sin(2*Math.PI*i/SECTORS);}
    public static double rimZ(int i){return RADIUS*Math.cos(2*Math.PI*i/SECTORS);}
    /** One upward-facing road stair immediately outside the warning masks a
     * stripe from the uphill side. A 0.18 high edge clears that half tread.
     * No raised marker for stairs facing the drop, walls, or a different floor. */
    public static final double EDGE_HEIGHT=.18;
    public static boolean uphill(int i,int sx,int sz,double ground,int tread){
        return Math.abs(ground-tread)<.015&&(rimX(i)*sx+rimZ(i)*sz)>RADIUS*.6;
    }
    /** A man who just returned a command salute shouldn't keep that arm up
     * through a whole sidestep. Impact, recovery and work keep their pose. */
    public static boolean sidestep(int gesture,float age){
        return gesture==Motion.SIGNAL||gesture==Motion.GUARD||age>=Motion.duration(gesture);
    }
    /** A nearby step can support one edge of the tile. A parapet or a
     * lamp post is not a road surface. Ignore holes and high obstacles. */
    public static double rimHeight(double centre,double left,double right){
        if(!Double.isFinite(centre))return Double.NaN;
        double y=centre;
        if(left>y&&left<=centre+1.02)y=left;
        if(right>y&&right<=centre+1.02)y=right;
        return y;
    }
    public static final int BRACE=14;
    public static int lane(double dx){return dx< -1?-1:dx>1?1:0;}
    public static int offset(int lane){return Math.max(-1,Math.min(1,lane))*2;}
    public static double row(double ramGap){
        return ramGap>0&&ramGap<6.55?INNER:OUTER;
    }
    /** Distance to the cord's approach window, not a guarantee of contact.
     * A foot target below the chosen outlet can enable an earlier pull. */
    public static int approach(double gap){return Math.max(0,(int)Math.ceil(gap-12));}
    /** Choose a catch once, before the pull. The roof is 4.8 blocks long.
     * Allow the crew one tick before the pull and a complete free fall on
     * a low road. The actual roof can still stop or leave the line. */
    public static double ramRow(double gap,double pace){
        if(gap<=0||pace<=0)return row(gap);
        return gap-pace*(1+PULL+FALL)<OUTER-2.37?INNER:row(gap);
    }
    public static boolean entering(double gap,double pace){
        return gap>=INNER+2.4&&gap<OUTER+2.4&&ramRow(gap,pace)==INNER;
    }
    public static double height(double tick){
        double f=Math.max(0,tick)/FALL;
        return MOUTH-(MOUTH-.10)*f*f;
    }
    /** Only a direct hit damages a roofed ram. Exposed infantry take the
     * debris around first contact; a shutter or floor is still hard cover. */
    public static float damage(double horizontal,double vertical,boolean direct){
        if(direct)return 7.5f;
        if(!(horizontal>=0&&horizontal<RADIUS*RADIUS&&Math.abs(vertical)<2.6))return 0;
        return horizontal<2.25?7.5f:horizontal<5.29?5f:3f;
    }
    public static final class Rack {
        private int ammo=STOCK,release=-1,next;
        public int left(){return ammo;}
        public boolean pulling(){return release>=0;}
        public int due(){return release;}
        public int wait(int now){return Math.max(0,next-now);}
        public boolean begin(int now){
            if(ammo==0||pulling()||now<next)return false;
            release=now+PULL;return true;
        }
        public boolean cancel(int now){
            if(!pulling())return false;
            release=-1;next=now+BRACE;return true;
        }
        public boolean fire(int now){
            if(!pulling()||now<release||ammo<=0)return false;
            ammo--;release=-1;next=now+REST-PULL;return true;
        }
        public int percent(int now){
            if(pulling())return Math.min(100,Math.max(0,(now+PULL-release)*100/PULL));
            return Math.min(100,Math.max(0,100-wait(now)*100/(REST-PULL)));
        }
    }

    /** A short detour round burning ground. Test candidate directions in
     * two staggered files; never retreat along the entire gate approach. */
    public static final double FIRE_RADIUS_SQ=5.8;
    /** Shortest separation between a reserve's approach and the spill.
     * Use the horizontal footprint plus boot clearance. Men on a different
     * storey are safe. Never order a runner through a fire to reach a fire. */
    public static boolean crossesFire(double x,double y,double z,double tx,double ty,double tz){
        if(Math.min(y,ty)>2.75||Math.max(y,ty)<-2.75)return false;
        double dx=tx-x,dz=tz-z,d=dx*dx+dz*dz;
        double along=d<1e-8?0:Math.min(1,Math.max(0,-(x*dx+z*dz)/d));
        x+=along*dx;z+=along*dz;
        return x*x+z*z<2.72*2.72;
    }
    public static final int STEPS=5, MOVE=11, RETRY=18;
    public static boolean threatened(double dx,double dz,int forward){
        // Already in the spill, or about to cross it moving towards the gate.
        double front=dz*forward;
        double edge=Math.max(0,Math.abs(front-.95)-.95);
        return Math.abs(dx)<2.5&&front> -2.4&&front<4.4&&dx*dx+edge*edge<FIRE_RADIUS_SQ;
    }
    public static int side(double dx,int serial){
        return Math.abs(dx)<.48?((serial&1)==0?-1:1):(dx>0?-1:1);
    }
    /** Stagger reaction to the real clank. Late entrants do not try to
     * sidestep under a stone that is already falling. */
    public static boolean warned(int elapsed,int file,double dx,double dz){
        if(elapsed<3+Math.floorMod(file,4)||elapsed>PULL)return false;
        double ahead=dz>0?Math.max(0,dz-1.85):dz;
        return dx*dx+ahead*ahead<RADIUS*RADIUS;
    }
    /** dx/dz point from the runner to the falling stone. A short forward
     * diagonal or lateral step may clear it. Never retreat through the file. */
    public static boolean clears(double dx,double dz,double x,double z){
        double run=x*x+z*z,end=(x-dx)*(x-dx)+(z-dz)*(z-dz);
        return run>.04&&run<=16.01&&z>=-.55&&end>=(RADIUS+.16)*(RADIUS+.16)&&
            x*dx+z*dz<=.25;
    }
    public static int lateral(int trial,int side){
        return switch(trial){case 0,2->side;case 1,3->-side;default->0;};
    }
    public static double advance(int trial){return trial<2?1.45:trial<4?-.18:-1.45;}
    public static boolean escapes(double dx,double dz,double x,double z){
        // Fire relative to the fighter, then a single candidate step. Outside
        // the flames the entire segment must stay clear, not just its end.
        double start=dx*dx+dz*dz,step=x*x+z*z,dot=x*dx+z*dz;
        if(!(step>.01&&(x-dx)*(x-dx)+(z-dz)*(z-dz)>=FIRE_RADIUS_SQ+.3))return false;
        if(start<FIRE_RADIUS_SQ)return dot<=.01;
        double t=Math.max(0,Math.min(1,dot/step));
        return (t*x-dx)*(t*x-dx)+(t*z-dz)*(t*z-dz)>=FIRE_RADIUS_SQ;
    }
}
