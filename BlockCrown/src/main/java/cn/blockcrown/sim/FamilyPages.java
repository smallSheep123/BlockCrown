package cn.blockcrown.sim;

import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.FamilyLife.*;

/** P and U ask the same questions and apply the same sealed answers. */
public final class FamilyPages {
    private FamilyPages(){}
    public static final int REPUTATION=700,DEEDS=701,KIN=710,WEDDING=720,FAMILY=730,HOUSE=731,
        HOME_LIFE=732,CHILDREN=733,LETTERS=734,IN_LAWS=735,NAMES_PAGE=736,
        WAR=740,VISIT=741,CORONATION=742,COUNSEL=743,ELDER=744,SHELTER=745,QUESTION=746,
        GROWTH=747,SEAL=748,YOUNGER=749,WISHES=750;
    public static int childRoot(int id){
        int n=FamilyGrowth.child(id);
        return n<0?id:FamilyGrowth.page(n);
    }
    public static int[] childTabs(Campaign c,int id){
        int n=FamilyGrowth.child(id);
        if(c==null||n<0||n>=c.household.issue)return new int[0];
        int base=FamilyGrowth.tabs(FamilyGrowth.years(c,c.household,n));
        boolean talk=FamilyTalk.available(c,n);
        int[] topics=new int[base+(talk?1:0)];
        for(int i=0;i<base;i++)topics[i]=FamilyGrowth.page(n,i);
        if(talk)topics[base]=FamilyGrowth.page(n,FamilyGrowth.CHAT);
        return topics;
    }
    public static String childTab(int id){return FamilyGrowth.tab(id);}
    public static boolean discussing(Campaign c){return c!=null&&c.household.plans.discussing();}
    private static final int[] COST={60,240,720};
    private static final String[] DINNER={"家里摆一桌","全村吃一天","请各国来宾"};
    static final String[] SERVICE={"败退时少损失 4 点士气","载重上限增加 16","野外多医治 1 名伤兵","自动交战时战力增加 2 点，亲自出战时提前 3 刻行动",
        "每天少用 1 份面包","军饷减少 5%","走过旱原时不减速","晋升骑兵少付 6 银"};
    static final String[] CARE={"每周增加 2 点忠诚","市场银币上限提高 200 银","每天增加 1 点繁荣，最高 80 点","驻军上限增加 6 人，每天恢复 2 点城防",
        "每天存入 3 份面包","税收增加 10%","每天存入 2 份小麦","每周多 2 名志愿兵"};
    static final String[] CREDIT={"恢复本名","亲自断后得胜","守城两胜","恤民三次","送达十封信","先念阵亡者，且无顶名与假账",
        "三次逐利","连夜带队离开","吴大槐的账尚未了结"};
    static final String[] EVENT={"满月","学步","学说话","六岁","安顿下来"};
    private static final String[] CHILD_KEYS={"month","walk","talk","six","adopted"};
    static String weddingLine(Household h){
        String key=switch(h.parents){case 1->"parents";case 2->"gone";case 3->"unknown";default->"";};
        return key.isEmpty()?"":FamilyWords.get(h.partner(),key);
    }
    private static int stageOf(Campaign c,Household h,int child){
        int step=milestone(c,h,child);
        return step==3&&(h.adoptions&(1<<child))!=0?4:step;
    }
    static boolean urgent(Campaign c){
        var h=c.household;
        return c.career.rank==7&&h.replaceGuardian(c)||urgentPartner(c);
    }
    static boolean urgentPartner(Campaign c){
        var h=c.household;
        if(h.betrothed()&&!h.openDate()&&c.day()>=h.due-3||h.held>=0||h.active()&&h.flags!=0||h.married()&&h.table.urgent(c,h))return true;
        for(int i=0;i<8;i++)if(reportReady(c,i)||FamilyWishes.ready(c,i))return true;
        return false;
    }
    private static boolean reportReady(Campaign c,int i){
        var a=c.household.people[i];
        return a.job!=null&&a.job.finish()&&(!FamilyWishes.helping(a)||!FamilyWishes.paused(c,i));
    }
    static void honour(Campaign c,List<Entry> records){
        var v=c.honour;
        records.add(new Entry(REPUTATION,Council.TABS[Council.HONOUR],v.reputation(c)+"（共 "+v.total(c)+" 点）",-1,false));
        String nickname=v.nickname(c);
        boolean unnamed=Honour.BYNAMES[0].equals(nickname);
        for(int k=1;unnamed&&k<Honour.BYNAMES.length;k++)if(v.unlocked(c,k))unnamed=false;
        records.add(new Entry(DEEDS,"事迹",unnamed?"还没有外号":nickname,-1,false));
    }
    static void list(Campaign c,List<Entry> records,boolean homes){
        var h=c.household;int p=h.pair,us=c.career.realm;
        if(!homes&&h.betrothed())records.add(new Entry(WEDDING,name(p)+"的婚礼",h.openDate()?SideWords.NO_DATE:"第 "+h.due+" 日",h.realm,!h.openDate()&&c.day()>=h.due-3));
        if(!homes&&h.married()){
            records.add(new Entry(HOME_LIFE,name(p),"相处 "+h.affinity+" 点",h.side(c,p),h.held>=0||h.separated>0&&c.day()>=h.apartUntil&&h.present(c,p)));
            h.table.list(c,h,records,false);
            if((h.flags&FLAG)!=0)records.add(new Entry(WAR,"两边的旗",name(p),us,h.active()));
            if((h.flags&Household.KIN)!=0&&displaced(c,p))records.add(new Entry(VISIT,"娘家来人",LORDS[PARENT[p]],p,h.active()));
            if((h.flags&CROWNED)!=0)records.add(new Entry(CORONATION,"戴冠以后",name(p),us,h.active()));
            records.add(new Entry(IN_LAWS,"姻亲",LORDS[PARENT[p]],p,false));
        }
        if(homes&&h.married())h.table.list(c,h,records,true);
        if(homes&&h.plans.visible(h)){
            boolean review=c.career.rank==7&&h.replaceGuardian(c);
            records.add(new Entry(CHILDREN,"孩子",review?"重定监护人":h.plans.seeking||h.plans.soloAt>0?SideWords.SINGLE_HEAD:h.expect>0?"第 "+h.arrival+" 日":h.plans.discussing()?SideWords.PLANNING_TITLE:h.issue+" 人",us,
                review));
            h.growth.list(c,h,records);
        }
        /* @retired 10611 */ /* @retired 10612 */ /* @retired 10613 */

        /* @retired 10614 */
        if(homes)records.add(new Entry(HOUSE,SideWords.OPEN_RELATION,ROOMS[h.estateLevel],us,false));
        if(homes)records.add(new Entry(FAMILY,SideWords.HOUSE_TITLE,h.houseName(),us,false));
        if(!homes)for(int i=0;i<8;i++){
            var a=h.people[i];
            if(FamilyWishes.shown(c,i))
                records.add(new Entry(WISHES+i,ASPIRATION[i],name(i),i,FamilyWishes.ready(c,i)));
            if(a.met!=0)records.add(new Entry(KIN+i,name(i),h.stage(c,i),i,reportReady(c,i)));
        }
        // Acquaintances and unresolved replies go first. The remaining
        // entries only give directions to the people already shown under P.
        if(!homes)for(int i=0;i<COUNT;i++)if(h.people[i].met==0)
            records.add(new Entry(KIN+i,name(i),h.people[i].closed()?h.stage(c,i):
                SideWords.NOT_PROMISE.replace(FamilyText.SITE,h.where(c,i)),i,false));
        if(homes&&!h.history().isEmpty())records.add(new Entry(LETTERS,FamilyGrowth.word("archiveLabel"),h.history().size()+" 则",us,false));
    }
    /** Build a reply from the committed decision only. Reading an expired page,
     * a changed subject or an unrelated message cannot invent a speaker. */
    public static Sheet response(Campaign before,Campaign c,int id,Stories.Option choice){
        if(before==null||choice==null)return null;
        if(id==HOME_LIFE)return TownHouse.response(before,c,choice);
        if(id<WAR||id==ELDER)return null;
        if(FamilyGrowth.handles(id))return FamilyGrowth.response(before,c,id,choice);
        if(id>QUESTION)return null;
        var old=before.household;var h=c.household;int i=old.pair;
        if(!known(i)||i!=h.pair||old.version==h.version||!h.married(i)||c.day()!=before.day())return null;
        int act=choice.packet()&31;
        String key=switch(id){
            case WAR,VISIT,CORONATION->(id==WAR?"flag":id==VISIT?"kin":"crown")+(char)('A'+act-1);
            case COUNSEL->act==1?"counselA":act==2?"counselB":"";
            case QUESTION->act==1?"kidtruth":"kidplay";
            case SHELTER->act==1?"siegeout":"siegestay";
            default->"";
        };
        var a=h.people[i];
        if(key.isEmpty()||a.day!=c.day()||!key.equals(a.line)||a.speaker==1||h.history().isEmpty())return null;
        String line=FamilyTable.words(c,i,i,key,a.site,-1);
        var last=h.history().get(0);
        if(line.isEmpty()||last.who()!=i||last.day()!=a.day||!last.words().contains(line))return null;
        boolean here=a.speaker==0&&a.site==c.here&&h.present(c,i);
        var f=new Folio(id,h.version,choice.label(),choice.hint(),-1,h.side(c,i),here?24+i:-1);
        f.line(name(i)+(here?"":"的信")+"：“"+line+"”");
        if(id==VISIT&&act==1)f.line(FamilyTable.words(c,i,8,"elderin",h.table.kinSite,-1));
        if(id==SHELTER)f.line(act==1?"已撤到"+Folio.site(c,h.people[i].home):
            Folio.site(c,h.land)+"的守军士气为 "+c.war.morale(h.land)+" 点。");
        if(id==COUNSEL){
            int at=old.table.agenda(before,old);
            if(site(at))f.line(Folio.site(c,at))
                .line(BookRows.line("忠诚",c.war.loyalty(at)+" 点"))
                .line(BookRows.line("民心",c.compact.popularity(at)+" 点"));
        }
        if(h.separated>0&&old.separated==0)f.line("已分居，第 "+h.apartUntil+" 日再议");
        return f.sheet();
    }
    static int revision(Campaign c,int id){
        var h=c.household;
        int version=h.version*113+c.day();
        version=h.plans.version(version);
        version=version*53+c.here+1;version=version*29+h.pair+1;
        version=version*23+h.affinity;version=version*23+h.flags;
        if(id==WEDDING&&h.betrothed()){
            version=version*61+h.due*103+h.wedding;
            version=version*7+(h.ceremonyShifted?1:0)+(WeddingPlans.intimate(c,h)?2:0);
            version=version*31+h.guestMask;version=version*61+h.waiting+c.career.wounds;
            version=version*37+c.gold;version=version*31+c.renown;
            version=version*31+h.realm;version=version*11+(disrupted(c,h)?1:0)+(c.roll.falseName()?2:0);
            // A change of holding can redirect the same menu action within a day.
            version=version*53+venue(c,h,5)+1;
            version=version*53+venue(c,h,6)+1;
            version=TownHouse.signature(c,h,version);
        }
        if(id==VISIT&&h.married()){
            int i=h.pair,parent=PARENT[i];
            version=version*53+FamilyTable.home(c,h)+1;
            version=version*13+actualSide(c,i)+1;
            version=version*7+(c.compact.absent(c,parent)?c.compact.detained(parent):inOffice(c,i)?5:0);
        }
        if(id==REPUTATION)version=version*67+c.honour.seal();
        if(id==HOUSE||id==HOME_LIFE||id==CHILDREN||FamilyGrowth.child(id)>=0)version=TownHouse.signature(c,h,version);
        if(id==HOUSE){
            version=h.house>=0?HomeStay.signature(c,version):version*997+c.gold;
            version=((version*101+c.cargo[2])*101+c.cargo[5])*151+c.wages();
        }
        if(id==CHILDREN)version=version*23+h.guardian*2+(h.replaceGuardian(c)?1:0);
        // A spouse on the road can accept help away from the place where
        // those 48 hours are worked. Do not silently switch that destination.
        if(known(id-WISHES))version=version*53+h.base(c,id-WISHES)+1;
        return h.growth.revision(c,h,id,h.table.revision(c,h,id,version));
    }
    static Sheet page(Campaign c,int id){
        var h=c.household;var v=c.honour;
        if(known(id-KIN))return Courtship.page(c,id-KIN);
        int i=h.pair,r=revision(c,id),us=c.career.realm;
        if(id==REPUTATION){
            Folio f=new Folio(id,r,Council.TABS[Council.HONOUR],v.nickname(c)+"（"+v.reputation(c)+"）",-1,-1,-1)
                .line(BookRows.line("守信",v.value(c,Honour.WORD)+" 点"))
                .line(BookRows.line("体恤",v.value(c,Honour.CARE)+" 点"))
                .line(BookRows.line("勇武",v.value(c,Honour.VALOUR)+" 点"))
                .line(BookRows.line("荣誉合计",v.total(c)+" 点"))
                .line("每项最低 −20 点，最高 20 点。")
                .line("守信达到 8 点，主攻提案加 5 点。降至 −8 点则扣 5 点。")
                .line("体恤达到 8 点，征兵每人省 2 银。降至 −8 点时，民心不足 40 点的村庄新增志愿兵减半。")
                .line("勇武达到 8 点，亲战时士兵提前 3 刻出动。降至 −8 点则推迟 3 刻。");
            for(int trait=0;trait<Honour.VALUES.length;trait++){
                f.line(Honour.VALUES[trait]+"的来历");
                for(String line:v.source(c,trait).split("\n"))f.line(line);
            }
            for(int k=0;k<=6;k++)if(v.unlocked(c,k))f.add(k+1,k==0?CREDIT[k]:"改称"+Honour.BYNAMES[k],CREDIT[k],
                v.unlocked(c,7)||v.unlocked(c,8)?"外号还跟着你":"");
            return f.sheet();
        }
        if(id==DEEDS){
            var f=new Folio(id,r,"事迹","名声的来历",-1,-1,-1);
            for(var e:v.history()){
                // Only the older ledger used spaced dots between place and reason. Keep dots within names.
                f.line("第 "+e.day()+" 日，"+String.join("，",e.reason().split(" · ")));
                f.line(BookRows.line(Honour.VALUES[e.value()],(e.amount()>0?"+":"")+e.amount()+" 点"));
            }
            for(int k=1;k<CREDIT.length;k++)f.line(Honour.BYNAMES[k]+(v.unlocked(c,k)?"（已获得）":"（未获得）")+"，"+CREDIT[k]);
            return f.sheet();
        }
        if(id==LETTERS){
            var f=new Folio(id,r,FamilyGrowth.word("archiveLabel"),"最多保留二十四则，重复的近况只记最近一次。",-1,us,-1);
            for(var m:h.history())f.line("第 "+m.day()+" 日，"+m.heading()).line(m.words());
                
            return f.sheet();
        }
        if(id==FAMILY){
            var f=new Folio(id,r,SideWords.HOUSE_TITLE,c.playerName+"（"+(24+(c.day()-1)/YEAR)+" 岁）",0,us,-1)
                .line(BookRows.line("出身","青禾村"))
                .line(BookRows.line(SideWords.HOUSE_TITLE,h.houseName()))
                .line(BookRows.line("父母",h.parents<0?"未谈及":PARENTS[h.parents]))
                .line(known(i)?BookRows.line(name(i),h.stage(c,i)):"尚无婚约")
                .line(BookRows.line("孩子",h.issue+" 人")).line(BookRows.line(SideWords.HOUSE_BUTTON,ROOMS[h.estateLevel]));
            /* @retired 10659 */
            /* @retired 10660 */
            if(h.chosenHouse<0)f.line(SideWords.PERSONAL_SETTLE);
            if(h.issue==0&&!known(i)&&!SingleAdoption.pending(h))f.line(SideWords.NATIVE_HOUSE);
            if(h.changeName>0)return f.line("已改过家名").sheet();
            for(int n=0;n<HOUSES.length;n++)if(n!=h.chosenHouse)
                f.add(1+n,HOUSES[n]+"家",h.chosenHouse<0?"取家名":"花 120 银可改名一次",h.chosenHouse<0?"":missing(c,120));
            return f.sheet();
        }
        if(id==HOUSE)return home(c,h,r);
        if(id==WEDDING&&h.betrothed())return wedding(c,h,r);
        if(known(id-WISHES))return wishPage(c,id,r,id-WISHES);
        if(id==CHILDREN&&h.plans.visible(h))return children(c,h,r);
        if(FamilyGrowth.handles(id))return h.growth.page(c,h,id,r);
        if(!h.married())return null;
        if(FamilyTable.handles(id))return h.table.page(c,h,id,r);
        if(id==HOME_LIFE)return life(c,h,r);
        if(id==IN_LAWS)return inLaws(c,h,r);
        if(id==VISIT&&!displaced(c,i))return null;
        if(id>=WAR&&id<=CORONATION&&(h.flags&(1<<(id-WAR)))!=0)return politicsPage(c,h,id,r);
        return null;
    }
    /** Add only values used by this decision. The server checks the offer again
     * at submission. A blocked or unaffordable choice never promises a payout. */
    public static List<String> review(Campaign c,int id,Stories.Option choice){
        int a=choice.packet()&31;
        var h=c.household;
        var intentions=FamilyPlanning.review(c,id,a);
        if(intentions!=null)return intentions;
        if(id==HOUSE&&TownHouse.transaction(a)){
            var list=new java.util.ArrayList<>(funds(c,TownHouse.price(a),0));
            String projection=TownHouse.allowance(c,a);
            if(!projection.isEmpty())list.add(projection);
            return list;
        }
        if(id==HOUSE&&a==HomeStay.ACTION){
            int wages=HomeStay.DAYS*c.wages(),buy=HomeStay.quote(c),total=wages+buy;
            return List.of(BookRows.line("持有现银",c.gold+" 银"),
                BookRows.line("军饷和购粮预算",total+" 银"),
                BookRows.line(c.gold>=total?"留足预算后":"预算缺口",Math.abs(c.gold-total)+" 银"),
                "逐日结账，领地和工坊的收支另算。");
        }
        if(id==HOUSE&&a==1&&h.estateLevel<3){
            int n=h.estateLevel;
            var list=new java.util.ArrayList<>(funds(c,SILVER[n],0));
            list.add(BookRows.line("随队原木",c.cargo[2]+" 份"));
            if(n==2)list.add(BookRows.line("随队铁锭",c.cargo[5]+" 份"));
            return list;
        }
        if(id==FAMILY)return h.chosenHouse<0?List.of("首次取家名不用付钱，以后可改一次。"):funds(c,120,0);
        if(id==HOME_LIFE&&a==WeddingPlans.SEPARATE)return List.of(SideWords.SPLIT_HOME,SideWords.TRY_AGAIN);
        if(id==HOME_LIFE&&a==5)return List.of(SideWords.APART_COST);
        if(known(id-KIN)&&a==Courtship.ENGAGE)return List.of(SideWords.LATE_ONE,SideWords.LATE_TWO);
        if(known(id-KIN)&&a==Courtship.PAY&&!TownHouse.open(c,h))return funds(c,240,0);
        if(id==WEDDING&&h.betrothed()){
            var dates=WeddingPlans.review(c,h,a);if(dates!=null)return dates;
            if(a==WeddingPlans.PRIVATE_VOW){
                int added=h.people[h.pair].reply==BLESSING?240:0;
                var list=new java.util.ArrayList<>(funds(c,0,added));
                if(c.roll.falseName())list.add(SideWords.DID_RENAME);
                if(WeddingPlans.late(c,h))list.add(SideWords.DATED_BARE);
                if(h.people[h.pair].reply==PRIVATE)list.add(SideWords.PRIVATE_PRICE);
                return list;
            }
            if(a==VENUE_HOME)return WeddingPlans.timing(h,h.openDate()?0:Math.max(h.due,c.day()+3),
                List.of(SideWords.FIRST_NOTE.replace(FamilyText.SITE,Folio.site(c,h.house))));
            if(a>=9&&a<=11){
                var costs=new java.util.ArrayList<>(List.of(BookRows.line("现有银币",c.gold+" 银"),
                "这次只定婚宴，签婚书时才付款。"));
                if(a==11){costs.add(SideWords.FIRST_HOST);costs.add(WeddingPlans.outsideWindow(h)?SideWords.NOT_REPEAT:SideWords.BORDER_SEAL);costs.add(SideWords.FIRST_INVITE);}
                return costs;
            }
            if(a==12){
                int added=h.people[h.pair].reply==BLESSING?240:0;
                var list=new java.util.ArrayList<>(funds(c,h.waiting,added));
                if(h.people[h.pair].reply==PRIVATE)list.add(SideWords.PRIVATE_PRICE);
                return list;
            }
            if(a<=8){
                int date=a<=4||h.openDate()?h.due:a==8?c.day()+14:Math.max(h.due,c.day()+3);
                var items=List.of(BookRows.line("现定婚礼地点",Folio.site(c,h.wedding)),
                    BookRows.line("原定婚期",h.openDate()?SideWords.NO_DATE:"第 "+h.due+" 日"));
                return a<=4?items:WeddingPlans.timing(h,date,items);
            }
        }
        if(id==HOME_LIFE&&a==10||known(id-WISHES)&&a==1||id==COUNSEL&&a==1)return funds(c,120,0);
        if(id==SEAL){
            var realm=c.war.nations[CROWN];
            int delta=a==7?-5:(a-1)%3==0&&!h.growth.rewarded?5:0;
            return List.of(h.growth.declaration(c,h,a),BookRows.line("王权",points(realm.authority,delta)),
                BookRows.line("离心",points(realm.discord,delta>0?-5:0)),
                BookRows.line("王庭",Folio.site(c,c.compact.decrees.seat(c))));
        }
        int child=FamilyGrowth.child(id);
        if(child>=0&&child<h.issue){
            var details=FamilyGrowth.preview(c,id,a);
            if(details!=null)return details;
            if(a<=8)return List.of(h.mother[child]<0?SideWords.ALONE_SELF:BookRows.line("母亲",name(h.mother[child])),FamilyGrowth.word("namingDelay"));
            if(a<=11)return funds(c,60,0);
            if(a>=12&&a<=17){
                int close=h.growth.children[child].closeToFamily();
                return List.of(BookRows.line(FamilyGrowth.word("troubleBond"),points(close,a==14||a==17?0:1)),
                    h.mother[child]<0?SideWords.ALONE_SELF:BookRows.line("母亲",name(h.mother[child])),FamilyGrowth.word("troubleLimit"));
            }
            if(a==18)return funds(c,120,0);
            if(a==19)return List.of(BookRows.line("开工","第 "+(c.day()+28)+" 日"),"不用另付本钱。");
            if(a==20)return List.of(BookRows.line("再议","第 "+(c.day()+YEAR)+" 日"),"只能推迟一次。");
            if(a==21)return List.of(BookRows.line("下次可看望","第 "+(c.day()+28)+" 日"));
            return List.of(BookRows.line("年纪",FamilyGrowth.years(c,h,child)+" 岁"),
                h.mother[child]<0?SideWords.ALONE_SELF:BookRows.line("母亲",name(h.mother[child])));
        }
        return null;
    }
    static String points(int before,int change){
        return bound(before+change)==before?before+" 点（不变）":before+" 点 → "+bound(before+change)+" 点";
    }
    private static List<String> funds(Campaign c,int due,int later){
        var lines=new java.util.ArrayList<String>();
        lines.add(BookRows.line("持有现银",c.gold+" 银"));
        if(later>0)lines.add(BookRows.line("婚礼后收到的嫁妆",later+" 银"));
        if(c.gold>=due)lines.add(BookRows.line(later>0?"婚礼后余银":"付清后余银",c.gold-due+later+" 银"));
        else if(later>0)lines.add("需先付清婚宴费用，不能用嫁妆垫付。");
        return lines;
    }
    private static Sheet wishPage(Campaign c,int id,int r,int i){
        var h=c.household;var a=h.people[i];
        boolean helping=FamilyWishes.helping(a);
        if(!FamilyWishes.shown(c,i))return null;
        String status=FamilyWishes.status(c,i);
        int at=helping?a.job.destination(c,i,false):h.place(c,i);
        boolean paused=a.wish!=FamilyWishes.DONE&&a.wish!=FamilyWishes.STOPPED&&FamilyWishes.paused(c,i);
        var note=new Folio(id,r,ASPIRATION[i],name(i),paused?-1:at,h.side(c,i),-1);
        if(a.wish==FamilyWishes.DONE||a.wish==FamilyWishes.STOPPED){
            String key=FamilyWishes.result(c,i);
            if(!key.isEmpty()){
                String line=FamilyWords.get(i,key);
                if(FamilyWishes.narrated(key))note.line(line);
                else if(FamilyWishes.quiet(h,i)||i==h.pair&&h.held>=0)
                    note.line(FamilyGrowth.word("archiveLabel")).line(name(i)+"：“"+line+"”");
                else note=exact(c,id,r,i,ASPIRATION[i],key);
            }
            return note.line(status).sheet();
        }
        if(!FamilyWishes.quiet(h,i)&&h.visible(c,i)&&(paused||helping)){
            if(paused)note.sub=BookRows.line(name(i),h.where(c,i));
            else note.line(BookRows.line(SideWords.PEOPLE_HERE,h.where(c,i)));
            if(!paused&&at>=0&&at!=h.place(c,i))note.line(BookRows.line(SideWords.GO_FOR_WORK,Folio.site(c,at)));
        }
        if(paused||helping)return note.line(status).sheet();
        if(a.wish==FamilyWishes.PENDING){
            if(!FamilyWishes.quiet(h,i)&&a.wishDay<c.day()&&a.until>c.day())
                note=words(c,id,r,i,ASPIRATION[i],"wishwait");
            return note.line(status).sheet();
        }
        var f=words(c,id,r,i,ASPIRATION[i],"wish");
        String lock=a.job!=null?"先完成现有差事":Courtship.major(c,i);
        return f.add(1,"替她出资","花 120 银，七天后办妥"+(h.married(i)?"，相处增加 2 点":""),!lock.isEmpty()?lock:missing(c,120))
            .add(2,"留下来帮忙",FamilyJob.begin(c,i,FamilyJob.WISH).preview(c,i)+"，复命后五天办妥"+(h.married(i)?"，复命时相处增加 2 点":""),lock)
            .add(3,"交给她自己办","二十八日后办妥",lock)
            .add(4,"请她停手",a.friend()?"放弃这项心愿":"放弃心愿，相处减少 6 点",lock).sheet();
    }
    private static Folio words(Campaign c,int id,int r,int i,String title,String key){
        return exact(c,id,r,i,title,FamilyWords.variant(c,i,key));
    }
    private static Folio exact(Campaign c,int id,int r,int i,String title,String key){
        var h=c.household;boolean local=h.present(c,i);
        return new Folio(id,r,title,h.where(c,i),h.place(c,i),h.side(c,i),local?24+i:-1)
            .line((local?name(i):name(i)+"的信")+"：“"+FamilyWords.get(i,key)+"”");
    }
    private static String lock(String prior,String reason){return prior.isEmpty()?reason:prior;}
    private static String obligations(Campaign c){
        return c.household.enacted==c.day()?FamilyGrowth.word("waitFamily"):"";
    }
    private static Sheet home(Campaign c,Household h,int r){
        int level=h.estateLevel;
        /* @retired 10728 */
        var f=new Folio(HOUSE,r,SideWords.HOUSE_BUTTON,ROOMS[level],h.house,c.career.realm,-1)
            .line(h.house<0?"单身平民也能在安全城镇花 180 银买下现成住屋，或在自己的封地备料建屋。":h.deed?SideWords.OWN_WHERE.replace(FamilyText.SITE,Folio.site(c,h.house)):BookRows.line(Folio.site(c,h.house),ROOMS[level]));
        if(h.married())f.line("夫妻同住歇满一天，相处增加 1 点，每周一次。");
        if(h.married()&&h.issue<2&&!h.plans.quiet())f.line(SideWords.TOGETHER_HELP);
        if(h.account!=null)h.account.lines(c,f);
        if(!owned(c,c.here))TownHouse.options(c,h,f);
        String place=!owned(c,c.here)?"须到自己的安全封地":h.house>=0&&h.house!=c.here?"前往"+Folio.site(c,h.house):"";
        if(level<3&&(!h.deed||owned(c,h.house))){
            String need=missing(c,SILVER[level]);
            if(c.cargo[2]<LOGS[level]||level==2&&c.cargo[5]<4)need="行囊里的建材不足";
            f.add(1,"置办"+ROOMS[level+1],"需 "+SILVER[level]+" 银、"+LOGS[level]+" 份原木"+(level==2?"和 4 份铁锭":""),lock(place,need));
        }else if(level==3){
            f.line("每二十八天可宴客一次，交情最多升至 12 点。");
            for(int n=0;n<16;n++){
                Party p=lord(c,n);
                if(p==null||c.compact.absent(c,n)||c.domain.hostile(c.career.realm,p.faction)||c.audience.bonds[n].trust>=12)continue;
                f.add(n+2,"款待"+LORDS[n],"交情增加 1 点",lock(place,Folio.delay(c,h.lastFeast+28)));
            }
        }
        if(owned(c,c.here))TownHouse.options(c,h,f);
        HomeStay.offer(c,f);
        SingleAdoption.offer(c,h,f);
        return f.sheet();
    }
    static final int VENUE_HOME=14;
    private static int venue(Campaign c,Household h,int action){
        return action==VENUE_HOME?h.house:action==5?h.base(c,h.pair):action==6?(owned(c,c.here)?c.here:c.domain.home(c)):0;
    }
    private static Sheet wedding(Campaign c,Household h,int r){
        int i=h.pair,today=c.day();var a=h.people[i];
        var f=words(c,WEDDING,r,i,name(i)+"的婚礼",h.ceremony(c,c.here)&&h.present(c,i)?"vow":"waiting");
        f.place=h.wedding;f.side=h.realm;
        f.line(BookRows.line("婚期",h.openDate()?SideWords.NO_DATE:"第 "+h.due+" 日"))
            .line(BookRows.line("婚礼地点",Folio.site(c,h.wedding)));
        if(h.openDate())f.line(SideWords.WAIT_INTENTION);
        else if(WeddingPlans.canHost(c,h))f.line(weddingParty(c,h));
        if(h.parents>=0)f.line(BookRows.line("父母",/* @retired 10748 */ PARENTS[h.parents]));
        f.line(BookRows.line("席面",h.waiting==0?SideWords.WEDDING_HOLD /* @retired 10750 */:h.waiting+" 银，成婚时支付"));
        if(!h.openDate()&&today>=h.due&&c.career.wounds>0)f.line(SideWords.DOCTOR_WED);
        String family=weddingLine(h);
        if(!family.isBlank()&&h.ceremony(c,c.here)&&h.present(c,i))f.line(name(i)+"：“"+family+"”");
        if(h.parents<0)for(int n=0;n<4;n++)f.add(1+n,PARENTS[n],SideWords.JUST_FAMILY); /* @retired 10752 */
        long seen=0;
        boolean moved=disrupted(c,h);
        for(int action:new int[]{VENUE_HOME,5,6,7}){
            int dest=venue(c,h,action);
            if(action==VENUE_HOME&&!TownHouse.open(c,h))continue;
            if(!site(dest)||dest==h.wedding&&!moved||(seen&(1L<<dest))!=0)continue;
            seen|=1L<<dest;
            f.add(action,action==VENUE_HOME?SideWords.WED_VENUE.replace(FamilyText.SITE,Folio.site(c,dest)):"改到"+Folio.site(c,dest),
                action==VENUE_HOME?SideWords.FIRST_NOTE.replace(FamilyText.SITE,Folio.site(c,dest)):h.openDate()?SideWords.OPEN_VENUE.replace(FamilyText.SITE,Folio.site(c,dest)):"至少三日后举行",
                WeddingPlans.guestsAway(c,h)?"宾客已经动身":WeddingPlans.late(c,h)?SideWords.LATE_PLACE:accessible(c,dest)?"":"暂不安全");
        }
        if(disrupted(c,h)&&!h.openDate())f.add(8,"另择婚期","延后十四日，保留婚约",safe(c,h.wedding)&&!accessible(c,h.wedding)?"先等通行或另择地点":"");
        if(h.waiting==720&&!h.openDate()){
            f.line(BookRows.line("赴宴人数",(WeddingPlans.canHost(c,h)?Integer.bitCount(guests(c,h)):0)+" 人"));
            if(!WeddingPlans.outsideWindow(h))f.line("宾客可在第 "+(h.due-3)+" 至 "+(h.due+4)+" 日通行。");
            if(c.gold<720)f.line("银钱不足，来宾无法动身。");
            if(c.renown<40)f.line(SideWords.MISSING_RENOWN);
        }
        boolean privateVows=WeddingPlans.intimate(c,h);
        for(int n=0;n<(privateVows?1:3);n++){
            int price=COST[n];
            String why=n==2&&c.renown<40?"请各国来宾需要 40 点声望":"";
            if(h.waiting!=price){
                f.add(9+n,DINNER[n],price+" 银，"+(n==0?"相处增加 2 点":n==1?"民心增加 8 点，士气增加 5 点":"声望增加 3 点，与来宾的交情增加 1 点"),WeddingPlans.guestsAway(c,h)?SideWords.MONEY_SWAP:why);
            }else{
                String stop=disrupted(c,h)?"地点有变，需改期或换地方":h.openDate()?SideWords.WAIT_REASON: /* @retired 10772 */
                    today<h.due?"第 "+h.due+" 日成婚":c.here!=h.wedding?"婚礼在"+Folio.site(c,h.wedding):
                    !h.present(c,i)?"须两人到场":c.career.wounds>0?"等伤愈再举行":missing(c,price);
                f.add(12,"签婚书，付 "+price+" 银",DINNER[n]+(c.roll.falseName()?"。恢复本名，声望减少 2 点":"")+
                    (WeddingPlans.late(c,h)?"。婚礼迟到，相处减少 2 点":""),lock(why,stop));
            }
        }
        WeddingPlans.choices(c,h,f);
        if(!h.openDate())f.line(SideWords.LATE_ONE).line(SideWords.LATE_TWO);
        f.add(13,"退婚","家长交情减少 6 点，守信减少 5 点。退婚后不能反悔。");
        return f.sheet();
    }

