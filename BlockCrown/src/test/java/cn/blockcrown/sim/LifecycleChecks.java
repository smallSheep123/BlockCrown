package cn.blockcrown.sim;

import java.util.*;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;

/** Cross-system contracts which are easy to break while changing AI or the UI. */
public final class LifecycleChecks {
    private static int assertions;
    private static void require(boolean b,String text){
        assertions++;
        if(!b)throw new AssertionError(text);
    }
    private static void oldLedger(){
        Campaign old=Campaign.create(94123);
        old.sites.subList(8,old.sites.size()).clear();
        old.parties.subList(11,old.parties.size()).clear();
        for(var p:old.parties){
            p.x/=3;p.y/=3;
            if(p.kind==0)p.destination=3;
        }
        old.gold=511;old.time=11219;old.cargo[2]=7;old.troops[3]=4;
        old.renown=61;old.xp=63;old.questTo=5;old.deadline=12522;old.encounter=5;
        old.sites.get(7).stock[0]=45;old.sites.get(6).cash=481;
        Campaign c=Campaign.migrate(old);
        require(c.chronicle.pages.size()==1&&c.chronicle.pages.get(0).gold==511,"untruthful migration");
        require(c.time==old.time&&c.gold==511&&c.xp==63&&c.renown==61,"ledger");
        require(c.questTo==5&&c.deadline==12522&&c.encounter==5&&c.paused,"mission");
        require(c.here==0&&c.x==72&&c.y==147,"home");
        require(c.count()==7&&c.cargo[2]==7&&c.troops[3]==4,"military assets");
        require(c.sites.size()==48&&c.parties.size()==48&&c.domain.nextTreaty==c.day()+6,"new seats");
        for(int i=0;i<8;i++){
            var a=c.sites.get(i);var b=old.sites.get(i);
            require(a.cash==b.cash&&Arrays.equals(a.stock,b.stock)&&a.stock!=b.stock,"merchant paid twice");
        }
        c.command("flee",0,0);
        require(c.encounter==-1,"legacy battle");
        old.here=-1;old.x=31.5;old.y=46.2;old.encounter=-1;
        Campaign wayfarer=Campaign.migrate(old);
        require(Terrain.atlas(old.seed).connected(round(wayfarer.x),round(wayfarer.y)),"bad chart after migration");
    }
    private static void alliedSiege(){
        Campaign c=Campaign.create(482);
        ServiceSteps.enrol(c);c.career.rank=5;
        c.setFoot(Realm.PLACES[8].bx(),Realm.PLACES[8].bz(),true);
        require(c.domain.hostile(c.career.realm,c.sites.get(8).faction),"hostile marches");
        int silver=c.gold,n=c.count();
        c.command("hire",4,0);c.command("sell",0,1);c.command("buy",0,1);
        require(c.count()==n&&c.gold==silver&&c.cargo[0]==10,"trade through hostile gate");
        int id=c.career.appointment(c);
        var chief=c.parties.get(id);
        chief.x=c.x;chief.y=c.y;chief.camp=8;chief.path.clear();chief.readyAt=c.time+3;
        c.career.link(c,id);
        c.command("invest",0,0);c.command("ram",1,0);
        c.command("ram",1,0);
        c.command("visit",1,0);
        require(c.domain.siege==8&&c.gold==silver-85&&c.career.attached==id,"mustering siege");
        for(int i=0;i<500&&!c.paused;i++)c.tick();
        require(c.encounter>=0&&c.parties.get(c.encounter).kind==NOBLE&&c.domain.siege==8,"relief army");
        int before=chief.count;
        c.finishBattle(true,new int[4],0,2);
        require(chief.count==before-2&&c.domain.ram==1&&c.career.attached==id,"allied field losses");
        require(c.battleNotice()&&c.message.contains("本队阵亡 0 人，友军阵亡 2 人")&&
                c.message.endsWith("打开军旅故事，第一次点名待答复"),"attached first battle report");
        c.command("wait",6,0);
        for(int i=0;i<500&&!c.paused;i++)c.tick();
        require(c.domain.siege==8&&c.domain.ram==2&&chief.camp==8&&c.here==8,"vanishing siege camp "+c.time+" end="+c.waitUntil+" siege="+c.domain.siege+" ram="+c.domain.ram+" c.here="+c.here+" camp="+chief.camp+" encounter="+c.encounter+" msg="+c.message);
        require(c.career.attached==id&&c.career.support(c)>0,"escort while building");
        int available=chief.count;
        c.troops=new int[]{5,9,3,4};
        c.command("storm",0,0);
        require(c.encounter>=0&&c.parties.get(c.encounter).kind==GATE,"storm");
        c.roll.fieldLoss(0);
        c.finishBattle(true,new int[]{1,0,0,0},3,0);
        require(c.sites.get(8).lord==chief.hero&&c.sites.get(8).faction==c.career.realm,"marshal ownership");
        require(c.sites.get(8).guards()==4&&c.count()==20&&chief.count==available-4,
            "the besieging army, not the attached officer, supplies the watch");
        require(c.fieldRecord.rows().stream().anyMatch(row->row.contains("接管")&&row.contains("驻军 4 人")),
            "the report omitted the marshal's watch");
        require(!c.message.contains("驻军阵亡")&&!c.message.contains("友军阵亡")&&
                c.chronicle.pages.stream().anyMatch(e->e.key==Chronicle.ATTACK&&!e.detail.contains("驻军阵亡")),
                "storm attributed opposing losses to the friendly watch");
        require(available-chief.count==c.sites.get(8).guards(),"zero combat deaths among the besiegers");
        require(c.career.personalKills==3&&c.domain.garrisonEngaged<0&&chief.camp==-1,"post-battle reset");
        c.finishBattle(true,new int[]{1,0,0,0},3,1);
        require(c.career.personalKills==3&&c.count()==20&&chief.count==available-4,"repeated victory");
        // An independent assault led by this same general still grants a
        // fief and takes four of the player's own soldiers to garrison it.
        c.command("stop",0,0);
        c.setFoot(Realm.PLACES[16].bx(),Realm.PLACES[16].bz(),true);
        c.command("invest",0,0);c.command("storm",0,0);
        require(c.domain.marshal<0&&c.encounter>=0&&c.parties.get(c.encounter).kind==GATE,"personal siege");
        c.finishBattle(true,new int[4],0,0);
        require(c.sites.get(16).lord==HOLDER&&c.sites.get(16).faction==c.career.realm,"ownership");
        require(c.sites.get(16).guards()==4&&c.count()==16&&c.message.contains("留守 4"),"garrison accounting");
        c.finishBattle(true,new int[4],3,1);
        require(c.career.personalKills==3&&c.count()==16&&chief.count==available-4,"personal double charge");
        int levy=c.troops[0],veterans=c.troops[1],watch=c.sites.get(16).watch[1];
        c.command("garrison",1,1);c.command("garrison",0,-1);
        require(c.troops[0]==levy+1&&c.troops[1]==veterans-1&&c.sites.get(16).watch[1]==watch+1,"swapping garrisons");
        require(levy>=3&&c.roll.member(c,0,2)==2,"fixed roster in garrison");
        c.sites.get(10).lord=HOLDER;c.sites.get(10).stock[0]=28*c.dailyFood();
        c.command("rebel",0,0);ServiceSteps.pick(c,309,2);
        require(c.career.realm==CROWN&&c.domain.hostile(CROWN,0)&&c.career.attached<0,"rebellion");
        c.gold=2000;c.renown=60;
        c.command("crown",0,0);ServiceSteps.pick(c,220,1);require(c.career.rank==7,"coronation");
        int treasury=c.gold;
        c.war.nations[0].wear=95;
        c.command("treaty",0,0);require(c.gold==treasury&&c.domain.hostile(CROWN,0),"old packet signed peace");
        ServiceSteps.pick(c,Relations.DRAFT,PeaceTerms.SEND);
        require(c.gold==treasury-120&&!c.domain.hostile(CROWN,0),"peace cost");
        c.setFoot(Realm.PLACES[0].bx(),Realm.PLACES[0].bz(),true);c.command("invest",0,0);require(!c.domain.underArms(),"war without declaration");
        c.command("treaty",0,1);c.command("invest",0,0);require(c.domain.siege==0,"declared war");
        c.command("storm",0,0);c.command("flee",0,0);
        require(c.encounter==-1&&c.domain.siege<0&&c.domain.garrisonEngaged<0,"retreat");
    }
    private static void foothold(){
        Campaign c=Campaign.create(-730);
        int x=Realm.PLACES[0].bx(),z=Realm.PLACES[0].bz();
        c.setFoot(x+5,z-3,true);
        require(c.here==0&&Terrain.blockX(c.x)==x+5&&Terrain.blockZ(c.y)==z-3,"partial tile");
        c.setFoot(x+42,z+6,true);
        require(c.here<0,"left village");
        c.setFoot(x,z,true);
        c.command("invest",0,0);
        require(!c.domain.underArms(),"insufficient strength");
        c.renown=11;c.troops[0]=9;c.command("invest",0,0);c.command("storm",0,0);
        c.finishBattle(true,new int[4],1,0);
        require(c.career.realm==CROWN&&c.career.rank==6&&c.sites.get(0).lord==HOLDER,"independent lord");
        require(c.sites.get(0).guards()==2&&c.count()==7,"village defence");
        c.cargo[2]=8;c.cargo[5]=2;c.gold=550;
        c.command("works",0,0);
        require(c.gold==550&&c.cargo[2]==8&&c.sites.get(0).work==0,"insufficient materials");
        c.cargo[5]=4;c.command("works",0,0);c.command("works",0,0);
        require(c.gold==495&&c.cargo[2]==0&&c.cargo[5]==1&&c.sites.get(0).work==1,"material ledger");
        c.command("tax",2,0);
        c.command("tax",5,0);
        require(c.sites.get(0).tax==2,"invalid levy");
        int due=Dominion.due(c.sites.get(0));
        int balance=c.gold;
        c.domain.day(c);
        require(c.sites.get(0).net<=due&&c.sites.get(0).net>0&&c.gold==balance+c.sites.get(0).net,"tax disbursement");
        c.career.story=0;c.career.seen=0;
        c.renown=36;c.command("crown",0,0);
        require(c.career.rank==6&&!ServiceSteps.choice(c,220,1).available(),"premature crown");
        for(int i=1;i<=5;i++){c.compact.localAid(c,i,20);c.compact.collect(c,i,1);}
        ServiceSteps.pick(c,220,4);ServiceSteps.pick(c,308,2);
        require(c.gear.worn[0]==5&&c.gear.worn[1]==5&&c.career.story==0&&c.career.rank==7,"royal response");
        c.career.story=9; // Already pending letter in old saves.
        int seen=c.career.seen;
        c.command("reply",8,1);c.command("reply",9,4);
        require(c.career.seen==seen&&c.career.story==9,"stale letter");
        c.command("reply",9,1);
        require((c.career.seen&(1<<9))!=0,"royal letter");
    }
    private static Campaign surrounded(int total){
        Campaign c=Campaign.create(143748L);
        ServiceSteps.enrol(c);c.career.rank=6;
        c.sites.get(1).lord=HOLDER;
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        Party p=lord(c,4);
        p.camp=1;p.count=total;p.x=c.x;p.y=c.y;
        c.command("relieve",1,0);
        require(c.defence()==1&&c.parties.get(c.encounter)==p,"relief announcement");
        return c;
    }
    private static void holdFast(){
        Campaign c=surrounded(20);
        c.finishBattle(true,new int[]{1,0,0,0},2,0,new Campaign.WallReport(new int[]{2,0,1,0},16,20,false));
        Site s=c.sites.get(1);
        require(c.victories==1&&c.defence()<0&&c.domain.besieger(c,1)<0,"relieved fortress");
        require(s.watch[0]==4&&s.watch[2]==3&&s.guards()==13&&s.wall==84,"guard loss by arm and gate damage");
        require(c.here==1&&s.lord==HOLDER&&c.message.contains("驻军阵亡 3"),"repelled assault");
        c=surrounded(30);c.command("flee",0,0);
        require(c.here!=1&&c.sites.get(c.here).faction==0&&c.domain.besieger(c,1)>=0,"left garrison behind");
        c=surrounded(18);c.command("auto",0,0);
        require(c.victories==1&&c.here==1&&c.sites.get(1).guards()<16,"auto needs local garrison");
        c=surrounded(24);
        c.finishBattle(false,null,1,0,new Campaign.WallReport(new int[]{6,6,4,0},28,8,true));
        s=c.sites.get(1);
        require(c.here!=1&&s.faction==2&&s.lord==4&&s.guards()==4&&lord(c,4).count==12&&lord(c,4).camp<0,"lost city and enemy garrison");
        c=surrounded(24);
        c.finishBattle(false,null,0,0,new Campaign.WallReport(new int[]{3,4,1,0},28,5,true));
        s=c.sites.get(1);
        require(c.here!=1&&s.faction==0&&s.guards()==8&&s.wall==72&&lord(c,4).count==19&&lord(c,4).camp==1,"still defended after personal defeat");
        c=surrounded(24);
        c.finishBattle(false,null,0,0,new Campaign.WallReport(new int[]{6,6,4,0},20,7,false));
        require(c.sites.get(1).faction==0&&lord(c,4).camp==1,"gate still stands");
        c=surrounded(60);c.command("auto",0,0);
        require(c.victories==0&&c.here!=1&&c.sites.get(1).faction==2,"automatic conquest");
        require(c.message.contains("驻军阵亡 16 人"),"automatic defence lost the previous watch count");
    }
    private static void reliefReports(){
        for(boolean win:new boolean[]{true,false}){
            Campaign c=surrounded(24);
            Party help=lord(c,0);
            help.x=c.x;help.y=c.y;
            c.career.attached=c.parties.indexOf(help);
            int before=help.count;
            c.finishBattle(win,new int[4],0,2,new WallReport(new int[]{3,4,1,0},28,5,true));
            String losses="本队阵亡 0 人，友军阵亡 2 人，驻军阵亡 8 人";
            require(before-help.count==2&&c.sites.get(1).guards()==8,"different relief losses on the two ledgers");
            require(c.battleNotice()&&c.message.contains(losses)&&c.message.endsWith("打开军旅故事，第一次点名待答复"),
                "missing roll call or mixed losses in footer "+c.message);
            require(c.log.stream().filter(s->s.contains(losses)).count()==1&&
                c.chronicle.pages.stream().anyMatch(e->e.key==(win?Chronicle.DEFENCE:Chronicle.DEFEAT)&&
                    e.detail.contains("本队阵亡 0 人")&&e.detail.contains("友军阵亡 2 人，驻军阵亡 8 人")),
                "missing or repeated relief report");
            if(win){
                require(c.career.attached>=0,"victory dismissed the marshal");
                c.command("pause",0,0);
                require(!c.battleNotice(),"report hid formation on resuming");
                c.time++;c.paused=true;
                require(!c.battleNotice(),"old report replayed on pausing");
            }
        }
    }
    private static void muster(){
        Campaign c=Campaign.create(143748L);
        c.gold=900;c.xp=90;
        Company a=c.company;
        int food=c.dailyFood(),purse=c.gold;
        for(int i=0;i<4;i++){
            int wage=c.wages(),xp=c.xp,cash=c.sites.get(0).cash;
            c.command("issue",i,1);c.command("issue",i,1);
            purse-=Company.COST[i];
            require(c.gold==purse&&c.sites.get(0).cash==cash+Company.COST[i]&&c.xp==xp-Company.TRAIN[i],"one contract per arm "+i);
            require(a.owns(i)&&a.uses(i)&&c.wages()==wage+c.troops[i],"issue wages "+i);
            c.command("issue",i,0);require(c.wages()==wage&&a.owns(i)&&!a.uses(i),"restored ordinary uniforms");
        }
        c.command("issue",-1,1);c.command("issue",4,1);c.command("issue",3,5);
        require(c.gold==purse&&a.issued==0,"forged issue");
        c.command("issue",0,1);c.command("hire",2,0);
        require(c.wages()==10&&c.troops[0]==5,"replacements also draw kit");
        c.troops=new int[]{8,3,2,3};
        c.encounter=4;c.parties.get(4).count=12;
        c.roll.fieldLoss(0);c.finishBattle(true,new int[]{3,2,1,1});
        require(c.count()==9&&a.injured()==5&&a.occupied(c)==14&&a.prisoners==3&&c.dailyFood()>food,"wounded and prisoners need food "+c.count()+" ready "+a.injured()+" hurt "+a.prisoners+" taken "+c.dailyFood()+" bread "+c.message);
        int silver=c.gold;c.command("ransom",0,0);
        require(c.gold==silver&&a.prisoners==3,"no broker in village");
        c.gold=18;c.command("treat",0,0);
        require(c.gold==0&&a.injured()==3&&c.troops[3]==3&&c.troops[2]==2,"doctor respects budget and troop type");
        a.day(c,true);require(a.injured()==1&&c.count()==13,"village meals");
        a.day(c,false);require(a.injured()==1&&a.prisoners==2,"short rations");
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        c.sites.get(1).cash=15;c.command("ransom",0,0);
        require(a.prisoners==1&&c.sites.get(1).cash==3&&c.gold==12,"town budget bounds ransom");
        int fame=c.renown;c.command("pardon",0,0);c.command("pardon",0,0);
        require(c.renown==fame+1&&a.pardoned==1&&a.ransomed==1&&a.prisoners==0,"no repeated pardon");
        c.troops=new int[]{c.limit()-1,0,0,0};c.gold=200;c.sites.get(1).lord=HOLDER;
        c.command("hire",5,0);c.command("garrison",0,-1);
        require(c.count()==c.limit()-1,"the wounded retain a slot");
        a.day(c,true);require(c.count()==c.limit()&&a.injured()==0,"all survivors returned");
        c=Campaign.create(143748L);ServiceSteps.enrol(c);c.career.rank=6;
        c.renown=40;c.gold=600;c.xp=50;
        c.setFoot(Realm.PLACES[8].bx(),Realm.PLACES[8].bz(),true);
        c.command("wear",0,2);c.command("issue",0,1);
        require(!c.gear.owns(0,2)&&!c.company.owns(0)&&c.gold==600,"enemy arms embargo");
        c.command("wear",1,0);require(c.gear.worn[1]==0,"private kit remains wearable");
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        c.command("grant",0,0);ServiceSteps.pick(c,307,1);require(c.domain.held(c)==1,"restoration of lost fief");
        c.command("release",0,0);require(c.career.realm==0,"cannot resign with a fief");
        c.sites.get(c.domain.home(c)).lord=1;
        c.command("release",0,0);require(c.career.realm==FREE&&c.career.rank==0,"landless lord may retire");
    }
    private static Campaign withMarshal(){
        Campaign c=Campaign.create(143748L);
        ServiceSteps.enrol(c);
        c.command("enrol",c.parties.indexOf(lord(c,4)),0);
        require(c.career.attached==-1&&c.career.join==-1,"no foreign company");
        Party chief=lord(c,1);
        c.setFoot(Realm.PLACES[8].bx(),Realm.PLACES[8].bz(),true);
        chief.camp=8;chief.path.clear();chief.readyAt=c.time;chief.x=c.x;chief.y=c.y;
        int id=c.parties.indexOf(chief);
        c.command("enrol",id,0);require(c.career.attached==id,"officer choice");
        c.domain.commander(c,chief);
        require(c.domain.marshal==id&&c.encounter>=0&&c.parties.get(c.encounter).kind==GATE&&c.domain.ram==2,"recruit called to serve");
        require(c.career.rank==1&&c.career.support(c)==16,"rank one in combined battle");
        return c;
    }
    private static void underOrders(){
        Campaign c=withMarshal();
        int own=c.count();int n=lord(c,1).count;
        c.finishBattle(true,null,1,2);
        require(c.count()==own&&c.sites.get(8).lord==1&&c.sites.get(8).guards()==4,"marshal provided garrison");
        require(c.career.distinctions==1&&c.career.rank==1&&c.career.merit==7&&c.roll.battles==1&&lord(c,1).count==n-6&&c.domain.marshal<0,"honour and roll call");
        c=withMarshal();
        lord(c,1).count=7;
        c.finishBattle(true,null,1,7);
        require(c.sites.get(8).faction==0&&c.sites.get(8).lord!=1&&lord(c,1).count==0&&
            c.career.attached<0&&c.count()==3&&c.sites.get(8).guards()==0,"defeated marshal cannot grant phantom garrison");
        c=withMarshal();
        Party defected=lord(c,1);defected.faction=3;
        int left=defected.count;
        c.finishBattle(true,null,0,3);
        require(c.sites.get(8).lord!=1&&defected.count==left&&c.sites.get(8).faction==0,"foreign commander took a town");
        c=withMarshal();
        c.command("flee",0,0);
        require(c.career.attached<0&&c.domain.siege<0&&c.career.loyalty==39&&c.here!=8&&lord(c,1).camp==8,"refusal leaves siege active");
        c=withMarshal();
        c.finishBattle(false,null,0,0);
        require(c.career.attached<0&&c.domain.marshal<0&&lord(c,1).camp<0&&lord(c,1).readyAt>c.time,"repulsed company regroups");
    }
    private static void courtyard(){
        var post=new GateControl();
        for(int i=0;i<500;i++)post.step(false,20,0);
        require(post.percent()==0,"no bypass before breach");
        for(int i=0;i<120;i++)post.step(true,5,0);
        require(post.percent()==50,"half-held");
        for(int i=0;i<120;i++)post.step(true,5,1);
        require(post.percent()==0,"one defender can contest");
        for(int i=0;i<GateControl.HOLD-1;i++)post.step(true,1,0);
        require(!post.taken(),"do not capture early");
        post.step(true,1,0);
        require(post.taken(),"objective victory");
        var c=surrounded(17);
        int before=c.sites.stream().filter(s->s.faction==0).mapToInt(Site::guards).sum();
        c.finishBattle(false,null,0,0,new Campaign.WallReport(new int[]{6,5,1,0},28,1,true,true));
        int after=c.sites.stream().filter(s->s.faction==0).mapToInt(Site::guards).sum();
        require(c.sites.get(1).faction==2&&before-after==12,"only actual deaths removed, survivors retreat");
    }
    private static void billets(){
        Campaign c=Campaign.create(47952);
        Site v=c.sites.get(0);
        v.lord=HOLDER;c.career.story=9;v.watch=new int[]{13,0,0,0};
        c.command("reply",9,1);
        require(c.gold==200&&v.guards()==13&&c.career.story==9,"no silver charged when barracks are short");
        c.command("garrison",0,-1);c.command("reply",9,1);
        require(c.gold==100&&v.guards()==18&&v.watch[1]==6&&v.freeBunks()==0,"reserve entire royal guard");
        c.command("garrison",0,1);c.command("reply",9,1);
        require(c.gold==100&&v.guards()==18,"no overflow or second payment");
        c.career.story=8;c.command("reply",8,1);
        require(c.career.story==8&&v.freeBunks()==0,"no free reinforcements past cap");
        v.lord=2;c.troops[0]=c.limit()-1;c.company.wounded[0]=1;
        c.command("reply",8,1);
        require(c.career.story==8&&c.troops[1]==0,"loss of seat and no space");
        c.troops[0]-=3;c.command("reply",8,1);
        require(c.troops[1]==3&&c.company.occupied(c)==c.limit()&&v.guards()==18,"landless overflow into company");
        c.career.story=10;c.command("reply",10,0);
        require(c.career.story==10&&c.troops[2]==0,"wounded keep places in roster");
        c.troops[0]--;c.command("reply",10,0);
        require(c.career.story!=10&&c.troops[2]==1,"one volunteer accepts final opening");
        require(c.sites.get(1).guardLimit()==40&&v.guardLimit()==18,"limits by type");
    }
    private static void journal(){
        Campaign c=Campaign.create(143748);
        // Grandfather only an already open pre-upgrade reply.
        c.career.enlist(c);c.career.story=1;
        String[] offer=c.career.letter(c);
        c.command("reply",1,1);
        c.command("reply",1,0);
        var pages=c.chronicle.pages;
        require(pages.size()==3,"duplicate reply");
        require(pages.get(0).detail.equals(offer[1])&&pages.get(0).answer.equals(offer[3]),"wrong text");
        var origin=pages.get(2);
        c.gold=5432;c.troops[0]=17;
        for(int j=0;j<95;j++){
            c.time+=240;c.victories++;
            c.chronicle.add(c,Chronicle.VICTORY,"第"+j+"战","复核");
            require(pages.size()<=Chronicle.LIMIT,"oversize");
        }
        require(pages.size()==Chronicle.LIMIT&&pages.get(0).wins==95,"shrink");
        require(pages.get(pages.size()-1)==origin&&origin.gold==200&&origin.men==3&&origin.day==1&&
            origin.position().equals("自由民"),"rewrote childhood");
        require(pages.stream().filter(e->e.key==Chronicle.VICTORY).count()==1&&
            pages.stream().anyMatch(e->e.key==Chronicle.VICTORY&&e.wins==1),"first win");
        require(pages.stream().anyMatch(e->e.key==Chronicle.REPLY+1&&e.gold==224),"reply lost");
        c.chronicle=null;
        Chronicle.resume(c);Chronicle.resume(c);
        require(c.chronicle.pages.size()==1&&c.chronicle.pages.get(0).day==96,"fake history");
    }
    public static void main(String[] args){
        journal();
        oldLedger();alliedSiege();foothold();holdFast();reliefReports();muster();underOrders();courtyard();billets();
        System.out.println("Lifecycle checks passed "+assertions);
    }
}
