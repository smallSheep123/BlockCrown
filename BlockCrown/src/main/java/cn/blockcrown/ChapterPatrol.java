package cn.blockcrown;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/** Server-only stealth. A patrol reacts to sound even when the wall blocks
 * sight, but cannot acquire suspicion through the wall. Quantised eye markers
 * change by threshold. No target coordinates or confidence come from the client. */
final class ChapterPatrol {
    private static final class Watch {
        final Soldier guard;
        final Vec3[] path;
        int next,seen,hold,search,color=-1;
        Vec3 interest;
        Watch(Soldier actor,Vec3[] route){
            guard=actor;path=route;
            next=route.length>1&&actor.distanceToSqr(route[0])<2?1:0;
        }
        void eye(int state){
            if(state==color)return;
            color=state;
            guard.setCustomNameVisible(state>=0);
            guard.setCustomName(Component.literal((state==2?"§c":state==1?"§e":"§f")+"〈●〉"));
        }
    }
    private final ChapterScene op;
    private final ServerPlayer hero;
    private final Map<Soldier,Watch> routes=new IdentityHashMap<>();
    private final List<Watch> watches=new ArrayList<>(4);
    private boolean shelter,dark,light,shift,alerted,wary;
    private double speed=.85;
    private Vec3 prev;
    ChapterPatrol(ChapterScene scene){op=scene;hero=op.hero;prev=hero.position();}
    void add(Soldier s,Vec3... route){
        Watch w=new Watch(s,route.length==0?new Vec3[]{s.position()}:route.clone());
        w.eye(0);routes.put(s,w);watches.add(w);
    }
    void speed(double s){speed=Math.min(1.65,Math.max(.25,s));}
    void dark(boolean value){dark=value;}
    void light(boolean value){light=value;}
    void shelter(boolean value){shelter=value;}
    void shift(boolean value){shift=value;}
    boolean suspicious(){return wary;}
    double nearest(){
        double d=Double.MAX_VALUE;
        for(Watch w:watches)if(w.guard.isAlive())d=Math.min(d,w.guard.distanceToSqr(hero));
        return Math.sqrt(d);
    }
    boolean play(){
        Vec3 now=hero.position();
        boolean sneaking=hero.isShiftKeyDown();
        double motion=now.subtract(prev).horizontalDistanceSqr();prev=now;
        wary=false;
        double noise=!sneaking&&motion>.0007?(hero.isSprinting()?64:16):0;
        boolean alarm=alerted;
        for(var w:watches){
            Soldier s=w.guard;
            if(!s.isAlive())continue;
            if(op.alarm||alerted){w.eye(2);continue;}
            if(shift){w.eye(-1);w.seen=0;continue;}
            Vec3 offset=now.subtract(s.position());
            double sq=offset.lengthSqr();
            boolean sight=!shelter&&sq<=144&&(sq<1||s.getLookAngle().dot(offset.normalize())>.50)
                &&s.hasLineOfSight(hero);
            // Store eighths of one point. 15/s while crouching, 40/s
            // upright, 10/s recovery. All four illumination cases are exact.
            if(sight){
                int inc=(sneaking?6:16)*(light?2:1)/(dark?2:1);
                w.seen=Math.min(800,w.seen+inc);
            }else w.seen=Math.max(0,w.seen-4);
            if(w.seen>=400&&sight||!shelter&&sq<=noise&&noise>0){
                w.interest=now;w.search=op.now+64;
                if(w.seen>=400)wary=true;
            }
            if(w.seen>=400)wary=true;
            w.eye(w.seen>=800?2:w.seen>=400?1:0);
            if(w.seen>=800)alarm=true;
        }
        if(alarm&&!alerted)hero.playSound(SoundEvents.BELL_BLOCK,.75f,.87f);
        alerted=alarm;
        return alarm;
    }
    boolean walk(Soldier s){
        Watch w=routes.get(s);
        if(w==null||op.alarm||alerted)return false;
        op.battle.disengage(s);
        if(shift){s.getNavigation().stop();return true;}
        boolean check=w.interest!=null&&w.search>=op.now;
        Vec3 to=check?w.interest:w.path[w.next];
        if(s.distanceToSqr(to)<1.8){
            s.getNavigation().stop();
            if(!check&&++w.hold>=14){w.next=(w.next+1)%w.path.length;w.hold=0;}
        }else if((op.now+s.file)%4==0){
            w.hold=0;
            op.battle.move(s,to,check?1.02:speed);
        }
        if(check||s.distanceToSqr(to)>1.8)s.getLookControl().setLookAt(to.x,to.y+1.37,to.z,32,20);
        return true;
    }
    void clear(){routes.clear();watches.clear();}
}
