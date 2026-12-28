package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Negotiation.*;
import static cn.blockcrown.sim.Relations.*;

/** Development campaign fixtures. Only the initial situation is staged.
 * The GUI and the standalone check both exercise Council tickets and use
 * these same receipts. No bespoke lines, modified assets or invented actors. */
public final class ParleyStage {
    private ParleyStage(){}
    /** Expose the same trade check used by market caravans, including the
     * precise expiry, without opening or renewing a treaty from the test. */
    public static boolean trading(Campaign c,int side){
        return c.war.trading(c,CROWN,side);
    }
    public static void oarsmanDays(Campaign c,int days){
        for(int i=0;i<days;i++){
            c.time+=PER_DAY;c.relations.oar.day(c);
        }
    }
    public enum Scene {
        AMENDS(1),LOANS(0),BROKEN(0),REFUSED(4),COURIER(4),REBUFF(4),OATH(1),FIFTH(5),
        BAND(-1),WATCH(-1),DEFIANCE(-1),PEER(4),EXCHANGE(4),STRONG(-1),WEAK(-1);
        public final int hero;
        Scene(int hero){this.hero=hero;}
        public boolean gates(){return this==STRONG||this==WEAK;}
        public boolean field(){return this==BAND||this==WATCH||this==DEFIANCE||this==PEER||this==EXCHANGE;}
        public boolean distant(){return this==REFUSED||this==COURIER||this==REBUFF;}
        public int page(){return gates()?GATES:field()?FIELD:HALL+hero;}
    }
    private static void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    public static Stories.Option option(Campaign c,Scene s,int code){
        var sheet=Council.page(c,s.page());
        require(sheet!=null,"no page "+s);
        return Arrays.stream(sheet.options()).filter(o->(o.packet()&31)==code).findFirst().orElseThrow(
            ()->new AssertionError(s+" no action "+code+" in "+Arrays.toString(sheet.options())));
    }
    private static void reach(Campaign c,int site){
        var p=Realm.PLACES[site];c.setFoot(p.bx(),p.bz(),true);
        require(c.here==site,"did not reach "+site);
    }
    private static void meet(Campaign c,Party p){
        p.x=c.x;p.y=c.y;p.path.clear();p.destination=-1;p.camp=-1;
        require(p.count>0&&!p.expedition,"inactive party "+p.name);
    }
    private static void realm(Campaign c,boolean king){
        c.career.rank=king?7:4;c.career.realm=king?CROWN:0;c.career.patron=king?-1:1;
        c.gear.color=c.career.realm;
    }
    public static void arrange(Campaign c,Scene s){
        require(c.seed==143748L&&c.battles==0&&c.paused&&c.encounter<0&&!c.mission.active(),"not the opening");
        c.time=9*PER_DAY+60;c.renown=40;c.gold=800;
        boolean king=s.gates()||s==Scene.OATH||s==Scene.FIFTH;
        realm(c,king);reach(c,0);
        if(s.gates()){
            Site site=c.sites.get(0);
            c.domain.war(CROWN,site.faction,true);
            c.domain.siege=0;c.domain.marshal=-1;
            c.domain.invested=c.time-(s==Scene.WEAK?7:1)*PER_DAY;
            site.watch=new int[]{s==Scene.WEAK?1:14,0,0,0};
            site.wall=s==Scene.WEAK?27:90;site.stock[0]=s==Scene.WEAK?0:40;
            require((c.relations.gates.score(c,0)+10>=50)==(s==Scene.WEAK),"siege numbers");
        }else if(s.field()){
            Party p=s.hero>=0?lord(c,s.hero):c.parties.stream().filter(q->
                q.kind==(s==Scene.WATCH?2:1)&&q.count>0&&!q.expedition&&
                (s!=Scene.WATCH||q.faction==2&&!c.compact.estates.deputy(c,q))).findFirst().orElseThrow();
            if(s.hero>=0){
                c.audience.bonds[s.hero].trust=10;
                var prisoners=c.company.parole;
                prisoners.append(c,3,0,(p.faction+1)%8,"战后收俘",false);
                c.company.prisoners=3;
                if(s==Scene.EXCHANGE){
                    c.roster.recruit(c,0,8-c.count(),0,"招募");
                    prisoners.append(c,1,-1,-1,"旧册未记",true);
                    prisoners.append(c,2,8,p.faction,"战后收俘",false);
                    c.company.prisoners+=3;
                }
                require(c.company.prisoners<=c.company.escort(c)&&prisoners.valid(c),"overfilled escort");
            }
            else p.count=s==Scene.DEFIANCE?24:11;
            meet(c,p);
            c.intercept(c.parties.indexOf(p));
            require(c.relations.mayParley(c)&&c.defence()<0&&!FieldParley.prevails(c,p),"encounter "+s);
        }else{
            Party p=lord(c,s.hero);
            if(s.distant()){
                require(c.domain.hostile(c.career.realm,p.faction),"not at war");
                c.audience.bonds[s.hero].trust=s==Scene.REBUFF?0:20;
                c.renown=s==Scene.REBUFF?20:120;
                if(s!=Scene.REFUSED){
                    for(int i=0;i<c.sites.size();i++){
                        if(!c.sites.get(i).town)continue;
                        reach(c,i);if(neutral(c,p))break;
                    }
                    require(channel(c,p)==ENEMY,"no neutral post");
                    if(s==Scene.COURIER)require(score(c,p,PASS,FRIEND,ENEMY)>=50,"pass too weak");
                    else require(score(c,p,PASS,GAIN,ENEMY)<35,"refusal too strong");
                }else require(channel(c,p)==0,"friendly post");
            }else{
                meet(c,p);
                if(s==Scene.AMENDS)c.audience.bonds[s.hero].trust=-7;
                else if(king){
                    c.sites.get(0).faction=CROWN;c.sites.get(0).lord=HOLDER;
                    c.audience.bonds[s.hero].trust=18;c.renown=90;
                    if(s==Scene.OATH)for(var site:c.sites)if(site.lord==s.hero)site.lord=0;
                    if(s==Scene.FIFTH)c.audience.bonds[4].trust=-4;
                    require(ask(c,p,RECRUIT,FACE,-1).isEmpty(),"oath gate");
                    if(s==Scene.OATH)require(score(c,p,RECRUIT,RIGHT,FACE)>=50,"oath terms");
                }else{
                    c.audience.bonds[s.hero].trust=9;
                    c.war.nations[p.faction].treasury=1200;
                    c.cargo[Audience.good(s.hero)]=supplies(s.hero);
                    int value=score(c,p,LOAN,FRIEND,FACE);
                    require(value>=35&&value<50,"counteroffer "+value);
                }
                require(channel(c,p)==FACE,"not face to face");
            }
        }
        var sheet=Council.page(c,s.page());
        int actor=s.hero<0||s.distant()?-1:s.hero+8;
        require(sheet!=null&&sheet.speaker()==actor,"wrong speaker "+s);
        require(c.relations.valid(c)&&c.paused,"invalid staging "+s);
    }

