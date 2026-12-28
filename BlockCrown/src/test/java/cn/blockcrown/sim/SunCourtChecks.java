package cn.blockcrown.sim;

/** Walk both ways across the two halves of each sandstone tread. This
 * mirrors normal 0.6-block step height rather than allowing a jump. */
public final class SunCourtChecks {
    private static int checked,sites,aisles;
    private static void check(boolean yes,String why){
        if(!yes)throw new AssertionError(why);
        checked++;
    }
    private static void walk(int street,int soil,int top){
        var row=new SunCourt(street,soil,top);
        check(row.rise(SunCourt.ROAD)==0&&row.high(SunCourt.ROAD)==street,"road changed");
        check(row.rise(SunCourt.DOOR)==0&&row.high(SunCourt.DOOR)==top,"stair instead of threshold");
        int previous=street*2;
        for(int i=SunCourt.ROAD;i<=SunCourt.DOOR;i++){
            int rise=row.rise(i),high=row.high(i);
            check(Math.abs(rise)<=1,"two risers in a cell");
            int near=high*2-(rise>0?1:0),far=high*2-(rise<0?1:0);
            check(Math.abs(near-previous)<=1&&Math.abs(far-near)<=1,"jump at sill or stair");
            check(high<=Math.max(street,top)&&high>=Math.min(street,top-6),"excess excavation");
            previous=far;
        }
        check(previous==top*2,"hall step");
        aisles++;
    }
    private static void survey(long seed){
        var atlas=Terrain.atlas(seed);
        for(int id=0;id<Realm.PLACES.length;id++){
            var p=Realm.PLACES[id];
            if(!p.town())continue;
            var q=Realm.quarters(atlas,id);
            int s=Integer.signum(q.hallX()),x=p.bx()+q.hallX()-s*8,z=p.bz()+q.hallZ();
            var sill=atlas.column(x,z);
            check(!sill.flooded()&&!sill.span()&&sill.bed()==sill.floor(),"unsafe hall at "+id);
            sites++;
            if(id!=37)continue;
            check(x==p.bx()+s*SunCourt.DOOR,"hall moved");
            int soil=atlas.column(p.bx()+s*22,z).bed();
            for(int lane=-4;lane<=4;lane++){
                int road=atlas.column(p.bx()+s*SunCourt.ROAD,z+lane).bed();
                walk(road,soil,sill.bed());
            }
            if(seed==143748){
                check(x==3167&&z==6969&&sill.bed()==179,"changed original survey");
                var stairs=new SunCourt(179,soil,sill.bed());
                check(stairs.high(24)==176&&stairs.rise(24)==0,"lost recessed court");
                check(stairs.rise(21)<0&&stairs.rise(30)>0,"missing opposing stairs");
            }
        }
    }
    public static void main(String[] args){
        for(int top:new int[]{-7,0,1,141,179,401})for(int d=-10;d<=10;d++)
            for(int soil=-12;soil<=12;soil++)walk(top+d,top+soil,top);
        for(long seed:new long[]{143748L,143749L,42L,81745L,7081L,-45190L})survey(seed);
        if(args.length>0)for(int seed=0;seed<Integer.parseInt(args[0]);seed++)survey(seed);
        System.out.println("SUN_COURT_OK halls="+sites+" rows="+aisles+" checks="+checked);
    }
}
