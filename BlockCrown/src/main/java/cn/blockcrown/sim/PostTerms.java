package cn.blockcrown.sim;

/**
 * A dispatch is the existing settlement/day offer. Reading it never rolls
 * the campaign RNG. Only the wording heard today and the signed letter
 * are persisted. An older save with a letter in transit has no new clauses.
 */
public final class PostTerms {
    public record View(int packet,boolean canAsk,String title,String speech,String effect,String button,String hint){}
    private static final int DIRECT=1,BEFORE=2,BRIEF=3,AFTER=4;
    private static final int LATE=1,WET=2,BORDER=3,ORDINARY=4,DRY=5;
    private static final String[] GIST={"","就是叫你准时送到。","信封好了，照原样交过去就行。","走那条路最近。"};
    private static final String[] WORDS={"",
        "晚了一个子儿不给，还得倒赔我一封信的钱。别拿下雨、断桥、马瘸了来跟我说。",
        "里头那张受过潮，字花了两处。对方要是问，就说是路上淋的雨。",
        "那边正打着仗，上一个信差没回来。路上小心些，这趟酬金还是照旧。",
        "路上别耽搁，按日子送到，钱一个不少。就这些，没别的话了。",
        "封口刚压好，里头是干的，交到收信人手里就行。就这些，没别的话了。"};
    private static final String QUESTION="你要听大意，我说的就是大意。下回想听全的，按手印之前问我。";

    private int heardDay;
    private byte[] heard;
    private int state,clause;

