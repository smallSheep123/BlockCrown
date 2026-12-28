package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.S;

/** The treaty, its witnesses and the civil consequences of the campaign.
 * Indexed facts are stable save fields. Reports have a bounded lifetime; commitments do not.
 * A player's published evidence, a signed settlement and a truce are three distinct events. */
public final class Compact {
    public int kept,broken,care,profit,copies;
    public int[] prestige=new int[16];
    private int publicCopies,extorted;
    public int[] buyer=new int[4];
    // Low four bits are the pending copy (one-based). Upper bits distinguish
    // a fresh confirmation from a delayed reply to an earlier warning.
    int confirmCopy,confirmUntil;
    public int[] standing=new int[9],suspicion=new int[9];
    private int[] seals=new int[8],publication=new int[4],state=new int[4],lastMajor=new int[9];
    // An original and a corroborating confession are separate items. Keep
    // older, independently sourced testimony intact after a recantation.
    private int[] exhibits=new int[8],supporting=new int[8];
    private int corroborated,posted,discarded,bribed;
    static final int OPEN=1,SOLD=2,HELD=3;
    private int[] status=new int[16],back=new int[16],captor=new int[16],assisted=new int[16];
    static final int PRISON=1,EXILE=2,RETIRED=3,HOUSE=4;
    private int[] esteem=fill(48,40),stones=new int[48],choice=new int[16];
    private long service;
    private int[] deferred=new int[48];
    public Bulletins bulletins=new Bulletins();
    public Estates estates=new Estates();
    public Congress congress=new Congress();
    public Decrees decrees=new Decrees();

