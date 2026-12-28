package cn.blockcrown.sim;

import java.util.List;
import java.util.Objects;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.CampaignVoices.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** A ticket into an existing national offensive. It owns no troops, clocks,
 * target list or other mutable resources belonging to the field armies. */
final class CampaignCouncil {
    static final int TENT=211, AFTER=212;
    private static final int WON=1, LOST=2, CHANGED=3, PEACEFUL=4;
    private static final int RECRUIT=4, ADVANCE=5;
    private static final class March {
        int side,foe,goal,chief,wing=-1,rank,opened,departure,actor=-1,companion=-1;
        int answer,scout,guards,wall=-1,recorded,extra,post=-1;
        int result,end,notice,credit=-1,attended,mainLoss,wingLoss;
        int issuer=-1,recall;
        boolean direct,names,alias,recalled,tomorrow,surrendered,urgent,wheel;
        boolean openedGate,engaged,turnedBack,treaty;
        int band(){return rank<3?0:rank==3?1:rank==4?2:rank<7?3:4;}
        String who(){return chief<0?"副将":LORDS[chief];}
        String city(Campaign c){return Folio.site(c,goal);}
        String fmt(Campaign c,String v){return v.replace("{城}",city(c)).replace("{将}",who());}
        boolean present(int id){return (attended&1<<id)!=0;}
        boolean valid(Campaign c,boolean finished){
            if(!WarCouncil.side(side)||!pair(side,foe)||!site(goal)||goal>=c.sites.size()||
                chief!=WarPlans.DEPUTY&&!hero(chief)||wing!= -1&&(!hero(wing)||wing==chief)||
                rank<1||rank>7||side==CROWN&&rank!=7||opened<1||opened>c.day()||
                departure<opened||departure>opened+10||actor< -1||actor>=LORDS.length||
                issuer< -1||issuer>=LORDS.length||recall<0||recall>2||urgent&&!direct||
                tomorrow&&scout!=1||surrendered&&(presentBattle||result!=WON||engaged||openedGate)||
                openedGate&&(presentBattle||result!=WON||engaged)||treaty&&result!=PEACEFUL||
                turnedBack&&(result!=LOST||engaged||presentBattle||credit>=0||wheel)||
                recall!=0&&result!=CHANGED||wheel&&(rank!=4||credit>=0||!(answer==1&&result==LOST||answer==2&&result==WON))||
                companion< -1||companion>=3||answer<0||answer>3||scout<0||scout>3||
                guards<0||guards>60||wall< -1||wall>100||post!= -1&&!site(post)||
                recorded<0||recorded>3||extra<0||extra>1||attended<0||attended>7||
                credit< -1||credit>=LORDS.length||mainLoss<0||mainLoss>128||wingLoss<0||wingLoss>128||
                direct&&(answer!=0||scout!=0||recorded!=0||extra!=0)||
                rank==7&&(recorded!=0||extra!=0)||
                (scout!=0&&(rank!=3||answer!=1))||recorded>0&&post<0||
                scout==0&&(guards>0||wall>=0)||scout==3&&(guards>0||wall>=0))return false;
            if(credit>=0&&(rank!=4||answer!=1&&answer!=2||result<=0||result>LOST))return false;
            if(!finished)return result==0&&end==0&&notice==0&&credit<0&&!names&&!alias;
            return result>=WON&&result<=PEACEFUL&&end>=opened&&end<=c.day()&&notice>=0&&notice<=3&&
                (!names||result==WON&&rank<7&&(presentBattle||surrendered))&&
                (notice==0||names)&&(notice!=2||hero(chief))&&(!alias||notice==3);
        }
        boolean presentBattle;
    }
    private March live,last;
    private int lastTent,lastNotice,rotation,revision,service=-1;
    private String rememberedCity="",rememberedChief="";
    private transient boolean directed;
    static CampaignCouncil of(Campaign c){return c.compact.decrees.orders.council;}
    private static boolean hero(int id){return id>=0&&id<LORDS.length;}
    static boolean speaking(Campaign c,int side,int who){
        if(!hero(who)||c.compact.absent(c,who)||c.war.nations[side].exile>c.day())return false;
        Party p=lord(c,who);
        return p!=null&&p.faction==side;
    }
    static int ruler(Campaign c,int side){
        int id=c.war.nations[side].ruler;
        return speaking(c,side,id)?id:-1;
    }
    static String chair(Campaign c,int side,int ruler){
        if(ruler>=0)return LORDS[ruler];
        return side==5&&c.war.nations[side].ruler<0?"行会代理":"临时执政";
    }
    private static int crownVoice(int id){
        for(int i=0;i<KING.length;i++)if(KING[i]==id)return i;
        return KING.length;
    }
    private static int generalVoice(int id){
        for(int i=0;i<GENERAL.length;i++)if(GENERAL[i]==id)return i;
        return GENERAL.length;
    }
    static String rulerText(Campaign c,int side,int entry,int site){
        int id=ruler(c,side);
        String v=entry<5?MOTION[crownVoice(id)][entry]:WRIT[entry-5];
        if(lostPass(c,side,id)){
            if(entry==0)v=NO_PASS[1];
            if(entry==1)v=NO_PASS[2];
            if(entry==4)v=NO_PASS[3];
        }
        return chair(c,side,id)+"："+v.replace("{城}",Folio.site(c,site));
    }
    private static boolean lostPass(Campaign c,int side,int hero){
        return hero==3&&c.sites.get(17).faction!=side;
    }
    private static boolean serving(Campaign c,int side){
        return WarCouncil.side(side)&&side==c.career.realm&&c.career.rank>0&&!c.career.rebel();
    }
    private static Party leader(Campaign c,March m){
        for(Party p:c.parties)if(p.faction==m.side&&WarPlans.officer(c,p)==m.chief&&available(c,p))return p;
        return null;
    }
    private static boolean chiefPresent(Campaign c,March m){
        return speaking(c,m.side,m.chief);
    }
    private static boolean current(Campaign c,March m){
        return m!=null&&serving(c,m.side)&&c.sites.get(m.goal).faction==m.foe&&
            c.domain.hostile(m.side,m.foe)&&!c.war.suspended(m.side,m.foe)&&
            c.war.nations[m.side].target==m.goal&&c.war.nations[m.side].general==m.chief;
    }
    private static boolean open(Campaign c,March m){
        return current(c,m)&&!m.direct&&c.day()<m.departure&&leader(c,m)!=null;
    }
    private static int bandmate(Campaign c,int start){
        for(int k=0;k<3;k++)if(ComradeLook.present(c,(start+k)%3))return (start+k)%3;
        return -1;
    }
    void direct(Campaign c,int side,int hero,int policy,int goal,int term){
        directed=true;
        try{
            if(hero>=0)c.war.lead(c,hero,policy,goal,term);
            else c.war.proposal(c,side,policy,goal,term);
            Nation n=c.war.nations[side];
            if(goal>=0&&(policy==TAKE||policy==SIEGE)&&n.target==goal){
                if(live==null||live.goal!=goal||live.side!=side)begin(c,side,goal);
                else if(!live.direct&&live.answer==0&&live.recorded==0&&live.extra==0)live.direct=true;
            }else if(live!=null&&live.side==side&&n.target!=live.goal)day(c);
        }finally{directed=false;}
    }
    /** The fief emergency order is a two-day override, not a replacement
     * for the nation's regular week-long decree or its muster date. */
    void urgent(Campaign c,int goal){
        int side=c.career.realm,foe=c.sites.get(goal).faction;
        if(!serving(c,side)||!pair(side,foe)||!c.domain.hostile(side,foe))return;
        Party chief=null;
        for(Party p:c.parties)if(p.faction==side&&p.kind==NOBLE&&available(c,p)&&
            (chief==null||p.hero==c.war.nations[side].general))chief=p;
        if(chief==null)return;
        if(service!=side){live=last=null;service=side;}
        if(live!=null)finish(c,CHANGED);
        March m=new March();
        m.goal=goal;m.side=side;m.foe=foe;m.rank=c.career.rank;m.chief=chief.hero;
        m.opened=m.departure=c.day();m.direct=m.urgent=true;m.actor=m.issuer=ruler(c,side);
        live=m;revision++;
    }
    private static boolean invested(Campaign c,March m){
        if(c.domain.siege==m.goal&&c.compact.congress.blocs.fieldSide(c)==m.side)return true;
        for(Party p:c.parties)if(p.camp==m.goal&&p.count>0&&p.faction==m.side&&WarPlans.officer(c,p)!=-1)return true;
        return false;
    }
    private static boolean ordered(Campaign c,March m){
        return m.urgent&&c.domain.armyOrder==m.goal&&c.time<c.domain.orderUntil;
    }
    void begin(Campaign c,int side,int goal){
        if(!serving(c,side)||!site(goal)||goal==AMBER_GATE&&c.sites.get(goal).faction==AMBER)return;
        Nation n=c.war.nations[side];
        int foe=c.sites.get(goal).faction;
        if(n.general==-1||!pair(side,foe)||!c.domain.hostile(side,foe)||c.war.suspended(side,foe)||
            !c.compact.congress.warAllowed(c,side,foe)||n.target!=goal)return;
        if(service!=side){live=last=null;service=side;}
        if(live!=null){
            if(!directed&&(ordered(c,live)||invested(c,live)))return;
            if(live.goal==goal&&live.foe==foe&&live.chief==n.general){
                live.recalled=false;
                if(c.day()<live.departure)n.muster=live.departure;
                return;
            }
            int result=c.sites.get(live.goal).faction==side?WON:live.recalled||c.day()<live.departure?CHANGED:LOST;
            if(result==CHANGED)live.recall=live.recalled?2:leader(c,live)==null?1:0;
            finish(c,result);
        }
        if(!directed&&(lastTent!=0&&c.day()-lastTent<14||n.muster<=c.day()))return;
        March m=new March();
        m.goal=goal;m.side=side;m.foe=foe;m.rank=c.career.rank;m.chief=n.general;m.wing=n.wing;
        m.opened=c.day();m.departure=Math.max(c.day(),n.muster);m.direct=directed;
        m.actor=m.issuer=ruler(c,side);
        if(!directed){
            lastTent=c.day();
            if(m.rank<3){
                m.companion=bandmate(c,rotation);
                rotation=m.companion<0?(rotation+1)%3:(m.companion+1)%3;
            }
        }
        live=m;revision++;
    }

