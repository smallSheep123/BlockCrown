package cn.blockcrown;

import cn.blockcrown.sim.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static cn.blockcrown.sim.FieldMission.*;

/** A live objective over the same terrain, navigation, army and damage path
 * as an ordinary battle. Only FieldMission owns a durable campaign result. */
final class FieldOperation {
    private final Battle battle;
    private final Campaign c;
    private final FieldMission mission;
    private final int type,site,serial,number,reinforcements;
    private final FerryPlan ferry;
    private final ServerPlayer hero;
    private final ServerLevel level;
    private final FieldGround ground;
    private final FieldMarks marks;
    private final List<Soldier> men;
    private final List<Vec3> goals=new ArrayList<>();
    private final List<Soldier> residents=new ArrayList<>();
    private final boolean[] secured=new boolean[12],following=new boolean[12];
    private final Vec3[] patrol=new Vec3[6];
    private FieldPlan plan;
    private final ChapterController story;
    private final NavalOperation naval;
    ChapterController story(){return story;}
    private FieldHunt hunt;
    private Vec3 rally,focus;
    private String label="";
    private int progress,lastUse=-20,limit,spawned,hold,away,tracking,hiding,attempts,seenAt=-1,companions;
    private boolean exposed,carrying,alert,turned,finished,contested,settled;
    private int outcome=FAILURE;