    static int[] fill(int n,int value){int[] a=new int[n];Arrays.fill(a,value);return a;}
    public void news(Campaign c,int side,int site,String title,String text){
        bulletins.post(c,side,site,title,text);
    }
    public boolean free(Campaign c,int side){
        return side>=0&&side<9&&lastMajor[side]!=WarCouncil.week(c);
    }
    public boolean reserve(Campaign c,int side){
        if(!free(c,side))return false;
        lastMajor[side]=WarCouncil.week(c);return true;
    }
    public void reputation(int side,int delta){
        if(side>=0&&side<9)standing[side]=signed(standing[side]+delta);
    }
    public void change(int hero,int act,int answer){
        if(hero<0||hero>=16||act<1||act>3||answer<1||answer>7)return;
        int shift=3*(act-1);
        choice[hero]=(choice[hero]&~(7<<shift))|(answer<<shift);
    }
    public int choice(int hero,int act){
        return hero<0||hero>=16||act<1||act>3?0:(choice[hero]>>(3*(act-1)))&7;
    }
    static boolean has(int mask,int bit){return (mask&(1<<bit))!=0;}
    public void testimony(Campaign c,int f){
        if(f>=0&&f<4)corroborated|=1<<f;
    }
    public boolean witnessed(int f){return f>=0&&f<4&&has(corroborated,f);}
    public int published(int f){return f>=0&&f<4?publication[f]:0;}
    public boolean publicCase(int f){return published(f)>0;}
    public int publicCount(){int n=0;for(int day:publication)if(day>0)n++;return n;}
    public void copy(int side){if(side>=0&&side<8&&!has(discarded,side))copies|=1<<side;}
    public void trace(int side,int quality){
        if(side>=0&&side<8)seals[side]=Math.max(seals[side],Math.min(2,quality));
    }
    public void downgrade(int side){seals[side]=Math.min(seals[side],1);}
    void exhibit(int side,int points,int extra){exhibits[side]=points;supporting[side]=extra;}
    private int strength(int side){return Math.max(seals[side]+supporting[side],exhibits[side]);}
    public int proof(int side){return side<0||side>=8?0:Math.min(2,strength(side));}
    public int weight(int f){
        return f<0||f>=4?0:strength(WEST[f])+strength(EAST[f])+(witnessed(f)?1:0);
    }
    public int outcome(int f){return state[f];}
    public boolean canShow(Campaign c,int f){
        return f>=0&&f<4&&state[f]==0&&proof(WEST[f])>0&&proof(EAST[f])>0&&
            (weight(f)>=3||c.renown>=40);
    }
    public void suppress(int side){
        int f=front(side);
        if(f>=0&&state[f]==0)state[f]=HELD;
    }
    public boolean publish(Campaign c,int f){
        if(!canShow(c,f))return false;
        state[f]=OPEN;publication[f]=c.day();kept++;
        c.stories.tasks.hearing(c,f);
        int a=decrees.effective(WEST[f]),b=decrees.effective(EAST[f]);
        if(!c.fronts.signed(f)&&!finalPeace()){
            c.war.nations[a].wear=bound(c.war.nations[a].wear+10);
            c.war.nations[b].wear=bound(c.war.nations[b].wear+10);
            c.war.pause(c,a,b,28);
        }
        c.fronts.hearing(c,f);
        return true;
    }
    public void dispose(Campaign c,int f,int buyer){
        if(!canShow(c,f))return;
        int a=WEST[f],b=EAST[f];
        buyer=decrees.original(buyer);
        if(buyer==a||buyer==b){
            state[f]=SOLD;profit++;this.buyer[f]=buyer+1;
            c.gold+=2*S;
            var court=c.war.nations[decrees.effective(buyer)];
            court.authority=bound(court.authority+10);
            reputation(decrees.effective(buyer==a?b:a),-20);
        }else{
            state[f]=HELD;broken++;profit++;
            for(int power:new int[]{decrees.effective(a),decrees.effective(b)})suspicion[power]=bound(suspicion[power]+20);
            bribed|=(1<<a)|(1<<b);
        }
    }
    public boolean coerced(int side){return has(bribed,decrees.original(side));}
    void inherit(int side){
        standing[CROWN]=standing[side];suspicion[CROWN]=suspicion[side];
        lastMajor[CROWN]=Math.max(lastMajor[CROWN],lastMajor[side]);
        for(int i=0;i<captor.length;i++)if(captor[i]==side&&status[i]==PRISON)captor[i]=CROWN;
    }
    public int posted(){return posted;}
    public boolean exposed(int side){return has(publicCopies,side);}
    public boolean paid(int side){return has(extorted,side);}
    public int discarded(){return discarded;}
    public boolean reveal(Campaign c,int mode,int side){
        if(side<0||side>=8||!has(copies,side)||has(posted,side)||Integer.bitCount(copies|discarded)<2)return false;
        if(mode==3){
            discarded|=1<<side;copies&=~(1<<side);reputation(decrees.effective(side),25);
        }else if(mode==1){
            if(has(extorted,side)){broken++;bribed|=1<<side;}
            boolean first=publicCopies==0;
            if(first)kept++;
            for(int i=0;i<CROWN;i++)if(first||i==side){
                var n=c.war.nations[decrees.effective(i)];
                n.loyalty=bound(n.loyalty-5);n.wear=bound(n.wear+(first?10:3));
            }
            publicCopies|=1<<side;posted|=1<<side;
        }else if(mode==2&&!has(extorted,side)){
            extorted|=1<<side;profit++;c.gold+=S;
            var n=c.war.nations[decrees.effective(side)];n.treasury=Math.max(0,n.treasury-S);trust(c,n.ruler,-20);
        }else return false;
        return true;
    }
    public int terms(Campaign c,int a,int b,int value){
        return c.war.acceptance(c,a,b,value)+(kept>=5?10:0)+(Integer.bitCount(copies)>=4?10:0)
            +c.stories.tasks.bonus(c,true);
    }
    private int confidence(Campaign c,int side){
        int lord=c.war.nations[side].ruler;
        return lord>=0?c.audience.bonds[lord].trust*5:standing[side];
    }
    private int bonus(int rank){return switch(rank){case 3->5;case 4->10;case 5->20;case 6,7->25;default->0;};}
    public int proposal(Campaign c,int side,boolean conflict){
        return (int)Math.floor(confidence(c,side)*.35+c.renown*.25+c.career.merit*.15)
            +bonus(c.career.rank)+Math.min(20,5*weight(front(decrees.original(side))))-(conflict?15:0)
            +(decrees.bond[side]>=5*S?10:0)+c.honour.proposal(c)+c.relations.proposal(c,side);
    }
    public String proposalText(Campaign c,int side,boolean conflict){
        return BookRows.plain(String.join("，",proposalRows(c,side,conflict)));
    }
    List<String> proposalRows(Campaign c,int side,boolean conflict){
        int lord=c.war.nations[side].ruler;
        List<String> rows=new ArrayList<>();
        rows.add(BookRows.line(conflict?"有分歧时的提案值":"提案值",proposal(c,side,conflict)+" 点"));
        rows.add(lord>=0?BookRows.line("执政者交情",c.audience.bonds[lord].trust+"（折 "+confidence(c,side)+"）×35%"):
            BookRows.line("国家声誉",confidence(c,side)+"×35%"));
        rows.add(BookRows.line("声望",c.renown+" 点 × 25%"));
        rows.add(BookRows.line("军功",c.career.merit+" 点 × 15%"));
        rows.add(BookRows.line("职位加成","+"+bonus(c.career.rank)+" 点"));
        rows.add(BookRows.line("案证加成","+"+Math.min(20,5*weight(front(decrees.original(side))))+" 点"));
        if(conflict)rows.add(BookRows.line("性格分歧","−15 点"));
        if(decrees.bond[side]>=5*S)rows.add(BookRows.line("国债加成","+10 点"));
        int word=c.honour.proposal(c),rivalry=c.relations.proposal(c,side);
        if(word!=0)rows.add(BookRows.line("守信影响",(word>0?"+":"")+word+" 点"));
        if(rivalry!=0)rows.add(BookRows.line("宿怨影响",rivalry+" 点"));
        return rows;
    }

