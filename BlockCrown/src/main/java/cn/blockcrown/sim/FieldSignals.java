package cn.blockcrown.sim;

/** Stateless constraints shared by the server, HUD and standalone checks.
 * Input is a ray intent. No coordinates, targets or participant IDs are
 * accepted from the client. World geometry is checked by the field. */
public final class FieldSignals {
    private FieldSignals(){}
    public static final int RANGE=39, VOLLEY=80, CAP=3, COOLDOWN=12;
    public static final int INFANTRY=1, ARCHERS=2, MOUNTED=3;
    /** A display-only snapshot, never accepted as a command. Keep the
     * activity ordinals stable within the negotiated field protocol. */
    public enum Activity { BATTLE, DRILL, SHIELD, VISIT, INTERIOR, STAGING, WATCH, DUEL, JOUST, ENDED }
    public record Controls(int bits){
        private static final Activity[] KINDS=Activity.values();
        private static final int KIND=15,ORDER=16,SIGNAL=32,STOPPED=64,BOW=128,PURSUIT=256,BRACED=512;
        public static final Controls NONE=new Controls(0);
        public Controls{
            if(bits<0||bits>=1024||(bits&KIND)>=KINDS.length||
                (bits&SIGNAL)!=0&&(bits&ORDER)==0||(bits&(STOPPED|BOW|PURSUIT))!=0&&(bits&SIGNAL)==0||
                (bits&PURSUIT)!=0&&(bits&(STOPPED|BOW))!=0)
                throw new IllegalArgumentException("Invalid field controls");
            int active=bits&~KIND;
            boolean legal=switch(KINDS[bits&KIND]){
                case BATTLE->true;
                case DRILL->(active&~(ORDER|BRACED))==0;
                case JOUST->(active&~BRACED)==0;
                default->active==0;
            };
            if(!legal)throw new IllegalArgumentException("Wrong field activity");
        }
        public static Controls ranks(int group,boolean able,boolean signal,boolean paused,boolean pursuit){
            if(!able)return NONE;
            if(!signal)return new Controls(ORDER);
            if(group<0||group>MOUNTED)throw new IllegalArgumentException("Invalid command group");
            int marks=ORDER|SIGNAL;
            if(paused)marks|=STOPPED;
            if(group==0||group==ARCHERS)marks|=BOW;
            else if(pursuit&&!paused)marks|=PURSUIT;
            return new Controls(marks);
        }
        public static Controls exercise(Practice type,boolean able){
            return type==Practice.BLADE?new Controls(Activity.SHIELD.ordinal()):
                new Controls(Activity.DRILL.ordinal()|(able?ORDER:0));
        }
        public static Controls visit(boolean inside){
            return new Controls((inside?Activity.INTERIOR:Activity.VISIT).ordinal());
        }
        public static Controls arena(boolean watching,boolean done,boolean ready,boolean riding){
            Activity stage=done?Activity.ENDED:watching?Activity.WATCH:!ready?Activity.STAGING:
                riding?Activity.JOUST:Activity.DUEL;
            return new Controls(stage.ordinal());
        }
        public Controls brace(){
            return switch(activity()){
                case BATTLE,DRILL,JOUST->new Controls(bits|BRACED);
                default->this;
            };
        }
        public Activity activity(){return KINDS[bits&KIND];}
        public boolean arena(){return (bits&KIND)>=Activity.STAGING.ordinal();}
        public boolean visit(){return activity()==Activity.VISIT||activity()==Activity.INTERIOR;}
        public boolean orders(){return (bits&ORDER)!=0;}
        public boolean signal(){return (bits&SIGNAL)!=0;}
        public boolean paused(){return (bits&STOPPED)!=0;}
        public boolean shooters(){return (bits&BOW)!=0;}
        public boolean pursuit(){return (bits&PURSUIT)!=0;}
        public boolean braced(){return (bits&BRACED)!=0;}
    }
    public static int group(int role){return role<2?INFANTRY:role;}
    public static boolean selected(int group,int role){
        return group>=0&&group<=3&&role>=0&&role<=3&&(group==0||group==group(role));
    }
    /** A normal draw and the unobstructed lane test remain mandatory. */
    public static boolean marksman(int selected,int role,boolean commanded,boolean available,
                                  boolean elevated,double distanceSq){
        int reach=TroopKit.bowRange(elevated);
        return role==ARCHERS&&selected(selected,role)&&commanded&&available&&
                distanceSq>Math.max(16,TroopKit.BOW_NEAR*TroopKit.BOW_NEAR)&&distanceSq<reach*reach;
    }
    /** Give way to a sword within three blocks. A blocked or dropped target
     * must become an ordinary candidate again instead of locking all shooters. */
    public static double priority(double score,double rangeSq,boolean ignored,boolean covered){
        return ignored||!covered||rangeSq<=9?score:Math.min(9.5,score);
    }
    public static boolean sameSide(boolean siege,boolean open,int gateZ,double sourceZ,double pointZ){
        if(!Double.isFinite(sourceZ)||!Double.isFinite(pointZ))return false;
        if(!siege||open)return true;
        return sourceZ>gateZ?pointZ>=gateZ+2:pointZ<=gateZ-1;
    }
    /** Compact foot lines on a road. Archers stay behind infantry even if
     * the player's selected company contains both. */
    public static RidingLine.Point slot(int role,int slot,int count,int files,boolean narrow){
        if(slot<0||count<=slot||files<1)throw new IllegalArgumentException("formation");
        if(role==MOUNTED&&!narrow)return RidingLine.wing(slot,3);
        int front=Math.min(files,narrow?2:role==ARCHERS?6:8);
        int row=slot/front,cols=Math.min(front,count-row*front);
        double side=(slot%front-.5*(cols-1))*(role==ARCHERS?1.85:1.34);
        return new RidingLine.Point(side,-row*1.55-(role==ARCHERS?4:role==MOUNTED?2:0));
    }
}
