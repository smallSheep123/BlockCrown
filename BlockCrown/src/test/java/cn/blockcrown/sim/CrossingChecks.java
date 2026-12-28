package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Dominion.lord;
import static cn.blockcrown.sim.FieldMission.*;
import static cn.blockcrown.sim.FrontEvents.*;

/** Independent W2-3 regression. Select the published council options and
 * advance the same map clock as a player. Never call result to start a fight. */
public final class CrossingChecks {
    private static final int PAGE=BASE+B3;
    private static int checks;
    private static void check(boolean ok,String reason){
        if(!ok)throw new AssertionError(reason);
        checks++;
    }
    private static void visit(Campaign c,int id){
        var s=c.sites.get(id);
        c.x=s.x;c.y=s.y;c.here=id;
    }
    private static void post(Campaign c,int hero,int id){
        var p=lord(c,hero);
        var s=c.sites.get(id);
        p.x=s.x;p.y=s.y;p.destination=-1;p.path.clear();
        p.readyAt=0;
    }
    private static Campaign world(int side,int rank,boolean meeting){
        Campaign c=Campaign.create(143748L);
        c.career.realm=side;c.career.rank=rank;c.gear.color=side;
        c.troops=new int[]{12,0,0,0};c.gold=3000;c.cargo[0]=50;
        c.war.nations[3].discord=40;c.speed=4;
        visit(c,23);
        if(meeting)post(c,7,23);
        c.fronts.week(c);
        check(c.fronts.active(B3),"W2-3 not offered");
        return c;
    }
    private static Stories.Option offer(Campaign c,int action){
        for(var o:Council.page(c,PAGE).options())if((o.packet()&31)==action)return o;
        throw new AssertionError("no option "+action);
    }
    private static void pick(Campaign c,int action){
        var o=offer(c,action);
        check(o.available(),"locked "+action+" "+o.blocked());
        c.command("council",PAGE,o.packet());
        int serial=c.mission.serial;
        c.command("council",PAGE,o.packet());
        check(serial==c.mission.serial&&Council.page(c,PAGE).options().length==0,"reused commitment");
    }
    private static void step(Campaign c){
        int then=c.time;
        for(int n=0;n<5&&c.time==then&&!c.paused;n++)c.tick();
        check(c.time>then,"stuck before contact "+c.message);
    }
    private static void await(Campaign c){
        for(int n=0;n<7*PER_DAY&&c.fronts.active(B3)&&!c.mission.active();n++)step(c);
    }
    private static void travel(){
        var c=world(3,5,false);
        var captain=lord(c,7);
        double x=captain.x,z=captain.y;
        int size=c.parties.size();
        pick(c,3);
        check(!c.mission.active()&&c.encounter==-1&&!c.paused&&c.waitUntil>c.time&&c.fronts.valid(c),"instant field");
        for(int i=0;i<24;i++){
            step(c);
            check(Math.hypot(captain.x-x,captain.y-z)<1.6,"teleport");
            x=captain.x;z=captain.y;
        }
        check(!c.mission.active()&&!captain.path.isEmpty()&&captain.destination==23,"no real march");
        await(c);
        check(c.mission.type==PINCER&&c.mission.valid(c)&&c.paused&&c.mission.escorts()==captain.count&&
            c.mission.watch()&&captain.x==c.x&&captain.y==c.y,"bad receipt");
        int old=captain.count,guards=c.sites.get(23).guards(),score=c.war.score(3,1),own=c.count();
        int loss=c.war.nations[3].loss,foeLoss=c.war.nations[1].loss;
        check(c.parties.size()==size+1&&c.parties.get(c.encounter).count==guards,"guard mirror");
        int[] watch=c.sites.get(23).watch.clone();
        int[] seen=new int[4];
        for(int i=0;i<guards;i++)seen[c.mission.role(c,i,0)]++;
        check(java.util.Arrays.equals(watch,seen),"guard composition");
        c.finishBattle(true,new int[]{1,0,0,0});
        check(c.count()==own&&c.battles==0&&c.mission.active(),"ordinary battle debited mission");
        c.mission.settle(c,SUCCESS,1,false,new int[]{1,0,0,0},0,2,watch);
        check(c.count()==own-1&&captain.count==old-2&&c.sites.get(23).guards()==0,"field casualties");
        check(c.war.nations[3].loss==loss+3&&c.war.nations[1].loss==foeLoss+guards,"national casualties");
        int points=score+10+Math.max(3,Math.min(12,guards/2));
        check(c.war.score(3,1)==points&&c.war.wins(c,3)==1&&c.battles==0,"joint war score");
        check(c.parties.size()==size&&c.encounter==-1&&c.fronts.valid(c)&&c.mission.valid(c),"orphan");
        c.mission.settle(c,SUCCESS,1,false,new int[4],0,2,watch);
        c.fronts.clash(c,3,1,7,-1);
        check(c.war.score(3,1)==points&&captain.count==old-2&&c.war.wins(c,3)==1,"double victory");
    }
    private static void limits(){
        Campaign c=world(3,1,true);
        check(!offer(c,2).available()&&!offer(c,3).available()&&!offer(c,4).available(),"new recruit commands");
        c.career.rank=3;
        check(offer(c,2).available()&&!offer(c,3).available(),"squad");
        c.career.rank=5;lord(c,7).count=20;
        c.troops[0]=5;
        check(!offer(c,3).available(),"understrength");
        c.troops[0]=6;
        int ticket=offer(c,3).packet();
        check(offer(c,3).available(),"30 percent");
        c.time=2*PER_DAY;
        c.command("council",PAGE,ticket);
        check(!offer(c,3).available()&&!c.mission.active(),"late arrival");
        check(c.fronts.crossing(c)&&!c.fronts.events[B3].called,"midnight roster pinned before payroll");
        c.time++;
        check(c.fronts.crossing(c)&&!c.mission.active()&&c.paused,"attendee no chance to choose");
        check(c.fronts.crossing(c)&&!c.fronts.active(B3)&&c.war.wins(c,3)==1&&c.war.score(3,1)==3,"late command bonus");
        c=world(3,5,false);
        c.war.burn(c,23,7);visit(c,19);
        check(Council.page(c,PAGE).place()==19,"alternate crossing");
        pick(c,1);
        c.war.burn(c,19,7);c.fronts.expire(c);
        check(!c.mission.active()&&!c.fronts.active(B3)&&c.paused&&c.war.score(3,1)==0,"closed crossing");
        c=world(3,5,false);pick(c,1);
        c.war.peace(c,3,1,28);
        step(c);
        check(!c.mission.active()&&!c.fronts.active(B3)&&c.war.wins(c,3)==0,"peace");
    }
    private static Campaign outnumbered(int side){
        Campaign c=world(side,3,true);
        post(c,2,23);
        lord(c,7).count=12;lord(c,2).count=24;
        c.war.nations[3].morale=c.war.nations[1].morale=60;
        return c;
    }
    private static void ferry(){
        for(int test=0;test<3;test++){
            Campaign c=outnumbered(3);
            if(test==1)c.tales.companion=1;
            var captain=lord(c,7);
            var foe=lord(c,2);
            int guards=c.sites.get(23).guards();
            int wear=c.war.nations[3].wear;
            int trust=c.audience.bonds[7].trust;
            pick(c,2);
            check(c.mission.type==FORD&&c.mission.seconds()==300&&c.mission.opponent(c)==foe&&
                    c.mission.role(c,0,0)==3&&!c.mission.watch(),"real opposing lord");
            c.mission.settle(c,test==2?FAILURE:SUCCESS,test==2?0:1,false,new int[4],0,2,new int[]{0,1,0,0});
            int saved=test==0?4:test==1?5:2;
            check(foe.count==23&&c.sites.get(23).guards()==guards&&c.war.nations[3].loss==12-saved,"wrong casualty source");
            check(c.war.losses(c,3)==1&&c.war.wins(c,1)==1&&c.war.nations[3].wear==wear+10,"independent bank battle");
            if(test!=2){
                check(captain.count==saved&&!c.compact.absent(c,7)&&c.audience.bonds[7].trust==trust+3,"rescued");
                c.domain.clashes(c);
                check(captain.count==saved&&foe.count==23&&c.war.wins(c,1)==1,"immediate second defeat");
                check(!c.fronts.parted(c,captain,lord(c,3)),"protected against third force");
            }else check(c.audience.bonds[7].trust==trust,"failed trust");
        }
        Campaign c=world(3,3,true);pick(c,2);
        c.mission.settle(c,SUCCESS,1,false,new int[4],0,1,c.sites.get(23).watch.clone());
        check(c.career.merit==5&&c.war.wins(c,3)==1,"defence win");
        c=outnumbered(1);
        int a=c.audience.bonds[2].trust,b=c.audience.bonds[3].trust;
        pick(c,4);
        check(!c.mission.active()&&c.fronts.grace&&!c.compact.absent(c,7)&&c.war.score(1,3)==3&&
            c.audience.bonds[2].trust==a+1&&c.audience.bonds[3].trust==b-1,"half score and favour");
    }
    private static void outcomes(){
        for(int result:new int[]{WITHDRAW,INJURY,FAILURE,SUCCESS}){
            Campaign c=world(3,1,true);
            pick(c,1);
            if(result==WITHDRAW)c.command("withdraw",c.mission.serial,LION);
            else c.mission.settle(c,result,result==SUCCESS?1:0,false,new int[4],0,2,new int[4]);
            check(c.career.merit==(result==WITHDRAW?0:result==INJURY?3:8),"survival merit "+result);
            check(c.mission.convalescent(c)==(result==INJURY)&&c.war.wins(c,3)+c.war.wins(c,1)==1,"outcome "+result);
        }
        Campaign c=world(3,5,false);
        lord(c,7).readyAt=c.time+2*PER_DAY;
        pick(c,19);
        await(c);
        check(!c.mission.active()&&c.fronts.events[B3].choice==3&&c.day()>=3&&c.war.score(3,1)>=13,"late army, timely player");
        c=world(3,5,false);pick(c,3);
        visit(c,22);c.command("wait",24,0);await(c);
        check(!c.mission.active()&&c.war.score(3,1)==3,"remote joint force");
    }
    private static void reload() throws ReflectiveOperationException{
        try{
            Class<?> clazz=Class.forName("com.google.gson.Gson");
            var gson=clazz.getConstructor().newInstance();
            var write=clazz.getMethod("toJson",Object.class);
            var read=clazz.getMethod("fromJson",String.class,Class.class);
            Campaign c=world(3,5,false);pick(c,1);step(c);
            c=(Campaign)read.invoke(gson,write.invoke(gson,c),Campaign.class);
            check(c.fronts.valid(c)&&!c.mission.active()&&c.waitUntil>0,"order save");await(c);
            c=(Campaign)read.invoke(gson,write.invoke(gson,c),Campaign.class);
            check(c.fronts.valid(c)&&c.mission.valid(c)&&c.mission.escorts()==lord(c,7).count,"contact save");
            c.mission.settle(c,SUCCESS,1,false,new int[4],0,2,c.sites.get(23).watch.clone());
            check(c.career.merit==8&&c.war.wins(c,3)==1,"reload victory");
            c=world(3,5,true);pick(c,1);c.mission.contact=null;
            int men=lord(c,7).count;
            check(c.mission.valid(c)&&c.mission.escorts()==0,"legacy receipt");
            c.command("withdraw",c.mission.serial,LION);
            check(c.mission.valid(c)&&!c.fronts.active(B3)&&men==lord(c,7).count,"legacy fallback");
        }catch(ClassNotFoundException absent){System.out.println("Crossing saves skipped (Gson unavailable)");}
    }
    private static void rehearsal(){
        var c=Campaign.create(143748L);
        c.time=105;c.career.realm=0;c.career.rank=3;c.gear.color=0;
        c.troops=new int[]{8,0,0,0};c.roll.enlisted(c,0);
        visit(c,9);c.fronts.besieged(c,9,0);
        var o=Council.page(c,101).options()[2];
        c.command("council",101,o.packet());
        check(c.mission.type==TIMBER,"yard");
        c.mission.settle(c,SUCCESS,3,false,new int[]{1,0,0,0},2);
        visit(c,15);c.fronts.besieged(c,15,1);
        c.command("council",105,Council.page(c,105).options()[0].packet());
        check(c.mission.type==BELL,"bell");
        c.mission.settle(c,WITHDRAW,0,false,new int[4],0);
        c.time=7*PER_DAY+60;c.speed=4;c.career.realm=c.gear.color=3;c.career.rank=5;
        c.war.nations[3].discord=40;visit(c,23);
        var captain=lord(c,7);captain.readyAt=c.time+8;
        int men=captain.count,guard=c.sites.get(23).guards(),time=c.time;
        c.fronts.week(c);pick(c,3);await(c);
        check(c.mission.type==PINCER&&c.mission.watch()&&c.mission.escorts()==men&&c.mission.forecast(c)==guard&&
            c.time-time<PER_DAY,"joint smoke deployment");
        c.mission.settle(c,SUCCESS,1,false,new int[4],0,1,c.sites.get(23).watch.clone());
        check(captain.count==men-1&&c.war.wins(c,3)==1&&c.war.score(3,1)==13&&
            c.career.merit==10&&c.count()==7&&c.roll.status(1)==1,"joint smoke result");
    }
    public static void main(String[] args) throws ReflectiveOperationException{
        travel();limits();ferry();outcomes();reload();rehearsal();
        System.out.println("Crossing checks passed "+checks);
    }
}
