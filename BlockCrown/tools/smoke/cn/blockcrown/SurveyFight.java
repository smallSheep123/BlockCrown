package cn.blockcrown;

import cn.blockcrown.sim.*;
import cn.blockcrown.client.CampaignScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.phys.AABB;
import static cn.blockcrown.Survey.*;

final class SurveyFight {
    static int stage,tick,ready;
    static boolean begun;
    static int moves,contacts;
    static boolean success=true;
    static void move(int n){tick=0;stage=n;trace("fight mode "+n);}
    static void setup(Minecraft mc,boolean siege){
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            var p=server.getPlayerList().getPlayers().get(0);
            Campaign c=CampaignData.get(p).state;
            c.renown=80;c.gold=1600;c.xp=60;c.cargo[0]=70;c.morale=82;
            c.troops=siege?new int[]{5,14,9,2}:new int[]{3,5,3,2};
            c.gear.worn=new int[]{3,3,2,2,siege?0:2};c.gear.color=1;
            for(int k=0;k<4;k++)c.command("issue",k,1);
            p.getInventory().setItem(4,new ItemStack(Items.APPLE,13));
            if(siege){
                c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
                c.command("invest",0,0);c.command("ram",1,0);
                for(int i=0;i<700&&!c.paused;i++)c.tick();
                trace("camp site "+c.domain.siege+" ram "+c.domain.ram);
                c.command("storm",0,0);
            }else{
                int x=Realm.PLACES[1].bx(),z=Realm.PLACES[1].bz()-140;
                c.setFoot(x,z,true);
                int id=4;
                var enemy=c.parties.get(id);
                enemy.count=9;enemy.x=c.x;enemy.y=c.y+.82;
                c.encounter=id;
            }
            trace("foe="+c.encounter+" troops="+c.count()+" note="+c.message);
            Net.sendView(p,c,0);
        });
    }
    static void report(Minecraft mc,int age,boolean siege){
        long fps=mc.getFps();
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            var p=server.getPlayerList().getPlayers().get(0);
            var level=p.serverLevel();if(level.dimension()!=Battle.DIM)return;
            var range=p.getBoundingBox().inflate(159);
            int ours=0,theirs=0,bows=0,mounts=0;
            double depth=0,moved=0;
            StringBuilder desc=new StringBuilder();
            for(Soldier s:level.getEntitiesOfClass(Soldier.class,range)){
                if(!s.isAlive())continue;
                if(s.friendly()){
                    ours++;depth+=s.getZ()-p.getZ();
                    if(s.isUsingItem()&&s.role==2)bows++;
                    if(s.isPassenger()){mounts++;moved+=s.position().distanceTo(s.station);}
                }else{
                    theirs++;
                    if(desc.length()<209)desc.append(" "+s.role+"@"+(s.getBlockX()-p.getBlockX())+","+
                        s.getBlockY()+","+(s.getBlockZ()-p.getBlockZ())+"hp"+(int)s.getHealth());
                }
            }
            int cart=-1;
            for(SiegeCart r:level.getEntitiesOfClass(SiegeCart.class,range))cart=r.getBlockZ()-p.getBlockZ();
            trace("t="+age+" friendly="+ours+" hostile="+theirs+" bows="+bows+" arrows="+level.getEntitiesOfClass(Arrow.class,range).size()+
                " riders="+mounts+" advanced="+Math.round(moved)+" mean="+Math.round(depth/Math.max(1,ours))+" cart="+cart+" fps="+fps+desc);
        });
    }
    static void result(Minecraft mc,int minWins,boolean siege){
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            var p=server.getPlayerList().getPlayers().get(0);
            var c=CampaignData.get(p).state;
            int x=Realm.PLACES[1].bx(),z=Realm.PLACES[1].bz()-60;
            boolean door=!siege||server.getLevel(Battle.DIM).getBlockState(new BlockPos(x,Terrain.atlas(c.seed).column(x,z).floor()+1,z)).isAir();
            if(siege)for(int i=1;i<=3;i++){
                int u=x+(i==1?60:i==3?-60:0),v=z+(i==2?120:60);
                door&=server.getLevel(Battle.DIM).getBlockState(new BlockPos(u,Terrain.atlas(c.seed).column(u,v).floor()+1,v)).isAir();
            }
            boolean restore=!p.getPersistentData().contains(Battle.BACKUP)&&p.getInventory().getItem(4).getCount()==13
                &&p.getInventory().getItem(4).is(Items.APPLE)&&p.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
            boolean pass=c.victories>=minWins&&door&&restore&&c.encounter<0&&(!siege||c.sites.get(1).faction==Dominion.CROWN);
            success&=pass;
            trace("RESULT siege="+siege+" success="+pass+" wins="+c.victories+" door="+door+" restored="+restore+
                " remaining="+c.count()+" note="+c.message);
        });
    }
    static void tick(Minecraft mc,String mode){
        tick++;
        if(tick>2450){trace("FIGHT TIMEOUT "+stage);mc.stop();return;}
        boolean siege=stage>=3;
        boolean only=mode.equals("fightSiege");
        switch(stage){
            case 0->{
                if(mc.screen instanceof CampaignScreen&&tick>=31){
                    setup(mc,only);move(only?3:1);
                }
            }
            case 1,3->{
                if(tick==28){capture(siege?"arms-siege-screen":"arms-fight-screen");Net.send("fight",0,0);}
                if(tick>28&&live(mc))move(stage+1);
            }
            case 2,4->{
                if(live(mc)&&tick%2==0){
                    var actors=mc.level.getEntitiesOfClass(Soldier.class,mc.player.getBoundingBox().inflate(110));
                    for(Soldier man:actors){
                        int code=man.gesture();
                        if(code==0||man.gestureTime(man.tickCount)>=Motion.duration(code))continue;
                        if(code>=Motion.CUT&&code<=Motion.BASH){
                            if(Math.abs(man.gestureTime(man.tickCount)-Motion.delay(code))<1.5)contacts++;
                            if((moves&(1<<code))==0&&code==Motion.COUCH)capture("arms-couch");
                        }
                        moves|=1<<code;
                    }
                }
                if(mc.screen instanceof CampaignScreen&&tick>40){
                    result(mc,siege&&!only?2:1,siege);
                    if(siege){move(5);return;}
                    setup(mc,true);move(3);return;
                }
                if(!live(mc))return;
                if(tick%80==20)report(mc,tick,siege);
                if(tick==26)SurveyTowns.drive(mc,p->{
                    var c=CampaignData.get(p).state;
                    var actors=p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(90));
                    long dressed=actors.stream().filter(s->s.equipped()&&s.friendly()).count();
                    long wrong=actors.stream().filter(s->s.equipped()&&!s.friendly()).count();
                    trace("issued "+dressed+" of "+c.count()+" enemy wrongly issued="+wrong+" wages="+c.wages());
                    success&=dressed==c.count()&&wrong==0;
                });
                if(siege){
                    if(tick<90)look(mc,0,-10);
                    if(tick==70)SurveyTowns.drive(mc,hero->{
                        var map=Terrain.atlas(CampaignData.get(hero).state.seed);
                        var town=Realm.PLACES[1];
                        int sealed=0;
                        for(int i=0;i<=3;i++){
                            int x=town.bx()+(i==1?60:i==3?-60:0),z=town.bz()+(i==2?60:i==0?-60:0);
                            var pos=new BlockPos(x,map.column(x,z).floor()+1,z);
                            if(hero.serverLevel().getChunkSource().getChunkNow(x>>4,z>>4)==null)continue;
                            boolean closed=!hero.level().getBlockState(pos).isAir();
                            if(!closed)success=false;
                            if(closed)sealed++;
                        }
                        trace("Gates sealed "+sealed+" shutters="+hero.getPersistentData().getCompound(Battle.BACKUP).getLongArray("shutter").length);
                    });
                    if(tick==36)capture("arms-ram");
                    if(tick==149)capture("arms-siege");
                    if(tick==374)capture("arms-breach");
                    if(tick>390&&tick%60==0&&tick<601){
                        var server=mc.getSingleplayerServer();
                        int count=tick;
                        server.execute(()->{
                            var p=server.getPlayerList().getPlayers().get(0);
                            var level=p.serverLevel();if(level.dimension()!=Battle.DIM)return;
                            int x=Realm.PLACES[1].bx(),z=Realm.PLACES[1].bz()-60;
                            int y=Terrain.atlas(CampaignData.get(p).state.seed).column(x,z).floor()+1;
                            if(level.getBlockState(new BlockPos(x,y,z)).isAir()){
                                var at=new FieldGround(level,CampaignData.get(p).state.seed).required(x,z+(count<540?-8:3));
                                p.teleportTo(at.x,at.y,at.z);
                            }
                        });
                    }
                    if(tick==485)capture("arms-inner");
                }else{
                    if(tick==6)Net.send("command",2,0);
                    if(tick==16)Net.send("group",0,0);
                    if(tick==25){
                        capture("arms-shield");
                        long riding=mc.level.getEntitiesOfClass(Soldier.class,mc.player.getBoundingBox().inflate(64),
                            s->s.friendly()&&s.isPassenger()).size();
                        trace("CLIENT_CAVALRY riding="+riding+" expected=2");
                        success&=riding==2;
                    }
                    if(tick==29){
                        var mount=mc.level.getEntitiesOfClass(net.minecraft.world.entity.animal.horse.Horse.class,
                            mc.player.getBoundingBox().inflate(7),h->!h.isVehicle()&&h.getTags()!=null);
                        if(!mount.isEmpty())mc.gameMode.interact(mc.player,mount.get(0),net.minecraft.world.InteractionHand.MAIN_HAND);
                    }
                    if(tick==54){
                        trace("Mounted hero="+mc.player.isPassenger()+" lance="+mc.player.getMainHandItem().is(Armoury.LANCE.get()));
                        success&=mc.player.isPassenger()&&mc.player.getMainHandItem().is(Armoury.LANCE.get());
                        capture("arms-horse");
                    }
                    if(tick==38){Net.send("group",0,0);Net.send("group",0,0);Net.send("group",0,0);}
                    if(tick==47)Net.send("command",5,0);
                    if(tick==65)Net.send("command",0,0);
                    if(tick==97)capture("arms-fight");
                }
                if(tick==(siege?1540:720)){trace("STALEMATE");capture("arms-blocked");Net.send("open",0,0);Net.send("open",0,0);}
            }
            case 5->{if(tick==23)capture("arms-victory");if(tick>39){success&=contacts>0;trace("FIGHT_END success="+success+" actions="+Integer.toBinaryString(moves)+" strikesSeen="+contacts);Survey.complete(mc);}}
        }
    }
}