    FieldOperation(Battle battle,ServerPlayer hero,Campaign c,FieldGround ground,List<Soldier> men){
        this.battle=battle;this.hero=hero;this.c=c;this.ground=ground;this.men=men;
        level=ground.level;marks=new FieldMarks(level);
        mission=c.mission;site=mission.site;type=mission.type;serial=mission.serial;
        naval=type==NAVAL?new NavalOperation(battle,hero,c,ground,men):null;
        story=mission.chapter==null?null:new ChapterController(new ChapterScene.Context(battle,hero,c,ground,men,marks));
        progress=mission.initial(c);
        number=c.parties.get(c.encounter).count;
        reinforcements=mission.escorts();
        ferry=type>=LION&&type<=PINCER?ground.atlas.ferry(site):null;
        limit=20*(mission.seconds()>0?mission.seconds():300);
        if(type==WATER)limit=(int)(24000L-Math.floorMod(c.sunTicks(),24000L));
    }
    int escorts(){return reinforcements;}
    boolean crossing(){return ferry!=null;}
    FerryPlan.Slot place(boolean ally,int index,int total){return ferry.slot(ally,index,total);}
    /** A narrow approach waypoint keeps melee troops off the pools. Slots
     * persist across path refreshes and no entity or block is moved by hand. */
    Vec3 course(Soldier s,Vec3 target){
        if(ferry==null||target==null)return target;
        double from=s.getZ()-ferry.z-.5,to=target.z-ferry.z-.5;
        double side=s.getX()-ferry.x-.5;
        if(Math.abs(from)>9&&Math.signum(from)==Math.signum(to)&&Math.abs(to)>9)return target;
        if(Math.abs(from-to)<4||Math.abs(side)<=3&&Math.abs(target.x-ferry.x-.5)<=3)return target;
        int lane=(s.file%3-1)*2;
        int offset;
        if(Math.abs(side)>3.25&&Math.abs(from)>7.5)offset=from<0?-10:10;
        else if(Math.abs(to)>9)offset=to<0?-10:10;
        else return target;
        if(Math.abs(side-lane)<1.5&&Math.abs(from-offset)<2)return target;
        int x=ferry.x+lane,z=ferry.z+offset;
        return new Vec3(x+.5,ground.atlas.column(x,z).floor()+1,z+.5);
    }
    int colors(boolean ally,boolean borrowed,int defaultSide){
        if(borrowed)return mission.escortSide(c);
        return ally?defaultSide:mission.opposition(c);
    }
    Vec3 navalStation(boolean ally,int file){return naval!=null?naval.station(ally,file):null;}
    Vec3 entry(FieldPlan layout){
        if(naval!=null)return naval.entry();
        return ground.required(layout.x(),layout.z());
    }
    FieldPlan plan(int x,int z){
        if(naval!=null)return naval.layout(x,z);
        if(story!=null)return story.scene.layout(x,z);
        var spot=Realm.PLACES[site];
        if(ferry!=null)return ferry.field();
        return switch(type){
            case BELL,RESCUE->new FieldPlan(spot.bx(),spot.bz()+3,0,-1,6,false);
            case TIMBER->new FieldPlan(spot.bx(),spot.bz()-22,0,-1,7,false);
            case WATER->new FieldPlan(spot.bx(),spot.bz()-5,0,-1,5,false);
            case GATEHOUSE->new FieldPlan(spot.bx(),spot.bz()-17,0,-1,7,false);
            case HUNT->PracticeGround.choose(ground.atlas,spot.bx(),spot.bz(),Practice.PASS);
            case REARGUARD,AMBUSH,ESCORT->PracticeGround.choose(ground.atlas,x,z,Practice.VOLLEY);
            default->PracticeGround.choose(ground.atlas,spot.bx(),spot.bz(),Practice.VOLLEY);
        };
    }
    private Vec3 point(double side,double distance){
        return ground.required(plan.bx(side,distance),plan.bz(side,distance));
    }
    void deploy(FieldPlan plan,Vec3 entry){
        this.plan=plan;
        if(naval!=null){naval.deploy();return;}
        if(story!=null){story.start(plan,entry);return;}
        switch(type){
            case TIMBER->{
                for(int i=-1;i<=1;i++){
                    Vec3 p=point(i*7,12+Math.abs(i)*4);
                    goals.add(p);marks.timber(p);
                }
                if(progress>0)secured[0]=true;
            }
            case BELL,RESCUE->houses();
            case WATER->{
                Vec3 from=point(2,2),to=point(-2,32);
                goals.add(from);goals.add(to);
                marks.block(from,Blocks.WATER_CAULDRON,1,1,1);
                marks.block(to,Blocks.CAULDRON,1,1,1);
                marks.flag(point(3,2),Blocks.ORANGE_WOOL);
                marks.flag(point(-3,32),Blocks.BROWN_WOOL);
                for(int i=0;i<6;i++)patrol[i]=point(i%2==0?-9:9,10+i/2*7);
            }
            case GATEHOUSE->{
                rally=point(0,16);marks.winch(rally);
                marks.flag(point(-4,16),Blocks.ORANGE_WOOL);
                marks.flag(point(4,16),Blocks.ORANGE_WOOL);
            }
            case FORD->{
                rally=point(ferry!=null&&plan.x()<ferry.x?-2:2,6);
                marks.flag(rally,Blocks.PURPLE_WOOL);
                for(int i:new int[]{-1,1})marks.block(point(4*i,6),Blocks.BARREL,.95,.95,.95);
            }
            case HUNT->{
                hunt=new FieldHunt(battle,hero,c,ground,marks,plan,entry);
                hunt.start();
                return;
            }
        }
        // The bell is a warning before the attackers arrive.
        deployTo(type==BELL?0:type==FORD?(number+3)/4:type==GATEHOUSE?(number+1)/2:number);
        refresh(0);
    }
    private void deployTo(int count){
        while(spawned<count){
            int i=spawned++;
            int role=switch(type){
                case BELL,RESCUE,WATER->0;
                case FORD,GATEHOUSE,TIMBER->i%5==4?2:1;
                default->i%5==4?2:i%4==1?1:0;
            };
            Soldier foe=battle.deployOpponent(mission.role(c,i,role),i,number);
            if(type==TIMBER&&i==0&&progress>0){
                foe.setCustomName(Component.literal("§6泼油者"));foe.setCustomNameVisible(true);
            }
            if(type==WATER){
                Vec3 start=patrol[i*2+(i&1)];
                foe.moveTo(start.x,start.y,start.z,plan.yaw(),0);
                foe.station=start;
            }
        }
    }
    /** At a village with only six roofs, two families can share an entrance.
     * Survey the street side of the actual door. Never spawn through a wall. */
    private void houses(){
        Realm.Place location=Realm.PLACES[site];
        Realm.Quarters quarter=Realm.quarters(ground.atlas,site);
        List<Realm.Home> lots=new ArrayList<>();
        for(int side:new int[]{-1,1})lots.addAll(Realm.homes(ground.atlas,location,quarter,side));
        int count=type==BELL?10:12;
        if(type==RESCUE){
            rally=point(0,-17);
            marks.flag(rally,Blocks.LIGHT_BLUE_WOOL);
        }
        for(int round=0;round<3&&goals.size()<count;round++)for(Realm.Home h:lots){
            if(goals.size()==count)break;
            int offset=round==0?0:round==1?2:-2;
            int x=location.bx()+h.doorX()+(h.turned()?offset:-h.depth()*2);
            int z=location.bz()+h.doorZ()+(h.turned()?-h.depth()*2:offset);
            Vec3 p=ground.nearest(x,z,3,false);
            if(p==null||goals.stream().anyMatch(other->other.distanceToSqr(p)<1.3))continue;
            goals.add(p);
        }
        while(goals.size()<count){
            int i=goals.size();goals.add(point(i%2==0?-4:4,4+i/2*3));
        }
        for(int i=0;i<count;i++){
            Vec3 p=goals.get(i);
            secured[i]=i<progress;
            if(type==BELL){
                marks.block(p,secured[i]?Blocks.LANTERN:Blocks.BARREL,.63,.65,.63);
                continue;
            }
            if(secured[i]){residents.add(null);continue;}
            Soldier s=BlockCrown.SOLDIER.get().create(level);
            s.uniform(0,c.sites.get(site).faction,false);s.friendly(true);s.occupation(1);
            s.visage(Visage.local(c.seed,site,1,i+1,false));
            s.setInvulnerable(true);s.setPersistenceRequired();
            s.setCustomName(Component.literal("§6驿民"));s.setCustomNameVisible(true);
            s.moveTo(p.x,p.y,p.z,plan.yaw(),0);s.motion(Motion.SHELTER);
            level.addFreshEntity(s);residents.add(s);
        }
    }
    private boolean reachable(Vec3 at,double radius){
        if(hero.distanceToSqr(at)>radius*radius)return false;
        return level.clip(new ClipContext(hero.getEyePosition(),at.add(0,1,0),ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE,hero)).getType()==HitResult.Type.MISS;
    }
    private int nearest(boolean canUse){
        int best=-1;
        double distance=Double.POSITIVE_INFINITY;
        for(int i=0;i<goals.size();i++){
            if(secured[i]||following[i])continue;
            Vec3 target=type==RESCUE?residents.get(i).position():goals.get(i);
            double d=hero.distanceToSqr(target);
            if(d<distance&&(!canUse||reachable(target,3.8))){distance=d;best=i;}
        }
        return best;
    }
    private void escape(int now){
        for(int i=0;i<residents.size();i++){
            if(secured[i])continue;
            Soldier civilian=residents.get(i);
            if(!following[i]){
                if((now+i)%55==0)civilian.motion(Motion.SHELTER);
                continue;
            }
            if(civilian.distanceToSqr(rally)<25){
                secured[i]=true;progress++;companions--;civilian.discard();
                sound(SoundEvents.EXPERIENCE_ORB_PICKUP,1.35f);
            }else if((now+i)%13==0){
                Vec3 to=hero.distanceToSqr(rally)<81?rally:hero.position();
                if(civilian.distanceToSqr(to)<3)civilian.getNavigation().stop();
                else if(!civilian.getNavigation().moveTo(to.x,to.y,to.z,1.33)){
                    // A door corner may make a direct pursuit path too long.
                    if(civilian.distanceToSqr(rally)<625)civilian.getNavigation().moveTo(rally.x,rally.y,rally.z,1.28);
                }
            }
        }
    }
    private void sound(SoundEvent sound,float pitch){
        hero.playSound(sound,.74f,pitch);
    }
    private boolean threatened(Vec3 p,double r){
        for(Soldier s:men)if(!s.friendly()&&s.isAlive()&&s.distanceToSqr(p)<r*r)return true;
        return false;
    }
    boolean knock(BlockPos target,int tick){
        if(type!=BELL||hero.distanceToSqr(Vec3.atCenterOf(target))>25)return false;
        int i=nearest(true);
        return i>=0&&Vec3.atCenterOf(target).distanceToSqr(goals.get(i))<14&&use(tick);
    }
    boolean use(int tick){
        if(naval!=null)return naval.press();
        if(story!=null)return story.press();
        if(type!=BELL&&type!=TIMBER&&type!=RESCUE&&type!=GATEHOUSE&&type!=WATER)return false;
        if(finished||tick-lastUse<7)return true;
        lastUse=tick;
        switch(type){
            case BELL,TIMBER->{
                int i=nearest(true);
                if(i<0||type==TIMBER&&threatened(goals.get(i),3.5))break;
                secured[i]=true;progress++;
                Vec3 p=goals.get(i);
                if(type==BELL)marks.block(p.add(0,.65,0),Blocks.LANTERN,.86,.86,.86);
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER,p.x,p.y+1.2,p.z,6,.2,.32,.2,.015);
                sound(type==TIMBER?SoundEvents.FIRE_EXTINGUISH:SoundEvents.WOODEN_DOOR_OPEN,1.08f);
            }
            case RESCUE->{
                for(int i=0;i<residents.size();i++){
                    Soldier s=residents.get(i);
                    if(!secured[i]&&!following[i]&&reachable(s.position(),4.6)){
                        following[i]=true;companions++;s.motion(Motion.WAVE);
                        s.setCustomNameVisible(false);
                        sound(SoundEvents.ARMOR_EQUIP_LEATHER,1.25f);
                    }
                }
            }
            case WATER->{
                if(!carrying&&attempts<3&&reachable(goals.get(0),3.8)){
                    carrying=true;attempts++;
                    sound(SoundEvents.BUCKET_FILL,1);
                }else if(carrying&&reachable(goals.get(1),3.8)){
                    carrying=false;progress++;
                    sound(SoundEvents.BUCKET_EMPTY,1);
                }else if(carrying&&alert){
                    carrying=alert=false;tracking=0;hiding=tick+160;
                    for(Soldier s:men)if(s.isAlive()){s.marked=null;s.impactAt=-1;s.getNavigation().stop();}
                    sound(SoundEvents.SPLASH_POTION_BREAK,.85f);
                }
            }
            case GATEHOUSE->{
                if(hold>=1800&&reachable(rally,3.8)&&!threatened(rally,4.5)){
                    turned=true;progress=1;
                    sound(SoundEvents.CHAIN_PLACE,.77f);
                }
            }
        }
        refresh(tick);
        return true;
    }
    /** The ordinary combat AI takes over as soon as an observer raises the
     * alarm. A second observer in the same tick never doubles exposure. */
    boolean guide(Soldier s,int tick){
        if(naval!=null)return naval.guide(s,tick);
        if(story!=null)return story.scene.guide(s);
        if(s.friendly())return false;
        if(type==HUNT)return hunt.waiting(s,tick);
        if(type==RESCUE)return tick<200&&s.distanceToSqr(hero)>81;
        if(type!=WATER||alert)return false;
        if(tick>=hiding&&s.distanceToSqr(hero)<=(hero.isShiftKeyDown()?144:576)&&s.hasLineOfSight(hero))
            seenAt=tick;
        Vec3 to=patrol[s.file*2+((tick/106+s.file+1)&1)];
        if((tick+5*s.file)%19==1)s.getNavigation().moveTo(to.x,to.y,to.z,.87);
        s.getLookControl().setLookAt(to.x,to.y+1,to.z);
        return true;
    }
    boolean navalResolved(){return naval!=null&&naval.resolved();}
    boolean navalAftermath(){return naval.aftermath();}
    boolean tick(int now,int enemies){
        if(finished||!mission.active()||mission.serial!=serial)return true;
        if(naval!=null){
            naval.step(enemies);
            if(naval.resolved()){finished=true;outcome=naval.outcome();}
            return false;
        }
        if(story!=null){
            outcome=story.tick(enemies);
            finished=outcome!=ChapterScene.RUNNING;
            return finished;
        }
        switch(type){
            case TIMBER->{if(progress>=3)return complete();}
            case BELL->{if(progress>=7)return complete();}
            case RESCUE->{
                escape(now);
                if(progress>=8)return complete();
            }
            case WATER->{
                if(!alert){
                    tracking=seenAt==now?tracking+1:0;
                    if(tracking>=60){
                        exposed=alert=true;
                        sound(SoundEvents.BELL_BLOCK,1.3f);
                    }
                }
                if(progress>=2||!carrying&&attempts>=3)return complete();
            }
            case FORD->{
                // Commit the same forecast force in four waves.
                if(now%1500==0&&now<limit)deployTo(((1+now/1500)*number+3)/4);
                if(hero.distanceToSqr(rally)<=64)away=0;
                else if(++away>=160)return complete();
                if(now>=limit){progress=1;return complete();}
            }
            case GATEHOUSE->{
                if(turned)return complete();
                if(now==700)deployTo((3*number+3)/4);
                if(now==1300)deployTo(number);
                contested=threatened(rally,4.5);
                if(!contested&&hero.distanceToSqr(rally)<=25)hold=Math.min(1800,hold+1);
                else if(hero.distanceToSqr(rally)>49)hold=Math.max(0,hold-1);
            }
            case HUNT->{
                boolean done=hunt.tick(now);
                progress=hunt.wins();
                if(done)return complete();
                return false;
            }
            default->{
                if(enemies==0){progress=1;return complete();}
            }
        }
        if(now>=limit)return complete();
        if(now%5==0)refresh(now);
        return false;
    }
    private boolean complete(){
        finished=true;outcome=mission.result(progress);
        return true;
    }
    private void refresh(int now){
        focus=null;
        double height=2;
        switch(type){
            case TIMBER,BELL,RESCUE->{
                int i=nearest(true);
                if(i<0)i=nearest(false);
                if(type==RESCUE&&companions>0&&(i<0||progress+companions>=8||
                    hero.distanceToSqr(goals.get(i))>100)){
                    focus=rally;label="蓝旗撤离点";height=4.2;
                }else if(i>=0){
                    focus=type==RESCUE?residents.get(i).position():goals.get(i);
                    label=type==TIMBER?"油堆":type==BELL?"未醒人家":"驿民";
                    contested=type==TIMBER&&threatened(focus,3.5);
                    if(type==RESCUE)height=2.64;
                }
                if(type==TIMBER&&now%10==0)for(int j=0;j<goals.size();j++)if(!secured[j]){
                    Vec3 p=goals.get(j);
                    level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,p.x,p.y+1.45,p.z,1,.08,.05,.08,.015);
                }
            }
            case WATER->{focus=goals.get(carrying?1:0);label=carrying?"送水处":"取水处";}
            case FORD->{focus=rally;label="渡口旗";height=4.2;}
            case GATEHOUSE->{focus=rally;label="闸室绞盘";height=3.34;}
            default->{return;}
        }
        marks.guide(focus==null?null:focus.add(0,height,0),label,now);
    }
    int left(int now){
        if(naval!=null)return naval.left();
        if(story!=null)return story.scene.ch.code==ChapterBattle.TIDE?-1:story.scene.ch.code==ChapterBattle.TRACK?-2:Math.max(0,(story.scene.limit-now+19)/20);
        if(hunt!=null)return hunt.left(now);
        return Math.max(0,(limit-now+19)/20);
    }
    int gauge(int now){
        if(naval!=null)return naval.gauge();
        if(story!=null)return story.gauge();
        return switch(type){
            case TIMBER->progress*100/3;
            case RESCUE->Math.min(100,progress*100/8);
            case BELL->progress*100/7;
            case WATER->tracking>0?tracking*100/60:progress*50;
            case GATEHOUSE->hold/18;
            case FORD->Math.min(100,now/60);
            case HUNT->hunt.gauge();
            default->-1;
        };
    }
    private static final String[] SIDES={"前","右前","右","右后","后","左后","左","左前"};
    static String bearing(ServerPlayer actor,Vec3 goal){
        if(goal==null)return "";
        double x=goal.x-actor.getX(),z=goal.z-actor.getZ();
        int distance=(int)Math.ceil(Math.hypot(x,z));
        if(distance<=2)return "";
        int sector=(int)Math.round((Math.toDegrees(Math.atan2(-x,z))-actor.getYRot())/45.0);
        return "，"+SIDES[Math.floorMod(sector,8)]+" "+distance+" 格";
    }
    String hint(int now){
        if(naval!=null)return naval.hint();
        if(story!=null)return story.hint();
        String toward=bearing(hero,focus);
        return switch(type){
            case TIMBER->(contested?"先击退守兵":"按 R 控制油堆")+"，已控制 "+progress+"/3 堆"+toward;
            case BELL->"按 R 敲门，已唤醒 "+progress +"/7 户"+toward;
            case RESCUE->(focus==rally?"护送至蓝旗": "按 R 招呼驿民")+"，已救 "+progress+"/8 人，随行 "+companions+" 人"+toward;
            case WATER->{
                String order=carrying?"按 R 送水":"按 R 取水";
                if(alert&&carrying&&!reachable(goals.get(1),3.8))order="已被发现，按 R 弃水";
                else if(!alert&&tracking>0)order="将在 "+((60-tracking+19)/20)+" 秒后暴露，"+order;
                else if(!alert)order="潜行，"+order;
                yield order+"，已送 "+progress+"/2 批"+toward;
            }
            case FORD->(away>0?"返回渡口旗，剩 "+((160-away+19)/20)+" 秒":"坚守渡口旗 8 格内")+toward;
            case GATEHOUSE->(contested?"清除闸旁守兵":hold>=1800?"R 转动绞盘":"驻守闸室已达 "+(hold/20)+"/90 秒")+toward;
            case HUNT->hunt.hint(now);
            default->mission.goal();
        };
    }
    void settle(boolean down,boolean withdrawal,int[] losses,int cohortDown,int auxiliaries,int[] opponents){
        if(settled||!mission.active()||mission.serial!=serial)return;
        settled=true;
        if(naval!=null){
            progress=naval.hull();exposed=naval.boarded();
            naval.account(serial);
            // There are no borrowed troops aboard. This counter carries the
            // remaining health of the protected transport, not a troop count.
            auxiliaries=naval.merchant();
        }
        if(story!=null){story.finish(down);progress=story.scene.progress;}
        int result=down?INJURY:navalResolved()?outcome:withdrawal?WITHDRAW:finished?outcome:FAILURE;
        mission.settle(c,result,progress,exposed,losses,cohortDown,auxiliaries,opponents,
            naval==null?null:naval.stranded());
    }
    void cleanup(){
        if(naval!=null)naval.cleanup();
        if(story!=null)story.cleanup();
        if(hunt!=null)hunt.cleanup();
        for(Soldier civilian:residents)if(civilian!=null)civilian.discard();
        marks.clear();
    }
}
