package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.ColoursText.get;

/** A commission, an exile and an interview have different lifetimes.
 * Neither reading a page nor recalculating the map consumes a personal line. */
final class ServiceColours {
    int first=-1,served,seen,turn,revision;
    int post=-1,destination=-1,warAt=-1;
    int sovereign=-1,outset,refuge=-1,deadline,choice;
    int fallen,lastWar,claims;
    int letterDay,liege=-1;
    long fiefs,defended;
    private static boolean country(int side){return side>=0&&side<CROWN;}
    private static boolean place(int site){return site>=0&&site<Realm.PLACES.length;}
    private static boolean inCommand(Campaign c,int who,int side){
        if(who<0||who>=HOLDER||!country(side)||c.compact.absent(c,who))return false;
        var p=lord(c,who);
        return p!=null&&p.faction==side&&!c.compact.decrees.usurped(who);
    }
    static int monarch(Campaign c,int side){
        int who=country(side)?c.war.nations[side].ruler:-1;
        return inCommand(c,who,side)?who:-1;
    }
    static int commander(Campaign c,int side){
        if(!country(side))return -1;
        int who=GENERAL[side];
        return c.war.nations[side].ruler!=who&&inCommand(c,who,side)?who:-1;
    }
    private static int voice(Campaign c,int side,boolean chief){
        return chief?monarch(c,side):commander(c,side);
    }
    static String office(Campaign c,int side,String substitute){
        if(side==5&&c.war.nations[side].ruler<0)return "行会代理";
        return substitute;
    }
    static boolean nearby(Campaign c){
        int side=c.career.realm,id=voice(c,side,true);
        return id>=0&&c.domain.lands(c,side)>0&&Audience.close(c,lord(c,id));
    }
    private static String spoken(String name,String line){return name+"：“"+line+"”";}
    private static String noble(Campaign c,int side,String group,boolean chief,String substitute){
        int who=voice(c,side,chief);
        boolean ordinary=who>=0&&(!chief||who==KING[side]);
        String words=get(group+(ordinary?Integer.toString(side):"x"));
        if(who>=0&&!ordinary){
            if(group.equals("exile.king."))words="这王位是我接过来的，也是在我手里丢的。你若不走，就帮我把马牵过来吧。";
            if(group.equals("war.king."))words="战书我看了。你要打，我就在这儿等着。";
        }
        return spoken(who>=0?LORDS[who]:chief?office(c,side,substitute):substitute,words);
    }
    private static String after(String first,String second){
        return first.isBlank()?second:second.isBlank()?first:first+"\n"+second;
    }
    private int mate(Campaign c){
        for(int n=0;n<3;n++){
            int i=(turn+n)%3;
            if(ComradeLook.present(c,i))return i;
        }
        return -1;
    }
    private String camp(Campaign c,String group,boolean heard){
        int i=mate(c);if(i<0)return "";
        if(heard)turn=(i+1)%3;
        return spoken(Cohort.NAME[i],get(group+i));
    }
    private static void letter(Campaign c,int side,int at,String title,String words){
        if(words.isBlank())return;
        c.compact.bulletins.post(c,side,at,title,words,-1,true,false);
    }
    private static void story(Campaign c,int side,int at,String title,String words){
        letter(c,side,at,title,words);
        c.chronicle.reply(c,0,title,"",words);
        c.note(words.replace('\n',' '));
    }
    void remember(int realm){
        if(!country(realm))return;
        if(first<0)first=realm;
        served|=1<<realm;
    }
    boolean earlier(int hero){return hero>=0&&hero<HOLDER&&(served&(1<<(hero/2)))!=0;}
    boolean knows(Campaign c,Party p){
        return p.kind==NOBLE&&earlier(p.hero)&&p.faction==p.hero/2&&p.faction!=c.career.realm&&
            inCommand(c,p.hero,p.faction)&&(seen&1<<p.hero)==0&&c.audience.bonds[p.hero].trust> -6;
    }
    void heard(Party p){seen|=1<<p.hero;}

