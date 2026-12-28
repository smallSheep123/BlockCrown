package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.ServiceSteps.choice;

/** Real sealed packets including replays after changes of property, day,
 * army commander and child. No live story state is used to read a sealed coda. */
public final class FamilyTableChecks {
    private static final int SEAT=1,FARM=0,PORT=4;
    private static int checks,saves,orders;
    private static void ok(boolean good,String issue){
        checks++;if(!good)throw new AssertionError(issue);
    }
    static void at(Campaign c,int k){
        var s=c.sites.get(k);c.halt();c.here=k;c.x=s.x;c.y=s.y;
    }
    static void own(Campaign c,int k){
        c.sites.get(k).lord=HOLDER;c.sites.get(k).faction=CROWN;
    }
    static Campaign wed(int i){
        var c=Campaign.create(143748L);c.time=9*YEAR*PER_DAY+60;c.gold=800;c.renown=60;
        c.career.realm=CROWN;c.career.rank=7;
        own(c,SEAT);own(c,FARM);own(c,PORT);
        var h=c.household;var a=h.people[i];
        a.met=a.disputed=a.lastContact=1;a.jobs=2;a.choice=1;a.change(16);a.state=MARRIED;
        h.pair=i;h.affinity=14;h.marriage=1;h.wedding=HOME[i];h.realm=i;h.plan=ESTATE;h.land=SEAT;
        h.lastVisit=c.day();h.hadThrone=true;
        at(c,SEAT);h.observe(c);
        ok(h.present(c,i)&&h.valid(c)&&c.sites.get(SEAT).town,"no family at seat "+i);
        return c;
    }
    static Campaign save(Campaign c){
        ok(c.household.valid(c)&&c.compact.congress.ending.valid(c),"bad before save "+c.message);
        try{
            Class<?> type=Class.forName("com.google.gson.Gson");Object json=type.getConstructor().newInstance();
            var to=type.getMethod("toJson",Object.class);String body=(String)to.invoke(json,c);
            Campaign copy=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(json,body,Campaign.class);
            ok(copy.household.valid(copy)&&copy.compact.congress.ending.valid(copy)&&body.equals(to.invoke(json,copy)),"bad on read");
            saves++;return copy;
        }catch(ClassNotFoundException absent){return c;}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    static String body(Campaign c,int page){
        var sheet=Council.page(c,page);ok(sheet!=null,"page "+page+" "+c.message);
        var s=String.join(" ",sheet.lines());
        ok(!s.contains("{")&&!s.contains("}")&&!s.contains("“”"),"format "+s);
        return s;
    }
    private static void pick(Campaign c,int id,int act){
        int rev=c.household.version;
        body(c,id);
        var o=choice(c,id,act);ok(o.available(),id+" / "+act+" "+o.blocked());
        c.command("council",id,o.packet());
        ok(c.household.version>rev&&c.household.valid(c),"lost reply "+id+" "+c.message);
        int now=c.household.version,cash=c.gold;
        c.command("council",id,o.packet());
        ok(now==c.household.version&&cash==c.gold,"replay "+id+"/"+act);
        orders++;
    }
    private static void govern(int i){
        var c=wed(i);var h=c.household;
        h.hadThrone=false;h.observe(c);int power=c.war.nations[CROWN].authority;
        pick(c,CORONATION,3);ok(h.affinity==10&&c.war.nations[CROWN].authority==bound(power+5),"ceremony");
        int stale=choice(c,HOME_LIFE,6).packet();h.affinity=7;c.command("council",HOME_LIFE,stale);
        ok(!h.counsellor,"spouse declined");
        h.affinity=8;pick(c,HOME_LIFE,6);
        ok(h.affinity==10&&h.counsellor&&h.people[i].line.equals("crownback")&&Council.page(c,COUNSEL)==null,
            "chair "+i);
        c.war.allegiance(PORT,-25);c.war.allegiance(FARM,-29);c.war.allegiance(SEAT,-10);
        ok(Council.page(c,COUNSEL).place()==FARM&&body(c,COUNSEL).contains(c.sites.get(FARM).name),"first place");
        int packet=choice(c,COUNSEL,1).packet();c.war.allegiance(FARM,1);
        c.command("council",COUNSEL,packet);ok(c.gold==800,"loyalty changed");
        c.sites.get(FARM).lord=14;ok(!choice(c,COUNSEL,2).available(),"not the crown estate");
        c.sites.get(FARM).lord=HOLDER;
        packet=choice(c,COUNSEL,1).packet();c.compact.decrees.autonomy(c,FARM);
        c.command("council",COUNSEL,packet);ok(c.gold==800&&h.table.agenda(c,h)==PORT,"wrong destination");
        at(c,FARM);ok(Council.page(c,COUNSEL)==null,"away");at(c,SEAT);
        c.gold=119;ok(!choice(c,COUNSEL,1).available(),"short");c.gold=800;
        int love=c.compact.popularity(PORT);
        pick(c,COUNSEL,1);
        ok(c.gold==680&&c.war.loyalty(PORT)==45&&c.compact.popularity(PORT)==love+5,"relief");
        c=save(c);c.time+=27*PER_DAY;ok(Council.page(c,COUNSEL)==null,"too early");
        c.time+=PER_DAY;ok(body(c,COUNSEL).contains(FamilyWords.get(i,"counsel2").replace("{地}",c.sites.get(PORT).name)),"second");
        pick(c,COUNSEL,2);
        ok(c.domain.collection(c,PORT)==Dominion.Collection.WAIVED&&c.war.loyalty(PORT)==50,"real exemption");
        c.time+=27*PER_DAY;ok(c.compact.decrees.taxFree(c,PORT),"27");
        c.time+=PER_DAY;ok(!c.compact.decrees.taxFree(c,PORT)&&Council.page(c,COUNSEL)==null,"28");
        c.war.allegiance(PORT,-1);pick(c,COUNSEL,3);
        ok(c.war.loyalty(PORT)==49&&c.gold==680&&Council.page(c,COUNSEL)==null,"defer");
        c=wed(i);c.household.hadThrone=false;c.household.observe(c);pick(c,CORONATION,2);
        c.war.allegiance(PORT,-30);
        c=save(c);h=c.household;
        ok(!h.counsellor&&h.table.crownChoice==2&&h.table.invite(c,h)&&h.plan==ESTATE&&h.land==SEAT&&
            Council.page(c,COUNSEL)==null&&h.people[i].line.equals("crownB"),"respect profession");
        int invite=choice(c,HOME_LIFE,6).packet();
        at(c,FARM);c.command("council",HOME_LIFE,invite);
        ok(!h.counsellor&&!h.table.invite(c,h)&&h.table.crownChoice==2,"reconsider in person only");
        at(c,SEAT);c.time+=PER_DAY;
        pick(c,HOME_LIFE,6);
        ok(h.counsellor&&h.table.crownChoice==1&&!h.table.invite(c,h)&&h.plan==ESTATE&&h.land==SEAT&&
            h.people[i].line.equals("crownA")&&Council.page(c,COUNSEL).place()==PORT,"reconsider without replacing profession");
        c=wed(i);h=c.household;
        ok(h.hadThrone&&h.table.crownChoice==0&&h.table.invite(c,h),"existing monarchy");
        pick(c,HOME_LIFE,6);
        ok(h.counsellor&&h.table.crownChoice==1&&h.people[i].line.equals("crownA"),"married after accession");
    }
    static void baby(Campaign c,int n,int age){
        var h=c.household;
        h.mother[n]=h.pair;h.issue=n+1;h.steps[n]=age<1?0:age<2?1:age<6?3:4;
        h.births[n]=c.day()-age*YEAR;
    }
    private static void relatives(int i){
        var c=wed(i);var h=c.household;int parent=PARENT[i];
        c.compact.absentUntil(c,parent,Compact.RETIRED,-1);h.observe(c);
        ok((h.flags&Household.KIN)!=0,"visit");c.audience.bonds[parent].trust=6;
        pick(c,VISIT,1);
        ok(h.kinship==i+1&&h.table.kinSite==SEAT&&c.audience.bonds[parent].trust==10,"kin moved");
        at(c,FARM);ok(!choice(c,ELDER,1).available(),"elder away");at(c,SEAT);
        pick(c,ELDER,1);
        ok(h.people[i].line.equals("elder1")&&!h.people[i].parentLetter,"spoken");
        c.time+=13*PER_DAY;ok(!choice(c,ELDER,1).available(),"wait");
        c.time+=PER_DAY;pick(c,ELDER,1);c.time+=14*PER_DAY;
        ok(c.audience.bonds[parent].trust==12&&h.people[i].line.equals("elder2")&&!choice(c,ELDER,1).available(),"cap");
        if(i==3||i==5){
            c.war.startWar(c,CROWN,i);h.observe(c);
            c.career.rank=3;ok(!choice(c,ELDER,2).available(),"authority");
            c.career.rank=7;pick(c,ELDER,2);
            ok(h.people[i].line.equals("elderwrite")&&c.relations.backing(c,i)==10,"send");
            c.relations.support[i]=c.day()+10;
            ok(c.relations.backing(c,i)==10&&!choice(c,ELDER,2).available(),"non-stacking");
            c.time+=28*PER_DAY;ok(c.relations.backing(c,i)==0&&!choice(c,ELDER,2).available(),"same war");
            c.domain.war(CROWN,i,false);c.war.startWar(c,CROWN,i);pick(c,ELDER,2);
        }
        c=save(c);h=c.household;
        at(c,FARM);h.lastVisit=c.day()-28;int old=h.affinity;
        h.day(c);ok(h.affinity==old-1,"missed letter "+h.affinity+" "+old);
        baby(c,0,0);h.births[0]-=28;pick(c,CHILDREN,5);ok(h.affinity==old-1,"raised by elder");
        h.separate(c,28);ok(!h.table.elder(c,h)&&Council.page(c,ELDER)==null,"separation");
        c.time+=28*PER_DAY;FamilyLife.reconcile(c,h);ok(h.table.elder(c,h),"return");
        c.sites.get(SEAT).lord=3;h.observe(c);ok(h.table.kinSite==PORT,"safe town");
        c.sites.get(PORT).lord=3;h.observe(c);ok(h.table.kinSite==FARM,"safe village");
        c.sites.get(FARM).lord=3;h.observe(c);ok(h.kinship==0&&h.table.kinSite<0,"no home");
        save(c);
        c=wed(i);h=c.household;c.compact.absentUntil(c,parent,Compact.RETIRED,-1);h.observe(c);pick(c,VISIT,1);
        c.compact.release(parent);h.observe(c);ok(h.kinship==0&&Council.page(c,ELDER)==null,"return to office");
    }
    private static Party invest(Campaign c,int hero){
        var p=lord(c,hero);p.count=25;p.camp=SEAT;p.readyAt=c.time+38*PER_HOUR;
        p.x=c.x;p.y=c.y;c.war.startWar(c,CROWN,p.faction);
        c.household.table.newCamp(c,c.household,SEAT);
        c.household.observe(c);ok(c.domain.besieger(c,SEAT)==c.parties.indexOf(p),"missing camp");
        return p;
    }
    private static void siege(int i){
        var c=wed(i);baby(c,0,4);var h=c.household;
        var captain=invest(c,4);
        ok(body(c,SHELTER).contains("邻家的车")&&FamilyPages.urgent(c),"children evacuated");
        int before=h.history().size(),packet=choice(c,SHELTER,2).packet();
        for(int n=0;n<16;n++)h.hour(c);
        ok(h.history().size()==before&&h.table.alarm==1,"duplicate letter");
        captain.camp=-1;invest(c,5);c.command("council",SHELTER,packet);
        ok(h.table.alarm==1,"new besieger");
        int destination=FamilyTable.escape(c,SEAT);
        int stale=choice(c,SHELTER,1).packet();
        for(int k:new int[]{FARM,PORT}){c.sites.get(k).lord=4;c.sites.get(k).faction=2;}
        ok(!choice(c,SHELTER,1).available(),"no exit");
        own(c,destination==FARM?PORT:FARM);c.command("council",SHELTER,stale);
        ok(h.table.alarm==1,"changed destination");
        pick(c,SHELTER,1);
        ok(h.plan==WORK&&h.land==-1&&h.place(c,i)==(destination==FARM?PORT:FARM),"real relocation");
        ok(Council.page(c,HOME_LIFE).options().length==0,"teleport from siege");
        body(c,710+i);c=save(c);h=c.household;
        lord(c,5).camp=-1;h.hour(c);
        ok(h.move==0&&h.table.alarm==0,"delay after escape");
        for(int result=0;result<4;result++){
            c=wed(i);h=c.household;
            captain=invest(c,4);int morale=c.war.morale(SEAT);
            if(result!=0){
                pick(c,SHELTER,2);
                ok(c.war.morale(SEAT)==bound(morale+10)&&Council.page(c,SHELTER)==null&&
                    Council.page(c,HOME_LIFE).options().length==0,"fortify once");
            }
            c=save(c);h=c.household;captain=lord(c,4);int score=h.affinity;
            if(result<=1){
                c.domain.conquer(c,SEAT,captain.faction,4,5);
                h.observe(c);
                ok((h.held==SEAT)==(result==1)&&h.plan==WORK,"captured iff staying");
                if(result==1){
                    ok(h.bail==c.day()+28,"ransom term");
                    int funds=c.gold;pick(c,HOME_LIFE,10);ok(h.held<0&&c.gold==funds-120,"ransom");
                }
            }else if(result==2){
                captain.camp=-1;h.observe(c);
                ok(h.affinity==score&&h.table.alarm==0,"a stranger's victory");
            }else{
                var position=Blockade.post(c,captain);
                ok(position!=null&&position.site()==SEAT,"expected siege camp");
                c.x=Terrain.gridX(position.x());c.y=Terrain.gridY(position.z());c.here=SEAT;
                c.meet(c.parties.indexOf(captain));
                ok(c.defence()==SEAT,"real relief battle "+c.message);
                c.finishBattle(true,new int[4]);
                ok(h.affinity==score+2&&h.people[i].line.equals("siegesafe")&&!h.table.reunited,"reunion "+c.message);
                int n=h.history().size();h.observe(c);ok(n==h.history().size(),"repeated reunion");
            }
            save(c);
        }
    }
    private static void children(int i){
        Campaign c=wed(i);baby(c,0,4);baby(c,1,6);
        var h=c.household;
        var band=c.parties.stream().filter(p->p.kind==1&&p.count>0).findFirst().orElseThrow();
        ok(Council.page(c,QUESTION)==null,"no defeat");
        h.battle(c,false,band,true);ok(Council.page(c,QUESTION)==null,"withdrawal");
        h.battle(c,false,band);
        c.morale=51;
        int stale=choice(c,QUESTION,1).packet();
        h.mother[0]=(i+1)%8;
        c.command("council",QUESTION,stale);
        ok(h.table.kidAsked==0&&h.growth.children[0].defeat==0&&h.growth.children[1].defeat==0,"do not answer another child");
        h.mother[0]=i;
        h.steps[1]=3;h.adoptions=2;h.births[1]-=7;h.growth.arrived(c,h,1);
        ok(FamilyLife.milestone(c,h,1)==3&&Council.page(c,QUESTION).subtitle().startsWith(h.growth.title(c,h,0)),
            "only the child without a separate milestone may ask");
        h.table.kidAsked=1;
        ok(Council.page(c,QUESTION)==null,"the second child's own milestone takes priority");
        h.table.kidAsked=0;
        pick(c,CHILDREN,4);
        ok(Council.page(c,QUESTION)==null,"two matters same day");
        c.time+=PER_DAY;
        int score=h.affinity;
        pick(c,QUESTION,1);
        ok(c.morale==54&&h.affinity==score+1&&h.table.kidAsked==1&&h.people[i].line.equals("kidtruth")&&
            h.growth.children[0].defeat==1&&h.growth.children[1].defeat==0&&Council.page(c,QUESTION)==null,"truth");
        c=save(c);h=c.household;c.time+=PER_DAY;
        pick(c,QUESTION,2);h.battle(c,false,c.parties.get(0));c.time+=PER_DAY;
        ok(h.affinity==score+2&&h.people[i].line.equals("kidplay")&&c.morale==57&&h.table.kidAsked==3&&
            Council.page(c,QUESTION)==null,"one per child");
        h.detach(c,FORMER);h=save(c).household;
        ok(h.table.kidAsked==3&&h.table.kinSite<0&&h.growth.children[0].defeat==1&&h.growth.children[1].defeat==2,
            "child memories");
        c=wed(i);baby(c,0,4);h=c.household;h.table.lastDefeat=c.day();
        c.time+=55*PER_DAY;ok(Council.page(c,QUESTION)!=null,"last day");
        c.time+=PER_DAY;ok(Council.page(c,QUESTION)==null,"expired");
    }
    private static void endings(){
        String[] proof={"homeEnding0","homeEnding1","homeEnding2","twoEnding1","awayEnding1","awayEnding1","awayEnding1","awayEnding1"};
        for(int branch=0;branch<proof.length;branch++){
            Campaign c=wed(branch);var h=c.household;
            baby(c,0,branch==0?0:branch==2?6:4);
            if(branch==3)baby(c,1,2);
            if(branch==4)h.separate(c,28);
            if(branch==5)h.detach(c,FORMER);
            if(branch==6)h.homecoming=c.day();
            if(branch==7){h.held=SEAT;h.bail=c.day()+28;}
            for(int k=0;k<34;k++)own(c,k);
            var last=c.compact.congress.ending;last.week(c);
            ok(last.world()==Afterword.ONE,"unified");
            c=save(c);last=c.compact.congress.ending;
            c.time+=9*YEAR*PER_DAY;
            if(c.household.married())c.household.detach(c,FORMER);
            last.choose(c,Afterword.ID,1);
            ok(body(c,Afterword.ID).contains(FamilyGrowth.word(proof[branch])),"frozen age "+branch+" "+body(c,Afterword.ID));
            save(c);
        }
    }
    public static void main(String[] args){
        for(int i=0;i<8;i++){
            govern(i);relatives(i);siege(i);children(i);
        }
        endings();
        System.out.println("FAMILY_TABLE_OK checks="+checks+" orders="+orders+" saves="+saves+" spouses=8 endings=8");
    }
}
