package cn.blockcrown;

import cn.blockcrown.sim.Exchange;
import cn.blockcrown.sim.Fencing;
import cn.blockcrown.sim.Motion;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.phys.Vec3;

/** Combat-local decisions. There is no global cache of entities. A hand belongs
 * to one live soldier and only carries intentions until the next exchange. */
final class Bladeplay {
    private final Battle battle;
    final ServerPlayer hero;
    final ServerLevel level;
    final FieldGround ground;
    final Fencing.Window window=new Fencing.Window();
    int checks,answers,openings,shields,counters,steps,heavy,interrupted,slipped;
    int pairs,nextBlockCue;
    final java.util.List<Soldier> ranks;
    int rescues;
    int covered,savedLord=-1,foughtLord=-1;
    int nextClink,nextRustle,nextMiss,lastNotice=-100,cooldownEnd;
    cn.blockcrown.sim.FieldDeeds deeds(int lances){
        return new cn.blockcrown.sim.FieldDeeds(checks,answers,lances,covered,savedLord,foughtLord);
    }
    boolean lesson;
    static final class Hand {
        final Bladeplay field;
        final int skill;
        Soldier read,against;
        LivingEntity ward;
        int aidAt,aidReady;
        boolean cease;
        LivingEntity opponent,follow;
        int followAt,followMove;
        boolean second;
        int reactAt,reactKind,holdUntil,recover,turnAt,replyUntil,guardReady,returnReady,pressAgain;
        int mix,side,posture,blockedAt=-100,blockedId=-1;
        Vec3 step;
        Hand(Bladeplay field,Soldier s,boolean teacher){
            this.field=field;
            skill=teacher?3:Fencing.training(s.role,s.equipped(),s.captain());
            mix=s.file*7+s.face()*13;
        }
        void stop(){
            read=null;opponent=null;step=null;holdUntil=0;against=null;ward=null;
            follow=null;second=false;
        }
    }
    Bladeplay(Battle battle,ServerPlayer hero,ServerLevel level,FieldGround ground,java.util.List<Soldier> ranks){
        this.battle=battle;this.ranks=ranks;
        this.hero=hero;this.level=level;this.ground=ground;
    }
    private boolean active(LivingEntity e){
        return e!=null&&e.level()==level&&e.isAlive()&&!e.isRemoved();
    }
    private static double facing(LivingEntity defender,LivingEntity attacker){
        double dx=attacker.getX()-defender.getX(),dz=attacker.getZ()-defender.getZ();
        double length=dx*dx+dz*dz;
        if(length<.0025)return 0;
        Vec3 gaze=defender.getLookAngle();
        double norm=length*(gaze.x*gaze.x+gaze.z*gaze.z);
        return norm<.0001?0:(gaze.x*dx+gaze.z*dz)/Math.sqrt(norm);
    }
    private static void halt(Soldier s){
        s.getNavigation().stop();s.repath=0;
    }
    private void sound(LivingEntity source,SoundEvent event,float volume,float pitch){
        level.playSound(null,source.getX(),source.getY(.62),source.getZ(),event,SoundSource.PLAYERS,volume,pitch);
    }
    private void ring(Soldier s,LivingEntity other,boolean clear){
        Vec3 point=other.getEyePosition().add(s.getEyePosition().subtract(other.getEyePosition()).normalize().scale(.52));
        level.sendParticles(ParticleTypes.CRIT,point.x,point.y-.24,point.z,clear?5:3,.09,.09,.09,.066);
        sound(other,clear?SoundEvents.ANVIL_LAND:SoundEvents.SHIELD_BLOCK,clear?.21f:.59f,clear?1.72f:.84f);
    }
    private void tell(Soldier s,int kind,int duration,int now){
        if(kind==Fencing.CHECKED&&now-lastNotice<22)return;
        lastNotice=now;
        Net.clash(hero,s.getId(),kind,duration);
    }
    /** One target gets the opening. The attack and its aim still come from
     * vanilla / the installed combat mod. There is no auto attack or second hit. */
    float counter(Soldier target,float amount,int now){
        var weapon=hero.getMainHandItem().getItem();
        if(!active(target)||target.friendly()||target.hand==null||target.hand.field!=this
            ||hero.isPassenger()||hero.isUsingItem()||hero.distanceToSqr(target)>4.6*4.6
            ||!(weapon instanceof SwordItem||weapon instanceof AxeItem||weapon==Armoury.LANCE.get())
            ||!window.ready(now,target.getId())||facing(hero,target)<.35||!hero.hasLineOfSight(target))return 0;
        float bonus=window.answer(now,target.getId(),amount);
        if(bonus>0){
            answers++;tell(target,Fencing.ANSWER,13,now);
            sound(target,SoundEvents.PLAYER_ATTACK_STRONG,.54f,.85f);
        }
        return bonus;
    }
    /** A genuine player hit can spoil the preparation. Hits during a mounted
     * pass do not arrest a horse. Never manufacture a miss for a timed animation. */
    void struck(Soldier s,float amount,int now){
        if(s.hand==null||amount<=0||!active(s)||s.friendly())return;
        s.hand.follow=null;
        if(s.captain()&&s.face()>=8)foughtLord=s.face()-8;
        if(s.isPassenger()||s.hand.recover>now)return;
        if(s.archery!=null&&s.isUsingItem())s.archery.cancel(s);
        if(s.marked!=null&&amount>=1.8f&&s.impactAt>now){
            interrupted++;
            // Credit only a real hostile wind-up still aimed at a reachable ally.
            // Being first to hit an idle, distant or already retreating foe is not a rescue.
            if(s.marked instanceof Soldier ally&&ally.friendly()&&active(ally)&&s.strikeLine!=null
                    &&Motion.within(s.gesture(),s.distanceToSqr(ally),s.strikeLine.dot(Battle.line(s,ally)))
                    &&s.hasLineOfSight(ally)){
                covered++;
                if(ally.captain()&&ally.face()>=8)savedLord=ally.face()-8;
                if(now-lastNotice>=14)tell(s,Fencing.TURNED,21,now);
            }
            stagger(s,now,10,false);
        }else if(s.marked==null&&amount>=1&&s.hurtTime==0){
            s.motion(Motion.RECOIL);
            s.hand.posture=now+11;
        }
    }
    private void stagger(Soldier s,int now,int length,boolean hard){
        Hand h=s.hand;
        s.marked=null;s.impactAt=-1;
        if(s.archery!=null)s.archery.cancel(s);
        if(s.isUsingItem())s.stopUsingItem();
        h.stop();
        h.recover=now+length;
        s.nextStrike=Math.max(s.nextStrike,h.recover+2);
        halt(s);s.motion(hard?Motion.STAGGER:Motion.RECOIL);
    }
    /** A short, deliberate lift can meet a blade as it comes down, including
     * the final three ticks before vanilla considers the shield fully raised. */
    boolean meet(Soldier s,LivingEntity foe,int action,Vec3 toward,int now){
        if(foe!=hero||hero.isPassenger()||s.isPassenger()||!hero.isUsingItem()||hero.isSpectator()
            ||!hero.getUseItem().is(Items.SHIELD)||hero.getCooldowns().isOnCooldown(Items.SHIELD)
            ||!window.check(now,s.getId(),action,hero.getTicksUsingItem(),facing(hero,s)))return false;
        checks++;
        stagger(s,now,17,true);
        // A check catches the blade, not the fighter's whole weight. Vanilla
        // knockback also launches a grounded mob upward. That bounce can
        // carry the sword arm outside a short weapon's reach before the reply.
        // Let the stance take most of the recoil and keep the original fall.
        if(s.onGround()){
            double give=Fencing.give(hero.distanceTo(s));
            Vec3 v=s.getDeltaMovement();
            s.setDeltaMovement(v.x*.2-toward.x*give,v.y,v.z*.2-toward.z*give);
        }
        level.broadcastEntityEvent(hero,(byte)29);
        ring(s,hero,true);tell(s,Fencing.READY,Fencing.RETURN,now);
        return true;
    }
    /** ShieldBlockEvent fires before durability is applied. Only record the
     * contact here. A shield must remain equipped throughout the vanilla call. */
    void guarded(Soldier s,LivingEntity attacker,int now){
        Hand h=s.hand;
        if(h==null||h.field!=this||h.recover>now||!active(attacker)||s.isPassenger()
            ||s.marked!=null||s.distanceToSqr(attacker)>23)return;
        if(attacker instanceof Soldier other){
            if(other.friendly()==s.friendly()||other.hand==null||other.hand.field!=this)return;
        }else if(attacker!=hero||s.friendly())return;
        h.blockedAt=now;h.blockedId=attacker.getId();shields++;
        int attack=attacker instanceof Soldier other?other.gesture():Motion.CUT;
        if(attacker==hero)tell(s,Fencing.CHECKED,10,now);
        if(h.cease||h.returnReady>now||h.opponent!=null||!Fencing.canReply(h.skill,h.mix++,attack))return;
        h.opponent=attacker;
        h.turnAt=now+5;
        h.replyUntil=h.turnAt+7;
        h.returnReady=now+46;
        h.holdUntil=h.turnAt;
        s.motion(Motion.GUARD);
    }
    /** If the defender did not time a check, a descending cut still has to
     * connect with a blocking shield in the vanilla pipeline to open it. */
    int playerBlock=-100,blocker=-1;
    void heroBlocked(Soldier s,int now){
        if(s.hand!=null&&s.hand.field==this&&!s.friendly()){playerBlock=now;blocker=s.getId();}
    }
    void afterBlow(Soldier s,LivingEntity foe,int action,Vec3 toward,int now){
        if(!active(foe))return;
        boolean guarded=foe==hero?playerBlock==now&&blocker==s.getId():
            foe instanceof Soldier other&&other.hand!=null&&other.hand.blockedAt==now&&other.hand.blockedId==s.getId()&&other.isBlocking()
                &&facing(other,s)>0;
        if(!guarded)return;
        if(foe==hero&&action!=Motion.BREAK&&now>=nextBlockCue){
            // Confirmed ShieldBlockEvent only. No HUD text or cancellation of
            // an existing counter window for another attacker.
            Net.clash(hero,s.getId(),Exchange.BLOCKED,Exchange.SHIELD_TIME);
            nextBlockCue=now+Exchange.SHIELD_INTERVAL;
        }
        if(action==Motion.BREAK){
            openings++;
            if(foe==hero){
                hero.stopUsingItem();
                if(!hero.getCooldowns().isOnCooldown(Items.SHIELD)){
                    hero.getCooldowns().addCooldown(Items.SHIELD,14);
                    cooldownEnd=now+14;
                }
                tell(s,Fencing.OPEN,14,now);
            }else if(foe instanceof Soldier other)stagger(other,now,14,true);
            foe.knockback(.68,-toward.x,-toward.z);
        }
        if(nextClink<=now&&hero.distanceToSqr(foe)<15*15){
            nextClink=now+5;
            if(action==Motion.BREAK)sound(foe,SoundEvents.SHIELD_BREAK,.43f,.72f);
            else ring(s,foe,false);
        }
    }
    void miss(Soldier s,int action,int now){
        if(action==Motion.BREAK)slipped++;
        if(now>=nextMiss&&s.distanceToSqr(hero)<13*13){
            nextMiss=now+4;
            sound(s,SoundEvents.PLAYER_ATTACK_SWEEP,.28f,action==Motion.BREAK?.84f:1.1f+(s.face()%4)*.03f);
        }
    }
    void finish(int now){
        if(cooldownEnd>now&&hero.getCooldowns().isOnCooldown(Items.SHIELD))hero.getCooldowns().removeCooldown(Items.SHIELD);
    }
    /** Only a real, unguarded wound can queue the matching return stroke.
     * Never look up a substitute if that opponent withdraws or falls. */
    void landed(Soldier s,LivingEntity foe,int action,int now){
        Hand h=s.hand;
        if(h.second||h.cease||s.isPassenger()||s.hurtTime>0||!active(foe))return;
        int next=Exchange.following(s.role,h.skill,s.combo,s.captain(),action);
        if(next==Motion.CALM||!Exchange.close(next,s.distanceToSqr(foe),facing(s,foe)))return;
        h.follow=foe;h.followAt=now+Exchange.LINK;h.followMove=next;
    }
    private boolean link(Soldier s,Hand h,int now){
        LivingEntity foe=h.follow;
        if(now>h.followAt||h.cease||h.read!=null||h.against!=null||h.opponent!=null||
           s.isPassenger()||s.hurtTime>0||s.isUsingItem()||!active(foe)||
           !Exchange.close(h.followMove,s.distanceToSqr(foe),facing(s,foe))){
            h.follow=null;return false;
        }
        if(now<h.followAt){
            s.getLookControl().setLookAt(foe,37,27);
            return true;
        }
        h.follow=null;
        if(h.followMove==Motion.JAB?!s.getMainHandItem().is(Armoury.LANCE.get()):
                !(s.getMainHandItem().getItem() instanceof SwordItem))return false;
        return s.hasLineOfSight(foe)&&start(s,foe,now,false,false,h.followMove);
    }
    static void recall(Soldier s){
        Hand h=s.hand;
        if(h==null)return;
        h.follow=null;
        if(h.second&&s.marked!=null){
            s.marked=null;s.impactAt=-1;h.second=false;
            if(Motion.delay(s.gesture())>0)s.motion(Motion.CALM);
        }
    }

