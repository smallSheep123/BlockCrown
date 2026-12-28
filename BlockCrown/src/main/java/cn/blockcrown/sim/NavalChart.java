package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.PriorityQueue;
import static cn.blockcrown.sim.Terrain.*;

/**
 * Routes use the existing survey squares. A coastal market is not necessarily on
 * the beach: take the real roads to its landing, sail only through the bay, and
 * take the road inland at the far end. No water edges are added to land routing.
 */
final class NavalChart {
    private NavalChart() {}
    record Route(int[] cells,int first,int rendezvous,int last) {}
    record Departure(Route route,int cursor) {}

    /** A player opening the chart from a quay or a town gate can be several
     * tiles from the market pin. Keep the sea route immutable. Its land
     * prefix goes from the original market to the current walking position
     * (for a return order), then from there to the very same landing. */
    static Departure board(Campaign c,Route route){
        if(route==null)return null;
        var place=c.sites.get(c.here);
        if(c.x==place.x&&c.y==place.y)return new Departure(route,0);
        int anchor=Campaign.anchor(c.seed,c.x,c.y);
        if(anchor<0||Math.abs(c.x-anchor%W)>1.0001||Math.abs(c.y-anchor/W)>1.0001)return null;
        int dock=route.cells[route.first-1];
        var home=Terrain.route(c.seed,place.x,place.y,anchor%W,anchor/W);
        // route() includes the dry anchor when leaving a fractional position.
        // That first partial step also makes turning back immediately safe.
        var out=c.route(c.x,c.y,dock%W,dock/W);
        if(anchor!=route.cells[0]&&home.isEmpty()||anchor!=dock&&out.isEmpty())return null;
        int offset=1+home.size()+out.size()-route.first;
        int[] cells=new int[route.cells.length+offset];
        if(cells.length>2048)return null;
        int n=0;
        cells[n++]=route.cells[0];
        for(int tile:home)cells[n++]=tile;
        for(int tile:out)cells[n++]=tile;
        System.arraycopy(route.cells,route.first,cells,n,route.cells.length-route.first);
        return new Departure(new Route(cells,n,route.rendezvous+offset,route.last+offset),home.size());
    }
    private record Landing(int water,List<Integer> road) {}
    private record Node(int index,int cost) {}
    // The one coastal sea with a built harbour. The smaller bounds are only for
    // scratch space. Depth, obstruction and actual connections still come from Atlas.
    private static final int LEFT=422, TOP=67, RIGHT=574, BOTTOM=282;
    private static final int WIDTH=RIGHT-LEFT+1, SIZE=WIDTH*(BOTTOM-TOP+1);
    private static boolean inside(int x,int z){return x>=LEFT&&x<=RIGHT&&z>=TOP&&z<=BOTTOM;}
    private static int local(int x,int z){return x-LEFT+(z-TOP)*WIDTH;}
    private static int cell(int n){return LEFT+n%WIDTH+(TOP+n/WIDTH)*W;}

