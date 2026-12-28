package cn.blockcrown;

import cn.blockcrown.sim.BowShot;
import cn.blockcrown.sim.TroopKit;
import cn.blockcrown.sim.Discipline;
import cn.blockcrown.sim.Motion;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Server-side bow handling, one instance per field archer. Battle owns target
 * reservations, movement, gate/stair routing, melee and the five-tick schedule. */
final class Archery {
    private static final String ALLY="blockcrown.arrow.ally",ENEMY="blockcrown.arrow.enemy";
    private final BowShot shot=new BowShot();
    private final BowShot.Pressure pressure=new BowShot.Pressure();
    private ItemStack stowed=ItemStack.EMPTY;
    private LivingEntity aiming,ignored,hidden;
    private int ignoreUntil,hiddenAt,routeUntil,stepUntil,nextStep,retreats,shifts,order=-1;
    private int beat;
    int releases;
    int beat(){return beat;}
    private double spread,rise,lookX,lookY,lookZ;
    Vec3 step;

    double score(LivingEntity foe,double base,double rangeSq,int now){
        return BowShot.score(base,rangeSq,foe==aiming,foe==ignored&&now<ignoreUntil);
    }

    private void lower(Soldier s){
        if(s.isUsingItem()&&s.getUseItem().is(Items.BOW))s.stopUsingItem();
        s.drawnAt=-1;aiming=null;shot.reset();
    }
    void cancel(Soldier s){
        lower(s);
        pressure.interrupt();
        step=null;hidden=ignored=null;
    }
    boolean sidearm(){return !stowed.isEmpty();}
    boolean doorBlade(Soldier s,int now){
        if(!sidearm()){
            if(!s.getMainHandItem().is(Items.BOW))return false;
            exchange(s,now);
        }
        pressure.work(now);
        return true;
    }
    /** Change the actual main-hand stack, keeping the exact bow, including any
     * custom name or wear. Bladeplay still owns contact timing and damage. */
    private void exchange(Soldier s,int now){
        lower(s);step=null;hidden=ignored=null;
        boolean drawing=!sidearm();
        ItemStack item;
        if(drawing){
            stowed=s.getMainHandItem();
            item=new ItemStack(Soldier.blade(2,s.equipped()));
        }else{
            item=stowed;stowed=ItemStack.EMPTY;
        }
        s.setItemSlot(EquipmentSlot.MAINHAND,item);
        s.setDropChance(EquipmentSlot.MAINHAND,0);
        s.nextStrike=Math.max(s.nextStrike,now+6);
        s.playSound(SoundEvents.ARMOR_EQUIP_LEATHER,.36f,drawing?1.25f:.91f);
    }
    /** LookControl normally abandons an aim after two ticks. Refresh only the
     * cached direction in between decisions, including a downward wall shot. */
    void track(Soldier s){
        if(aiming==null)return;
        if(s.hurtTime>7||!aiming.isAlive()){cancel(s);return;}
        s.getLookControl().setLookAt(lookX,lookY,lookZ,40,35);
    }

