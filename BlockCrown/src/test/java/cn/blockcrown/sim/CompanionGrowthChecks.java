package cn.blockcrown.sim;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Campaign.PER_HOUR;
import static cn.blockcrown.sim.PersonStoryChecks.*;
import static cn.blockcrown.sim.Tales.*;

/** Read the actual party scene and gesture response; use the chapter tests'
 * ordinary tickets rather than injecting answers into the story ledger. */
public final class CompanionGrowthChecks {
    private static final SignedEdition CAST=SignedEdition.read("Roadfolk","RoadVoices","Tales");
    private static String road(String old){return CAST.text("RoadVoices",old);}
    private static String tale(String old){return CAST.text("Tales",old);}
    private static int checks;
    private static final HashSet<String> lines=new HashSet<>();
    private static void check(boolean ok,String why){
        checks++;
        if(!ok)throw new AssertionError(why);
    }
    private static String speech(Campaign c,int k){return c.tales.scene(c,k).speech();}
    private static String salute(Campaign c,int k){
        return Courtesy.answer(c,Courtesy.SALUTE,6,k,c.tales.with(k)).words();
    }
    private static void talk(Campaign c,int k,int action){
        var link=c.tales.links[k];
        int before=link.revision;
        c.command("talk",k,token(link,action));
        check(link.revision>before,"rejected reply "+k+"/"+action+" "+c.message);
    }
    private static Campaign friend(int k,boolean sold){
        var c=world();
        var person=Roadfolk.ALL[k];
        visit(c,person.home());talk(c,k,VILLAGE);
        visit(c,person.refuge());talk(c,k,PROOF);
        talk(c,k,sold?SELL:PUBLIC);
        if(sold)talk(c,k,MAKE_GOOD);
        return c;
    }
    private static void manuscript()throws Exception{
        Path file=Path.of("design","claude","人物对白_定稿.tsv");
        if(!Files.exists(file))file=Path.of("BlockCrown").resolve(file);
        var text=new java.util.HashMap<String,String>();
        for(String row:Files.readAllLines(file)){
            String[] f=row.split("\\t",-1);
            if(f[1].equals("Roadfolk")&&!f[4].equals("-"))check(text.put(f[4],f[6])==null,"duplicate field "+f[4]);
        }
        for(int k=0;k<8;k++){
            var p=Roadfolk.ALL[k];
            var g=Roadfolk.GROWTH[k];
            for(String line:new String[]{g.command(),g.general(),g.home(),g.invite(),g.senior()})
                check(!line.isBlank()&&lines.add(line),"duplicate voice "+k);
            String first=p.name()+"·";
            check(g.command().equals(CAST.text("Roadfolk",text.get(first+"队正")))&&g.general().equals(CAST.text("Roadfolk",text.get(first+"将军"))),"promotion copy "+k);
            check(g.home().equals(CAST.text("Roadfolk",text.get(first+"回乡"))),"hometown copy "+k);
            check(g.invite().equals(CAST.text("Roadfolk",text.get(first+"邀约")))&&g.senior().equals(CAST.text("Roadfolk",text.get(first+"高阶邀约"))),"invitation copy "+k);
        }
    }
    private static void rankAndHome(){
        for(int k=0;k<8;k++){
            var g=Roadfolk.GROWTH[k];
            var p=Roadfolk.ALL[k];
            boolean sold=(k&1)==1;
            var c=friend(k,sold);
            String memory=sold?p.memoryB():p.memoryA();
            check(speech(c,k).equals(RoadVoices.verdict(k,sold?SELL:PUBLIC)),"verdict followed by premature invitation "+k);
            int settled=c.day();
            c.time+=PER_DAY;
            for(int rank:new int[]{0,4,5,6,7}){
                c.career.rank=rank;
                check(speech(c,k).equals(memory+(rank>=5?g.senior():g.invite())),"invite "+k+"/"+rank);
            }
            c.time+=PER_DAY;
            c.career.rankDay=c.day();
            talk(c,k,INVITE);
            check(c.tales.with(k)&&c.tales.links[k].day==settled,"lost original verdict");
            visit(c,p.home());
            c.cargo[0]=32;
            for(int rank:new int[]{3,4,5,6,7}){
                c.career.rank=rank;c.career.rankDay=c.day();
                String words=rank==7?CrownMemoryChecks.words((sold?"OLD_DEAL_":"OLD_OPEN_")+k):
                    rank>=5?g.general():g.command();
                int revision=c.tales.links[k].revision;long rng=c.random;
                check(speech(c,k).equals(words)&&speech(c,k).equals(words),"first day "+k+"/"+rank);
                check(c.tales.links[k].revision==revision&&c.random==rng,"reading a page changed the campaign");
                if(k==3&&rank==7){
                    visit(c,p.refuge());
                    check(speech(c,k).equals(words),"smith already at home away from the fortress");
                    visit(c,p.home());
                    c.domain.siege=p.home();
                    check(speech(c,k).equals(tale("咱们一生火，他们就看得见烟。把锅灶挪到坡后头去吧。")),"coronation homecoming in a siege");
                    c.domain.siege=-1;
                }
                c.time+=6*PER_DAY;
                check(speech(c,k).equals(words),"day seven "+k+"/"+rank);
                c.time+=PER_DAY;
                check(speech(c,k).equals(g.home()),"day eight "+k+"/"+rank);
            }
            c.career.rank=2;c.career.rankDay=c.day();
            check(speech(c,k).equals(g.home()),"veteran described as officer");
            c.domain.siege=p.home();
            String night=c.sites.get(p.home()).town?tale("城里都熄灯了。咱们也把火遮一遮，城墙上看得远着呢。"):tale("村里都熄灯了。咱们也把火遮一遮，别让人数出有几堆。");
            String day=tale("咱们一生火，他们就看得见烟。把锅灶挪到坡后头去吧。");
            c.time=c.day()*PER_DAY+6*PER_HOUR-1;
            check(speech(c,k).equals(night),"predawn "+k);
            c.time++;
            check(speech(c,k).equals(day),"dawn "+k);
            c.time+=13*PER_HOUR-1;
            check(speech(c,k).equals(day),"before dusk "+k);
            c.time++;
            check(speech(c,k).equals(night),"dusk "+k);
            c.domain.siege=-1;
            String idle=switch(k){
                case 0 -> road("领口又敞着，过来，我给你别上。先吃口东西，别等饿了再找我。");
                case 1 -> road("岸上的汤就是咸。你付的钱？那我再来一碗。");
                case 7 -> road("马拴好了，豆子也喂了。它不爱在这儿待着，我也不爱。什么时候走？");
                default -> p.camp();
            };
            int side=c.sites.get(p.home()).faction;
            c.career.realm=(side+1)%8;
            c.domain.war(c.career.realm,side,true);
            check(speech(c,k).equals(idle),"hostile home "+k);
            c.compact.decrees.pass[side]=c.day()+1;
            check(speech(c,k).equals(g.home()),"pass not recognized "+k);
            var enemy=Dominion.lord(c,0);
            enemy.camp=p.home();
            check(speech(c,k).equals(idle),"pass overrode siege "+k);
            enemy.camp=-1;
            c.war.burn(c,p.home(),1);
            check(speech(c,k).equals(idle),"pass overrode fire "+k);
            c.time+=PER_DAY;
            check(speech(c,k).equals(idle),"expired pass still worked "+k);
            c.domain.war(c.career.realm,side,false);
            check(speech(c,k).equals(g.home()),"safe home "+k);
        }
    }
    private static void sunAndSea(){
        for(int id:new int[]{1,6}){
            var c=friend(id,false);
            String joined=id==1?road("走稳点，别颠着我的腰。我可不跟你们小伙子比腿脚。"):
                road("白天看影子，夜里看星星，丢不了。你管走，我管认路。");
            check(salute(c,id).equals(joined),"a deadline after the verdict "+id);
            talk(c,id,INVITE);
            check(c.chronicle.pages.stream().anyMatch(p->p.title.equals(tale("路上多了")+Roadfolk.ALL[id].name())&&p.detail.equals(joined)),"join line "+id);
            if(id!=6)continue;
            visit(c,30);
            c.cargo[0]=40;
            String night=CAST.approved("Roadfolk","A090");
            String morning=road("影子还长着呢，没到正午。你先走，我量完这一根就跟上。");
            String afternoon=road("影子转到东边去了，过了正午。你先走，我量完这一根就跟上。");
            // Campaign time advances in six-minute intervals. 11:54 is the last
            // representable moment before noon, 18:54 the last before night.
            for(int tick:new int[]{59,60,119,120,189,190}){
                c.time=PER_DAY+tick;
                check(speech(c,id).equals(tick<60||tick>=190?night:tick<120?morning:afternoon),"sun "+tick+" "+speech(c,id));
            }
            c.time=2*PER_DAY+8*PER_HOUR;
            for(int action:new int[]{Naval.BUY,Naval.sail(35,Naval.PASSAGE)}){
                var q=c.naval.offer(c,action);
                check(q.enabled(),"naval "+q.block());
                c.command("naval",action,q.stamp());
            }
            for(int i=0;!c.naval.afloat()&&i<1800;i++){
                if(c.paused&&c.encounter<0)c.command("pause",0,0);
                c.tick();
            }
            check(c.naval.afloat(),"did not reach the ship");
            c=reload(c);
            check(speech(c,id).equals(road("船老晃，杆子立不住，今天量不准了。")),"ship "+c.hour()+" "+speech(c,id));
            c.time+=19*PER_HOUR-c.time%PER_DAY;
            check(speech(c,id).equals(night),"shadow at sea after dusk");
        }
    }
    private static void oldFriends(){
        var voice=Roadfolk.CAMP[0];
        var c=friend(0,false);
        c.time+=PER_DAY;c.career.rank=7;c.career.rankDay=c.day();
        talk(c,0,INVITE);talk(c,0,PART);
        c.time+=PER_DAY;talk(c,0,INVITE);
        check(c.tales.links[0].day==1,"second invitation replaced the verdict");
        c.tales.links[0].day=c.day(); // persisted by the earlier invitation code
        c=reload(c);
        check(speech(c,0).equals(SideWords.OLD_OPEN_0),"pinned judgment ignored");
        c.cargo[0]=0;
        check(speech(c,0).equals(voice.hungry()),"crown above hunger");
        c.roll.operationLoss(c,true,new int[]{1,0,0,0},1);
        check(c.company.injured()==0&&c.company.injured(c)==1&&speech(c,0).equals(voice.hurt()),"named casualty");
        c=friend(0,false);c.career.rank=7;c.career.rankDay=c.day();
        talk(c,0,INVITE);
        check(speech(c,0).equals(SideWords.OLD_OPEN_0),"met before coronation on same day");
        c=world();c.career.rank=7;c.career.rankDay=c.day();
        talk(c,0,VILLAGE);visit(c,10);talk(c,0,PROOF);talk(c,0,PUBLIC);talk(c,0,INVITE);
        check(speech(c,0).equals(road("领口又敞着，过来，我给你别上。先吃口东西，别等饿了再找我。")),"late friend remembered coronation");
        c.time+=PER_DAY;
        check(!speech(c,0).equals(SideWords.OLD_OPEN_0),"invitation invented a shared coronation");
        c.career.rankDay=-1;
        check(speech(reload(c),0).equals(SideWords.OLD_OPEN_0),"legacy king without a date");
    }
    private static void greetings(){
        var fresh=friend(0,false);
        check(fresh.stories.status(fresh,0).equals(revised("Stories","等同行")),"not yet travelling");
        talk(fresh,0,INVITE);
        check(fresh.stories.status(fresh,0).equals(revised("Stories","待相谈"))&&!fresh.stories.wartimeReport(fresh,0),"first travelling chapter");
        fresh.audience.bonds[0].trust=0;
        check(fresh.stories.status(fresh,8).equals(revised("Stories","待相见")),"first noble meeting");
        for(int act:new int[]{1,4}){
            int answer=act==4?2:1;
            var c=play(prior(0,act,answer),0,act,answer,true);
            String response=c.stories.lastReply(0);
            String fallback=Courtesy.answer(c,Courtesy.WAVE,6,0,true).words();
            int signed=c.time;
            check(!response.equals(fallback)&&salute(c,0).equals(response),"first salute "+act);
            if(act==1){
                check(c.stories.status(c,0).equals(revised("Stories","待续谈")),"travelling friend awaits reunion");
                visit(c,10);talk(c,0,PART);
                check(salute(c,0).equals(response),"nearby friend forgot the chapter");
                visit(c,0);
                check(c.stories.salute(c,0).isEmpty(),"absent speaker");
                visit(c,10);talk(c,0,INVITE);
            }else{
                visit(c,10);talk(c,0,PART);
                var army=Dominion.lord(c,0);
                army.camp=10;
                check(c.tales.narrated(c,0)&&speech(c,0).equals(revised("Stories","当地正受战事"))&&
                    salute(c,0).equals(revised("Stories","外头还打着呢，回头再说。你也当心点。")),"recent chapter hid the siege");
                army.camp=-1;
                check(!c.tales.narrated(c,0)&&salute(c,0).equals(response),"siege overwrote the chapter");
                talk(c,0,INVITE);
                army.camp=10;
                check(!c.tales.narrated(c,0)&&salute(c,0).equals(response),"travel inferred from former address");
                army.camp=-1;
            }
            c.time=signed+PER_DAY-1;
            c=reload(c);
            check(salute(c,0).equals(response),"salute expired at midnight "+act);
            c.time++;
            check(salute(c,0).equals(fallback),"reply repeated after 24 hours "+act);
            if(act==4){
                visit(c,10);
                c.career.rank=7;c.career.rankDay=c.day();
                check(speech(c,0).equals(SideWords.OLD_OPEN_0),"fourth chapter masked crown");
                c.time+=7*PER_DAY;
                check(speech(c,0).equals(c.stories.recent(0)),"fourth chapter did not return");
                visit(c,0);
                check(speech(c,0).equals(Roadfolk.GROWTH[0].home()),"fourth chapter masked hometown");
            }
        }
        for(int k:new int[]{8,9}){
            var c=play(prior(k,1,1),k,1,1,true);
            String response=c.stories.lastReply(k);
            check(c.stories.status(c,k).equals(revised("Stories","待重逢")),"noble now travelling "+k);
            c.time+=8*PER_DAY;
            check(!response.isBlank()&&c.stories.salute(c,k).equals(response),"noble clock "+k);
        }
    }
    private static void officers(){
        final int id=1,key=Stories.key(true,id);
        Campaign c=play(prior(key,1,1),key,1,1,true);
        var actor=Dominion.lord(c,id);
        actor.x=c.x;actor.y=c.y;
        String response=c.stories.lastReply(key);
        check(!response.isEmpty()&&c.audience.fieldGreeting(c,id).equals(response),"recent acknowledgement");
        c.time=c.stories.finishedAt(key,1)+6*PER_HOUR-1;
        c=reload(c);
        check(c.audience.fieldGreeting(c,id).equals(response),"early end of current reply");
        c.time++;
        for(int delay:new int[]{0,40*PER_DAY}){
            c.time+=delay;
            visit(c,delay==0?37:12);
            actor=Dominion.lord(c,id);
            check(c.audience.fieldGreeting(c,id).isEmpty(),"greeted from a distant column");
            actor.x=c.x;actor.y=c.y;
            String current=c.audience.fieldGreeting(c,id);
            check(!current.isBlank()&&!current.equals(response)&&current.equals(c.relations.goodwill(c,id)),
                    "old receipt repeated on another road");
            check(c.stories.salute(c,key).equals(response)&&c.stories.page(c,key).history()[0].contains(response),
                    "new greeting rewrote the old receipt");
        }
        c.compact.detain(c,id,0,2);
        check(c.audience.fieldGreeting(c,id).isEmpty(),"captive greeting");

        for(int days:new int[]{2,3}){
            c=Campaign.create(143748);visit(c,12);
            actor=Dominion.lord(c,id);actor.x=c.x;actor.y=c.y;
            c.career.realm=actor.faction;c.career.influence=9;
            if(days==3){
                c.tales.links[7].phase=Tales.FRIEND;c.tales.companion=7;c.stories.joined(7);c.stories.appoint(7);
            }
            var b=c.audience.bonds[id];b.trust=5;
            c.command("audience",id,Audience.ticket(c,id,Audience.ASSIST));
            String words=b.memory;
            check(!words.isBlank()&&b.recallAid&&b.post==12&&b.until==c.time+days*PER_DAY,"missing dispatch");
            check(c.audience.scene(c,id).speech().equals(words),"lost current acceptance");
            c=reload(c);b=c.audience.bonds[id];actor=Dominion.lord(c,id);
            check(b.recallAid,"lost memory type on save");
            int soldiers=actor.count;
            actor.count=1;
            check(!c.audience.scene(c,id).speech().equals(words),"too few defenders");
            actor.count=soldiers;
            int realm=c.career.realm;
            c.career.realm=-1;
            check(!c.audience.scene(c,id).speech().equals(words),"retained orders from a different realm");
            c.career.realm=realm;
            c.sites.get(12).faction=1;
            check(!c.audience.scene(c,id).speech().equals(words),"sent to a conquered town");
            c.sites.get(12).faction=realm;
            c.time=b.until-1;
            check(c.audience.scene(c,id).speech().equals(words),"expired a tick early");
            actor.intent=Strategy.GUARD;actor.destination=12;
            c.sites.get(12).lord=id;
            int ready=actor.readyAt,review=actor.rethink;
            String guarding=Strategy.plan(c,actor),reason=Strategy.reason(c,actor),news=Civic.report(c,12);
            check(Strategy.guarding(c,actor)&&!Strategy.staleGuard(c,actor)&&
                    c.audience.scene(c,id).speech().equals(Audience.recollection(id))&&
                    !reason.equals(Strategy.mind(id).saying()),"reported a journey after arrival");
            c.time++;
            String normal=Audience.recollection(id);
            check(c.audience.sentry(c,actor)<0&&c.audience.scene(c,id).speech().equals(normal)&&
                    c.audience.fieldGreeting(c,id).equals(normal),"expired promise in a conversation");
            check(b.memory.equals(words)&&c.chronicle.pages.stream().anyMatch(e->e.detail.equals(words)),
                    "erased the dispatch record");
            check(Strategy.staleGuard(c,actor)&&!Strategy.guarding(c,actor)&&
                    !Strategy.plan(c,actor).equals(guarding)&&!Civic.report(c,12).equals(news)&&
                    Strategy.reason(c,actor).equals(Strategy.mind(id).saying()),"old orders appeared in a status panel");
            check(actor.intent==Strategy.GUARD&&actor.destination==12&&actor.readyAt==ready&&actor.rethink==review&&
                    c.time==b.until,"reading the register changed the army");
            b.recallAid=false; // Early saves had no marker.
            c=reload(c);b=c.audience.bonds[id];
            check(c.audience.scene(c,id).speech().equals(normal),"unmarked old dispatch");
            b.post=-1;
            check(c.audience.scene(c,id).speech().equals(normal),"former post no longer known");
            c.audience.remember(id,0,response);
            check(!b.recallAid&&c.audience.scene(c,id).speech().equals(response),"lost independent memory");
        }
    }
    private static void departures(){
        var c=play(prior(3,4,2),3,4,2,true);
        visit(c,15);
        c.career.rankDay=c.day();
        for(int rank:new int[]{0,3,5,7}){
            c.career.rank=rank;
            var scene=c.tales.scene(c,3);
            check(scene.speech().equals("……")&&scene.aside().equals(tale("锤声没停。")),"smith "+rank);
            for(int signal=Courtesy.SALUTE;signal<=Courtesy.PALM;signal++){
                var r=Courtesy.answer(c,signal,6,3,true);
                check(r.words().equals("……")&&r.motion()==Motion.CALM,"silent gesture "+signal);
            }
        }
        talk(c,3,PART);
        check(speech(c,3).equals("……"),"the smith asked to return");
        c.domain.siege=15;
        check(speech(c,3).equals("……")&&salute(c,3).equals("……")&&!c.stories.wartimeReport(c,3),"siege broke the silence");
        c.domain.siege=-1;
        talk(c,3,INVITE);
        check(speech(reload(c),3).equals("……"),"smith forgot");
        for(int answer:new int[]{1,3}){
            c=play(prior(0,4,answer),0,4,answer,true);
            check(c.stories.retired(0)&&!c.tales.with(0),"former companion");
            visit(c,c.tales.where(0));
            String words=speech(c,0);
            c.career.rank=7;c.career.rankDay=c.day();
            check(!words.isBlank()&&speech(c,0).equals(words)&&salute(c,0).equals(words),"retired changed voice "+answer);
        }
    }
    public static void main(String[] args)throws Exception{
        gson();manuscript();sunAndSea();rankAndHome();oldFriends();greetings();officers();departures();
        System.out.println("CompanionGrowthChecks OK · "+checks+" assertions · "+lines.size()+" lines");
    }
}
