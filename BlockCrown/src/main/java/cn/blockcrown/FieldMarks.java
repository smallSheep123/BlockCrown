package cn.blockcrown;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import static net.minecraft.world.level.block.Blocks.*;

/** A temporary camp uses display entities, including the narrow pole and the
 * fabric, so a rejected transfer or a crash can never leave a modified block. */
final class FieldMarks {
    private final ServerLevel level;
    private final List<Entity> props=new ArrayList<>();
    private Display.TextDisplay hint;
    private Vec3 focus;
    private String label;
    FieldMarks(ServerLevel level){this.level=level;}

    private static ListTag size(double x,double y,double z){
        ListTag scale=new ListTag();
        scale.add(FloatTag.valueOf((float)x));scale.add(FloatTag.valueOf((float)y));scale.add(FloatTag.valueOf((float)z));
        return scale;
    }
    private void install(Display e,CompoundTag data,Vec3 p){
        e.load(data);
        e.moveTo(p.x,p.y,p.z,0,0);
        e.setNoGravity(true);e.setInvulnerable(true);
        // Also covered by CampaignServer's stale-field actor cleanup.
        e.addTag(Battle.MOUNT);
        level.addFreshEntity(e);
        props.add(e);
    }
    private Display.BlockDisplay block(Vec3 p,BlockState state,double x,double y,double z){
        Display.BlockDisplay d=new Display.BlockDisplay(EntityType.BLOCK_DISPLAY,level);
        CompoundTag n=d.saveWithoutId(new CompoundTag());
        n.put("block_state",NbtUtils.writeBlockState(state));
        if(state.is(CAMPFIRE)){
            CompoundTag light=new CompoundTag();
            light.putInt("block",15);light.putInt("sky",15);n.put("brightness",light);
        }
        CompoundTag transform=n.getCompound("transformation");
        transform.put("scale",size(x,y,z));
        n.put("transformation",transform);
        install(d,n,p.add(-x/2,0,-z/2));
        return d;
    }
    void block(Vec3 p,Block b,double x,double y,double z){block(p,b.defaultBlockState(),x,y,z);}
    Display.BlockDisplay strip(Vec3 p,Block b,double x,double y,double z){
        return block(p,b.defaultBlockState(),x,y,z);
    }
    /** Horizontal rail with arbitrary heading. Quaternions are applied about
     * the first endpoint, keeping gates aligned with diagonal roads. */
    void beam(Vec3 from,Vec3 to,Block type,double width,double height){
        Vec3 v=to.subtract(from).multiply(1,0,1);
        double length=v.length();
        if(length<.01)return;
        var state=type.defaultBlockState();
        if(type instanceof RotatedPillarBlock)
            state=state.setValue(RotatedPillarBlock.AXIS,Direction.Axis.Z);
        Display.BlockDisplay e=new Display.BlockDisplay(EntityType.BLOCK_DISPLAY,level);
        CompoundTag n=e.saveWithoutId(new CompoundTag());
        n.put("block_state",NbtUtils.writeBlockState(state));
        CompoundTag t=n.getCompound("transformation");
        t.put("scale",size(width,height,length));
        double a=.5*Math.atan2(v.x,v.z);
        var rotation=size(0,Math.sin(a),0);
        rotation.add(FloatTag.valueOf((float)Math.cos(a)));
        t.put("left_rotation",rotation);n.put("transformation",t);
        install(e,n,from.add(-v.z*.5*width/length,0,v.x*.5*width/length));
    }
    /** A laid item, centred on the table. It is a prop and cannot be looted. */
    void dish(Vec3 p,net.minecraft.world.item.Item item,double scale){
        ornament(p,item,scale,-Math.PI/2,0);
    }
    void sheaf(Vec3 p,int side){
        ornament(p,net.minecraft.world.item.Items.WHEAT,.72,0,.785+side*.42);
    }
    private void ornament(Vec3 p,net.minecraft.world.item.Item item,double scale,double pitch,double tilt){
        var d=new Display.ItemDisplay(EntityType.ITEM_DISPLAY,level);
        CompoundTag n=d.saveWithoutId(new CompoundTag());
        n.put("item",new net.minecraft.world.item.ItemStack(item).save(new CompoundTag()));
        n.putString("item_display","fixed");
        CompoundTag t=n.getCompound("transformation");t.put("scale",size(scale,scale,scale));
        var q=size(Math.sin(pitch/2),0,Math.sin(tilt/2));
        q.add(FloatTag.valueOf((float)Math.cos((pitch+tilt)/2)));
        t.put("left_rotation",q);n.put("transformation",t);
        install(d,n,p);
    }
    void flag(Vec3 p,Block color){flag(p,color,false);}
    void flag(Vec3 p,Block color,boolean turn){
        block(p,STRIPPED_SPRUCE_LOG,.16,3.15,.16);
        block(p.add(0,2.88,0),DARK_OAK_PLANKS,turn?.12:1.24,.12,turn?1.24:.12);
        block(p.add(0,1.64,0),color,turn?.09:.83,1.24,turn?.83:.09);
        block(p.add(0,1.74,0),YELLOW_WOOL,turn?.11:.83,.10,turn?.83:.11);
        block(p.add(0,2.67,0),WHITE_WOOL,turn?.11:.83,.11,turn?.83:.11);
        block(p.add(0,3.12,0),LANTERN,.8,.8,.8);
    }
    /** A field signal needs to be readable above raised shields. The cloth
     * faces the issuer, so an east/west command never shows only its edge. */
    void standard(Vec3 p,Vec3 issuer){
        Vec3 side=issuer.subtract(p).multiply(1,0,1).normalize();
        side=side.lengthSqr()<.1?new Vec3(1,0,0):new Vec3(side.z,0,-side.x);
        block(p,STRIPPED_SPRUCE_LOG,.15,4.4,.15);
        beam(p.add(0,4.08,0).subtract(side.scale(.81)),p.add(0,4.08,0).add(side.scale(.81)),DARK_OAK_PLANKS,.13,.13);
        Vec3 a=p.subtract(side.scale(.64)),b=p.add(side.scale(.64));
        beam(a.add(0,2.8,0),b.add(0,2.8,0),CYAN_WOOL,.24,1.3);
        for(double y:new double[]{2.86,3.90})beam(a.add(0,y,0),b.add(0,y,0),WHITE_WOOL,.26,.11);
    }
    void timber(Vec3 p){
        var stack=SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
        block(p.add(0,0,-.2),stack,1.8,.54,.54);
        block(p.add(0,.54,-.2),stack,1.54,.45,.45);
        block(p.add(.15,0,.45),BARREL,.73,.88,.73);
        block(p.add(.15,.88,.45),LANTERN,.72,.72,.72);
    }
    void winch(Vec3 p){winch(p,false);}
    /** The gate uses the same six pieces as the field hoist. Its crossbar
     * travels between the posts, with the chain anchored in the ceiling. */
    Display.BlockDisplay winch(Vec3 p,boolean sliding){
        block(p,STONE_BRICKS,1,.57,1);
        block(p.add(0,.57,0),GRINDSTONE,1.12,1.18,1.12);
        block(p.add(0,1.49,0),CHAIN,.9,sliding?1.51:1.20,.9);
        for(int d:new int[]{-1,1})block(p.add(.94*d,0,0),STRIPPED_OAK_LOG,.24,sliding?3:2.66,.24);
        if(!sliding)return strip(p.add(0,2.66,0),SPRUCE_PLANKS,2.16,.23,.36);
        var rail=STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
        return block(p.add(0,1.68,0),rail,2.16,.24,.36);
    }
    void archery(Vec3 p){
        block(p,STRIPPED_DARK_OAK_LOG,.24,1,.24);
        block(p.add(0,1,0),TARGET,1.32,1.32,1.32);
    }
    /** One name above the current destination, not a wall of floating text. */
    void guide(Vec3 p,String name,int tick){
        guide(p,name,tick,1);
    }
    /** Scale once at placement. Tracking a moving goal only updates its
     * position; the label never grows or shrinks as the player moves. */
    void guide(Vec3 p,String name,int tick,double scale){
        if(p==null){hide();return;}
        if(hint==null||!name.equals(label)){
            hide();
            hint=new Display.TextDisplay(EntityType.TEXT_DISPLAY,level);
            CompoundTag n=hint.saveWithoutId(new CompoundTag());
            n.putString("text",Component.Serializer.toJson(Component.literal("§6◆ §f"+name)));
            n.putString("billboard","center");n.putBoolean("shadow",true);
            n.putInt("background",0x9c24170b);
            if(scale>1){
                CompoundTag transform=n.getCompound("transformation");
                transform.put("scale",size(scale,scale,scale));
                n.put("transformation",transform);
                n.putFloat("view_range",1.35f);
            }
            install(hint,n,p);
            label=name;focus=p;
        }else if(focus.distanceToSqr(p)>.14){
            hint.setPos(p.x,p.y,p.z);focus=p;
        }
        if(tick%18==0)level.sendParticles(ParticleTypes.END_ROD,p.x,p.y-.27,p.z,1,.13,.06,.13,.002);
    }
    private void hide(){
        if(hint!=null){hint.discard();props.remove(hint);hint=null;}
    }
    void clear(){
        for(Entity actor:props)actor.discard();
        props.clear();hint=null;
    }
}
