package cn.blockcrown;

import cn.blockcrown.sim.*;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static org.lwjgl.glfw.GLFW.*;

/** Start with a count-only v4 escort, then a live field settlement. Execute
 * real B-page orders and real elapsed campaign hours between interviews. */
final class SurveyParole {
    private enum Stage { OLD, BATTLE, SHORT, REFUSE, ADMIT, CHANGE, REOPEN, RESTORE }
    private static CompoundTag opening;
    private static Campaign previous;
    private static volatile String failure;
    private static volatile int loads,invalid;
    private static int receipts,stale,selected,member;
    private static String name;
    private static CampaignData migrate(){
        var old=opening.copy();var root=JsonParser.parseString(new String(old.getByteArray("state"),
            StandardCharsets.UTF_8)).getAsJsonObject();
        var unit=root.getAsJsonObject("company");
        check(unit.remove("parole")!=null,"missing ledger");unit.addProperty("prisoners",2);
        old.putByteArray("state",root.toString().getBytes(StandardCharsets.UTF_8));
        try{CampaignData.load(old);throw new AssertionError("missing v5 ledger accepted");}
        catch(IllegalArgumentException e){check(e.getMessage().contains("parole"),"unrelated rejection");invalid++;}
        old.putInt("version",4);
        var data=CampaignData.load(old);
        check(data.isDirty()&&data.state.company.prisoners==2&&data.state.company.parole.entries().size()==2&&
            data.state.company.parole.entries().stream().allMatch(e->e.legacy()&&e.since()==data.state.time&&e.site()==-1),
            "count-only import invented a date");
        return data;
    }
    private static void arrange(Campaign c,Stage stage){
        switch(stage){
            case BATTLE->{
                c.cargo[0]=24;c.gold=220;c.morale=60;
                for(int i=0;i<c.parties.size();i++)if(c.parties.get(i).kind==1&&c.parties.get(i).count>0){
                    c.encounter=i;c.parties.get(i).count=12;break;
                }
                check(c.encounter>=0,"no field target");
                var enemy=c.parties.get(c.encounter);String origin=enemy.name;
                c.finishBattle(true,new int[4]);c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
                check(c.company.prisoners==3&&c.battles==1&&c.company.parole.entries().stream().allMatch(e->
                    !e.legacy()&&e.origin().equals(origin)&&e.since()==c.time),"no new escort");
            }
            case SHORT->{c.spendHours(47);check(c.company.parole.offer(c,selected).waitHours()==1,"elapsed 47h");}
            case REFUSE->{c.spendHours(1);c.morale=24;check(!c.company.parole.offer(c,selected).available(),"expected refusal");}
            case ADMIT->{c.morale=100;check(c.company.parole.offer(c,selected).available(),"expected consent");}
            case CHANGE->c.gold--;
            default->{}
        }
    }
    private static void server(ServerPlayer p,Stage scene){
        try{
            var server=p.getServer();
            check(server!=null&&"parole".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a disposable survey world");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.paused&&data.state.seed==143748L&&data.state.encounter<0&&
                !data.state.mission.active(),"unsafe survey context");
            if(scene==Stage.OLD){
                check(data.state.battles==0&&data.state.company.prisoners==0,"expected untouched save");
                opening=data.save(new CompoundTag());
            }
            var copy=scene==Stage.OLD?migrate():CampaignData.load(scene==Stage.BATTLE||scene==Stage.RESTORE?
                opening.copy():data.save(new CompoundTag()));
            arrange(copy.state,scene);
            var saved=CampaignData.load(copy.save(new CompoundTag()));
            check(Net.JSON.toJson(saved.state.company).equals(Net.JSON.toJson(copy.state.company))&&
                saved.state.roster.valid(saved.state)&&saved.state.company.parole.valid(saved.state),"escort changed on reload");
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),saved);
            check(CampaignData.get(p)==saved,"lost save");
            saved.setDirty();loads++;Net.sendView(p,saved.state,0);
        }catch(AssertionError|RuntimeException t){failure=t.toString();}
    }
    private static void stage(Stage scene){
        act(scene.name(),v->{previous=v.c;SurveyTowns.drive(v.mc,p->server(p,scene));});
        waitFor("view "+scene,v->{check(failure==null,failure);return previous!=v.c;});
    }
    private static Object page(View v){
        var army=read(v.map,"army");Object book=read(army,"ward");
        check(tab(v.map,"ARMY")&&number(army,"page")==3&&number(book,"kind")==4,"not on volunteer page");
        return read(book,"parole");
    }
    private static void open(){
        act("open B",v->{if(!tab(v.map,"ARMY"))press(v.map,GLFW_KEY_B);});
        act("ward",v->v.click(v.map.width<468?"伤俘":"伤兵俘虏"));
        act("volunteers",v->v.click("自愿入伍"));
    }
    private static void sign(String label,Consumer<View> after){
        act(label,v->{previous=v.c;var a=v.button(label);a.hit(v.map);a.hit(v.map);});
        waitFor("receipt "+label,v->{
            if(v.c==previous)return false;
            check(v.c.company.parole.valid(v.c)&&v.c.roster.valid(v.c),"invalid saved roster");
            after.accept(v);receipts++;return true;
        });
    }
    private static void plan(){
        opening=null;failure=null;invalid=loads=selected=member=receipts=0;
        size(true,false);stage(Stage.OLD);open();
        act("old roll",v->{
            check(number(page(v),"id")==1&&v.c.company.parole.offer(v.c,1).waitHours()==48,"old custody");
            v.button("核对补给");photo("old-small");
        });
        stage(Stage.BATTLE);open();
        act("next name",v->press(v.map,GLFW_KEY_DOWN));
        act("individual",v->{
            selected=number(page(v),"id");check(selected==2,"failed to select");
            var q=v.c.company.parole.offer(v.c,selected);name=q.person().name();stale=q.ticket();
            check(q.waitHours()==48&&q.available(),"no meal available");
            v.click("核对补给");
        });
        act("undo",v->{v.require("确认补给 4 银");photo("meal-small");v.click("返回修改");});
        act("no early payment",v->{check(v.c.company.parole.offer(v.c,selected).ticket()==stale,"paid on review");v.click("核对补给");});
        sign("确认补给 4 银",v->{
            check(v.c.gold==previous.gold-Parole.MEAL&&v.c.cargo[0]==previous.cargo[0]-1&&
                v.c.honour.total(v.c)==previous.honour.total(previous)&&v.c.company.prisoners==3&&
                v.c.company.parole.offer(v.c,selected).join(),"wrong meal charge");
            v.button("暂不可用");
        });
        size(true,true);stage(Stage.SHORT);
        act("after 47h",v->{v.require("已补给，还须等 1 小时");v.button("暂不可用");photo("wait-small-serif");});
        stage(Stage.REFUSE);
        act("refusal",v->{v.require("不愿入伍，仍可宽释或交换");v.button("暂不可用");photo("refusal-small-serif");});
        size(false,false);stage(Stage.ADMIT);
        act("agreement",v->{check(number(page(v),"id")==selected,"changed candidate");v.click("核对入伍");});
        act("costs",v->{v.require("确认入伍 10 银");photo("agreement");});
        stage(Stage.CHANGE);
        act("price changed",v->{check(v.find("确认入伍 10 银")==null,"obsolete confirmation");v.click("核对入伍");});
        sign("确认入伍 10 银",v->{
            member=v.c.company.parole.last;
            var m=v.c.roster.get(v.c,member);
            check(m!=null&&m.name.equals(name)&&m.member<0&&m.role==0&&m.fights==0&&m.study()==0&&
                m.source.contains(previous.company.parole.offer(previous,selected).person().origin()),"identity mismatch");
            check(v.c.count()==previous.count()+1&&v.c.gold==previous.gold-Parole.SIGN&&
                v.c.wages()==previous.company.parole.offer(previous,selected).pay()&&
                v.c.company.prisoners==2&&v.c.company.parole.entered==1&&v.c.renown==previous.renown&&
                v.c.honour.total(v.c)==previous.honour.total(previous)&&v.c.company.pardoned==0&&v.c.company.ransomed==0,
                "wrong rewards");
            v.button("查看军籍");
        });
        act("view roll",v->{photo("enlisted");v.click("查看军籍");});
        act("identity",v->{
            var soldier=(Soldier)read("ConversationActor","current");
            var m=v.c.roster.get(v.c,member);
            check(number(read(v.map,"army"),"selected")==member&&soldier!=null&&soldier.getId()==-16400&&
                soldier.visage()==m.visage(v.c)&&soldier.comrade()<0&&soldier.unitClass()==0,"wrong volunteer portrait");
            photo("militia");
        });
        stage(Stage.REOPEN);
        act("replay meal",v->{previous=v.c;Net.send("parole",selected,stale);});
        waitFor("stale order",v->{
            if(previous==v.c)return false;
            check(v.c.gold==previous.gold&&v.c.cargo[0]==previous.cargo[0]&&v.c.count()==4&&
                v.c.company.prisoners==2&&v.c.roster.get(v.c,member).name.equals(name),"replayed after reload");
            v.click("伤兵俘虏");return true;
        });
        act("pardon",v->v.click("宽释俘虏"));
        act("max",v->v.click("最多"));
        act("review remaining",v->v.click("核对宽释"));
        sign("确认宽释 2 人",v->check(v.c.company.pardoned==2&&v.c.company.prisoners==0&&
            v.c.company.parole.entries().isEmpty()&&v.c.count()==4,"pardoned a recruit"));
        act("return",v->press(v.map,GLFW_KEY_B));
        stage(Stage.RESTORE);
        act("original",v->check(receipts==3&&invalid==1&&loads==8&&v.c.count()==3&&
            v.c.company.prisoners==0&&v.c.company.parole.entered==0&&v.c.battles==0,"incomplete restoration"));
    }
    static void tick(Minecraft mc){
        run(mc,"parole",SurveyParole::plan,()->"loads="+loads+" receipts="+receipts+" member="+member+" invalid="+invalid);
    }
}
