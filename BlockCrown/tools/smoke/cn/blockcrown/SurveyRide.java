package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import static cn.blockcrown.Survey.*;

/** A moving test camera with real chunk loads. The temporary flight ability exists
 * only in the explicit playtest run. Measure frame intervals, not an FPS screenshot. */
final class SurveyRide {
    static final int TOWN=1;
    static final long[] frames=new long[24000];
    static int count,stage,age,mark;
    static long last;
    static boolean measuring;
    static void frame(){
        if(!measuring||count>=frames.length)return;
        long now=System.nanoTime();
        if(last>0)frames[count++]=now-last;
        last=now;
    }
    static void nextStage(){stage++;age=0;}
    static void tick(Minecraft mc,boolean showHud){
        age++;
        if(age>1400){trace("RIDE_TIMEOUT "+stage);mc.options.keyUp.setDown(false);mc.stop();return;}
        var town=Realm.PLACES[TOWN];
        if(stage==0&&age>=31&&mc.screen instanceof CampaignScreen){
            Net.send("foot",town.bx()-35,town.bz()-302);
            nextStage();
        }else if(stage==1&&live(mc)&&age>28){
            mc.options.hideGui=!showHud;
            SurveyTowns.drive(mc,p->{
                var atlas=Terrain.atlas(CampaignData.get(p).state.seed);
                int alt=atlas.grade(TOWN)+53;
                for(int i=-315;i<=169;i++)
                    alt=Math.max(alt,atlas.column(town.bx()-35,town.bz()+i).floor()+19);
                trace("RIDE altitude="+alt);
                p.getAbilities().mayfly=true;p.getAbilities().flying=true;
                p.getAbilities().setFlyingSpeed(.08f);p.onUpdateAbilities();
                p.teleportTo(town.bx()-34.5,alt,town.bz()-302.5);
            });
            nextStage();
        }else if(stage==2&&live(mc)){
            look(mc,0,14);
            if(age>62){
                trace("RIDE start z="+mc.player.getZ()+" chunks="+mc.options.getEffectiveRenderDistance()+" hud="+!mc.options.hideGui);
                nextStage();measuring=true;
            }
        }else if(stage==3&&live(mc)){
            int dz=mc.player.getBlockZ()-town.bz();
            look(mc,0,Math.min(34,Math.max(14,24+dz*.08f)));
            mc.options.keyUp.setDown(true);
            if(mark<4&&dz>=new int[]{-228,-158,-105,-52}[mark])capture((showHud?"through-":"approach-")+mark++);
            if(dz>=139){
                measuring=false;
                mc.options.keyUp.setDown(false);
                Arrays.sort(frames,0,count);
                double seconds=Arrays.stream(frames,0,count).sum()/1.e9;
                long over=Arrays.stream(frames,0,count).filter(v->v>50000000).count();
                trace(String.format(java.util.Locale.ROOT,"RIDE_END frames=%d seconds=%.2f fps=%.2f p50=%.2f p95=%.2f p99=%.2f max=%.2f over50=%d blocks=%d",
                        count,seconds,count/seconds,frames[count/2]*1e-6,frames[(count*95)/100]*1e-6,
                        frames[(count*99)/100]*1e-6,frames[count-1]*1e-6,over,dz+302));
                mc.options.hideGui=false;
                SurveyTowns.drive(mc,p->{
                    p.getAbilities().mayfly=false;p.getAbilities().flying=false;
                    p.getAbilities().setFlyingSpeed(.05f);p.onUpdateAbilities();
                });
                Net.send("open",0,0);nextStage();
            }
        }else if(stage==4&&age>28&&mc.screen instanceof CampaignScreen){
            SurveyTowns.drive(mc,p->{
                var c=CampaignData.get(p).state;
                trace("RIDE_RETURN unmoved="+(c.here==0&&c.x==72&&c.y==147)+" ready="+(!p.getPersistentData().contains(Battle.BACKUP)));
            });
            nextStage();
        }else if(stage==5&&age>18)Survey.complete(mc);
    }
}
