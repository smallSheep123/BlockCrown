package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Dominion.*;

/** Append the frontier without rebuilding the player's kingdom or renumbering any active party.
 *  A 0.2 save stores routes as indices with a stride of 384. Re-route to their old destinations
 *  using actual coordinates, never reinterpret those indices in the new grid. */
public final class Frontier {
    private static final int OLD_WIDTH=384,OLD_SITES=24,OLD_CROWN=4,OLD_HOLDER=8;
    private Frontier(){}
    private static int flag(int id){return id==OLD_CROWN?CROWN:id;}
    private static int title(int id){return id==OLD_HOLDER?HOLDER:id;}
    private static int land(Campaign c,double x,double y){
        int tile=Campaign.anchor(c.seed,x,y);
        if(tile>=0)return tile;
        Campaign.Site port=c.sites.get(WorldAI.closest(c,x,y,-1));
        return port.x+port.y*Terrain.W;
    }
    private static List<Integer> route(Campaign c,List<Integer> old,double x,double y,int port){
        if(port>=0&&port<OLD_SITES){
            Campaign.Site s=c.sites.get(port);
            return c.route(x,y,s.x,s.y);
        }
        if(old==null||old.isEmpty())return new ArrayList<>();
        int last=old.get(old.size()-1);
        int goal=land(c,last%OLD_WIDTH,last/OLD_WIDTH);
        return c.route(x,y,goal%Terrain.W,goal/Terrain.W);
    }
    public static Campaign expand(Campaign c){
        if(c.sites.size()==Realm.PLACES.length&&c.domain.enemies.length==CROWN+1)return c;
        if(c.sites.size()!=OLD_SITES||c.domain.enemies.length!=OLD_CROWN+1)
            throw new IllegalArgumentException("Invalid 0.2 campaign");
        for(var s:c.sites){s.faction=flag(s.faction);s.lord=title(s.lord);}
        c.career.realm=flag(c.career.realm);
        c.career.patron=title(c.career.patron);
        c.gear.color=flag(c.gear.color);
        if(c.chronicle!=null&&c.chronicle.pages!=null)
            for(var e:c.chronicle.pages)e.realm=flag(e.realm);
        int[] wars=c.domain.enemies;
        c.domain.enemies=new Dominion().enemies;
        for(int i=0;i<=OLD_CROWN;i++)for(int j=i+1;j<=OLD_CROWN;j++)
            c.domain.war(flag(i),flag(j),(wars[i]&(1<<j))!=0);
        Campaign extension=new Campaign();
        Realm.populate(extension);
        c.sites.addAll(extension.sites.subList(OLD_SITES,extension.sites.size()));
        int home=land(c,c.x,c.y);
        if(Terrain.at(c.seed,Campaign.round(c.x),Campaign.round(c.y))==Terrain.WATER){
            c.x=home%Terrain.W;c.y=home/Terrain.W;c.here=c.nearestSite();
        }
        c.path=route(c,c.path,c.x,c.y,-1);
        if(!c.path.isEmpty()){
            int end=c.path.get(c.path.size()-1);
            c.targetX=end%Terrain.W;c.targetY=end/Terrain.W;
        }
        for(var p:c.parties){
            p.faction=flag(p.faction);
            if(Terrain.at(c.seed,Campaign.round(p.x),Campaign.round(p.y))==Terrain.WATER){
                int near=land(c,p.x,p.y);
                p.x=near%Terrain.W;p.y=near/Terrain.W;
            }
            p.path=route(c,p.path,p.x,p.y,p.kind==0&&p.count>0?p.destination:-1);
        }
        Dominion.init(c,OLD_SITES,OLD_HOLDER);
        WorldAI.frontier(c);
        c.paused=true;
        c.note("驿使送来了东境和南路的地图。四国已经开关放行，旧封地和行军令也都核对过了。");
        return c;
    }
}
