package cn.blockcrown.sim;

import static cn.blockcrown.sim.Terrain.*;
import static cn.blockcrown.sim.FieldMission.*;

/**
 * One flagship with optional cutters. The crew are real roster seats. The hold, mercantile
 * contract and boat all stay where they were left, including across reloads.
 * Only this object handles strategic voyages. The earlier shore escort remains
 * a TradeRoutes assignment and never supplies a second boat or crew.
 */
public final class Naval {
    public static final int BUY=1,UPGRADE=2,REPAIR=3,CAREEN=4,FETCH=5,SELL=6,UNLOAD=7,REVERSE=8;
    public static final int PASSAGE=0,CONVOY=1,TRADE=2,PATROL=8,CARRY=9;
    public static final int LAUNCH_PRICE=64;
    public static final int REFIT=24, LABOUR=12;
    public static final int SHORE_UP=25;
    public static final int CONVERT=26,DISMANTLE=27,SCRAP=28,CAST_OFF=29;
    public static final int RESTORE=40,AUCTION=41,UNSEAL=42;
    public static final int STOW=100,PURCHASE=300,OFFLOAD=500;
    private static boolean transfer(int action){return action>=STOW&&action<OFFLOAD+200;}
    private static int transferKind(int action){return STOW+200*((action-STOW)/200);}
    public static int batch(int kind,int item,int quantity){
        if((kind!=STOW&&kind!=PURCHASE&&kind!=OFFLOAD)||item<0||item>=Campaign.GOODS.length||quantity<1||quantity>28)return -1;
        return kind+30*item+quantity;
    }
    private static final int CONSORT=700,BEACON=800,SAIL=1000,INTERCEPT=2000;
    private static final int LOT=5000, HOLD_LIMIT=28;
    public static int charter(int merchant){return merchant>=0&&merchant<NavalTraffic.TRADERS?CONSORT+merchant:-1;}
    private static boolean hire(int code){return code>=CONSORT&&code<CONSORT+NavalTraffic.TRADERS;}
    // Never reorder the first five slots: old risk and blockade records index them.
    public static final int NORTH=25;
    private static final int[] PORTS={30,35,33,32,31,NORTH};
    private int level,moored=-1,hull,good=-1,load;
    private TradeReceipt.Sea tradeAtSea,lastTrade;
    private NavalVoyage voyage;
    // Positive only for an intact batch bought here. Mixed or old cargo has
    // no reliable cost. No money or goods can be claimed from this history.
    private int basis;
    private boolean settling;
    // A legacy level-2 ship already owns this rig. Keep only the stowed
    // state when reverting to oars; there is never a second usable hull.
    private boolean looseRig;
    private int serial,trips,wins,escorted,defeats;
    public NavalFleet fleet=new NavalFleet();
    public NavalTraffic traffic=new NavalTraffic();
    public NavalSalvage salvage=new NavalSalvage();
    public NavalCalls calls=new NavalCalls();
    private NavalPrize tow;
    // A physical encounter can offer evidence only for its own settlement.
    // Saving a pending encounter cannot turn it into a captured vessel.
    private transient NavalPrize witness;
    private transient int witnessTicket,foeCondition,takenAboard;
    private transient boolean distant,timedOut,targetedFlagship,hitFlagship;
    private int pirate=-1;
    // One voluntary watch on a single paid crossing. 0 quiet, 1 listening,
    // 2+ the actual independent merchant index during the encounter only.
    private int beacon,lookout;
    private transient NavalChart.Relief approach;
    private int quarry=-1,departed;
    // lane includes both markets, their roads and all the actual water cells.
    // cursor is the last fully reached cell. Returning traverses it backwards.
    private int[] lane={};
    private int start=-1,goal=-1,cursor,first,meet,last,mode;
    private boolean danger,met,back,limping;
    private int freight,goods=-1,amount,fee;
    // Null is a real legacy contract if already under way: there was no
    // merchandise invoice then. Never infer it from a later market.
    private NavalInvoice invoice;
    private int[] released=new int[PORTS.length];
    private int hired=-1,contracts;
    // A pre-existing signed contract always keeps its promised terms.
    // Store the condition separately from the amount already in escrow.
    private boolean graded;
    private int berth;
    private static final String[] WINDS={"北","东北","东","东南","南","西南","西","西北"};
    private String receipt="";

