package cn.blockcrown.sim;

import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.ParleyText.*;
import static cn.blockcrown.sim.Relations.DRAFT;
import static cn.blockcrown.sim.WarCouncil.S;

/** A cancellable settlement draft for each opposing crown. Land, prisoners
 * and indemnities transfer only through the same accepted settlement. */
public final class PeaceTerms {
    static final int SEND=1, PAY=2, CLAIM=3, TRADE=4, FREE_LORDS=5, CEDE=6, RETURN=7,
        RECOVER=8, CLEAR=9, HEARING=10, ACCEPT=11, EDIT=12, DECLINE=13;
    private static final int DAYS=112;
    static final class Draft {
        int amount,first=-1,second=-1,take=-1,edition,next,expires,returning,promise;
        boolean free,trade,amended;
        String report="";
        void clear(){
            amount=0;first=second=take=-1;free=trade=false;edition++;
        }
        void leave(){clear();expires=promise=0;amended=false;}
        boolean valid(){
            return amount>=-5&&amount<=5&&first>=-1&&first<48&&second>=-1&&second<48&&
                (first<0||first!=second)&&take>=-1&&take<48&&edition>=0&&next>=0&&expires>=0&&returning>=0&&
                promise>=0&&promise<=5&&(expires>0||!amended&&promise==0)&&report!=null&&report.length()<=220;
        }
    }
    private static Draft[] init(){
        Draft[] a=new Draft[CROWN];for(int i=0;i<CROWN;i++)a[i]=new Draft();return a;
    }
    Draft[] papers=init();
    static boolean ruling(Campaign c){return c.career.rank==7&&c.career.realm==CROWN;}
    static boolean active(Campaign c,int side){
        return ruling(c)&&side>=0&&side<CROWN&&c.compact.decrees.effective(side)==side&&c.domain.hostile(CROWN,side);
    }
    private static boolean front(Campaign c,int side){return FrontTreaties.pair(c,CROWN,side)>=0;}
    void war(int side){
        if(side<0||side>=CROWN)return;
        Draft d=papers[side];d.leave();d.next=d.returning=0;d.report="";
    }
    private static int ruler(Campaign c,int side){
        int id=c.war.nations[side].ruler;
        if(id<0||id>=16||c.compact.absent(c,id))return -1;
        Party p=lord(c,id);
        return p!=null&&p.faction==side?id:-1;
    }
    private static String sender(Campaign c,int side){
        int id=ruler(c,side);
        return id<0?side==5?"行会代理":"临时执政":LORDS[id];
    }
    private static String voice(Campaign c,int side){
        return sender(c,side)+"的信：“"+line("来使",ruler(c,side))+"”";
    }
    private static String messenger(String label){return "使者：“"+line("使者",label)+"”";}
    private static boolean incoming(Campaign c,Draft d){return d.expires>c.day();}
    private static int funds(Campaign c,int side){return Math.max(0,c.war.nations[side].treasury/S);}
    private static int promised(Campaign c,int side,Draft d){return Math.min(d.promise,funds(c,side));}
    private static int prisoners(Campaign c,int side){
        int mask=0;
        for(int i=0;i<16;i++)if(c.compact.detained(i)==Compact.PRISON&&c.compact.holder(i)==CROWN&&
            c.compact.absent(c,i)&&lord(c,i).faction==side)mask|=1<<i;
        return mask;
    }
    private static String prisoners(int mask){
        StringBuilder b=new StringBuilder();
        for(int i=0;i<16;i++)if((mask&1<<i)!=0){if(!b.isEmpty())b.append("、");b.append(LORDS[i]);}
        return b.isEmpty()?"无在押领主":b.toString();
    }
    private static boolean lawful(Campaign c,int i,int side,boolean take){
        if(i<0||i>=c.sites.size()||c.domain.siege==i||c.domain.besieger(c,i)>=0)return false;
        int legal=c.compact.congress.legal(i);
        Site s=c.sites.get(i);
        if(!take)return s.faction==CROWN&&legal==side;
        return s.faction==side&&(legal==CROWN||c.compact.decrees.foundingSite(i));
    }
    private static int cycle(Campaign c,int current,int side,boolean take,int skip){
        for(int i=current+1;i<c.sites.size();i++)if(i!=skip&&lawful(c,i,side,take))return i;
        return -1;
    }
    private static String settlement(Campaign c,int site){return site<0?"无":c.sites.get(site).name;}
    private static int value(Campaign c,int side,Draft d){
        int terms=10+(d.first>=0?15:0)+(d.second>=0?15:0)-(d.take>=0?15:0)+
            4*d.amount+(d.free?10:0)+(d.trade?5:0);
        return c.compact.terms(c,side,CROWN,terms);
    }
    public int value(Campaign c,int side){return side<0||side>=CROWN?0:value(c,side,papers[side]);}
    public int indemnity(int side){return side<0||side>=CROWN?0:papers[side].amount*S;}
    public int fee(Campaign c,int side){return side<0||side>=CROWN?0:fee(c,papers[side]);}
    private static int fee(Campaign c,Draft d){return incoming(c,d)?0:S;}
    private static String block(Campaign c,int side,Draft d){
        if(!active(c,side)||front(c,side))return "两国局势已变";
        if(c.day()<d.next&&!incoming(c,d))return "第 "+d.next+" 日再派使者";
        if(d.first>=0&&!lawful(c,d.first,side,false)||d.second>=0&&!lawful(c,d.second,side,false)||
           d.take>=0&&!lawful(c,d.take,side,true))return "土地易主或正被围困，请改拟条款";
        if(d.take>=0&&c.war.score(CROWN,side)<20)return "索还故土须有 20 点战争分";
        if(d.free&&prisoners(c,side)==0)return "已无在押领主";
        if(-d.amount>funds(c,side))return "对方国库不足";
        return missing(c,fee(c,d)+Math.max(0,d.amount)*S);
    }
    boolean attention(Campaign c){
        for(int s=0;s<CROWN;s++)if(active(c,s)&&incoming(c,papers[s]))return true;
        return false;
    }
    void list(Campaign c,List<Entry> out){
        for(int s=0;s<CROWN;s++)if(active(c,s)){
            Draft d=papers[s];boolean visit=incoming(c,d);
            out.add(new Entry(DRAFT+s,c.country(s)+(visit?"来使":"议和"),
                front(c,s)?"战线和谈":visit?"答复剩余 "+(d.expires-c.day())+" 日":c.day()<d.next?"第 "+d.next+" 日可再派使者":"拟订和约",s,visit));
        }
    }
    Sheet page(Campaign c,int side){
        if(!active(c,side))return null;
        Draft d=papers[side];
        String name=c.country(side);int mask=prisoners(c,side);
        int version=d.edition*307+c.day()*101+mask*23+c.war.opened(CROWN,side)*19+
            11*value(c,side,d)+ruler(c,side)+funds(c,side)*13;
        Folio f=new Folio(DRAFT+side,version,"与"+name+"和谈",front(c,side)?"战线和谈":incoming(c,d)?"对方已派使者":"拟订和约",-1,side,-1);
        f.line(BookRows.line("我方战争分",c.war.score(CROWN,side)+" 点"))
            .line(BookRows.line("对方厌战",c.war.nations[side].wear+" 点"));
        if(front(c,side)){
            int j=FrontTreaties.pair(c,CROWN,side),hall=c.fronts.venue(j);
            f.line("停战条款由《"+WAR[j]+"》战线会议裁决。");
            if(hall>=0){f.place=hall;return f.line("双方已在"+Folio.site(c,hall)+"开议，请在战线页查看条款。").sheet();}
            if(c.fronts.requested(j))return f.line("请求已递交，等候双方排定会期。").sheet();
            return f.add(HEARING,"请求开议","转呈战线，不预收使团费").sheet();
        }
        if(incoming(c,d)&&!d.amended){
            int silver=promised(c,side,d)*S;
            return f.line(voice(c,side)).line(BookRows.line("双方各守其地","停战 112 日"))
                .line(BookRows.line("对方赔付",silver+" 银"))
                .line(BookRows.line("使者离开日期","第 "+d.expires+" 日")).line("拒绝或未答复，两国关系 −5 点。")
                .add(ACCEPT,player("来使答应"),"立即签约，免使团费")
                .add(EDIT,player("来使修改"),"打开草案，使者在场时免使团费")
                .add(DECLINE,player("来使回绝"),"送走使者，两国关系 −5 点").sheet();
        }
        int points=value(c,side,d),pay=fee(c,d);
        f.line(d.report).line(BookRows.line("停战期限",DAYS+" 日"))
            .line(BookRows.line("对方接受值",points+" 点")).line(BookRows.line("签约所需","至少 50 点"))
            .line(BookRows.line("赔款",d.amount==0?"无":(d.amount>0?"我方":"对方")+"支付 "+Math.abs(d.amount)*S+" 银"))
            .line(BookRows.line("归还领地",d.first<0&&d.second<0?"无":d.first<0?settlement(c,d.second):
                settlement(c,d.first)+(d.second<0?"":"、"+settlement(c,d.second))))
            .line(BookRows.line("索回领地",settlement(c,d.take)))
            .line(BookRows.line("两国通商",d.trade?DAYS+" 日":"不另议")).line(BookRows.line("释放领主",d.free?prisoners(mask):"不议释俘"))
            .line(BookRows.line("使团费用",pay==0?"使者在场，免收":pay+" 银"))
            .line(BookRows.line("签约需备",pay+Math.max(0,d.amount)*S+" 银")).line("遭拒后须等 14 日才可再派使者。");
        String reason=block(c,side,d);
        f.add(SEND,player("递草案"),"对方接受值 "+points+" 点，"+
            (points>=50?"可签约":"低于 50 点会被拒绝")+(pay>0?"，使团费用不退":""),reason);
        f.add(PAY,d.amount<0?"少索取 120 银":"我方多付 120 银","我方赔款上限 600 银，接受值 +4 点",d.amount>=5?"已达上限":"");
        f.add(CLAIM,d.amount>0?"我方少付 120 银":"多索取 120 银","最多索取 "+S*Math.min(5,funds(c,side))+" 银，接受值 −4 点",
            d.amount<=-Math.min(5,funds(c,side))?"已到对方上限":"");
        f.add(TRADE,d.trade?"撤去通商":"通商 112 日",d.trade?"取消通商，接受值 −5 点":"约定通商，接受值 +5 点");
        if(mask!=0||d.free)f.add(FREE_LORDS,d.free?"取消释放":"放回在押领主",prisoners(mask)+"，接受值 "+(d.free?"−10":"+10")+" 点");
        if(d.first!=-1||cycle(c,-1,side,false,-1)>=0){
            f.add(CEDE,"归还第一处地",transfer(c,side,d.first,d.second,false));
            f.add(RETURN,"归还第二处地",transfer(c,side,d.second,d.first,false));
        }
        if(d.take!=-1||cycle(c,-1,side,true,-1)>=0)f.add(RECOVER,"索回故土",
            transfer(c,side,d.take,-1,true),d.take<0&&c.war.score(CROWN,side)<20?"战争分须达 20 点":"");
        f.add(CLEAR,"重拟草案","清除附加条款，不花银币");
        return f.sheet();
    }
    private static String transfer(Campaign c,int side,int current,int skip,boolean take){
        int next=cycle(c,current,side,take,skip);
        if(next<0&&current<0)return "没有可选领地";
        String change=next<0?"取消"+(take?"索回":"归还"):(take?"索回":"归还")+settlement(c,next);
        if(current>=0&&next>=0)return "改为"+change+"，接受值不变";
        return change+"，接受值 "+(take==(next<0)?"+15":"−15")+" 点";
    }
    private void sign(Campaign c,int side,Draft d,boolean offer){
        int amount=(offer?-promised(c,side,d):d.amount)*S;
        int group=offer||!d.free?0:prisoners(c,side);
        if(!c.war.peace(c,CROWN,side,DAYS))return;
        c.gold-=amount;c.war.nations[side].treasury+=amount;
        String detail=amount==0?"无赔款":(amount>0?"我方":"对方")+"赔付 "+Math.abs(amount)+" 银";
        if(!offer){
            if(d.first>=0){detail+="，归还"+settlement(c,d.first);c.war.cede(c,d.first,side);}
            if(d.second>=0){detail+="，归还"+settlement(c,d.second);c.war.cede(c,d.second,side);}
            if(d.take>=0){detail+="，索回"+settlement(c,d.take);c.war.cede(c,d.take,CROWN);}
            if(d.trade){c.war.trade(c,CROWN,side,DAYS);detail+="，两国通商";}
            if(group!=0){
                detail+="，释放"+prisoners(group);
                for(int i=0;i<16;i++)if((group&1<<i)!=0)c.compact.release(i);
            }
        }
        c.war.relate(CROWN,side,5);
        String title="与"+c.country(side)+"停战 "+DAYS+" 日";
        String answer=messenger(offer?"来使答应":"我方签成");
        c.chronicle.reply(c,Chronicle.PEACE,title,detail,answer);
        Folio.reply(c,side,-1,title,RanksTalk.plus(answer,detail));
        d.leave();d.next=0;d.report="";
    }
    private void dismiss(Campaign c,int side,Draft d,boolean expired){
        d.leave();c.war.relate(CROWN,side,-5);
        d.report=messenger(expired?"来使逾期":"来使回绝");
        Folio.reply(c,side,-1,c.country(side)+"来使离开，两国关系 −5 点",d.report);
    }
    void choose(Campaign c,int side,int action){
        if(!active(c,side))return;
        Draft d=papers[side];d.edition++;
        if(front(c,side)){
            if(action==HEARING){
                c.fronts.petition(c,CROWN);
                int j=FrontTreaties.pair(c,CROWN,side),hall=c.fronts.venue(j);
                if(hall>=0)c.message=WAR[j]+"已在"+Folio.site(c,hall)+"开议。";
                else if(c.fronts.requested(j))c.message=WAR[j]+"的请求已递交，等候会期。";
            }
            return;
        }
        if(incoming(c,d)&&!d.amended){
            if(action==ACCEPT)sign(c,side,d,true);
            else if(action==EDIT){d.clear();d.amount=-promised(c,side,d);d.amended=true;d.report=messenger("来使修改");}
            else if(action==DECLINE)dismiss(c,side,d,false);
            return;
        }
        switch(action){
            case PAY->d.amount++;
            case CLAIM->d.amount--;
            case TRADE->d.trade=!d.trade;
            case FREE_LORDS->d.free=!d.free;
            case CEDE->d.first=cycle(c,d.first,side,false,d.second);
            case RETURN->d.second=cycle(c,d.second,side,false,d.first);
            case RECOVER->d.take=cycle(c,d.take,side,true,-1);
            case CLEAR->d.clear();
            case SEND->{
                if(!block(c,side,d).isEmpty())return;
                int accepted=value(c,side,d),paid=fee(c,d);
                c.gold-=paid;
                c.relations.familyVoice[side]=0;
                if(accepted>=50)sign(c,side,d,false);
                else{
                    d.expires=d.promise=0;d.amended=false;d.next=c.day()+14;
                    d.report=messenger(accepted>=35?"我方差些":"我方不成");
                    int id=ruler(c,side);
                    String reply=accepted<35||id<0?"":LORDS[id]+"的回信：“"+line("书信",id,0)+"”";
                    Folio.reply(c,side,-1,"和谈未果，接受值 "+accepted+" 点，未达 50 点"+(paid>0?"，已付使团费 "+paid+" 银":""),RanksTalk.plus(d.report,reply));
                }
            }
        }
    }
    void day(Campaign c){
        for(int s=0;s<CROWN;s++){
            Draft d=papers[s];
            if(!active(c,s)||front(c,s)){
                if(d.expires>0||d.next>0||d.amount!=0||d.first>=0||d.second>=0||d.take>=0||d.trade||d.free)war(s);
                continue;
            }
            if(d.expires>0){
                if(!incoming(c,d))dismiss(c,s,d,true);
                continue;
            }
            if(c.day()<d.returning||c.day()<d.next)continue;
            var other=c.war.nations[s];
            if(other.policy!=WarCouncil.PEACE&&(other.wear<60||c.war.nations[CROWN].wear<60))continue;
            d.edition++;d.returning=c.day()+28;d.expires=c.day()+7;d.amended=false;
            d.promise=Math.min(funds(c,s),Math.min(5,Math.max(0,c.war.score(CROWN,s)/10)));
            c.compact.news(c,s,-1,c.country(s)+"来使，请在七日内答复",voice(c,s));
        }
    }
    boolean valid(Campaign c){
        if(papers==null||papers.length!=CROWN)return false;
        for(Draft d:papers)if(d==null||!d.valid())return false;
        return true;
    }
}
