package cn.blockcrown.sim;

import java.util.Arrays;

import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.Household.*;

/** Fixtures only for the survey world. Purchases, changing town, the actual
 * wedding, invitation and follow orders must come from signed UI actions. */
public final class HomesteadStage {
    private HomesteadStage(){}
    public static final int FIRST=16, NEXT=4, WEDDING_SITE=1;
    public static final int BUY=19, EXCHANGE=20, INVITE=14, FOLLOW_ORDER=1, STAY=18;

    private static void check(boolean ok,String key){if(!ok)throw new AssertionError(key);}
    private static void ordinary(Campaign c){
        check(c.seed==143748L&&c.career.realm<0&&c.career.rank==0&&c.domain.held(c)==0&&
            c.sites.get(FIRST).lord!=Dominion.HOLDER&&c.sites.get(NEXT).lord!=Dominion.HOLDER,
            "not an independent householder");
        var h=c.household;
        check(h.valid(c)&&h.expect==0&&h.issue==0&&!h.plans.discussing()&&Council.page(c,CHILDREN)==null,
            "unrequested family decision");
    }
    public static void prepare(Campaign c){
        ordinary(c);
        check(c.time==60&&c.battles==0&&c.here==0&&c.household.partner()<0&&!c.household.deed,"not the initial campaign");
        // Suppress only the scheduled opening war dispatches. An urgent
        // dispatch truthfully ends a visit before the first daily payroll.
        c.war.peace(c,0,2,112);c.war.peace(c,1,3,112);
        c.war.peace(c,4,5,112);c.war.peace(c,6,7,112);
        c.gold=179;c.cargo[0]=Math.min(28*c.dailyFood(),c.capacity()-4);
        c.sites.get(FIRST).stock[0]=72;
        c.speed=2;c.fraction=3;
        check(c.load()<=c.capacity(),"supplies exceed carrying capacity");
        TiesStage.move(c,FIRST,0);
        check(c.sites.get(FIRST).town&&accessible(c,FIRST)&&c.sites.get(NEXT).town&&accessible(c,NEXT),"inaccessible town");
    }
    public static void title(Campaign c,int site){
        ordinary(c);var h=c.household;
        check(h.deed==(site>=0)&&h.houseSite()==site&&h.estateLevel==(site>=0?1:0)&&h.land<0,"incorrect title "+site);
        if(site<0&&!c.sites.get(c.here).town)return;
        var sheet=Council.page(c,HOUSE);
        check(sheet!=null&&Council.entries(c,Council.HOMES).stream().anyMatch(row->row.id()==HOUSE),"missing house page");
        if(site>=0){
            check(sheet.place()==site,"deed points at "+sheet.place()+" instead of "+site);
            check(Arrays.stream(sheet.options()).noneMatch(o->o.available()&&(o.packet()&31)==BUY),"second deed offered");
        }
    }
    public static void single(Campaign c,int site){
        title(c,site);
        check(c.household.partner()<0&&!c.household.plans.domestic,"spouse required or assigned");
    }
    public static void rested(Campaign c,int start,int gold,int bread){
        single(c,FIRST);
        var a=c.household.account;
        int days=c.time/Campaign.PER_DAY-start/Campaign.PER_DAY;
        check(c.paused&&!c.residing()&&c.stayEnd==0&&c.waitUntil<0&&c.path.isEmpty()&&
            c.speed==2&&c.fraction==3&&c.time>start&&c.time<start+28*Campaign.PER_DAY,"unexpected stop");
        check(days>=1&&a!=null&&a.house()==FIRST&&a.begin()==start&&a.days()==days&&a.bought()==0&&
            a.wages()==days*c.wages()&&a.consumed()==days*c.dailyFood()&&
            c.gold==gold-a.wages()&&c.cargo[0]==bread-a.consumed(),"unpaid stay or duplicate charge");
    }
    public static void move(Campaign c,int site,int days){
        TiesStage.move(c,site,days*24);
        ordinary(c);
    }
    public static void engagement(Campaign c){
        single(c,NEXT);
        check(c.household.account!=null&&c.household.account.house()==FIRST,"old statement moved with the deed");
        move(c,WEDDING_SITE,0);
        var h=c.household;var a=h.people[0];
        check(!h.progress(c,0).met()&&h.present(c,0)&&HOME[0]==WEDDING_SITE,"not at the bride's home");
        // The real consent path is exercised separately by SurveyCourtship.
        // Take the fixture from there to the morning of a small wedding.
        a.met=a.lastContact=a.confessed=a.replyDay=c.day();a.change(16);a.state=CONSENT;a.reply=BLESSING;
        h.pair=0;h.parents=1;FamilyLife.promise(c,0,WEDDING_SITE);h.waiting=60;
        move(c,WEDDING_SITE,14);
        check(h.betrothed()&&h.weddingDay()==c.day()&&h.ceremony(c,WEDDING_SITE)&&h.present(c,0),"no ceremony");
        title(c,NEXT);
    }
    public static void residence(Campaign c,boolean invited){
        title(c,NEXT);
        var h=c.household;int where=invited?NEXT:WEDDING_SITE;
        check(h.married(0)&&h.plan==WORK&&h.plans.domestic==invited&&h.base(c,0)==where&&h.place(c,0)==where&&
            h.present(c,0)==(c.here==where)&&!h.travelling(0),"partner in the wrong town");
    }
    public static void separate(Campaign c){
        residence(c,false);
        check(c.here==NEXT&&Arrays.stream(Council.page(c,HOME_LIFE).options())
            .noneMatch(o->(o.packet()&31)==INVITE&&o.available()),"remote relocation");
    }
    public static void invited(Campaign c){
        residence(c,true);
        check(c.household.move==c.day()+14&&!c.household.plans.residencePending,"invitation duration");
    }
    public static void together(Campaign c){
        title(c,NEXT);var h=c.household;
        check(h.married(0)&&h.plan==FOLLOW&&h.travelling(0)&&h.present(c,0)&&!h.plans.resting()&&
            !h.plans.domestic,"not travelling together");
    }
}
