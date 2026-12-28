package cn.blockcrown;

import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static net.minecraft.world.level.block.Blocks.*;

/** Use the existing house and its surveyed floor, including old generated chunks.
 * u runs south/north along the facade, v from the doorstep towards the rear.
 * A booth never clears terrain or inserts a collision block. */
final class ErrandHouse {
    final FieldGround ground;
    final FieldMarks props;
    final Realm.Home home;
    final int x,z,y;
    final boolean pass;
    ErrandHouse(ChapterScene.Context ctx){
        ground=ctx.ground();props=ctx.marks();
        int id=ctx.c().mission.site;
        pass=id==24;
        var p=Realm.PLACES[id];
        home=Realm.homes(ground.atlas,p,Realm.quarters(ground.atlas,id),1).stream()
            .filter(a->!a.cottage()&&a.x()==(pass?27:22)&&a.z()==(pass?-26:23)).findFirst().orElseThrow();
        if(home.turned()||home.depth()!=1||home.eave()!=4)throw new IllegalStateException("Changed chapter home");
        x=p.bx()+home.doorX();z=p.bz()+home.doorZ();y=home.floor();
    }
    FieldPlan entrance(){
        return pass?new FieldPlan(x-4,z+11,0,-1,1,false):new FieldPlan(x-9,z,1,0,1,false);
    }
    Vec3 fixed(double u,double v){return new Vec3(x+v+.5,y,z+u+.5);}
    int depth(Vec3 p){return (int)Math.floor(p.x)-x;}
    int side(Vec3 p){return (int)Math.floor(p.z)-z;}
    boolean inside(Vec3 p){
        return Math.abs(side(p))<4&&depth(p)>1&&depth(p)<9&&Math.abs(p.y-y)<3;
    }
    private Vec3 feet(int u,int v){
        int a=x+v,b=z+u;
        var level=ground.level;
        // Check the actual walking surface. In particular lookup of the atlas
        // surface alone would put a visitor on the roof of a terraced house.
        int base=v>=1&&v<=9&&Math.abs(u)<=4?y:ground.atlas.column(a,b).floor()+1;
        for(int i=0;i<=6;i++){
            int floor=base+((i&1)!=0?(i+1)/2:-i/2);
            var pos=new BlockPos(a,floor,b);
            var at=level.getBlockState(pos.below());
            if(!at.isFaceSturdy(level,pos.below(),net.minecraft.core.Direction.UP)||
                !level.getFluidState(pos).isEmpty())continue;
            var box=new AABB(a+.18,floor+.001,b+.18,a+.82,floor+1.9,b+.82);
            if(level.getBlockCollisions(null,box).iterator().hasNext())continue;
            return new Vec3(a+.5,floor,b+.5);
        }
        return null;
    }
    Vec3 at(int u,int v){
        boolean indoor=Math.abs(u)<4&&v>1&&v<9;
        for(int r=0;r<=3;r++)for(int i=-r;i<=r;i++)for(int j=-r;j<=r;j++){
            if(Math.abs(i)+Math.abs(j)!=r)continue;
            int d=v+j,s=u+i;
            if((d>1&&d<9&&Math.abs(s)<4)!=indoor)continue;
            if(indoor&&(d==5&&s==0||d==8&&Math.abs(s)==2))continue;
            Vec3 p=feet(s,d);
            if(p!=null)return p;
        }
        if(indoor)throw new IllegalStateException("Missing ground inside "+x+","+z);
        return ground.required(x+v,z+u);
    }
    void table(Vec3 p,double length){
        props.block(p.add(0,.77,0),DARK_OAK_PLANKS,1.02,.16,length);
        for(int a:new int[]{-1,1})for(int b:new int[]{-1,1})
            props.block(p.add(.36*a,0,b*(length/2-.16)),STRIPPED_DARK_OAK_LOG,.14,.8,.14);
    }
    void ledger(Vec3 p,Block cover){
        props.block(p,cover,.63,.11,.46);
        props.block(p.add(-.022,.018,0),BONE_BLOCK,.62,.07,.42);
        props.block(p.add(0,.112,0),GOLD_BLOCK,.07,.012,.46);
    }
    void key(Vec3 p){
        props.block(p,GOLD_BLOCK,.12,.07,.14);
        props.block(p.add(-.18,0,0),GOLD_BLOCK,.30,.06,.048);
        props.block(p.add(-.29,0,.05),GOLD_BLOCK,.06,.06,.1);
    }
    void seat(Vec3 p){
        props.block(p.add(0,.325,0),SPRUCE_PLANKS,.62,.115,.63);
        props.block(p,STRIPPED_SPRUCE_LOG,.27,.35,.28);
    }
    void bags(Vec3 feet){
        for(int i=0;i<4;i++){
            Vec3 pile=feet.add((i%2==0?-.04:.04),i*.61,0);
            props.block(pile,PACKED_MUD,.96,.57,1.22);
            props.block(pile.add(0,.06,0),BROWN_WOOL,.975,.46,.11);
            props.block(pile.add(0,.52,0),HAY_BLOCK,.84,.09,.92);
        }
        props.block(feet.add(-.48,1.37,-.09),RED_TERRACOTTA,.08,.14,.16);
    }
    void grate(Vec3 p){
        for(int i=-2;i<=2;i++)props.block(p.add(0,1,.22*i),IRON_BARS,.10,.91,.09);
        for(int i=0;i<2;i++)props.block(p.add(0,.92+.92*i,0),DARK_OAK_PLANKS,.15,.1,1.1);
    }
    void ruins(Vec3 cross,Vec3 trough,Vec3 gate){
        for(int k:new int[]{-1,1}){
            Vec3 post=cross.add(0,0,k*1.65);
            props.block(post,COBBLED_DEEPSLATE,.54,.64,.6);
            props.block(post.add(0,.64,0),DARK_OAK_LOG,.39,k>0?2.07:2.84,.42);
            props.block(post.add(0,k>0?2.56:3.40,0),BLACKSTONE,.43,.23,.42);
        }
        for(int n=0;n<13;n++){
            double t=n/12.;
            props.block(cross.add(0,3.53-t*.87,3.75*t-1.87),n==11?STRIPPED_BIRCH_LOG:COAL_BLOCK,.49,.42,.33);
        }
        props.block(trough,SPRUCE_PLANKS,.82,.43,2.24);
        for(int sign:new int[]{-1,1}){
            props.block(trough.add(.38*sign,.41,0),DARK_OAK_PLANKS,.16,.32,2.26);
            props.block(trough.add(0,.42,sign*1.045),DARK_OAK_PLANKS,.76,.33,.15);
            props.block(trough.add(0,.74,sign*.48),BROWN_CONCRETE,.07,.065,.64);
            props.block(trough.add(.28,.73,sign*.48),BROWN_TERRACOTTA,.54,.08,.08);
            props.block(gate.add(0,0,sign*.96),DARK_OAK_LOG,.38,2.96,.42);
        }
        props.block(gate.add(0,2.8,0),BLACKSTONE,.38,.34,2.6);
        props.block(gate,SPRUCE_PLANKS,.11,2.8,1.64);
        props.block(gate.add(-.14,1.15,0),DARK_OAK_LOG,.20,.22,2.32);
        props.block(gate.add(-.03,.60,1.44),STRIPPED_BIRCH_LOG,.22,.075,.70);
        props.block(gate.add(-.14,.49,1.66),RED_WOOL,.04,.18,.032);
    }
}
