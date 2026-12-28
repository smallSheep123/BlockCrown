package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.UNITS;

/** Ready troops are held on Campaign. The wounded retain their original arm and roster slot.
 * Contracts buy the right to issue upgraded kit to a division. The kit is returned to the
 * quartermaster on posting, so a player cannot duplicate equipment via garrison transfers.
 */
public final class Company {
    public static final String[] ISSUE={"铁帽棉甲","札甲剑盾","链衫强弓","板甲重骑"};
    public static final int[] COST={48,96,105,148}, TRAIN={4,9,10,16};
    public int[] wounded=new int[4];
    public int prisoners,contracts,issued,restored,ransomed,pardoned;
    public final Parole parole=new Parole();
    public static final int BULK=0,PATIENT=1,REDEEM=2,RELEASE=3,DOCTOR=9,RATE=12;
    // Carry a remainder plus whether the first full group of three has
    // already earned its reward. Both fields default to zero in older saves.
    private int releaseBand,wardRevision;

    public boolean owns(int arm){return arm>=0&&arm<4&&(contracts&(1<<arm))!=0;}
    public boolean uses(int arm){return owns(arm)&&(issued&(1<<arm))!=0;}
    public int injured(){return wounded[0]+wounded[1]+wounded[2]+wounded[3];}
    public int injured(Campaign c){return injured()+c.roll.cohort.injured();}
    public int occupied(Campaign c){return c.count()+injured()+c.roll.cohort.injured();}
    /** Pay continues for wounded comrades. Ordinary patients and the garrison are off this payroll. */
    public int paid(Campaign c,int role){
        if(role<0||role>=4)return 0;
        int n=c.troops[role];
        var cohort=c.roll.cohort;
        for(int i=0;i<cohort.status.length;i++)
            if(cohort.status[i]==Cohort.WOUNDED&&cohort.role[i]==role)n++;
        return n;
    }
    public int extra(Campaign c){
        int cost=0;
        for(int k=0;k<4;k++)cost+=equipped(c,k,c.troops[k]);
        return cost;
    }
    /** Small detachments use the first n actual seats of each arm. */
    public int equipped(Campaign c,int arm,int seats){
        if(arm<0||arm>=4||seats<=0)return 0;
        int n=Math.min(c.troops[arm],seats);
        return (uses(arm)?n:0)+c.roster.issueDelta(c,arm,n,false);
    }
    public int individual(Campaign c,int arm){return c.roster.individual(c,arm,false);}
    public int defaultPaid(Campaign c,int arm){
        return Math.max(0,paid(c,arm)-c.roster.individual(c,arm,true));
    }
    public int escort(Campaign c){return escortFor(c.count());}
    public int escortFor(int ready){return Math.min(16,2+ready/2);}
    public boolean friendly(Campaign c){
        return c.here>=0&&!c.domain.hostile(c.career.realm,c.sites.get(c.here).faction)
                &&c.domain.siege<0&&c.domain.besieger(c,c.here)<0;
    }
    public boolean town(Campaign c){return friendly(c)&&c.sites.get(c.here).town;}
    public int recovery(Campaign c){return (friendly(c)?c.sites.get(c.here).town?4:2:1)+(c.tales.with(0)?1:0)+c.stories.relief+(c.here<0&&c.household.travelling(2)?1:0)+c.professions.recovery();}
    int admit(int arm,int casualties,boolean win){
        int patients=win?(casualties+1)/2:casualties/3;
        wounded[arm]+=patients;
        return patients;
    }
    private int discharge(Campaign c,int total){
        int n=0;
        for(int k=3;k>=0&&total>0;k--){
            int healed=Math.min(wounded[k],total);
            c.roster.recover(c,k,healed);
            wounded[k]-=healed;c.troops[k]+=healed;
            total-=healed;n+=healed;
        }
        restored+=n;
        return n;
    }
    int capture(Campaign c,int enemy){return capture(c,enemy,null);}
    int capture(Campaign c,int enemy,Campaign.Party origin){
        return origin==null?capture(c,enemy,-1,-1,"战后收俘"):
            capture(c,enemy,origin.origin,origin.faction,origin.name);
    }
    int capture(Campaign c,int enemy,int site,int side,String source){
        parole.align(c);
        if(prisoners==0)releaseBand=0;
        int n=Math.min(Math.max(0,escort(c)-prisoners),Math.max(0,Math.min(5,enemy/4)));
        parole.append(c,n,site,side,source,false);
        prisoners+=n;return n;
    }
    void drop(Campaign c,int n){
        if(n<=0||n>prisoners)return;
        parole.align(c);parole.remove(n);prisoners-=n;
        if(prisoners==0)releaseBand=0;
    }
    void volunteered(){
        prisoners--;
        if(prisoners==0)releaseBand=0;
    }
    void day(Campaign c,boolean fed){
        if(fed&&injured()>0){
            int n=discharge(c,recovery(c));
            c.professions.healed(c,n,false);
            c.note("医帐有 "+n+" 人伤愈归队");
        }
        int escape=Math.max(0,prisoners-escort(c));
        if(!fed&&prisoners>0)escape=Math.max(escape,(prisoners+2)/3);
        if(escape>0){drop(c,escape);c.note("押队人手或口粮不足，"+escape+" 名俘虏逃走");}
        if(!fed)parole.hungry(c);
        if(prisoners==0)releaseBand=0;
    }
    public int exchangeNeed(Campaign c){
        int need=c.household.held>=0?3:0;
        for(int state:c.roll.cohort.status)if(state==Cohort.CAPTURED)need++;
        return need;
    }
    public int available(Campaign c,int kind){
        return switch(kind){
            case BULK,PATIENT->friendly(c)?Math.min(injured(),c.gold/c.professions.doctor()):0;
            case REDEEM->town(c)&&!c.war.burned(c,c.here)?Math.min(prisoners,c.sites.get(c.here).cash/RATE):0;
            case RELEASE->prisoners;
            default->0;
        };
    }
    public int releaseFame(Campaign c,int n){
        if(n<1||n>prisoners)return 0;
        int points=Math.max(n==prisoners?1:0,(releaseBand+n)/3)-releaseBand/3;
        return Math.min(points,Math.max(0,100-c.renown));
    }
    public int releaseMorale(Campaign c,int n){
        return n==prisoners&&n>0?Math.max(0,Math.min(2,100-c.morale)):0;
    }
    public int restoredPay(Campaign c,int kind,int value){
        if(kind==PATIENT){
            var m=c.roster.get(c,value);
            return m!=null&&m.member<0&&m.status==Roster.WOUNDED?TroopKit.pay(m.role,m.issued(c)):0;
        }
        int pay=0;
        if(kind==BULK)for(int k=3;k>=0&&value>0;k--){
            int n=Math.min(value,wounded[k]);
            pay+=n*TroopKit.pay(k,uses(k))+c.roster.issueDelta(c,k,n,true);value-=n;
        }
        return pay;
    }
    /** The amount is a stable man id for PATIENT and a head count otherwise.
     * Quotes expire when their relevant costs, recipients or consequences change. */
    public int wardTicket(Campaign c,int kind,int value){
        int h=java.util.Objects.hash(wardRevision,kind,value,c.here,c.gold,
            c.here<0?0:c.sites.get(c.here).cash,prisoners,exchangeNeed(c),releaseBand,
            c.renown,c.morale,c.wages(),issued,java.util.Arrays.hashCode(wounded),parole.stamp(),c.professions.doctor());
        return ((h&0x1fffffff)<<2)|(kind&3);
    }
    public String wardBlock(Campaign c,int kind,int value){
        if(c.naval.sailing())return "航行途中请先靠港";
        if(c.encounter>=0||c.mission.active())return "请先处理眼前的遭遇";
        if(kind==BULK||kind==PATIENT){
            if(injured()==0)return injured(c)>0?"重伤同袍须休养，军旅名册可查归队日":"暂无普通伤员";
            if(!friendly(c))return "需在未受围的友好聚落求医";
            if(kind==PATIENT){
                var m=c.roster.get(c,value);
                if(m==null||m.member>=0||m.status!=Roster.WOUNDED)return "该人不在普通伤员中";
            }else if(value<1||value>injured())return "请核对救治人数";
            return (kind==PATIENT?1:value)>c.gold/c.professions.doctor()?"银钱不足，每人需付 "+c.professions.doctor()+" 银":"";
        }
        if(kind!=REDEEM&&kind!=RELEASE)return "请重新选择处置方式";
        if(prisoners==0)return "目前没有俘虏";
        if(value<1||value>prisoners)return "请核对押队人数";
        if(kind==REDEEM){
            if(!town(c))return "前往未受围的友好城镇交给赎金经纪";
            if(c.war.burned(c,c.here))return TradeGuide.block(c,c.here);
            if(value>c.sites.get(c.here).cash/RATE)return "当地赎金不足";
        }
        return "";
    }
    private void settle(Campaign c,int kind,int value){
        String why=wardBlock(c,kind,value);
        if(!why.isEmpty()){c.message=why;return;}
        int n=kind==PATIENT?1:value;
        switch(kind){
            case BULK,PATIENT->{
                String whom=n+" 人";
                if(kind==PATIENT){
                    whom=c.roster.get(c,value).name;
                    if(!c.roster.recoverOne(c,value)){c.message="该人不在普通伤员中";return;}
                    restored++;
                }else discharge(c,n);
                int bill=n*c.professions.doctor();
                c.gold-=bill;c.sites.get(c.here).cash+=bill;
                c.professions.healed(c,n,true);
                c.note("医师救治 "+whom+" 花费 "+bill+" 银，归队后全队日饷 "+c.wages()+" 银");
            }
            case REDEEM->{
                c.sites.get(c.here).cash-=n*RATE;c.gold+=n*RATE;drop(c,n);ransomed+=n;
                if(prisoners==0)releaseBand=0;
                c.note("送还 "+n+" 名俘虏，收取赎金 "+(n*RATE)+" 银");
            }
            case RELEASE->{
                int bonus=releaseMorale(c,n),fame=c.gainRenown(releaseFame(c,n));
                int group=releaseBand+n;
                drop(c,n);pardoned+=n;c.morale+=bonus;
                // Splitting one release cannot multiply the minimum renown,
                // the morale award, or the interpreter's trust.
                releaseBand=prisoners==0?0:group<3?group:3+group%3;
                if(prisoners==0)c.stories.pardoned(c);
                c.note("释放 "+n+" 人，声望 +"+fame+"点，士气 +"+bonus+" "+SideWords.PLAINPOINT);
                if(prisoners==0||fame>0){c.career.promote(c);c.career.offer(c);}
            }
        }
        wardRevision++;
    }
    /** A workshop exchanges its own paid materials on a fresh contract.
     * It cannot bypass experience, or mint a rebate. */
    String issueBlock(Campaign c,int arm,int material){
        if(arm<0||arm>=4||material<0||material>COST[arm]/2)return "军械契约无效";
        if(owns(arm))return material>0?"已有此项契约":"";
        if(!friendly(c))return "需到未受围的友好聚落签下军械契约";
        if(c.war.burned(c,c.here))return TradeGuide.block(c,c.here);
        int price=COST[arm]-material;
        if(c.gold<price||c.xp<TRAIN[arm])return "契约需要 "+price+" 银、"+TRAIN[arm]+" 点经验";
        return "";
    }
    boolean issue(Campaign c,int arm,boolean equip,int material){
        String why=issueBlock(c,arm,material);
        if(!why.isEmpty()){c.message=why;return false;}
        if(uses(arm)==equip)return false;
        if(!owns(arm)){
            int price=COST[arm]-material;
            c.gold-=price;c.xp-=TRAIN[arm];c.sites.get(c.here).cash+=price;contracts|=1<<arm;
        }
        if(equip)issued|=1<<arm;else issued&=~(1<<arm);
        int except=individual(c,arm);
        c.note(UNITS[arm]+(equip?"换发"+ISSUE[arm]:"恢复常装")+
            (except==0?"":"，"+except+" 人保留个人军械")+"。全队日饷 "+c.wages()+" 银");
        return true;
    }
    public void command(Campaign c,String op,int a,int b){
        switch(op){
            case "parole" -> parole.command(c,a,b);
            case "issue" -> {
                if(a<0||a>=4||(b!=0&&b!=1)||uses(a)==(b==1))return;
                issue(c,a,b==1,0);
            }
            case "ward" -> {
                int kind=b&3;
                if(b<0||b!=wardTicket(c,kind,a)){c.message="医帐或押队情况已变，请重新核对";return;}
                settle(c,kind,a);
            }
            // Older clients always sent 0,0 for the entire affordable batch.
            case "treat" -> settle(c,BULK,Math.max(1,available(c,BULK)));
            case "ransom" -> settle(c,REDEEM,Math.max(1,available(c,REDEEM)));
            case "pardon" -> settle(c,RELEASE,prisoners);
        }
    }
}
