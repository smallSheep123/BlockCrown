package cn.blockcrown;

import cn.blockcrown.sim.FieldSignals;
import cn.blockcrown.sim.GateDrill;
import cn.blockcrown.sim.GateDrill.Post;
import cn.blockcrown.sim.Motion;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Tactical decisions for a single gate. The shutter, barricade, ladder
 * and artillery controllers own their jobs. This layer only redirects the
 * spare foot soldiers' usual five-tick movement and the next bow target.
 * There are no spawned troops, combat bonuses, warps or extra path searches. */
final class SiegeTactics {
    private final Siege wall;
    private final Rank guard=new Rank(false,GateDrill.STAND), wave=new Rank(true,GateDrill.WAVE);
    private final IdentityHashMap<Soldier,Duty> assigned=new IdentityHashMap<>();
    private final IdentityHashMap<Soldier,Integer> delayed=new IdentityHashMap<>();
    private final Vec3[][] street=new Vec3[9][18];
    private final int[] pursuing=new int[4];
    private final Threats besiegers=new Threats(),townsmen=new Threats();
    private int next,depth=8,wing=2,pressure,weak,dangerUntil;
    private boolean opened,obstacle,assembled;
    int reliefs,redirects,checks,stalled,observations;
    SiegeTactics(Siege wall){this.wall=wall;}

    /** Work with a small, surveyed set of positions behind the threshold.
     * The two side lanes are the same ones the barrier already validated. */
    private Vec3 floor(Post p){
        int i=p.across()+4,j=p.depth();
        if(i<0||i>=street.length||j<0||j>=street[i].length)return null;
        if(street[i][j]!=null)return street[i][j];
        Vec3 foot=wall.ground.exact(wall.x+p.across(),wall.z+j,true);
        if(foot==null||Math.abs(foot.y-wall.y)>5)return null;
        return street[i][j]=foot;
    }
    private boolean ordered(Soldier s){
        return wall.battle.commands(s)&&pursuing[FieldSignals.group(s.role)]>wall.age;
    }
    void order(int selected,int command){
        // A player's explicit charge stays a charge. After an initial
        // pursuit, re-evaluate the ground instead of chasing indefinitely.
        for(int i=1;i<4;i++)if(selected==0||selected==i)
            pursuing[i]=command==0||command==5?wall.age+110:0;
        for(var r:guard.files)r.release(selected);
        for(var r:wave.files)r.release(selected);
        next=wall.age;
    }
    private boolean eligible(Soldier s){
        if(s.role==2||s.parapet||!wall.free(s)||ordered(s)||s.level()!=wall.level||
                s.getZ()-wall.z>32||Math.abs(s.getX()-wall.x)>28||Math.abs(s.getY()-wall.y)>8)return false;
        if(!wall.opened&&(wall.attacking(s)||!s.inside||wall.detail.reserved(s)||wall.detail.repelling(s)))return false;
        return !wall.ladders.carrier(s)&&!wall.artillery.crewing(s)&&!wall.redoubt.guide(s)&&
                !wall.fires.working(s)&&delayed.getOrDefault(s,0)<=wall.age;
    }
    private final class Duty {
        final boolean advance;
        final int seat;
        Soldier man;
        Vec3 goal;
        double best;
        int progress,last;
        boolean used;
        Duty(boolean attack,int seat){advance=attack;this.seat=seat;}
        void bind(Soldier next){
            if(man==next)return;
            if(man!=null){assigned.remove(man);man.repath=0;}
            man=next;goal=null;
            if(next!=null){
                if(used)reliefs++;
                assigned.put(next,this);next.repath=0;used=true;
            }
        }
        void release(int selected){
            if(man!=null&&wall.battle.commands(man)&&FieldSignals.selected(selected,man.role))bind(null);
        }
        Post post(double z){
            return advance?GateDrill.advance(seat,depth,wing,obstacle,z,weak):
                    GateDrill.stand(seat,depth,wing,obstacle,wall.age<dangerUntil,pressure);
        }
        Vec3 step(Vec3 at){
            double d=man.distanceToSqr(at);
            if(at!=goal||wall.age-last>18||d<2||best-d>.45){
                if(at!=goal)man.repath=0;
                goal=at;best=d;progress=wall.age;
            }
            last=wall.age;
            // A surviving old building, a log jam or a broken stair must
            // not pin the file. Let the original navigation take over.
            if(wall.age-progress>73){
                delayed.put(man,wall.age+110);
                stalled++;bind(null);return null;
            }
            return at;
        }
    }
    /** Keep a soldier on his own side between decisions. A vacancy is
     * filled by an existing, nearby fighter; never reassign the whole line. */
    private final class Rank {
        final List<Soldier> candidates=new ArrayList<>();
        final Duty[] files;
        Rank(boolean attack,int size){
            files=new Duty[size];
            for(int i=0;i<size;i++)files[i]=new Duty(attack,i);
        }
        void recruit(int size){
            for(var d:files)if(d.man!=null&&(d.seat>=size||!candidates.contains(d.man)))d.bind(null);
            for(int i=0;i<size;i++){
                // For a full watch, give the two shields first pick.
                int n=this==guard&&size>=3&&i<3?(i+1)%3:i;
                var d=files[n];
                if(d.man!=null)continue;
                var post=floor(d.post(0));
                if(post==null)continue;
                Soldier choice=null;
                double best=Double.POSITIVE_INFINITY;
                for(var s:candidates)if(!assigned.containsKey(s)){
                    double score=GateDrill.cost(d.advance,d.seat,s.distanceToSqr(post),
                            s.getOffhandItem().is(Items.SHIELD),s.captain());
                    if(score<best){best=score;choice=s;}
                }
                d.bind(choice);
            }
            candidates.clear();
        }
        void clear(){
            candidates.clear();
            for(var d:files)d.bind(null);
        }
    }

