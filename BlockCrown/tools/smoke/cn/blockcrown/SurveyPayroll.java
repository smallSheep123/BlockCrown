package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static org.lwjgl.glfw.GLFW.*;

/** Exercise the ordinary B page, dismissal and dated recall across real saves.
 * Only a fresh disposable integrated survey can install the companies below. */
final class SurveyPayroll {
    private enum Stage { START, PURSE, DAY, RELOAD, HOSTAGE, RESTORE }
    private static CompoundTag opening;
    private static ListTag inventory;
    private static Campaign previous;
    private static volatile String failure;
    private static volatile int loads;
    private static int receipts,stale,face,look;
    private static String name;
    private static Payroll.Offer quote;
    private static void prepare(Campaign c,Stage scene){
        if(scene==Stage.START||scene==Stage.HOSTAGE){
            c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
            c.gold=500;c.cargo[0]=25;c.xp=100;
            if(scene==Stage.HOSTAGE){
                c.troops[0]--;c.roll.cohort.status[0]=Cohort.CAPTURED;c.roll.cohort.until[0]=c.day()+3;
                c.sites.get(1).recruits=20;c.command("hire",20,0);
                check(c.company.occupied(c)==c.limit()&&Payroll.reserved(c)==1,"missing hostage fixture");return;
            }
            c.command("hire",3,0);c.command("promote",4,3);
            check(c.count()==6&&man(c).role==3,"recruitment fixture");
            for(int k=0;k<3;k++){
                c.roster.field(new int[]{4},new int[0],new int[]{1});
                c.roll.operationLoss(c,true,new int[4],0);c.battles++;
            }
            c.company.contracts=15;
            c.command("soldier",4,Barracks.ticket(c,man(c),Barracks.ISSUE));
            c.command("soldier",4,Barracks.ticket(c,man(c),Barracks.STUDY_A));
            check(man(c).fitting()==2&&man(c).study()==1&&man(c).kills==3,"veteran not equipped");
        }else if(scene==Stage.PURSE)c.gold--;
        else if(scene==Stage.DAY){
            c.spendHours(24);
            check(c.here==1&&man(c).waiting(c)&&c.day()==man(c).retired()+1,"no return on second day");
        }
    }
    private static Roster.Man man(Campaign c){return c.roster.get(c,4);}
    private static void server(ServerPlayer p,Stage scene){
        try{
            var server=p.getServer();
            check(server!=null&&"payroll".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a disposable survey world");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.paused&&data.state.seed==143748L&&data.state.encounter<0&&
                !data.state.mission.active(),"unexpected save");
            if(scene==Stage.START){
                check(data.state.battles==0&&data.state.count()==3,"fresh world required");
                inventory=p.getInventory().save(new ListTag());opening=data.save(new CompoundTag());
            }else check(inventory.equals(p.getInventory().save(new ListTag())),"armour entered player inventory");
            var raw=scene==Stage.RESTORE||scene==Stage.HOSTAGE?opening.copy():data.save(new CompoundTag());
            var copy=CampaignData.load(raw);prepare(copy.state,scene);
            var saved=CampaignData.load(copy.save(new CompoundTag()));
            check(Net.JSON.toJson(saved.state.roster).equals(Net.JSON.toJson(copy.state.roster))&&
                saved.state.roster.valid(saved.state),"lost career on reload");
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),saved);
            check(CampaignData.get(p)==saved,"failed to install");
            saved.setDirty();loads++;Net.sendView(p,saved.state,0);
        }catch(AssertionError|RuntimeException e){failure=e.toString();}
    }
    private static void stage(Stage scene){
        act(scene.name(),v->{previous=v.c;SurveyTowns.drive(v.mc,p->server(p,scene));});
        waitFor("view "+scene,v->{check(failure==null,failure);return v.c!=previous;});
    }
    private static void open(){
        act("B",v->{if(!tab(v.map,"ARMY"))press(v.map,GLFW_KEY_B);});
        act("payroll",v->v.click(v.map.width<468?"粮饷":"粮饷退役"));
    }
    private static Object sheet(View v){return read(read(v.map,"army"),"payroll");}
    private static void capacities(View v,Payroll.Offer projected,boolean withStaff){
        Campaign c=v.c;
        var top=v.require(projected==null?"现有":projected.recall()?"归队后":"离队后").box();
        var bottom=v.require("上限").box();
        check(bottom.x()==top.x()&&bottom.y()>=top.y()+top.h(),"capacity rows");
        int load=c.load()-(projected==null?0:projected.loaves());
        int[] occupied={load,c.company.prisoners,projected==null?c.company.occupied(c):projected.occupied()};
        int[] maxima={projected==null?c.capacity():projected.capacity(),
            projected==null?c.company.escort(c):projected.escort(),c.limit()};
        String[] names={"载重","押俘","编制"};
        int previousRight=top.x()+top.w();
        for(int i=0;i<(withStaff?3:2);i++){
            String unit=i==0?"份":"人",value=names[i]+occupied[i]+unit,limit=maxima[i]+unit;
            var cell=v.ink.stream().filter(r->r.box().y()==top.y()&&r.text().replace(" ","").equals(value))
                .findFirst().orElseThrow(()->new AssertionError("missing "+value+" in "+v.ink)).box();
            check(cell.x()>=previousRight,"capacity order "+value);
            previousRight=cell.x()+cell.w();
            check(v.ink.stream().anyMatch(r->r.box().y()==bottom.y()&&r.text().replace(" ","").equals(limit)&&
                Math.abs(2*(cell.x()-r.box().x())+cell.w()-r.box().w())<=2),"wrong maximum "+limit+" in "+v.ink);
        }
    }
    private static void sign(boolean recall){
        String label=recall?"确认重雇":"确认退役";
        act(label,v->{
            previous=v.c;quote=Payroll.quote(v.c,man(v.c));stale=quote.ticket();
            check(quote.available()&&quote.recall()==recall&&number(sheet(v),"selected")==4,"retargeted");
            capacities(v,quote,true);
            var button=v.button(label);button.hit(v.map);button.hit(v.map);
        });
        waitFor("receipt "+label,v->{
            if(previous==v.c)return false;
            var m=man(v.c);
            check(v.c.roster.valid(v.c)&&m.name.equals(name)&&m.face(v.c)==face&&m.visage(v.c)==look&&
                m.fights==3&&m.kills==3&&m.study()==1&&m.role==3,"wrong identity");
            check(Payroll.current(v.c).equals(quote.after())&&v.c.company.occupied(v.c)==quote.occupied()&&
                v.c.capacity()==quote.capacity()&&v.c.load()==previous.load()-quote.loaves()&&
                v.c.company.escort(v.c)==quote.escort()&&v.c.renown==previous.renown&&v.c.xp==previous.xp&&
                v.c.sites.get(1).recruits==previous.sites.get(1).recruits&&v.c.honour.total(v.c)==previous.honour.total(previous),
                "incorrect cost or award");
            check(recall?m.status==Roster.READY&&m.fitting()==2&&m.issued(v.c)&&m.returns==1&&
                m.rejoined()==v.c.day()&&v.c.count()==6:m.status==Roster.LEFT&&m.waiting(v.c)&&
                m.uniformIssued()&&m.returns==0&&v.c.count()==5,"incorrect status or armour");
            capacities(v,null,true);
            v.button(recall?"查看军籍":"查看旧部");receipts++;return true;
        });
    }
    private static void plan(){
        opening=null;failure=null;loads=receipts=0;
        size(true,false);stage(Stage.START);open();
        act("balance",v->{
            var m=man(v.c);name=m.name;face=m.face(v.c);look=m.visage(v.c);
            v.require("编制 "+v.c.company.occupied(v.c)+" 人");v.require("上限 "+v.c.limit()+" 人");
            v.require("押俘 "+v.c.company.prisoners+" 人");v.require("上限 "+v.c.company.escort(v.c)+" 人");
            v.require("日付 "+v.c.wages()+" 银");photo("ledger-small");v.click("按名退役");
        });
        act("different person",v->press(v.map,GLFW_KEY_DOWN));
        act("permanent",v->{check(number(sheet(v),"selected")==5,"wrong next soldier");v.click("核对退役");});
        act("cancel",v->{v.require("未满 3 战，退役后不可重雇");v.click("返回修改");});
        act("back",v->{check(v.c.count()==6,"committed on cancel");press(v.map,GLFW_KEY_UP);});
        act("veteran",v->{capacities(v,Payroll.quote(v.c,man(v.c)),false);v.require("可在原城重雇一次");v.click("核对退役");});
        act("inspect terms",v->{capacities(v,Payroll.quote(v.c,man(v.c)),true);photo("review-small");v.button("确认退役");});
        stage(Stage.PURSE);
        act("refresh",v->{check(v.find("确认退役")==null&&v.c.count()==6,"stale confirmation");v.click("核对退役");});
        sign(false);
        act("retired",v->{photo("retired-small");v.click("查看旧部");});
        act("old roll",v->{
            check(number(read(v.map,"army"),"selected")==4&&number(read(v.map,"army"),"page")==4,"wrong archive");
            v.click("重雇旧部");
        });
        act("locked",v->{v.require("第 "+(v.c.day()+1)+" 日起可重雇");v.click("核对重雇");});
        act("still locked",v->{check(v.find("确认重雇")==null&&v.c.count()==5,"early recall");});
        size(true,true);stage(Stage.DAY);
        act("first date",v->{photo("return-small-serif");v.click("核对重雇");});
        act("fee",v->{
            var offer=Payroll.quote(v.c,man(v.c));
            check(offer.price()==15&&offer.loaves()==1&&offer.available(),"wrong price");
            capacities(v,offer,true);
            v.button("确认重雇");photo("sign-small-serif");
        });
        size(false,false);
        act("large print",v->{v.button("确认重雇");photo("return");});
        sign(true);
        act("return",v->{photo("receipt");v.click("查看军籍");});
        act("same veteran",v->{
            var m=man(v.c);var s=(Soldier)read("ConversationActor","current");
            check(number(read(v.map,"army"),"selected")==4&&s!=null&&s.getId()==-16400&&s.unitClass()==3&&
                s.visage()==m.visage(v.c)&&s.equipped(),"wrong face or returning kit");photo("veteran");
        });
        stage(Stage.RELOAD);
        act("replay",v->{previous=v.c;Net.send("payroll",4,stale);});
        waitFor("stale receipt",v->{
            if(previous==v.c)return false;
            check(Payroll.current(v.c).equals(Payroll.current(previous))&&man(v.c).returns==1,"charged twice");
            press(v.map,GLFW_KEY_B);return true;
        });
        stage(Stage.HOSTAGE);open();
        act("rescue warning",v->{v.require("被俘同袍 1 人，归队兵额不足");photo("reserve");press(v.map,GLFW_KEY_B);});
        stage(Stage.RESTORE);
        act("restored",v->check(loads==6&&receipts==2&&v.c.battles==0&&v.c.count()==3&&
            Payroll.waiting(v.c)==0,"save restoration"));
    }
    static void tick(Minecraft mc){
        run(mc,"payroll",SurveyPayroll::plan,()->"loads="+loads+" receipts="+receipts+" veteran="+name);
    }
}
