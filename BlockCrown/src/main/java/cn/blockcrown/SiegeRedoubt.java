package cn.blockcrown;

import cn.blockcrown.sim.Entrenchment;
import cn.blockcrown.sim.Entrenchment.Line;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.List;

/** Last line in the gate street. Only a level row of known air with two
 * complete walkways on EACH side is eligible. A failed survey, obstruction
 * or broken assembly always falls back to the original open street. */
final class SiegeRedoubt {
    static final String SAVED="siegeBarrier";
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    final Entrenchment.Barrier bar=new Entrenchment.Barrier();
    private final Siege wall;
    private final ServerLevel level;
    private final FieldMarks iron,site;
    private final BlockPos.MutableBlockPos scan=new BlockPos.MutableBlockPos();
    private Line line;
    private LivingEntity builder;
    private Soldier cutter;
    private int next,deadline,impact,hand,checkRoad;
    private boolean signalled;
    private List<Soldier> men=List.of();
    int raised,broken,attacks,refused;
    SiegeRedoubt(Siege wall){
        this.wall=wall;level=wall.level;
        iron=new FieldMarks(level);site=new FieldMarks(level);
    }
    private void note(String text){wall.hero.displayClientMessage(Component.literal(text),true);}
    private int feet(int x,int z){
        if(!level.hasChunk(x>>4,z>>4))return Entrenchment.CLOSED;
        var col=wall.ground.atlas.column(x,z);
        if(col.flooded()||col.span())return Entrenchment.CLOSED;
        int y=col.floor()+1;
        scan.set(x,y-1,z);
        if(!level.getBlockState(scan).isCollisionShapeFullBlock(level,scan))return Entrenchment.CLOSED;
        for(int i=0;i<3;i++)if(!level.getBlockState(scan.set(x,y+i,z)).isAir())return Entrenchment.CLOSED;
        return y;
    }
    void deploy(List<Soldier> units){
        men=units;
        line=Entrenchment.choose(wall.x,wall.z,this::feet);
        if(line==null)return;
        if(wall.defending){
            site.guide(post().add(0,2.15,0),"内街拒马",1);
            site.timber(new Vec3(line.x()+.5,line.y(),line.z()+.5));
        }
    }
    Vec3 post(){
        return line==null?null:new Vec3(line.x()+.5,feetAt(line.x(),line.z()+2),line.z()+2.5);
    }
    Line layout(){return line;}
    private int feetAt(int x,int z){return wall.ground.atlas.column(x,z).floor()+1;}
    private boolean builderNear(LivingEntity actor){
        return actor.getZ()>line.z()+1.37&&actor.distanceToSqr(post())<6.76&&
                Math.abs(actor.getY()-line.y())<1.6&&
                wall.artillery.missiles.clear(actor.getEyePosition(),post().add(0,1.08,0));
    }
    boolean contains(BlockPos p){return p!=null&&line!=null&&bar.up()&&line.at(p.getX(),p.getY(),p.getZ());}
    private static BlockState material(int offset,int width){
        return Blocks.SPRUCE_FENCE.defaultBlockState().setValue(FenceBlock.EAST,offset<width)
                .setValue(FenceBlock.WEST,offset>-width);
    }
    static void recover(ServerLevel level,CompoundTag tag){
        if(!tag.contains(SAVED))return;
        long[] row=tag.getLongArray(SAVED);
        if(row.length!=3&&row.length!=5)return;
        int half=row.length/2;
        BlockPos mid=BlockPos.of(row[half]);
        boolean street=false;
        for(var t:Realm.PLACES)if(t.town()&&t.bx()==mid.getX()){
            int z=mid.getZ()-t.bz()+Realm.WALL;
            if(z>=6&&z<=10){street=true;break;}
        }
        if(!street||level.isOutsideBuildHeight(mid))return;
        for(int i=-half;i<=half;i++)if(mid.offset(i,0,0).asLong()!=row[half+i])return;
        for(int i=-half;i<=half;i++){
            BlockPos p=mid.offset(i,0,0);
            if(level.getBlockState(p)==material(i,half))level.setBlock(p,Blocks.AIR.defaultBlockState(),FLAGS);
        }
        tag.remove(SAVED);
    }
    private CompoundTag journal(){return wall.hero.getPersistentData().getCompound(Battle.BACKUP);}
    private void remove(){iron.clear();site.clear();recover(level,journal());}
    void clear(){remove();builder=null;cutter=null;}
    private boolean socketFree(){
        int length=line.wing();
        if(!wall.hero.getPersistentData().contains(Battle.BACKUP)||journal().contains(SAVED))return false;
        for(int i=-length-2;i<=length+2;i++){
            int previous=line.y();
            for(int k=-2;k<=2;k++){
                int y=feet(line.x()+i,line.z()+k);
                if(y==Entrenchment.CLOSED||Math.abs(y-line.y())>1||Math.abs(y-previous)>1||
                        k==0&&Math.abs(i)<=length&&y!=line.y())return false;
                previous=y;
            }
        }
        var body=new AABB(line.x()-length-.08,line.y(),line.z()-.13,
                line.x()+length+1.08,line.y()+1.85,line.z()+1.13);
        return level.getEntitiesOfClass(LivingEntity.class,body).isEmpty();
    }
    private void piece(double x,double y,double z,Block type,double width,double length,double angle){
        // Block displays supply the diagonal timber and its iron shoe. The
        // centre rail is a real fence, so neither rider nor missile can pass.
        // Strip pivots about its lower corner. Keep the centre of the heel
        // on the shaft axis even where the iron narrows to a point.
        var d=iron.strip(new Vec3(x,y+width*.5*Math.sin(angle),z+width*.5*(1-Math.cos(angle))),
                type,width,length,width);
        var n=d.saveWithoutId(new CompoundTag());
        var q=new ListTag();
        q.add(FloatTag.valueOf((float)Math.sin(angle*.5)));q.add(FloatTag.valueOf(0));
        q.add(FloatTag.valueOf(0));q.add(FloatTag.valueOf((float)Math.cos(angle*.5)));
        n.getCompound("transformation").put("left_rotation",q);
        d.load(n);
    }
    private void dress(){
        double z=line.z()+.5;
        iron.block(new Vec3(line.x()+.5,line.y()+.77,z),Blocks.STRIPPED_DARK_OAK_LOG,line.wing()*2+.96,.22,.24);
        for(int i=-line.wing();i<=line.wing();i++)for(int d:new int[]{-1,1}){
            double angle=d*.59,sin=Math.sin(angle),cos=Math.cos(angle);
            double px=line.x()+.5+i+d*.105,y=line.y()+.07;
            piece(px,y,z-.93*sin,Blocks.STRIPPED_SPRUCE_LOG,.176,1.82,angle);
            piece(px,y+1.82*cos,z+.89*sin,Blocks.POLISHED_DEEPSLATE,.15,.13,angle);
            piece(px,y+1.95*cos,z+1.02*sin,Blocks.POLISHED_DEEPSLATE,.09,.13,angle);
        }
    }
    private boolean place(){
        if(!socketFree())return false;
        int w=line.wing();
        long[] row=new long[w*2+1];
        for(int i=-w;i<=w;i++)row[i+w]=new BlockPos(line.x()+i,line.y(),line.z()).asLong();
        journal().putLongArray(SAVED,row);
        for(int i=-w;i<=w;i++){
            BlockPos p=BlockPos.of(row[i+w]);
            if(!level.getBlockState(p).isAir()||!level.setBlock(p,material(i,w),FLAGS)){
                remove();return false;
            }
        }
        return true;
    }
    private void completed(){
        site.clear();dress();raised++;
        level.playSound(null,BlockPos.containing(post()),SoundEvents.WOOD_PLACE,SoundSource.BLOCKS,1.7f,.57f);
        for(var s:men)if(s.isAlive()&&Math.abs(s.getZ()-line.z())<13)s.repath=0;
        note(wall.defending?"§f拒马已立，留守两翼":"§e内街拒马，可从两侧绕行或近前拆除");
    }
    private void stop(){
        if(builder==wall.hero)note("架设中断，木料未耗");
        bar.cancel();builder=null;next=wall.age+27;
    }
    private boolean valid(Soldier s){
        return wall.free(s)&&s.role!=2&&!s.parapet&&!s.captain()&&s.impactAt<0&&s.hurtTime==0&&
                !wall.ladders.carrier(s)&&!wall.artillery.operator(s)&&!wall.artillery.crewing(s)&&
                !wall.fires.working(s)&&!wall.detail.reserved(s);
    }
    private boolean physical(Soldier s){return valid(s)&&!wall.contested(s,men,3.65);}
    private void assign(){
        next=wall.age+24;
        if(wall.defending&&wall.hero.distanceToSqr(post())<25)return;
        double best=11*11;
        for(Soldier s:men)if(!wall.attacking(s)&&s.getZ()>line.z()+1&&valid(s)){
            double d=s.distanceToSqr(post());
            if(d<best&&!wall.contested(s,men,4)){builder=s;best=d;}
        }
        if(builder!=null){
            Soldier s=(Soldier)builder;
            wall.battle.disengage(s);s.repath=0;deadline=wall.age+138;
        }
    }
    private void work(){
        if(builder instanceof Soldier s){
            if(wall.age>deadline||!valid(s)||wall.age%5==0&&wall.contested(s,men,3.65)){
                stop();return;
            }
            if(!builderNear(s)){
                if(bar.building()){stop();return;}
                if(wall.age%5==0)wall.battle.move(s,post(),1.12);
                return;
            }
            if(!bar.building()){
                wall.battle.move(s,null,0);
                if(s.isUsingItem())s.stopUsingItem();
                s.getLookControl().setLookAt(line.x()+.5,line.y()+.75,line.z()+.5,50,40);
                s.motion(Motion.CRAFT);bar.start(wall.age);
            }
        }else if(!builderNear(builder)||builder.hurtTime>0||builder.isUsingItem()){
            stop();return;
        }
        if(bar.progress(wall.age)<100)return;
        if(bar.finish(wall.age,place()))completed();
        else{
            refused++;
            if(builder==wall.hero)note("架设区有人或受阻，清空后重试");
        }
        next=wall.age+39;builder=null;
    }
    private boolean nearRail(LivingEntity e){
        double cx=Math.max(line.x()-line.wing()+.5,Math.min(line.x()+line.wing()+.5,e.getX()));
        var to=new Vec3(cx,line.y()+.72,line.z()+.5);
        if(e.distanceToSqr(to)>13||Math.abs(e.getY()-line.y())>1.65)return false;
        var hit=level.clip(new ClipContext(e.getEyePosition(),to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,e));
        return hit.getType()==HitResult.Type.MISS||contains(hit.getBlockPos());
    }
    boolean hit(int amount){
        if(line==null||!bar.up())return false;
        attacks++;
        boolean brokenNow=bar.hit(amount);
        level.playSound(null,new BlockPos(line.x(),line.y(),line.z()),brokenNow?SoundEvents.WOOD_BREAK:
                SoundEvents.AXE_STRIP,SoundSource.BLOCKS,1.54f,.74f);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.SPRUCE_PLANKS.defaultBlockState()),
                line.x()+.5,line.y()+.86,line.z()+.5,brokenNow?50:14,line.wing()*.66,.4,.26,.045);
        if(brokenNow){
            broken++;remove();cutter=null;
            note("§f拒马已毁，门内通路打开");
        }
        return true;
    }
    private void strike(){
        if(cutter!=null){
            if(wall.age<impact)return;
            if(physical(cutter)&&nearRail(cutter)){
                cutter.swing(InteractionHand.MAIN_HAND,true);
                hit(14);
            }
            cutter=null;next=wall.age+24;return;
        }
        if(wall.age<next)return;
        next=wall.age+10;
        for(Soldier s:men)if(wall.attacking(s)&&valid(s)&&nearRail(s)&&!wall.contested(s,men,3.6)){
            cutter=s;impact=wall.age+10;
            wall.battle.disengage(s);wall.battle.move(s,null,0);
            if(s.isUsingItem())s.stopUsingItem();
            s.getLookControl().setLookAt(line.x()+.5,line.y()+.8,line.z()+.5,42,35);s.motion(Motion.CHOP);
            return;
        }
    }
    boolean press(){
        if(line==null)return false;
        if(wall.defending&&bar.available()&&builderNear(wall.hero)){
            if(bar.building()){note(builder==wall.hero?"正在架设":"守军正在架设");return true;}
            if(bar.start(wall.age)){
                builder=wall.hero;wall.hero.swing(InteractionHand.MAIN_HAND,true);
            }
            return true;
        }
        if(!wall.defending&&bar.up()&&nearRail(wall.hero)){
            if(wall.age>=hand){
                hand=wall.age+15;wall.hero.swing(InteractionHand.MAIN_HAND,true);
                hit(wall.hero.getMainHandItem().getItem() instanceof AxeItem?26:14);
            }
            return true;
        }
        return false;
    }
    int progress(){return builder==wall.hero?bar.progress(wall.age):-1;}
    String status(){
        if(line==null)return null;
        if(wall.defending&&bar.available()&&builderNear(wall.hero)){
            if(bar.building())return (builder==wall.hero?"架设拒马":"守军架设拒马")+"，进度 "+bar.progress(wall.age)+"%";
            return "内街，R 立拒马，留两侧通行";
        }
        if(!wall.defending&&bar.up()&&nearRail(wall.hero))return "拒马耐久 "+bar.health()+"/52。R 拆毁或从两翼绕行";
        return null;
    }
    boolean guide(Soldier s){return s==builder||s==cutter;}
    /** Preserve the existing objective and navigation. Give advancing troops
     * a side of the obstacle to pass only when their route crosses the rail. */
    Vec3 bypass(Soldier s,Vec3 goal){
        if(!bar.up()||goal==null||s.parapet||Math.abs(s.getY()-line.y())>3)return goal;
        double from=s.getZ()-line.z()-.5,to=goal.z-line.z()-.5;
        if(from*to>=0||Math.abs(from)>6.5||Math.abs(s.getX()-line.x())>line.wing()+3.5)return goal;
        int flank=to>0?wall.tactics.gap(s):0;
        int x=flank!=0?line.x()+flank:line.bypass(s.file,s.getX());
        int z=line.z()+(to>0?2:-2);
        return new Vec3(x+.5,feetAt(x,z),z+.5);
    }
    void tick(){
        if(line==null)return;
        if(wall.opened&&!signalled){
            site.clear();signalled=true;
        }
        if(bar.available()){
            if(builder!=null)work();
            else if(wall.age>=next&&(wall.opened||wall.hits()*5<=wall.max*3))assign();
            return;
        }
        if(!bar.up())return;
        if(wall.age>=checkRoad){
            checkRoad=wall.age+40;
            // A newly obstructed bypass must never turn the street into a lock.
            for(int d:new int[]{-1,1})for(int k=1;k<=2;k++){
                int x=line.x()+d*(line.wing()+k);
                if(feet(x,line.z())==Entrenchment.CLOSED){hit(bar.health());return;}
            }
        }
        if(wall.opened)strike();
    }
}
