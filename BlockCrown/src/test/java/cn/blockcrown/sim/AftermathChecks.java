package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.HashSet;
import static cn.blockcrown.sim.Tales.*;
import static cn.blockcrown.sim.Roadfolk.ALL;

/** Exercises the same combat settlement, visible options and revision tickets as ordinary play. */
public final class AftermathChecks {
    private static final SignedEdition SIGNED=SignedEdition.read("Tales","Aftermath","Courtesy","Campaign");
    private static String field(String prior){return SIGNED.text("Aftermath",prior);}
    private static boolean caption(int id,String words,int row){
        String prior=SIGNED.original("Aftermath",String.format(java.util.Locale.ROOT,"G%03d",row));
        // Carts stay in the rear. The later camp manuscript supersedes G022.
        if(row==22){
            var chapter=SIGNED.chapter("同行与营中");
            int marker=chapter.indexOf("据此改乌岱一句（`Aftermath.java:36`）：");
            check(marker>=0&&chapter.get(marker+1).startsWith("> "),"missing G022 revision");
            prior=chapter.get(marker+1).substring(2).strip();
        }
        String expected=SIGNED.text("Aftermath",prior);
        check(expected.equals(words),"wrong voice G"+row+" for "+id+": "+words);
        // Only the signed revision of this particular line may exceed the old short cue.
        if(words.length()>24)check(!expected.equals(prior),"unsigned long cue G"+row);
        return CaptionLimits.fits(ALL[id].name(),words)&&Civic.replyTicks(words)>=4+4*words.codePointCount(0,words.length());
    }
    private static int checks;
    private static void check(boolean ok,String reason){checks++;if(!ok)throw new AssertionError(reason);}
    private static void at(Campaign c,int site){
        var p=Realm.PLACES[site];c.setFoot(p.bx(),p.bz(),true);
        check(c.here==site,"wrong site");
    }
    private static Campaign fresh(){
        Campaign c=new Campaign();
        // Isolate the anonymous casualty ledger. Named soldiers have separate return dates.
        Arrays.fill(c.roll.cohort.status,Cohort.HOME);
        c.seed=c.random=143748;Realm.populate(c);at(c,0);
        return c;
    }
    private static Reply option(Campaign c,int id,int reply){
        for(var r:c.tales.scene(c,id).options())if(r.code()==reply)return r;
        throw new AssertionError("missing option "+reply+" for "+id);
    }
    private static void talk(Campaign c,int id,int code){
        var l=c.tales.links[id];
        int revision=l.revision,ticket=token(l,code),time=c.time;
        long rng=c.random;
        check(option(c,id,code).available(),"choice blocked "+id+"/"+code);
        c.command("talk",id,ticket);
        check(l.revision>revision,"ignored choice "+code);
        int accepted=l.revision; // PART also invalidates the previous companion's page.
        int gold=c.gold,load=c.load(),trust=l.trust,xp=c.xp,morale=c.morale,pages=c.chronicle.pages.size();
        c.command("talk",id,ticket);
        check(l.revision==accepted&&gold==c.gold&&load==c.load()&&trust==l.trust&&xp==c.xp&&
              morale==c.morale&&c.chronicle.pages.size()==pages&&c.random==rng&&time==c.time,"double click "+code);
    }
    private static void recruit(Campaign c,int id,boolean sold){
        var p=ALL[id];
        at(c,p.home());talk(c,id,VILLAGE);c.cargo[p.good()]=p.amount();
        at(c,p.refuge());talk(c,id,PROOF);talk(c,id,sold?SELL:PUBLIC);
        if(sold)talk(c,id,MAKE_GOOD);
        talk(c,id,INVITE);
        check(c.tales.with(id)&&!c.tales.pending(id),"premature decision");
    }
    private static void meet(Campaign c,int size){
        var force=new Campaign.Party("山口劫匪",1,-1,size,0,c.sites.get(0));force.purse=0;
        c.parties.add(force);c.intercept(c.parties.size()-1);
        check(c.encounter>=0,"encounter not started");
    }
    private static void field(Campaign c,int losses){
        meet(c,4);c.finishBattle(true,new int[]{losses,-1,0,0},1,0,null);
    }
    private static Courtesy.Reply greet(Campaign c,int id,int signal){
        return Courtesy.answer(c,signal,6,id,true);
    }
    private static void choices(){
        var stories=new HashSet<String>();var lines=new HashSet<String>();var echoes=new HashSet<String>();
        var notes=new HashSet<String>();
        int[] goods={3,-1,4,5,0,-1,2,4},cost={1,16,1,1,3,12,1,2};
        for(int id=0;id<ALL.length;id++)for(int choice:new int[]{AID,ALTERNATIVE}){
            Campaign c=fresh();
            boolean sold=choice==ALTERNATIVE;
            check(Aftermath.journal(c,id)==null,"unearned journal");
            recruit(c,id,sold);
            var t=c.tales;var l=t.links[id];
            var first=Aftermath.journal(c,id);
            check(first.name().equals(ALL[id].name())&&first.title().equals(ALL[id].title())&&
                  first.quote().equals(RoadVoices.verdict(id,sold?SELL:PUBLIC)),"wrong petition memory");
            int taleKey=Chronicle.TALE+id;
            var signed=c.chronicle.pages.stream().filter(e->e.key==taleKey).findFirst().orElseThrow();
            check(signed.answerRole==Chronicle.CHOICE&&first.note().contains(signed.answer),"unattributed choice");
            signed.answerRole=Chronicle.ORIGINAL;
            check(Aftermath.journal(c,id).note().equals(signed.answer),"added a label to a legacy answer");
            signed.answerRole=Chronicle.CHOICE;
            int old=token(l,PART),trust=l.trust;
            field(c,2);
            check(l.trust==trust+1,"shared battle trust");trust=l.trust;
            Aftermath a=l.aftermath;
            check(a!=null&&a.day==1&&a.won&&a.injured==1&&a.dead==1,"incorrect own losses");
            check(t.pending(id)&&t.waiting()==id&&t.preferred(c)==id&&c.message.contains(ALL[id].name()),"not discoverable");
            check(Aftermath.journal(c,id)==null,"premature decision record");
            var scene=t.scene(c,id);
            check(scene.options().length==3&&scene.aside().contains("山口劫匪"),"missing battle details");
            stories.add(scene.title());
            var salute=greet(c,id,Courtesy.SALUTE);
            check(salute.motion()==Motion.COMFORT&&caption(id,salute.words(),26+10*id),"loss reaction");
            var core=greet(c,id,Courtesy.WAVE);
            c.command("talk",id,old);
            check(t.with(id)&&l.phase==FRIEND&&l.trust==trust,"stale dismissal");
            int ticket=token(l,AID),revision=l.revision;
            int g=goods[id];
            if(g<0)c.gold=0;else c.cargo[g]=0;
            check(!option(c,id,AID).available()&&option(c,id,ALTERNATIVE).available(),"insufficient funds");
            c.command("talk",id,ticket);
            check(l.revision==revision&&t.pending(id)&&l.trust==trust,"free aid");
            if(choice==AID){
                if(g<0)c.gold=cost[id];else c.cargo[g]=cost[id];
                if(g<=0)check(option(c,id,AID).hint().contains(field(g<0?"。会动用军饷":"。剩余口粮不足一天")),"missing budget warning");
            }
            int load=c.load(),gold=c.gold,count=c.count(),patients=c.company.injured();
            String selected=option(c,id,choice).label();
            talk(c,id,choice);
            var receipt=c.chronicle.pages.get(0);
            check(receipt.answerRole==Chronicle.CHOICE&&receipt.answer.equals(selected)&&
                receipt.detail.contains("\n"),"cost or effect mistaken for a player response");
            var entry=Aftermath.journal(c,id);
            check(entry.name().equals(ALL[id].name())&&entry.title().equals(scene.title())&&
                entry.event().equals(a.summary())&&entry.quote().isEmpty()&&notes.add(entry.note()),"early echo or wrong account");
            check(a.choice==choice&&!t.pending(id)&&t.waiting()==-1&&t.with(id),"uncommitted reply");
            check(l.outcome==(sold?SELL:PUBLIC)&&l.phase==FRIEND&&l.trust==trust+(sold?(id==4||id==7?-1:0):1),"core overwritten");
            check(c.gold==gold-(choice==AID&&g<0?cost[id]:0)&&c.load()==load-(choice==AID&&g>=0?cost[id]:0),"payment");
            var remembered=greet(c,id,Courtesy.WAVE);
            check(c.count()==count&&c.company.injured()==patients&&remembered.words().equals(core.words()),"changed roster or memory");
            if(l.trust<3)check(remembered.motion()==Motion.PONDER,"lost wary reaction");
            check(lines.add(t.scene(c,id).speech())&&c.chronicle.pages.get(0).title.contains(scene.title()),"missing personal response");
            field(c,0);
            check(l.aftermath==a&&a.echoed==c.time&&a.dead==1&&t.waiting()==-1&&a.choice==choice,"battle overwrote history");
            var reply=greet(c,id,Courtesy.SALUTE);
            check(echoes.add(reply.words())&&caption(id,reply.words(),(choice==AID?29:33)+10*id)&&c.message.contains(reply.words()),"lost echo");
            var later=Aftermath.journal(c,id);
            check(later.note().equals(entry.note())&&later.event().equals(entry.event())&&later.quote().equals(reply.words()),
                "missing or displaced follow-up");
            check(t.scene(c,id).speech().equals(reply.words()),"echo lost or mixed with another line");
            c.time+=Campaign.PER_DAY;
            int echoed=a.echoed;
            field(c,0);
            c.command("talk",id,token(l,AID));
            check(a.echoed==echoed&&a.choice==choice&&l.revision==revision+1&&!c.message.contains(reply.words()),"farmed story");
            check(!greet(c,id,Courtesy.SALUTE).equals(reply),"endless echo");
        }
        check(stories.size()==8&&lines.size()==16&&echoes.size()==16&&notes.size()==16,"shared responses");
    }
    private static void concerns(){
        var pay=new HashSet<String>();var orders=new HashSet<String>();
        for(int id=0;id<ALL.length;id++){
            Campaign c=fresh();recruit(c,id,false);field(c,0);
            talk(c,id,ALTERNATIVE);
            c.time+=Campaign.PER_DAY;
            c.gold=0;c.cargo[0]=12;
            var poor=greet(c,id,Courtesy.SALUTE);
            check(poor.motion()==Motion.PONDER&&caption(id,poor.words(),105+2*id)&&pay.add(poor.words())&&
                  poor.words().equals(c.tales.scene(c,id).speech()),"missing pay concern "+id);
            c.career.realm=0;c.career.rank=2;c.gold=100;
            c.parties.add(new Campaign.Party("行军队",Dominion.NOBLE,0,13,0,c.sites.get(0)));
            c.career.attached=c.parties.size()-1;
            var marching=greet(c,id,Courtesy.SALUTE);
            check(marching.motion()==Motion.GREET&&caption(id,marching.words(),106+2*id)&&orders.add(marching.words())&&
                  marching.words().equals(c.tales.scene(c,id).speech()),"missing order concern "+id);
            c.cargo[0]=0;
            check(c.tales.scene(c,id).speech().equals(marching.words()),"orders behind hunger");
            c.gold=0;c.company.wounded[0]=1;c.troops[0]--;
            check(c.tales.scene(c,id).speech().equals(poor.words()),"pay behind orders or casualties");
            c.gold=100;c.company.wounded[0]=0;c.troops[0]++;c.career.detach();
            check(c.tales.scene(c,id).speech().equals(RoadVoices.hungry(c,id,Roadfolk.CAMP[id])),"masked empty granary");
            c.company.wounded[0]=1;c.troops[0]--;
            check(c.tales.scene(c,id).speech().equals(RoadVoices.hurt(c,id,Roadfolk.CAMP[id])),"masked casualty");
        }
    }
    private static void postponed(){
        Campaign c=fresh();recruit(c,0,false);
        at(c,ALL[5].home());talk(c,5,VILLAGE);
        var t=c.tales;var l=t.links[0];int until=t.until,other=t.links[5].revision;
        c.cargo[3]=ALL[5].amount();
        field(c,0);
        check(!option(c,0,AID).available()&&option(c,0,AID).blocked().contains(ALL[5].name()),"spent someone else's parcel");
        var a=l.aftermath;int stale=token(l,AID);
        c.domain.siege=2;
        for(Reply r:t.scene(c,0).options()){
            check(!r.available(),"siege enabled");
            c.command("talk",0,token(l,r.code()));
        }
        c.domain.siege=-1;
        check(t.waiting()==0&&stale==token(l,AID),"action during siege");
        talk(c,0,LATER);
        check(t.waiting()==-1&&t.pending(0)&&a.deferred&&t.tracker(c).contains(ALL[5].name()),"postponement");
        check(Aftermath.journal(c,0).quote().isEmpty()&&Aftermath.journal(c,5)==null,"unspoken decision");
        c.time+=Campaign.PER_DAY;
        field(c,2);
        check(l.aftermath==a&&a.day==1&&a.dead==0&&a.echoed<0&&t.pending(0),"replaced pending event");
        c.command("talk",0,stale);
        check(t.until==until&&t.active==5&&t.links[5].revision==other&&c.cargo[3]==ALL[5].amount(),"changed petition");
        at(c,t.destination(5));
        check(t.preferred(c)==5,"lost handover");
        talk(c,5,PROOF);talk(c,0,LATER);
        check(t.preferred(c)==5&&t.waiting()==0,"hid original verdict");
        talk(c,5,PUBLIC);talk(c,5,INVITE);
        check(t.with(0)&&t.with(5)&&t.pending(0)&&t.waiting()==0&&!t.pending(5),"new rider adopted another story");
        talk(c,0,LATER);talk(c,0,PART);
        check(t.companion==5&&!t.with(0)&&t.pending(0)&&t.waiting()<0,"story adopted by replacement");
        c.cargo[3]=1;c.command("talk",0,token(l,AID));
        check(c.cargo[3]==1&&a.choice==0,"paid absent companion");
        talk(c,0,INVITE);talk(c,0,LATER);
        check(t.waiting()==0&&t.with(5)&&!t.pending(5),"reunion lost original owner");
        talk(c,0,LATER);talk(c,0,PART);
        check(t.waiting()<0&&t.pending(0)&&t.where(0)==c.here,"dismissed story lost");
        talk(c,0,INVITE);talk(c,0,LATER);
        c.here=-1;talk(c,0,AID);
        check(a.choice==AID&&c.cargo[3]==0,"cannot answer in camp");
        var old=Aftermath.journal(c,5);var current=Aftermath.journal(c,0);
        check(old.name().equals(ALL[5].name())&&old.title().equals(ALL[5].title())&&current.name().equals(ALL[0].name())&&
                current.note().startsWith("第2日，")&&current.event().startsWith("第1日"),"swapped journals or backdated decision");
        check(Aftermath.journal(c,-1)==null&&Aftermath.journal(c,8)==null,"invalid journal id");
    }
    private static void encounters(){
        Campaign c=fresh();
        meet(c,1);c.command("auto",0,0);
        check(c.message.contains(SIGNED.text("Tales","。按 P 打开人物簿，办完托付可邀旅伴同行"))&&c.tales.waiting()==-1,"first battle hint");
        at(c,ALL[0].home());talk(c,0,VILLAGE);field(c,0);
        check(c.tales.links[0].aftermath==null&&c.tales.active==0,"petitioner started companion story");
        for(boolean win:new boolean[]{true,false}){
            c=fresh();recruit(c,1,false);
            meet(c,3);c.command("flee",0,0);
            check(c.battles==0&&c.tales.waiting()==-1,"flee counted as battle");
            meet(c,win?1:100);
            c.command("auto",0,0);
            var a=c.tales.links[1].aftermath;
            check(c.battles==1&&a!=null&&a.won==win&&a.injured==c.company.injured(c)&&
                a.dead+a.injured==3-c.count(),"automatic settlement");
            int revision=c.tales.links[1].revision;
            c.finishBattle(!win,new int[]{80},3,8);
            check(c.battles==1&&c.tales.links[1].revision==revision&&a.won==win,"duplicate field callback");
        }
        c=Campaign.create(143748);recruit(c,3,false);at(c,0);
        ServiceSteps.enrol(c);c.career.rank=6;c.sites.get(1).lord=Dominion.HOLDER;at(c,1);
        var p=Dominion.lord(c,4);p.camp=1;p.count=20;p.x=c.x;p.y=c.y;
        c.career.attached=c.parties.indexOf(Dominion.lord(c,0));
        c.command("relieve",1,0);
        check(c.defence()==1,"missing garrison");
        c.finishBattle(true,new int[]{1},2,2,new Campaign.WallReport(new int[]{2,0,1,0},16,20,false));
        var a=c.tales.links[3].aftermath;
        check(a.defending&&a.place.equals(c.sites.get(1).name)&&a.opponent.equals(p.name)&&a.guards==3&&a.allies==2&&a.dead==0&&a.injured==1,
                "mixed army and garrison losses");
        c=fresh();recruit(c,6,false);at(c,8);
        c.domain.siege=8;c.sites.get(8).watch=new int[]{2,1,0,0};
        c.domain.storm(c);
        check(c.encounter>=0,"missing assault");
        c.finishBattle(false,new int[4],1,0,new Campaign.WallReport(new int[]{2,0,0,0},8,0,false));
        a=c.tales.links[6].aftermath;
        check(a.assault&&!a.won&&a.guards==0&&a.dead==0&&a.place.equals(c.sites.get(8).name)&&
              c.sites.get(8).guards()==1,"opposing garrison attributed to our side");
        String guards=SIGNED.text("Campaign","，驻军阵亡 ");
        String own=SIGNED.text("Campaign","本队阵亡 ")+0+SIGNED.slot(7142,"Campaign","string"," 人");
        check(c.message.contains(own)&&!c.message.contains(guards)&&
              c.chronicle.pages.stream().anyMatch(e->e.key==Chronicle.DEFEAT&&!e.detail.contains(guards)),
              "failed assault reported two enemy guards as friendly dead");
    }
    /** Same stock, route and opposing forces as the development world. No injected resources. */
    private static void redThread(){
        Campaign c=Campaign.create(143748L);
        c.command("hire",3,0);c.command("buy",3,4);
        talk(c,0,VILLAGE);at(c,10);talk(c,0,PROOF);talk(c,0,PUBLIC);talk(c,0,INVITE);
        at(c,0);
        var link=c.tales.links[0];
        for(int id:new int[]{4,5}){
            var band=c.parties.get(id);
            band.x=c.x;band.y=c.y;band.count=id==4?6:2;
            c.meet(id);c.command("auto",0,0);
            check(c.victories==id-3,"red thread combat "+id);
            if(id==4){
                check(c.count()==5&&c.company.injured(c)==1&&c.cargo[3]==1&&c.tales.waiting()==0,"red thread first loss");
                talk(c,0,LATER);talk(c,0,LATER);
                check(greet(c,0,Courtesy.SALUTE).motion()==Motion.COMFORT,"red thread greeting");
                int silver=c.gold;
                talk(c,0,AID);
                int named=c.roll.cohort.injured();c.command("treat",0,0);
                check(c.gold==silver-9*(1-named)&&c.count()==6-named&&link.trust==8,"red thread recovery");
                if(named>0){
                    int day=Arrays.stream(c.roll.cohort.until).max().orElseThrow();
                    check(day==c.day()+5&&c.company.occupied(c)==6,"Sanghe shortens recovery");
                    c.time+=(day-c.day())*Campaign.PER_DAY;
                    c.roll.cohort.day(c);
                    check(c.count()==6&&c.company.injured(c)==0,"named soldier discharged");
                }
            }
        }
        check(c.tales.with(0)&&link.outcome==PUBLIC&&link.aftermath.choice==AID&&c.cargo[3]==0&&
            c.count()==6&&c.company.injured()==0,"red thread follow-up");
        var entry=Aftermath.journal(c,0);
        String mark=field("袖子一翻，就知道该找谁了。");
        check(entry.note().contains(field("我拿了一束羊毛给桑禾捻线。她拉过我的袖口，先绣了我的名字。"))&&
            entry.event().contains(field(" 人，负伤 ")+1)&&
            entry.quote().equals(mark),"lost historical casualty after treatment");
        check(greet(c,0,Courtesy.SALUTE).words().equals(mark)&&
            greet(c,0,Courtesy.WAVE).words().equals(SIGNED.text("Courtesy","今早又有人来问那三截红线。")),"red thread memories");
    }
    private static void engagement(Campaign c,boolean won,FieldDeeds deeds){
        meet(c,4);c.finishBattle(won,new int[4],0,0,null,deeds);
    }
    private static void witnesses(){
        FieldDeeds cover=new FieldDeeds(0,0,0,1,-1,-1),counter=new FieldDeeds(1,1,0,0,-1,-1),
            lance=new FieldDeeds(0,0,1,0,-1,-1),mixed=new FieldDeeds(2,1,1,1,-1,-1);
        var unique=new HashSet<String>();
        for(int id=0;id<ALL.length;id++){
            String[] words=new String[3];
            FieldDeeds[] events={cover,counter,lance};
            for(int i=0;i<events.length;i++){
                Campaign c=fresh();recruit(c,id,false);
                var l=c.tales.links[id];int revision=l.revision,trust=l.trust;
                engagement(c,true,events[i]);
                check(l.revision==revision+2&&l.trust==trust+1&&c.tales.waiting()==id,"witness changed story");
                String question=c.tales.scene(c,id).speech();
                var pending=greet(c,id,Courtesy.SALUTE);
                talk(c,id,LATER);
                String heard=Aftermath.journal(c,id).quote();words[i]=heard;
                check(!heard.isBlank()&&caption(id,heard,1+3*id+i)&&unique.add(heard)&&question.startsWith(heard),
                      "missing personal comment "+id+"/"+i);
                check(!pending.words().equals(heard)&&!greet(c,id,Courtesy.SALUTE).words().equals(heard)&&
                    c.tales.waiting()<0&&c.tales.pending(id),"comment suppressed deferral");
                talk(c,id,LATER);talk(c,id,ALTERNATIVE);
                check(Aftermath.journal(c,id).quote().equals(heard)&&greet(c,id,Courtesy.SALUTE).words().equals(heard)
                    &&!greet(c,id,Courtesy.WAVE).words().equals(heard),"lost choice or original wave");
                var saved=Aftermath.journal(c,id);
                Aftermath.witness(c,mixed);
                check(saved.equals(Aftermath.journal(c,id))&&l.outcome==PUBLIC,"duplicate witness changed history");
            }
            Campaign c=fresh();recruit(c,id,false);
            engagement(c,false,mixed);
            check(c.tales.scene(c,id).speech().startsWith(words[0]),"cover priority on defeat");
            talk(c,id,ALTERNATIVE);
            var saved=Aftermath.journal(c,id);
            engagement(c,true,counter);
            var echo=Aftermath.journal(c,id);
            check(echo.note().equals(saved.note())&&echo.event().equals(saved.event())&&
                  greet(c,id,Courtesy.SALUTE).words().equals(echo.quote())&&!unique.contains(echo.quote()),"echo priority");
            c.time+=Campaign.PER_DAY;
            engagement(c,true,new FieldDeeds(1,1,1,0,-1,-1));
            check(greet(c,id,Courtesy.SALUTE).words().equals(words[1]),"counter priority");
            engagement(c,true,new FieldDeeds(1,0,1,0,-1,-1));
            check(greet(c,id,Courtesy.SALUTE).words().equals(words[2]),"check-only suppressed lance");
            int now=c.time;
            meet(c,1);c.command("auto",0,0);
            check(c.time==now&&!unique.contains(greet(c,id,Courtesy.SALUTE).words())&&
                echo.equals(Aftermath.journal(c,id)),"automatic battle borrowed earlier feat");
            engagement(c,true,cover);
            c.time+=2*Campaign.PER_DAY;
            check(!unique.contains(greet(c,id,Courtesy.SALUTE).words()),"old feedback repeated");
        }
        check(unique.size()==24,"shared witness lines");
        for(var none:new FieldDeeds[]{null,new FieldDeeds(3,0,0,0,1,2),new FieldDeeds(0,2,-1,-3,-1,-1)}){
            Campaign c=fresh();recruit(c,0,false);
            engagement(c,true,none);talk(c,0,LATER);
            check(Aftermath.journal(c,0).quote().isEmpty(),"invented successful action");
        }
        Campaign c=fresh();engagement(c,true,mixed);
        recruit(c,0,false);engagement(c,true,lance);talk(c,0,ALTERNATIVE);
        var original=Aftermath.journal(c,0);
        recruit(c,1,false);engagement(c,true,cover);talk(c,1,LATER);
        check(Aftermath.journal(c,0).equals(original)&&!Aftermath.journal(c,1).quote().equals(original.quote()),
            "companion inherited another person's observation");
    }
    private static void saves() throws ReflectiveOperationException {
        try{
            Class<?> gson=Class.forName("com.google.gson.Gson");
            var json=gson.getConstructor().newInstance();
            var write=gson.getMethod("toJson",Object.class);
            var read=gson.getMethod("fromJson",String.class,Class.class);
            Campaign c=fresh();recruit(c,2,false);
            String old=(String)write.invoke(json,c);
            check(!old.contains("aftermath"),"old save fixture");
            c=(Campaign)read.invoke(json,old,Campaign.class);
            meet(c,4);c.finishBattle(true,new int[]{1},0,0,null,new FieldDeeds(1,1,0,0,-1,-1));
            talk(c,2,LATER);
            var remembered=Aftermath.journal(c,2);
            c=(Campaign)read.invoke(json,write.invoke(json,c),Campaign.class);
            check(c.tales.pending(2)&&c.tales.waiting()<0&&c.tales.links[2].aftermath.injured==1,"deferred save");
            check(!remembered.quote().isBlank()&&Aftermath.journal(c,2).equals(remembered),"lost saved observation");
            talk(c,2,LATER);talk(c,2,ALTERNATIVE);
            int[] roster=c.troops.clone();int reward=c.xp;
            c=(Campaign)read.invoke(json,write.invoke(json,c),Campaign.class);
            c.command("talk",2,token(c.tales.links[2],ALTERNATIVE));
            check(!c.tales.pending(2)&&c.xp==reward&&Arrays.equals(c.troops,roster),"replayed saved reward");
            field(c,0);
            check(c.tales.links[2].aftermath.echoed==c.time,"saved consequence");
            System.out.println("AFTERMATH_SAVE legacy=true deferred=true answered=true");
        }catch(ClassNotFoundException absent){System.out.println("AFTERMATH_SAVE Gson unavailable");}
    }
    public static void main(String[] args) throws ReflectiveOperationException{
        choices();concerns();postponed();encounters();redThread();witnesses();saves();
        System.out.printf("AFTERMATH_OK checks=%d companions=8 paths=16 observations=24%n",checks);
    }
}
