package cn.blockcrown.sim;

import static java.lang.Math.*;

/**
 * A hired driver and pack animals, outside the army and outside WorldAI's
 * pool of respawning merchants. Uses the ordinary map routes, movement
 * costs, live markets and local safe-conduct modifiers. No free inventory
 * when crossing the destination gate or on a failed sale.
 */
public final class OverlandContract {
    private static final int OUT=0, BACK=1, HOME=2;
    private Campaign.Party wagon;
    private int[] returnRoad={};
    private int destination,state,invoice,fee,quantity,stolen,robbed,dispatched,delivered,received,last;
    private int pending=-1,previousWins,soldAtHome,remaining,length;
    private int quote; // Legacy journeys never stored their destination estimate.
    private boolean raided,closed,escorted,assigned;
    private transient int accompaniedAt=-1;
    // A signed instruction, not a reservation of the far market's cash or goods.
    // An empty wagon has one hold. It never mixes unsold goods with a new load.
    public record ReturnLot(int outbound,int item,int limit,int ceiling,int bought,int paid,int missing){}
    private ReturnLot order;
    public ReturnLot order(){return order;}
    public int original(){return order==null?item():order.outbound;}
    public boolean loadedBack(){return order!=null&&order.bought>0;}
    private int outlay(){return order==null?0:order.paid;}
    public boolean waiting(Campaign c){return state==OUT&&c.time==dispatched&&c.here==home();}
    void commission(int good,int limit,int ceiling){
        order=good<0?null:new ReturnLot(item(),good,limit,ceiling,0,0,0);
    }
    private void buyBack(Campaign c){
        if(order==null||cargo()!=0||balance()<=0||Enterprise.shut(c,home()))return;
        var s=c.sites.get(market());
        int g=order.item,cost=0,n=0;
        while(n<order.limit&&n<s.stock[g]){
            int each=s.price(g,s.stock[g]-n,true);
            if(each>order.ceiling||cost+each>balance())break;
            cost+=each;n++;
        }
        if(n==0)return;
        s.stock[g]-=n;s.cash+=cost;
        wagon.purse-=cost;wagon.freight=n;wagon.good=g;
        order=new ReturnLot(order.outbound,g,order.limit,order.ceiling,n,cost,0);
    }

