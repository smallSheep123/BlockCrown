package cn.blockcrown.sim;

import java.lang.reflect.Method;
import static cn.blockcrown.sim.Campaign.PER_DAY;

/** Translation on ordinary post offers. No hidden clause is injected:
 * all rows come from the actual seed, day, posting house and political map. */
public final class PostChecks {
    private static int checks,saves;
    private static Object gson;
    private static Method read,write;
    private static void check(boolean ok,String reason){
        checks++;
        if(!ok)throw new AssertionError(reason);
    }
    private static void codec()throws ReflectiveOperationException{
        try{
            var type=Class.forName("com.google.gson.Gson");
            gson=type.getConstructor().newInstance();
            read=type.getMethod("fromJson",String.class,Class.class);
            write=type.getMethod("toJson",Object.class);
        }catch(ClassNotFoundException absent){
            System.out.println("Post save checks skipped (Gson unavailable)");
        }
    }
    private static Campaign reload(Campaign c,boolean legacy){
        if(gson==null)return c;
        try{
            String data=(String)write.invoke(gson,c);
            if(legacy){
                String old=data.replaceFirst("\"postTerms\":\\{[^}]*\\},","");
                check(!old.equals(data),"no legacy fixture");
                data=old;
            }
            Campaign copy=(Campaign)read.invoke(gson,data,Campaign.class);
            check(copy.postTerms.valid(copy),"invalid post ledger");
            if(!legacy)check(write.invoke(gson,copy).equals(data),"load changed offer");
            saves++;
            return copy;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void at(Campaign c,int site){
        var p=Realm.PLACES[site];
        c.setFoot(p.bx(),p.bz(),true);
        check(c.here==site,"arrival "+site);
    }
    private static Campaign start(int choice){
        Campaign c=Campaign.create(143748);
        c.safeUntil=20000;
        at(c,30);
        if(choice==0)return c;
        c.tales.companion=5;c.tales.links[5].phase=Tales.FRIEND;c.tales.links[5].trust=20;
        c.stories.joined(5);
        for(var o:c.stories.page(c,5).options())if((o.packet()&31)==choice){
            check(o.available(),"translation unavailable "+o.blocked());
            c.command("story",5,o.packet());
            check(c.stories.choice(5,1)==choice,"translation mode did not stick");
            return c;
        }
        throw new AssertionError("translation option "+choice);
    }
    private static void ask(Campaign c){
        int destination=c.questTo,gold=c.gold;
        long rng=c.random;
        var view=c.post();
        check(view!=null&&view.canAsk()&&view.effect().isEmpty(),"request state");
        c.command("letter",view.packet(),0);
        int log=c.log.size();
        c.command("letter",view.packet(),0);
        check(c.log.size()==log&&c.questTo==destination&&c.gold==gold&&c.random==rng,"request accepted, charged or repeated");
        check(!c.post().canAsk()&&view.packet()!=c.post().packet()&&c.post().title().contains("原话"),"words not revealed");
    }
    private static void accept(Campaign c){
        int ticket=c.post()==null?0:c.post().packet();
        int to=c.offer(),pay=c.reward(to),deadline=c.time+c.postDays(to)*PER_DAY;
        long rng=c.random;
        c.command("quest",ticket,0);c.command("quest",ticket,0);
        check(c.questTo==to&&c.questReward==pay&&c.deadline==deadline&&c.random==rng,"accept/retry");
        check(c.postTerms.valid(c),"invalid signed terms");
    }
    private static void timeout(Campaign c,boolean foot){
        c.time=c.deadline-1;
        if(foot)c.advanceOnFoot();
        else{c.fraction=4;c.speed=1;c.paused=false;c.tick();}
        check(c.questTo<0&&c.questReward==0&&c.deadline<0,"letter did not expire");
    }
    private static void evidence(Campaign c,String bold,String words){
        var e=c.chronicle.pages.get(0);
        check(e.detail.contains(bold)&&e.detail.contains(words),"missing comparison between gist and words");
    }
    private static void questions(){
        Campaign c=start(2);
        long rng=c.random;
        var q=c.post();
        check(q!=null&&q.speech().equals("就是叫你准时送到。")&&q.button().equals("问原话")&&q.title().equals("弥罗说个大意"),"hidden penalty");
        for(int i=0;i<50;i++)check(q.equals(c.post())&&c.random==rng,"opening a page rerolled terms");
        c=reload(c,false);ask(c);
        check(c.message.contains("晚了")&&c.post().speech().contains("晚了"),"missing original words");
        c.command("quest",q.packet(),0);
        check(c.questTo<0&&c.lastQuest<0,"accepted hidden terms after asking");
        c=reload(c,false);
        int first=c.post().packet();
        at(c,10);
        check(c.post().canAsk()&&c.post().speech().contains("照原样"),"other letter disclosed");
        c.command("quest",first,0);c.command("letter",first,0);
        check(c.questTo<0&&c.post().canAsk(),"stale sender");
        ask(c);at(c,30);
        check(c.post().packet()==first,"return to sender forgot disclosure");
        c.time+=PER_DAY;c.command("quest",first,0);
        check(c.questTo<0,"stale day");
        c=start(1);
        check(c.post()!=null&&!c.post().canAsk()&&c.post().speech().contains("倒赔"),"direct translation");
        at(c,10);check(c.post().speech().contains("受过潮"),"direct translation of a wet letter");
        c=start(2);int ticket=c.post().packet();c.tales.companion=-1;
        c.command("quest",ticket,0);
        check(c.questTo<0&&c.post()==null,"translator left before signature");
        c=start(2);c.domain.siege=3;
        ticket=c.post().packet();c.command("letter",ticket,0);c.command("quest",ticket,0);
        check(c.questTo<0&&c.post().canAsk(),"sneaked out of siege to sign");
        c.domain.siege=-1;c.career.realm=4;
        c.command("letter",ticket,0);c.command("quest",ticket,0);
        check(c.questTo<0&&c.post().canAsk(),"passed through enemy gate");
    }
    private static void war(){
        Campaign c=start(2);at(c,11);
        check(c.offer()==33&&!c.post().speech().contains("那条路"),"peaceful destination called a war zone");
        int safe=c.post().packet();c.career.realm=4;
        check(c.post().speech().contains("那条路"),"hostile destination not recognized");
        c.command("quest",safe,0);check(c.questTo<0,"changed war clause ignored");
        ask(c);check(c.post().speech().contains("信差没回来"),"no warning");
        var heard=c.post();
        check(!heard.effect().isEmpty(),"unmarked active border");
        c=reload(c,false);c.war.peace(c,4,5,70);
        check(c.post().speech().contains("信差没回来"),"war changed a disclosed letter");
        check(!c.domain.hostile(4,5)&&c.domain.besieger(c,33)<0&&c.post().speech().equals(heard.speech())&&
            c.post().packet()==heard.packet()&&c.post().effect().isEmpty(),"stale warning after truce");
        accept(c);c=reload(c,false);
        check(c.post().speech().equals(heard.speech())&&c.post().effect().isEmpty()&&c.questTo==33,
            "claiming the border was at war when the letter was signed");
        int cash=c.gold,fee=c.questReward;
        at(c,33);check(c.gold==cash+fee&&c.questTo<0,"extra war penalty");
        c=start(1);at(c,11);c.career.realm=4;
        check(c.post().speech().equals(heard.speech()),"different direct border");
        accept(c);var signed=c.post();c.war.peace(c,4,5,70);c=reload(c,false);
        check(!signed.effect().isEmpty()&&c.post().equals(signed),"lost direct signature history");
        cash=c.gold;fee=c.questReward;
        at(c,33);check(c.gold==cash+fee&&c.questTo<0,"truce invalidated active letter");
        c=start(2);at(c,11);
        var attacker=Dominion.lord(c,9);
        int camp=attacker.camp;attacker.camp=33;
        check(c.post().speech().contains("那条路"),"besieged destination");
        attacker.camp=camp;
        check(!c.post().speech().contains("那条路"),"stale siege");
    }
    private static void legacy(){
        Campaign c=start(0);
        check(c.post()==null,"absent translator");
        accept(c);c=reload(c,true);
        int base=c.questReward,gold=c.gold;
        check(c.post()==null&&base>0,"invented legacy clause");
        at(c,c.questTo);check(c.gold==gold+base,"legacy fee changed");
        c=start(2);accept(c);check(c.questReward==base+base/5,"companion pay was removed");
        int packet=c.post().packet();
        c.encounter=0;c.command("letter",packet,0);c.encounter=-1;
        c.mission.type=FieldMission.BELL;c.command("letter",packet,0);c.mission.type=0;
        check(c.post().canAsk(),"question bypassed a battle");
        c.tales.companion=-1;
        c.command("letter",packet,0);
        check(!c.post().canAsk()&&c.post().button().equals("弥罗不在队中"),"asked absent interpreter");
        c=reload(c,false);c.tales.companion=5;
        check(c.post().canAsk(),"companion forgot accepted letter");
    }
    private static void ordinary(){
        Campaign c=start(0);
        c.tales.companion=5;c.tales.links[5].phase=Tales.FRIEND;
        check(c.post()==null,"unlearned translation");
        int pay=c.reward(c.offer());
        accept(c);check(c.questReward==pay&&c.post()==null,"early companion");
        c=start(2);at(c,0);
        check(c.post().canAsk()&&c.post().button().equals("问原话")&&c.post().effect().isEmpty(),"button disclosed ordinary terms");
        int trust=c.tales.links[5].trust,time=c.time,penalty=c.compact.terms(c,0,2,0);
        c=reload(c,false);ask(c);
        check(c.post().speech().contains("就这些，没别的话了")&&c.post().effect().isEmpty(),"ordinary envelope wording");
        check(c.tales.links[5].trust==trust&&c.time==time&&c.compact.terms(c,0,2,0)==penalty&&
              c.stories.tasks.bonus(c,true)==10&&c.stories.tasks.bonus(c,false)==10,"asked at a cost");
        c.stories.appoint(5);
        check(c.stories.serving(5)&&c.compact.terms(c,0,2,0)==penalty,"diplomat double-counted");
        accept(c);int gold=c.gold;timeout(c,true);
        check(c.gold==gold&&c.postTerms.valid(c),"ordinary overdue fine");
        c=start(0);accept(c);int quoted=c.questReward;
        c.tales.companion=5;c.tales.links[5].phase=Tales.FRIEND;
        gold=c.gold;at(c,c.questTo);
        check(c.gold==gold+quoted,"retroactive translation or fee bonus");
    }
    private static void penalties(){
        for(int route=0;route<4;route++){
            Campaign c=start(route==0?1:2);
            if(route==1)ask(c);
            accept(c);
            if(route==2)ask(c);
            c=reload(c,false);
            int fee=c.questReward,renown=c.renown;
            c.gold=switch(route){case 0,3->10;case 1->0;default->fee+100;};
            int before=c.gold;
            c.tales.companion=-1;
            timeout(c,route%2==0);
            check(c.gold==Math.max(0,before-fee)&&c.renown==renown,"fine amount "+route);
            check(c.log.stream().anyMatch(line->line.contains(before==0?"钱袋已空":"按约倒赔 "+Math.min(fee,before)+" 银")),"fine receipt");
            if(route==3)evidence(c,"就是叫你准时送到","晚了");
            c.gold+=5;int purse=c.gold;c.advanceOnFoot();check(c.gold==purse,"duplicate fine");
        }
        Campaign c=start(2);at(c,10);accept(c);int purse=c.gold;
        timeout(c,false);
        check(c.gold==purse,"wet and late must not stack");
    }
    private static void moisture(){
        for(int route=0;route<4;route++){
            Campaign c=start(route==0?1:2);at(c,10);
            c.career.realm=0;c.career.rank=1;
            int fee=c.reward(c.offer()),destination=c.offer();
            if(route==1)ask(c);
            check(!Civic.errands(c).contains("受过潮"),"street messenger disclosed fine print");
            accept(c);
            check(c.questReward==fee,"changed signed fee");
            check(c.message.contains("收信时就是潮的")== (route<2),"signature annotation");
            // n + floor(n / 5) skips 47. Also exercise a saved face value of
            // 47, including the specified odd-fee rounding rule.
            c.questReward=47;
            if(route==2){
                check(c.post().button().equals("补问原话"),"no signed question");
                c.domain.siege=0;ask(c);c.domain.siege=-1;
                check(c.post().effect().contains("只付 24 银")&&c.message.contains("按手印之前问我"),"late question rewrote the receipt");
            }
            c=reload(c,false);c.tales.companion=-1;
            int gold=c.gold,trust=c.compact.popularity(destination),fame=c.renown,prior=c.career.contracts,influence=c.career.influence;
            at(c,destination);
            int paid=route<2?47:24;
            check(c.gold==gold+paid&&c.message.contains("收到 "+paid+" 银，声望 +3")&&c.renown==fame+3,"wet payment or fame "+route);
            check(c.career.contracts==prior+1&&c.career.influence==influence+1&&c.compact.popularity(destination)==trust+5,
                  "ordinary service rewards lost");
            check(c.post()==null&&c.postTerms.valid(c),"signed record retained");
            if(route==3)evidence(c,"照原样","受过潮");
            c.deliver();check(c.gold==gold+paid,"duplicate letter payment");
        }
        Campaign c=start(2);at(c,10);accept(c);
        int fee=c.questReward,gold=c.gold;
        c.command("visit",c.questTo,0);
        for(int i=0;i<5000&&!c.paused;i++)c.tick();
        check(c.here==12&&c.gold==gold+(fee+1)/2&&c.questTo<0,"normal route delivery");
        c=start(2);at(c,15);accept(c);
        fee=c.questReward;gold=c.gold;
        check((fee&1)!=0,"actual odd offer missing");
        at(c,c.questTo);
        check(c.gold==gold+(fee+1)/2,"rounded down an actual signed fee");
    }
    private static void distribution(){
        Campaign c=start(1);
        long rng=c.random;
        int[][] counts=new int[2][5];
        int n=128*c.sites.size();
        for(int day=0;day<128;day++)for(int from=0;from<c.sites.size();from++){
            c.time=day*PER_DAY+60;c.here=from;
            c.x=c.sites.get(from).x;c.y=c.sites.get(from).y;
            int flag=c.sites.get(c.offer()).faction;
            for(int war=0;war<2;war++){
                c.career.realm=war==0?Dominion.FREE:Council.rival(flag);
                String line=c.post().speech();
                counts[war][line.contains("倒赔")?0:line.contains("受过潮")?1:
                         line.contains("信差没回来")?2:line.contains("路上别耽搁")?3:4]++;
            }
        }
        check(c.random==rng&&counts[0][2]==0,"peacetime danger or changed campaign RNG");
        for(int war=0;war<2;war++){
            int[] group=counts[war];
            int total=group[0]+group[1]+group[2];
            check(Math.abs(total-n/4)<n/40,"hazard incidence "+total);
            for(int kind=0;kind<2+war;kind++)check(Math.abs(group[kind]-total/(2+war))<total/12,"biased hazards");
            check(Math.abs(group[3]-group[4])<n/16,"biased safe wording");
        }
    }
    public static void main(String[] args)throws ReflectiveOperationException{
        codec();questions();war();legacy();ordinary();penalties();moisture();distribution();
        System.out.println("PostChecks OK · "+checks+" assertions, "+saves+" save cycles");
    }
}
