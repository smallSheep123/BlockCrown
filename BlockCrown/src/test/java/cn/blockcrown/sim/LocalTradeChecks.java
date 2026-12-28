package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.HashSet;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Commons.LOCAL;
import static cn.blockcrown.sim.ServiceSteps.*;
import static cn.blockcrown.sim.Enterprise.*;

/** Check the same local offer in the street, on the desk, after the signed
 * choice, on a repeated packet and in the reconstructed campaign. */
public final class LocalTradeChecks {
    private LocalTradeChecks(){}
    private static final SignedEdition SIGNED=SignedEdition.read("LocalTrade","Courtesy","Civic");
    private static String trade(String prior){return SIGNED.text("LocalTrade",prior);}
    private static String watch(String prior){return SIGNED.text("Civic",prior);}
    private static String quote(String offer,Campaign c){
        return trade(offer).replace("{价}",Integer.toString(c.hirePrice()))
            .replace("{N}",Integer.toString(c.sites.get(c.here).recruits));
    }
    private static String[] recruitment(){
        var lines=SIGNED.chapter("市镇与招募差事");
        int first=-1;
        for(int n=0;n<lines.size();n++)if(lines.get(n).startsWith("| 当地停征 |")){
            test(first<0,"ambiguous local muster table");first=n;
        }
        test(first>=0&&first+9<=lines.size(),"missing local muster table");
        String[] table=new String[9];
        for(int i=0;i<table.length;i++){
            String[] cells=lines.get(first+i).split("\\|",-1);
            test(cells.length==4&&!cells[2].isBlank(),"muster case "+i);
            table[i]=cells[2].strip();
        }
        return table;
    }
    private static int checks,reloads,decisions,desks,contracts,cartCount;
    private static Campaign fresh(){return Campaign.create(143748L);}
    private static Commons book(Campaign c){return c.compact.decrees.commons;}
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
        test(book(c).valid(c)&&c.enterprise.valid(c)&&c.postTerms.valid(c),"bad register before saving");
        try{
            Class<?> lib=Class.forName("com.google.gson.Gson");
            String data=encode(c);
            Campaign d=(Campaign)lib.getMethod("fromJson",String.class,Class.class)
                    .invoke(lib.getConstructor().newInstance(),data,Campaign.class);
            test(book(d).valid(d)&&d.enterprise.valid(d)&&d.postTerms.valid(d)&&data.equals(encode(d)),"save drift");
            reloads++;
            return d;
        }catch(ClassNotFoundException absent){return c;}
        catch(Exception problem){throw new AssertionError(problem);}
    }
    private static void visit(Campaign c,int site){
        var loc=Realm.PLACES[site];c.setFoot(loc.bx(),loc.bz(),true);
        test(c.here==site,"could not reach "+site);
    }
    private static void has(String line,String... fragments){
        test(!line.isBlank()&&!line.contains("{")&&!line.contains("null"),"empty or unresolved "+line);
        for(String fragment:fragments)test(line.contains(fragment),"expected "+fragment+" in "+line);
    }
    private static void exact(String line,String approved){
        has(line,approved); // includes the unresolved placeholder and null checks
        test(line.equals(approved),"unexpected material in "+line);
    }
    private static void invoke(Campaign c,int action,String word){
        var before=reload(c);var option=choice(before,LOCAL,action);
        test(Commons.response(before,c,option)==null,"premature receipt");
        pick(c,LOCAL,action);
        var after=reload(c);var result=Commons.response(before,after,option);
        if(action==12||action>=18){
            test(result==null,"ongoing case closed");
            has(String.join(" ",Council.page(after,LOCAL).lines()),word);
        }else{
            test(result!=null&&result.place()==c.here&&result.options().length==0,"missing receipt "+action);
            has(result.subtitle(),option.label(),c.sites.get(c.here).name);
            has(String.join(" ",result.lines()),word,"民心","下一次委托");
            test(book(c).current(c).isEmpty()&&book(c).rumour(c,c.here,true).isEmpty(),"resolved case still offered");
        }
        test(encode(after).equals(encode(c)),"mismatch after replay");decisions++;
    }
    private static void petitions(){
        Campaign c=fresh();String before=encode(c);
        has(book(c).current(c),"断水之井");has(Civic.errands(c),"井里");
        has(book(c).rumour(c,0,false),"井");test(encode(c).equals(before),"opened enquiry mutated campaign");
        invoke(c,1,"井");int paid=c.compact.popularity(0);test(paid>0&&book(c).well(),"well result");
        has(Civic.errands(c),"挖水沟");c.time+=4*PER_DAY;
        test(book(c).current(c).isEmpty(),"early reopening");c.time+=PER_DAY;
        has(book(c).current(c),"争田");has(Civic.errands(c),"为一块地");
        var older=choice(c,LOCAL,5);int gold=c.gold;
        invoke(c,18,"墨却是新");test(choice(c,LOCAL,5).available(),"first testimony");
        c.command("council",LOCAL,older.packet());test(c.gold==gold,"signature valid after questioning");
        invoke(c,19,"松的");test(choice(c,LOCAL,5).available(),"second testimony");
        c=reload(c);for(int n=0;n<5;n++)book(c).shortage(true);
        has(book(c).current(c),"争田");invoke(c,20,"后来补的");
        has(choice(c,LOCAL,5).blocked(),"假");c.command("council",LOCAL,choice(c,LOCAL,5).packet());
        test(c.gold==gold&&choice(c,LOCAL,7).available(),"false deed accepted");invoke(c,7,"两个鸡蛋");
        int own=0,denied=0;
        for(int i=2;i<48;i+=3)for(int role=0;role<5;role++){
            var q=fresh();visit(q,i);var place=q.sites.get(i);
            if(role!=0){
                q.career.realm=(place.faction+(role==1?1:0))%8;
                q.career.rank=role==2?2:3;
            }
            if(role==4){q.career.realm=-1;q.career.rank=0;place.lord=Dominion.HOLDER;}
            if(!TradeGuide.open(q,i))continue;
            String title=book(q).current(q);
            if(role>=3){
                has(title,"逃兵");own++;var first=choice(q,LOCAL,13);
                if(role==3){
                    q.career.rank=1;var old=encode(q);q.command("council",LOCAL,first.packet());
                    test(encode(q).equals(old),"former authority allowed sentence");
                }
            }else{has(title,i%2==0?"井":"争田");denied++;}
        }
        test(own>=25&&denied>=30,"coverage of authority "+own+"/"+denied);
        for(boolean late:new boolean[]{false,true}){
            var q=fresh();for(int n=0;n<5;n++)book(q).shortage(true);
            has(book(q).current(q),"军粮");invoke(q,12,"两天");
            var option=choice(q,LOCAL,17);test(!option.available(),"same day handover");
            int morale=q.morale,local=q.compact.popularity(0);
            q=reload(q);visit(q,1);q.time+=2*PER_DAY;
            test(!choice(q,LOCAL,17).available(),"cross-town handover");
            visit(q,0);test(choice(q,LOCAL,17).available(),"due");
            if(late){
                q.time+=6*PER_DAY;book(q).day(q);
                has(q.message,"青禾村","没等到");has(q.compact.bulletins.latest(q,-1),"护粮逾期");
                q.command("council",LOCAL,option.packet());
                test(q.morale==morale&&q.compact.popularity(0)==local,"expired route paid");
                test(choice(q,LOCAL,12).available(),"cannot re-apply");
            }else{invoke(q,17,"鹿角");test(q.morale==morale+8,"escort morale");}
        }
    }
    private static void recruiter(){
        String[] cases=recruitment();
        var lines=new HashSet<String>();
        for(int n=0;n<cases.length;n++){
            var c=fresh();if(n==8)visit(c,1);
            var s=c.sites.get(c.here);
            if(n==0)c.compact.decrees.exempt(c,c.here,2);
            if(n==1||n==6){c.compact.profit=4;c.compact.localAid(c,c.here,-60);}
            if(n==1||n==2)s.recruits=0;
            if(n==3){s.recruits=60;c.gold=2000;c.command("hire",60,0);}
            if(n==4)c.gold=c.hirePrice()-1;
            if(n==5)c.compact.care=4;
            String before=encode(c),line=LocalTrade.enlist(c,c.here);
            exact(line,quote(cases[n],c));test(lines.add(line)&&before.equals(encode(c)),"recruit enquiry");
            int money=c.gold,count=c.count(),available=s.recruits,cost=c.hirePrice();
            if(n>=4)has(line,cost+" 银");
            if(n>=5)has(line,available+" 个");
            c.command("hire",1,0);desks++;
            int bought=n>=5?1:0;
            test(c.gold==money-bought*cost&&c.count()==count+bought&&s.recruits==available-bought,"desk vs hire "+n+" "+c.message);
        }
        var stopped=fresh();
        stopped.sites.get(0).lord=-1;stopped.victories=3;
        int n=stopped.sites.get(0).recruits;
        String headcount=watch("募兵官那边还有 ")+n+watch(" 个肯跟着走的。要领人就快些，记得管饭。");
        String open=watch("你打赢的那几仗，弟兄们都在说。还缺人吧？这儿有 ")+n+watch(" 个新兵。");
        test(n>0&&Civic.report(stopped,0).equals(headcount)&&Civic.watchWord(stopped,0).equals(open),"normal levy");
        stopped.compact.decrees.exempt(stopped,0,2);
        test(!Civic.report(stopped,0).contains(watch(" 个肯跟着走的。要领人就快些，记得管饭。"))&&
            !Civic.watchWord(stopped,0).contains(n+watch(" 个新兵。"))&&
                !Civic.watchWord(stopped,0).isBlank()&&LocalTrade.enlist(stopped,0).equals(quote(cases[0],stopped)),"guard overriding levy suspension");
        for(int signal:new int[]{Courtesy.WAVE,Courtesy.CALL})
            test(Courtesy.counter(stopped,signal,1).words().equals(LocalTrade.enlist(stopped,0)),"recruiter invited despite suspension");
        stopped.time+=2*PER_DAY;
        test(Civic.report(stopped,0).equals(headcount)&&Civic.watchWord(stopped,0).equals(open),"levy stuck after exemption");
        test(Courtesy.counter(stopped,Courtesy.WAVE,1).equals(Courtesy.answer(stopped,Courtesy.WAVE,LocalTrade.MUSTER,-1,false)),
                "recruiter remained silent");
        var closed=fresh();closed.war.burn(closed,0,2);
        test(!TradeGuide.open(closed,0)&&Civic.price(closed,0,0).equals(Civic.report(closed,0))&&
                Civic.marketRoad(closed,0,0).equals(Civic.report(closed,0)),"street merchant quoted during closure");
        for(int station:new int[]{1,2,3})
            test(Courtesy.counter(closed,Courtesy.WAVE,station).equals(Courtesy.answer(closed,Courtesy.WAVE,4,-1,false)),
                    "business invitation during closure "+station);
        closed.time+=2*PER_DAY;
        test(TradeGuide.open(closed,0)&&Civic.price(closed,0,0).startsWith(Campaign.GOODS[0])&&
                !Civic.marketRoad(closed,0,0).equals(Civic.report(closed,0)),"local trade did not resume");
        var foreign=fresh();visit(foreign,1);
        for(int signal:new int[]{Courtesy.WAVE,Courtesy.SALUTE,Courtesy.CRY})
            test(Courtesy.counter(foreign,signal,7).equals(Courtesy.answer(foreign,signal,2,-1,false))&&
                    !Courtesy.counter(foreign,signal,7).equals(Courtesy.answer(foreign,signal,7,-1,false)),
                    "arms vendor borrowed the smith's furnace "+signal);
        foreign.career.realm=2;
        test(Civic.barred(foreign,1)&&!TradeGuide.open(foreign,1),"hostile town");
        foreign.compact.decrees.pass[0]=foreign.day()+1;
        test(!Civic.barred(foreign,1)&&TradeGuide.open(foreign,1),"approved crossing");
        test(!Civic.hail(foreign,1).contains(watch("站住！哪儿来的？"))&&!Civic.watchWord(foreign,1).contains(watch("站住！敌国的通行印在这儿不管用。")),"valid pass rejected");
        exact(LocalTrade.enlist(foreign,1),quote(cases[8],foreign));
        test(Courtesy.counter(foreign,Courtesy.WAVE,7).equals(Courtesy.answer(foreign,Courtesy.WAVE,4,-1,false))&&
                Courtesy.counter(foreign,Courtesy.WAVE,2).equals(Courtesy.answer(foreign,Courtesy.WAVE,2,-1,false)),
                "pass opened an arms counter");
        int men=foreign.count();foreign.command("hire",1,0);
        test(foreign.count()==men+1,"muster through gate");
        foreign.time+=PER_DAY;foreign.command("hire",1,0);
        test(Civic.barred(foreign,1)&&foreign.count()==men+1&&Civic.watchWord(foreign,1).equals(watch("站住！敌国的通行印在这儿不管用。")),"expired pass");
        var c=fresh();
        String call=SIGNED.text("Courtesy","来了来了，我把名册合上！");
        exact(Courtesy.answer(c,Courtesy.WAVE,LocalTrade.MUSTER,-1,false).words(),SIGNED.text("Courtesy","要人？过来说，别隔着街喊。"));
        exact(Courtesy.answer(c,Courtesy.CALL,LocalTrade.MUSTER,-1,false).words(),call);
        test(!Courtesy.answer(c,Courtesy.CALL,1,-1,false).words().contains(call)&&
            Courtesy.answer(c,Courtesy.CALL,1,-1,false).words().equals(SIGNED.text("Courtesy","听见了！我在站岗，走不开！")),"guard became recruiter");
    }
    private static void postAndLabour(){
        Campaign c=fresh();int to=c.offer(),fee=c.reward(to),days=c.postDays(to);
        String town=c.sites.get(to).name;
        has(Civic.errands(c),"有封信去"+town,days+" 天",fee+" 银","井");
        has(LocalTrade.mailGesture(c),"来接信");
        c.command("quest",0,0);
        has(Civic.errands(c),"去"+town,days+" 天");has(LocalTrade.mailGesture(c),"送到");
        int purse=c.gold;visit(c,to);
        test(c.gold==purse+fee&&c.questTo==-1,"mail pay "+c.message);
        has(c.message,"收信人",LocalTrade.delivery(to,false,false),fee+" 银");
        has(Civic.errands(c),"今天的信发完");has(LocalTrade.mailGesture(c),"今天没信");
        c=fresh();c.command("quest",0,0);
        visit(c,to==1?2:1);
        c.time=c.deadline-PER_DAY;has(Civic.errands(c),"还有 1 天");
        c.time++;has(Civic.errands(reload(c)),"剩不到一天",town);
        var mail=new HashSet<String>();for(int i=0;i<48;i++)mail.add(LocalTrade.delivery(i,false,false));
        test(mail.size()==4,"delivery rotation");
        has(LocalTrade.delivery(0,true,true),"晾一晾");has(LocalTrade.delivery(0,false,true),"走不得");
        int[] sites={3,0,5,6,2,1,30};
        String[] jobs={"搬面粉","挖水沟","码木头","洗羊毛","晒皮子","背木炭","滚油桶"};
        String[] who={"面包师","农户","木匠","织工","鞣皮匠","铁匠","修船匠"};
        for(int i=0;i<7;i++)for(int spare=0;spare<=2;spare++){
            c=fresh();visit(c,sites[i]);for(var p:c.parties)if(p.kind==1)p.inactiveUntil=20000;
            int start=c.time,cash=c.gold;
            c.cargo[0]+=c.capacity()-c.load()-spare;
            test(LocalTrade.work(c.here).equals(jobs[i]),"incorrect work "+sites[i]);
            c.command("speed",4,0);c.command("work",0,0);
            for(int j=0;j<200&&!c.paused;j++)c.tick();
            test(c.time-start==6*Campaign.PER_HOUR&&c.gold==cash+15&&c.lastWork==c.day()&&c.load()==c.capacity(),
                "receipt "+i+"/"+spare+" "+c.message);
            has(c.message,who[i],"15 银");
            test(c.message.contains("面包在桌上")== (spare>0)&&!c.message.contains("0 面包"),"bread promise");
            c.command("work",0,0);test(c.paused&&c.gold==cash+15,"second day's wages");
            contracts++;
        }
    }
    private static void order(Campaign c,int code){
        var q=c.enterprise.offer(c,code);
        test(q.enabled(),"blocked "+code+" "+q.block());
        c.command("enterprise",code,q.stamp());test(c.enterprise.valid(c),"invalid book "+code);
    }
    private static void next(Campaign c){c.time=c.day()*PER_DAY;c.enterprise.day(c);}
    private static void workshops(){
        int[] sites={0,1,30},goods={0,5,2},inputs={1,3,2};
        for(int kind=0;kind<3;kind++){
            int site=sites[kind],worker=0;
            while(Civic.product(site,worker)!=goods[kind]&&worker<12)worker++;
            test(worker<12,"missing worker");
            Campaign c=fresh();visit(c,site);c.gold=1200;
            var s=c.sites.get(site);
            order(c,OPEN+kind);
            int peer=worker;
            test(LocalTrade.shop(c,site,(worker+1)%6).isEmpty(),"other worker speaks for workshop");
            var f=c.enterprise.shop(0);
            has(LocalTrade.shop(c,site,peer),"明天");
            order(c,REST);
            has(LocalTrade.shop(c,site,peer),new String[]{"炉子都凉","炉子灭","锯子"}[kind]);
            order(c,REST);
            int ingredient=inputs[kind],stock=s.stock[ingredient];s.stock[ingredient]=0;
            has(LocalTrade.shop(c,site,peer),Campaign.GOODS[ingredient]);
            s.stock[ingredient]=stock;
            if(!f.hold())order(c,KEEP);
            for(int g=1;g<s.stock.length;g++)s.stock[g]=48;
            next(c);
            test(f.stock()>0,"first run failed");
            if(f.funds()<c.enterprise.terms(c,site,kind).cost())order(c,DEPOSIT);
            has(LocalTrade.shop(c,site,peer),f.stock()+" 份");
            has(LocalTrade.shop(reload(c),site,peer),f.stock()+" 份");
            for(int j=0;j<10&&!c.enterprise.status(c,f).equals("库满");j++){
                if(f.funds()<c.enterprise.terms(c,site,kind).cost())order(c,DEPOSIT);
                next(c);
            }
            has(c.enterprise.status(c,f),"库满");
            has(LocalTrade.shop(c,site,peer),new String[]{"满了","门口","转不开"}[kind]);
            c.domain.siege=site;test(LocalTrade.shop(c,site,peer).isEmpty(),"casual commerce during siege");
            has(Civic.news(c,site,peer,1),"扎营");
        }
        var c=fresh();int baker=5;order(c,OPEN);next(c);
        var shop=c.enterprise.shop(0);
        test(shop.sold()>0,"expected bakery sales");has(LocalTrade.shop(c,0,baker),shop.sold()+" 银");
        c.sites.get(0).stock[0]=288;has(LocalTrade.shop(c,0,baker),"堆成山");
        // Today's sale and tomorrow's price are allowed to disagree.
        boolean stopped=false,even=false;
        for(int bread=60;bread<260&&(!stopped||!even);bread++)for(int grain=4;grain<=170;grain++){
            var place=c.sites.get(0);
            place.stock[0]=bread;place.stock[1]=grain;place.stock[2]=130;
            var status=c.enterprise.state(c,shop);
            boolean exact=status.reason()==Workshop.EVEN;
            if(exact?even:status.reason()!=Workshop.NO_MARGIN||stopped)continue;
            has(status.title(),exact?"收支相抵":"卖价低于成本");
            has(LocalTrade.shop(c,0,baker),shop.sold()>0?"收了":exact?"白忙":"我先停了");
            int before=shop.runs();next(c);
            test(before==shop.runs()&&shop.last()==status.reason()&&shop.paid()==0,"ledger did not predict stoppage");
            test((shop.lastGross()==shop.lastCost())==exact,"cash vs cost");
            has(LocalTrade.shop(reload(c),0,baker),exact?"白忙":"我先停了");
            if(exact)even=true;else stopped=true;
        }
        test(stopped&&even,"missing even or loss");
        ledger();
    }
    private static void ledger(){
        var c=fresh();c.gold=1000;
        order(c,OPEN);var s=c.sites.get(0);var e=c.enterprise;var f=e.shop(0);
        has(f.today(),"没有记录");
        s.stock[1]=176;s.stock[2]=177;s.stock[0]=285;s.cash=900;
        has(LocalTrade.shop(c,0,5),"明早");next(c);
        test(f.last()==Workshop.FEW&&f.lastAccepted()==3&&f.runs()==0,"three sales "+f.today());
        has(f.today(),"只收 3 份");has(LocalTrade.shop(c,0,5),"只肯再收 3 份");
        s.stock[0]=1;s.cash=0;next(c);
        test(f.last()==Workshop.NO_COIN&&f.runs()==0,"short purse "+f.today());
        has(LocalTrade.shop(c,0,5),"现钱");test(f.idle()==2,"short idle");
        s.stock[0]=281;s.cash=900;
        var t=e.terms(c,0,BAKER);
        test(t.gross()>t.cost()&&t.accepted()==7,"partial can earn "+t);
        int total=f.funds()+s.cash;
        next(c);test(f.last()==Workshop.SELL&&f.runs()==1&&f.stock()==1&&f.moved()==7&&f.sold()==t.gross()&&
            total==f.funds()+s.cash&&f.idle()==0,"partial "+f.today());
        s.stock[0]--;
        has(LocalTrade.shop(c,0,5),"7 份");next(c);
        test(f.last()==Workshop.SATED&&f.runs()==1&&f.stock()==0&&f.moved()==1&&f.idle()==0&&
            total==f.funds()+s.cash,"old goods");has(f.today(),"今日卖出旧货 1 份");
        var snapshot=reload(c).enterprise.shop(0);
        test(snapshot.last()==f.last()&&snapshot.today().equals(f.today()),"snapshot");
        s.stock[0]=190;s.stock[1]=6;
        for(int d=1;d<=7;d++){next(c);test(f.idle()==d&&f.last()==Workshop.NO_MARGIN,"idle "+f.today());}
        has(LocalTrade.shop(c,0,5),"7 天");
        order(c,REST);next(c);test(f.idle()==0&&f.last()==Workshop.REST,"rest");
        order(c,REST);c.domain.siege=0;next(c);test(f.last()==Workshop.CLOSED&&f.idle()==0,"closed");
        c=fresh();visit(c,1);c.gold=1200;s=c.sites.get(1);e=c.enterprise;
        order(c,OPEN+ARMOURER);order(c,KEEP);f=e.shop(0);
        Arrays.fill(s.watch,0);s.watch[0]=21;s.cash=500;
        boolean fortyNine=false;
        for(int w=1;w<100&&!fortyNine;w++)for(int iron=1;iron<130;iron++){
            s.stock[3]=w;s.stock[4]=30;s.stock[5]=iron;
            if(e.terms(c,1,ARMOURER).cost()==49){fortyNine=true;break;}
        }
        test(fortyNine&&f.funds()==48,"armour fixture");
        next(c);test(f.last()==Workshop.NO_MARGIN&&f.lastCost()==49&&f.lastGross()==46,"false shortage "+f.today());
        for(int j=3;j<6;j++)s.stock[j]=110;
        s.cash=0;next(c);test(f.last()==Workshop.NO_COIN&&f.lastAccepted()<2,"military purse");
        s.cash=120;s.watch[0]=9;next(c);
        test(f.last()==Workshop.SELL&&f.stock()==1&&f.moved()==1&&f.sold()==e.bid(c,1,ARMOURER),"daily one");
        int who=0;while(who<12&&Civic.product(1,who)!=5)who++;
        has(LocalTrade.shop(c,1,who),"1 份");
        next(c);test(f.last()==Workshop.SATED&&f.stock()==0&&f.moved()==1,"second day");
        test(!LocalTrade.shop(reload(c),1,who).contains("昨天"),"wrong date");
    }
    private static void drive(Campaign c){
        var f=c.enterprise.freight();boolean leg=f.back();int ticks=0;
        while(f.moving()&&leg==f.back()&&++ticks<=3000){c.time++;c.enterprise.watch(c);}
        test(ticks>0&&ticks<=3000&&c.enterprise.valid(c),"stranded freight");
    }
    private static void merchants(){
        for(int cause=0;cause<5;cause++){
            var c=fresh();for(var p:c.parties)if(p.kind==1)p.inactiveUntil=20000;
            order(c,c.enterprise.routes(c).stream().filter(Enterprise.Offer::enabled).findFirst().orElseThrow().code());
            var f=c.enterprise.freight();var destination=c.sites.get(f.market());
            test(!LocalTrade.merchant(c,0,0).contains("车回来了"),"cart still out");
            if(cause==1){
                var band=c.parties.stream().filter(p->p.kind==1).findFirst().orElseThrow();
                for(int n=0;n<10;n++){c.time++;c.enterprise.watch(c);}
                band.x=f.x();band.y=f.y();band.count=8;band.inactiveUntil=0;
                c.time++;c.enterprise.watch(c);band.inactiveUntil=20000;
            }
            if(cause==2)c.domain.siege=f.market();
            if(cause==3)order(c,RETURN+(f.original()==2?5:2));
            if(cause==4)destination.cash=destination.sell(f.item());
            drive(c);c.domain.siege=-1;drive(c);
            test(f==c.enterprise.arrived(),"arrival");
            var copy=reload(c);String snapshot=encode(c);
            String result=LocalTrade.merchant(c,f.home(),0);
            has(result,new String[]{"货款","劫过","封了市","捎回","没卖掉"}[cause]);
            if(f.balance()>0)has(result,f.balance()+" 银");
            if(f.cargo()>0)has(result,f.cargo()+" 份",Campaign.GOODS[f.item()]);
            test(result.equals(LocalTrade.merchant(copy,f.home(),0))&&encode(c).equals(snapshot),"receipt changed money");
            test(!result.equals(LocalTrade.merchant(c,f.market(),0))&&!result.equals(LocalTrade.merchant(c,f.home(),1)),
                "arrival message repeated");
            cartCount++;
        }
        Campaign c=fresh();for(int g=1;g<Campaign.GOODS.length;g++){
            c.cargo[g]=4;has(LocalTrade.merchant(c,0,1),Campaign.GOODS[g],c.sites.get(0).sell(g)+" 银");
            c.cargo[g]=0;
        }
        visit(c,0);
        var market=c.sites.get(0);int cash=market.cash;
        c.cargo[3]=10;market.cash=market.sell(3);
        test(TradeGuide.order(c,3,10,false).units()==1&&LocalTrade.merchant(c,0,1).equals(
            Civic.marketRoad(c,0,Realm.PLACES[0].produce())),"cash for one offered as full load");
        market.cash=cash;int stock=market.stock[3];market.stock[3]+=market.space(3)-1;
        test(TradeGuide.order(c,3,10,false).units()==1&&LocalTrade.merchant(c,0,1).equals(
            Civic.marketRoad(c,0,Realm.PLACES[0].produce())),"one slot offered as full load");
        market.stock[3]=stock;
        test(TradeGuide.order(c,3,10,false).units()==10,"merchant fixture short");
        has(LocalTrade.merchant(c,0,1),"10 份"+Campaign.GOODS[3],market.sell(3)+" 银");
        c.cargo[3]=0;
        var party=c.parties.stream().filter(p->p.kind==0).findFirst().orElseThrow();
        party.destination=1;party.good=3;party.freight=3;party.intent=Strategy.REST;
        has(LocalTrade.road(c,party),"赤脊镇",Campaign.GOODS[3]);party.freight=0;
        has(LocalTrade.road(c,party),trade("空车，没什么好看的。我去{地}，那边路上太平吗？").replace("{地}","赤脊镇"));
        party.destination=-1;has(LocalTrade.road(c,party),trade("哪儿都关着门，只好在这儿干等。你有吃的没有？"));
        party.intent=Strategy.EVADE;has(LocalTrade.road(c,party),trade("后头有人跟着，我得绕路。你一路过来，看见什么人没有？"));
        party.kind=2;party.destination=1;
        int[] intent={Strategy.ESCORT,Strategy.HUNT,Strategy.PATROL,Strategy.RECOVER,Strategy.REST};
        String[] keys={"有商队叫人撵着跑，我们得赶过去。让一让！","脚印还新鲜着呢。你靠边，别踩了。",
            "往{地}那边巡。夜里别在路边生火，老远就看得见。","少了好几个人，先回{地}补上。路上你自己当心。","还没接到令，先歇歇马。"};
        for(int i=0;i<keys.length;i++){party.intent=intent[i];exact(LocalTrade.road(c,party,false,true),trade(keys[i]).replace("{地}","赤脊镇"));}
        test(LocalTrade.road(c,party).isEmpty()&&!Civic.roadReport(c,party).isBlank(),"soldiers on foot resting invisible horses");
        party.intent=Strategy.EVADE;
        test(LocalTrade.road(c,party,false,true).isEmpty(),"patrol evading an enemy not at rest");
        var lord=Dominion.lord(c,0);
        test(lord!=null&&LocalTrade.road(c,lord,true,false).equals(trade("有话跟我们大人说去，我就是个扛枪的。")),"lancer lost answer");
        test(LocalTrade.road(c,lord,false,true).isEmpty()&&LocalTrade.road(c,lord).isEmpty()&&
                !Civic.roadReport(c,lord).isEmpty(),"unarmed escort spoke for lord");
        lord.hero=-1;
        test(LocalTrade.road(c,lord,true,true).isEmpty(),"absent commander");
    }
    public static void main(String[] args){
        petitions();recruiter();postAndLabour();workshops();merchants();
        System.out.println("LOCAL_TRADE_OK checks="+checks+" saves="+reloads+" decisions="+decisions+
            " muster="+desks+" jobs="+contracts+" carts="+cartCount);
    }
}
