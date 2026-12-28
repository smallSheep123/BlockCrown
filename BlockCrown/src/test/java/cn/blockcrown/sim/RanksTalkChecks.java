package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.MusterRoll.*;
import static cn.blockcrown.sim.ServiceSteps.*;

/** Actual offer -> stale replay -> reload. Fixtures change the surroundings,
 * but every player decision uses the server-issued packet. */
public final class RanksTalkChecks {
    private RanksTalkChecks(){}
    private static final SignedEdition SIGNED=SignedEdition.read("RanksTalk","MusterRoll","ColoursText","Career");
    private static String call(String prior){return SIGNED.text("MusterRoll",prior);}
    private static String ranks(String prior){return SIGNED.text("RanksTalk",prior);}
    private static String spoken(String name,String words){return name+"：“"+words+"”";}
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

    private static boolean has(Campaign c,int id,int action){
        var page=Council.page(c,id);
        return page!=null&&Arrays.stream(page.options()).anyMatch(o->(o.packet()&31)==action);
    }
    private static String text(Campaign c,int id){
        var page=Council.page(c,id);
        if(page==null)return "";
        return page.title()+"\n"+String.join("\n",page.lines());
    }
    private static String mail(Campaign c,String match){
        for(var e:Council.entries(c,5))if(e.title().contains(match))return text(c,e.id());
        return "";
    }
    private static Campaign home(){
        var c=Campaign.create(143748);pick(c,INTRO,2);return c;
    }
    private static void status(Campaign c,int i,int state){
        var group=c.roll.cohort;
        c.roster.named(c,i,state);
        c.troops[group.role[i]]--;
        group.status[i]=state;
        if(state==Cohort.CAPTURED)group.until[i]=c.day()+28;
        if(state==Cohort.DEAD)group.fallen[i]=1;
    }
    // The original 付银赎回 / 以俘换回 rows share two cells marked 同上.
    // The signed revision can split them. Resolve by the actual branch and speaker.
    private static String[][] serviceRows(){
        String[] events={"头一次返乡","召回后再次返乡","召回","付银赎回","以俘换回"};
        String[] relics={"木勺","断矛","半封家书"};
        String[][] before=new String[7][3],after=new String[7][3];
        for(String line:SIGNED.chapter("军旅成长与人生")){
            if(!line.startsWith("| "))continue;
            var cells=line.split("\\|",-1);
            String key=cells[1].strip();
            int row=Arrays.asList(events).indexOf(key);
            if(row>=0){
                test(cells.length==6,"movement columns "+key);
                for(int i=0;i<3;i++){
                    String word=cells[i+2].strip();
                    if(word.equals("同上")){
                        test(row==4&&i<2,"unexpected repeated line "+key);
                        before[row][i]=before[3][i];
                    }else before[row][i]=unquote(word);
                }
            }else if(cells.length==4){
                int person=Arrays.asList(Cohort.NAME).indexOf(key);
                int relic=Arrays.asList(relics).indexOf(key);
                if(person>=0&&cells[2].strip().startsWith(Cohort.NAME[(person+1)%3]+"：“"))
                    before[5][person]=unquote(cells[2].strip().split("：",2)[1]);
                if(relic>=0)before[6][relic]=unquote(cells[2].strip());
            }
        }
        for(int event=0;event<7;event++)for(int i=0;i<3;i++){
            String prior=before[event][i];
            test(prior!=null,"missing service row "+event+"/"+i);
            String who=event==6?"村人":Cohort.NAME[event==5?(i+1)%3:i];
            after[event][i]=spoken(who,SIGNED.slot(16358+3*event+i,"RanksTalk","string",prior));
        }
        return after;
    }
    private static String unquote(String word){
        test(word.length()>2&&word.startsWith("“")&&word.endsWith("”"),"invalid table entry "+word);
        return word.substring(1,word.length()-1);
    }
    private static void comrades(){
        String[][] lines=serviceRows();
        var words=new java.util.HashSet<String>();
        var expected=new java.util.HashSet<String>();
        for(int row:new int[]{0,1,2,3,4,6})expected.addAll(Arrays.asList(lines[row]));
        for(int i=0;i<3;i++){
            int id=350+i;
            var c=home();
            int n=c.count();
            for(int event:new int[]{0,2,1}){
                int a=event==2?4:1;
                var before=reload(c);
                test(MusterRoll.answer(c,before,id,a)==null,"letter created by loading");
                int ticket=choice(c,id,a).packet();
                pick(c,id,a);c=reload(c);
                var answer=MusterRoll.answer(before,c,id,a);
                test(answer!=null&&answer.lines().length==1&&answer.lines()[0].equals(lines[event][i]),"signer "+i);
                test(c.chronicle.pages.get(0).answerRole==Chronicle.WITNESS&&
                    words.add(answer.lines()[0])&&answer.lines()[0].equals(c.chronicle.pages.get(0).answer),"recycled leave "+i);
                var line=c.chronicle.pages.get(0);
                String spoken=line.answer;line.answer=spoken.substring(spoken.indexOf('“')+1,spoken.length()-1);
                var plain=MusterRoll.answer(before,c,id,a);
                test(plain!=null&&plain.lines()[0].equals(line.answer),"typography changed comrade routing");
                line.answer=spoken;line.answerRole=Chronicle.CHOICE;
                test(MusterRoll.answer(before,c,id,a)==null,"choice used as farewell");
                line.answerRole=Chronicle.WITNESS;
                test(c.count()==(a==1?n-1:n)&&c.roster.valid(c),"invalid service change "+i);
                stale(c,id,ticket);
            }
            test(!has(c,id,4),"recalled twice");
            for(int a:new int[]{2,3}){
                c=home();status(c,i,Cohort.CAPTURED);
                c.company.capture(c,4);var before=reload(c);
                pick(c,id,a);c=reload(c);
                var answer=MusterRoll.answer(before,c,id,a);
                test(c.chronicle.pages.get(0).answerRole==Chronicle.WITNESS&&answer!=null&&answer.lines()[0].equals(c.chronicle.pages.get(0).answer)&&
                    answer.lines()[0].startsWith(Cohort.NAME[i]+"：“"),"release statement "+i);
                test(MusterRoll.answer(before,c,id,5-a)==null,"ransom and prisoner swap shared a receipt "+i);
                test(c.gold==(a==3?140:200)&&c.company.prisoners==(a==2?0:1)&&c.count()==3,"release cost "+i);
                test(c.roster.valid(c),"release roster");
                test(answer.lines()[0].equals(lines[a==2?4:3][i]),"barter vs cash "+i);
                words.add(answer.lines()[0]);
            }
            c=home();status(c,i,Cohort.DEAD);
            test(text(c,id).contains(Cohort.NAME[(i+2)%3]+"：“"),"first witness");
            status(c,(i+2)%3,Cohort.HOME);
            String silence=Cohort.NAME[i]+ranks("的名字念过了，没有人应。等了一会儿，才接着往下念。");
            test(text(c,id).contains(lines[5][i])&&!text(c,id).contains(silence),"second witness");
            status(c,(i+1)%3,Cohort.HOME);
            test(text(c,id).contains(silence)&&RanksTalk.camp(c,"a","b","c").isEmpty(),"nobody for a witness");
            pick(c,id,5);c=reload(c);
            String line=lines[6][i];
            test(line.equals(RanksTalk.family(i)),"family response "+i);
            test(c.chronicle.pages.get(0).answerRole==Chronicle.WITNESS&&
                text(c,id).contains(line)&&c.chronicle.pages.get(0).answer.equals(line)&&words.add(line),"wrong keepsake");
            int entries=c.chronicle.pages.size();c.roll.cohort.arrived(c);
            test(c.chronicle.pages.size()==entries&&c.renown==1,"duplicate keepsake");
        }
        int distinct=16;
        for(int i=0;i<2;i++)if(!lines[3][i].equals(lines[4][i]))distinct++;
        test(words.equals(expected)&&words.size()==distinct,"different lines "+words.size()+" of "+distinct);
        var c=home();test(c.roll.cohort.voice==0,"starts with cook");
        for(int i=0;i<6;i++){
            test(RanksTalk.camp(c,"锅","枪","信").startsWith(Cohort.NAME[i%3]+"：“"),"speaker "+i);c=reload(c);
        }
        c.roll.cohort.voice=3;test(!c.roll.valid(c),"invalid speaker accepted");
    }
    private static void position(Campaign c,int speaker,boolean here){
        var p=lord(c,speaker);p.x=c.x+(here?0:6);p.y=c.y;
    }
    private static void banner(){
        for(int side=0;side<8;side++)for(int branch=0;branch<5;branch++){
            var c=start(side,false);
            int king=Council.KING[side],other=Council.GENERAL[side],who=branch==3?other:king;
            c.career.rank=3;
            if(branch==3)c.compact.ruler(c,side,other);
            position(c,who,true);pick(c,SERVICE,3);
            int seal=choice(c,BANNER,1).packet();
            if(branch==1||branch==2){
                position(c,who,false);
                if(branch==2)c.compact.detain(c,who,side^2,8);
                stale(c,BANNER,seal);
                test(!has(c,BANNER,1)&&has(c,BANNER,5),"letter not offered");
                test(choice(c,BANNER,5).hint().contains("交情")== (branch==1),"absent trust");
            }else{
                if(branch==4){
                    position(c,who,false);
                    for(var s:c.sites)if(s.faction==side)s.faction=side^2;
                    c.war.nations[side].exile=c.day()+70;
                }
                test(has(c,BANNER,1)&&!has(c,BANNER,5),"no direct farewell "+side+"/"+branch);
            }
            int old=c.audience.bonds[who].trust,word=c.honour.value(c,Honour.WORD);
            boolean letter=branch==1||branch==2;
            c=reload(c);pick(c,BANNER,letter?5:1);c=reload(c);
            String expected=letter?call("传令兵：“信我送到。上头要是问您去哪儿了，我就说我光管送信。”"):LORDS[who]+"：“";
            test(text(c,BANNER).contains(expected)&&c.career.rebel()&&!c.domain.hostile(side,CROWN),"farewell "+text(c,BANNER));
            if(branch==4)test(text(c,BANNER).contains(spoken(LORDS[who],ranks("连你也要走。……走吧。旗别跟我的插在一块儿。"))),"exile farewell");
            if(branch==3)test(text(c,BANNER).contains(spoken(LORDS[who],ranks("走吧。下次见面，我先看你打的什么旗，再看认不认得你。"))),"usurper voice");
            test(c.audience.bonds[who].trust==old-(branch==2?0:2),"trust debit");
            test(c.honour.value(c,Honour.WORD)==word+(letter?1:2),"honour debit");
            test(c.roll.tactic(c).equals(call("义军合战"))&&text(c,SERVICE).contains(call("自行起兵须 10 点声望、5 名部下，打下的聚落归你治理"))&&
                c.roll.opening(c).equals(call("旗是你扯起来的，大伙儿都看着你往哪儿走。")),"wrong rebel rank");
        }
    }

