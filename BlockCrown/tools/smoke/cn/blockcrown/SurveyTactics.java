package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyTowns.drive;

/** Four real field encounters in a scratch single-player world. Sample server
 * actors in the local tactical frame. The camera never moves the commander. */
final class SurveyTactics {
    private static final int[] HERO={0,1,4,3};
    private static final FieldPlan.Opening[] EXPECT={
        FieldPlan.Opening.CHARGE,FieldPlan.Opening.SCREEN,FieldPlan.Opening.HOOK,FieldPlan.Opening.RESERVE};
    private static final AtomicInteger errors=new AtomicInteger();
    private static int round,phase,age,total;
    private static CameraType oldCamera;
    private static boolean oldGui;
    private static FieldPlan site;
    private static Drill current;

    private static final class Drill {
        final int hero=HERO[round];
        final FieldPlan.Opening opening=EXPECT[round];
        final boolean wheel=opening==FieldPlan.Opening.CHARGE||opening==FieldPlan.Opening.HOOK;
        // The two shield-wall drills each include one real allied commander
        // and one of that commander's foot soldiers, within the same 25 seats.
        final int grade=opening==FieldPlan.Opening.SCREEN?4:opening==FieldPlan.Opening.RESERVE?5:0;
        final int realm=grade==4?2:3,chief=grade==4?5:7,sovereign=grade==4?4:6;
        final String name=opening.name().toLowerCase(Locale.ROOT);
        FieldPlan plan;
        ListTag inventory;
        int slot,battles;
        double y;
        int cleanAt;
        boolean cleanShot;
        volatile boolean ready,early,late,returned,rankChecked;
        void check(boolean test,String why){
            if(!test){errors.incrementAndGet();trace("DRILL_ERROR "+opening+" "+why);}
        }
    }

    // Find one dry, open patch for all four captains. Neither the height map
    // nor the real blocks are edited. An actual bottleneck overrides tactics.
    private static FieldPlan meadow(long seed){
        var atlas=Terrain.atlas(seed);
        FieldPlan best=null;
        int score=Integer.MAX_VALUE;
        for(int n=0;n<36;n++){
            int x=Realm.PLACES[0].bx()+145+(n%6)*61;
            int z=Realm.PLACES[0].bz()-180+(n/6)*57;
            if(Realm.near(x,z)>=0)continue;
            var plan=FieldPlan.choose(atlas,x,z,x,z+26);
            if(plan.choke()||plan.files()!=9)continue;
            int low=999,high=-999,penalty=0;
            for(int u=-17;u<=17;u+=2)for(int v=-9;v<=35;v+=2){
                var col=atlas.column(plan.bx(u,v),plan.bz(u,v));
                if(col.span()||col.flooded()||col.site()>=0)penalty+=5000;
                if(col.kind()==Terrain.FOREST)penalty+=6;
                low=Math.min(low,col.floor());high=Math.max(high,col.floor());
            }
            int cost=40*(high-low)+penalty;
            if(cost<score){score=cost;best=plan;}
            if(score<=40)break;
        }
        return best;
    }
    private static void deploy(ServerPlayer p,Drill r){
        var c=CampaignData.get(p).state;
        if(site==null)site=meadow(c.seed);
        if(site==null){r.check(false,"no open ground");r.ready=true;return;}
        r.plan=site;
        r.check(site.opening(r.hero)==r.opening,"general mapped to wrong opening");
        r.inventory=p.getInventory().save(new ListTag());r.slot=p.getInventory().selected;
        r.battles=c.battles;
        c.renown=180;c.gold=2000;c.morale=90;c.cargo[0]=90;c.paused=true;c.career.wounds=0;
        c.troops=new int[]{0,9,7,9};
        c.company=new Company();c.company.issued=c.company.contracts=15;
        c.gear.color=6;c.gear.worn=new int[]{3,3,2,2,2};
        c.setFoot(site.x(),site.z(),false);
        if(r.grade>0){
            var officer=Dominion.lord(c,r.chief);
            if(officer==null){r.check(false,"missing allied officer");r.plan=null;r.ready=true;return;}
            c.troops[1]--;c.troops[3]--;
            c.career.realm=c.gear.color=r.realm;c.career.rank=r.grade;
            officer.x=c.x;officer.y=c.y;officer.camp=-1;officer.count=2;
            c.command("enrol",c.parties.indexOf(officer),0);
            c.paused=true;
            r.check(c.career.attached==c.parties.indexOf(officer)&&c.career.support(c)==2&&
                Dominion.commander(c)==r.chief,"formation did not join its field commander");
        }
        Campaign.Party enemy=Dominion.lord(c,r.hero);
        if(enemy==null){r.check(false,"lord missing");r.plan=null;r.ready=true;return;}
        enemy.x=c.x;enemy.y=c.y+26./Terrain.SCALE;enemy.count=27;enemy.camp=-1;
        c.encounter=c.parties.indexOf(enemy);
        r.y=Terrain.atlas(c.seed).column(site.x(),site.z()).floor()+1;
        r.check(c.here<0&&c.defence()<0,"expected open field");
        trace("DRILL_START "+r.opening+" hero="+r.hero+" "+Dominion.LORDS[r.hero]+
            " formation="+site+" order="+(r.wheel?5:2));
        Net.sendView(p,c,0);r.ready=true;
    }

