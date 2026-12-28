package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.HashSet;

import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.NavalDuel.*;

/** Real patrol versus the same privateer. The opening hull is the lowest
 * still legal at departure. The shooting, the wreck and every recovery are
 * resolved by the normal controls and a field roster, not by a damage roll. */
public final class NavalWreckChecks {
    private NavalWreckChecks(){}
    private static int checks,saves;
    private static Object gson;
    private static Class<?> codec;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);checks++;}
    private static Campaign reload(Campaign c)throws Exception{
        check(c.naval.valid(c)&&c.mission.valid(c)&&c.roster.valid(c),"invalid manifest");
        if(codec==null)return c;
        String json=(String)codec.getMethod("toJson",Object.class).invoke(gson,c);
        var next=(Campaign)codec.getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
        check(next.naval.valid(next)&&next.mission.valid(next)&&next.roster.valid(next)&&
            next.time==c.time&&next.random==c.random&&next.count()==c.count()&&next.gold==c.gold&&
            next.naval.hp()==c.naval.hp()&&next.naval.receipt().equals(c.naval.receipt()),"save changed result");
        saves++;return next;
    }
    private static void issue(Campaign c,int action){
        var q=c.naval.offer(c,action);check(q.enabled(),q.block());
        c.command("naval",action,q.stamp());
    }
    private static Campaign start(int wings)throws Exception{
        var c=Campaign.create(143748L);var p=Realm.PLACES[30];c.setFoot(p.bx(),p.bz(),true);
        if(wings==2)c.gold+=110;
        c.roster.recruit(c,0,5,30,"市镇募兵");
        issue(c,BUY);
        for(int i=0;i<wings;i++)issue(c,NavalFleet.BUILD);
        var hp=Naval.class.getDeclaredField("hull");hp.setAccessible(true);hp.setInt(c.naval,32);
        issue(c,Naval.patrol(35,3));c.command("speed",4,0);
        for(int i=0;i<1200&&!c.mission.active()&&c.naval.sailing();i++)c.tick();
        check(c.naval.engaged(c)&&c.naval.contact()==3&&c.naval.hp()==32&&
            c.naval.fleet.manned(c)==wings&&c.naval.defeats()==0,"wrong pursuit");
        return reload(c);
    }
    private static NavalDuel sink(Campaign c,int order){
        var d=new NavalDuel(c);
        for(int i=0;i<d.escorts();i++)d.order(i,2,order);
        for(int i=0;i<440&&!d.ended();i++)d.step(0,-1,false,c.mission.forecast(c));
        check(d.phase()==Phase.LOST&&d.own.hp()==0&&d.foe.hp()>0&&!d.boarded(),"missed real sinking");
        return d;
    }
    private static void aftermath(int wings,int order,boolean withdraw)throws Exception{
        var c=start(wings);var watch=new NavalCrew(c);var list=watch.manifest(c);
        int[] field=new int[watch.size()];
        int ticket=c.mission.serial,opening=c.gold;
        int[] seats=new int[watch.aboard()];
        for(int i=0,n=0;i<field.length;i++){
            field[i]=list[i].id;
            if(watch.vessel(i)==OWN)seats[n++]=field[i];
        }
        var d=withdraw?new NavalDuel(c):sink(c,order);
        double[] x=new double[seats.length],z=new double[seats.length];
        for(int i=0;i<x.length;i++){
            var q=NavalGangway.seat(i);
            x[i]=d.own.x()-d.own.dz()*q.u()+d.own.dx()*q.v();
            z[i]=d.own.z()+d.own.dx()*q.u()+d.own.dz()*q.v();
        }
        int[] free=new int[wings];Arrays.fill(free,2);
        int[] path=d.lifelines(x,z,free);
        var patients=new HashSet<Integer>();
        int[] received=new int[wings];
        for(int i=0;i<path.length;i++){
            if(path[i]<0){if(!withdraw)patients.add(seats[i]);continue;}
            var h=d.hull(path[i]);
            check(++received[path[i]-CUTTER]<=2&&h.hp()>0&&h.speed()<=.089&&
                NavalWatch.reach(h,x[i],z[i])<=16,"distant or full tender");
        }
        check(d.saved()==Arrays.stream(received).sum()&&Arrays.stream(d.lifelines(x,z,free)).allMatch(i->i<0),"rescued twice");
        if(wings==1)check(d.saved()==(withdraw||order==0?0:order==1?2:1),"unexpected patrol pickup "+order+" "+d.saved());
        if(wings==2&&order>0)check(d.saved()>=2,"second boat failed to pick up an eligible patient");
        d.account(c,ticket);
        c.roster.field(field,new int[0],new int[field.length]);
        c.mission.settle(c,withdraw?FieldMission.WITHDRAW:FieldMission.FAILURE,d.own.hp(),false,
                new int[4],0,0,new int[4],patients.stream().mapToInt(i->i).toArray());
        check(!c.mission.active()&&c.naval.defeats()==1&&c.naval.victories()==0&&
            c.naval.returning()&&c.gold==opening&&c.company.injured(c)==patients.size()&&
            c.naval.hp()==(withdraw?32:0),"wrong receipt "+c.naval.receipt());
        if(!patients.isEmpty())check(c.naval.receipt().contains("落水收治 "+patients.size()+" 人"),"missing patients");
        if(d.saved()>0)check(c.naval.receipt().contains("僚舰接救 "+d.saved()+" 人"),"missing rescue credit");
        String receipt=c.naval.receipt();
        c=reload(c);d.account(c,ticket);
        c.mission.settle(c,FieldMission.SUCCESS,96,true,new int[4],0,0,new int[4],field);
        c.command("withdraw",ticket,FieldMission.NAVAL);
        check(!c.mission.active()&&c.naval.receipt().equals(receipt)&&c.naval.defeats()==1&&c.naval.victories()==0&&
            c.gold==opening&&c.count()+patients.size()==8&&c.company.occupied(c)==8,"replayed settlement");
        for(int i=0;i<8;i++){
            var m=c.roster.get(c,list[i].id);
            int participation=withdraw||i>=field.length?0:1;
            check(m!=null&&m.role==list[i].role&&m.name.equals(list[i].name)&&m.fights==participation&&
                m.together==participation&&m.wounds==(patients.contains(m.id)?1:0)&&
                m.status==(patients.contains(m.id)?Roster.WOUNDED:Roster.READY),"wrong patient "+list[i].id);
        }
        c.command("pause",0,0);
        for(int i=0;i<2000&&c.naval.sailing();i++)c.tick();
        check(!c.naval.sailing()&&c.here==30&&c.naval.moored()==30,"tow did not reach home");
        if(!withdraw){
            check(!c.naval.offer(c,sail(35,PASSAGE)).enabled(),"wreck allowed to sail");
            issue(c,CAREEN);
            check(c.naval.hp()==96&&c.naval.offer(c,sail(35,PASSAGE)).enabled(),"no return passage");
            reload(c);
        }
        System.out.printf("WRECK wings=%d order=%d t=%d saved=%d patients=%s active=%d%n",
            wings,order,d.now(),d.saved(),patients,c.count());
    }
    private static void eligibility()throws Exception{
        var c=start(1);
        for(int test=0;test<6;test++){
            var d=sink(c,2);
            var h=d.hull(CUTTER);
            int free=test==2?0:test==3?1:4;
            if(test==0)d.order(0,0,2);
            if(test==1)d.order(0,2,0);
            double[] x={h.x(),h.x()+1,h.x()+2,h.x()+70},z={h.z(),h.z(),h.z(),h.z()};
            if(test==5)Arrays.fill(x,Double.NaN);
            int[] r=d.lifelines(x,z,new int[]{free});
            check(r[3]==-1&&d.saved()==(test==4?2:test==3?1:0),"invalid rescue "+test);
        }
    }
    private static void gaps(){
        // Remove every possible casualty from each deck size and put the
        // survivors back through the client-side ordinal lookup.
        for(int n=1;n<=14;n++){
            long at=0;
            for(int i=0;i<n;i++)at=NavalGangway.embark(at);
            for(int j=0;j<n;j++){
                long next=NavalGangway.disembark(at,j);
                for(int i=0;i<n-1;i++)
                    check(NavalGangway.berth(next,i)==(i<j?i:i+1),"shifted surviving berth "+i+" after "+j);
                long refill=NavalGangway.embark(next);
                check(NavalGangway.berth(refill,n-1)==j,"ignored open berth");
                for(int i=n-1;i>=0;i--)refill=NavalGangway.disembark(refill,i);
                check(refill==0,"retained previous passengers");
            }
        }
    }
    public static void main(String[] args)throws Exception{
        try{codec=Class.forName("com.google.gson.Gson");gson=codec.getConstructor().newInstance();}
        catch(ClassNotFoundException ignored){}
        gaps();eligibility();
        aftermath(1,0,true);aftermath(0,0,false);
        for(int wings=1;wings<=2;wings++)for(int order=0;order<=2;order++)aftermath(wings,order,false);
        System.out.println("NAVAL_WRECK_CHECKS assertions="+checks+" saves="+saves);
    }
}
