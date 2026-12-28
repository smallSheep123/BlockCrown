package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;

import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.FrontEvents.*;
import static cn.blockcrown.sim.FrontTreaties.*;
import static cn.blockcrown.sim.WarCouncil.S;

/** No callback or option is stored on a client. Every sheet, including a
 * disabled option's reason, can be reconstructed from a campaign snapshot. */
final class FrontReport {
    private FrontReport(){}
    static final String[] TITLE={
        "掺沙的粮","第二把火","秋收令","断木和约",
        "沉船里的铁","无声的警钟","老狮出城","开链和约",
        "第九页","松针驿断炊","封港表决","清账和约",
        "空鞍","赭岩断水","大角会猎","共井和约"
    };
    static final String[] EVIDENCE={"沙袋","双印货单","第九页","牧工证词"};
    static String title(Campaign c,int n){return n==B2&&alarm(c)?"警钟":TITLE[n];}
    static final String[][] LABEL={
        {"把粮袋送给芮娜","交给乌尔夫","卖给粮官","当众过秤"},
        {"救出驿民","抢占木场","许诺守军携械离开"},
        {"回乡收粮","留营","替芮娜呈交田册","雇人收割"},
        {"共管","割让","赎买"},
        {"交给莫德","交给格兰","索取封口钱","公布两国货单"},
        {"逐户叫醒居民","谏言停止熔钟"},
        {"随军","守住渡口","同时出兵","放开退路"},
        {"开链","定费","夺链"},
        {"查雪仓旧账","把缺页消息卖给商会","让安瑟公开验印","私下验印"},
        {"捐赠面包","高价出售面包","护送平民去沉锚村","开军仓","开第九仓","接取运粮","捐赠小麦","高价出售小麦","平民抵达沉锚村"},
        {"携平民证词旁听","出资补偿船商","支持封港","取得平民证词"},
        {"实账","抵矿","毁契"},
        {"证明骑手身份","循迹寻人","说是琥砂所杀"},
        {"夜里送水","夺闸","劝守闸官开闸","定时放水"},
        {"比武","主战（帐绳 +1 根）","主和（帐绳 −1 根）","礼物（帐绳 +1 根）","礼物（帐绳 −1 根）","礼物（帐绳 +2 根）","礼物（帐绳 −2 根）","会商是战是散"},
        {"共井","牧权","易主"}
    };
    private static final int[][] RANK={
        {0,0,0,3},{0,3,5},{0,0,3,5},{0,0,0},
        {0,0,0,3},{0,5},{1,3,5,3},{0,0,0},
        {0,0,3,0},{0,0,3,5,0,0,0,0,0},{0,3,5,0},{0,0,0},
        {0,0,0},{0,3,3,5},{0,0,0,3,3,3,3,0},{0,0,0}
    };
    static final String[][] TERMS={
        {"白桦驿归银杉，木粮互换","白桦驿归占领者，败方保留故土目标","赤岭付 "+5*S+" 银，白桦驿与法理归赤岭"},
        {"海崖村归河誓，拆链通商","海崖村归河誓，每周得 "+3*S/10+" 银，暮砧粮储 +0.2 周","海崖村归暮砧，河誓保留故土目标"},
        {"松针驿、旧矿营归霜隘，沉锚村归碧湾，霜隘以铁清偿","旧矿营归霜隘再租给碧湾，其余按占领","债务作废，按占领"},
        {"赭岩驿归琥砂，按日分水","赭岩驿归琥砂，枫原每 16 周付 "+2*S+" 银取得牧权","赭岩驿归占领者，败方保留故土目标"}
    };
    private static int venue(Campaign c,int one,int two){
        return usable(c,one)?one:usable(c,two)?two:-1;
    }
    static int venue(Campaign c,int n,Event e){
        if(treatyNode(n))return c.fronts.deals[n/4].meeting(c,n/4);
        return switch(n){
            case A1->venue(c,9,11);
            // The defensive actions are offered while the troops are gathering.
            case A2,B2->c.war.burned(c,e.site)?-1:e.site;
            case B1->venue(c,23,19);
            case B3->FrontCrossing.venue(c);
            case C1->e.order==1?31:venue(c,25,31);
            case C2->e.order==3?32:venue(c,28,24);
            case D1->venue(c,44,40);
            case D3->c.sites.get(42).faction==side(c,7)&&usable(c,42)?42:c.sites.get(43).faction==side(c,7)&&usable(c,43)?43:-1;
            default->usable(c,e.site)?e.site:-1;
        };
    }
    static int cost(Campaign c,int n,int act){
        return switch(n){
            case A3->act==4?2*S:0;
            case C1->act==1&&!old(c,4)?S/2:0;
            case C3->act==2?3*S:0;
            case D3->act==6||act==7?2*S:act==4||act==5?S:0;
            default->0;
        };
    }
    static boolean passes(Campaign c,int n,int side){
        side=side(c,side);
        return c.career.rank==7&&c.career.realm==side||
                c.compact.proposal(c,side,false)+(n==D2?water(c):0)>=50;
    }
    static int receipt(Campaign c,int n,Event e){
        if(c.compact.witnessed(n/4))return -1;
        if(n==A1&&e.choice==2)return 5;
        if(n==B1&&(e.choice==1||e.choice==2))return e.choice==1?2:7;
        return -1;
    }
    private static boolean privateStamp(Campaign c,int n){
        return n==C1&&c.fronts.witness&&!c.compact.witnessed(2);
    }
    private static int copySite(Campaign c,int n,Event e){
        if(privateStamp(c,n))return 31;
        int hero=receipt(c,n,e);
        return hero<0?-1:Dominion.SEATS[hero];
    }
    private static boolean known(Campaign c,int n,Event e){
        if(c.day()>=e.known||here(c,e.site)||c.career.realm==side(c,e.side)||here(c,venue(c,n,e)))return true;
        return switch(n){
            case A1->here(c,11);
            case B2->here(c,15);
            case C1->here(c,31);
            case C2->here(c,24);
            case C3->here(c,32)||here(c,28);
            case D1->here(c,40);
            default->false;
        };
    }
    static void list(Campaign c,FrontEvents ledger,List<Entry> out){
        for(int f=0;f<4;f++){
            boolean active=ledger.returns[f].active(c,f);
            if(active)ledger.returns[f].list(c,f,out);
            for(int n=treaty(f);n>=f*4;n--){
                Event e=ledger.events[n];
                if(e==null)continue;
                if(e.active(c)&&known(c,n,e)){
                    String date=e.until==Integer.MAX_VALUE?"口供":"余 "+(e.until-c.day())+" 日";
                    out.add(new Entry(BASE+n,title(c,n),WAR[f]+"，"+date,side(c,e.side),e.until!=Integer.MAX_VALUE));
                    active=true;
                }else if(!e.open()&&copySite(c,n,e)>=0)out.add(new Entry(BASE+n,TITLE[n],"取回旁证",side(c,e.side),false));
            }
            if(!active)out.add(new Entry(BASE+treaty(f),WAR[f],state(c,f),a(c,f),false));
        }
    }
    private static String state(Campaign c,int f){
        int x=a(c,f),y=b(c,f),days=c.war.truce(x,y)-c.day();
        if(c.war.suspended(x,y))return "临时停战剩余 "+Math.max(0,days)+" 日";
        return c.domain.hostile(x,y)?c.country(x)+"战争分 "+c.war.score(x,y)+" 点":days>0?"停战剩余 "+days+" 日":"和平";
    }
    private static void nationLines(Campaign c,int side,List<String> lines){
        var p=c.war.nations[side];
        String name=c.country(side);
        lines.add(BookRows.line(name+"军令",c.war.strategy(c,side)));
        lines.add(BookRows.line(name+"厌战",p.wear+" 点"));
        lines.add(BookRows.line(name+"粮储",p.food/10+"."+p.food%10+" 周"));
    }
    static Sheet page(Campaign c,FrontEvents ledger,int n){
        int f=n/4;
        Event e=ledger.events[n];
        List<String> lines=new ArrayList<>();
        String subtitle=c.country(a(c,f))+"与"+c.country(b(c,f));
        boolean fighting=c.domain.hostile(a(c,f),b(c,f))&&!c.war.suspended(a(c,f),b(c,f));
        String score=BookRows.line(c.country(a(c,f))+"战争分",c.war.score(a(c,f),b(c,f))+" 点");
        subtitle+=fighting?"（交战中）":"（"+state(c,f)+"）";
        // Keep the speaker and the actual meeting place ahead of the figures.
        boolean active=e!=null&&e.active(c)&&known(c,n,e);
        if(!active){
            if(fighting)lines.add(score);
            if(e!=null&&!e.open()&&copySite(c,n,e)>=0){
                int site=copySite(c,n,e);
                lines.add(BookRows.line("取证地点",c.sites.get(site).name));
                lines.add(BookRows.line("可取回旁证",EVIDENCE[f]));
                return new Sheet(TITLE[n],subtitle,lines.toArray(String[]::new),site,side(c,e.side),-1,options(c,ledger,n));
            }
            nationLines(c,a(c,f),lines);nationLines(c,b(c,f),lines);
            lines.add(BookRows.line(c.sites.get(land(f)).name+"归属",c.country(c.sites.get(land(f)).faction)));
            lines.add(BookRows.line("双方关系",c.war.relation(a(c,f),b(c,f))+" 点"));
            if(ledger.signed(f)){
                int t=ledger.deals[f].term;
                lines.add(BookRows.line(TITLE[treaty(f)],LABEL[treaty(f)][t-1]));
                lines.add(TERMS[f][t-1]);
                if(!ledger.ended(c,f))lines.add("旧约收益暂停");
            }
            return new Sheet(WAR[f],subtitle,lines.toArray(String[]::new),land(f),a(c,f),-1,NONE);
        }
        int site=venue(c,n,e);
        if(site<0)site=e.site;
        int speaker=FrontLines.introduce(c,n,lines);
        String where=c.sites.get(site).name;
        if(n==A1&&site==9)where+="或磨坊湾";
        if(n==C1&&site==25)where+="或青釉城";
        if(n==C2&&site!=24&&e.order!=3&&!ledger.ninth)where+="或白炬关";
        if(n==D1&&site==44)where+="或赭岩驿";
        lines.add(BookRows.line(e.until==Integer.MAX_VALUE?"取得矿户口供":"办理地点",where));
        if(e.until!=Integer.MAX_VALUE){
            lines.add(BookRows.line("办理期限","第 "+e.until+" 日前"));
            lines.add(BookRows.line("剩余时间",(e.until-c.day())+" 日"));
        }
        if(fighting)lines.add(score);
        if(treatyNode(n)){
            lines.add("聚落归属只调整交战双方所占之地，第三国占领不变");
            ledger.deals[f].lines(c,f,lines);
        }
        if(n==B3){
            var leader=Dominion.lord(c,7);
            if(leader!=null){
                var point=c.sites.get(site);
                int distance=(int)Math.ceil(Math.hypot(leader.x-point.x,leader.y-point.y));
                lines.add(BookRows.line("格兰军团",leader.count+" 人"));
                lines.add(BookRows.line("军团位置",distance==0?"已到渡口":"距渡口 "+distance+" 格"));
            }
            if(e.order!=0){
                String order=LABEL[n][(e.order&15)-1];
                lines.add(BookRows.line("当前行动",order));
                lines.add(e.withdrawn?"已离场。":ledger.mission==n?"会战中。":c.paused?"按空格继续等待。":"留在渡口等待会战。");
            }
        }
        if(n==C2){
            int supply=c.war.nations[side(c,4)].food;
            if(e.order==3){
                lines.add(BookRows.line("剩余平民",ledger.evacuees+"%"));
                lines.add("须有过半平民抵达。");
            }else{
                lines.add(BookRows.line("粮储",supply/10+"."+supply%10+" 周"));
                lines.add(BookRows.line("已交粮食",ledger.batches+"/4 批"));
                lines.add("至少交付 2 批粮食，粮储须达到 3 周。");
            }
        }
        if(n==C3)lines.add(BookRows.line("封港票数",votes(c)+"/5 票"));
        if(n==D3)lines.add(BookRows.line("支持托岚的帐绳",Math.min(8,Math.max(0,support(c)+ledger.gifts+ledger.duel))+"/8 根"));
        int proposing=switch(n){case A3->0;case B2->3;case C2->4;case D2->6;default->-1;};
        if(proposing>=0&&c.career.realm==side(c,proposing)&&c.career.rank>=3){
            int power=side(c,proposing);
            lines.addAll(c.compact.proposalRows(c,power,false));
            if(n==D2&&water(c)>0){
                lines.add(BookRows.line("泽娜加成","+"+water(c)+" 点"));
                lines.add(BookRows.line("最终提案值",(c.compact.proposal(c,power,false)+water(c))+" 点"));
            }
        }
        return new Sheet(title(c,n),subtitle,lines.toArray(String[]::new),site,side(c,e.side),speaker,options(c,ledger,n));
    }
    private static boolean at(Campaign c,int site){return here(c,site)&&usable(c,site);}
    private static int location(Campaign c,int n,int act,Event e){
        if(n==A1&&at(c,11))return 11;
        if(n==B2&&act==2)return 15;
        if(n==C1)return act==1?25:31;
        if(n==C2&&act==5)return 24;
        if(n==C3&&act==4)return at(c,32)?32:28;
        if(n==D1&&at(c,40))return 40;
        return venue(c,n,e);
    }
    private static String blocked(Campaign c,int n,int act,Event e){
        int rank=RANK[n][act-1],realm=origin(c,c.career.realm);
        int who=switch(n){
            case A1 -> act==1?1:act==2?5:-1;
            case A3 -> act==3?1:-1;
            case B1 -> act==1?2:act==2?7:-1;
            default -> -1;
        };
        if(who>=0&&!FrontLines.present(c,who))return Dominion.LORDS[who]+"不在";
        if(n==A2&&!c.domain.hostile(side(c,0),side(c,2)))return "两国已经停战";
        if(c.career.rank<rank)return "需要"+Career.RANK[rank]+"以上";
        if(n==C2&&act==5&&c.sites.get(24).faction!=side(c,4))return "白炬关已失守";
        if(n==D1&&act==3&&(returned(c)||c.stories.choice(7,3)==1&&!c.stories.failed(7,3)))
            return "村里都听过那句口信";
        int site=location(c,n,act,e);
        if(site<0)return "会场不可用";
        if(!here(c,site))return n==C3&&act==4?"请到松针驿或沉锚村":"请到"+c.sites.get(site).name;
        if(n!=A2&&!(n==B2&&act==1)&&!usable(c,site))return "当地受围或焚毁";
        switch(n){
            case A1->{if(act==4&&realm==2)return "敌方不可过秤";}
            case A2->{
                if(act==2&&front(realm)!=0)return "须在赤岭或银杉任职";
                if(act==3){
                    int defender=c.sites.get(site).faction;
                    if(realm<0||rival(origin(c,defender))!=realm||!c.domain.hostile(c.career.realm,defender))return "须为攻方将军";
                }
            }
            case A3->{if((act==2||act==3)&&realm!=0)return "须效力赤岭";}
            case B2->{if(act==2&&realm!=3)return "须效力暮砧";}
            case B3->{
                if(act==4?realm!=1:realm!=3)return act==4?"须效力河誓":"须效力暮砧";
                var lion=Dominion.lord(c,7);
                if(!inService(c,7)||lion.count<=0||lion.camp>=0)return "格兰不在军中";
                if(!c.domain.hostile(b(c,1),a(c,1)))return "两国已停战";
                if(act==3&&(c.day()>=e.day+2||10*c.count()<3*lion.count))return "两日内到达，兵力不少于格兰的三成";
            }
            case C1->{
                if(act==3&&c.audience.bonds[11].trust<8)return "需安瑟交情 8 点";
                if(act==4&&!c.fronts.witness)return "先在霜镜城取得口供";
                if(act==4&&c.audience.bonds[11].trust<8&&c.renown<40)return "需安瑟交情 8 点或声望 40 点";
            }
            case C2->{
                if(act==5&&c.stories.tasks.keys())return TradeRoutes.keys(c,24);
                if(act==4&&realm!=4)return "须效力霜隘";
                if(act==4&&!passes(c,n,4))return "需提案值 50 点";
                if(act==5&&c.stories.stage(4)<2)return "需完成赫娅第二章";
                if(act==5&&c.domain.hostile(side(c,4),c.career.realm))return "敌方不可开仓";
                if(act==1||act==2||act==7||act==8){
                    int good=act>=7?1:0;
                    if(c.cargo[good]<FrontActions.batch(c,good))return Campaign.GOODS[good]+"不足";
                }
            }
            case C3->{
                if(act==1&&!c.fronts.civilians)return "请到松针驿或沉锚村取证";
                if(act==1&&realm==4&&c.renown<20)return "霜隘使者需声望 20 点";
                if(act==3&&realm!=5)return "须效力碧湾";
            }
            case D1->{
                if(act==1&&!identified(c))return "需旧案公开，或乌岱第三章未压下口信";
                if(act==3&&realm==6)return "琥砂任职者不可";
            }
            case D2->{
                if(act==1&&c.hour()>=6&&c.hour()<18)return "须夜间出发";
                if(act==2&&realm==6)return "限枫原或中立";
                if(act>=3&&realm!=6)return "须效力琥砂";
            }
            case D3->{
                if(realm==6)return "琥砂任职者不能参加";
                if(act==1&&realm!=7&&c.renown<10&&!together(c,7))return "需声望 10 点或乌岱引荐";
            }
        }
        return missing(c,cost(c,n,act));
    }
    private static String hint(Campaign c,int n,int act){
        int silver=cost(c,n,act);
        if(silver>0)return "支付 "+silver+" 银";
        if(n==A1&&act==3)return "收取 "+S/2+" 银";
        if(n==B1&&act==3||n==C1&&act==2)return "收取 "+S+" 银";
        if(n==A3&&act==1)return "军功 −3 点";
        if(n==C2&&(act==1||act==2||act==7||act==8)){
            int good=act>=7?1:0;
            String batch="交付 "+FrontActions.batch(c,good)+" 份"+Campaign.GOODS[good]+"，粮储 +0.5 周";
            if(act==2||act==8)return batch+"，得 "+S+" 银"+(c.fronts.priceTaken?"":"，该国声誉 −5 点，逐利 +1 次");
            return batch+"，声望 +3 点";
        }
        if(n==C2&&act==6)return "期限延至第 "+(c.fronts.events[C2].day+14)+" 日前";
        if(n==C2&&act==4)return "全国忠诚 +12 点，军队士气 −10 点";
        if(n==C2&&act==5)return "白炬关忠诚 +10 点，"+c.country(side(c,4))+"粮储 +3 周，王权 −15 点";
        if(n==C3&&act==1)return "声望达到 30 点可投否决票";
        if(n==D2&&act>=3||n==A3&&act==3||n==B2&&act==2)
            return FrontLines.governs(c,n==D2?6:n==B2?3:0)?"王令":"提案值需达到 50 点";
        return RANK[n][act-1]>0?Career.RANK[RANK[n][act-1]]+"以上":"";
    }
    private static boolean show(FrontEvents f,int n,int act){
        Event e=f.events[n];
        if(n==B3&&e.order!=0)return false;
        if(n==C1&&e.order==1)return act>=3;
        if(n==C2){
            if(e.order==3)return act==9;
            if(act==9)return false;
            if(act==5)return !f.ninth;
            if(act==6||act==3||act==4)return e.order==0;
            return f.batches<4;
        }
        if(n==C3&&act==4)return !f.civilians;
        if(n==D3){
            if(act==1)return f.contest==0;
            if(act==2||act==3)return f.contest==1;
            if(act==8)return f.contest!=1&&(f.gifts!=0||f.contest!=0);
            return f.gifts==0||f.gifts==1&&act==4||f.gifts==-1&&act==5;
        }
        return true;
    }
    static Stories.Option[] options(Campaign c,FrontEvents f,int n){
        Event e=f.events[n];
        if(e==null||f.mission>=0)return NONE;
        int id=BASE+n;
        if(!e.open()){
            int site=copySite(c,n,e);
            if(site<0)return NONE;
            int hero=receipt(c,n,e);
            String lock=hero>=0&&!FrontLines.present(c,hero)?Dominion.LORDS[hero]+"不在":!at(c,site)?"请到"+c.sites.get(site).name:hero<0?blocked(c,C1,4,e):
                c.audience.bonds[hero].trust<8?"交情须达到 8":"";
            return new Stories.Option[]{option(id,e.edition,hero<0?31:30,hero<0?"私下验印":"取回拓本",EVIDENCE[n/4],lock)};
        }
        if(!e.active(c)||!known(c,n,e))return NONE;
        if(n==A3&&c.war.nations[side(c,0)].ruler==1)return NONE;
        if(treatyNode(n))return f.deals[n/4].options(c,n/4,e);
        List<Stories.Option> list=new ArrayList<>();
        for(int act=1;act<=LABEL[n].length;act++){
            if(!show(f,n,act))continue;
            String label=LABEL[n][act-1],lock=blocked(c,n,act,e);
            if(n==B2&&act==2&&FrontLines.governs(c,3))label="下令停止熔钟";
            if(FrontBattle.type(n,act)>0){
                String reason=lock.isEmpty()?c.mission.blocked(c):lock;
                list.add(option(id,e.edition,act,label+"（亲自）",n==B3?"会合后进入实战":"进入实战",reason));
                double r=FrontBattle.ratio(c,n,act);
                String grade=r>=1?"成功":r>=.8?"部分成功":"失败";
                list.add(option(id,e.edition,act+16,label+"（指挥）","兵力比 "+(int)(100*r)+"%，预计"+grade,lock));
            }else list.add(option(id,e.edition,act,label,hint(c,n,act),lock));
        }
        return list.toArray(Stories.Option[]::new);
    }
}
