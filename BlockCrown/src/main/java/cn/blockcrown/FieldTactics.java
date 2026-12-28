package cn.blockcrown;

import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.Muster;
import cn.blockcrown.sim.SkirmishLine;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Short-lived decisions for one ordinary field. Occupancy, threat
 * observations and escape steps never bleed into another engagement. */
final class FieldTactics {
    private final Battle battle;
    private final FieldGround ground;
    private final ServerPlayer hero;
    private final FieldPlan plan;
    private final FieldPlan.Opening opening;
    private final File[] files;
    private final IdentityHashMap<Soldier,File> roster=new IdentityHashMap<>();
    private final Wing[] forces={new Wing(),new Wing(),new Wing()};
    final SkirmishLine.Posts posts;
    private boolean manual;
    private int now,extra;
    int checks,peak,unseen,turned,arrows,riders,unhooked,escorts,opposing,detours,scans;
    private static int wing(Soldier s){return !s.friendly()?0:s.auxiliary?2:1;}

    FieldTactics(Battle b,FieldGround floor,ServerPlayer player,List<Soldier> men,FieldPlan frame,FieldPlan.Opening start){
        battle=b;ground=floor;hero=player;plan=frame;opening=start;
        posts=new SkirmishLine.Posts((x,z)->{
            Vec3 p=ground.exact(x,z,true);
            return p==null||hero.distanceToSqr(p)<1.12?Muster.CLOSED:(int)p.y;
        });
        files=new File[men.size()];
        for(int i=0;i<files.length;i++){
            Soldier s=men.get(i);
            files[i]=new File(s);roster.put(s,files[i]);
        }
    }
    private final class File {
        final Soldier s;
        final SkirmishLine.Posts.Seat seat=posts.new Seat();
        final SkirmishLine.Stuck blocked=new SkirmishLine.Stuck();
        Soldier ward;
        LivingEntity threat,last,behind;
        double risk;
        boolean visible;
        int survey,leave;
        Vec3 bypass;
        File(Soldier soldier){s=soldier;}
        void release(){
            ward=null;threat=null;bypass=null;last=null;behind=null;visible=false;
            seat.drop();blocked.clear();
        }
        boolean archer(){
            return available()&&s.archery!=null&&!s.archery.sidearm()&&s.getMainHandItem().is(Items.BOW);
        }
        boolean available(){
            return s.isAlive()&&!s.isNoAi()&&s.level()==ground.level;
        }
        boolean shield(){
            return available()&&s.role<2&&!s.captain()&&!battle.intercepting(s)&&!battle.regrouping(s)&&
                    s.getOffhandItem().is(Items.SHIELD)&&
                    SkirmishLine.eligible(battle.fieldOrder(s),manual&&battle.commands(s),s.marked!=null,s.isPassenger());
        }
        void alarm(LivingEntity man,boolean named){
            if(!man.isAlive()||man.level()!=ground.level||man instanceof Soldier a&&
                    (a.friendly()==s.friendly()||a.isNoAi()||a.archery!=null&&!a.archery.sidearm()))return;
            double d=man.distanceToSqr(s);
            if(d>169)return;
            double dx=s.getX()-man.getX(),dz=s.getZ()-man.getZ();
            double closing=((man.getX()-man.xo)*dx+(man.getZ()-man.zo)*dz)/Math.sqrt(Math.max(.01,d));
            if(!SkirmishLine.urgent(d,man.isPassenger(),named,closing))return;
            double weight=d*(man.isPassenger()?.42:1)*(named?.63:1);
            if(weight<risk){risk=weight;threat=man;}
        }
    }
    /** Watch only the archer's opponent, hostiles already committed to an
     * archer, and the player. Two guards maximum per autonomous contingent.
     * No additional all-pairs pass. */
    private final class Wing {
        int feet,bows;
        File first,second;
        void reset(){feet=bows=0;first=second=null;}
        void nominate(File f){
            bows++;
            if(first==null||f.risk<first.risk){second=first;first=f;}
            else if(second==null||f.risk<second.risk)second=f;
        }
        void fill(){
            int n=SkirmishLine.escorts(feet,bows);
            if(n>0)match(first);
            if(n>1)match(second);
        }
        void match(File archer){
            if(archer==null)return;
            Soldier bow=archer.s;
            boolean line=archer.threat==null;
            if(line&&(bow.friendly()||opening!=FieldPlan.Opening.SCREEN||!opening.waits(now,100,false)))return;
            double radius=line?9:12,best=radius*radius;
            File choice=null;
            for(var f:files){
                if(f.ward!=null||wing(f.s)!=wing(bow)||!f.shield())continue;
                double gap=f.s.distanceToSqr(bow);
                if(gap>=best||gap<.01||Math.abs(f.s.getY()-bow.getY())>3.5)continue;
                best=gap;choice=f;
            }
            if(choice==null||!sight(choice.s,line?bow:archer.threat))return;
            choice.ward=bow;choice.threat=archer.threat;
        }
    }
    private boolean sight(Soldier s,LivingEntity foe){
        if(extra>=SkirmishLine.SIGHT)return false;
        checks++;peak=Math.max(peak,++extra);
        return s.hasLineOfSight(foe);
    }
    void tick(int time){
        now=time;extra=0;posts.tick(now);
        if(now<38||now%SkirmishLine.PERIOD!=2)return;
        if(plan.choke()){
            for(var f:files)if(!f.available())f.release();
            return;
        }
        scans++;
        for(var group:forces)group.reset();
        for(var f:files){
            if(!f.available()){f.release();continue;}
            if(f.ward!=null){f.ward=null;f.seat.drop();}
            f.risk=Double.POSITIVE_INFINITY;f.threat=null;
            if(f.shield())forces[wing(f.s)].feet++;
            if(!f.archer())continue;
            if(!f.s.friendly())f.alarm(hero,false);
            if(f.s.opponent!=null)f.alarm(f.s.opponent,false);
        }
        for(var f:files)if(f.s.opponent instanceof Soldier archer&&archer.archery!=null){
            var file=roster.get(archer);
            if(file!=null&&file.archer())file.alarm(f.s,true);
        }
        for(var f:files)if(f.archer())forces[wing(f.s)].nominate(f);
        for(var team:forces)team.fill();
    }

