package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.MusterRoll.*;
import static org.lwjgl.glfw.GLFW.*;

/** J retirement, a second oath and P's real parley controls, including the
 * acknowledgement packet. Read one conversation across an NBT reload. */
final class SurveyOaths {
    private static volatile String fault;
    private static volatile int loads;
    private static int signs,seen;
    private static CompoundTag start;
    private static Campaign before;
    private static void restore(ServerPlayer p,boolean opening,Consumer<Campaign> change){
        try{
            var server=p.getServer();
            check(server!=null&&"oaths".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"outside survey");
            var data=CampaignData.get(p);
            check(data.state.paused&&data.state.seed==143748L&&!data.state.mission.active(),"unexpected state");
            if(start==null)start=data.save(new CompoundTag());
            var stage=CampaignData.load(opening?start.copy():data.save(new CompoundTag()));
            Campaign c=stage.state;change.accept(c);
            var loaded=CampaignData.load(stage.save(new CompoundTag()));Campaign d=loaded.state;
            check(c.career.realm==d.career.realm&&OathsStage.heard(c)==OathsStage.heard(d)&&
                c.compact.standing[0]==d.compact.standing[0]&&c.encounter==d.encounter,"lost allegiance");
            if(c.encounter>=0)check(java.util.Arrays.equals(Council.page(c,Relations.FIELD).lines(),
                Council.page(d,Relations.FIELD).lines()),"greeting drift");
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),loaded);
            check(CampaignData.get(p)==loaded,"wrong data");
            loaded.setDirty();loads++;Net.sendView(p,d,0);
        }catch(RuntimeException|AssertionError ex){fault=ex.toString();}
    }
    private static void stage(String title,boolean opening,Consumer<Campaign> change){
        act("setup "+title,v->{before=v.c;SurveyTowns.drive(v.mc,p->restore(p,opening,change));});
        waitFor(title,v->{check(fault==null,fault);return before!=v.c;});
    }
    private static void job(){
        act("open J",v->{if(!tab(v.map,"SERVICE"))press(v.map,GLFW_KEY_J);});
    }
    private static void leave(String tag){
        job();
        act("retire",v->{v.click("退役");photo(tag+"-before");});
        act("confirm",v->{before=v.c;v.click("确认退役");});
        waitFor("farewell",v->{
            if(v.c==before||!tab(v.map,"REALM"))return false;
            check(v.c.career.realm==Dominion.FREE&&read(v.council,"receipt")!=null,"no release");
            v.require("卸甲离营");photo(tag+"-farewell");v.click("军役");return true;
        });
    }
    private static void join(int action,String tag){
        job();
        act("apply",v->{before=v.c;v.option("向银杉王廷报名").hit(v.map);});
        waitFor("read papers",v->{
            if(v.c==before||!tab(v.map,"REALM"))return false;
            check(v.c.career.realm==Dominion.FREE&&Council.page(v.c,OATH).title().equals("换号衣"),"joined without asking");
            v.require("换号衣");
            if(number(v.council,"leaf")==0)photo(tag+"-question");
            if(v.find("下页")!=null){v.click("下页");return false;}
            for(var row:v.ink)if(row.text().startsWith("答复 ")){v.click(row.text());break;}
            return true;
        });
        act("request answer",v->v.option(action==6?"想好了，写吧":"我再想想").hit(v.map));
        waitFor("check offer",v->{
            if(!"CHECK".equals(read(v.council,"view").toString()))return false;
            var o=(Stories.Option)read(v.council,"review");
            check((o.packet()&31)==action&&o.available(),"wrong option");
            if(action==6)check(o.hint().contains("赤岭侯国声誉 −40")&&o.hint().contains("清零"),"hidden penalty");
            if(v.find("下页")!=null){v.click("下页");return false;}
            photo(tag+"-terms");before=v.c;v.click("确认执行");return true;
        });
        waitFor("acknowledged",v->{
            if(before==v.c||read(v.council,"receipt")==null)return false;
            var page=(Council.Sheet)read(v.council,"receipt");
            String msg=String.join("/",page.lines());
            check(v.c.career.realm==(action==6?2:Dominion.FREE)&&
                v.c.compact.standing[0]-before.compact.standing[0]==(action==6?-40:0)&&
                v.c.compact.kept==(action==6?0:before.compact.kept)&&
                msg.contains(action==6?"旧号衣":"册子又不会跑"),"wrong oath "+msg);
            trace("OATHS_INK "+tag+" standing="+v.c.compact.standing[0]+" kept="+v.c.compact.kept+" reply="+msg);
            signs++;photo(tag+"-reply");v.click("军役");return true;
        });
    }
    private static void field(boolean first){
        stage("meet",false,OathsStage::meet);
        act("ask for a parley",v->{
            check(OathsStage.heard(v.c)!=first,"viewing the map counted as a conversation");
            v.click("先说句话");
        });
        waitFor("greeting",v->{
            if(!OathsStage.heard(v.c))return false;
            if(!(boolean)read(v.people,"field"))return false;
            String words=String.join(" ",Council.page(v.c,Relations.FIELD).lines());
            check(words.contains(OathsStage.expected())==first,"recognition "+words);
            photo(first?"field":"again");seen++;
            trace("OATHS_GREET first="+first+" text="+words);
            return true;
        });
        if(first){
            stage("reload conversation",false,c->{});
            act("opening held",v->{
                check(OathsStage.heard(v.c)&&(boolean)read(v.people,"field")&&
                    String.join(" ",Council.page(v.c,Relations.FIELD).lines()).contains(OathsStage.expected()),"forgot mid-talk");
            });
        }
        act("leave talk",v->v.click("返回"));
        act("ride on",v->v.click("撤离"));
        waitFor("clear road",v->v.c.encounter<0);
    }
    private static void plan(){
        start=null;loads=signs=seen=0;fault=null;
        size(false,false);
        stage("first post",true,c->{
            c.command("oath",0,0);
            var oath=java.util.Arrays.stream(Council.page(c,OATH).options()).filter(o->(o.packet()&31)==1).findFirst().orElseThrow();
            c.command("council",OATH,oath.packet());
            check(c.career.realm==0&&c.career.rank==1&&c.domain.hostile(0,2),"oath");
            c.compact.kept=4;c.gold=800;
        });
        leave("camp");
        stage("next morning",false,c->{c.time+=Campaign.PER_DAY;travel(c,8);});
        size(true,true);join(7,"think");
        stage("declined",false,c->check(c.career.realm==Dominion.FREE&&c.compact.kept==4,"imposed oath"));
        size(false,false);join(6,"accept");
        field(true);field(false);
        stage("opening",true,c->check(c.career.realm==Dominion.FREE&&signs==2&&seen==2,"did not reset"));
    }
    static void tick(Minecraft mc){run(mc,"oaths",SurveyOaths::plan,()->"loads="+loads+" signs="+signs+" greetings="+seen);}
}
