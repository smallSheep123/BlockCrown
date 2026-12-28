package cn.blockcrown;

import cn.blockcrown.sim.FieldOrders;
import cn.blockcrown.sim.FieldSignals;
import cn.blockcrown.sim.Interception;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** The rank is not rewritten. Each detachment borrows a few actual fighters
 * until contact, recall or a bounded timeout. Ordinary movement, swings and
 * damage are the only way to close with or hurt the designated enemy. */
final class FieldIntercept {
    private final Battle battle;
    private final ServerPlayer hero;
    private final Siege wall;
    private final List<Soldier> men;
    private final boolean narrow;
    private final Column[] active=new Column[4];
    private record Detail(Soldier soldier,Vec3 post,Vec3 origin,double reach,Interception.Watch watch){}
    int dispatched,contacts,recalled,finished;

    FieldIntercept(Battle b,ServerPlayer p,Siege w,List<Soldier> ranks,boolean choke){
        battle=b;hero=p;wall=w;men=ranks;narrow=choke;
    }
    private final class Column {
        final int group,until;
        final Soldier foe;
        final ArrayList<Detail> team=new ArrayList<>(3);
        final FieldMarks marker=new FieldMarks(hero.serverLevel());
        boolean close;
        Column(int group,Soldier target,int duration){
            this.group=group;foe=target;until=battle.time()+duration;
        }
        boolean has(Soldier s){
            for(int i=0;i<team.size();i++)if(team.get(i).soldier==s)return true;
            return false;
        }
        void mark(){
            if(!foe.isAlive()||foe.level()!=hero.level()||!hero.hasLineOfSight(foe)){
                marker.clear();return;
            }
            double offset=group==FieldSignals.INFANTRY?1.48:2.06;
            marker.guide(foe.position().add(0,foe.getBbHeight()+offset,0),name(group)+"截击",battle.time());
        }
    }
    private static String name(int group){return group==FieldSignals.INFANTRY?"步兵":"骑兵";}
    private void note(String text){hero.displayClientMessage(Component.literal(text),true);}
    private boolean friendly(Soldier s){
        return s.isAlive()&&s.level()==hero.level()&&!s.isNoAi()&&battle.commands(s);
    }
    private boolean onDuty(Soldier s){
        return wall!=null&&(wall.artillery.operator(s)||wall.artillery.throwing(s)||wall.gallery.working(s)||
            wall.axes.working(s)||wall.detail.reserved(s)||wall.detail.breakingRam(s)||wall.ladders.detailed(s)||
            wall.fires.working(s)||wall.redoubt.guide(s)||wall.tactics.seat(s)>=0||
            wall.artillery.missiles.oil.escaping(s));
    }
    private boolean sameLine(Soldier s,Soldier foe){
        return Interception.terrain(wall!=null,wall==null||wall.opened,wall==null?0:wall.z,
            s.parapet,foe.parapet,s.getZ(),foe.getZ(),s.getY()-foe.getY());
    }
    private Detail detail(Soldier s,int order){
        boolean held=!Interception.advancing(order);
        var origin=s.position();
        var anchor=held?battle.stationOf(s,order):null;
        return new Detail(s,held&&anchor==null?origin:anchor,origin,
            Interception.range(s.isPassenger(),held,wall!=null,narrow),new Interception.Watch());
    }
    private static boolean close(Detail d,Soldier foe){
        return Interception.reachable(d.soldier.distanceToSqr(foe),
            d.post==null?0:d.post.distanceToSqr(foe.position()),d.reach,d.post!=null);
    }
    /** Only a deliberate new mark does the sort and up to eight acquisition
     * rays. A failed command leaves any existing assignment untouched. */
    boolean call(int group,Soldier foe){
        if(!Interception.detail(group)||foe.friendly()||!foe.isAlive()||foe.level()!=hero.level())return false;
        Column prior=active[group];
        if(prior!=null&&prior.foe==foe){
            cancel(group);recalled++;note(name(group)+"截击已撤回");return false;
        }
        int ranks=0,stopped=0,able=0;
        boolean held=false;
        var nearby=new ArrayList<Detail>();
        for(var s:men){
            if(!friendly(s)||!FieldSignals.selected(group,s.role)||!battle.receivesOrder(s))continue;
            ranks++;
            int order=battle.standingOrder(s);
            if(order==FieldOrders.STOP){stopped++;continue;}
            if(!Interception.available(group,s.role,order,true,onDuty(s))||
                    s.seated()||battle.mustering(s)||s.hand==null)continue;
            able++;
            if(s.marked!=null||s.hand.read!=null||s.hand.step!=null||s.hand.ward!=null||
                    s.impactAt>=0||s.hurtTime>0||s.hand.holdUntil>battle.time()||
                    s.hand.recover>battle.time()||s.isUsingItem()&&!s.isBlocking()||!sameLine(s,foe))continue;
            var d=detail(s,order);
            if(close(d,foe)){
                held|=d.post!=null;
                nearby.add(d);
            }
        }
        int cap=Interception.count(group,able,held,narrow);
        if(cap==0||nearby.isEmpty()){
            note(ranks==0?"本队无人可调":stopped==ranks?"停手中，先复令":
                cap==0?"无人可离岗":"目标过远、隔墙或正交手");
            return false;
        }
        nearby.sort(Comparator.comparingDouble(d->d.soldier.distanceToSqr(foe)));
        int duration=Interception.duration(nearby.get(0).soldier.isPassenger(),held,wall!=null);
        var column=new Column(group,foe,duration);
        var recipients=new ArrayList<Soldier>(cap);
        for(int i=0;i<Math.min(8,nearby.size())&&recipients.size()<cap;i++){
            var d=nearby.get(i);
            if(!d.soldier.hasLineOfSight(foe))continue;
            column.team.add(d);recipients.add(d.soldier);
        }
        if(column.team.isEmpty()){note("队员看不到目标");return false;}
        cancel(group);
        for(var s:recipients){battle.disengage(s);battle.rally(s);}
        active[group]=column;
        dispatched++;
        battle.relay(recipients);
        column.mark();
        note("§6"+name(group)+"派 "+recipients.size()+" 人截击，再指同一目标撤令");
        return true;
    }
    private Column column(Soldier s){
        if(!s.friendly()||s.role==FieldSignals.ARCHERS)return null;
        int g=FieldSignals.group(s.role);
        return g>0&&g<active.length?active[g]:null;
    }
    boolean assigned(Soldier s){
        var a=column(s);
        return a!=null&&a.has(s);
    }
    LivingEntity focus(Soldier s,LivingEntity ordinary){
        var a=column(s);
        if(a==null||!a.has(s))return ordinary;
        // Never let a lost mark confer a temporary general charge. Local
        // self defence remains possible during the visibility grace period.
        if(!a.foe.isAlive()||!sameLine(s,a.foe)||!s.hasLineOfSight(a.foe))
            return ordinary!=null&&ordinary!=a.foe&&s.distanceToSqr(ordinary)<(s.isPassenger()?16:7.84)&&
                s.hasLineOfSight(ordinary)?ordinary:null;
        if(ordinary!=null&&ordinary!=a.foe&&Interception.divert(s.distanceToSqr(ordinary),
                s.distanceToSqr(a.foe),s.isPassenger())&&s.hasLineOfSight(ordinary))return ordinary;
        return a.foe;
    }
    private void clear(Column a){
        active[a.group]=null;
        a.marker.clear();
        for(var d:a.team)battle.relieve(d.soldier,a.foe);
        a.team.clear();
    }
    void cancel(int group){
        for(int g=1;g<active.length;g++)
            if(active[g]!=null&&(group==0||g==group))clear(active[g]);
    }
    int size(int group){
        return !Interception.detail(group)||active[group]==null?0:active[group].team.size();
    }
    String summary(int group){
        if(group==0){
            int n=size(1)+size(3);
            return n==0?null:"截击 "+n+" 人";
        }
        if(size(group)==0)return null;
        var a=active[group];
        return (a.close?"接战 ":"截击 ")+a.team.size()+" 人，剩 "+Math.max(1,(a.until-battle.time()+19)/20)+" 秒";
    }
    void tick(){
        int now=battle.time();
        if(now%Interception.PERIOD!=0)return;
        for(int i=1;i<active.length;i++)if(active[i]!=null)maintain(active[i],now);
    }
    private void maintain(Column a,int now){
        var foe=a.foe;
        String reason=null;
        if(!foe.isAlive()||foe.level()!=hero.level())reason="目标已离场";
        else if(now>=a.until)reason="到时复令";
        else{
            for(int i=a.team.size()-1;i>=0;i--){
                var d=a.team.get(i);
                var s=d.soldier;
                double gap=s.distanceToSqr(foe);
                if(!friendly(s)||battle.standingOrder(s)==FieldOrders.STOP||onDuty(s)||!sameLine(s,foe)||
                    !close(d,foe)||d.origin.distanceToSqr(s.position())>(d.reach+5)*(d.reach+5)||
                    !d.watch.active(now,s.getX(),s.getZ(),gap,s.hasLineOfSight(foe),
                        now<=battle.readyAt(s)||s.marked!=null)){
                    a.team.remove(i);battle.relieve(s,foe);
                }else if(!a.close&&s.opponent==foe&&gap<(s.isPassenger()?18:9)&&s.hasLineOfSight(foe)){
                    a.close=true;contacts++;
                }
            }
            if(a.team.isEmpty())reason="脱离接战范围";
        }
        if(reason!=null){
            clear(a);finished++;note(name(a.group)+"截击结束，"+reason);
        }else if(now%10==0)a.mark();
    }
}
