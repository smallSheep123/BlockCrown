package cn.blockcrown.sim;

/** Shared survey of the south quay. Horizontal offsets are blocks from the public square.
 * Deck and keel elevations refer to the solid block, not to a character standing on it. */
public final class HarbourPlan {
    private HarbourPlan(){}
    public static final int SITE=30;
    public static final int SHORE=112, MOLE=146, VESSEL=157;
    public static final int DECK=Terrain.SEA+3, SHIP_DECK=Terrain.SEA+5;
    public static final int MAIN_MAST=-3, FORE_MAST=15;
    public static final int MAIN_TOP=Terrain.SEA+41, FORE_TOP=Terrain.SEA+32;

    /** The last dry block rounds back to the last reachable strategic square.
     * Over-water piers and the moored ship never become a naval shortcut on the chart. */
    public static boolean ashore(int dx,int dz){
        return dz>=80&&dz<SHORE&&Math.abs(dx)<=33;
    }
    public static boolean district(int dx,int dz){
        return dz>=80&&dz<=176&&Math.abs(dx)<=36;
    }
    /** Distance in strategic squares to the tidal cut, which widens into the southern gulf.
     * A three-and-a-half square landward arm leaves every gate approach intact. */
    static double inlet(int i,int j){
        double level=SHORE/(double)Terrain.SCALE;
        double flank=Math.max(0,Math.abs(i)-2-.18*Math.max(0,j-8));
        return Math.hypot(flank,Math.max(0,Math.max(8-j,j-21)))-(8-level);
    }
    /** Only the narrow unloaders' apron is horizontal. The south road eases out of
     * its hillside gradient before it meets the dry side of the sea wall. */
    static double bench(double ground,int dx,int dz){
        if(dz<80||Math.abs(dx)>=53)return ground;
        return Terrain.lerp(ground,DECK,Terrain.smooth((dz-80)/18.)*Terrain.smooth((53-Math.abs(dx))/20.));
    }
}
