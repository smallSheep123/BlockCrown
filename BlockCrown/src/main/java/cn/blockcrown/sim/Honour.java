package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;

/** Facts remain owned by their original ledgers. Only new, witnessed events go here. */
public final class Honour {
    public static final int WORD=0, CARE=1, VALOUR=2;
    public static final String[] VALUES={"守信","体恤","勇武"};
    public static final String[] BYNAMES={"本名","老后卫","门闩","满勺","准信儿","老名册","铁算盘","夜猫子","双份饭"};
    private int[] gains=new int[3],debts=new int[3],restore=new int[3];
    private int walls,lastOdds=-20,call,serial,greeted;
    private boolean rear,night;
    public record Change(int day,int value,int amount,String reason){}
    private ArrayList<Change> recent=new ArrayList<>();
    public List<Change> history(){return List.copyOf(recent);}

    private static int lapses(Campaign c){
        int n=0;
        for(var link:c.tales.links)n+=Math.min(4,Math.max(0,link.broken));
        return Math.min(4,n);
    }
    public int inherited(Campaign c,int value){
        return switch(value){
            case WORD -> 2*c.compact.kept-4*c.compact.broken-lapses(c)+Math.min(4,c.career.contracts/5)
                -(c.roll.falseName()?2:0)-(c.roll.ghost()?2:0);
            case CARE -> 2*c.compact.care-2*c.compact.profit+Math.min(4,c.company.pardoned/10);
            case VALOUR -> Math.min(4,c.career.covered/3)+Math.min(6,c.compact.savedLords()*2);
            default -> 0;
        };
    }
    public int value(Campaign c,int i){
        return i<0||i>2?0:Math.min(20,Math.max(-20,inherited(c,i)+gains[i]-debts[i]));
    }
    /** Preview a single positive mark. An inherited score can already lie outside the display range. */
    public boolean addsPoint(Campaign c,int i){
        return i>=WORD&&i<=VALOUR&&gains[i]<40&&
            Math.min(20,Math.max(-20,inherited(c,i)+gains[i]+1-debts[i]))>value(c,i);
    }
    public int total(Campaign c){return value(c,WORD)+value(c,CARE)+value(c,VALOUR);}
    public String reputation(Campaign c){
        int n=total(c);
        return n>=30?"可以托付":n>=10?"名声不错":n<=-30?"臭名在外":n<=-10?"靠不住":"说法不一";
    }
    public String summary(Campaign c){
        return "守信 "+value(c,WORD)+" 点，体恤 "+value(c,CARE)+" 点，勇武 "+value(c,VALOUR)+" 点。"+reputation(c);
    }
    public String source(Campaign c,int i){
        String base=switch(i){
            case WORD -> "守约 "+c.compact.kept+" 次，加 "+2*c.compact.kept+" 点。\n破约 "+c.compact.broken+" 次，扣 "+4*c.compact.broken+" 点。"+
                "\n对旅伴失约扣 "+lapses(c)+" 点，最多扣 4 点。\n送信 "+c.career.contracts+" 封，每 5 封加 1 点，已加 "+Math.min(4,c.career.contracts/5)+" 点，最多加 4 点。"+
                (c.roll.falseName()?"\n顶名扣 2 点。":"")+(c.roll.ghost()?"\n假账扣 2 点。":"");
            case CARE -> "恤民 "+c.compact.care+" 次，加 "+2*c.compact.care+" 点。\n逐利 "+c.compact.profit+" 次，扣 "+2*c.compact.profit+" 点。"+
                "\n释放俘虏 "+c.company.pardoned+" 人，每 10 人加 1 点，已加 "+Math.min(4,c.company.pardoned/10)+" 点，最多加 4 点。";
            default -> "护援 "+c.career.covered+" 次，每 3 次加 1 点，已加 "+Math.min(4,c.career.covered/3)+" 点，最多加 4 点。"+
                "\n救下主将 "+c.compact.savedLords()+" 人，加 "+Math.min(6,c.compact.savedLords()*2)+" 点，最多加 6 点。"+
                "\n守城胜利 "+walls+" 次，仅计入外号条件。";
        };
        return base+"\n其他事迹加 "+gains[i]+" 点。"+(debts[i]>0?"\n尚扣 "+debts[i]+" 点。若不再犯，第 "+restore[i]+" 日起每 28 天减轻 1 点。":"");
    }
    public int standing(Campaign c,int i){int v=value(c,i);return v>=8?1:v<=-8?-1:0;}
    public int resolve(Campaign c){return 3*standing(c,VALOUR);}
    public int proposal(Campaign c){return 5*standing(c,WORD);}
    public String support(Campaign c){int n=proposal(c);return n==0?"":"  守信"+(n>0?" +":" ")+n+" 点";}
    public int recruitment(Campaign c){return Campaign.HIRE-(standing(c,CARE)>0?2:0);}
    public int volunteers(Campaign c,int site,int fresh){
        if(fresh==0||c.sites.get(site).town||c.compact.popularity(site)>=40||standing(c,CARE)>=0)return fresh;
        // Carry half a volunteer through odd days, without consuming the campaign RNG.
        return (fresh+((site+c.day())&1))/2;
    }

