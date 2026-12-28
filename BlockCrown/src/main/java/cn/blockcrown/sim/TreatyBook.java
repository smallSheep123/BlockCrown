package cn.blockcrown.sim;

import java.util.List;
import java.util.StringJoiner;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Compact.has;
import static cn.blockcrown.sim.FrontEvents.treaty;

/** The treaty ledger is a view onto Compact, not a second negotiation.
 * Publishing a case delegates every political effect to Compact.publish. */
final class TreatyBook {
    private TreatyBook(){}
    private static final int INDEX=400,CASES=401,COPIES=410;
    private static final String[] LAND={"赤岭","河誓","银杉","暮砧","霜隘","碧湾","琥砂","枫原"};
    private static final String[] ITEM={"第十七件军衣","渡口账","鹿道图","钟舌矛头","九仓清册","真潮表","闸井图","铜扣与口信"};
    private static final String[] QUALITY={"未取得","副证（证力 1 点）","原证（证力 2 点）"};
    private static final String[] OBTAIN={
        "赤岭抄本夹在一本旧粮册里，纸边沾着麦麸。","河誓抄本卷在海图筒里，纸有点潮，一股海水味。",
        "银杉抄本压在一摞年轮标本底下，纸又干又硬。","暮砧抄本烧焦了一角，像是扔进火里又抢出来的。",
        "霜隘抄本冻在柜底，揭了半天才揭下来，字没有坏。","碧湾抄本每页都编了号，写错的地方也另外登记了。",
        "琥砂抄本藏在井册里，每一页都有水渍。","枫原抄本缝在马鞍里，上头的印磨得只剩半枚。"};
    private static final String[] COMPARE={
        "原文是“丰年供粮”，这一份写成了“余粮之年”。","“渡口免税”后面，多出四个字：“护航另计”。",
        "原文是“每年供木”，这一份写成“每年可供木”，多了一个“可”字。","原文有一句“民用铜铁不得充军”，这一份整句没了，纸上还有刀刮的印子。",
        "原文是“免息”，这一份改成了“免还”，连本带利都不用还了。","原文是“不计息”，这一份改成“缓计息”，利息往后还得算。",
        "原文说边井“共用”，这一份改成“共管”，打水就得先问管井的人。","原文只写“寻人”，这一份后面添了“寻物”。照这么写，丢了牛也能越界去找。"};
    private static final String[] MILESTONE={"同一枚印","四种真话","缺席的两页","念出声来"};
    private static final String[] NOTE={
        "两份抄本盖的是同一枚印，里头的话却对不上。","四份摆在一起就看出来了。各国都说自家抄本是真的，可哪一份都动过字。",
        "摊到第六份，长桌已经快铺满了，只给最后两份留了空。","八处改字都找到了。没有谁在背后指使，八国各改了各的。"};
    private static final String[] BONUS={"可逐份处置","和谈接受值 +10 点","声望达到 60 点可召集会盟","复原原文，满足一项真约条件"};
    private static final String[] WITNESS={
        "《掺沙的粮》交给芮娜或当众过秤。交给乌尔夫后，交情达到 8 点可取回拓本。",
        "《沉船里的铁》公布两国货单。交给莫德或格兰后，交情达到 8 点可取回拓本。",
        "《第九页》在青釉城找安瑟验印。公开验印需队正以上、交情 8 点。私下验印需先有口供，另需交情 8 点或声望 40 点。",
        "《空鞍》在渡鸦驿或赭岩驿选择循迹寻人。"};
    private static final String[] SEND={
        "共管的战争分界限由 20 升到 30。","定费与夺链的界限由 15 升到 25。",
        "允许默认选择实账。","易主界限由 25 升到 35。未易主时选共井。"};
    private static final String WARNING="烧了就没了，八份抄本再也凑不齐。";
    private static final String BREACH="你收了封口钱，回头又把抄本公开了。这两件事，对方都会记着。";
    private static String status(Compact q,int side){
        if(has(q.discarded(),side))return "已焚毁";
        if(!has(q.copies,side))return "未取得";
        if(q.exposed(side))return q.paid(side)?"索银后公开":"已公开";
        return q.paid(side)?"已索银":"已收好";
    }
    private static boolean pending(Campaign c,int side){
        return (c.compact.confirmCopy&15)==side+1&&c.time<c.compact.confirmUntil;
    }
    private static boolean unlocked(Compact q){
        return Integer.bitCount(q.copies|q.discarded())>=2;
    }
    private static int office(Campaign c,int side){
        int lord=c.war.nations[side].ruler;
        return c.compact.actor(c,lord>=0?lord:GENERAL[side]);
    }
    private static int seat(Campaign c,int side){
        int hero=office(c,side);
        if(hero>=0)return Stories.seat(c,hero+8);
        return WarRoutes.capital(c,side);
    }
    private static boolean meeting(Campaign c,int f){
        return here(c,21)||here(c,seat(c,WEST[f]))||here(c,seat(c,EAST[f]));
    }
    private static String present(Campaign c,int side){
        int lord=office(c,side);
        if(lord<0){
            int capital=WarRoutes.capital(c,side);
            if(capital<0)return "该国暂无驻地";
            return here(c,capital)?"":"前往"+Folio.site(c,capital)+"见代理人";
        }
        if(!here(c,seat(c,side))&&!Audience.close(c,Dominion.lord(c,lord)))
            return "到"+Folio.site(c,seat(c,side))+"，或追上"+LORDS[lord]+"的军团";
        return "";
    }
    private static String disposition(Campaign c,int f){
        var q=c.compact;
        return switch(q.outcome(f)){
            case Compact.OPEN->"已公开";
            case Compact.SOLD->q.buyer[f]==0?"已出售":"已售予"+LAND[q.buyer[f]-1];
            case Compact.HELD->"已压下";
            default->q.canShow(c,f)?"可对证":q.weight(f)>0?"保留":"待取证";
        };
    }
    static void list(Campaign c,List<Entry> out){
        var q=c.compact;
        out.add(new Entry(INDEX,"八份抄本","在手 "+Integer.bitCount(q.copies)+"/8 份，已公开 "+q.revealed()+" 份",-1,false));
        for(int f=0;f<4;f++){
            String state=disposition(c,f)+"，"+(c.fronts.signed(f)?"已签约":"证力 "+q.weight(f)+" 点");
            out.add(new Entry(CASES+f,WAR[f]+"案证",state,WEST[f],q.canShow(c,f)&&meeting(c,f)));
        }
        for(int side=0;side<8;side++){
            boolean warn=pending(c,side);
            out.add(new Entry(COPIES+side,LAND[side]+"抄本",warn?"待确认焚毁":status(q,side),side,warn));
        }
    }
    private static Sheet overview(Campaign c){
        var q=c.compact;int held=Integer.bitCount(q.copies);
        var p=new Folio(INDEX,0,"八份抄本","抄本与会盟进度",21,-1,-1);
        p.line(BookRows.line("持有抄本",held+"/8 份")).line(BookRows.line("已公开",q.revealed()+" 份"))
            .line(BookRows.line("已焚毁",Integer.bitCount(q.discarded())+" 份"))
            .line(BookRows.line("公开对证",q.publicCount()+"/4 场"))
            .line(BookRows.line("守约",q.kept+" 次")).line(BookRows.line("破约",q.broken+" 次"))
            .line("会盟只计已公开的抄本。案证和旁证在各自战线对证。");
        if(q.discarded()!=0)p.line("已焚毁抄本，真约不可达成。");
        for(int i=0;i<4;i++){
            int need=2*i+2;
            if(held>=need)p.line("《"+MILESTONE[i]+"》"+NOTE[i]);
            p.line("集齐 "+need+" 份"+(held>=need?"（已达成）":"")+"，"+BONUS[i]+"。");
        }
        p.line("真约还需至少三场公开对证，会盟支持国至少五个。");
        return p.sheet();
    }
    private static String route(Campaign c,int key,int chapter){
        int done=c.stories.stage(key);
        return Stories.name(key)+" "+Math.min(chapter,done)+"/"+chapter+
            (key<8?" 章":" 幕")+(done>=chapter&&c.stories.failed(key,chapter)?"（未成功）":"");
    }
    private static void sources(Campaign c,Folio p,int side){
        p.line("以下任一途径可取得抄本。")
            .line(route(c,KING[side]+8,2)).line(route(c,GENERAL[side]+8,3))
            .line(route(c,side,4)+"（结局未决裂）")
            .line("亲自攻占"+Folio.site(c,CAPITAL[side]));
    }
    private static Sheet copy(Campaign c,int side){
        var q=c.compact;
        int lord=office(c,side);
        boolean confirm=pending(c,side),found=has(q.copies,side),burned=has(q.discarded(),side);
        int rev=(q.confirmCopy*8)+(confirm?4:0)+(q.paid(side)?2:0)+(q.exposed(side)?1:0);
        var p=new Folio(COPIES+side,rev,LAND[side]+"抄本",nation(side)+"（"+status(q,side)+"）",
            found?seat(c,side):CAPITAL[side],side,lord<0?-1:lord+8);
        if(burned)return p.line("抄本已焚毁，无法再次取得。").sheet();
        if(!found){sources(c,p,side);return p.sheet();}
        if(confirm){
            p.line(WARNING).line("焚毁后无法恢复。确认在一个战役日内有效。");
            return p.add(5,"确认焚毁","该国声誉 +25 点，真约永久关闭",present(c,side))
                .add(4,"暂时收好","取消焚毁").sheet();
        }
        p.line(OBTAIN[side]).line(COMPARE[side]);
        if(q.exposed(side))return p.line(q.paid(side)?BREACH:"抄本贴上了城门。识字的人念，不识字的围着听，念快了还有人喊慢点。").sheet();
        if(!unlocked(q))return p.line("取得第二份抄本后可逐份处置。").sheet();
        if(q.paid(side))p.line("索过银再公开，破约 +1 次，该国会盟支持 −10 点。");
        boolean first=q.revealed()==0;
        p.add(1,"公开这一份",first?"各国忠诚 −5 点，厌战 +10 点，守约 +1 次":"该国忠诚 −5 点，厌战 +3 点");
        if(!q.paid(side))p.add(2,"向该国索银","得 120 银，统治者交情 −4 点，逐利 +1 次");
        p.add(3,"当面焚毁","该国声誉 +25 点，需确认",present(c,side));
        return p.add(4,"暂时收好","保留在手，日后处置").sheet();
    }
    private static String generalRoute(int side){
        int id=GENERAL[side];
        StoryText.Chapter chapter=StoryText.ALL[id+8].chapters()[1];
        StringJoiner labels=new StringJoiner("或");
        for(int i=0;i<chapter.answers().length;i++)
            if(CourtActs.evidence(100*id+21+i))labels.add(chapter.answers()[i].label());
        return LORDS[id]+"第二幕《"+chapter.title()+"》选择"+labels;
    }
    private static void exhibit(Campaign c,Folio p,int side){
        String exhibit=c.stories.tasks.exhibit(side);
        if(!exhibit.isEmpty())p.line(BookRows.line(LAND[side],exhibit));
        else p.line(BookRows.line(ITEM[side],QUALITY[c.compact.proof(side)])).line(route(c,side,3));
        if(c.compact.proof(side)<2)p.line("副证可从以下途径取得。").line(generalRoute(side));
    }
    private static void evidence(Campaign c,Folio p,int f){
        var q=c.compact;
        exhibit(c,p,WEST[f]);exhibit(c,p,EAST[f]);
        String witness=FrontReport.EVIDENCE[f];
        p.line(BookRows.line("旁证（"+witness+"）",q.witnessed(f)?"证力 1 点":"未取得"));
        if(!q.witnessed(f)){
            p.line(WITNESS[f]);
            var event=c.fronts.events[4*f];
            if(event!=null&&!event.open()&&FrontReport.options(c,c.fronts,4*f).length==0)
                p.line("该事件已结束。两侧案证仍可单独达到对证条件。");
        }else if(c.fronts.deals[f].delivered)p.line("已送证。"+SEND[f]);
        else p.line("可在战线和谈中送证。"+SEND[f]);
        if(q.outcome(f)==0){
            p.line("人物线与实地查访可得案证。同一案证取最高效力，另有口供、腰牌可作旁证。");
            if(f==0)p.line("只录陆仓口供、替苔雁隐瞒，各只算副证。");
            if(f==1)p.line("钟舌改铸军械后只算副证。");
        }
    }
    private static String reason(Campaign c,int f){
        var q=c.compact;
        for(int side:new int[]{WEST[f],EAST[f]})if(q.proof(side)==0)return "缺少"+ITEM[side];
        if(!q.canShow(c,f))return "证力须达 3 点，或凭声望 40 点担保";
        if(!meeting(c,f))return "请到双方君主驻地或白石渡";
        return "";
    }
    private enum Hearing {
        RECORDED("会盟已签约，只补录档案",""),
        NEW("停战四周，双方厌战 +10 点","两边答应先停战，可弓箭都还留在手边。"),
        PEACE("双方厌战 +10 点，召集和谈","仗已经停了，两边各抄了一份带回去，留待和谈时再议。"),
        REVIEW("重议四周，旧约仍有效","和约早就签了。可你带来了新的证词，两边答应坐下来再听一遍。"),
        EXTEND("延长停战 16 周，关系 +10 点","和约早就签了，条款也没什么可改。两边说定，停战再延十六周。"),
        RENEW("旧约重读可重签，交战未止","两边都看过了，仗还没停。想重签，得去旧约会场谈。");
        final String hint,reply;
        Hearing(String hint,String reply){this.hint=hint;this.reply=reply;}
    }
    private static Hearing hearing(Campaign c,int f){
        if(c.compact.finalPeace())return Hearing.RECORDED;
        int a=FrontTreaties.a(c,f),b=FrontTreaties.b(c,f);
        boolean fighting=c.domain.hostile(a,b);
        if(!c.fronts.signed(f))return fighting?Hearing.NEW:Hearing.PEACE;
        if(fighting||c.war.suspended(a,b))return Hearing.RENEW;
        return c.fronts.deals[f].term==1?Hearing.EXTEND:Hearing.REVIEW;
    }
    private static Sheet evidencePage(Campaign c,int f){
        int a=WEST[f],b=EAST[f],t=treaty(f);
        var q=c.compact;
        var treaty=c.fronts.deals[f];
        int rev=16*q.weight(f)+4*q.outcome(f)+treaty.term;
        int place=here(c,seat(c,a))?seat(c,a):here(c,seat(c,b))?seat(c,b):21;
        if(q.publicCase(f)&&c.fronts.active(t))place=treaty.meeting(c,f);
        if(q.outcome(f)==0)rev=(rev*Hearing.values().length+hearing(c,f).ordinal())*49+place+1;
        var p=new Folio(CASES+f,rev,WAR[f]+"案证",disposition(c,f),place,a,-1);
        p.line(BookRows.line("证力合计",q.weight(f)+" 点"));
        if(q.publicCase(f))p.line("第 "+q.published(f)+" 日，两份证词当众摆上了桌，双方都看过了。");
        if(c.fronts.signed(f))p.line("第 "+treaty.day+" 日签约，条款为"+FrontReport.LABEL[t][treaty.term-1]);
        if(c.fronts.active(t)){
            int days=c.fronts.events[t].until-c.day();
            p.line(BookRows.line("战线",FrontReport.TITLE[t])).line(BookRows.line("和谈地点",Folio.site(c,treaty.meeting(c,f))))
                .line(BookRows.line("和谈剩余",Math.max(0,days)+" 天"));
        }else{
            int x=FrontTreaties.a(c,f),y=FrontTreaties.b(c,f),left=c.war.truce(x,y)-c.day();
            if(c.war.suspended(x,y))p.line(BookRows.line("临时停战剩余",Math.max(0,left)+" 天"));
            else if(c.domain.hostile(x,y))p.line(BookRows.line("战况","交战中"))
                .line(BookRows.line(c.country(x)+"战争分",c.war.score(x,y)+" 点"));
            else if(left>0)p.line(BookRows.line("停战剩余",left+" 天"));
            else p.line(BookRows.line("战况","和平"));
        }
        if(q.outcome(f)==0){
            String lock=reason(c,f);
            p.line("可到"+Folio.site(c,seat(c,a))+"、"+Folio.site(c,seat(c,b))+"或白石渡对证。");
            if(!lock.isEmpty())p.line(lock);
            p.add(1,"公开对证",hearing(c,f).hint,lock)
                .add(2,"卖给"+LAND[a],"得 240 银，买方王权 +10 点，另一国声誉 −20 点，逐利 +1 次",lock)
                .add(3,"卖给"+LAND[b],"得 240 银，买方王权 +10 点，另一国声誉 −20 点，逐利 +1 次",lock)
                .add(4,"私下要挟双方","破约 +1 次，逐利 +1 次，两国猜忌各 +20 点",lock)
                .add(5,"保留证物","不改变战局",q.canShow(c,f)?"":lock);
        }
        evidence(c,p,f);
        return p.sheet();
    }
    static Sheet page(Campaign c,int id){
        if(id==INDEX)return overview(c);
        if(id>=CASES&&id<CASES+4)return evidencePage(c,id-CASES);
        return id>=COPIES&&id<COPIES+8?copy(c,id-COPIES):null;
    }
    private static void confirm(Campaign c,int side){
        var q=c.compact;
        int generation=((q.confirmCopy>>>4)+1)&0x7ffff;
        q.confirmCopy=(generation<<4)|(side+1);
        q.confirmUntil=side<0?0:c.time+Campaign.PER_DAY;
    }
    private static void handleCopy(Campaign c,int side,int act){
        var q=c.compact;
        if(act==3){confirm(c,side);c.message=WARNING;return;}
        if(act==4){confirm(c,-1);c.message="你把抄本照原样折好，收了起来。";return;}
        if(act==5&&!pending(c,side))return;
        if(!q.reveal(c,act==5?3:act,side))return;
        confirm(c,-1);
        String text=switch(act){
            case 1->q.paid(side)?BREACH:"抄本贴上了城门。识字的人念给大伙儿听，念到改过的那句，底下骂开了。";
            case 2->"对方很快派人送来银子，没要收据，还嘱咐你别声张。";
            default->"抄本当面烧了。对方一直盯着，等纸全成了灰才开口送客。";
        };
        c.note(RanksTalk.plus(LAND[side]+"抄本",text));
    }
    static void choose(Campaign c,int id,int action){
        if(c.encounter>=0||c.domain.siege>=0)return;
        var sheet=page(c,id);
        if(sheet==null)return;
        for(var o:sheet.options()){
            if((o.packet()&31)!=action||!o.available())continue;
            if(id>=COPIES){handleCopy(c,id-COPIES,action);return;}
            int f=id-CASES;
            if(action==1){
                Hearing h=hearing(c,f);
                if(c.compact.publish(c,f)){
                    String line="两份证词当众摆上了桌，双方的人都凑过来看。"+h.reply;
                    Folio.reply(c,FrontTreaties.a(c,f),sheet.place(),WAR[f],line);
                }
            }else if(action==5)c.message=WAR[f]+"案证已保留。";
            else{
                c.compact.dispose(c,f,action==2?WEST[f]:action==3?EAST[f]:-1);
                String reply=action==4?"两边都答应让步，就是不肯写下来。送你出门的人盯着你看了好一会儿。":
                    "买主当面把证词锁进柜子，数钱时手很快。";
                c.note(RanksTalk.plus(RanksTalk.plus(WAR[f],reply),o.hint()));
            }
            return;
        }
    }
}
