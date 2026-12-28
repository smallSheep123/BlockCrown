package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import static cn.blockcrown.sim.Campaign.PER_DAY;

/** The escort is bounded by Company. Older saves had only a count. Start
 * observing those people at import without inventing a unit or a past date. */
public final class Parole {
    public static final int MEAL=4, SIGN=Campaign.HIRE;
    private static final int MAX=16;
    public record Entry(int id,String name,int site,int side,String origin,int since,int cared,int resume,boolean legacy){
        public boolean treated(){return cared>=0;}
        public int day(){return since/PER_DAY+1;}
        public String source(){
            return (side>=0?Campaign.FACTIONS[side]+"，":"")+origin;
        }
        public long due(){
            return Math.max(Math.max((long)since+2*PER_DAY,(long)cared+PER_DAY),resume);
        }
    }
    private final ArrayList<Entry> people=new ArrayList<>();
    private int serial,revision;
    public int entered,last;
    public List<Entry> entries(){return List.copyOf(people);}
    int stamp(){return revision;}
    private void changed(){revision=(revision+1)&0x3fffffff;}
    private Entry find(int id){
        for(Entry e:people)if(e.id==id)return e;
        return null;
    }
    void reserve(Set<String> names){
        for(Entry e:people)names.add(e.name);
    }
    boolean reserved(String name){
        for(Entry e:people)if(name.equals(e.name))return true;
        return false;
    }
    public boolean valid(Campaign c){
        if(people==null||c.company.prisoners<0||c.company.prisoners>MAX||serial<0||revision<0||revision>0x3fffffff||
                last<0||last>0&&last<=ComradeLook.COUNT||entered<0||entered>serial-people.size()||
                (entered==0)!=(last==0)||people.size()>MAX)return false;
        if(people.size()!=c.company.prisoners&&!(people.isEmpty()&&serial==0))return false;
        int id=0;
        Set<String> names=new HashSet<>();
        for(var e:people){
            if(e==null||e.id<=id||e.id>serial||e.name==null||e.name.isBlank()||e.name.length()>32||!names.add(e.name)||
                e.origin==null||e.origin.isBlank()||e.origin.length()>40||e.site< -1||e.site>=c.sites.size()||
                e.side< -1||e.side>=Campaign.FACTIONS.length||e.since<0||e.since>c.time||
                e.cared< -1||e.cared>c.time||e.treated()&&e.cared<e.since||
                e.resume<0||e.resume>0&&e.resume<=e.since||e.resume>(long)c.time+PER_DAY||
                e.legacy&&(e.site!=-1||e.side!=-1))return false;
            id=e.id;
        }
        return true;
    }
    public boolean restore(Campaign c){
        if(c.company.prisoners==0||serial!=0||!people.isEmpty())return false;
        align(c);return true;
    }
    // Count-only imports and compatibility calls do not backdate service.
    // Reconcile before a real mutation only, never when paging through B.
    void align(Campaign c){
        int expected=c.company.prisoners;
        if(expected<0||expected>MAX)throw new IllegalArgumentException("Invalid escort");
        if(expected==people.size())return;
        if(expected==0)people.clear();
        else if(expected<people.size())people.subList(0,people.size()-expected).clear();
        else append(c,expected-people.size(),-1,-1,"旧册未记",true);
        changed();
    }
    void append(Campaign c,int n,int site,int side,String source,boolean legacy){
        if(n==0)return;
        if(site<0||site>=c.sites.size())site=-1;
        if(side<0||side>=Campaign.FACTIONS.length)side=-1;
        if(source==null||source.isBlank())source="战后收俘";
        if(source.length()>40)source=source.substring(0,40);
        for(int i=0;i<n;i++){
            int id=++serial;
            people.add(new Entry(id,c.roster.captiveName(c,id,site),site,side,source,c.time,-1,0,legacy));
        }
        changed();
    }
    /** A captain can identify soldiers of his own banner. Only old,
     * unlabelled names may stand in. Never give away another nation's men. */
    int identified(int side){
        int n=0;
        for(Entry e:people)if(e.side==side&&!e.legacy)n++;
        return n;
    }
    int exchangeable(Campaign c,int side){
        int n=Math.max(0,c.company.prisoners-people.size());
        for(Entry e:people)if(e.side==side||e.legacy)n++;
        return Math.min(n,c.company.prisoners);
    }
    boolean exchange(Campaign c,int side,int n){
        if(n<=0||exchangeable(c,side)<n)return false;
        align(c);
        if(exchangeable(c,side)<n)return false;
        for(int pass=0;pass<4&&n>0;pass++){
            for(int i=0;i<people.size()&&n>0;){
                Entry e=people.get(i);
                if((pass<2?e.side==side&&!e.legacy:e.legacy)&&e.treated()==((pass&1)!=0)){
                    people.remove(i);c.company.volunteered();n--;
                }else i++;
            }
        }
        changed();return n==0;
    }
    void remove(int n){
        // Exchange, sale and release use the same queue, oldest untreated
        // first. A man already provisioned is kept if another can go instead.
        while(n-->0){
            int i=0;
            while(i<people.size()&&people.get(i).treated())i++;
            people.remove(i==people.size()?0:i);
        }
        changed();
    }
    void hungry(Campaign c){
        if(people.isEmpty())return;
        int until=(int)Math.min(Integer.MAX_VALUE,(long)c.time+PER_DAY);
        people.replaceAll(e->new Entry(e.id,e.name,e.site,e.side,e.origin,e.since,e.cared,until,e.legacy));
        changed();
    }
    public record Offer(Entry person,int waitHours,int will,int threshold,int honour,int purse,int days,int pay,
                        int reserve,int spaces,int ticket,String blocked){
        public boolean available(){return ticket>=0&&blocked.isEmpty();}
        public boolean join(){return person!=null&&person.treated();}
        public boolean willing(){return join()&&waitHours==0&&will>=threshold;}
    }
    public Offer offer(Campaign c,int id){
        Entry e=find(id);
        if(e==null)return new Offer(null,0,0,0,0,0,0,0,0,0,-1,"请重新查看押队");
        int wait=(int)Math.max(0,(e.due()-c.time+Campaign.PER_HOUR-1)/Campaign.PER_HOUR);
        // A stable threshold belongs to this entry, even if another prisoner
        // leaves first. Opening the book and paying cannot reroll a person.
        int threshold=65+Terrain.hash(c.seed,e.id,37*e.site+e.side)%33;
        int honour=c.honour.value(c,Honour.WORD)+c.honour.value(c,Honour.CARE);
        int pay=c.wagesWith(TroopKit.pay(0,c.company.uses(0)));
        int saved=c.gold-SIGN-(e.treated()?0:MEAL);
        int purse=saved>=7L*pay?8:saved>=3L*pay?4:saved>=pay?0:-8;
        int days=Math.min(10,2*Math.max(0,(c.time-e.since)/PER_DAY-2));
        int will=c.morale+honour+purse+days;
        int reserve=c.company.exchangeNeed(c),spaces=c.limit()-c.company.occupied(c);
        int comrades=reserve-(c.household.held>=0?3:0);
        String reason=block(c,e,reserve,comrades,spaces,wait,will>=threshold);
        int signature=Objects.hash(revision,id,e,c.here,c.day(),c.gold,c.cargo[0],c.morale,honour,pay,will,
            threshold,c.company.prisoners,c.company.escort(c),reserve,comrades,spaces,c.company.issued);
        return new Offer(e,wait,will,threshold,honour,purse,days,pay,reserve,spaces,
            reason.isEmpty()?signature&Integer.MAX_VALUE:-1,reason);
    }
    private String block(Campaign c,Entry e,int reserve,int comrades,int spaces,int wait,boolean willing){
        if(c.company.prisoners!=people.size())return "押队有变，请重新查看";
        if(c.naval.sailing())return "航行中，请先靠港";
        if(c.encounter>=0||c.mission.active()||c.domain.siege>=0)return "请先结束遭遇或围城";
        if(c.company.prisoners>c.company.escort(c))return "押送人手不足";
        if(c.company.prisoners<=reserve)return "营救亲友须留 "+reserve+" 名俘虏";
        if(!e.treated()){
            if(c.gold<MEAL)return "缺 "+(MEAL-c.gold)+" 银";
            if(c.cargo[0]<1)return "须有 1 份面包";
            return "";
        }
        if(wait>0)return "还须等 "+wait+" 小时";
        if(!c.company.friendly(c)||c.war.burned(c,c.here))return "须到未受围且完好的友好聚落";
        if(c.compact.draftFrozen(c,c.here))return "此地暂停征兵";
        if(spaces<=0)return "编制已满，含伤员";
        if(spaces<=comrades)return "给被俘同袍留出 "+comrades+" 个编制";
        if(c.gold<SIGN)return "缺 "+(SIGN-c.gold)+" 银";
        if(c.cargo[0]<c.dailyFood())return "全队口粮不足一天";
        if(!willing)return "不愿入伍，仍可宽释或交换";
        return "";
    }
    void command(Campaign c,int id,int packet){
        Offer q=offer(c,id);
        if(!q.available()||packet!=q.ticket){
            c.message=q.available()?"押队或待遇有变，请重新核对":q.blocked;return;
        }
        Entry e=q.person;
        if(!q.join()){
            c.gold-=MEAL;c.cargo[0]--;
            people.set(people.indexOf(e),new Entry(e.id,e.name,e.site,e.side,e.origin,e.since,c.time,e.resume,e.legacy));
            c.note("已给"+e.name+" 1 份面包和 "+MEAL+" 银，仍可交换或宽释");
        }else{
            // Leave no gap between consuming this exact slot and admitting
            // its owner. Never call the ransom, pardon or honour paths here.
            people.remove(e);
            c.company.volunteered();c.gold-=SIGN;
            last=c.roster.volunteer(c,e);entered++;
            c.note(e.name+"自愿入伍，来自"+e.origin+"。支付 "+SIGN+" 银，全队日饷 "+c.wages()+" 银");
            c.stories.recruited(c,1);
        }
        changed();
    }
}
