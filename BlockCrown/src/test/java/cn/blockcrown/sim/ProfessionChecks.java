package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Professions.*;
import static cn.blockcrown.sim.SiegeTrain.*;
import static cn.blockcrown.sim.Relations.*;
import static cn.blockcrown.sim.Negotiation.*;

public final class ProfessionChecks {
    private static int checks,saves;
    private static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
    private static Campaign fresh(){
        Campaign c=Campaign.create(143748L);
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        c.renown=72;c.gold=1800;c.xp=47;
        c.cargo[0]=20;c.cargo[2]=16;c.cargo[5]=5;
        return c;
    }
    private static Campaign reload(Campaign c)throws Exception{
        check(c.professions.valid(c),"invalid before reload");
        try{
            Class<?> type=Class.forName("com.google.gson.Gson");
            Object gson=type.getConstructor().newInstance();
            var write=type.getMethod("toJson",Object.class);
            var read=type.getMethod("fromJson",String.class,Class.class);
            String json=(String)write.invoke(gson,c);
            Campaign d=(Campaign)read.invoke(gson,json,Campaign.class);
            check(d.professions.valid(d)&&json.equals(write.invoke(gson,d)),"bad round trip");
            saves++;return d;
        }catch(ClassNotFoundException e){return c;}
    }
    private static void action(Campaign c,int i){
        var p=c.professions;
        switch(i){
            case TRADE->p.sold(c,TURNOVER);
            case HEALING->p.healed(c,1,true);
            case WORKS->p.made(c,LADDERS);
            case PARLEY->p.negotiated(c,false,FACE);
        }
    }
    private static void train(Campaign c,int i,int n){
        while(c.professions.points(i)<n){
            if(c.professions.today(c,i)==DAY_MAX)c.time+=PER_DAY;
            action(c,i);
        }
    }
    private static Campaign ready(int i,int pick)throws Exception{
        var c=fresh();train(c,i,20);var p=c.professions;
        check(p.ready(i)&&p.available()&&p.level(i)==2,"not ready");
        int packet=p.ticket(i,pick),x=c.xp,g=c.gold;
        c.command("profession",i+1,packet);
        c.command("profession",i,c.talents.ticket(i,pick));
        c.command("profession",i,-1);
        c.domain.siege=1;c.command("profession",i,packet);c.domain.siege=-1;
        c.encounter=0;c.command("profession",i,packet);c.encounter=-1;
        check(p.ready(i),"invalid ticket selected a path");
        c=reload(c);
        c.command("profession",i,packet);
        c.command("profession",i,packet);
        c.command("profession",i,packet^3);
        check(c.professions.selected(i)==pick&&!c.professions.ready(i)&&
            c.xp==x&&c.gold==g&&c.talents.selected(i)==0,"double charge or changed mind");
        return reload(c);
    }
    private static void allPaths()throws Exception{
        for(int mask=0;mask<16;mask++){
            var c=fresh();
            for(int i=0;i<4;i++){
                var p=c.professions;
                for(int a=0;a<18;a++)action(c,i);
                check(p.points(i)==DAY_MAX&&p.today(c,i)==DAY_MAX&&p.level(i)==0,"day cap");
                c=reload(c);p=c.professions;
                action(c,i);check(p.points(i)==DAY_MAX,"reload reset");
                int pick=1+(mask>>i&1);
                train(c,i,20);int stamp=p.ticket(i,pick);
                train(c,i,42);c.command("profession",i,stamp);
                check(p.ready(i)&&p.ticket(i,pick)!=stamp,"stale at new level");
                c.command("profession",i,p.ticket(i,pick));train(c,i,72);c.time+=PER_DAY;action(c,i);
                check(p.level(i)==4&&p.points(i)==72&&p.selected(i)==pick&&p.today(c,i)==0,"past cap");
                c=reload(c);
            }
            check(!c.professions.available()&&c.professions.pack()==((mask&1)==0?16:8),"packs");
            check(c.professions.doctor()==((mask&2)==0?3:5),"fee");
            check(c.professions.hours(0)==((mask&4)==0?4:6),"time");
            check(c.professions.influence(false)==((mask&8)==0?4:8),"influence");
        }
    }
    private static void commerce()throws Exception{
        var c=fresh();var m=c.sites.get(1);int g=c.gold;
        c.cargo[1]=20;m.cash=0;c.command("sell",1,10);
        check(c.gold==g&&c.professions.remainder()==0&&c.professions.points(TRADE)==0,"empty sale");
        m.cash=800;int cost=m.sell(1);c.command("sell",1,1);
        check(c.gold==g+cost&&c.professions.points(TRADE)==cost/TURNOVER&&c.professions.remainder()==cost%TURNOVER,"quoted sale");
        int p=c.professions.points(TRADE);c.command("buy",1,1);
        check(c.professions.points(TRADE)==p&&c.professions.remainder()==cost%TURNOVER,"buying gave credit");
        c=fresh();c.professions.sold(c,19);c=reload(c);c.professions.sold(c,21);
        check(c.professions.points(TRADE)==2&&c.professions.remainder()==0,"sale split");
        c.professions.sold(c,Integer.MAX_VALUE);
        check(c.professions.points(TRADE)==6&&c.professions.remainder()==0,"turnover overflow");
        for(int pick=1;pick<=2;pick++){
            int base=fresh().capacity();
            c=ready(TRADE,pick);
            check(c.capacity()==base+4+(pick==1?8:0),"capacity");
            for(int cost0=4;cost0<=200;cost0++)check(c.professions.hire(cost0)==(pick==1?cost0:cost0-cost0/4),"freight");
        }
    }
    private static void wounded(Campaign c,int n){
        c.troops[0]+=n;
        for(int j=0;j<n;j++){
            int seat=c.troops[0]-1;
            check(c.roster.slot(c,0,seat).member<0,"companion");
            c.roster.wound(c,0,seat);c.troops[0]--;c.company.wounded[0]++;
        }
    }
    private static void medicine()throws Exception{
        var c=fresh();wounded(c,7);c.company.day(c,false);
        check(c.professions.points(HEALING)==0,"unfed");
        c.company.day(c,true);
        check(c.professions.points(HEALING)==6&&c.company.injured()==3,"weekly tent");
        c.time+=PER_DAY;
        int cash=c.gold,due=c.sites.get(c.here).cash;
        int pkt=c.company.wardTicket(c,Company.BULK,3);
        c.command("ward",3,pkt);c.command("ward",3,pkt);
        check(c.professions.level(HEALING)==1&&c.gold==cash-27&&c.sites.get(c.here).cash==due+27,"retroactive rebate");
        for(int pick=1;pick<=2;pick++){
            c=ready(HEALING,pick);wounded(c,8);
            check(c.company.recovery(c)==(pick==1?4:5),"field coverage");
            int rate=pick==1?5:7;c.gold=rate*3+1;
            check(c.company.available(c,Company.BULK)==3,"affordable");
            c.command("treat",0,0);check(c.gold==1&&c.company.injured()==5,"real cost");
        }
    }
    private static Campaign fortress(Campaign c){
        c.career.realm=0;c.career.rank=6;c.sites.get(1).lord=Dominion.HOLDER;
        c.sites.get(1).wall=41;
        return c;
    }
    private static void works()throws Exception{
        for(int pick=1;pick<=2;pick++){
            for(int kit:new int[]{0,ENGINE,LADDERS,POTS}){
                var c=ready(WORKS,pick);
                c.troops=new int[]{18,0,0,0};c.command("invest",0,0);
                int silver=c.gold,t=c.time,base=kit==0?85:SiegeTrain.silver(kit);
                if(kit==0)c.command("ram",1,0);else c.command("siegeTrain",kit,3);
                int hours=(kit==0?6:SiegeTrain.hours(kit))-(pick==2?0:kit<=1?2:1);
                check(c.gold==silver-base+base/10&&c.waitUntil==t+PER_HOUR*hours,"order "+kit);
                c=reload(c);c.time=t+PER_HOUR*hours-1;c.domain.maintain(c);
                check(c.professions.points(WORKS)==20,"premature completion "+kit);
                c.time++;c.domain.maintain(c);c.domain.maintain(c);
                check(c.professions.points(WORKS)==(kit<=1?24:22)&&(kit==0?c.domain.ram==2:c.domain.siegeTrain.has(kit)),"build "+kit);
            }
            var c=fortress(ready(WORKS,pick));
            c.command("siegeTrain",REPAIR,3);c=reload(c);
            c.time+=PER_HOUR*2;c.domain.maintain(c);
            check(c.sites.get(1).wall==(pick==1?41:81),"wall ready");
            c.time+=PER_HOUR*2;c.domain.maintain(c);
            check(c.sites.get(1).wall==(pick==1?66:81)&&c.professions.points(WORKS)==22,"repair effect");
            c=fortress(ready(WORKS,pick));c.command("siegeTrain",MAGAZINE,3);c.command("siegeTrain",MAGAZINE,3);
            check(c.professions.points(WORKS)==22,"duplicate");
        }
        var c=fortress(fresh());c.command("siegeTrain",REPAIR,3);c.sites.get(1).faction=1;c.domain.maintain(c);
        check(c.professions.points(WORKS)==0&&c.domain.siegeTrain.workSite()<0,"lost job");
    }
    private static void parley()throws Exception{
        for(int pick=0;pick<=2;pick++){
            var c=pick==0?fresh():ready(PARLEY,pick);
            var p=Dominion.lord(c,2);c.career.realm=p.faction;c.career.rank=3;
            c.audience.bonds[2].trust=14;p.x=c.x;p.y=c.y;p.count=17;
            c.war.nations[1].treasury=480;
            int a=Negotiation.score(c,p,LOAN,FRIEND,FACE),b=Negotiation.score(c,p,LOAN,FRIEND,LETTER);
            check(a-b==(pick==1?4:pick==2?-4:0)&&b==Negotiation.score(c,p,LOAN,FRIEND,ENEMY),"voice");
            int prior=c.professions.points(PARLEY);
            ServiceSteps.pick(c,802,LOAN);ServiceSteps.pick(c,802,LEAVE);
            check(c.professions.points(PARLEY)==prior,"left");
            ServiceSteps.pick(c,802,LOAN);
            int offer=ServiceSteps.choice(c,802,REASON_START+FRIEND).packet();
            c.command("council",802,offer);c.command("council",802,offer);
            check(c.professions.points(PARLEY)==prior+4&&c.relations.debt(2)==240,"signed");
            reload(c);
        }
    }
    private static void voices()throws Exception{
        for(int kit=0;kit<=6;kit++){
            Campaign c=fresh();train(c,WORKS,18);c.time+=PER_DAY;
            int what=Math.min(5,kit);
            c.professions.made(c,what,kit==6?0:1);
            var first=c.chronicle.pages.get(0);
            String line=first.answer;
            check(line.contains(new String[]{"梁","梁","踏档","塞上布也不漏油","分开放","没干",c.sites.get(0).name}[kit]),"wrong object "+line);
            c=reload(c);c.professions.made(c,what,1);
            check(c.chronicle.pages.get(0).answer.equals(line),"said twice");
        }
        for(int actor=0;actor<3;actor++)for(int channel:new int[]{FACE,LETTER,ENEMY})for(boolean won:new boolean[]{false,true}){
            Campaign c=fresh();train(c,PARLEY,19);c.time+=PER_DAY;
            if(actor>0){c.roll.cohort.status[2]=Cohort.HOME;c.troops[0]=actor==1?2:0;}
            c.professions.negotiated(c,won,channel);
            String line=c.chronicle.pages.get(0).answer;
            check(line.startsWith(actor==0?"小杵":channel!=FACE?"驿使":actor==1?"文书":"门口的卫兵"),"witness "+line);
            c=reload(c);c.command("profession",PARLEY,c.professions.ticket(PARLEY,channel==FACE?1:2));
            String reply=c.chronicle.pages.get(0).answer;
            check(actor==2?reply.isEmpty():reply.startsWith(actor==1?"文书":"小杵"),"scribe "+reply);
        }
        Campaign c=fresh();train(c,TRADE,19);
        check(c.professions.askMerchant(c,c.here).isEmpty(),"too early");
        c.professions.sold(c,20);
        check(c.chronicle.pages.get(0).answer.isEmpty()&&!c.professions.knowsMerchant(),"merchant spoke on the road");
        String a=c.professions.askMerchant(c,c.here);
        check(a.contains("价钱还按老规矩算")&&c.professions.knowsMerchant(),"missing merchant");
        c=reload(c);check(c.professions.askMerchant(c,c.here).isEmpty(),"merchant twice");
        c=fresh();train(c,HEALING,19);c.professions.healed(c,1,false);
        check(c.chronicle.pages.get(0).answer.contains("胳膊已经能抬")&&!c.chronicle.pages.get(0).answer.contains("隔壁"),"last patient");
    }
    private static void witnesses()throws Exception{
        for(int i=0;i<4;i++)for(int pick=1;pick<=2;pick++)for(int mode=0;mode<3;mode++){
            var c=fresh();train(c,i,20);
            if(mode>0)c.here=-1;
            if(mode==2){
                for(int id=0;id<ComradeLook.COUNT;id++){
                    c.roster.named(c,id,Cohort.HOME);
                    c.roll.cohort.status[id]=Cohort.HOME;
                }
                c.troops=new int[4];
            }
            int n=c.chronicle.pages.size(),x=c.xp,g=c.gold,stamp=c.professions.ticket(i,pick);
            c.command("profession",i,stamp);
            c.command("profession",i,stamp);
            c=reload(c);
            var e=c.chronicle.pages.get(0);
            boolean seen=mode==0||mode==1&&(i==PARLEY||i==HEALING&&pick==2);
            check(c.xp==x&&c.gold==g&&c.professions.selected(i)==pick&&c.chronicle.pages.size()==n+1&&
                    e.detail.contains(Professions.name(i,pick)),"skill or receipt lost");
            check(seen?!e.answer.isBlank()&&e.answerRole==Chronicle.WITNESS:e.answer.isEmpty()&&
                    e.answerRole==Chronicle.ORIGINAL,"witness context "+i+"/"+pick+"/"+mode+" "+e.answer);
        }
        var c=fresh();train(c,WORKS,18);c.time+=PER_DAY;
        c.sites.get(c.here).watch=new int[4];
        c.professions.made(c,MAGAZINE,c.here);
        check(c.professions.ready(WORKS)&&c.chronicle.pages.get(0).answer.isEmpty(),"empty garrison");
        c=fresh();train(c,PARLEY,19);c.time+=PER_DAY;
        c.here=-1;c.troops=new int[4];c.roll.cohort.status[2]=Cohort.HOME;
        c.professions.negotiated(c,true,FACE);
        check(c.professions.ready(PARLEY)&&c.chronicle.pages.get(0).answer.isEmpty(),"gate guard in an open field");
    }
    public static void main(String[] args)throws Exception{
        allPaths();commerce();medicine();works();parley();voices();witnesses();
        System.out.println("PROFESSION_OK checks="+checks+" saves="+saves+" seals=16 careers=4");
    }
}
