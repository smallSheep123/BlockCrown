package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Civic.Duty;

/** Residents keep the same address after a change of ruler. Coordinates are local
 * to a public square; only surveyed floors are absolute. Paths are never saved. */
public final class CivicPlan {
    private CivicPlan(){}
    public record Stop(int x,int z,int floor) {
        public Stop(int x,int z){this(x,z,Integer.MIN_VALUE);}
        public boolean exact(){return floor!=Integer.MIN_VALUE;}
    }
    public record Post(int worker,boolean guard,Stop start,Stop door,Stop home,Stop market,Stop workshop,Stop table) {
        public boolean dock(){return start.z()>=98;}
        public boolean indoors(Duty d){
            return d==Duty.HOME||d==Duty.SHELTER||d==Duty.MEAL&&table.equals(home);
        }
        public Stop destination(Duty duty,boolean returning){
            return switch(duty){
                case SHELTER,HOME -> home;
                case ALARM,WATCH -> start;
                case PATROL -> returning?start:market;
                case MARKET -> returning?workshop:market;
                case WORK -> returning?market:workshop;
                case MEAL -> table;
            };
        }
        public int dwell(Duty duty,int leg){
            int roll=Math.floorMod(worker*59+leg*79+start.z()*13,101);
            return switch(duty){
                case PATROL -> 46+roll/2;
                case MARKET -> 173+roll;
                case WORK -> (leg%2==0?328:92)+roll;
                case HOME,MEAL,WATCH,ALARM,SHELTER -> -1;
            };
        }
    }

    // Each household has an unobstructed place at least two steps past the front wall.
    // The shop and table are on the worker's side of the road, even for rotated lots.
    private static Post family(int slot,int sign,int row,Realm.Home lot,boolean town){
        int ux=lot.turned()?0:lot.depth(),uz=lot.turned()?lot.depth():0;
        var door=new Stop(lot.doorX(),lot.doorZ(),lot.floor());
        var inside=new Stop(door.x()+3*ux,door.z()+3*uz,lot.floor());
        var porch=new Stop(door.x()-2*ux,door.z()-2*uz);
        var stall=switch(row){
            case 0->new Stop(5*sign,-5);
            case 1->new Stop(6*sign,4);
            // The short east row shares the southern stalls, visible from the crossroads.
            case 2->new Stop(7*sign,!town&&sign>0?6:-5);
            case 3->new Stop(7*sign,6);
            case 4->new Stop(20*sign,-2);
            default->new Stop(20*sign,2);
        };
        var bench=switch(row){
            case 0->new Stop(7*sign,-9);
            case 1->new Stop(7*sign,10);
            case 2->town?new Stop(20*sign,-25):new Stop(9*sign,sign<0?-15:14);
            case 3->new Stop(20*sign,25);
            case 4->new Stop(34*sign,-17);
            default->new Stop(34*sign,17);
        };
        var table=switch(row){
            case 0->new Stop(5*sign,-5);
            case 1->inside;
            case 2,3->new Stop(7*sign,row==2?-6:3);
            default->new Stop(20*sign,row==4?-1:1);
        };
        return new Post(slot,false,porch,door,inside,stall,bench,table);
    }
    private static Post post(int slot,int x,int z,int u,int v){
        var stand=new Stop(x,z);
        return new Post(slot,true,stand,stand,stand,new Stop(u,v),stand,stand);
    }
    private static Stop quay(int x,int z){return new Stop(x,z,HarbourPlan.DECK+1);}
    private static Post docker(int sign){
        var anchor=quay(10*sign,99);
        var entry=quay(15*sign,102);
        return new Post(sign<0?12:13,false,anchor,entry,quay(20*sign,102),quay(6*sign,104),
            quay(10*sign,106),quay(sign<0?-9:-6,101));
    }
    // Two rotated doorways open onto the north and south streets. The other
    // families come from the craft lanes by the side gates.
    private static final int[] WEST={0,1,6,5,9,10},EAST={0,1,2,7,9,10};
    /** The west lodge just south of the square has no public worker
     * assigned to it. Reuse the generated door, including its rotation. */
    public static Realm.Home townHouse(Terrain.Atlas map,int site){
        if(site<0||site>=Realm.PLACES.length||!Realm.PLACES[site].town())return null;
        var place=Realm.PLACES[site];
        return Realm.homes(map,place,Realm.quarters(map,site),-1).get(4);
    }
    public static List<Post> assign(Terrain.Atlas map,int site){
        var result=new ArrayList<Post>(24);
        var place=Realm.PLACES[site];
        var quarter=place.town()?Realm.quarters(map,site):null;
        for(int sign=-1;sign<=1;sign+=2){
            var homes=Realm.homes(map,place,quarter,sign);
            int parity=sign<0?0:1;
            int[] rows=sign<0?WEST:EAST;
            for(int i=0;i<(place.town()?rows.length:3);i++)
                result.add(family(2*i+parity,sign,i,homes.get(place.town()?rows[i]:i),place.town()));
            if(place.town()){
                result.add(post(parity,sign*2,-67,sign*2,-54));
                result.add(post(parity+2,sign*3,-51,sign*3,-26));
                result.add(post(parity+4,sign*3,51,sign*3,27));
                result.add(post(parity+6,sign*17,-1,sign*45,-1));
                result.add(post(parity+8,sign*2,-sign*16,sign*2,-sign*8));
            }else{
                result.add(sign<0?post(0,-2,-15,-2,-6):post(1,18,2,11,2));
            }
            if(site==HarbourPlan.SITE)result.add(docker(sign));
        }
        return List.copyOf(result);
    }
}
