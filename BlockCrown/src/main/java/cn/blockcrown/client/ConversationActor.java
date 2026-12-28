package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.Soldier;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.ComradeLook;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Roadfolk;
import cn.blockcrown.sim.Visage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;

/** One detached speaker for the open dialogue. Campaign snapshots may change every frame. */
final class ConversationActor {
    private ConversationActor(){}
    private static Soldier current;
    // A comparison renders four independent samples. They are never added to
    // the world and no two point to a single mutable armour inventory.
    private static final Soldier[] samples=new Soldier[4];
    // Eight visible slots. The detached speaker and the equipment samples
    // never share a pose with this page, even when they depict the same person.
    private static final Soldier[] portraits=new Soldier[PeopleBook.PER_PAGE];
    private static long sampleSeed;
    private static void unload(){
        current=null;
        markedRoll=null;
        shownRelative=null;
        java.util.Arrays.fill(samples,null);
        java.util.Arrays.fill(portraits,null);
    }
    private static long comradeSeed,sairSeed;
    private static int shownId;
    // The server sends a fresh roster for each campaign snapshot. Keep just
    // its small line-up identity so we never scan the company every frame.
    private static cn.blockcrown.sim.Lineup markedRoll;
    private static Soldier marked(Campaign c,cn.blockcrown.sim.Roster.Man entry){
        if(markedRoll!=c.lineup){
            current.previewMarks(c,entry);
            markedRoll=c.lineup;
        }
        return current;
    }
    static {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL,false,LevelEvent.Unload.class,event->{
            if(event.getLevel() instanceof ClientLevel old){
                if(current!=null&&current.level()==old)current=null;
                for(int i=0;i<samples.length;i++)if(samples[i]!=null&&samples[i].level()==old)samples[i]=null;
                for(int i=0;i<portraits.length;i++)if(portraits[i]!=null&&portraits[i].level()==old)portraits[i]=null;
            }
        });
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL,false,ClientPlayerNetworkEvent.LoggingOut.class,
            event->unload());
    }

    static boolean isPortrait(Soldier actor){return actor!=null&&actor==current;}

    private static Soldier detached(ClientLevel level,int id){
        Soldier actor=BlockCrown.SOLDIER.get().create(level);
        if(actor!=null){
            // Negative IDs retain near-field trim at any camera position. -16017 belongs to the wardrobe.
            actor.setId(id);
            actor.setNoAi(true);
            actor.setNoGravity(true);
            actor.setSilent(true);
        }
        return actor;
    }
    static void dismissComrade(){
        if(current!=null&&current.comrade()>=0)current=null;
    }
    static Soldier comrade(Campaign c,int id){
        ClientLevel level=Minecraft.getInstance().level;
        if(c==null||level==null||!ComradeLook.present(c,id)){
            dismissComrade();
            return null;
        }
        // Rank, formation and issued equipment can change while the same page stays open.
        if(current!=null&&current.getId()!=-16400&&current.level()==level&&!current.isRemoved()&&current.comrade()==id&&
            comradeSeed==c.seed&&current.side()==c.gear.color&&current.unitClass()==ComradeLook.role(c,id)&&
            current.equipped()==ComradeLook.equipped(c,id))return marked(c,null);
        current=detached(level,-16200-id);
        if(current!=null)current.previewComrade(c,id);
        markedRoll=c.lineup;
        comradeSeed=c.seed;
        return current;
    }

    static Soldier soldier(Campaign c,cn.blockcrown.sim.Roster.Man entry,int role,boolean kit){
        ClientLevel level=Minecraft.getInstance().level;
        if(level==null||c==null||role<0||role>=4)return null;
        int id=entry==null?-role-1:entry.id;
        if(current!=null&&current.getId()==-16400&&current.level()==level&&!current.isRemoved()&&
           shownId==id&&comradeSeed==c.seed&&current.side()==Soldier.inspectionSide(c,entry)&&
           current.unitClass()==role&&current.equipped()==kit)return entry==null?current:marked(c,entry);
        if(entry==null){
            if(sampleSeed!=c.seed){java.util.Arrays.fill(samples,null);sampleSeed=c.seed;}
            Soldier prior=samples[role];
            if(prior!=null&&!prior.isRemoved()&&prior.level()==level&&prior.side()==c.gear.color&&prior.equipped()==kit){
                current=prior;shownId=id;comradeSeed=c.seed;return current;
            }
        }
        current=detached(level,-16400);shownId=id;comradeSeed=c.seed;
        if(entry==null)samples[role]=current;
        if(current!=null)current.inspection(c,entry,role,kit);
        markedRoll=c.lineup;
        return current;
    }

    static Soldier sair(Campaign c){
        ClientLevel level=Minecraft.getInstance().level;
        if(level==null||c==null||!c.routes.pauseQuestion()){current=null;return null;}
        if(current!=null&&current.getId()==-16502&&current.level()==level&&!current.isRemoved()&&sairSeed==c.seed)
            return current;
        current=detached(level,-16502);
        if(current!=null){
            // TideOperation's unarmed prisoner has the default face, role, job
            // and neutral kit. His generated features also match TrailOperation.
            current.visage(Visage.random(c.seed+222));
            current.setShiftKeyDown(true);
            sairSeed=c.seed;
        }
        return current;
    }
    static Soldier relative(cn.blockcrown.sim.KinPortrait who,boolean court){
        ClientLevel level=Minecraft.getInstance().level;
        if(level==null||who==null){current=null;return null;}
        int key=Soldier.KIN_PREVIEW-who.index();
        if(current==null||current.getId()!=key||current.level()!=level||current.isRemoved()||
            current.face()!=who.face()||current.visage()!=who.features()||current.side()!=who.side()||
            (current.occupation()==5)!=court||!who.equals(shownRelative)){
            current=detached(level,key);
            if(current!=null)current.previewKin(who,court);
            shownRelative=who;
        }
        return current;
    }
    private static cn.blockcrown.sim.KinPortrait shownRelative;
    static Soldier envoy(Campaign c,boolean second){
        ClientLevel level=Minecraft.getInstance().level;
        if(level==null||c==null||!c.stories.tasks.talks()){current=null;return null;}
        int key=second?-16501:-16500,side=c.compact.decrees.effective(second?3:1);
        if(current==null||current.getId()!=key||current.level()!=level||current.isRemoved()||current.side()!=side){
            current=detached(level,key);
            if(current!=null)current.previewEnvoy(c,second);
        }
        boolean seated=c.stories.tasks.posture()<2;
        if(current!=null&&current.seated()!=seated)current.seated(seated);
        return current;
    }
    static void dismiss(){current=null;}

    static Soldier card(Campaign c,boolean nobles,boolean family,int id,int side){
        int slot=id%portraits.length;
        ClientLevel level=Minecraft.getInstance().level;
        if(level==null||!family&&!nobles&&c.stories.vanished(id))return portraits[slot]=null;
        int face=(family?Soldier.HOUSE_FACE:nobles?8:24)+id;
        int style=family?Soldier.houseStyle(c,id):0;
        Soldier actor=portraits[slot];
        if(actor!=null&&actor.level()==level&&!actor.isRemoved()&&actor.face()==face&&actor.side()==side&&
            (!family||actor.houseStyle()==style))return actor;
        actor=detached(level,-16700-face);
        if(actor!=null){
            if(family)actor.previewHousehold(id,side,style);
            else actor.previewIdentity(face,side);
            // Keep the clock still. The inner pair of each row look slightly
            // towards one another, leaving both eyes clear at minimum width.
            float towards=(slot&3)<2?1:-1;
            actor.yBodyRotO=actor.yBodyRot=180+towards*17;
            actor.yHeadRotO=actor.yHeadRot=180+towards*6;
            actor.yRotO=actor.yHeadRot;actor.setYRot(actor.yHeadRot);
        }
        return portraits[slot]=actor;
    }

    static Soldier household(Campaign c,int id){
        ClientLevel level=Minecraft.getInstance().level;
        if(level==null||c==null||id<0||id>=Soldier.HOUSE_COUNT){current=null;return null;}
        // Family records may include a portrait away from town. The server
        // decides presence for actual meetings and for field interactions.
        int key=-16600-id,side=c.household.side(c,id),style=Soldier.houseStyle(c,id);
        if(current==null||current.getId()!=key||current.level()!=level||current.isRemoved()||
           current.houseId()!=id||current.side()!=side||current.houseStyle()!=style){
            current=detached(level,key);
            if(current!=null)current.previewHousehold(id,side,style);
        }
        return current;
    }

    static Soldier preview(Campaign c,boolean nobles,int id){
        ClientLevel level=Minecraft.getInstance().level;
        if(c==null||level==null||id<0||id>=(nobles?Dominion.LORDS.length:Roadfolk.ALL.length)||
            !nobles&&c.stories.vanished(id)){
            current=null;
            return null;
        }
        int face=(nobles?8:24)+id;
        Campaign.Party lord=nobles?Dominion.lord(c,id):null;
        int side=nobles?(lord==null?id/2:lord.faction):id;
        if(current!=null&&current.level()==level&&!current.isRemoved()&&current.face()==face&&current.side()==side)
            return current;

        Soldier actor=detached(level,-16100-face);
        // Keep both hands free for gestures. Journey's carried tools, lances and nameplates stay outside.
        if(actor!=null)actor.previewIdentity(face,side);
        current=actor;
        return actor;
    }
}
