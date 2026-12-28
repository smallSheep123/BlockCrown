package cn.blockcrown.sim;

import static cn.blockcrown.sim.Household.*;

/** Staging is limited to dates, the earlier bond and changes elsewhere in the
 * world. Every payment, meeting, refusal and reconciliation is a live click. */
public final class WishStage {
    private WishStage(){}

    public static void start(Campaign c,int i,boolean married){
        if(c.seed!=143748L||c.battles!=0||c.household.partner()!=-1||c.time!=60)
            throw new IllegalStateException("not a new survey");
        var h=c.household;var a=h.people[i];
        c.time=28*Campaign.PER_DAY+6*Campaign.PER_HOUR;c.renown=60;c.gold=800;
        a.met=a.lastContact=a.disputed=1;a.jobs=2;a.choice=i==1?3:1;a.fixed=i==1;a.change(16);
        if(i==1){c.career.rank=7;c.career.realm=Dominion.CROWN;c.gear.color=Dominion.CROWN;}
        if(married){
            a.state=MARRIED;h.pair=i;h.affinity=16;h.marriage=1;h.lastVisit=c.day();
            h.realm=i;h.wedding=HOME[i];h.hadThrone=c.career.rank==7;
        }else a.platonic();
        TiesStage.move(c,h.place(c,i),0);
        if(!h.present(c,i)||!FamilyLife.available(c,i))throw new IllegalStateException("missing applicant");
    }

    public static void fire(Campaign c,int site){
        c.war.burn(c,site,4);
        c.honour.after(c,site,3);
    }
    public static void wartime(Campaign c){
        TiesStage.move(c,4,24);
        c.domain.war(Dominion.CROWN,0,true);
        if(!FamilyPast.secondRequest(c,1))throw new IllegalStateException("no requisition");
    }
    public static String words(int i,String key){
        String line=FamilyWords.get(i,key);
        if(line.isBlank())throw new IllegalArgumentException("missing "+key);
        return line;
    }
    public static int deadline(Campaign c,int i){return c.household.people[i].until;}
    public static boolean returned(Campaign c){return c.household.people[1].boatsBack;}
    public static int chats(Campaign c,int i){return c.household.people[i].chats;}
}