    boolean pending(){return post>=0;}
    void cancel(){post=destination=warAt=-1;}
    void apply(Campaign c,int old){
        post=c.here;destination=c.sites.get(post).faction;warAt=c.war.opened(old,destination);revision++;
    }
    private boolean same(Campaign c,int old){
        return c.career.realm==FREE&&country(old)&&c.time>=c.career.cooldown&&c.here==post&&
            c.sites.get(post).faction==destination&&c.domain.hostile(old,destination)&&
            c.war.opened(old,destination)==warAt;
    }
    Sheet papers(Campaign c,int old){
        if(!pending()||!country(old))return null;
        String nation=c.country(old);
        int stamp=java.util.Objects.hash(revision,post,destination,old,c.here,c.sites.get(post).faction,
            c.war.opened(old,destination),c.domain.hostile(old,destination),c.compact.kept);
        String stop=same(c,old)?"":"驻地或战局有变，请在当地重新报名";
        return new Folio(MusterRoll.OATH,stamp,"换号衣",Folio.site(c,post)+"（"+c.country(destination)+"）",post,destination,-1)
            .line(get("join.foe.1").replace("{原国}",nation)).line(get("join.foe.2"))
            .add(6,get("join.foe.yes.label"),get("join.foe.yes.hint").replace("{原国}",nation),stop)
            .add(7,get("join.foe.no.label"),get("join.foe.no.hint")).sheet();
    }
    void reconsider(Campaign c){
        cancel();revision++;
        c.note(get("join.foe.no"));
    }
    String join(Campaign c,int from,int to){
        remember(from);remember(to);cancel();revision++;
        if(!country(from))return "";
        if(from==to)return get("join.back");
        if(!c.domain.hostile(from,to))return get("join.other");
        c.compact.reputation(from,-40);c.compact.kept=0;
        return after(get("join.foe.yes"),camp(c,"join.mate.",true)).replace("{原国}",c.country(from));
    }
    // Resolve against the commission before it is surrendered. Recruiters,
    // messengers and proxy officials have no noble portrait.
    static int farewellSpeaker(Campaign c){
        return c.career.rank<=2?-1:voice(c,c.career.realm,c.career.rank>=5);
    }
    String leave(Campaign c,boolean order){
        int side=c.career.realm,rank=c.career.rank;
        String farewell=rank<=2?spoken("队官",get("leave.low")):rank<=4?
            noble(c,side,"leave.gen.",false,"军需官"):noble(c,side,"leave.king.",true,"临时执政");
        return after(after(farewell,camp(c,"leave.mate.",true)),order?spoken("传令兵",get("leave.order")):"");
    }
    void discharge(int side){
        if(liege==side)clearPost();
        remember(side);cancel();sovereign=refuge=-1;choice=deadline=outset=0;revision++;
    }

    static boolean unpaid(Campaign c){
        int side=c.career.realm;
        return country(side)&&c.war.nations[side].exile>0&&c.domain.lands(c,side)==0;
    }
    private boolean exile(Campaign c){
        return sovereign==c.career.realm&&country(sovereign)&&c.day()<deadline&&unpaid(c)&&
            c.war.nations[sovereign].exile==deadline;
    }
    boolean waiting(Campaign c){return choice==0&&c.day()>outset&&exile(c);}
    Sheet refuge(Campaign c){
        if(!waiting(c))return null;
        int who=voice(c,sovereign,true);
        int stamp=java.util.Objects.hash(revision,sovereign,outset,deadline,c.career.rank,refuge,who,mate(c),c.here);
        String intro=(place(refuge)?get("exile.place").replace("{城}",Folio.site(c,refuge)):"")+get("exile.open");
        var f=new Folio(MusterRoll.EXILE,stamp,"没有营门",c.country(sovereign)+"，流亡至第 "+deadline+" 日",
            refuge,sovereign,who<0?-1:who+8);
        f.line(intro.replace("{国}",c.country(sovereign)))
            .line(noble(c,sovereign,"exile.king.",true,"军需官"))
            .line(camp(c,"exile.mate.",false))
            .line("须与占领国仍在交战。队正以上可领兵收复失地，收回一地即可复国。")
            .add(1,get("exile.stay.label"),get(who>=0?"exile.stay.hint":"exile.stay.absent.hint"))
            .add(2,get("exile.go.label"),get("exile.go.hint"))
            .add(3,get("exile.flag.label"),get("exile.flag.hint"),c.career.rank>=2?"":"须当过老兵");
        return f.sheet();
    }
    void answer(Campaign c,int act){
        if(!waiting(c))return;
        if(act==3){
            c.roll.request(c,MusterRoll.BANNER);
            return; // Choosing to take down the flag still leaves the question open.
        }
        int side=sovereign,who=voice(c,side,true);
        camp(c,"exile.mate.",true);revision++;
        if(act==1){
            choice=1;if(who>=0)trust(c,who,5);
            c.honour.mark(c,Honour.WORD,1,"陪王廷流亡");
            story(c,side,refuge,MusterRoll.subject(MusterRoll.EXILE),get("exile.stay"));
        }else if(act==2)c.career.resign(c,false,get("exile.go"));
    }

