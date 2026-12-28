package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalTraffic;
import cn.blockcrown.sim.Realm;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import java.util.Objects;
import static cn.blockcrown.Survey.*;
import static java.lang.Math.*;

/** Two live merchant calls at one wharf. Only the initial walk to port
 * is staged. The ship, waits, offers, signatures and return run normally. */
final class SurveyCharters {
    private static int phase,age,frames,cash,stock,highCash,lowCash;
    private static volatile boolean waiting;
    private static volatile Throwable failed;
    private static NavalTraffic.Tender high,low;
    private static Naval.Offer expired,renewed;
    private SurveyCharters(){}
    private static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);}
    private static void stage(int n){phase=n;age=0;}
    private static Campaign read(CampaignScreen screen)throws ReflectiveOperationException{
        var f=CampaignScreen.class.getDeclaredField("c");
        f.setAccessible(true);
        return (Campaign)f.get(screen);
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
    private record Panel(int x,int y,int w,int h){
        void click(CampaignScreen s,int a,int b){
            check(s.mouseClicked(x+a,y+b,0),"control "+a+","+b+" at "+phase);
        }
        void bottom(CampaignScreen s){click(s,w/2,h-14);}
    }
    private static Panel panel(CampaignScreen s){
        var bounds=SurveyMarketPanel.bounds(s);
        return new Panel(bounds.x(),bounds.y(),bounds.w(),bounds.h());
    }
    private static Object shown(CampaignScreen s,String field)throws ReflectiveOperationException{
        var book=CampaignScreen.class.getDeclaredField("harbour");
        book.setAccessible(true);
        var f=book.getType().getDeclaredField(field);
        f.setAccessible(true);
        return f.get(book.get(s));
    }
    private static void checkpoint(Minecraft mc,Campaign preview,String label,boolean stage){
        waiting=true;
        SurveyTowns.drive(mc,p->{
            try{
                check("charters".equals(System.getProperty("blockcrown.survey"))&&scratch!=null&&scratch.startsWith("Survey")&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(scratch)&&
                    p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&
                    p.getServer().isSingleplayerOwner(p.getGameProfile()),"outside new Survey world");
                var data=CampaignData.get(p);var c=data.state;
                var restored=CampaignData.load(data.save(new CompoundTag())).state;
                var n=c.naval;var r=restored.naval;
                check(n.valid(c)&&r.valid(restored)&&c.paused&&restored.paused&&
                    c.time==preview.time&&restored.time==c.time&&c.random==restored.random&&
                    c.gold==preview.gold&&c.gold==restored.gold&&c.here==restored.here&&c.here==preview.here&&
                    n.hired()==preview.naval.hired()&&n.hired()==r.hired()&&n.escrow()==r.escrow()&&
                    n.promised()==r.promised()&&n.destination()==r.destination()&&n.sailing()==r.sailing()&&
                    n.contracts()==r.contracts()&&n.traffic.sales()==r.traffic.sales(),"packet vs save "+label);
                if(stage){
                    check(c.seed==143748L&&c.time==60&&c.here==0&&c.gold==200&&c.count()==3&&n.boat()==0,"not a fresh campaign");
                    var port=Realm.PLACES[31];c.setFoot(port.bx(),port.bz(),true);
                    data.setDirty();Net.sendView(p,c,0);
                }else{
                    check(c.sites.get(31).stock[low.item()]==restored.sites.get(31).stock[low.item()]&&
                        c.sites.get(low.port()).cash==restored.sites.get(low.port()).cash&&
                        Objects.equals(n.traffic.at(c,low.vessel()),r.traffic.at(restored,low.vessel())),"merchant reload "+label);
                    trace("CHARTERS_SAVED "+label+" time="+c.time+" hired="+n.hired()+" escrow="+n.escrow()+" purse="+c.gold);
                }
            }catch(Throwable t){failed=t;}finally{waiting=false;}
        });
    }
    private static void run(Minecraft mc)throws Exception{
        if(failed!=null)throw new AssertionError(failed);
        if(++frames>4200||++age>900)throw new AssertionError("stalled "+phase+" "+mc.screen);
        if(waiting||!(mc.screen instanceof CampaignScreen s)||age<7||!painted(s))return;
        var c=read(s);var n=c.naval;var p=panel(s);
        switch(phase){
            case 0->{checkpoint(mc,c,"quay",true);stage(1);}
            case 1->{
                if(c.here!=31)return;
                Net.send("speed",4,0);s.keyPressed(70,0,0);s.showPage(2);stage(2);
            }
            case 2->{if(SurveyMarketPanel.harbour(s))stage(3);}
            case 3->{p.bottom(s);stage(4);}
            case 4->{
                if(n.boat()!=1)return;
                check(n.moored()==31&&c.gold==136&&c.time==60,"purchase");
                Net.send("wait",24,0);stage(5);
            }
            case 5,6,7->{
                int wanted=phase==5?300:phase==6?540:740;
                if(!c.paused||c.time<wanted)return;
                check(c.time==wanted&&c.here==31&&!n.sailing(),"timing "+c.time);
                if(phase<7){Net.send("wait",phase==5?24:20,0);stage(phase+1);return;}
                high=n.traffic.best(c);
                check(high!=null&&high.port()==30,"missing high bid");
                low=n.traffic.nextTender(c,high.vessel());
                check(low!=null&&low.port()==35&&low.fee()<high.fee(),"missing second destination");
                trace("CHARTERS_DOCK time="+c.time+" first="+high+" second="+low);
                p.click(s,p.w*5/8,73);stage(8);
            }
            case 8->{p.click(s,p.w-34,93);stage(9);}
            case 9,10,11,12->{
                var active=phase%2==1?high:low;
                var q=n.offer(c,Naval.charter(active.vessel()));
                check(active.equals(shown(s,"chosenTender"))&&q.enabled()&&q.equals(shown(s,"contractQuote"))&&
                    q.income()==active.fee()&&q.cargoValue()==active.cash()&&q.accepted()==active.count(),"bad displayed ticket");
                if(phase==9)capture("charters-high");
                if(phase<12){p.click(s,p.w-28,51);stage(phase+1);return;}
                capture("charters-other");expired=q;Net.send("wait",1,0);stage(13);
            }
            case 13->{
                if(c.time<750||!c.paused)return;
                renewed=n.offer(c,expired.code());
                check(c.time==750&&low.equals(n.traffic.tender(c,low.vessel()))&&renewed.enabled()&&
                    expired.stamp()!=renewed.stamp()&&expired.equals(shown(s,"contractQuote")),"lost expired ticket");
                // Wait one extra render after the network update. The old
                // signature area must have no live action, even before the
                // server's independent check on an explicit stale packet.
                cash=c.gold;stock=c.sites.get(31).stock[low.item()];
                highCash=c.sites.get(high.port()).cash;lowCash=c.sites.get(low.port()).cash;
                stage(14);
            }
            case 14->{
                capture("charters-expired");
                check(!s.mouseClicked(p.x+p.w/2,p.y+p.h-14,0),"expired signature still clickable");
                Net.send("naval",expired.code(),expired.stamp());stage(15);
            }
            case 15->{
                check(!n.sailing()&&n.hired()==-1&&c.gold==cash&&c.sites.get(31).stock[low.item()]==stock&&
                    c.sites.get(low.port()).cash==lowCash&&c.sites.get(high.port()).cash==highCash,"expired signature accepted");
                checkpoint(mc,c,"expired",false);
                p.click(s,p.w/2,91);stage(16);
            }
            case 16->{
                check(low.equals(shown(s,"chosenTender"))&&renewed.equals(shown(s,"contractQuote")),"recheck changed ship");
                p.click(s,p.w-28,51);stage(17);
            }
            case 17->{
                expired=n.offer(c,Naval.charter(high.vessel()));
                check(high.equals(shown(s,"chosenTender"))&&expired.equals(shown(s,"contractQuote")),"did not reselect top bid");
                Net.send("wait",1,0);stage(18);
            }
            case 18->{
                if(c.time<760||!c.paused)return;
                check(c.time==760&&n.traffic.tender(c,high.vessel())==null&&low.equals(n.traffic.best(c))&&
                    high.equals(shown(s,"chosenTender"))&&expired.equals(shown(s,"contractQuote")),"departed ship replaced");
                // The first merchant sailed independently and may have paid
                // for a shipment. Rebase the accounts before testing clicks.
                cash=c.gold;stock=c.sites.get(31).stock[low.item()];
                highCash=c.sites.get(high.port()).cash;lowCash=c.sites.get(low.port()).cash;
                renewed=n.offer(c,Naval.charter(low.vessel()));stage(19);
            }
            case 19->{
                capture("charters-gone");
                check(!s.mouseClicked(p.x+p.w/2,p.y+p.h-14,0),"departed bid adopted new signature");
                Net.send("naval",expired.code(),expired.stamp());stage(20);
            }
            case 20->{
                check(!n.sailing()&&n.hired()==-1&&c.gold==cash&&c.sites.get(31).stock[low.item()]==stock&&
                    c.sites.get(low.port()).cash==lowCash&&c.sites.get(high.port()).cash==highCash,"substitution after departure");
                p.click(s,p.w/2,91);stage(21);
            }
            case 21->{
                check(low.equals(shown(s,"chosenTender"))&&renewed.equals(shown(s,"contractQuote")),"replacement not acknowledged");
                p.bottom(s);Net.send("stop",0,0);stage(22);
            }
            case 22->{
                if(!n.sailing()||!c.paused)return;
                check(n.escort()&&n.hired()==low.vessel()&&n.destination()==low.port()&&n.promised()==low.fee()&&
                    n.escrow()==low.cash()&&n.cargoValue()==low.cash()&&n.valid(c)&&c.gold==cash&&
                    c.sites.get(31).stock[low.item()]==stock-low.count()&&c.sites.get(low.port()).cash==lowCash-low.cash()&&
                    c.sites.get(high.port()).cash==highCash,"wrong merchant, cargo or reserve");
                Net.send("naval",renewed.code(),renewed.stamp());s.showPage(2);stage(23);
            }
            case 23->{
                check(n.hired()==low.vessel()&&c.sites.get(31).stock[low.item()]==stock-low.count()&&
                    c.sites.get(low.port()).cash==lowCash-low.cash(),"duplicate payment");
                checkpoint(mc,c,"signed",false);stage(24);
            }
            case 24->{capture("charters-signed");p.click(s,p.w*3/4,p.h-14);stage(25);}
            case 25->{
                if(n.sailing()||!c.paused)return;
                check(c.here==31&&n.moored()==31&&n.hired()==-1&&n.escrow()==0&&n.contracts()==0&&
                    c.gold==cash&&!n.escort()&&!c.mission.active(),"unexpected payment or lost release");
                checkpoint(mc,c,"released",false);stage(26);
            }
            case 26->{
                trace("CHARTERS_OK first="+(high.vessel()+1)+" chosen="+(low.vessel()+1)+" port="+low.port()+
                    " staleRejected=true goneRejected=true replayRejected=true returned="+c.here+" saves=3 frames="+frames);
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable problem){
            trace("CHARTERS_ERROR phase="+phase+" age="+age+" "+problem);problem.printStackTrace();mc.stop();
        }
    }
}