    /** A fighting square must actually fit both ships. With the bilinear water
     * field, testing the corners of every survey tile covers the whole rectangle. */
    static boolean clear(Atlas atlas,int x,int z) {
        if(x<3||z<3||x>=W-3||z>=H-3)return false;
        for(int u=x-3;u<=x+3;u++)for(int v=z-3;v<=z+3;v++)
            if(atlas.kind(u,v)!=WATER||atlas.water(u,v)>-.012)return false;
        return true;
    }
    record Relief(int square,int hours){}
    // A signal carries farther than an arrow shot. All three hulls must
    // share an actual approach to a fighting square on this coast.
    static final int HEARING=24;
    private static boolean wet(Atlas atlas,int x,int y){
        return valid(x,y)&&atlas.kind(x,y)==WATER&&atlas.water(x,y)<=0;
    }
    static boolean openWater(Atlas atlas,double u,double v,int toX,int toY){
        int x=Campaign.round(u),y=Campaign.round(v);
        if(!wet(atlas,x,y))return false;
        int steps=(int)Math.ceil(2*Math.max(Math.abs(toX-u),Math.abs(toY-v)));
        for(int i=1;i<=steps;i++){
            int nx=Campaign.round(u+(toX-u)*i/steps),ny=Campaign.round(v+(toY-v)*i/steps);
            if(nx==x&&ny==y)continue;
            if(!wet(atlas,nx,ny)||nx!=x&&ny!=y&&(!wet(atlas,x,ny)||!wet(atlas,nx,y)))return false;
            x=nx;y=ny;
        }
        return true;
    }
    static Relief relief(Campaign c,int via,NavalTraffic.Contact trader,NavalTraffic.Contact enemy){
        if(trader==null||enemy==null)return null;
        Atlas atlas=Terrain.atlas(c.seed);
        double gap=NavalTraffic.distance(trader,c.x,c.y);
        if(gap>HEARING)return null;
        int a=via%W,b=via/W;
        if(gap<=4.5&&clear(atlas,a,b)&&openWater(atlas,trader.x(),trader.y(),a,b)&&
            openWater(atlas,enemy.x(),enemy.y(),a,b))return new Relief(via,0);
        // Only during a real attack. Search a small disc around the
        // merchant, never a remote bay on the far side of a headland.
        int x=Campaign.round(trader.x()),y=Campaign.round(trader.y());
        double best=Double.POSITIVE_INFINITY;
        Relief picked=null;
        for(int u=x-7;u<=x+7;u++)for(int v=y-7;v<=y+7;v++){
            double m=NavalTraffic.distance(trader,u,v),r=NavalTraffic.distance(enemy,u,v);
            if(m>7||r>8)continue;
            double dx=u-c.x,dy=v-c.y,d=Math.hypot(dx,dy),cost=d+1.5*m+r;
            if(cost>=best||!clear(atlas,u,v))continue;
            int hours=c.naval.diversion(c,dx,dy);
            if(hours>3||!openWater(atlas,c.x,c.y,u,v)||
                !openWater(atlas,trader.x(),trader.y(),u,v)||!openWater(atlas,enemy.x(),enemy.y(),u,v))continue;
            picked=new Relief(u+W*v,hours);best=cost;
        }
        return picked;
    }
    private static final class Bay {
        private static final int[] NEIGHBOURS={1,-1,W,-W};
        final boolean[] wet=new boolean[SIZE];
        final int[] cost=new int[SIZE],prev=new int[SIZE];
        final Atlas atlas;
        Bay(Atlas atlas){
            this.atlas=atlas;
            int[] queue=new int[SIZE];
            int count=0;
            // Windward end of the existing harbour channel. A short search
            // avoids relying on a fixed shoreline across different world seeds.
            int origin=-1,nearest=Integer.MAX_VALUE;
            for(int x=500;x<=558;x++)for(int z=178;z<=209;z++){
                int d=(x-518)*(x-518)+(z-192)*(z-192);
                if(d<nearest&&clear(atlas,x,z)){origin=local(x,z);nearest=d;}
            }
            if(origin<0)return;
            queue[count++]=origin;wet[origin]=true;
            for(int i=0;i<count;i++){
                int c=cell(queue[i]),x=c%W,z=c/W;
                for(int d=0;d<4;d++){
                    int u=x+(d==0?1:d==1?-1:0),v=z+(d==2?1:d==3?-1:0);
                    if(!inside(u,v)||wet[local(u,v)]||atlas.kind(u,v)!=WATER||atlas.water(u,v)>0)continue;
                    int n=local(u,v);wet[n]=true;queue[count++]=n;
                }
            }
        }
        Landing shore(int id) {
            var p=Realm.PLACES[id];
            int best=Integer.MAX_VALUE,wetCell=-1,dryCell=-1;
            for(int i=0;i<SIZE;i++)if(wet[i]){
                int water=cell(i);
                for(int delta:NEIGHBOURS){
                    int dry=water+delta,x=dry%W,y=dry/W;
                    int d=(p.x()-x)*(p.x()-x)+(p.y()-y)*(p.y()-y);
                    if(d>=best||!atlas.connected(x,y))continue;
                    // Keep the landing in the port's real built district.
                    if(id==HarbourPlan.SITE&&(x!=p.x()||y<p.y()+2))continue;
                    best=d;wetCell=water;dryCell=dry;
                }
            }
            if(dryCell<0)return null;
            var road=Terrain.route(atlas.seed,p.x(),p.y(),dryCell%W,dryCell/W);
            if(road.isEmpty()&&dryCell!=p.x()+p.y()*W)return null;
            road.add(0,p.x()+p.y()*W);
            return new Landing(wetCell,road);
        }
        /** Two weighted shortest paths, meeting at a deep-water anchorage.
         * No diagonal shortcuts between two beaches, roads or bridge heads. */
        boolean leg(int from,int goal,List<Integer> out){
            int a=local(from%W,from/W),b=local(goal%W,goal/W);
            Arrays.fill(cost,Integer.MAX_VALUE);
            PriorityQueue<Node> todo=new PriorityQueue<>(Comparator.comparingInt(Node::cost).thenComparingInt(Node::index));
            cost[a]=0;todo.add(new Node(a,0));
            while(!todo.isEmpty()){
                var at=todo.remove();
                int n=at.index;
                if(n==b){
                    int start=out.size();
                    for(int j=n;j!=a;j=prev[j])out.add(cell(j));
                    Collections.reverse(out.subList(start,out.size()));
                    return true;
                }
                if(at.cost>cost[n])continue;
                int c=cell(n),x=c%W,y=c/W;
                for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){
                    int u=x+dx,v=y+dy;
                    if(!inside(u,v)||dx==0&&dy==0||!wet[local(x,v)]||!wet[local(u,y)])continue;
                    int to=local(u,v);
                    if(!wet[to])continue;
                    int add=(dx==0||dy==0?10:14)+(atlas.water(u,v)>-.33?6:0);
                    if(cost[n]+add>=cost[to])continue;
                    cost[to]=cost[n]+add;prev[to]=n;todo.add(new Node(to,cost[to]));
                }
            }
            return false;
        }
        Route plot(int start,int end){
            var from=shore(start);
            var to=shore(end);
            if(from==null||to==null)return null;
            int mx=from.water%W+to.water%W,my=from.water/W+to.water/W;
            int best=Integer.MAX_VALUE,mid=-1;
            for(int i=0;i<SIZE;i++)if(wet[i]){
                int p=cell(i),x=p%W,z=p/W;
                int d=(2*x-mx)*(2*x-mx)+(2*z-my)*(2*z-my);
                if(d>=best||!clear(atlas,x,z))continue;
                best=d;mid=p;
            }
            return via(from,to,mid);
        }
        Route via(Landing from,Landing to,int mid){
            if(from==null||to==null||mid<0||!inside(mid%W,mid/W)
                    ||!wet[local(mid%W,mid/W)]||!clear(atlas,mid%W,mid/W))return null;
            var path=new ArrayList<>(from.road);
            int first=path.size();path.add(from.water);
            if(!leg(from.water,mid,path))return null;
            int meet=path.size()-1;
            if(!leg(mid,to.water,path))return null;
            int last=path.size()-1;
            for(int i=to.road.size()-1;i>=0;i--)path.add(to.road.get(i));
            return new Route(path.stream().mapToInt(Integer::intValue).toArray(),first,meet,last);
        }
    }
    // Routes depend solely on seed and fixed harbour geography. Cache only
    // immutable lanes, never an Atlas or a player/world object.
    private record Pair(long seed,int start,int end){}
    private static final LinkedHashMap<Pair,Route> chart=new LinkedHashMap<>(32,.75f,true);
    /** Only perform the interception search on a confirmed sailing order.
     * Moving targets must not evict the regular routes from the shared cache. */
    static Route pursue(long seed,int start,int end,int waypoint){
        if(!Naval.port(start)||!Naval.port(end)||start==end||waypoint<0)return null;
        var bay=new Bay(Terrain.atlas(seed));
        return bay.via(bay.shore(start),bay.shore(end),waypoint);
    }
    static Route plot(long seed,int start,int end) {
        if(!Naval.port(start)||!Naval.port(end)||start==end)return null;
        var key=new Pair(seed,start,end);
        synchronized(chart){if(chart.containsKey(key))return chart.get(key);}
        var route=new Bay(Terrain.atlas(seed)).plot(start,end);
        synchronized(chart){
            chart.put(key,route);
            if(chart.size()>32)chart.remove(chart.keySet().iterator().next());
        }
        return route;
    }
}
