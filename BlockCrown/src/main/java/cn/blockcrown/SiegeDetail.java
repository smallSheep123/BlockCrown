package cn.blockcrown;

import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.SiegeLayout;
import cn.blockcrown.sim.SiegeTrain;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

import static cn.blockcrown.sim.SiegeTrain.*;

/** A detail always consists of existing, living soldiers. The reserve has to
 * leave through a physical aperture; holding the threshold prevents a close. */
final class SiegeDetail {
    final Siege wall;
    final int plan;
    private final boolean timber;
    private final List<Soldier> guards=new ArrayList<>(4);
    private final List<Soldier> escort=new ArrayList<>(4);
    private List<Soldier> men=List.of();
    private int closing,job,blocked,nextBreak;
    private Soldier breaker;
    private int impact;
    final SiegePostern postern;
    private double lastZ;
    private double speed;
    int dispatched,crossed;
    boolean repaired;
    SiegeDetail(Siege wall,SiegeTrain train,int site){
        this.wall=wall;
        postern=new SiegePostern(wall);
        plan=wall.defending?train.defencePlan(site):train.assaultPlan();
        timber=wall.defending&&train.fortified(site);
    }
    private void note(String text){wall.hero.displayClientMessage(Component.literal(text),true);}
    boolean stationed(Soldier s){return escort.contains(s)||guards.contains(s);}
    boolean reserved(Soldier s){return stationed(s)||postern.chosen(s)||repelling(s);}
    boolean breakingRam(Soldier s){return s==breaker&&wall.cart!=null&&!wall.opened;}
    private boolean available(Soldier s){
        return !s.captain()&&!s.auxiliary&&!s.watchman&&s.role!=2&&wall.free(s)&&
                !wall.artillery.operator(s)&&!wall.ladders.carrier(s)&&!reserved(s);
    }
    void deploy(List<Soldier> company){
        men=company;
        if(plan==SORTIE||plan==PUSH&&wall.engine){
            boolean outside=plan==PUSH;
            for(Soldier s:men)if(s.friendly()&&available(s)){
                var target=outside?escort:guards;
                int seat=target.size();
                int x=wall.x+(outside?(seat%2==0?-2:2):seat%2-2);
                int z=wall.z+(outside?-23-2*(seat/2):2+2*(seat/2));
                var pt=wall.ground.exact(x,z,false);
                if(pt==null)continue;
                target.add(s);
                wall.battle.reposition(s,pt,outside?0:180);
                if(target.size()==4)break;
            }
        }
        if(timber||!guards.isEmpty())wall.ladders.markLever();
        if(!guards.isEmpty()){
            // Start at the same gatehouse, facing the sally control.
            var at=wall.ladders.control();
            wall.hero.connection.teleport(at.x+1.85,at.y,at.z+1.11,121,5);
        }
        lastZ=wall.cartZ();
    }