    /** Reuse the three lowest scores from Battle's one reservation pass.
     * A claimed shot, a swinging soldier, or a close lance keeps its target.
     * Failed lookarounds are staggered so trees never add an all-pairs raycast. */
    LivingEntity choose(Soldier s,LivingEntity first,LivingEntity next,LivingEntity third,boolean signalled){
        var f=roster.get(s);
        if(f==null)return first;
        f.last=first;
        double d=first==null?Double.MAX_VALUE:s.distanceToSqr(first);
        f.visible=d<38*38&&s.hasLineOfSight(first);
        if(first==null||signalled||s.marked!=null)return first;
        if(f.ward!=null&&f.threat!=null&&f.threat!=first&&f.threat.isAlive()&&
                (!f.visible||d>7.29)&&f.shield()&&s.distanceToSqr(f.threat)<14*14&&sight(s,f.threat)){
            f.visible=true;return f.last=f.threat;
        }
        if(f.visible||d>=38*38||next==null||now<f.survey||
                s.isPassenger()&&s.lance!=null&&s.lance.gauge()>67)return first;
        unseen++;
        for(int i=0;i<2;i++){
            var alt=i==0?next:third;
            if(alt==null||!alt.isAlive()||alt==f.threat&&f.ward!=null)continue;
            double distance=s.distanceToSqr(alt);
            if(!SkirmishLine.consider(d,distance,s.archery!=null,s.isPassenger())||
               s.archery!=null&&s.archery.score(alt,0,distance,now)>0)continue;
            if(!sight(s,alt))continue;
            if(alt!=s.opponent){
                turned++;
                if(s.archery!=null)arrows++;
                if(s.isPassenger())riders++;
                s.repath=0;
            }
            f.visible=true;
            return f.last=alt;
        }
        f.survey=now+8+(s.getId()&3);
        return first;
    }
    boolean seen(Soldier s,LivingEntity selected){
        var f=roster.get(s);
        return f!=null&&f.last==selected?f.visible:s.hasLineOfSight(selected);
    }
    private Vec3 slot(File file,double x,double y,double z,int span){
        var p=file.seat.take((int)Math.floor(x),(int)Math.floor(y),(int)Math.floor(z),
                file.s.lane<0?-1:1,span);
        return p==null?null:new Vec3(p.x()+.5,p.y(),p.z()+.5);
    }
    /** J posts are already swept in FieldPennant. The moving files and
     * ordinary hold orders need the same checks on terrain with trees. */
    Vec3 position(Soldier s,Vec3 pivot,double x,double z){
        var f=roster.get(s);
        if(f==null)return s.position();
        var safe=slot(f,x,pivot.y,z,Math.min(7,3+(int)Math.hypot(x-pivot.x,z-pivot.z)/4));
        return safe==null?s.position():safe;
    }
    SkirmishLine.Post post(Soldier s){return roster.get(s).seat.current();}
    Soldier guarding(Soldier s){return roster.get(s).ward;}
    private Vec3 screen(File f,boolean forming){
        Soldier s=f.s,protect=f.ward;
        if(protect==null||!protect.isAlive()||protect.isNoAi()||!f.shield()||s.distanceToSqr(protect)>15*15)return null;
        LivingEntity man=f.threat;
        double tx,tz;
        if(man!=null){
            if(!man.isAlive()||man!=f.last||!f.visible||man.distanceToSqr(protect)>15*15)return null;
            tx=man.getX();tz=man.getZ();
        }else{
            if(!forming)return null;
            tx=protect.getX()-plan.dx()*6;tz=protect.getZ()-plan.dz()*6;
        }
        var line=SkirmishLine.screen(protect.getX(),protect.getZ(),tx,tz,s.getX(),s.getZ(),
                man!=null&&man.isPassenger());
        if(line==null)return null;
        Vec3 foot=slot(f,line.x(),protect.getY(),line.z(),2);
        if(foot==null)return null;
        // Do not fill the archer's own firing lane when his nearer
        // shoulder is obstructed. Leave that soldier to normal pursuit.
        double dx=tx-protect.getX(),dz=tz-protect.getZ();
        double cross=(foot.x-protect.getX())*dz-(foot.z-protect.getZ())*dx;
        if(cross*cross<.42*(dx*dx+dz*dz))return null;
        if(s.friendly())escorts++;else opposing++;
        return foot;
    }
    private Vec3 sidestep(File f,LivingEntity foe){
        var s=f.s;
        double dx=foe.getX()-s.getX(),dz=foe.getZ()-s.getZ();
        double length=Math.hypot(dx,dz);
        if(length<1||length>24)return null;
        dx/=length;dz/=length;
        double side=(s.getId()&1)==0?2.75:-2.75;
        for(int attempt=0;attempt<2;attempt++,side=-side){
            double vx=side*dz+dx*.85,vz=-side*dx+dz*.85;
            int y=s.getBlockY(),x=0,z=0;
            for(int i=1;i<=4;i++){
                x=(int)Math.floor(s.getX()+vx*i/4);z=(int)Math.floor(s.getZ()+vz*i/4);
                int h=posts.floor(x,z);
                if(h==Muster.CLOSED||Math.abs(h-y)>1||Math.abs(h-s.getY())>2){y=Muster.CLOSED;break;}
                y=h;
            }
            if(y==Muster.CLOSED)continue;
            detours++;f.leave=now+22;s.repath=0;
            return new Vec3(x+.5,y,z+.5);
        }
        return null;
    }
    /** Called instead of blind pursuit only for free infantry. Neither a
     * successful detour nor an intercept changes the active movement speed. */
    Vec3 course(Soldier s,LivingEntity enemy,boolean visible,boolean forming){
        var f=roster.get(s);
        if(f==null)return null;
        Vec3 covering=screen(f,forming);
        if(covering!=null)return covering;
        if(plan.choke()||forming||visible||enemy==null||s.role>1){
            f.behind=null;f.bypass=null;f.blocked.clear();return null;
        }
        if(enemy!=f.behind){f.behind=enemy;f.bypass=null;f.blocked.clear();}
        if(f.bypass!=null){
            if(now<f.leave&&s.distanceToSqr(f.bypass)>1.29)return f.bypass;
            f.bypass=null;s.repath=0;
        }
        if(f.blocked.turn(now,s.getX(),s.getZ()))f.bypass=sidestep(f,enemy);
        return f.bypass;
    }
    void cancel(Soldier s){
        var f=roster.get(s);
        if(f==null)return;
        if(f.ward!=null)unhooked++;
        f.release();
    }
    void order(int selected){
        if(selected==0||selected==1)manual=true;
    }
    void clear(){
        for(var f:files)f.release();
        posts.clear();roster.clear();
    }
}
