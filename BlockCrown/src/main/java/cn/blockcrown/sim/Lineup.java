package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import static cn.blockcrown.sim.Roster.Man;

/** A field captain is a place in the line, never another soldier on the payroll.
 * Only a persisted roster ID may hold the post. Replacements are resolved at
 * the next muster without rewriting the original commission. */
public final class Lineup {
    public static final int FOOT=1,BOW=2,HORSE=3,MIN_FIGHTS=3;
    public static final int CHARGE=0,FOLLOW=1,WALL=2,HOLD=3,LOOSE=4,WHEEL=5;
    private static final int SEQUENCE=0x03ff_ffff;
    private static final String[] GROUPS={"全军","步卒","射手","骑兵"};
    private static final String[] ORDERS={"突击","跟随","盾墙","坚守","散阵","包抄"};
    private static final String[] DETAIL={
        "上前接敌，主动追击。",
        "随你移动，保持队形。",
        "在前列并肩举盾，守住身后射手。",
        "守住开战的位置，接敌后反击。",
        "拉开间距，避免挤在一处。",
        "从两翼绕行，狭道下马改为坚守。"
    };
    // Index zero is unused so field groups and the saved group have the same ID.
    private final int[] leaders=new int[4],orders=new int[4];
    private int sequence;
    public static int group(int role){return role==0?FOOT:role;}
    private static boolean company(int g){return g>=FOOT&&g<=HORSE;}
    public static String division(int g){return company(g)?GROUPS[g]:GROUPS[0];}
    public static String name(int order){return order>=CHARGE&&order<=WHEEL?ORDERS[order]:"";}
    public static String detail(int order){return order>=CHARGE&&order<=WHEEL?DETAIL[order]:"";}
    public static boolean allows(int g,int order){
        return company(g)&&switch(order){
            case CHARGE,FOLLOW,HOLD -> true;
            case WALL -> g==FOOT;
            case LOOSE -> g!=HORSE;
            case WHEEL -> g==HORSE;
            default -> false;
        };
    }
    public static int count(Campaign c,int g){
        return company(g)?c.troops[g]+(g==FOOT?c.troops[0]:0):0;
    }
    public int leader(int g){return company(g)?leaders[g]:0;}
    public int order(int g){return company(g)?orders[g]:CHARGE;}
    public boolean active(){
        for(int g=FOOT;g<=HORSE;g++)if(leader(g)!=0||order(g)!=CHARGE)return true;
        return false;
    }
    public static boolean eligible(Man m,int g){
        return m!=null&&m.status==Roster.READY&&company(g)&&group(m.role)==g&&m.fights>=MIN_FIGHTS;
    }
    public static List<Man> candidates(Campaign c,int g){
        var men=c.roster.people(c);
        men.removeIf(m->!eligible(m,g));
        men.sort(Comparator.comparingInt((Man m)->m.fights).reversed()
            .thenComparing(Comparator.comparingInt((Man m)->m.kills).reversed()).thenComparingInt(m->m.id));
        return men;
    }
    /** No permanent appointment means the player leads the division in person. */
    public Man leading(Campaign c,int g){
        if(leader(g)==0)return null;
        Man m=c.roster.get(c,leader(g));
        if(eligible(m,g))return m;
        var reserve=candidates(c,g);
        return reserve.isEmpty()?null:reserve.get(0);
    }
    public static String absence(Man m,int g){
        if(m==null)return "离队";
        return switch(m.status){
            case Roster.WOUNDED -> "养伤";
            case Roster.POSTED -> "驻防";
            case Roster.HOME -> "返乡";
            case Roster.CAPTURED -> "被俘";
            case Roster.DEAD -> "阵亡";
            case Roster.READY -> group(m.role)==g?"战历不足":"已转兵种";
            default -> "离队";
        };
    }
    public String blocked(Campaign c,int g,int id,int order){
        if(!allows(g,order)||id<0)return "请重新选择队伍与军令";
        if(c.naval.sailing())return "航行途中请先靠港";
        if(c.encounter>=0||c.mission.active()||c.domain.siege>=0)return "交战或围城中，不能改开局军令";
        if(leader(g)==id&&order(g)==order)return "已按此部署";
        if(count(c,g)==0&&(id!=0||order!=CHARGE))return "本队暂无在队兵员";
        if(id!=0&&id!=leader(g)){
            var m=c.roster.get(c,id);
            if(!eligible(m,g))return "仅限本队在队且参战满 "+MIN_FIGHTS+" 场的人";
            for(int k=FOOT;k<=HORSE;k++)if(g!=k&&id==leader(k))
                return "先解除"+division(k)+"队长职务";
        }
        return "";
    }
    public int ticket(int g,int order){return allows(g,order)?sequence*32+g*8+order:-1;}
    public void command(Campaign c,int id,int packet){
        int g=(packet>>>3)&3,order=packet&7;
        if(packet<0||ticket(g,order)!=packet){c.message="部署已变，请重看军令";return;}
        String error=blocked(c,g,id,order);
        if(!error.isEmpty()){c.message=error;return;}
        leaders[g]=id;orders[g]=order;sequence=(sequence+1)&SEQUENCE;
        Man m=leading(c,g);
        c.note("野战开局，"+division(g)+name(order)+"，由"+
            (m==null?"你亲领":m.name+(m.id==id?"领队":"代领")));
    }
    public boolean valid(){
        if(leaders==null||leaders.length!=4||orders==null||orders.length!=4||sequence<0||sequence>SEQUENCE||
            leaders[0]!=0||orders[0]!=CHARGE)return false;
        for(int g=FOOT;g<=HORSE;g++){
            if(!allows(g,orders[g])||leaders[g]<0)return false;
            if(leaders[g]>0)for(int i=FOOT;i<g;i++)if(leaders[i]==leaders[g])return false;
        }
        return true;
    }

