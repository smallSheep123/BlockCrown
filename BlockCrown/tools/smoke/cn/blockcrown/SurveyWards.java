package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import java.util.function.Consumer;

import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.Company.*;
import static org.lwjgl.glfw.GLFW.*;

/** Real controls, treatment, ransom, separate releases and an intervening
 * save/load. Only the initial injury report and purse are provided here. */
final class SurveyWards {
    private enum Stage { INJURY, REOPEN, ROAD, RESTORE }
    private static CompoundTag initial;
    private static volatile String failure;
    private static volatile int loads;
    private static Campaign prior;
    private static int target,oldTicket,expectedPay,receipts;
    private static void prepare(Campaign c){
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        c.troops=new int[]{5,6,3,2};c.gold=76;c.xp=28;c.renown=12;c.morale=61;
        c.sites.get(1).cash=1;c.company.contracts=c.company.issued=8;
        var people=c.roster.people(c);
        int[] casualties=new int[5];casualties[0]=2;
        for(var m:people)if(m.member<0&&casualties[m.role+1]==0)casualties[m.role+1]=m.id;
        c.roster.field(casualties,casualties,null);
        c.roll.operationLoss(c,true,new int[]{2,1,1,1},2);
        c.company.prisoners=7;
        check(c.company.parole.restore(c)&&c.company.parole.valid(c),"missing imported escort");
        check(c.here==1&&c.company.injured()==4&&c.company.injured(c)==5&&c.company.escort(c)>=7&&
            c.roster.valid(c)&&c.roster.get(c,2).status==Roster.WOUNDED,"wrong casualty fixture");
    }
    private static void server(ServerPlayer p,Stage scene){
        try{
            var server=p.getServer();
            check(server!=null&&"wards".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a disposable survey world");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.paused&&data.state.seed==143748L&&data.state.encounter<0&&
                !data.state.mission.active(),"unexpected campaign");
            if(initial==null){check(data.state.battles==0,"expected fresh world");initial=data.save(new CompoundTag());}
            var copy=CampaignData.load(scene==Stage.REOPEN||scene==Stage.ROAD?data.save(new CompoundTag()):initial.copy());
            if(scene==Stage.INJURY)prepare(copy.state);
            if(scene==Stage.ROAD){
                copy.state.setFoot(7025,5236,false);check(copy.state.here<0,"not on road");
            }
            var saved=CampaignData.load(copy.save(new CompoundTag()));
            check(Net.JSON.toJson(copy.state.company).equals(Net.JSON.toJson(saved.state.company))&&
                saved.state.roster.valid(saved.state),"ward save changed");
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),saved);
            check(CampaignData.get(p)==saved,"missing restored save");
            saved.setDirty();loads++;Net.sendView(p,saved.state,0);
        }catch(AssertionError|RuntimeException t){failure=t.toString();}
    }
    private static void stage(Stage scene){
        act(scene.name(),v->{prior=v.c;SurveyTowns.drive(v.mc,p->server(p,scene));});
        waitFor("view "+scene,v->{check(failure==null,failure);return prior!=v.c;});
    }
    private static Object book(View v){
        var army=read(v.map,"army");
        check(tab(v.map,"ARMY")&&number(army,"page")==3,"not on B ward");
        return read(army,"ward");
    }
    private static void open(){
        act("open B",v->{if(!tab(v.map,"ARMY"))press(v.map,GLFW_KEY_B);});
        act("open ward",v->v.click(v.map.width<468?"伤俘":"伤兵俘虏"));
    }
    private static void command(String label,Consumer<View> after){
        act("confirm "+label,v->{
            prior=v.c;var box=v.button(label);box.hit(v.map);box.hit(v.map);
        });
        waitFor("reply "+label,v->{
            if(prior==v.c)return false;
            var c=v.c;
            check(c.roster.valid(c)&&c.gold+c.sites.get(1).cash==77&&c.xp==28&&c.company.issued==8&&
                c.roll.status(1)==Roster.WOUNDED&&c.roster.get(c,2).status==Roster.WOUNDED&&
                c.company.occupied(c)==16,"money, experience, equipment or cohort changed");
            after.accept(v);receipts++;return true;
        });
    }
    private static void plan(){
        initial=null;failure=null;loads=receipts=0;
        size(true,false);stage(Stage.INJURY);open();
        act("small aid",v->{
            book(v);v.require("伤员 5 人，普通兵 4 人，同袍 1 人");v.button("重伤同袍");
            v.require("俘虏 7 人");photo("tent-small");v.click("按名救治");
        });
        act("change patient",v->{target=number(book(v),"patient");press(v.map,GLFW_KEY_DOWN);});
        act("individual quote",v->{
            int id=number(book(v),"patient");check(target!=id,"no next patient");target=id;
            var c=v.c;var m=c.roster.get(c,target);
            check(m!=null&&m.member<0&&m.status==Roster.WOUNDED,"bad selected identity");
            oldTicket=c.company.wardTicket(c,PATIENT,target);
            expectedPay=c.wagesWith(c.company.restoredPay(c,PATIENT,target));
            v.click("核对救治");
        });
        act("cancel",v->{
            check(v.c.gold==76&&number(book(v),"review")==oldTicket,"early charge");
            photo("patient-small");v.click("返回修改");
        });
        act("same person",v->{
            check(number(book(v),"review")==-1&&v.c.gold==76&&number(book(v),"patient")==target,"cancel changed identity");
            v.click("核对救治");
        });
        command("医治 1 人，付 9 银",v->{
            var c=v.c;check(c.gold==67&&c.wages()==expectedPay&&c.company.restored==1&&c.company.injured()==3&&
                c.roster.get(c,target).lastRecovery==c.day()&&c.roster.get(c,target).returns==1,"wrong recovery");
        });
        act("repeat stale packet",v->{prior=v.c;Net.send("ward",target,oldTicket);});
        waitFor("unchanged payroll",v->{
            if(prior==v.c)return false;
            check(v.c.gold==67&&v.c.company.restored==1&&v.c.wages()==expectedPay,"repeated charge");return true;
        });
        size(false,false);
        act("bulk",v->v.click("医帐"));
        act("maximum",v->v.click("最多"));
        act("review bulk",v->{
            check(number(book(v),"amount")==3,"wrong treatment count");
            expectedPay=v.c.wagesWith(v.c.company.restoredPay(v.c,BULK,3));
            photo("triage");v.click("核对救治");
        });
        command("医治 3 人，付 27 银",v->{
            var c=v.c;check(c.gold==40&&c.wages()==expectedPay&&c.company.restored==4&&
                c.company.injured(c)==1&&c.company.injured()==0,"wrong batch");
        });
        act("cohort only",v->{v.button("暂不可用");v.button("重伤同袍");v.click("收取赎金");});
        act("town limit",v->v.click("最多"));
        act("exceed purse",v->{check(number(book(v),"amount")==3,"wrong local limit");v.click("多一人");});
        act("cash warning",v->{v.require("当地赎金不足");v.click("暂不可用");});
        act("not partial",v->{check(v.c.company.prisoners==7&&v.c.gold==40,"silent partial ransom");v.click("少一人");});
        act("broker",v->v.click("核对赎金"));
        act("town purse",v->{photo("broker");v.require("收款后有 76 银，城中余 1 银");});
        command("送还 3 人，收 36 银",v->check(v.c.company.prisoners==4&&v.c.company.ransomed==3&&
            v.c.gold==76&&v.c.sites.get(1).cash==1,"ransom"));
        stage(Stage.ROAD);size(true,true);open();
        act("road",v->v.click("收取赎金"));
        act("no broker",v->{v.button("暂不可用");v.require("前往未受围的友好城镇交给赎金经纪");v.click("宽释俘虏");});
        act("reserve",v->v.click("留 1 人"));
        act("reserve one",v->{check(number(book(v),"amount")==3,"reserve count");v.click("少一人");});
        act("review two",v->{v.require("声望 +0 点，士气 +0 点，余俘 2 人");v.click("核对宽释");});
        act("serif",v->photo("release-small-serif"));
        command("确认宽释 2 人",v->check(v.c.company.pardoned==2&&v.c.company.prisoners==2&&
            v.c.renown==12&&v.c.morale==61,"early award"));
        stage(Stage.REOPEN);size(false,false);open();
        act("remaining",v->v.click("宽释俘虏"));
        act("rest",v->v.click("最多"));
        act("final preview",v->{v.require("声望 +1 点，士气 +2 点，余俘 0 人");v.click("核对宽释");});
        act("final",v->photo("release"));
        command("确认宽释 2 人",v->check(v.c.company.pardoned==4&&v.c.company.prisoners==0&&
            v.c.renown==13&&v.c.morale==63&&v.c.gold==76,"duplicate or lost release award"));
        act("leave",v->press(v.map,GLFW_KEY_B));
        stage(Stage.RESTORE);
        act("original",v->check(receipts==5&&loads==4&&v.c.company.restored==0&&v.c.company.pardoned==0&&
            v.c.company.ransomed==0,"incomplete ward proof"));
    }
    static void tick(Minecraft mc){
        run(mc,"wards",SurveyWards::plan,()->"loads="+loads+" receipts="+receipts+" patient="+target);
    }
}