    private static int post(Campaign c,March m){
        Party leader=leader(c,m);
        if(leader==null||leader.camp>=0)return -1;
        int best=-1;double low=Double.MAX_VALUE;
        for(int i=0;i<c.sites.size();i++){
            Site s=c.sites.get(i);
            if(s.faction!=m.side||c.compact.decrees.autonomous(i)||c.compact.estates.neutral(c,i)||
                c.domain.siege==i||c.domain.besieger(c,i)>=0||c.war.burned(c,i))continue;
            double d=Math.hypot(s.x-leader.x,s.y-leader.y);
            if(d<low&&d<=8){low=d;best=i;}
        }
        return best;
    }
    private static int recruits(Campaign c,March m,int post){
        if(post<0||c.war.recruitPercent(c,post)<=0)return 0;
        Party p=leader(c,m);
        return p==null?0:Math.max(0,Math.min(26-p.count,Math.min(3,c.sites.get(post).recruits)));
    }
    private static String reason(Campaign c,March m,int action,int post){
        Party p=leader(c,m);
        if(p==null)return "主将不在军中";
        if(c.career.rank!=m.rank&&action==3&&m.rank==4&&c.career.rank>=7)return "请直接调兵";
        if(m.rank<3&&action==1||m.rank==3&&action==2){
            int id=c.parties.indexOf(p);
            if(!c.career.canJoin(c,id))return "暂不能随军";
            if(c.career.attached==id||c.career.join==id)return "已奉调同行";
        }
        if(m.rank<3&&action==2&&c.cargo[0]<6)return "面包不足 6 个";
        if(m.rank==4&&action==3&&!Statecraft.motions(c))return "尚不能提案";
        if((m.rank==5||m.rank==6)&&action==2){
            if(p.count<3+Math.max(1,Strategy.mind(p.hero).reserve()))return "须留足主将的兵力";
            if(post<0)return "主将八格内没有可驻守的聚落";
            if(c.freeBunks(c.sites.get(post))<3)return "驻地床位不足 3 张";
        }
        if(m.rank==7&&action==2&&c.career.influence<5)return "需 5 威望";
        return "";
    }
    private void changeDeparture(Campaign c,March m,int days){
        Nation n=c.war.nations[m.side];
        int date=Math.max(c.day()+1,m.departure+days);
        int change=date-m.departure;
        if(change==0)return;
        n.muster=m.departure=date;
        if(n.decree>=0&&n.decreeSite==m.goal&&n.decreeUntil>c.day()&&n.decreeUntil<Integer.MAX_VALUE-3)
            n.decreeUntil=Math.max(date+1,n.decreeUntil+change);
        for(Party p:c.parties)if(p.faction==m.side&&p.intent==Strategy.MUSTER&&WarPlans.departure(c,p)==date)
            p.readyAt=Math.min(p.readyAt,(date-1)*PER_DAY);
        c.compact.news(c,m.side,m.goal,"改期",m.who()+"于第 "+date+" 天出发，目标为"+m.city(c));
    }
    void scout(Campaign c){
        March m=live;
        if(m==null||m.rank!=3||m.answer!=1||m.scout!=0||!open(c,m)||c.naval.sailing())return;
        Site s=c.sites.get(m.goal);
        if(Math.hypot(c.x-s.x,c.y-s.y)>8)return;
        m.guards=s.guards();m.wall=s.town?s.wall:-1;
        m.scout=WarPlans.ratio(c,m.side,m.goal)>=1.30?1:2;
        m.tomorrow=m.scout==1&&m.departure-c.day()<=2;
        changeDeparture(c,m,m.scout==1?-2:3);
        c.career.merit++;revision++;
        Folio.reply(c,m.side,m.goal,"探路",observation(c,m)+" 军功 +1 点，第 "+m.departure+" 天出发");
    }
    private static String observation(Campaign c,March m){
        if(m.scout==0)return "第 "+m.departure+" 天前，到"+m.city(c)+"周围 8 格内探路";
        boolean heard=seated(c,m);
        if(m.scout==3)return heard?m.fmt(c,DECISION[2]):"";
        String walls=DEFENCES[m.wall<0?3:m.wall<35?2:m.wall<70?1:0];
        String facts=m.fmt(c,SCOUT.replace("{守军}",""+m.guards).replace("{城防句}",walls));
        if(!heard||c.day()>=m.departure||m.tomorrow&&c.day()+1!=m.departure)return facts;
        return facts+" "+m.fmt(c,m.tomorrow?TOMORROW:DECISION[m.scout-1]);
    }

