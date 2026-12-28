package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.LandingWords.*;
import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.Oarsman.PAGE;

/** Reeve across real boarding, 823 decisions, diplomacy, repair and the
 * sealed roll. Fixtures set the prior chapter, calendar, audience position
 * and regional conditions. Only production actions can process the case. */
public final class OarsmanChecks {
    private static int checks,saves,endings;
    private static Object gson;
    private static void check(boolean ok,String note){if(!ok)throw new AssertionError(note);checks++;}
    private static String write(Object o)throws Exception{
        return (String)gson.getClass().getMethod("toJson",Object.class).invoke(gson,o);
    }
    private static Campaign read(String json)throws Exception{
        return (Campaign)gson.getClass().getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
    }
    private static Campaign save(Campaign c)throws Exception{
        check(c.mission.valid(c)&&c.naval.valid(c)&&c.relations.oar.valid(c)&&c.compact.congress.ending.valid(c),"invalid before save");
        if(gson==null)return c;
        var d=read(write(c));
        check(d.mission.valid(d)&&d.naval.valid(d)&&d.relations.oar.valid(d)&&d.compact.congress.ending.valid(d),"invalid restoration");
        check(d.time==c.time&&d.random==c.random&&d.gold==c.gold&&d.here==c.here&&
            write(d.relations.oar).equals(write(c.relations.oar))&&write(d.compact.congress.ending).equals(write(c.compact.congress.ending)),
            "restoration changed result");
        saves++;return d;
    }
    private static Naval.Offer ship(Campaign c,int action){
        var q=c.naval.offer(c,action);check(q.enabled(),q.block()+" "+action);
        c.command("naval",q.code(),q.stamp());return q;
    }
    private static void sail(Campaign c,boolean contact){
        if(c.paused)c.command("pause",0,0);
        for(int i=0;i<1800&&!c.paused;i++)c.tick();
        check(c.paused&&c.mission.active()==contact&&c.naval.sailing()==contact&&c.naval.valid(c),"bad voyage "+c.message);
    }
    private static void walk(Campaign c,int place){
        var p=Realm.PLACES[place];c.setFoot(p.bx(),p.bz(),true);
        check(c.here==place,"walk to "+place);
    }
    private static void days(Campaign c,int days){
        for(int i=0;i<days;i++){c.time+=PER_DAY;c.relations.oar.day(c);}
    }
    private static void audience(Campaign c){
        var p=Dominion.lord(c,2);
        check(p!=null&&p.count>0,"no chief");p.x=c.x;p.y=c.y;
    }
    private static Council.Sheet page(Campaign c){return Council.page(c,PAGE);}
    private static String words(Campaign c){return String.join("\n",page(c).lines());}
    private static Stories.Option option(Campaign c,int id){
        for(var option:page(c).options())if((option.packet()&31)==id)return option;
        return null;
    }
    private static void choose(Campaign c,int id){
        var op=option(c,id);
        check(op!=null&&op.available(),"no answer "+id+" "+(op==null?words(c):op.blocked()));
        c.command("council",PAGE,op.packet());
    }
    private static Campaign charter(long seed,int prior)throws Exception{
        var c=Campaign.create(seed);
        var f=Stories.class.getDeclaredField("ledger");f.setAccessible(true);
        var book=(Stories.Progress[])f.get(c.stories);
        var chapter=book[10]=new Stories.Progress();
        chapter.completed=1;chapter.pick[0]=prior;chapter.date[0]=c.day();
        walk(c,30);c.command("speed",4,0);ship(c,BUY);return c;
    }
    private static Campaign arrived(int prior)throws Exception{
        return arrived(charter(143748L,prior));
    }
    private static Campaign arrived(Campaign c)throws Exception{
        ship(c,patrol(35,4));sail(c,true);
        check(c.naval.contact()==4&&page(c)==null,"not the original raider");
        var duel=new NavalDuel(c);
        for(int t=0;t<900&&!duel.boarded()&&!duel.ended();t++)duel.step(0,1,duel.close(),3);
        check(duel.boarded(),"never reached deck");
        duel.step(0,0,false,0); // End of hand-to-hand combat.
        duel.account(c,c.mission.serial);
        c.mission.settle(c,FieldMission.SUCCESS,duel.own.hp(),duel.boarded(),new int[4],0,0,new int[4]);
        check(c.naval.tow()!=null&&page(c)==null,"offered a sea audience");
        c=save(c);sail(c,false);
        check(!c.relations.oar.settled(),"unanswered case shown as history");
        check(c.here==35&&page(c).place()==35&&c.relations.oar.ready(c,10)&&
            Council.entries(c,2).stream().filter(e->e.id()==PAGE&&e.hot()).count()==1,"not in service book");
        return save(c);
    }
    private static void impound()throws Exception{
        var c=arrived(1);int old=option(c,3).packet();int cash=c.gold;
        var s=c.sites.get(35);
        int original=s.cash;s.cash=39;
        check(!option(c,3).available()&&option(c,3).blocked().equals(PORT_CLOSED),"underfunded");
        c.command("council",PAGE,old);c.command("council",PAGE,option(c,3).packet());
        check(s.cash==39&&c.gold==cash&&c.relations.oar.attention(c),"underfunded stale payout");
        s.cash=40;var gate=option(c,3);check(gate.available(),"40 should pay");
        int side=s.faction;
        var besieger=c.parties.stream().filter(p->p.count>0&&p.camp<0&&p.kind==NOBLE&&p.faction!=side).findFirst().orElseThrow();
        besieger.camp=35;
        check(!option(c,3).available(),"siege closed");
        c.command("council",PAGE,gate.packet());check(s.cash==40&&c.gold==cash,"gate drift");
        besieger.camp=-1;
        choose(c,3);c.command("council",PAGE,gate.packet());
        check(c.gold==cash+40&&s.cash==0&&words(c).contains(FATE[2][2]),"port payment");
        c=save(c);
        timers(c,false);int before=Relations.trust(c,2);choose(c,7);
        check(Relations.trust(c,2)==before-1&&option(c,7)==null&&words(c).contains(MOD[2]),"port reaction");
        skip(c,SKIPPER[2]);roll(c,-1);
        c=arrived(1);s=c.sites.get(35);s.cash=0;s.lord=HOLDER;cash=c.gold;
        check(option(c,3).available()&&option(c,3).hint().equals(HOME_HINT),"direct port");
        choose(c,3);check(c.gold==cash&&s.cash==0&&words(c).contains(HOME_GUARD),"paid own port");
        s.lord=10;s.cash=original;
        c=save(c);check(words(c).contains(HOME_GUARD),"retroactive port title");
        timers(c,false);before=Relations.trust(c,2);
        choose(c,7);
        check(Relations.trust(c,2)==before-1&&words(c).contains(OarReplies.OWN_PORT)&&!words(c).contains(MOD[2]),"own port reaction");
        c.household.people[1].home=30;skip(c,OarReplies.BELL_PORT);
        c=save(c);check(words(c).contains(OarReplies.OWN_PORT)&&words(c).contains(OarReplies.BELL_PORT),"paid after handover");
    }
    private static void secondPier()throws Exception{
        var c=arrived(1);int stale=option(c,3).packet();
        int cash=c.sites.get(35).cash;
        ship(c,Naval.sail(30,PASSAGE));check(!c.relations.oar.attention(c),"offered on deck");
        c.command("council",PAGE,stale);check(c.sites.get(35).cash==cash,"paid at sea");
        c=save(c);sail(c,false);c=save(c);
        check(c.here==30&&page(c).place()==30&&c.relations.oar.attention(c),"left on previous quay");
        c.command("council",PAGE,stale);check(option(c,3)!=null,"stale port packet");
        c.fronts.blockade=2;
        check(!option(c,3).available()&&option(c,3).blocked().equals(PORT_CLOSED),"closed harbour");
        c.fronts.blockade=0;
        c.war.burn(c,30,2);check(!option(c,3).available(),"burning harbour");
        days(c,42);check(option(c,3).available()&&option(c,1).available(),"unanswered case expired");
        choose(c,1);check(page(c).subtitle().equals("送达还剩 28 天"),"clock did not start now");
        save(c);
    }

