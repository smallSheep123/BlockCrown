package cn.blockcrown.sim;

/** A lance needs a continuous approach in a narrow cone. Work in the ground
 * plane, even when the horse climbs a stair, and ignore isolated packet gaps. */
public final class LanceRun {
    public static final int RECOVERY=30;
    public static final int WINDOW=16;
    private static final double RUN=5, MIN_STEP=.13;
    private int horse,quiet,reload,window;
    private boolean riding;
    private double x,z,dirX,dirZ,distance,speed;
    private double releaseX,releaseZ;
    private int commitment,stalled;

    private void breakLine(){
        distance=speed=dirX=dirZ=0;quiet=window=0;
    }
    /** Forget the run immediately on an order. Only a server tick can
     * reduce the rest interval, even if several commands arrive together. */
    public void halt(){riding=false;commitment=0;breakLine();}
    public void dismount(){
        halt();
        if(reload>0)reload--;
    }
    /** Mounted soldiers follow a block path. Their AI look yaw can oscillate
     * independently of travel. Keep the same speed, distance, charge cone
     * and recovery limits as the player, using measured ground displacement. */
    public void follow(int id,double nextX,double nextZ,RidingLine.Approach path){
        if(reload>0)reload--;
        double dx=nextX-x,dz=nextZ-z,step=Math.sqrt(dx*dx+dz*dz);
        // The horse can take two short steps (.119, .065) at a ledge
        // between ordinary .39 and .22 strides. Bridge only a run already
        // earned at full speed, never a stop, a sidestep or the initial five
        // metres. Both the shaft reach and advance after wind-up are checked
        // independently at impact. Manual player movement stays per tick.
        boolean moving=step>=MIN_STEP||distance>=RUN-1e-7&&quiet==0&&step>=MIN_STEP*.4&&
                dx*dirX+dz*dirZ>=.83*step&&path.sustained(nextX,nextZ,dirX,dirZ,MIN_STEP);
        advance(id,step,moving);
        x=nextX;z=nextZ;
        if(!riding||horse!=id||reload>0||!Double.isFinite(step)||step>1.65){
            riding=true;horse=id;path.reset(x,z);breakLine();return;
        }
        if(!moving){
            if(++quiet>=2){path.reset(x,z);breakLine();}
            return;
        }
        quiet=0;
        double current=path.step(x,z,RUN);
        if(distance>=RUN-1e-7&&dirX*path.dx()+dirZ*path.dz()<.83){
            path.reset(x,z);breakLine();return;
        }
        if(distance<RUN-1e-7){dirX=path.dx();dirZ=path.dz();}
        distance=current;
        speed=speed==0?step:.55*speed+.45*step;
    }
    /** Called once per server tick. Heading is the mount's facing, in MC degrees. */
    public void sample(int id,double nextX,double nextZ,float yaw){
        if(reload>0)reload--;
        if(!riding||horse!=id){
            commitment=0;riding=true;horse=id;x=nextX;z=nextZ;breakLine();return;
        }
        double dx=nextX-x,dz=nextZ-z;
        x=nextX;z=nextZ;
        // A missed pass costs the run. Even an isolated packet gap uses a tick.
        if(window>0&&--window==0){breakLine();return;}
        double step=Math.sqrt(dx*dx+dz*dz);
        advance(id,step,step>=MIN_STEP);
        if(reload>0||!Double.isFinite(step)||step>1.65||!Float.isFinite(yaw)){commitment=0;breakLine();return;}
        double radians=Math.toRadians(yaw),lookX=-Math.sin(radians),lookZ=Math.cos(radians);
        if(braced()&&lookX*dirX+lookZ*dirZ<.7){breakLine();return;}
        if(step<MIN_STEP){
            if(++quiet>=2)breakLine();
            return;
        }
        double fx=dx/step,fz=dz/step;
        if(lookX*fx+lookZ*fz<.7){breakLine();return;}
        // Compare to the original line, not the previous step. A tight circle
        // cannot slowly turn its accumulated distance into a straight charge.
        if(distance==0||dirX*fx+dirZ*fz<.83){
            if(braced()){breakLine();return;}
            breakLine();dirX=fx;dirZ=fz;
        }
        quiet=0;
        distance=Math.min(RUN,distance+Math.min(.82,step)*(dirX*fx+dirZ*fz));
        speed=speed==0?step:.55*speed+.45*step;
    }
    public int gauge(){
        return distance>=RUN-1e-7?100:(int)(distance*100/RUN);
    }
    public boolean onHorse(int id){return riding&&horse==id;}
    public boolean recovering(){return reload>0;}
    public boolean brace(){
        if(gauge()!=100||braced())return false;
        window=WINDOW;
        return true;
    }
    public boolean braced(){return window>0;}
    /** Project onto the original run so the caller can pick the nearest frontal
     * contact before consuming the charge. A stationary sample cannot hit. */
    public double contact(double tx,double tz){
        if(!braced()||quiet!=0||!aimed(tx,tz))return -1;
        double dx=tx-x,dz=tz-z;
        double forward=dirX*dx+dirZ*dz,side=dirX*dz-dirZ*dx;
        // Rotation and subtraction at distant map coordinates can round either edge.
        double eps=1e-10;
        return forward>=.65-eps&&forward<=3.5+eps&&Math.abs(side)<=.80+eps?forward:-1;
    }
    /** A mounted soldier must have built up the full five metres before
     * lowering the point. The latest command authorises contact separately. A shield
     * wall still gets a normal short thrust. Player attacks use aimed() or
     * contact() and never depend on the troop order. */
    public boolean couch(int order,double tx,double tz){
        return (order==Lineup.CHARGE||order==Lineup.WHEEL)&&quiet==0&&aimed(tx,tz);
    }
    /** The launch already earned the run. While the point is down, test
     * the actual advance along its committed line. The last five metres of
     * a path can change shape at the lip of a stair even as the horse
     * crosses it at full speed. A single short sample is fine, stopping,
     * changing horses or moving at right angles is not. NPCs only. */
    public void commit(){
        commitment=riding&&quiet==0&&gauge()==100?1:0;
        releaseX=x;releaseZ=z;stalled=0;
    }
    private void advance(int id,double step,boolean moving){
        if(commitment==0)return;
        stalled=moving?0:stalled+1;
        if(!riding||horse!=id||!Double.isFinite(step)||step>1.65||stalled>=2||
            commitment>Motion.delay(Motion.COUCH))commitment=0;
        else commitment++;
    }
    public boolean impact(int order,double aimX,double aimZ){
        int delay=Motion.delay(Motion.COUCH);
        if(commitment!=delay+1||order!=Lineup.CHARGE&&order!=Lineup.WHEEL)return false;
        double dx=x-releaseX,dz=z-releaseZ,ahead=dx*aimX+dz*aimZ;
        return ahead>=MIN_STEP*delay&&ahead>=.72*Math.sqrt(dx*dx+dz*dz);
    }
    /** A glancing miss is not a hit. It can carry the rider to an
     * ordinary turn only while still moving towards the original
     * target. Never apply this to an interrupted or recalled pass. */
    public boolean crossing(int order,double aimX,double aimZ){
        return commitment==Motion.delay(Motion.COUCH)+1&&stalled==0&&
                (order==Lineup.CHARGE||order==Lineup.WHEEL)&&
                (x-releaseX)*aimX+(z-releaseZ)*aimZ>=MIN_STEP*Motion.delay(Motion.COUCH);
    }
    /** Horizontal target must be ahead of both the point and the horse. */
    public boolean aimed(double tx,double tz){
        double dx=tx-x,dz=tz-z,d2=dx*dx+dz*dz;
        return gauge()==100&&d2>.02&&d2<=36&&dirX*dx+dirZ*dz>=.72*Math.sqrt(d2);
    }
    /** Animation wind-up only. An approaching rider has to show the point
     * before it reaches a real target. Never extends the contact window. */
    public boolean lowering(double tx,double tz){
        if(quiet!=0||gauge()<75)return false;
        double dx=tx-x,dz=tz-z,d2=dx*dx+dz*dz;
        return d2>.02&&d2<=121&&dirX*dx+dirZ*dz>=.78*Math.sqrt(d2);
    }
    public void spend(int ticks){commitment=0;breakLine();reload=Math.max(0,ticks);}
    /** The first frontal contact spends the whole run, including sweep attacks. */
    public float consume(double tx,double tz){
        if(quiet!=0||!aimed(tx,tz))return 0;
        float bonus=(float)Math.min(11,speed*26);
        spend(RECOVERY);
        return bonus;
    }
}