    public boolean absent(Campaign c,int hero){
        return hero>=0&&hero<16&&status[hero]!=0&&(back[hero]<0||c.day()<back[hero]);
    }
    public int detained(int hero){return status[hero];}
    int returnDay(int hero){return back[hero];}
    public int holder(int hero){return captor[hero];}
    public void detain(Campaign c,int hero,int captorSide,int days){
        if(hero<0||hero>=16||absent(c,hero))return;
        captor[hero]=captorSide;
        absentUntil(c,hero,PRISON,Math.max(1,days));
    }
    public void absentUntil(Campaign c,int hero,int condition,int days){
        if(hero<0||hero>=16)return;
        status[hero]=condition;back[hero]=days<0?-1:c.day()+days;
        Party p=lord(c,hero);
        if(p!=null){
            if(c.career.attached>=0&&c.career.attached<c.parties.size()&&c.parties.get(c.career.attached)==p)
                c.career.detach();
            p.path.clear();p.destination=-1;p.camp=-1;p.intent=Strategy.REST;
            c.war.reserveExile(c,hero);
        }
    }
    public void release(int hero){
        if(hero<0||hero>=16)return;
        status[hero]=back[hero]=captor[hero]=0;
    }
    public void ruler(Campaign c,int side,int hero){
        if(side<0||side>=8||hero<0||hero>=16||hero/2!=side)return;
        Party p=lord(c,hero);
        if(p==null||p.faction!=side)return;
        c.war.nations[side].ruler=hero;
        if(status[hero]==RETIRED||status[hero]==HOUSE)release(hero);
        Site s=c.sites.get(CAPITAL[side]);
        if(s.faction==side&&s.lord!=HOLDER)s.lord=hero;
    }
    public int actor(Campaign c,int requested){
        if(requested<0||requested>=16)return -1;
        int side=decrees.effective(requested/2);
        for(int turn=0;turn<2;turn++){
            int id=requested^turn;
            Party p=lord(c,id);
            if(p!=null&&p.faction==side&&!absent(c,id))return id;
        }
        return -1;
    }
    public boolean finalPeace(){return congress.pact;}
    public boolean allied(int a,int b){return congress.allied(a,b);}
    public boolean budgetFrozen(Campaign c,int side){return estates.frozen(c,side);}
    public boolean draftFrozen(Campaign c,int site){return estates.stopped(c,site)||decrees.exempt(c,site)||decrees.autonomous(site);}
    public int grainPercent(Campaign c,int side){
        return congress.grain(c,side)*decrees.grain(side)/100;
    }
    public int popularity(int site){return esteem[site];}
    public void aided(int site){if(site>=0&&site<48)service|=1L<<site;}
    public boolean served(int site){return site>=0&&site<48&&(service&1L<<site)!=0;}
    public void localAid(Campaign c,int site,int amount){
        if(site<0||site>=esteem.length)return;
        esteem[site]=bound(esteem[site]+amount);
        if(amount>=10)service|=1L<<site;
    }
    public int stone(int site){return site>=0&&site<48?stones[site]:0;}
    public void burn(Campaign c,int site){
        if(site<0||site>=48)return;
        deferred[site]=Math.max(c.day()+56,deferred[site]);
        if(stones[site]!=1)return;
        stones[site]=0;
        var s=c.sites.get(site);
        news(c,s.faction,site,"焚毁失石",s.name+"遭了火。居民把献出的冠石取了回去，石头熏得漆黑。");
    }
    void defer(Campaign c,int site){
        deferred[site]=c.day()+112;localAid(c,site,3);
    }
    public boolean offered(Campaign c,int site){
        return site>=0&&site<48&&stones[site]==0&&(service&1L<<site)!=0&&esteem[site]>=60&&deferred[site]<=c.day()&&!c.war.burned(c,site);
    }
    public void collect(Campaign c,int site,int kind){
        if(site<0||site>=48||kind<0||kind>2)return;
        if(kind>0&&(stones[site]!=0||c.war.unsettled(site)))return;
        if(kind==1&&!offered(c,site))return;
        if(kind==2){
            Site s=c.sites.get(site);
            if(!controls(c,site)||c.career.rank!=7)return;
            var n=c.war.nations[s.faction];
            n.authority=bound(n.authority+5);
            c.war.allegiance(site,-20);
        }
        if(kind==0){
            if(stones[site]!=2||!controls(c,site))return;
            c.war.allegiance(site,10);
            var n=c.war.nations[c.sites.get(site).faction];n.authority=bound(n.authority-5);
        }
        if(kind==2||kind==0)c.honour.mark(c,Honour.CARE,kind==2?-2:2,c.sites.get(site).name+(kind==2?"强取冠石":"归还冠石"));
        stones[site]=kind;
        if(kind==1&&stones(c,1,false)==10)news(c,-1,site,"十块冠石","各地献来的冠石已有十块。摆在一起颜色各不相同，石匠正发愁怎么拼。");
        if(kind==2&&stones(c,2,true)==stones(c,1,true)+1)news(c,-1,site,"强取冠石","强取来的冠石已经比献来的多了。王冠上添了石头，上门献石的人却越来越少。");
    }
    public boolean controls(Campaign c,int site){
        if(site<0||site>=c.sites.size()||decrees.autonomous(site))return false;
        Site s=c.sites.get(site);
        return s.lord==HOLDER||c.career.rank==7&&s.faction==c.career.realm;
    }
    public int stones(Campaign c,int kind,boolean controlled){
        int n=0;
        for(int i=0;i<stones.length;i++)if(stones[i]==kind&&(!controlled||controls(c,i)))n++;
        return n;
    }
    public int revealed(){return Integer.bitCount(publicCopies);}
    public void conquered(Campaign c,int site,int oldSide,int newSide,boolean player){
        conquered(c,site,oldSide,newSide,player,Dispatches.Entry.ASSAULT);
    }
    void conquered(Campaign c,int site,int oldSide,int newSide,boolean player,Dispatches.Entry cause){
        if(oldSide==newSide)return;
        decrees.occupied(site);
        if(newSide==7)c.fronts.victory(c,7);
        if(player){
            for(int i=0;i<CROWN;i++)if(site==CAPITAL[i])copy(i);
            localAid(c,site,-5);
        }
        if(oldSide==c.career.realm)decrees.defeat(c,site);
        estates.loss(c,oldSide,site);
        Dispatches.of(c).taken(c,site,oldSide,newSide,cause,player);
    }
    public void battle(Campaign c,Party p,boolean won,int chief,FieldDeeds deeds){
        if(deeds!=null&&deeds.savedLord()>=0&&deeds.savedLord()<16&&deeds.cover()>0)
            assisted[deeds.savedLord()]=1;
        if(won&&chief>=0&&chief<16)prestige[chief]=bound(prestige[chief]+3);
        if(won&&p.kind==NOBLE&&p.hero>=0&&p.hero<16)prestige[p.hero]=bound(prestige[p.hero]-3);
    }
    public int savedLords(){
        int total=0;for(int n:assisted)if(n>0)total++;return total;
    }
    public boolean canSpare(Party p){return p.kind==NOBLE&&p.hero>=0&&p.hero<16&&assisted[p.hero]==1;}
    public void spare(int hero){assisted[hero]=2;}

