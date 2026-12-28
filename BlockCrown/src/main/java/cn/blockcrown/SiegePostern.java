package cn.blockcrown;

import cn.blockcrown.sim.GateDrill;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** A live sally creates an opportunity in both directions. The soldiers
 * are drawn from the current files; no additional navigation or spawning.
 * There is no polling on an ordinary siege or after the gate has fallen. */
final class SiegePostern {
    private final Siege wall;
    private final Soldier[] runners=new Soldier[GateDrill.PORT];
    private final Soldier[] defenders=new Soldier[GateDrill.REPLY],marks=new Soldier[GateDrill.REPLY];
    private final List<Soldier> inside=new ArrayList<>(),patrol=new ArrayList<>(),near=new ArrayList<>();
    private final Vec3 threshold;
    private int next,warning,alive;
    private boolean scannedAfterClose;
    int scans,swaps,moved;
    SiegePostern(Siege wall){
        this.wall=wall;threshold=new Vec3(wall.x-1,wall.y+1.24,wall.z+.5);
    }
    boolean mouth(LivingEntity e){
        return GateDrill.atPassage(e.getX()-wall.x,e.getZ()-wall.z,e.getY()-wall.y);
    }
    boolean sameSide(Soldier attacker,LivingEntity defender){
        return GateDrill.sameCourt(wall.detail.inCourtyard(attacker),
            wall.port()&&mouth(attacker)&&mouth(defender),
            defender.getZ()-wall.z,attacker.getY()-defender.getY());
    }
    private boolean free(Soldier s){
        return !s.parapet&&s.role!=2&&wall.free(s)&&wall.age>=wall.battle.readyAt(s)&&
            !wall.battle.signalled(s)&&!wall.ladders.carrier(s)&&
            !wall.artillery.operator(s)&&!wall.artillery.crewing(s)&&
            !wall.redoubt.guide(s)&&!wall.fires.working(s);
    }
    private boolean fit(Soldier s){
        return GateDrill.rushing(s.role,s.captain(),s.getX()-wall.x,s.getZ()-wall.z,s.getY()-wall.y)&&
            s.hurtTime==0&&s.impactAt<0&&!wall.detail.stationed(s)&&free(s);
    }
    private boolean ready(Soldier s){
        return s.inside&&s.getZ()>wall.z+.4&&Math.abs(s.getY()-wall.y)<5&&
            (!wall.port()||!wall.detail.stationed(s))&&free(s);
    }
    private boolean byRam(Soldier s){
        return wall.pushing()&&Math.abs(wall.cartZ()-s.getZ())<5.5&&
            Math.abs(s.getX()-wall.x-.5)<4.9&&Math.abs(s.getY()-wall.cart.getY())<4.8;
    }
    private static void set(Soldier[] file,int slot,Soldier unit){
        if(file[slot]==unit)return;
        if(file[slot]!=null)file[slot].repath=0;
        file[slot]=unit;
        if(unit!=null)unit.repath=0;
    }
    /** Prefer a man already making the run over two equally close ranks.
     * Confirm a clear aperture for the selected men, not every besieger. */
    private void rush(){
        int workers=0;
        if(wall.port())for(var s:wall.artillery.men)if(wall.attacking(s)&&fit(s)){
            near.add(s);
            if(byRam(s))workers++;
        }
        int count=GateDrill.rushers(near.size(),workers);
        for(int i=0;i<runners.length;i++){
            Soldier choice=null;
            double best=Double.POSITIVE_INFINITY;
            if(i<count)for(var s:near){
                if(workers==1&&byRam(s))continue;
                double d=s.distanceToSqr(threshold)+(byRam(s)?50:0)-(runners[i]==s?9:0);
                if(d<best){best=d;choice=s;}
            }
            if(choice!=null){
                near.remove(choice);
                if(!wall.artillery.missiles.clear(choice.getEyePosition(),threshold))choice=null;
                else if(byRam(choice))workers--;
            }
            if(choice!=null&&runners[i]!=null&&choice!=runners[i])swaps++;
            set(runners,i,choice);
        }
        near.clear();
    }
    /** Responses are assigned to the soldiers nearest each actual threat.
     * Give the front invaders one guard each before dispatching a second.
     * Work is bounded by four linear passes through this small local watch. */
    private void answer(){
        inside.clear();patrol.clear();
        for(var s:wall.artillery.men)if(s.isAlive()){
            if(wall.attacking(s)){
                if(wall.detail.inCourtyard(s))inside.add(s);
            }else if(ready(s))patrol.add(s);
        }
        int count=GateDrill.reply(patrol.size(),inside.size());
        for(int i=0;i<defenders.length;i++){
            Soldier choice=null,target=null;
            if(i<count){
                target=inside.get(i%inside.size());
                double best=Double.POSITIVE_INFINITY;
                for(var s:patrol){
                    double d=s.distanceToSqr(target);
                    if(d>=18*18)continue;
                    double score=d-(s==defenders[i]&&target==marks[i]?12:0)+(s.captain()?24:0);
                    if(score<best){choice=s;best=score;}
                }
                if(choice!=null)patrol.remove(choice);
            }
            set(defenders,i,choice);
            marks[i]=choice==null?null:target;
        }
        if(inside.size()>alive){
            if(alive==0)wall.hero.displayClientMessage(Component.literal("§c敌军突入侧门，注意内街"),true);
            warning=wall.age+49;
        }
        alive=inside.size();patrol.clear();inside.clear();
    }
    void closed(){next=wall.age;scannedAfterClose=false;}
    void tick(){
        if(wall.opened){
            if(scans>0)clear();
            return;
        }
        if(wall.detail.dispatched==0||wall.age<next)return;
        // Scan at close even if the sweep is not yet due, then sleep once
        // the last invader is gone and both lanes are bolted.
        if(scannedAfterClose&&alive==0)return;
        scannedAfterClose=!wall.port();
        scans++;next=wall.age+6;
        rush();answer();
    }
    boolean chosen(Soldier s){return wall.port()&&(runners[0]==s||runners[1]==s)&&fit(s);}
    double file(Soldier s){return runners[1]==s?-.5:-1.5;}
    boolean advance(Soldier s){
        if(!chosen(s)||wall.contested(s,wall.artillery.men,3))return false;
        // A fighter who was heading back to the ram must turn round. The
        // two-block slot needs a straight finish; issuing a path to the
        // square here lets ordinary pursuit reverse it in the jamb.
        double x=wall.x+file(s),dz=s.getZ()-wall.z;
        double z=wall.z+(dz< -1.85&&Math.abs(s.getX()-x)>.54?-1.15:2.45);
        if(s.isUsingItem())s.stopUsingItem();
        s.getLookControl().setLookAt(x,wall.y+1.32,z,45,42);
        // Let navigation handle outer flanks, and reserve the last straight
        // stretch for MoveControl. Both still use normal collision.
        if(Math.abs(s.getX()-x)>3.2&&dz< -2){
            if((wall.age+s.file)%5==0)wall.battle.move(s,new Vec3(x,wall.y,wall.z-2.5),1.14);
        }else{
            if(!s.getNavigation().isDone())s.getNavigation().stop();
            s.repath=0;
            s.getMoveControl().setWantedPosition(x,wall.y,z,1.19);
        }
        moved++;
        return true;
    }
    Soldier assignment(Soldier s){
        if(wall.opened||alive==0||!s.inside)return null;
        for(int i=0;i<defenders.length;i++)if(s==defenders[i]){
            var thief=marks[i];
            return thief!=null&&wall.detail.inCourtyard(thief)&&ready(s)&&s.distanceToSqr(thief)<18*18?thief:null;
        }
        return null;
    }
    LivingEntity intercept(Soldier s,LivingEntity ordinary){
        var invader=assignment(s);
        if(invader==null||invader==ordinary)return ordinary;
        // Existing close combat and a player's order always have priority.
        if(ordinary!=null&&s.distanceToSqr(ordinary)<10&&s.hasLineOfSight(ordinary))return ordinary;
        return invader;
    }
    String status(){
        if(wall.opened||wall.age>=warning||alive==0)return null;
        int n=0;
        for(var s:defenders)if(s!=null&&assignment(s)!=null)n++;
        return "闯入敌军 "+alive+" 人，我方拦截 "+n+(wall.port()?" 人。侧门未闭":" 人。侧门已闭");
    }
    void clear(){
        for(int i=0;i<runners.length;i++)set(runners,i,null);
        for(int i=0;i<defenders.length;i++){set(defenders,i,null);marks[i]=null;}
        inside.clear();patrol.clear();near.clear();
        alive=scans=0;scannedAfterClose=false;
    }
}
