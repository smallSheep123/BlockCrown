package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.*;
import static cn.blockcrown.Survey.*;

/** Development-only camera and cross-section checks on real generated blocks. */
final class SurveyTowns {
    private static final int[] ORIGINAL={1,1,1,8,4,12,15,16,17,22}, FRONTIER={24,25,30,31,36,37,42,43};
    private static String world;
    private static int[] route;
    private static int initialHomes,initialRooms;
    static int stage,age,sequence;
    static volatile int errors;
    static volatile boolean inspected;
    static volatile float outerYaw,streetYaw;
    // Shared camera methods may be used long before either tour starts.
    // Pick the route only on entry and only for this disposable save.
    private static void enter(String scratch){
        if(scratch.equals(world))return;
        world=scratch;
        route="fronts".equals(System.getProperty("blockcrown.survey"))?FRONTIER:ORIGINAL;
        stage=age=sequence=0;
        inspected=false;
        initialHomes=SurveyAccess.homes;initialRooms=SurveyAccess.publicRooms;
    }
    static void hillside(ServerPlayer p,int id,boolean street){
        var place=Realm.PLACES[id];int bx=place.bx(),bz=place.bz();
        var map=Terrain.atlas(CampaignData.get(p).state.seed);
        int best=Integer.MAX_VALUE,ox=0,oz=0;
        // Frame the lowest approach so that both the local incline and wall walk are visible.
        for(int side:new int[]{1,-1})for(int other:new int[]{1,-1}){
            int dx=street?(other<0?side*46:0):side*85;
            int dz=street?(other<0?2:side*44):other*62;
            int y=map.column(bx+dx,bz+dz).floor();
            if(y<best){ox=dx;oz=dz;best=y;}
        }
        if(street){
            streetYaw=(float)Math.toDegrees(Math.atan2(ox,-oz));
            var a=new FieldGround(p.serverLevel(),CampaignData.get(p).state.seed).required(bx+ox,bz+oz);
            p.teleportTo(a.x,a.y,a.z);
        }else{
            outerYaw=(float)Math.toDegrees(Math.atan2(ox*.49,-oz*1.25));
            p.teleportTo(bx+ox+.5,best+5,bz+oz+.5);
        }
    }
    static void check(boolean yes,String info){
        if(!yes){if(errors<20)trace("GEOMETRY_ERROR "+info);errors++;}
    }
    static void drive(Minecraft mc,java.util.function.Consumer<ServerPlayer> fn){
        var server=mc.getSingleplayerServer();
        server.execute(()->fn.accept(server.getPlayerList().getPlayers().get(0)));
    }
    /** The door survey alone wouldn't notice a reversed tread or a trapped
     * visitor in the lower court. Read the actual half-steps in all lanes. */
    private static void sunCourt(FieldGround g,int x,int z,int side){
        int top=g.atlas.column(x+side*31,z).bed(),n=0,stairs=0;
        for(int lane=-1;lane<=1;lane++){
            int previous=2*g.atlas.column(x+side*20,z+lane).bed();
            for(int i=20;i<=33;i++){
                int u=x+i*side,v=z+lane;
                BlockPos p=new BlockPos(u,previous/2+2,v);
                for(int h=0;h<5&&g.level.getBlockState(p).isAir();h++)p=p.below();
                var block=g.level.getBlockState(p);
                int near=p.getY()*2,far=near;
                if(block.getBlock() instanceof StairBlock){
                    int step=side*block.getValue(StairBlock.FACING).getStepX();
                    check(i>20&&i<31&&step!=0&&block.is(Blocks.SMOOTH_SANDSTONE_STAIRS),"court stair "+p);
                    if(step>0)near--;else far--;
                    stairs++;
                }else check(block.isCollisionShapeFullBlock(g.level,p),"court foundation "+p+" "+block);
                check(Math.abs(previous-near)<=1&&Math.abs(near-far)<=1,"court jump at "+p);
                for(int h=1;h<=3;h++)check(g.level.getBlockState(p.above(h)).isAir(),"court overhead "+p);
                if(i==31)check(block.is(Blocks.SMOOTH_SANDSTONE)&&p.getY()==top,"threshold changed "+p);
                if(i>=32)check(block.is(Blocks.POLISHED_ANDESITE)&&p.getY()==top,"hall landing "+p);
                previous=far;
                n++;
            }
        }
        trace("GEOMETRY_SUN_COURT door="+new BlockPos(x+side*31,top,z)+" cells="+n+" stairs="+stairs);
    }
    static void inspect(ServerPlayer p,int id,int pass) {
        var c=CampaignData.get(p).state;
        var b=Realm.PLACES[id];
        var world=p.serverLevel();
        int lowest=1000,highest=-1000,landings=0,forms=0,starts=errors;
        var g=new FieldGround(world,c.seed);
        new SurveyAccess(g,id);
        int cx=b.bx(),cz=b.bz();
        for(int axis=0;axis<2;axis++){
            int prev=-9999;
            for(int d=-88;d<=88;d++){
                int x=cx+(axis==0?0:d),z=cz+(axis==0?d:2);
                int y=g.atlas.column(x,z).floor();
                var pos=new BlockPos(x,y+1,z);
                var st=world.getBlockState(pos);
                int stair=st.getBlock() instanceof StairBlock?1:0;
                landings+=stair;
                check(g.exact(x,z,false)!=null,"unsafe spawn "+b.name()+" "+axis+" "+d+" "+st);
                for(int i=stair;i<3+stair;i++){
                    var at=pos.above(i);
                    check(world.getBlockState(at).getCollisionShape(world,at).isEmpty(),"obstruction "+b.name()+" "+axis+" "+d+" "+at+" "+world.getBlockState(at));
                }
                if(prev>-9999)check(Math.abs(prev-y)<=1,"height discontinuity");
                prev=y;
                if(Math.abs(d)<=60){lowest=Math.min(lowest,y);highest=Math.max(highest,y);}
            }
        }
        // Use the region's original masonry even after its banner has changed.
        var masonry=new Citadel(cx,cz,b.side(),0,g.atlas);
        int minWall=999,maxWall=-999,faces=0,arrows=0,backing=0;
        for(int dir=0;dir<4;dir++){
            int wx=dir==0?1:dir==2?-1:0,wz=dir==1?1:dir==3?-1:0;
            for(int d=-51;d<=51;d++){
                int x=cx+wx*60+wz*d,z=cz+wz*60+wx*d;
                int h=g.atlas.column(x,z).floor();
                maxWall=Math.max(maxWall,h);
                minWall=Math.min(minWall,h);
                if(Math.abs(d)>=17){
                    check(!world.getBlockState(new BlockPos(x,h+14,z)).isAir(),"hole in rampart");
                    check(world.getBlockState(new BlockPos(x,h+16,z)).isAir(),"wall walk blocked");
                    for(int outward:new int[]{-2,2}){
                        int ax=x+wx*outward,az=z+wz*outward;
                        var origin=new BlockPos(ax,g.atlas.column(ax,az).bed()+1,az);
                        Block band=outward>0?masonry.course:masonry.base;
                        for(int lift:new int[]{3,11})
                            check(world.getBlockState(origin.above(lift)).is(band),"masonry band "+origin+" +"+lift);
                        if(outward>0&&Math.abs(d)%6==2){
                            check(world.getBlockState(origin.above(9)).is(Blocks.BLACK_STAINED_GLASS),"arrow slit "+origin);
                            arrows++;
                        }
                        if(b.side()==7)for(int lift=4;lift<Citadel.WALK;lift++)
                            check(!world.getBlockState(origin.above(lift)).is(Blocks.BROWN_TERRACOTTA),"false arrow slit "+origin+" +"+lift);
                        faces++;
                    }
                    forms++;
                }else if(Math.abs(d)<=3){
                    for(int i=1;i<=6;i++)check(world.getBlockState(new BlockPos(x,h+i,z)).isAir(),"gate blocked "+dir);
                }
            }
        }
        int flights=0,steps=0;
        for(int dir=0;dir<4;dir++)for(int sign:new int[]{-1,1}){
            int nx=dir==0?1:dir==2?-1:0,nz=dir==1?1:dir==3?-1:0;
            var run=Realm.stair(g.atlas,cx,cz,nx==0?sign:nx,nz==0?sign:nz,nz!=0);
            int prev=-1;
            for(int a=17;a<=run.top()+1;a++){
                int x=cx+nx*56+(nx==0?a*sign:0),z=cz+nz*56+(nz==0?a*sign:0);
                int bed=g.atlas.column(x,z).bed(),sy=run.level(a,bed);
                BlockPos step=new BlockPos(x,sy,z);
                for(int lift:new int[]{3,11})if(bed+1+lift<sy){
                    var foot=new BlockPos(x,bed+1+lift,z);
                    check(world.getBlockState(foot).is(masonry.base),"broken inner band "+foot);
                    backing++;
                }
                check(!world.getBlockState(step).getCollisionShape(world,step).isEmpty(),"step missing "+step);
                check(world.getBlockState(step.above()).isAir()&&world.getBlockState(step.above(2)).isAir(),"low stair headroom "+step);
                if(prev!=-1)check(Math.abs(sy-prev)<2,"double rise "+step);
                prev=sy;
                steps++;
            }
            int x=cx+nx*60+(nx==0?run.top()*sign:0),z=cz+nz*60+(nz==0?run.top()*sign:0);
            for(int j=2;j<=4;j++){
                var landing=new BlockPos(x-nx*j,run.topY(),z-nz*j);
                check(!world.getBlockState(landing).isAir()&&world.getBlockState(landing.above()).isAir(),"bad landing "+landing);
            }
            flights++;
        }
        int y=g.atlas.column(cx,cz-60).floor()+1;
        for(int i=2;i<=8;i++){
            var walk=new BlockPos(cx,y+Citadel.WALK,cz-60-i);
            check(!world.getBlockState(walk.below()).isAir()&&world.getBlockState(walk).isAir()&&
                world.getBlockState(walk.above()).isAir(),"hoarding inaccessible "+walk);
        }
        var wool=world.getBlockState(new BlockPos(cx+8,y+11,cz-67));
        var expected=switch(c.sites.get(id).faction){
            case 0->Blocks.RED_WOOL;case 1->Blocks.CYAN_WOOL;case 2->Blocks.GREEN_WOOL;
            case 3->Blocks.PURPLE_WOOL;case 4->Blocks.LIGHT_BLUE_WOOL;case 5->Blocks.BLUE_WOOL;
            case 6->Blocks.ORANGE_WOOL;case 7->Blocks.BROWN_WOOL;default->Blocks.YELLOW_WOOL;
        };
        check(wool.is(expected),"wrong standard "+wool+" vs "+expected);
        if(route==ORIGINAL&&(pass==1||pass==2)){
            int wx=cx-11,wz=cz-76;
            int h=g.atlas.column(cx-9,wz).floor()+1;
            check(world.getBlockState(new BlockPos(wx,h+18,wz)).is(Blocks.GOLD_BLOCK),"missing watch post");
            check(world.getBlockState(new BlockPos(cx+13,g.atlas.column(cx+8,wz).floor()+1,wz+1)).is(Blocks.SMITHING_TABLE),"depot missing");
            check(world.getBlockState(new BlockPos(cx+5,g.atlas.column(cx+5,wz+3).floor()+1,wz+3)).is(Blocks.CHISELED_STONE_BRICKS),"beacon missing");
        }
        var quarter=Realm.quarters(g.atlas,id);
        int sx=Integer.signum(quarter.yardX()),door=Integer.signum(quarter.hallX());
        check(g.exact(cx+quarter.hallX()-door*8,cz+quarter.hallZ(),false)!=null,"hall entry "+b.name());
        if(id==37)sunCourt(g,cx,cz+quarter.hallZ(),door);
        check(g.nearest(cx+quarter.yardX()-sx*8,cz+quarter.yardZ(),3,false)!=null,"no armourer site");
        int structure=0;
        for(int i=-3;i<=3;i++)for(int j=-3;j<=3;j++){
            int x=cx+quarter.yardX()+i,z=cz+quarter.yardZ()+j;
            int floor=g.atlas.column(x,z).floor();
            for(int k=5;k<43;k++)if(!world.getBlockState(new BlockPos(x,floor+k,z)).isAir())structure++;
        }
        if(id==24||id==25||id==30){
            int dx=id==24?2:id==25?3:0,top=id==24?10:id==25?8:25;
            int x=cx+quarter.yardX(),z=cz+quarter.yardZ();
            int base=g.atlas.column(x-6*sx,z).bed()+1;
            for(int k=0;k<=top;k++){
                BlockPos rung=new BlockPos(x+dx*sx,base+k,z+1);
                var step=world.getBlockState(rung);
                check(step.is(Blocks.LADDER)&&step.canSurvive(world,rung),"broken ladder "+id+" "+rung);
            }
        }
        check(structure>30,"landmark not built "+id+" volume="+structure);
        check(faces==560&&arrows>0&&backing>0,"incomplete curtain survey");
        trace("GEOMETRY_BANDS "+id+" faces="+faces+" arrowWindows="+arrows+" stairBacking="+backing);
        check(highest-lowest>5&&maxWall-minWall>6&&landings>8,"flat town");
        trace("GEOMETRY "+b.name()+" streets="+lowest+".."+highest+" wall="+minWall+".."+maxWall+" treads="+landings+" flights="+flights+" steps="+steps+" wallsChecked="+forms+" flag="+wool.getBlock()+" localErrors="+(errors-starts));
        inspected=true;
    }
    static void tick(Minecraft mc){
        enter(Survey.scratch);
        age++;
        if(stage==0){
            if(!(mc.screen instanceof CampaignScreen)||age<21)return;
            if(sequence==route.length){
                trace("TOWNS_END count="+sequence+" homes="+(SurveyAccess.homes-initialHomes)+
                    " public="+(SurveyAccess.publicRooms-initialRooms)+" errors="+errors);Survey.complete(mc);return;
            }
            final int pass=sequence,index=route[pass];
            var p=Realm.PLACES[index];
            if(route==ORIGINAL&&(pass==1||pass==2))drive(mc,hero->{
                var data=CampaignData.get(hero);
                var c=data.state;var s=c.sites.get(index);
                c.here=index;c.x=s.x;c.y=s.y;s.lord=Dominion.HOLDER;
                if(pass==1){
                    c.gold=165;c.cargo[2]=24;c.cargo[5]=9;
                    s.faction=Dominion.CROWN;c.career.realm=s.faction;c.career.rank=7;
                    for(int k=0;k<3;k++)c.command("works",0,0);
                    check(c.gold==0&&c.cargo[2]==0&&c.cargo[5]==0&&s.work==3,"construction budget");
                }else{s.faction=2;s.lord=5;}
                data.setDirty();
            });
            inspected=false;
            Net.send("foot",p.bx(),p.bz()-89);stage=1;age=0;return;
        }
        if(!live(mc)){age=0;return;}
        int index=route[sequence],pass=sequence;
        var place=Realm.PLACES[index];
        if(age==10)mc.options.hideGui=true;
        if(age<101)look(mc,0,-18);
        if(age==62)drive(mc,p->inspect(p,index,pass));
        if(age==100)capture("keep-"+index+"-"+pass);
        if(age==101){
            drive(mc,p->{
                var c=CampaignData.get(p).state;
                int h=Terrain.atlas(c.seed).grade(index);
                p.getAbilities().mayfly=true;p.getAbilities().flying=true;p.onUpdateAbilities();
                p.teleportTo(place.bx()-39.5,h+84,place.bz()-47.5);
            });
        }
        if(age>106&&age<191)look(mc,-39,48);
        if(age==190)capture("borough-"+index+"-"+pass);
        if(age==193)drive(mc,p->{
            var map=Terrain.atlas(CampaignData.get(p).state.seed);
            var q=Realm.quarters(map,index);
            p.teleportTo(place.bx()+q.yardX()*.625+.5,
                map.column(place.bx()+q.yardX(),place.bz()+q.yardZ()).floor()+16,
                place.bz()+q.yardZ()*.87+.5);
        });
        if(age>198&&age<=244){
            var q=Realm.quarters(Terrain.atlas(143748L),index);
            float yaw=(float)-Math.toDegrees(Math.atan2(q.yardX()*.375,q.yardZ()*.13));
            look(mc,yaw,index==15||index==30?-6:index==24?6:24);
        }
        if(age==242)capture("district-"+index+"-"+pass);
        if(age==245)drive(mc,p->hillside(p,index,false));
        if(age>249&&age<302)look(mc,outerYaw,-12);
        if(age==300)capture("rampart-"+index+"-"+pass);
        if(age==304)drive(mc,p->hillside(p,index,true));
        if(age>307)look(mc,streetYaw,-9);
        if(age==352)capture("street-"+index+"-"+pass);
        if(age>356&&inspected){
            mc.options.hideGui=false;
            drive(mc,p->{p.getAbilities().mayfly=false;p.getAbilities().flying=false;p.onUpdateAbilities();});
            stage=0;age=0;sequence++;Net.send("open",0,0);
        }
    }
}
