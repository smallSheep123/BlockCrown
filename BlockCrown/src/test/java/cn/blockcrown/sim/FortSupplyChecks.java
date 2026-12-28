package cn.blockcrown.sim;

import java.lang.reflect.Method;
import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.FortSupply.*;
import static cn.blockcrown.sim.Enterprise.*;

/** Contracts bind to the actual treasury, inventory, day and garrison. The
 * test uses one damaged town, then an intact town alarmed by a real conquest.
 * No Minecraft classes, campaign rewards or additional narrative are needed. */
public final class FortSupplyChecks {
    private static int tests,saves;
    private static Object gson;
    private static Method write,read;
    private static final int HERE=1;
    private FortSupplyChecks(){}
    private static void check(boolean test,String message){
        tests++;if(!test)throw new AssertionError(message);
    }
    private static void codec()throws ReflectiveOperationException{
        try{
            var type=Class.forName("com.google.gson.Gson");
            gson=type.getConstructor().newInstance();
            write=type.getMethod("toJson",Object.class);read=type.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException missing){System.out.println("FORT_SAVE skipped: no Gson");}
    }
    private static String json(Object value){
        try{return (String)write.invoke(gson,value);}catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Campaign load(String text){
        try{return (Campaign)read.invoke(gson,text,Campaign.class);}catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Campaign restored(Campaign c){
        check(c.domain.siegeTrain.valid(c)&&c.enterprise.valid(c),"bad pre-save");
        if(gson==null)return c;
        var d=load(json(c));saves++;
        check(d.domain.siegeTrain.valid(d)&&d.enterprise.valid(d)&&d.random==c.random,"bad save");
        check(json(book(d)).equals(json(book(c)))&&d.gold==c.gold&&d.sales==c.sales&&Arrays.equals(c.cargo,d.cargo),"changed contract");
        return d;
    }
    private static Campaign base(){
        var c=Campaign.create(143748);
        var place=Realm.PLACES[HERE];
        c.setFoot(place.bx(),place.bz(),true);
        var s=city(c);
        check(s.town&&s.faction==0&&s.lord!=Dominion.HOLDER&&c.domain.hostile(0,2)&&s.guards()>=4,"fixture");
        s.wall=71;s.stock[TIMBER]=50;s.stock[IRON]=36;
        c.cargo[TIMBER]=5;c.cargo[IRON]=2;
        return c;
    }
    private static Campaign.Site city(Campaign c){return c.sites.get(HERE);}
    private static FortSupply book(Campaign c){return c.domain.siegeTrain.supply;}
    private static Campaign order(){
        var c=base();book(c).day(c);
        check(book(c).posted(c,HERE)&&book(c).left(c,HERE)==5&&book(c).next(c,-1)==HERE,"did not request stores");
        return c;
    }
    private static void next(Campaign c){c.time+=PER_DAY;book(c).day(c);}
    private static void automation(){
        var c=order();
        int till=city(c).cash,treasury=c.war.nations[0].treasury,gold=c.gold,men=city(c).guards();
        long rng=c.random;
        int[] cargo=c.cargo.clone();
        next(c);
        check(!c.domain.siegeTrain.fortified(HERE)&&book(c).posted(c,HERE),"pre-empted merchants");
        c=restored(c);next(c);
        check(c.domain.siegeTrain.fortified(HERE)&&!book(c).posted(c,HERE),"no purchase");
        check(!c.domain.siegeTrain.delivered(HERE)&&!new SiegeCalls(c,true,HERE).due(30),"governor called player delivery");
        var s=city(c);
        int bill=s.cash-till;
        check(bill>0&&bill<=80&&c.war.nations[0].treasury==treasury-bill,"public cost");
        check(s.stock[TIMBER]==45&&s.stock[IRON]==34&&men==s.guards(),"material accounting");
        check(c.random==rng&&c.sales==0&&c.gold==gold&&Arrays.equals(cargo,c.cargo),"private funds or RNG");
        for(int i=0;i<20;i++)book(c).day(c);
        check(s.cash==till+bill&&s.stock[IRON]==34&&c.domain.siegeTrain.defence(HERE)==1.15,"double purchase");
        c=restored(c);c.domain.siegeTrain.spent(HERE);next(c);
        check(!c.domain.siegeTrain.fortified(HERE)&&!book(c).posted(c,HERE),"refill after one use");
        if(gson!=null){
            String save=json(c);
            String vintage=save.replace("\"supply\":"+json(book(c))+",","");
            check(!vintage.equals(save),"missing compatible object");
            var old=load(vintage);
            check(!book(old).posted(old,HERE)&&old.domain.siegeTrain.valid(old)&&
                city(old).stock[IRON]==34&&old.gold==gold,"old save invented history");
        }
        System.out.println("FORT_SUPPLY public="+bill+" spent=true recruits=0");
    }
    private static void frontier(){
        for(boolean pact:new boolean[]{false,true}){
            var c=Campaign.create(143748);
            if(pact)c.war.cede(c,0,2);else c.domain.conquer(c,0,2,4,5);
            check(c.sites.get(0).protectedUntil>c.time,"protected site fixture");
            c=restored(c);
            var ledger=book(c);
            ledger.day(c);int i=ledger.next(c,-1);
            if(pact){
                check(i<0,"treated peaceful handover as attack");
            }else{
                check(i>=0&&c.sites.get(i).wall==100&&(WarRoutes.links(c,i)&1)!=0,"unwarned intact neighbour");
                c.domain.conquer(c,i,2,4,5);
                check(!ledger.posted(c,i)&&!c.domain.siegeTrain.fortified(i),"order survived military handover");
            }
        }
        var c=base();city(c).wall=100;c.domain.conquer(c,0,2,4,5);
        c.war.cede(c,0,0);c.war.cede(c,0,2);book(c).day(c);
        check(book(c).next(c,-1)==-1,"a later handover inherited the military alarm");
    }
    private static void guards(){
        for(int mode=0;mode<10;mode++){
            var c=order();next(c);
            var s=city(c);int treasury=c.war.nations[0].treasury;
            switch(mode){
                case 0->s.lord=Dominion.HOLDER;
                case 1->c.war.nations[0].treasury=319;
                case 2->c.war.nations[0].food=19;
                case 3->s.faction=Dominion.CROWN;
                case 4->s.faction=Dominion.AMBER;
                case 5->c.domain.siege=HERE;
                case 6->c.war.burn(c,HERE,7);
                case 7->c.war.pause(c,0,2,7);
                case 8->Arrays.fill(s.watch,0);
                case 9->{c.career.realm=0;c.career.rank=7;}
            }
            int before=s.stock[TIMBER],till=s.cash;
            next(c);
            check(!book(c).posted(c,HERE)&&!c.domain.siegeTrain.fortified(HERE),"unlawful purchase "+mode);
            check(c.war.nations[0].treasury==(mode==1?319:treasury)&&s.cash==till&&s.stock[TIMBER]==before,"unlawful charge "+mode);
        }
        var c=order();city(c).stock[TIMBER]=16;next(c);next(c);
        check(book(c).wants(c,HERE,TIMBER)&&!book(c).wants(c,HERE,IRON)&&city(c).stock[TIMBER]==16,"civil reserve");
        city(c).stock[TIMBER]=17;next(c);
        check(c.domain.siegeTrain.fortified(HERE)&&city(c).stock[TIMBER]==12,"delivery did not relieve shortage");
        c=order();city(c).stock[IRON]=10;
        for(int k=0;k<5;k++)next(c);
        check(!book(c).posted(c,HERE)&&!c.domain.siegeTrain.fortified(HERE)&&city(c).stock[IRON]==10,"expired order");
        c=order();c.war.cede(c,HERE,2);check(!book(c).posted(c,HERE),"old owner paid successors");
    }
    private static void players(){
        for(boolean ours:new boolean[]{false,true})for(boolean armour:new boolean[]{false,true}){
            var c=order();if(ours)city(c).lord=Dominion.HOLDER;
            if(armour){
                var k=c.enterprise.offer(c,OPEN+ARMOURER);check(k.enabled(),k.block());
                c.command("enterprise",k.code(),k.stamp());
                c.time+=PER_DAY;c.enterprise.day(c);
                check(c.enterprise.shop(0).stock()==2,"missing armoury stock");
            }
            c=restored(c);
            int action=armour?WORKSHOP:SUPPLY;
            var offer=c.enterprise.offer(c,action);
            check(offer.enabled()&&(ours?offer.gross()==0:offer.gross()>0&&offer.gross()<=80),"payout "+offer);
            int money=c.gold,treasury=c.war.nations[0].treasury,iron=c.cargo[IRON],cash=city(c).cash;
            c.command("enterprise",action,offer.stamp()+1);
            check(c.cargo[TIMBER]==5&&c.gold==money&&!c.domain.siegeTrain.fortified(HERE),"forgery");
            c.command("enterprise",action,offer.stamp());
            c.command("enterprise",action,offer.stamp());
            c=restored(c);c.command("enterprise",action,offer.stamp());
            check(c.sales==offer.gross()&&c.gold==money+offer.gross()&&city(c).cash==cash&&c.war.nations[0].treasury==treasury-offer.gross(),"duplicate or free payment");
            check(c.domain.siegeTrain.fortified(HERE)&&!c.enterprise.offer(c,action).enabled()&&
                c.cargo[TIMBER]==0&&c.cargo[IRON]==(armour?iron:0)&&(!armour||c.enterprise.shop(0).stock()==0),"double delivery");
            check(c.domain.siegeTrain.delivered(HERE)&&new SiegeCalls(c,true,HERE).due(30),"forgot personal consignment");
        }
        var c=order();int price=c.enterprise.offer(c,SUPPLY).stamp();
        c.career.realm=2;
        check(!c.enterprise.offer(c,SUPPLY).enabled(),"enabled hostile tender");
        c.career.realm=-1;
        city(c).stock[IRON]=6;
        c.command("enterprise",SUPPLY,price);
        check(c.sales==0&&c.cargo[TIMBER]==5&&c.gold==200&&!c.domain.siegeTrain.fortified(HERE),"stale quote");
        c.domain.siege=HERE;
        check(!c.enterprise.offer(c,SUPPLY).enabled(),"besieged market");
    }
    private static void arbitrage(){
        var c=order();var s=city(c);
        for(int wood=WOOD;wood<=80;wood++)for(int iron=METAL;iron<=60;iron++){
            s.stock[TIMBER]=wood;s.stock[IRON]=iron;
            int paid=book(c).estimate(c,HERE);
            s.stock[TIMBER]-=WOOD;s.stock[IRON]-=METAL;
            int value=book(c).price(c,HERE,false);
            check(value>0&&value<=paid&&value<=80,"local round trip "+wood+" "+iron);
        }
    }
    private static void traffic(){
        var c=order();var s=city(c);
        var trader=c.parties.get(0);trader.faction=0;trader.destination=HERE;
        trader.freight=7;trader.good=IRON;s.stock[IRON]=5;
        var hostile=c.parties.stream().filter(p->p.kind==Dominion.NOBLE&&p.faction==2).findFirst().orElseThrow();
        hostile.x=trader.x;hostile.y=trader.y;hostile.intent=Strategy.RAID;
        int grain=c.war.nations[2].food,purse=trader.purse,till=s.cash;
        check(book(c).route(c,trader,0,HERE,IRON)>1&&book(c).route(c,trader,0,HERE,0)==1,"grain mislabelled");
        WorldAI.interdict(c,hostile);
        check(trader.freight==5&&c.war.nations[2].food==grain&&s.stock[IRON]==5&&purse==trader.purse&&till==s.cash,"iron created grain or payment");
        trader.good=TIMBER;WorldAI.interdict(c,hostile);
        check(trader.freight==5,"unwanted timber");
        trader.good=IRON;c.domain.siege=HERE;WorldAI.interdict(c,hostile);
        check(trader.freight==5&&!book(c).posted(c,HERE),"sealed route");
        hostile.camp=-1;
        trader.path.clear();trader.x=s.x;trader.y=s.y;
        hostile.x=0;hostile.y=0;
        WorldAI.step(c);
        check(s.stock[IRON]==5&&trader.freight==5&&trader.destination!=HERE&&trader.purse==purse,"closed market unloaded stock");
    }
    public static void main(String[] args)throws ReflectiveOperationException{
        codec();automation();frontier();guards();players();arbitrage();traffic();
        System.out.println("FORT_SUPPLY_OK checks="+tests+" loads="+saves);
    }
}
