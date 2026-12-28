package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.RoadDuty.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_J;

/** Isolated, disposable J-register checks. The UI buys the order and pays the
 * bread; only previous service, intervening combat and walking are staged. */
final class SurveyRoads {
    private SurveyRoads(){}
    private static int issued,handover,abandoned,contacts,scrolls,snapshots;
    private static Campaign prior;
    private static String pristine;
    private static int town,grain,market,defence,merit,influence,recovery,gain;
    private static String signature(Campaign c){
        return Net.JSON.toJson(c.career)+"/"+Net.JSON.toJson(c.roll.cohort)+"/"+c.cargo[0]+"/"+
                c.gold+"/"+c.time+"/"+c.career.missions+"/"+c.chronicle.pages.size();
    }
    private static void restore(Campaign c){
        var fresh=CampaignData.load(new CampaignData(c).save(new CompoundTag())).state;
        check(fresh.career.roads.valid(fresh)&&signature(c).equals(signature(fresh))&&
            c.message.equals(fresh.message),"saved road ticket or receipt drift");
        snapshots++;
    }
    private static void prepare(Campaign c,int grade,int bread){
        c.command("stop",0,0);
        if(c.career.realm<0){
            travel(c,0);c.command("oath",0,0);
            for(var o:Council.page(c,MusterRoll.OATH).options())if((o.packet()&31)==1){
                c.command("council",MusterRoll.OATH,o.packet());break;
            }
        }
        check(c.career.realm==0&&c.career.duty<0&&c.career.roads.phase()==0,"prior road still open");
        c.time=(c.day()+7)*Campaign.PER_DAY+80;
        travel(c,0);
        c.career.rank=grade;c.career.missions=c.career.skirmishes=6;
        c.career.distinctions=2;c.career.wounds=0;c.gold=900;c.cargo[0]=bread;
        for(var s:c.sites)if(s.faction==0)s.stock[0]=12;
        c.war.fortify(1,-16);
        check(c.career.roads.offer(c,GRAIN).site()==1,"need actual route from village to town");
        restore(c);
    }
    private static void open(){
        act("open register",v->{if(!tab(v.map,"SERVICE"))press(v.map,GLFW_KEY_J);});
    }
    private static void select(int kind){
        act("open bills",v->{
            pristine=signature(v.c);v.click("领令出战");
        });
        act("choose "+kind,v->{
            check(pristine.equals(signature(v.c)),"inspection signed the paper");
            if(v.c.career.rank>=5)check(v.find("截敌")==null,"officer offered scout job");
            else v.button("截敌");
            v.click(kind==GRAIN?"押粮":"截敌");
        });
    }
    private static void leaf(String name,boolean submit,int mode){
        StringBuilder ink=new StringBuilder();
        waitFor("read "+name,v->{
            check(pristine.equals(signature(v.c)),"paid before confirmation");
            Object page=read(v.court,"roads");
            check(number(page,"mode")==mode,"wrong commission");
            int current=number(page,"page");
            if(current==0)photo(name);
            for(var row:v.ink){
                check(!row.text().contains("·"),"opaque bill "+row.text());
                ink.append(row.text().replace(" ",""));
            }
            if(current+1<number(page,"total")){
                check(scrolls++<32,"scroll loop");v.click("继续阅读");return false;
            }
            RoadDuty d=v.c.career.roads;
            boolean shipping=mode==DELIVER||mode==DECLINE;
            String hint=mode==DELIVER?"":shipping?d.cost(v.c,true):d.description(v.c,d.offer(v.c,mode));
            // The glyph audit also checks the visible text, not just button hit boxes.
            for(var word:hint.split("[，。]"))if(!word.isBlank())check(ink.indexOf(word.replace(" ",""))>=0,"terms not printed "+word+" / "+ink);
            if(mode==DELIVER){
                int before=v.c.war.morale(d.destination()),aid=d.recovery(v.c);
                String townName=v.c.sites.get(d.destination()).name;
                String pay=d.reward()>0?"+"+d.reward()+"点":"不变";
                String[] printed={"送到"+townName,"要交面包"+LOAVES+"份","车上面包"+v.c.cargo[0]+"份",
                        "自己留"+v.c.dailyFood()+"份，够吃一天","期限还剩"+d.remaining(v.c).replace(" ",""),
                        "守军士气"+(aid>0?"+"+aid+"点":"不变"),"军功"+pay+"用于晋升","威望"+pay+"可用于调兵。声望不变。"};
                for(String phrase:printed)check(ink.indexOf(phrase)>=0,"missing receipt row "+phrase+" / "+ink);
                check(number(page,"total")==1,"receipt split across pages "+v.ink);
                if(aid>0)check(ink.indexOf("从"+before+"点升至"+(before+aid)+"点")>=0,"morale preview");
                
                
                check(ink.indexOf("按J交粮")<0,"current tab shortcut");
            }
            String label=submit?(shipping?mode==DELIVER?"确认交粮":"确认放弃":"确认领令"):
                    shipping?mode==DELIVER?"交面包 5 份":"这趟不送了":d.dutyName(v.c,d.offer(v.c,mode));
            prior=v.c;
            var action=mode==DECLINE&&!submit?v.buttons.stream().filter(b->v.ink.stream()
                    .anyMatch(t->t.text().equals(label)&&b.contains(t.box()))).max(java.util.Comparator.comparingInt(Box::y)).orElseThrow():v.button(label);
            action.hit(v.map);
            // Signing an order starts a chase. Pause on the same client tick
            // before staging the field encounter, preserving the actual target.
            if(submit&&!shipping)Net.send("stop",0,0);
            return true;
        });
    }
    private static void issue(int mode,String id){
        open();select(mode);
        leaf(id,false,mode);leaf(id+"-sign",true,mode);
        waitFor("signed "+id,v->{
            if(v.c==prior||v.c.career.duty<0)return false;
            var life=v.c.career;
            check(life.roads.phase()==mode&&life.skirmishes==7&&life.missions==6&&life.roads.valid(v.c),"duplicate or wrong request");
            check(v.c.cargo[0]==prior.cargo[0]&&v.c.gold==prior.gold,"upfront food or fee");
            town=life.roads.destination();issued++;return true;
        });
    }
    private static void fight(boolean win){
        change("field settlement",c->{
            restore(c);
            var foe=c.parties.get(c.career.duty);foe.x=c.x;foe.y=c.y;
            boolean aid=c.career.roads.phase()==GRAIN;
            c.meet(c.career.duty);
            check(c.encounter==c.career.duty,"missing field force");
            c.finishBattle(win,new int[4],0,0);
            check(c.career.duty<0&&c.career.roads.phase()==(!aid?0:win?DELIVER:SALVAGE),"wrong result "+c.message);
            if(aid)check(c.message.contains(win?"押粮到":"战败补交到"),"missing post-combat message");
            contacts++;restore(c);
        });
    }
    private static void target(String title){
        open();
        act("locate from J",v->{
            pristine=signature(v.c);v.button("详情");photo(title+"-travel");v.click("交粮定位");
        });
        act("locate without departing",v->{
            check(pristine.equals(signature(v.c))&&number(v.map,"located")==town&&v.c.tracking<0,"location issued a move");
        });
        change("destination",c->{
            int n=c.cargo[0],stock=c.sites.get(town).stock[0];
            travel(c,town);
            check(c.career.roads.carrying()&&c.cargo[0]==n&&c.sites.get(town).stock[0]==stock,"automatic handover");
            restore(c);
        });
        open();act("inspect receipt",v->v.click("交粮"));
    }
    private static void exchange(String id,boolean deliver){
        int mode=deliver?DELIVER:DECLINE;
        act("review "+id,v->{
            var d=v.c.career.roads;
            pristine=signature(v.c);
            grain=v.c.cargo[0];market=v.c.sites.get(town).stock[0];merit=v.c.career.merit;influence=v.c.career.influence;
            defence=v.c.war.morale(town);recovery=d.recovery(v.c);gain=d.reward();
            if(!deliver){
                var item=v.ink.stream().filter(t->t.text().equals("放弃送粮")).findFirst().orElseThrow();
                v.buttons.stream().filter(b->b.contains(item.box())).findFirst().orElseThrow().hit(v.map);
            }
        });
        leaf(id,false,mode);leaf(id+"-confirm",true,mode);
        waitFor("paid "+id,v->{
            if(v.c==prior)return false;
            var c=v.c;
            int delta=deliver?5:0;
            check(c.career.roads.phase()==0&&c.cargo[0]==grain-delta&&c.sites.get(town).stock[0]==market+delta&&
                c.career.merit==merit+(deliver?gain:0)&&c.career.influence==influence+(deliver?gain:0)&&
                c.war.morale(town)==defence+(deliver?recovery:0)&&c.gold==prior.gold,"wrong exchange");
            if(deliver)handover++;else abandoned++;
            photo(id+"-receipt");return true;
        });
        change("reload receipt",SurveyRoads::restore);
    }
    private static void plan(){
        issued=handover=abandoned=contacts=scrolls=snapshots=0;
        size(true,false);
        change("scout office",c->prepare(c,3,20));
        open();select(GRAIN);
        act("decline before taking",v->{photo("board-small");v.click("我再看看");});
        act("unsigned",v->{
            check(pristine.equals(signature(v.c))&&v.c.career.duty<0,"opening used a day");
            v.button("领令出战");
        });
        issue(FRONT,"scout-small");fight(true);
        change("recovery route",c->prepare(c,3,20));
        size(true,true);issue(GRAIN,"convoy-small");fight(false);
        target("recovery-small");exchange("recovery-small",true);
        change("general",c->prepare(c,5,20));
        size(false,false);issue(GRAIN,"general");fight(true);
        target("general");exchange("general",true);
        change("short",c->prepare(c,4,7));
        issue(GRAIN,"short");fight(false);target("short");
        act("read deficit",v->{
            check(!v.c.career.roads.receipt(v.c,false).available(),"receiving short load");
            photo("shortage");
        });
        exchange("abandon",false);
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"roads",SurveyRoads::plan,()->"orders="+issued+" encounters="+contacts+
            " deliveries="+handover+" cancellations="+abandoned+" leaves="+scrolls+" restored="+snapshots);
    }
}
