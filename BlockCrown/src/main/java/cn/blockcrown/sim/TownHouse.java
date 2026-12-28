package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.FamilyLife.*;
import static cn.blockcrown.sim.FamilyPages.*;

/** A purchased town house and a house attached to a feudal holding are
 * different titles. One residence per household. Titles do not marry,
 * divorce, collect taxes or entitle the holder to govern the town. */
final class TownHouse {
    private TownHouse(){}
    static final int BUY=19, EXCHANGE=20, JOIN=14;
    private static final String[] YES={SideWords.SHARE_0,SideWords.SHARE_1,SideWords.SHARE_2,SideWords.CHIEF_HOUSE,
        SideWords.SHARE_4,SideWords.BOOK_HOUSE,SideWords.WATER_HOUSE,SideWords.SHARE_7};
    static int price(int action){return action==BUY?180:90;}
    static boolean transaction(int action){return action==BUY||action==EXCHANGE;}
    static boolean open(Campaign c,Household h){
        if(!site(h.house)||h.estateLevel==0||!accessible(c,h.house))return false;
        return h.deed||FamilyGrowth.operating(c,h.house);
    }
    private static boolean busy(Campaign c){
        return c.residing()||c.mission.active()||c.domain.underArms()||c.encounter>=0||c.naval.afloat();
    }
    private static boolean target(Campaign c){
        return site(c.here)&&c.sites.get(c.here).town&&eligible(c);
    }
    static int signature(Campaign c,Household h,int r){
        int f=(h.house+1)*16+h.estateLevel*4+(h.deed?2:0)+(open(c,h)?1:0);
        return (((r*811+f)*3+(target(c)?1:0))*5+(busy(c)?1:0))*7+(owned(c,c.here)?1:0);
    }
    /** Ownership is resolved before calculating the next day's stay. Only the
     * improvements on a purchased room come with the feudal appointment. */
    static void reconcileTitle(Campaign c,Household h){
        if(h.house<0||c.sites.get(h.house).lord==Dominion.HOLDER)return;
        if(h.deed&&h.estateLevel==1)return;
        if(h.deed)h.estateLevel=1;
        else{
            h.house=-1;h.estateLevel=0;h.stay=0;
            if(h.plans.domestic){
                h.plans.domestic=false;h.plans.residencePending=true;h.move=0;
            }
        }
        h.version++;
    }
    private static String at(Campaign c,String text,int where){
        return text.replace(FamilyText.SITE,Folio.site(c,where));
    }
    static void options(Campaign c,Household h,Folio f){
        boolean buy=h.house<0;
        if(!buy){
            if(!h.deed){f.line(SideWords.OLD_HOUSE);return;}
            if(!open(c,h))f.line(SideWords.OWN_OCCUPIED);
            else f.line(SideWords.DOOR_FIND);
            if(h.estateLevel>1)return;
            if(!owned(c,h.house))f.line(SideWords.OWN_LIMIT);
            if(h.house==c.here||!target(c)){f.line(SideWords.CARD_NOTE);return;}
        }
        boolean there=target(c);
        String block=busy(c)?SideWords.HOUSE_LETTER:!there?SideWords.OWN_NEAR:
            h.plans.domestic&&(!h.active()||!h.visible(c,h.pair))?SideWords.PLAN_MEETING:Council.missing(c,price(buy?BUY:EXCHANGE));
        f.add(buy?BUY:EXCHANGE,buy?SideWords.OWN_CIVIL:SideWords.OWN_MOVING,
            !there?SideWords.OWN_NEAR:at(c,buy?SideWords.OWN_DEED:SideWords.OWN_CHANGE,c.here),block);
    }
    static String allowance(Campaign c,int action){
        int wages=c.wages(),left=c.gold-price(action);
        return wages<=0||left<0?"":left<wages?SideWords.PAID_LOW:
            SideWords.PAID_DAYS.replace(FamilyText.DAY,Integer.toString(left/wages));
    }
    static void sign(Campaign c,Household h,int action,String chosen){
        c.gold-=price(action);
        h.deed=true;h.house=c.here;h.estateLevel=1;h.stay=0;
        String body=at(c,action==BUY?SideWords.OWN_BOUGHT:SideWords.OWN_CHANGED,c.here);
        h.remember(c,-1,chosen,body);
        c.chronicle.choice(c,0,chosen,body,chosen);
    }
    static String share(Campaign c,Household h){
        return at(c,SideWords.OWN_SETTLE_INFO,h.house);
    }
    static void household(Campaign c,Household h,Folio f,String moving){
        if(h.estateLevel==0)return;
        if(h.plans.domestic){
            f.line(at(c,open(c,h)?SideWords.OWN_FAMILY:SideWords.RESIDENT_STATE,h.house)
                .replace(FamilyText.PERSON,name(h.pair)));
            f.add(3,SideWords.ELSEWHERE,SideWords.ELSEWHERE_HELP,moving);
            return;
        }
        String block=!moving.isEmpty()?moving:!open(c,h)?SideWords.OWN_ACCESS:
            !h.present(c,h.pair)||!eligible(c)||busy(c)?SideWords.PLAN_MEETING:"";
        f.add(JOIN,SideWords.OWN_SETTLE,share(c,h),block);
    }
    static void join(Campaign c,Household h,String chosen){
        h.plan=WORK;h.land=-1;h.lastVisit=c.day();h.move=c.day()+14;
        h.plans.residencePending=false;h.plans.shelter=-1;h.plans.domestic=true;
        h.people[h.pair].home=-1;
        String title=at(c,SideWords.SHARE_HEAD,h.house),reply=at(c,YES[h.pair],h.house);
        h.remember(c,h.pair,title,reply);
        c.chronicle.choice(c,0,title,reply,chosen);
    }
    /** This answer occurred face-to-face before moving. Only show it for a
     * real accepted invitation, never for a stale page or a later location. */
    static Sheet response(Campaign before,Campaign c,Stories.Option choice){
        var old=before.household;var h=c.household;int i=old.pair;
        if((choice.packet()&31)!=JOIN||!choice.available()||!old.active()||!old.present(before,i)||
            old.plans.domestic||!h.plans.domestic||!h.married(i)||before.day()!=c.day()||
            old.version>=h.version||old.house!=h.house||h.history().isEmpty())return null;
        var offered=FamilyPages.page(before,HOME_LIFE);
        if(offered==null||!Arrays.asList(offered.options()).contains(choice))return null;
        var m=h.history().get(0);
        if(m.site()!=before.here||m.day()!=c.day()||m.who()!=i||!m.words().equals(at(c,YES[i],h.house))||
            !m.title().equals(at(c,SideWords.SHARE_HEAD,h.house)))return null;
        return new Sheet(m.title(),name(i),new String[]{FamilyGrowth.spoken(name(i),m.words())},m.site(),old.side(before,i),24+i,NONE);
    }
}