    private static void observe(ServerPlayer p,Drill r){
        if(p.serverLevel().dimension()!=Battle.DIM||r.late)return;
        var men=p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(85));
        int t=0;
        for(var s:men)t=Math.max(t,s.tickCount);
        if(r.grade>0&&!r.rankChecked&&t>=4)authority(p,r);
        if(t<68||r.early&&t<110)return;
        boolean first=!r.early;
        var targets=new IdentityHashMap<Soldier,Integer>();
        int ours=0,theirs=0,assigned=0,wings=0,enemyWings=0,foot=0,horse=0;
        int spread=0,peak=0,miss=0,leader=0,wrong=0,advance=0;
        double footDepth=0,horseDepth=0,wide=0;
        FieldPlan f=r.plan;
        for(var s:men){
            if(!s.isAlive())continue;
            if(s.opponent instanceof Soldier other){
                if(other.friendly()==s.friendly())wrong++;
                targets.merge(other,1,Integer::sum);
            }
            double dx=s.getX()-s.station.x,dz=s.getZ()-s.station.z;
            double depth=-dx*f.dx()-dz*f.dz();
            double lateral=(s.getX()-f.x()-.5)*f.dz()-(s.getZ()-f.z()-.5)*f.dx();
            if(s.friendly()){
                ours++;
                if(s.opponent instanceof Soldier)assigned++;
            }else{
                theirs++;
                if(s.captain()&&s.face()==8+r.hero)leader++;
                if(s.role==1){foot++;footDepth+=depth;if(depth>1.4)advance++;}
                if(s.role==3&&s.isPassenger()){horse++;horseDepth+=depth;}
            }
            if(s.flank!=null&&s.isPassenger()){
                double x=s.flank.x-f.x()-.5,z=s.flank.z-f.z()-.5;
                double across=x*f.dz()-z*f.dx(),along=x*f.dx()+z*f.dz();
                r.check(Math.abs(across)>=7&&Math.abs(along-(s.friendly()?21:6))<=4,"invalid flank point");
                if(s.friendly()){
                    if(depth< -1.4&&lateral*across>0)wings|=across<0?1:2;
                    wide=Math.max(wide,Math.abs(lateral));
                }else enemyWings|=across<0?1:2;
            }
        }
        for(var s:men)if(s.isAlive()){
            int n=targets.getOrDefault(s,0);
            if(s.engaged!=n)miss++;
            if(!s.friendly()&&n>0){spread++;peak=Math.max(peak,n);}
        }
        footDepth/=Math.max(1,foot);horseDepth/=Math.max(1,horse);
        trace(String.format(Locale.ROOT,
            "DRILL_SAMPLE %s age=%d ours=%d theirs=%d foot=%.2f moving=%d/%d horse=%.2f riders=%d wings=%d enemyWings=%d width=%.1f assigned=%d spread=%d peak=%d mismatches=%d",
            r.opening,t,ours,theirs,footDepth,advance,foot,horseDepth,horse,wings,enemyWings,wide,assigned,spread,peak,miss));
        if(first){
            r.check(t<=90,"missed early window "+t);
            r.check(ours==25&&theirs==27&&leader==1&&foot>0&&horse>=2,"incomplete formation");
            r.check(wrong==0&&miss==0&&assigned>=ours-1,"reservation bookkeeping");
            r.check(spread>=8&&peak<=8,"allies converged on too few targets");
            if(r.wheel)r.check(wings==3&&wide>8,"friendly cavalry did not wheel out");
            if(r.opening==FieldPlan.Opening.CHARGE)r.check(advance>=foot/2&&horseDepth>1,"charge held back");
            else r.check(advance<foot/2,"foot line broke early");
            if(r.opening==FieldPlan.Opening.HOOK)r.check(enemyWings==3&&horseDepth>1,"missing enemy hook");
            else r.check(enemyWings==0,"unexpected enemy wheel");
            if(!r.wheel)r.check(Math.abs(horseDepth)<1.5,"horses released early");
            r.early=true;
            if(r.wheel)r.late=true;
        }else{
            // At tick 110 the screen has advanced, the reserved infantry have
            // not, and both sets of cavalry are still waiting for their cue.
            r.check(t<122,"missed release window "+t);
            if(r.opening==FieldPlan.Opening.SCREEN)r.check(advance>=foot/2,"screen did not release");
            else r.check(advance<foot/2,"reserve committed before tick 122");
            r.late=true;
        }
    }
    // The mandate is fixed on deployment. Test each rank on its own encounter
    // before either army advances. No relabelling of units or live rank edits.
    private static void authority(ServerPlayer p,Drill r){
        var c=CampaignData.get(p).state;
        var men=p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(85),Soldier::isAlive);
        var before=new IdentityHashMap<Soldier,Integer>();
        boolean leads=r.grade==5;
        try{
            var sessions=CampaignServer.class.getDeclaredField("FIELDS");
            sessions.setAccessible(true);
            var field=(Battle)((java.util.Map<?,?>)sessions.get(null)).get(p.getUUID());
            var directive=Battle.class.getDeclaredMethod("orderFor",Soldier.class);
            var receives=Battle.class.getDeclaredMethod("receivesOrder",Soldier.class);
            directive.setAccessible(true);receives.setAccessible(true);
            if(field==null||men.isEmpty()){r.check(false,"missing command fixture");return;}
            r.check(c.career.rank==r.grade&&Battle.mayLead(c,Dominion.lord(c,r.chief))==leads&&
                !Battle.mayLead(c,Dominion.lord(c,r.sovereign))&&!Battle.mayLead(c,Dominion.lord(c,r.hero)),
                "authority over the wrong commander");
            int own=0,aid=0,captain=0,underOrders=0;
            for(var s:men){
                boolean allowed=s.friendly()&&(!s.auxiliary||leads);
                if(s.friendly()&&!s.auxiliary)own++;
                if(s.auxiliary){
                    aid++;
                    r.check(s.friendly()&&s.side()==r.realm,"foreign reinforcement");
                    if(s.captain()&&s.face()==8+r.chief&&s.role==3)captain++;
                }
                if((boolean)receives.invoke(field,s))underOrders++;
                r.check((boolean)receives.invoke(field,s)==allowed&&
                    (int)directive.invoke(field,s)==(allowed?2:0),"initial command scope");
                if(s.friendly()&&s.role==3){before.put(s,s.runThrough);s.runThrough=200;}
            }
            r.check(own==23&&aid==2&&captain==1&&underOrders==(leads?25:23),"wrong allied seats");
            for(int i=0;i<3;i++)field.groupOrder();
            field.order(1);
            int commanded=0,signals=0;
            for(var s:men){
                boolean allowed=s.friendly()&&(!s.auxiliary||leads),selected=allowed&&s.role==3;
                boolean received=(boolean)receives.invoke(field,s);
                if(received)commanded++;
                if(s.gesture()==Motion.SIGNAL&&s.motionStart==s.tickCount&&s.role==3)signals++;
                r.check(received==selected&&(int)directive.invoke(field,s)==(!allowed?0:selected?1:2),
                    "wrong group order at rank "+r.grade);
                if(before.containsKey(s))r.check(s.runThrough==(selected?-1:200),"wrong pursuit reset");
            }
            trace("DRILL_AUTHORITY rank="+r.grade+" commander="+r.chief+" army="+underOrders+
                " cavalry="+before.size()+" commanded="+commanded+" signals="+signals);
            r.check(before.size()==9&&commanded==(leads?9:8),"wrong cavalry authority");
            r.check(signals==1,"wrong reinforcement signal");
            field.order(2);
            field.groupOrder();
        }catch(ReflectiveOperationException ex){
            r.check(false,"command probe "+ex);
        }finally{
            before.forEach((s,value)->s.runThrough=value);
            r.rankChecked=true;
        }
    }
    private static void confirm(ServerPlayer p,Drill r){
        var c=CampaignData.get(p).state;
        var f=r.plan;
        var area=new AABB(f.x()-100,Terrain.LOW,f.z()-100,f.x()+100,Terrain.LOW+Terrain.DEPTH,f.z()+100);
        int stray=p.getServer().getLevel(Battle.DIM).getEntities((net.minecraft.world.entity.Entity)null,area,
            e->e instanceof Soldier||e instanceof Arrow||e.getTags().contains(Battle.MOUNT)).size();
        boolean restored=!p.getPersistentData().contains(Battle.BACKUP)&&p.level()==p.getServer().overworld()
            &&p.getInventory().selected==r.slot&&p.getInventory().save(new ListTag()).equals(r.inventory);
        r.check(restored&&stray==0,"inventory or actors leaked");
        r.check(c.encounter<0&&c.battles==r.battles+1,"retreat not settled");
        trace("DRILL_RETURN "+r.opening+" restored="+restored+" stray="+stray+" battles="+c.battles);
        r.returned=true;
    }
    // Standalone client camera, never added to the world or sent to the server.
    private static void overview(Minecraft mc,Drill r,boolean clean){
        var f=r.plan;
        // Keep the spruce on the far side and use one fixed view for all four
        // openings so that the line can be compared without a camera reversal.
        int side=clean?22:17,forward=clean?5:1;
        int aimSide=clean?3:0,aimDepth=clean?12:10;
        var eye=new ArmorStand(mc.level,f.bx(side,forward)+.5,r.y+(clean?13:9),f.bz(side,forward)+.5);
        Vec3 to=new Vec3(f.bx(aimSide,aimDepth)+.5,r.y+1.2,f.bz(aimSide,aimDepth)+.5).subtract(eye.getEyePosition());
        eye.setYRot(eye.yRotO=(float)Math.toDegrees(Math.atan2(-to.x,to.z)));
        eye.yHeadRot=eye.yHeadRotO=eye.getYRot();
        eye.setXRot(eye.xRotO=(float)Math.toDegrees(Math.atan2(-to.y,to.horizontalDistance())));
        eye.xo=eye.getX();eye.yo=eye.getY();eye.zo=eye.getZ();
        // Vanilla draws the player's lance over any first-person camera with HUD.
        mc.options.setCameraType(clean?CameraType.FIRST_PERSON:CameraType.THIRD_PERSON_BACK);
        mc.setCameraEntity(eye);
    }
    private static void resetCamera(Minecraft mc){
        mc.setCameraEntity(mc.player);mc.options.setCameraType(oldCamera);mc.options.hideGui=oldGui;
    }
    private static void nextPhase(int n){phase=n;age=0;}
    private static void finish(Minecraft mc){
        resetCamera(mc);
        trace("DRILL_END errors="+errors.get()+" rounds="+round+" ticks="+total);
        Survey.complete(mc);
    }
    static void tick(Minecraft mc){
        if(total++==0){oldCamera=mc.options.getCameraType();oldGui=mc.options.hideGui;}
        age++;
        Drill r=current;
        if(age>260||total>1460&&phase<4||total>1500){
            errors.incrementAndGet();trace("DRILL_ERROR timeout phase="+phase+" round="+round);
            if(live(mc)&&phase<4){resetCamera(mc);Net.send("open",0,0);nextPhase(4);return;}
            finish(mc);return;
        }
        switch(phase){
            case 0 -> {
                if(!(mc.screen instanceof CampaignScreen)||age<8)return;
                Drill fresh=new Drill();current=fresh;
                drive(mc,p->deploy(p,fresh));nextPhase(1);
            }
            case 1 -> {
                if(!r.ready||age<8)return;
                if(r.plan==null){finish(mc);return;}
                Net.send("fight",0,0);Net.send("command",r.wheel?5:2,0);nextPhase(2);
            }
            case 2 -> {
                if(!live(mc))return;
                mc.options.hideGui=false;overview(mc,r,false);nextPhase(3);
            }
            case 3 -> {
                if(!live(mc))return;
                if(age%2==1&&!r.late)drive(mc,p->observe(p,r));
                if(r.early&&r.cleanAt==0){
                    capture("drill-"+r.name);r.cleanAt=Math.max(83,age+12);mc.options.hideGui=true;
                    overview(mc,r,true);
                }
                if(r.cleanAt>0&&!r.cleanShot&&age>=r.cleanAt){
                    capture("drill-"+r.name+"-wide");r.cleanShot=true;
                }
                if(r.cleanShot&&r.late){
                    if(r.grade>0)r.check(r.rankChecked,"authority was not exercised");
                    resetCamera(mc);Net.send("open",0,0);nextPhase(4);
                }
            }
            case 4 -> {
                if(age==5&&live(mc))Net.send("open",0,0);
                if(mc.screen instanceof CampaignScreen){drive(mc,p->confirm(p,r));nextPhase(5);}
            }
            case 5 -> {
                if(!r.returned)return;
                if(++round==HERO.length)finish(mc);else nextPhase(0);
            }
        }
    }
}
