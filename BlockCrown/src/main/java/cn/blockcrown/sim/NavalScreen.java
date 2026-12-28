package cn.blockcrown.sim;

import static cn.blockcrown.sim.NavalDuel.*;
import static java.lang.Math.*;

/** Hulls, masts and canvas in a bow gun's line of fire. Predict
 * along the observed course, then sweep each real flight segment again.
 * A vessel can turn into or out of the ray after the weapon was loosed. */
final class NavalScreen {
    private NavalScreen(){}
    static final double TRADER_X=.83,TRADER_Y=.89,TRADER_Z=.84,
        CUTTER_X=.71,CUTTER_Y=.87,CUTTER_Z=.73;
    static double width(int id){return id==MERCHANT?TRADER_X:id>=CUTTER?CUTTER_X:1;}
    static double length(int id){return id==MERCHANT?TRADER_Z:id>=CUTTER?CUTTER_Z:1;}
    static double rail(int id){return 1.89*rise(id);}
    static double rise(int id){return id==MERCHANT?TRADER_Y:id>=CUTTER?CUTTER_Y:1;}
    /** Return the first contact in [0,1] or +infinity. The arc is concave:
     * evaluate its high point as well as the entry and exit heights. */
    private static double box(Volley v,double lo,double hi,double x,double z,double dx,double dz,
                              double half,double radius,double bottom,double top){
        if(abs(dx)<1e-8){
            if(abs(x)>half)return Double.POSITIVE_INFINITY;
        }else{
            double a=(-half-x)/dx,b=(half-x)/dx;
            lo=max(lo,min(a,b));hi=min(hi,max(a,b));
        }
        if(hi<lo)return Double.POSITIVE_INFINITY;
        if(abs(dz)<1e-8){
            if(abs(z)>radius)return Double.POSITIVE_INFINITY;
        }else{
            double a=(-radius-z)/dz,b=(radius-z)/dz;
            lo=max(lo,min(a,b));hi=min(hi,max(a,b));
        }
        if(hi<lo)return Double.POSITIVE_INFINITY;
        double start=v.height(lo),end=v.height(hi);
        if(start>=bottom&&start<=top)return lo;
        if(min(start,end)>top)return Double.POSITIVE_INFINITY;
        double peak=min(hi,max(lo,.5+(v.height()-1.42)/(8*min(7,v.flight()*.18))));
        if(v.height(peak)<bottom)return Double.POSITIVE_INFINITY;
        // Only reached for vertical entry while already over the hull.
        boolean rising=start<bottom;
        if(rising)hi=peak;else lo=peak;
        for(int n=0;n<8;n++){
            double mid=(lo+hi)*.5,h=v.height(mid);
            if(rising?h<bottom:h>top)lo=mid;else hi=mid;
        }
        return hi;
    }
    /** A negative age asks for a firing solution. Otherwise the ship is
     * at this tick's position and the ray spans just the last tick. */
    static double contact(Volley v,Hull h,int age){
        // The raider may shoot through a gap even when its forecast
        // intersects a guard. Actual intervening ships still stop the
        // bolt, at the first point of contact with deck, mast or sail.
        if(h.id==v.source()||h.id==v.target()||h.hp()<=0||age==0||
            age<0&&v.source()==RAIDER)return Double.POSITIVE_INFINITY;
        double lo=age<0?0:max(0,(age-1.)/v.flight()),hi=age<0?1:min(1,age/(double)v.flight());
        double ageNow=max(0,age);
        double ux=h.dx(),uz=h.dz(),vx=h.vx(),vz=h.vz();
        double ax=v.x()-h.x()+vx*ageNow,az=v.z()-h.z()+vz*ageNow;
        double sx=v.aimX()-v.x()-vx*v.flight(),sz=v.aimZ()-v.z()-vz*v.flight();
        double nearest=max(lo,min(hi,-(ax*sx+az*sz)/max(1e-9,sx*sx+sz*sz)));
        double px=ax+sx*nearest,pz=az+sz*nearest;
        if(px*px+pz*pz>72)return Double.POSITIVE_INFINITY;
        double scaleX=width(h.id),scaleY=rise(h.id),scaleZ=length(h.id);
        double x=(az*ux-ax*uz)/scaleX,z=(ax*ux+az*uz)/scaleZ;
        double dx=(sz*ux-sx*uz)/scaleX,dz=(sx*ux+sz*uz)/scaleZ;
        double floor=box(v,lo,hi,x,z,dx,dz,BEAM*.5,HALF_LENGTH,-1.74,rail(h.id));
        double post=box(v,lo,hi,x,z-.72,dx,dz,.26,.26,0,12.18*scaleY);
        double sheet=box(v,lo,hi,x,z-1.6,dx,dz,4.8,2.8,
            (9.93-6.56*(.18+.82*h.trim()))*scaleY,10.02*scaleY);
        return min(floor,min(post,sheet));
    }
    static int blocking(NavalDuel d,Volley v){
        int id=-1;
        double best=Double.POSITIVE_INFINITY;
        for(int i=0;i<d.size();i++){
            double t=contact(v,d.hull(i),-1);
            if(t<best){best=t;id=i;}
        }
        return id;
    }
}