    public void day(Campaign c){
        for(int i=0;i<16;i++)if(status[i]!=0&&back[i]>=0&&back[i]<=c.day())release(i);
        for(int site=0;site<48;site++)if(stones[site]==1&&c.war.burned(c,site))burn(c,site);
        decrees.day(c);
        congress.day(c);
    }
    public void week(Campaign c){
        estates.week(c);
        congress.week(c);
        decrees.week(c);
    }
    public boolean attention(Campaign c){return estates.attention(c)||congress.attention(c)||decrees.attention(c);}
    public void frontList(Campaign c,List<Entry> out){estates.list(c,out);congress.list(c,out);}
    public Sheet frontPage(Campaign c,int id){return id<620?estates.page(c,id):congress.page(c,id);}
    public void frontChoose(Campaign c,int id,int action){
        if(id<620)estates.choose(c,id,action);
        else congress.choose(c,id,action);
    }
    private static boolean size(int[] data,int n){return data!=null&&data.length==n;}
    private static boolean within(int[] data,int n,int lo,int hi){
        if(!size(data,n))return false;
        for(int v:data)if(v<lo||v>hi)return false;
        return true;
    }
    public boolean valid(Campaign c){
        if(!within(standing,9,-100,100)||!within(suspicion,9,0,100)||!within(esteem,48,0,100)||
            !within(stones,48,0,2)||!within(deferred,48,0,Integer.MAX_VALUE)||!within(seals,8,0,2)||!within(exhibits,8,0,4)||!within(supporting,8,0,2)||!within(assisted,16,0,2)||
            !within(state,4,0,3)||!within(buyer,4,0,8)||!within(publication,4,0,c.day())||!within(status,16,0,4)||
            !within(captor,16,-1,8)||!within(back,16,-1,Integer.MAX_VALUE)||!size(prestige,16)||
            !within(choice,16,0,511)||!size(lastMajor,9)||((copies|discarded|bribed)&~255)!=0||
            (copies&discarded)!=0||(publicCopies&~posted)!=0||(posted&~copies)!=0||(corroborated&~15)!=0||
            kept<0||broken<0||care<0||profit<0)return false;
        for(int i=0;i<4;i++)if((state[i]==OPEN)!=(publication[i]>0))return false;
        return bulletins!=null&&bulletins.valid(c)&&estates!=null&&estates.valid(c)&&
            congress!=null&&congress.valid(c)&&decrees!=null&&decrees.valid(c);
    }
}
