package cn.blockcrown.sim;

/** Coordinates relative to the north gate. Depth increases into town.
 * Straight links are kept shorter than a soldier's navigation radius.
 * No top-of-wall waypoint can silently turn into a street coordinate. */
public final class Rampart {
    private Rampart(){}
    public static final int LIMIT=50, RUN=8;
    public record Pin(int x,int z){}
    /** The three rows through the tower doors, plus the wooden hoarding.
     * Neither the crenels nor the ladder planks are assembly ground. */
    public static boolean walk(int x,int z){
        return x>=-LIMIT&&x<=LIMIT&&(z>=-1&&z<=1||x>=-2&&x<=2&&z>=-8&&z< -1);
    }
    private static int clamp(int a,int b){return Math.min(b,Math.max(-b,a));}
    public static Pin along(int x,int z,int end,int depth){
        if(!walk(end,depth))return null;
        if(Math.abs(x)>LIMIT+3)return null;
        // Leave a shooting slit or a ladder head on the same side of its
        // tower. Cutting across the roof would send the navigator downstairs.
        if(z< -1&&(Math.abs(end)>2||Math.abs(x)>2)){
            return new Pin(Math.abs(x)>2?clamp(x,LIMIT):clamp(x,1),0);
        }
        if(depth< -1&&Math.abs(x)>2)return new Pin(x+clamp(-x,RUN),0);
        return Math.abs(x-end)>RUN?new Pin(x+clamp(end-x,RUN),0):new Pin(end,depth);
    }
    /** Only a fighter on the wall can enter this route. Start downhill
     * after crossing the opening in the inner parapet, not a block early. */
    public static Pin down(int x,int z,int side,int top){
        if(Math.abs(side)!=1||top<28||top>LIMIT)return null;
        int a=side*x;
        if(z>=3&&a>=16)return new Pin(side*Math.max(17,Math.min(top,a)-7),5);
        if(Math.abs(a-top)<=1&&z>=-1)return new Pin(side*top,5);
        return along(x,z,side*top,0);
    }
    /** Follow one of the two clear files on the built flight. Pass through
     * the opening at the top, never through the inner parapet at mid-rise.
     * A recalled file reverses along its own treads before turning inwards. */
    public static Pin flight(int side,int top,int lane,int prior,boolean recall){
        if(Math.abs(side)!=1||top<28||top>LIMIT||lane!=4&&lane!=6)return null;
        if(recall){
            if(prior<=17)return new Pin(side*17,8);
            return new Pin(side*Math.max(17,Math.min(top,prior)-7),lane);
        }
        if(prior<17)return new Pin(side*17,lane);
        if(prior>=top)return new Pin(side*top,0);
        return new Pin(side*Math.min(top,prior+7),lane);
    }
    /** Two stair files across the whole gate. A broad order keeps the
     * existing upper rank. A selected arm may fill its missing places. */
    public static int vacancies(int group,int upper,int yard,int moving,boolean automatic){
        if(group<0||group>2||yard<=2||moving>=2)return 0;
        if(automatic)return upper==0&&moving==0&&yard>=5?1:0;
        if(group==0&&upper>0)return 0;
        return Math.max(0,Math.min(Math.min(2-moving,2-upper),yard-2));
    }
    /** A closed gate never draws a rank through the wall. The only exception
     * is the existing two-wide open postern with its own explicit sortie. */
    public static Pin crossing(int file,int x,int z,int toX,int toZ,boolean open,boolean postern){
        if(postern||Math.abs(x)>56||Math.abs(toX)>56||Math.abs(z)>58||
            z<0&&toZ<0||z>0&&toZ>0||z==0||open&&toZ==0)return null;
        int bank=z>0?1:-1,sign=(file&1)==0?-1:1;
        int lane=sign*(1+(file>>1&1));
        if(!open)return new Pin(lane,bank*(4+Math.floorMod(file/4,3)));
        if(Math.abs(x)>4)return new Pin(lane,bank*5);
        if(Math.abs(toZ)<=3&&Math.abs(toX)<=3)return null;
        return new Pin(lane,-bank*3);
    }
    public static int rank(int centre,int slot,int total){
        if(slot<0||slot>=total||total<=0)throw new IllegalArgumentException("rank");
        return clamp(centre+2*slot-(total-1),LIMIT);
    }
    /** Count bodies on their assigned side of the floor, not projected
     * positions under the same flag on a different level of the gatehouse. */
    public static boolean arrived(double dx,double dy,double dz,boolean riding){
        return Math.abs(dy)<1.65&&dx*dx+dz*dz<=(riding?6.25:4.84);
    }
}
