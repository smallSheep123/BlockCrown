package cn.blockcrown.sim;

import cn.blockcrown.sim.Campaign.Party;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static cn.blockcrown.sim.WarCouncil.*;

/** Strategic links are settlement relationships. Every individual marching
 * segment still goes through the terrain pathfinder, including bridge crossings. */
final class WarRoutes {
    private WarRoutes(){}
    static final long[] LINKS=new long[PLACES];
    static final int[] CAPITAL={1,17,8,15,24,30,37,42,-1};
    static {
        if(PLACES>Long.SIZE)throw new IllegalStateException("Strategic graph capacity");
        for(int a=0;a<PLACES;a++)for(int b=a+1;b<PLACES;b++){
            var x=Realm.PLACES[a];var y=Realm.PLACES[b];
            if(Math.hypot(x.x()-y.x(),x.y()-y.y())<=95||a==40&&(b==44||b==43)||a==31&&b==36){
                LINKS[a]|=1L<<b;LINKS[b]|=1L<<a;
            }
        }
    }
    static long owned(Campaign c,int side){
        long mask=0;
        for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).faction==side)mask|=1L<<i;
        return mask;
    }
    static int capital(Campaign c,int side){
        if(!side(side))return -1;
        if(side==Dominion.CROWN&&c.career.rank==7)return c.compact.decrees.seat(c);
        int root=CAPITAL[side];
        if(root>=0&&root<c.sites.size()&&c.sites.get(root).faction==side)return root;
        int village=-1;
        for(int i=0;i<c.sites.size();i++){
            var place=c.sites.get(i);
            if(place.faction!=side)continue;
            if(place.town)return i;
            village=i;
        }
        return village;
    }
    static long links(Campaign c,int site){
        long links=LINKS[site];
        // The campaign, not the global graph, owns temporary passages.
        if(c.war.palmRoad&&(site==35||site==39))links|=1L<<(74-site);
        if(c.war.snowRoad&&(site==28||site==34))links|=1L<<(62-site);
        return links;
    }
    static long border(Campaign c,long places){
        long next=0;
        for(long m=places;m!=0;m&=m-1)next|=links(c,Long.numberOfTrailingZeros(m));
        return next&~places;
    }
    static long linked(Campaign c,long allowed,int root){
        if(root<0||(allowed&(1L<<root))==0)return 0;
        long reached=1L<<root,queue=reached;
        while(queue!=0){
            int at=Long.numberOfTrailingZeros(queue);queue&=queue-1;
            long fresh=links(c,at)&allowed&~reached;
            reached|=fresh;queue|=fresh;
        }
        return reached;
    }
    static boolean adjacent(Campaign c,int a,int b){
        return (border(c,owned(c,a))&owned(c,b))!=0;
    }
    /** An isolated village can still trade locally, but only half its men,
     * food and public revenues reach the national supply network. */
    static boolean connected(Campaign c,int id){
        int side=c.sites.get(id).faction;
        if(!side(side))return false;
        int cap=capital(c,side);
        return id==cap||cap>=0&&((links(c,id)&(1L<<cap))!=0||
            (linked(c,owned(c,side),cap)&(1L<<id))!=0);
    }
    static boolean cuts(Campaign c,int side,int site){
        int root=capital(c,side);long own=owned(c,side);
        if(root==site)return Long.bitCount(own)>1;
        long before=linked(c,own,root)&~(1L<<site);
        return before!=linked(c,own&~(1L<<site),root);
    }
    /** Only national offensives are constrained to the supply network. Orders
     * issued directly by the player and emergency relief retain their own path. */
    static List<Integer> march(Campaign c,Party p,int destination){
        var goal=c.sites.get(destination);
        if(p.intent!=Strategy.RAID&&p.intent!=Strategy.STORM)
            return c.route(p.x,p.y,goal.x,goal.y);
        long owned=owned(c,p.faction);
        int start=Dominion.closest(c,p.x,p.y,p.faction,false);
        if(start<0){
            // An army in exile has no domestic supply graph. Only the
            // appointed columns may march from their actual map positions.
            if(p.intent==Strategy.STORM&&WarPlans.returnOrder(c,p.faction,destination,c.day())){
                var n=c.war.nations[p.faction];int slot=WarPlans.officer(c,p);
                if(slot!=-1&&n.target==destination&&c.day()>=n.muster&&
                    (slot==n.general||SiegeColumn.assigned(c,p,n)))
                    return c.route(p.x,p.y,goal.x,goal.y);
            }
            return new ArrayList<>();
        }
        if((links(c,start)&(1L<<destination))!=0)
            return c.route(p.x,p.y,goal.x,goal.y);
        int[] next=new int[PLACES];Arrays.fill(next,-1);
        long layer=1L<<destination,unused=owned;
        while(layer!=0&&next[start]<0){
            long fresh=0;
            for(long m=layer;m!=0;m&=m-1){
                int node=Long.numberOfTrailingZeros(m);
                long take=links(c,node)&unused;
                unused&=~take;fresh|=take;
                for(long k=take;k!=0;k&=k-1)next[Long.numberOfTrailingZeros(k)]=node;
            }
            layer=fresh;
        }
        if(next[start]<0)return new ArrayList<>();
        List<Integer> result=new ArrayList<>();
        double x=p.x,y=p.y;
        for(int id=next[start];id>=0;id=next[id]){
            var s=c.sites.get(id);
            var leg=c.route(x,y,s.x,s.y);
            if(leg.isEmpty()&&(x!=s.x||y!=s.y))return new ArrayList<>();
            result.addAll(leg);x=s.x;y=s.y;
            if(id==destination)break;
        }
        return result;
    }
}
