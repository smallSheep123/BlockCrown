package cn.blockcrown.sim;

import java.util.List;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.Dominion.*;

/** Household matters after the vows. A single table belongs to one marriage,
 * with children's memories retained across a change of household. */
final class FamilyTable {
    int kinSite=-1,kinVoice,kinDay,kinVisits;
    int counselDay,crownChoice,alarm,kidAsked,lastDefeat;
    int castle=-1,besieger=-1,opened,answerDay,lastQuestion;
    boolean reunited;
    static boolean handles(int id){return id>=COUNSEL&&id<=QUESTION;}

    private static boolean lodging(Campaign c,int site){
        return safe(c,site)&&c.sites.get(site).lord==HOLDER&&!c.compact.decrees.autonomous(site);
    }
    static int home(Campaign c,Household h){
        if(lodging(c,h.house))return h.house;
        int village=-1;
        for(int i=0;i<c.sites.size();i++)if(lodging(c,i)){
            if(c.sites.get(i).town)return i;
            if(village<0)village=i;
        }
        return village;
    }
    static String words(Campaign c,int i,int speaker,String key,int site,int to){
        var h=c.household;
        return FamilyWords.get(speaker,key).replace("{名}",name(i)).replace("{家长}",LORDS[PARENT[i]])
            .replace("{地}",site(site)?Folio.site(c,site):"").replace("{去处}",site(to)?Folio.site(c,to):"")
            .replace("{孩}",h.growth.label(c,h,h.growth.grandchild(c,h,i)));
    }
    void welcome(Campaign c,Household h,int i){
        kinSite=home(c,h);
    }
    private static void notice(Campaign c,Household h,String key,int at,int to){
        String line=words(c,h.pair,8,key,at,to);
        h.remember(c,-1,"同住的长辈",line);
        c.note(line);
    }
    private void endSiege(){
        alarm=opened=answerDay=0;castle=besieger=-1;
    }
    void separate(Campaign c,Household h){
        if(h.kinship>0)notice(c,h,"elderpart",kinSite,-1);
        endSiege();reunited=false;
    }
    void detach(){
        kinSite=-1;kinVoice=kinDay=kinVisits=counselDay=crownChoice=0;
        endSiege();reunited=false;
    }
    private void arrange(Campaign c,Household h){
        if(h.kinship==0)return;
        int i=h.pair;
        if(FamilyLife.inOffice(c,i)||c.compact.decrees.usurped(PARENT[i])){
            if(!c.compact.decrees.usurped(PARENT[i]))notice(c,h,"elderduty",kinSite,-1);
        }else{
            if(site(kinSite)&&c.sites.get(kinSite).lord==HOLDER&&!c.compact.decrees.autonomous(kinSite)){
                if(lodging(c,h.house)&&kinSite!=h.house){kinSite=h.house;h.version++;}
                return;
            }
            int to=home(c,h);
            if(to>=0){
                if(site(kinSite))notice(c,h,"eldermove",kinSite,to);
                kinSite=to;h.version++;return;
            }
            notice(c,h,"elderback",kinSite,-1);
        }
        h.kinship=kinVoice=kinDay=kinVisits=0;kinSite=-1;h.version++;
    }
    boolean elder(Campaign c,Household h){
        return h.active()&&h.kinship==h.pair+1&&lodging(c,kinSite)&&
            !FamilyLife.inOffice(c,h.pair)&&!FamilyLife.parentHeld(c,h.pair);
    }
    private boolean visiting(Campaign c,Household h){
        return elder(c,h)&&c.here==kinSite&&FamilyLife.eligible(c)&&!c.mission.active()&&!c.naval.afloat();
    }
    private String peaceBlock(Campaign c,Household h){
        int i=h.pair,side=power(c,i),ours=c.career.realm;
        if(c.career.rank<4)return "须任校尉以上";
        if(ours<0)return "须有军籍";
        if(ours==side)return "你正为故国效力";
        if(c.domain.lands(c,side)<=0)return "故国已无领地";
        if(!c.domain.hostile(ours,side))return "两国没有交战";
        if(!c.compact.absent(c,PARENT[i])||c.compact.detained(PARENT[i])!=Compact.RETIRED)return "长辈尚未归隐";
        return kinVoice==war(c,h)?"这场仗已经写过信了":"";
    }
    private int war(Campaign c,Household h){
        int ours=c.career.realm,theirs=power(c,h.pair);
        return (c.war.opened(ours,theirs)*9+ours)*9+theirs+1;
    }
    private boolean together(Campaign c,Household h){
        return h.active()&&h.present(c,h.pair)&&FamilyLife.eligible(c)&&c.day()>h.marriage;
    }
    private boolean royal(Campaign c,Household h){
        return c.career.rank==7&&c.career.realm==CROWN&&together(c,h);
    }
    boolean invite(Campaign c,Household h){
        return (h.flags&CROWNED)==0&&!h.counsellor&&h.affinity>=8&&royal(c,h);
    }
    int agenda(Campaign c,Household h){
        if(!h.counsellor||counselDay>0&&c.day()<counselDay+28||!royal(c,h))return -1;
        int target=-1,min=50;
        for(int k=0;k<c.sites.size();k++){
            int now=c.war.loyalty(k);
            if(now<min&&c.sites.get(k).faction==CROWN&&!c.compact.decrees.autonomous(k)&&safe(c,k)){
                target=k;min=now;
            }
        }
        return target;
    }
    static int escape(Campaign c,int from){
        double best=Double.POSITIVE_INFINITY;int to=-1;
        var src=c.sites.get(from);
        for(int k=0;k<c.sites.size();k++){
            if(k==from||!safe(c,k))continue;
            var dest=c.sites.get(k);
            if(dest.lord!=HOLDER&&(c.career.realm<0||dest.faction!=c.career.realm))continue;
            double d=Math.hypot(src.x-dest.x,src.y-dest.y);
            if(d<best){to=k;best=d;}
        }
        return to;
    }
    private int attack(Campaign c,Household h){
        return site(h.land)&&h.steward(h.pair,h.land)&&c.sites.get(h.land).town&&
            c.sites.get(h.land).lord==HOLDER?c.domain.besieger(c,h.land):-1;
    }
    private boolean waiting(Campaign c,Household h){
        return alarm==1&&castle==h.land&&attack(c,h)==besieger;
    }
    boolean staying(int at){return castle==at&&alarm==2;}
    boolean locked(Campaign c,Household h){
        return alarm>0&&site(castle)&&c.domain.besieger(c,castle)>=0;
    }
    private boolean children(Campaign c,Household h){
        return ChildResidence.escaped(h,castle);

    }
    private String letter(Campaign c,Household h){
        String letter=words(c,h.pair,h.pair,"siege",castle,-1);
        if(children(c,h))letter+="  "+FamilyWords.get(8,"kidsout");
        String evacuation=h.growth.out(c,h,castle);
        return evacuation.isBlank()?letter:letter+"  "+evacuation;
    }
    void newCamp(Campaign c,Household h,int at){
        if(h.married()&&h.steward(h.pair,at)&&c.sites.get(at).town){
            endSiege();observe(c,h);
        }
    }
    void lost(int at){if(castle==at)endSiege();}
    void observe(Campaign c,Household h){
        if(!h.married())return;
        arrange(c,h);
        if(alarm==3){
            if(c.domain.besieger(c,castle)>=0)return;
            endSiege();h.move=0;h.version++;
        }
        int attacker=attack(c,h);
        if(attacker<0){
            if(alarm!=0){endSiege();h.version++;}
        }else if(castle!=h.land||alarm==0){
            endSiege();alarm=1;castle=h.land;besieger=attacker;opened=c.time;h.version++;
            ChildResidence.shelter(c,h,castle);
            h.remember(c,h.pair,Folio.site(c,castle)+"围城来信",letter(c,h));
            c.paused=true;
        }else if(besieger!=attacker){
            // A wounded commander can hand over the same siege. Preserve
            // the reply, but never honour a packet for the previous captain.
            besieger=attacker;h.version++;
        }
        if(reunited&&h.active()&&h.present(c,h.pair)&&accessible(c,c.here)){
            reunited=false;h.replyExact(c,h.pair,"siegesafe",0);
        }
    }
    void battle(Campaign c,Household h,boolean won,boolean withdrew){
        if(withdrew)return;
        if(!won){lastDefeat=c.day();return;}
        if(alarm==2&&h.steward(h.pair,castle)&&c.defence()==castle){
            endSiege();h.change(c,2);reunited=true;h.version++;
        }
    }
    private int child(Campaign c,Household h){
        if(lastDefeat<=0||c.day()-lastDefeat>=56||lastQuestion==c.day()||h.enacted==c.day()||
            !together(c,h))return -1;
        for(int n=0;n<h.issue;n++)if((kidAsked&(1<<n))==0&&h.mother[n]==h.pair&&ChildResidence.present(c,h,n)&&
            c.day()-h.births[n]>=4*YEAR&&c.day()-h.births[n]<10*YEAR&&FamilyLife.milestone(c,h,n)<0)return n;
        return -1;
    }
    boolean urgent(Campaign c,Household h){
        return waiting(c,h)||agenda(c,h)>=0;
    }
    void list(Campaign c,Household h,List<Entry> out,boolean homes){
        int i=h.pair;
        if(!homes&&waiting(c,h))out.add(new Entry(SHELTER,"围城来信",Folio.site(c,castle),i,true));
        int n=child(c,h);
        if(homes&&n>=0)out.add(new Entry(QUESTION,"孩子问起",h.growth.title(c,h,n),i,false));
        if(homes)return;
        int k=agenda(c,h);
        if(k>=0)out.add(new Entry(COUNSEL,"桌边议事",Folio.site(c,k),CROWN,true));
        if(h.kinship>0&&site(kinSite)&&h.separated==0&&!FamilyLife.inOffice(c,i))
            out.add(new Entry(ELDER,"同住的长辈",LORDS[PARENT[i]],i,false));
    }
    int revision(Campaign c,Household h,int id,int base){
        if(!h.married())return base;
        if(id==HOME_LIFE)return ((base*53+castle)*5+alarm)*2+(invite(c,h)?1:0);
        if(id==CHILDREN)return base*2+(elder(c,h)?1:0);
        if(id==SHELTER&&site(castle)){
            return ((((base*53+castle)*113+besieger)*53+escape(c,castle))*17+opened)*5+alarm;
        }
        if(id==COUNSEL){
            int k=agenda(c,h);
            if(k>=0)return ((base*53+k)*103+c.war.loyalty(k))*23+c.sites.get(k).lord;
        }
        if(id==ELDER)return ((base*53+kinSite)*17+war(c,h))*23+c.audience.bonds[PARENT[h.pair]].trust;
        if(id==QUESTION)return (base*7+child(c,h))*47+lastDefeat;
        return base;
    }
    Sheet page(Campaign c,Household h,int id,int r){
        int i=h.pair,parent=PARENT[i];
        if(id==SHELTER&&waiting(c,h)){
            int to=escape(c,castle);
            return new Folio(id,r,"围城来信",name(i)+"在"+Folio.site(c,castle),castle,i,-1)
                .line(name(i)+"的信").line(letter(c,h))
                .line(BookRows.line("围城军队",c.parties.get(besieger).name))
                .line(BookRows.line("守军士气",c.war.morale(castle)+" 点"))
                .add(1,"先出城",to<0?"停止照应城务":"撤往"+Folio.site(c,to)+"，停止照应城务",to<0?"附近没有安全的去处":"")
                .add(2,"留下，等我来","守军士气增加 10 点，若城破，她会被扣留。").sheet();
        }
        if(id==ELDER&&h.kinship==i+1&&site(kinSite)&&h.separated==0&&!FamilyLife.inOffice(c,i)){
            int trust=c.audience.bonds[parent].trust;
            boolean here=visiting(c,h);
            String reason=here?"":!lodging(c,kinSite)?"等宅子那边太平下来":"到"+Folio.site(c,kinSite)+"当面谈";
            var f=new Folio(id,r,"同住的长辈",LORDS[parent]+"在"+Folio.site(c,kinSite),kinSite,i,here?8+parent:-1)
                .line(kin(i)).line(BookRows.line("交情",trust+" 点"))
                .line("久别未写信，相处只减 1 点。孩子的事有长辈照看，忙时不减相处。")
                .add(1,"坐下说说话","每十四天一次，交情增加 1 点，最高 12 点。",
                    !reason.isEmpty()?reason:trust>=12?"交情已有 12 点":kinDay>0?Folio.delay(c,kinDay+14):"");
            String visit=here?h.recentVisit(c):"";
            if(!visit.isEmpty())f.line(LORDS[parent]+"：“"+visit+"”");
            if(i==3||i==5)f.add(2,"请写封信劝和","求和倾向增加 10 点，持续二十八天，不可叠加。",
                !reason.isEmpty()?reason:peaceBlock(c,h));
            return f.sheet();
        }
        if(id==COUNSEL){
            int k=agenda(c,h);if(k<0)return null;
            var loc=c.sites.get(k);
            return new Folio(id,r,"桌边议事",loc.name,k,CROWN,24+i)
                .line(BookRows.line("忠诚",c.war.loyalty(k)+" 点"))
                .line(BookRows.line("民心",c.compact.popularity(k)+" 点"))
                .line(name(i)+"：“"+words(c,i,i,counselDay==0?"counsel1":"counsel2",k,-1)+"”")
                .line("议毕二十八日后再议。")
                .add(1,"拨银去安顿","花 120 银，忠诚增加 10 点，民心增加 5 点。",missing(c,120))
                .add(2,"这个月免税","免税二十八天，忠诚增加 5 点。",
                    loc.lord!=HOLDER?"须是直辖领地":c.compact.decrees.taxFree(c,k)?"尚在免税期":"")
                .add(3,"下个月再说","暂缓处置").sheet();
        }
        if(id==QUESTION){
            int n=child(c,h);if(n<0)return null;
            return new Folio(id,r,"孩子问起",h.growth.title(c,h,n)+"（"+((c.day()-h.births[n])/YEAR)+" 岁）",c.here,i,24+i)
                .line(name(i)+"：“"+FamilyWords.get(i,"kidask")+"”")
                .add(1,"照实说，打输了","相处增加 1 点，士气增加 3 点。").add(2,"先不说，带出去玩会儿","相处增加 1 点，士气增加 3 点。").sheet();
        }
        return null;
    }
    void choose(Campaign c,Household h,int id,int act){
        int i=h.pair,day=c.day();
        if(id==SHELTER){
            answerDay=day;
            if(act==1){
                int to=escape(c,castle);
                alarm=3;h.land=-1;h.plan=WORK;h.people[i].home=to;
                h.plans.residencePending=true;h.plans.domestic=false;
                h.pose(c,i,"siegeout",2);h.people[i].site=castle;
                h.remember(c,i,"撤到"+Folio.site(c,to),words(c,i,i,"siegeout",castle,to));
            }else{
                alarm=2;c.war.fortify(castle,10);
                h.replyExact(c,i,"siegestay",2);
            }
        }else if(id==ELDER){
            int parent=PARENT[i];String key;
            if(act==1){
                kinDay=day;trust(c,parent,5);
                int cycle=h.growth.grandchild(c,h,i)>=0?3:2;
                key=switch(kinVisits++%cycle){case 0->"elder1";case 1->"elder2";default->"elderkid";};
            }else{
                int side=power(c,i);kinVoice=war(c,h);key="elderwrite";
                c.relations.familyVoice[side]=Math.max(day+28,c.relations.familyVoice[side]);
            }
            h.replyExact(c,i,key,1);
        }else if(id==COUNSEL){
            int k=agenda(c,h);counselDay=day;
            if(act==3){
                h.remember(c,-1,"桌边议事",words(c,i,8,"counselwait",k,-1));
                return;
            }
            if(act==1){c.gold-=120;c.war.allegiance(k,10);c.compact.localAid(c,k,5);}
            else{c.compact.decrees.waive(c,k,28);c.war.allegiance(k,5);}
            String key=act==1?"counselA":"counselB";
            h.pose(c,i,key,0);
            h.remember(c,i,"在"+Folio.site(c,k)+"议事",FamilyWords.get(i,key));
        }else if(id==QUESTION){
            int n=child(c,h);
            h.growth.children[n].defeat=act;
            kidAsked|=1<<n;lastQuestion=h.enacted=day;c.morale=bound(c.morale+3);
            h.change(c,1);h.replyExact(c,i,act==1?"kidtruth":"kidplay",0);
        }
    }
    boolean valid(Campaign c,Household h){
        if(kinSite< -1||kinSite>=48||kinVisits<0||kinDay<0||kinDay>c.day()||kinVoice<0||
            h.kinship!=0&&(!h.married()||h.kinship!=h.pair+1)||
            h.kinship==0&&(kinSite!=-1||kinVoice!=0||kinVisits!=0||kinDay!=0)||
            (kinVisits==0)!=(kinDay==0)||kinVisits>c.day()||counselDay<0||counselDay>c.day()||
            crownChoice<0||crownChoice>3||alarm<0||alarm>3||lastDefeat<0||lastDefeat>c.day()||
            lastQuestion<0||lastQuestion>c.day()||(kidAsked&~((1<<h.issue)-1))!=0||
            (kidAsked!=0)!=(lastQuestion!=0)||kidAsked!=0&&lastDefeat==0)return false;
        if(!h.married()&&(reunited||alarm!=0||counselDay!=0||crownChoice!=0))return false;
        if(alarm==0)return castle==-1&&besieger==-1&&opened==0&&answerDay==0;
        return site(castle)&&c.sites.get(castle).town&&besieger>=0&&besieger<c.parties.size()&&
            c.parties.get(besieger).kind==NOBLE&&opened>=0&&opened<=c.time&&
            (alarm==1?answerDay==0:answerDay>0&&answerDay<=c.day())&&
            (alarm==3?h.plan==WORK:h.plan==ESTATE&&h.land==castle);
    }
}
