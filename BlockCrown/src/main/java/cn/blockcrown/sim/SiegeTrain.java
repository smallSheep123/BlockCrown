package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.PER_HOUR;
import static cn.blockcrown.sim.Dominion.HOLDER;

/** Campaign logistics, separate from the temporary apparatus in the field.
 * Attacking stores belong to one camp. A local magazine stays at the fort
 * until the next assault, even if the player leaves to seek relief. */
public final class SiegeTrain {
    public static final int ENGINE=1, LADDERS=2, POTS=3, MAGAZINE=4, REPAIR=5;
    public static final int WALL_STONES=6,WALL_POTS=4,BASE_POTS=2;
    public static final int BALANCED=10, PUSH=11, WEST=12, EAST=13, HOLD=20, SORTIE=21;
    private static final String[] NAME={"","投石车","云梯","火罐","守城军械","修缮"};
    private static final int[] WOOD={0,10,5,2,FortSupply.WOOD,4}, IRON={0,3,1,1,FortSupply.METAL,1},
        SILVER={0,145,56,42,80,44}, HOURS={0,8,3,2,0,4};
    private int equipped,building,finish;
    // Older ledgers do not record the supplier. Keep their full inventory,
    // but do not retroactively credit the player's company for a delivery.
    private long stores,delivered;
    public FortSupply supply=new FortSupply();
    // Repairs are carried out by the town, not by the itinerant army.
    // Zero is a valid pre-v5 default for each of these fields.
    private int repairAt,repairDue,approach,sortieAt;