    public record Receipt(int gold,int honour,int trust,int supply,int treasury,int purse,int encounter,
                          int units,int standing,int fame,int merit,int fee,int owner,int battles){}
    public static Receipt before(Campaign c,Scene s){
        Party foe=c.encounter<0?null:c.parties.get(c.encounter);
        return new Receipt(c.gold,c.honour.value(c,Honour.WORD),s.hero<0?0:trust(c,s.hero),
            s.hero<0?0:c.cargo[Audience.good(s.hero)],c.war.nations[0].treasury,foe==null?0:foe.purse,
            c.encounter,foe==null?0:foe.count,c.compact.suspicion[0],c.renown,c.career.merit,
            s.hero<0?0:fee(c,s.hero),s.hero<0?-1:lord(c,s.hero).faction,c.battles);
    }
    /** Preserve the same lender, balance and signed receipts. A real
     * meeting with his company makes the direct argument about force available. */
    public static void returnToLender(Campaign c,int elapsed){
        var d=c.relations.ties[0];var p=lord(c,0);
        require(c.seed==143748L&&c.paused&&c.encounter<0&&d.loan==0&&d.paidLoanDay==c.day()&&
            (elapsed==7||elapsed==21)&&c.professions.points(Professions.PARLEY)==4,"not a paid account");
        c.time+=elapsed*PER_DAY;c.relations.day(c);
        if(c.career.attached<0){
            c.command("enrol",c.parties.indexOf(p),0);
            if(!c.paused)c.command("pause",0,0);
        }
        require(c.paused&&c.career.support(c)>0&&channel(c,p)==FACE&&
            score(c,p,LOAN,MIGHT,FACE)>=50&&option(c,Scene.LOANS,LOAN).available(),"cannot renew loan");
    }
    public static void checkRenewal(Campaign c,int elapsed){
        String report=String.join("\n",Council.page(c,Scene.LOANS.page()).lines());
        // The second loan counts as the most recent loan for speech, even
        // when it did not yield proficiency. Only the first set the XP clock.
        require(report.contains(ParleyText.line("续借",LIKES[0]))&&
            !report.contains(ParleyText.line("接话",LIKES[0],2))&&
            report.contains(elapsed==7?"第 38 日后再谈此事，才增加交涉":"谈成后交涉增加 2 点"),
            "wrong renewal "+elapsed+" "+report);
    }
    public static void mature(Campaign c){
        var deal=c.relations.ties[0];
        require(deal.pledge==SUPPLY&&deal.until>c.day(),"no promise");
        c.time=(deal.until-1)*PER_DAY+60;
        c.relations.day(c);
    }
    /** The lord gains a holding before the player seals the old quotation. */
    public static void grant(Campaign c){
        Scene s=Scene.OATH;int hero=s.hero;
        var quote=option(c,s,SIGN);
        require(quote.available()&&fee(c,hero)==220,"initial oath price");
        var p=lord(c,hero);
        var village=c.sites.stream().filter(t->t.faction==p.faction&&!t.town).findFirst().orElseThrow();
        village.lord=hero;
        require(fee(c,hero)==420&&option(c,s,SIGN).available()&&quote.packet()!=option(c,s,SIGN).packet(),"changed oath price");
        var ledger=before(c,s);
        c.command("council",s.page(),quote.packet());
        require(ledger.equals(before(c,s))&&option(c,s,SIGN).available()&&village.lord==hero,"accepted old oath price");
    }

