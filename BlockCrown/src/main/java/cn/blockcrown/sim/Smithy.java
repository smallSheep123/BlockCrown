package cn.blockcrown.sim;

import java.util.List;
import java.util.ArrayList;
import static cn.blockcrown.sim.Campaign.*;

/**
 * A campaign-owned rack. Physical stacks are issued by the field server, never
 * taken from, or credited to, the survival inventory. An offer is regenerated
 * from the campaign seed, town and five-day market period without touching RNG.
 */
public final class Smithy {
    public static final int SLOTS=5, FORMS=24, PERIOD=5;
    public static final int MAKE=1, ORDER=2, CARRY=3, PUT_BACK=4, SMELT=5, HAND_IN=6;
    public static final int WOOD=2, HIDE=4, IRON=5;
    private static final int COOL=3*PER_HOUR;
    public static final String[] TYPE={"军剑","战斧","骑枪"};
    public static final String[] GRADE={"平锻","精锻","百炼"};
    private static final String[][] HEAD={{"窄锋","阔锋"},{"月牙刃","重钺刃"},{"菱尖","翼尖"}};
    private static final String[][] HAFT={{"短柄","长柄"},{"短柄","长柄"},{"短杆","长杆"}};
    private static final String[][] CAP={{"圆首","棱首"},{"皮缠柄","铁箍柄"},{"皮护手","铁护手"}};
    private static final int[] REQUIRED={0,8,24};
    private int revision,practice,ready,made,delivered,broken;
    private int worn=-1;
    private Weapon[] rack=new Weapon[SLOTS];
    // Last fulfilled market period, counted from one. Realms can change hands.
    private int[] supplied=new int[Realm.PLACES.length];
    private ArrayList<Entry> receipts=new ArrayList<>();

    public record Entry(int day,int town,int action,int form,int grade,int paid,int earned){}
    public List<Entry> history(){return List.copyOf(receipts);}
    public int orders(){return delivered;}
    public int forged(){return made;}
    public int points(){return practice;}
    public int grade(){return practice<8?0:practice<24?1:2;}
    public int next(){return grade()==2?0:REQUIRED[grade()+1]-practice;}
    public int limit(){return 5+grade();}
    public int heat(Campaign c){return Math.max(0,limit()-Math.max(0,ready-c.time+COOL-1)/COOL);}
    public int rest(Campaign c,int cost){
        return Math.max(0,(ready-c.time-(limit()-cost)*COOL+PER_HOUR-1)/PER_HOUR);
    }
    public int worn(){return worn;}
    public Weapon get(int n){return n>=0&&n<SLOTS?rack[n]:null;}
    public Weapon held(){return get(worn);}
    public int blade(Campaign c){return held()==null?c.gear.worn[4]:held().type();}
    public String weaponName(Campaign c){return held()==null?Wardrobe.PIECES[4][c.gear.worn[4]]:held().name();}
    public int weight(Campaign c){return c.gear.weight()-Wardrobe.MASS[4][c.gear.worn[4]]+Wardrobe.MASS[4][blade(c)];}
    public double strength(){return held()==null?0:held().power()*.01;}
    public int space(){for(int i=0;i<rack.length;i++)if(rack[i]==null)return i;return -1;}
    void ordinary(){if(worn>=0){worn=-1;revision++;}}

    /** form = eight shapes per weapon. Bits from low to high select head,
     * shaft length, and pommel or ferrule. Model ids remain stable on upgrade. */
    public record Weapon(int form,int grade,int day,int town){
        public int type(){return form/8;}
        public boolean heavy(){return (form&1)!=0;}
        public boolean longer(){return (form&2)!=0;}
        public boolean metal(){return (form&4)!=0;}
        public String part(int part){
            int pick=(form>>part)&1;
            return switch(part){case 0->HEAD[type()][pick];case 1->HAFT[type()][pick];default->CAP[type()][pick];};
        }
        public String name(){return GRADE[grade]+" "+part(0)+TYPE[type()];}
        public String details(){return part(0)+"、"+part(1)+"、"+part(2);}
        // Hundredths preserve the exact figures shown on the order and in combat.
        public int edge(){return (heavy()?125:20)+(longer()?0:15)+(metal()?45:-15)+grade*35;}
        public int tempo(){return (heavy()?-10:9)+(longer()?-7:4)+(metal()?-6:8)+grade*3;}
        public int reach(){return longer()?(type()==2?55:35):0;}
        public int damage(){return switch(type()){case 0->600;case 1->900;default->700;}+edge();}
        public int speed(){return switch(type()){case 0->160;case 1->90;default->110;}+tempo();}
        public int distance(){return (type()==2?460:300)+reach();}
        public int power(){return 12+grade*9+(heavy()?4:3)+(longer()?3:1)+(metal()?1:3);}
        public int iron(){return (type()==2?1:2)+(heavy()?1:0)+(metal()?1:0);}
        public int wood(){return (type()==2?3:1)+(longer()?1:0);}
        public int hide(){return metal()?1:2;}
        public int heat(){return 2+(heavy()?1:0);}
        public int fee(){return 6+type()*2+(heavy()?3:0)+(metal()?2:0);}
        public int recoverIron(){return Math.max(1,iron()/2);}
        public int recoverWood(){return wood()/2;}
        public boolean valid(Campaign c){
            return form>=0&&form<FORMS&&grade>=0&&grade<=2&&day>=1&&day<=c.day()&&
                town>=0&&town<c.sites.size()&&c.sites.get(town).town;
        }
    }

