package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;

import java.util.concurrent.ThreadLocalRandom;

import static cn.blockcrown.sim.HarbourPlan.*;

/** Sparse, positional one-shots. The vanilla mixer owns attenuation and category sliders.
 * No sound instances, player references or level references survive a visit. */
final class HarbourSounds {
    private HarbourSounds(){}
    private static final ResourceLocation MARCHES=BlockCrown.id("marches");
    private static final Realm.Place PORT=Realm.PLACES[SITE];
    // Short diagonals reach the gap between hull and mole on either side of the
    // gangway. The longer offsets clear the seaward rail and reach the beach.
    private static final int[][] RIPPLE={{6,0},{-6,0},{0,5},{0,-5},{0,9},{0,-9},
        {6,8},{-6,8},{6,-8},{-6,-8},{5,-3},{-5,-3},{5,-6},{-5,-6}};
    private static int last=-1,washAt,creakAt,quietUntil;
    private static float walked;

    static void tick(Minecraft mc){
        var p=mc.player;
        var level=mc.level;
        if(p==null||level==null){last=-1;return;}
        int t=p.tickCount;
        if((t&3)!=0||t==last||mc.isPaused()||mc.screen!=null)return;
        int dx=p.getBlockX()-PORT.bx(),dz=p.getBlockZ()-PORT.bz();
        if(dz<SHORE-8||!district(dx,dz)||p.getY()<Terrain.SEA||p.getY()>SHIP_DECK+8||
            !MARCHES.equals(level.dimension().location())||!p.isAlive()||p.isSpectator()||
            p.isUnderWater()||p.getAbilities().flying||mc.options.getSoundSourceVolume(SoundSource.MASTER)<=0){
            last=-1;return;
        }
        var random=ThreadLocalRandom.current();
        if(last<0||t<last||t-last>12){
            washAt=t+random.nextInt(10,30);
            creakAt=t+20;quietUntil=t;
            walked=p.walkDist;
        }
        last=t;
        if(t<quietUntil)return;
        if(t>=washAt){
            washAt=t+random.nextInt(95,166);
            if(mc.options.getSoundSourceVolume(SoundSource.AMBIENT)>0&&wash(level,p,random)){
                quietUntil=t+20;
                return;
            }
        }
        // Ordinary footsteps remain vanilla. An occasional deeper knock follows a
        // load on a timber, never a stationary visitor, rider, swimmer or scout camera.
        if(t<creakAt||dz<SHORE||!p.onGround()||p.isPassenger()||p.isCrouching()||
            p.walkDist<=p.walkDistO||p.walkDist-walked<2.5f||
            mc.options.getSoundSourceVolume(SoundSource.BLOCKS)<=0)return;
        creakAt=t+20;
        var foot=p.getOnPos();
        if(!level.hasChunk(foot.getX()>>4,foot.getZ()>>4))return;
        var state=level.getBlockState(foot);
        if(!state.is(BlockTags.PLANKS)&&!state.is(BlockTags.LOGS)&&!state.is(BlockTags.WOODEN_STAIRS))return;
        level.playLocalSound(p.getX(),foot.getY()+.3,p.getZ(),SoundEvents.WOOD_STEP,
            SoundSource.BLOCKS,.16f,.53f+random.nextFloat()*.14f,false);
        walked=p.walkDist;
        creakAt=t+random.nextInt(80,141);
        quietUntil=t+14;
    }
    private static boolean wash(ClientLevel level,LocalPlayer p,ThreadLocalRandom random){
        int start=random.nextInt(RIPPLE.length);
        for(int n=0;n<RIPPLE.length;n++){
            int[] step=RIPPLE[(start+n)%RIPPLE.length];
            int x=p.getBlockX()+step[0],z=p.getBlockZ()+step[1];
            if(z<PORT.bz()+SHORE||!level.hasChunk(x>>4,z>>4))continue;
            var at=new BlockPos(x,Terrain.SEA,z);
            if(!level.getBlockState(at).is(Blocks.WATER)||
                !level.getBlockState(at.above(DECK-Terrain.SEA)).isAir())continue;
            level.playLocalSound(x+.5,Terrain.SEA+.85,z+.5,SoundEvents.WATER_AMBIENT,
                SoundSource.AMBIENT,.46f,.68f+random.nextFloat()*.21f,false);
            return true;
        }
        return false;
    }
}
