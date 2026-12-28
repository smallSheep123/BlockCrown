package cn.blockcrown.sim;

import java.util.*;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Relations.*;

/** Exercise exactly the offers, signatures and clock seen on the encounter screen. */
public final class DefenceParleyChecks {
    private static int checks,loads;
    private static void ok(boolean yes,String reason){checks++;if(!yes)throw new AssertionError(reason);}
    private static Campaign reload(Campaign c)throws Exception{
        try{
            Class<?> t=Class.forName("com.google.gson.Gson");
            Object gson=t.getConstructor().newInstance();
            String raw=(String)t.getMethod("toJson",Object.class).invoke(gson,c);
            var next=(Campaign)t.getMethod("fromJson",String.class,Class.class).invoke(gson,raw,Campaign.class);
            ok(next.relations.valid(next)&&next.company.parole.valid(next)&&next.compact.bulletins.valid(next),"save contents "+c.day());
            loads++;return next;
        }catch(ClassNotFoundException ignored){return c;}
    }
    private static Campaign camp(int hero,int i){
        var c=Campaign.create(143748);
        c.career.realm=CROWN;c.career.rank=7;
        var t=Realm.PLACES[i];c.setFoot(t.bx(),t.bz(),true);
        var p=lord(c,hero);var s=c.sites.get(i);
        for(var loc:c.sites)if(loc.faction==0){loc.faction=CROWN;loc.lord=HOLDER;}
        s.watch=new int[]{5,3,2,1};s.faction=CROWN;s.lord=HOLDER;
        c.domain.war(CROWN,p.faction,true);
        p.camp=i;p.x=s.x;p.y=s.y;p.count=14;p.readyAt=c.time+2*PER_HOUR;
        c.war.besieged(c,i,p.faction);
        c.audience.bonds[hero].trust=9;
        c.command("relieve",i,0);
        ok(c.defence()==i&&c.parties.get(c.encounter)==p,"defence "+hero+"/"+i);
        ok(Council.page(c,FIELD)==null&&c.relations.mayParley(c),"wrong address");
        return c;
    }
    static Stories.Option option(Campaign c,int id,int action){
        var s=Council.page(c,id);
        if(s!=null)for(var o:s.options())if((o.packet()&31)==action)return o;
        return null;
    }
    static int[] state(Campaign c){
        var s=c.sites.get(1);
        return new int[]{s.guards(),s.faction,c.here,c.battles,c.encounter,c.company.prisoners,c.gold,
            c.honour.value(c,0),c.honour.value(c,1),c.relations.debit,c.relations.wall.hours(c,c.here),c.time};
    }
    static void sign(Campaign c,int id,int action){
        var o=option(c,id,action);
        ok(o!=null&&o.available(),"blocked "+id+" "+action+" "+o);
        c.command("council",id,o.packet());
        int[] state=state(c);
        c.command("council",id,o.packet());
        ok(Arrays.equals(state,state(c)),"replayed "+id+" "+action);
    }
    static void friends()throws Exception{
        var voices=new HashSet<String>();
        for(int hero=0;hero<16;hero++){
            var c=camp(hero,1);var p=lord(c,hero);
            int ready=p.readyAt,watch=c.sites.get(1).guards(),food=c.war.supply[1],battle=c.battles;
            int threshold=c.relations.preference(c,hero,FRIEND)<0?9:6;
            c.audience.bonds[hero].trust=threshold-1;
            var f=Council.page(c,RAMPART);
            ok(f.speaker()==hero+8&&f.options().length==5&&f.lines()[0].contains(LORDS[hero]),"actor "+hero);
            voices.add(f.lines()[0]);
            ok(!option(c,RAMPART,1).available(),"low trust");
            c.audience.bonds[hero].trust=threshold;
            c=reload(c);p=lord(c,hero);sign(c,RAMPART,1);
            ok(c.chronicle.pages.get(0).answerRole==Chronicle.WITNESS,"comrade recorded as player choice");
            ok(c.relations.ties[hero].hail==c.day()+28&&p.camp==1&&p.readyAt==ready+PER_DAY,"one day delay");
            ok(c.encounter<0&&c.battles==battle&&c.sites.get(1).guards()==watch&&food==c.war.supply[1],"unchanged blockade");
            c=reload(c);p=lord(c,hero);
            ok(!c.domain.enemy(c,p)&&c.relations.wall.hours(c,1)==24,"local silence");
            ok(c.relations.wall.warning(c,1).contains("守信 −2 点"),"hidden breach");
            if(hero%2==0){
                int word=c.honour.value(c,Honour.WORD);
                c.command("relieve",1,0);
                ok(c.defence()==1&&!c.relations.mayParley(c)&&c.relations.wall.hours(c,1)==0,"explicit attack");
                ok(c.relations.wall.refusal().contains(LORDS[hero])&&c.relations.debit==2&&
                    c.honour.value(c,Honour.WORD)==word-2,"broken oath");
                c.command("relieve",1,0);ok(c.relations.debit==2,"double charge");
                reload(c);
            }else{
                c.time+=PER_DAY-1;ok(!c.domain.enemy(c,p)&&c.relations.wall.hours(c,1)==1,"last tick");
                c.time++;
                ok(c.domain.enemy(c,p)&&c.relations.wall.hours(c,1)==0,"expired");
                c.command("relieve",1,0);
                ok(c.defence()==1&&c.relations.debit==0&&!c.relations.mayParley(c),"no infinite truce");
                c.encounter=-1;c.war.besieged(c,1,p.faction);c.command("relieve",1,0);
                ok(c.relations.mayParley(c)&&!option(c,RAMPART,1).available(),"new siege old favour");
                p.camp=-1;
                ok(option(c,FIELD,6)!=null&&!option(c,FIELD,6).available(),"field cooldown");
            }
        }
        ok(voices.size()==16,"distinct captains");
    }
    private static void troopCount()throws Exception{
        for(int i:new int[]{0,1}){
            var c=camp(2,i);
            c.troops=new int[]{8,0,0,0}; // player, eight men, eleven guards: twenty
            ok(option(c,RAMPART,3).label().equals(c.sites.get(i).town?LandingWords.ASK[2]:LandingWords.VILLAGE),"location");
            var stale=option(c,RAMPART,3);
            c.troops[0]++;
            c.command("council",RAMPART,stale.packet());
            ok(c.defence()==i,"army stale");
            sign(c,RAMPART,3);ok(c.encounter<0&&c.relations.wall.hours(c,i)==24,"exactly 1.5");
            c=camp(2,i);c.troops=new int[]{8,0,0,0};sign(c,RAMPART,3);c=reload(c);
            ok(!c.relations.mayParley(c)&&c.defence()==i&&c.relations.wall.refusal().contains(LORDS[2]),"failed show");
        }
        var c=camp(2,1);c.troops=new int[]{9,0,0,0};
        Party p=lord(c,2),q=lord(c,3);
        var n=c.war.nations[p.faction];
        n.target=1;n.general=2;n.wing=3;n.food=100;n.policy=WarCouncil.SIEGE;
        q.intent=Strategy.STORM;q.x=p.x;q.y=p.y;q.destination=1;q.path.clear();q.count=6;
        ok(c.enemyWing()==q&&c.opposition()==20,"two wings");
        ok(option(c,RAMPART,3).hint().contains("30"),"count both wings");
        sign(c,RAMPART,1);ok(!c.domain.enemy(c,p)&&!c.domain.enemy(c,q),"both sides of camp wait");
        WarCouncil.recall(c,p);ok(c.relations.wall.hours(c,1)==0,"expired camp");
    }
    static void prisoners()throws Exception{
        var c=camp(2,1);var a=c.company.parole;
        int t=trust(c,2);
        a.append(c,3,1,2,"another banner",false);c.company.prisoners=3;
        ok(!option(c,RAMPART,2).available(),"not their prisoners");
        a.append(c,3,1,1,"our enemy",false);c.company.prisoners+=3;
        ok(!option(c,RAMPART,2).label().equals(Homecoming.OLD_ESCORT),"confirmed names lost their banner");
        var list=a.entries();
        c=reload(c);sign(c,RAMPART,2);
        ok(c.company.prisoners==3&&c.company.parole.entries().equals(list.subList(0,3)),"wrong roster names");
        ok(trust(c,2)==t+1&&c.relations.ties[2].hail==0&&c.encounter<0,"exact price");
        c=camp(2,1);c.company.prisoners=3;
        ok(option(c,RAMPART,2).label().equals("我这儿押着三个人，问是谁的兵，一个也不肯说。你来认认，认得就领回去，今天别打。")&&
           option(c,RAMPART,2).hint().equals("交还 3 名俘虏，缓攻一日，交情 +1 点"),"unknown escort voice or terms");
        sign(c,RAMPART,2);ok(c.company.prisoners==0&&c.company.parole.valid(c),"imported escort");
        c=camp(2,1);c.company.prisoners=3;
        var old=option(c,RAMPART,2);int hail=option(c,RAMPART,1).packet();
        c.household.pair=0;c.household.people[0].state=Household.MARRIED;c.household.marriage=1;
        c.household.held=1;c.household.bail=c.day()+28;
        c.roll.cohort.status[0]=c.roll.cohort.status[1]=Cohort.CAPTURED;
        c.roll.cohort.until[0]=c.roll.cohort.until[1]=c.day()+28;
        c.troops[c.roll.cohort.role[0]]--;c.troops[c.roll.cohort.role[1]]--;
        var warning=option(c,RAMPART,2);
        ok(warning.hint().contains("营救亲友尚需 5 名")&&warning.packet()!=old.packet(),"pending ransoms");
        ok(option(c,RAMPART,1).packet()==hail,"new rescue closed unrelated friendship offer");
        c.command("council",RAMPART,old.packet());
        ok(c.defence()==1&&c.company.prisoners==3,"old terms consumed a new reserve");
        c=reload(c);sign(c,RAMPART,2);
        ok(c.company.exchangeNeed(c)==5&&c.company.prisoners==0&&c.household.held==1&&
            c.roll.status(0)==Cohort.CAPTURED&&c.roll.status(1)==Cohort.CAPTURED,"released a named captive");
        ok(!option(c,732,11).available()&&!option(c,350,2).available(),"spent escort remained available");

        c=camp(2,1);c.company.prisoners=3;old=option(c,RAMPART,2);
        c.domain.war(CROWN,2,true);lord(c,2).faction=2;
        ok(option(c,RAMPART,2).packet()!=old.packet(),"new banner inherited old terms");
        c.command("council",RAMPART,old.packet());
        ok(c.defence()==1&&c.company.prisoners==3,"changed attacker used an old pledge");
        c.audience.bonds[2].trust=20;
        ok(!option(c,RAMPART,2).hint().contains("交情 +1"),"trust cap preview");
        sign(c,RAMPART,2);
        ok(trust(c,2)==20&&!c.message.contains("交情 +1"),"trust cap receipt");
        lord(c,2).faction=1;
        ok(c.relations.wall.hours(c,1)==0,"stay transferred to another banner");
    }
    static void occupation()throws Exception{
        var c=camp(2,1);
        var site=c.sites.get(1);var p=lord(c,2);
        int wall=site.wall,n=site.guards(),before=0,old=p.count,care=c.honour.value(c,Honour.CARE),battles=c.battles;
        for(Site s:c.sites)if(s!=site&&s.faction==CROWN){
            s.watch=new int[]{c.guardLimit(s)-3,0,0,0};before+=s.guards();
        }
        int army=c.count();
        sign(c,RAMPART,4);
        ok(site.faction==p.faction&&site.lord==2&&p.count+site.guards()==old&&site.guards()>0&&site.wall==wall,"physical handoff");
        ok(c.encounter<0&&c.battles==battles&&c.here!=1&&p.camp<0&&c.honour.value(c,Honour.CARE)==care+1&&c.count()==army,"no battle");
        int after=0;
        for(Site s:c.sites)if(s.faction==CROWN){after+=s.guards();ok(c.guardLimit(s)>=s.guards(),"room cap");}
        ok(after-before==n,"garrison spillover "+(after-before)+"/"+n);
        c=reload(c);
        var receipt=c.chronicle.pages.get(0);
        ok(receipt.answerRole==Chronicle.RESULT&&receipt.answer.contains("守军转驻 "+n+" 人")
            &&!receipt.answer.contains("\n")&&receipt.detail.contains("\n"),"surrender receipt mixed with witness");
        c.domain.conquer(c,1,CROWN,HOLDER,3);
        ok(Dispatches.of(c).street(c,1,0).equals(LandingWords.RETURNING[4]),"a family remembers release");
        c=camp(2,1);c.career.attached=1;ok(Council.page(c,RAMPART)==null,"attached");
        c.career.attached=-1;c.career.rank=1;c.sites.get(1).lord=-1;
        ok(Council.page(c,RAMPART)==null,"low rank");
        c.career.rank=3;ok(!option(c,RAMPART,4).available(),"not personal");
        c.audience.bonds[2].trust=-6;
        ok(Council.page(c,RAMPART).options().length==0,"feud");
        c.audience.bonds[2].trust=1;
        sign(c,RAMPART,5);
        ok(c.defence()==1&&!c.relations.mayParley(c),"walk away");
    }
    public static void main(String[] args)throws Exception{
        friends();troopCount();prisoners();occupation();
        System.out.println("DEFENCE_PARLEY_OK checks="+checks+" saves="+loads+" captains=16 cost=true withdrawal=true");
    }
}
