package cn.blockcrown.sim;

import static cn.blockcrown.sim.FieldMission.*;
import static cn.blockcrown.sim.Naval.*;

/** Follow a real NPC loss through pursuit, boarding, dock inspection and restitution. */
public final class SalvageChecks {
    private SalvageChecks(){}
    private static Class<?> type;
    private static Object gson;
    private static int saves,checks;
    private static void check(boolean ok,String what){
        checks++;if(!ok)throw new AssertionError(what);
    }
    private static Campaign save(Campaign c)throws Exception{
        check(c.naval.valid(c)&&c.mission.valid(c),"bad sea state");
        if(type==null)return c;
        var w=type.getMethod("toJson",Object.class);var r=type.getMethod("fromJson",String.class,Class.class);
        var d=(Campaign)r.invoke(gson,w.invoke(gson,c),Campaign.class);
        check(w.invoke(gson,c.naval).equals(w.invoke(gson,d.naval))&&d.naval.valid(d)&&d.mission.valid(d)
            &&d.gold==c.gold&&c.time==d.time,"lost bill of lading on reload");
        saves++;return d;
    }
    private static Naval.Offer order(Campaign c,int code){
        var q=c.naval.offer(c,code);
        check(q.enabled(),code+" : "+q.block());
        c.command("naval",code,q.stamp());
        check(c.naval.valid(c),"inconsistent after "+code);
        return q;
    }
    private static void sail(Campaign c){
        int limit=0;
        while(!c.mission.active()&&c.naval.sailing()&&limit++<3000){
            if(c.paused)c.command("pause",0,0);
            c.tick();
            check(c.naval.valid(c)&&c.mission.valid(c),"invalid trip at "+c.time);
        }
        check(limit<3000,"stalled voyage");
    }
    private static Campaign offCoast()throws Exception{
        Campaign c=Campaign.create(143748L);var a=Realm.PLACES[30];c.setFoot(a.bx(),a.bz(),true);
        order(c,BUY);
        check(!c.naval.offer(c,RESTORE).enabled()&&!c.naval.offer(c,AUCTION).enabled(),"forged title");
        c.spendHours(20);
        int id=4;
        var loss=c.naval.salvage.taken(id);
        check(loss!=null&&loss.raider()==id&&loss.count()==4&&loss.item()==0&&loss.source()==35&&loss.destination()==30
            &&loss.title().lord()==10&&loss.lostAt()<=c.time&&c.naval.traffic.raids()>0,"no witnessed merchant loss");
        c=save(c);
        order(c,patrol(loss.source(),id));
        sail(c);
        check(c.mission.active()&&c.naval.contact()==id&&c.naval.salvage.taken(id).equals(loss)
            &&c.naval.salvage.prize()==null,"lost or prematurely credited cargo");
        return save(c);
    }
    private static Campaign capture(Campaign c,boolean boarded)throws Exception{
        int ticket=c.mission.serial,id=c.naval.contact(),gold=c.gold;
        var loss=c.naval.salvage.taken(id);
        c.mission.settle(c,SUCCESS,85,boarded,new int[4],0,0,new int[4]);
        check(c.naval.salvage.taken(id)==null&&c.naval.traffic.at(c,id)==null&&
            c.gold==gold+(boarded?21:8),"duplicate goods and silver");
        check(boarded?loss.equals(c.naval.salvage.prize()):c.naval.salvage.prize()==null,"must board to recover");
        c=save(c);
        c.mission.settle(c,SUCCESS,85,true,new int[4],0,0,new int[4]);
        c.command("withdraw",ticket,NAVAL);
        check(c.naval.salvage.recovered()==(boarded?1:0)&&c.gold==gold+(boarded?21:8),"mission replay");
        sail(c);
        check(c.here==loss.source()&&c.naval.moored()==c.here,"lost source");
        return save(c);
    }
    private static void inspect(Campaign c,int scenario)throws Exception{
        var log=c.naval.salvage;var lot=log.prize();var site=c.sites.get(c.here);
        int hero=lot.title().lord(),other=11;
        int trust=Relations.trust(c,hero),second=Relations.trust(c,other),honour=c.honour.value(c,Honour.CARE);
        int pilot=c.gold,post=site.cash,n=site.stock[lot.item()];
        check(log.recipient(c)==hero&&log.credit(c),"no original addressee");
        var previous=c.naval.offer(c,RESTORE);
        switch(scenario){
            case 1->site.lord=other;
            case 2->c.compact.detain(c,hero,4,7);
            case 3->Dominion.lord(c,hero).count=0;
            case 4->site.faction=4;
            case 5->site.lord=Dominion.HOLDER;
            case 6->Dominion.lord(c,hero).inactiveUntil=c.time+15;
            case 7->Dominion.lord(c,hero).faction=4;
        }
        if(scenario!=0){
            check(log.recipient(c)==-1,"wrong officer inherited gratitude "+scenario);
            c.command("naval",RESTORE,previous.stamp());
            check(lot.equals(log.prize())&&site.stock[lot.item()]==n,"stale signature restored to a different owner");
        }
        var q=order(c,RESTORE);c.command("naval",RESTORE,q.stamp());
        check(c.sales==0&&c.gold==pilot&&site.cash==post&&site.stock[lot.item()]==n+lot.count()&&log.returned()==1&&log.resold()==0
            &&log.prize()==null&&!c.naval.offer(c,AUCTION).enabled(),"issued twice or paid cash");
        check(Relations.trust(c,hero)==trust+(scenario==0?1:0)&&Relations.trust(c,other)==second,"unearned personal credit "+scenario);
        check(c.honour.value(c,Honour.CARE)==honour+(scenario==4||scenario==5?0:1),"honour credited incorrectly "+scenario);
        if(scenario==0){
            c=save(c);
            check(Relations.trust(c,hero)==trust+1&&c.honour.value(c,Honour.CARE)==honour+1&&!c.naval.offer(c,RESTORE).enabled(),"lost receipt");
            System.out.println("SALVAGE_RETURN hero="+hero+" returned="+lot.count()+" trust="+(trust+1)+" care="+(honour+1)+" gold="+pilot);
        }
    }
    private static void sale(Campaign c){
        var lot=c.naval.salvage.prize();
        order(c,Naval.sail(30,PASSAGE));sail(c);
        check(c.here==30&&!c.naval.offer(c,RESTORE).enabled(),"wrong return harbour");
        var s=c.sites.get(c.here);
        int n=s.stock[lot.item()],cash=s.cash,hero=lot.title().lord(),trust=Relations.trust(c,hero),care=c.honour.value(c,Honour.CARE);
        int money=c.gold;
        s.cash=0;check(!c.naval.offer(c,AUCTION).enabled(),"market overdraft");s.cash=cash;
        var q=order(c,AUCTION);c.command("naval",q.code(),q.stamp());
        check(c.sales==q.income()&&money+q.income()==c.gold&&s.stock[lot.item()]==n+lot.count()&&cash-s.cash==q.income()
            &&c.naval.salvage.resold()==1&&c.naval.salvage.returned()==0&&c.naval.salvage.prize()==null,"fraudulent warehousing");
        check(Relations.trust(c,hero)==trust&&c.honour.value(c,Honour.CARE)==care,"money and goodwill");
    }
    public static void main(String[] args)throws Exception{
        try{type=Class.forName("com.google.gson.Gson");gson=type.getConstructor().newInstance();}
        catch(ClassNotFoundException ignored){System.out.println("SALVAGE_SAVE skipped: no Gson");}
        Campaign atSea=offCoast();
        var withdrawn=save(atSea);int id=withdrawn.naval.contact();
        withdrawn.command("withdraw",withdrawn.mission.serial,NAVAL);
        check(withdrawn.naval.salvage.taken(id)!=null&&withdrawn.naval.salvage.prize()==null,"withdrawal looted cargo");
        capture(type==null?offCoast():save(atSea),false);
        Campaign port=capture(type==null?offCoast():save(atSea),true);
        sale(save(port));
        for(int i=0;i<8;i++)inspect(type==null?capture(offCoast(),true):save(port),i);
        System.out.println("SALVAGE_CHECKS addressees=8 saves="+saves+" assertions="+checks);
    }
}
