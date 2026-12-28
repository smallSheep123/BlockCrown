package cn.blockcrown.sim;

import java.util.HashSet;
import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.FamilyTableChecks.*;
import static cn.blockcrown.sim.FamilyPlanning.*;
import static cn.blockcrown.sim.ServiceSteps.choice;

/** A couple can leave a decision open across years and save boundaries. */
public final class FamilyPlanningChecks {
    private static int count,signed,restored;
    private static void ok(boolean pass,String key){
        count++;if(!pass)throw new AssertionError(key);
    }
    private static Campaign copy(Campaign c){
        var b=save(c);
        if(b!=c)restored++;
        return b;
    }
    private static void wait(Campaign c,int days){
        for(int i=0;i<days;i++){
            c.time+=PER_DAY;c.household.day(c);
            ok(c.household.valid(c),"invalid on day "+c.day());
        }
    }
    private static boolean listed(Campaign c){
        return Council.entries(c,Council.HOMES).stream().anyMatch(e->e.id()==CHILDREN);
    }
    private static void hidden(Campaign c){
        ok(!listed(c)&&Council.page(c,CHILDREN)==null&&!discussing(c),"uninvited nursery");
    }
    private static boolean offers(Campaign c,int id,int a){
        var page=Council.page(c,id);
        return page!=null&&Arrays.stream(page.options()).anyMatch(o->(o.packet()&31)==a);
    }
    private static void choose(Campaign c,int id,int a){
        var o=choice(c,id,a);var h=c.household;
        ok(o.available(),"unavailable "+id+" / "+a+" "+o.blocked());
        var proof=FamilyPages.review(c,id,o);
        if(id==CHILDREN&&(a<=3||a>=OLDER)||id==HOME_LIFE&&a>=OPEN_TALK)
            ok(proof!=null&&!proof.isEmpty()&&!String.join(" ",proof).contains("{"),"missing review "+a);
        int before=h.version;
        c.command("council",id,o.packet());
        ok(h.version>before&&h.valid(c),"unsigned "+id+" / "+a+" "+c.message);
        int v=h.version,g=c.gold;
        c.command("council",id,o.packet());
        ok(h.version==v&&g==c.gold,"duplicated order");signed++;
    }
    private static void quiet(int i){
        var c=wed(i);hidden(c);int affection=c.household.affinity;
        choose(c,HOME_LIFE,KEEP_QUIET);
        ok(c.household.affinity==affection&&c.household.plans.quiet(),"penalty for deciding against parenthood");
        hidden(c);c=copy(c);wait(c,3*YEAR);hidden(c);
        var h=c.household;
        ok(h.married(i)&&h.issue==0&&h.expect==0&&h.plans.quiet()&&!offers(c,HOME_LIFE,KEEP_QUIET),"choice overwritten");
        choose(c,HOME_LIFE,OPEN_TALK);
        ok(listed(c)&&discussing(c),"reopen");
        int stale=choice(c,CHILDREN,1).packet();
        choose(c,CHILDREN,3);hidden(c);
        c.command("council",CHILDREN,stale);
        ok(h.expect==0&&!h.plans.quiet(),"defer");
        choose(c,HOME_LIFE,OPEN_TALK);
        c.command("council",CHILDREN,stale);
        ok(h.expect==0,"replayed old birth confirmation after reopening");
        choose(c,CHILDREN,QUIET);c=copy(c);hidden(c);
        ok(c.household.plans.quiet(),"lost negative answer");
        at(c,0);ok(!choice(c,HOME_LIFE,OPEN_TALK).available(),"remote discussion");
    }
    private static Campaign youngCouple(int i){
        var c=wed(i);c.time=PER_DAY+60;var h=c.household;
        h.marriage=c.day();h.lastVisit=c.day();h.hadThrone=false;
        h.observe(c);
        ok(h.valid(c),"bad date");
        return c;
    }
    private static void arrival(int i,int a){
        var c=youngCouple(i);var h=c.household;
        hidden(c);choose(c,HOME_LIFE,OPEN_TALK);ok(h.expect==0,"consent by opening");
        var candidates=new HashSet<String>();
        for(int option:new int[]{2,OLDER,TEEN}){
            String name=FamilyGrowth.savedName(candidate(c,h,0,i,ageFor(option)));
            ok(candidates.add(name)&&choice(c,CHILDREN,option).label().contains(name),"candidate collision");
        }
        String offered=choice(c,CHILDREN,a).label();
        String interview=a==1?"":FamilyPages.review(c,CHILDREN,choice(c,CHILDREN,a)).get(2);
        choose(c,HOME_LIFE,1);ok(h.travelling(i),"never started");
        choose(c,CHILDREN,a);
        int date=h.arrival,days=a==1?84:14,stop=a==1?28:3;
        ok(date==c.day()+days&&h.expect==(a==1?1:2)&&!discussing(c),"deadline");
        ok(!offers(c,HOME_LIFE,KEEP_QUIET)&&!offers(c,CHILDREN,a),"a second simultaneous promise");
        wait(c,days-stop-1);ok(h.travelling(i)&&h.issue==0,"early interruption");
        wait(c,1);ok(h.plans.resting()&&!h.travelling(i)&&h.plan==FOLLOW,"lost arrangement");
        int lodging=h.place(c,i);
        at(c,0);c=copy(c);h=c.household;
        ok(h.place(c,i)==lodging&&!h.present(c,i)&&!h.travelling(i),"lodging moved with party");
        wait(c,stop-1);ok(h.issue==0,"early arrival");
        wait(c,1);ok(h.issue==1&&h.expect==0&&h.arrival==0&&!h.plans.resting()&&h.travelling(i),"failed to return");
        var k=h.growth.children[0];int years=a==1?0:ageFor(a);
        ok(FamilyGrowth.years(c,h,0)==years&&k.adoptedAt==years,"wrong age");
        ok(k.craft==0&&k.trade==0&&k.tutor==0&&k.job==0&&k.trip==0&&!k.homeStudy&&!k.heard,"invented childhood");
        ok(k.given==0&&a==1||a!=1&&offered.contains(h.growth.title(c,h,0)),"changed name");
        ok(interview.equals(ChildNotes.prior(c,h,0)),"unmatched applicant");
        ok(childTabs(c,GROWTH).length==FamilyGrowth.tabs(years)+(years>=9&&ChildResidence.present(c,h,0)?1:0),"wrong topics for adoption");
        int[] tabs=childTabs(c,YOUNGER);
        ok(tabs.length==0,"phantom sibling");
        c=copy(c);h=c.household;wait(c,28);
        ok((a==1)==(FamilyLife.milestone(c,h)>=0&&a!=2),"stale infancy");
        if(a==1){
            var before=h.affinity;choose(c,CHILDREN,4);
            ok(h.steps[0]==1&&h.growth.children[0].care==1&&h.affinity>=before,"missed time together");
        }
    }
    private static void both(){
        var c=youngCouple(3);
        choose(c,HOME_LIFE,OPEN_TALK);choose(c,CHILDREN,OLDER);wait(c,14);
        var h=c.household;String first=h.growth.title(c,h,0);
        choose(c,HOME_LIFE,KEEP_QUIET);ok(listed(c)&&!offers(c,CHILDREN,1),"older child disappeared");
        choose(c,HOME_LIFE,OPEN_TALK);
        var offer=choice(c,CHILDREN,TEEN);
        ok(!offer.label().contains(first),"two siblings share a candidate");
        choose(c,CHILDREN,TEEN);wait(c,14);
        c=copy(c);h=c.household;
        ok(h.issue==2&&h.growth.title(c,h,0).equals(first)&&offer.label().contains(h.growth.title(c,h,1))&&
             FamilyGrowth.byAge(h,0)==1&&!offers(c,HOME_LIFE,OPEN_TALK),"slot follows age");
        wait(c,7*YEAR);
        for(var k:h.growth.children)ok(k.craft==0&&k.post==0&&k.job==0&&k.trip==0&&!k.homeStudy&&!k.heard,"automatic job");
        c.tales.companion=2;
        choose(c,FamilyGrowth.page(0,FamilyGrowth.LIVELIHOOD),22);
        choose(c,FamilyGrowth.page(1,FamilyGrowth.SCHOOL),24);
        wait(c,56);c=copy(c);h=c.household;
        var one=h.growth.children[0];var two=h.growth.children[1];
        ok(one.trade==1&&one.working(c.day())&&one.craft==0&&one.post==0&&one.tutor==0&&
            two.craft==2&&two.trade==0&&two.tutor==3&&two.job==0,"decisions crossed between siblings");
    }
    private static void decisionOrder(){
        var c=wed(0);var h=c.household;
        h.affinity=11;choose(c,HOME_LIFE,OPEN_TALK);
        ok(!choice(c,CHILDREN,1).available()&&!choice(c,CHILDREN,TEEN).available(),"unwilling partner");
        choose(c,CHILDREN,QUIET);h.affinity=15;choose(c,HOME_LIFE,OPEN_TALK);
        c.time+=25*YEAR*PER_DAY;
        ok(!offers(c,CHILDREN,1)&&offers(c,CHILDREN,OLDER),"adoption lost when older");
        choose(c,CHILDREN,3);
        h.detach(c,FORMER);hidden(c);ok(!h.plans.quiet()&&!h.plans.resting()&&h.valid(c),"new partner inherited plans");
        c=wed(3);h=c.household;
        choose(c,HOME_LIFE,OPEN_TALK);choose(c,CHILDREN,1);
        wait(c,84+12*YEAR);
        ok(h.steps[0]==0&&h.growth.children[0].care==0&&!offers(c,CHILDREN,4),"invented infant choice");
        int base=h.growth.children[0].close;
        wait(c,5*YEAR);ok(h.growth.children[0].close==base&&h.growth.children[0].job==0,"auto penalty");
    }
    private static void gap(boolean journeyBefore){
        int adult=FamilyGrowth.page(0,FamilyGrowth.LIVELIHOOD),school=FamilyGrowth.page(0,FamilyGrowth.SCHOOL);
        int journey=FamilyGrowth.page(0,FamilyGrowth.ROAD);
        var c=youngCouple(5);choose(c,HOME_LIFE,OPEN_TALK);choose(c,CHILDREN,TEEN);wait(c,14+2*YEAR);
        var h=c.household;var k=h.growth.children[0];
        if(journeyBefore){
            choose(c,school,9);wait(c,1);choose(c,journey,15);wait(c,29);
            String comment=FamilyWords.get(5,"sixteen").replace("{孩}",h.growth.title(c,h,0));
            ok(!body(c,adult).contains(comment),"claims years of tuition after a month");
        }
        choose(c,adult,20);int resume=c.day()+YEAR;
        ok(k.waitTo==resume&&!offers(c,adult,18)&&!offers(c,adult,23),"ignored postponement");
        if(!journeyBefore){
            ok(offers(c,school,9)&&!choice(c,school,9).available(),"two big decisions in one day");
            wait(c,1);choose(c,school,9);wait(c,1);choose(c,journey,30);
            wait(c,1);choose(c,journey,16);c=copy(c);k=c.household.growth.children[0];
            ok(k.travelling(c.day())&&k.delayed,"journey during time off");
            int sent=c.day();wait(c,28);
            ok(k.letter==sent+28&&k.travelling(c.day())&&!offers(c,adult,18),"lost letter");
            c=copy(c);wait(c,1);k=c.household.growth.children[0];
            ok(!k.travelling(c.day())&&k.waitTo==resume&&!offers(c,adult,18),"early commitment");
        }
        wait(c,resume-c.day()-1);ok(!offers(c,adult,18),"short year");
        wait(c,1);ok(!offers(c,adult,20),"second automatic extension");
        choose(c,adult,19);wait(c,28);c=copy(c);
        ok(c.household.growth.children[0].working(c.day()),"study failed to lead to chosen job");
    }
    public static void main(String[] args){
        for(int i=0;i<COUNT;i++){
            quiet(i);
            for(int candidate:new int[]{1,2,OLDER,TEEN})arrival(i,candidate);
        }
        both();decisionOrder();gap(true);gap(false);
        System.out.println("FAMILY_PLANNING_OK checks="+count+" signed="+signed+" restored="+restored+" households=8 arrivals=32");
    }
}