    public record Offer(Weapon sample,int period,int lastDay,boolean closed,int spare,int reward){
        public boolean accepts(Weapon w){
            return w!=null&&w.type()==sample.type()&&((w.form()^sample.form())&~(1<<spare))==0;
        }
        public int pay(Weapon w){
            if(!accepts(w))return 0;
            return reward+(w.form()==sample.form()?20:0)+w.grade()*9;
        }
        public int alternate(){return sample.form()^(1<<spare);}
    }
    public Offer offer(Campaign c){
        if(c.here<0||c.here>=c.sites.size()||!c.sites.get(c.here).town)return null;
        int period=(c.day()-1)/PERIOD+1;
        long x=Terrain.mix(c.seed+0x1fb2L*c.here);
        long y=Terrain.mix(x+211L*period)>>>1;
        int shape=(int)(((x>>>1)%3+period)%3)*8+(int)(y%8);
        var w=preview(c,shape);
        int spare=(int)((y>>>4)%3);
        int fair=w.fee()+w.iron()*14+w.wood()*4+w.hide()*9+22;
        return new Offer(w,period,period*PERIOD,supplied[c.here]==period,spare,fair);
    }
    public Weapon preview(Campaign c,int form){
        return form>=0&&form<FORMS?new Weapon(form,grade(),c.day(),c.here):null;
    }
    /** Supplies are bought one at a time at the same marginal prices as the market.
     * Moving them directly to the forge cannot overflow the player's cargo. */
    public record Bill(int iron,int wood,int hide,int silver,boolean shortage){
        public int amount(int good){return good==IRON?iron:good==WOOD?wood:hide;}
    }
    public Bill bill(Campaign c,Weapon w){
        int iron=Math.max(0,w.iron()-c.cargo[IRON]);
        int wood=Math.max(0,w.wood()-c.cargo[WOOD]);
        int hide=Math.max(0,w.hide()-c.cargo[HIDE]);
        Site s=c.here>=0&&c.here<c.sites.size()?c.sites.get(c.here):null;
        int cost=0;boolean shortfall=false;
        for(int good:new int[]{IRON,WOOD,HIDE}){
            int n=good==IRON?iron:good==WOOD?wood:hide;
            if(n==0)continue;
            if(s==null||n>s.stock[good]){shortfall=true;continue;}
            for(int j=0;j<n;j++)cost+=s.price(good,s.stock[good]-j,true);
        }
        return new Bill(iron,wood,hide,cost,shortfall);
    }
    public String access(Campaign c){
        if(c.encounter>=0||c.mission.active()||c.naval.afloat()||c.domain.siege>=0)return "战时或在海上无法开炉";
        if(c.here<0||c.here>=c.sites.size()||!c.sites.get(c.here).town)return "到城镇的铁匠铺";
        return TradeGuide.block(c,c.here);
    }
    public record Quote(int action,int arg,int seal,Weapon weapon,int cost,int pay,int fuel,String lock){
        public int packet(){return action*64+arg;}
        public boolean allowed(){return lock.isEmpty();}
    }
    public Quote quote(Campaign c,int action,int arg){
        if(action<MAKE||action>HAND_IN||arg<0||arg>=(action<=ORDER?FORMS:SLOTS))return null;
        boolean build=action==MAKE||action==ORDER,turn=action==ORDER||action==HAND_IN;
        Weapon w=build?preview(c,arg):get(arg);
        if(w==null)return null;
        boolean field=action==CARRY||action==PUT_BACK;
        var s=c.here>=0&&c.here<c.sites.size()?c.sites.get(c.here):null;
        Offer offer=turn?offer(c):null;
        Bill b=build?bill(c,w):null;
        int fuel=build?w.heat():action==SMELT?1:0;
        int cost=build?w.fee()+b.silver():0;
        int pay=offer==null?0:offer.pay(w);
        String lock=field?(c.encounter>=0||c.mission.active()||c.domain.siege>=0||c.naval.afloat()?"交战或在海上无法换装":""):access(c);
        if(lock.isEmpty()){
            if(action==CARRY&&worn==arg)lock="已佩带";
            else if(action==PUT_BACK&&worn!=arg)lock="未佩带";
            else if(!build&&!field&&worn==arg)lock="请先卸下这件兵刃";
            else if(action==MAKE&&space()<0)lock="兵器架已满";
            else if(turn&&offer.closed())lock="本期委托已经交付";
            else if(turn&&pay==0)lock="与委托要求不符";
            else if(build&&b.shortage())lock="本城材料不足";
            else if(build&&cost>c.gold)lock="还差 "+(cost-c.gold)+" 银";
            else if(turn&&s.cash<pay)lock="本城付不起这笔酬金";
            else if(action==SMELT&&c.capacity()-c.load()<w.recoverIron()+w.recoverWood())lock="行囊放不下回收材料";
            else if(heat(c)<fuel)lock="再歇 "+rest(c,fuel)+" 小时";
        }
        int seal=revision*131+c.day();
        seal=seal*53+c.here+1;seal=seal*7+action;seal=seal*67+arg;
        seal=seal*31+cost;seal=seal*31+pay;seal=seal*31+worn+1;
        if(build)seal=seal*257+(b.iron()*32+b.wood()*4+b.hide());
        return new Quote(action,arg,seal,w,cost,pay,fuel,lock);
    }
    void command(Campaign c,int packet,int seal){
        if(packet<64||packet>=7*64)return;
        Quote q=quote(c,packet/64,packet%64);
        if(q==null||q.seal()!=seal||!q.allowed())return;
        int kind=q.action(),n=q.arg();
        Weapon w=q.weapon();
        revision++;
        if(kind==CARRY||kind==PUT_BACK){
            worn=kind==CARRY?n:-1;
            c.message=kind==CARRY?"佩上"+w.name():"收起"+w.name()+"，换回"+weaponName(c);
            return;
        }
        var site=c.sites.get(c.here);
        if(kind==MAKE||kind==ORDER){
            for(int g:new int[]{IRON,WOOD,HIDE}){
                int count=g==IRON?w.iron():g==WOOD?w.wood():w.hide();
                int take=Math.min(c.cargo[g],count);c.cargo[g]-=take;site.stock[g]-=count-take;
            }
            made++;
            practice=Math.min(24,practice+1+(w.heavy()?1:0));
            if(kind==MAKE)rack[space()]=w;
        }
        if(kind==SMELT){
            rack[n]=null;broken++;
            c.cargo[IRON]+=w.recoverIron();c.cargo[WOOD]+=w.recoverWood();
        }
        if(kind==ORDER||kind==HAND_IN){
            if(kind==HAND_IN)rack[n]=null;
            supplied[c.here]=(c.day()-1)/PERIOD+1;
            delivered++;
            practice=Math.min(24,practice+2);
        }
        if(q.fuel()>0)ready=Math.max(ready,c.time)+COOL*q.fuel();
        c.gold+=q.pay()-q.cost();site.cash+=q.cost()-q.pay();
        receipts.add(0,new Entry(c.day(),c.here,kind,w.form(),w.grade(),q.cost(),q.pay()));
        if(receipts.size()>12)receipts.remove(receipts.size()-1);
        c.note(site.name+"  "+switch(kind){
            case MAKE->"锻成"+w.name()+"，支出 "+q.cost()+" 银，存入兵器架";
            case SMELT->"拆解"+w.name()+"，取回铁锭 "+w.recoverIron()+"、原木 "+w.recoverWood();
            default->"交付"+w.name()+"，收到 "+q.pay()+" 银"+(q.cost()>0?"，支出 "+q.cost()+" 银":"");
        });
    }
    public boolean valid(Campaign c){
        if(revision<0||practice<0||practice>24||ready<0||(long)ready>c.time+(long)COOL*limit()||
            made<0||made>revision||delivered<0||broken<0||worn< -1||worn>=SLOTS||rack==null||rack.length!=SLOTS||
            worn>=0&&get(worn)==null||supplied==null||supplied.length!=c.sites.size()||
            receipts==null||receipts.size()>12)return false;
        long total=(long)delivered+broken;
        for(var w:rack)if(w!=null){
            if(!w.valid(c)||w.grade()>grade())return false;
            total++;
        }
        if(total!=made)return false;
        int used=0;
        for(int i=0;i<supplied.length;i++)if(supplied[i]!=0){
            if(!c.sites.get(i).town||supplied[i]<0||supplied[i]>(c.day()-1)/PERIOD+1)return false;
            used++;
        }
        if(used>delivered||delivered>0&&used==0)return false;
        int last=c.day();
        for(Entry e:receipts){
            if(e==null||e.day()>last||!new Weapon(e.form(),e.grade(),e.day(),e.town()).valid(c)||
                e.action()!=MAKE&&e.action()!=ORDER&&e.action()!=SMELT&&e.action()!=HAND_IN||
                e.paid()<0||e.paid()>300||e.earned()<0||e.earned()>300||
                (e.action()==MAKE||e.action()==ORDER)!=(e.paid()>0)||
                (e.action()==ORDER||e.action()==HAND_IN)!=(e.earned()>0))return false;
            last=e.day();
        }
        return true;
    }
}
