package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import static java.lang.Math.*;

/**
 * Private shops, working capital and a chartered carrier. A displayed offer is
 * also the server quote. Requests select an operation, never a price, amount,
 * troop, route, recipe or production date.
 */
public final class Enterprise {
    public static final int BAKER=0, ARMOURER=1, RIGGER=2, LIMIT=3;
    public static final int OPEN=10, DEPOSIT=20, DRAW=30, REST=40, CLOSE=50, KEEP=60, TAKE=70, REPAIR=80;
    public static final int ISSUE=100, COLLECT=201, UNPACK=202, RESALE=203, ESCORT=204, ABANDON=205, HIRE=1000;
    public static final int SUPPLY=206,WORKSHOP=207,RETURN=300,CANCEL_RETURN=306;
    public static final int FLOAT=40, REPAIR_POINTS=54, CREDIT=24, LOAD=16;
    private static final int LOT=4000;
    public static final String[] NAME={"面包炉","甲作坊","船材坊"};
    public static final String[] PRODUCT={"面包","军料","船材"};
    private static final int[] KEY={64,82,90}, CAPITAL={30,48,40}, FEE={2,3,2}, MADE={8,2,2};
    private static final int[][] BILL={{0,4,1,0,0,0},{0,0,0,1,1,1},{0,0,3,0,0,1}};
    private static final int TILL=100000;
    private Shop[] shops=new Shop[LIMIT];
    private int serial,lastDay;
    private OverlandContract freight;
    private TradeReceipt.Road latest;
    private String receipt="";
    private int voyages,arrivals;
    private long margins;