    private static void timers(Campaign c,boolean hearing)throws Exception{
        check(c.relations.oar.settled(),"decided case still shown as an errand");
        c.household.people[1].met=c.day();
        walk(c,c.household.place(c,1));audience(c);
        check(!c.relations.oar.ready(c,10)&&!c.relations.oar.ready(c,25)&&option(c,7)==null&&option(c,8)==null,"instant messages");
        days(c,2);
        check(option(c,7)==null&&option(c,8)==null&&!c.relations.oar.attention(c),"before day three");
        days(c,1);
        check(c.relations.oar.ready(c,25)&&option(c,8)!=null&&c.relations.oar.attention(c)&&
            c.relations.oar.ready(c,10)!=hearing&&(option(c,7)==null)==hearing,"day three");
        if(hearing){
            days(c,10);check(!c.relations.oar.ready(c,10)&&option(c,7)==null,"early report");
            days(c,1);
            check(c.relations.oar.ready(c,10)&&option(c,7)!=null,"day fourteen");
        }
    }
    private static void skip(Campaign c,String expected)throws Exception{
        var b=c.household.people[1];
        walk(c,c.household.place(c,1));
        b.met=0;
        check(!c.relations.oar.ready(c,25)&&option(c,8)==null,"unmet witness");
        b.met=c.day();b.state=Household.CLOSED;
        check(!c.relations.oar.ready(c,25)&&option(c,8)==null,"closed witness");
        b.state=Household.OPEN;
        int bond=b.affinity;
        check(c.relations.oar.ready(c,25)&&page(c).speaker()==25&&c.relations.oar.listed(c,25),"missing skipper");
        int stale=option(c,8).packet();
        choose(c,8);
        c.command("council",PAGE,stale);
        check(!c.relations.oar.ready(c,25)&&c.relations.oar.listed(c,25)&&option(c,8)==null&&
            words(c).contains(expected)&&b.affinity==bond,"witness changed affinity or repeated");
        check(words(save(c)).contains(expected),"lost witness");
    }
    private static void next(Campaign c){
        var old=Council.page(c,Afterword.ID);
        check(old!=null&&old.options().length==1&&old.options()[0].available(),"epilogue fork");
        c.command("council",Afterword.ID,old.options()[0].packet());
    }
    private static void roll(Campaign c,int index)throws Exception{
        c.tales.companion=0;c.tales.links[0].phase=Tales.FRIEND;
        c.compact.congress.ending.signed(c,false,false,5);
        check(c.compact.congress.ending.world()!=0,"not sealed");
        c=save(c);
        next(c);next(c);
        String[] lines=Council.page(c,Afterword.ID).lines();
        for(int i=0;i<2;i++){
            int where=Arrays.asList(lines).indexOf(ROLL[i]);
            check((i==index?where>=4:where<0),"wrong roll order "+index+" "+where);
        }
        if(index>=0){
            int where=Arrays.asList(lines).indexOf(ROLL[index]);
            check(lines[where-1].contains(Roadfolk.ALL[0].name()),"not after companions");
        }
        c=save(c);next(c);
        c.compact.congress.ending.signed(c,true,true,9);
        c=save(c);
        lines=Council.page(c,Afterword.ID).lines();
        for(int i=0;i<2;i++)check(Arrays.stream(lines).filter(ROLL[i]::equals).count()==(i==index?1:0),"rewrote ending");
        endings++;
    }
    private static void release()throws Exception{
        var c=arrived(1);
        int care=c.honour.value(c,Honour.CARE),money=c.gold;
        var old=option(c,2);
        choose(c,2);c.command("council",PAGE,old.packet());
        check(c.gold==money&&c.honour.value(c,Honour.CARE)==care+1&&c.relations.oar.spared()&&
            c.naval.calls.canName(c),"release honour");
        timers(c,false);choose(c,7);
        check(words(c).contains(MOD[3])&&option(c,7)==null,"release reaction");
        c=save(c);skip(c,SKIPPER[3]);roll(c,1);
    }
    private static void deadline()throws Exception{
        var c=arrived(1);var chief=Dominion.lord(c,2);int side=chief.faction;
        c.war.nations[side].exile=c.day()+2;
        check(!option(c,1).available(),"exile allows escort");
        days(c,2);choose(c,1);
        int care=c.honour.value(c,Honour.CARE),money=c.gold,bond=Relations.trust(c,2);
        days(c,3);audience(c);
        check(page(c).subtitle().equals("送达还剩 25 天")&&option(c,4)!=null,"clock");
        int stale=option(c,4).packet();
        c.war.nations[side].exile=c.day()+36;
        days(c,35);
        check(!c.relations.oar.ready(c,10)&&option(c,4)==null&&page(c).subtitle().contains("25"),"exile clock");
        c=save(c);c.war.nations[side].exile=0;c.career.realm=3;
        check(side!=3,"war fixture");c.domain.war(3,side,true);
        days(c,41);c.command("council",PAGE,stale);
        check(page(c).subtitle().contains("25")&&option(c,4)==null&&c.gold==money,"blocked clock");
        c.compact.decrees.pass[side]=c.day()+24;
        days(c,24);
        check(page(c).subtitle().equals("送达还剩 2 天")&&option(c,4)==null,"pass expires at midnight");
        c=save(c);c.career.realm=-1;
        days(c,1);audience(c);
        check(page(c).subtitle().equals("送达还剩 1 天")&&option(c,4)!=null,"last day");
        int last=option(c,4).packet();
        check(!c.relations.oar.settled(),"deadline replaced by a speaker");
        days(c,1);int events=c.chronicle.pages.size();
        c.command("council",PAGE,last);
        c=save(c);
        check(c.relations.oar.settled()&&!c.relations.oar.ready(c,10),"expired case named the absent witness");
        check(option(c,4)==null&&!c.relations.oar.attention(c)&&words(c).contains(ESCAPE)&&
            c.chronicle.pages.size()==events&&c.gold==money&&Relations.trust(c,2)==bond&&
            c.honour.value(c,Honour.CARE)==care&&!c.relations.oar.spared()&&c.relations.oar.seal()==0,"late payment or penalty");
        timers(c,false);c=save(c);choose(c,7);
        check(words(c).contains(OarReplies.ESCAPED)&&Relations.trust(c,2)==bond,"escape reaction");
        c.household.people[1].home=30;
        skip(c,OarReplies.BELL_ESCAPED);days(c,42);c=save(c);
        check(option(c,7)==null&&option(c,8)==null&&!c.relations.oar.attention(c)&&words(c).contains(ESCAPE)&&
            words(c).contains(OarReplies.ESCAPED)&&words(c).contains(OarReplies.BELL_ESCAPED)&&
            c.chronicle.pages.size()==events,"repeated escape");
        roll(c,-1);
    }

