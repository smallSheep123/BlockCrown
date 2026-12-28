package cn.blockcrown.sim;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.StoryWork.*;
import static cn.blockcrown.sim.StoryText.ALL;

/** Branch coverage for the 24 personal histories. Fixtures can prepare a
 * court, supplies or military result, but never inject a story stage, answer,
 * receipt, timer or route cursor. Each attempt starts before chapter one. */
public final class PersonStoryChecks {
    private static int tests,scenes,answers,journeys,battles,payments,reloads;
    private static String current;
    private static Object codec;
    private static Method write,read;
    // The signed volume is a delta over the reviewed text, including its timing corrections.
    // Match the original words and the named slot, never a draft's transient row number.
    static final SignedEdition EDITION=SignedEdition.read("StoryText","ChapterTasks","ChapterResults",
            "Stories","StoryWork","StoryVariants","ChapterDocket","CompanionLines","ChapterBattle");
    static String revised(String owner,String prior){return EDITION.text(owner,prior);}
    private static final java.util.Map<String,String> SLOTS=new java.util.HashMap<>();
    static String story(String tag,String prior){
        if(!prior.isEmpty()){
            String previous=SLOTS.putIfAbsent(tag,prior);
            check(previous==null||previous.equals(prior),"inconsistent source at "+tag);
        }
        return EDITION.text("StoryText",tag,prior);
    }
    static String taskLine(String prior){return revised("ChapterTasks",prior);}
    static String variantLine(String prior){return revised("StoryVariants",prior);}
    private static String outcomeLine(String prior){return revised("ChapterResults",prior);}
    // The branch manuscript contains chapter titles, not the 24 book titles.
    private static final String[] BOOK_TITLES={
        "把人缝回名册","渡谁过河","不留脚印的人","让钟再响",
        "第九把钥匙","译错的那句话","井底的星","替死者归鞍",
        "奥德里克《十六把椅子》","芮娜《门牌》","灰帆·莫德《没有海的舰队》","赫罗《过关价》",
        "伊蕾娜《空王座》","乌尔夫《林中客》","斐里斯《哑钟》","老狮·格兰《老狮的晚饭》",
        "玛蕾克《白炬》","铎林《霜镜》","芙岚《按价入座》","老陶·安瑟《印泥》",
        "萨弥尔《沙海规矩》","伊莎《代笔》","托岚《角杯》","阿莉芙《不借的林子》"
    };
    private static int samples,longestTitle,longestLine;
    private static String longestAt="";
    private static void caption(String title,String words,int code){
        if(words==null||words.isBlank())return;
        samples++;
        check(CaptionLimits.fits(title,words),"field caption "+code+" title="+title.length()+" words="+words.length());
        longestTitle=Math.max(longestTitle,title.length());
        if(words.length()>longestLine){longestLine=words.length();longestAt=code<100?"0"+code:Integer.toString(code);}
    }
    static void captions(Campaign c,int k){
        int act=c.stories.stage(k);
        int code=100*k+10*act+c.stories.choice(k,act);
        String job=k<8&&c.stories.retained(k)?c.stories.status(c,k):Stories.role(c,k);
        String title=Stories.name(k)+"（"+job+"）";
        caption(title,c.stories.salute(c,k),code);
        if(k>=8)caption(title,c.audience.fieldGreeting(c,k-8),code);
        else if(c.tales.present(c,k)){
            caption(title,c.stories.recent(c,k),code);
            for(int signal:new int[]{Courtesy.WAVE,Courtesy.SALUTE}){
                var reply=Courtesy.answer(c,signal,6,k,c.tales.with(k));
                if(reply!=null)caption(title,reply.words(),code);
            }
        }
    }
    static String captionReport(){
        return " fieldSamples="+samples+" titleMax="+longestTitle+"/"+CaptionLimits.TITLE+
                " wordsMax="+longestLine+"/"+CaptionLimits.WORDS+" longestAt="+longestAt;
    }
    private static void check(boolean b,String hint){
        tests++;
        if(!b)throw new AssertionError(current+" · "+hint);
    }
    static void gson()throws ReflectiveOperationException{
        try{
            Class<?> cl=Class.forName("com.google.gson.Gson");
            codec=cl.getConstructor().newInstance();
            write=cl.getMethod("toJson",Object.class);
            read=cl.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException noGson){System.out.println("Person saves skipped (Gson unavailable)");}
    }
    static Campaign reload(Campaign c){
        if(codec==null)return c;
        try{
            String json=(String)write.invoke(codec,c);
            Campaign copy=(Campaign)read.invoke(codec,json,Campaign.class);
            check(copy.stories.valid(copy)&&copy.mission.valid(copy),"invalid save");
            check(write.invoke(codec,copy).equals(json),"changed on load");
            reloads++;
            return copy;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    /** A pre-variant receipt knows its choice, but not that a witness or
     * warehouse appendix existed. A present-day condition is not evidence. */
    static void legacyReading(Campaign c,int k,int act,int pick){
        if(codec==null)return;
        try{
            String json=(String)write.invoke(codec,c);
            String legacy=json.replaceAll(",\"variants\":\\[(?:[0-9]+,){3}[0-9]+\\]","");
            check(!legacy.equals(json),"no recorded variant");
            Campaign old=reload((Campaign)read.invoke(codec,legacy,Campaign.class));
            var page=old.stories.page(old,k);
            String original=ALL[k].chapters()[act-1].answers()[pick-1].reply();
            check(old.stories.choice(k,act)==pick&&old.stories.context(old,k,act)==0&&
                    page.speech().equals(original)&&page.reading().spoken().equals(original)&&
                    page.reading().after().isEmpty()&&page.history()[act-1].contains(original)&&
                    old.stories.salute(old,k).equals(original),"invented postscript on legacy choice "+code(k,act,pick));
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    static Campaign withoutKeySnapshot(Campaign c){
        if(codec==null)return c;
        try{
            String json=(String)write.invoke(codec,c);
            String legacy=json.replace(",\"keysHidden\":false","");
            check(!legacy.equals(json),"missing modern key receipt");
            return (Campaign)read.invoke(codec,legacy,Campaign.class);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static String normal(String text){return text.replace('“','「').replace('”','」');}
    private static void script()throws java.io.IOException{
        current="dialogue";
        Path file=Path.of("design","claude","八十章人物台词.txt");
        if(!Files.exists(file))file=Path.of("BlockCrown").resolve(file);
        if(!Files.exists(file)){System.out.println("Source comparison skipped (design file unavailable)");return;}
        var edits=new java.util.HashMap<String,String[]>();
        var changes=new java.util.HashMap<String,String[]>();
        for(String row:Files.readAllLines(file.resolveSibling("36/人物对白_时序校勘.tsv"))){
            String[] v=row.split("\\t",-1);
            if(v[0].equals("编号"))continue;
            check(v.length==4&&changes.put(v[0],v)==null,"invalid timing row "+row);
        }
        check(changes.size()==48,"missing timing rows");
        for(String row:Files.readAllLines(file.resolveSibling("人物对白_定稿.tsv"))){
            String[] v=row.split("\\t",-1);
            if(!v[1].equals("StoryText"))continue;
            String[] key=v[4].split(" ");
            check(edits.put(key[1]+" "+key[2],v)==null,"duplicate revision "+v[0]);
        }
        check(edits.size()==540,"incomplete dialogue revisions");
        boolean[][] found=new boolean[24][4];
        int chapters=0,branches=0;
        for(String line:Files.readAllLines(file)){
            String[] a=line.replace("\ufeff","").split("[|]",-1);
            if(!a[0].matches("[CGK][0-7]-[1-4]"))continue;
            int side=a[0].charAt(1)-'0',act=a[0].charAt(3)-'1';
            int k=switch(a[0].charAt(0)){case 'C'->side;case 'K'->8+Council.KING[side];default->8+Council.GENERAL[side];};
            var scene=ALL[k].chapters()[act];
            check(!found[k][act]&&a.length==4+scene.answers().length*3,a[0]+" choice count");
            String book=a[0].substring(0,2)+" "+Stories.name(k)+"/",chapter=book+(act+1)+"/";
            if(act==0)check(story(book+"卷名",BOOK_TITLES[k]).equals(ALL[k].title()),"book title "+a[0]);
            a[1]=story(chapter+"章名",a[1]);
            a[3]=story(chapter+"目标",a[3]);
            for(int n=2;n<a.length;n++){
                if(n==3||n%3==2&&n>2)continue;
                String key=n==2?a[0]+" 开场":a[0]+"/"+((n-4)/3+1)+(n%3==1?" 选项":" 答话");
                String[] edit=edits.remove(key);
                check(edit!=null&&normal(a[n]).equals(normal(edit[5])),key+" source record");
                String[] timed=changes.get(edit[0]);
                String slot=n==2?chapter:chapter+((n-4)/3+1)+"/";
                if(timed!=null)check(edit[6].equals(timed[1]),"mismatched original "+edit[0]);
                if(n>2&&n%3==0){
                    String start=timed==null?"":timed[2];
                    check(scene.answers()[(n-4)/3].undertaking().equals(story(slot+"应下",start)),
                            "acceptance "+edit[0]);
                }
                String prior=(timed==null?edit[6]:timed[3]).replace('「','‘').replace('」','’');
                a[n]=story(slot+(n==2?"引语":n%3==1?"选择":"结果"),prior);
            }
            found[k][act]=true;chapters++;
            check(a[1].equals(scene.title())&&normal(a[2]).equals(normal(scene.speech()))&&
                normal(a[3]).equals(normal(scene.objective())),a[0]+" opening or objective");
            for(int i=0;i<scene.answers().length;i++){
                var answer=scene.answers()[i];branches++;
                check(normal(a[4+3*i]).equals(normal(answer.label()))&&normal(a[6+3*i]).equals(normal(answer.reply())),
                    a[0]+" answer "+(i+1));
            }
        }
        check(edits.isEmpty()&&chapters==80&&branches==230,"missing manuscript rows");
        check(SLOTS.size()==762,"missing or duplicated named source slots");
        EDITION.complete("StoryText");
    }
    static Campaign world(){
        Campaign c=new Campaign();
        c.seed=c.random=143748L;
        Realm.populate(c);Dominion.init(c);
        // Movement is sampled at the public three-dimensional arrival hook.
        // Only actors and their timers advance, not unrelated AI wars.
        c.gold=6000;c.renown=70;c.troops[0]=18;
        Arrays.fill(c.cargo,10);c.cargo[0]=24;
        for(var b:c.audience.bonds)b.trust=20;
        visit(c,0);
        return c;
    }
    static void visit(Campaign c,int site){
        if(site<0)return;
        var p=Realm.PLACES[site];
        int before=c.here;
        c.setFoot(p.bx(),p.bz(),true);
        check(c.here==site,"arrival "+site);
        if(before==site)c.deliver();
    }
    static void pass(Campaign c,int ticks){
        for(int i=0;i<ticks;i++){c.time++;c.stories.tick(c);}
    }
    private static void walk(Campaign c,int ticks,boolean riding){
        var place=Realm.PLACES[44];
        for(int i=0;i<ticks;i++){
            c.stories.onFoot(c,riding,false);
            c.setFoot(place.bx()+(c.x<=Terrain.gridX(place.bx())?1:-1),place.bz(),true);
            pass(c,1);
        }
    }
    private static void evening(Campaign c){
        pass(c,Math.floorMod(20*PER_HOUR-c.time,PER_DAY));
    }
    private static void talk(Campaign c,int k,int code){
        var scene=c.tales.scene(c,k);
        for(var reply:scene.options())if(reply.code()==code){
            check(reply.available(),"ordinary conversation "+reply.blocked());
            c.command("talk",k,Tales.token(c.tales.links[k],code));return;
        }
        throw new AssertionError(current+" missing ordinary reply "+code+" "+scene.title());
    }
    static void recruit(Campaign c,int k,boolean sold){
        var contact=Roadfolk.ALL[k];
        visit(c,contact.home());talk(c,k,Tales.VILLAGE);
        visit(c,contact.refuge());talk(c,k,Tales.PROOF);
        talk(c,k,sold?Tales.SELL:Tales.PUBLIC);
        if(c.tales.links[k].trust<3)talk(c,k,Tales.MAKE_GOOD);
        talk(c,k,Tales.INVITE);
        check(c.tales.with(k)&&c.stories.ever(k)&&c.stories.stage(k)==0,"recruit");
    }
    private static void encounter(Campaign c,boolean won,boolean answer,boolean sew){
        var enemy=c.parties.get(4);
        c.stories.battle(c,enemy,won,-1,-1,null,0,1);
        c.tales.afterBattle(c,enemy,won,0,1,0,-1,0);
        int k=c.tales.companion;
        if(answer&&k>=0&&c.tales.pending(k))talk(c,k,sew?Tales.AID:Tales.ALTERNATIVE);
    }
    private static int code(int k,int act,int n){return 100*k+10*act+n;}
    static Stories.Option option(Campaign c,int k,int choice){
        var page=c.stories.page(c,k);
        for(var o:page.options())if((o.packet()&31)==choice)return o;
        throw new AssertionError(current+" · no option "+choice+" "+page.guide()+" "+Arrays.toString(page.options()));
    }
    static void choose(Campaign c,int k,Stories.Option o){
        check(o.available(),"blocked "+o.label()+" "+o.blocked());
        c.command("story",k,o.packet());
        int money=c.gold,fame=c.renown,n=c.stories.stage(k),serial=c.mission.serial;
        int[] load=c.cargo.clone();
        c.command("story",k,o.packet());
        check(c.gold==money&&c.renown==fame&&Arrays.equals(load,c.cargo)&&c.mission.serial==serial&&
            c.stories.stage(k)==n,"replayed "+o.label());
        check(c.stories.valid(c),"invalid commitment");
    }
    static void turn(Campaign c,int k,int act){
        if(act>1)pass(c,k<8?Stories.DAYS:6*PER_HOUR);
        evening(c);
        int site=k<8?partnerSite(k,act):courtSite(c,k,act,Stories.seat(c,k));
        visit(c,site);
        var page=c.stories.page(c,k);
        var scene=c.stories.script(c,k,act);
        check(c.stories.ready(c,k)&&page.title().equals(ALL[k].title())&&
            page.chapter().contains(scene.title())&&page.speech().equals(scene.speech()),
            "opening "+code(k,act,0)+" "+page.guide());
        boolean away=k>=8&&c.compact.absent(c,k-8)&&c.compact.detained(k-8)!=Compact.RETIRED;
        check(c.stories.inPerson(c,k,page)!=away,"wrong presence at the appointed meeting "+code(k,act,0));
        check(page.history().length==act-1,"history ahead");
        for(int n=1;n<=scene.answers().length;n++)
            check(option(c,k,n).label().equals(scene.answers()[n-1].label()),"mismatched option");
    }
    private static void notYet(Campaign c,int k,int act){
        check(c.stories.busy(k)&&!c.stories.ready(c,k)&&c.stories.stage(k)==act-1,"premature completion");
        var o=option(c,k,10);
        check(!o.available()&&!o.blocked().isBlank(),"missing task");
        c.command("story",k,o.packet());
        check(c.stories.busy(k)&&c.stories.stage(k)==act-1,"accepted early report");
    }
    private static Campaign fight(Campaign c,int k,int site,boolean save){
        check(c.stories.page(c,k).place()==site&&c.here==site&&c.stories.ready(c,k),"wrong battle site");
        var order=option(c,k,12);
        choose(c,k,order);
        check(c.mission.active()&&c.mission.action==k&&c.mission.site==site&&c.mission.valid(c),"no field ticket");
        battles++;
        if(save)c=reload(c);
        int serial=c.mission.serial;
        check(FieldMission.chapterKey(c.mission.returnPage())==k,"field return opened another actor");
        var b=c.mission.chapter;
        check(b!=null,"missing field chapter");
        b.breached=b.code==ChapterBattle.CONVOY;b.alarm=true;
        c.mission.settle(c,FieldMission.SUCCESS,ChapterResults.target(b.code),false,new int[4],0);
        if(b.code==ChapterBattle.STORE)choose(c,k,option(c,k,ChapterResults.SHARE));
        c.command("story",k,order.packet());
        check(!c.mission.active()&&c.mission.serial==serial,"replayed battle");
        return c;
    }
    private static Campaign expedition(Campaign c,int k,int act,int n,boolean save){
        int code=code(k,act,n);
        check(c.stories.taskCode(k)==code,"missing expedition");
        if(ChapterTasks.translation(code)){
            int before=c.time;
            for(int i=0;i<3;i++){
                check(c.stories.tasks.topic()==i,"old topic");
                check(voiced(c,k),"envoy unavailable at the negotiating table "+i);
                if(i==0){
                    var opening=c.stories.page(c,k);
                    visit(c,37);
                    check(!voiced(c,k)&&c.stories.page(c,k).speech().equals(opening.speech()),"envoy followed the player");
                    visit(c,21);check(voiced(c,k),"envoy did not resume");
                }
                Campaign signing=i==2&&code==544&&save?reload(c):null;
                choose(c,k,option(c,k,code<=542?ChapterDocket.HARD:ChapterDocket.SOFT));
                if(signing!=null&&signing!=c)
                    check(c.stories.inPerson(c,k,c.stories.page(c,k),signing)&&!voiced(c,k),
                            "farewell not confined to signing "+code);
                if(save)c=reload(c);
            }
            check(c.time-before==4*PER_HOUR,"negotiation clock");return c;
        }
        if(code==1221){
            visit(c,0);if(save)c=reload(c);
            check(c.routes.loaded(),"no secret cargo");visit(c,2);
            check(c.routes.opened()&&!c.routes.loaded(),"no delivery");return c;
        }
        if(code==1322){
            visit(c,8);
            check(c.routes.pauseQuestion(),"missed rest stop");
            if(save)c=reload(c);
            check(voiced(c,k)&&!Audience.present(c,k-8),"the prisoner needs no audience with the marshal");
            choose(c,k,option(c,k,ChapterDocket.FIRST+2));
            if(c.routes.engagement(k)==1322){
                choose(c,k,option(c,k,ChapterDocket.ENTER));
                if(save)c=reload(c);
                c.mission.settle(c,FieldMission.SUCCESS,1,false,new int[4],0,0,null);
            }
            check(c.stories.heldSair(),"prisoner missing");return c;
        }
        if(code==1013){
            for(int i=0;i<4000&&c.routes.active(code);i++){
                if(c.routes.engagement(k)==code){
                    choose(c,k,option(c,k,ChapterDocket.ENTER));
                    if(save)c=reload(c);
                    c.mission.settle(c,FieldMission.SUCCESS,1,false,new int[4],0,0,null);
                    continue;
                }
                c.x=c.routes.shipX();c.y=c.routes.shipY();
                var end=c.sites.get(23);
                c.here=Math.hypot(c.x-end.x,c.y-end.y)<.01?23:-1;
                pass(c,1);c.routes.tick(c);
            }
            check(c.routes.launched(c),"ship stalled");return c;
        }
        int target=ChapterDocket.opening(c,code);
        if(target>c.time){
            int stamp=option(c,k,ChapterDocket.ENTER).packet();
            c.command("story",k,stamp);
            check(!c.mission.active(),"outside time window");
            pass(c,target-c.time);
        }
        choose(c,k,option(c,k,ChapterDocket.ENTER));
        check(c.mission.active()&&c.mission.chapter!=null&&c.mission.chapter.code==code,"missing field "+code);
        if(save)c=reload(c);
        var b=c.mission.chapter;
        if(code==123)b.stage=2;
        if(code==232)b.extra=1;
        if(code==721)b.extra=7;
        if(code==521||code==1311)b.flags=7;
        int progress=switch(code){case 441->9;case 721->7;case 123->1;default->3;};
        int before=c.time,elapsed=c.stories.tasks.hoursAfter(c,b,FieldMission.SUCCESS);
        c.mission.settle(c,FieldMission.SUCCESS,progress,false,new int[4],0);
        check(c.time==before+elapsed*PER_HOUR&&!c.mission.active(),"field clock");
        if(code==1412)pass(c,Math.floorMod(6*PER_HOUR-c.time,PER_DAY));
        return save?reload(c):c;
    }
    private static Campaign work(Campaign c,int k,int act,int n,Plan p,boolean verifySave){
        int before=c.gold;
        if(p.route.length>0)journeys++;
        if(verifySave)c=reload(c);
        if(p.event==TASK)return expedition(c,k,act,n,verifySave);
        for(int j=0;j<p.route.length;j++){
            int site=p.route[j];
            notYet(c,k,act);
            check(c.stories.page(c,k).place()==site,"wrong waypoint");
            if(p.event==FOREST)c.stories.onFoot(c,false,true);
            visit(c,site);
            if(verifySave&&j==0&&p.route.length>1)c=reload(c);
            if(p.event==FIGHT&&j==0){
                c=fight(c,k,site,verifySave);
                if(verifySave)c=reload(c);
                check(c.stories.busy(k)&&c.stories.stage(k)==act-1&&c.compact.choice(k-8,act)==0,
                    "interception counted as delivery");
            }
        }
        if(p.event==TAKE){
            c.war.cede(c,9,0);visit(c,9);
        }
        if(p.event==WALK){
            pass(c,p.wait);notYet(c,k,act);
            walk(c,p.wait,true);notYet(c,k,act);
            walk(c,p.wait-1,false);notYet(c,k,act);
            if(verifySave)c=reload(c);
            walk(c,1,false);
        }else if(p.wait>0){
            if(p.hold>=0)visit(c,p.hold);
            pass(c,p.wait-1);notYet(c,k,act);pass(c,1);
        }
        switch(p.event){
            case WIN->{
                notYet(c,k,act);
                c.stories.battle(c,Dominion.lord(c,0),true,-1,-1,null,0,0);notYet(c,k,act);
                c.stories.battle(c,Dominion.lord(c,7),true,-1,-1,null,0,0);
            }
            case NIGHTS->{
                visit(c,40);pass(c,10*PER_HOUR);notYet(c,k,act);
                pass(c,PER_DAY-1);notYet(c,k,act);pass(c,1);
            }
            case SWORN->{pass(c,28*PER_DAY-1);notYet(c,k,act);pass(c,1);}
            case FIGHT->{if(p.route.length==0)return fight(c,k,p.hold,verifySave);}
        }
        check(c.gold==before&&c.stories.ready(c,k),"not ready "+code(k,act,n)+" "+c.stories.page(c,k).guide());
        choose(c,k,option(c,k,10));
        return c;
    }
    static Campaign play(Campaign c,int k,int act,int n,boolean checkSave){
        turn(c,k,act);
        if(code(k,act,n)==123)pass(c,14*PER_HOUR);
        var plan=StoryWork.plan(c,k,act,n);
        var o=option(c,k,n);
        int money=c.gold,stock=plan.good<0?0:c.cargo[plan.good];
        choose(c,k,o);
        if(plan.price>0||plan.units>0)payments++;
        if(c.stories.busy(k)){
            check(c.gold==money-plan.price&&(plan.good<0||c.cargo[plan.good]==stock-plan.units),"wrong advance");
            c=work(c,k,act,n,plan,checkSave);
        }
        check(!c.stories.busy(k)&&!c.stories.failed(k,act)&&c.stories.stage(k)==act&&c.stories.choice(k,act)==n,
            "answer not recorded "+code(k,act,n));
        captions(c,k);
        var output=c.stories.page(c,k);
        var scene=c.stories.script(c,k,act);
        var answer=scene.answers()[n-1];
        // The eighth review split the advance instruction from the receipt.
        // This path signs the confession and leaves the warehouse undetected.
        String after=switch(code(k,act,n)){
            case 123->taskLine("行，手印按了，墨也干了。往后这人要是想改口，叫他先看看自己那根手指头。");
            case 423->taskLine("全是粮，满满一仓，老鼠都比矿工吃得胖。封条你收好，别沾了雪，上头的字还有用。");
            default->answer.reply();
        };
        check(output.history().length==act&&output.history()[act-1].contains(scene.speech())&&
            output.history()[act-1].contains(answer.label())&&output.history()[act-1].contains(after)&&
            (ChapterResults.early(code(k,act,n))||after.equals(c.stories.lastReply(k))),"lost dialogue "+code(k,act,n));
        if(act==Stories.size(k))check(Arrays.stream(output.options()).allMatch(button->(button.packet()&31)>=ChapterDocket.ENTER)&&
            output.speech().equals(c.stories.lastReply(k)),"terminal page");
        if(k<8&&act==4)check(Compact.has(c.compact.copies,k)==c.stories.completed(k),"companion manuscript");
        if(k>=8){
            int hero=k-8;
            check(c.compact.choice(hero,act)==n,"missing council memory");
            if(act==(Stories.ruler(k)?2:3))check(Compact.has(c.compact.copies,hero/2),"missing manuscript");
            if(act==2&&hero==Council.GENERAL[hero/2]&&CourtActs.evidence(100*hero+20+n))
                check(c.compact.proof(hero/2)>=1,"missing testimony");
        }
        check(c.stories.valid(c),"invalid after chapter");
        return c;
    }
    static Campaign prior(int k,int act,int n){
        int goal=code(k,act,n);
        Campaign c=world();
        if(k<8){
            recruit(c,k,goal==134||goal==143||goal==422);
            encounter(c,true,true,goal!=22);
            c.tales.links[k].trust=20;
        }
        if(goal==643)c.sites.get(41).lord=Dominion.HOLDER;
        if(goal==813)c=play(c,9,1,1,false);
        if(goal==932)c.war.nations[0].authority=39;
        if(goal==1532)c.war.nations[3].authority=49;
        if(goal==1033||goal==1933)c.sites.get(4).lord=Dominion.HOLDER;
        if(k==8||k==11||k==12||k==14)c.compact.trace((k-8)/2,2);
        if(goal==1531){
            c.compact.trace(3,2);
            for(int j=1;j<=3;j++)c=play(c,14,j,1,false);
        }
        for(int j=1;j<act;j++){
            int pick=goal==43&&j==3?3:goal==243&&(j==2||j==3)?2:1;
            c=play(c,k,j,pick,false);
        }
        if(goal==243){
            c.compact.trace(0,2);visit(c,21);
            c.command("council",401,Council.page(c,401).options()[0].packet());
            check(c.compact.publicCase(0),"no hearing");
        }
        return c;
    }
    private static void cast(){
        for(int k=0;k<ALL.length;k++){
            check(ALL[k].chapters().length==Stories.size(k),"chapter count");
            for(int act=1;act<=Stories.size(k);act++){
                scenes++;
                var chapter=ALL[k].chapters()[act-1];
                for(int n=1;n<=chapter.answers().length;n++){
                    current=Stories.name(k)+" · "+chapter.title()+" #"+n+" ("+code(k,act,n)+")";
                    var settled=play(prior(k,act,n),k,act,n,true);
                    if(act==Stories.size(k)&&n==1)check(reload(settled).stories.choice(k,act)==n,"lost ending");
                    answers++;
                }
            }
        }
        check(scenes==80&&answers==230,"cast coverage");
    }
    private static void fromTheVillage(){
        current="ordinary companion path";
        // The starting purse, backpack, trust, renown and roster are untouched.
        // Source the wool in the market and earn trust through campaign battles.
        Campaign c=Campaign.create(143748L);
        c.command("buy",3,4);
        check(c.cargo[3]>=4,"starting wool");
        recruit(c,0,false);
        visit(c,9);check(!c.stories.ready(c,0),"opened without wounded");
        c.encounter=4;c.finishBattle(true,new int[]{1,0,0,0});
        check(c.tales.pending(0)&&c.tales.links[0].aftermath.injured>0,"actual wounded");
        talk(c,0,Tales.AID);
        for(int act=1;act<=4;act++){
            int fights=0;
            while(c.tales.links[0].trust<4*act&&fights++<16){
                pass(c,Stories.DAYS);
                encounter(c,true,false,false);
            }
            c=play(c,0,act,act==4?2:1,true);
        }
        check(c.stories.partyRole(c,0)&&c.compact.proof(0)==2&&Compact.has(c.compact.copies,0),
            "quartermaster and original");
        String reply=c.stories.lastReply(0);
        check(!reply.isBlank()&&c.stories.salute(c,0).equals(reply),"field reply");
        pass(c,PER_DAY-1);c=reload(c);
        check(c.stories.salute(c,0).equals(reply),"greeting expired after midnight");
        pass(c,1);
        check(c.stories.salute(c,0).equals(revised("CompanionLines","衣裳点过了，一件没多，一件没少。你吃了没？")),"daily greeting retained reply");
    }
    private static void costs(){
        current="introductions and fees";
        Campaign c=world();c.renown=20;c.gold=72;
        turn(c,9,1);
        var stale=option(c,9,1);
        c.renown=19;c.command("story",9,stale.packet());
        check(c.gold==72&&!c.stories.busy(9),"undisclosed introduction fee");
        c.renown=0;
        var offer=option(c,9,1);
        check(offer.hint().contains("72")&&offer.hint().contains(revised("StoryWork","（含引荐礼）")),"introduction disclosure");
        c.gold=71;c.command("story",9,offer.packet());
        check(c.gold==71&&!c.stories.busy(9)&&!option(c,9,1).available(),"stale funding");
        c.gold=72;choose(c,9,offer);
        check(c.gold==0&&c.stories.busy(9),"intro plus chapter fee");
        c=reload(c);pass(c,8*PER_HOUR);
        choose(c,9,option(c,9,10));
        pass(c,6*PER_HOUR-1);check(!c.stories.ready(c,9),"six hours");
        pass(c,1);check(option(c,9,1).available(),"gift demanded twice");
        check(c.gold==0&&c.stories.stage(9)==1,"negative purse");

        current="goods and proof";
        c=prior(4,1,1);turn(c,4,1);
        c.cargo[0]=4;offer=option(c,4,1);c.cargo[0]=3;
        c.command("story",4,offer.packet());
        check(!c.stories.busy(4)&&c.cargo[0]==3,"missing loaves");
        c.cargo[0]=4;choose(c,4,offer);check(c.cargo[0]==0,"bread charge");
        pass(c,PER_DAY);choose(c,4,option(c,4,10));
        pass(c,Stories.DAYS-1);visit(c,24);
        check(!c.stories.ready(c,4),"three days");
        pass(c,1);check(c.stories.ready(c,4),"three-day boundary");
        c=world();recruit(c,5,true);c.tales.links[5].trust=20;
        c=play(c,5,1,1,false);c=play(c,5,2,1,false);turn(c,5,3);
        check(!option(c,5,1).available(),"reveal without returning the dividend");
        c.gold=84;check(!option(c,5,11).available(),"refund below cost");
        c.gold=85;choose(c,5,option(c,5,11));
        check(c.gold==0&&c.stories.refunded(5)&&option(c,5,1).available(),"refund");
        choose(c,5,option(c,5,1));check(c.compact.proof(5)==2,"restored original");

        current="wealth tier";
        c=prior(18,3,2);turn(c,18,3);c.gold=3599;
        check(!option(c,18,2).available(),"wealth threshold");
        c.gold=3600;choose(c,18,option(c,18,2));check(c.gold==1200,"wealth charged twice");
    }
    private static void interrupted(){
        current="escort and clocks";
        Campaign c=prior(0,3,1);turn(c,0,3);choose(c,0,option(c,0,1));
        c.stories.battle(c,c.parties.get(4),false,-1,-1,null,0,1);
        choose(c,0,option(c,0,10));
        check(c.stories.failed(0,3)&&c.compact.proof(0)==0&&c.stories.salute(c,0).isEmpty(),"faked rescue");
        turn(c,0,4);check(!option(c,0,1).available()&&option(c,0,3).available(),"missing witness");

        c=prior(23,2,2);turn(c,23,2);choose(c,23,option(c,23,2));
        c.stories.battle(c,c.parties.get(4),false,-1,-1,null,0,1);
        check(!c.stories.failed(23,2),"single convoy loss");
        c=reload(c);c.stories.battle(c,c.parties.get(4),false,-1,-1,null,0,1);
        choose(c,23,option(c,23,10));
        check(c.stories.failed(23,2)&&c.compact.proof(7)==0,"lost two convoys");

        for(int elapsed:new int[]{7*PER_DAY,7*PER_DAY+1}){
            c=world();turn(c,22,1);choose(c,22,option(c,22,2));
            pass(c,elapsed);visit(c,46);choose(c,22,option(c,22,10));
            check(c.stories.failed(22,1)==(elapsed>7*PER_DAY),"seven-day deadline");
        }
        c=world();turn(c,22,1);choose(c,22,option(c,22,1));
        c.career.realm=6;pass(c,1);c.career.realm=Dominion.FREE;
        choose(c,22,option(c,22,10));check(c.stories.failed(22,1),"war oath");
        c=prior(8,2,1);turn(c,8,2);choose(c,8,option(c,8,1));
        visit(c,9);c.war.cede(c,9,0);pass(c,PER_DAY-1);c.war.cede(c,9,2);pass(c,1);
        c.war.cede(c,9,0);pass(c,1);notYet(c,8,2);pass(c,PER_DAY-1);
        choose(c,8,option(c,8,10));check(c.stories.stage(8)==2,"recaptured");

        current="paused companion";
        c=prior(1,1,1);turn(c,1,1);choose(c,1,option(c,1,1));
        pass(c,4*PER_HOUR);talk(c,1,Tales.PART);pass(c,PER_DAY);
        check(!c.stories.ready(c,1),"absent advancement");
        talk(c,1,Tales.INVITE);pass(c,8*PER_HOUR-1);notYet(c,1,1);
        pass(c,1);choose(c,1,option(c,1,10));
        check(c.stories.choice(1,1)==1,"rejoin");

        current="physical withdrawal";
        c=prior(2,2,2);turn(c,2,2);choose(c,2,option(c,2,2));
        pass(c,12*PER_HOUR);choose(c,2,option(c,2,12));c=reload(c);
        int serial=c.mission.serial;
        c.command("withdraw",serial+1,c.mission.type);check(c.mission.active(),"wrong serial");
        c.mission.settle(c,FieldMission.WITHDRAW,0,false,null,0);
        check(!c.mission.active()&&c.stories.failed(2,2)&&c.stories.stage(2)==2,"lost ambush");
        check(c.stories.salute(c,2).isEmpty(),"success dialogue after failure");
    }
    private static void elsewhere(Campaign c,int k,int site){
        var sheet=c.stories.page(c,k);
        var ticket=option(c,k,12);
        check(c.here!=site&&sheet.place()==site&&sheet.guide().contains(c.sites.get(site).name),
            "lost battlefield");
        check(!ticket.available()&&!c.stories.ready(c,k),"fight outside site");
        int serial=c.mission.serial;
        c.command("story",k,ticket.packet());
        check(!c.mission.active()&&serial==c.mission.serial&&c.stories.busy(k),"remote attack");
    }
    private static void fieldOrders(){
        for(int[] spec:new int[][]{{2,2,2,18},{7,1,2,44},{7,2,2,46},
                                   {11,1,3,17},{16,3,3,29},{20,3,4,37},{23,1,3,43}}){
            int k=spec[0],act=spec[1],n=spec[2],site=spec[3];
            current="field location "+code(k,act,n);
            Campaign c=prior(k,act,n);turn(c,k,act);
            if(k>=8){
                // A conversation with the marching general is a valid introduction,
                // but the encounter must still take place at the stated objective.
                visit(c,0);
                var lord=Dominion.lord(c,k-8);
                lord.x=c.x;lord.y=c.y;
                check(Audience.close(c,lord),"army not met");
            }
            var offer=option(c,k,n);
            check(offer.hint().contains(c.sites.get(site).name),"site omitted before signing");
            choose(c,k,offer);
            if(k==2)pass(c,12*PER_HOUR);
            if(k>=8){
                var lord=Dominion.lord(c,k-8);
                lord.x=c.sites.get(5).x;lord.y=c.sites.get(5).y;
            }else {c.war.cede(c,site,0);visit(c,0);}
            c=reload(c);elsewhere(c,k,site);
            visit(c,site);
            var signed=option(c,k,12);
            check(signed.available(),"no battle on return");
            visit(c,5);c.command("story",k,signed.packet());
            check(!c.mission.active(),"stale battlefield ticket");
            visit(c,site);c=fight(c,k,site,true);
            check(c.stories.choice(k,act)==n&&!c.stories.failed(k,act),"signed fight lost");
        }
        current="exiled field order";
        Campaign c=prior(11,1,3);
        for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).faction==1)c.war.cede(c,i,0);
        visit(c,4);
        var lord=Dominion.lord(c,3);lord.x=c.x;lord.y=c.y;
        check(!option(c,11,3).available(),"exiled army supplied a gate");
        c.war.cede(c,17,1);visit(c,17);choose(c,11,option(c,11,3));
        int stamp=option(c,11,12).packet();
        c.war.cede(c,17,0);c=reload(c);c.command("story",11,stamp);
        check(!c.mission.active(),"new ruler ignored");
        choose(c,11,option(c,11,ChapterResults.CANCEL));
        check(c.stories.stage(11)==0&&!c.stories.busy(11),"stuck after army moved");
    }
    private static void convoys(){
        for(int k:new int[]{12,14}){
            int n=k==12?3:1,site=k==12?11:17,destination=k==12?2:15;
            current="ordered delivery "+k;
            Campaign c=prior(k,2,n);turn(c,k,2);
            choose(c,k,option(c,k,n));c=reload(c);
            int stale=option(c,k,10).packet();
            visit(c,destination);notYet(c,k,2);
            visit(c,site);visit(c,site);c=reload(c);
            int order=option(c,k,12).packet();
            visit(c,destination);elsewhere(c,k,site);
            c.command("story",k,order);
            check(!c.mission.active(),"battle moved to final stop");
            visit(c,site);
            if(k==12)c.compact.detain(c,k-8,0,2);
            c=fight(c,k,site,true);
            if(k==14){
                c.compact.absentUntil(c,k-8,Compact.EXILE,-1);
                c.career.realm=1;
                check(c.domain.hostile(1,3),"hostile court missing");
            }
            c=reload(c);notYet(c,k,2);
            check(c.stories.page(c,k).place()==destination&&!Compact.has(c.compact.copies,(k-8)/2),
                "battle triggered final reward");
            visit(c,site);notYet(c,k,2);
            visit(c,destination);c=reload(c);
            c.command("story",k,stale);c.command("story",k,order);
            check(c.stories.stage(k)==1&&!c.mission.active(),"accepted outdated receipt or attack");
            if(k==12){
                notYet(c,k,2);
                check(option(c,k,10).blocked().contains(revised("Stories","本人被俘，待赎还或获释后再访")),"missing reason for delay");
                pass(c,2*PER_DAY);
            }
            choose(c,k,option(c,k,10));c=reload(c);
            check(c.stories.stage(k)==2&&c.stories.choice(k,2)==n&&Compact.has(c.compact.copies,(k-8)/2),
                "delivery failed after change of court");
            for(int outcome:new int[]{FieldMission.WITHDRAW,FieldMission.FAILURE,FieldMission.INJURY,FieldMission.PARTIAL}){
                current="failed delivery "+k+" outcome "+outcome;
                c=prior(k,2,n);turn(c,k,2);choose(c,k,option(c,k,n));
                visit(c,site);choose(c,k,option(c,k,12));c=reload(c);
                c.mission.settle(c,outcome,0,false,new int[4],0);
                c=reload(c);visit(c,destination);
                check(!c.mission.active()&&c.stories.busy(k)&&c.stories.stage(k)==1&&
                    c.stories.page(c,k).options().length==2,"lost alternate routes");
                check(!Compact.has(c.compact.copies,(k-8)/2),"delivery granted after a defeat");
                check(c.mission.convalescent(c)==(outcome==FieldMission.INJURY),"recovery changed");
                visit(c,k==12?8:15);
                choose(c,k,option(c,k,2));c=reload(c);
                visit(c,k==12?19:1);visit(c,destination);choose(c,k,option(c,k,10));
                check(c.stories.choice(k,2)==2&&Compact.has(c.compact.copies,(k-8)/2),"no recovery route");
            }
        }
    }
    private static void evidence(){
        current="two independent generals";
        Campaign c=world();
        c=play(c,9,1,1,false);c=play(c,9,2,2,false);
        c=play(c,13,1,1,false);c=play(c,13,2,3,false);
        check(c.compact.proof(0)==1&&c.compact.proof(2)==1&&c.compact.weight(0)==2,"depositions");
        c.renown=39;check(!c.compact.canShow(c,0),"weak case");
        while(WarCouncil.week(c)<2)pass(c,PER_DAY);
        visit(c,9);c.fronts.week(c);
        var report=Council.page(c,100);
        check(report!=null&&report.options().length>0,"no W1 witness");
        c.command("council",100,report.options()[0].packet());
        check(c.compact.witnessed(0)&&c.compact.canShow(c,0),"witness not added");
        visit(c,21);c.command("council",401,Council.page(c,401).options()[0].packet());
        check(c.compact.publicCase(0)&&c.war.truce(0,2)==c.day()+28,"public trial");
        check(c.compact.copies==0,"manuscript confusion");
        c=world();c=play(c,8,1,1,false);c=play(c,8,2,2,false);
        turn(c,8,3);check(!option(c,8,1).available(),"missing evidence");
        c.compact.trace(0,1);c.compact.trace(2,2);
        choose(c,8,option(c,8,2));check(c.compact.outcome(0)==Compact.HELD&&!c.compact.canShow(c,0),"suppressed");
    }
    private static Campaign acceptField(int code){
        int k=code/100,act=code/10%10,n=code%10;
        Campaign c=prior(k,act,n);turn(c,k,act);
        choose(c,k,option(c,k,n));
        if(code==1223)visit(c,11);
        if(code==1421)visit(c,17);
        if(code==222)pass(c,12*PER_HOUR);
        check(c.stories.engagement(c,k)==code,"signed battlefield");
        return c;
    }
    private static Campaign startField(Campaign c,int code){
        int k=code/100;
        choose(c,k,option(c,k,12));
        check(c.mission.active()&&c.mission.chapter!=null&&c.mission.chapter.code==code,"wrong encounter");
        return reload(c);
    }
    private static Campaign settle(Campaign c,int result,int progress){
        int k=c.mission.action;
        String label=c.mission.chapter.title();
        c.mission.settle(c,result,progress,false,new int[4],0);
        check(!c.mission.active()&&c.stories.valid(c),"settlement "+label);
        int log=c.chronicle.pages.size(),money=c.gold,crew=c.count(),day=c.stories.stage(k);
        c.mission.settle(c,result,progress,false,new int[4],0);
        c.stories.operation(c,k,result);
        check(log==c.chronicle.pages.size()&&money==c.gold&&crew==c.count()&&day==c.stories.stage(k),
            "repeated server callback");
        return reload(c);
    }
    private static void nineTickets(){
        for(int code:new int[]{222,712,722,1113,1223,1421,1633,2034,2313}){
            int k=code/100,act=code/10%10;
            current="postpone "+code;
            Campaign c=acceptField(code);
            int money=c.gold,count=c.count(),armies=c.parties.size(),line=c.chronicle.pages.size();
            int[] stock=c.cargo.clone();
            c=startField(c,code);
            int ticket=c.mission.serial,type=c.mission.type;
            c.command("postpone",ticket+1,type);
            check(c.mission.active(),"invalid ticket cancelled confirmation");
            c.command("postpone",ticket,type);c=reload(c);
            check(!c.mission.active()&&c.stories.busy(k)&&c.parties.size()==armies&&money==c.gold&&
                c.count()==count&&Arrays.equals(c.cargo,stock)&&c.chronicle.pages.size()==line,
                "cancellation charged losses");
            c=startField(c,code);
            c.command("postpone",ticket,type);
            check(c.mission.active(),"stale cancellation");
            if(c.mission.chapter.mayCommand()){
                c.command("direct",c.mission.serial,type);
                check(!c.mission.active()&&c.stories.valid(c),"commanded settlement");
            }else{
                c.command("direct",c.mission.serial,type);
                check(c.mission.active(),"unsupported command");
                c.mission.settle(c,FieldMission.WITHDRAW,0,false,null,0);
            }
            reload(c);
            for(int outcome:new int[]{FieldMission.FAILURE,FieldMission.WITHDRAW,FieldMission.INJURY}){
                current="failed field "+code+" result "+outcome;
                c=startField(acceptField(code),code);
                var result=c.mission.chapter;
                result.alarm=true;result.fallen=1;result.losses[1]=1;
                c=settle(c,outcome,0);
                var page=c.stories.page(c,k);
                boolean retry=code==712||code==722||code==1223||code==1421||code==2313;
                check(c.stories.stage(k)==(retry?act-1:act)&&c.stories.busy(k)==retry,"wrong terminal state");
                check(c.stories.failed(k,act)!=retry&&!page.speech().isEmpty(),"missing setback");
                boolean pulled=outcome==FieldMission.WITHDRAW;
                if(code==712)check(page.speech().equals(pulled?
                    outcomeLine("先回去吧，马我牵着。明天再来，这条道它忘不了。"):
                    outcomeLine("别追了，它自己会跑回驿口。明天再来牵，它还认得你。")),"horse at retreat "+page.speech());
                if(code==722)check(page.speech().equals(pulled?
                    outcomeLine("今天先到这儿吧。后头还有话没说完，过三天再来，人还在这儿。"):
                    outcomeLine("今天别问了，先给他包上伤。他肯开这一回口，等养好了还会说的。")),"witness at retreat "+page.speech());
                if(code==1113)check(page.speech().contains(outcomeLine("门还是那扇门，价也还是那个价。带上你的人，回去养伤吧。"))&&
                    !page.history()[0].contains(outcomeLine("门闩你砸了，车也没过去。闩我能换，带上你的人，走吧。")),"unbroken gate "+page.speech());
                if(code==1421)check(page.speech().equals(outcomeLine("我要的是铁，不是听你讲怎么打输的！还差多少，自己去数！")),
                        "unsalvaged ore "+page.speech());
                if(code==222)check(!c.stories.heldSair()&&page.speech().contains(outcomeLine("人跑了，图在。他会去报信，说咱们知道这条道了。")),"lost map");
                if(code==1633)check(!c.fronts.ninth&&c.audience.bonds[8].trust==-10,"unopened store");
                if(code==2034)check(c.sites.get(36).faction==6&&c.audience.bonds[13].trust==18&&
                    !Compact.has(c.compact.copies,6)&&page.options().length==0,"failed seal");
                if(code==2313){
                    check(page.options().length==2,"forced passage offered twice");
                    choose(c,k,option(c,k,1));pass(c,48*PER_HOUR);choose(c,k,option(c,k,10));
                    check(c.stories.choice(k,act)==1&&c.stories.page(c,k).history()[0].contains(outcomeLine("林子外头有路，你们一开始就可以走那边。")),
                        "alternate road erased first attempt");
                }
            }
        }
    }
    private static void failedConvoy(){
        current="broken lock in a lost fight";
        for(boolean commanded:new boolean[]{false,true}){
            Campaign c=startField(acceptField(1113),1113);
            int side=c.mission.chapter.side(c),doubt=c.compact.suspicion[side];
            if(commanded){
                c.morale=0;
                // Use a roll beyond even the best chance of a successful assault.
                for(long seed=1;seed<200;seed++){
                    c.random=seed;
                    if(c.next(100)>95){c.random=seed;break;}
                }
                c.command("direct",c.mission.serial,c.mission.type);
                check(!c.mission.active(),"convoy still awaiting command");
                c=reload(c);
            }else{
                c.mission.chapter.breached=true;
                c=settle(c,FieldMission.WITHDRAW,1);
            }
            String line=c.stories.lastReply(11);
            check(c.stories.failed(11,1)&&line.contains(outcomeLine("门闩你砸了，车也没过去。闩我能换，带上你的人，走吧。"))&&
                c.stories.page(c,11).history()[0].contains(line)&&
                c.chronicle.pages.stream().anyMatch(e->e.detail.contains(line)),"gate reply "+commanded+" "+line);
            check(c.compact.suspicion[side]==Math.min(100,doubt+10),"doubt after breach");
        }
    }
    private static void delayedTestimony(){
        failedConvoy();
        current="witness interrupted twice";
        Campaign c=prior(7,2,2);turn(c,7,2);
        c.renown=9;
        check(option(c,7,2).blocked().equals(outcomeLine("需 R1 声望：牧户还信不过你")),"renown gate");
        c.renown=10;choose(c,7,option(c,7,2));
        for(int segment=2;segment<=3;segment++){
            c=startField(c,722);check(c.mission.chapter.progress==(segment==2?0:2),"lost testimony at launch");
            c=settle(c,FieldMission.FAILURE,segment);
            check(c.stories.testimony()==segment&&c.stories.page(c,7).guide().contains(outcomeLine("证词 ")+segment+"/4"),"saved words");
            pass(c,3*PER_DAY-1);check(!option(c,7,12).available(),"early hearing");
            pass(c,1);c=reload(c);check(c.stories.ready(c,7),"late hearing");
        }
        c=startField(c,722);check(c.mission.chapter.progress==3,"lost final fragment");
        c=settle(c,FieldMission.SUCCESS,4);
        check(c.stories.stage(7)==2&&c.stories.page(c,7).history()[1].contains(
                outcomeLine("追他的人躲在坡后头放的箭。我看见了，一直没敢跟人说。")),"testimony missing");
        current="horse returns to station";
        c=startField(acceptField(712),712);int before=c.gold;
        c=settle(c,FieldMission.WITHDRAW,0);pass(c,PER_DAY-1);
        check(c.gold==before&&!option(c,7,12).available(),"failed rear guard paid");
        pass(c,1);c=startField(c,712);c=settle(c,FieldMission.SUCCESS,1);
        check(c.gold==before+WarCouncil.S/10&&c.stories.stage(7)==1,"no reward on retry");
        current="captain unavailable after the ambush";
        c=acceptField(222);c.war.cede(c,16,0);
        var wolf=Dominion.lord(c,5);wolf.x=c.sites.get(12).x;wolf.y=c.sites.get(12).y;
        c=startField(c,222);c=settle(c,FieldMission.SUCCESS,1);
        check(c.stories.heldSair()&&c.stories.page(c,2).history()[1].contains(outcomeLine("取得鹿道图，赛尔暂由你看押，见乌尔夫后移交")),"captor missing");
        visit(c,12);c=reload(c);
        check(c.stories.page(c,2).history()[1].contains(outcomeLine("取得鹿道图，赛尔已移交乌尔夫")),"handover");
    }
    private static void provisions(){
        for(int action:new int[]{ChapterResults.RELEASE,ChapterResults.TAKE_CART}){
            current="fourth cart "+action;
            Campaign c=acceptField(1223);int bread=c.cargo[0];
            c.sites.get(11).stock[0]=12;
            int prosperity=c.sites.get(11).prosperity,reputation=c.compact.standing[0];
            c=startField(c,1223);c.mission.chapter.alarm=true;
            c=settle(c,FieldMission.SUCCESS,4);
            check(c.stories.stage(12)==1&&c.stories.page(c,12).options().length==2&&c.sites.get(11).stock[0]==9&&
                c.compact.standing[0]==reputation-10,"fourth cart decided by simulation");
            var fourth=c.stories.page(c,12);
            check(fourth.speech().equals(Stories.LAST_CART)&&fourth.reading().spoken().isEmpty()&&
                    c.stories.replySpeaker(12,fourth)==-1,"absent queen quoted at the mill");
            // Wording alone must not disqualify an actual line from the same person.
            var direct=new Stories.Page(fourth.title(),fourth.chapter(),fourth.speech(),fourth.guide(),
                    fourth.place(),fourth.options(),fourth.history());
            check(c.stories.replySpeaker(12,direct)==12,"speaker guessed from cart notice");
            check(!voiced(c,12),"fourth cart spoke");
            visit(c,2);check(c.stories.stage(12)==1,"unassigned cart delivered");
            c=reload(c);choose(c,12,option(c,12,action));c=reload(c);
            int keep=action==ChapterResults.TAKE_CART?1:0;
            check(c.cargo[0]==bread+keep&&c.sites.get(11).stock[0]==9-keep&&
                c.sites.get(11).prosperity==prosperity-5*keep,"cart terms applied twice");
            choose(c,12,option(c,12,10));check(c.stories.choice(12,2)==3,"receipt");
        }
        current="iron saved after retreat";
        Campaign c=startField(acceptField(1421),1421);
        int silver=c.gold;
        c=settle(c,FieldMission.FAILURE,1);
        check(c.stories.page(c,14).speech().contains(outcomeLine("我要的是铁，不是听你讲怎么打输的！还差多少，自己去数！")),"iron for half a delivery");
        visit(c,15);check(option(c,14,2).hint().contains("30 银"),"missing iron credit");
        choose(c,14,option(c,14,2));check(c.gold==silver-30,"full cost after half a load");
        visit(c,1);visit(c,15);c=reload(c);choose(c,14,option(c,14,10));
        check(c.stories.choice(14,2)==2&&c.gold==silver-30,"credited twice");
        current="iron follows displaced duke";
        c=startField(acceptField(1421),1421);int iron=c.cargo[5];
        c.mission.chapter.alarm=true;c.mission.chapter.extra=12;
        c=settle(c,FieldMission.SUCCESS,3);
        check(c.cargo[5]==iron+1,"third cart");
        c.war.cede(c,15,0);var duke=Dominion.lord(c,6);
        duke.x=c.sites.get(22).x;duke.y=c.sites.get(22).y;c=reload(c);
        check(c.stories.page(c,14).place()==22,"duke moved");
        visit(c,22);choose(c,14,option(c,14,10));check(c.cargo[5]==iron+1,"iron paid twice");
    }
    private static void warehouseReply(Campaign c,String sign){
        String line=c.stories.lastReply(16);
        var p=c.stories.page(c,16);
        check(line.contains(sign)&&p.speech().equals(line)&&p.history()[2].contains(line),"wrong warehouse answer "+line);
        check(c.stories.replySpeaker(16,p)==16,"warehouse speaker");
        check(c.stories.inPerson(c,16,p),"silent at the store");
    }
    private static void storesAndSeal(){
        for(int action:new int[]{ChapterResults.SHARE,ChapterResults.RESERVE,ChapterResults.LOAD}){
            current="ninth store "+action;
            Campaign c=startField(acceptField(1633),1633);
            int food=c.war.nations[4].food,esteem=c.compact.popularity(24),old=c.sites.get(29).prosperity;
            c.mission.chapter.extra=2;
            c=settle(c,FieldMission.SUCCESS,1);
            check(c.fronts.ninth&&c.war.nations[4].food==food&&c.compact.popularity(24)==Math.max(0,esteem-10),
                "undistributed food or extra blows");
            check(c.stories.page(c,16).speech().contains(outcomeLine("袋子数清楚。你搬走一袋，他们就少活几天，这账我算过。")),"warehouse before a decision");
            if(action==ChapterResults.RESERVE){
                choose(c,16,option(c,16,action));c=reload(c);
                check(c.stories.stage(16)==3&&c.war.nations[4].food==food&&
                    c.stories.status(c,16).equals(revised("Stories","封存")),"reserve");
                warehouseReply(c,outcomeLine("又锁上了？从前骂我的也是你。"));
                visit(c,17);check(!option(c,16,ChapterResults.LOAD).available(),"remote withdrawal");
                visit(c,29);action=ChapterResults.SHARE;
            }
            if(action==ChapterResults.SHARE){
                choose(c,16,option(c,16,action));c=reload(c);
                check(c.war.nations[4].food==food+30&&c.sites.get(29).prosperity==old+10,"distribution");
                warehouseReply(c,outcomeLine("都领到了？那就好。往后仓里空了，你可别来问我拿什么过冬。"));
            }else{
                c.cargo[0]+=c.capacity()-c.load();
                check(!option(c,16,action).available(),"overfilled stores");
                c.cargo[0]--;choose(c,16,option(c,16,action));c=reload(c);
                warehouseReply(c,outcomeLine("袋子数清楚。你搬走一袋，他们就少活几天，这账我算过。"));
                check(c.load()==c.capacity()&&c.stories.page(c,16).options().length==1&&
                    !option(c,16,action).available()&&c.sites.get(29).prosperity==old-10,"partial withdrawal");
                while(c.stories.page(c,16).options().length>0){
                    c.cargo[0]=0;choose(c,16,option(c,16,action));c=reload(c);
                    check(c.cargo[0]>0&&c.load()<=c.capacity(),"late withdrawal");
                }
                check(c.war.nations[4].food==food&&c.sites.get(29).prosperity==old-10,"duplicate penalty");
            }
            check(c.stories.stage(16)==3&&c.stories.page(c,16).options().length==0,"closed stores");
        }
        for(int owner:new int[]{6,0}){
            current="seal at amber gate "+owner;
            Campaign c=acceptField(2034);
            if(owner!=6)c.war.cede(c,36,owner);
            c=startField(c,2034);
            var gate=c.sites.get(36);int wall=gate.wall;int[] stock=gate.stock.clone(),guard=gate.watch.clone();
            var battle=c.mission.chapter;
            battle.fallen=battle.losses[1]=3;
            c=settle(c,FieldMission.SUCCESS,1);gate=c.sites.get(36);
            check(c.compact.estates.valid(c)&&Arrays.equals(gate.watch,guard)&&wall==gate.wall&&
                Arrays.equals(stock,gate.stock)&&Compact.has(c.compact.copies,6),"seal corrupted local accounts");
            var verdict=c.stories.page(c,20);
            check(c.stories.replySpeaker(20,verdict)==(owner==6?20:21)&&voiced(c,20),
                    "wrong actor at the court after the duel");
            visit(c,0);
            check(!voiced(c,20)&&c.stories.page(c,20).speech().equals(verdict.speech()),"the duel travelled with its reader");
            if(owner==6)check(gate.faction==Dominion.AMBER&&Dominion.lord(c,12).count==battle.foes-3&&
                Dominion.lord(c,12).faction==Dominion.AMBER,"guard survivors");
            else check(gate.faction==owner&&c.compact.absent(c,12)&&c.stories.lastReply(20).contains(outcomeLine("印回来了。可替我守印的那个人，走了。")),
                "lost gate or exile");
        }
        current="oak civilian death cap";
        Campaign c=startField(acceptField(2313),2313);
        int people=c.compact.popularity(43),wealth=c.sites.get(43).prosperity;
        c.mission.chapter.alarm=true;c.mission.chapter.fallen=c.mission.chapter.losses[1]=8;c.mission.chapter.dead=7;
        c=settle(c,FieldMission.SUCCESS,3);
        check(c.compact.popularity(43)==Math.max(0,people-45)&&c.sites.get(43).prosperity==Math.max(0,wealth-8)&&
            c.audience.bonds[15].trust==16,"death cap");

        current="concealed ore when saddle bags are full";
        c=startField(acceptField(1421),1421);c.cargo[0]+=c.capacity()-c.load();
        int iron=c.cargo[5];
        c=settle(c,FieldMission.SUCCESS,3);visit(c,15);
        check(!option(c,14,10).available()&&c.cargo[5]==iron,"overloaded iron cart");
        c.cargo[0]--;choose(c,14,option(c,14,10));
        check(c.cargo[5]==iron+1&&c.load()==c.capacity(),"lost saved iron");

        for(int carts:new int[]{1,2,3}){
            current="tolls and gate "+carts;
            c=acceptField(1113);c.troops[0]=24;c=startField(c,1113);
            int before=c.gold,suspicion=c.compact.suspicion[1];
            check(c.mission.chapter.peaceful(c),"parley missing");
            if(carts==3)c.command("direct",c.mission.serial,c.mission.type);
            else {c.mission.chapter.breached=true;c=settle(c,FieldMission.SUCCESS,carts);}
            c=reload(c);
            check(c.gold==before+(carts<2?0:carts*8)&&c.compact.suspicion[1]==suspicion+10&&
                c.stories.failed(11,1)==(carts<2),"toll paid twice or failed open");
        }
        for(int code:new int[]{1113,1223,1421,1633,2034,2313}){
            current="invalidated signed order "+code;
            int k=code/100,n=code%10,act=code/10%10;
            c=prior(k,act,n);turn(c,k,act);c.renown=9;
            int gold=c.gold;
            choose(c,k,option(c,k,n));
            check(c.gold==gold-WarCouncil.S/2,"unpaid introduction");
            if(code==1223)visit(c,11);
            if(code==1421)visit(c,17);
            int packet=option(c,k,12).packet();
            int site=c.stories.page(c,k).place();
            c.war.cede(c,site,c.sites.get(site).faction==0?1:0);
            c=reload(c);c.command("story",k,packet);
            check(!c.mission.active(),"stale field launched");
            choose(c,k,option(c,k,ChapterResults.CANCEL));c=reload(c);
            check(!c.stories.busy(k)&&c.stories.stage(k)==act-1&&c.gold==gold,"introduction refund");
        }
    }
    private static void changingWorld(){
        current="lost refuge";
        Campaign c=prior(19,3,3);turn(c,19,3);choose(c,19,option(c,19,3));
        c.war.cede(c,4,2);notYet(c,19,3);
        check(c.stories.page(c,19).place()==-1,"promised lost refuge");
        c=reload(c);c.war.cede(c,17,Dominion.CROWN);
        check(c.stories.page(c,19).place()==17,"new refuge");
        visit(c,17);check(c.stories.ready(c,19),"refuge not reached");
        c.war.cede(c,17,1);notYet(c,19,3);
        c.war.cede(c,4,Dominion.CROWN);visit(c,4);choose(c,19,option(c,19,10));
        check(c.stories.stage(19)==3&&Compact.has(c.compact.copies,5),"shelter not recorded");

        current="trial after concurrent confession";
        c=prior(12,3,1);c=play(c,13,1,1,false);
        turn(c,12,3);choose(c,12,option(c,12,1));visit(c,18);
        // Meet the general on the road. Visiting his normal seat (16) would
        // already take the accused to the trial, hiding the shortened route.
        var army=Dominion.lord(c,5);army.x=c.x;army.y=c.y;
        pass(c,6*PER_HOUR);
        check(!option(c,13,2).available(),"remote pickup");
        choose(c,13,option(c,13,3));visit(c,8);
        choose(c,13,option(c,13,10));check(c.stories.choice(13,2)==3,"confession");
        c=reload(c);notYet(c,12,3);
        check(c.stories.page(c,12).place()==16,"trial destination changed");
        visit(c,16);choose(c,12,option(c,12,10));
        check(c.stories.stage(12)==3,"trial never heard");

        current="broken watch";
        c=prior(6,1,1);turn(c,6,1);choose(c,6,option(c,6,1));
        pass(c,1);visit(c,41);pass(c,98);visit(c,40);pass(c,1);
        pass(c,PER_DAY);notYet(c,6,1);
        c=reload(c);pass(c,PER_DAY-1);notYet(c,6,1);pass(c,1);
        choose(c,6,option(c,6,10));check(c.stories.stage(6)==1,"watch interrupted forever");

        current="forest trials";
        for(int mask=0;mask<8;mask++){
            c=world();c.audience.bonds[5].trust=7;
            turn(c,13,1);choose(c,13,option(c,13,1));
            visit(c,5);check(!option(c,13,ChapterDocket.ENTER).available(),"wrong forest");
            visit(c,18);choose(c,13,option(c,13,ChapterDocket.ENTER));c=reload(c);
            c.mission.chapter.flags=mask;
            c=settle(c,mask==7?FieldMission.SUCCESS:FieldMission.FAILURE,Integer.bitCount(mask));
            check(c.audience.bonds[5].trust==(mask==7?9:8)&&c.stories.tasks.forest()==(mask==7),"trial stages");
            check(c.stories.lastReply(13).equals(mask==7?
                    story("G2 乌尔夫/1/1/结果","脚步还是重，人倒靠得住。往后进林子报我的名字，没人拦你。"):
                    taskLine("人救回来了，就不算白跑一趟。那些鹿可没我好说话，改天再来练。")),"trial reply");
        }
    }
    private static boolean voiced(Campaign c,int k){
        return c.stories.inPerson(c,k,c.stories.page(c,k));
    }
    private static void presence(){
        current="chapter readers";
        Campaign c=play(prior(9,1,1),9,1,1,true);
        String reply=c.stories.lastReply(9);
        check(voiced(c,9),"no reply at the local court");
        visit(c,37);c=reload(c);
        var lord=Dominion.lord(c,1);
        check(Negotiation.channel(c,lord)==Negotiation.LETTER&&!voiced(c,9)&&c.stories.page(c,9).speech().equals(reply),
                "the messenger played a distant general");
        lord.x=c.x;lord.y=c.y;
        check(Audience.present(c,1)&&voiced(c,9),"real column failed to speak");
        c.compact.detain(c,1,0,2);
        check(!voiced(c,9),"captive general spoke");
        c=play(prior(9,1,1),9,1,1,true);
        check(c.stories.militaryOrder(c,1,1,true)&&!c.stories.page(c,9).speech().isEmpty()&&!voiced(c,9),
                "a written order was spoken");
        c=reload(c);
        check(c.stories.page(c,9).reading().spoken().isEmpty()&&c.stories.salute(c,9).isEmpty(),
                "written command read aloud after loading");
        turn(c,9,3);
        check(voiced(c,9)&&c.stories.replySpeaker(9,c.stories.page(c,9))==9,
                "a previous military order silenced the next chapter");
        c=prior(2,3,1);
        recruit(c,0,false);
        encounter(c,true,true,true);
        if(c.tales.pending(0))talk(c,0,Tales.AID);
        c.tales.links[0].trust=20;
        c=play(c,0,1,1,true);
        check(c.stories.luAtRelay(),"absent witness");
        c=reload(play(c,2,3,1,true));
        var scout=c.stories.page(c,2);
        String own=ALL[2].chapters()[2].answers()[0].reply();
        check(!scout.reading().after().isEmpty()&&scout.reading().before().isEmpty()&&
                scout.speech().equals(own+scout.reading().after())&&scout.history()[2].contains(scout.speech())&&
                own.equals(scout.reading().spoken())&&own.equals(c.stories.salute(c,2)),
                "scout replayed another witness's words");
        legacyReading(c,2,3,1);
        c=reload(play(prior(2,3,1),2,3,1,true));
        check(c.stories.page(c,2).reading().after().isEmpty()&&c.stories.lastReply(2).equals(own),
                "extra witness without a meeting");
        c=play(prior(5,1,1),5,1,1,true);
        visit(c,37);
        check(c.tales.with(5)&&voiced(c,5),"travelling interpreter fell silent");
        c.stories.warn(c,5);c.stories.warn(c,5);visit(c,0);c=reload(c);
        check(c.stories.estranged(5)&&!c.tales.present(c,5)&&!voiced(c,5)&&
                !c.stories.page(c,5).speech().isEmpty(),"amended history after permanent departure");
        for(int code:new int[]{441,544}){
            int k=code/100,n=code%10;
            c=play(prior(k,4,n),k,4,n,true);
            int post=c.tales.where(k);
            var original=c.stories.page(c,k);
            if(code==544){
                check(c.here==21&&post==32&&!voiced(c,k),"teacher did not move to the new post");
                visit(c,post);
            }
            check(c.stories.retained(k)&&voiced(c,k),"no answer at the post "+code);
            visit(c,37);c.time+=28*PER_DAY;c=reload(c);
            var page=c.stories.page(c,k);
            check(!voiced(c,k)&&!c.tales.present(c,k)&&original.speech().equals(page.speech())&&
                    Arrays.equals(original.history(),page.history()),"the posting became a live remote conversation "+code);
            visit(c,post);check(voiced(c,k),"silenced a real reunion "+code);
        }
        c=play(prior(3,4,2),3,4,2,true);
        check(c.tales.present(c,3)&&!voiced(c,3),"the smith broke silence in the story view");
    }
    public static void main(String[] args)throws Exception{
        gson();script();cast();fromTheVillage();costs();interrupted();fieldOrders();convoys();evidence();changingWorld();
        nineTickets();delayedTestimony();provisions();storesAndSeal();presence();
        System.out.println("Person story checks passed "+tests+" · chapters "+scenes+" answers "+answers+
            " journeys "+journeys+" fights "+battles+" payments "+payments+" saves "+reloads+
            " slots="+SLOTS.size()+" revised="+EDITION.entries("StoryText").size()+captionReport());
    }
}
