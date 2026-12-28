package cn.blockcrown;

import cn.blockcrown.sim.BatteryOrder;
import cn.blockcrown.sim.BatteryOrder.Target;
import cn.blockcrown.sim.SiegeBallistics;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

import cn.blockcrown.SiegeArtillery.Gun;
import static cn.blockcrown.SiegeProjectiles.*;

/** An observer can direct one stone, without commandeering another
 * lord's crew. No coordinates or entity IDs are accepted from the client.
 * A clean sightline from the observer is necessary but not sufficient:
 * the throwing arm must also have its own unobstructed arc. */
final class BatterySignals {
    private final Siege wall;
    private final SiegeArtillery guns;
    private final FieldMarks marks;
    private Target target;
    private Gun gun;
    private SiegeCart engine;
    private BlockPos spot;
    private Vec3 strike,flag;
    private double labelScale;
    private int until;
    private boolean blocked;
    int rounds,accepted,held;
    BatterySignals(Siege wall,SiegeArtillery guns){
        this.wall=wall;this.guns=guns;marks=new FieldMarks(wall.level);
    }
    private Target object(Touch sight){
        if(sight==null)return null;
        if(sight.rig()!=null)return sight.rig()==wall.cart?Target.RAM:Target.ENGINE;
        var b=sight.block();
        if(b==null)return null;
        if(wall.atDoor(b))return Target.GATE;
        if(wall.ladders.contains(b))return Target.LADDER;
        return wall.redoubt.contains(b)?Target.STAKES:null;
    }
    private boolean reject(String why){guns.note(why);return true;}
    private void cancel(String why){
        var active=gun;
        clear();
        if(active!=null)active.cancelOrder();
        if(why!=null)guns.note(why);
    }
    boolean signal(int selected){
        if(wall.opened||guns.guns.isEmpty())return false;
        Touch sight=guns.missiles.designated();
        Target kind=object(sight);
        if(kind==null)return false; // Preserve existing actor and terrain orders.
        boolean enemy=BatteryOrder.enemy(!wall.defending,kind,sight.rig()!=null&&guns.attacking(sight.rig()));
        if(!enemy)return reject("这是己方的"+kind.title);
        Gun own=null;
        for(var position:guns.guns)if(position.own()&&position.intact()){own=position;break;}
        if(own==null)return reject("没有可用的投石车");
        if(own.ammo.left()==0)return reject("石弹耗尽");
        var operator=own.crew;
        if(!own.attended())return reject("车旁无人，可亲自操车");
        if(!wall.battle.commands(operator))return reject("友军自领，无权指挥该射手");
        if(!BatteryOrder.command(selected,operator.role,true))return reject("请先选全军或投石手所在队伍");
        if(!wall.free(operator)||wall.fires.stalled(own.rig)||wall.contested(operator,guns.men,4.2))
            return reject("投石手受阻");
        if(own.pulling())return reject("已拉索，等待投石");
        if(target==kind&&engine==sight.rig()&&(kind!=Target.LADDER||spot.equals(sight.block()))){
            cancel("已撤回投石令");return true;
        }
        // Use a point slightly inside the struck face. A slat on a ladder
        // must not be replaced by the empty centre of the underlying voxel.
        Vec3 aim=sight.at().add(wall.hero.getLookAngle().scale(.105));
        Vec3 point=sight.rig()==null?aim:centre(sight.rig());
        var solution=guns.missiles.aim(operator,own.rig,point);
        if(solution==null)return reject("超出投石射程");
        boolean waiting=solution.contact().actor()!=null;
        if(!waiting&&!matches(kind,sight.rig(),sight.block(),solution))return reject("目标被遮挡，未耗石弹");
        if(gun!=null)clear();
        gun=own;target=kind;engine=sight.rig();spot=sight.block();strike=aim;
        flag=sight.outside().add(0,2.1,0);
        labelScale=Math.max(1,Math.min(3.6,wall.hero.getEyePosition().distanceTo(point)/12));
        blocked=waiting;
        until=BatteryOrder.expires(Math.max(wall.age,wall.battle.readyAt(operator)),gun.ammo.remaining(wall.age));
        gun.seek=Math.max(wall.age,wall.battle.readyAt(operator))+SiegeBallistics.PULL;
        accepted++;
        wall.hero.playSound(SoundEvents.ARMOR_EQUIP_CHAIN,.86f,.67f);
        pin();
        guns.note("§f投石令，瞄准"+kind.title+"，投 1 枚");
        return true;
    }
    private Vec3 centre(SiegeCart rig){
        return rig==wall.cart?rig.position().add(0,1.3,1.1):rig.position().add(0,1.12,0);
    }
    private boolean matches(Target kind,SiegeCart rig,BlockPos part,Aim shot){
        if(shot==null||shot.blocked()||shot.contact().water()||object(shot.contact())!=kind)return false;
        if(rig!=null)return shot.contact().rig()==rig&&rig.isAlive();
        return kind!=Target.LADDER||Math.abs(shot.contact().block().getX()-part.getX())<=1;
    }
    boolean directed(Gun station){return station!=null&&station==gun;}
    boolean watches(SiegeCart rig){return gun!=null&&gun.rig==rig;}
    private void pin(){
        Vec3 at=engine==null?flag:engine.position().add(0,3.52,0);
        marks.guide(at,"投石目标为"+target.title,wall.age,labelScale);
    }
    private boolean present(){
        if(engine!=null)return engine.isAlive();
        return switch(target){
            case LADDER->wall.ladders.contains(spot);
            case GATE->wall.atDoor(spot)&&!wall.level.getBlockState(spot).isAir();
            case STAKES->wall.redoubt.contains(spot);
            default->false;
        };
    }
    void tick(){
        if(gun==null)return;
        if(wall.opened){cancel(null);return;}
        if(!gun.intact()||!gun.attended()||!wall.free(gun.crew)||!wall.battle.commands(gun.crew)){
            cancel("投石令中止，机组已离岗");return;
        }
        if(!present()){cancel("投石令中止，目标已失");return;}
        if(wall.age>=until){cancel("射线未清，已收回投石令");return;}
        if(wall.age%6==0)pin();
    }
    boolean matches(Aim shot){
        boolean valid=matches(target,engine,spot,shot);
        if(!valid&&!blocked){held++;guns.note("投石暂缓，前方有遮挡");}
        blocked=!valid;
        return valid;
    }
    Aim solution(){
        var shot=guns.missiles.aim(gun.crew,gun.rig,engine==null?strike:centre(engine));
        return matches(shot)?shot:null;
    }
    void dispatched(){
        rounds++;
        guns.note("投向"+target.title+"，余石弹 "+gun.ammo.left()+" 枚");
        clear();
    }
    String status(){
        if(gun==null)return null;
        var label="投石目标为"+target.title+"，";
        if(gun.pulling())return label+"拉索";
        if(wall.fires.stalled(gun.rig))return label+"投石车起火";
        int reload=gun.ammo.remaining(wall.age);
        if(reload>0)return label+"装填还需 "+(reload+19)/20+" 秒";
        if(blocked)return label+"等候让路";
        return label+"候发";
    }
    void clear(){
        marks.clear();target=null;gun=null;engine=null;spot=null;strike=flag=null;blocked=false;
    }
}
