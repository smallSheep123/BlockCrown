package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.Arrays;

/** Resolve conflicts in the initial ranks once, before any AI starts. Keep
 * the requested square unless it is already in use. Search on foot or on
 * horseback over reachable ground, without moving the player or the terrain. */
public final class Muster {
    public record Place(int x,int y,int z,boolean mounted) {}
    @FunctionalInterface public interface Ground {
        // Height at the feet for a clear cell, or CLOSED. The original
        // formation point is already checked by the field ground survey.
        int floor(int x,int z,boolean mounted);
    }
    public static final int CLOSED=Integer.MIN_VALUE;
    private static final int R=5,N=R*2+1,START=R*N+R;
    private static final int[] MOVES={1,-1,N,-N};
    private final ArrayList<Place> taken=new ArrayList<>();
    private final int[] queue=new int[N*N],floors=new int[N*N];
    private final boolean[] tried=new boolean[N*N];
    private final Ground ground;
    public Muster(int x,int y,int z,Ground ground){
        taken.add(new Place(x,y,z,false));
        this.ground=ground;
    }
    private boolean free(int x,int y,int z,boolean mounted,boolean tight){
        for(int i=0;i<taken.size();i++){
            Place p=taken.get(i);
            if(y>=p.y+(p.mounted?4:2)||p.y>=y+(mounted?4:2))continue;
            int dx=x-p.x,dz=z-p.z;
            if(Math.abs(dx)>2||Math.abs(dz)>2)continue;
            int d=dx*dx+dz*dz;
            if(d==0||mounted&&p.mounted&&d<=2)return false;
            if(!tight&&(i==0?d<4:(mounted||p.mounted)&&d<2))return false;
        }
        return true;
    }
    private Place keep(int x,int y,int z,boolean mounted){
        Place place=new Place(x,y,z,mounted);
        taken.add(place);
        return place;
    }
    /** Return null only on a completely occupied island. A blocked rider can
     * then dismount. Prefer tight ranks over crossing a wall or a water gap. */
    public Place claim(int x,int y,int z,boolean mounted){
        if(free(x,y,z,mounted,false))return keep(x,y,z,mounted);
        Arrays.fill(tried,false);
        queue[0]=START;tried[START]=true;floors[START]=y;
        int tight=free(x,y,z,mounted,true)?START:-1;
        int end=1;
        for(int i=0;i<end;i++){
            int at=queue[i];
            int dx=at%N-R,dz=at/N-R;
            if(Math.abs(dx)+Math.abs(dz)>=R)continue;
            for(int m:MOVES){
                int k=at+m;
                if(tried[k])continue;
                int u=x+k%N-R,v=z+k/N-R;
                int h=ground.floor(u,v,mounted);
                if(h==CLOSED){tried[k]=true;continue;}
                if(Math.abs(h-floors[at])>1)continue; // May still be accessible along a stair.
                if(free(u,h,v,mounted,false))return keep(u,h,v,mounted);
                if(tight<0&&free(u,h,v,mounted,true))tight=k;
                queue[end++]=k;tried[k]=true;floors[k]=h;
            }
        }
        return tight<0?null:keep(x+tight%N-R,floors[tight],z+tight/N-R,mounted);
    }
}
