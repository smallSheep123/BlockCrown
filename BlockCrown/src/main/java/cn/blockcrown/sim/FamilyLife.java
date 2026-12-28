package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Household.*;

/** Day boundaries, ownership changes and one-time family events. No passive scene changes the old chapters. */
final class FamilyLife {
    private FamilyLife(){}
    static int actualSide(Campaign c,int i){
        var p=lord(c,PARENT[i]);
        return p==null?power(c,i):p.faction;
    }
    /** The figures disclosed after mutual consent come from the exact
     * integer contributions used to decide the parent's response. */
    record Regard(int trust,int fame,int honour,int rank,int wealth,int country,
                  boolean local,int suspicion,int allegiance){
        int total(){return trust+fame+honour+rank+wealth+country-suspicion+allegiance;}
        private String reason(String title,int n){return BookRows.line(title,(n>0?"+"+n:n<0?"−"+(-n):"0")+" 点");}
        String[] reasons(int i){
            return new String[]{
                "以下各项计入家长态度",
                reason("交情（"+(trust/3)+" × 3）",trust),
                reason("声望（每 4 点）",fame),
                reason(Honour.VALUES[FAMILY[i]],honour),
                reason("军阶（每阶 3 点）",rank),
                reason("财力",wealth),
                reason("归附",allegiance),
                reason(local?"本国声誉":"两国关系",country),
                reason("猜忌",-suspicion)
            };
        }
    }
    static int familyScore(Campaign c,int i){return regard(c,i).total();}
    static Regard regard(Campaign c,int i){
        int parent=PARENT[i],realm=actualSide(c,i),ours=c.career.realm;
        boolean inherited=c.compact.decrees.route==4&&c.compact.decrees.inherited==i;
        boolean local=ours==realm||ours==FREE;
        int country=0,suspicion=0;
        if(realm>=0&&realm<CROWN){
            country=local?Math.max(-10,Math.min(10,c.compact.standing[realm]/10)):c.war.relation(ours,realm)/10;
            suspicion=c.compact.suspicion[realm]/5;
        }
        return new Regard(3*c.audience.bonds[parent].trust,c.renown/4,c.honour.value(c,FAMILY[i]),
            c.career.rank*3,wealthTier(c.gold)*2,country,local,suspicion,realm==CROWN||inherited?6:0);
    }
    static int parentSite(Campaign c,int i){
        var h=c.household;int p=PARENT[i];
        if(noParent(c,i))return -1;
        if(h.kinship==i+1&&h.married(i)&&h.separated==0&&!inOffice(c,i)&&!parentHeld(c,i)){
            int place=h.table.kinSite;
            if(owned(c,place)&&!c.compact.decrees.autonomous(place))return place;
            int replacement=FamilyTable.home(c,h);
            if(replacement>=0)return replacement;
        }
        if(c.compact.absent(c,p)){
            int at=SEATS[p];
            return c.sites.get(at).faction==power(c,i)&&safe(c,at)?at:h.base(c,i);
        }
        var host=lord(c,p);
        if(host!=null&&host.faction==AMBER)return AMBER_GATE;
        if(host!=null&&host.count>0&&Audience.close(c,host))return c.here;
        return SEATS[p];
    }
    static boolean mustVisit(Campaign c,int i){
        int p=PARENT[i],state=c.compact.detained(p);
        return c.compact.absent(c,p)&&(state==Compact.RETIRED||state==Compact.HOUSE);
    }
    static boolean face(Campaign c,int i){
        if(noParent(c,i))return false;
        var host=lord(c,PARENT[i]);
        if(host!=null&&!c.compact.absent(c,PARENT[i])&&Audience.close(c,host))return true;
        boolean family=c.household.kinship==i+1&&c.household.married(i)&&c.household.separated==0&&!inOffice(c,i);
        return c.here>=0&&c.here==parentSite(c,i)&&accessible(c,c.here)&&
            (family||c.compact.absent(c,PARENT[i])||host!=null&&host.faction==AMBER);
    }
    static boolean eligible(Campaign c){return c.here>=0&&accessible(c,c.here)&&c.domain.siege<0&&c.encounter<0;}
    static void pass(Campaign c,int side,int until){
        if(side>=0&&side<=CROWN)c.compact.decrees.pass[side]=Math.max(c.compact.decrees.pass[side],until);
    }
    static void response(Campaign c,int i){
        Household h=c.household;var a=h.people[i];
        if(mustVisit(c,i)&&!face(c,i))return;
        int v=familyScore(c,i);
        a.replyDay=c.day();
        if(noParent(c,i)){a.reply=NO_REPLY;c.message="已送信给"+LORDS[PARENT[i]]+ "，第 "+(a.replyDay+28)+" 日再议";return;}
        a.reply=v>=50?BLESSING:v>=25?TERMS:OPPOSED;
        h.reply(c,i,a.reply==BLESSING?"approve":a.reply==TERMS?"doubt":"object",1);
    }
    static void setVenue(Campaign c,Household h,int site){
        WeddingPlans.rememberInvitation(h);
        h.wedding=site;h.realm=c.sites.get(site).faction;h.ceremonyShifted=false;h.travelFlags=h.guestMask=0;
    }
    static void promise(Campaign c,int i,int location){
        Household h=c.household;var a=h.people[i];a.state=BETROTHED;
        h.plans.openDate=false;h.pledged=c.day();h.due=c.day()+14;h.missed=0;
        setVenue(c,h,location);h.say(c,i,"promise");
        c.chronicle.reply(c,0,"与"+name(i)+"定亲","第 "+h.due+" 日在"+Folio.site(c,location)+"成婚。",FamilyWords.get(i,"promise"));
    }
    static int guests(Campaign c,Household h){
        if(!site(h.wedding))return 0;
        int count=0,guests=0;
        for(int hero=0;hero<16&&count<6;hero++){
            var host=lord(c,hero);
            if(c.audience.bonds[hero].trust<6||c.compact.absent(c,hero)||host==null||host.count<=0||
                c.domain.hostile(h.realm,host.faction)||host.camp>=0||host.faction==AMBER)continue;
            guests|=1<<hero;count++;
        }
        return guests;
    }
    static void invite(Campaign c,Household h){
        WeddingPlans.rememberInvitation(h);
        h.guestMask=h.travelFlags=0;
        if(h.openDate()||h.waiting!=720||!WeddingPlans.canHost(c,h)||c.day()<h.due-3)return;
        h.guestMask=guests(c,h);
        WeddingPlans.rememberInvitation(h);
        for(int hero=0;hero<16;hero++)if((h.guestMask&(1<<hero))!=0)
            h.travelFlags|=1<<lord(c,hero).faction;
    }
    static boolean disrupted(Campaign c,Household h){
        return lostVenue(c,h)||c.domain.hostile(c.career.realm,h.realm)&&!c.compact.decrees.directPass(h.realm,c.day());
    }
    // A wedding invitation may admit travellers to a guest realm, but may
    // never override a blockade of the ceremony site itself.
    static boolean lostVenue(Campaign c,Household h){
        return !safe(c,h.wedding)||c.sites.get(h.wedding).faction!=h.realm;
    }
    static void dismiss(Campaign c,Household h,boolean missed){
        int i=h.pair;
        h.reply(c,i,missed?FamilyWords.missed(i):"leave",missed?2:0);
        c.honour.mark(c,Honour.WORD,-5,missed?"两度误期":"主动退婚");
        if(!missed)trust(c,PARENT[i],-30);
        h.detach(c,CLOSED);
    }
    static boolean invitedFriend(Campaign c,Household h,int i){
        if(!site(h.wedding)||!known(h.pair)||h.people[h.pair].reply==PRIVATE||
            !h.people[i].friend()||h.people[i].met==0||c.domain.hostile(h.realm,power(c,i)))return false;
        int place=h.base(c,i);
        return site(place)&&safe(c,place);
    }
    static String closeFriends(Campaign c,Household h){
        StringBuilder list=new StringBuilder();
        for(int i=0;i<8;i++)if(h.married()?h.weddingGuest(c,i):invitedFriend(c,h,i)){
            if(!list.isEmpty())list.append("、");
            list.append(name(i));
        }
        return list.toString();
    }
    static String weddingParty(Campaign c,Household h){
        var witnesses=new java.util.StringJoiner("、");
        String[] names={"阿粟","石满","小杵"},role={"掌勺","挡酒","写婚书"};
        for(int i=0;i<3;i++){
            if(ComradeLook.present(c,i))witnesses.add(names[i]+role[i]);
            else{
                if(i==0)witnesses.add("伙夫掌勺");
                if(c.roll.status(i)==4)witnesses.add("为"+names[i]+"留了空座");
            }
        }
        var b=new StringBuilder(BookRows.line("见证人",witnesses.toString()));
        if(c.tales.seats()>0)b.append("\n").append(BookRows.line("旅伴",c.tales.names()));
        if(h.redThread(c))b.append("\n礼服由桑禾缝制。");
        String guests=closeFriends(c,h);
        if(!guests.isBlank())b.append("\n").append(BookRows.line("朋友",guests));
        if(h.waiting==720&&h.guestMask!=0){
            var visitor=new java.util.StringJoiner("、");
            for(int k=0;k<16;k++)if((h.guestMask&(1<<k))!=0)visitor.add(LORDS[k]);
            b.append("\n").append(BookRows.line("来宾",visitor.toString()));
        }
        return b.toString();
    }
    static void marry(Campaign c,Household h,int cost){
        int i=h.pair,today=c.day();var a=h.people[i];
        boolean publicVows=a.reply==BLESSING||a.reply==CONDITION;
        // Settle only at the ceremony. There is no borrowed dowry to spend on the wedding or duplicate on a reload.
        int dowry=a.reply==BLESSING?240:0;
        if(cost==720)invite(c,h);
        c.gold=c.gold-cost+dowry;
        int homeland=power(c,i),ours=c.career.realm;
        if(publicVows){
            trust(c,PARENT[i],10);
            if(WarCouncil.pair(ours,homeland))c.war.relate(ours,homeland,10);
        }else if(a.reply==PRIVATE)trust(c,PARENT[i],-20);
        if(c.domain.hostile(ours,homeland)&&ours>=0&&ours<=CROWN)
            c.compact.suspicion[ours]=bound(c.compact.suspicion[ours]+10);
        h.affinity=(publicVows?14:13)+(cost==60?2:0)-(WeddingPlans.late(c,h)?2:0);
        if(cost==240){c.compact.localAid(c,h.wedding,8);c.morale=bound(c.morale+5);}
        if(cost==720){
            c.gainRenown(3);
            for(int k=0;k<16;k++)if((h.guestMask&(1<<k))!=0)trust(c,k,5);
        }
        h.partyMask=0;
        if(cost>0)for(int who=0;who<COUNT;who++)if(invitedFriend(c,h,who))h.partyMask|=1<<who;
        h.visitors=h.guestMask;h.marriage=h.lastVisit=h.lastLetter=today;h.plan=WORK;h.land=-1;
        h.ceremonyShifted=false;
        if(cost==0){h.due=today;h.waiting=h.travelFlags=h.guestMask=h.visitors=0;}
        h.plans.married();
        h.letterDue=c.compact.congress.ending.world()!=0;
        h.hadThrone=false;h.lastStay=-50;h.move=0;h.separated=0;h.reported=h.flags=0;
        h.held=h.homecoming=-1;h.affinity=clamp(h.affinity);
        boolean alias=c.roll.falseName();if(alias)c.renown=Math.max(0,c.renown-2);c.roll.signName();a.state=MARRIED;
        h.say(c,i,"signed");
        String memory=cost==0?WeddingPlans.signed(c,h,dowry,alias):"在"+Folio.site(c,h.wedding)+"办了婚礼，席面花了 "+cost+" 银"+(dowry>0?"，嫁妆 "+dowry+" 银":"")+"。"+
            (alias?"已恢复本名。":"")+"\n"+weddingParty(c,h);
        c.chronicle.reply(c,0,"与"+name(i)+"成婚",memory,FamilyWords.get(i,"signed"));
        String family=FamilyPages.weddingLine(h);
        h.remember(c,i,"婚礼",family.isBlank()?memory:RanksTalk.plus(memory,family));
        c.message="你和"+name(i)+"在"+Folio.site(c,h.wedding)+"成婚了。";
        h.inWar=false;
        situation(c,h);
    }
    static void calendar(Campaign c,Household h){
        if(!h.betrothed()||h.openDate())return;
        WeddingPlans.rememberInvitation(h);
        if(disrupted(c,h)){
            h.guestMask=h.travelFlags=0;
            if(!h.ceremonyShifted){h.ceremonyShifted=true;h.version++;c.note("婚礼地点有变，可改期或另择地点。");}
            return;
        }
        if(h.ceremonyShifted){h.due=Math.max(c.day()+3,h.due);h.ceremonyShifted=false;h.version++;}
        if(c.career.wounds>0&&c.day()+c.career.wounds>=h.due){
            h.guestMask=h.travelFlags=0;
            h.due=c.day()+c.career.wounds+1;h.version++;
        }
        if(h.waiting==720&&c.day()>=h.due-3)invite(c,h);
        if(c.day()>h.due+7){
            h.version++;
            if(h.missed==0){
                h.missed++;h.guestMask=h.travelFlags=0;h.due=c.day()+14;h.people[h.pair].change(-4);
                c.note("误了婚期，改到第 "+h.due+" 日，情分减少 4 点。");
            }else dismiss(c,h,true);
        }else if(c.day()==h.due){c.paused=true;c.note("今日在"+Folio.site(c,h.wedding)+"成婚。");}
    }
    static void move(Campaign c,Household h,int plan){
        h.plan=plan;h.land=plan==ESTATE?c.here:-1;h.move=c.day()+14;
        h.plans.residencePending=false;h.plans.shelter=-1;h.plans.domestic=false;
        h.people[h.pair].home=-1;
        if(plan==WORK)h.lastVisit=c.day();
        h.reply(c,h.pair,plan==ESTATE?"settle":plan==FOLLOW?"road":"work",h.present(c,h.pair)?0:2);
    }
    private static void manage(Campaign c,Household h){
        if(!h.active()||h.plan!=ESTATE||!site(h.land))return;
        int id=h.land;var s=c.sites.get(id);
        if(s.lord!=HOLDER){lost(c,id);return;}
        if(!safe(c,id))return;
        switch(h.pair){
            case 0->{if(c.day()%7==0)c.war.allegiance(id,2);}
            case 2->{if(s.prosperity<80)s.prosperity++;}
            case 3->{if(s.town)s.wall=bound(s.wall+2);}
            case 4->s.stock[0]+=Math.min(3,s.space(0));
            case 6->s.stock[1]+=Math.min(2,s.space(1));
            case 7->{if(c.day()%7==0)s.recruits=Math.min(s.town?6:9,s.recruits+2);}
        }
    }
    static void lost(Campaign c,int site){
        var h=c.household;
        if(!h.married()||h.plan!=ESTATE||site!=h.land||h.held>=0)return;
        boolean stayed=h.table.staying(site);
        h.table.lost(site);
        if(h.homecoming>=0){h.plans.residencePending=true;h.land=-1;h.plan=WORK;h.move=0;h.version++;return;}
        var src=c.sites.get(site);
        int to=stayed?-1:FamilyTable.escape(c,site);
        h.plans.residencePending=true;h.land=-1;h.plan=WORK;h.version++;
        if(to<0){h.held=site;h.bail=c.day()+28;c.note(name(h.pair)+"被扣留在"+src.name+"，可赎回或换俘。");}
        else{h.people[h.pair].home=to;c.note(name(h.pair)+"撤到"+Folio.site(c,to));}
    }
    static void release(Campaign c,Household h){
        h.held=-1;h.bail=0;h.move=0;h.version++;h.reply(c,h.pair,"return",2);
    }
    static boolean truceNeeded(Campaign c,int i){
        return i==6&&c.domain.hostile(power(c,6),power(c,7));
    }
    static boolean available(Campaign c,int i){
        var h=c.household;var a=h.people[i];
        if(a.wish!=0||a.closed())return false;
        return a.friend()?a.friendReady(c):
            h.married(i)&&h.active()&&c.day()>=h.marriage+(h.plan==WORK?14:28);
    }
    static void award(Campaign c,int i){
        int side=power(c,i);boolean alive=c.domain.lands(c,side)>0;
        switch(i){
            case 0->{
                c.compact.localAid(c,1,8);
                if(alive)c.war.nations[side].discord=bound(c.war.nations[side].discord-5);
            }
            case 1->{for(int k:new int[]{4,23}){var s=c.sites.get(k);s.prosperity=bound(s.prosperity+8);}}
            case 2->{
                c.compact.localAid(c,16,8);
                if(alive&&c.war.nations[side].ruler==PARENT[i]&&!c.compact.absent(c,PARENT[i]))
                    c.war.nations[side].authority=bound(c.war.nations[side].authority+5);
            }
            case 3->{/* permanent infantry discount is derived from this receipt */}
            case 4->{for(int k:new int[]{29,27,28})c.compact.localAid(c,k,8);}
            case 5->{for(int k:new int[]{31,33,32})c.compact.localAid(c,k,5);}
            case 6->{
                int other=power(c,7);
                if(alive&&c.domain.lands(c,other)>0&&!c.compact.allied(side,other))c.war.relate(side,other,10);
            }
            case 7->{
                if(alive)c.war.nations[side].discord=bound(c.war.nations[side].discord-10);
                for(int k:new int[]{46,47})c.compact.localAid(c,k,5);
            }
        }
    }

