package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.level.storage.LevelResource;

import java.util.HashMap;
import java.util.Map;
import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;

/** Six purchases, an injury and a recovery are reloaded before the real
 * deployment. All mutations are restricted to one fresh Survey world. */
final class SurveySpecialists {
    private enum Stage { COMPANY, WOUND, RECOVER, FIELD, RESTORE }
    private static CompoundTag opening;
    private static ListTag inventory;
    private static Campaign prior;
    private static volatile String failure;
    private static volatile int loads,field,commanders;
    private static int receipts,phase,age,since;
    private static final int FIRST=4;
    private static void prepare(Campaign c,Stage scene){
        switch(scene){
            case COMPANY->{
                c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
                c.troops=new int[]{3,2,2,2};c.gold=500;c.xp=200;c.cargo[0]=40;
                c.company.contracts=15;c.company.issued=6;
                c.gear.color=2;c.gear.worn=new int[]{3,3,2,2,0};c.renown=60;c.morale=86;
                // Only participants are credited by the live roll. The first
                // infantry veteran is one engagement away from the next tier.
                for(int round=1;round<=10;round++){
                    int[] active=round<=3?new int[]{4,5,6,7,8,9}:round<10?new int[]{4,7,9}:new int[]{7,9};
                    c.roster.field(active,new int[0],null);
                    c.roll.operationLoss(c,true,new int[4],0);c.battles++;
                }
                check(c.count()==9&&c.roster.get(c,4).fights==9,"roster did not advance");
                for(int i=0;i<6;i++)check(c.roster.get(c,4+i).role==1+i/2,"unexpected roster order");
            }
            case WOUND->{
                check(c.gold==500-6*Discipline.SILVER&&c.xp==200-6*Discipline.XP,"incorrect purchase sum");
                c.command("lineup",4,c.lineup.ticket(Lineup.FOOT,Lineup.WALL));
                c.command("lineup",6,c.lineup.ticket(Lineup.BOW,Lineup.LOOSE));
                c.command("lineup",8,c.lineup.ticket(Lineup.HORSE,Lineup.HOLD));
                c.roster.field(new int[]{4},new int[]{4},null);
                c.roll.operationLoss(c,true,new int[]{0,1,0,0},0);c.battles++;
                var injured=c.roster.get(c,4);
                check(injured.status==Roster.WOUNDED&&Discipline.code(injured)==0&&
                    Discipline.stored(injured)==7&&c.lineup.leading(c,1).id==5,"injured command or tier");
            }
            case RECOVER->{
                c.command("treat",0,0);
                check(c.lineup.leading(c,1).id==4&&Discipline.code(c.roster.get(c,4))==7,"captain did not return");
            }
            case FIELD->{
                c.setFoot(7025,5236,false);
                var foe=Dominion.lord(c,3);
                foe.count=19;foe.x=c.x;foe.y=c.y+26./Terrain.SCALE;foe.camp=-1;
                c.encounter=c.parties.indexOf(foe);
                check(c.here<0&&c.defence()<0&&c.count()==9&&c.career.support(c)==0,"no field");
            }
            case RESTORE->{}
        }
    }
    private static void server(ServerPlayer p,Stage scene){
        try{
            var server=p.getServer();
            check(server!=null&&"specialists".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a disposable survey world");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.paused&&data.state.seed==143748L&&data.state.encounter<0&&
                !data.state.mission.active(),"unexpected campaign");
            if(scene==Stage.COMPANY){
                check(data.state.battles==0,"expected fresh world");opening=data.save(new CompoundTag());
                inventory=p.getInventory().save(new ListTag());
            }else if(scene==Stage.RESTORE){
                check(data.state.battles==12&&inventory.equals(p.getInventory().save(new ListTag())),"field did not settle");
            }
            var copy=CampaignData.load(scene==Stage.RESTORE?opening.copy():data.save(new CompoundTag()));
            prepare(copy.state,scene);
            var saved=CampaignData.load(copy.save(new CompoundTag()));
            check(Net.JSON.toJson(copy.state.roster).equals(Net.JSON.toJson(saved.state.roster))&&
                saved.state.roster.valid(saved.state),"lost specialty on save");
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),saved);
            check(CampaignData.get(p)==saved,"cannot install");
            saved.setDirty();loads++;Net.sendView(p,saved.state,0);
        }catch(AssertionError|RuntimeException e){failure=e.toString();}
    }
    private static void stage(Stage scene){
        act(scene.name(),v->{prior=v.c;SurveyTowns.drive(v.mc,p->server(p,scene));});
        waitFor("view "+scene,v->{check(failure==null,failure);return prior!=v.c;});
    }
    private static void roll(int id){
        act("open soldier "+id,v->v.map.showPage(Net.SOLDIER_PAGE+id));
    }
    private static void dossier(int id){
        roll(id);
        act("service",v->{
            check(tab(v.map,"ARMY")&&number(read(v.map,"army"),"selected")==id,"wrong soldier");
            v.click(v.find("个人兵历")==null?"兵历":"个人兵历");
        });
        act("specialty",v->v.click("兵种专修"));
    }
    private static void learn(int id,String picture){
        int r=1+(id-FIRST)/2,pick=1+(id-FIRST)%2;
        int base=Discipline.sample(r,pick,false),elite=Discipline.sample(r,pick,true);
        dossier(id);
        act("preview "+id,v->v.click(Discipline.name(base)));
        act("one choice only",v->{
            var m=v.c.roster.get(v.c,id);
            var actor=(Soldier)read("ConversationActor","current");
            check(actor!=null&&actor.getId()==-16400&&actor.visage()==m.visage(v.c)&&
                actor.equipped()==m.issued(v.c)&&actor.unitClass()==r&&
                actor.serviceMarks()==TroopKit.grade(m.fights),"wrong portrait or unsigned school");
            v.require("参战满 3 场，"+Discipline.effect(base));v.require("参战满 10 场，"+Discipline.effect(elite));
            v.require("专修 "+Discipline.SILVER+" 银、"+Discipline.XP+" 点部队经验");
            check(m.study()==0,"preview applied");v.click("核对专修");
        });
        if(id==4){
            act("undo review",v->{v.require("确认专修");v.click("返回修改");});
            act("clear review",v->{check(v.c.roster.get(v.c,4).study()==0,"cancel spent skill");v.click("核对专修");});
        }
        act("sign "+id,v->{
            prior=v.c;check(prior.roster.get(prior,id).study()==0,"signed before confirmation");
            photo(picture);var box=v.button("确认专修");box.hit(v.map);box.hit(v.map);
        });
        waitFor("ack "+id,v->{
            if(prior==v.c)return false;
            var m=v.c.roster.get(v.c,id);
            check(m.study()==pick&&Discipline.code(m)==(m.fights>=10?elite:base)&&v.c.gold==prior.gold-Discipline.SILVER&&
                v.c.xp==prior.xp-Discipline.XP&&v.c.wages()==prior.wages(),"wrong cost or rank");
            v.require("已习得");v.click(Discipline.name(Discipline.sample(r,3-pick,false)));receipts++;return true;
        });
        act("locked "+id,v->{
            v.require("暂不可用");v.require("本兵种已选"+Discipline.name(base));
            var actor=(Soldier)read("ConversationActor","current");
            check(actor!=null&&ServiceMarks.school(actor.serviceMarks())==pick,
                "inspection retained old skill or showed unsaved one "+id);
        });
    }
    private static void plan(){
        loads=field=commanders=receipts=phase=age=since=0;opening=null;failure=null;
        size(true,false);stage(Stage.COMPANY);dossier(1);
        act("militia",v->{v.require("先晋升兵种，满 3 战可二选一。");photo("branches-small");});
        learn(4,"guard-small");
        size(true,true);learn(5,"strike-small-serif");
        act("transfer rules",v->v.click("兵种路线"));
        act("change role",v->v.click("射手"));
        act("transfer warning",v->{v.require("清除强袭，随新队领装。");v.click("核对转训");});
        act("keep skill",v->{v.require("确认转训");photo("transfer-small-serif");v.click("返回修改");});
        size(false,false);
        learn(6,"aim");learn(7,"rapid");learn(8,"charge");learn(9,"rider");
        stage(Stage.WOUND);dossier(4);
        act("wound",v->{v.require("已习得");check(read("ConversationActor","current")==null,"active wounded portrait");
            photo("injured");v.click("返回名册");});
        act("delegation",v->v.click("野战布阵"));
        act("relief",v->{
            check(v.ink.stream().anyMatch(i->i.text().contains("养伤")),"no reserve reason");
            var actor=(Soldier)read("ConversationActor","current");
            check(actor!=null&&ServiceMarks.rank(actor.serviceMarks())==ServiceMarks.ACTING,"absent deputy knot");
            photo("reserve");
        });
        stage(Stage.RECOVER);
        act("officer",v->{
            check(v.c.lineup.leading(v.c,1).id==4,"acting officer retained");
            var actor=(Soldier)read("ConversationActor","current");
            check(actor!=null&&ServiceMarks.rank(actor.serviceMarks())==ServiceMarks.APPOINTED&&
                ServiceMarks.grade(actor.serviceMarks())==2,"recovered captain still has deputy insignia");
            photo("captain");
        });
        roll(4);
        act("armour",v->v.click("战法"));
        act("trained stats",v->{v.require("守卫，护甲 +2 点");photo("veteran");v.map.showPage(0);});
        stage(Stage.FIELD);
        act("enter field",v->{check(v.c.encounter>=0,"no encounter");phase=1;Net.send("fight",0,0);});
        waitFor("campaign return",v->{check(failure==null,failure);return v.c.battles==12&&v.c.encounter<0;});
        stage(Stage.RESTORE);
        act("review",v->check(loads==5&&field==6&&commanders==3&&receipts==6&&v.c.battles==0&&
            !v.c.lineup.active(),"incomplete specialist proof"));
    }
    private static void inspect(ServerPlayer p){
        if(field>0||failure!=null||p.level().dimension()!=Battle.DIM)return;
        try{
            var map=CampaignServer.class.getDeclaredField("FIELDS");map.setAccessible(true);
            var battle=(Battle)((Map<?,?>)map.get(null)).get(p.getUUID());
            check(battle!=null&&opening!=null&&loads==4,"no disposable battle");
            var lineup=(FieldLineup)read(battle,"lineup");
            var c=CampaignData.get(p).state;
            var ranks=new HashMap<Integer,Soldier>();
            for(var s:p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(90))){
                if(s.friendly())check(ranks.put(s.rosterId,s)==null,"duplicate friendly role");
                else check(s.drill==0&&lineup.initiative(s)==0,"enemy received specialist orders");
            }
            if(ranks.size()!=9)return;
            int trained=0;
            for(var s:ranks.values()){
                var m=c.roster.get(c,s.rosterId);
                check(m!=null&&m.role==s.role&&s.drill==Discipline.code(m)&&s.experience==m.fights&&
                    s.serviceMarks()==ServiceMarks.design(c,m,m.role),"specialty changed");
                int r=m.role,code=s.drill;
                if(code!=0)trained++;
                check(s.equipped()==m.issued(c)&&s.getAttribute(Attributes.ARMOR).getBaseValue()==
                    TroopKit.armour(r,s.equipped())+Discipline.armour(code)&&
                    s.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue()==TroopKit.footAttack(r)+Discipline.melee(code),
                    "combat values "+m.id);
                if(r==3)check(s.getVehicle() instanceof Horse h&&
                    Math.abs(h.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue()-.328*(1+Discipline.pace(code)*.01))<.00001,
                    "horse benefit "+m.id);
            }
            for(int id=4;id<=8;id+=2){
                var lead=ranks.get(id);var peer=ranks.get(id+1);
                int advance=Discipline.initiative(lead.experience),plain=battle.readyAt(lead);
                check(lineup.initiative(lead)==0&&lineup.initiative(peer)==advance&&
                    battle.readyAt(peer)==plain-advance,"captain delay "+id);
                // Check the live predicate within this server tick. Do not trigger
                // death, loot, a replacement or change the recorded field losses.
                float health=lead.getHealth();
                try{
                    lead.setHealth(0);
                    check(lineup.initiative(peer)==0&&battle.readyAt(peer)==plain,"fallen captain still commanding");
                }finally{lead.setHealth(health);}
                check(lineup.initiative(peer)==advance,"live captain omitted");
                commanders++;
            }
            check(trained==6,"wrong specialist count");
            trace("SPECIALISTS_FIELD trained="+trained+" officers="+commanders+" roll="+ranks.size());
            field=trained;
        }catch(ReflectiveOperationException|AssertionError|RuntimeException e){failure=e.toString();}
    }
    private static void battle(Minecraft mc){
        if(++age>500&&failure==null)failure="field wait "+phase;
        if(failure!=null){
            if(mc.screen instanceof CampaignScreen){phase=0;return;}
            if(age%15==0)Net.send("open",0,0);
            if(age>640){trace("SPECIALISTS_END errors=1 "+failure);Survey.complete(mc);}
            return;
        }
        if(phase==2){
            if(mc.screen instanceof CampaignScreen)phase=0;
            else if(age==since+5&&Survey.live(mc))Net.send("open",0,0);
            return;
        }
        if(!Survey.live(mc))return;
        if(field==0){if((age&1)==0)SurveyTowns.drive(mc,SurveySpecialists::inspect);return;}
        since=age;Net.send("open",0,0);phase=2;
    }
    static void tick(Minecraft mc){
        if(phase!=0){battle(mc);return;}
        run(mc,"specialists",SurveySpecialists::plan,()->"receipts="+receipts+" saves="+loads+
            " specialists="+field+" captains="+commanders);
    }
}
