package cn.blockcrown.client;

import cn.blockcrown.sim.Exchange;
import static cn.blockcrown.sim.Motion.*;

/**
 * One reusable sampler per soldier model. All clocks are fractional game ticks.
 * Angles are in radians. In model space -X is the swordsman's right, -Z is forward.
 * The two scratch poses are overwritten for every entity, even during a shadow pass.
 */
final class BattlePose {
    static final class Frame {
        float turn, lean, roll, hipX, hipZ;
        float nod, glance, tilt;
        float rx, ry, rz, wrist, edge;
        float lx, ly, lz, cover;
        float front, back, outR, outL, planted;

        void trunk(float yaw,float pitch,float bank,float side,float forward) {
            turn=yaw; lean=pitch; roll=bank; hipX=side; hipZ=forward;
        }
        void look(float pitch,float yaw,float bank) {
            nod=pitch; glance=yaw; tilt=bank;
        }
        // A lance stores its elevation relative to the ground. The much shorter
        // blade can turn independently about the wrist in two axes.
        void weapon(float x,float y,float z,float pitch,float sweep) {
            rx=x; ry=y; rz=z; wrist=pitch; edge=sweep;
        }
        void offhand(float x,float y,float z,float guard) {
            lx=x; ly=y; lz=z; cover=guard;
        }
        void feet(float right,float left,float rightOut,float leftOut,float plant) {
            front=right; back=left; outR=rightOut; outL=leftOut; planted=plant;
        }
        /** Blend from a lower layer, where 0 copies it and 1 keeps this pose. */
        void from(Frame start,float t) {
            if(t>=1)return;
            trunk(mix(start.turn,turn,t),mix(start.lean,lean,t),mix(start.roll,roll,t),
                mix(start.hipX,hipX,t),mix(start.hipZ,hipZ,t));
            look(mix(start.nod,nod,t),mix(start.glance,glance,t),mix(start.tilt,tilt,t));
            weapon(mix(start.rx,rx,t),mix(start.ry,ry,t),mix(start.rz,rz,t),
                mix(start.wrist,wrist,t),mix(start.edge,edge,t));
            offhand(mix(start.lx,lx,t),mix(start.ly,ly,t),mix(start.lz,lz,t),mix(start.cover,cover,t));
            feet(mix(start.front,front,t),mix(start.back,back,t),mix(start.outR,outR,t),
                mix(start.outL,outL,t),mix(start.planted,planted,t));
        }
    }

    final Frame pose=new Frame();
    final FieldWorkPose labour=new FieldWorkPose();
    private final Frame ready=new Frame(), prior=new Frame();
    boolean active, shield, lance, mounted, bow;
    private int face, role;
    private float aim, sight, drive, lift, twist;

    private static float mix(float a,float b,float f) { return f==0?a:a+(b-a)*f; }
    private static float pulse(float t,float peak,float end) {
        return curve(t/peak)*curve((end-t)/(end-peak));
    }

    /** Two Hermite segments with the same angular velocity at impact. A point
     * that changes direction settles there, a passing edge keeps moving. */
    private static float sweep(float time,float before,float after,float a,float hit,float b) {
        if(time<=-before)return a;
        if(time>=after)return b;
        float u=(hit-a)/before,v=(b-hit)/after;
        float speed=u*v>0?2*u*v/(u+v):0;
        if(time<0) {
            float f=1+time/before;
            return mix(a,hit,curve(f))-before*speed*f*f*(1-f);
        }
        float f=time/after;
        return mix(hit,b,curve(f))+after*speed*f*(1-f)*(1-f);
    }

    static boolean combat(int action) {
        return switch(action) {
            case CUT,REVERSE,CHOP,THRUST,JAB,COUCH,BASH,LOOSE,RECOIL,
                 GUARD,RIPOSTE,STEP,BREAK,STAGGER,LEVEL,CLIMB,HAUL_EAST,HAUL_WEST,
                 HURL,LANYARD,WINDLASS -> true;
            default -> false;
        };
    }

