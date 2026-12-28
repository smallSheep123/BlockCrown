package cn.blockcrown;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;
import static net.minecraft.world.level.block.Blocks.*;

/** The same little bivouac is visible on approach and in combat. Its
 * components are attached to existing ground, never written to chunks. */
final class RaidCamp {
    private final FieldGround ground;
    private final FieldMarks marks;
    private final List<SiegeCart> models=new ArrayList<>(4);
    private final List<Vec3> sites=new ArrayList<>(6);
    private final List<Vec3> stools=new ArrayList<>(6);
    private final List<Soldier> people;
    private static final int[][] RING={{-2,0},{1,2},{-1,-2},{-2,2},{2,-1},{0,3},{-3,-1},{2,2},{1,-2},{-2,-2}};
    private final boolean loaded;
    private final int x,z;
    Vec3 horn,wagon,fire;
    SiegeCart rack;
    RaidCamp(FieldGround ground,int x,int z,List<Soldier> people,boolean preview){
        this.ground=ground;this.x=x;this.z=z;this.people=people;
        marks=new FieldMarks(ground.level);loaded=preview;
    }
    private boolean room(Vec3 p,int width,int length){
        for(Vec3 prior:sites)if(Math.abs(p.x-prior.x)<2.15+width&&Math.abs(p.z-prior.z)<2.15+length)return false;
        for(Soldier s:people)if(Math.abs(s.getX()-p.x)<width+1.09&&Math.abs(s.getZ()-p.z)<length+1.09)return false;
        int bx=(int)Math.floor(p.x),bz=(int)Math.floor(p.z);
        for(int i=-width;i<=width;i++)for(int j=-length;j<=length;j++){
            if(i==0&&j==0)continue;
            Vec3 q=ground.exact(bx+i,bz+j,loaded);
            if(q==null||q.y!=p.y)return false;
        }
        return true;
    }
    private Vec3 pad(int ox,int oz,int width,int length,int search){
        for(int ring=0;ring<=search;ring++)for(int i=-ring;i<=ring;i++)for(int j=-ring;j<=ring;j++){
            if(Math.max(Math.abs(i),Math.abs(j))!=ring)continue;
            int u=ox+i,v=oz+j;
            // Leave the centre and its access lane clear, including the
            // viewer's exact approach at z - 6 when inspecting a party.
            if(Math.abs(u)<=width+1&&Math.abs(v)<=length+2||Math.abs(u)<=width+1&&v<=-5)continue;
            Vec3 p=ground.exact(x+u,z+v,loaded);
            if(p==null||!room(p,width,length))continue;
            sites.add(p);return p;
        }
        return null;
    }
    private SiegeCart piece(int type,Vec3 p,float yaw){
        SiegeCart model=BlockCrown.RAM.get().create(ground.level);
        if(model==null)return null;
        model.setInvulnerable(true);model.cargo(type);model.addTag(Battle.MOUNT);
        model.moveTo(p.x,p.y,p.z,yaw,0);
        if(!ground.level.addFreshEntity(model))return null;
        models.add(model);
        return model;
    }
    boolean install(){
        // Pick all indispensable pads before spawning anything. Old worlds
        // with a blocking roof or a cut bank keep the normal field battle.
        horn=pad(2,-1,0,0,2);
        if(horn==null)return false;
        wagon=pad(5,1,1,1,3);
        if(wagon==null)wagon=pad(-5,1,1,1,3);
        if(wagon==null)return false;
        fire=pad(-3,-1,0,0,3);
        if(fire==null)return false;
        rack=piece(SiegeCart.HORN,horn,0);
        if(rack==null||piece(SiegeCart.SACKS,wagon,180)==null){clear();return false;}
        rack.stones(1);
        marks.block(fire,CAMPFIRE,1,1,1);
        int tents=0;
        for(int side:new int[]{-1,1}){
            Vec3 tent=pad(side*5,5,1,1,2);
            if(tent==null)tent=pad(side*6,-5,1,1,2);
            if(tent!=null&&piece(SiegeCart.CANVAS,tent,side*90)!=null)tents++;
        }
        if(tents==0){
            Vec3 supplies=pad(-4,4,0,0,2);
            if(supplies!=null)marks.timber(supplies);
        }
        return true;
    }
    void smoke(int now){
        if(fire==null)return;
        if(now%8==4)ground.level.sendParticles(ParticleTypes.FLAME,fire.x,fire.y+.41,fire.z,1,.16,.03,.16,.008);
        if(now%12==0)ground.level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,fire.x,fire.y+.67,fire.z,1,.07,.11,.07,.009);
        if(now%56==0)ground.level.playSound(null,BlockPos.containing(fire),SoundEvents.CAMPFIRE_CRACKLE,SoundSource.BLOCKS,.57f,1f);
    }
    /** Lay a rough circle round the hearth, with free access to the
     * signal post and the middle path. Never sit on the cart or a cliff. */
    Vec3 seat(int index){
        for(int i=0;i<RING.length;i++){
            int[] d=RING[(index+i)%RING.length];
            Vec3 at=ground.exact((int)Math.floor(fire.x)+d[0],(int)Math.floor(fire.z)+d[1],loaded);
            if(at==null||Math.abs(at.y-fire.y)>1||Math.abs(at.x-x-.5)<1.4&&at.z<z+2.5)continue;
            boolean safe=true;
            for(Vec3 q:sites)if(q!=fire&&Math.abs(q.x-at.x)<2.1&&Math.abs(q.z-at.z)<2.1){safe=false;break;}
            if(!safe)continue;
            for(Vec3 q:stools)if(q.distanceToSqr(at)<2.45){safe=false;break;}
            if(!safe)continue;
            for(Soldier other:people)if(other.distanceToSqr(at)<2.45){safe=false;break;}
            if(!safe)continue;
            marks.block(at,SPRUCE_PLANKS,.86,.43,.75);stools.add(at);
            return at;
        }
        return null;
    }
    float facing(Vec3 at){
        return (float)Math.toDegrees(Math.atan2(at.x-fire.x,fire.z-at.z));
    }
    void point(Vec3 p,String name,int time){
        marks.guide(p==null?null:p.add(0,2.37,0),name,time);
    }
    boolean close(ServerPlayer p){
        if(rack==null||!rack.isAlive()||p.distanceToSqr(horn)>11.56||p.isPassenger())return false;
        return ground.level.clip(new ClipContext(p.getEyePosition(),horn.add(0,1,0),
            ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getType()==HitResult.Type.MISS;
    }
    void clear(){
        marks.clear();
        for(var model:models)model.discard();
        models.clear();sites.clear();stools.clear();
    }
}
