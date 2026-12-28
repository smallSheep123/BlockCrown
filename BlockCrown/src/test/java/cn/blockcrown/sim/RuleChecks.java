package cn.blockcrown.sim;

import java.util.*;
import static cn.blockcrown.sim.Dominion.*;

/** Walk real command paths. The career route below starts from the exact player opening state. */
public final class RuleChecks {
    static int checks;
    static boolean trace;
    static void check(boolean ok,String reason){
        checks++;
        if(!ok)throw new AssertionError(reason);
    }
    static void finish(Campaign c){
        int step=0;
        while(!c.paused&&c.encounter<0&&++step<6400)c.tick();
        check(step<6400,"campaign stuck "+c.message);
    }
    static void cmd(Campaign c,String op,int a,int b){
        if(trace)System.out.println("cmd "+op+" "+a+" "+b);
        c.command(op,a,b);
    }
    static void cmd(Campaign c,String op){cmd(c,op,0,0);}
    static void resolve(Campaign c){
        for(int i=0;i<10;i++){
            int id=c.roll.urgent();
            if(id<0)break;
            int choice=switch(id){
                case 302,306->2;
                case 303->3;
                case 350,351,352->6;
                default->1;
            };
            var option=ServiceSteps.choice(c,id,choice);
            if(!option.available())break;
            ServiceSteps.pick(c,id,choice);
        }
        if(c.company.prisoners>0)cmd(c,"pardon");
    }
    static void play(Campaign c){
        finish(c);
        if(c.encounter>=0){
            var opponent=c.parties.get(c.encounter);
            if(opponent.kind==NOBLE&&opponent.count>c.count()&&c.domain.siege<0){
                int engagements=c.battles;
                cmd(c,"flee");
                check(c.battles==engagements&&c.encounter<0&&c.paused,"bad disengagement");
                return;
            }
            int before=c.victories;
            cmd(c,"auto");
            check(c.victories>before,"unexpected defeat "+c.log);
            resolve(c);
        }
    }
    static void returnHome(Campaign c,int fief){
        cmd(c,"visit",fief,0);play(c);
        for(int i=0;i<5&&c.here!=fief;i++){
            if(c.resumeX>=0)cmd(c,"resume",c.resumeX,c.resumeY);
            else if(c.paused&&!c.path.isEmpty())cmd(c,"pause");
            else break;
            play(c);
        }
    }
    // War may have burned the newly granted village. Buy a real consignment
    // from the nearest open market and carry the paid materials back.
    static void construction(Campaign c,int fief){
        int seller=-1;double best=Double.POSITIVE_INFINITY;
        for(int i=0;i<c.sites.size();i++){
            var market=c.sites.get(i);
            if(market.faction!=c.career.realm||!TradeGuide.open(c,i)||market.stock[2]<8||market.stock[5]<3)continue;
            double distance=Math.hypot(c.x-market.x,c.y-market.y);
            if(distance<best){seller=i;best=distance;}
        }
        check(seller>=0,"no reachable supplier for "+c.sites.get(fief).name);
        if(seller!=c.here)returnHome(c,seller);
        check(c.here==seller&&TradeGuide.open(c,seller),"supplier unavailable "+c.log);
        cmd(c,"treat");
        if(c.load()+11>c.capacity())cmd(c,"sell",0,c.load()+11-c.capacity());
        var market=c.sites.get(seller);
        int timber=market.stock[2],iron=market.stock[5],silver=c.gold;
        cmd(c,"buy",2,8);cmd(c,"buy",5,3);
        check(c.gold<silver&&market.stock[2]==timber-8&&market.stock[5]==iron-3&&c.cargo[2]>=8&&c.cargo[5]>=3,
            "materials not purchased "+c.log);
        if(seller!=fief)returnHome(c,fief);
        check(c.here==fief,"did not return with supplies "+c.log);
        silver=c.gold;timber=c.cargo[2];iron=c.cargo[5];
        cmd(c,"works");
        check(silver-c.gold==55&&timber-c.cargo[2]==8&&iron-c.cargo[5]==3,"construction not paid");
    }
    static void service(long seed){
        Campaign c=Campaign.create(seed);
        cmd(c,"speed",4,0);
        check(c.domain.held(c)==0,"starts landless");
        ServiceSteps.enrol(c);check(c.career.rank==1&&c.career.realm==0,"enlist");
        resolve(c);
        cmd(c,"hire",6,0);
        cmd(c,"buy",0,10);
        int rank=1;
        for(int n=0;n<56&&c.career.rank<6;n++){
            int home=Dominion.closest(c,c.x,c.y,c.career.realm,false);
            check(home>=0,"no allied territory "+c.day());
            if(c.here!=home){
                cmd(c,"visit",home,0);play(c);if(c.here!=home)continue;
            }
            resolve(c);
            if(c.career.rank==5&&c.renown>=40&&c.gold>=720){
                cmd(c,"grant");ServiceSteps.pick(c,307,2);
            }
            if(c.career.rank>=6)break;
            if(c.foodDays()<3)cmd(c,"buy",0,12);
            // Officers now face detachments of thirteen veterans. Refill a real
            // squad before accepting the next order, leaving a pay reserve.
            if(c.count()<(c.career.rank>=4?11:7)&&c.gold>=130)cmd(c,"hire",4,0);
            if(c.troops[0]>0&&c.xp>=8&&c.gold>=80&&c.troops[1]<5)cmd(c,"upgrade",1,1);
            if(c.career.lastDuty==c.day()){cmd(c,"wait",Math.max(1,24-c.hour()),0);play(c);}
            if(c.here<0||c.sites.get(c.here).faction!=c.career.realm)continue;
            cmd(c,"patrol");
            play(c);resolve(c);
            check(c.career.rank>=rank,"demotion");
            rank=c.career.rank;
            System.out.println("campaign="+seed+" day="+c.day()+" post="+c.career.position()+" fame="+c.renown+
                " merit="+c.career.merit+" silver="+c.gold+" wins="+c.victories+" men="+c.count());
        }
        check(c.career.rank==6&&c.domain.held(c)>0,"no fief "+c.log);
        check(c.roll.battles>=17&&c.roll.sieges>=3&&c.career.merit>=90&&c.renown>=40,"missing general requirements");
        int fief=c.domain.home(c);
        if(c.here!=fief)returnHome(c,fief);
        check(c.here==fief,"could not enter fief "+fief+" at "+c.x+","+c.y+" log "+c.log+" · "+c.message);
        var s=c.sites.get(fief);
        int n=s.guards()+c.count();
        cmd(c,"garrison",0,1);cmd(c,"garrison",0,-1);
        check(n==s.guards()+c.count(),"manufactured troops");
        cmd(c,"tax",2,0);
        check(s.tax==2,"tax");
        int silver=c.gold;
        cmd(c,"works");check(s.work==0&&silver==c.gold,"free building");
        for(int i=0;i<22&&(c.gold<1350||c.renown<64||c.day()<=c.career.yearOfSeal);i++){
            if(c.foodDays()<2)cmd(c,"buy",0,10);
            if(c.career.lastDuty==c.day()){cmd(c,"wait",24-c.hour(),0);play(c);}
            cmd(c,"patrol");play(c);
            if(c.here!=fief)returnHome(c,fief);
            resolve(c);
        }
        check(c.career.distinctions>=1,"unearned general");
        if(!s.town){
            construction(c,fief);
            check(s.work>0,"no seat "+c.log);
        }
        int old=c.career.realm;
        // Muster the actual fief garrison and volunteers, then take a town by force.
        boolean supplied=TradeGuide.open(c,fief);
        if(supplied)cmd(c,"hire",8,0);
        for(int arm=0;arm<4;arm++)for(int i=s.watch[arm];i>1;i--)cmd(c,"garrison",arm,-1);
        if(supplied)cmd(c,"buy",0,30);
        cmd(c,"upgrade",1,5);
        if(supplied)cmd(c,"issue",1,1);
        int target=-1;
        for(int i=0;i<c.sites.size();i++){
            var town=c.sites.get(i);
            if(!town.town||town.faction!=old)continue;
            if(target<0||Math.hypot(c.x-town.x,c.y-town.y)<Math.hypot(c.x-c.sites.get(target).x,c.y-c.sites.get(target).y))target=i;
        }
        check(target>=0,"no town to occupy");
        // Finish preparations and reach the town while the gates still admit us.
        for(int i=0;i<c.sites.size()&&c.count()<21;i++){
            var centre=c.sites.get(i);
            if(i==target||centre.faction!=old||centre.recruits==0||!TradeGuide.open(c,i))continue;
            returnHome(c,i);
            if(c.here!=i||!TradeGuide.open(c,i))continue;
            cmd(c,"hire",8,0);
            if(!supplied){cmd(c,"buy",0,30);cmd(c,"issue",1,1);supplied=true;}
        }
        returnHome(c,target);
        if(c.here==target&&TradeGuide.open(c,target))cmd(c,"hire",8,0);
        cmd(c,"upgrade",1,6);cmd(c,"treat");
        check(c.company.uses(1),"muster without infantry equipment");
        System.out.println("muster "+Arrays.toString(c.troops)+" target="+c.here+" budget="+c.gold);
        cmd(c,"rebel");ServiceSteps.pick(c,309,2);
        check(c.career.realm==CROWN&&s.faction==CROWN&&c.domain.hostile(CROWN,old),"rebellion");
        resolve(c);cmd(c,"crown");
        check(!ServiceSteps.choice(c,220,1).available(),"one village became a kingdom");
        check(c.here==target,"interrupted before reaching town "+c.log);
        var town=c.sites.get(target);
        // A recent reconquest may keep this town under its four-day guarantee.
        // Verify the refusal and wait on the normal campaign clock, even if
        // delivery of a military dispatch interrupts one of the waits.
        if(town.protectedUntil>c.time){
            int purse=c.gold,expiry=town.protectedUntil;
            String delay=assaultDelay(c,target);
            cmd(c,"invest");
            check(!delay.isEmpty()&&c.message.equals(delay)&&c.domain.siege<0,"unprotected new flag "+c.message);
            cmd(c,"ram",1,0);
            check(c.domain.ram==0&&c.domain.buildUntil<0&&c.gold==purse,"bought a ram without a camp");
            for(int i=0;i<8&&c.time<expiry;i++){
                int left=(expiry-c.time+Campaign.PER_HOUR-1)/Campaign.PER_HOUR;
                cmd(c,"wait",Math.min(24,left),0);play(c);resolve(c);
            }
            check(c.time>=expiry&&c.here==target&&town.faction==old&&assaultDelay(c,target).isEmpty(),
                "new flag never became attackable "+c.message);
        }
        cmd(c,"invest");cmd(c,"ram",1,0);play(c);
        for(int i=0;i<6&&c.domain.siege==target&&c.domain.ram!=2;i++){cmd(c,"wait",3,0);play(c);}
        check(c.here==target&&c.domain.marshal<0,"wrong siege camp "+c.message);
        check(c.domain.ram==2&&c.domain.siege==target,"no siege equipment "+c.log);
        System.out.println("siege "+town.name+" attackers="+Arrays.toString(c.troops)+" guards="+town.guards()+
            " money="+c.gold+" renown="+c.renown);
        cmd(c,"storm");play(c);resolve(c);
        check(town.lord==HOLDER&&s.lord==HOLDER&&c.career.rank==6,"no holding after storm "+c.log);
        // Post the ordinary troops to keep the new town safe. Named comrades
        // remain on the march and still need food and pay for the next 28 days.
        for(int arm=0;arm<4;arm++)for(int n1=c.roll.ordinary(c,arm);n1>0;n1--)cmd(c,"garrison",arm,1);
        if(c.company.injured()>0){
            cmd(c,"treat");
            for(int arm=0;arm<4;arm++)for(int n1=c.roll.ordinary(c,arm);n1>0;n1--)cmd(c,"garrison",arm,1);
        }
        check(ServiceSteps.choice(c,220,1).available(),"missing crown "+Arrays.toString(Council.page(c,220).lines()));
        ServiceSteps.pick(c,220,1);resolve(c);
        check(c.career.rank==7&&c.gear.owns(0,5)&&c.gear.worn[1]==5,"coronation "+c.log);
        check(c.gear.armor()<=20,"armour overflow");
        var history=c.chronicle.pages;
        check(history.stream().anyMatch(e->e.title.equals("冠石")&&e.answer.equals("自己戴上")),"missing royal decision");
        check(Council.page(c,301).lines()[0].contains("真名"),"missing original reply");
        for(int k=Chronicle.START;k<=Chronicle.CROWN;k++){
            int key=k;
            check(history.stream().filter(e->e.key==key).count()==1,"lost life event "+k);
        }
        check(Council.page(c,305).options().length==0&&Council.page(c,305).lines().length>0,"choice not recorded");
        check(history.stream().anyMatch(e->e.key==Chronicle.CROWN&&e.rank==7&&e.realm==CROWN),"king");
        check(history.get(history.size()-1).key==Chronicle.START,"missing origin");
        int before=c.gold;
        cmd(c,"treaty",old,0);
        check(c.domain.hostile(CROWN,old)&&c.gold==before,"peace without terms");
        c.war.nations[old].wear=92;
        ServiceSteps.pick(c,Relations.DRAFT+old,PeaceTerms.SEND);
        check(!c.domain.hostile(CROWN,old)&&c.gold==before-120,"negotiated peace");
        cmd(c,"treaty",old,1);check(c.domain.hostile(old,CROWN),"war");
        System.out.println("crowned day="+c.day()+" silver="+c.gold+" fief="+s.name+" chapters="+Council.entries(c,2).stream().filter(e->e.status().equals("往事")).count());
    }
    static void siege(){
        Campaign c=Campaign.create(143748);
        c.parties.clear();
        c.troops=new int[]{3,12,6,3};c.renown=62;c.gold=550;c.xp=120;c.cargo[0]=33;
        var site=c.sites.get(1);
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        int cash=c.gold;
        cmd(c,"invest");check(c.domain.siege==1,"camp");
        cmd(c,"ram");check(c.domain.ram==0&&c.gold==cash,"free ram");
        cmd(c,"ram",1,0);check(c.domain.ram==1&&c.gold==cash-85,"pay engineers");
        cmd(c,"ram",1,0);check(c.gold==cash-85,"duplicate ram");
        cmd(c,"visit",3,0);check(c.here==1&&c.path.isEmpty(),"teleport");
        finish(c);check(c.domain.ram==2,"construction");
        cmd(c,"storm");check(c.encounter>=0,"storm");
        cmd(c,"auto");check(c.domain.siege<0&&site.faction==CROWN&&site.lord==HOLDER&&site.guards()==4,"ownership");
        int men=site.guards()+c.count();
        cmd(c,"auto");check(site.guards()+c.count()==men,"duplicated capture");
        c.cargo[2]=8;c.cargo[5]=3;cmd(c,"works");
        check(site.work==1&&c.cargo[2]==0&&c.cargo[5]==0,"blueprint");
    }
    static void war(){
        Campaign c=Campaign.create(7081);
        c.gold=5000;c.cargo[0]=2000;cmd(c,"speed",4,0);
        for(int i=0;i<30;i++){
            cmd(c,"wait",24,0);finish(c);
            if(c.encounter>=0)cmd(c,"flee");
            for(int a=0;a<=CROWN;a++)for(int b=0;b<=CROWN;b++)
                check((a!=b||!c.domain.hostile(a,b))&&c.domain.hostile(a,b)==c.domain.hostile(b,a),"treaty");
            for(var p:c.parties)check(p.count>=0,"negative army");
            for(var s:c.sites)check(s.guards()>=0&&s.faction>=0&&s.faction<=CROWN&&s.wall>=0&&s.wall<=100,"ledger");
        }
        System.out.println("30 days sieges="+c.domain.sieges+" conquests="+c.domain.conquests+
            " truces/war="+c.domain.treaties+" clashes="+c.domain.battles);
        check(c.domain.sieges>=2&&c.domain.conquests>=2&&c.domain.battles>0,"frozen war");
        check(c.war.lastWeek==WarCouncil.week(c)&&c.domain.nextTreaty>c.day(),"stalled council");

        // The original wars now have separate hearings. Exercise ordinary
        // diplomacy on three additional borders with both sides exhausted.
        Campaign tired=Campaign.create(7081);
        int[][] borders={{0,3},{1,4},{5,6}};
        for(int[] pair:borders){
            int a=pair[0],b=pair[1];
            check(tired.war.adjacent(tired,a,b)&&tired.war.declare(tired,a,b),"open second front");
            tired.war.nations[a].wear=tired.war.nations[b].wear=80;
        }
        check(tired.domain.treaties==0,"declarations counted as peace");
        int firstCouncil=tired.day();
        cmd(tired,"wait",24,0);finish(tired);
        check(tired.domain.treaties==3,"missing negotiated ceasefires");
        for(int[] pair:borders){
            int a=pair[0],b=pair[1];
            check(!tired.domain.hostile(a,b)&&!tired.domain.hostile(b,a)&&tired.war.trading(tired,a,b),
                "ceasefire did not reopen trade");
            check(tired.war.truce(a,b)==firstCouncil+112&&!tired.war.declare(tired,b,a),
                "ceasefire did not hold for sixteen weeks");
        }
        cmd(tired,"wait",24,0);finish(tired);
        check(tired.domain.treaties==3,"ceasefire counted again");
    }
    static void individuality(){
        Campaign c=Campaign.create(324);
        cmd(c,"oath");ServiceSteps.pick(c,301,2);
        int n=c.gold;
        cmd(c,"reply",1,1);check(n==224&&n==c.gold&&c.roll.falseName(),"double payment");
        c.victories=2;c.gold=300;c.career.offer(c);cmd(c,"reply",3,1);
        check(c.career.story==0&&c.gold==300,"obsolete letter was offered");
        int purse=c.gold;
        cmd(c,"wear",1,5);cmd(c,"wear",0,-1);cmd(c,"wear",99,900);
        check(c.gold==purse&&!c.gear.owns(1,5),"invalid purchases");
        cmd(c,"wear",0,2);cmd(c,"wear",0,2);check(c.gold==purse-42&&c.gear.armor()==6,"repeated purchase");
        cmd(c,"release");check(c.career.realm==-1,"retirement");
        cmd(c,"oath");check(c.career.realm==-1,"no oath farming");
    }
    public static void main(String[] args){
        if(args.length>0&&args[0].equals("--trace")){trace=true;service(143748);return;}
        siege();war();individuality();
        for(long seed:new long[]{143748,81745,20261227,12})service(seed);
        System.out.println("Rule checks passed "+checks);
    }
}
