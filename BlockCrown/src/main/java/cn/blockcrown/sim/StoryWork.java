package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.S;
import static cn.blockcrown.sim.Stories.Progress;

/** Executable costs and obligations for each numbered choice. An order never embeds a
 * mutable cost from a client or advances merely because the player opened a page. */
final class StoryWork {
    private StoryWork(){}
    static final int WIN=1,TAKE=2,FIGHT=3,NIGHTS=4,HOLD=5,WALK=6,SWORN=7,FOREST=8,TASK=9;
    private static final int[][] PARTNER_SITES={
        {9,0,9,12},{19,19,21,21},{18,18,9,18},{-1,15,22,15},
        {29,24,29,24},{30,32,32,21},{40,41,41,40},{44,46,46,46}};
    static int partnerSite(int id,int act){return PARTNER_SITES[id][act-1];}
    static final class Plan {
        int price,purse,fame,good=-1,units,wait,event,hold=-1,deadline;
        int[] route={};
        String condition="",how="";
        Plan fee(int tier){
            purse=switch(tier){case 1->S/10;case 2->S/2;case 3->3*S;case 4->10*S;default->30*S;};
            price=tier<=2?purse:purse*2/3;return this;
        }
        Plan reputation(int n){fame=n;return this;}
        Plan cargo(int good,int n){this.good=good;units=n;return this;}
        Plan road(int... stops){route=stops;return this;}
        Plan stay(int hours){wait=hours*PER_HOUR;return this;}
        Plan at(int site){hold=site;return this;}
        Plan end(int days){deadline=days*PER_DAY;return this;}
        Plan trial(int code,String hint){event=code;how=hint;return this;}
        Plan require(boolean ok,String block){if(!ok&&condition.isEmpty())condition=block;return this;}
        Plan night(Campaign c){return require(c.hour()<6||c.hour()>=19,"须在夜里办理");}
        String blocked(Campaign c,int fee){
            if(!condition.isEmpty())return condition;
            if(c.renown<fame)return "声望须满 "+fame+" 点，现有 "+c.renown+" 点";
            if(c.gold<purse+fee)return "还缺 "+(purse+fee-c.gold)+" 银";
            if(good>=0&&c.cargo[good]<units)return "还缺 "+(units-c.cargo[good])+" 份"+GOODS[good];
            if(event==FIGHT&&c.mission.convalescent(c))return "伤退休养中，暂不能亲战";
            return "";
        }
        String hint(Campaign c,int fee){
            var hints=new java.util.StringJoiner("，");
            if(purse>price)hints.add("身上须有 "+(purse+fee)+" 银");
            if(fame>0)hints.add("声望须满 "+fame+" 点");
            if(price+fee>0)hints.add("支付 "+(price+fee)+" 银"+(fee>0?"（含引荐礼）":""));
            if(units>0)hints.add("交付 "+units+" 份"+GOODS[good]);
            if(event==FIGHT&&route.length==0&&hold>=0)hints.add("到"+c.sites.get(hold).name);
            StringBuilder h=new StringBuilder();
            for(int i=0;i<route.length;i++){
                h.append(i==0?"前往":" → ").append(c.sites.get(route[i]).name);
                if(event==FIGHT&&i==0)h.append("，").append(how);
            }
            if(route.length>0)hints.add(h);
            if(wait>0)hints.add((event==WALK?"步行":hold==-2?"等候":"停留")+" "+wait/PER_HOUR+" 小时");
            if(deadline>0)hints.add("限 "+Stories.waitTime(deadline)+" 内办妥");
            if(!how.isEmpty()&&(event!=FIGHT||route.length==0))hints.add(how);
            if(hints.length()==0)return "当场答复，记入往事";
            return hints.toString();
        }
        void pay(Campaign c){
            c.gold-=price;if(good>=0)c.cargo[good]-=units;
        }
    }
    private static boolean throne(Campaign c,int hero){
        return c.compact.decrees.effective(hero/2)==hero/2&&c.war.nations[hero/2].ruler==hero;
    }
    private static boolean mayFight(Campaign c){
        int foe=c.compact.decrees.effective(3);
        return StoryVariants.fighting(c,1,3)&&(c.career.realm<0||c.domain.hostile(c.career.realm,foe));
    }
    static String cease(Campaign c,Progress p){
        if(p.event==WIN&&p.marks==0&&!mayFight(c)||
           p.event==TAKE&&!StoryVariants.fighting(c,0,2)&&!done(c,8,p))
            return "两国已停战，另择他法";
        return "";
    }
    private static int trust(Campaign c,int hero){return c.audience.bonds[hero].trust;}
    private static int shelter(Campaign c){
        for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).town&&c.compact.controls(c,i))return i;
        return -1;
    }
    static Plan plan(Campaign c,int k,int act,int n){
        int code=100*k+10*act+n;
        int context=c.stories.context(c,k,act);
        boolean first=(context&StoryVariants.FIRST)!=0,second=(context&StoryVariants.SECOND)!=0;
        boolean inherited=(context&StoryVariants.INHERITED)!=0;
        if(inherited){
            if(code==1033||code==1933)return new Plan().require(false,"已在你麾下");
            if(code==833||code==932||code==1532||code==1832||code==2033||code==2034||code==2332||
               code==1032&&first)return new Plan().require(false,"王冠已在你头上");
        }
        if(code>=422&&code<=424&&c.fronts.ninth)return new Plan().require(false,"第九仓已经开过");
        if((code==222||code==1231||code==1232||code==1322)&&c.stories.escorting(31))
            return new Plan().require(false,"陆仓还在队中，先送他到赤脊镇");
        if(code==31&&(c.stories.sairWhere()==1&&!c.stories.sairFinal(c)||c.stories.escorting(1231)
                ||c.stories.escorting(1232)||c.stories.escorting(222)||c.stories.escorting(1322)))
            return new Plan().require(false,"赛尔还在路上，先把人交出去");
        if(code>=1231&&code<=1232&&c.stories.taskCode(13)==1322)return new Plan().require(false,"赛尔仍在押送途中");
        if(code==1322&&(first||second))return new Plan().require(false,first?"赛尔已交赤岭":"赛尔已流放");
        Plan journey=ChapterTasks.plan(c,code);
        if(journey!=null)return journey;
        Plan p=new Plan();
        if(k<8){
            boolean sold=c.tales.links[k].outcome==Tales.SELL;
            var a=c.tales.links[k].aftermath;
            boolean stitched=a!=null&&a.choice==Tales.AID;
            boolean missing=c.stories.choice(0,3)==3||c.stories.failed(0,3);
            boolean lease=sold&&c.stories.choice(1,3)!=4;
            boolean exposed=c.stories.tasks.exposed(c);
            switch(code){
                case 11->p.fee(1).stay(12);
                case 21->p.require(stitched,"战后未选绣名").road(12);
                case 22->p.require(!stitched,"衣上已有姓名").road(13);
                case 31->p.road(1);
                case 33->p.require(throne(c,0),"侯爵已不在位").road(1);
                case 32->p.stay(24);
                case 41->p.require(!missing,"陆仓已失踪").fee(2);
                case 42->p.require(!missing,"陆仓已失踪").trial(0,"任职同行时每日另付 1 银");
                case 43->p.require(missing,"陆仓仍平安");
                case 111->p.stay(12);
                case 121->p.stay(24);
                case 122->p.night(c);
                case 123->p.fee(1);
                case 131->p.stay(24);
                case 133->p.fee(2);
                case 134->p.require(sold,"未曾独占渡契").stay(24);
                case 141->p.fee(2);
                case 142->p.require(!lease,"手中仍有渡契").trial(0,"任职同行时每日另付 1 银");
                case 143->p.require(lease,"手中没有渡契");
                case 211->p.trial(0,"士气 −5");
                case 212->p.stay(24);
                case 222->p.require(c.stories.canTrap(c),"赛尔已不在林子里").trial(FIGHT,"设伏后亲战，有伤亡风险");
                case 231->p.stay(24);
                case 241->p.stay(48);
                case 242->p.trial(0,"同行时每日另付 1 银");
                case 243->p.require(exposed,"没有被当众揭穿的隐瞒");
                case 321->p.stay(24);
                case 331->p.require(mayFight(c),
                    "停战期间无法从暮砧军缴获").trial(WIN,"再胜暮砧军一场");
                case 332->p.fee(2);
                case 333->p.reputation(20).cargo(5,1);
                case 341->p.fee(2).stay(72);
                case 342->p.stay(24);
                case 411->p.cargo(0,4).stay(24);
                case 412->p.cargo(0,4).reputation(10);
                case 413->p.cargo(0,4);
                case 421->p.require(first||second||!sold,"钥匙在包税人手中").at(24).stay(24);
                case 422->p.require(sold,"钥匙已交给各户").fee(2);
                case 423->p.night(c);
                case 424->p.reputation(40);
                case 431->p.cargo(0,4).road(28,29);
                case 432->p.cargo(0,4).road(28,27);
                case 433->p.cargo(0,6).road(27,28,29).at(29).stay(48);
                case 443->p.require(!c.fronts.ninth,"第九仓已经开放，无粮可占");
                case 511->p.trial(0,ChapterTasks.LITERAL);
                case 521->p.require(c.hour()>=5&&c.hour()<10||c.hour()>=17&&c.hour()<22,"退潮时段为 5–10 时或 17–22 时").stay(2);
                case 522->p.fee(1).stay(6);
                case 531->p.require(!sold||c.stories.refunded(k),"先退还旧案分红");
                case 532->p.night(c);
                case 611,612->{if(n==2)p.fee(1);p.trial(NIGHTS,"在赭岩驿连续守两个夜晚");}
                case 621->p.fee(1).stay(12);
                case 622->p.stay(24);
                case 633->p.fee(3).stay(240).at(-2);
                case 641->p.fee(2);
                case 643->p.require(!c.fronts.agreedWater(c),"水闸已有约定")
                    .require(StoryVariants.fighting(c,6,7),"琥砂与枫原须正在交战")
                    .require(c.compact.controls(c,41)||c.career.realm==c.compact.decrees.effective(6)&&c.career.rank>=4,
                        "须控制陶渠村，或任琥砂校尉以上");
                case 711->p.stay(24).at(-2).trial(WALK,"地图行军或在 3D 下马步行，驻足与随军不计");
                case 712->p.trial(FIGHT,"击退尾随者，有伤亡风险");
                case 721->p.night(c).stay(8);
                case 722->p.reputation(10).trial(FIGHT,"保护作证牧户");
                case 723->p.fee(1);
                case 732->p.require(!c.compact.absent(c,14)&&c.sites.get(42).faction==c.compact.decrees.effective(7),"托岚不在大角城").road(42);
                case 741,742->{if(c.stories.choice(7,3)==3)p.price=p.purse=2*S;}
            }
            if(k==2&&act==2&&c.stories.choice(2,1)==2)p.wait+=PER_DAY;
            if(k==2&&act==4&&n<3&&exposed)p.how="当众辩护，声望减少 5 点";
            if(p.event==FIGHT)p.at(partnerSite(k,act));
            return p;
        }
        switch(code){
            // 赤岭. The militia and court stories use different locations even under the same flag.
            case 813->p.require(c.stories.stage(0)>0||c.stories.stage(9)>0,"须先查过袖口或门牌");
            case 821->p.require(StoryVariants.fighting(c,0,2),"两国已停战，另择他法")
                .require(!owned(c,9,0),"白桦驿已归赤岭").trial(TAKE,"攻下白桦驿并守住一日").at(9).stay(24);
            case 822->p.road(9,1,9,1,9,1);
            case 823->p.fee(2).road(5,1);
            case 831->p.road(12);
            case 832->p.require(!c.compact.publicCase(0),"已经公开对证");
            case 833->p.require(!first,"芮娜已经执政").require(trust(c,1)>=9,"芮娜交情需达 9").road(1);
            case 911->p.fee(1).stay(8);
            case 912->p.stay(8);
            case 913->p.road(1,12).stay(8);
            case 921->p.road(13,1);
            case 922->p.road(1);
            case 923->p.fee(3).road(1);
            case 931->p.require(inherited||first||throne(c,0),"侯爵已不在位").road(1);
            case 932->p.require(!throne(c,0)||c.war.nations[0].authority<40,"侯爵仍在位，王权不低于 40").road(1);
            case 933->p.require(!first,"芮娜已经执政").require(trust(c,1)>=14,"芮娜交情需达 14").road(13,12);
            // 河誓.
            case 1011->p.road(5,4);
            case 1012->p.fee(2);
            case 1013->p.road(23);
            case 1021,1022->p.stay(72).at(21);
            case 1023->p.road(23);
            case 1031->{if(!first&&!inherited)p.require(!c.compact.estates.acted(1),"本次推举已经结束").road(19,20,23);}
            case 1032->p.stay(12);
            case 1033->p.require(!first,"莫德现任总督，不能弃国").require(c.compact.controls(c,30)||c.compact.controls(c,4)||c.compact.controls(c,23)
                ||c.compact.decrees.passage(c,5),"须拥有港口或风帆港停泊权").road(30);
            case 1111->p.fee(1);
            case 1112->p.stay(4);
            case 1113->p.trial(FIGHT,"闯关，有伤亡风险");
            case 1121->{if(!first)p.road(4);}
            case 1122->p.road(4,17);
            case 1123->p.require(!first,"推举已结束").fee(2).road(4);
            case 1131->p.road(4,20);
            case 1132->p.fee(3).road(4,20,23);
            case 1133->p.require(!c.compact.publicCase(1),"已经公开对证");
            // 银杉.
            case 1212->p.stay(12);
            case 1213->p.road(9,8);
            case 1221->p.fee(1).road(0,2);
            case 1222->p.fee(2).road(19,2);
            case 1223->p.road(11,2).trial(FIGHT,"劫下粮队，有伤亡风险");
            case 1231->{if(first)p.road(1,16);else if(c.stories.heldSair())p.road(16);else p.road(18,16);}
            case 1232->{if(!first)p.night(c).road(5);}
            case 1233->p.require(!first,"赛尔已交赤岭").road(16);
            case 1311->p.road(5,18,16).trial(FOREST,"追踪、救人、静步过林，3D 抵达末站前下马潜行");
            case 1321->{if(first)p.fee(2);else p.road(5);}
            case 1322->p.road(8);
            case 1323->{if(!first&&!second)p.require(c.renown>=40||c.tales.with(2),"须有 40 声望或苔雁同行").road(8);}
            case 1331->p.stay(12);
            case 1332->p.fee(2).road(5,16);
            case 1333->p.cargo(0,3).road(11);
            // 暮砧.
            case 1411->p.stay(24);
            case 1412->p.night(c);
            case 1421->p.require(!first,"斐里斯已不在位").road(17,15).trial(FIGHT,"截下铁车，有伤亡风险");
            case 1422->{
                p.fee(2).road(1,15);
                if(c.stories.ironCredit()){p.price/=2;p.purse/=2;}
            }
            case 1423->p.road(3);
            case 1431->p.require(c.compact.publicCase(1)||c.compact.weight(1)>=2,"锁河之战的证力不足 2").stay(6);
            case 1432->p.stay(6);
            case 1433->{if(!inherited)p.require(trust(c,7)>=9,"格兰交情需达 9").road(22);}
            case 1521,1522->p.road(15);
            case 1523->p.stay(8);
            case 1531->{if(!inherited)p.require((first||throne(c,6))&&c.stories.choice(14,3)==1,first?"斐里斯尚未认罪":"公爵须仍在位并已公开认错").road(15);}
            case 1532->p.require(!throne(c,6)||c.war.nations[3].authority<50,"公爵仍在位，王权不低于 50").road(15);
            // 霜隘.
            case 1611->p.road(28);
            case 1612->p.fee(1).stay(8);
            case 1613->p.stay(8);
            case 1621->p.road(26,29);
            case 1622->p.fee(2).stay(6);
            case 1623->p.reputation(40).cargo(0,6);
            case 1631->{if(!first&&!second)p.require(c.compact.proof(4)>0||c.renown>=40,"须有九仓清册或 40 声望").road(27,28);}
            case 1632->{
                if(first||second)p.require(c.stories.choice(16,2)!=3,"抵命粮早已废除");
                else p.require(!c.compact.publicCase(2),"已经公开对证");
            }
            case 1633->p.require(!first&&!second,"第九仓已开").trial(FIGHT,"接管军仓，有伤亡风险");
            case 1711->p.road(28,26,27,25);
            case 1712->p.fee(1).stay(168).at(-2);
            case 1721->p.stay(4);
            case 1722->p.road(24);
            case 1723->p.require(!first,"铎林已当众认错").fee(2).road(27).stay(28*24).at(-2);
            case 1731->p.road(24);
            case 1733->p.require(!first,"铎林已当众认错");
            // 碧湾.
            case 1811->p.fee(2);
            case 1812->p.reputation(40);
            case 1813->p.road(33);
            case 1821->p.road(24);
            case 1822->p.road(30);
            case 1831->p.road(31);
            case 1832->p.fee(5);
            case 1913->p.road(34,30);
            case 1921,1922->p.road(35);
            case 1923->p.road(30);
            case 1931->p.road(30);
            case 1933->{int home=shelter(c);p.require(home>=0,"须有己方城镇安置");if(home>=0)p.road(home);}
            // 琥砂.
            case 2011,2012,2013->p.road(38,37,40);
            case 2022->p.road(41);
            case 2023->p.road(44,36);
            case 2031->p.stay(4);
            case 2032->p.road(41);
            case 2033->p.require(!first,"国印已归伊莎");
            case 2034->p.require(!first,"国印已归伊莎").trial(FIGHT,"夺印亲战，有伤亡风险");
            case 2111->p.road(36);
            case 2112->p.road(38);
            case 2113->p.road(36,37);
            case 2121->p.road(41);
            case 2122->p.road(36);
            case 2123->p.fee(2).road(41);
            case 2131->{if(!first)p.cargo(0,4).stay(8);}
            case 2132->p.road(44).stay(24);
            case 2133->p.require(!first,"共井已签");
            // 枫原.
            case 2211->p.trial(SWORN,"四周内不得与枫原为敌");
            case 2212->p.road(46).end(7);
            case 2222->p.road(45,47);
            case 2223->p.road(46);
            case 2231->p.road(46,42);
            case 2232->p.road(46);
            case 2233->p.require(!first,"阿莉芙已继任").require(!c.compact.publicCase(3),"已经公开对证");
            case 2311->p.cargo(0,3).stay(48);
            case 2312->p.fee(2).stay(24);
            case 2313->p.trial(FIGHT,"闯过林口，有伤亡风险");
            case 2321->p.road(44,45,47,43);
            case 2322->p.road(44,45,46,43);
            case 2323->p.fee(3).road(46,43);
            case 2331->p.road(42);
            case 2332->p.require(!second||c.war.nations[7].authority<50,"王权须低于 50").road(42);
            case 2333->p.require(!first,"阿莉芙已继任").stay(28*24).at(43);
        }
        if((k==8||k==11||k==12||k==14)&&act==3)
            p.require(c.compact.publicCase(front((k-8)/2))||c.compact.proof((k-8)/2)>0,"携带该国案证，旅伴第三章或将军第二幕可取得");
        // A conversation with a marching commander never moves the actual battlefield.
        if(p.event==FIGHT&&p.route.length==0){
            p.at(courtSite(c,k,act,SEATS[k-8]));
        }
        return p;
    }
    static int courtSite(Campaign c,int k,int act,int court){
        if(c.domain.lands(c,c.compact.decrees.effective((k-8)/2))==0)return court;
        return switch(k*10+act){
            case 102->21;case 131->18;case 162,163->29;case 182->32;
            case 203->37;case 213->41;
            default->court;
        };
    }

    static int hold(Campaign c,int k,Progress p,Plan t){
        if(t.hold!=-1)return t.hold;
        return t.route.length>0?t.route[t.route.length-1]:p.origin;
    }
    private static boolean resettling(int k,Progress p){
        return k==19&&p.completed==2&&p.pending==3;
    }
    private static boolean refuge(Campaign c,int place){
        return c.compact.controls(c,place)&&c.sites.get(place).town;
    }
    static int next(Campaign c,int k,Progress p){
        if(p.event==TASK)return ChapterDocket.place(c,ChapterResults.number(k,p));
        ChapterResults report=p.current();
        if(report!=null){
            if(report.phase==ChapterResults.REPLACE)return report.retrySite(c);
            if(report.phase==ChapterResults.CART)return -1;
            if(report.phase==ChapterResults.STOREHOUSE)return 29;
            if(report.phase==ChapterResults.DELIVER&&report.code==ChapterBattle.IRON&&p.cursor<p.routeCount)
                return ChapterResults.court(c,k,15);
        }
        if(field(p)){
            // Direct engagements retain the signed site. Old wilderness meetings
            // could have no anchor, in which case use the chapter's own location.
            // A save made under the old rules may already have delivered the cargo.
            // It still owes one battle, but never a second trip.
            if(p.cursor>=p.routeCount&&p.hold>=0)return p.hold;
            Plan t=plan(c,k,p.completed+1,p.pending);
            return t.route.length>0?t.route[0]:t.hold;
        }
        if(resettling(k,p)){
            if(!refuge(c,p.hold))return shelter(c);
            return p.cursor==0?p.hold:-1;
        }
        if(p.cursor<p.routeCount){
            // K2-3 can be shortened by evidence acquired before acceptance.
            // Later confessions must never turn the first visit into the trial.
            if(k==12&&p.completed==2&&p.pending==1)
                return p.routeCount==2&&p.cursor==0?((p.variant(3)&StoryVariants.FIRST)!=0?1:18):16;
            Plan t=plan(c,k,p.completed+1,p.pending);
            return p.cursor<t.route.length?t.route[p.cursor]:-1;
        }
        if(p.event==TAKE)return 9;
        if(p.event==NIGHTS)return 40;
        if(p.wait>p.ticks&&p.event!=WALK)return Math.max(-1,p.hold);
        return -1;
    }
    static boolean done(Campaign c,int k,Progress p){
        if(p.current()!=null&&p.current().special())return false;
        if((p.failed&(1<<(p.completed+1)))!=0)return true;
        if(p.cursor<p.routeCount||p.ticks<p.wait)return false;
        if(resettling(k,p)&&!refuge(c,p.hold))return false;
        return switch(p.event){
            case FIGHT,WIN->p.marks>0;
            case NIGHTS->p.marks>=2;
            case TAKE->p.marks>0&&owned(c,9,0);
            case SWORN->c.time-p.started>=28*PER_DAY;
            default->true;
        };
    }
    static boolean owned(Campaign c,int site,int faction){
        Site p=c.sites.get(site);return p.faction==c.compact.decrees.effective(faction)||p.lord==HOLDER;
    }
    static String progress(Campaign c,int k,Progress p){
        if((p.failed&(1<<(p.completed+1)))!=0)return "未完成约定，可记下这次经过";
        if(done(c,k,p))return "已经办妥，可向对方复命";
        if(field(p)){
            int site=next(c,k,p);
            String where=site<0?"":(c.here==site?"":"前往")+c.sites.get(site).name+"，";
            return where+plan(c,k,p.completed+1,p.pending).how;
        }
        if(resettling(k,p)){
            int place=next(c,k,p);
            return place<0?"先取得一座己方城镇，再护送安瑟前往安置":
                "护送至己方城镇，可前往"+c.sites.get(place).name;
        }
        if(p.cursor<p.routeCount){
            int target=next(c,k,p);
            String goal=p.event!=FOREST?"":switch(p.cursor){
                case 0->"，追踪失踪的牧户";case 1->"，救回伤者";default->"，进入 3D 后下马潜行过林";};
            return "第 "+(p.cursor+1)+"/"+p.routeCount+" 程  "+
                (target>=0?"前往"+c.sites.get(target).name:"按沿途标记前进")+goal+(p.deadline>=0?"，还剩 "+Stories.waitTime(p.deadline-c.time):"");
        }
        if(p.event==WALK)return "在地图行军或进入 3D 下马步行，还需 "+Stories.waitTime(p.wait-p.ticks);
        Plan t=plan(c,k,p.completed+1,p.pending);
        if(t.event==TAKE&&!owned(c,9,0))return t.how;
        if(p.wait>p.ticks){
            return (p.hold>=0?"留在"+c.sites.get(p.hold).name:"等候")+"，还需 "+Stories.waitTime(p.wait-p.ticks);
        }
        if(t.event==NIGHTS)return "在赭岩驿从 20 时守到次日 6 时，已守 "+p.marks+" / 2 夜";
        if(t.event==SWORN)return "正在履约，还需 "+Stories.waitTime(28*PER_DAY-(c.time-p.started));
        return t.how;
    }
    // For both intercepted convoys, reaching the first stop opens the fight.
    // Its victory mark releases the rest of the existing itinerary.
    static boolean field(Progress p){
        return p.marks==0&&(p.failed&(1<<(p.completed+1)))==0&&
            p.event==FIGHT&&(p.routeCount==0||p.cursor>0)&&p.ticks>=p.wait&&
            (p.current()==null||p.current().waiting());
    }
    // Only the integer obligations survive in the save. The plan and location names are derived.
    static void prepare(Campaign c,int k,Progress p,Plan t){
        p.routeCount=t.route.length;p.event=t.event;p.wait=t.wait;p.hold=hold(c,k,p,t);
        p.deadline=t.deadline==0?-1:c.time+t.deadline;
        if(t.event==TAKE&&owned(c,9,0))p.marks=1;
        if(t.event==NIGHTS&&c.time%PER_DAY==20*PER_HOUR&&c.here==40)p.lastNight=c.day();
        if(t.event==WALK||t.event==FOREST){p.trailX=c.x;p.trailY=c.y;}
    }
    static void missedWatch(Campaign c,Progress p){
        if(p.marks<2&&(c.hour()>=20||c.hour()<6||c.time%PER_DAY==6*PER_HOUR)){
            p.lastNight=-1;p.marks=0;
        }
    }
    private static boolean moved(Campaign c,Progress p){
        // A strategic step is sampled just before Campaign.advance. In 3D the
        // player position has already been updated, often several times.
        if(c.career.attached>=0)return false;
        return !c.path.isEmpty()||c.stories.onFoot(c)&&(c.x!=p.trailX||c.y!=p.trailY);
    }
    static void tick(Campaign c,int k,Progress p){
        if(p.event==TASK)return;
        if(p.deadline>=0&&c.time>p.deadline&&p.cursor<p.routeCount)p.failed|=1<<(p.completed+1);
        if(p.event==WALK||p.event==FOREST){
            if(moved(c,p)){
                if(p.event==WALK){
                    if(p.ticks<p.wait&&!c.stories.riding(c))p.ticks++;
                }else if(p.cursor<p.routeCount)p.marks=p.cursor+1;
            }
            p.trailX=c.x;p.trailY=c.y;
            return;
        }
        if(p.cursor<p.routeCount)return;
        if(p.event==SWORN&&c.career.realm>=0&&c.domain.hostile(c.career.realm,c.compact.decrees.effective(7)))p.failed|=1<<(p.completed+1);
        if(p.event==NIGHTS){
            if(p.marks>=2)return;
            int time=c.time%PER_DAY;
            if(c.here!=40)missedWatch(c,p);
            else if(time==20*PER_HOUR)p.lastNight=c.day();
            else if(time==6*PER_HOUR)p.marks=p.lastNight==c.day()-1?p.marks+1:0;
            return;
        }
        if(p.event==TAKE){
            if(!owned(c,9,0)){p.ticks=p.marks=0;return;}
            if(!StoryVariants.fighting(c,0,2))return;
            p.marks=1;
        }
        if((p.hold<0||c.here==p.hold)&&p.ticks<p.wait)p.ticks++;
    }
    static void arrive(Campaign c,int k,Progress p){
        if(p.event==TASK)return;
        if(c.here<0||(p.failed&(1<<(p.completed+1)))!=0||field(p))return;
        if(p.current()!=null&&p.current().special())return;
        if(p.event==NIGHTS&&c.here!=40)missedWatch(c,p);
        if(resettling(k,p)){
            if(!refuge(c,c.here)||p.cursor>0&&refuge(c,p.hold))return;
            p.hold=c.here;p.cursor=0;
        }else if(p.cursor>=p.routeCount||c.here!=next(c,k,p))return;
        if(p.event==FOREST){
            if(p.marks<=p.cursor&&!moved(c,p))return;
            // CourtActs awards the smaller trust gain for a spoiled approach.
            if(p.cursor==2&&!c.stories.quiet(c))p.losses++;
            p.trailX=c.x;p.trailY=c.y;
        }
        p.visited|=1L<<c.here;p.cursor++;
        c.note(RanksTalk.plus(Stories.name(k),progress(c,k,p)));
    }
}
