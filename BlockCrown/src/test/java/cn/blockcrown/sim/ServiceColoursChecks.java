package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.MusterRoll.*;
import static cn.blockcrown.sim.ServiceSteps.*;

/** Allegiance, the last garrison, a return from exile and an interrupted order. */
public final class ServiceColoursChecks {
    private static final SignedEdition SIGNED=SignedEdition.read("ColoursText","MusterRoll");
    private static String voice(String prior){return SIGNED.text("ColoursText",prior);}
    private static String lostHome(int id,String prior){
        String words=voice(prior);
        String who=Cohort.NAME[id]+"：“";
        return words.startsWith(who)?words:who+words+"”";
    }
    private ServiceColoursChecks(){}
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
        String after=encode(c);
        if(!before.equals(after)){
            int i=0;
            while(i<before.length()&&i<after.length()&&before.charAt(i)==after.charAt(i))i++;
            throw new AssertionError("stale reply applied "+id+" "+before.substring(Math.max(0,i-100),Math.min(i+60,before.length()))+" -> "+after.substring(Math.max(0,i-100),Math.min(i+60,after.length())));
        }checks++;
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
    private static void advance(Campaign c,int to){
        while(c.roll.battles<to){
            nextDay(c);
            int n=c.roll.battles+1;
            battle(c,0,true,n%3==0);
            if(n==1)pick(c,ROLL,1);
            if(n==3)pick(c,REAR,3);
            if(n==6){
                test(c.roll.ghost(),"ration missing");
                pick(c,SHARE,1);
                test(c.career.rank==3&&pending(c,ACCOUNT),"missing ration decision");
                pick(c,ACCOUNT,1);test(!c.roll.ghost(),"ration survived correction");
            }
            if(n==10)c.renown=Math.max(25,c.renown);
        }
    }
    private static String sheet(Campaign c,int id){
        var s=Council.page(c,id);
        return s==null?"":s.title()+" "+String.join(" ",s.lines());
    }
    private static String mail(Campaign c,String heading){
        for(var e:Council.entries(c,5))if(e.title().contains(heading))return sheet(c,e.id());
        return "";
    }
    private static long messages(Campaign c,String heading){
        return Council.entries(c,5).stream().filter(e->e.title().contains(heading)).count();
    }
    private static void oath(){
        for(int side=0;side<8;side++){
            Campaign c=start(side,false);
            String page=sheet(c,OATH);
            c.command("release",0,0);
            test(c.career.realm==FREE&&mail(c,"卸甲").contains("队官：“"),"lost release");
            c=reload(c);c.command("oath",0,0);test(!pending(c,OATH)&&c.career.realm==FREE,"same day");
            nextDay(c);c.command("oath",0,0);
            test(c.career.realm==side&&mail(c,"再入伍").contains(voice("募兵官：“我就说眼熟。你那一行还没划干净呢，我描一描就行。”")),"return "+side);
            c.command("release",0,0);nextDay(c);
            int ally=side^1,other=side^2;
            if(c.domain.hostile(side,ally))c.war.peace(c,side,ally,14);
            place(c,Council.CAPITAL[ally]);c.command("oath",0,0);
            test(c.career.realm==ally&&mail(c,"再入伍").contains(voice("募兵官：“以前当过兵？那规矩你都懂，我不啰唆了。站那边去，等着领号衣。”")),"other "+side);
            test(c.roll.colours.served==((1<<side)|(1<<ally))&&c.roll.colours.first==side,"allegiance");
            c.command("release",0,0);nextDay(c);
            c.war.startWar(c,ally,other);place(c,Council.CAPITAL[other]);
            c.compact.kept=3;
            int goodwill=c.compact.standing[ally];
            c.command("oath",0,0);
            test(c.career.realm==FREE&&sheet(c,OATH).contains("换号衣")&&c.roll.tracker(c).equals("换号衣")&&
                choice(c,OATH,6).hint().contains("−40"),"missing warning");
            int stamp=choice(c,OATH,6).packet();Campaign switching=c;c=reload(c);
            pick(c,OATH,7);stale(c,OATH,stamp);
            var declined=MusterRoll.answer(switching,c,OATH,7);
            test(declined!=null&&declined.speaker()<0&&declined.faction()==other&&
                declined.lines()[0].equals(voice("募兵官：“也好。册子又不会跑。”"))&&MusterRoll.answer(switching,c,OATH,6)==null,
                "declined enemy oath reported as accepted "+side);
            test(c.career.realm==FREE&&c.compact.kept==3&&c.compact.standing[ally]==goodwill&&
                sheet(c,OATH).equals(page),"decline overwrote first oath");
            c.command("oath",0,0);stale(c,OATH,stamp);
            stamp=choice(c,OATH,6).packet();
            place(c,Council.CAPITAL[side]);stale(c,OATH,stamp);
            test(!choice(c,OATH,6).available(),"remote oath");
            place(c,Council.CAPITAL[other]);c.war.peace(c,ally,other,14);stale(c,OATH,stamp);
            test(!choice(c,OATH,6).available(),"outdated war");
            nextDay(c);c.war.breach(c,ally,other);stale(c,OATH,stamp);
            c.command("oath",0,0);stamp=choice(c,OATH,6).packet();switching=c;c=reload(c);
            pick(c,OATH,6);stale(c,OATH,stamp);
            var accepted=MusterRoll.answer(switching,c,OATH,6);
            test(accepted!=null&&accepted.speaker()<0&&accepted.faction()==other&&
                String.join("\n",accepted.lines()).equals(c.chronicle.pages.get(0).answer)&&MusterRoll.answer(switching,c,OATH,7)==null,
                "accepted enemy oath lost witnesses "+side);
            test(sheet(c,OATH).equals(page)&&mail(c,"再入伍").contains(voice("募兵官：“写上了。旧号衣给我，别穿着它到处走，要挨箭的。”"))&&
                c.career.realm==other&&c.compact.kept==0&&c.compact.standing[ally]==goodwill-40,"cost "+side);
            test(c.roll.colours.first==side&&Integer.bitCount(c.roll.colours.served)==3,"first employer");
            c=reload(c);
        }
    }