    private static String gist(int condition){
        return GIST[condition==ORDINARY?LATE:condition==DRY?WET:condition];
    }
    private static boolean danger(Campaign c,int to){
        return c.domain.hostile(c.career.realm,c.sites.get(to).faction)||
            c.domain.siege==to||c.domain.besieger(c,to)>=0;
    }
    private static int terms(Campaign c,int to){
        int draw=Terrain.hash(c.seed^0x4d494c4fL,c.day(),c.here);
        if((draw&3)!=0)return (draw&4)==0?ORDINARY:DRY;
        return LATE+(draw>>>2)%(danger(c,to)?3:2);
    }
    private record Quote(int state,int clause,int ticket,int fee){}
    private Quote quote(Campaign c){
        boolean signed=c.questTo>=0;
        int kind=state,condition=clause;
        if(signed){
            if(kind==0)return null;
        }else{
            if(c.here<0||c.lastQuest==c.day()||!c.tales.with(5))return null;
            int translation=c.stories.choice(5,1);
            if(translation==0)return null;
            condition=heardDay==c.day()&&heard!=null?heard[c.here]:0;
            kind=translation==1?DIRECT:condition!=0?BEFORE:BRIEF;
        }
        int to=signed?c.questTo:c.offer();
        int fee=signed?c.questReward:c.reward(to);
        if(condition==0)condition=terms(c,to);
        int issue=signed?c.deadline:c.day();
        int id=(signed?0:c.here+1)*64+to;
        int stamp=(fee*8+(signed?0:c.postDays(to)))*32+kind*6+condition;
        int packet=Terrain.hash(c.seed+stamp,issue,id)|1;
        return new Quote(kind,condition,packet,fee);
    }
    View view(Campaign c){
        Quote q=quote(c);
        if(q==null)return null;
        boolean brief=q.state==BRIEF,signed=c.questTo>=0;
        String title=brief?"弥罗说个大意":"弥罗照原话念";
        String speech=brief?gist(q.clause):WORDS[q.clause];
        String effect=brief?"":switch(q.clause){
            case LATE->"逾期倒赔 "+q.fee+" 银";
            case WET->q.state==AFTER?"信纸受潮，送到只付 "+half(q.fee)+" 银":"签条注明已潮，按时送到付全额";
            // BEFORE freezes what was disclosed at the post, potentially
            // hours before signature. Only live danger can be proven here.
            // The signed text, fee and seal never change with the front.
            case BORDER->signed&&q.state!=BEFORE?"接信时目的地有战事，酬金不变":
                danger(c,signed?c.questTo:c.offer())?"目的地有战事，酬金不变":"";
            default->"";
        };
        boolean canAsk=brief&&c.stories.tasks.selective(c);
        String button=!brief?"":!canAsk?"弥罗不在队中":signed?"补问原话":"问原话";
        String hint=!brief?"":signed?"条款已定，只能听个明白":"不花时间，听完可以不接";
        return new View(q.ticket,canAsk,title,speech,effect,button,hint);
    }
    void ask(Campaign c,int packet){
        Quote q=quote(c);
        if(q==null||q.state!=BRIEF||packet!=q.ticket||!c.stories.tasks.selective(c))return;
        if(c.questTo>=0){
            state=AFTER;
            c.note(RanksTalk.speak("弥罗",QUESTION));
            c.chronicle.reply(c,0,"驿信送往"+c.sites.get(c.questTo).name,QUESTION,WORDS[clause]);
        }else{
            // A change of flag after the player asked must not substitute
            // new wording at signature. Each posting house has its own seal.
            if(heardDay!=c.day()||heard==null){heardDay=c.day();heard=new byte[c.sites.size()];}
            heard[c.here]=(byte)q.clause;
            c.note(RanksTalk.speak("弥罗",WORDS[q.clause]));
        }
    }
    boolean sign(Campaign c,int packet){
        Quote q=quote(c);
        if(packet!=(q==null?0:q.ticket))return false;
        state=q==null?0:q.state;clause=q==null?0:q.clause;
        heardDay=0;heard=null;
        return true;
    }
    void receipt(Campaign c){
        c.note(RanksTalk.plus("接受委托",c.questText()));
        if(clause==WET&&recorded())c.note(RanksTalk.speak("弥罗","我在签条上写明了，收信时就是潮的。到了那头照实说，别心虚。"));
    }
    private boolean recorded(){return state==DIRECT||state==BEFORE;}
    private static int half(int fee){return fee-fee/2;}
    int payment(Campaign c){return clause==WET&&!recorded()?half(c.questReward):c.questReward;}
    void delivered(Campaign c,int paid,int renown){
        String notice=clause==WET&&!recorded()?"收信人：“里头有两处字都花了，叫我怎么看？酬金只付一半。”":
            "信件送抵"+c.sites.get(c.here).name+(clause==WET?"，签条注明已潮":"");
        if(clause!=WET||recorded())notice+="。\n收信人："+LocalTrade.delivery(c.here,clause==WET,clause==BORDER);
        close(c,RanksTalk.plus(notice,"收到 "+paid+" 银，声望 +"+renown+" 点。"));
    }
    void expire(Campaign c,String notice){
        if(c.questTo<0||c.time<c.deadline)return;
        if(clause==LATE){
            int paid=Math.min(c.questReward,c.gold);
            c.gold-=paid;
            notice=paid==0?"送信逾期，钱袋已空，无银可赔":"送信逾期，按约倒赔 "+paid+" 银";
        }
        close(c,notice);
    }
    private void close(Campaign c,String notice){
        c.note(notice);
        if(state==BRIEF&&clause<=BORDER){
            String comparison="大意："+gist(clause)+"\n原话："+WORDS[clause];
            c.chronicle.result(c,0,"驿信送往"+c.sites.get(c.questTo).name,comparison,notice);
            c.note(comparison);
            c.message=notice;
        }
        state=clause=0;
        c.questTo=-1;c.deadline=-1;c.questReward=0;
    }
    public boolean valid(Campaign c){
        if(heardDay<0||heardDay>c.day()||c.questTo< -1||c.questTo>=c.sites.size())return false;
        if(heard!=null){
            if(heard.length!=c.sites.size()||heardDay==0)return false;
            for(byte condition:heard)if(condition<0||condition>DRY)return false;
        }
        if(state==0)return clause==0;
        return state>=DIRECT&&state<=AFTER&&clause>=LATE&&clause<=DRY&&
            c.questTo>=0&&c.questReward>=0&&c.deadline>0&&heard==null;
    }
}