    private static Campaign hearing(boolean advanced)throws Exception{
        var c=arrived(advanced?2:1);
        choose(c,1);audience(c);
        String text=words(c);
        check(page(c).speaker()==10&&c.relations.oar.ready(c,10)&&
            text.contains(MONTHS[0])&&text.contains(MONTHS[1]),"no hearing");
        for(int i=2;i<8;i++)check(text.contains(MONTHS[i])==(advanced?i>=5:i<5),"prior pay "+i);
        return save(c);
    }
    private static void chief(Campaign c,int resolution)throws Exception{
        timers(c,true);
        if(resolution==0){
            check(option(c,7)!=null,"late report");
            c.war.burn(c,4,2);
            check(option(c,7)==null,"burning yard report");
            days(c,2);
        }
        c=save(c);
        int bond=Relations.trust(c,2);
        check(c.relations.oar.ready(c,10)&&page(c).speaker()==10,"report missing");
        choose(c,7);
        check(option(c,7)==null&&Relations.trust(c,2)==bond&&words(c).contains(MOD[resolution]),"repeat report");
        skip(c,SKIPPER[resolution]);roll(c,resolution==0?0:-1);
    }
    private static void verdict()throws Exception{
        var c=hearing(true);
        c.gold=79;check(!option(c,4).available(),"underfunded advance");
        c.command("council",PAGE,option(c,4).packet());
        check(c.gold==79&&option(c,4)!=null,"blocked advance");
        c.gold=80;
        int stale=option(c,4).packet();
        check(c.sites.get(4).faction==Dominion.lord(c,2).faction&&option(c,4).hint().contains("船坞"),"original yard");
        int side=c.sites.get(4).faction;
        c.sites.get(4).faction=3;
        c.command("council",PAGE,stale);
        check(c.gold==80&&option(c,4).hint().contains("船队")&&option(c,5).hint().contains("船队"),"lost yard");
        int order=option(c,4).packet();
        choose(c,4);c.command("council",PAGE,order);
        check(c.gold==0&&words(c).contains(AWAY)&&!words(c).contains(JUDGMENT[0][2])&&
            words(c).contains(OarReplies.FLEET_NOTE)&&!words(c).contains(COUPON),"lost yard result");
        c.sites.get(4).faction=side;
        c=save(c);check(words(c).contains(AWAY),"changed old verdict");
        chief(c,0);
        for(boolean trust:new boolean[]{true,false}){
            c=hearing(false);
            int cash=c.gold,word=c.honour.value(c,Honour.WORD);
            c.audience.bonds[2].trust=8;
            c.honour.mark(c,Honour.WORD,7-word,page(c).title());
            check(!option(c,5).available()&&option(c,5).hint().contains("交情须达 9 点，或守信达 8 点")&&
                option(c,5).blocked().contains("交情仅 8 点，守信 7 点"),"low trust/word");
            if(trust)c.audience.bonds[2].trust++;
            else c.honour.mark(c,Honour.WORD,1,page(c).title());
            int before=Relations.trust(c,2);
            int token=option(c,5).packet();
            choose(c,5);c.command("council",PAGE,token);
            check(c.gold==cash&&Relations.trust(c,2)==before+1&&words(c).contains(JUDGMENT[1][2])&&
                words(c).contains(COUPON)&&c.relations.oar.seal()==1,"lord pays");
            save(c);
        }
        c=hearing(false);
        int river=c.compact.decrees.effective(1),standing=c.compact.standing[river];
        int care=c.honour.value(c,Honour.CARE),money=c.gold,decision=option(c,6).packet();
        choose(c,6);c.command("council",PAGE,decision);
        check(c.gold==money&&c.compact.standing[river]==standing+5&&c.honour.value(c,Honour.CARE)==care-1&&
            words(c).contains(JUDGMENT[2][2])&&!words(c).contains(COUPON)&&c.relations.oar.seal()==0,"sentence");
        chief(c,1);
    }
    private static void shipyard()throws Exception{
        var c=hearing(true);
        choose(c,4);c.gold=1300;
        ship(c,CAST_OFF);
        ship(c,NavalFleet.BUILD);
        c.naval.fleet.damage(0,16);
        int cash=c.gold;
        check(!c.relations.oar.freeRepair(c,35)&&!c.relations.oar.freeRepair(c,30),"another port");
        var wrong=ship(c,REPAIR);
        check(wrong.cost()>0&&c.gold==cash-wrong.cost()&&c.naval.calls.speech(c).isEmpty(),"free away from wharf");
        ship(c,Naval.sail(30,PASSAGE));sail(c,false);
        check(c.here==30&&c.naval.moored()==30,"repair endpoint");
        c.naval.fleet.damage(0,18);
        var coupon=c.naval.offer(c,REPAIR);
        check(coupon.enabled()&&coupon.cost()==0,"voucher not available");
        c.fronts.blockade=2;
        check(!c.relations.oar.freeRepair(c,30),"blockaded waiver");
        check(words(c).contains(OarReplies.CLOSED),"missing temporary closure");
        c.command("naval",coupon.code(),coupon.stamp());
        check(c.naval.fleet.hull(0)==18,"quoted waiver under blockade");
        c.fronts.blockade=0;
        c.war.burn(c,30,1);check(!c.naval.offer(c,REPAIR).enabled(),"wharf burned");
        days(c,1);
        c.war.burn(c,4,1);days(c,1);
        c=save(c);
        int side=c.sites.get(30).faction;
        c.career.realm=4;c.domain.war(4,side,true);
        check(!c.relations.oar.freeRepair(c,30)&&!c.naval.offer(c,REPAIR).enabled(),"hostile port");
        check(words(c).contains(OarReplies.CLOSED),"hostile port note");
        c.compact.decrees.pass[side]=c.day()+1;
        check(!words(c).contains(OarReplies.CLOSED),"stale closure");
        check(c.relations.oar.freeRepair(c,30)&&c.naval.offer(c,REPAIR).enabled(),"safe passage or temporary event");
        c.career.realm=-1;cash=c.gold;
        check(ship(c,REPAIR).cost()==0&&c.gold==cash&&c.naval.fleet.missing()==0&&
            c.naval.calls.speech(c).endsWith(SHIPWRIGHT[0]),"first repair");
        c=save(c);
        c.naval.fleet.damage(0,26);
        days(c,27);
        var paid=ship(c,REPAIR);
        check(paid.cost()>0&&c.gold==cash-paid.cost()&&c.naval.calls.speech(c).endsWith(SHIPWRIGHT[2]),"27 days");
        c.naval.fleet.damage(0,30);days(c,1);
        check(ship(c,REPAIR).cost()==0&&c.naval.calls.speech(c).endsWith(SHIPWRIGHT[1]),"28 days from waiver");
        c=save(c);
        c.naval.fleet.damage(0,14);days(c,28);
        var old=c.naval.offer(c,REPAIR);
        check(old.enabled()&&old.cost()==0,"second renewal");
        var yard=c.sites.get(4);
        int former=yard.faction;
        yard.lord=HOLDER;yard.faction=3;
        c.war.conquered(c,4,former,3,true);
        check(c.war.after(c,4,2)&&!c.relations.oar.freeRepair(c,30),"scorched yard");
        c=save(c);
        check(!words(c).contains(OarReplies.CLOSED),"voided is not a temporary closure");
        // Households can end contact after a fire. Exercise both states.
        audience(c);check(option(c,7)!=null,"owner's fire silenced the chief");choose(c,7);
        check(words(c).contains(OarReplies.WORK_BURNED),"missing fire reaction");
        var witness=c.household.people[1];witness.met=c.day();witness.state=Household.CLOSED;
        check(option(c,8)==null,"closed friendship");
        witness.state=Household.OPEN;witness.home=30;
        skip(c,OarReplies.BELL_BURNED);
        days(c,60);c=save(c);
        check(words(c).contains(OarReplies.WORK_BURNED)&&words(c).contains(OarReplies.BELL_BURNED),"reaction changed after recovery");
        c.command("naval",old.code(),old.stamp());
        check(c.naval.fleet.hull(0)==14&&!c.relations.oar.freeRepair(c,30),"void persisted after rebuilding");
        var full=ship(c,REPAIR);
        check(full.cost()>0&&c.naval.calls.speech(c).endsWith(SHIPWRIGHT[3]),"revoked repair");
        save(c);
    }