    /** The stance is also the end of recovery, including the current gait,
     * aim and shield carry. A running man never has to return to attention. */
    void stance(int unit,int identity,boolean veteran,boolean hasShield,boolean hasLance,boolean hasBow,
                boolean rider,float gait,float stride,float breath,float headYaw,float headPitch,
                float carry,float draw) {
        active=true; role=unit; face=identity; shield=hasShield; lance=hasLance;
        bow=hasBow; mounted=rider;
        aim=Math.max(-.56f,Math.min(.56f,headYaw));
        sight=Math.max(-.39f,Math.min(.45f,headPitch));
        // Individuals retain their bearing on foot and in the saddle. The
        // opening charge favours reach, pass wardens keep the shield close,
        // hunters fight side on and the siege captains take a high guard.
        drive=0; lift=0; twist=0;
        switch(face) {
            case 8,23 -> { drive=1; lift=.06f; }
            case 9,19 -> { drive=-.4f; lift=.12f; twist=.15f; }
            case 10,18 -> { drive=.1f; twist=.20f; }
            case 11,16 -> { drive=-.6f; lift=.16f; }
            case 12,17 -> { lift=.24f; twist=-.10f; }
            case 13,22 -> { drive=.65f; twist=-.23f; }
            case 14,20 -> { drive=.45f; lift=.34f; }
            case 15,21 -> { drive=-.4f; twist=-.14f; }
            default -> { if(veteran)lift=.11f; }
        }
        float guard=shield?carry:0;
        float wind=breath*.025f, march=stride*gait, spread=unit==1?.14f:.087f;
        ready.trunk(.10f+twist+.12f*guard-.062f*march,
            .05f+.062f*gait+.043f*drive+wind*.38f,-.025f+wind*.27f,-.14f*march,0);
        ready.look(.035f-.25f*lift+.07f*guard,-twist*.22f,wind*.53f);
        ready.feet(.19f,-.19f,spread,-spread,.16f);
        if(lance) {
            ready.trunk(-.06f+twist*.76f,(rider?.072f:.05f)+gait*.105f+drive*.055f+wind,-.025f,0,0);
            ready.weapon(-.61f-.19f*gait-lift*.43f+wind,-.025f+twist*.35f,.16f,
                -1.13f+(rider?.70f:.18f)*gait-lift*.61f+drive*.125f+wind,0);
        } else if(bow) {
            ready.weapon(-.41f+.16f*march+wind,.18f,.09f,0,0);
        } else {
            ready.weapon((role==0?-.58f:-.78f)-lift+.14f*march+wind,.13f+twist*.45f,.15f,.07f,.035f);
        }
        if(shield) {
            ready.offhand(-.61f-.47f*guard-.21f*lift-.085f*march+wind,.015f+.23f*guard,-.13f,.19f+.74f*guard);
        } else if(rider) ready.offhand(-1.05f+wind,.27f,-.10f,0);
        else ready.offhand(-.26f-.34f*march-wind,.05f,-.15f,0);
        if(bow&&carry>0) {
            archer(prior,0,draw);
            prior.from(ready,carry);
            ready.from(prior,0);
        }
    }

    void play(int action,float t,int old,int oldTime,int side,float impact,float injury) {
        play(action,t,old,oldTime,side,impact,injury,Exchange.UNKNOWN);
    }
    void play(int action,float t,int old,int oldTime,int side,float impact,float injury,Exchange.Impact incoming) {
        sample(pose,action,t,side);
        // Interruption history is supplied by the entity, never by a previous
        // render. A cull, camera change or another soldier cannot contaminate it.
        float handoff=action==STAGGER||action==RECOIL?1.65f:action==GUARD?1.85f:2.45f;
        if(t<handoff&&oldTime<duration(old)&&oldTime>=0&&action!=LOOSE) {
            sample(prior,old,oldTime+t*.42f,side);
            pose.from(prior,curve(t/handoff));
        }
        if(shield&&impact<7) {
            float knock=pulse(impact,1.28f,4.9f)-.22f*pulse(impact-2.6f,1.7f,4.4f);
            pose.lx+=.23f*knock; pose.ly-=.14f*knock; pose.lz-=.12f*knock;
            pose.cover-=.16f*knock;
            pose.turn-=.14f*knock; pose.lean-=.089f*knock; pose.nod+=.097f*knock;
            pose.hipZ+=.35f*knock;
        }
        if(injury>0) {
            // Keep the feet and saddle planted. A blow to one shoulder
            // carries the head a little farther than the breastplate.
            float k=injury*(mounted?.55f:1);
            if(action==RECOIL||action==STAGGER)k*=.3f;
            else if(delay(action)>0)k*=.48f+.52f*curve(Math.abs(t-delay(action))/2.8f);
            float lateral=incoming.side(),front=incoming.front();
            if(incoming==Exchange.UNKNOWN)front=.72f;
            float shove=k*(incoming.projectile()?.73f:1);
            pose.lean-=.145f*front*shove; pose.nod-=.17f*front*k;
            pose.tilt-=.19f*lateral*k; pose.roll-=.118f*lateral*shove;
            pose.turn-=.13f*lateral*shove;
            pose.hipX-=.38f*lateral*shove; pose.hipZ+=.43f*front*shove;
            // A raised shield stays in the hand and turns with the struck shoulder.
            if(shield&&lateral>0){pose.lx+=.115f*lateral*shove;pose.cover-=.085f*lateral*shove;}
        }
    }

