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
import static cn.blockcrown.sim.Commons.LOCAL;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Follow a villager's directions, finish the well, wait for a new case,
 * question three witnesses, restore the game and reject a forged deed.
 * All decisions and navigation use the rendered buttons. */
final class SurveyMatters {
    private static volatile String fault;
    private static volatile int loads;
    private static int signs,seen;
    private static CompoundTag start;
    private static Campaign before;
    private static void restore(ServerPlayer p,boolean opening,Consumer<Campaign> change){
        try{
            var server=p.getServer();
            check(server!=null&&"matters".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"outside survey");
            var data=CampaignData.get(p);
            check(data.state.paused&&data.state.seed==143748L&&!data.state.mission.active(),"unexpected state");
            if(start==null)start=data.save(new CompoundTag());
            var stage=CampaignData.load(opening?start.copy():data.save(new CompoundTag()));
            Campaign c=stage.state;change.accept(c);
            var loaded=CampaignData.load(stage.save(new CompoundTag()));Campaign d=loaded.state;
            var old=Council.page(c,LOCAL);var copy=Council.page(d,LOCAL);
            check(old!=null&&copy!=null&&old.title().equals(copy.title())&&Arrays.equals(old.options(),copy.options())
                &&Arrays.equals(old.lines(),copy.lines())&&c.compact.popularity(0)==d.compact.popularity(0),"lost case");
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),loaded);
            check(CampaignData.get(p)==loaded,"wrong data");
            loaded.setDirty();loads++;Net.sendView(p,d,0);
        }catch(RuntimeException|AssertionError ex){fault=ex.toString();}
    }
    private static void stage(String title,boolean opening,Consumer<Campaign> change){
        act("setup "+title,v->{before=v.c;SurveyTowns.drive(v.mc,p->restore(p,opening,change));});
        waitFor(title,v->{check(fault==null,fault);return before!=v.c;});
    }
    private static void menu(int entry,String page){
        act("click "+page,v->{
            if(tab(v.map,page))return;
            var bars=((List<?>)read(v.map,"actions")).stream().map(a->new Box(read(a,"box")))
                .filter(a->a.y()==21&&a.h()==18).sorted(Comparator.comparingInt(Box::x)).toList();
            check(bars.size()==10,"no campaign tab bar");
            bars.get(entry).hit(v.map);
        });
        act("show "+page,v->check(tab(v.map,page),"wrong tab"));
    }

    private static String ink(View v){
        StringBuilder raw=new StringBuilder();
        for(var entry:v.ink)raw.append(entry.text());
        return raw.toString();
    }
    private static void turn(View v){v.click(v.find("下页")!=null?"下页":">");}
    private static void open(String town,String tag){
        menu(3,"QUEST");
        act("check petition",v->{
            check(v.c.compact.decrees.commons.current(v.c).equals(town),"wrong petition");
            v.button("本地事务");
            if(tag!=null)photo(tag+"-errands");
            v.click("本地事务");
        });
        waitFor("petition "+town,v->{
            if(!tab(v.map,"QUEST")||!ink(v).contains(town)||read(v.map,"petition")==null)return false;
            check(number(v.council,"section")==3&&number(v.council,"selected")==LOCAL,"wrong council section");
            if(tag!=null)photo(tag);
            return true;
        });
    }
    private static void inspect(String fragment,String tag){
        waitFor("read "+fragment,v->{
            if(!ink(v).contains(fragment)){
                check(number(v.council,"leaf")+1<number(v.council,"leaves"),"missing "+fragment+" in "+ink(v));
                turn(v);return false;
            }
            photo(tag);seen++;return true;
        });
    }
    private static void select(int action,boolean enabled){
        act("actions "+action,v->v.click(action<=4?"商议修井":"查访与裁断"));
        waitFor("find "+action,v->{
            var options=Council.page(v.c,LOCAL).options();
            var item=Arrays.stream(options).filter(x->(x.packet()&31)==action).findFirst().orElseThrow();
            check(item.available()==enabled,"wrong availability "+item.label());
            if(v.find(item.label())==null&&number(v.council,"choicePage")+1<number(v.council,"choicePages")){
                turn(v);return false;
            }
            v.option(item.label()).hit(v.map);return true;
        });
        waitFor("approve "+action,v->{
            if(!enabled){
                check(ink(v).contains("契书是假的")&&v.find("确认裁断")==null,"false deed still valid");
                photo("blocked");v.click("返回选项");return true;
            }
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){turn(v);return false;}
            before=v.c;v.click(action>=18?"去查访":action==7?"确认裁断":"确认处理");return true;
        });
        if(!enabled){act("back to case",v->v.click("返回详情"));return;}
        waitFor("ack "+action,v->{
            if(before==v.c||read(v.council,"pending")!=null)return false;
            if(action<18){
                var sheet=(Council.Sheet)read(v.council,"receipt");
                check(sheet!=null&&sheet.title().equals(Council.page(before,LOCAL).title())&&
                    sheet.options().length==0&&ink(v).contains("下一次委托"),"receipt not signed "+v.c.message);
            }else check(Arrays.stream(Council.page(v.c,LOCAL).options()).noneMatch(x->(x.packet()&31)==action),
                "repeated testimony "+action);
            signs++;trace("MATTERS_SIGN "+action+" "+v.c.message);return true;
        });
    }
    private static void closed(String word,String tag){
        act("notice "+tag,v->{
            check(ink(v).contains(word),"missing decision "+word+" "+ink(v));
            v.button("返回差事");photo(tag);v.click("返回差事");
        });
        menu(3,"QUEST");
        act("cooldown "+tag,v->{
            check(read(v.map,"petition")==null&&tab(v.map,"QUEST")&&v.find("本地事务")==null&&v.c.compact.decrees.commons.current(v.c).isEmpty(),"second assignment");
            photo(tag+"-quiet");
        });
    }
    private static void plan(){
        start=null;loads=signs=seen=0;fault=null;
        size(false,false);
        stage("first visit",true,c->check(c.here==0&&Civic.errands(c).contains("井里"),"unknown village"));
        open("断水之井","well");select(1,true);closed("井","water");
        size(true,true);
        stage("five days",false,c->{c.time+=5*Campaign.PER_DAY;check(Civic.errands(c).contains("一块地"),"no rumour");});
        open("两家争田","petition-small");
        select(18,true);inspect("墨却是新","ink-small");
        select(19,true);inspect("松的","stone-small");
        size(false,false);select(20,true);inspect("后来补的","proof");
        act("close from the case",v->v.click("差事簿"));
        stage("return with evidence",false,c->{});
        open("两家争田",null);inspect("后来补的","reload");
        select(5,false);select(7,true);closed("两个鸡蛋","judgement");
        stage("opening",true,c->check(c.compact.decrees.commons.current(c).equals("断水之井")&&signs==5&&seen==4,"roundtrip"));
    }
    static void tick(Minecraft mc){run(mc,"matters",SurveyMatters::plan,()->"loads="+loads+" signs="+signs+" reads="+seen);}
}
