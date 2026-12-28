package cn.blockcrown.sim;

import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.FieldMission.*;

/** Issuing, underwriting and unwinding paid passages at real campaign ports.
 * Pause other market participants only in the exact ledger comparisons. */
public final class NavalInvoiceChecks {
    private NavalInvoiceChecks(){}
    private static final int FROM=30,TO=35,ORDER=sail(TO,CONVOY);
    private static int checks,saves;
    private static Class<?> codec;
    private static Object gson;
    private static void check(boolean ok,String why){
        checks++;if(!ok)throw new AssertionError(why);
    }
    private static String encode(Object o)throws ReflectiveOperationException {
        return (String)codec.getMethod("toJson",Object.class).invoke(gson,o);
    }
    private static <T> T decode(String raw,Class<T> t)throws ReflectiveOperationException {
        return t.cast(codec.getMethod("fromJson",String.class,Class.class).invoke(gson,raw,t));
    }
    private static Campaign save(Campaign c)throws Exception {
        check(c.naval.valid(c)&&c.mission.valid(c),"invalid before save "+c.message);
        if(codec==null)return c;
        var d=decode(encode(c),Campaign.class);
        check(d.naval.valid(d)&&d.mission.valid(d)&&d.roster.valid(d),"invalid on load "+d.message);
        check(c.naval.promised()==d.naval.promised()&&c.naval.escrow()==d.naval.escrow()&&
            d.naval.traffic.inTransit()==c.naval.traffic.inTransit()&&c.gold==d.gold&&
            c.time==d.time&&c.random==d.random&&encode(c.naval).equals(encode(d.naval)),"save changed invoice");
        saves++;return d;
    }
    private static Offer issue(Campaign c,int code){
        var q=c.naval.offer(c,code);
        check(q.enabled(),"invalid quote "+q.block());
        c.command("naval",code,q.stamp());
        check(c.naval.valid(c)&&c.mission.valid(c),"invalid order "+code+" "+c.message);
        return q;
    }
    private static Campaign boat(boolean hire){
        var c=Campaign.create(143748);var p=Realm.PLACES[FROM];
        c.setFoot(p.bx(),p.bz(),true);issue(c,BUY);
        if(hire){
            c.spendHours(26);
            check(c.naval.traffic.best(c)!=null,"no vessel in port");
        }
        return c;
    }
    private static int job(Campaign c,boolean hire){
        return hire?charter(c.naval.traffic.best(c).vessel()):ORDER;
    }
    private static void sailOn(Campaign c){
        if(c.paused)c.command("pause",0,0);
        int n=0;
        while(c.naval.sailing()&&!c.paused&&c.encounter<0&&++n<2000){
            c.time++;c.naval.advance(c);
        }
        check(n<2000&&c.naval.valid(c)&&c.mission.valid(c),"broken leg "+c.message);
    }
    private static void finish(Campaign c,int health){
        check(c.mission.type==NAVAL&&c.naval.escort(),"no contact");
        c.mission.settle(c,SUCCESS,77,false,new int[4],0,health,new int[4]);
        check(!c.mission.active()&&c.naval.valid(c)&&c.paused,"contact unsettled");
    }
    private static void crew(boolean hire)throws Exception {
        var c=boat(hire);
        int id=job(c,hire);var draft=c.naval.offer(c,id);
        check(draft.enabled(),"missing original offer");
        while(c.troops[0]>0){
            c.roster.wound(c,0,c.troops[0]-1);c.troops[0]--;c.company.wounded[0]++;
        }
        c=save(c);
        check(c.count()==0&&c.company.wounded[0]==3&&!c.naval.offer(c,id).enabled(),"patients took the helm");
        c.command("naval",id,draft.stamp());
        check(!c.naval.sailing()&&!c.naval.issued(c,FROM)&&c.naval.offer(c,sail(TO,PASSAGE)).enabled()&&
            c.naval.offer(c,sail(TO,TRADE)).enabled(),"blocked ordinary travel or signed a stale order");
        c.roster.recover(c,0,1);c.company.wounded[0]--;c.troops[0]++;
        issue(c,id);
        check(c.naval.escort()&&c.count()==1&&c.naval.issued(c,FROM)!=hire,"one fit hand wasn't enough");
        save(c);
    }
    private static void pricing()throws Exception {
        var c=boat(false);
        var a=c.sites.get(FROM);var b=c.sites.get(TO);
        var q=c.naval.offer(c,ORDER);
        int item=q.good(),home=a.stock[item],away=b.stock[item],till=b.cash;
        check(q.enabled()&&q.quantity()==14&&q.accepted()==14&&q.income()==29&&q.cargoValue()==42&&
            q.escrow()==71&&q.cost()==0&&c.naval.escrow()==0,"wrong advertised quote "+q);
        b.cash=q.escrow()-1;
        var less=c.naval.offer(c,ORDER);
        check(less.enabled()&&less.quantity()==13&&less.cargoValue()==39&&less.escrow()<=b.cash,"failed to trim load");
        c.command("naval",ORDER,q.stamp());
        check(!c.naval.sailing()&&!c.naval.issued(c,FROM)&&a.stock[item]==home&&b.cash==70,"stale purchase");
        b.cash=20;
        check(!c.naval.offer(c,ORDER).enabled(),"two units slipped under minimum");
        b.cash=21;
        var small=c.naval.offer(c,ORDER);
        check(small.quantity()==3&&small.income()==12&&small.escrow()==21,"small order paid long haul bounty");
        b.cash=till;b.stock[item]+=b.space(item)-2;
        check(!c.naval.offer(c,ORDER).enabled(),"full destination");
        b.stock[item]=away+1;
        c.command("naval",ORDER,q.stamp());
        check(!c.naval.sailing()&&a.stock[item]==home&&b.cash==till,"same price different warehouse");
        b.stock[item]=away;
        int lord=b.lord;b.lord=lord==0?1:0;
        c.command("naval",ORDER,q.stamp());
        check(!c.naval.sailing(),"new receiver accepted a former owner's offer");
        b.lord=lord;
        b.cash=small.escrow();issue(c,ORDER);
        check(b.cash==0&&a.stock[item]==home-3&&c.naval.escrow()==21,"bad reservation");
        b.cash=357;b.stock[item]=2;
        c=save(c);int owner=c.sites.get(FROM).cash,player=c.gold,personal=c.sales;
        sailOn(c);finish(c,17);sailOn(c);
        check(c.here==TO&&c.naval.deliveries()==1&&c.naval.escrow()==0&&c.sites.get(TO).stock[item]==5&&
            c.sites.get(TO).cash==360&&c.sites.get(FROM).cash==owner+9&&c.gold==player+8+9&&c.sales==personal,
            "repriced goods, lost change or billed twice");
        save(c);
    }
    private static void cancel()throws Exception {
        var c=boat(false);
        int stock=c.sites.get(FROM).stock[0],silver=c.sites.get(TO).cash,day=c.day();
        var q=issue(c,ORDER);
        c.command("naval",ORDER,q.stamp());
        var reverse=issue(c,REVERSE);
        c.command("naval",REVERSE,reverse.stamp());
        check(c.naval.returning()&&c.naval.due()==0&&c.sites.get(TO).cash==silver-q.escrow(),"early refund");
        c=save(c);sailOn(c);
        check(c.here==FROM&&c.day()==day&&c.sites.get(FROM).stock[0]==stock&&c.sites.get(TO).cash==silver&&
            c.naval.escrow()==0&&c.naval.deliveries()==0,"cancellation duplicated or lost assets");
        c=save(c);
        check(!c.naval.offer(c,ORDER).enabled()&&!c.naval.offer(c,sail(33,CONVOY)).enabled()&&
            c.naval.offer(c,sail(TO,PASSAGE)).enabled()&&c.naval.issued(c,FROM),"duplicate same-day sailing");
        c.time+=Campaign.PER_DAY;
        check(!c.naval.issued(c,FROM)&&c.naval.offer(c,ORDER).enabled(),"next day missing");
        c.command("naval",ORDER,q.stamp());
        check(!c.naval.sailing(),"stale dispatch crossed days");
        issue(c,ORDER);save(c);
    }
    private static void captured(boolean hire,boolean origin,boolean overflow)throws Exception {
        var c=boat(hire);
        int id=job(c,hire),dest=hire?c.naval.traffic.best(c).port():TO;
        var offer=c.naval.offer(c,id);
        int item=offer.good(),stock=c.sites.get(FROM).stock[item],far=c.sites.get(dest).stock[item],
            silver=c.sites.get(dest).cash,owner=c.sites.get(FROM).cash,player=c.gold;
        issue(c,id);
        check(c.naval.sailing()&&c.sites.get(dest).cash==silver-offer.escrow()&&
            c.sites.get(FROM).stock[item]==stock-offer.quantity(),"wrong load "+offer);
        for(int i=0;i<4;i++){c.time++;c.naval.advance(c);}
        check(!c.mission.active()&&c.naval.sailing(),"too far offshore");
        var seat=c.sites.get(origin?FROM:dest);
        if(origin)seat.lord=Dominion.HOLDER;
        else seat.faction=(seat.faction+1)%8;
        if(overflow){var home=c.sites.get(FROM);home.stock[item]+=home.space(item);stock=home.stock[item];}
        c=save(c);c.time++;c.naval.advance(c);
        check(c.naval.returning()&&!c.mission.active()&&c.naval.due()==0,"old order still travelling");
        c=save(c);sailOn(c);
        int held=c.naval.traffic.bonded(FROM,item);
        check(c.here==FROM&&c.sites.get(FROM).stock[item]==stock&&held==(overflow?offer.quantity():0)&&
            c.sites.get(dest).cash==silver&&c.sites.get(dest).stock[item]==far&&c.gold==player&&
            c.sites.get(FROM).cash==owner&&c.naval.deliveries()==0&&c.naval.escrow()==0,"lost or duplicated captured order");
        save(c);
    }
    private static void siegeAfterFight()throws Exception {
        var c=boat(false);
        int stock=c.sites.get(FROM).stock[0],cash=c.sites.get(TO).cash;
        issue(c,ORDER);sailOn(c);finish(c,68);
        var b=c.sites.get(TO);b.stock[0]+=b.space(0);
        sailOn(c);
        check(c.naval.waitingForRoom()&&b.cash<cash,"didn't keep payment while moored");
        b.lord=Dominion.HOLDER;
        c=save(c);sailOn(c);
        check(c.here==FROM&&c.sites.get(FROM).stock[0]==stock&&c.sites.get(TO).cash==cash&&
            c.gold==136+8&&c.naval.deliveries()==0,"surrender at quay paid or destroyed freight");
        save(c);
    }
    private static void sunk()throws Exception {
        var c=boat(false);
        int stock=c.sites.get(FROM).stock[0],cash=c.sites.get(TO).cash;
        var q=issue(c,ORDER);sailOn(c);
        int ticket=c.mission.serial;finish(c,0);
        check(!c.naval.escort()&&c.naval.escrow()==0&&c.sites.get(TO).cash==cash,"sunk ship retained funds");
        c=save(c);c.command("withdraw",ticket,NAVAL);
        sailOn(c);
        check(c.sites.get(FROM).stock[0]==stock-q.quantity()&&c.sites.get(TO).cash==cash&&
            c.naval.deliveries()==0&&c.naval.traffic.bonded(FROM,0)==0,"sunk load duplicated");
        save(c);
    }
    private static void reject(Campaign c,String src,String old,String replacement)throws Exception {
        String raw=src.replace(old,replacement);
        check(!raw.equals(src),"didn't mutate "+old);
        var vessel=c.naval;c.naval=decode(raw,Naval.class);
        check(!c.naval.valid(c),"accepted invalid "+replacement);
        c.naval=vessel;
    }
    private static void corrupt()throws Exception {
        if(codec==null)return;
        var c=boat(false);issue(c,ORDER);
        String src=encode(c.naval);int start=src.indexOf("\"invoice\":{");
        String bill=src.substring(start,src.indexOf('}',start)+1);
        reject(c,src,bill,bill.replace("\"cash\":42","\"cash\":41"));
        reject(c,src,bill,bill.replace("\"count\":14","\"count\":13"));
        reject(c,src,bill,bill.replace("\"day\":1","\"day\":2"));
        reject(c,src,bill,bill.replace("\"stock\":","\"stock\":-"));
        reject(c,src,bill,bill.replace("\"to\":35","\"to\":99"));
        reject(c,src,bill,"\"invoice\":null");
        reject(c,src,"\"graded\":true","\"graded\":false");
        reject(c,src,"\"released\":[1,0,0,0,0,0]","\"released\":[1,0,0,0,0]");
        reject(c,src,"\"released\":[1,0,0,0,0,0]","\"released\":[0,0,0,0,0,0]");
        reject(c,src,"\"released\":[1,0,0,0,0,0]","\"released\":[1,0,0,0,0,2]");
        c=boat(true);
        issue(c,ORDER);issue(c,REVERSE);sailOn(c);
        check(c.naval.issued(c,FROM)&&!c.naval.offer(c,ORDER).enabled(),"dispatch day reset");
        issue(c,job(c,true));
        check(c.naval.hired()>=0,"scheduled departure suppressed a live charter");
        src=encode(c.naval);start=src.indexOf("\"invoice\":{");bill=src.substring(start,src.indexOf('}',start)+1);
        reject(c,src,bill,bill.replaceFirst("\"issuer\":-?[0-9]+","\"issuer\":-44"));
        reject(c,src,bill,"\"invoice\":null");
    }
    private static void old(boolean hire)throws Exception {
        if(codec==null)return;
        var c=boat(hire);int dest=hire?c.naval.traffic.best(c).port():TO;
        int owner=c.sites.get(FROM).cash,buyer=c.sites.get(dest).cash,player=c.gold;
        var q=issue(c,job(c,hire));
        // Restore both ends of a pre-invoice ledger. A standard escort had
        // only a reserved fee. A named ship already reserved one bill of sale.
        String old=encode(c.naval).replaceFirst("\"invoice\":\\{[^}]+\\},","")
            .replaceFirst("\"released\":\\[[0-9,]+\\],","");
        check(!old.contains("\"invoice\"")&&!old.contains("\"released\""),"old fixture");
        int wage=hire?q.income():59,held=hire?q.escrow():wage;
        if(!hire){
            c.sites.get(dest).cash=buyer-held;
            old=old.replace("\"fee\":29,","\"fee\":59,");
        }
        c.naval=decode(old,Naval.class);
        c=save(c);
        check(c.naval.escrow()==held&&c.naval.promised()==wage&&!c.naval.issued(c,FROM),"legacy order was rewritten");
        sailOn(c);boolean encounter=c.mission.active();
        if(encounter){finish(c,68);sailOn(c);}
        check(c.here==dest&&c.naval.deliveries()==1&&c.gold==player+wage+(encounter?8:0)&&
            c.sites.get(dest).cash==buyer-held&&c.sites.get(FROM).cash==owner+(hire?held-wage:0)&&
            c.naval.escrow()==0,"old ledger was not honoured exactly");
        c=save(c);
        var fresh=issue(c,sail(FROM,CONVOY));
        check(fresh.cargoValue()>0&&fresh.escrow()==fresh.income()+fresh.cargoValue()&&
            c.naval.issued(c,dest),"old signature persisted on a new leg");
        save(c);
    }
    private static void rations()throws Exception {
        var c=boat(false);c.war.nations[5].food=52;
        var q=issue(c,ORDER);sailOn(c);finish(c,68);c=save(c);
        var town=c.sites.get(TO);var owner=c.sites.get(FROM);
        var n=c.war.nations[5];
        int before=n.treasury,deposit=town.cash,source=owner.cash,player=c.gold,goods=town.stock[0];
        int after=goods+q.quantity(),price=town.price(0,after,true)+town.price(0,after-1,true);
        sailOn(c);
        check(c.here==TO&&town.stock[0]==after-2&&c.naval.traffic.landed()==2&&n.food==54&&
            n.treasury==before-price&&town.cash==deposit+price&&owner.cash==source+q.cargoValue()&&
            c.gold==player+q.income()&&c.sales==0&&c.naval.receipt().contains("市库转售军粮 2 份")&&
            c.naval.receipt().contains("护航实收 "+q.income()+" 银")&&
            c.naval.receipt().contains("船体耐久 "+c.naval.hp()+"/"+c.naval.maxHull()),
            "army supply was free, duplicated or charged to the captain");
        check(c.naval.traffic.sales()==0&&c.naval.deliveries()==1,"another merchant claimed this sale");
        c=save(c);
        var back=issue(c,sail(FROM,CONVOY));sailOn(c);finish(c,68);
        int home=c.sites.get(FROM).stock[0],funds=c.war.nations[5].treasury;
        sailOn(c);
        check(c.here==FROM&&c.naval.deliveries()==2&&c.sites.get(FROM).stock[0]==home+back.quantity()&&
            c.war.nations[5].treasury==funds&&c.war.nations[5].food==54&&c.naval.traffic.landed()==2&&
            !c.naval.receipt().contains("转售军粮"),"second weekly draw at another port");
        // Let the autonomous merchant fleet use the same country procurement
        // counter. It cannot spend this week's allowance a second time.
        for(int i=0;i<Campaign.PER_DAY*4;i++){c.time++;c.naval.watch(c);}
        check(c.naval.traffic.sales()>0&&c.naval.traffic.landed()==2&&c.war.nations[5].food==54,"AI weekly overlap");
        c=save(c);
        var failed=boat(false);failed.war.nations[5].food=52;
        issue(failed,ORDER);sailOn(failed);finish(failed,0);sailOn(failed);
        check(failed.naval.traffic.landed()==0&&failed.war.nations[5].food==52&&failed.naval.deliveries()==0,
            "lost shipment counted as rations");
        var privatePort=boat(false);privatePort.war.nations[5].food=52;
        privatePort.sites.get(TO).lord=Dominion.HOLDER;
        issue(privatePort,ORDER);sailOn(privatePort);finish(privatePort,68);sailOn(privatePort);
        check(privatePort.naval.traffic.landed()==0&&privatePort.war.nations[5].food==52,
            "private market drew public supplies");
        System.out.println("NAVAL_RATIONS sold=2 cash="+price+" weeklyShared=true noWreck=true noPrivate=true");
    }
    public static void main(String...args)throws Exception {
        try{codec=Class.forName("com.google.gson.Gson");gson=codec.getConstructor().newInstance();}
        catch(ClassNotFoundException omitted){System.out.println("NAVAL_INVOICE_SAVE skipped: no Gson");}
        pricing();cancel();sunk();siegeAfterFight();corrupt();rations();
        for(boolean hire:new boolean[]{false,true}){
            crew(hire);old(hire);
            for(boolean home:new boolean[]{false,true})for(boolean full:new boolean[]{false,true})captured(hire,home,full);
        }
        System.out.println("NAVAL_INVOICE_CHECKS assertions="+checks+" saves="+saves);
    }
}
