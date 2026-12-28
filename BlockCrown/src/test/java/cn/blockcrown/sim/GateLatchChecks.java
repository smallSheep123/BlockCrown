package cn.blockcrown.sim;

import static cn.blockcrown.sim.GateLatch.Change.*;

/** Exhaust all interruption ticks on both turns and on a defender's reset. */
public final class GateLatchChecks {
    private static int checks;
    private static void check(boolean pass,String text){
        checks++;
        if(!pass)throw new AssertionError(text);
    }
    private static GateLatch first(int now,boolean player){
        var lock=new GateLatch();
        check(!lock.begin(now,true,player),"intact door cannot be bolted twice");
        check(lock.begin(now,false,player),"first hand");
        int due=now+(player?GateLatch.HAND:GateLatch.SOLDIER);
        check(lock.due()==due&&!lock.closing()&&lock.percent(now)==0,"turn duration");
        check(lock.advance(due-1,true)==NONE&&lock.percent(due-1)<100,"no early move");
        check(lock.advance(due,true)==LOOSE&&lock.notches()==1&&!lock.busy(),"one notch only");
        check(lock.advance(now+2000,true)==NONE&&lock.notches()==1,"no invisible guard");
        return lock;
    }
    private static void interruption(boolean player,boolean second,boolean closing){
        int duration=player?GateLatch.HAND:GateLatch.SOLDIER;
        for(int breakAt=0;breakAt<=duration;breakAt++){
            var lock=second?first(15,!player):new GateLatch();
            int keep=lock.notches();
            check(lock.begin(3000,closing,player),"grab handle");
            int end=lock.due();
            int height=lock.lift(3000);
            check(height==8*keep,"bar left its notch");
            for(int t=0;t<breakAt;t++){
                int now=3000+t;
                check(!lock.begin(now,!closing,!player)&&!lock.begin(now,closing,player),"shared hand");
                check(lock.due()==end&&lock.percent(now)==100*t/duration&&lock.notches()==keep,"no stacked progress");
                check(lock.advance(now,true)==NONE,"turn too early");
                int next=lock.lift(now);
                check(next>=0&&next<16&&(closing?next<=height:next>=height),"bar moved wrong way");
                height=next;
            }
            check(lock.advance(3000+breakAt,false)==INTERRUPTED,"interruption, including contact tick");
            check(!lock.busy()&&!lock.closing()&&lock.percent(end)==-1&&lock.notches()==keep,"partial work lost");
            check(lock.lift(end)==8*keep,"bar slipped past a completed notch");
            check(lock.advance(end,true)==NONE&&lock.notches()==keep,"no delayed completion");
            check(lock.begin(end+3,closing,!player),"real replacement");
            check(lock.due()==end+3+(player?GateLatch.SOLDIER:GateLatch.HAND),"fresh turn required");
            var result=lock.advance(lock.due(),true);
            check(result==(closing?LOCKED:second?OPEN:LOOSE),"completed pull");
            check(lock.notches()==(closing?0:keep+1),"one tangible change");
            check(lock.lift(9000)==8*lock.notches(),"lock disagrees with crossbar");
            if(result==OPEN)check(!lock.begin(9000,false,false)&&!lock.begin(9000,true,true),"breach is final");
            if(result==LOCKED)check(!lock.begin(9000,true,false)&&lock.begin(9000,false,true),"guard only resets one");
        }
    }
    public static void main(String[] args){
        for(boolean player:new boolean[]{false,true}){
            interruption(player,false,false);
            interruption(player,true,false);
            interruption(player,true,true);
        }
        check(GateLatch.challenges(.9,9,20),"close to the operator");
        check(GateLatch.challenges(.2,15,4),"opposite handles");
        check(!GateLatch.challenges(0,12,6),"outside the reach of both");
        check(!GateLatch.challenges(-2,4,4)&&!GateLatch.challenges(-Realm.WALK,0,0),"street cannot hold the handle");
        check(GateDrill.threat(Motion.WINDLASS,true,false,true)==7&&
            GateDrill.threat(Motion.WINDLASS,false,false,false)==0,"gate and artillery winches confused");
        System.out.println("Gate latch OK | "+checks+" checks");
    }
}
