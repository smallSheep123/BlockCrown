package cn.blockcrown.sim;

import static cn.blockcrown.sim.NavalDuel.*;
import static java.lang.Math.*;

/** One waxed binding for the bow gun. Loose wool is the captain's to
 * spend, unlike goods consigned to the hold. Lives for this engagement
 * only and never places fire in the world. */
public final class NavalFire {
    private static final int WOOL=3;
    private static final class Brand {
        int age,damage;
        double heat,across,along,height;
        boolean cloth;
        void start(boolean sail,double u,double v,double y){
            cloth=sail;
            across=clamp(u,sail?4.55:2.89);
            along=sail?1.6:clamp(v,6.90);
            height=sail?max(3.34,min(9.83,y)):.28;
            heat=sail?36:25;
        }
        int tick(NavalDuel d,Hull h){
            if(heat<=0)return 0;
            if(h.hp()<=0||d.boarded()||++age>160){heat=0;return 0;}
            double sail=h.trim();
            double air=(1+cos(h.heading()-d.wind()))*.5*d.force();
            if(sail<.14)heat=max(0,heat-2.4);
            else heat=min(100,heat+.22+sail*(1+.56*air));
            if(heat<=0||age%(h==d.own?12:8)!=0)return 0;
            int hit=sail<.14?1:(h==d.own?2:heat>=75?5:4);
            int loss=min(h.hp(),hit);
            damage+=loss;
            return loss;
        }
    }
    private final Brand ship=new Brand(),enemy=new Brand();
    private final Campaign ledger;
    private final int ticket;
    private boolean requested;
    private int exposed;
    private Volley arrow;
    NavalFire(Campaign c){
        ledger=c;ticket=c==null?-1:c.mission.serial;
    }
    public void order(boolean down){requested=down;}
    public boolean armed(){return requested;}
    public boolean spent(){return arrow!=null;}
    public boolean supplied(){
        return !spent()&&ledger!=null&&ticket==ledger.mission.serial&&ledger.naval.engaged(ledger)&&ledger.cargo[WOOL]>0;
    }
    /** Charge once at release, never for ranging, reloading or a line
     * held because an escort is between us and the target. */
    boolean loose(Volley shot){
        if(!requested)return true;
        if(!supplied()||shot.source()!=OWN||shot.aim()==NavalWatch.AUTO)return false;
        ledger.cargo[WOOL]--;
        arrow=shot;
        return true;
    }
    public boolean lit(Volley v){return v!=null&&arrow==v;}
    void strike(Hull h,Volley v,double t,boolean cloth){
        if(h.id!=RAIDER||!lit(v)||h.hp()<=0)return;
        enemy.start(cloth,h.cross(v.x(t),v.z(t)),h.along(v.x(t),v.z(t)),v.height(t));
    }
    private static double clamp(double x,double radius){return max(-radius,min(radius,x));}
    private Brand mark(int id){return id==OWN?ship:enemy;}
    public boolean burning(int id){return (id==OWN||id==RAIDER)&&mark(id).heat>0;}
    public int heat(int id){return burning(id)?(int)ceil(mark(id).heat/4):0;}
    public int damage(int id){return mark(id).damage;}
    public double across(int id){return mark(id).across;}
    public double along(int id){return mark(id).along;}
    public double height(Hull h){
        var b=mark(h.id);
        return b.cloth?max(b.height,9.86-6.56*(.18+.82*h.trim())):b.height;
    }
    public boolean exposed(){return exposed>0;}
    public boolean fighting(){return burning(RAIDER)&&enemy.age>=9;}

    /** A raised sail can catch a sustained shower of embers downwind.
     * Check the actual distance from the hot patch to the other yard,
     * rather than penalising every close approach. */
    private boolean downwind(NavalDuel d){
        var a=d.own;var b=d.foe;
        double u=a.x()+a.dx()*1.6-(b.x()+b.dx()*enemy.along-b.dz()*enemy.across);
        double v=a.z()+a.dz()*1.6-(b.z()+b.dz()*enemy.along+b.dx()*enemy.across);
        double dx=sin(d.wind()),dz=-cos(d.wind()),reach=u*dx+v*dz;
        if(reach<1||reach>15+d.force()*7)return false;
        double yard=4.8*abs(dx*a.dx()+dz*a.dz());
        return abs(u*dz-v*dx)<yard+1.7+reach*(.065+.034*d.force());
    }
    void wind(NavalDuel d){
        if(burning(RAIDER)&&d.foe.hp()>0&&d.own.hp()>0&&ship.age==0&&
            d.phase()==Phase.SAIL&&d.own.trim()>.26&&downwind(d)){
            if(++exposed>=18){
                ship.start(true,sin(d.own.heading()-d.wind())*2.9,1.6,3.4);
                exposed=0;
            }
        }else exposed=0;
    }
    int loss(NavalDuel d,Hull h){return mark(h.id).tick(d,h);}
}
