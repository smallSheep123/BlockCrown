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

import java.util.HashSet;
import java.util.Map;

import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.Lineup.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;

/** Actual encounter buttons and a temporary deployment, followed by a real
 * manual signal. Nothing is installed in the battlefield by this driver. */
final class SurveyBrief {
    private enum Stage { BRIDGE, FIELD, RESTORE }
    private static volatile String fault;
    private static volatile int loads,confirmed;
    private static volatile FieldPlan ground;
    private static CompoundTag opening;
    private static ListTag inventory;
    private static Campaign previous;
    private static int phase,age,cursor,staleOrder,staleStamp,retired;
    private static CameraType camera;
    private static boolean hud;

    private static void standing(Campaign c){
        check(c.lineup.leader(FOOT)==4&&c.lineup.order(FOOT)==CHARGE&&
              c.lineup.leader(BOW)==10&&c.lineup.order(BOW)==FOLLOW&&
              c.lineup.leader(HORSE)==14&&c.lineup.order(HORSE)==WHEEL,"changed permanent lineup");
    }
    private static void prepare(Campaign c,boolean bridge){
        c.troops=new int[]{3,6,4,4};c.company.issued=c.company.contracts=15;
        c.gear.color=2;c.gear.worn=new int[]{3,3,2,2,0};c.battles=20;
        c.xp=17;c.renown=60;c.morale=86;c.cargo[0]=45;
        for(var m:c.roster.people(c))m.fights=m.together=3+m.id;
        c.command("lineup",4,c.lineup.ticket(FOOT,CHARGE));
        c.command("lineup",10,c.lineup.ticket(BOW,FOLLOW));
        c.command("lineup",14,c.lineup.ticket(HORSE,WHEEL));
        standing(c);
        var absent=c.roster.get(c,10);
        check(absent!=null&&absent.member<0&&absent.status==Roster.READY&&absent.role==2,"missing bow captain");
        absent.wounds++;absent.lastWound=c.day();absent.status=Roster.WOUNDED;
        c.troops[2]--;c.company.wounded[2]++;
        int x=7025,z=5236;
        if(bridge){
            var atlas=Terrain.atlas(c.seed);
            for(int y:Terrain.Atlas.FORDS){
                x=Terrain.blockX(atlas.crossingX(y));z=Terrain.blockZ(y);
                if(Realm.near(x,z)<0&&atlas.column(x,z).span())break;
            }
            check(Realm.near(x,z)<0&&atlas.column(x,z).span(),"bridge fixture");
        }
        int mate=bridge?2:7;
        var link=c.tales.links[mate];
        link.phase=Tales.FRIEND;link.outcome=Tales.PUBLIC;link.site=c.here;link.trust=7;
        c.command("talk",mate,Tales.token(link,Tales.INVITE));
        check(c.tales.with(mate),"missing observer");
        c.setFoot(x,z,false);
        var foe=Dominion.lord(c,3);
        foe.count=19;foe.x=c.x;foe.y=c.y+26./Terrain.SCALE;foe.camp=-1;
        c.encounter=c.parties.indexOf(foe);
        check(c.here<0&&c.count()==16&&c.career.support(c)==0&&Deployment.available(c)&&
            Deployment.preview(c).field().choke()==bridge,"no ordinary field");
    }
    private static void server(ServerPlayer p,Stage stage){
        try{
            var s=p.getServer();
            check(s!=null&&"brief".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&s.isSingleplayerOwner(p.getGameProfile())&&
                s.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==s.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a dedicated survey world");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.paused&&data.state.seed==143748L&&!data.state.mission.active(),"unsafe state");
            if(stage==Stage.BRIDGE){
                check(data.state.battles==0&&data.state.encounter<0&&opening==null,"not a fresh world");
                opening=data.save(new CompoundTag());
                inventory=p.getInventory().save(new ListTag());
            }else{
                standing(data.state);
                check(inventory.equals(p.getInventory().save(new ListTag())),"inventory not restored");
                if(stage==Stage.RESTORE){
                    check(data.state.battles==21&&data.state.encounter<0,"battle not settled");
                    var f=CampaignServer.class.getDeclaredField("FIELDS");f.setAccessible(true);
                    check(!((Map<?,?>)f.get(null)).containsKey(p.getUUID()),"session not cleared");
                }else check(data.state.battles==20&&Deployment.preview(data.state).field().choke(),"unexpected encounter");
            }
            var next=CampaignData.load(opening.copy());
            if(stage!=Stage.RESTORE)prepare(next.state,stage==Stage.BRIDGE);
            var stored=CampaignData.load(next.save(new CompoundTag()));
            check(stored.state.seed==143748L&&stored.state.paused&&stored.state.roster.valid(stored.state),"invalid reread");
            if(stage!=Stage.RESTORE)standing(stored.state);
            s.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),stored);
            check(CampaignData.get(p)==stored,"failed to load");
            stored.setDirty();loads++;Net.sendView(p,stored.state,0);
        }catch(AssertionError|ReflectiveOperationException|RuntimeException e){fault=e.toString();}
    }
    private static void stage(Stage stage){
        act("install "+stage,v->{previous=v.c;SurveyTowns.drive(v.mc,p->server(p,stage));});
        waitFor("receive "+stage,v->{check(fault==null,fault);return v.c!=previous;});
    }
    private static void numbers(View v,Deployment.Brief shown){
        var enemy=v.require("敌军").box();
        int support=v.c.career.support(v.c);
        String[] sides={division(FOOT)+" "+shown.enemyFoot()+" 人",division(BOW)+" "+shown.enemyArchers()+" 人",
            division(HORSE)+" "+shown.enemyHorse()+" 人",support>0?"援兵 "+support+" 人":"本队 "+v.c.count()+" 人"};
        int end=enemy.x()+enemy.w();
        for(var side:sides){
            var count=v.require(side).box();
            check(count.y()==enemy.y()&&count.x()>=end+3,"enemy count too close "+side);
            end=count.x()+count.w();
        }
        int last=enemy.y();
        for(int role=1;role<=3;role++){
            String own=Campaign.UNITS[role]+" "+v.c.troops[role]+" 人";
            var cell=v.ink.stream().filter(i->i.box().y()>enemy.y()&&own.equals(i.text())).findFirst()
                .orElseThrow(()->new AssertionError("missing own count "+own)).box();
            check(cell.y()>last,"own group order "+own);
            last=cell.y();
            if(role==FOOT){
                var reserve=v.require(Campaign.UNITS[0]+" "+v.c.troops[0]+" 人").box();
                check(reserve.y()==last&&reserve.x()>=cell.x()+cell.w()+3,"combined militia count");
                check(v.buttons.stream().noneMatch(b->b.overlaps(cell)||b.overlaps(reserve)),"order covers own strength");
            }
        }
    }
    private static int draft(View v){
        var sheet=read(v.map,"brief");
        var shown=(Deployment.Brief)read(sheet,"view");
        check(shown!=null&&shown.equals(Deployment.preview(v.c))&&
              shown.enemyArchers()==6&&shown.enemyHorse()==4&&shown.enemyFoot()==9,"enemy strength or map");
        numbers(v,shown);
        standing(v.c);v.button("部署上阵");v.button("返回");
        return number(sheet,"draft");
    }
    private static void choose(View v,String label,int index){
        var list=v.buttons.stream().filter(b->v.ink.stream().anyMatch(i->i.text().equals(label)&&b.contains(i.box())))
            .sorted(java.util.Comparator.comparingInt(Box::y)).toList();
        check(list.size()>index,"missing choice "+label+" #"+index);
        list.get(index).hit(v.map);
    }
    private static void deploy(){
        act("front",v->{check(draft(v)==Deployment.pack(CHARGE,FOLLOW,WHEEL,false),"opening");v.click("盾墙");});
        act("archers",v->{check(draft(v)==Deployment.pack(WALL,FOLLOW,WHEEL,false),"front");choose(v,"散阵",1);});
        act("riders",v->{check(draft(v)==Deployment.pack(WALL,LOOSE,WHEEL,false),"archers");choose(v,"坚守",2);});
        act("reserve",v->{check(draft(v)==Deployment.pack(WALL,LOOSE,HOLD,false),"riders");v.click("民兵随队");});
    }
    private static void warning(View v,int mate,String key){
        var words=CampVoices.caution(v.c);var b=Deployment.preview(v.c);
        check(words.equals(read(v.map,"warningFromWagon"))&&words.startsWith(Stories.name(mate)+"：“"),"no warning");
        check(mate==2?b.field().choke():words.contains(b.enemyHorse()+"匹马"),"incorrect report "+words);
        var row=v.require(words);var button=v.button("临阵布置");
        check(row.box().y()+row.box().h()<=button.y(),"warning behind buttons");
        trace("BRIEF_COMPANION "+mate+" "+words);photo(key);
    }
    private static void plan(){
        opening=null;inventory=null;fault=null;ground=null;loads=confirmed=phase=age=cursor=retired=0;
        size(true,false);stage(Stage.BRIDGE);
        act("encounter",v->{v.button("亲自上阵");warning(v,2,"encounter-small");v.click("临阵布置");});
        act("bridge",v->{
            staleOrder=draft(v);check(staleOrder==Deployment.pack(CHARGE,FOLLOW,HOLD,false),"horse still wheeling");
            staleStamp=Deployment.ticket(v.c,Deployment.preview(v.c),staleOrder);
            photo("bridge-small");v.click("包抄");
        });
        act("blocked",v->{check(draft(v)==staleOrder,"narrow order accepted");v.click("民兵随队");});
        size(true,true);
        act("serif",v->{
            check(draft(v)==Deployment.toggleRear(staleOrder),"reserve or font changed draft");
            photo("bridge-serif");press(v.map,GLFW_KEY_ESCAPE);
        });
        act("reopen",v->{warning(v,2,"encounter-serif");v.click("临阵布置");});
        act("cancel",v->{check(draft(v)==staleOrder,"cancel saved draft");v.click("返回");});
        size(false,false);
        stage(Stage.FIELD);
        act("previous encounter",v->{
            check(Deployment.authorize(v.c,staleOrder,staleStamp)==null,"bridge ticket reused");
            warning(v,7,"horses");previous=v.c;Net.send("sortie",staleOrder,staleStamp);
        });
        waitFor("stale ticket rejected",v->{
            if(v.c==previous)return false;
            check(v.c.encounter>=0&&v.c.battles==20&&v.c.gold==previous.gold&&v.c.xp==previous.xp&&
                v.c.time==previous.time&&v.c.message.contains("请重新布置"),"unexpected stale action");
            v.button("亲自上阵");v.click("临阵布置");retired++;return true;
        });
        deploy();
        act("reset",v->{check(draft(v)==Deployment.pack(WALL,LOOSE,HOLD,true),"reserve");v.click("恢复常令");});
        deploy();
        act("launch",v->{
            check(draft(v)==Deployment.pack(WALL,LOOSE,HOLD,true),"draft before launch");
            v.require("民兵留后");photo("plan");
            camera=v.mc.options.getCameraType();hud=v.mc.options.hideGui;
            v.click("部署上阵");phase=1;
        });
        waitFor("return",v->{check(fault==null,fault);return v.c.battles==21&&v.c.encounter<0;});
        stage(Stage.RESTORE);
        act("complete",v->check(loads==3&&confirmed==2&&retired==1&&!v.c.lineup.active()&&
            v.c.battles==0&&v.c.encounter<0,"incomplete proof"));
    }
    private static void inspect(ServerPlayer p,int round){
        try{
            if(confirmed>=round||p.level().dimension()!=Battle.DIM)return;
            var f=CampaignServer.class.getDeclaredField("FIELDS");f.setAccessible(true);
            var fight=(Battle)((Map<?,?>)f.get(null)).get(p.getUUID());
            check(fight!=null,"no session");
            if(number(fight,"selected")!=(round==1?0:FOOT))return;
            var c=CampaignData.get(p).state;
            standing(c);
            var board=(FieldLineup)read(fight,"lineup");
            var field=(FieldPlan)read(fight,"plan");
            check(read(fight,"deployment")==null&&board!=null&&!field.choke()&&field.equals(Deployment.preview(c).field()),
                "not a consumed field order");
            if(round==2&&board.rear())return;
            check(board.rear()==(round==1)&&board.formation.foot()==WALL&&
                board.formation.bow()==LOOSE&&board.formation.horse()==HOLD,"wrong custom order");
            int[] head=new int[4];
            var ids=new HashSet<Integer>();
            var spots=new HashSet<Vec3>();
            for(var man:p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(90))){
                if(!man.friendly())continue;
                int role=man.role;
                int order=role>=2?role==2?LOOSE:HOLD:round==2?FOLLOW:role==0?HOLD:WALL;
                if(round==2&&fight.fieldOrder(man)!=order)return;
                check(fight.fieldOrder(man)==order&&man.rosterId!=10&&ids.add(man.rosterId),"wrong man or order");
                check(c.roster.get(c,man.rosterId).role==role,"wrong military rank");
                if(role==0){
                    var post=fight.commandPoint(man);
                    double forward=(man.station.x-field.x()-.5)*field.dx()+(man.station.z-field.z()-.5)*field.dz();
                    check(spots.add(man.station)&&forward< -4&&post!=null,"bad reserve point "+man.station);
                    check(round==1?post.equals(man.station):!post.equals(man.station),"reserve not holding or not following");
                }
                head[role]++;
            }
            check(java.util.Arrays.equals(head,c.troops)&&spots.size()==3,"line strength changed");
            trace("BRIEF_FIELD round="+round+" own="+ids.size()+" rear="+board.rear()+" order="+fight.fieldOrder(
                p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(90),
                    s->s.friendly()&&s.role==0).get(0))+" posts="+spots);
            ground=field;confirmed=round;
        }catch(ReflectiveOperationException|RuntimeException|AssertionError e){fault=e.toString();}
    }
    private static void overview(Minecraft mc){
        var field=ground;
        var eye=new ArmorStand(mc.level,field.bx(8,-15)+.5,mc.player.getY()+12,field.bz(8,-15)+.5);
        var to=new Vec3(field.bx(0,-3)+.5,mc.player.getY()+1,field.bz(0,-3)+.5).subtract(eye.getEyePosition());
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
        if(++age>500&&fault==null)fault="field timeout "+phase;
        if(fault!=null){
            if(mc.player!=null)reset(mc);
            if(mc.screen instanceof CampaignScreen){phase=0;return;}
            if(age%15==0)Net.send("open",0,0);
            if(age>640){trace("BRIEF_END errors=1 "+fault);Survey.complete(mc);}
            return;
        }
        if(phase==3){
            if(mc.screen instanceof CampaignScreen)phase=0;
            else if(age==cursor+5&&Survey.live(mc))Net.send("open",0,0);
            return;
        }
        if(!Survey.live(mc))return;
        if(confirmed<phase){
            if((age&1)==0){int n=phase;SurveyTowns.drive(mc,p->inspect(p,n));}
            return;
        }
        if(phase==1){
            if(cursor==0){overview(mc);cursor=age;}
            if(age-cursor<65)return;
            photo("field");reset(mc);
            Net.send("group",0,0);Net.send("command",FOLLOW,0);phase=2;
        }else if(phase==2){Net.send("open",0,0);cursor=age;phase=3;}
    }
    static void tick(Minecraft mc){
        if(phase>0){field(mc);return;}
        run(mc,"brief",SurveyBrief::plan,()->"stale="+retired+" loads="+loads+" formations="+confirmed);
    }
}