    private void sample(Frame p,int move,float t,int side) {
        int end=duration(move);
        // The equipment packet can put a sidearm in the hand while an old
        // release is still fading. Never draw a sword like a bowstring.
        if(t>=end||t<0||move==LOOSE&&!bow) { p.from(ready,0); return; }
        float hit=t-delay(move), amount;
        switch(move) {
            case LEVEL -> {
                if(!mounted||!lance){p.from(ready,0);return;}
                // Bring the butt in under the arm first. The actual couch
                // will blend from this pose on receipt of the contact stamp.
                amount=curve(t/5.1f)*curve((end-t)/5f);
                float brace=curve(t/6.2f);
                p.trunk(.12f+aim*.31f,.196f+.043f*brace,-.068f,-.19f,-.29f);
                p.look(.048f,.016f,-.04f);
                p.weapon(-1.05f+.15f*sight,-.04f+.31f*aim,.154f,
                        -.19f+.155f*brace+.24f*sight,.06f);
                p.offhand(-1.085f,.263f,-.11f,0);
                p.feet(0,0,.16f,-.16f,.98f);
            }
            case CUT,REVERSE,RIPOSTE,CHOP,BREAK -> {
                boolean high=move==BREAK||move==CHOP;
                float window=move==BREAK?5:high?4.25f:move==RIPOSTE?3.25f:3.75f;
                // For BREAK the blade is up by tick 5. Hold until tick 9,
                // then drive through the server's contact frame at tick 14.
                float hold=move==BREAK?4:high?1.6f:move==RIPOSTE?.25f:.7f;
                float rise=Math.max(1,delay(move)-window-hold);
                amount=curve(t/rise)*curve((end-t)/(end-delay(move)-2.8f));
                if(high)overhead(p,hit,window,move==BREAK);
                else cut(p,hit,window,move);
            }
            case JAB -> {
                if(!lance||mounted){p.from(ready,0);return;}
                amount=curve(t/3.9f)*curve((end-t)/6.5f);
                jab(p,hit);
            }
            case THRUST,COUCH,BASH -> {
                boolean seat=move==COUCH;
                amount=curve(t/(seat?2.5f:move==BASH?2.6f:3.4f))*curve((end-t)/6.3f);
                if(move==BASH)bash(p,hit);
                else thrust(p,hit,seat);
            }
            case LOOSE -> { archer(p,t,1); amount=curve((end-t)/5.4f); }
            case GUARD -> { parry(p,t); amount=curve(t/2.6f)*curve((end-t)/4.2f); }
            case STEP -> { slip(p,t,side); amount=curve(t/2.9f)*curve((end-t)/4.3f); }
            case STAGGER,RECOIL -> {
                boolean broken=move==STAGGER;
                stagger(p,t,broken);
                amount=curve(t/1.85f)*curve((end-t)/(broken?6.9f:6f));
            }
            case SIGNAL,DRILL -> {
                order(p,t,move==SIGNAL);
                amount=envelope(t,move);
            }
            default -> { p.from(ready,0); return; }
        }
        p.from(ready,amount);
    }

