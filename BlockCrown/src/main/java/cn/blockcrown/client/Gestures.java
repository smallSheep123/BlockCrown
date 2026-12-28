package cn.blockcrown.client;

import cn.blockcrown.Armoury;
import cn.blockcrown.Soldier;
import cn.blockcrown.sim.BowShot;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import static cn.blockcrown.sim.Motion.*;

/** Local keyframes in radians. Held items, armour plates and cloth inherit these same bones. */
final class Gestures {
    private Gestures(){}
    private static float sin(float t){return (float)Math.sin(t);}
    private static float cos(float t){return (float)Math.cos(t);}
    private static float mix(float a,float b,float f){return a+(b-a)*f;}
    private static void arm(ModelPart bone,float x,float y,float z,float f){
        bone.xRot=mix(bone.xRot,x,f);bone.yRot=mix(bone.yRot,y,f);bone.zRot=mix(bone.zRot,z,f);
    }
    private static void twist(HumanoidModel<Soldier> m,float yaw,float lean,float roll,float weight){
        ModelPart b=m.body;
        b.yRot+=yaw*weight;b.xRot+=lean*weight;b.zRot+=roll*weight;
        float s=sin(b.yRot),c=cos(b.yRot);
        // Move the shoulder origins with the breastplate. Small forward lean pivots at the belt.
        b.z-=sin(b.xRot)*8;
        b.x+=sin(b.zRot)*7;
        m.head.z+=b.z;m.head.x+=b.x;
        m.rightArm.x=b.x-c*5;m.leftArm.x=b.x+c*5;
        m.rightArm.z=b.z+s*5;m.leftArm.z=b.z-s*5;
        m.rightArm.y-=sin(b.zRot)*5;m.leftArm.y+=sin(b.zRot)*5;
        m.head.yRot-=yaw*weight*.3f;
    }
    static boolean drawingBow(Soldier s){
        return s.isUsingItem()&&s.getUseItem().is(Items.BOW)&&s.getUseItem()==s.getMainHandItem();
    }
    private static void field(HumanoidModel<Soldier> m,Soldier s,BattlePose battle,
                              float phase,float walk,float age,int move,float t){
        float partial=Mth.clamp(age-s.tickCount,0,1);
        boolean rider=s.isPassenger(),shield=s.getOffhandItem().is(Items.SHIELD);
        if(rider&&s.getVehicle() instanceof LivingEntity mount){
            phase=mount.walkAnimation.position(partial);
            walk=mount.walkAnimation.speed(partial);
        }
        walk=Mth.clamp(walk,0,1);
        float breath=sin((age+(s.getId()&255)*13.27f)*.093f);
        float stride=cos(phase*.6662f);
        boolean bow=s.getMainHandItem().is(Items.BOW);
        float carry=curve(s.guardLift(partial));
        float draw=drawingBow(s)?curve((s.getTicksUsingItem()+partial-4)/(BowShot.DRAW-6)):carry;
        battle.stance(s.unitClass(),s.face(),s.equipped(),shield,s.getMainHandItem().is(Armoury.LANCE.get()),
            bow,rider,walk,stride,breath,m.head.yRot,m.head.xRot,carry,draw);
        float injury=s.hurtTime>0?cn.blockcrown.sim.Exchange.shock(10-s.hurtTime+partial):0;
        battle.play(move,t,s.previousGesture(),s.previousGestureAge(),s.stepSide(),s.shieldImpactAge()+partial,injury,s.incoming());
        var p=battle.pose;
        arm(m.rightArm,p.rx,p.ry,p.rz,1);
        arm(m.leftArm,p.lx,p.ly,p.lz,1);
        m.head.xRot+=p.nod;
        m.head.yRot+=p.glance;
        m.head.zRot+=p.tilt;

        var r=m.rightLeg;var l=m.leftLeg;
        float hipX=p.hipX,hipZ=p.hipZ,hipY=12f;
        float bounce=walk*(stride*stride-.5f);
        if(rider){
            // The saddle fixes the seat. Use the horse's actual footfall,
            // including while the rider's own walk animation is stationary.
            hipX*=.20f;hipZ*=.16f;hipY+=.43f*bounce;
            r.zRot=.15f;l.zRot=-.15f;
        }else{
            r.xRot=r.xRot*(1-p.planted)+p.front;
            l.xRot=l.xRot*(1-p.planted)+p.back;
            r.zRot=p.outR;l.zRot=p.outL;
            r.yRot=.11f+.17f*p.turn;l.yRot=-.11f+.17f*p.turn;
            // Lower the belt only as far as the straighter leg allows. The
            // upper limit keeps the tips of the boots above the ground.
            float bend=Math.min(r.xRot*r.xRot+r.zRot*r.zRot,l.xRot*l.xRot+l.zRot*l.zRot);
            hipY+=Math.min(.78f,3.85f*bend)*p.planted+.26f*bounce*(1-p.planted);
        }
        float hips=rider?0:p.turn*.23f;
        float dx=1.9f*Mth.cos(hips),dz=1.9f*Mth.sin(hips);
        r.setPos(hipX-dx,hipY,hipZ+dz);
        l.setPos(hipX+dx,hipY,hipZ-dz);
        float breathing=.087f*breath*(1-walk)*(1-p.planted);
        anchor(m,hipX,hipY+breathing,hipZ,p.turn,p.lean,p.roll);
        m.hat.copyFrom(m.head);
    }

