package com.sgs.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class Player {
    private int seat;
    /** 前端生成的标识，用来认人（同一浏览器多标签也能区分） */
    private String playerId;
    /** 账号 id（仅登录玩家有；斗地主结算欢乐豆用） */
    private Long userId;
    private String name;
    private Role role;
    private String general;
    /** 开局候选武将（随机 2 个，全局限不重复） */
    private List<String> candidates = new ArrayList<>();
    /** 重随前的那一批候选：整组重随一次后，上一批仍然可以选 */
    private List<String> candidatesOld = new ArrayList<>();
    /** 剩余重随次数：开局每人 1 次，自由模式不给 */
    private int rerollLeft;
    /** 是否已完成选将 */
    private boolean generalPicked = false;
    /** M 男 / F 女，用于雌雄双股剑 */
    private String gender = "M";
    /** 武将技能（神·赵云有两个；此处为主技能，供前端技能按钮使用） */
    private Skill skill;
    /** 武将的全部技能，按展示顺序 */
    private List<Skill> skills = new ArrayList<>();
    /** 主动技本回合是否已发动 */
    private boolean skillUsed = false;

    /** 神·诸葛亮：置于武将牌旁的【星】（背面朝上，不计入手牌） */
    private List<Card> stars = new ArrayList<>();
    /** 神·关羽：梦魇标记数量（由受到伤害的来源获得） */
    private int nightmareMarks = 0;
    /** 郭嘉【遗计】：待结算的受伤点数（每 1 点开一次牌堆顶两张） */
    private int yijiPending = 0;
    /** 祝融【烈刃】：造成【杀】伤害后待拼点的目标座位队列 */
    private List<Integer> lierenQueue = new ArrayList<>();
    /** 夏侯惇【刚烈】：待询问的伤害来源座位（伤害结算中先排队，等结算完再问） */
    private List<Integer> ganglieQueue = new ArrayList<>();
    /**
     * 乐·蔡文姬【悲愤】：上一次结算时手里「胡笳」的 id 快照，
     * 用来发现「失去胡笳」并触发补偿。
     */
    private List<Integer> hujiaSeen = new ArrayList<>();
    /** 陆逊【连营】：刚刚失去最后一张手牌（由手牌列表移除时打标，结算时消费） */
    private boolean handEmptied = false;

    /** 张角【黄天】：本回合是否已把【闪】/【闪电】交给张角 */
    private boolean huangtianUsed = false;
    /** 陆逊【连营】：待询问的「失去最后的手牌」次数 */
    private int lianyingPending = 0;
    /** 神·诸葛亮【狂风】：受到的火焰伤害额外 +1，直到其下回合开始 */
    private int fireDamageBonus = 0;
    /** 狂风效果来源座位，-1 表示无 */
    private int fireBonusOwnerSeat = -1;
    /** 神·诸葛亮【大雾】：受到的非雷电伤害被防止，直到其下回合开始 */
    private boolean nonThunderImmune = false;
    /** 大雾效果来源座位，-1 表示无 */
    private int fogOwnerSeat = -1;
    /** 本回合结束阶段是否已发动过狂风 / 大雾 */
    private boolean kuangfengUsed = false;
    private boolean dawuUsed = false;

    /**
     * 神·华佗【滤心】：挂起的体力变化。+1 = 下次发动技能时回复 1 点体力，
     * -1 = 下次发动技能时失去 1 点体力，null = 没有挂起效果。
     */
    private Integer lvxinHpDelta = null;

    private int hp;
    private int maxHp;

    /** 手牌；用 Hand 子类监听「手牌被清空」以驱动陆逊【连营】 */
    private List<Card> hand = new Hand(this);
    private Card weapon;
    private Card armor;
    private Card plusHorse;
    private Card minusHorse;
    /** 判定区：乐不思蜀 / 兵粮寸断 / 闪电 / 大闪电 */
    private List<Card> judges = new ArrayList<>();
    /** 宝物栏：目前只有【木牛流马】 */
    private Card treasure;
    /**
     * 扣置在宝物栏下的「粮」：不算手牌（不进手牌数、不参与弃牌阶段、不被空城类技能看到），
     * 但可以像手牌一样使用或打出。
     */
    private List<Card> liang = new ArrayList<>();
    /** 本出牌阶段是否已补过粮（每回合限一次） */
    private boolean liangUsed = false;

    /** 铁索连环：横置状态（受到属性伤害会传导，并在受伤后重置） */
    private boolean chained = false;

    private boolean alive = true;
    /** 中途退出：视为阵亡，整局不再参与 */
    private boolean quit = false;
    /** 战况统计：造成伤害 / 承受伤害 / 击杀数 */
    private int damageDealt = 0;
    private int damageTaken = 0;
    private int kills = 0;
    private boolean ready = false;
    /** 电脑玩家：由 RobotDriver 自动操作，不接受真人指令 */
    private boolean robot = false;
    /** 回合内已被乐不思蜀跳过出牌 */
    private boolean skipPlay = false;
    /** 回合内已被兵粮寸断跳过摸牌 */
    private boolean skipDraw = false;
    /** 夏侯渊【神速】：本回合跳过判定阶段 / 摸牌阶段 */
    private boolean skipJudge = false;
    /** 夏侯渊【神速】：本回合跳过出牌阶段（用于和乐不思蜀区分日志） */
    private boolean shensuSkipPlay = false;
    /** 夏侯渊【神速】：本回合跳过弃牌阶段 */
    private boolean skipDiscard = false;
    /**
     * 翻面：true = 背面朝上。下次回合开始时翻回正面并跳过整个回合；
     * 曹仁【据守】可以把武将从正面翻至背面，【解围】在翻回正面时触发。
     */
    private boolean flipped = false;
    /** 本回合已使用杀的次数 */
    private int shaUsed = 0;
    /** 出牌阶段【杀】次数上限的额外加成（斗地主地主【跋扈】+1） */
    private int shaExtraLimit = 0;
    /** 本回合是否已用过【酒】（出牌阶段的加伤效果每回合限一次） */
    private boolean jiuUsed = false;
    /** 下一张【杀】伤害 +1（酒的效果，出杀时消耗） */
    private boolean jiuBuff = false;
    /** 许褚【裸衣】：本回合用【杀】/【决斗】造成的伤害 +1（自己的回合结束时清空） */
    private boolean luoyiActive = false;

    // ---- 卧龙诸葛 / 神·姜维 / 武·陆逊 ----
    /** 神·姜维【天任】：标记数量 */
    private int tianrenMarks = 0;
    /** 神·姜维【九伐】：本组已使用 / 打出的不同牌名 */
    private java.util.Set<String> jiufaNames = new java.util.LinkedHashSet<>();
    /** 神·姜维【九伐】：已凑满 9 个牌名，等待结算 */
    private boolean jiufaPending = false;
    /** 神·姜维【平襄】：本局手牌上限改为体力上限 */
    private boolean handLimitByMaxHp = false;
    /** 神·姜维【平襄】：限定技已发动 */
    private boolean pingxiangUsed = false;
    /** 武·陆逊【雄幕】：本轮是否已触发 */
    private int xiongmRound = 0;
    /** 武·陆逊【雄幕】：本回合是否已经受过伤害（首次伤害减伤） */
    private boolean xiongmDamaged = false;
    /** 武·陆逊【儒贤】：彰才对所有点数生效，持续到自己下回合开始 */
    private boolean ruxianActive = false;
    /** 武·陆逊【儒贤】：限定技已发动 */
    private boolean ruxianUsed = false;

    // ---- 界·徐盛 / 裴秀 ----
    /** 裴秀【行图】：上一张使用牌的点数（0 表示本局还没有使用过牌） */
    private int lastUsedPoint = 0;
    /** 界·徐盛【破军】：被扣置在武将牌旁的牌，当前回合结束后归还 */
    private List<Card> pojunCards = new ArrayList<>();

    // ---- 妖·周泰 / 周泰 / 典韦 ----
    /** 周泰【不屈】：置于武将牌上的【创】牌 */
    private List<Card> chuangCards = new ArrayList<>();
    /** 妖·周泰【断脉】：本回合已经发动过的回合键（round * 100 + current） */
    private int duanmaiUsedTurnKey = -1;
    /** 妖·周泰【断脉】：已指定、等待其下回合生效的封锁 */
    private boolean duanmaiArmed = false;
    /** 妖·周泰【断脉】：当前回合不能成为【桃】/【桃园结义】的目标 */
    private boolean duanmaiActive = false;

    // ---- 张绣 / 界·魏延 ----
    /** 斗地主【跋扈】：最近一次在判定阶段摸牌的回合计（round*100+seat，-1 表示还没摸过） */
    private int bayuTurnKey = -1;
    /** 邓艾【屯田】：置于武将牌上的【田】 */
    private List<Card> tianCards = new ArrayList<>();
    /** 邓艾【屯田】：排队等待询问的失去牌次数 */
    private int tuntianPending = 0;
    /** 邓艾【凿险】：觉醒技是否已发动 */
    private boolean zaoxianUsed = false;
    /** 张绣【雄乱】：限定技已发动 */
    private boolean xiongluanUsed = false;
    /** 张绣【雄乱】：本回合指定的目标座位（-1 表示未发动 / 已过期） */
    private int xiongluanTargetSeat = -1;
    /** 张绣【雄乱】：指定目标时的轮次（用于判断效果是否仍在本回合） */
    private int xiongluanTargetRound = -1;
    /** 被【雄乱】封锁手牌：封锁者的座位（-1 表示未封锁 / 已过期） */
    private int handLockedBySeat = -1;
    /** 被【雄乱】封锁手牌：封锁时的轮次 */
    private int handLockedRound = -1;
    /** 张绣【雄乱】：判定区已废除 */
    private boolean judgeDisabled = false;
    /** 张绣【雄乱】：装备区已废除 */
    private boolean equipDisabled = false;
    /** 界·魏延【奇谋】：限定技已发动 */
    private boolean qimouUsed = false;
    /** 界·魏延【奇谋】：本回合减少的距离 / 额外可使用的【杀】数 */
    private int qimouX = 0;
    /** 界·魏延【奇谋】：发动时的轮次（防止跨回合残留） */
    private int qimouRound = -1;

    // ---- 于吉 / 荀彧 / 庞统 / 太史慈 ----
    /** 荀彧【驱虎】：本出牌阶段是否已发动 */
    private boolean quhuUsed = false;
    /** 太史慈【天义】：本出牌阶段是否已发动 */
    private boolean tianyiUsed = false;
    /** 鲁肃【缔盟】：本出牌阶段是否已发动 */
    private boolean dimengUsed = false;
    /** 张郃【巧变】：已经询问过的「回合 + 阶段」键，避免同一阶段重复询问 */
    private int qiaobianAskedKey = -1;
    /** 太史慈【天义】：本回合拼点是否赢 / 没赢 */
    private boolean tianyiWin = false;
    private boolean tianyiFailed = false;
    /** 庞统【涅槃】：限定技是否已发动 */
    private boolean nieyuUsed = false;
    /** 庞统【连环】：本出牌阶段是否已重铸过（重铸不计入主动技次数） */
    private boolean lianhuanUsed = false;

    // ---- 颜良文丑 / 董卓 ----
    /** 颜良文丑【双雄】：本回合可将与判定牌颜色不同的手牌当【决斗】使用 */
    private boolean shuangxiongActive = false;
    /** 颜良文丑【双雄】：本回合判定牌是否为红色 */
    private boolean shuangxiongRed = false;
    /** 颜良文丑【双雄】：本回合是否已经将一张牌当【决斗】使用（每回合限一张） */
    private boolean shuangxiongUsed = false;
    /** 董卓【崩坏】：本回合结束阶段是否已经询问过（避免重复触发） */
    private boolean bengkuiDone = false;
    /** 斗地主地主【飞扬】：本回合是否已经询问过 */
    private boolean feiyangAsked = false;

    // ---- 姜维 ----
    /** 姜维【挑衅】：本出牌阶段是否已发动 */
    private boolean tiaoxinUsed = false;
    /** 姜维【志继】：觉醒技是否已发动（整局永久） */
    private boolean zhijiUsed = false;

    // ---- 孙坚 / 孟获 / 庞德 / 贾诩 ----
    /** 贾诩【乱武】：限定技是否已发动 */
    private boolean luanwuUsed = false;

    public int getHandCount() { return hand.size(); }

    /** 周泰【不屈】：武将牌上的【创】数量 */
    public int getChuangCount() { return chuangCards.size(); }

    /** 界·徐盛【破军】：武将牌旁扣置的牌数（人人可见） */
    public int getPojunCount() { return pojunCards.size(); }

    /** 手中带「胡笳」标记的牌（乐·蔡文姬【霜笳】） */
    public List<Card> getHujiaCards() {
        List<Card> list = new ArrayList<>();
        for (Card c : hand) {
            if (c.isHujia()) list.add(c);
        }
        return list;
    }

    public int getHujiaCount() { return getHujiaCards().size(); }

    /** 【悲愤】：手中「胡笳」少于其他牌时，使用牌无距离和次数限制 */
    public boolean isBeifenFree() {
        int h = getHujiaCount();
        return h < hand.size() - h;
    }

    /** 是否拥有某个技能（兼容只设置了主技能的旧数据 / 测试） */
    public boolean hasSkill(Skill s) {
        if (s == null) return false;
        return skills.contains(s) || s == skill;
    }

    public int getWeaponRange() {
        return weapon == null ? 1 : weapon.getType().getRange();
    }

    public boolean isWounded() { return hp < maxHp; }

    public List<Card> getAllEquips() {
        List<Card> list = new ArrayList<>(5);
        if (weapon != null) list.add(weapon);
        if (armor != null) list.add(armor);
        if (plusHorse != null) list.add(plusHorse);
        if (minusHorse != null) list.add(minusHorse);
        if (treasure != null) list.add(treasure);
        return list;
    }

    public boolean hasEquip(Card c) {
        return c != null && getAllEquips().stream().anyMatch(e -> e.getId() == c.getId());
    }

    /** 手牌 + 粮：能「像手牌一样使用或打出」的牌 */
    public List<Card> getUsableCards() {
        List<Card> list = new ArrayList<>(hand);
        list.addAll(liang);
        return list;
    }

    public int getLiangCount() { return liang.size(); }

    /** 从手牌或粮中按 id 取走一张牌（粮视作手牌使用/打出时走这里） */
    public Card takeCard(int id) {
        for (int i = 0; i < hand.size(); i++) {
            if (hand.get(i).getId() == id) return hand.remove(i);
        }
        for (int i = 0; i < liang.size(); i++) {
            if (liang.get(i).getId() == id) return liang.remove(i);
        }
        return null;
    }

    /** 手牌或粮中按 id 找牌 */
    public Card findUsable(int id) {
        Card c = hand.stream().filter(x -> x.getId() == id).findFirst().orElse(null);
        return c != null ? c : liang.stream().filter(x -> x.getId() == id).findFirst().orElse(null);
    }

    /** 手牌列表：任何把手中的牌移出去的写法都会在「清空」时给Player打标（连营） */
    public static class Hand extends ArrayList<Card> {
        private final Player owner;

        public Hand(Player owner) {
            this.owner = owner;
        }

        public Hand(Player owner, java.util.Collection<Card> init) {
            super(init);
            this.owner = owner;
        }

        private void afterRemove(int before) {
            if (before > 0 && isEmpty()) owner.setHandEmptied(true);
        }

        @Override
        public Card remove(int index) {
            int before = size();
            Card c = super.remove(index);
            afterRemove(before);
            return c;
        }

        @Override
        public boolean remove(Object o) {
            int before = size();
            boolean r = super.remove(o);
            if (r) afterRemove(before);
            return r;
        }

        @Override
        public boolean removeAll(java.util.Collection<?> c) {
            int before = size();
            boolean r = super.removeAll(c);
            if (r) afterRemove(before);
            return r;
        }

        @Override
        public boolean removeIf(java.util.function.Predicate<? super Card> filter) {
            int before = size();
            boolean r = super.removeIf(filter);
            if (r) afterRemove(before);
            return r;
        }

        @Override
        public void clear() {
            int before = size();
            super.clear();
            afterRemove(before);
        }
    }

    /** 统一把手牌换成可监听的 Hand，避免外部传普通 List 时丢失清空事件 */
    public void setHand(List<Card> hand) {
        this.hand = new Hand(this, hand == null ? new ArrayList<>() : hand);
    }
}