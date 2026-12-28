package cn.blockcrown.sim;

import java.util.List;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.FamilyLife.*;

/** An invitation is not a commitment. Only a confirmed proposal starts the
 * arrival clock. None of these intentions belong to the next marriage. */
final class FamilyPlanning {
    static final int OPEN_TALK=12, KEEP_QUIET=13;
    static final int OLDER=16, TEEN=17, QUIET=18;
    private static final int OPEN=1, PRIVATE_LIFE=2;
    int intention;
    int adoptedAt;
    int soloAge,soloAt;
    boolean seeking;
    int shelter=-1;
    int invitationDay;
    boolean residencePending,domestic,openDate,trial;
    boolean discussing(){return intention==OPEN||seeking;}
    boolean quiet(){return intention==PRIVATE_LIFE;}
    boolean resting(){return shelter>=0;}
    boolean visible(Household h){return h.issue>0||seeking||soloAt>0||h.married()&&(h.expect>0||discussing());}
    private static boolean canAsk(Household h){return h.married()&&h.issue<2&&h.expect==0&&!SingleAdoption.pending(h);}
    void married(){
        openDate=trial=false;invitationDay=0;
        seeking=false;intention=adoptedAt=0;shelter=-1;residencePending=true;domestic=false;
    }
    void clear(){
        openDate=trial=false;invitationDay=0;
        seeking=false;intention=adoptedAt=0;shelter=-1;residencePending=domestic=false;
    }
    void home(Campaign c,Household h,Folio f){
        if(residencePending)f.line(SideWords.REMAIN_NEW);
        if(resting())f.line(SideWords.PARENT_REST.replace(FamilyText.PERSON,name(h.pair)).replace(FamilyText.SITE,Folio.site(c,shelter)));
        if(soloAt>0){f.line(SideWords.ALONE_BUSY);return;}
        if(h.expect>0){f.line(SideWords.SHARE_STORY);return;}
        if(!canAsk(h))return;
        if(discussing()){f.line(SideWords.TALK_NOW);return;}
        if(quiet())f.line(SideWords.QUIET_STATE);
        String block=h.present(c,h.pair)&&eligible(c)?"":SideWords.PLAN_MEETING;
        f.add(OPEN_TALK,quiet()?SideWords.DISCUSS_AGAIN:h.issue>0?SideWords.INTRODUCE_MORE:SideWords.INTRODUCE_FAMILY,
            SideWords.FAMILY_OUTLOOK,block);
        if(!quiet())f.add(KEEP_QUIET,noMore(h),SideWords.QUIET_CHOICE,block);
    }
    static String noMore(Household h){return h.issue==0?SideWords.NO_BABY:SideWords.NO_MORE;}
    void talk(Campaign c,Household h,int action){
        if(!canAsk(h))return;
        boolean open=action==OPEN_TALK;
        intention=open?OPEN:PRIVATE_LIFE;
        h.childTalk=0;
        if(open)c.message=SideWords.TALK_NOW;
        else h.remember(c,h.pair,noMore(h),SideWords.QUIET_STATE);
    }
    static boolean adoption(int a){return a==2||a==OLDER||a==TEEN;}
    static int ageFor(int a){return a==TEEN?14:a==OLDER?10:6;}
    /** Stable candidate identities. The names do not reroll every time the
     * page opens, when the offer is signed, or when a siege delays arrival. */
    static int candidate(Campaign c,Household h,int n,int parent,int age){
        // Keep every unchosen name in its original age group. A second
        // application (including one after a marriage) replaces only a
        // candidate who actually came home, with a different child.
        int anchor=n>0&&FamilyGrowth.adopted(h,0)?h.mother[0]:parent;
        int start=Math.floorMod(c.seed+17L*anchor,8);
        int skip=n==0?0:h.growth.children[0].given;
        int variant=age==14?2:age==10?1:0;
        int first=9+Math.floorMod(start+variant,8);
        return first!=skip?first:9+Math.floorMod(start+3+variant,8);
    }
    private static String candidate(Campaign c,Household h,int age){
        return FamilyGrowth.savedName(candidate(c,h,h.issue,h.pair,age));
    }
    void adoptionOptions(Campaign c,Household h,Folio f,String why){
        f.line(SideWords.ADOPT_INTRO);
        for(int action:new int[]{2,OLDER,TEEN}){
            int age=ageFor(action);
            f.add(action,SideWords.ADOPTION_OFFER.replace(FamilyText.CHILD,candidate(c,h,age))
                .replace(FamilyText.YEARS,Integer.toString(age)),SideWords.BRING_HOME,why);
        }
    }
    void pending(Campaign c,Household h,Folio f){
        if(h.expect==2&&adoptedAt!=0)
            f.line(SideWords.ADOPTION_SOON.replace(FamilyText.CHILD,candidate(c,h,adoptedAt)).replace(FamilyText.DAY,Integer.toString(h.arrival)));
    }
    static List<String> review(Campaign c,int id,int a){
        var single=SingleAdoption.review(c,id,a);
        if(single!=null)return single;
        if(id==HOME_LIFE){
            if(a==OPEN_TALK)return List.of(SideWords.EARLY_LATE);
            if(a==KEEP_QUIET)return List.of(SideWords.QUIET_STATE);
        }
        if(id==CHILDREN&&canAsk(c.household)){
            if(a==1)return List.of(SideWords.NEW_CHILD_AGAIN.replace(FamilyText.DAY,Integer.toString(c.day()+84)));
            if(adoption(a))return ChildNotes.review(c,a,c.household.pair,SideWords.ADOPTION_AGAIN.replace(FamilyText.CHILD,candidate(c,c.household,ageFor(a)))
                .replace(FamilyText.DAY,Integer.toString(c.day()+14)));
            if(a==QUIET)return List.of(SideWords.QUIET_STATE);
            if(a==3)return List.of(SideWords.PLAN_WAIT);
        }
        return null;
    }
    void decide(Campaign c,Household h,int action){
        if(!canAsk(h)||!discussing())return;
        if(action==QUIET){talk(c,h,KEEP_QUIET);return;}
        intention=h.childTalk=0;
        if(action==3){c.message=SideWords.PLAN_WAIT;return;}
        String commitment=review(c,CHILDREN,action).get(0);
        h.expect=action==1?1:2;
        adoptedAt=adoption(action)?ageFor(action):0;
        h.arrival=c.day()+(action==1?84:14);
        h.remember(c,h.pair,SideWords.PLANNING_TITLE,commitment);
    }
    /** Temporary lodging preserves the agreed long-term occupation. */
    void rest(Campaign c,Household h){
        if(h.plan!=FOLLOW||!h.active()||h.expect==0){shelter=-1;return;}
        if(c.day()<h.arrival-(h.expect==1?28:3))return;
        if(safe(c,shelter))return;
        int place=safe(c,c.here)?c.here:h.base(c,h.pair);
        if(shelter!=place){shelter=place;h.version++;}
    }
    void done(){adoptedAt=0;shelter=-1;}
    int version(int r){
        r=r*113+invitationDay;
        r=r*4+(openDate?2:0)+(trial?1:0);
        r=((r*113+soloAt)*17+soloAge)*2+(seeking?1:0);
        return ((r*3+intention)*17+adoptedAt)*107+(shelter+1)*4+(residencePending?1:0)+(domestic?2:0);
    }
    boolean valid(Campaign c,Household h){
        if(!SingleAdoption.valid(c,h))return false;
        if(openDate&&(!h.betrothed()||h.due!=0||h.ceremonyShifted||h.guestMask!=0||h.travelFlags!=0))return false;
        if(trial&&(!h.married()||h.separated<=0||h.separated>c.day()||h.apartUntil!=h.separated+7))return false;
        if(invitationDay!=0&&(!h.betrothed()||invitationDay<h.pledged||invitationDay>c.day()+3))return false;
        if(intention<0||intention>PRIVATE_LIFE||intention!=0&&!canAsk(h))return false;
        if((residencePending||domestic)&&(!h.married()||h.plan!=WORK))return false;
        if(domestic&&(residencePending||h.separated>0||h.estateLevel==0||!site(h.house)))return false;
        if(adoptedAt!=0&&(h.expect!=2||adoptedAt!=6&&adoptedAt!=10&&adoptedAt!=14))return false;
        return shelter==-1||site(shelter)&&h.plan==FOLLOW&&h.expect>0&&c.day()>=h.arrival-(h.expect==1?28:3);
    }
}
