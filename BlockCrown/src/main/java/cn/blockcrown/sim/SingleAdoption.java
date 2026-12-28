package cn.blockcrown.sim;

import java.util.List;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.FamilyPlanning.*;

/** Registration in the player's own name. A signature is independent of a
 * subsequent proposal, marriage, separation or change of surname. The parent
 * id is never inferred from whoever happens to be present at arrival. */
final class SingleAdoption {
    private SingleAdoption(){}
    static final int ASK=21;
    static boolean pending(Household h){return h.plans.soloAt>0;}
    static boolean possible(Household h){return !h.married()&&h.issue<2&&h.expect==0&&!pending(h);}
    private static String obstacle(Campaign c,Household h){
        return c.here==h.house&&TownHouse.open(c,h)&&FamilyLife.eligible(c)&&!c.residing()&&
            !c.mission.active()&&c.encounter<0&&!c.naval.afloat()&&!c.domain.underArms()?
            "":SideWords.ALONE_WHERE;
    }
    static void offer(Campaign c,Household h,Folio f){
        if(h.house<0||!possible(h))return;
        f.add(ASK,SideWords.ENQUIRE,SideWords.ALONE_HINT,obstacle(c,h));
    }
    static void ask(Campaign c,Household h){
        if(!possible(h)||!obstacle(c,h).isEmpty())return;
        h.plans.seeking=true;c.message=SideWords.SINGLE_HEAD;
    }
    private static String nameFor(Campaign c,Household h,int age){
        return FamilyGrowth.savedName(candidate(c,h,h.issue,-1,age));
    }
    private static String contract(Campaign c,Household h,int age,int date){
        return (h.plans.seeking?SideWords.DATE_RECORD:SideWords.DATE_SIGN).replace(FamilyText.CHILD,nameFor(c,h,age))
            .replace(FamilyText.YEARS,Integer.toString(age)).replace(FamilyText.DAY,Integer.toString(date));
    }
    static void families(Campaign c,Household h,Folio f){
        var plans=h.plans;
        if(pending(h)){
            if(c.day()>=plans.soloAt)f.line(SideWords.ALONE_WAIT.replace(FamilyText.CHILD,nameFor(c,h,plans.soloAge)));
            else f.line(contract(c,h,plans.soloAge,plans.soloAt));
            return;
        }
        f.sub=SideWords.SINGLE_HEAD;
        f.line(SideWords.ADOPT_INTRO);
        for(int action:new int[]{2,OLDER,TEEN}){
            int age=ageFor(action);
            f.add(action,SideWords.ADOPTION_OFFER.replace(FamilyText.CHILD,nameFor(c,h,age))
                    .replace(FamilyText.YEARS,Integer.toString(age)),SideWords.CANDIDATE_DAY,obstacle(c,h));
        }
        f.add(3,SideWords.ALONE_END,SideWords.NO_SIGN,c.domain.underArms()||c.encounter>=0?SideWords.SETTLE_REJECT:"");
    }
    static List<String> review(Campaign c,int id,int a){
        Household h=c.household;
        if(id==HOUSE&&a==ASK)return List.of(SideWords.NO_SIGN);
        if(id!=CHILDREN||!h.plans.seeking||!adoption(a))return null;
        return ChildNotes.review(c,a,-1,contract(c,h,ageFor(a),c.day()+14));
    }
    static void choose(Campaign c,Household h,int action){
        var plans=h.plans;
        if(!plans.seeking||!possible(h))return;
        if(action==3){plans.seeking=false;c.message=SideWords.NO_SIGN;return;}
        if(!adoption(action)||!obstacle(c,h).isEmpty())return;
        plans.seeking=false;plans.soloAt=c.day()+14;plans.soloAge=ageFor(action);
        h.remember(c,-1,SideWords.SINGLE_HEAD,contract(c,h,plans.soloAge,plans.soloAt));
    }
    /** The house can change hands during the wait. Delay until a safe
     * permanent home is available, without rerolling the chosen identity. */
    static void day(Campaign c,Household h){
        if(!pending(h)||c.day()<h.plans.soloAt||!TownHouse.open(c,h))return;
        int n=h.issue++,years=h.plans.soloAge;
        h.plans.soloAge=h.plans.soloAt=0;
        h.births[n]=c.day()-YEAR*years;h.mother[n]=-1;h.adoptions|=1<<n;h.steps[n]=years>6?4:3;
        var k=h.growth.children[n];k.adoptedAt=years;k.hereByChoice=true;
        h.growth.arrived(c,h,n);
        String who=h.growth.title(c,h,n);
        String title=SideWords.ADOPT_TITLE.replace(FamilyText.CHILD,who);
        String text=(years==6?SideWords.ALONE_SIX:years==10?SideWords.ONE_TEN:SideWords.ALONE_TEEN)
            .replace(FamilyText.CHILD,who);
        c.honour.mark(c,Honour.CARE,1,title);
        h.version++;h.remember(c,-1,title,text);
        c.chronicle.add(c,0,title,text);
    }
    static boolean valid(Campaign c,Household h){
        var plan=h.plans;int age=plan.soloAge,day=plan.soloAt;
        if(plan.seeking&&!possible(h))return false;
        if(day==0)return age==0;
        return day>14&&(long)day<=c.day()+14L&&(age==6||age==10||age==14)&&
            h.expect==0&&h.issue<2&&!plan.seeking;
    }
}