    private void cut(Frame p,float t,float window,int move) {
        boolean counter=move==RIPOSTE;
        float hand=move==CUT?1:-1, arc=counter?.74f:role==0?1.11f:1;
        float follow=counter?2.25f:2.85f;
        // The belt leads the shoulder, the sword trails it and the shield
        // opens clear of the returning edge. Turn stays on the short arc.
        float turn=sweep(t+.7f,window,follow,.51f*hand,-.18f,-.48f*hand)*arc;
        float step=sweep(t+1,window,follow,0,1,.79f);
        p.trunk(turn+.38f*aim+twist*.50f,
            -.055f+(.27f+.052f*drive)*step,hand*(-.096f+.17f*step),
            hand*(-.53f+.83f*step),.64f-1.78f*step);
        p.look(.082f*step,-.085f*turn,hand*(.042f-.084f*step));
        float high=counter?-1.08f:hand>0?-2.14f-lift:-1.36f-.55f*lift;
        float roll=counter?-.24f:hand>0?-.43f:-.12f;
        float point=pulse(t+window,window,window+follow);
        p.weapon(sweep(t,window,follow,high,-1.33f+sight*.57f,hand>0?-.83f:-1.25f),
            sweep(t,window,follow,hand>0?.85f:-.79f,-.215f,hand>0?-.76f:.82f)*arc+(.10f+.60f*point)*aim,
            sweep(t,window,follow,roll,.026f,hand>0?-.16f:.26f),
            sweep(t+.12f,window,follow,.14f,1.14f,.72f),
            sweep(t,window,follow,hand*.38f,-.025f,-hand*.37f));
        if(shield)p.offhand(counter?-.86f:-.64f,-.19f,-.34f,counter?.34f:.17f);
        else p.offhand(-.76f+.29f*step,.16f,-.26f-.25f*step,0);
        p.feet(.19f-.62f*step,-.32f+.64f*step,.17f,-.15f,.94f);
    }

    private void overhead(Frame p,float t,float window,boolean heavy) {
        float step=sweep(t+.65f,window,3.7f,0,1,.86f);
        float power=heavy?1:.77f;
        float bow=sweep(t+.6f,window,3.1f,-.12f,.30f,.36f);
        p.trunk((.22f-.46f*step)*power+.32f*aim,bow*power,
            -.115f+.16f*step,-.39f+.55f*step,.86f-(2.14f+.22f*drive)*step);
        p.look(sweep(t+.7f,window,2.8f,-.19f,.13f,.225f)*power,.035f,-.034f);
        // Keep the pommel beyond the temple in the high hold. The tip goes
        // past the hand on the recoil, instead of stopping flat at impact.
        p.weapon(sweep(t,window,3.25f,(heavy?-2.88f:-2.59f)-lift*.33f,
                -1.32f+sight*.53f,heavy?-.48f:-.67f),
            sweep(t,window,3.25f,.23f,-.19f,-.34f)+aim*.61f,
            sweep(t,window,3.25f,-.31f,.04f,.11f),
            sweep(t,window,3.25f,.39f,1.21f,heavy?1.06f:.84f),
            -.065f);
        p.offhand(-.96f+.50f*step,.05f-.33f*step,-.22f-.15f*step,.40f-.23f*step);
        p.feet(.31f-.84f*step,-.34f+.75f*step,.165f,-.19f,.98f);
    }

    private void thrust(Frame p,float t,boolean couch) {
        float forward=sweep(t+.48f,couch?2.65f:3.2f,2.5f,0,1,.79f);
        float reach=sweep(t,couch?2.55f:3.05f,2.2f,0,1,.84f);
        p.trunk(.22f-.64f*forward+aim*.35f,
            (couch?.17f:.012f)+(.23f+.046f*drive)*forward,-.061f,-.18f,.56f-1.85f*forward);
        p.look(.055f*forward,.058f,-.04f);
        float angle=lance?(couch?-.16f:-.51f)+(couch?.24f:.49f)*reach+sight*.64f:.23f+1.112f*reach;
        p.weapon((couch?-1.08f:-.74f)-(couch?.24f:.76f)*reach+.31f*sight,
            .065f-(lance?.24f:.33f)*reach+.73f*aim,.085f,angle,0);
        if(mounted)p.offhand(-1.09f,.29f,-.125f,0);
        else p.offhand(-.87f+.27f*reach,.19f-.4f*reach,-.21f,.39f-.21f*reach);
        p.feet(.16f-.66f*forward,-.34f+.67f*forward,.16f,-.18f,.96f);
    }

    /** A dismounted captain draws the shaft up against the ribs before a
     * quick second point. A shorter step keeps the spear off the ground. */
    private void jab(Frame p,float t) {
        float step=sweep(t+.55f,3.35f,2.55f,0,1,.76f);
        float reach=sweep(t,2.86f,2.45f,0,1,.72f);
        p.trunk(.31f-.53f*step+aim*.29f,.015f+.159f*step,.085f-.136f*step,
            .13f-.34f*step,.49f-1.1f*step);
        p.look(-.042f+.114f*step,.071f,-.063f);
        p.weapon(-.59f-.61f*reach+.20f*sight,.047f-.22f*reach+.54f*aim,
            .38f-.235f*reach,-.32f+.34f*reach+.53f*sight,0);
        p.offhand(-.87f-.19f*reach,.27f-.1f*reach,-.1f,.28f);
        p.feet(.16f-.43f*step,-.31f+.32f*step,.17f,-.19f,.91f);
    }

