package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;

/** The public ledger is a projection of the current campaign. No choice applies a value from
 * a client: we reconstruct the offer, including eligibility, before routing a signed reply. */
public final class Council {
    private Council(){}
    public static final int POLICY=1, KINSHIP=4, NEWS=5, HONOUR=6, HOMES=7;
    public static final String[] TABS={"战线",FamilyGrowth.word("policyTab"),"军旅",
        "盟约",FamilyGrowth.word("kinTab"),"消息",FamilyGrowth.word("honourTab"),SideWords.RESIDENT_TAB};
    public static String tabHint(int index){
        return switch(index){
            case POLICY->FamilyGrowth.word("policyHint");
            case KINSHIP->SideWords.BETWEEN_HEAD;
            case HOMES->SideWords.HEARTH_HEAD;
            case HONOUR->FamilyGrowth.word("honourHint");
            default->TABS[index];
        };
    }
    public static String kinArchive(){return FamilyGrowth.word("archiveLabel");}
    public static String sealMenu(){return FamilyGrowth.word("sealMenu");}
    public static String familyPrisoner(){return FamilyGrowth.word("houseTask");}
    /** These ids are part of old campaigns and packets. Navigation is independent
     * of those ids, including links from people, the prison and governor. */
    public static int personalSection(int id){
        if(FamilyGrowth.child(id)>=0)return HOMES;
        return switch(id){
            case FamilyPages.FAMILY,FamilyPages.HOUSE,FamilyPages.CHILDREN,FamilyPages.LETTERS,FamilyPages.QUESTION->HOMES;
            case FamilyPages.REPUTATION,FamilyPages.DEEDS->HONOUR;
            case FamilyPages.SEAL->POLICY;
            default->KINSHIP;
        };
    }
    public record Entry(int id,String title,String status,int faction,boolean hot){}
    public record Sheet(String title,String subtitle,String[] lines,int place,int faction,int speaker,
                        Stories.Option[] options){}
    public static final Stories.Option[] NONE={};
    static final int[] KING={0,3,4,6,8,10,13,14},GENERAL={1,2,5,7,9,11,12,15};
    static final int[] CAPITAL={1,17,8,15,24,30,37,42};
    static final int[] WEST={0,1,4,6},EAST={2,3,5,7};
    static final String[] WAR={"断木之战","锁河之战","冬粮之债","井与鞍"};
    static int front(int side){return switch(side){
        case 0,2->0;case 1,3->1;case 4,5->2;case 6,7->3;default->-1;
    };}
    static int rival(int side){int f=front(side);return f<0?-1:WEST[f]==side?EAST[f]:WEST[f];}
    static int bound(int n){return Math.max(0,Math.min(100,n));}
    static int signed(int n){return Math.max(-100,Math.min(100,n));}
    static String nation(int n){return n<0||n>=FACTIONS.length?"无所属":FACTIONS[n];}
    static boolean here(Campaign c,int site){
        if(site<0||site>=c.sites.size())return false;
        var p=c.sites.get(site);
        return c.here==site||Math.hypot(c.x-p.x,c.y-p.y)<=1.65;
    }
    public static void trust(Campaign c,int hero,int points100){
        if(hero<0||hero>=LORDS.length||points100==0)return;
        var b=c.audience.bonds[hero];
        int delta=Integer.signum(points100)*Math.max(1,(Math.abs(points100)+2)/5);
        b.trust=Math.min(20,Math.max(-10,b.trust+delta));b.revision++;
    }
    static int renown(int fame){return fame<10?0:fame<20?1:fame<40?2:fame<60?3:fame<80?4:5;}
    static int wealthTier(int gold){
        int s=WarCouncil.S;
        return gold<s/10?0:gold<s/2?1:gold<3*s?2:gold<10*s?3:gold<30*s?4:5;
    }
    static String missing(Campaign c,int amount){return c.gold<amount?"尚缺 "+(amount-c.gold)+" 银":"";}
    static int seal(int id,int edition,int action){
        // The action is a stable choice id, never the position among currently visible options.
        return ((id*1009+edition*65537)&0x03ffffff)*32+action;
    }
    static Stories.Option option(int id,int edition,int action,String label,String hint,String blocked){
        return new Stories.Option(label,hint,blocked,seal(id,edition,action));
    }
    public static List<Entry> entries(Campaign c,int section){
        List<Entry> list=new ArrayList<>();
        if(c==null)return list;
        switch(section){
            case 0->{c.fronts.list(c,list);c.compact.frontList(c,list);}
            case 1->{c.relations.gates.list(c,list);c.relations.peace.list(c,list);
                c.compact.decrees.list(c,list);Statecraft.list(c,list);c.household.growth.listSeal(c,c.household,list);}
            case 2->{c.relations.oar.list(c,list);c.roll.list(c,list);}
            case 3->{c.compact.decrees.commons.list(c,list);TreatyBook.list(c,list);}
            case KINSHIP,HOMES->FamilyPages.list(c,list,section==HOMES);
            case NEWS->c.compact.bulletins.list(c,list);
            case HONOUR->FamilyPages.honour(c,list);
        }
        return list;
    }
    public static boolean stateAffairs(Campaign c){
        return c!=null&&(c.fronts.attention(c)||c.compact.attention(c)||CampaignCouncil.of(c).attention(c)||c.relations.oar.attention(c)||FamilyPages.urgent(c)||c.relations.peace.attention(c));
    }
    public static boolean attention(Campaign c){
        return c!=null&&(stateAffairs(c)||c.roll.attention(c));
    }
    public static Sheet page(Campaign c,int id){
        if(c==null||id<100)return null;
        if(id<200)return c.fronts.page(c,id);
        if(id<220)return Statecraft.page(c,id);
        if(id<300)return c.compact.decrees.page(c,id);
        if(id<400)return c.roll.page(c,id);
        if(id<490)return TreatyBook.page(c,id);
        if(id<600)return c.compact.decrees.commons.page(c,id);
        if(id<700)return c.compact.frontPage(c,id);
        if(id<800)return readOnly(c,FamilyPages.page(c,id));
        if(id<816)return Negotiation.page(c,id-Relations.HALL);
        if(id==Oarsman.PAGE)return c.relations.oar.page(c);
        if(id==Relations.GATES)return c.relations.gates.page(c);
        if(id==Relations.FIELD)return c.relations.field.page(c);
        if(id==Relations.RAMPART)return c.relations.wall.page(c);
        if(id>=Relations.DRAFT&&id<Relations.DRAFT+CROWN)return c.relations.peace.page(c,id-Relations.DRAFT);
        if(id>=1000)return c.compact.bulletins.page(c,id);
        return null;
    }
    // P and U must expose the same read-only state as the command handler.
    private static Sheet readOnly(Campaign c,Sheet sheet){
        if(sheet==null||sheet.options().length==0||!c.residing()&&!c.naval.sailing())return sheet;
        String reason=c.residing()?SideWords.CLOSE_HOME:SideWords.CLOSE_WATER;
        var view=sheet.options().clone();
        for(int i=0;i<view.length;i++){
            var o=view[i];
            view[i]=new Stories.Option(o.label(),o.hint(),reason,o.packet());
        }
        return new Sheet(sheet.title(),sheet.subtitle(),sheet.lines(),sheet.place(),sheet.faction(),sheet.speaker(),view);
    }
    static void choose(Campaign c,int id,int packet){
        if(id<100||id>=900||packet<0||c.mission.active())return;
        if((c.encounter>=0)!=(id==Relations.FIELD||id==Relations.RAMPART)||(c.domain.siege>=0)!=(id==Relations.GATES))return;
        Sheet sheet=page(c,id);
        if(sheet==null)return;
        for(Stories.Option o:sheet.options){
            if(o.packet()!=packet)continue;
            if(!o.available()){c.message=o.blocked();return;}
            int action=packet&31;
            if(id<200)c.fronts.choose(c,id,packet);
            else if(id<220)Statecraft.choose(c,id,action);
            else if(id<300)c.compact.decrees.choose(c,id,action);
            else if(id<400)c.roll.choose(c,id,action,o.label());
            else if(id<490)TreatyBook.choose(c,id,action);
            else if(id<600)c.compact.decrees.commons.choose(c,id,action);
            else if(id<700)c.compact.frontChoose(c,id,action);
            else if(id<800)FamilyPages.choose(c,id,action,o.label());
            else if(id<816)Negotiation.choose(c,id-Relations.HALL,action);
            else if(id==Oarsman.PAGE)c.relations.oar.choose(c,action);
            else if(id==Relations.GATES)c.relations.gates.choose(c,action);
            else if(id==Relations.FIELD)c.relations.field.choose(c,action);
            else if(id==Relations.RAMPART)c.relations.wall.choose(c,action);
            else if(id>=Relations.DRAFT&&id<Relations.DRAFT+CROWN)c.relations.peace.choose(c,id-Relations.DRAFT,action);
            return;
        }
    }
}
