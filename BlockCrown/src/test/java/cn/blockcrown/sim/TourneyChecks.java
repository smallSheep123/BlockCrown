package cn.blockcrown.sim;

import static cn.blockcrown.sim.Tourney.*;

/** The server issues one disposable receipt per real bout. No artificial
 * encounter, army loss or off-map campaign time is needed. */
public final class TourneyChecks {
    private static int checks;
    private static Tourney reload(Tourney original){
        try{
            var type=Class.forName("com.google.gson.Gson");
            Object codec=type.getConstructor().newInstance();
            String text=(String)type.getMethod("toJson",Object.class).invoke(codec,original);
            return (Tourney)type.getMethod("fromJson",String.class,Class.class).invoke(codec,text,Tourney.class);
        }catch(ClassNotFoundException missing){return null;}
        catch(ReflectiveOperationException broken){throw new AssertionError(broken);}
    }
    private static void ok(boolean value,String why){if(!value)throw new AssertionError(why);checks++;}
    private static Campaign host(){
        Campaign c=Campaign.create(143748L);
        var home=Realm.PLACES[1];
        c.setFoot(home.bx(),home.bz(),false);
        c.renown=2;c.gold=200;
        ok(c.here==1,"real gate arrival");
        return c;
    }
    private static void press(Campaign c,Tourney t,int action){
        t.command(c,action,t.packet(c,action==LEAVE?t.host():c.here));
    }
    private static void trophy(){
        Campaign c=host();
        var t=new Tourney();
        ok(!t.open(c,0)&&t.open(c,1)&&!t.open(c,100),"schedule");
        c.renown=0;press(c,t,JOIN);ok(t.host()<0&&c.gold==200,"novice registration");
        c.renown=2;c.gold=11;press(c,t,JOIN);ok(t.host()<0&&c.gold==11,"unpaid");
        ok(c.message.equals("报名还差 1 银"),"price shortfall");
        c.gold=200;int token=t.packet(c,1);press(c,t,JOIN);
        ok(c.message.endsWith("交报名费 "+FEE+" 银"),"fee receipt");
        t.command(c,JOIN,token);
        ok(t.host()==1&&c.gold==200-FEE&&t.valid(c),"registration repeated");
        ok(!t.mayEnter(c,ENTER,token),"stale sign-up");
        int cash=c.gold;
        for(int round=0;round<=2;round++){
            ok(t.round()==round,"correct bracket");
            press(c,t,LARGE);
            ok(c.message.equals("本轮押自己 30 银，获胜可领回 60 银"),"gross wager receipt");
            press(c,t,SMALL);press(c,t,LARGE);
            ok(t.bet()==30&&c.gold==cash-30,"only one bet");
            var saved=reload(t);
            if(saved!=null)t=saved;
            ok(t.valid(c)&&t.bet()==30&&t.round()==round,"saved wager");
            int key=t.packet(c,1);
            var bout=t.begin(c,ENTER,key);
            ok(bout.mounted()==(round==1)&&!bout.watching(),"discipline");
            ok(!t.mayEnter(c,ENTER,key)&&!t.settle(c,new Tourney.Bout(1,1,0,round,30,false),true,false,""),"forged entry");
            var reload=reload(t);
            if(reload!=null)ok(reload.valid(c)&&!reload.settle(c,bout,true,false,"")&&!reload.blocked(c,JOIN).isEmpty(),"disconnected receipt");
            ok(t.settle(c,bout,true,false,"")&&!t.settle(c,bout,true,false,""),"duplicate trophy");
            cash+=30+(round==2?PRIZE:0);
            ok(c.gold==cash&&t.bet()==0&&t.valid(c),"paid once");
            int paid=60+(round==2?PRIZE:0);
            ok(c.message.endsWith("本轮到账 "+paid+" 银，含押金 30 银")&&
                t.result(c).endsWith("该轮到账 "+paid+" 银"),"receipt must include returned stake");
            ok(c.message.contains("夺冠，声望 +"+FAME+" 点")==(round==2),"premature fame receipt");
            ok(!t.mayEnter(c,ENTER,key),"next round must refresh");
        }
        ok(t.host()==-1&&t.championships()==1&&c.renown==2+FAME&&c.battles==0&&c.victories==0&&c.count()==3,"independent prize");
        press(c,t,JOIN);
        ok(t.host()==-1&&c.gold==cash,"no farming");
        c.time+=PERIOD*240;t.day(c);press(c,t,JOIN);
        ok(t.host()==1&&c.gold==cash-FEE,"next edition");
    }
    private static void interruptions(){
        for(int n=0;n<6;n++){
            Campaign c=host();var t=new Tourney();
            press(c,t,JOIN);press(c,t,SMALL);
            int cash=c.gold;
            switch(n){
                case 0->{c.time+=2*240;t.day(c);ok(t.host()==1,"last day active");c.time+=240;t.day(c);}
                case 1->{c.sites.get(1).faction=2;t.day(c);cash+=FEE+10;}
                case 2->{var b=t.begin(c,ENTER,t.packet(c,1));t.settle(c,b,false,false,"");}
                case 3->{var b=t.begin(c,ENTER,t.packet(c,1));t.settle(c,b,true,true,"");}
                case 4->{press(c,t,LEAVE);press(c,t,LEAVE);}
                case 5->{c.domain.siege=1;t.day(c);cash+=FEE+10;}
            }
            String due=switch(n){
                case 0->"大会闭幕，未到场判负";
                case 1,5->"大会停办，退回 "+(FEE+10)+" 银";
                case 2->"落败，损失本轮押金 10 银";
                case 3->"退场判负，损失本轮押金 10 银";
                default->"弃赛，报名费 "+FEE+" 银和本轮押金 10 银不退";
            };
            ok(c.message.endsWith(due),"incorrect interrupted receipt "+n+" "+c.message);
            t.day(c);press(c,t,JOIN);
            ok(c.gold==cash&&t.valid(c)&&t.host()<0&&c.renown==2,"forfeit/refund "+n);
        }
        Campaign c=host();var t=new Tourney();
        var lord=Dominion.lord(c,0);
        lord.x=c.x;lord.y=c.y;
        ok(t.noble(c,1)==0&&t.rival(c,1,2).equals(Dominion.LORDS[0]),"local lord");
        lord.inactiveUntil=c.time+240;
        ok(t.noble(c,1)!=0,"absent lord");
        c.career.realm=2;c.domain.war(2,0,true);
        ok(!t.mayEnter(c,WATCH,t.packet(c,1)),"enemy seat");
        c.career.realm=-1;
        press(c,t,JOIN);press(c,t,LARGE);
        var watch=t.begin(c,WATCH,t.packet(c,1));
        ok(t.settle(c,watch,true,false,"")&&t.host()==1&&t.bet()==30&&t.round()==0&&c.gold==200-FEE-30,"watching is not a win");
    }
    private static void grounds(){
        int seats=0;
        for(long seed:new long[]{143748L,42L,1L,2026L}){
            var m=Terrain.atlas(seed);
            for(int id=0;id<Realm.PLACES.length;id++)if(town(id)){
                var home=Realm.PLACES[id];
                var p=TourneyGround.choose(m,id);
                int cx=p.bx(0,TourneyGround.MID),cz=p.bz(0,TourneyGround.MID);
                int dist=Math.max(Math.abs(cx-home.bx()),Math.abs(cz-home.bz()));
                ok(dist>=80&&dist<=95,"local seat "+id+"/"+seed+" "+dist);
                for(int lane=-8;lane<=8;lane++)for(int f=-17;f<=17;f++){
                    int x=p.bx(lane,f+TourneyGround.MID),z=p.bz(lane,f+TourneyGround.MID);
                    var col=m.column(x,z);
                    ok(!col.flooded()&&!col.span()&&Math.max(Math.abs(x-home.bx()),Math.abs(z-home.bz()))>=72,"no walls or water");
                }
                seats++;
            }
        }
        System.out.println("TOURNEY_GROUNDS sites="+seats);
    }
    private static void authority(){
        Campaign c=host();Tourney book=c.tourney;
        int posted=book.packet(c,1);
        c.command("tourney",JOIN,posted);c.command("tourney",JOIN,posted);
        ok(book.host()==1&&c.gold==200-FEE,"real dispatch double join");
        int fee=book.packet(c,1);
        c.command("tourney",SMALL,fee);c.command("tourney",LARGE,fee);
        ok(book.bet()==10&&c.gold==200-FEE-10,"posted ticket per round");
        c.command("tourney",ENTER,fee);
        ok(book.mayEnter(c,ENTER,fee)&&book.bet()==10,"field entry needs real server");
        c.time=3*Campaign.PER_DAY-1;
        c.command("wait",1,0);
        for(int i=0;i<20&&c.day()==3;i++)c.tick();
        ok(c.day()==4&&book.host()<0&&book.bet()==0&&book.valid(c),"daily campaign callback");
        ok(!book.mayEnter(c,ENTER,fee)&&!book.mayEnter(c,WATCH,fee),"past edition ticket");
        int hosts=0;
        for(int id=0;id<c.sites.size();id++)if(town(id)){
            int open=0;
            for(int d=0;d<PERIOD;d++){
                c.time=(PERIOD+d)*Campaign.PER_DAY;
                if(book.open(c,id))open++;
            }
            ok(open==DAYS,"three open days per full cycle at "+id);hosts++;
        }
        ok(hosts==16,"complete town schedule");
    }
    public static void main(String[] args){
        trophy();interruptions();grounds();authority();
        System.out.println("TOURNEY_OK checks="+checks);
    }
}
