package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Roster.Man;

/** The unnamed legacy order and the named selection use the same checks and
 * charge. Slot bytes address one particular snapshot; the seal includes the
 * permanent personnel records at those slots, not just the size of the army. */
public final class TrainingRoll {
    private TrainingRoll(){}
    public static final int MAX=5;

    public record Offer(int target,int qty,int silver,int xp,int wages,int load,int uniforms,int wishes,
                        int spirit,int slots,int ticket,String blocked){
        public boolean available(){return blocked.isEmpty()&&ticket>=0;}
    }
    private static boolean arm(int role){return role>0&&role<UNITS.length;}
    public static String camp(Campaign c){
        if(c.naval.sailing())return "航行途中请先靠港";
        if(c.encounter>=0||c.mission.active()||c.domain.siege>=0)return "战斗或围城中暂缓晋升";
        return "";
    }
    public static String individual(Campaign c,Man m,int role){
        if(!arm(role))return "请选择晋升兵种";
        if(m==null)return "查无此人";
        if(m.status==Roster.WOUNDED)return "伤愈归队后可晋升";
        if(m.status!=Roster.READY)return "须先归队";
        if(m.role!=0)return "只可训练民兵";
        int office=Barracks.leader(c,m);
        if(office>0&&office!=Lineup.group(role))return "先在野战布阵中改任队长";
        return camp(c);
    }
    /** Ordinary volunteers first. The three comrades are never silently
     * substituted for a selected person, even if the new purse permits it. */
    public static List<Man> roll(Campaign c){
        var ordered=new ArrayList<Man>();
        var roster=c.roster.people(c);
        for(int pass=0;pass<2;pass++)
            for(Man m:roster)if(m.role==0&&m.status==Roster.READY&&(m.member>=0)==(pass==1))ordered.add(m);
        return ordered;
    }
    public static String reason(Campaign c,Man m,int role){
        String why=individual(c,m,role);
        if(!why.isEmpty())return why;
        if(c.xp<XP[role])return "部队经验不足";
        return c.gold<c.trainingPrice(role)?"银币不足":"";
    }
    private static String funds(Campaign c,int silver,int xp){
        int due=silver-c.gold,shortage=xp-c.xp;
        if(due>0)return "差 "+due+" 银"+(shortage>0?"、"+shortage+" 点经验":"");
        return shortage>0?"差 "+shortage+" 点部队经验":"";
    }
    public static int affordable(Campaign c,int role){
        if(!arm(role)||!camp(c).isEmpty())return 0;
        return Math.min(c.troops[0],Math.min(c.xp/XP[role],c.gold/c.trainingPrice(role)));
    }
    private static Offer unavailable(int role,String why){
        return new Offer(role,0,0,0,0,0,0,0,0,0,-1,why);
    }
    public static Offer offer(Campaign c,int role,List<Integer> ids){
        return quote(c,role,ids,roll(c));
    }
    private static Offer quote(Campaign c,int role,List<Integer> ids,List<Man> pool){
        if(!arm(role))return unavailable(role,"请选择晋升兵种");
        if(ids==null||ids.isEmpty())return unavailable(role,"请在名册上选人");
        if(ids.size()>MAX)return unavailable(role,"每次至多选 "+MAX+" 人");
        int n=ids.size(),silver=c.trainingPrice(role)*n,xp=XP[role]*n;
        int wages=0,wishes=0,reset=0;
        int positions=0,seal=role<<8;
        int state=Objects.hash(c.day(),c.gold,c.xp,c.troops[0],c.company.contracts,c.company.issued,
            role,n,silver,xp,c.morale,c.wages(),c.capacity());
        String why=camp(c);
        for(int i=0;i<n;i++){
            Integer id=ids.get(i);
            if(id==null||id<=0||ids.indexOf(id)!=i)return unavailable(role,"请勿重复点名");
            int index=0;
            while(index<pool.size()&&pool.get(index).id!=id)index++;
            if(index>=pool.size()||index>=255)return unavailable(role,"名册已变，请重新点名");
            Man m=pool.get(index);
            if(why.isEmpty())why=individual(c,m,role);
            if(TroopKit.wish(m)==role)wishes++;
            if(m.fitting()!=Barracks.FOLLOW)reset++;
            wages+=TroopKit.pay(role,c.company.uses(role))-TroopKit.pay(m.role,m.issued(c));
            state=Objects.hash(state,m.id,m.revision(),m.member,m.fitting(),Barracks.leader(c,m),m.fights);
            if(i<4)positions|=(index+1)<<(i*8);
            else seal|=index+1;
        }
        if(why.isEmpty()&&n>c.troops[0])why="民兵人数已变";
        if(why.isEmpty())why=funds(c,silver,xp);
        int pay=c.wagesWith(wages),load=role==3?n*TroopKit.HORSE_LOAD:0;
        int spirit=n==1&&wishes>0?Math.max(0,Math.min(3,100-c.morale)):0;
        int signature=Objects.hash(state,positions,seal,pay,load,spirit);
        int ticket=why.isEmpty()?((signature&0x001f_ffff)<<10)|seal:-1;
        return new Offer(role,n,silver,xp,pay,load,reset,wishes,spirit,positions,ticket,why);
    }

