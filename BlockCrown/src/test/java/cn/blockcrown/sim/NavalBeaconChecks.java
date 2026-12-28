package cn.blockcrown.sim;

import java.lang.reflect.Method;
import java.util.Arrays;
import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.Campaign.PER_HOUR;
import static cn.blockcrown.sim.FieldMission.*;

/** A real merchant, escrow and raider meet regardless of the captain's route. */
public final class NavalBeaconChecks {
    private NavalBeaconChecks(){}
    private static int checks,saves;
    private static Object gson;
    private static Method write,read;
    private static void check(boolean ok,String reason){
        checks++;
        if(!ok)throw new AssertionError(reason);
    }
    private static void codec() throws ReflectiveOperationException{
        try{
            var type=Class.forName("com.google.gson.Gson");gson=type.getConstructor().newInstance();
            write=type.getMethod("toJson",Object.class);
            read=type.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException e){System.out.println("NAVAL_BEACON_SAVE skipped: no Gson");}
    }
    private static Campaign save(Campaign c){
        if(gson==null)return c;
        try{
            var copy=(Campaign)read.invoke(gson,write.invoke(gson,c),Campaign.class);
            check(copy.naval.valid(copy)&&copy.mission.valid(copy)&&copy.roster.valid(copy),"invalid save "+c.time);
            check(write.invoke(gson,copy.naval).equals(write.invoke(gson,c.naval)),"voyage changed on load");
            check(c.time==copy.time&&c.x==copy.x&&c.y==copy.y&&c.random==copy.random,"load moved clock or RNG");
            saves++;return copy;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Campaign anchored(long seed,int port){
        var c=Campaign.create(seed);var p=Realm.PLACES[port];c.setFoot(p.bx(),p.bz(),true);
        check(c.here==port&&c.paused&&c.naval.valid(c),"anchor "+port);
        return c;
    }
    private static Offer order(Campaign c,int code){
        var q=c.naval.offer(c,code);
        check(q.enabled(),"refused "+code+" "+q.block());
        c.command("naval",code,q.stamp());
        check(c.naval.valid(c)&&c.mission.valid(c),"invalid order "+code);
        return q;
    }
    private static void dock(Campaign c){
        if(c.paused)c.command("pause",0,0);
        for(int i=0;i<4000&&c.naval.sailing()&&!c.mission.active();i++)c.tick();
        check(!c.mission.active()&&!c.naval.sailing()&&c.naval.valid(c)&&c.here>=0&&c.paused,"did not dock");
    }
    private static int ledger(Campaign c){
        int money=c.naval.traffic.inTransit()+c.gold;
        for(int port:ports())money+=c.sites.get(port).cash;
        for(var n:c.war.nations)money+=n.treasury;
        return money;
    }
    private static Campaign ready(){return ready(17);}
    private static Campaign ready(int hours){
        var c=anchored(143748,30);
        order(c,BUY);c.command("speed",4,0);c.command("wait",hours,0);
        for(int i=0;i<400&&!c.paused;i++)c.tick();
        check(c.time==60+hours*PER_HOUR&&c.paused&&c.count()==3&&c.naval.traffic.origin(0)==35,"departure window");
        return c;
    }
    private static Campaign meet(int speed){
        var c=ready();
        var q=c.naval.offer(c,sail(35,PASSAGE));
        int before=c.gold;
        c.command("naval",listen(35),q.stamp());
        check(!c.naval.sailing()&&c.gold==before,"ordinary ticket enabled listening");
        var signed=order(c,listen(35));
        check(q.cost()==signed.cost()&&c.gold==before-q.cost()&&c.naval.listening(),"extra cost");
        c.command("naval",listen(35),signed.stamp());
        check(c.naval.trips()==1&&c.gold==before-q.cost(),"replayed order");
        c.command("speed",speed,0);
        boolean heard=false;
        c=save(c);
        for(int i=0;i<180&&c.naval.sailing()&&!c.mission.active();i++){
            c.tick();
            check(c.naval.valid(c)&&c.naval.watching()<=PER_HOUR,"invalid approach "+c.time);
            if(!heard&&c.naval.watching()>0){heard=true;c=save(c);}
        }
        var n=c.naval;
        var s=n.traffic;
        check(heard&&c.time==249&&n.watching()==0&&n.reliefHours(c)==0&&n.reliefCell(c)<0&&
            c.mission.type==NAVAL&&c.mission.action==PASSAGE&&
            c.encounter>=0&&c.paused&&n.responding()&&!n.escort()&&n.protecting()&&n.contact()==4&&
            n.trader()==0&&n.merchantOrigin()==35&&n.hired()<0&&n.due()==0,"missed real distress "+speed+"/"+c.time);
        var merchant=s.at(c,0);
        check(merchant!=null&&merchant.loaded()&&merchant.from()==35&&merchant.to()==30&&merchant.goods()==0&&
            !s.guarded(0)&&NavalTraffic.distance(merchant,c.x,c.y)<=4.5&&
            NavalTraffic.distance(s.at(c,4),merchant.x(),merchant.y())<=1.85,"not within reach");
        check(s.hireValue(0)>0&&s.raids()==0&&s.alarm(c,0,4)&&!s.alarm(c,0,3)&&
            c.mission.forecast(c)==7&&c.mission.allowed(c)==3,"wrong crews");
        int money=c.gold;
        c.command("hail",c.mission.serial,1);
        c.command("withdraw",c.mission.serial+1,NAVAL);
        c.command("withdraw",c.mission.serial,ESCORT);
        check(!n.calls.available(c)&&n.responding()&&c.gold==money,"bought independent merchant");
        return save(c);
    }
    private static void compare() throws ReflectiveOperationException{
        var quiet=ready();
        order(quiet,sail(35,PASSAGE));
        quiet.command("speed",4,0);
        dock(quiet);
        check(quiet.here==35&&quiet.naval.traffic.raids()==1&&quiet.naval.salvage.taken(4)!=null&&
            quiet.naval.victories()==0&&quiet.naval.defeats()==0&&quiet.mission.serial==0,"interrupted safe voyage");
        var c=meet(4);var n=c.naval;
        int serial=c.mission.serial,all=ledger(c),troops=c.count(),hp=n.hp(),morale=c.morale;
        long random=c.random;
        int money=c.sites.get(30).cash,advance=n.traffic.hireValue(0);
        Object before=gson==null?null:write.invoke(gson,n.calls);
        c.command("withdraw",serial,NAVAL);
        if(before!=null)check(before.equals(write.invoke(gson,n.calls)),"bypass recorded a withdrawal");
        check(!c.paused&&!n.returning()&&!c.mission.active()&&c.encounter<0&&n.sailing()&&
            !n.listening()&&!n.protecting()&&n.valid(c)&&n.traffic.raids()==1&&
            n.traffic.origin(0)<0&&c.sites.get(30).cash==money+advance&&ledger(c)==all,"bypass settlement");
        c.command("withdraw",serial,NAVAL);
        check(c.random==random&&c.count()==troops&&n.hp()==hp&&morale==c.morale&&n.defeats()+n.victories()==0&&
            n.traffic.raids()==1&&n.traffic.hull(4)==105&&ledger(c)==all,"bypass accounted as battle");
        c=save(c);dock(c);
        check(c.here==35&&c.gold==quiet.gold&&c.time>=quiet.time&&c.time-quiet.time<=PER_HOUR&&
            c.naval.traffic.raids()==1&&quiet.naval.salvage.taken(4).equals(c.naval.salvage.taken(4)),"different raider cargo");
    }
    /** Same starting shot, actual trajectories. Shortening sail exposes
     * the tender. Full canvas lets a boarding party pull the enemy alongside. */
    private static void play(int speed,int sail){
        Campaign c=meet(speed);
        var n=c.naval;var s=n.traffic;int ticket=c.mission.serial;
        int cash=c.gold,ledger=ledger(c),bound=s.inTransit(),contract=s.hireValue(0);
        int buyer=c.sites.get(30).cash,origin=c.sites.get(35).cash;
        var d=new NavalDuel(c);
        check(d.merchant.hp()==NavalDuel.FREIGHT&&d.escorts()==0&&d.foe.hp()==105,"wrong ships");
        for(int i=0;i<1100&&!d.ended();i++)
            d.step(0,sail,d.canFire()||d.close(),d.phase()==NavalDuel.Phase.BOARD?0:c.mission.forecast(c));
        boolean sunk=sail<0,captured=sail>0;
        check(d.phase()==NavalDuel.Phase.WON&&d.boarded()==captured&&(d.merchant.hp()==0)==sunk,"duel "+sail);
        d.account(c,ticket);
        c.mission.settle(c,SUCCESS,d.own.hp(),d.boarded(),new int[4],0,d.merchant.hp(),new int[4]);
        int prize=captured?21:8;
        check(n.valid(c)&&n.hp()==d.own.hp()&&(n.tow()!=null)==captured&&n.victories()==1&&
            n.defeats()==0&&n.deliveries()==0&&n.due()==0&&c.gold==cash+prize&&ledger(c)==ledger+prize,
            "extra reward or tow "+sail);
        check(s.at(c,4)==null&&s.cleared()==1&&s.raids()==0&&s.sales()==0&&s.inTransit()==bound-(sunk?contract:0)&&
            c.sites.get(30).cash==buyer+(sunk?contract:0)&&c.sites.get(35).cash==origin&&
            (s.at(c,0)==null)==sunk&&(s.origin(0)==35)!=sunk,"trader not independent "+sail);
        c.command("withdraw",ticket,NAVAL);c.command("hail",ticket,2);
        c.mission.settle(c,SUCCESS,96,true,null,0);
        check(n.victories()==1&&c.gold==cash+prize&&ledger(c)==ledger+prize,"ticket replay");
        c=save(c);dock(c);c=save(c);
        check(c.here==35&&c.gold==cash+prize&&(c.naval.tow()!=null)==captured&&
            c.naval.trader()<0&&!c.naval.listening()&&c.naval.deliveries()==0,"end of run "+sail);
        if(captured)check(!c.naval.offer(c,listen(30)).enabled(),"signal while towing");
        for(int i=0;i<18&&c.naval.traffic.origin(0)>=0;i++)c.spendHours(1);
        check(c.naval.traffic.origin(0)<0&&c.gold==cash+prize&&c.naval.traffic.sales()>=(sunk?0:1),"later sale");
        System.out.println("BEACON_TACTIC sail="+sail+" hp="+d.own.hp()+" cargo="+d.merchant.hp()+
            " sales="+c.naval.traffic.sales()+" prize="+prize+" tow="+captured);
    }
    private static void flight(){
        var c=meet(2);var n=c.naval;
        int before=c.gold;
        c.mission.settle(c,WITHDRAW,60,false,new int[4],0,12,new int[]{1,0,0,0});
        check(n.defeats()==1&&n.returning()&&n.hp()==60&&n.traffic.crew(4)==6&&n.traffic.raids()==1&&
            n.salvage.taken(4)!=null&&!n.responding()&&n.valid(c)&&c.gold==before,"engaged retreat");
        c=save(c);dock(c);
        check(c.here==30&&c.gold==before&&c.naval.defeats()==1&&c.naval.traffic.raids()==1,"retreat return");
        c=ready();order(c,listen(35));c.command("speed",1,0);
        for(int i=0;i<180&&c.naval.watching()==0&&!c.mission.active();i++)c.tick();
        check(c.naval.watching()>0,"not on watch");order(c,REVERSE);
        check(c.naval.returning()&&c.naval.watching()==0&&!c.naval.listening(),"watch survived reverse");
        dock(c);check(c.here==30&&c.mission.serial==0,"encounter while returning");
        c=ready();Arrays.fill(c.troops,0);
        check(!c.naval.offer(c,listen(35)).enabled()&&c.naval.offer(c,sail(35,PASSAGE)).enabled(),"unmanned");
    }
    /** The next hour's departure sees the same attack from farther away.
     * Both parties can reach the same deep-water square. Only an actual
     * sortie owes return travel; neither branch changes the main track. */
    private static void detour(){
        for(int outcome:new int[]{0,1,2}){
            var c=ready(18);
            order(c,listen(35));
            for(int i=0;i<160&&!c.mission.active();i++)c.tick();
            var n=c.naval;
            int cell=n.reliefCell(c),hours=n.reliefHours(c),t=c.time,ticket=c.mission.serial;
            check(t==249&&n.trader()==0&&n.contact()==4&&n.responding()&&cell>=0&&hours==2,"distance and cost");
            int x=cell%Terrain.W,z=cell/Terrain.W;
            var water=Terrain.atlas(c.seed);
            var cargo=n.traffic.at(c,n.trader());var enemy=n.traffic.at(c,n.contact());
            check(NavalChart.clear(water,x,z)&&NavalChart.openWater(water,c.x,c.y,x,z)&&
                NavalChart.openWater(water,cargo.x(),cargo.y(),x,z)&&NavalChart.openWater(water,enemy.x(),enemy.y(),x,z),
                "crossed land in relief");
            check(!NavalChart.openWater(water,c.x,c.y,c.sites.get(30).x,c.sites.get(30).y),"cuts through port");
            int purse=c.gold;double px=c.x,py=c.y;
            c=save(c);n=c.naval;
            check(n.reliefCell(c)==cell&&n.reliefHours(c)==hours&&n.diversion(c,x-c.x,z-c.y)==hours,"moved rendezvous");
            if(outcome==0)c.command("withdraw",ticket,NAVAL);
            else{
                var d=new NavalDuel(c);
                for(int i=0;i<(outcome==1?30:600)&&!d.ended();i++){
                    d.step(0,0,d.canFire(),c.mission.forecast(c));
                    if(i%10==0)for(int j=0;j<d.size();j++){
                        var h=d.hull(j);
                        int u=Terrain.blockX(x)+(int)Math.round(h.x()),v=Terrain.blockZ(z)+(int)Math.round(h.z());
                        check(water.column(u,v).flooded(),"ship ran aground "+j+" at "+i);
                    }
                }
                check(outcome==1?!d.ended():d.phase()==NavalDuel.Phase.WON&&d.merchant.hp()>0,"detour duel");
                d.account(c,ticket);
                c.mission.settle(c,outcome==1?WITHDRAW:SUCCESS,d.own.hp(),false,new int[4],0,d.merchant.hp(),new int[4]);
            }
            check(n.outcome(c).equals(n.receipt())&&!n.outcome(c).isBlank(),"hidden result");
            c.command("withdraw",ticket,NAVAL);
            check(c.time==t+(outcome==0?0:hours*PER_HOUR)&&px==c.x&&py==c.y&&n.traffic.raids()==(outcome==2?0:1)&&
                n.returning()==(outcome==1)&&n.defeats()==(outcome==1?1:0)&&n.victories()==(outcome==2?1:0)&&
                n.reliefHours(c)==0&&n.reliefCell(c)==-1&&!n.responding()&&!n.listening()&&n.valid(c),
                "time or position after "+outcome);
            c=save(c);dock(c);
            check(c.here==(outcome==1?30:35)&&c.gold==purse+(outcome==2?8:0)&&c.naval.deliveries()==0,"paid twice");
            if(outcome==2)check(c.naval.traffic.origin(0)<0&&c.naval.traffic.sales()==2,"merchant did not sell");
        }
    }
    private static void migration() throws ReflectiveOperationException{
        if(gson==null)return;
        var c=ready();order(c,sail(35,PASSAGE));
        String raw=(String)write.invoke(gson,c.naval);
        String old=raw.replace("\"beacon\":0,\"lookout\":0,","");
        check(!raw.equals(old),"missing test fields");
        c.naval=(Naval)read.invoke(gson,old,Naval.class);
        check(c.naval.valid(c)&&!c.naval.listening()&&!c.naval.responding(),"legacy default");
        dock(c);check(c.here==35&&c.mission.serial==0,"legacy interruption");
        c=meet(4);
        raw=(String)write.invoke(gson,c.naval);
        for(String pair:new String[]{"\"beacon\":1","\"beacon\":3","\"beacon\":8","\"beacon\":-1",
            "\"beacon\":2,\"lookout\":11"}){
            c.naval=(Naval)read.invoke(gson,raw.replace("\"beacon\":2,\"lookout\":0",pair),Naval.class);
            check(!c.naval.valid(c),"forged call "+pair);
        }
    }
    public static void main(String[] args) throws ReflectiveOperationException{
        codec();compare();play(1,-1);play(2,0);play(4,1);flight();detour();migration();
        System.out.println("NAVAL_BEACON_CHECKS_OK assertions="+checks+" saves="+saves);
    }
}
