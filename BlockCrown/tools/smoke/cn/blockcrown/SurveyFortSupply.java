package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Enterprise;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.LevelResource;
import java.util.Arrays;
import static cn.blockcrown.Survey.*;
import static java.lang.Math.*;

/** Real unmodified opening, hauls and budget. Only the Survey scratch world
 * may be read back from the server. All changes go through the game commands. */
final class SurveyFortSupply {
    private static int phase,age,frames,arrival,site=-1,side,estimate,purse,treasury,till,guards,time;
    private static int[] roster,stock;
    private static Enterprise.Offer contract;
    private static String prior;
    private static volatile boolean waiting;
    private static volatile Throwable failed;
    private SurveyFortSupply(){}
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
        void bottom(CampaignScreen s){click(s,w/2,h-13);}
    }
    private static Panel panel(CampaignScreen s){
        var bounds=SurveyMarketPanel.bounds(s);
        return new Panel(bounds.x(),bounds.y(),bounds.w(),bounds.h());
    }
    private static int[] people(Campaign c){return c.roster.people(c).stream().mapToInt(s->s.id).toArray();}
    private static void verify(Campaign c,boolean filled){
        var s=c.sites.get(site);
        int paid=filled?contract.gross():0;
        check(c.time==time&&c.here==site&&c.paused&&c.seed==143748L,"clock");
        check(c.count()==3&&Arrays.equals(roster,people(c))&&s.guards()==guards,"player or garrison changed");
        check(c.battles==0&&c.encounter<0&&c.roster.valid(c)&&c.enterprise.valid(c)&&c.domain.siegeTrain.valid(c),"bad campaign");
        check(s.faction==side&&c.gold==purse+paid&&c.war.nations[side].treasury==treasury-paid,"money");
        check(s.cash==till&&Arrays.equals(s.stock,stock),"public stall changed on private delivery");
        check(c.cargo[2]==(filled?0:5)&&c.cargo[5]==(filled?0:2),"cargo");
        var train=c.domain.siegeTrain;
        check(train.fortified(site)==filled&&train.defence(site)==(filled?1.15:1.0)&&train.supply.posted(c,site)!=filled,"magazine");
        var quote=c.enterprise.offer(c,Enterprise.SUPPLY);
        check(filled?!quote.enabled():quote.equals(contract),"wrong contract status");
    }
    private static void checkpoint(Minecraft mc,Campaign expected,boolean filled){
        waiting=true;
        SurveyTowns.drive(mc,p->{
            try{
                check(scratch!=null&&scratch.startsWith("Survey")&&p.getServer().getWorldPath(LevelResource.ROOT)
                    .toAbsolutePath().normalize().getFileName().toString().equals(scratch),"outside scratch world");
                var data=CampaignData.get(p);
                var c=data.state;
                verify(c,filled);
                var restored=CampaignData.load(data.save(new CompoundTag())).state;
                verify(restored,filled);
                check(expected.random==c.random&&c.random==restored.random&&expected.enterprise.receipt().equals(c.enterprise.receipt())
                    &&restored.enterprise.receipt().equals(c.enterprise.receipt()),"packet vs disk");
                trace("FORT_SUPPLY_SAVED filled="+filled+" time="+c.time+" purse="+c.gold+" treasury="+c.war.nations[side].treasury);
            }catch(Throwable t){failed=t;}finally{waiting=false;}
        });
    }
    private static void run(Minecraft mc)throws Exception{
        if(failed!=null)throw new AssertionError(failed);
        if(++frames>5000||++age>640)throw new AssertionError("stalled "+phase+" "+mc.screen);
        if(waiting||!(mc.screen instanceof CampaignScreen s)||age<7||!SurveyMarketPanel.painted(s))return;
        Campaign c=read(s);
        var p=panel(s);var orders=c.domain.siegeTrain.supply;
        check(c.encounter<0&&!c.mission.active(),"unexpected battle");
        switch(phase){
            case 0->{
                check(c.seed==143748L&&c.time==60&&c.here==0&&c.gold==200&&c.count()==3,"not a fresh campaign");
                roster=people(c);Net.send("speed",4,0);stage(1);
            }
            case 1->{
                if(!c.paused||c.time<arrival)return;
                check(c.here==0&&c.time<=60+12*240&&c.count()==3,"unexpected departure or no tender");
                site=orders.next(c,-1);
                if(site<0){
                    if(c.cargo[0]<5)Net.send("buy",0,10);
                    arrival=c.time+240;Net.send("wait",24,0);stage(1);return;
                }
                check(c.cargo[2]==0&&c.cargo[5]==0&&site==1&&orders.posted(c,site),"opening town changed");
                estimate=orders.estimate(c,c.here);purse=c.gold;
                check(estimate>0&&purse>=estimate,"unaffordable");
                s.keyPressed(70,0,0);s.showPage(2);stage(2);
            }
            case 2->{if(SurveyMarketPanel.enterprise(s))stage(3);}
            case 3->{p.click(s,p.w-82,10);stage(4);}
            case 4->{
                trace("FORT_SUPPLY_NOTICE day="+c.day()+" site="+site+" source="+estimate+" quote="+orders.price(c,site,false)
                    +" days="+orders.left(c,site));
                capture("fortsupply-offer");stage(5);
            }
            case 5->{Net.send("buy",2,5);Net.send("buy",5,2);stage(6);}
            case 6->{
                if(c.cargo[2]!=5||c.cargo[5]!=2)return;
                check(c.gold==purse-estimate&&orders.posted(c,site),"real market cost");
                p.bottom(s);stage(7);
            }
            case 7->{
                if(!c.paused||c.here!=site)return;
                var local=c.sites.get(site);
                contract=c.enterprise.offer(c,Enterprise.SUPPLY);
                check(contract.enabled()&&contract.gross()==orders.price(c,site,false)&&contract.gross()>0,"closed tender "+contract);
                side=local.faction;time=c.time;purse=c.gold;till=local.cash;treasury=c.war.nations[side].treasury;
                stock=local.stock.clone();guards=local.guards();
                verify(c,false);checkpoint(mc,c,false);
                s.keyPressed(70,0,0);s.showPage(2);stage(8);
            }
            case 8->{if(SurveyMarketPanel.enterprise(s))stage(9);}
            case 9->{p.click(s,p.w-82,10);stage(10);}
            case 10->{capture("fortsupply-local");stage(11);}
            case 11->{
                prior=c.message;Net.send("enterprise",contract.code(),contract.stamp()^1);stage(12);
            }
            case 12->{
                if(c.message.equals(prior))return;
                verify(c,false);p.click(s,p.w/4,p.h-13);stage(13);
            }
            case 13->{
                if(!c.domain.siegeTrain.fortified(site))return;
                verify(c,true);prior=c.message;capture("fortsupply-paid");stage(14);
            }
            case 14->{Net.send("enterprise",contract.code(),contract.stamp());stage(15);}
            case 15->{
                if(c.message.equals(prior))return;
                verify(c,true);checkpoint(mc,c,true);stage(16);
            }
            case 16->{
                verify(c,true);
                trace("FORT_SUPPLY_OK noFixture=true site="+site+" paid="+contract.gross()+" cost="+estimate+
                    " purse="+c.gold+" treasury="+c.war.nations[side].treasury+" defence="+c.domain.siegeTrain.defence(site)+
                    " guards="+guards+" stale=true replay=true reloaded=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError();
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable problem){
            trace("FORT_SUPPLY_ERROR phase="+phase+" age="+age+" "+problem);problem.printStackTrace();mc.stop();
        }
    }
}
