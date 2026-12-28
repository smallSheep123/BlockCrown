package cn.blockcrown.sim;

import static cn.blockcrown.sim.Household.*;

/** One invited household and one ordinary friendship, on an isolated copy. */
public final class MarriageStage {
    private MarriageStage(){}
    public static void prepare(Campaign c){
        check(c.seed==143748L&&c.battles==0&&c.encounter<0&&c.household.pair==-1);
        c.gold=1100;c.renown=60;
        for(int i=0;i<16;i++)c.audience.bonds[i].trust=11;
        var town=Realm.PLACES[1];
        c.setFoot(town.bx(),town.bz(),true);
        var h=c.household;var a=h.people[0];var b=h.people[3];
        for(var m:java.util.List.of(a,b)){
            m.met=m.lastContact=m.disputed=c.day();m.chats=5;m.jobs=2;m.choice=1;m.change(16);
        }
        b.platonic();a.reply=BLESSING;h.pair=0;
        c.tales.links[0].trust=8;
        FamilyLife.promise(c,0,1);h.parents=1;h.waiting=720;
        c.time+=14*Campaign.PER_DAY+4*Campaign.PER_HOUR;
        h.day(c);
        check(c.here==1&&h.outfit(c,0)==1&&h.weddingGuest(c,3)&&h.present(c,3)&&h.present(c,0));
        check(Integer.bitCount(h.seating(c))>=2&&h.valid(c)&&h.redThread(c));
    }
    public static void verify(Campaign c,boolean married){
        var h=c.household;
        check(h.pair==0&&h.married(0)==married&&h.weddingGuest(c,3)&&h.present(c,0));
        check(h.present(c,3)&&h.friend(3)&&h.people[3].affinity==16);
        check(h.parents==1&&h.ceremony(c,1)&&h.seating(c)>0&&h.valid(c));
        check(c.gold==(married?620:1100)&&c.renown==(married?63:60));
        check(h.history().stream().filter(x->x.title().equals("婚礼")).count()==(married?1:0));
        check(!married||h.visitors!=0&&h.marriage==c.day()&&h.closeness()==14);
    }
    public static void returnHome(Campaign c){
        c.time+=Campaign.PER_DAY;var h=c.household;h.day(c);
        check(h.outfit(c,0)==0&&!h.ceremony(c,1)&&!h.weddingGuest(c,3)&&h.seating(c)==0&&h.place(c,3)!=1);
    }
    private static void check(boolean test){if(!test)throw new AssertionError("unexpected marriage ledger");}
}