    /** Losing a title does not retire its holder. Follow the actual party
     * across a transfer of allegiance, not the flag on the original capital. */
    static boolean inOffice(Campaign c,int i){
        if(!known(i)||c.compact.absent(c,PARENT[i]))return false;
        var p=lord(c,PARENT[i]);
        return p!=null&&p.count>0||c.domain.lands(c,actualSide(c,i))>0;
    }
    static boolean displaced(Campaign c,int i){
        if(!known(i)||c.compact.decrees.usurped(PARENT[i]))return false;
        if(c.compact.absent(c,PARENT[i]))return true;
        int side=actualSide(c,i);
        return side!=CROWN&&c.domain.lands(c,side)==0;
    }
    static String welcomeBlock(Campaign c,Household h,int i){
        if(parentHeld(c,i))return "人还没脱身";
        if(inOffice(c,i))return (i==2||i==4?"她":"他")+"身边还有残部";
        return FamilyTable.home(c,h)>=0?"":c.domain.held(c)==0?"需要封地":"需要安全的封地";
    }
    static void situation(Campaign c,Household h){
        if(!h.married())return;
        int i=h.pair,ours=c.career.realm,theirs=power(c,i);
        boolean war=c.domain.hostile(ours,theirs)&&actualSide(c,i)!=ours;
        if(war&&!h.inWar){h.inWar=true;h.flags|=FLAG;h.version++;}
        if(!war&&h.inWar){
            boolean back=h.homecoming>=0;
            h.inWar=false;h.flags&=~FLAG;h.homecoming=-1;h.version++;
            if(back)h.reply(c,i,"peaceback",2);
        }
        boolean loss=displaced(c,i);
        if(c.compact.decrees.usurped(PARENT[i])){h.flags&=~KIN;h.reported|=KIN;}
        if(loss&&(h.flags&KIN)==0&&(h.reported&KIN)==0){
            h.flags|=KIN;h.version++;
        }
        h.displaced=loss;
        if(!loss&&(h.flags&KIN)!=0){h.flags&=~KIN;h.version++;}
        if(!h.hadThrone&&c.career.rank==7){
            h.hadThrone=true;h.flags|=CROWNED;h.version++;
        }
        if(h.plan==ESTATE&&h.land>=0&&c.sites.get(h.land).lord!=HOLDER)lost(c,h.land);
        h.table.observe(c,h);
    }
    static boolean parentHeld(Campaign c,int i){
        return noParent(c,i)||c.compact.absent(c,PARENT[i])&&c.compact.detained(PARENT[i])==Compact.HOUSE;
    }
    static String kinKey(Campaign c,int i){
        var court=c.compact.decrees;
        if(parentHeld(c,i)||court.usurped(PARENT[i])||c.domain.lands(c,power(c,i))==0)return "kin";
        boolean abdicated=court.route==4&&court.inherited==i;
        return switch(i){
            case 0,7->"kinrest";
            case 3->c.compact.detained(7)==Compact.RETIRED||abdicated?"kinrest":"kin";
            case 4->abdicated?"kinrest":"kin";
            default->"kin";
        };
    }
    static void politics(Campaign c,Household h,int event,int action,String chosen){
        String original=FamilyWords.at(c,h.pair,event==FLAG?"flag":event==KIN?kinKey(c,h.pair):"crown");
        int i=h.pair,home=power(c,i),ours=c.career.realm;
        boolean local=h.present(c,i);
        String key=(event==FLAG?"flag":event==KIN?"kin":"crown")+(char)('A'+action-1);
        int change=0;
        switch(event){
            case FLAG->{
                if(action==1){h.homecoming=c.day();change=-1;}
                if(action==2){change=1;if(ours>=0&&ours<=CROWN)c.compact.suspicion[ours]=bound(c.compact.suspicion[ours]+5);}
                if(action==3){
                    if(WarCouncil.side(home))c.relations.familyVoice[home]=c.day()+28;
                    c.message="已托人转交停战提案，求和倾向增加 10 点。";
                }
            }
            case KIN->{
                if(action==1){
                    if(!welcomeBlock(c,h,i).isEmpty())return;
                    change=2;trust(c,PARENT[i],20);h.kinship=i+1;
                    h.table.welcome(c,h,i);
                    if(ours>=0&&ours<=CROWN)c.compact.suspicion[ours]=bound(c.compact.suspicion[ours]+10);
                }else if(action==2){c.gold-=120;change=1;}
                else change=-3;
            }
            case CROWNED->{
                h.table.crownChoice=action;
                if(action==1){h.counsellor=true;c.war.nations[CROWN].discord=bound(c.war.nations[CROWN].discord-5);change=1;}
                else if(action==2)change=2;
                else{c.war.nations[CROWN].authority=bound(c.war.nations[CROWN].authority+5);change=-4;}
            }
        }
        // A specific reply replaces the stock separation notice. Keep the
        // full separation interval and its effects even if she leaves now.
        if(change!=0)h.change(c,change,false);
        h.flags&=~event;h.reported|=event;
        h.pose(c,i,key,local?0:2);
        String reply=name(i)+(local?"":"的信")+"：“"+FamilyWords.get(i,key)+"”";
        h.remember(c,i,event==FLAG?"两边的旗":event==KIN?"娘家来人":"戴冠以后",
            original+"\n你选了「"+chosen+"」\n"+reply+
                (event==KIN&&action==1?"\n"+FamilyTable.words(c,i,8,"elderin",h.table.kinSite,-1):""));
    }
    static void reconcile(Campaign c,Household h){
        if(FamilyWishes.ships(h,h.pair))h.people[h.pair].boatsBack=true;
        h.separated=h.apartUntil=h.stay=h.nearDays=0;
        h.affinity=Math.max(8,h.affinity);h.plan=WORK;h.move=0;h.land=-1;
        boolean voluntary=h.plans.trial;h.plans.trial=false;
        h.plans.residencePending=true;h.plans.shelter=-1;h.plans.domestic=false;
        h.reply(c,h.pair,voluntary?"trialBack":"back",h.present(c,h.pair)?0:2);
    }
    static void part(Campaign c,Household h){
        int i=h.pair;String key=h.plans.trial?"trialPart":"part";
        h.reply(c,i,key,h.present(c,i)?0:2);
        trust(c,PARENT[i],-20);h.reconsider=c.day()+YEAR;h.detach(c,FORMER);
        c.chronicle.add(c,0,"与"+name(i)+"和离",FamilyWords.get(i,key));
    }
    static boolean owned(Campaign c,int where){
        return site(where)&&c.sites.get(where).lord==HOLDER&&accessible(c,where);
    }
    static void residence(Campaign c,Household h){
        int n=h.estateLevel;
        if(n<0||n>2)return;
        c.gold-=SILVER[n];c.cargo[2]-=LOGS[n];if(n==2)c.cargo[5]-=4;
        h.estateLevel++;h.house=c.here;
        h.remember(c,h.pair,"家宅","已在"+Folio.site(c,h.house)+"置办"+ROOMS[n+1]+"。");
    }
    static void day(Campaign c,Household h){
        calendar(c,h);
        
        TownHouse.reconcileTitle(c,h);
        SingleAdoption.day(c,h);
        if(!h.married())return;
        int i=h.pair;
        if(h.held>=0&&c.day()>=h.bail)release(c,h);
        if(h.letterDue&&c.day()>h.marriage&&h.active()){
            h.letterDue=false;h.version++;
            h.reply(c,i,"post",2);
            c.chronicle.add(c,0,name(i)+"的家书",FamilyWords.get(i,"post"));
        }
        manage(c,h);
        if(h.active()){
            if(h.present(c,i)){h.nearDays++;h.lastVisit=c.day();}
            if((c.day()-h.marriage)%7==0){
                if(h.nearDays>=3&&h.affinity<16)h.change(c,1);
                h.nearDays=0;
            }
            if(h.plan!=WORK&&c.day()-Math.max(h.lastVisit,h.lastLetter)>=28){
                h.change(c,h.table.elder(c,h)?-1:-2);h.lastVisit=c.day();
            }
        }
        if(h.expect>0){
            h.plans.rest(c,h);
            int at=h.place(c,i);
            if(c.day()>=h.arrival&&safe(c,at)&&h.held<0){
                int child=h.issue++;boolean adopt=h.expect==2;
                var k=h.growth.children[child];k.adoptedAt=h.plans.adoptedAt;
                int age=adopt?(k.adoptedAt==0?6:k.adoptedAt):0;
                h.births[child]=c.day()-YEAR*age;
                h.mother[child]=i;h.steps[child]=age>6?4:adopt?3:0;
                if(adopt)h.adoptions|=1<<child;
                h.growth.arrived(c,h,child);
                boolean local=h.present(c,i);
                h.expect=h.arrival=0;h.plans.done();h.version++;
                if(adopt)c.honour.mark(c,Honour.CARE,1,"收养遗孤");
                if(age>6){
                    String pupil=h.growth.title(c,h,child);
                    String title=SideWords.ADOPT_TITLE.replace(FamilyText.CHILD,pupil);
                    String words=(age==10?SideWords.ADOPT_REPLY_TEN:SideWords.ADOPT_REPLY_FOURTEEN).replace(FamilyText.CHILD,pupil);
                    h.remember(c,i,title,words);
                    c.chronicle.add(c,0,title,words);
                    return;
                }
                String key=FamilyWords.spokenOrLetter(i,adopt?"adopt":"birth",local);
                h.reply(c,i,key,local?0:2);
                c.chronicle.add(c,0,adopt?"接孩子回家":"孩子降生",FamilyWords.get(i,key));
            }
        }
    }
    private static final int[] AGES={28,YEAR,2*YEAR,6*YEAR};
    // The window determines which conversation makes sense today. Only an
    // actual reply writes to the record. Waiting never marks a choice made.
    static int milestone(Campaign c,Household h,int n){
        if(n<0||n>=h.issue||h.married()&&h.marriage==c.day())return -1;
        int days=c.day()-h.births[n];
        if((h.adoptions&(1<<n))!=0)days-=7;
        for(int step=AGES.length-1;step>=h.steps[n];step--){
            int since=days-AGES[step];
            if(since>=0)return since<28?step:-1;
        }
        return -1;
    }
    static int milestone(Campaign c,Household h){
        for(int index=0;index<h.issue;index++){
            int n=FamilyGrowth.byAge(h,index);
            if(milestone(c,h,n)>=0)return n;
        }
        return -1;
    }
}
