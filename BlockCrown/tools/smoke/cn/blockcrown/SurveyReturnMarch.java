package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Chronicle;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.MusterRoll;
import cn.blockcrown.sim.Stories;
import cn.blockcrown.sim.Strategy;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_J;

/** Follow the nearest lord from the exile letter to a real two-column
 * assault. Only the opening map is staged. No order, arrival, gate health,
 * objective, field result or grant of land is written by the survey. */
final class SurveyReturnMarch {
    private static final int HOME=1,EXILE=MusterRoll.EXILE;
    private static Trial current;

    private static Stories.Option choice(Campaign c,int id,int action){
        for(var option:Council.page(c,id).options())
            if((option.packet()&31)==action&&option.available())return option;
        throw new AssertionError("missing option "+id+"/"+action);
    }
    private static void setup(Campaign c){
        check(c.here==0&&c.battles==0&&c.career.realm==Dominion.FREE,"new campaign only");
        c.command("oath",0,0);
        var oath=choice(c,MusterRoll.OATH,1);
        c.command("council",MusterRoll.OATH,oath.packet());
        check(c.career.rank==1&&c.career.realm==0,"oath");
        c.gold=450;c.cargo[0]=26;c.morale=95;c.safeUntil=c.time+30*Campaign.PER_DAY;
        for(int i=0;i<c.sites.size();i++)if(i!=HOME&&c.sites.get(i).faction==0)c.war.cede(c,i,3);
        c.war.cede(c,HOME,2);
        var gate=c.sites.get(HOME);gate.watch=new int[]{6,0,0,0};gate.wall=45;gate.work=0;
        for(var p:c.parties){
            if(p.kind==Dominion.NOBLE&&p.faction==0){
                p.count=p.hero==0?22:18;p.intent=Strategy.REST;p.path.clear();
                p.destination=p.camp=-1;p.readyAt=p.inactiveUntil=p.rethink=0;
            }else if(p.kind==1||p.kind==2||p.kind==Dominion.NOBLE){
                p.count=0;p.inactiveUntil=p.readyAt=c.time+30*Campaign.PER_DAY;p.path.clear();
            }
        }
        c.spendHours(24);c.paused=true;c.speed=5;
        check(c.roll.commission(c)==EXILE&&c.domain.lands(c,0)==0&&c.career.stipend(c)==0&&
            c.war.nations[0].target==HOME&&c.war.armed(c,0)==40,"lost court, pay or expedition");
    }
    private static boolean signed(Campaign c,String title){
        var rows=c.chronicle.pages.stream().filter(e->e.realm==0&&e.title.equals(title)).toList();
        return rows.size()==1&&rows.get(0).answerRole==Chronicle.WITNESS&&
            !rows.get(0).answer.isBlank()&&rows.get(0).detail.isEmpty();
    }
    private static void plan(){
        Trial r=current;
        change("last holding",SurveyReturnMarch::setup);
        act("open service",v->press(v.map,GLFW_KEY_J));
        act("read incoming dispatch",v->{
            var item=Council.page(v.c,EXILE);
            check(item!=null&&v.c.career.stipend(v.c)==0,"no unpaid exile");
            photo("service");v.option("待答："+item.title()).hit(v.map);
        });
        waitFor("exile letter",v->{
            if(!tab(v.map,"REALM")||number(v.council,"selected")!=EXILE)return false;
            var item=Council.page(v.c,EXILE);v.require(item.title());
            if(number(v.council,"leaf")==0)photo("letter");
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){v.click("下页");return false;}
            var label=v.ink.stream().map(Ink::text).filter(s->s.startsWith("答复 ")).findFirst();
            if(label.isPresent())v.click(label.get());
            return true;
        });
        act("stay with the court",v->v.option(choice(v.c,EXILE,1).label()).hit(v.map));
        waitFor("confirm",v->{
            check("CHECK".equals(member(v.council,"view").toString())&&
                choice(v.c,EXILE,1).equals(member(v.council,"review")),"wrong proposal");
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){v.click("下页");return false;}
            v.click("确认执行");return true;
        });
        waitFor("exile receipt",v->{
            if(Council.page(v.c,EXILE)!=null)return false;
            check(signed(v.c,"没有营门")&&v.c.career.realm==0&&v.c.career.stipend(v.c)==0,"lost service");
            var receipt=(Council.Sheet)member(v.council,"receipt");
            check(receipt!=null&&receipt.speaker()<0&&receipt.title().equals("没有营门")&&
                String.join("\n",receipt.lines()).equals(v.c.chronicle.pages.get(0).answer),"lost quartermaster's reply");
            v.click("军役");return true;
        });
        act("follow the nearest lord",v->{
            r.slot=v.c.career.appointment(v.c);check(r.slot>=0,"missing officer");
            var army=v.c.parties.get(r.slot);
            check(army.faction==0&&Math.hypot(v.c.x-army.x,v.c.y-army.y)>10,"no march needed");
            r.unit=army.name;r.before=v.c.count();
            trace("RETURNMARCH_DEPART d="+v.c.day()+" rank="+v.c.career.rank+" target="+r.unit+" at="+army.x+","+army.y);
            v.option("跟随"+army.name).hit(v.map);
            r.phase=1;
        });
        act("back from the walls",v->{
            check(r.restored&&v.c.career.realm==0&&v.c.career.stipend(v.c)>0&&signed(v.c,"旗又升起来了")&&
                v.c.sites.get(HOME).faction==0&&v.c.victories==1,"restoration missing on client");
            if(!tab(v.map,"SERVICE"))press(v.map,GLFW_KEY_J);
        });
        act("chronicle",v->v.click("军旅年表"));
        act("restored colours",v->{
            check(v.ink.stream().anyMatch(i->i.text().contains("旗又升起来了")),"restoration not in journal");
            photo("home");
        });
    }

    private static final class Trial {
        final String world=Survey.scratch;
        final CameraType camera;
        final boolean hide;
        volatile String error,shot;
        volatile boolean busy,prepared,restored;
        int phase,age,slot,before,hand,watch;
        private ListTag bag;
        String unit;
        private Battle battle;
        private Siege wall;
        private boolean pursuing,attached,storm,invested,breached;
        private int moved;
        Trial(Minecraft mc){camera=mc.options.getCameraType();hide=mc.options.hideGui;}
        void safety(ServerPlayer p){
            check("returnmarch".equals(System.getProperty("blockcrown.survey"))&&world!=null&&world.startsWith("Survey")&&
                world.equals(Survey.scratch)&&p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath()
                .normalize().getFileName().toString().equals(world)&&p.level()==p.getServer().overworld()&&
                !p.getPersistentData().contains(Battle.BACKUP),"not a disposable world");
        }
        void march(ServerPlayer p){
            if(prepared)return;
            safety(p);
            var data=CampaignData.get(p);var c=data.state;
            if(c.career.attached!=slot&&c.career.join!=slot&&!attached)return;
            // Accelerate only the ordinary campaign clock. Route finding,
            // following, food, the weekly order and the investment all run.
            for(int i=0;i<24&&c.encounter<0;i++){
                check(c.day()<20&&c.domain.lands(c,0)==0&&c.career.realm==0,"lost the expedition "+c.message);
                var lord=c.parties.get(slot);
                pursuing|=c.career.join==slot;
                c.paused=false;c.tick();
                if(c.career.attached==slot){
                    attached=true;
                    check(c.x==lord.x&&c.y==lord.y,"column and player diverged");
                    if(lord.intent==Strategy.STORM&&!lord.path.isEmpty()){storm=true;moved++;}
                    invested|=lord.camp==HOME;
                }
            }
            data.setDirty();
            if(c.encounter<0)return;
            var wing=c.career.reinforcement(c);
            check(pursuing&&attached&&storm&&invested&&c.here==HOME&&c.domain.marshal==slot&&
                c.parties.get(c.encounter).kind==Dominion.GATE&&wing!=null&&c.career.support(c)==24&&
                c.career.rank==1&&c.career.stipend(c)==0,"not serving the real attack");
            var restoredLine=CampaignData.load(data.save(new CompoundTag())).state;
            check(restoredLine.career.support(restoredLine)==24,"column lost on reload");
            hand=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
            watch=c.sites.get(HOME).guards();
            trace("RETURNMARCH_CAMP d="+c.day()+" steps="+moved+" lead="+unit+" wing="+wing.name+" watch="+watch);
            Net.sendView(p,c,0);prepared=true;
        }
        private Vec3 at(int x,int z){return wall.ground.required(wall.x+x,wall.z+z);}
        void look(ServerPlayer p,int x,int z,Vec3 there){
            Vec3 from=at(x,z),to=there.subtract(from.add(0,p.getEyeHeight(),0));
            p.connection.teleport(from.x,from.y,from.z,(float)Math.toDegrees(Math.atan2(-to.x,to.z)),
                (float)-Math.toDegrees(Math.atan2(to.y,to.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        void join(ServerPlayer p){
            if(battle!=null)return;
            battle=field(p);check(battle!=null&&p.level().dimension()==Battle.DIM,"missing field");
            wall=(Siege)member(battle,"siege");
            check(wall!=null&&!wall.defending&&wall.cart!=null&&!wall.opened,"no ram");
            int leaders=0,mask=0,allies=0,watchmen=0;
            for(var s:wall.artillery.men){
                if(s.auxiliary){
                    check(s.friendly()&&!battle.commands(s),"recruit commanded a lord");
                    allies++;
                    if(s.captain()){leaders++;mask|=1<<(s.face()-8);}
                }
                if(!s.friendly()){
                    check(s.watchman,"not actual guards");
                    // Keep a stable contest behind the gate. The garrison is
                    // moved to the inner road, never deleted or counted dead.
                    battle.disengage(s);s.stopUsingItem();s.setNoAi(true);
                    battle.reposition(s,at((watchmen%5-2)*2,28+watchmen/5*3),180);
                    watchmen++;
                }
            }
            check(allies==24&&leaders==2&&mask==3&&watchmen==watch,"wrong officers or wall contingent "+leaders+"/"+allies+"/"+mask+"/"+watchmen);
            trace("RETURNMARCH_FIELD captains="+leaders+" allies="+allies+" guards="+watchmen+" position="+wall.x+","+wall.z);
            look(p,4,-26,at(0,-9).add(0,4,0));
        }
        void fieldStep(ServerPlayer p){
            if(p.level().dimension()!=Battle.DIM||field(p)==null)return;
            if(wall==null){join(p);return;}
            int t=wall.age;
            check(t<1080,"stalled at "+wall.status());
            if(!wall.opened){
                if(t>=55&&!framed){shot="ram";framed=true;}
                check(wall.cart!=null,"ram destroyed");
                if(wall.cartZ()-p.getZ()>4.1)
                    look(p,3,(int)Math.floor(wall.cartZ()-wall.z)-1,at(0,0).add(0,4,0));
            }else if(!breached){
                breached=true;
                trace("RETURNMARCH_BREAK t="+t+" gate="+wall.hits());
                look(p,-2,12,at(1,22).add(0,1.3,0));
            }else if(!raised&&wall.objective.percent()>=20){
                raised=true;shot="crest";
            }
        }
        private boolean framed,raised;
        void finish(ServerPlayer p){
            safety(p);
            var data=CampaignData.get(p);var c=data.state;
            check(battle!=null&&field(p)==null&&breached&&wall.opened&&c.battles==1&&c.victories==1&&
                c.fieldRecord.present()&&c.fieldRecord.personal()&&c.fieldRecord.won()&&c.encounter<0,"no personal victory");
            int guard=c.sites.get(HOME).guards(),active=c.war.armed(c,0);
            check(c.career.realm==0&&c.career.rank==1&&c.career.stipend(c)>0&&c.domain.lands(c,0)==1&&
                c.sites.get(HOME).faction==0&&guard>0&&active+guard<=40&&c.count()<=before&&
                signed(c,"没有营门")&&signed(c,"旗又升起来了"),"bad restored court or army");
            var after=CampaignData.load(data.save(new CompoundTag())).state;
            check(after.domain.lands(after,0)==1&&after.career.stipend(after)>0&&signed(after,"旗又升起来了")&&
                after.fieldRecord.summary().equals(c.fieldRecord.summary()),"bad restored save");
            check(hand==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"field equipment leaked");
            trace("RETURNMARCH_HOME d="+c.day()+" field="+active+" guard="+guard+" wages="+c.career.stipend(c)+" saved=true");
            restored=true;
        }
        void run(Minecraft mc,java.util.function.Consumer<ServerPlayer> op){
            if(busy)return;
            busy=true;
            SurveyTowns.drive(mc,p->{
                try{op.accept(p);}catch(AssertionError|RuntimeException e){error=e.toString();}finally{busy=false;}
            });
        }
        void restore(Minecraft mc){mc.options.setCameraType(camera);mc.options.hideGui=hide;}
        void next(){phase++;age=0;}
    }
    static void tick(Minecraft mc){
        if(current==null||!current.world.equals(Survey.scratch))current=new Trial(mc);
        Trial r=current;
        try{
            if(r.error!=null)throw new AssertionError(r.error);
            if(r.phase==0){
                SurveyChapters.run(mc,"returnmarch",SurveyReturnMarch::plan,
                    ()->"restored="+r.restored+" attached="+r.attached+" breach="+r.breached+" steps="+r.moved);
                return;
            }
            check(++r.age<(r.phase==4?1200:360),"timeout phase "+r.phase+" age="+r.age);
            if(r.shot!=null){var name=r.shot;r.shot=null;photo(name);}
            switch(r.phase){
                case 1->{if(r.prepared)r.next();else r.run(mc,r::march);}
                case 2->{
                    if(r.age==10)photo("columns");
                    if(r.age>=18){Net.send("fight",0,0);r.next();}
                }
                case 3->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    mc.getToasts().clear();r.next();
                }}
                case 4->{
                    if(mc.screen instanceof CampaignScreen){r.next();break;}
                    if(live(mc))r.run(mc,r::fieldStep);
                }
                case 5->{
                    if(!r.restored)r.run(mc,r::finish);
                    else{r.restore(mc);r.phase=0;}
                }
            }
        }catch(RuntimeException|AssertionError e){
            trace("RETURNMARCH_ERROR phase="+r.phase+" age="+r.age+" "+e);trace("RETURNMARCH_END errors=1");
            r.restore(mc);mc.stop();
        }
    }
}