    static OverlandContract start(Campaign c,Enterprise.Offer q){
        var from=c.sites.get(c.here);
        var market=c.sites.get(q.market());
        var p=new Campaign.Party("商行车队",0,from.faction,0,c.here,from);
        p.path=c.route(from.x,from.y,market.x,market.y);
        if(p.path.isEmpty())return null;
        var run=new OverlandContract();
        // Reserve the reverse of this exact road once. No second path search
        // at the destination and no off-road shortcut on the way home.
        int n=p.path.size();
        run.length=run.remaining=n;
        run.returnRoad=new int[n];
        for(int i=0;i<n-1;i++)run.returnRoad[i]=p.path.get(n-i-2);
        run.returnRoad[n-1]=from.x+from.y*Terrain.W;
        p.destination=q.market();p.good=q.item();p.freight=q.amount();p.purse=0;p.departedAt=c.time;
        run.dispatched=run.last=c.time;run.destination=q.market();run.quantity=q.amount();
        run.invoice=q.cost();run.fee=q.fee();run.quote=q.gross();run.wagon=p;
        return run;
    }
    public int item(){return wagon.good;}
    public int balance(){return wagon.purse;}
    public int cargo(){return wagon.freight;}
    public int home(){return wagon.origin;}
    public int market(){return destination;}
    public int sent(){return quantity;}
    public int sold(){return delivered;}
    public int cost(){return invoice;}
    public int estimate(){return quote;}
    public int fee(){return fee;}
    public int net(){return received-robbed+soldAtHome-invoice-outlay();}
    public int resale(){return soldAtHome;}
    public boolean threatened(){return pending>=0;}
    public int lost(){return stolen+(order==null?0:order.missing);}
    public int plunder(){return robbed;}
    public boolean ambushed(){return lost()>0||plunder()>0;}
    TradeReceipt.Road receipt(){
        return new TradeReceipt.Road(1+last/Campaign.PER_DAY,home(),market(),original(),sent(),invoice,fee,quote,
            delivered,received,stolen,robbed,loadedBack()?item():-1,loadedBack()?order.bought:0,outlay(),
            loadedBack()?order.missing:0,soldAtHome,cargo(),closed,escorted);
    }
    public boolean protectedOnce(){return escorted;}
    public boolean moving(){return state!=HOME;}
    public boolean back(){return state==BACK;}
    public boolean barred(){return closed;}
    public int hours(){return (last-dispatched)/Campaign.PER_HOUR;}
    public double x(){return wagon.x;}
    public double y(){return wagon.y;}
    // Net.SNAPSHOT deliberately omits the long path of every Party. Keep
    // the displayed length separately and use only the hero's visible route
    // for speed projections. Actual steering checks both paths server-side.
    public int steps(){return remaining;}
    public int percent(){return moving()?(int)(100L*(length-remaining)/max(1,length)):100;}
    public String status(Campaign c){
        String place=c.sites.get(state==OUT?market():home()).name;
        return (state==OUT?"前往":state==BACK?"返回":"已到")+place;
    }
    public String summary(Campaign c){
        return "车队回到"+c.sites.get(home()).name+"，带回货款 "+wagon.purse+" 银"+
            (loadedBack()?"，回购 "+cargo()+" 份"+Campaign.GOODS[item()]+"，共付 "+outlay()+" 银":
                wagon.freight>0?"，余货 "+wagon.freight+" 份":order!=null?"，没有买到返程货":"")+
            (closed?"，目的地封市":"")+(ambushed()?"，途中遭劫":"")+"。本车"+(net()>0?"赚 "+net()+" 银":net()<0?"亏 "+(-net())+" 银":"收支相抵");
    }
    int draw(){int sum=wagon.purse;wagon.purse=0;return sum;}
    void unload(int n){wagon.freight-=n;}
    void soldAtHome(int cash){soldAtHome+=cash;}
    private int target(){return back()?home():market();}
    private static boolean reserved(Campaign c){
        return c.routes.active(TradeRoutes.SHIP)||c.routes.active(TradeRoutes.SAIR)||c.routes.active(TradeRoutes.WHEAT)
            ||c.mission.active()||c.fronts.mission>=0;
    }
    String mayJoin(Campaign c){
        if(reserved(c))return "先了结手上的护船、押送、运粮或渡口任务";
        if(c.count()<=0)return "至少带一名士兵";
        if(c.mission.convalescent(c))return "养伤期间不能押车";
        int current=back()?market():home();
        var source=c.sites.get(current);
        if(c.here!=current||x()!=source.x||y()!=source.y)return "随车须在去程或返程发车前办理";
        if(Enterprise.shut(c,target()))return "目的地因战事封闭";
        return "";
    }
    boolean join(Campaign c){
        if(!moving()||!mayJoin(c).isEmpty())return false;
        var goal=c.sites.get(target());
        c.command("visit",target(),0);
        if(c.paused||c.path.isEmpty()||c.targetX!=goal.x||c.targetY!=goal.y)return false;
        // In 3-D the customer may be standing at an actual market stall
        // rather than the town centre. Load at the same departure point.
        wagon.x=c.x;wagon.y=c.y;wagon.path=new java.util.ArrayList<>(c.path);
        assigned=true;length=remaining=wagon.path.size();
        return true;
    }
    boolean guided(Campaign c){
        if(!assigned||!moving()||c.career.attached>=0||c.tracking>=0||reserved(c)||x()!=c.x||y()!=c.y)return false;
        var goal=c.sites.get(target());
        return c.targetX==goal.x&&c.targetY==goal.y&&remaining>0&&remaining==c.path.size();
    }
    double pace(Campaign c){
        int tile=c.path.get(0);
        return min(c.speedBase(),WorldAI.speed(wagon))*Terrain.speed(Terrain.at(c.seed,tile%Terrain.W,tile/Terrain.W));
    }
    Campaign.Position march(Campaign c){
        if(!guided(c)||!wagon.path.equals(c.path)){assigned=false;return null;}
        var p=c.advance(c.x,c.y,c.path,min(c.speedBase(),WorldAI.speed(wagon)));
        wagon.path.subList(0,wagon.path.size()-c.path.size()).clear();
        wagon.x=p.x();wagon.y=p.y();accompaniedAt=c.time;
        return p;
    }
    private void seize(Campaign.Party band){
        if(wagon.purse>0){
            int silver=min(wagon.purse,min(40,band.count*5));
            band.purse+=silver;wagon.purse-=silver;robbed+=silver;
        }else{
            int crates=min(wagon.freight,max(1,band.count/2));
            wagon.freight-=crates;
            if(loadedBack())order=new ReturnLot(order.outbound,order.item,order.limit,order.ceiling,order.bought,order.paid,order.missing+crates);
            else stolen+=crates;
        }
    }
    private void intercept(Campaign c){
        if(raided||wagon.freight==0&&wagon.purse==0)return;
        var from=c.sites.get(home());var to=c.sites.get(market());
        if(hypot(x()-from.x,y()-from.y)<=2||hypot(x()-to.x,y()-to.y)<=2)return;
        boolean beside=c.here<0&&!c.naval.sailing()&&hypot(c.x-x(),c.y-y())<=2.4;
        for(var band:c.parties){
            if(band.kind!=1||band.count<=0||band.inactiveUntil>c.time||band.expedition||
                hypot(band.x-x(),band.y-y())>1.10||Raid.hours(c,band)>0)continue;
            if(Terrain.at(c.seed,Campaign.round((x()+band.x)/2),Campaign.round((y()+band.y)/2))==Terrain.WATER)continue;
            // A pass names one column and travels with its bearer. It is
            // neither an immunity for another band nor cover for a remote cart.
            if(beside&&c.relations.field.passed(c,band))continue;
            if(c.routes.safeConvoy(c,wagon,band)){raided=true;return;}
            int index=c.parties.indexOf(band);
            if(accompaniedAt==c.time&&c.encounter<0&&!c.paused&&c.time>=c.safeUntil&&c.domain.enemy(c,band)&&!reserved(c))
                c.intercept(index);
            if(c.encounter==index&&!c.mission.active()&&beside){
                // The campaign owns this encounter. Resolve its cargo only
                // after the same party has won, withdrawn or been defeated.
                pending=index;previousWins=c.victories;raided=true;
                c.message+="。商行车队遇袭";
                return;
            }
            raided=true;
            // A real company marching beside the wagon can deter this raid.
            // No soldiers are removed, copied or credited with a battle.
            if(beside&&c.count()>=band.count){
                escorted=true;return;
            }
            seize(band);
            return;
        }
    }
    boolean step(Campaign c){
        if(!moving()||last>=c.time)return false;
        if(pending>=0){
            if(c.encounter==pending)return false;
            var band=c.parties.get(pending);
            if(c.victories>previousWins||band.count==0||band.inactiveUntil>c.time||c.relations.field.passed(c,band))escorted=true;
            else seize(band);
            pending=-1;
        }
        last=c.time;
        if(accompaniedAt!=c.time){
            assigned=false;
            var pos=c.advance(x(),y(),wagon.path,WorldAI.speed(wagon));
            wagon.x=pos.x();wagon.y=pos.y();
        }
        intercept(c);
        remaining=wagon.path.size();
        if(!wagon.path.isEmpty())return false;
        assigned=false;
        if(back()){state=HOME;return true;}
        var site=c.sites.get(destination);
        for(int cell:returnRoad)wagon.path.add(cell);
        length=remaining=wagon.path.size();
        returnRoad=new int[0];
        closed=Enterprise.shut(c,destination);
        if(!closed){
            var q=Enterprise.sale(site,item(),cargo(),site.cash);
            site.cash-=q.value();wagon.purse=received=q.value();
            site.stock[item()]+=q.n();wagon.freight-=q.n();delivered=q.n();
            // This is the actual market transaction. If the player marched
            // here, the local consequence belongs here, never at collection.
            Enterprise.reportSale(c,destination,item(),delivered,received);
            buyBack(c);
        }
        state=BACK;raided=false;wagon.departedAt=c.time;
        return false;
    }
    boolean valid(Campaign c){
        if(order!=null){
            int goods=Campaign.GOODS.length;
            if(order.item<0||order.item>=goods||order.outbound<0||order.outbound>=goods||order.item==order.outbound||
                order.limit<1||order.limit>Enterprise.LOAD||order.ceiling<1||order.ceiling>34||
                order.bought<0||order.bought>order.limit||order.paid<order.bought||order.paid>order.ceiling*order.bought||
                order.missing<0||order.missing>order.bought||wagon==null||item()!=(loadedBack()?order.item:order.outbound)||
                loadedBack()&&(state==OUT||closed||delivered+stolen!=quantity))return false;
        }
        int maxCargo=loadedBack()?order.bought-order.missing:quantity-delivered-stolen;
        if(wagon==null||wagon.path==null||returnRoad==null||returnRoad.length>2*(Terrain.W+Terrain.H)
            ||(state==OUT)!=(returnRoad.length>0)||remaining!=wagon.path.size()||remaining>length||length>2*(Terrain.W+Terrain.H)
            ||wagon.kind!=0||wagon.count!=0
            ||!Double.isFinite(x())||!Double.isFinite(y())
            ||!Terrain.valid(Campaign.round(x()),Campaign.round(y()))||home()<0||home()>=c.sites.size()
            ||destination<0||destination>=c.sites.size()||wagon.destination!=destination||destination==home()
            ||state<OUT||state>HOME||item()<0||item()>=Campaign.GOODS.length||quantity<1||quantity>Enterprise.LOAD
            ||cargo()<0||delivered<0||stolen<0||stolen>quantity||delivered>quantity||
            cargo()>maxCargo||moving()&&cargo()!=maxCargo
            ||fee<4||fee>40||invoice<=fee||invoice>fee+34*quantity||received<delivered||received>30*delivered
            ||quote!=0&&(quote<quantity||quote>34*quantity)
            ||pending< -1||pending>=c.parties.size()||pending>=0&&(!moving()||!raided||c.parties.get(pending).kind!=1)
            ||soldAtHome<0||soldAtHome>30*(maxCargo-cargo())||previousWins<0
            ||robbed<0||robbed>received-outlay()||balance()<0||balance()>received-robbed-outlay()||moving()&&balance()!=received-robbed-outlay()
            ||!moving()&&balance()==0&&cargo()==0||state==OUT&&(delivered!=0||closed)
            ||dispatched<0||last<dispatched||last>c.time||steps()>2*(Terrain.W+Terrain.H)||moving()==wagon.path.isEmpty())return false;
        var goal=c.sites.get(state==OUT?market():home());
        double x=x(),y=y();
        for(Integer cell:wagon.path){
            if(cell==null||cell<0||cell>=Terrain.W*Terrain.H)return false;
            int nx=cell%Terrain.W,ny=cell/Terrain.W;
            if(abs(nx-x)>1.000001||abs(ny-y)>1.000001||Terrain.at(c.seed,nx,ny)==Terrain.WATER)return false;
            x=nx;y=ny;
        }
        if(x!=goal.x||y!=goal.y)return false;
        for(int cell:returnRoad){
            if(cell<0||cell>=Terrain.W*Terrain.H)return false;
            int nx=cell%Terrain.W,ny=cell/Terrain.W;
            if(abs(nx-x)>1||abs(ny-y)>1||Terrain.at(c.seed,nx,ny)==Terrain.WATER)return false;
            x=nx;y=ny;
        }
        return state!=OUT||x==c.sites.get(home()).x&&y==c.sites.get(home()).y;
    }
}
