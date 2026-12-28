package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Tales.*;

/** Personal ties are attached to a person, never to the colour of a flag. */
public final class Audience {
    public static final int SUPPLY=1,ASSIST=2,SWEAR=3,DISCUSS=4,APOLOGY=5;
    private static final String[] ADVICE={
        "当年我执意把旗插到断桥对岸，领着人蹚着急水抢过去了。那名旗手差点没爬上来，旗杆也折了半截，可对岸的人到底没敢再往前压。",
        "有一回，底下人报上来说只死了三个。我去村里送抚恤，才知道那是三家的当家人。如今的名单我都自己看。",
        "你在看我的眼罩？码头上挨的刀，为了一袋盐。那混账少给我秤，还先动手。",
        "我是在关口长大的。夜里谁从门外过，我听脚步就知道，脸反倒常常记不住。",
        "这顶鹿角冠沉得很，戴久了脖子发酸，平常我不爱顶着它出门。林子边上那些人家认得我的脸，不用靠这副行头认人。",
        "这道疤是在林子里落下的。我追一头鹿追红了眼，一脚踩进了别人挖的陷坑。",
        "要攻城，不妨先找城外的铸钟匠问问。他们给钟楼运过石料，哪段旧墙是实砌的、哪段是填的碎石，心里多少有数。",
        "听说有人拿我的狮子纹章吓唬小孩。真要说怕，该怕的是粮草见底的日子；上个月我为了两袋马料，连银扣都当了。",
        "我们山上夜里点三堆火。要是只看见两堆，别等我下令，先上去找看第三堆的人。",
        "有年冬夜我认错了一颗星，带着整队人多走了半宿。第二天，军医锯了好些脚趾。",
        "新来的船长总嫌我不放他们出港。帆还破着呢，出去做什么？先补好再来跟我吵。",
        "我这方印是个烧窑的替我刻的。他不要钱，只要我答应，孩子上工以前得先学会写自己的名字。我答应了。",
        "想打一座有井的城，你得先备下两座城喝的水。这话是个老兵告诉我的，那时我还笑他啰唆。",
        "东门外早上有片阴凉，来请愿的人都在那儿等。你要是来，也走东门，别在太阳底下傻站着。",
        "我的人散在十几片草场上，平时各放各的羊。真要打仗，得一家一家去喊，喊齐了才算有支军队。",
        "有人笑我们把旗挂在树上。随他们笑，我的人走丢了，远远看见那棵树就能找回家。"
    };
    public static final class Bond {
        public int trust,revision,lastGift=-100,lastCall=-100,post=-1,until=-1,served,defeats;
        public String memory="";
        // The stored words remain part of the record after a posting ends.
        public boolean recallAid;
    }
    public Bond[] bonds=init();
    private static Bond[] init(){
        Bond[] list=new Bond[LORDS.length];
        for(int i=0;i<list.length;i++)list[i]=new Bond();
        return list;
    }
    /** Bind an audience order to its beneficiary and to what will actually
     * happen. The purse is checked at signing, never part of the quotation. */
    public static int ticket(Campaign c,int id,int reply){
        if(id<0||id>=c.audience.bonds.length||reply<1||reply>APOLOGY)return -1;
        Party p=lord(c,id);if(p==null)return -1;
        Bond b=c.audience.bonds[id];
        String gate=c.audience.gate(c,p);
        int rev=java.util.Objects.hash(id,b.revision,b.trust,c.career.realm,p.faction,close(c,p),gate);
        if(reply==SUPPLY){
            var delivery=supply(c,p);
            rev=java.util.Objects.hash(rev,delivery.post,delivery.add,delivery.room,b.lastGift,
                c.audience.supplyBlock(c,p,gate).isEmpty());
        }else if(reply==ASSIST){
            rev=java.util.Objects.hash(rev,c.here,p.count,assistCost(c,p),assistDays(c),b.lastCall,
                c.audience.assistBlock(c,p,gate).isEmpty());
        }else if(reply==SWEAR)rev=java.util.Objects.hash(rev,Relations.fee(c,id),p.count,
            c.audience.oathBlock(c,p,gate,landed(c,id)).isEmpty());
        return 0x40000000|((rev&0x07ffffff)<<3)|reply;
    }
    private record Supply(int post,int add,int room){}
    private static Supply supply(Campaign c,Party p){
        int post=closest(c,p.x,p.y,p.faction,false);
        if(post<0)return new Supply(-1,0,0);
        Site s=c.sites.get(post);int g=good(p.hero);
        int add=c.domain.besieger(c,post)<0&&p.count>0&&p.camp<0?
            Math.max(0,Math.min(2,Math.min(s.recruits,26-p.count))):0;
        return new Supply(post,add,Math.min(amount(g),s.space(g)));
    }
    public static String recollection(int hero){return hero>=0&&hero<ADVICE.length?ADVICE[hero]:"";}
    /** Military bereavement and the account of the surgeon's work.
     * Keep delivery attached to the original rows when wording changes. */
    public static boolean solemnRecall(String words){
        return ADVICE[1].equals(words)||ADVICE[9].equals(words);
    }
    public void remember(int hero,int points,String memory){
        if(hero<0||hero>=bonds.length)return;
        Bond b=bonds[hero];b.trust=Math.min(20,Math.max(-10,b.trust+points));
        b.memory=memory;b.recallAid=false;b.revision++;
    }
    public void battle(Campaign c,Party beaten,boolean win,int defended){
        if(beaten.kind==NOBLE&&beaten.hero>=0){
            Bond b=bonds[beaten.hero];
            if(win){
                b.defeats++;
                remember(beaten.hero,-2,ParleyText.line("战败",Strategy.type(beaten.hero)));
            }else remember(beaten.hero,0,"你手下那帮人胆子不小。我在阵前看见了，这话我不会赖。");
        }
        if(!win)return;
        int hero=c.career.patron;
        if(c.career.attached>=0)hero=c.parties.get(c.career.attached).hero;
        if(hero<0||hero>=bonds.length||hero==beaten.hero)return;
        Party p=lord(c,hero);
        if(p==null||p.faction!=c.career.realm||c.compact.absent(c,hero))return;
        if(c.career.attached>=0||defended>=0||beaten.kind==GATE||beaten.expedition){
            bonds[hero].served++;
            remember(hero,2,defended>=0?Folio.site(c,defended)+"守住了，多亏你带人来。往后有事，尽管开口。":"军旗又破了一处，刚叫人补上。那次冲阵能活着回来，我到现在都觉得是运气。");
        }
    }
    public int sentry(Campaign c,Party p){
        if(p.hero<0||p.kind!=NOBLE)return -1;
        Bond b=bonds[p.hero];
        if(b.post<0||b.post>=c.sites.size()||b.until<=c.time||p.faction!=c.career.realm||
           c.sites.get(b.post).faction!=p.faction||p.count<Strategy.mind(p.hero).reserve())return -1;
        return b.post;
    }
    public static boolean close(Campaign c,Party p){
        return p!=null&&p.count>0&&(Math.hypot(p.x-c.x,p.y-c.y)<=1.65||c.household.hosting(c,p.hero));
    }
    public static boolean present(Campaign c,int id){
        return !c.naval.sailing()&&Negotiation.channel(c,lord(c,id))==Negotiation.FACE;
    }
    String gate(Campaign c,Party p){
        if(c.compact.absent(c,p.hero))return "本人不在军中，暂时无法相见";
        if(c.domain.hostile(c.career.realm,p.faction)&&!c.compact.decrees.passage(c,p.faction))return "两军交战，先缔结和约";
        if(c.domain.siege>=0)return "围城期间不能议事";
        if(close(c,p))return "";
        if(c.here<0)return "追上军团，或到聚落托人送信";
        Site s=c.sites.get(c.here);
        if(!c.company.friendly(c)&&!(s.faction==p.faction&&c.career.realm==p.faction))return "当地无法派出信使";
        return s.faction==p.faction||s.lord==p.hero||(s.town||s.lord==HOLDER)&&c.renown>=6?"":"到对方领地，或凭 6 点声望在城镇致信";
    }
    private static final int[] GOOD={5,3,2,0,5,4,2,0,3,5,2,3,5,0,4,4};
    static int good(int id){return GOOD[id];}
    static int amount(int good){return good==5?2:good==0?6:3;}
    static boolean landed(Campaign c,int hero){
        for(Site s:c.sites)if(s.lord==hero)return true;
        return false;
    }
    private String supplyBlock(Campaign c,Party p,String reason){
        if(!reason.isEmpty())return reason;
        if(bonds[p.hero].trust<=-6)return "有旧怨，先到交涉页赔礼";
        if(p.faction==AMBER)return "守关期间暂不接收军需";
        if(c.day()<bonds[p.hero].lastGift+7)return "下次接收军需在第 "+(bonds[p.hero].lastGift+7)+" 日";
        int g=good(p.hero);
        return c.cargo[g]<amount(g)?"需要"+GOODS[g]+" "+amount(g)+" 份，行囊里只有 "+c.cargo[g]+" 份。":"";
    }
    public static int assistCost(Campaign c,Party p){
        return c.stories.partyRole(c,7)||c.audience.bonds[p.hero].trust>=14||
            c.household.married()&&Household.parent(c.household.partner())==p.hero?1:2;
    }
    private static int assistDays(Campaign c){return c.stories.partyRole(c,7)?3:2;}
    private String assistBlock(Campaign c,Party p,String reason){
        if(!reason.isEmpty())return reason;
        Bond b=bonds[p.hero];
        if(c.relations.overdue(p.hero))return "先归还到期的借款";
        if(c.career.realm!=p.faction)return "须与对方同属一国";
        if(c.here<0||c.sites.get(c.here).faction!=p.faction)return "从本国聚落提出请求";
        if(b.trust<3)return "交情须达 3 点，送军需或并肩作战可增进交情";
        if(p.camp>=0||p.count<Strategy.mind(p.hero).reserve())return "军团正在攻城或需要补员";
        if(c.domain.armyOrder>=0&&c.time<c.domain.orderUntil)return "军团已有出征令";
        if(c.day()<=b.lastCall+2)return "第 "+(b.lastCall+3)+" 日可再求援";
        if(sentry(c,p)>=0)return "正在协防"+c.sites.get(b.post).name;
        if(c.career.influence<assistCost(c,p))return "需要 "+assistCost(c,p)+" 点威望，现有 "+c.career.influence+" 点。";
        if(Math.hypot(c.x-p.x,c.y-p.y)>Strategy.mind(p.hero).reach()+65)return "路途太远，赶不上";
        return "";
    }
    String oathBlock(Campaign c,Party p,String reason,boolean seat){
        if(c.career.rank!=7||c.career.realm!=CROWN)return "加冕后可以招揽异国领主";
        if(!reason.isEmpty())return reason;
        if(p.faction==CROWN)return "已经在你麾下";
        if(!WarCouncil.side(p.faction))return "守关期间不能改旗";
        if(c.here<0||c.sites.get(c.here).faction!=CROWN||!c.company.friendly(c))return "请在安全的王国领地接见";
        if(p.camp>=0)return "等到军团撤围再谈";
        if(c.domain.lands(c,p.faction)>0&&c.parties.stream().noneMatch(q->q!=p&&q.kind==NOBLE&&q.faction==p.faction))
            return "本国只剩一位领主，不能弃国离开";
        if(c.renown<32||bonds[p.hero].trust<(seat?8:4))return "需要 32 点声望和 "+(seat?8:4)+" 点交情。";
        return c.gold<(seat?420:220)?"安家费要 "+(seat?420:220)+" 银，现有 "+c.gold+" 银。":"";
    }
    /** The village or roadside projection already identified this column.
     * A recorded acknowledgement is only the current greeting for the
     * same six-hour window that the lord uses for follow-up replies. */
    public String fieldGreeting(Campaign c,int hero){
        if(hero<0||hero>=bonds.length||c.naval.sailing()||c.compact.absent(c,hero))return "";
        Party actor=lord(c,hero);
        if(!close(c,actor)||c.domain.enemy(c,actor))return "";
        int k=Stories.key(true,hero),at=c.stories.finishedAt(k,c.stories.stage(k));
        if(at>=0&&at<=c.time&&c.time-at<6*PER_HOUR){
            String reply=c.stories.salute(c,k);
            if(!reply.isBlank())return reply;
        }
        String hello=c.relations.goodwill(c,hero);
        return hello.isBlank()?recollection(hero):hello;
    }
    private static String pledge(String site,int days){
        return "我带人去"+site+"。"+(days==3?"三":"两")+"天一到我就得撤，我自己营里也缺人。";
    }
    private static boolean recallsAid(Campaign c,Bond b){
        if(b.recallAid)return true;
        // A v6/v7 save has no tag. Require a recorded call and an exact
        // historic promise, never silence a later personal recollection.
        if(b.lastCall<0||b.memory.isEmpty())return false;
        if(b.post>=0&&b.post<c.sites.size())return matches(b,c.sites.get(b.post).name);
        // A change of office could already have cleared the old post.
        for(Site s:c.sites)if(matches(b,s.name))return true;
        return false;
    }
    private static boolean matches(Bond b,String site){
        // A current promise records recallAid at signing. The old form is
        // only an exact decoder for a record that predates that bit.
        String start="我带人去"+site+"。"; // legacy-entry
        String end="天一到我就得撤，我自己营里也缺人。"; // legacy-entry
        return b.memory.equals(start+"两"+end)||b.memory.equals(start+"三"+end); // legacy-entry
    }
    public Scene scene(Campaign c,int id){
        Party p=lord(c,id);
        Bond b=bonds[id];
        String reason=gate(c,p);
        boolean here=present(c,id);
        String salutation=here?"当面相商":reason.isEmpty()&&!c.naval.sailing()?"驿骑传书":"军团近况";
        boolean pastPledge=(sentry(c,p)<0||Strategy.guarding(c,p)||p.camp>=0)&&recallsAid(c,b);
        // The register can quote an actual reply at a distance. An anecdote
        // told to the visitor is available only during a face-to-face meeting.
        String line=!b.memory.isEmpty()&&!pastPledge?b.memory:here?recollection(id):"";
        String hello=c.relations.goodwill(c,id);
        // Keep an acknowledgement visible on the day it arrived, even when
        // the gift itself has just unlocked a different greeting.
        if(here&&!hello.isBlank()&&(pastPledge||b.lastGift!=c.day()&&b.lastCall!=c.day()))line=hello;
        int g=good(id);
        boolean seat=landed(c,id);
        String call=c.here<0?"请援驻防":"请驰援"+c.sites.get(c.here).name;
        String skill=Strategy.mind(id).name()+"，"+Strategy.plan(c,p);
        var gift=supply(c,p);
        String help=assistDays(c)==3?"传令长"+Stories.name(7):b.trust>=14?Relations.standing(b.trust):
            assistCost(c,p)==1?"姻亲":"";
        int increase=Math.min(3,Math.max(0,9-b.trust));
        return new Scene(salutation+"，"+skill,line,Strategy.reason(c,p),
            new Reply(SUPPLY,"送"+GOODS[g]+" "+amount(g)+" 份作军需",(increase>0?"交情 +"+increase+" 点":"交情不再增加")+"。每 7 天可送一次，送军需最多升至 9 点。"+
                (gift.post<0?"":Folio.site(c,gift.post)+"入库 "+gift.room+" 份，军团补员 "+gift.add+" 人。"),supplyBlock(c,p,reason)),
            b.trust<0?new Reply(APOLOGY,"赔礼","交涉中选择银币或军需，修好旧怨。",""):new Reply(ASSIST,call+"（"+assistCost(c,p)+" 点威望）",
                (help.isEmpty()?"":help+"，")+"协防 "+assistDays(c)+" 天，缺兵或失地时撤令。",assistBlock(c,p,reason)),
            new Reply(SWEAR,"招揽（安家费 "+(seat?420:220)+" 银）","问清对方的条件，谈妥才付安家费。原封地归还本国。",oathBlock(c,p,reason,seat)),
            new Reply(DISCUSS,"商量与叙旧",Relations.standing(b.trust)+"，性格"+Relations.trait(id)+"。",""));
    }
    public void choose(Campaign c,int id,int packet){
        if(id<0||id>=bonds.length||packet<0||c.encounter>=0||c.domain.siege>=0)return;
        Party p=lord(c,id);Bond b=bonds[id];
        if(p==null||packet!=ticket(c,id,packet&7))return;
        Reply selected=null;
        for(Reply r:scene(c,id).options())if(r.code()==packet%8){selected=r;break;}
        if(selected==null)return;
        if(!selected.available()){c.message=selected.blocked();return;}
        switch(selected.code()){
            case SUPPLY->{
                int g=good(id),q=amount(g);
                c.cargo[g]-=q;b.lastGift=c.day();
                var shipment=supply(c,p);int n=shipment.add;
                if(shipment.post>=0){
                    Site s=c.sites.get(shipment.post);s.recruits-=n;p.count+=n;s.stock[g]+=shipment.room;
                }
                remember(id,Math.min(3,Math.max(0,9-b.trust)),"你送来的"+GOODS[g]+"收到了。军需官点过，一点没短。营里的人叫我替他们谢你一声。");
                c.note(LORDS[id]+"收下"+GOODS[g]+" "+q+" 份。当前交情 "+b.trust+" 点。"+
                    (shipment.post<0?"":Folio.site(c,shipment.post)+"入库 "+shipment.room+" 份，军团补员 "+n+" 人。"));
            }
            case ASSIST->{
                int cost=assistCost(c,p),days=assistDays(c);
                c.career.influence-=cost;
                b.lastCall=c.day();b.post=c.here;b.until=c.time+days*PER_DAY;
                p.path.clear();p.destination=-1;p.rethink=0;p.readyAt=c.time;
                remember(id,0,pledge(c.sites.get(b.post).name,days));b.recallAid=true;
                c.note(LORDS[id]+"应允驰援"+c.sites.get(b.post).name+"，协防 "+days+" 天。花费 "+cost+" 点威望。");
                c.chronicle.choice(c,0,"借兵解困",b.memory,selected.label());
            }
            // Old packets can open a discussion. They can no longer buy an oath.
            case SWEAR->Negotiation.beginRecruit(c,p);
        }
    }
    static int actingHeir(Campaign c,Party p){
        for(Party q:c.parties)if(q!=p&&q.kind==NOBLE&&q.faction==p.faction&&q.hero>=0&&
                q.hero<LORDS.length&&!c.compact.absent(c,q.hero))return q.hero;
        return -1;
    }
    static int heir(Campaign c,Party p){
        int present=actingHeir(c,p);
        if(present>=0)return present;
        for(Party q:c.parties)if(q!=p&&q.kind==NOBLE&&q.faction==p.faction)return q.hero;
        return -1;
    }
    void admit(Campaign c,Party p){
        int id=p.hero,fee=Relations.fee(c,id),former=p.faction,heir=heir(c,p);
        Bond b=bonds[id];
        for(Site s:c.sites)if(s.lord==id&&s.faction==former)s.lord=heir;
        if(c.war.nations[former].ruler==id&&heir>=0)c.compact.ruler(c,former,heir);
        c.gold-=fee;p.faction=CROWN;p.path.clear();p.destination=-1;p.camp=-1;
        p.intent=Strategy.REST;p.origin=c.here;p.rethink=0;p.readyAt=c.time;
        b.post=-1;b.until=-1;
        if(p.count==0)p.inactiveUntil=c.time+PER_HOUR*6;
        remember(id,2,"新旗已经赶出来了，旧的我也叫人收起来了。往后既站到你这边，该出的力我不会省，也望你别亏待跟着我的人。");
        c.note(LORDS[id]+"离开"+c.country(former)+"，宣誓效忠"+c.country(CROWN)+"。支付安家费 "+fee+" 银。");
        c.chronicle.reply(c,0,"金旗下的"+HOUSE[id]+"家族",c.message,b.memory);
    }
}
