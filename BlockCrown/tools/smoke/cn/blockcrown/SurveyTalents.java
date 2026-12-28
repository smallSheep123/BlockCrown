package cn.blockcrown;

import cn.blockcrown.sim.*;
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
import static cn.blockcrown.sim.Talents.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.lwjgl.glfw.GLFW.*;

/** The development server supplies hit and movement witnesses. All decisions
 * are clicks in the real book, including a rapid double click on each seal. */
final class SurveyTalents {
    private enum Stage { LEGACY, VETERAN, RESTORE, OPENING }
    private static CompoundTag opening;
    private static Campaign before;
    private static volatile String fault;
    private static volatile int loads,corrupt;
    private static int seals,locks,turns,pages;

    private static void resources(Campaign a,Campaign b){
        check(a.xp==b.xp&&a.gold==b.gold&&a.trained==b.trained&&Arrays.equals(a.troops,b.troops)&&
            a.gear.color==b.gear.color&&a.gear.visage==b.gear.visage&&Arrays.equals(a.gear.own,b.gear.own)&&
            Arrays.equals(a.gear.worn,b.gear.worn),"growth changed company finances or equipment");
    }
    private static void compare(Campaign a,Campaign b,int chosen,int pick){
        resources(a,b);
        check(b.talents.valid()&&a.battles==b.battles&&a.talents.distance()==b.talents.distance()&&
            a.talents.lastDay()==b.talents.lastDay(),"ledger changed between views");
        for(int k=0;k<COUNT;k++){
            check(a.talents.points(k)==b.talents.points(k)&&a.talents.lastGain(k)==b.talents.lastGain(k)&&
                b.talents.selected(k)==(k==chosen?pick:a.talents.selected(k)),"unexpected growth "+name(k));
        }
    }
    private static void reject(CompoundTag data){
        try{CampaignData.load(data);throw new AssertionError("accepted a damaged growth ledger");}
        catch(IllegalArgumentException expected){corrupt++;}
    }
    private static CampaignData previous(){
        var tag=opening.copy();
        var root=JsonParser.parseString(new String(tag.getByteArray("state"),UTF_8)).getAsJsonObject();
        root.getAsJsonObject("talents").getAsJsonArray("chosen").set(BOW,new JsonPrimitive(2));
        tag.putByteArray("state",root.toString().getBytes(UTF_8));reject(tag);
        root.remove("talents");
        tag.putByteArray("state",root.toString().getBytes(UTF_8));reject(tag);
        tag.putInt("version",4);
        var migrated=CampaignData.load(tag);
        check(migrated.isDirty()&&!migrated.state.talents.available(),"not a converted v4 save");
        return migrated;
    }
    private static void prepare(Campaign c){
        int enemy=-1;
        for(int i=0;i<c.parties.size();i++){
            var p=c.parties.get(i);
            if(p.kind==1&&p.count>0){enemy=i;break;}
        }
        check(enemy>=0&&c.battles==0,"no opposing party");
        for(int i=0;i<4;i++){
            var fight=new Sortie();
            for(int target=0;target<3;target++){
                check(fight.hit(BLADE,100+target,10,2,5)&&fight.hit(BOW,200+target,20,RANGE,5)&&
                    fight.hit(RIDE,300+target,30,2,5),"invalid field evidence");
            }
            c.encounter=enemy;
            c.talents.settle(c,fight,new FieldDeeds(3,3,3,0,-1,-1));
            c.battles++;c.encounter=-1;
        }
        c.paused=false;
        for(int i=0;i<PER_ACTION*need(SPECIAL)+27;i++){c.time++;c.talents.march(c,1);}
        c.paused=true;
        for(int k=0;k<COUNT;k++)check(c.talents.ready(k),"locked skill "+name(k));
        c.xp=31;
    }
    private static void server(ServerPlayer p,Stage stage){
        try{
            var server=p.getServer();
            check(server!=null&&"talents".equals(System.getProperty("blockcrown.survey"))&&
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
                case LEGACY -> previous();
                case VETERAN,OPENING -> CampaignData.load(opening.copy());
                case RESTORE -> CampaignData.load(data.save(new CompoundTag()));
            };
            if(stage==Stage.VETERAN)prepare(prepared.state);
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
            if(stage==Stage.OPENING)check(v.c.battles==0&&!v.c.talents.available(),"did not restore initial save");
            return true;
        });
    }
    private static Object book(View v){
        check(tab(v.map,"TALENTS"),"wrong tab");v.require("主角成长");return read(v.map,"talents");
    }
    private static void where(View v,int k,int choice){
        Object b=book(v);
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
                check(!all.contains("·")&&all.contains("熟练度"+v.c.talents.points(k)+"点")&&all.contains("再得"+(need(v.c.talents.level(k)+1)-v.c.talents.points(k))+"点升阶")&&all.contains("部队经验"+v.c.xp)&&
                    (k==MARCH?all.contains("本段已走"+v.c.talents.distance()+"格"):all.contains("每场至多"+PER_FIGHT+"点")),
                    "missing progress or XP "+all);
            }else{
                check(all.contains(name(k,choice))&&all.contains(name(k,3-choice))&&all.contains("放弃")&&
                    (v.c.talents.selected(k)>0||all.contains("永久选定")&&all.contains("装备不变")),
                    "truncated choice "+all);
                if(k==MARCH)check(all.contains(PACK+"件货"),"lost overflow explanation "+all);
            }
            return true;
        });
    }
    private static void select(int k,int pick,String tag){
        readPages(k,0,tag);
        act("inspect "+name(k,pick),v->{
            before=v.c;
            check(before.talents.ready(k),"no offer "+k);
            v.click(name(k,pick));
        });
        readPages(k,pick,tag+"-offer");
        act("confirm "+name(k,pick),v->{
            compare(before,v.c,-1,0);
            var box=v.button("确认专长");
            box.hit(v.map);box.hit(v.map);
        });
        waitFor("receipt "+name(k,pick),v->{
            if(v.c==before||v.c.talents.selected(k)==0)return false;
            where(v,k,0);compare(before,v.c,k,pick);
            check(v.c.chronicle.pages.size()==before.chronicle.pages.size()+1,"missing or double chronicle");
            v.require(name(k,pick)+"（已选）");
            photo(tag+"-chosen");seals++;
            trace("TALENTS_CHOICE skill="+k+" pick="+pick+" xp="+v.c.xp+" points="+v.c.talents.points(k));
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
        act("new character",v->{check(tab(v.map,"GEAR"),"missed wardrobe");photo("gear-small");v.click("成长");});
        readPages(BLADE,0,"start-small");
        act("locked offer",v->{before=v.c;v.click(name(BLADE,1));});
        readPages(BLADE,1,null);
        act("no free points",v->{
            compare(before,v.c,-1,0);v.require("还差 "+need(SPECIAL)+" 点");
            check(v.find("确认专长")==null,"early specialization");v.click("返回");locks++;
        });
        load(Stage.VETERAN);
        act("open offer without choosing",v->{before=v.c;v.click(name(BLADE,1));});
        readPages(BLADE,1,null);
        act("discard stale confirmation",v->{
            var stale=v.button("确认专长");press(v.map,GLFW_KEY_LEFT);stale.hit(v.map);
        });
        act("still undecided",v->{where(v,MARCH,0);compare(before,v.c,-1,0);locks++;});
        turn(BLADE,true);select(BLADE,2,"blade-small");
        size(true,true);turn(BOW,false);select(BOW,2,"bow-small-serif");
        load(Stage.RESTORE);
        size(false,false);turn(RIDE,true);select(RIDE,2,"lance");
        turn(MARCH,false);select(MARCH,2,"command");
        load(Stage.RESTORE);
        act("back to wardrobe",v->{check(!v.c.talents.available(),"stale badge");v.click("行装");});
        act("reopen ledger",v->{check(tab(v.map,"GEAR"),"no wardrobe");v.click("成长");});
        act("verify acquired talents",v->{
            where(v,MARCH,0);check(v.c.talents.recovery()==LanceRun.RECOVERY-QUICK&&v.c.limit()==22&&
                v.c.xp==31&&v.c.talents.distance()==27,"lost lasting effects");
            for(int k=0;k<COUNT;k++)check(v.c.talents.selected(k)==2,"lost choice "+k);
            check(corrupt==2&&seals==COUNT&&locks==COUNT+2&&pages>0&&turns==COUNT,"incomplete survey");
            photo("restored");press(v.map,GLFW_KEY_I);
        });
        act("close wardrobe",v->press(v.map,GLFW_KEY_I));
        load(Stage.OPENING);
    }
    static void tick(Minecraft mc){
        run(mc,"talents",SurveyTalents::plan,()->"seals="+seals+" locks="+locks+" loads="+loads+
            " rejects="+corrupt+" turns="+turns+" pages="+pages);
    }
}