    /** ModelPart rotates Z·Y·X. Use the same basis for the belt, neck and
     * shoulder sockets as the armour layer, even on a compound twist. */
    private static void anchor(HumanoidModel<Soldier> m,float x,float y,float z,
                               float yaw,float pitch,float roll){
        float sy=Mth.sin(yaw),cy=Mth.cos(yaw),sx=Mth.sin(pitch),cx=Mth.cos(pitch);
        float sz=Mth.sin(roll),cz=Mth.cos(roll);
        float downX=cz*sy*sx-sz*cx,downY=sz*sy*sx+cz*cx,downZ=cy*sx;
        float outX=5*cz*cy,outY=5*sz*cy,outZ=-5*sy;
        m.body.setRotation(pitch,yaw,roll);
        m.body.setPos(x-12*downX,y-12*downY,z-12*downZ);
        m.head.setPos(m.body.x,m.body.y,m.body.z);
        x-=10*downX;y-=10*downY;z-=10*downZ;
        m.rightArm.setPos(x-outX,y-outY,z-outZ);
        m.leftArm.setPos(x+outX,y+outY,z+outZ);
    }

    private static void rungs(HumanoidModel<Soldier> m,Soldier s,float age,FieldWorkPose p){
        float partial=Mth.clamp(age-s.tickCount,0,1);
        p.climb(Mth.lerp((double)partial,s.yo,s.getY()),Mth.lerp((double)partial,s.zo,s.getZ()),
                SoldierRenderer.width(s));
        arm(m.rightArm,p.right,0,-.034f,1);
        arm(m.leftArm,p.left,0,.034f,1);
        m.rightLeg.setRotation(p.bootR,0,.045f);
        m.leftLeg.setRotation(p.bootL,0,-.045f);
        m.rightLeg.setPos(p.hipX-2,p.hipY+p.lift,p.hipZ);
        m.leftLeg.setPos(p.hipX+2,p.hipY-p.lift,p.hipZ);
        anchor(m,p.hipX,p.hipY,p.hipZ,p.turn,p.lean,p.roll);
        m.head.setRotation(-.245f+.042f*p.lift,-.22f*p.turn,p.roll*.35f);
    }
    private static void push(HumanoidModel<Soldier> m,int act,float phase,float walk,float age){
        boolean west=act==HAUL_WEST;
        float sign=west?1:-1;
        float stride=Mth.cos(phase*.6662f)*Math.min(1,walk);
        float effort=.034f*Mth.cos(age*.41f)+.036f*stride;
        float roll=sign*(.11f-.023f*stride);
        // The inside hand bears against the rail. Let the other arm and
        // both boots keep the actual cadence of the carrier's approach.
        arm(west?m.leftArm:m.rightArm,-1.19f+effort,-sign*.51f,-sign*.05f,1);
        arm(west?m.rightArm:m.leftArm,-.41f-.39f*stride*sign,sign*.15f,sign*.24f,1);
        anchor(m,sign*.24f,12.10f+.17f*stride,-.09f,-.18f*sign,.297f+effort,roll);
        m.head.setRotation(.17f-effort,-.12f*sign,roll*.35f);
    }

    private static void artillery(HumanoidModel<Soldier> m,EngineHands p,int motion,float t){
        p.sample(motion,t);
        arm(m.rightArm,p.rx,p.ry,p.rz,1);
        arm(m.leftArm,p.lx,p.ly,p.lz,1);
        m.rightLeg.setRotation(p.front,.14f,.084f);m.leftLeg.setRotation(p.back,-.13f,-.092f);
        m.rightLeg.setPos(p.hipX-1.94f,p.hipY,p.hipZ);
        m.leftLeg.setPos(p.hipX+1.94f,p.hipY,p.hipZ);
        anchor(m,p.hipX,p.hipY,p.hipZ,p.turn,p.lean,p.roll);
        m.head.setRotation(p.nod,-.51f*p.turn,.24f*p.roll);
    }

