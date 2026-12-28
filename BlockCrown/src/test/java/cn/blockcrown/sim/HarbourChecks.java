package cn.blockcrown.sim;

import static cn.blockcrown.sim.HarbourPlan.*;
import static cn.blockcrown.sim.SurveyChecks.must;
import static cn.blockcrown.sim.Terrain.*;

/** Also callable as a standalone sweep. SurveyChecks exercises this on every reference seed. */
public final class HarbourChecks {
    private static int lowest=999,highest;
    static void verify(Atlas map){
        var port=Realm.PLACES[SITE];
        int bx=port.bx(),bz=port.bz(),grade=map.grade(SITE);
        highest=Math.max(highest,grade);lowest=Math.min(lowest,grade);
        must(grade>=SEA+14&&grade<=SEA+22,"port too far above the sea");
        must(Realm.quarters(map,SITE).yardZ()>0,"harbour light points inland");
        must(map.hasRoad(port.x(),port.y()+3),"missing quay road");
        must(map.kind(port.x(),port.y()+4)==WATER,"dry harbour");
        var path=route(map.seed,port.x(),port.y()+3,port.x(),port.y());
        must(path.size()==3,"quay cut off from square");
        for(int dx=-3;dx<=3;dx++){
            int last=grade;
            for(int dz=0;dz<SHORE;dz++){
                var c=map.column(bx+dx,bz+dz);
                must(!c.flooded()&&Math.abs(c.floor()-last)<=1,"gate road step");
                last=c.floor();
            }
        }
        for(int dx=-33;dx<=33;dx++)for(int dz=98;dz<SHORE;dz++){
            int x=bx+dx,z=bz+dz;
            var c=map.column(x,z);
            must(c.site()==SITE&&c.floor()==DECK&&Realm.near(x,z)==SITE,"sloped dry quay");
            must(map.kind(cellX(x),cellY(z))!=WATER,"return to map rounded into sea");
            must(map.crop(x,z,c)==0,"crop at bollard");
        }
        for(int dx=-36;dx<=36;dx++)for(int dz=SHORE;dz<=176;dz++){
            int x=bx+dx,z=bz+dz;
            var c=map.column(x,z);
            must(c.flooded()&&map.place(x,z)==SITE&&Realm.near(x,z)<0,"water is a land shortcut");
            if(dz>=VESSEL-7&&dz<=VESSEL+7)must(c.bed()<SEA-5,"ship aground");
        }
        for(int z=SHORE;z<=26*SCALE;z+=4)must(map.column(bx,bz+z).flooded(),"harbour channel closed");
    }
    public static void main(String[] args){
        int n=args.length==0?24:Integer.parseInt(args[0]);
        for(int i=0;i<n;i++){
            long seed=i==0?143748:mix(19373L*i);
            try{verify(atlas(seed));}
            catch(AssertionError e){throw new AssertionError("Harbour at "+seed,e);}
        }
        System.out.println("Harbour seeds="+n+" plaza="+lowest+".."+highest+" quay="+DECK+
            " sea="+SEA+" checks="+SurveyChecks.checks);
    }
}