    public static void command(Campaign c,int slots,int ticket){
        if(ticket<0){c.message="请重新核对晋升名册";return;}
        int target=(ticket>>>8)&3;
        var pool=roll(c);
        var chosen=new ArrayList<Man>();
        var ids=new ArrayList<Integer>();
        for(int i=0;i<MAX;i++){
            int seat=(i==4?ticket:slots>>>(i*8))&255;
            if(seat==0)continue;
            if(seat>pool.size()||i!=ids.size()){c.message="名册已变，请重新点名";return;}
            Man m=pool.get(seat-1);chosen.add(m);ids.add(m.id);
        }
        Offer q=quote(c,target,ids,pool);
        if(!q.available()){c.message=q.blocked();return;}
        if(q.slots()!=slots||q.ticket()!=ticket){c.message="名册或费用有变，请重新确认";return;}
        apply(c,target,chosen,true);
    }

    /** Existing shortcuts still cap the order by available silver, experience
     * and seats, and retain the old single-person wish rule. */
    static void legacy(Campaign c,int role,int requested,int id){
        if(!arm(role)||requested<=0||id<0)return;
        String lock=camp(c);
        if(!lock.isEmpty()){c.message=lock;return;}
        int limit=Math.min(requested,affordable(c,role));
        if(limit<=0){
            c.message=c.troops[0]<=0?"没有待训民兵":c.xp<XP[role]?"部队经验不足":"银币不足";
            return;
        }
        var selected=new ArrayList<Man>();
        String last="没有可晋升的民兵";
        for(Man m:roll(c)){
            if(id>0&&id!=m.id)continue;
            last=individual(c,m,role);
            if(!last.isEmpty())continue;
            selected.add(m);if(selected.size()==limit||id>0)break;
        }
        if(selected.isEmpty()){c.message=last;return;}
        apply(c,role,selected,id>0);
    }
    private static void apply(Campaign c,int role,List<Man> selected,boolean personal){
        int count=selected.size(),price=count*c.trainingPrice(role),experience=count*XP[role];
        boolean wished=personal&&count==1&&TroopKit.wish(selected.get(0))==role;
        String names=c.roster.train(c,role,selected,personal);
        c.troops[0]-=count;c.troops[role]+=count;c.gold-=price;c.xp-=experience;c.trained+=count;
        int prior=c.morale;
        if(wished)c.morale=Math.min(100,c.morale+3);
        String result=wished?names+"如愿编入"+UNITS[role]+"，士气 +"+(c.morale-prior)+" 点":
            count+" 名民兵晋升为"+UNITS[role]+(names.isEmpty()?"":"，"+names);
        if(wished){
            // Keep the comrade's own notification short. The ledger records
            // the exact price on the same line, without a second event.
            c.note(result+"。支付 "+price+" 银，消耗 "+experience+" 点经验");
            c.message=result;
        }else c.note(result+"。消耗 "+experience+" 点经验，支付 "+price+" 银");
    }
}
