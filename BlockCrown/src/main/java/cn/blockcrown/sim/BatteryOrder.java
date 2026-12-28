package cn.blockcrown.sim;

/** Tactical, short-lived authority only. A mark is for one operator, one
 * piece and one round, never a formation order or a stock of extra stones. */
public final class BatteryOrder {
    private BatteryOrder(){}
    public enum Target {
        GATE("北门"),RAM("撞车"),ENGINE("投石车"),LADDER("云梯"),STAKES("拒马");
        public final String title;
        Target(String title){this.title=title;}
    }
    public static boolean enemy(boolean outside,Target target,boolean outsideGun){
        return switch(target){
            case GATE,STAKES->outside;
            case RAM,LADDER->!outside;
            case ENGINE->outside!=outsideGun;
        };
    }
    public static boolean command(int selected,int role,boolean authority){
        return authority&&FieldSignals.selected(selected,role);
    }
    /** The reserve is a subset of real combatants, including the volunteer.
     * A gallery needs two surviving sentries. Ground troops cannot fill a
     * wall position simply because they share its map coordinates. */
    public static boolean replace(boolean outside,int active,int spare){
        return active>=(outside?3:4)&&spare>=2&&spare<=active;
    }
    public static boolean candidate(boolean outside,boolean parapet,int role,boolean protectedFile,
                                    double distanceSquared,double rise){
        if(protectedFile||outside==parapet||!(Math.abs(rise)<=1.65))return false;
        return (outside?(role==0||role==1||role==3):role==2)&&
            distanceSquared>=0&&distanceSquared<=(outside?196:121);
    }
    /** Wait for one legitimate reload plus a short window for the lane to
     * clear. This does not change the magazine's own availability. */
    public static int expires(int now,int reload){
        return now+Math.min(Math.max(0,reload),SiegeBallistics.recovery(false))+70;
    }
    public static boolean urgent(boolean assault,int door,double gap){
        return assault?door<=47:gap>=0&&gap<=10;
    }
    /** Returning a live threat outranks routine bombardment. A nearly
     * broken gate or approaching ram remains the more urgent target. */
    public static boolean answer(boolean assault,int door,double gap,boolean pulling,int sinceShot){
        return !urgent(assault,door,gap)&&(pulling||sinceShot>=0&&sinceShot<110);
    }
}
