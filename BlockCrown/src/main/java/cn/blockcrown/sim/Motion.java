package cn.blockcrown.sim;

/** Common timing for an original attack, its visible release and the server contact test.
 * Values are ticks. These rhythms do not depend on the selected player-combat mod. */
public final class Motion {
    private Motion(){}
    public static final int CALM=0,CUT=1,REVERSE=2,CHOP=3,THRUST=4,COUCH=5,BASH=6,
        LOOSE=7,WAVE=8,CRAFT=9,DRILL=10,GREET=11,SHELTER=12,SIGNAL=13,RECOIL=14,COMFORT=15,PONDER=16,
        GUARD=17,RIPOSTE=18,STEP=19,BREAK=20,STAGGER=21,
        CLIMB=22,HAUL_WEST=23,HAUL_EAST=24,LEVEL=25,
        HURL=26,LANYARD=27,WINDLASS=28,JAB=29;
    // One VarLong per action, including consecutive identical strikes. Game time
    // is monotonic even when travel changes the sun or the map clock is paused.
    public static long stamp(long previous,long gameTime,int action){
        return gameTime<<9 | (~previous&256L) | (action&255L);
    }
    /** Bit 7 means left only for STEP. For GREET and WAVE it marks a
     * voiced scene outside the direct-reply channel. The low seven bits,
     * same-tick flip and game time retain their original layout. */
    public static long voicedStamp(long previous,long gameTime,int action){
        return stamp(previous,gameTime,action==GREET||action==WAVE?action|128:action);
    }
    public static boolean voiced(long stamp){
        int event=(int)stamp&255;
        return event==(GREET|128)||event==(WAVE|128);
    }
    public static int elapsedOnAttach(long stamp,long gameTime){
        int end=duration((int)stamp&127);
        return (int)Math.min(end,Math.max(0L,gameTime-(stamp>>>9)));
    }
    public static int delay(int action){
        return switch(action){case CUT,REVERSE,JAB->8;case CHOP->11;case THRUST->7;case COUCH->3;
            case BASH,RIPOSTE->6;case BREAK->14;default->0;};
    }
    public static int duration(int action){
        return switch(action){
            case CUT,REVERSE,CHOP,THRUST,COUCH,BASH,RIPOSTE,JAB->delay(action)+10;
            case GUARD->11;case STEP->10;case STAGGER->14;case BREAK->27;
            case LOOSE->9;case WAVE,GREET->34;case CRAFT->25;case DRILL->32;
            case SHELTER->58;case SIGNAL->35;case RECOIL->11;
            case COMFORT->42;case PONDER->38;
            case CLIMB->170;case HAUL_WEST,HAUL_EAST->46;case LEVEL->36;
            case HURL->SiegeBallistics.THROW+8;case LANYARD->SiegeBallistics.PULL;
            case WINDLASS->SiegeBallistics.RESET;default->0;
        };
    }
    public static int strike(int role,int face,int sequence,boolean mounted,boolean charging){
        if(mounted||role==3)return charging?COUCH:THRUST;
        if(role==2)return BASH;
        if(role==0)return sequence%3==0?CHOP:CUT;
        int beat=Math.floorMod(sequence+face,4);
        return switch(beat){case 1->REVERSE;case 2->face%2==0?CHOP:THRUST;case 3->BASH;default->CUT;};
    }
    public static double reach(int action){
        return switch(action){case COUCH->4.5;case THRUST->3.65;case JAB->2.72;case BASH->2.47;case BREAK->3.08;case RIPOSTE->2.95;default->2.78;};
    }
    public static boolean within(int action,double distanceSquared,double direction){
        double reach=reach(action);
        double limit=switch(action){
            case BREAK->.90;case COUCH,THRUST,RIPOSTE->.55;case JAB->.67;case CHOP->.58;default->.15;
        };
        return delay(action)>0&&distanceSquared>=0&&distanceSquared<=reach*reach&&
            (distanceSquared<.36||direction>=limit);
    }
    public static float curve(float n){
        n=Math.max(0,Math.min(1,n));return n*n*(3-2*n);
    }
    public static float envelope(float t,int id){
        int duration=duration(id);
        if(t<0||t>=duration)return 0;
        return curve(t/Math.min(4,Math.max(1,delay(id)>0?delay(id)-1:4)))*curve((duration-t)/6);
    }
}