    /** True holds the firing position or follows the short step requested here.
     * False gives movement and hand use back to the usual melee/formation AI. */
    boolean think(Soldier s,LivingEntity foe,int now,int formation,boolean see,
                  boolean siege,boolean choke,FieldGround ground,Vec3 post){
        if(order!=formation){
            cancel(s);order=formation;retreats=shifts=0;
        }
        if(s.hurtTime>7){
            // Hand control back to movement, but do not start a bow bash on
            // the very decision that discarded an interrupted draw or guard.
            s.nextStrike=Math.max(s.nextStrike,now+3);
            cancel(s);return false;
        }
        if(!sidearm()&&!s.getMainHandItem().is(Items.BOW)){
            cancel(s);return false;
        }
        boolean valid=foe!=null&&foe.isAlive()&&foe.level()==s.level()&&!protectedBody(foe,s.friendly());
        double d=valid?s.distanceToSqr(foe):Double.POSITIVE_INFINITY;
        boolean outOfRank=post!=null&&s.distanceToSqr(post)>(formation==4?25:6.25);
        boolean mobile=BowShot.mayStep(formation,siege,choke)&&!s.parapet;
        boolean canRetreat=mobile&&!outOfRank&&retreats<2&&now>=nextStep;
        var response=pressure.decide(now,sidearm(),valid&&see,d,canRetreat);
        switch(response){
            case BRACE -> {
                lower(s);step=null;
                s.motion(Motion.GUARD);
                s.nextStrike=Math.max(s.nextStrike,now+10);
                return true;
            }
            case HOLD -> {return true;}
            case RETREAT -> {
                if(!shift(s,foe,now,ground,post,true))exchange(s,now);
                return true;
            }
            case DRAW_BLADE -> {exchange(s,now);return true;}
            case FIGHT -> {return false;}
            case SEPARATE,RESTORE -> {
                if(response==BowShot.Response.RESTORE)exchange(s,now);
                // Do not chase a withdrawing enemy with the backup sword.
                // The existing gate, stair and formation routes retain control.
                return valid&&see&&!outOfRank&&!siege;
            }
            case BOW -> {}
        }
        if(!valid||outOfRank){cancel(s);return false;}
        if(step!=null){
            if(mobile&&now<stepUntil&&s.distanceToSqr(step)>1.44)return true;
            step=null;s.repath=0;
        }
        if(aiming!=null&&aiming!=foe)lower(s);
        // Bound both evasions and the distance a scattered rank can give up.
        if(canRetreat&&see&&d<49&&aiming==null
                &&shift(s,foe,now,ground,post,true))return true;
        int range=TroopKit.bowRange(s.parapet);
        if(d<=TroopKit.BOW_NEAR*TroopKit.BOW_NEAR||d>=range*range){
            lower(s);hidden=null;return false;
        }
        if(!see){
            lower(s);
            if(hidden!=foe){hidden=foe;hiddenAt=now;}
            else if(now-hiddenAt>=10){ignored=foe;ignoreUntil=now+30;}
            return false;
        }
        hidden=null;
        // On an opened gate the garrison needs time to reach the stairs if
        // every target is behind the parapet. Battle still holds a sealed gate.
        if(siege&&foe==ignored&&now<routeUntil)return false;
        if(now<s.nextStrike){lower(s);return true;}
        if(aiming==null||!s.isUsingItem()||!s.getUseItem().is(Items.BOW)){
            lower(s);
            s.startUsingItem(InteractionHand.MAIN_HAND);
            if(!s.isUsingItem())return false;
            aiming=foe;s.drawnAt=now;
            // Decide spread once at nock time. No untested random deviation after
            // checking the allies standing on either side of the firing lane.
            double error=TroopKit.aimError(s.equipped())*(1-Discipline.focus(s.drill)*.01);
            spread=(s.getRandom().nextDouble()*2-1)*error;
            rise=(s.getRandom().nextDouble()*2-1)*error*.58;
        }
        shot.sample(now,foe.getX(),foe.getZ());
        double dx=foe.getX()-s.getX(),dz=foe.getZ()-s.getZ();
        double eye=s.getEyeY()-.1f;
        BowShot.Arc arc=shot.aim(dx+dz*spread,foe.getY(.60)-eye+Math.sqrt(d)*rise,dz-dx*spread);
        if(arc==null){
            lower(s);ignored=foe;ignoreUntil=now+25;return false;
        }
        lookX=s.getX()+arc.vx()*10;lookY=s.getEyeY()+arc.vy()*10;lookZ=s.getZ()+arc.vz()*10;
        track(s);
        int held=Math.min(now-s.drawnAt,s.getTicksUsingItem());
        if(held<BowShot.DRAW)return true;
        if(!clear(s,ground,arc,eye)){
            // A crossing companion gets a short grace period, without bobbing
            // the bow up and down. Recheck the whole lane before every release.
            if(held<BowShot.DRAW+BowShot.WAIT)return true;
            lower(s);ignored=foe;ignoreUntil=now+45;
            if(siege){routeUntil=now+20;return false;}
            if(mobile&&now>=nextStep&&shifts<2&&shift(s,foe,now,ground,post,false))return true;
            return !mobile||shifts<2;
        }
        lower(s);ignored=null;shifts=0;
        if(d>=100)retreats=0;
        s.motion(Motion.LOOSE);
        Arrow arrow=new Arrow(ground.level,s);
        arrow.shoot(arc.vx(),arc.vy(),arc.vz(),BowShot.SPEED,0);
        arrow.setBaseDamage(TroopKit.arrow(s.equipped(),s.parapet));
        arrow.pickup=AbstractArrow.Pickup.DISALLOWED;
        arrow.addTag(s.friendly()?ALLY:ENEMY);
        if(ground.level.addFreshEntity(arrow))releases++;
        s.playSound(SoundEvents.ARROW_SHOOT,.7f,1);
        s.nextStrike=now+Discipline.reload(s.drill);
        beat=Discipline.bowBeat(s.drill,beat);
        return true;
    }