    public static String name(int kit){return NAME[kit];}
    public static int hours(int kit){return HOURS[kit];}
    public static int silver(int kit){return SILVER[kit];}
    public static String materials(int kit){return "原木 "+WOOD[kit]+"、铁锭 "+IRON[kit];}
    public static String effect(int kit){
        return switch(kit){
            case ENGINE->"石弹 5 枚，靠近可瞄准，离开交给炮手。自动攻城战力提高 16%";
            case LADDERS->"云梯 2 架，可登墙开闩。自动攻城战力提高 9%";
            case POTS->"火罐 4 只，蹲下瞄准投掷。自动攻城战力提高 5%";
            case REPAIR->"4 小时最多修复 25 点城防。围城时停工，失守取消";
            default->"增配投石车、石弹 "+WALL_STONES+" 枚和火罐 "+WALL_POTS+" 只。下次自动守城战力提高 15%";
        };
    }
    public int workSite(){return repairAt-1;}
    public int hoursToRepair(Campaign c){return Math.max(0,(repairDue-c.time+PER_HOUR-1)/PER_HOUR);}
    public int assaultPlan(){return BALANCED+approach;}
    public int defencePlan(int site){return site>=0&&sortieAt==site+1?SORTIE:HOLD;}
    public static String planName(int order){
        return switch(order){
            case PUSH->"护送撞车";case WEST->"西墙先登";case EAST->"东墙先登";
            case HOLD->"关门固守";case SORTIE->"开门出击";default->"正面强攻";
        };
    }
    public static String planDetail(int order){
        return switch(order){
            case PUSH->"四人护车，抵门后合力冲撞";
            case WEST,EAST->"亲率先登队在梯侧列阵，沿墙夺闩";
            case HOLD->"守军留在城门内，弓手登墙";
            case SORTIE->"在门楼绞盘按 R，放步兵出侧门截车";
            default->"正门列阵，两翼有梯时分兵试登";
        };
    }
    public int building(){return building;}
    public int left(Campaign c){return Math.max(0,(finish-c.time+PER_HOUR-1)/PER_HOUR);}
    public boolean has(int kit){return kit>=ENGINE&&kit<=POTS&&(equipped&1<<kit)!=0;}
    public boolean fortified(int site){return site>=0&&site<48&&(stores&1L<<site)!=0;}
    public double assault(){return 1+(has(ENGINE)?.16:0)+(has(LADDERS)?.09:0)+(has(POTS)?.05:0);}
    public double defence(int site){return fortified(site)?1.15:1;}
    boolean delivered(int site){return fortified(site)&&(delivered&1L<<site)!=0;}
    void stock(int site){stock(site,true);}
    void stock(int site,boolean byPlayer){
        if(site<0||site>=48||fortified(site))return;
        supply.close(site);stores|=1L<<site;
        if(byPlayer)delivered|=1L<<site;
    }
    public void spent(int site){
        if(site<0||site>=48)return;
        supply.clear(site);
        stores&=~(1L<<site);
        delivered&=~(1L<<site);
        if(sortieAt==site+1)sortieAt=0;
    }
    /** Paid work persists while travelling. A siege interrupts construction;
     * never transfer a paid commission to the besieger on capture. */
    void maintenance(Campaign c){
        if(sortieAt!=0&&(c.here!=sortieAt-1||!holdsWall(c)))sortieAt=0;
        if(repairAt==0)return;
        int site=repairAt-1;
        var s=c.sites.get(site);
        if(s.faction!=repairSide){
            repairAt=repairDue=repairSide=0;masonry=false;return;
        }
        if(c.time<repairDue||c.domain.besieger(c,site)>=0||c.domain.siege==site)return;
        repairAt=repairDue=repairSide=0;
        s.wall=Math.min(100,s.wall+(masonry?40:25));
        masonry=false;c.professions.made(c,REPAIR,site);
        c.note(s.name+"修缮完工，城防恢复至 "+s.wall+"%");
    }
    private int repairSide;
    private boolean masonry;
    public boolean holdsWall(Campaign c){
        return c.here>=0&&c.here<c.sites.size()&&c.sites.get(c.here).town&&
                c.sites.get(c.here).faction==c.compact.congress.blocs.fieldSide(c);
    }
    public boolean canSupply(Campaign c){
        if(c.here<0||c.here>=c.sites.size()||c.domain.underArms())return false;
        var local=c.sites.get(c.here);
        return local.town&&(local.lord==HOLDER||local.faction==c.career.realm||holdsWall(c))&&
                !c.compact.estates.neutral(c,c.here);
    }
    public String blocked(Campaign c,int kit,int pay){
        if(c.here<0||c.here>=c.sites.size()||!c.sites.get(c.here).town||
            pay<0||pay>1||c.encounter>=0||c.mission.active())return "须在城镇备械";
        if(kit>=BALANCED&&kit<=EAST||kit==HOLD||kit==SORTIE){
            if(pay!=0)return "布阵无须付银";
            if(kit>=HOLD){
                if(!canSupply(c)||!holdsWall(c))return "须在本国城镇备战";
            }else if(c.domain.siege!=c.here||!c.domain.canAttack(c,c.here))return "须先扎营";
            if(kit==PUSH&&c.domain.ram!=2)return "撞车尚未完工";
            if((kit==WEST||kit==EAST)&&!has(LADDERS))return "须先准备云梯";
            if(kit!=HOLD&&kit!=BALANCED&&c.troops[0]+c.troops[1]+c.troops[3]<2)return "至少需要两名近战部下";
            return "";
        }
        if(kit<ENGINE||kit>REPAIR)return "无此器械";
        if(kit==MAGAZINE||kit==REPAIR){
            if(!canSupply(c))return "须在本国城镇或封地备械";
            if(kit==MAGAZINE&&fortified(c.here))return "守具已齐";
            if(kit==REPAIR){
                if(repairAt!=0)return c.sites.get(repairAt-1).name+"正在修缮";
                if(c.sites.get(c.here).wall>=100)return "城防完好";
                if(c.domain.besieger(c,c.here)>=0)return "围城中无法修缮";
            }
        }else{
            if(c.domain.siege!=c.here||!c.domain.canAttack(c,c.here))return "先在敌城扎营";
            if(has(kit))return "已经备妥";
            if(building!=0||c.domain.ram==1)return "工匠正忙";
        }
        if(pay==0)return c.cargo[2]<WOOD[kit]||c.cargo[5]<IRON[kit]?"工料不足":"";
        return c.gold<c.professions.buildingCost(kit)?"银币不足":"";
    }
    /** The site is echoed so a late order cannot charge the next garrison. */
    void prepare(Campaign c,int kit,int request){
        if(request<0||request/2!=c.here)return;
        int pay=request%2;
        String lock=blocked(c,kit,pay);
        if(!lock.isEmpty()){c.message=lock;return;}
        if(kit>=BALANCED){
            if(kit>=HOLD)sortieAt=kit==SORTIE?c.here+1:0;
            else approach=kit-BALANCED;
            c.message=planName(kit)+"，"+planDetail(kit);
            return;
        }
        if(pay==0){c.cargo[2]-=WOOD[kit];c.cargo[5]-=IRON[kit];}
        else c.gold-=c.professions.buildingCost(kit);
        int hours=c.professions.hours(kit);
        if(kit==REPAIR){
            repairAt=c.here+1;repairSide=c.sites.get(c.here).faction;
            repairDue=c.time+hours*PER_HOUR;masonry=c.professions.repair()==40;
            c.note(c.sites.get(c.here).name+"已派工修缮，"+hours+" 小时后完工，可离城");
            return;
        }
        if(kit==MAGAZINE){
            stock(c.here);c.professions.made(c,MAGAZINE);
            c.note(c.sites.get(c.here).name+"守城军械已入库，下次交战使用");
            return;
        }
        building=kit;finish=c.time+hours*PER_HOUR;
        c.waitHours(hours,false);
        c.note(NAME[kit]+"开始赶制，"+hours+" 小时后备妥");
    }
    void tick(Campaign c){
        if(building==0||c.time<finish)return;
        equipped|=1<<building;
        c.professions.made(c,building);
        c.note(NAME[building]+"已备妥。"+effect(building));
        building=finish=0;
    }
    void abandon(){equipped=building=finish=approach=0;}
    public boolean valid(Campaign c){
        if(supply==null||!supply.valid(c)||(delivered&~stores)!=0)return false;
        if((equipped&~14)!=0||building<0||building>POTS||has(building)||(stores>>>48)!=0)return false;
        if(building==0?finish!=0:finish<=0||finish>c.time+HOURS[building]*PER_HOUR||c.domain.ram==1)return false;
        int site=c.domain.siege;
        if(approach<0||approach>EAST-BALANCED||assaultPlan()==PUSH&&c.domain.ram!=2||
            (assaultPlan()==WEST||assaultPlan()==EAST)&&!has(LADDERS))return false;
        if(sortieAt<0||sortieAt>c.sites.size()||sortieAt!=0&&!c.sites.get(sortieAt-1).town)return false;
        if(repairAt<0||repairAt>c.sites.size()||repairSide<0||repairSide>Dominion.CROWN)return false;
        if(masonry&&(repairAt==0||c.professions.repair()!=40))return false;
        if(repairAt==0?repairDue!=0||repairSide!=0:!c.sites.get(repairAt-1).town||
                repairDue<=0||repairDue>c.time+HOURS[REPAIR]*PER_HOUR)return false;
        if((building!=0||equipped!=0)&&(site<0||site>=c.sites.size()||!c.sites.get(site).town))return false;
        for(long m=stores;m!=0;m&=m-1){
            int i=Long.numberOfTrailingZeros(m);
            if(i>=c.sites.size()||!c.sites.get(i).town)return false;
        }
        return true;
    }
}
