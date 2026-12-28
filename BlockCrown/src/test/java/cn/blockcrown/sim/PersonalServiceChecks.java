package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.MusterRoll.*;
import static cn.blockcrown.sim.ServiceSteps.*;

/** The long route, including actual sieges and recruiting, is in RuleChecks. These
 * fixtures isolate the identity, rank, interrupted order and reply edge cases. */
public final class PersonalServiceChecks {
    private PersonalServiceChecks(){}
    private static final SignedEdition REGISTER=SignedEdition.read("MusterRoll","Cohort","Afterword","Campaign","Career","Payroll");
    private static String rollLine(String key){return REGISTER.approved("MusterRoll",key);}
    private static String register(String old){return REGISTER.text("MusterRoll",old);}
    private static String occurrence(int slot,String old){return REGISTER.slot(slot,"MusterRoll","string",old);}
    private static String dispatch(String old){return REGISTER.text("Campaign",old);}
    private static String speech(String actor,String words){return actor+"：“"+words+"”";}
    private static int checks,reloads;
    private static void test(boolean value,String label){
        checks++;
        if(!value)throw new AssertionError(label);
    }
    private static String encode(Campaign c){
        try{
            Class<?> lib=Class.forName("com.google.gson.Gson");
            return (String)lib.getMethod("toJson",Object.class).invoke(lib.getConstructor().newInstance(),c);
        }catch(ClassNotFoundException absent){return "";}
        catch(Exception problem){throw new AssertionError(problem);}
    }
    private static Campaign reload(Campaign c){
        test(c.roll.valid(c)&&c.stories.valid(c)&&c.mission.valid(c),"bad register before saving");
        try{
            Class<?> lib=Class.forName("com.google.gson.Gson");
            String data=encode(c);
            Campaign d=(Campaign)lib.getMethod("fromJson",String.class,Class.class)
                    .invoke(lib.getConstructor().newInstance(),data,Campaign.class);
            test(d.roll.valid(d)&&d.stories.valid(d)&&d.mission.valid(d)&&data.equals(encode(d)),"save drift");
            reloads++;
            return d;
        }catch(ClassNotFoundException absent){return c;}
        catch(Exception problem){throw new AssertionError(problem);}
    }
    private static void place(Campaign c,int index){
        var site=Realm.PLACES[index];
        c.setFoot(site.bx(),site.bz(),true);
        test(c.here==index,"wrong site");
    }
    private static boolean pending(Campaign c,int id){
        var v=Council.page(c,id);
        return v!=null&&v.options().length>0;
    }
    private static void stale(Campaign c,int id,int ticket){
        String before=encode(c);
        c.command("council",id,ticket);
        test(before.equals(encode(c)),"stale reply applied "+id);
    }
    private static void nextDay(Campaign c){
        c.time+=PER_DAY;
        c.roll.day(c,false,0);
    }
    private static void battle(Campaign c,int mask,boolean won,boolean major){
        int seat=c.parties.size();
        var foe=new Campaign.Party("逃兵团",SORTIE,-1,7,0,c.sites.get(0));
        foe.expedition=major;c.parties.add(foe);c.intercept(seat);
        int[] casualties=new int[4];
        for(int i=0;i<3;i++)if((mask&1<<i)!=0&&c.roll.status(i)==0)
            casualties[c.roll.cohort.role[i]]++;
        c.roll.fieldLoss(mask);c.finishBattle(won,casualties,3,0);
        test(c.encounter<0&&c.roll.battles==c.battles,"unsettled battle");
    }
    private static Campaign start(int side,boolean alias){
        var c=Campaign.create(143748);
        if(side>0)place(c,Council.CAPITAL[side]);
        test(c.count()==3&&c.wages()==3&&c.company.occupied(c)==3,"starting men");
        pick(c,INTRO,1);
        test(c.career.rank==0&&c.roll.urgent()==OATH,"unsolicited enlistment");
        pick(c,OATH,alias?2:1);
        test(c.gold==(alias?224:200)&&c.renown==(alias?0:1)&&c.roll.falseName()==alias&&
            c.career.rank==1&&c.career.realm==side,"oath");
        return c;
    }
    private static void actualMuster(){
        Campaign c=Campaign.create(143748);
        String original=lines(c,INTRO);
        test(original.contains(speech("阿粟",rollLine("E074")))&&original.contains(rollLine("E072")),"opening fixture");
        int paper=choice(c,INTRO,2).packet();
        c.gold--;
        test(!lines(c,INTRO).contains(rollLine("E072"))&&lines(c,INTRO).contains(speech("阿粟",rollLine("E074"))),"current purse invented");
        stale(c,INTRO,paper);
        c.cargo[0]--;
        test(!lines(c,INTRO).contains(speech("阿粟",rollLine("E074"))),"missing loaf divided");
        c.gold++;c.cargo[0]++;
        pick(c,351,1);
        c=reload(c);
        test(!lines(c,INTRO).contains("石满：")&&!lines(c,INTRO).contains(speech("阿粟",rollLine("E074")))&&
             lines(c,INTRO).contains(speech("小杵",rollLine("E075"))),"absent member spoke in introduction");
        pick(c,INTRO,2);
        test(c.chronicle.pages.get(0).answerRole==Chronicle.CHOICE,"delayed decision lost");
        c.career.realm=0;c.career.rank=3;
        test(c.roll.opening(c).isBlank(),"understrength squad");
        c.troops[0]=10;
        test(c.roll.opening(c).equals(rollLine("Q004").replace("“","").replace("”",""))&&c.roll.opening(c,9).isBlank()&&
            c.roll.opening(c,11).isBlank(),"command authority mismatch");
        c.troops[0]++;
        test(c.roll.opening(c).isBlank(),"extra troop not counted");
    }
    private static void choices(){
        Campaign c=Campaign.create(143748);
        pick(c,INTRO,2);
        test(c.career.rank==0&&c.roll.urgent()==-1,"trade departure");
        c.command("oath",0,0);
        int ticket=choice(c,OATH,1).packet();
        place(c,8);stale(c,OATH,ticket);
        int inTown=choice(c,OATH,1).packet();
        c.sites.get(8).faction=1;stale(c,OATH,inTown);
        pick(c,OATH,3);
        test(c.career.realm==FREE&&!pending(c,OATH),"refused enlistment");
        enrol(c);
        int balance=c.gold,fame=c.renown;
        c.command("release",0,0);c.command("oath",0,0);
        test(c.career.realm==FREE&&!pending(c,OATH),"evaded release cooldown");
        nextDay(c);c.command("oath",0,0);
        test(c.career.realm==1&&c.gold==balance&&c.renown==fame,"rebought first commission");
        c.renown=99;c.company.prisoners=15;c.command("pardon",0,0);
        test(c.renown==100&&c.gainRenown(2)==0,"standing bound");
        c.renown=154;test(c.gainRenown(1)==0&&c.renown==154,"legacy standing was reduced");
    }
    private static void withdrawBeforeRoll(){
        // A voluntary retreat still loses silver, supplies and wounded soldiers.
        // It is not a completed service battle, even on an expedition.
        Campaign c=start(0,false);
        for(int attempt=0;attempt<3;attempt++){
            boolean withdrew=attempt==0,won=attempt==2;
            int slot=c.parties.size(),gold=c.gold;
            var foe=new Campaign.Party("逃兵团",SORTIE,-1,7,0,c.sites.get(0));
            foe.expedition=withdrew;c.parties.add(foe);c.intercept(slot);
            c.roll.fieldLoss(1);
            c.finishBattle(won,new int[]{1,0,0,0},0,0,null,new FieldDeeds(0,0,0,0,-1,-1),withdrew);
            test(c.encounter<0&&c.battles==attempt+1&&c.roll.battles==attempt&&c.roll.sieges==0,
                 "withdrawal counted towards promotion "+attempt);
            test(c.roll.status(0)==Cohort.WOUNDED,"first two service battles lost protection "+attempt);
            test(c.roll.rollPending()==(attempt==1),"unexpected roll after battle "+attempt);
            if(withdrew)test(c.gold<gold&&!c.message.contains(dispatch("第一次点名待答复")),"free withdrawal or false call");
            if(attempt==1)pick(c,ROLL,2);
            c=reload(c);c.time+=7*PER_DAY;c.roll.cohort.day(c);
            test(c.roll.status(0)==Cohort.READY,"missing comrade after recuperation");
        }
    }
    private static void protect(){
        Campaign c=Campaign.create(143748);
        c.gold=700;c.xp=100;c.command("upgrade",1,1);c.command("upgrade",3,1);c.command("upgrade",2,1);
        test(Arrays.equals(c.roll.cohort.role,new int[]{1,3,2})&&c.count()==3,"named upgrades");
        c.sites.get(0).lord=HOLDER;
        for(int i=1;i<=3;i++)c.command("garrison",i,1);
        test(c.count()==3&&c.roll.ordinary(c,3)==0,"comrade transferred to garrison");
        c.command("issue",3,1);
        int wages=c.wages();
        for(int j=0;j<3;j++){
            if(j==1)enrol(c);
            int day=c.day();
            battle(c,7,false,false);
            test(c.count()==0&&c.company.injured()==0&&c.company.injured(c)==3&&
                 c.company.occupied(c)==3&&c.wages()==wages,"unprotected casualty "+j);
            int before=c.gold;
            c.command("treat",0,0);
            test(c.gold==before&&c.count()==0&&c.company.occupied(c)==3,"instant recovery");
            c=reload(c);
            c.time+=6*PER_DAY;
            c.roll.cohort.day(c);test(c.count()==0,"early release");
            nextDay(c);c.roll.cohort.day(c);
            test(c.day()==day+7&&c.count()==3&&c.company.injured(c)==0&&c.wages()==wages,"missed discharge");
            if(j==1){test(pending(c,ROLL),"lost first defeat");pick(c,ROLL,2);}
        }
        int old=choice(c,351,1).packet();
        pick(c,351,1);
        test(c.count()==2&&c.roll.status(1)==Cohort.HOME,"soldier not released");
        place(c,1);test(!choice(c,351,4).available(),"remote recall");
        place(c,0);int n=c.troops[0];c.troops[0]=c.limit()-2;
        test(!choice(c,351,4).available(),"recall over cap");
        c.troops[0]=n;pick(c,351,4);stale(c,351,old);
        test(c.roll.status(1)==0&&c.troops[3]==1,"wrong return arm");
        pick(c,351,1);
        test(!pending(c,351)&&c.count()==2,"free repeated recall");
    }
    private static void loss(){
        int killed=0,captured=0,injured=0;
        Campaign dead=null,captive=null;
        for(int seed=1;seed<=96;seed++){
            Campaign c=start(0,false);
            c.seed=seed;
            battle(c,0,true,false);pick(c,ROLL,2);
            battle(c,0,true,false);
            if(seed==7)c=reload(c);
            battle(c,7,false,false);
            int fallen=0;
            for(int j=0;j<3;j++){
                if(c.roll.status(j)==Cohort.DEAD){killed++;fallen++;dead=c;}
                else if(c.roll.status(j)==Cohort.CAPTURED){captured++;captive=c;}
                else if(c.roll.status(j)==Cohort.WOUNDED)injured++;
                else test(false,"unaccounted soldier");
            }
            test(fallen<=1&&c.count()==0&&c.company.injured(c)==c.company.occupied(c),"casualties counted twice");
        }
        test(killed>0&&captured>0&&injured>0&&killed+captured+injured==288,"fate coverage");
        int id=captive.roll.cohort.captive(),index=350+id;
        test(!choice(captive,index,2).available(),"exchange without prisoner");
        captive.company.prisoners=1;
        Campaign exchange=reload(captive);
        if(exchange!=captive){
            pick(exchange,index,2);
            test(exchange.company.prisoners==0&&exchange.roll.status(id)==0&&exchange.count()==1,"prisoner exchange");
            Campaign ransom=reload(captive);
            ransom.gold=59;test(!choice(ransom,index,3).available(),"underpaid ransom");
            ransom.gold=60;pick(ransom,index,3);
            test(ransom.gold==0&&ransom.count()==1&&ransom.roll.status(id)==0,"silver ransom");
        }
        captive.time+=27*PER_DAY;captive.roll.cohort.day(captive);
        test(captive.roll.status(id)==Cohort.CAPTURED,"premature repatriation");
        nextDay(captive);test(captive.roll.status(id)==Cohort.HOME,"not repatriated");
        int fallen=0;while(dead.roll.status(fallen)!=Cohort.DEAD)fallen++;
        test(dead.roll.cohort.fallen[fallen]==3,"wrong battle recorded on memorial");
        place(dead,1);pick(dead,350+fallen,5);dead=reload(dead);
        int fame=dead.renown,pop=dead.compact.popularity(0);
        place(dead,0);place(dead,1);place(dead,0);
        test(dead.roll.cohort.keepsake[fallen]==3&&dead.renown==fame+1&&dead.compact.popularity(0)==pop+10,"duplicate keepsake");
    }
    private static void advance(Campaign c,int to){
        while(c.roll.battles<to){
            nextDay(c);
            int n=c.roll.battles+1;
            battle(c,0,true,n%3==0);
            if(n==1)pick(c,ROLL,1);
            if(n==3)pick(c,REAR,3);
            if(n==6){
                test(c.roll.ghost(),"ration missing");
                pick(c,SHARE,1);
                test(c.career.rank==3&&pending(c,ACCOUNT),"missing ration decision");
                pick(c,ACCOUNT,1);test(!c.roll.ghost(),"ration survived correction");
            }
            if(n==10)c.renown=Math.max(25,c.renown);
        }
    }
    private static void guardReplies(){
        // Run the real petition after three engagements. Each distinct fate
        // must survive a reload and a duplicate vote, including a lost shield line.
        int seen=0;
        for(int seed=1;seed<=128&&seen!=15;seed++){
            Campaign c=start(0,false);battle(c,0,true,false);pick(c,ROLL,3);
            battle(c,0,true,false);battle(c,0,true,true);
            c.seed=seed;c.morale=seed%2==1?100:5;
            int ticket=choice(c,REAR,2).packet(),units=c.count(),merit=c.career.merit;
            pick(c,REAR,2);
            int status=c.roll.status(1);
            String response=lines(c,REAR);
            int branch=status==Cohort.DEAD?0:status==Cohort.CAPTURED?1:
                c.career.merit==merit?2:3;
            test(c.career.merit==merit+(branch==3?2:0),"rearguard credit "+seed);
            String expected=switch(branch){
                case 0->register("大队")+register("走脱了。石满没回来，有人看见他倒在路口。");
                case 1->register("石满没跟上来。有人看见他被押走了，走的时候还在骂。");
                case 2->register("石满：“没打赢。可我没跑啊。你记着，我姓石。”");
                default->register("石满：“怎么样，守住了吧！这回总该有人记得我了？”");
            };
            test(response.endsWith(expected)&&c.count()==units-(status==Cohort.READY?0:1),"named guard "+seed+" "+response);
            test(status!=Cohort.READY||branch==3,"loss without casualty");
            test(c.chronicle.pages.stream().anyMatch(p->expected.equals(p.detail)),"chronicle lost guard "+seed);
            if((seen&1<<branch)==0){
                c=reload(c);stale(c,REAR,ticket);
                test(c.roll.status(1)==status&&lines(c,REAR).equals(response),"stale guard rewrote history");
                seen|=1<<branch;
            }
        }
        test(seen==15,"missing named rearguard outcome "+seen);
    }
    private static void rear(int result){
        Campaign c=start(0,false);
        battle(c,0,true,false);
        pick(c,ROLL,3);battle(c,0,true,false);
        test(!pending(c,REAR),"early promotion");
        battle(c,0,true,true);
        int before=c.career.merit,fame=c.renown,food=c.cargo[0],n=c.parties.size();
        pick(c,REAR,1);
        test(c.mission.active()&&c.mission.type==FieldMission.REARGUARD&&c.mission.forecast(c)==3&&c.career.rank==2,"no rearguard");
        c=reload(c);
        int serial=c.mission.serial;
        c.command("auto",0,0);c.command("withdraw",serial+1,FieldMission.REARGUARD);c.command("release",0,0);
        test(c.mission.active()&&c.career.realm==0,"forged operation result");
        if(result==FieldMission.WITHDRAW)c.command("withdraw",serial,FieldMission.REARGUARD);
        else c.mission.settle(c,result,0,false,new int[4],0);
        c.mission.settle(c,FieldMission.SUCCESS,0,false,new int[4],0);
        boolean won=result==FieldMission.SUCCESS;
        test(!c.mission.active()&&c.encounter<0&&c.parties.size()==n&&c.career.merit==before+(won?4:0)&&
            c.renown==fame+(won?2:1)&&c.cargo[0]==food-(won?0:5)&&!pending(c,REAR),"rearguard settlement");
        test(c.mission.convalescent(c)==(result==FieldMission.INJURY),"convalescent status");
    }
    private static void postings(){
        int[] proof={2,2,4,6,7,6,5,6};
        for(int side=0;side<8;side++)for(int action=1;action<=3;action++){
            Campaign c=start(side,true);
            advance(c,11);
            test(c.career.rank==3&&pending(c,ORDERS)&&c.roll.falseName(),"commission not deferred");
            int general=Council.GENERAL[side],king=c.war.nations[side].ruler;
            int before=c.compact.proof(side),a=c.audience.bonds[king].trust,b=c.audience.bonds[general].trust;
            int ticket=choice(c,ORDERS,action).packet();
            pick(c,ORDERS,action);
            test(c.career.rank==4,"no commission");
            c=reload(c);
            String[] speakers={"奥德里克","芮娜","莫德","赫罗","伊蕾娜","乌尔夫","斐里斯","格兰","玛蕾克","铎林","芙岚","安瑟","萨弥尔","伊莎","托岚","阿莉芙"};
            String[] reply=Council.page(c,ORDERS).lines();
            int leader=action==1?king:general,second=action==1?general:king;
            if(action<3)test(reply.length==3&&reply[1].startsWith(speakers[leader]+"：“")&&reply[2].startsWith(speakers[second]+"：“"),
                "orders out of character "+side+"/"+action+" "+Arrays.toString(reply));
            else test(reply.length==3&&reply[1].startsWith("传令兵：“")&&reply[2].startsWith("你：“"),"third order "+side);
            if(action==3&&pendingRoute(c)){
                int site=Council.page(c,ERRAND).place();
                if(site>=0){if(site==c.here)place(c,(site+1)%48);place(c,site);}
                else for(int n=0;n<3;n++)nextDay(c);
            }
            test(!pendingRoute(c)&&c.stories.issued(general),"order unresolved "+side+"/"+action);
            stale(c,ORDERS,ticket);
            int expected=(proof[side]&(1<<(action-1)))!=0?1:0;
            test(c.compact.proof(side)==Math.max(before,expected),"duplicate/wrong proof "+side+"/"+action);
            test(!c.stories.militaryOrder(c,general,action,true),"can overwrite order");
            test(c.audience.bonds[king].trust==a+(action==1?2:action==2?-2:1)&&
                c.audience.bonds[general].trust==b+(action==1?-2:action==2?2:1),"allegiance "+side+"/"+action);
            for(int d=0;d<3;d++)nextDay(c);
            test(pending(c,ALIAS),"missing alias accusation");
            pick(c,ALIAS,action);
            if(action==3&&pendingRoute(c))place(c,Council.page(c,ERRAND).place());
            test(c.roll.falseName()==(action==2),"incorrect alias outcome");
        }
    }
    private static boolean pendingRoute(Campaign c){return Council.page(c,ERRAND)!=null;}
    private static void overlapping(){
        Campaign c=start(0,false);
        advance(c,10);
        test(c.stories.militaryOrder(c,1,2,true),"prior general order");
        advance(c,11);
        test(choice(c,ORDERS,3).hint().contains("亲战"),"duplicate general scene");
        int proof=c.compact.proof(0);
        pick(c,ORDERS,3);
        battle(c,0,true,false);
        test(pendingRoute(c),"automatic victory fulfilled personal mission");
        c=reload(c);
        c.intercept(4);
        c.finishBattle(true,new int[4],1,0,null,new FieldDeeds(0,0,0,0,-1,-1));
        test(!pendingRoute(c)&&proof==c.compact.proof(0),"double proof after live battle");
        c=start(1,false);advance(c,11);
        pick(c,ORDERS,3);test(pendingRoute(c),"missing delayed order");
        c.command("release",0,0);place(c,0);nextDay(c);
        c.command("oath",0,0);
        test(c.career.realm==0,"could not re-enlist");
        c.renown=60;c.career.merit=90;c.roll.sieges=3;c.roll.battles=17;
        for(int i=0;i<4;i++)c.roll.camp(c);
        test(pending(c,CHEERS),"rank after re-enlistment");
        place(c,21);
        test(c.stories.issued(Council.GENERAL[1])&&!c.stories.issued(Council.GENERAL[0]),"original order attributed to new army");
    }
    private static void seat(){
        Campaign c=start(0,false);
        advance(c,11);
        pick(c,ORDERS,1);
        c.renown=40;
        advance(c,17);
        test(pending(c,CHEERS)&&c.career.rank==4,"general qualification");
        pick(c,CHEERS,3);test(c.career.rank==5,"fifth rank");
        c.gold=719;c.command("grant",0,0);
        test(!choice(c,GRANT,1).available(),"accepted 719");
        c.gold=720;
        int grant=choice(c,GRANT,1).packet();
        int chosen=Council.page(c,GRANT).place();
        c.sites.get(chosen).faction=2;
        stale(c,GRANT,grant);
        c.sites.get(chosen).faction=0;
        c.audience.bonds[0].trust=12;
        int gift=choice(c,GRANT,3).packet();
        c.audience.bonds[0].trust=11;
        stale(c,GRANT,gift);
        c.audience.bonds[0].trust=12;
        int soldiers=c.count();
        pick(c,GRANT,3);
        test(c.career.rank==6&&c.gold==780&&c.count()==soldiers+2&&c.domain.held(c)==1,"grant");
        int first=c.career.grant;
        c.command("grant",0,0);
        test(!pending(c,GRANT)&&c.domain.held(c)==1,"unlimited titles");
        c.sites.get(first).lord=Council.GENERAL[0];
        c.command("grant",0,0);
        test(pending(c,GRANT)&&!choiceAt(c,GRANT,3),"restoration farming");
        pick(c,GRANT,6);c=reload(c);
        test(c.domain.held(c)==1&&c.gold==660&&c.count()==soldiers+2&&
             Council.page(c,GRANT).lines()[0].contains(register("照章执行")),"lost the first grant upon restoration");
    }
    private static boolean choiceAt(Campaign c,int id,int action){
        return Arrays.stream(Council.page(c,id).options()).anyMatch(o->(o.packet()&31)==action);
    }
    private static void nobody(){
        Campaign c=start(0,false);
        for(int i=0;i<3;i++)pick(c,350+i,1);
        c.command("hire",6,0);
        test(c.count()>0&&c.roll.ordinary(c,0)==c.count(),"imaginary comrade");
        advance(c,11);pick(c,ORDERS,1);
        c.renown=60;advance(c,17);pick(c,CHEERS,3);
        c.gold=2000;c.command("grant",0,0);pick(c,GRANT,1);
        test(c.roll.tactic(c).equals(register("领军勤王")),"vassal commission");
        var deed=c.chronicle.pages.get(0);
        test(deed.key==Chronicle.GRANT&&deed.title.contains(c.sites.get(c.career.grant).name)&&
             !deed.answer.isEmpty()&&c.chronicle.pages.stream().filter(e->e.detail.equals(deed.detail)).count()==1,
             "duplicate or incomplete deed");
        c.command("rebel",0,0);pick(c,BANNER,2);
        test(c.career.realm==CROWN&&c.career.rank==6&&c.roll.tactic(c).equals(register("军团会战")),"rebel still fights for former crown");
        var banner=c.chronicle.pages.get(0);
        test(banner.key==Chronicle.INDEPENDENCE&&!banner.answer.isEmpty()&&
             c.chronicle.pages.stream().filter(e->e.title.equals(banner.title)).count()==1,
             "duplicate or incomplete independence entry");
        for(int i=1;i<=5;i++){c.compact.localAid(c,i,20);c.compact.collect(c,i,1);}
        c.command("crown",0,0);pick(c,220,4);pick(c,CROWNED,3);
        test(c.career.rank==7&&c.roll.status(2)==Cohort.HOME,"companions required for crown");
    }
    private static void arrears(){
        for(int action=1;action<=3;action++){
            Campaign c=start(0,false);c.command("hire",6,0);c.renown=20;
            for(int i=0;i<3;i++){c.time+=PER_DAY;c.roll.day(c,false,7);}
            c.roll.camp(c);
            int money=c.gold,loyalty=c.career.loyalty,ready=c.count();
            int old=choice(c,ARREARS,action).packet();
            c.roll.day(c,false,7);stale(c,ARREARS,old);
            pick(c,ARREARS,action);
            if(action==1)test(c.gold==money-28&&c.career.loyalty==loyalty+5,"arrears cost");
            if(action==2){
                c.gold=0;for(int n=0;n<4;n++)nextDay(c);
                test(c.career.loyalty==loyalty-20,"repeated debt penalty");
            }
            if(action==3)test(c.count()==ready-2&&c.roll.member(c,0,2)==2,"dismissed named soldiers");
        }
    }
    private static void interrupted(){
        // An immediate commission used to replace an undelivered letter on the Red side.
        for(int side=0;side<8;side++){
            Campaign c=start(side,false);
            advance(c,11);
            for(int i=0;i<15&&!pending(c,MAIL);i++){
                if(pending(c,CAPTIVE))pick(c,CAPTIVE,3);
                if(pending(c,FLAG))pick(c,FLAG,1);
                nextDay(c);
            }
            test(pending(c,MAIL),"missing letter "+side);
            place(c,Council.CAPITAL[side]);
            c.gold=600;
            int packet=choice(c,ORDERS,3).packet(),money=c.gold;
            int target=Council.page(c,MAIL).place();
            test(target>=0&&target!=c.here&&c.sites.get(target).faction==side&&!c.sites.get(target).town,"delivery target "+side);
            pick(c,MAIL,3);
            test(pendingRoute(c)&&!choice(c,ORDERS,3).available(),"two active obligations "+side);
            c.command("council",ORDERS,packet);
            test(pending(c,ORDERS)&&!c.stories.issued(Council.GENERAL[side])&&c.gold==money,"stale order displaced letter");
            int original=c.compact.popularity(target);
            c=reload(c);
            place(c,target);
            test(!pendingRoute(c)&&c.compact.popularity(target)==original+10,"letter did not arrive");
            test(choice(c,ORDERS,3).available(),"commission still blocked");
            pick(c,ORDERS,3);
            test(c.career.rank==4,"commission not granted after delivery");
            c=reload(c);
        }
        Campaign c=start(0,false);
        advance(c,11);c.gold=600;
        for(int i=0;i<15&&!pending(c,MAIL);i++){
            if(pending(c,CAPTIVE))pick(c,CAPTIVE,3);
            nextDay(c);
        }
        test(pending(c,MAIL),"letter absent in delivery fallback case");
        for(var s:c.sites)if(!s.town&&s.faction==0)s.faction=2;
        test(!choice(c,MAIL,3).available(),"sent to an enemy village");
    }
    private static void finalNames(){
        Campaign c=start(0,true);
        advance(c,5);nextDay(c);
        battle(c,0,true,true);
        pick(c,SHARE,2);
        int before=c.renown;
        pick(c,ACCOUNT,2);
        test(c.roll.ghost()&&c.renown==before-1,"unsettled ration concealed");
        advance(c,11);pick(c,ORDERS,1);
        for(int day=0;day<3;day++)nextDay(c);
        c.gold=59;test(!choice(c,ALIAS,2).available(),"unpaid identity");
        c.gold=60;pick(c,ALIAS,2);
        c.playerName="纪平";
        c=reload(c);
        test(c.roll.ghost()&&c.roll.falseName()&&c.gold==0,"unresolved choices after save");
        c.compact.congress.ending.signed(c,false,false,5);
        int id=Afterword.ID;
        pick(c,id,1);
        if(choiceAt(c,id,4))pick(c,id,4);
        pick(c,id,1);
        String words=String.join("",Council.page(c,id).lines());
        int first=words.indexOf(REGISTER.approved("Afterword","Q117")),alias=words.indexOf(REGISTER.approved("Afterword","Q118"));
        test(first>=0&&alias>first&&words.indexOf(REGISTER.approved("Afterword","Q119")+"纪平"+REGISTER.approved("Afterword","Q120"))>alias,"personal choices missing from final names: "+words);
    }
    private static void enlistmentWindow(){
        Campaign c=start(0,false);
        c.morale=0;
        for(int seed=1;seed<=24;seed++){
            c.seed=seed;
            test(!c.roll.cohort.guard(c,true)&&c.roll.status(1)==Cohort.WOUNDED,"unprotected rear party");
            c.time+=7*PER_DAY;c.roll.cohort.day(c);
            test(c.count()==3&&c.roll.status(1)==Cohort.READY,"lost protected soldier");
        }
    }
    private static String lines(Campaign c,int id){
        return String.join("\n",Council.page(c,id).lines());
    }
    private static void firstRoll(){
        // The scout belongs to the camp. Real casualties alone determine who holds up the bowl.
        String[] bowl={"阿粟","小杵","阿粟","小杵","阿粟","石满","阿粟",REGISTER.text("Cohort","伙夫")};
        String[] writer={"小杵","小杵","小杵","小杵","阿粟","石满","阿粟",REGISTER.text("Cohort","文书")};
        for(int mask=0;mask<8;mask++){
            Campaign c=start(0,(mask&1)!=0);
            test(lines(c,OATH).endsWith(register(" 募兵官：“你们跟吴大槐一灶吃饭。他在前头探路，开饭才回来。”")),"missing scout "+mask);
            test(!c.roll.rollPending()&&c.roll.rollDecision()==0,"premature roll");
            battle(c,mask,(mask&2)==0,false);
            test(c.roll.rollPending()&&c.roll.rollDecision()==0&&c.message.endsWith(dispatch("。打开军旅故事，")+dispatch("第一次点名待答复"))&&
                c.message.contains(dispatch("本队阵亡 ")+0+REGISTER.slot(7142,"Campaign","string"," 人")),"no truthful first-battle notice "+mask+" "+c.message);
            c=reload(c);
            int wounded=Integer.bitCount(mask);
            test(c.count()==3-wounded&&c.company.injured(c)==wounded&&c.company.occupied(c)==3,"scout took a seat "+mask);
            String expected=String.join("\n",rollLine("E078"),rollLine("E079"),rollLine("E080"),
                rollLine("E081"),rollLine("E082"),speech(bowl[mask],rollLine((mask&1)==0?"E083":"E084")),rollLine("E085"));
            test(lines(c,ROLL).equals(expected),"bowl "+mask+" "+lines(c,ROLL));
            test(lines(c,SERVICE).startsWith(rollLine("E070"))&&lines(c,SERVICE).contains(REGISTER.text("Payroll"," 银，每日发饷 ")), "roll reminder");
            test(choice(c,ROLL,1).hint().equals(register("面包 +3 份，士气 +10 点，军粮册留下假账"))&&
                choice(c,ROLL,2).label().equals(register("阵亡"))&&choice(c,ROLL,2).hint().equals(occurrence(14400,"声望 +1 点，军功 +2 点"))&&
                choice(c,ROLL,3).hint().equals(occurrence(14402,"付 12 银，声望 +2 点，士气 +5 点")),"roll prompts");
            int action=switch(mask){case 0,1,3,5->1;case 2,4,7->2;default->3;};
            int morale=c.morale,fame=c.renown,silver=c.gold,merit=c.career.merit,bread=c.cargo[0];
            pick(c,ROLL,action);
            String answer=switch(action){
                case 1->register("军需官：“吴大槐，一份。拿走，下一个。” ")+speech(bowl[mask],register("给他盛好了，就放在那儿。谁也没动。"));
                case 2->register("点名官：“村名写清楚。写错了，抚恤送不到他家。” ")+speech(writer[mask],register("知道。我慢点写。"));
                default->register("点名官：“垫的？册子上可没有这一项。” ")+speech(writer[mask],register("那就在底下另写一行。"));
            };
            String tail=switch(action){
                case 1->register("面包 +3 份，士气 +10 点")+"\n"+rollLine("E068");
                case 2->occurrence(14340,"声望 +1 点，军功 +2 点");
                default->occurrence(14341,"付 12 银，声望 +2 点，士气 +5 点");
            };
            c=reload(c);
            test(c.roll.rollDecision()==action&&!c.roll.rollPending()&&lines(c,ROLL).endsWith(answer.replace("” ","”\n")+"\n"+tail)&&
                    !lines(c,SERVICE).contains(rollLine("E070")),"wrong roll response "+mask);
            test(c.gold==silver-(action==3?12:0)&&c.cargo[0]==bread+(action==1?3:0)&&c.roll.ghost()==(action==1)
                &&c.renown==fame+action-1&&c.career.merit==merit+(action==2?2:0)
                &&c.morale==Math.min(100,morale+(action==1?10:action==3?5:0)),"wrong roll award "+mask);
        }
        Campaign c=start(0,false);
        battle(c,1,true,false);
        int ticket=choice(c,ROLL,1).packet();
        battle(c,4,true,false);stale(c,ROLL,ticket);
        test(!c.message.contains(dispatch("第一次点名待答复"))&&c.roll.rollPending(),"repeat notice");
        test(lines(c,ROLL).contains(speech("石满",rollLine("E084"))),"second battle did not update the witness");
        battle(c,0,true,true);c.roll.camp(c);
        test(c.career.rank==1&&!pending(c,REAR)&&pending(c,ROLL),"unanswered roll promoted recruit");
        ticket=choice(c,ROLL,1).packet();
        c.command("release",0,0);c=reload(c);stale(c,ROLL,ticket);
        var retired=choice(c,ROLL,1);
        test(!retired.available()&&retired.blocked().equals(register("已离营，不能代领"))&&choice(c,ROLL,3).available(),"retired soldier's options");
        int bread=c.cargo[0];
        c.command("council",ROLL,retired.packet());
        test(!c.roll.ghost()&&bread==c.cargo[0]&&pending(c,ROLL),"retired soldier claimed rations");
        c.gold=11;test(!choice(c,ROLL,3).available(),"no money for relief");
        pick(c,ROLL,2);test(!pending(c,ROLL),"retired soldier could not report a death");
    }
    private static Campaign veteran(int roll){
        Campaign c=start(0,false);
        for(int n=1;n<=3;n++){
            nextDay(c);battle(c,0,true,n==3);
            if(n==1)pick(c,ROLL,roll);
        }
        test(lines(c,REAR).contains(speech("石满",rollLine("E087"))),"late promotion quote");
        pick(c,REAR,3);
        for(int day=0;day<12&&!pending(c,MAIL);day++){
            if(pending(c,CAPTIVE))pick(c,CAPTIVE,3);
            nextDay(c);
        }
        test(c.career.rank==2&&pending(c,MAIL),"no veteran letter");
        return c;
    }
    private static void reachShare(Campaign c){
        for(int n=4;n<=6;n++){nextDay(c);battle(c,0,true,n==6);}
    }
    private static void letters(){
        String[] opening={rollLine("E054"),rollLine("E055"),rollLine("E056"),rollLine("E057")};
        // Read the letter before, between and after the two decisions over the same debt.
        for(int route=0;route<7;route++){
            Campaign c=veteran(route==2||route==3?route:1);
            if(route==1||route>=4)reachShare(c);
            int earlier=choice(c,MAIL,1).packet();
            if(route==1||route==4||route==5){
                pick(c,SHARE,1);
                if(route!=5){
                    pick(c,ACCOUNT,route==1?1:2);
                    stale(c,MAIL,earlier);
                }
            }
            c=reload(c);
            if(route!=2&&route!=3)test(c.roll.rollDecision()==1&&lines(c,ROLL).endsWith(
                rollLine(route==1?"E069":"E068")),"stale ration statement "+route);
            test(lines(c,MAIL).equals("小杵：“"+opening[route<4?route:0]+"”"),"wrong opening "+route+" "+lines(c,MAIL));
            int old=route==6?choice(c,SHARE,1).packet():-1;
            int fame=c.renown;
            pick(c,MAIL,1);
            String truthful=speech("小杵",register("我写了四遍，想换个说法。换来换去，还是‘阵亡’。"))+
                (route==4?"\n"+speech("小杵",register("信照实写了，册子上他可还活着。哪天他家里人找来，你自己说。")):"");
            test(c.renown==fame+1&&lines(c,MAIL).endsWith(truthful),"truthful reply "+route+" "+lines(c,MAIL));
            test(pending(c,ACCOUNT)==(route==0||route>=5),"account issued twice or missed "+route);
            if(route==0||route>=5){
                c=reload(c);
                test(c.roll.urgent()==ACCOUNT&&Council.entries(c,2).get(0).id()==ACCOUNT,"ration priority");
                if(route==0)reachShare(c);
                if(route==6)stale(c,SHARE,old);
                test(!pending(c,SHARE)&&c.career.rank==(route==5?3:2),"promotion skipped ration inquiry");
                int paid=c.gold;
                pick(c,ACCOUNT,1);
                test(!c.roll.ghost()&&c.gold==paid-12,"wrong accounting");
                test(lines(reload(c),ROLL).endsWith(register("面包 +3 份，士气 +10 点")+"\n"+rollLine("E069")),"stale account result");
                if(route!=5){
                    if(route==6)stale(c,SHARE,old);
                    test(!lines(c,SHARE).contains("吴大槐"),"settled debt blamed on scout");
                    pick(c,SHARE,1);
                }
                test(!pending(c,ACCOUNT)&&c.career.rank==3,"a second ration inquiry");
            }
        }
    }
    private static void personalVoice(){
        Campaign c=veteran(2);
        int mail=choice(c,MAIL,1).packet();
        pick(c,352,1);
        test(!pending(c,MAIL),"absent letter writer");
        place(c,0);pick(c,352,4);
        for(int i=0;i<10&&!pending(c,MAIL);i++)nextDay(c);
        test(pending(c,MAIL),"returning writer lost the letter");
        stale(c,MAIL,mail);
        pick(c,MAIL,2);reachShare(c);pick(c,SHARE,1);
        for(int i=0;i<12&&!pending(c,FLAG);i++){
            if(pending(c,CAPTIVE))pick(c,CAPTIVE,3);
            nextDay(c);
        }
        int flag=choice(c,FLAG,1).packet();
        battle(c,2,false,false);stale(c,FLAG,flag);
        test(!pending(c,FLAG),"other speaker claimed the flag");
        c=start(0,false);
        battle(c,2,true,false);pick(c,ROLL,2);
        battle(c,0,true,false);battle(c,0,true,true);
        test(lines(c,REAR).contains(rollLine("E088"))&&!lines(c,REAR).contains("姓石"),"substitute claimed Shiman's name");
        pick(c,REAR,3);
        for(int i=0;i<10&&!pending(c,MAIL);i++){
            if(pending(c,CAPTIVE))pick(c,CAPTIVE,3);
            nextDay(c);
        }
        battle(c,4,false,false);
        test(!pending(c,MAIL),"casualty still writing letters");
    }
    private static void rollHistory(){
        for(int route=0;route<=3;route++){
            Campaign c=Campaign.create(143748);
            c.storyVersion=0;c.roll=new MusterRoll();c.roll.migrate(c);c=reload(c);
            int bread=c.cargo[0],gold=c.gold,merit=c.career.merit,fame=c.renown,morale=c.morale;
            if(route==0)pick(c,RECORD,2);
            else{
                pick(c,RECORD,1);pick(c,RECORD,1);pick(c,RECORD,route);pick(c,RECORD,1);
            }
            c=reload(c);
            String answer=route==1?occurrence(14631,"替吴大槐答到"):route==3?occurrence(14632,"垫付抚恤"):occurrence(14633,"如实报亡");
            test(!c.roll.rollPending()&&c.roll.rollDecision()==0&&lines(c,ROLL).equals(answer),
                "legacy answer presented as a new decision "+route);
            test(c.cargo[0]==bread&&c.gold==gold&&c.career.merit==merit&&c.renown==fame&&c.morale==morale,
                "reward for a legacy answer "+route);
        }
        Campaign c=start(0,false);
        String[] brief={"阿粟管做饭，开饭前总要把碗数一遍。","石满站队的时候，总要往前多站半步。","小杵常替不识字的人写信，自己的那封还没写完。"};
        for(int i=0;i<3;i++)brief[i]=REGISTER.text("Cohort",brief[i]);
        for(int i=0;i<3;i++)test(lines(c,350+i).equals(brief[i]),"missing individual biography "+i);
        pick(c,350,1);test(!lines(c,350).contains(brief[0]),"retired soldier on duty");
    }
    private static void banners(){
        String eligibility=rollLine("E071");
        Campaign c=Campaign.create(143748);pick(c,INTRO,2);
        test(!lines(c,SERVICE).contains(eligibility),"civilian promotion notice");
        for(int i=1;i<=3;i++){
            nextDay(c);battle(c,0,true,false);
            if(pending(c,ROLL))pick(c,ROLL,1);
        }
        pick(c,SERVICE,3);pick(c,BANNER,3);c=reload(c);
        test(c.career.rebel()&&c.career.rank==0&&!lines(c,SERVICE).contains(eligibility),"unranked rebel");
        c.renown=Math.max(10,c.renown);c.troops[0]+=5-c.count();
        place(c,9);c.command("invest",0,0);
        test(c.domain.siege==9&&c.career.rank==0,"unranked rebels could not lead the siege");

        c=start(0,false);test(lines(c,SERVICE).contains(eligibility),"recruit promotion notice");
        advance(c,3);
        test(c.career.rank==2&&c.chronicle.pages.get(0).title.equals(REGISTER.text("Career","晋升")+REGISTER.text("Career","老兵")),"regular service promotion");
        pick(c,SERVICE,3);
        test(!choiceAt(c,BANNER,1)&&choiceAt(c,BANNER,5),"distant king must receive a letter");
        pick(c,BANNER,5);
        test(c.career.rebel()&&lines(c,SERVICE).contains(eligibility),"veteran rebel promotion notice");
        reachShare(c);c.roll.camp(c);
        int gold=c.gold;pick(c,SHARE,1);
        var entry=c.chronicle.pages.get(0);
        test(c.career.rank==3&&c.career.rebel()&&c.gold==gold+36&&entry.key==Chronicle.PROMOTION+1&&
             entry.title.equals(REGISTER.text("Career","义军整编"))&&entry.detail.equals(entry.title+
                 REGISTER.text("Career","，赏银 ")+36+REGISTER.text("Career"," 银，新军装已入行囊"))&&
             !lines(c,SERVICE).contains(eligibility),"reorganisation confused with first raising the banner");
    }
    public static void main(String[] args){
        banners();
        firstRoll();withdrawBeforeRoll();rollHistory();letters();personalVoice();
        interrupted();finalNames();enlistmentWindow();
        actualMuster();choices();protect();loss();postings();overlapping();seat();nobody();arrears();
        guardReplies();rear(FieldMission.WITHDRAW);rear(FieldMission.INJURY);rear(FieldMission.SUCCESS);
        System.out.println("Personal service checks "+checks+" · reloads "+reloads+" · eight nations, 24 orders, four named guard outcomes");
    }
}
