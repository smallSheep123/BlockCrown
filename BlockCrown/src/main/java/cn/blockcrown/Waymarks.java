package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.ChapterTasks;
import cn.blockcrown.sim.Civic;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.TradeRoutes;
import cn.blockcrown.sim.Visage;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import static net.minecraft.world.level.block.Blocks.*;

/** Short-lived projections of already signed orders. They never change a
 * settlement, own companions, advance a task, or force a chunk into memory. */
final class Waymarks {
    interface Spawner {Soldier create(Vec3 at,String name,int role,int side,int job,boolean officer);}
    private static final int MILL=2,YARD=4,FORD=21,PASS=24,REFUGE=27,CLASS=32;
    // The warehouse's occupied door (22,-26), the resident's bench
    // (20,-25) and the approach along x=20 stay clear.
    private static final int[][] POSTS={{22,-23},{22,-29},{28,-20},{28,-32},
        {18,-29},{18,-23},{32,-23},{32,-29}};
    private final FieldGround ground;
    private final Campaign c;
    private final ServerPlayer player;
    private final Spawner spawn;
    private final FieldMarks fittings;
    private final Hull launch,cutter;
    private final List<Display.TextDisplay> signs=new ArrayList<>(2);
    private final List<Turning> wheel=new ArrayList<>(5);
    private final Soldier[] guards=new Soldier[8];
    private final Soldier[] envoys=new Soldier[2];
    private Soldier escort;
    private int site=-1,bx,bz,version=-1,direction,launched,replyAt;
    private Vec3 anchor,steam,interpreter;
    private double fromX,fromZ;
    private boolean nearShip;

