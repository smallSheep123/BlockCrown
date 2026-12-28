package cn.blockcrown;

import cn.blockcrown.sim.Hoarding;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import java.util.IdentityHashMap;

/** A single physical drop, its audible warning, and at most one short
 * manoeuvre per free fighter. Manned work and formation orders take precedence. */
final class StoneScatter {
    private final Siege wall;
    private Vec3 centre;
    private int started,next,remaining;
    private record Escape(Vec3 target,boolean atRisk){}
    private static final Escape STAY=new Escape(null,false);
    private final IdentityHashMap<Soldier,Escape> plans=new IdentityHashMap<>();
    int attempts,stepped,trapped;
    StoneScatter(Siege wall){this.wall=wall;}
    void warn(Vec3 point){
        centre=new Vec3(point.x,wall.y+.72,point.z);
        started=wall.age;
    }
    void clear(){centre=null;plans.clear();}
    boolean moving(Soldier s){
        var p=plans.get(s);
        return p!=null&&p!=STAY;
    }
    Soldier survivor(){
        if(centre==null||plans.isEmpty())return null;
        for(var s:wall.artillery.men){
            var plan=plans.get(s);
            if(plan!=null&&plan.atRisk&&s.isAlive()&&s.friendly()&&
                s.position().subtract(centre).horizontalDistanceSqr()>=Hoarding.RADIUS*Hoarding.RADIUS)return s;
        }
        return null;
    }
    private Vec3 landing(Soldier s,double dx,double dz){
        int side=Hoarding.side(dx,s.file);
        for(int i=0;i<8;i++){
            // A runner exactly on the centre line can be between block
            // centres. Keep the last sidestep truly lateral; rounding its
            // depth could force an otherwise safe step towards the stone.
            double x=i==4||i==7?0:(i%2==0?side:-side)*(i>4?Hoarding.SIDESTEP:3);
            double z=i==7?Hoarding.SIDESTEP:i==4?3:i<2?2:0;
            int bx=Mth.floor(s.getX()+x),bz=Mth.floor(s.getZ()+z);
            if(i<5){x=bx+.5-s.getX();z=bz+.5-s.getZ();}
            if(!Hoarding.clears(dx,dz,x,z))continue;
            Vec3 to=wall.ground.exact(bx,bz,true);
            if(i>4&&to!=null)to=new Vec3(s.getX()+x,to.y,s.getZ());
            if(to==null||!wall.artillery.missiles.oil.safe(s,to,false))continue;
            boolean booked=false;
            for(var other:plans.values())if(other!=STAY&&other.target.distanceToSqr(to)<1.3){booked=true;break;}
            if(!booked)return to;
        }
        return null;
    }
    boolean guide(Soldier s){
        if(centre==null||s.inside||s.parapet||!wall.attacking(s))return false;
        int age=wall.age-started;
        var current=plans.get(s);
        if(current==STAY||age>Hoarding.PULL+Hoarding.FALL+3)return false;
        Vec3 to=current==null?null:current.target;
        var oil=wall.artillery.missiles.oil;
        if(to==null){
            double dx=centre.x-s.getX(),dz=centre.z-s.getZ();
            if(!Hoarding.warned(age,s.file,dx,dz)||Math.abs(s.getY()-wall.y)>1.4||
                !oil.eligible(s)||s.hurtTime>0||oil.escaping(s)||wall.battle.signalled(s))return false;
            if(next!=wall.age){next=wall.age;remaining=2;}
            if(remaining==0)return false;
            remaining--;attempts++;
            // Neither a second reaction to the same rock nor a pathfinder
            // retry loop. Trapped men can still fight or work on the gate.
            if(wall.contested(s,wall.artillery.men,3.65)||
                !wall.artillery.missiles.clear(centre,s.getBoundingBox().getCenter()))to=null;
            else to=landing(s,dx,dz);
            if(to==null){plans.put(s,STAY);trapped++;return false;}
            plans.put(s,new Escape(to,dx*dx+dz*dz<Hoarding.RADIUS*Hoarding.RADIUS));stepped++;
            wall.battle.disengage(s);s.getNavigation().stop();s.repath=0;
            if(s.isUsingItem())s.stopUsingItem();
            if(Math.abs(to.x-s.getX())>1&&Hoarding.sidestep(s.gesture(),s.gestureTime(s.tickCount)))
                s.stepAside(to.x>s.getX()?-1:1);
        }else if(!oil.eligible(s)||s.hurtTime>0||wall.battle.signalled(s)||
            Math.abs(to.y-s.getY())>.25||(wall.age+s.file)%3==0&&wall.contested(s,wall.artillery.men,3.15)){
            plans.put(s,STAY);return false;
        }
        if(s.distanceToSqr(to)<.06){
            // Stand clear only while this specific stone is overhead.
            s.getLookControl().setLookAt(wall.x+.5,wall.y+1,wall.z,42,35);
        }else s.getMoveControl().setWantedPosition(to.x,to.y,to.z,1.22);
        return true;
    }
}