    private static void receipts(){
        for(int grade:new int[]{1,3,5})for(boolean detained:new boolean[]{false,true}){
            Campaign before=start(0,false);before.career.rank=grade;
            int who=grade<3?-1:grade<5?Council.GENERAL[0]:Council.KING[0];
            if(detained&&who>=0)before.compact.detain(before,who,2,2);
            Campaign after=reload(before);after.command("release",0,0);
            var released=MusterRoll.answer(before,after,SERVICE,0);
            int portrait=detained||who<0?-1:who+8;
            test(released!=null&&released.speaker()==portrait&&
                (portrait<0||released.lines()[0].startsWith(LORDS[who])),"pre-discharge portrait "+grade+" "+detained);
            test(MusterRoll.answer(before,after,OATH,0)==null&&MusterRoll.answer(before,after,EXILE,2)==null,
                "ordinary farewell also treated as an oath or an exile");
            var record=after.chronicle.pages.get(0);
            String words=record.answer;
            record.answer=words.substring(words.indexOf('“')+1,words.indexOf('”'));
            var unsigned=MusterRoll.answer(before,after,SERVICE,0);
            test(unsigned!=null&&unsigned.speaker()==portrait&&unsigned.lines()[0].equals(record.answer),"punctuation chose portrait");
            record.answer=words;record.answerRole=Chronicle.ORIGINAL;
            test(MusterRoll.answer(before,after,SERVICE,0)==null,"legacy entry promoted to live reply");
            record.answerRole=Chronicle.WITNESS;
            nextDay(after);Campaign returned=reload(after);returned.command("oath",0,0);
            var renewed=MusterRoll.answer(after,returned,OATH,0);
            test(renewed!=null&&renewed.speaker()<0&&renewed.title().equals("再入伍")&&
                MusterRoll.answer(after,returned,SERVICE,0)==null,"rejoin got a noble or stale farewell");
        }
    }
    private static void orders(){
        Campaign c=start(0,false);
        advance(c,10);c.stories.militaryOrder(c,1,2,true);advance(c,11);pick(c,ORDERS,3);
        int old=c.audience.bonds[1].trust;
        c.command("release",0,0);c=reload(c);
        test(c.career.realm==FREE&&!c.roll.orderOpen()&&mail(c,"卸甲").contains("传令兵")&&
            mail(c,"卸甲").contains("芮娜")&&old-1==c.audience.bonds[1].trust,"old employer");
        place(c,4);nextDay(c);c.command("oath",0,0);
        test(c.career.realm==1,"could not change employer");
        c.intercept(4);c.finishBattle(true,new int[4],1,0,null,new FieldDeeds(0,0,0,0,-1,-1));
        test(old-1==c.audience.bonds[1].trust&&!c.roll.orderOpen(),"foreign victory");
        for(int side:new int[]{1,3,4,5,7}){
            c=start(side,false);advance(c,11);pick(c,ORDERS,3);
            int hero=Council.GENERAL[side],king=Council.KING[side];
            test(c.roll.orderOpen()&&!c.stories.issued(hero),"order not reserved "+side);
            c=reload(c);
            for(int route=0;route<4;route++){
                Campaign t=reload(c);
                int trust=t.audience.bonds[hero].trust,royal=t.audience.bonds[king].trust;
                if(route==0)t.command("release",0,0);
                if(route==1){
                    pick(t,SERVICE,3);
                    test(choice(t,BANNER,1).hint().contains("守信 +2 点")&&
                        choice(t,BANNER,2).hint().contains("守信 −4 点"),"unclear banner honour");
                    pick(t,BANNER,1);
                }
                if(route==2){t.career.realm=CROWN;t.career.rank=7;t.roll.crowned(t,1);}
                if(route==3){t.career.realm=FREE;t.career.rank=0;test(t.roll.restoreService(t),"old save repair");}
                test(!t.roll.orderOpen()&&t.stories.issued(hero)&&!t.stories.militaryOrder(t,hero,3,true),"unfinished act "+side+"/"+route);
                for(int d=0;d<4;d++)nextDay(t);
                int cost=route<2?1:0;
                test(t.audience.bonds[hero].trust==trust-cost,"foreign trust "+side+"/"+route);
                test(t.audience.bonds[king].trust==royal-cost-(route==1?2:0),"royal trust "+side+"/"+route);
                reload(t);
            }
        }
    }
    private static void parley(){
        for(int who=0;who<HOLDER;who++){
            int side=who/2;
            Campaign c=start(side,false);c.command("release",0,0);
            var p=lord(c,who);int index=c.parties.indexOf(p);
            c.audience.bonds[who].trust=0;c.intercept(index);
            String before=encode(c);
            int stamp=c.relations.field.opening(c);
            String words=ColoursText.get("old."+who);
            test(stamp>=0&&sheet(c,Relations.FIELD).contains(words),"old words "+who);
            for(int i=0;i<15;i++)Council.page(c,Relations.FIELD);
            test(before.equals(encode(c)),"drawing consumed greeting");
            c.command("recognise",index,stamp-1);
            test(c.roll.colours.seen==0,"stale encounter");
            c.command("recognise",index,stamp);c=reload(c);
            test(c.roll.colours.seen==(1<<who)&&sheet(c,Relations.FIELD).contains(words),"active greeting");
            c.command("flee",0,0);test(c.encounter<0,"leaving");c.intercept(index);
            test(c.relations.field.opening(c)==-1&&!sheet(c,Relations.FIELD).contains(words),"repeated "+who);
            c.roll.colours.seen=0;c.audience.bonds[who].trust=-6;
            test(c.relations.field.opening(c)==-1&&sheet(c,Relations.FIELD).contains("旧怨"),"enmity");
            c.audience.bonds[who].trust=0;c.parties.get(index).faction=side^1;
            test(c.relations.field.opening(c)==-1,"spoke for wrong flag");
            c.parties.get(index).faction=side;c.career.realm=side;
            test(c.relations.field.opening(c)==-1,"greeted a current recruit as a deserter");
        }
    }

