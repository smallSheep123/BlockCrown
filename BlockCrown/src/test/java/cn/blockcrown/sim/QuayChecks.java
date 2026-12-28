package cn.blockcrown.sim;

import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.FieldMission.*;

/** Full destinations, returned freight and damage sharing on both kinds
 * of escort. Keep unrelated day-end market orders still for ledger checks. */
public final class QuayChecks {
    private QuayChecks(){}
    private static int checks,saves;
    private static Class<?> type;
    private static Object gson;
    private static void check(boolean ok,String why){
        checks++;if(!ok)throw new AssertionError(why);
    }
    private static String encode(Campaign c)throws ReflectiveOperationException {
        return (String)type.getMethod("toJson",Object.class).invoke(gson,c);
    }
    private static Campaign read(String json)throws ReflectiveOperationException {
        return (Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
    }
    private static Campaign save(Campaign c,boolean prior)throws ReflectiveOperationException {
        if(type==null)return c;
        String json=encode(c);
        if(prior){
            check(json.contains("\"graded\":true"),"missing escort signature");
            // A pre-grading contract predates both the daily register and
            // the bill of sale. Only named ships already held cargo money.
            if(c.naval.hired()<0){
                var unpaid=read(json);unpaid.sites.get(c.naval.destination()).cash+=c.naval.cargoValue();
                json=encode(unpaid);
            }
            json=json.replaceFirst("\"invoice\":\\{[^}]+\\},","")
                .replaceFirst("\"released\":\\[[0-9,]+\\],","")
                .replace("\"graded\":true,","").replace("\"berth\":0,","")
                .replaceFirst(",\"bonded\":\\[[0,]+\\]","");
            check(!json.contains("\"bonded\"")&&!json.contains("\"graded\""),"not an old voyage");
        }
        var d=read(json);
        check(d.naval.valid(d)&&d.mission.valid(d)&&d.roster.valid(d),"invalid save");
        check(d.time==c.time&&d.gold==c.gold&&d.naval.traffic.inTransit()==c.naval.traffic.inTransit()&&
            d.naval.promised()==c.naval.promised()&&d.naval.transport()==c.naval.transport()&&
            d.naval.waitingForRoom()==c.naval.waitingForRoom(),"manifest changed");
        saves++;return d;
    }
    private static Offer submit(Campaign c,int code){
        var q=c.naval.offer(c,code);
        check(q.enabled(),q.block());
        c.command("naval",code,q.stamp());
        check(c.naval.valid(c)&&c.mission.valid(c),"invalid order "+code);
        return q;
    }
    private static Campaign boat(){
        var c=Campaign.create(143748);var p=Realm.PLACES[30];c.setFoot(p.bx(),p.bz(),true);
        submit(c,BUY);c.command("speed",4,0);
        return c;
    }
    private static void coast(Campaign c){
        if(c.paused&&c.encounter<0)c.command("pause",0,0);
        int n=0;
        while(n++<2600&&c.naval.sailing()&&c.encounter<0&&!c.paused){
            c.time++;c.naval.advance(c);
            check(c.naval.valid(c)&&c.mission.valid(c),"invalid at "+n+" "+c.naval.status(c));
        }
        check(n<2600,"no landfall");
    }
    private static void fight(Campaign c,int hull){
        check(c.mission.type==NAVAL&&c.naval.escort(),"missing ship");
        c.mission.settle(c,SUCCESS,77,false,new int[4],0,hull,new int[4]);
        check(!c.mission.active()&&c.paused&&c.naval.valid(c),"unsettled fight");
    }
    private static void full(boolean turn,boolean legacy)throws Exception {
        var c=boat();int cash=c.sites.get(35).cash;
        var q=submit(c,sail(35,CONVOY));int item=q.good(),silver=c.gold;
        if(legacy)c=save(c,true);
        int cost=legacy?0:q.cargoValue();
        check(c.naval.escrow()==q.income()+cost,"reserved money changed");
        coast(c);fight(c,8);
        // Another order consumed all but one space at the destination.
        var buyer=c.sites.get(35);
        buyer.stock[item]+=buyer.space(item)-q.quantity()+1;
        int stock=buyer.stock[item];
        coast(c);
        check(c.naval.waitingForRoom()&&c.naval.shortfall(c)==1&&c.paused&&c.naval.sailing()&&!c.naval.returning()&&
            c.gold==silver+8&&buyer.stock[item]==stock&&buyer.cash==cash-q.income()-cost&&c.naval.deliveries()==0,"part fill or early fee");
        int time=c.time;
        double x=c.x,y=c.y;
        c=save(c,false);coast(c);
        check(c.paused&&c.time-time==30&&x==c.x&&y==c.y&&c.naval.waitingForRoom(),"waiting moved the ship");
        buyer=c.sites.get(35);
        if(turn){
            var home=c.sites.get(30);home.stock[item]+=home.space(item);int cap=home.stock[item];
            var cancel=submit(c,REVERSE);c.command("naval",cancel.code(),cancel.stamp());
            coast(c);
            check(c.here==30&&buyer.stock[item]==stock&&buyer.cash==cash&&c.naval.traffic.bonded(30,item)==q.quantity()&&
                home.stock[item]==cap&&c.gold==silver+8&&c.naval.deliveries()==0&&!c.naval.offer(c,sail(35,CONVOY)).enabled(),
                "overflow lost or duplicated");
            c=save(c,false);home=c.sites.get(30);
            home.stock[item]-=3;c.time+=10-c.time%10;c.naval.watch(c);
            int pending=c.naval.traffic.bonded(30,item);
            check(pending==q.quantity()-3&&home.stock[item]==cap,"wrong partial return");
            c.naval.watch(c);
            check(c.naval.traffic.bonded(30,item)==pending,"returned twice");
            home.stock[item]-=pending;c.time+=10;c.naval.watch(c);
            check(c.naval.traffic.bonded(30,item)==0&&home.stock[item]==cap,"missing final return");
        }else{
            buyer.stock[item]--;
            int due=legacy?q.income():q.income()/2;
            check(c.naval.shortfall(c)==0&&c.naval.due()==due,"wrong fee at berth");
            coast(c);
            check(c.here==35&&buyer.stock[item]==stock-1+q.quantity()&&buyer.cash==cash-due-cost&&
                c.gold==silver+8+due&&c.naval.deliveries()==1&&c.sales==0&&!c.naval.waitingForRoom(),"wrong landed fee");
        }
        System.out.printf("QUAY_FULL legacy=%s reverse=%s silver=%d deliveries=%d%n",legacy,turn,c.gold,c.naval.deliveries());
    }
    private static void grade(int hp,boolean fix)throws Exception {
        var c=boat();
        int need=hp<17?2:hp<34?1:0;
        if(fix)c.command("buy",2,need);
        int silver=c.gold,cash=c.sites.get(35).cash;
        var q=submit(c,sail(35,CONVOY));coast(c);
        check(!c.naval.offer(c,SHORE_UP).enabled(),"repair while in battle");
        fight(c,hp);
        c=save(c,false);
        int due=hp<17?q.income()/2:hp<34?q.income()*3/4:q.income();
        check(c.naval.transport()==hp&&c.naval.planks()==need&&c.naval.due()==due,"wrong severity "+hp);
        check(c.naval.offer(c,SHORE_UP).enabled()==fix,"repair without timber or need");
        if(fix){
            int time=c.time;
            var repair=submit(c,SHORE_UP);
            c.command("naval",repair.code(),repair.stamp());
            check(c.time-time==need*2*Campaign.PER_HOUR&&c.cargo[2]==0&&c.gold==silver+8&&
                c.naval.transport()==34&&c.naval.hp()==77&&c.naval.planks()==0&&c.naval.due()==q.income()&&
                !c.naval.offer(c,SHORE_UP).enabled(),"duplicated work or premature payment");
            due=q.income();
            c=save(c,false);
            cash=c.sites.get(35).cash+due+q.cargoValue();
        }
        coast(c);
        check(c.here==35&&c.naval.deliveries()==1&&c.gold==silver+8+due&&c.sites.get(35).cash==cash-due-q.cargoValue()&&
            c.sales==0&&!c.naval.offer(c,SHORE_UP).enabled(),"delivery money "+hp+" paid="+c.gold);
    }
    private static void commercial(boolean full,boolean legacy)throws Exception {
        var c=boat();c.spendHours(26);
        var offer=c.naval.traffic.best(c);check(offer!=null,"no merchant");
        int item=offer.item(),port=offer.port();
        submit(c,batch(PURCHASE,2,2));
        submit(c,charter(offer.vessel()));
        if(legacy)c=save(c,true);
        for(int i=0;i<2000&&c.naval.sailing()&&!c.mission.active();i++)c.tick();
        check(c.mission.active(),"patrol missing");
        c=save(c,false);
        int a=c.sites.get(30).cash,b=c.sites.get(port).cash;
        int silver=c.gold;fight(c,11);int reward=c.gold-silver;
        int due=legacy?offer.fee():Math.max(1,offer.fee()/2);
        check(c.naval.due()==due&&reward>=8,"charter damage");
        var seller=c.sites.get(30);var buyer=c.sites.get(port);
        if(full){
            seller.stock[item]+=seller.space(item);
            buyer.stock[item]+=buyer.space(item);
        }
        int stock=buyer.stock[item],home=seller.stock[item];
        coast(c);
        check(c.here==port&&!c.naval.waitingForRoom()&&c.naval.hired()<0&&c.naval.hold()==2&&c.naval.good()==2&&
            c.sales==0&&c.naval.contracts()==(full?0:1),"owner cargo or charter lost");
        if(full)check(c.gold==silver+reward&&seller.stock[item]==home&&buyer.stock[item]==stock&&
            seller.cash==a&&buyer.cash==b+offer.cash()&&c.naval.traffic.bonded(30,item)==offer.count(),"lost charter return");
        else check(c.gold==silver+reward+due&&seller.stock[item]==home&&buyer.stock[item]==stock+offer.count()&&
            seller.cash==a+offer.cash()-due&&buyer.cash==b,"charter money not conserved");
        c=save(c,false);
        System.out.printf("QUAY_HIRED legacy=%s full=%s promised=%d paid=%d hold=%d%n",legacy,full,offer.fee(),c.gold-silver-reward,c.naval.hold());
    }
    private static void barred()throws Exception {
        var c=boat();
        int item=Realm.PLACES[30].produce(),stock=c.sites.get(30).stock[item],cash=c.sites.get(35).cash;
        var q=submit(c,sail(35,CONVOY));coast(c);fight(c,17);
        var b=c.sites.get(35);b.stock[item]+=b.space(item);
        coast(c);check(c.naval.waitingForRoom()&&c.naval.due()==q.income()*3/4,"no held manifest");
        c=save(c,false);int purse=c.gold;
        c.fronts.blockade=1;coast(c);
        check(c.here==30&&c.gold==purse&&c.sites.get(35).cash==cash&&c.naval.deliveries()==0&&
            c.sites.get(30).stock[item]==stock-q.quantity()&&c.naval.traffic.bonded(30,item)==q.quantity(),
            "closed port settled an order");
        c=save(c,false);c.fronts.blockade=0;c.time+=10-c.time%10;
        c.naval.watch(c);
        check(c.naval.traffic.bonded(30,item)==0&&c.sites.get(30).stock[item]==stock,"cargo not returned on reopening");
    }
    private static void corrupt()throws Exception {
        String json=encode(boat());
        for(String s:new String[]{json.replace("\"graded\":false","\"graded\":true"),
            json.replace("\"berth\":0","\"berth\":1"),
            json.replaceFirst("\"bonded\":\\[[0,]+\\]","\"bonded\":null"),
            json.replaceFirst("\"bonded\":\\[[0,]+\\]","\"bonded\":[1]"),
            json.replaceFirst("\"bonded\":\\[0,","\"bonded\":[41,")})
        {
            var bad=read(s);
            check(!s.equals(json)&&!bad.naval.valid(bad),"bad berth accepted");
        }
    }
    public static void main(String...args)throws Exception {
        try{type=Class.forName("com.google.gson.Gson");gson=type.getConstructor().newInstance();}
        catch(ClassNotFoundException omitted){System.out.println("QUAY_SAVE skipped: no Gson");}
        for(int hp:new int[]{1,16,17,33,34,68})grade(hp,false);
        grade(1,true);grade(33,true);
        full(true,false);full(false,false);barred();commercial(true,false);commercial(false,false);
        if(type!=null){full(false,true);commercial(true,true);commercial(false,true);corrupt();}
        System.out.println("QUAY_CHECKS assertions="+checks+" saves="+saves);
    }
}