    static void animate(HumanoidModel<Soldier> m,Soldier s,float phase,float walk,float age,BattlePose battle){
        int move=s.gesture();
        float t=s.gestureTime(age);
        boolean current=t<duration(move);
        boolean civilian=current&&!BattlePose.combat(move)&&move!=DRILL&&move!=SIGNAL;
        battle.active=false;
        battle.labour.active=false;
        if(current&&s.isAlive()&&!s.isPassenger()&&(move==CLIMB||move==HAUL_EAST||move==HAUL_WEST||EngineHands.works(move))){
            battle.labour.active=true;
            battle.shield=s.getOffhandItem().is(Items.SHIELD);
            battle.lance=s.getMainHandItem().is(Armoury.LANCE.get());
            if(move==CLIMB)rungs(m,s,age,battle.labour);
            else if(EngineHands.works(move))artillery(m,battle.labour.gunner,move,t);
            else push(m,move,phase,walk,age);
            m.hat.copyFrom(m.head);
            return;
        }
        if(s.getId()!=-16017&&!civilian&&(s.isAggressive()||current&&BattlePose.combat(move)||s.shieldImpactAge()<7)){
            field(m,s,battle,phase,walk,age,move,t);
            return;
        }
        float f=envelope(t,move);
        int identity=s.face(),job=s.occupation();
        boolean rider=s.isPassenger();
        float local=age+s.getId()*13.27f;
        float breath=sin(local*.093f),idle=1-Math.min(1,walk*2);
        float stride=sin(phase*.666f),rise=Math.abs(stride)*Math.min(1,walk);
        float bob=idle*.095f*breath-(rider?.31f:.22f)*rise;
        m.head.y+=bob;m.body.y+=bob;m.rightArm.y+=bob;m.leftArm.y+=bob;
        var r=m.rightArm;var l=m.leftArm;
        if(rider){
            arm(l,-1.04f-.037f*breath,.24f,-.09f,.83f);
            if(s.unitClass()==3)arm(r,-.43f+.032f*breath,-.27f,.16f,.91f);
            m.rightLeg.zRot=.15f;m.leftLeg.zRot=-.15f;
            m.body.xRot+=.061f+.083f*walk;
        }else if(s.unitClass()==3&&job==0)arm(r,-.77f,-.13f,.12f,.71f);
        if(job==4&&s.isUsingItem()&&s.getMainHandItem().is(Items.BREAD)){
            // Raise the loaf, three small bites, lower it before the use animation ends.
            float partial=age-s.tickCount;
            float used=s.getTicksUsingItem()+partial;
            float bite=curve(used/6f)*curve((s.getUseItemRemainingTicks()-partial)/4f);
            float chew=cos(used*.94f)*bite;
            arm(r,-1.91f+.075f*chew,-.51f,.22f,bite);
            arm(l,-.74f,.32f,-.09f,bite);
            m.head.xRot+=(.24f+.067f*chew)*bite;
            m.head.yRot=mix(m.head.yRot,-.19f,bite);
            f=0;
        }else if(drawingBow(s)){
            float draw=curve((float)s.getTicksUsingItem()/BowShot.DRAW);
            r.yRot-=.34f*draw;r.zRot-=.23f*draw;
            m.body.yRot-=.38f*draw;
            m.head.xRot-=.05f*draw;
        }else if(s.isBlocking()){
            l.xRot-=.18f;
            m.head.xRot+=.11f;
            m.rightLeg.xRot-=.16f;m.leftLeg.xRot+=.16f;
            m.body.yRot+=.14f;
        }else if(f<=0&&idle>.3f){
            if(job>=2&&job<=4)arm(r,-.64f+breath*.048f,-.29f,.13f,idle*.7f);
            if(job==5||job==6){
                float beat=(local%171f);
                // Identity only selects a natural idle. Orders and attacks interrupt it immediately.
                float k=curve((beat-45)/10f)*curve((93-beat)/14f)*idle;
                if(k>0)signature(m,identity,beat*.132f,k*.72f);
            }else if(job==1&&local%165<37){
                arm(r,-1.18f,-.24f,.09f,curve((local%165)/7)*curve((37-local%165)/6)*idle);
            }
        }
        if(job==0&&s.comrade()>=0&&f<=0&&!rider&&!s.isAggressive()&&idle>.3f&&!s.isUsingItem()){
            // Preview actors have negative ids. Their idle time still moves forward.
            float q=(local%193+193)%193;
            float k=curve((q-60)/10f)*curve((112-q)/12f)*idle;
            if(k>0)switch(s.comrade()){
                case 0->{m.head.xRot+=.34f*k;m.head.yRot-=.18f*k;}
                case 1->{m.head.xRot-=.16f*k;m.head.yRot+=.4f*sin(q*.16f)*k;}
                case 2->{m.head.xRot+=.2f*k;m.head.zRot+=.12f*k;}
            }
        }
        if(f>0){
            switch(move){
                case WAVE,GREET,SIGNAL,DRILL->{
                    if(identity>=8&&(job==5||job==6)&&move!=SIGNAL)signature(m,identity,t*.16f,f);
                    else{
                        // With the upper arm raised past horizontal, positive roll would
                        // sweep its cuff across the eyes. Wave on the outside of the head.
                        boolean friendly=move==WAVE||move==GREET;
                        float arc=move==WAVE?.23f*sin(t*.42f):.045f*sin(t*.31f);
                        arm(r,move==WAVE?-2.55f:move==GREET?-1.2f:-2.17f,
                            move==GREET?-.19f:.22f,move==GREET?.12f:-.36f+arc,f);
                        m.head.xRot+=f*(friendly?.10f+.06f*sin(t*.24f):-.16f);
                        twist(m,.13f,.09f,.05f,f);
                    }
                }
                case COMFORT,PONDER->{
                    // A quiet nod or a questioning tilt. Reach out only with
                    // an empty hand, never point a tool or sword at a mourner.
                    boolean kind=move==COMFORT;
                    float acknowledge=curve((t-4)/7f)*curve((19-t)/7f);
                    float answer=curve((t-9)/8f)*curve((duration(move)-t-4)/11f);
                    float shift=identity%2==0?1:-1;
                    m.head.xRot+=f*(kind?.09f+.17f*acknowledge:.05f-.075f*acknowledge);
                    m.head.zRot+=f*shift*(kind?.063f:-.143f)*(.6f+.4f*acknowledge);
                    m.head.yRot+=f*shift*(kind?.02f:.115f)*(1-answer);
                    twist(m,(kind?-.12f:.09f)*answer,kind?.105f:.05f,-.025f*shift,f);
                    float pitch=kind?-.97f:-.65f;
                    if(s.getOffhandItem().isEmpty()){
                        arm(l,pitch+.045f*breath,.14f,kind?-.12f:-.27f,f*answer);
                    }else if(s.getMainHandItem().isEmpty()){
                        arm(r,pitch+.045f*breath,-.14f,kind?.12f:.27f,f*answer);
                    }
                }
                case CRAFT->{
                    float tap=sin(t*.54f);
                    twist(m,.095f*tap,.29f+.12f*tap,0,f);
                    arm(r,-1.22f+.74f*tap,-.21f,.05f,f);
                    arm(l,-.82f,.34f,-.07f,f);m.head.xRot+=.36f*f;
                }
                case SHELTER->{
                    twist(m,0,.23f,-.12f,f);
                    arm(r,-2.43f,-.16f,.52f,f);arm(l,-1.14f,.36f,-.51f,f);
                    m.head.xRot+=.26f*f;
                }
            }
        }
        if(rider&&job==5&&s.isNoAi()&&s.isNoGravity()&&!drawingBow(s)&&!s.isBlocking())
            lookFromSaddle(m);
        if(s.hurtTime>0){
            float shock=sin(Math.min(1,s.hurtTime/10f)*3.14159f);
            m.body.xRot-=shock*.16f;m.head.xRot-=shock*.16f;m.head.zRot-=shock*.12f;
        }
        m.hat.copyFrom(m.head);
    }
    /** A halted column is sideways to its visitor. Let the upper spine
     *  follow a sideways glance so the chin clears the near pauldron.
     *  Pelvis and stirrups remain aligned with the horse. */
    private static void lookFromSaddle(HumanoidModel<Soldier> m){
        ModelPart h=m.head,b=m.body,r=m.rightArm,l=m.leftArm;
        float yaw=Mth.clamp(h.yRot,-1.25f,1.25f);
        float reach=curve((Math.abs(yaw)-.08f)/.73f);
        if(reach<=0)return;
        float swing=(.77f*yaw-.45f*b.yRot)*reach;
        float out=sin(yaw)*reach,front=cos(yaw)*reach;
        b.yRot+=swing;
        b.x-=out*.82f;b.z-=front*.82f;
        h.x-=out*1.64f;h.z-=front*1.64f;
        float side=cos(b.yRot)*5,fore=sin(b.yRot)*5;
        r.x=b.x-side;l.x=b.x+side;
        r.z=b.z+fore;l.z=b.z-fore;
        r.y+=reach*.51f+out*.58f;l.y+=reach*.51f-out*.58f;
        r.yRot+=swing*.55f;l.yRot+=swing*.27f;
    }

