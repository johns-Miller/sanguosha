package com.sgs.model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 武将资料：给前端「详情」悬浮用的武将称号。
 */
public final class GeneralInfo {

    private GeneralInfo() {}

    /** 与 GameEngine.SHEN_ZHAOYUN 保持一致（model 不反向依赖 engine） */
    public static final String SHEN_ZHAOYUN_NAME = "神·赵云";

    private static final Map<String, String> TITLE = new LinkedHashMap<>();

    /** 标准版体力上限（3 血武将单独列出，其余 4 血；神·赵云 1 血；主公 +1 由引擎加） */
    private static final Map<String, Integer> HP = new LinkedHashMap<>();

    static {
        putTitle("乱世的枭雄", "刘备");
        putTitle("美髯公", "关羽");
        putTitle("万夫不当", "张飞");
        putTitle("少年将军", "赵云");
        putTitle("一骑当千", "马超");
        putTitle("归隐的杰女", "黄月英");
        putTitle("迟暮的丞相", "诸葛亮");
        putTitle("年轻的贤君", "孙权");
        putTitle("矜持之花", "大乔");
        putTitle("矫情之花", "小乔");
        putTitle("弓腰姬", "孙尚香");
        putTitle("绝世的舞姬", "貂蝉");
        putTitle("薄幸的美人", "甄姬");
        putTitle("轻身为国", "黄盖");
        putTitle("锦帆游侠", "甘宁");
        putTitle("白衣渡江", "吕蒙");
        putTitle("嗜血的独狼", "魏延");
        putTitle("魏武帝", "曹操");
        putTitle("狼顾之鬼", "司马懿");
        putTitle("独眼的罗刹", "夏侯惇");
        putTitle("疾行千里", "夏侯渊");
        putTitle("铁壁将军", "曹仁");
        putTitle("神医", "华佗");
        putTitle("早终的先知", "郭嘉");
        putTitle("虎痴", "许褚", "许诸");
        putTitle("野性的女王", "祝融");
        putTitle("前将军", "张辽");
        putTitle("儒生雄才", "陆逊");
        putTitle("大都督", "周瑜");
        putTitle("天公将军", "张角");
        putTitle("太平道人", "于吉");
        putTitle("王佐之才", "荀彧");
        putTitle("凤雏", "庞统");
        putTitle("笃烈之士", "太史慈");
        putTitle("幼麟", "姜维");
        putTitle("无为的君主", "刘禅");
        putTitle("江东的小霸王", "孙策");
        putTitle("虎狼兄弟", "颜良文丑", "颜良&文丑");
        putTitle("魔王", "董卓");
        putTitle("仲谋之辅", "鲁肃");
        putTitle("巧变无方", "张郃");
        putTitle("矫然的壮士", "邓艾");
        putTitle("勇气陵云", "势邓艾");
        putTitle("经天纬地", "张昭张纮", "张昭&张纮");
        putTitle("迷之仙人", "左慈");
        putTitle("断头将军", "严颜");
        putTitle("天公将军", "神·张角");
        putTitle("贞烈", "族荀采");
        putTitle("钟氏之女", "族钟琰");
        putTitle("神君", "族荀淑");
        putTitle("王氏之杰", "族王淩");
        putTitle("高贵的名门", "袁绍");
        putTitle("周亚夫之风", "徐晃");
        putTitle("霸业的继承者", "曹丕");
        putTitle("江东的猛虎", "孙坚");
        putTitle("南蛮之王", "孟获");
        putTitle("抬榇之悟", "庞德");
        putTitle("算无遗策", "贾诩");
        putTitle("胡笳余音", "乐·蔡文姬", "乐蔡文姬");
        putTitle("武的化身", "吕布");
        putTitle("老当益壮", "黄忠");
        putTitle("飞扬跋扈", "华雄");
        putTitle("雄踞益州", "刘焉");
        // ---- 界·徐盛 / 裴秀 ----
        putTitle("江东的铁壁", "界·徐盛", "界徐盛");
        putTitle("晋图开秘", "裴秀");
        // ---- 妖·周泰 / 周泰 / 典韦 ----
        putTitle("不悔的亡魂", "妖·周泰", "妖周泰");
        putTitle("历战之躯", "周泰");
        putTitle("古之恶来", "典韦");
        // ---- 张绣 / 界·魏延 ----
        putTitle("北地枪王", "张绣");
        putTitle("嗜血的独狼", "界·魏延", "界魏延");
        // ---- 卧龙诸葛 / 神·姜维 / 武·陆逊 ----
        putTitle("卧龙", "卧龙诸葛", "卧龙·诸葛亮");
        putTitle("天水麒麟儿", "神·姜维", "神姜维");
        putTitle("儒生雄才", "武·陆逊", "武陆逊");

        // 现有神将；同时兼容资料中不带间隔号的写法。
        putTitle("鬼神再临", "神·关羽", "神关羽");
        putTitle("赤壁的妖术师", "神·诸葛亮", "神诸葛亮");
        putTitle("神威如龙", SHEN_ZHAOYUN_NAME, "神赵云");
        putTitle("医道圣手", "神·华佗", "神华佗");

        // 用户提供的其他神将称号，便于后续加入同名武将时直接复用。
        putTitle("圣光之国士", "神吕蒙", "神·吕蒙");
        putTitle("赤壁的火神", "神周瑜", "神·周瑜");
        putTitle("超世之英杰", "神曹操", "神·曹操");
        putTitle("修罗之道", "神吕布", "神·吕布");
        putTitle("晋国之祖", "神司马懿", "神·司马懿");

        // 标准包：这些武将是 3 点体力，其余武将 4 点
        HP.put("诸葛亮", 3);
        HP.put("司马懿", 3);
        HP.put("黄月英", 3);
        HP.put("大乔", 3);
        HP.put("小乔", 3);
        HP.put("孙尚香", 3);
        HP.put("貂蝉", 3);
        HP.put("甄姬", 3);
        HP.put("神·诸葛亮", 3);
        HP.put("神·吕蒙", 3);
        // 神·赵云：绝境让自己始终满手牌，代价是只有 1 点体力（主公 +1 后 2 点）
        HP.put(SHEN_ZHAOYUN_NAME, 1);
        HP.put("神·关羽", 5);
        HP.put("华佗", 3);
        HP.put("郭嘉", 3);
        HP.put("乐·蔡文姬", 3);
        HP.put("祝融", 3);
        HP.put("陆逊", 3);
        HP.put("周瑜", 3);
        HP.put("张角", 3);
        // 孙权为标准 4 点体力（主公 +1 由引擎加）
        HP.put("孙权", 4);
        // 神·华佗 3 点体力；华雄 6 点体力；吕布、黄忠为标准 4 点体力
        HP.put("神·华佗", 3);
        HP.put("华雄", 6);
        HP.put("刘焉", 3);
        // ---- 新增武将 ----
        HP.put("卧龙诸葛", 3);
        HP.put("神·姜维", 4);
        HP.put("武·陆逊", 3);
        // 界·徐盛 4 点体力；裴秀 3 点体力
        HP.put("裴秀", 3);
        // 妖·周泰 3 点体力；周泰 3 点体力；典韦 4 点体力
        HP.put("妖·周泰", 3);
        HP.put("周泰", 3);
        HP.put("典韦", 4);
        HP.put("张绣", 4);
        HP.put("界·魏延", 4);
        HP.put("于吉", 3);
        HP.put("荀彧", 3);
        HP.put("庞统", 3);
        HP.put("太史慈", 4);
        HP.put("姜维", 4);
        HP.put("刘禅", 3);
        HP.put("孙策", 4);
        HP.put("颜良文丑", 4);
        HP.put("董卓", 8);
        HP.put("鲁肃", 3);
        HP.put("张郃", 4);
        HP.put("邓艾", 4);
        HP.put("势邓艾", 4);
        HP.put("张昭张纮", 3);
        HP.put("左慈", 3);
        HP.put("严颜", 4);
        HP.put("神·张角", 4);
        HP.put("族荀采", 3);
        HP.put("族钟琰", 3);
        HP.put("族荀淑", 3);
        HP.put("族王淩", 4);
        HP.put("袁绍", 4);
        HP.put("徐晃", 4);
        HP.put("曹丕", 3);
        // 孙坚 / 孟获 / 庞德 4 点体力；贾诩 3 点体力
        HP.put("孙坚", 4);
        HP.put("孟获", 4);
        HP.put("庞德", 4);
        HP.put("贾诩", 3);
    }

