package cn.blockcrown;

import cn.blockcrown.sim.BatteryOrder;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Windlass;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Optional second hand on the empty end of a live engine. This is a
 * short job inside the normal recovery, not an extra operator slot. */
final class GunWindlass {
    private final Siege wall;
    private final SiegeArtillery.Gun gun;
    private final SiegeCart rig;
    private int fired,started,seek;
    private double cos,sin;
    private LivingEntity hand;
    private Vec3 point;
    private boolean active;
    int assists,interrupts,inquiries;
    GunWindlass(Siege wall,SiegeArtillery.Gun gun){
        this.wall=wall;this.gun=gun;rig=gun.rig;
    }
    boolean occupied(LivingEntity who){return who!=null&&who==hand;}
    private int mainSide(){
        if(gun.crew==null)return 0;
        return Windlass.side(gun.crew.getX()-rig.getX(),gun.crew.getZ()-rig.getZ(),cos,sin);
    }
    private boolean freeEnd(Vec3 p){
        return Windlass.socket(mainSide(),p.x-rig.getX(),p.y-rig.getY(),p.z-rig.getZ(),cos,sin);
    }
    void arm(){
        fired=wall.age;
        double angle=Math.toRadians(rig.getYRot());
        cos=Math.cos(angle);sin=Math.sin(angle);
        active=mainSide()!=0;seek=fired+4;
    }
    private void release(boolean completed){
        if(hand==null)return;
        if(hand instanceof Soldier s){
            if(started>0&&s.gesture()==Motion.WINDLASS)s.motion(Motion.CALM);
            s.getNavigation().stop();s.repath=0;
        }else if(!completed)wall.artillery.note("搭手中断，照常上弦");
        if(!completed)interrupts++;
        if(rig.assistant()!=0)rig.assistant(null);
        hand=null;point=null;started=0;
    }
    void clear(){
        active=false;
        release(false);
    }
    private void begin(LivingEntity actor){
        hand=actor;point=null;started=wall.age;
        if(actor instanceof Soldier s){
            s.getNavigation().stop();
            s.getLookControl().setLookAt(rig,60,40);
            s.motion(Motion.WINDLASS);
        }else actor.swing(InteractionHand.MAIN_HAND,true);
        rig.assistant(actor);
        sound(.67f);
    }
    private void sound(float pitch){
        wall.level.playSound(null,rig.blockPosition(),SoundEvents.CROSSBOW_LOADING_MIDDLE,SoundSource.BLOCKS,.78f,pitch);
    }
    private boolean open(){return active&&Windlass.join(wall.age-fired)&&gun.crew!=null;}
    private boolean able(LivingEntity who){
        return who.isAlive()&&who.onGround()&&who.level()==wall.level&&!who.isPassenger()&&
            !who.isUsingItem()&&who.hurtTime==0&&freeEnd(who.position())&&
            wall.artillery.missiles.clear(who.getEyePosition(),rig.position().add(0,1.21,0));
    }
    boolean press(){
        if(occupied(wall.hero))return true;
        if(!open()||hand!=null)return false;
        if(!freeEnd(wall.hero.position()))wall.artillery.note("靠近投石手对侧的绞盘");
        else if(!able(wall.hero)||wall.hero.isShiftKeyDown()||!gun.attended()||!wall.free(gun.crew)||
            wall.contested(gun.crew,wall.artillery.men,4.2))wall.artillery.note("搭手受阻，须站稳并腾出双手");
        else begin(wall.hero);
        return true;
    }
    String status(){
        if(!active)return null;
        if(hand!=null&&started!=0)return (hand==wall.hero?"站稳，协力上弦 ":"两人上弦 ")+percent()+"%";
        if(!open()||hand!=null)return null;
        return freeEnd(wall.hero.position())?"R 搭手上弦，节省 1.2 秒":"上弦中，到投石手对侧搭手";
    }
    int percent(){return started==0?-1:Windlass.percent(wall.age-started);}
    /** Reuse the same exclusions as casualty relief. No last sentry, ram
     * escort, active archer, assigned guard or foreign detachment is borrowed.
     * Only the nearest candidate ever tries to path, and only on this tier. */
    private void volunteer(){
        int activeMen=0,spare=0;
        Soldier best=null;
        double bestSq=5.25*5.25;
        inquiries++;seek=wall.age+14;
        for(var s:wall.artillery.men){
            if(!s.isAlive()||s.isNoAi()||s.level()!=wall.level||wall.attacking(s)!=gun.outside)continue;
            activeMen++;
            if(s==gun.crew||!gun.relief.free(s))continue;
            spare++;
            double d=s.distanceToSqr(rig);
            if(d>=bestSq||!s.onGround()||!gun.relief.near(s)||
               Windlass.side(s.getX()-rig.getX(),s.getZ()-rig.getZ(),cos,sin)!=-mainSide())continue;
            bestSq=d;best=s;
        }
        if(best==null||!BatteryOrder.replace(gun.outside,activeMen,spare)||
           wall.contested(best,wall.artillery.men,5.5)||!gun.relief.clearSight(best))return;
        Vec3 slot=freeEnd(best.position())?best.position():gun.relief.station(best);
        if(slot==null||!freeEnd(slot)||best.distanceToSqr(slot)>12.25||wall.hero.distanceToSqr(slot)<1.2)return;
        for(var s:wall.artillery.men)if(s!=best&&s.isAlive()&&s.distanceToSqr(slot)<1.2)return;
        hand=best;point=slot;
        wall.battle.disengage(best);
        if(best.isUsingItem())best.stopUsingItem();
        best.getNavigation().stop();best.repath=0;
    }
    void tick(){
        if(!active)return;
        if(hand==null||started==0){
            if(!open()){clear();return;}
            // A nearby player has first refusal, independent of command rank.
            if(hand==null&&wall.age>=seek&&(!gun.own()||wall.hero.distanceToSqr(rig)>36))volunteer();
            if(hand==null)return;
        }
        if(hand instanceof Soldier s){
            if(!gun.relief.free(s)||s.isUsingItem()||wall.contested(s,wall.artillery.men,4.2)){
                clear();return;
            }
            if(started==0){
                if(!able(s)){
                    if(wall.battle.decisionSlot(s,wall.battle.readyAt(s)))wall.battle.move(s,point,1.04);
                    return;
                }
                begin(s);
            }
            if(s.gesture()!=Motion.WINDLASS){clear();return;}
            s.getLookControl().setLookAt(rig,48,35);
        }else if(hand.isShiftKeyDown()){clear();return;}
        if(!able(hand)){clear();return;}
        int work=wall.age-started;
        if(work>0&&work%10==0){
            if(hand==wall.hero)hand.swing(InteractionHand.MAIN_HAND,true);
            sound(.78f);
        }
        if(work<Windlass.WORK)return;
        if(!gun.ammo.assist(wall.age)){clear();return;}
        gun.seek=Windlass.next(gun.seek,fired);
        assists++;
        if(hand==wall.hero)wall.voices.hand(gun);
        if(gun.own())wall.artillery.note("§6合力上弦，下一发提前 1.2 秒");
        sound(1.12f);
        active=false;release(true);
    }
}