    private boolean ready(){
        for(var s:guards)if(s.isAlive()&&wall.free(s)&&s.inside)return true;
        return false;
    }
    private int launch(){
        int count=0;
        for(var s:guards)if(s.isAlive()&&wall.free(s)&&s.inside){
            wall.battle.disengage(s);
            s.getNavigation().stop();s.repath=0;
            s.motion(Motion.DRILL);
            count++;
        }
        return count;
    }
    private void close(){
        if(!wall.port(false)){
            closing=wall.age+9;
            if(wall.age%27<9)note("§e侧门有人，让开门洞后落闩");
            return;
        }
        for(Soldier s:guards)if(s.isAlive())s.inside=s.getZ()>=wall.z;
        postern.closed();
        note("§6侧门落闩，出击 "+crossed+" 人");
    }
    boolean press(){
        if(wall.opened||!wall.defending||!wall.ladders.atWinch(wall.hero))return false;
        if(wall.port()){
            if(wall.age>=closing-54)close();
            else note("侧门已开，等待步兵通过");
            return true;
        }
        if(!guards.isEmpty()&&dispatched==0&&ready()){
            if(!wall.port(true)){note("侧门受阻");return true;}
            dispatched=launch();closing=wall.age+88;
            wall.hero.swing(InteractionHand.MAIN_HAND,true);
            note("§6侧门已开，出击 "+dispatched+" 人");
            return true;
        }
        if(!timber||repaired)return false;
        if(job>0)return true;
        if(wall.hits()==wall.max){note("门闩完好，备料可用一次");return true;}
        wall.hero.swing(InteractionHand.MAIN_HAND,true);
        job=wall.age+38;
        return true;
    }
    int progress(){return job>0&&!wall.opened?100-(job-wall.age)*100/38:-1;}
    String status(){
        if(wall.opened)return null;
        if(job>0)return "留在绞盘旁，北门抢修 "+progress()+"%";
        String alarm=postern.status();
        if(alarm!=null)return alarm;
        if(wall.port())return "侧门已开，出击 "+crossed+"/"+dispatched+" 人。再过 "+((closing-wall.age+19)/20)+" 秒关门";
        if(wall.defending){
            if(!guards.isEmpty()&&dispatched==0&&ready()){
                if(wall.ladders.atWinch(wall.hero))return "R 开侧门，可派 "+guards.size()+" 人出击";
                if(wall.age%180>=135)return "步兵待命，门楼绞盘 R 出击";
            }
            if(timber&&!repaired){
                if(wall.ladders.atWinch(wall.hero))return wall.hits()==wall.max?"门闩完好，尚可抢修 1 次":
                        "R 抢修北门，耐久 "+wall.hits()+"/"+wall.max;
                if(wall.hits()<wall.max-41&&wall.age%160>127)return "北门受损，门楼绞盘 R 抢修";
            }
        }
        return null;
    }
    private void relief(){
        if(!wall.pushing()||wall.fires.stalled(wall.cart)){speed=0;return;}
        if(wall.cartZ()!=lastZ){lastZ=wall.cartZ();blocked=0;return;}
        // Long paths and melee can split the line. Route a real replacement
        // to the wagon only after it has stopped; never move it at a distance.
        if(wall.age<95||++blocked%44!=0)return;
        escort.removeIf(s->!s.isAlive()||!wall.free(s)&&plan!=PUSH);
        if(escort.size()>=4&&plan!=PUSH)return;
        Soldier best=null;
        double near=Double.POSITIVE_INFINITY;
        for(Soldier s:men){
            if(!wall.attacking(s)||!wall.free(s)||s.captain()||s.parapet||reserved(s)||plan==PUSH&&s.role==2||
                    wall.artillery.operator(s)||wall.ladders.carrier(s))continue;
            double cost=s.distanceToSqr(wall.cart)+(s.role==2?400:0);
            if(cost<near){near=cost;best=s;}
        }
        if(best==null)return;
        if(escort.size()<4)escort.add(best);
        else{
            // A delayed file or a change of order must not anchor an empty
            // station forever. A replacement walks there from his own post.
            int at=-1;
            double far=0;
            for(int i=0;i<escort.size();i++){
                var s=escort.get(i);
                if(!wall.free(s)){at=i;break;}
                if(beside(s))continue;
                double d=s.distanceToSqr(wall.cart);
                if(d>far){at=i;far=d;}
            }
            if(at>=0)escort.set(at,best);
        }
    }
    /** Only the prearranged push has a dedicated crew. The ordinary
     * assault and the AI siege keep their original pressure model. */
    int drivers(){
        int n=0;
        var cart=wall.cart;
        for(int i=0;i<escort.size();i++){
            var s=escort.get(i);
            if((s.gesture()==Motion.HAUL_EAST||s.gesture()==Motion.HAUL_WEST)&&wall.free(s)&&beside(s))n++;
        }
        var p=wall.hero;
        if(!p.isPassenger()&&SiegeLayout.handsOnRam(p.getX()-cart.getX(),p.getY()-cart.getY(),p.getZ()-cart.getZ())&&
                wall.artillery.missiles.clear(p.getEyePosition(),cart.position().add(0,1.15,0)))n+=2;
        speed=SiegeLayout.pushRate(n,speed);
        return n;
    }
    double pace(){return speed;}
    void clear(){
        for(var s:men)if(s.gesture()==Motion.HAUL_EAST||s.gesture()==Motion.HAUL_WEST)s.motion(Motion.CALM);
        postern.clear();
        escort.clear();guards.clear();
    }
    private boolean canBreak(Soldier s){
        return s.isAlive()&&wall.free(s)&&!s.inside&&!s.parapet&&!wall.attacking(s)&&s.role!=2&&
                s.impactAt<0&&s.hurtTime==0&&s.distanceToSqr(wall.cart)<14&&
                !wall.contested(s,men,3.6)&&wall.artillery.missiles.clear(s.getEyePosition(),wall.cart.position().add(0,1.22,0));
    }
    private void sabotage(){
        if(wall.cart==null||wall.age<nextBreak)return;
        if(breaker!=null){
            if(wall.age<impact)return;
            if(canBreak(breaker)){
                breaker.swing(InteractionHand.MAIN_HAND,true);
                wall.strikeRam(22);
            }
            breaker=null;nextBreak=wall.age+28;return;
        }
        nextBreak=wall.age+7;
        for(Soldier s:men)if(canBreak(s)){
            breaker=s;
            wall.battle.disengage(s);s.getNavigation().stop();
            if(s.isUsingItem())s.stopUsingItem();
            s.getLookControl().setLookAt(wall.cart,45,40);s.motion(Motion.CHOP);
            impact=wall.age+9;break;
        }
    }
    void tick(){
        if(wall.opened){postern.tick();return;}
        if(wall.port()&&wall.age>=closing)close();
        postern.tick();
        if(job>0){
            if(!wall.ladders.atWinch(wall.hero)||wall.hero.hurtTime>0){job=0;note("抢修中断，备料未耗");}
            else if(wall.age>=job){
                wall.reinforce();repaired=true;job=0;
                note("§6抢修完毕，北门耐久 "+wall.hits()+"/"+wall.max);
            }
        }
        relief();
        sabotage();
    }
    boolean inCourtyard(Soldier s){
        return dispatched>0&&s.isAlive()&&wall.attacking(s)&&s.getZ()>wall.z+1.05&&
                Math.abs(s.getY()-wall.y)<4&&!s.parapet;
    }
    boolean repelling(Soldier s){
        return postern.assignment(s)!=null;
    }
    Vec3 entry(Soldier s){
        if(inCourtyard(s))return wall.square(s.file);
        return new Vec3(wall.x+postern.file(s),wall.y,wall.z+3.6);
    }
    boolean guide(Soldier s){
        // A disabled cart, a new order or a live melee puts the weapon
        // straight back in the hand. No changes to inventory or damage.
        if(s.gesture()==Motion.HAUL_EAST||s.gesture()==Motion.HAUL_WEST){
            if(!wall.pushing()||wall.fires.stalled(wall.cart)||!wall.free(s)||
                    !beside(s)||!escort.contains(s)||wall.contested(s,men,4))s.motion(Motion.CALM);
        }
        if(wall.opened)return false;
        if(s==breaker&&wall.cart!=null)return true;
        if(!wall.free(s)||s.impactAt>=0)return false;
        if(postern.advance(s))return true;
        if(s.inside&&wall.port()&&guards.contains(s)){
            if(s.getZ()<wall.z-.4){crossed++;s.inside=false;return false;}
            if((wall.age+s.file)%4==0){
                double x=wall.x-1.5+guards.indexOf(s)%2;
                wall.battle.move(s,new Vec3(x,wall.y,wall.z-4.4),1.21);
            }
            return true;
        }
        if(wall.cart==null||wall.age<=wall.battle.readyAt(s))return false;
        int slot=escort.indexOf(s);
        if(slot<0||inCourtyard(s)||wall.contested(s,men,4))return false;
        if((wall.age+s.file)%5==0){
            wall.battle.disengage(s);
            double offset=(slot%2==0?-1:1)*2.03;
            double z=wall.pushing()?wall.cartZ()+.98-1.78*(slot/2):wall.z-1.0-1.35*(slot/2);
            if(plan==PUSH&&wall.pushing()){
                // Vanilla stops a little over a metre before a waypoint.
                // Lead the file only on the short, moving part of the path.
                z+=.77+speed*3;
                if(speed>0&&s.distanceToSqr(wall.cart)<34)s.repath=0;
            }
            int y=wall.ground.atlas.column(wall.x+(int)offset,(int)Math.floor(z)).floor()+1;
            wall.battle.move(s,new Vec3(wall.x+.5+offset,y,z),1.07);
            if(wall.pushing()&&!wall.fires.stalled(wall.cart)&&beside(s)&&
                    wall.artillery.missiles.clear(s.getEyePosition(),wall.cart.position().add(0,1.12,0))){
                int action=s.getX()<wall.x+.5?Motion.HAUL_WEST:Motion.HAUL_EAST;
                if(s.isUsingItem())s.stopUsingItem();
                if(s.gesture()!=action||s.gestureTime(s.tickCount)>34)s.motion(action);
                s.getLookControl().setLookAt(wall.x+.5+offset*.86,s.getEyeY()-.5,s.getZ()+2.4,33,20);
            }
        }
        return true;
    }
    private boolean beside(Soldier s){
        if(wall.cart==null||s.hurtTime>0||s.impactAt>=0||s.role==2)return false;
        return SiegeLayout.besideRam(s.getX()-wall.cart.getX(),s.getY()-wall.cart.getY(),s.getZ()-wall.cart.getZ());
    }
}
