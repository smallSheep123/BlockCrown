package cn.blockcrown.sim;

import static cn.blockcrown.sim.NavalText.line;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Campaign.PER_HOUR;

/** Sea encounters have a separate confirmation ticket. No land diplomacy,
 * reputation roll, loot release or contract settlement runs on safe passage. */
public final class NavalCalls {
    private int passes,escorts,refused;
    // The two independent crews are identified by their original fleet slots.
    // Anonymous escorts share neither history nor a purse with these ships.
    private static final int CREWS=NavalTraffic.SHIPS-NavalTraffic.TRADERS;
    private static final int MEMORY=14*Campaign.PER_DAY;
    private int[] daunts=new int[CREWS],dauntedAt=new int[CREWS],dismissed=new int[CREWS];
    private boolean named,second,patched,boarded;
    private int valour=-7;
    // A pending memory starts at first landfall, not at the start of a long
    // crossing. Only survivors present at the battle may answer on shore.
    private int attendees,landed=-1;
    private boolean won,missing;
    private NavalMemory memory;
    NavalMemory memory(){return memory;}
    private int said=-1;
    private String voice="";

    public int passed(){return passes;}
    void quiet(){voice="";said=-1;}
    public boolean refused(Campaign c){return refused>0&&refused==c.mission.serial&&c.naval.engaged(c);}
    public boolean available(Campaign c){
        return c.naval.engaged(c)&&!refused(c)&&c.mission.action!=Naval.PATROL&&c.mission.action!=Naval.PASSAGE;
    }
    public boolean discount(Campaign c){return c.tales.with(1);}
    public int price(Campaign c){return price(c,c.mission.forecast(c));}
    /** General ceiling for voluntary passage, independent of course and encounter rolls. */
    public int maxToll(Campaign c){return price(c,10);}
    private int price(Campaign c,int crew){
        int full=12+3*crew;
        return discount(c)?(full*4+2)/5:full;
    }
    public record Standing(int wins,int valour,int crews,int winch){
        public int total(){return wins+valour+crews+winch;}
    }
    private Standing standing(Campaign c){
        return new Standing(Math.min(2,c.naval.victories()),c.honour.value(c,Honour.VALOUR)>=8?1:0,
            c.naval.fleet.manned(c),c.naval.fleet.bow()?1:0);
    }
    public int nerve(Campaign c){return standing(c).total();}
    private static int crew(Campaign c){
        int slot=c.naval.contact()-NavalTraffic.TRADERS;
        return slot>=0&&slot<CREWS?slot:-1;
    }
    public int previous(Campaign c){return previous(c,c.naval.contact());}
    int previous(Campaign c,int id){
        int i=id-NavalTraffic.TRADERS;
        return i<0||i>=CREWS||c.time-dauntedAt[i]>=MEMORY?0:daunts[i];
    }
    public int need(Campaign c){
        return Math.min(6,uncapped(c));
    }
    private int uncapped(Campaign c){
        var n=c.naval;
        return 3+(n.sailing()&&n.heavyRaider(c)?1:0)+(n.escort()?1:0)+Math.min(2,previous(c));
    }
    public String challenge(Campaign c){
        var n=c.naval;
        int past=previous(c);
        return "本次需 "+need(c)+" 点。起点 3 点"+
            (n.sailing()&&n.heavyRaider(c)?"，重弩船加 1 点":"")+(n.escort()?"，正在护航加 1 点":"")+
            (past>0?"，14 天内喊退过它 "+past+" 次，加 "+Math.min(2,past)+" 点":"")+
            (uncapped(c)>6?"，最多按 6 点算":"")+"。";
    }
    public String memory(Campaign c){
        return crew(c)<0?"没有编号的海寇不记前账":"与它交战后，或距上次喊退满 14 天，次数清零";
    }
    void expire(Campaign c){
        for(int i=0;i<CREWS;i++)if(daunts[i]>0&&c.time-dauntedAt[i]>=MEMORY)daunts[i]=dauntedAt[i]=0;
    }
    /** A quote reserves nothing. Private cargo and the merchant's escrow
     * are never counted as the captain's cash, even on a hired crossing. */
    public record Terms(int price,int remaining,int onDelivery,Standing standing,NavalSalvage.Lot unclaimed){
        public int afterFee(){return onDelivery-price;}
    }
    public Terms terms(Campaign c){
        int due=price(c);
        return new Terms(due,c.gold-due,c.naval.due(),standing(c),c.naval.salvage.taken(c.naval.contact()));
    }
    public boolean canName(Campaign c){return !named&&c.relations.oar.spared();}
    void evaded(Campaign c){
        int slot=crew(c);
        if(slot>=0)dismissed[slot]=4;
    }
    String openingKey(Campaign c){
        int id=c.naval.contact();
        if(refused(c))return previous(c)>0?"识破":"谈崩";
        if(id<0)return c.naval.heavyRaider(c)?"开口无名重弩":"开口无名";
        int slot=crew(c);
        int last=slot>=0?dismissed[slot]:0;
        String kind=Naval.heavyRaider(id)?"重弩":"快艇";
        if(last==4)return "撤后"+kind;
        if(last==2&&previous(c)>0)return "再喊"+kind;
        if(last!=3&&c.naval.traffic.remembers(id))return "再遇"+kind;
        return "开口"+kind;
    }
    public String opening(Campaign c){return line("海寇",openingKey(c));}
    /** Invoked only from the ticket-checked FieldMission.confirmation.
     * Backing out of the choices is local. A failed challenge persists. */
    boolean answer(Campaign c,int choice){
        if(!available(c))return false;
        int silver=0;
        String answer;
        switch(choice){
            case 1->{
                silver=price(c);
                if(c.gold<silver)return false;
                c.gold-=silver;
                c.naval.traffic.toll(c,c.naval.contact(),silver);
                answer="收钱";
            }
            case 2->{
                if(nerve(c)<need(c)){
                    refused=c.mission.serial;
                    c.note("海寇："+opening(c));
                    return false;
                }
                answer=previous(c)>0?"再退走":"退走";
            }
            case 3->{
                if(!canName(c))return false;
                named=true;answer="报名字";
            }
            default->{return false;}
        }
        int i=crew(c);
        if(i>=0){
            if(choice==2){
                daunts[i]=previous(c)+1;
                dauntedAt[i]=c.time;
            }
            dismissed[i]=choice;
        }
        passes++;
        if(c.naval.escort())escorts++;
        say(c,"海寇："+line("海寇",answer));
        c.naval.pass(c,silver,choice);
        return true;
    }

