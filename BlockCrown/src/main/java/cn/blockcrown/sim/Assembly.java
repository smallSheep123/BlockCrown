package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.S;
import static cn.blockcrown.sim.WarCouncil.week;
import static cn.blockcrown.sim.Compact.has;

/** X5. The meeting has a seven-day summons, three separate debates and a roll-call.
 * Signed frontiers and retained minutes outlive the armistice. */
public final class Assembly {
    private static final int HALL=650,SPEAKER=651,TREATY=652,MINUTES=653,ROLL=660;
    private static final String[] TITLE={"边界由谁定","战争账由谁认","王冠归谁","逐国表决"};
    private static final String[] OPENING={"地图刚铺开，各国代表就吵了起来，都说自己那段边界画错了。",
        "各国的账册堆了满满一桌。最底下压着几本旧账，谁都推说没看见。","议程上没写这一题，可各国都把王冠带来了。往后听谁的，今天总得谈。","书记摊开票册，请各国按席位表态。桌上的酒还是没人动。"};
    private static final String[][] MOTION={{"按现在的旗","聚落不少于开局时，支持值 +5 点，否则 −5 点","当前归属成为法理","书记照着眼下的军旗重画了边界。占了地的几国都没作声。"},
            {"按战前的界","聚落少于开局时，支持值 +8 点，多于开局时 −5 点","占领地归还存续的法理国","战前的旧地图又铺回桌上。线还是那条线，线边的村子已经空了不少。"},
            {"由居民来定","全国平均忠诚达到 50 点，支持值 +5 点，否则 −3 点","忠诚达到 50 点留给现主，否则归还法理国","代表们商定，去问问城里人愿意归哪一国。有人嘟囔，从前可没这么办过。"},
            {"各认各账","各国支持值 +3 点","各国无需赔款","各国把账册抱了回去，谁也不向谁讨赔款。"},
            {"败者赔付","战争分合计为正，支持值 +5 点，为负则 −8 点","每个败国最多支付 "+2*S+" 银，均分给胜国","账算好了，打输的掏钱，打赢的分钱。阵亡的人只在末尾记了一行。"},
            {"设立公仓","国库达到 "+3*S+" 银的国家支持值 +5 点","国库达到 "+3*S+" 银的国家各出 "+S+" 银，粮储不足 3 周的国家各获 2 周粮","公仓的章程写好了。国库宽裕的先出银子，缺粮的来领粮，不问是哪国人。"},
            {"各戴其冠","王权达到 50 点，支持值 +5 点","各国关系 +5 点","各国照旧戴自己的王冠。几位君主把冠扶正，脸色总算好看了些。"},
            {"推一位盟主","对主持国关系达到 60 点，支持值 +5 点，否则 −5 点","主持者王权 +10 点，非君主改为声望 +5 点","盟主的椅子摆到了桌首，没有扶手。后排有人笑了一声，又赶紧装作咳嗽。"},
            {"王冠也守约","离心达到 40 点，支持值 +5 点。王权达到 70 点，支持值 −5 点","各国离心 −20 点，王权上限 80 点","往后国王也得在约上签字。有人把这一条看了三遍，才去拿笔。"}};
    private static final String[][] VOTES={{"奥德里克","我签。赤岭饭桌上的空椅子够多了，我不想再添。","赤岭不签。我的旗还立着，没到坐在这儿认输的时候。"},
            {"赫罗","签吧。守关的兵站了太久的岗，该让他们回家睡一觉了。","不签。纸上写着和平，夜里照样有人来撞我的关门。"},
            {"伊蕾娜","银杉同意。林子砍得够多了，让它长几年吧。","银杉不同意。今天让出一条路，明天他们就带着斧头进来。"},
            {"斐里斯","我签。剩下的钟不熔了，挂回钟楼去，停战那天敲。","不签。炉子还烧着，矛才打了一半，现在停下来算什么？"},
            {"玛蕾克","欠多少就还多少，一袋不多，一袋不少。霜隘签。","霜隘不签。等入了冬，我那里又断了粮，你们谁来送？"},
            {"芙岚","回去议会准要骂我。让他们骂，粮船得先开出去。碧湾赞成。","价钱都没谈拢，就想叫碧湾付账？不签。"},
            {"伊莎","把水井的事写在最前头。我的人等着喝水呢，琥砂签。","谁来照办，出了事找谁，一条都没写。这样的章程我不签。"},
            {"托岚","八根帐绳都快绷断了，再打下去帐子要塌。签！","我的骑手还在马上，你就叫我签字？枫原不签！"},
            {"金穗君主","金穗赞成。仓里的粮该留着过冬，别再往军营里送了。","金穗反对。约上还有人没算进去，先把他们写上。"}};
    private static final int[] ORIGINAL={6,6,6,6,6,6,6,6,0};
    private int open,place=-1,last,next,seats,chair=-1,edition;
    public int failures;
    private int[] motions=new int[3],modifiers=new int[9],aid=new int[9];
    private int testimony,intervention,ballot;
    private boolean convened,playerChair,funded;
    private int prior,yea,represented,report,display,result;
    private int[] finalValue=new int[9],envoy=Compact.fill(9,-1),agenda=new int[3];
    private String[] record=new String[9];
    private boolean truePact,warning,guildVote;
    private int expires,rescind,renewals,rollCountry=-1;
    /** A transfer during an open congress changes a seat in place. Completed
     * roll calls remain a record of the people who voted on that day. */
    void inherit(int former){
        aid[CROWN]=Math.max(aid[CROWN],aid[former]);
        if(open<=0||!has(seats,former))return;
        seats=(seats&~(1<<former))|(1<<CROWN);
        modifiers[CROWN]=modifiers[former];modifiers[former]=0;
        if(chair==former)chair=CROWN;
        edition++;
    }
    private static String seatName(Campaign c,int side){return nation(c.compact.decrees.original(side));}
    private static boolean exists(Campaign c,int side){
        return c.domain.lands(c,side)>0||c.war.nations[side].exile>c.day();
    }
    int delegates(Campaign c){
        int m=0;
        for(int side=0;side<8;side++)if(c.compact.decrees.effective(side)==side&&exists(c,side))m|=1<<side;
        if(c.career.realm==CROWN&&c.career.rank==7&&c.compact.decrees.sealed())m|=1<<CROWN;
        return m;
    }
    private int ruler(Campaign c,int side){
        if(side==CROWN)return -1;
        var court=c.war.nations[side];
        int lord=court.ruler;
        if(lord<0)return -1;
        // Losing the last seat exiles the court without marking its ruler
        // personally absent. Never fall back to that same ruler at the table.
        if(court.exile>c.day()&&c.domain.lands(c,side)==0){
            int deputy=lord^1;
            return c.compact.actor(c,deputy)==deputy?deputy:-1;
        }
        return c.compact.actor(c,lord);
    }
    private String representative(Campaign c,int side,int actor){
        if(actor>=0)return LORDS[actor];
        if(side==CROWN||side==5&&c.war.nations[side].ruler<0)return Folio.officer(c,side);
        return nation(side)+"议席";
    }
    private static boolean rebel(Campaign c){
        return c.career.realm==CROWN&&c.career.rank<7;
    }
    private boolean early(Campaign c){
        return !rebel(c)&&c.renown>=60&&Integer.bitCount(c.compact.copies)>=6;
    }
    private boolean standard(Campaign c){
        if(WarCouncil.week(c)<33)return false;
        int tired=0;
        for(int i=0;i<8;i++){
            int side=c.compact.decrees.effective(i);
            if(exists(c,side)&&c.war.nations[side].wear>=55)tired++;
        }
        return tired>=5||c.compact.congress.ended(c)>=3||c.career.rank==7&&c.domain.lands(c,c.career.realm)>=8&&c.renown>=60;
    }
    private boolean available(Campaign c){
        return open==0&&!c.compact.finalPeace()&&c.day()>=next&&(early(c)||standard(c));
    }
    private boolean present(Campaign c){
        return !rebel(c)&&(here(c,place)||c.career.realm>=0&&has(seats,c.career.realm)&&c.career.rank>=5||playerChair);
    }
    private static int venue(Campaign c){return !c.war.burned(c,21)?21:!c.war.burned(c,19)?19:30;}
    public boolean sitting(Campaign c){return open>0&&c.day()>=open&&c.day()<open+4;}
    public boolean clear(Campaign c){
        return open==0&&(last==0||c.day()>=last+28)&&!(c.day()>=next&&WarCouncil.week(c)>=29&&standardSoon(c));
    }
    private boolean standardSoon(Campaign c){
        if(c.compact.congress.ended(c)>=3)return true;
        int tired=0;for(int i=0;i<8;i++)if(c.war.nations[c.compact.decrees.effective(i)].wear>=55)tired++;
        return tired>=5||c.career.rank==7&&c.domain.lands(c,c.career.realm)>=8&&c.renown>=60;
    }
    private void summon(Campaign c,boolean requested){
        int available=delegates(c);
        if(Integer.bitCount(available)<5){
            c.compact.news(c,-1,21,"白石渡之会","召书还没发出去，书吏先数了数，能派人来的不到五国。这会开不成。");
            next=c.day()+28;return;
        }
        open=c.day()+7;seats=available;place=venue(c);edition++;chair=-1;
        motions=new int[3];modifiers=new int[9];testimony=intervention=ballot=0;
        convened=requested;playerChair=requested&&c.renown>=60;funded=false;
        if(place==19)c.compact.news(c,-1,21,"白石渡之会","白石渡烧得只剩桥桩。各国把椅子搬到落帆村，改在那里开会。");
        if(place==30)c.compact.news(c,-1,21,"白石渡之会","白石渡和落帆村都遭了火，各国改在风帆港开会。");
        c.compact.news(c,-1,place,"白石渡之会","各国将在"+Folio.site(c,place)+"会面，商量停战。各国都会带上本国的阵亡名册。");
    }
    private static int weight(Campaign c,int i){
        return c.war.nations[i].authority-c.war.fighting(c,i)*101;
    }
    private void start(Campaign c){
        seats=delegates(c);place=venue(c);
        if(Integer.bitCount(seats)<5){
            open=0;next=c.day()+28;
            c.compact.news(c,-1,place,"白石渡之会","椅子摆好了，可到场的凑不齐五国，这次会开不成。");return;
        }
        for(int i=0;i<8;i++){
            int side=c.compact.decrees.effective(i);
            if(has(seats,side)&&(chair<0||weight(c,side)>weight(c,chair)))chair=side;
        }
        c.compact.news(c,-1,place,"白石渡之会","酒已经斟上了。各国代表互相看着，谁也不肯先喝。");
        if(present(c))c.paused=true;
    }
    private int dayIndex(Campaign c){return open==0?-1:Math.min(3,c.day()-open);}
    private int baseline(Campaign c,int side){
        int origin=c.compact.decrees.original(side);
        return origin==CROWN?c.compact.decrees.origins():ORIGINAL[origin];
    }
    private int automatic(Campaign c,int item){
        if(item!=0)return 1;
        int lost=0;
        for(int i=0;i<9;i++)if(has(seats,i)&&c.domain.lands(c,i)<baseline(c,i))lost++;
        return lost*2>Integer.bitCount(seats)?2:1;
    }
    private void defaultBefore(Campaign c,int index){
        for(int i=0;i<Math.min(index,3);i++)if(motions[i]==0)motions[i]=automatic(c,i);
    }
    private int scores(Campaign c,int side){
        int total=0;for(int i=0;i<9;i++)if(c.domain.hostile(side,i))total+=c.war.score(side,i);
        return total;
    }
    private int loyalty(Campaign c,int n){
        int sum=0,count=0;
        for(int i=0;i<48;i++)if(c.sites.get(i).faction==n){sum+=c.war.loyalty(i);count++;}
        return count==0?c.war.nations[n].loyalty:sum/count;
    }
    private int preference(Campaign c,int side){
        var n=c.war.nations[side];
        int change=c.domain.lands(c,side)-baseline(c,side);
        int value=switch(motions[0]){
            case 1->change>=0?5:-5;case 2->change<0?8:change>0?-5:0;
            case 3->loyalty(c,side)>=50?5:-3;default->0;
        };
        if(c.career.rank==7&&side==c.compact.decrees.old&&!c.compact.decrees.recognizes(side))value-=5;
        value+=switch(motions[1]){
            case 1->3;case 2->scores(c,side)>0?5:scores(c,side)<0?-8:0;
            case 3->(n.treasury>=3*S?5:0)+(funded?3:0);default->0;
        };
        int friendship=playerChair?relations(c,side):chair==side?100:c.war.relation(side,chair);
        value+=switch(motions[2]){
            case 1->n.authority>=50?5:0;case 2->friendship>=60?5:-5;
            case 3->(n.discord>=40?5:0)-(n.authority>=70?5:0);default->0;
        };
        return value;
    }
    private int relations(Campaign c,int side){
        int rep=ruler(c,side);
        return rep<0?c.compact.standing[side]:c.audience.bonds[rep].trust*5;
    }
    private int division(Campaign c,int side){
        int origin=c.compact.decrees.original(side);
        return origin<8&&c.war.nations[side].discord>=60&&!c.compact.absent(c,GENERAL[origin])&&
            lord(c,GENERAL[origin])!=null&&lord(c,GENERAL[origin]).faction==side?5:0;
    }
    private int score(Campaign c,int side){
        // Work in exact tenths with a rational average so 64.99 cannot become a vote.
        int count=Math.max(1,c.war.fighting(c,side));
        return c.war.nations[side].wear+c.compact.revealed()*4+c.compact.publicCount()*5+
            Math.floorDiv(relations(c,side)*3*count-scores(c,side)*3,10*count)
            +preference(c,side)+modifiers[side]-division(c,side)-(c.compact.coerced(side)?10:0);
    }
    private boolean agrees(Campaign c,int side){
        if(side==CROWN&&ballot!=0)return ballot==1;
        return score(c,side)>=65;
    }
    private String quote(Campaign c,int side,int hero,boolean yes){
        if(side==CROWN)return VOTES[CROWN][yes?1:2].replace("金穗",seatName(c,side));
        if(hero==KING[side])return VOTES[side][yes?1:2];
        if(hero<0){
            if(side==5&&c.war.nations[side].ruler<0)
                return yes?"行会算过账，停战比打仗便宜。支持。":"下周就轮到别人坐这把椅子，我可不敢替人家应下。反对。";
            return yes?"国里来信说了，签。":"国里没人能拿主意，我不敢替他们签。";
        }
        return switch(hero){
            case 1->yes?"田里缺人手。我签，让他们回家割麦子。":"上回你们也说秋收前放人，结果呢？我不签。";
            case 2->yes?"签。河道通了，我的船就能运粮。往后别再拉铁链了。":"风向没变，船队这时候收帆准要吃亏。不签。";
            case 5->yes?"上回我签了张换粮契，挨了一顿好骂。这回当着八国签，总没话说了吧。":"我替林子答应错过一回事，到现在还后悔。这回我不答应。";
            case 7->yes?"胜仗我打过，够吹到老了。签吧，叫弟兄们回家喝口热汤。":"当我老得要人喂饭了？牙还在呢。不签。";
            case 9->yes?"字写错了我能改，人死了我可救不回来。我签。":"上回我话说早了，错得厉害。这回容我再看一季，先不签。";
            case 11->yes?"印泥等得干了三回。好在这回字句都对得上，我盖。":"这份约少了一页。缺的那页不拿来，我不盖印。";
            case 12->yes?"放水的时辰写明了，我就不用天天守着闸口。赞成。":"章程写得漂亮，可派谁去守闸？连个名字都没有。反对。";
            case 15->yes?"铁该拿去打犁了。这约我签。":"没有部族的人坐哪儿？先给他们添上凳子，再来找我签。";
            default->representative(c,side,hero)+"替"+nation(side)+(yes?"举了手：支持。":"把手收了回去：反对。");
        };
    }
    private void vote(Campaign c){
        if(open==0)return;
        defaultBefore(c,3);
        prior=place;yea=0;represented=seats;report=c.day();display=0;agenda=motions.clone();
        rollCountry=c.compact.decrees.original(CROWN);
        guildVote=has(seats,5)&&c.war.nations[5].ruler<0;
        for(int i=0;i<9;i++)if(has(seats,i)){
            boolean yes=agrees(c,i);
            if(yes)yea|=1<<i;
            finalValue[i]=score(c,i);
            envoy[i]=ruler(c,i);
            record[i]=quote(c,i,envoy[i],yes);
        }
        boolean attended=present(c);
        int total=Integer.bitCount(yea);
        last=c.day();next=last+112;open=0;edition++;
        String line;
        if(total>=5){
            result=3;
            line=total+"国支持，和约签成了。"+(yea==represented?"代表们挨个上前签字，有人嫌笔太秃，还是签了。":
                "点头的挨个上前签字，没点头的坐着没动，约照样管着他们。");
            sign(c);
            c.compact.congress.ending.signed(c,truePact,playerChair,total);
        }else if(total>=3){
            result=2;
            for(int i=0;i<9;i++)if(has(yea,i))for(int j=i+1;j<9;j++)
                if(has(yea,j)&&(c.domain.hostile(i,j)||c.war.suspended(i,j)))c.war.peace(c,i,j,224);
            line="只有"+total+"国签字。这几国之间停战，别处的仗照旧打。";
        }else{
            result=1;failures++;
            for(int i=0;i<9;i++)if(c.war.fighting(c,i)>0){
                var n=c.war.nations[i];n.wear=bound(n.wear-15);
            }
            line=failures==1?"没谈成。各国代表收拾东西走人，桌上的酒一口没动。":
                failures==2?"又没谈成。夜里太冷，有人把长桌劈了烧火。":"还是没谈成。长桌上回就烧了，代表们站着吵了几天，散了。";
        }
        c.compact.news(c,-1,place,"白石渡之会",line);
        if(!attended)c.compact.news(c,-1,place,"散会",Folio.site(c,place)+"散会了。代表们各自回国，沿路的驿馆都挤满了人。");
        else{c.paused=true;c.note(RanksTalk.plus("白石渡之会",line));}
    }
    private void sign(Campaign c){
        truePact=Integer.bitCount(c.compact.copies)==8&&c.compact.publicCount()>=3;
        expires=truePact?Integer.MAX_VALUE:c.day()+448;warning=false;renewals=rescind=0;
        // The treaty concludes outstanding limited wars immediately. Fix both
        // sides of their accounts at the same instant as the roll-call.
        int[] balance=new int[9];
        if(motions[1]==2)for(int i=0;i<9;i++)if(has(seats,i))balance[i]=scores(c,i);
        c.compact.congress.treaty(c);
        if(motions[1]==2){
            int pool=0,receive=0;
            for(int i=0;i<9;i++)if(has(seats,i)){
                int net=balance[i];var n=c.war.nations[i];
                if(net<0){int paid=Math.min(2*S,n.treasury);n.treasury-=paid;pool+=paid;}
                else if(net>0)receive++;
            }
            for(int i=0;i<9&&receive>0;i++)if(balance[i]>0){
                int share=pool/receive;pool-=share;receive--;c.war.nations[i].treasury+=share;
            }
        }else if(motions[1]==3){
            for(int i=0;i<9;i++)if(has(seats,i)){
                var n=c.war.nations[i];if(n.treasury>=3*S)n.treasury-=S;
                if(n.food<30)n.food+=20;
            }
        }
        if(motions[2]==2){
            if(playerChair&&c.career.rank<7)c.gainRenown(5);
            else{
                var leader=c.war.nations[playerChair?CROWN:chair];
                leader.authority=bound(leader.authority+10);
            }
        }
        int live=0;
        for(int i=0;i<9;i++)if(exists(c,i))live|=1<<i;
        for(int site=0;site<48;site++){
            int now=c.sites.get(site).faction,law=c.compact.congress.legal(site);
            if(now==AMBER)continue; // The insurgents neither vote nor sign over their fortress.
            if(motions[0]==1||motions[0]==3&&c.war.loyalty(site)>=50)c.compact.congress.adopt(site,now);
            else if(now!=law&&has(live,law)&&!(now==CROWN&&c.compact.decrees.foundingSite(site)))
                c.war.cede(c,site,law);
        }
        for(int i=0;i<9;i++){
            var n=c.war.nations[i];n.wear=bound(n.wear-20);
            if(motions[2]==3){n.discord=bound(n.discord-20);n.authority=Math.min(80,n.authority);}
            for(int j=i+1;j<9;j++){
                if(!has(seats,i)&&!has(seats,j)&&!c.domain.hostile(i,j)&&!c.war.suspended(i,j))continue;
                if(truePact){
                    // Settle even a suspended war. The pact itself bars new wars indefinitely,
                    // so no finite truce should show up in the ledger or trigger revenge.
                    if(c.domain.hostile(i,j)||c.war.suspended(i,j))c.war.peace(c,i,j,1);
                    c.war.liftTruce(c,i,j);
                    c.war.trade(c,i,j,0);
                }else{
                    c.war.peace(c,i,j,448);c.war.trade(c,i,j,448);
                }
                if(!has(seats,i)||!has(seats,j))continue;
                int relation=c.war.relation(i,j);
                int goal=Math.max(0,relation+(motions[2]==1?5:0)-(has(yea,i)!=has(yea,j)?5:0));
                c.war.relate(i,j,goal-relation);
            }
        }
    }
    private void relief(Campaign c){
        int eligible=delegates(c);
        boolean any=false,drought=false;
        for(int i=0;i<9;i++)if(has(eligible,i)&&c.war.nations[i].food>=80&&aid[i]<=c.day()){
            int needy=-1;
            for(int n=0;n<9;n++)if(n!=i&&has(eligible,n)&&c.war.nations[n].food<30&&
                (truePact||c.war.relation(n,i)>=0)&&(needy<0||c.war.nations[n].food<c.war.nations[needy].food))needy=n;
            if(needy<0)continue;
            any=true;c.war.nations[needy].food+=10;c.war.nations[i].food-=10;aid[i]=c.day()+28;
            c.compact.news(c,i,-1,"互济",c.country(i)+"的粮车进了"+c.country(needy)+"。车上没插军旗，守门的查过封条就放行了。");
        }
        for(int n=0;n<8;n++)if(has(eligible,n)&&c.war.nations[n].food<10){
            drought=true;
            if(!truePact||c.war.hunger(n)<4)continue;
            boolean canHelp=false;
            for(int i=0;i<9;i++)if(has(eligible,i)&&aid[i]<=c.day()&&c.war.nations[i].food>=80)canHelp=true;
            if(!canHelp){tear(c,n);return;}
        }
        if(!any&&drought&&WarCouncil.week(c)%4==0)c.compact.news(c,-1,-1,"互济",agenda[1]==3?
            "有人来求粮，可公仓已经空了，一袋也拨不出来。":"有人来求粮，各国都说自家也紧，一袋也没拨出来。");
    }
    private void tear(Campaign c,int n){
        if(!c.compact.finalPeace())return;
        c.compact.congress.pact=false;
        next=c.day()+112;expires=rescind=0;truePact=false;edition++;
        if(n==CROWN){c.compact.broken+=3;c.stories.warn(c,5);}
        for(int i=0;i<9;i++){
            if(i!=n)c.war.relate(n,i,-40);
            for(int j=i+1;j<9;j++){
                c.war.liftTruce(c,i,j);c.war.trade(c,i,j,-1);
            }
        }
        Folio.reply(c,n,-1,"撕约",c.country(n)+"撕了约。消息传到各国，停战和通商都不作数了。");
    }
    void day(Campaign c){
        if(rescind>0&&c.day()>=rescind){rescind=0;edition++;}
        terms(c);
        // A chair who raises a rebel banner cannot keep issuing motions.
        // The meeting itself continues under the normal AI chair.
        if(open>0&&playerChair&&rebel(c)){playerChair=convened=false;edition++;}
        if(open<=0||c.day()<open)return;
        if(c.day()==open)start(c);
        if(open==0)return;
        int index=c.day()-open;
        defaultBefore(c,index);
        if(index>=4){vote(c);return;}
        if(present(c)){
            c.paused=true;
            c.note(RanksTalk.plus("白石渡之会",TITLE[index]));
        }
    }
    void week(Campaign c){
        terms(c);
        if(!c.compact.finalPeace()){
            if(available(c)&&standard(c))summon(c,false);
            return;
        }
        if(agenda[2]==3)for(var n:c.war.nations)n.authority=Math.min(80,n.authority);
        relief(c);
    }
    // A player may sign on any weekday. Check dates before the weekly diplomatic pass.
    private void terms(Campaign c){
        if(!c.compact.finalPeace()||truePact)return;
        if(!warning&&c.day()<expires&&expires-c.day()<=28){
            warning=true;c.compact.news(c,-1,-1,"新约","新约还有四周到期。有人忙着修犁，也有人去铁匠铺磨剑了。");
        }
        if(c.day()<expires)return;
        int sum=0;
        for(int i=0;i<8;i++)for(int j=i+1;j<8;j++)sum+=c.war.relation(i,j);
        if(sum>=20*28){
            int periods=1+(c.day()-expires)/224;
            expires+=periods*224;warning=false;renewals+=periods;
            int remaining=expires-c.day();
            for(int i=0;i<9;i++)for(int j=i+1;j<9;j++){
                c.war.peace(c,i,j,remaining);c.war.trade(c,i,j,remaining);
            }
            c.compact.news(c,-1,-1,"续约","新约续上了。各国代表又签了一回字，条文一句没改。");
        }else{
            // Retain the expired pair dates for the next ordinary revenge check.
            c.compact.congress.pact=false;next=expires+112;expires=rescind=0;warning=false;edition++;
            c.compact.news(c,-1,-1,"新约到期","新约到期，没能续上。各处城门今天关得比往常早。");
        }
    }
    boolean attention(Campaign c){
        return sitting(c)&&present(c)||rescind!=0;
    }
    private int version(Campaign c){return edition*41+c.day();}
    private String phase(Campaign c){
        if(open==0)return "需 6 份抄本和 60 点声望";
        if(open>c.day())return "距开会 "+(open-c.day())+" 日";
        return TITLE[dayIndex(c)];
    }
    private String tally(){
        String label=result==1?"破裂":result==2?"区域停战":"签约";
        return Integer.bitCount(yea)+" 国赞成，"+label;
    }
    private boolean speaking(Campaign c){
        return sitting(c)&&present(c)&&!has(testimony,dayIndex(c)+1)&&
            (c.renown>=40||c.compact.publicCount()>0)&&dayIndex(c)<3;
    }
    void list(Campaign c,List<Entry> list){
        if(open>0||available(c))list.add(new Entry(HALL,"白石渡之会",phase(c),-1,sitting(c)&&present(c)));
        if(sitting(c)){
            if(present(c)&&(!has(testimony,0)||speaking(c)))
                list.add(new Entry(SPEAKER,"会场证词","指定一国陈词",-1,false));
            for(int i=0;i<9;i++)if(has(seats,i))list.add(new Entry(ROLL+i,seatName(c,i)+"议席",
                agrees(c,i)?"倾向支持":"倾向反对",i,false));
        }
        if(result!=0)list.add(new Entry(MINUTES,"会盟票录",tally(),-1,false));
        if(c.compact.finalPeace())list.add(new Entry(TREATY,truePact?"真约":"新约",truePact?"各国互济":"第 "+expires+" 日届满",-1,rescind>0));
    }
    private int seatCost(Campaign c){return c.career.rank==6?5:3;}
    private Sheet hall(Campaign c){
        if(open==0&&!available(c))return null;
        int index=dayIndex(c);
        var f=new Folio(HALL,version(c),"白石渡之会",phase(c),open==0?venue(c):place,-1,-1);
        if(rebel(c))return f.line("义军尚未建国，不能参加会盟。").sheet();
        if(open==0)return f.line("召书发出去，各国七日后在"+Folio.site(c,f.place)+"会面。来的人都会带上自家的死者名册。")
            .add(1,"发出会盟召书","七日后开会",early(c)?"":"须持有 6 份抄本及 60 点声望").sheet();
        if(index<0){
            f.line("各国将在"+Folio.site(c,place)+"会面。各家都不带礼物，带的是自家的死者名册。");
            if(!playerChair&&c.renown>=60&&early(c))f.add(1,"召集各国","以召集者身份主持");
        }else f.line(OPENING[index]);
        f.line(BookRows.line("会场",Folio.site(c,place))).line(BookRows.line("主持者",playerChair?c.playerName:chair<0?"待定":seatName(c,chair)));
        if(!playerChair&&c.renown>=80&&index<=0)f.add(2,"请求主持","声望已达 80 点");
        if(index<0)return f.line("前三天各议一题，第四天逐国投票。").sheet();
        for(int i=0;i<3;i++)if(motions[i]>0)f.line(BookRows.line(TITLE[i],MOTION[3*i+motions[i]-1][0]));
        if(index<3&&motions[index]==0){
            if(playerChair){
                for(int a=1;a<=3;a++){
                    String[] m=MOTION[3*index+a-1];
                    String effect=index==2&&a==2?"各国代表与你交情达到 12 点，或无代表时国家声誉达到 60 点，支持值 +5 点，否则 −5 点":m[1];
                    f.add(2+a,m[0],m[2]+"。"+effect+"。");
                }
                if(index==1)f.add(6,"出资设立公仓","支付 720 银设立公仓，各国支持值额外 +3 点。",missing(c,6*S));
            }else f.line(BookRows.line("主持国议案",MOTION[index*3+automatic(c,index)-1][0]));
        }
        if(!present(c))return f.line("前往会场参与议事。").sheet();
        if(!has(testimony,0)||speaking(c))f.line("可在「会场证词」陈词，逐国议席可查看支持值来源。");
        int home=c.career.realm;
        if(home>=0&&has(seats,home)){
            if(intervention==0&&(c.career.rank==5||c.career.rank==6)){
                f.add(7,"赞成本国签约","支持值 +"+seatCost(c)+" 点").add(8,"反对本国签约","支持值 −"+seatCost(c)+" 点");
            }
            if(home==CROWN&&index==3&&c.career.rank==7&&ballot==0)
                f.add(9,"本国赞成","直接决定一票").add(10,"本国反对","直接决定一票");
        }
        if(index==3)f.add(11,"当场表决","未干预的议席按支持值投票");
        else f.line("第 "+(open+index+1)+" 日审议「"+TITLE[index+1]+"」。");
        return f.sheet();
    }
    private Sheet country(Campaign c,int side){
        if(!sitting(c)||side<0||side>8||!has(seats,side))return null;
        int actor=ruler(c,side);
        var n=c.war.nations[side];
        String basis=actor>=0?BookRows.line("代表交情",c.audience.bonds[actor].trust+"（折 "+relations(c,side)+"）×30%"):
            BookRows.line("国家声誉",relations(c,side)+"×30%");
        int wars=c.war.fighting(c,side),total=scores(c,side);
        int weighted=Math.floorDiv(relations(c,side)*3*Math.max(1,wars)-total*3,10*Math.max(1,wars));
        return new Folio(ROLL+side,version(c),seatName(c,side),agrees(c,side)?"倾向支持":"倾向反对",place,side,actor<0?-1:actor+8)
            .line(BookRows.line("出席代表",representative(c,side,actor)))
            .line(BookRows.line("支持值",score(c,side)+" 点"))
            .line(side==CROWN&&ballot!=0?"君主已决定投票。":"支持值达到 65 点，代表就会投赞成票。")
            .line(BookRows.line("厌战",n.wear+" 点"))
            .line(BookRows.line("公开抄本","+"+c.compact.revealed()*4+" 点"))
            .line(BookRows.line("公开对证","+"+c.compact.publicCount()*5+" 点"))
            .line(basis).line(BookRows.line("战争分合计",total+" 点"))
            .line(BookRows.line("交战国数",wars+" 国"))
            .line(BookRows.line("平均战争分",wars==0?"0 点":total+" ÷ "+wars+" × −30%"))
            .line(BookRows.line("关系与战况折算",weighted+" 点"))
            .line(BookRows.line("已定议案",preference(c,side)+" 点"))
            .line(BookRows.line("证词与职位",modifiers[side]+" 点"))
            .line(division(c,side)>0?BookRows.line("将相离心","−5 点"):"")
            .line(c.compact.coerced(side)?BookRows.line("要挟","−10 点"):"").sheet();
    }
    private int nextVote(){
        int left=represented&~display;
        return left==0?-1:Integer.numberOfTrailingZeros(left);
    }
    private String voter(int side){
        String name=nation(side==CROWN&&rollCountry>=0?rollCountry:side);
        if(side==5&&guildVote)return name+"（行会代理）";
        return side<CROWN&&envoy[side]>=0&&envoy[side]!=KING[side]?name+"（"+LORDS[envoy[side]]+"）":name;
    }
    private Sheet minutes(){
        if(result==0)return null;
        int next=nextVote(),actor=next<0?-1:envoy[next];
        var f=new Folio(MINUTES,edition,"会盟票录","第 "+report+" 日，"+tally(),prior,next,actor<0?-1:actor+8);
        if(next>=0){
            f.line(BookRows.line(voter(next),has(yea,next)?"支持":"反对"));
            if(!record[next].isEmpty())f.line("“"+record[next]+"”");
            return f.add(1,"宣读下一票","按席位顺序").add(2,"查看总表","列出所有投票").sheet();
        }
        for(int i=0;i<9;i++)if(has(represented,i)){
            f.line(BookRows.line(voter(i),has(yea,i)?"支持":"反对"));
            if(!record[i].isEmpty())f.line("“"+record[i]+"”");
        }
        return f.add(3,"重新宣读","从第一席开始").sheet();
    }
    Sheet page(Campaign c,int id){
        if(id==HALL)return hall(c);
        if(id==MINUTES)return minutes();
        if(id>=ROLL&&id<=ROLL+8)return country(c,id-ROLL);
        if(id==TREATY&&c.compact.finalPeace()){
            var f=new Folio(id,version(c),truePact?"真约":"新约",truePact?"无固定期限":"至第 "+expires+" 日",prior,-1,-1);
            for(int i=0;i<3;i++)if(agenda[i]>0)f.line(BookRows.line(TITLE[i],MOTION[3*i+agenda[i]-1][2]));
            f.line("粮储不足 3 周时，存粮至少 8 周的国家可援助 1 周粮食。");
            if(c.career.rank==7){
                if(rescind==0)f.add(1,"提出撕约","破约 +3 次，与各国关系 −40 点");
                else f.line("书记按着和约没松手：“二十年才谈成这么一张。陛下，您真要撕？”")
                    .add(2,"确认撕约","立即失去停战保护").add(3,"保留盟约","撤回命令");
            }
            return f.sheet();
        }
        if(id==SPEAKER&&sitting(c)&&present(c)){
            var f=new Folio(id,version(c),"会场证词",TITLE[dayIndex(c)],place,-1,-1);
            for(int n=0;n<9;n++)if(has(seats,n)){
                if(!has(testimony,0))f.add(1+n,"为"+seatName(c,n)+"场外作证","支持值 +3 点，整场限一次");
                if(speaking(c))f.add(10+n,"为"+seatName(c,n)+"入场陈词","支持值 +3 点，本题限一次");
            }
            return f.sheet();
        }
        return null;
    }
    void choose(Campaign c,int id,int a){
        if((id==HALL||id==SPEAKER)&&rebel(c))return;
        edition++;
        if(id==MINUTES){display=a==1?display|1<<nextVote():a==2?represented:0;return;}
        if(id==TREATY){
            if(a==2)tear(c,CROWN);else rescind=a==1?c.day()+1:0;
            return;
        }
        int i=dayIndex(c);
        if(id==SPEAKER){
            int side=(a-1)%9;
            testimony|=1<<(a>=10?i+1:0);modifiers[side]+=3;
            if(a<10)Folio.reply(c,side,place,"场外作证","你念出一个阵亡者的名字。里头的人停了争吵，朝门口看过来。");
            else c.note(seatName(c,side)+"的支持值 +3 点。");
            return;
        }
        if(id!=HALL)return;
        switch(a){
            case 1->{if(open==0)summon(c,true);else convened=playerChair=true;}
            case 2->playerChair=true;
            case 3,4,5,6->{
                if(i<0||i>=3||motions[i]!=0)return;
                if(a==6){c.gold-=6*S;funded=true;}
                int m=motions[i]=Math.min(a-2,3);
                Folio.reply(c,-1,place,TITLE[i],MOTION[i*3+m-1][3]);
            }
            case 7,8->{intervention=seatCost(c)*(a==7?1:-1);modifiers[c.career.realm]+=intervention;}
            case 9,10->ballot=a-8;
            case 11->vote(c);
        }
    }
    private static boolean range(int[] a,int n,int lo,int hi){
        if(a==null||a.length!=n)return false;
        for(int i:a)if(i<lo||i>hi)return false;
        return true;
    }
    boolean valid(Campaign c){
        if(open<0||place<-1||place>=48||last<0||last>c.day()||next<0||report<0||report>c.day()||
           prior<0||prior>=48||open>0&&place<0||chair< -1||chair>CROWN||rollCountry< -1||rollCountry>CROWN||failures<0||result<0||result>3||
            ballot<0||ballot>2||record==null||record.length!=9||edition<0||rescind<0||expires<0||
            ((seats|yea|represented|display)&~511)!=0||(yea&~represented)!=0||(display&~represented)!=0)return false;
        for(int i=0;i<9;i++)if(has(represented,i)&&(record[i]==null||record[i].length()>160))return false;
        return range(motions,3,0,3)&&range(agenda,3,result==0?0:1,3)&&range(aid,9,0,Integer.MAX_VALUE)&&
            range(modifiers,9,-5,17)&&range(envoy,9,-1,15)&&range(finalValue,9,-200,300)&&
            (!c.compact.finalPeace()||result==3&&expires>0);
    }
}
