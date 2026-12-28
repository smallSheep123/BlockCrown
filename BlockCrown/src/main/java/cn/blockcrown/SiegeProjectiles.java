package cn.blockcrown;

import cn.blockcrown.sim.SiegeBallistics;
import cn.blockcrown.sim.SiegeBallistics.Arc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** The server sweeps each segment, including the first and last, through the
 * current world. A preview never reserves a hit on an actor that has moved. */
final class SiegeProjectiles {
    private static final DustParticleOptions GOLD=new DustParticleOptions(new Vector3f(1,.85f,.34f),1.24f);
    private static final DustParticleOptions ALERT=new DustParticleOptions(new Vector3f(.93f,.21f,.10f),1.06f);
    private final Siege wall;
    private final SiegeArtillery field;
    private final ServerLevel level;
    private final List<Shot> air=new ArrayList<>(5);
    final SiegeOil oil;
    record Touch(Vec3 at,BlockPos block,Direction face,LivingEntity actor,SiegeCart rig,boolean water){
        Vec3 outside(){return face==null?at:at.add(face.getStepX()*.14,face.getStepY()*.14,face.getStepZ()*.14);}
    }
    record Aim(Arc arc,Touch contact,int crossing,boolean blocked){
        int distance(){
            var p=contact.at;
            return (int)Math.round(p.distanceTo(new Vec3(arc.x0(),arc.y0(),arc.z0())));
        }
    }
    private static final class Shot {
        final Arc arc;
        final LivingEntity owner;
        final SiegeCart rig,missile;
        final boolean outside,pot,report;
        int age;
        Shot(Arc arc,LivingEntity owner,SiegeCart rig,SiegeCart missile,boolean outside,boolean report){
            this.arc=arc;this.owner=owner;this.rig=rig;this.missile=missile;
            this.report=report;
            this.outside=outside;this.pot=rig==null;age=pot?0:-SiegeBallistics.RELEASE;
        }
    }