    public static boolean port(int id){for(int p:PORTS)if(p==id)return true;return false;}
    public static int[] ports(){return PORTS.clone();}
    public static int listen(int port){return port(port)?BEACON+port:-1;}
    private static boolean signals(int action){return action>=BEACON&&action<BEACON+48;}
    public static int sail(int id,int kind){return SAIL+10*id+kind;}
    public static int consignment(int port,int item,int quantity){
        if(!port(port)||item<0||item>=Campaign.GOODS.length||quantity<1||quantity>HOLD_LIMIT)return -1;
        return LOT+(port*Campaign.GOODS.length+item)*HOLD_LIMIT+quantity-1;
    }
    private static boolean parcel(int action){
        return action>=LOT&&action<LOT+Realm.PLACES.length*Campaign.GOODS.length*HOLD_LIMIT;
    }
    private static int itinerary(int action){
        if(!parcel(action))return action;
        int pair=(action-LOT)/HOLD_LIMIT;
        return sail(pair/Campaign.GOODS.length,TRADE+pair%Campaign.GOODS.length);
    }
    public static int patrol(int id,int target){return INTERCEPT+10*id+target;}
    public boolean pursuing(){return sailing()&&mode==PATROL&&!back&&!met;}
    public int quarry(){return pursuing()?quarry:-1;}
    public int station(){return pursuing()?lane[meet]:-1;}
    public boolean sighted(Campaign c){return pursuing()&&traffic.underway(c,quarry)==departed;}
    public boolean waiting(Campaign c){return !danger&&cursor==meet&&sighted(c)&&traffic.linger(c,quarry)>0;}
    public boolean sailing(){return lane.length>0;}
    public boolean afloat(){return sailing()&&cursor>=first&&cursor<=last;}
    public boolean returning(){return back;}
    public boolean escort(){return sailing()&&mode==CONVOY&&fee>0;}
    public boolean listening(){return beacon==1;}
    public boolean responding(){return beacon>=2;}
    public int watching(){return lookout;}
    private boolean onWatch(Campaign c){
        return listening()&&lookout<Campaign.PER_HOUR&&cursor>first&&cursor<last&&c.count()>0&&
            traffic.nearby(c)&&NavalChart.clear(Terrain.atlas(c.seed),lane[cursor]%W,lane[cursor]/W);
    }
    public int trader(){return responding()?beacon-2:-1;}
    private NavalChart.Relief approach(Campaign c){
        if(!responding())return null;
        if(approach==null)approach=NavalChart.relief(c,lane[cursor],traffic.at(c,trader()),traffic.at(c,pirate));
        return approach;
    }
    /** A local rescue stays on the current track. A diversion temporarily
     * fights in the common bay and rejoins the unmodified sailing route. */
    public int reliefCell(Campaign c){
        var p=approach(c);return p==null||p.hours()==0?-1:p.square();
    }
    public int reliefHours(Campaign c){
        var p=approach(c);return p==null?0:p.hours();
    }
    int diversion(Campaign c,double dx,double dy){
        double length=Math.hypot(dx,dy);
        return Math.max(1,(int)Math.ceil(length/pace(c,cursor,dx,dy)+length/pace(c,cursor,-dx,-dy)));
    }
    public boolean protecting(){return responding()||escort();}
    public int merchantOrigin(){return responding()?traffic.origin(trader()):start;}
    public String call(Campaign c){return traffic.shipment(c,trader());}
    public boolean threatened(){return sailing()&&danger&&!met&&!back;}
    public int origin(){return start;}
    public boolean waitingForRoom(){return berth>0;}
    public int shortfall(Campaign c){
        return !waitingForRoom()?0:Math.max(0,amount-c.sites.get(goal).space(goods));
    }
    int reserved(int port,int item){
        return hired<0&&start==port&&goods==item&&fee>0?amount:0;
    }
    public int transport(){return escort()?freight:0;}
    public int promised(){return fee;}
    public int cargoValue(){return invoice==null?traffic.hireValue(hired):invoice.cash();}
    public int escrow(){return !escort()?0:hired>=0?cargoValue():cargoValue()+fee;}
    public boolean issued(Campaign c,int port){
        int slot=NavalOrders.slot(port);
        return slot>=0&&released[slot]==c.day();
    }
    public int due(){
        if(!escort()||back||freight<1)return 0;
        if(!graded||freight*2>=NavalDuel.FREIGHT)return fee;
        return Math.max(1,freight*4>=NavalDuel.FREIGHT?fee*3/4:fee/2);
    }
    public int planks(){
        if(!met||!escort()||!graded||back||freight<=0||due()>=fee)return 0;
        return freight*4>=NavalDuel.FREIGHT?1:2;
    }
    public int destination(){return back?start:goal;}
    public int moored(){return sailing()?-1:moored;}
    public void watch(Campaign c){
        calls.expire(c);
        // Merchants and the coast guard keep their own time even when the
        // player never buys a ship. No player accounts are used here.
        traffic.step(c);
    }
    /** The W3 vote already accounts for the loss of income and grain.
     * These are navigation restrictions only, attached to the actual seal. */
    public static boolean blockaded(Campaign c,int site){
        return site==HarbourPlan.SITE&&c.fronts.blockade>0&&c.sites.get(site).faction==c.compact.decrees.effective(5);
    }
    public int contact(){return pirate;}
    public NavalPrize tow(){return tow;}
    public int boat(){return level;}
    public boolean hasWideRig(){return level==2||looseRig;}
    public int hp(){return hull;}
    public int maxHull(){return level==2?132:level==1?96:0;}
    public int crewLimit(){return level==2?10:7;}
    public String boatName(){return level==2?"宽舷帆船":level==1?"快桨帆船":"尚无船只";}
    public int capacity(){return level==2?28:level==1?14:0;}
    public int hold(){return load;}
    public int good(){return good;}
    public int trips(){return trips;}
    public int victories(){return wins;}
    /** Only outcomes from a deployed battle count. Passing the blockade,
     * hearing a distress call or backing out on the chart grants no record. */
    public int battles(){return wins+defeats;}
    public int deliveries(){return escorted+contracts;}
    public int contracts(){return contracts;}
    public int hired(){return hired;}
    int inWake(){
        return hired<0||!afloat()?-1:lane[Math.max(first,Math.min(last,cursor+(back?2:-2)))];
    }
    public int defeats(){return defeats;}
    public String receipt(){return receipt;}
    public TradeReceipt.Sea latest(){return lastTrade;}
    public NavalVoyage voyage(){return voyage;}
    void payWages(int paid){if(voyage!=null&&sailing())voyage.payCrew(paid);}
    public TradeReceipt.Sea underway(){return tradeAtSea;}
    public int purchaseCost(){return basis;}
    /** Current marginal cash spread only. No route is reserved or chosen
     * automatically, and a future encounter is not information for the buyer. */
    public Offer prospect(Campaign c,int dest,int item){
        if(!port(c.here)||!port(dest)||item<0||item>=Campaign.GOODS.length)return null;
        Offer base=offer(c,sail(dest,TRADE+item));
        if(!base.enabled()||base.accepted<1)return null;
        var here=c.sites.get(c.here);var there=c.sites.get(dest);
        int margin=0,best=0,amount=0;
        for(int i=0;i<base.accepted;i++){
            margin+=there.price(item,there.stock[item]+i,false)-here.price(item,here.stock[item]-i,true);
            if(margin>best){best=margin;amount=i+1;}
        }
        return amount==0?null:offer(c,consignment(dest,item,amount));
    }
    public Offer prospect(Campaign c){
        if(!port(c.here)||load>0||moored!=c.here||sailing())return null;
        Offer best=null;
        for(int dest:PORTS)if(dest!=c.here)for(int item=0;item<Campaign.GOODS.length;item++){
            Offer q=prospect(c,dest,item);
            if(q==null||!q.enabled())continue;
            if(best==null||q.income-q.cost>best.income-best.cost||
                q.income-q.cost==best.income-best.cost&&q.cost<best.cost)best=q;
        }
        return best;
    }
    public String outcome(Campaign c){
        return sailing()&&met&&!c.mission.active()&&receipt.equals(c.message)?receipt:"";
    }
    public int steps(){return lane.length;}
    public int next(){return cursor+(back?-1:1);}
    public int tile(int index){return lane[index];}
    public int dangerCell(){return threatened()?lane[meet]:-1;}
    public boolean water(int i){return sailing()&&i>=first&&i<=last;}
    public String manifest(){
        if(pursuing())return "追缉 "+(quarry-NavalTraffic.TRADERS+1)+" 号海寇船";
        if(escort())return (hired<0?"护送 ":"护送 "+(hired+1)+" 号商船，")+Campaign.GOODS[goods]+" "+amount+" 份"+
                (back?"，返航无酬":"，酬金 "+due()+" 银")+(load>0?"，另带 "+load+" 份船货":"");
        if(tow!=null)return "拖带 "+tow.label()+(load>0?"，船货 "+load+" 份":"");
        if(load>0)return "船载"+Campaign.GOODS[good]+" "+load+" 份";
        return "船舱空置";
    }
    /** The two visible raiders keep their own fittings. An unmarked escort
     * encounter draws its hull from the crossing, not the player's upgrades. */
    public static boolean heavyRaider(int id){return id==NavalTraffic.TRADERS+1;}
    public static String raiderName(int id){return heavyRaider(id)?"重弩船":"快袭桨艇";}
    public boolean heavyRaider(Campaign c){
        return pirate>=0?heavyRaider(pirate):((c.seed+trips+start+goal)&1L)!=0;
    }
    public int opposition(Campaign c){
        // Loading a pending engagement must not add or remove a soldier even
        // when it predates the two standing crews.
        if(c.mission.type==NAVAL&&c.mission.valid(c)){
            int hands=c.parties.get(c.mission.slot).count;
            if(hands>=1&&hands<=10)return hands;
        }
        if(pirate>=NavalTraffic.TRADERS)return traffic.crew(pirate);
        return Math.min(10,Math.max(3,Math.min(c.count(),crewLimit())+(escort()?1:0)));
    }
    public long battleSeed(Campaign c){return Terrain.mix(c.seed+0x61ab96fL*trips+31L*start+goal);}
    public int wind(Campaign c){
        return (int)Math.floorMod(Terrain.mix(c.seed+0x478fca5L*(c.time/30)),8L);
    }
    public int strength(Campaign c){return 1+Math.floorMod((int)Terrain.mix(c.seed+71L*(c.time/30)),3);}
    public static String direction(int to){return WINDS[Math.floorMod(to,8)];}
    public String weather(Campaign c){return "风吹向"+direction(wind(c))+"，风力 "+strength(c)+" 级";}
    public String status(Campaign c){
        if(!sailing())return receipt;
        if(waitingForRoom())return progress(c);
        return (back?"返往":"前往")+c.sites.get(destination()).name+
                (afloat()&&!limping?"，"+weather(c):"")+"，"+progress(c);
    }
    /** The harbour card already shows the destination and the wind separately. */
    public String progress(Campaign c){
        return transit(c)+(sailing()&&c.paused?"。已暂停，按空格继续":"");
    }
    public String transit(Campaign c){
        if(!sailing())return "";
        if(waitingForRoom())return c.sites.get(goal).name+(shortfall(c)>0?"还缺 "+shortfall(c)+" 个货位":"可交单")+
                (c.paused?"":"，正在候仓");
        int pct=(int)(100L*(back?lane.length-1-cursor:cursor)/(lane.length-1));
        String activity=listening()?(onWatch(c)?"，正在收帆听号":"，正在听号"):waiting(c)?"，正在候敌":
            pursuing()?(sighted(c)?"，正在追击":"，已失去踪迹"):"";
        String route=!afloat()?"，接驳陆路":limping?"，正在拖航":tow!=null?"，拖带俘船":"";
        return "已走 "+pct+"%"+route+activity;
    }
    private static int distance(int a,int b){
        var u=Realm.PLACES[a];var v=Realm.PLACES[b];
        return (int)Math.ceil(Math.hypot(u.x()-v.x(),u.y()-v.y()));
    }
    private int recall(Campaign c){return 4+(distance(c.here,moored)+7)/8;}
    public int recallHours(Campaign c){
        return port(moored)&&port(c.here)&&c.here!=moored?2+distance(c.here,moored)/10:0;
    }
    private boolean deliveryClosed(Campaign c){
        return invoice!=null&&!invoice.intact(c)||!NavalOrders.open(c,start,goal)||shut(c,start)||shut(c,goal);
    }
    /** Keep the vessel where it was while the market and armies advance.
     * A village may be besieged and then relieved within a single recall.
     * W3 bars sailing but not work on a vessel already in this shipyard. */
    private boolean work(Campaign c,int hours,int action){
        int place=c.here;
        for(int h=0;h<hours;h++){
            int now=c.time;
            c.spendHours(1);
            if(c.time-now!=Campaign.PER_HOUR||c.encounter>=0||c.mission.active()||c.domain.underArms()||
                c.here!=place)return false;
            if(action==SHORE_UP){
                if(deliveryClosed(c))return false;
            }else if(shut(c,place)||action==FETCH&&
                (shut(c,moored)||blockaded(c,place)||blockaded(c,moored)||tow!=null&&!canTow(c,moored,place)))return false;
        }
        return true;
    }
    private int repair(){return (maxHull()-hull+fleet.missing()+2)/3;}
    /** Shipyard stores are consumed only after the owner has returned to this
     * port. A material order also invalidates the earlier cash repair quote. */
    int service(Campaign c,int capacity){
        if(level==0||sailing()||moored!=c.here||capacity<=0||shut(c,c.here))return 0;
        int amount=Math.min(maxHull()-hull,capacity);
        hull+=amount;
        amount+=fleet.restore(capacity-amount);
        if(amount>0)serial++;
        return amount;
    }
    private static boolean shut(Campaign c,int i){return TradeGuide.shut(c,i);}
    /** A land visit may still be possible when sailing or trade is blocked. */
    public static String barrier(Campaign c,int id){
        if(!port(id))return "请先到港口";
        String closed=TradeGuide.block(c,id);
        if(!closed.isEmpty())return closed;
        return blockaded(c,id)?"风帆港封港还剩 "+c.fronts.blockade+" 周":"";
    }
    private String holdBlock(int item,int quantity){
        if(load>0&&item!=good)return "船舱只装一类货";
        return quantity>capacity()-load?"船舱余位不足":"";
    }
    private String blocked(Campaign c,int action){
        if(c.encounter>=0||c.mission.active()||c.domain.underArms())return "先结束当前战斗";
        if(NavalPrize.handling(action)){
            if(tow==null)return "没有拖带俘船";
            if(action==CAST_OFF){
                if(!c.paused)return "请先暂停";
                return sailing()||c.here==moored?"":"请先回到停泊港";
            }
        }
        if(action==SHORE_UP){
            if(planks()==0)return "当前商船无需补修";
            if(deliveryClosed(c))return "商船已无法交单，请返港";
            if(!c.paused)return "请先暂停航程";
            if(c.cargo[2]<planks())return "行囊原木不足";
            return "";
        }
        if(sailing())return action==REVERSE&&!back?"":"航行中不能使用陆上设施";
        if(!port(c.here))return "请先到港口";
        if(c.career.attached>=0)return "请先离开随行军团";
        if(!c.paused||!c.path.isEmpty()||c.waitUntil>=0||c.tracking>=0)return "请先停止行军或等待";
        if(shut(c,c.here))return "港口因战事暂时封闭";
        if(action==BUY)return level>0?"已有船只":"";
        if(level==0)return "请先购船";
        if(action==FETCH){
            if(moored==c.here)return "船在本港";
            if(blockaded(c,c.here)||blockaded(c,moored))return "封港期间不能调船";
            if(tow!=null&&!canTow(c,moored,c.here))return "战时不能跨港拖带";
            return shut(c,moored)?"停泊港暂时封闭":"";
        }
        if(moored!=c.here)return "请先调船到本港";
        if(NavalPrize.handling(action))return tow.blocked(c,action);
        if(action==UPGRADE||action==REFIT){
            if(action==UPGRADE&&hasWideRig())return "已经购置宽舷套件";
            if(action==REFIT&&!hasWideRig())return "先购置宽舷套件";
            if(level==2&&load>14)return "快桨舱位 14 份，先卸下超出的货物";
            if(hull<maxHull()||fleet.missing()>0)return "先修复船队再换装";
            return "";
        }
        if(action==REPAIR||action==CAREEN)return repair()==0?"船体完好":"";
        if(action>=NavalFleet.BOW&&action<=NavalFleet.ROSTER||
            action>=NavalFleet.AUTO&&action<=NavalFleet.ARCHERS)return fleet.blocked(action);
        if(action==RESTORE||action==AUCTION)return salvage.blocked(c,action==RESTORE);
        if(action==UNSEAL){
            var lot=salvage.prize();
            return lot==null?"没有追回的失货":holdBlock(lot.item(),lot.count());
        }
        if(action==UNLOAD||action==SELL)return load==0?"船舱空置":"";
        if(transfer(action)){
            int kind=transferKind(action),g=(action-kind)/30,n=(action-kind)%30;
            if(batch(kind,g,n)!=action)return "无此装卸指令";
            if(kind==OFFLOAD){
                if(g!=good||n>load)return "舱中货物不足";
                return c.capacity()-c.load()<n?"行囊余位不足":"";
            }
            String denied=holdBlock(g,n);
            if(!denied.isEmpty())return denied;
            if(kind==STOW)return c.cargo[g]<n?"行囊中存货不足":"";
            return c.sites.get(c.here).stock[g]<n?"市场存货不足":"";
        }
        boolean patrol=action>=INTERCEPT;
        int base=patrol?INTERCEPT:SAIL;
        int dest,job;
        if(hire(action)){
            var q=traffic.tender(c,action-CONSORT);
            if(q==null)return "该船已离港或未能装货";
            dest=q.port();job=CONVOY;
        }else{
            if(action<base||action>base+480)return "无此航程";
            dest=(action-base)/10;job=patrol?PATROL:(action-base)%10;
        }
        if(!port(dest)||dest==c.here||!patrol&&job!=CARRY&&job>=TRADE+Campaign.GOODS.length)return "另选一座港口";
        if(blockaded(c,c.here)||blockaded(c,dest))return "风帆港封港还剩 "+c.fronts.blockade+" 周";
        if(shut(c,dest))return "目的港封闭";
        if(tow!=null){
            if(job!=PASSAGE)return "拖带俘船时仅可直航";
            if(!canTow(c,c.here,dest))return "战时不能跨港拖带";
        }
        if(job==CONVOY){
            if(c.count()<1)return "护航至少需一名可出战的部下";
            if(!NavalOrders.open(c,c.here,dest))return "两港交战或暂停通商";
            if(!hire(action)&&issued(c,c.here))return "本港今日已派单，明日再接或查随船单";
        }
        if(hull<maxHull()/3)return "船体破损，请先修补";
        if(c.routes.active(TradeRoutes.SHIP)||c.routes.active(TradeRoutes.SAIR)||c.routes.active(TradeRoutes.WHEAT))
            return "请先结束护船、押送或运粮任务";
        if(job==CARRY&&load==0)return "先在船舱装货";
        if(job!=CARRY&&job!=PASSAGE&&!hire(action)&&load>0)return "先自运或卸下船货";
        if(c.mission.convalescent(c)&&job!=PASSAGE)return "养伤期间仅可直航";
        if(patrol){
            int target=(action-base)%10;
            if(c.count()==0)return "巡缉至少要带一名士兵";
            if(traffic.where(c,target)<0)return "海寇不在航道上";
        }
        return "";
    }
    private boolean canTow(Campaign c,int from,int to){
        return NavalOrders.open(c,from,to)&&NavalPrize.trading(c,from)&&NavalPrize.trading(c,to);
    }
    /** The same quote supplies the display and the server debit. A custom lot
     * requests an exact count but carries no price, risk roll or combat result. */
    public record Offer(int code,int stamp,int cost,int income,int good,int quantity,boolean risk,String block,
                        int cargoValue,int accepted) {
        public boolean enabled(){return block.isEmpty();}
        public int destination(){return (itinerary(code)-SAIL)/10;}
        public int escrow(){return cargoValue==0?0:hire(code)?cargoValue:cargoValue+income;}
    }
    private int mark(Campaign c,int op,int cost,int income,int item,int n,NavalInvoice bill){
        long k=((((((long)serial*53+c.here)*1501+op)*1009+cost)*1009+income)*11+item)*37+n;
        if(bill!=null)k=k*65537+bill.hashCode();
        if(op==RESTORE)k=k*4099+salvage.seal(c);
        if(op==UNSEAL&&salvage.prize()!=null){
            k=k*65537+salvage.prize().hashCode();
            k=((k*4099+salvage.seal(c))*37+load)*11+good;
        }
        if(tow!=null&&NavalPrize.handling(op)){
            k=k*65537+tow.hashCode();
            if(op!=CAST_OFF&&port(c.here)){
                var dock=c.sites.get(c.here);
                k=k*257+dock.faction*19L+dock.lord;
                if(op==SCRAP)k=k*257+Enterprise.sale(dock,2,tow.timber(),dock.cash).value();
            }
        }
        if(hire(op)){
            var q=traffic.tender(c,op-CONSORT);
            if(q!=null)k=k*65537+q.port()*1024L+q.cash()*2L+(q.allied()?1:0);
            k^=c.time*0x1e91c13L;
        }
        return (int)Terrain.mix(c.seed^k^(op>=INTERCEPT?c.time*0x1e91c13L:0));
    }
    public Offer offer(Campaign c,int ticket){
        int action=itinerary(ticket);
        int requested=parcel(ticket)?(ticket-LOT)%HOLD_LIMIT+1:0;
        if(signals(action)){
            Offer fare=offer(c,sail(action-BEACON,PASSAGE));
            String reason=!fare.enabled()?fare.block:tow!=null?"拖船途中不可驰援":
                c.count()<1?"听号至少需一名可出战部下":c.mission.convalescent(c)?"养伤期间不可驰援":"";
            return new Offer(action,mark(c,action,fare.cost,0,-1,0,null),fare.cost,0,-1,0,false,reason,0,0);
        }
        String reason=blocked(c,action);
        int cost=0,earn=0,item=-1,n=0,accepted=0;
        NavalInvoice bill=null;
        boolean danger=false;
        if(reason.isEmpty()){
            var here=c.sites.get(sailing()?start:c.here);
            switch(action){
                case BUY->cost=LAUNCH_PRICE;
                case SHORE_UP->{item=2;n=planks();earn=fee-due();}
                case CONVERT->{cost=tow.labour(this);n=tow.frame();}
                case DISMANTLE->n=tow.repairs(this);
                case SCRAP->{earn=tow.value(here);n=tow.timber()+tow.iron();}
                case UPGRADE->cost=118;
                case REFIT->cost=LABOUR;
                case NavalFleet.BOW,NavalFleet.BELT,NavalFleet.BUILD,NavalFleet.ROSTER,
                     NavalFleet.AUTO,NavalFleet.SHIELDS,NavalFleet.ARCHERS->cost=fleet.price(action);
                case REPAIR->cost=c.relations.oar.freeRepair(c,c.here)?0:repair();
                case FETCH->cost=recall(c)+2*load+(tow==null?0:tow.freight());
                case UNLOAD->{
                    item=good;n=Math.min(load,Math.max(0,c.capacity()-c.load()));
                    if(n==0)reason="行囊已满";
                }
                case SELL->{
                    item=good;n=Math.min(load,here.space(good));
                    for(int i=0;i<n;i++){
                        int price=here.price(good,here.stock[good]+i,false);
                        if(price+earn>here.cash){n=i;break;}
                        earn+=price;
                    }
                    if(n==0)reason="市场无余银或货位";
                }
                case RESTORE,AUCTION,UNSEAL->{
                    var batch=salvage.prize();item=batch.item();n=batch.count();
                    if(action==AUCTION)earn=Enterprise.sale(here,item,n,here.cash).value();
                }
                case REVERSE,CAREEN,CAST_OFF->{}
                default->{
                    if(transfer(action)){
                        int kind=transferKind(action);item=(action-kind)/30;n=(action-kind)%30;
                        if(kind==PURCHASE)for(int j=0;j<n;j++)cost+=here.price(item,here.stock[item]-j,true);
                        break;
                    }
                    if(hire(action)){
                        var lot=traffic.tender(c,action-CONSORT);
                        item=lot.item();accepted=n=lot.count();earn=lot.fee();
                        bill=NavalInvoice.sign(c,lot.port(),item,n,lot.cash());break;
                    }
                    if(action>=INTERCEPT){item=(action-INTERCEPT)%10;break;}
                    int dest=(action-SAIL)/10,kind=(action-SAIL)%10;
                    var target=c.sites.get(dest);
                    if(kind==CONVOY){
                        item=Realm.PLACES[c.here].produce();
                        int limit=Math.min(Math.min(capacity(),Math.max(0,here.stock[item]-4)),target.space(item));
                        int invoiceCost=0;
                        for(;n<limit;n++){
                            int next=invoiceCost+target.price(item,target.stock[item]+n,false);
                            int carriage=NavalInvoice.hire(c.here,dest,n+1);
                            if(next+carriage>target.cash)break;
                            invoiceCost=next;earn=carriage;
                        }
                        danger=true;
                        if(traffic.bonded(c.here,item)>0)reason="本港退货待入库 "+traffic.bonded(c.here,item)+" 份";
                        else if(limit<3)reason="本港货源或对岸空位不足 3 份";
                        else if(n<3)reason="对岸付不起 3 份货款及护航酬金";
                        if(!reason.isEmpty()){n=earn=0;break;}
                        accepted=n;
                        bill=NavalInvoice.sign(c,dest,item,n,invoiceCost);
                    }else if(kind==PASSAGE){
                        cost=4+distance(c.here,dest)/30+2*load+(tow==null?0:tow.freight());
                    }else if(kind==CARRY){
                        item=good;n=load;
                        var sale=Enterprise.sale(target,good,load,target.cash);
                        earn=sale.value();accepted=sale.n();
                        danger=Math.floorMod(Terrain.mix(c.seed+1597L*(trips+1)+397L*c.here+dest),3)==0;
                    }else{
                        item=kind-TRADE;
                        n=Math.min(capacity(),here.stock[item]);
                        if(requested>0){
                            if(requested>n){reason=requested>capacity()?"舱位不足":"本港存货不足";n=0;break;}
                            n=requested;
                        }
                        int demand=target.space(item);
                        for(int i=0;i<n;i++){
                            int price=here.price(item,here.stock[item]-i,true);
                            if(requested==0&&cost+price>c.gold){n=i;break;}
                            cost+=price;
                            if(i<demand){
                                int resale=target.price(item,target.stock[item]+i,false);
                                if(earn+resale>target.cash)demand=i;
                                else{earn+=resale;accepted++;}
                            }
                        }
                        if(n==0)reason=here.stock[item]<=0?"本港无货":"银币不足";
                        danger=Math.floorMod(Terrain.mix(c.seed+1597L*(trips+1)+397L*c.here+dest),3)==0;
                    }
                }
            }
            if(reason.isEmpty()&&cost>c.gold)reason="银币不足";
        }
        int stamp=mark(c,ticket,cost,earn,item,n,bill);
        if(reason.isEmpty()&&action>=SAIL&&action<INTERCEPT){
            int kind=(action-SAIL)%10;
            if(kind>=TRADE&&kind<PATROL||kind==CARRY){
                var to=c.sites.get((action-SAIL)/10);
                stamp=(int)Terrain.mix((((long)stamp*37+accepted)*13+c.sites.get(c.here).faction)*13+to.faction);
            }
        }
        return new Offer(ticket,stamp,cost,earn,item,n,danger,reason,
            bill==null?0:bill.cash(),accepted);
    }
    public boolean command(Campaign c,String op,int action,int stamp){
        if(!"naval".equals(op)){
            if(!sailing())return false;
            switch(op){
                case "pause"->c.paused=!c.paused;
                case "speed"->{if(action==1||action==2||action==4)c.speed=action;}
                case "stop"->{c.paused=true;c.message="航程暂停，空格继续";}
                default->c.message="航行途中请先靠港";
            }
            return true;
        }
        var q=offer(c,action);
        if(!q.enabled()){c.message=q.block;return true;}
        if(q.stamp!=stamp){c.message="港务报价已变，请重新确认";return true;}
        // A rejected quote changes nothing. A confirmed new order at the
        // quay ends the preceding conversation, even on a paused clock.
        if(!sailing())calls.quiet();
        if(action==REVERSE){turnBack(c,false);c.paused=false;return true;}
        if(action>=SAIL||hire(action)||signals(action)){depart(c,q);return true;}
        c.gold-=q.cost;serial++;
        if(transfer(action)){
            int kind=transferKind(action);
            String goods=Campaign.GOODS[q.good]+" "+q.quantity+" 份";
            if(kind==OFFLOAD){
                disposed(q.quantity,0);
                c.cargo[q.good]+=q.quantity;reduce(q.quantity);
                record(c,goods+"已卸入行囊");
            }else{
                if(kind==STOW)c.cargo[q.good]-=q.quantity;
                else{
                    var s=c.sites.get(c.here);s.stock[q.good]-=q.quantity;s.cash+=q.cost;
                    c.stories.trade(c,q.good,q.quantity,q.cost,true);
                }
                addGoods(q,kind==PURCHASE);
                record(c,goods+(kind==STOW?"已从行囊装船":"已装船，支付 "+q.cost+" 银"));
            }
            return true;
        }
        switch(action){
            case BUY->{level=1;moored=c.here;hull=maxHull();record(c,"购入"+boatName()+"，支付 "+q.cost+" 银");}
            case SHORE_UP->{
                if(work(c,2*q.quantity,action)&&c.cargo[q.good]>=q.quantity){
                    c.cargo[q.good]-=q.quantity;
                    freight=NavalDuel.FREIGHT/2;calls.patched();
                    record(c,"商船补修用去 "+q.quantity+" 份原木，耗时 "+(2*q.quantity)+" 小时，交单可得 "+due()+" 银");
                }else record(c,"补修中断，未用原木");
            }
            case CONVERT,DISMANTLE,SCRAP,CAST_OFF->{
                String result=tow.settle(c,q);
                tow=null;
                record(c,result);
            }
            case UPGRADE,REFIT->{
                looseRig=level==2;level=looseRig?1:2;hull=maxHull();
                record(c,"改装"+boatName()+"，支付 "+q.cost+" 银");
            }
            case NavalFleet.BOW,NavalFleet.BELT,NavalFleet.BUILD,NavalFleet.ROSTER,
                 NavalFleet.AUTO,NavalFleet.SHIELDS,NavalFleet.ARCHERS->{
                String line=fleet.apply(action);record(c,line+(q.cost>0?"，支付 "+q.cost+" 银":""));
            }
            case REPAIR->{
                hull=maxHull();fleet.repair();
                calls.say(c,c.relations.oar.repaired(c,c.here));
                record(c,"船体修复"+(q.cost==0?"，本次免银":"，支付 "+q.cost+" 银"));
            }
            case CAREEN->{
                if(work(c,24,action)){hull=maxHull();fleet.repair();record(c,"船体修复，用时 24 小时");}
                else record(c,"停工，船体尚未修复");
            }
            case FETCH->{
                int hours=recallHours(c);
                if(work(c,hours,action)){
                    settling=false;
                    moored=c.here;
                    record(c,"调船抵港，用时 "+hours+" 小时，支付 "+q.cost+" 银");
                }else{
                    c.gold+=q.cost;
                    record(c,"调船中断，船货留在"+c.sites.get(moored).name+"，退还 "+q.cost+" 银");
                }
            }
            case UNSEAL->{
                var lot=salvage.unseal();
                addGoods(q,false);
                calls.unsealed(c);
                record(c,"失货已拆封，"+lot.label(c)+"转入船舱，未售出，不能再归还");
            }
            case RESTORE,AUCTION->{
                var lot=salvage.prize();
                int owner=action==RESTORE?salvage.recipient(c):-1;
                String result=salvage.settle(c,action==RESTORE,q.income);
                if(action==RESTORE)calls.returned(c,owner);
                else calls.sold(c,lot);
                record(c,result);
            }
            case SELL,UNLOAD->{
                if(action==UNLOAD)c.cargo[q.good]+=q.quantity;
                else sell(c,q);
                disposed(q.quantity,action==SELL?q.income:0);
                reduce(q.quantity);
                record(c,(action==UNLOAD?"转入行囊 ":"售出 ")+Campaign.GOODS[q.good]+" "+q.quantity+" 份"+(action==SELL?"，收入 "+q.income+" 银":""));
            }
            default->throw new IllegalStateException();
        }
        return true;
    }
    private void addGoods(Offer q,boolean bought){
        // Mixed cargo has no single purchase basis. Freeze any old arrival
        // receipt before the added goods can be sold or taken ashore.
        settling=false;
        basis=bought&&(load==0||basis>0)?basis+q.cost:0;
        good=q.good;load+=q.quantity;
    }
    private void disposed(int quantity,int cash){
        if(!settling)return;
        lastTrade=lastTrade.dispose(quantity,cash);
        settling=lastTrade.stock()>0;
    }
    private void reduce(int n){load-=n;basis=0;if(load==0)good=-1;}
    private void sell(Campaign c,Offer q){
        var p=c.sites.get(c.here);
        p.cash-=q.income;p.stock[q.good]+=q.quantity;
        Enterprise.sell(c,c.here,q.good,q.quantity,q.income);
        // This is the one cash transfer for an automatic sale or a later
        // partial sale. A cargo receipt, escort fee or unpaid consignment
        // must not independently award trade experience.
        c.professions.sold(c,q.income);
    }
    private void depart(Campaign c,Offer q){
        boolean listen=signals(q.code);
        if(listen)q=offer(c,sail(q.code-BEACON,PASSAGE));
        int routeCode=itinerary(q.code);
        boolean hunt=routeCode>=INTERCEPT;
        var merchant=hire(q.code)?traffic.tender(c,q.code-CONSORT):null;
        int dest=merchant!=null?merchant.port():(routeCode-(hunt?INTERCEPT:SAIL))/10;
        var boarding=NavalChart.board(c,hunt?NavalChart.pursue(c.seed,c.here,dest,traffic.where(c,q.good)):
            NavalChart.plot(c.seed,c.here,dest));
        if(boarding==null){c.message="暂未找到此航道";return;}
        var route=boarding.route();
        var site=c.sites.get(c.here);
        if(merchant!=null&&!traffic.hire(c,merchant)){c.message="商船货单有变";return;}
        serial++;trips++;berth=0;witness=null;distant=false;
        beacon=listen?1:0;lookout=0;
        hired=merchant==null?-1:merchant.vessel();
        mode=merchant!=null?CONVOY:hunt?PATROL:(routeCode-SAIL)%10;
        settling=false;
        tradeAtSea=mode==CARRY||mode>=TRADE&&mode<PATROL
            ?TradeReceipt.Sea.load(trips,c.here,dest,q,mode==CARRY?basis:q.cost):null;
        if(tradeAtSea!=null)basis=0;
        quarry=hunt?q.good:-1;
        departed=hunt?traffic.underway(c,quarry):0;
        voyage=new NavalVoyage(trips,c.here,dest,mode,c.gold,q.cost);
        c.gold-=q.cost;graded=mode==CONVOY;
        invoice=graded?NavalInvoice.sign(c,dest,q.good,q.quantity,q.cargoValue):null;
        if(hired>=0){
            // A real merchant keeps a single market escrow. The agreed fee
            // is a share of that sale, and is never reserved a second time.
            fee=q.income;goods=q.good;amount=q.quantity;freight=NavalDuel.FREIGHT;
        }else if(mode==CONVOY){
            // One scheduled sailing per issuing port per day, even if
            // the captain later cancels. Named vessels have their own clock.
            released[NavalOrders.slot(c.here)]=c.day();
            c.sites.get(dest).cash-=q.escrow();fee=q.income;
            goods=q.good;amount=q.quantity;freight=NavalDuel.FREIGHT;
            site.stock[goods]-=amount;
        }else if(mode>=TRADE&&mode<PATROL){
            good=q.good;load=q.quantity;
            site.stock[good]-=load;site.cash+=q.cost;
            c.stories.trade(c,good,load,q.cost,true);
        }
        lane=route.cells().clone();first=route.first();last=route.last();meet=route.rendezvous();cursor=boarding.cursor();
        pirate=-1;
        goal=dest;start=c.here;danger=q.risk;met=back=limping=false;
        c.halt();c.clearRoute();c.here=-1;c.paused=false;
        if(escort())calls.signed(c);
        record(c,"前往"+c.sites.get(dest).name+"，"+manifest()+(q.cost>0?"，支付 "+q.cost+" 银":"")+
            (listen?"，本程听号一次":mode==PASSAGE||mode==PATROL?"":"，注意海寇"));
    }
    private void record(Campaign c,String line){
        receipt=line;c.note(line);
    }
    private void turnBack(Campaign c,boolean disabled){
        // Still between two cells: retrace the same segment first, even at
        // harbour entrances. Never cut across a cape by skipping the bend.
        if(c.x!=lane[cursor]%W||c.y!=lane[cursor]/W)cursor++;
        back=true;danger=false;limping=disabled;serial++;berth=beacon=lookout=0;
        record(c,(disabled?"船只受损，":"")+"返往"+c.sites.get(start).name+(escort()?"，本次护航无酬":""));
    }
    private boolean release(Campaign c,boolean success){
        if(fee<=0)return false;
        int pay=due();
        if(invoice!=null&&!invoice.intact(c))success=false;
        if(hired>=0){
            // A live charter's fee comes out of the cargo proceeds.
            // Any repair deduction remains with that merchant.
            success=traffic.deliver(c,hired,pay,success,freight==0);
            if(success)contracts++;
            hired=-1;
        }else{
            var buyer=c.sites.get(goal);
            success=success&&buyer.space(goods)>=amount;
            if(success){
                buyer.stock[goods]+=amount;
                c.sites.get(start).cash+=cargoValue();
                buyer.cash+=fee-pay;c.gold+=pay;escorted++;
                traffic.received(c,goal,goods,amount);
            }else{
                buyer.cash+=fee+cargoValue();
                if(freight>0)traffic.returnStock(c,start,goods,amount);
            }
        }
        goods=-1;fee=amount=freight=berth=0;graded=false;invoice=null;
        return success;
    }
    public double pace(Campaign c){
        if(!sailing()||waiting(c)||waitingForRoom()||onWatch(c))return 0;
        int i=Math.max(0,next());
        return pace(c,i,lane[i]%W-c.x,lane[i]/W-c.y);
    }
    private double pace(Campaign c,int i,double dx,double dy){
        if(!water(i))return Math.max(2,c.speedBase())*Terrain.speed(Terrain.at(c.seed,lane[i]%W,lane[i]/W));
        double following=Math.cos(Math.atan2(dx,-dy)-wind(c)*Math.PI/4);
        return (level==1?17.8:15.1)*(fleet.belt()?.92:1)*(tow!=null?.72:1)*(limping?.54:1)*(1+following*(.14+.062*strength(c)));
    }
    /** A patrol commits to a visible hull and its current sortie. There is
     * no automatic victory, spawned ambush, or credit for another target.
     * Arriving early holds the interception point only until this particular
     * raider has passed; arriving late is a real miss. */
    private boolean seek(Campaign c){
        if(!pursuing()||cursor<=first||cursor>=last||!sighted(c))return false;
        int x=lane[cursor]%W,y=lane[cursor]/W;
        if(c.x!=x||c.y!=y)return false;
        var contact=traffic.at(c,quarry);
        if(NavalTraffic.distance(contact,x,y)<=3.8&&NavalChart.clear(Terrain.atlas(c.seed),x,y)){
            pirate=quarry;danger=true;meet=cursor;
            if(!c.mission.begin(c,NAVAL,mode,goal)){
                pirate=-1;turnBack(c,false);
            }
            return true;
        }
        return waiting(c);
    }
    /** The decision is offered after world AI and day-end accounts, before
     * moving another square. A route, guard or dry approach cannot mint an
     * extra raid. Declining leaves the actual merchant to its original roll. */
    boolean beckon(Campaign c,int merchant,int raider){
        if(!listening()||mode!=PASSAGE||tow!=null||back||met||!afloat()||cursor<=first||cursor>=last||
            c.count()<1||!c.mission.blocked(c).isEmpty())return false;
        approach=NavalChart.relief(c,lane[cursor],traffic.at(c,merchant),traffic.at(c,raider));
        if(approach==null)return false;
        int prior=meet;
        meet=cursor;beacon=merchant+2;pirate=raider;danger=true;
        if(c.mission.begin(c,NAVAL,mode,goal)){lookout=0;return true;}
        meet=prior;beacon=1;pirate=-1;danger=false;approach=null;
        return false;
    }
    public void advance(Campaign c){
        if(!sailing()||c.encounter>=0||c.mission.active())return;
        // Time, wages and the world AI have already run in Campaign.walkClock().
        if(!back&&invoice!=null&&!invoice.intact(c)){
            turnBack(c,false);
            record(c,"港口易主，订单撤销。返航退回货款及船货");
        }else if(!back&&(shut(c,goal)||blockaded(c,goal)||c.mission.convalescent(c)&&(threatened()||hired>=0)||
            escort()&&(!NavalOrders.open(c,start,goal)||shut(c,start))||
            tow!=null&&mode==PASSAGE&&!canTow(c,start,goal))){
            if(tradeAtSea!=null&&(shut(c,goal)||blockaded(c,goal)))tradeAtSea=tradeAtSea.refused();
            turnBack(c,false);
        }
        if(traffic.notifyCaptain(c)||seek(c))return;
        if(onWatch(c)){lookout++;return;}
        int to=next();
        if(to<0&&cursor==0){
            // A turn order can arrive during the very first partial road step.
            to=0;
        }
        int x=lane[to]%W,y=lane[to]/W;
        double dx=x-c.x,dy=y-c.y,dist=Math.hypot(dx,dy);
        double time=1;
        while(time>1e-7){
            double rate=pace(c,to,dx,dy);
            double span=rate/Campaign.PER_HOUR*time;
            if(dist>span){
                c.x+=dx*span/dist;c.y+=dy*span/dist;break;
            }
            // Stop on the last approach to the buyer. Nothing has been
            // unloaded and neither party has yet received the held silver.
            // A real charter still follows its original all-or-refund rule.
            if(!back&&to==lane.length-1&&hired<0&&escort()&&met&&c.sites.get(goal).space(goods)<amount){
                if(berth==0||berth==3*Campaign.PER_HOUR){
                    c.paused=true;
                    if(berth==0)calls.owner(c,"对岸仓满");
                    record(c,"对岸仓位不足，可等 3 小时或原路返港");
                    berth=1;
                }else berth++;
                return;
            }
            c.x=x;c.y=y;cursor=to;
            if(seek(c))return;
            // A paid crossing stays protected. For a merchant, an actual
            // moving patrol can intercept even outside a known ambush point.
            if(!back&&!met&&(hired>=0||mode>=TRADE&&load>0)&&cursor>first&&cursor<last&&!c.mission.convalescent(c)){
                int reaver=traffic.contact(c,x,y,3.8);
                if(reaver>=0&&NavalChart.clear(Terrain.atlas(c.seed),x,y)){
                    pirate=reaver;danger=true;meet=cursor;
                }
            }
            if(cursor==meet&&threatened()){
                if(c.mission.begin(c,NAVAL,mode,goal))return;
                pirate=-1;
                turnBack(c,false);return;
            }
            if(cursor==0&&back||cursor==lane.length-1&&!back){dock(c);return;}
            time-=dist*Campaign.PER_HOUR/rate;
            to=next();x=lane[to]%W;y=lane[to]/W;dx=x-c.x;dy=y-c.y;dist=Math.hypot(dx,dy);
        }
    }
    private void dock(Campaign c){
        int site=destination(),reward=0;
        boolean safe=!shut(c,site)&&!blockaded(c,site),sale=!back&&mode>=TRADE&&mode<PATROL&&safe,delivered=escort()&&!back&&safe&&(met||hired>=0)&&freight>0;
        boolean due=escort();
        int original=fee,source=start,item=goods;
        int supplied=traffic.landed(),risk=traffic.danger(site);
        if(delivered)reward=due();
        delivered=release(c,delivered);
        int received=delivered?reward:0;
        if(due)calls.handed(c,delivered,back,reward==original);
        String arrival=(back?"返抵":"抵达")+c.sites.get(site).name;
        String status="，船体耐久 "+hull+"/"+maxHull();
        if(due)status+=delivered?"，护航实收 "+reward+" 银"+(reward<original?"（已扣修船费 "+(original-reward)+" 银）":""):"，护航未交付";
        if(delivered&&traffic.landed()>supplied)status+="，市库转售军粮 "+(traffic.landed()-supplied)+" 份";
        if(delivered&&traffic.danger(site)<risk)status+="，遭劫记点从 "+risk+" 降至 "+traffic.danger(site);
        if(due&&!delivered&&traffic.bonded(source,item)>0)status+="，原港待入库 "+traffic.bonded(source,item)+" 份";
        if(pursuing())status+="，巡缉未截获海寇";
        int before=load;
        if(tradeAtSea!=null){
            lastTrade=tradeAtSea.land(c,back,!safe,load);
            settling=load>0;
        }
        lane=new int[0];first=meet=last=cursor=mode=beacon=lookout=0;
        start=goal=pirate=quarry=-1;departed=0;moored=site;met=back=limping=danger=false;serial++;
        c.landAtPort();
        if(sale&&load>0){
            Offer q=offer(c,SELL);
            if(q.enabled()){
                sell(c,q);disposed(q.quantity,q.income);reduce(q.quantity);received+=q.income;
                status+="，售出 "+q.quantity+" 份，共 "+q.income+" 银";
            }
        }
        if(before>0&&load>0)status+="，余货 "+load+" 份在船";
        if(tradeAtSea!=null){
            if(tradeAtSea.closed())status+="，目的港封闭";
            if(lastTrade.lost()>0)status+="，损失船货 "+lastTrade.lost()+" 份";
            if(lastTrade.priced()){
                int delta=lastTrade.net();
                status+="，进货支出 "+lastTrade.cost()+" 银";
                if(lastTrade.sold()>0||lastTrade.stock()==0)status+="，仅货价差 "+(delta>0?"+":"")+delta+" 银";
            }
            tradeAtSea=null;
        }
        if(salvage.prize()!=null)status+="，失货待处置";
        if(tow!=null)status+="，俘船待处置";
        if(!safe)status+="，港务暂闭";
        if(voyage!=null){
            voyage.close(site,received,c.gold);
            arrival+="，"+voyage.summary();
        }
        record(c,arrival+status);
        calls.land(c);
    }
    /** The disposable encounter is always the final party. This extra check
     * prevents a replayed field result from targeting a later voyage. */
    boolean ready(int branch,int where){
        return threatened()&&cursor==meet&&branch==mode&&where==goal;
    }
    boolean engaged(Campaign c){
        return c.mission.type==NAVAL&&ready(c.mission.action,c.mission.site)&&
            c.mission.chapter==null&&c.mission.contact==null;
    }
    void witness(Campaign c,NavalDuel duel,int ticket){
        if(!engaged(c)||c.mission.serial!=ticket)return;
        witnessTicket=ticket;witness=null;distant=duel.clear();foeCondition=duel.foe.hp();takenAboard=duel.saved();
        targetedFlagship=duel.targetedFlagship();hitFlagship=duel.hitFlagship();
        timedOut=duel.phase()==NavalDuel.Phase.LOST&&duel.left()==0&&duel.own.hp()>0;
        if(tow!=null||pirate<NavalTraffic.TRADERS||duel.phase()!=NavalDuel.Phase.WON||
            !duel.boarded()||duel.own.hp()<=0||duel.foe.hp()<=0||duel.raiderHeavy()!=heavyRaider(pirate))return;
        witness=new NavalPrize(pirate,duel.foe.hp(),trips,c.time);
    }
    /** A negotiated passage does not draw a conclusion about the crew, the
     * contract or the visible raider. Arrival is still settled by dock(). */
    void pass(Campaign c,int silver,int choice){
        if(voyage!=null)voyage.passage(silver);
        met=true;pirate=-1;serial++;witness=null;distant=false;
        record(c,choice==1?"海寇放行，付过路费 "+silver+" 银，继续航程":
            choice==2?"海寇掉头离开，继续航程":"海寇放行，继续航程");
    }
    void fought(Campaign c,int outcome,int remaining,boolean boarded,int merchant,int lost,int foes,int aboard,int dead,int survivors,int[] opponents){
        if(!engaged(c))return;
        boolean played=merchant>=0;
        int diversion=played?reliefHours(c):0;
        approach=null;
        if(responding()&&!played){
            traffic.distress(c,trader(),pirate,false,false);
            met=true;beacon=0;pirate=-1;danger=false;serial++;
            c.paused=false;
            record(c,"已绕开，继续直航。"+traffic.notice());
            return;
        }
        boolean evaded=!played&&outcome==WITHDRAW;
        int startingHull=hull,startingLoad=load;
        boolean clean=false,recovered=false;
        if(evaded)calls.evaded(c);
        boolean won=played&&outcome==SUCCESS&&remaining>0;
        if(played)hull=Math.max(0,Math.min(hull,remaining));
        if(escort()&&played)freight=Math.max(0,Math.min(freight,merchant));
        serial++;met=true;
        // Identity is the original visible fleet slot. Hull type, whether a
        // prize can be towed, and anonymous escort encounters are irrelevant.
        boolean rescued=won&&boarded&&heavyRaider(pirate)&&c.relations.oar.rescued(c);
        if(won)wins++;
        String honours=played?calls.battle(c,won,boarded,foes,aboard,dead,rescued):"";
        String result;
        var lostLot=salvage.taken(pirate);
        if(won){
            recovered=salvage.board(pirate,boarded);
            int cleared=traffic.cleared();
            var mark=pirate>=NavalTraffic.TRADERS?traffic.at(c,pirate):null;
            int purse=traffic.purse(pirate),loot=traffic.remove(c,pirate);
            int prize=(boarded?21:8)+loot;
            if(boarded&&tow==null&&witness!=null&&witnessTicket==c.mission.serial&&witness.raider()==pirate&&
                witness.voyage()==trips&&traffic.cleared()>cleared)tow=witness;
            c.gold+=prize;
            if(voyage!=null)voyage.capture(prize);
            c.morale=Math.min(100,c.morale+2);
            result=(boarded?"接舷取胜":"击退海寇")+"，缴获 "+prize+" 银";
            if(purse>0&&loot>=purse)result+="，含追回过路费 "+purse+" 银";
            if(mark!=null&&traffic.cleared()>cleared)result+="，"+c.sites.get(mark.to()).name+"清剿余效 4 天";
            if(tow!=null)result+="，拖回"+tow.label()+"，耐久 "+tow.hp()+"/"+tow.maximum();
            if(recovered)result+="，追回 "+salvage.prize().label(c);
            else if(lostLot!=null)result+=boarded?
                "，甲板已满，"+lostLot.goods()+" 落水，保留原失货":"，失货随敌船沉没 "+lostLot.goods();
        }else{
            if(played){
                defeats++;
                if(pirate>=NavalTraffic.TRADERS)traffic.hurt(c,pirate,
                    witnessTicket==c.mission.serial?foeCondition:traffic.hull(pirate),foes,opponents);
            }
            clean=played&&outcome==WITHDRAW&&distant&&witnessTicket==c.mission.serial&&
                !boarded&&hull>0&&(!escort()||freight>0);
            result=evaded?"没有交战，已掉头":clean?(load>0?"甩开追兵，保住船货":"甩开追兵，有序撤回"):
                outcome==WITHDRAW?"脱离海战":outcome==INJURY?"负伤撤退":
                played&&timedOut&&witnessTicket==c.mission.serial?"海战超时，撤退":"海战失利";
            if(lostLot!=null&&salvage.taken(pirate)==null)result+="，未能接收敌船，"+lostLot.goods()+" 落水";
            if(played&&hull==0&&salvage.prize()!=null){
                result+="，失货沉没 "+salvage.prize().goods();salvage.sink();
            }
            if(played&&!clean&&load>0){
                int lostCargo=hull==0?load:(load+2)/3;
                reduce(lostCargo);result+="，损货 "+lostCargo+" 份";
            }
            if(played&&!clean)c.morale=Math.max(0,c.morale-3);
            if(escort()&&freight>0)result+="，返航无酬";
        }
        if(responding()){
            traffic.distress(c,trader(),pirate,won,merchant<=0);
            if(won&&merchant>0&&traffic.origin(trader())>=0)calls.owner(c,"驰援");
            result+=merchant<=0?"，商船沉没":traffic.origin(trader())>=0?"，商船脱险续航":"，商船遭劫";
            if(diversion>0)result+="，绕航 "+diversion+" 小时";
            beacon=0;danger=false;
        }
        if(played){
            boolean verified=witnessTicket==c.mission.serial;
            calls.remember(c,aboard,outcome,boarded,startingHull-hull,clean,verified&&timedOut,verified,
                targetedFlagship,hitFlagship,recovered?salvage.prize():null,startingLoad-load,dead);
        }
        pirate=-1;witness=null;distant=timedOut=targetedFlagship=hitFlagship=false;
        if(escort()&&freight==0){
            calls.owner(c,"商船沉没");
            release(c,false);result+="，商船沉没，护航无酬";
        }
        if(!won)turnBack(c,hull<maxHull()/3);
        if(planks()>0){
            calls.owner(c,"商船受损");
            result+="，商船受损，可补修。酬金由 "+fee+" 银降至 "+due()+" 银";
        }
        if(played&&hull==0&&witnessTicket==c.mission.serial&&takenAboard>0)result+="，僚舰接救 "+takenAboard+" 人";
        takenAboard=0;
        if(survivors>0)result+=(won?"，捞起 ":"，落水收治 ")+survivors+" 人";
        record(c,result+honours+(played?"，减员 "+lost+" 人":"")+(evaded?"。":"，")+"旗舰耐久 "+hull+"/"+maxHull()+"。空格"+(back?"返港":"续航"));
    }
    public boolean valid(Campaign c){
        if(lane==null||voyage!=null&&!voyage.valid(trips,start,goal,mode,sailing(),sailing()?tradeAtSea:lastTrade))return false;
        if(basis<0||basis>34L*load||basis>0&&basis<load)return false;
        if(lastTrade!=null&&(lastTrade.day()==0||!lastTrade.valid(c,trips)))return false;
        if(settling&&(sailing()||lastTrade==null||lastTrade.trip()!=trips||lastTrade.port()!=moored||
            lastTrade.stock()!=load||load==0||lastTrade.item()!=good||basis!=0))return false;
        if(tradeAtSea!=null&&(!sailing()||basis!=0||!(mode==CARRY||mode>=TRADE&&mode<PATROL)||
            !tradeAtSea.valid(c,trips)||tradeAtSea.day()!=0||tradeAtSea.trip()!=trips||
            tradeAtSea.from()!=start||tradeAtSea.to()!=goal||tradeAtSea.sent()>capacity()||tradeAtSea.sent()<load||
            !back&&(tradeAtSea.sent()!=load||tradeAtSea.closed())||load>0&&tradeAtSea.item()!=good||
            mode!=CARRY&&(!tradeAtSea.priced()||mode!=TRADE+tradeAtSea.item())))return false;
        if(mode==PATROL?(!sailing()||quarry<NavalTraffic.TRADERS||quarry>=NavalTraffic.SHIPS||load!=0||
            departed< -4096||departed>c.time||pirate>=0&&pirate!=quarry):quarry!=-1||departed!=0)return false;
        if(fleet==null||!fleet.valid()||traffic==null||!traffic.valid(c)||
            salvage==null||!salvage.valid(c,traffic.raids(),wins)||level==0&&(fleet.watch()!=0||fleet.count()>0||fleet.bow()||fleet.belt())||
            pirate!=-1&&(pirate<NavalTraffic.TRADERS||pirate>=NavalTraffic.SHIPS||mode<TRADE&&hired<0&&!responding()||!engaged(c)))return false;
        if(hired< -1||contracts<0||(long)contracts+escorted>trips||
            hired>=0&&(!escort()||!traffic.convoy(hired,start,goal,goods,amount,fee)))return false;
        if(level<0||level>2||looseRig&&level!=1||serial<0||trips<0||wins<0||defeats<0||escorted<0||calls==null||!calls.valid(c,escorted)||
            (level==0?moored!=-1:!port(moored))||hull<0||hull>maxHull()||load<0||load>capacity()||
            (load==0?good!=-1:good<0||good>=Campaign.GOODS.length)||lane==null||lane.length>2048||
            receipt==null||receipt.length()>192||fee<0||fee>160)return false;
        if(tow!=null&&(!tow.valid(c)||sailing()&&(mode==PASSAGE&&!met?tow.voyage()>=trips:
            !met||tow.voyage()!=trips||mode==PATROL&&tow.raider()!=quarry)))return false;
        if(graded&&!escort()||berth<0||berth>3*Campaign.PER_HOUR||
            berth>0&&(!escort()||hired>=0||back||!met||cursor!=lane.length-2))return false;
        if(fee==0?(freight!=0||goods!=-1||amount!=0):(!escort()||goods<0||goods>=Campaign.GOODS.length||
                freight<1||freight>NavalDuel.FREIGHT||amount<1||amount>capacity()||hired<0&&load!=0))return false;
        if(released==null||released.length!=PORTS.length)return false;
        int signed=0;
        for(int issued:released){
            if(issued<0||issued>c.day()||invoice!=null&&issued>invoice.day())return false;
            if(issued>0)signed++;
        }
        if(signed>trips)return false;
        if(invoice!=null){
            // Every newly issued contract grades freight damage. A legacy
            // order cannot coexist with a later scheduled departure.
            if(!graded||!escort()||!invoice.valid(c,start,goal,goods,amount,fee,hired,released))return false;
        }else if(escort()&&signed>0)return false;
        if(lookout<0||lookout>Campaign.PER_HOUR||lookout>0&&!listening())return false;
        if(beacon<0||beacon>NavalTraffic.TRADERS+1||beacon!=0&&
            (!sailing()||back||met||mode!=PASSAGE||tow!=null||danger!=responding()))return false;
        if(!sailing())return start==-1&&goal==-1&&fee==0&&c.mission.type!=NAVAL&&!danger&&!back&&!met&&!limping;
        if(!port(start)||!port(goal)||start==goal||moored!=start||c.here!=-1||c.career.attached>=0||
            c.domain.underArms()||!c.path.isEmpty()||mode<0||mode>CARRY||mode==CARRY&&load==0&&!back||
            cursor<0||cursor>=lane.length||!back&&cursor==lane.length-1||first<1||meet<=first||last<=meet||last>=lane.length-1||
            lane[0]!=id(start)||lane[lane.length-1]!=id(goal)||c.encounter>=0&&!engaged(c)||
            c.mission.active()&&!engaged(c)||threatened()&&cursor>meet||met&&!back&&cursor<meet||
            mode==CONVOY&&!met&&fee==0||mode==PASSAGE&&danger&&!responding())return false;
        if(responding()&&(!engaged(c)||!traffic.alarm(c,trader(),pirate)||approach(c)==null))return false;
        var atlas=Terrain.atlas(c.seed);
        for(int i=0;i<lane.length;i++){
            int x=lane[i]%W,y=lane[i]/W;
            if(!Terrain.valid(x,y)||water(i)!=(atlas.kind(x,y)==Terrain.WATER))return false;
            if(i>0&&(Math.abs(x-lane[i-1]%W)>1||Math.abs(y-lane[i-1]/W)>1))return false;
        }
        return (mode==PASSAGE&&(responding()||met)||NavalChart.clear(atlas,lane[meet]%W,lane[meet]/W))&&
            Math.abs(c.x-lane[cursor]%W)<=1.0001&&Math.abs(c.y-lane[cursor]/W)<=1.0001;
    }
    private static int id(int site){return Realm.PLACES[site].x()+W*Realm.PLACES[site].y();}
}
