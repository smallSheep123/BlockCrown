package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import java.util.Arrays;
import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.Professions.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.lwjgl.glfw.GLFW.*;

/** Seal both paths of every profession through the real book and server,
 * then compare receipts, financial state and a clean restore. */
final class SurveyProfessions {
    private enum Stage { LEGACY, TRAINED, RESTORE, OPENING }
    private static CompoundTag opening;
    private static Campaign before;
    private static volatile String fault;
    private static volatile int loads,corrupt;
    private static int seals,locks,turns,pages;

    private static void compare(Campaign a,Campaign b,int chosen,int pick){
        check(a.gold==b.gold&&a.xp==b.xp&&a.battles==b.battles&&Arrays.equals(a.cargo,b.cargo)&&
            Arrays.equals(a.troops,b.troops)&&Arrays.equals(a.gear.own,b.gear.own)&&b.professions.valid(b),"practice changed company");
        for(int k=0;k<4;k++)check(a.professions.points(k)==b.professions.points(k)&&
            b.professions.selected(k)==(k==chosen?pick:a.professions.selected(k))&&
            a.talents.selected(k)==b.talents.selected(k),"wrong branch "+k);
    }
    private static CampaignData fixture(boolean trained){
        var tag=opening.copy();
        var root=JsonParser.parseString(new String(tag.getByteArray("state"),UTF_8)).getAsJsonObject();
        if(trained){
            int day=6;
            root.addProperty("time",(day-1)*Campaign.PER_DAY+60);
            var p=root.getAsJsonObject("professions");
            for(int k=0;k<4;k++){
                p.getAsJsonArray("earned").set(k,new JsonPrimitive(20+k));
                p.getAsJsonArray("days").set(k,new JsonPrimitive(day));
                p.getAsJsonArray("credited").set(k,new JsonPrimitive(2+k));
            }
        }else{
            var p=root.getAsJsonObject("professions");
            p.getAsJsonArray("chosen").set(1,new JsonPrimitive(2));
            tag.putByteArray("state",root.toString().getBytes(UTF_8));
            try{CampaignData.load(tag);throw new AssertionError("unearned seal");}
            catch(IllegalArgumentException expected){corrupt++;}
            root.remove("professions");
        }
        tag.putByteArray("state",root.toString().getBytes(UTF_8));
        return CampaignData.load(tag);
    }
    private static void server(ServerPlayer p,Stage stage){
        try{
            var server=p.getServer();
            check(server!=null&&"professions".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a disposable survey world");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.paused&&data.state.seed==143748L&&data.state.encounter<0&&
                !data.state.mission.active(),"unexpected ledger");
            if(opening==null){
                check(stage==Stage.LEGACY&&data.state.battles==0,"not a new survey campaign");
                opening=data.save(new CompoundTag());
            }
            var prepared=switch(stage){
                case LEGACY -> fixture(false);
                case TRAINED -> fixture(true);
                case OPENING -> CampaignData.load(opening.copy());
                case RESTORE -> CampaignData.load(data.save(new CompoundTag()));
            };
            var saved=CampaignData.load(prepared.save(new CompoundTag()));
            compare(prepared.state,saved.state,-1,0);
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),saved);
            check(CampaignData.get(p)==saved,"scratch save did not reopen");
            saved.setDirty();loads++;Net.sendView(p,saved.state,0);
        }catch(AssertionError|RuntimeException e){fault=e.toString();}
    }
    private static void load(Stage stage){
        act("server "+stage,v->{before=v.c;SurveyTowns.drive(v.mc,p->server(p,stage));});
        waitFor("snapshot "+stage,v->{
            check(fault==null,fault);
            if(v.c==before)return false;
            if(stage==Stage.RESTORE||stage==Stage.LEGACY)compare(before,v.c,-1,0);
            if(stage==Stage.OPENING)check(v.c.battles==0&&!v.c.professions.available(),"did not restore initial save");
            return true;
        });
    }

    private static Object book(View v){
        check(tab(v.map,"TALENTS"),"wrong tab");v.require("主角成长");return read(v.map,"talents");
    }
    private static void where(View v,int k,int choice){
        Object b=book(v);
        check((boolean)read(b,"fieldWork"),"wrong book");
        check(number(b,"track")==k&&number(b,"choice")==choice,"wrong skill page "+k+"/"+choice);
    }
    private static void turn(int k,boolean wheel){
        act("next skill "+name(k),v->{
            if(wheel)check(v.map.mouseScrolled(v.panel.x()+6,v.panel.y()+40,-1),"scroll missed");
            else press(v.map,GLFW_KEY_RIGHT);
            turns++;
        });
        act("turn "+name(k),v->where(v,k,0));
    }
    private static void readPages(int k,int choice,String picture){
        StringBuilder text=new StringBuilder();
        waitFor("read "+name(k)+" "+choice,v->{
            where(v,k,choice);
            Object page=book(v);
            int x=number(page,"start")+2,y=number(page,"top")+16;
            if(text.length()==0&&picture!=null)photo(picture);
            for(var i:v.ink)if(i.box().x()>=x&&i.box().y()>=y&&i.box().y()<number(page,"end")-20)text.append(i.text());
            if(v.find("下页")!=null){
                check(v.find("确认专长")==null,"early commitment");
                v.click("下页");pages++;return false;
            }
            String all=text.toString().replaceAll("\\s+","");
            if(choice==0){
                check(!all.contains("·")&&all.contains("熟练度"+v.c.professions.points(k)+"点")&&all.contains("今日已得"+v.c.professions.today(v.c,k)+"点熟练度")&&all.contains(new String[]{"全队载货上限","每名伤员诊金","每次修墙","当面谈判"}[k])&&all.contains("可选一项专长"),"missing progress "+all);
                if(k==PARLEY)check(all.contains("同一位领主、同一件事，初次谈成得4点")&&
                    all.contains("不足28天，再谈成不计")&&all.contains("相隔28至55天得2点，满56天得4点")&&
                    all.contains("谈崩另算，每28天最多得1点")&&all.contains("算另一件事"),"parley schedule "+all);
            }else{
                check(all.contains(name(k,choice))&&all.contains(name(k,3-choice))&&all.contains("放弃")&&
                    (v.c.professions.selected(k)>0||all.contains("永久选定")&&all.contains("装备不变")),
                    "truncated choice "+all);
            }
            return true;
        });
    }
    private static void select(int k,int pick,String tag){
        readPages(k,0,tag);
        act("inspect "+name(k,pick),v->{
            before=v.c;
            check(before.professions.ready(k),"no offer "+k);
            v.click(name(k,pick));
        });
        readPages(k,pick,tag+"-offer");
        act("confirm "+name(k,pick),v->{
            compare(before,v.c,-1,0);
            var box=v.button("确认专长");
            box.hit(v.map);box.hit(v.map);
        });
        waitFor("receipt "+name(k,pick),v->{
            if(v.c==before||v.c.professions.selected(k)==0)return false;
            where(v,k,0);compare(before,v.c,k,pick);
            check(v.c.chronicle.pages.size()==before.chronicle.pages.size()+1,"missing or double chronicle");
            v.require(name(k,pick)+"（已选）");
            photo(tag+"-chosen");seals++;
            check(!v.c.chronicle.pages.get(0).answer.isEmpty(),"missing witness");
            trace("PRACTICE_CHOICE skill="+k+" pick="+pick+" xp="+v.c.xp+" points="+v.c.professions.points(k));
            before=v.c;v.click(name(k,3-pick)+"（放弃）");return true;
        });
        readPages(k,3-pick,null);
        act("no respec "+k,v->{
            compare(before,v.c,-1,0);check(v.find("确认专长")==null,"moved a permanent choice");
            v.require("已放弃");v.click("返回");locks++;
        });
    }

    private static void plan(){
        fault=null;before=null;opening=null;loads=corrupt=seals=locks=turns=pages=0;
        size(true,false);load(Stage.LEGACY);
        act("open wardrobe",v->press(v.map,GLFW_KEY_I));
        act("growth",v->v.click("成长"));
        act("first visit",v->v.click("实务"));
        act("locked",v->{where(v,TRADE,0);photo("opening");v.click(name(TRADE,1));});
        readPages(TRADE,1,null);
        act("not earned",v->{v.require("还差 20 点");check(v.find("确认专长")==null,"early");v.click("返回");locks++;});
        for(int pick=1;pick<=2;pick++){
            final int path=pick;
            load(Stage.TRAINED);
            if(path==1){
                act("check first contract",v->v.click(name(TRADE,1)));readPages(TRADE,1,null);
                act("switch",v->{var stale=v.button("确认专长");v.click("武艺");stale.hit(v.map);});
                act("old choice ignored",v->{check(v.c.professions.ready(TRADE),"stale confirm");v.click("实务");locks++;});
            }else turn(TRADE,false);
            for(int i=0;i<4;i++){
                if(i>0)turn(i,i%2==0);
                size(i==0||i==2||i==PARLEY&&path==1,i==1||i==2||i==PARLEY&&path==1);
                select(i,path,new String[]{"pack","ward","works","parley"}[i]+"-"+path);
            }
            load(Stage.RESTORE);
            act("check live effects",v->{
                var p=v.c.professions;
                check(!p.available()&&p.pack()==(path==1?12:4)&&p.doctor()==(path==1?5:7)&&
                    p.repair()==(path==1?25:40)&&p.influence(true)==(path==1?6:2),"effects");
                photo("reload-"+path);
            });
        }
        act("done",v->{check(seals==8&&locks==10&&corrupt==1&&pages>0,"incomplete");v.click("行装");});
        act("back to map",v->press(v.map,GLFW_KEY_I));
        load(Stage.OPENING);
    }
    static void tick(Minecraft mc){
        run(mc,"professions",SurveyProfessions::plan,()->"seals="+seals+" locks="+locks+" loads="+loads+
            " rejects="+corrupt+" turns="+turns+" pages="+pages);
    }
}
