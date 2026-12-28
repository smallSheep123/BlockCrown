package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.util.Comparator;
import java.util.List;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;

/**
 * Actual map clicks for partial loads, an interrupted road and a full sea
 * crossing. The fixture moves one existing outlaw and fast-forwards the
 * courier, but never pays, signs, fulfils or edits either invoice.
 */
final class SurveyCargo {
    private static final int ROAD=0,AMBUSH=1,ROADBOOK=2,PORT=3,LANDED=4,RESTORE=5;
    private static CompoundTag opening;
    private static Campaign before;
    private static volatile String failure;
    private static volatile int loads;
    private static Enterprise.Offer cart,parcel;
    private static Naval.Offer shipment;
    private static int loss,credit,spread,day;
    private static boolean sailing;

    private static void pass(Campaign c){
        var e=c.enterprise;
        var f=e.freight();
        check(f!=null&&f.moving()&&f.cargo()==parcel.amount(),"missing player order");
        for(int t=0;t<16;t++){c.time++;e.watch(c);}
        var band=c.parties.stream().filter(b->b.kind==1&&!b.expedition&&b.count>0).findFirst().orElseThrow();
        band.x=f.x();band.y=f.y();band.count=6;band.denUntil=0;band.inactiveUntil=0;band.path.clear();
        c.time++;e.watch(c);
        check(f.lost()==3&&!f.threatened(),"unescorted cart was not raided");
        for(var b:c.parties)if(b.kind==1)b.inactiveUntil=c.time+6*Campaign.PER_DAY;
        for(int i=0;i<180&&f.moving();i++)c.spendHours(1);
        check(e.arrived()!=null&&f.ambushed()&&f.balance()>0&&f.cargo()==0&&f.sold()+f.lost()==f.sent(),"unsettled raid");
    }
    private static void server(ServerPlayer p,int stage){
        try{
            var server=p.getServer();
            check(server!=null&&"cargo".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a disposable world");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.seed==143748L&&data.state.paused&&data.state.encounter<0&&
                !data.state.mission.active()&&!data.state.naval.sailing(),"unexpected campaign");
            if(stage==ROAD){
                check(data.state.gold==200&&data.state.enterprise.runs()==0&&data.state.naval.boat()==0,"not a fresh campaign");
                opening=data.save(new CompoundTag());
            }
            var copy=CampaignData.load(stage==PORT||stage==RESTORE?opening.copy():data.save(new CompoundTag()));
            var c=copy.state;
            if(stage==ROAD){travel(c,1);c.gold=500;}
            if(stage==AMBUSH)pass(c);
            if(stage==PORT){travel(c,35);c.speed=4;}
            var restored=CampaignData.load(copy.save(new CompoundTag()));var d=restored.state;
            check(c.here==d.here&&c.gold==d.gold&&c.time==d.time&&c.sales==d.sales&&
                Net.JSON.toJson(c.enterprise).equals(Net.JSON.toJson(d.enterprise))&&
                Net.JSON.toJson(c.naval).equals(Net.JSON.toJson(d.naval)),"carrier changed on reload");
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),restored);
            check(CampaignData.get(p)==restored,"not installed");
            restored.setDirty();loads++;Net.sendView(p,d,0);
        }catch(AssertionError|RuntimeException e){failure=e.toString();}
    }
    private static void stage(int n){
        act("stage "+n,v->{before=v.c;SurveyTowns.drive(v.mc,p->server(p,n));});
        waitFor("loaded "+n,v->{check(failure==null,failure);return loads==n+1&&v.c!=before;});
    }
    private static void market(){
        act("market tab",v->{
            if(tab(v.map,"TRADE"))return;
            var bars=((List<?>)read(v.map,"actions")).stream().map(a->new Box(read(a,"box")))
                .filter(a->a.y()==21&&a.h()==18).sorted(Comparator.comparingInt(Box::x)).toList();
            check(bars.size()==10,"no tabs");bars.get(2).hit(v.map);
        });
        act("trading panel",v->check(tab(v.map,"TRADE"),"market unreachable"));
    }
    private static void hit(String name){act("click "+name,v->v.click(name));}
    private static String diff(int v){return v>0?"+"+v:""+v;}
    private static void road(){
        stage(ROAD);market();hit("商行");hit("车队");
        act("road quotes",v->{
            cart=v.c.enterprise.routes(v.c).get(0);
            check(cart.enabled()&&cart.amount()>6,"route not available");
            photo("quotes");v.click("配货");
        });
        size(true,false);
        act("road count",v->{v.require(cart.amount()+"/"+Enterprise.LOAD+" 份");photo("road-small");v.click("一份");});
        for(int i=1;i<7;i++)hit("+1");
        act("road submit",v->{
            v.require("7/"+Enterprise.LOAD+" 份");
            parcel=v.c.enterprise.offer(v.c,Enterprise.hire(cart.market(),cart.item(),7));
            check(parcel.enabled()&&v.c.enterprise.runs()==0&&v.c.gold==500,"preview committed");
            photo("road-seven");before=v.c;v.click("雇车发货需 "+parcel.cost()+" 银");
        });
        waitFor("outbound",v->{
            if(v.c==before)return false;
            var e=v.c.enterprise;var f=e.freight();
            check(f!=null&&f.sent()==7&&f.moving()&&f.balance()==0&&f.market()==cart.market()&&
                f.item()==cart.item()&&f.estimate()==parcel.gross()&&e.arrived()==null&&v.c.gold==500-parcel.cost(),"wrong dispatch");
            return true;
        });
        stage(AMBUSH);
        act("returned",v->{
            var e=v.c.enterprise;var f=e.arrived();var r=e.latest();
            check(f!=null&&f.ambushed()&&r!=null&&r.net()==e.margins()&&r.sold()==4&&r.lost()==3&&v.c.sales==0,"bad returned bill");
            loss=f.lost();credit=f.balance();photo("returned");v.click("运账");
        });
        act("read loss",v->{
            var r=v.c.enterprise.latest();
            v.require("失货 3 份");v.require("被劫货款 0 银");v.require("收支差 "+diff(r.net())+" 银");v.require("待取 0 份");
            photo("road-loss-small");v.click("查看回款");
        });
        act("collect",v->{before=v.c;v.click("收货款 "+credit+" 银");});
        waitFor("paid once",v->{
            if(v.c==before)return false;
            check(v.c.enterprise.freight()==null&&v.c.gold==before.gold+credit&&v.c.sales==credit,"double paid");
            return true;
        });
        stage(ROADBOOK);size(false,false);hit("运账");
        act("road account retained",v->{
            var r=v.c.enterprise.latest();
            check(r!=null&&r.net()==credit-parcel.cost()&&v.c.enterprise.margins()==r.net(),"lost carriage account");
            v.require("起运时估收 "+parcel.gross()+" 银");photo("road-account");v.click("市场");
        });
    }
    private static void ferry(){
        stage(PORT);market();hit("海务");
        act("ship and deck",v->{
            v.require("甲板上限 7 人，货舱可装 14 份");v.require("购船后余 136 银");
            v.require("全队同行，甲板出战 3 人，上限 7 人");
            photo("sea-before-sale");v.click("购船需 64 银");
        });
        waitFor("moored",v->{if(v.c.naval.moored()!=35)return false;check(v.c.gold==136,"wrong vessel");return true;});
        hit("运货");
        act("route preview",v->{
            shipment=v.c.naval.prospect(v.c);
            check(shipment!=null&&shipment.destination()==30&&shipment.good()==4&&shipment.quantity()==10&&
                shipment.income()-shipment.cost()==16,"wrong comparison");
            v.require("过路费最多 42 银");photo("sea-quotes");v.click("各港比价");
        });
        act("sea draft",v->{v.require("10/14 份");photo("sea-load");v.click("返回");});
        size(true,true);
        act("narrow market",v->{check(v.c.gold==136&&v.c.naval.trips()==0,"looked but spent");
            v.require("过路费最多 42 银");photo("sea-small");v.click("各港比价");});
        hit("−1");
        act("nine",v->{v.require("9/14 份");v.click("装 10 份，预计货价差 +16 银");});
        act("buy and sail",v->{
            v.require("10/14 份");v.require("支出 "+shipment.cost()+" 银");v.require("预计收入 "+shipment.income()+" 银");
            v.require("预计货价差 +16 银");v.require("付款后余 "+(v.c.gold-shipment.cost())+" 银");v.require("按两地现价，建议装 10 份");
            v.require("过路费最多 42 银");v.require("遇拦截时可选");
            check(v.c.gold==136&&v.c.naval.hold()==0,"recommendation charged");photo("sea-ten-small");
            before=v.c;day=v.c.time;v.click("购入并启航需 "+shipment.cost()+" 银");
        });
        waitFor("crossing",v->{
            if(v.c==before)return false;
            var n=v.c.naval;
            if(n.sailing()){
                check(n.trips()==1&&n.hold()==10&&n.underway()!=null&&n.latest()==null&&v.c.sales==0&&
                    v.c.gold==136-shipment.cost()&&!v.c.mission.active(),"invalid cargo in transit");
                check(n.voyage()!=null&&!n.voyage().settled()&&n.voyage().opening()==136&&n.voyage().paid()==shipment.cost(),"missing opening payment");
                sailing=true;return false;
            }
            check(sailing&&n.moored()==30&&v.c.time>day&&v.c.here==30&&n.hold()==0&&n.latest()!=null&&
                n.latest().sold()==10&&n.latest().cost()==shipment.cost()&&v.c.gold==136+n.latest().net()&&
                v.c.sales==n.latest().revenue(),"wrong settlement");
            spread=n.latest().net();return true;
        });
        stage(LANDED);market();hit("海务");hit("航账");
        act("voyage wallet",v->{
            var r=v.c.naval.voyage();
            check(r!=null&&r.settled()&&r.opening()==136&&r.closing()==v.c.gold&&r.paid()==shipment.cost()&&
                r.received()==v.c.naval.latest().revenue()&&r.other()==0&&r.change()==spread,"wrong voyage interval");
            v.require("出发前 136 银");v.require("抵港后 "+v.c.gold+" 银");v.require("进货 -"+shipment.cost()+" 银");
            v.require("自动售货 +"+r.received()+" 银");v.require("过路费 0 银");v.require("军饷 0 银");
            v.require("缴获 0 银");v.require("其他收支 0 银");v.require("本航现银变化");v.require(diff(spread)+" 银");
            photo("sea-wallet-small");v.click("货账");
        });
        act("receipt",v->{
            v.require("仅货价差 "+diff(spread)+" 银");v.require("结单余 0 份");
            photo("sea-account-small");
        });
        size(false,false);
        act("book",v->{photo("sea-account");v.click("航账");});
        act("wallet",v->{v.require("抵港后 "+v.c.gold+" 银");photo("sea-wallet");v.click("返回海路");});
        hit("市场");
    }
    private static void plan(){
        failure=null;opening=null;before=null;loads=loss=credit=spread=0;sailing=false;
        size(false,false);road();ferry();stage(RESTORE);
        act("restored",v->check(v.c.gold==200&&v.c.here==0&&v.c.enterprise.runs()==0&&v.c.naval.trips()==0&&
            loads==6&&loss==3&&credit>0&&spread==16,"restoration or receipts"));
    }
    static void tick(Minecraft mc){
        run(mc,"cargo",SurveyCargo::plan,()->"lost="+loss+" paid="+credit+" spread="+spread+" loads="+loads);
    }
}