    private void bash(Frame p,float t) {
        float rush=sweep(t+.45f,2.9f,2,0,1,.72f);
        float fist=sweep(t,2.85f,2,0,1,.74f);
        p.trunk(-.14f+.62f*rush+aim*.38f,-.04f+.27f*rush,.08f,.44f*rush,.39f-1.46f*rush);
        p.look(.14f*rush,-.08f,.043f);
        // Archers shoulder an attacker with the empty hand, keeping their
        // bow to the outside. Only actual shield carriers turn a broad face.
        p.weapon(bow?-.56f:-1.06f,.33f,.19f,lance?-1.05f:0,.15f);
        p.offhand((shield?-.82f:-.53f)-(shield?.41f:.92f)*fist,.07f+.22f*fist+aim*.51f,-.11f,.48f+.52f*fist);
        p.feet(-.28f+.63f*rush,.21f-.69f*rush,.14f,-.14f,.95f);
    }

    private void parry(Frame p,float t) {
        float beat=pulse(t-1.8f,2.5f,6.6f);
        float peel=curve((t-4.2f)/3.4f);
        p.trunk((shield?.31f:-.28f)+aim*.38f-.16f*beat,.135f-.104f*beat,
            shield?.075f:-.056f,.23f,.43f*beat-.44f);
        p.look(.14f-.085f*beat,shield?-.08f:.056f,.06f);
        if(shield) {
            p.offhand(-1.22f+.12f*beat,.22f-.14f*peel+aim*.45f,-.12f,1-.26f*peel);
            p.weapon(-1.01f-lift-.14f*peel,.23f-.37f*peel,.19f,.17f,.10f);
        } else {
            p.weapon(-1.29f+.12f*beat,.51f*aim-.28f+.41f*peel,.17f,
                lance?-.77f:bow?0:.40f,lance?-.31f:-.69f+.42f*peel);
            p.offhand(-.89f,.24f,-.19f,0);
        }
        p.feet(.34f,-.39f,.16f,-.18f,.92f);
    }

    private void slip(Frame p,float t,int side) {
        float dir=side>0?-1:1;
        float cross=curve((t-1.7f)/4.2f);
        float out=pulse(t,3.1f,8.6f);
        p.trunk(-dir*(.49f-.29f*cross)+.24f*aim,.21f-.12f*cross,
            dir*(.22f-.084f*cross),dir*(.78f+.62f*cross),.29f);
        p.look(.082f,.092f*dir,.105f*dir);
        p.weapon(-.91f-lift*.44f,.13f,.21f,lance?-.86f:.22f,.095f);
        p.offhand(-.90f,.036f,-.18f,.64f);
        p.feet(dir*(.33f-.46f*cross),dir*(-.29f+.45f*cross),
            .16f+(dir<0?.30f*out:-.085f*cross),-.16f+(dir>0?-.30f*out:.085f*cross),.94f);
    }

    private void stagger(Frame p,float t,boolean broken) {
        float catchStep=curve((t-2.7f)/3.55f);
        float shock=broken?1:.69f;
        p.trunk((-.32f+.49f*catchStep)*shock,(-.31f+.57f*catchStep)*shock,
            (-.13f+.25f*catchStep)*shock,-.44f,shock*(1.44f-.45f*catchStep));
        p.look((-.32f+.59f*curve((t-3.3f)/3.65f))*shock,.14f,-.11f);
        if(broken) {
            p.weapon(-1.19f+.96f*catchStep,.26f,.50f-.34f*catchStep,
                lance?-.67f-.30f*catchStep:.08f,.13f);
            p.offhand(-1.08f+.91f*catchStep,-.25f,-.55f+.27f*catchStep,.24f-.21f*catchStep);
            p.feet(.46f-.65f*catchStep,-.30f+.75f*catchStep,.25f,-.25f,.96f);
        } else {
            // A checked blow comes back to guard. Only the broken stance
            // splays the arms, drops the shield and has to catch a second step.
            p.weapon(-1.22f+.34f*catchStep,.16f,.24f,lance?-.72f:.18f,.075f);
            p.offhand(-1.05f,.18f,-.13f,.78f);
            p.feet(.32f,-.28f,.19f,-.15f,.79f);
        }
    }

