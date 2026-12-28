package cn.blockcrown.sim;

/** Rules in server ticks. Decisions use an actor's fighting style and previous
 * exchanges. No access to movement inputs, future rolls, or the campaign RNG. */
public final class Fencing {
    private Fencing(){}
    public static final int RAISE_MIN=2, RAISE_MAX=10, RETURN=24, REST=15;
    public static final int NO=0, COVER=1, SIDESTEP=2;
    public static final int READY=1, ANSWER=2, OPEN=3, TURNED=4, CHECKED=5, SAVED=6;

    public static int training(int role,boolean upgraded,boolean officer){
        if(officer)return 3;
        if(role==0)return upgraded?1:0;
        if(role==2)return 0;
        return upgraded?2:1;
    }
    public static boolean faces(double cosine){return Double.isFinite(cosine)&&cosine>.48;}
    public static double squaredReach(boolean mounted,int role,boolean riposte){
        if(mounted)return 13.25;
        if(riposte)return 7.3;
        return role==3?9.6:5.55;
    }
    public static boolean opening(int role,int trained,int sequence,int face,boolean holding,boolean inRecovery){
        if(role==2||role==3||inRecovery)return false;
        // Veterans notice a static shield. Militia need two exchanges to change their approach.
        if(holding)return trained>0||sequence>1;
        return trained>0&&Math.floorMod(sequence+face,trained>=2?4:6)==3;
    }
    public static int tempo(int role,int training,int action,int beat,boolean friendly){
        if(action==Motion.BREAK)return 33;
        if(action==Motion.RIPOSTE)return 25;
        int recovery=(friendly?22:26)+(role==0?1:0)+(action==Motion.CHOP?2:action==Motion.BASH?-1:0);
        return Math.max(Motion.duration(action)+1,recovery-Math.min(2,training)+(beat%3)-1);
    }
    /** Only a visible preparation can be answered. Slow attacks can be slipped,
     * light attacks can be met with the shield before contact. No automatic evasion. */
    public static int response(int skill,int beat,int action,boolean shield,boolean mayMove,int left){
        if(skill<0||left<2||action==Motion.COUCH||action==Motion.RIPOSTE||Motion.delay(action)==0)return NO;
        int sample=Math.floorMod(beat,10);
        boolean strong=action==Motion.BREAK;
        if(mayMove&&left>=6&&skill>0&&(strong||action==Motion.CHOP&&sample<2+skill))return SIDESTEP;
        if(!shield||left<5||strong)return NO;
        return sample<2+Math.min(3,skill)*2?COVER:NO;
    }
    /** One nearby trained shield can reach an exposed neighbour in time
     * only against a descending cut. Quick blows are never intercepted. */
    public static int rescueDelay(int action){
        if(action!=Motion.BREAK&&action!=Motion.CHOP)return -1;
        return Motion.delay(action)-Motion.delay(Motion.RIPOSTE)-1;
    }
    public static boolean canAssist(int training,int action,int untilReady,double rivalSq,double wardSq,double gaze){
        int wait=rescueDelay(action);
        return training>0&&wait>=3&&untilReady<=wait+Motion.delay(Motion.RIPOSTE)
            &&rivalSq>=0&&rivalSq<=7.29&&wardSq>=0&&wardSq<=12.25&&faces(gaze);
    }
    public static boolean canReply(int skill,int beat,int action){
        return skill>0&&action!=Motion.BREAK&&action!=Motion.COUCH&&action!=Motion.RIPOSTE
            &&Math.floorMod(beat,4)<Math.min(4,skill+1);
    }
    /** A planted half-step, at most 0.13 blocks after ordinary ground drag.
     * Give less at full extension. Never pull a distant opponent into reach. */
    public static double give(double distance){
        return Double.isFinite(distance)?Math.max(0,Math.min(.055,(2.32-distance)*.28)):0;
    }
    public static boolean canCheck(int action,int held,double facing){
        return held>=RAISE_MIN&&held<=RAISE_MAX&&faces(facing)
            &&Motion.delay(action)>0&&action!=Motion.COUCH;
    }
    public static final class Window {
        private int rival=-1,start=-1000,lastImpact=-1000;
        /** Space attacks directed at the player without delaying the surrounding battle.
         * Mounted charges keep their own contact test. */
        public boolean lane(int now,int action){
            return action==Motion.COUCH||now+Motion.delay(action)>=lastImpact+6;
        }
        public void reserve(int now,int action){lastImpact=Math.max(lastImpact,now+Motion.delay(action));}
        public boolean check(int now,int id,int action,int held,double facing){
            if(id<0||now-start<REST||!canCheck(action,held,facing))return false;
            rival=id;start=now;
            return true;
        }
        public boolean ready(int now,int id){return rival>=0&&id==rival&&now>=start&&now-start<RETURN;}
        public float answer(int now,int id,float damage){
            if(!ready(now,id)||!(damage>0)||!Float.isFinite(damage))return 0;
            rival=-1;
            return Math.min(4f,damage*.65f);
        }
    }
}
