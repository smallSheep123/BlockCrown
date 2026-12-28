package cn.blockcrown;

import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.LadderDrill;
import cn.blockcrown.sim.SiegeLayout;
import cn.blockcrown.sim.SiegeLayout.Ladder;
import cn.blockcrown.sim.SiegeTrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** One portable ladder per flank. No part of a permanent wall is removed.
 * Feet, rungs, landing and the route through the gatehouse are physical.
 * The two squads use the same positions, lever and finite equipment as the player. */
final class SiegeLadders {
    static final String SAVED="siegeLadders";
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    private final Siege wall;
    private final ServerLevel level;
    private final boolean enabled;
    private final FieldMarks gate;
    private final Vec3 winch;
    private List<Soldier> men=List.of();
    private final List<Run> runs=new ArrayList<>(2);
    private final List<Soldier> support=new ArrayList<>(2);
    private Run wing;
    final SiegeWinch latch;
    private int nextUse;
    private boolean marked;
    int raised,broken,relays,landed,responders,dislodged,recruits;
    SiegeLadders(Siege wall,boolean enabled){
        this.wall=wall;this.enabled=enabled;level=wall.level;
        winch=new Vec3(wall.x+.5,wall.y+Citadel.WALK,wall.z-.45);
        gate=new FieldMarks(level);
        latch=new SiegeWinch(wall,winch);
    }

