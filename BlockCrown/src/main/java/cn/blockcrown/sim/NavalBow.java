package cn.blockcrown.sim;

import static java.lang.Math.*;

/**
 * Room to take a short step before nocking, on one of the two locked
 * fighting decks. Take a local snapshot of only the existing crew. The
 * stationary arc is a reason to move, never permission to release an
 * arrow: actual draw, lead, spread, cover and impact still belong to Archery.
 */
public final class NavalBow {
    private static final int LIMIT=32;
    private final double[] px=new double[LIMIT],pz=new double[LIMIT],base=new double[LIMIT],
        top=new double[LIMIT],size=new double[LIMIT];
    private final boolean[] ally=new boolean[LIMIT];
    private final BowShot bow=new BowShot();
    private int bodies;
    public record Foot(double x,double z){}
    public void reset(){bodies=0;}
    public void add(boolean protect,double x,double z,double feet,double head,double radius){
        if(bodies>=LIMIT){bodies=LIMIT+1;return;}
        int i=bodies++;
        px[i]=x;pz[i]=z;size[i]=radius;ally[i]=protect;base[i]=feet;top[i]=head;
    }
    public static boolean free(int order){return BowShot.mayStep(order,false,false);}
    private boolean open(NavalDuel d,double x,double z,double eye,double tx,double tz,double height){
        if(d.mastBetween(x,z,tx,tz))return false;
        var arc=bow.aim(tx-x,height-eye,tz-z);
        if(arc==null)return false;
        for(int i=0;i<bodies;i++)if(ally[i]){
            double a=px[i]-x,b=pz[i]-z,r=size[i]+.38;
            if(arc.blocked(a-r,base[i]-eye-.38,b-r,a+r,top[i]-eye+.38,b+r))return false;
        }
        return true;
    }
    /** Collision ahead along a walk segment, including both endpoints. */
    private static boolean intersects(double x,double z,double dx,double dz,double bodyX,double bodyZ,double r){
        double a=bodyX-x,b=bodyZ-z,t=max(0,min(1,(dx*a+dz*b)/(dx*dx+dz*dz)));
        a-=t*dx;b-=t*dz;
        return a*a+b*b<r*r;
    }
    private boolean passage(NavalDuel.Hull h,double x,double z,double dx,double dz){
        if(!h.contains(x+dx,z+dz,-.64))return false;
        if(intersects(x,z,dx,dz,h.x()+h.dx()*.72,h.z()+h.dz()*.72,.82))return false;
        for(int i=0;i<bodies;i++)
            if(intersects(x,z,dx,dz,px[i],pz[i],size[i]+.39))return false;
        return true;
    }
    /** X/Z are relative to the battle origin. All heights share one datum. */
    public Foot choose(NavalDuel d,int ship,int order,int hand,double x,double z,double eye,
                       double tx,double tz,double height){
        if(!d.boarded()||d.ended()||!free(order)||bodies>LIMIT||
            (ship!=NavalDuel.OWN&&ship!=NavalDuel.RAIDER))return null;
        var h=d.hull(ship);
        double dx=tx-x,dz=tz-z,range=hypot(dx,dz);
        if(!h.contains(x,z,-.20)||range<4.25||range>=TroopKit.bowRange(false))return null;
        for(int i=0;i<bodies;i++)if(!ally[i]&&hypot(px[i]-x,pz[i]-z)<3.5)return null;
        if(open(d,x,z,eye,tx,tz,height))return null;
        // Neither an extra retreat nor a change of deck. Prefer a single
        // short sidestep. A blocked rail leaves the opposite hand available.
        for(int i=0;i<4;i++){
            double stride=(i<2?1.03:1.52)*(((i+hand)&1)==0?1:-1);
            double u=stride*dz/range,v=-stride*dx/range;
            if(passage(h,x,z,u,v)&&open(d,x+u,z+v,eye,tx,tz,height))
                return new Foot(x+u,z+v);
        }
        return null;
    }
}
