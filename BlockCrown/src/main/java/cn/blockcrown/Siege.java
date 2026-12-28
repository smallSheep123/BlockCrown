package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.GateControl;
import cn.blockcrown.sim.GatePressure;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.SiegeCalls;
import cn.blockcrown.sim.SiegeLayout;
import cn.blockcrown.sim.SiegeTrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Temporary shutters fill only known air in the four reserved passages. The changed positions
 * travel in the same emergency backup as the player's inventory, including on reconnect.
 */
final class Siege {
    final Battle battle;
    final ServerPlayer hero;
    final FieldGround ground;
    final ServerLevel level;
    final int x,z,y,max,initial;
    final boolean defending;
    boolean engine;
    final SiegeLadders ladders;
    final SiegeArtillery artillery;
    final SiegeDetail detail;
    final SiegeFires fires;
    final SiegeRedoubt redoubt;
    final SiegeGallery gallery;
    final SiegeAxes axes;
    final SiegeCrest crest;
    final SiegeTactics tactics;
    final SiegeRoute route;
    final SiegeStairs stairs;
    private final SiegeCalls calls;
    final SiegeVoiceField voices;
    final String place;
    private final GateShutters shutters;
    private final List<BlockPos> door;
    SiegeCart cart;
    static final int RAM_HULL=105;
    int age,ramHull=RAM_HULL;
    private int battered;
    private int hits,cooldown,crew,delay;
    private double travel;
    boolean opened;
    final GateControl objective=new GateControl();
    private int inSquare,holding;
    private final Vec3 rally;
    Siege(Battle battle,ServerPlayer hero,FieldGround ground,Campaign c){
        this.battle=battle;this.hero=hero;this.ground=ground;level=ground.level;
        int home=c.defence();
        defending=home>=0;
        int id=defending?home:c.parties.get(c.encounter).origin;
        var site=c.sites.get(id);place=site.name;
        x=Realm.PLACES[id].bx();z=Realm.PLACES[id].bz()-Realm.WALL;
        y=ground.atlas.column(x,z).floor()+1;
        initial=site.wall;max=hits=52+initial+site.work*18;
        shutters=new GateShutters(ground,hero,id,initial);door=shutters.door;
        rally=new Vec3(x+.5,ground.atlas.column(x,z+14).floor()+1,z+14.5);
        engine=defending||c.domain.ram==2;
        int enemy=c.opposition();
        var train=c.domain.siegeTrain;
        ladders=new SiegeLadders(this,defending?enemy>=10:train.has(SiegeTrain.LADDERS));
        artillery=new SiegeArtillery(this,c,id,enemy);
        detail=new SiegeDetail(this,train,id);
        fires=new SiegeFires(this);
        redoubt=new SiegeRedoubt(this);
        tactics=new SiegeTactics(this);
        gallery=new SiegeGallery(this);
        axes=new SiegeAxes(this);
        crest=new SiegeCrest(this,rally);
        route=new SiegeRoute(this);
        stairs=new SiegeStairs(this);
        calls=new SiegeCalls(c,defending,id);
        voices=new SiegeVoiceField(this,c,id);
    }
    private boolean port;
    private void refresh(){
        int condition=SiegeLayout.condition(initial,hits,max);
        for(var p:door)if(p.getZ()==z){
            int dx=p.getX()-x,dy=p.getY()-y;
            boolean covered=SiegeLayout.board(condition,dx,dy)&&!(port&&SiegeLayout.port(dx,dy));
            shutters.board(p,dy,dx==0,covered);
        }
    }
    boolean port(){return port&&!opened;}
    boolean port(boolean open){
        if(opened||port==open)return false;
        if(open){
            // Unknown blocks in an older passage belong to the world.
            for(int dx=-2;dx<0;dx++)for(int dz=-1;dz<=1;dz++){
                BlockPos at=new BlockPos(x+dx,y,z+dz);
                var floor=at.below();
                if(!level.hasChunkAt(at)||!level.getBlockState(floor).isFaceSturdy(level,floor,net.minecraft.core.Direction.UP))return false;
                for(int dy=0;dy<(dz==0?3:2);dy++){
                    var p=at.above(dy);
                    var state=level.getBlockState(p);
                    if(!state.getFluidState().isEmpty())return false;
                    if(dz==0){
                        if(!door.contains(p)||!state.isAir()&&!GateShutters.timber(state.getBlock()))return false;
                    }else if(!state.getCollisionShape(level,p).isEmpty())return false;
                }
            }
        }else{
            var aperture=new net.minecraft.world.phys.AABB(x-2,y,z,x,y+3,z+1);
            if(!level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,aperture).isEmpty())return false;
        }
        port=open;refresh();
        level.playSound(null,new BlockPos(x-1,y+1,z),open?SoundEvents.FENCE_GATE_OPEN:SoundEvents.FENCE_GATE_CLOSE,
                SoundSource.BLOCKS,1.8f,.67f);
        return true;
    }
    void reinforce(){
        if(opened)return;
        hits=Math.min(max,hits+42);refresh();
        level.playSound(null,new BlockPos(x,y+1,z),SoundEvents.ANVIL_USE,SoundSource.BLOCKS,.9f,.81f);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.OAK_PLANKS.defaultBlockState()),
                x+.5,y+2,z-.16,22,1.4,.6,.23,.034);
    }
    void deploy(){
        shutters.close(true);
        if(engine){
            cart=BlockCrown.RAM.get().create(level);
            placeCart();
            level.addFreshEntity(cart);
        }
    }
    void staff(List<Soldier> men){
        artillery.deploy(men);
        if(defending)calls.issued(stones(),artillery.pots.left());
        detail.deploy(men);
        ladders.deploy(men);
        redoubt.deploy(men);
        gallery.deploy();
    }
    boolean guides(Soldier s){
        return axes.working(s)||gallery.working(s)||fires.working(s)||redoubt.guide(s)||artillery.crewing(s)||
            detail.guide(s)||stairs.guide(s)||ladders.guides(s)||gallery.scatter.guide(s)||artillery.missiles.oil.guide(s);
    }
    boolean free(Soldier s){
        int order=battle.fieldOrder(s);
        return s.isAlive()&&!s.isNoAi()&&!s.isPassenger()&&(order==0||order==5)&&!battle.intercepting(s);
    }
    boolean contested(Soldier s,List<Soldier> men,double radius){
        double sq=radius*radius;
        var probe=battle.probe;
        if(probe!=null)probe.nearby++;
        if(!s.friendly()&&hero.distanceToSqr(s)<sq&&s.hasLineOfSight(hero))return true;
        for(Soldier other:men){
            if(probe!=null)probe.checked++;
            if(other.friendly()!=s.friendly()&&other.isAlive()&&s.distanceToSqr(other)<sq&&s.hasLineOfSight(other))return true;
        }
        return false;
    }
    double cartZ(){return z-23.5+travel;}
    private void placeCart(){
        double cz=cartZ();
        int b=(int)Math.floor(cz);
        double h=ground.atlas.column(x,b).floor()+1;
        double dy=ground.atlas.column(x,b+1).floor()+1-h;
        cart.moveTo(x+.5,h+dy*(cz-b),cz,0,0);
    }
    boolean pushing(){return !opened&&engine&&travel<20.45;}
    Vec3 attackPoint(int lane){
        double offset=pushing()?2.2:1.09;
        double lateral=Math.floorMod(lane,2)==0?-offset:offset;
        int row=Math.floorMod(lane,8)/2;
        double stop=pushing()?cartZ()+2.4-row:opened?z+8.5:z-cn.blockcrown.sim.GatePressure.setback(lane);
        int tx=(int)Math.floor(x+.5+lateral);
        return new Vec3(x+.5+lateral,ground.atlas.column(tx,(int)Math.floor(stop)).floor()+1,stop);
    }
    boolean attacking(Soldier soldier){return soldier.friendly()!=defending;}
    boolean sheltered(Soldier s){
        // A defender who descends for a sortie can be intercepted on foot.
        return defending&&!opened&&!s.parapet&&s.role!=2&&!detail.postern.sameSide(s,hero);
    }
    int hits(){return hits;}
    int damageToWall(){return Math.min(40,(max-hits)*28/max+battered);}
    void masonry(){battered=Math.min(12,battered+3);}
    void strikeRam(int amount){
        if(cart==null||!engine)return;
        ramHull=Math.max(0,ramHull-amount);
        cooldown=Math.max(0,cooldown)+12;
        if(ramHull>0)return;
        level.playSound(null,cart.blockPosition(),SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR,SoundSource.BLOCKS,1.6f,.62f);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.SPRUCE_PLANKS.defaultBlockState()),
                cart.getX(),cart.getY()+1.45,cart.getZ(),70,.97,.68,1.44,.13);
        cart.discard();cart=null;engine=false;cooldown=15;
        hero.displayClientMessage(Component.literal(defending?"§6敌方撞车已毁":"§c撞车已毁，改为徒步攻门"),true);
    }
    Vec3 square(int lane){
        int u=Math.floorMod(lane,5)-2,v=Math.floorMod(lane/5,5)-2;
        return new Vec3(x+u+.5,ground.atlas.column(x+u,z+14+v).floor()+1,z+14.5+v);
    }
    private boolean onSquare(Vec3 p){
        return GatePressure.onCrest(rally.x-p.x,rally.y-p.y,rally.z-p.z);
    }
    private void hold(List<Soldier> men){
        int attack=0,guard=0;
        for(var man:men)if(man.isAlive()&&onSquare(man.position())){
            if(attacking(man))attack++;else guard++;
        }
        if(onSquare(hero.position())){if(defending)guard++;else attack++;}
        objective.step(true,attack,guard);inSquare=attack;holding=guard;
        crest.tick(attack,guard);
    }
    boolean dropping(net.minecraft.world.damagesource.DamageSource source){return gallery.dropping(source);}
    private int stones(){
        int stones=0;
        for(var gun:artillery.guns)if(gun.own()&&gun.intact())stones+=gun.ammo.left();
        return stones;
    }
    private void equipment(List<Soldier> men){
        if(opened||!calls.due(age)||!voices.script.ready(age)||gallery.deferCall())return;
        int alive=0;
        for(var unit:men)if(unit.friendly()&&!unit.watchman&&unit.isAlive()){
            int id=unit.comrade();
            if(id>=0)alive|=1<<id;
        }
        var call=calls.take(age,cart!=null&&cart.isAlive(),stones(),ladders.waiting(),artillery.pots.left(),alive);
        // System chat preserves the tactical action bar and equipment prompts.
        if(call!=null)voices.equipment(call);
    }
    void tick(List<Soldier> men) {
        age++;
        artillery.tick();
        fires.tick();
        gallery.tick();
        equipment(men);
        voices.watch();
        detail.tick();
        ladders.tick();
        stairs.tick();
        redoubt.tick();
        axes.tick();
        tactics.tick(men);
        if(opened){hold(men);return;}
        if(!shutters.complete()&&delay%10==0)shutters.close(true);
        if(++delay<20)return;
        if(cart==null||fires.stalled(cart))return;
        boolean team=pushing()&&detail.plan==SiegeTrain.PUSH;
        if(team)crew=detail.drivers();
        else{
            double aim=pushing()?cartZ():z;
            crew=0;
            for(Soldier s:men)if(attacking(s)&&free(s)&&!artillery.crewing(s)&&
                Math.abs(s.getY()-(pushing()?cart.getY():y))<4.8&&Math.abs(s.getX()-x-.5)<4.9&&Math.abs(s.getZ()-aim)<(pushing()?5.5:4))crew++;
            if(!defending&&hero.distanceToSqr(x+.5,pushing()?cart.getY():y,aim)<43)crew+=2;
        }
        if(crew==0)return;
        if(pushing()){
            if(cooldown>0){cooldown--;return;}
            travel=Math.min(20.45,travel+(team?detail.pace():.061+Math.min(4,crew)*.018));
            placeCart();
            if(delay%16==0)level.playSound(null,cart.blockPosition(),SoundEvents.WOOD_STEP,SoundSource.BLOCKS,.86f,.54f);
        }else if(--cooldown<=0){
            cooldown=41;
            level.broadcastEntityEvent(cart,(byte)52);
            damage(46);
        }
    }
    void bash(){
        if(gallery.handsFull()||axes.winding()||ladders.latch.handsFull())return;
        if(hero.isShiftKeyDown()&&artillery.throwPot())return;
        if(fires.press()||redoubt.press())return;
        if(ladders.latch.press()||detail.press()||ladders.press()||artillery.press())return;
        if(defending)gallery.press();else axes.press(null);
    }
    boolean atDoor(BlockPos target){
        return !opened&&target!=null&&target.getZ()==z&&Math.abs(target.getX()-x)<=3&&
            target.getY()>=y&&target.getY()<y+7&&door.contains(target)&&GateShutters.timber(level.getBlockState(target).getBlock());
    }
    void damage(int amount){damage(amount,new BlockPos(x,y+1,z));}
    void damage(int amount,BlockPos pos){
        if(opened)return;
        hits=Math.max(0,hits-amount);
        level.playSound(null,pos,hits==0?SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR:SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR,
            SoundSource.BLOCKS,1.15f,engine?.73f:1.16f);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.SPRUCE_PLANKS.defaultBlockState()),
            pos.getX()+.5,pos.getY()+.4,z-.15,hits==0?90:19,1,.81,.33,.14);
        if(hits==0)unbar();
        else refresh();
    }
    void unbar(){
        if(opened)return;
        opened=true;
        axes.clear();
        ladders.latch.clear();
        if(cart!=null){cart.discard();cart=null;}
        shutters.clear();
        hero.displayClientMessage(Component.literal(defending?"§c北门失守，§f下城夺回金色地徽":"§6城门已开，§f占住金色地徽 12 秒，或消灭守军"),true);
    }
    int progress(){
        int turn=ladders.latch.progress();
        if(turn>=0)return turn;
        int extinguish=fires.progress();
        if(extinguish>=0)return extinguish;
        if(redoubt.progress()>=0)return redoubt.progress();
        int job=detail.progress();
        int rock=gallery.progress();
        if(rock>=0)return rock;
        if(job>=0)return job;
        int g=artillery.gauge();
        if(g>=0)return g;
        if(opened)return objective.percent();
        if(pushing())return (int)(100*travel/20.45);
        return 100*hits/max;
    }
    String status(){
        if(gallery.danger())return gallery.status();
        if(ladders.latch.handsFull())return ladders.latch.status();
        if(gallery.handsFull()||!(hero.isShiftKeyDown()&&artillery.pots.left()>0)){
            String fire=fires.status();
            if(fire!=null)return fire;
            String street=redoubt.status();
            if(street!=null)return street;
            String work=gallery.status();
            if(work!=null)return work;
            work=ladders.latch.status();
            if(work!=null)return work;
            work=detail.status();
            if(work!=null)return work;
            work=ladders.status();
            if(work!=null)return work;
        }
        String detail=artillery.status();
        if(detail!=null)return detail;
        if(opened)return crest.status(inSquare,holding);
        detail=axes.status();
        if(detail!=null)return detail;
        detail=ladders.reminder();
        if(detail!=null)return detail;
        detail=artillery.reminder();
        if(detail!=null)return detail;
        if(defending){
            String aim=pushing()?"撞车距门 "+(int)Math.ceil(20.45-travel)+" 格":"北门耐久 "+hits+"/"+max;
            return !gallery.available()?aim:aim+(gallery.rack.left()==0?"。木廊落石已尽":"。木廊余石 "+gallery.rack.left()+" 块");
        }
        if(pushing())return "护送撞车，距门 "+(int)Math.ceil(20.45-travel)+" 格"+(crew==0?"，请靠近车身":"");
        return "城门耐久 "+hits+"/"+max+(engine?"，正在撞击":"，靠近北门");
    }
    void cleanup(){
        stairs.clear();
        tactics.clear();
        axes.clear();crest.clear();
        gallery.clear();
        artillery.clear();
        detail.clear();
        ladders.clear();
        redoubt.clear();
        if(cart!=null){cart.discard();cart=null;}
        restore(level,hero.getPersistentData().getCompound(Battle.BACKUP));
        door.clear();
    }
    static void restore(ServerLevel level,CompoundTag t){
        if(level==null||level.dimension()!=Battle.DIM)return;
        SiegeLadders.restore(level,t);
        SiegeRedoubt.recover(level,t);
        GateShutters.restore(level,t);
    }
}
