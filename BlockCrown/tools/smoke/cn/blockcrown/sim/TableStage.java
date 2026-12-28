package cn.blockcrown.sim;

import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;

/** Stage the background to a family visit. No pages are opened or replies
 * selected by this code. Each reply must come through the normal book. */
public final class TableStage {
    private TableStage(){}
    public static void place(Campaign c,int at){
        var p=Realm.PLACES[at];c.setFoot(p.bx(),p.bz(),true);
        if(c.here!=at)throw new AssertionError("wrong place");
    }
    public static void marry(Campaign c){
        int i=3;
        c.time=5*YEAR*PER_DAY+60;c.renown=78;c.gold=620;c.career.rank=7;c.career.realm=c.gear.color=CROWN;
        for(int k:new int[]{0,1,4}){var land=c.sites.get(k);land.faction=CROWN;land.lord=HOLDER;}
        var h=c.household;var a=h.people[i];
        a.met=a.lastContact=a.disputed=1;a.jobs=2;a.choice=1;a.change(16);a.state=MARRIED;
        h.pair=i;h.affinity=14;h.marriage=2;h.wedding=HOME[i];h.realm=i;h.plan=ESTATE;h.land=1;
        h.lastVisit=c.day();h.hadThrone=true;h.house=1;h.estateLevel=1;
        h.issue=1;h.mother[0]=i;h.births[0]=c.day()-4*YEAR;h.steps[0]=3;
        place(c,1);
        c.compact.absentUntil(c,PARENT[i],Compact.RETIRED,-1);
        c.audience.bonds[PARENT[i]].trust=4;
        h.observe(c);
    }
    public static void chair(Campaign c){
        TiesStage.move(c,1,24);c.household.hadThrone=false;c.household.observe(c);c.war.allegiance(4,-32);
    }
    public static void child(Campaign c){
        TiesStage.move(c,1,24);c.household.table.battle(c,c.household,false,false);
    }
    public static void siege(Campaign c){
        TiesStage.move(c,4,24);var p=lord(c,4);var s=c.sites.get(1);
        c.war.startWar(c,CROWN,p.faction);
        p.path.clear();p.x=s.x;p.y=s.y;p.camp=1;p.count=42;p.readyAt=c.time+38*PER_HOUR;
        c.household.table.newCamp(c,c.household,1);
        c.household.observe(c);
        if(c.household.table.alarm!=1)throw new AssertionError("no alarm");
    }
    public static void fall(Campaign c){
        if(!c.household.table.staying(1))throw new AssertionError("stale reply");
        c.domain.conquer(c,1,lord(c,4).faction,4,8);c.household.observe(c);
        if(c.household.held!=1)throw new AssertionError("not detained");
    }
    public static boolean signed(Campaign c,int id,int act){
        var h=c.household;var t=h.table;
        return h.valid(c)&&switch(id){
            case FamilyPages.VISIT->h.resident(c,1)==7;
            case FamilyPages.ELDER->t.kinVisits==1&&c.audience.bonds[7].trust==9&&!h.recentVisit(c).isBlank();
            case FamilyPages.CORONATION->t.crownChoice==act&&h.plan==ESTATE&&h.land==1&&
                (act==1?h.counsellor:act==2&&!h.counsellor&&t.invite(c,h)&&Council.page(c,FamilyPages.COUNSEL)==null);
            case FamilyPages.COUNSEL->act==1?c.war.loyalty(4)==38&&c.gold==500:c.compact.decrees.taxFree(c,4);
            case FamilyPages.QUESTION->t.kidAsked==1&&h.growth.children[0].defeat==act;
            case FamilyPages.SHELTER->act==1?h.land<0&&t.alarm==3:t.staying(1);
            case FamilyPages.HOME_LIFE->act==6?h.counsellor&&t.crownChoice==1&&!t.invite(c,h)&&h.plan==ESTATE&&
                h.land==1&&h.people[3].line.equals("crownA")&&Council.page(c,FamilyPages.COUNSEL).place()==4:
                act==10&&h.held<0&&h.plans.residencePending&&c.gold==380;
            default->false;
        };
    }
}
