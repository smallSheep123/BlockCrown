package cn.blockcrown.sim;

import static java.lang.Math.*;
import static cn.blockcrown.sim.NavalDuel.*;

/** All values here belong to one deployment. Nothing is retained by a world
 * or the ledger. The outgoing field settlement sees only the final hulls. */
public final class NavalWatch {
    /** Net.Field carries a signed byte. 0..100 draw progress, -1 has no bar,
     * -2 has no bar and selects the client's actual helm bindings. */
    public static final int HELM_KEYS=-2;
    public static final int AUTO=0,HULL=1,CANVAS=2,LOW=3,HIGH=4,OFF=5;
    public static final int SNARL=140,MEND=48,MAX_PATCH=14;
    public static final double STOOL=.28,RISE=.52;
    public static final double EYE_SIDE=1.14,EYE_AFT=5.43,EYE_HEIGHT=1.62+STOOL+RISE;
    /** Lower the folding step as the two bows come into line. The boards
     * are flush with the existing helm platform before anyone dismounts. */
    public static double perch(int hauling){
        double f=Math.max(0,Math.min(1,hauling/28d));
        return STOOL+RISE*(1-f*f*(3-2*f));
    }
    private final int ceiling;
    private int hands,training,shot,work,mended,fouled,rigging,ownHit,foeHit;
    private boolean manual,allowed;
    private double yaw,pitch,x,z,height,angle;
    NavalWatch(int hull){ceiling=hull;}
    public void inputs(boolean down,double yaw,double pitch,int hands){
        manual=down&&Double.isFinite(yaw)&&Double.isFinite(pitch)&&abs(pitch)<=90;
        this.yaw=yaw;this.pitch=pitch;this.hands=max(0,min(2,hands));
    }
    /** Align the gun with the captain's eye line at the range of the visible
     * hull. Measuring range does not follow the target across the shot. */
    void train(NavalDuel duel){
        Hull own=duel.own;
        if(fouled>0)fouled--;
        if(ownHit>0)ownHit--;
        if(foeHit>0)foeHit--;
        if(!manual||duel.close()||duel.phase()!=Phase.SAIL){
            training=AUTO;angle=duel.bearing();return;
        }
        double ex=own.x()-own.dz()*EYE_SIDE-own.dx()*EYE_AFT;
        double ez=own.z()+own.dx()*EYE_SIDE-own.dz()*EYE_AFT;
        double distance=hypot(duel.foe.x()-ex,duel.foe.z()-ez);
        double dir=toRadians(yaw-180);
        x=ex+sin(dir)*distance;z=ez-cos(dir)*distance;
        angle=toDegrees(wrap(atan2(x-own.x()-own.dx()*5.8,own.z()+own.dz()*5.8-z)-own.heading()));
        height=EYE_HEIGHT-tan(toRadians(pitch))*distance;
        training=abs(angle)>ARC?OFF:height< -1.65?LOW:height>9.9?HIGH:height>3.3?CANVAS:HULL;
    }
    public int aim(){return training;}
    public int traversed(){return (int)round(angle);}
    boolean aimed(){return training==CANVAS||training==HULL;}
    double x(){return x;}
    double z(){return z;}
    double height(){return height;}
    public int torn(){return fouled;}
    public int patched(){return mended;}
    public int progress(){return work;}
    public int hands(){return hands;}
    public boolean possible(){return allowed;}
    public int result(){return foeHit>0?rigging:0;}
    void fired(){shot=12;work=0;}
    void struck(int vessel,boolean cloth,boolean byPlayer){
        if(vessel==OWN){ownHit=7;work=0;}
        if(vessel==RAIDER&&byPlayer){
            foeHit=20;rigging=cloth?CANVAS:HULL;
            if(cloth)fouled=SNARL;
        }
    }
    static boolean sail(Hull target,double x,double z,double height){
        // Length and belly of the actual mesh vary with sail setting.
        return height>=9.93-6.56*(.18+.82*target.trim())&&height<=10.02&&
            abs(target.cross(x,z))<=4.8&&abs(target.along(x,z)-1.6)<=2.8;
    }
    /** One crew lays timber while hove to. It cannot heal old damage.
     * Any shot, impact, renewed headway, full helm input or grappling
     * breaks the job. The only consumable is this battle's finite timber. */
    int service(NavalDuel duel,double rudder,double sail,boolean press){
        if(shot>0)shot--;
        Hull h=duel.own;
        allowed=duel.phase()==Phase.SAIL&&!duel.fire.burning(OWN)&&mended==0&&hands>0&&h.hp()>0&&ceiling-h.hp()>=12;
        if(!allowed||press||shot>0||ownHit>0||sail>=-.25||abs(rudder)>.7||h.trim()>.045||h.speed()>.035){
            work=0;return 0;
        }
        if(++work<(hands==1?MEND+16:MEND))return 0;
        mended=min(ceiling-h.hp(),hands==1?MAX_PATCH-4:MAX_PATCH);
        allowed=false;work=0;return mended;
    }
    public int percent(){return work*100/(hands==1?MEND+16:MEND);}

    // A swimmer can be hauled in anywhere alongside either rail, including
    // the bow and stern, but never from a high speed pass or a distant ship.
    public static double reach(Hull flag,double px,double pz){
        double side=max(0,abs(flag.cross(px,pz))-BEAM*.5*NavalScreen.width(flag.id));
        double end=max(0,abs(flag.along(px,pz))-HALF_LENGTH*NavalScreen.length(flag.id));
        return hypot(side,end);
    }
    public static boolean recoverable(Hull flag,double px,double pz){
        return flag.hp()>0&&flag.speed()<=.089&&reach(flag,px,pz)<=6.0;
    }
}
