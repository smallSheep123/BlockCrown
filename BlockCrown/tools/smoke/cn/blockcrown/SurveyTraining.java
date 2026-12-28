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
import static cn.blockcrown.sim.TrainingRoll.*;
import java.util.List;
import static org.lwjgl.glfw.GLFW.*;

/** Verify real hire and named orders, including a stale review and a repeated click. */
final class SurveyTraining {
    private enum Stage { SETUP, CHANGED, RELOAD, RESTORE }
    private static int receipts,faces;
    private static volatile int loads;
    private static volatile String failure;
    private static CompoundTag initial;
    private static ListTag inventory;
    private static Campaign prior;
    private static Offer quote;
    private static final List<Integer> PICK=List.of(5,7,8,6,9);
    private static void install(ServerPlayer p,Stage scene){
        try{
            var server=p.getServer();
            check(server!=null&&"training".equals(System.getProperty("blockcrown.survey"))&&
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
            var copy=CampaignData.load(scene==Stage.RESTORE?initial.copy():data.save(new CompoundTag()));
            if(scene==Stage.SETUP)arrange(copy.state);
            if(scene==Stage.CHANGED)copy.state.xp--;
            var saved=CampaignData.load(copy.save(new CompoundTag()));
            check(Net.JSON.toJson(copy.state.lineup).equals(Net.JSON.toJson(saved.state.lineup))&&
                Net.JSON.toJson(copy.state.roster).equals(Net.JSON.toJson(saved.state.roster))&&
                saved.state.lineup.valid()&&saved.state.roster.valid(saved.state)&&
                saved.state.gold==copy.state.gold&&saved.state.xp==copy.state.xp,"save changed soldier or fees");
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
            prior=v.c;var button=v.button(label);
            button.hit(v.map);button.hit(v.map);
        });
        waitFor("receipt "+label,v->{
            if(prior==v.c)return false;
            check(v.c.lineup.leader(Lineup.FOOT)==4&&v.c.roster.valid(v.c)&&v.c.lineup.valid(),"roster or commission invalid");
            after.accept(v);receipts++;return true;
        });
    }
    private static void arrange(Campaign c){
        c.gold=680;c.xp=206;c.morale=73;c.battles=5;
        c.troops[0]=13;c.company.contracts=9;c.company.issued=9;
        var m=c.roster.get(c,4);
        m.fights=m.together=5;m.lastBattle=c.day();
        c.command("lineup",4,c.lineup.ticket(Lineup.FOOT,Lineup.WALL));
        var levy=c.roster.get(c,5);
        c.command("soldier",5,Barracks.ticket(c,levy,Barracks.PLAIN));
        check(roll(c).size()==13&&c.lineup.leader(Lineup.FOOT)==4&&levy.fitting()==Barracks.PLAIN&&
              c.company.uses(3)&&c.hirePrice()==10,"wrong training fixture");
    }
    private static Object book(View v){
        var army=read(v.map,"army");var training=read(army,"training");
        check(tab(v.map,"ARMY")&&number(army,"page")==1&&number(training,"role")!=0,"closed training book");
        return training;
    }
    private static void choose(View v,int id){
        var m=v.c.roster.get(v.c,id);
        var found=v.ink.stream().filter(i->i.text().startsWith(m.name+"，")||i.text().equals(m.name)).toList();
        check(found.size()==1,"missing candidate "+id+" "+m.name+" in "+v.ink);v.click(found.get(0).text());
    }
    private static void selected(View v,List<Integer> ids){
        check(ids.equals(read(book(v),"selected")),"wrong names "+read(book(v),"selected"));
    }
    private static void preview(View v,List<Integer> ids,int to){
        selected(v,ids);quote=offer(v.c,to,ids);
        check(quote.available()&&quote.equals(read(book(v),"q")),"different costs");
        v.require("日饷 "+v.c.wages()+" 银 → "+quote.wages()+" 银");v.click("核对名单");
    }
    private static void changed(View v,List<Integer> ids,int to){
        check(v.c.gold==prior.gold-quote.silver()&&v.c.xp==prior.xp-quote.xp()&&v.c.wages()==quote.wages()&&
            v.c.trained==prior.trained+ids.size()&&v.c.count()==prior.count()&&v.c.capacity()==prior.capacity()+quote.load()&&
            v.c.morale==prior.morale+quote.spirit(),"wrong price, experience, pay, morale or number");
        for(var m:v.c.roster.people(v.c)){
            var old=prior.roster.get(prior,m.id);
            check(m.role==(ids.contains(m.id)?to:old.role)&&m.visage(v.c)==old.visage(prior)&&m.fights==old.fights,
                "identity switched "+m.id);
        }
        check((boolean)read(book(v),"complete"),"missing receipt");
    }
    private static void plan(){
        initial=null;failure=null;receipts=loads=faces=0;
        size(false,false);stage(Stage.SETUP);
        act("open B",v->press(v.map,GLFW_KEY_B));
        sign("征 1 人，付 10 银",v->check(v.c.count()==14&&v.c.gold==670&&v.c.roster.get(v.c,14).origin==0&&
            v.c.sites.get(0).recruits==prior.sites.get(0).recruits-1,"double hire"));
        act("recruit",v->{photo("recruit");v.click("征兵升级");});
        size(true,false);
        act("branch",v->{prior=v.c;v.click("查看骑兵");});
        act("named",v->{check(v.c==prior,"review performed a promotion");v.click("按名晋升");});
        act("leader blocked",v->{selected(v,List.of());choose(v,4);});
        act("other candidate",v->{selected(v,List.of());choose(v,5);});
        act("first page",v->{selected(v,List.of(5));choose(v,7);});
        act("scroll",v->press(v.map,GLFW_KEY_DOWN));
        act("second page",v->{check(number(book(v),"page")==1,"no page turn");choose(v,8);});
        act("pick five",v->{selected(v,List.of(5,7,8));v.click("补至5人");});
        act("five names",v->{photo("list-small");preview(v,PICK,3);});
        act("cost cap",v->{check(v.c.gold==670&&v.c.xp==206&&quote.uniforms()==1,"early charge");
            v.button("确认晋升 5 人");photo("terms-small");});
        stage(Stage.CHANGED);
        act("reprice",v->{check(v.c.xp==205&&v.c.gold==670&&v.c.trained==0&&v.find("确认晋升 5 人")==null,"stale offer");
            preview(v,PICK,3);});
        act("no charge on cancel",v->v.click("返回修改"));
        size(true,true);
        act("renew",v->{check(v.c.trained==0&&v.c.xp==205,"modified on review");preview(v,PICK,3);});
        act("serif",v->{v.require("1 人改随队领装");photo("terms-small-serif");});
        size(false,false);
        act("uniform",v->{
            var preview=(Soldier)read("ConversationActor","current");var old=v.c.roster.get(v.c,5);
            check(preview!=null&&preview.getId()==-16400&&preview.visage()==old.visage(v.c)&&preview.unitClass()==3&&
                preview.equipped()&&old.role==0&&!old.issued(v.c),"role or preview changed");faces++;photo("terms");
        });
        sign("确认晋升 5 人",v->changed(v,PICK,3));
        act("completed",v->{photo("receipt");v.click("继续点名");});
        act("foot",v->v.click("步兵"));
        act("wish",v->choose(v,2));
        act("wish terms",v->{preview(v,List.of(2),1);check(quote.spirit()==3,"missing named wish");});
        sign("确认晋升 1 人",v->changed(v,List.of(2),1));
        act("follow",v->{photo("wish");v.click(v.c.roster.get(v.c,2).name+"（步兵）");});
        act("army profile",v->{
            check(number(read(v.map,"army"),"selected")==2&&v.c.roll.cohort.role[1]==1,"wrong selected soldier");
            press(v.map,GLFW_KEY_B);
        });
        stage(Stage.RELOAD);
        act("persist",v->check(v.c.trained==6&&v.c.troops[3]==5&&v.c.troops[1]==1&&v.c.morale==76&&
            v.c.lineup.leading(v.c,Lineup.FOOT).id==4&&v.c.roster.get(v.c,5).issued(v.c),"broken campaign"));
        stage(Stage.RESTORE);
        act("restore",v->check(receipts==3&&loads==4&&v.c.trained==0&&v.c.battles==0&&v.c.count()==3,"restore"));
    }
    static void tick(Minecraft mc){
        run(mc,"training",SurveyTraining::plan,()->"loads="+loads+" receipts="+receipts+" portraits="+faces);
    }
}
