package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static java.lang.Math.*;

/**
 * The server's short-range sailing model. Coordinates are metres (blocks)
 * relative to the actual encounter square. Angles run clockwise from north.
 * No level, campaign clock or saved RNG is held by this combat controller.
 */
public final class NavalDuel {
    public static final int OWN=0, RAIDER=1, MERCHANT=2, CUTTER=3, SHIPS=CUTTER+NavalFleet.LIMIT, FREIGHT=68;
    public static final int GRAPPLING=54, LIMIT=20*300;
    public static final double BEAM=6.2, HALF_LENGTH=7.05, BERTH=7.7, RANGE=63, REACH=23.5;
    private static final double BOUND=52;
    public static final int ARC=64,RAKE=8;
    static final int HEAVY_RELOAD=94;
    private static final int RUSH=485;
    private static final int CLEAR_FOR=14,GRACE=70;
    private final boolean convoy;
    private Volley crossing,sightLine;
    private int lineAt=-1,obstruction=-1;
    private int crossed,off,grace;
    private boolean leaving;
    public enum Phase { SAIL, HAUL, BOARD, WON, LOST }
    public enum Event { LOOSE, HIT, MISS, HOOK, LOCK, WRECK, PATCH, DEFLECT, INTERPOSE }
    /** Bolts lead the observed course once, at launch. They never follow a
     * target that turns, and a vessel passing through the aim point takes the hit. */
    public record Volley(int source,int target,double x,double z,double aimX,double aimZ,int flight,int launched,int harm,
                         int aim,double height) {
        public Volley(int source,int target,double x,double z,double aimX,double aimZ,int flight,int launched,int harm){
            this(source,target,x,z,aimX,aimZ,flight,launched,harm,NavalWatch.AUTO,.17);
        }
        public double x(double t){return x+(aimX-x)*t;}
        public double z(double t){return z+(aimZ-z)*t;}
        public double height(double t){return 1.42+t*(height-1.42)+min(7,flight*.18)*4*t*(1-t);}
    }
    public record Signal(Event kind,int ship,Volley shot,double fraction){
        public Signal(Event kind,int ship,Volley shot){this(kind,ship,shot,0);}
        public boolean rigging(){
            return kind==Event.HIT&&shot!=null&&ship!=shot.target()&&shot.height(fraction)>NavalScreen.rail(ship);
        }
    }
    public static final class Hull {
        public final int id,max;
        private double x,z,angle,trim,speed,rudder,yawRate,drift;
        private int hp,reload;
        private Hull(int id,int hp,int max,double x,double z,double heading,double trim){
            this.id=id;this.hp=hp;this.max=max;this.x=x;this.z=z;this.angle=heading;this.trim=trim;
        }
        public double x(){return x;}
        public double z(){return z;}
        public double heading(){return angle;}
        public float yaw(){return (float)(toDegrees(angle)+180);}
        public double speed(){return speed;}
        public double trim(){return trim;}
        public double rudder(){return rudder;}
        public double yawRate(){return yawRate;}
        public double leeway(){return drift;}
        public double vx(){return dx()*speed-dz()*drift;}
        public double vz(){return dz()*speed+dx()*drift;}
        private void secure(){speed=drift=rudder=yawRate=0;}
        public int hp(){return hp;}
        public int reload(){return reload;}
        public double dx(){return sin(angle);}
        public double dz(){return -cos(angle);}
        public double cross(double tx,double tz){return (tx-x)*cos(angle)+(tz-z)*sin(angle);}
        public double along(double tx,double tz){return (tx-x)*dx()+(tz-z)*dz();}
        public double distance(Hull other){return hypot(x-other.x,z-other.z);}
        public double bearing(Hull other){return wrap(atan2(other.x-x,z-other.z)-angle);}
        public boolean contains(double px,double pz,double clearance){
            return abs(cross(px,pz))<=BEAM/2+clearance&&abs(along(px,pz))<=HALF_LENGTH+clearance;
        }
    }
    public final Hull own,foe,merchant;
    public final NavalWatch watch;
    public final NavalFire fire;
    public final NavalGuard guard=new NavalGuard();
    public final NavalHooks hooks=new NavalHooks();
    private final Hull[] fleet;
    private final int[] crews=new int[NavalFleet.LIMIT],orders=new int[NavalFleet.LIMIT],yards={-1,-1};
    private final int escorts;
    private final boolean reinforced,winch;
    private Hull chase,sight;
    private int acquired;
    private double observedX,observedZ,observedVX,observedVZ;
    private final long seed;
    private final int ticket;
    private final boolean heavy,raiderHeavy;
    private final int tack;
    private final int breeze,strength;
    private final List<Signal> events=new ArrayList<>(5);
    private final List<Volley> air=new ArrayList<>(2);
    private Phase phase=Phase.SAIL;
    private int tick,grapple,enemyShots;
    private boolean targetedFlagship,hitFlagship;
    boolean targetedFlagship(){return targetedFlagship;}
    boolean hitFlagship(){return hitFlagship;}
    // Point of distress from the living swimmers at the start of this step.
    private int rescueBoat=-1,heads;
    private int saved;
    private boolean linesCast;
    private static final double LINE_REACH=16;
    private double lineX,lineZ;
    private boolean covered,alongX;
    private double sx,sz,ax,az,bx,bz,initialA,initialB,endA,endB;
    private int tug;
    public NavalDuel(Campaign c){
        this(c.naval.battleSeed(c),c.naval.boat()==2,c.naval.hp(),c.naval.protecting(),c.naval.wind(c),c.naval.strength(c),c);
    }
    public NavalDuel(long seed,boolean heavy,int hp,boolean convoy,int wind,int force){
        this(seed,heavy,hp,convoy,wind,force,null);
    }
    private NavalDuel(long seed,boolean heavy,int hp,boolean convoy,int wind,int force,Campaign c){
        ticket=c==null?-1:c.mission.serial;this.convoy=convoy;
        this.seed=seed;this.heavy=heavy;breeze=wind;strength=force;
        escorts=c==null?0:c.naval.fleet.manned(c);
        reinforced=c!=null&&c.naval.fleet.belt();
        winch=c!=null&&c.naval.fleet.bow();
        double angle=toRadians(73);
        own=new Hull(OWN,hp,heavy?132:96,-23,7,angle,.38);
        watch=new NavalWatch(hp);fire=new NavalFire(c);
        // A tracked ship keeps her rig when the captain changes equipment.
        // Uncharted approaches derive it from the voyage, never the player.
        raiderHeavy=c!=null?c.naval.heavyRaider(c):(seed&2L)!=0;
        int armour=enemyMax(raiderHeavy);
        // A convoy is visible from farther off. A patrol has already
        // sighted its quarry, so only a strong crosswind gives the raider
        // room to beat across its bow. Stay inside the opening bolt arc.
        double cross=sin(wind()-angle),threshold=convoy?.30:.55;
        double draw=clip((abs(cross)-threshold)*1.25/(1-threshold),0,1);
        double width=(1+strength)*(raiderHeavy?9:heavy?9.5:8.5)+2*escorts;
        double offset=min(36,draw*width)*(cross<0?1:-1);
        // The first armed cutter deploys to starboard. With that side
        // occupied, trade some of the wind advantage for a clearer lane.
        if(escorts==1&&offset>0)offset*=-.90;
        tack=abs(offset)>(raiderHeavy?16:18)?(int)signum(offset):0;
        int remaining=c!=null&&c.naval.contact()>=NavalTraffic.TRADERS?c.naval.traffic.hull(c.naval.contact()):armour;
        foe=new Hull(RAIDER,remaining,armour,23+cos(angle)*offset,-7+sin(angle)*offset,
            angle-PI-tack*(raiderHeavy?.44:.66),.79);
        // A distress caller is already between the ships and turning back
        // for cover. A hired merchant still begins under the stern guard.
        merchant=c!=null&&c.naval.responding()?new Hull(MERCHANT,FREIGHT,FREIGHT,-2,-14,angle-PI,.63):
            new Hull(MERCHANT,convoy?FREIGHT:0,FREIGHT,-39,24,angle,.63);
        fleet=new Hull[SHIPS];
        fleet[OWN]=own;fleet[RAIDER]=foe;fleet[MERCHANT]=merchant;
        for(int i=0;i<escorts;i++){
            int slot=yards[i]=c.naval.fleet.slot(c,i);
            var e=fleet[CUTTER+i]=new Hull(CUTTER+i,c.naval.fleet.hull(slot),NavalFleet.FRAME,
                i==0?-12:-31,i==0?30:-17,angle,.72);
            e.reload=46+i*23;crews[i]=2;
        }
        chase=own;
        foe.reload=88;
    }
    public boolean raiderHeavy(){return raiderHeavy;}
    public static int enemyMax(boolean heavy){return heavy?105:84;}
    public static int enemyMax(boolean heavy,int escorts){return enemyMax(heavy);}
    public int escorts(){return escorts;}
    /** Active ranks are compact. A damaged first boat still owns its berth
     * back in harbour even when the second is the only one at sea. */
    public int cutterNumber(int rank){return rank<0||rank>=escorts?0:yards[rank]+1;}
    public static final int FOLLOW=1, SCREEN=2, ATTACK=3, RESCUE=4;
    public int pennant(int rank){
        if(rank<0||rank>=escorts||crews[rank]==0)return 0;
        Hull h=fleet[CUTTER+rank];
        if(h.hp<=0)return 0;
        if(takingLines(h.id))return RESCUE;
        if(phase!=Phase.SAIL)return SCREEN;
        int command=orders[rank];
        if(command==1)return FOLLOW;
        return command==2||command==3||h.hp<24?SCREEN:ATTACK;
    }
    public int size(){return CUTTER+escorts;}
    public void order(int wing,int men,int order){
        if(wing<0||wing>=escorts)return;
        crews[wing]=max(0,min(men,2));orders[wing]=order;
    }
    public void clearLines(){rescueBoat=-1;heads=0;}
    /** An unmanned hull or a wing under a different order cannot take a line.
     * The crew first has to row back and lose speed; a passing ship at speed
     * cannot pick anyone up. Only the other cutter can have survivors. */
    public void distress(double x,double z){
        if(phase!=Phase.SAIL||escorts<2||!Double.isFinite(x)||!Double.isFinite(z))return;
        for(int i=0;i<escorts;i++){
            Hull h=fleet[CUTTER+i];
            if(h.hp<=0||orders[i]!=2||crews[i]==0||fleet[CUTTER+1-i].hp>0)continue;
            // Approach between the two crewmen rather than stopping
            // six blocks short of the first and stranding the second.
            rescueBoat=h.id;
            if(heads++==0){lineX=x;lineZ=z;}
            else{lineX+=(x-lineX)/heads;lineZ+=(z-lineZ)/heads;}
        }
    }
    public boolean takingLines(int id){
        return phase==Phase.SAIL&&rescueBoat==id&&id>=CUTTER&&id<size()&&fleet[id].hp>0&&
            crews[id-CUTTER]>0&&orders[id-CUTTER]==2;
    }
    public boolean alongside(int id,double x,double z){
        return takingLines(id)&&NavalWatch.recoverable(fleet[id],x,z);
    }
    /** At the terminal hit, following or guarding cutters may throw two lines
     * apiece. Test the actual swimmer against the nearest rail, not against
     * the centre of the flagship. A full, abandoned or fast-moving boat is
     * unable to reach back. Numbers are positions in this one field only. */
    public int[] lifelines(double[] x,double[] z,int[] berths){
        if(x.length!=z.length||x.length>14||berths.length!=escorts)
            throw new IllegalArgumentException("Invalid wreck stations");
        int[] ship=new int[x.length];
        java.util.Arrays.fill(ship,-1);
        if(own.hp>0||phase!=Phase.LOST||linesCast)return ship;
        linesCast=true;
        if(escorts==0||x.length==0)return ship;
        int[] left=new int[escorts];
        double[][] reach=new double[escorts][x.length];
        for(int i=0;i<escorts;i++){
            Hull h=fleet[CUTTER+i];
            if(h.hp<=0||crews[i]<=0||h.speed>.089||orders[i]!=1&&orders[i]!=2)continue;
            left[i]=min(2,berths[i]);
            for(int p=0;p<x.length;p++)reach[i][p]=NavalWatch.reach(h,x[p],z[p]);
        }
        // With at most two boats, handle the swimmers who can reach only
        // one of them first. Use the shortest line to break equal choices.
        while(true){
            int seat=-1,wing=-1,fewest=3;
            double nearest=Double.POSITIVE_INFINITY;
            for(int p=0;p<x.length;p++)if(ship[p]<0){
                int options=0,best=-1;
                double range=Double.POSITIVE_INFINITY;
                for(int i=0;i<escorts;i++)if(left[i]>0&&reach[i][p]<=LINE_REACH){
                    options++;
                    if(reach[i][p]<range){range=reach[i][p];best=i;}
                }
                if(best<0||options>fewest||options==fewest&&range>=nearest)continue;
                seat=p;wing=best;fewest=options;nearest=range;
            }
            if(wing<0)break;
            left[wing]--;ship[seat]=CUTTER+wing;saved++;
        }
        return ship;
    }
    int saved(){return saved;}
    /** A settlement can only decrease the condition of the hulls that fought. */
    public void account(Campaign c,int serial){
        if(!c.naval.engaged(c)||c.mission.serial!=serial||c.naval.battleSeed(c)!=seed)return;
        for(int i=0;i<escorts;i++)c.naval.fleet.damage(yards[i],fleet[CUTTER+i].hp);
        if(ticket==serial)c.naval.witness(c,this,serial);
    }
    public Phase phase(){return phase;}
    public int now(){return tick;}
    public int grapple(){return grapple;}
    public boolean boarded(){return covered;}
    public boolean ended(){return phase==Phase.WON||phase==Phase.LOST;}
    public int left(){return max(0,(LIMIT-tick+19)/20);}
    public double wind(){
        double shift=sin(tick*.007+((seed>>>8)&15))*.21+sin(tick*.017)*.055;
        return breeze*PI/4+shift;
    }
    public int force(){return strength;}
    public double tailwind(){return cos(own.heading()-wind());}
    public double distance(){return own.distance(foe);}
    public boolean close(){return phase==Phase.SAIL&&distance()<=REACH;}
    public boolean inArc(){return phase==Phase.SAIL&&distance()<=RANGE&&abs(own.bearing(foe))<=toRadians(ARC);}
    /** Real angle off the raider's bow. Turning the camera, drifting in
     * irons or shooting its sails cannot improve the underwater hit. */
    public boolean crossing(){
        return phase==Phase.SAIL&&!fire.armed()&&own.speed>=.08&&watch.aim()!=NavalWatch.CANVAS&&
            abs(foe.bearing(own))>=toRadians(75);
    }
    public boolean crossed(){return crossed>0;}
    public boolean leaving(){return phase==Phase.SAIL&&leaving;}
    public boolean clear(){return phase==Phase.SAIL&&grace>0;}
    public int toCentre(){
        return (int)round(toDegrees(wrap(atan2(-own.x,own.z)-own.angle)));
    }
    private void separation(){
        // A controlled retreat requires making way with the enemy abaft
        // the beam. The escort must stay with a live merchant. Running
        // behind an incoming bolt can never make its damage disappear.
        double range=distance();
        leaving=phase==Phase.SAIL&&own.hp>0&&foe.hp>0&&abs(bearing())>=110&&own.speed>=.075;
        if(phase!=Phase.SAIL||range<40||sight!=null||
            convoy&&(merchant.hp<=0||merchant.distance(foe)<32||merchant.distance(own)>42)){
            off=grace=0;return;
        }
        for(int i=0;i<air.size();i++)if(air.get(i).source<=RAIDER){off=grace=0;return;}
        // A clean crossing holds for long enough to confirm with the map
        // key. Re-engaging, coming under fire or closing cancels it.
        if(grace>0)grace--;
        if(leaving&&range>=45){
            if(++off>=CLEAR_FOR)grace=GRACE;
        }else off=0;
    }
    private boolean trained(){
        return phase==Phase.SAIL&&!close()&&own.reload==0&&distance()<=RANGE&&
            (!fire.armed()||fire.supplied()&&watch.aimed())&&
            (watch.aim()==NavalWatch.AUTO?inArc():watch.aimed());
    }
    public int screen(){
        if(!trained()||merchant.hp<=0&&escorts==0)return -1;
        if(lineAt!=tick){
            sightLine=solution(own,foe);
            lineAt=tick;
            obstruction=NavalScreen.blocking(this,sightLine);
        }
        return obstruction;
    }
    public boolean canFire(){return trained()&&screen()<0;}
    public int windPoint(){return floorMod((int)round(wind()/(PI/4)),8);}
    public int bearing(){return (int)round(toDegrees(own.bearing(foe)));}
    /** The actual target can be the merchant even when the escort is closer. */
    public int raiderBearing(){return (int)round(toDegrees(foe.bearing(chase)));}
    /** Warn only while the bow gun is actually trained on a live hull. The
     * warning can cease if the target turns out of the firing lane. */
    public int sighted(){
        return phase==Phase.SAIL&&sight!=null&&sight.hp>0?sight.id:-1;
    }
    public List<Signal> events(){return events;}
    public List<Volley> bolts(){return air;}
    public Hull hull(int role){return fleet[role];}
    /** Bowmen can see past a spar, but not through it. These are the
     * same posts used for deck gun collision, including moving cutters.
     * Inputs are relative to the encounter origin in the horizontal plane. */
    public boolean mastBetween(double x,double z,double tx,double tz){
        double dx=tx-x,dz=tz-z,len=dx*dx+dz*dz;
        for(int i=0;i<size();i++){
            Hull h=fleet[i];
            if(h.hp<=0||h.x<min(x,tx)-1.2||h.x>max(x,tx)+1.2||h.z<min(z,tz)-1.2||h.z>max(z,tz)+1.2)continue;
            double scale=NavalScreen.length(i);
            double px=h.x+.72*scale*h.dx()-x,pz=h.z+.72*scale*h.dz()-z;
            double along=px*dx+pz*dz;
            if(along<=0||along>=len)continue;
            double across=px*dz-pz*dx,radius=.26*scale+.06;
            if(across*across<=len*radius*radius)return true;
        }
        return false;
    }
    public static double wrap(double angle){return atan2(sin(angle),cos(angle));}
    private static double clip(double x,double low,double high){return max(low,min(high,x));}
    private static double eased(double f){return f*f*(3-2*f);}
    /** Port/starboard pressure moves the tiller, then the hull follows it.
     * Releasing the key recentres the blade while yaw dies away. Rowers can
     * pivot in irons. Only a drawing sail displaces the vessel sideways. */
    private void move(Hull ship,double rudder,double power){
        rudder=Double.isFinite(rudder)?clip(rudder,-1,1):0;
        power=Double.isFinite(power)?clip(power,-1,1):0;
        boolean broad=ship==own?heavy:ship==foe?raiderHeavy:ship==merchant;
        double limit=rudder==0?(broad?.19:.30):(broad?.145:.235);
        ship.rudder+=clip(rudder-ship.rudder,-limit,limit);
        ship.trim=clip(ship.trim+power*(broad?.021:.026),0,1);
        double max=ship==own?(heavy?.19:.222)*(reinforced?.92:1):ship==foe?(broad?.188:.215):ship==merchant?.176:.235;
        double steering=broad?.034:.042;
        if(ship==foe&&watch.torn()>0){max*=.52;steering*=.72;}
        double pivot=broad?.34:.49;
        double turn=ship.rudder*steering*(pivot+(1-pivot)*min(1,ship.speed/max));
        ship.yawRate+=(turn-ship.yawRate)*(broad?.31:.49);
        if(abs(ship.yawRate)<1.e-6)ship.yawRate=0;
        ship.angle=wrap(ship.angle+ship.yawRate);
        double relative=wind()-ship.angle,tail=cos(relative),cross=sin(relative);
        // A beam reach draws more strongly than a close-hauled sail. At
        // the eye of the wind the smaller boat still makes way on her oars.
        double drive=.71+tail*(.135+strength*.055)+.09*cross*cross;
        double head=max(0,(-tail-.58)/.42);
        drive-=head*head*(broad?.19:.085);
        double target=max*ship.trim*drive*(.78+.22*ship.hp/ship.max)*(1-.27*abs(ship.rudder));
        ship.speed+=clip(target-ship.speed,broad?-.0044:-.006,broad?.00275:.0037);
        double leeway=ship.trim*cross*strength*(broad?.00135:.0018);
        ship.drift+=.16*(leeway-ship.drift);
        if(abs(ship.drift)<1.e-6)ship.drift=0;
        ship.x+=ship.vx();ship.z+=ship.vz();
        trimBounds(ship);
    }
    private static void trimBounds(Hull h){
        double r=hypot(h.x,h.z);
        if(r<=BOUND)return;
        h.x*=BOUND/r;h.z*=BOUND/r;
        h.speed*=.94;
    }
    private void steer(Hull h,double x,double z,double setting){
        double change=wrap(atan2(x-h.x,h.z-z)-h.angle);
        move(h,change*2.7,(setting-h.trim)*12);
    }
    private void separate(Hull a,Hull b){
        if(a.hp<=0||b.hp<=0)return;
        double d=a.distance(b),dx=b.x-a.x,dz=b.z-a.z;
        if(d>21.3)return;
        if(d<1e-6){dx=1;dz=0;d=1;}
        // The grapple needs room to turn in. The tender is smaller and has
        // no outside oars, so it can pass a little closer to either hull.
        double gap=(a.id>=CUTTER||b.id>=CUTTER?18.6:a==merchant||b==merchant?19.5:21.3)-d;
        if(gap<=0)return;
        double f=.5*gap/d;
        a.x-=dx*f;a.z-=dz*f;b.x+=dx*f;b.z+=dz*f;
        trimBounds(a);trimBounds(b);
    }
    private void merchant(){
        if(merchant.hp==0)return;
        double tx=own.x-own.dx()*20+own.dz()*12,tz=own.z-own.dz()*20-own.dx()*12;
        double range=merchant.distance(foe);
        if(range<31){
            tx+=(merchant.x-foe.x)*(31-range)*.13;
            tz+=(merchant.z-foe.z)*(31-range)*.13;
        }
        steer(merchant,tx,tz,clip(hypot(tx-merchant.x,tz-merchant.z)/18,0,1));
    }
    private static void clearHull(Hull wing,Hull vessel){
        if(wing.hp<=0||vessel.hp<=0)return;
        double room=wing.id==MERCHANT?19.5:18.6;
        double d=wing.distance(vessel);
        if(d>=room)return;
        double dx=d<.001?-vessel.dz():(wing.x-vessel.x)/d;
        double dz=d<.001?vessel.dx():(wing.z-vessel.z)/d;
        wing.x=vessel.x+dx*room;wing.z=vessel.z+dz*room;
        trimBounds(wing);
    }
    private void wing(int i){
        Hull h=fleet[CUTTER+i];
        if(h.hp==0)return;
        if(crews[i]==0){move(h,0,-1);return;}
        if(takingLines(h.id)){
            // Hauling a sailor occupies the winch crew as well as the
            // helmsman. The bolt is not serviced until the station is clear.
            double speed=clip((NavalWatch.reach(h,lineX,lineZ)-3.4)/4,0,1);
            steer(h,lineX,lineZ,speed);
            return;
        }
        int command=orders[i];
        int side=i==0?1:-1;
        boolean closeGuard=pennant(i)!=ATTACK;
        Hull protect=command==2&&merchant.hp>0?merchant:own;
        double angle=atan2(foe.x-protect.x,protect.z-foe.z);
        double off=side*(closeGuard?15:23);
        double ahead=closeGuard?(command==1?-12:13):min(32,protect.distance(foe)-17);
        double u=protect.x+sin(angle)*ahead+cos(angle)*off;
        double v=protect.z-cos(angle)*ahead+sin(angle)*off;
        double toPost=hypot(u-h.x,v-h.z);
        double d=h.distance(foe);
        if(h.reload>0)h.reload--;
        if((toPost<4.2||h.reload<22&&d<50)&&d>19)
            steer(h,foe.x,foe.z,d>35?.49:.09);
        else steer(h,u,v,clip(toPost/13,.12,1));
        if(h.reload==0&&d>=18&&d<=51&&abs(h.bearing(foe))<1.04)fire(h,foe);
    }
    private boolean screened(Hull wing,Hull friend){
        double x=foe.x-wing.x,z=foe.z-wing.z;
        double t=((friend.x-wing.x)*x+(friend.z-wing.z)*z)/max(1,x*x+z*z);
        return t>0&&t<1&&hypot(wing.x+t*x-friend.x,wing.z+t*z-friend.z)<5.6;
    }
    /** A crew that has abandoned a sinking wing cannot cover the trader.
     * A surviving escort in the firing line can still draw fire at range. */
    private Hull coveringShip(){
        if(screened(merchant,own))return own;
        for(int i=0;i<escorts;i++){
            Hull wing=fleet[CUTTER+i];
            if(wing.hp<=0||crews[i]==0)continue;
            if(screened(merchant,wing))return wing;
            // Under the guard order a cutter close to the tender can
            // threaten the raider with a broadside of its own. The raider
            // only turns on a guard that is ahead and within a bowshot.
            if(orders[i]==2&&!takingLines(wing.id)&&wing.distance(merchant)<28&&wing.distance(foe)<min(55,merchant.distance(foe)))return wing;
        }
        return null;
    }
    private void raider(){
        if(fire.fighting()){
            // Turn into the breeze and strike the sail. No fresh target
            // lock while the bow crew is helping the bucket line.
            sight=null;
            steer(foe,foe.x-18*sin(wind()),foe.z+18*cos(wind()),0);
            return;
        }
        boolean seize=tick>=RUSH||own.hp<32;
        // Alternate between closing on the lighter merchant and forcing the
        // escort to turn. A covering ship can intercept a shot meant for it.
        boolean sweep=!seize&&tack!=0&&watch.torn()==0&&foe.hp*3>=foe.max;
        chase=own;
        if(merchant.hp>0&&!seize){
            double range=foe.distance(merchant);
            boolean exposed=own.distance(merchant)>27&&range<distance()+18;
            Hull screen=sweep?coveringShip():null;
            if(exposed||enemyShots%3==1||range<distance()-7||
                sweep&&!raiderHeavy&&range<54&&own.distance(merchant)>18)chase=screen==null?merchant:screen;
        }
        if(!seize&&escorts>0){
            for(int i=0;i<escorts;i++){
                Hull flank=fleet[CUTTER+i];
                if(flank.hp>0&&crews[i]>0&&(flank.distance(foe)+8<foe.distance(chase)||
                    flank.hp<24&&flank.distance(foe)<53||
                    enemyShots%3==2&&flank.distance(foe)<36&&flank.hp<=38))chase=flank;
            }
        }
        if(sight!=null&&sight.hp>0&&(!seize||sight==own))chase=sight;
        double d=foe.distance(chase),lead=min(24,d*.6);
        double tx=chase.x+chase.vx()*lead,tz=chase.z+chase.vz()*lead;
        int flank=sweep?tack:(seed&1)==1?1:-1;
        // A heavy bow needs a longer reach to reload. Light raiders cut
        // outside a slow flagship, then close on a tender left exposed.
        // A torn sail breaks that run while the player can still grapple.
        double keep=sweep?(raiderHeavy?57:heavy?58:54):raiderHeavy?43:36;
        boolean across=!seize&&foe.reload>26&&d<keep;
        if(across){
            double retreat=(keep-d)/max(d,1);
            tx=foe.x+(foe.x-chase.x)*retreat-(foe.z-chase.z)*flank;
            tz=foe.z+(foe.z-chase.z)*retreat+(foe.x-chase.x)*flank;
        }
        guard.observe(this,tick>=RUSH);
        int side=guard.outflank(this,chase);
        if(hooks.left()>0){
            steer(foe,own.x,own.z,.08);
        }else if(side!=0){
            // The nearer quarter on the original gun line. A moving bow
            // or a torn sail breaks the run; no teleport or speed bonus.
            steer(foe,own.x-own.dx()*19-own.dz()*side*25,
                own.z-own.dz()*19+own.dx()*side*25,1);
        }else if(guard.facing()&&!seize){
            steer(foe,own.x,own.z,clip((distance()-28)/15,.06,1));
        }else steer(foe,tx,tz,seize||across&&sweep?1:clip((d-(raiderHeavy?31:24))/14,.19,1));
        // The raiders commit to the course they observed while spanning the
        // bow. The captain can turn when warned, or interpose for the tender.
        if(hooks.left()>0||tick>=RUSH&&hooks.canPrepare(this)){sight=null;return;}
        if(foe.reload>24||foe.distance(chase)>=(raiderHeavy?68:60)||abs(foe.bearing(chase))>=1.3){sight=null;return;}
        if(sight!=chase){
            sight=chase;acquired=tick;
            observedX=chase.x;observedZ=chase.z;
            observedVX=chase.vx();observedVZ=chase.vz();
        }
        if(foe.reload==0&&tick-acquired>=(raiderHeavy?22:16)){
            fire(foe,chase);enemyShots++;sight=null;
        }
    }
    private int enemyHarm(Hull target){return (target==merchant?19:16)+(raiderHeavy?5:0);}
    private Volley solution(Hull from,Hull to){
        double range=from.distance(to);
        int travel=(int)clip(round((range-5.8)*.59),8,38);
        double sx=from.x+from.dx()*5.8,sz=from.z+from.dz()*5.8;
        double shift=(Terrain.mix(seed+tick*103L+from.id*43L)>>>11)*0x1.0p-53-.5;
        double error=(from==own?1.55:from==foe?4.65+range*.035+strength*.35:6.6)*shift;
        double drift=strength*travel*.008;
        double lead=(tick-acquired+travel)*.92;
        double x=from!=foe?to.x+to.vx()*travel*.93:observedX+observedVX*lead;
        double z=from!=foe?to.z+to.vz()*travel*.93:observedZ+observedVZ*lead;
        x+=from.dz()*error+drift*sin(wind());
        z+=-from.dx()*error-drift*cos(wind());
        int aim=from==own?watch.aim():NavalWatch.AUTO;
        if(aim!=NavalWatch.AUTO){
            // The cursor fixes the bearing once. Only wind drift remains.
            // Travel is measured from the bow, not the helm at the stern.
            travel=(int)clip(round(hypot(watch.x()-sx,watch.z()-sz)*.59),8,38);
            x=watch.x()+strength*travel*.008*sin(wind());
            z=watch.z()-strength*travel*.008*cos(wind());
        }
        boolean light=from.id>=CUTTER;
        int hands=light?crews[from.id-CUTTER]:0;
        int damage=light?4+hands*3:from==own?(heavy?30:23)+(winch?6:0):enemyHarm(to);
        if(aim==NavalWatch.HULL)damage+=6;
        if(aim==NavalWatch.CANVAS)damage=8;
        if(from==own&&crossing())damage+=RAKE;
        if(from==own&&fire.armed())damage=4;
        return new Volley(from.id,to.id,sx,sz,x,z,travel,tick,damage,aim,
            aim==NavalWatch.AUTO?.17:watch.height());
    }
    private void fire(Hull from,Hull to){
        Volley shot=from==own&&lineAt==tick?sightLine:solution(from,to);
        if(from.id>=CUTTER&&NavalScreen.blocking(this,shot)>=0)return;
        if(from==own&&!fire.loose(shot))return;
        if(from==foe&&to==own)targetedFlagship=true;
        from.reload=from.id>=CUTTER?(crews[from.id-CUTTER]==2?94:132):
            from==own?(heavy?68:55)-(winch?7:0):raiderHeavy?HEAVY_RELOAD:78;
        if(from==own){watch.fired();guard.fired(own,tick);crossing=crossing()?shot:null;}
        air.add(shot);events.add(new Signal(Event.LOOSE,from.id,shot));
    }
    private void resolve(){
        for(int i=air.size()-1;i>=0;i--){
            Volley v=air.get(i);
            int age=tick-v.launched;
            double t=min(1d,age/(double)v.flight);
            Hull target=fleet[v.target];
            double first=Double.POSITIVE_INFINITY;
            if(age>0&&(merchant.hp>0||escorts>0||v.target==MERCHANT)){
                for(int j=0;j<size();j++){
                    double hit=NavalScreen.contact(v,fleet[j],age);
                    if(hit<first){first=hit;target=fleet[j];}
                }
                if(target.id!=v.target&&v.source!=RAIDER){
                    air.remove(i);
                    if(v==crossing)crossing=null;
                    events.add(new Signal(Event.INTERPOSE,target.id,v,first));
                    continue;
                }
            }
            double intercepted=guard.contact(v,foe,t);
            if(intercepted>=0){
                air.remove(i);
                if(v==crossing)crossing=null;
                if(v.source==OWN)guard.report(true);
                events.add(new Signal(Event.DEFLECT,RAIDER,v,intercepted));
                continue;
            }
            boolean sail=v.aim==NavalWatch.CANVAS;
            boolean cut=sail&&t>.60&&NavalWatch.sail(target,v.x(t),v.z(t),v.height(t));
            if(age<v.flight&&target.id==v.target&&!cut)continue;
            air.remove(i);
            boolean raked=v==crossing;
            if(raked)crossing=null;
            boolean blocked=target.id!=v.target;
            if(target.hp==0||!blocked&&!(sail?cut:target.contains(v.x(t),v.z(t),.45))){
                events.add(new Signal(Event.MISS,target.id,v));continue;
            }
            int harm=blocked?enemyHarm(target):v.harm;
            int damage=target==own&&reinforced?(3*harm+2)/4:harm;
            target.hp=max(0,target.hp-damage);
            if(v.source==RAIDER&&target==own)hitFlagship=true;
            if(raked)crossed=22;
            if(v.source==OWN)guard.report(false);
            if(fire.lit(v))fire.strike(target,v,t,cut);
            else watch.struck(target.id,cut,v.source==OWN);
            events.add(new Signal(Event.HIT,target.id,v,blocked?first:t));
            if(target.hp==0)events.add(new Signal(Event.WRECK,target.id,v));
        }
    }
    private void burn(Hull ship){
        if(!fire.burning(ship.id))return;
        int loss=fire.loss(this,ship);
        if(loss<=0)return;
        ship.hp-=loss;
        if(ship.hp==0)events.add(new Signal(Event.WRECK,ship.id,null));
    }
    private void hook(int by){
        hooks.clear();phase=Phase.HAUL;grapple=0;events.add(new Signal(Event.HOOK,by,null));
        ax=own.x;az=own.z;bx=foe.x;bz=foe.z;
        alongX=abs(ax-bx)>=abs(az-bz);
        tug=(alongX?bx>ax:bz>az)?1:-1;
        sx=(ax+bx)*.5;sz=(az+bz)*.5;
        initialA=own.angle;initialB=foe.angle;
        double axis=alongX?0:PI/2;
        endA=axis+(cos(initialA-axis)<0?PI:0);
        endB=axis+(cos(initialB-axis)<0?PI:0);
        for(int i=0;i<size();i++)fleet[i].secure();
    }
    /** Align while the lines are slack, then haul both beams together.
     * The locked orientation is exactly cardinal, so vanilla swept collision
     * can carry real walking, jumping and melee without placing a single block. */
    private void haul(){
        grapple++;
        double turn=eased(min(1,grapple/31d)),pull=eased(max(0,(grapple-31)/23d));
        double half=(max(11,hypot(bx-ax,bz-az)/2)*(1-pull)+BERTH*.5*pull)*tug;
        double x=alongX?half:0,z=alongX?0:half;
        double da=(ax-bx)*.5*(1-turn)-x*turn,db=(az-bz)*.5*(1-turn)-z*turn;
        double radius=hypot(da,db),grow=radius<abs(half)?abs(half)/max(.001,radius):1;
        own.x=sx+da*grow;own.z=sz+db*grow;foe.x=sx-da*grow;foe.z=sz-db*grow;
        own.angle=initialA+wrap(endA-initialA)*turn;
        foe.angle=initialB+wrap(endB-initialB)*turn;
        own.trim=max(0,own.trim-.035);foe.trim=max(0,foe.trim-.035);
        if(merchant.hp>0){
            double x0=merchant.x-sx,z0=merchant.z-sz,r=hypot(x0,z0);
            if(r<30&&r>0){merchant.x+=x0/r*.19;merchant.z+=z0/r*.19;}
        }
        for(int i=CUTTER;i<size();i++)fleet[i].trim=max(.08,fleet[i].trim-.022);
        // Only the two vessels on the grapples are locked to the axis.
        // The tender and both cutters keep room for their oars as the
        // formation swivels. Never shove a wreck or the walking deck.
        for(int pass=0;pass<4;pass++)for(int i=MERCHANT;i<size();i++){
            var wing=fleet[i];
            if(wing.hp<=0)continue;
            clearHull(wing,own);clearHull(wing,foe);
            for(int j=MERCHANT;j<i;j++)separate(wing,fleet[j]);
        }
        if(grapple>=GRAPPLING){
            covered=true;phase=Phase.BOARD;
            events.add(new Signal(Event.LOCK,0,null));
        }
    }
    /** One server tick. The helm supplies signed steering, signed sail change,
     * and a single press of the context action. The AI sees no future inputs. */
    public void step(double steer,double sail,boolean press,int enemies){
        events.clear();
        if(ended())return;
        tick++;
        if(crossed>0)crossed--;
        if(enemies<=0){phase=Phase.WON;hooks.clear();return;}
        guard.before(foe);
        if(phase==Phase.SAIL){
            if(own.reload>0)own.reload--;
            if(foe.reload>0)foe.reload--;
            move(own,steer,sail);
            merchant();for(int i=0;i<escorts;i++)wing(i);raider();
            separate(own,merchant);separate(foe,merchant);separate(own,foe);
            for(int n=0;n<2&&escorts>0;n++){
                for(int i=CUTTER;i<size();i++)for(int j=0;j<i;j++)separate(fleet[i],fleet[j]);
                separate(own,merchant);separate(foe,merchant);separate(own,foe);
            }
            watch.train(this);
            boolean hand=close()&&press;
            if(hand||tick>=RUSH&&hooks.haul(this))hook(hand?OWN:RAIDER);
            else if(press&&canFire())fire(own,foe);
        }else if(phase==Phase.HAUL)haul();
        guard.windlass(this);
        resolve();
        if(fire.spent()){
            fire.wind(this);
            burn(own);burn(foe);
        }
        int repair=watch.service(this,steer,sail,press);
        if(repair>0){
            own.hp+=repair;
            events.add(new Signal(Event.PATCH,OWN,null));
        }
        // A bolt due on the last playable tick and an existing fire
        // still resolve. Neither side receives a free extra tick.
        if(own.hp<=0)phase=Phase.LOST;
        else if(foe.hp<=0)phase=Phase.WON;
        else if(tick>=LIMIT)phase=Phase.LOST;
        if(ended())hooks.clear();
        separation();
    }
}
