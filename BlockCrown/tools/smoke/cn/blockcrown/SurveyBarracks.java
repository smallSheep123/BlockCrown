package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.storage.LevelResource;

import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static org.lwjgl.glfw.GLFW.*;

/** Isolated payroll and line changes, followed by a real port-to-port
 * convoy. The normal naval survey keeps its original purse and uniforms. */
final class SurveyBarracks {
    private enum Stage { CREW, REOPEN, WOUND, HEAL, GARRISON, DESERT, SEA, RESTORE }
    private static int phase,age,since,receipts,faces,originalLord;
    private static volatile int loads,onDeck;
    private static volatile String failure;
    private static CompoundTag initial;
    private static ListTag inventory;
    private static Campaign prior;
    private static void individual(Campaign c,int id,int mode){
        var m=c.roster.get(c,id);
        c.command("soldier",id,Barracks.ticket(c,m,mode));
        check(m.fitting()==mode,"unsigned personal kit "+c.message);
    }
    private static void order(Campaign c,int code){
        var q=c.naval.offer(c,code);
        check(q.enabled(),q.block());c.command("naval",q.code(),q.stamp());
    }
    private static void deploy(Campaign c,Stage scene){
        switch(scene){
            case CREW->{
                c.troops=new int[]{4,2,1,0};c.gold=640;c.xp=240;c.cargo[0]=35;
                c.battles=4;
                var one=c.roster.get(c,1);
                one.fights=one.together=4;one.lastBattle=c.day();one.kills=2;
                c.command("issue",0,1);c.command("issue",1,1);c.command("issue",1,0);
                check(c.company.uses(0)&&!c.company.uses(1)&&c.company.owns(1)&&one.issued(c),"kit fixture");
            }
            case WOUND->{
                var m=c.roster.get(c,1);int pay=c.wages();
                int[] casualty={1};
                c.roster.field(casualty,casualty,null);
                c.roll.operationLoss(c,true,new int[]{0,1,0,0},1);
                c.battles++;
                check(m.status==Roster.WOUNDED&&c.wages()==pay&&m.issued(c),"wrong paid rest");
            }
            case HEAL->{
                c.time=(c.roll.cohort.until[0]-1)*240-1;
                c.spendHours(1);c.paused=true;
                var m=c.roster.get(c,1);
                check(m.status==Roster.READY&&m.issued(c)&&m.lastRecovery==c.day(),"wrong recovery");
            }
            case GARRISON->{
                c.troops=new int[]{4,0,0,0};c.xp=10;c.cargo[0]=20;
                c.command("issue",0,1);c.command("issue",0,0);
                originalLord=c.sites.get(c.here).lord;c.sites.get(c.here).lord=Dominion.HOLDER;
                individual(c,4,Barracks.ISSUE);
            }
            case DESERT->{
                c.sites.get(c.here).lord=originalLord;
                individual(c,4,Barracks.ISSUE);c.gold=c.wages()-1;c.morale=25;
                c.time=239;c.spendHours(1);c.paused=true;
                var m=c.roster.get(c,4);
                check(c.gold==0&&c.wages()==3&&m.status==Roster.LEFT&&m.uniformIssued(),"departure snapshot");
            }
            case SEA->{
                var port=Realm.PLACES[30];c.setFoot(port.bx(),port.bz(),true);
                c.gold=360;c.xp=20;
                c.command("issue",0,1);
                individual(c,2,Barracks.PLAIN);
                order(c,Naval.BUY);order(c,Naval.sail(35,Naval.CONVOY));c.speed=4;
                for(int tick=0;tick<8000&&!c.mission.active();tick++)c.tick();
                check(c.mission.type==FieldMission.NAVAL&&c.naval.afloat(),"no sea mission "+c.message);
            }
            default->{}
        }
    }
    private static void server(ServerPlayer p,Stage scene){
        try{
            var server=p.getServer();
            check(server!=null&&"barracks".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a disposable survey world");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.paused&&data.state.seed==143748L&&data.state.encounter<0&&
                !data.state.mission.active(),"unexpected campaign");
            if(initial==null){
                check(data.state.battles==0,"expected fresh world");initial=data.save(new CompoundTag());
                inventory=p.getInventory().save(new ListTag());
            }
            boolean fresh=scene==Stage.CREW||scene==Stage.GARRISON||scene==Stage.SEA||scene==Stage.RESTORE;
            var copy=CampaignData.load(fresh?initial.copy():data.save(new CompoundTag()));
            deploy(copy.state,scene);
            var saved=CampaignData.load(copy.save(new CompoundTag()));
            check(Net.JSON.toJson(copy.state.roster).equals(Net.JSON.toJson(saved.state.roster))&&
                saved.state.roster.valid(saved.state),"lost state on save");
            if(scene==Stage.RESTORE)check(inventory.equals(p.getInventory().save(new ListTag())),"inventory not restored");
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),saved);
            check(CampaignData.get(p)==saved,"missing restored save");
            saved.setDirty();loads++;Net.sendView(p,saved.state,0);
        }catch(AssertionError|RuntimeException t){failure=t.toString();}
    }
    private static void stage(Stage scene){
        act(scene.name(),v->{prior=v.c;SurveyTowns.drive(v.mc,p->server(p,scene));});
        waitFor("view "+scene,v->{check(failure==null,failure);return prior!=v.c;});
    }
    private static void sign(String label){
        act("sign "+label,v->{prior=v.c;var box=v.button(label);box.hit(v.map);box.hit(v.map);});
        waitFor("reply "+label,v->{
            if(prior==v.c)return false;
            check(v.c.roster.valid(v.c),"broken roster "+label);receipts++;return true;
        });
    }
    private static void open(int n){
        act("open soldier "+n,v->v.map.showPage(Net.SOLDIER_PAGE+n));
        act("open dossier",v->{
            check(tab(v.map,"ARMY")&&number(read(v.map,"army"),"selected")==n,"wrong roll");
            v.click(v.find("个人兵历")==null?"兵历":"个人兵历");
        });
    }
    private static Roster.Man actor(View v,int role,boolean kit){
        var s=(Soldier)read("ConversationActor","current");var m=v.c.roster.get(v.c,1);
        check(tab(v.map,"ARMY")&&number(read(read(v.map,"army"),"barracks"),"id")==m.id,"lost page");
        check(s!=null&&s.getId()==-16400&&s.unitClass()==role&&s.visage()==m.visage(v.c)&&s.comrade()==m.member&&
            s.equipped()==kit&&v.mc.level.getEntity(s.getId())==null,"wrong face, figure or equipment");
        faces++;return m;
    }
    private static void plan(){
        loads=onDeck=phase=age=receipts=faces=0;initial=null;failure=null;
        size(true,false);stage(Stage.CREW);open(1);
        act("service",v->{actor(v,0,true);photo("service-small");v.click("个人军械");});
        act("choose plain",v->v.click("常装"));
        act("personal sample",v->{
            check(actor(v,0,false).issued(v.c),"changed before signature");v.click("核对换装");
        });
        act("not yet",v->{photo("plain-small");v.click("返回修改");});
        act("again",v->v.click("核对换装"));
        sign("确认常装");
        act("custom plain",v->{
            var m=actor(v,0,false);
            check(!m.issued(v.c)&&m.fitting()==Barracks.PLAIN&&v.c.company.uses(0)&&v.c.gold==prior.gold&&
                v.c.xp==prior.xp&&v.c.wages()==prior.wages()-1,"individual assignment charged twice");
            v.click("兵种路线");
        });
        act("mounted",v->v.click("骑兵"));
        act("honour wish",v->{actor(v,3,false);v.click("核对晋升");});
        sign("确认晋升");
        act("right branch",v->{
            var m=actor(v,3,false);
            check(m.role==3&&m.fitting()==0&&m.fights==4&&v.c.trained==1&&v.c.morale==prior.morale+3&&
                v.c.xp==prior.xp-Campaign.XP[3]&&v.c.gold==prior.gold-prior.trainingPrice(3),"wrong promotion");
        });
        size(true,true);
        act("infantry",v->v.click("步兵"));
        act("transfer offer",v->{actor(v,1,false);v.click("核对转训");});
        act("quote",v->photo("change-small-serif"));
        sign("确认转训");
        act("changed",v->{
            var m=actor(v,1,false);
            check(m.role==1&&m.previousRole()==3&&m.fights==4&&v.c.trained==1&&v.c.morale==prior.morale&&
                v.c.xp==prior.xp-Campaign.XP[1]&&v.c.gold==prior.gold-prior.trainingPrice(1),"wrong transfer");
        });
        stage(Stage.REOPEN);size(false,false);open(1);
        act("dated",v->v.click("查看年表"));
        act("history",v->{actor(v,1,false);photo("history");v.click("个人军械");});
        act("paid kit",v->v.click("契约装"));
        act("inspect kit",v->{actor(v,1,true);v.click("核对换装");});
        act("before",v->photo("contract"));
        sign("确认契约装");
        act("pinned",v->{
            check(actor(v,1,true).fitting()==Barracks.ISSUE&&!v.c.company.uses(1)&&v.c.wages()==prior.wages()+1,
                "personal contract not issued");v.click("整队契约");
        });
        sign("默认换发");sign("默认常装");
        act("defaults",v->{
            check(v.c.roster.get(v.c,1).issued(v.c)&&!v.c.company.uses(1)&&v.c.company.individual(v.c,1)==1,"lost exception");
            photo("defaults");
        });
        stage(Stage.WOUND);open(1);
        act("wounded",v->v.click("个人军械"));
        act("blocked",v->{
            check(read("ConversationActor","current")==null,"injured actor appeared");
            v.require("伤愈归队后可调整");v.button("暂不可用");photo("wounded");
        });
        stage(Stage.HEAL);open(1);
        act("healed",v->{actor(v,1,true);photo("returned");v.click("预选领队");});
        sign("确认部署");
        open(1);
        act("captain",v->v.click("兵种路线"));
        act("bow",v->v.click("射手"));
        act("unlock",v->{v.require("先在野战布阵中改任队长");v.button("改任队长");photo("captain");});
        stage(Stage.GARRISON);
        act("ordinary",v->v.map.showPage(Net.SOLDIER_PAGE+4));
        sign("调驻封地");
        act("stationed",v->{
            var m=v.c.roster.get(v.c,4);check(m.status==Roster.POSTED&&m.fitting()==0&&!m.issued(v.c),"retained field kit");
        });
        sign("召回队中");
        act("recalled",v->{check(v.c.roster.get(v.c,4).status==Roster.READY&&v.c.wages()==4,"recall");});
        stage(Stage.DESERT);
        act("archive",v->v.click("驻防旧部"));
        act("old shirt",v->{check(v.c.roster.get(v.c,4).uniformIssued(),"lost departure gear");photo("desertion");});
        act("back to map",v->press(v.map,GLFW_KEY_B));
        stage(Stage.SEA);
        act("board",v->{check(v.c.mission.type==FieldMission.NAVAL,"no boarding");phase=1;Net.send("fight",v.c.mission.serial,FieldMission.NAVAL);});
        waitFor("return",v->{check(failure==null,failure);return !v.c.mission.active()&&v.c.encounter<0;});
        stage(Stage.RESTORE);
        act("complete",v->check(loads==8&&onDeck==3&&receipts==9&&v.c.battles==0&&v.c.count()==3,"incomplete proof"));
    }
    private static void inspect(ServerPlayer p){
        try{
            var c=CampaignData.get(p).state;
            check(c.mission.type==FieldMission.NAVAL&&p.getVehicle() instanceof NavalShip,"not at the helm");
            int crew=0,plain=0;
            for(var e:p.serverLevel().getAllEntities())if(e instanceof Soldier s&&s.isAlive()&&s.friendly()){
                var m=c.roster.get(c,s.rosterId);
                check(m!=null&&m.issued(c)==s.equipped()&&s.getVehicle() instanceof NavalShip&&
                    m.visage(c)==s.visage()&&s.getMaxHealth()==TroopKit.health(m.role,m.issued(c),m.fights)&&
                    s.getAttribute(Attributes.ARMOR).getBaseValue()==TroopKit.armour(m.role,m.issued(c)),
                    "wrong crew uniform, health or armour "+s.rosterId);
                if(!s.equipped()){check(m.id==2&&m.fitting()==Barracks.PLAIN,"wrong unarmoured seat");plain++;}
                crew++;
            }
            check(crew==3&&plain==1,"crew="+crew+" plain="+plain);
            trace("BARRACKS_SEA crew="+crew+" personal="+plain+" contracts="+(crew-plain));
            onDeck=crew;
        }catch(AssertionError|RuntimeException ex){failure=ex.toString();}
    }
    private static void atSea(Minecraft mc){
        if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen)mc.setScreen(null);
        if(++age>430&&failure==null)failure="sea deployment timed out "+phase;
        if(failure!=null){
            if(mc.screen instanceof CampaignScreen){phase=0;return;}
            if(age%15==0)Net.send("open",0,0);
            if(age>535){trace("BARRACKS_END errors=1 "+failure);Survey.complete(mc);}
            return;
        }
        if(phase==1&&Survey.live(mc)&&mc.player.getVehicle() instanceof NavalShip){
            SurveyTowns.drive(mc,SurveyBarracks::inspect);since=age;phase=2;
        }else if(phase==2&&onDeck==3&&age>=since+38){
            photo("deck");Net.send("open",0,0);phase=3;since=age;
        }else if(phase==3){
            if(mc.screen instanceof CampaignScreen)phase=0;
            else if(age==since+5&&Survey.live(mc))Net.send("open",0,0);
        }
    }
    static void tick(Minecraft mc){
        if(phase!=0){atSea(mc);return;}
        run(mc,"barracks",SurveyBarracks::plan,()->"loads="+loads+" receipts="+receipts+" faces="+faces+" deck="+onDeck);
    }
}