    /** 武将势力：魏 / 蜀 / 吴 / 群 / 神（与官网一致；神将一律为「神」，乐·蔡文姬为「群」） */
    private static final Map<String, String> KINGDOM = new LinkedHashMap<>();

    static {
        // 蜀
        for (String n : new String[]{"刘备", "关羽", "张飞", "赵云", "马超", "黄月英", "诸葛亮",
                "魏延", "界·魏延", "界魏延", "祝融", "黄忠", "卧龙诸葛", "卧龙·诸葛亮", "庞统", "孟获",
                "姜维", "刘禅"}) {
            KINGDOM.put(n, "蜀");
        }
        // 魏
        for (String n : new String[]{"曹操", "司马懿", "夏侯惇", "夏侯渊", "许褚", "郭嘉", "甄姬", "张辽", "曹仁", "荀彧",
                "徐晃", "曹丕", "张郃", "邓艾", "势邓艾"}) {
            KINGDOM.put(n, "魏");
        }
        // 吴
        for (String n : new String[]{"孙权", "黄盖", "甘宁", "吕蒙", "大乔", "小乔", "孙尚香",
                "陆逊", "周瑜", "武·陆逊", "武陆逊", "界·徐盛", "界徐盛", "太史慈", "孙坚", "鲁肃", "孙策", "张昭张纮", "张昭&张纮"}) {
            KINGDOM.put(n, "吴");
        }
        // 群
        for (String n : new String[]{"华佗", "貂蝉", "张角", "乐·蔡文姬", "乐蔡文姬",
                "吕布", "华雄", "刘焉", "裴秀", "张绣", "于吉", "颜良文丑", "颜良&文丑", "董卓", "袁绍",
                "庞德", "贾诩", "左慈"}) {
            KINGDOM.put(n, "群");
        }
        // 神将
        for (String n : new String[]{"神·张角", "神张角", "神·关羽", "神关羽", "神·诸葛亮", "神诸葛亮",
                SHEN_ZHAOYUN_NAME, "神赵云", "神·吕蒙", "神吕蒙", "神·华佗", "神华佗",
                "神·姜维", "神姜维"}) {
            KINGDOM.put(n, "神");
        }
        // 妖
        for (String n : new String[]{"妖·周泰", "妖周泰"}) {
            KINGDOM.put(n, "妖");
        }
        // 吴（续） / 魏（续）
        KINGDOM.put("周泰", "吴");
        KINGDOM.put("典韦", "魏");
        KINGDOM.put("严颜", "蜀");
        KINGDOM.put("族荀采", "群");
        KINGDOM.put("族钟琰", "群");
        KINGDOM.put("族荀淑", "群");
        KINGDOM.put("族王淩", "群");
    }

