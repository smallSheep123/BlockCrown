package cn.blockcrown;

import cn.blockcrown.sim.*;
import cn.blockcrown.client.CampaignScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyTowns.check;
import static cn.blockcrown.SurveyTowns.drive;

/** Probes village roads, two live types of planted fields and local pathfinding. */
final class SurveyVillages {
    static int index,steps,phase,age;
    static volatile boolean done;
    static volatile int moving,crops,flax,rails;
    private static void inspect(ServerPlayer p,int id){
        var v=Realm.PLACES[id];
        var g=new FieldGround(p.serverLevel(),CampaignData.get(p).state.seed);
        new SurveyAccess(g,id);
        int bx=v.bx(),bz=v.bz(),bottom=999,top=-999,agents=0,walking=0;
        int prev=0;
        for(int dx=-36;dx<=36;dx++){
            int y=g.atlas.column(bx+dx,bz+2).floor();
            if(dx>-36)check(Math.abs(y-prev)<=1,v.name()+" main street too steep");
            check(g.exact(bx+dx,bz+2,false)!=null,v.name()+" market entrance "+dx);
            bottom=Math.min(y,bottom);top=Math.max(y,top);prev=y;
        }
        for(int sign:new int[]{-1,1}){
            check(g.exact(bx+sign*6,bz-1,false)!=null,v.name()+" stall "+sign);
            for(int side:new int[]{-1,1})for(int i=-4;i<4;i++){
                int x=bx+29*sign,z=bz+9*side+i;
                int y=Math.max(g.atlas.column(x,z).floor(),g.atlas.column(x,z+1).floor())+1;
                var a=g.level.getBlockState(new BlockPos(x,y,z));
                var b=g.level.getBlockState(new BlockPos(x,y,z+1));
                check(a.is(Blocks.OAK_FENCE)&&b.is(Blocks.OAK_FENCE)&&a.getValue(FenceBlock.SOUTH)&&b.getValue(FenceBlock.NORTH),
                        v.name()+" open rail "+x+" "+y+" "+z);
                rails++;
            }
        }
        for(int dz=-35;dz<=8;dz++){
            int y=g.atlas.column(bx,bz+dz).floor();
            bottom=Math.min(y,bottom);top=Math.max(y,top);
            check(g.exact(bx,bz+dz,false)!=null,v.name()+" north road "+dz);
        }
        for(int dx=-68;dx<=68;dx+=3)for(int dz=-68;dz<=68;dz+=3){
            int x=bx+dx,z=bz+dz;
            var col=g.atlas.column(x,z);
            var at=g.level.getBlockState(new BlockPos(x,col.floor()+1,z));
            if(at.is(Husbandry.BARLEY.get()))crops++;
            if(at.is(Husbandry.FLAX.get()))flax++;
        }
        for(Soldier s:g.level.getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(72))){
            if(s.hasCustomName())agents++;
            if(s.occupation()==4&&s.station!=null&&s.distanceToSqr(s.station)>2.25)walking++;
        }
        moving+=walking;
        check(agents>=4,v.name()+" missing NPCs "+agents);
        check(top-bottom>=2,v.name()+" market looks flat");
        trace("VILLAGE "+v.name()+" road="+bottom+".."+top+" agents="+agents+" walkers="+walking);
        done=true;
    }
    static void tick(Minecraft mc){
        age++;
        if(age>600){trace("VILLAGE TIMEOUT "+phase+" "+index);mc.options.hideGui=false;mc.stop();return;}
        if(phase==0&&age>=26&&mc.screen instanceof CampaignScreen){
            while(index<Realm.PLACES.length&&Realm.PLACES[index].town())index++;
            if(index>=Realm.PLACES.length){
                check(crops>200&&flax>100&&moving>4,"no country life");
                trace("VILLAGES_END sites="+steps+" moving="+moving+" grain="+crops+" flax="+flax+" rails="+rails+" homes="+SurveyAccess.homes+" public="+SurveyAccess.publicRooms+" errors="+SurveyTowns.errors);
                Survey.complete(mc);return;
            }
            var v=Realm.PLACES[index];
            Net.send("foot",v.bx(),v.bz()-11);
            done=false;phase=1;age=0;return;
        }
        if(phase==1&&live(mc)){age=0;phase=2;return;}
        if(phase!=2||!live(mc))return;
        var v=Realm.PLACES[index];
        if(age==5)mc.options.hideGui=true;
        if(age<60)look(mc,0,-7);
        if(age==58&&(index<10||index%6==2))capture("roadside-"+index);
        if(age==69){
            int id=index;
            drive(mc,p->{
                inspect(p,id);
                p.getAbilities().mayfly=true;p.getAbilities().flying=true;p.onUpdateAbilities();
                var map=Terrain.atlas(CampaignData.get(p).state.seed);
                int alt=Math.max(map.grade(id),map.column(v.bx()-39,v.bz()-29).floor());
                p.teleportTo(v.bx()-45.5,alt+20,v.bz()-36.5);
            });
        }
        if(age>73)look(mc,-48,19);
        if(age==110)capture("parish-"+index);
        if(age>=115&&done){
            mc.options.hideGui=false;
            drive(mc,p->{p.getAbilities().mayfly=false;p.getAbilities().flying=false;p.onUpdateAbilities();});
            steps++;index++;phase=0;age=0;Net.send("open",0,0);
        }
    }
}