    private void archer(Frame p,float t,float draw) {
        float loose=curve(t/2.7f), kick=pulse(t,1.4f,3.9f);
        // Reach forward while nocking. Rotate into full draw over the
        // server's draw time and release the string with the off hand.
        p.trunk(-.31f-.22f*draw+.6f*aim+.14f*loose,.042f-.066f*kick,-.048f,0,.17f);
        p.look(-.038f,.012f,-.062f);
        p.weapon(-1.37f-.19f*draw+sight-.078f*kick+.14f*loose,-.17f+aim,.026f,0,0);
        p.offhand(-1.43f-.43f*draw+.39f*loose+sight*.6f,.90f-.22f*draw+.38f*loose+aim*.59f,-.10f-.28f*loose,0);
        p.feet(-.23f,.21f,.17f,-.15f,.85f);
    }

    private void order(Frame p,float t,boolean signal) {
        float send=curve((t-10)/6f);
        p.trunk(.15f-.41f*send,.052f+.072f*send,.05f,-.13f,-.23f);
        p.look(-.13f+.21f*send,.16f-.29f*send,.03f);
        if(lance) {
            p.weapon(-.51f,.075f,.16f,-1.25f,0);
            p.offhand(-2.49f+.89f*send,-.18f,.28f-.29f*send,0);
            if(face>=8&&face<24)marshal(p,t,send);
        } else {
            p.weapon(-2.39f-lift+(signal?1.09f:.65f)*send,.23f-.32f*send,
                -.35f+.29f*send,.24f+.74f*send,0);
            p.offhand(-.73f,.05f,-.17f,.36f);
        }
        p.feet(-.29f,.26f,.16f,-.16f,.89f);
    }

    /** The sixteen commanders issue orders with the free hand. Keep the
     * lance outside the horse's head. No changes to their civilian greetings. */
    private void marshal(Frame p,float t,float send) {
        float call=pulse(t-3,4,9), again=pulse(t-14,4.1f,10);
        switch(face) {
            case 8 -> { // Odric leads with his point.
                p.wrist+=.98f*send; p.rx-=.46f*send; p.lean+=.10f*send;
                p.offhand(-1.95f+.68f*send,-.15f,.06f,0);
            }
            case 9 -> p.offhand(-1.07f-.38f*send,.57f-.85f*send,-.06f,0);
            case 10 -> { p.glance=.49f-.87f*send; p.ly=-.24f-.79f*send; }
            case 11 -> { p.nod=.16f*again; p.offhand(-2.37f+.16f*send,-.13f,.14f,0); }
            case 12 -> { p.wrist=-1.43f; p.offhand(-1.64f,-.26f-.33f*send,-.12f,0); }
            case 13 -> p.offhand(-1.49f-.71f*(call+again),-.62f,.29f,0);
            case 14 -> { p.lx=-2.78f+1.68f*send; p.lean+=.13f*send; p.nod+=.14f*send; }
            case 15 -> { p.nod=.23f*call; p.offhand(-1.31f,.39f-.68f*send,-.05f,0); }
            case 16 -> { p.lx=-2.29f+1.02f*send; p.ly=-.38f; p.wrist=-1.36f; }
            case 17 -> { p.nod=-.31f+.29f*send; p.lx=-2.48f+.56f*send; p.ly=-.58f; }
            case 18 -> { p.offhand(-1.63f,-1.14f+.93f*send,.03f,0); p.turn-=.17f*(1-send); }
            case 19 -> { p.nod=.22f*call; p.offhand(-1.19f,.56f-.48f*send,-.04f,0); }
            case 20 -> { p.lx=-2.43f+.97f*send-.56f*again; p.wrist+=.57f*send; }
            case 21 -> { p.tilt=-.11f; p.offhand(-1.49f+.48f*again,-.17f,-.18f,0); }
            case 22 -> { p.turn-=.20f; p.offhand(-1.09f-.66f*send,-1.03f+.55f*send,-.21f,0); }
            case 23 -> { p.wrist+=.72f*send; p.lx=-2.72f+1.04f*send; p.ly=-.34f; }
        }
    }
}
