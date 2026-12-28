package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Household;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static net.minecraft.world.level.block.Blocks.*;

/**
 * A morning in the existing market square. A canopy, a writing desk, and
 * two trestle tables use the temporary field props. Each post meets its own
 * ground, no plaza is cleared, and not a single inventory or block is edited.
 */
final class WeddingTable {
    private final Campaign c;
    private final ServerPlayer player;
    private final FieldGround ground;
    private final FieldMarks props;
    private final List<Soldier> locals;
    private final Soldier[] visitors=new Soldier[16];
    private final Vec3[] friends=new Vec3[8];
    private final List<Vec3> places=new ArrayList<>();
    private int site=-1,mask,day,partner=-1,rows;
    private Vec3 centre;
    WeddingTable(FieldGround floor,Campaign campaign,ServerPlayer p,List<Soldier> local){
        c=campaign;player=p;ground=floor;locals=local;props=new FieldMarks(floor.level);
    }
    private boolean free(Vec3 pos){
        if(pos==null||!ground.clearance(pos)||player.distanceToSqr(pos)<2)return false;
        for(Vec3 p:places)if(pos.distanceToSqr(p)<1.34)return false;
        return ground.level.getEntitiesOfClass(LivingEntity.class,
            new AABB(pos.x-.68,pos.y,pos.z-.68,pos.x+.68,pos.y+2.2,pos.z+.68),LivingEntity::isAlive).isEmpty();
    }
    private Vec3 ground(int x,int z){return ground.exact(x,z,true);}
    private Vec3 floor(int x,int z){return ground((int)Math.floor(centre.x)+x,(int)Math.floor(centre.z)+z);}
    private boolean siteFor(int x,int z){
        Vec3 middle=ground(x,z);
        if(!free(middle))return false;
        for(int dx=-2;dx<=2;dx++){
            Vec3 p=ground(x+dx,z);
            if(p==null||Math.abs(middle.y-p.y)>1||!ground.clearance(p))return false;
            var head=BlockPos.containing(p.add(0,4,0));
            if(!ground.level.getBlockState(head).getCollisionShape(ground.level,head).isEmpty())return false;
        }
        for(int dz=1;dz<=3;dz++){
            Vec3 approach=ground(x,z+dz);
            if(approach==null||Math.abs(approach.y-middle.y)>1)return false;
        }
        centre=middle;places.add(middle);
        return true;
    }
    private boolean locate(Realm.Place town){
        // Prefer the open north arm of the cross, leaving merchants and the
        // courier at their usual corners. Reject stairs with broken sight lines.
        Vec3 spare=null;int best=-1;
        for(int z:new int[]{-19,-20,-18,-21,-17,-16,-22,-15,-24,16,18,-12,-8,-6,8})
            for(int x:new int[]{0,1,-1,3,-3,6,-6}){
                if(!siteFor(town.bx()+x,town.bz()+z))continue;
                int score=(canSeat(-1)?4:0)+(canSeat(1)?4:0);
                for(int n=1;n<=4;n++){
                    var p=floor(0,n);
                    if(p!=null&&Math.abs(p.y-centre.y)<.25&&ground.clearance(p))score++;
                }
                if(score>best){best=score;spare=centre;}
                // Prefer two long tables and a level carpet. No grading the road.
                if(best>=12||best>=8&&Math.abs(z+19)>1)return chooseSite(spare);
                places.clear();centre=null;
            }
        return chooseSite(spare);
    }
    private boolean chooseSite(Vec3 spot){
        centre=spot;places.clear();
        if(spot!=null)places.add(spot);
        return spot!=null;
    }
    private boolean canSeat(int side){
        var start=floor(side*3,1);
        if(start==null||Math.abs(start.y-centre.y)>1.1)return false;
        for(int i=1;i<=(c.household.feast()==60?3:4);i++){
            var p=floor(side*3,i);
            if(p==null||Math.abs(p.y-start.y)>.65||!free(p))return false;
        }
        return true;
    }
    private Block colour(int i){
        return i>=0&&i<Charter.FIELD.length?Charter.FIELD[i]:RED_WOOL;
    }
    private void canopy(){
        var h=c.household;
        Block ours=colour(c.gear.color),theirs=colour(h.side(c,partner));
        Vec3 left=floor(-2,0),right=floor(2,0);
        double top=Math.max(centre.y,Math.max(left.y,right.y))+3.24;
        for(int side:new int[]{-1,1}){
            Vec3 foot=side<0?left:right;
            Block cloth=side<0?ours:theirs;
            props.block(foot,STRIPPED_DARK_OAK_LOG,.24,top-foot.y+.12,.24);
            props.block(foot,SPRUCE_PLANKS,.48,.41,.48);
            var tip=new Vec3(foot.x,top,foot.z);
            props.block(tip.add(0,-1.07,.04),cloth,.70,1.1,.27);
            props.block(tip.add(0,-1.05,.04),YELLOW_WOOL,.72,.09,.30);
            props.block(tip.add(side*.5,.03,.04),SPRUCE_PLANKS,.75,.14,.22);
            props.block(tip.add(side*.62,-.69,.06),LANTERN,.68,.72,.68);
            props.block(tip.add(0,-.18,.15),OAK_LEAVES,.70,.40,.7);
            props.block(tip.add(-side*.65,-.33,.22),AZALEA_LEAVES,.8,.43,.64);
            props.block(tip.add(-side*1.18,-.4,.26),FLOWERING_AZALEA_LEAVES,.55,.48,.65);
        }
        var span=new Vec3(centre.x,top,centre.z);
        props.block(span,STRIPPED_SPRUCE_LOG,4.76,.2,.26);
        props.block(span.add(0,-.26,.12),OAK_LEAVES,1.35,.52,.64);
        props.sheaf(span.add(-.065,-.41,.54),1);
        props.sheaf(span.add(.065,-.41,.60),-1);
        props.block(span.add(0,-.49,.57),h.redThread(c)?RED_WOOL:YELLOW_WOOL,.26,.073,.19);
        for(int i=0;i<5;i++){
            var p=floor(0,i);
            if(p==null||Math.abs(p.y-centre.y)>1)break;
            props.block(p.add(0,.014,0),RED_WOOL,1.44,.022,1.01);
            for(int sign:new int[]{-1,1})props.block(p.add(sign*.62,.036,0),YELLOW_WOOL,.04,.009,1.01);
        }
    }
    private boolean bench(int side,int length){
        int dx=side*3;
        Vec3 foot1=floor(dx,1),foot2=floor(dx,length);
        if(foot1==null||foot2==null||Math.abs(foot1.y-foot2.y)>.65)return false;
        double y=foot1.y;
        for(int n=1;n<=length;n++){
            Vec3 p=floor(dx,n);
            if(p==null||Math.abs(p.y-y)>.65||!free(p))return false;
        }
        Vec3 mid=new Vec3(foot1.x,y+.73,(foot1.z+foot2.z)*.5);
        for(var p:List.of(foot1,foot2))props.block(p,STRIPPED_SPRUCE_LOG,.58,mid.y-p.y,.26);
        props.block(mid,SPRUCE_PLANKS,1.02,.13,length-.02);
        props.block(mid.add(0,.13,0),WHITE_WOOL,1.06,.045,length);
        props.block(mid.add(0,.18,0),colour(c.household.side(c,partner)),.37,.016,length+.01);
        for(int n=1;n<=length;n++){
            Vec3 p=floor(dx,n);places.add(p);
            Vec3 top=new Vec3(p.x,mid.y+.205,p.z);
            if(n==1)props.block(top,LANTERN,.7,.7,.7);
            else{
                props.block(top,OAK_PLANKS,.55,.045,.55);
                props.dish(top.add(0,.09,0),n%3==0?Items.COOKED_CHICKEN:n%3==1?Items.PUMPKIN_PIE:Items.BREAD,.46);
            }
            props.block(top.add(side*.36,0,.17),FLOWER_POT,.54,.65,.54);
        }
        rows++;return true;
    }
    private void desk(){
        for(int side:new int[]{1,-1}){
            var p=floor(side,1);
            if(!free(p)||Math.abs(p.y-centre.y)>.8)continue;
            places.add(p);
            props.block(p,SPRUCE_PLANKS,.72,.75,.53);
            props.block(p.add(0,.75,0),DARK_OAK_PLANKS,1.05,.13,.82);
            props.block(p.add(0,.88,0),BIRCH_PLANKS,.56,.025,.55);
            props.dish(p.add(.03,.93,0),Items.WRITABLE_BOOK,.65);
            props.block(p.add(-.4,.88,-.22),WHITE_CANDLE,.92,.92,.92);
            break;
        }
    }
    private Vec3 findSeat(int id){
        int sign=(id&1)==0?-1:1;
        for(int z:new int[]{2,4,1,5,3,6,0,-1,-2})
            for(int dx:new int[]{4*sign,-4*sign,5*sign,-5*sign,6*sign,-6*sign}){
                Vec3 p=floor(dx,z);
                if(p!=null&&Math.abs(p.y-centre.y)<=1.1&&free(p)){places.add(p);return p;}
            }
        return null;
    }
    private void guest(int hero){
        if(visitors[hero]!=null&&visitors[hero].isAlive())return;
        Vec3 p=findSeat(hero);if(p==null)return;
        var party=Dominion.lord(c,hero);
        var s=BlockCrown.SOLDIER.get().create(ground.level);
        if(s==null||party==null)return;
        s.moveTo(p.x,p.y,p.z,0,0);
        s.setNoAi(true);s.setNoGravity(true);s.setInvulnerable(true);s.friendly(true);
        s.uniform(1,party.faction,true);s.identity(8+hero);s.occupation(5);
        s.setCustomName(Component.literal("§6"+Dominion.LORDS[hero]));
        s.setCustomNameVisible(false);
        StreetLife.face(s,centre.x,centre.z+1.5);
        if(!ground.level.addFreshEntity(s))return;
        locals.add(s);visitors[hero]=s;s.motion(Motion.GREET);
    }
    private void dismiss(int i){
        Soldier s=visitors[i];
        if(s==null)return;
        locals.remove(s);places.remove(s.position());s.discard();visitors[i]=null;
    }
    void clear(){
        Armoury.ceremony(player,0);
        for(int i=0;i<visitors.length;i++)dismiss(i);
        java.util.Arrays.fill(friends,null);places.clear();props.clear();
        centre=null;site=partner=-1;mask=rows=day=0;
    }
    void refresh(int at,boolean blocked){
        Household h=c.household;
        if(blocked||!h.ceremony(c,at)||h.feast()==0||c.here!=at||!h.present(c,h.partner())){
            if(centre!=null)clear();return;
        }
        var town=Realm.PLACES[at];
        if(player.distanceToSqr(town.bx(),player.getY(),town.bz())>64*64){
            if(centre!=null)clear();return;
        }
        int today=c.day();
        if(centre==null||site!=at||day!=today||partner!=h.partner()){
            clear();
            if(!locate(town))return;
            site=at;day=today;partner=h.partner();
            canopy();desk();
            int length=h.feast()==60?3:4;
            if(!bench(-1,length)||h.feast()>=240)bench(1,length);
            for(int n=0;n<friends.length;n++)if(h.weddingGuest(c,n))friends[n]=findSeat(n);
        }
        Armoury.ceremony(player,h.redThread(c)?2:1);
        mask=h.seating(c);
        for(int hero=0;hero<16;hero++){
            if((mask&(1<<hero))==0)dismiss(hero);
            else guest(hero);
        }
    }
    Vec3 spot(int i){return centre==null?null:partner==i?centre:friends[i];}
    boolean guest(Soldier s){return s.face()>=8&&s.face()<24&&visitors[s.face()-8]==s;}
    boolean active(){return centre!=null;}
    boolean reserve(double x,double z){
        return centre!=null&&Math.abs(x-centre.x)<5.7&&z>=centre.z-2&&z<=centre.z+6;
    }
    boolean aisle(double x,double z){
        return centre!=null&&Math.abs(x-centre.x)<2.25&&z>=centre.z-1.3&&z<=centre.z+5.5;
    }
    boolean giveWay(Soldier s){
        if(centre==null||s.distanceToSqr(centre)>135||Math.abs(s.getY()-centre.y)>2||
           aisle(s.getX(),s.getZ()))return false;
        var path=s.getNavigation().getPath();
        if(path==null)return false;
        for(int k=path.getNextNodeIndex();k<Math.min(path.getNextNodeIndex()+3,path.getNodeCount());k++){
            var node=path.getNode(k);
            if(!aisle(node.x+.5,node.z+.5))continue;
            StreetLife.face(s,centre.x,centre.z);
            return true;
        }
        return false;
    }
    Vec3 guard(int file){
        if(centre==null||player.distanceToSqr(centre)>18*18)return null;
        int side=(file&1)==0?-1:1;
        Vec3 pos=floor(side*(2+(file/2)*2),8+(file%2));
        return pos==null?floor(side*3,7+file/2):pos;
    }
    void face(){
        if(centre==null||player.distanceToSqr(centre)>27*27)return;
        Vec3 d=centre.subtract(player.position());
        float yaw=(float)-Math.toDegrees(Math.atan2(d.x,d.z));
        player.connection.teleport(player.getX(),player.getY(),player.getZ(),yaw,1);
    }
    void tick(int age){
        if(centre==null||age%11!=0)return;
        for(int i=0;i<visitors.length;i++){
            var s=visitors[i];
            if(s==null||!s.isAlive()||s.distanceToSqr(player)>14*14)continue;
            if((age/11+i*3)%17==0)s.motion((i&1)==0?Motion.GREET:Motion.PONDER);
            if(s.distanceToSqr(player)>5*5)StreetLife.face(s,centre.x,centre.z+1.5);
        }
    }
}
