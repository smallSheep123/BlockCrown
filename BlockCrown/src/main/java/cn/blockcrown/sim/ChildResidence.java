package cn.blockcrown.sim;

import static cn.blockcrown.sim.FamilyGrowth.*;
import static cn.blockcrown.sim.Household.*;

/** Parentage is immutable. Residence, refuge, paid occupation and appointment
 * are separate so a parent's captivity cannot shut down an adult's household.
 * Optional site fields on the child store index+1. Old saves use zero. */
final class ChildResidence {
    static final int MOVE=27, BACK=28;
    private ChildResidence(){}
    static boolean solo(Household h,int n){return h.mother[n]<0;}
    static boolean follows(Household h,int n){
        var k=h.growth.children[n];
        return !solo(h,n)&&!k.hereByChoice&&k.refuge==0&&k.root==0&&k.post==0;
    }
    static boolean held(Household h,int n){
        return follows(h,n)&&h.married(h.mother[n])&&h.held>=0;
    }
    static int place(Campaign c,Household h,int n){
        Child k=h.growth.children[n];
        if(k.travelling(c.day()))return -1;
        if(k.post!=0)return k.at();
        if(k.root!=0)return k.root-1;
        if(k.refuge!=0)return k.refuge-1;
        return k.hereByChoice?h.house:h.place(c,h.mother[n]);
    }
    static boolean present(Campaign c,Household h,int n){
        if(!FamilyLife.eligible(c)||c.mission.active()||c.naval.afloat()||c.domain.underArms())return false;
        Child k=h.growth.children[n];
        if(k.travelling(c.day())||held(h,n)||place(c,h,n)!=c.here)return false;
        if(follows(h,n))return h.present(c,h.mother[n]);
        return k.post==0||operating(c,k.at());
    }
    static String milestone(Campaign c,Household h,int n,int step){
        return step==4?SideWords.MILE_CHILD.replace(FamilyText.CHILD,h.growth.title(c,h,n)):"";
    }
    static boolean valid(Campaign c,Household h,int n,Child k){
        if(k.root<0||k.root>48||k.refuge<0||k.refuge>48||k.escaped<0||k.escaped>48||
            k.moved<0||k.moved>c.day())return false;
        if(n>=h.issue)return !k.hereByChoice&&k.moved==0&&k.root==0&&k.refuge==0&&k.escaped==0;
        if(solo(h,n)&&(!adopted(h,n)||k.adoptedAt==0||!k.hereByChoice&&k.root==0))return false;
        if(k.root!=0&&(k.job==0||k.hereByChoice||k.refuge!=0))return false;
        if((k.refuge>0)!=(k.escaped>0)||k.refuge>0&&(k.refuge==k.escaped||k.job>0))return false;
        return k.moved==0||k.moved<=k.decided;
    }
    static int version(Campaign c,Household h,int n,int r){
        var k=h.growth.children[n];
        int at=place(c,h,n);
        r=((r*53+k.root)*53+k.refuge)*53+k.escaped;
        r=((r*113+k.moved)*53+at+1)*2+(k.hereByChoice?1:0);
        r=(r*2+(accessible(c,at)?1:0))*2+(present(c,h,n)?1:0);
        return r*2+(accessible(c,h.place(c,h.mother[n]))?1:0);
    }
    static String why(Campaign c,Household h,int n){
        int at=place(c,h,n);
        if(at<0||!accessible(c,at))return SideWords.NOWHERE;
        return SideWords.MEET_CHILD.replace(FamilyText.SITE,Folio.site(c,at))
            .replace(FamilyText.CHILD,h.growth.title(c,h,n));
    }
    private static String locked(Campaign c,Child k){
        return k.moved>0?Folio.delay(c,k.moved+7):"";
    }
    static void homeOptions(Campaign c,Household h,int n,Folio f){
        Child k=h.growth.children[n];
        if(k.job!=0||k.travelling(c.day()))return;
        if(k.hereByChoice&&k.refuge==0&&h.house<0)f.line(SideWords.NOWHERE);
        if(k.refuge==0&&h.house>=0&&!held(h,n)){
            if(k.hereByChoice)f.line(SideWords.HOME_FIXED);
            else f.line(SideWords.STAY_WHO.replace(FamilyText.PERSON,name(h.mother[n])));
        }
        if(k.refuge>0)f.line(SideWords.REFUGE_NOTE.replace(FamilyText.SITE,Folio.site(c,k.refuge-1)));
        if(solo(h,n)||h.house<0&&!k.hereByChoice&&k.refuge==0)return;
        String previous=name(h.mother[n]);
        boolean same=atHouse(c,h,n);
        String block=locked(c,k);
        if(block.isEmpty()&&k.decided==c.day())block=SideWords.ACTIVE_DAY;
        if(block.isEmpty()&&(!FamilyLife.eligible(c)||c.mission.active()||c.naval.afloat()||c.domain.underArms()||
            h.house>=0&&c.here!=h.house))block=SideWords.HOME_WAIT;
        if(!k.hereByChoice||k.refuge>0){
            if(h.house>=0)f.add(MOVE,same?SideWords.WISH_WITH:SideWords.COME_LIVE.replace(FamilyText.SITE,Folio.site(c,h.house)),
                same?SideWords.STAY_WITH_INFO:SideWords.COME_HINT,!TownHouse.open(c,h)?SideWords.HOME_WAIT:block);
        }
        if(k.hereByChoice||k.refuge>0)f.add(BACK,(h.place(c,h.mother[n])==place(c,h,n)?SideWords.STAY_PARENT:SideWords.OTHER_HOME).replace(FamilyText.PERSON,previous),
            SideWords.FOLLOW_HINT.replace(FamilyText.PERSON,previous),
            !accessible(c,h.place(c,h.mother[n]))||h.married(h.mother[n])&&h.held>=0?SideWords.NOWHERE:block);
    }
    static boolean atHouse(Campaign c,Household h,int n){
        return h.house>=0&&place(c,h,n)==h.house&&present(c,h,n);
    }
    static void workOption(Campaign c,Household h,int n,Folio f,String block){
        Child k=h.growth.children[n];
        if(k.post!=0||!k.working(c.day())||c.here==place(c,h,n)||c.here<0)return;
        if(block.isEmpty())block=locked(c,k);
        if(block.isEmpty()&&!FamilyLife.eligible(c))block=SideWords.SITE_LOCK;
        String town=Folio.site(c,c.here);
        f.add(MOVE,SideWords.SITE_HERE.replace(FamilyText.SITE,town),SideWords.SITE_MOVE.replace(FamilyText.SITE,town),block);
    }
    static void establish(Campaign c,Household h,int n){
        var k=h.growth.children[n];
        int at=place(c,h,n);
        if(!site(at))return;
        k.hereByChoice=false;k.root=at+1;k.refuge=k.escaped=0;
    }
    static String move(Campaign c,Household h,int n,int id,int action){
        Child k=h.growth.children[n];
        String who=h.growth.title(c,h,n);
        boolean wasHere=present(c,h,n);
        boolean same=atHouse(c,h,n),together=h.place(c,h.mother[n])==place(c,h,n),escaping=k.refuge>0;
        k.moved=c.day();k.refuge=k.escaped=0;
        if(topic(id)==LIVELIHOOD){
            k.hereByChoice=false;k.root=c.here+1;k.posted=c.day();
            return FamilyGrowth.spoken(who+Household.INCOMING,SideWords.REPLY_SITE.replace(FamilyText.SITE,Folio.site(c,c.here)));
        }
        k.hereByChoice=action==MOVE;
        if(action==BACK)return (together?SideWords.WITH_PARENT:SideWords.COME_BACK).replace(FamilyText.CHILD,who)
            .replace(FamilyText.PERSON,name(h.mother[n]));
        int age=years(c,h,n);
        String city=Folio.site(c,h.house);
        if(age<9)return (same?SideWords.WITH_SMALL:SideWords.COME_SMALL).replace(FamilyText.CHILD,who).replace(FamilyText.SITE,city);
        return FamilyGrowth.spoken(who+(wasHere?"":Household.INCOMING),
            (same?(age<16?SideWords.TUCK:SideWords.ADULT_TUCK):escaping?SideWords.CIRCLE:age<16?SideWords.COME_NINE:SideWords.NEW_ACCEPT).replace(FamilyText.SITE,city));
    }
    static void shelter(Campaign c,Household h,int from){
        int to=FamilyTable.escape(c,from);
        if(!site(to))return;
        for(int n=0;n<h.issue;n++){
            Child k=h.growth.children[n];
            if(years(c,h,n)>=16||k.travelling(c.day())||place(c,h,n)!=from)continue;
            k.refuge=to+1;k.escaped=from+1;
        }
    }
    static void clearRefuge(Campaign c,Household h,int n){
        var k=h.growth.children[n];
        if(k.refuge==0||!safe(c,k.escaped-1))return;
        int original=k.hereByChoice?h.house:h.place(c,h.mother[n]);
        if(!accessible(c,original)||!k.hereByChoice&&h.married(h.mother[n])&&h.held>=0)return;
        k.refuge=k.escaped=0;h.version++;
    }
    static boolean escaped(Household h,int from){
        for(int n=0;n<h.issue;n++)if(h.growth.children[n].escaped==from+1&&h.growth.children[n].refuge!=0)return true;
        return false;
    }
}
