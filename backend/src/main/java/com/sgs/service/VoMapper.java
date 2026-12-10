package com.sgs.service;

import com.sgs.dto.CardVO;
import com.sgs.model.Card;
import com.sgs.model.CardType;

/** 实体 → 视图对象 */
public final class VoMapper {

    private VoMapper() {}

    public static CardVO toCardVO(Card c) {
        if (c == null) return null;
        CardVO vo = new CardVO();
        vo.setId(c.getId());
        vo.setSuit(c.getSuit().getSymbol());
        vo.setSuitCn(c.getSuit().getCn());
        vo.setRed(c.isRed());
        vo.setPoint(c.getPointLabel());
        vo.setLabel(c.getLabel());
        CardType t = c.getShowType();
        vo.setType(t.name());
        vo.setTypeCn(t.getCn());
        vo.setCategory(t.getCategory().name());
        vo.setCategoryCn(categoryCn(t.getCategory()));
        vo.setRange(t.getRange());
        vo.setDesc(descOf(t));
        vo.setHujia(c.isHujia());
        return vo;
    }

    private static String categoryCn(CardType.Category c) {
        return switch (c) {
            case BASIC -> "基本牌";
            case TRICK -> "锦囊牌";
            case DELAYED -> "延时锦囊";
            case WEAPON -> "武器";
            case ARMOR -> "防具";
            case PLUS_HORSE -> "坐骑(+1)";
            case MINUS_HORSE -> "坐骑(-1)";
            case TREASURE -> "宝物";
        };
    }

    private static String descOf(CardType t) {
        return switch (t) {
            case SHA -> "出牌阶段，对攻击范围内一名角色使用，造成 1 点伤害";
            case HUOSHA -> "火属性【杀】：造成 1 点火焰伤害；目标装备藤甲时伤害 +1";
            case LEISHA -> "雷属性【杀】：造成 1 点雷电伤害（黑色，会被仁王盾挡下）";
            case SHAN -> "响应杀或万箭齐发，抵消伤害";
            case TAO -> "出牌阶段回复 1 点体力；或濒死时救援";
            case JIU -> "出牌阶段对自己使用：本回合下一张【杀】伤害 +1（每回合限一次）；濒死时可对自己使用，回复 1 点体力";
            case JUEDOU -> "目标需打出杀，否则受到 1 点伤害";
            case GUOHE -> "弃置目标一张牌（手牌或装备）";
            case SHUNSHOU -> "获得距离 1 以内一名角色的一张牌";
            case WUZHONG -> "摸 2 张牌";
            case NANMAN -> "其他所有角色需打出杀，否则受到 1 点伤害";
            case WANJIAN -> "其他所有角色需打出闪，否则受到 1 点伤害";
            case TAOYUAN -> "所有角色回复 1 点体力";
            case WUGU -> "所有角色各摸 1 张牌";
            case HUOGONG -> "目标展示一张手牌，你可弃一张同花色手牌，对其造成 1 点火焰伤害";
            case TIEXUO -> "横置或重置 1-2 名角色（无距离限制）：横置的角色受到属性伤害时伤害在横置角色间传导；也可重铸（弃置后摸 1 张）";
            case JIEDA -> "对装备区有武器的一名其他角色使用：该角色需对你指定的另一名角色使用一张【杀】"
                    + "（目标需在其攻击范围内），否则将武器交给你";
            case WUXIE -> "任意角色在锦囊结算前打出，抵消该锦囊；也可抵消另一张无懈可击";
            case LEIBU -> "判定：非红桃则跳过出牌阶段";
            case SHANDIAN -> "判定：黑桃 2-9 则受到 3 点雷电伤害，否则传给下家";
            case DASHANDIAN -> "判定：只有黑桃 9 才命中，命中受到 8 点雷电伤害；未命中则传给下一名角色的判定区";
            case BINGLIANG -> "判定：非梅花则跳过摸牌阶段";
            case ZHUGENU -> "攻击范围 1，出杀无次数限制";
            case QINGGANG -> "攻击范围 2，你的杀无视目标防具（八卦阵无法判定）";
            case CIXIONG -> "攻击范围 2，杀异性目标时，目标需弃一张手牌，否则你摸一张";
            case QINGLONG -> "攻击范围 3，杀被闪避后可追加一张杀";
            case ZHANGBA -> "攻击范围 3，可将两张手牌当一张杀使用";
            case GUANSHI -> "攻击范围 3，杀被闪避后可弃 2 张牌强制命中";
            case FANGTIAN -> "攻击范围 4，用最后一张手牌当杀时可指定至多 3 个目标";
            case QILIN -> "攻击范围 5，杀造成伤害后可弃置目标一匹坐骑";
            case GUDINGDAO -> "攻击范围 2，锁定技：你使用【杀】造成伤害时，若目标没有手牌，此伤害 +1";
            case ZHUQUE -> "攻击范围 4，你可以将一张普通【杀】当火【杀】使用或打出";
            case BAGUA -> "需要出闪时判定，红色视为打出一张闪";
            case RENWANG -> "锁定技：黑色的【杀】对你无效";
            case TENGJIA -> "锁定技：【南蛮入侵】【万箭齐发】【普通杀】对你无效；受到火焰伤害时 +1";
            case BAIYINSHIZI -> "锁定技：你受到的单次伤害最多为 1 点（多余伤害被防止）；"
                    + "当你失去装备区里的白银狮子时，回复 1 点体力";
            case CHITU, DAYUAN, ZIXING -> "计算与其他角色的距离时 -1";
            case DELU, JUEYING, ZHUAHUANG -> "其他角色计算与你的距离时 +1";
            case MUNIU -> "宝物：出牌阶段限一次，可将一张手牌扣在本牌下当作「粮」（每人至多 5 张），"
                    + "也可以直接把整张【木牛流马】连同其下所有粮一起交给一名宝物栏为空的其他角色；"
                    + "粮能像手牌一样使用或打出，但不计入手牌数、不参与弃牌阶段；"
                    + "本牌离开装备区时其下的粮进入弃牌堆";
        };
    }
}