package cn.blockcrown.sim;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.regex.Pattern;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.RoadDuty.*;

/** Commissions enter through the same signed requests as the J register.
 * Battle tests settle real campaign encounters; there are no synthetic receipts. */
public final class RoadDutyChecks {
    private static int checks,loads,lines;
    private static SignedEdition signed;
    private static java.util.List<String> original,supplement;
    private static final Pattern WORDS=Pattern.compile("“([^”]+)”");
    private static void editions(String[] args)throws Exception{
        Path root=Path.of("design","claude","36");
        Path first=args.length==2?Path.of(args[0]):root.resolve("军令前线与四门实务.md");
        Path next=args.length==2?Path.of(args[1]):root.resolve("押粮补交与三门实务.md");
        original=Files.readAllLines(first);
        supplement=Files.readAllLines(next);
        signed=SignedEdition.read(first,"RoadWords","RoadDuty");
    }
    private static String words(String prior){return signed.text("RoadWords",prior);}
    // Keep the original row and speaker order independent of the game tables.
    // Apply the revision to the complete literal before substituting any slots.
    private static String quote(int row,int item){
        var m=WORDS.matcher((row>0?original:supplement).get(Math.abs(row)-1));
        for(int k=0;k<=item;k++)ok(m.find(),"missing source "+row+"/"+item);
        return words(m.group(1));
    }
    private static String city(int row,String town){return quote(row,0).replace("{城}",town);}
    private static String respect(String line){return line.replace("你",words("您")).replace("您们",words("你们"));}
    // Numbered draft labels distinguish repeated pieces of a composed receipt.
    private static String ui(int id,String prior){return signed.slot(id,"RoadDuty","string",prior);}
    private static String expired(boolean win){
        return win?ui(16664," 押粮逾期，战功照算"):ui(16663," 补交逾期，不扣面包，不另罚");
    }
    private static final FieldDeeds PRESENT=new FieldDeeds(0,0,0,0,-1,-1);
    private static void ok(boolean pass,String reason){
        if(!pass)throw new AssertionError(reason);
        checks++;
    }
    private static void has(String full,String term){
        ok(full.contains(term),full+" / missing "+term);
    }
    private static Campaign read(Campaign c){
        ok(c.career.roads.valid(c)&&c.fieldRecord.valid(),"invalid before reread");
        try{
            var type=Class.forName("com.google.gson.Gson");
            var codec=type.getConstructor().newInstance();
            String data=(String)type.getMethod("toJson",Object.class).invoke(codec,c);
            var copy=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(codec,data,Campaign.class);
            ok(copy.career.roads.valid(copy)&&copy.fieldRecord.valid(),"invalid ledger after reread");
            ok(data.equals(type.getMethod("toJson",Object.class).invoke(codec,copy)),"save drift");
            loads++;return copy;
        }catch(ClassNotFoundException missing){return c;}
        catch(ReflectiveOperationException bad){throw new AssertionError(bad);}
    }
    private static void enter(Campaign c,int id){
        var p=Realm.PLACES[id];c.setFoot(p.bx(),p.bz(),true);
        ok(c.here==id,"arrival "+id);
    }
    private static Campaign office(int rank,int completed,int bread){
        var c=Campaign.create(143748);
        enter(c,0);ServiceSteps.enrol(c);
        c.time=8*PER_DAY+80;c.career.rank=rank;c.career.missions=c.career.skirmishes=completed;
        c.career.distinctions=completed/3;c.gold=900;c.cargo[0]=bread;
        for(var s:c.sites)if(s.faction==0)s.stock[0]=12;
        c.paused=true;return c;
    }
    private static int sign(Campaign c,int mode){
        var duty=c.career.roads;
        int attempts=c.career.skirmishes,cash=c.gold,bread=c.cargo[0];
        var q=duty.offer(c,mode);
        ok(q.available()&&q.token()!=0,"no sign "+q);
        String text=duty.introduction(c,duty.offer(c,GRAIN))+duty.briefing(c,q)+duty.description(c,q);
        ok(!text.isBlank()&&duty.offer(c,mode).equals(q)&&duty.phase()==0,"preview mutation");
        c.command("road",mode,q.token());
        int designated=c.career.duty;
        ok(designated>=0&&duty.phase()==mode&&duty.valid(c),"unsigned "+q+" / "+c.message);
        ok(c.parties.get(designated).count==q.foes()&&Career.baseMerit(c,c.parties.get(designated))==q.credit(),"quote mismatch");
        c.command("road",mode,q.token());
        ok(c.career.skirmishes==attempts+1&&designated==c.career.duty&&cash==c.gold&&bread==c.cargo[0],"double issue");
        return duty.destination();
    }
    private static void fight(Campaign c,boolean win){
        int id=c.career.duty;
        c.intercept(id);
        ok(c.encounter==id,"contact "+c.message);
        c.finishBattle(win,new int[4],0,0);
        ok(c.encounter<0&&c.career.duty<0&&c.parties.get(id).count==0,"unsettled "+c.message);
    }
    private static void receive(Campaign c){
        var k=c.career;
        var d=k.roads;
        int target=d.destination(),paid=d.reward(),aid=d.recovery(c);
        var s=c.sites.get(target);
        int army=s.guards(),sold=c.sales,earned=k.merit,influence=k.influence,bread=c.cargo[0];
        int stores=s.stock[0],nerve=c.war.morale(target),cash=s.cash,coins=c.gold;
        var reply=d.receipt(c,false);
        ok(reply.available()&&reply.token()!=0,"failed delivery "+reply);
        c.command("road",DELIVER,reply.token());
        ok(d.phase()==0&&d.valid(c),"failed to close "+c.message);
        has(c.message,ui(16702,"交粮后")+ui(16696,"面包 −5 份"));
        int size=c.chronicle.pages.size();
        c.command("road",DELIVER,reply.token());
        c.command("road",DECLINE,reply.token());
        ok(c.cargo[0]==bread-5&&s.stock[0]==stores+5&&s.cash==cash&&c.gold==coins&&c.sales==sold,"sold ration or doubled bread");
        ok(army==s.guards()&&c.war.morale(target)==nerve+aid,"troop or morale mismatch");
        ok(k.merit==earned+paid&&k.influence==influence+paid&&size==c.chronicle.pages.size(),"reward drift");
    }
    private static void matrix(){
        for(int rank=3;rank<=6;rank++)for(int done:new int[]{6,8})for(boolean victory:new boolean[]{true,false}){
            Campaign c=office(rank,done,20);
            var quote=c.career.roads.offer(c,GRAIN);
            int dest=sign(c,GRAIN);
            ok(!c.career.roads.receipt(c,false).available()&&c.career.roads.phase()==GRAIN,"pre-paid");
            c=read(c);
            int battles=c.roll.battles,merit=c.career.merit,arms=c.roll.sieges;
            int target=c.career.duty;
            c.war.fortify(dest,-16);
            fight(c,victory);
            var d=c.career.roads;
            ok(d.carrying()&&d.phase()==(victory?DELIVER:SALVAGE)&&d.left(c)==PER_DAY,"missing continuation "+c.message);
            has(c.message,(victory?ui(16646,"押粮"):ui(16645,"战败补交"))+ui(16647,"到")+c.sites.get(dest).name);
            ok(d.reward()==(rank>=5?0:victory?quote.extra():1),"wrong delivery credit");
            ok(c.career.merit==merit+(victory?quote.credit():0),"wrong base "+c.career.merit+" quote "+quote);
            ok(c.career.missions==(victory?done+1:done)&&c.roll.battles==battles+1&&c.roll.sieges==arms+(done==8?1:0),"campaign counts");
            c.command("patrol",0,0);
            ok(c.career.duty<0&&c.parties.get(target).count==0&&d.carrying(),"task lost to patrol");
            c=read(c);d=c.career.roads;
            int loaves=c.cargo[0];
            enter(c,dest);c.deliver();
            ok(c.message.equals(c.sites.get(dest).name+(victory?ui(16706,"交"):ui(16705,"补交"))+
                    ui(16707,"面包 ")+5+ui(16708," 份，余 ")+24+ui(16643," 小时")),"arrival caption "+c.message);
            ok(d.carrying()&&c.cargo[0]==loaves,"automatic handover");
            ok(d.recovery(c)==(c.sites.get(dest).guards()>0?3:0),"morale cap");
            receive(c);
            c=read(c);
            ok(c.career.roads.news(c,dest,0).length()>0,"no local memory");
            c.time+=7*PER_DAY;
            ok(c.career.roads.news(c,dest,0).isEmpty(),"lingering memory");
        }
    }
    private static void chain(){
        var c=office(3,2,15);
        ok(!RoadDuty.choices(c)&&!c.career.roads.offer(c,GRAIN).available(),"third order bypassed");
        c.command("patrol",0,0);
        ok(c.career.duty>=0&&c.career.roads.phase()==0,"first three terms changed");
        c=read(c);fight(c,true);
        ok(c.career.missions==3&&c.career.merit==6,"legacy expedition");
        c.time+=PER_DAY;
        var d=c.career.roads;
        ok(RoadDuty.choices(c)&&d.offer(c,FRONT).available(),"no choices on fourth order");
        var old=d.offer(c,GRAIN);
        var site=c.sites.get(old.site());
        site.stock[0]=LOW;
        c.command("road",GRAIN,old.token());
        ok(c.career.duty<0&&d.phase()==0,"stale stores");
        site.stock[0]=12;
        c.cargo[0]=LOAVES+c.dailyFood()-1;
        var denied=d.offer(c,GRAIN);
        ok(!denied.available()&&denied.token()==0&&denied.site()==old.site(),"short order accepted");
        has(d.briefing(c,denied),quote(-46,0));
        c.command("road",GRAIN,old.token());
        ok(c.career.duty<0&&d.phase()==0,"short order replay");
        c.cargo[0]=LOAVES+c.dailyFood();
        int meal=c.cargo[0];
        var first=d.offer(c,FRONT);
        c.command("road",LOCAL,first.token());
        ok(c.career.duty<0&&c.cargo[0]==meal,"wrong mode accepted");
        c.career.rank=5;
        ok(!d.offer(c,FRONT).available()&&d.offer(c,GRAIN).available(),"wrong general options");
        var high=d.offer(c,GRAIN);
        String city=c.sites.get(high.site()).name;
        has(d.introduction(c,high),city(-44,city).replace("{军阶}",c.career.position()));
        has(d.briefing(c,high),respect(city(-45,city)));
        c.career.rank=3;
        var q=d.offer(c,LOCAL);
        ok(q.credit()==3,"local base");
        sign(c,LOCAL);
        c=read(c);
        fight(c,true);
        ok(c.career.merit==9&&c.career.roads.phase()==0,"wrong local terms "+c.career.merit);
        for(int rank=2;rank<=6;rank++)for(int n:new int[]{5,7,20}){
            c=office(rank,n,20);
            c.command("patrol",0,0);
            int reward=c.career.nextExpedition()?(rank<5?5:6):(rank<5?6-rank:5);
            fight(c,true);
            ok(c.career.merit==reward&&c.career.roads.phase()==0,"headless advantage "+rank+"/"+n);
        }
    }
    private static void withdrawal(){
        for(int mode:new int[]{FRONT,GRAIN})for(boolean win:new boolean[]{true,false}){
            Campaign c=office(3,8,24);
            var q=c.career.roads.offer(c,mode);
            int dest=sign(c,mode),id=c.career.duty;
            var p=c.parties.get(id);
            if(mode==FRONT){
                ok(p.hardened&&p.count==q.foes()&&q.foes()>=10,"missing professional unit");
                for(int j=0;j<p.count;j++)ok(Deployment.enemyRole(p,j)==RoadDuty.role(j),"wrong arm "+j);
                ok(Math.abs(RoadDuty.enemy(q)-p.count*Career.columnFactor(p)*Career.EXPEDITION_WEIGHT)<1e-8,"bad forecast");
                ok(RoadDuty.low(q)<RoadDuty.high(q)&&RoadDuty.low(q)>p.count,"invalid professional power");
            }
            int battles=c.roll.battles,orders=c.career.skirmishes,dead=c.roll.cohort.voice;
            c.intercept(id);
            c.finishBattle(false,new int[4],0,0,null,PRESENT,true);
            ok(c.career.duty==id&&c.career.roads.phase()==mode&&c.career.passed(id,p)&&
                c.roll.battles==battles&&c.roll.cohort.voice==dead,"withdrew incorrectly "+c.message);
            has(c.message,ui(16638,"军令仍有效，第 ")+(p.readyAt/PER_DAY+1)+ui(16639," 日到期"));
            if(mode==GRAIN)has(c.message,ui(16640,"。分出胜负后才能交粮"));
            c=read(c);
            int count=c.cargo[0];enter(c,dest);
            var d=c.career.roads;
            ok(!d.receipt(c,false).available()&&d.phase()==mode&&c.cargo[0]==count,"delivery before victory");
            if(mode==GRAIN){
                ok(d.passedBy(c),"missing early-store warning");
                String early=quote(-82,0);
                c.command("road",ASK,d.askToken(c));has(c.message,early);
                c=read(c);d=c.career.roads;
                c.command("road",ASK,d.askToken(c));
                ok(!c.message.contains(early),"repeated early arrival");
            }
            c.command("patrol",0,0);
            ok(c.career.skirmishes==orders&&c.tracking==id,"resumption fabricated new order");
            fight(c,win);c=read(c);d=c.career.roads;
            ok(c.roll.battles==battles+1&&c.roll.sieges==1,"withdrawal counted");
            if(mode==FRONT){
                ok(!d.carrying()&&d.news(c,dest,0).isEmpty()!=win,"lost or false road memory");
                ok(c.career.merit==(win?6:0),"front credit");
            }else{
                ok(d.phase()==(win?DELIVER:SALVAGE),"wrong recovery");
                if(!win)has(c.message,city(-61,c.sites.get(dest).name));
            }
        }
    }
    private static void credit(){
        var c=office(3,6,15);
        int dest=sign(c,GRAIN);enter(c,dest);
        ok(c.sites.get(dest).town,"test needs a town");
        ok(Civic.watchWord(c,dest).equals(Civic.report(c,dest)),"escort called a patrol before battle");
        int baker=0;
        while(baker<10&&Civic.product(dest,baker)!=0)baker++;
        ok(baker<10&&Civic.news(c,dest,baker,0).equals(RoadWords.ROAD_FIRST),"missing baker");
        ok(!Civic.news(c,dest,baker,0).equals(RoadWords.ROAD_FIRST),"repeated bypass");
        c.command("buy",0,2);
        ok(c.career.roads.boughtHere(c)==2,"not tracked before battle "+c.message);
        c=read(c);fight(c,true);enter(c,dest);
        var d=c.career.roads;
        ok(d.boughtHere(c)==2,"local receipt forgotten");
        ok(Civic.watchWord(c,dest).equals(RoadWords.HERE),"escort ignored on delivery");
        c.cargo[0]=5;
        int want=5+c.dailyFood();
        c.command("buy",0,c.dailyFood());
        has(d.deliveryBlock(c),ui(16690,"当地买的不算，"));
        has(d.atStore(c),quote(125,0));
        ok(d.shortfall(c)==LOAVES-3&&c.cargo[0]==want,"local loophole");
        c.command("road",DELIVER,0);ok(d.carrying(),"unsigned deposit");
        c=read(c);d=c.career.roads;
        ok(d.shortfall(c)==LOAVES-3,"read forgave local purchase");
        enter(c,0);c.command("buy",0,d.shortfall(c));enter(c,dest);
        ok(d.shortfall(c)==0,"imported refill denied");
        receive(c);

        c=office(3,6,15);dest=sign(c,GRAIN);fight(c,false);
        enter(c,dest);d=c.career.roads;
        c.cargo[0]=4;
        has(d.atStore(c),quote(-106,0));has(d.deliveryBlock(c),ui(16691,"还须从别处运来 ")+1+ui(16692," 份，余 "));
        c.cargo[0]=5;
        has(d.atStore(c),quote(-107,0));
        has(d.deliveryBlock(c),ui(16694," 份，可在当地买"));
        c.command("buy",0,c.dailyFood());
        ok(d.shortfall(c)==0&&d.boughtHere(c)==c.dailyFood(),"local reserve should be legal");
        c=read(c);receive(c);
        ok(c.cargo[0]==c.dailyFood(),"lost daily reserve");

        c=office(4,6,15);dest=sign(c,GRAIN);enter(c,dest);c.command("buy",0,5);
        ok(c.career.roads.boughtHere(c)==5,"not marked from signing");
        c.command("stop",0,0);
        c.time=(c.day()*PER_DAY)-1;int dayCost=c.dailyFood();
        c.advanceOnFoot();
        ok(c.career.roads.boughtHere(c)==5-dayCost,"ration source");
        c=read(c);
        int award=c.career.merit;
        fight(c,true);
        int expected=c.career.roads.reward();c.career.rank=5;
        ok(expected==3&&c.career.merit==award+2,"pre-promotion rate");
        receive(c);ok(c.career.merit==award+5,"promotion erased original order");
    }
    private static Campaign recovery(boolean win){
        var c=office(3,6,20);sign(c,GRAIN);
        fight(c,win);return read(c);
    }
    private static void deadline(){
        for(boolean victory:new boolean[]{false,true})for(boolean onFoot:new boolean[]{false,true})for(boolean late:new boolean[]{false,true}){
            var c=recovery(victory);var d=c.career.roads;
            int site=d.destination(),bread=c.cargo[0],merit=c.career.merit;
            c.time+=PER_DAY-1;
            enter(c,site);
            for(int i=0;i<(late?2:1);i++){
                int now=c.time;
                if(onFoot)c.advanceOnFoot();
                else{
                    c.command("speed",1,0);c.command("wait",1,0);
                    for(int frame=0;frame<6&&c.time==now;frame++)c.tick();
                    c.command("stop",0,0);
                }
                ok(c.time==now+1,"incorrect clock");
            }
            c=read(c);d=c.career.roads;
            ok(c.cargo[0]==bread&&c.career.merit==merit,"implicit credit on arrival");
            if(!late){
                ok(d.carrying()&&d.left(c)==0,"expired on deadline");
                receive(c);
            }else{
                ok(d.phase()==0&&c.log.stream().anyMatch(s->s.contains(expired(victory))),"missed expiry "+c.log);
                ok(!d.receipt(c,false).available()&&c.career.missions==(victory?7:6),"lost prior rewards");
            }
        }
    }
    private static void losses(){
        for(boolean victory:new boolean[]{false,true}){
            for(int condition=0;condition<3;condition++){
                var c=recovery(victory);var d=c.career.roads;int site=d.destination();
                enter(c,site);
                int token=d.receipt(c,false).token(),bread=c.cargo[0],pay=c.career.merit;
                if(condition==2)c.war.burn(c,site,56);
                else{
                    c.domain.war(0,2,condition==0);
                    c.sites.get(site).faction=2;
                }
                d.tick(c);
                String town=c.sites.get(site).name;
                has(c.message,city(147+condition,town));
                has(c.message,town+(condition==2?ui(16660,"遭焚"):ui(16659,"易主"))+"，"+ui(16661,"送粮作罢，不扣面包，不另罚"));
                c=read(c);c.command("road",DELIVER,token);
                ok(c.cargo[0]==bread&&c.career.merit==pay&&c.career.roads.phase()==0,"voided order paid");
            }
            var c=recovery(victory);var d=c.career.roads;
            int site=d.destination();
            enter(c,site);
            var target=c.sites.get(site);
            int breads=c.cargo[0],gold=c.gold;
            int old=d.receipt(c,false).token();
            c.domain.siege=site;
            d.tick(c);has(c.message,city(150,target.name));
            int before=c.log.size();
            d.tick(c);
            ok(before==c.log.size()&&!d.receipt(c,false).available(),"blockade repeated or pay allowed");
            c.domain.siege=-1;d.tick(c);
            ok(d.carrying()&&c.cargo[0]==breads,"auto surrendered on relief");
            int space=target.space(0);target.stock[0]+=space;
            ok(!d.receipt(c,false).available(),"overflow");
            target.stock[0]-=space-1;
            c.command("road",DELIVER,old);
            ok(d.carrying()&&c.gold==gold&&c.cargo[0]==breads,"stale receipt on new price");
            Arrays.fill(target.watch,0);c.war.fortify(site,-24);
            ok(d.recovery(c)==0,"fed a phantom garrison");
            receive(c);

            c=recovery(victory);d=c.career.roads;
            site=d.destination();c.domain.siege=site;d.tick(c);
            c.time+=PER_DAY+1;d.tick(c);
            has(c.message,expired(victory));
            ok(!d.carrying(),"deadline suspended indefinitely");
        }
        for(int kind:new int[]{FRONT,GRAIN}){
            var c=office(3,6,15);int to=sign(c,kind);
            c.sites.get(to).faction=2;
            c.career.roads.tick(c);
            ok(c.career.duty<0&&c.career.roads.valid(c)&&c.career.merit==0,"unsound cancellation");
            has(c.message,ui(16657,"军令作废，不计失误"));
            c=office(3,6,15);sign(c,kind);
            c.time=c.parties.get(c.career.duty).readyAt;c.career.roads.tick(c);
            has(c.message,ui(16662," 军令过期"));has(c.message,words(kind==FRONT?"斥候":"军需官"));
        }
    }
    private static void close(){
        var c=recovery(false);
        var d=c.career.roads;
        int site=d.destination(),cash=c.gold,loaves=c.cargo[0],earned=c.career.merit;
        int cancel=d.receipt(c,true).token();c.command("road",DECLINE,cancel);
        has(c.message,ui(16695,"不扣面包，不另罚。放弃后不能再交"));int pages=c.chronicle.pages.size();
        c=read(c);c.command("road",DECLINE,cancel);
        ok(c.career.roads.phase()==0&&c.gold==cash&&c.cargo[0]==loaves&&earned==c.career.merit&&
            c.chronicle.pages.size()==pages,"repeat cancellation");
        c.time+=PER_DAY;c.sites.get(site).stock[0]=1;
        for(var s:c.sites)if(c.sites.indexOf(s)!=site)s.stock[0]=LOW;
        ok(!c.career.roads.offer(c,GRAIN).available(),"same day replacement");
        c.time+=6*PER_DAY;
        ok(c.career.roads.offer(c,GRAIN).site()==site,"seven day ban did not end");
        c=recovery(true);d=c.career.roads;
        int who=c.parties.indexOf(lord(c,0));
        var leader=c.parties.get(who);leader.count=20;leader.x=c.x;leader.y=c.y;
        c.command("enrol",who,0);
        ok(c.career.attached==who&&d.carrying(),"attaching lost order");
        var arrival=c.sites.get(d.destination());
        leader.x=arrival.x;leader.y=arrival.y;c.career.follow(c);
        int stock=arrival.stock[0];loaves=c.cargo[0];
        ok(!d.receipt(c,false).available()&&c.here==d.destination(),"delivery while attached");
        c.career.lastDuty=-1;
        ok(!c.career.patrolRoad(c,leader,0)&&d.carrying()&&c.career.duty<0,"overlap with commander patrol");
        c.command("stop",0,0);c.deliver();
        ok(d.carrying()&&loaves==c.cargo[0]&&stock==arrival.stock[0],"delivery on detach");
        int id=d.receipt(c,false).token();
        c.career.resign(c,false,null);
        ok(c.career.realm==FREE&&d.phase()==0&&!c.message.contains(quote(-116,1).replace("{城}",arrival.name)),"resign retained order");
        c.command("road",DELIVER,id);
        ok(loaves==c.cargo[0]&&stock==arrival.stock[0],"receipt after resignation");
    }
    private static void comrades(){
        for(int state:new int[]{Cohort.WOUNDED,Cohort.CAPTURED,Cohort.HOME,Cohort.DEAD}){
            var c=office(3,6,20);int to=sign(c,GRAIN);
            c.roll.cohort.status[0]=state;c.roll.cohort.voice=0;
            fight(c,false);
            has(c.message,ComradeLook.name(1)+"：“");
            ok(!c.message.contains(ComradeLook.name(0)+"：“"),"absent companion spoke");
            enter(c,to);receive(c);
            String acknowledgement=quote(-114,0);
            ok(c.log.stream().anyMatch(s->s.contains(acknowledgement)),"delivery callback missing");
        }
        var c=office(3,6,7);sign(c,GRAIN);
        Arrays.fill(c.roll.cohort.status,Cohort.HOME);fight(c,false);
        has(c.message,words("老卒")+"：“");has(c.message,ui(16648,"，还缺面包 ")+c.career.roads.shortfall(c));
        c=office(3,6,20);sign(c,GRAIN);c.intercept(c.career.duty);
        c.roll.fieldLoss(7);
        c.finishBattle(false,c.troops.clone(),0,0,null,PRESENT,false);
        ok(c.count()==0&&!c.message.contains(words("老卒")+"：“")&&c.career.roads.carrying(),"absent fallback");
        for(boolean lostHere:new boolean[]{false,true})for(int bread:new int[]{7,20}){
            c=office(3,6,bread);int to=sign(c,GRAIN);
            if(lostHere)enter(c,to);
            c.roll.cohort.voice=0;fight(c,false);
            has(c.message,city(lostHere?-61:bread==7?-63:-62,c.sites.get(to).name));
            ok(c.career.roads.shortfall(c)==(bread==7?5+c.dailyFood()-4:0),"wrong total loss shortage");
        }
    }
    /** Positive rows are the initial commission draft. Negative rows are the
     * follow-up brief, which supersedes the former defeat and shortfall lines. */
    private static final class Script {
        final Campaign c;
        final String city;
        final int force;
        final java.util.Set<String> heard=new java.util.HashSet<>();
        Script(Campaign c,String site,int force){
            this.c=c;city=site;this.force=force;
        }
        String at(int row,int item){
            heard.add(row+"/"+item);
            return quote(row,item).replace("{城}",city).replace("{N}",""+force).replace("{敌国}",c.country(2))
                .replace("{军阶}",c.career.position()).replace("{天数}",""+((c.cargo[0]-LOAVES)/c.dailyFood()));
        }
        void say(int row,int index,String who,String line){
            String literal=at(row,index);
            if(row==-45)literal=respect(literal);
            String expected=who==null?literal:words(who)+"：“"+literal+"”";
            ok(expected.equals(line),"quotation "+row+"/"+index+" got "+line+" expected "+expected);
        }
        void say(int row,String who,String line){say(row,0,who,line);}
    }
    private static void manuscript()throws Exception{
        var c=office(3,6,20);
        var duty=c.career.roads;
        var grain=duty.offer(c,GRAIN);
        var front=duty.offer(c,FRONT);
        String city=c.sites.get(grain.site()).name;
        // Each report uses its real destination. The two jobs may lead to
        // different places when market stocks or opposing troops move.
        var text=new Script(c,city,front.foes());
        var scout=new Script(c,c.sites.get(front.site()).name,front.foes());
        String issuer=c.sites.get(c.here).town?"领主使节":"军籍官",runner="传令兵";
        text.say(42,issuer,RoadWords.invitation(c,0,0,city));
        int origin=c.here;
        var other=c.sites.stream().filter(v->v.town!=c.sites.get(origin).town).findFirst().orElseThrow();
        enter(c,c.sites.indexOf(other));
        text.say(42,other.town?"领主使节":"军籍官",RoadWords.invitation(c,0,0,city));
        enter(c,origin);
        c.roll.alias=true;
        text.say(46,issuer,RoadWords.invitation(c,0,RoadWords.FIRST,city));
        text.say(47,issuer,RoadWords.waiting(c,city));
        c.roll.alias=false;c.domain.war(0,2,true);
        scout.say(71,"斥候",RoadWords.report(c,front,0,0,2));
        text.say(86,issuer,RoadWords.signed(c,LOCAL,city,0));
        text.say(89,"军需官",RoadWords.signed(c,GRAIN,city,0));
        for(int turn=0;turn<3;turn++){
            text.say(43+turn,issuer,RoadWords.invitation(c,turn,RoadWords.FIRST,city));
            scout.say(68+turn,"斥候",RoadWords.report(c,front,turn,0,-1));
            text.say(77+turn,"军需官",RoadWords.report(c,grain,turn,0,-1));
            if(turn<2){
                text.say(87+turn,"斥候",RoadWords.signed(c,FRONT,city,turn));
                text.say(133+turn,runner,RoadWords.late(c,city,turn,false,false,false));
                text.say(-132-turn,runner,RoadWords.late(c,city,turn,true,false,false));
            }
            c.roll.cohort.voice=turn;
            String who=ComradeLook.name(turn);
            ok(ComradeLook.present(c,turn),"missing comrade "+turn);
            for(int branch=0;branch<3;branch++){
                c.roll.cohort.voice=turn;
                text.say(102+branch,turn,who,RoadWords.result(c,branch==2?GRAIN:FRONT,city,branch!=1));
            }
            for(int branch=0;branch<4;branch++){
                c.roll.cohort.voice=turn;
                text.say(-60-branch,turn,who,RoadWords.defeated(c,city,branch==0,branch==1,branch==2));
            }
            for(int slot=0;slot<2;slot++){
                boolean town=slot==1;
                String clerk=town?"面包师":"管仓的";
                text.say(118+turn,slot,clerk,RoadWords.receive(c,town,turn,false));
                c.roll.cohort.voice=turn;
                var reply=RoadWords.receive(c,town,turn,true).split("\n");
                ok(reply.length==2,"missing relief response");
                text.say(-98-turn%2,slot,clerk,reply[0]);text.say(-112-turn,who,reply[1]);
                c.roll.cohort.voice=turn;
                var loss=RoadWords.gone(c,city,true,slot==0,false,town).split("\n");
                ok(loss.length==2,"missing loss reply");
                text.say(147+slot,runner,loss[0]);text.say(town?157+turn:-141-turn,who,loss[1]);
            }
        }
        var fld=MusterRoll.class.getDeclaredField("outcome");fld.setAccessible(true);
        ((int[])fld.get(c.roll))[MusterRoll.ACCOUNT-MusterRoll.SERVICE]=2;c.roll.ration=true;
        text.say(80,"军需官",RoadWords.report(c,grain,0,0,-1));
        text.say(77,"军需官",RoadWords.report(c,grain,0,RoadWords.GHOST,-1));
        c.tales.companion=4;
        var plan=RoadWords.signed(c,GRAIN,city,0).split("\n");
        ok(plan.length==2,"missing ration count");text.say(95,Stories.name(4),plan[1]);
        c.stories.appoint(4);
        var assigned=RoadWords.signed(c,GRAIN,city,0).split("\n");
        ok(assigned.length==2,"appointed quartermaster");
        text.say(89,"营中军需官",assigned[0]);text.say(95,Stories.name(4),assigned[1]);
        c.tales.companion=-1;
        text.say(125,"管仓的",RoadWords.reject(false,true,false));
        text.say(-106,"管仓的",RoadWords.reject(false,false,false));
        text.say(-107,"面包师",RoadWords.reject(true,false,true));
        text.say(135,"军需官",RoadWords.noContact(c,GRAIN,city));
        text.say(136,"斥候",RoadWords.noContact(c,FRONT,city));
        text.say(146,runner,RoadWords.gone(c,city,false,true,false,false));
        text.say(149,runner,RoadWords.gone(c,city,true,false,true,false));
        text.say(150,"斥候",RoadWords.waitOutside(c,city));
        text.say(165,null,RoadWords.WATCH.replace("{城}",city));
        text.say(166,null,RoadWords.ROAD);text.say(167,null,RoadWords.LOAVES_IN);
        text.say(-82,"面包师",RoadWords.early(true));
        text.say(-116,1,runner,RoadWords.decline(c,city));
        text.say(-123,null,RoadWords.HERE);text.say(-124,1,null,RoadWords.RETURNED);
        text.say(-134,"管仓的",RoadWords.late(c,city,0,true,true,false));
        Arrays.fill(c.roll.cohort.status,Cohort.HOME);
        for(int i=0;i<3;i++)text.say(-70-i,"老卒",RoadWords.defeated(c,city,false,i==0,i==1));
        c.cargo[0]=0;
        var shortLoad=duty.offer(c,GRAIN);
        ok(!shortLoad.available(),"signed without bread");
        text.say(-46,"军需官",RoadWords.report(c,shortLoad,0,0,-1));
        c.career.rank=5;c.cargo[0]=20;
        text.say(-44,issuer,RoadWords.invitation(c,0,0,city));
        text.say(-45,"军需官",RoadWords.report(c,grain,0,0,-1));
        text.heard.addAll(scout.heard);
        lines=text.heard.size();
        ok(lines==87,"incomplete order manuscripts: "+lines);
        signed.complete("RoadWords");
    }
    private static void legacy()throws Exception{
        // An old active patrol has no commission at all. Its base reward is
        // still the one offered at the time, even if a new one would pay less.
        for(boolean expedition:new boolean[]{false,true}){
            Campaign c=office(3,expedition?8:6,20);
            c.command("patrol",0,0);
            int id=c.career.duty;
            ok(id>=0&&c.career.roads.phase()==LOCAL,"legacy fixture");
            try{
                var type=Class.forName("com.google.gson.Gson");
                var codec=type.getConstructor().newInstance();
                var json=Class.forName("com.google.gson.JsonObject");
                String data=(String)type.getMethod("toJson",Object.class).invoke(codec,c);
                Object save=type.getMethod("fromJson",String.class,Class.class).invoke(codec,data,json);
                Object career=json.getMethod("getAsJsonObject",String.class).invoke(save,"career");
                ok(json.getMethod("remove",String.class).invoke(career,"roads")!=null,"missing account fixture");
                String legacy=save.toString().replace("\"hardened\":false,","").replace(",\"hardened\":false","");
                c=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(codec,legacy,Campaign.class);
                loads++;
            }catch(ClassNotFoundException noGson){c.career.roads=new RoadDuty();}
            ok(c.career.duty==id&&c.career.roads.valid(c)&&!c.parties.get(id).hardened,"legacy ticket");
            c=read(c);fight(c,true);
            ok(c.career.merit==(expedition?6:5)&&!c.career.roads.carrying(),"legacy duty repriced");
        }
        var c=office(4,7,16);
        sign(c,FRONT);
        var d=c.career.roads;
        for(String field:new String[]{"kind","revision","line","told","local","notice","to","realm","merit","due"}){
            var member=RoadDuty.class.getDeclaredField(field);member.setAccessible(true);
            int old=member.getInt(d);member.setInt(d,-1);
            ok(!d.valid(c),"unsupported "+field);member.setInt(d,old);
        }
        for(String field:new String[]{"frontUntil","grainUntil","reopen"}){
            var member=RoadDuty.class.getDeclaredField(field);member.setAccessible(true);
            int[] snapshot=(int[])member.get(d);
            member.set(d,null);ok(!d.valid(c),"missing "+field);
            member.set(d,new int[2]);ok(!d.valid(c),"short "+field);
            member.set(d,snapshot);int old=snapshot[0];
            snapshot[0]=Integer.MIN_VALUE;ok(!d.valid(c),"time overflow "+field);snapshot[0]=old;
        }
        ok(d.valid(c),"valid ticket rejected");
        var group=c.parties.get(c.career.duty);group.hardened=false;
        ok(!d.valid(c),"ordinary party on hardened order");
        group.hardened=true;ok(d.valid(c),"restored party rejected");
    }
    private static void moraleBounds(){
        for(int existing:new int[]{28,59,60,75})for(boolean occupied:new boolean[]{false,true}){
            var c=recovery(true);
            var d=c.career.roads;
            int site=d.destination();
            var s=c.sites.get(site);
            enter(c,site);Arrays.fill(s.watch,0);
            if(occupied)s.watch[0]=1;
            c.war.fortify(site,existing-c.war.morale(site));
            int gain=d.recovery(c);
            ok(gain==(occupied?Math.min(3,Math.max(0,60-existing)):0),"defence cap or vanished unit");
            if(gain>0){
                int stale=d.receipt(c,false).token(),cargo=c.cargo[0];
                s.watch[0]=0;c.command("road",DELIVER,stale);
                ok(d.carrying()&&c.cargo[0]==cargo&&c.war.morale(site)==existing,"stale garrison quote");
                s.watch[0]=1;
            }
            receive(c);
            ok(c.war.morale(site)==existing+gain&&s.guards()==(occupied?1:0),"invented guard");
        }
    }
    public static void main(String[] args)throws Exception{
        editions(args);
        matrix();
        chain();withdrawal();credit();
        deadline();losses();close();comrades();
        manuscript();
        legacy();
        moraleBounds();
        System.out.println("ROAD_DUTY_CHECKS_OK assertions="+checks+" loads="+loads+" manuscript="+lines);
    }
}
