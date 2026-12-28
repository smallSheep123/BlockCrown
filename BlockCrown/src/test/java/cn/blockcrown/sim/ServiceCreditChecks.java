package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.MusterRoll.*;
import static cn.blockcrown.sim.ServiceSteps.*;
import java.util.Arrays;

/** Active and historical military credit. The ordinary field callback and
 * the public council commands are the only paths exercised by these checks. */
public final class ServiceCreditChecks {
    private static int checks,loads;
    private static final FieldDeeds PRESENT=new FieldDeeds(0,0,0,0,-1,-1);
    private static void test(boolean ok,String label){checks++;if(!ok)throw new AssertionError(label);}
    private static Campaign reload(Campaign c){
        test(c.roster.valid(c)&&c.roll.valid(c)&&c.fieldRecord.valid(),"invalid state");
        try{
            Class<?> type=Class.forName("com.google.gson.Gson");
            var gson=type.getConstructor().newInstance();
            String data=(String)type.getMethod("toJson",Object.class).invoke(gson,c);
            var d=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,data,Campaign.class);
            test(d.roster.valid(d)&&d.roll.valid(d)&&d.fieldRecord.valid(),"invalid reread");
            test(data.equals(type.getMethod("toJson",Object.class).invoke(gson,d)),"save drift");
            loads++;return d;
        }catch(ClassNotFoundException missing){return c;}
        catch(ReflectiveOperationException fault){throw new AssertionError(fault);}
    }
    private static Campaign recruit(){
        var c=Campaign.create(143748);
        enrol(c);return c;
    }
    private static void arrive(Campaign c){
        c.command("patrol",0,0);
        for(int i=0;i<2400&&!c.paused&&c.encounter<0;i++)c.tick();
        test(c.encounter>=0&&c.encounter==c.career.duty,"patrol was not reached");
    }
    private static void emptyWithdrawal(){
        var c=recruit();c.command("speed",4,0);
        for(int repeat=0;repeat<3;repeat++){
            arrive(c);
            c.roster.field(new int[]{1,2,3},new int[0],new int[3]);
            c.roll.fieldLoss(0);
            c.finishBattle(false,new int[4],0,0,null,PRESENT,true);
            test(c.roll.battles==0&&c.battles==repeat+1&&c.career.personalKills==0,"retreat counted as battle");
            test(c.fieldRecord.roll().size()==3&&c.fieldRecord.title().equals("撤军"),"omitted receipt");
            for(var m:c.roster.people(c))test(m.fights==0&&m.together==0&&m.lastBattle==0&&
                !Lineup.eligible(m,Lineup.FOOT),"immediate withdrawal trained a captain");
            c=reload(c);
        }
        test(!c.roll.rollPending()&&c.gold<200,"free retreat or false roll call");
        c.command("lineup",1,c.lineup.ticket(Lineup.FOOT,Lineup.HOLD));
        test(!c.lineup.active(),"commission by withdrawal");
        // A later automatic victory still gives one real battle and no kills.
        arrive(c);c.command("auto",0,0);
        test(c.roll.battles==1&&c.roll.rollPending()&&c.roster.get(c,1).fights==1&&
            c.career.personalKills==0&&!c.fieldRecord.personal(),"retreat leaked across engagement");
    }
    private static void score(){
        for(int result=0;result<3;result++){
            boolean win=result==2,retire=result==0;
            var c=recruit();c.roster.recruit(c,1,2,0,"征兵");
            var soldier=c.roster.get(c,4);soldier.fights=soldier.together=2;
            var foe=Dominion.lord(c,4);foe.count=16;foe.camp=-1;
            c.intercept(c.parties.indexOf(foe));
            c.roster.field(new int[]{1,4,5},new int[]{5},new int[]{0,2,1});
            var walls=new Campaign.WallReport(new int[4],0,6,false);
            c.finishBattle(win,new int[]{0,1,0,0},3,0,walls,PRESENT,retire);
            int expected=retire?2:3,merit=c.career.merit;
            test(c.career.personalKills==3&&c.fieldRecord.kills()==3,"personal score");
            test(c.roster.get(c,4).fights==expected&&c.roster.get(c,4).kills==2&&
                c.roster.get(c,4).together==expected,"career grade or score");
            test(Lineup.eligible(c.roster.get(c,4),Lineup.FOOT)==!retire,"commission threshold");
            test((merit>0)==win,"loss granted military merit");
            test(c.fieldRecord.roll().size()==3&&c.fieldRecord.roll().stream().noneMatch(m->m.id()==2||m.id()==3),
                "missing deployment or absent troop");
            var row=c.fieldRecord.roll().stream().filter(m->m.id()==4).findFirst().orElseThrow();
            test(row.kills()==2&&row.gradeBefore()==0&&row.gradeAfter()==(retire?0:1),"misleading grade change");
            test(c.roster.get(c,5).fights==1&&c.roster.get(c,5).kills==1&&
                c.roster.get(c,5).status==(win?Roster.WOUNDED:Roster.DEAD),"lost final battle");
            c=reload(c);c.finishBattle(win,new int[4],3,0,walls,PRESENT,retire);
            test(c.career.personalKills==3&&c.career.merit==merit&&c.roster.get(c,4).fights==expected,"duplicate score");
        }
        var c=recruit();arrive(c);
        c.finishBattle(false,new int[]{1,0,0,0},0,0,null,PRESENT,true);
        test(c.fieldRecord.roll().size()==3&&c.fieldRecord.wounded()==1&&
            c.roster.people(c).stream().allMatch(m->m.fights==0&&m.together==0),"legacy casualty path");
    }
    private static void watch(){
        for(int kind=0;kind<2;kind++){
            var c=recruit();var site=c.sites.get(0);
            c.career.rank=6;site.lord=Dominion.HOLDER;
            c.roster.recruit(c,1,2,0,"征兵");site.watch=new int[]{4,0,2,0};
            c.command("post",4,1);c.command("post",5,1);
            var enemy=Dominion.lord(c,4);enemy.camp=0;enemy.count=14;enemy.x=c.x;enemy.y=c.y;
            c.command("relieve",0,0);test(c.defence()==0&&site.watch[1]==2,"relief");
            if(kind==1)c.roster.field(new int[]{1,2,3,4,5},new int[]{4},new int[]{0,0,0,1,2});
            c.finishBattle(false,new int[4],0,0,new Campaign.WallReport(new int[]{0,1,0,0},0,3,false),PRESENT,true);
            test(c.roster.station(c,0).size()==1&&site.watch[1]==1,"watch charge");
            var remaining=c.roster.station(c,0).get(0);
            test(remaining.fights==0&&remaining.kills==kind*2,"watch practice from withdrawal");
            var dead=c.roster.history(c).stream().filter(m->m.status==Roster.DEAD).findFirst().orElseThrow();
            test(dead.fights==1&&dead.kills==kind,"fallen guard erased");
            reload(c);
        }
    }
    private static Campaign tactical(){
        var c=recruit();
        for(int i=0;i<12;i++){
            int slot=c.parties.size();
            c.parties.add(new Campaign.Party("逃兵团",Dominion.SORTIE,-1,6,0,c.sites.get(0)));
            c.intercept(slot);c.finishBattle(true,new int[4]);
            if(i==0)pick(c,ROLL,2);
            if(i==2)pick(c,REAR,3);
            if(i==5)pick(c,SHARE,1);
        }
        test(c.career.rank==3&&c.stories.militaryOrder(c,1,2,true),"prior order");
        test(choice(c,ORDERS,2).hint().contains("下一战士气 +5"),"missing alternate command");
        c.morale=70;return c;
    }
    private static void intercept(Campaign c){
        int i=c.parties.size();
        c.parties.add(new Campaign.Party("逃兵团",Dominion.SORTIE,-1,6,0,c.sites.get(0)));
        c.intercept(i);
    }
    private static void time(){
        for(int elapsed:new int[]{0,1,PER_DAY-1,PER_DAY,PER_DAY+1}){
            var c=tactical();int at=c.time;
            pick(c,ORDERS,2);
            test(c.waitUntil==at+PER_DAY&&c.career.rank==4,"no delay or commission");
            c.command("stop",0,0);c.time=at+elapsed;c=reload(c);
            String pending=c.roll.nextSignal(c);
            test(!pending.isEmpty()&&Arrays.asList(Council.page(c,SERVICE).lines()).contains(pending),"invisible order");
            int old=c.morale;intercept(c);
            int expected=old+(elapsed<PER_DAY?0:5);
            test(c.morale==expected&&c.roll.nextSignal(c).isEmpty(),"wrong signal at "+elapsed);
            c.time+=2*PER_DAY;c.roll.startBattle(c);test(c.morale==expected,"deferred second award");
        }
        var c=tactical();
        pick(c,ORDERS,2);
        for(int i=0;i<1600&&!c.paused;i++)c.tick();
        test(c.encounter<0&&c.paused&&c.waitUntil<0,"uninterrupted delay");
        int old=c.morale;intercept(c);test(c.morale==old+5,"completed delay forgotten");
        c=tactical();pick(c,ORDERS,1);old=c.morale;intercept(c);
        test(c.morale==old-5&&c.roll.nextSignal(c).isEmpty(),"immediate order");
        c=tactical();pick(c,ORDERS,2);c.command("release",0,0);c.time+=PER_DAY;
        old=c.morale;intercept(c);test(c.morale==old&&c.roll.nextSignal(c).isEmpty(),"old command after discharge");
        try{
            var guard=MusterRoll.class.getDeclaredField("signalAt");guard.setAccessible(true);
            c=tactical();pick(c,ORDERS,2);
            guard.setInt(c.roll,c.time+PER_DAY+1);test(!c.roll.valid(c),"future signal");
            guard.setInt(c.roll,-1);test(!c.roll.valid(c),"negative signal");
            guard.setInt(c.roll,0);c=reload(c);old=c.morale;intercept(c);
            test(c.morale==old+5,"missing legacy timestamp invalidated an earned order");
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    private static String fingerprint(Campaign c){
        try{
            Class<?> type=Class.forName("com.google.gson.Gson");
            return (String)type.getMethod("toJson",Object.class).invoke(type.getConstructor().newInstance(),c);
        }catch(ClassNotFoundException missing){return c.career.rank+"/"+c.gold+"/"+c.time+"/"+c.career.merit+"/"+c.career.influence;}
        catch(ReflectiveOperationException err){throw new AssertionError(err);}
    }
    private static void sheet(Campaign c,int grade){
        String before=fingerprint(c);
        var card=ServicePath.read(c,grade);
        test(before.equals(fingerprint(c)),"browsing the military record changed the campaign");
        test(!card.pay().isBlank()&&!card.rights().isBlank()&&!card.note().isBlank()&&!card.award().isBlank(),"blank rank");
        if(grade>=2&&grade<=5){
            test(card.marks().get(0).have()==c.roll.battles&&card.marks().get(0).need()==Career.BATTLES[grade],"battles threshold");
            test(card.marks().get(1).have()==c.career.merit&&card.marks().get(1).need()==Career.NEED[grade],"merit threshold");
            for(var meter:card.marks()){
                boolean count=meter.stat()==ServicePath.Stat.BATTLES||meter.stat()==ServicePath.Stat.SIEGES;
                test(meter.unit().equals(count?" 场":" 点")&&meter.label().equals(meter.stat().label()),"unstable measure");
            }
            if(grade>=3)test(card.marks().get(2).have()==c.renown&&card.marks().get(2).need()==Career.STANDING[grade],"reputation threshold");
            if(grade==5)test(card.marks().get(3).have()==c.roll.sieges&&card.marks().get(3).need()==3,"campaigns threshold");
        }
        for(var link:new ServicePath.Link[]{card.next(),card.duty(),card.history()}){
            test(!link.title().isEmpty()&&!link.hint().isEmpty(),"empty route");
            if(link.kind()==ServicePath.Kind.COUNCIL&&link.id()>=0){
                int tab=link.id()>=300?2:1;
                test(Council.page(c,link.id())!=null&&Council.entries(c,tab).stream().anyMatch(e->e.id()==link.id()),
                    "unreachable page "+link+" at "+c.career.realm+"/"+c.career.rank);
            }
        }
    }
    private static void path(){
        var c=Campaign.create(143748);
        for(int i=1;i<=7;i++)sheet(c,i);
        test(ServicePath.suggested(c)==1&&ServicePath.read(c,1).next().id()==SERVICE,"free agent");
        c.command("oath",0,0);
        test(ServicePath.read(c,1).next().id()==OATH,"oath not ready");
        pick(c,OATH,1);
        test(ServicePath.suggested(c)==2&&ServicePath.read(c,1).duty().kind()==ServicePath.Kind.OFFICER,"enlisted");
        c.command("patrol",0,0);c.command("stop",0,0);
        var route=ServicePath.read(c,2).next();
        test(route.kind()==ServicePath.Kind.COMPANY&&route.id()==c.career.duty,"lost order");
        var enemy=c.parties.get(c.career.duty);enemy.x=c.x;enemy.y=c.y;
        c.meet(c.career.duty);
        c.finishBattle(true,new int[4],3,0,null,new FieldDeeds(2,1,0,1,-1,-1));
        var frozen=c.fieldRecord.summary();
        test(frozen.containsAll(java.util.List.of("军功 +7 点","基础军功 5 点","亲击军功 1 点","护援军功 1 点","历战次数 +1 场")),"credit "+frozen);
        String invitation="军旅新增「第一次点名」";
        var links=c.fieldRecord.wrap(c,java.util.List::of);
        test(links.stream().filter(row->row.page()>=0).toList().equals(java.util.List.of(new FieldRecord.Row(invitation,ROLL))),
            "missing battle-to-roll route");
        var fragments=c.fieldRecord.wrap(c,s->s.equals(invitation)?java.util.List.of(s.substring(0,4),s.substring(4)):
            java.util.List.of(invitation));
        test(fragments.stream().filter(row->row.page()>=0).toList().equals(java.util.List.of(
            new FieldRecord.Row(invitation.substring(0,4),ROLL),new FieldRecord.Row(invitation.substring(4),ROLL))),
            "wrapping or a duplicate line moved the order");
        var earned=c.fieldRecord.changes().stream().filter(row->row.name().equals("军功")).findFirst().orElseThrow();
        test(earned.delta()==7&&earned.label().equals(ServicePath.Stat.MERIT.label()),"service credit key");
        test(ServicePath.read(c,2).next().id()==ROLL&&ServicePath.read(c,2).history().kind()==ServicePath.Kind.RECORD,"first letter");
        sheet(c,2);c=reload(c);pick(c,ROLL,2);
        test(frozen.equals(c.fieldRecord.summary())&&c.career.merit==9,"new choice rewrote battle");
        test(c.fieldRecord.wrap(c,java.util.List::of).stream().noneMatch(row->row.page()>=0),"obsolete receipt linked to answered letter");
        for(int i=0;i<2;i++){intercept(c);c.finishBattle(true,new int[4]);}
        test(ServicePath.read(c,2).next().id()==REAR,"missing promotion");
        pick(c,REAR,3);
        sheet(c,2);sheet(c,3);
        test(ServicePath.suggested(c)==3&&ServicePath.read(c,2).note().contains("晋升老兵"),"missing prior award");
        c=tactical();
        test(ServicePath.read(c,4).next().id()==ORDERS,"order hidden");
        pick(c,ORDERS,1);
        test(ServicePath.read(c,5).duty().id()==Statecraft.PROPOSAL,"petition missing");
        for(int rank=1;rank<=7;rank++){
            c.career.realm=rank==7?Dominion.CROWN:0;c.career.rank=rank;
            for(int page=1;page<=7;page++)sheet(c,page);
            if(rank>=5)test(ServicePath.read(c,5).duty().id()==Statecraft.ARMY,"army orders");
            if(rank==5){
                var home=recruit();home.career.rank=5;home.renown=40;
                home.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
                home.compact.decrees.landPromise|=1<<home.career.realm;
                var petition=home.roll.petition(home);
                String rule=home.roll.requirement(home);
                test(home.sites.get(home.here).town&&petition!=null&&petition.requirement().isEmpty()&&
                    petition.cost()==0&&petition.place()>=0&&!home.sites.get(petition.place()).town,
                    "a promise should be redeemable in a home town for a village");
                test(rule.contains("本国聚落")&&rule.contains("许封")&&
                    Arrays.asList(Council.page(home,SERVICE).lines()).contains(rule)&&ServicePath.read(home,6).condition().contains("免缴"),
                    "J and U disagree about a promised fief");
            }
            if(rank==6)test(ServicePath.suggested(c)==6,"lost fief");
        }
    }
    private static void sealed(){
        var c=recruit();var town=c.sites.get(4);
        int slot=c.parties.size();
        c.parties.add(new Campaign.Party(town.name,Dominion.GATE,town.faction,14,4,town));
        c.intercept(slot);
        c.finishBattle(true,new int[4],6,0,null,new FieldDeeds(2,1,0,1,-1,-1));
        test(c.career.merit==9&&c.fieldRecord.summary().stream().anyMatch(s->s.contains("上限 9")),"uncapped "+c.fieldRecord.summary());
        c=reload(c);
        try{
            var credit=FieldRecord.class.getDeclaredField("credit");credit.setAccessible(true);
            var current=credit.get(c.fieldRecord);
            var make=current.getClass().getDeclaredConstructors()[0];make.setAccessible(true);
            credit.set(c.fieldRecord,make.newInstance(7,2,1,true,8,-1));test(!c.fieldRecord.valid(),"invalid grade");
            credit.set(c.fieldRecord,make.newInstance(2,2,1,true,0,-1));test(!c.fieldRecord.valid(),"invented merit");
            credit.set(c.fieldRecord,null);
            c=reload(c);
            test(c.fieldRecord.summary().stream().noneMatch(s->s.contains("军功 +"))&&c.career.merit==9,"legacy service invented");
        }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
    }
    private static void retained(){
        var c=tactical();pick(c,ORDERS,1);
        int silver=c.gold,power=c.career.influence,merit=c.career.merit;
        var gear=c.gear.own.clone();
        c.command("release",0,0);c.command("oath",0,0);
        test(c.career.rank==0&&ServicePath.suggested(c)==1&&ServicePath.read(c,1).condition().contains("未满"),"cooldown");
        c.time+=PER_DAY;c.command("oath",0,0);
        test(c.career.rank==4&&c.message.contains(c.career.position())&&c.message.contains(c.career.stipend()+" 银")&&
            c.chronicle.pages.get(0).rank==c.career.rank&&c.chronicle.pages.get(0).detail.equals(c.message),"incomplete transfer");
        c=reload(c);c.command("stop",0,0);c.roll.camp(c);
        test(c.career.rank==4&&c.gold==silver&&c.career.influence==power&&c.career.merit==merit&&
            Arrays.equals(c.gear.own,gear),"restoration paid twice");
        c.command("release",0,0);c.time+=PER_DAY;c.renown=10;c.command("oath",0,0);
        test(c.career.rank==3&&ServicePath.read(c,4).award().contains("不重发"),"bypassed current renown");
        c=reload(c);c.renown=40;c.roll.camp(c);
        test(c.career.rank==4&&c.gold==silver&&c.career.influence==power&&c.career.merit==merit&&
            Arrays.equals(c.gear.own,gear),"later restoration paid twice");
        // Old rolls with an outstanding reconstruction must not expose a
        // regular promotion before the unpaid questionnaire is complete.
        c=Campaign.create(143748);c.storyVersion=0;c.roll=new MusterRoll();
        c.career.realm=0;c.career.rank=4;c.career.story=2;c.roll.migrate(c);
        test(c.career.rank==4&&ServicePath.read(c,5).next().id()==RECORD,"missing old record");
        silver=c.gold;power=c.career.influence;merit=c.career.merit;gear=c.gear.own.clone();
        for(int step:new int[]{1,1,2,3}){
            c=reload(c);sheet(c,5);test(ServicePath.read(c,5).next().id()==RECORD,"record step skipped");
            pick(c,RECORD,step);
        }
        test(c.career.rank==4&&c.career.story==2&&ServicePath.read(c,5).next().id()==ORDERS&&
            c.gold==silver&&c.career.influence==power&&c.career.merit==merit&&Arrays.equals(c.gear.own,gear),"migration paid twice");
        c=recruit();
        for(int n=1;n<=12;n++){
            intercept(c);c.finishBattle(true,new int[4]);
            if(n==1)pick(c,ROLL,1);
            if(n==3)pick(c,REAR,3);
            if(n==6)pick(c,SHARE,1);
        }
        c=reload(c);sheet(c,4);
        test(c.career.rank==3&&ServicePath.read(c,4).next().id()==ACCOUNT,"unpaid account hidden");
        pick(c,ACCOUNT,1);
        test(!c.roll.ghost()&&ServicePath.read(c,4).next().id()==ORDERS,"pending promotion not resumed");
    }
    private static void ledger(){
        var c=recruit();int day=c.day(),balance=c.gold,loaves=c.cargo[0],pay=c.wages(),food=c.dailyFood();
        test(pay==3&&c.career.stipend()==11&&Payroll.remit(c).equals("本人日领 11 银，每日发饷 3 银，净额 +8 银"),"recruit pay");
        test(Arrays.asList(Council.page(c,SERVICE).lines()).containsAll(java.util.List.of(Payroll.remit(c),Payroll.rations(c))),
            "inconsistent service balance");
        c.command("wait",24,0);
        for(int n=0;n<1200&&!c.paused;n++)c.tick();
        test(c.day()==day+1&&c.gold==balance+11-pay&&c.cargo[0]==loaves+2-food,"day settlement");
        c=recruit();
        int site=c.war.goal(0,2);test(site>=0,"national objective");
        c.war.nations[0].food=90;
        if(c.war.nations[0].target==site)c.war.proposal(c,0,WarCouncil.HOLD,-1,1);
        c.war.proposal(c,0,c.sites.get(site).town?WarCouncil.SIEGE:WarCouncil.TAKE,site,7);
        var list=ServicePath.dispatches(c);
        test(list.size()==1&&list.get(0).id()==211&&list.get(0).hot()&&ServicePath.shortTitle(list.get(0)).equals("军议")&&
            Council.entries(c,1).containsAll(list),"wrong council route "+list+" goal="+site+" target="+c.war.nations[0].target);
        c=reload(c);test(ServicePath.dispatches(c).equals(list),"army council lost");
        c.war.proposal(c,0,WarCouncil.HOLD,-1,1);c.compact.decrees.orders.day(c);
        list=ServicePath.dispatches(c);
        test(list.size()==1&&list.get(0).id()==212&&ServicePath.shortTitle(list.get(0)).equals("战后")&&
            Council.entries(c,1).containsAll(list),"stale meeting");
        c.command("release",0,0);
        test(ServicePath.dispatches(c).isEmpty()&&c.career.stipend()==0&&Payroll.remit(c).endsWith("净额 -3 银"),"old order after release");
    }
    private static void requirements(){
        Campaign c=Campaign.create(143748);
        c.command("oath",0,0);
        test(!c.roll.archived(OATH)&&!c.roll.archived(SERVICE)&&!c.roll.archived(SERVICE-1)&&
            !c.roll.archived(ERRAND+1),"live or unrelated entries are not archived");
        pick(c,OATH,1);
        test(c.roll.archived(OATH)&&!c.roll.archived(ROLL),"signed oath vs upcoming roll");
        c=reload(c);
        test(c.roll.archived(OATH),"archived oath lost on reload");
        c.roll.battles=16;c.roll.sieges=7;c.career.merit=104;c.renown=48;
        for(int grade=1;grade<5;grade++){
            c.career.rank=grade;
            String goal=c.roll.requirement(c);
            test(goal.equals(c.career.requirement())&&!goal.contains("/")&&goal.contains(Career.RANK[grade+1]),
                "threshold must not depend on progress "+grade);
            var service=Council.page(c,SERVICE);
            test(Arrays.asList(service.lines()).contains(goal),"missing threshold in register "+grade);
            var meters=ServicePath.read(c,grade+1).marks();
            test(meters.get(0).have()==16&&meters.get(0).need()==Career.BATTLES[grade+1]&&
                meters.get(1).have()==104&&meters.get(1).need()==Career.NEED[grade+1],"wrong totals "+grade);
            if(grade==4)test(meters.size()==4&&!meters.get(0).met()&&meters.get(1).met()&&
                meters.get(2).have()==48&&meters.get(2).need()==40&&meters.get(3).have()==7&&
                meters.get(3).need()==3,"over-target values must stay visible");
        }
        c.career.realm=Dominion.CROWN;
        test(!c.roll.requirement(c).equals(c.career.requirement()),"rebel received regular promotion threshold");
    }
    public static void main(String[] args){
        emptyWithdrawal();score();watch();time();path();sealed();retained();ledger();requirements();
        System.out.println("SERVICE_CREDIT_OK checks="+checks+" loads="+loads);
    }
}
