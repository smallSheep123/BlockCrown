package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.HomesteadStage.*;

/** Two isolated households. Only the initial engagement is staged by
 * DoorstepStage. Real council options assign addresses and occupations,
 * and the normal family calendar handles arrival, travel and birthdays. */
public final class ResidentsStage {
    private ResidentsStage(){}
    public enum Visit {
        // The masks use adoption order, not their order on the screen.
        HOME(FIRST,FIRST,1,0,0), AWAY(FIRST,FIRST,0,0,-1),
        SIBLINGS(FIRST,FIRST,3,0,1), OLD(FIRST,FIRST,2,0,-1),
        STREET(NEXT,FIRST,0,1,0), MOVED(NEXT,NEXT,3,0,-1),
        FAMILY(FIRST,FIRST,1,0,0), COLUMN(FIRST,FIRST,0,1,-1);
        public final int site,deed,inside,outside,click;
        Visit(int site,int deed,int inside,int outside,int click){
            this.site=site;this.deed=deed;this.inside=inside;this.outside=outside;this.click=click;
        }
        public boolean fresh(){return this==HOME||this==FAMILY;}
        public boolean married(){return this==FAMILY||this==COLUMN;}
        public boolean room(){return this!=STREET&&this!=COLUMN;}
        public int page(){return click<0?0:click==0?GROWTH:YOUNGER;}
    }
    private static void check(boolean ok,String hint){if(!ok)throw new AssertionError(hint);}
    private static void sign(Campaign c,int id,int action,int change){
        var sheet=Council.page(c,id);
        check(sheet!=null,"missing page "+id);
        var o=Arrays.stream(sheet.options()).filter(a->(a.packet()&31)==action)
            .findFirst().orElseThrow(()->new AssertionError("no action "+id+"/"+action));
        check(o.available(),"disabled "+o);
        int gold=c.gold,rev=c.household.version;
        c.command("council",id,o.packet());
        check(c.paused&&c.household.version>rev&&c.gold==gold+change&&c.household.valid(c),
            "unsigned action "+id+"/"+action);
    }
    private static void days(Campaign c,int n){
        check(n>=0,"backwards clock");
        for(;n>0;n-=28)TiesStage.move(c,c.here,24*Math.min(28,n));
    }
    private static void adopt(Campaign c,int action,int age,boolean alone){
        var h=c.household;int n=h.issue;
        sign(c,alone?HOUSE:HOME_LIFE,alone?SingleAdoption.ASK:FamilyPlanning.OPEN_TALK,0);
        String promised=FamilyGrowth.savedName(FamilyPlanning.candidate(c,h,n,alone?-1:h.pair,age));
        sign(c,CHILDREN,action,0);
        days(c,14);
        check(h.issue==n+1&&h.mother[n]==(alone?-1:h.pair)&&h.growth.children[n].adoptedAt==age&&
            h.growth.title(c,h,n).equals(promised),"different arrival");
    }
    public static void next(Campaign c,Visit v){
        switch(v){
            case HOME,FAMILY->{
                DoorstepStage.next(c,DoorstepStage.Visit.VACANT);
                DoorstepStage.next(c,DoorstepStage.Visit.OWNER);
                if(v==Visit.HOME){
                    adopt(c,17,14,true);adopt(c,2,6,true);days(c,14);
                }else{
                    DoorstepStage.next(c,DoorstepStage.Visit.APART);
                    DoorstepStage.next(c,DoorstepStage.Visit.TOGETHER);
                    days(c,1);adopt(c,16,10,false);
                }
            }
            case AWAY->{
                sign(c,758,10,-60);days(c,1);sign(c,760,16,0);
                days(c,28); // A letter on day 28 is not a person at home.
            }
            case SIBLINGS->{
                days(c,1);check(ChildResidence.present(c,c.household,0),"absent after return");
                days(c,c.household.births[1]+9*Household.YEAR-c.day());
                sign(c,762,22,0);days(c,56);
            }
            case OLD->{
                TiesStage.move(c,NEXT,0);
                sign(c,762,27,0);
            }
            case STREET->{}
            case MOVED->sign(c,HOUSE,EXCHANGE,-90);
            case COLUMN->sign(c,HOME_LIFE,FOLLOW_ORDER,0);
        }
        TiesStage.move(c,v.site,0);
        verify(c,v);
    }
    public static void verify(Campaign c,Visit v){
        var h=c.household;var k=h.growth.children[0];
        check(c.here==v.site&&h.houseSite()==v.deed&&h.deed&&h.valid(c)&&c.career.realm<0&&
            c.domain.held(c)==0&&h.partner()==(v.married()?0:-1)&&h.issue==(v.married()?1:2),
            "wrong household "+v);
        check(h.travelling(0)==(v==Visit.COLUMN)&&h.plans.domestic==(v==Visit.FAMILY)&&
            h.mother[0]==(v.married()?0:-1)&&h.mother[1]<0,"wrong parents "+v);
        check((h.address(c,v.site)!=null)==(v.deed==v.site),"wrong address "+v);
        int visible=0;
        for(int n=0;n<h.issue;n++){
            boolean visibleAge=FamilyGrowth.years(c,h,n)>=9;
            var portrait=KinPortrait.of(c,n);
            check((portrait!=null)==visibleAge,"age or portrait mismatch "+n);
            if(visibleAge&&ChildResidence.present(c,h,n))visible|=1<<n;
            var expected=(v.inside&(1<<n))!=0?KinPortrait.Location.HOUSE:
                (v.outside&(1<<n))==0?KinPortrait.Location.ABSENT:
                v==Visit.COLUMN?KinPortrait.Location.FOLLOWING:KinPortrait.Location.MARKET;
            check(KinPortrait.where(c,n,v.site)==expected,"wrong projection "+v+" child="+n+" expected="+expected);
        }
        check(visible==(v.inside|v.outside),"effective residents "+visible+" "+v);
        if(v==Visit.HOME||v==Visit.AWAY)check(KinPortrait.of(c,1)==null,"six year old");
        if(v==Visit.AWAY)check(k.travelling(c.day())&&k.letter>0&&ChildResidence.place(c,h,0)<0,"traveller");
        if(!v.married()&&v!=Visit.HOME&&v!=Visit.AWAY){
            check(k.working(c.day())&&k.vocation()==1&&k.post==0&&
                k.root==(v==Visit.SIBLINGS?FIRST:NEXT)+1&&KinPortrait.of(c,1).age()==9,"wrong work address");
        }
        if(v.click>=0){
            var page=Council.page(c,v.page());
            var face=KinPortrait.of(c,v.click);
            check(page!=null&&page.place()==v.site&&face.name().equals(page.title()),"wrong indexed page "+v);
            if(!v.married())SingleStage.checkPage(page);
        }
    }
}
