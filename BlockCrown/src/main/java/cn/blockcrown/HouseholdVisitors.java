package cn.blockcrown;

import cn.blockcrown.sim.KinPortrait;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Household;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Temporary projections of the household. A family member is neither a soldier
 * on the roll nor an extra Roadfolk seat. Journey owns their lifetime and the
 * same two collections it already uses for local and moving actors.
 */
final class HouseholdVisitors {
    private final Soldier[] actors=new Soldier[Soldier.HOUSE_COUNT];
    private Soldier elder;
    private int address=-1;
    private final FieldGround ground;
    private final Campaign c;
    private final ServerPlayer player;
    private final boolean survey;
    private final List<Soldier> locals,retinue;
    final WeddingTable feast;
    final Doorstep residence;
    private int residentId=-1;

    HouseholdVisitors(FieldGround ground,Campaign c,ServerPlayer player,boolean survey,
                      List<Soldier> locals,List<Soldier> retinue){
        this.ground=ground;this.c=c;this.player=player;this.survey=survey;
        this.locals=locals;this.retinue=retinue;
        feast=new WeddingTable(ground,c,player,locals);
        residence=new Doorstep(ground,c,player);
    }

    private boolean clear(Vec3 point){
        if(point==null||point.distanceToSqr(player.position())<3.25||!footroom(point))return false;
        for(var s:locals)if(s.isAlive()&&s.distanceToSqr(point)<1.35)return false;
        for(var s:retinue)if(s.isAlive()&&s.distanceToSqr(point)<1.8)return false;
        var free=new AABB(point.x-.77,point.y,point.z-.77,point.x+.77,point.y+2.1,point.z+.77);
        return ground.level.getEntitiesOfClass(LivingEntity.class,free,LivingEntity::isAlive).isEmpty();
    }
    // These visitors always walk. The horse clearance test excludes flat
    // steps and the edge of a stall even when both feet fit comfortably.
    private boolean footroom(Vec3 at){
        var space=new AABB(at.x-.32,at.y,at.z-.32,at.x+.32,at.y+1.90,at.z+.32);
        return !ground.level.getBlockCollisions(null,space).iterator().hasNext();
    }
    private Vec3 post(int id,int site,boolean travelling){
        // North lip of the market. Neither row competes with the merchants,
        // the courier, the rear of the retinue, or the other named visitors.
        int x=travelling?player.getBlockX():Realm.PLACES[site].bx();
        int z=travelling?player.getBlockZ():Realm.PLACES[site].bz();
        if(!travelling&&player.distanceToSqr(x,player.getY(),z)>78*78)return null;
        int side=id==0||id==1||id==4||id==5?-1:1;
        for(int i=0;i<8;i++){
            int dx=side*(i%2==0?1:-1)*(i<2?3:i<4?6:i<6?2:4);
            int dz=travelling?(i<2?1:i<4?2:i<6?-3:-1):(i<4?-5:-7);
            Vec3 at=ground.exact(x+dx,z+dz,true);
            if(clear(at))return at;
        }
        // Some old villages have wider stalls. Use the edge of the street,
        // never a roof, unloaded chunk, or forced edit to the player's world.
        for(int k=0;k<2;k++){
            Vec3 at=ground.nearest(x+(k==0?side:-side)*2,z-(travelling?4:9),3,true);
            if(clear(at))return at;
        }
        // An escort, spare horse and the first relative can occupy every
        // standard post. Search a bounded ring of loaded street columns only.
        if(travelling)for(int radius=2;radius<=5;radius++)for(int k=-radius;k<radius;k++){
            for(int face=0;face<4;face++){
                int dx=switch(face){case 0->radius;case 1->-k;case 2->-radius;default->k;};
                int dz=switch(face){case 0->k;case 1->radius;case 2->-k;default->-radius;};
                Vec3 at=ground.exact(x+side*dx,z+dz,true);
                if(at!=null&&Math.abs(at.y-player.getY())<=2&&clear(at))return at;
            }
        }
        return null;
    }
    private static void dress(Soldier actor,int id,int flag,int style){
        actor.household(id,flag,style);
        // A job helps identify someone in the market. At a wedding or at
        // home a passer-by should not see a relationship status over a head.
        String duty=actor.houseDress()==0?"§7（"+Household.trade(id)+"）":"";
        actor.setCustomName(Component.literal("§e"+Household.name(id)+duty));
    }
    void refresh(int site){refresh(site,false);}
    void refresh(int site,boolean alarm){
        feast.refresh(site,survey||alarm);
        var h=c.household;
        residence.refresh(site,survey||alarm||feast.active());
        resident(site,survey||alarm||feast.active());
        for(int i=0;i<actors.length;i++){
            boolean road=h.travelling(i);
            boolean show=(road?!survey:site>=0&&h.place(c,i)==site)&&h.visible(c,i);
            boolean inside=!road&&residence.here(i);
            Soldier actor=actors[i];
            if(actor!=null&&(!actor.isAlive()||!show||road!=retinue.contains(actor)||inside!=(residentId==i))){
                if(residentId==i)residentId=-1;
                actors[i]=null;
                retinue.remove(actor);locals.remove(actor);
                actor.discard();actor=null;
            }
            if(!show)continue;
            int flag=h.side(c,i),style=Soldier.houseStyle(c,i);
            var seat=feast.spot(i);
            if(actor!=null){
                if(seat!=null&&actor.distanceToSqr(seat)>.25&&clear(seat)){
                    actor.moveTo(seat.x,seat.y,seat.z,0,0);StreetLife.face(actor,player.getX(),player.getZ());
                }
                if(actor.side()!=flag||actor.houseStyle()!=style)dress(actor,i,flag,style);
                continue;
            }
            Vec3 at=seat!=null&&clear(seat)?seat:inside?residence.room(locals):post(i,site,road);
            if(at==null)continue;
            Soldier s=BlockCrown.SOLDIER.get().create(ground.level);
            if(s==null)continue;
            s.moveTo(at.x,at.y,at.z,0,0);
            StreetLife.face(s,player.getX(),player.getZ());
            s.setInvulnerable(true);s.setNoAi(!road);s.setNoGravity(!road);
            dress(s,i,flag,style);
            s.setCustomNameVisible(true);
            if(!ground.level.addFreshEntity(s))continue;
            actors[i]=s;
            if(inside)residentId=i;
            (road?retinue:locals).add(s);
        }
        young(site,survey||alarm||feast.active());
    }
    private final Soldier[] residents=new Soldier[2];
    private final KinPortrait[] likeness=new KinPortrait[2];
    private final KinPortrait.Location[] location=new KinPortrait.Location[2];
    private void young(int site,boolean hidden){
        for(int n=0;n<residents.length;n++){
            var where=hidden?KinPortrait.Location.ABSENT:KinPortrait.where(c,n,site);
            if(where==KinPortrait.Location.HOUSE&&(residence==null||!residence.ready())){
                // A legacy town may have a different floor plan. Meet in
                // the square instead of spawning inside a solid wall.
                where=KinPortrait.Location.MARKET;
            }
            boolean road=where==KinPortrait.Location.FOLLOWING;
            var look=where==KinPortrait.Location.ABSENT?null:KinPortrait.of(c,n);
            var actor=residents[n];
            if(actor!=null&&(!actor.isAlive()||location[n]!=where||!likeness[n].equals(look))){
                locals.remove(actor);retinue.remove(actor);
                actor.discard();actor=null;residents[n]=null;likeness[n]=null;location[n]=null;
            }
            if(look==null||actor!=null)continue;
            var spot=where==KinPortrait.Location.HOUSE?residence.room(locals):post(n==0?0:2,site,road);
            if(spot==null)continue;
            actor=BlockCrown.SOLDIER.get().create(ground.level);
            if(actor==null)continue;
            actor.relative(look);
            actor.setInvulnerable(true);actor.setNoAi(!road);actor.setNoGravity(!road);
            actor.moveTo(spot.x,spot.y,spot.z,0,0);
            StreetLife.face(actor,player.getX(),player.getZ());
            if(!ground.level.addFreshEntity(actor))continue;
            residents[n]=actor;location[n]=where;likeness[n]=look;
            (road?retinue:locals).add(actor);
        }
    }
    boolean canMeet(Soldier actor,int site){
        int n=actor.youngId();
        if(survey||n<0||n>=residents.length||residents[n]!=actor||!actor.isAlive()||!likeness[n].equals(KinPortrait.of(c,n)))return false;
        var expected=KinPortrait.where(c,n,site);
        if(expected==KinPortrait.Location.HOUSE&&!residence.ready())expected=KinPortrait.Location.MARKET;
        return location[n]==expected&&(expected==KinPortrait.Location.FOLLOWING?retinue:locals).contains(actor);
    }
    int childPage(Soldier actor){return likeness[actor.youngId()].page();}
    void welcome(Soldier actor){
        int n=actor.youngId();var who=likeness[n];
        StreetLife.face(actor,player.getX(),player.getZ());
        actor.getLookControl().setLookAt(player,42,24);
        actor.motion(Motion.WAVE);
        String line=who.greeting(c,location[n]);
        if(!line.isBlank())Net.reply(player,actor,who.name(),line);
    }