    SiegeProjectiles(SiegeArtillery field,Siege wall){
        this.field=field;this.wall=wall;level=wall.level;
        oil=new SiegeOil(wall,field);
    }
    private static Vec3 point(Arc a,double t){return new Vec3(a.x(t),a.y(t),a.z(t));}
    private static Vec3 spoon(SiegeCart gun,Vec3 direction,SiegeBallistics.Spoon lift){
        Vec3 axis=direction.multiply(1,0,1).normalize();
        return gun.position().add(axis.scale(lift.reach())).add(0,lift.height(),0);
    }
    private boolean loaded(Vec3 at){
        return at.y>=level.getMinBuildHeight()&&at.y<level.getMaxBuildHeight()&&
                level.hasChunk(((int)Math.floor(at.x))>>4,((int)Math.floor(at.z))>>4);
    }
    private static boolean mayCross(LivingEntity actor,Vec3 a){
        // A single ballistic step can cover at most a few blocks. Reject
        // distant ranks before asking for a box or clipping any faces.
        return Math.abs(actor.getX()-a.x)<4&&Math.abs(actor.getZ()-a.z)<4&&Math.abs(actor.getY()-a.y)<6;
    }
    private static Vec3 hit(AABB box,Vec3 a,Vec3 b){
        return box.contains(a)?a:box.clip(a,b).orElse(null);
    }
    private static AABB body(SiegeCart e){
        var v=e.position();
        boolean ram=e.cargo()==SiegeCart.RAM;
        return new AABB(v.x-1.39,v.y,v.z-(ram?2.4:1.41),v.x+1.39,v.y+(ram?3.03:2.05),v.z+(ram?2.4:1.41));
    }
    /** Trim the segment to the first opaque surface before any actor test.
     * Own troops count as a live obstruction, never as a target. */
    private Touch segment(LivingEntity owner,SiegeCart launcher,Vec3 a,Vec3 to,boolean looking){
        var probe=wall.battle.probe;
        if(probe!=null){probe.rays++;probe.bodies+=field.men.size()+1;}
        var face=level.clip(new ClipContext(a,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,owner));
        Vec3 b=to;
        Touch best=null;
        if(face.getType()==HitResult.Type.BLOCK){
            b=face.getLocation();var block=face.getBlockPos();
            best=new Touch(b,block,face.getDirection(),null,null,!level.getFluidState(block).isEmpty());
        }
        for(int i=-1;i<field.guns.size();i++){
            SiegeCart e=i<0?wall.cart:field.guns.get(i).rig;
            if(e==null||e==launcher||!e.isAlive())continue;
            Vec3 p=hit(body(e),a,b);
            if(p!=null){b=p;best=new Touch(b,null,null,null,e,false);}
        }
        for(int i=-1;i<field.men.size();i++){
            LivingEntity e=i<0?wall.hero:field.men.get(i);
            if(e==owner||!e.isAlive()||!looking&&!mayCross(e,a))continue;
            Vec3 p=hit(e.getBoundingBox().inflate(.055),a,b);
            if(p!=null){b=p;best=new Touch(b,null,null,e,null,false);}
        }
        return best;
    }
    /** The reticle selects a visible point. An empty sky or an unavailable
     * chunk is not a target. No forced terrain generation for aiming. */
    private Touch sight(SiegeCart gun){
        return sight(gun,gun==null?39:76);
    }
    Touch designated(){return sight(null,76);}
    Touch touch(LivingEntity actor,Vec3 point){
        return loaded(point)?segment(actor,null,actor.getEyePosition(),point,false):null;
    }
    Touch falling(LivingEntity operator,Vec3 from,Vec3 to){
        return segment(operator,null,from,to,from.y-to.y>4);
    }
    private Touch sight(SiegeCart gun,int length){
        Vec3 a=wall.hero.getEyePosition(),dir=wall.hero.getLookAngle();
        // Horizontal limits are enforced by solve(). A downhill throw has
        // a longer sightline than its horizontal reach.
        for(int i=0;i<length;i+=8){
            Vec3 b=a.add(dir.scale(Math.min(length-i,8)));
            if(!loaded(b))return null;
            Touch seen=segment(wall.hero,gun,a,b,true);
            if(seen!=null)return seen;
            a=b;
        }
        return null;
    }
    private boolean obstructed(Touch contact,boolean outside){
        if(contact.actor!=null)return field.outside(contact.actor)==outside;
        if(contact.rig!=null)return field.attacking(contact.rig)==outside;
        if(contact.block!=null){
            if(wall.ladders.contains(contact.block))return outside;
            if(wall.atDoor(contact.block)||wall.redoubt.contains(contact.block))return !outside;
        }
        return false;
    }
    Aim aimed(SiegeCart gun){
        Touch seen=sight(gun);
        if(seen==null)return null;
        return aim(wall.hero,gun,seen.at.add(wall.hero.getLookAngle().scale(.105)));
    }
    /** A man cannot throw around a corner. A gun's firing arc begins at
     * the height of its spoon, rather than at the gunner's feet. */
    Aim aim(LivingEntity owner,SiegeCart gun,Vec3 target){
        Vec3 start=gun==null?owner.getEyePosition().add(0,-.085,0):
                spoon(gun,target.subtract(gun.position()),SiegeBallistics.MUZZLE);
        if(gun==null&&owner instanceof Soldier){
            // Start in the extended right hand, not the soldier's face.
            // Clipping the reach itself prevents throwing through a merlon.
            Vec3 aim=target.subtract(start).multiply(1,0,1).normalize();
            double reach=SiegeBallistics.PALM_FRONT,right=SiegeBallistics.PALM_RIGHT;
            Vec3 hand=start.add(reach*aim.x-right*aim.z,.045,reach*aim.z+right*aim.x);
            if(segment(owner,null,start,hand,false)!=null)return null;
            start=hand;
        }
        Arc arc=SiegeBallistics.solve(gun==null,start.x,start.y,start.z,target.x,target.y,target.z);
        if(arc==null)return null;
        return sweep(owner,gun,arc);
    }
    /** Resample the same trajectory at release. No pivot to a different
     * target during the pull, nor a reserved hit through a moving shield. */
    Aim sweep(LivingEntity owner,SiegeCart gun,Arc arc){
        Vec3 start=point(arc,0);
        if(!loaded(start))return null;
        for(int i=1;i<=arc.ticks();i++){
            Vec3 p=point(arc,i);
            if(!loaded(p))return null;
            Touch stop=segment(owner,gun,start,p,false);
            if(stop!=null)return new Aim(arc,stop,i,obstructed(stop,field.outside(owner)));
            start=p;
        }
        // A target in an arrow loop can coincide with an open part of a block.
        return null;
    }
    void trace(Aim aim){
        if(aim==null)return;
        var dust=aim.blocked?ALERT:GOLD;
        var eye=wall.hero.getEyePosition();
        int step=Math.max(2,(aim.crossing+9)/10);
        // At most ten dots and one impact marker per update, just for the operator.
        for(int i=1;i<aim.crossing;i+=step){
            var p=point(aim.arc,i);
            // Near-eye motes from the previous aim can fill the player's
            // view when rising from a crouch, even after the pot has landed.
            if(eye.distanceToSqr(p)<6.25)continue;
            level.sendParticles(wall.hero,dust,true,p.x,p.y,p.z,1,0,0,0,0);
        }
        var end=aim.contact.outside();
        if(eye.distanceToSqr(end)>=3.24)
            level.sendParticles(wall.hero,dust,true,end.x,end.y,end.z,6,.19,.16,.18,.004);
    }
    boolean launch(Aim aim,LivingEntity actor,SiegeCart rig){
        SiegeCart proxy=BlockCrown.RAM.get().create(level);
        if(proxy==null)return false;
        var a=aim.arc;
        boolean pot=rig==null;
        proxy.cargo(pot?SiegeCart.FIREPOT:SiegeCart.BOULDER);
        float heading=(float)Math.toDegrees(Math.atan2(-a.vx(),a.vz()));
        Vec3 initial=pot?point(a,0):spoon(rig,new Vec3(a.vx(),0,a.vz()),SiegeBallistics.spoon(0));
        proxy.moveTo(initial.x,initial.y,initial.z,heading,0);
        if(!level.addFreshEntity(proxy))return false;
        if(!pot){
            rig.setYRot(heading);
            level.broadcastEntityEvent(rig,(byte)53);
            level.playSound(null,rig.blockPosition(),SoundEvents.PISTON_EXTEND,SoundSource.BLOCKS,1.85f,.51f);
        }
        level.playSound(null,proxy.blockPosition(),pot?SoundEvents.FIRECHARGE_USE:SoundEvents.CROSSBOW_SHOOT,
                SoundSource.PLAYERS,pot?.8f:1.8f,pot?.94f:.52f);
        air.add(new Shot(a,actor,rig,proxy,field.outside(actor),actor==wall.hero||field.signals.watches(rig)));
        return true;
    }
    void tick(){
        for(int i=air.size()-1;i>=0;i--){
            Shot s=air.get(i);
            if(++s.age<=0){
                if(!s.rig.isAlive()){s.missile.discard();air.remove(i);continue;}
                s.missile.setPos(spoon(s.rig,new Vec3(s.arc.vx(),0,s.arc.vz()),
                        SiegeBallistics.spoon(SiegeBallistics.RELEASE+s.age)));
                continue;
            }
            Vec3 next=point(s.arc,s.age);
            if(s.missile.isRemoved()||!loaded(next)||s.age>s.arc.ticks()+19){
                s.missile.discard();air.remove(i);continue;
            }
            Touch stop=segment(s.owner,s.rig,s.missile.position(),next,false);
            if(stop!=null){
                s.missile.setPos(stop.at);
                land(s,stop);
                s.missile.discard();air.remove(i);continue;
            }
            s.missile.setPos(next);
            if(s.pot||s.age%2==0)level.sendParticles(s.pot?ParticleTypes.FLAME:ParticleTypes.POOF,
                    next.x,next.y,next.z,2,.045,.06,.045,.009);
        }
        oil.tick();
    }
    boolean clear(Vec3 a,Vec3 b){
        return level.clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,wall.hero))
                .getType()==HitResult.Type.MISS;
    }
    private int impact(Vec3 p,LivingEntity target,boolean pot,boolean direct,DamageSource source){
        var middle=target.getBoundingBox().getCenter();
        float damage=SiegeBallistics.blast(pot,direct?0:middle.distanceTo(p));
        if(damage<=0||!direct&&!clear(p,middle))return 0;
        if(!target.hurt(source,damage))return 0;
        if(!pot){
            var away=middle.subtract(p);
            if(away.horizontalDistanceSqr()>.01)target.knockback(.64,-away.x,-away.z);
        }
        return 1;
    }

    private void land(Shot shot,Touch stop){
        boolean pot=shot.pot;
        var p=stop.outside();
        if(stop.water){
            level.sendParticles(ParticleTypes.SPLASH,p.x,p.y,p.z,32,.4,.3,.4,.08);
            level.playSound(null,BlockPos.containing(p),SoundEvents.GENERIC_SPLASH,SoundSource.BLOCKS,1.25f,.81f);
            return;
        }
        level.playSound(null,BlockPos.containing(p),pot?SoundEvents.GLASS_BREAK:SoundEvents.STONE_BREAK,
                SoundSource.BLOCKS,2.2f,pot?.85f:.50f);
        var debris=pot?Blocks.TERRACOTTA:Blocks.ANDESITE;
        boolean close=wall.hero.getEyePosition().distanceToSqr(p)<25;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,debris.defaultBlockState()),
                p.x,p.y,p.z,close?(pot?5:10):36,.38,close?.12:.28,.38,close?.05:.115);
        level.sendParticles(pot?ParticleTypes.FLAME:ParticleTypes.POOF,p.x,p.y+.16,p.z,
                close?6:22,.51,close?.14:.46,.51,close?.02:.083);
        // An ally may enter the path after release. Stop here without a blast.
        if(obstructed(stop,shot.outside)){
            if(shot.report)field.note("友军遮挡，射击中止");
            return;
        }
        var source=shot.owner.damageSources().thrown(shot.missile,shot.owner);
        int count=0;
        for(int i=-1;i<field.men.size();i++){
            LivingEntity unit=i<0?wall.hero:field.men.get(i);
            if(unit.isAlive()&&field.outside(unit)!=shot.outside&&unit.distanceToSqr(p)<29)
                count+=impact(p,unit,pot,unit==stop.actor,source);
        }
        // Resolve the area against the *closed* shutter before a direct
        // stone breaks it. Neither the blast nor embers can burn through it.
        if(pot){
            // Oil falls to the nearest exposed surface. A high parapet hit
            // bursts once instead of leaving flames floating over the road.
            var floor=level.clip(new ClipContext(p,p.add(0,-3.3,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,wall.hero));
            if(floor.getType()==HitResult.Type.BLOCK&&level.getFluidState(floor.getBlockPos()).isEmpty()&&
                    !wall.ladders.contains(floor.getBlockPos())){
                oil.light(floor.getLocation().add(0,.09,0),source,shot.outside);
            }
        }
        field.land(stop,shot.outside,pot,shot.report,count);
    }
    static boolean near(SiegeCart rig,Vec3 p,double radius){
        return body(rig).inflate(radius).contains(p);
    }
    int active(){return air.size();}
    void clear(){
        for(var s:air)s.missile.discard();
        air.clear();oil.clear();
    }
}
