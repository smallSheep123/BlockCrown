package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Enterprise;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.LevelResource;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.sim.Enterprise.*;
import static java.lang.Math.*;

/**
 * Isolated development world. No fixtures: start in the village with the
 * original purse and three comrades, click the actual market and ledger,
 * and allow the simulation clock to buy the ingredients and move the goods.
 */
final class SurveyEnterprise {
    private static int phase,age,frames,arrival,partySize,cash,stock,load,daily;
    private static volatile boolean waiting;
    private static volatile Throwable failed;
    private static Enterprise.Offer opening,carriage,receipt;
    private static int[] roster;
    private SurveyEnterprise(){}
    private static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);}
    private static void stage(int n){phase=n;age=0;}
    private static Campaign read(CampaignScreen screen)throws ReflectiveOperationException{
        var f=CampaignScreen.class.getDeclaredField("c");
        f.setAccessible(true);
        return (Campaign)f.get(screen);
    }
    private record Panel(int x,int y,int w,int h){
        void click(CampaignScreen s,int a,int b){
            check(s.mouseClicked(x+a,y+b,0),"control "+a+","+b+" at "+phase);
        }
        void tab(CampaignScreen s,int n){click(s,6+(w-12)*(2*n+1)/6,32);}
        void bottom(CampaignScreen s){click(s,w/2,h-13);}
    }
    private static Panel panel(CampaignScreen s){
        var bounds=SurveyMarketPanel.bounds(s);
        return new Panel(bounds.x(),bounds.y(),bounds.w(),bounds.h());
    }
    private static int[] people(Campaign c){return c.roster.people(c).stream().mapToInt(s->s.id).toArray();}
    private static void checkpoint(Minecraft mc,Campaign expected,String label){
        waiting=true;
        SurveyTowns.drive(mc,p->{
            try{
                check(scratch!=null&&scratch.startsWith("Survey")&&p.getServer().getWorldPath(LevelResource.ROOT)
                    .toAbsolutePath().normalize().getFileName().toString().equals(scratch),"outside scratch world");
                CampaignData data=CampaignData.get(p);
                Campaign c=data.state;
                check(c.seed==143748L&&c.time==expected.time&&c.gold==expected.gold&&c.paused,"client and server disagree");
                check(c.count()==3&&c.parties.size()==partySize&&java.util.Arrays.equals(roster,people(c)),"roster changed");
                check(c.battles==0&&c.encounter<0&&c.enterprise.valid(c)&&c.roster.valid(c),"field state");
                var restored=CampaignData.load(data.save(new CompoundTag())).state;
                check(restored.time==c.time&&restored.gold==c.gold&&restored.random==c.random&&restored.enterprise.valid(restored)
                    &&restored.enterprise.receipt().equals(c.enterprise.receipt())&&restored.enterprise.count()==c.enterprise.count()
                    &&restored.enterprise.returns()==c.enterprise.returns()&&restored.enterprise.margins()==c.enterprise.margins(),"save reload");
                var a=c.enterprise.freight();var b=restored.enterprise.freight();
                check(a==null?b==null:b!=null&&a.balance()==b.balance()&&a.cargo()==b.cargo()&&a.steps()==b.steps()
                    &&a.x()==b.x()&&a.y()==b.y()&&a.market()==b.market()&&a.moving()==b.moving(),"save transport");
                var packet=expected.enterprise.freight();
                check(a==null?packet==null:packet!=null&&a.steps()==packet.steps()&&a.cargo()==packet.cargo()
                    &&a.x()==packet.x()&&a.y()==packet.y()&&a.market()==packet.market()
                    &&c.enterprise.accompanying(c)==expected.enterprise.accompanying(expected)
                    &&c.marchSpeed()==expected.marchSpeed(),"map packet differs from saved transport");
                var shop=c.enterprise.shop(0);
                check(shop==null||shop.stock()==restored.enterprise.shop(0).stock()&&shop.funds()==restored.enterprise.shop(0).funds(),"save shop");
                trace("ENTERPRISE_SAVED "+label+" time="+c.time+" gold="+c.gold+" hands="+c.count()+
                    (shop==null?"":" till="+shop.funds()+" stock="+shop.stock())+
                    (a==null?"":" boxes="+a.cargo()+" balance="+a.balance()+" left="+a.steps()));
            }catch(Throwable t){failed=t;}finally{waiting=false;}
        });
    }
    private static void pass(Campaign c,int hours,int next){
        arrival=c.time+hours*10;
        Net.send("speed",4,0);Net.send("wait",hours,0);stage(next);
    }
    private static boolean reached(Campaign c){
        if(!c.paused||c.time<arrival)return false;
        check(c.time==arrival&&c.here==0&&c.encounter<0,"unexpected clock");
        return true;
    }
    private static void run(Minecraft mc)throws Exception{
        if(failed!=null)throw new AssertionError(failed);
        if(waiting)return;
        if(++age>530||++frames>1600)throw new AssertionError("stalled "+phase+" "+mc.screen);
        if(!(mc.screen instanceof CampaignScreen s)||age<6||!SurveyMarketPanel.painted(s))return;
        Campaign c=read(s);var p=panel(s);var e=c.enterprise;
        var shop=e.shop(0);var f=e.freight();
        switch(phase){
            case 0->{
                check(c.seed==143748L&&c.time==60&&c.here==0&&c.gold==200&&c.count()==3&&e.count()==0,"not a fresh campaign");
                roster=people(c);partySize=c.parties.size();
                checkpoint(mc,c,"origin");
                s.keyPressed(70,0,0);s.showPage(2);stage(1);
            }
            case 1->{if(SurveyMarketPanel.enterprise(s))stage(2);}
            case 2->{
                opening=e.offer(c,OPEN);
                check(opening.enabled()&&opening.cost()==94,"opening price");
                capture("enterprise-workshop");p.bottom(s);stage(3);
            }
            case 3->{
                if(shop==null)return;
                check(c.gold==200-opening.cost()&&shop.kind()==BAKER&&shop.funds()==30&&shop.runs()==0,"incorrect till");
                p.tab(s,2);stage(4);
            }
            case 4->{
                carriage=e.routes(c).get(0);
                check(carriage.enabled()&&carriage.profit()>0&&carriage.market()!=c.here,"no viable quote");
                stock=c.sites.get(0).stock[carriage.item()];
                cash=c.gold;
                capture("enterprise-quotes");p.bottom(s);stage(5);
            }
            case 5->{
                if(f==null)return;
                check(f.moving()&&f.cargo()==carriage.amount()&&f.market()==carriage.market()&&c.gold==cash-carriage.cost()&&
                    c.sites.get(0).stock[carriage.item()]==stock-carriage.amount()&&f.balance()==0,"dispatch or loading");
                trace("ENTERPRISE_DISPATCH goods="+carriage.item()+" n="+f.cargo()+" fee="+f.fee()+" paid="+f.cost()+" origin="+f.home()+" destination="+f.market());
                Net.send("enterprise",carriage.code(),carriage.stamp());pass(c,6,6);
            }
            case 6->{
                if(!reached(c))return;
                check(f!=null&&f.moving()&&f.steps()>0&&e.runs()==1&&hypot(f.x()-c.x,f.y()-c.y)>2
                    &&c.gold==cash-carriage.cost(),"clone or stalled cart "+(f==null?"absent":f.x()+","+f.y()+" left="+f.steps()+" paid="+c.gold));
                checkpoint(mc,c,"in_transit");stage(7);
            }
            case 7->{capture("enterprise-trace");p.click(s,p.w*3/4,p.h-13);stage(8);}
            case 8->{capture("enterprise-road");pass(c,20,9);}
            case 9->{
                if(!reached(c))return;
                check(f!=null&&!f.moving()&&f.sold()==f.sent()&&f.balance()>0&&e.returns()==1&&shop.runs()==1
                    &&shop.sold()>shop.paid()&&shop.funds()==30+shop.sold()-shop.paid(),"no delivery or workshop income");
                checkpoint(mc,c,"back");s.showPage(2);stage(10);
            }
            case 10->{if(SurveyMarketPanel.enterprise(s))stage(11);}
            case 11->{
                capture("enterprise-ledger");cash=c.gold;daily=shop.funds();
                p.click(s,p.w-58,52);stage(81);
            }
            case 81->{
                Object ledger=SurveyFaces.read(s,"enterprise");
                check((boolean)SurveyFaces.read(ledger,"details")&&(int)SurveyFaces.read(ledger,"tab")==1
                    &&shop.funds()==daily&&c.gold==cash&&daily==30+shop.sold()-shop.paid(),"missing daily statement");
                capture("enterprise-daily");
                trace("ENTERPRISE_DAILY sold="+shop.moved()+" receipts="+shop.sold()+" costs="+shop.paid()+" balance="+shop.funds());
                p.bottom(s);stage(82);
            }
            case 82->{
                Object ledger=SurveyFaces.read(s,"enterprise");
                check(!(boolean)SurveyFaces.read(ledger,"details")&&shop.funds()==daily&&c.gold==cash,"statement affected money");
                p.tab(s,2);stage(12);
            }
            case 12->{
                receipt=e.offer(c,COLLECT);
                check(receipt.enabled()&&receipt.gross()==f.balance(),"receivable");
                cash=c.gold;capture("enterprise-return");p.bottom(s);stage(13);
            }
            case 13->{
                if(f!=null)return;
                check(c.gold==cash+receipt.gross()&&e.margins()==receipt.gross()-carriage.cost(),"invoice mismatch");
                Net.send("enterprise",receipt.code(),receipt.stamp());
                p.tab(s,1);stage(14);
            }
            case 14->{
                check(c.gold==cash+receipt.gross(),"duplicate receipt");
                daily=e.offer(c,DRAW).gross();
                p.click(s,p.w*3/4,p.h-32);stage(15);
            }
            case 15->{
                if(shop.funds()!=30)return;
                check(daily>0&&c.gold==cash+receipt.gross()+daily,"daily profit not received");
                p.click(s,p.w/4,p.h-51);stage(16);
            }
            case 16->{
                if(!shop.hold())return;
                pass(c,18,17);
            }
            case 17->{
                if(!reached(c))return;
                check(shop.stock()==8&&shop.sold()==0&&shop.runs()==2,"goods not retained");
                load=c.cargo[0];stage(18);
            }
            case 18->{capture("enterprise-store");p.click(s,p.w*3/4,p.h-51);stage(19);}
            case 19->{
                if(shop.stock()!=0)return;
                check(c.cargo[0]==load+8&&e.runs()==1&&e.returns()==1,"bread not issued");
                checkpoint(mc,c,"final");stage(20);
            }
            case 20->{p.tab(s,2);stage(21);}
            case 21->{p.bottom(s);stage(22);}
            case 22->{
                if(f==null)return;
                check(e.runs()==2&&e.offer(c,ESCORT).enabled(),"second charter cannot be accompanied");
                p.click(s,p.w/4,p.h-13);stage(23);
            }
            case 23->{
                if(c.paused||c.here>=0)return;
                check(e.accompanying(c)&&c.x==f.x()&&c.y==f.y()&&f.steps()==c.path.size(),"unequal pace");
                if(hypot(c.x-c.sites.get(0).x,c.y-c.sites.get(0).y)<5)return;
                Net.send("pause",0,0);stage(24);
            }
            case 24->{
                if(!c.paused)return;
                check(c.encounter<0&&e.accompanying(c)&&c.marchSpeed()<=7.2*1.22,"march pause");
                checkpoint(mc,c,"escort");
                capture("enterprise-escort-map");s.showPage(2);stage(25);
            }
            case 25->{if(SurveyMarketPanel.enterprise(s))stage(26);}
            case 26->{
                capture("enterprise-escort");Net.send("stop",0,0);stage(27);
            }
            case 27->{
                if(!c.path.isEmpty())return;
                check(!e.accompanying(c)&&f.moving()&&f.steps()>0&&e.runs()==2&&e.returns()==1,"failed to detach");
                trace("ENTERPRISE_OK noFixture=true market=true paid="+carriage.cost()+" returned="+receipt.gross()+
                    " net="+e.margins()+" bakery="+daily+" bread=8 roster=3 saved=true escort=true detach=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError();
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable problem){
            trace("ENTERPRISE_ERROR phase="+phase+" age="+age+" "+problem);problem.printStackTrace();mc.stop();
        }
    }
}
