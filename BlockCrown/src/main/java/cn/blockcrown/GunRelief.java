package cn.blockcrown;

import cn.blockcrown.sim.BatteryOrder;
import cn.blockcrown.sim.SiegeBallistics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** One station can call one nearby volunteer after an actual casualty.
 * No casualty, no search: an unstaffed deployment or a recall is final.
 * The gun is unavailable to automatic fire during the walk and handover. */
final class GunRelief {
    private final Siege wall;
    private final SiegeArtillery.Gun gun;
    private int seek=-1,deadline,still,progress,avoid,footUntil;
    private double best;
    private Vec3 point;
    private Soldier blocked;
    Soldier runner;
    int inquiries,sent,arrivals,aborted,fireStops,nudges;
    GunRelief(Siege wall,SiegeArtillery.Gun gun){
        this.wall=wall;this.gun=gun;
    }
    void casualty(){seek=wall.age+10;}
    private void detach(){
        if(runner!=null&&runner.isAlive()){
            runner.getNavigation().stop();runner.repath=0;
        }
        runner=null;point=null;still=footUntil=0;
    }
    void interrupt(){
        if(runner==null)return;
        aborted++;detach();seek=wall.age+19;
    }
    void clear(){
        if(runner!=null)detach();
        seek=-1;blocked=null;
    }
    private boolean assigned(Soldier s){
        if(s.captain()||s.auxiliary||s.watchman&&!s.parapet||s.inside||s.marked!=null||s.impactAt>=0||
            s.friendly()&&!wall.battle.commands(s)||wall.battle.signalled(s))return true;
        if(s.hurtTime>0||s.isUsingItem()&&!s.isBlocking()||s.hand!=null&&
            (s.hand.cease||s.hand.step!=null||s.hand.holdUntil>wall.age||s.hand.recover>wall.age))return true;
        if(wall.detail.reserved(s)||wall.detail.breakingRam(s)||wall.artillery.throwing(s)||
            wall.gallery.working(s)||wall.fires.working(s)||wall.axes.working(s)||wall.redoubt.guide(s)||
            wall.ladders.detailed(s)||wall.tactics.seat(s)>=0||wall.artillery.missiles.oil.escaping(s))return true;
        if(!gun.outside)return Math.abs(s.getX()-wall.x-.5)<5.5; // the gate hoarding keeps its sentries
        if(s.getZ()>=wall.z-4)return true;
        return wall.cart!=null&&wall.pushing()&&Math.abs(wall.cartZ()-s.getZ())<5.5&&Math.abs(s.getX()-wall.x-.5)<4.9&&
            Math.abs(s.getY()-wall.cart.getY())<4.8;
    }
    boolean free(Soldier s){
        return s.level()==wall.level&&wall.attacking(s)==gun.outside&&wall.free(s)&&
            wall.age>=wall.battle.readyAt(s)&&s.parapet!=gun.outside&&!assigned(s);
    }
    boolean near(Soldier s){
        return BatteryOrder.candidate(gun.outside,s.parapet,s.role,s.watchman&&!s.parapet,
            s.distanceToSqr(gun.rig),s.getY()-gun.rig.getY());
    }
    boolean clearSight(Soldier s){
        return wall.artillery.missiles.clear(s.getEyePosition(),gun.rig.position().add(0,1.15,0));
    }
    Vec3 station(Soldier s){
        var cart=gun.rig;
        double dx=s.getX()-cart.getX(),dz=s.getZ()-cart.getZ();
        int xx=cart.getBlockX(),zz=cart.getBlockZ();
        if(gun.outside&&Math.abs(dz)>Math.abs(dx))zz+=dz>0?2:-2;
        else xx+=dx>0?2:-2;
        Vec3 at=gun.outside?wall.ground.exact(xx,zz,false):wall.route.deck(xx,zz);
        if(at==null||Math.abs(at.y-cart.getY())>1.01)return null;
        return at;
    }
    /** Count only the active force on this side. Neither sentries nor
     * members doing other work count towards the two uncommitted files. */
    private boolean staff(boolean choose){
        int active=0,spare=0;
        Soldier closest=null;
        double distance=Double.POSITIVE_INFINITY;
        for(var s:wall.artillery.men){
            if(!s.isAlive()||s.isNoAi()||s.level()!=wall.level||wall.attacking(s)!=gun.outside)continue;
            active++;
            if(!free(s))continue;
            spare++;
            if(!choose||!s.onGround()||s==blocked&&wall.age<avoid||!near(s))continue;
            double d=s.distanceToSqr(gun.rig);
            if(d<distance){closest=s;distance=d;}
        }
        if(!BatteryOrder.replace(gun.outside,active,spare))return false;
        if(!choose)return true;
        if(closest==null)return false;
        if(wall.contested(closest,wall.artillery.men,5.5)||!clearSight(closest)){
            blocked=closest;avoid=wall.age+40;return false;
        }
        point=station(closest);
        if(point==null){blocked=closest;avoid=wall.age+51;return false;}
        if(wall.artillery.missiles.oil.across(gun.outside,closest.position(),point)){
            // The opposite flank may have a clear path. Do not run through
            // the spill or ban this soldier for the lifetime of the fire.
            blocked=closest;avoid=wall.age+12;seek=wall.age+6;fireStops++;return false;
        }
        runner=closest;sent++;deadline=wall.age+104;
        wall.voices.recruit(gun,runner);
        wall.battle.disengage(runner);
        if(runner.archery!=null)runner.archery.cancel(runner);
        if(runner.isUsingItem())runner.stopUsingItem();
        runner.getNavigation().stop();runner.repath=0;
        best=runner.distanceToSqr(point);progress=wall.age;
        return true;
    }
    /** At a drop a live path may keep steering back to the previous node.
     * Give the runner a few normal walking steps on clear, level ground.
     * Recheck the swept body and footing every tick, never skip a node on
     * a parapet. This does not refresh either of the progress deadlines. */
    private boolean pastDrop(Soldier s,double gap){
        if(!gun.outside||!s.onGround()||gap<=2.55*2.55||Math.abs(point.y-s.getY())>.08||
                wall.age>=footUntil&&wall.age-progress<4)return false;
        double scale=1.28/Math.sqrt(gap),dx=(point.x-s.getX())*scale,dz=(point.z-s.getZ())*scale;
        for(int i=1;i<=2;i++){
            var under=BlockPos.containing(s.getX()+dx*i*.5,s.getY()-.15,s.getZ()+dz*i*.5);
            if(!wall.level.hasChunkAt(under)||!wall.level.getBlockState(under).isCollisionShapeFullBlock(wall.level,under)
                    ||!wall.level.getFluidState(under.above()).isEmpty())return false;
        }
        if(wall.level.getBlockCollisions(s,s.getBoundingBox().deflate(.01).expandTowards(dx,0,dz)).iterator().hasNext()
                ||!wall.artillery.missiles.clear(s.getEyePosition(),point.add(0,1.42,0)))return false;
        if(wall.age>=footUntil){footUntil=wall.age+9;nudges++;}
        return true;
    }
    void tick(){
        if(seek<0)return;
        if(runner==null){
            if(wall.age<seek)return;
            inquiries++;seek=wall.age+19;
            if(!staff(true))return;
        }
        var s=runner;
        if(wall.artillery.missiles.oil.across(gun.outside,s.position(),point)){
            fireStops++;interrupt();return;
        }
        if(!free(s)||!near(s)||wall.age%10==0&&!staff(false)||
            wall.age%4==0&&wall.contested(s,wall.artillery.men,4.5)){
            interrupt();return;
        }
        var cart=gun.rig;
        double gap=s.distanceToSqr(point);
        if(gap<best-.16){progress=wall.age;best=gap;}
        if(wall.age-progress>26||wall.age>deadline){
            blocked=s;avoid=wall.age+80;
            interrupt();return;
        }
        if(s.onGround()&&SiegeBallistics.inReach(s.getX()-cart.getX(),s.getY()-cart.getY(),s.getZ()-cart.getZ())
            &&clearSight(s)){
            s.getNavigation().stop();s.getLookControl().setLookAt(cart,50,40);
            if(++still<4)return;
            if(!staff(false)||wall.contested(s,wall.artillery.men,4.5)){interrupt();return;}
            gun.crew=s;gun.working=true;arrivals++;clear();
            gun.seek=Math.max(gun.seek,wall.age+17+SiegeBallistics.PULL);
        }else{
            still=0;
            // Navigation can finish a block short of its requested tile.
            // Walk the last clear steps with normal collision. A blocked
            // crank keeps the same timeout, sight and hand-reach tests.
            if((gap<=2.55*2.55&&Math.abs(point.y-s.getY())<=1.05&&
                    wall.artillery.missiles.clear(s.getEyePosition(),point.add(0,1.42,0)))||pastDrop(s,gap)){
                if(!s.getNavigation().isDone())s.getNavigation().stop();
                s.repath=0;
                s.getMoveControl().setWantedPosition(point.x,point.y,point.z,1.07);
            }else if(s.repath==0||wall.age%5==0)wall.battle.move(s,point,1.07);
        }
    }
}