    private static Sheet life(Campaign c,Household h,int r){
        int i=h.pair;
        String status=h.stage(c,i);
        if(!h.travelling(i))status+="，"+(h.held>=0?"被扣留在":"住在")+h.where(c,i);
        var f=new Folio(HOME_LIFE,r,name(i),status,h.place(c,i),h.side(c,i),
            h.present(c,i)?24+i:-1);
        f.line(BookRows.line("成婚天数",(c.day()-h.marriage+1)+" 天"))
            .line(BookRows.line("婚后相处",h.closenessPoints()));
        if(h.held>=0)return f.line("扣留于"+Folio.site(c,h.held)+"，第 "+h.bail+" 日获释")
            .add(10,"付赎金","120 银",missing(c,120)).add(11,"交换俘虏","放回 3 人",c.company.prisoners<3?"俘虏不足":"").sheet();
        if(h.present(c,i))f.line(name(i)+"：“"+h.greeting(c,i)+"”");
        boolean cutOff=!h.travelling(i)&&!accessible(c,h.place(c,i));
        if(cutOff)f.line(SideWords.HOME_GUARD);
        if(h.separated>0){
            String reason=Folio.delay(c,h.apartUntil);
            if(reason.isBlank())reason=cutOff?SideWords.HOME_GUARD:Courtship.major(c,i);
            f.line("自第 "+h.separated+" 日起分居，第 "+h.apartUntil+" 日再议");
            return f.add(4,h.plans.trial?SideWords.OFFER_BOTH:"当面求和","听她答复，"+(FamilyWishes.ships(h,i)?"归还客船，":"")+"相处至少恢复到 8 点",reason)
                .add(5,"协议和离","家长交情减少 4 点，112 天后可再谈婚事",h.expect>0?"等孩子到家再议":reason).sheet();
        }
        if(h.homecoming>=0)return f.line("战时暂归故乡，停战后回来。").sheet();
        if(h.table.invite(c,h))f.add(6,SideWords.CROWN_OFFER,SideWords.CROWN_OFFER_INFO);
        if(h.table.locked(c,h))return f.line(h.table.alarm==1?"围城来信尚未答复。":h.table.alarm==2?
            "留下守城，城破会被扣留。":"已撤离，解围后再商量住处。").sheet();
        String moving=cutOff?SideWords.EARLY_ROUTE.replace(FamilyText.SITE,h.where(c,i)):Folio.delay(c,h.move);
        TownHouse.household(c,h,f,moving);
        if(h.plan!=FOLLOW)f.add(1,"一起上路",SERVICE[i],lock(moving,h.expect>0&&h.arrival-c.day()<=(h.expect==1?28:3)?"近期住在安全的地方":""));
        if(!h.steward(i,c.here))f.add(2,"照应此地",CARE[i],lock(moving,owned(c,c.here)?"":"请先到自己的安全封地"));
        if(h.plan!=WORK||h.plans.residencePending)f.add(3,"继续本行","久别不减相处，心愿提前十四日",moving);
        h.plans.home(c,h,f);
        f.add(WeddingPlans.SEPARATE,SideWords.FALL_APART,SideWords.TRY_AGAIN,
            h.expect>0||!FamilyLife.eligible(c)?SideWords.TO_MEET:Courtship.major(c,i));
        if(!h.plans.residencePending&&!h.plans.resting()&&!h.plans.domestic)f.line(h.plan==ESTATE?"照应"+Folio.site(c,h.land)+"，"+CARE[i]:h.plan==FOLLOW?"随军时，"+SERVICE[i]:"继续本行，"+trade(i))
            .line("更改住处后十四日可再商量。每周相聚至少三日，相处增加 1 点，最高 16 点。");
        return f.sheet();
    }
    private static Sheet children(Campaign c,Household h,int r){
        int i=h.pair;var f=new Folio(CHILDREN,r,"孩子",h.houseName(),h.house,c.career.realm,-1);
        for(int index=0;index<h.issue;index++){
            int a=FamilyGrowth.byAge(h,index);
            int days=c.day()-h.births[a];
            f.line(BookRows.line(h.growth.title(c,h,a),days>=YEAR?(days/YEAR)+" 岁":days+" 天"))
                .line(h.mother[a]<0?SideWords.ALONE_SELF:BookRows.line("母亲",name(h.mother[a])));
        }
        if(h.expect>0)f.line("第 "+h.arrival+" 日起，住处安全后"+(h.expect==1?"迎接新生儿。":"接孩子回家。"));
        h.plans.pending(c,h,f);
        int child=milestone(c,h);
        if(child>=0){
            int parent=h.mother[child],step=stageOf(c,h,child);
            boolean personal=!ChildResidence.follows(h,child),together=!personal&&h.married(parent);
            boolean here=ChildResidence.present(c,h,child);
            String line=personal?ChildResidence.milestone(c,h,child,step):FamilyWords.get(parent,CHILD_KEYS[step]);
            boolean held=ChildResidence.held(h,child);
            boolean busy=c.domain.underArms()||c.encounter>=0||c.mission.active()||c.naval.afloat();
            String wait=held?"等家人平安回来":busy?"等安顿下来":obligations(c);
            if(!personal&&here&&!busy&&!held)f.actor=24+parent;
            f.line(BookRows.line(h.growth.title(c,h,child),EVENT[step]));
            if(!held&&!busy&&!line.isBlank())f.line(personal?line:name(parent)+(here?"":"的信")+"：“"+line+"”");
            f.add(4,here?"陪在身边":"写封信回去",together?"相处增加 1 点":"记入家书",wait)
             .add(5,"先忙手上的事",!together?"记入家书":h.table.elder(c,h)?"长辈照看，相处不变":"相处减少 1 点",wait);
        }
        if(h.plans.seeking||h.plans.soloAt>0)SingleAdoption.families(c,h,f);
        else if(h.plans.discussing()&&h.married()&&h.issue<2&&h.expect==0){
            String why=h.affinity<12?"相处须满 12 点":!h.active()?"等家里安顿下来":
                !h.present(c,i)||!eligible(c)?"在安全聚落当面商量":obligations(c);
            boolean birth=age(c,i)<45;
            if(child<0&&why.isBlank()){
                f.actor=24+i;f.line(name(i)+"：“"+FamilyWords.get(i,h.issue>0?"child2":"child")+"”");
            }
            if(birth)f.add(1,"生养",SideWords.SHELTER_AGREED,why);
            h.plans.adoptionOptions(c,h,f,why);
            String talk=h.active()&&h.present(c,i)&&eligible(c)?"":SideWords.PLAN_MEETING;
            f.add(3,SideWords.BUTTON_WAIT,SideWords.PLAN_WAIT,talk)
                .add(FamilyPlanning.QUIET,FamilyPlanning.noMore(h),SideWords.QUIET_CHOICE,talk);
        }else if(h.issue>=2)f.line(SideWords.ADOPTION_CAP).line(SideWords.NURSERY);
        else if(h.expect==0&&h.married())f.line(h.plans.quiet()?SideWords.QUIET_STATE:SideWords.NO_CHILD_TALK);
        boolean review=h.replaceGuardian(c);
        if(h.guardian>0&&FamilyGrowth.minor(c,h)){
            int actor=h.familyGuardian();
            String previous=h.guardian==1?(actor<0?"家人":name(actor)):h.guardian==2?"议事会":Roadfolk.ALL[h.guardian-3].name();
            f.line(review?BookRows.line("原监护人",previous+"（待改派）"):BookRows.line("监护人",previous));
        }
        if(FamilyGrowth.minor(c,h)&&c.career.rank==7){
            f.line(SideWords.ONE_WARD);
            String hint=h.guardian>0?"改派监护人，王权不变":"首次指定监护人，王权增加 3 点";
            if(h.active()&&(review||h.guardian!=1))f.add(6,"由"+name(i)+"照料",hint);
            if(h.guardian!=2)f.add(7,"托付议事会",hint);
            for(int companion:c.tales.riders())if(h.guardian!=companion+3&&c.tales.links[companion].trust>=12&&!c.stories.silent(companion)&&!c.stories.retired(companion))
                f.add(8+companion,"托给"+Roadfolk.ALL[companion].name(),hint);
        }
        return f.sheet();
    }
    private static Sheet inLaws(Campaign c,Household h,int r){
        int i=h.pair,parent=PARENT[i],side=power(c,i);var a=h.people[i];
        var standing=regard(c,i);int score=standing.total();
        String lock=c.career.rank!=7||side==CROWN?"需分属两个王国，已加冕":
            c.war.nations[side].ruler!=parent||c.compact.absent(c,parent)||actualSide(c,i)!=side||c.domain.lands(c,side)==0?"家长不在位":
            c.domain.hostile(CROWN,side)?"双方正在交战":c.war.relation(CROWN,side)<20?"两国关系须达 20 点":
            score<50?"家长态度须达 50 点":c.war.truce(CROWN,side)>=c.day()+112?"已有同等或更长的约定":Folio.delay(c,h.signed);
        var f=new Folio(IN_LAWS,r,"姻亲（"+LORDS[parent]+"）",kin(i),parentSite(c,i),side,-1)
            .line(BookRows.line("家长态度",score+" 点"))
            .line(BookRows.line("家长交情",c.audience.bonds[parent].trust+" 点"))
            .line("向家长所率军团请援，少付 1 点威望，至少付 1 点。")
            .add(1,"相约不出兵","互不出兵 112 日",lock);
        for(String detail:standing.reasons(i))f.line(detail);
        if(a.reply==PRIVATE&&!a.restored)f.add(2,"登门求和","成婚满 28 天后，可恢复 4 点交情",!face(c,i)?"需当面拜访":Folio.delay(c,h.marriage+28));
        return f.sheet();
    }
    private static Sheet politicsPage(Campaign c,Household h,int id,int r){
        int i=h.pair;
        if(!h.active())
            return new Folio(id,r,id==WAR?"两边的旗":id==VISIT?"娘家来人":"戴冠以后",name(i),-1,h.side(c,i),-1)
                .line("这件事，等两个人见了面再说。").sheet();
        String reason=obligations(c);
        if(id==WAR)return words(c,id,r,i,"两边的旗","flag")
            .add(1,"暂回家乡","相处减少 1 点，停战前暂停随军和管家",lock(reason,h.table.locked(c,h)?"等围城结束":""))
            .add(2,"留下，写信回家","相处增加 1 点，本国猜忌增加 5 点",reason)
            .add(3,"请求停战","对方求和倾向 +10，持续 28 日",lock(reason,c.career.rank<4?"须任校尉":"")).sheet();
        if(id==VISIT){
            int home=FamilyTable.home(c,h);
            String destination=home<0?"":"接到"+Folio.site(c,home)+"，";
            return words(c,id,r,i,"娘家来人",kinKey(c,i))
                .add(1,"接来住",destination+"相处增加 2 点，家长交情增加 4 点，本国猜忌增加 10 点",lock(reason,FamilyLife.welcomeBlock(c,h,i)))
                .add(2,"送钱安置","花 120 银，相处增加 1 点",lock(reason,missing(c,120))).add(3,"不插手","相处减少 3 点",reason).sheet();
        }
        return words(c,id,r,i,"戴冠以后","crown")
            .add(1,"一起议事","离心减少 5 点，相处增加 1 点",reason).add(2,"继续自己的差事","相处增加 2 点",reason)
            .add(3,"只出席典礼","王权增加 5 点，相处减少 4 点",reason).sheet();
    }
    static void choose(Campaign c,int id,int action,String chosen){
        var h=c.household;int i=h.pair,today=c.day();
        h.version++;
        if(FamilyGrowth.handles(id)){h.growth.choose(c,h,id,action,chosen);return;}
        if(FamilyTable.handles(id)){h.table.choose(c,h,id,action);return;}
        if(known(id-KIN)){Courtship.choose(c,id-KIN,action);return;}
        if(id==REPUTATION){c.honour.address(c,action-1,c.honour.seal());return;}
        if(id==FAMILY){
            if(h.chosenHouse>=0){c.gold-=120;h.changeName++;}
            h.chosenHouse=action-1;c.message=h.houseName();return;
        }
        if(id==HOUSE){
            if(action==HomeStay.ACTION)HomeStay.start(c);
            else if(action==SingleAdoption.ASK)SingleAdoption.ask(c,h);
            else if(TownHouse.transaction(action))TownHouse.sign(c,h,action,chosen);
            else if(action==1)residence(c,h);
            else{h.lastFeast=today;trust(c,action-2,5);c.note("设家宴款待"+LORDS[action-2]+"，交情增加 1 点");}
            return;
        }
        if(id==WEDDING){
            if(action>=WeddingPlans.UNSCHEDULE){WeddingPlans.choose(c,h,action,chosen);return;}
            if(action<=4)h.parents=action-1;
            else if(action<=7||action==VENUE_HOME){
                setVenue(c,h,venue(c,h,action));
                if(!h.openDate())h.due=Math.max(h.due,today+3);else c.message=WeddingPlans.at(c,h,SideWords.NOW_KEEP);
            }else if(action==8){
                setVenue(c,h,h.wedding);h.due=today+14;
            }else if(action<=11){
                h.waiting=COST[action-9];
                invite(c,h);
            }else if(action==12)marry(c,h,h.waiting);
            else dismiss(c,h,false);
            return;
        }
        if(id==HOME_LIFE){
            if(action==WeddingPlans.SEPARATE){WeddingPlans.pause(c,h);return;}
            if(action==FamilyPlanning.OPEN_TALK||action==FamilyPlanning.KEEP_QUIET){h.plans.talk(c,h,action);return;}
            if(action==TownHouse.JOIN){TownHouse.join(c,h,chosen);return;}
            if(action==1||action==2||action==3)move(c,h,action==1?FOLLOW:action==2?ESTATE:WORK);
            if(action==4)reconcile(c,h);
            if(action==5)part(c,h);
            if(action==6){boolean back=h.table.crownChoice==3;h.counsellor=true;h.table.crownChoice=1;h.change(c,2);h.replyExact(c,i,back?"crownback":"crownA",0);}
            if(action==10||action==11){
                if(action==10)c.gold-=120;else c.company.drop(c,3);
                release(c,h);
            }
            return;
        }
        if(id==IN_LAWS){
            if(action==1){if(c.war.peace(c,CROWN,power(c,i),112))h.signed=today+112;}
            else{h.people[i].restored=true;trust(c,PARENT[i],20);h.reply(c,i,"restore",1);c.message="两家和好，家长交情增加 4 点";}
            return;
        }
        if(id==CHILDREN){
            if(h.plans.seeking&&(action<=3||action>=FamilyPlanning.OLDER)){
                SingleAdoption.choose(c,h,action);return;
            }
            if(action<=3||action>=FamilyPlanning.OLDER){
                h.plans.decide(c,h,action);if(h.expect>0)h.enacted=today;return;
            }
            
            else if(action==4||action==5){
                int n=milestone(c,h),step=stageOf(c,h,n),parent=h.mother[n];int index=milestone(c,h,n);h.steps[n]=index+1;
                h.growth.children[n].care|=(action==4?1:2)<<(index*2);
                String mark=h.growth.title(c,h,n)+"，"+(action==4?ChildResidence.present(c,h,n)?"陪在身边":"写封信回去":"先忙手上的事");
                boolean personal=!ChildResidence.follows(h,n);
                String line=personal?ChildResidence.milestone(c,h,n,step):FamilyWords.get(parent,CHILD_KEYS[step]);
                h.remember(c,personal?-1:parent,EVENT[step],line.isBlank()?mark:line+"  "+mark);
                if(!personal&&h.married(parent)&&(action==4||!h.table.elder(c,h)))h.change(c,action==4?1:-1);
            }else{
                boolean first=h.guardian==0;
                h.guardian=action-5;h.ward=action==6?i:-1;
                if(first)c.war.nations[CROWN].authority=bound(c.war.nations[CROWN].authority+3);
                h.remember(c,h.ward,"监护安排",chosen);
            }
            h.enacted=today;return;
        }
        if(known(id-WISHES)){
            FamilyWishes.begin(c,id-WISHES,action);
            h.enacted=today;return;
        }
        if(id>=WAR&&id<=CORONATION){
            politics(c,h,1<<(id-WAR),action,chosen);h.enacted=today;
        }
    }
}
