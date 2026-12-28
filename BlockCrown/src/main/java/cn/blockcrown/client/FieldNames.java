package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.Soldier;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Comparator;

/** Rank local nameplates once per client tick. Reproject the short list once per
 * frame so turning the camera or pointing at a new person updates immediately. */
final class FieldNames {
    static final ResourceLocation MARCHES=BlockCrown.id("marches");
    private static final int RANGE=16;
    private static final ArrayList<Tag> nearby=new ArrayList<>();
    private static final Tag[] shown=new Tag[4];
    private static Tag aimed;
    private static final Comparator<Tag> priority=Comparator
        .comparingInt((Tag t)->t.speaking?0:1)
        .thenComparingDouble(t->t.distance)
        .thenComparingInt(t->t.actor.getId());
    private static int count;
    private static boolean scanned,projected;

    private static final class Tag {
        final Soldier actor;
        final double distance;
        final boolean speaking;
        int width;
        float scale;
        Boolean unobstructed;
        double x,y,halfW,halfH;

        Tag(Soldier s,Vec3 eye){
            actor=s;
            distance=s.distanceToSqr(eye);
            // StreetLife marks both a greeting and a reply with a white speech run.
            var title=s.getCustomName();
            speaking=title!=null&&title.getString().contains("  §f");
        }
        boolean overlaps(Tag b){
            return Math.abs(x-b.x)<halfW+b.halfW&&Math.abs(y-b.y)<halfH+b.halfH;
        }
    }

    static void beginFrame(){projected=false;}
    static void clear(){
        scanned=projected=false;
        aimed=null;
        nearby.clear();
        while(count>0)shown[--count]=null;
    }
    static float scale(SoldierRenderer renderer,Soldier unit){
        if(!projected){
            place(Minecraft.getInstance(),renderer);
            projected=true;
        }
        for(int i=0;i<count;i++)if(shown[i].actor==unit)return shown[i].scale;
        return 0;
    }
    private static boolean available(Soldier s){
        return s.isAlive()&&s.hasCustomName()&&!s.isLeashed()&&s.getId()!=-16017;
    }
    private static void place(Minecraft mc,SoldierRenderer renderer){
        var dispatcher=mc.getEntityRenderDispatcher();
        Camera camera=dispatcher.camera;
        Vec3 eye=camera.getPosition();
        if(!scanned){
            var box=new AABB(eye,eye).inflate(RANGE);
            // Rank only persistent labels. A formation can have dozens of troops
            // whose unit names appear solely while the player points at them.
            for(var actor:mc.level.getEntitiesOfClass(Soldier.class,box,s->s.isCustomNameVisible()&&available(s)))
                nearby.add(new Tag(actor,eye));
            nearby.sort(priority);
            scanned=true;
        }
        while(count>0)shown[--count]=null;
        var focus=dispatcher.crosshairPickEntity;
        if(focus instanceof Soldier soldier&&available(soldier)){
            if(aimed==null||aimed.actor!=soldier)aimed=new Tag(soldier,eye);
            consider(mc,renderer,camera,aimed,true);
        }
        boolean closeUp=count>0&&shown[0].distance<25;
        for(Tag t:nearby){
            if(count==shown.length)break;
            if(t.actor==focus||!t.speaking&&closeUp&&t.distance>25)continue;
            consider(mc,renderer,camera,t,false);
        }
    }

    private static void consider(Minecraft mc,SoldierRenderer renderer,Camera camera,Tag t,boolean focus){
        Soldier s=t.actor;
        int range=focus||t.speaking?RANGE:s.captain()?12:s.occupation()==6?10:8;
        if(t.distance>range*range||FieldReply.speaking(s)||!renderer.eligible(s))return;
        var eye=camera.getPosition();
        float part=mc.getFrameTime();
        float dx=(float)(Mth.lerp(part,s.xOld,s.getX())-eye.x);
        float dy=(float)(Mth.lerp(part,s.yOld,s.getY())-eye.y)+s.getNameTagOffsetY();
        float dz=(float)(Mth.lerp(part,s.zOld,s.getZ())-eye.z);
        double depth=camera.getLookVector().dot(dx,dy,dz);
        if(depth<.1)return;
        // Keep distant placards at vanilla size. Close conversations and zoom
        // should never turn a short label into a full-width billboard.
        if(t.width==0)t.width=mc.font.width(s.getDisplayName());
        var projection=RenderSystem.getProjectionMatrix();
        double pixels=.5*mc.getWindow().getGuiScaledHeight()*Math.abs(projection.m11());
        double limit=Math.min(1.0,(mc.getWindow().getGuiScaledWidth()*.77)/(t.width+6));
        t.scale=(float)Math.min(.025,limit*depth/Math.max(1,pixels));
        double pixel=t.scale/depth;
        t.x=camera.getLeftVector().dot(dx,dy,dz)/depth;
        t.y=camera.getUpVector().dot(dx,dy,dz)/depth-mc.font.lineHeight*.5*pixel;
        t.halfW=(t.width*.5+3)*pixel;
        t.halfH=(mc.font.lineHeight*.5+2)*pixel;
        if((Math.abs(t.x)-t.halfW)*Math.abs(projection.m00())>1||
           (Math.abs(t.y)-t.halfH)*Math.abs(projection.m11())>1)return;
        for(int i=0;i<count;i++)if(t.overlaps(shown[i]))return;
        // Don't let a hidden speaker reserve space. Test only viable candidates,
        // at most once per actor per tick, from the actual third/first-person camera.
        if(t.unobstructed==null)t.unobstructed=mc.level.clip(new ClipContext(eye,s.getEyePosition(),
            ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,mc.player)).getType()==HitResult.Type.MISS;
        if(t.unobstructed)shown[count++]=t;
    }
}