    private static boolean question(Campaign c,March m){
        return open(c,m)&&m.answer==0;
    }
    private static boolean poster(Campaign c,March m){
        return m!=null&&m.names&&m.notice==0&&serving(c,m.side);
    }
    boolean scouting(Campaign c){
        return open(c,live)&&live.rank==3&&live.answer==1&&live.scout==0;
    }
    boolean referred(){return live!=null&&live.rank==4&&live.answer==3;}
    boolean attention(Campaign c){return question(c,live)||poster(c,last);}
    void list(Campaign c,List<Entry> out){
        if(live!=null&&serving(c,live.side)){
            boolean hot=question(c,live);
            String when=live.departure<=c.day()?"出征中":hot?"待答复":"第 "+live.departure+" 天出发";
            out.add(new Entry(TENT,live.city(c)+"军议",when,live.side,hot));
        }
        if(last!=null&&serving(c,last.side)){
            String what=last.turnedBack?"撤回":switch(last.result){case WON->"攻下";case CHANGED->"改令";case PEACEFUL->"停战";default->"未攻下";};
            boolean hot=poster(c,last);
            out.add(new Entry(AFTER,last.city(c)+"战报",hot?"告示待定":what,last.side,hot));
        }
    }
    private static String day(Campaign c,March m){
        return "第 "+m.departure+" 天出发"+(c.day()>=m.departure?"，今天第 "+c.day()+" 天":"，还剩 "+(m.departure-c.day())+" 天");
    }
    // The caller and the portrait must describe the same conversation.
    // The issuer on the order is historical. It must not turn into a new
    // ruler's personal recollection, or a captive's live instruction.
    private static boolean seated(Campaign c,March m){
        return c.career.rank==m.rank&&c.war.nations[m.side].exile<=c.day()
            &&(m.rank==7||m.issuer==ruler(c,m.side))&&(m.chief<0||chiefPresent(c,m));
    }
    private static int adviser(March m){
        return m.chief==m.issuer?GENERAL.length:generalVoice(m.chief);
    }
    private static int answerSpeaker(March m){
        return switch(m.band()*3+m.answer-1){
            case 3,4,5,9,11,12,13,14->m.chief;
            case 6->m.issuer;
            case 7->adviser(m)==GENERAL.length?-1:m.chief;
            default->-1;
        };
    }
    private static String answer(Campaign c,March m){
        if(!seated(c,m)||m.rank==3&&m.answer==2&&c.count()==0)return "";
        String response=ANSWERS[m.band()*3+m.answer-1][2];
        return m.fmt(c,response).replace("{执政者}",chair(c,m.side,m.issuer))
            .replace("{谏者}",adviser(m)==GENERAL.length?"军需官":m.who());
    }
    private int tentMate(Campaign c,March m){
        return bandmate(c,m.companion>=0?m.companion:rotation);
    }
    private void opening(Campaign c,March m,Folio f){
        int king=m.issuer,voice=adviser(m);
        boolean week=m.departure-c.day()==7;
        f.line(ARRIVAL[m.band()]);
        if(m.rank<7){
            if(week){
                f.line(chair(c,m.side,king)+"："+m.fmt(c,lostPass(c,m.side,king)?NO_PASS[0]:OPENING[crownVoice(king)]));
                if(king>=0&&m.rank>=3)f.actor=king+8;
            }
            if(m.rank<3){
                int id=tentMate(c,m);
                // The substitute cook can report the salt errand, never a
                // personal visit (or a seven-day departure after a delay).
                if(id<0&&(m.rank!=1||!week)||id==0&&m.rank==1&&!week)return;
                f.line((id<0?"伙夫":ComradeLook.name(id))+"："+m.fmt(c,COMRADES[Math.max(0,id)][m.rank]));
            }else{
                f.line((voice==GENERAL.length?"军需官":m.who())+"："+m.fmt(c,ADVICE[voice]));
                if(m.rank==3)f.line(m.fmt(c,QUESTIONS[0]));
                else if(m.rank==4)f.line(QUESTIONS[1]);
                if(m.chief>=0&&(m.rank==3||voice!=GENERAL.length&&(m.rank!=4||f.actor<0)))f.actor=8+m.chief;
            }
        }else{
            if(week){
                f.line(m.fmt(c,QUESTIONS[2]));
                if(m.chief>=0)f.actor=m.chief+8;
            }
            if(ComradeLook.present(c,2))f.line(QUESTIONS[3]);
        }
    }
    private int edition(Campaign c,March m,int post){
        Party p=leader(c,m);
        return Objects.hash(revision,m.opened,m.goal,m.chief,m.departure,m.answer,m.result,m.notice,c.day(),
            m.recorded,m.extra,m.scout,m.issuer,ruler(c,m.side),chiefPresent(c,m),tentMate(c,m),m.surrendered,c.roll.falseName(),c.career.rank,c.career.realm,post,p==null?-1:p.count,
            post<0?0:c.sites.get(post).recruits,post<0?0:c.freeBunks(c.sites.get(post)),
            c.career.attached,c.career.join,c.renown,c.gold,c.cargo[0],c.war.nations[m.side].treasury);
    }
    Sheet page(Campaign c,int node){
        if(node==AFTER)return last!=null&&serving(c,last.side)?returning(c,last):null;
        March m=live;if(m==null||!serving(c,m.side))return null;
        int post=post(c,m);
        boolean active=open(c,m),speaking=active&&seated(c,m);
        var f=new Folio(TENT,edition(c,m,post),m.city(c)+"军议",BookRows.line(Career.RANK[m.rank],day(c,m)),m.goal,m.side,-1);
        f.line(BookRows.line("主将",m.who()));
        if(m.wing>=0)f.line(BookRows.line("援军",LORDS[m.wing]));
        if(m.direct)return f.line("已下军令，目标为"+m.city(c)).sheet();
        if(m.answer>0){
            f.line(RanksTalk.speak("你",m.fmt(c,ANSWERS[m.band()*3+m.answer-1][0])));
            if(speaking){
                String reply=answer(c,m);
                f.line(reply);
                int actor=answerSpeaker(m);
                if(actor>=0&&!reply.isBlank())f.actor=actor+8;
            }
            if(m.rank==3&&m.answer==1)f.line(observation(c,m));
        }else if(active){
            if(speaking)opening(c,m,f);
            for(int i=0;i<3;i++){
                String[] row=ANSWERS[m.band()*3+i];
                String hint=m.fmt(c,row[1]);
                if(m.band()==3&&i==1&&post>=0)hint+="（"+Folio.site(c,post)+"）";
                f.add(i+1,m.fmt(c,row[0]),hint,reason(c,m,i+1,post));
            }
        }
        if(m.recorded>0)f.line(Folio.site(c,m.post)+"招募志愿兵 "+m.recorded+" 人").line(EXTRAS[0][2]);
        else if(active&&m.rank<7&&c.renown>=40){
            int count=recruits(c,m,post);
            if(count>0)f.line(speaking?PETITIONS[0]:"").add(RECRUIT,EXTRAS[0][0],Folio.site(c,post)+"增援"+m.who()+"军团 "+count+" 人");
        }
        if(m.extra>0)f.line(EXTRAS[1][2]);
        else if(active&&m.rank<7&&c.gold>=3*S&&c.war.nations[m.side].treasury<S)
            f.line(speaking?PETITIONS[1]:"").add(ADVANCE,EXTRAS[1][0],EXTRAS[1][1]);
        return f.sheet();
    }

