package cn.blockcrown.sim;

import static cn.blockcrown.sim.Terrain.*;
import static java.lang.Math.*;

/**
 * Five independent hulls. A leg freezes only its actual departure, endpoints,
 * direction and time spent lying in wait. All coordinates are interpolated
 * on the same water cells as the hero's chart, without recording paths in
 * every save or issuing a path search on every clock step.
 */
public final class NavalTraffic {
    public static final int TRADERS=3,SHIPS=5;
    private static final int[] FROM={30,33,31,30,31}, TO={35,32,35,35,35};
    private static final int[] PACE={3,2,3,2,2};
    private static final int REST=30;
    private record Cargo(int from,int to,int item,int count,int cash,NavalSalvage.Title owner,int escortShare){}
    private record Leg(int from,int to,int start,boolean reverse,int waitAtSea){
        NavalChart.Route route(long seed){return NavalChart.plot(seed,reverse?to:from,reverse?from:to);}
        int afloat(NavalChart.Route r,int id){return (r.last()-r.first())*PACE[id]+waitAtSea;}
        int station(NavalChart.Route r,int id){
            return (reverse?r.last()-r.rendezvous():r.rendezvous()-r.first())*PACE[id];
        }
    }
    /** A return run requested by a merchant that is actually lying at the player's port.
     * Its percentage is taken from the merchant's proceeds, not a second purse. */
    public record Tender(int vessel,int port,int item,int count,int cash,int fee,boolean allied){}
    public record Contact(int id,int from,int to,double x,double y,int goods,boolean raider,boolean loaded){}
    private Cargo[] manifests=new Cargo[TRADERS];
    private int[] refit=new int[SHIPS-TRADERS];
    private int[] loot=new int[SHIPS-TRADERS];
    // Recognition ends with the next battle. Proven toll money can remain on
    // a surviving hull beyond that battle. Old purses have no known provenance.
    private int paid;
    private int[] tolls=new int[SHIPS-TRADERS];
    // Damage belongs to an identifiable hull, not to an encounter or the
    // player's party. Zeroes denote the intact complement on older charts.
    private int[] breach=new int[SHIPS-TRADERS],hands=new int[SHIPS-TRADERS],yard=new int[SHIPS-TRADERS];
    private int last=-1,sales,raids,cleared;
    // A single simulation step spans world updates, dusk and movement.
    // Do not append an encounter party in the middle of a national turn.
    private transient int alarm=-1,attacker=-1;
    private String notice="";
    private Leg[] legs=new Leg[SHIPS];
    private int[] retry=new int[SHIPS],risk=new int[NavalOrders.PORTS.length],huntedUntil=new int[NavalOrders.PORTS.length];
    private int[] guardDay=new int[8],supplyWeek=new int[8];
    private boolean[] screens=new boolean[TRADERS],covered=new boolean[TRADERS];
    private int screened,repelled,landed,redirected;
    private String report="";
    // Cash is refunded immediately. Physical goods that do not fit back in
    // the source market stay on its quay, outside the player's hold.
    private static final int GOODS=Campaign.GOODS.length;
    private static final int MAX_RETURNS=28+TRADERS*4;
    private int[] bonded=new int[NavalOrders.PORTS.length*GOODS];
    public int bonded(int site,int item){
        int area=NavalOrders.slot(site);
        return area<0||item<0||item>=GOODS?0:bonded[area*GOODS+item];
    }
    int returnStock(Campaign c,int site,int item,int count){
        var port=c.sites.get(site);
        // Returned stock belongs to the original warehouse. It must wait on
        // the quay just like an overflow when the gates or the harbour close.
        int accepted=NavalOrders.closed(c,site)?0:min(count,port.space(item));
        port.stock[item]+=accepted;
        int left=count-accepted;
        if(left>0)bonded[NavalOrders.slot(site)*GOODS+item]+=left;
        return left;
    }
    private void store(Campaign c){
        for(int i=0;i<bonded.length;i++)if(bonded[i]>0){
            int site=NavalOrders.PORTS[i/GOODS],item=i%GOODS;
            if(NavalOrders.closed(c,site))continue;
            var port=c.sites.get(site);
            int n=min(port.space(item),bonded[i]);
            if(n<=0)continue;
            port.stock[item]+=n;bonded[i]-=n;
            notice=port.name+"已收回退货 "+Campaign.GOODS[item]+" "+n+" 份";
        }
    }
    public int sales(){return sales;}
    public int raids(){return raids;}
    public int cleared(){return cleared;}
    public String notice(){return notice;}
    public String report(){return report;}
    public int screened(){return screened;}
    public int repelled(){return repelled;}
    public int landed(){return landed;}
    public int redirected(){return redirected;}
    public boolean guarded(int id){return id>=0&&id<TRADERS&&screens[id];}
    public int danger(int port){int i=NavalOrders.slot(port);return i<0||i>=risk.length?0:risk[i];}
    public boolean hunted(Campaign c,int port){return patrolHours(c,port)>0;}
    public int patrolHours(Campaign c,int port){
        int i=NavalOrders.slot(port);
        if(i<0||i>=huntedUntil.length)return 0;
        return (max(0,huntedUntil[i]-c.time)+Campaign.PER_HOUR-1)/Campaign.PER_HOUR;
    }
    boolean hired(Campaign c,int side){return guardDay[side]>=c.day();}
    boolean boundFor(int port){for(Cargo m:manifests)if(m!=null&&m.to==port)return true;return false;}
    int spoils(Campaign c,int a,int b){
        int expected=0;
        for(int id=0;id<TRADERS;id++){
            Cargo m=manifests[id];if(m==null)continue;
            int amount=5+min(32,m.cash);
            if(m.from==a&&m.to==b||m.to==a&&m.from==b)amount+=24;
            else if(m.from!=b&&m.to!=b)continue;
            expected+=guarded(id)?-12:amount;
        }
        return expected;
    }
    int inTransit(){int n=0;for(Cargo m:manifests)if(m!=null)n+=m.cash;return n;}
    /** The first display can warm its geography off the render thread. */
    public static void prepare(long seed){for(int i=0;i<TRADERS;i++)NavalChart.plot(seed,FROM[i],TO[i]);}
    private boolean gone(int id,int time){return id>=TRADERS&&refit[id-TRADERS]>time;}
    // Prior charts used a repeating tide table. Finish that exact voyage once
    // (including its old cargo escrow) before introducing a new destination.
    private Leg inherited(Campaign c,int i,int time){
        var route=NavalChart.plot(c.seed,FROM[i],TO[i]);if(route==null)return null;
        int half=PACE[i]*(route.last()-route.first())+REST;
        int k=floorMod(time+mix(c.seed+0x37c4b9L*(i+1)),half*2);
        boolean reversed=k>=half;
        return new Leg(reversed?TO[i]:FROM[i],reversed?FROM[i]:TO[i],time-k%half,reversed,0);
    }
    private Leg leg(Campaign c,int i){
        return legs[i]!=null?legs[i]:inherited(c,i,last<0?c.time:last);
    }
    public Contact at(Campaign c,int i){return position(c,i,c.time,0);}
    /** An escort follows the wake by two chart cells. At a landing it waits
     * at the mouth of the harbour; it never appears over dry land. */
    public Contact guard(Campaign c,int i){return guarded(i)?position(c,i,c.time,2):null;}
    private Contact position(Campaign c,int i,int time,int astern){
        if(i<0||i>=SHIPS||gone(i,time))return null;
        if(c.naval.hired()==i){
            int square=c.naval.inWake();
            if(square<0)return null;
            var m=manifests[i];
            return new Contact(i,m.from,m.to,square%W,square/W,m.item,false,true);
        }
        Leg leg=leg(c,i);if(leg==null)return null;
        var r=leg.route(c.seed);if(r==null)return null;
        int age=time-leg.start;
        if(age<0||age>=leg.afloat(r,i))return null;
        int elapsed=age-min(leg.waitAtSea,max(0,age-leg.station(r,i)));
        elapsed=max(0,elapsed-astern*PACE[i]);
        int step=leg.reverse?-1:1,offset=elapsed/PACE[i];
        int j=leg.reverse?r.last()-offset:r.first()+offset;
        int cell=r.cells()[j],next=r.cells()[j+step];
        double fraction=(elapsed%PACE[i])/(double)PACE[i];
        double x=cell%W+(next%W-cell%W)*fraction,y=cell/W+(next/W-cell/W)*fraction;
        boolean raider=i>=TRADERS;
        var cargo=raider?null:manifests[i];
        return new Contact(i,leg.from,leg.to,x,y,cargo==null?-1:cargo.item,raider,cargo!=null);
    }
    /** A target can be pursued only on a present, observable leg. The bend
     * ahead of her bow is a waypoint, not a guaranteed battle spawn. */
    public int where(Campaign c,int i){
        if(i<TRADERS||i>=SHIPS||at(c,i)==null)return -1;
        Leg l=leg(c,i);var lane=l.route(c.seed);
        int station=l.station(lane,i),age=c.time-l.start;
        if(age<=station+l.waitAtSea)return lane.cells()[lane.rendezvous()];
        var point=position(c,i,min(c.time+18,l.start+l.afloat(lane,i)-1),0);
        if(point!=null&&NavalChart.clear(Terrain.atlas(c.seed),Campaign.round(point.x),Campaign.round(point.y)))
            return Campaign.round(point.x)+W*Campaign.round(point.y);
        return lane.cells()[lane.rendezvous()];
    }
    public int linger(Campaign c,int id){
        if(id<TRADERS||id>=SHIPS||at(c,id)==null)return 0;
        Leg l=leg(c,id);int station=l.station(l.route(c.seed),id);
        return max(0,l.start+station+l.waitAtSea-c.time);
    }
    int underway(Campaign c,int id){
        if(id<TRADERS||id>=SHIPS||at(c,id)==null)return Integer.MIN_VALUE;
        return leg(c,id).start;
    }
    private Cargo cargo(Campaign c,int from,int to){
        if(!NavalOrders.open(c,from,to))return null;
        int product=Realm.PLACES[from].produce();
        if(bonded(from,product)>0)return null;
        var a=c.sites.get(from);var b=c.sites.get(to);
        int n=min(4,min(b.space(product),a.stock[product]-8));
        if(n<=0)return null;
        int cost=0;
        for(int k=0;k<n;k++){
            int price=b.price(product,b.stock[product]+k,false);
            if(price+cost>b.cash){n=k;break;}
            cost+=price;
        }
        return n==0?null:new Cargo(from,to,product,n,cost,new NavalSalvage.Title(a.faction,a.lord),0);
    }
    private void load(Campaign c,int id,Cargo lot){
        c.sites.get(lot.from).stock[lot.item]-=lot.count;
        c.sites.get(lot.to).cash-=lot.cash;
        manifests[id]=lot;
    }
    private void dispatch(Campaign c,int id,int from,int to){
        if(manifests[id]!=null)return;
        var lot=cargo(c,from,to);if(lot==null)return;
        var a=c.sites.get(from);var b=c.sites.get(to);
        load(c,id,lot);
        if(NavalOrders.screen(c,this,from,to,lot.item,lot.cash)){
            int side=a.faction;
            guardDay[side]=c.day();
            c.war.nations[side].treasury-=NavalOrders.ESCORT_COST;a.cash+=NavalOrders.ESCORT_COST;
            screens[id]=true;screened++;
            report=c.country(side)+"为"+a.name+"至"+b.name+"雇船护航";
        }
    }
    /** Number of clock steps until an approaching hull reaches the roadstead.
     * The normal leg and landing window are never postponed to wait for a player. */
    private int arrival(Campaign c,int i,Leg l){
        var lane=l.route(c.seed);
        return l.start+l.afloat(lane,i)-c.time;
    }
    public record PortCall(int docked,int hours){}
    /** Reports only a leg already under way or its current three-hour stop.
     * This is not an offer: stock, buyers and access are checked at arrival. */
    public PortCall calls(Campaign c,int site){
        int soon=Integer.MAX_VALUE,ships=0;
        for(int i=0;i<TRADERS;i++){
            if(i==c.naval.hired()||retry[i]>c.time)continue;
            var l=leg(c,i);if(l==null||l.to!=site)continue;
            int left=arrival(c,i,l);
            if(left>0)soon=min(soon,left);
            else if(left> -REST)ships++;
        }
        return new PortCall(ships,soon==Integer.MAX_VALUE?-1:(soon+Campaign.PER_HOUR-1)/Campaign.PER_HOUR);
    }
    public int arriving(Campaign c){return calls(c,c.here).hours();}
    private static int wage(int cash,boolean ally){
        return max(1,cash*(ally?50:30)/100);
    }
    public Tender tender(Campaign c,int id){
        if(id<0||id>=TRADERS||manifests[id]!=null||retry[id]>c.time||
            c.naval.sailing()||!Naval.port(c.here))return null;
        Leg l=leg(c,id);
        if(l==null||l.to!=c.here)return null;
        int left=arrival(c,id,l);
        if(left>0||left<=-REST)return null;
        var a=c.sites.get(l.to);var b=c.sites.get(l.from);
        if(a.lord==Dominion.HOLDER||a.faction==Dominion.CROWN||
            c.domain.hostile(c.career.realm,a.faction)||c.domain.hostile(c.career.realm,b.faction))return null;
        var m=cargo(c,l.to,l.from);
        if(m==null||m.cash<2)return null;
        boolean ally=c.compact.allied(c.career.realm,a.faction);
        return new Tender(id,l.from,m.item,m.count,m.cash,wage(m.cash,ally),ally);
    }
    public Tender best(Campaign c){
        Tender top=null;
        for(int i=0;i<TRADERS;i++){
            var q=tender(c,i);if(q!=null&&(top==null||q.fee>top.fee))top=q;
        }
        return top;
    }
    /** Another real offer in the same roadstead. Skip absent hulls rather
     * than inserting a synthetic tender or changing the default best bid. */
    public Tender nextTender(Campaign c,int selected){
        if(selected<0||selected>=TRADERS)return null;
        for(int i=1;i<TRADERS;i++){
            var next=tender(c,(selected+i)%TRADERS);
            if(next!=null)return next;
        }
        return null;
    }
    boolean hire(Campaign c,Tender q){
        if(q==null||!q.equals(tender(c,q.vessel)))return false;
        Cargo m=cargo(c,c.here,q.port);
        load(c,q.vessel,new Cargo(m.from,m.to,m.item,m.count,m.cash,m.owner,q.fee));
        legs[q.vessel]=new Leg(m.from,m.to,c.time,false,0);
        retry[q.vessel]=0;
        return true;
    }
    int hireValue(int id){
        return id>=0&&id<TRADERS&&manifests[id]!=null?manifests[id].cash:0;
    }
    boolean billed(int id,int cash,int side,int lord){
        if(id<0||id>=TRADERS)return false;
        var m=manifests[id];
        return m!=null&&m.cash==cash&&m.owner!=null&&m.owner.side()==side&&m.owner.lord()==lord;
    }
    boolean convoy(int id,int from,int to,int item,int n,int fee){
        if(id<0||id>=TRADERS||screens[id]||covered[id])return false;
        var m=manifests[id];
        return m!=null&&m.from==from&&m.to==to&&m.item==item&&m.count==n&&m.cash>=2&&m.cash<=30*n&&
            m.owner!=null&&m.escortShare==fee&&
            (fee==wage(m.cash,false)||fee==wage(m.cash,true));
    }
    boolean deliver(Campaign c,int id,int fee,boolean landed,boolean sunk){
        Cargo m=manifests[id];
        // Mark the true terminal, so the same ship cannot land again next tick.
        int origin=landed?m.from:m.to,port=landed?m.to:m.from;
        var r=NavalChart.plot(c.seed,origin,port);
        int duration=PACE[id]*(r.last()-r.first());
        legs[id]=new Leg(origin,port,c.time-duration,false,0);
        if(sunk)retry[id]=c.time+2*Campaign.PER_DAY;
        if(landed&&m.owner!=null&&(c.sites.get(m.from).faction!=m.owner.side()||
            c.sites.get(m.from).lord==Dominion.HOLDER))landed=false;
        return settle(c,id,-1,fee,landed,sunk);
    }
    private void settle(Campaign c,int id,int pirate){
        settle(c,id,pirate,0,true,false);
    }
    private boolean settle(Campaign c,int id,int pirate,int pay,boolean attempt,boolean sunk){
        Cargo m=manifests[id];if(m==null)return false;
        manifests[id]=null;screens[id]=false;covered[id]=false;
        var a=c.sites.get(m.from);var b=c.sites.get(m.to);
        String lot=Campaign.GOODS[m.item]+" "+m.count+" 份";
        int area=NavalOrders.slot(m.to);
        if(sunk){
            b.cash+=m.cash;
            notice=a.name+"往"+b.name+"的商船沉没，损失"+lot;
        }else if(pirate>=TRADERS){
            b.cash+=m.cash;
            // Purchaser's escrow is refunded above. Preserve the actual goods,
            // never both their value in silver and the same recoverable cargo.
            c.naval.salvage.seize(c,pirate,m.from,m.to,m.item,m.count,m.owner);
            raids++;risk[area]=min(6,risk[area]+3);
            notice=a.name+"往"+b.name+"的商船遭劫，损失"+lot;
        }else if(attempt&&NavalOrders.open(c,m.from,m.to)&&b.space(m.item)>=m.count){
            a.cash+=m.cash-pay;c.gold+=pay;b.stock[m.item]+=m.count;
            sales++;
            notice=a.name+"将"+lot+"运至"+b.name;
            received(c,m.to,m.item,m.count);
            return true;
        }else{
            // A failed purchase unwinds the cash and the cargo separately.
            int held=returnStock(c,m.from,m.item,m.count);b.cash+=m.cash;
            notice=a.name+"至"+b.name+"停运，退回货款"+(held>0?"，原港待入库 "+held+" 份":"");
        }
        return false;
    }
    /** Call exactly once after a commercial consignment enters the town.
     * A naval escort and an independent merchant draw from the same weekly
     * allowance. The ministry buys existing market stock, never player cargo. */
    void received(Campaign c,int port,int item,int count){
        int area=NavalOrders.slot(port);
        risk[area]=max(0,risk[area]-1);
        if(item!=0)return;
        int side=NavalOrders.ministry(c,port),week=WarCouncil.week(c);
        if(side<0||supplyWeek[side]>=week)return;
        int bought=NavalOrders.reserve(c,port,count);
        if(bought<=0)return;
        supplyWeek[side]=week;landed+=bought;
        report=c.country(side)+"在"+c.sites.get(port).name+"购粮 "+bought+" 份，已入军仓";
    }
    static double distance(Contact at,double x,double y){
        return at==null?Double.POSITIVE_INFINITY:hypot(at.x-x,at.y-y);
    }
    private static boolean pirate(int id){return id>=TRADERS&&id<SHIPS;}
    public static int full(int id){return Naval.heavyRaider(id)?7:4;}
    public static int frame(int id){return NavalDuel.enemyMax(Naval.heavyRaider(id));}
    public int crew(int id){
        if(!pirate(id))return 0;
        int n=hands[id-TRADERS];
        return n==0?full(id):n;
    }
    public int hull(int id){return pirate(id)?frame(id)-breach[id-TRADERS]:0;}
    public boolean retreating(int id){
        return pirate(id)&&(hull(id)*3<frame(id)||crew(id)*2<full(id));
    }
    public String condition(int id){
        if(!pirate(id))return "";
        return "水手 "+crew(id)+" 人，船体耐久 "+hull(id)+" 点，满额 "+frame(id)+" 点"+(retreating(id)?"，正在避战":"");
    }
    private int work(int id){
        int i=id-TRADERS;
        if(breach[i]==0&&hands[i]==0)return 0;
        // A full day alongside, plus damaged strakes and vacant berths.
        return Campaign.PER_DAY+breach[i]*Campaign.PER_DAY/frame(id)+
            max(0,full(id)-crew(id))*2*Campaign.PER_HOUR;
    }
    private void clearYard(int index){breach[index]=hands[index]=yard[index]=0;}
    /** Settled from the battle's actual hostile losses, never from the
     * player's personal kill total. A simultaneous wreck pays no bounty. */
    void hurt(Campaign c,int id,int hp,int aboard,int[] fallen){
        if(!pirate(id)||gone(id,c.time)||aboard<1||aboard>10)return;
        int i=id-TRADERS,alive=aboard;
        paid&=~(1<<i);
        if(fallen!=null)for(int j=0;j<min(4,fallen.length);j++)alive-=max(0,min(alive,fallen[j]));
        if(alive==0||hp<=0){
            c.naval.salvage.board(id,false);
            loot[i]=tolls[i]=0;clearYard(i);
            refit[i]=c.time+2*Campaign.PER_DAY;
            return;
        }
        hands[i]=alive==full(id)?0:alive;
        breach[i]=max(breach[i],frame(id)-hp);
        yard[i]=0;
    }
    int contact(Campaign c,double x,double y,double reach){
        int found=-1;
        for(int i=TRADERS;i<SHIPS;i++){
            // Wounded vessels are still visible and can be hunted deliberately.
            if(retreating(i))continue;
            double d=distance(at(c,i),x,y);
            if(d<=reach){reach=d;found=i;}
        }
        return found;
    }
    public boolean remembers(int id){return pirate(id)&&(paid&1<<(id-TRADERS))!=0;}
    public int purse(int id){return pirate(id)?tolls[id-TRADERS]:0;}
    /** Only identifiable ships can later lose their actual purse. */
    void toll(Campaign c,int i,int silver){
        if(i<TRADERS||i>=SHIPS||gone(i,c.time)||silver<=0)return;
        int slot=i-TRADERS;
        paid|=1<<slot;
        int credit=min(20-loot[slot],silver);
        loot[slot]+=credit;
        tolls[slot]+=credit;
    }
    int remove(Campaign c,int i){
        if(i<TRADERS||i>=SHIPS||gone(i,c.time))return 0;
        int index=i-TRADERS;
        clearYard(index);
        refit[index]=c.time+2*Campaign.PER_DAY;
        Leg hunt=leg(c,i);
        if(hunt!=null){
            int k=NavalOrders.slot(hunt.to);
            huntedUntil[k]=c.time+4*Campaign.PER_DAY;
            risk[k]=0;
            report=c.sites.get(hunt.to).name+"清剿完毕，4 天内海寇较少来此";
        }
        cleared++;
        int reward=loot[index];loot[index]=tolls[index]=0;
        paid&=~(1<<index);
        return reward;
    }
    public int resting(Campaign c){
        int n=0;
        for(int i=0;i<refit.length;i++)if(refit[i]>c.time||yard[i]>0)n++;
        return n;
    }
    private void move(Campaign c,int i){
        if(c.naval.hired()==i||gone(i,c.time)||retry[i]>c.time)return;
        Leg l=legs[i];
        if(l==null){
            l=legs[i]=inherited(c,i,last<0?c.time:last);
            if(l==null){retry[i]=c.time+REST;return;}
        }
        var lane=l.route(c.seed);
        int age=c.time-l.start,duration=l.afloat(lane,i);
        if(age<duration)return;
        if(i<TRADERS)settle(c,i,-1);
        else if(work(i)>0){
            int index=i-TRADERS;
            if(NavalOrders.closed(c,l.to)||++yard[index]<work(i))return;
            clearYard(index);
        }
        if(age<duration+REST)return;
        int from=l.to,to=NavalOrders.choose(c,this,i,from,l.from);
        if(to<0){
            // A diplomatic closure may strand an entire fleet at a lone
            // foreign roadstead. With the last manifest already settled or
            // refunded, retrace the actual wake in ballast, earning no fare.
            // Neither endpoint may be burning, blockaded or besieged.
            if(i<TRADERS&&!NavalOrders.closed(c,from)&&!NavalOrders.closed(c,l.from)&&
                !NavalOrders.open(c,from,l.from)){
                legs[i]=new Leg(from,l.from,c.time,!l.reverse,0);
            }else retry[i]=c.time+REST;
            return;
        }
        int ambush=i<TRADERS?0:90+floorMod((int)mix(c.seed+c.time*31L+i*719L),51);
        legs[i]=new Leg(from,to,c.time,false,ambush);
        if(to!=l.from)redirected++;
        if(i<TRADERS)dispatch(c,i,from,to);
    }
    // Only the coastal indices grow. Preserve live legs, old harbours and timers.
    private void northernQuay(){
        int n=NavalOrders.PORTS.length;
        if(risk!=null&&risk.length==5)risk=java.util.Arrays.copyOf(risk,n);
        if(huntedUntil!=null&&huntedUntil.length==5)huntedUntil=java.util.Arrays.copyOf(huntedUntil,n);
    }
    int origin(int id){return id>=0&&id<TRADERS&&manifests[id]!=null?manifests[id].from:-1;}
    String shipment(Campaign c,int id){
        if(origin(id)<0)return "";
        var m=manifests[id];
        return (id+1)+" 号商船运送"+Campaign.GOODS[m.item]+" "+m.count+" 份，前往"+c.sites.get(m.to).name;
    }
    /** Look out only for traffic the captain can already see. Never
     * sample the raiding roll, forecast a new course or move an NPC. */
    boolean nearby(Campaign c){
        for(int i=0;i<TRADERS;i++)if(manifests[i]!=null&&!guarded(i)&&!covered[i]&&
            !c.domain.hostile(c.career.realm,c.sites.get(manifests[i].from).faction)){
            var vessel=at(c,i);
            if(distance(vessel,c.x,c.y)<=4.5&&contact(c,vessel.x,vessel.y,5)>=0)return true;
        }
        return false;
    }
    private boolean attacked(Campaign c,int id,int from){
        double multiplier=c.stories.tasks.caravan(from);
        return floorMod(mix(c.seed+97L*id+(long)(c.time/12)*37),700)<200*multiplier;
    }
    boolean alarm(Campaign c,int id,int pirate){
        if(origin(id)<0||!pirate(pirate)||guarded(id)||covered[id]||c.naval.hired()==id||
            c.time%3!=0||last!=c.time||retreating(pirate)||!attacked(c,id,origin(id))||
            c.domain.hostile(c.career.realm,c.sites.get(origin(id)).faction))return false;
        var vessel=at(c,id);
        return distance(vessel,c.x,c.y)<=NavalChart.HEARING&&contact(c,vessel.x,vessel.y,1.85)==pirate;
    }
    /** A merchant sailing independently retains both its cargo and its
     * escrow. A rescue pays no escort fee and cannot deliver it early. */
    void distress(Campaign c,int id,int pirate,boolean upheld,boolean sunk){
        if(origin(id)<0||!pirate(pirate))return;
        if(sunk)deliver(c,id,0,false,true);
        else if(!upheld&&!gone(pirate,c.time))settle(c,id,pirate);
        else report=c.sites.get(manifests[id].to).name+"方向的商船脱险续航";
    }
    private void drop(Campaign c){
        if(alarm>=0)distress(c,alarm,attacker,false,false);
        alarm=attacker=-1;
    }
    boolean notifyCaptain(Campaign c){
        if(alarm<0)return false;
        if(!alarm(c,alarm,attacker)||!c.naval.beckon(c,alarm,attacker)){
            drop(c);
            return false;
        }
        alarm=attacker=-1;
        return true;
    }
    void step(Campaign c){
        northernQuay();
        if(c.time<=last)return;
        if(alarm>=0)drop(c);
        if(c.time%Campaign.PER_HOUR==0)store(c);
        for(int i=0;i<SHIPS;i++)move(c,i);
        last=c.time;
        if(c.time%3!=0)return;
        for(int i=0;i<TRADERS;i++)if(i!=c.naval.hired()&&manifests[i]!=null&&!covered[i]){
            var cargo=at(c,i);if(cargo==null)continue;
            int pirate=contact(c,cargo.x,cargo.y,1.85);
            if(pirate<0)continue;
            if(!attacked(c,i,cargo.from))continue;
            // A guard must actually be alongside. It can cover only this
            // shipment. A repulsed raider remains a target for the captain.
            if(guarded(i)&&distance(guard(c,i),cargo.x,cargo.y)<=3.0){
                repelled++;covered[i]=true;
                report=c.sites.get(cargo.to).name+"的护航艇挡住海寇";
                continue;
            }
            if(alarm<0&&c.naval.listening()&&distance(cargo,c.x,c.y)<=NavalChart.HEARING){
                alarm=i;attacker=pirate;
            }else settle(c,i,pirate);
        }
    }
    boolean valid(Campaign c){
        northernQuay();
        if(bonded==null||bonded.length!=NavalOrders.PORTS.length*GOODS)return false;
        if(last < -1||last>c.time||sales<0||raids<0||cleared<0||notice==null||notice.length()>96||
            manifests==null||manifests.length!=TRADERS||refit==null||refit.length!=SHIPS-TRADERS||
            breach==null||breach.length!=refit.length||hands==null||hands.length!=refit.length||
            yard==null||yard.length!=refit.length||
            paid<0||paid>=1<<(SHIPS-TRADERS)||tolls==null||tolls.length!=refit.length||
            loot==null||loot.length!=refit.length||legs==null||legs.length!=SHIPS||retry==null||retry.length!=SHIPS||
            risk==null||risk.length!=NavalOrders.PORTS.length||huntedUntil==null||huntedUntil.length!=risk.length||guardDay==null||guardDay.length!=8||
            supplyWeek==null||supplyWeek.length!=8||screens==null||screens.length!=TRADERS||report==null||report.length()>96||
            screened<0||repelled<0||repelled>screened||landed<0||redirected<0||covered==null||covered.length!=TRADERS)return false;
        for(int i=0;i<SHIPS;i++){
            Leg l=legs[i];
            if(retry[i]<0||retry[i]>c.time+(i<TRADERS?2*Campaign.PER_DAY:REST))return false;
            if(l==null)continue; // Legacy traffic uses the old schedule until first tick.
            if(!Naval.port(l.from)||!Naval.port(l.to)||l.from==l.to||l.start>c.time||l.start< -4096||
                l.waitAtSea<0||l.waitAtSea>140||i<TRADERS&&l.waitAtSea>0||l.route(c.seed)==null)return false;
        }
        for(int i=0;i<manifests.length;i++){
            Cargo m=manifests[i];
            if(covered[i]&&!screens[i])return false;
            if(m==null){if(screens[i])return false;continue;}
            Leg l=legs[i];
            if((l==null?!(m.from==FROM[i]&&m.to==TO[i]||m.to==FROM[i]&&m.from==TO[i]):m.from!=l.from||m.to!=l.to)||
                !Naval.port(m.from)||!Naval.port(m.to)||m.item!=Realm.PLACES[m.from].produce()||
                m.count<1||m.count>4||m.cash<1||m.cash>1000||m.owner!=null&&!m.owner.valid()||
                m.escortShare<0||(m.escortShare>0)!=(i==c.naval.hired()))return false;
        }
        // At most one ordinary contract and all three loaded merchant
        // ships can be awaiting the same warehouse. No new departure can
        // reserve exports from a full quay until it clears.
        for(int i=0;i<bonded.length;i++)if(bonded[i]!=0){
            if(bonded[i]<0||bonded[i]>MAX_RETURNS)return false;
            int port=NavalOrders.PORTS[i/GOODS],item=i%GOODS;
            int potential=bonded[i]+c.naval.reserved(port,item);
            for(Cargo m:manifests)if(m!=null&&m.from==port&&m.item==item)potential+=m.count;
            if(potential>MAX_RETURNS)return false;
        }
        for(int i=0;i<risk.length;i++)if(risk[i]<0||risk[i]>6||huntedUntil[i]<0||huntedUntil[i]>c.time+4*Campaign.PER_DAY)return false;
        for(int i=0;i<guardDay.length;i++)if(guardDay[i]<0||guardDay[i]>c.day()||supplyWeek[i]<0||supplyWeek[i]>WarCouncil.week(c))return false;
        for(int i=0;i<refit.length;i++){
            int id=i+TRADERS;
            if(refit[i]<0||refit[i]>c.time+2*Campaign.PER_DAY||loot[i]<0||loot[i]>20||
                breach[i]<0||breach[i]>=frame(id)||hands[i]<0||hands[i]>10||hands[i]==full(id)||yard[i]<0)return false;
            if(tolls[i]<0||tolls[i]>loot[i]||refit[i]>c.time&&(remembers(id)||tolls[i]>0))return false;
            if(work(id)>0&&refit[i]>c.time)return false;
            if(yard[i]>0&&(yard[i]>=work(id)||legs[id]==null||arrival(c,id,legs[id])>0))return false;
        }
        return true;
    }
}
