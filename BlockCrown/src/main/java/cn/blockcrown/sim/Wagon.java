package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Stories.name;
import static cn.blockcrown.sim.WagonLines.*;

/** A conversation belongs to two people, not their current offices. Only the signed
 * variant and the historical answer survive a change of kingdom, crew or evidence. */
public final class Wagon {
    public record Page(int id,int first,int second,String title,String blocked,String[] lines,
                       Stories.Option[] options,String selected,String[] after,int day,int choice){
        public int speaker(boolean result,int row){
            if(row<0||row>=(result?after:lines).length||result&&choice<=0)return -1;
            return WagonDelivery.cue(id,result?choice:0,row).speaker(first,second);
        }
        public String voice(boolean result,int row,String fragment){
            return speaker(result,row)<0?"":WagonDelivery.words(fragment);
        }
    }
    private static final int[] A={0,0,0,1,1,4,4,6,6,0,0,1,2,4,4,5,5},B={2,2,2,3,3,5,5,7,7,1,3,2,3,6,7,6,7},MATE={2,3,0,1,5,4,7,6};
    private static final int[] NEED_A={1,1,1,2,2,1,1,1,1},NEED_B={3,3,3,2,2,2,2,3,3};
    private final int[] when=new int[9],answer=new int[9];
    // Keep all nine v6 scenes and their indexes. The two groups share one clock.
    private static final int CHATS=9;
    private final int[] boarded=new int[8],rested=new int[8],chatWhen=new int[8],chatAnswer=new int[8];
    private int lossAt,lossId=-1,lossWitnesses,defeatWitnesses;
    private int flags;
    private int last=-1;
    private boolean watch;
    private static boolean together(Campaign c,int a,int b){
        return c.tales.with(a)&&c.tales.with(b)&&!c.stories.retired(a)&&!c.stories.retired(b)
            &&!c.stories.silent(a)&&!c.stories.silent(b);
    }
    private int available(Campaign c,int pair){
        Stories s=c.stories;
        switch(pair){
            case 0:
                if(!together(c,0,2)||answer[0]>0||answer[2]>0||s.choice(0,3)==3||s.failed(0,3)
                        ||s.stage(0)<1||s.stage(2)<3||s.failed(2,3))return -1;
                if(s.tasks.exposed(c))return answer[1]==1?-1:2;
                if(answer[1]>0)return -1;
                return s.hiddenPath()?1:0;
            case 1:
                if(!together(c,1,3)||answer[3]+answer[4]>0||s.stage(1)<2||s.stage(3)<2)return -1;
                return c.compact.publicCase(1)?4:3;
            case 2:
                if(!together(c,4,5)||answer[5]+answer[6]>0||s.stage(4)<1||s.stage(5)<2)return -1;
                return s.choice(5,3)>=2?6:5;
            case 3:
                if(!together(c,6,7)||answer[7]+answer[8]>0||s.stage(6)<1||s.stage(7)<3||s.failed(7,3))return -1;
                return s.choice(7,3)==3&&s.stage(7)<4?8:7;
            default:return -1;
        }
    }
    private static boolean casual(int id){return id>=CHATS;}
    private int picked(int id){return casual(id)?chatAnswer[id-CHATS]:answer[id];}
    private int signed(int id){return casual(id)?chatWhen[id-CHATS]:when[id];}
    public static String label(int id){return casual(id)?"路上闲话":"同车夜话";}
    private boolean aboard(Campaign c,int id){
        return boarded[id]==0||c.time-(boarded[id]-1)>=PER_DAY;
    }
    private boolean opens(Campaign c,int id){
        if(!casual(id))return available(c,id<3?0:id<5?1:id<7?2:3)==id;
        if(picked(id)!=0||!together(c,A[id],B[id])||!aboard(c,A[id])||!aboard(c,B[id]))return false;
        return id!=12||c.here<0||!c.sites.get(c.here).town;
    }
    private int since(Campaign c,int id){
        if(casual(id))return Math.max(boarded[A[id]],boarded[B[id]]);
        return Math.max(c.stories.finishedAt(A[id],NEED_A[id]),c.stories.finishedAt(B[id],NEED_B[id]));
    }
    private String blocked(Campaign c){
        if(c.encounter>=0||c.mission.active())return "先办完眼前的事";
        if(c.domain.siege>=0||c.here>=0&&c.domain.besieger(c,c.here)>=0)return Tales.BESIEGED;
        if(c.naval.afloat())return "靠岸后再谈";
        if(last>=0&&c.time-last<PER_DAY)return "上次谈完还不到一天";
        return "";
    }
    public int preferred(Campaign c){
        if(c.tales.seats()<2||!blocked(c).isEmpty())return -1;
        int result=-1;
        for(int pair=0;pair<4;pair++){
            int id=available(c,pair);
            if(id>=0&&(result<0||since(c,id)<since(c,result)))result=id;
        }
        if(result<0)for(int i=CHATS;i<SCENES.length;i++)
            if(opens(c,i)&&(result<0||since(c,i)<since(c,result)))result=i;
        return result;
    }
    public String tracker(Campaign c){
        int id=preferred(c);
        return id<0?"":"按 P 听"+name(A[id])+"和"+name(B[id])+"说《"+SCENES[id].title()+"》";
    }
    // Bit 5 remembers the grain return, bit 6 the sale. Neither can be inferred from a later ledger.
    private boolean variant(Campaign c,int id){
        if(casual(id))return false;
        if(answer[id]>0)return (flags&1<<id)!=0;
        return id==5&&c.stories.choice(18,2)==1&&!c.stories.failed(18,2)
            ||id==6&&c.stories.choice(5,3)==3&&!c.stories.failed(5,3);
    }
    private int stamp(Campaign c,int id,boolean version,int option){
        int h=31*last+id;
        h=31*h+c.tales.links[A[id]].revision;
        h=31*h+c.tales.links[B[id]].revision;
        return (h&0x0fffffff)*8+(version?4:0)+option+1;
    }
    private static int trust(int from,int by){return Math.max(0,Math.min(20,from+by));}
    private static String change(String title,int by){
        return title+(by>0?"增加 "+by+" 点":by<0?"下降 "+(-by)+" 点":"不变");
    }
    private static int delta(int id,int i,Choice choice,boolean version){
        return id==6&&i==0&&version?-1:choice.a();
    }
    private static String hint(Campaign c,int id,int i,Choice choice,boolean version){
        List<String> bits=new ArrayList<>();
        int a=delta(id,i,choice,version),b=choice.b();
        if(a!=0){int from=c.tales.links[A[id]].trust;bits.add(change(name(A[id])+"的信任",trust(from,a)-from));}
        if(b!=0){int from=c.tales.links[B[id]].trust;bits.add(change(name(B[id])+"的信任",trust(from,b)-from));}
        switch(choice.effect()){
            case XP->bits.add("部队经验增加 3 点");
            case SPIRIT->bits.add(change("士气",Math.min(2,100-c.morale)));
            case SOUP->bits.add("用掉 3 份面包");
            case HIDE->bits.add("用掉 1 份皮革");
            case LOAF->bits.add("用掉 1 份面包");
            case WELL->bits.add(change("渡鸦驿民心",Math.min(3,100-c.compact.popularity(44))));
        }
        return String.join("，",bits);
    }
    private Page page(Campaign c,int id){
        Scene scene=SCENES[id];boolean past=picked(id)>0,version=variant(c,id);
        String[] lines=scene.lines().clone();
        if(id==5&&version)lines[1]=RETURNED;
        Stories.Option[] choices=new Stories.Option[past?0:scene.choices().length];
        String reason=past?"":blocked(c);
        for(int i=0;i<choices.length;i++){
            Choice o=scene.choices()[i];
            String disabled=!reason.isEmpty()?reason:switch(o.effect()){
                case SOUP->c.cargo[0]<3?"还缺 "+(3-c.cargo[0])+" 份面包":Aftermath.reserved(c,0,3);
                case HIDE->Aftermath.reserved(c,4,1);
                case LOAF->Aftermath.reserved(c,0,1);
                default->"";
            };
            choices[i]=new Stories.Option(o.label(),hint(c,id,i,o,version),disabled,stamp(c,id,version,i));
        }
        String selected="";String[] after={};
        if(past){
            Choice choice=scene.choices()[picked(id)-1];
            selected=choice.label();after=choice.response().clone();
            if(id==6&&version&&answer[id]==1){
                after=Arrays.copyOf(after,after.length+1);after[after.length-1]=PAID;
            }
        }
        return new Page(id,A[id],B[id],scene.title(),reason,lines,choices,selected,after,past?(signed(id)-1)/PER_DAY+1:0,picked(id));
    }
    public List<Page> pages(Campaign c){
        List<Page> list=new ArrayList<>();
        for(int pair=0;pair<4;pair++){
            int id=available(c,pair);
            if(id>=0)list.add(page(c,id));
        }
        for(int i=CHATS;i<SCENES.length;i++)if(opens(c,i))list.add(page(c,i));
        for(int i=0;i<SCENES.length;i++)if(picked(i)>0)list.add(page(c,i));
        list.sort(Comparator.<Page>comparingInt(p->p.day()>0?2:casual(p.id())?1:0)
            .thenComparingInt(p->p.day()>0?-signed(p.id()):since(c,p.id())));
        return List.copyOf(list);
    }
    private static void shift(Campaign c,int id,int by,boolean partner){
        Tales.Link l=c.tales.links[id];
        int updated=trust(l.trust,by);
        if(partner)updated=Math.max(Math.min(l.trust,2),updated);
        if(updated!=l.trust){l.trust=updated;l.revision++;}
    }
    void choose(Campaign c,int id,int ticket){
        if(id<0||id>=SCENES.length||picked(id)>0||ticket<=0||!blocked(c).isEmpty()||!opens(c,id))return;
        Page p=page(c,id);
        for(int i=0;i<p.options().length;i++){
            Stories.Option option=p.options()[i];
            if(option.packet()!=ticket)continue;
            if(!option.available()){c.message=option.blocked();return;}
            boolean v=variant(c,id);Choice choice=SCENES[id].choices()[i];
            if(v)flags|=1<<id;
            last=c.time;
            if(casual(id)){chatWhen[id-CHATS]=last+1;chatAnswer[id-CHATS]=i+1;}
            else{when[id]=last+1;answer[id]=i+1;}
            shift(c,A[id],delta(id,i,choice,v),false);shift(c,B[id],choice.b(),false);
            switch(choice.effect()){
                case XP->c.xp+=3;
                case SPIRIT->c.morale=Math.min(100,c.morale+2);
                case SOUP->c.cargo[0]-=3;
                case HIDE->c.cargo[4]--;
                case LOAF->c.cargo[0]--;
                case WELL->c.compact.localAid(c,44,3);
            }
            String title=name(A[id])+"和"+name(B[id])+"的"+label(id)+"《"+p.title()+"》";
            if(casual(id))c.message=RanksTalk.plus(title,option.hint());
            else{
                c.chronicle.choice(c,0,title,String.join(" ",page(c,id).after()),option.label());
                c.note(RanksTalk.plus(title,option.hint()));
            }
            return;
        }
    }
    private static void remark(Campaign c,int who,String words){
        if(words.isEmpty())return;
        String title=name(who)+"（在车上）";
        c.chronicle.add(c,0,title,words);c.note(name(who)+"：“"+words+"”");
    }
    void joined(Campaign c,int id){
        boarded[id]=c.time+1;rested[id]=0;
        int other=MATE[id];
        if(!together(c,id,other)){
            other=-1;
            for(int k:c.tales.riders())if(k!=id&&!c.stories.silent(k)){other=k;break;}
        }
        if(other>=0)c.message=name(other)+"：“"+WELCOME[other]+"”";
    }
    void departure(Campaign c,int id,boolean broken){
        int other=MATE[id];
        if(!c.tales.with(other)||c.stories.silent(other))return;
        if(broken)shift(c,other,-1,true);
        remark(c,other,broken?BROKE[id]:c.stories.searching(id)?SEARCH:STAYED[id]);
    }
    void rest(Campaign c){
        if(watch||c.stories.sairWhere()!=1||c.stories.sairFinal(c))return;
        if(c.tales.with(2))remark(c,2,ROAD[0]);
        else if(c.tales.with(0))remark(c,0,ROAD[1]);
        else return;
        watch=true;
    }
    void alight(int id){
        boarded[id]=rested[id]=0;
    }
    // Clock values are time + 1 so even a first-minute deployment is known.
    // For a v6 passenger the first day-end starts a fresh seven-day interval.
    void journey(Campaign c,int id,int shared,boolean dayEnd){
        var link=c.tales.links[id];
        int from=Math.max(boarded[id],rested[id]);
        if(from==0){
            if(dayEnd)rested[id]=c.time+1;
            return;
        }
        if(link.trust<2||link.trust>=16||c.time-Math.max(from-1,shared)<7*PER_DAY)return;
        link.trust++;link.revision++;rested[id]=c.time+1;
    }
    private static int witnesses(Campaign c){
        var crew=c.tales;
        return crew.companion<0?0:crew.riders|1<<crew.companion;
    }
    void fallen(Campaign c,int id){
        lossId=id;lossAt=c.time+1;lossWitnesses=witnesses(c);
    }
    void settled(Campaign c){
        defeatWitnesses=c.fieldRecord.won()||c.fieldRecord.repulsed()?0:witnesses(c);
    }
    public String memory(Campaign c,int id){
        if(!c.tales.with(id)||c.stories.silent(id))return "";
        if((lossWitnesses&1<<id)!=0&&lossAt>0&&c.time-(lossAt-1)<3*PER_DAY)
            return CampVoices.AFTER[id][0].replace("{名}",Cohort.NAME[lossId]);
        var record=c.fieldRecord;
        return (defeatWitnesses&1<<id)!=0&&record.present()&&!record.won()&&!record.repulsed()&&c.day()-record.battleDay()<2?
            CampVoices.AFTER[id][1]:"";
    }
    private static boolean stamp(int at,Campaign c){return at>=0&&at-1<=c.time;}
    private static boolean seats(int bits){return (bits&~255)==0&&Integer.bitCount(bits)<=Tales.SEATS;}
    public boolean valid(Campaign c){
        if(when==null||answer==null||when.length!=9||answer.length!=9||(flags&~96)!=0||
            boarded==null||rested==null||chatWhen==null||chatAnswer==null||boarded.length!=8||rested.length!=8||
            chatWhen.length!=8||chatAnswer.length!=8||!stamp(lossAt,c)||lossId< -1||lossId>=3||
            !seats(lossWitnesses)||!seats(defeatWitnesses))return false;
        if(lossAt==0){
            if(lossId!=-1||lossWitnesses!=0)return false;
        }else if(lossId<0||c.roll==null||c.roll.cohort==null||c.roll.cohort.status==null||
            lossId>=c.roll.cohort.status.length||c.roll.cohort.status[lossId]!=Cohort.DEAD)return false;
        if(defeatWitnesses!=0&&(!c.fieldRecord.present()||c.fieldRecord.won()||c.fieldRecord.repulsed()))return false;
        for(int i=0;i<8;i++){
            var link=c.tales.links[i];
            if(!stamp(boarded[i],c)||!stamp(rested[i],c)||!stamp(link.parted,c)||
                rested[i]>0&&rested[i]<boarded[i]||
                !c.tales.with(i)&&(boarded[i]!=0||rested[i]!=0)||
                link.parted!=0&&(c.tales.with(i)||link.phase!=Tales.FRIEND||link.site<0||link.site>=c.sites.size()))return false;
        }
        int latest=-1;
        for(int i=0;i<SCENES.length;i++){
            int time=signed(i),choice=picked(i);
            if(!stamp(time,c)||choice<0||choice>SCENES[i].choices().length)return false;
            if((choice==0)!=(time==0)||choice==0&&(flags&1<<i)!=0)return false;
            if(time>0){
                for(int j=0;j<i;j++)if(signed(j)>0&&Math.abs(time-signed(j))<PER_DAY)return false;
                latest=Math.max(latest,time-1);
            }
        }
        return last==latest&&(answer[0]==0||answer[1]+answer[2]==0)
            &&(answer[1]==0||answer[2]==0||answer[1]!=1&&when[2]>when[1])
            &&answer[3]*answer[4]+answer[5]*answer[6]+answer[7]*answer[8]==0;
    }
}
