package cn.blockcrown;

import cn.blockcrown.sim.GateLatch;
import cn.blockcrown.sim.Motion;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** One windlass for both sides. A sentry must actually walk from the gallery
 * to the handles. There is no timer which silently resets a completed turn. */
final class SiegeWinch {
    private final Siege wall;
    private final Vec3 hub,handle;
    private final GateLatch latch=new GateLatch();
    private Display.BlockDisplay bar;
    private double restY;
    private int lift;
    private LivingEntity hand;
    private Soldier guard;
    private Vec3 returnTo;
    private int dispatch,deadline,lastHit,alarmAt,priority;
    private boolean returning;
    SiegeWinch(Siege wall,Vec3 hub){
        this.wall=wall;this.hub=hub;handle=hub.add(0,1.08,0);
    }
    void install(FieldMarks gate){
        bar=gate.winch(hub,true);
        restY=bar.getY();lift=0;
    }
    private void travel(){
        int next=latch.lift(wall.age);
        if(bar==null||lift==next)return;
        lift=next;
        bar.setPos(bar.getX(),restY+next*.055,bar.getZ());
    }
    int notches(){return latch.notches();}
    boolean working(Soldier s){return s==guard||s==hand;}
    boolean operating(Soldier s){return s==hand;}
    boolean handsFull(){return hand==wall.hero;}
    /** The side gate, the repair kit, both latch handles and the AI all
     * require a clear eye-to-grip ray from the same walkable storey. */
    boolean seesHandle(LivingEntity who){
        return who.isAlive()&&!who.isPassenger()&&who.level()==wall.level&&wall.route.upstairs(who.position())&&
            wall.level.clip(new ClipContext(who.getEyePosition(),handle,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,who)).getType()==HitResult.Type.MISS;
    }
    private boolean inReach(LivingEntity who){
        return who.onGround()&&wall.ladders.atWinch(who);
    }
    private boolean blocks(LivingEntity who,LivingEntity other){
        return other.isAlive()&&GateLatch.challenges(other.getY()-hub.y,who.distanceToSqr(other),other.distanceToSqr(hub))
            &&who.hasLineOfSight(other);
    }
    private boolean challenged(LivingEntity who){
        boolean friendly=who==wall.hero||((Soldier)who).friendly();
        var probe=wall.battle.probe;
        if(probe!=null)probe.nearby++;
        if(!friendly&&blocks(who,wall.hero))return true;
        for(var other:wall.artillery.men){
            if(probe!=null)probe.checked++;
            if(other.friendly()!=friendly&&blocks(who,other))return true;
        }
        return false;
    }
    private void tell(String text){wall.hero.displayClientMessage(Component.literal(text),true);}
    private void chain(float pitch){
        wall.level.playSound(null,BlockPos.containing(hub),SoundEvents.CHAIN_STEP,SoundSource.BLOCKS,1.45f,pitch);
    }
    private void release(){
        if(hand instanceof Soldier s&&s.gesture()==Motion.WINDLASS)s.motion(Motion.CALM);
        hand=null;
    }
    private void dismiss(){
        if(guard!=null){guard.getNavigation().stop();guard.repath=0;}
        guard=null;returnTo=null;returning=false;
    }
    void clear(){
        latch.advance(wall.age,false);
        bar=null;release();dismiss();
    }

