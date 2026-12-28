package cn.blockcrown.sim;

import static cn.blockcrown.sim.FieldMission.*;
import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.Campaign.PER_DAY;

/** Strategic encounter -> paid passage or actual operation -> first landfall.
 * No game classes. Scenario fixtures supply only the stated prior service,
 * funding and crew casualties. All orders go through Campaign.command. */
public final class NavalCallChecks {
    private static int checks,saves;
    private static Object gson;
    private static void check(boolean ok,String note){if(!ok)throw new AssertionError(note);checks++;}
    private static String write(Object o)throws Exception{
        return (String)gson.getClass().getMethod("toJson",Object.class).invoke(gson,o);
    }
    private static Campaign read(String json)throws Exception{
        return (Campaign)gson.getClass().getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
    }
    private static Campaign round(Campaign c)throws Exception{
        check(c.mission.valid(c)&&c.naval.valid(c)&&c.roster.valid(c)&&c.company.parole.valid(c),"invalid manifest");
        if(gson==null)return c;
        var d=read(write(c));
        check(d.mission.valid(d)&&d.naval.valid(d)&&d.roster.valid(d)&&d.company.parole.valid(d),"bad reload");
        check(d.gold==c.gold&&d.encounter==c.encounter&&c.random==d.random&&c.time==d.time&&
            write(c.naval).equals(write(d.naval))&&write(c.relations.oar).equals(write(d.relations.oar)),"changed state");
        saves++;return d;
    }
    private static Campaign boat(){
        var c=Campaign.create(143748L);var a=Realm.PLACES[30];c.setFoot(a.bx(),a.bz(),true);
        c.command("speed",4,0);order(c,BUY);return c;
    }
    private static Offer order(Campaign c,int code){
        var q=c.naval.offer(c,code);check(q.enabled(),"order "+code+" "+q.block());
        c.command("naval",q.code(),q.stamp());check(c.naval.valid(c),"bad departure");
        return q;
    }
    private static void voyage(Campaign c,boolean contact){
        if(c.paused&&c.naval.sailing()&&!c.mission.active())c.command("pause",0,0);
        for(int i=0;i<3000&&c.naval.sailing()&&!c.paused;i++)c.tick();
        check(c.mission.active()==contact&&c.naval.sailing()==contact&&c.paused&&
            c.naval.valid(c)&&c.mission.valid(c),"route "+c.time+" "+c.message);
    }
    private static int sign(Campaign c){
        var q=order(c,sail(c.here==30?35:30,CONVOY));
        check(c.naval.escort()&&c.naval.calls.speech(c).startsWith("船主："),"no owner");
        voyage(c,true);
        check(c.mission.type==NAVAL&&c.naval.contact()<0&&c.naval.calls.available(c),"ordinary escort");
        return q.income();
    }
    private static void friends(Campaign c,int first){
        c.tales.companion=first;c.tales.riders=0;
        for(int i=first;i<first+4;i++){
            if(i!=first)c.tales.riders|=1<<i;
            var link=c.tales.links[i];link.phase=Tales.FRIEND;link.trust=3;
        }
    }
    private static Stories.Progress prior(Campaign c,int k)throws Exception{
        var f=Stories.class.getDeclaredField("ledger");f.setAccessible(true);
        var chapters=(Stories.Progress[])f.get(c.stories);
        if(chapters[k]==null)chapters[k]=new Stories.Progress();
        var row=chapters[k];row.completed=1;row.pick[0]=1;row.date[0]=c.day();
        return row;
    }
    private static void payment()throws Exception{
        var c=boat();int cash=c.gold,size=c.parties.size();
        int fee=sign(c),ticket=c.mission.serial;
        var calls=c.naval.calls;
        check(calls.price(c)==24&&calls.nerve(c)==0&&!calls.canName(c),"wrong terms");
        var quote=calls.terms(c);
        check(quote.price()==24&&quote.remaining()==cash-24&&quote.onDelivery()==fee&&
            quote.afterFee()==fee-24&&quote.standing().total()==0&&quote.unclaimed()==null,"misquoted fare");
        long rng=c.random;
        for(int[] p:new int[][]{{ticket-1,1},{ticket,3},{ticket,4},{ticket,-1},{ticket,99}})
            c.command("hail",p[0],p[1]);
        c.gold=23;check(calls.terms(c).remaining()==-1,"spent unearned reward");
        c.command("hail",ticket,1);
        check(calls.available(c)&&c.gold==23&&c.random==rng&&c.paused&&calls.passed()==0,"invalid order accepted");
        c.gold=cash;c=round(c);
        c.command("hail",ticket,1);
        check(c.gold==cash-24&&c.random==rng&&!c.mission.active()&&c.encounter<0&&!c.paused&&
            c.parties.size()==size&&c.naval.due()==fee&&c.naval.deliveries()==0&&c.naval.calls.passed()==1&&
            c.naval.receipt().equals("海寇放行，付过路费 24 银，继续航程")&&
            c.naval.calls.speech(c).endsWith(NavalText.line("海寇","收钱")),"passage paid or processed twice");
        c=round(c);c.command("hail",ticket,1);c.command("withdraw",ticket,NAVAL);
        voyage(c,false);c=round(c);
        check(c.here==35&&c.gold==cash-24+fee&&c.naval.victories()==0&&c.naval.defeats()==0&&c.sales==0&&
            c.naval.deliveries()==1&&c.company.prisoners==0&&c.naval.calls.speech(c).endsWith(NavalText.line("船主","全酬交货"))&&
            c.roster.people(c).stream().allMatch(m->m.fights==0),"safe delivery");
        cash=c.gold;
        order(c,sail(30,CONVOY));
        check(c.naval.calls.speech(c).endsWith(NavalText.line("船主","签单二")),"second owner");
        voyage(c,true);
        c.command("hail",ticket,1);
        check(c.mission.active()&&c.gold==cash,"old replay");
        ticket=c.mission.serial;c.command("hail",ticket,2);c=round(c);
        check(c.naval.calls.refused(c)&&!c.naval.calls.available(c)&&c.paused&&c.mission.active(),"challenge lost");
        c.command("hail",ticket,1);
        check(c.gold==cash&&c.mission.active(),"second call allowed");
        c.command("withdraw",ticket,NAVAL);c=round(c);
        check(c.naval.receipt().equals("没有交战，已掉头，返航无酬。旗舰耐久 96/96。空格返港"),"escort withdrawal report");
        voyage(c,false);
        check(c.here==35&&c.gold==cash&&c.naval.defeats()==0&&c.naval.victories()==0&&c.naval.deliveries()==1&&
            c.naval.calls.speech(c).endsWith(NavalText.line("船主","中途返港")),"withdrawal");
    }
    private static void terms()throws Exception{
        var c=boat();friends(c,0);
        sign(c);int cost=c.naval.calls.price(c),coin=c.gold;
        check(cost==19&&c.naval.calls.terms(c).remaining()==coin-19,"Lao Wen discount");
        c.command("hail",c.mission.serial,1);
        check(c.gold==coin-cost&&c.tales.links[1].trust==3&&c.honour.value(c,Honour.VALOUR)==0,"false victory credit");
        voyage(c,false);
        c=boat();c.gold=700;order(c,NavalFleet.BOW);order(c,NavalFleet.BUILD);order(c,NavalFleet.BUILD);
        var a=c.naval.calls;
        check(a.nerve(c)==2&&c.naval.fleet.count()==2,"unmanned cutter");
        check(a.terms(c).standing().equals(new NavalCalls.Standing(0,0,1,1)),"empty crew contributes");
        order(c,NavalFleet.ROSTER);check(a.nerve(c)==1,"distant cutter");
        order(c,NavalFleet.ROSTER);
        c.honour.mark(c,Honour.VALOUR,8,"护航获胜");
        check(a.terms(c).standing().equals(new NavalCalls.Standing(0,1,1,1)),"valour quote");
        c.command("hire",2,0);sign(c);coin=c.gold;
        check(a.terms(c).standing().equals(new NavalCalls.Standing(0,1,2,1))&&a.nerve(c)==4&&a.need(c)==4,
            "escort requires second manned cutter");
        c.command("hail",c.mission.serial,2);
        check(!c.mission.active()&&a.passed()==1&&c.gold==coin&&c.naval.victories()==0&&c.naval.battles()==0&&
            c.professions.points(Professions.PARLEY)==0&&c.professions.points(Professions.TRADE)==0&&
            a.speech(c).endsWith(NavalText.line("海寇","退走")),"challenge");
        voyage(c,false);round(c);
        check(c.naval.deliveries()==1&&c.naval.battles()==0&&c.professions.points(Professions.TRADE)==0&&
            c.professions.remainder()==0,"escort income or forced passage counted as trade or combat");
    }
    private static Campaign prepared(){
        var c=boat();c.gold=3000;c.cargo[0]=43;c.command("hire",2,0);
        c.honour.mark(c,Honour.VALOUR,8,"护航获胜");
        order(c,NavalFleet.BOW);order(c,NavalFleet.BUILD);order(c,NavalFleet.BUILD);
        check(c.naval.calls.nerve(c)==4&&c.count()==5,"crew for two cutters");
        return c;
    }
    private static void delivery(Campaign c){
        if(c.naval.hold()>0)order(c,SELL);
        order(c,consignment(c.here==30?35:30,2,1));
        for(int i=0;i<3000&&c.naval.sailing()&&!c.mission.active();i++){
            if(c.paused)c.command("pause",0,0);c.tick();
        }
        check(c.paused&&c.mission.active()==c.naval.sailing()&&c.naval.valid(c),"stalled test route");
    }
    /** Legitimate orders at fixed departure times meet the same fast galley
     * four times without a scripted raid, an injected result or a patrol. */
    private static void repeatCrew()throws Exception{
        for(int decision=1;decision<=2;decision++){
            var c=boat();c.gold=3000;c.cargo[0]=18;
            c.command("hire",2,0);
            order(c,NavalFleet.BOW);order(c,NavalFleet.BUILD);order(c,NavalFleet.BUILD);
            int previous=decision==2?1:0;
            int[] delays={0,44,45,59};
            String[] opening={"开口快艇",previous==1?"再喊快艇":"再遇快艇","撤后快艇","再遇快艇"};
            for(int count=0;count<delays.length;count++){
                if(delays[count]>0)c.spendHours(delays[count]);
                delivery(c);c=round(c);
                int ticket=c.mission.serial;
                var calls=c.naval.calls;
                int prior=count==0?0:previous;
                check(c.naval.contact()==3&&calls.available(c)&&calls.previous(c)==prior&&calls.nerve(c)==3&&
                    calls.need(c)==3+prior&&calls.openingKey(c).equals(opening[count]),"same cutter #"+count+" "+c.time+" "+calls.openingKey(c));
                check(calls.challenge(c).contains("14 天内喊退过它")== (prior>0)&&!calls.challenge(c).contains("重弩船")&&
                    !calls.challenge(c).contains("正在护航"),"inactive surcharge");
                int coin=c.gold,fee=calls.price(c);
                if(count==1){
                    if(previous==1){
                        c.command("hail",ticket,2);
                        check(calls.refused(c)&&calls.openingKey(c).equals("识破"),"previous bluff");
                    }
                    c.command("withdraw",ticket,NAVAL);c=round(c);
                    check(c.gold==coin&&c.naval.calls.previous(c,3)==previous&&c.naval.calls.passed()==1&&
                        c.naval.receipt().equals("没有交战，已掉头。旗舰耐久 96/96。空格返港"),"retreat lost prior or awarded battle");
                    if(gson!=null)check(write(c.naval.calls).contains("\"dismissed\":[4,0]"),"missing retreat marker");
                }else{
                    int choice=count==0?decision:1;
                    c.command("hail",ticket,choice);
                    check(c.gold==coin-(choice==1?fee:0)&&!c.mission.active(),"wrong fee");
                    if(choice==2)check(c.naval.receipt().equals("海寇掉头离开，继续航程"),"called off a battle that never started");
                }
                voyage(c,false);
            }
            check(c.naval.battles()==0&&c.naval.calls.passed()==3,"credited a tactical win");
        }
        // A campaign may legitimately store type 4 before the first successful hail.
        var first=boat();delivery(first);first.command("withdraw",first.mission.serial,NAVAL);
        first=round(first);check(first.naval.calls.passed()==0&&first.naval.valid(first),"retreat counted as passage");
        voyage(first,false);delivery(first);
        check(first.naval.contact()==3&&first.naval.calls.openingKey(first).equals("撤后快艇"),"no paid history");
        var c=prepared();
        for(int i=0;i<3;i++){
            if(c.naval.issued(c,c.here))c.spendHours(24);
            sign(c);
            var calls=c.naval.calls;
            check(calls.openingKey(c).equals(c.naval.heavyRaider(c)?"开口无名重弩":"开口无名")&&
                calls.previous(c)==0&&calls.memory(c).contains("不记前账"),"unmarked recognition");
            c.command("hail",c.mission.serial,i==1?1:2);
            voyage(c,false);c=round(c);
        }
    }
    private static void pressure()throws Exception{
        var c=prepared();
        for(int n=0;n<2;n++){
            sign(c);
            check(c.naval.calls.previous(c)==0&&c.naval.calls.need(c)==4+n&&c.naval.heavyRaider(c)==(n==1),"escort and hull");
            result(c,SUCCESS,false,c.naval.hp(),68,0);voyage(c,false);
        }
        check(c.naval.calls.nerve(c)==6&&c.naval.victories()==2,"earned two victories");
        int repeat=0,last=0,unmarked=0;
        for(int leg=0;leg<28&&repeat<4;leg++){
            delivery(c);if(!c.mission.active())continue;
            c=round(c);var a=c.naval.calls;int id=c.naval.contact(),ticket=c.mission.serial;
            if(id==4){
                check(a.previous(c)==repeat&&a.need(c)==Math.min(6,4+repeat),"repeat count "+repeat);
                check(a.previous(c,3)==0&&a.opening(c).equals(NavalText.line("海寇",repeat==0?"开口重弩":"再喊重弩")),"other crew or greeting");
                if(repeat==2&&gson!=null)branches(c,last);
                last=c.time;repeat++;
            }else{
                check(id==-1&&a.previous(c)==0&&a.need(c)==(c.naval.heavyRaider(c)?4:3),"anonymous recognition");
                unmarked++;
            }
            int gold=c.gold,passes=a.passed();
            c.command("hail",ticket,2);c.command("hail",ticket,2);
            check(!c.mission.active()&&a.passed()==passes+1&&c.gold==gold&&
                a.speech(c).endsWith(NavalText.line("海寇",id==4&&repeat>1?"再退走":"退走")),"duplicate dismissal");
            check(a.previous(c,4)==repeat&&a.previous(c,3)==0,"transferred intimidation");
            voyage(c,false);
        }
        check(repeat==4&&unmarked>0,"did not meet heavy crew four times");
        c=prepared();order(c,sail(35,TRADE+2));voyage(c,true);
        check(c.naval.contact()==3&&c.naval.calls.need(c)==3,"fresh cutter");
        c.command("hail",c.mission.serial,2);
        check(c.naval.calls.previous(c,3)==1&&c.naval.calls.previous(c,4)==0,"cutter intimidated heavy");
        System.out.println("NAVAL_DAUNTS heavy=4,5,6,6 anonymous="+unmarked+" cutter=3");
    }
    private static void branches(Campaign source,int last)throws Exception{
        int ticket=source.mission.serial;
        var c=round(source);var a=c.naval.calls;
        c.time=last+14*PER_DAY-1;a.expire(c);
        check(a.need(c)==6&&a.previous(c)==2,"early expiry");
        c.time++;a.expire(c);
        check(a.need(c)==4&&a.previous(c)==0&&a.opening(c).equals(NavalText.line("海寇","开口重弩")),"expiry after 14 full days");
        c.command("hail",ticket,2);
        check(!c.mission.active()&&a.speech(c).endsWith(NavalText.line("海寇","退走"))&&a.previous(c,4)==1,"expired dismissal reused");
        c=round(source);c.command("withdraw",ticket,NAVAL);
        check(!c.mission.active()&&c.naval.calls.previous(c,4)==2,"pre-battle withdrawal cleared history");
        c=round(source);result(c,WITHDRAW,false,c.naval.hp(),0,0);
        check(c.naval.calls.previous(c,4)==0,"engagement did not reset hostile memory");
        c=round(source);result(c,SUCCESS,true,c.naval.hp(),0,0);
        check(c.naval.calls.previous(c,4)==0,"new crew inherited an old score");
        c=round(source);a=c.naval.calls;c.honour.mark(c,Honour.VALOUR,-10,"护航获胜");
        check(a.nerve(c)<a.need(c),"refusal fixture");
        c.command("hail",ticket,2);c=round(c);a=c.naval.calls;
        check(c.mission.active()&&a.refused(c)&&a.opening(c).equals(NavalText.line("海寇","识破"))&&a.previous(c)==2,"repeat refused");
        c=round(source);int remaining=c.gold-c.naval.calls.price(c);
        c.command("hail",ticket,1);c=round(c);
        check(c.naval.calls.previous(c,4)==2&&c.gold==remaining,"fare changed intimidation");
        voyage(c,false);delivery(c);
        check(c.naval.contact()==4&&c.naval.calls.need(c)==6&&
            c.naval.calls.opening(c).equals(NavalText.line("海寇","再遇重弩")),"ignored last payment");
        String json=write(source);
        String old=json.replaceFirst("\"daunts\":\\[[^]]*\\],\"dauntedAt\":\\[[^]]*\\],\"dismissed\":\\[[^]]*\\],","");
        var legacy=read(old);
        check(!json.equals(old)&&legacy.naval.valid(legacy)&&legacy.naval.calls.previous(legacy)==0&&
            legacy.naval.calls.need(legacy)==4&&legacy.gold==source.gold,"legacy score fabricated");
        for(String bad:new String[]{json.replace("\"daunts\":[0,2]","\"daunts\":[0,999]"),
            json.replace("\"dauntedAt\":[0,"+last+"]","\"dauntedAt\":[0,9999999]"),
            json.replace("\"dismissed\":[0,2]","\"dismissed\":[0,7]")}){
            var broken=read(bad);check(!broken.naval.valid(broken),"bad crew history");
        }
    }
    private static void markets()throws Exception{
        for(int task=0;task<3;task++){
            var c=boat();int code;
            if(task==2){
                c.spendHours(26);var q=c.naval.traffic.best(c);check(q!=null,"no charter");
                order(c,batch(PURCHASE,2,2));code=charter(q.vessel());
            }else if(task==1){
                order(c,batch(PURCHASE,2,2));code=sail(35,CARRY);
            }else code=sail(35,TRADE+2);
            var offer=order(c,code);voyage(c,true);
            int foe=c.naval.contact(),cost=c.naval.calls.price(c),coin=c.gold,hold=c.naval.hold();
            check(foe>=NavalTraffic.TRADERS&&c.naval.calls.available(c)&&cost>=20,"no visible attacker");
            var terms=c.naval.calls.terms(c);
            check(terms.remaining()==coin-cost&&terms.price()==cost&&
                terms.onDelivery()==(task==2?offer.income():0)&&terms.unclaimed()==c.naval.salvage.taken(foe),
                "price includes own trade or does not identify stolen shipment");
            c.command("hail",c.mission.serial,1);c=round(c);
            check(c.gold==coin-cost&&c.naval.traffic.cleared()==0&&c.naval.hold()==hold&&c.naval.deliveries()==0,"cargo moved early");
            voyage(c,false);c=round(c);
            check(c.naval.deliveries()==(task==2?1:0)&&c.naval.hold()==(task==0?0:hold)&&
                (task!=2||c.gold==coin-cost+offer.income()),"incorrect private/contract cargo");
            check(c.naval.traffic.remove(c,foe)==20&&c.naval.traffic.remove(c,foe)==0,"purse lost or doubled");
        }
    }
    private static void result(Campaign c,int outcome,boolean grapple,int hp,int tender,int lost){
        c.mission.settle(c,outcome,hp,grapple,new int[]{lost,0,0,0},0,tender,new int[4]);
        check(!c.mission.active()&&c.naval.valid(c)&&c.mission.valid(c),"operation not settled");
    }
    /** A real bolt from this ticket must reach the flagship. A fight result
     * alone is not evidence the opponent even loosed a shot at us. */
    private static void incoming(Campaign c){
        var duel=new NavalDuel(c);
        for(int t=0;t<600&&!duel.ended()&&!duel.hitFlagship();t++)duel.step(0,1,false,1);
        check(duel.targetedFlagship()&&duel.hitFlagship(),"no physical incoming volley");
        duel.account(c,c.mission.serial);
    }
    private static void award()throws Exception{
        var c=boat();friends(c,0);c.gold=2000;c.cargo[0]=28;
        sign(c);int time=c.time;int ticket=c.mission.serial;
        incoming(c);result(c,SUCCESS,true,86,57,0);
        check(c.company.prisoners==1&&c.company.parole.entries().get(0).source().equals("海寇")&&
            c.honour.value(c,Honour.VALOUR)==1&&c.tales.links[1].trust==4,"missions: no captives or credit");
        c.command("withdraw",ticket,NAVAL);
        check(c.naval.victories()==1&&c.naval.calls.greeting(c,1,-1)==null&&c.naval.calls.nerve(c)==1,"premature thanks");
        c=round(c);voyage(c,false);c=round(c);
        check(c.naval.calls.greeting(c,1,-1).words().equals(NavalText.line("旅伴","老温",0))&&
            c.naval.calls.greeting(c,-1,0).words().equals(NavalText.line("同袍","阿粟",0)),"wrong welcome");
        c=round(c);
        check(c.naval.calls.greeting(c,1,-1)==null&&c.naval.calls.greeting(c,-1,0)==null,"duplicate welcome");
        sign(c);incoming(c);result(c,SUCCESS,true,78,57,0);
        check(c.naval.victories()==2&&c.naval.calls.nerve(c)==2&&c.company.prisoners==2&&
            c.tales.links[1].trust==4&&c.honour.value(c,Honour.VALOUR)==1,"cooldown failed");
        check(c.chronicle.pages.stream().filter(p->p.title.equals("首次接舷")).count()==1&&
            c.chronicle.pages.stream().filter(p->p.title.equals("首次海战获胜")).count()==1,"duplicate history");
        voyage(c,false);
        check(c.naval.calls.greeting(c,1,-1).words().equals(NavalText.line("旅伴","老温",2)),"repeated first voyage");
        c.spendHours(72);c.stories.navalTrust(c);
        check(c.tales.links[0].trust==5&&c.time-time>=Stories.DAYS,"overlapping shared clock");
        sign(c);result(c,SUCCESS,false,70,66,0);
        check(c.tales.links[0].trust==5&&c.honour.value(c,Honour.VALOUR)==1&&c.company.prisoners==2&&
            c.naval.calls.nerve(c)==2,"sunk prize or repeated trust");
        voyage(c,false);c.spendHours(96);sign(c);result(c,SUCCESS,false,62,66,0);
        check(c.honour.value(c,Honour.VALOUR)==2&&c.tales.links[0].trust==6,"late escort credit");
        voyage(c,false);round(c);
        c=boat();friends(c,4);sign(c);result(c,SUCCESS,false,67,0,0);
        check(c.naval.calls.speech(c).endsWith(NavalText.line("船主","商船沉没"))&&c.naval.due()==0&&
            c.tales.links[6].trust==4&&c.honour.value(c,Honour.VALOUR)==0,"lost ship counted as rescue");
    }
    private static void greetings()throws Exception{
        String[] keys={"桑禾","老温","苔雁","布岑","赫娅","弥罗","泽娜","乌岱","阿粟","石满","小杵"};
        for(int seat=0;seat<keys.length;seat++)for(int col=0;col<(seat==1||seat>=8?3:2);col++)
            check(NavalText.ashore(seat,col).equals(NavalText.line(seat<8?"旅伴":"同袍",keys[seat],col)),"shore key "+seat);
        for(int outcome:new int[]{SUCCESS,FAILURE})for(int first:new int[]{0,4}){
            var c=boat();friends(c,first);
            sign(c);result(c,outcome,false,75,59,0);
            var battle=c.naval.calls.memory();
            check(battle.port()==-1&&!battle.joined&&!battle.verified&&battle.damage==21&&
                !battle.aimed&&!battle.struck&&battle.gained==0&&battle.cargo==-1&&battle.lost==0&&
                battle.from==30&&battle.to==35&&battle.outcome==outcome&&battle.prior==0,"false battle facts");
            c=round(c);voyage(c,false);c=round(c);
            var memory=c.naval.calls.memory();
            check(memory.port()==c.here&&c.here==(outcome==SUCCESS?35:30),"actual first landfall");
            int col=outcome==SUCCESS?0:1;
            for(int id=first;id<first+4;id++){
                var r=c.naval.calls.greeting(c,id,-1);
                check(memory.saw(id)&&memory.fought(id)==1,"missing recorded companion");
                boolean available=id==0||id==2||id==5||outcome==FAILURE&&(id==1||id==3);
                check(!available?r==null:r!=null&&r.motion()==Motion.GREET&&r.words().equals(NavalText.line("旅伴",keys[id],col)),
                    "companion "+id+"/"+col);
                check(c.naval.calls.greeting(c,id,-1)==null,"consumed or unsupported speech");
            }
            for(int id=0;id<3;id++){
                var r=c.naval.calls.greeting(c,-1,id);
                check(memory.saw(id+8)&&memory.fought(id+8)==1,"missing recorded peer");
                check(id==1?r==null:r!=null&&r.words().equals(NavalText.line("同袍",keys[id+8],col)),"peer "+id);
            }
        }
        var c=boat();friends(c,0);sign(c);
        check(NavalSpeech.haul(c,NavalDuel.OWN,2)==NavalSpeech.Cue.WEN_ODD,"odd crossing");
        prior(c,1).warnings=2;
        check(NavalSpeech.haul(c,NavalDuel.OWN,2)==NavalSpeech.Cue.HAND_SHIMAN,"silenced companion spoke");
        var p=prior(c,3);p.completed=4;p.pick[3]=2;
        prior(c,2).warnings=2;
        int member=c.roster.people(c).stream().filter(m->m.member==0).findFirst().orElseThrow().id;
        c.roster.field(new int[]{member},new int[0],new int[1]);
        result(c,SUCCESS,false,80,43,0);voyage(c,false);
        c.tales.remove(1);
        var a=c.naval.calls;
        check(a.greeting(c,1,-1)==null&&a.greeting(c,2,-1)==null&&a.greeting(c,3,-1)==null&&
            a.greeting(c,-1,-1)==null&&a.greeting(c,-1,2)==null,"not aboard, silent or estranged");
        check(a.memory().fought(8)==1&&a.memory().fought(9)==0&&a.memory().fought(10)==0,"wrong deployment");
        c.time+=2*PER_DAY-1;check(a.greeting(c,-1,0)!=null,"window closed early");
        c.time++;check(a.greeting(c,0,-1)==null,"window expired");
        for(int lost=1;lost<=2;lost++){
            c=boat();c.command("hire",2,0);check(c.count()==5,"two ordinary crew");
            sign(c);
            var cohort=c.roster.people(c);
            int[] aboard=cohort.stream().mapToInt(m->m.id).toArray();
            int[] casualties=cohort.stream().filter(m->m.member<0).limit(lost).mapToInt(m->m.id).toArray();
            c.roster.field(aboard,casualties,new int[aboard.length]);
            result(c,SUCCESS,false,80,49,lost);voyage(c,false);c=round(c);
            check(c.naval.calls.memory().dead==lost-1,"recorded a wound as a death");
            for(int i=0;i<3;i++){
                var r=c.naval.calls.greeting(c,-1,i);
                check(i==1?r==null:r!=null&&r.words().equals(NavalText.ashore(i+8,lost==1?0:2)),
                    "dead vs wounded "+lost+"/"+i);
            }
        }
    }
    private static void shore()throws Exception{
        var quay=boat();sign(quay);
        quay.command("hail",quay.mission.serial,1);voyage(quay,false);
        var caption=quay.naval.calls.speech(quay);
        check(caption.endsWith(NavalText.line("船主","全酬交货")),"missing first captain");
        var passage=quay.naval.offer(quay,sail(30,PASSAGE));
        check(passage.enabled(),"home crossing not available");
        quay.command("naval",passage.code(),passage.stamp()+1);
        check(caption.equals(quay.naval.calls.speech(quay))&&!quay.naval.sailing(),"stale quote displaced captain");
        order(quay,passage.code());
        check(quay.naval.calls.speech(quay).isEmpty(),"previous speaker on a new crossing");
        voyage(quay,false);round(quay);
        // A second engagement for the player can be a new rider's first.
        var c=boat();c.gold=2000;sign(c);incoming(c);result(c,SUCCESS,false,80,57,0);
        voyage(c,false);c=round(c);
        check(c.naval.calls.memory().fought(1)==0&&c.naval.calls.memory().arrows==0,"retroactive sailor");
        friends(c,0);
        check(c.naval.calls.greeting(c,1,-1)==null,"joined after the action");
        sign(c);incoming(c);result(c,SUCCESS,false,59,57,0);c=round(c);
        var m=c.naval.calls.memory();
        check(m.aimed&&m.struck&&m.arrows==1&&m.fought(1)==1&&m.fought(8)==2&&m.from==35&&m.to==30&&
            m.port()==-1&&m.trip==2,"merged crew with captain's tally");
        voyage(c,false);c=round(c);
        check(c.naval.calls.memory().port()==30&&c.naval.calls.greeting(c,1,-1).words().equals(
            NavalText.line("旅伴","老温",0))&&c.naval.calls.greeting(c,3,-1).words().equals(
            NavalText.line("旅伴","布岑",0)),"new passenger did not see first hit");
        for(int action:new int[]{0,1}){
            c=boat();friends(c,0);sign(c);
            c.command(action==0?"withdraw":"hail",c.mission.serial,action==0?NAVAL:1);
            voyage(c,false);c=round(c);
            check(c.naval.calls.memory()==null&&c.naval.calls.greeting(c,0,-1)==null&&
                c.naval.victories()+c.naval.defeats()==0,"no combat should have been logged");
        }
        for(int outcome:new int[]{FAILURE,INJURY,WITHDRAW}){
            c=boat();friends(c,0);sign(c);
            result(c,outcome,false,outcome==FAILURE?0:76,60,0);c=round(c);
            voyage(c,false);c=round(c);m=c.naval.calls.memory();
            check(m.port()==30&&m.sunk==(outcome==FAILURE)&&m.outcome==outcome&&m.fought(1)==1,
                "lost vs rescued flagship");
            var reply=c.naval.calls.greeting(c,1,-1);
            check(outcome==INJURY?reply!=null&&reply.words().equals(NavalText.line("旅伴","老温",1)):reply==null,
                "afloat or withdrawal contradiction");
        }
        for(boolean board:new boolean[]{false,true}){
            c=boat();friends(c,4);c.command("wait",20,0);
            for(int tick=0;tick<1000&&c.time<260;tick++)c.tick();
            var captured=c.naval.salvage.taken(4);
            check(captured!=null&&c.naval.traffic.raids()==1,"no genuine loss");
            order(c,patrol(35,4));voyage(c,true);
            check(c.naval.contact()==4,"wrong ship for recovered lot");
            result(c,SUCCESS,board,80,0,0);c=round(c);voyage(c,false);c=round(c);m=c.naval.calls.memory();
            check(m.joined==board&&m.cargo==(board?captured.item():-1)&&m.gained==(board?captured.count():0)&&
                (c.naval.salvage.prize()!=null)==board&&c.naval.calls.greeting(c,4,-1)==null,"invented wet bags");
        }
    }
    private static void repairs()throws Exception{
        var c=boat();c.command("buy",2,2);int fee=sign(c);int cash=c.gold;
        result(c,SUCCESS,false,83,13,0);
        check(c.naval.due()==fee/2&&c.naval.calls.speech(c).endsWith(NavalText.line("船主","商船受损")),"deduction");
        order(c,SHORE_UP);c=round(c);voyage(c,false);
        check(c.gold==cash+8+fee&&c.naval.calls.speech(c).endsWith(NavalText.line("船主","补修后交货")),"repaired before delivery");
        c=boat();sign(c);var dock=c.sites.get(35);
        dock.stock[0]+=dock.space(0);
        result(c,SUCCESS,false,83,65,0);c.command("pause",0,0);
        for(int t=0;t<900&&!c.paused;t++)c.tick();
        check(c.naval.waitingForRoom()&&c.naval.deliveries()==0&&c.naval.calls.speech(c).endsWith(
            NavalText.line("船主","对岸仓满")),"room alert");
        order(c,REVERSE);voyage(c,false);round(c);
        var memory=c.naval.calls.memory();
        check(memory.from==30&&memory.to==35&&memory.port()==30&&memory.outcome==SUCCESS,
            "a full store forced a return, not a defeat");
        for(int hero:new int[]{9,10,11,3,-1}){
            if(hero>=0){
                var p=Dominion.lord(c,hero);p.x=c.x+7;p.y=c.y;
                c.naval.calls.returned(c,hero);
                check(!Audience.present(c,hero)&&c.naval.calls.speech(c).endsWith(NavalText.line("归还","仓吏")),"remote lord speaking");
                p.x=c.x;
                check(Audience.present(c,hero),"recipient fixture unavailable "+hero);
            }
            c.naval.calls.returned(c,hero);
            String id=switch(hero){case 9->"铎林";case 10->"芙岚";case 11->"安瑟";case -1->"仓吏";default->"其他领主";};
            check(c.naval.calls.speech(c).equals((hero<0?"仓吏":Dominion.LORDS[hero])+"："+NavalText.line("归还",id)),"recipient");
        }
    }
    private static void council(Campaign c,int choice){
        var page=Council.page(c,Oarsman.PAGE);
        check(page!=null,"missing oarsman page");
        for(var option:page.options())if(option.available()&&(option.packet()&31)==choice){
            c.command("council",Oarsman.PAGE,option.packet());return;
        }
        throw new AssertionError("locked oarsman action "+choice);
    }
    private static Campaign rescue(int target,int stage,boolean grapple)throws Exception{
        var c=boat();
        if(stage>0)prior(c,10).failed=stage==2?2:0;
        if(target<0)sign(c);
        else{
            order(c,patrol(35,target));voyage(c,true);
            check(c.naval.contact()==target&&!c.naval.calls.available(c),"patrol");
        }
        // Deliberately no transferable hull witness. Boarding identity is
        // independent of whether there is a berth for this prize.
        result(c,SUCCESS,grapple,82,55,0);
        check(c.naval.tow()==null&&c.relations.oar.page(c)==null,"unexpected prize or early appearance");
        c=round(c);voyage(c,false);c=round(c);
        check(c.relations.oar.attention(c)==(stage==1&&target==4&&grapple),"wrong ship or chapter");
        return c;
    }
    private static void reeve()throws Exception{
        rescue(-1,1,true);rescue(3,1,true);rescue(4,0,true);rescue(4,2,true);rescue(4,1,false);
        var c=rescue(4,1,true);council(c,2);c=round(c);
        check(c.relations.oar.spared()&&c.naval.calls.canName(c),"release");
        sign(c);int cash=c.gold,ticket=c.mission.serial;
        c.command("hail",ticket,3);c=round(c);
        check(!c.naval.traffic.remembers(3)&&!c.naval.traffic.remembers(4),"name paid a fictitious toll");
        check(c.gold==cash&&c.naval.calls.passed()==1&&!c.naval.calls.canName(c)&&c.naval.receipt().equals("海寇放行，继续航程")&&
            c.naval.calls.speech(c).endsWith(NavalText.line("海寇","报名字")),"called name");
        voyage(c,false);sign(c);ticket=c.mission.serial;
        c.command("hail",ticket,3);
        check(c.mission.active()&&c.naval.calls.available(c),"name reused");
        c.command("withdraw",ticket,NAVAL);voyage(c,false);round(c);
    }
    private static void voucher()throws Exception{
        var c=rescue(4,1,true);
        order(c,sail(30,PASSAGE));voyage(c,false);
        check(c.relations.oar.attention(c)&&c.here==30,"missed next landfall");
        council(c,1);
        // Prior travel to the chief is not the object of the repair test.
        // Stage a lawful meeting without editing the decisions or voucher.
        var chief=Dominion.lord(c,2);
        double x=chief.x,y=chief.y;chief.x=c.x;chief.y=c.y;
        council(c,4);chief.x=x;chief.y=y;
        check(c.relations.oar.freeRepair(c,30)&&!c.relations.oar.freeRepair(c,4),"wrong yard");
        c=round(c);
        c.gold=1800;
        int when=c.day();int cash=c.gold;
        var q=order(c,REPAIR);
        check(q.cost()==0&&c.gold==cash&&c.naval.hp()==96&&
            c.naval.calls.speech(c).endsWith(LandingWords.SHIPWRIGHT[0]),"first letter");
        check(!c.naval.offer(c,REPAIR).enabled()&&!c.relations.oar.freeRepair(c,30),"free repair repeated");
        order(c,NavalFleet.BUILD);c.naval.fleet.damage(0,24);cash=c.gold;
        c.command("naval",q.code(),q.stamp());
        check(c.naval.fleet.hull(0)==24,"stale free quote");
        var paid=order(c,REPAIR);
        check(paid.cost()>0&&c.gold==cash-paid.cost()&&c.naval.fleet.missing()==0&&
            c.naval.calls.speech(c).endsWith(LandingWords.SHIPWRIGHT[2]),"paid repair");
        // At the edge of the entitlement, change only the test calendar.
        c.time=(when+26)*PER_DAY;
        c.naval.fleet.damage(0,20);
        var previous=c.naval.offer(c,REPAIR);
        check(previous.enabled()&&previous.cost()>0,"early renewal");
        c.time+=PER_DAY;
        c.command("naval",previous.code(),previous.stamp());
        check(c.naval.fleet.hull(0)==20,"expired full-price quote");
        check(order(c,REPAIR).cost()==0&&c.naval.fleet.missing()==0&&
            c.naval.calls.speech(c).endsWith(LandingWords.SHIPWRIGHT[1]),"28 day renewal");
        c.time+=28*PER_DAY;c.relations.oar.burn(4);c.naval.fleet.damage(0,42);
        check(order(c,REPAIR).cost()>0&&c.naval.calls.speech(c).endsWith(LandingWords.SHIPWRIGHT[3]),"revoked letter");
    }
    private static void legacy()throws Exception{
        if(gson==null)return;
        var c=boat();sign(c);result(c,SUCCESS,true,92,62,0);voyage(c,false);
        int awards=c.chronicle.pages.size(),gold=c.gold;
        String json=write(c),row="\"calls\":"+write(c.naval.calls)+",";
        check(json.contains(row),"missing saved calls");
        var old=read(json.replace(row,""));
        check(old.naval.valid(old)&&old.naval.calls.passed()==0&&old.naval.calls.greeting(old,-1,0)==null&&
            old.naval.calls.speech(old).isEmpty()&&old.gold==gold&&old.chronicle.pages.size()==awards,
            "invented legacy memories");
        sign(old);old.command("hail",old.mission.serial,1);voyage(old,false);round(old);
        var data=c.naval.calls.memory();String past=write(data);
        var untracked=read(json.replace("\"memory\":"+past+",",""));
        check(untracked.naval.valid(untracked)&&untracked.naval.calls.memory()==null&&
            untracked.naval.calls.greeting(untracked,-1,0)==null&&untracked.naval.victories()==1&&
            untracked.gold==c.gold&&untracked.chronicle.pages.size()==awards,"invented early battle detail");
        friends(untracked,0);sign(untracked);incoming(untracked);result(untracked,SUCCESS,false,75,58,0);
        voyage(untracked,false);untracked=round(untracked);
        var tracked=untracked.naval.calls.memory();
        check(tracked.prior==1&&tracked.fought(1)==1&&tracked.arrows==1&&tracked.fought(8)==1&&
            untracked.naval.calls.greeting(untracked,1,-1)==null,"unknown history stated as first or repeat");
        for(String bad:new String[]{past.replace("\"prior\":0","\"prior\":1"),past.replace("\"port\":35","\"port\":-1"),
                past.replace("\"gained\":0","\"gained\":5"),past.replace("\"arrows\":0","\"arrows\":2"),
                past.replace("\"battles\":[","\"battles\":[1,"),past.replace("\"damage\":4","\"damage\":-1")}){
            var damaged=read(json.replace(past,bad));
            check(!bad.equals(past)&&!damaged.naval.valid(damaged),"accepted invalid attribution "+bad);
        }
        var invalid=read(json.replace(row,"\"calls\":null,"));
        check(!invalid.naval.valid(invalid),"null ledger");
        var tampered=read(json.replace("\"passes\":0","\"passes\":99"));
        check(!tampered.naval.valid(tampered),"impossible passages accepted");
    }
    public static void main(String[] args)throws Exception{
        try{gson=Class.forName("com.google.gson.Gson").getConstructor().newInstance();}
        catch(ClassNotFoundException ignored){System.out.println("NAVAL_CALL_SAVE no Gson");}
        check(NavalText.count()==62,"incomplete speech sheet");
        payment();terms();pressure();repeatCrew();markets();award();greetings();shore();repairs();reeve();voucher();legacy();
        System.out.println("NAVAL_CALL_CHECKS_OK assertions="+checks+" saves="+saves+
            " terms=3 deliveries=4 speakers=11 losses=3 old="+(gson!=null));
    }
}
