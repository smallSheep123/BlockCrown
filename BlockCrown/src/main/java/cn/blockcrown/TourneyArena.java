package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Tourney;
import cn.blockcrown.sim.TourneyGround;
import cn.blockcrown.sim.Visage;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import java.util.ArrayList;
import java.util.List;
import static net.minecraft.world.level.block.Blocks.*;

/** One non-lethal bout on the actual approach to the host town. No campaign
 * party, no summoned real lord, no placed blocks, no roster or kill rewards. */
final class TourneyArena {
    private final Battle battle;
    private final FieldGround ground;
    private final ServerPlayer player;
    private final FieldMarks scenery;
    private final List<Soldier> crowd=new ArrayList<>();
    private final Campaign c;
    final int host,side,round,guest;
    final boolean watching,riding;
    final FieldPlan plan;
    final Vec3 centre,entry;
    final String rival;
    final int half,wide;
    final float yaw;
    Soldier red,blue,judge;
    Horse charger;
    private Tourney.Bout receipt;
    private int bell=-1,stop=-1,outside,cheerAt;
    private boolean victory,forfeit;
    private String decision="";
    TourneyArena(Battle b,FieldGround floor,ServerPlayer hero,Campaign campaign,int action){
        battle=b;ground=floor;player=hero;c=campaign;scenery=new FieldMarks(ground.level);
        host=c.here;side=c.sites.get(host).faction;watching=action==Tourney.WATCH;
        round=watching?c.day()-c.tourney.first(c,host):c.tourney.round();
        riding=round==1;half=riding?16:8;wide=riding?7:6;
        guest=round==2?c.tourney.noble(c,host):-1;
        rival=c.tourney.rival(c,host,round);
        plan=TourneyGround.choose(ground.atlas,host);
        centre=point(0,0);
        Vec3 at=watching?point(wide-.65,-1):point(0,riding?-12:-5);
        if(!watching&&riding)at=ground.mountSpace(at,3,false);
        if(at==null)throw new IllegalStateException("No riding room at the tournament");
        entry=at;
        yaw=watching?plan.yaw()+90:plan.yaw();
    }
    Vec3 point(double side,double forward){
        return ground.required(plan.bx(side,forward+TourneyGround.MID),plan.bz(side,forward+TourneyGround.MID));
    }
    private double along(Vec3 p){return (p.x-centre.x)*plan.dx()+(p.z-centre.z)*plan.dz();}
    private double across(Vec3 p){return (p.x-centre.x)*plan.dz()-(p.z-centre.z)*plan.dx();}
    private boolean away(Vec3 p,double extra){return Math.abs(along(p))>half+extra||Math.abs(across(p))>wide+extra;}
    private Soldier seat(int lane,int along,int index,boolean marshal){
        Vec3 at=point(lane,along);
        var s=BlockCrown.SOLDIER.get().create(ground.level);
        if(s==null)throw new IllegalStateException("Unavailable spectator");
        s.setNoAi(true);s.setInvulnerable(true);s.setSilent(true);s.friendly(true);
        s.uniform(marshal?1:index%4==0?1:0,side,marshal);
        s.identity(index%8);s.visage(Visage.local(c.seed,host,18,index,marshal));
        s.moveTo(at.x,at.y,at.z,0,0);
        s.setCustomNameVisible(false);
        s.setCustomName(Component.literal(marshal?"§6裁判":"§7观众"));
        if(!marshal&&index%3!=0){
            s.seated(true);
            scenery.block(at,SPRUCE_PLANKS,.89,.43,.82);
        }
        StreetLife.face(s,centre.x,centre.z);
        crowd.add(s);ground.level.addFreshEntity(s);
        return s;
    }
    /** Keep the rail on exactly the planes used by away(). A shifted
     * marker or diagonal reserves only its height from the actual ground. */
    private Vec3 edge(double side,double forward){
        double x=centre.x+side*plan.dz()+forward*plan.dx();
        double z=centre.z-side*plan.dx()+forward*plan.dz();
        Vec3 groundAt=ground.required((int)Math.floor(x),(int)Math.floor(z));
        return new Vec3(x,groundAt.y,z);
    }
    private void end(int sign){
        int z=sign*half;
        if(riding){
            // A white line, not a barricade. Group adjacent samples with
            // equal height so even a full-width stripe needs just one prop.
            double from=-wide;
            double y=edge(-wide,z).y+.026;
            for(int i=-wide+1;i<=wide+1;i++){
                double next=i<=wide?edge(i,z).y+.026:Double.NaN;
                if(y==next)continue;
                Vec3 a=new Vec3(centre.x+from*plan.dz()+z*plan.dx(),y,centre.z-from*plan.dx()+z*plan.dz());
                double to=Math.min(wide,i-.5),distance=to-from;
                scenery.beam(a,a.add(plan.dz()*distance,0,-plan.dx()*distance),WHITE_WOOL,.29,.046);
                from=to;y=next;
            }
        }
        for(int side:new int[]{-1,1}){
            Vec3 gate=edge(side*(riding?wide:1.6),z);
            scenery.flag(gate,Charter.FIELD[this.side],Math.abs(plan.dx())>.5);
            if(riding)continue;
            Vec3 mid=edge(side*4,z),outer=edge(side*wide,z);
            double top=Math.max(mid.y,Math.max(gate.y,outer.y))+.8;
            scenery.block(mid,STRIPPED_SPRUCE_LOG,.21,top-mid.y,.21);
            for(Vec3 point:new Vec3[]{gate,outer}){
                double y=Math.max(mid.y,point.y)+.55;
                scenery.beam(new Vec3(mid.x,y,mid.z),new Vec3(point.x,y,point.z),OAK_LOG,.17,.17);
                if(point==outer&&point.y+.95<y+.17)scenery.block(point,DARK_OAK_LOG,.18,y+.17-point.y,.18);
            }
        }
    }
    private void stands(){
        int n=0;
        // Timber rails follow the local steps. Each joint has an actual
        // post to ground; the decorative rail never changes block collision.
        for(int sign:new int[]{-1,1}){
            int d=sign*wide;
            Vec3 prev=null;
            for(int i=-2;i<=2;i++){
                Vec3 at=edge(d,i*half*.5);
                double rail=prev==null?at.y:Math.max(at.y,prev.y);
                double top=rail+.98;
                if(i<2)top=Math.max(top,edge(d,(i+1)*half*.5).y+.98);
                scenery.block(at,STRIPPED_SPRUCE_LOG,.25,top-at.y,.25);
                if(prev!=null)scenery.beam(new Vec3(prev.x,rail+.71,prev.z),new Vec3(at.x,rail+.71,at.z),OAK_LOG,.18,.18);
                if(!riding&&(i==-2||i==2))scenery.block(at.add(0,top-at.y,0),LANTERN,.95,.95,.95);
                prev=at;
            }
            for(int i=-2;i<=2;i++){
                if(i==0)continue;
                seat(d+sign*2,i*(riding?4:3),++n,false);
            }
            end(sign);
        }
        judge=seat(-wide-2,0,++n,true);
        var table=point(-wide-1,0);
        scenery.block(table,SPRUCE_PLANKS,1,.76,1);
        scenery.block(table.add(0,.76,0),BELL,.62,.6,.62);
        Vec3 left=point(-wide-2,-2),right=point(-wide-2,2);
        double high=Math.max(Math.max(left.y,right.y),judge.getY())+3.24;
        for(Vec3 foot:new Vec3[]{left,right})scenery.block(foot,DARK_OAK_LOG,.18,high-foot.y,.18);
        for(int i=-2;i<=2;i++){
            Vec3 at=point(-wide-2,i);
            scenery.block(new Vec3(at.x,high,at.z),i%2==0?Charter.FIELD[side]:WHITE_WOOL,
                    plan.dx()==0?2.3:1.01,.18,plan.dx()==0?1.01:2.3);
        }
    }
    private void equip(Soldier s,boolean local){
        int index=local?0:c.tourney.opponent(c,host,round);
        if(local||guest<0){
            s.identity(index);
            s.visage(Visage.local(c.seed,host,21+round,index,true));
        }
        s.setCustomName(Component.literal((local?"§b"+Tourney.band(index):"§c"+rival)));
        s.setCustomNameVisible(true);
        int hp=round==0?17:round==1?20:24;
        s.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);s.setHealth(hp);
        s.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1.5);
        if(round==0)s.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
        Vec3 at=point(0,(local?-1:1)*(riding?12:5));
        if(riding)at=ground.mountSpace(at,3,false);
        if(at==null)throw new IllegalStateException("No saddle space");
        battle.reposition(s,at,plan.yaw()+(local?0:180));
    }
    void start(int action,int key,Soldier challenger,Soldier opponent){
        red=opponent;blue=challenger;
        equip(red,false);
        if(watching){
            equip(blue,true);
            player.getInventory().clearContent();player.setGameMode(GameType.SPECTATOR);
        }else if(riding){
            charger=battle.steed(entry,true);
            charger.setYRot(yaw);charger.setYBodyRot(yaw);charger.setYHeadRot(yaw);
        }
        player.inventoryMenu.broadcastFullState();
        stands();
        receipt=c.tourney.begin(c,action,key);
    }
    private void cheer(int now,boolean all){
        for(int i=0;i<crowd.size();i++){
            var s=crowd.get(i);
            if(!s.isAlive())continue;
            if(s==judge)s.motion(Motion.SIGNAL);
            else if(all||(now/8+i)%3==0)s.voice(i%2==0?Motion.WAVE:Motion.GREET);
        }
        cheerAt=now+32;
    }
    private void ring(float pitch){
        ground.level.playSound(null,judge.blockPosition(),SoundEvents.BELL_BLOCK,SoundSource.BLOCKS,1f,pitch);
    }
    private void decide(boolean won,String reason,int now){
        if(stop>=0)return;
        stop=now;victory=won;decision=reason;
        ring(won?1.16f:.85f);cheer(now,true);
        for(var s:new Soldier[]{blue,red})if(s!=null){
            battle.disengage(s);battle.move(s,null,1);
            s.motion((s==red)==won?Motion.PONDER:Motion.SIGNAL);
        }
    }
    /** Compete to a yield rather than ever killing the villager or lord.
     * Return true if the hit was consumed by the referee. */
    boolean damage(LivingDamageEvent e){
        LivingEntity hurt=e.getEntity();
        boolean participant=hurt==red||hurt==player&&!watching||hurt==blue;
        if(!participant&&hurt!=player&&!(hurt instanceof Horse)&&!crowd.contains(hurt))return false;
        var who=e.getSource().getEntity();
        if(ready()&&participant&&((hurt==red&&who==(watching?blue:player))||(hurt!=red&&who==red))){
            if(e.getAmount()>0){
                if(e.getAmount()<hurt.getHealth()-1){
                    if(battle.time()>=cheerAt)cheer(battle.time(),false);
                    return false;
                }
                hurt.setHealth(1);
                decide(hurt==red,hurt==red?(watching?Tourney.band(0)+" 胜":"本轮胜出"):rival+" 胜",battle.time());
            }
        }
        e.setCanceled(true);return true;
    }
    boolean ready(){return bell>=0&&stop<0;}
    boolean done(){return stop>=0;}
    boolean won(){return victory;}
    int seconds(int now){return Math.max(0,(riding?120:90)-(bell<0?0:(now-bell)/20));}
    String title(){return c.sites.get(host).name+(watching?"观赛":"  "+Tourney.roundName(round));}
    String unit(){return done()?Tourney.STOP:watching?Tourney.WATCHING:!ready()?Tourney.STAGING:riding?Tourney.RIDE:Tourney.DUEL;}
    String opponent(){return guest>=0?rival:Tourney.band(c.tourney.opponent(c,host,round));}
    String hint(int now){
        if(done())return decision;
        if(bell<0)return riding&&!watching&&!player.isPassenger()?"准备上马，请持骑枪":now<60?"距开赛 "+Math.max(1,(79-now)/20)+" 秒":"等候骑手上马";
        if(watching)return Tourney.band(0)+" 对 "+rival;
        if(outside>0){
            int seconds=Math.max(1,(79-outside)/20);
            return riding&&!player.isPassenger()?seconds+" 秒内重新上马":riding?seconds+" 秒内骑回场内":seconds+" 秒内回到围栏内";
        }
        if(riding&&!player.isPassenger())return "请先上马，持枪直行蓄势";
        return riding?"持骑枪沿长边直行五格蓄势":"剑盾比试须在围栏内交手";
    }
    boolean guide(Soldier s,int now){
        if(!ready())return true;
        if(away(s.position(),.1)){
            if(now%5==0){battle.disengage(s);battle.move(s,centre,1.18);}
            return true;
        }
        return false;
    }
    boolean tick(int now){
        if(stop>=0)return now-stop>=28;
        if(watching&&player.distanceToSqr(centre)>24*24)player.connection.teleport(entry.x,entry.y,entry.z,yaw,0);
        if(now%12==0){
            LivingEntity follow=watching?blue:player;
            for(Soldier s:crowd){
                LivingEntity to=s.distanceToSqr(red)<s.distanceToSqr(follow)?red:follow;
                StreetLife.face(s,to.getX(),to.getZ());
            }
        }
        if(bell<0){
            if(riding&&charger!=null&&now>=5&&!player.isPassenger()&&battle.tracked(charger))
                player.startRiding(charger,true);
            if(now<60)return false;
            if(riding&&(!red.isPassenger()||!(watching?blue:player).isPassenger())){
                if(now<165)return false;
                forfeit=true;decide(false,"坐骑未到位，比试中止",now);return false;
            }
            bell=now;ring(1);cheer(now,true);
        }
        if(!watching){
            if(away(player.position(),.75)||riding&&!player.isPassenger())outside++;
            else outside=0;
            if(outside>=60){forfeit=true;decide(false,"离场判负",now);}
        }
        if(!red.isAlive()||watching&&!blue.isAlive()){
            forfeit=true;decide(false,"场次中止",now);
        }
        if(seconds(now)==0){
            forfeit=true;decide(false,"时限已到",now);
        }
        return false;
    }
    void settle(boolean left){
        if(receipt==null)return;
        c.tourney.settle(c,receipt,victory,left||forfeit,decision);
        receipt=null;
    }
    void cleanup(){
        if(receipt!=null)settle(true);
        if(watching&&player.getCamera()!=player)player.setCamera(player);
        for(Soldier s:crowd)s.discard();
        crowd.clear();scenery.clear();
    }
}
