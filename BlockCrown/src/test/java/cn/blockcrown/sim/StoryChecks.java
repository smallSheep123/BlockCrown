package cn.blockcrown.sim;

import static cn.blockcrown.sim.Roadfolk.ALL;
import static cn.blockcrown.sim.Tales.*;

/** The player can reach every ending, but can never select an unseen future stage by replaying input. */
public final class StoryChecks {
    private static int count;
    private static void test(boolean ok,String message){count++;if(!ok)throw new AssertionError(message);}
    private static void at(Campaign c,int place){
        var s=c.sites.get(place);
        c.setFoot(Terrain.blockX(s.x),Terrain.blockZ(s.y),true);
        test(c.here==place,"wrong street "+s.name);
    }
    private static void say(Campaign c,int id,int code){
        int ticket=token(c.tales.links[id],code);
        c.command("talk",id,ticket);
        int revision=c.tales.links[id].revision;
        int cash=c.gold,fame=c.renown,load=c.load();
        c.command("talk",id,ticket);
        test(c.gold==cash&&c.renown==fame&&c.load()==load&&revision==c.tales.links[id].revision,"double click "+code);
    }
    private static void testPaths(Campaign c,int id,boolean legal,boolean sell){
        var p=ALL[id];Link l=c.tales.links[id];
        at(c,p.home());
        test(c.tales.scene(c,id).speech().endsWith(p.first()),"missing speech "+id);
        int before=c.gold;
        say(c,id,PUBLIC);say(c,id,INVITE);
        test(c.tales.active==-1&&l.phase==OPEN,"out of order");
        say(c,id,legal?COURT:VILLAGE);
        test(c.tales.active==id&&c.tales.hours(c)==96&&l.phase==ROAD,"start");
        say(c,id,PROOF);say(c,id,BOND);
        test(l.phase==ROAD&&before==c.gold,"remote exploit");
        int place=c.tales.destination(id);
        at(c,place);
        test(c.tales.preferred(c)==id,"wrong person");
        test(c.tales.scene(c,id).speech().equals(legal?p.voiceB():p.voiceA()),"clue");
        if(!legal){
            c.cargo[p.good()]=p.amount()-1;
            say(c,id,PROOF);test(l.phase==ROAD,"missing goods");
            c.cargo[p.good()]++;
        }else{
            switch(id){
                case 1->c.sales+=45;case 2->c.company.pardoned++;
                case 3->c.trained++;case 4->c.company.restored++;
                case 5->c.career.contracts++;case 6->{at(c,0);at(c,1);at(c,place);}
                default->c.victories++;
            }
        }
        say(c,id,PROOF);
        test(l.phase==VERDICT&&c.tales.active<0&&l.site==place&&c.gold==before+p.fee(),"handover "+id);
        test(legal||c.cargo[p.good()]==0,"duplicate goods");
        int fame=c.renown,prosperity=c.sites.get(place).prosperity;
        say(c,id,sell?SELL:PUBLIC);
        String immediate=RoadVoices.verdict(id,sell?SELL:PUBLIC);
        test(l.phase==FRIEND&&c.tales.scene(c,id).speech().equals(immediate),"current verdict "+id);
        test(Aftermath.journal(c,id).quote().equals(immediate),"immediate chronicle "+id);
        c.time+=Campaign.PER_DAY;
        test(c.tales.scene(c,id).speech().startsWith(sell?p.memoryB():p.memoryA()),"forgot verdict");
        test(Aftermath.journal(c,id).quote().equals(immediate),"history changed with time "+id);
        if(sell){
            test(c.gold==before+p.fee()+85,"payment");
            say(c,id,INVITE);test(!c.tales.with(id),"bought trust");
            say(c,id,MAKE_GOOD);
        }else test(c.renown==fame+3&&c.sites.get(place).prosperity==Math.min(100,prosperity+8),"town benefit");
        if(c.tales.seats()==SEATS){
            int first=c.tales.companion;
            say(c,id,INVITE);
            test(c.tales.with(first)&&!c.tales.with(id)&&c.tales.seats()==SEATS,"full wagon replaced a rider");
            say(c,first,PART);
            test(!c.tales.with(first)&&c.tales.where(first)==place,"parted companion missing from settlement");
        }
        int[] previous=c.tales.riders();
        say(c,id,INVITE);test(c.tales.with(id)&&l.trust>=3,"party");
        test(c.tales.seats()==previous.length+1,"rider count");
        for(int prev:previous)test(c.tales.with(prev),"previous follower disappeared");
        test(c.tales.scene(c,id).aside().equals(p.talent()),"skill");
    }
    private static void fallback(){
        Campaign c=Campaign.create(81745);
        say(c,1,COURT);
        c.command("talk",99,99);c.command("talk",-1,-99);c.command("talk",0,Integer.MAX_VALUE);
        test(c.tales.active==-1,"invalid ID");
        c.career.realm=0;c.career.rank=1;
        say(c,0,VILLAGE);int end=c.tales.until;
        at(c,4);say(c,1,VILLAGE);test(c.tales.active==0,"two petitions");
        c.sites.get(10).faction=2;
        say(c,0,SWITCH);
        test(c.tales.destination(0)==1&&c.tales.until==end,"war diversion");
        c.time=end;c.advanceOnFoot();
        test(c.tales.active<0&&c.tales.links[0].phase==BROKEN&&c.tales.where(0)==0,"letters expire in 3D");
        at(c,0);
        c.gold=0;say(c,0,REPAIR);test(c.tales.links[0].phase==BROKEN,"free apology");
        c.victories++;say(c,0,REPAIR);
        test(c.tales.scene(c,0).speech().equals(RoadVoices.again(0))&&!c.tales.scene(c,0).speech().contains(ALL[0].first()),"reunion");
        say(c,0,COURT);
        at(c,1);
        c.gold=49;say(c,0,BOND);say(c,0,PROOF);
        test(c.tales.active==0,"invalid fee");
        c.gold++;say(c,0,BOND);
        test(c.gold==ALL[0].fee()&&c.tales.active<0,"surety");
        say(c,0,PUBLIC);say(c,0,INVITE);
        c.here=-1;say(c,0,PART);
        test(c.tales.with(0),"abandon in wilderness");
        at(c,1);say(c,0,PART);test(c.tales.companion==-1&&c.tales.where(0)==1,"dismiss");
        at(c,4);say(c,1,VILLAGE);say(c,1,FAIL);
        test(c.tales.active<0&&c.tales.links[1].phase==BROKEN,"break contract");
    }
    private static void benefits(){
        Campaign c=Campaign.create(300);
        int carry=c.capacity(),heal=c.company.recovery(c);
        double pace=c.marchSpeed();
        c.tales.companion=0;test(c.company.recovery(c)==heal+1,"medicine");
        c.tales.companion=1;test(c.marchSpeed()>pace*1.07,"ferry");
        c.here=-1;c.time=239;c.tales.companion=2;
        int food=c.cargo[0];c.advanceOnFoot();
        test(c.cargo[0]==food-c.dailyFood()+2,"hunting");
        c.tales.companion=3;test(c.trainingPrice(2)==Campaign.UPGRADE[2]-4,"forge");
        c.tales.companion=4;test(c.capacity()==carry+24,"winter stores");
        c.tales.companion=5;at(c,1);c.command("quest",0,0);
        int pay=c.questReward;c.questTo=-1;c.lastQuest=-1;c.tales.companion=6;c.command("quest",0,0);
        test(pay==c.questReward+c.questReward/5,"translator");
        c.time=479;int spirit=c.morale;c.advanceOnFoot();test(c.morale>=spirit+2,"stars");
        c.tales.companion=7;c.intercept(4);int n=c.parties.get(4).count;
        c.finishBattle(true,new int[4]);test(c.xp==8+2*n,"scout");
    }
    private static void peers(){
        Campaign c=Campaign.create(66);
        ServiceSteps.enrol(c);int id=c.career.patron;var bond=c.audience.bonds[id];
        var leader=Dominion.lord(c,id);
        test(bond.trust==1,"oath");
        for(int i=0;i<6;i++)c.cargo[i]=6;
        int n=c.load();leader.count=18;
        int ticket=Audience.ticket(c,id,Audience.SUPPLY);
        int masses=leader.count+c.sites.stream().mapToInt(s->s.recruits).sum();
        c.command("audience",id,ticket);
        test(bond.trust==4&&n>c.load()&&leader.count==20,"supplies");
        test(leader.count+c.sites.stream().mapToInt(s->s.recruits).sum()==masses,"created recruits");
        n=c.load();c.command("audience",id,ticket);
        c.command("audience",id,Audience.ticket(c,id,Audience.SUPPLY));
        test(n==c.load()&&bond.trust==4,"repeat gift");
        c.career.influence=4;
        c.command("audience",id,Audience.ticket(c,id,Audience.ASSIST));
        test(c.career.influence==2&&bond.post==0,"aid granted");
        for(int k=0;k<215;k++){c.time++;c.domain.commander(c,leader);}
        test(leader.x==c.x&&leader.y==c.y&&leader.intent==Strategy.GUARD,"aid not on site");
        c.time=bond.until;c.domain.commander(c,leader);
        test(c.audience.sentry(c,leader)<0&&leader.intent!=Strategy.GUARD,"guard never left");
        c.career.realm=Dominion.CROWN;c.career.rank=7;c.gold=650;c.renown=34;
        c.sites.get(0).faction=Dominion.CROWN;c.sites.get(0).lord=Dominion.HOLDER;
        c.command("audience",id,Audience.ticket(c,id,Audience.SWEAR));
        test(leader.faction==0,"broke oath on low trust");
        c.audience.remember(id,8,"同行");
        int old=c.domain.lands(c,0);
        c.domain.war(0,Dominion.CROWN,true);
        c.command("audience",id,Audience.ticket(c,id,Audience.SWEAR));
        test(leader.faction==0,"recruited during war");
        c.domain.war(0,Dominion.CROWN,false);
        ticket=Audience.ticket(c,id,Audience.SWEAR);
        c.command("audience",id,ticket);c.command("audience",id,ticket);
        test(c.gold==650&&leader.faction==0,"old packet bypassed negotiation");
        int hall=Relations.HALL+id;
        ServiceSteps.pick(c,hall,Negotiation.REASON_START+Relations.FRIEND);
        if(c.relations.ties[id].terms==0&&Negotiation.score(c,leader,Relations.RECRUIT,Relations.FRIEND,
            c.relations.ties[id].channel)<50)ServiceSteps.pick(c,hall,Negotiation.WORD);
        test(c.gold==650&&leader.faction==0,"swore without accepting");
        ServiceSteps.pick(c,hall,Negotiation.SIGN);
        test(c.gold==230&&leader.faction==Dominion.CROWN&&c.domain.lands(c,0)==old,"territory transfer");
        test(c.sites.stream().noneMatch(s->s.lord==id),"old fiefs");
        c.domain.war(Dominion.CROWN,2,true);
        c.career.influence=15;c.command("decree",8,0);
        test(Strategy.destination(c,leader)==8&&leader.intent==Strategy.ORDER,"new liege");
        int last=id^1;c.gold=800;c.audience.remember(last,15,"friend");
        c.command("audience",last,Audience.ticket(c,last,Audience.SWEAR));
        test(Dominion.lord(c,last).faction==0,"abandoned kingdom");
        c.command("audience",Integer.MAX_VALUE,0);c.command("audience",-9,-1);
    }
    private static void camp(){
        Campaign c=Campaign.create(91);
        var edition=SignedEdition.read("RoadVoices");
        var lines=new java.util.HashSet<String>();
        for(int id=0;id<ALL.length;id++){
            var link=c.tales.links[id];
            link.phase=FRIEND;link.trust=5;link.day=1;
            c.tales.companion=id;
            c.time=2*Campaign.PER_DAY;c.career.rank=7;
            c.company.wounded[0]=1;c.cargo[0]=0;
            var voice=Roadfolk.CAMP[id];
            c.here=-1;
            test(voice.hurt().equals(c.tales.scene(c,id).speech())&&lines.add(voice.hurt()),"injury "+id);
            c.here=0;
            if(id==2||id==7)test(!c.tales.scene(c,id).speech().equals(voice.hurt()),"wounded in town "+id);
            c.here=-1;
            c.company.wounded[0]=0;
            String complaint=c.tales.scene(c,id).speech();
            String expected=id==4?edition.text("RoadVoices","别看我，看我也没用，车底就剩这些。从今晚起，一人一瓢。"):voice.hungry();
            test(complaint.equals(expected)&&lines.add(complaint),"food "+id);
            if(id==2){
                c.here=0;
                test(c.tales.scene(c,id).speech().equals(edition.text("RoadVoices","锅先别刷。我去村外转一圈，看有没有兔子。")),"hungry in town");
                c.here=-1;
            }
            c.cargo[0]=10;
            test(voice.crown().equals(c.tales.scene(c,id).speech())&&lines.add(voice.crown()),"crown "+id);
        }
        test(lines.size()==24,"unique voices");
    }
    public static void main(String[] args){
        for(int path=0;path<4;path++){
            Campaign c=Campaign.create(71);
            for(int id=0;id<ALL.length;id++)testPaths(c,id,(path&1)>0,(path&2)>0);
            for(int i=1;i<=11;i++)c.chronicle.add(c,Chronicle.REPLY+i,"军信 "+i,"旧事","已回复");
            for(int k=1;k<Chronicle.REPLY;k++)c.chronicle.add(c,k,"履历 "+k,"任职");
            for(int k=0;k<100;k++)c.chronicle.add(c,0,"行军 "+k,"经过");
            var records=c.chronicle.pages;
            test(records.size()==Chronicle.LIMIT,"chronicle overflow");
            for(int i=0;i<ALL.length;i++){
                int k=i;
                test(records.stream().anyMatch(e->e.key==Chronicle.TALE+k&&e.title.contains(ALL[k].name())),"lost companion "+i);
            }
            for(int i=1;i<=11;i++){
                int k=i;
                test(records.stream().anyMatch(e->e.key==Chronicle.REPLY+k&&e.title.equals("军信 "+k)),"overwrote reply "+i);
            }
        }
        fallback();benefits();peers();camp();
        for(int to=1;to<Campaign.UPGRADE.length;to++)for(int companion:new int[]{-1,3}){
            Campaign c=Campaign.create(300);
            c.tales.companion=companion;
            int price=Campaign.UPGRADE[to]-(companion==3?4:0);
            c.troops[0]=4;c.xp=100;c.gold=3*price-1;
            int old=c.troops[to];
            c.command("upgrade",to,4);
            test(c.troops[to]==old+2&&c.gold==price-1&&c.message.endsWith("，支付 "+2*price+" 银")&&
                c.log.get(0).endsWith(c.message),"training receipt "+to+" companion="+companion);
        }
        System.out.println("Roadfolk checks passed "+count);
    }
}
