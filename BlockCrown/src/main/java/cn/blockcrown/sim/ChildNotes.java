package cn.blockcrown.sim;

import java.util.List;
import static cn.blockcrown.sim.FamilyGrowth.*;
import static cn.blockcrown.sim.FamilyPlanning.*;

/** An intake note follows a particular applicant, not the date of arrival.
 * The record has no effect on offers, training discounts or future employment.
 * Older saves without such a note keep their existing dialogue. */
final class ChildNotes {
    private ChildNotes(){}
    private static final String[][] FIRST={
        {SideWords.PLAY_WAIT,SideWords.PLAY_NUM,SideWords.PLAY_RIDE,SideWords.PLAY_TOOL},
        {SideWords.POCKET_WAIT,SideWords.SMALL_NUM,SideWords.SMALL_RIDE,SideWords.POCKET_TOOL},
        {SideWords.YOUTH_WAIT,SideWords.YOUTH_NUM,SideWords.YOUTH_RIDE,SideWords.YOUTH_TOOL}
    };
    private static final String[][] OTHER={
        {SideWords.EARLY_WAIT,SideWords.EARLY_NUM,SideWords.EARLY_RIDE,SideWords.EARLY_TOOL},
        {SideWords.SMALL_WAIT,SideWords.POCKET_NUM,SideWords.POCKET_RIDE,SideWords.SMALL_TOOL},
        {SideWords.BAG_WAIT,SideWords.GLANCE_NUM,SideWords.GLANCE_RIDE,SideWords.GLANCE_TOOL}
    };
    private static final String[] WANT={SideWords.NOTICE_WAIT,SideWords.LIKE_NUM,SideWords.LIKE_RIDE,SideWords.LIKE_TOOL};
    private static final String[] CHOSEN={"",SideWords.ACCORD_NUM,SideWords.ACCORD_RIDE,SideWords.ACCORD_TOOL};
    private static final String[] DIFFERENT={"",SideWords.LEARN_NUM,SideWords.LEARN_RIDE,SideWords.LEARN_TOOL};
    private static int preference(Campaign c,int given){
        return Math.floorMod((c.seed>>>8)+given-9,4);
    }
    static int preference(Campaign c,Household h,int n){
        var k=h.growth.children[n];
        if(k.adoptedAt>0&&adopted(h,n))return preference(c,k.given);
        return Math.floorMod(c.seed+h.births[n]*31L+n+1,4);
    }
    private static String record(Campaign c,int given,int age){
        int year=age==6?0:age==10?1:2;
        var notes=(((c.seed>>>17)^(given-9))&4)==0?FIRST:OTHER;
        return spoken(savedName(given),notes[year][preference(c,given)]);
    }
    static List<String> review(Campaign c,int action,int parent,String date){
        var h=c.household;
        int age=ageFor(action),who=candidate(c,h,h.issue,parent,age);
        return List.of(date,SideWords.PAPER_NOTE,record(c,who,age));
    }
    static String prior(Campaign c,Household h,int n){
        var k=h.growth.children[n];
        return k.adoptedAt>0&&adopted(h,n)?record(c,k.given,k.adoptedAt):"";
    }
    static String plan(Campaign c,Household h,int n){
        return WANT[preference(c,h,n)];
    }
    static String reaction(Campaign c,Household h,int n){
        var k=h.growth.children[n];
        if(k.adoptedAt<=0||!adopted(h,n))return "";
        int want=preference(c,h,n);
        return want==0?"":(want==k.craft?CHOSEN:DIFFERENT)[k.craft];
    }
}
