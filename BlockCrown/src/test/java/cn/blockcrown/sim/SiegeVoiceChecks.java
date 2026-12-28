package cn.blockcrown.sim;

import java.util.HashSet;

import static cn.blockcrown.sim.SiegeVoices.*;
import static cn.blockcrown.sim.SiegeVoices.Cue.*;

/** Battle-local delivery rules, including decisions to stay silent. */
public final class SiegeVoiceChecks {
    private static int n;
    private static final HashSet<String> heard=new HashSet<>();
    private static void check(boolean v,String why){n++;if(!v)throw new AssertionError(why);}
    private static void line(Line s,Cue event,String by,String expected){
        check(s!=null&&s.cue()==event&&by.equals(s.by())&&expected.equals(s.words()),event+" "+s);
        check(!s.words().contains("{")&&s.words().startsWith("“")&&s.words().endsWith("”"),"literal");
        heard.add(s.words().replace("东墙","西墙"));
    }
    private static String name(int actor){return ComradeLook.name(actor);}
    private static SiegeVoices field(Campaign c,boolean defending){return new SiegeVoices(c,defending,1);}
    private static void clock(Campaign c){
        for(int kit=0;kit<4;kit++)for(int gap=0;gap<=62;gap++){
            var v=field(c,false);
            var supplies=new SiegeCalls(c,false,1);
            var report=supplies.take(14,kit==0,kit==1?5:0,kit==2,kit==3?4:0,7);
            check(report!=null&&report.kit()==kit,"kit issuer");
            v.report(14,report);
            check(!v.ready(73)&&v.ready(74)&&v.count()==0,"shares cooldown");
            var hand=v.assist(14+gap);
            check((hand!=null)==(gap>=60)&&v.spent(HAND),"deadline "+gap);
            check(v.assist(400)==null,"late replay");
            check(v.count()==(gap>=60?1:0),"count");
        }
        var v=field(c,false);
        line(v.assist(0),HAND,"投石手",HELP);
        check(v.relief(59)==null&&v.relief(60)==null,"expired replacement");
        line(v.destroyed(60),DESTROYED,"工匠",LOST);
        line(v.ablaze(120,true,false),FIRE,"工匠",SAND);
        line(v.detour(180,0),DETOUR,name(0),OIL_SU);
        check(v.count()==4&&v.landing(240,1,false,false)==null&&v.count()==4,"cap");
        check(v.spent(LANDING),"first crest spent even at cap");
        line(field(c,true).relief(1),REPLACEMENT,"士兵",REINFORCE);
        line(field(c,true).assist(15),HAND,"投石手",HELP);
    }
    private static void climbing(Campaign c){
        for(int actor=-1;actor<3;actor++)for(int d:new int[]{-1,1}){
            var v=field(c,true);
            var special=switch(actor){case 0->TO_LADDER_SU;case 1->TO_LADDER_MAN;case 2->TO_LADDER_CHU;default->TO_LADDER;};
            line(v.guard(75,actor,d>0),GUARD,actor<0?"守军":name(actor),special.replace("{西墙}",d>0?"东墙":"西墙"));
            check(v.guard(151,actor,d<=0)==null,"repeat guard");
            line(v.landing(151,-1,false,true),LANDING,"守军",INTRUDER);
            check(v.landing(300,-1,false,true)==null,"second soldier");
        }
        for(int first=-1;first<3;first++)for(int hero=0;hero<=1;hero++){
            var a=field(c,false);
            check(a.guard(1,first,true)==null,"enemy guard");
            var result=a.landing(80,first,hero==1,false);
            if(first==1)line(result,LANDING,name(1),hero==1?WALL_BEHIND:WALL_FIRST);
            else check(result==null,"somebody else ascended");
            check(a.landing(170,1,true,true)==null,"late boast");
        }
        var d=field(c,true);
        check(d.landing(60,-1,false,false)==null&&d.landing(157,-1,false,true)==null,"no nearby witness");
        c.roll.cohort.status[1]=Cohort.WOUNDED;
        check(field(c,false).landing(4,1,true,false)==null,"injured climber");
        c.roll.cohort.status[1]=Cohort.READY;
    }
    private static void escape(Campaign c){
        for(int actor=-1;actor<3;actor++){
            String by=actor<0?"士兵":name(actor);
            var words=switch(actor){case 0->STONE_SU;case 1->STONE_MAN;case 2->STONE_CHU;default->STONE;};
            for(int mask=0;mask<8;mask++){
                var v=field(c,(mask&4)!=0);
                var sample=v.scatter(100,actor,(mask&1)!=0,(mask&2)!=0);
                if(mask==0)line(sample,SCATTER,by,words);
                else check(sample==null,"fatal, inside or enemy: "+mask);
                check(v.scatter(400,actor,false,false)==null,"late evasion");
                line(v.detour(400,actor),DETOUR,by,actor==0?OIL_SU:OIL);
                check(v.detour(500,actor)==null,"repeat oil warning");
            }
        }
        c.roll.cohort.status[0]=Cohort.DEAD;
        check(field(c,false).scatter(10,0,false,false)==null&&field(c,true).detour(10,0)==null,"dead voice");
        c.roll.cohort.status[0]=Cohort.READY;
    }
    private static void supplies(Campaign c){
        var stock=c.domain.siegeTrain;
        stock.stock(1,false);
        check(field(c,true).emptyBattery(200,true)==null,"automatic inventory");
        stock.spent(1);
        stock.stock(1,true);
        var d=field(c,true);
        stock.spent(1);
        line(d.emptyBattery(200,true),STONE_STOCK,name(2),STONES);
        check(d.emptyBattery(270,true)==null&&d.destroyed(300)==null,"spent credit");
        stock.stock(1);
        check(field(c,true).emptyBattery(50,false)==null,"dead clerk");
        check(field(c,false).emptyBattery(50,true)==null,"wrong side");
        var v=field(c,false);
        var a=new SiegeCalls(c,false,1);
        v.report(20,a.take(20,false,0,false,4,7));
        line(v.lastPot(88,true),POT_STOCK,name(0),POTS);
        check(v.lastPot(190,true)==null&&field(c,false).lastPot(90,true)==null,"no warning to recall");
        var absent=field(c,false);
        absent.report(20,new SiegeCalls(c,false,1).take(20,false,0,false,4,6));
        check(absent.lastPot(90,true)==null,"different speaker");
        for(int state=Cohort.WOUNDED;state<=Cohort.DEAD;state++){
            c.roll.cohort.status[2]=state;
            check(field(c,true).emptyBattery(50,true)==null,"absent clerk "+state);
        }
        c.roll.cohort.status[2]=Cohort.READY;
        line(field(c,true).ablaze(0,true,true),FIRE,"投石手",SAND_BATTERY);
        check(field(c,true).ablaze(10,true,false)==null&&field(c,true).ablaze(10,false,true)==null,
            "missing tender or sand");
        var no=field(c,false);
        check(no.ablaze(0,false,false)==null&&no.ablaze(100,true,true)==null,"not the first fire");
        c.tales.companion=0;c.tales.riders=1<<3;
        c.tales.links[0].phase=c.tales.links[3].phase=Tales.FRIEND;
        var smith=field(c,false);
        line(smith.ablaze(30,true,false),FIRE,Roadfolk.ALL[3].name(),SAND_SMITH);
        line(smith.destroyed(100),DESTROYED,Roadfolk.ALL[3].name(),SPLINTER);
    }
    public static void main(String[] args){
        Campaign c=Campaign.create(143748L);
        clock(c);climbing(c);escape(c);supplies(c);
        check(heard.size()==22,"unread words "+heard.size());
        System.out.println("SIEGE_VOICES_OK checks="+n+" lines="+heard.size()+" perField="+LIMIT+" gap="+GAP);
    }
}
