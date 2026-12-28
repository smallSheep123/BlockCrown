package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.Lineup.*;
import static cn.blockcrown.sim.MusterRoll.*;
import static cn.blockcrown.sim.WagesStage.*;
import static org.lwjgl.glfw.GLFW.*;

/** Follow actual names between B, J, the council and the campaign receipt.
 * The server supplies a battle and advances time. All appointments, pay
 * choices, withdrawals from the fort and leave requests use the real GUI. */
final class SurveyWages {
    private static CompoundTag opening;
    private static ListTag inventory;
    private static Campaign prior;
    private static volatile String fault;
    private static volatile int loaded;
    private static int faces,signed,leaves,recalled;
    private static String captain,original;
    private static int visage;
    private static void server(ServerPlayer p,int stage){
        try{
            var server=p.getServer();
            check(server!=null&&"wages".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a disposable world");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.paused&&data.state.seed==143748L&&data.state.encounter<0&&
                !data.state.mission.active(),"unexpected campaign");
            if(stage==CREDIT){
                check(data.state.battles==0&&data.state.count()==3,"fresh world required");
                inventory=p.getInventory().save(new ListTag());opening=data.save(new CompoundTag());
            }else check(inventory.equals(p.getInventory().save(new ListTag())),"inspection altered inventory");
            boolean reset=stage==RESTORE||stage==JUNIOR||stage==MISSED;
            var copy=CampaignData.load(reset?opening.copy():data.save(new CompoundTag()));
            prepare(copy.state,stage);
            var stored=CampaignData.load(copy.save(new CompoundTag()));
            check(Net.JSON.toJson(copy.state.roster).equals(Net.JSON.toJson(stored.state.roster))&&
                Net.JSON.toJson(copy.state.roll).equals(Net.JSON.toJson(stored.state.roll))&&
                Net.JSON.toJson(copy.state.fieldRecord).equals(Net.JSON.toJson(stored.state.fieldRecord)),"changed on reload");
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),stored);
            check(CampaignData.get(p)==stored,"cannot install survey");
            stored.setDirty();loaded++;Net.sendView(p,stored.state,0);
        }catch(AssertionError|RuntimeException e){fault=e.toString();}
    }
    private static void stage(int step){
        act("stage "+step,v->{prior=v.c;SurveyTowns.drive(v.mc,p->server(p,step));});
        waitFor("reload "+step,v->{check(fault==null,fault);return v.c!=prior;});
    }
    private static void key(int code,String page){
        act("open "+page,v->{if(!tab(v.map,page))press(v.map,code);});
        act("opened "+page,v->check(tab(v.map,page),"wrong page "+page));
    }
    private static void actor(View v,int id,int status){
        Object army=read(v.map,"army");
        var person=v.c.roster.get(v.c,id);
        var figure=(Soldier)read("ConversationActor","current");
        int side=status==Roster.POSTED?v.c.sites.get(KEEP).faction:v.c.gear.color;
        check(tab(v.map,"ARMY")&&number(army,"selected")==id&&person!=null&&person.status==status&&
            figure!=null&&figure.getId()==-16400&&figure.visage()==person.visage(v.c)&&
            figure.face()==person.face(v.c)&&figure.unitClass()==person.role&&figure.side()==side&&
            figure.equipped()==person.issued(v.c)&&v.mc.level.getEntity(figure.getId())==null,"wrong soldier "+id);
        if(id==LEAD)check(figure.visage()==visage&&person.name.equals(captain),"new face for the same captain");
        faces++;
    }
    private static void response(String task,Consumer<View> verify){
        waitFor(task,v->{if(v.c==prior)return false;verify.accept(v);return true;});
    }
    private static void journal(){
        act("campaign journal",v->{
            var tabs=((List<?>)read(v.map,"actions")).stream().map(a->new Box(read(a,"box")))
                .filter(a->a.y()==21&&a.h()==18).sorted(java.util.Comparator.comparingInt(Box::x)).toList();
            check(tabs.size()>=10&&!tab(v.map,"LOG"),"missing tabs");
            tabs.get(4).hit(v.map);
        });
        act("open receipt",v->{check(tab(v.map,"LOG"),"no journal");v.click("本战清册");});
    }
    private static void ledger(int section,String shot){
        if(section!=0)act("turn to "+section,v->v.click(section==1?"本队名册":"收支明细"));
        var readout=new StringBuilder();
        waitFor("all leaves "+shot,v->{
            var r=v.c.fieldRecord;
            check(tab(v.map,"FIELD_RECORD")&&number(read(v.map,"fieldRecord"),"section")==section,"wrong receipt tab");
            if(readout.length()==0)photo(shot);
            v.ink.forEach(i->readout.append(i.text()));
            leaves++;
            if(v.find("下页")!=null){v.click("下页");return false;}
            String all=readout.toString().replaceAll("\\s+","");
            if(section==0){
                for(String row:r.summary())check(all.contains(row.replaceAll("\\s+","")),"missing settlement "+row);
                check(all.contains(v.c.career.rank==3?"接管，驻军0人":"归你治理，驻军4人"),"incorrect control");
            }else if(section==1){
                check(r.roll().size()==8&&r.roll().stream().filter(s->s.status()==Roster.POSTED).count()==4,"wrong complement");
                for(var entry:r.roll()){
                    var person=v.c.roster.get(v.c,entry.id());
                    check(all.contains(entry.name())&&entry.status()==person.status&&entry.name().equals(person.name)&&
                        entry.kills()==(person.id==LEAD?1:0),"receipt identity "+entry);
                }
            }else{
                for(var row:r.changes())check(all.contains(row.label())&&all.contains(String.valueOf(row.delta())),"missing row "+row);
                check(r.changes().stream().anyMatch(a->a.name().equals("威望")&&a.delta()==7)&&
                    r.changes().stream().anyMatch(a->a.name().equals("忠诚")&&a.delta()==4)&&
                    r.changes().stream().anyMatch(a->a.name().equals("每日军饷")&&a.delta()==-4),"wrong reward/expense");
            }
            return true;
        });
    }
    private static void service(int page,int action,String shot,boolean sign){
        waitFor("find option "+page+"/"+action,v->{
            check(tab(v.map,"REALM")&&number(v.council,"selected")==page,"wrong item "+page);
            String label=option(v.c,page,action).label();
            if(v.find(label)!=null)return true;
            for(var i:v.ink)if(i.text().startsWith("答复 ")||i.text().equals("去留")){
                v.click(i.text());return true;
            }
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){v.click("下页");return false;}
            v.option(label);return true;
        });
        act("inspect "+shot,v->{prior=v.c;v.option(option(v.c,page,action).label()).hit(v.map);});
        waitFor("review "+shot,v->{
            check(prior==v.c&&read(v.council,"view").toString().equals("CHECK")&&
                option(v.c,page,action).equals(read(v.council,"review")),"changed before confirmation");
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){v.click("下页");return false;}
            photo(shot);
            if(!sign){v.click("返回选项");return true;}
            var approve=v.button("确认执行");approve.hit(v.map);approve.hit(v.map);return true;
        });
        if(!sign)return;
        response("response "+shot,v->{
            signed++;
            if(page==ARREARS)check(v.c.gold==prior.gold&&v.c.roll.owed()==9&&v.c.roll.payStatus().contains("第 7 日"),"wrong grace");
            if(page==SERVICE)check(v.c.gold==77&&v.c.roll.owed()==0&&prior.career.loyalty==v.c.career.loyalty,"repeat bonus");
            if(page==350)check(v.c.roll.status(0)==(action==1?Cohort.HOME:Cohort.READY)&&
                v.c.count()==(action==1?2:3)&&v.c.gold==prior.gold,"wrong leave");
            v.click("军役");
        });
    }
    private static void guard(){
        size(false,false);stage(CREDIT);key(GLFW_KEY_B,"ARMY");
        act("recruit",v->{prior=v.c;v.click("征 1 人，付 "+v.c.hirePrice()+" 银");});
        response("recruited",v->{
            var m=v.c.roster.get(v.c,LEAD);captain=m.name;visage=m.visage(v.c);
            check(v.c.count()==4&&prior.gold-v.c.gold==prior.hirePrice()&&m.origin==0&&m.fights==0,"recruitment");
            actor(v,LEAD,Roster.READY);photo("new-recruit");
        });
        stage(TRAIN);
        act("officer",v->{actor(v,LEAD,Roster.READY);v.click("野战布阵");});
        act("opening order",v->{actor(v,LEAD,Roster.READY);v.click(name(HOLD));});
        act("appoint",v->{
            check(v.c.lineup.leader(FOOT)==0,"preview appointed captain");
            actor(v,LEAD,Roster.READY);prior=v.c;photo("captain");
            v.click("确认部署");
        });
        response("commission",v->{
            check(v.c.lineup.leader(FOOT)==LEAD&&v.c.lineup.order(FOOT)==HOLD&&
                v.c.count()==prior.count()&&v.c.gold==prior.gold,"unexpected commission");
            press(v.map,GLFW_KEY_B);
        });
        stage(ASSAULT);journal();
        ledger(0,"control");ledger(1,"roll");
        size(true,true);ledger(2,"accounts-small-serif");size(false,false);
        act("posted row",v->{
            original=Net.JSON.toJson(v.c.fieldRecord);
            v.click("本队名册");
        });
        act("inspect by receipt",v->v.click(v.c.roster.get(v.c,GUARD).name));
        act("recall one",v->{
            actor(v,GUARD,Roster.POSTED);
            check(v.c.roster.get(v.c,GUARD).post==KEEP&&v.c.lineup.leading(v.c,FOOT).id==LEAD,"changed captain");
            photo("posted");prior=v.c;v.click("召回队中");
        });
        response("returned",v->{
            actor(v,GUARD,Roster.READY);
            check(v.c.sites.get(KEEP).guards()==3&&v.c.count()==5&&v.c.wages()==prior.wages()+1&&
                v.c.roster.get(v.c,GUARD).returns==1&&original.equals(Net.JSON.toJson(v.c.fieldRecord)),"changed receipt");
            recalled++;photo("returned");press(v.map,GLFW_KEY_B);
        });
        stage(JUNIOR);size(true,false);journal();
        ledger(0,"junior-small");
    }
    private static void mate(){
        act("J to comrade",v->{
            check(tab(v.map,"SERVICE"),"no service tab");
            for(var i:v.ink)if(i.text().startsWith(ComradeLook.name(0)+" "+Cohort.stateName(v.c.roll.status(0)))){
                v.click(i.text());return;
            }
            throw new AssertionError("missing comrade link");
        });
    }
    private static void pay(){
        stage(MISSED);key(GLFW_KEY_J,"SERVICE");
        act("first debt",v->{photo("debt-small");v.click("欠饷 9 银");});
        service(ARREARS,2,"grace-small",true);
        stage(GRACE);
        key(GLFW_KEY_B,"ARMY");
        act("B to pay",v->v.click("粮饷"));
        act("due date",v->{v.require(v.c.roll.payStatus());photo("due-small");});
        stage(DUE);
        act("paid",v->{v.require(v.c.roll.payStatus());photo("cleared-small");});
        size(false,false);stage(LATE);
        act("second shortage",v->{v.require(v.c.roll.payStatus());photo("ledger");v.click("查看欠饷");});
        service(SERVICE,4,"pay",true);
        mate();
        service(350,1,"leave",true);
        mate();
        service(350,4,"recall",true);
        size(true,true);mate();
        service(350,1,"last-leave-serif",false);
        act("cancel permanent leave",v->{
            check(v.c==prior&&v.c.roll.status(0)==Cohort.READY&&v.c.count()==3,"permanent loss on cancel");
            press(v.map,GLFW_KEY_J);
        });
    }
    private static void plan(){
        fault=original=captain=null;loaded=faces=signed=leaves=recalled=0;
        guard();pay();stage(RESTORE);
        act("original world",v->check(loaded==9&&signed==4&&faces>=6&&recalled==1&&
            !v.c.fieldRecord.present()&&v.c.roll.owed()==0&&v.c.battles==0&&v.c.count()==3,"wrong final bill"));
    }
    static void tick(Minecraft mc){
        run(mc,"wages",SurveyWages::plan,()->"loads="+loaded+" sign="+signed+" portraits="+faces+
            " pages="+leaves+" recalls="+recalled+" captain="+captain);
    }
}
