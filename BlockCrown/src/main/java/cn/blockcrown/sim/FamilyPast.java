package cn.blockcrown.sim;

import static cn.blockcrown.sim.Household.*;

/** Only a resolved decision enters this ledger. Each person can hear the news
 * once, even when the same event reaches the family by several different routes. */
final class FamilyPast {
    private FamilyPast(){}
    static final int SILENCE=1;
    static void observe(Campaign c){
        var q=c.stories;
        if(outcome(c,8,3,2))news(c,0,SILENCE,-4,"x13",true);
        if(outcome(c,8,3,3))news(c,0,2,-2,"x15",false);
        if(outcome(c,10,2,1)&&(q.context(c,10,2)&StoryVariants.THIRD)==0)
            news(c,1,1,-4,"x3",true);
        if(c.war.nations[1].ruler==2&&!c.compact.absent(c,2))news(c,1,2,0,"x4",false);
        var father=Dominion.lord(c,2);
        if(outcome(c,10,3,3)&&father!=null&&father.faction==Dominion.CROWN)news(c,1,4,0,"x5",false);
        if(q.stage(12)>=3&&(q.context(c,12,3)&StoryVariants.FIRST)==0){
            if(outcome(c,12,3,1))news(c,2,1,2,"x13",false);
            if(outcome(c,12,3,2))news(c,2,1,-1,"x14",false);
            if(outcome(c,12,3,3))news(c,2,1,-4,"x15",true);
        }
        if(outcome(c,13,3,1))news(c,2,2,-2,"x16",false);
        if(outcome(c,15,2,1))news(c,3,1,-2,"x3",false);
        if(outcome(c,15,2,3))news(c,3,1,2,"x4",false);
        if(c.war.nations[3].ruler==7&&!c.compact.absent(c,7))news(c,3,2,0,"x5",false);
        if(c.compact.absent(c,7)&&c.compact.detained(7)==Compact.HOUSE)news(c,3,4,0,"x6",false);
        if(outcome(c,16,2,1))news(c,4,1,-4,"x17",true);
        if(outcome(c,16,2,3))news(c,4,1,2,"x18",false);
        // In the already-open storehouse the same button abolishes the grain
        // levy. Read the variant signed then, never today's state of the store.
        if(outcome(c,16,3,2)){
            if(hidGranary(c))news(c,4,2,-4,"x19",true);
            else news(c,4,4,2,"x18",false);
        }
        var grain=c.household.people[4];
        if(grain.grainDue>0){
            if(q.stores(c)==1){
                grain.grainDue=0;
                if((grain.notice&16)!=0)news(c,4,32,4,"graindone",false);
            }else if(c.day()>=grain.grainDue)news(c,4,16,-4,"grainwait",false);
        }
        if(outcome(c,19,1,1))news(c,5,1,-2,"x12",false);
        if(outcome(c,19,1,2))news(c,5,1,2,"x11",false);
        if(outcome(c,19,2,2))news(c,5,2,0,"x9",false);
        if(outcome(c,19,3,1))news(c,5,4,0,"x10",false);
        if(outcome(c,21,3,3))news(c,6,1,-4,"x13",true);
        if(outcome(c,20,3,4)){
            var ruler=Dominion.lord(c,12);
            if(c.compact.absent(c,12)&&c.compact.detained(12)==Compact.EXILE)news(c,6,2,-4,"x15",false);
            else if(ruler!=null&&ruler.faction==Dominion.AMBER)news(c,6,2,-4,"x14",false);
        }
        if(c.household.people[6].chats>=6&&waterLedger(c))news(c,6,4,0,"x12",false);
        if(outcome(c,7,3,3))news(c,7,1,-4,"x8",true);
        if(outcome(c,22,3,3))news(c,7,2,-4,"x9",true);
        if(outcome(c,22,3,1))news(c,7,2,2,"x10",false);
    }
    private static void news(Campaign c,int id,int bit,int change,String key,boolean repair){
        var h=c.household;var a=h.people[id];
        if(a.met==0||a.closed()||a.limits!=0||(a.notice&bit)!=0)return;
        a.notice|=bit;
        if(repair)a.grievance|=bit;
        if(change!=0)a.change(change);
        if(id==3&&key.equals("x3"))a.unavailable=c.day();
        if(id==0&&key.equals("x15"))a.unavailable=c.day()+1;
        h.version++;
        if(!key.isBlank()&&!FamilyWords.get(id,key).isBlank()){
            // Never replace the line a person just spoke with a different
            // utterance when opening an old chapter on the day of first meeting.
            if(a.day==c.day()&&a.speaker==0){
                h.remember(c,id,Household.INCOMING,FamilyWords.get(id,key));
            }else h.reply(c,id,key,h.present(c,id)?0:2);
        }
    }
    // These choices are made in person. Merely opening the page, crossing a
    // border or seeing a preview cannot consume them.
    static boolean secondRequest(Campaign c,int i){
        if(i!=1)return false;
        var a=c.household.people[i];
        return a.choice==3&&a.fixed&&(a.notice&8)==0&&!a.closed()&&a.limits==0&&
            c.career.rank==7&&c.career.realm==Dominion.CROWN&&c.war.fighting(c,Dominion.CROWN)>0;
    }
    static boolean motherWrote(Campaign c,int i){
        if(i!=2)return false;
        var a=c.household.people[i];
        return a.choice==1&&(a.notice&4)==0&&!a.closed()&&a.limits==0&&
            c.day()>=a.disputed+3&&!noParent(c,i);
    }
    static boolean waterLedger(Campaign c){
        return c.stories.stage(20)>=2&&!c.stories.failed(20,2)&&!c.stories.issued(12);
    }
    static boolean hidGranary(Campaign c){
        return outcome(c,16,3,2)&&(c.stories.context(c,16,3)&(StoryVariants.FIRST|StoryVariants.SECOND))==0;
    }
    static boolean needsParent(Campaign c,int i){
        return i==0||i==3||i==4&&c.stories.stores(c)==0||i==5&&!outcome(c,19,3,1);
    }
    static String dispute(Campaign c,int i){
        if(i==4)return switch(c.stories.stores(c)){
            case 1->"第九仓的旧账";
            case 2->"何时分粮";
            default->DISPUTE[i];
        };
        return DISPUTE[i];
    }
    static String source(int i,int mask){
        return switch(i){
            case 0->"口令";
            case 1->"封河";
            case 2->"谁点的火";
            case 4->(mask&1)!=0?"抵命粮":"第九仓";
            case 6->"开闸";
            case 7->(mask&1)!=0?"口信":"骑手归鞍";
            default->"旧事";
        };
    }
}