    private static void court(){
        var grants=new java.util.HashSet<String>();
        for(int side=0;side<8;side++)for(int route=0;route<3;route++){
            var c=start(side,false);
            int hero=route==0?Council.KING[side]:Council.GENERAL[side];
            if(route!=0)c.compact.ruler(c,side,hero);
            position(c,hero,true);
            c.career.rank=5;c.renown=70;c.gold=2000;
            c.command("grant",0,0);
            var sheet=Council.page(c,GRANT);
            String line=sheet.lines()[0];int place=c.roll.petition(c).place();
            test(sheet.speaker()==hero+8&&line.startsWith(LORDS[hero]+"：“")&&line.contains(Folio.site(c,place)),"grant "+side+" "+line);
            if(route==0)test(grants.add(line.replace(Folio.site(c,place),"村")),"same two monarchs");
            int ticket=choice(c,GRANT,1).packet();
            position(c,hero,false);stale(c,GRANT,ticket);
            test(text(c,GRANT).contains(SIGNED.text("ColoursText","传令官：“地契给您送来了。上头还有句话，那儿的麻烦也归您，别三天两头写信回去。”"))&&Council.page(c,GRANT).speaker()<0,"no substitute");
            int act=route==1?2:1;
            pick(c,GRANT,act);
            test(c.career.rank==6&&c.career.grant==place,"no land");
            var d=c.compact.decrees;
            c.time+=27*PER_DAY;d.day(c);
            test(act==2?d.exempt(c,place):d.taxFree(c,place),"early expiry");
            if(route==2)c.sites.get(place).lord=hero;
            c=reload(c);c.time+=PER_DAY;d=c.compact.decrees;d.day(c);
            String head=act==1?"免税期满":"免役期满";
            test(!d.exempt(c,place)&&!d.taxFree(c,place)&&mail(c,head).contains("村老：“")== (route!=2),"expiry "+route+" "+mail(c,head));
            int n=c.chronicle.pages.size();c=reload(c);c.compact.decrees.day(c);c.time+=PER_DAY;c.compact.decrees.day(c);
            test(c.chronicle.pages.size()==n,"repeat notice");
        }
        for(int side=0;side<8;side++){
            var c=start(side,false);
            int king=Council.GENERAL[side];c.compact.ruler(c,side,king);c.career.rank=5;
            c.command("release",0,0);c=reload(c);
            test(c.career.realm==FREE&&c.chronicle.pages.get(0).answer.startsWith(spoken(LORDS[king],SIGNED.text("ColoursText","印留下，人请便。路上当心。"))),"wrong successor "+side);
            c=start(side,false);c.career.rank=5;c.war.nations[side].ruler=-1;
            c.command("release",0,0);
            test(c.chronicle.pages.get(0).answer.startsWith(side==5?"行会代理":"临时执政"),"empty throne "+side);
        }
    }
    private static Campaign lost(Campaign c){
        c.career.rank=7;c.career.realm=CROWN;c.sites.get(0).faction=CROWN;c.sites.get(0).lord=HOLDER;
        c.compact.decrees.legacy(c);
        c.sites.get(0).faction=0;c.sites.get(0).lord=0;
        c.compact.decrees.day(c);
        int exile=c.war.nations[CROWN].exile;
        test(exile==c.day()+112,"lost crown start");
        c.time+=112*PER_DAY;c.compact.decrees.day(c);
        test(c.career.rank==5&&c.career.realm==FREE,"lost crown expiry");
        return reload(c);
    }
    private static void crown(){
        for(int path=0;path<2;path++){
            Campaign band=home();
            if(path==1){
                band.career.yearOfSeal=band.day();band=lost(band);
                test(band.career.yearOfSeal<0,"old commission survived abdication");
            }
            band.domain.capture(band,1);
            band=reload(band);
            test(band.career.rank==6&&band.career.realm==CROWN&&band.roll.tactic(band).equals(call("义军合战")),
                "free company cannot inherit a vassal order "+path);
        }
        Campaign c=lost(home());
        c.command("oath",0,0);
        test(has(c,OATH,1)&&!has(c,OATH,2)&&has(c,OATH,3)&&text(c,OATH).contains("旧王投军")&&
            text(c,OATH).contains(call("募兵官：“这册子上从来没写过国王。写哪一栏，我还得去问。”"))&&
            !text(c,OATH).contains(call("募兵官：“各村送来的册子我都翻了，没有你。”")),"initial royal oath "+text(c,OATH));
        int previous=choice(c,OATH,1).packet();
        pick(c,OATH,3);stale(c,OATH,previous);
        test(c.career.realm==FREE,"refusal");c.command("oath",0,0);
        pick(c,OATH,1);c=reload(c);
        test(!c.roll.falseName()&&c.career.rank==5&&c.career.realm==0&&text(c,OATH).contains(call("\n募兵官：“吴大槐那一灶归您管。他探路去了，开饭才回来。”"))&&
            text(c,OATH).contains(call("募兵官：“那我照写了。军阶还按将军算。……您坐吧，您站着我心里发毛。”"))&&c.renown==1,"royal recruit");
        String rejoin=SIGNED.text("Career","募兵官：“您……还来这儿报名？行，行。旧的那行我找着了。将军，是吧？”");
        c=lost(start(0,false));c.command("oath",0,0);
        test(c.career.rank==5&&c.career.realm==0&&c.chronicle.pages.get(0).answer.contains(rejoin),"royal reenlistment");
        c=lost(start(0,false));place(c,Council.CAPITAL[2]);
        c.command("oath",0,0);test(pending(c,OATH)&&text(c,OATH).contains("换号衣"),"rival before title");
        pick(c,OATH,6);c=reload(c);
        test(c.career.realm==2&&c.career.rank==5&&c.chronicle.pages.get(0).answer.contains(rejoin),"royal reversal");
    }
    private static Campaign earned(int rank,boolean keepRation){
        var c=start(0,false);
        for(int i=1;i<=Career.BATTLES[rank];i++){
            nextDay(c);battle(c,0,true,i%3==0);
            if(i==1)pick(c,ROLL,keepRation?1:2);
            if(i==3)pick(c,REAR,3);
            if(i==6){pick(c,SHARE,1);if(keepRation)pick(c,ACCOUNT,2);}
            if(i==10)c.renown=50;
            if(i==11&&rank>4)pick(c,ORDERS,1);
        }
        return c;
    }
    private static void resume(){
        for(int grade=2;grade<=5;grade++){
            var c=earned(grade,false);
            if(grade==4)pick(c,ORDERS,1);
            if(grade==5)pick(c,CHEERS,1);
            test(c.career.rank==grade,"earned "+grade);
            c.gear.grant(0,2);c.gear.worn[0]=2;
            c.command("release",0,0);nextDay(c);c=reload(c);
            int gold=c.gold,merit=c.career.merit;
            c.command("oath",0,0);
            String answer=c.chronicle.pages.get(0).answer;
            test(c.career.rank==grade&&c.career.merit==merit&&c.gold==gold&&c.gear.worn[0]==2&&
                answer.endsWith(RanksTalk.restore(grade))&&c.chronicle.pages.get(0).detail.contains(ranks("，不重发赏银与军装")),"rank restoration "+grade+" "+answer);
            int count=c.chronicle.pages.size();c=reload(c);c.roll.camp(c);
            test(count==c.chronicle.pages.size(),"reissued kit");
        }
    }

