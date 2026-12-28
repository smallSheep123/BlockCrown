package cn.blockcrown;

import cn.blockcrown.sim.FieldOrders;
import cn.blockcrown.sim.Rampart;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** At most two actual soldiers on the north stair flights. A wall order is
 * accepted only for a soldier already in the courtyard of his own town.
 * There are no teleports, stand-ins or additional navigation goals. */
final class SiegeStairs {
    private final Siege wall;
    private final Flight[] files=new Flight[2];
    // Only four nearby, eligible bodies ever need a melee/sight check.
    // Reuse this scratch space even when the gate alarm is sustained.
    private final Soldier[] nearest=new Soldier[4];
    private final double[] cost=new double[4];
    private int dispatched,next,notice;
    int climbed,called,recalled,repulsed;
    SiegeStairs(Siege wall){this.wall=wall;}
    private Flight find(Soldier s){
        if(dispatched!=0)for(var f:files)if(f!=null&&f.s==s)return f;
        return null;
    }
    private void reset(){
        java.util.Arrays.fill(cost,Double.MAX_VALUE);
        java.util.Arrays.fill(nearest,null);
    }
    private void offer(Soldier s,int side,double extra){
        double d=s.distanceToSqr(wall.x+.5+17*side,s.getY(),wall.z+8.5)+extra;
        int i=nearest.length-1;
        if(d>=cost[i])return;
        while(i>0&&d<cost[i-1]){
            nearest[i]=nearest[i-1];cost[i]=cost[i-1];i--;
        }
        nearest[i]=s;cost[i]=d;
    }
    boolean moving(Soldier s){return find(s)!=null;}
    boolean ascending(Soldier s,Vec3 post){
        Flight f=find(s);
        return f!=null&&f.manual&&!f.returning&&f.post==post;
    }
    int moving(){return dispatched;}
    private boolean ground(Soldier s){
        return s.isAlive()&&!s.isNoAi()&&s.level()==wall.level&&s.inside&&!s.parapet&&
            !wall.attacking(s)&&!s.isPassenger()&&s.getZ()>wall.z+1&&s.getZ()<wall.z+36&&
            Math.abs(s.getX()-wall.x)<31&&!moving(s)&&!wall.detail.reserved(s)&&
            !wall.artillery.operator(s)&&!wall.artillery.crewing(s)&&!wall.redoubt.guide(s)&&
            !wall.fires.working(s)&&!wall.ladders.carrier(s);
    }
    private boolean candidate(Soldier s,boolean manual){
        if(s.role>2||s.captain()||s.hurtTime>0||s.impactAt>=0||wall.battle.intercepting(s))return false;
        return manual?wall.battle.receivesOrder(s):!wall.battle.commands(s)&&wall.free(s)&&
            wall.tactics.seat(s)<0&&!wall.battle.signalled(s);
    }
    private int flank(Vec3 post,Soldier s){
        double dx=post.x-wall.x-.5;
        return (Math.abs(dx)<1?s.getX()-wall.x-.5:dx)<0?-1:1;
    }
    /** One scan per player order, or an occasional alarm from a real ladder.
     * Rank ownership comes from Battle, not uniforms or the player's title. */
    void nominate(List<Soldier> upper,int group,Vec3 centre){
        if(!wall.defending||wall.opened||group==3||dispatched>=2||upper.size()>=2||
            group==0&&!upper.isEmpty())return;
        int yard=0;
        reset();
        for(Soldier s:wall.artillery.men)if(ground(s)){
            yard++;
            if(candidate(s,true))offer(s,flank(centre,s),0);
        }
        int n=Rampart.vacancies(group,upper.size(),yard,dispatched,false);
        for(Soldier s:nearest){
            if(s==null||n==0)break;
            if(!wall.contested(s,wall.artillery.men,3.5)){upper.add(s);n--;}
        }
    }
    boolean order(Soldier s,Vec3 post){
        return wall.defending&&!wall.opened&&ground(s)&&candidate(s,true)&&assign(s,post,true);
    }
    private boolean assign(Soldier s,Vec3 post,boolean manual){
        int i=files[0]==null?0:1;
        if(files[i]!=null||post==null||!wall.route.upstairs(post))return false;
        var f=new Flight(s,post,i,manual);
        if(f.pin==null||wall.route.deck(wall.x+f.side*f.top,wall.z)==null)return false;
        files[i]=f;dispatched++;
        wall.battle.disengage(s);s.repath=0;
        if(!manual)called++;
        return true;
    }
    private void respond(int side){
        var ladder=wall.ladders.flank(side);
        if(ladder==null||!ladder.up)return;
        int yard=0;
        reset();
        for(Soldier s:wall.artillery.men){
            if(s.parapet&&!wall.attacking(s)&&s.isAlive()&&!s.isNoAi()&&side*(s.getX()-wall.x-.5)>=0&&
                !wall.artillery.crewing(s)&&!wall.artillery.operator(s))return;
            if(!ground(s))continue;
            yard++;
            if(candidate(s,false))offer(s,side,s.role==2?0:120);
        }
        if(Rampart.vacancies(0,0,yard,dispatched,true)==0)return;
        for(Soldier s:nearest){
            if(s==null)break;
            if(!wall.contested(s,wall.artillery.men,4)&&assign(s,wall.route.deck(ladder.p.x(),wall.z-1),false)){
                wall.voices.guard(s,side);
                next=wall.age+90;break;
            }
        }
    }
    void tick(){
        if(dispatched>0)for(var f:files)if(f!=null)f.check();
        if(dispatched!=0||wall.opened||wall.ladders.raised<=wall.ladders.broken||wall.age<next)return;
        next=wall.age+28;
        respond(-1);
        if(dispatched==0)respond(1);
    }
    boolean guide(Soldier s){
        Flight f=find(s);
        return f!=null&&f.guide();
    }
    void clear(){
        for(int i=0;i<files.length;i++)files[i]=null;
        dispatched=0;
    }

