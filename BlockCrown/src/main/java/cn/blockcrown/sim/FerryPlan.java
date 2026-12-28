package cn.blockcrown.sim;

import cn.blockcrown.sim.Terrain.Atlas;

/** The two W2 crossings are hill streams, well above sea level. Each shallow
 * pool replaces one surface block. Keep the upper lip at every contour,
 * including chunk boundaries, so that water never needs to flow into the
 * next terrace. Only a dry bridge or its short stone landing may stand one
 * block above the old ground, never more than a step from untouched terrain. */
public final class FerryPlan {
    public static final int CLIFF=23, SAIL=19;
    public static final int HALF=46, DEPTH=11, HALF_DECK=4, APPROACH=11;
    public static final int PLAIN=0,POOL=1,SHINGLE=2,DECK=3,TIE=4,PILE=5,LIGHT=6,RAMP=7;
    private static final int WIDTH=2*HALF+1;
    public final int site,x,z;
    private final int entry;
    private final byte[] cells=new byte[WIDTH*(2*DEPTH+1)];
    private final boolean[] raised=new boolean[cells.length];
    public static boolean site(int id){return id==CLIFF||id==SAIL;}

    FerryPlan(Atlas map,int id){
        var village=Realm.PLACES[id];
        site=id;x=village.bx();z=village.bz()-54;
        int[] levels=new int[cells.length];
        for(int u=-HALF;u<=HALF;u++)for(int v=-DEPTH;v<=DEPTH;v++)
            levels[index(u,v)]=map.original(x+u,z+v).floor();
        // Use the highest practical common deck across the central five files.
        // Check against the ORIGINAL neighbours, including an unloaded old
        // bank. Even a half-installed deck must still be walkable.
        int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE;
        for(int u=-2;u<=2;u++)for(int v=-5;v<=5;v++){
            int h=levels[index(u,v)];
            low=Math.min(low,h);high=Math.max(high,h);
        }
        int grade=high-low<=1?high:levels[index(0,0)];
        for(int u=-HALF_DECK;u<=HALF_DECK;u++)for(int v=-DEPTH;v<=DEPTH;v++){
            int k=index(u,v),h=levels[k];
            if(h>=grade||levels[k-1]<h||levels[k+1]<h)continue;
            int north=v==-DEPTH?map.original(x+u,z+v-1).floor():levels[k-WIDTH];
            int south=v==DEPTH?map.original(x+u,z+v+1).floor():levels[k+WIDTH];
            raised[k]=north>=h&&south>=h;
        }
        int[] surface=levels.clone();
        for(int k=0;k<raised.length;k++)if(raised[k])surface[k]++;
        for(int u=-HALF;u<=HALF;u++){
            double bend=bend(u),width=width(u);
            for(int v=-DEPTH;v<=DEPTH;v++){
                int i=x+u,j=z+v,a=Math.abs(u),b=Math.abs(v);
                int material=PLAIN;
                if(a<=HALF_DECK){
                    // Stone carries changes of grade. Planks form one level
                    // span instead of a staircase cutting diagonally across it.
                    if(b>7||surface[index(u,v)]!=grade)material=RAMP;
                    else material=a==HALF_DECK||b==7||v==0?TIE:DECK;
                }
                else if(a==HALF_DECK+1&&(b==6||v==0))
                    material=map.roadDistance(i,j)<=1.55?TIE:b==6?LIGHT:PILE;
                else if(a>HALF_DECK&&Math.abs(v-bend)<width+1.2&&a<HALF){
                    int k=index(u,v),h=levels[k];
                    // Walkable dry ribs follow the road diagonals. The upper
                    // stone shelf separates pools even when one chunk is old.
                    boolean wet=b<DEPTH&&Math.abs(v-bend)<width&&map.roadDistance(i,j)>1.1&&h>Terrain.SEA+2&&
                        h<=levels[k-1]&&h<=levels[k+1]&&h<=levels[k-WIDTH]&&h<=levels[k+WIDTH];
                    material=wet?POOL:SHINGLE;
                }
                cells[index(u,v)]=(byte)material;
            }
        }
        int best=-1,chosen=0;
        for(int i:new int[]{0,-1,1,-2,2,-3,3}){
            int score=view(surface,i);
            if(score>best){best=score;chosen=i;}
        }
        entry=chosen;
    }
    /** A side slope can hide an entire bank. Pick a real standing position
     * across the width of the approach without modifying the ground. */
    private int view(int[] levels,int start){
        double eye=levels[index(start,APPROACH)]+2.62;
        int left=0,right=0;
        for(int i=-21;i<=21;i++)for(int j=-DEPTH;j<=APPROACH-3;j++){
            int cell=index(i,j),ahead=APPROACH-j,side=i-start;
            if(cells[cell]!=POOL||Math.abs(side)>ahead)continue;
            int steps=ahead*3;
            boolean clear=true;
            for(int k=1;k<steps;k++){
                double t=k/(double)steps;
                int p=index(start+(int)Math.round(side*t),APPROACH-(int)Math.round(ahead*t));
                double top=levels[p]+switch(cells[p]){case POOL->.88;case LIGHT->5;case PILE->2;default->1;};
                if(top>eye+t*(levels[cell]+.89-eye)){clear=false;break;}
            }
            if(clear){
                int points=1+150/(ahead*ahead+side*side);
                if(side>0)right+=points;else left+=points;
            }
        }
        int score=(left+right+2*Math.min(left,right))*(10-Math.abs(start));
        for(int v=APPROACH-1;v>=APPROACH-3;v--)
            if(levels[index(start,v)]>levels[index(start,APPROACH)])return score/2;
        return score;
    }
    private static int index(int u,int v){return u+HALF+(v+DEPTH)*WIDTH;}
    public double bend(double u){
        double sign=site==CLIFF?1:-1;
        return sign*(2.4*Math.sin(u*.176)+.84*Math.sin(.33*u));
    }
    public double width(double u){
        double tip=Math.max(0,(Math.abs(u)-35)/10.);
        return (6.15+.73*Math.cos(.24*u)+.58*Math.sin(.35*u))*Math.sqrt(Math.max(0,1-tip*tip));
    }
    public int material(int bx,int bz){
        int u=bx-x,v=bz-z;
        return Math.abs(u)<=HALF&&Math.abs(v)<=DEPTH?cells[index(u,v)]:PLAIN;
    }
    public boolean raised(int bx,int bz){
        int u=bx-x,v=bz-z;
        return Math.abs(u)<=HALF_DECK&&Math.abs(v)<=DEPTH&&raised[index(u,v)];
    }
    /** The deployment apron excludes the village's charter works and lanes. */
    public boolean apron(int bx,int bz){
        int u=Math.abs(bx-x),v=bz-z;
        return u<=HALF+2&&Math.abs(v)<=DEPTH+2||u<=21&&v>=-22&&v<=19;
    }
    public boolean treeless(int bx,int bz){
        return Math.abs(bx-x)<=HALF+5&&Math.abs(bz-z)<=DEPTH+4||
            Math.abs(bx-x)<=24&&Math.abs(bz-z)<=25;
    }
    public FieldPlan field(){return new FieldPlan(x+entry,z+APPROACH,0,-1,9,false);}
    public record Slot(int lane,int along){}
    /** Leave the player's centre line and the bridge clear. All allied files
     * form behind the camera. The opposing files begin on the opposite bank. */
    public Slot slot(boolean ally,int index,int total){
        if(ally){
            int wing=index%2==0?1:-1;
            return new Slot(entry+wing*(5+2*(index%18/2)),-1-2*(index/18));
        }
        int files=Math.min(9,total);
        return new Slot(entry+2*(index%files)-files+1,APPROACH+12+2*(index/files));
    }
}
