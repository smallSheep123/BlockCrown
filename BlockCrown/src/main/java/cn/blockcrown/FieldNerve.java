package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldCourage;
import cn.blockcrown.sim.FieldPlan;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Local morale on ordinary open fields only. A fighter who falls back stays
 * on his original ledger, can still be struck, and returns on foot. */
final class FieldNerve {
    private static final int OURS=0, FOE=1, SUPPORT=2;
    private final Battle battle;
    private final ServerPlayer hero;
    private final FieldGround ground;
    private final FieldPlan plan;
    private final FieldTactics tactics;
    private final FieldOfficers officers;
    private final List<Soldier> men;
    private final IdentityHashMap<Soldier,Man> roll=new IdentityHashMap<>();
    private final Section[] sections=new Section[3];
    private int moving,checkAt=Integer.MAX_VALUE,restored;
    int waves,paths,attempts,calls,finished;
    double longest;

    private static final class Man {
        final Soldier s;
        final Section wing;
        final boolean officer;
        boolean fallen;
        int immune,margin;
        Move move;
        Man(Soldier s,Section wing,boolean officer){this.s=s;this.wing=wing;this.officer=officer;}
    }
    private static final class Move {
        final LivingEntity enemy;
        final Vec3 from,to;
        final int until;
        boolean shield;
        Move(LivingEntity threat,Vec3 start,Vec3 goal,int deadline){
            enemy=threat;from=start;to=goal;until=deadline;
        }
    }
    private static final class Section {
        final ArrayList<Man> ranks=new ArrayList<>();
        final ArrayList<Soldier> officers=new ArrayList<>(3);
        final FieldCourage.Section shock=new FieldCourage.Section();
        final int id,morale,spirit;
        final Vec3[] down=new Vec3[FieldCourage.MEMORY];
        int moving,reactions;
        Section(int id,int morale,int spirit){this.id=id;this.morale=morale;this.spirit=spirit;}
    }
    private static Section followers(Campaign c,int id,Campaign.Party leader){
        if(leader==null||leader.faction<0||leader.faction>=c.war.nations.length)
            return new Section(id,44,0);
        var nation=c.war.nations[leader.faction];
        int prestige=leader.hero>=0&&leader.hero<c.compact.prestige.length?c.compact.prestige[leader.hero]:0;
        return new Section(id,nation.morale,FieldCourage.standing(nation.authority,prestige));
    }
    FieldNerve(Battle b,ServerPlayer hero,Campaign c,FieldGround ground,FieldPlan plan,
               FieldTactics tactics,FieldOfficers officers,List<Soldier> men){
        battle=b;this.hero=hero;this.ground=ground;this.plan=plan;this.men=men;this.tactics=tactics;
        this.officers=officers;
        sections[OURS]=new Section(OURS,c.morale,c.honour.resolve(c)+c.household.fightingSpirit());
        sections[FOE]=followers(c,FOE,c.parties.get(c.encounter));
        int ally=c.career.attached;
        sections[SUPPORT]=followers(c,SUPPORT,ally<0||ally>=c.parties.size()?null:c.parties.get(ally));
        for(var s:men){
            var section=sections[!s.friendly()?FOE:s.auxiliary?SUPPORT:OURS];
            var member=new Man(s,section,s.captain()||officers.officer(s));
            if(member.officer)section.officers.add(s);
            section.ranks.add(member);roll.put(s,member);
        }
    }
    /** Called by the existing death pass. Removed or unloaded live units do
     * not enter the casualty window. There is no independent entity scan. */
    void casualty(Soldier soldier,int now){
        if(soldier.getHealth()>0)return;
        var man=roll.get(soldier);
        if(man==null||man.fallen)return;
        man.fallen=true;
        end(man,now);
        var wing=man.wing;
        int i=wing.shock.fallen(now,soldier.getX(),soldier.getY(),soldier.getZ(),man.officer);
        wing.down[i]=soldier.position().add(0,.85,0);
        checkAt=Math.min(checkAt,now+2);
    }
    void tick(int now){
        if(now<checkAt)return;
        // A loss in another section can be one tick younger than this pulse.
        boolean pending=false;
        for(var wing:sections){
            if(wing.shock.pulse(now))respond(wing,now);
            pending|=wing.shock.pending();
        }
        checkAt=pending?now+1:Integer.MAX_VALUE;
    }
    private boolean committed(Soldier s,int now){
        var h=s.hand;
        return h==null||h.cease||h.read!=null||h.step!=null||h.holdUntil>now||h.recover>now||s.marked!=null||s.impactAt>=0||
               s.isUsingItem()&&!s.getUseItem().is(Items.SHIELD)||s.hurtTime>3||now<battle.readyAt(s);
    }
    private boolean canLeave(Man man,int now){
        var s=man.s;
        if(!s.isAlive()||s.level()!=ground.level||s.isNoAi()||man.move!=null||s.seated())return false;
        return FieldCourage.available(s.role,battle.standingOrder(s),man.officer,
            battle.signalled(s)||battle.mustering(s)||tactics.guarding(s)!=null,
            s.isPassenger(),committed(s,now),now,man.immune);
    }
    private boolean captainNearby(Man man){
        double reach=FieldCourage.COVER*FieldCourage.COVER;
        if(man.wing.id==OURS&&man.s.distanceToSqr(hero)<=reach&&man.s.hasLineOfSight(hero))return true;
        for(var leader:man.wing.officers){
            if(officers.officer(leader)){
                if(officers.covers(leader,man.s,battle.time()))return true;
            }else if(leader.isAlive()&&leader.level()==ground.level&&
                leader.distanceToSqr(man.s)<=reach&&man.s.hasLineOfSight(leader))return true;
        }
        return false;
    }
    private void respond(Section wing,int now){
        int original=wing.ranks.size(),standing=original-wing.shock.losses();
        int cap=FieldCourage.capacity(standing)-wing.moving;
        if(wing.id!=FOE)cap=Math.min(cap,FieldCourage.MAX-sections[OURS].moving-sections[SUPPORT].moving);
        if(cap<=0)return;
        waves++;
        var nearby=new ArrayList<Man>();
        for(var man:wing.ranks){
            if(!canLeave(man,now))continue;
            var s=man.s;
            int pressure=wing.shock.pressure(now,s.getX(),s.getY(),s.getZ(),original,standing,
                s.getHealth()*2<s.getMaxHealth());
            if(pressure==0)continue;
            man.margin=pressure-FieldCourage.resistance(wing.morale,wing.spirit,s.experience,false);
            if(man.margin>0)nearby.add(man);
        }
        if(nearby.isEmpty())return;
        // Ray-test only the most exposed candidates. Each must actually
        // see the nearby losses that affect them, even in separate fights.
        nearby.sort((a,b)->Integer.compare(b.margin,a.margin));
        int reactions=0;
        for(int i=0;i<Math.min(5,nearby.size())&&reactions<cap;i++){
            var man=nearby.get(i);
            var s=man.s;
            int pressure=wing.shock.pressure(now,s.getX(),s.getY(),s.getZ(),original,standing,
                s.getHealth()*2<s.getMaxHealth(),slot->clear(s,wing.down[slot]));
            if(pressure==0)continue;
            int margin=pressure-FieldCourage.resistance(wing.morale,wing.spirit,s.experience,captainNearby(man));
            if(margin<=0)continue;
            var enemy=danger(s);
            if(enemy==null)continue;
            attempts++;
            var goal=escape(man.s,enemy,FieldCourage.distance(margin));
            if(goal==null)continue;
            // Count a prevented break against this wave's original cap:
            // the next soldier in line must not fall back in his place.
            reactions++;
            if(wing.id==OURS&&officers.steady(battle,s,now)){
                man.immune=now+FieldCourage.REST;
                continue;
            }
            battle.disengage(s);tactics.cancel(s);
            man.move=new Move(enemy,s.position(),goal,now+FieldCourage.duration(margin));
            s.repath=0;
            battle.move(s,goal,1.04);
            paths++;wing.reactions++;wing.moving++;moving++;
        }
        if(reactions>0)wing.shock.regroup(now);
    }
    private boolean clear(Soldier s,Vec3 top){
        return ground.level.clip(new ClipContext(s.getEyePosition(),top,ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE,s)).getType()==HitResult.Type.MISS;
    }
    private LivingEntity danger(Soldier s){
        double best=FieldCourage.THREAT*FieldCourage.THREAT;
        LivingEntity foe=null;
        if(!s.friendly()&&s.distanceToSqr(hero)<best){best=s.distanceToSqr(hero);foe=hero;}
        for(var enemy:men)if(enemy.friendly()!=s.friendly()&&enemy.isAlive()&&enemy.level()==ground.level){
            double d=enemy.distanceToSqr(s);
            if(d<best){best=d;foe=enemy;}
        }
        return foe!=null&&best>10&&s.hasLineOfSight(foe)?foe:null;
    }
    /** Only take an escape corridor that already exists in loaded terrain.
     * No block edits, clipping through a bank or fallback teleport. */
    private Vec3 escape(Soldier s,LivingEntity enemy,int length){
        var back=Battle.line(s,enemy).scale(-1);
        if(back.lengthSqr()<.9)return null;
        for(int pass=0;pass<3;pass++){
            double turn=pass==0?0:pass==1?.58:-.58;
            if((s.file&1)==0)turn=-turn;
            var dir=back.yRot((float)turn);
            var at=s.position();
            Vec3 goal=null;
            for(int i=1;i<=length;i++){
                var foot=ground.exact((int)Math.floor(s.getX()+dir.x*i),(int)Math.floor(s.getZ()+dir.z*i),true);
                if(foot==null||Math.abs(foot.y-at.y)>1.1||Math.abs(foot.x-plan.x())>74||
                    Math.abs(foot.z-plan.z())>74)break;
                at=foot;
                if(i>=4)goal=foot;
            }
            if(goal==null||!clear(s,goal.add(0,1.25,0)))continue;
            boolean occupied=false;
            for(var man:roll.values())if(man.move!=null&&man.move.to.distanceToSqr(goal)<2.25){occupied=true;break;}
            if(!occupied)return goal;
        }
        return null;
    }
    boolean active(Soldier s){
        if(moving==0)return false;
        var man=roll.get(s);
        return man!=null&&man.move!=null;
    }
    boolean guide(Soldier s,int now){
        if(moving==0)return false;
        var man=roll.get(s);
        if(man==null||man.move==null)return false;
        var m=man.move;
        double swept=s.position().distanceToSqr(m.from);
        longest=Math.max(longest,swept);
        if(now>=m.until||!m.enemy.isAlive()||m.enemy.level()!=ground.level||
            s.distanceToSqr(m.enemy)<7.84||s.hurtTime>0||s.isNoAi()||battle.standingOrder(s)!=0||
            battle.signalled(s)||committed(s,now)){
            end(man,now);return false;
        }
        boolean hold=s.distanceToSqr(m.to)<2.25;
        if(!hold&&s.getNavigation().isDone()&&now>=s.repath&&swept<1){
            end(man,now);return false;
        }
        if(hold){
            s.getNavigation().stop();
            if(!s.isUsingItem()&&s.getOffhandItem().is(Items.SHIELD)){
                m.shield=true;s.startUsingItem(InteractionHand.OFF_HAND);
            }
        }else if(now>=s.repath){
            battle.move(s,m.to,1.04);paths++;
        }
        if(hold||s.distanceToSqr(m.enemy)<25)s.getLookControl().setLookAt(m.enemy,40,26);
        return true;
    }
    private void end(Man man,int now){
        if(man.move==null)return;
        var s=man.s;
        if(man.move.shield&&s.isUsingItem()&&s.getUseItem().is(Items.SHIELD))s.stopUsingItem();
        if(s.isAlive()){s.getNavigation().stop();s.repath=0;}
        man.move=null;man.immune=now+FieldCourage.REST;
        man.wing.moving--;moving--;finished++;
        if(moving==0)restored=now+26;
    }
    void recall(Soldier s,int now){
        var man=roll.get(s);
        if(man==null)return;
        if(man.move!=null){calls++;end(man,now);}
        man.immune=Math.max(man.immune,now+55);
    }
    int moving(boolean friendly){return friendly?sections[OURS].moving:sections[FOE].moving;}
    int fallen(boolean friendly){return sections[friendly?OURS:FOE].shock.losses();}
    String status(int now){
        if(moving==0)return restored>now?"重整完毕":"";
        var status=new StringBuilder();
        for(var wing:sections)if(wing.moving>0){
            if(!status.isEmpty())status.append("    ");
            status.append(wing.id==OURS?"本队":wing.id==FOE?"敌军":"援军").append("回撤 ").append(wing.moving).append(" 人");
        }
        return status.toString();
    }
}
