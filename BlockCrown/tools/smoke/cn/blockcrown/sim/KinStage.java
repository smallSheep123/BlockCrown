package cn.blockcrown.sim;

import static cn.blockcrown.sim.Household.*;

/** Development-only conditions for the appearance survey. The street actor,
 * conversation, places, clothes and words still come from the live simulation. */
public final class KinStage {
    private KinStage(){}
    public static final int EVERYDAY=0,WEDDING=1,TRAVEL=2,AT_HOME=3,HELD=4;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}

    /** Meet through the live offer, then apply the actual home-loss response.
     * The same day's letter has its own speaker. Visit on the following day. */
    public static void ashes(Campaign c,int id){
        var h=c.household;
        check(id==0&&c.here==HOME[id]&&h.present(c,id)&&h.people[id].met==0,"ashes site");
        var meeting=Council.page(c,710+id);
        var offer=meeting.options()[0];
        check(offer.available()&&(offer.packet()&31)==Courtship.INTRO,"not an introduction");
        c.command("council",710+id,offer.packet());
        check(h.people[id].met==c.day(),"introduction rejected");
        h.burned(c,HOME[id]);
        check(h.people[id].ashes(c)&&Council.page(c,710+id).speaker()<0,"live voice assigned to a letter");
        c.time+=Campaign.PER_DAY;
        h.day(c);
        var returnVisit=Council.page(c,710+id);
        String words=h.greeting(c,id);
        check(h.valid(c)&&h.present(c,id)&&Household.serious(id,words)&&returnVisit.speaker()==24+id&&
                java.util.Arrays.stream(returnVisit.lines()).anyMatch(line->line.contains(words)),"missing reunion");
    }

    public static void noInvitation(Campaign c){
        var h=c.household;
        check(h.issue==0&&h.expect==0&&!h.plans.discussing()&&!h.plans.quiet()&&Council.page(c,FamilyPages.CHILDREN)==null&&
            Council.entries(c,Council.HOMES).stream().noneMatch(e->e.id()==FamilyPages.CHILDREN),"unsolicited child discussion");
    }
    public static void arrange(Campaign c,int id,int scene,boolean thread){
        check(c.seed==143748L&&known(id)&&c.battles==0&&c.encounter<0&&!c.mission.active(),"unexpected campaign");
        Household h=c.household;
        int site=h.place(c,id);
        check(h.partner()<0&&site>=0&&h.visible(c,id),"missing home "+id);
        c.renown=60;c.paused=true;
        if(scene!=EVERYDAY){
            var a=h.people[id];
            a.met=a.lastContact=c.day();a.jobs=2;a.choice=1;a.change(16);a.reply=BLESSING;
            h.pair=id;h.pledged=c.day();h.wedding=site;h.realm=c.sites.get(site).faction;h.due=c.day();
            if(scene==WEDDING){
                a.state=BETROTHED;
                check(!h.ceremony(c,site),"no banquet was selected");
                h.waiting=60;
                c.tales.links[0].trust=thread?8:0;
                check(h.redThread(c)==thread,"wrong witness");
            }else{
                a.state=MARRIED;h.marriage=c.day();h.affinity=14;
                if(scene==TRAVEL){
                    h.plan=FOLLOW;
                    // Deliberately different from her birth colours.
                    int allegiance=(id+1)%COUNT;
                    c.career.realm=allegiance;c.career.rank=4;c.gear.color=allegiance;
                }else if(scene==AT_HOME){
                    h.plan=ESTATE;h.land=0;site=h.land;
                    var village=c.sites.get(site);
                    village.lord=Dominion.HOLDER;
                    c.career.realm=village.faction;c.career.rank=6;c.gear.color=village.faction;
                }else if(scene==HELD){
                    h.held=site;
                }else throw new AssertionError("unknown scene");
            }
        }
        if(scene==TRAVEL)road(c);
        else{
            var town=Realm.PLACES[site];
            c.setFoot(town.bx(),town.bz(),true);
            check(c.here==site,"arrived at "+c.here+" expected "+site);
        }
        check(h.valid(c),"invalid staged household");
        noInvitation(c);
        check(h.present(c,id)==(scene!=HELD),"wrong meeting status");
        check(h.outfit(c,id)==(scene==HELD?0:scene),"outfit");
        check(scene!=TRAVEL||h.travelling(id)&&h.side(c,id)==c.career.realm&&h.side(c,id)!=id,"road colours");
    }

    private static void road(Campaign c){
        // A real road beyond the village, with a dry approach on both sides.
        var atlas=Terrain.atlas(c.seed);
        var v=Realm.PLACES[0];
        for(int r=v.radius()+42;r<=v.radius()+180;r+=4)for(int off=-r;off<=r;off+=2){
            for(int axis=0;axis<4;axis++){
                int dx=axis==0?-r:axis==1?r:off,dz=axis==2?-r:axis==3?r:off;
                int x=v.bx()+dx,z=v.bz()+dz;
                if(!Terrain.inside(x,z)||atlas.roadDistance(x,z)>1.05||Realm.near(x,z)>=0)continue;
                var col=atlas.column(x,z);
                if(col.flooded()||col.span())continue;
                boolean clear=true;
                for(int u=-5;u<=5;u+=2)for(int w=-5;w<=5;w+=2){
                    var near=atlas.column(x+u,z+w);
                    if(near.flooded()||Math.abs(near.floor()-col.floor())>1)clear=false;
                }
                if(clear){c.setFoot(x,z,false);return;}
            }
        }
        throw new AssertionError("no dry road");
    }
}