    /** Decide on the committed attack before the animation plays. A fixed
     * heading is used from this point to contact, even if the opponent moves. */
    boolean start(Soldier s,LivingEntity foe,int now,boolean answer,boolean mayStep){
        return start(s,foe,now,answer,mayStep,Motion.CALM);
    }
    private boolean start(Soldier s,LivingEntity foe,int now,boolean answer,boolean mayStep,int follow){
        Hand h=s.hand;
        boolean mounted=s.isPassenger();
        int action=Motion.strike(s.role,s.face(),s.combo,mounted,Battle.carried(s,s.lance)&&s.lance.couch(battle.fieldOrder(s),foe.getX(),foe.getZ()));
        if(s.archery!=null&&s.archery.sidearm())action=(s.combo&1)==0?Motion.CUT:Motion.REVERSE;
        if(follow!=Motion.CALM)action=follow;
        else if(answer)action=Motion.RIPOSTE;
        else if(!mounted){
            boolean holding=foe.isBlocking()&&foe.getTicksUsingItem()>11&&facing(foe,s)>.35;
            if(lesson&&foe==hero&&s.combo==0||Fencing.opening(s.role,h.skill,s.combo,s.face(),holding,h.pressAgain>now))
                action=Motion.BREAK;
        }
        if(foe==hero&&!window.lane(now,action))return false;
        if(action==Motion.BASH&&s.role!=2&&s.gesture()==Motion.BASH)action=Motion.REVERSE;
        if(foe==hero)window.reserve(now,action);
        Vec3 toward=Battle.line(s,foe);
        if(s.isUsingItem())s.stopUsingItem();
        if(!mounted)halt(s);
        h.stop();s.combo++;
        if(follow!=Motion.CALM){h.second=true;pairs++;}
        if(answer)counters++;
        if(action==Motion.BREAK){
            heavy++;h.pressAgain=now+70;
            if(now>=nextRustle&&s.distanceToSqr(hero)<11*11){
                nextRustle=now+7;
                sound(s,SoundEvents.ARMOR_EQUIP_CHAIN,.37f,.67f+(s.face()%3)*.03f);
            }
        }
        if(action==Motion.COUCH)s.lance.commit();
        s.motion(action);s.marked=foe;s.strikeLine=toward;
        s.impactAt=now+Motion.delay(action);
        int pace=Fencing.tempo(s.role,h.skill,action,s.combo+s.face(),s.friendly());
        s.nextStrike=h.second?Exchange.recover(now,s.nextStrike,pace):now+pace;
        if(foe instanceof Soldier other&&other.hand!=null)notice(other,s,action,now,mayStep);
        if(!answer)offerAid(s,foe,action,now);
        return true;
    }
    /** Only a long, committed attack on an exposed archer, officer, wounded
     * neighbour or the player gets a response. No formation movement is needed.
     * The roster scan runs at the start of that swing, never for every pair. */
    private void offerAid(Soldier attacker,LivingEntity ward,int action,int now){
        int delay=Fencing.rescueDelay(action);
        if(delay<0||attacker.isPassenger()||ward.isPassenger())return;
        if(ward==hero){
            if(hero.isUsingItem()&&hero.getUseItem().is(Items.SHIELD))return;
        }else if(!(ward instanceof Soldier atRisk)||atRisk.role!=2&&!atRisk.captain()
                    &&atRisk.getHealth()>.4f*atRisk.getMaxHealth())return;
        double best=Double.MAX_VALUE;
        Soldier answer=null;
        for(var s:ranks){
            if(s==ward||s.friendly()==attacker.friendly()||s.role>1||s.isPassenger()||s.isNoAi()
                ||!active(s)||s.marked!=null||!s.getOffhandItem().is(Items.SHIELD))continue;
            Hand h=s.hand;
            if(h==null||h.cease||h.aidReady>now||h.against!=null||h.recover>now||h.opponent!=null
                ||h.read!=null||h.step!=null||h.holdUntil>now||s.hurtTime>6)continue;
            double gap=s.distanceToSqr(attacker);
            if(gap>7.29||!Fencing.canAssist(h.skill,action,s.nextStrike-now,gap,
                    s.distanceToSqr(ward),facing(s,attacker)))continue;
            double score=gap-.45*h.skill;
            if(score<best&&s.hasLineOfSight(attacker)&&s.hasLineOfSight(ward)){
                best=score;answer=s;
            }
        }
        if(answer==null)return;
        Hand h=answer.hand;
        h.against=attacker;h.ward=ward;h.aidAt=now+delay;
        h.aidReady=now+72;
    }
    private boolean assist(Soldier s,Hand h,int now){
        Soldier attacker=h.against;
        LivingEntity ward=h.ward;
        if(active(attacker)&&active(ward)&&attacker.marked==ward&&s.hurtTime<=6
            &&s.getOffhandItem().is(Items.SHIELD)&&!s.isPassenger()&&h.read==null&&h.opponent==null
            &&s.distanceToSqr(attacker)<=7.29&&s.distanceToSqr(ward)<=12.25
            &&!(ward==hero&&hero.isUsingItem()&&hero.getUseItem().is(Items.SHIELD))){
            halt(s);
            s.getLookControl().setLookAt(attacker,40,32);
            if(now<h.aidAt)return true;
            if(attacker.impactAt>now+Motion.delay(Motion.RIPOSTE)&&facing(s,attacker)>.35
                    &&s.hasLineOfSight(attacker)&&s.hasLineOfSight(ward)){
                start(s,attacker,now,true,false);
                h.ward=ward; // consumed by the actual contact test
                return true;
            }
        }
        h.against=null;h.ward=null;
        return false;
    }
    void helped(Soldier s,Soldier foe,LivingEntity ward,int now){
        if(ward==null||!active(ward)||foe.marked!=ward||foe.impactAt<=now||foe.isPassenger()
            ||foe.strikeLine==null||!Motion.within(foe.gesture(),foe.distanceToSqr(ward),
                foe.strikeLine.dot(Battle.line(foe,ward)))||!foe.hasLineOfSight(ward))return;
        if(active(foe))stagger(foe,now,9,false);
        rescues++;
        if(ward==hero&&now-lastNotice>=16)tell(s,Fencing.SAVED,20,now);
    }
    private void notice(Soldier s,Soldier other,int action,int now,boolean mayStep){
        Hand h=s.hand;
        if(h.cease||h.guardReady>now||h.recover>now||h.opponent!=null||s.marked!=null||s.isPassenger()
            ||s.isBlocking()&&action!=Motion.BREAK||s.role==2||h.read!=null||h.step!=null)return;
        int react=h.skill>=2?2:3;
        if(!Fencing.faces(facing(s,other)))return;
        int answer=Fencing.response(h.skill,h.mix++,action,s.getOffhandItem().is(Items.SHIELD),
                mayStep&&s.onGround(),Motion.delay(action)-react);
        if(answer!=Fencing.NO){
            h.read=other;h.reactAt=now+react;h.reactKind=answer;
        }
    }
    /** The defender has to find actual space beside them. No teleports, ghost
     * frames or invincibility. The same arc check resolves the hit either way. */
    private boolean moveAside(Soldier s,Soldier other,Hand h,int now){
        Vec3 dir=Battle.line(s,other);
        int sign=(h.mix&1)==0?1:-1;
        for(int n=0;n<2;n++){
            int side=n==0?sign:-sign;
            double x=s.getX()-side*1.75*dir.z-dir.x*.34,z=s.getZ()+side*1.75*dir.x-dir.z*.34;
            Vec3 end=ground.exact(Mth.floor(x),Mth.floor(z),true);
            if(end==null||Math.abs(end.y-s.getY())>.55||!level.noCollision(s,
                s.getBoundingBox().expandTowards(x-s.getX(),0,z-s.getZ())))continue;
            Vec3 floor=ground.exact(Mth.floor((x+s.getX())*.5),Mth.floor((z+s.getZ())*.5),true);
            if(floor==null||Math.abs(floor.y-s.getY())>.55)continue;
            if(s.isUsingItem())s.stopUsingItem();
            halt(s);s.stepAside(side);
            h.step=new Vec3(x,end.y,z);h.side=side;
            h.holdUntil=now+9;h.guardReady=now+50;
            s.nextStrike=Math.max(s.nextStrike,h.holdUntil+2);
            steps++;
            return true;
        }
        return false;
    }
    private void answerThreat(Soldier s,Hand h,int now,boolean mobile){
        Soldier attacker=h.read;
        h.read=null;
        if(!active(attacker)||attacker.marked!=s||s.marked!=null||s.isPassenger()
            ||attacker.impactAt<=now||!Fencing.faces(facing(s,attacker))||!s.hasLineOfSight(attacker))return;
        if(h.reactKind==Fencing.SIDESTEP&&mobile&&s.onGround()&&moveAside(s,attacker,h,now))return;
        if(h.reactKind==Fencing.COVER&&!s.isUsingItem()&&s.getOffhandItem().is(Items.SHIELD)){
            halt(s);
            s.startUsingItem(InteractionHand.OFF_HAND);
            s.motion(Motion.GUARD);h.holdUntil=attacker.impactAt+3;h.guardReady=now+36;
        }
    }
    /** Tick only the lightweight state machine. Target searches and navigation
     * remain staggered across five cohorts. */
    boolean busy(Soldier s,int now,boolean mobile){
        Hand h=s.hand;
        if(h.recover>now)return true;
        if(s.marked!=null){
            Vec3 dir=s.strikeLine;
            if(!active(s.marked)){
                s.marked=null;s.impactAt=-1;return true;
            }
            s.getLookControl().setLookAt(s.getX()+dir.x*2,s.marked.getEyeY(),s.getZ()+dir.z*2,42,35);
            if(!s.isPassenger()&&dir.lengthSqr()>.1){
                float angle=(float)(Math.atan2(dir.z,dir.x)*180/Math.PI-90);
                s.setYRot(Mth.approachDegrees(s.getYRot(),angle,28));
                s.setYBodyRot(Mth.approachDegrees(s.yBodyRot,angle,28));
            }
            return true;
        }
        if(h.against!=null&&assist(s,h,now))return true;
        if(h.read!=null&&now>=h.reactAt)answerThreat(s,h,now,mobile);
        if(h.step!=null){
            if(mobile&&now<h.holdUntil&&s.distanceToSqr(h.step)>.13){
                s.getMoveControl().setWantedPosition(h.step.x,h.step.y,h.step.z,1.26);
                if(active(s.opponent))s.getLookControl().setLookAt(s.opponent,55,40);
                return true;
            }
            h.step=null;h.holdUntil=0;
        }
        if(h.opponent!=null){
            var opponent=h.opponent;
            if(!active(opponent)||s.isPassenger()||now>h.replyUntil||s.distanceToSqr(opponent)>11){
                h.opponent=null;
            }else if(now>=h.turnAt){
                s.getLookControl().setLookAt(opponent,42,35);
                if(s.distanceToSqr(opponent)<Fencing.squaredReach(false,s.role,true)
                    &&facing(s,opponent)>.20&&s.hasLineOfSight(opponent)){
                    start(s,opponent,now,true,mobile);
                    return true;
                }
                h.opponent=null;
            }
        }
        if(now<h.holdUntil){
            if(active(s.opponent))s.getLookControl().setLookAt(s.opponent,40,35);
            return true;
        }
        return h.follow!=null&&link(s,h,now);
    }
}
