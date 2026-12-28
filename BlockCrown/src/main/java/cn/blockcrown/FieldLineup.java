package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Discipline;
import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.Lineup;
import cn.blockcrown.sim.Motion;
import net.minecraft.network.chat.Component;
import java.util.StringJoiner;

/** One deployment snapshot for an ordinary open-field engagement. No writes
 * to the campaign, no extra soldiers, no scans during an AI decision. */
final class FieldLineup {
    final Lineup.Formation formation;
    private int standing;
    private final Soldier[] officers=new Soldier[4];
    private final boolean detached;
    private boolean signalled;
    private final String notice;

    FieldLineup(Campaign c,FieldPlan plan,int total,int[] orders,cn.blockcrown.sim.Deployment.Order field){
        formation=c.lineup.deploy(c,plan.files(),total,plan.choke(),field);
        detached=field!=null&&field.rear();
        int common=-1;
        StringJoiner line=new StringJoiner("，");
        if(detached)line.add("民兵留后");
        if(formation.dismounted())line.add("狭道下马，骑兵坚守");
        for(int group=Lineup.FOOT;group<=Lineup.HORSE;group++){
            if(Lineup.count(c,group)==0)continue;
            int n=formation.order(group);
            standing|=1<<group;
            orders[group]=n;
            if(common==-1)common=n;else if(common!=n)common=-2;
            if(group!=Lineup.HORSE||!formation.dismounted())line.add(Lineup.division(group)+Lineup.name(n));
        }
        orders[0]=Math.max(0,common);
        notice=line.toString();
    }
    void install(Soldier man,Lineup.Post slot){
        if(man.rosterId!=slot.id())throw new IllegalStateException("Roster changed during deployment");
        if(!slot.captain())return;
        officers[Lineup.group(slot.role())]=man;
        String rank=Lineup.division(Lineup.group(slot.role()))+(slot.acting()?"代领":"队长");
        man.setCustomName(Component.literal("§6"+slot.name()+"    "+rank));
        man.setCustomNameVisible(true);
        man.motion(Motion.SIGNAL);
    }
    /** Only other members of the captain's own division can start sooner.
     * A downed captain cannot act by proxy; replacements muster next battle. */
    int initiative(Soldier s){
        if(!s.friendly()||s.rosterId<=0||s.role<0||s.role>3)return 0;
        Soldier lead=officers[Lineup.group(s.role)];
        return lead!=null&&lead!=s&&lead.isAlive()&&!lead.isRemoved()?Discipline.initiative(lead.experience):0;
    }
    boolean personal(int group){return (standing&(1<<group))!=0;}
    boolean rear(){return detached&&personal(Lineup.FOOT);}
    boolean guarding(Soldier s){return rear()&&s.role==0&&s.rosterId>0&&s.friendly()&&!s.auxiliary;}
    String notice(){return signalled?"":notice;}
    void replace(int group){
        // A new signal takes precedence even when it repeats the standing order.
        // The new one includes the allied formation if the player has authority.
        standing=group==0?0:standing&~(1<<group);
        signalled=true;
    }
}
