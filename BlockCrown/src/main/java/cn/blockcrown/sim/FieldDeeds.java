package cn.blockcrown.sim;

import static cn.blockcrown.sim.Dominion.*;

/** A field-only witness, constructed at settlement. Defender IDs are lord
 * indexes, never ephemeral Minecraft entity IDs. No client sends this data. */
public record FieldDeeds(int checks,int answers,int lances,int cover,int savedLord,int foughtLord) {
    public FieldDeeds {
        checks=Math.max(0,checks);
        answers=Math.min(checks,Math.max(0,answers));
        lances=Math.max(0,lances);
        cover=Math.max(0,cover);
    }
    // The lord speaks about the exchange they saw, on foot or in the saddle.
    // Their old stories in Audience.ADVICE supply the personal detail.
    private record Words(String rescue,String rival){}
    private static final Words[] WORDS={
        new Words("你替我截住那刀的时候，我还在扭头找旗手呢。下回过桥，你跟我走最前头。","我带头冲阵冲了半辈子，没几个人能打中我。你那一下，差点把旗杆从我手里震掉。"),
        new Words("回来点名，我把你的名字也写上了，写在头一行。那一刀本来是冲我来的。","那天你打中我，我疼得直想蹲下。可底下人都看着，我只好扯着嗓子接着喊。"),
        new Words("码头上的账我能赖就赖，这一笔不赖。你替我挡了刀，我欠你一条命。","你打过来那一下，我下意识先护住了眼罩。真叫人见笑了，这事可别到处传。"),
        new Words("当时乱成一片，可你跑过来那几步我听见了。再晚两步，我就没了。","你动手以前，脚步会重一下。我记住了，下回闭着眼也能听出是你。"),
        new Words("戴着这顶冠，我连头都低不利索。上回那一刀要不是你拦着，我躲不开。","旁人上来都盯着我的鹿角看，就你去看我哪边没护住。那一下打得真准。"),
        new Words("我打了一辈子猎，那天倒差点叫人猎了去。多亏有你，不然我又得添一道疤。","上回我光顾着追前头的人，没瞧见你。挨了那一下我才回头，已经晚了。"),
        new Words("你截那一刀，震得我耳朵嗡嗡响，到现在听人说话还像隔着门。总之，谢了。","你在我甲上敲的那一下，震得我耳朵嗡嗡直响，甲上到现在还留着印子。"),
        new Words("你替我挡的那一刀，分量抵得上我这面金狮旗。这份情，我记下了。","你那一下正打在甲上的金狮鼻子上，印子怎么敲也敲不平了，倒算你留下的记号。"),
        new Words("往后山上哪堆火灭了，我头一个派你去救人。别推辞，你救过我，我信得过你。","我那天光顾着看远处的烽火，没留神你已经到跟前了。挨了一下，如今我先看近处。"),
        new Words("我老跟人夸口，说认得星星就丢不了命。那天刀都到头顶了，我也没看见。幸好你在。","星星我全算对了，就是没算到你什么时候动手。肩膀现在还疼。"),
        new Words("上回那一刀，我还当自己完了。你伸手拦下来，跟落水时有人扔来一根绳子差不多。我可抓得牢牢的。","你手劲真大。我顶着风收过多少回帆，手也没麻成那样。"),
        new Words("功簿上把你的名字写错了一笔，我让人重抄了。替我挡刀的人，名字怎么能写错？","挨了你那一下，我签名手直抖。书记只好替我按着纸，还偷偷笑我。"),
        new Words("那天打完仗，营里头一碗水该先给你，你替我挡了刀。结果他们端给了我，我也真喝了。对不住。","上回挨了你的打，我一口气灌了两碗水，嘴里还是一股铁味。"),
        new Words("你替我挡刀的事，营里都传开了。几个小的抢着演你，没人肯演我。","你打中我的那一招，我比划了半天，还是没弄明白你怎么出的手。"),
        new Words("平常出了事，我吹声哨就有人过来。那天哨子还没摸到，刀先到了。亏得你在旁边。","你那一下太快了。我哨子都叼在嘴里了，愣是没来得及吹。"),
        new Words("刀落下来那会儿，我就想着家里那棵老栎树，怕是看不着了。亏得有你。等回去了，我带你看看它。","你那一下打得真狠。我坐在地上缓了半天，才挣扎着爬起来。")
    };
    public static String rescue(int id){return WORDS[id].rescue;}
    public static String rival(int id){return WORDS[id].rival;}
    int recognition(Career life,boolean won){
        return won&&life.realm>=0&&life.realm<CROWN&&life.rank>0&&cover>0?1:0;
    }
    /** Only the two commanders who were present can remember a specific clash.
     * Let the ordinary audience system settle victory and service first. */
    String record(Campaign c,Campaign.Party opponent,boolean won,int chief){
        return record(c,opponent,won,chief,0);
    }
    String record(Campaign c,Campaign.Party opponent,boolean won,int chief,int kills){
        var life=c.career;
        // A victorious battle already credits the score with the award.
        // In a defeat only witnessed, personal kills reach the service roll.
        if(!won)life.creditKills(kills);
        life.parries+=checks;life.replies+=answers;life.lanceHits+=lances;life.covered+=cover;
        if(foughtLord>=0&&foughtLord==opponent.hero&&opponent.kind==NOBLE&&foughtLord<LORDS.length){
            c.audience.remember(foughtLord,0,rival(foughtLord));
        }
        boolean commander=cover>0&&savedLord>=0&&savedLord==chief&&chief<LORDS.length&&chief!=opponent.hero;
        if(commander)c.audience.remember(chief,1,rescue(chief));
        if(checks+cover+lances==0)return "";
        StringBuilder text=new StringBuilder();
        if(cover>0){
            if(!commander)text.append("替同袍截刀 ").append(cover).append(" 次");
            else text.append("替").append(LORDS[chief]).append("截住一刀");
            text.append(recognition(life,won)>0?"，获一分护援军功。":"。");
        }
        if(answers>0)text.append("架开后还击 ").append(answers).append(" 次。");
        else if(checks>0)text.append("架开来刀 ").append(checks).append(" 次。");
        if(lances>0)text.append("骑枪命中 ").append(lances).append(" 次。");
        return text.toString();
    }
}
