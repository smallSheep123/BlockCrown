package cn.blockcrown.sim;

/** Two independent sides of a gate. All distances are relative to the
 * ladder's own rung column and to the top surface of its landing. */
public final class LadderDrill {
    private LadderDrill(){}
    public static final int RELAYS=2, RECRUIT=3;
    public static boolean volunteer(int free,boolean pushing,boolean priority){
        return free>(priority?0:pushing?2:1);
    }
    /** Local to the rung's centre. Include the timber and the single plank
     * across to the parapet. The crest itself is stone and safe to stand on. */
    private static final double STONE_EDGE=2.5;
    public static boolean onTimber(double lateral,double through,double height,int rise){
        return Math.abs(lateral)<.78&&through>-.76&&through<STONE_EDGE&&height>=-rise-.25&&height<1.5;
    }
    public enum Move { SEEK, CLIMB, CROSS, LANDED, DROP }
    public static final class Grip {
        private int entered=-1,last=-1,rise,crest=-1;
        private double highest;
        public void enter(int now){
            entered=rise=now;
            last=crest=-1;
            highest=Double.NEGATIVE_INFINITY;
        }
        /** A missed rung may be reached on foot. Once the hands have
         * actually caught, a knockback cannot start another climb in air.
         * Only CLIMB authorizes a positive vertical impulse below the lip. */
        public Move step(int now,double lateral,double through,double height,boolean rung){
            if(entered<0||now<entered||now-entered>165||Math.abs(lateral)>1.82||through< -2.86)return Move.DROP;
            if(height>=-.04&&last>=0){
                if(crest<0)crest=now;
                if(now-crest>28||Math.abs(lateral)>.72)return Move.DROP;
                return through>=STONE_EDGE?Move.LANDED:Move.CROSS;
            }
            if(crest>=0&&!rung||through>.52)return Move.DROP;
            if(!rung||Math.abs(lateral)>=.47||Math.abs(through)>=.46){
                if(last>=0)return Move.DROP;
                return now-entered<=24?Move.SEEK:Move.DROP;
            }
            if(last>=0&&now-last>1)return Move.DROP;
            if(height>highest+.075){rise=now;highest=height;}
            if(now-rise>17||height<highest-.53)return Move.DROP;
            last=now;
            return Move.CLIMB;
        }
    }
}