    private final class Flight {
        final Soldier s;
        final Vec3 post;
        final int index,side,lane,top;
        final boolean manual;
        Vec3 pin;
        int prior,expiry,stamp,braceUntil;
        boolean returning,landing,across;
        double best=Double.MAX_VALUE;
        Flight(Soldier s,Vec3 post,int index,boolean manual){
            this.s=s;this.post=post;this.manual=manual;this.index=index;
            side=flank(post,s);lane=4+2*index;top=wall.route.landing(side);
            pin=wall.route.tread(new Rampart.Pin(17*side,8));
            stamp=wall.age;expiry=wall.age+900;
        }
        void finish(){
            files[index]=null;dispatched--;
            s.getNavigation().stop();s.repath=0;
        }
        private void abort(){
            if(returning)return;
            recalled++;
            int x=(s.getBlockX()-wall.x)*side,z=s.getBlockZ()-wall.z;
            if(s.parapet||x<17||z<3||z>6){
                finish();return;
            }
            returning=true;expiry=wall.age+220;prior=x;
            step();
        }
        void check(){
            if(!s.isAlive()||s.level()!=wall.level||s.isNoAi()){finish();return;}
            if(wall.battle.fieldOrder(s)==FieldOrders.STOP){expiry++;stamp++;return;}
            if(!returning){
                if(manual){
                    if(!wall.battle.commands(s)||!wall.battle.signalled(s)||wall.battle.commandPoint(s)!=post){abort();return;}
                }else{
                    var flank=wall.ladders.flank(side);
                    if(wall.opened||!wall.free(s)||flank==null||!flank.up){abort();return;}
                }
            }
            if(wall.age>expiry||wall.age-stamp>108){
                repulsed++;
                if(manual&&!returning&&wall.age>=notice){
                    wall.hero.displayClientMessage(Component.literal("城梯受阻，增援中止"),true);
                    notice=wall.age+60;
                }
                if(returning)finish();else abort();
            }
        }
        private void step(){
            var next=Rampart.flight(side,top,lane,prior,returning);
            var target=next==null?null:wall.route.tread(next);
            if(target==null){
                repulsed++;
                if(returning)finish();else abort();
                return;
            }
            if(next.z()==0){
                // Only after standing on the physical upper landing may the
                // fighter use the upper routing code through the embrasure.
                landing=true;s.parapet=true;s.inside=false;
            }
            prior=next.z()==8?0:Math.abs(next.x());
            pin=target;stamp=wall.age;best=Double.MAX_VALUE;s.repath=0;
        }
        boolean guide(){
            if(!manual&&across&&wall.ladders.cutting(s)){
                finish();return false;
            }
            if(wall.battle.fieldOrder(s)==FieldOrders.STOP||wall.age<=wall.battle.readyAt(s)||
                s.hurtTime>0||s.impactAt>=0)return false;
            if(!wall.battle.decisionSlot(s,wall.battle.readyAt(s)))return true;
            if(wall.contested(s,wall.artillery.men,3.5))return false;
            wall.battle.disengage(s);
            double d=s.distanceToSqr(pin);
            if(d<best-.4){best=d;stamp=wall.age;}
            if(across){
                if(!s.parapet){finish();return false;}
                if(Rampart.arrived(s.getX()-post.x,s.getY()-post.y,s.getZ()-post.z,false)){
                    if(manual){finish();return false;}
                    // The flag accepts a loose file. A sentry must reach the
                    // outside crenel and stay there through the next push tick
                    // before becoming available to the firepot crew again.
                    if(braceUntil==0)braceUntil=wall.age+32;
                    if(wall.age>=braceUntil){finish();return false;}
                    var ladder=wall.ladders.flank(side);
                    if(ladder!=null&&ladder.up&&ladder.canPush(s)){
                        s.getNavigation().stop();return true;
                    }
                }
            }else if(d<3.05&&s.onGround()){
                if(returning&&prior==0){finish();return false;}
                if(landing){
                    if(!wall.route.upstairs(s.position())){
                        wall.battle.move(s,pin,1.04);return true;
                    }
                    climbed++;across=true;
                    pin=post;s.station=post;s.repath=0;stamp=wall.age;best=Double.MAX_VALUE;
                }else step();
                if(files[index]!=this)return false;
            }
            wall.battle.move(s,pin,1.09);
            return true;
        }
    }
}
