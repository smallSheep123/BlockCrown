package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Roster;
import cn.blockcrown.sim.Terrain;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.member;

/** The same defeat goes through Army, Roll, Roster and the opponent exactly
 * once. Strike with real mob damage so no player kills can mask omitted losses. */
final class SurveyAttrition {
    private static Trial current;
    private static int stage,age;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final class Trial {
        final String world=Survey.scratch;
        final int round;
        final boolean field,contact,relief;
        volatile String error;
        volatile boolean ready,engaged,back;
        Campaign.Party foe;
        Battle battle;
        FieldGround ground;
        int slot,wall,size,total,blue,fallen,posted;
        ListTag bag;
        int[] watch;
        Trial(int index){
            round=index;field=index==0;contact=index!=1;relief=index==3;
        }
        void scratch(ServerPlayer p){
            check("attrition".equals(System.getProperty("blockcrown.survey"))&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"scratch world only");
        }
        void deploy(ServerPlayer p){
            scratch(p);
            var c=CampaignData.get(p).state;
            check(c.seed==143748&&c.battles==round&&c.encounter<0,"fresh campaign");
            slot=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
            c.paused=true;c.renown=80;c.morale=87;c.career.wounds=0;
            if(field){
                c.troops=new int[]{3,7,3,0};
                c.setFoot(7025,5236,false);
                foe=Dominion.lord(c,4);
                foe.count=10;foe.camp=-1;foe.x=c.x;foe.y=c.y+26./Terrain.SCALE;
                c.encounter=c.parties.indexOf(foe);
                check(c.here<0&&c.defence()<0,"ordinary field");
            }else if(relief){
                var place=Realm.PLACES[0];
                c.setFoot(place.bx(),place.bz(),false);
                var village=c.sites.get(0);
                check(!village.town&&c.here==0,"village return");
                c.career.realm=0;c.career.rank=6;c.gear.color=0;village.lord=Dominion.HOLDER;
                c.command("garrison",1,1);
                var man=c.roster.postedSlot(c,0,1,0);
                check(man!=null,"missing posted watchman");
                wall=village.wall;watch=village.watch.clone();
                foe=Dominion.lord(c,4);
                foe.count=12;foe.camp=0;foe.x=c.x;foe.y=c.y;
                c.command("relieve",0,0);
                check(c.defence()==0&&c.opposition()==12,"missing relief "+c.message);
            }else{
                var place=Realm.PLACES[0];
                c.setFoot(place.bx(),place.bz(),false);
                var village=c.sites.get(0);
                check(!village.town&&c.here==0,"unwalled village");
                if(!contact)village.watch=new int[]{4,3,2,0};
                check(Arrays.equals(village.watch,new int[]{4,3,2,0}),"prior raid was not contact-free");
                wall=village.wall;watch=village.watch.clone();
                c.command("invest",0,0);c.command("storm",0,0);
                check(c.encounter>=0,"failed to storm "+c.message);
                foe=c.parties.get(c.encounter);
                check(foe.kind==Dominion.GATE&&foe.origin==0&&foe.count==9,"missing village guard");
            }
            total=c.count();size=foe.count;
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
            check(battle!=null&&p.level().dimension()==Battle.DIM&&member(battle,"siege")==null,"wrong battlefield");
            ground=(FieldGround)member(battle,"ground");
            var men=(List<Soldier>)member(battle,"men");
            check(men.size()==total+size+(relief?Arrays.stream(watch).sum():0),"incorrect field count");
            for(var man:men){
                check(man.isAlive(),"casualty before contact");
                if(man.watchman)check(!field&&man.friendly()==relief,"wrong watch allegiance");
                if(!field&&!relief&&!man.friendly())check(man.watchman,"enemy not on watch");
                man.setNoAi(true);man.getNavigation().stop();man.stopUsingItem();
                if(man.getVehicle() instanceof Horse mount){mount.getNavigation().stop();mount.setNoAi(true);}
                battle.disengage(man);
            }
            if(contact){
                var us=men.stream().filter(s->s.friendly()&&!s.watchman&&s.role==1&&s.comrade()<0&&s.rosterId>0).toList();
                var them=men.stream().filter(s->!s.friendly()&&s.role==1).toList();
                var archer=men.stream().filter(s->!s.friendly()&&s.role==2).findFirst().orElseThrow();
                var striker=us.get(0);var victim=us.get(1);
                blue=striker.rosterId;fallen=victim.rosterId;
                hit(striker,them.get(0));hit(striker,archer);hit(them.get(1),victim);
                check(striker.victories==2&&men.stream().filter(s->!s.isAlive()).count()==3,"NPC strike confirmation");
                if(relief){
                    var guard=men.stream().filter(s->s.watchman&&s.rosterId>0).findFirst().orElseThrow();
                    check(guard.role==1&&battle.commands(guard),"posted soldier not under command");
                    posted=guard.rosterId;
                    hit(them.get(1),guard);watch[1]--;
                }else if(!field){watch[1]--;watch[2]--;}
            }
            trace("ATTRITION_CONTACT round="+round+" watch="+!field+" men="+men.size()+" ally="+blue+" down="+fallen);
            engaged=true;
        }
        void finish(ServerPlayer p){
            scratch(p);
            var c=CampaignData.get(p).state;
            check(SurveyEngines.field(p)==null&&c.battles==round+1&&c.encounter<0&&c.victories==0,"wrong settlement");
            var r=c.fieldRecord;
            check(r.present()&&r.valid()&&r.personal()&&r.number()==c.battles&&r.opponents()==size&&r.kills()==0&&
                    !r.won()&&r.title().equals("撤军"),"wrong receipt");
            check(r.dead()+r.wounded()+r.captured()==(contact?1:0)&&c.count()==total-(contact?1:0),"wrong local casualties");
            if(contact){
                check(r.roll().stream().anyMatch(row->row.id()==blue&&row.kills()==2),"allied kills");
                check(r.roll().stream().anyMatch(row->row.id()==fallen&&row.status()!=Roster.READY&&
                    row.status()==c.roster.get(c,fallen).status),"wrong local soldier");
            }
            int treasury=c.gold;
            battle.settle(); // stale callback after decommission must be a no-op
            check(c.battles==round+1&&c.gold==treasury,"second debit");
            var site=c.sites.get(0);
            if(field)check(foe.count==size-2,"field survivors "+foe.count);
            else if(relief){
                check(foe.count==size-2&&foe.camp==0&&site.faction==0&&site.wall==wall&&
                    Arrays.equals(site.watch,watch)&&c.here!=0,"village relief balance");
                check(c.roster.get(c,posted).status==Roster.DEAD&&r.summary().contains("守军阵亡 1 人")&&
                    r.roll().stream().noneMatch(row->row.id()==posted),"watch billed to company");
            }
            else check(foe.count==0&&c.domain.siege<0&&site.wall==wall&&Arrays.equals(site.watch,watch),
                "village survivors "+Arrays.toString(site.watch));
            check(bag.equals(p.getInventory().save(new ListTag()))&&slot==p.getInventory().selected,"inventory");
            for(var entity:ground.level.getAllEntities())check(entity.isRemoved()||
                !(entity instanceof Soldier||entity.getTags().contains(Battle.MOUNT)),"orphan actor");
            trace("ATTRITION_RECEIPT round="+round+" enemies="+size+" survivors="+(field||relief?foe.count:site.guards())+
                " own="+total+" ready="+c.count()+" playerKills="+r.kills()+" role="+Arrays.toString(site.watch));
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
        if(r.error!=null){trace("ATTRITION_ERROR round="+r.round+" "+r.error);trace("ATTRITION_END errors=1");mc.stop();return;}
        try{
            switch(stage){
                case 0->{if(age>=16&&mc.screen instanceof CampaignScreen){drive(mc,r,r::deploy);next();}}
                case 1->{if(age>=18&&r.ready){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){drive(mc,r,r::engage);next();}}
                case 3->{if(r.engaged&&age>=6){Net.send("open",0,0);next();}}
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back){
                    if(r.round<3){current=new Trial(r.round+1);stage=age=0;return;}
                    trace("ATTRITION_END field=true watch=true relief=true contactFree=true repeat=true roster=true inventory=true errors=0");
                    current=null;Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.error=e.toString();}
    }
}
