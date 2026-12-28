package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.ServiceSteps.*;

/** The same order can be picked up again after leaving an encounter.
 * It cannot finance or certify more than one battle. */
public final class ServicePatrolChecks {
    private static final FieldDeeds PRESENT=new FieldDeeds(0,0,0,0,-1,-1);
    private static int checks,loads,columns;
    private static void check(boolean yes,String reason){
        checks++;
        if(!yes)throw new AssertionError(reason);
    }
    private static Campaign read(Campaign c){
        check(c.roster.valid(c)&&c.roll.valid(c)&&c.fieldRecord.valid(),"invalid before reread");
        try{
            var type=Class.forName("com.google.gson.Gson");
            var codec=type.getConstructor().newInstance();
            String data=(String)type.getMethod("toJson",Object.class).invoke(codec,c);
            var copy=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(codec,data,Campaign.class);
            check(copy.roster.valid(copy)&&copy.roll.valid(copy)&&copy.fieldRecord.valid(),"invalid after reread");
            check(data.equals(type.getMethod("toJson",Object.class).invoke(codec,copy)),"save drift");
            loads++;return copy;
        }catch(ClassNotFoundException missing){return c;}
        catch(ReflectiveOperationException bad){throw new AssertionError(bad);}
    }
    private static Campaign recruit(int site){
        var c=Campaign.create(143748);
        var home=Realm.PLACES[site];
        c.setFoot(home.bx(),home.bz(),false);
        c.command("speed",4,0);
        enrol(c);
        return c;
    }
    static Campaign company(int site,boolean expedition){
        var c=recruit(site);int side=c.career.realm;
        for(int i=0;i<8;i++)if(c.domain.hostile(side,i))c.war.peace(c,side,i,112);
        c.time+=PER_DAY*7;
        c.war.lastWeek=WarCouncil.week(c);
        var n=c.war.nations[side];n.policy=WarCouncil.REST;
        var lord=Dominion.lord(c,side*2);
        lord.x=c.x;lord.y=c.y;lord.count=22;lord.path.clear();
        lord.readyAt=lord.inactiveUntil=0;lord.intent=Strategy.REST;lord.destination=lord.camp=-1;
        c.command("enrol",c.parties.indexOf(lord),0);
        check(c.career.attached>=0&&!c.paused,"join at "+site);
        if(expedition)c.career.skirmishes=c.career.missions=2;
        return c;
    }
    private static void exclusions(){
        var c=company(0,true);var k=c.career;var leader=c.parties.get(k.attached);
        int day=c.day(),before=k.skirmishes;
        k.lastDuty=day-k.patrolInterval()+1;
        check(!k.patrolRoad(c,leader,0),"early departure");
        k.lastDuty=-1;
        c.domain.war(0,2,true);
        check(!k.patrolRoad(c,leader,0),"frontline displaced");
        c.domain.war(0,2,false);
        for(int intent:new int[]{Strategy.STORM,Strategy.RELIEF,Strategy.RECOVER,Strategy.MUSTER,
            Strategy.GUARD,Strategy.ORDER,Strategy.STAFF}){
            leader.intent=intent;
            check(!k.patrolRoad(c,leader,0)&&leader.intent==intent,"displaced "+intent);
        }
        leader.intent=Strategy.REST;
        leader.count=1;
        check(!k.patrolRoad(c,leader,0),"unfit column");
        leader.count=20;int attached=k.attached;k.attached=-1;
        check(!k.patrolRoad(c,leader,0),"unsigned column");
        k.attached=attached;c.safeUntil=c.time+1;
        check(!k.patrolRoad(c,leader,0),"contact still protected");
        c.safeUntil=0;c.paused=true;
        check(!k.patrolRoad(c,leader,0),"paused work");
        c.paused=false;c.war.burn(c,0,56);
        check(!k.patrolRoad(c,leader,0),"burned station");
        check(k.skirmishes==before&&k.duty<0&&k.lastDuty<0,"paid or charged when blocked");
    }
    private static void march(int site,boolean expedition){
        var c=company(site,expedition);var k=c.career;
        // Keep the road free of a second encounter for this isolated route.
        // An actual band intercepting a column is exercised separately below.
        for(var p:c.parties)if(p.kind==1)p.inactiveUntil=c.time+4*PER_DAY;
        int army=k.attached,progress=k.missions,crew=c.parties.get(army).count;
        var leader=c.parties.get(army);
        c.domain.commander(c,leader);
        int id=k.duty;
        check(id>=0&&k.attached==army&&c.tracking<0&&leader.intent==Strategy.PATROL,"no column at "+site);
        var enemy=c.parties.get(id);
        int dest=leader.destination,cell=(int)enemy.x+(int)enemy.y*Terrain.W;
        String posted=ColumnLines.departure(leader.hero,c.sites.get(dest).name)+ " "+
            ColumnLines.reminder(enemy.count,expedition);
        check(k.roadNotice(c).equals(posted)&&c.log.stream().anyMatch(row->row.endsWith(posted)),"missing march voice");
        check(enemy.kind==SORTIE&&enemy.expedition==expedition&&enemy.count==k.nextDetachment(),"wrong target");
        check(c.sites.get(dest).faction==k.realm&&(WarRoutes.links(c,site)&1L<<dest)!=0,"invalid road");
        check(leader.path.contains(cell)&&Realm.near(Terrain.blockX(enemy.x),Terrain.blockZ(enemy.y))<0,
            "target not on the road");
        check(k.missions==progress&&c.roll.battles==0&&c.roll.sieges==0&&k.merit==0,"credit before combat");
        int end=enemy.readyAt;
        c=read(c);
        check(c.career.roadNotice(c).equals(posted),"lost leader on reread");
        int steps=0;
        while(c.time<end&&c.encounter!=id&&steps++<1500){
            if(c.encounter>=0)c.finishBattle(true,new int[4],0,0);
            if(c.paused)c.command("pause",0,0);
            c.tick();
        }
        check(c.encounter==id&&c.career.attached==army&&c.career.support(c)>0,
            "missed contact "+site+" on road "+dest+" stage "+c.message);
        check(Math.hypot(c.x-enemy.x,c.y-enemy.y)<=c.encounterRadius(),"distant battle");
        int before=c.roll.battles,sieges=c.roll.sieges,silver=c.gold;
        int pay=8+enemy.count*4+enemy.purse+18,alliedLoss=enemy.count/6;
        c.command("auto",0,0);
        check(c.career.duty<0&&c.career.missions==progress+1&&c.gold==silver+pay,"field payment");
        check(c.message.contains("军令 +18 银")&&c.chronicle.pages.stream().anyMatch(entry->
            entry.detail.contains("军令 +18 银")),"missing share of pay");
        check(c.roll.battles==before+1&&c.roll.sieges==sieges+(expedition?1:0),"false campaign credit");
        check(c.career.attached==army&&c.parties.get(army).count==crew-alliedLoss,"ally losses");
        int paid=c.gold;
        c=read(c);
        c.command("auto",0,0);c.finishBattle(true,new int[4]);
        check(c.gold==paid&&c.career.missions==progress+1&&c.roll.battles==before+1,"repeated settlement");
        columns++;
    }
    private static void interrupted(){
        var c=company(3,true);
        var k=c.career;int army=k.attached;
        var leader=c.parties.get(army);
        c.domain.commander(c,leader);
        int id=k.duty;
        check(id>=0,"no active order");
        var band=c.parties.stream().filter(p->p.kind==1&&p.count>0).findFirst().orElseThrow();
        band.x=leader.x;band.y=leader.y;band.inactiveUntil=0;
        check(RoadSkirmish.company(c)&&c.parties.get(c.encounter)==band,"column missed real ambush");
        c.finishBattle(true,new int[4],0,0);
        check(c.roll.sieges==0&&k.missions==2&&k.duty==id&&k.attached==army,"unrelated contact settled order");
        int expires=c.parties.get(id).readyAt;
        c.command("stop",0,0);c.command("patrol",0,0);
        check(k.attached<0&&c.tracking==id&&k.duty==id&&c.parties.get(id).readyAt==expires,"order blocked after detaching");
    }
    private static Campaign third(){
        var c=recruit(0);
        for(int i=0;i<3;i++){
            if(i!=0)c.time+=PER_DAY;
            c.command("patrol",0,0);
            int target=c.career.duty;
            check(target>=0&&c.parties.get(target).expedition==(i==2),"third order");
            c.intercept(target);
            if(i<2)c.finishBattle(true,new int[4]);
        }
        return c;
    }
    private static void defeated(boolean personal){
        var c=third();int id=c.career.duty,merit=c.career.merit,coins=c.gold;
        if(personal){
            c.roll.fieldLoss(7);
            c.finishBattle(false,c.troops.clone(),0,0,null,PRESENT,false);
            check(c.roll.cohort.status[2]==Cohort.CAPTURED,"actual loss missing from the roll");
        }else{
            c.morale=0;c.command("auto",0,0);
        }
        check(c.encounter<0&&c.career.wounds==2&&c.career.merit==merit&&c.gold==coins-coins*3/10,"unpaid defeat");
        check(c.parties.get(id).count==0&&c.career.duty<0&&c.career.lastDuty==c.day(),"target survived defeat");
        check(c.roll.battles==3&&c.roll.sieges==1&&c.career.missions==2,"actual campaign result");
        int cash=c.gold;
        c=read(c);
        for(int i=0;i<4;i++){
            c.command("patrol",0,0);c.intercept(id);c.command("auto",0,0);
            c.finishBattle(false,new int[4],0,0);
        }
        check(c.roll.battles==3&&c.roll.sieges==1&&c.career.missions==2&&c.gold==cash&&c.career.duty<0,"defeat replay");
        if(personal)check(c.roll.cohort.status[2]==Cohort.CAPTURED,"captivity undone");
        c.time+=PER_DAY;
        c.command("patrol",0,0);
        check(c.career.duty==id&&c.parties.get(id).count>0&&c.career.skirmishes==4,"new day locked");
    }
    private static void resumed(){
        var c=third();int id=c.career.duty,expires=c.parties.get(id).readyAt;
        c.command("flee",0,0);
        c=read(c);
        for(int i=0;i<2;i++){
            c.command("patrol",0,0);
            check(c.tracking==id&&c.career.duty==id&&c.parties.get(id).readyAt==expires,"changed pursuit");
            c.intercept(id);
            c.finishBattle(false,new int[4],0,0,null,PRESENT,true);
            check(c.roll.battles==2&&c.roll.sieges==0&&c.career.missions==2&&c.career.duty==id,"withdrawal credit");
        }
        c=read(c);
        c.time=expires;c.career.day(c);
        check(c.career.duty<0&&c.roll.battles==2&&c.parties.get(id).count==0,"expired after withdrawal");
        check(c.log.stream().anyMatch(row->row.endsWith(ColumnLines.EXPIRED)),"no departure report");
    }
    private static void beside(Campaign c,int id){
        var target=c.parties.get(id);
        c.x=target.x;c.y=target.y;c.here=-1;
    }
    private static void waitAt(Campaign c,boolean walk,int hours){
        int until=c.time+hours*PER_HOUR;
        int count=0;
        if(!walk)c.command("wait",hours,0);
        while(c.time<until&&c.encounter<0&&count++<hours*40){
            if(walk)c.advanceOnFoot();else c.tick();
        }
        check(c.encounter<0&&c.time==until,"passive order repeated after evasion "+c.message);
    }
    private static void escaped(boolean walk,boolean justFled){
        var c=third();
        int id=c.career.duty;
        int deadline=c.parties.get(id).readyAt;
        if(justFled)c.command("flee",0,0);
        else c.finishBattle(false,new int[4],0,0,null,PRESENT,true);
        check(c.encounter<0&&c.career.passed(id,c.parties.get(id)),"not marked passed");
        beside(c,id);
        // Keep unrelated road bandits away during this time-only control.
        // pursuitLimit separately puts one right on the same tile.
        for(var band:c.parties)if(band.kind==1){
            band.inactiveUntil=c.time+2*PER_DAY;band.x=c.sites.get(42).x;band.y=c.sites.get(42).y;
        }
        int cash=c.gold,spirit=c.morale;
        c=read(c);
        waitAt(c,walk,10);
        check(c.career.duty==id&&c.parties.get(id).readyAt==deadline&&c.career.skirmishes==3,"renewed by passive contact");
        check(c.gold==cash&&c.morale==spirit&&c.roll.battles==2&&c.roll.sieges==0,"evasion charged twice");
        if(walk)c.meet(id);
        else{
            c.command("patrol",0,0);
            for(int t=0;t<12&&c.encounter<0;t++)c.tick();
        }
        check(c.encounter==id&&c.parties.get(id).readyAt==deadline,"manual pursuit blocked");
        // Losing on the second meeting spends the commission once. Its
        // forfeited reward and cooldown survive another actual save/load.
        c.finishBattle(false,new int[4]);
        check(c.career.duty<0&&c.parties.get(id).count==0&&c.roll.battles==3&&c.roll.sieges==1&&
            !c.career.passed(id,c.parties.get(id))&&c.career.missions==2,"retry defeat was counted as retreat");
        c=read(c);
        c.setFoot(Realm.PLACES[0].bx(),Realm.PLACES[0].bz(),false);
        c.command("patrol",0,0);
        check(c.career.duty<0&&c.career.lastDuty==c.day(),"free order after losing retry");
        c.time+=PER_DAY;
        c.command("patrol",0,0);
        int next=c.career.duty;
        check(next>=0&&!c.career.passed(next,c.parties.get(next)),"new order inherited evasion");
        c.command("stop",0,0);
        beside(c,next);c.safeUntil=0;
        if(walk)c.advanceOnFoot();
        else{
            c.command("wait",2,0);
            for(int n=0;n<8&&c.encounter<0;n++)c.tick();
        }
        check(c.encounter==next,"next order did not intercept");
    }
    private static void pursuitLimit(){
        var c=third();int id=c.career.duty;
        c.command("flee",0,0);
        beside(c,id);
        var stand=new Party("伏兵",1,-1,5,0,c.sites.get(0));
        stand.x=c.x;stand.y=c.y;stand.inactiveUntil=c.time+PER_DAY;
        c.parties.add(stand);
        c.safeUntil=c.time+1;c.advanceOnFoot();
        check(c.encounter==c.parties.indexOf(stand),"unrelated pursuer ignored");
        c.command("flee",0,0);stand.count=0;
        check(c.career.passed(id,c.parties.get(id)),"evading another enemy reopened the order");
        c.time=c.parties.get(id).readyAt;c.career.day(c);
        check(c.career.duty<0&&!c.career.passed(id,c.parties.get(id)),"stale contact suppression");
    }
    private static void formation(){
        var enemy=new Party();
        for(int kind:new int[]{NOBLE,GATE,1,2,SORTIE})for(boolean expedition:new boolean[]{false,true}){
            enemy.kind=kind;enemy.expedition=expedition;
            for(int n=1;n<=18;n++){
                enemy.count=n;
                double factor=Career.columnFactor(enemy);
                if(kind!=SORTIE||n<=10){
                    check(factor==1,"changed unrelated engagement "+kind+"/"+n);
                    check(Career.columnEstimate(enemy).isEmpty(),"spurious estimate");
                    continue;
                }
                // Deployment puts a rider at 0,4,... on expeditions and a
                // bow at 3,7,... on either order. Check this independently.
                int bows=n/4,riders=expedition?(n+3)/4:0;
                double traditional=n*(expedition?1.08:1);
                double personal=n-bows-riders+1.65*bows+2.2*riders;
                check(Math.abs(traditional*factor-(.75*traditional+.25*personal))<1.e-8,
                    "mismatch with order formation "+expedition+"/"+n);
            }
        }
        for(int men:new int[]{16,18}){
            var c=recruit(0);var k=c.career;
            k.rank=5;k.missions=k.skirmishes=32;
            long before=c.random;
            String projected=k.nextEstimate();
            check(before==c.random&&projected.contains("21.23")&&projected.contains("18.89–25.26"),"preview "+projected);
            c.command("patrol",0,0);
            int target=k.duty;
            check(target>=0&&c.parties.get(target).count==18&&c.parties.get(target).expedition,"veteran expedition");
            var opponent=c.parties.get(target);
            check(projected.equals(Career.columnEstimate(opponent)),"accepted order numbers");
            opponent.count--;
            check(!projected.equals(Career.columnEstimate(opponent)),"survivors still show old strength");
            opponent.count++;
            c.roster.recruit(c,0,men-c.count(),0,"征募");
            c.morale=60;
            c.intercept(target);
            // Use a neutral roll. Sixteen militia and the player had enough
            // against 19.44, but not 21.23. Two more still win.
            long state=0;
            do{c.random=++state;}while(c.next(31)!=11);
            c.random=state;
            check(projected.equals(Career.columnEstimate(opponent))&&state==c.random,"preview changed automatic draw");
            int victories=c.victories;
            c.command("auto",0,0);
            check(c.encounter<0&&k.duty<0&&c.victories==victories+(men==18?1:0),
                "weighted result "+men+" / "+c.message);
            check(k.missions==32+(men==18?1:0),"weighted credit");
        }
    }
    private static void schedule(){
        var c=recruit(0);var k=c.career;
        for(int rank=1;rank<7;rank++)for(int m=0;m<37;m++){
            k.rank=rank;k.missions=m;k.distinctions=1;k.wounds=0;
            int fresh=m%3==2?Math.min(10,rank+5):2+rank+m%3,intended=k.nextDetachment();
            check(k.nextExpedition()==(m%3==2)&&intended>=fresh&&intended<=18,"mission forecast");
            if(m<18||rank<4)check(intended==fresh,"early pressure at "+rank+"/"+m);
            if(rank>=5&&m>27&&m%3==2)check(intended==18,"late expedition");
            k.wounds=2;
            check(k.nextDetachment()==fresh,"recovery patrol");
        }
    }
    public static void main(String[] args){
        exclusions();schedule();formation();defeated(false);defeated(true);resumed();interrupted();
        for(boolean walk:new boolean[]{false,true})for(boolean flee:new boolean[]{false,true})escaped(walk,flee);
        pursuitLimit();
        int[] sites={0,4,2,3,24,30,37,42};
        for(int site:sites)for(int i=0;i<2;i++)march(site,i!=0);
        System.out.println("SERVICE_PATROL_CHECKS_OK assertions="+checks+" columns="+columns+" saves="+loads);
    }
}
