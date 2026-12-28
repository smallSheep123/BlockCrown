package cn.blockcrown;

import cn.blockcrown.sim.Terrain;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Find a real low-water terrace. The high side is always north of the
 * strand. Nothing here asks the level for a chunk, creates a new shoreline
 * or changes the campaign position. Both scripted maps are south-facing. */
record TideShore(int x,int z,int[] edge,int radius,double score) {
    int bank(int offset){return edge[Math.max(0,Math.min(edge.length-1,edge.length/2+offset))];}
    private record Head(int x,int z,int distance){}
    static TideShore find(Terrain.Atlas atlas,int bx,int bz,boolean vessel){
        int x=Terrain.cellX(bx),z=Terrain.cellY(bz);
        List<Head> heads=new ArrayList<>();
        int nearest=1_000_000;
        // Work outward in survey squares before measuring a single block.
        // Avoid a full sweep across the map when a road already hugs the sea.
        for(int r=0;r<=82&&r*r<=nearest+300;r++){
            for(int i=-r;i<=r;i++)for(int j=-r;j<=r;j++){
                if(Math.abs(i)!=r&&Math.abs(j)!=r)continue;
                int u=x+i,v=z+j;
                if(!atlas.connected(u,v)||atlas.kind(u,v+1)!=Terrain.WATER||
                        atlas.kind(u,v)==Terrain.BRIDGE||!Terrain.valid(u,v+2))continue;
                int d=i*i+j*j;
                if(d>=nearest+300)continue;
                nearest=Math.min(nearest,d);
                heads.add(new Head(Terrain.blockX(u),Terrain.blockZ(v),d));
            }
        }
        heads.sort(Comparator.comparingInt(Head::distance));
        TideShore best=null;
        int n=0;
        for(Head p:heads){
            if(n++>=70||best!=null&&p.distance>best.score)break;
            for(int dx:new int[]{0,9,-9,16}){
                TideShore test=probe(atlas,p.x+dx,p.z,vessel,p.distance);
                if(test!=null&&(best==null||best.score>test.score))best=test;
                if(best!=null&&best.score<=nearest+4)return best;
            }
        }
        if(best==null)throw new IllegalStateException("No safe natural shoreline near "+x+","+z);
        return best;
    }
    private static int lip(Terrain.Atlas map,int x,int z){
        int lo=z-20,hi=z+53;
        if(map.column(x,lo).flooded()||!map.column(x,hi).flooded())return Integer.MIN_VALUE;
        while(hi-lo>1){
            int mid=lo+(hi-lo)/2;
            if(map.column(x,mid).flooded())hi=mid;else lo=mid;
        }
        return lo;
    }
    private static TideShore probe(Terrain.Atlas map,int x,int z,boolean vessel,int distance){
        int half=vessel?18:64;
        int[] bank=new int[half*2+1];
        int min=Integer.MAX_VALUE,max=Integer.MIN_VALUE,prev=Integer.MIN_VALUE;
        for(int u=-half;u<=half;u++){
            int v=lip(map,x+u,z);
            if(v==Integer.MIN_VALUE||u>-half&&Math.abs(v-prev)>(vessel?4:2))return null;
            bank[half+u]=v;min=Math.min(min,v);max=Math.max(max,v);
            if(max-min>(vessel?12:38))return null;
            prev=v;
        }
        int excess=0,radius=5;
        for(int u=-half;u<=half;u++){
            int v=vessel?min:bank[half+u];
            int height=Terrain.SEA+1;
            for(int j=0;j<=(vessel?2*radius:7);j++){
                var col=map.column(x+u,v-j);
                if(col.flooded()||col.span()||col.site()>=0||Math.abs(col.floor()-height)>1||
                        vessel&&col.floor()!=Terrain.SEA+1){
                    if(!vessel||j<7)return null;
                    radius=(j-1)/2;
                    break;
                }
                excess+=Math.max(0,col.floor()-Terrain.SEA-1);height=col.floor();
            }
        }
        return new TideShore(x,min-radius,bank,radius,distance+(max-min)*.35+excess*.005+5*(5-radius));
    }
}
