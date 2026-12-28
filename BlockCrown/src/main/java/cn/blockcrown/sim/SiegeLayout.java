package cn.blockcrown.sim;

import java.util.function.Predicate;

/** Candidate pads use exactly the grade and north parapet of a generated
 * stronghold. The server additionally vetoes old buildings and occupied air. */
public final class SiegeLayout {
    private SiegeLayout(){}
    public record Ladder(int x,int z,int foot,int support,int deck){}
    public record Platform(int x,int y,int z){}

    /** Side rails sit at ±22 model pixels. A porter beside the wheel can
     * reach the rail, a foot soldier waiting behind him cannot. */
    public static boolean besideRam(double x,double y,double z){
        double side=Math.abs(x);
        return side>1.46&&side<=2.39&&Math.abs(z)<=2.05&&Math.abs(y)<=.91;
    }
    public static boolean handsOnRam(double x,double y,double z){
        return Math.abs(x)<=2.39&&Math.abs(y)<=1.19&&z>=-2.74&&z<=2.13;
    }
    public static double pushRate(int crew,double last){
        if(crew<=0)return 0;
        return Math.min(.041+.023*Math.min(4,crew),Math.max(0,last)+.014);
    }

    /** Wall strength survives in the campaign. Existing gaps and new damage
     * expose archery lanes, never a two-block opening through a locked gate. */
    public static int condition(int wall,int hits,int max){
        return max<=0?0:Math.max(0,Math.min(100,wall*Math.max(0,hits)/max));
    }
    public static boolean board(int condition,int x,int y){
        if(Math.abs(x)>3||y<0||y>=(Math.abs(x)==3?6:7))return false;
        if(y==0||y==2||x==0)return true;
        if(y==1)return !((condition<60&&x==2)||(condition<35&&x==-2));
        if(condition<85&&((x==-3&&y>=4)||(x==-2&&y>=5)))return false;
        if(condition<60&&((x==1&&y==4)||(x>1&&y>=4)))return false;
        return condition>=35||(x!=-1||y<4)&&y!=3;
    }
    public static boolean port(int dx,int dy){return dx>=-2&&dx<0&&dy>=0&&dy<3;}

    public static Ladder ladder(Terrain.Atlas atlas,int x,int z,int side,Predicate<Ladder> clear){
        // Crenels are a block lower than merlons. Keep off stone buttresses
        // and the ranks assigned to the guns on the east curtain.
        for(int f=19;f<=48;f++){
            if(f%4<2||f%13<3||side>0&&f>=23&&f<=29)continue;
            int bx=x+side*f;
            var a=atlas.column(bx,z-5);
            var b=atlas.column(bx,z-4);
            var c=atlas.column(bx,z-2);
            if(a.flooded()||b.flooded()||c.flooded()||Math.abs(a.floor()-b.floor())>1)continue;
            int deck=c.bed()+1+Realm.WALK;
            if(deck-a.floor()<10||deck-a.floor()>20||Math.abs(deck-Realm.WALK-1-atlas.column(bx,z).bed())>1)continue;
            Ladder p=new Ladder(bx,z,a.floor()+1,b.floor()+1,deck);
            if(clear.test(p))return p;
        }
        return null;
    }

    /** Initial formation only. Keep the two gate lookouts, the opposite
     * wing and at least two ground troops after assigning the gunner.
     * Stay within twenty blocks along the wall of the usual ladder lip.
     * A zero offset means the original sentry station must be retained. */
    public static int wingPost(int gate,int gun,int ground,int centre,int other,java.util.function.IntPredicate clear){
        int side=Integer.compare(gun,gate);
        if(side==0||ground<2||centre<2||other<1)return 0;
        for(int step:new int[]{8,7,6,5,4,3,-3,-4,-5,-6,-7,-8,9,-9}){
            int delta=-side*step,span=(gun+delta-gate)*side;
            if(span>=19&&span<=39&&clear.test(delta))return delta;
        }
        return 0;
    }
    public static Platform station(Terrain.Atlas map,int x,int z,boolean outside,Predicate<Platform> clear){
        if(outside){
            // First rows of the battle start on the road. Reserve one wing,
            // but keep the shot lined up with the visible gate, not the tower.
            for(int i=0;i<=16;i++){
                int dz=(i%2==1?-1:1)*((i+1)/2);
                for(int dx:new int[]{9,10,11,12,8,7,-9,-10,-11,-12,-8,-7,6,-6}){
                    int bx=x+dx,bz=z-32+dz;
                    int y=map.column(bx,bz).floor()+1;
                    if(!flat(map,bx,bz,y-1))continue;
                    Platform p=new Platform(bx,y,bz);
                    if(clear.test(p))return p;
                }
            }
        }else{
            // A gun is just under three blocks wide; the middle three
            // courses of a curtain have no merlons and a full plank floor.
            for(int wing:new int[]{1,-1})for(int dx=24;dx<=49;dx++){
                int bx=x+wing*dx,bed=map.column(bx,z).bed();
                if(!flat(map,bx,z,bed))continue;
                boolean stair=false;
                for(int j=-1;j<=1;j++)if(map.column(bx-2,z+j).bed()>bed||map.column(bx+2,z+j).bed()>bed)stair=true;
                if(stair)continue;
                Platform p=new Platform(bx,bed+1+Realm.WALK,z);
                if(clear.test(p))return p;
            }
        }
        return null;
    }
    private static boolean flat(Terrain.Atlas map,int x,int z,int y){
        for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++){
            var col=map.column(x+i,z+j);
            if(col.flooded()||col.bed()!=y)return false;
        }
        return true;
    }
}
