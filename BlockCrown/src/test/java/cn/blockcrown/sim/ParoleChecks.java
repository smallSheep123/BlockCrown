package cn.blockcrown.sim;

import java.util.Arrays;
import java.lang.reflect.Method;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Parole.*;
import static cn.blockcrown.sim.ServiceSteps.*;

/** The prisoner count still controls travel, ransom and exchanges. The new
 * ledger must match it even after a failed siege, a new capture or a reload. */
public final class ParoleChecks {
    private static int checks,loads;
    private static Method writer,reader;
    private static Object gson;
    private static void check(boolean ok,String reason){
        checks++;if(!ok)throw new AssertionError(reason);
    }
    private static void sound(Campaign c,int count){
        var p=c.company.parole;
        check(p.valid(c)&&c.roster.valid(c),"unreadable roll");
        check(p.entries().size()==count&&c.company.prisoners==count,"incorrect escort "+count);
        check(p.entries().stream().map(Entry::name).distinct().count()==count,"duplicate name");
    }
    private static Campaign camp(int n){
        Campaign c=Campaign.create(143748);
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        c.morale=100;c.gold=500;c.cargo[0]=30;
        if(n>3)c.roster.recruit(c,0,2*(n-2)-c.count(),1,"招募");
        int got=0;
        while(got<n){
            int current=c.company.capture(c,(n-got)*4,lord(c,3));
            check(current>0,"capture limit");got+=current;
        }
        sound(c,n);return c;
    }
    private static Offer offer(Campaign c,int id){return c.company.parole.offer(c,id);}
    private static void act(Campaign c,Offer q){
        check(q.available(),q.blocked());
        int id=q.person().id();
        c.command("parole",id,q.ticket());c.command("parole",id,q.ticket());
    }
    private static Campaign reload(Campaign c)throws Exception{
        if(gson==null)return c;
        String raw=(String)writer.invoke(gson,c);
        var r=(Campaign)reader.invoke(gson,raw,Campaign.class);loads++;
        check(raw.equals(writer.invoke(gson,r)),"unstable round trip");
        sound(r,c.company.prisoners);return r;
    }
    private static void passage()throws Exception{
        var c=camp(3);int price=c.gold,bread=c.cargo[0],pay=c.wages();
        int fame=c.renown,trust=c.tales.links[5].trust,repute=c.honour.total(c);
        long seed=c.random;
        var initial=offer(c,2);var e=initial.person();
        check(e.side()==lord(c,3).faction&&e.origin().equals(lord(c,3).name)&&!e.legacy(),"wrong provenance");
        for(int i=0;i<10;i++)check(initial.equals(offer(c,2))&&seed==c.random,"rerolled offer");
        check(initial.waitHours()==48&&!initial.willing(),"too early");
        int redemption=c.company.wardTicket(c,Company.REDEEM,1);
        c.command("parole",1,initial.ticket());c.command("parole",2,initial.ticket()^8);
        check(c.gold==price&&c.cargo[0]==bread,"wrong recipient");
        act(c,initial);sound(c,3);
        c.command("ward",1,redemption);
        check(c.gold==price-MEAL&&c.cargo[0]==bread-1&&!offer(c,2).available()&&
            c.company.ransomed==0&&c.honour.total(c)==repute,"charged twice or stale redemption");
        c=reload(c);c.time+=2*PER_DAY-1;
        var early=offer(c,2);
        check(early.waitHours()==1&&!early.available(),"rounded early");c.time++;
        var yes=offer(c,2);
        check(yes.willing()&&yes.join()&&yes.available()&&yes.threshold()==initial.threshold(),"not eligible");
        c.gold--;c.command("parole",2,yes.ticket());
        check(c.company.prisoners==3&&c.count()==3,"stale purse");
        c.gold++;c=reload(c);
        int allowance=c.company.escort(c);
        act(c,yes);sound(c,2);
        var m=c.roster.get(c,c.company.parole.last);
        check(c.company.parole.entered==1&&m!=null&&m.name.equals(e.name())&&m.source.contains(e.origin())&&
            m.joined==c.day()&&m.origin==e.site()&&m.member<0&&m.role==0&&m.fights==0&&m.study()==0,"wrong soldier");
        check(c.count()==4&&c.wages()==yes.pay()&&c.wages()==pay+1&&c.gold==price-MEAL-SIGN&&c.cargo[0]==bread-1&&
            c.company.escort(c)==allowance+1&&c.company.pardoned==0&&c.company.ransomed==0&&c.honour.total(c)==repute&&
            c.renown==fame&&c.tales.links[5].trust==trust,"unexpected award or expense");
        c=reload(c);c.command("parole",2,yes.ticket());
        check(c.company.parole.entered==1&&c.count()==4&&c.wages()==pay+1,"replayed after load");
        c.xp=100;c.command("promote",m.id,2);
        check(c.roster.get(c,m.id).role==2&&c.roster.get(c,m.id).name.equals(e.name()),"volunteer not promotable");
        c.command("pardon",0,0);sound(c,0);
        check(c.company.pardoned==2&&c.renown==fame+1,"volunteer counted as pardon");
    }
    private static void attitude(){
        var c=camp(3);
        c.time+=PER_DAY*4;act(c,offer(c,1));
        c.time+=PER_DAY-1;check(offer(c,1).waitHours()==1,"late care bypass");c.time++;
        var projection=offer(c,1);
        int odds=projection.threshold();
        c.morale=odds-projection.honour()-projection.days()-projection.purse()-2;
        var q=offer(c,1);check(!q.available()&&!q.willing(),"premature assent");
        c.compact.care=1;
        q=offer(c,1);check(q.willing()&&q.will()==odds,"care threshold");
        c.compact.broken=1;check(!offer(c,1).willing(),"broken pledge");
        c.compact.broken=0;c.gold=SIGN;
        check(!offer(c,1).available()&&offer(c,1).purse()==-8,"no payroll reserve");
        c.gold=500;c.morale=10;
        for(int i=0;i<25;i++){
            c.command("parole",1,q.ticket());
            check(c.gold==500&&c.cargo[0]==29&&c.renown==0&&c.company.parole.entered==0,"paid retries");
        }
        c.morale=100;check(offer(c,1).available(),"unreachable assent");
        c.company.day(c,false);sound(c,2);
        check(offer(c,1).waitHours()==24&&!offer(c,1).available(),"ignored hungry march");
        c.time+=PER_DAY;c.cargo[0]=0;check(!offer(c,1).available(),"no food");
        c.cargo[0]=20;c.gold=SIGN-1;check(!offer(c,1).available(),"underpaid");
        c.gold=500;c.here=-1;check(!offer(c,1).available(),"roadside enlistment");
        c.here=1;c.domain.siege=1;check(!offer(c,1).available(),"besieger enlistment");
        c.domain.siege=-1;c.troops[0]=c.limit()-1;c.company.wounded[0]=1;
        check(!offer(c,1).available(),"ignored wounded");
    }
    private static void exchange(){
        var c=camp(5);act(c,offer(c,1));act(c,offer(c,2));c.time+=2*PER_DAY;
        c.roster.recruit(c,0,1,1,"招募");
        c.roll.cohort.status[0]=Cohort.CAPTURED;c.troops[0]--;
        c.household.pair=0;c.household.people[0].state=Household.MARRIED;c.household.marriage=1;
        c.household.held=1;c.household.bail=c.day()+28;
        check(offer(c,1).reserve()==4,"wrong exchange quota");
        int real=c.troops[0];c.troops[0]=c.limit()-1;
        check(!offer(c,1).available(),"took captive slot");
        c.troops[0]=real;
        act(c,offer(c,1));sound(c,4);
        check(offer(c,2).willing()&&!offer(c,2).available(),"spent reserved captives");
        pick(c,732,11);sound(c,1);
        check(c.household.held<0&&offer(c,2).person()!=null&&!offer(c,2).available(),"spouse release");
        pick(c,350,2);sound(c,0);
        check(c.roll.status(0)==Cohort.READY&&c.company.pardoned==0&&c.company.ransomed==0,"comrade release");
    }
    private static Campaign patrol(Campaign c){
        return patrol(c,-1);
    }
    private static Campaign patrol(Campaign c,int side){
        for(int i=0;i<c.parties.size();i++){
            var p=c.parties.get(i);if(p.kind!=2||side>=0&&p.faction!=side)continue;
            p.count=8;c.here=-1;c.career.realm=CROWN;c.domain.war(CROWN,p.faction,true);c.intercept(i);
            return c;
        }
        throw new AssertionError("no patrol");
    }
    private static void simultaneous()throws Exception{
        var c=camp(7);
        c.roster.recruit(c,0,2,1,"招募");
        for(int i=0;i<2;i++){
            c.roll.cohort.status[i]=Cohort.CAPTURED;
            c.roll.cohort.until[i]=c.day()+28;
            c.troops[c.roll.cohort.role[i]]--;
        }
        c.household.pair=0;c.household.people[0].state=Household.MARRIED;c.household.marriage=1;
        c.household.held=1;c.household.bail=c.day()+28;
        int side=lord(c,3).faction,ready=c.count(),old=c.gold;
        var survivors=c.company.parole.entries().subList(2,7);
        patrol(c,side);
        var swap=choice(c,Relations.FIELD,4);
        check(c.company.exchangeNeed(c)==5&&swap.available()&&!swap.hint().contains("营救亲友"),"false shortage");
        c.domain.war(CROWN,side,false);
        c.command("council",Relations.FIELD,swap.packet());
        check(c.encounter>=0&&c.company.prisoners==7,"war ended under an old pass");
        c.domain.war(CROWN,side,true);
        pick(c,Relations.FIELD,4);sound(c,5);
        c=reload(c);
        check(c.company.parole.entries().equals(survivors)&&c.household.held==1&&c.company.exchangeNeed(c)==5&&
            c.roll.status(0)==Cohort.CAPTURED&&c.roll.status(1)==Cohort.CAPTURED,"mixed ledger");
        pick(c,732,11);sound(c,2);
        check(c.household.held<0&&c.company.exchangeNeed(c)==2,"spouse exchanged a comrade");
        pick(c,351,2);sound(c,1);
        check(c.roll.status(1)==Cohort.READY&&c.roll.status(0)==Cohort.CAPTURED,"order of return");
        c=reload(c);pick(c,350,2);sound(c,0);
        check(c.company.exchangeNeed(c)==0&&c.roll.status(0)==Cohort.READY&&c.count()==ready+2&&
            c.gold==old&&c.company.pardoned==0&&c.company.ransomed==0,"rescue was credited as a sale or pardon");
    }
    private static void stale()throws Exception{
        var foreign=camp(3);patrol(foreign,0);
        var locked=choice(foreign,Relations.FIELD,4);
        check(!locked.available(),"patrol took another country's captives");
        foreign.command("council",Relations.FIELD,locked.packet());sound(foreign,3);
        check(foreign.encounter>=0,"foreign prisoners bought safe passage");
        var c=camp(3);act(c,offer(c,1));c.time+=2*PER_DAY;
        int packet=offer(c,1).ticket(),sale=c.company.wardTicket(c,Company.REDEEM,1);
        int purse=c.gold;int prior=c.company.prisoners;
        patrol(c,offer(c,1).person().side());pick(c,821,4);sound(c,1);
        check(c.encounter<0&&c.company.pardoned==0&&offer(c,1).person()!=null,"lost treated man");
        c.career.realm=FREE;c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        c.company.capture(c,8,lord(c,3));sound(c,prior);c=reload(c);
        c.command("parole",1,packet);c.command("ward",1,sale);
        check(c.gold==purse&&c.company.prisoners==prior&&c.company.parole.entered==0&&
            c.company.ransomed==0,"replayed after matching headcount");
        c=camp(0);patrol(c);
        var p=c.parties.get(c.encounter);String former=p.name;
        c.finishBattle(true,new int[4]);sound(c,2);
        check(offer(c,1).person().origin().equals(former),"battle provenance");
        patrol(c);c.finishBattle(false,new int[4]);sound(c,0);
        check(offer(c,1).person()==null,"survived defeat");
    }
    private static void capitulation()throws Exception{
        for(int mode=0;mode<=3;mode++){
            var c=camp(0);c.career.realm=CROWN;c.career.rank=7;
            c.sites.get(0).faction=CROWN;c.sites.get(0).lord=HOLDER;c.domain.war(CROWN,2,true);
            int i=8;var s=c.sites.get(i);s.watch=new int[]{9,0,0,0};
            int old=s.faction;c.time=10*PER_DAY;c.setFoot(Realm.PLACES[i].bx(),Realm.PLACES[i].bz(),true);
            c.command("invest",0,0);check(c.domain.siege==i,"gate setup "+c.message);
            s.stock[0]=0;
            if(mode==0)c.domain.invested=c.time-8*PER_HOUR;
            else{c.troops[0]=17;c.domain.invested=c.time-7*PER_DAY;}
            int packet=choice(c,820,mode==0?3:mode).packet();
            pick(c,820,mode==0?3:mode);c.command("council",820,packet);
            sound(c,mode==3?2:0);
            check(mode==0?c.domain.siege==i:s.faction==CROWN&&c.domain.siege<0,"unexpected gate outcome");
            if(mode==3){
                c=reload(c);var e=offer(c,1).person();
                check(e.site()==i&&e.side()==old&&e.origin().contains(s.name)&&!e.legacy()&&
                    offer(c,1).waitHours()==48,"captured wrong flag or age");
            }
        }
    }
    private static void old()throws Exception{
        var c=camp(0);c.company.prisoners=3;c.time=7000;
        check(c.company.parole.valid(c)&&c.company.parole.restore(c)&&!c.company.parole.restore(c),"legacy import");
        c=reload(c);sound(c,3);
        var q=offer(c,1);
        check(q.person().legacy()&&q.person().side()==-1&&q.person().site()==-1&&q.person().since()==7000&&
            q.waitHours()==48&&c.company.pardoned==0,"made up legacy origin");
        c.company.prisoners--;check(!c.company.parole.valid(c),"accepted missing person");c.company.prisoners++;
        if(gson==null)return;
        String raw=(String)writer.invoke(gson,c);
        for(String bad:Arrays.asList(raw.replace("\"since\":7000","\"since\":7001"),
                raw.replace("\"resume\":0","\"resume\":6999"),
                raw.replace("\"entered\":0","\"entered\":1").replace("\"last\":0","\"last\":4"),
                raw.replace("\"cared\":-1","\"cared\":0"),raw.replace("\"serial\":3","\"serial\":2"))){
            Campaign broken=(Campaign)reader.invoke(gson,bad,Campaign.class);
            check(!broken.company.parole.valid(broken),"accepted invalid custody");loads++;
        }
    }
    private static void fullGarrison()throws Exception{
        var c=camp(0);
        c.renown=100;c.career.rank=7;c.career.realm=CROWN;
        // More garrison names than the local rolls can supply. Another
        // conscript can share a guard's name but never an escort's name.
        for(int site:Council.CAPITAL)c.roster.reinforce(c,site,1,30,"调自驻军");
        c.roster.recruit(c,0,25,1,"招募");
        while(c.company.prisoners<16)
            check(c.company.capture(c,20,lord(c,3))>0,"stalled escort");
        sound(c,16);
        c.roster.recruit(c,0,8,1,"招募");
        for(var m:c.roster.people(c))if(m.id>3+8*30+25)
            check(!c.company.parole.reserved(m.name),"reused active escort name");
        reload(c);
    }
    private static void allSeats(){
        for(int n=1;n<=16;n++){
            var c=camp(n);
            int fame=c.renown,trust=c.tales.links[5].trust,award=c.honour.total(c);
            check(c.company.capture(c,100)<=Math.max(0,c.company.escort(c)-n),"escort overfill");
            c.company.drop(c,c.company.prisoners);sound(c,0);
            for(int i=0;i<5;i++){
                c.company.capture(c,4);int id=c.company.parole.entries().get(0).id();
                int cash=c.gold;act(c,offer(c,id));c.time+=PER_DAY*3;
                var q=offer(c,id);
                if(q.available())act(c,q);else c.company.drop(c,1);
                check(c.gold<=cash-MEAL&&c.honour.total(c)==award&&c.renown==fame&&c.tales.links[5].trust==trust&&
                    c.company.pardoned==0&&c.company.ransomed==0,"repeat treatment reward");
                sound(c,0);
            }
        }
    }
    public static void main(String[] args)throws Exception{
        try{gson=Class.forName("com.google.gson.Gson").getConstructor().newInstance();
            writer=gson.getClass().getMethod("toJson",Object.class);reader=gson.getClass().getMethod("fromJson",String.class,Class.class);}
        catch(ClassNotFoundException ignored){}
        passage();attitude();exchange();simultaneous();stale();capitulation();old();fullGarrison();allSeats();
        System.out.println("PAROLE_OK checks="+checks+" loads="+loads);
    }
}
