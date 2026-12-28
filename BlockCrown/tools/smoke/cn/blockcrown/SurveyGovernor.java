package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.util.function.Consumer;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.Governor.*;
import static cn.blockcrown.sim.GovernorStage.*;
import static org.lwjgl.glfw.GLFW.*;

/** Disposable single-player world only. Exercise the K/B routes, signed
 * decisions, settlement markets and the same household through a real week. */
final class SurveyGovernor {
    private enum Stage { SETUP, MIDWEEK, DELIVERY, VOLUNTEERS, RELOAD, SINGLE, BETROTHED, RESTORE }
    private static int id,guards,people,receipts,faces,funds,pay;
    private static volatile int loads;
    private static volatile String failure;
    private static CompoundTag initial;
    private static ListTag inventory;
    private static Campaign prior;
    private static Quote quote;
    private static void install(ServerPlayer p,Stage scene){
        try{
            var server=p.getServer();
            check(server!=null&&"governor".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a disposable survey world");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.paused&&data.state.seed==143748L&&data.state.encounter<0&&
                !data.state.mission.active(),"unexpected campaign");
            if(initial==null){
                check(data.state.battles==0&&scene==Stage.SETUP,"fresh campaign required");
                initial=data.save(new CompoundTag());inventory=p.getInventory().save(new ListTag());
            }
            boolean contacts=scene==Stage.SINGLE||scene==Stage.BETROTHED;
            var copy=CampaignData.load(scene==Stage.RESTORE||contacts?initial.copy():data.save(new CompoundTag()));
            if(contacts){
                var c=copy.state;
                if(scene==Stage.BETROTHED)KinStage.arrange(c,KIN,KinStage.WEDDING,false);
                var estate=c.sites.get(SITE);
                estate.lord=Dominion.HOLDER;c.career.realm=c.gear.color=estate.faction;c.career.rank=6;
                var at=Realm.PLACES[SITE];c.setFoot(at.bx(),at.bz(),true);
                check(c.here==SITE&&c.household.valid(c),"invalid contacts fixture");
            }
            if(scene==Stage.SETUP)arrange(copy.state);
            if(scene==Stage.MIDWEEK)clock(copy.state,3);
            if(scene==Stage.DELIVERY)clock(copy.state,DAYS-3);
            if(scene==Stage.VOLUNTEERS)volunteers(copy.state);
            var saved=CampaignData.load(copy.save(new CompoundTag()));
            check(Net.JSON.toJson(copy.state.governor).equals(Net.JSON.toJson(saved.state.governor))&&
                Net.JSON.toJson(copy.state.roster).equals(Net.JSON.toJson(saved.state.roster))&&
                saved.state.governor.valid(saved.state)&&saved.state.roster.valid(saved.state)&&
                saved.state.gold==copy.state.gold&&saved.state.day()==copy.state.day(),"save changed office or escrow");
            if(scene==Stage.RESTORE)check(inventory.equals(p.getInventory().save(new ListTag())),"changed inventory");
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),saved);
            check(CampaignData.get(p)==saved,"missing restored save");
            saved.setDirty();loads++;Net.sendView(p,saved.state,0);
        }catch(AssertionError|RuntimeException t){failure=t.toString();}
    }
    private static void stage(Stage scene){
        act(scene.name(),v->{prior=v.c;SurveyTowns.drive(v.mc,p->install(p,scene));});
        waitFor("view "+scene,v->{check(failure==null,failure);return prior!=v.c;});
    }
    private static void sign(String label,Consumer<View> after){
        act("sign "+label,v->{
            prior=v.c;var button=v.button(label.isEmpty()?"确认付 "+quote.total()+" 银":label);
            button.hit(v.map);button.hit(v.map);
        });
        waitFor("receipt "+label,v->{
            if(prior==v.c)return false;
            check(v.c.governor.valid(v.c)&&v.c.roster.valid(v.c)&&v.c.household.married(KIN),"office state invalid");
            after.accept(v);receipts++;return true;
        });
    }
    private static Roster.Man actor(View v){
        var gov=read(v.court,"governor");var m=(Roster.Man)read(gov,"selected");
        var figure=(Soldier)read("ConversationActor","current");
        check(tab(v.map,"REALM")&&number(gov,"site")==SITE&&number(gov,"section")==0&&
            m!=null&&m.status==Roster.POSTED&&m.post==SITE&&figure!=null&&figure.getId()==-16400&&
            figure.visage()==m.visage(v.c)&&figure.unitClass()==m.role&&!figure.equipped()&&
            v.mc.level.getEntity(figure.getId())==null,"wrong governor figure");
        faces++;return m;
    }
    private static void preview(View v,int action){
        quote=v.c.governor.offer(v.c,SITE,action,0);funds=v.c.gold;
        check(quote.available()&&quote.total()>0&&quote.fee()==4,"invalid quote "+quote);
        v.click("核对差遣");
    }
    private static void paid(View v){
        Job job=v.c.governor.job(SITE);
        check(job!=null&&job.task()==quote.task()&&job.amount()==quote.amount()&&job.fee()==quote.fee()&&
             job.progress()==0&&v.c.gold==funds-quote.total(),"payment changed "+quote);
    }
    private static void contacts(Stage scene){
        stage(scene);
        boolean single=scene==Stage.SINGLE;
        act("contacts K",v->{
            check(v.c.household.partner()==(single?-1:KIN)&&!v.c.household.married(KIN),"wrong save "+scene);
            press(v.map,GLFW_KEY_K);
        });
        act("open estate",v->{
            if(v.find("留守总督")==null&&v.find("家人照应")==null)v.click("封地治理");
        });
        act("enter office",v->{if(v.find("留守总督")!=null)v.click("留守总督");});
        act("family tab",v->v.click("家人照应"));
        act("inspect kin",v->v.click(SurveyCopy.text("GovernorBook","查看亲友")));
        act("kin destination",v->{
            check(tab(v.map,"PEOPLE")&&(boolean)read(v.people,"family")&&!(boolean)read(v.people,"nobles")&&
                (boolean)read(v.people,"index")==single,"expected family "+scene);
            if(!single)check(number(v.people,"id")==KIN&&number(read(v.people,"parley"),"address")==FamilyPages.KIN+KIN,
                "wrong betrothal");
            Survey.trace("GOVERNOR_CONTACTS "+scene+" index="+read(v.people,"index")+" partner="+v.c.household.partner());
            press(v.map,GLFW_KEY_P);
        });
    }
    private static void plan(){
        initial=null;failure=null;faces=receipts=loads=0;
        size(true,false);stage(Stage.SETUP);
        act("realm",v->{
            guards=v.c.sites.get(SITE).guards();people=v.c.count();
            check(v.c.here==SITE&&v.c.guardLimit(v.c.sites.get(SITE))==v.c.sites.get(SITE).guardLimit()+6,"residence");
            press(v.map,GLFW_KEY_K);
        });
        act("fief",v->v.click("封地治理"));
        act("estate",v->{photo("estate-small");v.click("留守总督");});
        act("candidate",v->{var m=actor(v);check(m.fights==5,"wrong veteran");id=m.id;v.click("›");});
        act("green",v->{
            var m=actor(v);check(m.id!=id&&m.fights==1,"same candidate");
            v.require("还须参战 2 场");photo("novice-small");v.click("任命总督");
        });
        act("reject",v->{check(v.c.governor.officer(v.c,SITE)==null,"appointed novice");v.click("‹");});
        act("office",v->{check(actor(v).id==id,"wrong appointee");v.click("任命总督");});
        act("cancel appointment",v->{
            check(v.c.governor.officer(v.c,SITE)==null&&v.c.gold==START,"early appointment");
            photo("appoint-small");v.click("返回核对");
        });
        act("appoint",v->v.click("任命总督"));
        sign("确认任命",v->check(v.c.governor.officer(v.c,SITE).id==id&&v.c.sites.get(SITE).guards()==guards&&
            v.c.count()==people&&v.c.gold==START,"extra guard"));
        size(false,false);
        act("office page",v->{check(actor(v).id==id,"changed guard");photo("office");v.click("家人照应");});
        act("care",v->{
            var actor=(Soldier)read("ConversationActor","current");
            check(actor!=null&&actor.houseId()==KIN&&actor.houseStyle()==Soldier.houseStyle(v.c,KIN)&&
                v.c.household.present(v.c,KIN)&&v.c.governor.officer(v.c,SITE).id==id,"spouse displaced officer");
            v.button("前往" + Council.TABS[Council.KINSHIP]);photo("family");v.click("查看差遣");
        });
        act("choose food",v->v.click("采买面包"));
        size(true,true);
        act("offer",v->{preview(v,FOOD);check(quote.origin()!=SITE&&quote.count()>0,"no source");});
        act("costs",v->{
            check(v.c.gold==START&&v.c.governor.job(SITE)==null,"charged on preview");
            v.require("预付 "+quote.total()+" 银");v.require("余款退回，办完即止。");
            v.require("传令费不退");v.require(quote.fee()+" 银");v.require("预留");v.require(quote.amount()+" 银");
            v.require("最多 "+quote.count()+" 份面包");v.require("供方至少留 "+RESERVE+" 份");
            photo("market-small-serif");v.click("返回核对");
        });
        size(true,false);
        act("book",v->{preview(v,FOOD);photo("market-small");});
        sign("",SurveyGovernor::paid);
        stage(Stage.MIDWEEK);
        act("midweek",v->{
            var work=v.c.governor.job(SITE);
            check(work!=null&&work.origin()==quote.origin()&&work.progress()==3&&work.amount()==quote.amount(),"lost order");
            v.require("还需 "+(DAYS-work.progress())+" 个安定日");
            v.require("退回 "+work.amount()+" 银");photo("active-small");v.click("撤销差遣");
        });
        act("retain contract",v->{v.button("确认撤销");v.click("返回核对");});
        size(false,false);stage(Stage.DELIVERY);
        act("settled",v->{
            var history=v.c.governor.statements(SITE);
            check(v.c.governor.job(SITE)==null&&history.size()==3&&history.get(0).contains("入库面包")&&
                history.get(0).contains(v.c.sites.get(quote.origin()).name),"delivery failed "+history);
            Survey.trace("GOVERNOR_DELIVERY "+history.get(0));v.click("收支");
        });
        act("ledger",v->{v.require(v.c.governor.statements(SITE).get(0));photo("ledger");v.click("查看差遣");});
        act("select levy",v->v.click("补充驻军"));
        act("unavailable levy",v->{
            quote=v.c.governor.offer(v.c,SITE,MUSTER,0);funds=v.c.gold;
            check(!quote.available()&&v.c.sites.get(SITE).recruits==0&&quote.blocked().equals("暂无志愿兵"),"false levy "+quote);
            v.require("当地志愿兵");v.require("0 人");v.require(quote.blocked());
            photo("levy-empty");v.click("核对差遣");
        });
        act("no advance",v->{
            check(v.c.gold==funds&&v.c.governor.job(SITE)==null&&v.find("确认付 "+quote.total()+" 银")==null,
                "unavailable levy reached payment");
            v.require("暂无志愿兵");v.button("核对差遣");
        });
        stage(Stage.VOLUNTEERS);
        act("levy",v->{
            var s=v.c.sites.get(SITE);
            check(s.recruits>0&&v.find("暂无志愿兵")==null,"no new volunteers");
            v.require("当地志愿兵");v.require(s.recruits+" 人");v.require(Dominion.upkeep(s)+" 银 → "+afterMuster(s)+" 银");
            preview(v,MUSTER);photo("levy");
        });
        sign("",SurveyGovernor::paid);
        stage(Stage.RELOAD);
        act("review refund",v->{paid(v);v.click("撤销差遣");});
        sign("确认撤销",v->check(v.c.gold==funds-quote.fee()&&v.c.governor.job(SITE)==null,"wrong refund"));
        act("other duties",v->v.click("查看差遣"));
        act("select patrol",v->v.click("巡行安民"));
        act("patrol",v->preview(v,PATROL));
        sign("",SurveyGovernor::paid);
        act("army",v->press(v.map,GLFW_KEY_B));
        act("guard",v->v.click("驻防旧部"));
        act("record",v->{v.button("总督任免");v.click(v.find("个人兵历")==null?"兵历":"个人兵历");});
        act("entry from B",v->v.click("总督差遣"));
        size(true,false);
        act("called",v->{
            check(actor(v).id==id,"B targeted wrong person");
            var m=actor(v);pay=recalledPay(v.c,m);people=v.c.count();guards=v.c.sites.get(SITE).guards();
            v.click("卸任并召回");
        });
        act("recall terms",v->{
            v.require("召回终止差遣，退回 "+quote.amount()+" 银");
            check(v.c.gold==funds-quote.total()&&v.c.governor.officer(v.c,SITE).id==id,"early removal");
            photo("recall-small");
        });
        sign("确认召回",v->{
            var c=v.c;
            check(c.count()==people+1&&c.wages()==pay&&c.sites.get(SITE).guards()==guards-1&&
                c.roster.get(c,id).status==Roster.READY&&c.governor.officer(c,SITE)==null&&c.governor.job(SITE)==null&&
                c.gold==funds-quote.fee()&&c.guardLimit(c.sites.get(SITE))==c.sites.get(SITE).guardLimit()+6,
                "recall changed more than one seat");
        });
        act("log",v->v.click("收支"));
        act("receipts",v->{v.require(v.c.governor.statements(SITE).get(0));photo("refund-small");v.click("返回封地");});
        act("exit",v->press(v.map,GLFW_KEY_K));
        contacts(Stage.SINGLE);contacts(Stage.BETROTHED);
        stage(Stage.RESTORE);size(false,false);
        act("restore",v->check(receipts==6&&loads==8&&v.c.governor.statements(SITE).isEmpty()&&
            v.c.battles==0&&v.c.household.partner()<0,"original world not restored"));
    }
    static void tick(Minecraft mc){
        run(mc,"governor",SurveyGovernor::plan,()->"loads="+loads+" receipts="+receipts+" portraits="+faces+" officer="+id);
    }
}
