package cn.blockcrown.client;

import cn.blockcrown.sim.NavalGuard;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalGangway;
import java.util.ArrayList;
import java.util.List;
import static java.lang.Math.*;

/**
 * Small seagoing cogs, built plank by plank. Local axes are starboard, up,
 * aft. Deck level is zero. The chart of materials is the project's own
 * drapery sheet. Meshes are baked once rather than rebuilt on every frame.
 */
final class NavalRig {
    static final int IRON=1, STEEL=2, TAR=3, BRASS=4, HIDE=5, OAK=6, LINEN=7,
        RED=8, INDIGO=9, FIR=15, PITCH=16, COPPER=18, IVORY=19, BOARD_ACCENT=25, BOARD=26,
        BLACK=28, WHITE=29,
        DYE=-1;
    static final double MAST=-.72;
    record P(double x,double y,double z){
        P plus(P p){return new P(x+p.x,y+p.y,z+p.z);}
        P minus(P p){return new P(x-p.x,y-p.y,z-p.z);}
        P times(double f){return new P(x*f,y*f,z*f);}
        P cross(P p){return new P(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        double length(){return sqrt(x*x+y*y+z*z);}
        P unit(){return times(1/max(.000001,length()));}
    }
    record Facet(P a,P b,P c,P d,P normal,int paint,int light,float u,float v,float du,float dv){}
    private static P p(double x,double y,double z){return new P(x,y,z);}
    private static final P UP=p(0,1,0), EAST=p(1,0,0);
    static final class Mesh {
        final List<Facet> faces=new ArrayList<>();
        void face(int mat,int tint,P a,P b,P c,P d){
            P u=b.minus(a),v=d.minus(a);
            P norm=u.cross(v).unit();
            int id=mat<0?WHITE:mat;
            // A layer may be 256x512 or 512x1024. These normalized UVs retain
            // margins around the swatches under both resource configurations.
            double sx=min(59,max(2,u.length()*15)),sy=min(28,max(2,v.length()*14));
            double offset=(faces.size()*13%31)/31.;
            float x=(float)((id%4*64+2+(59-sx)*offset)/256.);
            float y=(float)((id/4*32+1.5+(28-sy)*(1-offset))/512.);
            faces.add(new Facet(a,b,c,d,norm,mat,tint,x,y,(float)(sx/256.),(float)(sy/512.)));
        }
        void quad(int mat,P a,P b,P c,P d){face(mat,255,a,b,c,d);}
        void box(int mat,double x,double y,double z,double w,double h,double l){
            solid(mat,p(x+w*.5,y+h*.5,z+l*.5),p(w*.5,0,0),p(0,h*.5,0),p(0,0,l*.5));
        }
        void upright(int mat,double x,double y,double z,double size,double rise){
            box(mat,x-size*.5,y,z-size*.5,size,rise,size);
        }
        void beam(int mat,P a,P b,double size){beam(mat,a,b,size,size);}
        void beam(int mat,P a,P b,double w,double h){
            P axis=b.minus(a).times(.5);
            P side=(abs(axis.unit().y)>.97?EAST:UP).cross(axis).unit().times(.5*w);
            P top=axis.cross(side).unit().times(.5*h);
            solid(mat,a.plus(axis),side,top,axis);
        }
        private void solid(int mat,P at,P x,P y,P z){
            P a=at.minus(x).minus(y).minus(z),b=at.plus(x).minus(y).minus(z),
                c=at.plus(x).plus(y).minus(z),d=at.minus(x).plus(y).minus(z);
            P step=z.times(2);
            P e=a.plus(step),f=b.plus(step),g=c.plus(step),h=d.plus(step);
            quad(mat,a,d,c,b);quad(mat,e,f,g,h);
            quad(mat,d,h,g,c);face(mat,182,a,b,f,e);
            face(mat,232,a,e,h,d);face(mat,235,b,c,g,f);
        }
    }
    final Mesh planks=new Mesh(),fixed=new Mesh(),heavy=new Mesh(),tender=new Mesh(),rudder=new Mesh(),tiller=new Mesh();
    final Mesh[] rail={new Mesh(),new Mesh()},gang={new Mesh(),new Mesh()},oars={new Mesh(),new Mesh()};
    final Mesh yard=new Mesh(),bolt=new Mesh(),arbalest=new Mesh(),spear=new Mesh(),flags=new Mesh();
    final Mesh linen=new Mesh(),corsair=new Mesh(),torn=new Mesh(),canvas=new Mesh(),lateen=new Mesh();
    final Mesh leaks=new Mesh(),gouges=new Mesh(),hook=new Mesh(),grapnel=new Mesh(),ladders=new Mesh();
    final Mesh flame=new Mesh(),helm=new Mesh();
    final Mesh bowIron=new Mesh(),cutter=new Mesh();
    final Mesh[] livery={new Mesh(),new Mesh()},bands={new Mesh(),new Mesh()},streamer={new Mesh(),new Mesh()};
    final Mesh[] orders={new Mesh(),new Mesh(),new Mesh(),new Mesh(),new Mesh()};
    static final double STAFF_X=-1.78,STAFF_Z=8.58,STAFF_Y=3.38;
    final Mesh winch=new Mesh(),belt=new Mesh(),foam=new Mesh(),wash=new Mesh();
    final Mesh lamps=new Mesh(),glass=new Mesh(),windlass=new Mesh();
    final Mesh[] mantlet=new Mesh[NavalGuard.ROWS];
    private static final double[] Z={-10.32,-9.42,-8.35,-7.0,-4.25,-1.0,2.4,5.0,7.0,8.5,9.1};
    private static final double[] B={.11,1.42,2.49,3.08,3.15,3.18,3.17,3.13,3.08,2.72,2.29};
    private static final double[] R={1.14,.59,.19,0,0,0,0,0,0,.34,.51};
    private static final double[] Y={-2.38,-2.04,-1.71,-1.37,-1.03,-.71,-.41,-.16,.00};
    private static final double[] W={.25,.55,.79,.88,.93,.964,.985,1,1};
    NavalRig(){
        skin();deck();equipment();rig();instruments();sails();details();shipyard();mantlet();silhouettes();
    }
    /** A corded screen drops from a timber roller just ahead of the
     * gun. Slat edges use the very same deck coordinates as bolt tests. */
    private void mantlet(){
        double half=NavalGuard.HALF,z=-NavalGuard.FORE,high=NavalGuard.HIGH;
        windlass.beam(OAK,p(-half-.22,high+.15,z),p(half+.22,high+.15,z),.34,.31);
        windlass.beam(PITCH,p(-half-.2,high+.33,z),p(half+.2,high+.33,z),.37,.099);
        for(int s:new int[]{-1,1}){
            double x=half*s;
            windlass.upright(PITCH,x,.10,z,.22,high+.15);
            windlass.beam(FIR,p(x,.1,z),p(s*2.54,.03,z+.94),.21);
            windlass.beam(OAK,p(x,high*.78,z+.08),p(s*3,.71,z+2.14),.13);
            windlass.beam(LINEN,p(x,high+.18,z),p(s*2.8,1.02,z+3.1),.065);
            for(double y:new double[]{.32,NavalGuard.LOW,high+.02})
                windlass.upright(BRASS,x,y,z,.29,.18);
            windlass.beam(COPPER,p(x-s*.37,high+.13,z),p(x-s*.24,high+.13,z),.38,.38);
        }
        for(int row=0;row<mantlet.length;row++){
            Mesh slat=mantlet[row]=new Mesh();
            double low=NavalGuard.bottom(row+1),h=NavalGuard.SLAT;
            slat.box(row%3==1?FIR:OAK,-half,low+.009,z-.089,half*2,h-.018,.178);
            // Heraldic chevrons distinguish it from a gap in the sails.
            for(int s:new int[]{-1,1}){
                double x=1.39*s;
                slat.box(RED,x-.88,low+.01,z-.102,1.76,h-.02,.019);
                double edge=.33+.105*abs(row-4.5);
                slat.box(IVORY,x-edge,low+.01,z-.118,.16,h-.02,.019);
                slat.box(IVORY,x+edge-.16,low+.01,z-.118,.16,h-.02,.019);
                slat.box(IRON,s*2.35-.06,low,z-.135,.12,h,.052);
            }
            if(row==0||row==mantlet.length-1)
                slat.box(COPPER,-half,low+.03,z-.15,2*half,h-.06,.065);
        }
    }
    /** The mirrored foam ribbons face the sky on both sides. */
    private static void sheet(Mesh m,int side,P a,P b,P c,P d){
        if(side>0)m.quad(DYE,d,c,b,a);else m.quad(DYE,a,b,c,d);
    }
    private void shipyard(){
        for(int side:new int[]{-1,1}){
            // Reinforcing strakes bend around both shoulders of the bow.
            for(int i=1;i<Z.length-1;i++){
                P a=ring(i,4,side,.11),b=ring(i+1,4,side,.11);
                belt.beam(IRON,a,b,.21,.26);
                belt.upright(COPPER,a.x,a.y-.17,a.z,.23,.34);
            }
            winch.beam(IRON,p(.08*side,.48,-.57),p(1.45*side,.36,-.39),.108);
            winch.beam(LINEN,p(.05*side,.44,.51),p(1.45*side,.36,-.39),.042);
            winch.upright(BRASS,1.45*side,.24,-.39,.177,.20);
            winch.beam(OAK,p(.51*side,.16,.64),p(.51*side,.58,.64),.107);
            // Mirror the bow froth and taper a continuous trace astern,
            // leaving only a few broken crests. Length follows actual speed.
            for(int i=0;i<9;i++){
                double f=i/9.,z=-9.9+f*7,x=side*(.38+f*3.46),w=side*(.075+.15*sin(f*PI));
                double next=x+side*(.31+.09*sin(i*4.1)),end=z+.71;
                sheet(foam,side,p(x,-.064,z),p(x+w,-.065,z),p(next+w,-.05,end),p(next,-.047,end));
            }
            for(int i=0;i<16;i++){
                double z=3.54+i*.84,end=z+(i==4||i==11?.46:.92);
                double x=side*(3.01+i*.14+.07*cos(2.29*i)),next=side*(3.01+(i+1)*.14+.07*cos(2.29*(i+1)));
                double w=side*(.34+.10*sin(i*3.9))*(1-i/20.),q=side*(.34+.10*sin((i+1)*3.9))*(1-(i+1)/20.);
                sheet(wash,side,p(x,-.069,z),p(x+w,-.069,z),p(next+q,-.066,end),p(next,-.066,end));
            }
        }
        winch.beam(COPPER,p(-.6,.18,.64),p(.6,.18,.64),.19);
        winch.beam(HIDE,p(-.33,.18,.64),p(.33,.18,.64),.26);
    }
    private static P ring(int i,int j,int sign,double lift){
        return p(sign*(max(.09,B[i]*W[j])+lift),Y[j]+R[i]*(.55+.45*j/8.),Z[i]);
    }
    private void skin(){
        for(int i=0;i<Z.length-1;i++){
            double z0=Z[i],z1=Z[i+1];
            for(int side:new int[]{-1,1}){
                for(int j=0;j<Y.length-1;j++){
                    P a=ring(i,j,side,.034),b=ring(i+1,j,side,.034),c=ring(i+1,j+1,side,0),d=ring(i,j+1,side,0);
                    int mat=switch(j){case 0,1->PITCH;case 2->HIDE;case 5->DYE;case 7->OAK;default->FIR;};
                    int tint=219+floorMod(i*17+j*19,37);
                    if(side<0)planks.face(mat,tint,a,b,c,d);else planks.face(mat,tint,b,a,d,c);
                }
                for(int row:new int[]{3,6,8})
                    planks.beam(row==6?COPPER:PITCH,ring(i,row,side,.04),ring(i+1,row,side,.04),
                        row==6?.072:.123,row==6?.075:.116);
                P fasten=ring(i,6,side,.09);
                planks.upright(BRASS,fasten.x,fasten.y-.058,fasten.z,.10,.11);
            }
            if(i<3||i>=8)
                planks.quad(BOARD,p(-B[i],R[i],z0),p(-B[i+1],R[i+1],z1),p(B[i+1],R[i+1],z1),p(B[i],R[i],z0));
        }
        for(int i:new int[]{0,Z.length-1})for(int j=0;j<Y.length-1;j++){
            planks.quad(j==5?DYE:j<2?PITCH:FIR,ring(i,j,-1,0),ring(i,j,1,0),ring(i,j+1,1,0),ring(i,j+1,-1,0));
        }
        planks.box(PITCH,-.27,-2.53,-10.16,.54,.46,19.4);
        // The stem rises in three scarf joints, with a bronze shoe.
        planks.beam(PITCH,p(0,-2.1,-9.79),p(0,.79,-10.53),.51,.52);
        planks.beam(FIR,p(0,.67,-10.52),p(0,1.88,-10.16),.47,.44);
        planks.beam(BRASS,p(0,1.71,-10.2),p(0,2.14,-9.51),.40,.35);
        planks.beam(COPPER,p(0,-1.55,-10.12),p(0,.78,-10.77),.28,.13);
        for(int side:new int[]{-1,1}){
            planks.beam(BRASS,p(side*.13,.12,-10.47),p(side*1.65,.42,-9.28),.10);
            planks.upright(PITCH,side*1.78,.35,8.58,.25,.94);
            planks.upright(BRASS,side*1.78,1.23,8.58,.32,.11);
        }
        planks.beam(FIR,p(-2.16,.88,8.72),p(2.16,.88,8.72),.19);
        planks.box(HIDE,-2.18,.46,8.62,4.36,.36,.16);
        rudder.box(FIR,-.1,-2.30,.04,.20,2.45,.98);
        rudder.box(TAR,-.14,-2.02,.00,.28,.16,1.10);
        rudder.box(TAR,-.14,-1.02,.00,.28,.16,1.10);
        rudder.upright(PITCH,0,-2.34,0,.30,3.54);
        rudder.beam(FIR,p(0,1.16,0),p(0,.88,-2.42),.17);
        rudder.upright(BRASS,0,1.21,0,.33,.12);
    }
    private void deck(){
        planks.box(PITCH,-3.08,-.18,-7,6.16,.153,14);
        for(int j=0;j<16;j++){
            double x=-3.08+j*.385,start=-7;
            for(int section=0;start<6.999;section++){
                double end=min(7,start+(section==0?2.0+(j*13%8)*.36:4.72));
                int tone=207+floorMod(j*47+section*11,49);
                double a=x+.006,b=x+.379,u=start+.012,v=end-.011;
                planks.face(j%5==4?BOARD_ACCENT:BOARD,tone,p(a,0,u),p(a,0,v),p(b,0,v),p(b,0,u));
                if(end<6.98&&section%2==0)
                    planks.quad(TAR,p(a+.078,.004,v-.108),p(a+.078,.004,v-.046),p(a+.139,.004,v-.046),p(a+.139,.004,v-.108));
                start=end;
            }
        }
        // Flush grating in the boards, rope lashings and quarterdeck.
        for(int z:new int[]{-1,1})planks.box(PITCH,-.86,.008,2.34+z*.92,1.72,.046,.095);
        for(int x:new int[]{-1,1})planks.box(PITCH,x*.81-.045,.008,1.45,.09,.046,1.88);
        planks.box(HIDE,-.76,.005,1.53,1.52,.021,1.67);
        for(int j=0;j<8;j++)planks.box(FIR,-.71+.19*j,.027,1.54,.093,.028,1.65);
        for(int j=0;j<6;j++)planks.box(COPPER,-.76,.057,1.59+.309*j,1.52,.016,.047);
        for(int sign:new int[]{-1,1}){
            int n=sign<0?0:1;
            Mesh outer=rail[n],link=gang[n],sweep=oars[n];
            for(int k=-3;k<=3;k++){
                double z=k*2.08;
                outer.upright(HIDE,sign*3.01,-.005,z,.16,.83);
                outer.upright(COPPER,sign*3.01,.69,z,.22,.14);
                if(k%2!=0){
                    // Shields on the outside of the gunwale.
                    double x=sign*3.235;
                    outer.box(DYE,x-.06,-.38,z-.48,.12,.77,.96);
                    outer.box(DYE,x-.065,-.49,z-.37,.13,.99,.74);
                    outer.box(BRASS,x+sign*.08-.042,-.15,z-.16,.084,.34,.32);
                    outer.box(IVORY,x+sign*.075-.031,-.48,z-.044,.062,.95,.088);
                }
            }
            outer.box(FIR,sign*3.01-.064,.22,-6.97,.128,.23,13.94);
            outer.box(PITCH,sign*3.01-.106,.70,-7,.212,.125,14);
            outer.box(DYE,sign*3.09-.046,.37,-6.95,.092,.23,13.90);
            // Leave the water visible amidships. A pair of short rope-bound
            // brows rest on the gunwales at the actual walkable end strips.
            for(double edge:new double[]{3.04,4.66}){
                link.box(PITCH,sign*edge-.055,.002,-7,.11,.050,14);
                for(int k=-1;k<=1;k++){
                    double fender=sign*(edge<4?3.19:4.51);
                    link.upright(HIDE,fender,-.78,k*2.40,.20,.65);
                    link.beam(LINEN,p(sign*edge,.03,k*2.40),p(fender,-.25,k*2.40),.046);
                }
            }
            for(int end:new int[]{-1,1}){
                double span=NavalGangway.END-NavalGangway.EDGE;
                double base=end<0?-NavalGangway.END:NavalGangway.EDGE;
                for(int i=0;i<8;i++){
                    double v=base+i*span/8;
                    link.box(i%3==1?OAK:FIR,sign>0?2.89:-4.81,-.125,v,1.92,.191,span/8-.012);
                    for(double edge:new double[]{3.02,4.68})link.upright(IRON,sign*edge,.068,v+.17,.068,.017);
                }
                for(double k:new double[]{base+.22,base+span-.22}){
                    link.box(PITCH,sign>0?2.9:-4.80,-.20,k-.075,1.90,.12,.15);
                    link.beam(LINEN,p(sign*2.80,.104,k),p(sign*4.90,.104,k),.064);
                    for(double edge:new double[]{2.8,4.9}){
                        link.upright(PITCH,sign*edge,.01,k,.15,.17);
                        link.upright(BRASS,sign*edge,.14,k,.16,.043);
                    }
                }
            }
            for(int i=-2;i<=2;i++){
                double z=i*1.86;
                sweep.beam(OAK,p(-.66*sign,.29,z),p(2.33*sign,-1.25,z+.52),.105);
                sweep.beam(LINEN,p(1.52*sign,-.83,z+.38),p(1.68*sign,-.91,z+.40),.161);
                sweep.beam(FIR,p(2.19*sign,-1.18,z+.48),p(3.22*sign,-1.84,z+.7),.352,.114);
            }
        }
    }
    private static void crate(Mesh baker,int goods,double x,double z,double y,double width){
        baker.box(goods,x-width/2,y,z-width/2,width,.88,width);
        for(int i:new int[]{-1,1}){
            baker.box(HIDE,x+i*.34*width-.07,y-.01,z-width*.5-.02,.14,.91,width+.04);
            baker.box(HIDE,x-.5*width-.02,y+.72,z+i*.32*width-.05,width+.04,.19,.10);
        }
    }
    /** Lanterns sit just beyond the playable rails, clear of the helm and
     * the gangways. Only their panes get a full-bright pass at night. */
    private void lamp(double x,double z,double y){
        lamps.upright(PITCH,x,.05,z,.15,y);
        lamps.upright(COPPER,x,y,z,.39,.09);
        glass.upright(DYE,x,y+.09,z,.312,.42);
        for(int a:new int[]{-1,1})for(int b:new int[]{-1,1})
            lamps.upright(TAR,x+a*.155,y+.09,z+b*.155,.046,.42);
        lamps.upright(BRASS,x,y+.51,z,.395,.071);
        lamps.upright(COPPER,x,y+.58,z,.27,.075);
        lamps.upright(IRON,x,y+.653,z,.09,.085);
    }
    private void equipment(){
        for(int sign:new int[]{-1,1}){
            lamp(sign*2.62,-7.42,1.00);
            lamp(sign*2.49,7.72,1.51);
            fixed.beam(PITCH,p(sign*.31,.19,-7.62),p(sign*.55,.63,-8.09),.18);
            fixed.beam(TAR,p(sign*1.1,.18,-7.86),p(sign*2.47,.34,-7.65),.154);
            fixed.upright(PITCH,sign*1.14,.08,-7.96,.27,.62);
            fixed.upright(BRASS,sign*1.14,.70,-7.96,.29,.07);
            fixed.upright(HIDE,sign*2.14,.19,7.67,.28,.84);
            fixed.upright(IRON,sign*2.14,1.02,7.67,.33,.11);
            heavy.box(FIR,sign*1.85-.42,.39,7.98,.84,.8,.84);
            heavy.upright(PITCH,sign*1.85,1.18,8.25,.24,.52);
            heavy.upright(BRASS,sign*1.85,1.64,8.25,.28,.17);
            heavy.beam(COPPER,p(sign*2.62,.44,7.25),p(sign*2.08,1.52,8.25),.21);
        }
        heavy.box(HIDE,-1.94,1.05,8.36,3.88,.45,.18);
        heavy.box(BRASS,-1.99,1.51,8.31,3.98,.11,.27);
        for(int i=-2;i<=2;i++)heavy.box(DYE,i*.60-.21,1.13,8.56,.42,.31,.042);
        // Steering station, set off the centre line so the helmsman can see.
        fixed.box(FIR,.48,.004,4.86,1.35,.259,1.61);
        fixed.box(BOARD,.4,.26,4.80,1.51,.058,1.72);
        // Hinged grating gives the helmsman sight over the after watch.
        // It folds before the deck plates become walkable.
        helm.box(FIR,.53,.004,4.92,1.23,.411,1.36);
        helm.box(PITCH,.45,.40,4.87,1.39,.064,1.43);
        for(int i=0;i<4;i++)helm.box(BOARD,.45+i*.35,.46,4.87,.332,.052,1.43);
        for(int side:new int[]{-1,1}){
            helm.box(COPPER,1.12+side*.395,.045,4.898,.085,.377,.042);
            helm.box(BRASS,1.12+side*.395,.045,6.256,.085,.377,.042);
        }
        tiller.upright(HIDE,0,-.59,0,.206,.59);
        fixed.upright(HIDE,1.12,.016,4.53,.29,1.05);
        tiller.beam(FIR,p(-.74,0,-.04),p(.74,0,-.04),.144);
        for(int side:new int[]{-1,1}){
            tiller.beam(HIDE,p(side*.49,0,-.04),p(side*.69,0,-.04),.158);
            tiller.beam(BRASS,p(side*.69,0,-.04),p(side*.76,0,-.04),.169);
        }
        fixed.upright(BRASS,1.12,1.01,4.51,.30,.16);
        for(int i=0;i<3;i++)for(int j=-1;j<=1;j++){
            double x=1.7*j,z=(i-1)*3.26+.4;
            if(i==1&&j==0)continue;
            crate(tender,i%2==0?LINEN:OAK,x,z,0,1.45);
            if(i==2||j!=1)crate(tender,i==0?FIR:IVORY,x,z,.91,1.19);
        }
        for(int sign:new int[]{-1,1})for(int k=-2;k<=2;k++){
            P a=p(sign*3.10,.05,k*2.42-.4);
            tender.beam(LINEN,a,p(0,2.1,k*2.42+.4),.073);
        }
    }
    private void rig(){
        // Tapered oak mast, wooldings, cheeks, topmast, pennon.
        planks.upright(PITCH,0,.003,MAST,.49,.47);
        planks.upright(FIR,0,.46,MAST,.376,6.43);
        planks.upright(OAK,0,6.88,MAST,.29,4.45);
        planks.upright(HIDE,0,11.25,MAST,.21,1.03);
        for(double y:new double[]{.17,.43,2.41,6.75,6.90,9.75,10.02,11.22})
            planks.upright(y>7?COPPER:TAR,0,y,MAST,y<.6?.54:y<7?.44:.36,.097);
        planks.upright(BRASS,0,12.16,MAST,.26,.16);
        for(int sign:new int[]{-1,1}){
            P top=p(sign*.11,10.33,MAST);
            planks.beam(PITCH,top,p(sign*1.06,.61,-8.59),.045);
            planks.beam(PITCH,top,p(sign*1.75,.99,8.16),.057);
            // Shrouds lie aft of the sail. The centre is clear at eye level.
            P point=p(sign*.12,9.57,MAST+.34);
            for(double z:new double[]{.44,1.91})planks.beam(HIDE,point,p(sign*3.05,.27,z),.054);
            for(int i=0;i<13;i++){
                double f=i/16.5;
                double x=sign*(3.05-2.93*f),y=.27+9.30*f;
                planks.beam(LINEN,p(x,y,.44*(1-f)+(MAST+.34)*f),p(x,y,1.91*(1-f)+(MAST+.34)*f),.026);
            }
            planks.upright(PITCH,sign*2.9,.08,.6,.136,.28);
            yard.beam(PITCH,p(sign*.1,.34,.02),p(sign*4.36,0,0),.104);
            yard.box(LINEN,sign*4.41-.11,-.122,-.121,.22,.244,.242);
            yard.box(COPPER,sign*4.95-.09,-.119,-.12,.18,.238,.24);
        }
        yard.box(FIR,-5.12,-.094,-.095,10.24,.188,.19);
        // A small lateen mizzen on the larger trader, clear of the helm.
        heavy.upright(FIR,0,.1,7.02,.207,6.34);
        heavy.upright(BRASS,0,6.38,7.02,.27,.17);
        heavy.beam(FIR,p(.07,3.3,5.49),p(.07,7.36,10.42),.14);
        lateen.quad(IVORY,p(.1,3.42,5.75),p(.1,6.97,10.26),p(.1,5.58,10.11),p(.1,3.51,9.89));
        lateen.quad(DYE,p(.1,3.27,5.75),p(.1,3.42,5.75),p(.1,3.51,9.89),p(.1,3.25,9.95));
        for(int i=0;i<9;i++){
            double z0=i*.37,z1=(i+1)*.37,u=.08*sin(z0*2.6),v=.08*sin(z1*2.6);
            flags.quad(i==0||i==5?IVORY:DYE,p(u,-.80+.10*z0,z0),p(u,.38-.10*z0,z0),p(v,.38-.10*z1,z1),p(v,-.80+.10*z1,z1));
        }
    }
    private void instruments(){
        fixed.upright(HIDE,0,-.01,-6.8,.42,.94);
        fixed.upright(COPPER,0,.72,-6.8,.56,.18);
        arbalest.box(OAK,-.21,.04,-1.49,.42,.18,2.4);
        arbalest.box(TAR,-.082,.205,-1.55,.164,.06,2.48);
        arbalest.box(FIR,-1.22,-.06,-.85,2.44,.24,.29);
        for(int side:new int[]{-1,1}){
            arbalest.upright(COPPER,side*1.03,-.18,-.71,.25,.65);
            arbalest.beam(HIDE,p(side*1.02,.31,-.71),p(side*1.73,.27,.08),.13);
            arbalest.beam(LINEN,p(side*1.73,.27,.08),p(0,.28,.7),.041);
            arbalest.beam(IRON,p(side*.18,.10,.81),p(side*.63,.10,.81),.09);
            arbalest.upright(FIR,side*.63,.10,.81,.096,.32);
        }
        spear.box(FIR,-.058,.271,-1.35,.116,.116,2.15);
        spear.box(STEEL,-.085,.25,-1.71,.17,.16,.39);
        bolt.box(FIR,-.07,-.065,-1.03,.14,.13,2.23);
        bolt.box(STEEL,-.123,-.116,-1.38,.246,.232,.4);
        bolt.box(IVORY,-.22,-.026,.69,.44,.052,.49);
        bolt.box(IVORY,-.025,-.18,.69,.05,.36,.49);
        hook.beam(LINEN,p(0,0,0),p(1,0,0),.064);
        grapnel.beam(IRON,p(-.40,0,0),p(.21,0,0),.101);
        grapnel.beam(RED,p(-.37,0,0),p(-.15,0,0),.161);
        for(int i=0;i<3;i++){
            double y=sin(i*PI*2/3)*.256,z=cos(i*PI*2/3)*.256;
            grapnel.beam(IRON,p(.21,0,0),p(.105,y,z),.079);
            grapnel.beam(STEEL,p(.105,y,z),p(-.11,y*.84,z*.84),.073);
        }
        // Once the ships are captive, drop a pair of rope ladders by each
        // rail. The white leading rung is also the mark on the helm chart.
        for(int side:new int[]{-1,1})for(int end:new int[]{-1,1}){
            double x=side*3.34,z=NavalGangway.RUNG*end;
            for(int edge:new int[]{-1,1}){
                double v=z+edge*.339;
                ladders.beam(HIDE,p(x,-2.35,v),p(x,.13,v),.085);
                ladders.beam(LINEN,p(x,.13,v),p(side*2.89,.047,v),.08);
            }
            for(int rung=0;rung<7;rung++){
                double y=.056-.365*rung;
                ladders.beam(rung==0?WHITE:IVORY,p(x,y,z-.41),p(x,y,z+.41),.099,.11);
            }
        }
    }
    private static P canvasPoint(int column,int row){
        double u=column/16.,v=row/12.;
        double lateral=(u*2-1)*(4.65+.41*sin(v*PI)-.42*v);
        double belly=.39+1.66*sin(PI*v*.86)*(.45+.55*sin(u*PI));
        return p(lateral,-.16-v*5.96-.32*sin(PI*u)*v,-belly);
    }
    private void sails(){
        for(int i=0;i<16;i++)for(int j=0;j<12;j++){
            P a=canvasPoint(i,j),b=canvasPoint(i+1,j),c=canvasPoint(i+1,j+1),d=canvasPoint(i,j+1);
            int tint=238+((i*13)%18);
            int edge=min(i,15-i),m=abs(2*i-15),n=abs(2*j-11);
            // Broad simple motifs remain distinguishable at sea, without fonts.
            boolean border=edge==0||j==11;
            boolean kite=m+n<=9&&(m+n>=7||i==7||i==8);
            linen.face(border||kite?DYE:IVORY,tint,a,b,c,d);
            for(int k=0;k<2;k++){
                // Crosswise bands read from ahead and astern. The flagship's
                // diamond is deliberately absent on its two small escorts.
                boolean band=j==3||j==4||k==1&&(j==7||j==8);
                bands[k].face(border?DYE:band?INDIGO:IVORY,tint,a,b,c,d);
            }
            int diagonal=abs(m-(j*2-3));
            int color=border?BLACK:diagonal<=2?WHITE:edge%4<2?RED:DYE;
            corsair.face(color,tint,a,b,c,d);
            // Torn canvas, with one open seam crossing the painted chevron and
            // a second split reaching the leech. This is a prebuilt mesh.
            int cut=j/2+(j%3==0?3:2);
            boolean open=j>1&&j<10&&i>=cut&&i<=cut+(j==4||j==5?2:1);
            boolean slit=j>5&&i>=10&&i<=(j<9?10:11);
            if(!open&&!slit)torn.face(color,tint,a,b,c,d);
            if(j>=2&&j<=9&&i==cut-1)torn.beam(HIDE,b,c,.055);
            canvas.face(border?DYE:(i/2)%2==0?LINEN:IVORY,tint,a,b,c,d);
        }
        for(int edge:new int[]{0,16})for(int j=0;j<12;j++){
            P a=canvasPoint(edge,j),b=canvasPoint(edge,j+1);
            for(Mesh cloth:new Mesh[]{linen,corsair,torn,canvas,bands[0],bands[1]})cloth.beam(HIDE,a,b,.049);
        }
    }
    /** Fixed and flag-bearing spars lie outside the fighting lanes. A low
     * iron stem leaves the real ballista and its arc clear of the forecastle. */
    private void silhouettes(){
        for(int sign:new int[]{-1,1}){
            P a=p(.27*sign,1.08,-10.53),b=p(.33*sign,.36,-10.91);
            P c=p(1.57*sign,.09,-9.46),d=p(1.51*sign,.65,-9.48);
            bowIron.quad(IRON,a,b,c,d);
            bowIron.beam(STEEL,a,d,.124);
            bowIron.beam(PITCH,b,c,.118);
            for(int n=1;n<=3;n++){
                P pin=a.times(1-n*.22).plus(d.times(n*.22));
                bowIron.upright(BRASS,pin.x,pin.y-.09,pin.z,.15,.17);
            }
            // The cutter carries a light spare spar in place of the iron shoe.
            cutter.beam(HIDE,p(.08*sign,1.12,-10.19),p(1.57*sign,.57,-9.23),.078);
            // A low arched, pieced awning lashed over the forward bales.
            for(double z:new double[]{-4.85,-1.97}){
                tender.upright(FIR,sign*2.49,.02,z,.11,2.04);
                tender.beam(FIR,p(0,2.83,z),p(sign*2.49,2.06,z),.123);
                tender.beam(HIDE,p(sign*2.49,2.06,z),p(sign*3,.77,z-.52),.051);
            }
            for(int j=0;j<6;j++){
                double z=-4.92+j*.51;
                int dye=j==0||j==5?DYE:j%2==0?LINEN:IVORY;
                tender.quad(dye,p(0,2.93,z),p(sign*2.58,2.116,z),p(sign*2.58,2.116,z+.51),p(0,2.93,z+.51));
                tender.quad(dye,p(sign*2.58,2.116,z),p(sign*2.64,1.86,z+.05),
                    p(sign*2.64,1.86,z+.46),p(sign*2.58,2.116,z+.51));
            }
            for(int number=1;number<=2;number++){
                Mesh panel=livery[number-1];
                // White strokes on a dark gunwale, readable with sails furled.
                panel.box(PITCH,sign*3.21-.046,-.41,3.17,.092,1.17,2.03);
                panel.box(COPPER,sign*3.21-.053,.737,3.12,.106,.087,2.13);
                for(int n=0;n<number;n++){
                    double z=4.19+(n-(number-1)*.5)*.78;
                    panel.box(IVORY,sign*3.21-.06,-.42,z-.19,.12,1.15,.38);
                }
            }
        }
        bowIron.beam(IRON,p(0,-1.18,-10.35),p(0,.46,-10.94),.61,.25);
        bowIron.beam(STEEL,p(0,.38,-10.94),p(0,1.08,-10.53),.59,.25);
        cutter.beam(OAK,p(0,.48,-8.97),p(0,2.13,-11.92),.147);
        cutter.beam(LINEN,p(0,2.13,-11.92),p(0,.44,-10.54),.048);
        cutter.upright(PITCH,STAFF_X,1.17,STAFF_Z,.127,2.52);
        cutter.upright(BRASS,STAFF_X,3.65,STAFF_Z,.19,.18);
        for(int i=0;i<10;i++){
            double a=.394*i,b=a+.394;
            for(int n=0;n<2;n++){
                int mat=i==2||n==1&&i==5?IVORY:i<7?INDIGO:DYE;
                stream(streamer[n],mat,a,b,.32-.012*a,-.77+.077*a,.32-.012*b,-.77+.077*b);
            }
        }
        // Distinct shapes as well as colours. The short stern staff reports
        // what this cutter is doing, even if its crew has a different order.
        stream(orders[NavalDuel.FOLLOW],IVORY,0,.64,.15,-1.07,.15,-.82);
        stream(orders[NavalDuel.FOLLOW],INDIGO,.64,2.75,.15,-.82,.11,.05);
        for(int i=0;i<4;i++){
            double a=i*.41;
            stream(orders[NavalDuel.SCREEN],i==0?IVORY:INDIGO,a,a+.41,.17,-1.12,.17,-1.12);
        }
        stream(orders[NavalDuel.ATTACK],RED,0,1.07,.17,-1.14,.14,-1.10);
        stream(orders[NavalDuel.ATTACK],RED,1.07,2.97,.14,-.48,.03,-.05);
        stream(orders[NavalDuel.ATTACK],RED,1.07,2.97,-.48,-1.10,-.92,-1.0);
        for(double y:new double[]{.21,-.54}){
            stream(orders[NavalDuel.RESCUE],BRASS,0,.85,y,y-.48,y,y-.48);
            stream(orders[NavalDuel.RESCUE],IVORY,.85,2.72,y,y-.48,y+.03,y-.35);
        }
    }
    private static void stream(Mesh mesh,int dye,double a,double b,double high,double low,double h,double l){
        double u=.105*sin(a*2.71),v=.105*sin(b*2.71);
        mesh.quad(dye,p(u,low,a),p(u,high,a),p(v,h,b),p(v,l,b));
    }
    private void details(){
        // Uneven crossed tongues. Reuse the light cloth swatch, with a
        // separate full-bright tint for the hot core and the outer flame.
        flame.quad(DYE,p(-.42,0,0),p(.39,0,0),p(.26,.52,0),p(-.3,.44,0));
        flame.quad(DYE,p(-.3,.44,0),p(.26,.52,0),p(-.023,1,0),p(-.10,1,0));
        flame.quad(DYE,p(-.18,.26,0),p(.34,.14,0),p(.37,.75,0),p(.29,.66,0));
        flame.quad(DYE,p(0,0,-.35),p(0,0,.40),p(0,.83,.21),p(0,.85,.11));
        flame.quad(DYE,p(0,.14,-.29),p(0,.03,.31),p(0,.87,-.23),p(0,.89,-.31));
        for(int side:new int[]{-1,1}){
            for(int i=0;i<6;i++){
                double z=i*1.91-4.9;
                gouges.beam(PITCH,p(side*3.19,-.59,z),p(side*3.18,-.32,z+.37),.052);
                leaks.beam(BLACK,p(side*3.17,-1.09,z),p(side*3.21,-.78,z-.53),.099);
                leaks.beam(PITCH,p(side*3.21,-.75,z-.54),p(side*3.22,-.23,z-.64),.084);
            }
            leaks.beam(HIDE,p(side*2.42,.006,4.74),p(side*2.93,.192,3.69),.107);
        }
    }
}
