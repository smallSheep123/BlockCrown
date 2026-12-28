package cn.blockcrown.sim;

/** A human strike occupies one short swing. The attacking file works more
 * slowly with both feet on the road and an arm free to return to combat. */
public final class GatePressure {
    private GatePressure(){}
    public static final int SWING=5, READY=15, CHOP=Motion.delay(Motion.CHOP), AGAIN=30;
    public static final int AXE=1,BLADE=2,SHAFT=3;
    public static final double REACH=3.82,SOLDIER=3.42;
    public static int interval(int weapon){return weapon==AXE?19:READY;}
    public static int blow(int weapon,boolean player){
        return switch(weapon){
            case AXE -> player?9:5;
            case BLADE -> player?7:4;
            case SHAFT -> player?5:3;
            default -> 0;
        };
    }
    public static boolean near(double x,double z,double y){
        return Math.abs(x)<5&&Math.abs(z)<5&&Math.abs(y)<3.3;
    }
    public static boolean canCut(double x,double z,double y){
        return Math.abs(x)<4.5&&z<0&&z>=-SOLDIER&&Math.abs(y)<=1.7;
    }
    /** Refill a vacant front rank without swapping sides of the road. A rear
     * rank's navigation can finish a whole block short of the cutting range. */
    public static int approach(int file,boolean first){return first?file&1:file;}
    public static double setback(int lane){return 1.1+Math.floorMod(lane,8)/2*.64;}
    /** One plank adjacent to the marked plank accommodates normal pitch
     * changes; a swing never transfers to the opposite half of the gate. */
    public static boolean contact(int x,int y,int u,int v){
        return Math.abs(x-u)+Math.abs(y-v)<=1;
    }
    public static boolean onCrest(double dx,double dy,double dz){
        return dx*dx+dz*dz<=49&&Math.abs(dy)<4.5;
    }
    public static String crest(boolean guarding,int percent,int attacking,int defending,double dx,double dy,double dz){
        String side=guarding?"敌方占领":"我方占领";
        if(!onCrest(dx,dy,dz)){
            String way=Math.abs(dy)>=4.5&&Math.abs(dy)>Math.hypot(dx,dz)*.45?(dy<0?"下城":"上坡"):
                (Math.abs(dx)>Math.abs(dz)*.42?(dx>0?"东":"西"):"")+
                (Math.abs(dz)>Math.abs(dx)*.42?(dz>0?"南":"北"):"");
            return "地徽在"+way+" "+(int)Math.ceil(Math.sqrt(dx*dx+dy*dy+dz*dz))+" 格外    "+side+" "+percent+"%";
        }
        String phase=attacking>0?(defending>0?"争夺":"推进"):percent>0?"回落":"守定";
        return side+" "+percent+"%    "+phase+"    攻方 "+attacking+" 人  守方 "+defending+" 人";
    }
}