    public boolean unlocked(Campaign c,int i){
        return switch(i){
            case 0 -> true;
            case 1 -> rear;
            case 2 -> walls>=2;
            case 3 -> c.compact.care>=3;
            case 4 -> c.career.contracts>=10;
            case 5 -> c.roll.readNames()&&!c.roll.falseName()&&!c.roll.ghost();
            case 6 -> c.compact.profit>=3;
            case 7 -> night;
            case 8 -> c.roll.ghost();
            default -> false;
        };
    }
    private int byname(Campaign c){
        return c.roll.ghost()?8:night?7:unlocked(c,call)?call:0;
    }
    boolean introduce(Campaign c){int id=byname(c);return id>0&&id<=6;}
    public String nickname(Campaign c){return BYNAMES[byname(c)];}

    /** Called only after line of sight and the actual speaker were verified.
     * A stranger or an ordinary greeting cannot consume a special response. */
    public Courtesy.Reply salute(Campaign c,int site,int job,boolean guard,boolean ours,int peer){
        int id=byname(c),rank=c.career.rank;
        if(id==0||greeted==c.day())return null;
        var local=site<0||site>=c.sites.size()?null:c.sites.get(site);
        if(local!=null&&c.domain.hostile(c.career.realm,local.faction))return null;
        String key="title"+id;
        if(ours){
            if(id==1||id==5){
                int needed=id==1?1:2;
                if(peer!=needed){
                    if(peer>=0||ComradeLook.present(c,needed))return null;
                    key+="other";
                }else if(!ComradeLook.present(c,needed))return null;
            }else if(id!=8||rank>=5||peer>=0)return null;
        }else{
            if(local==null)return null;
            boolean allowed=switch(id){
                case 2->rank!=7&&local.town&&(guard||job==6)&&
                    (local.faction==c.career.realm||local.lord==Dominion.HOLDER);
                case 3->!local.town&&job==4;
                case 4->job==3;
                case 6->job==2;
                case 7->guard&&rank<5;
                default->false;
            };
            if(!allowed)return null;
        }
        String words=FamilyWords.get(8,key);
        if(words.isEmpty())return null;
        greeted=c.day();
        return new Courtesy.Reply(Motion.GREET,words);
    }
    public int seal(){return serial;}
    void address(Campaign c,int n,int version){
        if(version!=serial||n<0||n>6||night||c.roll.ghost()||!unlocked(c,n))return;
        call=n;serial++;c.message="当前称呼为"+nickname(c)+"。";
    }

