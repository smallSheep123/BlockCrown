package cn.blockcrown.sim;

import java.util.*;
import static cn.blockcrown.sim.FrontEvents.*;
import static cn.blockcrown.sim.WarCouncil.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Campaign.PER_DAY;

/** Player-facing evidence of the weekly plans and four live fronts.
 * An event only speaks after it resolves, and a treaty ends its story. */
public final class WarVoicesChecks {
    private static final SignedEdition SIGNED=SignedEdition.read("WarVoices");
    private static String news(String prior){return SIGNED.text("WarVoices",prior);}
    private static String march(Campaign c,int side,int place,int day,String prior){
        return news(prior).replace("{国}",c.country(side)).replace("{敌}",c.country(c.sites.get(place).faction))
            .replace("{城}",Folio.site(c,place))+"第 "+day+news(" 天出发。");
    }
    private WarVoicesChecks(){}
    static int checks,loads;
    private static void ok(boolean yes,String message){checks++;if(!yes)throw new AssertionError(message);}
    private static Campaign load(Campaign c)throws Exception{
        Campaign d=CampaignCouncilChecks.reload(c);
        if(c!=d)loads++;
        return d;
    }
    private static void go(Campaign c,int id){
        var p=Realm.PLACES[id];c.setFoot(p.bx(),p.bz(),true);
        ok(c.here==id,"destination "+id);
    }
    private static List<Council.Entry> inbox(Campaign c){
        List<Council.Entry> mail=new ArrayList<>();
        c.compact.bulletins.list(c,mail);
        return mail;
    }
    private static String report(Campaign c,int side){
        return String.join(" ",Council.page(c,Statecraft.FIRST+side).lines());
    }
    private static void monarchs()throws Exception{
        Set<String> letters=new HashSet<>(),statements=new HashSet<>();
        for(int side=0;side<CROWN;side++){
            Campaign c=Campaign.create(143748);
            var n=c.war.nations[side];int hero=n.ruler,cap=WarRoutes.capital(c,side);
            int enemy=Integer.numberOfTrailingZeros(c.domain.enemies[side]);
            int dest=WarRoutes.capital(c,enemy);
            c.career.realm=side;
            go(c,dest);
            for(int k:new int[]{HOLD,REST,PEACE,RAID}){
                n.policy=k;n.raid=k==RAID?dest:-1;
                c.career.rank=1;
                ok(WarVoices.say(c,side,cap).isEmpty()&&!report(c,side).contains("：“"),"private order "+side);
                c.career.rank=3;
                String said=WarVoices.say(c,side,cap);
                ok(said.startsWith(LORDS[hero]+"：“")&&!said.contains("{")&&statements.add(said),"distinct "+said);
                if(k==RAID)ok(said.contains(c.sites.get(dest).name),"real target");
                ok(report(c,side).startsWith(said)&&report(load(c),side).startsWith(said),"missing speaker "+said);
            }
            n.policy=HOLD;
            c.career.realm=FREE;c.career.rank=0;go(c,cap);
            ok(!WarVoices.say(c,side,cap).isBlank(),"capital visit");
            c.career.realm=enemy;c.career.rank=3;
            ok(WarVoices.say(c,side,cap).isEmpty(),"hostile court");
            String letter=WarVoices.letter(c,side,0);
            ok(letters.add(letter)&&letter.contains("青禾村")&&letter.contains(LORDS[hero]),"old ruler "+letter);
            c.compact.detain(c,hero,enemy,5);
            ok(!WarVoices.letter(c,side,0).contains(LORDS[hero])&&WarVoices.say(c,side,cap).isEmpty(),"captive "+hero);
        }
        var c=Campaign.create(143748);
        c.career.realm=1;c.career.rank=3;c.sites.get(17).faction=3;
        var ruler=c.war.nations[1];ruler.policy=HOLD;
        ok(report(c,1).startsWith(LORDS[3]+"：“"+news("先守着手里这几处。关都丢了，还往哪儿跑。")+"”"),"lost pass");
        ruler.policy=PEACE;
        String held=news("去问问他们还想不想打。不想打，我把门开条缝。");
        String lost=news("去问问他们还想不想打。不想打，就坐下说。");
        ok(!report(c,1).contains(held)&&report(c,1).startsWith(LORDS[3]+"：“"+lost+"”"),"lost gate");
        c.sites.get(17).faction=1;
        ok(report(c,1).startsWith(LORDS[3]+"：“"+held+"”")&&!report(c,1).contains(lost),"recovered gate");
        c.war.nations[5].ruler=-1;
        ok(WarVoices.letter(c,5,1).startsWith(news("行会来信：你带走的地，我们一笔笔都记着。先还地，再谈别的。")),"interregnum");
    }
    private static void routes(){
        var c=Campaign.create(143748);
        int id=9;
        var a=c.war.nations[0];var b=c.war.nations[2];
        a.exile=c.day()+112;
        ok(WarVoices.march(c,0,id,false,8).equals(march(c,0,id,8,"{国}剩下的人马聚到了一块儿，要去拿回{城}。没有粮仓，口粮都背在身上。")),"march in exile");
        a.exile=0;c.sites.get(0).faction=2;
        ok(WarVoices.march(c,0,0,false,8).equals(march(c,0,0,8,"{国}在点兵，要去把{城}拿回来。那儿原先就是他们的。")),"ours");
        ok(WarVoices.march(c,7,40,false,8).equals(march(c,7,40,8,"枫原在点兵，要去赭岩驿。井在那儿，牲口等不得。")),"water before hides");
        c.war.claim(0,2,id);
        ok(WarVoices.march(c,0,id,false,8).equals(march(c,0,id,8,"{国}在点兵，还是要去{城}。两国打起来就为了这儿，谁也不肯先松手。")),"war goal");
        b.food=59;
        ok(WarVoices.march(c,0,id,true,9).equals(march(c,0,id,9,"{敌}存粮不多了。{国}在凑人，要去{城}截粮车。")),"food");
        b.food=60;
        ok(WarVoices.march(c,0,id,true,9).equals(march(c,0,id,9,"{国}在凑人，要去{城}截粮车。赶车的听说了，都在打听别的路。")),"adequate food");
        for(int side=0;side<8;side++)for(int place=0;place<c.sites.size();place++){
            if(c.sites.get(place).faction==side)continue;
            String text=WarVoices.march(c,side,place,false,142);
            ok(!text.contains("{")&&text.contains(c.sites.get(place).name)&&text.endsWith(142+news(" 天出发。")),text);
        }
        var p=c.parties.stream().filter(x->x.kind==NOBLE&&x.faction==0).findFirst().orElseThrow();
        Set<String> voices=new HashSet<>();
        for(int[] move:new int[][]{{Strategy.MUSTER,-1},{Strategy.RAID,9},{Strategy.STORM,16},{Strategy.STORM,10}}){
            p.intent=move[0];p.destination=move[1];
            c.career.realm=1;
            ok(!Strategy.spokenReason(c,p)&&Strategy.reason(c,p).contains("兵力比"),"foreign commander");
            c.career.realm=0;
            String line=Strategy.reason(c,p);
            ok(Strategy.spokenReason(c,p)&&!line.contains("兵力比")&&voices.add(line)&&
                Strategy.figures(c,p).contains("兵力比"),"command "+line);
        }
        p.camp=9;
        ok(!Strategy.spokenReason(c,p)&&Strategy.figures(c,p).isEmpty(),"siege timers");
    }
    private static void outcomes()throws Exception{
        Campaign c=Campaign.create(143748);
        c.time+=9*PER_DAY;
        Set<String> memories=new HashSet<>(),pacts=new HashSet<>();
        for(int[] row:new int[][]{
            {A1,1,2,3,4,5},
            {A2,1,3,7,8},
            {A3,1,3,5,6,7},
            {B1,1,2,3,5,6},
            {B2,1,4,5,7},
            {C1,2,3,5},
            {C2,1,2,3,4,5,6,8,9},
            {C3,5,6},
            {D1,1,2,3,4},
            {D2,1,4,6,7,10,9}
        }){
            int node=row[0],f=node/4,west=Council.CAPITAL[FrontTreaties.a(f)],east=Council.CAPITAL[FrontTreaties.b(f)];
            var event=new FrontEvents.Event();
            c.fronts.events[node]=event;event.site=5;event.day=1;event.until=8;event.edition=1;
            event.result=row[1];
            ok(WarVoices.street(c,west,3).isBlank(),"premature result");
            event.closed=c.day();
            for(int i=1;i<row.length;i++){
                event.result=row[i];
                String text=WarVoices.street(c,west,3);
                ok(!text.isBlank()&&text.equals(WarVoices.street(c,east,3))&&
                    text.equals(WarVoices.street(c,5,3)),node+"/"+row[i]+" not heard");
                ok(WarVoices.street(c,west,2).isEmpty()&&
                    WarVoices.street(c,Council.CAPITAL[FrontTreaties.a((f+1)%4)],3).isEmpty(),"someone else's story");
                memories.add(text);
            }
            if(node==D1){
                c.domain.war(6,7,false);ok(WarVoices.street(c,west,3).isEmpty(),"peaceful saddle");
                c.domain.war(6,7,true);
            }
            int previous=c.time;
            c.time+=27*PER_DAY;
            ok(!WarVoices.street(c,west,3).isEmpty(),"cut short");
            c.time+=PER_DAY;
            ok(WarVoices.street(c,west,3).isEmpty(),"too old");
            c.time=previous;c.fronts.events[node]=null;
        }
        ok(memories.size()==43,"missing street voices "+memories.size());
        for(int f=0;f<4;f++){
            int id=FrontTreaties.land(f);
            var event=c.fronts.events[f*4]=new FrontEvents.Event();
            event.site=id;event.closed=c.day();event.result=2;
            String was=WarVoices.street(c,id,3);
            ok(!was.isBlank(),"missing prior result");
            var deal=c.fronts.deals[f];deal.day=c.day();
            for(int j=1;j<=3;j++){
                deal.term=j;String pact=WarVoices.street(c,id,3);
                ok(!pact.isBlank()&&pacts.add(pact)&&!pact.equals(was),"pact "+f+" / "+pact);
            }
            c.time+=28*PER_DAY;event.closed=c.day();
            ok(WarVoices.street(c,id,3).isEmpty(),"obsolete rumour returned");
        }
        for(boolean act:new boolean[]{true,false}){
            c=Campaign.create(143748);
            for(var p:c.parties)p.readyAt=1000*PER_DAY;
            go(c,9);c.time+=7*PER_DAY;c.fronts.week(c);
            if(act){
                var o=CampaignCouncilChecks.option(c,FrontEvents.BASE+A1,1);
                ok(o!=null&&o.available(),"hand in sample");
                c.command("council",FrontEvents.BASE+A1,o.packet());
            }else{
                c.time+=7*PER_DAY;c.fronts.expire(c);
            }
            c=load(c);
            ok(Civic.news(c,9,3,1).contains(news(act?"听说芮娜拿着那袋沙，挨个问是谁装的。粮站的人走路都贴着墙。":
                "倒在界碑那儿的沙，孩子们拿去堆房子了。大人看着都不吭声。")),"sample "+Civic.news(c,9,3,1));
        }
    }
    private static void reports()throws Exception{
        Campaign c=Campaign.create(7081);go(c,0);
        var n=c.war.nations[0];
        n.policy=REST;
        WarVoices.change(c,0,2,1,PEACE);
        ok(n.reportDay==0,"first week");
        c.time+=7*PER_DAY;
        WarVoices.change(c,0,2,1,REST);
        ok(n.reportDay==0,"no change");
        n.policy=HOLD;n.restUntil=c.day()+1;
        WarVoices.change(c,0,2,1,REST);
        ok(n.reportDay==0,"reorganization");
        n.restUntil=0;c.domain.siege=1;WarVoices.change(c,0,2,1,REST);
        ok(n.reportDay==0,"capital under siege");
        c.domain.siege=-1;
        WarVoices.change(c,0,2,1,REST);
        int size=inbox(c).size();
        ok(n.reportDay==8&&size>0,"all clear");
        c=load(c);n=c.war.nations[0];n.policy=PEACE;n.food=15;
        c.time+=13*PER_DAY;WarVoices.change(c,0,2,1,HOLD);
        ok(n.reportDay==8&&inbox(c).size()==size,"duplicate after reload");
        c.time+=PER_DAY;WarVoices.change(c,0,2,1,HOLD);
        ok(n.reportDay==22&&inbox(c).size()==size+1&&
           c.compact.bulletins.latest(c,0).contains(news("{国}不想打了，在托人打听{敌}的口风。粮仓扫一遍，也扫不出几袋了。")
                .replace("{国}",c.country(0)).replace("{敌}",c.country(2))),"famine peace");
        n.reportDay=c.day()+1;
        ok(!c.war.valid(c),"future report");
        c=Campaign.create(7081);c.command("speed",4,0);
        c.gold=500;c.cargo[0]=c.capacity();
        Set<Integer> departures=new HashSet<>(),policy=new HashSet<>(),distant=new HashSet<>();
        for(int i=0;i<21;i++){
            int start=c.time;
            c.command("wait",24,0);
            for(int k=0;!c.paused&&k<1000;k++)c.tick();
            ok(c.paused&&c.encounter<0&&c.time==start+PER_DAY,"clock "+i);
            for(var e:inbox(c)){
                String[] lines=Council.page(c,e.id()).lines();
                if(e.title().equals("集结")){
                    ok(lines[0].endsWith(news(" 天出发。"))&&!lines[0].contains(" · "),"unexplained march "+lines[0]);
                    departures.add(e.id());
                    if(lines[lines.length-1].startsWith("驿报于"))distant.add(e.id());
                }else if(e.title().endsWith("休整")||e.title().endsWith("想停战")||e.title().endsWith("收兵"))policy.add(e.id());
            }
        }
        ok(!departures.isEmpty()&&!policy.isEmpty()&&!distant.isEmpty(),
            "idle 21 days departures="+departures+" policy="+policy+" foreign="+distant);
        System.out.println("WAR_NEWS days=21 marches="+departures.size()+" changed="+policy.size()+" delayed="+distant.size());
    }
    public static void main(String[] args)throws Exception{
        routes();monarchs();outcomes();reports();
        System.out.printf("WAR_VOICES_OK checks=%d loads=%d monarchs=8 councils=32 memories=43 treaties=12%n",checks,loads);
    }
}
