package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.IQuadTransformer;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashSet;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static net.minecraft.core.Direction.*;

/** One disposable campaign. Visit all eight cloths, change the first gate to the
 * player's colours and back, then test secession on both sides of a load. */
final class SurveyColours {
    private static final long SEED=143748L;
    private static final Direction[] FACES={NORTH,EAST,WEST,SOUTH,NORTH,EAST,WEST,SOUTH};
    private static final int[] HOURS={108,84,156,112,108,84,156,112};
    private static final int CROWN=Dominion.CROWN,RESTORE=CROWN+1,HANDOVER=RESTORE+1,
        REENTER=HANDOVER+1,REPAIRED=REENTER+1;
    private static CampaignData saved;
    private static int watchman;
    private static boolean liveChange,restoredFlag;
    private static final int CELLS=54; // The two lower corners remove 3 cells apiece.
    private static String world;
    private static int stage,age,total,visit,photos,errors,stable;
    private static boolean wasHidden;
    private static int oldFov;
    private static CameraType camera;
    private static Home home;
    private static Gate gate;
    private static volatile boolean pending;
    private static volatile String failure;

    private record Home(ListTag inventory,int slot,int time,boolean paused,int owner,
                        double x,double z,Vec3 position,boolean mayFly,boolean flying){}
    private record Gate(int id,int owner,Direction out,int x,int y,int z){
        BlockPos at(int along,int depth,int height){
            return new BlockPos(x+out.getStepX()*depth+Math.abs(out.getStepZ())*along,
                y+height,z+out.getStepZ()*depth+Math.abs(out.getStepX())*along);
        }
        BlockPos flag(int sign,int k,int h){return at(sign*(10+k),Realm.WALL+7,h);}
        // A small piece of matching wool on the arch must retain its ordinary model.
        BlockPos arch(){return at(0,Realm.WALL+9,11);}
        BlockPos approach(){return at(0,Realm.WALL+22,0);}
        Vec3 eye(){return Vec3.atBottomCenterOf(at(9,Realm.WALL+22,13));}
        String city(){return Realm.PLACES[id].name();}
    }
    private static int city(int side){
        if(side==0)return 1;
        for(int i=0;i<Realm.PLACES.length;i++){
            var site=Realm.PLACES[i];
            if(site.town()&&site.side()==side)return i;
        }
        throw new IllegalStateException("no town for faction "+side);
    }
    private static void require(boolean ok,String why){
        if(!ok)throw new IllegalStateException(why);
    }
    private static void check(boolean ok,String why){
        if(!ok){errors++;trace("COLOURS_ERROR visit="+visit+" "+why);}
    }
    private static void phase(int n){stage=n;age=stable=0;}
    private static void begin(Minecraft mc){
        world=Survey.scratch;
        visit=total=photos=errors=0;phase(0);
        saved=null;watchman=-1;liveChange=restoredFlag=false;
        camera=mc.options.getCameraType();oldFov=mc.options.fov().get();wasHidden=mc.options.hideGui;
        home=null;gate=null;failure=null;pending=false;
    }
    // All campaign changes are confined to the freshly created smoke world. The
    // volatile completion edge publishes this visit's survey to the client.
    private static void server(Minecraft mc,Consumer<ServerPlayer> action){
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{
                var root=p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
                require("colours".equals(System.getProperty("blockcrown.survey"))&&
                    root.getFileName().toString().equals(world)&&world.startsWith("Survey")&&
                    p.getServer().overworld().getSeed()==SEED&&p.getServer().isSingleplayerOwner(p.getGameProfile()),
                    "expected isolated survey world");
                action.accept(p);
            }catch(RuntimeException|AssertionError e){failure=e.toString();}
            finally{pending=false;}
        });
    }
    private static void original(ServerPlayer p,Campaign c){
        require(p.level().dimension()==Level.OVERWORLD&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
            !p.getPersistentData().contains(Battle.BACKUP)&&!p.isPassenger()&&c.seed==SEED,"bad chart state");
        var a=p.getAbilities();
        if(home==null){
            home=new Home(p.getInventory().save(new ListTag()),p.getInventory().selected,c.time,c.paused,
                c.sites.get(1).faction,c.x,c.y,p.position(),a.mayfly,a.flying);
            return;
        }
        require(home.inventory.equals(p.getInventory().save(new ListTag()))&&p.getInventory().selected==home.slot&&
            home.mayFly==a.mayfly&&home.flying==a.flying&&home.position.distanceToSqr(p.position())<.25&&
            c.x==home.x&&c.y==home.z,"inventory, flight or position changed on return");
    }
    private static CampaignData install(ServerPlayer p,CampaignData data){
        require(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"active session");
        p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
        require(CampaignData.get(p)==data,"could not install scratch ledger");
        return data;
    }
    private static void prepare(ServerPlayer p){
        var data=CampaignData.get(p);
        var c=data.state;
        original(p,c);
        if(visit==HANDOVER){
            saved=data;
            // Keep all political effects on an independent, short-lived ledger.
            data=install(p,CampaignData.load(data.save(new net.minecraft.nbt.CompoundTag())));c=data.state;
        }
        if(visit==REENTER){
            data=install(p,CampaignData.load(data.save(new net.minecraft.nbt.CompoundTag())));
            c=data.state;
            require(c.sites.get(Dominion.AMBER_GATE).faction==Dominion.AMBER,"lost gate on reload");
        }
        if(visit==REPAIRED){data=install(p,saved);c=data.state;}
        int side=visit>=HANDOVER?6:visit>=CROWN?0:visit;
        int id=visit>=HANDOVER?Dominion.AMBER_GATE:city(side);
        var b=Realm.PLACES[id];
        require(b.town()&&b.side()==side,"wrong town");
        var site=c.sites.get(id);
        if(visit==CROWN)site.faction=CROWN;
        if(visit==RESTORE)site.faction=home.owner;
        require(site.faction==(visit==REENTER?Dominion.AMBER:visit==CROWN?CROWN:side),"unexpected initial owner");
        c.paused=true;c.time=HOURS[side];
        data.setDirty();
        // Publish the political ledger through the real map update before
        // entering the field. No calls into the client-side model cache.
        Net.sendView(p,c,0);
        var d=visit>=HANDOVER?NORTH:FACES[side];
        int base=Terrain.atlas(c.seed).column(b.bx()+d.getStepX()*Realm.WALL,b.bz()+d.getStepZ()*Realm.WALL).bed()+1;
        gate=new Gate(id,site.faction,d,b.bx(),base,b.bz());
        trace("COLOURS_START visit="+visit+" town="+id+" "+gate.city()+" face="+d+" base="+base);
    }
    private static boolean watch(Soldier s,int side){
        return s.isAlive()&&s.side()==side&&s.unitClass()==1&&s.occupation()==0&&s.hasCustomName()&&
            s.getName().getString().contains(gate.city()+" 巡墙卫兵")&&
            net.minecraft.world.item.ItemStack.isSameItemSameTags(s.getOffhandItem(),Armoury.shield(side));
    }
    private static void secede(ServerPlayer p){
        var c=CampaignData.get(p).state;
        require(gate.id==Dominion.AMBER_GATE&&gate.owner==6&&mismatch(p.serverLevel())==0,"wrong departure colour");
        double best=Double.MAX_VALUE;
        for(var actor:p.serverLevel().getAllEntities())if(actor instanceof Soldier s&&watch(s,6)&&s.distanceToSqr(p)<best){
            watchman=s.getId();best=s.distanceToSqr(p);
        }
        require(watchman>=0,"no sentry in the original colours");
        require(c.compact.estates.secede(c,8),"secession not accepted");
        require(c.sites.get(gate.id).faction==Dominion.AMBER,"political ledger did not change");
        gate=new Gate(gate.id,Dominion.AMBER,gate.out,gate.x,gate.y,gate.z);
        // No map, client cache call, or second entry between the two inspections.
        // The existing actor, cloth and HUD must all receive the change live.
    }
    private static void position(ServerPlayer p){
        require(p.level().dimension()==Battle.DIM&&p.getPersistentData().contains(Battle.BACKUP),"not in visit");
        var target=gate.eye().subtract(0,p.getEyeHeight(),0);
        var box=p.getBoundingBox().move(target.subtract(p.position()));
        require(p.serverLevel().noCollision(p,box),"camera obstructed "+target);
        var a=p.getAbilities();a.mayfly=true;a.flying=true;p.onUpdateAbilities();
        p.setDeltaMovement(Vec3.ZERO);
        p.teleportTo(target.x,target.y,target.z);
    }
    private static void land(ServerPlayer p){
        var a=p.getAbilities();a.mayfly=home.mayFly;a.flying=home.flying;p.onUpdateAbilities();
        p.fallDistance=0;
    }
    private static void restore(ServerPlayer p){
        if(home==null)return;
        var data=CampaignData.get(p);
        if(saved!=null&&saved!=data)data=install(p,saved);
        var c=data.state;
        c.sites.get(1).faction=home.owner;c.time=home.time;c.paused=home.paused;
        data.setDirty();
        original(p,c);
    }

    private static boolean loaded(Level level,BlockPos pos){
        return level.hasChunk(pos.getX()>>4,pos.getZ()>>4);
    }
    // Compare both physical standards down to the hem and the original wool
    // on the arch between the towers.
    private static int mismatch(Level level){
        int bad=0;
        for(int sign:new int[]{-1,1})for(int k=-2;k<=2;k++){
            for(int h=7+Math.abs(k);h<=18;h++){
                var pos=gate.flag(sign,k,h);
                var expected=new Charter.Standard(pos,false,false,k,h).state(gate.owner);
                if(!loaded(level,pos)||!level.getBlockState(pos).is(expected.getBlock()))bad++;
            }
        }
        if(!loaded(level,gate.arch())||!level.getBlockState(gate.arch()).is(Charter.FIELD[gate.owner]))bad++;
        return bad;
    }
    private static BakedQuad face(Minecraft mc,BlockPos pos){
        var state=mc.level.getBlockState(pos);
        var model=mc.getBlockRenderer().getBlockModel(state);
        var data=model.getModelData(mc.level,pos,state,ModelData.EMPTY);
        var random=RandomSource.create(state.getSeed(pos));
        var quads=model.getQuads(state,gate.out,random,data,RenderType.solid());
        if(!quads.isEmpty())return quads.get(0);
        for(var q:model.getQuads(state,null,random,data,RenderType.solid()))
            if(q.getDirection()==gate.out)return q;
        throw new IllegalStateException("missing exterior face "+pos);
    }
    private static ResourceLocation sprite(BakedQuad quad){return quad.getSprite().contents().name();}
    private record Patch(float left,float right,float top,float bottom){}
    private static Patch uv(BakedQuad q){
        int[] vertices=q.getVertices();
        float left=1,right=0,top=1,bottom=0;
        for(int i=IQuadTransformer.UV0;i<vertices.length;i+=IQuadTransformer.STRIDE){
            float u=Float.intBitsToFloat(vertices[i]),v=Float.intBitsToFloat(vertices[i+1]);
            left=Math.min(left,u);right=Math.max(right,u);
            top=Math.min(top,v);bottom=Math.max(bottom,v);
        }
        return new Patch(left,right,top,bottom);
    }
    private static void inspect(Minecraft mc){
        var wanted=BlockCrown.id("block/gate_"+gate.owner);
        int wrong=0,minUv=CELLS,seams=0;
        for(int sign:new int[]{-1,1}){
            var patches=new HashSet<Patch>();
            var cloth=new Patch[12][5];
            for(int k=-2;k<=2;k++)for(int h=7+Math.abs(k);h<=18;h++){
                var quad=face(mc,gate.flag(sign,k,h));
                if(!wanted.equals(sprite(quad)))wrong++;
                int column=2+sign*k*(gate.out==NORTH||gate.out==EAST?-1:1);
                var patch=cloth[18-h][column]=uv(quad);
                patches.add(patch);
            }
            // Screen-space neighbours must share the exact texture boundary.
            // This also catches a mirrored companion flag and a reversed row.
            for(int j=0;j<12;j++)for(int i=0;i<5;i++){
                var patch=cloth[j][i];
                if(patch==null)continue;
                if(j>0&&cloth[j-1][i].bottom==patch.top)seams++;
                if(i>0&&cloth[j][i-1]!=null&&cloth[j][i-1].right==patch.left)seams++;
            }
            minUv=Math.min(minUv,patches.size());
        }
        var upper=gate.flag(1,0,18);
        var wool=ForgeRegistries.BLOCKS.getKey(mc.level.getBlockState(upper).getBlock());
        var top=sprite(face(mc,upper));
        var plain=sprite(face(mc,gate.arch()));
        check(wrong==0,"wrong exterior sprite "+wrong+"/"+(2*CELLS)+" expected="+wanted+" top="+top);
        check(minUv==CELLS,"distinct patches per banner="+minUv);
        check(seams==182,"shared texture boundaries "+seams+"/182");
        check(wool!=null&&plain.equals(wool.withPrefix("block/")),"arch wool remapped to "+plain);
        trace("COLOURS_CLOTH visit="+visit+" "+gate.city()+" upper="+upper.toShortString()+" wool="+wool+
            " sprite="+top+" uv="+minUv+" seams="+seams+" matched="+(2*CELLS-wrong)+" plain="+plain+
            " eye="+mc.player.getEyePosition());
    }
    private static void finish(Minecraft mc){
        mc.options.setCameraType(camera);mc.options.hideGui=wasHidden;mc.options.fov().set(oldFov);
        check(photos==CROWN+2&&liveChange&&restoredFlag,"expected ten photographs, live handover and restoration");
        trace("COLOURS_END photos="+photos+" ticks="+total+" errors="+errors);
        phase(8);
        Survey.complete(mc);
    }
    static void tick(Minecraft mc){
        if(!Survey.scratch.equals(world))begin(mc);
        age++;total++;
        if(pending)return;
        boolean chart=mc.screen instanceof CampaignScreen;
        if(stage<5&&(failure!=null||age>420||total>4300)){
            check(false,"stage="+stage+" "+(failure==null?"timeout":failure));
            failure=null;
            if(live(mc)&&home!=null)server(mc,SurveyColours::land);
            phase(5);return;
        }
        try{
            switch(stage){
                case 0 -> {
                    if(!chart||age<10)return;
                    server(mc,SurveyColours::prepare);phase(1);
                }
                case 1 -> {
                    var start=gate.approach();
                    mc.options.hideGui=true;mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.fov().set(54);
                    Net.send("foot",start.getX(),start.getZ());phase(2);
                }
                case 2 -> {
                    if(!live(mc)||age<8)return;
                    server(mc,SurveyColours::position);phase(3);
                }
                case 3 -> {
                    if(!live(mc))return;
                    look(mc,gate.out.getOpposite().toYRot(),0);
                    if(mc.player.getEyePosition().distanceToSqr(gate.eye())>.04||mismatch(mc.level)!=0){
                        stable=0;
                        if(age==300)trace("COLOURS_WAIT eye="+mc.player.getEyePosition()+" badWool="+mismatch(mc.level));
                        return;
                    }
                    if(++stable<48)return;
                    inspect(mc);
                    if(visit==HANDOVER&&gate.owner==6){
                        server(mc,SurveyColours::secede);
                        phase(3);return;
                    }
                    if(visit==HANDOVER){
                        check(mc.level.getEntity(watchman) instanceof Soldier s&&watch(s,Dominion.AMBER),
                            "sentry identity or shield changed incorrectly on client");
                    }
                    if(visit==REPAIRED)restoredFlag=true;
                    if(visit<=CROWN||visit==HANDOVER){capture("colours-"+gate.owner);photos++;}
                    server(mc,p->{
                        land(p);
                        require(mismatch(p.serverLevel())==0,"server wool differs from charter");
                        if(visit==HANDOVER){
                            require(p.serverLevel().getEntity(watchman) instanceof Soldier s&&watch(s,Dominion.AMBER),
                                "sentry identity or shield changed incorrectly on server");
                            liveChange=true;
                            trace("COLOURS_HANDOVER watchman="+watchman+" side="+gate.owner+" centre="+gate.city());
                        }
                    });
                    phase(4);
                }
                case 4 -> {
                    Net.send("open",0,0);
                    if(++visit<=REPAIRED)phase(0);else phase(6);
                }
                case 5 -> {
                    if(live(mc))Net.send("open",0,0);
                    phase(6);
                }
                case 6 -> {
                    if(!chart&&age<145)return;
                    server(mc,SurveyColours::restore);phase(7);
                }
                case 7 -> {
                    check(failure==null,"cleanup "+failure);
                    finish(mc);
                }
            }
        }catch(RuntimeException|AssertionError e){failure=e.toString();}
    }
    private SurveyColours(){}
}