    /** 武将势力；未知武将返回空串 */
    public static String kingdomOf(String general) {
        return general == null ? "" : KINGDOM.getOrDefault(general, "");
    }

    /** 角色当前势力：左慈亮出化身牌后，势力视为与化身牌相同 */
    public static String kingdomOf(Player p) {
        if (p == null) return "";
        if (p.hasSkill(Skill.HUASHEN) && p.getHuashenRevealed() != null) {
            return kingdomOf(p.getHuashenRevealed());
        }
        return kingdomOf(p.getGeneral());
    }

    /** 武将基础体力上限（不含主公 +1） */
    public static int baseHp(String general) {
        return general == null ? 4 : HP.getOrDefault(general, 4);
    }

    /** 宗族：目前用于【蹈节】的同族判定 */
    public static String clanOf(String general) {
        if (general == null) return "";
        // 「族」武将按姓氏归族：族钟琰→钟氏、族荀采 / 族荀淑→荀氏、族王淩→王氏
        if (general.startsWith("族") && general.length() > 1) {
            return general.substring(1, 2) + "氏";
        }
        if (general.contains("荀")) return "荀氏";
        return "";
    }

    /** 武将称号 */
    public static String titleOf(String general) {
        return general == null ? "" : TITLE.getOrDefault(general, "");
    }

    /**
     * 兼容前端及 DTO 原有的 generalDesc 字段；内容已统一为武将称号。
     */
    public static String descOf(String general) {
        return titleOf(general);
    }

    private static void putTitle(String title, String... names) {
        for (String name : names) {
            TITLE.put(name, title);
        }
    }
}
