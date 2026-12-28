package cn.blockcrown.sim;

import static cn.blockcrown.sim.FamilyChecks.*;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.ServiceSteps.choice;
import static cn.blockcrown.sim.WeddingPlans.*;

/** All transitions use the same page and signed actions the two client books use.
 * No special social status, forced leave, wedding speech, feast, children or
 * proximity to a childhood home is assumed in the open betrothal path. */
public final class WeddingPlanChecks {
    private WeddingPlanChecks(){}
    private static int checks,orders,declined,restores;
    private static void check(boolean x,String msg){checks++;if(!x)throw new AssertionError(msg);}
    private static void sign(Campaign c,int page,int code){
        var option=choice(c,page,code);
        check(option.available(),page+"/"+code+" blocked "+option.blocked());
        pick(c,page,code);orders++;
    }
    private static Campaign load(Campaign c){
        restores++;
        return save(c);
    }
    private static void locked(Campaign c,int page,int code){
        var o=choice(c,page,code);
        check(!o.available()&&!o.blocked().isBlank(),"missing reason "+page+"/"+code);
        stale(c,page,o.packet());
    }
    private static void stale(Campaign c,int page,int packet){
        Household h=c.household;
        int silver=c.gold,before=h.version,at=h.due,seat=h.wedding,notes=h.history().size();
        c.command("council",page,packet);
        check(before==h.version&&silver==c.gold&&h.due==at&&h.wedding==seat&&notes==h.history().size(),"stale "+page+"/"+(packet&31));
        declined++;
    }
    private static Campaign first(int i){
        Campaign c=choose(i);speak(c,i,Courtship.DECLARE);
        days(c,1);speak(c,i,Courtship.VISIT);
        days(c,1);
        check(c.household.people[i].reply==BLESSING,"no consent");
        sign(c,FamilyPages.KIN+i,FLEXIBLE);
        var h=c.household;
        check(h.openDate()&&h.betrothed()&&h.weddingDay()==0&&h.pledged==c.day(),"mandatory date");
        check(!h.ceremony(c,h.venue())&&h.people[i].line.equals("openDate"),"open ceremony "+i);
        check(!FamilyWords.get(i,"openDate").isBlank(),"blank promise");
        return load(c);
    }
    private static void unrushed(int i){
        Campaign c=first(i);
        sign(c,WEDDING,11);
        var h=c.household;
        int old=h.people[i].affinity;
        locked(c,WEDDING,12);
        check(Council.entries(c,Council.KINSHIP).stream().noneMatch(e->e.id()==WEDDING&&e.hot()),"rush");
        days(c,180);
        check(h.betrothed()&&h.due==0&&h.missed==0&&h.guestMask==0&&h.travelFlags==0&&h.parents<0&&
            h.people[i].affinity>=old&&!h.ceremony(c,h.wedding),"forced event "+i);
        check(FamilyWords.at(c,i,"waiting").equals(FamilyWords.get(i,"holdDate")),"stale date speech");
        c=load(c);h=c.household;
        int oldDue=choice(c,WEDDING,LONG).packet();
        sign(c,WEDDING,SHORT);
        check(h.due==c.day()+3,"short");
        stale(c,WEDDING,oldDue);
        if(h.guestMask!=0){
            locked(c,WEDDING,PRIVATE_VOW);locked(c,WEDDING,UNSCHEDULE);
            locked(c,WEDDING,LONG);
            locked(c,WEDDING,9);locked(c,WEDDING,10);
        }
        int purse=c.gold;c.gold=719;
        sign(c,WEDDING,9);
        c.gold=purse;
        sign(c,WEDDING,LONG);check(h.due==c.day()+28,"long");
        sign(c,WEDDING,FORTNIGHT);check(h.due==c.day()+14,"fortnight");
        sign(c,WEDDING,UNSCHEDULE);
        check(h.openDate()&&h.waiting==60&&h.guestMask==0&&!h.ceremony(c,h.wedding),"retained party");
        if(h.wedding!=0){
            int before=h.wedding;
            sign(c,WEDDING,7);check(h.wedding==0&&h.due==0,"venue implied date");
            locked(c,WEDDING,PRIVATE_VOW);
            sign(c,WEDDING,5);
            check(h.wedding==before&&h.openDate(),"venue failed to return");
        }
        see(c,i);
        var original=choice(c,WEDDING,PRIVATE_VOW);
        c.career.wounds=1;
        locked(c,WEDDING,PRIVATE_VOW);
        c.career.wounds=0;
        c.gold=0;stale(c,WEDDING,original.packet());
        check(h.parents<0,"involuntary history");
        sign(c,WEDDING,PRIVATE_VOW);
        check(h.people[i].line.equals("signed")&&h.greeting(c,i).equals(FamilyWords.get(i,"signed")),"unpaid vow");
        check(h.married(i)&&!h.openDate()&&h.parents<0&&h.waiting==0&&h.partyMask==0&&
            h.visitors==0&&!h.ceremony(c,h.wedding)&&h.guestMask==0&&h.affinity==14&&c.gold==240,"private wedding");
        check(h.plans.residencePending&&h.issue==0&&h.expect==0,"distributed lives");
        c=load(c);days(c,1);see(c,i);h=c.household;
        sign(c,HOME_LIFE,SEPARATE);
        check(h.separated>0&&h.plans.trial&&!h.active()&&h.apartUntil==c.day()+7&&
            h.people[i].line.equals("trial")&&h.plan==WORK&&h.land<0,"involuntary rupture");
        check(Household.serious(i,FamilyWords.get(i,"trial")),"smiled at separation");
        locked(c,HOME_LIFE,4);locked(c,HOME_LIFE,5);
        c=load(c);days(c,6);see(c,i);locked(c,HOME_LIFE,4);
        days(c,1);see(c,i);
        Campaign leave=load(c);
        sign(c,HOME_LIFE,4);
        check(c.household.active()&&!c.household.plans.trial&&c.household.people[i].line.equals("trialBack")&&
            c.household.plans.residencePending,"no return");
        load(c);
        sign(leave,HOME_LIFE,5);
        check(!leave.household.married()&&!leave.household.plans.trial&&leave.household.people[i].state==FORMER&&
            leave.household.reconsider==leave.day()+YEAR,"no part");
        load(leave);
    }
    private static void blockedRoads(){
        Campaign c=promise(0);var h=c.household;
        int flag=c.sites.get(h.wedding).faction;int side=(flag+2)%8;
        c.career.realm=side;c.domain.war(side,flag,true);
        check(safe(c,h.wedding)&&!accessible(c,h.wedding)&&FamilyLife.disrupted(c,h),"road is open");
        days(c,34);
        check(h.ceremonyShifted&&h.missed==0&&h.betrothed(),"war became a breach");
        locked(c,WEDDING,PRIVATE_VOW);
        c.domain.war(side,flag,false);
        Campaign same=load(c);see(same,0);
        check(!WeddingPlans.late(same,same.household),"reopened today");
        sign(same,WEDDING,PRIVATE_VOW);
        check(same.household.affinity==14,"penalized on reopening");load(same);
        days(c,1);
        check(!h.ceremonyShifted&&h.due==c.day()+3&&h.missed==0,"road did not reopen");
        c.career.wounds=9;days(c,1);
        check(h.due==c.day()+10&&h.missed==0,"injury");
        c.career.wounds=0;
        sign(c,WEDDING,UNSCHEDULE);
        days(c,50);check(h.openDate()&&!h.ceremonyShifted&&h.missed==0,"medical appointment retained");
        load(c);
    }
    private static void invitation(){
        Campaign c=promise(0);
        var h=c.household;
        sign(c,WEDDING,11);
        days(c,11);
        int first=h.due;
        check(h.guestMask!=0&&h.plans.invitationDay==first,"no journey");
        int flag=Integer.numberOfTrailingZeros(h.travelFlags);
        check(h.invitation(c,flag),"no writ");
        locked(c,WEDDING,9);locked(c,WEDDING,10);
        c.gold=719;
        sign(c,WEDDING,9);
        sign(c,WEDDING,FORTNIGHT);
        c.gold=3300;sign(c,WEDDING,11);
        days(c,11);c=load(c);h=c.household;
        check(h.plans.invitationDay==first&&h.guestMask!=0&&h.due!=first,"grant lost");
        for(int realm=0;realm<9;realm++)check(!h.invitation(c,realm),"renewed free access");
        days(c,3);see(c,0);
        int at=h.wedding;
        check(h.ceremony(c,at)&&h.seating(c)!=0,"guests refused even after rebooking");
        c.gold=719;check(!h.ceremony(c,at)&&h.seating(c)==0,"wedding on credit");
        c.gold=3000;c.renown=39;check(!h.ceremony(c,at)&&h.seating(c)==0,"rank");
        c.renown=60;c.career.rank=7;
        check(!h.ceremony(c,at)&&h.seating(c)==0,"private court hosted visitors");
        c.career.rank=0;
        sign(c,WEDDING,12);
        check(h.ceremony(c,at)&&h.seating(c)!=0&&h.invitation(c,Integer.numberOfTrailingZeros(h.travelFlags)),"paid writ");
        check(h.greeting(c,0).equals(FamilyWords.get(0,"signed")),"requested second signature");
        load(c);
    }
    private static void warMove(){
        Campaign c=first(0);sign(c,WEDDING,PRIVATE_VOW);days(c,1);
        var h=c.household;
        int site=h.place(c,0);int country=c.sites.get(site).faction;
        c.career.realm=(country+2)%8;visit(c,42);
        c.domain.war(c.career.realm,country,true);FamilyLife.situation(c,h);
        check((h.flags&Household.FLAG)!=0&&!h.visible(c,0),"expected conflict");
        locked(c,HOME_LIFE,1);locked(c,HOME_LIFE,2);locked(c,HOME_LIFE,SEPARATE);
        check(h.place(c,0)==site,"spouse crossed closed frontier");
        h.separate(c,28);
        check(Council.entries(c,Council.KINSHIP).stream().noneMatch(e->e.id()==WAR&&e.hot()),"urgent blocked choice");
        days(c,28);locked(c,HOME_LIFE,5);
        c.domain.war(c.career.realm,country,false);FamilyLife.situation(c,h);see(c,0);
        check(FamilyPages.review(c,HOME_LIFE,choice(c,HOME_LIFE,5)).contains(SideWords.APART_COST),"missing finality");
        sign(c,HOME_LIFE,4);load(c);
    }
    private static void late(){
        Campaign c=promise(1);var h=c.household;
        days(c,15);see(c,1);
        locked(c,WEDDING,UNSCHEDULE);locked(c,WEDDING,LONG);
        locked(c,WEDDING,7);
        var words=FamilyPages.review(c,WEDDING,choice(c,WEDDING,PRIVATE_VOW));
        check(words.contains(SideWords.DATED_BARE),"missing delay warning");
        sign(c,WEDDING,PRIVATE_VOW);
        check(h.affinity==12,"late private signing");
        load(c);
    }
    public static void main(String[] argv)throws ReflectiveOperationException{
        codec();
        for(int i=0;i<COUNT;i++)unrushed(i);
        blockedRoads();late();invitation();warMove();
        System.out.println("WEDDING_PLANS_OK checks="+checks+" orders="+orders+" rejected="+declined+" restored="+restores+" couples="+COUNT);
    }
}
