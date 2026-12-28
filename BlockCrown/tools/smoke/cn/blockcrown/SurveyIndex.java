package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.util.List;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static org.lwjgl.glfw.GLFW.*;

/** No commands should be dispatched by the B-page index, even when it opens
 * a paid branch preview, points to a posting, or is closed during a refresh. */
final class SurveyIndex {
    private static CompoundTag opening;
    private static volatile String failure;
    private static volatile int loads;
    private static Campaign previous;
    private static String roster;
    private static int picks,silver,xp;
    private static void prepare(Campaign c){
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        c.xp=300;c.cargo[0]=25;c.gold=1500;c.renown=100;c.sites.get(1).recruits=20;
        c.command("hire",18,0);
        for(int i=4;i<=8;i++)c.command("promote",i,i==4||i==7?1:i==6?3:2);
        for(int i=0;i<3;i++){
            c.roster.field(new int[]{4,5,6,7,8},new int[0],new int[]{1,1,1,1,1});
            c.roll.operationLoss(c,true,new int[4],0);c.battles++;
        }
        for(int i=7;i<=8;i++){
            int site=i==7?1:12;
            c.setFoot(Realm.PLACES[site].bx(),Realm.PLACES[site].bz(),true);
            var s=c.sites.get(site);s.lord=Dominion.HOLDER;s.watch=new int[4];
            c.command("post",i,1);
            check(c.roster.get(c,i).status==Roster.POSTED,"missing garrison");
        }
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        check(c.count()==19&&c.roster.people(c).size()==19,"wrong company size");
    }
    private static void stage(ServerPlayer p,boolean restore){
        try{
            var server=p.getServer();
            check(server!=null&&"index".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a disposable survey world");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.paused&&data.state.seed==143748L&&data.state.encounter<0&&
                !data.state.mission.active(),"unsafe survey context");
            if(!restore){
                check(data.state.battles==0&&data.state.count()==3,"fresh save required");
                opening=data.save(new CompoundTag());
            }else check(data.state.gold==silver&&data.state.xp==xp&&
                Net.JSON.toJson(data.state.roster).equals(roster),"preview changed server");
            var copy=CampaignData.load(opening.copy());
            if(!restore)prepare(copy.state);
            var saved=CampaignData.load(copy.save(new CompoundTag()));
            check(saved.state.roster.valid(saved.state),"invalid roster");
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),saved);
            check(CampaignData.get(p)==saved,"failed to install");
            saved.setDirty();loads++;Net.sendView(p,saved.state,0);
        }catch(AssertionError|RuntimeException e){failure=e.toString();}
    }
    private static void state(boolean restore){
        act(restore?"restore":"stage",v->{previous=v.c;SurveyTowns.drive(v.mc,p->stage(p,restore));});
        waitFor("receive",v->{check(failure==null,failure);return previous!=v.c;});
    }
    private static Object army(View v){return read(v.map,"army");}
    private static Object index(View v){return read(army(v),"index");}
    private static int sizeOf(Object obj,String field){return ((List<?>)read(obj,field)).size();}
    private static void pick(View v,int id){v.click(v.c.roster.get(v.c,id).name);picks++;}
    private static void find(View v){v.click(v.map.width<468?"筛兵":"兵员筛选");}
    private static void identity(View v,int id,int section){
        var panel=army(v);var card=read(panel,"barracks");
        check(!(boolean)read(index(v),"open")&&number(panel,"selected")==id&&number(panel,"page")==(
            v.c.roster.get(v.c,id).status==Roster.POSTED?4:0),"wrong roster "+id);
        check(section==0?number(card,"id")==0:number(card,"section")==section&&number(card,"id")==id,
            "wrong destination "+id);
        check(v.c.gold==silver&&v.c.xp==xp&&Net.JSON.toJson(v.c.roster).equals(roster),"preview changed data");
    }
    private static void plan(){
        loads=picks=0;opening=null;failure=null;
        size(true,false);state(false);
        act("army",v->{silver=v.c.gold;xp=v.c.xp;roster=Net.JSON.toJson(v.c.roster);press(v.map,GLFW_KEY_B);});
        act("index",v->{check(sizeOf(army(v),"men")==19,"duplicate garrison");find(v);});
        act("page",v->{check(sizeOf(index(v),"list")==19,"wrong total");photo("team-small");v.click("下一页");});
        act("next",v->{check(number(index(v),"selected")!=1,"page did not move");v.click("上一页");});
        act("wishes",v->v.click("志愿"));
        act("cavalry",v->v.click("愿当骑兵"));
        act("pick recruit",v->{check(sizeOf(index(v),"list")==1,"wrong wish filter");photo("wish-small");pick(v,1);});
        act("rider route",v->{
            identity(v,1,2);check(number(read(army(v),"barracks"),"branch")==3,"lost branch");v.click("返回名册");
        });
        act("reopen",SurveyIndex::find);
        act("trainees",v->v.click("晋升"));
        act("bow",v->v.click("升射手"));
        act("choose archer",v->{check(sizeOf(index(v),"list")==16,"missing trainees");pick(v,3);});
        act("archer route",v->{
            identity(v,3,2);check(number(read(army(v),"barracks"),"branch")==2,"wrong arm");v.click("返回名册");
        });
        size(true,true);
        act("reopen serif",SurveyIndex::find);
        act("advanced",v->v.click("待专修"));
        act("study",v->{check(sizeOf(index(v),"list")==3,"reserve counted");photo("advanced-small-serif");pick(v,5);});
        act("specialty page",v->{identity(v,5,3);v.click("返回名册");});
        size(false,false);
        act("large",SurveyIndex::find);
        act("posting",v->v.click("驻防"));
        act("both",v->{check(sizeOf(index(v),"list")==2,"post count");photo("garrisons");v.click("下一处");});
        act("first place",v->{check(sizeOf(index(v),"list")==1,"first garrison");pick(v,7);});
        act("first record",v->{identity(v,7,0);v.button("召回队中");find(v);});
        act("second place",v->press(v.map,GLFW_KEY_RIGHT));
        act("away",v->{check(sizeOf(index(v),"list")==1,"second garrison");pick(v,8);});
        act("remote record",v->{identity(v,8,0);photo("stationed");find(v);});
        act("filter back",v->v.click("本队"));
        act("neutral",v->{check(sizeOf(index(v),"list")==19,"posted troops duplicated");photo("team");v.click("返回");});
        act("close",v->press(v.map,GLFW_KEY_B));
        state(true);
        act("original",v->check(loads==2&&picks==5&&v.c.count()==3&&v.c.battles==0,"restore"));
    }
    static void tick(Minecraft mc){
        run(mc,"index",SurveyIndex::plan,()->"loads="+loads+" picks="+picks);
    }
}