    private static Campaign displaced(int side,boolean veteran){
        Campaign c=start(side,false);
        if(veteran)advance(c,3);
        int last=-1;
        for(int i=0;i<48;i++)if(c.sites.get(i).faction==side){
            if((side&1)==0)c.war.cede(c,i,side^2);
            else c.domain.conquer(c,i,side^2,Council.GENERAL[side^2],4);
            last=i;
        }
        test(messages(c,c.country(side)+"失地")==1&&c.roll.colours.refuge==last,"missing news "+side);
        test(!pending(c,EXILE)&&ServiceColours.unpaid(c)&&c.career.stipend(c)==0&&
            sheet(c,SERVICE).contains("停饷"),"premature appearance");
        int gold=c.gold,food=c.cargo[0];c=reload(c);
        c.time+=PER_DAY;c.war.day(c);c.career.day(c);
        test(c.cargo[0]==food&&c.gold==gold,"salaried exile "+side+" "+(c.gold-gold));
        test(c.roll.attention(c)&&c.roll.commission(c)==EXILE&&c.roll.tracker(c).equals("没有营门")&&
            sheet(c,EXILE).contains(Folio.site(c,last))&&choice(c,EXILE,3).available()==veteran,"not present "+side);
        String stay=choice(c,EXILE,1).hint();
        String hint=voice(Council.page(c,EXILE).speaker()>=0?
            "保留军籍，停发王国日饷。君主交情 +1 点，守信 +1 点。":"保留军籍，停发王国日饷。守信 +1 点。");
        test(stay.equals(hint)&&!stay.contains("·"),
            "exile hint promised absent ruler or omitted daily pay "+side);
        return reload(c);
    }
    private static void exile(){
        for(int side=0;side<8;side++){
            var source=displaced(side,true);
            int site=source.roll.colours.refuge,king=Council.KING[side];
            int royal=source.audience.bonds[king].trust,word=source.honour.value(source,Honour.WORD);
            int stamp=choice(source,EXILE,1).packet();
            for(int route=0;route<5;route++){
                Campaign c=reload(source);
                if(route==1){
                    pick(c,EXILE,1);stale(c,EXILE,stamp);c=reload(c);
                    test(c.roll.colours.choice==1&&mail(c,"没有营门").contains(voice("军需官：“那算你一个。今晚你守头一班，困了就叫我。”"))&&
                        c.audience.bonds[king].trust==royal+1&&c.honour.value(c,Honour.WORD)==word+1,
                        "stay "+side);
                    var receipt=MusterRoll.answer(source,c,EXILE,1);
                    test(receipt!=null&&receipt.speaker()<0&&receipt.lines().length==1&&!pending(c,EXILE)&&
                        c.chronicle.pages.get(0).answerRole==Chronicle.WITNESS&&
                        receipt.lines()[0].equals(c.chronicle.pages.get(0).answer),"stay receipt");
                }else if(route==2){
                    pick(c,EXILE,2);stale(c,EXILE,stamp);
                    var receipt=MusterRoll.answer(source,c,EXILE,2);
                    String exit=voice("军需官：“走吧。走大路，小路上有兵。”");
                    test(receipt!=null&&receipt.speaker()<0&&receipt.lines()[0].equals(exit)&&
                        MusterRoll.answer(source,c,EXILE,1)==null,"wrong exile reply");
                    test(c.career.realm==FREE&&mail(c,"卸甲").contains(exit)&&
                        !mail(c,"卸甲").contains(voice("要走？名字我划了。徽记拆下来还我，衣裳你穿走。饭吃过没有？吃了再走。"))&&c.audience.bonds[king].trust==royal&&
                        c.career.cooldown==c.time+PER_DAY,"dismissal");
                }else if(route==3){
                    pick(c,EXILE,3);test(pending(c,BANNER),"no banner");
                    pick(c,BANNER,4);test(pending(c,EXILE)&&!pending(c,BANNER),"folding flag");
                    pick(c,EXILE,3);pick(c,BANNER,2);
                    test(!pending(c,EXILE)&&c.career.rebel()&&!ServiceColours.unpaid(c),"rose");
                }else if(route==4){
                    int until=c.roll.colours.deadline;
                    c.time+=(until-c.day())*PER_DAY;c.war.day(c);
                    test(c.career.realm==FREE&&c.career.cooldown==c.time&&
                        c.audience.bonds[king].trust==royal&&mail(c,"军籍解除").contains(voice("军需官：“没人发令，也没人点名了。大伙儿各自找活路吧。你多保重。”"))&&
                        messages(c,c.country(side)+"覆亡")==2,"end of country "+side+" "+mail(c,"覆亡"));
                    c=reload(c);c.roll.colours.day(c);stale(c,EXILE,stamp);
                    test(messages(c,c.country(side)+"覆亡")==2,"repeated fall");
                    c.command("oath",0,0);
                    if(pending(c,OATH))pick(c,OATH,6);
                    test(c.career.realm==(side^2),"cannot serve on the same day");
                    continue;
                }
                c=reload(c);int prior=c.audience.bonds[king].trust;
                c.war.cede(c,site,side);
                test(!pending(c,EXILE)&&!ServiceColours.unpaid(c)&&c.roll.colours.sovereign==-1,"stale appeal");
                stale(c,EXILE,stamp);
                test(c.audience.bonds[king].trust==prior+(route==1?1:0),"second trust "+side+"/"+route);
                if(route<2){
                    int pay=c.gold;c.career.day(c);
                    test(c.gold-pay==c.career.stipend()&&c.gold>pay&&messages(c,"旗又升起来了")==1&&
                        messages(c,"复国")>=1&&mail(c,"旗又升起来了").contains(Folio.site(c,site)),"restoration "+side);
                    c.war.cede(c,site,side);test(messages(c,"旗又升起来了")==1,"twice");
                }else test(messages(c,"旗又升起来了")==0,"wrong allegiance");
                reload(c);
            }
        }
        var c=displaced(0,false);int ticket=choice(c,EXILE,1).packet();
        c.compact.detain(c,0,2,4);stale(c,EXILE,ticket);
        test(sheet(c,EXILE).contains("军需官")&&Council.page(c,EXILE).speaker()<0&&
            !choice(c,EXILE,1).hint().contains("君主"),"absent speaker");
        int before=c.audience.bonds[0].trust;pick(c,EXILE,1);
        test(c.audience.bonds[0].trust==before,"absent trust");
        c=displaced(0,false);c.roll.colours=new ServiceColours();
        test(c.roll.restoreService(c)&&c.roll.colours.served==1&&c.roll.colours.first==0&&
            c.roll.colours.refuge==-1&&!sheet(c,EXILE).contains("未定")&&!c.roll.restoreService(c),"old save");
    }