    private void resident(int site,boolean blocked){
        int hero=blocked||site!=c.here?-1:c.household.resident(c,site);
        if(elder!=null&&(hero<0||elder.face()!=8+hero||address!=site||!elder.isAlive())){
            locals.remove(elder);elder.discard();elder=null;address=-1;
        }
        if(hero<0||elder!=null)return;
        // No equipment, horse or party banner accompanies a retired parent.
        Vec3 p=post(c.household.partner(),site,false);
        if(p==null)return;
        Soldier s=BlockCrown.SOLDIER.get().create(ground.level);
        if(s==null)return;
        s.moveTo(p.x,p.y,p.z,0,0);
        s.setNoAi(true);s.setNoGravity(true);s.setInvulnerable(true);s.friendly(true);
        s.uniform(0,c.household.side(c,c.household.partner()),false);
        s.occupation(5);s.identity(8+hero);
        s.setCustomName(Component.literal("§6"+Dominion.LORDS[hero]));
        s.setCustomNameVisible(true);
        StreetLife.face(s,player.getX(),player.getZ());
        if(!ground.level.addFreshEntity(s))return;
        locals.add(s);elder=s;address=site;s.motion(Motion.GREET);
    }
    boolean elder(Soldier s){return elder==s;}
    boolean visiting(Soldier s,int site){
        return !survey&&s==elder&&s!=null&&s.isAlive()&&address==site&&site==c.here&&
            c.household.resident(c,site)==s.face()-8&&locals.contains(s);
    }
    void salute(Soldier s){
        StreetLife.face(s,player.getX(),player.getZ());
        String line=c.household.recentVisit(c);
        s.motion(line.isEmpty()?Motion.GREET:Soldier.speechMotion(line));
        if(!line.isEmpty())Net.reply(player,s,Dominion.LORDS[s.face()-8],line);
    }

    /** Recheck the live campaign even between the one-second refreshes. */
    boolean available(Soldier s,int site){
        int id=s.houseId();
        if(id<0||survey||actors[id]!=s||!s.isAlive()||!c.household.present(c,id))return false;
        return c.household.travelling(id)?retinue.contains(s):
            site>=0&&site==c.here&&c.household.place(c,id)==site&&locals.contains(s);
    }
    void greet(Soldier s){
        int id=s.houseId();
        StreetLife.face(s,player.getX(),player.getZ());
        s.getLookControl().setLookAt(player,42,24);
        String line=c.household.greeting(c,id);
        if(line==null||line.isBlank()){s.motion(Motion.WAVE);return;}
        s.motion(Soldier.speechMotion(id,line));
        Net.reply(player,s,Household.name(id),line);
    }
}
