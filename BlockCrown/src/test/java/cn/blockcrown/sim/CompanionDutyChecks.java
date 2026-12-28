package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;

/** The fourth chapter assigns a post. Only its holder, travelling in the
 * company at the time of a decision, may change the actual map operation. */
public final class CompanionDutyChecks {
    private static final SignedEdition TEXT=SignedEdition.read("Audience","Roadfolk","Civic");
    private static String voice(String old){return TEXT.text("Audience",old);}
    private static String rumour(String old){return TEXT.text("Civic",old);}
    private static String office(String old){return TEXT.text("Roadfolk",old);}
    private static int checks;
    private static void check(boolean yes,String label){
        checks++;
        if(!yes)throw new AssertionError(label);
    }
    private static void companion(Campaign c,int k,boolean appointed){
        var link=c.tales.links[k];
        link.phase=Tales.FRIEND;link.trust=18;link.outcome=Tales.PUBLIC;
        c.tales.companion=k;c.stories.joined(k);
        if(appointed)PartnerActs.finish(c,k,4,2,new Stories.Progress());
        check(c.stories.partyRole(c,k)==appointed,"role "+k);
    }
    /** A stationary hostile party isolates the two map radii from AI travel. */
    private static int band(Campaign c,double distance){
        var p=new Party("巡骑",Dominion.SORTIE,-1,8,0,c.sites.get(0));
        p.x=c.x+distance;
        c.parties.add(p);return c.parties.size()-1;
    }
    private static void scouts(){
        for(int state=0;state<4;state++){
            Campaign c=Campaign.create(143748);
            companion(c,2,state!=0);
            if(state==1)c.tales.companion=-1;
            if(state==2)c.stories.depart(c,2,true);
            int foe=band(c,.5);
            c.cargo[0]=c.capacity()*2;c.gold=90;c.morale=52;
            check(c.marchSpeed()<WorldAI.speed(c.parties.get(foe)),"loaded party outran fixture");
            check(c.escapeCost()==0&&c.escapeMorale()==0,"charged without encounter");
            c.intercept(foe);
            int silver=state==3?0:13,morale=state==3?1:5;
            check(c.escapeCost()==silver&&c.escapeMorale()==morale,"scout preview "+state);
            int battles=c.battles;
            c.command("flee",0,0);c.command("flee",0,0);
            check(c.gold==90-silver&&c.morale==52-morale&&c.encounter<0&&c.battles==battles&&
                c.safeUntil==c.time+40,"scout release "+state);
        }
        Campaign c=Campaign.create(143748);
        c.intercept(band(c,.6));c.cargo[0]=c.capacity()*2;c.gold=3;c.morale=2;
        check(c.escapeCost()==3&&c.escapeMorale()==2,"preview cannot spend unavailable money or morale");
        c.command("flee",0,0);
        check(c.gold==0&&c.morale==0,"minimum release");
        companion(c,2,true);
        c.intercept(band(c,.6));c.parties.get(c.encounter).kind=Dominion.GATE;
        check(c.escapeCost()==0&&c.escapeMorale()==0,"siege is a different withdrawal");
    }
    private static Campaign road(int assignment,double distance){
        Campaign c=Campaign.create(143748);
        companion(c,6,assignment!=0);
        if(assignment==1)c.tales.companion=-1;
        c.here=-1;c.safeUntil=0;c.waitUntil=c.time+6;c.paused=false;c.fraction=4;
        band(c,distance);
        return c;
    }
    private static void lookout(){
        for(int state=0;state<3;state++)for(double d:new double[]{.89,.91,1.14,1.16}){
            Campaign c=road(state,d);
            double range=state==2?.9:1.15;
            check(c.encounterRadius()==range,"chart preview "+state);
            c.tick();
            check(c.encounter==(d<=range?c.parties.size()-1:-1),"passive chart contact "+d+" / "+state+" · "+c.message);
        }
        var c=road(2,1.16);
        c.cargo[0]=c.capacity()*2;
        int i=c.parties.size()-1;
        c.command("chase",i,0);c.tick();
        check(c.encounter==i,"lookout blocked an intentional pursuit");
        c=road(2,.74);c.advanceOnFoot();
        check(c.encounter<0,"chart radius applied to foot travel");
        i=c.parties.size()-1;
        c.parties.get(i).x=c.x+.70;c.advanceOnFoot();
        check(c.encounter==i,"foot travel immunity");
    }
    private static Tales.Reply offer(Campaign c,int id){
        for(var reply:c.audience.scene(c,id).options())if(reply.code()==Audience.ASSIST)return reply;
        throw new AssertionError("missing assist order");
    }
    private static void dispatch(){
        for(int state=0;state<3;state++){
            Campaign c=Campaign.create(66);
            ServiceSteps.enrol(c);
            companion(c,7,state!=0);
            if(state==1)c.tales.companion=-1;
            int id=c.career.patron;
            var bond=c.audience.bonds[id];bond.trust=4;
            var leader=Dominion.lord(c,id);leader.count=20;
            int fee=state==2?1:2,days=state==2?3:2;
            c.career.influence=fee-1;
            int ticket=Audience.ticket(c,id,Audience.ASSIST);
            var reply=offer(c,id);
            check(!reply.available()&&reply.label().endsWith("（"+fee+voice(" 点威望）"))&&
                reply.hint().endsWith(voice("协防 ")+days+voice(" 天，缺兵或失地时撤令。")),"lord preview");
            c.command("audience",id,ticket);
            check(bond.post==-1&&c.career.influence==fee-1,"unpaid request");
            c.career.influence=fee;
            check(offer(c,id).available(),"satisfied dispatch cost");
            c.command("audience",id,ticket);
            check(bond.post==-1&&c.career.influence==fee,"old disabled offer became usable");
            ticket=Audience.ticket(c,id,Audience.ASSIST);
            int end=c.time+days*PER_DAY;
            c.command("audience",id,ticket);
            check(c.career.influence==0&&bond.until==end&&bond.post==0&&
                bond.memory.equals(voice("我带人去")+c.sites.get(0).name+"。"+voice(days==3?"三":"两")+
                    voice("天一到我就得撤，我自己营里也缺人。")),"dispatch terms");
            c.tales.companion=-1;c.career.influence=5;
            c.command("audience",id,ticket);
            check(c.career.influence==5&&bond.until==end,"old order repeated");
            for(int t=0;t<215;t++){c.time++;c.domain.commander(c,leader);}
            check(leader.x==c.x&&leader.y==c.y&&strategy(c,leader),"lord failed to march");
            String arrived=Strategy.reason(c,leader);
            check(Strategy.guarding(c,leader)&&!c.audience.scene(c,id).speech().equals(bond.memory),
                    "pledge repeated after reaching the fort");
            c.time=end-1;c.domain.commander(c,leader);
            check(strategy(c,leader)&&!offer(c,id).available(),"early expiry or overlapping relief");
            c.time=end;
            check(Strategy.staleGuard(c,leader)&&!arrived.equals(Strategy.reason(c,leader))&&
                    leader.intent==Strategy.GUARD,"expired order affected the AI before its own tick");
            c.domain.commander(c,leader);
            check(c.audience.sentry(c,leader)<0&&leader.intent!=Strategy.GUARD,"permanent garrison");
        }
    }
    private static boolean strategy(Campaign c,Party leader){
        return c.audience.sentry(c,leader)==0&&leader.intent==Strategy.GUARD;
    }
    /** Old four-chapter saves have the answer ledger and may not have reports. */
    private static Stories.Progress chapter(Campaign c,int k,int site,int choice)throws ReflectiveOperationException{
        var ledger=Stories.class.getDeclaredField("ledger");ledger.setAccessible(true);
        var p=new Stories.Progress();
        ((Stories.Progress[])ledger.get(c.stories))[k]=p;
        p.completed=4;p.pick=new int[]{1,1,1,choice};
        var l=c.tales.links[k];l.site=site;l.phase=Tales.FRIEND;l.outcome=Tales.PUBLIC;l.trust=16;
        return p;
    }
    private static void streets()throws ReflectiveOperationException{
        Campaign c=Campaign.create(143748);
        c.time=100;
        chapter(c,2,24,3);
        check(c.stories.vanished(2)&&Civic.news(c,16,0,3).endsWith(Civic.report(c,16))&&
            !Civic.news(c,16,0,0).contains(Stories.name(2)),"disclosed missing person's whereabouts");
        chapter(c,4,24,1).pick[1]=3;
        var key=ChapterTasks.class.getDeclaredMethod("bit",int.class);key.setAccessible(true);
        int mask=(int)key.invoke(null,441);
        for(var name:new String[]{"started","finished","successful"}){
            var f=ChapterTasks.class.getDeclaredField(name);f.setAccessible(true);
            f.setInt(c.stories.tasks,mask);
        }
        check(c.stories.tasks.keys()&&c.stories.retained(4),"missing key fixture");
        locate(c,24,4,24);
        c.sites.get(24).faction=3;c.sites.get(24).lord=-1;c.stories.tasks.tick(c);
        locate(c,24,4,27);
        c.sites.get(24).faction=4;c.stories.tasks.tick(c);
        locate(c,24,4,24);
        chapter(c,5,32,4);
        locate(c,32,5,32);
        chapter(c,0,3,3).failed=1<<3;
        check(c.stories.searching(0),"search fixture");locate(c,0,0,3);
        companion(c,7,false);
        check(Civic.news(c,42,0,3).endsWith(Stories.name(7)+rumour("不是跟你一道来的吗？叫过来吃顿饭，锅里有。"))&&
            !Civic.news(c,42,0,3).contains(rumour("？就在咱们这儿。去市集边上转转，准能碰见。")),"sent to find present companion");
    }
    private static void locate(Campaign c,int here,int k,int actual){
        String tip=Civic.news(c,here,0,3);
        String site=c.sites.get(actual).name;
        String line=Stories.name(k)+(c.stories.estranged(k)?rumour("？听说在")+site+rumour("。你们不是闹翻了吗？"):
            rumour("？如今在")+site+rumour("呢。你路过就去看看。"));
        check(c.tales.where(k)==actual&&tip.endsWith(line)&&!tip.contains(rumour("？就在咱们这儿。去市集边上转转，准能碰见。"))&&
            !tip.contains(" · "+c.stories.status(c,k)),"stale street directions "+k+" / "+tip);
    }
    private static void cards()throws ReflectiveOperationException{
        String[] jobs={"军需官","水路官","斥候长","铸钟匠","粮官","外交官","观测官","传令长"};
        String[] effects={"每日多恢复 1 点士气。","大地图行军速度提高 15%","脱离遭遇不丢银，士气只降 1 点。","每名民兵晋升少付 4 银",
            "全队每日少吃 1 份口粮，至少吃 1 份。","和谈提案的接受值增加 10 点。","野外遭遇距离从 1.15 格缩至 0.9 格。","请领主驰援只花 1 点威望，协防 3 天。"};
        for(int id=0;id<8;id++){
            Campaign c=Campaign.create(143748);
            int pay=c.wages(),recovery=c.company.recovery(c),food=c.dailyFood(),capacity=c.capacity(),reward=c.reward(3);
            double speed=c.speedBase();
            check(Roadfolk.card(c)==null,"vacant travelling slot");
            companion(c,id,false);
            var person=Roadfolk.ALL[id];
            var ordinary=Roadfolk.card(c);
            check(ordinary.label().equals(person.name()+"（"+person.work()+"）")&&ordinary.talent().equals(person.talent()),"base card "+id);
            check(c.tales.scene(c,id).aside().equals(ordinary.talent())&&c.wages()==pay,"ordinary traveller "+id);
            if(id==1)check(Math.abs(c.speedBase()/speed-1.08)<1e-8,"ordinary boatman");
            int choice=id==3||id==5?1:2;
            var record=chapter(c,id,c.here,choice);
            PartnerActs.finish(c,id,4,choice,record);
            var card=Roadfolk.card(c);
            check(card.id()==id&&card.label().equals(person.name()+"（"+office(jobs[id])+"）"),"post "+id);
            check(card.talent().equals(office(effects[id])+(id==1||id==3?"":person.talent()))&&
                card.chapter().equals(c.stories.page(c,id).chapter()),"active benefit "+id);
            check(c.tales.scene(c,id).aside().equals(card.talent())&&c.wages()==pay+(id==3?0:1),"active card "+id);
            switch(id){
                case 0->{c.morale=54;c.stories.day(c);check(c.morale==55&&c.company.recovery(c)==recovery+1,"quartermaster");}
                case 1->check(!card.talent().contains("8%")&&Math.abs(c.speedBase()/speed-1.15)<1e-8,"water officer");
                case 3->{for(int arm=1;arm<=3;arm++)check(c.trainingPrice(arm)==UPGRADE[arm]-4,"training "+arm);}
                case 4->check(c.capacity()==capacity+24&&c.dailyFood()==Math.max(1,food-1),"grain officer");
                case 5->check(c.reward(3)==reward+reward/5&&c.stories.tasks.bonus(c,true)==10,"interpreter");
                case 6->check(c.encounterRadius()==.9,"lookout card");
            }
            var link=c.tales.links[id];
            c.command("talk",id,Tales.token(link,Tales.PART));
            check(Roadfolk.card(c)==null&&!c.stories.partyRole(c,id)&&c.wages()==pay,"parked "+id);
            check(c.tales.scene(c,id).aside().endsWith(card.talent()),"rejoin preview "+id);
            c.command("talk",id,Tales.token(link,Tales.INVITE));
            check(card.equals(Roadfolk.card(c))&&c.message.endsWith(card.talent()),"rejoin receipt "+id);
        }
    }
    /** The OLD page may be open when the player changes travelling partner. */
    private static void recall()throws ReflectiveOperationException{
        var c=Campaign.create(143748);
        c.sites.get(c.here).lord=Dominion.HOLDER;
        c.command("hire",1,0);
        var man=c.roster.people(c).stream().filter(m->m.member<0).findFirst().orElseThrow();
        companion(c,1,true);
        var before=Roadfolk.card(c);
        c.command("post",man.id,1);
        check(man.status==Roster.POSTED,"post first");
        chapter(c,7,c.here,2);c.stories.appoint(7);
        c.command("talk",7,Tales.token(c.tales.links[7],Tales.INVITE));
        c.command("post",man.id,-1);
        var now=Roadfolk.card(c,7);
        check(c.tales.companion==1&&before.equals(Roadfolk.card(c))&&Roadfolk.cards(c).equals(java.util.List.of(before,now)),
            "new rider must not displace a traveller");
        check(man.status==Roster.READY&&before.id()==1&&now.id()==7&&now.label().equals("乌岱（"+office("传令长")+"）"),"recall with new partner");
        check(!now.chapter().equals(before.chapter())&&now.talent().startsWith(office("请领主驰援只花 1 点威望，协防 3 天。"))&&
            !now.talent().contains("15%"),"same snapshot");
        var m=chapter(c,5,c.here,3);
        m.pick[0]=2;m.completed=1;
        c.command("talk",5,Tales.token(c.tales.links[5],Tales.INVITE));
        check(c.tales.seats()==3&&c.tales.with(7)&&c.tales.with(5)&&c.tales.with(1),"three cards after recall");
        String selective=Roadfolk.card(c,5).talent();
        check(selective.startsWith(office("和谈提案的接受值增加 10 点。"))&&c.stories.tasks.bonus(c,true)==10,"selective translation");
        m.completed=4;PartnerActs.finish(c,5,4,3,m);
        check(Roadfolk.card(c,5).talent().equals(selective)&&c.stories.tasks.bonus(c,true)==10,"diplomat does not stack");
    }
    public static void main(String[] args)throws ReflectiveOperationException{
        scouts();lookout();dispatch();streets();cards();recall();
        System.out.println("CompanionDutyChecks OK · "+checks+" assertions");
    }
}