    public static void receipt(Campaign c,Scene s,int action,Receipt r){
        String where=s+"/"+action+" "+c.message;
        require(c.relations.valid(c)&&c.battles==r.battles&&c.paused,"battle or clock changed "+where);
        int deltaGold=0,deltaTrust=0,deltaWord=0,deltaSuspicion=0;
        var d=s.hero<0?null:c.relations.ties[s.hero];
        if(s.gates()){
            if(s==Scene.WEAK){
                var village=c.sites.get(0);
                require(c.domain.siege<0&&village.faction==CROWN&&village.lord==HOLDER&&
                    c.relations.gates.promised(c,0)&&c.renown==r.fame+2&&c.career.merit==r.merit+4&&village.wall==27,where);
            }else require(c.domain.siege==0&&c.sites.get(0).faction!=CROWN&&!option(c,s,1).available()&&
                c.renown==r.fame&&c.career.merit==r.merit,where);
        }else if(s.field()){
            Party other=c.parties.get(r.encounter);
            require(!c.relations.mayParley(c),where);
            if(s==Scene.DEFIANCE){
                require(c.encounter==r.encounter&&!c.relations.field.refusal().isBlank()&&other.purse==r.purse,where);
            }else{
                require(c.encounter==-1&&c.relations.field.passed(c,other),where);
                if(s==Scene.PEER||s==Scene.EXCHANGE){
                    deltaSuspicion=3;
                    if(s==Scene.PEER)require(d.hail==c.day()+28,where);
                    else deltaTrust=1;
                    var prisoners=c.company.parole;
                    require(c.company.prisoners==3&&prisoners.valid(c)&&prisoners.identified((r.owner+1)%8)==3&&
                        prisoners.exchangeable(c,r.owner)==0,where+" wrong prisoners");
                }
                else{
                    deltaGold=-((s==Scene.WATCH?30:10)+2*r.units);
                    require(other.purse==r.purse-deltaGold,where);
                }
            }
        }else if(action==COIN){
            deltaGold=-120;deltaTrust=3;
            require(d.sorry==c.day()&&!option(c,s,COIN).available(),where);
        }else if(action==LEAVE)require(d.subject==0,where);
        else if(action==PASS||action==MEDIATE||action==LOAN||action==RECRUIT){
            require(d.subject==action&&d.appeal<0&&d.other<0&&lord(c,s.hero).faction==r.owner,where);
        }else if(action==SIGN){
            deltaGold=-r.fee;deltaTrust=2;
            require(d.subject==0&&lord(c,s.hero).faction==CROWN&&
                c.sites.stream().noneMatch(t->t.faction==r.owner&&t.lord==s.hero),where);
        }else if(s==Scene.LOANS&&action==REASON_START+MIGHT){
            deltaGold=120;
            require(d.pledge==0&&d.loan==120&&d.due==c.day()+28&&c.war.nations[0].treasury==r.treasury-120&&
                c.professions.points(Professions.PARLEY)==(c.day()==17?4:6),"renewed balance "+where);
        }else if(action==WORD){
            deltaGold=120;
            require(d.pledge==SUPPLY&&d.loan==120&&d.due==c.day()+28&&c.war.nations[0].treasury==r.treasury-120,where);
        }else if(action==DELIVER){
            deltaTrust=1;deltaWord=1;
            require(d.pledge==0&&c.cargo[Audience.good(s.hero)]==r.supply-supplies(s.hero),where);
        }else if(action==REPAY){
            deltaGold=-120;
            require(d.due==0&&d.loan==0&&c.war.nations[0].treasury==r.treasury+120,where);
        }else if(s==Scene.COURIER||s==Scene.REBUFF){
            deltaGold=-12;deltaSuspicion=5;
            boolean pass=c.compact.decrees.pass[r.owner]>=c.day()+14;
            require(d.subject==0&&d.mode==ENEMY&&!d.reply.isBlank()&&pass==(s==Scene.COURIER),where);
            if(s==Scene.REBUFF)deltaTrust=-1;
        }else if(s==Scene.OATH){
            require(d.appeal==RIGHT&&option(c,s,SIGN).available()&&lord(c,s.hero).faction==r.owner,where);
        }else require(d.appeal==FRIEND&&option(c,s,WORD).available()&&d.loan==0,where);
        require(c.gold==r.gold+deltaGold&&c.honour.value(c,Honour.WORD)==r.honour+deltaWord&&
            c.compact.suspicion[0]==r.standing+deltaSuspicion&&(s.hero<0||trust(c,s.hero)==r.trust+deltaTrust),
            "wrong receipt "+where+" before="+r+" after="+before(c,s));
    }

