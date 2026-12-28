package cn.blockcrown.sim;

/** Only move the test party and advance the household's own clock. All
 * introductions, jobs, family responses and decisions use the regular UI. */
public final class TiesStage {
    private TiesStage(){}
    public static void prepare(Campaign c){
        if(c.household.partner()>=0||c.household.progress(c,0).met()||c.seed!=143748L||c.battles!=0)
            throw new IllegalStateException("not a fresh campaign");
        c.gold=800;c.renown=0;
        c.audience.bonds[0].trust=16;
        move(c,1,0);
    }

    public static void move(Campaign c,int site,int hours){
        if(!c.paused||c.encounter>=0||c.mission.active()||hours<0||hours>28*24)
            throw new IllegalStateException("campaign not at rest");
        if(site>=0){
            var at=Realm.PLACES[site];
            c.setFoot(at.bx(),at.bz(),true);
            if(c.here!=site)throw new IllegalStateException("arrival at "+site);
        }
        for(int i=0;i<hours;i++){
            c.time+=Campaign.PER_HOUR;
            c.household.hour(c);
            if(c.hour()==0){c.honour.day(c);c.household.day(c);}
        }
        if(!c.household.valid(c)||!c.honour.valid(c)||!c.paused)
            throw new IllegalStateException("broken family state at "+c.day());
    }
    public static int revision(Campaign c){return c.household.version;}
    public static boolean uncommitted(Campaign c,boolean talking,boolean quiet){
        var h=c.household;
        return h.married(0)&&h.plans.residencePending&&h.expect==0&&h.issue==0&&h.arrival==0&&
            h.plans.discussing()==talking&&h.plans.quiet()==quiet&&h.childTalk==0&&
            Council.entries(c,Council.HOMES).stream().anyMatch(e->e.id()==FamilyPages.CHILDREN)==talking&&
            (Council.page(c,FamilyPages.CHILDREN)!=null)==talking;
    }
    public static void adoption(Campaign c){
        var h=c.household;
        if(h.issue!=0||h.expect!=2||h.plans.adoptedAt!=10||h.arrival!=c.day()+14||h.plans.discussing())
            throw new AssertionError("wrong adoption plan");
        int id=FamilyPlanning.candidate(c,h,0,0,10);
        move(c,1,13*24);
        if(h.expect!=2||h.issue!=0)throw new AssertionError("early arrival");
        move(c,1,24);
        if(h.expect!=0||h.issue!=1||h.growth.children[0].given!=id||h.growth.children[0].adoptedAt!=10||
            c.day()-h.births[0]!=10*Household.YEAR)throw new AssertionError("selected child was replaced");
    }
    /** Losing the only holding with no allied refuge takes the normal
     * custody path. The UI must still identify the place and release date. */
    public static void held(Campaign c){
        Household h=c.household;
        if(!h.travelling(0)||c.here<0||c.career.realm>=0||c.domain.held(c)>0)
            throw new IllegalStateException("expected a landless household");
        h.plan=Household.ESTATE;h.land=c.here;
        FamilyLife.lost(c,c.here);
        c.gold=0;
        if(h.held!=c.here||h.bail!=c.day()+28||!h.valid(c))throw new IllegalStateException("custody failed");
    }
}