    private static void messages(){
        var distinct=new java.util.HashSet<String>();
        for(int i=0;i<8;i++){
            int rival=i<4?i^2:i^1;
            var c=start(i,false);
            var n=c.war.nations[i];
            n.food=70;n.wear=15;n.lostSites=0;
            for(int r=0;r<3;r++){
                c.time+=14*PER_DAY;
                n.policy=new int[]{WarCouncil.PEACE,WarCouncil.HOLD,WarCouncil.REST}[r];
                WarVoices.change(c,i,rival,Council.CAPITAL[i],WarCouncil.TAKE);
                var title=c.country(i)+new String[]{"想停战","收兵","休整"}[r];
                var line=mail(c,title);
                test(line.contains(Cohort.NAME[r]+"：“")&&!line.contains("{"),"response "+i+" / "+line);
                test(distinct.add(line.substring(line.indexOf("\n")+1).split("：“")[0]),"duplicate wire "+line);
                c=reload(c);n=c.war.nations[i];
                int turn=c.roll.cohort.voice;
                WarVoices.change(c,i,rival,Council.CAPITAL[i],WarCouncil.TAKE);
                test(turn==c.roll.cohort.voice,"silent report advanced speaker");
            }
            test(c.war.peace(c,rival,i,21)&&mail(c,"议和").contains(spoken(Cohort.NAME[0],ranks("真停了？那剩的盐够吃好一阵。今天的汤我多放点。"))),"armistice "+i+" "+mail(c,"议和"));
            int turn=c.roll.cohort.voice;
            c.war.peace(c,rival,i,60);test(turn==c.roll.cohort.voice,"duplicate reaction");
        }
        for(int type=0;type<4;type++){
            var c=start(0,false);c.career.rank=type<2?2:5;
            var n=c.war.nations[0];n.discord=90;n.wear=5;n.authority=type%2==0?10:70;
            c.time+=14*PER_DAY;
            c.compact.estates.week(c);c.time+=7*PER_DAY;c.compact.estates.week(c);
            c=reload(c);
            test(c.compact.estates.acted(0),"crisis did not finish");
            String letter=mail(c,"营中");
            if(type>=2)test(letter.isEmpty(),"telling the general");
            else{
                String[] lines=type==0?
                    new String[]{"上头换人了。咱们的饭不换吧？……我就问问饭。","新来的认得我吗？……上一个也不认得。那没事了。","往后告示上得换个名字。旧的还剩一沓，先拿来垫桌脚。"}:
                    new String[]{"{将}往后吃谁家的饭？我多煮一份，托人捎过去行不行？","凭什么把{将}撤了？……我小点声。凭什么呀。","册子上{将}那一行叫我划掉。我说墨还没干，明天再划。"};
                int matches=0;
                for(int i=0;i<3;i++)if(letter.contains(spoken(Cohort.NAME[i],ranks(lines[i]).replace("{将}",LORDS[1]))))matches++;
                test(matches==1&&!letter.contains("{将}"),"wrong crisis "+letter);
            }
        }
    }
    private static void orders(){
        var basis=earned(4,false);
        for(int act=1;act<=3;act++)for(boolean attack:new boolean[]{false,true}){
            var c=reload(basis);c.compact.ruler(c,0,1);
            var n=c.war.nations[0];n.target=-1;n.policy=WarCouncil.HOLD;
            String deputy=ranks("副将"),assault=call("，天亮前给我攻下来。");
            test(text(c,ORDERS).contains(spoken(LORDS[1],call("今晚就把哨撤到路口去，别等天亮。")))&&
                text(c,ORDERS).contains(spoken(deputy,call("人刚躺下。睡够了再搬，路口又不会跑。")))&&
                !text(c,ORDERS).contains(assault),"guard "+text(c,ORDERS));
            int old=choice(c,ORDERS,act).packet();
            if(attack){
                n.policy=WarCouncil.TAKE;n.target=9;
                stale(c,ORDERS,old);
                test(text(c,ORDERS).contains(spoken(LORDS[1],Folio.site(c,9)+assault))&&
                    text(c,ORDERS).contains(spoken(deputy,call("援军还没到。再等一天。"))),"goal "+text(c,ORDERS));
            }
            pick(c,ORDERS,act);c=reload(c);
            String answer=text(c,ORDERS);
            String expected=switch(act){
                case 1->spoken(LORDS[1],call(attack?"那就别磨蹭。天亮前给我攻下来。":"搬完了？让他们眯一会儿，天亮照常出操。"));
                case 2->spoken(deputy,call(attack?"好，等援军。再等一天，叫你的人先睡一觉。":"好，今晚睡觉。明天再搬。"));
                default->ranks(attack?"你决定亲自去侦察。打赢这一仗":"你决定自己去路口看看。打赢一仗")+ranks("，与君主的交情 +1。");
            };
            test(answer.contains(expected),"signed "+answer);
            if(act==3){
                int trust=c.audience.bonds[1].trust;
                c.roll.battle(c,c.parties.get(0),true,0,0,-1,true);
                test(c.audience.bonds[1].trust==trust+1&&!c.roll.orderOpen(),"paid twice");
            }
        }
        var c=earned(5,true);
        c.compact.ruler(c,0,1);position(c,1,true);
        test(Council.page(c,CHEERS).speaker()==9,"wrong onlooker");
        var alt=reload(c);pick(alt,CHEERS,1);
        test(text(alt,CHEERS).contains(spoken(LORDS[1],call("你往后退了半步，我看见了。行，还知道我在这儿。"))),"wrong cheers");
        pick(c,CHEERS,3);c=reload(c);
        test(c.roll.ghost()&&text(c,CHEERS).contains(call("\n军需官：“您念吴大槐？册子上他可还领着粮呢。”")),"missing ration reaction");
    }
    private static void journalRoles(){
        var c=home();
        var decision=c.chronicle.pages.get(0);
        test(decision.answerRole==Chronicle.CHOICE&&!decision.answer.isBlank(),"missing enlistment choice");
        String line=decision.answer+"\n"+decision.detail;
        c.chronicle.reply(c,0,decision.title,decision.detail,line);
        c.chronicle.result(c,0,decision.title,decision.detail,line);
        c.chronicle.reply(c,0,decision.title,decision.detail,"");
        c=reload(c);
        var pages=c.chronicle.pages;
        test(pages.get(0).answerRole==Chronicle.ORIGINAL&&pages.get(0).answer.isEmpty(),"blank reply");
        test(pages.get(1).answerRole==Chronicle.RESULT&&line.equals(pages.get(1).answer),"lost outcome");
        test(pages.get(2).answerRole==Chronicle.WITNESS&&line.equals(pages.get(2).answer),"lost witness");
        test(pages.get(3).answerRole==Chronicle.CHOICE&&decision.answer.equals(pages.get(3).answer),"lost selection");
        try{
            Class<?> lib=Class.forName("com.google.gson.Gson");
            String legacy=encode(c).replaceAll(",\"answerRole\":[0-3]","");
            test(!legacy.contains("\"answerRole\""),"legacy fixture still contains tags");
            var history=(Campaign)lib.getMethod("fromJson",String.class,Class.class)
                .invoke(lib.getConstructor().newInstance(),legacy,Campaign.class);
            history=reload(history);
            for(int i=0;i<pages.size();i++){
                var old=history.chronicle.pages.get(i);
                test(old.answerRole==Chronicle.ORIGINAL&&old.answer.equals(pages.get(i).answer)&&
                    old.detail.equals(pages.get(i).detail),"old entry relabelled "+i);
            }
        }catch(ClassNotFoundException absent){test(new Chronicle.Entry().answerRole==Chronicle.ORIGINAL,"untagged default");}
        catch(Exception problem){throw new AssertionError(problem);}
    }
    public static void main(String[] args){
        journalRoles();comrades();banner();court();crown();resume();messages();orders();
        System.out.println("RANKS_OK checks="+checks+" loads="+reloads);
    }
}