    private static void valid(Campaign c,Scene s){
        require(c.roster.valid(c)&&c.mission.valid(c)&&c.routes.valid(c)&&c.postTerms.valid(c)&&
            c.stories.valid(c)&&c.war.valid(c)&&c.compact.valid(c)&&c.fronts.valid(c)&&c.roll.valid(c)&&
            c.honour.valid(c)&&c.household.valid(c)&&c.relations.valid(c)&&c.naval.valid(c)&&
            c.domain.siegeTrain.valid(c),"invalid save "+s);
    }
    public static void shortage(Campaign c){
        c.career.rank=5;
        c.gold=WarCouncil.S*6-1;
        var offer=c.roll.petition(c);
        require(offer!=null&&offer.place()>=0&&!offer.renewal()&&!offer.pending()&&
            offer.cost()==c.gold+1&&!offer.requirement().isEmpty(),"wrong grant fixture");
    }
    public static void junior(Campaign c){
        c.career.rank=2;
        reach(c,8);
        require(c.domain.canAttack(c,8)&&!c.domain.siegeRequirement(c,8).isEmpty(),"wrong siege fixture");
    }
    private static void guidance(){
        Campaign c=Campaign.create(143748L);
        arrange(c,Scene.LOANS);
        int cards=0;
        for(int level:new int[]{-7,-1,0,4,8,9,13,14,20}){
            for(int id=0;id<LORDS.length;id++){
                c.audience.bonds[id].trust=level;
                var sheet=Council.page(c,HALL+id);
                int active=Arrays.stream(sheet.options()).anyMatch(o->(o.packet()&31)==LOAN&&o.available())?1:0;
                var contact=c.relations.contact(c,id);
                require(contact.debt()==0&&contact.due()==0&&contact.request()==active*(level>=14?240:120),
                    "wrong borrowing threshold "+level+" / "+id);
                var repeat=Council.page(c,HALL+id);
                require(Arrays.equals(sheet.lines(),repeat.lines())&&Arrays.equals(sheet.options(),repeat.options())&&
                    contact.equals(c.relations.contact(c,id)),"inquiry changed the deal");
                cards++;
            }
        }
        arrange(c,Scene.LOANS);
        c.war.nations[0].treasury=239;
        require(c.relations.contact(c,0).request()==0,"insufficient treasury");
        c.war.nations[0].treasury=240;
        require(c.relations.contact(c,0).request()==120,"exact treasury");
        int until=c.time;
        shortage(c);
        var candidate=c.roll.petition(c);
        c.gold++;
        require(c.roll.petition(c).requirement().isEmpty()&&c.roll.petition(c).place()==candidate.place(),"exact fee");
        c.renown--;
        require(!c.roll.petition(c).requirement().isEmpty(),"missing renown");
        c.renown++;
        c.audience.bonds[c.war.nations[0].ruler].trust=12;
        require(c.roll.petition(c).cost()==0&&!c.roll.petition(c).pending(),"waived fee");
        junior(c);
        c.career.rank=3;
        require(c.domain.siegeRequirement(c,8).isEmpty()&&c.domain.siege<0&&c.time==until,"premature siege");
        c=Campaign.create(143748L);
        arrange(c,Scene.STRONG);
        require(c.relations.gates.requirement(c).isEmpty(),"legal parley");
        c.domain.invested++;
        require(!c.relations.gates.requirement(c).isEmpty(),"early surrender");
        c.domain.marshal=0;
        require(c.relations.gates.requirement(c)==null,"foreign siege");
        c=Campaign.create(143748L);
        arrange(c,Scene.BROKEN);
        for(int code:new int[]{LOAN,REASON_START+FRIEND,WORD})
            c.command("council",Scene.BROKEN.page(),option(c,Scene.BROKEN,code).packet());
        mature(c);
        int due=c.relations.contact(c,0).due();
        c.time=(due-1)*PER_DAY+60;c.relations.day(c);
        require(c.relations.contact(c,0).due()==due,"loan overdue a day early");
        c.time+=PER_DAY;c.relations.day(c);
        require(c.relations.contact(c,0).due()<0&&c.relations.contact(c,0).debt()==120,"missing arrears");
        System.out.println("PARLEY_GUIDANCE_OK cards="+cards);
    }
    public static void main(String[] args){
        guidance();
        for(Scene s:Scene.values()){
            var c=Campaign.create(143748L);arrange(c,s);valid(c,s);
            int[] actions=switch(s){
                case AMENDS->new int[]{COIN};
                case LOANS->new int[]{LOAN,REASON_START+FRIEND,WORD,DELIVER,REPAY};
                case BROKEN->new int[]{LOAN,REASON_START+FRIEND,WORD};
                case REFUSED->new int[0];
                case COURIER->new int[]{PASS,REASON_START+FRIEND};
                case REBUFF->new int[]{PASS,REASON_START+GAIN};
                case OATH->new int[]{RECRUIT,REASON_START+RIGHT,SIGN};
                case FIFTH->new int[]{MEDIATE,LEAVE};
                case BAND,WATCH->new int[]{1};
                case DEFIANCE,WEAK->new int[]{2};
                case PEER->new int[]{6};
                case EXCHANGE->new int[]{4};
                case STRONG->new int[]{3};
            };
            if(s==Scene.REFUSED)require(!option(c,s,PASS).available(),"post not locked");
            if(s==Scene.PEER)require(!option(c,s,4).available(),"offered another country's captives");
            for(int code:actions){
                if(s==Scene.OATH&&code==SIGN)grant(c);
                var old=before(c,s);
                var offer=option(c,s,code);
                require(offer.available(),s+" blocked "+offer);
                c.command("council",s.page(),offer.packet());
                receipt(c,s,code,old);valid(c,s);
                if(s==Scene.LOANS||s==Scene.BROKEN){
                    var credit=c.relations.contact(c,s.hero);
                    require(credit.request()==0&&credit.debt()==c.relations.debt(s.hero)&&
                        (credit.debt()>0)==(credit.due()>0),"lost open negotiations or debt "+code);
                }
                if(s==Scene.FIFTH&&code==MEDIATE)require(option(c,s,5).available(),"missing fifth addressee");
            }
            if(s==Scene.LOANS)for(int elapsed:new int[]{7,21}){
                returnToLender(c,elapsed);
                for(int code:new int[]{LOAN,REASON_START+MIGHT,REPAY}){
                    var old=before(c,s);
                    var offer=option(c,s,code);
                    require(offer.available(),"renewal blocked "+offer);
                    c.command("council",s.page(),offer.packet());receipt(c,s,code,old);valid(c,s);
                    if(code==LOAN)checkRenewal(c,elapsed);
                }
            }
            if(s==Scene.BROKEN){
                var old=before(c,s);mature(c);
                require(c.relations.contact(c,0).due()>c.day()&&c.relations.contact(c,0).debt()==120,"pledge erased loan");
                require(c.honour.value(c,Honour.WORD)==old.honour-2&&trust(c,0)==old.trust-4,"broken promise");
                var debt=before(c,s);
                c.command("council",s.page(),option(c,s,REPAY).packet());
                receipt(c,s,REPAY,debt);valid(c,s);
            }
            System.out.println("PARLEY_STAGE "+s+" actions="+(actions.length+(s==Scene.BROKEN?1:0)));
        }
    }
}
