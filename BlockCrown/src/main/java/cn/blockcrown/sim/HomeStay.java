package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Household.*;

/** A stay only advances the same world steps as an ordinary wait. The save
 * contains neither the acceleration nor a hidden 28-day wait to resume. */
final class HomeStay {
    static final int DAYS=28,ACTION=18;
    final int house,until;
    private final int relative,begin,limit,childrenAtStart;
    private int payroll,loaves,consumed,rationDays;
    /** The account is a passive snapshot of payments already made. It is safe
     * to read in a save even if the 28-day stay was interrupted at midnight.
     * A previous statement is retained until the first actual daily charge. */
    record Account(int house,int begin,int last,int days,int wages,int consumed,int bought,int paid,int limit) {
        boolean valid(Campaign c){
            return site(house)&&begin>=0&&last>begin&&last<=c.time&&last%PER_DAY==0&&
                last/PER_DAY-begin/PER_DAY==days&&days>0&&days<=DAYS&&
                consumed>=0&&bought>=0&&bought<=consumed&&paid>=0&&paid<=limit&&
                (bought==0)==(paid==0)&&wages>=0&&(long)wages+paid<=Integer.MAX_VALUE;
        }
        void lines(Campaign c,Folio f){
            f.line(BookRows.line("在家休整",Folio.site(c,house)+"，第 "+(begin/PER_DAY+1)+" 日至第 "+(last/PER_DAY+1)+" 日"))
                .line(BookRows.line("发饷",days+" 天，"+wages+" 银"))
                .line(BookRows.line("消耗",consumed+" 份面包"))
                .line(BookRows.line("补买面包",bought+" 份，"+paid+" 银"))
                .line(BookRows.line("购粮上限",limit+" 银"))
                .line(BookRows.line("合计",wages+paid+" 银"));
        }
    }
    void day(Campaign c,int paid,int ate){
        payroll+=paid;consumed+=ate;rationDays++;
        c.household.account=new Account(house,begin,c.time,rationDays,payroll,consumed,loaves,limit-allowance,limit);
    }
    private int attention,previousEvent,allowance;
    private HomeStay(Campaign c){
        house=c.here;until=c.time+DAYS*PER_DAY;attention=notices(c);
        childrenAtStart=c.household.issue;
        begin=c.time;limit=allowance=quote(c);relative=c.household.version;previousEvent=FamilyLife.milestone(c,c.household);
    }
    // Provincial relief is exceptional. The price of a stay may never assume
    // that the northern households will feed the party free of charge.
    private static boolean market(Campaign c){
        return c.here>=0&&c.here==c.household.house&&TownHouse.open(c,c.household)&&!TradeGuide.shut(c,c.here);
    }
    static int bread(Campaign c){
        return c.cargo[0]+(market(c)?c.sites.get(c.here).stock[0]:0);
    }
    static int quote(Campaign c){
        if(!market(c))return 0;
        Site s=c.sites.get(c.here);
        int missing=Math.min(s.stock[0],DAYS*c.dailyFood()-c.cargo[0]),total=0;
        for(int n=0;n<missing;n++)total+=s.price(0,s.stock[0]-n,true);
        return total;
    }
    // Consume the shortfall directly. No resale, no new purchases for trade
    // quests, no charge on departure or if the player simply waits at home.
    int buy(Campaign c,int missing){
        if(c.here!=house||!market(c)||c.stay!=this||!FamilyGrowth.peaceful(c))return 0;
        Site s=c.sites.get(house);
        int reserve=Math.max(0,until/PER_DAY-c.time/PER_DAY)*c.wages();
        int budget=Math.min(allowance,c.gold-reserve),qty=0,paid=0;
        while(qty<missing&&qty<s.stock[0]){
            int next=s.price(0,s.stock[0]-qty,true);
            if(paid+next>budget)break;
            paid+=next;qty++;
        }
        if(qty>0){
            s.stock[0]-=qty;s.cash+=paid;c.gold-=paid;allowance-=paid;loaves+=qty;
            c.note("在"+s.name+"补买面包 "+qty+" 份，花了 "+paid+" 银。购粮款还剩 "+allowance+" 银。");
        }
        return qty;
    }
    private static String obligations(Campaign c){
        if(c.questTo>=0)return "先把信送到"+Folio.site(c,c.questTo);
        if(c.career.duty>=0||c.career.roads.phase()!=0)return "军令尚未办完，按 J 查看";
        if(CampaignCouncil.of(c).scouting(c))return "已领探路军令，按 U 查看" + Council.TABS[Council.POLICY];
        if(c.compact.decrees.orders.promised())return "尚有军令状在身，按 U 查看" + Council.TABS[Council.POLICY];
        if(c.routes.active(TradeRoutes.WHEAT))return "先办完送粮的差事";
        if(c.stories.tasks.deadline()>c.time)return "先办完钟楼的事";
        int due=c.stories.timed(c);
        if(due>=0)return Stories.name(due)+"的事有期限，按 P 查看";
        var h=c.household;
        if(h.betrothed()&&!h.openDate()&&!h.ceremonyShifted&&h.due<=c.day()+DAYS)return "婚期将近，第 "+h.due+" 日在"+Folio.site(c,h.wedding)+"成婚";
        for(int i=0;i<COUNT;i++){
            var a=h.people[i];
            if(a.job!=null&&!a.job.finish()&&a.job.until>c.day())return name(i)+"的差事有期限，按 P 查看";
            if(a.grainDue>c.day())return "先办完"+name(i)+"的粮食约定";
        }
        for(int i=0;i<c.relations.ties.length;i++){
            var d=c.relations.ties[i];
            if(d.loan>0&&d.due>0&&d.due<=c.day()+DAYS)return "先还"+Dominion.LORDS[i]+"的借款，尚欠 "+d.loan+" 银";
            if(d.pledge==Relations.SUPPLY&&d.until<=c.day()+DAYS)return "已答应给"+Dominion.LORDS[i]+"送物资";
        }
        return "";
    }
    private static String unsafe(Campaign c){
        if(c.household.house<0)return "尚无家宅，请先置办住处";
        if(c.here!=c.household.house)return "请先回"+Folio.site(c,c.household.house);
        if(c.mission.active()||c.encounter>=0||c.domain.underArms()||c.naval.afloat())return "先结束战斗或航行";
        if(!TownHouse.open(c,c.household))return c.household.deed?SideWords.OWN_ACCESS:"家宅所在地不安全或已易主";
        if(c.career.attached>=0)return "先离开随行军团";
        if(!FamilyGrowth.peaceful(c))return "本国正在交战";
        return "";
    }
    static String blocked(Campaign c){
        if(c.residing())return "已在家中休整，按空格结束";
        if(!c.paused||!c.path.isEmpty()||c.waitUntil>=0||c.tracking>=0)return "先驻足，停止行军或等待";
        String reason=unsafe(c);if(!reason.isBlank())return reason;
        reason=obligations(c);if(!reason.isBlank())return reason;
        int wages=DAYS*c.wages()-c.gold,rations=DAYS*c.dailyFood()-bread(c);
        String gold=wages>0?"军饷还差 "+wages+" 银":"",food=rations>0?"面包还差 "+rations+" 份":"";
        if(wages>0||rations>0)return gold.isEmpty()?food:food.isEmpty()?gold:gold+"，"+food;
        return wages+quote(c)>0?"留足军饷后，买面包还差 "+(wages+quote(c))+" 银":"";
    }
    static void offer(Campaign c,Folio f){
        if(c.household.house<0)return;
        int wages=DAYS*c.wages(),food=DAYS*c.dailyFood();
        String reason=blocked(c);
        // Keep an extra day of work or travel out of a stale confirmation.
        f.line("在家住一季，按今天的队伍算")
            .line(BookRows.line("28 天军饷",wages+" 银"))
            .line(BookRows.line("持有现银",c.gold+" 银"))
            .line(BookRows.line("28 天口粮",food+" 份面包"))
            .line(BookRows.line("随队面包",c.cargo[0]+" 份"));
        if(c.here==c.household.house)f.line(BookRows.line("本地可用面包",bread(c)-c.cargo[0]+" 份"));
        else f.line("回家后可一并清点本地面包。");
        int buy=quote(c);
        if(buy>0)f.line(BookRows.line("面包差额",Math.max(0,food-c.cargo[0])+" 份"))
            .line(BookRows.line("购粮上限",buy+" 银")).line(BookRows.line("连同军饷",wages+buy+" 银"))
            .line("面包用尽后才按市价补买，每天只补当天的缺口。");
        f.line(FamilyGrowth.word("homeBreak"));
        if(!reason.isEmpty())f.line(reason);
        f.add(ACTION,"在家住一季","28 天军饷 "+wages+" 银"+(buy>0?"，买面包最多另花 "+buy+" 银":"，需 "+food+" 份面包")+"。按空格可提前结束。",reason);
    }
    static int signature(Campaign c,int base){
        int v=(((base*53+c.household.house)*113+c.wages())*113+c.dailyFood())*997+c.gold;
        return ((v*997+bread(c))*997+c.cargo[0])*997+quote(c);
    }
    static void start(Campaign c){
        String reason=blocked(c);
        if(!reason.isEmpty()){c.message=reason;return;}
        c.clearRoute();c.halt();c.stay=new HomeStay(c);c.stayEnd=c.stay.until;
        c.paused=false;c.note("回到"+Folio.site(c,c.here)+"住一季，按空格可提前结束。");
    }
    private static int notices(Campaign c){
        int bits=0;
        if(CampaignCouncil.of(c).attention(c))bits|=1;
        if(c.fronts.attention(c))bits|=2;
        if(c.relations.peace.attention(c))bits|=4;
        if(c.compact.congress.attention(c))bits|=8;
        if(c.roll.attention(c))bits|=16;
        if(c.relations.oar.attention(c))bits|=32;
        if(FamilyPages.urgent(c))bits|=64;
        return bits;
    }
    private String pause(Campaign c){
        if(c.here!=house||c.household.house!=house)return "家宅易主";
        String danger=unsafe(c);
        if(!danger.isEmpty())return danger;
        if(c.time%PER_HOUR!=0)return "";
        String duty=obligations(c);
        if(!duty.isEmpty())return duty;
        var h=c.household;
        if(c.time%PER_DAY==0){
            for(int j=0;j<h.issue;j++){
                int n=FamilyGrowth.byAge(h,j),days=c.day()-h.births[n];
                // An adoptee's birth date is backdated in whole years on arrival.
                // Check the permanent slot, since an older arrival may sort first.
                if(n>=childrenAtStart&&FamilyGrowth.adopted(h,n))continue;
                if(days==0)return "孩子降生了，按 U 查看" + Council.TABS[Council.HOMES];
                if(days%YEAR==0)return h.growth.title(c,h,n)+"今天满 "+days/YEAR+" 岁，按 U 查看" + Council.TABS[Council.HOMES];
            }
        }
        int asked=FamilyLife.milestone(c,h);
        if(asked>=0&&asked!=previousEvent)return "家里有事，按 U 查看孩子的近况";
        previousEvent=asked;
        int now=notices(c),news=now&~attention;
        attention=now;
        if((news&64)!=0&&FamilyPages.urgentPartner(c))return SideWords.TIME_NEWS;
        if(h.version!=relative||(news&64)!=0)return "家里有了新消息，按 U 查看" + Council.TABS[Council.HOMES];
        if((news&1)!=0)return "军议有了消息，按 U 查看" + Council.TABS[Council.POLICY];
        if((news&2)!=0)return "前线传来军报，按 U 查看战线";
        if((news&4)!=0)return "有使者到访，按 U 查看盟约";
        if((news&8)!=0)return "议事会有了消息，按 U 查看";
        if((news&16)!=0)return "军中有事，按 U 查看军旅";
        if((news&32)!=0)return "部下有话要说，按 U 查看";
        return "";
    }
    boolean next(Campaign c){
        if(c.stay!=this)return false;
        if(c.paused||c.encounter>=0){
            // Keep the cause that stopped the campaign, especially missed pay and starvation.
            c.endResidence();return false;
        }
        String stop=pause(c);
        if(!stop.isEmpty()||c.time>=until){
            c.endResidence();
            c.note(stop.isEmpty()?"在家住满了 28 天。":"休整结束，"+stop+"。");
            return false;
        }
        return true;
    }
}
