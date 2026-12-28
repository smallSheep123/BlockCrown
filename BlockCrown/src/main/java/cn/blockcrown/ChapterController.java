package cn.blockcrown;

import cn.blockcrown.sim.ChapterBattle;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.Stories;
import java.util.Arrays;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static cn.blockcrown.sim.ChapterBattle.*;

/** All state between confirmation and settlement lives on the integrated
 * server. Holding a key is a short lease, never a client-provided duration. */
final class ChapterController {
    final ChapterScene scene;
    final ServerPlayer hero;
    Vec3 banner;
    private Vec3 casualty;
    private Soldier medic;
    boolean expired,withdrawing;
    private boolean helped;
    private int lease=-1,retreat,showExit=-1,wounded=-1,aid;

    ChapterController(ChapterScene.Context ctx){
        hero=ctx.hero();
        scene=switch(ctx.c().mission.chapter.code){
            case SNARE,REINS,WITNESS,CONVOY,GRAIN,IRON->new TrailOperation(ctx);
            case STORE,SEAL,OAK->new KeepOperation(ctx);
            case TIDE,HART,SHIP,PRISONER->new TideOperation(ctx);
            case TRACK,BELLTOWER->new TrackOperation(ctx);
            case LEDGER,INK,INN,LOFT,KEYS->ErrandOperation.create(ctx);
            default->throw new IllegalStateException("Unknown operation");
        };
    }
    void start(FieldPlan plan,Vec3 entry){
        scene.plan=plan;
        int k=scene.mission.action;
        if(k>=0&&k<8)
            scene.companion=scene.speaker(24+k,k,scene.point(-3,1),Stories.name(k));
        banner=scene.point(3,-6);
        if(entry.distanceToSqr(banner)<17)banner=scene.point(-5,-7);
        if(scene instanceof ErrandOperation err){
            banner=err.yard.pass?err.yard.at(24,-4):err.yard.at(-12,-13);
        }
        scene.marks.flag(banner,Blocks.BLUE_WOOL);
        scene.start(entry);
        pointGuide();
    }
    long sun(long original){
        if(scene instanceof TrackOperation track)return track.sun();
        if(scene instanceof ErrandOperation sceneAtHome)return sceneAtHome.sun();
        return scene.ch.code==SNARE?scene.now>=1200?20900:14500:original;
    }
    boolean down(){return wounded>=0;}
    boolean unavailable(LivingEntity target){
        if(target==hero)return down();
        if(target instanceof Soldier s)return scene.routing(s)||scene.repelled(s)||scene.stand(s);
        return false;
    }
    float damage(LivingEntity target,DamageSource source,float amount){
        if(down()&&(target==hero||source.getEntity()==hero))return 0;
        if(target instanceof Soldier s&&scene.men.contains(s)){
            if(scene.repelled(s))return 0;
            if(scene.routing(s)&&(!scene.casualty(s)&&scene.ch.code!=STORE||source.getEntity()!=hero))return 0;
            if(s.friendly()&&s==medic)aid=0;
        }
        return scene.damage(target,source,amount);
    }
    void hold(boolean state,int now){
        lease=state&&!down()?now+7:-1;
    }
    boolean press(){
        if(down()||scene.near(banner,3.6))return true;
        showExit=-1;
        return scene.press();
    }
    void requestExit(){if(!down())showExit=scene.now+180;}
    boolean rescue(int now){
        if(scene.ch.errand()||helped||down())return false;
        hero.stopRiding();hero.stopUsingItem();hero.setDeltaMovement(Vec3.ZERO);
        casualty=hero.position();
        hero.setForcedPose(Pose.SWIMMING);
        lease=showExit=-1;wounded=now;
        scene.held=false;helped=true;
        return true;
    }
    private boolean eligible(Soldier s){
        return s!=null&&s.isAlive()&&s.friendly()&&s.level()==scene.level&&
            (s!=scene.companion||s.getHealth()>s.getMaxHealth()*.1f);
    }
    private void aid(int tick){
        if(tick-wounded>=300){expired=true;return;}
        hero.stopUsingItem();hero.setDeltaMovement(Vec3.ZERO);hero.fallDistance=0;
        if(hero.distanceToSqr(casualty)>.22)
            hero.connection.teleport(casualty.x,casualty.y,casualty.z,hero.getYRot(),hero.getXRot());
        if(!eligible(medic)||aid==0&&tick%15==0){
            Soldier best=eligible(scene.companion)&&scene.companion.distanceToSqr(hero)<9?scene.companion:null;
            double distance=best==null?Double.MAX_VALUE:best.distanceToSqr(hero);
            for(var s:scene.men)if(eligible(s)&&s.distanceToSqr(hero)<distance){
                best=s;distance=s.distanceToSqr(hero);
            }
            if(medic!=best)aid=0;
            medic=best;
        }
        if(!eligible(medic)||medic.distanceToSqr(hero)>10||!medic.hasLineOfSight(hero)){aid=0;return;}
        if(++aid<60)return;
        if(medic!=scene.companion)medic.setShiftKeyDown(false);
        medic=null;wounded=-1;
        hero.setForcedPose(null);
        hero.setHealth(Math.max(1f,.30f*hero.getMaxHealth()));hero.invulnerableTime=30;
        hero.playSound(SoundEvents.PLAYER_LEVELUP,.45f,.8f);
    }
    void begin(int tick){
        scene.now=tick;
        if(down())aid(tick);
        boolean pressed=!down()&&tick<=lease;
        boolean atFlag=scene.near(banner,3.6);
        scene.held=pressed&&!atFlag;
        if(pressed&&atFlag){if(++retreat>=100)withdrawing=true;}else retreat=0;
        if(scene.routed&&(scene.ch.code!=IRON||scene.reinforcementsRouted))return;
        int first=0,later=0;
        for(Soldier s:scene.men)if(!s.friendly()&&(scene.casualty(s)||scene.repelled(s))){
            if(scene.ch.code==IRON&&s.file>=scene.ch.foes)later++;else first++;
        }
        if(first>=scene.ch.breakAt())scene.routed=true;
        if(scene.extra>0&&scene.ch.code==IRON&&later*100>=scene.extra*60)scene.reinforcementsRouted=true;
    }
    boolean atBanner(){return retreat>0;}
    boolean assist(Soldier s){
        if(down()&&s==medic){
            scene.battle.disengage(s);
            if(aid>0){
                s.getNavigation().stop();s.getLookControl().setLookAt(hero);s.setShiftKeyDown(true);
            }else if(scene.now%6==1){
                s.setShiftKeyDown(false);
                s.getNavigation().moveTo(hero,1.38);
            }
            return true;
        }
        if(!scene.routing(s)&&!scene.repelled(s)||scene.casualty(s))return false;
        scene.battle.disengage(s);
        if(s.isUsingItem())s.stopUsingItem();
        if(scene.ch.code==STORE){
            s.getNavigation().stop();s.setShiftKeyDown(true);
        }else if((scene.now+s.file)%29==0){
            Vec3 dir=s.position().subtract(hero.position()).multiply(1,0,1).normalize();
            Vec3 to=s.position().add(dir.scale(12));
            if(s.distanceToSqr(hero)>38*38)s.getNavigation().stop();
            else s.getNavigation().moveTo(to.x,to.y,to.z,1.36);
        }
        return true;
    }
    private void pointGuide(){
        if(down()){
            scene.marks.guide(medic==null?null:medic.position().add(0,2.44,0),"救援",scene.now);
        }else if(showExit>=scene.now||retreat>0){
            scene.marks.guide(banner.add(0,4.08,0),"撤退点（蓝旗）",scene.now);
        }else scene.marks.guide(scene.focus==null?null:scene.focus.add(0,2.35,0),scene.label,scene.now);
    }
    int tick(int enemies){
        if(scene.now>=scene.limit)return scene.timeout();
        int result=scene.play(enemies);
        if(scene.now%5==0)pointGuide();
        return result;
    }
    int gauge(){
        if(down())return aid*100/60;
        if(retreat>0)return retreat;
        return scene.gauge();
    }
    String hint(){
        if(down())return "负伤，"+(aid>0?"正在救治":"等待救援")+"    还剩 "+Math.max(0,(319-scene.now+wounded)/20)+" 秒";
        if(retreat>0||showExit>=scene.now||scene.near(banner,3.6))
            return "蓝旗旁长按 R 撤退 "+(retreat/20)+"/5 秒"+FieldOperation.bearing(hero,banner);
        return scene.hint();
    }
    void finish(boolean down){
        if(scene instanceof ErrandOperation err){err.closing=true;err.leave(down);}
        ChapterBattle receipt=scene.ch;
        receipt.progress=scene.progress;receipt.stage=scene.stage;receipt.flags=scene.flags;
        receipt.alarm=scene.alarm;receipt.breached=scene.breached;receipt.extra=scene.extra;receipt.dead=scene.dead;
        Arrays.fill(receipt.losses,0);
        receipt.fallen=0;
        for(var s:scene.men)if(!s.friendly()&&scene.casualty(s)){
            receipt.fallen++;receipt.losses[s.role]++;
        }
        if(!receipt.valid(scene.c,scene.mission.action))throw new IllegalStateException("Invalid chapter result "+receipt.code);
        scene.mission.chapter=receipt;
    }
    void cleanup(){
        if(down())hero.setForcedPose(null);
        if(scene.companion!=null)scene.companion.discard();
        scene.cleanup();
    }
}
