package cn.blockcrown;

import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Visage;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.sim.FieldMission.*;
import static net.minecraft.world.level.block.Blocks.*;

/** Use the real ground floor and inward-facing door of the bell tower.
 * At the second venue the same witness answers only outstanding questions. */
final class WatchPost {
    private static final String[] ASK={"那天夜里，钟响了吗？","钟怎么没响？","谁不让你说的？"};
    private static final String[] ANSWER={"本来该响的，可它没响。","钟舌早让人摘走了，拿什么响？","锁门的命令是堡里下的。别的我可不敢说。"};
    private final TrackOperation f;
    final boolean moved;
    private final int x,z,sx,sz;
    Soldier keeper;
    Vec3 shed,door,inside;
    int spoken;
    private int quietAt;
    private boolean caption,hidden,asking,recognized;

    WatchPost(TrackOperation field){
        f=field;
        var site=Realm.PLACES[f.mission.site];
        x=site.bx();z=site.bz();
        moved=f.mission.site==21;
        var q=Realm.quarters(f.ground.atlas,f.mission.site);
        sx=moved?1:Integer.signum(q.yardX());
        sz=moved?1:Integer.signum(q.yardZ());
    }
    private Vec3 at(int u,int v){return f.ground.required(x+sx*u,z+sz*v);}
    FieldPlan layout(){
        Vec3 a=moved?at(0,20):at(20,34);
        Vec3 b=moved?at(0,5):at(37,42);
        Vec3 dir=b.subtract(a).multiply(1,0,1).normalize();
        return new FieldPlan((int)Math.floor(a.x),(int)Math.floor(a.z),dir.x,dir.z,3,false);
    }
    private Vec3 tower(int u,int v){
        int y=f.ground.atlas.column(x+sx*36,z+sz*42).bed()+1;
        BlockPos p=new BlockPos(x+sx*u,y,z+sz*v);
        // Footing is level with the approach, not with the unbuilt slope.
        // Older districts may have a different foundation.
        if(f.level.getBlockState(p.below()).isCollisionShapeFullBlock(f.level,p.below())&&
           f.level.getBlockState(p).getCollisionShape(f.level,p).isEmpty()&&
           f.level.getBlockState(p.above()).getCollisionShape(f.level,p.above()).isEmpty())
            return Vec3.atBottomCenterOf(p);
        return at(u,v);
    }
    void start(){
        if(moved){
            door=at(0,7);inside=at(1,5);
        }else{
            door=tower(38,42);inside=tower(40,42);
            cover();
            rounds();
        }
        Vec3 mark=inside;
        keeper=f.speaker(3,f.c.sites.get(f.mission.site).faction,mark,"守夜人");
        keeper.occupation(1);
        keeper.visage(Visage.local(f.c.seed,15,6,1,true));
        keeper.setNoAi(true);
        float yaw=TrailRoad.yaw(door.subtract(mark));
        keeper.moveTo(mark.x,mark.y,mark.z,yaw,0);
        keeper.setYBodyRot(yaw);keeper.setYHeadRot(yaw);
        f.target(door,moved?"守夜人":"钟楼门房");
    }
    private void cover(){
        shed=at(31,47);
        var props=f.marks;
        // The paved court is terraced. Fit each foot to its own column and
        // let the roof clear the highest corner without raising the floor.
        var feet=new Vec3[4];
        int count=0;
        double roof=shed.y+2.58;
        for(int i:new int[]{-1,1})for(int j:new int[]{-1,1}){
            var foot=at(31+i,47+j);
            feet[count++]=foot;
            roof=Math.max(roof,foot.y+2.42);
        }
        for(var foot:feet)props.block(foot,STRIPPED_SPRUCE_LOG,.23,roof-foot.y+.12,.23);
        var ridge=new Vec3(shed.x,roof,shed.z);
        for(int i:new int[]{-1,1}){
            for(int h=0;h<3;h++){
                Vec3 p=at(30,47+i).add(-.21*sx,h*.47,-i*.37*sz);
                props.beam(p.add(0,0,-.77),p.add(0,0,.77),SPRUCE_LOG,.59,.48);
            }
            props.block(ridge.add(0,0,i),DARK_OAK_LOG,3.69,.24,.24);
            props.block(ridge.add(0,.2,i*.85),SPRUCE_PLANKS,3.95,.2,1.71);
        }
        props.block(at(31,48).add(-.35*sx,0,0),BARREL,.75,.85,.75);
        props.block(ridge.add(0,.39,0),SPRUCE_PLANKS,4,.22,1.48);
    }
    private void rounds(){
        // Eight waits and a circuit round the yard give a passing interval
        // of about forty seconds. The three guards arrive as one patrol.
        // Keep the first pair clear of the stair behind the tower. Starting
        // together on the north lane also avoids a queue at the first corner.
        f.patrol.speed(.82);
        Vec3[] loop={at(42,34),at(34,34),at(34,42),
            at(34,50),at(42,50),at(50,50),at(50,42),at(50,34)};
        for(int i=0;i<f.ch.foes;i++){
            Soldier s=f.enemy(1,i,f.ch.foes);
            Vec3 p=at(44+i*3,34);
            f.battle.reposition(s,p,TrailRoad.yaw(loop[0].subtract(p)));
            f.patrol.add(s,loop);
        }
    }
    boolean close(){return f.near(keeper.position(),3.3)&&f.hero.hasLineOfSight(keeper);}
    boolean waiting(){return f.now<quietAt;}
    private boolean insideCover(){
        return shed!=null&&Math.abs(f.hero.getX()-shed.x)<1.58&&Math.abs(f.hero.getZ()-shed.z)<1.45&&
            Math.abs(f.hero.getY()-shed.y)<1.8;
    }
    private void hush(){
        if(caption)f.hero.displayClientMessage(Component.empty(),true);
        caption=asking=false;
    }
    private void footsteps(){
        if(moved)return;
        // The tower is seven blocks across. Passes by the door carry into
        // the lodge, but guards on the other three walls must not chain
        // their footsteps through solid stone and silence the entire night.
        Soldier nearest=null;
        double sq=7.25*7.25;
        for(Soldier s:f.men)if(s.isAlive()&&!s.friendly()){
            if((s.getX()-door.x)*sx>1.5)continue;
            double d=s.distanceToSqr(door);
            if(d<sq){sq=d;nearest=s;}
        }
        if(nearest==null)return;
        quietAt=f.now+26;
        if(f.now%15==0&&nearest.getDeltaMovement().horizontalDistanceSqr()>.0001)
            f.level.playSound(null,nearest.blockPosition(),SoundEvents.STONE_STEP,SoundSource.HOSTILE,.87f,.82f);
    }
    int play(){
        hidden=insideCover();
        f.patrol.shelter(hidden);
        f.patrol.dark(hidden||close());
        if(f.alarm||f.patrol.play()){
            f.alarm=true;
            hush();return FAILURE;
        }
        footsteps();
        if(moved&&!recognized&&close()){
            recognized=true;
            keeper.voice(Motion.GREET);
            f.say("守夜人","是你啊。上回那事一闹，他们就把我打发到这渡口来了。");
        }
        if(f.progress>=3)return SUCCESS;
        if(hidden||!f.held||waiting()||!close()){
            hush();return ChapterScene.RUNNING;
        }
        if(!asking||spoken%32==0){
            f.hero.displayClientMessage(Component.literal(ASK[f.progress]),true);
            caption=true;
            keeper.motion(Motion.PONDER);
        }
        asking=true;
        if(++spoken>=200){
            hush();spoken=0;
            keeper.voice(Motion.GREET);
            f.say("守夜人",ANSWER[f.progress++]);
            if(f.progress>=3)return SUCCESS;
        }
        return ChapterScene.RUNNING;
    }
    int gauge(){return spoken==0?-1:spoken/2;}
    String hint(){
        String count="已问 "+f.progress+"/3 件事，";
        if(hidden)return count+(waiting()?"躲在柴棚，脚步声近了":"躲在柴棚，脚步声远了");
        if(f.patrol.suspicious())return count+"巡卫过来了，躲入柴棚";
        if(waiting()&&f.near(door,14))return count+"等脚步声走远再问";
        if(!close())return count+(moved?"去白石渡找守夜人":"避开巡卫，去钟楼门房");
        if(f.progress>=3)return "守夜人已答完三问";
        return count+(asking?ASK[f.progress]:"长按 R 询问")+" "+(spoken/20)+"/10 秒";
    }
    void cleanup(){hush();if(keeper!=null)keeper.discard();}
}
