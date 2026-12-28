package cn.blockcrown.sim;

import static cn.blockcrown.sim.Barracks.*;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Roster.*;

/** A kit follows one immutable roll number, not a vacant weapon or formation seat. */
public final class BarracksChecks {
    private static int checks,loads;
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static Campaign camp(){
        Campaign c=Campaign.create(143748L);
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        c.gold=640;c.xp=240;c.cargo[0]=20;
        check(c.company.friendly(c)&&c.roster.valid(c),"no friendly quarters");return c;
    }
    private static void post(Campaign c,Man m,int action){
        int packet=ticket(c,m,action);
        c.command("soldier",m.id,packet);c.command("soldier",m.id,packet);
    }
    private static int raw(Campaign c){
        int n=0;
        for(var m:c.roster.people(c))if(m.status==READY||m.member>=0&&m.status==WOUNDED)
            n+=TroopKit.pay(m.role,m.issued(c));
        return n;
    }
    private static void fitting(){
        var c=camp();var a=c.roster.get(c,1);var b=c.roster.get(c,2);
        check(a.fitting()==FOLLOW&&!a.issued(c)&&c.wages()==3,"legacy regular");
        check(!block(c,a,ISSUE).isEmpty()&&preview(c,a,ISSUE),"missing sample");
        post(c,a,ISSUE);
        check(!a.issued(c)&&c.xp==240&&c.gold==640&&!c.company.owns(0),"free contract");
        post(c,a,PLAIN);
        c.command("issue",0,1);
        check(!a.issued(c)&&b.issued(c)&&ComradeLook.equipped(c,1)&&!ComradeLook.equipped(c,0)&&
            c.company.extra(c)==2&&c.company.defaultPaid(c,0)==2&&c.company.paid(c,0)==3&&
            c.wages()==5&&c.wages()==raw(c),"one levy follows custom orders");
        check(c.company.equipped(c,0,1)==0&&c.company.equipped(c,0,2)==1,"limited escort hand");
        int fee=c.gold,xp=c.xp;
        int stale=ticket(c,a,ISSUE),before=a.revision();
        c.command("soldier",b.id,stale);c.command("soldier",a.id,stale^3);
        c.command("soldier",a.id,-1);c.command("soldier",Integer.MAX_VALUE,stale);
        check(a.revision()==before&&b.fitting()==FOLLOW,"stale identity");
        c.command("issue",0,0);c.command("soldier",a.id,stale);
        check(a.fitting()==PLAIN&&!a.issued(c)&&c.wages()==3,"default changed before signature");
        post(c,a,ISSUE);post(c,b,PLAIN);
        check(a.issued(c)&&!b.issued(c)&&c.wages()==4,"failed deployment");
        c.command("issue",0,1);
        check(a.issued(c)&&!b.issued(c)&&c.wages()==5&&c.company.individual(c,0)==2,"global clobber");
        c.command("issue",0,0);post(c,b,FOLLOW);
        post(c,a,FOLLOW);post(c,a,FOLLOW);
        check(c.wages()==3&&c.gold==fee&&c.xp==xp&&c.company.individual(c,0)==0,"double payment");
    }
    private static void promote(){
        var c=camp();var m=c.roster.get(c,1);
        int wish=TroopKit.wish(m),pay=c.trainingPrice(wish),xp=XP[wish],fame=c.renown,spirit=c.morale;
        String name=m.name;int face=m.visage(c),count=c.count();
        int stamp=ticket(c,m,training(wish));post(c,m,training(wish));
        check(m.role==wish&&m.promoted==c.day()&&c.roll.cohort.role[0]==wish&&c.trained==1&&c.morale==spirit+3&&
            c.gold==640-pay&&c.xp==240-xp&&c.count()==count,"real promotion and wish");
        int next=wish==1?3:1;
        post(c,m,training(next));check(m.role==wish,"green retrain");
        m.fights=3;m.kills=2;m.together=3;m.lastBattle=c.day();c.battles=3;
        int group=Lineup.group(m.role);
        c.command("lineup",m.id,c.lineup.ticket(group,Lineup.HOLD));
        post(c,m,training(next));
        check(m.role==wish&&leader(c,m)==group,"reassigned a commissioned captain");
        c.command("lineup",0,c.lineup.ticket(group,Lineup.HOLD));
        check(leader(c,m)==0,"uncommission");
        c.company.contracts=15;c.company.issued=1<<next;post(c,m,ISSUE);
        int spare=c.xp,silver=c.gold;
        c.gold=0;post(c,m,training(next));check(c.gold==0&&m.role==wish,"training without purse");
        c.gold=silver;c.xp=0;post(c,m,training(next));check(m.role==wish&&c.gold==silver,"training without xp");
        c.xp=spare;c.domain.siege=1;post(c,m,training(next));post(c,m,PLAIN);
        check(m.role==wish&&m.fitting()==ISSUE,"training in a siege");c.domain.siege=-1;
        int previous=ticket(c,m,training(next));c.gold++;
        c.command("soldier",m.id,previous);check(m.role==wish,"changed balance");
        c.gold--;int wages=wages(c,m,training(next));
        post(c,m,training(next));c.command("soldier",m.id,stamp);
        check(m.role==next&&m.previousRole()==wish&&m.transferred()==c.day()&&m.fitting()==FOLLOW&&
            m.issued(c)&&c.roll.cohort.role[0]==next&&ComradeLook.role(c,0)==next&&
            c.roster.get(c,m.id)==m&&m.name.equals(name)&&m.visage(c)==face&&m.fights==3&&m.kills==2&&
            c.count()==count&&c.trained==1&&c.morale==spirit+3&&c.renown==fame&&c.battles==3&&
            c.xp==spare-XP[next]&&c.gold==silver-c.trainingPrice(next)&&wages==c.wages()&&raw(c)==c.wages()&&
            c.roster.valid(c),"retraining repeats honour or costs");
        post(c,m,training(next));check(c.gold==silver-c.trainingPrice(next),"trained same target twice");
        if(m.role!=3)post(c,m,training(3));
        c.cargo[0]=c.capacity();int cash=c.gold;
        post(c,m,training(2));
        check(m.role==3&&c.gold==cash&&loadChange(m,training(2))==-TroopKit.HORSE_LOAD,"silent overload");
        c.cargo[0]=1;post(c,m,training(2));post(c,m,training(1));
        check(m.role==1&&m.promoted==1&&m.fights==3&&m.kills==2&&c.trained==1&&c.morale==spirit+3,
            "retraining farm");
    }
    private static void hospital(){
        var c=camp();c.company.contracts=15;
        c.roster.recruit(c,0,2,1,"征兵");
        var named=c.roster.get(c,2);var ordinary=c.roster.get(c,4);
        post(c,named,ISSUE);post(c,ordinary,ISSUE);
        int old=ticket(c,ordinary,PLAIN),pay=c.wages();
        int[] injury={named.id,ordinary.id};
        c.roster.field(injury,injury,null);c.roll.operationLoss(c,true,new int[]{2,0,0,0},2);
        check(named.status==WOUNDED&&ordinary.status==WOUNDED&&named.issued(c)&&ordinary.issued(c)&&
            c.wages()==pay-2&&c.wages()==raw(c)&&c.company.extra(c)==0&&c.company.defaultPaid(c,0)==3&&
            c.company.restoredPay(c,Company.BULK,1)==2&&c.company.restoredPay(c,Company.PATIENT,4)==2,"wrong injury pay");
        post(c,named,PLAIN);post(c,ordinary,FOLLOW);
        c.command("issue",0,1);
        check(c.wages()==raw(c)&&ordinary.issued(c)&&named.issued(c)&&c.wages()==8,"changed paid exception");
        c.command("issue",0,0);c.command("treat",0,0);c.command("soldier",ordinary.id,old);
        check(ordinary.status==READY&&ordinary.issued(c)&&c.wages()==pay&&c.company.restored==1&&
            ordinary.returns==1&&named.status==WOUNDED&&c.wages()==raw(c),"ordinary recovery or stale quote");
        c.time=PER_DAY*c.roll.cohort.until[1];c.roll.cohort.day(c);
        check(named.status==READY&&named.issued(c)&&c.wages()==pay&&c.company.extra(c)==2&&c.roster.valid(c),"named recovery");
    }
    private static void postAndDesert(){
        var c=camp();c.company.contracts=15;
        var site=c.sites.get(1);int former=site.lord;site.lord=Dominion.HOLDER;
        c.roster.recruit(c,0,1,1,"征兵");
        Man m=c.roster.get(c,4);post(c,m,ISSUE);
        int cost=c.wages();int archive=ticket(c,m,PLAIN);
        c.command("post",m.id,1);check(m.status==POSTED&&!m.issued(c)&&m.fitting()==FOLLOW&&c.wages()==cost-2&&
            c.company.extra(c)==0&&c.roster.valid(c),"garrison duplicated kit");
        post(c,m,ISSUE);check(!m.issued(c),"issued field gear to watch");
        c.command("post",m.id,-1);c.command("soldier",m.id,archive);
        check(m.status==READY&&m.id==4&&m.fitting()==FOLLOW&&!m.issued(c)&&c.wages()==cost-1,"recall kept duplicate");
        site.lord=former;
        post(c,m,ISSUE);c.gold=c.wages()-1;c.morale=25;
        c.time=PER_DAY-1;c.spendHours(1);
        check(c.gold==0&&c.morale<20&&m.status==LEFT&&m.uniformIssued()&&m.hasUniform()&&c.wages()==3&&
            c.company.extra(c)==0&&c.roster.valid(c),"underpaid soldier or archive · "+c.gold+"/"+c.morale+
                "/"+m.status+"/"+m.uniformIssued()+"/"+c.wages()+" · "+c.message);
        c.roster.recruit(c,0,1,1,"征兵");
        Man successor=c.roster.get(c,5);post(c,m,ISSUE);
        check(successor!=null&&successor.fitting()==FOLLOW&&!successor.issued(c)&&m.uniformIssued()&&
            c.wages()==4&&c.company.owns(0),"a replacement inherited an exception");
    }
    private static void mixedArms(){
        var c=camp();
        for(int r=0;r<4;r++)c.roster.recruit(c,r,3,1,"征兵");
        c.company.contracts=15;
        for(int mask=0;mask<16;mask++){
            c.company.issued=mask;
            for(Man m:c.roster.people(c))post(c,m,(mask+m.id)%3);
            int total=0;
            for(int role=0;role<4;role++){
                int issued=0;
                for(int seat=0;seat<c.troops[role];seat++){
                    var slot=ComradeLook.slot(c,role,seat);
                    var m=c.roster.get(c,slot.number());
                    boolean on=m.fitting()==FOLLOW?c.company.uses(role):m.fitting()==ISSUE;
                    if(on)issued++;
                    check(m.issued(c)==on&&c.company.equipped(c,role,seat+1)==issued,
                        "detachments use defaults instead of actual seats");
                }
                total+=issued;
                int waiting=c.company.defaultPaid(c,role);
                int before=c.wages();
                boolean prior=c.company.uses(role);
                c.command("issue",role,prior?0:1);
                check(c.wages()==before+(prior?-waiting:waiting),"wrong number following arm order");
                c.command("issue",role,prior?1:0);
            }
            check(c.company.extra(c)==total&&c.wages()==raw(c),"command/pay disagrees with crew");
        }
        int personal=c.company.extra(c),before=c.wages();
        for(int role=0;role<4;role++)for(int n=0;n<2;n++){
            int i=c.troops[role]-1;
            c.roster.wound(c,role,i);c.troops[role]--;c.company.wounded[role]++;
        }
        check(c.company.injured()==8&&raw(c)==c.wages(),"ordinary patients paid");
        c.gold=100;
        for(int n:new int[]{3,2,3}){
            int projected=c.wagesWith(c.company.restoredPay(c,Company.BULK,n));
            c.command("ward",n,c.company.wardTicket(c,Company.BULK,n));
            check(c.wages()==projected&&c.wages()==raw(c),"mixed release wage");
        }
        check(c.company.extra(c)==personal&&c.wages()==before&&c.gold==28&&c.roster.valid(c),
            "treatment dropped a mixed order");
    }
    private static void saves()throws Exception{
        Object gson;
        try{gson=Class.forName("com.google.gson.Gson").getConstructor().newInstance();}
        catch(ClassNotFoundException unavailable){return;}
        var writer=gson.getClass().getMethod("toJson",Object.class);
        var reader=gson.getClass().getMethod("fromJson",String.class,Class.class);
        var c=camp();c.company.contracts=15;c.company.issued=1;
        var m=c.roster.get(c,1);post(c,m,PLAIN);int old=ticket(c,m,FOLLOW);
        String json=(String)writer.invoke(gson,c);
        var restored=(Campaign)reader.invoke(gson,json,Campaign.class);loads++;
        check(restored.roster.valid(restored)&&restored.roster.get(restored,1).fitting()==PLAIN&&restored.wages()==5&&
            ticket(restored,restored.roster.get(restored,1),FOLLOW)==old,"lost fitting");
        String legacy=json.replaceAll("\"(?:fitting|orderNumber|former|transferDay)\":-?[0-9]+,","");
        check(!legacy.contains("\"fitting\"")&&!legacy.contains("\"transferDay\""),"fixture");
        var migrated=(Campaign)reader.invoke(gson,legacy,Campaign.class);loads++;
        check(migrated.roster.valid(migrated)&&migrated.roster.get(migrated,1).fitting()==FOLLOW&&migrated.wages()==6,
            "missing old assignment defaults");
    }
    public static void main(String[]args)throws Exception{
        fitting();promote();hospital();postAndDesert();mixedArms();saves();
        System.out.println("BARRACKS_OK checks="+checks+" loads="+loads);
    }
}