    void choose(Campaign c,int id,int action){
        if(id==AFTER){sign(c,action);return;}
        March m=live;
        if(!open(c,m))return;
        Nation n=c.war.nations[m.side];
        Party p=leader(c,m);
        int post=post(c,m);
        if(action==RECRUIT){
            int added=recruits(c,m,post);
            if(m.recorded!=0||added==0||c.renown<40||m.rank==7)return;
            m.post=post;m.recorded=added;
            p.count+=added;c.sites.get(post).recruits-=added;
            revision++;c.note(EXTRAS[0][2]+" "+m.who()+"军团增加 "+added+" 人");
            return;
        }
        if(action==ADVANCE){
            if(m.extra!=0||m.rank==7||c.gold<3*S||n.treasury>=S)return;
            c.gold-=S;n.treasury+=S;n.morale=bound(n.morale+5);
            m.extra=1;revision++;c.note(EXTRAS[1][2]);return;
        }
        if(m.answer!=0||action<1||action>3||!reason(c,m,action,post).isEmpty())return;
        boolean defer=m.rank==4&&action==2||m.rank>=5&&action==3;
        if(m.rank<3&&action==1||m.rank==3&&action==2){
            int idx=c.parties.indexOf(p);
            c.career.attach(c,idx);
            if(c.career.join!=idx&&c.career.attached!=idx)return;
        }else if(m.rank<3&&action==2){
            c.cargo[0]-=6;n.morale=bound(n.morale+2);
        }else if(m.band()==3&&action==2){
            p.count-=3;c.sites.get(post).watch[0]+=3;n.morale=bound(n.morale+5);
        }else if(defer)changeDeparture(c,m,3);
        if(m.rank<3){
            m.companion=tentMate(c,m);
            if(m.companion>=0)rotation=(m.companion+1)%3;
        }
        m.answer=action;revision++;
        if(m.rank==7&&action==2){
            c.career.influence-=5;
            finish(c,CHANGED);
            direct(c,m.side,-1,HOLD,-1,7);
        }
        String spoken=answer(c,m);
        if(!spoken.isBlank())c.note(spoken);
        if(m.rank==3&&action==1)scout(c);
    }

