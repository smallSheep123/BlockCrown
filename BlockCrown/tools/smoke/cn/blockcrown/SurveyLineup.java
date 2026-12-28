package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.Lineup.*;
import static org.lwjgl.glfw.GLFW.*;

/** B -> standing orders -> fresh server save -> actual open-field deployment.
 * No mob placement or AI edits. The overview camera never moves the player. */
final class SurveyLineup {
    private enum Stage { TRAIN, RESERVE, DEPLOY, RESTORE }
    private static final int X=7025,Z=5236;
    private static Campaign before;
    private static CompoundTag opening;
    private static ListTag inventory;
    private static volatile String fault;
    private static volatile int loads,confirmed;
    private static volatile FieldPlan plan;
    private static int seal,portraits,age,phase,cursor,number,marked,relief;
    private static CameraType camera;
    private static boolean hud;
    private static int[] leaders;
    private static void prepare(Campaign c){
        c.troops=new int[]{3,6,4,4};c.company.issued=c.company.contracts=15;
        c.gear.color=2;c.gear.worn=new int[]{3,3,2,2,0};c.battles=20;
        c.xp=17;c.renown=60;c.morale=86;c.cargo[0]=45;
        // Real roster entries, including the three soldiers on the original roll.
        for(var m:c.roster.people(c))m.fights=m.together=3+m.id;
        check(c.roster.valid(c)&&c.count()==17,"invalid muster");
    }
    private static void server(ServerPlayer p,Stage stage){
        try{
            var server=p.getServer();
            check(server!=null&&"lineup".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a disposable survey world");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.paused&&data.state.seed==143748L&&data.state.encounter<0&&
                !data.state.mission.active(),"unsafe change");
            if(stage==Stage.TRAIN){
                check(data.state.battles==0,"expected clean save");
                opening=data.save(new CompoundTag());inventory=p.getInventory().save(new ListTag());
            }
            var prepared=CampaignData.load(stage==Stage.RESTORE?opening.copy():data.save(new CompoundTag()));
            var c=prepared.state;
            switch(stage){
                case TRAIN -> prepare(c);
                case RESERVE -> {
                    var m=c.roster.get(c,c.lineup.leader(BOW));
                    check(m!=null&&m.member<0&&m.status==Roster.READY&&m.role==2,"missing bow captain");
                    m.wounds++;m.lastWound=c.day();m.status=Roster.WOUNDED;
                    c.troops[2]--;c.company.wounded[2]++;
                }
                case DEPLOY -> {
                    var m=c.roster.get(c,2);
                    c.command("soldier",m.id,Barracks.ticket(c,m,Barracks.PLAIN));
                    check(!m.issued(c)&&c.company.uses(0)&&c.company.extra(c)==15,"individual uniform not signed");
                    c.setFoot(X,Z,false);
                    var foe=Dominion.lord(c,3);
                    foe.count=19;foe.x=c.x;foe.y=c.y+26./Terrain.SCALE;foe.camp=-1;
                    c.encounter=c.parties.indexOf(foe);
                    check(c.here<0&&c.defence()<0&&c.count()==16&&c.career.support(c)==0,"no field");
                }
                case RESTORE -> {
                    check(data.state.battles==21&&inventory.equals(p.getInventory().save(new ListTag())),
                        "battle, inventory or return not settled");
                    for(int g=FOOT;g<=HORSE;g++)check(data.state.lineup.leader(g)==leaders[g],"temporary commission became permanent");
                }
            }
            var stored=CampaignData.load(prepared.save(new CompoundTag()));
            for(int g=FOOT;g<=HORSE;g++)
                check(stored.state.lineup.leader(g)==c.lineup.leader(g)&&stored.state.lineup.order(g)==c.lineup.order(g),
                    "opening changed on load");
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),stored);
            check(CampaignData.get(p)==stored,"cannot restore");
            stored.setDirty();loads++;Net.sendView(p,stored.state,0);
        }catch(AssertionError|RuntimeException e){fault=e.toString();}
    }
    private static void stage(Stage stage){
        act("server "+stage,v->{before=v.c;SurveyTowns.drive(v.mc,p->server(p,stage));});
        waitFor("install "+stage,v->{check(fault==null,fault);return v.c!=before;});
    }
    private static Object book(View v){
        check(tab(v.map,"ARMY"),"expected army");
        var army=read(v.map,"army");
        check(number(army,"page")==6,"expected lineup");
        return read(army,"lineup");
    }
    private static String groupLabel(View v,int key){return division(key)+" "+count(v.c,key)+" 人";}
    private static void actor(View v,int group,boolean acting){
        var panel=book(v);
        check(number(panel,"group")==group,"wrong division");
        int id=((int[])read(panel,"nominee"))[group];
        var man=acting?v.c.lineup.leading(v.c,group):v.c.roster.get(v.c,id);
        check(eligible(man,group)&&acting==(id!=man.id),"wrong officer");
        var actor=(Soldier)read("ConversationActor","current");
        check(actor!=null&&actor.getId()==-16400&&actor.visage()==man.visage(v.c)&&
            actor.comrade()==man.member&&actor.equipped()&&actor.unitClass()==man.role,"wrong face, seat or gear");
        check(v.mc.level.getEntity(actor.getId())==null,"visible actor is live");
        if(acting)check(v.ink.stream().anyMatch(i->i.text().contains("养伤")),"absent captain not explained");
        portraits++;
    }
    private static void commission(int group,int order,String picture){
        if(group!=FOOT){
            act("open "+division(group),v->v.click(groupLabel(v,group)));
            act("select officer",v->press(v.map,GLFW_KEY_DOWN));
        }
        act("standing order "+name(order),v->{
            actor(v,group,false);leaders[group]=((int[])read(book(v),"nominee"))[group];
            v.click(name(order));
        });
        act("commit "+division(group),v->{
            check(v.c.lineup.leader(group)==0&&v.c.lineup.order(group)==CHARGE,"preview posted an order");
            before=v.c;photo(picture);
            var confirm=v.button("确认部署");confirm.hit(v.map);confirm.hit(v.map);
        });
        waitFor("new commission",v->{
            if(before==v.c)return false;
            check(v.c.lineup.leader(group)==leaders[group]&&v.c.lineup.order(group)==order,"no confirmation");
            check(before.xp==v.c.xp&&before.gold==v.c.gold&&before.wages()==v.c.wages()&&
                Arrays.equals(before.troops,v.c.troops),"commission changed payroll");
            actor(v,group,false);v.require("已部署");seal++;return true;
        });
    }
    private static void plan(){
        opening=null;fault=null;loads=confirmed=seal=portraits=age=phase=0;leaders=new int[4];
        size(true,false);
        act("open b",v->press(v.map,GLFW_KEY_B));
        act("open small",v->{v.require("征兵升级");v.click("布阵");});
        act("untrained",v->{v.require("无熟手");photo("green");v.click(groupLabel(v,HORSE));});
        act("empty",v->v.click("包抄"));
        act("no empty orders",v->{v.require("暂不可用");v.click("名册");});
        stage(Stage.TRAIN);
        act("choose selected veteran",v->v.click("布阵"));
        commission(FOOT,WALL,"wall-small");
        size(true,true);
        commission(BOW,LOOSE,"bows-small-serif");
        size(false,false);
        commission(HORSE,HOLD,"horse");
        stage(Stage.RESERVE);
        act("read restoration",v->v.click(groupLabel(v,BOW)));
        act("acting appointment",v->{
            actor(v,BOW,true);photo("substitute");v.click("野战布阵");
        });
        act("back to map",v->press(v.map,GLFW_KEY_B));
        stage(Stage.DEPLOY);
        act("enter ordinary field",v->{
            check(v.c.encounter>=0,"encounter not installed");
            camera=v.mc.options.getCameraType();hud=v.mc.options.hideGui;
            phase=1;cursor=0;Net.send("fight",0,0);
        });
        waitFor("campaign return",v->{
            check(fault==null,fault);
            return v.c.battles==21&&v.c.encounter<0;
        });
        stage(Stage.RESTORE);
        act("review",v->{
            check(seal==3&&loads==4&&portraits==7&&v.c.battles==0&&!v.c.lineup.active()&&confirmed==3,
                "incomplete lineup proof");
        });
    }
    private static void inspect(ServerPlayer p,int round){
        try{
            if(confirmed>=round||p.level().dimension()!=Battle.DIM)return;
            var field=CampaignServer.class.getDeclaredField("FIELDS");field.setAccessible(true);
            var fight=(Battle)((Map<?,?>)field.get(null)).get(p.getUUID());
            check(fight!=null,"no active session");
            int selected=number(fight,"selected");
            if(selected!=(round==2?FOOT:0))return;
            var c=CampaignData.get(p).state;
            var board=(FieldLineup)read(fight,"lineup");
            var ground=(FieldPlan)read(fight,"plan");
            check(board!=null&&!ground.choke(),"expected open field");
            var identity=new HashSet<Integer>();
            int count=0,captains=0,acting=0,personal=0;
            for(var s:p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(90))){
                if(!s.friendly())continue;
                int g=group(s.role);
                int expected=round==3?CHARGE:round==2&&g==FOOT?FOLLOW:board.formation.order(g);
                if(round>1&&fight.fieldOrder(s)!=expected)return;
                check(fight.fieldOrder(s)==expected,"initial order "+s.getName().getString());
                var m=c.roster.get(c,s.rosterId);
                check(m!=null&&m.role==s.role&&m.status==Roster.READY&&s.visage()==m.visage(c)&&
                    identity.add(m.id)&&s.rosterId!=leaders[BOW],"wrong person or wounded on the field");
                boolean kit=m.issued(c);
                check(s.equipped()==kit&&s.getMaxHealth()==TroopKit.health(m.role,kit,m.fights)&&
                    s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).getBaseValue()==TroopKit.armour(m.role,kit),
                    "appearance and combat attributes disagree "+m.id);
                if(kit!=c.company.uses(m.role))personal++;
                if(s.rosterId==c.lineup.leading(c,g).id){
                    boolean proxy=s.rosterId!=leaders[g];
                    String expectedName=division(g)+(proxy?"代领":"队长");
                    check(s.getName().getString().contains(expectedName)&&!s.captain(),"wrong title or noble identity");
                    captains++;if(proxy)acting++;
                }
                count++;
            }
            check(count==16&&captains==3&&acting==1,"wrong formation "+count+" officers "+captains);
            if(round==1)riders(p,fight,0);
            check(personal==1,"personal assignment missing");
            trace("LINEUP_FIELD round="+round+" own="+count+" officers="+captains+" acting="+acting+" group="+selected+" personal="+personal);
            plan=ground;number=count;marked=captains;relief=acting;confirmed=round;
        }catch(ReflectiveOperationException|RuntimeException|AssertionError e){fault=e.toString();}
    }
    private static void riders(ServerPlayer p,Battle fight,int tick) throws ReflectiveOperationException {
        var wing=p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(90),
                s->s.friendly()&&s.role==3&&s.isPassenger());
        wing.sort(java.util.Comparator.comparingInt(s->s.file));
        double nearest=Double.MAX_VALUE;
        for(var s:wing){
            var horse=s.getVehicle();var target=fight.commandPoint(s);
            for(var other:wing)if(other!=s)nearest=Math.min(nearest,horse.position().subtract(other.getVehicle().position()).horizontalDistance());
            trace("LINEUP_RIDER t="+tick+" tick="+number(fight,"elapsed")+" id="+s.getId()+" mount="+horse.getId()+
                    " file="+s.file+" lead="+fight.commands(s)+" order="+fight.fieldOrder(s)+
                    " xyz="+horse.position()+" start="+s.station+" target="+target);
        }
        trace("LINEUP_SPACING t="+tick+" mounted="+wing.size()+" nearest="+(wing.size()<2?"-":nearest));
    }
    private static void inspectRiders(ServerPlayer p,int tick){
        try{
            var field=CampaignServer.class.getDeclaredField("FIELDS");field.setAccessible(true);
            var fight=(Battle)((Map<?,?>)field.get(null)).get(p.getUUID());
            if(fight!=null)riders(p,fight,tick);
        }catch(ReflectiveOperationException|RuntimeException|AssertionError e){fault=e.toString();}
    }
    private static void overview(Minecraft mc){
        var f=plan;
        var eye=new ArmorStand(mc.level,f.bx(9,8)+.5,mc.player.getY()+11,f.bz(9,8)+.5);
        var to=new Vec3(f.x()+.5,mc.player.getY()+1,f.z()+.5).subtract(eye.getEyePosition());
        eye.setYRot(eye.yRotO=(float)Math.toDegrees(Math.atan2(-to.x,to.z)));
        eye.yHeadRot=eye.yHeadRotO=eye.getYRot();
        eye.setXRot(eye.xRotO=(float)Math.toDegrees(Math.atan2(-to.y,to.horizontalDistance())));
        eye.xo=eye.getX();eye.yo=eye.getY();eye.zo=eye.getZ();
        mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;mc.setCameraEntity(eye);
    }
    private static void reset(Minecraft mc){
        mc.setCameraEntity(mc.player);mc.options.setCameraType(camera);mc.options.hideGui=hud;
    }
    private static void field(Minecraft mc){
        if(++age>500&&fault==null)fault="field wait "+phase;
        if(fault!=null){
            if(mc.player!=null)reset(mc);
            if(mc.screen instanceof CampaignScreen){phase=0;return;}
            if(age%15==0)Net.send("open",0,0);
            if(age>640){trace("LINEUP_END errors=1 "+fault);Survey.complete(mc);}
            return;
        }
        if(phase==4){
            if(mc.screen instanceof CampaignScreen)phase=0;
            else if(age==cursor+5&&Survey.live(mc))Net.send("open",0,0); // confirm withdrawal
            return;
        }
        if(!Survey.live(mc))return;
        if(confirmed<phase){
            if((age&1)==0){
                int probe=phase;SurveyTowns.drive(mc,p->inspect(p,probe));
            }
            return;
        }
        if(phase==1){
            if(cursor==0){overview(mc);cursor=age;}
            int since=age-cursor;
            if(since==40||since==80)SurveyTowns.drive(mc,p->inspectRiders(p,since));
            if(since<82)return; // allow terrain meshes around the formation to arrive
            photo("deployed");reset(mc);Net.send("group",0,0);Net.send("command",FOLLOW,0);phase=2;
        }else if(phase==2){
            for(int i=0;i<3;i++)Net.send("group",0,0);
            Net.send("command",CHARGE,0);phase=3;
        }else if(phase==3){Net.send("open",0,0);cursor=age;phase=4;}
    }
    static void tick(Minecraft mc){
        if(phase!=0){field(mc);return;}
        run(mc,"lineup",SurveyLineup::plan,()->"changes="+seal+" portraits="+portraits+" loads="+loads+
            " own="+number+" officers="+marked+" acting="+relief+" commands="+confirmed);
    }
}