    void say(Campaign c,String text){
        if(text.isEmpty())return;
        voice=text;said=c.time;c.note(text);
    }
    public int spokenAt(){return said;}
    public String speech(Campaign c){
        return said<0||c.time-said>6*PER_HOUR||c.mission.active()?"":voice;
    }
    void signed(Campaign c){
        owner(c,second?"签单二":"签单一");second=!second;
    }
    void owner(Campaign c,String cause){say(c,"船主："+line("船主",cause));}
    void patched(){patched=true;}
    void handed(Campaign c,boolean paid,boolean back,boolean full){
        // A deduction was already explained at the time of the damage.
        if(paid&&full)owner(c,patched?"补修后交货":"全酬交货");
        if(!paid&&back)owner(c,"中途返港");
        // A live charter can reach a full buyer within the six-hour voice
        // window. Its promise at departure is not a payment on arrival.
        if(!paid&&!back)quiet();
        patched=false;
    }
    void returned(Campaign c,int hero){
        // The relationship accrues to the original owner even if an official
        // physically takes delivery while that owner is away.
        if(hero>=0&&!Audience.present(c,hero))hero=-1;
        String name=switch(hero){case -1->"仓吏";case 9->"铎林";case 10->"芙岚";case 11->"安瑟";default->"其他领主";};
        say(c,(hero<0?name:Dominion.LORDS[hero])+"："+line("归还",name));
    }