    private static final class Threats {
        Soldier first,second;
        int high,low;
        void reset(){first=second=null;high=low=0;}
        void add(Soldier s,int value){
            if(value>high){second=first;low=high;first=s;high=value;}
            else if(value>low){second=s;low=value;}
        }
    }
    private int threat(Soldier s){
        int motion=s.gesture();
        if(s.gestureTime(s.tickCount)>=Motion.duration(motion))motion=Motion.CALM;
        boolean labour=wall.axes.working(s)||wall.redoubt.guide(s)||motion==Motion.CHOP&&
                (wall.detail.breakingRam(s)||wall.ladders.cutting(s));
        return GateDrill.threat(motion,!wall.opened&&s.parapet&&wall.attacking(s),
                labour,motion==Motion.WINDLASS&&wall.ladders.latch.operating(s)||
                       motion==Motion.CRAFT&&wall.ladders.atWinch(s));
    }
    private void observe(List<Soldier> company){
        besiegers.reset();townsmen.reset();observations++;
        for(var s:company)if(s.isAlive()){
            int rank=threat(s);
            if(rank>0)(wall.attacking(s)?besiegers:townsmen).add(s,rank);
        }
    }
    void tick(List<Soldier> men){
        if(wall.age%6==1)observe(men);
        boolean breach=wall.opened!=opened,rail=wall.redoubt.bar.up();
        boolean now=wall.redoubt.layout()!=null&&(rail||!wall.opened&&wall.redoubt.bar.available());
        if(!breach&&now==obstacle&&wall.age<next)return;
        opened=wall.opened;obstacle=now;next=wall.age+GateDrill.PERIOD;
        if(!assembled&&!GateDrill.muster(opened,wall.hits(),wall.max,wall.cart==null?-1:wall.z-wall.cartZ(),
                wall.ladders.raised>0,wall.port()))return;
        assembled=true;
        if(obstacle){
            var line=wall.redoubt.layout();
            depth=line.z()-wall.z;wing=line.wing();
        }
        int left=0,right=0,w=0,e=0;
        for(var s:men)if(s.isAlive()){
            boolean attack=wall.attacking(s);
            double dx=s.getX()-wall.x-.5,dz=s.getZ()-wall.z-.5;
            if(Math.abs(dx)<=8&&Math.abs(s.getY()-wall.y)<5&&dz>=1&&dz<=18){
                if(attack){
                    if(dx<0)left++;else right++;
                    if(dz>=9)dangerUntil=wall.age+46;
                }else if(dx<0)w++;else e++;
            }
            if(eligible(s))(attack?wave:guard).candidates.add(s);
        }
        if(opened&&!wall.defending&&wall.hero.distanceToSqr(wall.x+.5,wall.y,wall.z+14.5)<56)
            dangerUntil=wall.age+46;
        pressure=GateDrill.pressure(left,right);
        weak=-GateDrill.pressure(w,e);
        guard.recruit(GateDrill.guardSeats(guard.candidates.size()));
        wave.recruit(GateDrill.assaultSeats(wave.candidates.size()));
    }
    /** Honour the existing weapon check, ranged draw and active melee.
     * The movement code remains the only pathfinder. */
    Vec3 destination(Soldier s,LivingEntity enemy,boolean see,double rangeSq){
        Duty d=assigned.get(s);
        if(d==null||!eligible(s))return null;
        var post=floor(d.post(s.getZ()-wall.z-.5));
        if(post==null||GateDrill.engage(d.advance,d.seat,see,rangeSq,
                enemy==null?Double.POSITIVE_INFINITY:enemy.distanceToSqr(post)))return null;
        if(!see&&!d.advance)s.getLookControl().setLookAt(wall.x+.5,wall.y+1,wall.z-.5,39,27);
        return d.step(post);
    }
    int gap(Soldier s){
        Duty d=assigned.get(s);
        return d==null||!d.advance||!obstacle||!wall.free(s)?0:GateDrill.gap(d.seat,wing,weak);
    }
    int seat(Soldier s){var d=assigned.get(s);return d==null?-1:d.seat;}
    Soldier watch(int seat){return guard.files[seat].man;}
    Soldier lead(int seat){return wave.files[seat].man;}

