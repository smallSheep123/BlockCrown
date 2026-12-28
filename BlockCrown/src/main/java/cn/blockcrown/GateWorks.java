package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import static net.minecraft.world.level.block.Blocks.*;

/** Only the nearest gate is dressed. The off-duty watch and mounted visitors
 * retain the whole road. Display entities never replace the generated arch. */
final class GateWorks {
    private final FieldGround ground;
    private final FieldMarks marks;
    private int site=-1,gx,gy,gz,ux,uz,grade;
    GateWorks(FieldGround g){ground=g;marks=new FieldMarks(g.level);}
    void clear(){
        if(site>=0)marks.clear();
        site=-1;
    }
    private BlockPos at(int across,int out,int up){
        return new BlockPos(gx+ux*out+uz*across,gy+up,gz+uz*out-ux*across);
    }
    private void trim(Block type,double across,double out,double up,double width,double depth,double height){
        double x=gx+.5+ux*out+uz*across,z=gz+.5+uz*out-ux*across;
        marks.block(new Vec3(x,gy+up,z),type,ux==0?width:depth,height,ux==0?depth:width);
    }
    private void rubble(int side){
        // The lantern pedestal stands in the next row, one block farther out.
        var pos=at(4*side,5,0);
        if(!ground.level.getBlockState(pos).isAir()||
                !ground.level.getBlockState(pos.below()).isCollisionShapeFullBlock(ground.level,pos.below()))return;
        trim(CRACKED_STONE_BRICKS,side*4.06,4.85,0,.72,.62,.42);
        trim(ANDESITE,side*3.52,5.22,0,.43,.45,.24);
        trim(COBBLESTONE,side*3.12,4.86,0,.25,.25,.16);
    }
    private void scaffold(){
        for(int i=3;i<=4;i++){
            var pos=at(i,5,0);
            if(!ground.level.getBlockState(pos.below()).isCollisionShapeFullBlock(ground.level,pos.below()))return;
            for(int h=0;h<6;h++)if(!ground.level.getBlockState(pos.above(h)).isAir())return;
        }
        for(double a:new double[]{3.04,4.36}){
            trim(STRIPPED_SPRUCE_LOG,a,4.94,0,.17,.18,5.82);
            trim(DARK_OAK_PLANKS,a,4.94,.11,.24,.26,.31);
        }
        for(double h:new double[]{2.28,4.76}){
            trim(DARK_OAK_LOG,3.7,5.04,h,1.74,.18,.17);
            trim(SPRUCE_PLANKS,3.7,5.03,h+.17,1.94,.93,.13);
        }
        trim(BARREL,4.02,5.06,2.59,.54,.52,.68);
    }
    void refresh(Campaign c,int id,ServerPlayer hero){
        if(id<0||!c.sites.get(id).town){clear();return;}
        int wall=c.sites.get(id).wall;
        boolean work=c.domain.siegeTrain.workSite()==id;
        if(wall>=100&&!work){clear();return;}
        var town=Realm.PLACES[id];
        int dx=hero.getBlockX()-town.bx(),dz=hero.getBlockZ()-town.bz();
        boolean front=Math.abs(dx)<=Math.abs(dz);
        int sx=front?0:Integer.signum(dx),sz=front?Integer.signum(dz):0;
        dx-=sx*Realm.WALL;dz-=sz*Realm.WALL;
        if(dx*dx+dz*dz>56*56){clear();return;}
        int damage=(wall<35?4:wall<60?3:wall<85?2:1)+(work?8:0);
        if(site==id&&grade==damage&&ux==sx&&uz==sz)return;
        clear();
        ux=sx;uz=sz;gx=town.bx()+ux*Realm.WALL;gz=town.bz()+uz*Realm.WALL;
        for(int x:new int[]{gx-6,gx+6})for(int z:new int[]{gz-6,gz+6})
            if(!ground.level.hasChunk(x>>4,z>>4))return;
        gy=ground.atlas.column(gx,gz).bed()+1;
        // Check both supports before dressing an old generation of the town.
        for(int side:new int[]{-1,1})if(!ground.level.getBlockState(at(side*4,4,1)).is(POLISHED_ANDESITE))return;
        site=id;grade=damage;
        trim(CRACKED_STONE_BRICKS,-4,4.535,2,.99,.105,1);
        trim(CRACKED_STONE_BRICKS,-3.94,4.535,3,.83,.105,.63);
        trim(CRACKED_STONE_BRICKS,-3.98,-4.53,2,.88,.1,.92);
        if(wall<85){
            rubble(-1);
            trim(SPRUCE_PLANKS,-4,4.66,1.83,.82,.16,.25);
            trim(STRIPPED_DARK_OAK_LOG,-4.14,4.78,1.36,.2,.16,3.07);
            trim(DARK_OAK_PLANKS,-4,4.65,3.85,.9,.15,.25);
        }
        if(wall<60){
            trim(CRACKED_STONE_BRICKS,4,4.54,3,1,.12,1);
            trim(CRACKED_STONE_BRICKS,4,4.54,4,.87,.12,.83);
            trim(ANDESITE,4,-4.54,3,.97,.11,.82);
            if(!work)rubble(1);
        }
        if(wall<35){
            trim(STRIPPED_SPRUCE_LOG,.02,4.64,8.24,8.81,.31,.37);
            for(double x:new double[]{-3,0,3})trim(POLISHED_DEEPSLATE,x,4.65,8.19,.27,.37,.48);
        }
        if(work)scaffold();
    }
}
