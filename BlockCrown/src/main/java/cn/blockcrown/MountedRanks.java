package cn.blockcrown;

import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.RidingLine;
import cn.blockcrown.sim.RallyTrail;
import cn.blockcrown.sim.Terrain;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.phys.Vec3;
import java.util.IdentityHashMap;
import java.util.List;

/** Only an open-field company uses the circuits. Vanilla horse navigation
 * remains authoritative; no teleport, velocity override or rider animation
 * hook. The launch order and the enemy leader's first move live in Battle. */
final class MountedRanks {
    private final Battle battle;
    private final FieldGround ground;
    private final FieldPlan arena;
    private final net.minecraft.core.BlockPos.MutableBlockPos clearance=new net.minecraft.core.BlockPos.MutableBlockPos();
    private final IdentityHashMap<Soldier,Rider> riders=new IdentityHashMap<>();
    private final java.util.ArrayList<Rider> commanded=new java.util.ArrayList<>();
    private static final class Rider {
        final Soldier owner;
        final int slot;
        final RidingLine.Circuit turn=new RidingLine.Circuit();
        final RidingLine.Approach approach=new RidingLine.Approach();
        int passes;
        Vec3 station;
        double hitX,hitZ;
        int retry,regroupAt;
        int sx,sz;
        final RallyTrail.Halt halt=new RallyTrail.Halt();
        Vec3 divert;
        int until,blocked,finishAt;
        RidingLine.Place finish;
        Rider(Soldier s,int seat){owner=s;slot=seat;}
    }
    int friendlyPasses,enemyPasses,secondPasses,turns,checked,aborted;
    private int budgetAt=-1,spent;
    int diverted,shifted,peak;
    MountedRanks(Battle battle,FieldGround ground,List<Soldier> company,FieldPlan plan){
        this.battle=battle;this.ground=ground;arena=plan;
        int own=0,allies=0,other=0;
        for(Soldier s:company)if(s.role==3){
            int seat=!s.friendly()?other++:battle.commands(s)?own++:allies++;
            var r=new Rider(s,seat);
            riders.put(s,r);
            if(battle.commands(s))commanded.add(r);
        }
    }
    boolean circling(Soldier s){
        var r=riders.get(s);return r!=null&&r.turn.active();
    }
    RidingLine.Approach approach(Soldier s){
        var r=riders.get(s);return r==null?null:r.approach;
    }
    void clear(Soldier s){
        var r=riders.get(s);
        if(r!=null){r.turn.clear();r.station=null;r.halt.clear();r.divert=null;r.blocked=0;r.finish=null;}
        if(s.gesture()==Motion.LEVEL)s.motion(Motion.CALM);
    }
    private int floor(int x,int z){
        if(!Terrain.inside(x,z)||Math.abs(x-arena.x())>78||Math.abs(z-arena.z())>78||
                !ground.level.hasChunk(x>>4,z>>4))return RidingLine.CLOSED;
        var col=ground.atlas.column(x,z);
        return col.flooded()||col.span()?RidingLine.CLOSED:col.floor()+1;
    }
    private Vec3 berth(int x,int z){
        if(floor(x,z)==RidingLine.CLOSED)return null;
        Vec3 ref=ground.exact(x,z,true);
        if(ref==null||!ground.level.hasChunk((x-1)>>4,(z-1)>>4)||!ground.level.hasChunk((x+1)>>4,(z-1)>>4)||
                !ground.level.hasChunk((x-1)>>4,(z+1)>>4)||!ground.level.hasChunk((x+1)>>4,(z+1)>>4))return null;
        return ground.clearance(ref)?ref:null;
    }
    /** Test the trunk and saddle above the sampled surface, on release only.
     * A height-only probe would run straight into a tree on meadow tiles. */
    private int track(int x,int z){
        int feet=floor(x,z);
        if(feet==RidingLine.CLOSED)return feet;
        for(int i=0;i<3;i++){
            clearance.set(x,feet+i,z);
            var block=ground.level.getBlockState(clearance);
            if(!block.isAir()&&!block.getCollisionShape(ground.level,clearance).isEmpty())return RidingLine.CLOSED;
        }
        return feet;
    }
    /** Distinct rider slots rather than the mixed infantry file number. */
    Vec3 station(Soldier s,int order,Vec3 pivot,double yaw){
        var r=riders.get(s);
        if(r==null||!(s.getVehicle() instanceof Horse h))return null;
        var v=RidingLine.wing(r.slot,order);
        int x=(int)Math.floor(pivot.x+Math.cos(yaw)*v.x()-Math.sin(yaw)*v.z());
        int z=(int)Math.floor(pivot.z+Math.sin(yaw)*v.x()+Math.cos(yaw)*v.z());
        if(r.sx==x&&r.sz==z){
            if(r.station!=null)return r.station;
            if(battle.time()<r.blocked)return h.position();
        }
        r.sx=x;r.sz=z;
        r.station=post(r,x,z);
        // A step or a tree may displace the slot. Reserve the replacement
        // before the next rider picks a station on the same wing.
        for(int i=0;r.station==null&&i<4;i++){
            int sign=(i%2==0?1:-1)*(v.x()<0?-1:1);
            r.station=post(r,x+(i<2?0:sign),z+(i<2?sign:0));
        }
        // A trunk occupies its own column and the margins of all four
        // neighbours. Try actual horse-sized clearings just beyond them.
        if(r.station==null){
            int side=v.x()<0?-1:1;
            for(int i=0;i<RallyTrail.EXTRA&&probe();i++){
                var other=post(r,x+RallyTrail.x(i,side),z+RallyTrail.z(i));
                if(other!=null&&Math.abs(other.y-pivot.y)<5.5){
                    r.station=other;shifted++;break;
                }
            }
            if(r.station==null)r.blocked=battle.time()+12+r.slot%5;
        }
        return r.station==null?h.position():r.station;
    }
    private boolean probe(){
        int time=battle.time();
        if(budgetAt!=time){budgetAt=time;spent=0;}
        if(spent>=RallyTrail.BUDGET)return false;
        peak=Math.max(peak,++spent);
        return true;
    }
    /** A loaded, level side step can clear the edge of a tree or the
     * stationary head of another formation. Never steer a charge here. */
    Vec3 follow(Soldier s,Vec3 goal){
        if(!(s.getVehicle() instanceof Horse h))return goal;
        Rider r=riders.get(s);
        if(r==null)return goal;
        int now=battle.time();
        if(r.divert!=null){
            if(now<r.until&&h.distanceToSqr(r.divert)>1.8&&h.distanceToSqr(goal)>9)return r.divert;
            r.divert=null;s.repath=0;
        }
        int side=r.halt.check(now,h.getX(),h.getZ(),goal.x,goal.z,(r.slot&1)==0?-1:1);
        if(side==0)return goal;
        for(int i=0;i<2&&probe();i++){
            var pin=RallyTrail.pass(h.getX(),h.getZ(),goal.x,goal.z,i==0?side:-side);
            if(pin==null)break;
            Vec3 at=post(r,(int)Math.floor(pin.x()),(int)Math.floor(pin.z()));
            if(at==null||Math.abs(h.getY()-at.y)>1.2)continue;
            s.repath=0;r.until=now+23;diverted++;
            return r.divert=at;
        }
        return goal;
    }
    private Vec3 post(Rider self,int x,int z){
        for(int i=0;i<commanded.size();i++){
            var r=commanded.get(i);
            if(r==self||r.station==null||!r.owner.isAlive()||!r.owner.isPassenger())continue;
            double dx=x+.5-r.station.x,dz=z+.5-r.station.z;
            if(dx*dx+dz*dz<5)return null;
        }
        return berth(x,z);
    }
    /** Only extrapolate visible, recent movement. Infantry, closed ground,
     * obstacles and a committed shaft retain vanilla pursuit. */
    Vec3 lead(Soldier s,LivingEntity foe){
        if(!(s.getVehicle() instanceof Horse h)||(s.lance!=null&&s.lance.gauge()>69))return null;
        var p=RidingLine.lead(h.getX(),h.getZ(),foe.getX(),foe.getZ(),
                foe.getX()-foe.xo,foe.getZ()-foe.zo,h.getDeltaMovement().horizontalDistance());
        if(p==null)return null;
        int height=floor((int)Math.floor(p.x()),(int)Math.floor(p.z()));
        return height==RidingLine.CLOSED||Math.abs(height-foe.getY())>2.3?null:new Vec3(p.x(),height,p.z());
    }
    /** At full speed a horse can cover the whole useful contact window
     * between AI decisions. Only inspect the already reserved opponent.
     * The ordinary wind-up, impact ray and armour checks still apply. */
    boolean contact(Soldier s,int now){
        var foe=s.opponent;
        boolean free=foe!=null&&s.marked==null&&now>=s.nextStrike&&Battle.carried(s,s.lance)&&
                foe.isAlive()&&!circling(s);
        boolean show=free&&s.lance.lowering(foe.getX(),foe.getZ())&&
                (battle.fieldOrder(s)==0||battle.fieldOrder(s)==5)&&s.hurtTime==0;
        if(s.gesture()==Motion.LEVEL){
            if(!show)s.motion(Motion.CALM);
        }else if(show&&!s.isUsingItem()&&s.gestureTime(s.tickCount)>=Motion.duration(s.gesture())&&
                s.hasLineOfSight(foe))s.motion(Motion.LEVEL);
        if(!free||s.distanceToSqr(foe)>18.49)return false;
        int order=battle.fieldOrder(s);
        if(!s.lance.couch(order,foe.getX(),foe.getZ())||!s.hasLineOfSight(foe))return false;
        if(s.isUsingItem())s.stopUsingItem();
        if(!battle.blades.start(s,foe,now,false,false))return false;
        var r=riders.get(s);
        if(r!=null){
            r.finish=null;
            if(s.gesture()==Motion.COUCH&&s.getVehicle() instanceof Horse h&&
                    h.position().subtract(foe.position()).horizontalDistanceSqr()>4&&battle.lanceLane(s,foe)){
                r.finishAt=s.impactAt;
                r.finish=RidingLine.finish(h.getX(),h.getBlockY(),h.getZ(),s.strikeLine.x,s.strikeLine.z,this::track);
                guide(s,now);
            }
        }
        return true;
    }
    /** Keep the point on its original approach. A single short order
     * to the horse's own controller replaces the stale side waypoint.
     * The engine still applies acceleration, collision and terrain.
     * Never steer a human rider or home in on a dodging target. */
    void guide(Soldier s,int now){
        var r=riders.get(s);
        if(r==null||r.finish==null)return;
        var p=r.finish;
        int order=battle.fieldOrder(s);
        if(s.marked==null||!s.marked.isAlive()||now>=s.impactAt||s.impactAt!=r.finishAt||s.gesture()!=Motion.COUCH||
                order!=0&&order!=5||!Battle.carried(s,s.lance)||!(s.getVehicle() instanceof Horse h)){
            r.finish=null;return;
        }
        h.getNavigation().stop();
        s.repath=0;
        h.getMoveControl().setWantedPosition(p.x(),p.y(),p.z(),1.31);
    }
    /** A second run is a new commitment: it must build real speed again.
     * Both turn points are relative to the impact, never to the first line. */
    void leave(Soldier s,Vec3 bearing,boolean shield,int now){
        if(!(s.getVehicle() instanceof Horse horse))return;
        var r=riders.get(s);if(r==null)return;
        if(shield)checked++;
        else{
            if(s.friendly())friendlyPasses++;else enemyPasses++;
            if(++r.passes>1)secondPasses++;
        }
        wheel(s,horse,r,bearing,shield,now);
    }
    /** A horse checked by the ground can still exchange two short thrusts,
     * then fall away for another approach. Neither a pass nor a shield hit.
     * Keep fighting in place if there is no safe lane out. */
    void regroup(Soldier s,Vec3 bearing,int now){
        if(!(s.getVehicle() instanceof Horse horse)||s.combo<2||s.lance==null||s.lance.recovering())return;
        var r=riders.get(s);
        if(r==null||r.turn.active()||now<r.regroupAt)return;
        wheel(s,horse,r,bearing,true,now);
        if(r.turn.active())s.lance.spend(RidingLine.REST);
    }
    private void wheel(Soldier s,Horse horse,Rider r,Vec3 bearing,boolean shield,int now){
        int order=battle.fieldOrder(s);if(order!=0&&order!=5)return;
        r.regroupAt=now+RidingLine.REST+38;
        int dir=(r.slot&1)==0?-1:1;
        var t=RidingLine.turn(horse.getX(),horse.getBlockY(),horse.getZ(),bearing.x,bearing.z,dir,shield,this::track);
        if(t==null){aborted++;return;}
        int chosen=t.wing();
        t=land(t);
        if(t==null){
            // A low branch or a step on the outside of the horse may be
            // absent from the height map. Try the other wing just once.
            int alternate=-chosen;
            t=RidingLine.turn(horse.getX(),horse.getBlockY(),horse.getZ(),bearing.x,bearing.z,alternate,shield,this::track);
            if(t==null||t.wing()!=alternate||(t=land(t))==null){aborted++;return;}
        }
        r.hitX=horse.getX();r.hitZ=horse.getZ();r.retry=-t.wing();
        r.turn.start(t,now);turns++;s.repath=0;
        proceed(s,now);
    }
    private RidingLine.Turn land(RidingLine.Turn t){
        var a=land(t.through());
        if(a==null)return null;
        var b=land(t.bend());
        return b==null?null:new RidingLine.Turn(a,b,t.wing());
    }
    private RidingLine.Place land(RidingLine.Place p){
        int x=(int)Math.floor(p.x()),z=(int)Math.floor(p.z());
        // A footprint is wider than the centre-column sample. At most
        // four adjoining squares, never a chunk load or a full area search.
        for(int i=0;i<5;i++){
            var b=berth(x+(i==1?-1:i==2?1:0),z+(i==3?-1:i==4?1:0));
            if(b!=null&&Math.abs(b.y-p.y())<1.5)return new RidingLine.Place(b.x,(int)b.y,b.z);
        }
        return null;
    }
    boolean proceed(Soldier s,int now){
        var r=riders.get(s);
        if(r==null||!r.turn.active())return false;
        if(!(s.getVehicle() instanceof Horse h)){
            r.turn.clear();return false;
        }
        boolean bend=r.turn.rounding();
        var p=r.turn.next(now,h.getX(),h.getZ());
        if(p==null&&r.turn.stuck()&&r.retry!=0){
            var escape=RidingLine.breakaway(h.getX(),h.getBlockY(),h.getZ(),r.hitX,r.hitZ,r.retry,this::track);
            r.retry=0;s.repath=0;
            if(escape!=null&&(escape=land(escape))!=null){
                r.turn.start(escape,now);
                p=r.turn.next(now,h.getX(),h.getZ());
            }
        }
        if(p==null){s.repath=0;return false;}
        if(bend!=r.turn.rounding())s.repath=0;
        battle.move(s,new Vec3(p.x(),p.y(),p.z()),r.turn.rounding()?1.18:1.37);
        return true;
    }
    String status(){
        int ready=0,back=0,active=0;
        for(var e:riders.entrySet()){
            Soldier unit=e.getKey();
            if(!battle.commands(unit)||!unit.isAlive()||!unit.isPassenger())continue;
            active++;
            if(e.getValue().turn.active())back++;
            else if(unit.lance!=null&&unit.lance.gauge()==100)ready++;
        }
        if(active==0)return "";
        return "在鞍 "+active+" 人    蓄势就绪 "+ready+" 人    回旋 "+back+" 人";
    }
}
