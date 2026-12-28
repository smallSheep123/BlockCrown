package cn.blockcrown.sim;

import java.util.List;
import java.util.Objects;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.LandingWords.*;

/** A former oarsman. No extra companion slot, fourth chapter, or prisoner
 * bounty. The ship action hands off exactly one survivor after boarding. */
public final class Oarsman {
    public static final int PAGE=823;
    private static final int MODE=2, BELL=1, RIVER=1, YARD=4, WHARF=30;
    private static final int DORMANT=0, ABOARD=1, LANDED=2, ESCORT=3, OVER=4, GONE=5;
    private static final int YARDHAND=1, SENTENCED=2, HARBOUR=3, RELEASED=4, ESCAPED=5;
    // Save the wording at the meeting. Zero is the original passage on older ledgers.
    private static final int ORIGINAL=0, AWAY_REPLY=1, SCORCHED=2, HOME_REPLY=3, ESCAPE_REPLY=4;
    private int chiefLine,bellLine;
    private boolean receipt;
    private boolean scorched,denied;
    private int phase,port=-1,first,second,remaining,day,ended,revision;
    private int repairedOn;
    private boolean paid,voided,homePort,away,spoke,heard;
    private static int chapter(){return Stories.key(true,MODE);}
    private static final String TITLE="少了一支桨";
    public boolean rescued(Campaign c){
        if(phase!=DORMANT||c.stories.stage(chapter())<1||c.stories.failed(chapter(),1))return false;
        paid=c.stories.choice(chapter(),1)==2;
        phase=ABOARD;revision++;
        return true;
    }
    public void land(Campaign c){
        if((phase!=ABOARD&&phase!=LANDED)||c.naval.sailing()||!Naval.port(c.here)||port==c.here)return;
        boolean announce=phase==ABOARD;
        phase=LANDED;port=c.here;revision++;
        if(!announce){c.note("军旅《"+TITLE+"》捞上来的人");return;}
        c.compact.news(c,-1,port,"捞上来的人",PIER[0]+"  军旅《"+TITLE+"》");
        c.note("军旅《"+TITLE+"》捞上来的人");
    }
    public boolean spared(){return phase==OVER&&result()==RELEASED;}
    public boolean freeRepair(Campaign c,int at){
        return phase==OVER&&result()==YARDHAND&&!voided&&at==WHARF&&c.here==at&&
            c.naval.moored()==at&&open(c,at)&&(repairedOn==0||c.day()-repairedOn>=28);
    }
    private static boolean open(Campaign c,int site){
        return Household.accessible(c,site)&&!Naval.blockaded(c,site);
    }
    void burn(int site){
        if(site!=YARD)return;
        // The same town can be burned before there is even an oarsman on board.
        scorched=true;
        if(phase==OVER&&result()==YARDHAND)voided=true;
        if(phase>=LANDED)revision++;
    }
    public String repaired(Campaign c,int at){
        if(at!=WHARF||c.here!=at||c.naval.moored()!=at||!open(c,at)||phase!=OVER||result()!=YARDHAND)return "";
        if(denied)return OarReplies.NO_CREDIT;
        int reply=voided?3:!freeRepair(c,at)?2:repairedOn==0?0:1;
        if(reply<=1){repairedOn=c.day();revision++;}
        return "修船匠："+SHIPWRIGHT[reply];
    }
    private static int flag(Campaign c){
        var p=lord(c,MODE);return p==null?RIVER:p.faction;
    }
    private static boolean yardOwner(Campaign c){
        var p=lord(c,MODE);
        return p!=null&&c.sites.get(YARD).faction==p.faction;
    }
    private static boolean yard(Campaign c){return yardOwner(c)&&!c.war.burned(c,YARD);}
    private String fate(){
        return "瑞夫："+(homePort?HOME_GUARD:FATE[first-1][2]);
    }
    private String judgment(){
        if(receipt&&second==1&&!paid)return "莫德："+(away?OarReplies.ADVANCE_FLEET:OarReplies.ADVANCE_YARD);
        if(receipt&&second==2&&paid)return "莫德："+OarReplies.PAID;
        return "莫德："+(second==1&&away?AWAY:JUDGMENT[second-1][2]);
    }
    private String coupon(){return receipt&&away?OarReplies.FLEET_NOTE:COUPON;}
    private int line(Campaign c,boolean bell){
        if(homePort)return HOME_REPLY;
        if(phase==GONE)return ESCAPE_REPLY;
        if(voided&&(!denied||c.war.burned(c,YARD)))return SCORCHED;
        if(bell)return c.here!=YARD||c.household.travelling(BELL)||c.household.steward(BELL,YARD)?AWAY_REPLY:ORIGINAL;
        return first==1&&!yardOwner(c)?AWAY_REPLY:ORIGINAL;
    }
    private String chiefReply(){
        return "莫德："+switch(chiefLine){
            case AWAY_REPLY->result()==YARDHAND?OarReplies.WORK_AWAY:OarReplies.TRIAL_AWAY;
            case SCORCHED->OarReplies.WORK_BURNED;
            case HOME_REPLY->OarReplies.OWN_PORT;
            case ESCAPE_REPLY->OarReplies.ESCAPED;
            default->MOD[result()-1];
        };
    }
    private String bellReply(){
        return "汐铃："+switch(bellLine){
            case AWAY_REPLY->OarReplies.AWAY_FROM_YARD[result()-1];
            case SCORCHED->denied?OarReplies.BELL_DENIED:OarReplies.BELL_BURNED;
            case HOME_REPLY->OarReplies.BELL_PORT;
            case ESCAPE_REPLY->OarReplies.BELL_ESCAPED;
            default->SKIPPER[result()-1];
        };
    }
    int seal(){
        return phase!=OVER?0:result()==YARDHAND?1:result()==RELEASED?2:0;
    }
    private int result(){
        return phase==GONE?ESCAPED:first==2?RELEASED:first==3?HARBOUR:second==3?SENTENCED:YARDHAND;
    }
    private static boolean missing(Campaign c){
        var p=lord(c,MODE);
        return p==null||p.count<=0||c.compact.absent(c,MODE)||!WarCouncil.side(p.faction)||
            c.war.nations[p.faction].exile>c.day();
    }
    private static boolean blocked(Campaign c){
        if(missing(c))return true;
        int side=lord(c,MODE).faction;
        return c.domain.hostile(c.career.realm,side)&&!c.compact.decrees.passage(c,side);
    }
    private static boolean close(Campaign c){
        return !blocked(c)&&!c.naval.sailing()&&c.domain.siege<0&&c.encounter<0&&!c.mission.active()&&
            Audience.close(c,lord(c,MODE));
    }
    private static boolean known(Campaign c){
        var b=c.household.people[BELL];return b.met>0&&!b.closed();
    }
    void day(Campaign c){
        if(phase!=ESCORT||c.day()<=day)return;
        int passed=c.day()-day;
        day=c.day();
        if(blocked(c))return;
        remaining=Math.max(0,remaining-passed);
        if(remaining>0)return;
        ended=c.day();phase=GONE;revision++;
        c.chronicle.add(c,0,TITLE,ESCAPE);
        Folio.reply(c,-1,c.here,TITLE,ESCAPE);
    }
    public boolean settled(){return phase==OVER||phase==GONE;}
    private boolean canSpeak(Campaign c){
        return settled()&&!spoke&&c.day()-ended>=(second>0?14:3)&&close(c)&&
            (result()!=YARDHAND||voided||!c.war.burned(c,YARD));
    }
    private boolean canHear(Campaign c){
        return settled()&&!heard&&c.day()-ended>=3&&known(c)&&
            !c.naval.sailing()&&c.household.present(c,BELL);
    }
    public boolean ready(Campaign c,int speaker){
        return speaker==MODE+8?(phase==LANDED&&c.here==port&&!c.naval.sailing()||phase==ESCORT&&close(c)||canSpeak(c)):
            speaker==BELL+24&&canHear(c);
    }
    public boolean listed(Campaign c,int speaker){
        return speaker==MODE+8?phase>=LANDED:speaker==BELL+24&&known(c)&&(heard||canHear(c));
    }
    public boolean attention(Campaign c){
        return phase==LANDED&&c.here==port&&!c.naval.sailing()||phase==ESCORT&&close(c)||canSpeak(c)||canHear(c);
    }
    void list(Campaign c,List<Entry> out){
        if(phase<LANDED)return;
        String phaseName=switch(phase){
            case LANDED->"捞上来的人";
            case ESCORT->"送达还剩 "+remaining+" 天";
            default->canSpeak(c)?"莫德":canHear(c)?"汐铃":phase==GONE?"已离去":"往事";
        };
        out.add(new Entry(PAGE,TITLE,phaseName,flag(c),attention(c)));
    }
    private String reason(Campaign c){
        if(c.naval.sailing())return "请先靠港";
        if(phase==LANDED&&c.here!=port)return "请回到"+Folio.site(c,port);
        if(phase==ESCORT){
            if(missing(c))return "莫德眼下不在";
            if(blocked(c))return "交战期间须有通行权";
            if(!close(c))return "须当面见到莫德";
        }
        return "";
    }
    /** Only a transition confirmed by this snapshot can speak a settled
     * decision. The archive, labels and choice packets remain unchanged. */
    public record Stage(Sheet sheet,String[] words,int focus){}
    private int signed(Campaign before,Campaign now,int action){
        if(before==null||before==now||before.seed!=now.seed)return 0;
        var old=before.relations.oar;
        if(old==null||revision!=old.revision+1||old.port!=port||old.first!=first)return 0;
        if(action>=4&&action<=6)
            return old.phase==ESCORT&&old.second==0&&phase==OVER&&second==action-3&&close(before)?action:0;
        if(old.phase!=phase||old.second!=second)return 0;
        if(action==7&&old.canSpeak(before)&&spoke&&!old.spoke)return action;
        if(action==8&&old.canHear(before)&&heard&&!old.heard)return action;
        return 0;
    }
    public static Stage stage(Campaign before,Campaign now,int action){
        var o=now.relations.oar;
        int fresh=o.signed(before,now,action);
        var rows=new java.util.ArrayList<Integer>(4);
        var page=o.page(now,fresh,rows);
        if(page==null)return null;
        String[] words=new String[page.lines().length];
        for(int row:rows){
            // Actor and row are already known. Only trim quotation marks here.
            String text=page.lines()[row];
            int a=text.indexOf('“'),b=text.lastIndexOf('”');
            words[row]=a>=0&&b>a?text.substring(a+1,b):text;
        }
        return new Stage(page,words,fresh!=0&&!rows.isEmpty()?rows.get(0):-1);
    }
    private static void cue(Folio f,String line,List<Integer> rows){
        if(rows!=null&&!line.isBlank())rows.add(f.body.size());
        f.line(line);
    }
    Sheet page(Campaign c){return page(c,0,null);}
    private Sheet page(Campaign c,int fresh,List<Integer> rows){
        if(phase<LANDED)return null;
        boolean chief=close(c),bell=canHear(c);
        boolean speak=canSpeak(c);
        int actor=phase==ESCORT&&chief||speak?MODE+8:bell?BELL+24:-1;
        if(fresh!=0)actor=fresh==8?BELL+24:MODE+8;
        int place=phase==ESCORT?Stories.seat(c,chapter()):port;
        boolean home=c.sites.get(port).lord==HOLDER,open=open(c,port),yard=yard(c);
        int side=flag(c);
        boolean burned=scorched&&c.war.burned(c,YARD);
        int stamp=Objects.hash(revision,phase,first,second,side,burned,c.day(),c.here,c.gold,home,open,yard,port,c.sites.get(port).cash,
            remaining,blocked(c),chief,bell,Relations.trust(c,MODE),c.honour.value(c,Honour.WORD),
            speak?line(c,false):-1,bell?line(c,true):-1);
        String stage=phase==LANDED?"捞上来的人":phase==ESCORT?"送达还剩 "+remaining+" 天":"瑞夫";
        var f=new Folio(PAGE,stamp,TITLE,stage,place,side,actor);
        String block=reason(c);
        if(phase==LANDED){
            for(String s:PIER)f.line(s);
            f.line(block);
            for(int k=0;k<3;k++){
                String why=!block.isEmpty()?block:k==0&&missing(c)?"莫德眼下不在":
                    k==2&&(!open||!home&&c.sites.get(port).cash<40)?PORT_CLOSED:"";
                f.add(k+1,FATE[k][0],k==2&&home?HOME_HINT:FATE[k][1],why);
            }
            return f.sheet();
        }
        f.line("你的选择  "+FATE[first-1][0]).line(fate());
        if(phase==GONE)f.line(ESCAPE);
        if(phase==ESCORT){
            if(!block.isEmpty()){
                f.line(block).line(blocked(c)?"暂缓计日":"在人物簿的领主页找到灰帆·莫德，追踪军团");
                return f.sheet();
            }
            f.line(MONTHS[0]);
            if(burned)cue(f,OarReplies.ACCOUNT,rows);
            cue(f,MONTHS[1],rows);
            for(int k=paid?5:2;k<(paid?8:5);k++)
                cue(f,MONTHS[k],k==2||k==6?null:rows);
            String placeName=yard?"船坞":"船队";
            f.add(4,JUDGMENT[0][0],JUDGMENT[0][1].replace("船坞",placeName),c.gold<80?"缺 "+(80-c.gold)+" 银":"");
            f.add(5,JUDGMENT[1][0],JUDGMENT[1][1].replace("船坞",placeName),
                Relations.trust(c,MODE)>=9||c.honour.value(c,Honour.WORD)>=8?"":
                "与莫德的交情仅 "+Relations.trust(c,MODE)+" 点，守信 "+c.honour.value(c,Honour.WORD)+" 点，均未达要求。");
            return f.add(6,JUDGMENT[2][0],side==CROWN?OarReplies.CROWN_TRIAL:JUDGMENT[2][1]).sheet();
        }
        if(second>0){
            f.line("你的选择  "+JUDGMENT[second-1][0]);
            cue(f,judgment(),fresh>=4&&fresh<=6?rows:null);
        }
        if(denied)f.line(OarReplies.DENIED).line(OarReplies.PAID_REPAIR);
        else if(result()==YARDHAND){
            f.line(coupon());
            if(!voided&&!open(c,WHARF))f.line(OarReplies.CLOSED);
            int wait=repairedOn==0?0:Math.max(0,repairedOn+28-c.day());
            f.line(Folio.site(c,WHARF)+(voided?"修船条子已作废":wait==0?"修补免银，每 28 天一次":"再过 "+wait+" 天可免费修补"));
        }
        if(spoke)cue(f,chiefReply(),fresh==7?rows:null);
        if(heard)cue(f,bellReply(),fresh==8?rows:null);
        if(speak)f.add(7,"问问莫德","瑞夫的近况"+(result()==HARBOUR?"，莫德交情减少 1 点":""));
        if(bell)f.add(8,"与汐铃谈谈","瑞夫的近况");
        return f.sheet();
    }
    void choose(Campaign c,int action){
        var f=page(c);
        if(f==null||c.naval.sailing())return;
        boolean enabled=false;
        for(var o:f.options())if((o.packet()&31)==action&&o.available())enabled=true;
        if(!enabled)return;
        revision++;
        if(action==7){
            chiefLine=line(c,false);spoke=true;
            if(result()==HARBOUR)Relations.adjust(c,MODE,-1);
            c.note(chiefReply());return;
        }
        if(action==8){bellLine=line(c,true);heard=true;c.note(bellReply());return;}
        String line;
        if(phase==LANDED){
            first=action;
            homePort=first==3&&c.sites.get(port).lord==HOLDER;
            line=fate();
            if(first==1){
                remaining=28;day=c.day();phase=ESCORT;
                c.note(line);return;
            }
            if(first==2)c.honour.mark(c,Honour.CARE,1,"放走瑞夫");
            else if(!homePort){c.sites.get(port).cash-=40;c.gold+=40;}
        }else{
            second=action-3;remaining=0;
            receipt=second==1||second==2;
            if(receipt&&scorched){voided=true;denied=true;}
            away=receipt&&!yard(c);
            line=judgment();
            if(second==1)c.gold-=80;
            if(second==2)Relations.adjust(c,MODE,1);
            if(second==3){
                if(flag(c)==CROWN)c.career.influence+=2;
                else c.compact.reputation(RIVER,5);
                c.honour.mark(c,Honour.CARE,-1,"瑞夫受审");
            }
        }
        phase=OVER;ended=c.day();
        if(result()==YARDHAND&&!denied)Folio.reply(c,-1,WHARF,TITLE,coupon());
        c.chronicle.choice(c,0,TITLE,line,second==0?FATE[first-1][0]:JUDGMENT[second-1][0]);
        c.note(line);
    }
    private boolean validReply(int line,boolean said,boolean bell){
        if(!said)return line==ORIGINAL;
        if(phase==GONE)return line==ESCAPE_REPLY;
        if(phase!=OVER)return false;
        return switch(line){
            case ORIGINAL->true;
            case AWAY_REPLY->!homePort&&(bell||first==1);
            case SCORCHED->voided&&result()==YARDHAND;
            case HOME_REPLY->homePort;
            default->false;
        };
    }
    boolean valid(Campaign c){
        if(phase<DORMANT||phase>GONE||remaining<0||remaining>28||day<0||day>c.day()||
            revision<0||repairedOn<0||repairedOn>c.day()||repairedOn>0&&repairedOn<ended||
            denied&&(!scorched||!voided||repairedOn!=0||!receipt)||
            scorched&&phase==OVER&&result()==YARDHAND&&!voided||
            homePort&&first!=3||away&&second!=1&&!(receipt&&second==2)||
            receipt&&(second!=1&&second!=2||phase!=OVER)||ended<0||ended>c.day()||first<0||first>3||second<0||second>3||
            !validReply(chiefLine,spoke,false)||!validReply(bellLine,heard,true)||
            (phase<LANDED?port!=-1:!Naval.port(port))||(phase!=OVER&&(voided||repairedOn!=0))||
            (phase!=ESCORT&&remaining!=0)||(voided||repairedOn>0)&&result()!=YARDHAND||
            (phase!=OVER&&phase!=GONE&&ended!=0))return false;
        if(phase==DORMANT)return first==0&&second==0&&!paid&&revision==0&&day==0;
        if(c.stories.stage(chapter())<1||c.stories.failed(chapter(),1)||paid!=(c.stories.choice(chapter(),1)==2))return false;
        return switch(phase){
            case ABOARD->first==0&&second==0&&day==0&&c.naval.sailing();
            case LANDED->first==0&&second==0&&day==0;
            case ESCORT->first==1&&second==0&&day>0&&remaining>0;
            case OVER->ended>0&&(first==1&&second>0&&day>0||first>=2&&second==0&&day==0);
            case GONE->first==1&&second==0&&ended>0&&day==ended;
            default->false;
        };
    }
}