    public static final class Shop {
        private int site,kind,funds,stock,opening,runs;
        private boolean resting,hold;
        private int paid,sold;
        // Null for a newly purchased shop and for ledgers written before daily results existed.
        private Workshop last;
        private int lastCost,lastGross,lastItem,lastAccepted,moved,idle;
        public Workshop last(){return last;}
        public int moved(){return moved;}
        public int idle(){return idle;}
        public int lastCost(){return lastCost;}
        public int lastGross(){return lastGross;}
        public int lastAccepted(){return lastAccepted;}
        private void settle(Workshop result,Terms t){
            last=result;lastCost=t.cost;lastGross=t.gross;lastItem=t.material;lastAccepted=t.accepted;
            idle=result.running()||result==Workshop.REST||result==Workshop.CLOSED||result==Workshop.SATED?0:idle+1;
        }
        private boolean recorded(int day){
            if(last==null)return moved==0&&idle==0&&lastCost==0&&lastGross==0&&lastItem==0&&lastAccepted==0;
            if(day<=opening||idle<0||idle>day-opening||lastCost<0||lastCost>512||lastGross<0||lastGross>512||
                lastAccepted<0||lastAccepted>MADE[kind]||moved<0||moved>limit()+MADE[kind]||(sold==0)!=(moved==0))return false;
            if(last==Workshop.MISSING){
                if(lastItem<0||lastItem>=BILL[kind].length||BILL[kind][lastItem]==0)return false;
            }else if(lastItem!=-1&&last!=Workshop.REST&&last!=Workshop.SATED)return false;
            if(lastItem< -1||lastItem>=BILL[kind].length)return false;
            if(last.running())return idle==0&&paid>0&&lastCost==paid&&runs>0;
            if(paid!=0)return false;
            if(last==Workshop.SATED)return moved>0&&idle==0;
            if(last==Workshop.REST||last==Workshop.CLOSED)return idle==0&&moved==0;
            return idle>0;
        }
        public String today(){
            if(last==null)return "今日没有记录";
            if(last==Workshop.SATED)return "今日卖出旧货 "+moved+" 份，收入 "+sold+" 银，没有开工";
            if(last.running())return "今日开工，支出 "+paid+" 银，卖出 "+moved+" 份，收入 "+sold+" 银";
            if(last==Workshop.REST)return "今日歇业，未进货或售货";
            if(last==Workshop.NO_MARGIN||last==Workshop.EVEN)
                return "今日停工，成本 "+lastCost+" 银，估收 "+lastGross+" 银";
            return "今日停工，"+last.describe(lastItem,lastAccepted);
        }
        private long revenue,outlay;
        Shop(){}
        public int site(){return site;}
        public int kind(){return kind;}
        public int funds(){return funds;}
        public int stock(){return stock;}
        public boolean resting(){return resting;}
        public boolean hold(){return hold;}
        public int runs(){return runs;}
        public int opening(){return opening;}
        public int paid(){return paid;}
        public int sold(){return sold;}
        public long margin(){return revenue-outlay-KEY[kind];}
        public int limit(){return kind==BAKER?64:12;}
    }
    public record Offer(int code,int stamp,int cost,int gross,int amount,int fee,String block){
        public boolean enabled(){return block.isEmpty();}
        public int profit(){return gross-cost;}
        public int item(){return code>=LOT?(code-LOT)/LOAD%10:(code-HIRE)%10;}
        public int market(){return code>=LOT?(code-LOT)/LOAD/10:(code-HIRE)/10;}
    }
    /** Production, the ledger and local workers share reasons, never Chinese display text. */
    public enum Workshop {
        REST("已歇业"), CLOSED("战事封市"), INLAND("需在港口"), MISSING("缺"), NO_CUSTOMERS("暂无买家"),
        CLEARING("先卖存货"), FULL("库满"), SHORT("本钱不足"), NO_MARGIN("卖价低于成本"), TILL_FULL("账房已满"),
        EVEN("收支相抵"), FEW("买家只收一部分"), NO_COIN("买家现银不足"), SATED("旧货已够供应买家"),
        SELL("可以开工，做完出售"), KEEP("可以开工，留货");
        final String title;
        Workshop(String title){this.title=title;}
        public boolean running(){return this==SELL||this==KEEP;}
        String describe(int item,int accepted){
            if(this==MISSING)return title+Campaign.GOODS[item];
            return this==FEW?"只收 "+accepted+" 份，不够本":title;
        }
    }
    public record Terms(int cost,int gross,Workshop issue,int material,int accepted,int full,int room){
        Terms(Workshop reason,int good){this(0,0,reason,good,0,0,0);}
        public String cause(){return issue==null?"":issue.describe(material,accepted);}
        public String estimate(int kind,int daily){
            if(issue!=null)return cause();
            if(daily<=0)return "当地眼下没有买家，做好只能留用";
            int profit=gross-cost;
            if(profit==0)return "按现价每批不赚不赔，收不回铺价";
            if(profit<0)return accepted==0?"买家现银不足，出售会停工":"按现价每批亏 "+(-profit)+" 银，出售会停工";
            int sales=min(accepted,min(MADE[kind],daily))*profit;
            int days=(KEY[kind]*MADE[kind]+sales-1)/sales;
            return "按现价每批赚 "+profit+" 银，约 "+days+" 天收回铺价";
        }
    }
    public record ShopState(Workshop reason,Terms quote){
        public String title(){return reason.describe(quote.material,quote.accepted);}
        public String outlook(){
            if(reason==Workshop.REST)return "工坊已歇业";
            if(reason==Workshop.CLEARING)return "明早先卖存货，再看是否开工";
            if(reason.running())return "照眼下行情，明早开工"+(reason==Workshop.SELL?"出售":"留货");
            return "照眼下行情，明早停工，"+title();
        }
    }
    public Shop shop(int slot){return slot<0||slot>=LIMIT?null:shops[slot];}
    public int find(int site){for(int i=0;i<LIMIT;i++)if(shops[i]!=null&&shops[i].site==site)return i;return -1;}
    private int empty(){for(int i=0;i<LIMIT;i++)if(shops[i]==null)return i;return -1;}
    public int count(){int n=0;for(Shop s:shops)if(s!=null)n++;return n;}
    public OverlandContract freight(){return freight;}
    /** Only a returned cart that can still be settled. In transit, already
     * collected or empty carts must not trigger the merchant's offer twice. */
    public OverlandContract arrived(){return freight!=null&&!freight.moving()?freight:null;}
    public TradeReceipt.Road latest(){return latest;}
    public int runs(){return voyages;}
    public int returns(){return arrivals;}
    public long margins(){return margins;}
    public String receipt(){return receipt;}
    /** Only an explicitly escorted leg, on exactly the same road, can
     * substitute the slower speed for an ordinary map movement step. */
    Campaign.Position march(Campaign c){return freight==null?null:freight.march(c);}
    public boolean accompanying(Campaign c){return freight!=null&&freight.guided(c);}
    public double pace(Campaign c){return accompanying(c)?freight.pace(c):c.marchSpeed();}
    public static int hire(int market,int item){return HIRE+market*10+item;}
    /** One explicit merchandise lot. Normal hire() keeps its price-optimal quantity. */
    public static int hire(int market,int item,int count){
        if(market<0||market>=Realm.PLACES.length||item<0||item>=Campaign.GOODS.length||count<1||count>LOAD)return -1;
        return LOT+(market*10+item)*LOAD+count-1;
    }
    public static int issue(int slot,int arm){return ISSUE+slot*10+arm;}
    public static int key(int kind){return KEY[kind];}
    public static int capital(int kind){return CAPITAL[kind];}
    public static int ingredient(int kind,int good){return BILL[kind][good];}
    public static int materialCost(Campaign.Site s,int kind,int good){
        int n=ingredient(kind,good);
        return n>s.stock[good]?-1:purchase(s,good,n);
    }
    public static String recipe(int kind){
        StringBuilder b=new StringBuilder();
        for(int i=0;i<BILL[kind].length;i++)if(BILL[kind][i]>0){
            if(!b.isEmpty())b.append('、');
            b.append(Campaign.GOODS[i]).append(BILL[kind][i]).append("份");
        }
        return b+"，工钱"+FEE[kind]+"银，可做"+MADE[kind]+"份"+PRODUCT[kind];
    }
    private static boolean place(Campaign c,int id){return id>=0&&id<c.sites.size();}
    static boolean shut(Campaign c,int id){return TradeGuide.shut(c,id);}
    private static String blocked(Campaign c){
        if(c.mission.active()||c.encounter>=0||c.domain.underArms()||c.domain.siege>=0)return "先结束当前战斗";
        if(c.naval.sailing())return "靠港后可办商行事务";
        if(c.career.attached>=0)return "请先离开随行军团";
        if(!c.paused||!c.path.isEmpty()||c.waitUntil>=0||c.tracking>=0)return "请先停止行军或等待";
        if(!place(c,c.here))return "到聚落市场办理";
        return shut(c,c.here)?"当地市场因战事关闭":"";
    }
    private static int purchase(Campaign.Site s,int item,int n){
        int due=0;
        for(int j=0;j<n;j++)due+=s.price(item,s.stock[item]-j,true);
        return due;
    }
    record Sale(int n,int value){}
    static Sale sale(Campaign.Site s,int item,int max,int purse){
        int sold=0,due=0;
        while(sold<min(max,s.space(item))){
            int coin=s.price(item,s.stock[item]+sold,false);
            if(coin+due>purse)break;
            sold++;due+=coin;
        }
        return new Sale(sold,due);
    }
    /** Local military and dockyard demand is capped per market and day.
     * Buyers consume the products. They do not conjure guards or hulls. */
    public int demand(Campaign c,int site,int kind){
        if(!place(c,site))return 0;
        var s=c.sites.get(site);
        if(kind==ARMOURER)return s.guards()==0?0:s.guards()>=14?2:1;
        if(kind==RIGGER)return !Naval.port(site)?0:s.town||c.naval.moored()==site?2:1;
        return s.space(0);
    }
    public int bid(Campaign c,int site,int kind){
        if(demand(c,site,kind)==0)return 0;
        var s=c.sites.get(site);
        if(kind==ARMOURER)return min(CREDIT-1,18+s.guards()/4);
        if(kind==RIGGER)return s.town||c.naval.moored()==site?18:17;
        return s.sell(0);
    }
    /** Preview and production read the same stock, including marginal costs.
     * Workers are paid before this batch can go on sale. */
    public Terms terms(Campaign c,int site,int kind){
        if(shut(c,site))return new Terms(Workshop.CLOSED,-1);
        if(kind==RIGGER&&!Naval.port(site))return new Terms(Workshop.INLAND,-1);
        var s=c.sites.get(site);
        int cost=FEE[kind];
        for(int i=0;i<BILL[kind].length;i++){
            int n=BILL[kind][i];
            if(n>s.stock[i])return new Terms(Workshop.MISSING,i);
            cost+=purchase(s,i,n);
        }
        int batch=MADE[kind],purse=s.cash+cost;
        if(kind==BAKER){
            Sale sale=sale(s,0,batch,purse);
            int full=0;for(int i=0;i<batch;i++)full+=s.price(0,s.stock[0]+i,false);
            return new Terms(cost,sale.value,null,-1,sale.n,full,min(batch,s.space(0)));
        }
        // A garrison can pay for the second piece tomorrow. Price the full lot,
        // bounded by its purse, and respect the daily quota when it changes hands.
        int price=bid(c,site,kind),n=price<=0?0:min(batch,purse/price);
        return new Terms(cost,n*price,null,-1,n,batch*price,batch);
    }
    private Workshop assess(Campaign c,Shop shop,Terms t,int buyers){
        if(shop.resting)return Workshop.REST;
        if(t.issue!=null)return t.issue;
        if(!shop.hold&&buyers==0)return Workshop.NO_CUSTOMERS;
        if(!shop.hold&&shop.stock>0){
            int bid=bid(c,shop.site,shop.kind);
            if(c.sites.get(shop.site).cash<bid)return Workshop.NO_COIN;
            return shop.funds+bid>TILL?Workshop.TILL_FULL:Workshop.CLEARING;
        }
        if(shop.stock+MADE[shop.kind]>shop.limit())return Workshop.FULL;
        if(!shop.hold&&t.gross<=t.cost){
            if(t.full<=t.cost)return t.full==t.cost&&t.gross==t.cost?Workshop.EVEN:Workshop.NO_MARGIN;
            if(t.accepted<t.room)return Workshop.NO_COIN;
            return Workshop.FEW;
        }
        if(shop.funds<t.cost)return Workshop.SHORT;
        if(!shop.hold&&shop.funds+t.gross-t.cost>TILL)return Workshop.TILL_FULL;
        return shop.hold?Workshop.KEEP:Workshop.SELL;
    }
    public ShopState state(Campaign c,Shop shop){
        var t=terms(c,shop.site,shop.kind);
        return new ShopState(assess(c,shop,t,demand(c,shop.site,shop.kind)),t);
    }
    public String status(Campaign c,Shop shop){
        return state(c,shop).title();
    }
    private int retail(Campaign c,Shop shop,int limit){
        if(limit<=0||shop.stock==0||shop.hold)return 0;
        var s=c.sites.get(shop.site);
        int till=min(s.cash,TILL-shop.funds);
        int n=min(shop.stock,limit),price=bid(c,shop.site,shop.kind),coin;
        if(shop.kind==BAKER){
            Sale choice=sale(s,0,n,till);
            n=choice.n;coin=choice.value;s.stock[0]+=n;
        }else{
            if(price<=0)return 0;
            n=min(n,max(0,till/price));coin=price*n;
        }
        shop.stock-=n;s.cash-=coin;shop.funds+=coin;
        shop.moved+=n;shop.sold+=coin;shop.revenue+=coin;
        return n;
    }
    public void day(Campaign c){
        if(lastDay>=c.day()||count()==0)return;
        lastDay=c.day();serial++;
        for(Shop shop:shops)if(shop!=null){
            if(shop.opening>=c.day())continue;
            shop.paid=shop.sold=shop.moved=0;
            if(shop.resting||shut(c,shop.site)){
                var stopped=shop.resting?Workshop.REST:Workshop.CLOSED;
                shop.settle(stopped,new Terms(stopped,-1));continue;
            }
            Campaign.Site s=c.sites.get(shop.site);
            int limit=demand(c,shop.site,shop.kind);
            limit-=retail(c,shop,limit);
            var t=terms(c,shop.site,shop.kind);
            // Old stock has first claim on today's buyers. Use the remaining demand and current till.
            var result=limit==0&&shop.moved>0?Workshop.SATED:assess(c,shop,t,limit);
            shop.settle(result,t);
            if(!result.running())continue;
            int[] bill=BILL[shop.kind];
            for(int i=0;i<bill.length;i++)s.stock[i]-=bill[i];
            s.cash+=t.cost;shop.funds-=t.cost;
            shop.paid=t.cost;shop.outlay+=t.cost;
            shop.runs++;shop.stock+=MADE[shop.kind];
            retail(c,shop,limit);
        }
    }
    // Tales tracks silver actually paid to the player. A carrier's purse
    // can still be spent on a return load or taken on the road; never book
    // that gross figure on arrival. Shop capital and escort fees aren't sales.
    private static void proceeds(Campaign c,int silver){
        c.gold+=silver;
        c.sales+=silver;
    }
    static void reportSale(Campaign c,int site,int item,int count,int silver){
        if(count>0&&silver>0&&site>=0&&c.here==site)c.stories.trade(c,item,count,silver,false);
    }
    static void sell(Campaign c,int site,int item,int count,int silver){
        proceeds(c,silver);
        reportSale(c,site,item,count,silver);
    }
    public void watch(Campaign c){
        if(freight==null||!freight.moving())return;
        if(freight.step(c)){
            serial++;arrivals++;
            margins+=freight.net();
            var completed=freight.receipt();
            c.professions.sold(c,completed.revenue()+completed.resale());
            receipt=freight.summary(c);
            // A crossing or quest may already own the arrival message.
            if(c.encounter<0&&!c.mission.active()&&!c.paused)c.note(receipt);
            clearIfEmpty();
        }
    }
    private void clearIfEmpty(){
        if(arrived()==null)return;
        latest=freight.receipt();
        if(freight.balance()==0&&freight.cargo()==0)freight=null;
    }
    private Offer quote(Campaign c,int code,int cash,int gross,int n,int fee,String block){
        if(block.isEmpty()&&cash>c.gold)block="需要 "+cash+" 银";
        long terms=((((((long)serial*53+c.here)*2048+code)*1021+cash)*1021+gross)*100003+n)*131+fee;
        if((code==SUPPLY||code==WORKSHOP)&&place(c,c.here))terms=terms*11+c.sites.get(c.here).faction;
        if(code>=HIRE&&n>0){
            int dest=code>=LOT?(code-LOT)/LOAD/10:(code-HIRE)/10;
            terms=(terms*13+c.sites.get(c.here).faction)*13+c.sites.get(dest).faction;
        }
        int stamp=(int)Terrain.mix(c.seed^terms^c.time);
        return new Offer(code,stamp,cash,gross,n,fee,block);
    }
    private Offer no(Campaign c,int code,String why){return quote(c,code,0,0,0,0,why);}
    private Offer plan(Campaign c,int code,String block){
        int lot=code>=LOT?(code-LOT)%LOAD+1:0,route=lot==0?code-HIRE:(code-LOT)/LOAD;
        int id=route/10,g=route%10;
        if(!place(c,id)||!place(c,c.here)||id==c.here||g<0||g>=Campaign.GOODS.length)return no(c,code,"请选择异地市场");
        if(freight!=null)return no(c,code,"先收清上一车货款");
        if(shut(c,id))return no(c,code,"目的地因战事封市");
        var from=c.sites.get(c.here);var to=c.sites.get(id);
        int fee=c.professions.hire(4+(int)ceil(hypot(to.x-from.x,to.y-from.y)/28.));
        if(lot>0){
            if(lot>from.stock[g])return no(c,code,"起运地存货不足");
            var sale=sale(to,g,lot,to.cash);
            int total=fee+purchase(from,g,lot);
            if(block.isEmpty()&&sale.n<lot)block="目的地现价只收 "+sale.n+" 份";
            return quote(c,code,total,sale.value,lot,fee,block);
        }
        int cost=fee,income=0,max=min(LOAD,min(from.stock[g],to.space(g)));
        int best=0,due=0,sell=0;
        for(int i=0;i<max;i++){
            int price=to.price(g,to.stock[g]+i,false);
            if(income+price>to.cash)break;
            income+=price;
            cost+=from.price(g,from.stock[g]-i,true);
            if(best==0||income-cost>sell-due&&cost<=c.gold){
                best=i+1;due=cost;sell=income;
            }
        }
        if(best==0)return no(c,code,"两地库存或现银不足");
        return quote(c,code,due,sell,best,fee,block);
    }
    /** Sorted on the quoted net result, never a promised sale price. */
    public List<Offer> routes(Campaign c){
        List<Offer> entries=new ArrayList<>();
        if(freight!=null||!place(c,c.here))return entries;
        String why=blocked(c);
        for(int id=0;id<c.sites.size();id++){
            if(id==c.here||shut(c,id))continue;
            for(int g=0;g<Campaign.GOODS.length;g++){
                var q=plan(c,hire(id,g),why);
                if(q.amount>0)entries.add(q);
            }
        }
        entries.sort(Comparator.comparingInt(Offer::profit).reversed().thenComparingInt(Offer::fee).thenComparingInt(Offer::code));
        return entries;
    }
    /** A per-unit ceiling and a quantity. Only the wagon can pay it,
     * after selling the outward consignment. Its driver's purse starts at zero. */
    private Offer manifest(Campaign c,int code){
        if(freight==null||!freight.waiting(c))return no(c,code,"须在车队出发前交代");
        if(code==CANCEL_RETURN)return no(c,code,freight.order()==null?"尚未托购":"");
        int g=code-RETURN;
        if(g==freight.item())return no(c,code,"请另选回程货物");
        if(shut(c,freight.market()))return no(c,code,"目的地市场已关闭");
        var s=c.sites.get(freight.market());
        var outward=sale(s,freight.item(),freight.cargo(),s.cash);
        if(outward.n()!=freight.cargo())return no(c,code,"按当前市况，去程货卖不完");
        int money=outward.value;
        int n=0,cap=0;
        while(n<LOAD&&n<s.stock[g]){
            int price=s.price(g,s.stock[g]-n,true);
            if(price>money)break;
            cap=price;money-=price;n++;
        }
        if(n==0)return no(c,code,s.stock[g]==0?"目的地暂无存货":"预计货款不足一份");
        var r=freight.order();
        return quote(c,code,0,0,n,cap,r!=null&&r.item()==g&&r.limit()==n&&r.ceiling()==cap?"已托购此项":"");
    }
    public int estimateBack(Campaign c,Offer q){
        if(freight==null||q.code<RETURN||q.code>=CANCEL_RETURN||q.amount<=0)return 0;
        var a=c.sites.get(freight.home());var b=c.sites.get(freight.market());
        int g=q.code-RETURN;
        return sale(a,g,q.amount,a.cash).value-purchase(b,g,q.amount);
    }
    private static int role(int code){return (code-ISSUE)%10;}
    private static int slot(int code){return code>=ISSUE&&code<ISSUE+LIMIT*10?(code-ISSUE)/10:code%10;}
    public Offer offer(Campaign c,int code){
        String why=blocked(c);
        if(code>=HIRE&&code<HIRE+c.sites.size()*10||code>=LOT&&code<LOT+c.sites.size()*10*LOAD)return plan(c,code,why);
        if(code>=OPEN&&code<OPEN+LIMIT){
            int k=code-OPEN;
            if(why.isEmpty()){
                if(k==RIGGER&&!Naval.port(c.here))why="仅限港口";
                else if(find(c.here)>=0)why="本地已有工坊";
                else if(empty()<0)why="已有三处工坊";
            }
            return quote(c,code,KEY[k]+CAPITAL[k],0,0,KEY[k],why);
        }
        if(!why.isEmpty())return no(c,code,why);
        if(code>=RETURN&&code<=CANCEL_RETURN)return manifest(c,code);
        if(code==SUPPLY||code==WORKSHOP){
            var orders=c.domain.siegeTrain.supply;
            boolean goods=code==WORKSHOP;
            int sale=orders.price(c,c.here,goods);
            return quote(c,code,0,sale,goods?FortSupply.PARTS:FortSupply.METAL,0,orders.lock(c,c.here,goods));
        }
        if(code==ESCORT){
            if(freight==null||!freight.moving())return no(c,code,"暂无待发车队");
            return quote(c,code,0,0,freight.back()?freight.home():freight.market(),0,freight.mayJoin(c));
        }
        if(code==ABANDON){
            if(freight==null||freight.moving()||freight.cargo()==0)return no(c,code,"没有待处理余货");
            return quote(c,code,0,0,freight.cargo(),0,"");
        }
        if(code==COLLECT||code==UNPACK||code==RESALE){
            if(freight==null||freight.moving())return no(c,code,"等待车队返回");
            if(code==COLLECT)return quote(c,code,0,freight.balance(),0,0,freight.balance()>0?"":"暂无货款");
            if(freight.cargo()==0)return no(c,code,"暂无余货");
            if(code==UNPACK){
                if(c.here!=freight.home())return no(c,code,"到起运地取货");
                int n=min(freight.cargo(),max(0,c.capacity()-c.load()));
                return quote(c,code,0,0,n,0,n>0?"":"行囊已满");
            }
            if(shut(c,freight.home()))return no(c,code,"起运地封市");
            var s=c.sites.get(freight.home());
            Sale sale=sale(s,freight.item(),freight.cargo(),s.cash);
            return quote(c,code,0,sale.value,sale.n,0,sale.n>0?"":"起运地库满或现银不足");
        }
        int slot=slot(code);
        Shop s=shop(slot);
        if(s==null)return no(c,code,"此处没有工坊");
        boolean closed=shut(c,s.site);
        if(code==CLOSE+slot)return quote(c,code,0,closed?0:s.funds,s.stock,0,"");
        if(closed)return no(c,code,"工坊所在地封市");
        if(code==DEPOSIT+slot)return quote(c,code,FLOAT,0,0,0,s.funds<=TILL-FLOAT?"":"账房已满");
        if(code==DRAW+slot){
            int take=s.resting?s.funds:max(0,s.funds-CAPITAL[s.kind]);
            return quote(c,code,0,take,0,0,take==0?"暂无盈余，歇业后可取出本金":"");
        }
        if(code==REST+slot)return quote(c,code,0,0,s.resting?1:0,0,"");
        if(code==KEEP+slot)return quote(c,code,0,0,s.hold?1:0,0,"");
        if(c.here!=s.site)return no(c,code,"请到工坊所在地取用");
        if(code==TAKE+slot&&s.kind==BAKER){
            int n=min(s.stock,max(0,c.capacity()-c.load()));
            return quote(c,code,0,0,n,0,n>0?"":s.stock==0?"无库存，切换留货后可取":"行囊已满");
        }
        if(code==REPAIR+slot&&s.kind==RIGGER){
            int missing=c.naval.maxHull()-c.naval.hp()+c.naval.fleet.missing();
            int n=min(REPAIR_POINTS,missing);
            return quote(c,code,0,0,n,0,s.stock<=0?"暂无船材":c.naval.moored()!=s.site?"船未停本港":n==0?"船体完好":"");
        }
        int arm=role(code);
        if(code>=ISSUE&&code<ISSUE+LIMIT*10&&arm>=0&&arm<4&&s.kind==ARMOURER){
            int pieces=min(s.stock,Company.COST[arm]/2/CREDIT);
            int credit=pieces*CREDIT;
            String gate=c.company.owns(arm)?"已有此项契约":pieces==0?"暂无军料":c.company.issueBlock(c,arm,credit);
            return quote(c,code,Company.COST[arm]-credit,0,pieces,credit,gate);
        }
        return no(c,code,"无此商行操作");
    }
    private void record(Campaign c,String text){
        receipt=text;c.note(text);
    }
    public boolean command(Campaign c,String op,int code,int stamp){
        if(!"enterprise".equals(op))return false;
        Offer q=offer(c,code);
        if(!q.enabled()){c.message=q.block;return true;}
        if(stamp!=q.stamp){c.message="商行账目有变，请核对后再办";return true;}
        Campaign.Site local=c.sites.get(c.here);
        if(code>=HIRE){
            var run=OverlandContract.start(c,q);
            if(run==null){c.message="暂无可通行陆路";return true;}
            freight=run;serial++;voyages++;
            c.gold-=q.cost;local.cash+=q.cost;local.stock[q.item()]-=q.amount;
            record(c,"运 "+q.amount+" 份"+Campaign.GOODS[q.item()]+"到"+c.sites.get(q.market()).name+"，共付 "+q.cost+" 银");
            return true;
        }
        if(code==ESCORT){
            if(freight.join(c)){serial++;record(c,"随车押运，前往"+c.sites.get(q.amount).name);}
            return true;
        }
        serial++;
        if(code>=RETURN&&code<=CANCEL_RETURN){
            int g=code==CANCEL_RETURN?-1:code-RETURN;
            freight.commission(g,q.amount,q.fee);
            record(c,g<0?"已取消返程托购":"返程代买"+Campaign.GOODS[g]+"，最多 "+q.amount+" 份，每份不超过 "+q.fee+" 银");
            return true;
        }
        if(code>=OPEN&&code<OPEN+LIMIT){
            Shop s=new Shop();
            s.site=c.here;s.kind=code-OPEN;s.opening=c.day();s.funds=CAPITAL[s.kind];
            s.hold=s.kind!=BAKER;
            shops[empty()]=s;
            c.gold-=q.cost;local.cash+=q.fee;
            record(c,local.name+"的"+NAME[s.kind]+"开业，本钱 "+s.funds+" 银");
            return true;
        }
        if(code==SUPPLY||code==WORKSHOP){
            boolean goods=code==WORKSHOP;
            c.cargo[FortSupply.TIMBER]-=FortSupply.WOOD;
            if(goods)shop(find(c.here)).stock-=q.amount;
            else c.cargo[FortSupply.IRON]-=q.amount;
            if(q.gross>0){c.war.nations[local.faction].treasury-=q.gross;proceeds(c,q.gross);}
            c.domain.siegeTrain.stock(c.here);
            record(c,local.name+"收下守具，耗 "+FortSupply.WOOD+" 份原木和 "+q.amount+" 份"+(goods?"军料":"铁锭")+
                (q.gross>0?"，国库付 "+q.gross+" 银":"，驻地调拨"));
            return true;
        }
        if(code==ABANDON){
            freight.unload(q.amount);clearIfEmpty();
            record(c,"商行放弃余货 "+q.amount+" 件");return true;
        }
        if(code==COLLECT||code==UNPACK||code==RESALE){
            if(code==COLLECT){
                proceeds(c,freight.draw());
                record(c,"车队货款结清，共收 "+q.gross+" 银");
            }else{
                String goods=Campaign.GOODS[freight.item()]+" ×"+q.amount;
                if(code==UNPACK){
                    c.cargo[freight.item()]+=q.amount;
                    record(c,goods+"已装进行囊");
                }else{
                    var home=c.sites.get(freight.home());
                    home.stock[freight.item()]+=q.amount;home.cash-=q.gross;
                    sell(c,freight.home(),freight.item(),q.amount,q.gross);
                    freight.soldAtHome(q.gross);
                    margins+=q.gross;
                    record(c,"在"+home.name+"卖出余货"+goods+"，收 "+q.gross+" 银");
                }
                freight.unload(q.amount);
            }
            clearIfEmpty();
            return true;
        }
        int slot=slot(code);
        Shop s=shops[slot];
        String place=c.sites.get(s.site).name+"的"+NAME[s.kind];
        if(code==DEPOSIT+slot){
            c.gold-=q.cost;s.funds+=q.cost;
            record(c,"向"+place+"注资 "+q.cost+" 银");
        }else if(code==DRAW+slot){
            c.gold+=q.gross;s.funds-=q.gross;
            record(c,"从"+place+"收回 "+q.gross+" 银");
        }else if(code==REST+slot){
            s.resting=!s.resting;
            record(c,place+(s.resting?"歇业":"复业"));
        }else if(code==CLOSE+slot){
            c.gold+=q.gross;shops[slot]=null;
            record(c,place+"撤铺，收回 "+q.gross+" 银");
        }else if(code==KEEP+slot){
            s.hold=!s.hold;
            record(c,place+(s.hold?"将留货入库":"将每日就地出售"));
        }else if(code==TAKE+slot){
            c.cargo[0]+=q.amount;s.stock-=q.amount;
            record(c,"从"+place+"取出 "+q.amount+" 份面包");
        }else if(code==REPAIR+slot){
            int n=c.naval.service(c,REPAIR_POINTS);
            if(n>0){s.stock--;record(c,place+"用 1 份船材修复 "+n+" 点船体");}
        }else if(c.company.issue(c,role(code),true,q.fee)){
            s.stock-=q.amount;
            receipt="用 "+q.amount+" 份军料抵 "+q.fee+" 银，实付 "+q.cost+" 银";
        }
        return true;
    }
    public boolean valid(Campaign c){
        if(latest!=null&&(arrivals<1||!latest.valid(c)))return false;
        if(shops==null||shops.length!=LIMIT||receipt==null||receipt.length()>128||lastDay<0||lastDay>c.day()
            ||serial<0||voyages<0||arrivals<0||voyages-arrivals!=(freight!=null&&freight.moving()?1:0))return false;
        for(int i=0;i<shops.length;i++){
            Shop s=shops[i];
            if(s!=null&&(!place(c,s.site)||find(s.site)!=i||s.kind<0||s.kind>=LIMIT||s.kind==RIGGER&&!Naval.port(s.site)
                ||s.funds<0||s.funds>TILL||s.stock<0||s.stock>s.limit()
                ||s.opening<1||s.opening>c.day()||s.runs<0||s.runs>c.day()-s.opening||s.stock>(long)MADE[s.kind]*s.runs
                ||!s.recorded(lastDay)||s.paid<0||s.sold<0||s.revenue<s.sold||s.outlay<s.paid))return false;
        }
        return freight==null||freight.valid(c)&&(latest==null||arrived()==null||latest.equals(freight.receipt()));
    }
}
