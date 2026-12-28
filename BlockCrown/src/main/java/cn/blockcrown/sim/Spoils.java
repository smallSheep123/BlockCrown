package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Smithy.*;

/** One field recovery pile per victorious land battle. It is separate from
 * the immutable battle receipt and from the intact item already collected.
 * No campaign clock, loot RNG, paid troops or NPC markets are advanced here. */
public final class Spoils {
    public static final int PACK=1, STORE=2, SHARE=3, KIT=4;
    public static final int LAST=KIT+3;
    private int action,day,place=-1,paid,experience,morale;
    public record Proposal(int action,int seal,int silver,int experience,int morale,String lock){
        public boolean enabled(){return lock.isEmpty();}
    }
    public int choice(){return action;}
    public int day(){return day;}
    public int silver(){return paid;}
    public int xp(){return experience;}
    public int cheer(){return morale;}
    public int site(){return place;}
    public static String label(int n){
        return switch(n){
            case PACK->"拆料装车";case STORE->"拨给驻地";case SHARE->"分给弟兄";
            case KIT,KIT+1,KIT+2,KIT+3->"换发"+UNITS[n-KIT];
            default->"清点残械";
        };
    }
    // Draw at most one bundle per group of eight opponents. Dismantling
    // cannot recover a full new weapon from a single one-man encounter.
    public int iron(FieldRecord r){return can(r)?Math.min(3,(r.opponents()+5)/8):0;}
    public int wood(FieldRecord r){return can(r)?1+(r.walled()&&r.opponents()>=6?1:0):0;}
    public int hides(FieldRecord r){return can(r)?Math.min(2,r.opponents()/5):0;}
    public int burden(FieldRecord r){return iron(r)+wood(r)+hides(r);}
    public int credit(FieldRecord r){return Math.min(40,iron(r)*10+wood(r)*3+hides(r)*5);}
    public int discount(FieldRecord r,int arm){
        return arm>=0&&arm<4?Math.min(Company.COST[arm]/2,credit(r)):0;
    }
    public boolean can(FieldRecord r){return r!=null&&r.present()&&r.won()&&r.opponents()>0;}
    public int expires(FieldRecord r){return r.battleDay()+2;}
    public boolean pending(Campaign c){
        var r=c.fieldRecord;return can(r)&&action==0&&c.day()<=expires(r);
    }
    public String contents(FieldRecord r){
        return "铁锭 "+iron(r)+" 份、原木 "+wood(r)+" 份、皮革 "+hides(r)+" 份";
    }
    public String reason(Campaign c){
        var r=c.fieldRecord;
        if(!can(r))return "这一仗没有留下可以回收的军械";
        if(action!=0)return "已分配";
        if(c.day()>expires(r))return "已过清点期限";
        if(c.encounter>=0||c.mission.active()||c.naval.afloat()||c.domain.siege>=0)return "等战事平息或返港再清点";
        return "";
    }
    private int cheer(Campaign c){
        return Math.max(0,Math.min(100-c.morale,1+Math.min(3,credit(c.fieldRecord)/Math.max(5,c.count()))));
    }
    public Proposal offer(Campaign c,int request){
        if(request<PACK||request>LAST)return null;
        var r=c.fieldRecord;
        String why=reason(c);
        int arm=request-KIT;
        int price=arm<0?0:Company.COST[arm]-discount(r,arm),xp=arm<0?0:Company.TRAIN[arm];
        int spirit=request==SHARE?cheer(c):0;
        var at=c.here<0||c.here>=c.sites.size()?null:c.sites.get(c.here);
        if(why.isEmpty()){
            if(request==PACK){
                int room=c.capacity()-c.load();
                if(room<burden(r))why="还差 "+(burden(r)-room)+" 格行囊";
            }else if(request==STORE){
                if(at==null||at.lord!=Dominion.HOLDER||!c.company.friendly(c))why="到未受围的自家封地";
                else if(at.space(IRON)<iron(r)||at.space(WOOD)<wood(r)||at.space(HIDE)<hides(r))why="驻地仓库装不下";
            }else if(request==SHARE){
                if(c.count()<1)why="队中无人";
                else if(spirit<=0)why="士气已满";
            }else if(c.company.owns(arm))why="已有此项契约";
            else if(c.troops[arm]<1)why="本队没有在勤的"+UNITS[arm];
            else why=c.company.issueBlock(c,arm,discount(r,arm));
        }
        int seal=r.number()*131+c.day();
        seal=seal*11+request;seal=seal*53+c.here+1;
        seal=seal*41+credit(r);seal=seal*121+spirit;
        if(request>=KIT){
            seal=seal*41+c.troops[arm];seal=seal*131+c.wages();
            seal=seal*31+c.company.contracts;seal=seal*31+c.company.issued;
        }
        if(request==STORE&&at!=null)seal=seal*31+at.faction;
        return new Proposal(request,seal,price,xp,spirit,why);
    }
    void command(Campaign c,int request,int seal){
        Proposal q=offer(c,request);var r=c.fieldRecord;
        if(q==null||!q.enabled()||seal!=q.seal())return;
        if(request==PACK){
            c.cargo[IRON]+=iron(r);c.cargo[WOOD]+=wood(r);c.cargo[HIDE]+=hides(r);
        }else if(request==STORE){
            var at=c.sites.get(c.here);
            at.stock[IRON]+=iron(r);at.stock[WOOD]+=wood(r);at.stock[HIDE]+=hides(r);
        }else if(request==SHARE)c.morale+=q.morale();
        else if(!c.company.issue(c,request-KIT,true,discount(r,request-KIT)))return;
        day=c.day();place=c.here;action=request;paid=q.silver();experience=q.experience();morale=q.morale();
        c.note("清点残械，"+label(action)+"。"+receipt(c));
    }
    public String receipt(Campaign c){
        if(action==SHARE)return "士气 +"+morale+" 点";
        if(action>=KIT)return Company.ISSUE[action-KIT]+"，支出 "+paid+" 银、"+experience+" 点部队经验";
        if(action==STORE)return c.sites.get(place).name+"入库，"+contents(c.fieldRecord);
        return action==PACK?contents(c.fieldRecord):"";
    }
    public boolean valid(Campaign c){
        if(action==0)return day==0&&place==-1&&paid==0&&experience==0&&morale==0;
        var r=c.fieldRecord;
        if(action<PACK||action>LAST||!can(r)||day<r.battleDay()||day>expires(r)||day>c.day()||
            place< -1||place>=c.sites.size()||(action==STORE||action>=KIT)&&place<0)return false;
        if(action>=KIT){
            int arm=action-KIT;
            return c.company.owns(arm)&&morale==0&&paid==Company.COST[arm]-discount(r,arm)&&experience==Company.TRAIN[arm];
        }
        return paid==0&&experience==0&&(action==SHARE?morale>=1&&morale<=4:morale==0);
    }
}