    private static void identity()throws Exception{
        // Same heavy model, but from an anonymous escort encounter.
        var c=charter(143749L,1);
        ship(c,Naval.sail(35,CONVOY));sail(c,true);
        check(c.naval.contact()==-1&&c.naval.heavyRaider(c),"anonymous heavy fixture");
        c.mission.settle(c,FieldMission.SUCCESS,82,true,new int[4],0,55,new int[4]);
        sail(c,false);c=save(c);
        check(page(c)==null&&!c.relations.oar.attention(c),"anonymous ship awarded survivor");
        if(gson==null)return;
        String text=write(c),member="\"oar\":"+write(c.relations.oar);
        check(text.contains(member),"missing oarsman state");
        String legacy=text.replace(member+",","").replace(","+member,"");
        check(!legacy.contains(member),"legacy still contains oarsman");
        var old=read(legacy);
        check(old.relations.oar.valid(old)&&old.relations.oar.seal()==0&&page(old)==null,
            "legacy invented outcome");
        c=arrived(1);choose(c,1);
        String real=write(c.relations.oar);
        var corrupt=read(write(c).replace(real,real.replace("\"remaining\":28","\"remaining\":29")));
        check(!corrupt.relations.oar.valid(corrupt),"corrupt countdown");
        c=arrived(1);choose(c,2);
        real=write(c.relations.oar);
        corrupt=read(write(c).replace(real,real.replace("\"voided\":false","\"voided\":true")));
        check(!corrupt.relations.oar.valid(corrupt),"invalid void on release");
        c.compact.congress.ending.signed(c,false,false,5);
        real=write(c.compact.congress.ending);
        corrupt=read(write(c).replace(real,real.replaceFirst("\"variants\":[0-9]+","\"variants\":48")));
        check(!corrupt.compact.congress.ending.valid(corrupt),"contradictory sealed rolls");
        c=arrived(1);c.compact.congress.ending.signed(c,false,false,5);
        choose(c,2);
        check(c.relations.oar.spared(),"postscript release failed");
        roll(c,-1);
    }
    private static void branches()throws Exception{
        // All four payment histories, with or without the working yard,
        // change the settlement wording but never the price or the coupon.
        for(int prior=1;prior<=2;prior++){
            var base=hearing(prior==2);
            for(int action=4;action<=5;action++)for(int road=0;road<2;road++){
                var c=gson==null?hearing(prior==2):save(base);
                int faction=c.sites.get(4).faction;
                if(road==1)c.sites.get(4).faction=3;
                c.audience.bonds[2].trust=9;
                int cash=c.gold;choose(c,action);
                String text=action==5?(prior==1?JUDGMENT[1][2]:OarReplies.PAID):
                    prior==1?(road==0?OarReplies.ADVANCE_YARD:OarReplies.ADVANCE_FLEET):
                    road==0?JUDGMENT[0][2]:AWAY;
                String note=road==0?COUPON:OarReplies.FLEET_NOTE;
                check(words(c).contains(text)&&words(c).contains(note)&&c.gold==cash-(action==4?80:0),"advance or note");
                c.sites.get(4).faction=road==1?faction:3;
                c=save(c);
                check(words(c).contains(text)&&words(c).contains(note),"past settlement changed");
            }
        }
        // Appointment abroad, a refuge, or accompanying the party while it
        // happens to pass through the yard must not use the dockside line.
        for(int kind=0;kind<4;kind++){
            var c=kind<2?hearing(false):arrived(1);
            choose(c,switch(kind){case 0->4;case 1->6;case 2->3;default->2;});
            var b=c.household.people[1];b.met=c.day();
            int side=c.sites.get(4).faction;
            if(kind<2)c.sites.get(4).faction=3;
            if(kind==0||kind==1)b.home=30;
            else{
                c.household.pair=1;b.state=Household.MARRIED;c.household.marriage=c.day();
                c.household.plan=kind==2?Household.ESTATE:Household.FOLLOW;
                if(kind==2){c.household.land=30;c.sites.get(30).lord=HOLDER;}
            }
            walk(c,kind==3?4:30);audience(c);
            days(c,2);check(option(c,8)==null&&option(c,7)==null,"early variant");
            days(c,1);check(option(c,8)!=null,"no away variant");
            int affinity=b.affinity;choose(c,8);
            check(words(c).contains(OarReplies.AWAY_FROM_YARD[kind])&&b.affinity==affinity,"wrong away witness "+kind);
            if(kind<2)days(c,11);
            String chief=kind==0?OarReplies.WORK_AWAY:kind==1?OarReplies.TRIAL_AWAY:MOD[kind];
            choose(c,7);check(words(c).contains(chief),"wrong chief after loss");
            c=save(c);
            c.sites.get(4).faction=side;
            c.household.people[1].home=4;c.household.plan=Household.WORK;
            walk(c,4);audience(c);
            check(words(c).contains(chief)&&words(c).contains(OarReplies.AWAY_FROM_YARD[kind])&&
                !words(c).contains(SKIPPER[kind])&&option(c,7)==null&&option(c,8)==null,"replayed after moving");
        }
    }
    private static void raze(Campaign c){
        var yard=c.sites.get(4);
        int former=yard.faction;
        yard.lord=HOLDER;yard.faction=3;
        c.war.conquered(c,4,former,3,true);
        var decisions=Council.page(c,504);
        for(var o:decisions.options())if((o.packet()&31)==3&&o.available())c.command("council",504,o.packet());
        check(!c.war.unsettled(4)&&c.war.burned(c,4),"no player-directed burn");
    }
    private static void scorched()throws Exception{
        for(int verdict:new int[]{4,5}){
            var c=charter(143748L,1);
            if(verdict==4)raze(c); // Before the very first naval battle, including a dormant save.
            c=arrived(save(c));choose(c,1);audience(c);
            if(verdict==5){
                int stale=option(c,4).packet();raze(c);audience(c);
                c.command("council",PAGE,stale);
                check(option(c,4)!=null,"burn did not invalidate hearing");
            }
            c=save(c);
            check(words(c).contains(MONTHS[0]+"\n"+OarReplies.ACCOUNT+"\n"+MONTHS[1]),"missing prior burn account");
            c.audience.bonds[2].trust=10;
            int money=c.gold;
            choose(c,verdict);c=save(c);
            check(c.gold==money-(verdict==4?80:0)&&words(c).contains(OarReplies.DENIED)&&
                words(c).contains(OarReplies.PAID_REPAIR)&&!words(c).contains(COUPON)&&!words(c).contains(OarReplies.FLEET_NOTE)&&
                !words(c).contains("条子已作废")&&c.relations.oar.seal()==1,"issued a denied note");
            if(gson!=null){
                String mail=write(c.compact.bulletins);
                check(!mail.contains(COUPON)&&!mail.contains(OarReplies.FLEET_NOTE),"voucher mailed to wharf");
                String saved=write(c);
                for(String key:new String[]{"scorched","voided","receipt"}){
                    String ledger=write(c.relations.oar);
                    var corrupt=read(saved.replace(ledger,ledger.replace("\""+key+"\":true","\""+key+"\":false")));
                    check(!corrupt.relations.oar.valid(corrupt),"invalid denial "+key);
                }
            }
            c.gold=1300;ship(c,CAST_OFF);ship(c,NavalFleet.BUILD);
            ship(c,Naval.sail(30,PASSAGE));sail(c,false);
            c.naval.fleet.damage(0,22);
            var w=c.household.people[1];w.met=c.day();w.state=Household.OPEN;w.home=30;
            days(c,verdict==4?14:61);audience(c);
            check(c.war.burned(c,4)==(verdict==4),"burn calendar");
            choose(c,7);choose(c,8);
            String chief=verdict==4?OarReplies.WORK_BURNED:OarReplies.WORK_AWAY;
            String bell=verdict==4?OarReplies.BELL_DENIED:OarReplies.AWAY_FROM_YARD[0];
            check(words(c).contains(chief)&&words(c).contains(bell),"meeting after refusal");
            days(c,60);c=save(c);
            check(words(c).contains(chief)&&words(c).contains(bell)&&!c.relations.oar.freeRepair(c,30),"rewritten after rebuilding");
            money=c.gold;
            var full=ship(c,REPAIR);
            check(full.cost()>0&&c.gold==money-full.cost()&&c.naval.calls.speech(c).endsWith(OarReplies.NO_CREDIT),"no prior-burn rate");
            save(c);
        }
        // A historical burn remains binding even when the town has already been rebuilt by the hearing.
        var c=charter(143748L,1);raze(c);
        c=arrived(save(c));days(c,61);choose(c,1);audience(c);
        check(!words(c).contains(OarReplies.ACCOUNT),"burn expired");
        choose(c,4);check(words(save(c)).contains(OarReplies.DENIED),"historic burn forgotten");
    }
    private static void newFlag()throws Exception{
        var c=hearing(false);
        c.sites.get(4).faction=3; // Away from the yard both before and after changing sides.
        int before=option(c,6).packet(), influence=c.career.influence, morale=c.morale;
        int[] standing=c.compact.standing.clone();
        int care=c.honour.value(c,Honour.CARE);
        check(option(c,6).hint().equals(JUDGMENT[2][1]),"river hint");
        lord(c,2).faction=CROWN;
        c=save(c);c.command("council",PAGE,before);
        check(option(c,6)!=null&&option(c,6).hint().equals(OarReplies.CROWN_TRIAL)&&
            c.career.influence==influence&&Arrays.equals(c.compact.standing,standing),"stale flag or estimate");
        int order=option(c,6).packet();choose(c,6);c=save(c);c.command("council",PAGE,order);
        check(c.career.influence==influence+2&&c.honour.value(c,Honour.CARE)==care-1&&
            c.morale==morale&&Arrays.equals(c.compact.standing,standing)&&words(c).contains(JUDGMENT[2][2]),
            "changed faction trial paid wrong account");
    }
    private static void migration()throws Exception{
        if(gson==null)return;
        var c=hearing(false);
        choose(c,4);timers(c,true);choose(c,7);choose(c,8);
        String text=write(c.relations.oar);
        String revised=text.replace("\"chiefLine\":0,","").replace("\"bellLine\":0,","").replace("\"receipt\":true,","");
        revised=revised.replace("\"scorched\":false,","").replace("\"denied\":false,","");
        check(!revised.contains("chiefLine")&&!revised.contains("bellLine")&&!revised.contains("receipt"),"legacy unchanged");
        var old=read(write(c).replace(text,revised));
        old.sites.get(4).faction=3;old.household.people[1].home=30;
        old=save(old);
        check(words(old).contains(MOD[0])&&words(old).contains(SKIPPER[0])&&words(old).contains(JUDGMENT[0][2])&&
            option(old,7)==null&&option(old,8)==null,"revised a recorded conversation");
        for(String field:new String[]{"chiefLine","bellLine"}){
            var invalid=read(write(c).replace(text,text.replace("\""+field+"\":0","\""+field+"\":3")));
            check(!invalid.relations.oar.valid(invalid),"invalid home-port line "+field);
        }
    }
    private static void spoken(Campaign former,Campaign c,int action){
        var voice=Oarsman.stage(former,c,action);
        int at=voice.focus();
        check(at>=0&&voice.sheet().speaker()==(action==8?25:10)&&voice.words()[at]!=null&&
            Arrays.stream(voice.words()).filter(w->w!=null).count()==1&&
            voice.sheet().lines()[at].equals(c.message)&&c.message.contains(voice.words()[at]),"missing actual reply "+action);
        var archive=page(c);
        check(Arrays.equals(archive.lines(),voice.sheet().lines())&&Arrays.equals(archive.options(),voice.sheet().options()),
            "voice changed the entry or its packets");
        for(var other:new Oarsman.Stage[]{Oarsman.stage(null,c,0),Oarsman.stage(c,c,action),
            Oarsman.stage(former,c,action==4?5:4)})
            check(other.focus()==-1&&Arrays.stream(other.words()).allMatch(w->w==null),"replayed reply "+action);
    }
    private static Campaign prepared(boolean advanced)throws Exception{
        var c=hearing(advanced);
        c.gold=80;c.audience.bonds[2].trust=9;
        return c;
    }
    private static void voices()throws Exception{
        for(boolean advanced:new boolean[]{false,true})for(int a=4;a<=6;a++){
            var c=prepared(advanced);
            var hearing=Oarsman.stage(null,c,0);
            check(hearing.focus()==-1&&hearing.sheet().speaker()==10&&
                Arrays.stream(hearing.words()).filter(w->w!=null).count()==3,"missing live testimony");
            for(int i=0;i<hearing.words().length;i++){
                String row=hearing.sheet().lines()[i],speech=hearing.words()[i];
                boolean assigned=row.equals(MONTHS[1])||row.equals(MONTHS[advanced?5:3])||row.equals(MONTHS[advanced?7:4]);
                check(assigned?speech!=null&&row.contains(speech):speech==null,"wrong witness or narration "+i);
            }
            var before=gson==null?prepared(advanced):save(c);
            choose(c,a);spoken(before,c,a);
            choose(before,a);timers(before,true);timers(c,true);
            var waiting=Oarsman.stage(null,c,0);
            check(waiting.sheet().speaker()==10&&waiting.focus()==-1&&Arrays.stream(waiting.words()).allMatch(w->w==null),
                "a verdict was spoken again on day fourteen");
            for(int q:new int[]{advanced?8:7,advanced?7:8}){
                choose(c,q);spoken(before,c,q);
                choose(before,q);c=save(c);
                check(c.relations.oar.settled()&&!c.relations.oar.ready(c,q==8?25:10)&&
                    c.relations.oar.ready(c,q==8?10:25)==(q==(advanced?8:7)),
                    "personal entry confused the two listeners "+q);
            }
        }
    }
    public static void main(String[] args)throws Exception{
        try{gson=Class.forName("com.google.gson.Gson").getConstructor().newInstance();}
        catch(ClassNotFoundException ignored){System.out.println("OARSMAN_SAVE no Gson");}
        impound();secondPier();release();deadline();verdict();shipyard();identity();branches();scorched();newFlag();migration();voices();
        System.out.println("OARSMAN_CHECKS_OK assertions="+checks+" saves="+saves+" endings="+endings+
            " home=0 bounty=40 word=8 trust=9 skipper=3 chief=14 deadline=28 coupon=28");
    }
}
