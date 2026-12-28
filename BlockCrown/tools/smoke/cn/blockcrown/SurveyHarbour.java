package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyTowns.check;
import static cn.blockcrown.SurveyTowns.drive;
import static cn.blockcrown.sim.HarbourPlan.*;

/** Isolated fixture. The first arrival walks the whole route, using only camera direction
 * and the forward key. The second visit is a separate remote camera tour. */
final class SurveyHarbour {
    private static final Realm.Place PORT=Realm.PLACES[SITE];
    private static final int X=PORT.bx(),Z=PORT.bz();
    private static int phase,age,way;
    private static boolean sent;
    private static volatile int landX,landZ;
    private static volatile boolean ready,inspected,returned;
    private static final int[][] WALK={{1,72},{1,99},{1,118},{1,142},{5,142},{5,157}};
    // Camera offsets, target offsets and the screenshot name. Y is relative to the wharf.
    private record View(int x,int h,int z,int tx,int th,int tz,String name){}
    private static final View[] VIEWS={
        new View(-53,21,104,0,13,VESSEL,"harbour-ship"),
        new View(47,58,197,0,10,96,"harbour-bay"),
        new View(58,19,204,1,14,143,"harbour-sails"),
        new View(0,2,114,0,10,76,"harbour-trade"),
        new View(2,24,64,0,10,148,"harbour-light")
    };
    private static void move(){phase++;age=0;trace("harbour step "+phase);}
    private static void swimLadder(FieldGround g,int dx,int dz){
        int x=X+dx,z=Z+dz;
        var w=g.level;
        int low=Math.max(Terrain.SEA-1,g.atlas.column(x,z).bed()+1);
        for(int y=low;y<=DECK;y++){
            var pos=new BlockPos(x,y,z);
            var state=w.getBlockState(pos);
            check(state.is(Blocks.LADDER)&&state.canSurvive(w,pos)
                &&state.getFluidState().isEmpty()==(y>Terrain.SEA),"swim ladder "+pos);
        }
        for(int y=DECK+1;y<=DECK+2;y++)check(w.getBlockState(new BlockPos(x,y,z)).isAir(),"ladder clearance "+dx+"/"+dz);
    }
    private static void inspect(ServerPlayer p){
        var ground=new FieldGround(p.serverLevel(),CampaignData.get(p).state.seed);
        var w=ground.level;
        int raised=0;
        for(int x=-1;x<=1;x++)for(int z=0;z<SHORE;z++){
            int h=ground.atlas.column(X+x,Z+z).floor();
            if(!w.getBlockState(new BlockPos(X+x,h+1,Z+z)).isAir())raised++;
            check(ground.exact(X+x,Z+z,false)!=null,"harbour approach "+x+"/"+z);
        }
        check(raised>6,"level port road");
        for(int x=-12;x<=12;x++)for(int z=98;z<=106;z++){
            var foot=ground.exact(X+x,Z+z,false);
            check(foot!=null&&foot.y==DECK+1,"customs crossing "+x+" "+z);
        }
        for(int x=-20;x<=20;x++){
            var foot=ground.exact(X+x,Z+102,false);
            check(foot!=null&&foot.y==DECK+1,"blocked shelter route "+x);
        }
        for(int x=-2;x<=2;x++)for(int z=SHORE;z<=MOLE;z++){
            var pos=new BlockPos(X+x,DECK,Z+z);
            check(w.getBlockState(pos).isCollisionShapeFullBlock(w,pos)&&
                w.getBlockState(pos.above()).isAir()&&w.getBlockState(pos.above(2)).isAir(),"blocked pier "+pos);
        }
        for(int dir:new int[]{-1,1}){
            swimLadder(ground,12*dir,SHORE);
            swimLadder(ground,30*dir,MOLE+1);
            for(int z:new int[]{117,127,137}){
                int x=X+3*dir,bottom=ground.atlas.column(x,Z+z).bed();
                for(int y=bottom;y<=DECK;y++)check(!w.getBlockState(new BlockPos(x,y,Z+z)).isAir(),"leg hole");
                swimLadder(ground,4*dir,z);
                swimLadder(ground,23*dir,z);
            }
        }
        for(int z=MOLE;z<=VESSEL;z++){
            int h=z==MOLE?DECK:z<MOLE+3?DECK+1:SHIP_DECK;
            var block=new BlockPos(X+5,h,Z+z);
            check(!w.getBlockState(block).getCollisionShape(w,block).isEmpty()&&w.getBlockState(block.above()).isAir()
                &&w.getBlockState(block.above(2)).isAir(),"gangway "+block);
        }
        for(int y=SHIP_DECK+1;y<=MAIN_TOP-12;y++){
            var rung=new BlockPos(X+MAIN_MAST-1,y,Z+VESSEL);
            var state=w.getBlockState(rung);
            check(state.is(Blocks.LADDER)&&state.canSurvive(w,rung),"mast ladder "+rung);
        }
        int sail=0,buoys=0;
        for(int x=-26;x<=31;x++)for(int z=VESSEL-10;z<=VESSEL+10;z++){
            for(int y=SHIP_DECK+7;y<=MAIN_TOP;y++){
                var b=w.getBlockState(new BlockPos(X+x,y,Z+z));
                if(b.is(Blocks.WHITE_WOOL)||b.is(Blocks.CYAN_WOOL))sail++;
            }
            if(w.getBlockState(new BlockPos(X+x,Terrain.SEA,Z+z)).is(Blocks.WATER))buoys++;
        }
        check(sail>415&&buoys>300,"missing sailcloth or open water");
        check(w.getBlockState(new BlockPos(X+MAIN_MAST,MAIN_TOP+1,Z+VESSEL)).is(Blocks.WAXED_CUT_COPPER),"missing mainmast");
        trace("HARBOUR_BLOCKS plaza="+ground.atlas.grade(SITE)+" quay="+DECK+" sea="+Terrain.SEA+
            " sailcloth="+sail+" water="+buoys+" raised="+raised+" errors="+SurveyTowns.errors);
        inspected=true;
    }
    static void tick(Minecraft mc){
        age++;
        if(age>1650){
            trace("HARBOUR_TIMEOUT phase="+phase+" way="+way+" pos="+(mc.player==null?"?":mc.player.blockPosition()));
            capture("harbour-stall");mc.options.hideGui=false;mc.options.keyUp.setDown(false);mc.stop();return;
        }
        if(phase==0&&mc.screen instanceof CampaignScreen){
            if(!sent&&age>=24){
                sent=true;
                drive(mc,p->{
                    var data=CampaignData.get(p);
                    data.state.setFoot(X+1,Z,true);
                    data.setDirty();Net.sendView(p,data.state,0);ready=true;
                });
            }
            if(age>35&&ready){Net.send("enter",0,0);move();}
            return;
        }
        if(phase==1){
            if(!live(mc))return;
            mc.options.hideGui=true;look(mc,0,0);
            drive(mc,SurveyHarbour::inspect);move();return;
        }
        if(phase==2&&live(mc)){
            if(!inspected||age<48)return;
            var p=mc.player;
            int x=WALK[way][0],z=WALK[way][1];
            double dx=X+x+.5-p.getX(),dz=Z+z+.5-p.getZ();
            look(mc,(float)-Math.toDegrees(Math.atan2(dx,dz)),way==0?0:way<3?-12:7);
            mc.options.keyUp.setDown(true);
            if(Math.hypot(dx,dz)<.57){
                trace("HARBOUR_WALK at "+p.blockPosition()+" waypoint="+way);
                if(way==0)capture("harbour-gate");
                if(way==1)capture("harbour-quay");
                if(way==2)capture("harbour-pier");
                if(++way==WALK.length){
                    mc.options.keyUp.setDown(false);
                    check(p.getY()>=SHIP_DECK+.9,"player missed ship");move();
                }
            }
            return;
        }
        if(phase==3&&live(mc)){
            look(mc,156,-12);
            if(age==35){capture("harbour-deck");mc.options.hideGui=false;SurveyTravel.keyM();move();}
            return;
        }
        if(phase==4&&mc.screen instanceof CampaignScreen){
            if(age<9)return;
            drive(mc,p->{
                var c=CampaignData.get(p).state;
                landX=Terrain.blockX(c.x);landZ=Terrain.blockZ(c.y);
                int dz=landZ-Z;
                check(c.here==SITE&&dz>=SHORE-4&&dz<SHORE&&Math.abs(landX-X)<=3,"returned on water or wrong harbour "+landX+"/"+landZ);
                check(!Terrain.atlas(c.seed).column(landX,landZ).flooded(),"wet return");
                trace("HARBOUR_RETURN dry offset="+(landX-X)+"/"+dz);
                returned=true;
            });
            move();return;
        }
        if(phase==5&&returned&&mc.screen instanceof CampaignScreen&&age>=12){
            Net.send("foot",X,Z+83);move();return;
        }
        if(phase==6&&live(mc)){mc.options.hideGui=true;move();return;}
        if(phase==7&&live(mc)){
            int n=(age-1)/67;
            if(n>=VIEWS.length){
                drive(mc,p->{
                    var a=p.getAbilities();a.mayfly=false;a.flying=false;p.onUpdateAbilities();
                });
                mc.options.hideGui=false;SurveyTravel.keyM();move();return;
            }
            View v=VIEWS[n];
            if((age-1)%67==0)drive(mc,p->{
                var a=p.getAbilities();a.mayfly=true;a.flying=true;p.onUpdateAbilities();
                p.teleportTo(X+v.x+.5,DECK+v.h,Z+v.z+.5);
            });
            double dx=v.tx-v.x,dz=v.tz-v.z;
            look(mc,(float)-Math.toDegrees(Math.atan2(dx,dz)),
                (float)Math.toDegrees(Math.atan2(v.h+1.62-v.th,Math.hypot(dx,dz))));
            if(age%67==63)capture(v.name);
            return;
        }
        if(phase==8&&mc.screen instanceof CampaignScreen&&age>=10){
            drive(mc,p->{
                var c=CampaignData.get(p).state;
                check(Terrain.blockX(c.x)==landX&&Terrain.blockZ(c.y)==landZ,"harbour survey moved party");
                trace("HARBOUR_END walked="+way+" cameras="+VIEWS.length+" errors="+SurveyTowns.errors);
                mc.execute(()->Survey.complete(mc));
            });
            move();
        }
    }
}