    private static void herald(Campaign c,int side,int other,int at,String code){
        if(!country(side)&&side!=CROWN)return;
        String nation=c.country(side);
        String title=get(code+".title").replace("{国}",nation);
        String words=get(code).replace("{国}",nation).replace("{甲}",nation)
            .replace("{城}",Folio.site(c,at));
        if(other>=0)words=words.replace("{乙}",c.country(other));
        if(words.contains("{君主}"))words=words.replace("{君主}",Folio.officer(c,side));
        c.compact.bulletins.post(c,side,at,title,words,other,false,false);
    }
    void conflict(Campaign c,int a,int b){
        int side=c.career.realm;
        if(!country(side)||side!=a&&side!=b||lastWar==c.day())return;
        int enemy=side==a?b:a;
        String words=camp(c,"camp.war.",true).replace("{敌}",c.country(enemy));
        if(words.isBlank())return;
        lastWar=c.day();letter(c,side,-1,"军中传闻",words);
    }
    void resumed(Campaign c,int a,int b,int claim){
        String code=claim<0?"news.resume":"news.reclaim."+claims;
        if(claim>=0)claims^=1;
        herald(c,a,b,claim,code);
        conflict(c,a,b);
    }
    void declared(Campaign c,int side){
        String words=noble(c,side,"war.king.",true,"来使");
        if(side==1)words=words.replace("{岗哨}",c.sites.get(CAPITAL[1]).faction==side?"墙上":"营外");
        String title="向"+c.country(side)+"发出战书";
        letter(c,side,-1,title,words);c.note(RanksTalk.plus(title,words));
        c.chronicle.reply(c,0,"发出战书","向"+c.country(side)+"宣战",words);
    }
    private void clearPost(){liege=-1;letterDay=0;fiefs=defended=0;}
    void fief(Campaign c,int side,int site,Dispatches.Entry why){
        if(why==Dispatches.Entry.YIELDED||side!=c.career.realm||!place(site)||
            !(country(side)&&c.career.rank>=5&&c.career.rank<=6||side==CROWN&&c.career.rank==7))return;
        if(liege!=side||letterDay!=c.day())flush(c);
        liege=side;letterDay=c.day();fiefs|=1L<<site;
        if(Dispatches.of(c).stood(site))defended|=1L<<site;
    }
    /** Keep the mail until nightfall. A second defeat on the same day can
     * leave a commander without a country and supersedes a letter about a fief. */
    private void flush(Campaign c){
        if(liege==c.career.realm&&fiefs!=0&&c.domain.lands(c,liege)>0){
            for(long bits=fiefs;bits!=0;bits&=bits-1){
                int at=Long.numberOfTrailingZeros(bits);
                if(c.sites.get(at).lord==HOLDER)continue;
                boolean fought=(defended&1L<<at)!=0;
                String ruler=country(liege)?noble(c,liege,"fief.king.",true,"临时执政"):"";
                String mate=fought&&ComradeLook.present(c,0)?get("fief.fought"):
                    !fought&&ComradeLook.present(c,1)?RanksTalk.mate(1,get("fief.late")):
                    ComradeLook.present(c,2)?get("fief.any"):"";
                String words=after(ruler,mate).replace("{城}",Folio.site(c,at));
                letter(c,liege,at,"封地失守（"+Folio.site(c,at)+"）",words);
            }
        }
        clearPost();
    }
    private void adrift(Campaign c,int side,int at){
        remember(side);sovereign=side;refuge=at;deadline=c.war.nations[side].exile;
        outset=Math.max(0,deadline-112);choice=0;revision++;
    }
    void lost(Campaign c,int side,int site,int other){
        if(liege==side)clearPost();
        if(!country(side))return;
        fallen&=~(1<<side);
        herald(c,side,other,site,"news.exile."+(inCommand(c,c.war.nations[side].ruler,side)?0:1));
        if(side==c.career.realm)adrift(c,side,site);
    }
    void returnHome(Campaign c,int side,int site){
        if(!country(side))return;
        int until=c.war.nations[side].exile;
        if(until>c.day()&&c.compact.decrees.effective(side)==side){
            herald(c,side,-1,site,"news.return");
            if(side==c.career.realm){
                if(sovereign==side&&choice==1)trust(c,voice(c,side,true),5);
                String words=noble(c,side,"home.king.",true,"军需官").replace("{城}",Folio.site(c,site));
                story(c,side,site,"旗又升起来了",words);
            }
        }
        if(sovereign==side)discharge(side);
        fallen&=~(1<<side);
    }
    void day(Campaign c){
        if(letterDay>0&&letterDay<c.day())flush(c);
        for(int side=0;side<CROWN;side++){
            int end=c.war.nations[side].exile;
            if(end<=0||end>c.day()||c.domain.lands(c,side)>0||c.compact.decrees.effective(side)!=side)continue;
            if((fallen&1<<side)==0){
                fallen|=1<<side;
                herald(c,side,-1,-1,"news.fall");
            }
            if(side==c.career.realm){
                String words=get("fall.1").replace("{国}",c.country(side)).replace("{执笔者}",c.roll.cohort.replacement(c,2));
                c.career.resign(c,true,after(words,get("fall.2")));
            }
        }
        if(unpaid(c)&&sovereign!=c.career.realm)adrift(c,c.career.realm,-1);
        if(waiting(c)&&c.day()==outset+1){
            c.paused=true;c.note("王国停饷。按 U 答复军旅中的《没有营门》。");
        }
    }
    /** Old saves record just the last employer. Never infer a second oath
     * from present diplomatic relations or a title won without enlisting. */
    boolean restore(Campaign c,int prior){
        boolean changed=false;
        if(served==0&&country(prior)){remember(prior);changed=true;}
        if(unpaid(c)&&sovereign<0){adrift(c,c.career.realm,-1);changed=true;}
        return changed;
    }
    boolean valid(Campaign c,int prior,boolean asking){
        if(first< -1||first>=CROWN||first<0!=(served==0)||first>=0&&(served&1<<first)==0||
            ((served|fallen)&~255)!=0||(seen&~65535)!=0||turn<0||turn>2||revision<0||
            lastWar<0||lastWar>c.day()||claims<0||claims>1)return false;
        for(int i=0;i<HOLDER;i++)if((seen&1<<i)!=0&&!earlier(i))return false;
        if(pending()){
            if(!asking||!place(post)||!country(prior)||!country(destination)||destination==prior||
                warAt<0||warAt>c.day()||c.career.realm!=FREE)return false;
        }else if(post!=-1||destination!=-1||warAt!=-1)return false;
        if(sovereign>=0){
            if(!country(sovereign)||sovereign!=c.career.realm||deadline!=c.war.nations[sovereign].exile||
                outset!=Math.max(0,deadline-112)||outset>c.day()||deadline<=0||choice<0||choice>1||
                refuge!=-1&&!place(refuge)||choice!=0&&c.day()<=outset)return false;
        }else if(sovereign!=-1||refuge!=-1||choice!=0||deadline!=0||outset!=0)return false;
        if(fiefs==0)return letterDay==0&&liege==-1&&defended==0;
        return liege>=0&&liege<=CROWN&&letterDay>0&&letterDay<=c.day()&&
            (fiefs>>>Realm.PLACES.length)==0&&(defended&~fiefs)==0;
    }
}