    /** One-based seat is consumed by the vanilla roster path. Keep the same
     * mount, face and battle credit when a leader changes places with a peer. */
    public record Post(int role,int seat,int id,String name,boolean captain,boolean acting){}
    public record Formation(List<Post> line,int foot,int bow,int horse,boolean dismounted){
        public int order(int g){return switch(g){case FOOT->foot;case BOW->bow;case HORSE->horse;default->CHARGE;};}
    }
    public Formation deploy(Campaign c,int front,int total,boolean choke){
        return deploy(c,front,total,choke,null);
    }
    public Formation deploy(Campaign c,int front,int total,boolean choke,Deployment.Order field){
        int files=Math.max(1,Math.min(front,total));
        var members=c.roster.people(c);
        var line=new ArrayList<Post>(c.count());
        boolean split=field!=null&&field.rear();
        for(int role:split?new int[]{1,3,2,0}:new int[]{1,0,3,2}){
            int seat=0;
            for(Man m:members)if(m.status==Roster.READY&&m.role==role)
                line.add(new Post(role,++seat,m.id,m.name,false,false));
            if(seat!=c.troops[role])throw new IllegalStateException("Inconsistent company seats");
        }
        for(int g=FOOT;g<=HORSE;g++){
            Man officer=leading(c,g);
            if(officer==null)continue;
            int first=-1,index=-1,best=Integer.MAX_VALUE;
            for(int i=0;i<line.size();i++){
                Post s=line.get(i);
                if(group(s.role)!=g)continue;
                if(split&&g==FOOT&&s.role!=officer.role)continue;
                if(officer.id==s.id)index=i;
                // Front and centre for the shield line. Bowmen stay with the
                // archers. The outermost front rider has a clear line to turn.
                int offset=Math.abs(2*(i%files)-(files-1));
                int score=i/files*files+(g==HORSE?files-1-offset:offset);
                if(score<best){best=score;first=i;}
            }
            if(first>=0&&index>=0){
                var chosen=line.get(index);line.set(index,line.get(first));
                line.set(first,new Post(chosen.role,chosen.seat,chosen.id,chosen.name,true,officer.id!=leader(g)));
            }
        }
        int foot=field==null?order(FOOT):field.foot();
        int bow=field==null?order(BOW):field.bow();
        int horse=field==null?order(HORSE):field.horse();
        boolean narrow=choke&&count(c,HORSE)>0&&horse==WHEEL;
        return new Formation(List.copyOf(line),foot,bow,narrow?HOLD:horse,narrow);
    }
}