    private static BlockPos post(Ladder p,int y){return new BlockPos(p.x(),y,p.z()-4);}
    private static BlockPos rung(Ladder p,int y){return new BlockPos(p.x(),y,p.z()-5);}
    private static BlockPos bridge(Ladder p){return new BlockPos(p.x(),p.deck(),p.z()-3);}
    private boolean empty(Ladder p){
        for(var gun:wall.artillery.guns)if(!gun.outside&&Math.abs(gun.rig.getBlockX()-p.x())<4)return false;
        for(int y=p.support();y<=p.deck()+2;y++)if(!level.getBlockState(post(p,y)).isAir())return false;
        for(int y=p.foot();y<=p.deck()+2;y++)if(!level.getBlockState(rung(p,y)).isAir())return false;
        BlockPos link=bridge(p);
        for(int y=0;y<3;y++)if(!level.getBlockState(link.above(y)).isAir())return false;
        for(BlockPos base:new BlockPos[]{post(p,p.support()-1),rung(p,p.foot()-1),link.south()})
            if(!level.getBlockState(base).isCollisionShapeFullBlock(level,base))return false;
        for(int d=-2;d<=0;d++)for(int dy=1;dy<=2;dy++){
            var a=new BlockPos(p.x(),p.deck()+dy,p.z()+d);
            if(!level.getBlockState(a).getCollisionShape(level,a).isEmpty())return false;
        }
        return true;
    }
    void deploy(List<Soldier> units){
        if(!enabled)return;
        men=units;
        int available=0;
        for(Soldier s:men)if(canCarry(s))available++;
        int priority=wall.detail.plan==SiegeTrain.EAST?1:wall.detail.plan==SiegeTrain.WEST?-1:0;
        for(int direction:priority==1?new int[]{1,-1}:new int[]{-1,1}){
            var p=SiegeLayout.ladder(wall.ground.atlas,wall.x,wall.z,direction,this::empty);
            if(p==null)continue;
            var run=new Run(p,direction);
            runs.add(run);
            // Do not pull the last infantrymen away from the ram and the gate.
            if(direction==priority){
                wing=run;
                run.assign();
                var post=wall.ground.nearest(p.x(),wall.z-27,3,false);
                if(post!=null){
                    wall.hero.connection.teleport(post.x,post.y,post.z,0,0);
                    if(run.carrier!=null){
                        wall.battle.reposition(run.carrier,wall.ground.required(p.x(),wall.z-23),0);
                        available--;
                    }
                    for(var unit:men)if(available>1&&canCarry(unit)&&!unit.auxiliary){
                        int x=p.x()+(support.isEmpty()?2:-2);
                        var line=wall.ground.exact(x,wall.z-25,false);
                        if(line==null)continue;
                        support.add(unit);available--;
                        wall.battle.reposition(unit,line,0);
                        if(support.size()==2)break;
                    }
                }
            }else if(LadderDrill.volunteer(available,wall.engine,false)){
                run.assign();
                if(run.carrier!=null)available--;
            }
        }
    }
    private boolean canCarry(Soldier s){
        if(!wall.attacking(s)||!wall.free(s)||s.role==2||s.captain()||s.inside||s.parapet||
                wall.artillery.operator(s)||wall.artillery.crewing(s)||wall.battle.signalled(s)||
                wall.detail.reserved(s)||wall.axes.working(s)||wall.fires.working(s)||support.contains(s))return false;
        for(Run run:runs)if(run.carrier==s)return false;
        return true;
    }
    private void save(){
        var tag=wall.hero.getPersistentData().getCompound(Battle.BACKUP);
        long[] placed=runs.stream().flatMap(r->r.parts.stream()).mapToLong(BlockPos::asLong).toArray();
        if(placed.length==0)tag.remove(SAVED);else tag.putLongArray(SAVED,placed);
    }
    private static void remove(ServerLevel level,BlockPos p){
        var state=level.getBlockState(p);
        if(state.is(Blocks.LADDER)||state.is(Blocks.STRIPPED_SPRUCE_LOG)||state.is(Blocks.STRIPPED_DARK_OAK_LOG)||state.is(Blocks.DARK_OAK_PLANKS))
            level.setBlock(p,Blocks.AIR.defaultBlockState(),FLAGS);
    }
    static void restore(ServerLevel level,CompoundTag tag){
        if(level==null||level.dimension()!=Battle.DIM||!tag.contains(SAVED))return;
        long[] placed=tag.getLongArray(SAVED);
        // Two ladders, each at most 20 rungs, 21 beams and one landing.
        if(placed.length>84)return;
        for(int i=placed.length-1;i>=0;i--)remove(level,BlockPos.of(placed[i]));
        tag.remove(SAVED);
    }
    void clear(){
        latch.clear();
        for(var r:runs){r.release();r.sign.clear();}
        gate.clear();
    }
    void tick(){
        if(enabled)for(var r:runs)r.tick();
        if(enabled&&marked)latch.tick();
        if(marked&&wall.opened){gate.clear();marked=false;}
    }
    boolean guides(Soldier s){
        if(!enabled)return false;
        if(latch.guide(s))return true;
        for(int i=0;i<runs.size();i++){
            Run r=runs.get(i);
            if(s==r.carrier)return r.guide();
            if(s==r.sentry)return r.cover();
            if(s.parapet&&wall.attacking(s)){
                for(int n=0;n<r.top.size();n++){
                    var man=r.top.get(n);
                    if(s==man.s)return man.guide();
                }
            }
        }
        if(supporting(s)&&wall.free(s)&&wall.age>wall.battle.readyAt(s)&&
                s.impactAt<0&&!wall.contested(s,men,5.6)){
            if((wall.age+s.file)%5==0){
                int x=wing.p.x()+(support.get(0)==s?2:-2),z=wall.z-8;
                wall.battle.move(s,new Vec3(x+.5,wall.ground.atlas.column(x,z).floor()+1,z+.5),1.1);
            }
            return true;
        }
        return false;
    }
    boolean cutting(Soldier s){
        for(var run:runs)if(run.cutter==s&&wall.age<run.cutUntil)return true;
        return false;
    }
    private boolean supporting(Soldier s){
        return wing!=null&&!wall.opened&&(!wing.spent||wing.up)&&wing.stage<3&&wall.age<335&&support.contains(s);
    }
    boolean detailed(Soldier s){
        return carrier(s)||cutting(s)||supporting(s);
    }
    boolean carrier(Soldier s){
        if(latch.working(s)||wall.stairs.moving(s))return true;
        for(int i=0;i<runs.size();i++){
            Run r=runs.get(i);
            if(r.carrier==s||r.sentry==s)return true;
        }
        return false;
    }
    boolean waiting(){for(var r:runs)if(r.ready())return true;return false;}
    /** The full stone block beyond the single bridging plank is outside the
     * three formation rows. Standing on it survives removal of the ladder. */
    boolean stoneLip(Vec3 at){
        if(at.z<wall.z-2||at.z>=wall.z-1)return false;
        for(var r:runs)if(at.x>=r.p.x()&&at.x<r.p.x()+1&&Math.abs(at.y-r.p.deck()-1)<.06){
            var base=bridge(r.p).south();
            return level.getBlockState(base).isCollisionShapeFullBlock(level,base)&&
                level.getBlockState(base.above()).getCollisionShape(level,base.above()).isEmpty()&&
                level.getBlockState(base.above(2)).getCollisionShape(level,base.above(2)).isEmpty();
        }
        return false;
    }
    Run flank(int dir){
        for(var r:runs)if(r.dir==dir)return r;
        return null;
    }
    boolean contains(BlockPos pos){
        for(var r:runs)if(r.up&&r.parts.contains(pos))return true;
        return false;
    }
    /** Only a direct hit on temporary timber can knock a ladder away. */
    boolean hit(BlockPos pos){
        for(var r:runs)if(r.up&&r.parts.contains(pos)){r.cut(2);return true;}
        return false;
    }
    /** A real hit on exposed timber uses the same cadence as pushing
     * from the wall. Never treat a permanent beam as a breakable block. */
    boolean chop(BlockPos target){
        if(!enabled||wall.opened||!wall.defending||!contains(target))return false;
        var hero=wall.hero;
        if(wall.age<nextUse)return true;
        if(!(hero.pick(4.5,1,false) instanceof BlockHitResult hit)||hit.getType()!=HitResult.Type.BLOCK||
           !hit.getBlockPos().equals(target))return false;
        for(var r:runs)if(r.up&&r.parts.contains(target)){
            push(r);return true;
        }
        return false;
    }
    private void push(Run r){
        if(wall.age<nextUse)return;
        if(r.supportingDefender()){
            wall.hero.displayClientMessage(Component.literal("§6先让守军退回垛口"),true);
            return;
        }
        nextUse=wall.age+16;
        wall.hero.swing(InteractionHand.MAIN_HAND,true);r.cut(1);
    }
    Vec3 exposed(){
        for(var r:runs)if(r.up)return new Vec3(r.p.x()+.5,r.p.deck()+.6,r.p.z()-3.5);
        return null;
    }
    Vec3 control(){return winch;}
    void markLever(){
        if(marked)return;
        marked=true;
        latch.install(gate);
        if(!wall.defending)gate.guide(winch.add(0,2.51,.29),"北门闩",1);
    }
    boolean atWinch(LivingEntity who){
        return marked&&who.distanceToSqr(winch)<5.3&&Math.abs(who.getY()-winch.y)<1.4&&latch.seesHandle(who);
    }
    boolean press(){
        if(!enabled||wall.opened)return false;
        var hero=wall.hero;
        for(var r:runs){
            if(wall.defending&&r.up&&r.canPush(hero)){push(r);return true;}
            if(!wall.defending&&r.ready()&&r.atBase(hero)){
                if(wall.age>=nextUse){
                    if(r.raise())hero.swing(InteractionHand.MAIN_HAND,true);
                    else hero.displayClientMessage(Component.literal("梯脚被挡，让开靠墙一侧"),true);
                    nextUse=wall.age+12;
                }
                return true;
            }
        }
        return false;
    }
    String status(){
        if(!enabled||wall.opened)return null;
        var hero=wall.hero;
        for(var r:runs){
            if(wall.defending&&r.up&&r.atLip(hero)&&r.bears(hero))return r.side()+"，退回垛口再推梯";
            if(wall.defending&&r.up&&r.canPush(hero))return r.side()+"，R 推梯。已推 "+(2-r.strength) +"/2 次";
            if(!wall.defending&&r.ready()&&r.atBase(hero))return r.side()+"，R 架起云梯";
            if(!wall.defending&&r.up&&Math.abs(hero.getX()-r.p.x()-.5)<2.3&&Math.abs(hero.getZ()-wall.z+4)<4.5)
                return "贴梯前行，登上城墙后前往门楼";
        }
        if(!wall.defending&&marked&&hero.getY()>wall.y+9)return "沿墙进入北门楼，R 开闩";
        return null;
    }
    /** Background rotation follows local interactions so a far-away ladder
     * never hides the player's actual shot, ignition or crank. */
    String reminder(){
        if(!enabled||wall.opened||runs.isEmpty())return null;
        int beat=wall.age%220;
        if(beat<90||beat>=126&&beat<180||beat>=208)return null;
        var west=flank(-1);var east=flank(1);
        if(wall.defending){
            boolean l=west!=null&&west.up,r=east!=null&&east.up;
            if(!l&&!r)return null;
            return (l&&r?"两翼":l?"西墙":"东墙")+"有敌梯，梯顶 R 推倒";
        }
        if(beat>=126)return null;
        if(waiting()){
            boolean l=west!=null&&west.ready(),r=east!=null&&east.ready();
            return (l&&r?"两翼":l?"西墙":"东墙")+"有云梯，靠近后 R 架梯";
        }
        return (west!=null&&west.up||east!=null&&east.up)?"沿云梯登墙，门楼 R 开闩":null;
    }

