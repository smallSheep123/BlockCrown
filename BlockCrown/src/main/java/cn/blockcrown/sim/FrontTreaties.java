package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;

import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.FrontEvents.*;
import static cn.blockcrown.sim.WarCouncil.S;

/** Each pair keeps its own negotiating session. A counteroffer is a draft:
 * no money is charged until submission. Signed terms continue during review. */
final class FrontTreaties {
    private static final int[] SITE={9,23,28,40}, FALLBACK={11,19,32,44};
    private static final int[][] VALUES={{10,10,0,0,-10,20},{10,10,20,5,0,0},{5,18,-5,15,20,-20},{10,10,18,2,0,0}};
    static int a(int f){return WEST[f];}
    static int b(int f){return EAST[f];}
    static int land(int f){return SITE[f];}
    static int pair(int x,int y){return x>=0&&x<8&&rival(x)==y?front(x):-1;}
    static int a(Campaign c,int f){return c.compact.decrees.effective(a(f));}
    static int b(Campaign c,int f){return c.compact.decrees.effective(b(f));}
    static int pair(Campaign c,int x,int y){
        var d=c.compact.decrees;
        if(x!=d.effective(x)||y!=d.effective(y))return -1;
        return pair(d.original(x),d.original(y));
    }
    int term,day,score,wearA,wearB,next,asked;
    int draft,aidA,aidB,tried,reviewUntil;
    boolean delivered,reviewed,recorded;
    boolean valid(){
        return term>=0&&term<=3&&day>=0&&(term==0)==(day==0)&&score>=-100&&score<=100
            &&wearA==bound(wearA)&&wearB==bound(wearB)&&next>=0&&asked>=0&&asked<=3
            &&draft>=0&&draft<=3&&aidA>=0&&aidA<=5&&aidB>=0&&aidB<=5
            &&(tried&~14)==0&&reviewUntil>=0;
    }
    static boolean usable(Campaign c,int site){
        return c.domain.siege!=site&&c.domain.besieger(c,site)<0&&!c.war.burned(c,site);
    }
    int meeting(Campaign c,int f){
        if(usable(c,SITE[f]))return SITE[f];
        if(usable(c,FALLBACK[f]))return FALLBACK[f];
        int host=asked==2?a(c,f):b(c,f);
        int capital=WarRoutes.capital(c,host);
        return capital>=0?capital:CAPITAL[asked==2?a(f):b(f)];
    }
    private boolean owns(Campaign c,int f){
        int holder=c.sites.get(land(f)).faction;
        return holder==a(c,f)||holder==b(c,f);
    }
    /** The same territorial comparison feeds the vote preview and the transfer.
     * Only the two signatories can cede a village. Third-party flags stay put. */
    private int village(Campaign c,int f,int site,int original,int us,boolean sign){
        if(original<0)return 0;
        int now=c.sites.get(site).faction;
        if(now!=a(c,f)&&now!=b(c,f))return 0;
        int to=side(c,original);
        if(now==to)return 0;
        if(sign)c.war.cede(c,site,to);
        return us==to?15:-15;
    }
    private int territory(Campaign c,int f,int t,int us,boolean sign){
        if(f==2){
            if(t==2)return village(c,f,29,4,us,sign);
            if(t==3)return 0;
            return village(c,f,28,4,us,sign)+village(c,f,29,4,us,sign)+village(c,f,32,5,us,sign);
        }
        int original=switch(f){
            case 0->t==1?2:t==3?0:-1;
            case 1->t==3?3:1;
            case 3->t==3?-1:6;
            default->-1;
        };
        if(sign&&f==0&&t==3&&owns(c,f)){
            c.compact.congress.adopt(land(f),a(c,f));
            if(c.war.goal(b(c,f),a(c,f))==land(f))c.war.claim(b(c,f),a(c,f),-1);
        }
        return village(c,f,land(f),original,us,sign);
    }
    private boolean accounts(Campaign c){
        return delivered||c.war.nations[a(c,2)].wear>=65&&c.war.nations[b(c,2)].wear>=65;
    }
    int fallback(Campaign c,int f){
        int delta=c.war.score(a(c,f),b(c,f));
        return switch(f){
            case 0->Math.abs(delta)<(delivered?30:20)?1:2;
            case 1->{int cut=delivered?25:15;yield delta>=cut?2:delta<=-cut?3:1;}
            case 2->accounts(c)?1:delta>=25?3:2;
            default->Math.abs(delta)>=(delivered?35:25)?3:delivered||host(c)?1:2;
        };
    }
    private static boolean host(Campaign c){return c.fronts.ropes()>=0&&c.fronts.ropes()<=2;}
    private boolean member(Campaign c,int f){return c.career.realm==a(c,f)||c.career.realm==b(c,f);}
    private boolean witness(Campaign c,int f,int t){
        int published=c.compact.published(f);
        return t==1&&published>0&&c.day()<published+7;
    }
    private int proposal(Campaign c,int f,int t){
        if(witness(c,f,t)||!member(c,f)||c.career.rank==7)return 50;
        return c.compact.proposal(c,c.career.realm,false);
    }
    private String blocked(Campaign c,int f,int t){
        if(reviewUntil>0&&t!=1)return "重议只受理"+FrontReport.LABEL[treaty(f)][0];
        if((tried&1<<t)!=0)return "本会期已提出";
        if(!witness(c,f,t)){
            if(member(c,f)){
                if(c.career.rank<3)return "本国代表须队正以上";
                if(proposal(c,f,t)<35)return "提案值未达 35 点";
            }else if(c.renown<20)return "中立调停需声望 20 点";
        }
        if(t==1&&!c.compact.publicCase(f)&&fallback(c,f)!=1&&!(f==3&&host(c)))return switch(f){
            case 0->"战争分绝对值须低于 "+(delivered?30:20)+" 点";
            case 1->"战争分绝对值须低于 "+(delivered?25:15)+" 点";
            case 2->"请送达第九页，或等双方厌战均达 65 点";
            default->"需阿莉芙主持，或已送证且未达易主界限";
        };
        if(f==0&&t==3&&c.war.nations[a(c,f)].treasury<5*S)return c.country(a(c,f))+"国库不足 "+5*S+" 银";
        if(f==2&&t==3&&c.war.score(a(c,f),b(c,f))<25)return c.country(a(c,f))+"战争分未达 25 点";
        return "";
    }
    int acceptance(Campaign c,int f,int t,boolean first){
        int us=first?a(c,f):b(c,f),them=first?b(c,f):a(c,f);
        int value=VALUES[f][(t-1)*2+(first?0:1)]+territory(c,f,t,us,false);
        int result=c.compact.terms(c,us,them,value);
        if(f==2&&first&&c.compact.estates.indemnity())result+=15;
        if(reviewUntil>0){
            int current=c.war.nations[us].wear;
            int before=Math.max(current,first?wearA:wearB);
            int relation=c.war.relation(us,them);
            result+=Math.floorDiv(3*before-2*(first?score:-score)+relation,5)
                   -Math.floorDiv(3*current-2*c.war.score(us,them)+relation,5);
        }
        int published=c.compact.published(f);
        return result+(published>0&&c.day()<published+28?20:0);
    }
    private int offered(Campaign c,int f,int t,boolean first){
        return acceptance(c,f,t,first)+4*(first?aidA:aidB);
    }
    private boolean agrees(Campaign c,int f,boolean first){
        return ownSeat(c,first?a(c,f):b(c,f))||offered(c,f,draft,first)>=50;
    }
    private static boolean ownSeat(Campaign c,int side){return c.career.rank==7&&c.career.realm==side;}
    private String offer(Campaign c,int f,int t,boolean first){
        int side=first?a(c,f):b(c,f);
        return ownSeat(c,side)?"由你决定":offered(c,f,t,first)+" 点";
    }
    private String acceptanceLine(Campaign c,int f,int t){
        return c.country(a(c,f))+"接受值"+(ownSeat(c,a(c,f))?"":" ")+offer(c,f,t,true)+"，"+
            c.country(b(c,f))+"接受值"+(ownSeat(c,b(c,f))?"":" ")+offer(c,f,t,false);
    }
    private int sponsor(Campaign c,int f,boolean pledge){
        if(witness(c,f,draft))return 0;
        if(!member(c,f))return c.renown>=60?0:S/2;
        return pledge?0:Math.max(0,(54-proposal(c,f,draft))/5)*S;
    }
    private int advance(Campaign c){return c.compact.broken>=5?2*S:0;}
    private int price(Campaign c,int f,boolean pledge){
        return sponsor(c,f,pledge)+advance(c)+(aidA+aidB)*S;
    }
    void lines(Campaign c,int f,List<String> out){
        if(member(c,f)&&c.career.rank>=3&&c.career.rank<7)out.addAll(c.compact.proposalRows(c,c.career.realm,false));
        if(reviewUntil>0)out.add("和约早就签了。可你带来了新的证词，两边答应坐下来再听一遍。");
        if(delivered)out.add(BookRows.line("已送达的旁证",FrontReport.EVIDENCE[f]));
        out.add(member(c,f)&&c.career.rank==7?"你可直接决定本国是否同意，对方接受值须达 50 点。":"双方接受值均须达到 50 点。");
        if(draft>0){
            out.add(BookRows.line("选定条款",FrontReport.LABEL[treaty(f)][draft-1]));
            out.add(FrontReport.TERMS[f][draft-1]);
            out.add(BookRows.line(c.country(a(c,f))+"接受值",offer(c,f,draft,true)));
            out.add(BookRows.line(c.country(b(c,f))+"接受值",offer(c,f,draft,false)));
            out.add(BookRows.line(member(c,f)?"提案出资":"调停礼金",sponsor(c,f,false)+" 银"));
            out.add(BookRows.line("破约预付款",advance(c)+" 银"));
            out.add(BookRows.line("补偿"+c.country(a(c,f)),aidA*S+" 银"));
            out.add(BookRows.line("补偿"+c.country(b(c,f)),aidB*S+" 银"));
            out.add(BookRows.line("直接提交需付",price(c,f,false)+" 银"));
            out.add("提交即付，拒签不退。每项条款每会期可提交一次。");
        }
    }
    Stories.Option[] options(Campaign c,int f,Event e){
        int n=treaty(f),id=BASE+n,rev=e.edition;
        String at=here(c,meeting(c,f))?"":"请到"+c.sites.get(meeting(c,f)).name;
        List<Stories.Option> list=new ArrayList<>();
        if(draft==0){
            if(!delivered&&c.compact.witnessed(f))list.add(option(id,rev,4,"送交"+FrontReport.EVIDENCE[f],"影响默认和约",at));
            for(int t=1;t<=(reviewUntil==0?3:1);t++){
                String hint=FrontReport.TERMS[f][t-1]+"。"+acceptanceLine(c,f,t);
                list.add(option(id,rev,t,FrontReport.LABEL[n][t-1],hint,at.isEmpty()?blocked(c,f,t):at));
            }
        }else{
            String lock=at.isEmpty()?blocked(c,f,draft):at;
            for(int i=0;i<2;i++){
                int units=i==0?aidA:aidB;
                String name=c.country(i==0?a(c,f):b(c,f));
                list.add(option(id,rev,5+i*2,"补偿"+name,"多付 "+S+" 银，"+(ownSeat(c,i==0?a(c,f):b(c,f))?"本国仍由你决定":"接受值 +4 点")+"，上限 "+5*S+" 银",units==5?"已达上限":at));
                if(units>0)list.add(option(id,rev,6+i*2,"调减"+name+"补偿","少付 "+S+" 银，"+(ownSeat(c,i==0?a(c,f):b(c,f))?"本国仍由你决定":"接受值 −4 点"),at));
            }
            int cost=price(c,f,false);
            list.add(option(id,rev,9,"提交"+FrontReport.LABEL[n][draft-1],"支付 "+cost+" 银，拒签不退",lock.isEmpty()?missing(c,cost):lock));
            if(member(c,f)&&proposal(c,f,draft)<50){
                int bonded=price(c,f,true);
                list.add(option(id,rev,10,"立军令状","支付 "+bonded+" 银，拒签则威望 −10 点",lock.isEmpty()?missing(c,bonded):lock));
            }
            list.add(option(id,rev,11,"返回条款","不支付银币",at));
        }
        return list.toArray(Stories.Option[]::new);
    }
    void reset(){draft=aidA=aidB=0;}
    void choose(Campaign c,int f,int act){
        switch(act){
            case 1,2,3->draft=act;
            case 4->delivered=true;
            case 5->aidA++;
            case 6->aidA--;
            case 7->aidB++;
            case 8->aidB--;
            case 9,10->{
                int t=draft;
                boolean pledge=act==10,accepted=agrees(c,f,true)&&agrees(c,f,false);
                tried|=1<<t;
                int cost=price(c,f,pledge);
                c.gold-=cost;
                c.war.nations[a(c,f)].treasury+=aidA*S;
                c.war.nations[b(c,f)].treasury+=aidB*S;
                reset();
                if(accepted)sign(c,f,t,true);
                else{
                    if(pledge)c.career.influence=Math.max(0,c.career.influence-10);
                    boolean alternative=false;
                    for(int other=1;other<=3;other++)if(blocked(c,f,other).isEmpty()){alternative=true;break;}
                    c.note(FrontLines.refusal(f,alternative));
                }
            }
            case 11->reset();
        }
    }
    void expire(Campaign c,int f){
        if(reviewUntil>0){reject(c,f);return;}
        int t=fallback(c,f);
        boolean exhausted=c.war.nations[a(c,f)].wear>=60&&c.war.nations[b(c,f)].wear>=60;
        if(exhausted||((asked&1)!=0||acceptance(c,f,t,true)>=50)&&((asked&2)!=0||acceptance(c,f,t,false)>=50))sign(c,f,t,false);
        else reject(c,f);
    }
    private void reject(Campaign c,int f){
        int n=treaty(f);
        boolean review=reviewUntil!=0;
        next=c.day()+(!c.compact.publicCase(f)&&(c.war.nations[a(c,f)].food<10||c.war.nations[b(c,f)].food<10)?7:28);
        reviewUntil=asked=0;reset();
        c.fronts.finish(c,n,0,0,review?"他们承认你说的是实话，可谁也不肯改，还是照旧约办。":FrontLines.line(n,4));
    }
    private static void transfer(Campaign c,int from,int to,int silver){
        var payer=c.war.nations[from];
        int amount=Math.min(silver,payer.treasury);
        payer.treasury-=amount;c.war.nations[to].treasury+=amount;
    }
    private void claim(Campaign c,int f){
        if(!owns(c,f))return;
        int side=c.sites.get(land(f)).faction;
        c.war.claim(side==a(c,f)?b(c,f):a(c,f),side,land(f));
    }
    private void replace(Campaign c,int f){
        // An interpreter can reopen the river talks after a war resumes.
        // Replacing open passage with a toll cannot retain free trade.
        if(f==1&&term==1)c.war.trade(c,a(c,f),b(c,f),-1);
        if(f==2&&term==2)c.war.lease(c,29,-1,0);
        if(f==0&&term==2||f==1&&term==3||f==3&&term==3){
            if(c.war.goal(a(c,f),b(c,f))==land(f))c.war.claim(a(c,f),b(c,f),-1);
            if(c.war.goal(b(c,f),a(c,f))==land(f))c.war.claim(b(c,f),a(c,f),-1);
        }
    }
    boolean accepts(Campaign c,int f,int t){
        return t>=1&&t<=3&&acceptance(c,f,t,true)>=50&&acceptance(c,f,t,false)>=50;
    }
    void restore(Campaign c,int f){
        int a=a(c,f),b=b(c,f);
        if(term<=0||!c.domain.hostile(a,b))return;
        // Restore the existing instrument. Its prepaid silver, tribute calendar
        // and remaining lease are not a new signing bonus.
        c.war.peace(c,a,b,16*7);
        territory(c,f,term,a,true);
        if(f==0&&term==2||f==1&&term==3||f==3&&term==3)claim(c,f);
    }
    boolean best(Campaign c,int f,boolean sign){
        if(term<=0||!c.domain.hostile(a(c,f),b(c,f))||!accepts(c,f,1))return false;
        if(sign){
            if(term==1)restore(c,f);
            else settle(c,f,1);
        }
        return true;
    }
    private void settle(Campaign c,int f,int t){
        WarCouncil w=c.war;
        int a=a(c,f),b=b(c,f);
        if(term!=0&&term!=t)replace(c,f);
        score=w.score(a,b);wearA=w.nations[a].wear;wearB=w.nations[b].wear;
        day=c.day();term=t;asked=reviewUntil=0;reset();
        int weeks=c.renown>=60||c.compact.choice(KING[a(f)],3)>0&&c.compact.choice(KING[b(f)],3)>0?64:16;
        w.peace(c,a,b,weeks*7);
        territory(c,f,t,a,true);
        if(t==1)w.relate(a,b,25);
        switch(f){
            case 0->{
                if(t==1)w.trade(c,a,b,0);
                if(t==2)claim(c,f);
                if(t==3){transfer(c,a,b,5*S);food(c,b,40);}
            }
            case 1->{
                c.routes.ratified();
                if(t==1)w.trade(c,a,b,0);
                if(t==2)w.relate(a,b,5);
                if(t==3)claim(c,f);
            }
            case 2->{
                c.fronts.blockade=0;
                if(t==1)w.transfer(c,a,b,5,c.fronts.publicStamp?14:28);
                if(t==2){
                    if(c.sites.get(29).faction==a)w.lease(c,29,b,c.fronts.publicStamp?112:224);
                    w.nations[a].loyalty=bound(w.nations[a].loyalty-10);
                }
                if(t==3)w.nations[b].discord=bound(w.nations[b].discord+15);
            }
            case 3->{
                if(t==1){w.trade(c,a,b,0);c.fronts.gateChoice(c);}
                if(t==2)w.relate(a,b,10);
                if(t==3)claim(c,f);
            }
        }
    }
    private void sign(Campaign c,int f,int t,boolean player){
        boolean review=reviewUntil>0;
        settle(c,f,t);
        int n=treaty(f);
        String echo=review?"新约签好了，压在旧约上头。旧的没撕，往后照新的办。":FrontLines.line(c,n,player?t:5);
        c.fronts.finish(c,n,player?t:0,t,RanksTalk.plus(FrontReport.LABEL[n][t-1],echo));
    }
    void income(Campaign c,int f){
        int elapsed=WarCouncil.week(c)-1-(day-1)/7;
        int a=a(c,f),b=b(c,f);
        if(elapsed<1||c.domain.hostile(a,b)||c.war.suspended(a,b))return;
        switch(f){
            case 0->{if(term==1){food(c,0,3);food(c,2,3);}}
            case 1->{if(term==2){c.war.nations[a].treasury+=3*S/10;food(c,b,2);}}
            case 2->{if(term==2&&elapsed<=(c.fronts.publicStamp?16:32)&&
                    c.sites.get(29).faction==a&&c.war.ownerOfRevenue(c,29)==b)food(c,a,4);}
            case 3->{if(term==2&&elapsed%16==0)transfer(c,b,a,2*S);}
        }
    }
}
