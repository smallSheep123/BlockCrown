package cn.blockcrown;

import cn.blockcrown.sim.Hoarding;
import cn.blockcrown.sim.SiegeBallistics;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;

/** Oil burns only on exposed terrain. For a few ticks a free fighter can
 * sidestep the spill in his own path. No pathfinding or block modification.
 * The five candidate steps are tested at most twice per tick for the army. */
final class SiegeOil {
    private record Spill(Vec3 center,DamageSource source,boolean outside,int until){}
    private record Detour(Spill fire,Vec3 point,int end,int ready){}
    private final ArrayList<Spill> embers=new ArrayList<>(3);
    private final IdentityHashMap<Soldier,Detour> routes=new IdentityHashMap<>();
    private final Siege wall;
    private final SiegeArtillery field;
    private int remaining,warned;
    int attempts,escaped,noPath,yielded;
    SiegeOil(Siege wall,SiegeArtillery field){this.wall=wall;this.field=field;}

    void light(Vec3 p,DamageSource source,boolean outside){
        embers.add(new Spill(p,source,outside,wall.age+60));
    }
    int active(){return embers.size();}
    boolean across(boolean outside,Vec3 from,Vec3 to){
        for(int i=0;i<embers.size();i++){
            var e=embers.get(i);
            if(outside==e.outside||!needed(e))continue;
            var p=e.center;
            if(Hoarding.crossesFire(from.x-p.x,from.y-p.y,from.z-p.z,to.x-p.x,to.y-p.y,to.z-p.z))return true;
        }
        return false;
    }
    int avoiding(){return routes.size();}
    boolean escaping(Soldier s){
        var d=routes.get(s);
        return d!=null&&d.point!=null&&wall.age<d.end;
    }
    void clear(){embers.clear();routes.clear();}