    private static void land(){
        for(int route=0;route<5;route++){
            Campaign c=start(0,false);int site=0,king=Council.KING[0];
            c.career.rank=6;c.career.grant=site;c.sites.get(site).lord=HOLDER;
            if(route==1||route==2)Dispatches.of(c).defended(c,site,false,route==2);
            if(route==3)c.compact.detain(c,king,2,5);
            c.domain.conquer(c,site,2,4,5,route==2?Dispatches.Entry.YIELDED:Dispatches.Entry.ASSAULT);
            test(messages(c,"封地失守")==0,"premature loss");
            if(route==4)for(int i=1;i<48;i++)if(c.sites.get(i).faction==0)c.war.cede(c,i,2);
            c=reload(c);nextDay(c);c.war.day(c);
            String reply=mail(c,"封地失守");
            if(route==2||route==4)test(reply.isEmpty(),"false reproach");
            else{
                test(reply.contains("青禾村")&&reply.contains(route==3?"临时执政":"奥德里克")&&
                    reply.contains(route==1?lostHome(0,"阿粟：“锅没来得及拿。人出来了就行，锅再买。”"):
                        lostHome(1,"石满：“我都还没到呢，它就丢了！……这算咱们输的吗？”"))&&
                    !reply.contains(route==1?"石满：“":"阿粟：“"),"wrong witnesses "+route+" "+reply);
                c=reload(c);nextDay(c);c.war.day(c);
                test(messages(c,"封地失守")==1,"duplicate fief mail");
            }
        }
        Campaign c=start(0,false);
        advance(c,11);pick(c,ORDERS,1);c.renown=40;advance(c,17);
        var ruler=lord(c,0);
        ruler.x=c.x+10;ruler.y=c.y;
        test(sheet(c,CHEERS).contains(voice("他们喊的是你。主帐派来的书记官站在边上，正低头往纸上写。"))&&Council.page(c,CHEERS).speaker()<0,"absent monarch");
        int stamp=choice(c,CHEERS,1).packet();
        ruler.x=c.x;stale(c,CHEERS,stamp);
        test(sheet(c,CHEERS).contains(SIGNED.text("MusterRoll","他们喊的是你。君主就站在你身后。"))&&Council.page(c,CHEERS).speaker()==8,"present monarch");
        ruler.x=c.x+10;pick(c,CHEERS,1);test(sheet(c,CHEERS).contains(voice("书记官：“这句我照写。上头看了准高兴。”")),"reply speaker");
        c.gold=1440;c.command("grant",0,0);
        test(sheet(c,GRANT).contains(voice("传令官：“地契给您送来了。上头还有句话，那儿的麻烦也归您，别三天两头写信回去。”")),"grant by courier");
        c.command("release",0,0);test(mail(c,"卸甲").contains("奥德里克"),"fifth rank has no farewell");
        c=reload(c);
    }
    private static void diplomacy(){
        Campaign c=start(0,false);
        c.war.startWar(c,0,3);c.war.startWar(c,0,4);
        test(messages(c,"军中传闻")==1&&mail(c,"军中传闻").contains(c.country(3)),"one per day");
        test(c.war.pause(c,0,2,2),"pause");
        c=reload(c);nextDay(c);c.war.day(c);test(messages(c,"停战到期")==0,"premature");
        nextDay(c);c.war.day(c);
        test(c.domain.hostile(0,2)&&messages(c,"停战到期")==1&&mail(c,"停战到期").contains("哨兵"),"resume");
        c=reload(c);c.war.day(c);test(messages(c,"停战到期")==1,"twice");
        for(int side=0;side<8;side++){
            c=Campaign.create(143748);c.career.realm=CROWN;c.career.rank=7;
            if(side==1)c.war.cede(c,17,4);
            c.command("treaty",side,1);
            String reply=mail(c,"发出战书");
            test(c.domain.hostile(CROWN,side)&&reply.contains(LORDS[Council.KING[side]])&&
                (side!=1||reply.contains("营外"))&&!reply.contains("{"),"royal seal "+side+" "+reply);
            c.command("treaty",side,1);test(messages(c,"发出战书")==1,"duplicate declaration");
            reload(c);
        }
        c=Campaign.create(143748);c.career.realm=CROWN;c.career.rank=7;
        c.command("treaty",1,1);
        test(mail(c,"发出战书").contains("墙上")&&!mail(c,"发出战书").contains("{"),"royal wall retained");
        c=Campaign.create(143748);c.career.realm=CROWN;c.career.rank=7;
        c.compact.detain(c,0,2,3);c.command("treaty",0,1);
        test(mail(c,"发出战书").contains("来使"),"regent");
        c=Campaign.create(143748);
        for(int i=0;i<48;i++)if(c.sites.get(i).faction==7)c.war.cede(c,i,6);
        test(messages(c,"失地")==0,"impossible courier");
        c=reload(c);c.time+=Campaign.PER_DAY*5;
        test(messages(c,"失地")==1,"lost dispatch");
    }
    public static void main(String[] args){
        oath();receipts();orders();parley();exile();land();diplomacy();
        System.out.println("SERVICE_COLOURS_OK assertions="+checks+" saves="+reloads);
    }
}
