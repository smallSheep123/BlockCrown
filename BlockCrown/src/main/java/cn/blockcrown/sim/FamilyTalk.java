package cn.blockcrown.sim;

import static cn.blockcrown.sim.FamilyGrowth.*;

/** A conversation uses the live family, career and location. Reading a
 * question has no campaign side effects. The last question, when present,
 * opens an ordinary, signed decision. There is no daily roll or deadline. */
public final class FamilyTalk {
    private FamilyTalk(){}
    public static final int PRIVATE=4;
    private static final String[] SHORT={"",SideWords.ASK_NOW,SideWords.ASK_HOME,SideWords.ASK_FUTURE,SideWords.ASK_SECRET};
    private static final String[] LONG={"",SideWords.QUERY_NOW,SideWords.QUERY_HOME,SideWords.QUERY_FUTURE,SideWords.QUERY_SECRET};
    private static final String[] LESSON={"",SideWords.DO_STUDY1,SideWords.DO_STUDY2,SideWords.DO_STUDY3};
    private static final String[] RETURNED={"",SideWords.DO_RET1,SideWords.DO_RET2,SideWords.DO_RET3};
    private static final String[] TASK={"",SideWords.DO_JOB1,SideWords.DO_JOB2,SideWords.DO_JOB3};
    private static final String[] WORK={"",SideWords.AIM_JOB1,SideWords.AIM_JOB2,SideWords.AIM_JOB3};
    public static boolean page(int id){return id==764||id==765;}
    public static String label(int question){return SHORT[question];}
    public static String hint(int question){return question==PRIVATE?SideWords.ASK_AGAIN:LONG[question];}
    static boolean available(Campaign c,int n){
        if(c==null||n<0||n>=c.household.issue)return false;
        var h=c.household;
        return years(c,h,n)>=9&&ChildResidence.present(c,h,n);
    }
    public static int count(Campaign c,int id){
        int n=child(id);
        if(!page(id)||!available(c,n))return 0;
        var h=c.household;
        return h.growth.activity(c,h,n,CHAT)==TROUBLE?PRIVATE:3;
    }
    // The second sibling can have a different mishap. A child at a separate
    // address never quotes a parent who isn't present.
    static boolean alone(Household h,int n){return n!=0||!ChildResidence.follows(h,n);}
    public static Council.Sheet ask(Campaign c,int id,int question){
        int n=child(id);
        if(!page(id)||question<0||!available(c,n)||question>count(c,id))return null;
        if(question==PRIVATE)return Council.page(c,id);
        var who=KinPortrait.of(c,n);
        var h=c.household;
        var where=KinPortrait.where(c,n,c.here);
        String reply=switch(question){
            case 1->busy(c,h,who,where);
            case 2->home(c,h,who,where);
            case 3->wish(c,h,who,where);
            default->who.greeting(c,where);
        };
        return new Council.Sheet(who.name(),question==0?SideWords.CHAT_TAB:LONG[question],
            new String[]{spoken(who.name(),reply)},-1,c.career.realm,-1,Council.NONE);
    }
    private static int arrived(Household h,int n){
        var k=h.growth.children[n];
        return h.births[n]+k.adoptedAt*Household.YEAR;
    }
    private static String busy(Campaign c,Household h,KinPortrait who,KinPortrait.Location at){
        int n=who.index();
        var k=h.growth.children[n];
        if(k.refuge>0)return SideWords.COME_WORK;
        if(at==KinPortrait.Location.FOLLOWING)return SideWords.ROAD_WORK;
        if(n==h.growth.keeper)return SideWords.DO_SEAL;
        if(k.working(c.day()))return TASK[k.vocation()];
        if(k.job>0)return SideWords.DO_PREP.replace(FamilyText.ROLE,occupation(k.vocation()));
        if(k.trip!=0&&c.day()<k.returnDay()+28)return RETURNED[k.craft];
        if(k.craft!=0){
            if(k.studied>0&&k.studied==c.day())return SideWords.FIND_STUDY.replace(FamilyText.CRAFT,CRAFT[k.craft]);
            if(k.studied>0&&k.studied==c.day()-1)return SideWords.START_PIECE.replace(FamilyText.CRAFT,CRAFT[k.craft]);
            return LESSON[k.craft];
        }
        boolean first=((c.day()/7+n+c.seed)&1)==0;
        if(who.age()<12)return first?SideWords.DO_Y1:SideWords.DO_Y2;
        if(who.age()<16)return first?SideWords.DO_M1:SideWords.DO_M2;
        return first?SideWords.DO_A1:SideWords.DO_A2;
    }
    private static String home(Campaign c,Household h,KinPortrait who,KinPortrait.Location at){
        int n=who.index();
        var k=h.growth.children[n];
        if(k.refuge>0)return SideWords.HOME_SHELTER;
        if(at==KinPortrait.Location.FOLLOWING)return h.move>c.day()+10?SideWords.WALK_EARLY:SideWords.HOME_RIDE;
        int days=c.day()-Math.max(arrived(h,n),k.moved);
        if(days==0)return who.age()<16?SideWords.NEW_ROOM:SideWords.NEW_ROOF;
        if(k.post>0)return SideWords.HOME_POST.replace(FamilyText.SITE,Folio.site(c,k.at()));
        if(k.root>0&&at!=KinPortrait.Location.HOUSE)return SideWords.HOME_ALONE;
        if(k.adoptedAt>0&&c.day()-arrived(h,n)<14)return SideWords.HOME_FRESH;
        if(at==KinPortrait.Location.HOUSE){
            if(days<14)return SideWords.DAY_SETTLED;
            return SideWords.HOME_ROOF;
        }
        return n==0?SideWords.HOME_STREETS:SideWords.HOME_STREETS_2;
    }
    private static String wish(Campaign c,Household h,KinPortrait who,KinPortrait.Location at){
        int n=who.index();
        var k=h.growth.children[n];
        if(n==h.growth.keeper)return SideWords.PAPER_HOPE;
        if(k.job>0)return WORK[k.vocation()];
        if(k.waitTo>c.day())return SideWords.DAY_WAIT;
        if(k.trip!=0)return c.day()<k.returnDay()+Household.YEAR?SideWords.AIM_TRIP:SideWords.NEW_VALID;
        if(k.homeStudy)return SideWords.AIM_NEAR;
        if(k.craft>0)return SideWords.AIM_FAR;
        if(k.adoptedAt>0)return ChildNotes.plan(c,h,n);
        if(who.age()>=16&&at==KinPortrait.Location.FOLLOWING)return SideWords.KNOW_ONROAD;
        // Learning a craft is still an explicit choice. Preferences survive
        // moving, changing a name and meeting a different family member.
        return switch(ChildNotes.preference(c,h,n)){
            case 1->SideWords.KNOWING;
            case 2->SideWords.AIM_RIDE;
            case 3->who.age()<12?SideWords.NINE_WAIT:SideWords.AIM_MAKE;
            default->SideWords.AIM_OTHER;
        };
    }
}
