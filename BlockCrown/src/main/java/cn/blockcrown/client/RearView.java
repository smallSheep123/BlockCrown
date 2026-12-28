package cn.blockcrown.client;

import cn.blockcrown.Soldier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;

/** Stop the back of an ally's helmet or saddle filling the entire frame in a
 * melee. Do this before rendering the complete actor and its equipment.
 * First-person, opposing units and the player's own mount stay untouched. */
final class RearView {
    private RearView(){}
    private static final CameraClearance mask=new CameraClearance();
    static void reset(){mask.reset();}
    static void frame(boolean active){
        if(active)mask.begin();
        else mask.reset();
    }
    static boolean blocked(Minecraft mc,LivingEntity actor,float delta){
        var p=mc.player;
        if(mc.options.getCameraType()!=CameraType.THIRD_PERSON_BACK||p==null||
            p.isSpectator()||actor==p||mc.screen!=null||actor.level()!=mc.level||
            !actor.level().dimension().location().equals(FieldNames.MARCHES))return false;
        var cam=mc.gameRenderer.getMainCamera();
        if(!cam.isInitialized()||!cam.isDetached()||cam.getEntity()!=p)return false;
        if(actor instanceof Soldier s){
            if(!s.friendly()||s.getId()==-16017)return false;
            if(s.getVehicle() instanceof Horse horse)actor=horse;
            else if(s.isPassenger())return false;
        }
        boolean mounted=actor instanceof Horse;
        double height=2.14;
        if(mounted){
            var rider=actor.getFirstPassenger();
            if(actor==p.getVehicle()||rider!=null&&(!(rider instanceof Soldier s)||!s.friendly()))return false;
            height=rider==null?2.0:3.35;
        }else if(!(actor instanceof Soldier))return false;
        var lens=cam.getPosition();
        double x=Mth.lerp(delta,actor.xOld,actor.getX())-lens.x;
        double z=Mth.lerp(delta,actor.zOld,actor.getZ())-lens.z;
        if(x*x+z*z>9)return false;
        double y=Mth.lerp(delta,actor.yOld,actor.getY())-lens.y;
        return mask.cut(actor.getId(),mounted,height,x,y,z,
            Mth.lerp(delta,p.xOld,p.getX())-lens.x,
            Mth.lerp(delta,p.yOld,p.getY())+p.getEyeHeight()-.18-lens.y,
            Mth.lerp(delta,p.zOld,p.getZ())-lens.z);
    }
}
