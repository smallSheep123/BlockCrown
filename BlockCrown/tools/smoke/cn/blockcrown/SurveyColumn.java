package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.ColumnStage;
import cn.blockcrown.sim.Dominion;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import java.util.List;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.member;

/** Two real armies enter the town scene, with two different captains.
 * Force asymmetrical losses so any proportional settlement is detectable. */
final class SurveyColumn {
    private static Trial current;
    private static int stage,age;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final class Trial {
        final String world=Survey.scratch;
        final int round;
        final boolean defend;
        volatile String error;
        volatile boolean ready,engaged,back;
        Campaign.Party lead,wing;
        Battle battle;
        FieldGround ground;
        int slot,size,total,menDeployed;
        ListTag bag;
        Trial(int index){round=index;defend=index==1;}
        void scratch(ServerPlayer p){
            check("column".equals(System.getProperty("blockcrown.survey"))&&world!=null&&world.startsWith("Survey")&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"scratch world only");
        }
        void deploy(ServerPlayer p){
            scratch(p);
            slot=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
            var c=CampaignData.get(p).state;c.paused=true;
            ColumnStage.prepare(c,defend);
            lead=Dominion.lord(c,defend?ColumnStage.OTHER:ColumnStage.MAIN);
            wing=Dominion.lord(c,defend?ColumnStage.MAIN:ColumnStage.OTHER);
            total=c.count();size=c.opposition();
            menDeployed=total+(defend?42:24)+c.sites.get(ColumnStage.CITY).guards();
            Net.sendView(p,c,0);ready=true;
        }
        private void hit(Soldier from,Soldier target){
            var near=ground.required(target.getBlockX()+1,target.getBlockZ());
            battle.reposition(from,near,90);
            check(from.distanceToSqr(target)<9&&from.isAlive()&&target.isAlive(),"missing melee contact");
            target.stopUsingItem();
            check(target.hurt(from.damageSources().mobAttack(from),160f)&&!target.isAlive(),"missing lethal hit");
        }
        @SuppressWarnings("unchecked")
        void engage(ServerPlayer p){
            if(engaged)return;
            battle=SurveyEngines.field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM&&member(battle,"siege")!=null,"expected a walled seat");
            ground=(FieldGround)member(battle,"ground");
            var all=(List<Soldier>)member(battle,"men");
            check(all.size()==menDeployed,"incorrect field count "+all.size()+"/"+menDeployed);
            for(var man:all){
                check(man.isAlive(),"casualty before contact");
                man.setNoAi(true);man.getNavigation().stop();man.stopUsingItem();
                if(man.getVehicle() instanceof Horse mount){mount.getNavigation().stop();mount.setNoAi(true);}
                battle.disengage(man);
            }
            var column=all.stream().filter(s->defend?!s.friendly():s.auxiliary).toList();
            int start=defend?0:total,split=start+(defend?lead.count:16);
            check(column.size()==(defend?42:24),"missing troops");
            check(column.stream().filter(Soldier::captain).count()==2,"missing captains");
            for(var m:column)if(m.captain())
                check((m.file==start&&m.face()==8+lead.hero)||(m.file==split&&m.face()==8+wing.hero),"wrong officer "+m.face()+" file "+m.file);
            var guard=all.stream().filter(s->s.watchman&&s.friendly()==defend).findFirst().orElseThrow();
            var right=column.stream().filter(s->s.file>split&&!s.captain()&&s.role!=3).toList();
            for(int i=0;i<3;i++)hit(guard,right.get(i));
            check(all.stream().filter(s->!s.isAlive()).count()==3,"incorrect casualties");
            trace("COLUMN_FIELD round="+round+" total="+all.size()+" assault="+column.size()+" captains="+lead.hero+","+wing.hero+
                " split="+split+" fallen="+guard.victories);
            engaged=true;
        }
        void finish(ServerPlayer p){
            scratch(p);
            var c=CampaignData.get(p).state;
            check(SurveyEngines.field(p)==null&&c.battles==round+1&&c.encounter<0&&c.victories==0,"bad settlement");
            var r=c.fieldRecord;
            check(r.present()&&r.valid()&&r.personal()&&r.number()==c.battles&&r.opponents()==size&&
                !r.won()&&r.title().equals("撤军"),"receipt");
            check(r.dead()+r.wounded()+r.captured()==0&&c.count()==total,"own squad debited");
            int cash=c.gold;
            battle.settle();
            check(c.battles==round+1&&c.gold==cash,"stale settlement");
            check(lead.count==(defend?19:23)&&wing.count==(defend?20:16),"wing losses "+lead.count+" / "+wing.count);
            if(defend)check(lead.camp==ColumnStage.CITY&&wing.destination==ColumnStage.CITY&&r.enemy().contains(wing.name),"relief receipt");
            else check(c.domain.siege<0&&lead.camp<0&&wing.camp<0&&r.summary().contains("友军阵亡 3 人"),"attached receipt "+r.summary());
            check(bag.equals(p.getInventory().save(new ListTag()))&&slot==p.getInventory().selected,"inventory");
            for(var entity:ground.level.getAllEntities())check(entity.isRemoved()||
                !(entity instanceof Soldier||entity.getTags().contains(Battle.MOUNT)),"orphan actor");
            trace("COLUMN_RECEIPT round="+round+" enemies="+size+" first="+lead.count+" second="+wing.count+" own="+total);
            back=true;
        }
    }
    private static void drive(Minecraft mc,Trial r,Consumer<ServerPlayer> step){
        SurveyTowns.drive(mc,p->{try{step.accept(p);}catch(RuntimeException|AssertionError e){r.error=e.toString();}});
    }
    private static void next(){age=0;stage++;}
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){current=new Trial(0);stage=age=0;}
        Trial r=current;
        if(++age>320)r.error="stage "+stage;
        if(r.error!=null){trace("COLUMN_ERROR round="+r.round+" "+r.error);trace("COLUMN_END errors=1");mc.stop();return;}
        try{
            switch(stage){
                case 0->{if(age>=16&&mc.screen instanceof CampaignScreen){drive(mc,r,r::deploy);next();}}
                case 1->{if(r.ready&&age==22)capture(r.defend?"column-defend":"column-marshal");
                    if(age>=30&&r.ready){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){drive(mc,r,r::engage);next();}}
                case 3->{if(r.engaged&&age>=6){Net.send("open",0,0);next();}}
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back){
                    if(r.round<1){current=new Trial(r.round+1);stage=age=0;return;}
                    trace("COLUMN_END attached=true relief=true captains=2 repeat=true inventory=true errors=0");
                    current=null;Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.error=e.toString();}
    }
}
