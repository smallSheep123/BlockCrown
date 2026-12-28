package cn.blockcrown.sim;

import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.FieldMission.*;

/** Interaction of harbour gates with actual stock, relief and work in progress.
 * Place a real rival at the walls to let the normal clock start a siege. */
public final class NavalPermitChecks {
    private NavalPermitChecks(){}
    private static int checks,saves;
    private static Object gson;
    private static Class<?> type;
    private static void check(boolean ok,String why){
        checks++;if(!ok)throw new AssertionError(why);
    }
    private static Campaign save(Campaign c)throws Exception {
        check(c.naval.valid(c)&&c.mission.valid(c),"invalid ledger "+c.message);
        if(gson==null)return c;
        String raw=(String)type.getMethod("toJson",Object.class).invoke(gson,c);
        var d=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,raw,Campaign.class);
        check(d.naval.valid(d)&&d.mission.valid(d)&&c.gold==d.gold&&c.naval.hold()==d.naval.hold()&&
            c.naval.escrow()==d.naval.escrow()&&c.time==d.time&&c.random==d.random&&
            c.naval.traffic.bonded(30,0)==d.naval.traffic.bonded(30,0),"reloaded a different book");
        saves++;return d;
    }
    private static void foot(Campaign c,int id){
        var p=Realm.PLACES[id];c.setFoot(p.bx(),p.bz(),true);
    }
    private static Offer act(Campaign c,int code){
        var q=c.naval.offer(c,code);
        check(q.enabled(),"unavailable "+code+" "+q.block());
        c.command("naval",code,q.stamp());
        check(c.naval.valid(c)&&c.mission.valid(c),"invalid after "+code);
        return q;
    }
    private static Campaign boat(){
        var c=Campaign.create(143748);foot(c,30);act(c,BUY);return c;
    }
    private static void siege(Campaign c,int id){
        var s=c.sites.get(id);
        for(var p:c.parties)if(p.kind==Dominion.NOBLE&&p.count>0&&c.domain.hostile(s.faction,p.faction)){
            p.path.clear();p.destination=id;p.camp=-1;p.x=s.x;p.y=s.y;
            p.readyAt=c.time+3;p.intent=Strategy.ORDER;s.protectedUntil=0;return;
        }
        throw new AssertionError("expected a hostile field army");
    }
    private static void coast(Campaign c){
        if(c.paused)c.command("pause",0,0);
        int t=0;
        while(c.naval.sailing()&&!c.paused&&c.encounter<0&&++t<1500){c.time++;c.naval.advance(c);}
        check(t<1500&&c.naval.valid(c)&&c.mission.valid(c),"failed to move");
    }
    private static void recall(int siegeAt)throws Exception {
        var c=boat();act(c,batch(STOW,0,2));foot(c,35);c.spendHours(1);
        if(siegeAt>=0)siege(c,siegeAt);
        int wallet=c.gold,hold=c.naval.hold(),time=c.time;
        int delay=c.naval.recallHours(c);
        var paid=act(c,FETCH);
        check(delay==8&&paid.cost()==17&&c.naval.hold()==hold&&c.naval.escrow()==0,"wrong fare or cargo");
        if(siegeAt<0)check(c.naval.moored()==35&&c.time-time==delay*Campaign.PER_HOUR&&c.gold==wallet-paid.cost()&&
            c.naval.offer(c,SELL).enabled(),"open recall");
        else check(c.domain.besieger(c,siegeAt)>=0&&c.naval.moored()==30&&c.time-time==Campaign.PER_HOUR&&c.gold==wallet&&
            !c.naval.offer(c,SELL).enabled()&&!c.naval.offer(c,FETCH).enabled(),"passed siege "+siegeAt+" "+c.message);
        c=save(c);
        int silver=c.gold,port=c.naval.moored(),t=c.time;
        c.command("naval",paid.code(),paid.stamp());
        check(c.gold==silver&&c.time==t&&c.naval.hold()==hold&&c.naval.moored()==port,"replayed recall");
    }
    private static void held(boolean hire)throws Exception {
        Campaign c=boat();
        if(hire)c.spendHours(26);
        int id=hire?charter(c.naval.traffic.best(c).vessel()):sail(35,CONVOY);
        int home=c.sites.get(30).stock[0],gold=c.gold,cash=c.sites.get(35).cash;
        var q=act(c,id);
        check(q.good()==0&&c.naval.destination()==35&&q.quantity()>=3,"wrong cargo");
        c.fronts.blockade=2;coast(c);
        check(c.here==30&&c.naval.moored()==30&&c.naval.deliveries()==0&&c.naval.escrow()==0&&
            c.sites.get(35).cash==cash&&c.gold==gold&&c.sites.get(30).stock[0]==home-q.quantity()&&
            c.naval.traffic.bonded(30,0)==q.quantity(),"unloaded through seal");
        c=save(c);
        c.time+=10-c.time%10;c.naval.watch(c);
        check(c.naval.traffic.bonded(30,0)==q.quantity()&&c.sites.get(30).stock[0]==home-q.quantity(),"early discharge");
        var port=c.sites.get(30);int full=port.space(0)+port.stock[0];
        port.stock[0]=full;
        // Do not let a fresh trader buy this same batch on the very tick
        // when the clerk clears the last outstanding return.
        for(int far:ports())if(far!=30){
            var other=c.sites.get(far);other.stock[0]+=other.space(0);
        }
        c.fronts.blockade=0;
        c.time+=10;c.naval.watch(c);
        check(port.stock[0]==full&&c.naval.traffic.bonded(30,0)==q.quantity(),"overflow on opening");
        port.stock[0]-=2;
        c.time+=10;c.naval.watch(c);c.naval.watch(c);
        check(port.stock[0]==full&&c.naval.traffic.bonded(30,0)==q.quantity()-2,"duplicate partial discharge");
        c=save(c);port=c.sites.get(30);port.stock[0]-=q.quantity()-2;
        c.time+=10;c.naval.watch(c);
        check(c.naval.traffic.bonded(30,0)==0&&port.stock[0]==full,"lost pending cargo hire="+hire+" stock="+port.stock[0]+" held="+c.naval.traffic.bonded(30,0));
        save(c);
    }
    private static Campaign damaged(){
        var c=boat();c.command("buy",2,2);c.spendHours(1);
        act(c,sail(35,CONVOY));coast(c);
        check(c.mission.type==NAVAL,"no fight");
        c.mission.settle(c,SUCCESS,62,false,new int[4],0,15,new int[4]);
        check(c.paused&&c.naval.offer(c,SHORE_UP).enabled()&&c.naval.hp()==62,"no work");
        return c;
    }
    private static void notDeliverable(int closed)throws Exception {
        Campaign c=damaged();
        var bid=c.naval.offer(c,SHORE_UP);
        int time=c.time,wood=c.cargo[2];
        if(closed==0)c.sites.get(35).lord=Dominion.HOLDER;
        else if(closed==1)c.fronts.blockade=1;
        else siege(c,30);
        c.command("naval",SHORE_UP,bid.stamp());
        check(c.time-time==(closed==2?Campaign.PER_HOUR:0)&&!c.naval.offer(c,SHORE_UP).enabled()&&
            c.cargo[2]==wood&&c.naval.transport()==15&&c.naval.escrow()>0,"wasted plank "+closed);
        c=save(c);coast(c);
        check(c.here==30&&c.naval.deliveries()==0&&c.naval.escrow()==0,"paid an invalid contract");
        save(c);
    }
    private static void repairs(boolean blockade)throws Exception {
        var c=damaged();act(c,REVERSE);coast(c);
        int day=c.time;
        if(blockade)c.fronts.blockade=2;
        else siege(c,30);
        var fix=act(c,CAREEN);
        check(fix.cost()==0,"day's work charged as refit");
        if(blockade)check(c.time==day+Campaign.PER_DAY&&c.naval.hp()==c.naval.maxHull()&&
            !c.naval.offer(c,sail(35,PASSAGE)).enabled(),"navigation seal closed local slipway");
        else check(c.time-day==Campaign.PER_HOUR&&c.naval.hp()==62&&!c.naval.offer(c,REPAIR).enabled(),
            "unfinished repairs granted");
        save(c);
    }
    public static void main(String...args)throws Exception {
        try{type=Class.forName("com.google.gson.Gson");gson=type.getConstructor().newInstance();}
        catch(ClassNotFoundException missing){System.out.println("NAVAL_PERMIT_SAVE skipped: no Gson");}
        recall(-1);recall(30);recall(35);
        held(false);held(true);
        for(int i=0;i<3;i++)notDeliverable(i);
        repairs(true);repairs(false);
        System.out.println("NAVAL_PERMIT_CHECKS assertions="+checks+" saves="+saves);
    }
}
