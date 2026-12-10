package com.sgs.model;

/**
 * 牌型。range 仅武器有效（攻击范围），horse 仅坐骑有效（距离修正）
 */
public enum CardType {
    // ---------- 基本牌 ----------
    SHA("杀", Category.BASIC, 0, 0),
    HUOSHA("火杀", Category.BASIC, 0, 0),
    LEISHA("雷杀", Category.BASIC, 0, 0),
    SHAN("闪", Category.BASIC, 0, 0),
    TAO("桃", Category.BASIC, 0, 0),
    JIU("酒", Category.BASIC, 0, 0),

    // ---------- 锦囊 ----------
    JUEDOU("决斗", Category.TRICK, 0, 0),
    GUOHE("过河拆桥", Category.TRICK, 0, 0),
    SHUNSHOU("顺手牵羊", Category.TRICK, 0, 0),
    WUZHONG("无中生有", Category.TRICK, 0, 0),
    NANMAN("南蛮入侵", Category.TRICK, 0, 0),
    WANJIAN("万箭齐发", Category.TRICK, 0, 0),
    TAOYUAN("桃园结义", Category.TRICK, 0, 0),
    WUGU("五谷丰登", Category.TRICK, 0, 0),
    HUOGONG("火攻", Category.TRICK, 0, 0),
    TIEXUO("铁索连环", Category.TRICK, 0, 0),
    JIEDA("借刀杀人", Category.TRICK, 0, 0),
    WUXIE("无懈可击", Category.TRICK, 0, 0),

    // ---------- 延时锦囊 ----------
    LEIBU("乐不思蜀", Category.DELAYED, 0, 0),
    SHANDIAN("闪电", Category.DELAYED, 0, 0),
    /** 自建牌：伤害 8 点（闪电的 3 点），但判定只认黑桃 9，命中概率远低于闪电 */
    DASHANDIAN("大闪电", Category.DELAYED, 0, 0),
    BINGLIANG("兵粮寸断", Category.DELAYED, 0, 0),

    // ---------- 武器 ----------
    ZHUGENU("诸葛连弩", Category.WEAPON, 1, 0),
    QINGGANG("青釭剑", Category.WEAPON, 2, 0),
    CIXIONG("雌雄双股剑", Category.WEAPON, 2, 0),
    QINGLONG("青龙偃月刀", Category.WEAPON, 3, 0),
    ZHANGBA("丈八蛇矛", Category.WEAPON, 3, 0),
    GUANSHI("贯石斧", Category.WEAPON, 3, 0),
    FANGTIAN("方天画戟", Category.WEAPON, 4, 0),
    QILIN("麒麟弓", Category.WEAPON, 5, 0),
    GUDINGDAO("古锭刀", Category.WEAPON, 2, 0),
    ZHUQUE("朱雀羽扇", Category.WEAPON, 4, 0),

    // ---------- 防具 ----------
    BAGUA("八卦阵", Category.ARMOR, 0, 0),
    RENWANG("仁王盾", Category.ARMOR, 0, 0),
    TENGJIA("藤甲", Category.ARMOR, 0, 0),
    BAIYINSHIZI("白银狮子", Category.ARMOR, 0, 0),

    // ---------- 坐骑 ----------
    CHITU("赤兔", Category.MINUS_HORSE, 0, -1),
    DAYUAN("大宛", Category.MINUS_HORSE, 0, -1),
    ZIXING("紫骍", Category.MINUS_HORSE, 0, -1),
    DELU("的卢", Category.PLUS_HORSE, 0, 1),
    JUEYING("绝影", Category.PLUS_HORSE, 0, 1),
    ZHUAHUANG("爪黄飞电", Category.PLUS_HORSE, 0, 1),

    // ---------- 宝物 ----------
    /** 势备篇：宝物栏，可把牌扣置其下当作「粮」，粮能像手牌一样使用或打出 */
    MUNIU("木牛流马", Category.TREASURE, 0, 0);

    public enum Category { BASIC, TRICK, DELAYED, WEAPON, ARMOR, PLUS_HORSE, MINUS_HORSE, TREASURE }

    private final String cn;
    private final Category category;
    private final int range;
    private final int horse;

    CardType(String cn, Category category, int range, int horse) {
        this.cn = cn;
        this.category = category;
        this.range = range;
        this.horse = horse;
    }

    public String getCn() { return cn; }
    public Category getCategory() { return category; }
    public int getRange() { return range; }
    public int getHorse() { return horse; }

    public boolean isBasic() { return category == Category.BASIC; }
    public boolean isTrick() { return category == Category.TRICK; }
    public boolean isDelayed() { return category == Category.DELAYED; }
    public boolean isWeapon() { return category == Category.WEAPON; }
    public boolean isArmor() { return category == Category.ARMOR; }
    public boolean isHorse() {
        return category == Category.PLUS_HORSE || category == Category.MINUS_HORSE;
    }
    public boolean isTreasure() { return category == Category.TREASURE; }
    public boolean isEquipment() { return isWeapon() || isArmor() || isHorse() || isTreasure(); }

    /** 延时锦囊：进入判定区，轮到目标回合的判定阶段才结算 */
    public boolean isDelayedTrick() {
        return this == LEIBU || this == SHANDIAN || this == DASHANDIAN || this == BINGLIANG;
    }

    /** 自己判定的延时锦囊（放在使用者自己的判定区，不命中等下一名角色判定） */
    public boolean isSelfDelayed() { return this == SHANDIAN || this == DASHANDIAN; }

    /** 杀类：普通杀、火杀、雷杀（都能被闪抵消，也都吃杀的加成与限制） */
    public boolean isSha() {
        return this == SHA || this == HUOSHA || this == LEISHA;
    }

    /** 火属性（火杀） */
    public boolean isFire() { return this == HUOSHA; }

    /** 雷属性（雷杀） */
    public boolean isThunder() { return this == LEISHA; }

    /** 属性伤害名：火 / 雷；普通牌返回 null */
    public String elementCn() {
        if (isFire()) return "火";
        if (isThunder()) return "雷";
        return null;
    }
}