    /** Individual bearings are deliberately quiet enough to read during a conversation. */
    private static void signature(HumanoidModel<Soldier> m,int id,float t,float k){
        var r=m.rightArm;var l=m.leftArm;
        float wave=sin(t),beat=sin(t*2.1f);
        switch(id){
            case 8->{ // March lord salutes, lance held outside the line of sight.
                arm(l,-1.30f,.78f,-.07f,k);arm(r,-.44f,.14f,.29f,k);
                m.head.xRot+=.24f*k;
            }
            case 9->{arm(l,-1.08f,.56f,-.41f,k);m.head.zRot+=.24f*k;m.head.xRot+=.16f*k;}
            case 10->{arm(l,-2.12f,-.12f,.22f,k);m.head.yRot+=.37f*wave*k;}
            case 11->{arm(l,-1.8f,.23f,-.19f,k);twist(m,.3f,.12f,0,k);}
            case 12->{arm(l,-1.31f+.08f*wave,.06f,-.65f,k);m.head.xRot-=.17f*k;}
            case 13->{arm(l,-2.39f,-.20f,.30f,k);m.head.yRot-=.58f*wave*k;m.head.xRot-=.05f*k;}
            case 14->{arm(r,-.92f,.27f,.32f,k);arm(l,-1.61f,.17f,-.08f,k);m.head.xRot+=.27f*k;}
            case 15->{twist(m,-.11f,.18f,.05f,k);arm(l,-.96f,.61f,-.32f,k);}
            case 16->{arm(l,-1.01f,.77f,-.19f,k);twist(m,.07f,.28f,0,k);m.head.xRot+=.26f*k;}
            case 17->{arm(l,-2.54f,-.13f,.30f,k);m.head.xRot-=.48f*k;m.head.yRot+=wave*.21f*k;}
            case 18->{arm(l,-.85f,.2f,-.63f,k);m.head.zRot-=.17f*k;twist(m,-.28f,.03f,0,k);}
            case 19->{arm(l,-1.02f,.38f,-.19f,k);m.head.xRot+=.31f*k;arm(r,-.39f,.29f,.08f,k);}
            case 20->{arm(l,-2.68f,-.12f,.34f,k);arm(r,-1.02f,.3f,.06f,k);twist(m,.28f,.11f,0,k);}
            case 21->{arm(l,-1.09f,.39f,-.05f,k);arm(r,-.71f,-.34f,.05f,k);m.head.zRot+=.1f*k;}
            case 22->{arm(r,-1.32f,.05f,.22f,k);arm(l,-1.04f,.32f,-.18f,k);twist(m,-.18f,.27f,.15f,k);}
            case 23->{arm(r,-.61f,.06f,.16f,k);arm(l,-2.13f,-.16f,.38f+.12f*wave,k);m.head.xRot-=.13f*k;}
            case 24->{ // Thread drawn across a raised sleeve.
                // Keep the spool below her chin even from the far side of the stitch.
                arm(l,-.99f,.25f,-.08f,k);arm(r,-.82f-.13f*beat,-.43f-.24f*beat,.14f,k);
                m.head.xRot+=(.16f+.05f*beat)*k;
            }
            case 25->{arm(l,-1.19f+.27f*wave,.34f,-.12f,k);arm(r,-.91f-.43f*wave,-.25f,.2f,k);twist(m,.17f*wave,.12f,0,k);}
            case 26->{arm(r,-1.37f,-.35f,.21f,k);arm(l,-1.47f,.21f,-.1f,k);m.head.zRot-=.13f*k;}
            case 27->{arm(r,-1.27f+.44f*beat,-.06f,.14f,k);arm(l,-.98f,.32f,-.1f,k);twist(m,.16f,.2f+.055f*beat,0,k);}
            case 28->{arm(l,-.86f,.45f,-.14f,k);arm(r,-.86f,-.43f,.12f,k);m.head.xRot+=k*.21f;}
            case 29->{arm(l,-1.34f+.17f*beat,.03f,-.31f-.23f*wave,k);arm(r,-1.11f,-.46f,.05f,k);m.head.yRot+=.23f*k;}
            case 30->{arm(r,-1.26f,-.28f,.08f,k);arm(l,-2.21f,-.20f,.24f,k);m.head.xRot-=(.48f+.12f*wave)*k;}
            case 31->{arm(r,-1.52f,-.28f,.30f,k);arm(l,-1.25f,.42f,-.10f,k);m.head.yRot+=.43f*k*wave;}
        }
    }
}
