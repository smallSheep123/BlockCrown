package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Enterprise;
import cn.blockcrown.sim.FieldMission;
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

/** Real wagon and ship invoices. The sole fixture is moving the captain to
 * the coast after the opening wagon has already sold and closed its account. */
final class SurveyTransit {
    private static int phase,age,frames,balance,proceeds,capital,price,token,fare,stock;
    private static volatile boolean waiting;
    private static volatile Throwable failed;
    private static Enterprise.Offer outward,order;
    private static NavalTraffic.Tender hire;
    private static Naval.Offer cargo,sale;
    private SurveyTransit(){}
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
    private static void checkpoint(Minecraft mc,Campaign preview,String label,boolean relocate){
        waiting=true;
        SurveyTowns.drive(mc,p->{
            try{
                check(scratch!=null&&scratch.startsWith("Survey")&&p.getServer().getWorldPath(LevelResource.ROOT)
                    .toAbsolutePath().normalize().getFileName().toString().equals(scratch)&&
                    p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"outside fresh Survey world");
                var data=CampaignData.get(p);var c=data.state;
                var restored=CampaignData.load(data.save(new CompoundTag())).state;
                check(c.naval.valid(c)&&restored.naval.valid(restored)&&restored.enterprise.valid(restored)&&restored.mission.valid(restored)&&
                    c.paused&&c.random==restored.random&&preview.time==c.time&&restored.time==c.time&&c.count()==3&&
                    c.gold==preview.gold&&c.gold==restored.gold&&c.here==preview.here&&c.here==restored.here&&
                    c.enterprise.margins()==restored.enterprise.margins()&&c.naval.hold()==restored.naval.hold()&&
                    c.naval.hired()==restored.naval.hired()&&c.naval.traffic.sales()==restored.naval.traffic.sales()&&
                    c.naval.escrow()==restored.naval.escrow()&&c.naval.cargoValue()==restored.naval.cargoValue()&&
                    c.naval.promised()==restored.naval.promised()&&
                    c.naval.traffic.raids()==restored.naval.traffic.raids()&&c.naval.contracts()==restored.naval.contracts()&&
                    c.naval.traffic.cleared()==0&&c.mission.serial==restored.mission.serial,"packet vs disk "+label);
                var f=c.enterprise.freight();var g=restored.enterprise.freight();
                check(f==null?g==null:g!=null&&Objects.equals(f.order(),g.order())&&f.cargo()==g.cargo()&&f.balance()==g.balance(),"cargo lost");
                if(c.naval.hired()>=0){
                    int id=c.naval.hired();
                    check(Objects.equals(c.naval.traffic.at(c,id),restored.naval.traffic.at(restored,id))&&restored.naval.escort(),
                        "lost merchant identity");
                }
                trace("TRANSIT_SAVED "+label+" time="+c.time+" here="+c.here+" purse="+c.gold+" hired="+c.naval.hired()+" hold="+c.naval.hold());
                if(relocate){
                    check(c.here==0&&c.time==320&&f==null&&c.enterprise.returns()==1&&c.encounter<0&&c.naval.boat()==0,"unsettled handoff");
                    var port=Realm.PLACES[30];c.setFoot(port.bx(),port.bz(),true);
                    data.setDirty();Net.sendView(p,c,0);
                }
            }catch(Throwable t){failed=t;}finally{waiting=false;}
        });
    }
    private static void run(Minecraft mc)throws Exception{
        if(failed!=null)throw new AssertionError(failed);
        if(++frames>4600||++age>980)throw new AssertionError("stalled "+phase+" "+mc.screen);
        if(waiting||!(mc.screen instanceof CampaignScreen s)||age<7||!painted(s))return;
        Campaign c=read(s);var p=panel(s);var e=c.enterprise;var f=e.freight();var n=c.naval;
        switch(phase){
            case 0->{
                check(c.seed==143748L&&c.time==60&&c.here==0&&c.gold==200&&c.count()==3,"not a fresh campaign");
                Net.send("speed",4,0);s.keyPressed(70,0,0);s.showPage(2);stage(1);
            }
            case 1->{if(SurveyMarketPanel.enterprise(s))stage(2);}
            case 2->{p.click(s,p.w-28,32);stage(3);}
            case 3->{
                outward=e.routes(c).get(0);
                check(outward.enabled()&&outward.item()==3&&outward.cost()==73,"opening invoice");
                p.bottom(s);stage(4);
            }
            case 4->{
                if(f==null)return;
                check(f.waiting(c)&&f.order()==null&&c.gold==200-outward.cost(),"not a new cart");
                p.click(s,p.w/2,p.h-32);stage(5);
            }
            // The picker opens one item after the original wool. Select timber.
            case 5->{p.click(s,18,51);stage(6);}
            case 6->{p.click(s,18,51);stage(7);}
            case 7->{
                order=e.offer(c,Enterprise.RETURN+2);check(order.enabled(),"no timber");
                capture("transit-backhaul");p.click(s,p.w*3/4,p.h-14);stage(8);
            }
            case 8->{
                if(f.order()==null)return;
                check(f.order().item()==2&&f.order().limit()==order.amount()&&f.order().ceiling()==order.fee(),"wrong instruction");
                checkpoint(mc,c,"signed",false);stage(9);
            }
            case 9->{Net.send("enterprise",order.code(),order.stamp());Net.send("wait",24,0);stage(10);}
            case 10->{
                if(!c.paused||c.time<300)return;
                check(c.time==300&&f!=null&&f.back()&&f.loadedBack()&&f.item()==2&&f.original()==3&&f.cargo()==14,"not bought on return");
                check(f.balance()+f.order().paid()==outward.gross()&&f.order().paid()<=order.fee()*f.cargo(),"fictitious invoice");
                checkpoint(mc,c,"inbound",false);stage(11);
            }
            case 11->{Net.send("wait",2,0);stage(12);}
            case 12->{
                if(!c.paused||c.time<320)return;
                check(f!=null&&!f.moving()&&f.loadedBack()&&f.sold()==f.sent(),"stranded driver");
                balance=f.balance();proceeds=e.offer(c,Enterprise.RESALE).gross();capital=c.gold;
                check(balance>0&&proceeds>0,"no real sale");
                capture("transit-stock");p.click(s,p.w*3/4,p.h-32);stage(13);
            }
            case 13->{
                if(f==null||f.cargo()>0)return;
                check(c.gold==capital+proceeds&&e.offer(c,Enterprise.COLLECT).gross()==balance,"wrong local payment");
                p.bottom(s);stage(14);
            }
            case 14->{
                if(f!=null)return;
                check(e.margins()==balance+proceeds-outward.cost()&&c.gold==capital+balance+proceeds,"double charge");
                if(!SurveyMarketPanel.leaveEnterprise(s))return;
                trace("TRANSIT_WAGON sold="+outward.gross()+" backhaul="+order.amount()+" sales="+proceeds+" cash="+balance+" margin="+e.margins());
                checkpoint(mc,c,"balance",true);stage(15);
            }
            case 15->{if(c.here!=30)return;s.keyPressed(70,0,0);s.showPage(2);stage(16);}
            case 16->{if(SurveyMarketPanel.harbour(s))stage(17);}
            case 17->{p.bottom(s);stage(18);}
            case 18->{
                if(n.boat()!=1)return;
                check(n.moored()==30&&n.hold()==0&&c.time==320,"not berthed");
                p.click(s,p.w-81,10);stage(19);
            }
            case 19->{p.click(s,p.w-23,53);stage(20);}
            case 20->{p.click(s,p.w-23,53);stage(21);}
            case 21->{p.click(s,p.w-20,73);stage(22);} // +1 at right edge, not +5
            case 22->{
                stock=c.sites.get(30).stock[2];capital=c.gold;
                cargo=n.offer(c,Naval.batch(Naval.PURCHASE,2,2));check(cargo.enabled(),cargo.block());
                capture("transit-manifest");p.bottom(s);stage(23);
            }
            case 23->{
                if(n.hold()==0)return;
                check(n.hold()==2&&n.good()==2&&c.gold==capital-cargo.cost()&&c.sites.get(30).stock[2]==stock-2,"wrong ship invoice "+n.good()+" x"+n.hold()+" purse="+c.gold);
                Net.send("naval",cargo.code(),cargo.stamp());
                p.click(s,p.w-81,10);stage(24);
            }
            case 24->{check(n.hold()==2,"purchase replay");p.click(s,p.w*5/8,73);stage(25);}
            case 25->{p.click(s,p.w-34,93);stage(26);}
            case 26->{
                hire=n.traffic.best(c);
                check(hire!=null&&hire.port()==35,"no real charter");
                var q=n.offer(c,Naval.charter(hire.vessel()));
                check(q.enabled()&&q.accepted()==hire.count()&&q.cargoValue()==hire.cash()&&
                    q.escrow()==hire.cash()&&q.income()==hire.fee(),"charter quote");
                trace("TRANSIT_HIRE vessel="+hire.vessel()+" n="+hire.count()+" goods="+hire.item()+" cash="+hire.cash()+" share="+hire.fee());
                capture("transit-hire");p.bottom(s);stage(27);
            }
            case 27->{
                if(!c.mission.active())return;
                check(c.mission.type==FieldMission.NAVAL&&c.mission.action==Naval.CONVOY&&n.hired()==hire.vessel()&&n.contact()>=3&&
                    n.escort()&&n.hold()==2&&n.traffic.at(c,n.hired()).loaded()&&
                    n.escrow()==hire.cash()&&n.promised()==hire.fee()&&n.due()==hire.fee(),"missing convoy");
                token=c.mission.serial;checkpoint(mc,c,"intercept",false);stage(28);
            }
            case 28->{capture("transit-threat");Net.send("withdraw",token,FieldMission.NAVAL);stage(29);}
            case 29->{
                if(c.mission.active()||!n.returning())return;
                // An unanswered contact has no deployed crew or combat loss.
                check(c.paused&&n.hold()==2&&n.hired()==hire.vessel()&&n.defeats()==0&&n.victories()==0&&
                    n.escrow()==hire.cash()&&n.due()==0,"withdrawal");
                Net.send("withdraw",token,FieldMission.NAVAL);Net.send("pause",0,0);stage(30);
            }
            case 30->{
                if(n.sailing())return;
                check(c.here==30&&n.moored()==30&&n.hired()==-1&&n.contracts()==0&&n.defeats()==0&&n.escrow()==0&&n.hold()==2,"merchant released twice");
                checkpoint(mc,c,"unpaid",false);
                s.keyPressed(70,0,0);s.showPage(2);stage(31);
            }
            case 31->{if(SurveyMarketPanel.harbour(s))stage(32);}
            case 32->{p.click(s,25,52);stage(33);}
            case 33->{p.click(s,30,73);stage(34);}
            case 34->{
                var q=n.offer(c,Naval.sail(Naval.NORTH,Naval.PASSAGE));
                check(q.enabled(),q.block());fare=q.cost();capital=c.gold;
                capture("transit-north");p.bottom(s);stage(35);
            }
            case 35->{
                if(!n.sailing()&&c.here!=Naval.NORTH)return;
                if(n.sailing()){
                    check(n.destination()==Naval.NORTH&&!n.escort()&&n.hold()==2,"wrong port");
                    return;
                }
                check(c.paused&&c.here==25&&n.moored()==25&&n.hold()==2&&c.sites.get(25).faction==4&&c.gold==capital-fare,"foreign arrival");
                s.keyPressed(70,0,0);s.showPage(2);stage(36);
            }
            case 36->{if(SurveyMarketPanel.harbour(s))stage(37);}
            case 37->{p.click(s,p.w-25,33);stage(38);}
            case 38->{
                sale=n.offer(c,Naval.SELL);stock=c.sites.get(25).stock[2];price=c.sites.get(25).cash;capital=c.gold;
                check(sale.enabled()&&sale.quantity()==2&&sale.income()>0,"foreign resale");
                capture("transit-quay");p.click(s,p.w*3/4,88);stage(39);
            }
            case 39->{
                if(n.hold()>0)return;
                check(c.gold==capital+sale.income()&&c.sites.get(25).cash==price-sale.income()&&c.sites.get(25).stock[2]==stock+2,"market balance");
                Net.send("naval",sale.code(),sale.stamp());stage(40);
            }
            case 40->{
                check(c.gold==capital+sale.income()&&n.trips()==2&&n.contracts()==0&&n.hold()==0&&n.defeats()==0&&n.escrow()==0,"replayed receipt");
                checkpoint(mc,c,"sold",false);stage(41);
            }
            case 41->{
                trace("TRANSIT_OK fixture=relocation30 margin="+e.margins()+" held=2 convoy="+hire.vessel()+
                    " withdrew=true north="+c.here+" fare="+fare+" sale="+sale.income()+" replay=true reloaded=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError(phase);
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable problem){
            trace("TRANSIT_ERROR phase="+phase+" age="+age+" "+problem);problem.printStackTrace();mc.stop();
        }
    }
}
