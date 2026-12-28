package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalFleet;
import cn.blockcrown.sim.Realm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.function.Consumer;

import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.Survey.*;
import static java.lang.Math.*;

/** First two crossings use an ordinary starting party, followed by a separate
 * supplied manifest. Both parties sign real orders and meet the live traffic. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyHail {
    private static int phase,age,ticks,ticket,parties,gold,price,reward,signatures;
    private static volatile int loads;
    private static int camera;
    private static volatile boolean pending;
    private static int width,height,scale,leg;
    private static boolean recording;
    private static volatile CompoundTag opening,normal;
    private static final int[] WAIT={0,44,45,59};
    private static final String[] CALL={"开口快艇","再喊快艇","撤后快艇","再遇快艇"};
    private static final String[] PICS={"cutter","again","evaded","paid-again"};
    private static String ink="";
    private static final class Reader extends GuiGraphics{
        final StringBuilder printed=new StringBuilder();
        Reader(GuiGraphics parent){
            super(Minecraft.getInstance(),parent.bufferSource());
            pose().last().pose().set(parent.pose().last().pose());
            pose().last().normal().set(parent.pose().last().normal());
        }
        @Override public int drawString(Font font,String s,int x,int y,int color,boolean shadow){
            if(s!=null&&!s.isBlank())printed.append(s);
            return super.drawString(font,s,x,y,color,shadow);
        }
        @Override public int drawString(Font font,Component s,int x,int y,int color,boolean shadow){
            if(s!=null&&!s.getString().isBlank())printed.append(s.getString());
            return super.drawString(font,s,x,y,color,shadow);
        }
    }
    @SubscribeEvent public static void frame(ScreenEvent.Render.Pre event){
        if(!recording||!(event.getScreen() instanceof CampaignScreen map))return;
        boolean hover=phase==31||phase==23;
        var g=new Reader(event.getGuiGraphics());
        event.setCanceled(true);
        map.render(g,hover?map.width/2-14:-1,hover?map.height/2+5:-1,event.getPartialTick());
        g.flush();
        ink=g.printed.toString().replace(" ","");
    }
    private static void printed(String label){
        check(ink.contains(label.replace(" ","")),"not printed "+label+" in "+ink);
    }
    private static void resolution(Minecraft mc,int w,int h,int k){
        mc.getWindow().setWidth(w);mc.getWindow().setHeight(h);
        mc.options.guiScale().set(k);mc.resizeDisplay();
    }
    private static String key(Campaign c){
        try{
            var access=c.naval.calls.getClass().getDeclaredMethod("openingKey",Campaign.class);
            access.setAccessible(true);return (String)access.invoke(c.naval.calls,c);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void quote(Campaign c){
        var a=c.naval.calls;
        printed("海寇："+a.opening(c));
        printed("底气 "+a.nerve(c)+" 点，需 "+a.need(c)+" 点");
    }
    private static volatile Throwable error;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static void visible(CampaignScreen s,Campaign c){
        boolean raised=(boolean)SurveyFaces.read(s,"raised");
        check(!raised,"expected chart");
        Object box=SurveyFaces.read(s,"map");
        int left=(int)SurveyFaces.read(s,"left"),top=(int)SurveyFaces.read(s,"top");
        int width=(int)SurveyFaces.read(s,"chartW"),height=(int)SurveyFaces.read(s,"chartH");
        double x=left+(c.x+.5)*width/cn.blockcrown.sim.Terrain.W;
        double y=top+(c.y+.5)*height/cn.blockcrown.sim.Terrain.H;
        int x0=(int)SurveyFaces.read(box,"x"),y0=(int)SurveyFaces.read(box,"y");
        int w=(int)SurveyFaces.read(box,"w"),h=(int)SurveyFaces.read(box,"h");
        check(x>=x0&&x<=x0+w&&y>=y0&&y<=y0+h,"ship off chart "+x+","+y);
    }
    private static void step(int n){phase=n;age=0;}
    private static Campaign campaign(Minecraft mc){
        if(!(mc.screen instanceof CampaignScreen page))return null;
        try{
            var field=CampaignScreen.class.getDeclaredField("c");field.setAccessible(true);
            return (Campaign)field.get(page);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void server(Minecraft mc,Consumer<ServerPlayer> action){
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{
                check(scratch!=null&&scratch.startsWith("Survey")&&p.getServer().getWorldPath(LevelResource.ROOT)
                    .toAbsolutePath().normalize().getFileName().toString().equals(scratch),"outside Survey world");
                action.accept(p);
            }catch(Throwable ex){error=ex;}finally{pending=false;}
        });
    }
    private static void saved(ServerPlayer p){
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"unexpected transfer");
        var state=CampaignData.get(p);var a=state.state;
        var b=CampaignData.load(state.save(new CompoundTag())).state;
        check(b.naval.valid(b)&&b.mission.valid(b)&&b.roster.valid(b)&&a.time==b.time&&a.gold==b.gold&&a.seed==b.seed&&
            a.random==b.random&&a.here==b.here&&a.naval.moored()==b.naval.moored()&&a.naval.trips()==b.naval.trips()&&
            a.naval.due()==b.naval.due()&&a.naval.deliveries()==b.naval.deliveries()&&a.encounter==b.encounter&&
            a.naval.calls.passed()==b.naval.calls.passed()&&a.naval.calls.refused(a)==b.naval.calls.refused(b)&&
            a.naval.calls.speech(a).equals(b.naval.calls.speech(b))&&a.mission.serial==b.mission.serial&&
            Net.JSON.toJson(a.naval.calls).equals(Net.JSON.toJson(b.naval.calls)),"save drift");
        check(b.naval.victories()==0&&b.naval.defeats()==0&&b.count()==3&&b.company.prisoners==0&&
            b.roster.people(b).stream().allMatch(m->m.fights==0),"spurious participation");
        loads++;
    }
    private static void stage(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        check(c.seed==143748L&&c.time==60&&c.gold==200&&c.naval.boat()==0&&c.encounter<0,"not fresh");
        var dock=Realm.PLACES[30];c.setFoot(dock.bx(),dock.bz(),true);
        check(c.here==30&&c.paused,"port 30");
        opening=data.save(new CompoundTag());
        data.setDirty();saved(p);Net.sendView(p,c,0);
        trace("HAIL_START seed="+c.seed+" fixture=port30");
    }
    private static void trialOrder(Campaign c,int code){
        var q=c.naval.offer(c,code);check(q.enabled(),"trial order "+q.block());
        c.command("naval",code,q.stamp());
    }
    /** The only additional fixture is the starting purse and provisions.
     * A hired pair, winch and two manned cutters give exactly three nerve.
     * No victory, valour, contact identity or crew memory is pre-filled. */
    private static void prepare(ServerPlayer p,int journey){
        var server=p.getServer();
        var data=CampaignData.get(p);
        var prev=data.state;
        check(server!=null&&server.isSingleplayerOwner(p.getGameProfile())&&p.level()==server.overworld()&&
            !p.getPersistentData().contains(Battle.BACKUP)&&prev.seed==143748L&&prev.paused&&prev.encounter<0&&
            !prev.mission.active()&&!prev.naval.sailing(),"not safely ashore");
        if(journey==0)normal=data.save(new CompoundTag());
        var copy=CampaignData.load(journey==0?opening.copy():journey==4?normal.copy():data.save(new CompoundTag()));
        var c=copy.state;
        if(journey==0){
            check(prev.naval.deliveries()==1&&c.here==30&&c.naval.boat()==0&&c.time==60,"trial duplicated");
            c.gold=3000;c.cargo[0]=18;
            c.command("speed",4,0);c.command("hire",2,0);
            trialOrder(c,BUY);trialOrder(c,NavalFleet.BOW);
            trialOrder(c,NavalFleet.BUILD);trialOrder(c,NavalFleet.BUILD);
        }else if(journey<4){
            int time=c.time;c.spendHours(WAIT[journey]);
            check(c.time-time==WAIT[journey]*Campaign.PER_HOUR,"wait interrupted");
            if(c.naval.hold()>0)trialOrder(c,SELL);
        }
        var restored=CampaignData.load(copy.save(new CompoundTag()));
        var d=restored.state;
        check(c.time==d.time&&c.gold==d.gold&&c.random==d.random&&c.here==d.here&&
            Net.JSON.toJson(c.naval).equals(Net.JSON.toJson(d.naval)),"trial changed on reload");
        if(journey<4)check(d.naval.battles()==0&&d.naval.trips()==journey&&d.count()==5&&d.naval.calls.nerve(d)==3&&
            d.naval.calls.passed()==(journey==0?0:journey<3?1:2),"unexpected trial crew");
        if(journey==2)check(Net.JSON.toJson(d.naval.calls).contains("\"dismissed\":[4,0]"),"old encounter overwritten");
        server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),restored);
        check(CampaignData.get(p)==restored,"trial reload not installed");
        restored.setDirty();loads++;Net.sendView(p,d,0);
    }
    private static void buy(Campaign c,int op){
        Naval.Offer quote=c.naval.offer(c,op);
        check(quote.enabled(),"quote "+op+" "+quote.block());
        Net.send("naval",op,quote.stamp());
    }
    // World entry and a large map redraw can batch many client ticks
    // without painting once. showPage clears actions until layout runs again.
    private static Object lastPanel;
    private static boolean painted(CampaignScreen s){
        try{
            var layout=CampaignScreen.class.getDeclaredField("panel");
            var controls=CampaignScreen.class.getDeclaredField("actions");
            layout.setAccessible(true);controls.setAccessible(true);
            Object fresh=layout.get(s);
            if(fresh==null||fresh==lastPanel||((java.util.List<?>)controls.get(s)).isEmpty())return false;
            lastPanel=fresh;return true;
        }catch(ReflectiveOperationException missing){throw new AssertionError(missing);}
    }
    private static void click(CampaignScreen s,int dx,int dy){
        int w=min(290,s.width-18),x=(s.width-w)/2,y=(s.height-148)/2;
        check(s.mouseClicked(x+dx,y+dy,0),"no control at "+dx+","+dy+" step="+phase);
    }
    private static void run(Minecraft mc){
        if(error!=null)throw new AssertionError(error);
        if(++ticks>2900||++age>760)throw new AssertionError("stalled "+phase+" screen="+mc.screen);
        if(pending||age<7)return;
        var c=campaign(mc);if(c==null)return;
        var s=(CampaignScreen)mc.screen;
        var n=c.naval;var a=n.calls;
        if(!painted(s))return;
        switch(phase){
            case 0->{
                camera=leg=0;width=mc.getWindow().getWidth();height=mc.getWindow().getHeight();scale=mc.options.guiScale().get();
                recording=true;server(mc,SurveyHail::stage);step(1);
            }
            case 1->{if(c.here==30){Net.send("speed",1,0);buy(c,BUY);step(2);}}
            case 2->{
                if(n.boat()!=1)return;
                gold=c.gold;parties=c.parties.size();reward=n.offer(c,sail(35,CONVOY)).income();
                buy(c,sail(35,CONVOY));step(3);
            }
            case 3->{
                if(n.sailing()&&!c.mission.active()&&age>12&&camera==0){
                    check((boolean)SurveyFaces.read(s,"followShip"),"ship was not followed at departure");
                    visible(s,c);camera=1;capture("hail-sail");
                }
                if(!c.mission.active())return;
                check(c.mission.type==FieldMission.NAVAL&&a.available(c)&&n.contact()==-1&&n.escort()&&
                    c.parties.size()==parties+1&&n.due()==reward&&c.gold==gold,"first contact");
                ticket=c.mission.serial;
                check(key(c).equals("开口无名")&&!n.heavyRaider(c),"unexpected light opening");
                price=a.price(c);
                check(price==12+3*c.parties.get(c.encounter).count,"charge not based on crew");
                server(mc,SurveyHail::saved);step(4);
            }
            case 4->{printed("海寇快袭桨艇拦路，敌军 "+c.mission.forecast(c)+" 人");capture("hail-contact");click(s,236,69);step(5);}
            case 5->{
                var quote=a.terms(c);
                check(quote.price()==price&&quote.remaining()==gold-price&&quote.onDelivery()==reward&&
                    quote.afterFee()==reward-price&&quote.standing().total()==a.nerve(c),"wrong displayed terms");
                trace("HAIL_QUOTE price="+price+" left="+quote.remaining()+" paidDelivery="+quote.afterFee()+
                    " contributions="+quote.standing());
                quote(c);capture("hail-price");click(s,65,132);step(6);
            }
            case 6->{
                check(c.mission.serial==ticket&&a.available(c)&&c.gold==gold,"back charged");
                click(s,236,69);step(7);
            }
            case 7->{click(s,65,63);step(8);}
            case 8->{
                if(c.mission.active())return;
                check(a.passed()==1&&c.parties.size()==parties&&n.victories()==0&&n.defeats()==0,"paid combat");
                check(c.gold==gold-price+(n.sailing()?0:reward),"price debited twice");
                Net.send("hail",ticket,1);Net.send("withdraw",ticket,FieldMission.NAVAL);
                server(mc,SurveyHail::saved);
                trace("HAIL_PAID ticket="+ticket+" price="+price+" reserved="+reward+" delivered="+n.deliveries());
                step(9);
            }
            case 9->{
                if(n.sailing()||c.here!=35||!c.paused)return;
                check(c.gold==gold-price+reward&&n.deliveries()==1&&n.due()==0&&a.passed()==1&&
                    c.sales==0&&!a.speech(c).isEmpty(),"bad receipt");
                // A dock packet must leave the landing in view without pressing F.
                gold=c.gold;signatures=n.trips();server(mc,SurveyHail::saved);step(10);
            }
            case 10->{visible(s,c);check(!(boolean)SurveyFaces.read(s,"followShip"),"port still locked");capture("hail-delivery");buy(c,sail(30,CONVOY));step(11);}
            case 11->{
                if(n.sailing()&&!c.mission.active()&&age>12&&camera==1){
                    check((boolean)SurveyFaces.read(s,"followShip"),"outbound camera");
                    int mx=s.width/4,my=s.height/2;
                    s.mouseClicked(mx,my,2);s.mouseDragged(mx+25,my+9,2,25,9);s.mouseReleased(mx+25,my+9,2);
                    check(!(boolean)SurveyFaces.read(s,"followShip"),"drag kept lock");camera=2;
                    return;
                }
                if(camera==2&&!c.mission.active()&&age>16){
                    check(!(boolean)SurveyFaces.read(s,"followShip"),"next step re-locked");
                    s.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_F,0,0);
                    check((boolean)SurveyFaces.read(s,"followShip"),"F did not restore");camera=3;
                    trace("HAIL_CAMERA departure=true arrival=true drag=true follow=true");
                }
                if(!c.mission.active())return;
                check(camera==3,"camera route incomplete "+camera);
                check(n.contact()==-1&&n.heavyRaider(c)&&key(c).equals("开口无名重弩")&&!n.traffic.remembers(3)&&!n.traffic.remembers(4),
                    "anonymous toll entered the numbered ledger");
                check(c.mission.serial!=ticket&&a.available(c)&&a.nerve(c)<a.need(c)&&a.need(c)==(n.heavyRaider(c)?5:4)&&
                    a.previous(c)==0&&n.trips()==signatures+1,"no fresh challenge");
                Net.send("hail",ticket,1);
                ticket=c.mission.serial;resolution(mc,640,480,2);step(12);
            }
            case 12->{
                check(s.width==320&&s.height==240&&a.available(c)&&c.gold==gold,"old ticket paid or wrong resolution");
                printed("海寇重弩船拦路，敌军 "+c.mission.forecast(c)+" 人");
                capture("hail-heavy-small");click(s,236,69);step(13);
            }
            case 13->{quote(c);capture("hail-heavy-quote");step(31);}
            case 31->{printed(a.challenge(c));printed(a.memory(c));capture("hail-heavy-hint");click(s,65,84);step(14);}
            case 14->{
                if(!a.refused(c))return;
                check(c.mission.active()&&!a.available(c)&&n.escort()&&c.gold==gold,"bluff state");
                server(mc,SurveyHail::saved);
                Net.send("hail",ticket,1);step(15);
            }
            case 15->{
                check(a.refused(c)&&c.gold==gold,"second chance");
                capture("hail-refused");click(s,65,90);step(16);
            }
            case 16->{
                if(c.mission.active())return;
                check(n.returning()&&n.defeats()==0&&c.gold==gold&&c.paused&&
                    n.receipt().equals("没有交战，已掉头，返航无酬。旗舰耐久 96/96。空格返港"),"unfought retreat");
                Net.send("pause",0,0);step(17);
            }
            case 17->{
                if(n.sailing())return;
                check(c.here==35&&c.gold==gold&&c.paused&&n.deliveries()==1&&n.calls.passed()==1&&
                    c.parties.size()==parties&&n.traffic.cleared()==0&&n.due()==0&&n.hp()==n.maxHull(),"retreat payout");
                server(mc,SurveyHail::saved);step(18);
            }
            case 18->{
                server(mc,p->prepare(p,0));step(19);
            }
            case 19->{
                if(c.count()!=5||n.trips()!=leg||c.mission.active()||n.sailing())return;
                check(s.width==320&&s.height==240&&a.nerve(c)==3,"trial state");
                buy(c,consignment(c.here==30?35:30,2,1));step(20);
            }
            case 20->{
                if(!c.mission.active())return;
                check(n.contact()==3&&a.available(c)&&key(c).equals(CALL[leg])&&
                    a.previous(c)==(leg==0?0:1)&&a.need(c)==(leg==0?3:4),"wrong return "+leg+" at "+c.time+" "+key(c));
                printed("快袭桨艇 1 号拦路，敌军 "+c.mission.forecast(c)+" 人");
                ticket=c.mission.serial;click(s,236,69);step(21);
            }
            case 21->{
                quote(c);
                trace("HAIL_CREW leg="+leg+" time="+c.time+" opening="+key(c)+" previous="+a.previous(c)+" nerve="+a.nerve(c)+" need="+a.need(c));
                capture("hail-"+PICS[leg]);
                if(leg==1)step(23);
                else {click(s,65,leg==0?84:63);step(27);}
            }
            case 23->{
                printed(a.challenge(c));printed(a.memory(c));capture("hail-repeat-hint");
                click(s,65,84);step(24);
            }
            case 24->{
                if(!a.refused(c))return;
                check(key(c).equals("识破")&&a.previous(c)==1,"lost prior challenge");
                printed("海寇："+a.opening(c));capture("hail-recognized");
                click(s,65,90);step(25);
            }
            case 25->{
                if(c.mission.active())return;
                check(n.returning()&&c.paused&&n.receipt().equals("没有交战，已掉头。旗舰耐久 96/96。空格返港"),"retreat mislabeled");
                Net.send("pause",0,0);step(27);
            }
            case 27->{
                if(c.mission.active()||n.sailing()||!c.paused)return;
                check(n.trips()==leg+1&&n.battles()==0&&a.passed()==(leg<2?1:leg),"fake passage or battle");
                int next=++leg;server(mc,p->prepare(p,next));step(leg==4?28:19);
            }
            case 28->{
                if(c.count()!=3||n.trips()!=2||c.here!=35)return;
                check(c.gold==gold&&a.passed()==1&&n.deliveries()==1,"original trial changed");
                resolution(mc,width,height,scale);server(mc,SurveyHail::saved);step(29);
            }
            case 29->{
                recording=false;opening=normal=null;
                trace("HAIL_OK loads="+loads+" price="+price+" payout="+reward+" gold="+gold+
                    " passes="+a.passed()+" delivered="+n.deliveries()+" tactical=0 victories="+n.victories()+" defeats="+n.defeats()+" crewReturns="+leg+" small=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable failure){
            recording=false;
            if(width>0)resolution(mc,width,height,scale);
            trace("HAIL_ERROR phase="+phase+" age="+age+" "+failure);failure.printStackTrace();mc.stop();
        }
    }
}