    final class Run {
        final Ladder p;
        final int dir;
        final Vec3 foot,approach;
        final FieldMarks sign=new FieldMarks(level);
        final List<BlockPos> parts=new ArrayList<>();
        final List<Runner> top=new ArrayList<>(3);
        Soldier sentry,cutter;
        int guardAfter,guardUntil,replacements,relayAt,recruitAt,departAt,arrivals;
        Soldier carrier;
        private Soldier previous;
        private final LadderDrill.Grip grip=new LadderDrill.Grip();
        boolean up,spent;
        int strength=2,stage,start,halt,cutAfter,cutUntil,attempts;
        Run(Ladder p,int dir){
            this.p=p;this.dir=dir;
            foot=new Vec3(p.x()+.5,p.foot(),p.z()-5.55);
            int wz=wall.z-24;
            approach=new Vec3(foot.x,wall.ground.atlas.column(p.x(),wz).floor()+1,wz+.5);
            int at=wall.ground.atlas.column(p.x(),p.z()-7).floor()+1;
            Vec3 pack=new Vec3(foot.x,at+.05,p.z()-6.5);
            for(int k:new int[]{-1,1})sign.block(pack.add(0,0,k*.31),Blocks.STRIPPED_SPRUCE_LOG,2.46,.15,.16);
            for(int k=-2;k<=2;k++)sign.block(pack.add(k*.48,.13,0),Blocks.OAK_PLANKS,.12,.12,.8);
            if(!wall.defending)sign.guide(pack.add(0,1.85,0),side()+"云梯",1);
        }
        String side(){return dir<0?"西墙":"东墙";}
        boolean ready(){return !spent&&!up;}
        boolean atBase(Entity e){return e.distanceToSqr(foot)<10.89&&Math.abs(e.getY()-foot.y)<2.1;}
        boolean atLip(Entity e){
            return Math.abs(e.getX()-p.x()-.5)<2.8&&Math.abs(e.getZ()-p.z()+2)<2.95&&Math.abs(e.getY()-p.deck())<2.4;
        }
        boolean bears(Entity e){
            return LadderDrill.onTimber(e.getX()-foot.x,e.getZ()-p.z()+4.5,
                    e.getY()-p.deck()-1,p.deck()+1-p.foot());
        }
        boolean supportingDefender(){
            if(wall.defending&&bears(wall.hero))return true;
            for(Soldier s:men)if(s.isAlive()&&!wall.attacking(s)&&bears(s))return true;
            return false;
        }
        boolean canPush(LivingEntity who){
            return atLip(who)&&wall.artillery.missiles.clear(who.getEyePosition(),
                    new Vec3(p.x()+.5,p.deck()+1.19,p.z()-2.5));
        }
        void assign(){
            recruitAt=wall.age+35;
            int free=0;
            double best=Double.MAX_VALUE;
            Soldier choice=null;
            for(Soldier s:men)if(canCarry(s)&&(this!=wing||wall.battle.commands(s))){
                free++;
                if(s.impactAt>=0||s.hurtTime>0||s==previous&&wall.age<departAt)continue;
                double d=s.distanceToSqr(approach);
                if(d<best){best=d;choice=s;}
            }
            if(choice==null||!LadderDrill.volunteer(free,wall.engine,this==wing)||
                    wall.age>0&&wall.contested(choice,men,3.5))return;
            if(attempts++>0)recruits++;
            carrier=choice;
            stage=choice.getZ()>p.z()-20?1:0;
            halt=0;start=wall.age;choice.repath=0;
        }
        boolean raise(){
            if(!ready()||!empty(p)||!wall.hero.getPersistentData().contains(Battle.BACKUP))return false;
            var postBox=new AABB(p.x(),p.support(),p.z()-4,p.x()+1,p.deck()+1,p.z()-3);
            if(!level.getEntitiesOfClass(LivingEntity.class,postBox).isEmpty())return false;
            for(int y=p.support();y<=p.deck();y++)parts.add(post(p,y));
            parts.add(bridge(p));
            for(int y=p.foot();y<=p.deck();y++)parts.add(rung(p,y));
            // Journal all coordinates before the first write, rungs last for reverse removal.
            save();
            var timber=Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState();
            var ladder=Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING,Direction.NORTH);
            for(BlockPos at:parts){
                var block=at.getZ()==p.z()-5?ladder:at.getZ()==p.z()-4?timber:Blocks.DARK_OAK_PLANKS.defaultBlockState();
                if(!level.setBlock(at,block,FLAGS)){lower();return false;}
            }
            raised++;up=true;spent=true;cutAfter=wall.age+84;
            sign.clear();
            // Edge rails and the two iron shoes hook over the coping. Their
            // faces stay just outside the vanilla ladder's climbing column.
            for(int edge:new int[]{-1,1}){
                var base=new Vec3(p.x()+.5+edge*.495,p.foot(),p.z()-4.09);
                sign.block(base,Blocks.STRIPPED_SPRUCE_LOG,.105,p.deck()-p.foot()+1,.19);
                sign.block(base.add(0,p.deck()-p.foot()+.86,.99),Blocks.POLISHED_DEEPSLATE,.18,.18,2.24);
                sign.block(base.add(0,-.01,0),Blocks.DEEPSLATE_TILES,.165,.42,.23);
            }
            if(wall.defending)sign.guide(new Vec3(foot.x,p.deck()+2.55,p.z()-3.6),side()+"敌梯",1);
            markLever();
            level.playSound(null,BlockPos.containing(foot),SoundEvents.WOOD_PLACE,SoundSource.BLOCKS,1.9f,.62f);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.SPRUCE_PLANKS.defaultBlockState()),
                    foot.x,foot.y+1,foot.z,20,.46,.67,.4,.065);
            if(wall.defending)wall.hero.displayClientMessage(Component.literal("§c"+side()+"敌军已架梯"),true);
            return true;
        }
        private void lower(){
            release();
            if(up)sign.clear();
            for(int i=parts.size()-1;i>=0;i--)remove(level,parts.get(i));
            parts.clear();up=false;save();
        }
        void cut(int damage){
            if(!up)return;
            strength-=damage;
            level.playSound(null,bridge(p),SoundEvents.WOOD_BREAK,SoundSource.BLOCKS,1.45f,.65f);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.OAK_PLANKS.defaultBlockState()),
                    foot.x,p.deck()+.4,p.z()-3.4,25,.55,.34,.44,.1);
            if(strength>0)return;
            abandon();
            lower();broken++;sentry=null;
            wall.hero.displayClientMessage(Component.literal((wall.defending?"§6":"§c")+side()+"云梯已倒"),true);
        }
        void tick(){
            if(carrier!=null&&!carrier.isAlive())abandon();
            if(wall.opened){
                if(ready())sign.clear();
                else if(up&&wall.defending)sign.guide(null,"",1);
                sentry=null;top.clear();
                if(stage!=2&&carrier!=null)abandon();
                return;
            }
            if(up&&wall.age%12==(dir<0?0:6)){
                if(carrier==null&&wall.age>=relayAt&&replacements<LadderDrill.RELAYS)relieve();
                if(sentry!=null&&(!wall.free(sentry)||!sentry.parapet||wall.battle.signalled(sentry)||wall.age>guardUntil)){
                    if(wall.age<=guardUntil)guardAfter=wall.age+8;
                    sentry=null;
                }
                if(sentry==null&&wall.age>=guardAfter)defend();
            }
            if(wing==this&&carrier==null&&ready()&&wall.age%14==0&&wall.age<290){
                for(int i=support.size()-1;i>=0;i--){
                    var next=support.get(i);
                    if(!wall.free(next))continue;
                    carrier=support.remove(i);stage=1;halt=0;start=wall.age;
                    break;
                }
            }
            if(carrier==null&&ready()&&attempts<LadderDrill.RECRUIT&&wall.age>=recruitAt&&
                    wall.age<420&&wall.age%14==(dir<0?0:7))assign();
            if(up&&wall.age>=cutAfter&&wall.age%16==0){
                for(Soldier guard:men)if(!wall.attacking(guard)&&guard.parapet&&wall.free(guard)&&
                        guard.hurtTime==0&&guard.impactAt<0&&!wall.artillery.operator(guard)&&!wall.battle.signalled(guard)&&
                        canPush(guard)&&!supportingDefender()&&!wall.contested(guard,men,4)){
                    wall.battle.disengage(guard);guard.getNavigation().stop();
                    guard.getLookControl().setLookAt(foot.x,p.deck()+1,p.z()-2.5,80,65);
                    cutter=guard;cutUntil=wall.age+Motion.duration(Motion.CHOP);
                    guard.motion(Motion.CHOP);guard.swing(InteractionHand.MAIN_HAND,true);
                    cutAfter=wall.age+74;cut(1);break;
                }
            }
        }
        /** Only one person occupies the rungs. At most two living volunteers
         * can follow a fallen scout or a man already on the walk. Retain the
         * ram's original escort and a reserve at the gate. */
        private void relieve(){
            relayAt=wall.age+40;
            Soldier choice=null;
            if(this==wing)for(var s:support)if(wall.free(s)&&!s.parapet&&!s.inside&&
                    s.impactAt<0&&!wall.artillery.crewing(s)&&!wall.contested(s,men,3.5)){
                choice=s;break;
            }
            if(choice!=null)support.remove(choice);
            else{
                int available=0;double best=32*32;
                for(Soldier s:men)if(canCarry(s)&&(this!=wing||wall.battle.commands(s))){
                    available++;
                    double d=s.distanceToSqr(foot);
                    if(d>=best||s.impactAt>=0||s.hurtTime>0||s==previous&&wall.age<departAt)continue;
                    best=d;choice=s;
                }
                if(!LadderDrill.volunteer(available,wall.engine,false)||choice==null||wall.contested(choice,men,3.5))return;
            }
            carrier=choice;start=wall.age;stage=1;halt=0;
            wall.battle.disengage(choice);choice.repath=0;
            replacements++;relays++;
        }
        /** One real sentry per threatened flank. No transfer of a fighter
         * through a floor or a door. Never drag a crew off its weapon. */
        private void defend(){
            guardAfter=wall.age+60;
            double best=23*23;
            for(Soldier s:men){
                if(wall.attacking(s)||!s.parapet||!wall.free(s)||carrier(s)||s.impactAt>=0||
                        wall.artillery.operator(s)||wall.artillery.crewing(s)||wall.battle.signalled(s)||dir*(s.getX()-wall.x)<0)continue;
                double d=s.distanceToSqr(p.x()+.5,p.deck()+1,p.z()-.5);
                if(d>=best||wall.contested(s,men,4))continue;
                best=d;sentry=s;
            }
            if(sentry!=null){
                wall.battle.disengage(sentry);sentry.repath=0;
                guardUntil=wall.age+198;guardAfter=guardUntil+56;responders++;
                wall.voices.guard(sentry,dir);
            }
        }
        boolean cover(){
            Soldier s=sentry;
            if(!up||!wall.free(s)||!s.parapet||s.impactAt>=0||s.hurtTime>0||wall.battle.signalled(s))return false;
            if(atLip(s)&&canPush(s))return false;
            if(wall.age<=wall.battle.readyAt(s))return false;
            if(!wall.battle.decisionSlot(s,wall.battle.readyAt(s)))return true;
            if(wall.contested(s,men,4))return false;
            wall.battle.disengage(s);
            wall.battle.move(s,walk(Math.abs(p.x()-wall.x)),1.10);
            return true;
        }
        final class Runner {
            final Soldier s;
            final int deadline=wall.age+272;
            int lane=3;
            Runner(Soldier soldier){s=soldier;}
            boolean guide(){
                if(!wall.free(s)||wall.opened||wall.age>deadline||s.getY()<wall.y+7){
                    if(s.getY()<wall.y+7)s.parapet=false;
                    top.remove(this);return false;
                }
                if(s.impactAt>=0||s.hurtTime>0||wall.battle.signalled(s))return false;
                if(!wall.battle.decisionSlot(s,wall.battle.readyAt(s)))return true;
                if(wall.contested(s,men,3.5))return false;
                wall.battle.disengage(s);
                if(atWinch(s)){
                    wall.battle.move(s,null,0);s.getLookControl().setLookAt(winch.x,winch.y+1,winch.z,36,36);
                    latch.turn(s);
                }else{
                    var goal=switch(lane){
                        case 3->walk(Math.abs(p.x()-wall.x));
                        case 4->walk(17);
                        case 5->walk(11);
                        case 6->walk(4);
                        default->walk(0);
                    };
                    if(lane<7&&s.distanceToSqr(goal)<4.2){lane++;s.repath=0;}
                    else wall.battle.move(s,goal,1.04);
                }
                return true;
            }
        }
        private boolean expired(int limit){return wall.age-start>limit;}
        private void release(){
            if(carrier!=null&&(carrier.gesture()==Motion.CLIMB||stage==1&&halt>0&&carrier.gesture()==Motion.CRAFT))
                carrier.motion(Motion.CALM);
        }
        private void abandon(){
            if(carrier==null)return;
            release();
            if(stage==2)dislodged++;
            carrier.repath=0;
            previous=carrier;departAt=wall.age+48;carrier=null;
            recruitAt=relayAt=wall.age+6;
        }
        private void next(){
            stage++;halt=0;start=wall.age;carrier.repath=0;
            if(stage==2)grip.enter(start);
        }
        private Vec3 walk(int lane){
            int x=wall.x+dir*lane;
            int y=(lane<=16?wall.y:wall.ground.atlas.column(x,wall.z).bed()+1)+Citadel.WALK;
            return new Vec3(x+.5,y,wall.z+.5);
        }
        boolean guide(){
            Soldier s=carrier;
            if(s==null||!s.isAlive())return false;
            if(wall.age<=wall.battle.readyAt(s))return false;
            // Once under way finish the climb before accepting an order. A
            // severed ladder removes support and vanilla falling takes over.
            if(stage!=2&&(!wall.free(s)||wall.battle.signalled(s))){abandon();return false;}
            if(stage!=2&&wall.contested(s,men,3.5))return false;
            if(stage==2?!up:expired(272)){abandon();return false;}
            wall.battle.disengage(s);
            if(stage==2){
                double dx=foot.x-s.getX(),dz=p.z()-4.5-s.getZ();
                var at=s.blockPosition();
                boolean contact=at.getX()==p.x()&&at.getZ()==p.z()-5&&at.getY()>=p.foot()&&at.getY()<=p.deck()&&
                        level.getBlockState(at).is(Blocks.LADDER)&&s.onClimbable();
                var move=grip.step(wall.age,dx,-dz,s.getY()-p.deck()-1,contact);
                if(move==LadderDrill.Move.DROP){abandon();return false;}
                s.getNavigation().stop();s.setYRot(0);s.setYBodyRot(0);s.setYHeadRot(0);
                if(move==LadderDrill.Move.CROSS||move==LadderDrill.Move.LANDED){
                    release();
                    double rise=s.getZ()<p.z()-4.02&&s.getY()<p.deck()+1.10?.10:s.getDeltaMovement().y;
                    s.setDeltaMovement(dx*.15,rise,.16);
                    if(move==LadderDrill.Move.LANDED){
                        s.parapet=true;s.station=walk(Math.abs(p.x()-wall.x));s.repath=0;
                        if(!wall.opened)top.add(new Runner(s));
                        stage=3;carrier=null;arrivals++;landed++;relayAt=wall.age+10;
                        wall.voices.crest(s);
                    }
                }else{
                    // The leading approach is by foot. Apply a climb impulse
                    // only while actually touching one of the placed rungs.
                    boolean on=move==LadderDrill.Move.CLIMB;
                    if(on&&s.gesture()!=Motion.CLIMB){
                        if(s.isUsingItem())s.stopUsingItem();
                        s.motion(Motion.CLIMB);
                    }else if(!on)release();
                    s.setDeltaMovement(Math.min(.13,Math.max(-.13,dx*.42)),on?.215:s.getDeltaMovement().y,
                            on?.045:Math.max(-.14,Math.min(.14,dz*.48)));
                }
                return true;
            }
            if((wall.age+s.file)%4!=0)return true;
            if(stage==0){
                if(s.distanceToSqr(approach)<8||s.getZ()>p.z()-20)next();
                else wall.battle.move(s,approach,1.15);
            }else if(stage==1){
                if(s.distanceToSqr(foot)>2.8){wall.battle.move(s,foot,1.08);return true;}
                wall.battle.move(s,null,0);
                if(!up){
                    if(halt==0)s.motion(Motion.CRAFT);
                    halt+=4;
                    if(halt<32||!raise())return true;
                }
                if(!wall.defending&&wall.hero.getY()<p.foot()+3.2&&
                        wall.hero.distanceToSqr(p.x()+.5,wall.hero.getY(),p.z()-4.5)<1.25)return true;
                next();
            }
            return true;
        }
    }
}
