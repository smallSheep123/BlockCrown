package cn.blockcrown;

import cn.blockcrown.sim.Rampart;
import cn.blockcrown.sim.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;

/** Two separate walking levels meet in the north stairwells. Cache only
 * inspected stone and timber on the permanent walk. Temporary works in the
 * street always go through the normal collision checks. */
final class SiegeRoute {
    private final Siege wall;
    private final Realm.Stair west,east;
    private final Vec3[][] walk=new Vec3[10][Rampart.LIMIT*2+1];
    int crossings,lowered,landings;
    SiegeRoute(Siege wall){
        this.wall=wall;
        west=Realm.stair(wall.ground.atlas,wall.x,wall.z+Realm.WALL,-1,-1,true);
        east=Realm.stair(wall.ground.atlas,wall.x,wall.z+Realm.WALL,1,-1,true);
    }
    private boolean clear(BlockPos p){
        var state=wall.level.getBlockState(p);
        return state.getFluidState().isEmpty()&&state.getCollisionShape(wall.level,p).isEmpty();
    }
    private Vec3 top(int x,int y,int z){
        var p=new BlockPos(x,y,z);
        var floor=wall.level.getBlockState(p);
        if(!floor.isCollisionShapeFullBlock(wall.level,p)&&!(floor.getBlock() instanceof StairBlock))return null;
        if(wall.level.getBlockState(p.above()).getBlock() instanceof StairBlock)p=p.above();
        if(!clear(p.above())||!clear(p.above(2)))return null;
        return new Vec3(x+.5,p.getY()+1,z+.5);
    }
    Vec3 deck(int x,int z){
        int a=x-wall.x,d=z-wall.z;
        if(!Rampart.walk(a,d)||!wall.level.hasChunk(x>>4,z>>4))return null;
        int i=d+8,j=a+Rampart.LIMIT;
        if(walk[i][j]!=null)return walk[i][j];
        int bed=Math.abs(a)<=16?wall.y-1:wall.ground.atlas.column(x,z).bed();
        return walk[i][j]=top(x,bed+Realm.WALK,z);
    }
    boolean upstairs(Vec3 p){
        if(p==null)return false;
        int x=(int)Math.floor(p.x),z=(int)Math.floor(p.z);
        var deck=deck(x,z);
        return deck!=null&&Math.abs(p.y-deck.y)<1.35;
    }
    int landing(int side){return (side<0?west:east).top();}
    Vec3 tread(Rampart.Pin pin){
        int x=wall.x+pin.x(),z=wall.z+pin.z();
        if(!wall.level.hasChunk(x>>4,z>>4))return null;
        if(pin.z()<=1)return deck(x,z);
        if(pin.z()>6)return wall.ground.nearest(x,z,1,true);
        Realm.Stair stair=pin.x()<0?west:east;
        int y=stair.level(Math.abs(pin.x()),wall.ground.atlas.column(x,z).bed());
        return top(x,y,z);
    }
    /** Recover an actual fall. An order cannot dismount an archer fourteen
     * blocks above the street, nor keep someone on a nonexistent balcony. */
    void floor(Soldier s){
        if(!s.parapet||!s.onGround())return;
        var below=wall.ground.atlas.column(s.getBlockX(),s.getBlockZ());
        if(s.getY()>below.floor()+1.75)return;
        if(s.getZ()>=wall.z+3)landings++;
        s.parapet=false;s.repath=0;
        if(!wall.attacking(s))s.inside=s.getZ()>wall.z;
    }
    Vec3 post(Soldier s,int order,Vec3 pivot,int x){
        if(!upstairs(pivot)){
            // Following a commander into the courtyard is a request to use
            // the stairs. A commander on the far bank cannot pull men over
            // the parapet of a shut gate.
            if(order==1&&(wall.opened||!wall.attacking(s)&&pivot.z>=wall.z+5))return null;
            return s.position();
        }
        int z=Math.min(1,Math.max(-1,(int)Math.floor(pivot.z)-wall.z));
        int lane=Math.max(-Rampart.LIMIT,Math.min(Rampart.LIMIT,x-wall.x));
        if(pivot.z<wall.z-1&&Math.abs(lane)<3)z=-6;
        Vec3 at=deck(wall.x+lane,wall.z+z);
        return at==null?s.position():at;
    }
    /** Never hand a long climb/fall to the ground-level fallback. A pin
     * spans only one clear stretch of corridor, one turn or one stair run. */
    Vec3 upper(Soldier s,Vec3 end){
        int x=s.getBlockX()-wall.x,z=s.getBlockZ()-wall.z;
        int side=x<0?-1:x>0?1:s.station!=null&&s.station.x<wall.x?-1:1;
        var stair=side<0?west:east;
        boolean high=upstairs(end);
        var pin=high?Rampart.along(x,z,(int)Math.floor(end.x)-wall.x,(int)Math.floor(end.z)-wall.z):
                Rampart.down(x,z,side,stair.top());
        if(pin==null)return null;
        if(pin.z()<=1){
            var via=deck(wall.x+pin.x(),wall.z+pin.z());
            if(via==null)via=deck(wall.x+pin.x(),wall.z);
            return via;
        }
        int tx=wall.x+pin.x();
        for(int dz=5;dz>=3;dz--){
            int tz=wall.z+dz;
            if(!wall.level.hasChunk(tx>>4,tz>>4))continue;
            int y=stair.level(Math.abs(pin.x()),wall.ground.atlas.column(tx,tz).bed());
            Vec3 at=top(tx,y,tz);
            if(at!=null){lowered++;return at;}
        }
        return null;
    }
    Vec3 street(Soldier s,Vec3 end){
        int tx=(int)Math.floor(end.x),tz=(int)Math.floor(end.z);
        var pin=Rampart.crossing(s.file,s.getBlockX()-wall.x,s.getBlockZ()-wall.z,
                tx-wall.x,tz-wall.z,wall.opened,wall.port());
        if(pin==null)return end;
        var at=wall.ground.exact(wall.x+pin.x(),wall.z+pin.z(),true);
        if(at==null)at=wall.ground.exact(wall.x,wall.z+pin.z(),true);
        if(at!=null)crossings++;
        return at;
    }
}
