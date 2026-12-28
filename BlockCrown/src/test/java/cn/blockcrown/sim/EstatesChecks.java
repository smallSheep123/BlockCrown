package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** Isolate the political choices from campaign movement without bypassing
 * eligibility, the council packet or the underlying army/settlement ledgers. */
public final class EstatesChecks {
    private EstatesChecks(){}
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static Campaign fresh(){
        Campaign c=Campaign.create(143748);at(c,0);return c;
    }
    private static void at(Campaign c,int id){
        var s=c.sites.get(id);
        c.here=id;c.x=s.x;c.y=s.y;
    }
    private static void advance(Campaign c,int days){
        c.time+=days*PER_DAY;c.war.lastWeek=week(c);c.compact.day(c);c.compact.estates.day(c);
    }
    private static int packet(Campaign c,int side,int action){
        var page=Council.page(c,600+side);
        check(page!=null,"missing estate page "+side);
        for(var option:page.options())if((option.packet()&31)==action)return option.packet();
        throw new AssertionError("missing reply "+action);
    }
    private static void mediation(){
        var c=fresh();var e=c.compact.estates;
        at(c,16);c.career.rank=3;c.career.realm=2;
        c.audience.bonds[4].trust=c.audience.bonds[5].trust=10;
        c.gold=S-1;
        var n=c.war.nations[2];n.food=20;n.discord=86;
        e.week(c);
        check(e.attention(c)&&e.split(c,2),"general seat");
        int token=packet(c,2,1);
        Council.choose(c,602,token);check(n.discord==86&&c.gold==S-1,"insufficient silver");
        c.gold=S;at(c,0);Council.choose(c,602,token);check(c.gold==S,"out of range");
        at(c,16);Council.choose(c,602,token);Council.choose(c,602,token);
        check(c.gold==0&&n.food==30&&n.discord==56&&!e.attention(c),"mediation once");
        advance(c,55);check(!e.acted(2),"early reconsideration");
        advance(c,1);check(e.acted(2)&&n.discord==56&&!e.split(c,2),"eight-week reconsideration");
        n.discord=99;e.week(c);check(!e.attention(c),"no second trigger");
    }
    private static void visibleTrust(){
        for(int action:new int[]{2,3}){
            Campaign c=fresh();at(c,16);c.career.realm=2;c.career.rank=3;
            c.war.nations[2].discord=86;c.war.nations[2].food=80;
            c.compact.estates.week(c);
            var ruler=c.audience.bonds[4];var general=c.audience.bonds[5];
            ruler.trust=9;general.trust=10;
            var page=Council.page(c,602);
            check(page!=null&&java.util.Arrays.asList(page.lines()).containsAll(java.util.List.of(
                BookRows.line("与"+LORDS[4]+"的交情","9 点"),BookRows.line("与"+LORDS[5]+"的交情","10 点")))&&
                page.options()[0].blocked().equals("双方交情各需 10 点"),"estate ruler trust scale");
            ruler.trust=10;general.trust=9;
            check(Council.page(c,602).options()[0].blocked().equals("双方交情各需 10 点"),"estate general trust scale");
            general.trust=10;page=Council.page(c,602);
            check(page.options()[0].available()&&page.options()[1].hint().equals("统治者交情 +3 点，将军交情 −6 点")&&
                page.options()[2].hint().equals("将军交情 +3 点，统治者交情 −6 点"),"support terms differ from trust scale");
            c.command("council",602,packet(c,2,action));
            check(ruler.trust==(action==2?13:4)&&general.trust==(action==3?13:4),"support consequences "+action);
        }
    }
    private static void court() throws ReflectiveOperationException {
        Campaign c=fresh();var e=c.compact.estates;at(c,12);
        var n=c.war.nations[0];n.discord=82;n.authority=50;
        c.renown=60;e.week(c);
        check(c.war.recruitPercent(c,12)==0,"closed gate supplies");
        int token=packet(c,0,3);
        Council.choose(c,600,token);Council.choose(c,600,token);
        check(n.ruler==1&&n.authority==50&&n.discord==20,"temporary support adjustment");
        check(c.audience.bonds[1].trust==3&&c.audience.bonds[0].trust==-6,"support once");
        check(c.war.recruitPercent(c,12)>0,"gate reopened");
        c=fresh();e=c.compact.estates;n=c.war.nations[0];n.discord=90;
        int men=lord(c,1).count,count=c.parties.size();
        e.week(c);check(c.compact.absent(c,1)&&lord(c,1).count==0,"demobilized general");
        advance(c,111);check(c.parties.size()==count,"deputy too soon");
        advance(c,1);advance(c,1);
        var deputy=c.parties.get(count);
        check(c.parties.size()==count+1&&deputy.hero==-1&&deputy.kind==2&&deputy.count==men
            &&WarPlans.officer(c,deputy)==WarPlans.DEPUTY&&e.valid(c),"one anonymous successor");
        int armed=c.war.armed(c,0),gold=c.war.nations[CROWN].treasury;
        deputy.camp=8;deputy.destination=8;
        e.inherit(c,0,CROWN);e.inherit(c,0,CROWN);advance(c,113);
        check(deputy.faction==CROWN&&deputy.camp<0&&deputy.destination<0&&c.parties.size()==count+1&&
            c.war.armed(c,0)==armed-men&&c.war.armed(c,CROWN)==men&&c.war.nations[CROWN].treasury==gold&&
            WarPlans.officer(c,deputy)==WarPlans.DEPUTY&&e.valid(c),"deputy transfers in place without free troops");
        c=fresh();e=c.compact.estates;n=c.war.nations[0];n.authority=10;n.discord=90;
        var field=Stories.class.getDeclaredField("ledger");field.setAccessible(true);
        var chapters=(Stories.Progress[])field.get(c.stories);
        chapters[9]=new Stories.Progress();chapters[9].completed=3;
        e.week(c);check(n.ruler==0&&!e.split(c,0),"personal act takes precedence");
        c=fresh();e=c.compact.estates;n=c.war.nations[1];n.wear=60;e.week(c);
        n.discord=91;advance(c,1);check(n.discord==50&&e.acted(1),"joint government limit");
        c=fresh();e=c.compact.estates;n=c.war.nations[1];n.wear=60;
        c.war.clash(c,lord(c,6),lord(c,2),0,12);e.week(c);
        check(n.ruler==2&&n.wear==50,"recent field loss");
        c=fresh();e=c.compact.estates;n=c.war.nations[3];n.authority=30;
        int former=lord(c,6).count,serving=lord(c,7).count;
        c.compact.detain(c,7,1,7);c.war.besieged(c,15,1);e.week(c);
        check(!e.acted(3)&&n.ruler==6,"captive postponement");
        advance(c,7);e.week(c);check(n.ruler==7&&c.compact.absent(c,6),"succession on return");
        c.domain.commander(c,lord(c,7));
        c.compact.detain(c,7,1,120);
        int parties=c.parties.size();
        c.domain.siege=15;advance(c,112);
        check(c.parties.size()==parties,"no deputy mustered in a besieged capital");
        c.domain.siege=-1;advance(c,1);
        check(c.parties.size()==parties+1&&c.parties.get(parties).count==former,
            "the new ruler's captivity must not change which office was vacated");
        advance(c,7);c.domain.commander(c,lord(c,7));
        check(lord(c,7).count==serving&&c.parties.size()==parties+1,"released company restored intact");
    }
    private static Stories.Progress chapter(Campaign c,int key) throws ReflectiveOperationException {
        var field=Stories.class.getDeclaredField("ledger");field.setAccessible(true);
        var chapters=(Stories.Progress[])field.get(c.stories);
        return chapters[key]=new Stories.Progress();
    }
    private static void regency() throws ReflectiveOperationException {
        for(boolean known:new boolean[]{false,true}){
            Campaign c=fresh();
            if(known)chapter(c,21).completed=2;
            int minimum=known?55:65;
            var n=c.war.nations[6];n.authority=minimum;n.discord=40;
            var e=c.compact.estates;
            c.time=16*7*PER_DAY-1;e.week(c);
            check(week(c)==16&&!e.acted(6),"premature return of seal");
            c.time++;n.authority--;e.week(c);
            check(week(c)==17&&!e.acted(6),"authority threshold");
            n.authority++;e.week(c);
            check(e.sealReturned()&&n.authority==minimum+10&&n.discord==20,"seal not returned");
            check(!e.secede(c,10)&&c.sites.get(36).faction==6,"duplicate claim to the seal");
            e.week(c);check(n.authority==minimum+10&&n.discord==20,"return paid twice");
        }
        // A third act already accepted takes precedence for exactly fourteen
        // days, even when a council would have resolved out of sight.
        for(boolean fulfilled:new boolean[]{false,true}){
            Campaign c=fresh();var e=c.compact.estates;
            var p=chapter(c,20);
            c.time=16*7*PER_DAY+60;p.completed=2;p.pending=1;p.started=c.time;
            c.war.nations[6].authority=65;e.week(c);
            check(!e.acted(6)&&!e.sealReturned(),"commission eclipsed");
            advance(c,13);check(!e.acted(6),"fortnight incomplete");
            if(fulfilled){p.completed=3;p.pending=0;}
            advance(c,1);
            check(e.acted(6)&&e.sealReturned()!=fulfilled,"domestic outcome overwrote chapter or never resumed");
        }
    }
    private static void winter(){
        var c=fresh();var e=c.compact.estates;var n=c.war.nations[4];
        n.food=0;n.starving=2;n.wear=65;
        c.war.peace(c,4,5,112);e.week(c);
        check(e.acted(4)&&n.food==30&&c.fronts.ninth&&!c.war.snowRoad&&!c.domain.hostile(4,5),"truce respected");
        c=fresh();e=c.compact.estates;n=c.war.nations[4];
        n.food=0;n.starving=2;n.wear=20;c.war.peace(c,4,5,112);c.fronts.ninth=true;
        e.week(c);check(!e.acted(4)&&n.wear==28,"one winter review pending");
        advance(c,28);advance(c,28);
        check(n.food==0&&e.acted(4)&&e.outcome(4)==2&&c.fronts.ninth,"existing granary paid again");
        c=fresh();e=c.compact.estates;n=c.war.nations[4];n.food=0;n.starving=2;n.treasury=0;n.wear=20;
        e.week(c);
        check(c.war.snowRoad&&(WarRoutes.links(c,28)&(1L<<34))!=0&&n.target==34,"emergency road and order");
        check((WarRoutes.links(fresh(),28)&(1L<<34))==0,"temporary route leaked between campaigns");
        check(c.sites.get(34).faction==5,"ownership cannot precede battle");
        c.domain.conquer(c,34,4,8,2);
        check(e.acted(4)&&!c.war.snowRoad&&n.food>=20&&n.wear==23,"real occupation resolves winter");
        c.war.palms(true);check((WarRoutes.links(c,39)&(1L<<35))!=0,"palm road");
        c.war.palms(false);check((WarRoutes.links(c,35)&(1L<<39))==0,"palm road ended");
    }
    private static void treasury(){
        var c=fresh();var e=c.compact.estates;var n=c.war.nations[5];n.treasury=0;e.week(c);
        advance(c,27);check(c.compact.budgetFrozen(c,5)&&!e.acted(5),"four-week freeze");
        at(c,30);c.gold=3*S;int token=packet(c,5,5);
        Council.choose(c,605,token);Council.choose(c,605,token);
        check(c.gold==0&&e.indemnity()&&!c.compact.budgetFrozen(c,5),"single advance");
        c=fresh();e=c.compact.estates;n=c.war.nations[5];n.treasury=0;n.authority=35;e.week(c);
        advance(c,28);check(e.acted(5)&&n.ruler==-1&&n.treasury==2*S,"guild regency");
        c=fresh();e=c.compact.estates;n=c.war.nations[6];n.authority=40;n.discord=90;n.treasury=S;
        int soldiers=c.sites.get(36).guards();
        e.week(c);check(e.neutral(c,36)&&!c.domain.canAttack(c,36)&&c.war.recruitPercent(c,36)==0,"neutral pass");
        advance(c,56);
        check(!e.neutral(c,36)&&c.sites.get(36).guards()==soldiers&&c.war.recruitPercent(c,36)>0,"neutral expiry");
        c=fresh();e=c.compact.estates;n=c.war.nations[6];n.discord=90;n.authority=25;n.treasury=3*S;
        c.renown=60;at(c,36);e.week(c);Council.choose(c,606,packet(c,6,3));
        check(n.treasury==3*S&&n.discord==50&&n.authority==25&&!e.neutral(c,36),"voluntary return");
        c=fresh();e=c.compact.estates;n=c.war.nations[7];n.authority=45;n.lostSites=2;
        int armed=c.war.armed(c,7);e.week(c);
        check(n.ruler==15&&c.war.armed(c,7)==armed-armed*15/100,"clan succession");
    }
    private static Campaign reload(Campaign c,boolean legacy)throws ReflectiveOperationException{
        Class<?> type;
        try{type=Class.forName("com.google.gson.Gson");}catch(ClassNotFoundException e){return c;}
        var gson=type.getConstructor().newInstance();
        String json=(String)type.getMethod("toJson",Object.class).invoke(gson,c);
        if(legacy)json=json.replaceFirst("\"amberFoe\":-1,","").replaceFirst(",\"sealResolved\":false","");
        Campaign copy=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
        check(copy.war.valid(copy)&&copy.compact.valid(copy)&&copy.fronts.valid(copy)&&copy.mission.valid(copy)&&
            copy.stories.valid(copy)&&copy.roll.valid(copy),"verified save after change of banner");
        return copy;
    }
    private static void uprising()throws ReflectiveOperationException{
        Campaign c=reload(fresh(),true);
        check(!c.domain.hostile(6,AMBER)&&c.domain.enemies.length==9&&c.war.nations.length==9,"legacy ledger");
        at(c,37);var e=c.compact.estates;
        var gate=c.sites.get(AMBER_GATE);
        int[] watch=gate.watch.clone(),stock=gate.stock.clone(),wars=c.domain.enemies.clone();
        int wall=gate.wall,parties=c.parties.size(),id=c.parties.indexOf(lord(c,12)),votes=c.compact.congress.assembly.delegates(c);
        var wagon=c.parties.stream().filter(p->p.kind==0&&p.faction==6).findFirst().orElseThrow();
        wagon.destination=wagon.origin=AMBER_GATE;wagon.freight=8;wagon.good=0;
        check(e.secede(c,4),"seizure of the seal");
        check(!e.secede(c,20)&&c.parties.size()==parties&&lord(c,12)==c.parties.get(id)&&lord(c,12).count==4&&
            lord(c,12).faction==AMBER&&lord(c,12).destination==AMBER_GATE&&!lord(c,12).path.isEmpty(),"real survivors and stable party index");
        check(gate.lord==12&&gate.faction==AMBER&&gate.wall==wall&&Arrays.equals(stock,gate.stock)&&Arrays.equals(watch,gate.watch)&&
            c.domain.lands(c,6)==5&&c.domain.lands(c,AMBER)==1&&c.domain.lands(c,CROWN)==0,"only the banner changes");
        check(c.domain.hostile(6,AMBER)&&c.domain.hostile(AMBER,6)&&!c.domain.hostile(AMBER,CROWN)&&
            Arrays.equals(wars,c.domain.enemies)&&votes==c.compact.congress.assembly.delegates(c)&&
            c.war.armed(c,AMBER)==4&&!c.war.declare(c,AMBER,0),"local war only");
        check(wagon.freight==8&&wagon.destination!=AMBER_GATE&&wagon.origin!=AMBER_GATE,"existing convoy rerouted intact");
        check(c.compact.bulletins.latest(c,6).contains("琥珀关")||c.war.nations[6].target==AMBER_GATE,"notice or muster");
        at(c,AMBER_GATE);c.command("oath",0,0);c.career.enlist(c);
        check(c.career.realm==FREE&&!c.career.canJoin(c,id)&&TradeGuide.open(c,AMBER_GATE),"a civilian cannot take a rebel oath");
        c.career.realm=6;c.career.rank=3;
        check(!TradeGuide.open(c,AMBER_GATE)&&!c.career.canJoin(c,id)&&c.domain.enemy(c,lord(c,12))&&
            c.domain.canAttack(c,AMBER_GATE),"court soldiers can engage both the army and keep");
        c=reload(c,false);
        c.war.nations[6].treasury=1000;WarEconomy.collect(c,AMBER_GATE,100);
        check(c.war.nations[6].treasury==1000&&WarEconomy.levy(c,c.sites.get(AMBER_GATE),AMBER_GATE,5)==0,
            "no old tax or new royal levy");
        c.time=12*7*PER_DAY+60;
        for(int tab=0;tab<5;tab++)for(var entry:Council.entries(c,tab))Council.page(c,entry.id());
        check(Council.page(c,620)!=null&&Council.page(c,620).options().length==0,"winter cannot debit a nonexistent treasury");
        c=reload(c,false);e=c.compact.estates;
        c.sites.get(3).faction=AMBER;check(!e.valid(c),"forbidden extra rebel site");
        c=fresh();c.war.cede(c,AMBER_GATE,5);
        int count=c.sites.get(AMBER_GATE).guards();
        check(!c.compact.estates.secede(c,3)&&c.compact.absent(c,12)&&c.compact.detained(12)==Compact.EXILE&&
            !c.domain.hostile(6,AMBER)&&c.sites.get(AMBER_GATE).guards()==count&&c.sites.get(AMBER_GATE).faction==5,"foreign gate sends the regent to exile");
        reload(c,false);
    }
    private static void restoration()throws ReflectiveOperationException{
        for(int realm:new int[]{6,FREE}){
            Campaign c=fresh();c.career.realm=realm;c.career.rank=realm==FREE?0:5;
            c.troops=new int[]{0,20,20,20};c.renown=100;
            if(realm==6){
                at(c,AMBER_GATE);c.command("enrol",c.parties.indexOf(lord(c,12)),0);
                check(c.career.attached>=0,"serving the old commander");
            }
            check(c.compact.estates.secede(c,4)&&c.career.attached<0,"defecting lord cannot take the player along");
            if(realm==6){
                at(c,37);c.meet(c.parties.indexOf(lord(c,12)));
                check(c.encounter>=0&&c.parties.get(c.encounter).faction==AMBER,"rebel field force can be fought");
                c=reload(c,false);c.command("auto",0,0);
                check(lord(c,12).count==0&&c.domain.hostile(6,AMBER)&&c.sites.get(AMBER_GATE).faction==AMBER,"field victory does not grant the town");
            }
            at(c,AMBER_GATE);c.command("invest",0,0);c.command("storm",0,0);
            check(c.encounter>=0&&c.parties.get(c.encounter).kind==GATE&&c.parties.get(c.encounter).faction==AMBER,
                "normal assault against the actual garrison");
            c=reload(c,false);
            if(realm==FREE)c.finishBattle(true,new int[4],1,0,null,new FieldDeeds(0,0,0,0,-1,-1));
            else c.command("auto",0,0);
            c=reload(c,false);
            check(c.sites.get(AMBER_GATE).faction==(realm==FREE?CROWN:6)&&c.sites.get(AMBER_GATE).lord==HOLDER&&
                !c.domain.hostile(6,AMBER)&&c.domain.lands(c,AMBER)==0&&c.war.unsettled(AMBER_GATE)&&
                c.compact.absent(c,12)&&!c.compact.estates.secede(c,7),"real conquest ends the revolt permanently");
            check(c.war.after(c,AMBER_GATE,1)&&!c.war.unsettled(AMBER_GATE),"regular occupation settlement");
            reload(c,false);
        }
    }
    private static void march()throws ReflectiveOperationException{
        Campaign c=fresh();check(c.compact.estates.secede(c,4),"regent takes the road");
        c.gold=80000;c.cargo[0]=4000;c.command("speed",4,0);
        boolean arrived=false,contact=false,camp=false;
        for(int tick=0;tick<90*PER_DAY&&c.sites.get(AMBER_GATE).faction==AMBER;tick++){
            if(c.paused)c.command("wait",24,0);
            c.tick();
            var gate=c.sites.get(AMBER_GATE);var column=lord(c,12);
            if(!arrived&&column.x==gate.x&&column.y==gate.y){
                check(column.count==4,"survivors reach the gate");
                arrived=true;c=reload(c,false);
            }
            if(arrived&&column.count==0)contact=true;
            if(!camp&&c.domain.besieger(c,AMBER_GATE)>=0){camp=true;c=reload(c,false);}
        }
        check(arrived&&contact&&camp&&c.sites.get(AMBER_GATE).faction==6&&c.sites.get(AMBER_GATE).lord==13&&
            !c.domain.hostile(6,AMBER),"royal army musters, fights, besieges and retakes the gate without the player");
        int day=c.day();reload(c,false);
        System.out.println("AMBER 143748 · royal recovery day "+day+", no player intervention");
    }
    public static void main(String[] args) throws ReflectiveOperationException {
        mediation();visibleTrust();court();regency();winter();treasury();uprising();restoration();march();
        System.out.println("ESTATES eight countries, mediation, succession, conditional supply roads, amber revolt and delayed decisions passed");
    }
}