    /** Try two short lateral routes. Check intermediate footing in loaded chunks
     * as well as the endpoint, never replacing navigation with a teleport. */
    private boolean shift(Soldier s,LivingEntity foe,int now,FieldGround ground,Vec3 post,boolean retreat){
        nextStep=now+40;
        double x=s.getX(),z=s.getZ(),dx=foe.getX()-x,dz=foe.getZ()-z;
        double length=Math.hypot(dx,dz);
        if(length<.1)return false;
        dx/=length;dz/=length;
        double back=retreat?3.4:0,side=((s.file+shifts+retreats)&1)==0?2.45:-2.45;
        for(int attempt=0;attempt<2;attempt++,side=-side){
            double mx=dz*side-dx*back,mz=-dx*side-dz*back;
            int count=retreat?5:3;
            Vec3 end=s.position();
            for(int i=1;i<=count;i++){
                Vec3 p=ground.exact((int)Math.floor(x+mx*i/count),(int)Math.floor(z+mz*i/count),true);
                if(p==null||Math.abs(p.y-end.y)>1||Math.abs(p.y-s.getY())>2){end=null;break;}
                end=p;
            }
            if(end==null||post!=null&&end.distanceToSqr(post)>24)continue;
            if(retreat&&!ground.level.getEntities(s,s.getBoundingBox().move(end.subtract(s.position())).inflate(.15,0,.15),
                    e->e instanceof LivingEntity&&e.isAlive()).isEmpty())continue;
            if(retreat)retreats++;else shifts++;
            s.stepAside((end.z-z)*dx-(end.x-x)*dz>0?1:-1);
            step=end;stepUntil=now+20;s.repath=0;
            return true;
        }
        return false;
    }

