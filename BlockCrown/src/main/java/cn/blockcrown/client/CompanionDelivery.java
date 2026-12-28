package cn.blockcrown.client;

import cn.blockcrown.sim.Aftermath;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Roadfolk;
import cn.blockcrown.sim.Tales;

import static cn.blockcrown.client.VisagePaint.*;

/**
 * Direction for a face-to-face P conversation. The same face can also read
 * a chapter, speak at council or sit by the fire. Those performances enter
 * with OTHER and keep their own timing. No dialogue text selects a mood.
 */
enum CompanionDelivery {
    OTHER(-1,0),
    TALK(Motion.GREET,0),
    ASKING(Motion.PONDER,0),
    PUBLIC_MEMORY(Motion.GREET,0),
    CARE(Motion.COMFORT,2),
    AMENDS(Motion.COMFORT,1),
    REGRET(Motion.CALM,3),
    WITNESS(Motion.CALM,5),
    LOSS(Motion.CALM,5),
    SILENT(Motion.CALM,4);

    final int motion,lower;
    CompanionDelivery(int motion,int lower){this.motion=motion;this.lower=lower;}
    boolean quiet(){return lower>0;}

    /** Keep the order in Tales.conversation and Tales.hoursTogether.
     * In particular a historical choice does not take over every future visit. */
    static CompanionDelivery current(Campaign c,int id){
        if(c.stories.silent(id)||c.stories.vanished(id))return SILENT;
        var friend=c.tales.links[id];
        if(c.stories.estranged(id))return REGRET;
        if(c.stories.retired(id))return id==0||id==1?CARE:TALK;
        if(friend.phase==Tales.BROKEN)return REGRET;
        if(friend.phase==Tales.VERDICT)return ASKING;
        if(friend.phase!=Tales.FRIEND){
            if(friend.phase==Tales.OPEN&&id==0&&c.career.legacy!=1&&c.company.injured(c)>0)return CARE;
            return TALK;
        }
        if(!c.tales.with(id)){
            if(friend.trust<3)return REGRET;
            if(friend.day==c.day()&&friend.outcome==Tales.SELL)return REGRET;
            return TALK;
        }
        Aftermath a=friend.aftermath;
        if(a!=null&&a.choice==0&&!a.deferred){
            if(!a.won||a.dead+a.allies+a.guards>0)return LOSS;
            if(a.injured>0||id==0||id==1||id==4)return CARE;
            return ASKING;
        }
        if(a!=null&&a.choice!=0&&a.response(c,id)!=null){
            if(a.choice==Tales.ALTERNATIVE&&(id==4||id==7))return REGRET;
            return TALK;
        }
        // A witnessed death or defeat takes precedence over routine news.
        if(!c.wagon.memory(c,id).isEmpty())return LOSS;
        if(a!=null&&a.choice!=0&&a.counsel(c,id)!=null)return c.gold<c.wages()?CARE:TALK;
        if(c.company.injured(c)>0||c.foodDays()<2)return CARE;
        int rank=c.career.rank,day=c.career.rankDay;
        if(rank==7&&c.tales.knewBeforeCrown(c,id)){
            if(id==3&&c.here==Roadfolk.ALL[id].home()&&c.domain.siege>=0)return CARE;
            // Handing Lu over is personal, even for someone with a public
            // verdict. A signed escort, a failed attempt or a rumour is not.
            if(id==0&&c.stories.choice(0,3)==3&&!c.stories.failed(0,3))return WITNESS;
            if(friend.outcome==Tales.SELL)return id!=1&&c.stories.refunded(id)?AMENDS:REGRET;
            if(friend.outcome==Tales.PUBLIC)return PUBLIC_MEMORY;
            return TALK;
        }
        if(rank>=3&&rank<=6&&day>0&&day<=c.day()&&c.day()-day<7)return TALK;
        return c.domain.siege>=0?CARE:TALK;
    }

    /** Even a blink must keep a grave mouth. REST and ordinary BLINK return
     * to an individual's habitual expression, a smile on some faces. */
    int pause(boolean blink){return blink?QUIET_BLINK:CONCERN;}
    int syllable(int beat){return (beat&3)==2?LOW_VOWEL:SOFT_REPLY;}
}
