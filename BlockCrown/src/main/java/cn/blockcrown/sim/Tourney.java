package cn.blockcrown.sim;

/** One entry per town and edition. The schedule is a pure function of the
 * strategic date; looking ahead never consumes campaign randomness. */
public final class Tourney {
    public static final int ENTER=1,WATCH=2,JOIN=3,SMALL=4,LARGE=5,LEAVE=6;
    public static final int PERIOD=18,DAYS=3,FEE=12,PRIZE=160,FAME=5;
    public static final String WATCHING="看台",STAGING="候场",DUEL="擂台",RIDE="骑战",STOP="赛果";
    public static boolean fieldUnit(String unit){
        return WATCHING.equals(unit)||STAGING.equals(unit)||DUEL.equals(unit)||RIDE.equals(unit)||STOP.equals(unit);
    }
    private static final String[] TITLES={"八进四（步战）","四进二（骑战）","决赛（步战）"};
    private static final String[] BANDS={"赤带","青带","白带","绿带","金带","黑带","蓝带","紫带"};
    private int site=-1,start,flag=-1,stage,stake;
    private int[] used=new int[Realm.PLACES.length];
    private int last=-1,when,won,paid,crowns;
    // This receipt deliberately never survives a reload. Entry has already
    // been spent if the process goes down after the player enters the ring.
    private transient Bout ticket;
    public record Bout(int host,int opening,int side,int round,int bet,boolean watching) {
        public boolean mounted(){return round==1;}
    }
    public static boolean field(int a){return a==ENTER||a==WATCH;}
    public static boolean town(int id){return id>=0&&id<Realm.PLACES.length&&Realm.PLACES[id].town();}
    public static String roundName(int n){return TITLES[Math.max(0,Math.min(2,n))];}
    public static String band(int n){return BANDS[n&7];}
    public int host(){return site;}
    public int round(){return stage;}
    public int bet(){return stake;}
    public int championships(){return crowns;}
    public int lastHost(){return last;}
    public int wins(Campaign c,int id){
        if(!town(id))return 0;
        if(site==id&&start==first(c,id))return stage;
        return last==id&&when>=first(c,id)?won:0;
    }
    /** The eight colours are the draw, not soldiers taken from the garrison.
     * A nearby active lord may occupy the last place on the far side. */
    public int noble(Campaign c,int id){
        if(!town(id))return -1;
        var home=c.sites.get(id);
        int guest=-1;
        double best=4.5;
        for(var p:c.parties)if(p.kind==Dominion.NOBLE&&p.faction==home.faction&&p.count>0&&
                p.hero>=0&&p.hero<Dominion.LORDS.length&&p.camp<0&&p.inactiveUntil<=c.time&&!p.expedition&&
                !c.compact.absent(c,p.hero)){
            double gap=Math.hypot(p.x-home.x,p.y-home.y);
            if(gap<best){guest=p.hero;best=gap;}
        }
        return guest;
    }
    public int opponent(Campaign c,int id,int round){
        int draw=Terrain.hash(c.seed,id,first(c,id));
        return round==0?1:round==1?2+(draw&1):4+((draw>>1)&3);
    }
    public String rival(Campaign c,int id,int round){
        int hero=round==2?noble(c,id):-1;
        if(hero>=0)return Dominion.LORDS[hero];
        return band(opponent(c,id,round))+"（"+(round==0?"步兵":round==1?"骑手":"持盾卫士")+"）";
    }
    /** Day one starts at the nearest town to the initial village. */
    public int first(Campaign c,int id){
        if(!town(id))return -1;
        int age=Math.floorMod(c.day()-1-(id-1)*5,PERIOD);
        int since=c.day()-age;
        return age<DAYS&&since>0?since:since+PERIOD;
    }
    public int waitDays(Campaign c,int id){return !town(id)?-1:Math.max(0,first(c,id)-c.day());}
    public boolean open(Campaign c,int id){
        return town(id)&&first(c,id)<=c.day()&&c.domain.siege!=id&&c.domain.besieger(c,id)<0&&
                c.sites.get(id).faction>=0&&c.sites.get(id).faction<=Dominion.CROWN;
    }
    public String hint(Campaign c,int id){
        if(!town(id))return "";
        if(!open(c,id))return waitDays(c,id)>0?"大会第 "+first(c,id)+" 日开场":"大会暂停";
        return id==site?"已报名  "+roundName(stage):"大会第 "+(first(c,id)+DAYS-1)+" 日收场";
    }
    public int packet(Campaign c,int id){
        return !town(id)?-1:((first(c,id)*64+id)*4+(site==id?stage+1:0));
    }
    private boolean ongoing(Campaign c){
        return site>=0&&open(c,site)&&first(c,site)==start&&c.sites.get(site).faction==flag;
    }
    private void drop(){site=flag=-1;start=stage=stake=0;}
    public void day(Campaign c){
        if(site<0||ongoing(c))return;
        boolean canceled=c.day()<start+DAYS;
        int value=canceled?stake+(stage==0?FEE:0):0;
        c.gold+=value;
        int id=site;drop();
        c.note(c.sites.get(id).name+(canceled?"大会停办，退回 "+value+" 银":"大会闭幕，未到场判负"));
    }
    public String blocked(Campaign c,int action){
        if(ticket!=null)return "正在比赛";
        if(action==LEAVE)return site<0?"未报名":"";
        if(!town(c.here))return "抵达举办大会的城镇";
        if(!open(c,c.here))return hint(c,c.here);
        if(!Practice.allowed(c)||c.mission.active())return "先结束战事";
        if(c.naval.afloat()||c.career.attached>=0)return "上岸并离开随军";
        if(c.mission.convalescent(c))return "尚在养伤";
        int side=c.sites.get(c.here).faction;
        if(c.domain.hostile(c.career.realm,side))return "敌境不得入场";
        if(action==WATCH)return "";
        if(action==JOIN){
            if(site>=0)return "已有报名";
            if(used[c.here]==first(c,c.here))return "本届已参赛";
            if(c.renown<2&&c.victories==0&&c.career.rank==0)return "声望满 2 点、有胜仗或有军阶，满足其一可报名。";
            return c.gold<FEE?"报名还差 "+(FEE-c.gold)+" 银":"";
        }
        if(site!=c.here||!ongoing(c))return "尚未在此报名";
        if(action==ENTER)return "";
        if(action!=SMALL&&action!=LARGE)return "无此场次";
        if(stake>0)return "本轮已下注";
        return c.gold<wager(action)?"还差 "+(wager(action)-c.gold)+" 银":"";
    }
    public static int wager(int action){return action==SMALL?10:action==LARGE?30:0;}
    public boolean mayEnter(Campaign c,int action,int key){
        return field(action)&&key==packet(c,c.here)&&blocked(c,action).isEmpty();
    }
    public void command(Campaign c,int action,int key){
        if(field(action)||c.encounter>=0||c.mission.active()||c.domain.siege>=0)return;
        int id=action==LEAVE?site:c.here;
        if(id<0||key!=packet(c,id))return;
        String reason=blocked(c,action);
        if(!reason.isEmpty()){c.message=reason;return;}
        if(action==JOIN){
            site=id;start=first(c,site);flag=c.sites.get(id).faction;used[id]=start;
            stage=stake=0;c.gold-=FEE;c.note("已报名"+c.sites.get(id).name+"大会，交报名费 "+FEE+" 银");
        }else if(action==LEAVE){
            int forfeited=stake;
            drop();c.note("弃赛，报名费 "+FEE+" 银"+(forfeited>0?"和本轮押金 "+forfeited+" 银":"")+"不退");
        }else{
            stake=wager(action);c.gold-=stake;c.note("本轮押自己 "+stake+" 银，获胜可领回 "+(2*stake)+" 银");
        }
    }
    /** Called only after a real field was created. Charge and close the seat
     * before control passes to the fighter, not when the result is reported. */
    public Bout begin(Campaign c,int action,int key){
        if(!mayEnter(c,action,key))throw new IllegalStateException("Expired tournament entry");
        boolean watch=action==WATCH;
        int r=watch?c.day()-first(c,c.here):stage;
        ticket=new Bout(c.here,first(c,c.here),c.sites.get(c.here).faction,r,watch?0:stake,watch);
        if(!watch)drop();
        return ticket;
    }
    public boolean settle(Campaign c,Bout b,boolean victory,boolean withdrew,String winner){
        if(b==null||b!=ticket)return false;
        ticket=null;
        if(b.watching){
            c.message=withdrew?"已离开看台":"观赛  "+roundName(b.round)+"，"+winner;
            return true;
        }
        int pay=0;
        victory&=!withdrew&&c.here==b.host&&b.opening==first(c,b.host)&&open(c,b.host)&&
                c.sites.get(b.host).faction==b.side;
        String line=c.sites.get(b.host).name+"大会"+roundName(b.round)+"，";
        if(victory){
            pay=b.bet*2;
            if(b.round==2){
                pay+=PRIZE;c.renown+=FAME;crowns++;
                line+="夺冠，声望 +"+FAME+" 点";
            }else{
                site=b.host;start=b.opening;flag=b.side;stage=b.round+1;
                line+="胜出，晋级"+(stage==1?"四强":"决赛");
            }
        }else line+=withdrew?"退场判负":"落败";
        last=b.host;when=c.day();won=b.round+(victory?1:0);paid=pay;c.gold+=pay;
        c.note(line+(pay>0?"。本轮到账 "+pay+" 银"+(b.bet>0?"，含押金 "+b.bet+" 银":""):b.bet==0?"":"，损失本轮押金 "+b.bet+" 银"));
        return true;
    }
    public String result(Campaign c){
        return last<0?"":"第 "+when+" 日在"+c.sites.get(last).name+(won==3?"夺冠":"累计 "+won+" 胜")+"。该轮到账 "+paid+" 银";
    }
    public boolean valid(Campaign c){
        if(used==null||used.length!=Realm.PLACES.length||site< -1||stage<0||stage>2||
                stake!=0&&stake!=10&&stake!=30||when<0||when>c.day()||won<0||won>3||paid<0||paid>PRIZE+60||crowns<0)return false;
        for(int i=0;i<used.length;i++)if(used[i]!=0&&(!town(i)||used[i]<1||used[i]>c.day()||
                Math.floorMod(used[i]-1-(i-1)*5,PERIOD)!=0))return false;
        if(last< -1||last>=0&&(!town(last)||when<1)||last==-1&&(when!=0||paid!=0||won!=0))return false;
        return site<0?start==0&&stage==0&&flag==-1&&stake==0:town(site)&&start>=1&&start==used[site]&&
                start<=c.day()&&start+DAYS>c.day()&&flag>=0&&flag<=Dominion.CROWN;
    }
}
