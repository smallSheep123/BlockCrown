package cn.blockcrown.client;

import cn.blockcrown.sim.Motion;
import static cn.blockcrown.sim.Motion.*;

/**
 * Small, additive bearings for the civilian rig. One scratch pose per renderer.
 * Right and left throughout refer to the wearer. Tools stay in the right hand.
 */
final class HouseMotion {
    float rx,ry,rz,lx,ly,lz;
    float right,left,nod,glance,tilt,lean,turn;
    float itemScale,itemYaw,itemPitch,itemRoll;

    private static float sin(float x){return (float)Math.sin(x);}
    private static float mix(float old,float goal,float t){return old+(goal-old)*t;}
    private static float pulse(float t,float begin,float peak,float end){
        return curve((t-begin)/(peak-begin))*curve((end-t)/(end-peak));
    }
    private void hand(float x,float y,float z,float weight){
        rx=mix(rx,x,weight);ry=mix(ry,y,weight);rz=mix(rz,z,weight);
    }
    private void free(float x,float y,float z,float weight){
        lx=mix(lx,x,weight);ly=mix(ly,y,weight);lz=mix(lz,z,weight);
    }

    void sample(int id,int dress,int action,float t,float age,float walk){
        boolean feast=dress==HousePattern.FEAST,home=dress==HousePattern.HOME;
        boolean tools=!feast&&!home&&id!=1;
        float steady=1-curve(walk*2.5f);
        float breath=sin(age*.078f+id*1.44f);
        float active=Motion.envelope(t,action);
        boolean greeting=action==GREET||action==WAVE;
        float greet=greeting?active:0;
        float listen=(action==COMFORT||action==PONDER)?active:0;
        float ease=steady*(1-listen);
        float mark=(age+id*31)%197;
        float idle=pulse(mark,61,87,112)*ease*(1-active);
        float nodBeat=pulse(t,2,9,19);
        float reply=pulse(t,10,19,31);
        float wave=sin(.33f*t),count=sin(t*.52f);

        // Reset every channel. In particular an arm pose cannot leak from a
        // speaker holding a sword to the next speaker with an empty hand.
        nod=.012f*breath*steady;glance=tilt=lean=turn=0;
        rx=-.13f+.014f*breath;ry=.07f;rz=.114f;
        lx=-.1f-.016f*breath;ly=-.05f;lz=-.112f;
        right=tools?.75f+.25f*steady:Math.max(.65f*ease,greet);
        left=Math.max(.68f*ease,greet);
        itemScale=1;itemYaw=itemPitch=itemRoll=0;
        float sign=id%2==0?1:-1;
        if(feast){
            // An unarmed, short inclination. Open the left hand slightly so
            // the stitched inner cuff and the plain ring can be seen.
            float bow=nodBeat*greet;
            nod+=.15f*bow;
            lean=.082f*bow;
            tilt=sign*.036f*(greet+idle);
            hand(-.62f-.22f*bow,-.28f,-.16f,ease);
            free(-.67f-.32f*reply,.19f,-.04f-.21f*reply,ease);
        }else if(home){
            nod+=.085f*(nodBeat*greet+idle);
            tilt=.066f*sign*(reply*greet+idle*.6f);
            hand(-.33f,-.12f,.08f,ease);
            free(-.42f,.18f,-.07f,ease);
        }
        // A domestic greeting is quieter but belongs to the same person.
        float say=greet*(feast?.36f:home?.67f:1);
        switch(id){
            case 0->{ // Check the page, pause the quill, indicate the entry.
                if(tools){
                    rx=-.63f+.04f*breath;ry=-.23f;rz=.057f;
                    hand(-.93f+.109f*sin(mark*.46f),-.39f,.048f,idle);
                    hand(-.89f-.24f*nodBeat,-.19f,.1f,say);
                    itemScale=.72f;itemYaw=.59f;itemRoll=-.31f;
                }
                free(-.83f-.14f*reply,.26f,-.05f,say);
                tilt-=.061f*say;
                nod+=.24f*idle+.126f*nodBeat*say;
                glance+=.115f*idle-.06f*reply*say;
            }
            case 1->{ // Balance into a buoyant, outside wave.
                hand(-.36f,.02f,-.16f,say);
                free(-2.13f-.22f*wave,-.33f,.47f+.17f*wave,say);
                tilt+=.105f*say;nod-=.103f*nodBeat*say;
                turn+=.155f*say;glance+=.24f*idle;
                lean+=.042f*reply*say;
            }
            case 2->{ // Keep the lantern clear of the skirt, nod before speaking.
                if(tools){
                    rx=-.51f+.039f*breath;ry=.27f;rz=.19f;
                    hand(-.96f-.057f*wave,.41f,.123f,say);
                    itemScale=1.03f;itemYaw=.12f;
                    itemPitch=-rx-.12f;
                }
                free(-.61f-.16f*reply,.4f,.07f,say);
                nod+=.168f*nodBeat*say+.102f*idle;
                tilt-=.065f*say;glance+=.101f*idle;
                turn-=.051f*say;
            }
            case 3->{ // A quick acknowledgement, sword low and to the outside.
                if(tools){
                    rx=-.24f;ry=.28f;rz=.16f;
                    itemScale=.94f;itemYaw=.41f;itemRoll=.37f;
                }
                free(-1.17f-.11f*nodBeat,.53f,.09f,say);
                nod+=.17f*say*pulse(t,3,7,13);
                glance-=.31f*idle;
                turn+=.086f*say;lean+=.066f*say;
            }
            case 4->{ // Offer the bowl. Count off portions with the other hand.
                if(tools){
                    rx=-.9f;ry=-.21f;rz=.044f;
                    hand(-1.11f-.15f*reply,-.14f,.018f,say);
                    itemScale=.87f;itemYaw=.29f;itemPitch=.12f;
                }
                free(-.82f-.19f*count,.27f,-.071f,say);
                nod+=.08f*say*(.5f+.5f*count)+.176f*idle;
                glance-=.111f*reply*say;
                lean+=.04f*say;
            }
            case 5->{ // Look between a paper and the listener. Tap twice.
                if(tools){
                    rx=-.64f;ry=-.17f;rz=.061f;
                    hand(-1.04f+.045f*count,-.19f,.072f,say);
                    itemScale=.76f;itemYaw=.53f;itemPitch=-.18f;
                }
                free(-.88f-.11f*count,.37f+.054f*count,-.04f,say);
                nod+=.193f*idle+.123f*say*(nodBeat+reply);
                tilt-=.071f*say;glance+=.16f*(say*nodBeat+idle);
            }
            case 6->{ // Brace the shovel and trace a level line with an empty hand.
                if(tools){
                    rx=-.33f;ry=.36f;rz=.18f;
                    itemScale=.96f;itemYaw=.42f;itemRoll=.41f;
                }
                free(-1.22f,.126f-.43f*reply,-.12f,say);
                glance-=.212f*say*reply;
                tilt+=.04f*say;nod+=.119f*idle;
                turn-=.146f*reply*say;
            }
            case 7->{ // A quick glance down the road. The horn stays by the hip.
                if(tools){
                    rx=-.37f;ry=.082f;rz=.16f;
                    hand(-.59f,.16f,.14f,say);
                    itemScale=.86f;itemYaw=.45f;itemRoll=-.3f;
                }
                free(-1.35f-.22f*wave,-.48f+.24f*reply,-.21f,say);
                nod-=.103f*reply*say;
                tilt+=.12f*say;
                glance+=.33f*idle-.18f*nodBeat*say;
                turn-=.131f*say;lean+=.075f*say;
            }
        }
        if(!greeting&&action!=CALM&&active>0){
            if(!tools)right*=1-active;
            left*=1-active;
        }
    }
}