    private void entry(Campaign c,int i,int amount,String reason){
        recent.add(0,new Change(c.day(),i,amount,reason));
        if(recent.size()>12)recent.remove(recent.size()-1);
    }
    // An old ledger may change during a council decision, battle or day end.
    // Compare only that source. Explicit marks already notify the household.
    record Conduct(int word,int care,int valour){}
    Conduct before(Campaign c){
        if(c.household!=null)for(var a:c.household.people)if(a.met>0&&!a.closed())
            return new Conduct(inherited(c,WORD),inherited(c,CARE),inherited(c,VALOUR));
        return null;
    }
    void after(Campaign c,Conduct old){
        if(old==null)return;
        for(int i=0;i<3;i++){
            int base=switch(i){case WORD->old.word;case CARE->old.care;default->old.valour;};
            int prior=Math.max(-20,Math.min(20,base+gains[i]-debts[i]));
            c.household.witness(c,i,value(c,i)-prior);
        }
    }
    void mark(Campaign c,int i,int amount,String reason){
        mark(c,i,amount,reason,true);
    }
    private void mark(Campaign c,int i,int amount,String reason,boolean witnessed){
        if(i<0||i>2||amount==0)return;
        int before=value(c,i);
        if(amount>0)gains[i]=Math.min(40,gains[i]+amount);
        else{debts[i]=Math.min(40,debts[i]-amount);restore[i]=c.day()+28;}
        entry(c,i,amount,reason);
        if(witnessed&&c.household!=null)c.household.witness(c,i,value(c,i)-before);
    }
    void after(Campaign c,int site,int action){
        mark(c,CARE,action==1?1:action==2?-2:-6,c.sites.get(site).name+"，"+(action==1?"安抚":action==2?"征粮":"焚毁"));
        if(action==3)c.household.burned(c,site);
    }
    void raised(Campaign c,int answer){
        if(answer==1)mark(c,WORD,2,"当面辞别");
        if(answer==5)mark(c,WORD,1,"写信辞别");
        if(answer==2){night=true;mark(c,WORD,-4,"连夜离营");}
    }
    void rear(Campaign c){if(!rear){rear=true;mark(c,VALOUR,3,"亲自断后");}}
    void battle(Campaign c,boolean won,boolean personal,int allies,int enemies,int fort){
        if(won&&fort>=0)walls=Math.min(1_000_000,walls+1);
        if(!personal)return;
        if(won&&2L*enemies>=3L*allies&&allies>0&&c.day()-lastOdds>=3){
            lastOdds=c.day();mark(c,VALOUR,2,"以少胜多");
        }
    }
    public void withdraw(Campaign c){
        // Greta has a separate, stronger response to abandoning the wounded.
        mark(c,VALOUR,-2,"留下伤兵撤退",false);c.household.abandoned(c);
    }
    void day(Campaign c){
        for(int i=0;i<3;i++)if(debts[i]>0&&c.day()>=restore[i]){
            debts[i]--;restore[i]=debts[i]>0?c.day()+28:0;entry(c,i,1,"二十八日未再犯");
        }
    }
    public void inherit(Campaign c){
        // Earlier campaigns did record the choice, but not whether a personal rearguard won.
        night=c.roll.slippedAway();
    }
    private static boolean triple(int[] a){return a!=null&&a.length==3;}
    public boolean valid(Campaign c){
        if(!triple(gains)||!triple(debts)||!triple(restore)||serial<0||call<0||call>6||
           walls<0||greeted<0||greeted>c.day()||recent==null||recent.size()>12||lastOdds>c.day())return false;
        for(int i=0;i<3;i++)if(gains[i]<0||gains[i]>40||debts[i]<0||debts[i]>40||
            restore[i]<0||restore[i]>c.day()+28||(debts[i]==0)!=(restore[i]==0))return false;
        for(Change row:recent)if(row==null||row.day<1||row.day>c.day()||row.value<0||row.value>2||
            row.amount==0||row.amount>20||row.amount< -20||row.reason==null||row.reason.length()>80)return false;
        return true;
    }
}
