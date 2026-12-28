package cn.blockcrown.sim;

import java.util.Arrays;

import static cn.blockcrown.sim.Governor.*;
import static cn.blockcrown.sim.Roster.*;

/** A posting, a personal office and the household's residence are three different records. */
public final class GovernorChecks {
    private static final int SEAT=1, PURSE=640;
    private static int checks,loads;
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static Campaign camp(){
        Campaign c=Campaign.create(143748L);
        c.setFoot(Realm.PLACES[SEAT].bx(),Realm.PLACES[SEAT].bz(),true);
        Campaign.Site s=c.sites.get(SEAT);
        s.lord=Dominion.HOLDER;s.stock[0]=64;s.recruits=3;Arrays.fill(s.watch,0);
        c.career.realm=s.faction;c.gear.color=s.faction;c.career.rank=6;
        c.paused=true;c.gold=PURSE;c.battles=8;
        c.roster.recruit(c,1,2,SEAT,"招募");
        c.roster.recruit(c,2,1,SEAT,"招募");
        int i=0;
        for(var man:c.roster.people(c))if(man.member<0){
            man.fights=i++==0?1:5;man.together=man.fights;man.lastBattle=c.day();
            c.roster.post(c,man.id,1);
        }
        check(c.here==SEAT&&c.governor.candidates(c,SEAT).size()==3&&s.guards()==3&&
            c.roster.valid(c)&&c.governor.valid(c),"fixture");
        return c;
    }
    private static Man seat(Campaign c,int i){return c.governor.candidates(c,SEAT).get(i);}
    private static Quote ask(Campaign c,int task){return c.governor.offer(c,SEAT,task,0);}
    private static Quote send(Campaign c,int task,int id){
        var q=c.governor.offer(c,SEAT,task,id);
        check(q.available(),"blocked "+name(task)+" "+q.blocked());
        int before=c.gold;
        c.command("governor",SEAT,q.packet());
        int after=c.gold;
        check(task==CANCEL||task==RECALL?after>=before:after==before-q.total(),"payment "+name(task));
        c.command("governor",SEAT,q.packet());
        check(c.gold==after&&c.governor.valid(c)&&c.roster.valid(c),"packet replay "+name(task));
        return q;
    }
    private static Campaign posted(){
        var c=camp();var officer=seat(c,1);
        send(c,APPOINT,officer.id);
        check(c.governor.officer(c,SEAT)==officer&&c.governor.serves(officer)&&officer.status==POSTED,"officer");
        return c;
    }
    private static void days(Campaign c,int n){
        for(int i=0;i<n;i++){
            c.time+=Campaign.PER_DAY;
            c.governor.day(c);c.governor.day(c);
            check(c.governor.valid(c)&&c.roster.valid(c),"daily state "+c.day());
        }
    }
    private static void orders(){
        Campaign c=camp();
        var gov=c.governor;
        int pay=c.wages(),count=c.count();
        int[] guards=c.sites.get(SEAT).watch.clone();
        var one=seat(c,1);var two=seat(c,2);
        check(!gov.offer(c,SEAT,APPOINT,seat(c,0).id).available()&&!ask(c,FOOD).available(),"green or absent officer");
        check(!gov.offer(c,SEAT,APPOINT,1).available()&&!gov.offer(c,99,APPOINT,one.id).available(),"cohort or false site");
        var order=gov.offer(c,SEAT,APPOINT,one.id);
        c.command("governor",SEAT,-1);c.command("governor",SEAT,Integer.MAX_VALUE);
        c.command("governor",SEAT,6);c.command("governor",-1,order.packet());
        c.paused=false;c.command("governor",SEAT,order.packet());c.paused=true;
        c.here=0;c.command("governor",SEAT,order.packet());c.here=SEAT;
        c.career.attached=1;c.command("governor",SEAT,order.packet());c.career.attached=-1;
        check(gov.officer(c,SEAT)==null&&gov.statements(SEAT).isEmpty(),"forged order");
        send(c,APPOINT,one.id);send(c,APPOINT,two.id);
        c.command("governor",SEAT,order.packet());
        check(gov.serves(two)&&!gov.serves(one)&&!gov.offer(c,SEAT,APPOINT,two.id).available(),"succession");
        send(c,RELEASE,0);
        check(!gov.serves(two)&&gov.officer(c,SEAT)==null&&c.count()==count&&c.wages()==pay&&
            Arrays.equals(guards,c.sites.get(SEAT).watch)&&c.gold==PURSE,"office cloned a guard");
        send(c,APPOINT,one.id);c.gold=0;var q=ask(c,MUSTER);
        check(!q.available()&&q.amount()==c.hirePrice()&&q.fee()==4,"credit");
        c.command("governor",SEAT,q.packet());check(gov.job(SEAT)==null,"unfunded");
        c.gold=PURSE;c.here=0;
        check(!ask(c,RELEASE).available()&&ask(c,MUSTER).available(),"remote transfer");
        c.here=SEAT;var paid=send(c,MUSTER,0);
        check(!ask(c,FOOD).available()&&!ask(c,RELEASE).available()&&
            !gov.offer(c,SEAT,APPOINT,two.id).available(),"simultaneous spending");
        send(c,CANCEL,0);c.command("governor",SEAT,paid.packet());
        check(c.gold==PURSE-paid.fee()&&gov.job(SEAT)==null&&gov.statements(SEAT).size()==5,"replayed booking");
    }
    private static void market(){
        Campaign c=posted();var s=c.sites.get(SEAT);
        int[] cargo=c.cargo.clone();
        for(var other:c.sites)if(other!=s)other.stock[0]=RESERVE;
        check(!ask(c,FOOD).available(),"reserve");
        for(var other:c.sites)if(other!=s)other.stock[0]=70;
        var initial=ask(c,FOOD);
        check(initial.available()&&initial.count()==CAP&&initial.origin()!=SEAT,"market selection "+initial.blocked());
        int market=initial.origin();var from=c.sites.get(market);
        for(var other:c.sites)if(other!=from&&other!=s)other.stock[0]=RESERVE;
        from.stock[0]=RESERVE+1;
        c.command("governor",SEAT,initial.packet());
        check(c.gold==PURSE&&c.governor.job(SEAT)==null,"old price accepted");
        from.faction=3;
        check(!ask(c,FOOD).available(),"foreign cargo");from.faction=s.faction;
        from.stock[0]=70;int cash=from.cash;
        var q=send(c,FOOD,0);
        int price=0;
        for(int i=0;i<CAP;i++)price+=from.price(0,70-i,true);
        check(q.amount()==price&&from.stock[0]==70&&from.cash==cash&&s.stock[0]==64,"reservation is not delivery");
        check(c.governor.statements(SEAT).get(0).endsWith("已预付 "+q.total()+" 银，含传令费 "+q.fee()+" 银"),
            "visible prepayment and included fee");
        days(c,DAYS-1);
        check(c.governor.job(SEAT).progress()==DAYS-1&&from.stock[0]==70,"double day");
        from.stock[0]=RESERVE+2;
        int spent=from.price(0,RESERVE+2,true)+from.price(0,RESERVE+1,true);
        days(c,1);
        check(c.governor.job(SEAT)==null&&s.stock[0]==66&&from.stock[0]==RESERVE&&from.cash==cash+spent&&
            Arrays.equals(c.cargo,cargo)&&c.gold==PURSE-spent-q.fee(),"partial repricing");
        check(c.governor.statements(SEAT).get(0).endsWith("入库面包 2 份。实付 "+(PURSE-c.gold)+
            " 银，退回 "+(q.amount()-spent)+" 银"),"partial purchase and actual refund");
        int before=c.gold;from.stock[0]=140;
        s.stock[0]+=s.space(0)-1;
        var last=send(c,FOOD,0);check(last.count()==1,"destination cap");
        s.stock[0]++;days(c,DAYS);
        check(c.gold==before-last.fee()&&from.stock[0]==140&&!ask(c,FOOD).available(),"full store");
        s.stock[0]-=12;before=c.gold;
        var closed=send(c,FOOD,0);c.war.burn(c,market,DAYS+2);
        days(c,DAYS);
        check(c.gold==before-closed.fee()&&from.stock[0]==140&&s.space(0)==12,"closed market");
        days(c,3);
        var cap=send(c,FOOD,0);from.stock[0]=29;
        int balance=c.gold,units=0;spent=0;
        while(units<CAP&&spent+from.price(0,29-units,true)<=cap.amount())
            spent+=from.price(0,29-units++,true);
        days(c,DAYS);
        check(units<CAP&&from.stock[0]==29-units&&s.space(0)==12-units&&
            c.gold==balance+cap.amount()-spent,"charged above escrow");
    }
    private static void sharedSupplier(){
        // Two independent purses book the same four loaves. At the seventh
        // dawn only stock above the reserve can actually change hands.
        var c=posted();var g=c.governor;
        int market=-1,other=-1;
        for(var s:c.sites)s.stock[0]=0;
        for(int from=0;from<c.sites.size()&&market<0;from++){
            if((WarRoutes.links(c,SEAT)&1L<<from)==0||c.sites.get(from).faction!=c.career.realm)continue;
            for(int id=0;id<c.sites.size();id++)if(id!=SEAT&&id!=from&&(WarRoutes.links(c,id)&1L<<from)!=0&&
                    c.sites.get(id).faction==c.career.realm){market=from;other=id;break;}
        }
        check(market>=0&&other>=0,"missing market fixture");
        var vendor=c.sites.get(market);vendor.stock[0]=RESERVE+4;
        var remote=c.sites.get(other);remote.lord=Dominion.HOLDER;
        Arrays.fill(remote.watch,0);
        c.setFoot(Realm.PLACES[other].bx(),Realm.PLACES[other].bz(),true);
        c.roster.recruit(c,1,1,other,"招募");
        var man=c.roster.people(c).stream().filter(m->m.member<0).findFirst().orElseThrow();
        man.fights=man.together=3;man.lastBattle=c.day();
        c.roster.post(c,man.id,1);
        var seal=g.offer(c,other,APPOINT,man.id);
        check(seal.available(),seal.blocked());c.command("governor",other,seal.packet());
        var one=send(c,FOOD,0);var two=g.offer(c,other,FOOD,0);
        check(two.available()&&one.origin()==market&&two.origin()==market&&one.count()==4&&two.count()==4,
            "shared markets "+one+" "+two);
        int cash=vendor.cash;
        c.command("governor",other,two.packet());
        check(c.gold==PURSE-one.total()-two.total(),"second deposit");
        days(c,DAYS);
        check(g.job(SEAT)==null&&g.job(other)==null&&vendor.stock[0]==RESERVE&&vendor.cash==cash+one.amount()&&
            c.sites.get(SEAT).stock[0]+remote.stock[0]==4&&c.gold==PURSE-one.total()-two.fee(),"double shipment");
    }
    private static void march(){
        var c=posted();var s=c.sites.get(SEAT);
        int wages=c.wages(),size=c.count(),xp=c.xp;
        int upkeep=Dominion.upkeep(s);String projected=benefit(c,SEAT,MUSTER);
        var q=send(c,MUSTER,0);c.war.burn(c,SEAT,4);
        days(c,4);
        check(c.governor.job(SEAT).progress()==1&&s.recruits==3,"occupied work days");
        days(c,DAYS-1);
        check(s.recruits==2&&s.guards()==4&&s.watch[0]==1&&c.wages()==wages&&c.count()==size&&
            c.xp==xp&&c.governor.candidates(c,SEAT).size()==4,"free detached recruits");
        check(projected.contains("驻防日费从 "+upkeep+" 银变为 "+Dominion.upkeep(s)+" 银")&&
            c.governor.statements(SEAT).get(0).endsWith("增募 1 名民兵。实付 "+q.total()+" 银"),"upkeep and actual cost");
        var levy=seat(c,3);
        check(levy.status==POSTED&&levy.joined==0&&levy.enlistedAtPost==c.day()&&levy.fights==0,"paid guard missing");
        int gold=c.gold;
        days(c,24);check(c.gold==gold&&gold==PURSE-q.total()&&s.recruits==2&&s.guards()==4,"recurring charge");
        s.recruits=0;check(!ask(c,MUSTER).available(),"volunteer absent");
        s.recruits=1;var order=send(c,MUSTER,0);s.watch[0]+=c.freeBunks(s);
        days(c,DAYS);
        check(c.gold==gold-order.fee()&&s.recruits==1&&c.freeBunks(s)==0&&!ask(c,MUSTER).available(),"overcrowded");
        s.watch[0]=1;gold=c.gold;order=send(c,MUSTER,0);
        c.war.burn(c,SEAT,TERM+1);days(c,TERM-1);
        check(c.governor.job(SEAT).progress()==0,"suspended clock");days(c,1);
        check(c.governor.job(SEAT)==null&&s.recruits==1&&c.gold==gold-order.fee(),"expired");
    }
    private static void households(){
        var c=posted();var s=c.sites.get(SEAT);
        var h=c.household;int id=3;
        h.pair=id;h.people[id].state=Household.MARRIED;h.plan=Household.ESTATE;h.land=SEAT;
        check(c.guardLimit(s)==s.guardLimit()+6&&Governor.household(c,SEAT).contains(FamilyPages.CARE[id]),"household tenure");
        int before=c.war.loyalty(SEAT);c.war.allegiance(SEAT,79-before);
        c.compact.localAid(c,SEAT,79-c.compact.popularity(SEAT));
        s.tax=2;check(!ask(c,PATROL).available(),"forced extra tax");s.tax=1;
        s.stock[0]=1;check(!ask(c,PATROL).available(),"no local grain");s.stock[0]=3;
        var q=ask(c,PATROL);
        c.tales.companion=5;
        check(ask(c,PATROL).helper()==-1,"unappointed aide");
        c.stories.appoint(5);
        c.command("governor",SEAT,q.packet());check(c.governor.job(SEAT)==null,"changed offer");
        check(ask(c,PATROL).helper()==5&&ask(c,FOOD).helper()==-1,"helper mismatch");
        var p=send(c,PATROL,0);
        check(p.fee()==2&&p.amount()==10&&c.governor.job(SEAT).helper()==5,"assistant");
        c.tales.companion=-1;days(c,DAYS);
        check(s.stock[0]==1&&c.war.loyalty(SEAT)==80&&c.compact.popularity(SEAT)==80&&c.gold==PURSE-p.total(),"patrol cap");
        s.stock[0]=2;check(!ask(c,PATROL).available(),"over cap");
        send(c,RELEASE,0);
        check(h.steward(id,SEAT)&&c.guardLimit(s)==s.guardLimit()+6,"household dismissed");
        send(c,APPOINT,seat(c,1).id);h.plan=Household.FOLLOW;
        check(c.governor.officer(c,SEAT)==seat(c,1)&&c.guardLimit(s)==s.guardLimit(),"moving residence dismissed commander");
    }
    private static void departures(){
        for(int mode=0;mode<6;mode++){
            Campaign c=posted();var g=c.governor;var s=c.sites.get(SEAT);
            var m=g.officer(c,SEAT);var q=send(c,FOOD,0);
            days(c,3);
            switch(mode){
                case 0->{
                    c.command("post",m.id,-1);
                    check(g.serves(m)&&q.amount()==g.job(SEAT).amount(),"unchecked personal recall");
                    int pay=recalledPay(c,m);send(c,RECALL,0);
                    check(c.wages()==pay&&m.status==READY,"personal wage projection");
                }
                case 1->{
                    c.command("garrison",m.role,-1);c.command("garrison",m.role,-1);
                    check(g.serves(m)&&s.watch[m.role]==1&&g.lastGuard(c,SEAT,m.role),"unchecked bulk recall");
                    send(c,RECALL,0);check(s.watch[m.role]==0,"last guard");
                }
                case 2->c.roster.overrun(c,SEAT);
                case 3->c.roster.release(c,SEAT);
                case 4->{
                    c.sites.get(0).lord=Dominion.HOLDER;
                    c.roster.evacuate(c,SEAT,0,m.role,2);
                    s.watch[m.role]-=2;c.sites.get(0).watch[m.role]+=2;
                }
                case 5->{s.watch[m.role]=0;c.roster.reconcile(c,SEAT,true);}
            }
            check(g.officer(c,SEAT)==null&&g.job(SEAT)==null&&c.gold==PURSE-q.fee()&&!g.serves(m),"detachment "+mode);
            if(mode==0){
                c.roster.post(c,m.id,1);check(g.officer(c,SEAT)==null,"resumed by repost");
            }
            days(c,TERM);
            check(c.gold==PURSE-q.fee()&&s.stock[0]==64,"second refund");
        }
        Campaign c=posted();var s=c.sites.get(SEAT);var q=send(c,MUSTER,0);
        s.watch[1]=0;
        check(c.governor.officer(c,SEAT)==null&&c.governor.job(SEAT)!=null&&c.gold==PURSE-q.total(),"query settled a loss");
        days(c,1);check(c.gold==PURSE-q.fee()&&c.governor.job(SEAT)==null,"missing officer");
    }
    private static void serialization()throws Exception{
        Object gson;
        try{gson=Class.forName("com.google.gson.Gson").getConstructor().newInstance();}
        catch(ClassNotFoundException e){return;}
        var writer=gson.getClass().getMethod("toJson",Object.class);
        var reader=gson.getClass().getMethod("fromJson",String.class,Class.class);
        var c=posted();var q=send(c,FOOD,0);days(c,3);
        int id=c.governor.officer(c,SEAT).id;
        String snapshot=(String)writer.invoke(gson,c);
        Campaign copy=(Campaign)reader.invoke(gson,snapshot,Campaign.class);loads++;
        check(copy.governor.valid(copy)&&copy.governor.job(SEAT).progress()==3&&copy.governor.officer(copy,SEAT).id==id,"roundtrip");
        copy.command("governor",SEAT,q.packet());days(copy,4);
        check(copy.governor.job(SEAT)==null&&copy.governor.statements(SEAT).size()==3&&
            copy.gold==PURSE-q.total()&&copy.sites.get(SEAT).stock[0]==64+q.count(),"settled twice on load");
        for(String bad:new String[]{"amount","progress","person","origin"}){
            String ledger=(String)writer.invoke(gson,c.governor);
            var damaged=(Governor)reader.invoke(gson,ledger.replaceFirst("\\\""+bad+"\\\":-?[0-9]+","\""+bad+"\":-9"),Governor.class);
            check(!damaged.valid(c),"accepted corrupt "+bad);loads++;
        }
        var prior=camp();prior.governor=null;
        Campaign old=(Campaign)reader.invoke(gson,writer.invoke(gson,prior),Campaign.class);loads++;
        check(old.governor!=null&&old.governor.valid(old)&&old.governor.officer(old,SEAT)==null&&
            old.governor.candidates(old,SEAT).size()==3&&old.gold==PURSE,"legacy empty office");
    }
    public static void main(String[] args)throws Exception{
        orders();market();sharedSupplier();march();households();departures();serialization();
        System.out.println("GOVERNOR_OK checks="+checks+" reloads="+loads);
    }
}
