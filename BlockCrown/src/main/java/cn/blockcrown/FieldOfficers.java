package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.ColumnLines;
import cn.blockcrown.sim.FieldOrders;
import cn.blockcrown.sim.FieldCourage;
import cn.blockcrown.sim.FieldRecord;
import cn.blockcrown.sim.FieldSignals;
import cn.blockcrown.sim.Motion;
import net.minecraft.network.chat.Component;
import java.util.Collection;

/** Bind the commissioned people to real field slots once. A siege has
 * different positions and jobs but the same roster as an open field. */
final class FieldOfficers {
    final FieldOrders.Report report=new FieldOrders.Report();
    private final Soldier[] leaders=new Soldier[4];
    private final FieldOrders.Leader[] roll=new FieldOrders.Leader[4];
    private final FieldOrders.Tally[] counts=new FieldOrders.Tally[4];
    private final ColumnLines.Voice[] voices=new ColumnLines.Voice[4];
    private String notice="";
    private int until;

    FieldOfficers(Campaign c,Collection<Soldier> men,boolean positionsSet){
        for(int group=1;group<=3;group++){
            var officer=FieldOrders.leading(c,group);
            if(officer==null)continue;
            for(var s:men)if(s.friendly()&&!s.watchman&&!s.auxiliary&&s.rosterId==officer.id()&&
                    FieldSignals.group(s.role)==group){
                leaders[group]=s;roll[group]=officer;
                counts[group]=new FieldOrders.Tally(group,officer.id());
                voices[group]=new ColumnLines.Voice();
                if(!positionsSet){
                    s.setCustomName(Component.literal("§6"+officer.name()+"    "+officer.rank(group)));
                    s.setCustomNameVisible(true);
                }
                break;
            }
        }
    }

    boolean officer(Soldier s){
        return s.friendly()&&!s.auxiliary&&leaders[FieldSignals.group(s.role)]==s;
    }
    String unit(int group,String formation){
        var who=roll[group];
        return who==null?formation:who.unit(formation,!leaders[group].isAlive());
    }
    private static boolean ready(Soldier s,int now){return ready(s,now,false);}
    private static boolean ready(Soldier s,int now,boolean resuming){
        if(!s.isAlive()||s.isNoAi()||s.seated()||s.hurtTime>0||s.marked!=null||s.impactAt>=0||
                s.hand==null||s.hand.recover>now||s.hand.holdUntil>now||
                s.isUsingItem()&&!(resuming&&s.hand.cease&&s.getUseItem().is(net.minecraft.world.item.Items.SHIELD)))return false;
        int action=s.gesture();
        // Keep the hands attached to a ladder, windlass, ram or the current
        // weapon action. A signal can be acknowledged without a gesture.
        return action==Motion.CALM||action==Motion.SIGNAL||action==Motion.DRILL||
                s.gestureTime(s.tickCount)>=Motion.duration(action);
    }

    /** A local officer covers only his roster division, never the allied
     * wing. A wounded, busy or otherwise unfit leader cannot rally by proxy. */
    boolean covers(Soldier lead,Soldier man,int now){
        return !man.auxiliary&&!man.watchman&&man.rosterId>0&&man.friendly()&&lead!=man&&
            leaders[FieldSignals.group(man.role)]==lead&&lead.isAlive()&&!lead.isRemoved()&&
            lead.level()==man.level()&&lead.getHealth()*2>=lead.getMaxHealth()&&lead.hurtTime==0&&
            !lead.isNoAi()&&!lead.seated()&&lead.hand!=null&&lead.hand.recover<=now&&
            !lead.hand.cease&&lead.distanceToSqr(man)<=FieldCourage.COVER*FieldCourage.COVER&&
            man.hasLineOfSight(lead);
    }
    /** Only used for a free foot soldier with a real enemy and a tested
     * retreat corridor. No changes to orders, targets, health or rewards. */
    boolean steady(Battle battle,Soldier man,int now){
        int group=FieldSignals.group(man.role);
        var tally=counts[group];
        if(tally==null||!tally.available(now,man.rosterId,man.role)||!battle.maySteady(man))return false;
        var lead=leaders[group];
        if(!battle.maySteady(lead)||!ready(lead,now)||lead.hand.against!=null||
            lead.hand.opponent!=null||lead.hand.read!=null||lead.hand.step!=null||
            lead.hand.follow!=null||!covers(lead,man,now)||!tally.steady(now,man.rosterId,man.role))return false;
        lead.getLookControl().setLookAt(man,38,20);
        lead.motion(Motion.SIGNAL);
        notice=roll[group].rank(group)+"稳住 "+tally.steadied()+" 人";
        until=now+48;
        return true;
    }
    String notice(int now){return now<until?notice:"";}
    void opening(Soldier man,int now,int ready,int usual){
        var tally=counts[FieldSignals.group(man.role)];
        if(tally!=null)tally.opening(man.rosterId,man.role,now,ready,usual);
    }
    void record(FieldRecord record,int battle){
        for(int group=1;group<=3;group++){
            var leader=roll[group];
            if(leader==null)continue;
            var count=counts[group];
            record.attest(battle,new FieldRecord.Command(group,leader.id(),leader.acting(),
                count.relayed(),count.steadied(),count.advanced()));
        }
    }

