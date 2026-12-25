package com.macroblocks.core.ir;

import com.macroblocks.core.bridge.LogicalKey;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Pure Java 8 central catalog of aggregated Information instructions and their dropdown options.
 */
public final class InfoCatalog {

    public enum BadgeKind {
        NUMBER,
        VEC3,
        BOOLEAN,
        STRING,
        LIST,
        ENUM
    }

    public static final class Option {
        public final String key;
        public final String label;
        public final String zhDescription;
        public final BadgeKind badge;

        public Option(String key, String label, String zhDescription, BadgeKind badge) {
            this.key = key;
            this.label = label;
            this.zhDescription = zhDescription == null ? "" : zhDescription;
            this.badge = badge == null ? BadgeKind.ENUM : badge;
        }
    }

    private static final Map<ExprOp, List<Option>> PRIMARY_OPTIONS = new EnumMap<ExprOp, List<Option>>(ExprOp.class);
    private static final Map<ExprOp, List<Option>> SECONDARY_OPTIONS = new EnumMap<ExprOp, List<Option>>(ExprOp.class);
    private static final List<Option> LOGICAL_KEY_OPTIONS;
    private static final List<Option> TRIGGER_TYPE_OPTIONS;
    private static final List<Option> REENTRY_POLICY_OPTIONS;
    private static final List<Option> MATH_UNARY_OPTIONS;
    private static final List<Option> VEC3_UNARY_OPTIONS;
    private static final List<Option> VEC3_BINARY_OPTIONS;

