package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

import cn.blockcrown.sim.Campaign.Site;
import cn.blockcrown.sim.Roster.Man;
import static cn.blockcrown.sim.Dominion.HOLDER;

/** One real, named garrison seat can administer its post. No new army, army
 * wages, private inventory or periodic automatic spending is created here.
 * Supplies are bought from a live adjacent market, never copied on booking. */
public final class Governor {
    public static final int APPOINT=0, RELEASE=1, MUSTER=2, FOOD=3, PATROL=4, CANCEL=5, RECALL=6;
    public static final int DAYS=7, TERM=14, RESERVE=18, CAP=8;
    private static final int FIRST_SEAT=8, MASK=127, SITES=48, AUDIT=5;
    private static final String[] NAMES={"任命总督","解除职务","补充驻军","采买面包","巡行安民","撤销差遣","卸任并召回"};
    private static final class Charge {
        int person,appointed,task,start,last,progress,rate,amount,origin=-1,count,help=-1;
        ArrayList<String> ledger=new ArrayList<>();
        void clear(){
            task=start=last=progress=rate=amount=count=0;
            origin=help=-1;
        }
        void record(Campaign c,int site,String message){
            ledger.add(0,"第 "+c.day()+" 日  "+message);
            if(ledger.size()>AUDIT)ledger.remove(AUDIT);
            c.note(c.sites.get(site).name+"  "+message);
        }
    }
    private Charge[] posts=new Charge[SITES];
    private int revision;
    private void revise(){revision=(revision+1)&0x00ff_ffff;}
    private static boolean place(Campaign c,int site){return site>=0&&site<c.sites.size()&&site<SITES;}
    private static boolean own(Campaign c,int site){return place(c,site)&&c.sites.get(site).lord==HOLDER;}
    private Charge post(int site){return site>=0&&site<SITES?posts[site]:null;}
    public static String name(int task){return task<0||task>=NAMES.length?"":NAMES[task];}
    public record Quote(int task,int person,int packet,int fee,int amount,int count,int origin,int helper,String blocked){
        public int total(){return fee+amount;}
        public boolean available(){return packet>=0&&blocked.isEmpty();}
    }
    public record Job(int task,int start,int progress,int fee,int amount,int count,int origin,int helper){
        public int expires(){return start+TERM;}
    }
    public Job job(int site){
        Charge p=post(site);
        return p==null||p.task==0?null:new Job(p.task,p.start,p.progress,p.rate,p.amount,p.count,p.origin,p.help);
    }
    public List<String> statements(int site){
        Charge p=post(site);return p==null?List.of():List.copyOf(p.ledger);
    }
    public List<Man> candidates(Campaign c,int site){
        return own(c,site)?c.roster.station(c,site):List.of();
    }
    private static Man find(List<Man> men,int id){
        if(id>0)for(Man m:men)if(m.id==id)return m;
        return null;
    }
    public Man officer(Campaign c,int site){
        Charge p=post(site);
        return p==null||p.person<=0?null:find(candidates(c,site),p.person);
    }
    public boolean serves(Man man){
        Charge p=man.status==Roster.POSTED?post(man.post):null;
        return p!=null&&p.person==man.id;
    }
    /** Ordinary recalls take everyone else first. Removing the last officer
     * must visibly settle the office and any escrow on the same order. */
    public boolean lastGuard(Campaign c,int site,int role){
        if(!own(c,site)||role<0||role>3||c.sites.get(site).watch[role]!=1)return false;
        Man m=officer(c,site);
        return m!=null&&m.role==role;
    }
    public static int recalledPay(Campaign c,Man m){
        return c.wagesWith(TroopKit.pay(m.role,c.company.uses(m.role)));
    }
    public int since(int site){Charge p=post(site);return p==null?0:p.appointed;}
    /** A spouse's residence and benefits remain exclusively in the family
     * system. This projection neither assigns a marriage nor advances it. */
    public static String household(Campaign c,int site){
        Household h=c.household;
        int id=h.partner();
        if(!h.married(id))return "";
        if(!h.steward(id,site)){
            String state=h.stage(c,id),where=h.where(c,id);
            return state.equals(where)?state:state+"，"+where;
        }
        return "在此照应，"+FamilyPages.CARE[id];
    }
    public static String assistance(int id){
        return id<0?"":Roadfolk.ALL[id].name();
    }
    private static int helper(Campaign c,int site,int task){
        if(c.here!=site)return -1;
        for(int id:c.tales.riders())if(c.stories.partyRole(c,id)&&!c.stories.silent(id)){
            int speciality=switch(id){
                case 0,7->MUSTER;
                case 1,4->FOOD;
                default->PATROL;
            };
            if(task==speciality)return id;
        }
        return -1;
    }
    private static boolean safe(Campaign c,int site){
        return place(c,site)&&!Enterprise.shut(c,site)&&!c.domain.hostile(c.career.realm,c.sites.get(site).faction)
            &&!c.compact.decrees.autonomous(site)&&!c.compact.estates.neutral(c,site)&&!c.war.unsettled(site);
    }
    public static String pause(Campaign c,int site){
        if(!own(c,site))return "此地已不在治下";
        if(c.domain.besieger(c,site)>=0||c.domain.siege==site)return "当地被围";
        if(c.war.burned(c,site))return "当地尚在火灾中";
        if(c.compact.decrees.autonomous(site))return "自治地不设总督";
        if(c.compact.estates.neutral(c,site))return "此地中立";
        if(c.war.unsettled(site))return "新占地尚未安定";
        return safe(c,site)?"":"战时无法传令";
    }
    private static String access(Campaign c,int site,int task){
        if(c.encounter>=0||c.mission.active()||c.domain.siege>=0||c.domain.underArms())return "请先结束战事";
        if(c.naval.sailing())return "航行途中请先靠港";
        if(!own(c,site))return "此地已不在治下";
        if(task==CANCEL)return "";
        if(!c.paused||!c.path.isEmpty()||c.tracking>=0||c.waitUntil>=0)return "请先驻足";
        if(c.career.attached>=0)return "请先离开随行军团";
        String why=pause(c,site);
        if(!why.isEmpty())return why;
        if(c.here!=site){
            if(task==APPOINT||task==RELEASE||task==RECALL)return "任免须亲赴此地";
            if(!safe(c,c.here)||!c.company.friendly(c))return "须在安全友方聚落传令";
        }
        return "";
    }
    private record Purchase(int market,int units,int silver){}
    private static boolean supplies(Campaign c,int source,int site){
        return source!=site&&safe(c,source)&&c.sites.get(source).faction==c.sites.get(site).faction
            &&(WarRoutes.links(c,site)&1L<<source)!=0&&TradeRoutes.keys(c,source).isEmpty()
            &&!Naval.blockaded(c,source);
    }
    private static Purchase price(Site s,int origin,int units,int purse){
        int n=0,spent=0;
        while(n<units&&s.stock[0]-n>RESERVE){
            int coin=s.price(0,s.stock[0]-n,true);
            if(spent+coin>purse)break;
            spent+=coin;n++;
        }
        return new Purchase(origin,n,spent);
    }
    private static Purchase best(Campaign c,int site){
        Purchase best=new Purchase(-1,0,0);
        int want=Math.min(CAP,c.sites.get(site).space(0));
        for(long bits=WarRoutes.links(c,site);bits!=0;bits&=bits-1){
            int id=Long.numberOfTrailingZeros(bits);
            if(!supplies(c,id,site))continue;
            Purchase offer=price(c.sites.get(id),id,want,Integer.MAX_VALUE);
            if(offer.units>best.units||offer.units==best.units&&offer.silver<best.silver)best=offer;
        }
        return best;
    }
    public static int loyalty(Campaign c,int i){return Math.max(0,Math.min(3,80-c.war.loyalty(i)));}
    public static int goodwill(Campaign c,int i){return Math.max(0,Math.min(2,80-c.compact.popularity(i)));}
    private static String shortage(Campaign c,int site,int task){
        Site s=c.sites.get(site);
        return switch(task){
            case MUSTER->c.compact.draftFrozen(c,site)||c.war.recruitPercent(c,site)<=0?"当地已暂停征兵":
                c.freeBunks(s)==0?"营房已满":s.recruits<=0?"暂无志愿兵":"";
            case FOOD->s.space(0)<=0?"面包已满仓":Naval.blockaded(c,site)?"此处封港":"";
            case PATROL->s.tax==2?"请先减轻税负":s.stock[0]<2?"须有本地面包 2 份":
                !TradeRoutes.keys(c,site).isEmpty()?TradeRoutes.keys(c,site):
                loyalty(c,site)+goodwill(c,site)==0?"忠诚与民心已达 80":"";
            default->"";
        };
    }
    public static int afterMuster(Site s){
        return (s.guards()+s.watch[1]+s.watch[2]+3*s.watch[3]+2)/2;
    }
    public static String benefit(Campaign c,int site,int task){
        Site s=c.sites.get(site);
        return switch(task){
            case MUSTER->"增募 1 名民兵。驻防日费从 "+Dominion.upkeep(s)+" 银变为 "+afterMuster(s)+" 银。";
            case FOOD->"按交货日行情结算。供方至少留 "+RESERVE+" 份面包。";
            case PATROL->"用本地面包 2 份，忠诚提高 "+loyalty(c,site)+" 点，民心提高 "+goodwill(c,site)+" 点。";
            default->"";
        };
    }
    private static Quote unavailable(int task,String why){return new Quote(task,0,-1,0,0,0,-1,-1,why);}
    public Quote offer(Campaign c,int site,int task,int candidate){
        if(!own(c,site)||task<APPOINT||task>RECALL)return unavailable(task,"此项已变更");
        return quote(c,site,task,candidate,candidates(c,site));
    }
    private Quote quote(Campaign c,int site,int task,int candidate,List<Man> list){
        Charge p=post(site);
        Man who=task==APPOINT?find(list,candidate):p==null?null:find(list,p.person);
        int id=who==null?0:who.id;
        if(task==APPOINT&&who==null)return unavailable(task,"须先派驻有名册的士兵");
        if(task!=APPOINT&&(p==null||p.person==0))return unavailable(task,"请先任命总督");
        if(task!=CANCEL&&who==null)return unavailable(task,"总督已离任");
        boolean active=p!=null&&p.task!=0;
        if(task==CANCEL&&!active)return unavailable(task,"没有未结差遣");
        if(task!=CANCEL&&task!=RECALL&&active)return unavailable(task,"先结清现有差遣");
        if(task==APPOINT){
            if(p!=null&&p.person==id)return unavailable(task,"已任此职");
            if(who.fights<Barracks.VETERAN)return unavailable(task,"还须参战 "+(Barracks.VETERAN-who.fights)+" 场");
        }
        String why=access(c,site,task);
        if(task==RECALL&&why.isEmpty()&&c.company.occupied(c)>=c.limit())why="编制已满（含伤员）";
        int cost=0,amount=0,origin=-1,count=0,aide=-1;
        if(task>=MUSTER&&task<=PATROL){
            aide=helper(c,site,task);
            cost=aide<0?4:2;
            if(why.isEmpty())why=shortage(c,site,task);
            if(task==FOOD){
                Purchase goods=best(c,site);
                amount=goods.silver;origin=goods.market;count=goods.units;
                if(count==0&&why.isEmpty())why="相邻本国市场无余粮";
            }else{
                amount=task==MUSTER?c.hirePrice():10;
                count=1;
            }
            if(c.gold<cost+amount&&why.isEmpty())why="还缺 "+(cost+amount-c.gold)+" 银";
        }
        int action=task==APPOINT?FIRST_SEAT+list.indexOf(who):task;
        if(action>MASK)return unavailable(task,"请重新查阅驻军");
        int revisionId=Objects.hash(site,revision,c.day(),p==null?0:p.person,task,id,
            who==null?0:who.revision(),cost,amount,origin,count,aide,benefit(c,site,task),
            task==RECALL?recalledPay(c,who):0,active?p.amount:0);
        int packet=((revisionId&0x00ff_ffff)<<7)|action;
        return new Quote(task,id,packet,cost,amount,count,origin,aide,why);
    }
    public void command(Campaign c,int site,int packet){
        if(packet<0||!own(c,site)){c.message="请重新查看封地";return;}
        var roster=candidates(c,site);
        int key=packet&MASK,task=key>=FIRST_SEAT?APPOINT:key;
        if(task>RECALL||key==0||key>=FIRST_SEAT+roster.size()){c.message="请重新核对驻军";return;}
        Man m=task==APPOINT?roster.get(key-FIRST_SEAT):null;
        Quote q=quote(c,site,task,m==null?0:m.id,roster);
        if(q.packet!=packet){c.message="驻军或报价有变，请重新核对";return;}
        if(!q.available()){c.message=q.blocked;return;}
        Charge p=post(site);
        if(p==null)posts[site]=p=new Charge();
        if(task==APPOINT){
            Man old=find(roster,p.person);
            p.person=m.id;p.appointed=c.day();
            p.record(c,site,old==null?m.name+"出任总督":m.name+"接替"+old.name+"出任总督");
        }else if(task==RECALL){
            Man man=find(roster,p.person);
            p.person=p.appointed=0;
            c.roster.post(c,man.id,-1);
            String result=man.name+"卸任并归队";
            if(p.task!=0){finish(c,site,p,0,result);return;}
            p.record(c,site,result);
        }else if(task==RELEASE){
            p.record(c,site,find(roster,p.person).name+"卸任，仍在驻军中");
            p.person=p.appointed=0;
        }else if(task==CANCEL){
            finish(c,site,p,0,"撤销差遣");
            return;
        }else{
            c.gold-=q.total();
            p.task=task;p.start=p.last=c.day();p.progress=0;
            p.rate=q.fee;p.amount=q.amount;p.count=q.count;p.origin=q.origin;p.help=q.helper;
            p.record(c,site,name(task)+"已预付 "+q.total()+" 银，含传令费 "+p.rate+" 银");
        }
        revise();
    }
    /** Detach on the same server transition as a recall, dispersal, death or
     * evacuation. No one can hold a second post by returning to an old slot. */
    void departed(Campaign c,int site,int person){
        Charge p=post(site);
        if(p==null||p.person<=0||p.person!=person)return;
        p.person=p.appointed=0;
        if(p.task!=0)finish(c,site,p,0,"总督离任，差遣终止");
        else{p.record(c,site,"总督离任，职位空缺");revise();}
    }
    private void finish(Campaign c,int site,Charge p,int spent,String result){
        int refund=p.amount-spent;
        c.gold+=refund;
        result+="。实付 "+(spent+p.rate)+" 银"+(refund>0?"，退回 "+refund+" 银":"");
        p.clear();revise();p.record(c,site,result);
    }
    private void settle(Campaign c,int site,Charge p){
        String why=shortage(c,site,p.task);
        if(!why.isEmpty()){finish(c,site,p,0,why);return;}
        Site s=c.sites.get(site);
        if(p.task==FOOD){
            if(!supplies(c,p.origin,site)){finish(c,site,p,0,"供货地暂停交易");return;}
            Site from=c.sites.get(p.origin);
            Purchase supply=price(from,p.origin,Math.min(p.count,s.space(0)),p.amount);
            from.stock[0]-=supply.units;s.stock[0]+=supply.units;
            from.cash+=supply.silver;
            finish(c,site,p,supply.silver,supply.units==0?"行情或存粮有变，未成交":from.name+"送达，入库面包 "+supply.units+" 份");
        }else if(p.task==MUSTER){
            int cost=c.hirePrice();
            if(cost>p.amount){finish(c,site,p,0,"募兵费上涨，未招募");return;}
            s.recruits--;c.roster.reinforce(c,site,0,1,"留守募兵");
            finish(c,site,p,cost,"驻军增募 1 名民兵");
        }else{
            int loyalty=loyalty(c,site),aid=goodwill(c,site);
            s.stock[0]-=2;
            c.war.allegiance(site,loyalty);c.compact.localAid(c,site,aid);
            finish(c,site,p,p.amount,"用了 2 份面包，忠诚提高 "+loyalty+" 点，民心提高 "+aid+" 点");
        }
    }
    public void day(Campaign c){
        int now=c.day();
        for(int i=0;i<posts.length;i++){
            Charge p=posts[i];
            if(p==null||p.person<=0)continue;
            if(officer(c,i)==null){departed(c,i,p.person);continue;}
            if(p.task==0||p.last>=now)continue;
            p.last=now;
            if(now<=p.start+TERM&&safe(c,i)&&++p.progress==DAYS)settle(c,i,p);
            else if(now>=p.start+TERM)finish(c,i,p,0,"期限已过");
        }
    }
    public boolean valid(Campaign c){
        if(posts==null||posts.length!=SITES||revision<0||revision>0x00ff_ffff)return false;
        HashSet<Integer> officers=new HashSet<>();
        for(int i=0;i<posts.length;i++){
            Charge p=posts[i];if(p==null)continue;
            if(!place(c,i)||p.person<0||p.appointed<0||p.appointed>c.day()||(p.person==0)!=(p.appointed==0)||
                p.person>0&&!officers.add(p.person)||p.ledger==null||p.ledger.size()>AUDIT)return false;
            for(String text:p.ledger)if(text==null||text.length()>180)return false;
            if(p.task==0){
                if(p.start!=0||p.last!=0||p.progress!=0||p.rate!=0||p.amount!=0||p.count!=0||p.origin!=-1||p.help!=-1)return false;
                continue;
            }
            if(p.person==0||p.start<p.appointed||p.last<p.start||p.last>c.day()||p.progress<0||
               p.progress>=DAYS||p.progress>p.last-p.start||p.help< -1||p.help>=8||p.rate!=(p.help<0?4:2))return false;
            if(p.task==FOOD){
                if(!place(c,p.origin)||p.origin==i||p.count<1||p.count>CAP||p.amount<2*p.count||p.amount>10*p.count)return false;
            }else if(p.origin!=-1||p.count!=1||(p.task==PATROL?p.amount!=10:
                     p.task!=MUSTER||p.amount!=Campaign.HIRE&&p.amount!=Campaign.HIRE-2))return false;
        }
        return true;
    }
}