    Waymarks(FieldGround ground,Campaign c,ServerPlayer player,Spawner spawn){
        this.ground=ground;this.c=c;this.player=player;this.spawn=spawn;
        fittings=new FieldMarks(ground.level);
        launch=new Hull(ground,false);cutter=new Hull(ground,true);
        beforeStep();
    }
    private Vec3 at(int u,int v){return ground.exact(bx+u,bz+v,true);}
    private boolean close(int x,int z,int radius){
        double dx=x+.5-player.getX(),dz=z+.5-player.getZ();
        return dx*dx+dz*dz<radius*radius;
    }
    // Face the local entrance when arriving directly at a working site.
    // This places the escort behind the visitor, leaving room to approach.
    BlockPos approach(){
        int place=c.here;
        if(place<0)return null;
        var town=Realm.PLACES[place];
        int x=player.getBlockX()-town.bx(),z=player.getBlockZ()-town.bz();
        if(place==PASS&&x>9&&x<23&&Math.abs(z+26)<8)return new BlockPos(1,0,0);
        if(place==YARD&&c.routes.launched(c)){
            var q=Realm.quarters(ground.atlas,place);
            if(Math.abs(x-q.yardX())<14&&Math.abs(z-q.yardZ())<10)
                return new BlockPos(Integer.signum(q.yardX()),0,0);
        }
        if((place==CLASS&&c.stories.tasks.taught()||place==REFUGE&&c.stories.tasks.keys()||
            place==FORD&&c.stories.tasks.talks())&&Math.abs(x-3)<9&&z>-12&&z<4)
            return new BlockPos(0,0,-1);
        return null;
    }
    private boolean local(int k){
        return !c.stories.vanished(k)&&!c.tales.travelling(k)&&c.tales.where(k)==site&&c.stories.retained(k);
    }
    /** An address, not a second clone. Journey owns the actual speaking actor. */
    BlockPos address(int k){
        if(k==4&&local(k)&&c.stories.tasks.keys()){
            if(site==PASS&&ChapterTasks.heldPass(c))return new BlockPos(21,0,-24);
            if(site==REFUGE&&!ChapterTasks.heldPass(c))return new BlockPos(3,0,-9);
        }
        if(k==5&&site==CLASS&&local(k)&&c.stories.tasks.taught())return new BlockPos(3,0,-10);
        return null;
    }
    void garment(Soldier s,int k){
        if(address(k)!=null)s.setItemSlot(EquipmentSlot.MAINHAND,
            new ItemStack(k==4?Items.WRITABLE_BOOK:Items.FEATHER));
    }
    boolean lesson(){
        return site==CLASS&&anchor!=null&&c.hour()>=7&&c.hour()<18&&address(5)!=null;
    }
    /** A visitor takes precedence over work. Never turn someone away mid-reply. */
    boolean working(Soldier s,int age){
        if(anchor==null||s.occupation()!=6||s.distanceToSqr(player)<12)return false;
        int who=s.face()-24;
        if(who!=4&&who!=5||who==4&&steam==null||who==5&&!lesson())return false;
        if(s.gesture()!=Motion.SIGNAL&&s.gesture()!=Motion.CRAFT&&s.tickCount-s.motionStart<65)
            return true;
        int beat=age%180;
        if(who==5){
            if(beat>=100&&beat<150)StreetLife.face(s,bx+3.55,bz-11.5);
            else StreetLife.face(s,bx+(beat<60?1.5:5.5),bz-7.5);
            if(beat==100)s.motion(Motion.SIGNAL);
        }else{
            if(beat>=110)StreetLife.face(s,steam.x,steam.z);
            else StreetLife.face(s,player.getX(),player.getZ());
            if(beat==120)s.motion(Motion.CRAFT);
        }
        return true;
    }
    private int state(){
        var task=c.stories.tasks;
        return switch(site){
            case PASS->1+(task.doubled(c)?2:0)+(address(4)!=null?4:0)+8*c.stories.stores(c)
                +64*(1+c.sites.get(PASS).faction);
            case REFUGE->address(4)!=null?1:0;
            case CLASS->address(5)!=null?1:0;
            case FORD->{
                if(!task.talks())yield 0;
                var d=c.compact.decrees;
                int throne=d.effective(1)==Dominion.CROWN?1:d.effective(3)==Dominion.CROWN?2:0;
                boolean renamed=throne!=0&&d.name().equals(Campaign.FACTIONS[Dominion.CROWN]);
                yield 1+task.topic()+4*task.posture()+16*throne+(renamed?64:0);
            }
            case YARD->c.routes.launched(c)?1:0;
            case MILL->c.routes.mill(c)?1:0;
            default->0;
        };
    }
    void refresh(int id,int age){
        if(site!=id){
            clearTown();site=id;
            if(id>=0){bx=Realm.PLACES[id].bx();bz=Realm.PLACES[id].bz();}
        }
        int state=state();
        if(state==0){if(anchor!=null)clearTown();return;}
        int x=0,z=0;
        switch(id){
            case MILL->z=15;
            case FORD->{x=3;z=-8;}
            case REFUGE,CLASS->{x=3;z=-10;}
            case PASS->{x=22;z=-26;}
            case YARD->{
                var q=Realm.quarters(ground.atlas,id);x=q.yardX();z=q.yardZ();
                direction=Integer.signum(x);
            }
        }
        if(!close(bx+x,bz+z,anchor==null?52:62)){
            if(anchor!=null)clearTown();
            return;
        }
        if(state!=version){
            clearTown();
            anchor=switch(site){
                case YARD->slipway(x,z);
                case MILL->millFloor();
                case FORD->desk();
                default->at(x,z);
            };
            if(anchor==null)return;
            if(site==PASS){
                warehouse();
                if((state&4)!=0)pot(at(20,-23));
            }else if(site==REFUGE)pot(at(4,-9));
            else if(site==MILL)mill();
            else if(site==FORD)meeting();
            else if(site==CLASS)school();
            else if(site==YARD)dock(age);
            version=state;
        }
        if(id==PASS)sentries((state&2)!=0?8:4);
    }
    private void sign(Vec3 p,float yaw,String text){
        var board=new Display.TextDisplay(EntityType.TEXT_DISPLAY,ground.level);
        CompoundTag n=board.saveWithoutId(new CompoundTag());
        n.putString("text",Component.Serializer.toJson(Component.literal(text)));
        n.putBoolean("shadow",true);n.putInt("background",0);n.putFloat("view_range",.46f);
        board.load(n);board.moveTo(p.x,p.y,p.z,yaw,0);
        board.setInvulnerable(true);board.setNoGravity(true);board.addTag(Battle.MOUNT);
        ground.level.addFreshEntity(board);signs.add(board);
    }
    private void warehouse(){
        // Proud of the existing lantern brackets so both ends remain legible.
        var lintel=anchor.add(-.61,3.13,0);
        fittings.block(lintel,DARK_OAK_PLANKS,.24,.56,3.36);
        for(int i:new int[]{-1,1})fittings.block(lintel.add(-.014,.012,i*1.5),CUT_COPPER,.26,.53,.09);
        int store=c.stories.stores(c);
        String name=address(4)!=null?"第九仓（九户守仓）":store==2?"第九仓（已封存）":"第 九 仓";
        sign(lintel.add(-.145,.14,0),90,"§6"+name);
        // Opened, seized and divided stores share one fact. A prior
        // inspection alone neither unlocks this door nor empties the racks.
        for(int side:new int[]{-1,1}){
            var p=anchor.add(3.6,0,2.27*side);
            fittings.block(p,SPRUCE_PLANKS,2.68,.16,1.44);
            if(store!=0&&store!=2)continue;
            for(int i:new int[]{-1,1})fittings.block(p.add(.64*i,.16,0),HAY_BLOCK,1.23,.86,1.28);
            fittings.block(p.add(0,1.02,0),HAY_BLOCK,1.48,.74,1.15);
        }
    }
    private void sentries(int limit){
        int side=c.sites.get(site).faction;
        for(int i=0;i<limit;i++){
            if(guards[i]!=null&&guards[i].isAlive())continue;
            int[] d=POSTS[i];
            Vec3 p=at(d[0],d[1]);
            if(p==null||player.distanceToSqr(p)<1.65)continue;
            Soldier s=guards[i]=spawn.create(p,"",1,side,1,false);
            s.identity(i);s.visage(Visage.local(c.seed,site,12,i,true));
            s.setCustomName(Component.literal("§7第九仓守卫"));
            s.setCustomNameVisible(false);
            lookOut(s);
        }
    }
    private void lookOut(Soldier s){
        StreetLife.face(s,s.getX()+(s.getX()>bx+31?1:s.getX()<bx+24?-1:0),
            s.getZ()+(s.getX()>bx+24&&s.getX()<bx+31?Math.signum(s.getZ()-bz+26):0));
    }
    private void pot(Vec3 p){
        if(p==null)return;
        fittings.block(p,STONE_BRICKS,1,.32,1);
        fittings.block(p.add(0,.32,0),CAULDRON,1,.82,1);
        fittings.block(p.add(0,1,0),SMOOTH_SANDSTONE,.74,.06,.74);
        steam=p.add(0,1.17,0);
    }
    private void school(){
        // The two crests and the local notice repeat the existing tide
        // timetable without granting the task's read-at-the-desk benefit.
        Vec3 p=at(3,-12);
        if(p==null)return;
        for(int d:new int[]{-1,1}){
            Vec3 foot=at(3+d,-12);
            if(foot!=null)fittings.block(foot,STRIPPED_SPRUCE_LOG,.16,Math.max(.2,p.y+2.93-foot.y),.16);
        }
        p=p.add(0,1.74,.16);
        fittings.block(p,SPRUCE_PLANKS,3.49,1.32,.21);
        fittings.block(p.add(0,.1,.11),POLISHED_DEEPSLATE,3.29,1.12,.064);
        for(int i=-4;i<=4;i++){
            double height=.12+.13*Math.abs(Math.abs(i)-2);
            fittings.block(p.add(.333*i,.26,.15),LIGHT_BLUE_TERRACOTTA,.318,height,.026);
        }
        sign(p.add(0,.79,.183),0,"§f退潮 5–10 时、17–22 时");
        Vec3 table=at(4,-10);
        if(table!=null)fittings.block(table,CARTOGRAPHY_TABLE,.89,.94,.89);
    }
    private Vec3 desk(){
        // The village square is not level in all seeds. Both stools and
        // all four legs need the same floor, with a clear place for Milo.
        for(int z:new int[]{-8,-7,-9,-11,-12,-6})for(int x:new int[]{3,-3,4,-4}){
            Vec3 center=at(x,z),left=at(x-1,z),right=at(x+1,z),behind=at(x,z-1);
            if(center!=null&&left!=null&&right!=null&&behind!=null&&
                center.y==left.y&&center.y==right.y&&center.y==behind.y){
                interpreter=behind;return center;
            }
        }
        return null;
    }
    private void meeting(){
        fittings.block(anchor.add(0,.70,0),DARK_OAK_PLANKS,1.86,.12,1.06);
        for(int end:new int[]{-1,1})for(int edge:new int[]{-1,1})
            fittings.block(anchor.add(.78*end,0,.39*edge),STRIPPED_DARK_OAK_LOG,.14,.70,.14);
        fittings.block(anchor.add(0,.82,0),WHITE_TERRACOTTA,.72,.025,.53);
        fittings.block(anchor.add(.21,.845,.11),RED_TERRACOTTA,.128,.04,.128);
        boolean seat=c.stories.tasks.posture()<2;
        for(int i=0;i<2;i++){
            int d=i*2-1;
            Vec3 pos=anchor.add(d*1.31,0,0);
            // A delegate who has stood up has also pushed the stool back.
            Vec3 stool=pos.add(seat?0:d*.39,0,0);
            if(!seat){
                Vec3 floor=ground.exact((int)Math.floor(stool.x),(int)Math.floor(stool.z),true);
                if(floor==null||floor.y!=pos.y)stool=pos.add(0,0,.39);
            }
            fittings.block(stool,SPRUCE_PLANKS,.47,.33,.47);
            fittings.block(stool.add(0,.33,0),DARK_OAK_PLANKS,.58,.10,.58);
            boolean second=i==1;
            Soldier s=envoys[i]=spawn.create(seat?pos:pos.add(-.08*d,0,0),
                ChapterTasks.envoy(c,second),0,c.compact.decrees.effective(second?3:1),5,false);
            s.envoy(c,second);s.seated(seat);
            StreetLife.face(s,anchor.x,anchor.z+.29);
        }
    }
    boolean delegate(Entity e){
        return e!=null&&site==FORD&&c.stories.tasks.talks()&&(e==envoys[0]||e==envoys[1]);
    }
    private Soldier voice(){return envoys[c.stories.tasks.topic()==1?1:0];}
    boolean interpreting(Soldier s,int age){
        if(interpreter==null||!c.stories.tasks.talks()||player.distanceToSqr(interpreter)>14*14||
            s.distanceToSqr(interpreter)>22*22||s.isPassenger())return false;
        if(s.distanceToSqr(interpreter)>1.13){
            if(age%25==0)s.getNavigation().moveTo(interpreter.x,interpreter.y,interpreter.z,1.15);
        }else{
            s.getNavigation().stop();
            if(voice()!=null&&s.tickCount-s.motionStart>45)StreetLife.face(s,voice().getX(),voice().getZ());
        }
        return true;
    }
    private void repeat(){
        Soldier who=voice();
        if(who==null||!who.isAlive()||player.distanceToSqr(who)>64||!player.hasLineOfSight(who))return;
        var page=c.stories.page(c,5);
        if(page.place()!=FORD||page.speech().isBlank())return;
        who.motion(c.stories.tasks.posture()==1?Motion.CRAFT:Motion.GREET);
        Net.reply(player,who,who.getName().getString(),page.speech());
    }
    private record Turning(Display.BlockDisplay piece,double dx,double dz){}
    private Vec3 millFloor(){
        // TownScenery levels the interior at the sill, even on hillsides.
        if(!ground.level.hasChunk(bx>>4,(bz+15)>>4))return null;
        var base=new BlockPos(bx,ground.atlas.column(bx,bz+12).bed(),bz+15);
        return ground.level.getBlockState(base).is(COBBLESTONE)&&ground.level.getBlockState(base.above()).isAir()?
            Vec3.atBottomCenterOf(base.above()):at(0,15);
    }
    private void rotor(Block block,double x,double z,double height,double y){
        wheel.add(new Turning(fittings.strip(anchor.add(0,y,0),block,x,height,z),-.5*x,-.5*z));
    }
    private void mill(){
        fittings.block(anchor,POLISHED_ANDESITE,1.55,.63,1.55);
        fittings.block(anchor.add(0,.63,0),DEEPSLATE_TILES,1.44,.15,1.44);
        rotor(STONE,1.27,1.27,.33,.78);
        rotor(ANDESITE,1.58,.93,.31,.79);
        rotor(ANDESITE,.93,1.58,.31,.79);
        rotor(STRIPPED_OAK_LOG,.19,.19,.44,1.11);
        rotor(DARK_OAK_PLANKS,1.83,.17,.18,1.40);
        fittings.block(anchor.add(-1.29,0,.45),BARREL,.79,.92,.79);
        fittings.block(anchor.add(1.25,0,.37),HAY_BLOCK,.85,.81,.81);
    }
    private void turn(int age){
        double a=Math.toRadians(age*1.75%360),cs=Math.cos(a),sn=Math.sin(a);
        for(var t:wheel){
            var part=t.piece();
            part.setYRot((float)Math.toDegrees(a));
            part.setPos(anchor.x+cs*t.dx-sn*t.dz,part.getY(),anchor.z+sn*t.dx+cs*t.dz);
        }
    }
    /** The shipwrights' existing dry cradle between the two masts. No
     * synthetic water, new terrain or vehicle is introduced inside a town. */
    private Vec3 slipway(int x,int z){
        int mx=bx+x,mz=bz+z;
        if(!ground.level.hasChunk(mx>>4,mz>>4))return null;
        int y=ground.atlas.column(mx-6*direction,mz).bed()+1;
        BlockPos at=new BlockPos(mx,y,mz);
        return ground.level.getBlockState(at).is(DARK_OAK_SLAB)?
            Vec3.atBottomCenterOf(at).add(0,.50,0):null;
    }
    private void dock(int age){
        launched=age;
        for(int d:new int[]{-1,1})fittings.block(anchor.add(0,-.42,d*.58),SPRUCE_PLANKS,7,.56,.19);
        launch.floatAt(anchor.add(direction*1.15,.14,0));
    }
    private static final class Hull {
        private record Piece(Display.BlockDisplay model,Vec3 offset){}
        private final FieldMarks marks;
        private final boolean broadside;
        private final List<Piece> pieces=new ArrayList<>();
        Vec3 pos;
        Hull(FieldGround ground,boolean afloat){
            marks=new FieldMarks(ground.level);broadside=afloat;
        }
        private void part(double dx,double y,double dz,Block b,double w,double h,double d){
            var model=marks.strip(pos.add(dx,y,dz),b,w,h,d);
            pieces.add(new Piece(model,model.position().subtract(pos)));
        }
        void floatAt(Vec3 p){
            if(pos!=null){
                if(pos.distanceToSqr(p)<.0001)return;
                for(var part:pieces)part.model.setPos(p.add(part.offset));
                pos=p;return;
            }
            pos=p;
            part(0,0,0,DARK_OAK_PLANKS,3.4,.35,1.35);
            for(int sign:new int[]{-1,1}){
                part(sign*1.83,.21,0,SPRUCE_PLANKS,.48,.50,1.18);
                part(0,.28,sign*.67,SPRUCE_PLANKS,3.70,.34,.15);
                part(sign*.81,.38,0,STRIPPED_OAK_LOG,.31,.13,1.25);
            }
            part(.12,.32,0,STRIPPED_DARK_OAK_LOG,.14,2.61,.14);
            if(broadside){
                // Swing the yard out to catch the sea breeze; the dry rig
                // keeps it square between the two existing harbour masts.
                part(.12,2.51,0,SPRUCE_PLANKS,2.12,.13,.13);
                for(int j=-1;j<=1;j++){
                    double z=j==0?-.23:-.12;
                    part(.12+j*.59,1.17,z,WHITE_WOOL,.59,1.37,.13);
                    part(.12+j*.59,1.02,z,BLUE_WOOL,.59,.16,.13);
                }
            }else{
                part(.12,2.51,0,SPRUCE_PLANKS,.13,.13,1.85);
                part(.23,1.14,0,WHITE_WOOL,.08,1.42,1.56);
                part(.23,1.11,0,BLUE_WOOL,.10,.19,1.57);
            }
            part(-.17,2.72,0,YELLOW_WOOL,.63,.22,.07);
        }
        void clear(){marks.clear();pieces.clear();pos=null;}
    }
    void beforeStep(){
        fromX=Terrain.blockX(c.routes.shipX());fromZ=Terrain.blockZ(c.routes.shipY());
    }
    private Vec3 water(int x,int z){
        // Sailing.coast selects a south-facing, connected beach. Sample
        // only a narrow strip there, never projecting the hull onto a road.
        int y=Terrain.SEA;
        Vec3 first=null;
        outer:for(int d=3;d<=45;d+=3){
            if(!Terrain.inside(x,z+d)||!ground.atlas.column(x,z+d).flooded())continue;
            for(int dx=-2;dx<=2;dx++)for(int dz=-1;dz<=1;dz++){
                int u=x+dx,v=z+d+dz;
                if(!Terrain.inside(u,v)||!ground.level.hasChunk(u>>4,v>>4))continue outer;
                BlockPos p=new BlockPos(u,y,v);
                if(!ground.level.getFluidState(p).is(FluidTags.WATER)||
                    !ground.level.getBlockState(p.above()).isAir())continue outer;
            }
            Vec3 edge=new Vec3(x+.5,y+.76,z+d+.5);
            if(first==null)first=edge;
            else if(edge.z-first.z>=6)return edge;
        }
        return first;
    }
    private void ship(int age,double fraction){
        if(!c.routes.shipVisible()){
            if(nearShip)clearShip();
            return;
        }
        int x=(int)Math.round(fromX+(Terrain.blockX(c.routes.shipX())-fromX)*fraction);
        int z=(int)Math.round(fromZ+(Terrain.blockZ(c.routes.shipY())-fromZ)*fraction);
        if(!close(x,z,nearShip?64:54)){
            if(nearShip)clearShip();
            return;
        }
        nearShip=true;
        if(age%20==0){
            Vec3 mooring=water(x,z);
            if(mooring==null||!close((int)mooring.x,(int)mooring.z,66))cutter.clear();
            else cutter.floatAt(mooring);
        }
        Vec3 at=ground.nearest(x+2,z+2,3,true);
        if(at==null||at.distanceToSqr(player.position())<1.55)at=ground.nearest(x-2,z-2,2,true);
        if(at==null){
            if(escort!=null){escort.discard();escort=null;}
            return;
        }
        if(escort==null||!escort.isAlive()){
            escort=spawn.create(at,"§6商船§7（护航水手）",0,c.compact.decrees.effective(1),4,false);
            escort.identity(2);escort.visage(Visage.local(c.seed,YARD,13,0,true));
            escort.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.OAK_BOAT));
        }
        if(escort.position().distanceToSqr(at)>.04)escort.setPos(at);
        StreetLife.face(escort,player.getX(),player.getZ());
    }
    void tick(int age,double fraction){
        if(age%4==0)ship(age,fraction);
        if(anchor==null)return;
        if(!wheel.isEmpty()&&age%3==0&&player.distanceToSqr(anchor)<22*22)turn(age);
        if(site==FORD&&age%135==15&&c.stories.tasks.talks()&&c.stories.tasks.posture()==1&&
            voice()!=null&&player.distanceToSqr(anchor)<24*24)voice().motion(Motion.CRAFT);
        if(launch.pos!=null&&age%4==0&&age-launched<=164){
            double slide=Math.min(1,(age-launched)/160.);
            launch.floatAt(anchor.add(direction*1.15*Math.cos(slide*Math.PI),.14,0));
        }
        if(steam!=null&&age%19==0&&player.distanceToSqr(steam)<24*24)
            ground.level.sendParticles(ParticleTypes.POOF,steam.x,steam.y,steam.z,1,.04,.025,.04,.012);
        if(age%20==0)for(Soldier s:guards)if(s!=null&&s.isAlive()){
            if(s.distanceToSqr(player)<49)StreetLife.face(s,player.getX(),player.getZ());
            else lookOut(s);
        }
    }
    boolean owns(Entity actor){
        if(actor==null)return false;
        if(actor==escort||delegate(actor))return true;
        for(Soldier s:guards)if(s==actor)return true;
        return false;
    }
    void answer(Soldier s,int age){
        if(age<replyAt||!owns(s))return;
        replyAt=age+24;
        if(delegate(s)){repeat();return;}
        StreetLife.face(s,player.getX(),player.getZ());s.motion(Motion.GREET);
        if(s==escort){
            // The ship returns an instruction to the player, not a sailor's line.
            String progress=c.routes.progress(c,TradeRoutes.SHIP);
            if(!progress.isBlank())player.displayClientMessage(Component.literal(progress),false);
        }else Net.reply(player,s,s.getName().getString(),Civic.watchWord(c,PASS));
    }
    private void clearTown(){
        for(int i=0;i<guards.length;i++)if(guards[i]!=null){guards[i].discard();guards[i]=null;}
        for(int i=0;i<envoys.length;i++)if(envoys[i]!=null){envoys[i].discard();envoys[i]=null;}
        interpreter=null;
        signs.forEach(Entity::discard);signs.clear();
        fittings.clear();wheel.clear();launch.clear();anchor=steam=null;version=-1;
    }
    private void clearShip(){
        if(escort!=null){escort.discard();escort=null;}
        cutter.clear();nearShip=false;
    }
    void remove(){clearShip();clearTown();}
}