    private static boolean protectedBody(Entity actor,boolean friendly){
        if(actor instanceof Soldier man)return man.friendly()==friendly;
        if(actor instanceof Player)return friendly;
        if(actor instanceof Horse horse){
            Entity rider=horse.getFirstPassenger();
            if(rider instanceof Soldier man)return man.friendly()==friendly;
            if(rider instanceof Player)return friendly;
            return true; // An unclaimed horse is no one's target.
        }
        return false;
    }
    private static double drift(double delta,double ticks){
        return Math.max(-.55,Math.min(.55,delta))*Math.min(6,ticks);
    }
    private static boolean clear(Soldier s,FieldGround ground,BowShot.Arc arc,double eye){
        var level=ground.level;
        double x=s.getX(),z=s.getZ(),ticks=arc.ticks();
        Vec3 start=new Vec3(x,eye,z),end=start.add(arc.x(ticks),arc.y(ticks),arc.z(ticks));
        // One local section query only at full draw, not a scan of both armies
        // for each target candidate. Cover the rider and horse separately.
        AABB bounds=new AABB(start,end).inflate(4,7,4);
        boolean side=s.friendly();
        for(Entity actor:level.getEntities(s,bounds,e->e.isAlive()&&protectedBody(e,side))){
            AABB box=actor.getBoundingBox();
            double mx=drift(actor.getX()-actor.xo,ticks),mz=drift(actor.getZ()-actor.zo,ticks);
            // Vanilla projectile collision expands each body by .3 blocks.
            if(arc.blocked(box.minX-x-.38+Math.min(0,mx),box.minY-eye-.38,box.minZ-z-.38+Math.min(0,mz),
                    box.maxX-x+.38+Math.max(0,mx),box.maxY-eye+.38,box.maxZ-z+.38+Math.max(0,mz)))return false;
        }
        // The sight ray alone misses low beams, crenellations and the top of a
        // shut gate. Trace the arrow's actual tick chords against collision shapes.
        for(int cx=(int)Math.floor(Math.min(x,end.x))>>4;cx<=((int)Math.floor(Math.max(x,end.x))>>4);cx++)
            for(int cz=(int)Math.floor(Math.min(z,end.z))>>4;cz<=((int)Math.floor(Math.max(z,end.z))>>4);cz++)
                if(!level.hasChunk(cx,cz))return false;
        Vec3 a=start;
        for(int i=1;i<=Math.ceil(ticks);i++){
            Vec3 b=i>=ticks?end:start.add(arc.x(i),arc.y(i),arc.z(i));
            if(level.clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,s))
                    .getType()!=HitResult.Type.MISS)return false;
            a=b;
        }
        return true;
    }

    /** Someone can enter the arc after release, even after the shooter dies.
     * Stop on contact so the arrow cannot pass through an ally to another body. */
    @Mod.EventBusSubscriber(modid=BlockCrown.ID)
    public static final class Guard {
        private Guard(){}
        @SubscribeEvent public static void parry(LivingHurtEvent event){
            if(!(event.getEntity() instanceof Soldier s)||s.archery==null||s.gesture()!=Motion.GUARD
                    ||s.level().isClientSide||s.level().dimension()!=Battle.DIM||s.isUsingItem()
                    ||!s.getMainHandItem().is(Items.BOW))return;
            var source=event.getSource();
            if(!(source.getDirectEntity() instanceof LivingEntity attacker)||source.getEntity()!=attacker
                    ||source.is(DamageTypeTags.BYPASSES_SHIELD)||attacker.isPassenger()||s.distanceToSqr(attacker)>9
                    ||protectedBody(attacker,s.friendly())||!s.hasLineOfSight(attacker))return;
            if(attacker instanceof Soldier other){
                if(other.gesture()==Motion.BREAK||other.gesture()==Motion.COUCH)return;
            }else if(!(attacker instanceof Player))return;
            double dx=attacker.getX()-s.getX(),dz=attacker.getZ()-s.getZ();
            double yaw=Math.toRadians(s.getYHeadRot());
            double facing=(dz*Math.cos(yaw)-dx*Math.sin(yaw))/Math.max(.01,Math.hypot(dx,dz));
            float hit=event.getAmount();
            float amount=s.archery.pressure.defend((int)s.gestureTime(s.tickCount),facing,hit);
            if(amount<hit){
                event.setAmount(amount);
                s.playSound(SoundEvents.WOOD_HIT,.75f,.73f);
            }
        }
        @SubscribeEvent public static void impact(ProjectileImpactEvent event){
            if(!(event.getProjectile() instanceof Arrow arrow)||arrow.level().isClientSide
                    ||arrow.level().dimension()!=Battle.DIM||!(event.getRayTraceResult() instanceof EntityHitResult hit))return;
            boolean friendly=arrow.getTags().contains(ALLY);
            if((friendly||arrow.getTags().contains(ENEMY))&&protectedBody(hit.getEntity(),friendly))
                event.setImpactResult(ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT_NO_DAMAGE);
        }
    }
}
