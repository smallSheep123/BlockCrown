package cn.blockcrown.sim;

import java.util.Random;

/** Standalone terrain and frame checks. No Minecraft or campaign instance. */
public final class PracticeGroundChecks {
    private static int total,unchanged,far,original,bridges,coasts,steep,woodland;
    private static long nanos,worst;
    private static int maximum,bridgeMax;
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static int clear(Terrain.Atlas atlas,int x,int z){
        var c=atlas.column(x,z);
        check(Terrain.inside(x,z)&&!c.flooded()&&!c.span(),"water or bridge "+x+","+z);
        if(c.site()>=0){
            var place=Realm.PLACES[c.site()];
            int dx=x-place.bx(),dz=z-place.bz();
            int r=Math.max(Math.abs(dx),Math.abs(dz));
            check(r>(place.town()?68:36)||place.town()&&r>=66&&Math.min(Math.abs(dx),Math.abs(dz))<=3,"town lot");
            check(c.site()!=HarbourPlan.SITE||!HarbourPlan.district(dx,dz),"quay");
            check(atlas.crop(x,z,c)!=5,"haystack");
        }
        int a=Math.floorDiv(x,6),b=Math.floorDiv(z,6),roll=Terrain.hash(atlas.seed+43,a,b);
        if(a*6+roll%5==x&&b*6+roll/7%5==z&&c.road()>=6&&c.kind()!=Terrain.SAND&&
                c.bed()>=Terrain.SEA+3&&c.bed()<=215&&roll/57%100<Provinces.density(Provinces.at(x,z),c.kind())){
            check(c.site()>=0,"forest trunk");
            var place=Realm.PLACES[c.site()];
            check(Math.hypot(x-place.bx(),z-place.bz())<place.radius()+13,"outer trunk");
        }
        return c.floor();
    }
    private static void lane(Terrain.Atlas atlas,FieldPlan p,int side,int start,int end){
        int last=0,low=Integer.MAX_VALUE,high=0;
        for(int i=start;i<=end;i++){
            int x=p.bx(side,i),z=p.bz(side,i),h=clear(atlas,x,z);
            check(i==start||Math.abs(last-h)<=1,"broken approach "+p+" at "+i);
            for(int u=-1;u<=1;u++)for(int v=-1;v<=1;v++)
                check(Math.abs(clear(atlas,x+u,z+v)-h)<=1,"ledge beside lane");
            low=Math.min(low,h);high=Math.max(high,h);
            last=h;
        }
        check(high-low<=(end==6?2:8),"excessive grade");
    }
    private static void ranks(Terrain.Atlas atlas,FieldPlan p,Practice kind){
        for(boolean ally:new boolean[]{true,false}){
            int n=kind.count(ally),files=Math.min(p.files(),n);
            for(int i=0;i<n;i++){
                int row=i/files;
                boolean archer=kind.role(ally,i)==2;
                double side=(i%files-(files-1)*.5)*1.99;
                double along=ally?(archer?0:3)-row*2.29:(archer?29:25)+row*2.17;
                clear(atlas,p.bx(side,along),p.bz(side,along));
                if(kind==Practice.VOLLEY&&ally&&archer)
                    clear(atlas,p.bx(side*.52,-5-row),p.bz(side*.52,-5-row));
            }
        }
    }
    private static FieldPlan frame(Terrain.Atlas map,int x,int z,Practice kind){
        long then=System.nanoTime();
        var p=PracticeGround.choose(map,x,z,kind);
        long dt=System.nanoTime()-then;
        nanos+=dt;worst=Math.max(worst,dt);total++;
        int range=(int)Math.round(Math.hypot(p.x()-x,p.z()-z));
        maximum=Math.max(maximum,range);
        if(range>320)far++;
        if(range==0)unchanged++;
        check(!p.choke()&&p.files()>=5&&Math.abs(Math.hypot(p.dx(),p.dz())-1)<1e-8,"bad frame");
        lane(map,p,0,kind==Practice.BLADE?0:-1,kind==Practice.BLADE?6:29);
        if(kind==Practice.PASS)lane(map,p,-3,-1,29);
        if(kind!=Practice.BLADE)ranks(map,p,kind);
        return p;
    }
    private static void survey(long seed,int samples){
        var atlas=Terrain.atlas(seed);
        for(int index=0;index<Realm.PLACES.length;index++){
            var site=Realm.PLACES[index];
            for(var kind:Practice.values()){
                var p=frame(atlas,site.bx(),site.bz(),kind);
                boolean same=p.x()==site.bx()&&p.z()==site.bz()-(site.town()?72:45)&&p.dz()==-1;
                if(same)original++;
                if(index==0&&seed==143748L)check(same&&p.files()==8,"opening changed "+kind);
                check(Math.hypot(p.x()-site.bx(),p.z()-site.bz())<=200,"left home district "+site.name());
                check(p.equals(PracticeGround.choose(atlas,site.bx(),site.bz(),kind)),"nondeterministic approach");
            }
        }
        for(int row:Terrain.Atlas.FORDS){
            int x=Terrain.blockX(atlas.crossingX(row)),z=Terrain.blockZ(row);
            for(int offset:new int[]{-55,0,55})for(var kind:Practice.values()){
                FieldPlan p=frame(atlas,x+offset,z,kind);
                int range=(int)Math.ceil(Math.hypot(p.x()-x-offset,p.z()-z));
                check(range<=256,"sent bridge practice too far "+row+" "+kind+" "+range);
                bridgeMax=Math.max(bridgeMax,range);bridges++;
            }
        }
        // Dense oak forest used to send these cavalry formations to a remote
        // settlement. Both have a usable local clearing or road link.
        if(seed==-90123L)for(int[] point:new int[][]{{-4003,7369},{-5264,8357}}){
            var p=frame(atlas,point[0],point[1],Practice.PASS);
            check(Math.hypot(p.x()-point[0],p.z()-point[1])<320,"failed to find woodland clearing");
        }
        Random rng=new Random(seed);
        for(int i=0;i<samples;i++){
            int x=Terrain.MIN_X+rng.nextInt(Terrain.W*Terrain.SCALE);
            int z=Terrain.MIN_Z+rng.nextInt(Terrain.H*Terrain.SCALE);
            var c=atlas.column(x,z);
            if(c.flooded()){i--;continue;}
            if(c.kind()==Terrain.FOREST)woodland++;
            if(c.floor()<Terrain.SEA+9)coasts++;
            if(Math.abs(atlas.column(x,z-6).floor()-c.floor())>3)steep++;
            frame(atlas,x,z,Practice.values()[i%3]);
        }
    }
    public static void main(String[] args){
        int samples=args.length==0?160:Integer.parseInt(args[0]);
        for(long seed:new long[]{143748L,1L,-90123L})survey(seed,samples);
        System.out.println("PracticeGroundChecks total="+total+" exact="+unchanged+" default towns="+original+
                " bridges="+bridges+" bridgeMax="+bridgeMax+" woods="+woodland+" shores="+coasts+" slopes="+steep+
                " max="+maximum+" far="+far+" meanUs="+nanos/total/1000+" worstUs="+worst/1000);
    }
}
