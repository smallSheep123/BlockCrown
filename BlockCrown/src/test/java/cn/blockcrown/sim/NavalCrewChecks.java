package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.NavalDuel.*;
import static cn.blockcrown.sim.NavalFleet.*;
import static java.lang.Math.*;

/** Rebuild every sailing watch from the four current ranks, and cross-check
 * award/attrition paths that have either a full report or just the old losses. */
public final class NavalCrewChecks {
    private NavalCrewChecks(){}
    private static int checks,saves;
    private static Class<?> codec;
    private static Object gson;
    private static void check(boolean ok,String why){
        checks++;if(!ok)throw new AssertionError(why);
    }
    private static String encode(Object o)throws ReflectiveOperationException {
        return (String)codec.getMethod("toJson",Object.class).invoke(gson,o);
    }
    private static <T> T decode(String raw,Class<T> t)throws ReflectiveOperationException {
        return t.cast(codec.getMethod("fromJson",String.class,Class.class).invoke(gson,raw,t));
    }
    private static Campaign reload(Campaign c)throws ReflectiveOperationException {
        check(c.naval.valid(c)&&c.roster.valid(c)&&c.mission.valid(c),"before reload");
        if(codec==null)return c;
        var next=decode(encode(c),Campaign.class);
        check(next.naval.valid(next)&&next.roster.valid(next)&&next.mission.valid(next),"after reload");
        check(next.random==c.random&&next.gold==c.gold&&next.time==c.time&&
            encode(c.naval).equals(encode(next.naval))&&encode(c.roster).equals(encode(next.roster)),"ledger changed");
        saves++;return next;
    }
    private static void issue(Campaign c,int code){
        var q=c.naval.offer(c,code);
        check(q.enabled(),code+" blocked: "+q.block());
        c.command("naval",code,q.stamp());
        check(c.naval.valid(c)&&c.mission.valid(c),"failed order "+code);
    }
    private static Campaign port(){
        var c=Campaign.create(143748L);var p=Realm.PLACES[30];c.setFoot(p.bx(),p.bz(),true);
        c.gold=1000;
        c.roster.recruit(c,1,4,30,"市镇募兵");
        c.roster.recruit(c,2,5,30,"市镇募兵");
        check(!c.naval.offer(c,SHIELDS).enabled(),"watch without a ship");
        issue(c,BUY);issue(c,BUILD);issue(c,BUILD);
        return c;
    }
    private static int[] ids(Campaign c){
        var plan=new NavalCrew(c);int[] ids=new int[plan.size()];
        var manifest=plan.manifest(c);
        check(manifest.length==c.count(),"crew list includes absent soldiers");
        var shown=new java.util.HashSet<Integer>();
        for(var member:manifest)check(member!=null&&member.status==Roster.READY&&shown.add(member.id),"duplicate or absent sailor");
        for(int i=0;i<plan.size();i++){
            var person=ComradeLook.slot(c,plan.role(i),plan.seat(i));
            ids[i]=person.number();
            check(ids[i]==manifest[i].id&&manifest[i].role==plan.role(i),"listed person not at assigned post");
            for(int j=0;j<i;j++)check(ids[i]!=ids[j],"two berths for one person");
        }
        return ids;
    }
    private static void shipyard()throws Exception{
        var c=port();int[] original=ids(c);int cash=c.gold,clock=c.time;
        long rng=c.random;
        var f=c.naval.fleet;
        check(f.watch()==0&&new NavalCrew(c).flagship(2)==0,"legacy deck");
        if(codec!=null){
            var legacy=encode(f).replace("\"watch\":0,","");
            check(!legacy.contains("\"watch\""),"legacy fixture");
            c.naval.fleet=decode(legacy,NavalFleet.class);
            check(c.naval.valid(c)&&c.naval.fleet.watch()==0&&Arrays.equals(original,ids(c)),"legacy order");
            for(int bad:new int[]{-1,3,Integer.MAX_VALUE}){
                c.naval.fleet=decode(encode(f).replace("\"watch\":0","\"watch\":"+bad),NavalFleet.class);
                check(!c.naval.valid(c),"invalid plan accepted");
            }
            c.naval.fleet=f;
        }
        var delay=c.naval.offer(c,ARCHERS);
        issue(c,SHIELDS);
        c.command("naval",ARCHERS,delay.stamp());
        var wall=new NavalCrew(c);
        check(f.watch()==1&&wall.flagship(1)+wall.flagship(0)==5&&wall.flagship(2)==2,"mixed deck or stale ticket");
        check(wall.role(wall.leader(0))==0&&wall.role(wall.leader(1))==2,"wrong wing leaders");
        check(!c.naval.offer(c,SHIELDS).enabled()&&!c.naval.offer(c,33).enabled(),"invalid action");
        issue(c,ARCHERS);c=reload(c);
        var volley=new NavalCrew(c);
        check(c.naval.fleet.watch()==2&&volley.flagship(2)==5&&volley.flagship(1)==2&&!Arrays.equals(original,ids(c)),"archer watch");
        issue(c,ROSTER);
        check(new NavalCrew(c).leader(0)<0&&new NavalCrew(c).size()==7&&c.naval.fleet.watch()==2,"wing toggle lost assignment");
        issue(c,ROSTER);issue(c,AUTO);
        check(c.naval.fleet.watch()==0&&Arrays.equals(original,ids(c))&&cash==c.gold&&clock==c.time&&rng==c.random,"reset cost or roster");
        c.naval.fleet.damage(0,0);issue(c,SHIELDS);
        check(c.naval.fleet.slot(c,0)==1&&new NavalCrew(c).size()==9&&new NavalCrew(c).leader(1)<0,"unseaworthy wing");
        check(ids(c).length==9,"lost replacement crew");
    }
    private static void ranks(){
        var c=port();
        for(int hull=1;hull<=2;hull++){
            if(hull==2)issue(c,UPGRADE);
            for(int cutters=0;cutters<=2;cutters++){
                for(int k=0;k<2;k++)c.naval.fleet.damage(k,k<cutters?FRAME:0);
                for(int order=0;order<3;order++){
                    c.naval.fleet.apply(AUTO+order);
                    for(int a=0;a<=4;a++)for(int b=0;b<=7;b++)for(int d=0;d<=7;d++)for(int r=0;r<=3;r++){
                        c.troops=new int[]{a,b,d,r};
                        int n=c.naval.fleet.aboard(c),wings=c.naval.fleet.manned(c);
                        var deployed=NavalCrew.deployment(c);var list=new NavalCrew(c);
                        check(n==list.size()&&list.aboard()==n-2*wings,"ghosts");
                        if(order==0)check(Arrays.equals(deployed,ComradeLook.deployment(c,n)),"changed old order");
                        int[] checkRank=new int[4],ships=new int[SHIPS];
                        for(int i=0;i<n;i++){
                            int arm=list.role(i),at=list.seat(i),ship=list.vessel(i);
                            check(at==checkRank[arm]++&&at<c.troops[arm],"nonconsecutive rank");
                            check(ship==OWN||ship>=CUTTER&&ship<CUTTER+wings,"wrong hull");
                            if(ships[ship]++==0&&ship!=OWN)check(list.leader(ship-CUTTER)==i,"wrong leader");
                        }
                        check(Arrays.equals(checkRank,deployed)&&ships[OWN]==list.aboard(),"manifest drift");
                        check(deployed[0]>=min(a,3),"named comrade omitted");
                        for(int j=0;j<2;j++)check(ships[CUTTER+j]==(j<wings?2:0),"partial crew");
                    }
                }
                c.troops=new int[]{3,4,5,0};c.naval.fleet.repair();
            }
        }
    }
    private static Campaign sortie(int watch,int wreck,int target){
        var c=port();
        if(watch!=0)issue(c,AUTO+watch);
        if(wreck>=0)c.naval.fleet.damage(wreck,MINIMUM);
        issue(c,Naval.patrol(35,target));
        c.command("speed",4,0);
        for(int i=0;i<1200&&c.naval.sailing()&&!c.mission.active();i++)c.tick();
        check(c.naval.engaged(c)&&c.naval.contact()==target&&c.mission.allowed(c)==11,"real patrol not found");
        return c;
    }
    private static void reports()throws Exception{
        for(int mode=0;mode<3;mode++)for(boolean field:new boolean[]{false,true}){
            var c=reload(sortie(mode,-1,4));
            var list=new NavalCrew(c);var party=ids(c);
            int aboard=c.mission.allowed(c);int[] scores=new int[aboard];
            java.util.Set<Integer> present=new java.util.HashSet<>();
            for(int id:party)present.add(id);
            int leader=list.leader(0);
            check(!c.naval.offer(c,AUTO+(mode+1)%3).enabled(),"changed watch during encounter");
            if(field){
                scores[leader]=1;
                c.roster.field(party,new int[]{1},scores);
            }
            check((NavalCalls.manifest(c)&0x700)==0x700,"missing comrades");
            c.mission.settle(c,FieldMission.FAILURE,73,false,new int[]{1,0,0,0},field?0:1,0,new int[4]);
            check(c.count()==11&&!c.mission.active()&&c.naval.returning()&&
                c.roll.status(0)==Cohort.WOUNDED&&c.roster.deployment()==null,"missing or duplicate casualty");
            // Repeating the old outcome cannot roll a second injury or add a fight.
            c.mission.settle(c,FieldMission.FAILURE,70,false,new int[]{1,0,0,0},1,0,new int[4]);
            c=reload(c);
            for(int id=1;id<=12;id++){
                var m=c.roster.get(c,id);int count=present.contains(id)?1:0;
                check(m!=null&&m.fights==count&&m.together==count,"wrong watch credited "+mode+"/"+field+" seat "+id);
                check(m.kills==(field&&id==party[leader]?1:0),"kill transferred");
            }
            check(c.naval.hp()==73&&c.naval.fleet.watch()==mode&&new NavalCrew(c).size()==11,"after action watch");
            check(Arrays.stream(ids(c)).noneMatch(id->id==1),"injured sailor posted again");
        }
        var c=sortie(2,-1,4);
        c.command("withdraw",c.mission.serial,FieldMission.NAVAL);
        for(int id=1;id<=12;id++)check(c.roster.get(c,id).fights==0,"withdrawal before boarding");
    }
    private static void withdrawal()throws Exception{
        for(boolean action:new boolean[]{false,true}){
            var c=sortie(1,-1,4);
            var list=new NavalCrew(c);int[] names=ids(c);int leader=list.leader(0);
            int gold=c.gold,virtue=c.honour.value(c,Honour.VALOUR),serial=c.mission.serial;
            int[] score=new int[names.length],losses=new int[4];
            if(action){score[leader]=1;losses[0]=1;}
            c.roster.field(names,action?new int[]{1}:new int[0],score);
            c.mission.settle(c,FieldMission.WITHDRAW,action?79:96,action,losses,0,0,new int[4]);
            c.command("withdraw",serial,FieldMission.NAVAL);
            c=reload(c);
            check(c.count()==(action?11:12)&&c.roster.deployment()==null&&c.naval.defeats()==1&&
                c.naval.victories()==0&&c.gold==gold&&c.honour.value(c,Honour.VALOUR)==virtue,"retreat rewards");
            check(c.roll.status(0)==(action?Cohort.WOUNDED:Cohort.READY),"retreat dressings");
            for(int id=1;id<=12;id++){
                var m=c.roster.get(c,id);
                check(m.fights==0&&m.together==0&&m.kills==(action&&names[leader]==id?1:0),
                    "retreat changed training or erased score "+id);
            }
        }
    }
    private static void castaways()throws Exception{
        // Same sinking, four genuine outcomes. The third sailor is on the
        // reserve list; a fourth has already gone through the casualty roll.
        for(int result:new int[]{FieldMission.SUCCESS,FieldMission.WITHDRAW,FieldMission.INJURY,FieldMission.FAILURE}){
            var c=reload(sortie(1,-1,4));
            var plan=new NavalCrew(c);int[] roster=ids(c);
            var list=plan.manifest(c);int named=0,ordinary=0,fallen=0;
            for(int i=0;i<roster.length;i++){
                var m=list[i];
                if(plan.vessel(i)>=CUTTER){
                    if(m.member>=0)named=m.id;else ordinary=m.id;
                }else if(m.member>=0)fallen=m.id;
            }
            check(named>0&&ordinary>0&&fallen>0,"unmixed wreck");
            int out=list[plan.size()].id,capacity=c.company.occupied(c);
            int captured=c.roster.get(c,fallen).member;
            int[] casualties=new int[4];casualties[c.roster.get(c,fallen).role]++;
            c.roster.field(roster,new int[]{fallen},new int[roster.length]);
            c.naval.fleet.damage(0,0);c.naval.fleet.damage(1,0);
            int[] drift={named,ordinary,named,fallen,out,0,-17,ordinary};
            c.mission.settle(c,result,73,false,casualties,0,0,new int[4],drift);
            c.mission.settle(c,result,73,false,casualties,0,0,new int[4],drift);
            boolean held=result==FieldMission.SUCCESS;
            c=reload(c);
            check(c.company.occupied(c)==capacity&&c.company.injured(c)==(held?1:3)&&
                c.company.injured()==(held?0:1)&&c.roll.status(captured)==Cohort.WOUNDED,
                "wrong number of patients");
            check(c.naval.receipt().contains(held?"捞起 2 人":"落水收治 2 人"),"wreck receipt");
            for(var m:c.roster.people(c)){
                boolean wounded=m.id==fallen||!held&&(m.id==named||m.id==ordinary);
                check(m.wounds==(wounded?1:0)&&m.status==(wounded?Roster.WOUNDED:Roster.READY)&&
                    m.fights==((result==FieldMission.WITHDRAW||m.id==out)?0:1),"wrong wound #"+m.id);
                if(m.id==named)check((c.roll.cohort.until[m.member]>c.day())!=held,"missing recovery date");
            }
            if(!held){
                check(c.roster.recoverOne(c,ordinary)&&!c.roster.recoverOne(c,ordinary),"ordinary patient twice");
                check(c.company.occupied(c)==capacity&&c.company.injured(c)==2,"ordinary discharge");
                reload(c);
            }
        }
        int outcomes=0;
        for(int k=0;k<64&&outcomes!=7;k++){
            var c=Campaign.create(1800+k);
            c.roster.recruit(c,2,c.limit(),30,"市镇募兵");
            int full=c.company.occupied(c);
            check(full>c.limit(),"lost over-capacity fixture");
            c.mission.type=FieldMission.NAVAL;
            c.roster.field(new int[]{1,2,3,4},new int[]{1,4},new int[4]);
            var report=c.roster.deployment();
            // Exercise the unprotected casualty table too. Nobody can
            // restore a captive or the dead by supplying that number again.
            c.roll.cohort.casualties(c,false,new int[]{1,0,1,0},false,true);
            int remaining=c.company.occupied(c),after=c.roll.status(0);
            check(c.roster.survivors(c,report,new int[]{1,2,2,4,5},false)==1&&
                c.roster.survivors(c,report,new int[]{1,2,4},false)==0&&c.roll.status(0)==after&&
                c.roll.status(1)==Roster.WOUNDED&&c.roster.get(c,2).wounds==1&&
                c.company.occupied(c)==remaining&&c.roster.get(c,4).status==Roster.DEAD&&
                c.roster.get(c,5).status==Roster.READY,"duplicate, captive or reserve");
            outcomes|=after==Roster.WOUNDED?1:after==Roster.CAPTURED?2:after==Roster.DEAD?4:0;
        }
        check(outcomes==7,"untested casualty table");
        // No report can be reconstructed from an unconfirmed or older scene.
        var old=sortie(1,-1,4);
        old.mission.settle(old,FieldMission.WITHDRAW,82,false,new int[4],0,0,null,new int[]{1,2,3});
        check(old.company.injured(old)==0&&old.count()==12,"guessed a swimmer from missing report");
    }
    private static void rails(){
        for(int lane:new int[]{-1,1})for(int i=0;i<7;i++){
            var q=NavalGangway.guard(lane,i);
            for(double dx:new double[]{-.32,.32})for(double dz:new double[]{-.32,.32})
                check(NavalGangway.covered(q.u()+dx,q.v()+dz),"guard over water");
            check(q.u()< -NavalGangway.GAP&&NavalGangway.screened(q.u(),q.v())==(i<3?lane:0),"false cover");
            for(int j=0;j<i;j++){
                var other=NavalGangway.guard(lane,j);
                check(hypot(q.u()-other.u(),q.v()-other.v())>1,"overlap");
            }
        }
        for(int lane:new int[]{-1,1})for(int n=1;n<=7;n++){
            double previous=0;int ready=0;
            var files=new java.util.HashSet<NavalGangway.Waypoint>();
            for(int i=0;i<n;i++){
                var q=NavalGangway.station(lane,i,n);
                check(files.add(q)&&q.v()*lane>=previous,"crossed watch files");
                previous=q.v()*lane;
                if(q.u()>-2){
                    for(double a:new double[]{-.40,.40})for(double v:new double[]{-.40,.40})
                        check(NavalGangway.screened(q.u()+a,q.v()+v)==lane,"outside guard radius");
                    ready++;
                }
            }
            check(ready==Math.min(3,n),"empty front rank");
        }
        check(NavalGangway.choose(3,-.1,-2,0,0,4,0)==-1&&NavalGangway.choose(3,-.1,-2,0,4,0,0)==1,
            "raiders ignore open lane");
        check(NavalGangway.choose(.05,5,-1.8,4,0,5,0)==1,"walked across open water");
    }
    /** A two-wing patrol receives actual hits. Hold the flagship stationary
     * and compare luffing the surviving cutter against leaving it on attack. */
    private static void rescue(int slot,int order){
        var c=sortie(1,slot,4);
        var d=new NavalDuel(c);
        var sunk=d.hull(CUTTER+slot);var boat=d.hull(CUTTER+1-slot);
        int start=-1,mask=0;
        double[] x=new double[2],z=new double[2];
        d.order(1-slot,2,2);d.distress(boat.x(),boat.z());
        check(!d.takingLines(boat.id),"rescue without a wreck");
        for(int t=0;t<475&&d.phase()==Phase.SAIL;t++){
            d.order(0,2,2);d.order(1,2,2);
            d.clearLines();
            int reload=boat.reload();
            if(start>=0){
                d.order(1-slot,order<0?0:2,max(0,order));
                for(int j=0;j<2;j++)if((mask&1<<j)==0)d.distress(x[j],z[j]);
                check(!d.takingLines(sunk.id)&&d.takingLines(boat.id)==(order==2&&boat.hp()>0),"uncommanded pickup");
                for(int j=0;j<2;j++)if((mask&1<<j)==0&&d.alongside(boat.id,x[j],z[j])){
                    check(boat.speed()<=.089&&NavalWatch.reach(boat,x[j],z[j])<=6&&
                        !NavalWatch.recoverable(d.own,x[j],z[j]),"unreachable rescue");
                    mask|=1<<j;
                }
                if(mask==3)break;
            }
            d.step(0,-1,false,7);
            if(start>=0&&order==2){
                check(boat.reload()==reload,"winch reloaded during rescue");
                for(var signal:d.events())check(signal.kind()!=Event.LOOSE||signal.ship()!=boat.id,"volley during rescue");
            }
            if(sunk.hp()==0&&start<0){
                start=t;
                for(int j=0;j<2;j++){
                    double across=j==0?1.04:-1.04,along=j==0?-2.55:2.18;
                    x[j]=sunk.x()-sunk.dz()*across+sunk.dx()*along;
                    z[j]=sunk.z()+sunk.dx()*across+sunk.dz()*along;
                    check(NavalWatch.reach(boat,x[j],z[j])>12,"already nearby");
                }
            }
        }
        check(start>0&&(order==2?mask==3&&d.now()-start<224:mask==0),"unrealistic pickup time "+slot+" "+order+" "+mask);
        check(c.count()==12&&c.naval.fleet.hull(slot)==MINIMUM,"premature settlement");
        d.clearLines();
        check(!d.takingLines(boat.id),"sticky after rescue");
        d.account(c,c.mission.serial);
        check(c.count()==12&&c.naval.fleet.hull(slot)==0,"wreck accounted twice");
        System.out.println("CREW_LINE slot="+slot+" order="+order+" result="+Integer.bitCount(mask)+" elapsed="+(d.now()-start));
    }
    public static void main(String[]args)throws Exception{
        try{codec=Class.forName("com.google.gson.Gson");gson=codec.getConstructor().newInstance();}
        catch(ClassNotFoundException skipped){System.out.println("NAVAL_CREW_SAVE skipped: no Gson");}
        shipyard();ranks();rails();reports();withdrawal();castaways();
        for(int slot=0;slot<2;slot++)for(int order:new int[]{-1,0,2})rescue(slot,order);
        System.out.println("NAVAL_CREW_CHECKS assertions="+checks+" saves="+saves);
    }
}
