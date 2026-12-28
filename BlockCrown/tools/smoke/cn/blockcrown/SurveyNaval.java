package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalFleet;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import org.lwjgl.opengl.GL30;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.sim.Naval.*;
import static java.lang.Math.*;

/**
 * Development world only. Stage one arrival at the public square with the
 * original purse, three comrades and no boat. Buy and dispatch through the
 * actual market controls, then sail, board, refit, and lead a small squadron.
 * No staged damage, outcome, inventory changes, rewards or troop edits.
 */
final class SurveyNaval {
    private static int phase,age,frames,round,atHelm,boardFrames,presses;
    private static boolean entered,shot,turned,stopped,filled,overhead,clean,pressed,deckPhoto;
    private static boolean portRudder,starboardRudder;
    private static boolean screenFire;
    private static int beforeShipyard,thirdPort;
    private static volatile float atLock;
    private static volatile boolean bladesMet;
    private static volatile boolean waiting;
    private static volatile Throwable failed;
    private static volatile int firstToll,firstInvoice,currentDay;
    private static int ticket;
    private static float helmYaw;
    private static CameraType oldCamera;
    private static boolean oldGui;
    private static ListTag inventory;
    private static Vec3 home;
    private static GameType oldMode;
    private static void require(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static void next(int n){phase=n;age=0;}
    private static void drive(Minecraft mc,Consumer<ServerPlayer> action){
        waiting=true;
        SurveyTowns.drive(mc,p->{
            try{
                require(scratch!=null&&scratch.startsWith("Survey")&&p.getServer().getWorldPath(LevelResource.ROOT)
                    .toAbsolutePath().normalize().getFileName().toString().equals(scratch),"outside scratch world");
                action.accept(p);
            }catch(Throwable e){failed=e;}finally{waiting=false;}
        });
    }
    private static Campaign view(Minecraft mc){
        if(!(mc.screen instanceof CampaignScreen screen))return null;
        try{
            var field=CampaignScreen.class.getDeclaredField("c");field.setAccessible(true);
            return (Campaign)field.get(screen);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void saved(ServerPlayer p,Campaign c){
        CompoundTag file=CampaignData.get(p).save(new CompoundTag());
        var restored=CampaignData.load(file).state;
        var a=c.naval;var b=restored.naval;
        require(b.valid(restored)&&restored.mission.valid(restored)&&restored.roster.valid(restored),"invalid restored state");
        require(c.x==restored.x&&c.y==restored.y&&c.time==restored.time&&c.gold==restored.gold&&
            c.encounter==restored.encounter&&c.mission.serial==restored.mission.serial&&
            a.destination()==b.destination()&&a.hp()==b.hp()&&a.next()==b.next()&&
            a.promised()==b.promised()&&a.cargoValue()==b.cargoValue()&&a.escrow()==b.escrow()&&
            a.issued(c,30)==b.issued(restored,30)&&a.issued(c,35)==b.issued(restored,35)&&
            a.fleet.count()==b.fleet.count()&&a.fleet.hull(0)==b.fleet.hull(0)&&a.fleet.bow()==b.fleet.bow()&&
            a.fleet.belt()==b.fleet.belt()&&a.traffic.sales()==b.traffic.sales()&&a.traffic.raids()==b.traffic.raids()&&
            a.steps()==b.steps()&&a.deliveries()==b.deliveries()&&a.receipt().equals(b.receipt()),"save changed maritime ledger");
    }
    private static void stage(ServerPlayer p){
        var data=CampaignData.get(p);
        var c=data.state;
        require(c.seed==143748L&&p.level().dimension()==Level.OVERWORLD&&c.gold==200&&c.count()==3&&
            c.naval.boat()==0&&c.encounter<0&&!p.getPersistentData().contains(Battle.BACKUP),"not a fresh campaign");
        home=p.position();oldMode=p.gameMode.getGameModeForPlayer();
        inventory=p.getInventory().save(new ListTag());
        var port=Realm.PLACES[30];
        c.setFoot(port.bx(),port.bz(),true);
        require(c.here==30&&c.paused,"bad port fixture");
        data.setDirty();saved(p,c);Net.sendView(p,c,0);
        trace("NAVAL_PORT fixture=windward-square seed="+c.seed+" gold="+c.gold+" crew="+c.count());
    }
    private static void send(Campaign c,int code){
        var q=c.naval.offer(c,code);
        require(q.enabled(),"unavailable command "+code+" "+q.block());
        Net.send("naval",q.code(),q.stamp());
    }
    private static void confirmVoyage(Minecraft mc){
        var s=(CampaignScreen)mc.screen;
        var panel=SurveyMarketPanel.bounds(s);
        int x=panel.x(),y=panel.y(),w=panel.w(),h=panel.h();
        require(s.mouseClicked(x+w/2,y+h-14,0),"missing harbour button");
    }
    private static void shipyard(Minecraft mc,int op){
        var page=(CampaignScreen)mc.screen;
        var panel=SurveyMarketPanel.bounds(page);
        int x=panel.x(),y=panel.y(),w=panel.w();
        int tx=op==0?x+w-70:op==NavalFleet.BELT?x+w*3/4:x+w/4;
        int ty=y+25+(op==0?7:op==NavalFleet.BUILD?60:40);
        require(page.mouseClicked(tx,ty,0),"missing shipyard button "+op);
    }
    private static void inspectFight(ServerPlayer p,int serial){
        Campaign c=CampaignData.get(p).state;
        require(c.mission.type==FieldMission.NAVAL&&c.mission.serial==serial&&c.naval.afloat()&&
            c.naval.threatened()&&c.naval.escort()&&c.encounter==c.parties.size()-1,"bad encounter token");
        var map=Terrain.atlas(c.seed);
        require(map.kind((int)c.x,(int)c.y)==Terrain.WATER,"land encounter");
        saved(p,c);
        trace("NAVAL_ENCOUNTER serial="+serial+" x="+c.x+" y="+c.y+" own="+c.mission.allowed(c)+" foes="+c.mission.forecast(c));
    }
    private static NavalShip ship(Minecraft mc,int kind){
        for(Entity e:mc.level.entitiesForRendering())if(e instanceof NavalShip s&&!s.isRemoved()&&s.kind()==kind)return s;
        return null;
    }
    private static void fleet(ServerPlayer p){
        var c=CampaignData.get(p).state;
        int[] boats=new int[5];
        int own=0,enemies=0,detached=0;
        require(p.getVehicle() instanceof NavalShip&&p.getPersistentData().contains(Battle.BACKUP),"missing helm or player backup");
        for(Entity e:p.serverLevel().getAllEntities())if(!e.isRemoved()){
            if(e instanceof NavalShip n&&n.kind()<NavalDuel.SHIPS){
                boats[n.kind()]++;
                require(n.getTags().contains(Battle.MOUNT),"unowned hull");
                if(n.kind()==0)require(hypot(n.getX()-Terrain.blockX(c.x),n.getZ()-Terrain.blockZ(c.y))<64,"wrong sea patch");
            }
            if(e instanceof Soldier s&&s.isAlive()){
                require(s.getVehicle() instanceof NavalShip n&&(s.friendly()?n.kind()==0||n.cutter():n.kind()==1),"crew seat");
                if(((NavalShip)s.getVehicle()).cutter())detached++;
                if(s.friendly()){require(s.rosterId>0,"unregistered crew");own++;}
                else enemies++;
            }
        }
        require(boats[0]==1&&boats[1]==1&&boats[2]==1&&own==c.mission.allowed(c)&&enemies==c.mission.forecast(c),"wrong fleet size");
        int wing=boats[3]+boats[4];
        require(wing==c.naval.fleet.manned(c)&&detached==2*wing,"duplicate crew "+detached);
        trace("NAVAL_FLEET ships="+(3+wing)+" own="+own+" detached="+detached+" foes="+enemies+" location="+p.blockPosition());
    }
    private static void floor(ServerPlayer p){
        int plates=0,posts=0,deck=0,fighters=0;
        atLock=health(p);
        NavalShip a=null,b=null;
        double top=NavalShip.WATER+NavalShip.DECK;
        for(Entity e:p.serverLevel().getAllEntities())if(!e.isRemoved()){
            if(e instanceof NavalShip n)switch(n.kind()){
                case NavalShip.FLOOR->{require(n.canBeCollidedWith()&&!n.isPickable(),"floor flags");plates++;}
                case NavalShip.POST->posts++;
                case NavalDuel.OWN->a=n;
                case NavalDuel.RAIDER->b=n;
            }
            if(e instanceof Soldier s&&s.isAlive()){
                fighters++;
                if(!s.isPassenger()&&abs(top-s.getY())<.23)deck++;
            }
        }
        require(plates==16&&posts==2&&a!=null&&b!=null&&a.locked()&&b.locked(),"missing deck "+plates+"/"+posts);
        require(!p.isPassenger()&&abs(top-p.getY())<.21&&p.onGround(),"captain off deck "+p.position());
        require(deck>=fighters-1&&fighters>1,"crew off deck "+deck+"/"+fighters);
        double mx=(a.getX()+b.getX())*.5,mz=(a.getZ()+b.getZ())*.5;
        for(int i=-6;i<=6;i++)for(int j=-6;j<=6;j++){
            var cell=new AABB(mx+i-.24,top-.08,mz+j-.24,mx+i+.24,top-.005,mz+j+.24);
            boolean acrossX=abs(a.getX()-b.getX())>abs(a.getZ()-b.getZ());
            boolean wet=(acrossX?i:j)==0&&abs(acrossX?j:i)<4;
            require(p.level().getEntityCollisions(p,cell).isEmpty()==wet,"wrong support at "+i+","+j);
        }
        trace("NAVAL_BOARD floor="+plates+" posts="+posts+" checked=169 water=7 onDeck="+deck+" captainGround=true");
    }
    private static void restored(ServerPlayer p){
        var c=CampaignData.get(p).state;
        require(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&
            p.position().distanceTo(home)<.3&&p.gameMode.getGameModeForPlayer()==oldMode&&
            inventory.equals(p.getInventory().save(new ListTag())),"lost return state");
        require(c.encounter<0&&!c.mission.active()&&c.naval.sailing()&&c.paused&&!c.naval.threatened(),"unsettled encounter");
        int fought=0;
        for(var soldier:c.roster.people(c))if(soldier.fights>0)fought++;
        require(fought>0,"no real roster credit");
        for(Entity e:p.getServer().getLevel(Battle.DIM).getAllEntities())
            require(e.isRemoved()||!(e instanceof Soldier||e instanceof NavalShip||e.getTags().contains(Battle.MOUNT)),"stale field "+e);
        saved(p,c);
        trace("NAVAL_RETURN backup=false actors=0 fought="+fought+" result="+c.naval.receipt());
    }
    private static float health(ServerPlayer p){
        float value=p.getHealth();
        for(Entity e:p.serverLevel().getAllEntities())if(e instanceof Soldier s&&s.isAlive())value+=s.getHealth();
        return value;
    }
    private static void aboard(ServerPlayer p){
        float left=health(p);
        require(left<atLock,"no combat after boarding "+left+" / "+atLock);
        bladesMet=true;
        trace("NAVAL_BLADES decrease="+(atLock-left)+" hp="+p.getHealth());
    }
    private static void press(Minecraft mc,String action){
        for(KeyMapping key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown."+action)){
            require(!key.isUnbound(),"unbound "+action);KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("mapping missing "+action);
    }
    private static void steer(Minecraft mc,boolean ahead,boolean astern,boolean left,boolean right){
        mc.options.keyUp.setDown(ahead);mc.options.keyDown.setDown(astern);
        mc.options.keyLeft.setDown(left);mc.options.keyRight.setDown(right);
    }
    // Capture the very same render pass on either side of Horizon's normal
    // priority AFTER_TRANSLUCENT_BLOCKS hook. No world mutation or shader
    // settings change. In particular this does not alter the camera, light,
    // animation clock, ship transforms, vanilla water or player position.
    private static final Consumer<RenderLevelStageEvent> RAW=e->water(e,false), LAYER=e->water(e,true);
    private static boolean watching;
    private static int pair,profile;
    private static float[] sky;
    private static void inspect(boolean enable){
        if(watching==enable)return;
        watching=enable;
        if(enable){
            pair=profile=0;
            MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST,false,RenderLevelStageEvent.class,RAW);
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST,false,RenderLevelStageEvent.class,LAYER);
        }else{
            sky=null;
            MinecraftForge.EVENT_BUS.unregister(RAW);
            MinecraftForge.EVENT_BUS.unregister(LAYER);
        }
    }
    private static void water(RenderLevelStageEvent e,boolean layer){
        if(!watching||boardFrames<19||pair>=2)return;
        var mc=Minecraft.getInstance();
        if(mc.level==null||!(mc.getCameraEntity() instanceof ArmorStand))return;
        if(layer&&pair==0){
            if(profile==0&&e.getStage()==RenderLevelStageEvent.Stage.AFTER_SKY){
                profile++;
                slice(mc,e,"sky");
            }else if(profile==1&&e.getStage()==RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS){
                profile++;
                slice(mc,e,"bed");
            }
        }
        if(pair!=(layer?1:0)||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
        slice(mc,e,layer?"water":"no-layer");
        pair++;
        if(!layer)return;
        // Check only columns already loaded by the regular client camera.
        Vec3 p=e.getCamera().getPosition(),to=mc.player.position().subtract(p);
        StringBuilder depths=new StringBuilder();
        var block=new BlockPos.MutableBlockPos();
        for(int i=0;i<=4;i++){
            var spot=p.add(to.scale(i/4d));
            int x=(int)Math.floor(spot.x),z=(int)Math.floor(spot.z);
            if(mc.level.getChunkSource().getChunkNow(x>>4,z>>4)==null){depths.append(" -");continue;}
            int y=Terrain.SEA;
            while(y>=mc.level.getMinBuildHeight()&&mc.level.getFluidState(block.set(x,y,z)).is(FluidTags.WATER))y--;
            depths.append(" ").append(Terrain.SEA-y);
        }
        trace("NAVAL_WATER sameFrame=true eye="+p+" hero="+mc.player.blockPosition()+" sea="+Terrain.SEA+
            " view="+mc.options.renderDistance().get()+" depths="+depths);
    }
    // Positive view-axis distances at a column left of the ships. Compare
    // the same native Z before solid geometry, before water and after water.
    // Horizon uses a second projection, so retain both interpretations.
    private static void slice(Minecraft mc,RenderLevelStageEvent e,String layer){
        var target=mc.getMainRenderTarget();
        int back=GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int x=target.width/6,rows=target.height;
        float[] values=new float[rows];
        try{
            if(back!=target.frameBufferId)GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,target.frameBufferId);
            GL30.glReadPixels(x,0,1,rows,GL30.GL_DEPTH_COMPONENT,GL30.GL_FLOAT,values);
            if("sky".equals(layer)||"bed".equals(layer)){
                int bottom=rows/4,width=target.width,count=bottom*width;
                float[] lower=new float[count];
                GL30.glReadPixels(0,0,width,bottom,GL30.GL_DEPTH_COMPONENT,GL30.GL_FLOAT,lower);
                if("sky".equals(layer))sky=lower;
                else if(sky!=null&&sky.length==count){
                    int pixels=0;
                    for(int i=0;i<count;i++)if(sky[i]-lower[i]>1.e-6f)pixels++;
                    trace("NAVAL_DEPTH foregroundBed="+pixels+"/"+count+" lowerQuarter=true");
                    sky=null;
                }
            }
        }finally{
            if(back!=target.frameBufferId)GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,back);
        }
        var z=e.getProjectionMatrix();
        var depths=new StringBuilder();
        for(int k=1;k<=15;k++){
            int y=rows*k/60;
            double d=values[y]*2d-1;
            depths.append(" ").append(rows-y-1).append("=").append(round(z.m32()/(d+z.m22())))
                .append("/").append(d<1?round(.056/(1-d)):-1L);
        }
        trace("NAVAL_DEPTH "+layer+" x="+x+" projection="+z.m22()+","+z.m32()+" near/sky"+depths);
        Screenshot.grab(mc.gameDirectory,"v4-naval-"+layer+".png",target,m->trace(m.getString()));
    }
    private static void reset(Minecraft mc){
        inspect(false);
        steer(mc,false,false,false,false);
        if(mc.player!=null&&mc.getCameraEntity()!=mc.player)mc.setCameraEntity(mc.player);
        mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
    }
    private static void camera(Minecraft mc,boolean close){
        NavalShip a=ship(mc,0),b=ship(mc,1);
        if(a==null||b==null)return;
        Vec3 center=a.position().lerp(b.position(),close?.48:.42);
        Vec3 axis=b.position().subtract(a.position()).normalize();
        Vec3 across=new Vec3(-axis.z,0,axis.x);
        var tender=ship(mc,NavalDuel.MERCHANT);
        if(!close&&tender!=null)center=center.lerp(tender.position(),.23);
        Vec3 eye=center.add(across.scale(close?14:42)).add(axis.scale(close?-6:-12)).add(0,close?7:12,0);
        var stand=new ArmorStand(mc.level,eye.x,eye.y,eye.z);
        Vec3 to=center.add(0,close?2.35:4.1,0).subtract(stand.getEyePosition());
        stand.setYRot(stand.yRotO=(float)toDegrees(atan2(-to.x,to.z)));
        stand.yHeadRot=stand.yHeadRotO=stand.getYRot();
        stand.setXRot(stand.xRotO=(float)toDegrees(atan2(-to.y,to.horizontalDistance())));
        stand.xo=eye.x;stand.yo=eye.y;stand.zo=eye.z;
        mc.options.hideGui=true;
        mc.setCameraEntity(stand);
    }
    private static void sailing(Minecraft mc){
        if(!live(mc))return;
        var n=ship(mc,NavalDuel.OWN);
        if(n==null)return;
        if(n.locked()&&!mc.player.isPassenger()){
            require(round==1,"unexpected boarding on the range trial");
            if(++boardFrames==1){reset(mc);press(mc,"charge");}
            if(boardFrames==11)drive(mc,SurveyNaval::floor);
            if(boardFrames==15){camera(mc,true);inspect(true);}
            if(boardFrames==25){capture("naval-boarding");deckPhoto=true;}
            if(boardFrames==29){
                if(pair!=2)trace("NAVAL_WATER missing frame count="+pair);
                reset(mc);mc.getToasts().clear();
                var enemy=ship(mc,NavalDuel.RAIDER);
                if(enemy!=null){
                    Vec3 to=enemy.position().subtract(mc.player.position());
                    mc.player.setYRot((float)toDegrees(atan2(-to.x,to.z)));
                    mc.player.setXRot(6);
                }
            }
            if(boardFrames==45)capture("naval-melee");
            if(boardFrames==60)drive(mc,SurveyNaval::aboard);
            if(boardFrames==73||boardFrames==79)press(mc,"map");
            return;
        }
        if(mc.player.getVehicle()!=n)return;
        if(!entered){
            helmYaw=n.getYRot();entered=true;
            drive(mc,SurveyNaval::fleet);
        }
        atHelm++;
        if(atHelm==2||atHelm==30||atHelm==65||atHelm==112)mc.getToasts().clear();
        if(round==2){
            require(n.winch()&&n.belt()&&n.escorts()==1,"missing flagship equipment");
            steer(mc,false,true,n.bearing()< -35,n.bearing()>35);
            if(n.fire()&&atHelm%4==0)press(mc,"bash");
            NavalShip cutter=ship(mc,NavalDuel.CUTTER);
            if(cutter!=null&&cutter.reload()>66)screenFire=true;
            if(atHelm==15)press(mc,"charge");
            if(atHelm==27)camera(mc,false);
            if(atHelm==46)capture("naval-flotilla");
            if(atHelm==49)reset(mc);
            if(atHelm==75)capture("naval-watch");
        }else if(round==0){
            // Reduce canvas, make a short turn, then reverse the turn.
            // The bow gun still has to lead and hit a moving hull.
            steer(mc,false,true,atHelm>=11&&atHelm<19||atHelm>=25&&n.bearing()< -35,
                atHelm>=3&&atHelm<11||atHelm>=25&&n.bearing()>35);
            if(n.canvas()<=4)stopped=true;
            if(n.rudder()>.2)starboardRudder=true;
            if(n.rudder()<-.2)portRudder=true;
            if(abs(net.minecraft.util.Mth.wrapDegrees(n.getYRot()-helmYaw))>2.4)turned=true;
            if(n.fire()&&atHelm%4==0&&n.enemyHP()>0){press(mc,"bash");presses++;}
            if(n.enemyHP()>0&&n.enemyHP()<n.enemyMax())shot=true;
            if(atHelm==35)capture("naval-helm");
            if(atHelm==43){camera(mc,false);overhead=true;}
            if(atHelm==54&&overhead){capture("naval-bay");clean=true;}
            if(atHelm==58)reset(mc);
            if(atHelm==122)capture("naval-bolts");
        }else{
            steer(mc,!n.hauling()&&!n.locked(),false,false,false);
            if(n.canvas()>85)filled=true;
            if(n.board()&&atHelm%3==0){press(mc,"bash");pressed=true;}
            if(n.hauling()&&!overhead){overhead=true;capture("naval-hooks");}
        }
    }
    private static void run(Minecraft mc){
        if(failed!=null)throw new AssertionError(failed);
        if(waiting)return;
        Campaign c=view(mc);
        age++;
        if(++frames>3900||age>1300)throw new AssertionError("stalled at "+phase+" age="+age+" "+status(mc,c));
        switch(phase){
            case 0->{
                if(c==null)return;
                oldCamera=mc.options.getCameraType();oldGui=mc.options.hideGui;
                reset(mc);drive(mc,SurveyNaval::stage);next(1);
            }
            case 1->{
                if(c==null||c.here!=30||age<5)return;
                ((CampaignScreen)mc.screen).keyPressed(70,0,0);
                ((CampaignScreen)mc.screen).showPage(2);next(2);
            }
            case 2->{if(c!=null&&age>=6&&SurveyMarketPanel.harbour((CampaignScreen)mc.screen))next(3);}
            case 3->{
                if(c==null||age<7)return;
                capture("naval-wharf");confirmVoyage(mc);next(4);
            }
            case 4->{
                if(c==null||c.naval.boat()!=1||age<10)return;
                require(c.gold==136&&c.naval.moored()==30,"boat purchase");
                var offer=c.naval.offer(c,sail(35,CONVOY));
                firstToll=offer.income();firstInvoice=offer.cargoValue();
                require(firstInvoice>0&&firstToll>0&&offer.escrow()==firstInvoice+firstToll,"no funded charter");
                capture("naval-freight");
                Net.send("speed",1,0);confirmVoyage(mc);next(5);
            }
            case 5->{
                if(c==null||!c.naval.sailing())return;
                require(c.naval.escort()&&c.naval.destination()==35,"wrong charter");
                require(c.naval.cargoValue()==firstInvoice&&c.naval.escrow()==firstInvoice+firstToll,"invoice changed at sea");
                if(c.naval.afloat()&&c.encounter<0){
                    Net.send("pause",0,0);next(6);
                }
            }
            case 6->{
                if(c==null||!c.paused||age<8)return;
                require(c.encounter<0&&c.naval.valid(c),"anchorage");
                if(age==8)((CampaignScreen)mc.screen).keyPressed(70,0,0);
                if(age>=18){
                    capture("naval-route");
                    drive(mc,p->saved(p,CampaignData.get(p).state));
                    Net.send("speed",4,0);Net.send("pause",0,0);next(7);
                }
            }
            case 7->{
                if(c==null||!c.mission.active())return;
                ticket=c.mission.serial;drive(mc,p->inspectFight(p,ticket));next(8);
            }
            case 8->{
                if(c==null||age<10)return;
                if(round==0)capture("naval-contact");
                require(c.mission.serial==ticket&&c.mission.type==FieldMission.NAVAL,"confirmation");
                Net.send("fight",ticket,FieldMission.NAVAL);next(9);
            }
            case 9->{
                // A hidden development window can acquire a pause/chat screen
                // while the level changes. Never dismiss loading or error UI.
                if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){
                    trace("NAVAL_RESUME "+status(mc,c));
                    mc.setScreen(null);
                    return;
                }
                if(!entered){
                    if(age==35||age==90||age==160){
                        trace("NAVAL_LOADING "+status(mc,c));
                        if(age==90)capture("naval-loading");
                        drive(mc,p->trace("NAVAL_SERVER dim="+p.level().dimension().location()+" player="+p.blockPosition()+
                            " atHelm="+(p.getVehicle() instanceof NavalShip)+" ticket="+CampaignData.get(p).state.mission.serial));
                    }
                    if(age>210)throw new AssertionError("no helm "+status(mc,c));
                    if(c!=null&&c.mission.active())return;
                }
                if(c==null){sailing(mc);return;}
                if(!entered)throw new AssertionError("field failed to deploy "+c.message);
                trace("NAVAL_FIELD_END "+status(mc,c)+" helm="+atHelm+" board="+boardFrames+" result="+c.naval.receipt());
                require(!c.mission.active()&&mc.level.dimension()==Level.OVERWORLD,"unresolved field "+c.message);
                reset(mc);
                if(round==0){
                    require(portRudder&&starboardRudder,"helm A="+portRudder+" D="+starboardRudder);
                    require(shot&&turned&&stopped&&clean&&c.naval.victories()==1,"range trial shot="+shot+" turn="+turned+" trim="+stopped+" "+c.message);
                    trace("NAVAL_RANGE hit=true turn=true lowered=true keys=ADS+R orders="+presses+" hull="+c.naval.hp());
                }else if(round==1)require(filled&&pressed&&deckPhoto&&bladesMet,"boarding trial sail="+filled+" hook="+pressed+" deck="+deckPhoto+" damage="+bladesMet);
                else{
                    require(screenFire&&c.naval.victories()>=2,"no covering fire or victory");
                    trace("NAVAL_SQUADRON volley=true roster="+c.count()+" flagship="+c.naval.hp()+" cutter="+c.naval.fleet.hull(0));
                }
                drive(mc,SurveyNaval::restored);next(10);
            }
            case 10->{
                if(c==null||age<6)return;
                require(c.naval.sailing()&&c.paused,"voyage must wait for player");
                // Replaying this ticket must not settle the same fight twice.
                Net.send("withdraw",ticket,FieldMission.NAVAL);
                Net.send("pause",0,0);next(11);
            }
            case 11->{
                if(c==null||c.naval.sailing())return;
                if(round==0){
                    require(c.here==35&&c.naval.deliveries()==1&&c.naval.escrow()==0&&c.gold==136+8+firstToll,"unpaid or duplicate escort "+c.gold);
                    trace("NAVAL_DELIVERY port="+c.here+" gold="+c.gold+" toll="+firstToll+" cargo="+firstInvoice+" held="+c.naval.escrow());
                    if(c.naval.hp()<c.naval.maxHull())send(c,REPAIR);
                    next(12);
                }else{
                    require(Naval.port(c.here)&&c.naval.moored()==c.here&&c.naval.victories()+c.naval.defeats()==round+1,"lost ship");
                    drive(mc,p->saved(p,CampaignData.get(p).state));next(round==1?13:21);
                }
            }
            case 12->{
                if(c==null||c.naval.hp()<c.naval.maxHull())return;
                round=1;overhead=entered=false;atHelm=0;send(c,sail(30,CONVOY));next(7);
            }
            case 13->{
                if(c==null||age<8)return;
                capture("naval-return");
                // A cancelled convoy still occupies this harbour's daily
                // dispatch. Use real repair time instead of editing the clock.
                currentDay=c.day();
                if(c.naval.hp()<c.naval.maxHull())send(c,CAREEN);
                else Net.send("wait",24,0);
                next(22);
            }
            case 22->{
                if(c==null||age<8||!c.paused||c.waitUntil>=0||c.day()<=currentDay)return;
                require(!c.naval.issued(c,c.here)&&c.naval.hp()==c.naval.maxHull(),"no fresh sailing");
                if(c.count()<3)Net.send("hire",3-c.count(),0);
                next(23);
            }
            case 23->{
                if(c==null||age<9||!c.paused||c.waitUntil>=0)return;
                require(c.count()>=3,"missing sailors after withdrawal");
                if(c.gold<168){
                    if(c.lastWork!=c.day())Net.send("work",0,0);
                    else if(c.cargo[0]>c.dailyFood()&&c.sites.get(c.here).space(0)>0&&
                        c.sites.get(c.here).cash>=c.sites.get(c.here).sell(0))Net.send("sell",0,1);
                    else throw new AssertionError("shipyard short of funds "+c.gold);
                    next(23);return;
                }
                trace("NAVAL_SHIPYARD_PREP day="+c.day()+" crew="+c.count()+" gold="+c.gold);
                next(14);
            }
            case 14->{
                if(c==null||age<9||c.naval.hp()<c.naval.maxHull())return;
                require(c.count()>=3&&c.gold>=168,"need three sailors and shipyard fee: "+c.count()+" / "+c.gold);
                thirdPort=c.here==35?30:35;beforeShipyard=c.gold;
                ((CampaignScreen)mc.screen).showPage(2);next(15);
            }
            case 15->{if(c!=null&&age>=5&&SurveyMarketPanel.harbour((CampaignScreen)mc.screen))next(16);}
            case 16->{if(c!=null&&age>=5){shipyard(mc,0);next(17);}}
            case 17->{if(c!=null&&age>=5){shipyard(mc,NavalFleet.BOW);next(18);}}
            case 18->{if(c!=null&&age>=6&&c.naval.fleet.bow()){shipyard(mc,NavalFleet.BELT);next(19);}}
            case 19->{if(c!=null&&age>=6&&c.naval.fleet.belt()){shipyard(mc,NavalFleet.BUILD);next(20);}}
            case 20->{
                if(c==null||age<9||c.naval.fleet.count()==0)return;
                require(c.gold==beforeShipyard-168&&c.naval.fleet.manned(c)==1,"wrong shipyard account");
                capture("naval-shipyard");
                trace("NAVAL_SHIPYARD spent=168 bow=true belt=true cutter=1 money="+c.gold);
                round=2;overhead=entered=false;atHelm=0;
                send(c,sail(thirdPort,CONVOY));next(7);
            }
            case 21->{
                if(c==null||age<8)return;
                require(c.here==thirdPort&&c.naval.deliveries()>=2&&c.naval.fleet.count()==1,"squadron failed to return");
                mc.options.setCameraType(oldCamera);mc.options.hideGui=oldGui;
                trace("NAVAL_OK sorties=3 paid="+c.naval.deliveries()+" hull="+c.naval.hp()+" port="+c.here+" reload=true errors=0");
                Survey.complete(mc);
            }
            default->throw new AssertionError();
        }
    }
    private static String status(Minecraft mc,Campaign c){
        var vessel=mc.level==null?null:ship(mc,NavalDuel.OWN);
        var seat=mc.player==null?null:mc.player.getVehicle();
        return "age="+age+" screen="+(mc.screen==null?"none":mc.screen.getClass().getSimpleName())+
            " dim="+(mc.level==null?"none":mc.level.dimension().location())+" pause="+mc.isPaused()+
            " player="+(mc.player==null?"none":mc.player.blockPosition())+" time="+(mc.level==null?-1:mc.level.getGameTime())+
            " vehicle="+(seat==null?"none":seat.getId())+" ship="+(vessel==null?"none":vessel.getId())+
            " ticket="+(c==null?"-":c.mission.serial+" "+c.message);
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable problem){
            reset(mc);
            trace("NAVAL_ERROR phase="+phase+" round="+round+" helm="+atHelm+" board="+boardFrames+" "+problem);
            problem.printStackTrace();mc.stop();
        }
    }
}
