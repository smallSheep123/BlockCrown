package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.Consumer;

import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static org.lwjgl.glfw.GLFW.*;

/** Exercise the real U/731/18 confirmation, packet clock, key interrupt, NBT
 * round trip and natural end. No simulated ticks or client-side campaign edits. */
final class SurveyStay {
    private static final int HOUSE=731,ACTION=18,SEASON=28*PER_DAY;
    private static final String HOME="在家住一季";
    private static final int SHORT=0,SPACE=1,RELOAD=2,FRONT=3,FULL=4;
    private static CompoundTag initial;
    private static Campaign previous;
    private static int started,confirmed,completed,rounds;
    private static volatile int checkpoint,restoredAt,quiet,price;
    private static volatile String failure;
    private static Meter meter;

    // Test-only listeners. Player END brackets the campaign step and any
    // snapshot encoding. Server START..END measures whole-tick wall time
    // (all loaded worlds), not thread CPU or the delay between two ticks.
    public static final class Meter {
        private ServerPlayer owner;
        private Campaign ledger;
        private final long[] player=new long[4000],server=new long[4000];
        private long tickStart,start;
        private int before,steps,n,ns,fast,slow,partial;
        private boolean sample;
        private Object visit;
        private int priorAllowance,spent;
        @SubscribeEvent(priority=EventPriority.HIGHEST) public void begin(TickEvent.ServerTickEvent e){
            if(e.phase==TickEvent.Phase.START){tickStart=System.nanoTime();sample=false;}
        }
        @SubscribeEvent(priority=EventPriority.HIGHEST) public void before(TickEvent.PlayerTickEvent e){
            if(e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p)||p!=owner)return;
            sample=ledger.residing();before=ledger.time;
            visit=sample&&before%PER_DAY>=PER_DAY-8?read(ledger,"stay"):null;
            if(visit!=null)priorAllowance=number(visit,"allowance");
            start=System.nanoTime();
        }
        @SubscribeEvent(priority=EventPriority.LOWEST) public void after(TickEvent.PlayerTickEvent e){
            if(e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p)||p!=owner||!sample)return;
            long cost=System.nanoTime()-start;
            int jump=ledger.time-before;
            if(visit!=null){
                int paid=priorAllowance-number(visit,"allowance");spent+=paid;
                if(paid<0||spent>price||paid>0&&ledger.time/PER_DAY==before/PER_DAY)
                    failure="purchase outside visit cap "+spent+"/"+price;
            }
            if(jump<1||jump>8||ledger.residing()&&jump!=4&&jump!=8||n>=player.length){
                failure="unexpected campaign advance "+jump+" at "+before;return;
            }
            player[n++]=cost;steps+=jump;
            if(jump==4)slow++;else if(jump==8)fast++;else partial++;
        }
        @SubscribeEvent(priority=EventPriority.LOWEST) public void end(TickEvent.ServerTickEvent e){
            if(e.phase==TickEvent.Phase.END&&sample&&tickStart>0&&ns<server.length)
                server[ns++]=System.nanoTime()-tickStart;
        }
        private static String p95(long[] a,int n){
            if(n==0)return "none";
            var sorted=Arrays.copyOf(a,n);Arrays.sort(sorted);
            return String.format(Locale.ROOT,"%.3f",sorted[(95*n+99)/100-1]/1_000_000.0);
        }
        String report(){
            return "steps="+steps+" activeTicks="+n+" fast8="+fast+" slow4="+slow+" partial="+partial+
                " playerEndP95ms="+p95(player,n)+" serverActiveP95ms="+p95(server,ns)+" serverSamples="+ns;
        }
    }
    private static void server(View v,Consumer<ServerPlayer> work){
        SurveyTowns.drive(v.mc,p->{
            try{
                var s=p.getServer();
                check(s!=null&&"home".equals(System.getProperty("blockcrown.survey"))&&
                    Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&s.isSingleplayerOwner(p.getGameProfile())&&
                    s.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                    p.level()==s.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not the survey world");
                work.accept(p);
            }catch(RuntimeException|AssertionError problem){failure=problem.toString();}
        });
    }
    private static void install(ServerPlayer p,CampaignData data){
        var c=data.state;
        check(c.seed==143748L&&c.encounter<0&&c.paused&&!c.residing()&&c.stayEnd==0&&c.here==0&&
            c.household.houseSite()==c.here&&c.speed==2&&c.fraction==3,"invalid or running save");
        p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
        check(CampaignData.get(p)==data,"not the reloaded ledger");
        meter.owner=p;meter.ledger=c;
        data.setDirty();Net.sendView(p,c,0);
    }
    private static void prepare(ServerPlayer p,int test){
        var original=CampaignData.get(p);
        check(original!=null&&original.state.paused&&original.state.seed==143748L&&original.state.encounter<0&&
            !original.state.mission.active(),"unsettled campaign");
        if(initial==null){
            check(original.state.time==60&&original.state.career.realm<0,"fresh ledger required");
            initial=original.save(new CompoundTag()).copy();
        }
        var staged=CampaignData.load(initial.copy());var c=staged.state;
        boolean market=test!=FRONT;
        c.career.realm=c.gear.color=market?Dominion.CROWN:0;
        c.career.rank=market?7:5;c.career.patron=market?-1:0;
        c.war.peace(c,0,2,112);
        if(test!=FRONT){c.war.peace(c,1,3,112);c.war.peace(c,4,5,112);c.war.peace(c,6,7,112);}
        var site=c.sites.get(0);site.faction=c.career.realm;site.lord=Dominion.HOLDER;site.stock[0]=96;
        c.setFoot(Realm.PLACES[0].bx(),Realm.PLACES[0].bz(),true);
        c.gold=900;c.cargo[2]=4;c.cargo[0]=market?4:56;c.troops[3]++;c.roster.people(c);
        c.speed=2;c.fraction=3;
        var building=Arrays.stream(Council.page(c,HOUSE).options()).filter(o->(o.packet()&31)==1).findFirst().orElseThrow();
        check(building.available(),building.blocked());c.command("council",HOUSE,building.packet());
        check(c.household.houseSite()==0&&c.cargo[0]+site.stock[0]>=28*c.dailyFood()&&c.load()<=c.capacity(),"no provisioned house");
        var counter=Net.JSON.fromJson(Net.JSON.toJson(site),Campaign.Site.class);
        price=meter.spent=0;
        for(int i=c.cargo[0];i<28*c.dailyFood();i++){price+=counter.buy(0);counter.stock[0]--;}
        if(test==SHORT)c.gold=price+28*c.wages()-1;
        install(p,CampaignData.load(staged.save(new CompoundTag())));
    }
    private static void reload(ServerPlayer p){
        var live=CampaignData.get(p);check(live!=null&&live.state.residing(),"no active visit to reload");
        var tag=live.save(new CompoundTag());
        String raw=new String(tag.getByteArray("state"),StandardCharsets.UTF_8);
        var saved=com.google.gson.JsonParser.parseString(raw).getAsJsonObject();
        check(tag.getInt("version")==CampaignData.FORMAT&&!saved.has("stay")&&!saved.has("stayEnd"),"acceleration serialized");
        // Household.stay counts hours spent at home and must survive a save, unlike Campaign.stay.
        var house=saved.getAsJsonObject("household");
        int hours=number(live.state.household,"stay");
        check(house!=null&&house.has("stay")&&house.get("stay").getAsInt()==hours,"missing household hours");
        var copy=CampaignData.load(tag);var c=copy.state;
        check(number(c.household,"stay")==hours&&c.time==live.state.time&&c.day()==live.state.day()&&c.gold==live.state.gold&&
            c.waitUntil<0&&Arrays.equals(c.cargo,live.state.cargo)&&c.path.isEmpty(),"lossy mid-stay load");
        checkpoint=c.time;restoredAt=p.tickCount;install(p,copy);
    }
    private static void healthy(){check(failure==null,failure);}
    private static String mode(View v){return read(v.council,"view").toString();}
    private static void turn(View v){
        int x=(boolean)read(v.council,"narrow")?number(v.council,"x"):number(v.council,"split")+8;
        for(var i:v.ink)if(i.box().x()>=x&&(i.text().equals("下页")||i.text().equals(">")))
            for(var b:v.buttons)if(b.contains(i.box())){b.hit(v.map);return;}
        throw new AssertionError("missing next leaf");
    }

    private static void stage(int test){
        act("prepare "+test,v->{previous=v.c;server(v,p->prepare(p,test));});
        waitFor("open house register",v->{
            healthy();
            if(v.c==previous)return false;
            previous=v.c;started=v.c.time;
            check(started==60&&v.c.household.houseSite()==0&&v.c.stayEnd==0,"not at home");
            press(v.map,GLFW_KEY_U);return true;
        });
        openHouse();
        readOffer(test);
    }
    private static void openHouse(){
        act("family",v->v.click(Council.TABS[Council.HOMES]));
        waitFor("find 731",v->{
            check(v.c==previous&&number(v.council,"section")==Council.HOMES,"wrong register");
            if((boolean)read(v.council,"narrow")&&!mode(v).equals("LIST")){v.click("目录");return false;}
            int edge=number(v.council,(boolean)read(v.council,"narrow")?"right":"split");
            for(var row:v.ink)if(row.text().equals(cn.blockcrown.sim.SideWords.OPEN_RELATION)&&row.box().x()<edge)
                for(var button:v.buttons)if(button.contains(row.box())){button.hit(v.map);return true;}
            for(var row:v.ink)if(row.text().equals(">")&&row.box().x()<edge)
                for(var button:v.buttons)if(button.contains(row.box())){button.hit(v.map);return false;}
            throw new AssertionError("no house in directory "+v.ink);
        });
    }
    private static void readOffer(int test){
        StringBuilder title=new StringBuilder(),contract=new StringBuilder();
        waitFor("read food and wages",v->{
            check(v.c==previous&&number(v.council,"selected")==HOUSE&&mode(v).equals("LETTER"),"not at 731");
            var sheet=Council.page(v.c,HOUSE);
            for(var i:v.ink)title.append(i.text());
            var text=flat(title);
            if((test==SPACE||test==SHORT)&&v.ink.stream().anyMatch(i->i.text().contains("购粮上限")))
                photo(test==SHORT?"budget-short":"budget");
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){turn(v);return false;}
            int wage=v.c.wages()*28,food=v.c.dailyFood()*28,bread=v.c.cargo[0];
            check(text.contains("28天军饷"+wage+"银")&&text.contains("28天口粮"+food+"份面包")&&
                text.contains("随队面包"+bread+"份")&&text.contains("本地可用面包"+v.c.sites.get(0).stock[0]+"份"),"food quote "+text);
            if(food>bread)check(price>0&&text.contains("面包差额"+(food-bread)+"份")&&
                text.contains("购粮上限"+price+"银")&&text.contains("连同军饷"+(price+wage)+"银"),"wrong cap "+text);
            else check(price==0&&!text.contains("购粮上限"),"billed despite surplus");
            int options=(int)Arrays.stream(sheet.options()).filter(Stories.Option::available).count();
            v.click(options>0?"料理家宅":"查看条件");return true;
        });
        act("choose residence",v->{
            check(mode(v).equals("ACTIONS"),"no actions");
            v.click(HOME);
        });
        waitFor("confirm 18",v->{
            check(v.c==previous&&v.c.paused&&mode(v).equals("CHECK"),"order sent before confirmation");
            var o=(Stories.Option)read(v.council,"review");
            check((o.packet()&31)==ACTION&&o.label().equals(HOME),"wrong action");
            for(var i:v.ink)contract.append(i.text());
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){
                check(v.find("就这么办")==null,"signature on incomplete terms");turn(v);return false;
            }
            String all=flat(contract);
            check(all.contains(flat(o.hint()))&&all.contains("空格")&&all.contains("28天")&&
                (price==0||all.contains(price+"银")),"unclear order "+contract);
            if(test==SHORT){
                check(!o.available()&&o.blocked().contains("还差 1 银")&&all.contains(flat(o.blocked()))&&
                    v.find("就这么办")==null,"money shortfall hidden "+contract);
                photo("confirm-denied");v.click("×");return true;
            }
            check(o.available(),"blocked "+o.blocked());
            v.button("就这么办");if(test==SPACE||test==FULL)photo(test==SPACE?"confirm":"full");
            return true;
        });
    }
    private static String flat(CharSequence source){return source.toString().replaceAll("[\\s　]+","");}
    private static void clock(Campaign c){
        healthy();
        check(c.speed==2&&c.fraction==3&&c.here==0&&c.time<=started+SEASON&&c.time>=started&&
            c.encounter<0&&(c.residing()?c.stayEnd==started+SEASON:c.stayEnd==0&&c.paused),"clock "+c.time+"/"+c.stayEnd);
    }
    private static void play(int test){
        stage(test);
        if(test==SHORT){
            act("no shortfall bypass",v->check(tab(v.map,"MAP")&&v.c==previous&&v.c.paused&&!v.c.residing(),"paid without funds"));
            return;
        }
        act("sign",v->{v.click("就这么办");confirmed++;});
        waitFor("acceleration",v->{
            if(v.c==previous)return false;clock(v.c);
            check(tab(v.map,"MAP")&&v.c.residing(),"did not start "+v.c.message);
            if(v.c.time==started)return false;
            if(test==SPACE||test==FULL)photo(test==SPACE?"clock-small":"clock");
            return true;
        });
        if(test==SPACE)act("space",v->{clock(v.c);press(v.map,GLFW_KEY_SPACE);});
        if(test==RELOAD){
            waitFor("first day",v->{clock(v.c);return v.c.time>=PER_DAY;});
            act("reload running save",v->server(v,SurveyStay::reload));
        }
        if(test==FULL)for(int i=1;i<=14;i++){
            final int bound=started+2*i*PER_DAY;
            waitFor("reach "+bound,v->{
                clock(v.c);
                check(v.c.residing()||v.c.time>=bound,"ended too early "+v.c.message);
                return v.c.time>=bound;
            });
        }
        waitFor("stopped "+test,v->{
            var c=v.c;clock(c);if(c.residing())return false;
            check(c.time>started&&c.paused&&c.stayEnd==0&&c.waitUntil<0&&c.path.isEmpty(),"running after stop");
            if(test==SPACE)check(c.time<started+SEASON&&c.message.contains("提前结束休整"),"space ignored "+c.message);
            if(test==RELOAD)check(c.time==checkpoint&&checkpoint<started+SEASON,"advanced while restoring");
            if(test==FRONT)check(c.time<started+SEASON&&c.fronts.attention(c)&&c.message.contains("军报"),"missed summons "+c.message);
            if(test==FULL)check(meter.spent>0&&meter.spent<=price&&c.cargo[0]==0&&c.time==started+SEASON&&c.day()==29&&c.message.contains("28 天"),"not 28 days "+c.time);
            Survey.trace("HOME_CASE test="+test+" day="+c.day()+" elapsed="+(c.time-started)+
                " speed="+c.speed+" fraction="+c.fraction+" gold="+c.gold+" bread="+c.cargo[0]+" maxBuy="+price+" cause="+c.message);
            completed++;rounds+=c.time-started;previous=c;
            if(test==FULL||test==FRONT)photo(test==FRONT?"dispatch":"complete");
            return true;
        });
        if(test==RELOAD)waitFor("still stopped after 24 server ticks",v->{
            healthy();
            if(quiet==-1)return true;
            if(quiet==0){
                quiet=1;server(v,p->{
                    var c=CampaignData.get(p).state;
                    check(c.time==checkpoint&&!c.residing()&&c.stayEnd==0&&c.paused,"automatic restart");
                    quiet=p.tickCount-restoredAt>=24?-1:0;
                });
            }
            return false;
        });
    }

    private static void plan(){
        initial=null;failure=null;confirmed=completed=rounds=checkpoint=restoredAt=quiet=0;
        meter=new Meter();MinecraftForge.EVENT_BUS.register(meter);
        size(true,false);play(SHORT);play(SPACE);size(false,true);play(RELOAD);play(FRONT);play(FULL);
        act("reopen paid ledger",v->press(v.map,GLFW_KEY_U));
        openHouse();
        StringBuilder statement=new StringBuilder();
        waitFor("itemised payments",v->{
            check(number(v.council,"selected")==HOUSE&&mode(v).equals("LETTER"),"missing paid statement");
            for(var i:v.ink)statement.append(i.text());
            String text=flat(statement);
            if(text.contains("合计"+(196+meter.spent)+"银")){
                check(text.contains("发饷28天，196银")&&text.contains("消耗56份面包")&&
                    text.contains("补买面包52份，"+meter.spent+"银")&&text.contains("购粮上限"+price+"银"),
                    "ledger disagrees with daily server payments "+text);
                photo("statement");return true;
            }
            check(number(v.council,"leaf")+1<number(v.council,"leaves"),"incomplete paid account "+text);
            turn(v);return false;
        });
        act("season ledger",v->{
            healthy();
            check(confirmed==4&&completed==4&&quiet==-1&&meter.steps==rounds&&meter.n>=840&&
                meter.ns>=meter.n-1&&meter.spent>0&&meter.spent<=price,"incomplete coverage "+meter.report());
        });
    }
    private static String summary(){
        if(meter==null)return "fixture not ready";
        MinecraftForge.EVENT_BUS.unregister(meter);
        return "signed="+confirmed+" completed="+completed+" elapsed="+rounds+" quiet="+quiet+
            " reloaded="+checkpoint+" paid="+meter.spent+" limit="+price+" "+meter.report();
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"home",SurveyStay::plan,SurveyStay::summary);
    }
}
