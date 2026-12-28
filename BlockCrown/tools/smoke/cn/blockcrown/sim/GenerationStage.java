package cn.blockcrown.sim;

import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.Household.*;

/** Ages for menu checks only. Each reply, the letter and the work were issued
 * by normal simulation code. No campaign created here is kept. */
public final class GenerationStage {
    private GenerationStage(){}
    public static void born(Campaign c){
        TableStage.marry(c);
        var h=c.household;
        h.births[0]=c.day();h.steps[0]=0;
        c.war.nations[Dominion.CROWN].authority=63;
        c.war.nations[Dominion.CROWN].discord=17;
    }
    public static void second(Campaign c){
        days(c,240);
        var h=c.household;h.issue=2;h.births[1]=c.day();h.mother[1]=h.pair;
        h.steps[0]=3;h.steps[1]=0;h.growth.arrived(c,h,1);
    }
    public static void days(Campaign c,int days){
        if(days<1)throw new AssertionError("date");
        var h=c.household;c.time+=days*Campaign.PER_DAY;
        h.lastVisit=c.day();h.growth.day(c,h);h.observe(c);
        if(!h.valid(c))throw new AssertionError("calendar "+c.day());
    }
    public static void at(Campaign c,int n,int year){
        var h=c.household;h.steps[0]=h.steps[1]=4;
        days(c,h.births[n]+YEAR*year-c.day());
    }
    public static void letter(Campaign c){
        var h=c.household;
        String letter=h.growth.title(c,h,0)+"的信";
        if(h.growth.children[0].letter!=c.day()||h.history().stream().noneMatch(m->m.day()==c.day()&&m.title().equals(letter))||
            h.growth.children[1].craft!=0||h.history().stream().filter(m->m.day()==c.day()).count()!=1)
            throw new AssertionError("letter or unchosen second apprenticeship "+c.day()+" "+h.history().stream().limit(2).toList());
    }
    public static void ready(Campaign c){
        var h=c.household;
        days(c,h.growth.children[0].job+YEAR-c.day());
        c.war.allegiance(4,19-c.war.loyalty(4));
    }
    public static void authority(Campaign c){
        if(c.household.growth.keeper!=0||c.war.nations[Dominion.CROWN].authority!=68)throw new AssertionError("keeper");
        days(c,28);
        if(c.war.loyalty(4)!=24)throw new AssertionError("allegiance");
    }
    public static boolean signed(Campaign before,Campaign c,int id,int act){
        var h=c.household;var g=h.growth;
        int n=childRoot(id)==YOUNGER?1:0;
        var child=g.children[n];
        if(!h.valid(c)||h.version<=before.household.version||!h.history().get(0).words().equals(c.message))return false;
        if(id==SEAL){
            var r=c.war.nations[Dominion.CROWN];
            return switch(act){
                case 7->g.keeper==-1&&r.authority==63&&g.handovers==1;
                case 1->g.keeper==0&&g.handovers==1&&r.authority==68&&r.discord==12;
                case 4->g.keeper==1&&g.handovers==2&&r.authority==63&&r.discord==12;
                default->false;
            };
        }
        int cost=act==18?120:act>=9&&act<=11?60:0;
        return before.gold-c.gold==cost&&switch(act){
            case 1,2,3,4,5,6,7,8->child.given==act;
            case 9,10,11->child.craft==act-8;
            case 12,13->child.heard&&child.close==1;
            case 15->child.trip==c.day()&&child.close==2;
            case 18->child.job==c.day()+1;
            case 19->child.job==c.day()+28&&child.letter==0;
            case 22,23,24->child.job==c.day()+56&&child.craft==0&&child.vocation()==act-21&&child.trip==0&&child.post==0;
            case 25->child.at()==c.here;
            case 30->child.homeStudy&&child.trip==0;
            case 21->child.visit==c.day();
            default->false;
        };
    }
}
