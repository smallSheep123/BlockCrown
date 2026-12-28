package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.FieldSignals;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Raid;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static cn.blockcrown.sim.Raid.*;

/** Optional opening of a normal, single-receipt battle. The sentries,
 * reserves and thieves are taken from the two real armies. The moment
 * an assignment ends it falls through to the normal weapons and orders. */
final class CampBattle {
    private static final int LIGHT=44;
    private final Battle battle;
    private final ServerPlayer hero;
    private final FieldGround ground;
    private final FieldPlan plan;
    private final List<Soldier> men;
    final RaidCamp camp;
    final int mode;
    final List<Soldier> sleeping=new ArrayList<>();
    final List<Soldier> watch=new ArrayList<>(2);
    private final Vec3[][] route=new Vec3[2][2];
    private final int[] suspicion=new int[2];
    private final int supplies;
    private int alert=-1,watching,orders,now,call=-1;
    private FieldPennant pennant;
    int heat;
    Soldier thief;
    boolean cut,lost;
    CampBattle(Battle battle,ServerPlayer hero,Campaign c,FieldGround ground,FieldPlan plan,List<Soldier> men){
        this.battle=battle;this.hero=hero;this.ground=ground;this.plan=plan;this.men=men;
        mode=Raid.mode(c);supplies=Raid.supply(c);
        int depth=mode==GUARD?0:REACH;
        camp=new RaidCamp(ground,plan.bx(0,depth),plan.bz(0,depth),men,false);
    }
    boolean start(){
        if(!camp.install())return false;
        if(mode==STORM)return true;
        boolean own=mode==GUARD;
        int count=0;
        for(Soldier s:men)if(s.friendly()==own&&!s.auxiliary&&s.role!=3)count++;
        int guards=Raid.sentries(count);
        for(Soldier s:men){
            if(s.friendly()!=own){
                if(own&&thief==null&&supplies>=0&&s.role!=2)thief=s;
                continue;
            }
            if(s.auxiliary||s.role==3)continue;
            if(watch.size()<guards){
                int i=watch.size(),sign=i==0?-1:1;
                watch.add(s);
                if(!own){
                    Vec3 out=point(sign*4,18);
                    if(out!=null)battle.reposition(s,out,plan.yaw()+180);
                    Vec3 far=point(sign*8,22);
                    route[i][0]=s.position();route[i][1]=far==null?s.position():far;
                }
            }else{
                sleeping.add(s);
                if(sleeping.size()<=8){
                    Vec3 stool=camp.seat(sleeping.size()-1);
                    if(stool!=null){
                        battle.reposition(s,stool,camp.facing(stool));
                        s.seated(true);
                    }
                }
            }
        }
        return true;
    }
    private Vec3 point(double u,double v){
        return ground.nearest(plan.bx(u,v),plan.bz(u,v),2,false);
    }
    boolean quiet(){return mode==STEAL&&alert<0;}
    boolean waiting(){return waiting(0);}
    boolean waiting(int group){
        if(!quiet())return false;
        if(orders==0&&pennant==null)return true;
        for(Soldier s:men)if(s.friendly()&&s.isAlive()&&FieldSignals.selected(group,s.role)&&!waiting(s))return false;
        return true;
    }
    void signal(FieldPennant chosen){
        if(quiet())pennant=chosen;
    }
    void order(int group){
        if(quiet())orders|=group==0?14:1<<group;
    }
    private boolean waiting(Soldier s){
        // A volley only releases the actual selected bowmen, not every
        // soldier in the highlighted group or another commander's men.
        return !battle.commands(s)||(orders&1<<FieldSignals.group(s.role))==0&&
                (pennant==null||!pennant.assigned(s));
    }
    private void moveHand(Soldier s,Vec3 at){
        s.getLookControl().setLookAt(at.x,at.y+1,at.z,30,30);
    }
    private void wake(Soldier s){
        if(s.seated())s.seated(false);
        s.repath=0;
        if(s.isAlive()&&s.hurtTime==0)s.motion(Motion.DRILL);
    }
    private void alarm(boolean sliced){
        if(!quiet())return;
        cut=sliced;
        alert=now;
        if(cut){
            camp.rack.stones(0);
            ground.level.playSound(null,BlockPos.containing(camp.horn),SoundEvents.LEASH_KNOT_BREAK,SoundSource.PLAYERS,1.1f,.8f);
            hero.displayClientMessage(Component.literal("§f号绳已断，先解决夜哨"),true);
        }else{
            ground.level.playSound(null,BlockPos.containing(camp.horn),SoundEvents.RAID_HORN.value(),SoundSource.HOSTILE,.55f,1.22f);
            hero.displayClientMessage(Component.literal("§c警号已响"),true);
        }
        for(Soldier s:watch)if(s.isAlive()){
            s.getNavigation().stop();s.repath=0;
            s.setCustomNameVisible(false);
        }
    }
    boolean press(){
        if(hero.isUsingItem()||!(quiet()||mode==GUARD&&!sleeping.isEmpty())||!camp.close(hero))return false;
        if(quiet())alarm(true);
        else{
            call=now;
            for(Soldier s:sleeping)wake(s);
            sleeping.clear();
            ground.level.playSound(null,BlockPos.containing(camp.horn),SoundEvents.RAID_HORN.value(),SoundSource.PLAYERS,.6f,1.12f);
            hero.displayClientMessage(Component.literal("§f号角响起，全队接战"),true);
        }
        return true;
    }
    private void scout(){
        watching=0;
        for(int i=0;i<watch.size();i++){
            Soldier guard=watch.get(i);
            if(!guard.isAlive()||guard.hurtTime>0){alarm(false);return;}
            double sq=guard.distanceToSqr(hero);
            boolean face=sq<196&&guard.getLookAngle().dot(hero.position().subtract(guard.position()).normalize())>.43;
            int before=suspicion[i];
            suspicion[i]=Raid.spot(before,hero.isShiftKeyDown(),hero.isSprinting()||hero.isPassenger(),face,
                    (face||sq<16)&&guard.hasLineOfSight(hero),sq);
            watching=Math.max(watching,suspicion[i]);
            if(before<280&&suspicion[i]>=280||before>=280&&suspicion[i]<280)guard.setCustomNameVisible(suspicion[i]>=280);
            if(watching>=800){alarm(false);return;}
            if((orders!=0||pennant!=null)&&(now+i)%4==0)for(Soldier other:men){
                if(other.friendly()&&other.isAlive()&&!waiting(other)&&guard.distanceToSqr(other)<12*12&&guard.hasLineOfSight(other)){
                    alarm(false);return;
                }
            }
        }
    }
    private void rest(){
        for(int i=sleeping.size()-1;i>=0;i--){
            var s=sleeping.get(i);
            boolean hit=!s.isAlive()||s.hurtTime>0||mode==STEAL&&s.distanceToSqr(hero)<2.8&&s.hasLineOfSight(hero);
            if(hit&&quiet())alarm(false);
            int elapsed=mode==GUARD?now:alert<0?-1:now-alert;
            // A man can still defend himself if contacted, even after the
            // horn was cut. Do not wake all the reserves on the same frame.
            if(hit||elapsed>=Raid.delay(mode,cut,s.file)){
                wake(s);sleeping.remove(i);
            }
        }
    }
    boolean contested(){
        if(hero.distanceToSqr(camp.wagon)<10&&hero.hasLineOfSight(thief))return true;
        for(Soldier s:men)if(s.friendly()&&s.isAlive()&&!sleeping.contains(s)&&s.distanceToSqr(thief)<8.5&&s.hasLineOfSight(thief))return true;
        return false;
    }
    private boolean torch(){
        if(now<32)return true;
        if(thief.hurtTime>0||contested()){
            heat=Math.max(0,heat-2);return false;
        }
        if(thief.distanceToSqr(camp.wagon)>6.25||ground.level.clip(new ClipContext(thief.getEyePosition(),
                camp.wagon.add(0,1,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,thief)).getType()!=HitResult.Type.MISS){
            heat=0;
            if(now%5==0)battle.move(thief,camp.wagon,1.19);
            return true;
        }
        battle.disengage(thief);battle.move(thief,null,1);moveHand(thief,camp.wagon);
        if(heat==0)thief.motion(Motion.CRAFT);
        if(++heat%4==0)ground.level.sendParticles(ParticleTypes.FLAME,camp.wagon.x,camp.wagon.y+1.4,camp.wagon.z,2,.54,.14,.42,.025);
        if(heat>=LIGHT){
            lost=true;
            ground.level.playSound(null,BlockPos.containing(camp.wagon),SoundEvents.FIRECHARGE_USE,SoundSource.HOSTILE,1f,.81f);
            hero.displayClientMessage(Component.literal("§c辎重受损，损失面包 1 份"),true);
        }
        return true;
    }
    void tick(int elapsed){
        now=elapsed;
        camp.smoke(now);
        if(quiet())scout();
        if(!sleeping.isEmpty())rest();
        if(thief!=null&&(!thief.isAlive()||lost||now>270)){thief=null;heat=0;}
        if(now%5==1){
            if(quiet())camp.point(camp.horn,"号架",now);
            else if(heat>0||lost&&now<360)camp.point(camp.wagon,"辎重",now);
            else if(mode==GUARD&&!sleeping.isEmpty())camp.point(camp.horn,"号角",now);
            else if(thief!=null)camp.point(camp.wagon,"辎重",now);
            else camp.point(null,"",now);
        }
        if(lost&&now%6==0&&now<360)ground.level.sendParticles(ParticleTypes.LARGE_SMOKE,camp.wagon.x,camp.wagon.y+1.4,camp.wagon.z,2,.38,.14,.36,.018);
    }
    boolean guide(Soldier s){
        if(mode==STORM){
            // Daylight: the rear watch covers the first line, unless
            // attacked. Its archers use the ordinary line-of-fire checks.
            return !s.friendly()&&s.role!=2&&s.file%2==1&&now<111&&s.hurtTime==0&&s.distanceToSqr(hero)>81;
        }
        if(sleeping.contains(s))return true;
        if(s==thief)return torch();
        if(!quiet())return false;
        if(s.friendly()){
            if(!waiting(s))return false;
            // If the observer retracts a silent order before the alarm,
            // release the old target and interrupt an unfinished draw.
            if(pennant!=null&&(s.opponent!=null||s.marked!=null||s.archery!=null&&s.isUsingItem())){
                battle.disengage(s);battle.move(s,null,1);
            }
            return true;
        }
        int i=watch.indexOf(s);
        if(i<0)return false;
        Vec3 aim=suspicion[i]>=280?hero.position():route[i][((now+i*57)/67)&1];
        if(now%5==i)battle.move(s,aim,.77);
        if(s.distanceToSqr(aim)>1)moveHand(s,aim);
        return true;
    }
    String hint(){
        if(mode==STORM)return now<111?"强攻，敌军分两队接战":"击溃守营者，多争取三天";
        if(quiet())return (camp.close(hero)?"按 R 割断号绳":(watching>=280?"哨兵起疑":"潜行绕哨")+"，距号架 "+range(camp.horn)+" 格")+"，夜哨 "+watch.size()+" 人";
        if(mode==STEAL)return sleeping.isEmpty()?(cut?"号绳已断":"敌营惊醒")+"，击溃守营者":
            (cut?"号绳已断":"警号响起")+"，尚有 "+sleeping.size()+" 人未起";
        if(heat>0)return "拦住纵火者，逼近或打断";
        if(!sleeping.isEmpty())return (camp.close(hero)?"按 R 吹响号角":"距号角 "+range(camp.horn)+" 格")+"，"+sleeping.size()+" 人未起";
        if(lost)return "辎重受损，击退夜袭";
        if(thief!=null)return "守住辎重，距车 "+range(camp.wagon)+" 格";
        return (call>=0?"全队已起，":"")+"击退夜袭";
    }
    private int range(Vec3 at){return (int)Math.round(hero.position().distanceTo(at));}
    int gauge(){return quiet()?watching/8:heat>0?heat*100/LIGHT:-1;}
    void clear(){
        for(Soldier s:sleeping)s.seated(false);
        sleeping.clear();camp.clear();
    }
}