    static {
        PRIMARY_OPTIONS.put(ExprOp.INFO_PLAYER, opts(
                new Option("HEALTH", "生命值", "玩家当前生命值（满血通常为 20.0）。", BadgeKind.NUMBER),
                new Option("MAX_HEALTH", "最大生命", "玩家当前最大生命上限。", BadgeKind.NUMBER),
                new Option("ABSORPTION", "吸收护盾", "玩家当前金心伤害吸收值。", BadgeKind.NUMBER),
                new Option("HUNGER", "饥饿值", "玩家当前饥饿度（0 ~ 20）。", BadgeKind.NUMBER),
                new Option("SATURATION", "饱和度", "玩家当前饱食度隐藏值（0 ~ 20）。", BadgeKind.NUMBER),
                new Option("AIR", "氧气", "玩家当前水下氧气值。", BadgeKind.NUMBER),
                new Option("ARMOR", "护甲", "玩家当前总护甲值。", BadgeKind.NUMBER),
                new Option("ARMOR_TOUGHNESS", "韧性", "玩家当前盔甲韧性。", BadgeKind.NUMBER),
                new Option("XP_LEVEL", "经验等级", "玩家当前经验等级。", BadgeKind.NUMBER),
                new Option("XP_PROGRESS", "经验进度", "当前等级升级进度（0.0 ~ 1.0）。", BadgeKind.NUMBER),
                new Option("ATTACK_COOLDOWN", "攻击冷却", "主手攻击充能进度（0.0 ~ 1.0，1.0 为满蓄力）。", BadgeKind.NUMBER),
                new Option("USE_REMAINING", "使用剩余", "正在使用物品（进食/拉弓等）的剩余 Tick 数。", BadgeKind.NUMBER),
                new Option("FALL_DISTANCE", "坠落距离", "玩家当前累计坠落高度（格）。", BadgeKind.NUMBER),
                new Option("GAME_MODE", "游戏模式", "当前游戏模式：SURVIVAL / CREATIVE / ADVENTURE / SPECTATOR。", BadgeKind.STRING)
        ));

        PRIMARY_OPTIONS.put(ExprOp.INFO_NAV, opts(
                new Option("POS", "玩家坐标", "玩家脚部三维世界坐标 (Vector3)。", BadgeKind.VEC3),
                new Option("EYE_POS", "眼睛坐标", "玩家视线起点（眼睛）三维坐标。", BadgeKind.VEC3),
                new Option("LOOK_VEC", "视线向量", "玩家当前朝向的单位方向向量。", BadgeKind.VEC3),
                new Option("VELOCITY", "速度向量", "玩家当前移动速度向量（格/Tick）。", BadgeKind.VEC3),
                new Option("YAW", "水平朝向", "玩家水平偏航角 Yaw（单位：度）。", BadgeKind.NUMBER),
                new Option("PITCH", "俯仰角", "玩家上下俯仰角 Pitch（-90 ~ +90）。", BadgeKind.NUMBER),
                new Option("SPEED_XZ", "水平速率", "玩家水平方向（XZ 平面）移动速度大小。", BadgeKind.NUMBER),
                new Option("SPEED_3D", "三维速率", "玩家三维合成移动速度大小。", BadgeKind.NUMBER)
        ));

        PRIMARY_OPTIONS.put(ExprOp.INFO_PLAYER_STATE, opts(
                new Option("ON_GROUND", "在地面", "玩家是否脚踩地面。", BadgeKind.BOOLEAN),
                new Option("SNEAKING", "潜行", "玩家是否处于潜行状态。", BadgeKind.BOOLEAN),
                new Option("SPRINTING", "疾跑", "玩家是否正在疾跑。", BadgeKind.BOOLEAN),
                new Option("SWIMMING", "游泳", "玩家是否处于游泳姿态。", BadgeKind.BOOLEAN),
                new Option("IN_WATER", "在水中", "玩家是否浸泡在水中。", BadgeKind.BOOLEAN),
                new Option("IN_LAVA", "在岩浆中", "玩家是否位于岩浆中。", BadgeKind.BOOLEAN),
                new Option("ON_CLIMBABLE", "爬梯", "玩家是否正贴着梯子或藤蔓等可攀爬方块。", BadgeKind.BOOLEAN),
                new Option("FALL_FLYING", "鞘翅滑翔", "玩家是否正在使用鞘翅滑翔。", BadgeKind.BOOLEAN),
                new Option("USING_ITEM", "使用物品中", "玩家是否正在进食、拉弓或举盾。", BadgeKind.BOOLEAN),
                new Option("PASSENGER", "骑乘中", "玩家当前是否骑乘在实体或载具上。", BadgeKind.BOOLEAN),
                new Option("ON_FIRE", "着火", "玩家是否正在燃烧。", BadgeKind.BOOLEAN),
                new Option("HURT_INVULN", "受伤无敌", "玩家是否处于受伤后的无敌帧中。", BadgeKind.BOOLEAN),
                new Option("SLEEPING", "睡觉中", "玩家是否正躺在床上。", BadgeKind.BOOLEAN)
        ));

        PRIMARY_OPTIONS.put(ExprOp.INFO_EFFECT, opts(
                new Option("DURATION", "剩余时间", "指定药水效果剩余 Tick 数（无效果返回 0）。", BadgeKind.NUMBER),
                new Option("AMPLIFIER", "药水等级", "指定药水效果等级（I 级为 1，无效果返回 0）。", BadgeKind.NUMBER)
        ));

        PRIMARY_OPTIONS.put(ExprOp.INFO_HAND, opts(
                new Option("MAIN_ITEM", "主手物品", "主手手持物品注册 ID（空手返回空串）。", BadgeKind.STRING),
                new Option("OFF_ITEM", "副手物品", "副手手持物品注册 ID（空手返回空串）。", BadgeKind.STRING),
                new Option("MAIN_NAME", "主手名称", "主手物品显示名称（含自定义重命名）。", BadgeKind.STRING),
                new Option("SELECTED_SLOT", "当前槽位", "当前选中的快捷栏索引（0 ~ 8）。", BadgeKind.NUMBER),
                new Option("MAIN_COUNT", "主手数量", "主手物品堆叠数量。", BadgeKind.NUMBER),
                new Option("OFF_COUNT", "副手数量", "副手物品堆叠数量。", BadgeKind.NUMBER),
                new Option("MAIN_DURABILITY", "主手耐久", "主手物品当前剩余耐久（不可耐久返回 0）。", BadgeKind.NUMBER),
                new Option("MAIN_MAX_DURABILITY", "最大耐久", "主手物品最大耐久值。", BadgeKind.NUMBER),
                new Option("MAIN_DURABILITY_PCT", "主手耐久%", "主手物品剩余耐久百分比（0 ~ 100）。", BadgeKind.NUMBER),
                new Option("EMPTY_SLOTS", "背包空格", "主背包与快捷栏（36 格）中的空格数量。", BadgeKind.NUMBER),
                new Option("CONTAINER_SLOTS", "容器总格数", "当前打开容器自身的槽位总数（未打开容器返回 0，小箱子 27，大箱子 54）。", BadgeKind.NUMBER)
        ));

        SECONDARY_OPTIONS.put(ExprOp.INFO_ARMOR, opts(
                new Option("HEAD", "头盔", "头盔装备槽位。", BadgeKind.ENUM),
                new Option("CHEST", "胸甲", "胸甲装备槽位。", BadgeKind.ENUM),
                new Option("LEGS", "护腿", "护腿装备槽位。", BadgeKind.ENUM),
                new Option("FEET", "靴子", "靴子装备槽位。", BadgeKind.ENUM)
        ));
        PRIMARY_OPTIONS.put(ExprOp.INFO_ARMOR, opts(
                new Option("DURABILITY_PCT", "耐久%", "该部位装备剩余耐久百分比（0 ~ 100）。", BadgeKind.NUMBER),
                new Option("DURABILITY", "耐久", "该部位装备当前剩余耐久。", BadgeKind.NUMBER),
                new Option("MAX_DURABILITY", "最大耐久", "该部位装备最大耐久值。", BadgeKind.NUMBER),
                new Option("ITEM_ID", "物品ID", "该部位穿戴的物品注册 ID。", BadgeKind.STRING)
        ));

        SECONDARY_OPTIONS.put(ExprOp.INFO_SLOT, opts(
                new Option("PLAYER", "背包", "玩家自身槽位（固定 0~8 快捷栏，9~35 主背包，36~39 护甲，40 副手）。", BadgeKind.ENUM),
                new Option("CONTAINER", "容器", "当前已打开容器自身槽位（从 0 开始，如小箱子 0~26，大箱子 0~53）。", BadgeKind.ENUM)
        ));
        PRIMARY_OPTIONS.put(ExprOp.INFO_SLOT, opts(
                new Option("ITEM_ID", "物品ID", "指定区域槽位的物品注册 ID，越界或空返回空串。", BadgeKind.STRING),
                new Option("COUNT", "数量", "指定槽位的物品数量。", BadgeKind.NUMBER),
                new Option("DURABILITY", "耐久", "指定槽位物品剩余耐久。", BadgeKind.NUMBER),
                new Option("DURABILITY_PCT", "耐久%", "指定槽位物品剩余耐久百分比（0 ~ 100）。", BadgeKind.NUMBER)
        ));

        PRIMARY_OPTIONS.put(ExprOp.INFO_ITEM, opts(
                new Option("INV_SLOT", "背包槽位", "在背包查找指定物品槽位索引，未找到返回 -1。", BadgeKind.NUMBER),
                new Option("HOTBAR_SLOT", "快捷栏槽位", "在快捷栏 0~8 查找指定物品槽位，未找到返回 -1。", BadgeKind.NUMBER),
                new Option("TOTAL_COUNT", "背包总数", "背包与副手中该物品的总数量。", BadgeKind.NUMBER),
                new Option("COOLDOWN", "冷却进度", "物品冷却进度（0.0 ~ 1.0，0 表示可用，1 表示刚进入满冷却）。", BadgeKind.NUMBER)
        ));

        PRIMARY_OPTIONS.put(ExprOp.INFO_TARGET, opts(
                new Option("BLOCK_ID", "瞄准方块", "准星射线命中的方块注册 ID（未命中方块返回空串）。", BadgeKind.STRING),
                new Option("HIT_TYPE", "命中类型", "射线命中类型：BLOCK / ENTITY / MISS。", BadgeKind.STRING),
                new Option("BLOCK_POS", "方块坐标", "射线命中的方块整数坐标。", BadgeKind.VEC3),
                new Option("BLOCK_FACE", "瞄准朝向面", "命中的方块表面：UP / DOWN / NORTH / SOUTH / EAST / WEST。", BadgeKind.STRING),
                new Option("ENTITY_ID", "瞄准实体ID", "射线命中的实体类型注册 ID。", BadgeKind.STRING),
                new Option("ENTITY_NAME", "瞄准实体名", "射线命中的实体显示名称。", BadgeKind.STRING),
                new Option("ENTITY_POS", "实体坐标", "射线命中的实体坐标。", BadgeKind.VEC3),
                new Option("DISTANCE", "准星距离", "眼睛到首个命中点的距离（未命中返回 -1）。", BadgeKind.NUMBER)
        ));

        PRIMARY_OPTIONS.put(ExprOp.INFO_BLOCK_AT, opts(
                new Option("BLOCK_ID", "方块ID", "指定坐标处的方块注册 ID。", BadgeKind.STRING),
                new Option("BIOME_ID", "群系ID", "指定坐标所在的生物群系 ID。", BadgeKind.STRING),
                new Option("SKY_LIGHT", "天空光照", "指定坐标处天空光照等级（0 ~ 15）。", BadgeKind.NUMBER),
                new Option("BLOCK_LIGHT", "方块光照", "指定坐标处方块光照等级（0 ~ 15）。", BadgeKind.NUMBER),
                new Option("SURFACE_Y", "地表最高Y", "该 XZ 列最高非树叶实心方块 Y 坐标。", BadgeKind.NUMBER)
        ));

        PRIMARY_OPTIONS.put(ExprOp.INFO_BLOCK_STATE, opts(
                new Option("IS_SOLID", "固体", "指定坐标方块是否为可阻挡移动的固体。", BadgeKind.BOOLEAN),
                new Option("IS_AIR", "空气", "指定坐标是否为空气方块。", BadgeKind.BOOLEAN),
                new Option("IS_FLUID", "流体", "指定坐标是否包含水或岩浆等流体。", BadgeKind.BOOLEAN),
                new Option("IS_REPLACEABLE", "可替换", "指定坐标方块是否可被放置直接替换。", BadgeKind.BOOLEAN),
                new Option("IS_HAZARD", "危险方块", "是否为岩浆、火焰、岩浆块或仙人掌等危险方块。", BadgeKind.BOOLEAN),
                new Option("IS_CHUNK_LOADED", "区块已加载", "指定坐标所在区块当前是否已加载到客户端。", BadgeKind.BOOLEAN)
        ));

        PRIMARY_OPTIONS.put(ExprOp.INFO_FIND_BLOCK, opts(
                new Option("NEAREST_POS", "最近坐标", "范围内距离玩家最近的目标方块坐标（半径填 -1 为全渲染范围）。", BadgeKind.VEC3),
                new Option("COUNT", "范围内数量", "范围内匹配目标方块的总数量（受 Gas/时间预算保护）。", BadgeKind.NUMBER),
                new Option("POS_LIST", "坐标列表", "按距离排序的匹配方块坐标列表（最多返回 256 个）。", BadgeKind.LIST)
        ));

        List<Option> entityCategories = opts(
                new Option("HOSTILE", "敌对怪物", "筛选敌对怪物（Enemy）。", BadgeKind.ENUM),
                new Option("ANY", "任意实体", "除自身外的任意已同步实体。", BadgeKind.ENUM),
                new Option("PASSIVE", "友好生物", "筛选动物、村民与水生生物等友好实体。", BadgeKind.ENUM),
                new Option("PLAYER", "玩家", "筛选其他玩家。", BadgeKind.ENUM),
                new Option("ITEM", "掉落物", "筛选地面掉落物实体。", BadgeKind.ENUM),
                new Option("PROJECTILE", "投射物", "筛选箭矢、火球、药水等投射物。", BadgeKind.ENUM)
        );
        SECONDARY_OPTIONS.put(ExprOp.INFO_NEAREST_ENTITY, entityCategories);
        SECONDARY_OPTIONS.put(ExprOp.INFO_NEAREST_ENTITY_STATE, entityCategories);

        PRIMARY_OPTIONS.put(ExprOp.INFO_NEAREST_ENTITY, opts(
                new Option("POS", "坐标", "最近匹配实体的三维坐标。", BadgeKind.VEC3),
                new Option("VELOCITY", "速度", "最近匹配实体的速度向量。", BadgeKind.VEC3),
                new Option("DISTANCE", "距离", "到最近匹配实体的直线距离（无目标返回 -1）。", BadgeKind.NUMBER),
                new Option("YAW", "朝向Yaw", "最近匹配实体的水平朝向角 Yaw。", BadgeKind.NUMBER),
                new Option("PITCH", "俯仰Pitch", "最近匹配实体的俯仰角 Pitch。", BadgeKind.NUMBER),
                new Option("COUNT", "数量", "范围内匹配实体的总数量（半径填 -1 为全渲染范围）。", BadgeKind.NUMBER),
                new Option("TYPE_ID", "类型ID", "最近匹配实体的注册类型 ID。", BadgeKind.STRING),
                new Option("NAME", "名称", "最近匹配实体的显示名称。", BadgeKind.STRING)
        ));

        PRIMARY_OPTIONS.put(ExprOp.INFO_NEAREST_ENTITY_STATE, opts(
                new Option("EXISTS", "存在", "指定半径内是否存在匹配实体（半径填 -1 为全渲染范围）。", BadgeKind.BOOLEAN),
                new Option("FACING_PLAYER", "面向玩家", "最近匹配实体是否大致朝向玩家。", BadgeKind.BOOLEAN),
                new Option("LINE_OF_SIGHT", "视线无遮挡", "玩家与最近匹配实体之间是否无方块遮挡。", BadgeKind.BOOLEAN),
                new Option("ON_FIRE", "着火中", "最近匹配实体是否正在燃烧。", BadgeKind.BOOLEAN)
        ));

        PRIMARY_OPTIONS.put(ExprOp.INFO_WORLD, opts(
                new Option("DAY_TIME", "当天时间", "当天时间刻（0 ~ 24000，0 为日出，13000 为入夜）。", BadgeKind.NUMBER),
                new Option("GAME_TIME", "游戏总刻", "世界累计运行的总 Game Tick 数。", BadgeKind.NUMBER),
                new Option("DAY_COUNT", "天数", "当前世界经过的天数（floor(dayTime / 24000)）。", BadgeKind.NUMBER),
                new Option("ONLINE_COUNT", "在线人数", "当前服务器在线玩家人数。", BadgeKind.NUMBER),
                new Option("PING", "延迟Ping", "本机玩家当前网络延迟（ms）。", BadgeKind.NUMBER),
                new Option("FPS", "FPS", "客户端当前帧率。", BadgeKind.NUMBER),
                new Option("BORDER_DIST", "边界距离", "玩家到最近世界边界的距离。", BadgeKind.NUMBER),
                new Option("DIMENSION", "维度ID", "当前维度注册 ID（如 minecraft:overworld）。", BadgeKind.STRING),
                new Option("SERVER_NAME", "服务器名", "当前服务器名称或地址。", BadgeKind.STRING),
                new Option("MC_VERSION", "MC版本", "当前运行的 Minecraft 版本号。", BadgeKind.STRING),
                new Option("LAST_CHAT", "最近聊天", "最近收到的一条聊天或系统消息。", BadgeKind.STRING),
                new Option("ACTION_BAR", "ActionBar", "最近一条快捷栏上方提示文本。", BadgeKind.STRING),
                new Option("TITLE", "标题文本", "最近一条屏幕大标题 Title 文本。", BadgeKind.STRING),
                new Option("ONLINE_PLAYERS", "在线玩家", "当前在线玩家名称列表。", BadgeKind.LIST)
        ));

        PRIMARY_OPTIONS.put(ExprOp.INFO_CLIENT_STATE, opts(
                new Option("GUI_OPEN", "界面打开", "当背包、箱子或聊天栏等界面打开时返回真。", BadgeKind.BOOLEAN),
                new Option("WINDOW_FOCUSED", "窗口聚焦", "当游戏窗口处于前台聚焦状态时返回真。", BadgeKind.BOOLEAN),
                new Option("IS_DAY", "白天", "当前世界处于白天光照阶段时返回真。", BadgeKind.BOOLEAN),
                new Option("IS_RAINING", "下雨中", "当前天气正在下雨或下雪时返回真。", BadgeKind.BOOLEAN),
                new Option("IS_THUNDERING", "雷暴中", "当前天气处于雷暴状态时返回真。", BadgeKind.BOOLEAN),
                new Option("IS_SINGLEPLAYER", "单人世界", "当前运行在本地单人存档时返回真。", BadgeKind.BOOLEAN),
                new Option("MOUSE_MOVED", "鼠标刚移动", "本 Tick 检测到玩家手动移动了鼠标时返回真。", BadgeKind.BOOLEAN)
        ));

        List<Option> keys = new ArrayList<Option>();
        for (LogicalKey k : LogicalKey.values()) {
            keys.add(new Option(k.name(), k.name(), "检测逻辑键 " + k.name() + " 是否被真实按下。", BadgeKind.ENUM));
        }
        LOGICAL_KEY_OPTIONS = Collections.unmodifiableList(keys);

        TRIGGER_TYPE_OPTIONS = opts(
                new Option("HOTKEY", "按下热键", "游戏内无界面打开时，按下录制好的单键或组合键触发该线程。", BadgeKind.ENUM),
                new Option("ON_SCRIPT_LOAD", "脚本加载时", "脚本加载、进世界自动启用或点击保存并运行时立即触发一次。", BadgeKind.ENUM),
                new Option("ON_MESSAGE", "收到广播", "当本脚本内执行 broadcast 发出同名消息时触发该线程。", BadgeKind.ENUM),
                new Option("ON_CONDITION", "条件成立时", "每刻检测菱形条件，仅在条件从假变为真（上升沿）的瞬间触发一次。", BadgeKind.ENUM)
        );

        REENTRY_POLICY_OPTIONS = opts(
                new Option("TOGGLE", "开关切换", "线程正在运行时再次触发会立即停止它并释放按键；未运行时则启动。", BadgeKind.ENUM),
                new Option("RESTART", "重新开始", "强制停止正在运行的旧线程实例，立刻从第一条指令重新执行。", BadgeKind.ENUM),
                new Option("IGNORE", "忽略重复", "只要该线程仍在运行就忽略本次新触发，等它自然结束后才能再次触发。", BadgeKind.ENUM)
        );

        MATH_UNARY_OPTIONS = opts(
                new Option("ABS", "abs", "返回数值的绝对值。", BadgeKind.NUMBER),
                new Option("FLOOR", "floor", "向下取整。", BadgeKind.NUMBER),
                new Option("CEIL", "ceiling", "向上取整。", BadgeKind.NUMBER),
                new Option("ROUND", "round", "四舍五入取整。", BadgeKind.NUMBER),
                new Option("SQRT", "sqrt", "平方根（负数返回 0）。", BadgeKind.NUMBER),
                new Option("SIN", "sin", "正弦函数（参数为弧度）。", BadgeKind.NUMBER),
                new Option("COS", "cos", "余弦函数（参数为弧度）。", BadgeKind.NUMBER),
                new Option("TAN", "tan", "正切函数（参数为弧度）。", BadgeKind.NUMBER),
                new Option("ASIN", "asin", "反正弦函数（输入钳位至 [-1, 1]，返回弧度）。", BadgeKind.NUMBER),
                new Option("ACOS", "acos", "反余弦函数（输入钳位至 [-1, 1]，返回弧度）。", BadgeKind.NUMBER),
                new Option("ATAN", "atan", "反正切函数（返回弧度）。", BadgeKind.NUMBER),
                new Option("LN", "ln", "自然对数（<= 0 返回 0）。", BadgeKind.NUMBER),
                new Option("LOG10", "log", "以 10 为底的对数（<= 0 返回 0）。", BadgeKind.NUMBER),
                new Option("DEG2RAD", "deg2rad", "角度转为弧度。", BadgeKind.NUMBER),
                new Option("RAD2DEG", "rad2deg", "弧度转为角度。", BadgeKind.NUMBER)
        );

        VEC3_UNARY_OPTIONS = opts(
                new Option("X", "x", "读取向量的 X 分量。", BadgeKind.NUMBER),
                new Option("Y", "y", "读取向量的 Y 分量。", BadgeKind.NUMBER),
                new Option("Z", "z", "读取向量的 Z 分量。", BadgeKind.NUMBER),
                new Option("LENGTH", "length", "计算向量的模长（长度）。", BadgeKind.NUMBER),
                new Option("NORM", "norm", "归一化为单位向量（零向量返回 (0,0,0)）。", BadgeKind.VEC3)
        );

        VEC3_BINARY_OPTIONS = opts(
                new Option("ANGLE", "angle", "计算两向量之间的夹角（单位：度，0~180）。", BadgeKind.NUMBER),
                new Option("CLAMP", "clamp", "限制左侧向量长度不超过右侧数值（或右侧向量长度）。", BadgeKind.VEC3),
                new Option("CROSS", "cross", "计算两三维向量的叉积。", BadgeKind.VEC3),
                new Option("DOT", "dot", "计算两三维向量的点积。", BadgeKind.NUMBER),
                new Option("DIST", "dist", "计算两三维坐标点之间的欧氏距离。", BadgeKind.NUMBER),
                new Option("MIN", "min", "逐分量取两向量的最小值。", BadgeKind.VEC3),
                new Option("MAX", "max", "逐分量取两向量的最大值。", BadgeKind.VEC3),
                new Option("PROJECT", "project", "计算左侧向量在右侧向量上的投影向量。", BadgeKind.VEC3),
                new Option("SCALE", "scale", "按标量或逐分量缩放左侧向量。", BadgeKind.VEC3)
        );
    }