    boolean nearAllies(Vec3 p){
        double radius=SiegeBallistics.radius(true);
        for(var man:field.men){
            if(!man.friendly()||!man.isAlive()||man.distanceToSqr(p)>24)continue;
            var mid=man.getBoundingBox().getCenter();
            if(mid.distanceToSqr(p)<radius*radius&&field.missiles.clear(p,mid))return true;
        }
        return false;
    }
    private void burn(Spill ember){
        for(int i=-1;i<field.men.size();i++){
            LivingEntity unit=i<0?wall.hero:field.men.get(i);
            if(!unit.isAlive()||field.outside(unit)==ember.outside||unit.distanceToSqr(ember.center)>Hoarding.FIRE_RADIUS_SQ)continue;
            if(field.missiles.clear(ember.center,unit.getBoundingBox().getCenter()))unit.hurt(ember.source,2.5f);
        }
    }
    void tick(){
        if(embers.isEmpty())return;
        remaining=2;
        for(int i=embers.size()-1;i>=0;i--){
            var e=embers.get(i);
            if(wall.age>=e.until){embers.remove(i);continue;}
            int age=e.until-wall.age;
            var p=e.center;
            if(age%4==0){
                double range=wall.hero.getEyePosition().distanceToSqr(p);
                boolean close=range<25;
                wall.level.sendParticles(ParticleTypes.FLAME,p.x,p.y+.18,p.z,close?3:9,.62,close?.05:.2,.62,close?.004:.023);
                wall.level.sendParticles(ParticleTypes.SMOKE,p.x,p.y+.51,p.z,close?1:3,.49,.25,.49,.022);
                // Keep the footprint visible without drawing fire through a
                // shutter. Skip rim rays beyond normal particle delivery.
                if(range<36*36){
                    var from=p.add(0,.35,0);
                    for(int k=0;k<4;k++){
                        double angle=age/4*.7+k*Math.PI/2;
                        Vec3 high=new Vec3(p.x+2.3*Math.cos(angle),p.y+.76,p.z+2.3*Math.sin(angle));
                        var floor=wall.level.clip(new ClipContext(high,high.add(0,-1.55,0),ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.ANY,wall.hero));
                        if(floor.getType()!=HitResult.Type.BLOCK||!wall.level.getFluidState(floor.getBlockPos()).isEmpty()||
                                floor.getLocation().distanceToSqr(p)>=Hoarding.FIRE_RADIUS_SQ)continue;
                        Vec3 rim=floor.getLocation().add(0,.12,0);
                        if(field.missiles.clear(from,rim.add(0,.35,0)))
                            wall.level.sendParticles(ParticleTypes.SMALL_FLAME,rim.x,rim.y,rim.z,1,.04,.01,.04,0);
                    }
                }
                if(needed(e)&&wall.age>=warned&&field.outside(wall.hero)!=e.outside&&
                    wall.hero.distanceToSqr(p)<Hoarding.FIRE_RADIUS_SQ&&
                    field.missiles.clear(p,wall.hero.getBoundingBox().getCenter())){
                    field.note("§c脚下有火，移出火圈");
                    warned=wall.age+23;
                }
            }
            if(age==12||age==28||age==44)burn(e);
        }
        if(embers.isEmpty())routes.clear();
    }
    /** No new avoidance once the last damage pulse has passed. */
    private boolean needed(Spill e){return e.until-wall.age>12;}
    boolean eligible(Soldier s){
        if(!wall.free(s)||!s.onGround()||s.parapet||s.impactAt>=0||s.marked!=null||wall.age<=wall.battle.readyAt(s)||
                wall.detail.reserved(s)||wall.ladders.carrier(s)||field.operator(s)||s.isUsingItem()&&!s.isBlocking())return false;
        var h=s.hand;
        return h!=null&&!h.cease&&h.step==null&&h.against==null&&h.opponent==null&&h.read==null&&
                h.follow==null&&h.holdUntil<=wall.age&&h.recover<=wall.age;
    }
    boolean safe(Soldier s,Vec3 point,boolean hostileOutside){
        // Check the swept body, not a single ray near eye level. Only
        // flat, supported sidewalks. Never step diagonally through a jamb,
        // a closed gate, another unit or a separate patch of burning oil.
        if(point==null||Math.abs(point.y-s.getY())>.18)return false;
        var delta=point.subtract(s.position());
        if(delta.horizontalDistanceSqr()>16)return false;
        for(int i=0;i<embers.size();i++){
            var e=embers.get(i);
            if(e.outside==hostileOutside&&Math.abs(e.center.y-s.getY())<=1.65&&needed(e)&&
                !Hoarding.escapes(e.center.x-s.getX(),e.center.z-s.getZ(),delta.x,delta.z))return false;
        }
        var box=s.getBoundingBox().deflate(.012).expandTowards(delta.x,0,delta.z);
        if(!wall.level.noCollision(s,box))return false;
        if(wall.cart!=null&&box.intersects(wall.cart.getX()-1.39,wall.cart.getY(),wall.cart.getZ()-2.4,
            wall.cart.getX()+1.39,wall.cart.getY()+3.03,wall.cart.getZ()+2.4))return false;
        for(int i=1;i<=3;i++){
            var floor=wall.ground.exact(Mth.floor(s.getX()+delta.x*i/4),Mth.floor(s.getZ()+delta.z*i/4),true);
            if(floor==null||Math.abs(floor.y-s.getY())>.18)return false;
        }
        return true;
    }
    private Vec3 exit(Soldier s,Spill fire,double dx,int ahead){
        int side=Hoarding.side(dx,s.file);
        for(int i=0;i<Hoarding.STEPS;i++){
            double x=s.getX()+Hoarding.lateral(i,side)*2.91;
            double z=s.getZ()+Hoarding.advance(i)*ahead;
            var point=wall.ground.exact(Mth.floor(x),Mth.floor(z),true);
            if(safe(s,point,fire.outside))return point;
        }
        return null;
    }
    private boolean moving(Soldier s,Detour d){
        if(d.point==null||wall.age>=d.end||!needed(d.fire)||s.distanceToSqr(d.point)<.3||
                Math.abs(s.getY()-d.point.y)>.24)return false;
        s.getMoveControl().setWantedPosition(d.point.x,d.point.y,d.point.z,1.23);
        return true;
    }
    boolean guide(Soldier s){
        if(embers.isEmpty())return false;
        var d=routes.get(s);
        if(d==null&&((wall.age+s.file)%5!=0||remaining==0))return false;
        if(!eligible(s)){
            if(d!=null&&d.point!=null&&wall.age<d.end){
                routes.put(s,new Detour(d.fire,null,wall.age,d.ready));yielded++;
            }
            return false;
        }
        if(d!=null){
            // Needing a detour is not the same as surviving one. The order
            // may have been interrupted or the escape may have been blocked.
            if(d.point!=null&&s.friendly()&&wall.age<=d.end&&s.distanceToSqr(d.point)<.65&&
                s.distanceToSqr(d.fire.center)>Hoarding.FIRE_RADIUS_SQ)wall.voices.around(s);
            if(moving(s,d))return true;
            if(wall.age<d.ready||(wall.age+s.file)%5!=0||remaining==0)return false;
        }
        boolean outside=wall.attacking(s);
        int ahead=outside?1:-1;
        for(int i=embers.size()-1;i>=0;i--){
            var e=embers.get(i);
            if(e.outside==outside||!needed(e)||d!=null&&d.fire==e||Math.abs(e.center.y-s.getY())>1.65)continue;
            double dx=e.center.x-s.getX(),dz=e.center.z-s.getZ();
            if(!Hoarding.threatened(dx,dz,ahead))continue;
            if(!field.missiles.clear(e.center,s.getBoundingBox().getCenter()))continue;
            attempts++;remaining--;
            var to=exit(s,e,dx,ahead);
            // A trapped or pinned unit remains able to defend itself. It
            // never waits for a corridor to be found or the oil to burn out.
            var plan=new Detour(e,to,wall.age+Hoarding.MOVE,wall.age+Hoarding.RETRY);
            routes.put(s,plan);
            if(to==null){noPath++;return false;}
            escaped++;wall.battle.disengage(s);s.getNavigation().stop();s.repath=0;
            if(Math.abs(to.x-s.getX())>1&&Hoarding.sidestep(s.gesture(),s.gestureTime(s.tickCount)))
                s.stepAside((to.x-s.getX())*ahead>0?-1:1);
            return moving(s,plan);
        }
        return false;
    }
}