    private void finish(Campaign c,int outcome){
        March m=live;
        if(m==null)return;
        live=null;m.end=c.day();m.result=outcome;m.actor=ruler(c,m.side);
        m.turnedBack=outcome==LOST&&!m.engaged&&leader(c,m)!=null;
        if(!serving(c,m.side))return;
        for(int i=0;i<3;i++)if(ComradeLook.present(c,i))m.attended|=1<<i;
        if(outcome<=LOST&&m.presentBattle){
            rememberedCity=m.city(c);rememberedChief=m.who();
        }
        if(outcome<=LOST&&!m.turnedBack&&m.rank==4&&(m.answer==1||m.answer==2)){
            boolean sovereign=(m.answer==1)==(outcome==WON);
            int who=sovereign?m.issuer:m.chief;
            m.wheel=!sovereign&&(m.chief<0||m.chief==m.issuer||generalVoice(m.chief)>=GENERAL.length);
            if(!m.wheel&&(!sovereign||m.actor==m.issuer)&&speaking(c,m.side,who)){
                m.credit=who;Relations.adjust(c,who,outcome==WON?1:-1);
            }
        }
        m.names=outcome==WON&&(m.presentBattle||m.surrendered)&&m.rank<7&&(lastNotice==0||c.day()-lastNotice>=28);
        last=m;revision++;
        String headline=m.city(c)+"战报（"+summary(m)+"）";
        c.compact.news(c,m.side,m.goal,"战后",headline+"，主将"+m.who()+(m.names?"，告示待定":""));
    }
    private void sign(Campaign c,int action){
        March m=last;
        if(!poster(c,m)||action<1||action>3)return;
        if(action==1)c.morale=bound(c.morale+5);
        if(action==2){
            if(!chiefPresent(c,m)||m.credit==m.chief)return;
            Relations.adjust(c,m.chief,1);
        }
        if(action==3){
            m.alias=c.roll.falseName();
            if(!m.alias)c.gainRenown(1);
        }
        m.notice=action;lastNotice=c.day();revision++;
        c.note(m.alias?ALIAS:m.fmt(c,NAMES[action-1][2]));
    }