    /** No extra all-pairs score or terrain search. At most two candidate
     * sight rays per free archer decision; the bow still rechecks the arc,
     * friendly bodies and the target's movement at the moment of release. */
    LivingEntity aim(Soldier s,LivingEntity ordinary){
        if(s.archery==null||s.archery.sidearm()||s.hurtTime>7||!wall.free(s)||ordered(s))return ordinary;
        var threats=wall.attacking(s)?townsmen:besiegers;
        if(threats.first==null)return ordinary;
        if(ordinary!=null&&s.distanceToSqr(ordinary)<25&&s.hasLineOfSight(ordinary))return ordinary;
        if(s.drawnAt>=0&&s.isUsingItem()&&s.opponent!=null&&s.opponent.isAlive())
            return s.opponent==threats.first||s.opponent==threats.second?s.opponent:ordinary;
        for(int i=0;i<2;i++){
            Soldier target=i==0?threats.first:threats.second;
            if(target==null||!target.isAlive()||threat(target)==0)continue;
            if(!wall.opened&&wall.attacking(s)&&target.inside&&!wall.detail.inCourtyard(s))continue;
            double d=s.distanceToSqr(target);
            if(!GateDrill.shot(s.parapet,d,s.archery.score(target,0,d,wall.battle.time())>0,
                    target.engaged-(s.opponent==target?1:0)))continue;
            checks++;
            if(s.hasLineOfSight(target)){
                if(target!=ordinary)redirects++;
                return target;
            }
        }
        return ordinary;
    }
    void clear(){
        wave.clear();guard.clear();
        assigned.clear();delayed.clear();
        besiegers.reset();townsmen.reset();
        Arrays.fill(pursuing,0);
    }
}