    /** Closing the sally port and an existing repair keep their established R binding. */
    private boolean local(){
        return !wall.opened&&wall.ladders.atWinch(wall.hero)&&(!wall.defending||
            notches()==1&&!wall.port()&&wall.detail.progress()<0);
    }
    boolean press(){
        if(!local())return false;
        if(latch.busy()){
            if(!handsFull())tell(latch.closing()==wall.defending?"友军正在转闩":"敌军占住了绞盘");
        }else if(!begin(wall.hero,wall.defending))tell("转闩受阻，收盾站稳，清开近敌");
        return true;
    }
    private boolean begin(LivingEntity who,boolean closing){
        if(wall.opened||latch.busy()||who.hurtTime>0||who.isUsingItem()||
            !inReach(who)||challenged(who)||!latch.begin(wall.age,closing,who==wall.hero))return false;
        hand=who;lastHit=who.getLastHurtMobTimestamp();
        if(who instanceof Soldier s){
            wall.battle.disengage(s);
            s.getNavigation().stop();
            float yaw=(float)Math.toDegrees(Math.atan2(s.getX()-hub.x,hub.z-s.getZ()));
            s.setYRot(yaw);s.setYBodyRot(yaw);s.setYHeadRot(yaw);
            s.motion(Motion.WINDLASS);
            if(!closing&&wall.defending&&wall.age>=alarmAt){
                tell("§c敌军正在开闩，守住北门楼");
                alarmAt=wall.age+90;
            }
        }else who.swing(InteractionHand.MAIN_HAND,true);
        chain(.7f);
        return true;
    }
    boolean turn(Soldier s){
        return s.parapet&&wall.attacking(s)&&available(s)&&begin(s,false);
    }
    private boolean available(Soldier s){
        return wall.free(s)&&s.hurtTime==0&&s.impactAt<0&&!wall.battle.signalled(s)&&
            s.parapet&&!wall.artillery.operator(s)&&!wall.artillery.crewing(s)&&!wall.fires.working(s)&&
            !wall.gallery.working(s)&&!wall.ladders.cutting(s);
    }
    private void work(){
        boolean player=handsFull();
        boolean safe=hand.isAlive()&&hand.level()==wall.level&&!hand.isUsingItem()&&hand.hurtTime==0&&
            hand.getLastHurtMobTimestamp()==lastHit&&inReach(hand)&&
            (!(hand instanceof Soldier s)||available(s)&&s.gesture()==Motion.WINDLASS);
        if(safe&&(wall.age%3==0||wall.age>=latch.due()))safe=!challenged(hand);
        var change=latch.advance(wall.age,safe);
        travel();
        if(change==GateLatch.Change.NONE){
            int remain=latch.due()-wall.age;
            if(remain%9==0)chain(.85f);
            return;
        }
        if(change!=GateLatch.Change.INTERRUPTED){
            hand.swing(InteractionHand.MAIN_HAND,true);
            chain(change==GateLatch.Change.LOCKED?.54f:1.14f);
        }
        release();
        switch(change){
            case INTERRUPTED->{if(player)tell("转闩中断，已转 "+notches()+"/2 次");}
            case LOOSE->{
                priority=wall.age+32;
                tell(wall.defending?"§c门闩已松，夺回门楼复闩":"§6门闩已松，再转一次");
            }
            case LOCKED->tell(wall.defending?"§6北门重新落闩":"§c守军已将门闩扣回");
            case OPEN->wall.unbar();
            default->{}
        }
    }
    /** Keep the first on-duty archer in charge of the alarm, not the whole
     * garrison. Respect orders, occupied weapons and the actual stair level. */
    private void summon(){
        dispatch=wall.age+12;
        Soldier choice=null;
        double best=10*10;
        for(var s:wall.artillery.men){
            if(!s.parapet||wall.attacking(s)||s.captain()||!available(s)||wall.ladders.carrier(s))continue;
            double d=s.distanceToSqr(hub);
            if(d>=best||Math.abs(s.getY()-hub.y)>1.45||!wall.route.upstairs(s.position())||
                wall.contested(s,wall.artillery.men,3.35))continue;
            choice=s;best=d;
        }
        if(choice==null)return;
        guard=choice;returnTo=guard.position();deadline=wall.age+140;
        wall.battle.disengage(guard);guard.repath=0;
    }
    void tick(){
        if(wall.opened){clear();return;}
        if(hand!=null)work();
        if(wall.opened)return;
        boolean alarm=notches()==1||latch.busy();
        if(guard!=null){
            if(wall.age>deadline||!available(guard)||Math.abs(guard.getY()-hub.y)>1.55){
                dismiss();dispatch=wall.age+18;
            }else if(!alarm&&!returning){
                returning=true;deadline=wall.age+90;guard.repath=0;
            }else if(alarm&&returning){
                returning=false;deadline=wall.age+140;guard.repath=0;
            }
        }
        if(alarm&&guard==null&&wall.age>=dispatch&&!(handsFull()&&wall.defending))summon();
    }
    boolean guide(Soldier s){
        if(s==hand){
            s.getLookControl().setLookAt(handle.x,handle.y,handle.z,36,36);
            return true;
        }
        if(s!=guard)return false;
        if(!available(s)){dismiss();return false;}
        if((wall.age+s.file)%4!=0)return true;
        if(wall.contested(s,wall.artillery.men,3.35)){
            dismiss();dispatch=wall.age+16;
            return false;
        }
        wall.battle.disengage(s);
        if(returning){
            if(s.distanceToSqr(returnTo)<1.6){dismiss();return false;}
            wall.battle.move(s,returnTo,1.06);
        }else if(!inReach(s)){
            wall.battle.move(s,hub,1.12);
        }else{
            wall.battle.move(s,null,0);
            s.getLookControl().setLookAt(handle.x,handle.y,handle.z,36,36);
            if(notches()==1&&!latch.busy()&&!localPlayerReady())begin(s,true);
        }
        return true;
    }
    private boolean localPlayerReady(){
        return wall.defending&&wall.age<priority&&local()&&wall.hero.hurtTime==0&&!wall.hero.isUsingItem();
    }
    private boolean visible(){
        if(handsFull())return true;
        if(!latch.busy()||wall.opened||wall.port()||wall.detail.progress()>=0||
            wall.hero.isShiftKeyDown()&&wall.artillery.pots.left()>0)return false;
        return wall.hero.distanceToSqr(hub)<121&&wall.hero.getZ()>wall.z-4&&
            Math.abs(wall.hero.getY()-hub.y)<1.4&&seesHandle(wall.hero);
    }
    int progress(){return visible()?latch.percent(wall.age):-1;}
    String status(){
        if(visible()){
            String task=latch.closing()?"复闩":"开闩";
            return (handsFull()?"留在绞盘旁，":latch.closing()==wall.defending?"友军":"敌军")+task+" "+latch.percent(wall.age)+"%";
        }
        if(!local())return null;
        return wall.defending?"门闩已松，R 重新落闩":"R 开闩，已转 "+notches()+"/2 次";
    }
}