    /** Sample before a halt or rally cancels an attack. It must not make a
     * busy officer retroactively free to shout. A shield raised while stopped
     * does not silence the order to resume. */
    int speakers(Battle battle,int order){
        int permitted=0;
        for(int group=1;group<=3;group++){
            Soldier s=leaders[group];
            if(s==null||!battle.receivesOrder(s)||!ready(s,battle.time(),order==FieldOrders.RESUME))continue;
            if(order==FieldOrders.STOP&&s.hand.cease||order==FieldOrders.RESUME&&!s.hand.cease)continue;
            if(s.hand.against!=null||s.hand.opponent!=null||s.hand.read!=null||s.hand.step!=null||s.hand.follow!=null||
               s.opponent!=null&&s.opponent.isAlive()&&s.distanceToSqr(s.opponent)<=16)continue;
            permitted|=1<<group;
        }
        return permitted;
    }

    /** One inexpensive check per actual order. Never interrupt a pending hit
     * or steal a named captain from a different formation. */
    void relay(Battle battle,Collection<Soldier> recipients){
        relay(battle,recipients,-1,0);
    }
    void relay(Battle battle,Collection<Soldier> recipients,int order,int permitted){
        Soldier first=null;
        int answered=0;
        for(Soldier s:recipients){
            if(!battle.receivesOrder(s)||!ready(s,battle.time()))continue;
            int group=FieldSignals.group(s.role);
            if(s==leaders[group]){
                Soldier neighbour=null;
                double near=FieldOrders.RELAY*FieldOrders.RELAY;
                var tally=counts[group];
                boolean heard=false;
                for(Soldier other:recipients)if(other!=s&&other.isAlive()&&!other.auxiliary&&!other.watchman&&
                        other.friendly()&&other.level()==s.level()&&FieldSignals.group(other.role)==group){
                    double d=s.distanceToSqr(other);
                    // The report deduplicates recipients across a battle. An
                    // experienced listener can still hear the next command.
                    if(d<=FieldOrders.RELAY*FieldOrders.RELAY&&other.rosterId>0&&other.rosterId!=s.rosterId&&
                       (!heard||tally.missing(other.rosterId,other.role))&&battle.receivesOrder(other)&&other.hasLineOfSight(s)){
                        heard=true;tally.heard(other.rosterId,other.role);
                    }
                    if(d<near){neighbour=other;near=d;}
                }
                if((permitted&1<<group)!=0){
                    // A mixed flank order actually gives the foot a wall
                    // and the archers loose ranks. Repeat each real order.
                    int effective=order==FieldOrders.RESUME?order:battle.standingOrder(s);
                    String words=voices[group].call(battle.time(),effective,s.comrade(),true,heard);
                    if(!words.isEmpty())battle.echoOrder(roll[group].name()+"    "+roll[group].rank(group),words);
                }
                if(neighbour!=null&&s.hasLineOfSight(neighbour))
                    s.getLookControl().setLookAt(neighbour,38,20);
                s.motion(Motion.SIGNAL);
                answered++;
            }else if(first==null&&!s.captain())first=s;
        }
        if(answered==0&&first!=null)first.motion(Motion.SIGNAL);
    }
}
