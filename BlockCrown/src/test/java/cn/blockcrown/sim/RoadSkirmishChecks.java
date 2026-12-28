package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;

public final class RoadSkirmishChecks {
    private static int checks,loads;
    private static void ok(boolean yes,String step){
        checks++;if(!yes)throw new AssertionError(step);
    }
    private static Campaign reload(Campaign c){loads++;return PersonStoryChecks.reload(c);}
    private static Campaign setup(){
        var c=Campaign.create(143748);
        // Keep real actors and holdings. Put unrelated patrols out of contact.
        for(var p:c.parties){p.inactiveUntil=c.time+4*PER_DAY;p.path.clear();}
        return c;
    }
    private static Party put(Campaign c,int kind,int size){
        Party p=c.parties.stream().filter(a->a.kind==kind&&a.inactiveUntil>c.time&&
            (kind!=1||a.name.equals("荒原马贼"))).findFirst().orElseThrow();
        p.inactiveUntil=0;p.readyAt=c.time+1;p.count=size;p.x=106;p.y=97;
        p.purse=kind==1?17:62;p.camp=-1;
        return p;
    }
    private static void enlist(Campaign c,Party lord){
        c.x=lord.x;c.y=lord.y;c.here=-1;c.career.realm=lord.faction;
        c.command("enrol",c.parties.indexOf(lord),0);
        ok(c.career.attached==c.parties.indexOf(lord),"not attached");
    }
    private static void personal(){
        for(int size:new int[]{1,11,12,13})for(int alternative=0;alternative<3;alternative++){
            Campaign c=setup();
            var band=put(c,1,12);var guard=put(c,2,25);var lord=put(c,NOBLE,size);
            var wagon=put(c,0,6);wagon.freight=5;wagon.good=1;
            int target=c.parties.indexOf(band),lead=c.parties.indexOf(lord),count=c.parties.size();
            enlist(c,lord);
            int money=c.gold,men=c.count(),merit=c.career.merit;
            RoadSkirmish.resolve(c);
            ok(c.encounter==target&&c.paused&&c.career.attached==lead&&c.career.support(c)==size,"attached guard priority "+size);
            RoadSkirmish.resolve(c);
            ok(c.gold==money&&c.count()==men&&c.career.merit==merit&&c.parties.size()==count,"abstract spoils");
            ok(lord.count==size&&lord.purse==62&&guard.count==25&&wagon.freight==5&&band.purse==17&&band.count==12,"double battle");
            c=reload(c);
            ok(c.encounter==target&&c.career.support(c)==size,"detached after load");
            if(alternative==0){
                c.command("flee",0,0);
                ok(c.career.attached<0&&c.encounter<0&&c.parties.get(lead).count==size,"flee changed roster");
                c=reload(c);
                RoadSkirmish.resolve(c);
                ok(c.encounter<0&&c.parties.get(target).count==0,"second decision after escape");
            }else if(alternative==1){
                c.command("auto",0,0);
                ok(c.battles==1&&c.encounter<0,"command failed");
                c.command("auto",0,0);
                ok(c.battles==1,"double settlement");
            }else{
                c.finishBattle(true,new int[4],1,1,null);
                ok(c.parties.get(lead).count==size-1&&c.victories==1&&c.parties.get(target).count==0,"true company losses");
                ok(size==1?c.career.attached<0:c.career.attached==lead,"attached to routed army");
            }
            reload(c);
        }
    }
    private static void encamped(){
        for(boolean joined:new boolean[]{false,true}){
            Campaign c=setup();
            var band=put(c,1,12);var army=put(c,NOBLE,26);
            if(joined)enlist(c,army);
            army.camp=36;
            for(int n=0;n<50;n++)RoadSkirmish.resolve(c);
            ok(army.count==26&&band.count==12&&c.encounter<0,"camp doing patrol work");
            army.camp=-1;
            RoadSkirmish.resolve(c);
            ok(joined?c.encounter==c.parties.indexOf(band):army.count<26&&band.count==0,"no engagement after leaving camp");
        }
    }
    private static void warbands(){
        for(int kind:new int[]{2,NOBLE})for(int size:new int[]{1,4,8,11,12,13,18,24})
            for(int morale:new int[]{10,60,90})for(int run=0;run<6;run++){
                Campaign c=setup();c.random+=run*41;
                var band=put(c,1,12);var p=put(c,kind,size);
                int side=p.faction;var n=c.war.nations[side];n.morale=morale;
                int loss=n.loss,oldScore=c.war.score(side,side^1),victories=c.war.wins(c,side);
                int nameCount=c.parties.size();
                RoadSkirmish.resolve(c);
                ok((p.count>0)!=(band.count>0),"fight left two armies");
                ok(size>4||p.count==0,"one patrol rider beat twelve");
                ok(size<18||p.count>0,"formed force always routed");
                ok(p.count<size&&band.count<12,"unscathed patrol win");
                ok(n.loss==loss+size-p.count&&p.purse+band.purse==79,"casualty or purse mismatch");
                ok(band.denUntil==0&&c.parties.size()==nameCount,"a soldier became freight");
                ok(c.war.score(side,side^1)==oldScore&&c.war.wins(c,side)==victories&&c.battles==0&&c.domain.battles==0,"bandits changed a war");
                int balance=p.count+band.count;
                RoadSkirmish.resolve(c);
                ok(balance==p.count+band.count,"repeat loss");
                if(run==0)reload(c);
            }
    }
    private static void caravans(){
        Campaign c=setup();
        var cart=put(c,0,4);var band=put(c,1,12);
        cart.good=1;cart.freight=3;
        band.denUntil=c.time+PER_DAY;RoadSkirmish.resolve(c);
        ok(cart.count==4&&cart.purse==62&&band.purse==17&&cart.freight==3,"resting camp seized a cart");
        band.denUntil=0;
        var patrol=put(c,2,15);
        RoadSkirmish.resolve(c);
        ok(cart.count==4&&cart.freight==3&&cart.purse==62&&band.count==0&&patrol.count<15,"patrol ignored first-index wagon");
        c=setup();cart=put(c,0,4);band=put(c,1,12);cart.good=1;cart.freight=3;
        RoadSkirmish.resolve(c);
        ok(cart.count==0&&cart.purse==22&&cart.good<0&&cart.freight==0&&band.purse==57&&band.count==12,"ordinary highway robbery");
        c=setup();band=put(c,1,12);
        var second=put(c,NOBLE,19);second.x+=1.11;
        RoadSkirmish.resolve(c);
        ok(band.count==12&&second.count==19,"contact beyond range");
    }
    private static void recruitment(){
        Campaign c=setup();
        var patrol=put(c,2,5);
        var n=c.war.nations[patrol.faction];
        n.food=55;n.treasury=140;
        int at=patrol.origin;
        var site=c.sites.get(at);
        for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).faction==patrol.faction&&!WarEconomy.exposed(c,i)){
            at=i;site=c.sites.get(i);break;
        }
        site.recruits=5;
        patrol.x=site.x;patrol.y=site.y;
        int id=c.parties.indexOf(patrol);
        ok(RoadSkirmish.muster(c,patrol)&&patrol.destination==at&&patrol.intent==Strategy.RECOVER,"no muster");
        c=reload(c);patrol=c.parties.get(id);site=c.sites.get(at);
        ok(RoadSkirmish.muster(c,patrol)&&patrol.count==8&&site.recruits==2&&c.war.nations[patrol.faction].treasury==134,"replacements conjured");
        ok(patrol.readyAt==c.time+4*PER_HOUR&&!RoadSkirmish.muster(c,patrol),"levied twice");
        c=reload(c);patrol=c.parties.get(id);patrol.count=4;c.time+=PER_DAY;
        c.war.nations[patrol.faction].treasury=0;
        ok(!RoadSkirmish.muster(c,patrol)&&patrol.count==4,"unpaid recruits");
    }
    public static void main(String[] args)throws Exception{
        PersonStoryChecks.gson();personal();encamped();warbands();caravans();recruitment();
        System.out.println("ROAD_SKIRMISH_OK checks="+checks+" saves="+loads+" fights=288 decisions=12");
    }
}
