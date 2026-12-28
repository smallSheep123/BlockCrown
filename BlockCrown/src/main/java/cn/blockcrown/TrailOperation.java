package cn.blockcrown;

import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Visage;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import static cn.blockcrown.sim.ChapterBattle.*;
import static cn.blockcrown.sim.FieldMission.FAILURE;
import static cn.blockcrown.sim.FieldMission.SUCCESS;
import static net.minecraft.world.level.block.Blocks.*;

/** Live roads for the six field chapters. Only the detached ChapterScene
 * receipt leaves this object. Scene actors and scenery never edit the map. */
final class TrailOperation extends ChapterScene {
    private static final String[] WORDS={
        "他在我这儿讨过一碗水喝，说姓赫连，叫赫连生。",
        "牛是他赶走的，他自己认了。人家给的工钱还揣在怀里，一个铜子也没花。",
        "他说那边要关闸，他得赶回来报信，还叫我们快把剩下的牛牵走。",
        "追他的人躲在坡后头放的箭。我看见了，一直没敢跟人说。"};
    final List<Soldier> guards=new ArrayList<>();
    private final TrailTickets tickets;
    private final FieldMarks[] doors;
    private final int[] closed=new int[2];
    private final Vec3[] gate=new Vec3[2];
    private final List<Soldier> cutOff=new ArrayList<>();
    TrailRoad road;
    TrailTrain train;
    Soldier quarry,herder;
    Horse mount;
    private Soldier thief;
    private Vec3 previous,stone,escape;
    private double distance,furthest;
    private int knot,stop,arrival,wake,slow,quiet,steal,testimony,gateHits,stuck,markUntil;
    private boolean hurt,paused;
    TrailOperation(Context ctx){
        super(ctx);
        tickets=new TrailTickets(hero,level);
        doors=new FieldMarks[]{new FieldMarks(level),new FieldMarks(level)};
    }
    @Override FieldPlan layout(int bx,int bz){
        int start=switch(ch.code){
            case SNARE->72;
            case REINS->64;
            case WITNESS->c.sites.get(mission.site).faction==c.compact.decrees.effective(7)?51:83;
            case CONVOY->80;
            case GRAIN->156;
            case IRON->126;
            default->throw new IllegalStateException("Unknown road chapter "+ch.code);
        };
        road=new TrailRoad(ground.atlas,mission.site,start,ch.code==GRAIN||ch.code==CONVOY);
        return switch(ch.code){
            case SNARE->road.plan(ground,-10,3,0);
            case REINS->road.plan(ground,-6,1,0);
            case WITNESS->road.plan(ground,-8,0,0);
            case CONVOY->road.plan(ground,-7,5,12);
            case GRAIN->road.plan(ground,-8,7,-3);
            default->road.plan(ground,-25,0,0);
        };
    }
    Vec3 spot(double d,double side){return road.at(ground,d,side);}
    Soldier guard(int role,double d,double side,String name){
        int i=guards.size();
        Soldier s=enemy(role,i,ch.foes+extra);
        guards.add(s);
        if(name!=null){s.setCustomName(Component.literal(name));s.setCustomNameVisible(true);}
        Vec3 where=spot(d,side);
        if(role==3)where=ground.mountSpace(where,3,false);
        battle.reposition(s,where,TrailRoad.yaw(road.heading(d))+(d>0?180:0));
        s.station=where;
        return s;
    }
    @Override void start(Vec3 entry){
        previous=hero.position();
        switch(ch.code){
            case SNARE->{
                stone=spot(0,0);escape=road.center(60);
                marks.block(stone,ANDESITE,1.45,.58,1.3);
                marks.block(stone.add(0,.57,.06),MOSSY_COBBLESTONE,1.26,.32,1.05);
                marks.block(stone.add(.27,.89,0),WHITE_WOOL,.58,.035,.39);
                marks.block(stone.add(.19,.93,0),IRON_BLOCK,.16,.048,.16);
                Vec3 perch=spot(-1,-6);
                // A tree with a low hunting perch on the shoulder of the road.
                marks.block(perch,SPRUCE_LOG,.72,5.8,.72);
                marks.block(perch.add(.56,4,0),SPRUCE_PLANKS,3.25,.25,1.4);
                marks.block(perch.add(0,5.4,0),SPRUCE_LEAVES,2.5,1.57,2.55);
                marks.block(perch.add(0,6.75,0),SPRUCE_LEAVES,1.76,1.44,1.75);
                if(companion!=null){
                    Vec3 p=perch.add(1.73,4.25,0);
                    companion.setNoGravity(true);companion.setNoAi(true);
                    companion.moveTo(p.x,p.y,p.z,TrailRoad.yaw(stone.subtract(p)),0);
                    companion.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.BOW));
                }
                for(int i=0;i<10;i++)pine(1+i*6.3,(i%2==0?1:-1)*(6+(i%3)*1.7),5+i%4);
                pine(60,-4.6,8);pine(60,4.6,6);
                target(stone,"藏物石");
            }
            case REINS->{
                mount=WagonTeam.horse(level,c.seed,4,spot(0,0));
                if(companion==null)throw new IllegalStateException("Missing reins companion");
                companion.setNoAi(true);companion.setNoGravity(true);companion.setInvulnerable(false);
                companion.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));
                moveReins();
                mount.setLeashedTo(companion,true);
                escape=road.center(120);
                target(mount.position(),"缰绳");
            }
            case WITNESS->{
                Vec3 p=spot(0,0);
                herder=speaker(4,c.compact.decrees.effective(7),p,"牧户");
                herder.occupation(1);herder.visage(Visage.local(c.seed,mission.site,1,4,true));
                herder.setNoAi(true);herder.setInvulnerable(false);
                herder.setYRot(plan.yaw()+180);herder.setYBodyRot(plan.yaw()+180);herder.setYHeadRot(plan.yaw()+180);
                for(int i=0;i<2;i++){
                    int side=i==0?-1:1;
                    gate[i]=spot(0,side*6);
                    rail(-5,side*6,-1.5,side*6);rail(1.5,side*6,5,side*6);
                    rail(5,side*6,5,0);rail(-5,side*6,-5,side*2);
                }
                marks.block(spot(4,3),HAY_BLOCK,1.9,1.1,1.5);
                marks.block(spot(3,4),HAY_BLOCK,1.5,1.4,1);
                marks.block(spot(4,-3),WATER_CAULDRON,1.3,1.1,1.3);
                target(gate[0],"R 关栏门");
            }
            default->{
                if(ch.code==GRAIN)for(int i=0;i<6;i++)pine(-22+i*7,9+i%3,5+i%3);
                train=new TrailTrain(this);train.start();
            }
        }
        refreshTickets();
    }
    private void pine(double d,double side,int height){
        var root=road.sample(d,side);
        int x=(int)Math.floor(root.x),z=(int)Math.floor(root.z);
        if(ground.exact(x,z,false)==null)return;
        marks.block(root,SPRUCE_LOG,.58,height-.8,.58);
        for(int i=0;i<=2;i++){
            double w=3.52-i*1.16;
            marks.block(root.add(0,height-3.8+i*1.24,0),SPRUCE_LEAVES,w,1.52,w);
        }
    }
    private void rail(double a,double b,double u,double v){
        Vec3 start=spot(a,b),end=spot(u,v);
        int n=Math.max(1,(int)Math.ceil(start.distanceTo(end)/3.2));
        for(int j=0;j<=n;j++){
            Vec3 p=start.lerp(end,j/(double)n);
            marks.block(p.add(0,-.45,0),STRIPPED_SPRUCE_LOG,.25,1.94,.25);
            if(j>0){
                Vec3 before=start.lerp(end,(j-1.)/n);
                for(int k=0;k<2;k++)marks.beam(before.add(0,.4+k*.63,0),p,SPRUCE_PLANKS,.14,.2);
            }
        }
    }
    private void refreshTickets(){
        tickets.begin(hero);
        if(mount!=null)tickets.keep(mount.position());
        if(train!=null)train.keep(tickets);
        for(Soldier guy:men)if(guy.isAlive())tickets.keep(guy.position());
        if(herder!=null)tickets.keep(herder.position());
        if(companion!=null)tickets.keep(companion.position());
        tickets.refresh();
    }
    static void halt(Soldier s){
        if(s.archery!=null&&s.isUsingItem())s.archery.cancel(s);
        if(s.impactAt>=0){s.marked=null;s.impactAt=-1;}
        if(!s.getNavigation().isDone())s.getNavigation().stop();
    }
    static void look(Soldier s,LivingEntity at){
        s.getLookControl().setLookAt(at,55,38);
    }
    void walk(Soldier s,Vec3 p,double speed){
        if(s.distanceToSqr(p)<1.06){halt(s);return;}
        if(now>=s.repath){
            s.repath=now+9+(s.file%4);
            s.getNavigation().moveTo(p.x,p.y,p.z,speed);
        }
    }
    boolean threat(Vec3 where,double distance){
        for(Soldier s:guards)if(danger(s)&&s.distanceToSqr(where)<distance*distance)return true;
        return false;
    }
    boolean danger(Soldier s){return s.isAlive()&&!routing(s);}
    boolean shield(Soldier s){
        halt(s);look(s,hero);
        if(!s.isUsingItem()&&s.getOffhandItem().is(Items.SHIELD))s.startUsingItem(InteractionHand.OFF_HAND);
        return true;
    }
    @Override int play(int enemies){
        if(now%16==0)refreshTickets();
        if(train!=null)return train.play();
        return switch(ch.code){
            case SNARE->snare();
            case REINS->reins();
            default->witness();
        };
    }
    private void flee(boolean attacked){
        if(alarm||quarry==null)return;
        alarm=true;
        if(attacked&&stage==2){
            slow=now+60;
            for(Soldier guard:guards)if(guard!=quarry){
                guard.stopUsingItem();
                guard.nextStrike=Math.max(guard.nextStrike,slow);
                if(guard.hand!=null)guard.hand.guardReady=slow;
                guard.motion(Motion.RECOIL);
            }
        }
        stage=3;markUntil=now+60;quarry.repath=0;
        quarry.getNavigation().stop();
    }
    private int snare(){
        if(now<1200)return RUNNING;
        if(stage==0){
            stage=1;
            quarry=guard(0,16,0,"赛尔");quarry.visage(Visage.random(c.seed+222));
            for(int i=1;i<ch.foes;i++)guard(1,16+(i-1)/2*2,(i%2==0?-1:1)*2,"私雇护卫");
            say("苔雁","来了。先看他手上，别光盯着刀。");
            if(companion!=null)companion.motion(Motion.SIGNAL);
        }
        if(!quarry.isAlive())return FAILURE;
        if(!alarm){
            if(!hero.isShiftKeyDown()&&previous.subtract(hero.position()).horizontalDistanceSqr()>.0004
                    &&threat(hero.position(),8))flee(false);
            previous=hero.position();
            if(stage==1&&quarry.distanceToSqr(stone)<4){
                stage=2;arrival=now;halt(quarry);
            }
            if(stage==2){
                if((now-arrival)%24==0)quarry.motion(Motion.CRAFT);
                if(now-arrival>=200)flee(false);
            }
        }
        if(!alarm)return RUNNING;
        if(quarry.distanceToSqr(escape)<4)return FAILURE;
        if(wake>now){
            stage=4;halt(quarry);
            target(quarry.position(),"R 捆住赛尔");
            knot=held&&near(quarry.position(),3)?knot+1:0;
            if(knot>=60){progress=1;return SUCCESS;}
            return RUNNING;
        }
        if(stage==4){stage=3;quarry.setShiftKeyDown(false);quarry.repath=0;knot=0;}
        if(now-markUntil>=140){
            markUntil=now+60;
            if(companion!=null)companion.motion(Motion.SIGNAL);
        }
        if(now<markUntil)target(quarry.position(),"赛尔");else target(null,"");
        if(now%6==0){
            double min=Double.POSITIVE_INFINITY;
            for(int i=(int)Math.max(0,distance-4);i<=Math.min(60,distance+20);i++){
                double test=quarry.distanceToSqr(road.center(i));
                if(test<min){min=test;furthest=i;}
            }
            distance=furthest;
        }
        return RUNNING;
    }
    private boolean ambush(Soldier s){
        if(s.friendly())return !alarm&&battle.guideFormation(s);
        if(s==quarry){
            if(stage==1)walk(s,road.center(1),.79);
            else if(stage==3)walk(s,road.center(Math.min(60,distance+8)),1.23);
            else halt(s);
            return true;
        }
        if(!alarm){
            if(stage==1)walk(s,road.center(3+(s.file-1)/2*2).add(side(s,2)),.79);
            else halt(s);
            return true;
        }
        if(now<slow){halt(s);s.stopUsingItem();return true;}
        if(s.file>2&&s.distanceToSqr(quarry)>36&&s.distanceToSqr(hero)>16){
            walk(s,road.sample(Math.max(1,distance-2),s.file%2==0?2:-2),1.16);return true;
        }
        return false;
    }
    private Vec3 side(Soldier s,double width){
        Vec3 f=road.heading(3);
        return new Vec3(f.z,0,-f.x).scale(s.file%2==0?-width:width);
    }
    private void moveReins(){
        Vec3 f=road.heading(distance);
        float yaw=TrailRoad.yaw(f);
        WagonTeam.lead(mount,road.center(distance),yaw);
        Vec3 lead=road.sample(distance+2,.83);
        companion.setPos(lead);companion.setDeltaMovement(Vec3.ZERO);
        companion.setYRot(yaw);companion.setYBodyRot(yaw);companion.setYHeadRot(yaw);
    }
    private void fork(){
        stage++;stop=now+160;
        say("乌岱",switch(stage){
            case 1->"别催它。它在认那天走过的路。";
            case 2->"又停了？别拽，让它自己闻。";
            default->"它选好了，往这边。你看住后头！";
        });
        companion.motion(Motion.PONDER);
        if(stage==3)return;
        int n=stage==1?(ch.foes+1)/2:ch.foes;
        int first=guards.size();
        for(int i=first;i<n;i++){
            int index=i-first,wing=index%2==0?-1:1;
            boolean flank=stage==2&&index<2;
            Soldier s=guard(index%3==2?1:0,distance+(flank?4:-17-index/2*2),wing*(flank?10:2),"尾随者");
            if(flank)cutOff.add(s);
        }
    }
    private int reins(){
        if(mount==null||!mount.isAlive()||!companion.isAlive())return FAILURE;
        Soldier closest=null;
        double range=4;
        Vec3 rope=mount.position().lerp(companion.position(),.43);
        for(Soldier s:guards)if(danger(s)){
            double sq=s.distanceToSqr(rope);
            if(sq<range&&s.hurtTime==0){closest=s;range=sq;}
        }
        if(thief!=null&&(!danger(thief)||thief.distanceToSqr(rope)>5||thief.hurtTime>0))thief=null;
        if(thief==null){thief=closest;steal=0;}
        if(thief!=null){
            if(steal%23==0)thief.motion(Motion.CRAFT);
            if(++steal>=160)return FAILURE;
        }
        if(now<quiet){
            var attacker=companion.getLastHurtByMob();
            if(attacker instanceof Soldier s&&danger(s)&&now%25==0&&s.distanceToSqr(companion)<7){
                companion.motion(Motion.CUT);companion.doHurtTarget(s);
            }
        }else if(now>=stop&&thief==null&&distance<120){
            double d=Math.min((stage+1)*30,distance+.119);
            Vec3 next=road.center(d);
            if(blocked(next)){
                if(++stuck>=100){
                    for(int i=1;i<=6;i++){
                        double step=Math.min((stage+1)*30,distance+i);
                        if(!blocked(road.center(step))){distance=step;moveReins();break;}
                    }
                    stuck=0;
                }
            }else{distance=d;moveReins();stuck=0;}
            if(stage<3&&distance>=(stage+1)*30)fork();
        }
        target(thief==null?mount.position():thief.position(),thief==null?"缰绳":"抢马");
        if(distance>=120&&routed){progress=1;return SUCCESS;}
        return RUNNING;
    }
    boolean blocked(Vec3 at){
        int x=(int)Math.floor(at.x),z=(int)Math.floor(at.z);
        return ground.exact(x,z,false)==null;
    }
    private int openGate(){
        for(int i=0;i<2;i++)if(closed[i]==0&&near(gate[i],3.4))return i;
        return -1;
    }
    Vec3 gate(int i){return gate[i];}
    int stealing(){return steal;}
    private void lock(int i){
        closed[i]=300;
        double side=i==0?-6:6;
        for(double h:new double[]{.32,.84,1.31})doors[i].beam(spot(-1.6,side).add(0,h,0),
            spot(1.6,side),DARK_OAK_LOG,.22,.25);
        doors[i].block(gate[i].add(0,.75,0),IRON_BLOCK,.34,.39,.31);
    }
    private void gang(){
        int batch=stage++;
        int num=(batch+1)*ch.foes/3;
        int first=guards.size();
        for(int i=first;i<num;i++){
            int side=i%2==0?-1:1;
            boolean bow=i>=ch.foes-2;
            guard(bow?2:0,(i-first)/2*2-1,side*(bow?18:15),"打手");
        }
    }
    private int witness(){
        if(hurt||!herder.isAlive())return FAILURE;
        if(now<400){
            int i=openGate();
            if(i<0)i=closed[0]==0?0:closed[1]==0?1:-1;
            target(i<0?herder.position():gate[i],i<0?"牧户":"R 关栏门");
            return RUNNING;
        }
        if(stage<3&&stage<=progress)gang();
        for(int i=0;i<2;i++)if(closed[i]>0&&(gateHits&1<<i)!=0&&--closed[i]==0){
            doors[i].clear();closed[i]=-1;
        }
        gateHits=0;
        paused=threat(herder.position(),4);
        target(herder.position(),paused?"击退牧户身旁的敌人":"牧户");
        if(!paused){
            if(testimony%77==0)herder.motion(Motion.GREET);
            if(++testimony==400){
                testimony=0;herder.voice(Motion.GREET);
                say("牧户",WORDS[progress++]);
                if(progress==4)return SUCCESS;
            }
        }
        return RUNNING;
    }
    @Override boolean guide(Soldier s){
        if(train!=null)return train.guide(s);
        if(ch.code==SNARE)return ambush(s);
        if(s.friendly())return false;
        if(ch.code==REINS){
            if(s==thief){halt(s);look(s,companion);return true;}
            if(cutOff.contains(s)&&s.hurtTime==0&&s.distanceToSqr(mount)>2){
                walk(s,mount.position().lerp(companion.position(),.43),1.21);return true;
            }
        }else if(ch.code==WITNESS){
            int i=s.file%2;
            if(closed[i]>0){
                if(s.distanceToSqr(gate[i])>5)walk(s,gate[i],1.06);
                else{
                    halt(s);gateHits|=1<<i;
                    if(now%24==0)s.motion(Motion.CHOP);
                }
                return true;
            }
        }
        return false;
    }
    @Override LivingEntity preferred(Soldier s){
        if(s.friendly())return null;
        if(ch.code==WITNESS&&herder!=null&&(s.role==2||s.distanceToSqr(herder)<49))return herder;
        if(ch.code==REINS&&cutOff.contains(s))return companion;
        if(ch.code==REINS||ch.code==SNARE&&alarm&&s.file<=2)return hero;
        return null;
    }
    @Override float damage(LivingEntity victim,DamageSource source,float amount){
        if(amount<=0)return amount;
        if(train!=null)return train.damage(victim,source,amount);
        if(ch.code==SNARE){
            if(victim==companion)return 0;
            if(victim instanceof Soldier s&&!s.friendly())flee(true);
            if(victim==quarry){
                if(wake>now)return 0;
                float minimum=quarry.getMaxHealth()*.30f;
                if(quarry.getHealth()-amount<=minimum){
                    wake=now+160;stage=4;halt(quarry);quarry.setShiftKeyDown(true);quarry.motion(Motion.SHELTER);
                    return Math.max(0,quarry.getHealth()-minimum);
                }
            }
        }
        if(victim==thief){thief=null;steal=0;}
        if(victim==companion){
            quiet=now+38;companion.motion(Motion.GUARD);
            return Math.max(0,Math.min(amount,companion.getHealth()-companion.getMaxHealth()*.1f));
        }
        if(victim==herder&&herder.getHealth()-amount<=herder.getMaxHealth()*.1f){
            hurt=true;herder.motion(Motion.SHELTER);
            return Math.max(0,herder.getHealth()-herder.getMaxHealth()*.1f);
        }
        return amount;
    }
    @Override boolean press(){
        if(train!=null)return train.press();
        if(ch.code==WITNESS&&now<400){
            int i=openGate();if(i>=0){lock(i);return true;}
        }
        return ch.code==SNARE&&stage==4&&near(quarry.position(),3);
    }
    static String secs(int ticks){return Math.max(0,(ticks+19)/20)+" 秒";}
    @Override String hint(){
        if(train!=null)return train.hint();
        String text=switch(ch.code){
            case SNARE->switch(stage){
                case 0->"布防还剩 "+secs(1200-now)+"，别让赛尔逃进林口";
                case 1->"靠近敌人 8 格内要潜行";
                case 2->"赛尔将在 "+secs(arrival+200-now)+" 后翻完石头逃走";
                case 4->"长按 R 捆住赛尔 "+secs(60-knot)+"，他将在 "+secs(wake-now)+" 后起身";
                default->ch.goal();
            };
            case REINS->thief!=null?"敌人抢马，还剩 "+secs(160-steal)+"，击中他可打断":
                distance>=120?"在牛道入口击退尾随者":now<stop?"第 "+stage+" 处岔路，马还要停 "+secs(stop-now):
                    "护住缰绳，已走 "+(int)distance+"/120 格";
            default->now<400?"布防还剩 "+secs(400-now)+"，按 R 关门，已关 "+((closed[0]>0?1:0)+(closed[1]>0?1:0))+"/2 扇":
                "证词 "+progress+"/4 段，"+(paused?"问话暂停，清除牧户 4 格内的敌人":"再守 "+secs(400-testimony)+" 可听完一段");
        };
        return text+FieldOperation.bearing(hero,focus);
    }
    @Override int gauge(){
        if(train!=null)return train.gauge();
        return switch(ch.code){
            case SNARE->stage==0?now/12:stage==4?knot*100/60:stage==2?(now-arrival)/2:-1;
            case REINS->thief==null?(int)(distance*100/120):steal*100/160;
            default->now<400?now/4:(progress*400+testimony)/16;
        };
    }
    @Override void cleanup(){
        if(train!=null)train.clear();
        if(mount!=null){mount.dropLeash(false,false);mount.discard();}
        if(herder!=null)herder.discard();
        for(var set:doors)set.clear();
        tickets.clear();
    }
}
