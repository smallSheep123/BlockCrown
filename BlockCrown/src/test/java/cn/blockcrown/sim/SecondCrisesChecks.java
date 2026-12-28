package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.FieldMission.*;

/** Exercises the public council packets, moving-party callbacks and actual
 * limited wars. No private incident state is populated by the fixtures. */
public final class SecondCrisesChecks {
    private static final int[] SITE={24,14,39,11},A={4,3,5,3},B={1,7,6,0};
    private static int tests;
    private static void check(boolean test,String hint){
        tests++;
        if(!test)throw new AssertionError(hint);
    }
    private static SecondCrises y(Campaign c){return c.compact.congress.crises;}
    private static void visit(Campaign c,int site){
        var s=c.sites.get(site);c.x=s.x;c.y=s.y;c.here=site;
        c.compact.congress.arrived(c);
    }
    private static void date(Campaign c,int day){
        c.time=(day-1)*Campaign.PER_DAY+60;y(c).day(c);
    }
    private static void week(Campaign c,int week){
        date(c,1+7*(week-1));y(c).week(c,true);
    }
    private static Campaign world(int i){
        Campaign c=new Campaign();c.seed=c.random=143748L;
        Realm.populate(c);Dominion.init(c);
        c.gold=1000;c.troops[0]=8;
        c.war.peace(c,0,2,112);
        c.war.relate(A[i],B[i],-45);
        if(i==1)c.war.nations[3].food=25;
        if(i==2)c.war.nations[5].food=20;
        visit(c,SITE[i]);
        return c;
    }
    private static Campaign open(int i){
        Campaign c=world(i);week(c,4);
        check(y(c).attention(c)&&Council.page(c,640+i)!=null,"not present "+i);
        return c;
    }
    private static Stories.Option offer(Campaign c,int i,int act){
        var page=Council.page(c,640+i);
        for(var o:page.options())if((o.packet()&31)==act)return o;
        throw new AssertionError("missing "+i+" "+act+" "+Arrays.toString(page.options()));
    }
    private static void pick(Campaign c,int i,int act){
        var o=offer(c,i,act);check(o.available(),"locked "+i+"/"+act+" "+o.blocked());
        c.command("council",640+i,o.packet());
        int cash=c.gold,standing=c.renown,paid=c.compact.kept,serial=c.mission.serial;
        c.command("council",640+i,o.packet());
        check(c.gold==cash&&c.renown==standing&&c.compact.kept==paid&&serial==c.mission.serial,"replayed ticket");
        check(y(c).valid(c),"invalid after "+i+"/"+act);
    }
    private static void field(Campaign c,int i,int act,int outcome){
        pick(c,i,act);
        var m=c.mission;int action=m.action;
        check(m.valid(c)&&m.active()&&m.action>=1000,"field not active");
        m.settle(c,outcome,0,false,new int[4],0);
        int cash=c.gold,fame=c.renown;
        y(c).result(c,action,SUCCESS);
        check(!m.active()&&m.valid(c)&&c.gold==cash&&c.renown==fame&&y(c).valid(c),"field replay");
    }
    private static void schedule(){
        Campaign c=world(0);
        week(c,3);check(!y(c).attention(c),"early");
        date(c,22);y(c).week(c,false);
        check(Council.page(c,640)==null,"coalition ignored");
        c.sites.get(24).faction=2;c.sites.get(11).faction=5;
        week(c,5);check(Council.page(c,640)==null,"detached objective");
        c.sites.get(24).faction=4;c.war.nations[1].policy=WarCouncil.PEACE;
        week(c,6);check(Council.page(c,640)==null,"seeking peace");
        c.war.nations[1].policy=WarCouncil.REST;
        c.war.peace(c,4,1,7);week(c,7);
        check(Council.page(c,640)!=null,"exact truce boundary");
        c=world(1);c.war.relate(4,1,-45);visit(c,24);week(c,4);
        check(Council.page(c,640)!=null&&Council.page(c,641)==null,"tie");
        c.renown=200;pick(c,0,2);
        visit(c,14);week(c,6);check(Council.page(c,641)==null,"three-week gap");
        week(c,7);check(Council.page(c,641)!=null,"second event");
        date(c,c.day()+6);check(!y(c).limited(3,7),"early default");
        date(c,c.day()+1);check(y(c).limited(3,7),"missing default");
    }
    private static void war(){
        for(int i=0;i<4;i++)for(int score:new int[]{-20,-19,0,19,20}){
            Campaign c=world(i);visit(c,0);week(c,4);
            int a=A[i],b=B[i],site=SITE[i];
            check(y(c).limited(a,b)&&y(c).limited(b,a)&&c.domain.hostile(a,b),"no limited war "+i);
            check(c.war.palmRoad==(i==2),"route outside Y3");
            c.war.points(a,b,score);
            date(c,77);check(y(c).limited(a,b),"closed early");
            int relation=c.war.relation(a,b);
            date(c,78);check(!y(c).limited(a,b)&&!c.domain.hostile(a,b)&&c.war.truce(a,b)==190,"56 days");
            check(!c.war.palmRoad,"stale link");
            if(i==0){
                check(c.sites.get(17).faction==(score>=20?4:1)&&c.sites.get(24).faction==(score<=-20?1:4),"passes");
            }else{
                int owner=score>=20?a:score<=-20?b:Realm.PLACES[site].side();
                check(c.sites.get(site).faction==owner,"territory "+i+" "+score);
            }
            if(Math.abs(score)<20)check(c.war.relation(a,b)==relation+15,"draw");
            check(y(c).valid(c),"post war");
        }
        for(int i:new int[]{0,3}){
            Campaign c=world(i);
            int a=A[i],b=B[i];
            check(c.war.declare(c,a,b),"X2 declaration");
            c.war.points(a,b,12);y(c).secondFront(c,a,b);
            date(c,19);y(c).secondFront(c,b,a);week(c,4);
            check(y(c).limited(a,b)&&c.war.score(a,b)==12&&Council.page(c,640+i).options().length==0,"X2 merge");
            date(c,57);check(!y(c).limited(a,b)&&c.domain.treaties==2,"restarted X2");
        }
    }
    private static void passes(){
        Campaign c=open(0);
        check(!offer(c,0,3).available()&&!offer(c,0,2).available(),"rank");
        field(c,0,1,SUCCESS);check(c.gold==1000&&c.renown==0,"free delivery");
        visit(c,17);visit(c,17);check(c.gold==1060&&c.renown==4,"escort");
        week(c,11);check(!y(c).attention(c),"delay");
        week(c,12);check(y(c).attention(c)&&Arrays.stream(Council.page(c,640).options())
            .noneMatch(o->(o.packet()&15)==1),"unlimited escort");
        c=open(0);field(c,0,1,WITHDRAW);check(y(c).limited(1,4),"withdrawal");
        c=open(0);pick(c,0,17);y(c).battle(c,c.parties.get(0),false);
        check(y(c).limited(4,1),"on-road defeat");
        c=open(0);c.renown=40;pick(c,0,2);
        check(y(c).limited(4,1),"proposal below threshold");
        c.renown=140;date(c,49);check(Council.page(c,640).options().length==0,"retry early");
        date(c,50);pick(c,0,2);check(c.gold==880&&c.compact.kept==1&&!y(c).limited(4,1),"paid proposal");
        c=open(0);c.renown=200;
        var o=offer(c,0,2);c.renown=142;
        c.command("council",640,o.packet());check(c.gold==1000&&c.compact.kept==0,"stale price");
        for(int act:new int[]{3,4})for(int win:new int[]{FAILURE,SUCCESS}){
            c=open(0);c.career.rank=3;field(c,0,act,win);
            int side=act==3?4:1;
            if(win==SUCCESS)check(c.sites.get(act==3?17:24).faction==side,"capture");
            else check(c.war.nations[side].wear==15,"wear");
        }
    }
    private static void salt(){
        Campaign c=open(1);int mood=c.compact.popularity(14);
        pick(c,1,1);visit(c,15);visit(c,15);check(c.renown==0,"same client twice");
        visit(c,42);check(c.renown==4&&c.compact.popularity(14)==mood+10,"salt");
        pick(c,1,2);check(c.gold==760,"market fee");
        int silver=c.war.nations[7].treasury;
        week(c,5);week(c,5);check(c.war.nations[3].food==27&&c.war.nations[7].treasury==silver+12,"market");
        c=open(1);c.career.realm=3;c.career.rank=5;pick(c,1,3);
        date(c,28);check(c.career.merit==0,"early guard");
        date(c,29);check(c.career.merit==8,"guard");
        c=open(1);c.career.realm=3;c.career.rank=5;pick(c,1,3);
        y(c).battle(c,c.parties.get(0),false);check(c.sites.get(14).faction==7,"routed");
        c=open(1);c.compact.localAid(c,14,-100);check(!offer(c,1,5).available(),"popularity");
        c.compact.localAid(c,14,60);pick(c,1,5);check(c.sites.get(14).faction==7&&c.compact.standing[3]==-15,"annex");
        c=open(1);c.career.realm=Dominion.CROWN;c.career.rank=7;c.sites.get(0).faction=Dominion.CROWN;
        c.compact.localAid(c,14,100);pick(c,1,6);check(c.sites.get(14).faction==Dominion.CROWN,"own crown");
    }
    private static void grain(){
        Campaign c=open(2);
        check((WarRoutes.links(c,35)&(1L<<39))!=0,"port disconnected");
        c.gold=239;check(!offer(c,2,1).available(),"underfunded");
        c.gold=240;pick(c,2,1);
        check(c.gold==0&&c.war.nations[5].food==30&&c.war.nations[6].food==90&&c.compact.kept==1,"fulfil");
        check((WarRoutes.links(c,35)&(1L<<39))==0,"temporary link stayed");
        week(c,5);week(c,6);check(c.war.nations[5].food==33&&c.war.nations[6].food==93,"rounding");
        c=open(2);field(c,2,2,SUCCESS);visit(c,37);check(c.renown==0,"wrong capital");
        visit(c,30);check(c.renown==5&&c.war.nations[5].food==40&&!c.war.palmRoad,"grain");
        c=open(2);c.career.rank=3;field(c,2,4,SUCCESS);
        check(c.gold==1120&&c.compact.broken==1&&c.compact.profit==1&&c.compact.standing[6]==-10&&y(c).limited(5,6),"seized");
        c=open(2);c.career.rank=3;pick(c,2,19);check(c.cargo[1]==40&&c.gold==1000,"wheat payout");
        c.compact.congress.treaty(c);check(!c.war.palmRoad&&!y(c).limited(5,6)&&!c.domain.hostile(5,6),"pact");
    }
    private static void debt(){
        Campaign c=open(3);int grain=c.war.nations[0].food;
        pick(c,3,1);pick(c,3,4);visit(c,0);check(!offer(c,3,5).available(),"remote mill");
        visit(c,11);date(c,28);pick(c,3,5);check(c.renown==5&&c.war.nations[0].food==grain-5,"ledger");
        c=open(3);pick(c,3,1);pick(c,3,5);date(c,29);check(y(c).limited(3,0),"late proof");
        c=open(3);pick(c,3,2);check(c.gold==880&&c.compact.standing[0]==8,"pay");
        for(int outcome:new int[]{WITHDRAW,FAILURE,SUCCESS}){
            c=open(3);c.career.rank=3;c.career.realm=0;field(c,3,3,outcome);
            check(y(c).limited(0,3)&&c.war.score(0,3)==(outcome==SUCCESS?10:-10),"armed refusal");
        }
    }
    private static Campaign coalition(int attacker){
        Campaign c=Campaign.create(143748L);
        int other=3-attacker,site=attacker==3?13:15;
        check(c.domain.hostile(0,2)&&c.war.declare(c,attacker,other),"X2 start");
        c.war.claim(attacker,other,site);
        c.war.points(attacker,other,12);
        y(c).secondFront(c,attacker,other);
        check(c.war.goal(attacker,other)==site&&c.war.goal(0,3)!=11,"X2 target overwritten");
        check(c.war.score(attacker,other)==12&&y(c).valid(c),"X2 score lost");
        return c;
    }
    private static void millFront(){
        Campaign c=coalition(3);
        check(y(c).limited(3,0),"debt not used by invading side");
        c=coalition(0);
        check(!y(c).limited(0,3)&&Council.page(c,643)==null,"reverse war started Y4");
        c.war.pause(c,0,2,28);date(c,5);
        check(!y(c).limited(0,3)&&c.war.goal(0,3)==15,"suspension treated as peace");
        c.war.cede(c,11,2);c.war.peace(c,0,2,112);date(c,6);
        check(!y(c).limited(0,3),"foreign mill");
        c.war.cede(c,11,0);date(c,7);
        check(y(c).limited(0,3)&&c.war.goal(0,3)==15&&c.war.score(0,3)==12,"no delayed merger");
        check(c.domain.treaties==1&&c.domain.hostile(0,3),"created a duplicate war");
        date(c,62);check(y(c).limited(0,3),"ended before eight weeks");
        date(c,63);check(!y(c).limited(0,3)&&c.domain.treaties==2,"did not settle once");
        c=coalition(0);c.war.peace(c,2,0,112);
        check(y(c).limited(0,3)&&c.war.goal(0,3)==15,"W1 peace not merged");
        c=coalition(0);c.war.peace(c,0,3,112);c.war.peace(c,2,0,112);date(c,2);
        check(!y(c).limited(0,3)&&Council.page(c,643)==null,"revived a closed X2");
    }
    private static void saves() throws ReflectiveOperationException {
        try{
            Class<?> gson=Class.forName("com.google.gson.Gson");
            var codec=gson.getConstructor().newInstance();
            var write=gson.getMethod("toJson",Object.class);var read=gson.getMethod("fromJson",String.class,Class.class);
            Campaign pending=(Campaign)read.invoke(codec,write.invoke(codec,coalition(0)),Campaign.class);
            pending.war.peace(pending,0,2,112);
            check(y(pending).limited(0,3)&&pending.war.goal(0,3)==15,"lost X2 on reload");
            Campaign c=open(2);pick(c,2,2);
            for(int step=0;step<3;step++){
                Campaign copy=(Campaign)read.invoke(codec,write.invoke(codec,c),Campaign.class);
                check(y(copy).valid(copy),"invalid save "+step);
                int n=step;
                for(Campaign run:new Campaign[]{c,copy}){
                    if(n==0)run.mission.settle(run,SUCCESS,1,false,new int[4],0);
                    else if(n==1){visit(run,30);week(run,5);}
                    else week(run,6);
                }
                check(write.invoke(codec,c).equals(write.invoke(codec,copy)),"changed after reload "+step);
            }
        }catch(ClassNotFoundException absent){System.out.println("Second crises saves skipped (Gson unavailable)");}
    }
    public static void main(String[] args)throws ReflectiveOperationException{
        schedule();war();passes();salt();grain();debt();millFront();saves();
        System.out.println("Second crises checks passed "+tests);
    }
}