    private InfoCatalog() {
    }

    private static List<Option> opts(Option... items) {
        return Collections.unmodifiableList(Arrays.asList(items));
    }

    public static List<Option> getPrimaryOptions(ExprOp op) {
        if (op == null) {
            return Collections.emptyList();
        }
        List<Option> list = PRIMARY_OPTIONS.get(op);
        return list == null ? Collections.<Option>emptyList() : list;
    }

    public static List<Option> getSecondaryOptions(ExprOp op) {
        if (op == null) {
            return Collections.emptyList();
        }
        List<Option> list = SECONDARY_OPTIONS.get(op);
        return list == null ? Collections.<Option>emptyList() : list;
    }

    public static List<Option> logicalKeyOptions() {
        return LOGICAL_KEY_OPTIONS;
    }

    public static List<Option> getTriggerTypeOptions() {
        return TRIGGER_TYPE_OPTIONS;
    }

    public static List<Option> getReentryPolicyOptions() {
        return REENTRY_POLICY_OPTIONS;
    }

    public static List<Option> getMathUnaryOptions() {
        return MATH_UNARY_OPTIONS;
    }

    public static List<Option> getVec3UnaryOptions() {
        return VEC3_UNARY_OPTIONS;
    }

    public static List<Option> getVec3BinaryOptions() {
        return VEC3_BINARY_OPTIONS;
    }

    public static String defaultPrimaryKey(ExprOp op) {
        List<Option> list = getPrimaryOptions(op);
        return list.isEmpty() ? "" : list.get(0).key;
    }

    public static String defaultSecondaryKey(ExprOp op) {
        List<Option> list = getSecondaryOptions(op);
        return list.isEmpty() ? "" : list.get(0).key;
    }

    public static Option findOption(List<Option> options, String key) {
        if (options == null || options.isEmpty()) {
            return null;
        }
        if (key != null) {
            for (Option o : options) {
                if (key.equals(o.key)) {
                    return o;
                }
            }
        }
        return options.get(0);
    }

    public static boolean isBooleanInfoOp(ExprOp op) {
        return op == ExprOp.INFO_PLAYER_STATE
                || op == ExprOp.INFO_HAS_EFFECT
                || op == ExprOp.INFO_BLOCK_STATE
                || op == ExprOp.INFO_NEAREST_ENTITY_STATE
                || op == ExprOp.INFO_CLIENT_STATE;
    }

    public static boolean isAggregatedInfoOp(ExprOp op) {
        if (op == null) {
            return false;
        }
        return PRIMARY_OPTIONS.containsKey(op) || op == ExprOp.INFO_HAS_EFFECT;
    }
}
