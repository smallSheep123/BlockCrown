package cn.blockcrown.sim;

import java.util.*;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Relations.GATES;
import static cn.blockcrown.sim.Dispatches.Entry.*;

/** Reports are evidence of witnessed actions. Visit a real gate with the
 * same signed reply used by the client, then ask the next garrison. */
public final class DispatchesChecks {
    private static int checks,loads;
    private static void ok(boolean yes,String message){checks++;if(!yes)throw new AssertionError(message);}
    private static Campaign fresh(){
        Campaign c=Campaign.create(143748);
        c.career.realm=CROWN;c.career.rank=7;c.time+=10*PER_DAY;
        c.gold=1000;c.troops=new int[]{21,0,0,0};c.renown=55;
        c.sites.get(0).faction=CROWN;c.sites.get(0).lord=HOLDER;
        c.domain.war(CROWN,2,true);
        return c;
    }
    private static Campaign load(Campaign c)throws Exception{
        var d=CampaignCouncilChecks.reload(c);
        ok(d.relations.valid(d)&&d.compact.bulletins.valid(d),"history");
        if(c!=d)loads++;return d;
    }
    private static void invest(Campaign c,int id){
        var t=Realm.PLACES[id];var s=c.sites.get(id);
        s.stock[0]=0;s.watch=new int[]{5,0,0,0};
        c.setFoot(t.bx(),t.bz(),true);c.command("invest",0,0);
        ok(c.domain.siege==id,"siege "+id+" "+c.message);
        c.domain.invested=c.time-7*PER_DAY;
    }
    private static void choose(Campaign c,int page,int action){
        var o=CampaignCouncilChecks.option(c,page,action);
        ok(o!=null&&o.available(),"unavailable "+page+"."+action+" "+o);
        c.command("council",page,o.packet());
    }
    private static List<Council.Entry> mail(Campaign c){
        List<Council.Entry> entries=new ArrayList<>();c.compact.bulletins.list(c,entries);return entries;
    }
    private static String read(Campaign c){
        StringJoiner text=new StringJoiner(" / ");
        for(var entry:mail(c))text.add(entry.title()+" "+String.join(" ",Council.page(c,entry.id()).lines()));
        return text.toString();
    }
    static void reports()throws Exception{
        for(int site:new int[]{8,9})for(var cause:Dispatches.Entry.values()){
            var c=fresh();boolean town=c.sites.get(site).town;
            c.domain.conquer(c,site,CROWN,HOLDER,3,cause);
            String news=read(load(c));
            String need=switch(cause){
                case TERMS->town?"守军自己开了门":"守军没有再打";
                case VACANT->"没人守了";
                case YIELDED->town?"背着铺盖":"塞了两块饼";
                case STARVED->town?"粮吃完":"守军没有再打";
                default->town?"断木头":"村里人站在门口";
            };
            ok(news.contains(need)&&!news.contains("{")&&(cause==ASSAULT||!news.contains("攻进")),"report "+cause+" "+news);
            c.domain.conquer(c,site,2,5,3,cause);
            ok(read(c).contains("收复"+c.sites.get(site).name),"homecoming");
        }
        for(int site:new int[]{8,9}){
            var c=fresh();invest(c,site);c.sites.get(site).watch=new int[4];
            c.command("storm",0,0);
            String news=read(load(c));
            ok(news.contains("没人守了")&&!news.contains("断木头")&&c.battles==0,"empty gate "+news);
            c=fresh();
            c.career.realm=2;
            Dispatches.of(c).repulsed(c,site,0);
            ok(read(c).contains(c.sites.get(site).town?"守住了":"篱笆"),"repulse");
        }
    }
    static void promise()throws Exception{
        var c=fresh();
        invest(c,8);choose(c,GATES,2);
        int word=c.honour.value(c,Honour.WORD);
        ok(c.relations.gates.promised(c,8),"missing oath");
        int worker=Math.floorMod(1-8-c.day(),3);
        ok(Dispatches.of(c).street(c,8,worker).equals(CampaignVoices.KEPT),"lost goose during protection");
        c=load(c);
        choose(c,508,1);int gold=c.gold;
        c.time+=55*PER_DAY;c.relations.gates.day(c);
        ok(c.honour.value(c,Honour.WORD)==word&&c.relations.gates.promised(c,8),"early credit");
        c.time+=PER_DAY;c.relations.gates.day(c);c=load(c);c.relations.gates.day(c);
        ok(c.honour.value(c,Honour.WORD)==word+1&&!c.relations.gates.promised(c,8)&&gold==c.gold,"once per pledge");
        c=fresh();invest(c,8);choose(c,GATES,1);
        ok(c.relations.gates.rumour(c,2)==5&&c.relations.gates.rumour(c,1)==0,"released troops");
        c=load(c);invest(c,9);
        String text=CampaignCouncilChecks.lines(c,GATES);
        ok(text.contains(c.sites.get(8).name)&&text.contains("劝降值 +5 点"),"gate remembers "+text);
        choose(c,GATES,2);choose(c,509,2);c=load(c);
        ok(c.relations.gates.rumour(c,2)==-10,"broken word outranks safe conduct");
        invest(c,16);
        text=CampaignCouncilChecks.lines(c,GATES);
        ok(text.contains(c.sites.get(9).name)&&text.contains("劝降值 −10 点"),"prior breach "+text);
        int score=c.relations.gates.score(c,16);
        var stale=CampaignCouncilChecks.option(c,GATES,2);
        c.honour.mark(c,Honour.WORD,-5,"test");
        var now=CampaignCouncilChecks.option(c,GATES,2);
        ok(now.hint().contains("劝降值 "+score+" 点")&&now.hint().contains(score<50?"还差 "+(50-score)+" 点":"已达 50 点")&&!now.equals(stale),"diminished credit");
        c.command("council",GATES,stale.packet());
        ok(c.domain.siege==16,"signature before oath changed");
        choose(c,GATES,2);
        ok(read(c).contains("有几句算数"),"distrust response");
        c.time+=111*PER_DAY;ok(c.relations.gates.rumour(c,2)==-10,"early expiry");
        c.time+=PER_DAY;ok(c.relations.gates.rumour(c,2)==0,"late expiry");
        c=fresh();invest(c,8);choose(c,GATES,1);c.time+=56*PER_DAY;
        ok(c.relations.gates.rumour(c,2)==0,"safe conduct expiry");
    }
    static void vacant()throws Exception{
        for(int site:new int[]{8,9}){
            var c=fresh();invest(c,site);
            Site s=c.sites.get(site);boolean town=s.town;
            c.time+=6*PER_HOUR;
            var day=CampaignCouncilChecks.option(c,GATES,3);
            ok(day.label().contains(town?"天黑前开门":"天黑前放下兵器"),"day offer "+day);
            c.time+=9*PER_HOUR;
            var night=CampaignCouncilChecks.option(c,GATES,3);
            ok(night.label().contains(town?"天亮前开门":"天亮前放下兵器")&&night.packet()!=day.packet(),"night offer "+night);
            c.command("council",GATES,day.packet());
            ok(c.domain.siege==site,"proposal crossed sunset");
            s.watch=new int[4];c=load(c);
            int merit=c.career.merit,renown=c.renown;
            var view=Council.page(c,GATES);
            ok(view.options().length==3,"three alternatives");
            for(var option:view.options()){
                ok(!option.available()&&option.blocked().contains(town?"城头没人":"村口没人"),"silent sentry "+option);
                c.command("council",GATES,option.packet());
            }
            c.command("council",GATES,night.packet());
            c.relations.gates.choose(c,3);
            ok(c.domain.siege==site&&merit==c.career.merit&&renown==c.renown&&c.battles==0,"empty parley reward");
            c.command("storm",0,0);
            c=load(c);
            var log=c.chronicle.pages.get(0);
            ok(log.title.equals("进驻"+s.name)&&log.detail.contains(town?"进了城":"进了村"),"wrong yearbook "+log.title);
        }
    }
    static void memory()throws Exception{
        for(boolean yield:new boolean[]{false,true}){
            Campaign c=fresh();c.career.realm=0;c.career.rank=5;
            var p=lord(c,4);Site s=c.sites.get(1);
            p.camp=1;p.x=s.x;p.y=s.y;p.count=16;
            c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
            s.watch=new int[]{5,1,1,2};s.lord=HOLDER;c.domain.war(0,2,true);c.war.besieged(c,1,2);
            c.command("relieve",1,0);ok(c.defence()==1,"defence");
            if(yield){
                choose(c,Relations.RAMPART,4);
                ok(read(c).contains("君主来信")&&read(c).contains("铺盖"),"voluntary evacuation");
            }else{
                c.finishBattle(false,new int[4],1,-1,new WallReport(new int[4],4,2,false),null,true);
                ok(s.faction==0&&s.guards()>0,"retreat lost town");
                c.domain.conquer(c,1,2,p.hero,2);
            }
            c.domain.conquer(c,1,0,HOLDER,2);
            String heard=Dispatches.of(c).street(c,1,0);
            ok(heard.equals(LandingWords.RETURNING[4])==yield&&!heard.equals(LandingWords.RETURNING[3]),"false fall "+heard);
            c=load(c);c.time+=7*PER_DAY;
            ok(!Dispatches.of(c).street(c,1,0).equals(heard),"rumour did not expire");
        }
    }
    static void letters()throws Exception{
        var c=Campaign.create(143748);c.career.realm=FREE;c.here=-1;c.x=c.y=0;
        var board=c.compact.bulletins;var p=lord(c,0);var q=lord(c,2);
        p.x=60;p.y=60;q.x=60;q.y=60;
        Dispatches.of(c).battle(c,p,q,7);
        Dispatches.of(c).battle(c,p,q,12);
        Dispatches.of(c).battle(c,q,p,15);
        ok(!read(c).contains("野外交战"),"instant gossip");
        c.time+=4*PER_DAY;c=load(c);
        ok(!read(c).contains("野外交战"),"far news too early");
        c.time+=PER_DAY;
        ok(mail(c).stream().filter(e->e.title().equals("野外交战")).count()==1&&read(c).contains(LORDS[0]),"same lane duplicates");
        c.time+=2*PER_DAY;c.career.realm=0;
        Dispatches.of(c).battle(c,lord(c,2),lord(c,0),8);
        ok(mail(c).stream().filter(e->e.title().equals("野外交战")).count()==2,"pair cooldown");
        c=Campaign.create(143748);c.career.realm=0;board=c.compact.bulletins;
        for(int i=0;i<48;i++)board.post(c,0,1,"private"+i,"message");
        for(int i=0;i<60;i++)board.post(c,0,1,"common"+i,"message",2,true,true);
        ok(mail(c).size()==48&&mail(c).stream().noneMatch(e->e.title().startsWith("common")),"ordinary displaced personal");
        board.post(c,0,1,"private48","new");
        ok(mail(c).size()==48&&mail(c).stream().noneMatch(e->e.title().equals("private0")),"retention");
        load(c);
    }
    public static void main(String[] args)throws Exception{
        reports();promise();vacant();memory();letters();
        System.out.println("DISPATCHES_OK checks="+checks+" saves="+loads+" methods=5 towns=true villages=true");
    }
}
