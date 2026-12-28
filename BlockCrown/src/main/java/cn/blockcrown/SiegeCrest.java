package cn.blockcrown;

import cn.blockcrown.sim.GatePressure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Cut brass markers stand on the actual paving, never on the storey
 * above it. A display neither changes the terrain nor obstructs a charge. */
final class SiegeCrest {
    private static final DustParticleOptions GOLD=new DustParticleOptions(new Vector3f(1,.68f,.17f),1.12f);
    private static final DustParticleOptions OURS=new DustParticleOptions(new Vector3f(.36f,.8f,.66f),1.05f);
    private static final DustParticleOptions THEIRS=new DustParticleOptions(new Vector3f(.96f,.28f,.12f),1.05f);
    private final Siege wall;
    private final Vec3 centre;
    private final FieldMarks brass;
    private final Vec3[] edge=new Vec3[12];
    private int placed,progress;
    int marks;
    SiegeCrest(Siege wall,Vec3 at){
        this.wall=wall;centre=at;brass=new FieldMarks(wall.level);
    }
    private void stud(int i){
        int dx=(int)Math.round(6.8*Math.sin(i*Math.PI/6));
        int dz=(int)Math.round(6.8*Math.cos(i*Math.PI/6));
        var floor=wall.ground.exact(wall.x+dx,wall.z+14+dz,true);
        if(floor==null||!GatePressure.onCrest(dx,floor.y-centre.y,dz))return;
        var pos=BlockPos.containing(floor).below();
        if(!wall.level.getBlockState(pos).isCollisionShapeFullBlock(wall.level,pos))return;
        edge[i]=floor;marks++;
        boolean across=Math.abs(dz)>Math.abs(dx);
        brass.block(floor.add(0,.007,0),Blocks.GOLD_BLOCK,across?.85:.23,.026,across?.23:.85);
        if(dx==0||dz==0)brass.block(floor.add(0,.034,0),Blocks.CHISELED_POLISHED_BLACKSTONE,.2,.034,.2);
    }
    void tick(int attackers,int guards){
        // Install only on a breach, spreading display spawns over six ticks.
        for(int n=0;n<2&&placed<edge.length;n++)stud(placed++);
        if(++progress%14!=0||wall.hero.distanceToSqr(centre)>60*60)return;
        var colour=(attackers>0)==(guards>0)?GOLD:(guards>0)==wall.defending?OURS:THEIRS;
        for(int i=0;i<4;i++){
            var p=edge[(progress/14+3*i)%edge.length];
            if(p==null||wall.hero.getEyePosition().distanceToSqr(p)<4)continue;
            wall.level.sendParticles(wall.hero,colour,true,p.x,p.y+.17,p.z,2,.13,.07,.13,0);
        }
    }
    String status(int attackers,int guards){
        var p=wall.hero;
        return GatePressure.crest(wall.defending,wall.objective.percent(),attackers,guards,
            centre.x-p.getX(),centre.y-p.getY(),centre.z-p.getZ());
    }
    void clear(){brass.clear();marks=0;}
}