    private static String summary(March m){
        if(m.result==CHANGED)return "改令";
        if(m.result==PEACEFUL)return "停战";
        if(m.turnedBack)return "撤回";
        return (m.result==WON?"攻下":"未攻下")+
            (m.surrendered?"（劝降）":m.openedGate?"（围开）":m.presentBattle?"（参战）":"");
    }
    private static void fireside(Campaign c,March m,Folio f,boolean chief){
        if(m.result==WON){
            int k=m.surrendered?0:m.openedGate?1:m.presentBattle?-1:2;
            boolean town=c.sites.get(m.goal).town;
            f.line(m.fmt(c,m.openedGate?(town?Homecoming.OPENED:Homecoming.VILLAGE_OPENED):CAMP[0]));
            if(m.present(1))f.line(k<0?CAMP[1]:k==0&&!town?Homecoming.FARM:Homecoming.CALL[k][0]);
            if(m.present(2))f.line(k<0?CAMP[2]:k==0&&!town?Homecoming.VILLAGE_CALL:Homecoming.CALL[k][1]);
            if(k==2)f.line(CAMP[3]);
            return;
        }
        String words=m.turnedBack?Homecoming.EMPTY:m.presentBattle?Homecoming.DEFEAT:CAMP[4];
        f.line(words.replace("{城}",m.city(c)).replace("{将}",chief?m.who():"副将"));
        String line=m.turnedBack?Homecoming.SOUP[1]:m.presentBattle?Homecoming.SOUP[0]:CAMP[5];
        f.line(line.replace("{炊事者}",m.present(0)?ComradeLook.name(0):"伙夫"));
    }
    private static void audience(Campaign c,March m,Folio f,boolean chief){
        String[] v=Homecoming.SEAL;
        String list=m.surrendered?"{执笔者}："+PEACE_LIST:m.openedGate?"{执笔者}："+v[1]:m.turnedBack?"{执笔者}："+v[3]:COST[0];
        f.line(list.replace("{执笔者}",m.present(2)?ComradeLook.name(2):"文书"));
        boolean won=m.result==WON;
        String words=m.turnedBack?"{将}："+v[4]:m.presentBattle||m.surrendered?"{将}："+v[won?0:2]:COST[won?1:2];
        f.line(words.replace("{居民}",c.sites.get(m.goal).town?"城里人":"村里人")
            .replace("{城}",m.city(c)).replace("{将}",chief?m.who():"副将"));
    }
    private static String rulerReply(Campaign c,March m,int king){
        int voice=crownVoice(king);
        if(king==4&&(m.surrendered||m.openedGate)&&c.sites.get(m.goal).town)return QUEEN;
        if(m.surrendered||king==4&&m.openedGate)return Homecoming.THRONE[voice];
        if(m.result==WON&&lostPass(c,m.side,king))return NO_PASS[4];
        if(m.turnedBack&&king==0)return Homecoming.DISMAY[1];
        if(m.turnedBack&&king==8)return Homecoming.DISMAY[2];
        if(m.turnedBack&&king==14)return Homecoming.DISMAY[3];
        if(m.result==LOST&&king==0&&!m.presentBattle)return Homecoming.DISMAY[0];
        return COURT[voice][m.result-1];
    }
    private Sheet returning(Campaign c,March m){
        boolean chief=chiefPresent(c,m);
        int voice=generalVoice(m.chief);
        boolean general=chief&&m.chief!=m.actor&&m.chief!=m.issuer&&voice<GENERAL.length;
        int king=m.actor==ruler(c,m.side)?m.actor:-1;
        var f=new Folio(AFTER,edition(c,m,-1),m.city(c)+"战报",
            BookRows.line(Career.RANK[m.rank],"第 "+m.end+" 天"),m.goal,m.side,-1);
        if(m.result>=CHANGED){
            if(m.treaty)return f.line(m.fmt(c,Homecoming.TREATY)).sheet();
            if(m.recall!=0)return f.line(m.fmt(c,RECALL[m.recall-1])).sheet();
            if(m.rank==7&&m.answer==2&&seated(c,m)){
                if(chief)f.actor=8+m.chief;
                return f.line(answer(c,m)).sheet();
            }
            return f.line(m.fmt(c,DISMISS[m.result-CHANGED])).sheet();
        }
        if(m.rank>=3&&general||m.rank==7&&chief)f.actor=8+m.chief;
        else if(m.rank>=4&&m.rank<7&&king>=0)f.actor=8+king;
        boolean won=m.result==WON;
        f.line(BookRows.line(m.city(c),summary(m)));
        if(m.presentBattle||m.mainLoss+m.wingLoss>0){
            String head=m.who()+"折损 "+m.mainLoss+" 人";
            f.line(m.wing<0?head:head+"，"+LORDS[m.wing]+"折损 "+m.wingLoss+" 人");
        }
        if(m.rank<3)fireside(c,m,f,chief);
        else if(m.rank==7)audience(c,m,f,chief);
        else{
            if(general){
                String speech=m.turnedBack?Homecoming.GENERAL_END[voice]:
                    m.surrendered||m.openedGate?Homecoming.GENERAL_GATE[voice]:
                    won&&m.chief==2&&!m.presentBattle?Homecoming.MOD:RETURN[voice][m.result-1];
                f.line(m.who()+"："+m.fmt(c,speech));
            }else if(m.rank==3){
                int result=m.turnedBack?3:!won?2:m.surrendered||m.openedGate?1:0;
                f.line("军需官："+m.fmt(c,Homecoming.QUARTERMASTER[result]));
            }
            if(m.rank>=4&&m.actor==ruler(c,m.side))
                f.line(chair(c,m.side,king)+"："+m.fmt(c,rulerReply(c,m,king)));
            if(m.wheel)f.line("军需官："+WHEEL[won?1:0]);
            if(m.credit>=0){
                int a=(m.answer-1)*2+m.result-1;
                if(speaking(c,m.side,m.credit))f.line(MEMORY[a].replace("{署名}",LORDS[m.credit]));
                f.line(LORDS[m.credit]+"交情 "+(won?"+1":"−1"));
            }
        }
        if(m.scout==3)f.line(observation(c,m));
        if(m.names){
            f.line(NOTICE);
            if(m.notice!=0)f.line(RanksTalk.speak("你",m.fmt(c,NAMES[m.notice-1][0])))
                .line(m.alias?ALIAS:m.fmt(c,NAMES[m.notice-1][2]));
            else for(int i=0;i<3;i++){
                if(i==1&&(!chief||m.credit==m.chief))continue;
                f.add(i+1,m.fmt(c,NAMES[i][0]),i==2&&c.roll.falseName()?FALSE_NAME:m.fmt(c,NAMES[i][1]));
            }
        }
        return f.sheet();
    }
    /** Capture casualty counts before a broken wing is removed from the field.
     * main/other are actual allied losses, never the garrison or player roster. */
    void record(Campaign c,int place,int side,int leader,int main,int wing,int other,boolean player,boolean won){
        March m=live;
        if(m==null||m.side!=side||m.goal!=place||!serving(c,side))return;
        if(player){
            if(c.compact.congress.blocs.fieldSide(c)!=side)return;
            m.presentBattle=true;
        }
        m.engaged=true;
        if(leader==m.chief){
            m.mainLoss=Math.max(0,main);
            if(hero(wing)&&wing!=m.chief){m.wing=wing;m.wingLoss=Math.max(0,other);}
        }else if(hero(leader)&&leader==m.wing)m.wingLoss=Math.max(0,main);
        if(!won)finish(c,LOST);
    }
    void accepted(Campaign c,int goal){
        March m=live;
        if(m!=null&&m.goal==goal&&serving(c,m.side)&&c.compact.congress.blocs.fieldSide(c)==m.side&&
            c.sites.get(goal).faction==m.foe&&!m.presentBattle)m.surrendered=true;
    }
    void transfer(Campaign c,int goal,int side,Dispatches.Entry cause){
        March m=live;
        if(m==null||m.goal!=goal||m.side!=side||m.surrendered||m.presentBattle||m.engaged)return;
        m.openedGate=cause!=Dispatches.Entry.ASSAULT;
        if(!m.openedGate)m.engaged=true;
    }
    void settlement(Campaign c,int goal,int side,int old){
        if(last!=null&&last.result==PEACEFUL&&last.end==c.day()&&last.goal==goal&&
                last.side==side&&last.foe==old&&!c.domain.hostile(side,old)){
            last.treaty=true;revision++;
        }
    }
    boolean peaceReport(Campaign c,int a,int b){
        return last!=null&&last.side==c.career.realm&&last.result==PEACEFUL&&last.end==c.day()||
            live!=null&&live.side==c.career.realm&&(live.side==a&&live.foe==b||live.side==b&&live.foe==a);
    }
    void pause(int a,int b){
        if(live!=null&&(live.side==a&&live.foe==b||live.side==b&&live.foe==a))live.recalled=true;
    }
    void unseat(Campaign c){
        if(service>=0&&!serving(c,service)){live=null;last=null;service=-1;revision++;}
    }
    void day(Campaign c){
        unseat(c);
        March m=live;
        if(m==null)return;
        Site s=c.sites.get(m.goal);
        if(s.faction==m.side&&!c.compact.decrees.autonomous(m.goal)){finish(c,WON);return;}
        if(c.war.suspended(m.side,m.foe))return;
        if(!c.domain.hostile(m.side,m.foe)){finish(c,PEACEFUL);return;}
        if(m.rank==3&&m.answer==1&&m.scout==0){
            if(c.day()>=m.departure)m.scout=3;
            else scout(c);
        }
        if(invested(c,m)||ordered(c,m))return;
        boolean changed=c.war.nations[m.side].target!=m.goal||s.faction!=m.foe;
        boolean gone=leader(c,m)==null;
        if(changed&&m.recalled){m.recall=2;finish(c,CHANGED);return;}
        if(!changed)m.recalled=false;
        if(c.day()<m.departure&&(changed||gone)){m.recall=gone?1:0;finish(c,CHANGED);return;}
        if(gone||changed||c.day()-m.departure>=28)finish(c,LOST);
    }
    String rememberedCity(){return rememberedCity;}
    String rememberedChief(){return rememberedChief;}
    private static boolean word(String s){
        return s!=null&&s.length()<=32&&s.indexOf('\n')<0&&s.indexOf('\r')<0;
    }
    boolean valid(Campaign c){
        return service>=-1&&service<=CROWN&&(service>=0||live==null&&last==null)&&
            lastTent>=0&&lastTent<=c.day()&&lastNotice>=0&&lastNotice<=c.day()&&rotation>=0&&rotation<3&&
            word(rememberedCity)&&word(rememberedChief)&&rememberedCity.isEmpty()==rememberedChief.isEmpty()&&
            (live==null||live.side==service&&live.valid(c,false))&&
            (last==null||last.side==service&&last.valid(c,true));
    }
}
