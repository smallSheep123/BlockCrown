package cn.blockcrown.sim;

import java.util.List;
import static cn.blockcrown.sim.Household.*;

/** A betrothal is a promise, not a countdown unless a date was actually set.
 * The venue, the date, the decision to host and the signature are independent.
 * Existing campaigns keep their original appointments and payment terms. */
final class WeddingPlans {
    private WeddingPlans(){}
    static final int FLEXIBLE=0, UNSCHEDULE=15, SHORT=16, FORTNIGHT=17, LONG=18, PRIVATE_VOW=20;
    static final int SEPARATE=15;
    private static final String[] PROMISE={SideWords.NOTE_0,SideWords.NOTE_1,SideWords.NOTE_2,SideWords.NOTE_3,SideWords.NOTE_4,SideWords.NOTE_5,SideWords.NOTE_6,SideWords.IN_QUIET};
    private static final String[] PATIENCE={SideWords.HOLD_0,SideWords.HOLD_1,SideWords.HOLD_2,SideWords.HOLD_3,SideWords.HOLD_4,SideWords.SHY_HOLD,SideWords.HOLD_6,SideWords.HOLD_7};
    private static final String[] APART={SideWords.REST0,SideWords.TRIAL_1,SideWords.REST2,SideWords.TRIAL_3,SideWords.REST4,SideWords.REST5,SideWords.TRIAL_6,SideWords.REST7};
    private static final String[] RETURN={SideWords.JOIN_0,SideWords.HUG1,SideWords.HUG2,SideWords.HUG3,SideWords.HUG4,SideWords.JOIN_5,SideWords.JOIN_6,SideWords.HUG7};
    private static final String[] GOODBYE={SideWords.FARE0,SideWords.FARE1,SideWords.FARE2,SideWords.FARE3,SideWords.FARE4,SideWords.FARE5,SideWords.LET_6,SideWords.FARE7};
    private static final String[] SIGNED={SideWords.SIGNED_0,SideWords.SIGNED_1,SideWords.SIGNED_2,SideWords.SIGNED_3,SideWords.SIGNED_4,SideWords.SIGNED_5,SideWords.SIGNED_6,SideWords.SIGNED_7};
    private static final String[] MEET={SideWords.DUE_0,SideWords.DUE_1,SideWords.DUE_2,SideWords.DUE_3,SideWords.DUE_4,SideWords.DUE_5,SideWords.DUE_6,SideWords.DUE_7};
    private static final String[] CALM={SideWords.CALM_0,SideWords.CALM_1,SideWords.CALM_2,SideWords.CALM_3,SideWords.CALM_4,SideWords.CALM_5,SideWords.CALM_6,SideWords.CALM_7};
    static String voice(int i,String key){
        if(!known(i)||key==null)return "";
        return switch(key){
            case "openDate"->PROMISE[i];
            case "holdDate"->PATIENCE[i];
            case "signed"->SIGNED[i];
            case "dueMeet"->MEET[i];
            case "stillTime"->CALM[i];
            case "roadLetter"->SideWords.DUE_SOON;
            case "trial"->APART[i];
            case "trialBack"->RETURN[i];
            case "trialPart"->GOODBYE[i];
            default->"";
        };
    }
    static void promise(Campaign c,int i){
        var h=c.household;
        h.people[i].state=BETROTHED;
        h.pledged=c.day();h.due=0;h.plans.openDate=true;h.missed=0;
        FamilyLife.setVenue(c,h,c.here);
        h.replyExact(c,i,"openDate",0);
        c.chronicle.reply(c,0,SideWords.PLEDGE_RECORD.replace(FamilyText.PERSON,name(i)),
            at(c,h,SideWords.PLEDGE_SITE),PROMISE[i]);
    }
    static String at(Campaign c,Household h,String text){
        return text.replace(FamilyText.SITE,Folio.site(c,h.wedding));
    }
    private static String date(String text,int day){
        return text.replace(FamilyText.DAY,Integer.toString(day));
    }
    static boolean intimate(Campaign c,Household h){
        return h.people[h.pair].reply==PRIVATE||c.career.rank==7&&c.domain.held(c)==0;
    }
    static boolean late(Campaign c,Household h){
        return h.due>0&&c.day()>h.due&&!h.ceremonyShifted&&!FamilyLife.disrupted(c,h);
    }
    static String greeting(Campaign c,Household h){
        if(h.openDate())return "holdDate";
        if(h.ceremonyShifted||FamilyLife.disrupted(c,h))return "stillTime";
        if(c.day()>=h.due)return h.present(c,h.pair)?"dueMeet":"roadLetter";
        return h.waiting==0||h.due-c.day()>7||!h.present(c,h.pair)?"stillTime":"waiting";
    }
    static boolean canHost(Campaign c,Household h){
        return h.betrothed()&&!h.openDate()&&h.waiting>0&&c.gold>=h.waiting&&
            (h.waiting==60||!intimate(c,h))&&(h.waiting!=720||c.renown>=40)&&!FamilyLife.disrupted(c,h);
    }
    static boolean guestsAway(Campaign c,Household h){
        return h.waiting==720&&h.guestMask!=0&&c.day()>=h.due-3&&canHost(c,h);
    }
    // There is only one pre-wedding passage window per promise. Losing the
    // funds or postponing a ceremony must not mint another diplomatic pass.
    static void rememberInvitation(Household h){
        if(h.betrothed()&&h.guestMask!=0&&h.plans.invitationDay==0)h.plans.invitationDay=h.due;
    }
    static boolean outsideWindow(Household h){
        return h.plans.invitationDay!=0&&h.plans.invitationDay!=h.due;
    }
    private static int when(Campaign c,int action){
        return c.day()+switch(action){case SHORT->3;case FORTNIGHT->14;case LONG->28;default->throw new IllegalArgumentException();};
    }
    static void choices(Campaign c,Household h,Folio f){
        boolean inaccessible=FamilyLife.disrupted(c,h),bound=guestsAway(c,h);
        String calendar=bound?SideWords.DATE_LOCK:late(c,h)?SideWords.LATE_CHANGED:"";
        if(!h.openDate())f.add(UNSCHEDULE,SideWords.CHANGE_DAY,SideWords.CHANGE_IMPACT,calendar);
        if(!inaccessible){
            for(int a=SHORT;a<=LONG;a++){
                int day=when(c,a);
                if(day!=h.due)f.add(a,date(SideWords.CHANGE_NOW,day),date(SideWords.CHANGE_NOTE,day),calendar);
            }
        }else f.line(at(c,h,SideWords.PLACE_CLOSED));
        String block=bound?SideWords.DATE_LOCK:
            inaccessible||c.here!=h.wedding||!h.present(c,h.pair)?SideWords.BARE_SAFE:
            c.career.wounds>0?SideWords.REST_WED:"";
        if(!h.openDate()&&c.day()<h.due&&!bound)f.line(SideWords.EW_PRIVATE);
        if(h.waiting==720&&outsideWindow(h))f.line(SideWords.NOT_REPEAT);
        if(h.missed>0)f.line(SideWords.LOSS_SMALL);
        f.add(PRIVATE_VOW,SideWords.WED_AT,SideWords.PRIVATE_DESC,block);
        // Put actual signatures above optional family history, invitations
        // and adjustments. The action ids are stable across all permutations.
        f.orders.sort(java.util.Comparator.comparingInt(WeddingPlans::priority));
    }
    private static int priority(Stories.Option o){
        int a=o.packet()&31;
        if(a==12&&o.available())return 0;
        if(a==PRIVATE_VOW&&o.available())return 1;
        if(a==8||a==UNSCHEDULE||a==PRIVATE_VOW||a==12||a>=SHORT&&a<=LONG)return 2;
        return a<=4?4:3;
    }
    static List<String> timing(Household h,int next,List<String> lines){
        if(h.plans.invitationDay<=0||next==h.plans.invitationDay)return lines;
        var result=new java.util.ArrayList<>(lines);
        result.add(outsideWindow(h)?SideWords.NOT_REPEAT:SideWords.FIRST_INVITE);
        return result;
    }
    static List<String> review(Campaign c,Household h,int action){
        if(action==UNSCHEDULE)return timing(h,0,List.of(SideWords.SPARE_DATE));
        if(action>=SHORT&&action<=LONG)return timing(h,when(c,action),List.of(at(c,h,date(SideWords.REAL_DATE,when(c,action))),
            SideWords.FLEX_KEEP,SideWords.LATE_ONE,SideWords.LATE_TWO));
        return null;
    }
    static void choose(Campaign c,Household h,int action,String chosen){
        if(action==PRIVATE_VOW){FamilyLife.marry(c,h,0);return;}
        rememberInvitation(h);
        h.guestMask=h.travelFlags=0;h.ceremonyShifted=false;
        h.plans.openDate=action==UNSCHEDULE;
        h.due=h.openDate()?0:when(c,action);
        FamilyLife.invite(c,h);
        c.message=h.openDate()?SideWords.CHANGE_HELD:at(c,h,date(SideWords.REAL_DATE,h.due));
        h.remember(c,-1,chosen,c.message);
        c.chronicle.choice(c,0,chosen,c.message,chosen);
    }
    static String signed(Campaign c,Household h,int dowry,boolean alias){
        String text=at(c,h,SideWords.BARE_LOG);
        if(dowry>0)text+="\n"+SideWords.PAID_NOFEAST;
        if(alias)text+="\n"+SideWords.DID_RENAME;
        return text;
    }
    static void pause(Campaign c,Household h){
        h.separate(c,7);h.plans.trial=true;
        h.replyExact(c,h.pair,"trial",0);
    }
}
