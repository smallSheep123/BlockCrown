package cn.blockcrown.sim;

/** 《落地复核与补稿》 §三. Supplement only; LandingWords remains the
 * source for the original replies retained in older ledgers. */
final class OarReplies {
    private OarReplies(){}
    static final String ADVANCE_YARD="“你替他还？行，这笔我记账上。瑞夫，把桨放回去，明天照常来上工。”";
    static final String ADVANCE_FLEET="“你替他还？行，这笔我记账上。瑞夫，把桨放回去，先跟我走。”";
    static final String PAID="“对，你那份我还收着呢。瑞夫，过来数清楚。我就一只眼，要是有差，你当场吭声。”";
    static final String FLEET_NOTE="瑞夫：“我如今跟着船队走，没个准地方。拿着，我写了个条子。去风帆港找修船的，他从前跟我坐一条凳子划桨。”";
    static final String CLOSED="风帆港暂时封闭，条子仍然有效";

    static final String WORK_AWAY="“瑞夫跟着船队走，天天嫌新来的划不齐。他自己那支桨，谁也不让碰。”";
    static final String WORK_BURNED="“船坞烧成那样，瑞夫倒在灰堆里挑了一桶没弯的铁钉。他说等有了木头还能用，谁劝也不听。”";
    static final String TRIAL_AWAY="“瑞夫在给车队卸石头。我去看过一回，他没理我。”";
    static final String OWN_PORT="“听说瑞夫押在你自己的港上？他左手腕有旧伤，干不了搬石头的重活。人既在你那儿，怎么安排由你，我只提这一句。”";
    static final String ESCAPED="“听船工说，你抓着瑞夫了，夜里又叫他跑了？船上的绳结都是他教的，拿绳子哪捆得住他。他没再回双桅镇来，这事儿也就这样了。”";

    static final String[] AWAY_FROM_YARD={
        "“瑞夫回父亲船队上了！我小时候打绳结，就是他教的。他说我现在打得还是难看。”",
        "“我托人给瑞夫捎了条熏鱼。捎信的说他吃了，没说话，鱼骨头倒是摆得挺齐。”",
        "“瑞夫的事我听说了。我小时候打的第一个绳结还是他教的。我父亲不许我们再提他，你也别在他跟前说吧。”",
        "“母亲信里说，海崖村来了个人，拖着条小艇，见谁都问有没有活干，还老吹口哨。准是瑞夫，他就会那一个调子。”"
    };
    static final String BELL_PORT="“瑞夫押在你港上，是吧？他教过我打绳结。他冬天手疼，你叫人给他找双手套。”";
    static final String BELL_ESCAPED="“瑞夫从你那儿跑了？他要是不想让人捆住，谁也捆不住。我那点本事，他只教了一半。”";
    static final String BELL_BURNED="“瑞夫没走，在给人搭棚子。条子的事他说了，你别去找修船的，人家不认了。”";

    // 《三方军议海上裁定》 §三.5–6.
    static final String ACCOUNT="莫德：“双桅镇的账，我回头跟你算。先说他。”";
    static final String DENIED="瑞夫：“我本来要给你写个条子，去风帆港修船不收钱。可修船匠的母亲就住在双桅镇，你如今去提我的名字，他也不会认的。”";
    static final String NO_CREDIT="修船匠：“你就是烧双桅镇那个？修船照价，先给钱。”";
    static final String BELL_DENIED="“瑞夫没走，在给人搭棚子。他说你要修船就照价给钱，别提他的名字。”";
    static final String PAID_REPAIR="在风帆港修船需照价付费";
    static final String CROWN_TRIAL="威望增加 2 点，体恤减少 1 点";
}
