package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyFaces.read;

/** Two engagements in an isolated Survey world. Recruit, promote, issue,
 * treat, post, recall and fight via the production packets. The only staged
 * combat inputs are the opponent, formation pose and lethal damage sources.
 * Death events, kill credits, outcomes and both ledgers remain game-owned. */
final class SurveyRanks {
    private static final int X=Realm.PLACES[0].bx()-3,Z=Realm.PLACES[0].bz()-170;
    private static final int KEEP=1;
    private static final Card[] people=new Card[7];
    private static final int[] entities=new int[7];
    private static int phase,age,slot,startingSilver,startingXp,checks,saves;
    private static volatile boolean ready;
    private static volatile String failure;
    private static String world;
    private static ListTag inventory;
    private static CameraType camera;
    private static boolean hidden;

    private record Card(String name,int face,int visage,int joined,int origin,String source){
        static Card of(Campaign c,Roster.Man m){
            return new Card(m.name,m.face(c),m.visage(c),m.joined,m.origin,m.source);
        }
    }
    private static void check(boolean ok,String detail){
        if(!ok)throw new AssertionError(detail);
        checks++;
    }
    private static Campaign view(Minecraft mc){
        return mc.screen instanceof CampaignScreen map?(Campaign)read(map,"c"):null;
    }
    private static Roster.Man man(Campaign c,int id){
        var m=c.roster.get(c,id);
        check(m!=null&&m.id==id&&people[id].equals(Card.of(c,m)),"identity drift "+id);
        return m;
    }
    private static void advance(){age=0;phase++;}
    private static void server(Minecraft mc,Consumer<ServerPlayer> task){
        ready=false;advance();
        SurveyTowns.drive(mc,p->{
            try{
                String test=System.getProperty("blockcrown.survey");
                check(("ranks".equals(test)||"withdraw".equals(test))&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize()
                        .getFileName().toString().equals(scratch),"wrong world");
                task.accept(p);ready=true;
            }catch(AssertionError|RuntimeException problem){failure=problem.toString();}
        });
    }
    private static Battle field(ServerPlayer p){
        try{
            var f=CampaignServer.class.getDeclaredField("FIELDS");f.setAccessible(true);
            return (Battle)((Map<?,?>)f.get(null)).get(p.getUUID());
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void home(ServerPlayer p){
        check(field(p)==null&&p.level()==p.getServer().overworld()&&!p.getPersistentData().contains(Battle.BACKUP)&&
            inventory.equals(p.getInventory().save(new ListTag()))&&p.getInventory().selected==slot,"inventory/return");
        for(var e:p.getServer().getLevel(Battle.DIM).getAllEntities())if(!e.isRemoved())
            check(!(e instanceof Soldier||e instanceof SiegeCart||e instanceof Arrow)&&
                !e.getTags().contains(Battle.MOUNT),"field orphan "+e);
    }
    private static void saved(ServerPlayer p){
        var data=CampaignData.get(p);
        try{
            var bytes=new ByteArrayOutputStream();
            NbtIo.writeCompressed(data.save(new CompoundTag()),bytes);
            var tag=NbtIo.readCompressed(new ByteArrayInputStream(bytes.toByteArray()));
            Campaign c=CampaignData.load(tag).state;
            check(c.roster.valid(c)&&c.battles==data.state.battles&&c.wages()==data.state.wages()&&
                Arrays.equals(c.troops,data.state.troops)&&c.company.issued==data.state.company.issued&&
                Arrays.equals(c.sites.get(KEEP).watch,data.state.sites.get(KEEP).watch),"save army totals");
            for(int id=1;id<people.length;id++){
                var a=man(data.state,id);var b=man(c,id);
                check(a.role==b.role&&a.status==b.status&&a.post==b.post&&a.kills==b.kills&&
                    a.fights==b.fights&&a.together==b.together&&a.wounds==b.wounds&&a.returns==b.returns&&
                    a.promoted==b.promoted&&a.left==b.left&&a.lastBattle==b.lastBattle&&
                    a.lastWound==b.lastWound&&a.lastReturn==b.lastReturn,"save record "+id);
            }
            saves++;
        }catch(IOException bad){throw new AssertionError(bad);}
    }
    private static void seed(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(c.seed==143748L&&c.here==0&&c.count()==3&&c.battles==0,"not a fresh army");
        inventory=p.getInventory().save(new ListTag());slot=p.getInventory().selected;home(p);
        c.time=108;c.gold=1800;c.xp=380;c.paused=true;
        c.command("oath",0,0);
        c.command("council",MusterRoll.OATH,Council.page(c,MusterRoll.OATH).options()[0].packet());
        check(c.career.rank==1&&c.career.realm==0,"oath");
        startingSilver=c.gold;startingXp=c.xp;
        Net.sendView(p,c,0);
    }
    private static void road(ServerPlayer p){
        home(p);var c=CampaignData.get(p).state;
        int fee=3*Campaign.HIRE+3*c.trainingPrice(1)+c.trainingPrice(2)+Company.COST[1]+Company.COST[2];
        int xp=3*Campaign.XP[1]+Campaign.XP[2]+Company.TRAIN[1]+Company.TRAIN[2];
        check(c.gold==startingSilver-fee&&c.xp==startingXp-xp&&c.trained==4&&c.wages()==14,"kit costs / pay "+c.wages());
        for(int id=1;id<people.length;id++){
            var m=man(c,id);int role=id==4?2:id==2||id>=5?1:0;
            check(m.role==role&&m.status==Roster.READY&&m.fights==0&&m.kills==0&&
                m.promoted==(role==0?0:c.day()),"unearned service "+id);
        }
        saved(p);
        c.setFoot(X,Z,false);
        var foe=c.parties.get(4);
        foe.count=3;foe.x=c.x;foe.y=c.y+25./Terrain.SCALE;foe.camp=-1;c.encounter=4;
        check(c.here<0&&foe.kind==1&&!foe.expedition&&c.defence()<0,"road fixture");
        Net.sendView(p,c,0);
        trace("RANKS_MUSTER recruited=3 trained=4 issued="+c.company.issued+" wages="+c.wages());
    }
    private static void model(Soldier s,int id,int role,boolean kit,int side){
        Card card=people[id];
        check(s.isAlive()&&s.friendly()&&s.comrade()==(id<=3?id-1:-1)&&s.unitClass()==role&&
            s.equipped()==kit&&s.side()==side&&s.visage()==card.visage&&s.face()==card.face&&
            s.getName().getString().contains(card.name)&&s.isCustomNameVisible()==(id<=3),
            "model id="+id+" face="+s.face()+" name="+s.getName().getString());
        check(s.getMainHandItem().is(role==2?Items.BOW:role==1?Items.IRON_SWORD:Items.WOODEN_SWORD)&&
            (role==2?s.getOffhandItem().isEmpty():s.getOffhandItem().is(Items.SHIELD)),"weapon "+id);
    }
    private static void inspect(ServerPlayer p,boolean defending){
        var b=field(p);var c=CampaignData.get(p).state;
        check(b!=null&&!b.town&&p.getPersistentData().contains(Battle.BACKUP)&&
            (c.defence()==KEEP)==defending,"bad battlefield");
        Arrays.fill(entities,0);
        int total=0,namedWatch=0,watch=0,foes=0;
        for(Object obj:(List<?>)read(b,"men")){
            Soldier s=(Soldier)obj;
            s.setNoAi(true);s.getNavigation().stop();s.nextStrike=Integer.MAX_VALUE;
            if(!s.friendly()){check(s.rosterId==0,"enemy got roster id");foes++;continue;}
            if(s.watchman)watch++;
            if(s.rosterId<=0){check(s.watchman&&!s.equipped()&&s.comrade()<0,"unnamed own unit");continue;}
            int id=s.rosterId;
            check(id<people.length&&entities[id]==0,"duplicate id "+id);
            entities[id]=s.getId();total++;
            var m=man(c,id);
            boolean posted=m.status==Roster.POSTED;
            check(!s.auxiliary&&s.watchman==posted&&(!posted||m.post==KEEP)&&
                (posted||m.status==Roster.READY),"wrong formation "+id);
            if(posted)namedWatch++;
            boolean issued=!posted&&c.company.uses(m.role);
            model(s,id,m.role,issued,posted?c.sites.get(m.post).faction:c.gear.color);
            int hp=TroopKit.health(m.role,issued,m.fights),armor=TroopKit.armour(m.role,issued);
            check(s.experience==m.fights&&s.getHealth()==hp&&s.getMaxHealth()==hp&&s.getArmorValue()==armor&&
                s.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue()==TroopKit.footAttack(m.role)&&
                s.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue()==TroopKit.pace(m.role),
                "wrong stats id="+id+" actual="+s.getHealth()+"/"+s.getArmorValue()+" expected="+hp+"/"+armor);
        }
        check(total==(defending?5:6)&&foes==(defending?2:3)&&watch==(defending?6:0)&&
            namedWatch==(defending?2:0)&&(entities[2]==0)==defending,"deployed="+total+" foes="+foes+" guard="+watch+" posted="+namedWatch);
        int x=X,z=Z;
        if(defending){var siege=(Siege)read(b,"siege");x=siege.x;z=siege.z+10;}
        int left=defending?5:2,right=defending?6:4;
        var ground=new FieldGround(p.serverLevel(),c.seed);
        int sign=defending?-1:1;float angle=defending?180:0;
        for(int id:new int[]{left,right}){
            var s=(Soldier)p.serverLevel().getEntity(entities[id]);
            var pos=ground.required(x+(id==left?-sign:sign),z);
            s.moveTo(pos.x,pos.y,pos.z,angle+180,0);s.setDeltaMovement(Vec3.ZERO);
            s.setYBodyRot(angle+180);s.setYHeadRot(angle+180);
        }
        var eye=ground.required(x,z-sign*3);
        p.teleportTo(p.serverLevel(),eye.x,eye.y,eye.z,angle,11);
        p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        trace("RANKS_FIELD defence="+defending+" ids="+total+" posted="+namedWatch+" watch="+watch+" stats=true");
    }
    private static void hit(Soldier attacker,Soldier target,boolean ranged){
        check(attacker.isAlive()&&target.isAlive()&&attacker.friendly()!=target.friendly(),"bad duel");
        int before=attacker.victories;
        target.stopUsingItem();
        var damage=attacker.damageSources();
        // Run the Forge damage/death event with an actual projectile owner.
        // Never assign victories, delete opponents or invoke a settlement.
        Arrow arrow=ranged?new Arrow(attacker.level(),attacker):null;
        var source=ranged?damage.arrow(arrow,attacker):damage.mobAttack(attacker);
        check(target.hurt(source,250)&&!target.isAlive(),"strike failed "+target.getId());
        check(attacker.victories==before+(attacker.rosterId>0?1:0),"wrong kill credit "+attacker.rosterId);
    }
    private static void clash(ServerPlayer p,boolean defence){
        var foes=new ArrayList<Soldier>();
        for(Object item:(List<?>)read(field(p),"men"))if(!((Soldier)item).friendly())foes.add((Soldier)item);
        var men=new Soldier[people.length];
        for(int i=1;i<men.length;i++)if(entities[i]!=0)men[i]=(Soldier)p.serverLevel().getEntity(entities[i]);
        // The entity is created as the chunk comes in. Forge applies main-hand
        // item modifiers on its first living tick. Match the value at contact.
        int verified=0;
        for(Soldier soldier:men)if(soldier!=null&&!soldier.getMainHandItem().is(Items.BOW)){
            double listed=Soldier.armedAttack(soldier.unitClass(),soldier.equipped());
            double value=soldier.getAttributeValue(Attributes.ATTACK_DAMAGE);
            check(soldier.tickCount>0&&Math.abs(listed-value)<.001,"listed melee power "+soldier.rosterId+
                " listed="+listed+" live="+value+" tick="+soldier.tickCount);
            verified++;
        }
        trace("RANKS_WEAPON defence="+defence+" melee="+verified);
        if(defence){
            hit(men[5],foes.get(0),false);
            hit(foes.get(1),men[5],false);
            hit(men[6],foes.get(1),false);
        }else{
            hit(men[2],foes.get(0),false);
            hit(men[4],foes.get(1),true);
            hit(foes.get(2),men[2],false);
            hit(foes.get(2),men[4],false);
            hit(men[6],foes.get(2),false);
        }
        trace("RANKS_STRIKES defence="+defence+" foes="+foes.size()+" arrow="+!defence);
    }
    private static void returnToKeep(ServerPlayer p){
        home(p);
        var c=CampaignData.get(p).state;
        check(c.battles==1&&c.victories==1&&c.career.personalKills==0&&c.encounter<0&&
            c.count()==4&&c.company.injured()==1&&c.company.injured(c)==2&&c.wages()==11,"road totals");
        check(c.roll.rollPending()&&c.message.endsWith(SurveyCopy.text("Campaign","。打开军旅故事，")+Campaign.FIRST_CALL),"first battle not reported");
        for(int id=1;id<people.length;id++){
            var m=man(c,id);boolean hurt=id==2||id==4;
            check(m.fights==1&&m.together==1&&m.lastBattle==c.day()&&m.status==(hurt?Roster.WOUNDED:Roster.READY)&&
                m.wounds==(hurt?1:0)&&m.kills==(hurt||id==6?1:0),"wrong field record "+id);
        }
        saved(p);
        var town=c.sites.get(KEEP);
        town.lord=Dominion.HOLDER;town.watch=new int[]{0,4,0,0};
        c.setFoot(Realm.PLACES[KEEP].bx(),Realm.PLACES[KEEP].bz(),true);
        check(c.here==KEEP&&c.company.friendly(c),"cannot enter keep");
        Net.sendView(p,c,0);
        trace("RANKS_CASUALTIES playerKills=0 ordinaryWounded=4 comradeWounded=2 saves="+saves);
    }
    private static void relief(ServerPlayer p){
        home(p);
        var c=CampaignData.get(p).state;
        check(c.count()==3&&c.wages()==8&&c.company.injured()==0&&c.roll.status(1)==Roster.WOUNDED&&
            c.sites.get(KEEP).watch[1]==6&&man(c,5).post==KEEP&&man(c,6).post==KEEP&&
            man(c,4).status==Roster.READY&&man(c,4).returns==1&&man(c,4).lastRecovery==c.day(),"post and treat totals");
        saved(p);
        var opponent=Dominion.lord(c,4);
        opponent.count=2;opponent.x=c.x;opponent.y=c.y;opponent.camp=KEEP;
        c.encounter=c.parties.indexOf(opponent);c.paused=true;
        check(c.defence()==KEEP,"not a relief battle");
        Net.sendView(p,c,0);
    }
    private static void survivors(ServerPlayer p){
        home(p);var c=CampaignData.get(p).state;
        check(c.battles==2&&c.victories==2&&c.encounter<0&&c.career.personalKills==0&&
            c.count()==3&&c.sites.get(KEEP).watch[1]==5&&c.company.injured(c)==1&&c.wages()==8,"relief totals");
        for(int id=1;id<people.length;id++){
            var m=man(c,id);int fights=id==2?1:2;
            int status=switch(id){case 2->Roster.WOUNDED;case 5->Roster.DEAD;case 6->Roster.POSTED;default->Roster.READY;};
            check(m.fights==fights&&m.together==fights&&m.status==status&&
                m.wounds==(id==2||id==4?1:0)&&m.kills==(id==6?2:id==1||id==3?0:1),
                "relief id="+id+" fights="+m.fights+" kills="+m.kills+" status="+m.status);
        }
        check(man(c,5).left==c.day()&&man(c,5).post==-1&&man(c,6).post==KEEP&&
            man(c,5).role==1&&man(c,6).role==1,"wrong watch identity removed");
        saved(p);
        trace("RANKS_WATCH dead=5 alive=6 kills=1,2 anonymous=4 saves="+saves);
    }
    private static void finish(ServerPlayer p){
        home(p);var c=CampaignData.get(p).state;
        check(c.count()==4&&c.wages()==11&&c.sites.get(KEEP).watch[1]==4&&c.company.uses(1)&&
            man(c,5).status==Roster.DEAD&&man(c,6).status==Roster.READY&&man(c,6).returns==1&&
            man(c,6).kills==2&&man(c,6).fights==2&&ComradeLook.slot(c,1,0).number()==6,"wrong recall");
        saved(p);
    }
    private static boolean seen(Minecraft mc,boolean defending){
        if(!ready||!live(mc)||mc.getOverlay()!=null||age<18)return false;
        for(int id=1;id<people.length;id++)if(entities[id]!=0){
            if(!(mc.level.getEntity(entities[id]) instanceof Soldier s)||s.getMainHandItem().isEmpty())return false;
            int role=id==2||id>=5?1:id==4?2:0;
            model(s,id,role,role!=0&&(!defending||id<5),0);
        }
        return true;
    }
    private static void restore(Minecraft mc){
        if(camera!=null)mc.options.setCameraType(camera);
        mc.options.hideGui=hidden;
    }
    // First battle, before contact. The two commands exercise the same safeguard
    // as pressing M twice. A retreat is a real loss without a roll-call summons.
    static void withdraw(Minecraft mc){
        if(!scratch.equals(world)){
            world=scratch;age=phase=checks=0;failure=null;ready=false;
        }
        if(++age>600||failure!=null){
            trace("WITHDRAW_END errors=1 phase="+phase+" reason="+failure);mc.stop();return;
        }
        Campaign c=view(mc);
        try{
            switch(phase){
                case 0->{if(c!=null&&age>=8)server(mc,SurveyRanks::seed);}
                case 1->{if(ready&&c!=null&&c.career.rank==1&&c.gold==startingSilver)
                    server(mc,p->{
                        var ledger=CampaignData.get(p).state;
                        ledger.setFoot(X,Z,false);
                        var foe=ledger.parties.get(4);
                        foe.count=3;foe.x=ledger.x;foe.y=ledger.y+25./Terrain.SCALE;
                        foe.camp=-1;ledger.encounter=4;
                        check(ledger.here<0&&!ledger.roll.rollPending(),"first encounter");
                        Net.sendView(p,ledger,0);
                    });
                }
                case 2->{if(ready&&c!=null&&c.encounter>=0){Net.send("fight",0,0);advance();}}
                case 3->{if(live(mc)){Net.send("open",0,0);advance();}}
                case 4->{if(age>=6){
                    check(live(mc),"no confirmation");Net.send("open",0,0);advance();
                }}
                case 5->{if(c!=null&&c.battles==1){
                    check(c.victories==0&&c.encounter<0&&c.roll.battles==0&&!c.roll.rollPending()&&
                        c.gold==startingSilver-startingSilver*3/10&&!c.message.contains(SurveyVoices.rollTitle(MusterRoll.ROLL)),
                        "wrong withdrawal "+c.message+" silver="+c.gold);
                    server(mc,p->{
                        home(p);
                        var data=CampaignData.get(p);
                        var copy=CampaignData.load(data.save(new CompoundTag())).state;
                        check(!copy.roll.rollPending()&&copy.roll.battles==0&&copy.battles==1&&
                            copy.career.rank==1&&copy.roster.valid(copy),"retreat on reload");
                    });
                }}
                case 6->{if(ready&&age>10){
                    capture("ranks-withdraw");
                    trace("WITHDRAW_END errors=0 checks="+checks+" retreat=true inventory=true reload=true roll=false");
                    advance();Survey.complete(mc);
                }}
            }
        }catch(AssertionError|RuntimeException ex){failure=ex.toString();}
    }
    static void tick(Minecraft mc){
        if(!scratch.equals(world)){
            world=scratch;age=phase=saves=checks=0;failure=null;ready=false;
            camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        if(++age>500||failure!=null){
            restore(mc);trace("RANKS_END errors=1 phase="+phase+" reason="+failure);mc.stop();return;
        }
        try{
            Campaign c=view(mc);
            switch(phase){
                case 0->{if(c!=null&&age>=8)server(mc,SurveyRanks::seed);}
                case 1->{if(ready&&c!=null&&c.career.rank==1&&c.gold==startingSilver){
                    Net.send("hire",3,0);advance();
                }}
                case 2->{if(c!=null&&c.count()==6){
                    for(int id=1;id<people.length;id++){
                        var m=c.roster.get(c,id);
                        check(m.role==0&&m.origin==0&&m.joined==c.day()&&(id<=3||m.source.equals("招募")),"newcomer "+id);
                        people[id]=Card.of(c,m);
                    }
                    Net.send("promote",2,1);Net.send("promote",4,2);
                    Net.send("promote",5,1);Net.send("promote",6,1);
                    advance();
                }}
                case 3->{if(c!=null&&c.trained==4){
                    Net.send("issue",1,1);Net.send("issue",2,1);advance();
                }}
                case 4->{if(c!=null&&c.company.uses(1)&&c.company.uses(2))server(mc,SurveyRanks::road);}
                case 5,11->{if(ready&&c!=null&&c.encounter>=0){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;
                    Net.send("fight",0,0);advance();
                }}
                case 6,12->{if(live(mc)){boolean wall=phase==12;server(mc,p->inspect(p,wall));}}
                case 7,13->{
                    boolean wall=phase==13;
                    if(seen(mc,wall)){
                        mc.getToasts().clear();look(mc,wall?180:0,11);
                        if(age<26)return;
                        capture(wall?"ranks-watch":"ranks-field");
                        server(mc,p->clash(p,wall));
                    }
                }
                case 8->{if(ready&&c!=null&&c.battles==1){restore(mc);server(mc,SurveyRanks::returnToKeep);}}
                case 9->{if(ready&&c!=null&&c.here==KEEP){
                    Net.send("treat",0,0);Net.send("post",5,1);Net.send("post",6,1);advance();
                }}
                case 10->{if(c!=null&&c.sites.get(KEEP).watch[1]==6&&c.company.injured()==0)server(mc,SurveyRanks::relief);}
                case 14->{if(ready&&c!=null&&c.battles==2){restore(mc);server(mc,SurveyRanks::survivors);}}
                case 15->{if(ready&&c!=null){
                    Net.send("post",5,-1);Net.send("post",6,-1);advance();
                }}
                case 16->{if(c!=null&&c.count()==4&&c.sites.get(KEEP).watch[1]==4)server(mc,SurveyRanks::finish);}
                case 17->{if(ready){
                    trace("RANKS_END errors=0 checks="+checks+" battles=2 saved="+saves+" inventory=true");
                    advance();Survey.complete(mc);
                }}
            }
        }catch(AssertionError|RuntimeException ex){failure=ex.toString();}
    }
}