    void sold(Campaign c,NavalSalvage.Lot lot){
        if(c.here==lot.source()&&c.sites.get(c.here).lord==Dominion.HOLDER){quiet();return;}
        say(c,"仓吏："+line("仓吏",c.here==lot.source()?"原港":"异地")
            .replace("{原港}",c.sites.get(lot.source()).name));
    }
    void unsealed(Campaign c){
        if(present(c,4))say(c,NavalText.speaker(4)+"："+NavalText.onDeck(4,"拆封"));else quiet();
    }
    static boolean present(Campaign c,int id){
        return c.tales.with(id)&&!c.stories.silent(id)&&!c.stories.estranged(id)&&!c.stories.vanished(id);
    }
    /** Take the manifest before operationLoss consumes the field report. */
    static int manifest(Campaign c){
        int mask=0;
        for(int i=0;i<8;i++)if(c.tales.with(i))mask|=1<<i;
        var field=c.roster.deployment();
        if(field!=null){
            for(int id:field.ids()){
                if(id<=0)continue;
                var man=c.roster.get(c,id);
                if(man!=null&&man.member>=0&&man.member<ComradeLook.COUNT&&ComradeLook.present(c,man.member))
                    mask|=1<<(8+man.member);
            }
        }else{
            int[] ships=NavalCrew.deployment(c);
            for(int role=0;role<ships.length;role++)for(int seat=0;seat<ships[role];seat++){
                int peer=ComradeLook.member(c,role,seat);
                if(peer>=0)mask|=1<<(8+peer);
            }
        }
        return mask;
    }
    /** One result, one cohort. No dialogue or rewards are backfilled on load. */
    String battle(Campaign c,boolean victory,boolean joined,int foes,int aboard,int dead,boolean rescued){
        var n=c.naval;
        int slot=crew(c);
        if(slot>=0)daunts[slot]=dauntedAt[slot]=dismissed[slot]=0;
        won=victory;missing=dead>0;attendees=aboard;landed=-1;
        for(int i=0;i<8;i++)if(!present(c,i))attendees&=~(1<<i);
        String leg=c.sites.get(n.origin()).name+" 至 "+c.sites.get(c.mission.site).name;
        if(joined&&!boarded){
            boarded=true;
            c.chronicle.add(c,0,"首次接舷",leg);
        }
        if(!won)return "";
        if(n.victories()==1)c.chronicle.add(c,0,"首次海战获胜",leg);
        c.stories.navalTrust(c);
        String medals="";
        if(n.escort()&&n.transport()>0&&c.day()-valour>=7){
            int before=c.honour.value(c,Honour.VALOUR);
            c.honour.mark(c,Honour.VALOUR,1,"护航获胜");
            valour=c.day();
            if(c.honour.value(c,Honour.VALOUR)>before)medals="，护航获胜，勇武增加 1 点";
        }
        if(joined){
            int taken=c.company.capture(c,foes-(rescued?1:0),-1,-1,"海寇");
            if(taken>0)medals+="，俘虏 "+taken+" 人";
        }
        return medals;
    }
    void remember(Campaign c,int aboard,int outcome,boolean joined,int damage,
                  boolean fled,boolean timeout,boolean verified,boolean aimed,boolean hit,
                  NavalSalvage.Lot gained,int lost,int dead){
        memory=new NavalMemory(c,memory,aboard,outcome,joined,damage,fled,timeout,
            verified,aimed,hit,gained,lost,dead);
    }
    void land(Campaign c){
        if(landed<0&&(memory!=null||attendees!=0)){
            landed=c.time;
            if(memory!=null)memory.dock(c.naval.moored());
        }
        c.relations.oar.land(c);
    }
    public Courtesy.Reply greeting(Campaign c,int companion,int peer){
        if(landed<0||c.time-landed>=2*PER_DAY||c.naval.sailing()||c.mission.active()||c.encounter>=0)return null;
        if(companion>=0){
            if(companion>=8||!present(c,companion))return null;
        }else if(peer<0||peer>=ComradeLook.COUNT||!ComradeLook.present(c,peer))return null;
        int seat=companion>=0?companion:8+peer,bit=1<<seat;
        if(memory==null||(attendees&bit)==0)return null;
        int variant=memory.column(seat,won);
        if(variant<0)return null;
        String reply=NavalText.ashore(seat,variant);
        attendees&=~bit;
        return new Courtesy.Reply(Motion.GREET,reply);
    }
    boolean valid(Campaign c,int delivered){
        var n=c.naval;
        if(daunts==null||dauntedAt==null||dismissed==null||daunts.length!=CREWS||
            dauntedAt.length!=CREWS||dismissed.length!=CREWS)return false;
        long minimum=0;
        for(int i=0;i<CREWS;i++){
            if(daunts[i]<0||daunts[i]>passes||dauntedAt[i]<0||dauntedAt[i]>c.time||
                (daunts[i]==0)!=(dauntedAt[i]==0)||dismissed[i]<0||dismissed[i]>4||
                daunts[i]>0&&dismissed[i]==0||dismissed[i]==3&&!named)return false;
            minimum+=daunts[i];
            if(dismissed[i]==1||dismissed[i]==3||dismissed[i]==2&&daunts[i]==0)minimum++;
        }
        if(minimum>passes)return false;
        if(memory!=null&&!memory.valid(c,attendees,landed,won,missing))return false;
        return passes>=0&&escorts>=0&&escorts<=passes&&(long)passes+n.victories()+n.defeats()<=n.trips()&&
            (long)delivered<=n.victories()+(long)escorts&&refused>=0&&refused<=c.mission.serial&&
            (!named||passes>0)&&(!patched||n.escort())&&valour>=-7&&valour<=c.day()&&
            (attendees&~0x7ff)==0&&landed>=-1&&landed<=c.time&&(landed>=0||attendees==0||n.sailing())&&
            said>=-1&&said<=c.time&&voice!=null&&voice.length()<=128&&(said<0)==voice.isEmpty();
    }
}
