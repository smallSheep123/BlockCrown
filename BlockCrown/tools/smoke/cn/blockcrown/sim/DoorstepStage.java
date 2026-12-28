package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.HomesteadStage.*;
import static cn.blockcrown.sim.Household.*;

/** State only. The client walks to, looks at and clicks the actual
 * projections in a disposable field. This fixture never creates any of them. */
public final class DoorstepStage {
    private DoorstepStage(){}
    public enum Visit {
        VACANT(FIRST,-1,false,false), OWNER(FIRST,FIRST,false,false),
        APART(FIRST,FIRST,true,false), TOGETHER(FIRST,FIRST,true,true),
        FORMER(FIRST,NEXT,true,false), MOVED(NEXT,NEXT,true,true);
        public final int site,deed;
        public final boolean wed,resident;
        Visit(int site,int deed,boolean wed,boolean resident){
            this.site=site;this.deed=deed;this.wed=wed;this.resident=resident;
        }
        public boolean marked(){return site==deed;}
        public int page(){return this==OWNER?HOUSE:resident?HOME_LIFE:0;}
    }
    private static void check(boolean answer,String why){if(!answer)throw new AssertionError(why);}

    /** Expected plot from the generated settlement, not from the projection. */
    public static Realm.Home lot(Campaign c,int site){
        var atlas=Terrain.atlas(c.seed);
        var homes=Realm.homes(atlas,Realm.PLACES[site],Realm.quarters(atlas,site),-1);
        return homes.stream().filter(h->h.x()==-27&&h.z()==12).findFirst().orElseThrow();
    }
    private static void sign(Campaign c,int page,int action,int delta){
        var o=Arrays.stream(Council.page(c,page).options()).filter(a->(a.packet()&31)==action)
            .findFirst().orElseThrow(()->new AssertionError("no option "+page+"/"+action));
        check(o.available(),"locked "+o);
        int gold=c.gold,revision=c.household.version;
        c.command("council",page,o.packet());
        check(c.household.version>revision&&c.gold==gold+delta&&c.paused,"unsigned contract "+o);
    }
    public static void next(Campaign c,Visit visit){
        switch(visit){
            case VACANT->{prepare(c);c.gold=900;}
            case OWNER->sign(c,HOUSE,BUY,-180);
            case APART->{
                // Start at a consensual engagement. The marriage itself,
                // like title and relocation, goes through the usual command.
                move(c,WEDDING_SITE,0);
                var h=c.household;var a=h.people[0];
                check(!h.progress(c,0).met()&&h.present(c,0),"wrong household");
                a.met=a.lastContact=a.confessed=a.replyDay=c.day();
                a.change(16);a.state=CONSENT;a.reply=BLESSING;
                h.pair=0;h.parents=1;FamilyLife.promise(c,0,WEDDING_SITE);h.waiting=60;
                move(c,WEDDING_SITE,14);
                sign(c,WEDDING,12,180);
                move(c,FIRST,1);
            }
            case TOGETHER->{
                var h=c.household;
                check(!h.present(c,0)&&h.place(c,0)==WEDDING_SITE,"spouse already followed");
                move(c,WEDDING_SITE,0);
                check(h.present(c,0),"no one to invite");
                sign(c,HOME_LIFE,INVITE,0);
            }
            case FORMER->{move(c,NEXT,14);sign(c,HOUSE,EXCHANGE,-90);}
            case MOVED->{}
        }
        move(c,visit.site,0);
        verify(c,visit);
    }
    public static void verify(Campaign c,Visit visit){
        title(c,visit.deed);
        var h=c.household;
        check(c.here==visit.site&&h.married(0)==visit.wed&&h.partner()==(visit.wed?0:-1),"wrong visit "+visit);
        check(h.plans.domestic==(visit.wed&&visit!=Visit.APART)&&h.present(c,0)==visit.resident&&
            h.place(c,0)==(h.plans.domestic?visit.deed:WEDDING_SITE)&&!h.travelling(0),"wrong residence "+visit);
        for(int site:new int[]{FIRST,NEXT,WEDDING_SITE}){
            var home=h.address(c,site);
            check(site==visit.deed?lot(c,site).equals(home):home==null,"wrong plot "+visit+" "+site+" "+home);
        }
    }
}
